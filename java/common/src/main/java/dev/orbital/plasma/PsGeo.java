package dev.orbital.plasma;

/** The Plasma's clock (strike seconds), sizes (blocks) and its table's layout; plasma.fsh has the same numbers. */
public final class PsGeo {
	private PsGeo() {}

	/** The beam lands; the firer has it from STEER to LOCK; it bores until UP, when the land comes up; the crown is whole at LAID. */
	public static final float HIT = 2.5f, STEER = 3.2f, LOCK = 11.0f, UP = 13.0f, LAID = 14.7f, END = 32.0f;
	/** The crater shows: the arcs tip to tip in its smoke come quicker and quicker from UP + .4 to the discharge through every tip at once, here,
	 * which throws the smoke off it (PsBolts.crownTimes). */
	public static final float REVEAL = UP + 4.0f;
	/** The path's samples: one a tick from HIT to LOCK. */
	public static final float STEP = 0.05f;
	public static final int SAMPLES = Math.round((LOCK - HIT) / STEP) + 1;
	/** How far from the target it may be steered, how near the firer it comes (and by the time it locks: the crater's room), its top speed (blocks a second). */
	public static final double REACH = 120, KEEP_OFF = 30, KEEP_LAST = 60, SPEED = 30;

	/** The trench's half-width and depth, how far its scorch runs, how far out water boils off; the crater's radius and depth, the shaft's, and how far round it is swept. */
	public static final double TRENCH_W = 7.5, TRENCH_D = 7, SCORCH = 19, BOIL = 24, CRATER_R = 44, CRATER_D = 19, SHAFT_R = 9.5, SWEEP = 90;
	/** The red line's top speed (blocks a second) as it follows the firer's aim before the beam lands on it. */
	public static final double MARK_SPEED = 40;

	/** The table, in words. From the server: */
	public static final int COUNT = 0, CENTRE = 1, LOCKED = 4, GAP = 5, TERRAIN = 6, SEED = 7;
	/** (from the server too: 1 the default start, 2 the alternate one, 0 not come yet) */
	public static final int STYLE = 15;
	/** (worked out by the client each frame: the beam's foot x, y, z, its speed x, z) */
	public static final int BEAM = 8;
	/** (and its lens flare: its height, and how much of it shows: PsFlare) */
	public static final int FLARE = 13;
	public static final int PATH = 16;
	/** The land's heights over the target, GRID a side, CELL apart. */
	public static final int GROUND = 1024, GRID = 81, CELL = 4;
	/** From the client (PsTable): the heat grid, the lightning, the crown's bits and which 4x4x4 of them hold any. */
	public static final int HEAT = 8192, HEAT_N = 160, HEAT_CELL = 2;
	public static final int BOLTS = HEAT + HEAT_N * HEAT_N;
	public static final int CROWN = 36864, CROWN_N = 160, CROWN_H = 64, CROWN_BASE = 10;
	public static final int COARSE = CROWN + CROWN_N * CROWN_N * CROWN_H / 32;
	public static final int WORDS = COARSE + (CROWN_N / 4) * (CROWN_N / 4) * (CROWN_H / 4) / 32;

	static double clamp01(double x) {
		return x < 0 ? 0 : x > 1 ? 1 : x;
	}

	public static double smooth(double a, double b, double x) {
		double u = clamp01((x - a) / (b - a));
		return u * u * (3 - 2 * u);
	}

	static double hash(int x, int y, int z) {
		int h = x * 0x1f1f1f1f ^ y * 0x2545f491 ^ z * 0x3c6ef372;
		h = (h ^ h >>> 15) * 0x85ebca6b;
		h = (h ^ h >>> 13) * 0xc2b2ae35;
		return ((h ^ h >>> 16) >>> 1) / 2147483648.0;
	}

	/** Smooth noise, 0 to 1. */
	static double noise(double x, double y, double z) {
		int i = (int) Math.floor(x), j = (int) Math.floor(y), k = (int) Math.floor(z);
		double u = x - i, v = y - j, w = z - k;
		u = u * u * (3 - 2 * u);
		v = v * v * (3 - 2 * v);
		w = w * w * (3 - 2 * w);
		double s = 0;
		for (int c = 0; c < 8; c++) {
			int a = c & 1, b = c >> 1 & 1, d = c >> 2;
			s += hash(i + a, j + b, k + d) * (a == 1 ? u : 1 - u) * (b == 1 ? v : 1 - v) * (d == 1 ? w : 1 - w);
		}
		return s;
	}

	/** The land's height over the target at (x, z) from it, from GROUND's words; 0 before they are in. */
	static double ground(float[] g, double x, double z) {
		if (g == null) {
			return 0;
		}
		double u = Math.max(0, Math.min(GRID - 1.001, x / CELL + GRID / 2)), v = Math.max(0, Math.min(GRID - 1.001, z / CELL + GRID / 2));
		int i = (int) u, j = (int) v;
		double a = u - i, b = v - j;
		return (1 - b) * ((1 - a) * g[j * GRID + i] + a * g[j * GRID + i + 1]) + b * ((1 - a) * g[(j + 1) * GRID + i] + a * g[(j + 1) * GRID + i + 1]);
	}
}
