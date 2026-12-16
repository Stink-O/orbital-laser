package dev.orbital.client.warp;

/**
 * How far the Fold's warp can move any of the land while it only ripples (perf loop, `jc9-foldripple`, 2026-12-01): a bound worked out
 * from the warp's own arithmetic (fold_warp.wgsl's `world_warp`), so that land the warp can't bring into view is culled as with no
 * warp, and nothing that can be seen is left out.
 *
 * Until the land swells (the warp's clock under FW_FOLD - 0.5, 18.5 s) `world_warp` takes its flat branch ("flat on the land still:
 * only the folds"): no cut, no `folded`, no chain, no bubble, no `stay` (fw_held is 0 before 27 s). What it does to a vertex then, at
 * distance r from the target and height y over it:
 * <ul>
 * <li>the ripple, `fw_ripple(r, t)`, and the same at the camera taken off everything: up or down only;</li>
 * <li>near the drop, until 10.3 s, `fw_neck` (r under 9 R) and `fw_pull` (r under 14 R, the only sideways motion, R at most 15): no
 * bound is claimed there, so that land is never culled;</li>
 * <li>from 12 s, within 600 blocks (FW_LEN 1.25), the relief pressed (`cp_squash`: at most CP_FLAT, 0.35, of the height over the
 * level), the groove (`cp_groove`: at most CP_GROOVE, 5) and the pattern's panels lifted where they lie (`cp_sheet` without the
 * chain: the panel's corners stand up by their node's lift, which grows with the clock; its land keeps its place across, since a
 * panel's weights give back the point they were taken from), and with the waterbomb pattern its middle pushed off the panel by at
 * most CP_V of its width (CP_V 0.12, and min(.., 0.7 (q0 - in0 + q1 - in1)) bounds it).</li>
 * </ul>
 * Each is bounded from above here for a box of land (the ripple's groups by their envelope: for a group at u = g s^2 / 4, its
 * u / q^3 b^1.5 exp(-x^2) is largest at x = 1 / sqrt 2 for its q and grows with u below that; over a box's q0..q1 the decreasing part is
 * taken at q0 and the growing part at q1), over a window of the clock with room after it ({@link #LEAD}), since the terrain's culling
 * can be a frame or two behind the draw. Every vertex the warp draws is then within ({@link #padH}, {@link #padV}) of where it was:
 * `tools/warpbench` checks it vertex by vertex on the card against the real warp (FoldCullCheck).
 *
 * After the last slam (the warp's clock from FW_SLAM4, 48.7, to its end: {@link #AFTER}; jc11-foldphases) `world_warp` takes the flat branch
 * again, with no creases (`crease` needs t under FW_SLAM4), no cut (`cuts` 0 from 48.7) and nothing folded (`folded` 0 from 47.9): the
 * branch's P is then `rest` itself, so the land moves only up or down, by
 * <ul>
 * <li>the bangs' waves, `fw_shock` (each ring's wave for FW_WAVE_LIFE after it lands, the eruption's from FW_ERUPT; each at most its
 * height, fading with its age; past the crater's rim only, fw_ss(470, 510, r) from FW_SLAM4, and only past its own ring), and the same at
 * the camera taken off everything;</li>
 * <li>within the pattern's third ring (310 blocks, cp_cell under 4) the sag of what is not yet freed (at most the deepest node's 43.2,
 * the waterbomb's 5 and the edge's 14) or the hold of what is (`fw_sunk`, 0 to FW_BOWL, 66).</li>
 * </ul>
 * What it changes (each behind its switch, `-Dorbital.fold.cull=off` / `mcctl foldcull cull off`):
 * Sodium's sections and Distant Horizons' far land are frustum-culled with their boxes grown by the bound while it holds
 * (SodiumViewportMixin, DhWarp); past it everything is drawn unculled as before. The picture is the same: what is culled lies off the
 * screen wherever the warp puts it.
 */
public final class FoldCull {
	private FoldCull() {}

	/** The culling by the bound: false, everything unculled under the Fold's warp as before. */
	public static volatile boolean on = !"off".equals(System.getProperty("orbital.fold.cull"));
	/** The bound after the last slam ({@link #AFTER}, jc11-foldphases): false, none then, as before (`-Dorbital.fold.cullafter=off`). */
	public static volatile boolean afterOn = !"off".equals(System.getProperty("orbital.fold.cullafter"));

	/** The windows of the clock a bound is worked out for, and the room after each (seconds). */
	static final float WINDOW = 0.5f, LEAD = 0.3f;
	/** Past this (the warp's clock) the flat branch ends soon: no bound. */
	static final float LAST = 18.4f;
	/** From this (the warp's clock, FW_SLAM4) to the warp's end the flat branch again, with no creases: the land only goes up or down. */
	static final float AFTER = 48.7f;
	/** After the last slam, how far within the pattern's third ring the sag (43.2 + 5 + 14) or the hold (66) can move land, with room. */
	private static final double AFTER_NEAR_V = 80.0;
	/** ...and how far out that is: the sag's 310 blocks, or ring 3's farthest node (fw_sunk's u under 1), whichever is more. */
	private static final double AFTER_NEAR_R;
	/** The bangs' waves: each ring's (fw_wave_a, fw_hit, how fast it fades, how long it runs), then the eruption's. */
	private static final double[] WAVE_A = {22.0, 18.0, 17.0, 15.0, 14.0, 17.0};
	private static final double[] WAVE_T = {48.7, 47.4, 46.3, 45.2, 44.1, 49.9};
	private static final double[] WAVE_FADE = {0.55, 0.55, 0.55, 0.55, 0.55, 0.5};
	private static final double[] WAVE_LIFE = {3.2, 3.2, 3.2, 3.2, 3.2, 4.2};
	/** Nearer than this to the target a wave is nothing (fw_ss(from - 30, from, r), from fw_ring or FW_LAND_R; from FW_SLAM4 the rim's 470 too). */
	private static final double[] WAVE_R0 = {470.0, 74.0, 146.0, 260.0, 470.0, 470.0};
	/** Blocks of room for the float arithmetic and the half block. */
	private static final double MARGIN = 1.0;

	private static final double SQRT2 = Math.sqrt(2.0);
	/** fw_ripple's five groups: when each sets off and its weight. */
	private static final double[] GROUP_T = {7.5, 8.6, 9.6, 10.6, 11.5};
	private static final double[] GROUP_C = {2.8, 4.6, 6.6, 9.4, 11.5};

	/** fold_warp.wgsl's CP_CH: when the chords of crease k's cell i come to it (the waterbomb's middle pushes off from 0.6 s after). */
	private static final float[] CP_CH = {13.78f, 14.05f, 14.32f, 14.75f, 16.46f, 14.16f, 13.99f, 14.78f, 15.04f, 16.71f, 13.71f, 14.00f, 15.30f, 15.23f, 16.50f, 13.52f, 14.42f, 14.96f, 15.32f, 16.10f, 14.18f, 14.49f, 15.32f, 15.69f, 16.65f, 13.32f, 14.50f, 15.10f, 14.79f, 16.10f, 13.31f, 13.76f, 15.01f, 14.68f, 16.66f, 13.71f, 14.71f, 15.50f, 15.39f, 16.78f, 14.31f, 14.18f, 15.10f, 15.37f, 16.37f, 13.98f, 13.90f, 14.54f, 14.90f, 16.22f, 13.60f, 13.90f, 15.27f, 15.40f, 16.72f, 13.82f, 14.49f, 15.09f, 15.28f, 16.36f};

	/** The nearest any chord of ring n of the pattern comes to the target (blocks): land nearer is not in a cell past it. */
	private static final double[] RING_MIN = new double[5];

	static {
		for (int n = 0; n < 5; n++) {
			double m = Double.MAX_VALUE;
			for (int k = 0; k < 12; k++) {
				int k1 = (k + 1) % 12;
				double ax = FoldRings.CP_Q[k * 5 + n] * Math.cos(k * Math.PI / 6.0), az = FoldRings.CP_Q[k * 5 + n] * Math.sin(k * Math.PI / 6.0);
				double bx = FoldRings.CP_Q[k1 * 5 + n] * Math.cos(k1 * Math.PI / 6.0), bz = FoldRings.CP_Q[k1 * 5 + n] * Math.sin(k1 * Math.PI / 6.0);
				double vx = bx - ax, vz = bz - az;
				double u = Math.max(0.0, Math.min(1.0, -(ax * vx + az * vz) / (vx * vx + vz * vz)));
				m = Math.min(m, Math.hypot(ax + u * vx, az + u * vz));
			}
			RING_MIN[n] = m - 1.0;
		}
		double far3 = 0.0;
		for (int k = 0; k < 12; k++) {
			far3 = Math.max(far3, FoldRings.CP_Q[k * 5 + 3]);
		}
		AFTER_NEAR_R = Math.max(310.0, far3) + 1.0;
	}

	/** One window's bound, immutable once made. */
	record Bound(int window, double tlo, double thi, double tx, double ty, double tz, double nearR, double camLo, double camHi,
			double level, double[] lift, double[] push, double camRip, boolean after, double[] wave) {}

	static volatile Bound bound;
	private static volatile int version;

	/**
	 * Each frame of the Fold (render thread): its sixteen params (as the warp gets them: [0..2] the target, [3] the clock, [10] its
	 * level and pattern, [12..14] the player) and the camera. A new window makes Sodium cull again (WarpSodium.recull).
	 */
	public static void frame(float[] p, double camX, double camZ) {
		Bound b = bound;
		float t = p[3];
		if (!(t >= 0f)) {
			return;
		}
		int w = (int) Math.floor(t / WINDOW);
		double dc = Math.hypot(p[0] - camX, p[2] - camZ);
		if (b != null && b.window == w && dc >= b.camLo + 8.0 && dc <= b.camHi - 8.0 && b.tx == p[0] && b.tz == p[2]) {
			return;
		}
		bound = make(p, w, dc);
		version++;
	}

	/** The strike is over (or the warp is another's): no bound. */
	public static void clear() {
		if (bound != null) {
			bound = null;
			version++;
		}
	}

	/** Changes each time the bound does (a new window, or none): the terrain's culling is then done again. */
	public static int version() {
		return version;
	}

	/** Whether a bound holds now: the Fold's warp in its flat branch and the culling on. Any thread. */
	public static boolean bounded() {
		Bound b = bound;
		return on && b != null && (b.thi <= LAST || b.after);
	}

	/** The bound for window `w` (clock w WINDOW to (w + 1) WINDOW + LEAD), or one with thi over LAST when there is none to give. */
	static Bound make(float[] p, int w, double dc) {
		return make(p, w, w * (double) WINDOW, (w + 1) * (double) WINDOW + LEAD, dc);
	}

	/** The bound over the clock tlo..thi (FoldCullCheck: at one moment, tlo = thi), the camera dc from the target. */
	static Bound make(float[] p, int w, double tlo, double thi, double dc) {
		if (tlo >= AFTER && afterOn) {
			// (after the last slam: only the bangs' waves, the sag and the hold, up or down)
			double[] wave = new double[WAVE_A.length];
			for (int i = 0; i < wave.length; i++) {
				double a0 = tlo - WAVE_T[i], a1 = thi - WAVE_T[i];
				wave[i] = a1 > 0.0 && a0 < WAVE_LIFE[i] ? WAVE_A[i] * Math.exp(-WAVE_FADE[i] * Math.max(a0, 0.0)) : 0.0;
			}
			double camLo = Math.max(0.0, dc - 64.0), camHi = dc + 64.0;
			return new Bound(w, tlo, thi, p[0], p[1], p[2], -1.0, camLo, camHi, 0.0, new double[6], new double[6], shock(wave, camLo, camHi), true, wave);
		}
		double dist = Math.hypot(p[12] - p[0], p[14] - p[2]);
		double R = Math.max(5.0, Math.min(15.0, dist * 0.05));
		// (fw_neck to 9 R and fw_pull to 14 R, until 10.3 s: no bound)
		double nearR = tlo < 10.3 ? 14.0 * R + 2.0 : -1.0;
		double camLo = Math.max(0.0, dc - 64.0), camHi = dc + 64.0;
		double camRip = rip(camLo, camHi, tlo, thi);
		// (the pattern's level: cp_level is ceil(params[10]) min(r / 170, 1))
		double level = Math.ceil(p[10]);
		int code = (int) Math.rint(((float) Math.ceil(p[10]) - p[10]) * 1024.0f) - 1;
		int mode = Math.max(0, Math.min(2, code / 100));
		// (each cell's corners' lift, and with the waterbomb its middle's push, at the window's end: both only grow through it)
		double[] lift = new double[6];
		double[] push = new double[6];
		if (thi > 12.0) {
			float tl = (float) Math.min(thi, 18.99);
			// (cp_amount before the swell: CP_PRE, as fw_lay is 0 till 28.8)
			double amount = 0.62;
			double[] ring = new double[5];
			for (int n = 0; n < 5; n++) {
				double m = 0.0;
				for (int k = 0; k < 12; k++) {
					if (n >= 4) {
						continue; // (cp_lift: the last ring lies on the land past it)
					}
					// (cp_lift's two parts, each only growing with the clock, taken by size: their sum can't be more at any moment)
					double big = 0.75 * 0.261799 * FoldRings.ss(0.0f, 1.5f, tl - FoldRings.CP_AT[k * 5 + n]);
					double rise = (Math.abs(FoldRings.CP_Z[k * 5 + n]) + (mode == 2 ? 0.05 : 0.0)) * FoldRings.ss(0.0f, 1.4f, tl - FoldRings.CP_CORD[k * 5 + n]);
					m = Math.max(m, FoldRings.CP_Q[k * 5 + n] * (big + rise) * amount);
				}
				ring[n] = m;
			}
			for (int i = 0; i < 5; i++) {
				lift[i] = i == 0 ? ring[0] : Math.max(ring[i], ring[i - 1]);
				if (mode == 1) {
					// (its push, nv kt.up CP_V min(|C - B|, 0.7 (q0 - in0 + q1 - in1)) f amount, f = ss(0, 1.3, t - CP_CH - 0.6))
					double most = 0.0;
					for (int k = 0; k < 12; k++) {
						int k1 = (k + 1) % 12;
						double in0 = i > 0 ? FoldRings.CP_Q[k * 5 + i - 1] : 0.0, in1 = i > 0 ? FoldRings.CP_Q[k1 * 5 + i - 1] : 0.0;
						double width = FoldRings.CP_Q[k * 5 + i] - in0 + FoldRings.CP_Q[k1 * 5 + i] - in1;
						most = Math.max(most, width * FoldRings.ss(0.0f, 1.3f, tl - CP_CH[k * 5 + i] - 0.6f));
					}
					push[i] = 0.12 * 0.7 * most * (i == 0 ? 0.3 : 1.0) * amount;
				}
			}
		}
		return new Bound(w, tlo, thi, p[0], p[1], p[2], nearR, camLo, camHi, level, lift, push, camRip, false, null);
	}

	/** After the last slam: the most |fw_shock| can be for r in r0..r1 over the bound's window (each wave's most, `wave`). */
	private static double shock(double[] wave, double r0, double r1) {
		double s = 0.0;
		for (int i = 0; i < wave.length; i++) {
			if (r1 > WAVE_R0[i]) {
				s += wave[i];
			}
		}
		return s;
	}

	// ---- the bound for a box ---------------------------------------------------------------------------------------------------------

	/** Sideways: how far any vertex in the box (world x0..x1, z0..z1) can be drawn from where it is. Infinite: no bound. Any thread. */
	public static double padH(double x0, double z0, double x1, double z1) {
		Bound b = bound;
		if (!on || b == null || (b.thi > LAST && !b.after)) {
			return Double.POSITIVE_INFINITY;
		}
		if (b.after) {
			return MARGIN; // (only up or down)
		}
		double r0 = nearest(b, x0, z0, x1, z1), r1 = farthest(b, x0, z0, x1, z1);
		if (r0 < b.nearR) {
			return Double.POSITIVE_INFINITY;
		}
		return MARGIN + push(b, r0, r1);
	}

	/** Up or down: how far any vertex in the box, its top at world height `yTop`, can be drawn from where it is. Any thread. */
	public static double padV(double x0, double z0, double x1, double z1, double yTop) {
		Bound b = bound;
		if (!on || b == null || (b.thi > LAST && !b.after)) {
			return Double.POSITIVE_INFINITY;
		}
		double r0 = nearest(b, x0, z0, x1, z1), r1 = farthest(b, x0, z0, x1, z1);
		if (r0 < b.nearR) {
			return Double.POSITIVE_INFINITY;
		}
		return MARGIN + vertical(b, r0, r1, yTop);
	}

	/** The most any land at all past the drop's zone can rise or fall (for Distant Horizons' height range), its top at most `yTop`. */
	public static double padVAll(double yTop) {
		Bound b = bound;
		if (!on || b == null || (b.thi > LAST && !b.after)) {
			return Double.POSITIVE_INFINITY;
		}
		return MARGIN + vertical(b, Math.max(b.nearR, 0.0), 1.0e7, yTop);
	}

	static double vertical(Bound b, double r0, double r1, double yTop) {
		if (b.after) {
			return shock(b.wave, r0, r1) + b.camRip + (r0 < AFTER_NEAR_R ? AFTER_NEAR_V : 0.0);
		}
		double ripple = rip(r0, r1, b.tlo, b.thi) + b.camRip;
		double v = ripple;
		if (b.thi > 12.0 && r0 < 600.0) {
			// (cp_squash: what stands over the level loses at most CP_FLAT of that; cp_groove at most CP_GROOVE)
			double lv0 = b.level * Math.min(r0 / 170.0, 1.0), lv1 = b.level * Math.min(r1 / 170.0, 1.0);
			double over = yTop - b.ty + ripple - Math.min(lv0, lv1);
			v += 0.35 * Math.max(over, 0.0) + 5.0;
			v += lift(b, r1) + push(b, r0, r1);
		}
		return v;
	}

	/** The highest cell land out to r1 can be in (0 to 5): past ring n's nearest chord it may be in cell n + 1. */
	private static int cellMax(double r1) {
		int i = 0;
		while (i < 5 && RING_MIN[i] <= r1) {
			i++;
		}
		return i;
	}

	private static double lift(Bound b, double r1) {
		int top = Math.min(cellMax(r1), 4);
		double m = 0.0;
		for (int i = 0; i <= top; i++) {
			m = Math.max(m, b.lift[i]);
		}
		return m;
	}

	private static double push(Bound b, double r0, double r1) {
		if (b.thi <= 12.0 || r0 >= 600.0) {
			return 0.0;
		}
		int top = Math.min(cellMax(r1), 4);
		double m = 0.0;
		for (int i = 0; i <= top; i++) {
			m = Math.max(m, b.push[i]);
		}
		return m;
	}

	private static double nearest(Bound b, double x0, double z0, double x1, double z1) {
		double dx = Math.max(Math.max(x0 - b.tx, b.tx - x1), 0.0), dz = Math.max(Math.max(z0 - b.tz, b.tz - z1), 0.0);
		return Math.hypot(dx, dz);
	}

	private static double farthest(Bound b, double x0, double z0, double x1, double z1) {
		double dx = Math.max(Math.abs(x0 - b.tx), Math.abs(x1 - b.tx)), dz = Math.max(Math.abs(z0 - b.tz), Math.abs(z1 - b.tz));
		return Math.hypot(dx, dz);
	}

	/**
	 * The most |fw_ripple(r, t)| can be for r in r0..r1 and t in tlo..thi. Each group: 0.706 SRC^2 u / q^3 exp(-x^2) b^1.5 |cos|, x =
	 * u SRC / (2 q^2), u = g s^2 / 4, q^2 = r^2 + CORE^2, b = 1 + q / RB; times the fade (1 - ss(11.6, 16, t)), largest at tlo.
	 */
	static double rip(double r0, double r1, double tlo, double thi) {
		if (thi < 6.0 || tlo > 16.0) {
			return 0.0;
		}
		double q0 = Math.sqrt(r0 * r0 + 400.0), q1 = Math.sqrt(r1 * r1 + 400.0);
		double b0 = 1.0 + q0 / 42.0;
		double a = 0.706 * 289.0 * b0 * Math.sqrt(b0) / (q0 * q0 * q0);
		double ustar = q1 * q1 / (8.5 * SQRT2);
		double sum = 0.0;
		for (int g = 0; g < 5; g++) {
			double s = thi - GROUP_T[g];
			if (s <= 0.0) {
				continue;
			}
			double u = Math.min(100.0 * s * s, ustar);
			double x = 8.5 * u / (q1 * q1);
			sum += GROUP_C[g] * a * u * Math.exp(-x * x);
		}
		double fade = 1.0 - FoldRings.ss(11.6f, 16.0f, (float) Math.max(tlo, 6.0));
		return sum * fade;
	}

	public static String describe() {
		Bound b = bound;
		if (b == null) {
			return "foldcull " + (on ? "on" : "off") + " none";
		}
		return String.format("foldcull %s window %.1f-%.1f %s near %.0f camrip %.2f lift %.1f push %.1f", on ? "on" : "off", b.tlo, b.thi,
				b.after ? "bounded after" : b.thi <= LAST ? "bounded" : "unbounded", b.nearR, b.camRip, b.lift[4], b.push[4]);
	}
}
