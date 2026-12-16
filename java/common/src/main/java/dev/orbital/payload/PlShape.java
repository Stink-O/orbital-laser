package dev.orbital.payload;

import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.round;
import static dev.orbital.util.RustMath.vnoise;

/**
 * The crater's shape round the target, its edge wandering, and what the blast makes of each column (payload.rs's `Shape` and its
 * helpers). `scorched` and `ejecta` are public for the Carpet Bomb, whose carpet.rs uses payload.rs's.
 */
public final class PlShape {
	static final double TAU = 2.0 * Math.PI;
	/** The crater's mean radius and depth, how far its rim's heap reaches (in its radii), the land flattened out to FLAT, the grass charred out to CHAR, the rubble strewn out to RUBBLE. */
	static final double CRATER_R = 21.0, CRATER_D = 9.0, RIM = 1.65, FLAT = 85.0, CHAR = 100.0, RUBBLE = 105.0;
	/** Past the flattened land, a band this wide where the blast only half did its work. */
	static final double BAND = 24.0;
	/** A column the blast keeps as it is (`new_ground`'s None). */
	static final int KEPT = Integer.MIN_VALUE;

	final double cx, cz;
	final double[] ph;
	final int seed;

	PlShape(double cx, double cz, double[] ph, int seed) {
		this.cx = cx;
		this.cz = cz;
		this.ph = ph;
		this.seed = seed;
	}

	double wob(double a) {
		return 1.0 + 0.1 * Math.sin(3.0 * a + ph[0]) + 0.06 * Math.sin(5.0 * a + ph[1]) + 0.035 * Math.sin(9.0 * a + ph[2]);
	}

	/** How far out column (x, z) is, its angle, and how far in the crater's radii (r, angle, u). */
	double[] at(int x, int z) {
		double dx = x + 0.5 - cx, dz = z + 0.5 - cz;
		double r = Math.hypot(dx, dz);
		double a = Math.atan2(dz, dx);
		double rc = CRATER_R * wob(a) * (0.94 + 0.12 * vnoise(x, z, 7.0, seed ^ 0x31));
		return new double[] {r, a, r / rc};
	}

	double flat(double a) {
		return FLAT * (1.0 + 0.08 * Math.sin(2.0 * a + ph[2]) + 0.05 * Math.sin(7.0 * a + ph[0]));
	}

	/** How deep the crater is at u (its radii out): a bowl. */
	static double bowl(double u) {
		return u < 1.0 ? CRATER_D * Math.pow(1.0 - u * u, 0.75) : 0.0;
	}

	/** How high its rim's heap stands past it. */
	static double heap(double u) {
		if (u < 1.0 || u > RIM) {
			return 0.0;
		}
		double d = u - 1.12;
		return 3.4 * Math.exp(-(d * d) / 0.06) + 0.6 * (1.0 - (u - 1.0) / (RIM - 1.0));
	}

	/** The scorched ground of the crater's floor and walls: broad patches of one or another. */
	public static String scorched(int x, int y, int z, double u, int seed) {
		double n = vnoise(x + y * 0.37, z, 4.5, seed ^ 0x51);
		double m = vnoise(x, z - y * 0.5, 2.2, seed ^ 0x52);
		if (u < 0.55 && n > 0.62) {
			return "minecraft:blackstone";
		} else if (n > 0.7) {
			return "minecraft:basalt";
		} else if (n < 0.22) {
			return "minecraft:tuff";
		} else if (m > 0.72) {
			return "minecraft:gravel";
		} else if (m < 0.2) {
			return "minecraft:cobbled_deepslate";
		}
		return "minecraft:coarse_dirt";
	}

	/** The rim's heap: earth and broken rock thrown out of the crater. */
	public static String ejecta(int x, int y, int z, int seed) {
		double n = vnoise(x * 1.3 + y * 0.71, z * 1.3, 3.0, seed ^ 0x61);
		if (n > 0.74) {
			return "minecraft:cobblestone";
		} else if (n > 0.62) {
			return "minecraft:stone";
		} else if (n < 0.2) {
			return "minecraft:rooted_dirt";
		} else if (n < 0.45) {
			return "minecraft:coarse_dirt";
		}
		return "minecraft:dirt";
	}

	/** The charred grass round it: coarse dirt and podzol, patchier further out (null: left). */
	static String charred(int x, int z, double r, int seed) {
		double n = vnoise(x, z, 6.0, seed ^ 0x71);
		double m = vnoise(x, z, 2.0, seed ^ 0x72);
		double reach = 0.12 + 0.68 * Math.pow(1.0 - Math.min(Math.max((r - 30.0) / (CHAR - 30.0), 0.0), 1.0), 1.5);
		if (0.55 * n + 0.45 * m > 1.0 - reach) {
			return m > 0.66 ? "minecraft:podzol" : n > 0.7 ? "minecraft:dirt" : "minecraft:coarse_dirt";
		}
		return null;
	}

	/** How hard the blast still hits column (x, z) in the band past the flattened land: 1 at its inner edge, to 0 at its outer (-1: outside it). */
	double band(int x, int z) {
		double[] t = at(x, z);
		double e = t[0] - flat(t[1]);
		return e >= 0.0 && e < BAND ? 1.0 - e / BAND : -1.0;
	}

	/** A tree in the band knocked flat (more of them near the flattened land). */
	boolean knocked(PlLand.Column c, int x, int z) {
		if (c.trunk < 3 || c.fluid) {
			return false;
		}
		double p = band(x, z);
		return p >= 0.0 && mh(x * 92_821 ^ z * 68_917, seed, 0x91) < 0.55 * Math.pow(p, 1.3);
	}

	/** What the blast makes of column (x, z): KEPT, or its new ground's top. */
	int newGround(PlLand.Column c, int x, int z) {
		double[] t = at(x, z);
		double r = t[0], a = t[1], u = t[2];
		if (u < 1.0) {
			return c.g - (int) round(bowl(u));
		} else if (u < RIM) {
			return c.g + (int) round(heap(u));
		} else if (r < flat(a) || knocked(c, x, z)) {
			return c.g;
		}
		return KEPT;
	}

	/** Water or lava within a column's reach: dig nothing there or next to it. */
	static boolean wetNear(PlLand land, int bx, int bz, int x, int z) {
		int[][] ds = {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}};
		for (int[] d : ds) {
			PlLand.Column c = land.at(bx, bz, x + d[0], z + d[1]);
			if (c != null && c.fluid) {
				return true;
			}
		}
		return false;
	}

	/** When the blast reaches radius r of the land (its edits go in from the middle out with the shockwave). */
	static float wave(double r) {
		return PayloadLand.PL_HIT + 0.05f + (float) (r / 343.0);
	}

	float waveAt(int x, int z) {
		return wave(Math.hypot(x + 0.5 - cx, z + 0.5 - cz));
	}

	/** How far down the ground under column (x, z)'s new floor `top` is opened to its neighbours (nuke.rs's seal_lo). */
	static int sealLo(PlLand land, int bx, int bz, int x, int z, int top, double r, double ang, double u) {
		double rc = u > 1e-6 ? r / u : CRATER_R;
		double ca = Math.cos(ang), sa = Math.sin(ang);
		int lo = top;
		int[][] ds = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
		for (int[] d : ds) {
			PlLand.Column n = land.at(bx, bz, x + d[0], z + d[1]);
			if (n == null) {
				continue;
			}
			double un = u + (d[0] * ca + d[1] * sa) / rc;
			int f = un < 1.0 ? n.g - (int) round(bowl(Math.max(un, 0.0))) : n.g;
			lo = Math.min(lo, f);
		}
		return lo - 3;
	}
}
