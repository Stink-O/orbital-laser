package dev.orbital.convergence;

import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.remEuclid;
import static dev.orbital.util.RustMath.round;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.land.Land;

/**
 * The crater's shape round the target, its edge wandering, split down the middle along the seam between the Nether's half and the
 * Aether's, and what the blast makes of each column (convergence.rs's `Shape` and its helpers, `nether_top`, `pale_top`).
 */
final class CvLandShape {
	static final double TAU = 2.0 * Math.PI;
	/**
	 * The crater's mean radius and depth (`cr()`, `cdp()`: the Rust's `/orbital tune crater` and `depth`, which the port does not have, so
	 * their defaults), how far its rim's heap reaches (in its radii), the land flattened and the trees felled out to FLAT, the grass turned
	 * out to CHAR (`cv_char()`), the rubble strewn out to RUBBLE.
	 */
	static final double CRATER_R = 84.0, CRATER_D = 42.0, RIM = 1.5, FLAT = 190.0, CHAR = 220.0, RUBBLE = 250.0;
	/** Past the flattened land, a band this wide where the blast only half did its work. */
	static final double BAND = 40.0;
	/** The rays the ejecta lie in round the crater (the turned grass and the rubble follow them). */
	static final double RAYS = 17.0;
	/** The burst's height over the ground and the strike's moment (convergence.rs's CV_BURST, CV_HIT). */
	static final double BURST = 14.0;
	static final float HIT = 26.0f;
	/** The seam's width across, blocks. */
	static final double SEAM_W = 1.6;

	final double cx, cz;
	final double[] ph;
	final int seed;
	/** The seam's bearing (`cv_seam`): the Nether half lies within PI past it. */
	final double seam;

	CvLandShape(double cx, double cz, double[] ph, int seed, double seam) {
		this.cx = cx;
		this.cz = cz;
		this.ph = ph;
		this.seed = seed;
		this.seam = seam;
	}

	double wob(double a) {
		return 1.0 + 0.06 * Math.sin(3.0 * a + ph[0]) + 0.04 * Math.sin(5.0 * a + ph[1]) + 0.025 * Math.sin(9.0 * a + ph[2]);
	}

	/** How far out column (x, z) is, its angle, and how far in the crater's radii (r, angle, u). */
	double[] at(int x, int z) {
		double dx = (double) x + 0.5 - cx, dz = (double) z + 0.5 - cz;
		double r = Math.hypot(dx, dz);
		double a = Math.atan2(dz, dx);
		double rc = CRATER_R * wob(a) * (0.97 + 0.06 * vnoise((double) x, (double) z, 14.0, seed ^ 0x31));
		return new double[] {r, a, r / rc};
	}

	double flat(double a) {
		return FLAT * (1.0 + 0.08 * Math.sin(2.0 * a + ph[2]) + 0.05 * Math.sin(7.0 * a + ph[0]));
	}

	/** How strongly bearing `a` lies in one of the ejecta's rays (0 to 1). */
	double ray(double a) {
		double k = RAYS / Math.PI;
		double st = vnoise(Math.cos(a) * k, Math.sin(a) * k, 1.0, seed ^ 0x73);
		return clamp01((st - 0.5) / 0.25);
	}

	private static double clamp01(double v) {
		return Math.min(Math.max(v, 0.0), 1.0);
	}

	/** Which half column (x, z) is on: 0 the Nether, 1 the Aether, 2 the seam between them (SEAM_W across). */
	int side(int x, int z) {
		double[] sd = side(seam, (double) x + 0.5 - cx, (double) z + 0.5 - cz);
		return sd[1] < SEAM_W ? 2 : (int) sd[0];
	}

	/**
	 * Which side bearing atan2(dz, dx) lies on (convergence.rs's `cv_side`): 0 the Nether, 1 the Aether (pale); and how far off the seam
	 * the point (dx, dz) lies (blocks, across it). Returned as {side, across}.
	 */
	static double[] side(double seam, double dx, double dz) {
		double a = Math.atan2(dz, dx);
		double s = remEuclid(a - seam, TAU);
		return new double[] {s >= Math.PI ? 1.0 : 0.0, Math.abs(dx * Math.sin(seam) - dz * Math.cos(seam))};
	}

	/** How deep the crater is at u (its radii out): a bowl, a broad floor, its walls rising to the rim. */
	static double bowl(double u) {
		if (u >= 1.0) {
			return 0.0;
		}
		return CRATER_D * Math.pow(1.0 - Math.pow(u, 3.0), 0.8);
	}

	/** The rim's heap past the edge (u in crater radii): a ridge just past the edge, falling away, ragged (`n`, 0 to 1). */
	static double heap(double u, double n) {
		if (u < 1.0 || u > RIM) {
			return 0.0;
		}
		double k = CRATER_R / 64.0;
		double e = u - 1.05;
		double ridge = 7.5 * k * Math.exp(-(e * e) / 0.004) + 3.0 * k * (1.0 - (u - 1.0) / (RIM - 1.0));
		return ridge * (0.4 + 0.9 * n);
	}

	/** The Nether's top block for a column of the creeping land, and what grows on it ({block, growth or null}). */
	static String[] netherTop(int x, int z, int seed) {
		double n = vnoise((double) x, (double) z, 6.0, seed ^ 0xa1);
		double f = mh(x * 73_856_093 ^ z * 19_349_663, seed, 0xa2);
		if (n > 0.74) {
			return new String[] {"minecraft:crimson_nylium", f < 0.12 ? "minecraft:crimson_roots" : f < 0.15 ? "minecraft:crimson_fungus" : null};
		} else if (n < 0.18) {
			return new String[] {"minecraft:soul_soil", f < 0.06 ? "minecraft:soul_fire" : null};
		} else if (f < 0.04) {
			return new String[] {"minecraft:magma_block", null};
		} else if (n < 0.3) {
			return new String[] {"minecraft:blackstone", null};
		}
		return new String[] {"minecraft:netherrack", null};
	}

	/** The Aether-touched top block (pale moss, calcite and diorite in patches, now and then glowstone or gold) and what grows on it. */
	static String[] paleTop(int x, int z, int seed) {
		double n = vnoise((double) x, (double) z, 6.0, seed ^ 0xb1);
		double f = mh(x * 73_856_093 ^ z * 19_349_663, seed, 0xb2);
		if (f < 0.01) {
			return new String[] {"minecraft:glowstone", null};
		} else if (f < 0.02) {
			return new String[] {"minecraft:raw_gold_block", null};
		} else if (n > 0.78) {
			return new String[] {f < 0.25 ? "minecraft:calcite" : f < 0.6 ? "minecraft:diorite" : "minecraft:andesite", null};
		}
		return new String[] {"minecraft:pale_moss_block", f < 0.06 ? "minecraft:lily_of_the_valley" : f < 0.085 ? "minecraft:allium" : f < 0.16 ? "minecraft:pale_moss_carpet" : null};
	}

	/** The seam between the halves: obsidian and crying obsidian. */
	static String seamBlock(int x, int z, int seed) {
		return mh(x * 19_349_663 ^ z * 73_856_093, seed, 0xb3) < 0.35 ? "minecraft:crying_obsidian" : "minecraft:obsidian";
	}

	/** The crater's floor and walls, by half: the Nether's, the Aether's, and the seam's (`side`: 0, 1, 2). */
	static String scorched(int x, int y, int z, double u, int seed, int side) {
		double n = vnoise((double) x + (double) y * 0.37, (double) z, 4.0, seed ^ 0x51);
		double m = vnoise((double) x, (double) z - (double) y * 0.5, 2.2, seed ^ 0x52);
		double f = mh(x * 73_856_093 ^ y * 19_349_663 ^ z * 83_492_791, seed, 0x54);
		if (side == 2) {
			return seamBlock(x, z, seed ^ y);
		} else if (side == 0) {
			if (f < 0.03) {
				return "minecraft:magma_block";
			} else if (f < 0.04) {
				return "minecraft:glowstone";
			} else if (n > 0.75) {
				return "minecraft:basalt";
			} else if (m > 0.7 && u < 0.7) {
				return "minecraft:soul_soil";
			} else if (n < 0.22) {
				return "minecraft:blackstone";
			} else if (m < 0.2) {
				return "minecraft:nether_wart_block";
			}
			return "minecraft:netherrack";
		}
		if (f < 0.02) {
			return "minecraft:glowstone";
		} else if (f < 0.05) {
			return "minecraft:raw_gold_block";
		} else if (m > 0.6 && u < 0.8) {
			return "minecraft:pale_moss_block";
		} else if (n > 0.62) {
			return "minecraft:andesite";
		} else if (n < 0.3) {
			return "minecraft:calcite";
		}
		return "minecraft:diorite";
	}

	/** The rim's heap by half: the deep rock turned over on top (`k`: how far up the heap, 0 its foot, 1 its top), the soil under it. */
	static String ejecta(int x, int y, int z, double k, int seed, int side) {
		double n = vnoise((double) x * 1.3 + (double) y * 0.71, (double) z * 1.3, 3.0, seed ^ 0x61);
		k = k + 0.3 * (n - 0.5);
		if (side == 2) {
			return seamBlock(x, z, seed ^ y);
		} else if (side == 0 && k > 0.5) {
			return n > 0.7 ? "minecraft:blackstone" : n < 0.25 ? "minecraft:basalt" : "minecraft:netherrack";
		} else if (side == 1 && k > 0.5) {
			return n > 0.6 ? "minecraft:andesite" : n < 0.25 ? "minecraft:calcite" : "minecraft:diorite";
		}
		if (n < 0.35) {
			return "minecraft:rooted_dirt";
		} else if (n < 0.6) {
			return "minecraft:coarse_dirt";
		}
		return "minecraft:dirt";
	}

	/**
	 * The grass round it turned by what the crater threw out, by half, in rays out to about CHAR: the Nether's own (`netherTop`) one side,
	 * the Aether's (`paleTop`) the other, the seam's between. {block, growth or null}, or null: left.
	 */
	String[] charred(int x, int z, double r, double a, int seed) {
		double n = vnoise((double) x, (double) z, 5.0, seed ^ 0x71);
		double m = vnoise((double) x, (double) z, 2.0, seed ^ 0x72);
		double ray = ray(a);
		double reach = CHAR * (0.7 + 0.3 * ray);
		double k = Math.pow(1.0 - clamp01((r - CRATER_R * RIM) / Math.max(reach - CRATER_R * RIM, 1.0)), 0.55);
		double v = 0.6 * n + 0.4 * m;
		double w = k * (0.55 + 0.45 * ray) + 0.08;
		if (v >= w + 0.15 || k <= 0.0) {
			return null;
		}
		return switch (side(x, z)) {
			case 2 -> new String[] {seamBlock(x, z, seed), null};
			case 0 -> netherTop(x, z, seed);
			default -> paleTop(x, z, seed);
		};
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

	private static final int[][] NEAR = {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}, {2, 0}, {-2, 0}, {0, 2}, {0, -2}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

	/**
	 * Water only within a column's reach (the column and the twelve round it out to two; any fluid is `Land.wetNear`): lava is dug,
	 * heaped over and cooled as the land round it is.
	 */
	static boolean waterNear(CvLand land, int bx, int bz, int x, int z) {
		return fluidNear(land, bx, bz, x, z, 1);
	}

	/** Lava only within a column's reach. */
	static boolean lavaNear(CvLand land, int bx, int bz, int x, int z) {
		return fluidNear(land, bx, bz, x, z, 2);
	}

	/** (`which`: 1 water only, 2 lava only) */
	private static boolean fluidNear(CvLand land, int bx, int bz, int x, int z, int which) {
		for (int[] d : NEAR) {
			Land.Column c = land.at(bx, bz, x + d[0], z + d[1]);
			if (c != null && c.fluid && (which == 0 || (which == 2) == c.lava)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Whether the blast works lava column `c` at `u` (crater radii out) through as it does dry land: in the crater and its rim (dug, or
	 * cooled and heaped over); past the rim a pool is left, held back by the rim's cooled lava.
	 */
	static boolean lavaWorked(Land.Column c, double u) {
		return c.lava && u < RIM;
	}

	/** The four sides of a column. */
	private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

	/**
	 * How far down the ground under column (x, z)'s new floor `top` is opened to its neighbours: down past the lowest of their new
	 * floors, so the water and lava in the ground there are sealed over the whole of the face the crater bares.
	 */
	static int sealLo(CvLand land, int bx, int bz, int x, int z, int top, double r, double ang, double u) {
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
