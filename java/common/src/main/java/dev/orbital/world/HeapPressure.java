package dev.orbital.world;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import javax.management.NotificationEmitter;
import javax.management.openmbean.CompositeData;

/**
 * Whether the Java heap is short (2026-12-03, the low-spec round): what is left in use right after each collection, against the
 * heap's maximum. On a small heap (a launcher's 2 GB) with a big strike's land going in, the game, Sodium and Distant Horizons take
 * the changed chunks in faster than the collector can free the last ones, the heap fills with what is still live, and G1 falls back
 * to full collections (150-300 ms stutters, docs/round-2026-12-03-lowspec/lowspec.md). While it is short the heavier lasers' plates
 * say so (WheelScreen, PcFit) and LaserResidency keeps only the chosen laser's effects. With `-Dorbital.heap.pace=on` the strikes'
 * block edits are also paced as while the frames run long (`BlockEdits`, `Pace`: the same edits, in the same order, spread over
 * more ticks; urgent edits and the land behind a hold not slowed): off by default, as it did not help where measured.
 *
 * Short once a collection leaves over ON of the maximum in use, until one leaves under OFF. Read from the collectors' own
 * notifications (any collector: G1, ZGC, Shenandoah, Parallel), so it costs nothing between collections. `-Dorbital.heap.watch=off`
 * never reports it short; `-Dorbital.heap.on=0.75 -Dorbital.heap.off=0.6` set the bounds.
 *
 * The port's own. Callers: `OrbitalMod` (`start`), `BlockEdits`, `client/wheel/WheelScreen`, `client/LaserResidency`; `LowSpecTest`.
 */
public final class HeapPressure {
	private HeapPressure() {}

	public static final boolean ENABLED = !"off".equals(System.getProperty("orbital.heap.watch"));
	/**
	 * Whether a short heap also paces the block edits (`-Dorbital.heap.pace=on`; off by default): measured on the Supervolcano at a
	 * 2 GB heap it did not help, since the same edits spread over more ticks make more light batches, each copying the light
	 * engine's section maps (docs/round-2026-12-03-lowspec/lowspec.md).
	 */
	public static final boolean PACE = "on".equals(System.getProperty("orbital.heap.pace"));
	static final double ON = Double.parseDouble(System.getProperty("orbital.heap.on", "0.75"));
	static final double OFF = Double.parseDouble(System.getProperty("orbital.heap.off", "0.6"));

	private static volatile boolean short_;
	/** The share of the maximum in use after the last collection (NaN before the first), and the most seen. */
	private static volatile double last = Double.NaN, most;
	/** When it last went short (System.nanoTime), and how many times. */
	private static volatile long since = Long.MIN_VALUE;
	private static volatile int times;
	private static boolean started;

	/** Listen to the collectors (once; from the mod's start). */
	public static synchronized void start() {
		if (started || !ENABLED) {
			return;
		}
		started = true;
		long max = Runtime.getRuntime().maxMemory();
		if (max <= 0 || max == Long.MAX_VALUE) {
			return;
		}
		try {
			for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
				if (gc instanceof NotificationEmitter em) {
					em.addNotificationListener((n, hb) -> {
						if (!"com.sun.management.gc.notification".equals(n.getType()) || !(n.getUserData() instanceof CompositeData cd)) {
							return;
						}
						try {
							CompositeData info = (CompositeData) cd.get("gcInfo");
							long used = 0;
							for (Object o : ((javax.management.openmbean.TabularData) info.get("memoryUsageAfterGc")).values()) {
								CompositeData row = (CompositeData) o;
								String pool = (String) row.get("key");
								if (heapPool(pool)) {
									used += MemoryUsage.from((CompositeData) row.get("value")).getUsed();
								}
							}
							seen(used / (double) Runtime.getRuntime().maxMemory());
						} catch (RuntimeException e) {
							// (a collector that says it otherwise: not judged)
						}
					}, null, null);
				}
			}
		} catch (RuntimeException | LinkageError e) {
			// (no notifications here: never short)
		}
	}

	/** The pools that are the Java heap (not metaspace or the code cache). */
	static boolean heapPool(String name) {
		String n = name.toLowerCase(java.util.Locale.ROOT);
		return !(n.contains("metaspace") || n.contains("code") || n.contains("compressed class"));
	}

	/** A collection left `share` of the maximum in use. Plain, for the tests. */
	static void seen(double share) {
		last = share;
		most = Math.max(most, share);
		if (!short_ && share > ON) {
			short_ = true;
			since = System.nanoTime();
			times++;
		} else if (short_ && share < OFF) {
			short_ = false;
		}
	}

	/** Whether the heap is short now. */
	public static boolean isShort() {
		return ENABLED && short_;
	}

	/** Whether it has been short in the last `seconds`. */
	public static boolean shortWithin(double seconds) {
		return isShort() || (times > 0 && System.nanoTime() - since < (long) (seconds * 1e9));
	}

	/** For the logs and `mcctl memory`. */
	public static String describe() {
		return String.format(java.util.Locale.ROOT, "heap after the last collection %.0f%% of %d MiB (most %.0f%%), short %b (%d times)", last * 100,
			Runtime.getRuntime().maxMemory() >> 20, most * 100, isShort(), times);
	}

	/** TEST HOOK: forget everything. */
	static void reset() {
		short_ = false;
		last = Double.NaN;
		most = 0;
		since = Long.MIN_VALUE;
		times = 0;
	}
}
