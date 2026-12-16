package dev.orbital.client.copy;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.orbital.client.warp.WarpCull;
import dev.orbital.client.warp.WarpRender;
import dev.orbital.client.warp.WorldWarp;
import dev.orbital.orrery.OrCopyNet;
import dev.orbital.orrery.OrCopyPlan;
import dev.orbital.orrery.OrGeo;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The Orrery's saved copy of the land, the client's half (job W2): the chunks of the strike's disc the server sent ({@code OrCopyServer}) because
 * this client has not got them (the target is far off, or the render distance is small), meshed by the game's own section compiler
 * ({@link CopyMesher}) and drawn in the terrain's own layers with the terrain's own pipelines, which the world warp swaps for its own
 * ({@code WarpRender.swap}), so a copied island flies exactly as a loaded one does and is the game's own land: its underside, its textures,
 * its light. The real chunks and Sodium are never touched; Distant Horizons' far land and the port's own are clipped where the copy stands
 * ({@link #clip}).
 *
 * <p><b>A chunk's life.</b> It arrives ({@link #receive}) and is decoded on a worker thread; once it and the chunks round it have come and
 * settled (or a moment has passed), it is meshed on a worker thread, uploaded a few at a time on the render thread, and shown. A chunk
 * the client then loads for real is hidden from {@link #HAND_OVER_MS} after it is first seen (its sections have been meshed by then), and
 * shown again if the client lets it go. A newer copy of a chunk (the land changed, the server sends it again) replaces the shown one on the
 * frame it is ready, except from the strike's hold until the swap ({@code OrHold}): then it waits, and every chunk with one waiting takes it on
 * the frame the hold lets go, as the real sections do.
 *
 * <p><b>After the strike</b> the copy stays {@link #TAIL_S} seconds, until Distant Horizons and the far land have the new land (told of the
 * chunks the strike changed: {@code DhLod}), and then fades out over {@link #FADE_OUT_S}. A strike stopped, the world left or another
 * dimension: it goes at once.
 *
 * <p>Off with {@code -Dorbital.orrery.copy=off}, under an Iris shader pack (the warp is off there), and for a client with no strike of the
 * Orrery that cuts the land. All of it on the render thread but the decoding and the meshing.
 */
public final class CopyClient {
	private CopyClient() {}

	public static final boolean ON = dev.orbital.orrery.OrCopyServer.ON;
	/** The seconds the copy stays after the strike. */
	public static final double TAIL_S = Double.parseDouble(System.getProperty("orbital.orrery.copy.tail", "75"));
	public static final double FADE_OUT_S = 4.0;
	/** A real chunk's copy is hidden this long after the chunk is first seen: its sections are meshed by then. */
	public static final int HAND_OVER_MS = Integer.getInteger("orbital.orrery.copy.handover", 1200);
	/** The fade-in of a section first shown, seconds (the game's own chunk fade, which blends to the fog's colour). */
	private static final double FADE_IN_S = 0.6;
	/** A chunk waits this long after the last chunk round it came in before it is meshed, and at most this long for the ones that have not. */
	private static final int SETTLE_MS = 250, WAIT_MS = 1500;
	/** What a frame uploads at most, bytes, and the jobs in flight. */
	private static final int UPLOAD_BYTES = 3 << 20, JOBS = 4;
	/** A frame stops taking meshes up after this long (the first is always taken): the render thread's share of a frame, ns. */
	private static final long UPLOAD_NS = 2_500_000L;
	/** How long a frozen copy of a client chunk is used for the next meshing jobs, ns. */
	private static final long SNAP_NS = 4_000_000_000L;

	private static final class Entry {
		final long key;
		final int cx, cz;
		CopyChunk data;
		CopyGpu.Shown shown, pending;
		boolean dirty, meshing;
		long dirtySince, lastTouch;
		long realSince;
		long shownNs;
		boolean everShown, handed;

		Entry(long key) {
			this.key = key;
			this.cx = OrCopyPlan.keyX(key);
			this.cz = OrCopyPlan.keyZ(key);
		}

		boolean draws() {
			return data != null && OrCopyPlan.isDraw(data.flags);
		}
	}

	private static final class Session {
		final int strike;
		final ClientLevel level;
		final OrGeo geo;
		final double px, pz;
		final Long2ObjectOpenHashMap<Entry> entries = new Long2ObjectOpenHashMap<>();
		final ConcurrentLinkedQueue<CopyChunk> decoded = new ConcurrentLinkedQueue<>();
		final ConcurrentLinkedQueue<CopyMesher.Result> meshed = new ConcurrentLinkedQueue<>();
		final ConcurrentLinkedQueue<Long> failedKeys = new ConcurrentLinkedQueue<>();
		final java.util.concurrent.atomic.AtomicInteger decodeFailed = new java.util.concurrent.atomic.AtomicInteger();
		final ArrayDeque<Object[]> retired = new ArrayDeque<>();
		SectionCompiler compiler;
		Object compilerFor;
		int jobs, decoding;
		boolean holding, over;
		long overNs, startNs = System.nanoTime();
		int frameNo;
		CopyGpu.Frame frame;
		int frameFor = -1;
		int visibleSections;
		long bytesShown;
		// the numbers for the log
		long received, receivedBytes, meshedChunks, meshedSections, meshNanos, uploadedBytes, swaps, handedOver;
		double maxPumpMs, maxUploadMs, maxScheduleMs, maxCreateMs, maxCompilerMs, maxPrepareMs;
		long maxCreateBytes;
		/** A frame's own render-thread time for the copy (job W3): the pump, then the preparing of its draw; the most of their sum. */
		double framePumpMs, framePrepMs, maxFrameMs, warmMs;
		/** The buffers' creation by size (under 128 KB, to 512 KB, over): how many, their total and their longest, ms. */
		final int[] createN = new int[3];
		final double[] createSum = new double[3], createMax = new double[3];
		CompletableFuture<SectionCompiler> compilerJob;
		Object jobFor;
		/** The chunk whose mesh is being put on the card, a layer a frame (job W3). */
		CopyGpu.Shown upload;
		/** The frame's own parts, ns (job W3: what a slow frame was made of): the real-chunk scan, the uploads (and how many bytes), the swaps, the scheduling (and its compiler, its snaps). */
		long fScanNs, fUpNs, fUpBytes, fSwapNs, fSchedNs, fCompilerNs, fSnapNs;
		int slowLogged;
		/** Frozen copies of the client's own chunks beside the copy, kept a few seconds: the chunks round a chunk being meshed are the chunks round the next. */
		final Long2ObjectOpenHashMap<Object[]> snaps = new Long2ObjectOpenHashMap<>();

		Session(int strike, ClientLevel level, OrGeo geo) {
			this.strike = strike;
			this.level = level;
			this.geo = geo;
			this.px = geo.origin[0] + 0.5;
			this.pz = geo.origin[2] + 0.5;
		}
	}

	private static volatile Session session;

	// ---- the strike's life ---------------------------------------------------------------------------------------------------------

	/** An Orrery that cuts the land has been announced: a copy is made ready for it (the warp's terrain pipelines built ahead). Render thread. */
	public static void begin(int strike, OrGeo geo) {
		clear();
		Minecraft mc = Minecraft.getInstance();
		if (!ON || mc.level == null || WorldWarp.inShaderPack()) {
			return;
		}
		session = new Session(strike, mc.level, geo);
		// (the game's section compiler is made on a meshing thread, ahead: its classes are loaded then, not on the first frame that wants to mesh, which was 26 ms with Sodium, that never loads them)
		session.compilerJob = CopyMesher.compilerAsync(mc);
		session.jobFor = mc.getModelManager().getBlockStateModelSet();
		try {
			session.warmMs = CopyGpu.warm();
		} catch (Throwable t) {
			dev.orbital.OrbitalMod.LOGGER.warn("orbital: the Orrery's copy could not warm its buffers: {}", t.toString());
		}
		List<OrCopyNet.Chunk> early = new ArrayList<>(EARLY);
		EARLY.clear();
		for (OrCopyNet.Chunk c : early) {
			receive(c);
		}
		// (the vanilla terrain pipelines the copy is drawn with, seen once with the warp off, so that their warp versions are built before they are needed: with
		// Sodium the game's own never draw, so nothing else makes them)
		try {
			for (ChunkSectionLayer l : ChunkSectionLayer.values()) {
				WarpRender.prewarmOnly(l.pipeline(false), "orrery");
			}
		} catch (Throwable t) {
			dev.orbital.OrbitalMod.LOGGER.warn("orbital: the Orrery's copy could not ready its pipelines: {}", t.toString());
		}
	}

	/** The strike ended: the copy stays for its tail, or goes at once ({@code natural} false: it was stopped, or the land is not the new land). */
	public static void end(int strike, boolean natural) {
		Session s = session;
		if (s == null || s.strike != strike) {
			return;
		}
		if (!natural) {
			clear();
			return;
		}
		s.over = true;
		s.overNs = System.nanoTime();
		s.holding = false;
	}

	/** Everything the copy holds goes (a stop, a new world, the strike's tail over). Render thread. */
	public static void clear() {
		Session s = session;
		session = null;
		if (s == null) {
			return;
		}
		for (Entry e : s.entries.values()) {
			if (e.shown != null) {
				e.shown.close();
			}
			if (e.pending != null) {
				e.pending.close();
			}
		}
		while (!s.retired.isEmpty()) {
			((CopyGpu.Shown) s.retired.poll()[1]).close();
		}
		if (s.upload != null) {
			s.upload.close();
		}
		CopyMesher.shutdown();
		dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, String.format(Locale.ROOT,
				"orrery copy: let go: %d chunks received (%.1f MB), %d meshed (%d sections, %.0f ms of meshing), %.1f MB uploaded, %d swaps, %d handed over to real chunks, worst pump %.1f ms (uploads %.1f, one chunk's buffers %.1f for %d KB, scheduling %.1f, the compiler %.1f, prepare %.1f), worst frame of the copy's own %.1f ms (warm-up %.1f ms); buffers by size under 128 KB / to 512 KB / over: %d, %d, %d made, %.1f, %.1f, %.1f ms in all, %.1f, %.1f, %.1f ms the longest",
				s.received, s.receivedBytes / 1048576.0, s.meshedChunks, s.meshedSections, s.meshNanos / 1e6, s.uploadedBytes / 1048576.0, s.swaps, s.handedOver, s.maxPumpMs, s.maxUploadMs, s.maxCreateMs, s.maxCreateBytes >> 10, s.maxScheduleMs, s.maxCompilerMs, s.maxPrepareMs, s.maxFrameMs, s.warmMs,
				s.createN[0], s.createN[1], s.createN[2], s.createSum[0], s.createSum[1], s.createSum[2], s.createMax[0], s.createMax[1], s.createMax[2]));
	}

	public static boolean active() {
		return session != null;
	}

	/** Chunks that came before their strike's announcement was taken in (kept a moment, for the strike they are of). */
	private static final List<OrCopyNet.Chunk> EARLY = new ArrayList<>();
	private static long earlySince;

	/** A chunk of the copy came in (the packet's handler, the render thread). */
	public static void receive(OrCopyNet.Chunk c) {
		Session s = session;
		if (s == null) {
			if (ON && EARLY.size() < 600) {
				if (EARLY.isEmpty() || System.nanoTime() - earlySince > 20_000_000_000L) {
					EARLY.clear();
					earlySince = System.nanoTime();
				}
				EARLY.add(c);
			}
			return;
		}
		if (s.strike != c.strike()) {
			return;
		}
		s.received++;
		s.receivedBytes += c.approxBytes();
		s.decoding++;
		java.util.concurrent.CompletableFuture.supplyAsync(() -> CopyChunk.decode(s.level, c), CopyMesher.pool()).whenComplete((chunk, t) -> {
			if (t != null) {
				dev.orbital.OrbitalMod.LOGGER.warn("orbital: a chunk of the Orrery's copy could not be read: {}", String.valueOf(t));
				s.decodeFailed.incrementAndGet();
			} else {
				s.decoded.add(chunk);
			}
		});
	}

	// ---- the hold and the swap -------------------------------------------------------------------------------------------------------

	/**
	 * Each frame of the strike (OrClient, after the frame's hold is decided): {@code hold} whether the old land is held (a newer copy waits
	 * until it lets go), {@code warp} whether the world warp is on. The copy lets go on the frame the warp goes off after a hold.
	 */
	public static void frame(boolean hold, boolean warp) {
		Session s = session;
		if (s == null) {
			return;
		}
		s.holding = hold || (s.holding && warp);
	}

	/** Whether every chunk the server sent that the client knows of is meshed and uploaded, so that the swap can show them all at once. */
	public static boolean swapReady() {
		Session s = session;
		if (s == null) {
			return true;
		}
		if (s.decoding > 0 || s.jobs > 0 || !s.decoded.isEmpty() || !s.meshed.isEmpty() || s.upload != null) {
			return false;
		}
		for (Entry e : s.entries.values()) {
			if (e.dirty && e.draws() && !e.meshing) {
				return false;
			}
		}
		return true;
	}

	// ---- the frame ----------------------------------------------------------------------------------------------------------------

	/** The start of each frame, strike or none (StrikeShader.frameStart): takes in what the threads made, uploads, meshes, swaps. Render thread. */
	public static void frameStart() {
		Session s = session;
		if (s == null) {
			return;
		}
		long t0 = System.nanoTime();
		try {
			Minecraft mc = Minecraft.getInstance();
			if (mc.level != s.level || WorldWarp.inShaderPack()) {
				clear();
				return;
			}
			if (s.over && System.nanoTime() - s.overNs > (long) ((TAIL_S + FADE_OUT_S) * 1e9)) {
				clear();
				return;
			}
			s.frameNo++;
			pump(s, mc, t0);
		} catch (Throwable t) {
			dev.orbital.OrbitalMod.LOGGER.warn("orbital: the Orrery's copy stopped: {}", t.toString(), t);
			clear();
			return;
		}
		double ms = (System.nanoTime() - t0) / 1e6;
		s.framePumpMs = ms;
		s.framePrepMs = 0.0;
		s.maxPumpMs = Math.max(s.maxPumpMs, ms);
		if (ms > SLOW_MS && s.slowLogged < 30) {
			s.slowLogged++;
			dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, String.format(Locale.ROOT,
					"orrery copy: slow frame %d: %.1f ms on the render thread (real scan %.1f, uploads %.1f for %d KB, swaps %.1f, scheduling %.1f: its compiler %.1f, snaps %.1f)",
					s.frameNo, ms, s.fScanNs / 1e6, s.fUpNs / 1e6, s.fUpBytes >> 10, s.fSwapNs / 1e6, s.fSchedNs / 1e6, s.fCompilerNs / 1e6, s.fSnapNs / 1e6));
		}
	}

	/** A frame's own work for the copy over this long (ms) is logged with its parts. */
	private static final double SLOW_MS = Double.parseDouble(System.getProperty("orbital.orrery.copy.slow", "4"));

	/** After the frame, outside every pass. */
	public static void frameEnd() {
		Session s = session;
		if (s != null) {
			double total = s.framePumpMs + s.framePrepMs;
			if (total > s.maxFrameMs) {
				s.maxFrameMs = total;
			}
			if (s.framePrepMs > SLOW_MS && s.slowLogged < 30) {
				s.slowLogged++;
				dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, String.format(Locale.ROOT, "orrery copy: slow frame %d: %.1f ms preparing its draws (%d sections in view)", s.frameNo, s.framePrepMs, s.visibleSections));
			}
		}
		CopyGpu.frameEnd();
	}

	private static void pump(Session s, Minecraft mc, long now) {
		// the chunks decoded since last frame
		s.decoding -= s.decodeFailed.getAndSet(0);
		for (CopyChunk c; (c = s.decoded.poll()) != null;) {
			s.decoding--;
			long key = OrCopyPlan.key(c.cx, c.cz);
			Entry e = s.entries.computeIfAbsent(key, Entry::new);
			if (e.data != null && e.data.version >= c.version) {
				continue;
			}
			c.arrivedNs = now;
			e.data = c;
			touch(s, e, now);
		}
		// the real chunks beside them: seen, and handed over to after a moment
		long tScan = System.nanoTime();
		s.fUpNs = s.fUpBytes = s.fSwapNs = s.fSchedNs = s.fCompilerNs = s.fSnapNs = 0L;
		for (Entry e : s.entries.values()) {
			boolean real = s.level.getChunkSource().getChunk(e.cx, e.cz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) != null;
			if (real && e.realSince == 0L) {
				e.realSince = now;
			} else if (!real && e.realSince != 0L) {
				e.realSince = 0L;
			}
		}
		// the meshes made since last frame: uploaded, a few a frame
		long tUp = System.nanoTime();
		s.fScanNs = tUp - tScan;
		int budget = UPLOAD_BYTES;
		int maxIdx = 0;
		int ups = 0;
		// (a layer's buffers a step: the chunk in progress is finished first, then the next result taken)
		while (budget > 0 && (ups == 0 || System.nanoTime() - now < UPLOAD_NS)) {
			if (s.upload == null) {
				CopyMesher.Result r = s.meshed.poll();
				if (r == null) {
					break;
				}
				s.jobs--;
				Entry e = s.entries.get(r.key());
				s.meshedChunks++;
				s.meshedSections += r.sections();
				s.meshNanos += r.nanos();
				e.meshing = false;
				if (r.layers().isEmpty() && e.shown == null && e.pending == null && !e.everShown) {
					// (nothing to draw in this chunk: nothing to show, nothing to hide)
					continue;
				}
				s.upload = new CopyGpu.Shown(r);
			}
			ups++;
			int made = 0;
			if (!s.upload.done()) {
				long tNew = System.nanoTime();
				made = s.upload.step();
				double newMs = (System.nanoTime() - tNew) / 1e6;
				int bucket = made < (128 << 10) ? 0 : made < (512 << 10) ? 1 : 2;
				s.createN[bucket]++;
				s.createSum[bucket] += newMs;
				s.createMax[bucket] = Math.max(s.createMax[bucket], newMs);
				if (newMs > s.maxCreateMs) {
					s.maxCreateMs = newMs;
					s.maxCreateBytes = made;
				}
			}
			budget -= Math.max(made, 1);
			s.uploadedBytes += made;
			if (s.upload.done()) {
				CopyGpu.Shown up = s.upload;
				s.upload = null;
				maxIdx = Math.max(maxIdx, up.maxIndexCount);
				Entry e = s.entries.get(up.key);
				if (e.pending != null) {
					retire(s, e.pending);
				}
				e.pending = up;
			}
		}
		CopyGpu.indices(maxIdx);
		s.fUpNs = System.nanoTime() - tUp;
		s.fUpBytes = UPLOAD_BYTES - budget;
		s.maxUploadMs = Math.max(s.maxUploadMs, s.fUpNs / 1e6);
		for (Long k; (k = s.failedKeys.poll()) != null;) {
			s.jobs--;
			Entry e = s.entries.get(k);
			if (e != null) {
				e.meshing = false;
			}
		}
		// the meshes that wait: shown now, or when the hold lets go
		long tSw = System.nanoTime();
		boolean swapped = false;
		for (Entry e : s.entries.values()) {
			if (e.pending != null && (!s.holding || e.shown == null && !isExt(e))) {
				if (e.shown != null) {
					retire(s, e.shown);
					s.swaps++;
					swapped = true;
				}
				e.shown = e.pending;
				e.pending = null;
				e.shownNs = e.everShown ? e.shownNs : now;
				e.everShown = true;
			}
		}
		s.fSwapNs = System.nanoTime() - tSw;
		// the chunks to mesh: those that have settled, a few at a time
		if (s.jobs < JOBS && !s.over) {
			long tSc = System.nanoTime();
			schedule(s, mc, now);
			s.fSchedNs = System.nanoTime() - tSc;
			s.maxScheduleMs = Math.max(s.maxScheduleMs, s.fSchedNs / 1e6);
		}
		// meshes the card is done with
		while (!s.retired.isEmpty() && s.frameNo - (int) s.retired.peek()[0] > 3) {
			((CopyGpu.Shown) s.retired.poll()[1]).close();
		}
	}

	private static boolean isExt(Entry e) {
		return e.data != null && (e.data.flags & OrCopyPlan.F_EXT) != 0;
	}

	private static void retire(Session s, CopyGpu.Shown m) {
		s.retired.add(new Object[] {s.frameNo, m});
	}

	/** A chunk of the copy changed: it and the drawn chunks round it are to be meshed again. */
	private static void touch(Session s, Entry e, long now) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				Entry n = dx == 0 && dz == 0 ? e : s.entries.get(OrCopyPlan.key(e.cx + dx, e.cz + dz));
				if (n == null) {
					continue;
				}
				n.lastTouch = now;
				if (n.draws() && !n.dirty) {
					n.dirty = true;
					n.dirtySince = now;
				}
			}
		}
	}

	private static boolean known(Session s, int cx, int cz) {
		Entry n = s.entries.get(OrCopyPlan.key(cx, cz));
		if (n != null && n.data != null) {
			return true;
		}
		return !OrCopyPlan.covers(cx, cz, s.px, s.pz) || s.level.getChunkSource().getChunk(cx, cz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) != null;
	}

	private static void schedule(Session s, Minecraft mc, long now) {
		Object cur = mc.getModelManager().getBlockStateModelSet();
		if (s.compiler == null || s.compilerFor != cur) {
			long tC = System.nanoTime();
			if (s.compilerJob == null || s.jobFor != cur) {
				s.compilerJob = CopyMesher.compilerAsync(mc);
				s.jobFor = cur;
			}
			if (!s.compilerJob.isDone()) {
				return; // (a frame or two: the thread is making it)
			}
			try {
				s.compiler = s.compilerJob.join();
			} catch (RuntimeException ex) {
				s.compiler = CopyMesher.compiler(mc);
			}
			s.compilerJob = null;
			s.compilerFor = cur;
			s.fCompilerNs = System.nanoTime() - tC;
			s.maxCompilerMs = Math.max(s.maxCompilerMs, s.fCompilerNs / 1e6);
		}
		Vec3 cam = mc.gameRenderer.mainCamera().position();
		int started = 0, fresh = 0;
		for (Entry e : s.entries.values()) {
			if (s.jobs >= JOBS || started >= 1) {
				return;
			}
			if (!e.dirty || e.meshing || !e.draws()) {
				continue;
			}
			if ((now - e.lastTouch) / 1_000_000 < SETTLE_MS) {
				continue;
			}
			boolean all = true;
			for (int dx = -1; dx <= 1 && all; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					if (!known(s, e.cx + dx, e.cz + dz)) {
						all = false;
						break;
					}
				}
			}
			if (!all && (now - e.dirtySince) / 1_000_000 < WAIT_MS) {
				continue;
			}
			// (the client's own chunks beside this one are frozen on this thread, 24 palettes each: a frame takes only a few new ones, the job waits for the next)
			int need = 0;
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					long nk = OrCopyPlan.key(e.cx + dx, e.cz + dz);
					Entry n = s.entries.get(nk);
					Object[] c = s.snaps.get(nk);
					if ((n == null || n.data == null) && (c == null || now - (long) c[1] >= SNAP_NS)
							&& s.level.getChunkSource().getChunk(e.cx + dx, e.cz + dz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) != null) {
						need++;
					}
				}
			}
			if (fresh > 0 && fresh + need > 3) {
				continue;
			}
			fresh += need;
			CopyChunk[] copies = new CopyChunk[9];
			RealSnap[] reals = new RealSnap[9];
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					int i = dx + 1 + (dz + 1) * 3;
					Entry n = s.entries.get(OrCopyPlan.key(e.cx + dx, e.cz + dz));
					if (n != null && n.data != null) {
						copies[i] = n.data;
					} else {
						long nk = OrCopyPlan.key(e.cx + dx, e.cz + dz);
						Object[] c = s.snaps.get(nk);
						if (c != null && now - (long) c[1] < SNAP_NS) {
							reals[i] = (RealSnap) c[0];
						} else {
							LevelChunk real = s.level.getChunkSource().getChunk(e.cx + dx, e.cz + dz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false);
							if (real != null) {
								long tS = System.nanoTime();
								reals[i] = RealSnap.of(real, s.level.getMinSectionY());
								s.fSnapNs += System.nanoTime() - tS;
								s.snaps.put(nk, new Object[] {reals[i], now});
							} else {
								s.snaps.remove(nk);
							}
						}
					}
				}
			}
			e.dirty = false;
			e.meshing = true;
			s.jobs++;
			started++;
			CopyChunk data = e.data;
			final long key = e.key;
			CopyMesher.mesh(s.compiler, s.level, data, copies, reals, cam.x, cam.y, cam.z).whenComplete((r, t) -> {
				if (t != null) {
					dev.orbital.OrbitalMod.LOGGER.warn("orbital: a chunk of the Orrery's copy could not be meshed: {}", String.valueOf(t), t);
					s.failedKeys.add(key);
				} else {
					s.meshed.add(r);
				}
			});
		}
	}

	// ---- drawing ------------------------------------------------------------------------------------------------------------------

	/**
	 * The copy's pieces of {@code layers}, drawn into the terrain's pass after the game's own (the hook in {@code ChunkSectionsToRender.renderLayers},
	 * with the warp's numbers bound): the terrain pipeline of each layer, swapped for the warp's while the warp is on. The frame's pieces are
	 * picked once, by the frustum (and, in the warp's zone, by where the islands are).
	 */
	public static void draw(ChunkSectionLayer[] layers, RenderPass pass) {
		Session s = session;
		if (s == null || dbgNoDraw) {
			return;
		}
		try {
			if (s.frameFor != s.frameNo || s.frame == null) {
				long tP = System.nanoTime();
				s.frame = prepare(s);
				s.frameFor = s.frameNo;
				s.framePrepMs = (System.nanoTime() - tP) / 1e6;
				s.maxPrepareMs = Math.max(s.maxPrepareMs, s.framePrepMs);
			}
			for (ChunkSectionLayer layer : layers) {
				if (!s.frame.draws.containsKey(layer)) {
					continue;
				}
				RenderPipeline p = pipelineOf(layer);
				pass.setPipeline(RenderSystem.getCompiledPipeline(p));
				CopyGpu.draw(s.frame, layer, pass);
			}
		} catch (Throwable t) {
			dev.orbital.OrbitalMod.LOGGER.warn("orbital: the Orrery's copy could not be drawn and is left out: {}", t.toString(), t);
			clear();
		}
	}

	/**
	 * The copy's pieces of one layer, drawn after Sodium's own terrain pass of that layer (the hook in its {@code DefaultChunkRenderer.render}): Sodium
	 * draws a layer on its own, never through the game's {@code ChunkSectionsToRender.renderLayers}, so the uniforms the game's terrain pipelines read
	 * (the terrain transform, the block atlas, the lightmap) are not set in its pass and are set here, as the game's own drawing sets them.
	 */
	public static void drawStandalone(ChunkSectionLayer layer, RenderPass pass, com.mojang.renderpearl.api.textures.GpuSampler sampler,
			com.mojang.renderpearl.api.textures.GpuTextureView atlas) {
		Session s = session;
		if (s == null || dbgNoDraw) {
			return;
		}
		try {
			if (s.frameFor != s.frameNo || s.frame == null) {
				long tP = System.nanoTime();
				s.frame = prepare(s);
				s.frameFor = s.frameNo;
				s.framePrepMs = (System.nanoTime() - tP) / 1e6;
				s.maxPrepareMs = Math.max(s.maxPrepareMs, s.framePrepMs);
			}
			if (!s.frame.draws.containsKey(layer)) {
				return;
			}
			Minecraft mc = Minecraft.getInstance();
			var camState = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
			RenderSystem.bindDefaultUniforms(pass); // (Projection, Fog, Globals, Lighting: Sodium's pass may not hold the game's, which its own pipelines do not read)
			pass.setUniform("TerrainUniform", RenderSystem.getDynamicUniforms().writeTerrainTransform(new org.joml.Matrix4f(camState.viewRotationMatrix), atlas.getWidth(0), atlas.getHeight(0)));
			pass.setUniform("Sampler0", atlas, sampler);
			pass.setUniform("Sampler2", mc.gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(com.mojang.renderpearl.api.textures.FilterMode.LINEAR));
			RenderPipeline p = pipelineOf(layer);
			pass.setPipeline(RenderSystem.getCompiledPipeline(p));
			CopyGpu.draw(s.frame, layer, pass);
		} catch (Throwable t) {
			dev.orbital.OrbitalMod.LOGGER.warn("orbital: the Orrery's copy could not be drawn beside Sodium and is left out: {}", t.toString(), t);
			clear();
		}
	}

	/** The terrain pipeline of a layer: the warp's while the warp is on (`swap`), else the game's own (not through `swap`, which would build every warp's for it). */
	private static RenderPipeline pipelineOf(ChunkSectionLayer layer) {
		RenderPipeline base = layer.pipeline(false);
		return WorldWarp.active() ? WarpRender.swap(base) : base;
	}

	private static CopyGpu.Frame prepare(Session s) {
		Minecraft mc = Minecraft.getInstance();
		Frustum frustum = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState.cullFrustum;
		dev.orbital.orrery.OrReach.View view = (x, y, z, rad) -> frustum.isVisible(new AABB(x - rad, y - rad, z - rad, x + rad, y + rad, z + rad));
		boolean warp = WorldWarp.active();
		long now = System.nanoTime();
		double fadeOut = 1.0;
		if (s.over) {
			double since = (now - s.overNs) / 1e9 - TAIL_S;
			fadeOut = since <= 0.0 ? 1.0 : Math.max(0.0, 1.0 - since / FADE_OUT_S);
		}
		List<CopyGpu.Visible> visible = new ArrayList<>(1024);
		int sections = 0;
		for (Entry e : s.entries.values()) {
			CopyGpu.Shown m = e.shown;
			if (m == null) {
				continue;
			}
			if (dbgCx1 >= dbgCx0 && (e.cx < dbgCx0 || e.cx > dbgCx1 || e.cz < dbgCz0 || e.cz > dbgCz1)) {
				continue;
			}
			boolean real = e.realSince != 0L && (now - e.realSince) / 1_000_000 >= HAND_OVER_MS;
			if (real != e.handed) {
				e.handed = real;
				s.handedOver += real ? 1 : 0;
			}
			if (real) {
				continue;
			}
			double fade = Math.min(1.0, (now - e.shownNs) / 1e9 / FADE_IN_S);
			float vis = (float) Math.min(fade, fadeOut);
			for (var entry : m.pieces.entrySet()) {
				if ((dbgLayers >> entry.getKey().ordinal() & 1) == 0) {
					continue;
				}
				for (CopyGpu.Piece p : entry.getValue()) {
					if ((p.y() >> 4) < dbgSy0 || (p.y() >> 4) > dbgSy1) {
						continue;
					}
					if (shows(p, warp, frustum, view)) {
						visible.add(new CopyGpu.Visible(p, entry.getKey(), vis));
						sections++;
					}
				}
			}
		}
		s.visibleSections = sections;
		// (the translucent pieces far to near, as the game draws its own)
		Vec3 cam = mc.gameRenderer.mainCamera().position();
		visible.sort((a, b) -> {
			boolean ta = a.layer().translucent(), tb = b.layer().translucent();
			if (ta != tb) {
				return ta ? 1 : -1;
			}
			return ta ? Double.compare(d2(b.piece(), cam), d2(a.piece(), cam)) : 0;
		});
		return CopyGpu.prepare(visible);
	}

	private static double d2(CopyGpu.Piece p, Vec3 cam) {
		double dx = p.x() + 8.0 - cam.x, dy = p.y() + 8.0 - cam.y, dz = p.z() + 8.0 - cam.z;
		return dx * dx + dy * dy + dz * dz;
	}

	/** Whether a piece is in view: by the frustum where it lies, and (the warp on, in its zone) where the islands that take land from it are. */
	private static boolean shows(CopyGpu.Piece p, boolean warp, Frustum frustum, dev.orbital.orrery.OrReach.View view) {
		double x0 = p.x(), y0 = p.y(), z0 = p.z(), x1 = x0 + 16.0, y1 = y0 + 16.0, z1 = z0 + 16.0;
		if (warp && WarpCull.mayMove(x0, z0, x1, z1) && WarpCull.mayShow(x0, y0, z0, x1, y1, z1, view)) {
			return true;
		}
		return frustum.isVisible(new AABB(x0 - 2.0, y0 - 2.0, z0 - 2.0, x1 + 2.0, y1 + 2.0, z1 + 2.0));
	}

	// ---- where Distant Horizons' far land is left out --------------------------------------------------------------------------------------

	/** The chunks the mask covers: 22 by 22 round the target's chunk, from {@link #maskX0}, {@link #maskZ0} (the copy follows the land to 150 blocks out: 21 chunks across). */
	public static final int MASK = 22;
	private static final int[] BITS = new int[16];
	private static int maskX0, maskZ0;
	private static boolean maskOn;
	private static int maskFrame = -1;

	/**
	 * The chunks whose land the copy draws now, as a mask: 484 bits in 16 words (bit {@code (cz - z0) * 22 + (cx - x0)}), 32-bit words, and the chunk
	 * coordinates of its corner in {@code corner}. Distant Horizons' terrain shader discards its land where a bit is set ({@code WarpShaders.dhFragment}:
	 * the same land is drawn by the copy, in full), so the far land's sheets of an island, its stretched cliffs and its old ground under a pit do not
	 * show beside or through the copy. Null when no chunk is drawn. Render thread; made once a frame.
	 */
	public static int[] clipMask(int[] corner) {
		Session s = session;
		if (s == null || dbgNoClip) {
			return null;
		}
		if (maskFrame != s.frameNo) {
			maskFrame = s.frameNo;
			java.util.Arrays.fill(BITS, 0);
			maskX0 = (int) Math.floor(s.px / 16.0) - MASK / 2;
			maskZ0 = (int) Math.floor(s.pz / 16.0) - MASK / 2;
			maskOn = false;
			long now = System.nanoTime();
			for (Entry e : s.entries.values()) {
				if (e.shown == null || !e.draws() || e.handed || e.realSince != 0L) {
					continue;
				}
				int x = e.cx - maskX0, z = e.cz - maskZ0;
				if (x < 0 || x >= MASK || z < 0 || z >= MASK) {
					continue;
				}
				// (a chunk that has not yet faded in is left to the far land: it would show as a hole in the fog's colour)
				if ((now - e.shownNs) / 1e9 < FADE_IN_S) {
					continue;
				}
				int i = z * MASK + x;
				BITS[i >> 5] |= 1 << (i & 31);
				maskOn = true;
			}
		}
		if (!maskOn) {
			return null;
		}
		corner[0] = maskX0;
		corner[1] = maskZ0;
		return BITS;
	}

	/** Whether the copy draws some chunks now, so that Distant Horizons' land must be clipped even with the warp off (the strike's tail). */
	public static boolean clipsAlone() {
		return session != null && clipMask(new int[2]) != null;
	}

	// ---- for the tests and the log ----------------------------------------------------------------------------------------------------

	/** For a picture's diagnosis only (job W3, {@code mcctl copy noclip|nodraw on|off}): the far land's clip left out, the copy's own drawing left out. */
	public static volatile boolean dbgNoClip, dbgNoDraw;
	/** Likewise: only the chunks inside this rectangle (chunk coordinates, inclusive; {@code dbgCx1 < dbgCx0}: all) and only the layers whose ordinal bit is set in {@link #dbgLayers} are drawn. */
	public static volatile int dbgCx0, dbgCz0, dbgCx1 = -1, dbgCz1 = -1, dbgLayers = -1, dbgSy0 = -99, dbgSy1 = 99;

	/**
	 * A map of the clip's 22 by 22 chunks, north (low z) at the top, west (low x) at the left, one character a chunk: {@code #} drawn by the copy and clipped from
	 * the far land, {@code +} the same but its mesh has no piece of any layer (clipped, nothing drawn: the fault W3 looked for), {@code o} data of a chunk that draws
	 * but not shown (or not yet faded in, handed to a real chunk), {@code p} data of a pad chunk, {@code r} a real chunk of the client's with no copy, {@code .} none.
	 */
	public static String chunkGrid() {
		Session s = session;
		if (s == null) {
			return "none";
		}
		int[] corner = new int[2];
		boolean was = dbgNoClip;
		dbgNoClip = false;
		int[] bits = clipMask(corner);
		dbgNoClip = was;
		StringBuilder b = new StringBuilder("grid from chunk " + corner[0] + "," + corner[1] + " (block " + corner[0] * 16 + "," + corner[1] * 16 + ")\n");
		int x0 = (int) Math.floor(s.px / 16.0) - MASK / 2, z0 = (int) Math.floor(s.pz / 16.0) - MASK / 2;
		for (int z = 0; z < MASK; z++) {
			for (int x = 0; x < MASK; x++) {
				int cx = x0 + x, cz = z0 + z;
				Entry e = s.entries.get(OrCopyPlan.key(cx, cz));
				boolean real = s.level.getChunkSource().getChunk(cx, cz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) != null;
				int i = z * MASK + x;
				boolean in = bits != null && (bits[i >> 5] >> (i & 31) & 1) != 0;
				char c;
				if (in) {
					c = e != null && e.shown != null && e.shown.pieces.isEmpty() ? '+' : '#';
				} else if (e != null && e.data != null) {
					c = e.draws() ? 'o' : 'p';
				} else {
					c = real ? 'r' : '.';
				}
				b.append(c);
			}
			b.append('\n');
		}
		return b.toString();
	}

	/** One line: what the copy holds now. */
	public static String describe() {
		Session s = session;
		if (s == null) {
			return "copy none";
		}
		int shown = 0, pending = 0, real = 0, data = 0;
		long bytes = 0;
		for (Entry e : s.entries.values()) {
			data += e.data != null ? 1 : 0;
			shown += e.shown != null ? 1 : 0;
			pending += e.pending != null ? 1 : 0;
			real += e.realSince != 0L ? 1 : 0;
			bytes += e.shown != null ? e.shown.bytes : 0;
		}
		return String.format(Locale.ROOT, "copy chunks %d shown %d pending %d real %d meshed %d (%d sections) jobs %d decoding %d visible %d sections %.1f MB%s%s", data, shown, pending, real,
				s.meshedChunks, s.meshedSections, s.jobs, s.decoding, s.visibleSections, bytes / 1048576.0, s.holding ? " holding" : "", s.over ? " over" : "");
	}
}
