package dev.orbital.rod;

import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.round;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.land.Land;

/** The crater's shape round the target, its edge wandering, and what the blast makes of each column (rod.rs's `Shape` and its helpers). */
final class RdLandShape {
	static final double TAU = 2.0 * Math.PI;
	/**
	 * The crater's mean radius and depth, how far its rim's heap reaches (in its radii), the land flattened and the trees felled
	 * out to FLAT, the grass dusted out to CHAR, the rubble strewn out to RUBBLE.
	 */
	static final double CRATER_R = 60.0, CRATER_D = 50.0, RIM = 1.5, FLAT = 200.0, CHAR = 160.0, RUBBLE = 250.0;
	/** Past the flattened land, a band this wide where the blast only half did its work. */
	static final double BAND = 40.0;
	/** The rays the ejecta lie in round the crater (the dusting and the rubble follow them). */
	static final double RAYS = 17.0;
	/** The impact's height over the ground, and the strike's moment (rod.rs's RD_BURST, RD_HIT). */
	static final double BURST = 0.0;
	static final float HIT = 7.0f;

	final double cx, cz;
	final double[] ph;
	final int seed;

	RdLandShape(double cx, double cz, double[] ph, int seed) {
		this.cx = cx;
		this.cz = cz;
		this.ph = ph;
		this.seed = seed;
	}

	double wob(double a) {
		return 1.0 + 0.06 * Math.sin(3.0 * a + ph[0]) + 0.04 * Math.sin(5.0 * a + ph[1]) + 0.025 * Math.sin(9.0 * a + ph[2]);
	}

	/** How far out column (x, z) is, its angle, and how far in the crater's radii (r, angle, u). */
	double[] at(int x, int z) {
		double dx = (double) x + 0.5 - cx, dz = (double) z + 0.5 - cz;
		double r = Math.hypot(dx, dz);
		double a = Math.atan2(dz, dx);
		// (its wall rough but not fluted: steep as it is, finer noise on its edge would stand it up in spikes)
		double rc = CRATER_R * wob(a) * (0.97 + 0.06 * vnoise((double) x, (double) z, 14.0, seed ^ 0x31));
		return new double[] {r, a, r / rc};
	}

	double flat(double a) {
		return FLAT * (1.0 + 0.08 * Math.sin(2.0 * a + ph[2]) + 0.05 * Math.sin(7.0 * a + ph[0]));
	}

	/** How strongly bearing `a` lies in one of the ejecta's rays (0 to 1: about RAYS of them round it, uneven, each its own width and reach). */
	double ray(double a) {
		double k = RAYS / Math.PI;
		double st = vnoise(Math.cos(a) * k, Math.sin(a) * k, 1.0, seed ^ 0x73);
		return clamp01((st - 0.5) / 0.25);
	}

	private static double clamp01(double v) {
		return Math.min(Math.max(v, 0.0), 1.0);
	}

	/** How deep the crater is at u (its radii out): a punch, not a bowl: a broad floor, its walls dropping steeply under the rim. */
	static double bowl(double u) {
		if (u >= 1.0) {
			return 0.0;
		}
		return CRATER_D * Math.pow(1.0 - Math.pow(u, 5.0), 0.6);
	}

	/** The rim's heap past the edge (u in crater radii), ragged (`n`, 0 to 1, breaks it up): a ridge some ten high just past the edge. */
	static double heap(double u, double n) {
		if (u < 1.0 || u > RIM) {
			return 0.0;
		}
		double e = u - 1.05;
		double ridge = 9.0 * Math.exp(-(e * e) / 0.004) + 3.5 * (1.0 - (u - 1.0) / (RIM - 1.0));
		return ridge * (0.4 + 0.9 * n);
	}

	/**
	 * The crater's floor and walls, hallowed by it: its floor lined in white and gold, dark fused rock in patches low on the floor
	 * round the rod's foot for contrast; up its walls calcite, smooth stone, end stone and quartz bricks, gold in seams, some plain stone.
	 */
	static String scorched(int x, int y, int z, double u, int seed) {
		double n = vnoise((double) x + (double) y * 0.37, (double) z, 4.0, seed ^ 0x51);
		double m = vnoise((double) x, (double) z - (double) y * 0.5, 2.2, seed ^ 0x52);
		double g = vnoise((double) x, (double) z, 3.0, seed ^ 0x53);
		double f = mh(x * 73_856_093 ^ y * 19_349_663 ^ z * 83_492_791, seed, 0x54);
		if (u < 0.62) {
			if (u < 0.4 && g > 0.68) {
				return m > 0.55 ? "minecraft:tinted_glass" : n > 0.5 ? "minecraft:obsidian" : "minecraft:blackstone";
			} else if (f < 0.03) {
				return m > 0.5 ? "minecraft:glowstone" : "minecraft:shroomlight";
			} else if (n > 0.78) {
				return f < 0.3 ? "minecraft:raw_gold_block" : "minecraft:gold_block";
			} else if (f < 0.05) {
				return n > 0.5 ? "minecraft:white_glazed_terracotta" : "minecraft:yellow_glazed_terracotta";
			} else if (f < 0.065) {
				return "minecraft:amethyst_block";
			} else if (m > 0.62) {
				return "minecraft:calcite";
			} else if (n < 0.25) {
				return "minecraft:chiseled_quartz_block";
			} else if (m < 0.3) {
				return "minecraft:quartz_pillar";
			} else if (n > 0.55) {
				return "minecraft:smooth_quartz";
			}
			return "minecraft:quartz_block";
		} else if (n > 0.8 && m > 0.45) {
			return "minecraft:gold_block";
		} else if (f < 0.02) {
			return "minecraft:glowstone";
		} else if (n > 0.66) {
			return "minecraft:quartz_bricks";
		} else if (n < 0.2) {
			return "minecraft:stone";
		} else if (m > 0.68) {
			return "minecraft:end_stone";
		} else if (m < 0.25) {
			return "minecraft:smooth_stone";
		}
		return "minecraft:calcite";
	}

	/**
	 * The rim's heap: the ground thrown out of the crater and turned over as it landed, the deep rock on top bleached white by it, the
	 * soil under it; `k`: how far up the heap (0 its foot, 1 its top).
	 */
	static String ejecta(int x, int y, int z, double k, int seed) {
		double n = vnoise((double) x * 1.3 + (double) y * 0.71, (double) z * 1.3, 3.0, seed ^ 0x61);
		k = k + 0.3 * (n - 0.5);
		if (k > 0.62) {
			return n > 0.82 ? "minecraft:raw_gold_block" : n > 0.6 ? "minecraft:calcite" : n < 0.3 ? "minecraft:end_stone" : "minecraft:diorite";
		} else if (k > 0.3) {
			return n > 0.7 ? "minecraft:calcite" : n > 0.45 ? "minecraft:smooth_stone" : n < 0.2 ? "minecraft:andesite" : "minecraft:stone";
		} else if (n < 0.35) {
			return "minecraft:rooted_dirt";
		} else if (n < 0.6) {
			return "minecraft:coarse_dirt";
		}
		return "minecraft:dirt";
	}

	/**
	 * The grass round it blessed by what the crater threw out: in rays running out from it white and gold, all over just past the rim;
	 * round them, and further out along them, the grass gone pale (pale moss) out to about CHAR (the longest rays further). Null: left.
	 */
	String charred(int x, int z, double r, double a, int seed) {
		double n = vnoise((double) x, (double) z, 5.0, seed ^ 0x71);
		double m = vnoise((double) x, (double) z, 2.0, seed ^ 0x72);
		double f = mh(x * 73_856_093 ^ z * 19_349_663, seed, 0x74);
		double ray = ray(a);
		double reach = CRATER_R * 1.9 + (CHAR * 1.3 - CRATER_R * 1.9) * ray;
		double k = Math.pow(1.0 - clamp01((r - CRATER_R * RIM) / Math.max(reach - CRATER_R * RIM, 1.0)), 0.8);
		double v = 0.6 * n + 0.4 * m;
		double w = k * (0.55 + 0.45 * ray) + 0.08;
		if (v < w) {
			if (f < 0.02) {
				return "minecraft:glowstone";
			} else if (f < 0.03) {
				return "minecraft:shroomlight";
			} else if (f < 0.07) {
				return "minecraft:gold_block";
			} else if (m > 0.66) {
				return "minecraft:quartz_block";
			} else if (n > 0.62) {
				return "minecraft:calcite";
			}
			return "minecraft:white_concrete";
		} else if (v < w + 0.22 && k > 0.0) {
			return "minecraft:pale_moss_block";
		}
		return null;
	}

	/** A white flower on the blessed grass (pale moss) now and then, where nothing stands (null: none). */
	static String blessedFlower(int x, int z, int seed) {
		double f = mh(x * 19_349_663 ^ z * 73_856_093, seed, 0x75);
		if (f < 0.05) {
			return "minecraft:lily_of_the_valley";
		} else if (f < 0.09) {
			return "minecraft:oxeye_daisy";
		}
		return null;
	}

	/** How hard the blast still hits a column (`r`, `a` from `at`) in the band past the flattened land: 1 at its inner edge, to 0 at its outer (-1: outside it). */
	double bandRa(double r, double a) {
		double e = r - flat(a);
		return e >= 0.0 && e < BAND ? 1.0 - e / BAND : -1.0;
	}

	double band(int x, int z) {
		double[] t = at(x, z);
		return bandRa(t[0], t[1]);
	}

	/** A tree in the band knocked flat (more of them near the flattened land). */
	boolean knockedRa(Land.Column c, int x, int z, double r, double a) {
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
			double n = vnoise((double) x, (double) z, 8.0, seed ^ 0x35);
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

	/**
	 * How far down the ground under column (x, z)'s new floor `top` is opened to its neighbours: down past the lowest of their
	 * new floors, so the water and lava in the ground there are sealed over the whole of the face the crater bares.
	 */
	/** The four sides of a column. */
	private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

	static int sealLo(RdLand land, int bx, int bz, int x, int z, int top, double r, double ang, double u) {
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
}
