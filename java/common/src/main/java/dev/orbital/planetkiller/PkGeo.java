package dev.orbital.planetkiller;

import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.round;
import static dev.orbital.util.RustMath.vnoise;

import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The Planet Killer's numbers and shapes: strike.rs's `PK_*` constants and the functions of them (`pk_emitter`, `pk_crack*`,
 * `pk_depth*`, `pk_vol`, `pk_dig_t`, `pk_land_t`, `pk_flat_t`, `pk_queue_t`, `pk_cells`, `pk_forceload`). Times are floats and
 * everything else doubles, as the Rust has them, so each expression is worked out in the same type and order.
 */
final class PkGeo {
	private PkGeo() {}

	static final int N = 7;
	static final double H = 300.0;
	static final double SRC_R = 1100.0;
	static final double TOWER_H = 420.0;
	static final float BULGE = 0.7f;
	static final float STRUGGLE = 1.1f;
	static final float THRUST = 0.8f;
	static final float RAISE = 2.25f;
	static final float[] CATCH = {0.45f, 0.82f};
	static final float IGN0 = 3.05f;
	static final float IGN1 = 5.45f;
	static final float SHOOT = 1.14f;
	static final float MERGE = 7.6f;
	static final float DROP = 8.4f;
	static final float HIT = 8.5f;
	static final float BURST = 9.0f;
	static final float CUT = 17.65f;
	static final float POP = 18.55f;
	static final double BLAST = 340.0;
	static final int ABOVE = 24;
	static final int SKY = 72;
	static final double BOWL = 240.0;
	static final double FLOOR = 145.0;
	static final double WALL_D = 60.0;
	static final double SAG = 20.0;
	static final double SHAFT = 40.0;
	static final double SHAFT_D = 123.0;
	static final double TERRACE = 10.0;
	static final double EDGE = BOWL * 1.1;
	static final double LAND = EDGE + 4.0;
	static final double CORE = 64.0;
	static final double DIG0 = 2.0;
	static final double RATE = 1_500_000.0;
	static final float LATE = 28.6f;
	static final double RIM_H = 15.0;
	static final double CHAR = 380.0;
	static final double THROW = 380.0;
	static final int CRACKS = 12;
	static final double RIM = 236.0;
	static final double SEG = 12.0;
	static final double CRACK_V = 90.0;
	static final float CRACK_T = 0.9f;
	static final double LOAD = LAND + 8.0;
	static final double LOAD_OUT = CHAR + 4.0;
	static final int PARTS = 96;
	static final double SHAFT_MAX = SHAFT * 1.18 + 3.0 + 5.0 + 9.0 + 5.0;

	/** Tower i: where its foot stands (x, z) and when it fires: {x, z, t}. */
	static double[] emitter(int i, int seed, double[] point, float wing) {
		double side = i % 2 == 1 ? 1.0 : -1.0;
		double a = (double) wing + Math.PI + side * (double) ((i + 1) / 2) * 2.0 * Math.PI / (double) N + (mh(i, seed, 31) - 0.5) * 0.5;
		double r = SRC_R * (0.8 + 0.4 * mh(i, seed, 32));
		float t = IGN0 + (IGN1 - IGN0) * (float) i / (float) (N - 1) + (float) ((mh(i, seed, 33) - 0.5) * 0.12);
		return new double[] {point[0] + StrictMath.cos(a) * r, point[2] + StrictMath.sin(a) * r, t};
	}

	/** Fissure i: its heading out from the target, and how far it runs past RIM: {heading, length}. */
	static double[] crack(int i, int seed) {
		double a = ((double) i + 0.7 * mh(i, seed, 21)) * 2.0 * Math.PI / (double) CRACKS + mh(99, seed, 22) * 2.0 * Math.PI;
		return new double[] {a, 110.0 + 50.0 * mh(i, seed, 23)};
	}

	private static double crackOff(int i, int j, int seed) {
		return j == 0 ? 0.0 : (mh(i * 32 + j, seed, 24) - 0.5) * 0.12;
	}

	/** The heading of fissure i `u` blocks past RIM, as it wanders. */
	static double crackAt(int i, double u, int seed) {
		double q = Math.max(u, 0.0) / SEG;
		int j = (int) Math.floor(q);
		double f = q - Math.floor(q);
		double o0 = crackOff(i, j, seed), o1 = crackOff(i, j + 1, seed);
		return crack(i, seed)[0] + o0 + (o1 - o0) * f;
	}

	/** When fissure splits have run `u` blocks past RIM (after the burst): in jerks, four a second. */
	static float crackTime(double u) {
		double q = Math.max(u, 0.0) / CRACK_V * 4.0;
		double n = Math.floor(q), f = q - Math.floor(q);
		double x = 0.35 * (0.5 - StrictMath.sin(StrictMath.asin(1.0 - 2.0 * f) / 3.0));
		return CRACK_T + (float) ((n + x) / 4.0);
	}

	/** The ground dug out of the crater within `r` of its middle (strike.wgsl's pk_vol). */
	static double vol(double r) {
		double s = SHAFT, f = FLOOR, w = BOWL - FLOOR;
		double rs = Math.min(r, s);
		double v = Math.PI * rs * rs * SHAFT_D;
		if (r > s) {
			double rf = Math.min(r, f);
			double k = SAG / (f - s);
			v += 2.0 * Math.PI * ((WALL_D + k * f) * (rf * rf - s * s) / 2.0 - k * (rf * (rf * rf) - s * (s * s)) / 3.0);
		}
		if (r > f) {
			double u = Math.min((r - f) / w, 1.0);
			double u3 = u * (u * u);
			double u2 = u * u;
			v += 2.0 * Math.PI * WALL_D * w * (f * (u - u3 / 3.0) + w * (u * u / 2.0 - (u2 * u2) / 4.0));
		}
		return v;
	}

	/** When the crater `r` out is dug (strike.wgsl's pk_dig_t). */
	static float digT(double r) {
		double h = ABOVE;
		if (r <= CORE) {
			return BURST + (float) (DIG0 + (Math.PI * r * r * h + vol(r)) / RATE);
		}
		return landT(LAND) + (float) ((vol(r) - vol(CORE)) / RATE);
	}

	/** When the land `r` out is cleared, ABOVE up. */
	static float landT(double r) {
		double h = ABOVE;
		if (r <= LAND) {
			return digT(CORE) + (float) (Math.PI * Math.max(r * r - CORE * CORE, 0.0) * h / RATE);
		}
		return digT(EDGE) + (float) (Math.PI * (r * r - LAND * LAND) * h / RATE);
	}

	/** When the land `r` out past the crater is cleared, while the crater's walls are dug. */
	static float flatT(double r) {
		double x = Math.min(Math.max((r - LAND + 12.0) / (BLAST - LAND + 12.0), 0.0), 1.0);
		double e = EDGE + 12.0;
		return digT(Math.sqrt(FLOOR * FLOOR + x * (e * e - FLOOR * FLOOR))) + 0.001f;
	}

	/** When something due at `t` is queued: then, or once the plan nears its end, by LATE + 0.8, in order. */
	static float queueT(float t) {
		if (t <= LATE) {
			return t;
		}
		return LATE + 0.8f * (1.0f - (float) StrictMath.exp((double) (-(t - LATE) / 20.0f)));
	}

	/** How deep the crater is under the column at (dx, dz) from its middle (`bottom`: as deep as it goes). */
	static int depth(double dx, double dz, int seed, int bottom) {
		double r = Math.hypot(dx, dz);
		if (r > EDGE + 2.0) {
			return 0;
		}
		double ca = dx / Math.max(r, 1e-6), sa = dz / Math.max(r, 1e-6);
		double edge = BOWL * (1.0 + 0.07 * circ(ca, sa, 400.0, 90.0, seed ^ 0x11) + 0.03 * circ(ca, sa, 400.0, 24.0, seed ^ 0x12));
		if (r >= edge) {
			return 0;
		}
		double lip = SHAFT * (1.0 + 0.18 * circ(ca, sa, 120.0, 16.0, seed ^ 0x13));
		if (r < lip) {
			return bottom;
		}
		double fl = FLOOR * edge / BOWL;
		double d;
		if (r < fl) {
			d = WALL_D + SAG * (fl - r) / (fl - lip) + 8.0 * (vnoise(dx, dz, 26.0, seed ^ 0x14) - 0.5) + 3.0 * (vnoise(dx, dz, 8.0, seed ^ 0x15) - 0.5);
		} else {
			double u = (r - fl) / (edge - fl);
			double smooth = WALL_D * (1.0 - u * u);
			double ph = 0.5 + 0.5 * circ(ca, sa, 400.0, 70.0, seed ^ 0x16) + 0.35 * (vnoise(dx, dz, 40.0, seed ^ 0x17) - 0.5);
			double q = smooth / TERRACE + ph;
			double fr = q - (q < 0.0 ? Math.ceil(q) : Math.floor(q));
			double f = Math.min(Math.max((fr - 0.55) / 0.45, 0.0), 1.0);
			double stepped = (Math.floor(q) + f * f * (3.0 - 2.0 * f) - ph) * TERRACE;
			d = Math.min(Math.max(stepped, smooth * 0.35), smooth + 4.0) + 3.0 * (vnoise(dx, dz, 7.0, seed ^ 0x18) - 0.5);
		}
		int di = (int) round(d);
		return Math.min(Math.max(di, 0), Math.max(bottom, 0));
	}

	/** Noise along a circle (so it only turns with the angle), -1 to 1. */
	private static double circ(double ca, double sa, double rad, double scale, int k) {
		return vnoise(ca * rad + 1000.0, sa * rad + 1000.0, scale, k) * 2.0 - 1.0;
	}

	/** The chunk columns (x, z of their corner, how far out the middle of each is) within `r` of `point`, nearest first. */
	static List<double[]> cells(double[] point, double r) {
		return RustMath.pkCells(point[0], point[2], r);
	}

	/** The rectangles kept loaded from the start: the crater, the rim and the blast, and the far stretch of each fissure. */
	static List<int[]> forceload(double[] point, int seed) {
		List<int[]> out = new ArrayList<>(RustMath.pkLoadRows(point[0], point[2], 0.0, LOAD));
		for (int i = 0; i < CRACKS; i++) {
			double len = crack(i, seed)[1];
			int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
			double u = LOAD - RIM - 12.0;
			while (u <= len + 4.0) {
				double a = crackAt(i, Math.min(u, len), seed);
				int x = (int) Math.floor(point[0] + StrictMath.cos(a) * (RIM + u)), z = (int) Math.floor(point[2] + StrictMath.sin(a) * (RIM + u));
				x0 = Math.min(x0, x - 8);
				z0 = Math.min(z0, z - 8);
				x1 = Math.max(x1, x + 8);
				z1 = Math.max(z1, z + 8);
				u += 4.0;
			}
			if (x0 <= x1) {
				out.add(new int[] {x0, z0, x1, z1});
			}
		}
		return out;
	}
}
