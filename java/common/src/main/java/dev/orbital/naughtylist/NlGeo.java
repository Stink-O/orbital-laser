package dev.orbital.naughtylist;

/**
 * Where everything of one strike is: the strike's own frame (z towards the player from the target, y up from the target's ground,
 * x to the right of someone looking from the player at the target), the sleigh's way through it, the thrown presents and the last
 * one. Pure and the same on both sides from the target, the player and the land's lift. Everything it answers is in blocks from the
 * target's middle at its ground (world axes).
 *
 * <p>The way is a C2 spline in time (a natural cubic through KEYS: no kink in the acceleration, so what hangs off it swings and
 * never jerks), and an arc length along it, so each pair of reindeer runs the very line the sleigh will. How fast it is run is worked
 * out apart ({@link #pace}): as even as the beats it has to keep allow, so it never surges or brakes between two keys, and its corners are rounded.
 */
public final class NlGeo {
	/** t, x, y, z in the strike's frame with the player 260 off; z past 60 is stretched to where they are ({@link #z}). */
	private static final double[][] KEYS = {{0, -560, 1130, -2150}, {.5, -440, 850, -1500}, {1, -300, 610, -1010}, {1.5, -150, 430, -650}, {2.1, -10, 285, -350}, {2.8, 62, 172, -110}, {3.7, 36, 84, 92},
			{4.6, 8, 54, 262}, {5.6, 72, 96, 408}, {6.5, 176, 106, 378}, {7.4, 110, 62, 190}, {8.5, 0, 56, 0}, {9.6, -108, 62, -187},
			{10.4, -95, 104, -325}, {11.2, 45, 118, -365}, {11.9, 150, 98, -300}, {12.6, 108, 62, -187}, {13.7, 0, 56, 0}, {14.8, -108, 62, 187},
			{15.6, -215, 104, 310}, {16.3, -330, 116, 230}, {16.9, -330, 98, 90}, {17.6, -216, 62, 0}, {18.7, 0, 56, 0}, {19.8, 212, 66, 2},
			{20.4, 300, 78, 68}, {20.9, 290, 82, 146}, {21.5, 205, 84, 192}, {22.1, 124, 94, 184}, {22.7, 84, 140, 150}, {23.25, 60, 184, 110},
			{23.8, 36, 203, 66}, {24.6, 4, 222, 2}, {25.6, -50, 278, -110}, {26.8, -120, 356, -290},
			{29, 150, 420, -600}, {31.5, 280, 390, -500}, {33.6, 150, 330, -250}, {35.2, 20, 240, -10}, {37.1, 0, 84, 262}, {38.6, -34, 132, 450},
			{40.3, 62, 218, 720}, {42.3, -84, 322, 1040}, {44.6, 60, 446, 1390}, {53, -300, 860, 2800}};
	/** When it has to be where its keys say: over the player, over the target on each run, letting go, and home over the player. */
	private static final double[] KEPT = {NlClock.OVER, 8.5, 13.7, 18.7, NlClock.DROP, NlClock.HOME};
	/** How finely the pace is worked out (a second), and how long a surge, or a corner, has to last to be left in it (about a sixth of its beat). */
	private static final int PACE = 30;
	private static final double EVEN = 0.36, ROUND = 0.27;
	/** How finely the way is measured (a second). */
	private static final int RATE = 120;
	public final int seed;
	public final float shaderSeed;
	/** The player from the target, and how far off over the ground (as the way takes it: between 120 and 420). */
	public final double[] me;
	public final double dist, along;
	/** The frame: x's and z's directions over the ground. */
	public final double xx, xz, zx, zz;
	private final double[][] c = new double[KEYS.length][3], m;
	private final double[] px, py, pz, len;

	/** `me` is the player from the target's middle at its ground. `lift`: {@link #lifts}' answer, or null before the land is known. */
	public NlGeo(float shaderSeed, double[] me, float[] lift) {
		this.shaderSeed = shaderSeed;
		seed = dev.orbital.util.RustMath.u32(shaderSeed);
		this.me = me.clone();
		double d = Math.hypot(me[0], me[2]);
		dist = d;
		zx = d < 1 ? 0 : me[0] / d;
		zz = d < 1 ? 1 : me[2] / d;
		xx = zz;
		xz = -zx;
		along = Math.max(120, Math.min(420, d));
		for (int i = 0; i < KEYS.length; i++) {
			c[i][0] = KEYS[i][1];
			c[i][1] = KEYS[i][2];
			c[i][2] = z(KEYS[i][3]);
		}
		int n = (int) (NlClock.LEN + 1) * RATE + 1;
		m = second(c);
		// (the keys' own time at each step of the strike's: from the way over flat land, so the server and the client agree on it)
		double[] paced = pace(n);
		for (int i = 0; lift != null && i < KEYS.length; i++) {
			c[i][1] += lift[i];
		}
		if (lift != null) {
			double[][] up = second(c);
			System.arraycopy(up, 0, m, 0, up.length);
		}
		double[][] p = new double[3][n];
		for (int i = 0; i < n; i++) {
			double[] at = spline(paced[i]);
			for (int k = 0; k < 3; k++) {
				p[k][i] = at[k];
			}
		}
		// (and its corners rounded off the same way)
		px = even(p[0], ROUND);
		py = even(p[1], ROUND);
		pz = even(p[2], ROUND);
		len = new double[n];
		for (int i = 0; i < n; i++) {
			if (i > 0) {
				len[i] = len[i - 1] + Math.sqrt(sq(px[i] - px[i - 1]) + sq(py[i] - py[i - 1]) + sq(pz[i] - pz[i - 1]));
			}
		}
	}

	private static double sq(double v) {
		return v * v;
	}

	/** A key's z where this player stands: what passes over them keeps passing over them. */
	private double z(double z) {
		double u = Math.max(0, Math.min(1, (z - 60) / 200));
		return z + (along - 260) * u * u * (3 - 2 * u);
	}

	/** The natural cubic's second derivatives at the keys. */
	private static double[][] second(double[][] c) {
		int n = c.length;
		double[][] m = new double[n][3];
		for (int k = 0; k < 3; k++) {
			double[] u = new double[n], q = new double[n];
			for (int i = 1; i < n - 1; i++) {
				double h0 = KEYS[i][0] - KEYS[i - 1][0], h1 = KEYS[i + 1][0] - KEYS[i][0];
				double s = h0 / (h0 + h1), p = s * q[i - 1] + 2;
				q[i] = (s - 1) / p;
				u[i] = (6 * ((c[i + 1][k] - c[i][k]) / h1 - (c[i][k] - c[i - 1][k]) / h0) / (h0 + h1) - s * u[i - 1]) / p;
			}
			for (int i = n - 2; i > 0; i--) {
				m[i][k] = q[i] * m[i + 1][k] + u[i];
			}
		}
		return m;
	}

	/**
	 * The keys' time to run the way in, `n` steps of it at RATE: the distance run is the keys' own, evened out.
	 */
	private double[] pace(int n) {
		double[] far = new double[n];
		double[] was = spline(0);
		for (int i = 1; i < n; i++) {
			double[] p = spline((double) i / RATE);
			far[i] = far[i - 1] + Math.sqrt(sq(p[0] - was[0]) + sq(p[1] - was[1]) + sq(p[2] - was[2]));
			was = p;
		}
		double[] run = even(far, EVEN), out = new double[n];
		int at = 0;
		for (int i = 0; i < n; i++) {
			double s = run[i];
			while (at < n - 2 && far[at + 1] <= s) {
				at++;
			}
			while (at > 0 && far[at] > s) {
				at--;
			}
			out[i] = Math.max(0, (at + (s - far[at]) / Math.max(1e-9, far[at + 1] - far[at])) / RATE);
		}
		return out;
	}

	/**
	 * `v` (a value a step of RATE) with the least jerk, its third difference, that still stays by what it was: held to it hard at KEPT
	 * and at both ends. A banded least squares, solved outright, on every fourth value and drawn smoothly between them.
	 */
	private static double[] even(double[] v, double most) {
		int fine = RATE / PACE, n = v.length, k = (n - 1) / fine + 1;
		double[][] a = new double[k][4];
		double[] x = new double[k];
		double stiff = Math.pow(most * PACE, 6);
		for (int i = 0; i < k; i++) {
			double w = i < 3 || i > k - 4 ? 1e5 : 1;
			for (double t : KEPT) {
				w = Math.abs(t * PACE - i) < 0.51 ? 1e5 : w;
			}
			a[i][0] += w;
			x[i] = w * v[i * fine];
		}
		double[] d = {-1, 3, -3, 1};
		for (int i = 0; i + 3 < k; i++) {
			for (int p = 0; p < 4; p++) {
				for (int q = 0; q <= p; q++) {
					a[i + p][p - q] += stiff * d[p] * d[q];
				}
			}
		}
		// (Cholesky: a[i][j] is the factor's row i, j to the left of its diagonal)
		for (int i = 0; i < k; i++) {
			for (int j = Math.min(3, i); j >= 0; j--) {
				double o = a[i][j];
				for (int e = j + 1; e <= Math.min(3, i); e++) {
					o -= a[i][e] * a[i - j][e - j];
				}
				a[i][j] = j == 0 ? Math.sqrt(o) : o / a[i - j][0];
			}
		}
		for (int i = 0; i < k; i++) {
			for (int e = 1; e <= Math.min(3, i); e++) {
				x[i] -= a[i][e] * x[i - e];
			}
			x[i] /= a[i][0];
		}
		for (int i = k - 1; i >= 0; i--) {
			for (int e = 1; e <= 3 && i + e < k; e++) {
				x[i] -= a[i + e][e] * x[i + e];
			}
			x[i] /= a[i][0];
		}
		double[] out = new double[n];
		for (int i = 0; i < n; i++) {
			int j = Math.min(i / fine, k - 2);
			double u = (double) (i - j * fine) / fine, p1 = x[j], p2 = x[j + 1], p0 = j > 0 ? x[j - 1] : 2 * p1 - p2, p3 = j + 2 < k ? x[j + 2] : 2 * p2 - p1;
			out[i] = p1 + 0.5 * u * (p2 - p0 + u * (2 * p0 - 5 * p1 + 4 * p2 - p3 + u * (3 * (p1 - p2) + p3 - p0)));
		}
		return out;
	}

	/** Where the way is at `t` of the strike. */
	public double[] local(double t) {
		double f = Math.max(0, Math.min(px.length - 1.001, t * RATE));
		int i = (int) f;
		f -= i;
		return new double[] {px[i] + (px[i + 1] - px[i]) * f, py[i] + (py[i + 1] - py[i]) * f, pz[i] + (pz[i + 1] - pz[i]) * f};
	}

	/** The way through its keys, at the keys' own time. */
	private double[] spline(double t) {
		int i = 0;
		while (i < KEYS.length - 2 && KEYS[i + 1][0] <= t) {
			i++;
		}
		double h = KEYS[i + 1][0] - KEYS[i][0], b = (t - KEYS[i][0]) / h, a = 1 - b;
		double[] out = new double[3];
		for (int k = 0; k < 3; k++) {
			out[k] = a * c[i][k] + b * c[i + 1][k] + ((a * a * a - a) * m[i][k] + (b * b * b - b) * m[i + 1][k]) * h * h / 6;
		}
		return out;
	}

	/** The strike's frame to the world's axes. */
	public double[] world(double x, double y, double z) {
		return new double[] {x * xx + z * zx, y, x * xz + z * zz};
	}

	/** Which way it runs at `s` along it (a unit). */
	public double[] way(double s) {
		double[] a = atLen(s - 1.5), b = atLen(s + 1.5);
		double x = b[0] - a[0], y = b[1] - a[1], z = b[2] - a[2], l = Math.max(1e-6, Math.sqrt(x * x + y * y + z * z));
		return new double[] {x / l, y / l, z / l};
	}

	/** Where the sleigh's way is at `t`. */
	public double[] at(double t) {
		return atLen(lenAt(t));
	}

	/** How far along the way it is at `t` (before 0: straight in, at the speed it has there). */
	public double lenAt(double t) {
		if (t < 0) {
			return len[RATE / 60] * 60 * t;
		}
		double f = Math.max(0, Math.min(len.length - 1.001, t * RATE));
		int i = (int) f;
		return len[i] + (len[i + 1] - len[i]) * (f - i);
	}

	/** The way at `s` along it (straight on past either end). */
	public double[] atLen(double s) {
		int n = len.length, a = 0, b = n - 1;
		while (b - a > 1) {
			int mid = (a + b) >>> 1;
			if (len[mid] <= s) {
				a = mid;
			} else {
				b = mid;
			}
		}
		double f = (s - len[a]) / Math.max(1e-6, len[b] - len[a]);
		return world(px[a] + (px[b] - px[a]) * f, py[a] + (py[b] - py[a]) * f, pz[a] + (pz[b] - pz[a]) * f);
	}

	/** How the air holds back a thrown present, over the ground (a second). */
	public static final double THROW_DRAG = 0.9;

	/** How far a present let go at speed 1 has gone over the ground after `u` seconds. */
	public static double carried(double u) {
		return (1 - Math.exp(-THROW_DRAG * u)) / THROW_DRAG;
	}

	/** The land is read this far from the target and no further: a thrown present comes down well inside it. */
	private static final double THROWN_IN = 250;

	/**
	 * Where thrown present `i` comes down over the ground {x, z} (from the target, world axes): on ahead with the sleigh's own speed,
	 * and what his arm adds. Only the two meant for the player have a place of their own: one right by them, and the dud, near
	 * enough to be looked at and never on them.
	 */
	public double[] lands(int i) {
		float[] h = NlClock.THROWS[i];
		double x = h[2], z = h[3], d = Math.min(dist, 420);
		if (i == NlClock.DUD) {
			z = dist <= 140 ? Math.max(140, dist + 60) : Math.max(Math.min(140, dist - 60), d + h[3]);
		} else if (i == NlClock.AT_PLAYER) {
			z = d + h[3];
		} else {
			double[] a = local(h[0] - 0.02), b = local(h[0] + 0.02);
			double e = carried(h[1] - h[0]);
			x = (a[0] + b[0]) / 2 + ((b[0] - a[0]) / 0.04 + h[2]) * e;
			z = (a[2] + b[2]) / 2 + ((b[2] - a[2]) / 0.04 + h[3]) * e;
			double in = Math.min(1, THROWN_IN / Math.max(1, Math.hypot(x, z)));
			x *= in;
			z *= in;
		}
		double[] w = world(x, 0, z);
		return new double[] {w[0], w[2]};
	}

	/**
	 * The drag that takes the last present from `p` at `v` nearest to straight onto the target over `T` seconds, so it needs no
	 * steering: the speed it is let go with runs out just there.
	 */
	public static double lastDrag(double px, double pz, double vx, double vz, double T) {
		double best = 1.15, least = 1e9;
		for (double k = 0.7; k < 2.2; k += 0.02) {
			double e = (1 - Math.exp(-k * T)) / k, m = Math.hypot(px + vx * e, pz + vz * e);
			if (m < least) {
				least = m;
				best = k;
			}
		}
		return best;
	}

	/** The keys' times, for {@link #lifts}. */
	public static int keys() {
		return KEYS.length;
	}

	/**
	 * How much higher each key must be over this land: `height.at(x, z)` is the land's height over the target's ground (blocks from the
	 * target, world axes). At least 34 over whatever is within 70 of its way there, eased from key to key.
	 */
	public static float[] lifts(NlGeo flat, Height height) {
		int n = KEYS.length;
		double[] want = new double[n];
		for (int i = 0; i < n; i++) {
			double t0 = i == 0 ? 0 : (KEYS[i - 1][0] + KEYS[i][0]) / 2, t1 = i == n - 1 ? KEYS[i][0] : (KEYS[i][0] + KEYS[i + 1][0]) / 2;
			for (int k = 0; k <= 8; k++) {
				double[] p = flat.at(t0 + (t1 - t0) * k / 8);
				for (int e = 0; e < 5; e++) {
					double hx = e == 1 ? 40 : e == 2 ? -40 : 0, hz = e == 3 ? 40 : e == 4 ? -40 : 0;
					want[i] = Math.max(want[i], height.at(p[0] + hx, p[2] + hz) + 34 - p[1]);
				}
			}
		}
		float[] out = new float[n];
		for (int i = 0; i < n; i++) {
			double v = want[i];
			for (int k = 1; k <= 3; k++) {
				double f = 1 - k / 4.0;
				v = Math.max(v, Math.max(i - k >= 0 ? want[i - k] * f : 0, i + k < n ? want[i + k] * f : 0));
			}
			// (it is drawn before the land has answered: the first second and a half is never lifted)
			out[i] = KEYS[i][0] < 1.5 ? 0 : (float) Math.min(140, v);
		}
		return out;
	}

	/** The land's height over the target's ground. */
	@FunctionalInterface
	public interface Height {
		double at(double x, double z);
	}
}
