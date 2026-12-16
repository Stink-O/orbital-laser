package dev.orbital.client.copy;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.DynamicGpuData;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;

/**
 * The copy's meshes on the card, and how they are drawn (job W2). A chunk's mesh is one vertex buffer a layer (every section's vertices in
 * it, one draw a section: the game's own way of drawing a section, {@code ChunkSectionsToRender.DrawSeparate}, with the same terrain
 * pipelines, so the world warp takes them as it takes the game's own), and for the translucent layer an index buffer with the sorted
 * quads. The sections' per-draw numbers (their origin, how far they have faded in) go in a uniform buffer of the copy's own, written each
 * frame for the sections that are in view ({@link #prepare}), as the game writes its own; the game's dynamic storage for them is left alone
 * (it is made again when the game changes how it draws, and mine would be closed with it).
 */
final class CopyGpu {
	private CopyGpu() {}

	/** One section's draw in one layer. */
	record Piece(GpuBuffer vb, GpuBuffer ib, int baseVertex, int firstIndex, int indexCount, int x, int y, int z) {}

	/** A chunk's mesh as uploaded: a layer's buffers a {@link #step}, so that one frame never makes all of a big chunk's (the driver's stalls were 5 to 16 ms for one). */
	static final class Shown {
		final long key;
		final int version;
		final Map<ChunkSectionLayer, List<Piece>> pieces = new EnumMap<>(ChunkSectionLayer.class);
		final List<GpuBuffer> buffers = new ArrayList<>();
		final long bytes;
		final int sections;
		int maxIndexCount;
		private final java.util.Iterator<CopyMesher.Layer> todo;
		private final int cx, cz;

		Shown(CopyMesher.Result r) {
			this.key = r.key();
			this.version = r.version();
			this.bytes = r.bytes();
			this.sections = r.sections();
			this.cx = dev.orbital.orrery.OrCopyPlan.keyX(key);
			this.cz = dev.orbital.orrery.OrCopyPlan.keyZ(key);
			this.todo = r.layers().values().iterator();
		}

		/** Whether every layer is on the card. */
		boolean done() {
			return !todo.hasNext();
		}

		/** Uploads the next layer's buffers; the bytes made. */
		int step() {
			CopyMesher.Layer l = todo.next();
			var device = RenderSystem.getDevice();
			GpuBuffer vb = device.createBuffer(() -> "orbital copy vertices " + cx + "," + cz, GpuBuffer.USAGE_VERTEX, l.vertices());
			buffers.add(vb);
			GpuBuffer ib = null;
			if (l.indices() != null) {
				ib = device.createBuffer(() -> "orbital copy indices " + cx + "," + cz, GpuBuffer.USAGE_INDEX, l.indices());
				buffers.add(ib);
			}
			List<Piece> list = new ArrayList<>(l.secs().size());
			for (CopyMesher.Sec s : l.secs()) {
				list.add(new Piece(vb, ib, s.baseVertex(), Math.max(s.firstIndex(), 0), s.indexCount(), cx << 4, s.sy() << 4, cz << 4));
				if (ib == null) {
					maxIndexCount = Math.max(maxIndexCount, s.indexCount());
				}
			}
			pieces.put(l.layer(), list);
			return l.bytes();
		}

		void close() {
			for (GpuBuffer b : buffers) {
				b.close();
			}
			buffers.clear();
			pieces.clear();
		}
	}

	/**
	 * A few buffers made and let go at once, ahead of the first real upload (the strike's announcement): the card's driver was slow with its first ones (4 to 9 ms
	 * for 200 KB, in the first frames that uploaded), as it grows its memory for them. Returns how long it took, ms.
	 */
	static double warm() {
		long t0 = System.nanoTime();
		var device = RenderSystem.getDevice();
		java.nio.ByteBuffer data = java.nio.ByteBuffer.allocateDirect(256 << 10);
		GpuBuffer[] made = new GpuBuffer[WARM_BUFFERS];
		for (int i = 0; i < made.length; i++) {
			made[i] = device.createBuffer(() -> "orbital copy warm-up", GpuBuffer.USAGE_VERTEX, data.duplicate());
		}
		for (GpuBuffer b : made) {
			b.close();
		}
		// (and the draws' uniform storage, which the first frame that drew took 31 ms to make)
		if (storage == null) {
			storage = new DynamicGpuDataStorageMapped<>("orbital copy chunk sections", DynamicGpuData.CHUNK_SECTION_UBO_SIZE, GpuBuffer.USAGE_UNIFORM, 256);
		}
		return (System.nanoTime() - t0) / 1e6;
	}

	private static final int WARM_BUFFERS = Integer.getInteger("orbital.orrery.copy.warm", 8);

	/** What to draw this frame, as prepared. */
	static final class Frame {
		final Map<ChunkSectionLayer, List<RenderPass.Draw<GpuBufferSlice[]>>> draws = new EnumMap<>(ChunkSectionLayer.class);
		GpuBufferSlice[] slices = new GpuBufferSlice[0];
		int drawn, sections;
	}

	/** A piece that is to be drawn this frame, and how far it has faded in. */
	record Visible(Piece piece, ChunkSectionLayer layer, float visibility) {}

	private static DynamicGpuDataStorageMapped<DynamicGpuData.ChunkSectionInfo> storage;

	/** Writes the uniforms of this frame's pieces and makes their draws. Render thread; once a frame (the first draw asks). */
	static Frame prepare(List<Visible> visible) {
		Frame f = new Frame();
		if (visible.isEmpty()) {
			return f;
		}
		if (storage == null) {
			storage = new DynamicGpuDataStorageMapped<>("orbital copy chunk sections", DynamicGpuData.CHUNK_SECTION_UBO_SIZE, GpuBuffer.USAGE_UNIFORM, 256);
		}
		DynamicGpuData.ChunkSectionInfo[] infos = new DynamicGpuData.ChunkSectionInfo[visible.size()];
		for (int i = 0; i < infos.length; i++) {
			Visible v = visible.get(i);
			infos[i] = new DynamicGpuData.ChunkSectionInfo(v.piece().x(), v.piece().y(), v.piece().z(), v.visibility());
		}
		f.slices = storage.writeData(infos);
		for (int i = 0; i < infos.length; i++) {
			Visible v = visible.get(i);
			Piece p = v.piece();
			final int at = i;
			f.draws.computeIfAbsent(v.layer(), l -> new ArrayList<>()).add(new RenderPass.Draw<GpuBufferSlice[]>(0, p.vb(), p.ib(), p.ib() == null ? null : IndexType.INT, p.firstIndex(),
					p.indexCount(), p.baseVertex(), (slices, uploader) -> uploader.setUniform("ChunkSection", slices[at])));
		}
		f.drawn = infos.length;
		return f;
	}

	/** Draws a layer's pieces into the pass (its pipeline set, its uniforms bound by the game's own call). */
	static void draw(Frame f, ChunkSectionLayer layer, RenderPass pass) {
		List<RenderPass.Draw<GpuBufferSlice[]>> list = f.draws.get(layer);
		if (list == null || list.isEmpty()) {
			return;
		}
		RenderSystem.AutoStorageIndexBuffer auto = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
		pass.drawMultipleIndexed(list, auto.getBuffer(), auto.type(), List.of("ChunkSection"), f.slices);
	}

	/** After the frame, outside every pass: the storage moves on. */
	static void frameEnd() {
		if (storage != null) {
			storage.endFrame();
		}
	}

	/** Makes sure the game's sequential quad indices reach {@code indexCount} (outside any pass). */
	static void indices(int indexCount) {
		if (indexCount > 0) {
			RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).getBuffer(indexCount);
		}
	}

	static void close() {
		if (storage != null) {
			storage.close();
			storage = null;
		}
	}
}
