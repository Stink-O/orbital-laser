package dev.orbital.plasma;

import static dev.orbital.plasma.PsGeo.*;

/** What the client works out for the pass from the server's words: where the beam is now, the land's heat, the lightning, the crown's bits. */
public final class PsTable {
	/** How far behind the server's newest sample the beam is drawn, so there is always one ahead to ease towards. */
	static final float LAG = 0.1f;

	/** Which Plasma this client's player fires (the wheel's VERSION row): 0 the default, 1 the alternate start (the pointer pulsing with its charge), 2 the original (Laser.PLASMA_LEGACY). */
	public static volatile int version = Math.max(0, Math.min(2, Integer.getInteger("orbital.ctest.plasmaversion", 0)));
	/** Whether this client's player's Plasma goes where they look (the wheel's FOLLOW CURSOR row). */
	public static volatile boolean steer = true;
	/** The versions' names in the command and the settings file. */
	public static final java.util.List<String> VERSIONS = java.util.List.of("default", "alternate", "legacy");

	/** The version called `v` (the default for a name it does not know). */
	public static int versionOf(String v) {
		return Math.max(0, VERSIONS.indexOf(v));
	}

	private final PsBolts bolts = new PsBolts();
	private final PsFlare flare = new PsFlare();
	private int stamped;
	private boolean crowned;
	/** The red line's last two places from the server, and when the newer came in (strike seconds). */
	private double[] mkFrom = new double[3], mkTo = new double[3];
	private float mkAt = -1;
	private java.util.concurrent.CompletableFuture<int[]> crown;
	/** Word ranges changed by the last frame: pairs lo, hi. */
	public final int[] changed = new int[10];
	public int changes;

	private void mark(int lo, int hi) {
		changed[changes * 2] = lo;
		changed[changes * 2 + 1] = hi;
		changes++;
	}

	private static float f(int[] w, int i) {
		return Float.intBitsToFloat(w[i]);
	}

	private static void f(int[] w, int i, double v) {
		w[i] = Float.floatToRawIntBits((float) v);
	}

	/** The table made or grown to its whole size, its heat grid cold. */
	public static int[] whole(int[] w) {
		int[] n = w == null ? new int[WORDS] : java.util.Arrays.copyOf(w, WORDS);
		java.util.Arrays.fill(n, HEAT, BOLTS, 0xffff0000);
		return n;
	}

	/** The table was made anew: everything in it to be written again. */
	public void again() {
		stamped = 0;
		crowned = false;
		mkFrom = new double[3];
		mkTo = new double[3];
		mkAt = -1;
		flare.again();
	}

	/** The beam's lens flare for strike time t (after `frame`), the eye at (ex, ey, ez) from the target. */
	public void flare(int[] w, float t, double ex, double ey, double ez, PsFlare.Sight sight) {
		flare.frame(w, t, ex, ey, ez, sight);
	}

	/** The words for strike time t. */
	public void frame(int[] w, float t, float seed) {
		changes = 0;
		int n = Math.max(0, Math.min(Math.round(f(w, COUNT)), SAMPLES));
		double u = Math.max(0, Math.min((t - LAG - HIT) / STEP, n - 1));
		int i = (int) u, j = Math.min(i + 1, Math.max(n - 1, 0));
		double a = u - i;
		if (n == 0) {
			mark(w, t);
		} else {
			for (int c = 0; c < 3; c++) {
				f(w, BEAM + c, along(w, i, j, n, c, a));
			}
			for (int c = 0; c < 2; c++) {
				f(w, BEAM + 3 + c, (f(w, PATH + 3 * j + 2 * c) - f(w, PATH + 3 * i + 2 * c)) / STEP);
			}
		}
		mark(0, GROUND);
		heat(w, Math.min(n, i + 1));
		bolts.frame(w, t, seed);
		mark(BOLTS, CROWN);
		if (f(w, LOCKED) > 0 && !crowned) {
			if (crown == null) {
				float gap = f(w, GAP);
				crown = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
					PsCrown c = new PsCrown(seed, gap);
					bolts.tips(c);
					return c.bits();
				});
			} else if (crown.isDone() && !crown.isCompletedExceptionally()) {
				int[] bits = crown.join();
				System.arraycopy(bits, 0, w, CROWN, bits.length);
				crowned = true;
				mark(CROWN, WORDS);
			}
		}
	}

	/** Between the samples i and j, a curve through them all (a tick's straight runs show as a shudder from above, where nothing hides its way). */
	private static double along(int[] w, int i, int j, int n, int c, double a) {
		double p0 = f(w, PATH + 3 * Math.max(i - 1, 0) + c), p1 = f(w, PATH + 3 * i + c), p2 = f(w, PATH + 3 * j + c), p3 = f(w, PATH + 3 * Math.min(j + 1, n - 1) + c);
		double m1 = (p2 - p0) / 2, m2 = (p3 - p1) / 2, a2 = a * a, a3 = a2 * a;
		return (2 * a3 - 3 * a2 + 1) * p1 + (a3 - 2 * a2 + a) * m1 + (3 * a2 - 2 * a3) * p2 + (a3 - a2) * m2;
	}

	/**
	 * Before the beam lands: the red line where the server's mark is (the path's first sample, sent a tick at a time as it follows the
	 * firer's aim), eased from where it was drawn to each new one over a tick, so it glides; at HIT the beam takes that sample.
	 */
	private void mark(int[] w, float t) {
		double[] now = {f(w, PATH), f(w, PATH + 1), f(w, PATH + 2)};
		if (now[0] != mkTo[0] || now[1] != mkTo[1] || now[2] != mkTo[2]) {
			// (the first it sees, or the table made anew: drawn there at once)
			mkFrom = mkAt < 0 ? now : mkShown(t);
			mkTo = now;
			mkAt = t;
		}
		double[] shown = mkShown(t);
		for (int c = 0; c < 3; c++) {
			f(w, BEAM + c, shown[c]);
		}
		// (its speed left 0, as before: nothing drawn before HIT reads it)
		f(w, BEAM + 3, 0);
		f(w, BEAM + 4, 0);
	}

	private double[] mkShown(float t) {
		double a = Math.max(0, Math.min(1, (t - mkAt) / STEP));
		return new double[] {mkFrom[0] + (mkTo[0] - mkFrom[0]) * a, mkFrom[1] + (mkTo[1] - mkFrom[1]) * a, mkFrom[2] + (mkTo[2] - mkFrom[2]) * a};
	}

	/** Each cell of the land the beam has passed: how near it came (high half, 1/1024 of a block) and when (low half, ms). */
	private void heat(int[] w, int upTo) {
		if (stamped >= upTo) {
			return;
		}
		int lo = Integer.MAX_VALUE, hi = 0, R = 13;
		for (; stamped < upTo; stamped++) {
			double x = f(w, PATH + 3 * stamped), z = f(w, PATH + 3 * stamped + 2), t = stamped * STEP;
			int ci = (int) Math.floor(x / HEAT_CELL) + HEAT_N / 2, ck = (int) Math.floor(z / HEAT_CELL) + HEAT_N / 2;
			for (int k = Math.max(0, ck - R); k <= Math.min(HEAT_N - 1, ck + R); k++) {
				for (int i = Math.max(0, ci - R); i <= Math.min(HEAT_N - 1, ci + R); i++) {
					double dx = (i - HEAT_N / 2 + .5) * HEAT_CELL - x, dz = (k - HEAT_N / 2 + .5) * HEAT_CELL - z, d = Math.hypot(dx, dz);
					int at = HEAT + k * HEAT_N + i;
					int near = Math.min(0xffff, (int) (d * 1024)), was = w[at] >>> 16;
					if (near < was || near < 9 * 1024) { // (where it is now, the heat is new again)
						w[at] = Math.min(near, was) << 16 | Math.min(0xffff, (int) (t * 1000) + 1);
						lo = Math.min(lo, at);
						hi = Math.max(hi, at + 1);
					}
				}
			}
		}
		if (hi > 0) {
			mark(lo, hi);
		}
	}

	/** Where the crown's arc `i` leaps (its middle), from the target, or null before the crown is made: for its sound. */
	public double[] arcAt(int i) {
		return bolts.arcAt(i);
	}
}
