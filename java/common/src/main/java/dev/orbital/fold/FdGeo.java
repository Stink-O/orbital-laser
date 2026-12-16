package dev.orbital.fold;

import static dev.orbital.util.RustMath.remEuclid;

import java.util.ArrayList;
import java.util.List;

/**
 * The Fold's beats and the crease pattern (fold.rs): the timeline, the rings, the twelve creases and what the mod needs of
 * them (the wedge a bearing lies in, which kite the player stood in as it fired, the land's level the crater is cut from), and
 * the ground the world warp holds up. fold_warp.wgsl's and fold.wgsl's constants are the same as the Rust's (the shaders are generated from the same files).
 */
public final class FdGeo {
	private FdGeo() {}

	public static final float FD_LEN = 59.7f;
	/** The world warp: how many times it draws the land near the target again, how far from it, and when. */
	public static final int FD_COPIES = 0;
	public static final float FD_COPY_R = 130.0f;
	public static final float FD_COPY_ON_FROM = 34.45f, FD_COPY_ON_TO = 42.1f;
	public static final float FD_WARP_START = 5.5f;
	public static final float FD_WARP_END = 56.7f;
	/** The clock starts this far under 0, with the drop at the top of the sky. */
	public static final float FD_LEAD = 4.0f;
	static final float FD_STOP = 3.4f;
	static final float FD_HANG = 4.5f;
	static final float FD_TOUCH = 6.0f;
	static final float FD_MELD = 6.2f;
	static final float FD_RIPPLE = 6.6f;
	static final float FD_SCORE = 12.0f;
	static final float FD_TEAR = 16.0f;
	static final float FD_FOLD = 19.0f;
	static final float FD_SEAL = 35.0f;
	static final float FD_CRUSH = 35.0f;
	static final float FD_BEAT = 40.0f;
	static final float FD_RELEASE = 40.5f;
	static final float FD_ERUPT = 49.9f;
	/** When each ring bangs down, outermost first. */
	static final float[] FD_SLAM = {44.1f, 45.2f, 46.3f, 47.4f, 48.7f};
	static final float FD_DING_LEAD = 2.2f;
	static final float FD_DRIP_LEAD = 2.28f;
	static final float FD_BOIL = 32.5f;
	/** How long each ring falls (fold_warp.wgsl's FW_FALL). */
	static final float FD_FALL = 0.8f;
	/** When the crater takes its place: the one frame the game's hold on the terrain lets go. */
	public static final float FD_REVEAL = FD_SLAM[4];
	/** The terrain on screen held as it stands, the land's edits going in behind it. */
	public static final float FD_HIDDEN_FROM = FD_SEAL - 8.0f, FD_HIDDEN_TO = FD_REVEAL - 0.03f;
	/**
	 * Port only (WorldWarp.gentle): until FD_GENTLE_TO and from FD_GENTLE_FROM the warp moves no land far from where it is and
	 * turns none over. Before the land swells (FD_FOLD) it ripples, is drawn in at the drop and is pressed and creased where it
	 * lies (fold_warp.wgsl: `tau < FW_FOLD - 0.01`, "flat on the land still: only the folds"; its `folded`, `cuts` and the
	 * fragments' sheet begin at FW_FOLD - 0.5); a second after the last slam the sheet lies flat again, sagging and sinking in place.
	 */
	public static final float FD_GENTLE_TO = FD_FOLD - 1.0f, FD_GENTLE_FROM = FD_SLAM[4] + 1.0f;
	/** The old land crumbles away inward from each ring that has landed: from when to when, from how far to how far. */
	private static final float[][] FD_CRUMBLE = {{44.1f, 45.1f, 560.0f, 306.3f}, {45.2f, 46.2f, 306.3f, 176.3f}, {46.3f, 47.3f, 176.3f, 104.3f},
			{47.4f, 48.6f, 104.3f, 44.3f}};

	/** How far from the target the old land still reaches at strike second `t` (-1: none yet). */
	static float front(float t) {
		float front = -1.0f;
		for (float[] c : FD_CRUMBLE) {
			if (t >= c[0]) {
				front = c[2] + (c[3] - c[2]) * Math.max(0.0f, Math.min(1.0f, (t - c[0]) / (c[1] - c[0])));
			}
		}
		return front;
	}

	/** The land round the player, left for the last slam. */
	static final double FD_ISLE_HELD = 41.4;

	/** What of the land is still held at strike second `t`: x, z, radius of each (none, or the crumbling front and the player's island). */
	public static double[] holdAreas(float t, double[] at, double[] me) {
		float r = front(t);
		if (r < 0.0f) {
			return new double[0];
		}
		return new double[] {at[0], at[1], (double) r, me[0], me[1], FD_ISLE_HELD};
	}

	/** The world closed round the player, from the walls coming in to their opening again. */
	public static final float FD_STAY_FROM = 27.0f, FD_STAY_TO = 43.5f;
	/** The sphere has fully hold of them from here. */
	public static final float FD_TETHER_ON = 30.0f;
	/** How far they are let go from where they fired (real blocks): anything past it is brought back. */
	public static final double FD_TETHER = 320.0;
	/** The crease pattern's rings: their outer radii. */
	static final double[] FD_RINGS = {44.0, 104.0, 176.0, 290.0, 480.0};

	static final int FD_N = 12;
	private static final float[] FD_CREASES = {0.0f, 30.0f, 60.0f, 90.0f, 120.0f, 150.0f, 180.0f, 210.0f, 240.0f, 270.0f, 300.0f, 330.0f};
	private static final float[] EVEN = {0.022727f, 0.010339f, 0.005310f, 0.004272f, 0.001877f};
	private static final float[] ODD = {0.022727f, 0.008986f, 0.006109f, 0.003357f, 0.002341f};
	private static final float[][] FD_INV = {EVEN, ODD, EVEN, ODD, EVEN, ODD, EVEN, ODD, EVEN, ODD, EVEN, ODD};

	/** Bearing `a` (radians) in the pattern turned by `turn` degrees: its wedge's big creases k and k + 1, and the unit vector at `a` as u e_k + v e_k1. */
	static final class Wedge {
		final int k, k1;
		final double u, v;

		Wedge(int k, int k1, double u, double v) {
			this.k = k;
			this.k1 = k1;
			this.u = u;
			this.v = v;
		}

		/** One over how far out ring i's chord is at this bearing (fold_warp.wgsl's cp_ix). */
		double ix(int i) {
			return u * (double) FD_INV[k][i] + v * (double) FD_INV[k1][i];
		}

		/** Crease k's bearing, radians, in the world. */
		static double bearing(int k, double turn) {
			return Math.toRadians((double) FD_CREASES[k] + turn);
		}

		/** How far out ring i meets crease k. */
		static double node(int k, int i) {
			return 1.0 / (double) FD_INV[k][i];
		}

		/** How far out the last ring meets crease k. */
		static double reach(int k) {
			return 1.0 / (double) FD_INV[k][4];
		}
	}

	private static double cr(double p, double q) {
		return Math.sin(Math.toRadians(q - p));
	}

	static Wedge wedge(double a, double turn) {
		double x = remEuclid(Math.toDegrees(a) - turn, 360.0);
		int k = FD_N - 1;
		for (int i = FD_N - 1; i >= 0; i--) {
			if (x >= (double) FD_CREASES[i]) {
				k = i;
				break;
			}
		}
		int k1 = (k + 1) % FD_N;
		double a0 = (double) FD_CREASES[k], a1 = (double) FD_CREASES[k1];
		return new Wedge(k, k1, cr(x, a1) / cr(a0, a1), cr(a0, x) / cr(a0, a1));
	}

	/** How the pattern is turned, degrees, for the strike's shader seed (fold_warp.wgsl's cp_wedge). */
	static double turn(float seed) {
		float m = seed * 0.618_034f;
		float fract = m - (float) (long) m;
		return (double) (fract * 360.0f);
	}

	/** Which kite of the pattern the player stood in as it fired, for the warp to leave alone: 6 k + its cell, 5 past the rings. */
	public static int pin(double[] target, double[] me, float seed) {
		float dx = (float) (me[0] - target[0]), dz = (float) (me[2] - target[2]);
		float r = (float) Math.hypot(dx, dz);
		float m = seed * 0.618_034f;
		float turn = (m - (float) (long) m) * 360.0f;
		float ang = (float) Math.toDegrees((double) (float) Math.atan2(dz, dx)) - turn;
		float x = ang % 360.0f;
		if (x < 0.0f) {
			x += 360.0f;
		}
		int k = FD_N - 1;
		for (int i = FD_N - 1; i >= 0; i--) {
			if (x >= FD_CREASES[i]) {
				k = i;
				break;
			}
		}
		int k1 = (k + 1) % FD_N;
		float a0 = FD_CREASES[k], a1 = FD_CREASES[k1];
		float u = fsin(a1 - x) / fsin(a1 - a0), v = fsin(x - a0) / fsin(a1 - a0);
		int cell = 5;
		for (int i = 0; i < 5; i++) {
			if (r * (u * FD_INV[k][i] + v * FD_INV[k1][i]) < 1.0f) {
				cell = i;
				break;
			}
		}
		return 6 * k + cell;
	}

	private static float fsin(float deg) {
		return (float) Math.sin((double) (float) Math.toRadians((double) deg));
	}

	/** params[10]: the land's level (a whole number, 0 or under) and under it, in 1024ths, the pattern and the player's panel, as the warp reads them (cp_code). */
	public static float lie(float level, int pin, int pattern) {
		return level - (float) (pattern * 100 + pin + 1) / 1024.0f;
	}

	private static final double[] SURVEY_RINGS = {90.0, 170.0, 280.0, 420.0};
	private static final int SURVEY_ROUND = 16;

	/** The columns asked of the world at the strike's start, for how low the land lies round the target (x, z, x, z, ...). */
	public static int[] survey(int[] block) {
		List<int[]> out = new ArrayList<>();
		for (double r : SURVEY_RINGS) {
			for (int k = 0; k < SURVEY_ROUND; k++) {
				double a = ((double) k + (r > 200.0 ? 0.5 : 0.0)) * (2.0 * Math.PI) / (double) SURVEY_ROUND;
				out.add(new int[] {block[0] + (int) (r * Math.cos(a)), block[2] + (int) (r * Math.sin(a))});
			}
		}
		int[] xz = new int[out.size() * 2];
		for (int i = 0; i < out.size(); i++) {
			xz[2 * i] = out.get(i)[0];
			xz[2 * i + 1] = out.get(i)[1];
		}
		return xz;
	}

	/**
	 * The level the land's relief is pressed towards as it creases (params[10]), blocks from the target, 0 or under: a little under
	 * what most of the land round it stands on, water's top where there is water. `heights` the columns' tops (null: not loaded).
	 */
	public static float level(int targetY, Integer[] heights) {
		List<Integer> h = new ArrayList<>();
		for (Integer v : heights) {
			if (v != null) {
				h.add(v);
			}
		}
		if (h.isEmpty()) {
			return 0.0f;
		}
		h.sort(null);
		int low = h.get(h.size() / 6);
		return (float) Math.max(-80, Math.min(0, low - targetY - 1));
	}
}
