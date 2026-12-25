package dev.orbital.nuke;

import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.round;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.land.Land;

/** The crater's shape round the target, its edge wandering, and what the blast makes of each column (nuke.rs's `Shape` and its helpers). */
public final class NkLandShape {
	public static final double TAU = 2.0 * Math.PI;
	/**
	 * The crater's mean radius and depth, how far its rim's heap reaches (in its radii), the land flattened and the trees felled
	 * out to FLAT, the grass charred out to CHAR, the rubble strewn out to RUBBLE.
	 */
	public static final double CRATER_R = 100.0, CRATER_D = 40.0, RIM = 1.4, FLAT = 230.0, CHAR = 290.0, RUBBLE = 280.0;
	/** Past the flattened land, a band this wide where the blast only half did its work. */
	public static final double BAND = 70.0;
	/** The burst's height over the ground, and the strike's moment (nuke.rs's NK_BURST, NK_HIT). */
	public static final double BURST = 12.0;
	static final float HIT = 11.0f;

	public final double cx, cz;
	final double[] ph;
	public final int seed;

	public NkLandShape(double cx, double cz, double[] ph, int seed) {
		this.cx = cx;
		this.cz = cz;
		this.ph = ph;
		this.seed = seed;
	}

	double wob(double a) {
		return 1.0 + 0.1 * Math.sin(3.0 * a + ph[0]) + 0.06 * Math.sin(5.0 * a + ph[1]) + 0.035 * Math.sin(9.0 * a + ph[2]);
	}

	/** How far out column (x, z) is, its angle, and how far in the crater's radii (r, angle, u). */
	public double[] at(int x, int z) {
		double dx = (double) x + 0.5 - cx, dz = (double) z + 0.5 - cz;
		double r = Math.hypot(dx, dz);
		double a = Math.atan2(dz, dx);
		double rc = CRATER_R * wob(a) * (0.94 + 0.12 * vnoise((double) x, (double) z, 7.0, seed ^ 0x31));
		return new double[] {r, a, r / rc};
	}

	public double flat(double a) {
		return FLAT * (1.0 + 0.08 * Math.sin(2.0 * a + ph[2]) + 0.05 * Math.sin(7.0 * a + ph[0]));
	}

	private static double clamp01(double v) {
		return Math.min(Math.max(v, 0.0), 1.0);
	}

	/** How deep the crater is at u (its radii out): a bowl, its walls stepped in terraces five deep, the steps rounded off. */
	public static double bowl(double u) {
		if (u >= 1.0) {
			return 0.0;
		}
		double d = CRATER_D * Math.pow(1.0 - u * u, 0.7);
		double k = d / 5.0;
		double fl = Math.floor(k);
		double q = clamp01(((k - Math.floor(k)) - 0.55) / 0.45);
		double step = fl + q * q;
		// (the floor itself not stepped)
		double w = clamp01((u - 0.35) / 0.2);
		return d * (1.0 - w) + step * 5.0 * w;
	}

	/** The rim's heap past the edge (u in crater radii), ragged (`n`, 0 to 1, breaks it up). */
	public static double heap(double u, double n) {
		if (u < 1.0 || u > RIM) {
			return 0.0;
		}
		double e = u - 1.07;
		double ridge = 10.0 * Math.exp(-(e * e) / 0.006) + 3.0 * (1.0 - (u - 1.0) / (RIM - 1.0));
		return ridge * (0.35 + 0.95 * n);
	}

	/** The scorched ground of the crater's floor and walls: broad patches of one or another. */
	static String scorched(int x, int y, int z, double u, int seed) {
		double n = vnoise((double) x + (double) y * 0.37, (double) z, 4.5, seed ^ 0x51);
		double m = vnoise((double) x, (double) z - (double) y * 0.5, 2.2, seed ^ 0x52);
		// (the middle of the floor fused by the fireball into a greenish glass, in a few glazed patches)
		double g = vnoise((double) x, (double) z, 3.0, seed ^ 0x53);
		if (u < 0.42 && g > 0.66) {
			return "minecraft:green_stained_glass";
		} else if (u < 0.55 && n > 0.62) {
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
	static String ejecta(int x, int y, int z, int seed) {
		double n = vnoise((double) x * 1.3 + (double) y * 0.71, (double) z * 1.3, 3.0, seed ^ 0x61);
		double m = vnoise((double) x, (double) z + (double) y * 1.7, 5.0, seed ^ 0x62);
		if (m > 0.78) {
			return "minecraft:deepslate";
		} else if (m < 0.14) {
			return "minecraft:tuff";
		} else if (n > 0.74) {
			return "minecraft:cobblestone";
		} else if (n > 0.6) {
			return "minecraft:stone";
		} else if (n < 0.2) {
			return "minecraft:rooted_dirt";
		} else if (n < 0.45) {
			return "minecraft:coarse_dirt";
		}
		return "minecraft:dirt";
	}

	/** The charred grass round it, in streaks running out from the middle that carry it further out along them (null: left). */
	public static String charred(int x, int z, double r, double a, int seed) {
		double n = vnoise((double) x, (double) z, 6.0, seed ^ 0x71);
		double m = vnoise((double) x, (double) z, 2.0, seed ^ 0x72);
		double k = 11.0 + 0.004 * r;
		double st = vnoise(Math.cos(a) * k, Math.sin(a) * k, 1.0, seed ^ 0x73);
		double out = Math.max(r + 45.0 * (st - 0.5), 0.0);
		double reach = 0.25 + 0.7 * Math.pow(1.0 - clamp01((out - CRATER_R * 1.5) / (CHAR - CRATER_R * 1.5)), 1.3) + 0.22 * (st - 0.5);
		if (0.55 * n + 0.45 * m > 1.0 - reach) {
			return m > 0.66 ? "minecraft:podzol" : n > 0.7 ? "minecraft:dirt" : "minecraft:coarse_dirt";
		}
		return null;
	}

	/** How hard the blast still hits a column (`r`, `a` from `at`) in the band past the flattened land: 1 at its inner edge, to 0 at its outer (-1: outside it). */
	public double bandRa(double r, double a) {
		double e = r - flat(a);
		return e >= 0.0 && e < BAND ? 1.0 - e / BAND : -1.0;
	}

	double band(int x, int z) {
		double[] t = at(x, z);
		return bandRa(t[0], t[1]);
	}

	/** A tree in the band knocked flat (more of them near the flattened land). */
	public boolean knockedRa(Land.Column c, int x, int z, double r, double a) {
		if (c.trunk < 3 || c.fluid) {
			return false;
		}
		double p = bandRa(r, a);
		return p >= 0.0 && mh(x * 92_821 ^ z * 68_917, seed, 0x91) < 0.75 * Math.pow(p, 1.1);
	}

	boolean knocked(Land.Column c, int x, int z) {
		double[] t = at(x, z);
		return knockedRa(c, x, z, t[0], t[1]);
	}

	/** A column the blast keeps as it is (`new_ground`'s None). */
	static final int KEPT = Integer.MIN_VALUE;

	/** What the blast makes of column (x, z): KEPT, or its new ground's top (`rau`: `at`'s). */
	int newGroundAt(Land.Column c, int x, int z, double r, double a, double u) {
		if (u < 1.0) {
			return c.g - (int) round(bowl(u));
		} else if (u < RIM) {
			double n = vnoise((double) x, (double) z, 4.0, seed ^ 0x35);
			return c.g + (int) round(heap(u, n));
		} else if (r < flat(a) || knockedRa(c, x, z, r, a)) {
			return c.g;
		}
		return KEPT;
	}

	int newGround(Land.Column c, int x, int z) {
		double[] t = at(x, z);
		return newGroundAt(c, x, z, t[0], t[1], t[2]);
	}

	/** The four sides of a column. */
	private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

	/**
	 * How far down the ground under column (x, z)'s new floor `top` is opened to its neighbours: down past the lowest of their
	 * new floors, so the water and lava in the ground there are sealed over the whole of the face the crater bares.
	 */
	static int sealLo(NkLand land, int bx, int bz, int x, int z, int top, double r, double ang, double u) {
		double rc = u > 1e-6 ? r / u : CRATER_R;
		double ca = Math.cos(ang), sa = Math.sin(ang);
		int lo = top;
		for (int[] d : SIDES) {
			Land.Column n = land.at(bx, bz, x + d[0], z + d[1]);
			if (n == null) {
				continue;
			}
			double un = u + ((double) d[0] * ca + (double) d[1] * sa) / rc;
			int f = un < 1.0 ? n.g - (int) round(bowl(Math.max(un, 0.0))) : n.g;
			lo = Math.min(lo, f);
		}
		return lo - 3;
	}

	/** What a column at radius r is expected to change (blocks), for the wave's pace. */
	static double cost(double r) {
		double u = r / CRATER_R;
		if (u < 1.0) {
			return bowl(u) + 8.0;
		} else if (u < RIM) {
			return heap(u, 0.5) + 8.0;
		} else if (r < FLAT) {
			// (the trees swept off and their crowns tidied: a lot of light for the game to work out again)
			return 10.0;
		} else if (r < (double) NkLand.READ) {
			return 6.0;
		}
		// (the flash's: few blocks, but its parts are worked out last, and the wave waits for them)
		return 2.2;
	}
}
