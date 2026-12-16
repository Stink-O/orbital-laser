package dev.orbital.sixstars;

import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.round;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.land.Land;
import dev.orbital.util.RustMath;
import static dev.orbital.util.RustMath.smooth01;

/**
 * The crater's shape round the target, a five-pointed star, and what the blast makes of each column (sixstars.rs's `star_edge`,
 * `Shape`, `bowl`, `heap`, `crack`, `scorched`, `ejecta`, `burnt`, `charred`, `band`, `knocked`, `new_ground`, `wet_near`,
 * `floor_of`, `seal_lo`, `ss_tip`, `plough_t`, `wreck`, `wreck_block`).
 */
final class SsShape {
	static final double TAU = 2.0 * Math.PI;
	/** The strike's moment and how long the points plough out after it (SS_HIT, SS_PLOUGH: f32 in the Rust). */
	static final float HIT = 17.0f;
	static final float PLOUGH = 2.4f;
	static final double PLOUGH_K = 0.8;
	/** The falling star's points' radius (SS_R). */
	static final double R = 75.0;
	/** The crater: its points out to TIP, the land between them in to IN; deepest DEPTH in the middle, TIP_DEPTH at the tips. */
	static final double TIP = 170.0, IN = 60.0, DEPTH = 40.0, TIP_DEPTH = 15.0;
	/** The rim's heap out to RIM of its edge; the band of black round the star out to BURN of it. */
	static final double RIM = 1.22, BURN = 1.42;
	/** The land flattened out to FLAT, the crowns stripped BAND past it, the grass charred out to CHAR, the rubble to RUBBLE. */
	static final double FLAT = 225.0, BAND = 40.0, CHAR = 255.0, RUBBLE = 268.0;
	static final double RAYS = 17.0;
	/** What `new_ground` and `floor_of` answer for a column kept (the Rust's None). */
	static final int KEPT = Integer.MIN_VALUE;

	final double cx, cz, yaw;
	final double[] ph;
	final int seed;

	SsShape(double cx, double cz, double yaw, double[] ph, int seed) {
		this.cx = cx;
		this.cz = cz;
		this.yaw = yaw;
		this.ph = ph;
		this.seed = seed;
	}

	/** How far out the star's edge lies at `d` radians off the nearest point's axis: on the line from its tip to its inner corner. */
	static double starEdge(double d, double tip, double inner) {
		double c = Math.cos(Math.PI / 5.0), s = Math.sin(Math.PI / 5.0);
		double ex = inner * c - tip, ez = inner * s;
		double num = tip * ez;
		double den = Math.cos(d) * ez - Math.sin(d) * ex;
		return num / Math.max(den, 1e-9);
	}

	/** Which point bearing `a` is nearest (0 to 4), and how far off its axis (radians, 0 to PI/5). */
	double[] point(double a) {
		double rel = RustMath.remEuclid(a - yaw, TAU);
		double k = round(rel / (TAU / 5.0));
		return new double[] {(double) (((int) k) % 5), Math.abs(rel - k * TAU / 5.0)};
	}

	/** The edge's radius at bearing `a` (and column x, z for its wander). */
	double edge(double a, int x, int z) {
		double d = point(a)[1];
		double w = 1.0 + 0.025 * Math.sin(3.0 * a + ph[0]) + 0.06 * (vnoise((double) x, (double) z, 18.0, seed ^ 0x31) - 0.5);
		return starEdge(d, TIP, IN) * w;
	}

	/** How far out column (x, z) is, its bearing, and how far out in the star's own radius there (1 its edge): (r, a, u). */
	double[] at(int x, int z) {
		double dx = (double) x + 0.5 - cx, dz = (double) z + 0.5 - cz;
		double r = Math.hypot(dx, dz);
		double a = Math.atan2(dz, dx);
		return new double[] {r, a, r / edge(a, x, z)};
	}

	double flat(double a) {
		return FLAT * (1.0 + 0.06 * Math.sin(2.0 * a + ph[2]) + 0.04 * Math.sin(7.0 * a + ph[0]));
	}

	double ray(double a) {
		double k = RAYS / Math.PI;
		double st = vnoise(Math.cos(a) * k, Math.sin(a) * k, 1.0, seed ^ 0x73);
		return Math.min(Math.max((st - 0.5) / 0.25, 0.0), 1.0);
	}

	/** How deep the crater is at r out, u of its edge: steep walls; deepest in the middle, the trenches shallower towards their tips. */
	static double bowl(double r, double u) {
		if (u >= 1.0) {
			return 0.0;
		}
		double d = DEPTH - (DEPTH - TIP_DEPTH) * smooth01((r - 50.0) / (TIP - 50.0));
		double u2 = u * u;
		// (Rust's powi(4): (u u)(u u))
		return d * Math.pow(1.0 - u2 * u2, 0.55);
	}

	/** The rim's heap past the edge (u in its radii), ragged (`n`). */
	static double heap(double r, double u, double n) {
		if (u < 1.0 || u > RIM) {
			return 0.0;
		}
		double e = u - 1.04;
		double ridge = 6.0 * Math.exp(-(e * e) / 0.002) + 2.5 * (1.0 - (u - 1.0) / (RIM - 1.0));
		return ridge * (0.4 + 0.9 * n) * (0.45 + 0.55 * (1.0 - smooth01((r - 70.0) / 100.0)));
	}

	/** A crack in the floor at (x, z): along the ridges of a noise, a block or two wide. */
	static boolean crack(int x, int z, int seed) {
		double n = vnoise((double) x, (double) z, 11.0, seed ^ 0x2c);
		double m = vnoise((double) x, (double) z, 5.0, seed ^ 0x2d);
		return Math.abs(n - 0.5) < 0.035 + 0.02 * m;
	}

	/** The crater's floor and walls, burnt black: blackstone, basalt, coal, deepslate, a fleck of magma. */
	static String scorched(int x, int y, int z, double u, int seed) {
		double n = vnoise((double) x + (double) y * 0.37, (double) z, 4.0, seed ^ 0x51);
		double m = vnoise((double) x, (double) z - (double) y * 0.5, 2.2, seed ^ 0x52);
		double f = mh(x * 73_856_093 ^ y * 19_349_663 ^ z * 83_492_791, seed, 0x54);
		if (u < 0.9) {
			if (f < 0.05) {
				return "minecraft:magma_block";
			} else if (n > 0.72) {
				return "minecraft:coal_block";
			} else if (m > 0.66) {
				return "minecraft:smooth_basalt";
			} else if (n < 0.25) {
				return "minecraft:polished_blackstone";
			} else if (m < 0.3) {
				return "minecraft:basalt";
			} else if (f < 0.12) {
				return "minecraft:deepslate";
			}
			return "minecraft:blackstone";
		} else if (f < 0.02) {
			return "minecraft:magma_block";
		} else if (n > 0.7) {
			return "minecraft:basalt";
		} else if (n < 0.22) {
			return "minecraft:cobbled_deepslate";
		} else if (m > 0.7) {
			return "minecraft:coal_block";
		} else if (m < 0.25) {
			return "minecraft:deepslate";
		}
		return "minecraft:blackstone";
	}

	/** The rim's heap: the earth thrown out, scorched black on top, the soil under it; `k` how far up the heap. */
	static String ejecta(int x, int y, int z, double k, int seed) {
		double n = vnoise((double) x * 1.3 + (double) y * 0.71, (double) z * 1.3, 3.0, seed ^ 0x61);
		k = k + 0.3 * (n - 0.5);
		if (k > 0.7) {
			return n > 0.6 ? "minecraft:blackstone" : n < 0.3 ? "minecraft:coal_block" : "minecraft:basalt";
		} else if (k > 0.35) {
			return n > 0.6 ? "minecraft:tuff" : n < 0.3 ? "minecraft:cobblestone" : "minecraft:coarse_dirt";
		} else if (n < 0.4) {
			return "minecraft:coarse_dirt";
		}
		return "minecraft:dirt";
	}

	/** The black band round the star (u from 1 to about BURN, its outer edge dithered): null past it. */
	static String burnt(int x, int z, double u, int seed) {
		double n = vnoise((double) x, (double) z, 6.0, seed ^ 0x81);
		double f = mh(x * 73_856_093 ^ z * 19_349_663, seed, 0x82);
		double edge = BURN + 0.07 * (n - 0.5) + 0.04 * (f - 0.5);
		if (u >= edge) {
			return null;
		}
		if (f < 0.03) {
			return "minecraft:magma_block";
		} else if (n > 0.68) {
			return "minecraft:coal_block";
		} else if (n < 0.3) {
			return "minecraft:basalt";
		} else if (f < 0.2) {
			return "minecraft:black_concrete";
		} else if (f < 0.32) {
			return "minecraft:polished_blackstone";
		}
		return "minecraft:blackstone";
	}

	/** The grass round it charred, out past the black band in the ejecta's rays (null: left). */
	String charred(int x, int z, double r, double a, int seed) {
		double n = vnoise((double) x, (double) z, 5.0, seed ^ 0x71);
		double m = vnoise((double) x, (double) z, 2.0, seed ^ 0x72);
		double f = mh(x * 73_856_093 ^ z * 19_349_663, seed, 0x74);
		double ray = ray(a);
		double reach = IN * 2.2 + (CHAR * 1.2 - IN * 2.2) * ray;
		double k = Math.pow(1.0 - Math.min(Math.max(r / Math.max(reach, 1.0), 0.0), 1.0), 0.7);
		double v = 0.6 * n + 0.4 * m;
		double w = k * (0.55 + 0.45 * ray) + 0.06;
		if (v < w) {
			if (f < 0.25) {
				return "minecraft:coarse_dirt";
			} else if (m > 0.62) {
				return "minecraft:tuff";
			} else if (n > 0.6) {
				return "minecraft:blackstone";
			} else if (f < 0.4) {
				return "minecraft:gravel";
			}
			return "minecraft:coarse_dirt";
		} else if (v < w + 0.2 && k > 0.0) {
			return "minecraft:dirt";
		}
		return null;
	}

	/** How hard the blast still hits a column in the band past the flattened land (1 at its inner edge, 0 at its outer; -1 off it). */
	double bandRa(double r, double a) {
		double e = r - flat(a);
		return e >= 0.0 && e < BAND ? 1.0 - e / BAND : -1.0;
	}

	double band(int x, int z) {
		double[] t = at(x, z);
		return bandRa(t[0], t[1]);
	}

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

	/** What the blast makes of column (x, z): kept (KEPT), or its new ground's top. */
	int newGroundAt(Land.Column c, int x, int z, double r, double a, double u) {
		if (u < 1.0) {
			return c.g - (int) round(bowl(r, u));
		} else if (u < RIM) {
			double n = vnoise((double) x, (double) z, 8.0, seed ^ 0x35);
			return c.g + (int) round(heap(r, u, n));
		} else if (r < flat(a) || knockedRa(c, x, z, r, a)) {
			return c.g;
		}
		return KEPT;
	}

	int newGround(Land.Column c, int x, int z) {
		double[] t = at(x, z);
		return newGroundAt(c, x, z, t[0], t[1], t[2]);
	}

	/** The new floor of a crater column near (x, z), from its own ground (KEPT past the crater or not read). */
	int floorOf(SsLand land, int bx, int bz, int x, int z) {
		Land.Column c = land.at(bx, bz, x, z);
		if (c == null) {
			return KEPT;
		}
		double[] t = at(x, z);
		return t[2] < 1.0 && !c.fluid ? c.g - (int) round(bowl(t[0], t[2])) : KEPT;
	}

	/** The four sides of a column. */
	private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

	/** How far down the ground under column (x, z)'s new floor `top` is opened to its neighbours. */
	int sealLo(SsLand land, int bx, int bz, int x, int z, int top) {
		int lo = top;
		for (int[] d : SIDES) {
			Land.Column n = land.at(bx, bz, x + d[0], z + d[1]);
			if (n == null) {
				continue;
			}
			double[] t = at(x + d[0], z + d[1]);
			int f = t[2] < 1.0 ? n.g - (int) round(bowl(t[0], t[2])) : n.g;
			lo = Math.min(lo, f);
		}
		return lo - 3;
	}

	/** When (seconds after it strikes) the points' tips reach r: 0 under the star as it lands. */
	static double ploughT(double r) {
		if (r <= R) {
			return 0.0;
		}
		double p = (double) PLOUGH;
		double f = Math.min((r - R) / (TIP - R), 1.0);
		return -PLOUGH_K * Math.log(1.0 - f * (1.0 - Math.exp(-p / PLOUGH_K)));
	}

	/** How high a point's wreck stands over the trench's floor at column (x, z) (0: off it). */
	int wreck(int x, int z, double r, double a) {
		double d = point(a)[1];
		double along = r * Math.cos(d);
		double across = r * Math.sin(d);
		double t0 = TIP - 0.62 * R, t1 = TIP - 3.0;
		if (along < t0 || along > t1) {
			return 0;
		}
		double f = (along - t0) / (t1 - t0);
		double hw = 0.36 * R * (1.0 - f) * 0.62 + 1.0;
		if (across > hw) {
			return 0;
		}
		double n = vnoise((double) x, (double) z, 3.0, seed ^ 0x41);
		int h = (int) round(2.0 + 4.5 * Math.sqrt(1.0 - across / hw) * (1.0 - 0.6 * f) + 2.5 * (n - 0.5));
		return h >= 1 ? h : 0;
	}

	static String wreckBlock(int x, int y, int z, int seed) {
		double n = vnoise((double) x * 1.2 + (double) y * 0.6, (double) z * 1.2, 2.5, seed ^ 0x43);
		double f = mh(x * 73_856_093 ^ y * 19_349_663 ^ z * 83_492_791, seed, 0x44);
		if (Math.abs(n - 0.5) < 0.05) {
			return "minecraft:magma_block";
		} else if (f < 0.08) {
			return "minecraft:shroomlight";
		} else if (n > 0.66) {
			return "minecraft:white_concrete";
		} else if (n < 0.3) {
			return "minecraft:smooth_quartz";
		} else if (f < 0.4) {
			return "minecraft:quartz_block";
		}
		return "minecraft:calcite";
	}
}
