package dev.orbital.crystalbloom;

import static dev.orbital.crystalbloom.CbUtil.TAU;
import static dev.orbital.crystalbloom.CbUtil.cross;
import static dev.orbital.crystalbloom.CbUtil.h3;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.crystalbloom.CbUtil.norm;
import static dev.orbital.util.RustMath.vnoise;
import dev.orbital.util.RustMath;

/**
 * What crystal.rs works out about the spires and their pieces, and the crater's shape: where each spire stands, how it
 * leans and where it breaks, the pieces it breaks into and how they are thrown, the crater's depth and the fissures'
 * paths. All of it is strike.wgsl's / crystalbloom.wgsl's (`cb_*`) again, in the same order of arithmetic: keep them in step.
 * Numbers that are `f32` in the Rust are floats here, widened where the Rust widens them.
 */
final class CbGeo {
	private CbGeo() {}

	static final int N = 46;
	static final int LEADS = 6;
	static final double FIELD = 150.0;
	static final double SINK = 40.0;
	static final double STUMP = 0.5;
	static final float PUNCH0 = 3.5f;
	static final float PUNCH_DT = 0.62f;
	static final float BULGE = 0.7f;
	static final float STRUGGLE = 0.9f;
	static final float BLOOM0 = 7.6f;
	static final float BLOOM_V = 4.6f;
	static final float RES = 14.0f;
	static final float DET = 22.0f;
	static final double G = 22.0;
	static final double BOWL = 88.0;
	static final double BOWL_D = 28.0;
	static final int RIM_D = 14;
	static final double WELL = 10.0;
	static final double DIG_V = 70.0;
	static final double SLACK = 8.0;
	static final int CRACKS = 9;
	static final double CRACK_R = 205.0;
	static final double SHOCK_V = 170.0;
	static final double BLAST = 130.0;
	static final int ABOVE = 24;
	static final int CROWN = 14;
	static final double CORE = 16.0;
	static final double FROST = 165.0;
	static final double STREW = 235.0;
	static final double LOAD = 240.0;

	static final double WEDGE = 0.5;
	static final double WEDGE_K = 0.003;
	static final double WEDGE_MAX = 0.4;
	static final double IMPACT = 0.15;
	static final double LAND_SCALE = 0.5;

	/** Each crystal colour's blocks: body, glassy skin, bands across it, glowing heart. In strike.wgsl's cb_hue order. */
	static final String[][] FAMILY = {
		{"minecraft:amethyst_block", "minecraft:purple_stained_glass", "minecraft:magenta_stained_glass", "minecraft:pearlescent_froglight"},
		{"minecraft:amethyst_block", "minecraft:magenta_stained_glass", "minecraft:pink_stained_glass", "minecraft:pearlescent_froglight"},
		{"minecraft:calcite", "minecraft:pink_stained_glass", "minecraft:magenta_stained_glass", "minecraft:pearlescent_froglight"},
		{"minecraft:quartz_block", "minecraft:white_stained_glass", "minecraft:light_blue_stained_glass", "minecraft:sea_lantern"},
		{"minecraft:packed_ice", "minecraft:light_blue_stained_glass", "minecraft:cyan_stained_glass", "minecraft:sea_lantern"},
		{"minecraft:blue_ice", "minecraft:blue_stained_glass", "minecraft:light_blue_stained_glass", "minecraft:sea_lantern"},
	};

	/** The colour the pass shows a hue in once they have burst. */
	static int family(double hue) {
		return (int) (RustMath.remEuclid(hue + 0.45, 1.0) * 6.0) % 6;
	}

	/** Spire i: its foot off the target (x, z), when it sets off, how tall it grows (strike.wgsl's cb_place). */
	static double[] place(int i, float seed) {
		int s = RustMath.u32(seed);
		int u = i;
		if (i < 5) {
			double a = mh(0, s, 1) * TAU + i * 2.39996 + (mh(u, s, 2) - 0.5) * 0.5;
			double r = 42.0 + 34.0 * mh(u, s, 3);
			double t = (double) PUNCH0 + i * (double) PUNCH_DT + (mh(u, s, 4) - 0.5) * 0.12;
			return new double[] {StrictMath.cos(a) * r, StrictMath.sin(a) * r, t, 170.0 + 80.0 * mh(u, s, 5)};
		}
		if (i == 5) {
			return new double[] {(mh(u, s, 3) - 0.5) * 4.0, (mh(u, s, 4) - 0.5) * 4.0, (double) PUNCH0 + 5.0 * (double) PUNCH_DT + 0.1, 330.0};
		}
		int c = (i - 6) / 4;
		int j = (i - 6) % 4;
		double fc = c;
		double ac = mh(7, s, 6) * TAU + fc * 2.39996 + (mh(c, s, 7) - 0.5) * 0.4;
		double rc = 34.0 + 108.0 * Math.sqrt((fc + 0.5) / 10.0) + (mh(c, s, 8) - 0.5) * 16.0;
		double x = StrictMath.cos(ac) * rc, z = StrictMath.sin(ac) * rc;
		if (j > 0) {
			double aj = ac + (j - 2.0) * 1.9 + (mh(u, s, 9) - 0.5) * 1.2;
			double dj = 7.0 + 11.0 * mh(u, s, 10);
			x += StrictMath.cos(aj) * dj;
			z += StrictMath.sin(aj) * dj;
		}
		double r = Math.hypot(x, z);
		double big = j == 0 ? 0.75 + 0.25 * mh(u, s, 11) : 0.25 + 0.45 * mh(u, s, 11);
		double h = (36.0 + 230.0 * big * big) * (1.0 - 0.45 * RustMath.clamp(r / FIELD, 0.0, 1.0));
		double t = (double) BLOOM0 + (double) BLOOM_V * RustMath.clamp(r / FIELD, 0.0, 1.0) + 0.35 * mh(u, s, 12) + 0.12 * j;
		return new double[] {x, z, t, h};
	}

	/** Spire i's radius, lean off upright, which way it leans, and its turn about its axis (strike.wgsl's cb_form). */
	static double[] form(int i, float seed, double[] p) {
		int s = RustMath.u32(seed);
		int u = i;
		double out = StrictMath.atan2(p[1], p[0]);
		if (i == 5) {
			return new double[] {30.0, 0.035, mh(u, s, 13) * TAU, mh(u, s, 14) * TAU};
		}
		double r = 5.0 + p[3] * 0.08 + 3.0 * mh(u, s, 15);
		double lean = 0.14 + 0.36 * mh(u, s, 16);
		double hd = out + (mh(u, s, 17) - 0.5) * 1.3;
		if (i < 5) {
			r = 19.0 + 6.0 * mh(u, s, 15);
			lean = 0.08 + 0.14 * mh(u, s, 16);
		} else if ((i - 6) % 4 > 0) {
			int c = (i - 6) / 4;
			double[] m = place(6 + c * 4, seed);
			hd = StrictMath.atan2(p[1] - m[1], p[0] - m[0]) + (mh(u, s, 17) - 0.5) * 0.7;
			lean = 0.3 + 0.45 * mh(u, s, 16);
		}
		return new double[] {r, lean, hd, mh(u, s, 14) * TAU};
	}

	/** Where spire i breaks as they burst: the height up its axis (0: it shatters whole), and the break's tilt (strike.wgsl's cb_break). */
	static double[] brk(int i, float seed, double h) {
		int s = RustMath.u32(seed);
		int u = i;
		if (i == 5) {
			return new double[3];
		}
		if (!(i < LEADS || (i - 6) % 4 == 0 || mh(u, s, 26) < 0.3)) {
			return new double[3];
		}
		double bh = RustMath.clamp(h * (0.06 + 0.14 * mh(u, s, 18)), 6.0, 34.0);
		double ta = mh(u, s, 19) * TAU;
		double tl = 0.25 + 0.55 * mh(u, s, 20);
		return new double[] {bh, StrictMath.cos(ta) * tl, StrictMath.sin(ta) * tl};
	}

	static double hue(int i, float seed, double[] p) {
		return RustMath.remEuclid(0.13 * i + mh(i, RustMath.u32(seed), 23) * 0.18 + StrictMath.atan2(p[1], p[0]) / TAU * 0.6, 1.0);
	}

	/** A frame round axis `a`, turned `rot` about it (strike.wgsl's cb_frame). */
	static double[][] frame(double[] a, double rot) {
		double[] u = norm(cross(a, new double[] {0.0, 0.0, 1.0}));
		double[] w = cross(u, a);
		double c = StrictMath.cos(rot), s = StrictMath.sin(rot);
		return new double[][] {
			{u[0] * c + w[0] * s, u[1] * c + w[1] * s, u[2] * c + w[2] * s},
			{-u[0] * s + w[0] * c, -u[1] * s + w[1] * c, -u[2] * s + w[2] * c}};
	}

	/** When the crater `r` out is dug (strike.wgsl's cb_dig_t). */
	static float digT(double r) {
		return DET + 0.1f + (float) (r / DIG_V);
	}

	/** Fissure i: its heading and how far out it runs (strike.wgsl's cb_crack). */
	static double[] crack(int i, float seed) {
		int s = RustMath.u32(seed);
		double a = (i + 0.7 * mh(i, s, 31)) * TAU / CRACKS + mh(99, s, 32) * TAU;
		return new double[] {a, BOWL + 50.0 + (CRACK_R - BOWL - 50.0) * mh(i, s, 33)};
	}

	/** Fissure i's heading `r` out as it wanders. */
	static double crackA(int i, double r, float seed) {
		double fi = i;
		return crack(i, seed)[0] + 0.08 * StrictMath.sin(r * 0.05 + fi * 3.0) + 0.04 * StrictMath.sin(r * 0.13 + fi);
	}

	/** When the fissures open `r` out (strike.wgsl's cb_crack_t). */
	static float crackT(double r) {
		float shock = DET + 0.2f + (float) (r / SHOCK_V);
		return Math.max(shock, digT(r + 20.0) + 0.05f);
	}

	/** How many cuts spire i breaks into across, and so on (strike.wgsl's cb_nseg). */
	static int nseg(double r, double span) {
		return Math.max(2, Math.min(6, (int) (span / (10.0 + r * 1.1))));
	}

	/** How high up its axis cut k of spire i is (strike.wgsl's cb_cut_h). */
	static double cutH(int i, int k, int nseg, double h0, double span, float seed) {
		double tot = 0.0, at = 0.0;
		for (int j = 0; j < nseg; j++) {
			double w = 0.45 + h3(i * 16 + j, 501, RustMath.u32(seed))[0];
			if (j < k) {
				at += w;
			}
			tot += w;
		}
		return h0 + span * at / tot;
	}

	/** The crater's depth r out, as a piece falling in it meets it (strike.wgsl's cb_bowl_dep). */
	static double bowlDep(double r) {
		if (r < BOWL) {
			double u = r / BOWL;
			return BOWL_D * StrictMath.pow(1.0 - u * u, 0.75);
		}
		return 0.0;
	}

	static double wellR(double ca, double sa, int seed) {
		return WELL * (1.0 + 0.2 * (vnoise(ca * 60.0 + 1000.0, sa * 60.0 + 1000.0, 9.0, seed ^ 0x504) * 2.0 - 1.0));
	}

	/** How deep the crater is under (dx, dz) from its middle (blocks under the target's ground; `bottom` as deep as it goes). */
	static int depth(double dx, double dz, int seed, int bottom) {
		double r = Math.hypot(dx, dz);
		if (r > BOWL * 1.12) {
			return 0;
		}
		double ca = dx / Math.max(r, 1e-6), sa = dz / Math.max(r, 1e-6);
		if (r < wellR(ca, sa, seed)) {
			return bottom;
		}
		double edge = BOWL * (1.0 + 0.08 * round(ca, sa, 300.0, 70.0, seed ^ 0x501) + 0.03 * round(ca, sa, 300.0, 20.0, seed ^ 0x502));
		if (r >= edge) {
			return 0;
		}
		double u = r / edge;
		double d = BOWL_D * StrictMath.pow(1.0 - u * u, 0.75) + 2.5 * (vnoise(dx, dz, 14.0, seed ^ 0x503) - 0.5);
		return (int) RustMath.clamp(RustMath.round(d), 0.0, Math.max(bottom, 0));
	}

	private static double round(double ca, double sa, double rad, double scale, int seed) {
		return vnoise(ca * rad + 1000.0, sa * rad + 1000.0, scale, seed) * 2.0 - 1.0;
	}
}
