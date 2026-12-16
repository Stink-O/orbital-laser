package dev.orbital.client.copy;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.renderpearl.api.pipeline.IndexType;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.SectionPos;

/**
 * The copy's meshes, made on worker threads by the game's own {@link SectionCompiler} (job W2): the same class, models, lighting and fluid
 * code that meshes a loaded section, over a {@link CopyRegion} instead of the client's level. One job meshes a whole chunk (every section of
 * it that is not air) and hands back one vertex array a layer with every section's vertices in it, and for the translucent layer the
 * sorted index arrays (sorted once, for the camera as the job began), which the render thread uploads a few at a time
 * ({@link CopyGpu}). The threads and their buffer packs are the copy's own: the game's pool is its terrain's.
 */
final class CopyMesher {
	/** {@code -Dorbital.orrery.copy.threads=N}: the meshing threads (default 2, at most half the machine's). */
	static final int THREADS = Math.max(1, Math.min(Integer.getInteger("orbital.orrery.copy.threads", 2), Runtime.getRuntime().availableProcessors() / 2));

	private static final AtomicInteger NO = new AtomicInteger();
	private static ExecutorService pool;
	private static final ThreadLocal<SectionBufferBuilderPack> PACKS = new ThreadLocal<>();
	private static final java.util.List<SectionBufferBuilderPack> ALL = new java.util.concurrent.CopyOnWriteArrayList<>();

	private CopyMesher() {}

	/** The section's vertices in a layer's array and what to draw of them. */
	record Sec(int sy, int baseVertex, int indexCount, int firstIndex) {}

	/** One layer of a chunk's mesh: all its sections' vertices, and (a translucent layer's) sorted indices, as 32-bit. */
	record Layer(ChunkSectionLayer layer, ByteBuffer vertices, int vertexSize, ByteBuffer indices, List<Sec> secs) {
		int bytes() {
			return vertices.capacity() + (indices == null ? 0 : indices.capacity());
		}
	}

	/** The result of a job. */
	record Result(long key, int version, Map<ChunkSectionLayer, Layer> layers, int sections, long nanos) {
		int bytes() {
			int b = 0;
			for (Layer l : layers.values()) {
				b += l.bytes();
			}
			return b;
		}
	}

	static synchronized ExecutorService pool() {
		if (pool == null) {
			pool = Executors.newFixedThreadPool(THREADS, r -> {
				Thread t = new Thread(r, "orbital copy mesher " + NO.incrementAndGet());
				t.setDaemon(true);
				t.setPriority(Thread.NORM_PRIORITY - 1);
				return t;
			});
		}
		return pool;
	}

	/**
	 * Every thread and buffer let go (the copy is over: a strike's tail ended, a stop, the world left). The render thread does not wait for a job
	 * under way: another thread does, and closes the packs once the threads have stopped (never under a thread still meshing).
	 */
	static synchronized void shutdown() {
		ExecutorService old = pool;
		pool = null;
		java.util.List<SectionBufferBuilderPack> packs = new java.util.ArrayList<>(ALL);
		ALL.clear();
		if (old == null) {
			return;
		}
		old.shutdownNow();
		Thread t = new Thread(() -> {
			try {
				old.awaitTermination(30, java.util.concurrent.TimeUnit.SECONDS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			if (old.isTerminated()) {
				for (SectionBufferBuilderPack p : packs) {
					p.close();
				}
			}
		}, "orbital copy mesher shutdown");
		t.setDaemon(true);
		t.start();
	}

	/** The game's section compiler, as the game makes it for its own terrain (its options, models and colours), rebuilt when they change. */
	static SectionCompiler compiler(Minecraft mc) {
		return new SectionCompiler(mc.options.ambientOcclusion().get(), mc.options.cutoutLeaves().get(), mc.getModelManager().getBlockStateModelSet(),
				mc.getModelManager().getFluidStateModelSet(), mc.getBlockColors());
	}

	/**
	 * The same, made on a meshing thread: the compiler's class and everything it loads are loaded there, not on the render thread (with Sodium nothing else loads
	 * them before the copy does: the first frame that wanted to mesh took 26 to 43 ms). The options and models are read here, on the calling thread.
	 */
	static CompletableFuture<SectionCompiler> compilerAsync(Minecraft mc) {
		boolean ao = mc.options.ambientOcclusion().get(), leaves = mc.options.cutoutLeaves().get();
		var blocks = mc.getModelManager().getBlockStateModelSet();
		var fluids = mc.getModelManager().getFluidStateModelSet();
		var colors = mc.getBlockColors();
		return CompletableFuture.supplyAsync(() -> new SectionCompiler(ao, leaves, blocks, fluids, colors), pool());
	}

	/** Meshes chunk {@code chunk} of the copy, on a worker thread; {@code cam} the camera (world coordinates) for sorting the translucent quads. */
	static CompletableFuture<Result> mesh(SectionCompiler compiler, ClientLevel level, CopyChunk chunk, CopyChunk[] copies, RealSnap[] reals, double camX,
			double camY, double camZ) {
		return CompletableFuture.supplyAsync(() -> run(compiler, level, chunk, copies, reals, camX, camY, camZ), pool());
	}

	private static Result run(SectionCompiler compiler, ClientLevel level, CopyChunk chunk, CopyChunk[] copies, RealSnap[] reals, double camX, double camY,
			double camZ) {
		long t0 = System.nanoTime();
		SectionBufferBuilderPack pack = PACKS.get();
		if (pack == null) {
			pack = new SectionBufferBuilderPack();
			PACKS.set(pack);
			ALL.add(pack);
		}
		CopyRegion region = new CopyRegion(level, chunk.cx, chunk.cz, copies, reals);
		Map<ChunkSectionLayer, List<byte[]>> verts = new EnumMap<>(ChunkSectionLayer.class);
		Map<ChunkSectionLayer, List<int[]>> idx = new EnumMap<>(ChunkSectionLayer.class);
		Map<ChunkSectionLayer, List<Sec>> secs = new EnumMap<>(ChunkSectionLayer.class);
		Map<ChunkSectionLayer, int[]> vertexCount = new EnumMap<>(ChunkSectionLayer.class);
		Map<ChunkSectionLayer, int[]> indexCount = new EnumMap<>(ChunkSectionLayer.class);
		Map<ChunkSectionLayer, Integer> vertexSize = new EnumMap<>(ChunkSectionLayer.class);
		int meshed = 0;
		for (int i = 0; i < chunk.sectionCount(); i++) {
			if (chunk.emptySection(i)) {
				continue;
			}
			int sy = chunk.minSection + i;
			SectionPos sp = SectionPos.of(chunk.cx, sy, chunk.cz);
			SectionCompiler.Results r = compiler.compile(sp, region,
					VertexSorting.byDistance((float) (camX - sp.minBlockX()), (float) (camY - sp.minBlockY()), (float) (camZ - sp.minBlockZ())), pack);
			try {
				for (Map.Entry<ChunkSectionLayer, MeshData> e : r.renderedLayers.entrySet()) {
					ChunkSectionLayer layer = e.getKey();
					MeshData md = e.getValue();
					int vc = md.drawState().vertexCount();
					int[] vcount = vertexCount.computeIfAbsent(layer, l -> new int[1]);
					int[] icount = indexCount.computeIfAbsent(layer, l -> new int[1]);
					ByteBuffer src = md.vertexBuffer();
					byte[] vb = new byte[src.remaining()];
					src.duplicate().get(vb);
					vertexSize.put(layer, vc == 0 ? 0 : vb.length / vc);
					verts.computeIfAbsent(layer, l -> new ArrayList<>()).add(vb);
					int firstIndex = -1;
					ByteBuffer ib = md.indexBuffer();
					if (ib != null) {
						int n = md.drawState().indexCount();
						int[] ints = new int[n];
						ByteBuffer d = ib.duplicate().order(ByteOrder.nativeOrder());
						boolean wide = md.drawState().indexType() == IndexType.INT;
						for (int k = 0; k < n; k++) {
							ints[k] = wide ? d.getInt() : d.getShort() & 0xFFFF;
						}
						idx.computeIfAbsent(layer, l -> new ArrayList<>()).add(ints);
						firstIndex = icount[0];
						icount[0] += n;
					}
					secs.computeIfAbsent(layer, l -> new ArrayList<>()).add(new Sec(sy, vcount[0], md.drawState().indexCount(), firstIndex));
					vcount[0] += vc;
				}
				meshed++;
			} finally {
				r.release();
				pack.clearAll();
			}
		}
		Map<ChunkSectionLayer, Layer> out = new EnumMap<>(ChunkSectionLayer.class);
		for (ChunkSectionLayer layer : verts.keySet()) {
			int total = 0;
			for (byte[] b : verts.get(layer)) {
				total += b.length;
			}
			ByteBuffer v = ByteBuffer.allocateDirect(total).order(ByteOrder.nativeOrder());
			for (byte[] b : verts.get(layer)) {
				v.put(b);
			}
			v.flip();
			ByteBuffer ib = null;
			List<int[]> il = idx.get(layer);
			if (il != null) {
				int n = 0;
				for (int[] a : il) {
					n += a.length;
				}
				ib = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder());
				for (int[] a : il) {
					for (int k : a) {
						ib.putInt(k);
					}
				}
				ib.flip();
			}
			out.put(layer, new Layer(layer, v, vertexSize.get(layer), ib, secs.get(layer)));
		}
		return new Result(dev.orbital.orrery.OrCopyPlan.key(chunk.cx, chunk.cz), chunk.version, out, meshed, System.nanoTime() - t0);
	}
}
