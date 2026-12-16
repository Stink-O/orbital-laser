package dev.orbital.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.GpuQueryPool;
import java.util.Arrays;
import java.util.Locale;
import java.util.OptionalLong;

/**
 * For measuring only (off unless `tools/mcctl.py gpu on`): the graphics card's time over each whole frame (GameRenderer.render,
 * start to end) and over the strike passes in it (StrikeShader.run), by the device's own timestamp queries (either backend, as
 * the client test's FrameClock), read back a few frames late and never waited for; and the render thread's time over the frame
 * (cpu). `stats(seconds)` gives the last seconds'
 * frames: how many, their mean, median, 95th percentile and longest, for the frame and for the passes (frames with passes only).
 * GameRendererMixin and StrikeShader call the hooks; each is one volatile read while off.
 */
public final class GpuFrames {
	private GpuFrames() {}

	public static volatile boolean on;
	/**
	 * [auto] Also on while the Fold's smoothing measures its strike (warp/FoldAuto, Fold round 2): each frame tagged with its strike and
	 * clock as it begins, and its card time handed to FoldAuto as it comes back. Off between Folds.
	 */
	public static volatile boolean want;

	private static final int RING = 16;
	private static final int STAMPS = 4; // frame start, passes start, passes end, frame end
	private static GpuQueryPool pool;
	private static boolean broken;
	private static final boolean[] pending = new boolean[RING];
	private static final long[] tag = new long[RING];
	private static final boolean[] passDrawn = new boolean[RING];
	private static long frame;
	private static boolean inFrame;
	private static long cpuStart;
	private static final double[] cpuMs = new double[RING];

	/** Taken in: each frame's GPU ms, its passes' GPU ms (NaN: none drawn), and when it was taken in (ns). */
	private static final int KEPT = 8192;
	private static final double[] GPU = new double[KEPT], PASS = new double[KEPT], CPU = new double[KEPT];
	private static final long[] AT = new long[KEPT];
	private static int at;

	private static void stamp(int k) {
		if (broken) {
			return;
		}
		try {
			if (pool == null) {
				pool = RenderSystem.getDevice().createTimestampQueryPool(RING * STAMPS);
			}
			RenderSystem.getDevice().createCommandEncoder().writeTimestamp(pool, (int) (frame % RING) * STAMPS + k);
		} catch (Throwable t) {
			broken = true;
			dev.orbital.OrbitalMod.LOGGER.warn("orbital: GPU timestamps unavailable: {}", t.toString());
		}
	}

	public static void frameStart() {
		if (!(on || want) || broken) {
			return;
		}
		int i = (int) (frame % RING);
		if (pending[i]) {
			collect(i, true);
		}
		tag[i] = want ? dev.orbital.client.warp.FoldAuto.tag() : Long.MIN_VALUE;
		passDrawn[i] = false;
		inFrame = true;
		cpuStart = System.nanoTime();
		if (trace != null) {
			startNs[i] = cpuStart;
			clockAt[i] = dev.orbital.client.warp.WorldWarp.source() != null ? dev.orbital.client.warp.WorldWarp.paramsClock() : Float.NaN;
		}
		stamp(0);
	}

	public static void passStart() {
		if (!inFrame) {
			return;
		}
		passDrawn[(int) (frame % RING)] = true;
		stamp(1);
	}

	public static void passEnd() {
		if (!inFrame) {
			return;
		}
		stamp(2);
	}

	public static void frameEnd() {
		if (!inFrame) {
			return;
		}
		inFrame = false;
		int i = (int) (frame % RING);
		stamp(3);
		cpuMs[i] = (System.nanoTime() - cpuStart) / 1e6;
		pending[i] = true;
		frame++;
		// (the frame drawn RING / 2 ago is surely done by now: take it in)
		int old = (int) ((frame + RING / 2) % RING);
		if (pending[old]) {
			collect(old, false);
		}
	}

	private static void collect(int i, boolean force) {
		double gpu = Double.NaN, pass = Double.NaN;
		if (!broken && pool != null) {
			// (only the slots this frame wrote: reading one never written is a GL error)
			OptionalLong a = pool.getValue(i * STAMPS), d = pool.getValue(i * STAMPS + 3);
			if (a.isPresent() && d.isPresent()) {
				gpu = (d.getAsLong() - a.getAsLong()) / 1e6;
			} else if (!force) {
				return; // not done yet: try again next frame
			}
			if (passDrawn[i]) {
				OptionalLong b = pool.getValue(i * STAMPS + 1), c = pool.getValue(i * STAMPS + 2);
				if (b.isPresent() && c.isPresent()) {
					pass = (c.getAsLong() - b.getAsLong()) / 1e6;
				}
			}
		}
		pending[i] = false;
		if (Double.isNaN(gpu)) {
			return;
		}
		if (tag[i] != Long.MIN_VALUE) {
			dev.orbital.client.warp.FoldAuto.gpu(tag[i], gpu);
		}
		java.io.PrintWriter w = trace;
		if (w != null) {
			w.printf(Locale.ROOT, "F %d %.3f %.2f %.2f %.2f%s%n", startNs[i], clockAt[i], gpu, pass, cpuMs[i],
					GpuSpans.last("farland", "t0", "t1", "t2", "full", "join", "half"));
		}
		synchronized (GPU) {
			GPU[at] = gpu;
			PASS[at] = pass;
			CPU[at] = cpuMs[i];
			AT[at] = System.nanoTime();
			at = (at + 1) % KEPT;
		}
	}

	// ---- for measuring (Fold round 2, `after`): every frame taken in, written to a file (`mcctl gpu trace FILE|off`) ----
	private static volatile java.io.PrintWriter trace;
	private static final long[] startNs = new long[RING];
	private static final float[] clockAt = new float[RING];

	/**
	 * Starts (or with "off" ends) the trace: a line a frame as its card time comes back, `F startNs clock gpuMs passMs cpuMs` then the
	 * spans' last readings (farland t0 t1 t2 full join half; they lag a frame or two). The clock is the warp's (the Fold's), NaN with
	 * none. Turns the timestamps on. Render thread.
	 */
	public static synchronized String trace(String file) {
		if (trace != null) {
			trace.close();
			trace = null;
		}
		if (file == null || file.equals("off")) {
			return "ok trace off";
		}
		try {
			java.io.PrintWriter w = new java.io.PrintWriter(java.nio.file.Files.newBufferedWriter(java.nio.file.Path.of(file)));
			w.println("# F startNs clock gpu pass cpu farland t0 t1 t2 full join half");
			on = true;
			trace = w;
			return "ok trace " + file;
		} catch (java.io.IOException e) {
			return "error " + e;
		}
	}

	/** `gpu N avg A p50 B p95 C max D pass N ... cpu N ...` over the frames taken in during the last `seconds`. */
	public static String stats(double seconds) {
		long from = System.nanoTime() - (long) (seconds * 1e9);
		double[] g = new double[KEPT], p = new double[KEPT], c = new double[KEPT];
		int ng = 0, np = 0;
		synchronized (GPU) {
			for (int i = 0; i < KEPT; i++) {
				if (AT[i] >= from && AT[i] != 0) {
					c[ng] = CPU[i];
					g[ng++] = GPU[i];
					if (!Double.isNaN(PASS[i])) {
						p[np++] = PASS[i];
					}
				}
			}
		}
		return "gpu " + describe(g, ng) + " pass " + describe(p, np) + " cpu " + describe(c, ng);
	}

	private static String describe(double[] v, int n) {
		if (n == 0) {
			return "0 avg 0 p50 0 p95 0 max 0";
		}
		Arrays.sort(v, 0, n);
		double sum = 0;
		for (int i = 0; i < n; i++) {
			sum += v[i];
		}
		return String.format(Locale.ROOT, "%d avg %.2f p50 %.2f p95 %.2f max %.2f", n, sum / n, v[n / 2], v[Math.min(n - 1, (int) (n * 0.95))], v[n - 1]);
	}
}
