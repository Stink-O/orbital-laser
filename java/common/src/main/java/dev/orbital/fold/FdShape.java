package dev.orbital.fold;

import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.remEuclid;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.fold.FdGeo.Wedge;
import dev.orbital.land.Land;
import dev.orbital.util.RustMath;

/**
 * The Fold's scar (fold_land.rs, the first half): the mandala (the crease pattern as it was before it broke), the crater's shape,
 * its plates and fissures, and what the strike makes of every column (`cut`, where the whole of the look is decided).
 */
final class FdShape {
	static final double TAU = 2.0 * Math.PI;
	private static final double PI = Math.PI;

	// ---- the sizes ----
	static final double FD_R = 300.0;
	static final double FD_PR = 64.0;
	static final double FD_REACH = 0.92;
	static final double FD_BOWL = 66.0;
	static final double FD_TERR = 1.5;
	static final double FD_SHAFT = 22.0;
	static final double FD_FUNNEL = 34.0;
	static final double FD_FUNNEL_R = 56.0;
	static final int FD_FILL = 30;
	static final double FD_RIM = 1.14;
	static final double FD_HEAP = 28.0;
	static final double FD_FLAT = 340.0;
	static final double FD_BAND = 26.0;
	static final double FD_BLOWN = FD_FLAT * 1.09 + FD_BAND;
	static final double FD_CHAR = 396.0;
	static final double FD_RUBBLE = 404.0;
	static final int FD_PLATES = 34;
	static final double FD_STRETCH = 0.68;
	static final double FD_PLATE0 = 40.0;
	static final double FD_N = 12.0;
	static final double FD_ISLE = 30.0;

	// ---- the blocks ----
	static final String[] PAL = {
		"minecraft:red_concrete", "minecraft:orange_concrete", "minecraft:yellow_concrete", "minecraft:lime_concrete",
		"minecraft:green_concrete", "minecraft:cyan_concrete", "minecraft:light_blue_concrete", "minecraft:blue_concrete",
		"minecraft:purple_concrete", "minecraft:magenta_concrete", "minecraft:pink_concrete", "minecraft:white_concrete",
		"minecraft:red_glazed_terracotta", "minecraft:orange_glazed_terracotta", "minecraft:yellow_glazed_terracotta",
		"minecraft:lime_glazed_terracotta", "minecraft:green_glazed_terracotta", "minecraft:cyan_glazed_terracotta",
		"minecraft:light_blue_glazed_terracotta", "minecraft:blue_glazed_terracotta", "minecraft:purple_glazed_terracotta",
		"minecraft:magenta_glazed_terracotta", "minecraft:pink_glazed_terracotta", "minecraft:white_glazed_terracotta",
		// (24 on: burnt rock, the first BURNT of them the ground's patches)
		"minecraft:black_concrete", "minecraft:blackstone", "minecraft:coal_block", "minecraft:polished_blackstone",
		"minecraft:smooth_basalt", "minecraft:basalt", "minecraft:cobbled_deepslate", "minecraft:deepslate", "minecraft:tuff",
		"minecraft:gray_concrete",
		// (34 on: what glows)
		"minecraft:magma_block", "minecraft:crying_obsidian", "minecraft:obsidian", "minecraft:netherrack"};
	static final int BURNT = 24;
	static final int BURNT_N = 10;
	static final int MAGMA = 34;
	static final int CRYING = 35;
	static final int OBSIDIAN = 36;
	static final int NETHERRACK = 37;
	static final String AIR = "minecraft:air";

	private static int conc(int i) {
		return Math.floorMod(i, 12);
	}

	private static int glazed(int i) {
		return 12 + Math.floorMod(i, 12);
	}

	/** A hash of column (x, z), 0 to 1. */
	static double cell(int x, int z, int seed, int k) {
		return mh(x * 73_856_093 ^ z * 19_349_663, seed, k);
	}

	static double sstep(double a, double b, double x) {
		double t = Math.max(0.0, Math.min(1.0, (x - a) / (b - a)));
		return t * t * (3.0 - 2.0 * t);
	}

	// ---- the mandala ----
	/** A column of the pattern: how far the terrace is dug (or stands up, negative), its top and what is under it (`PAL`). */
	record Tile(int dig, int top, int under) {}

	private static double wedgeCoord(double a, double n) {
		double w = TAU / n;
		return Math.max(0.0, Math.min(1.0, Math.abs(remEuclid(a, w) - w / 2.0) / (w / 2.0)));
	}

	/** The unbroken pattern at (dx, dz), in its own units. Null past it. `seed` picks which rainbow phase it starts at. */
	static Tile mandala(double dx, double dz, int seed) {
		double r = Math.hypot(dx, dz);
		if (r >= FD_PR) {
			return null;
		}
		double a = Math.atan2(dz, dx);
		double w = wedgeCoord(a, FD_N);
		int phase = Integer.remainderUnsigned(seed, 12);
		// (the rainbow turns with the radius: every ring its own hue, every motif the hue five along)
		java.util.function.DoubleToIntFunction hue = rr -> phase + (int) Math.floor(rr / FD_PR * 11.0);
		if (r < 7.0) {
			return new Tile(22, glazed(hue.applyAsInt(r) + (int) (w * 3.0) + 6), conc(hue.applyAsInt(r)));
		}
		if (r < 17.0) {
			double u = (r - 7.0) / 10.0;
			double pw = 0.06 + 0.94 * Math.pow(Math.sin(u * PI), 0.6);
			double arc = (w - pw) * r * (PI / FD_N);
			if (Math.abs(arc) < 0.55) {
				return new Tile(17, glazed(hue.applyAsInt(r) + 3), conc(hue.applyAsInt(r) + 6));
			}
			return w < pw ? new Tile(18, glazed(hue.applyAsInt(r) + 5 + (int) (u * 3.0)), conc(hue.applyAsInt(r) + 2))
					: new Tile(15, conc(hue.applyAsInt(r)), conc(hue.applyAsInt(r) + 4));
		}
		if (r < 27.0) {
			double w24 = wedgeCoord(a, FD_N * 2.0);
			double arc = w24 * r * (PI / (FD_N * 2.0));
			double v = Math.abs(r - 22.0) / 5.0 + arc / 4.0;
			if (v < 0.4) {
				return new Tile(11, glazed(hue.applyAsInt(r) + 8), conc(hue.applyAsInt(r) + 2));
			}
			if (v < 1.0) {
				return new Tile(12, glazed(hue.applyAsInt(r) + 4), conc(hue.applyAsInt(r) + 7));
			}
			return new Tile(14, conc(hue.applyAsInt(r) + (r > 22.0 ? 1 : 0)), conc(hue.applyAsInt(r) + 5));
		}
		if (r < 39.0) {
			double re = 33.0 + 4.0 * Math.cos(a * FD_N);
			if (Math.abs(r - re) < 0.9) {
				return new Tile(10, glazed(hue.applyAsInt(r) + 9), conc(hue.applyAsInt(r) + 3));
			}
			return r < re ? new Tile(11, glazed(hue.applyAsInt(r) + 2 + (int) (w * 2.0)), conc(hue.applyAsInt(r) + 5))
					: new Tile(9, conc(hue.applyAsInt(r) + 6), conc(hue.applyAsInt(r)));
		}
		if (r < 51.0) {
			double w36 = wedgeCoord(a, FD_N * 3.0);
			int k = (int) (w * 5.99);
			if (w36 < 0.5) {
				return new Tile(7, glazed(hue.applyAsInt(r) + k * 2), conc(hue.applyAsInt(r) + k));
			}
			return new Tile(5, conc(hue.applyAsInt(r) + k * 2 + 1), conc(hue.applyAsInt(r) + k + 4));
		}
		// a sunburst: twelve long spikes and twelve short between them, standing up out of a step down
		double u = (r - 51.0) / (FD_PR - 51.0);
		if (w < 1.0 - u) {
			return new Tile(-3, glazed(hue.applyAsInt(r) + 7), conc(hue.applyAsInt(r) + 1));
		}
		if (w > 0.75 + 0.2 * u && u < 0.55) {
			return new Tile(-1, glazed(hue.applyAsInt(r) + 2), conc(hue.applyAsInt(r) + 8));
		}
		return new Tile(3, conc(hue.applyAsInt(r) + 3), conc(hue.applyAsInt(r) + 9));
	}

	// ---- the crater's shape ----
	final double cx, cz;
	final double[] ph;
	final int seed;
	/** How the crease pattern is turned, degrees (fold.rs's fd_turn). */
	final double turn;
	/** The height the crater is cut down from (`Job::Level`), and where bedrock begins. */
	int level;
	final int bot;
	/** Where the player stood (x, z): their island. */
	final double[] me;
	/** Which crease pattern: what parts each panel breaks into (`facet`). */
	final int pattern;

	FdShape(double cx, double cz, double[] ph, int seed, double turn, int level, double[] me, int pattern, int bot) {
		this.cx = cx;
		this.cz = cz;
		this.ph = ph;
		this.seed = seed;
		this.turn = turn;
		this.level = level;
		this.me = me;
		this.pattern = pattern;
		this.bot = bot;
	}

	Wedge wedge(double a) {
		return FdGeo.wedge(a, turn);
	}

	/** The crater's edge along bearing `a`: the pattern's fourth ring, chord by straight chord. */
	double edge(Wedge w) {
		return 1.0 / w.ix(3);
	}

	double flat(double a) {
		return FD_FLAT * (1.0 + 0.05 * Math.sin(2.0 * a + ph[2]) + 0.04 * Math.sin(7.0 * a + ph[0]));
	}

	/** How strongly bearing `a` lies in one of the blackened rays (0 to 1): one along each wedge's middle, between the fissures. */
	double ray(double a) {
		Wedge w = wedge(a);
		int i = w.k;
		double f = w.v / Math.max(w.u + w.v, 1e-6);
		double st = (mh(i, seed, 0xc1) * 0.55 + 0.45) * Math.pow(Math.sin(PI * f), 3.0 + 5.0 * mh(i, seed, 0xc2));
		double q = 30.0 / PI;
		double fine = Math.max(0.0, Math.min(1.0, (vnoise(Math.cos(a) * q, Math.sin(a) * q, 1.0, seed ^ 0x73) - 0.5) / 0.3));
		return Math.max(st, 0.6 * fine);
	}

	/** Which part of panel `i` of wedge `w` the point `r` out on its bearing is in, by the pattern's own lines across it. */
	static int facet(int pattern, Wedge w, int i, double r) {
		if (pattern == 0) {
			return 0;
		}
		double[] p = {w.u * r, w.v * r};
		double[] b = {Wedge.node(w.k, i), 0.0}, c = {0.0, Wedge.node(w.k1, i)};
		double[] a, d;
		if (i == 0) {
			a = new double[] {0.0, 0.0};
			d = new double[] {0.0, 0.0};
		} else {
			a = new double[] {Wedge.node(w.k, i - 1), 0.0};
			d = new double[] {0.0, Wedge.node(w.k1, i - 1)};
		}
		if (pattern == 2) {
			boolean odd = (w.k + i) % 2 == 1;
			return side(p, odd ? b : a, odd ? d : c) ? 1 : 0;
		}
		double[] v = {0.25 * (a[0] + b[0] + c[0] + d[0]), 0.25 * (a[1] + b[1] + c[1] + d[1])};
		double[][] round = {a, b, c, d};
		for (int j = 0; j < 4; j++) {
			if (side(p, v, round[j]) && !side(p, v, round[(j + 1) % 4])) {
				return j;
			}
		}
		return 0;
	}

	private static boolean side(double[] p, double[] o, double[] e) {
		return (e[0] - o[0]) * (p[1] - o[1]) - (e[1] - o[1]) * (p[0] - o[0]) > 0.0;
	}

	/** The crack along the strike's pattern's own lines across panel `i`, if any, at the point `r` out in wedge `w`: how near its middle (-1: none). */
	static double panelCrack(int pattern, Wedge w, int i, double r) {
		if (pattern == 0) {
			return -1.0;
		}
		double st = Math.toRadians(30.0);
		double[] p = {(w.u + w.v * Math.cos(st)) * r, w.v * Math.sin(st) * r};
		double[] b = {Wedge.node(w.k, i), 0.0};
		double q1 = Wedge.node(w.k1, i);
		double[] c = {q1 * Math.cos(st), q1 * Math.sin(st)};
		double[] a, d;
		if (i == 0) {
			a = new double[] {0.0, 0.0};
			d = new double[] {0.0, 0.0};
		} else {
			a = new double[] {Wedge.node(w.k, i - 1), 0.0};
			double q0 = Wedge.node(w.k1, i - 1);
			d = new double[] {q0 * Math.cos(st), q0 * Math.sin(st)};
		}
		double d0;
		if (pattern == 2) {
			d0 = (w.k + i) % 2 == 1 ? near(p, b, d) : near(p, a, c);
		} else {
			double[] v = {0.25 * (a[0] + b[0] + c[0] + d[0]), 0.25 * (a[1] + b[1] + c[1] + d[1])};
			d0 = Math.min(Math.min(near(p, v, a), near(p, v, b)), Math.min(near(p, v, c), near(p, v, d)));
		}
		return d0 < 2.2 ? 1.0 - d0 / 2.2 : -1.0;
	}

	private static double near(double[] p, double[] o, double[] e) {
		double dx = e[0] - o[0], dz = e[1] - o[1];
		double t = Math.max(0.0, Math.min(1.0, ((p[0] - o[0]) * dx + (p[1] - o[1]) * dz) / Math.max(dx * dx + dz * dz, 1e-6)));
		return Math.hypot(p[0] - o[0] - t * dx, p[1] - o[1] - t * dz);
	}

	/** The floor's own panel: a drop and a tilt of its own, so that the creases stand as scarps. */
	static double kiteDrop(int seed, Wedge w, int i, double r, double r0, double r1, int part) {
		int id = (w.k * 5 + i) * 4 + part;
		double e = (r - 0.5 * (r0 + r1)) / Math.max(r1 - r0, 1.0) * 2.0;
		double tip = mh(id, seed, 0xf1) < 0.2 ? -5.0 : 3.0 + 9.0 * mh(id, seed, 0xf2);
		return -3.0 - 15.0 * mh(id, seed, 0xf3) + tip * e;
	}

	/** How deep the bowl is at u (crater radii out): a broad, flattish floor, steep near the edge. */
	static double bowl(double u) {
		if (u >= 1.0) {
			return 0.0;
		}
		return FD_BOWL * Math.pow(1.0 - u * u * u, 0.75);
	}

	/** The plate a point lies on: its hash, where its middle is (radius and bearing), and how far the point is from the plate's edge. */
	record Plate(int id, double sr, double sa, double gap) {}

	static Plate plate(int seed, double r, double a) {
		double n = (double) FD_PLATES;
		double k = n / TAU;
		double p = remEuclid(a, TAU) * k, q = Math.log(r + FD_PLATE0) * k * FD_STRETCH;
		double ip = Math.floor(p), iq = Math.floor(q);
		// (the nearest two sites of the nine round it)
		double d1 = Double.MAX_VALUE, d2 = Double.MAX_VALUE;
		double s1p = 0.0, s1q = 0.0, s2p = 0.0, s2q = 0.0;
		int s1id = 0;
		for (int j = -1; j <= 1; j++) {
			for (int i = -1; i <= 1; i++) {
				double ci = ip + (double) i, cj = iq + (double) j;
				int id = ((int) remEuclid(ci, n)) * 4099 + (int) cj;
				double sp = ci + 0.12 + 0.76 * mh(id, seed, 0xa1), sq = cj + 0.12 + 0.76 * mh(id, seed, 0xa2);
				double d = (p - sp) * (p - sp) + (q - sq) * (q - sq);
				if (d < d1) {
					d2 = d1;
					s2p = s1p;
					s2q = s1q;
					d1 = d;
					s1p = sp;
					s1q = sq;
					s1id = id;
				} else if (d < d2) {
					d2 = d;
					s2p = sp;
					s2q = sq;
				}
			}
		}
		// (the distance to the line halfway between the two, in cells; a cell is about (r + FD_PLATE0) / k blocks wide)
		double sep = Math.max(Math.sqrt((s1p - s2p) * (s1p - s2p) + (s1q - s2q) * (s1q - s2q)), 1e-6);
		double gap = (d2 - d1) / (2.0 * sep) * (r + FD_PLATE0) / k;
		return new Plate(s1id, Math.max(Math.exp(s1q / (k * FD_STRETCH)) - FD_PLATE0, 0.0), s1p / k, gap);
	}

	/** A plate's fate. */
	enum Fate {
		HELD, BURNT, GONE
	}

	/** What became of plate `id`, whose middle is `u` crater radii out: the further out the worse. */
	static Fate fate(int id, int seed, double u) {
		double h = mh(id, seed, 0xa3);
		double gone = 0.05 + 0.12 * u * u;
		if (h < gone) {
			return Fate.GONE;
		} else if (h < gone + 0.07 + 0.1 * u) {
			return Fate.BURNT;
		}
		return Fate.HELD;
	}

	/** How far plate `id` is shifted at (dx, dz) (up or down, in blocks), whose middle is at `sa`, `sr`, `su` crater radii out. */
	static double shift(int id, int seed, double dx, double dz, double sa, double sr, double su, boolean gone) {
		double drop = -9.0 * mh(id, seed, 0xa4) * mh(id, seed, 0xa4) - (gone ? 9.0 + 6.0 * mh(id, seed, 0xa5) : 0.0);
		boolean heaved = mh(id, seed, 0xa6) < 0.13;
		double slope = heaved ? 0.32 + 0.34 * mh(id, seed, 0xa7) : 0.06 + 0.2 * mh(id, seed, 0xa7);
		double dir = sa + (mh(id, seed, 0xa8) - 0.5) * (heaved ? 3.0 : 1.4);
		double ox = sr * Math.cos(sa), oz = sr * Math.sin(sa);
		double run = (dx - ox) * Math.cos(dir) + (dz - oz) * Math.sin(dir);
		double v = drop + slope * run + (heaved ? 4.0 : 0.0);
		return Math.max(-30.0, Math.min(26.0, v)) * (0.45 + 0.55 * sstep(0.0, 0.4, su));
	}

	/**
	 * A fissure at (r, a), if any: how near its middle (1) or edge (0), and the fissure's length (null: none). The six run along the
	 * mountain creases, all but straight, out to where the last ring meets each; each forks once, the branch leaning off it.
	 */
	double[] fissure(double r, double a, Wedge w) {
		if (r > FD_RUBBLE) {
			return null;
		}
		// (every other crease, the mountains: one of the wedge's two)
		int k = w.k % 2 == 0 ? w.k : w.k1;
		double b = a - Wedge.bearing(k, turn);
		double offv = r * Math.sin(b);
		if (!(Math.cos(b) > 0.0)) {
			return null;
		}
		int i = k;
		double len = Math.min(Wedge.reach(k) * (0.8 + 0.2 * mh(i, seed, 0xb0)), FD_RUBBLE - 8.0);
		if (r > len) {
			return null;
		}
		double wander = (2.6 * Math.sin(r / 37.0 + TAU * mh(i, seed, 0xb1)) + 1.5 * Math.sin(r / 13.0 + TAU * mh(i, seed, 0xb2))
				+ 1.0 * Math.sin(r / 5.1 + TAU * mh(i, seed, 0xb3))) * Math.min(r / 60.0, 1.0);
		double off = offv - wander;
		double wd = width(r, len, 0.0);
		double[] main = Math.abs(off) < wd ? new double[] {1.0 - Math.abs(off) / wd, len} : null;
		double fr = 90.0 + 130.0 * mh(i, seed, 0xb4);
		double[] branch = null;
		if (r > fr) {
			double l2 = fr + (len - fr) * (0.45 + 0.5 * mh(i, seed, 0xb5));
			double side = mh(i, seed, 0xb6) < 0.5 ? -1.0 : 1.0;
			double o2 = off - side * (r - fr) * (0.2 + 0.12 * mh(i, seed, 0xb7));
			double w2 = 0.75 * width(r, l2, fr);
			if (r < l2 && Math.abs(o2) < w2) {
				branch = new double[] {1.0 - Math.abs(o2) / w2, l2};
			}
		}
		if (main != null && branch != null) {
			return main[0] > branch[0] ? main : branch;
		}
		return main != null ? main : branch;
	}

	private static double width(double r, double l, double r0) {
		return 1.0 + 7.0 * Math.pow(Math.max(1.0 - (r - r0) / (l - r0), 0.0), 0.7);
	}

	/** A broken length of a chord of the pattern at (r, a), if any: how near its middle (-1: none). */
	double ringCrack(double r, double a, Wedge w) {
		for (int k = 0; k < 3; k++) {
			double off = r - 1.0 / w.ix(k) - 1.2 * Math.sin(9.0 * a + ph[k]);
			double wd = 1.5 + 0.7 * (double) k;
			if (Math.abs(off) < wd && vnoise(Math.cos(a) * 4.0 + 9.0, Math.sin(a) * 4.0 + 9.0, 1.0, seed ^ 0xb9 ^ k) > 0.36) {
				return 1.0 - Math.abs(off) / wd;
			}
		}
		return -1.0;
	}

	// ---- what the strike makes of a column ----
	static final byte UNSET = 0, KEEP = 1, FLAT = 2, RIM = 3, FLOOR = 4, CRACK = 5, SHAFT = 6;

	/** What a column is cut to: its zone, its new ground's top block's height, its top two blocks (`PAL`). */
	record Cut(byte zone, short top, byte a, byte b) {}

	/** A patch of burnt rock (its place in `PAL`): broad patches of one or another, flecks in them. */
	static int burnt(int x, int z, int seed) {
		double n = vnoise((double) x, (double) z, 9.0, seed ^ 0x51);
		double f = cell(x, z, seed, 0x54);
		if (f < 0.02) {
			return MAGMA;
		}
		if (f < 0.1) {
			return BURNT + ((int) (f * 700.0) & 0xFF) % BURNT_N;
		}
		double v = Math.max(0.0, Math.min(0.999, n * 1.9 - 0.45));
		return BURNT + (int) (v * v * (double) BURNT_N);
	}

	private static Cut cut(int zone, int top, int a, int b) {
		return new Cut((byte) zone, (short) top, (byte) a, (byte) b);
	}

	/** The column's cut: where the whole of the look is decided. */
	Cut cut(Land.Column c, int x, int z) {
		double dx = (double) x + 0.5 - cx, dz = (double) z + 0.5 - this.cz;
		double r = Math.hypot(dx, dz);
		double a = Math.atan2(dz, dx);
		int g = c.g;
		Wedge w = wedge(a);
		double edge = edge(w);
		boolean far = r > edge * 1.12 * FD_RIM;
		// (past any plate's reach, the land)
		double[] fis = fissure(r, a, w);
		if (far) {
			if (fis != null && !c.fluid) {
				return outCrack(x, z, g, r, fis[0], fis[1]);
			} else if (r < flat(a)) {
				return cut(FLAT, g, 0, 0);
			} else if (knocked(c, x, z, r, a)) {
				return cut(FLAT, g, 0, 0);
			}
			return cut(KEEP, g, 0, 0);
		}
		Plate p = plate(seed, r, a);
		int pid = p.id();
		double lv = (double) level;
		// (each plate bites its own piece out of the edge: the rim broken, not a smooth curve)
		double rc = edge * (0.965 + 0.07 * mh(pid, seed, 0xa9)) * (0.985 + 0.03 * vnoise((double) x, (double) z, 11.0, seed ^ 0x31));
		double u = r / rc;
		if (u >= 1.0) {
			// ---- the rim: the land heaped up in hunks, a plate's worth each, broken by the fissures ----
			if (fis != null && !c.fluid) {
				return outCrack(x, z, g, r, fis[0], fis[1]);
			}
			if (u < FD_RIM && !c.fluid) {
				double e = (u - 1.0) / (FD_RIM - 1.0);
				double hunk = mh(pid, seed, 0xaa);
				double n = vnoise((double) x, (double) z, 7.0, seed ^ 0x35);
				double hh = FD_HEAP * Math.pow(1.0 - e, 1.3) * (0.15 + 1.25 * hunk * hunk) * (0.55 + 0.9 * n);
				return cut(RIM, g + (int) RustMath.round(hh), 0, 0);
			}
			return cut(FLAT, g, 0, 0);
		}
		// ---- the shaft ----
		double su = Math.min(p.sr() / edge, 1.0);
		double wound = FD_SHAFT * (1.0 + 0.22 * Math.sin(3.0 * a + ph[1]) + 0.14 * Math.sin(7.0 * a + ph[2])) * (0.88 + 0.3 * mh(pid, seed, 0xab));
		if (r < wound) {
			return cut(SHAFT, bot, BURNT, BURNT);
		}
		// ---- the floor: a plate of the pattern, where it fell ----
		Fate dest = fate(pid, seed, su);
		double sl = 1.0 + 6.0 * su;
		double sx = (mh(pid, seed, 0xac) - 0.5) * 2.0 * sl, sz = (mh(pid, seed, 0xad) - 0.5) * 2.0 * sl;
		// (the kite it lies on, and how far through the rings, 0 to 1 at the crater's edge)
		int i = 3;
		for (int q = 0; q < 3; q++) {
			if (r * w.ix(q) < 1.0) {
				i = q;
				break;
			}
		}
		double r0 = i == 0 ? 0.0 : 1.0 / w.ix(i - 1);
		double r1 = 1.0 / w.ix(i);
		double through = ((double) i + Math.max(0.0, Math.min(1.0, (r - r0) / (r1 - r0)))) / 4.0;
		// (the pattern laid on the kites, wedge edge on big crease, band on chord, slid with the plate)
		double slid = 1.0 + (sx * Math.cos(a) + sz * Math.sin(a)) / Math.max(r1, 1.0);
		double pa = (w.v / Math.max(w.u + w.v, 1e-6) + sz / Math.max(r, 20.0)) * TAU / FD_N;
		double pr = through * slid * FD_PR / FD_REACH;
		Tile tile = mandala(pr * Math.cos(pa), pr * Math.sin(pa), seed);
		int dig = tile == null ? 0 : tile.dig();
		// (each plate one level of the bowl, so its edges stand proud; the level eased into the land's own heights by the rim)
		double bow = Math.min(bowl(su), bowl(u * 0.92));
		double t = sstep(0.0, 0.24, 1.0 - u);
		double base = (double) g + (lv - (double) g) * t;
		double tilt = shift(pid, seed, dx, dz, p.sa(), p.sr(), su, dest == Fate.GONE) + kiteDrop(seed, w, i, r, r0, r1, facet(pattern, w, i, r)) * t;
		double fu = 1.0 - Math.max(0.0, Math.min(1.0, (r - wound) / FD_FUNNEL_R));
		double funnel = FD_FUNNEL * (fu * fu);
		double topf = base - bow - FD_TERR * (double) dig - funnel + tilt;
		// (never heaped higher than a little over the land round it; hollows filled)
		int top = Math.min(Math.min((int) RustMath.round(topf), Math.max(g, level) + 18), g + FD_FILL);
		double crack = -1.0;
		double cw = (0.7 + 1.5 * vnoise((double) x, (double) z, 23.0, seed ^ 0x37)) * (0.7 + 0.6 * su);
		if (p.gap() < cw) {
			crack = 1.0 - p.gap() / cw;
			top -= (int) (4.0 + 9.0 * (1.0 - p.gap() / cw) + 7.0 * mh(pid, seed, 0xae));
		}
		double fs;
		if (fis != null) {
			fs = fis[0];
		} else {
			fs = ringCrack(r, a, w);
			if (fs < 0.0) {
				fs = panelCrack(pattern, w, i, r);
			}
		}
		if (fs >= 0.0) {
			top -= (int) (10.0 + 26.0 * fs);
		}
		top = Math.max(top, bot + 1);
		if (crack >= 0.0 || fs >= 0.0) {
			double v = Math.max(Math.max(crack, 0.0), Math.max(fs, 0.0));
			double f = cell(x, z, seed, 0x55);
			int ca = v > 0.7 && f < 0.1 ? MAGMA : v > 0.7 && f < 0.13 ? CRYING : BURNT + (int) (f * 3.99);
			return cut(CRACK, top, ca, BURNT);
		}
		// ---- the pattern burnt off it ----
		if (tile == null) {
			return cut(CRACK, top, burnt(x, z, seed), BURNT);
		}
		double edgeBurn = 1.0 - Math.min(p.gap() / 7.0, 1.0);
		double burn, keep;
		double sw = sstep(0.64, 0.78, vnoise(dx, dz, 38.0, seed ^ 0x3a));
		double lean = 0.03 + 0.14 * su * su + 0.55 * sstep(0.74, 0.98, Math.max(su, u));
		switch (dest) {
			case HELD -> {
				burn = lean + 0.26 * edgeBurn * edgeBurn + 0.6 * sw;
				keep = 1.0;
			}
			case BURNT -> {
				burn = 0.62 + 0.3 * edgeBurn + 0.4 * sw;
				keep = 1.0;
			}
			default -> {
				burn = 1.2;
				keep = 0.0;
			}
		}
		double v = 0.72 * vnoise((double) x, (double) z, 6.0, seed ^ 0x38) + 0.28 * cell(x, z, seed, 0x56);
		// (about half way through the noise's range at burn 0.5)
		if (keep == 0.0 || v < 0.08 + 0.72 * burn) {
			return cut(CRACK, top, burnt(x, z, seed), BURNT);
		}
		return cut(FLOOR, top, tile.top(), tile.under());
	}

	/** A fissure past the crater's edge, cut down into the land: shallower and thinner as it runs out. */
	private Cut outCrack(int x, int z, int g, double r, double f, double len) {
		double d = 5.0 + 26.0 * Math.sqrt(f) * Math.sqrt(Math.max(1.0 - r / len, 0.0));
		double v = cell(x, z, seed, 0x57);
		int a = f > 0.7 && v < 0.1 ? MAGMA : f > 0.7 && v < 0.13 ? CRYING : BURNT + (int) (v * 3.99);
		return cut(CRACK, Math.max(g - (int) d, bot + 1), a, BURNT);
	}

	/** How hard it still hits column (x, z) in the band past the flattened land: 1 at its inner edge, to 0 at its outer (-1: not in it). */
	double band(double r, double a) {
		double e = r - flat(a);
		return e >= 0.0 && e < FD_BAND ? 1.0 - e / FD_BAND : -1.0;
	}

	/** A tree in the band knocked flat (more of them near the flattened land). */
	boolean knocked(Land.Column c, int x, int z, double r, double a) {
		if (c.trunk < 3 || c.fluid) {
			return false;
		}
		double p = band(r, a);
		return p >= 0.0 && mh(x * 92_821 ^ z * 68_917, seed, 0x91) < 0.75 * Math.pow(p, 1.1);
	}

	/** The land past the rim blackened, in rays out to FD_CHAR and past. Null where the ground shows through. */
	String charred(int x, int z, double r, double a) {
		double ray = ray(a);
		double n = vnoise((double) x, (double) z, 8.0, seed ^ 0x71);
		double f = cell(x, z, seed, 0x74);
		double inner = FD_R * FD_RIM * 1.02;
		double reach = inner + 34.0 + (FD_CHAR * 1.06 - inner - 34.0) * ray;
		double k = Math.pow(1.0 - Math.max(0.0, Math.min(1.0, (r - inner) / (reach - inner))), 0.7);
		if (0.65 * n + 0.35 * f > 0.1 + 0.95 * k) {
			return null;
		}
		if (f < 0.018 && r < FD_CHAR) {
			return "minecraft:magma_block";
		} else if (k > 0.55) {
			return PAL[burnt(x, z, seed)];
		} else if (n > 0.62) {
			return "minecraft:coarse_dirt";
		} else if (n > 0.4) {
			return "minecraft:blackstone";
		} else if (n > 0.3) {
			return "minecraft:black_concrete";
		}
		return "minecraft:podzol";
	}

	/** The rim's heap, thrown earth turned over: dark rock on top, now and then a shard of the pattern; `k`: how far up it. */
	static String ejecta(int x, int y, int z, double k, int seed) {
		double n = vnoise((double) x * 1.3 + (double) y * 0.71, (double) z * 1.3, 4.0, seed ^ 0x61);
		double f = mh(x * 73_856_093 ^ y * 19_349_663 ^ z * 83_492_791, seed, 0x62);
		if (f < 0.035) {
			return PAL[12 + (int) (f * 340.0) % 12];
		}
		k = k + 0.3 * (n - 0.5);
		if (k > 0.55) {
			if (n > 0.62) {
				return "minecraft:basalt";
			} else if (n > 0.42) {
				return "minecraft:blackstone";
			} else if (n > 0.3) {
				return "minecraft:black_concrete";
			}
			return "minecraft:cobbled_deepslate";
		} else if (n > 0.6) {
			return "minecraft:blackstone";
		} else if (n > 0.42) {
			return "minecraft:coarse_dirt";
		} else if (n > 0.28) {
			return "minecraft:rooted_dirt";
		}
		return "minecraft:podzol";
	}
}
