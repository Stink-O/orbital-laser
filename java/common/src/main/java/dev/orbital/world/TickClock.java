package dev.orbital.world;

import java.util.Arrays;
import java.util.Locale;

/**
 * The server's whole tick, measured (measuring only: nothing waits on it).
 *
 * The server's own tick times (`MinecraftServer.getTickTimesNanos`, what the debug screen and `mcctl ticks` read) are taken
 * inside `tickServer` before Fabric's END_SERVER_TICK runs, so they leave out the strikes' own work (`Strike.tickAll`: the
 * plans' commands, the block edits, the debris), however long it takes. This keeps the tick from START_SERVER_TICK to the end
 * of the strikes' END_SERVER_TICK hook (`work`), and the time from one tick's start to the next (`gap`: over 50 ms the game
 * runs slow, whatever made it so: a tick, the chunk tasks the server thread runs between ticks, or a collector's pause).
 *
 * The last 100 of each are kept (`ticks`), and since the last `reset` every one, up to 200,000 (`stats`).
 *
 * Callers: `OrbitalMod` (`register`, `/orbital ticks`), `client/OrbitalCtl` (`mcctl ticks`).
 */
public final class TickClock {
	private TickClock() {}

	private static final int RING = 100, MAX = 200_000;
	private static final long[] WORK = new long[RING], GAP = new long[RING];
	private static int n;
	private static long start, lastStart;
	private static Object jfr;
	private static long[] allWork = new long[4096], allGap = new long[4096];
	private static int nWork, nGap;

	/** START and END hooks: call after Strike.tickAll's END hook is registered, so the work includes it. */
	public static void register() {
		dev.orbital.platform.Events.SERVER_TICK_START.register(s -> start());
		dev.orbital.platform.Events.SERVER_TICK_END.register(s -> end());
	}

	private static synchronized void start() {
		long now = System.nanoTime();
		if (lastStart != 0) {
			long g = now - lastStart;
			GAP[n % RING] = g;
			if (nGap < MAX) {
				if (nGap == allGap.length) {
					allGap = Arrays.copyOf(allGap, allGap.length * 2);
				}
				allGap[nGap++] = g;
			}
		}
		lastStart = now;
		start = now;
		jfr = TickJfr.begin();
	}

	private static synchronized void end() {
		long w = System.nanoTime() - start;
		TickJfr.end(jfr);
		jfr = null;
		WORK[n % RING] = w;
		n++;
		if (nWork < MAX) {
			if (nWork == allWork.length) {
				allWork = Arrays.copyOf(allWork, allWork.length * 2);
			}
			allWork[nWork++] = w;
		}
	}

	/** The last 100 ticks' whole work: `full p50 A p99 B max C gap p99 D max E` (ms). */
	public static synchronized String ticks() {
		int k = Math.min(n, RING);
		if (k == 0) {
			return "full p50 0 p99 0 max 0 gap p99 0 max 0";
		}
		long[] w = Arrays.copyOf(WORK, k), g = Arrays.copyOf(GAP, k);
		Arrays.sort(w);
		Arrays.sort(g);
		return String.format(Locale.ROOT, "full p50 %.1f p99 %.1f max %.1f gap p99 %.1f max %.1f", w[k / 2] / 1e6, w[Math.max(0, k - 2)] / 1e6,
				w[k - 1] / 1e6, g[Math.max(0, k - 2)] / 1e6, g[k - 1] / 1e6);
	}

	/** Forget the ticks kept since the last reset. */
	public static synchronized void reset() {
		nWork = 0;
		nGap = 0;
		lastStart = 0;
	}

	/**
	 * Every tick since the last reset: `n N work p50 p95 p99 max over50 over100 gap p50 p99 max over60 over100` (ms; a count of
	 * ticks whose work, or whose gap to the next, ran over so many ms).
	 */
	public static synchronized String stats() {
		return String.format(Locale.ROOT, "n %d work %s gap %s", nWork, describe(allWork, nWork, 50, 100), describe(allGap, nGap, 60, 100));
	}

	private static String describe(long[] a, int k, int over1, int over2) {
		if (k == 0) {
			return "p50 0 p95 0 p99 0 max 0 over" + over1 + " 0 over" + over2 + " 0";
		}
		long[] s = Arrays.copyOf(a, k);
		Arrays.sort(s);
		int o1 = 0, o2 = 0;
		for (long v : s) {
			o1 += v > over1 * 1_000_000L ? 1 : 0;
			o2 += v > over2 * 1_000_000L ? 1 : 0;
		}
		return String.format(Locale.ROOT, "p50 %.1f p95 %.1f p99 %.1f max %.1f over%d %d over%d %d", s[k / 2] / 1e6, s[(int) (k * 0.95)] / 1e6,
				s[(int) (k * 0.99)] / 1e6, s[k - 1] / 1e6, over1, o1, over2, o2);
	}
}
