package dev.orbital.client;

import dev.orbital.client.platform.ClientEvents;
import dev.orbital.world.BlockEdits;

/**
 * Tells the block-edit pacing how long the frames are (single player: the integrated server lives in this process, and what
 * a strike's edits cost the player is the frame they make long). Call `FramePace.register()` once from the client's
 * initialiser.
 */
public final class FramePace {
	private FramePace() {}

	private static long last;
	private static boolean registered;

	public static void register() {
		if (registered) {
			return;
		}
		registered = true;
		ClientEvents.LEVEL_END_MAIN.register((gameRenderer, levelState) -> frame());
	}

	/** The last frames' lengths, ns, and when each ended: for measuring (the control channel's `frames`, tools/mcctl.py). */
	private static final int KEPT = 4096;
	private static final long[] LENGTH = new long[KEPT], ENDED = new long[KEPT];
	private static int at;

	private static void frame() {
		long now = System.nanoTime();
		if (last != 0) {
			BlockEdits.frame((now - last) / 1e9f);
			dev.orbital.worldeater.WeQuality.frame((now - last) / 1e9f); // (the World Eater's falling-block cap halves while the frames run long)
			dev.orbital.world.WorkerCap.frame((now - last) / 1e9f); // [server at scale] (the worker pool held only while the frames run long)
			LoadProbe.frame(now, now - last); // (for measuring only: -Dorbital.loadprobe)
			Prof.frame(now - last); // (for measuring: a flight recording's frames, tools/sweep/spikes-table.py)
			synchronized (LENGTH) {
				LENGTH[at] = now - last;
				ENDED[at] = now;
				at = (at + 1) % KEPT;
			}
		}
		last = now;
	}

	/**
	 * The frames of the last `seconds` (the world's, as they were drawn): how many, and their lengths' mean, median, 95th
	 * percentile and longest, ms. For measuring: `frames N avg A p50 B p95 C max D`.
	 */
	public static String stats(double seconds) {
		long from = System.nanoTime() - (long) (seconds * 1e9);
		long[] got = new long[KEPT];
		int n = 0;
		synchronized (LENGTH) {
			for (int i = 0; i < KEPT; i++) {
				if (ENDED[i] >= from && LENGTH[i] > 0) {
					got[n++] = LENGTH[i];
				}
			}
		}
		if (n == 0) {
			return "frames 0";
		}
		java.util.Arrays.sort(got, 0, n);
		long sum = 0;
		for (int i = 0; i < n; i++) {
			sum += got[i];
		}
		return String.format(java.util.Locale.ROOT, "frames %d avg %.1f p50 %.1f p95 %.1f max %.1f", n, sum / 1e6 / n, got[n / 2] / 1e6,
				got[Math.min(n - 1, (int) (n * 0.95))] / 1e6, got[n - 1] / 1e6);
	}
}
