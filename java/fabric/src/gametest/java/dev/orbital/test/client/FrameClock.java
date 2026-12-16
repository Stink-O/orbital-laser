package dev.orbital.test.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.GpuQueryPool;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;

/**
 * TEST ONLY. Times every frame the client draws: its CPU time (GameRenderer.render, start to end) and, through the GPU's
 * timestamp queries (either backend), the GPU time of the whole frame and of the strike passes alone (StrikeShader.run). Read
 * back a few frames late, as the GPU finishes them. FrameClockMixin calls the hooks.
 */
public final class FrameClock {
	private FrameClock() {}

	/**
	 * One frame: CPU ms, GPU ms of the frame, GPU ms of the strike passes (NaN when not known), and the strike's clock then; the wall time since
	 * the frame before it began (what a player sees as the frame's length; NaN for the first) and what {@link #probe} said as it ended (null: no probe).
	 */
	public record Frame(double cpuMs, double gpuMs, double passGpuMs, float strikeSeconds, double wallMs, String probe) {}

	/** A line for each frame, asked as the frame ends on the render thread (the Orrery's hold: its clock, whether it holds, the meshes taken), or null. */
	public static volatile java.util.function.Supplier<String> probe;
	/** Run on the render thread as each frame ends, after its numbers are taken (a per-frame screenshot, FrameShots). */
	public static volatile Runnable afterFrame;

	private static final int RING = 16;
	private static final int STAMPS = 4; // frame start, passes start, passes end, frame end
	private static GpuQueryPool pool;
	private static boolean broken;
	private static final long[] cpuStart = new long[RING];
	private static final double[] cpuMs = new double[RING];
	private static final float[] clock = new float[RING];
	private static final double[] wallMs = new double[RING];
	private static final String[] probed = new String[RING];
	private static long lastStart;
	private static final boolean[] pending = new boolean[RING];
	private static final boolean[] passDrawn = new boolean[RING];
	private static long frame;
	private static volatile boolean on;
	/** The strike's clock as the test sees it (seconds since it fired; negative before). */
	public static volatile float strikeSeconds = -1f;
	private static final List<Frame> FRAMES = new ArrayList<>();

	public static synchronized void start() {
		FRAMES.clear();
		on = true;
	}

	public static synchronized List<Frame> stop() {
		on = false;
		return new ArrayList<>(FRAMES);
	}

	/** The frames recorded so far (and keeps recording). */
	public static synchronized List<Frame> snapshot() {
		return new ArrayList<>(FRAMES);
	}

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
			System.out.println("[orbital-ctest] GPU timestamps unavailable: " + t);
		}
	}

	public static void frameStart() {
		int i = (int) (frame % RING);
		if (pending[i]) {
			collect(i, true);
		}
		cpuStart[i] = System.nanoTime();
		wallMs[i] = lastStart == 0 ? Double.NaN : (cpuStart[i] - lastStart) / 1e6;
		lastStart = cpuStart[i];
		passDrawn[i] = false;
		clock[i] = strikeSeconds;
		stamp(0);
	}

	public static void passStart() {
		passDrawn[(int) (frame % RING)] = true;
		stamp(1);
	}

	public static void passEnd() {
		stamp(2);
	}

	public static void frameEnd() {
		int i = (int) (frame % RING);
		stamp(3);
		cpuMs[i] = (System.nanoTime() - cpuStart[i]) / 1e6;
		java.util.function.Supplier<String> pr = probe;
		probed[i] = pr == null ? null : pr.get();
		pending[i] = true;
		frame++;
		// (the frame drawn RING / 2 ago is surely done by now: take it in)
		int old = (int) ((frame + RING / 2) % RING);
		if (pending[old]) {
			collect(old, false);
		}
		Runnable after = afterFrame;
		if (after != null) {
			after.run();
		}
	}

	private static void collect(int i, boolean force) {
		double gpu = Double.NaN, pass = Double.NaN;
		if (!broken && pool != null) {
			// (only the slots this frame wrote: reading one never written is a GL error, "query object not found")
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
		if (on) {
			synchronized (FrameClock.class) {
				FRAMES.add(new Frame(cpuMs[i], gpu, pass, clock[i], wallMs[i], probed[i]));
			}
		}
	}
}
