package dev.orbital.naughtylist;

import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.land.Due;
import dev.orbital.land.Land;
import dev.orbital.land.Wave;
import dev.orbital.nuke.NkLand;
import dev.orbital.nuke.NkLandShape;
import dev.orbital.nuke.NkWave;
import dev.orbital.util.RustMath;
import java.util.ArrayList;
import java.util.List;

/**
 * The last present's blast: a terraced black crater 200 across, lit by veins of red and green and by what is left of the snowflake's
 * lines across its floor, the land flattened out to 230 and its trees laid down pointing away out to 300, coal and wrapping strewn, and
 * bent candy-striped girders driven into the ground. The snowflake's arms run on through its rim.
 */
final class NlBlast {
	final NlGround g;
	final NlDig dig;
	final NkLandShape shape;
	/** The wave: as fast as the shock while the world can take it, all of it in before the first of the debris comes down. */
	final NkWave wave = wave();

	static NkWave wave() {
		return new NkWave(NlClock.HIT, 380_000, NlBlast::cost);
	}
	final int seed;
	/** The snowflake's three lines: each one's way over the ground (x, z). */
	private final double[][] lines = new double[3][];

	NlBlast(NlGround g, NlDig dig, NlGeo geo) {
		this.g = g;
		this.dig = dig;
		seed = geo.seed;
		double tau = NkLandShape.TAU;
		shape = new NkLandShape(g.bx + 0.5, g.bz + 0.5, new double[] {tau * mh(1, seed, 0xc1), tau * mh(2, seed, 0xc1), tau * mh(3, seed, 0xc1)}, seed);
		for (int r = 0; r < 3; r++) {
			NlBeams.Cut c = NlBeams.cut(geo, r, 0);
			double l = NlFlake.length(c);
			lines[r] = new double[] {(c.bx() - c.ax()) / l, (c.bz() - c.az()) / l};
		}
	}

	private static double cost(double r) {
		double u = r / NlClock.CRATER_R;
		return u < 1 ? NkLandShape.bowl(u) + 6 : u < NkLandShape.RIM ? NkLandShape.heap(u, 0.5) + 6 : r < NlClock.FLAT ? 4 : r < NlGround.READ ? 3 : 1;
	}

	/** How far out column (x, z) is, its angle, and how far in the crater's radii: rounder than the Nuke's, its edge still ragged. */
	private double[] at(int x, int z) {
		double dx = x + 0.5 - shape.cx, dz = z + 0.5 - shape.cz, r = Math.hypot(dx, dz), a = Math.atan2(dz, dx);
		double p = 6.28 * mh(1, seed, 0xc2), wob = 1 + 0.045 * Math.sin(3 * a + p) + 0.03 * Math.sin(5 * a + 2 * p) + 0.02 * Math.sin(11 * a + 3 * p);
		return new double[] {r, a, r / (NlClock.CRATER_R * wob * (0.94 + 0.12 * vnoise(x, z, 7, seed ^ 0x31)))};
	}

	/** What the blast makes of column (x, z): its new top (NlGround.KEPT: left). Asked again after it is dug it says the same. */
	int top(int x, int z) {
		Land.Column c = g.at(x, z);
		double[] t = at(x, z);
		double r = t[0], u = t[2];
		int now = NlGround.surface(c), was = g.before(x, z);
		if (u < 1) {
			double d = NkLandShape.bowl(u) * (NlClock.CRATER_D / NkLandShape.CRATER_D) + 1.8 * (vnoise(x, z, 5, seed ^ 0x401) - 0.5) * Math.min(1, (1 - u) * 6);
			// (level round the tree, whatever the land was)
			double level = 1 - RustMath.smooth(NlTree.LEVEL, NlTree.LEVEL + 14, r);
			int y = (int) Math.round((was - d) * (1 - level) + (g.by - NlClock.CRATER_D) * level);
			return level >= 1 ? y : Math.min(now, y);
		}
		if (u < NkLandShape.RIM && !c.fluid && !g.has(x, z, NlGround.CUT)) {
			// (none in the cuts, and less beside them: the arms run out through it)
			double k = RustMath.smooth(0.5, 7, g.fromCut(x, z)) * RustMath.smooth(NlCraters.CLEAR, NlCraters.CLEAR + 10, g.fromPlayer(x, z));
			int h = (int) Math.round(NkLandShape.heap(u, 0.6 * vnoise(x, z, 8, seed ^ 0x35) + 0.4 * vnoise(x, z, 3.5, seed ^ 0x36)) * k);
			return h < 1 || g.wetNear(x, z) ? NlGround.KEPT : Math.max(now, was + h);
		}
		return NlGround.KEPT;
	}

	/** The top of (x, z) as the blast will leave it. */
	int after(int x, int z) {
		int t = Math.hypot(x - g.bx, z - g.bz) < NlClock.CRATER_R * 1.8 ? top(x, z) : NlGround.KEPT;
		return t == NlGround.KEPT ? NlGround.surface(g.at(x, z)) : t;
	}

	/** How the crater's floor and walls are lined. */
	private String lined(int x, int y, int z, double u) {
		double n = vnoise(x + y * 0.37, z, 4.5, seed ^ 0x411), m = vnoise(x, z - y * 0.5, 2.2, seed ^ 0x412), k = mh(x * 7_919 + z * 104_729 + y * 31, seed, 0x413);
		if (u > 0.8 && n > 0.45) {
			return m < 0.4 ? "minecraft:coarse_dirt" : m < 0.7 ? "minecraft:tuff" : "minecraft:cobbled_deepslate";
		} else if (n < 0.2) {
			return "minecraft:coal_block";
		} else if (n < 0.42) {
			return k < 0.8 ? "minecraft:blackstone" : "minecraft:coal_block";
		} else if (n < 0.6) {
			return m < 0.5 ? "minecraft:basalt" : "minecraft:smooth_basalt";
		} else if (n < 0.8) {
			return k < 0.7 ? "minecraft:deepslate" : "minecraft:cobbled_deepslate";
		}
		return m > 0.6 ? "minecraft:gravel" : "minecraft:blackstone";
	}

	/** What glows in the crater's floor at (x, z), its top and the lamp under it (null: nothing). */
	private String[] vein(int x, int z, double r, double u) {
		if (u > 0.97) {
			return null;
		}
		double dx = x - g.bx, dz = z - g.bz;
		for (int i = 0; i < 3; i++) {
			double along = dx * lines[i][0] + dz * lines[i][1], off = dz * lines[i][0] - dx * lines[i][1];
			double wander = 3.4 * (vnoise(along, i * 40, 9, seed ^ 0x421) - 0.5) * Math.min(1, r / 30);
			if (r > 7 && Math.abs(off - wander) < 0.5 + 0.7 * vnoise(along, i * 40 + 9, 5, seed ^ 0x422) && vnoise(along, i * 40 + 19, 6, seed ^ 0x423) < 0.8) {
				return NlFlake.glow(i, 0);
			}
		}
		double ridge = Math.abs(vnoise(x, z, 9, seed ^ 0x424) - 0.5), where = vnoise(x, z, 17, seed ^ 0x425);
		if (ridge < 0.016 + 0.018 * (1 - u) && where > 0.4) {
			return where > 0.58 ? new String[] {"minecraft:green_stained_glass", "minecraft:verdant_froglight"} : new String[] {"minecraft:red_stained_glass", "minecraft:shroomlight"};
		}
		return null;
	}

	/** Whether a tree the blast reaches keeps standing, by its trunk's column: 0 swept, 1 felled, 2 stands stripped, 3 stands. */
	private int fate(Land.Column c, int x, int z) {
		double[] t = at(x, z);
		if (t[2] < NkLandShape.RIM * 0.9) {
			return 0;
		}
		if (t[0] > NkLand.READ - 6) {
			// (half its crown would be out of reach)
			return 3;
		}
		if (t[0] < shape.flat(t[1])) {
			return 1;
		}
		if (shape.knockedRa(c, x, z, t[0], t[1])) {
			return 1;
		}
		double p = shape.bandRa(t[0], t[1]);
		return p >= 0 && mh(x * 92_821 ^ z * 68_917, seed, 0x431) < 0.15 + 0.85 * p ? 2 : 3;
	}

	/** Whether the leaves over (x, z) belong to a tree that keeps them. */
	private boolean crowned(int x, int z) {
		for (int dz = -5; dz <= 5; dz++) {
			for (int dx = -5; dx <= 5; dx++) {
				Land.Column c = g.at(x + dx, z + dz);
				if (c != null && c.trunk > 0 && c.leaves != Land.NO_LEAVES && fate(c, x + dx, z + dz) == 3) {
					return true;
				}
			}
		}
		return false;
	}

	/** A part of the wave worked out: dug, heaped, swept, felled, burnt. Returns how many times its reckoning it cost. */
	double part(Plan q, Wave.Sector sec) {
		double cx = shape.cx, cz = shape.cz;
		int[] xz = NlCraters.known(g, sec.cells(cx, cz).xz());
		int n = xz.length / 2;
		if (n == 0) {
			return 0.2;
		}
		Blocks b = new Blocks();
		b.clearOfPlayer = true;
		List<int[]> trees = new ArrayList<>();
		int[] fates = new int[n];
		for (int k = 0; k < n; k++) {
			int x = xz[2 * k], z = xz[2 * k + 1];
			Land.Column c = g.at(x, z);
			if (c.trunk > 0) {
				fates[k] = fate(c, x, z);
				if (fates[k] == 1 && c.trunk >= 3 && !c.fluid) {
					trees.add(new int[] {x, z, c.trunk, c.wood, c.leaves});
				}
			} else if (c.leaves != Land.NO_LEAVES) {
				fates[k] = crowned(x, z) ? 3 : 0;
			}
		}
		if (sec.r0() < NlClock.CRATER_R * 1.8) {
			dig.dig(b, xz, this::top, (x, y, z, depth) -> depth < 0 ? NlCraters.thrown(x, y, z, seed) : lined(x, y, z, at(x, z)[2]));
		}
		for (int k = 0; k < n; k++) {
			int x = xz[2 * k], z = xz[2 * k + 1];
			Land.Column c = g.at(x, z);
			double[] t = at(x, z);
			double r = t[0], a = t[1], u = t[2];
			if (u < 1) {
				String[] v = c.g < g.before(x, z) - 2 ? vein(x, z, r, u) : null;
				if (v != null) {
					b.run(x, z, c.g - 1, c.g - 1, v[1]);
					b.run(x, z, c.g, c.g, v[0]);
					g.mark(x, z, NlGround.VEIN);
				}
				continue;
			}
			boolean flat = r < shape.flat(a);
			double p = shape.bandRa(r, a);
			if (g.has(x, z, NlGround.STANDS)) {
				// (a piece of the debris comes down here: it clears its own place)
				continue;
			}
			if (c.top > NlGround.surface(c)) {
				if (flat && u >= NkLandShape.RIM * 0.9 && c.trunk >= 3 && !c.fluid) {
					dig.sweep(b, x, z, c, 1 + (int) (mh(x * 31 + z * 17, seed, 0x83) * 2));
				} else if (flat) {
					dig.sweep(b, x, z, c, 0);
				} else if (p >= 0 && c.trunk > 0) {
					if (fates[k] == 1) {
						dig.sweep(b, x, z, c, 1 + (int) (mh(x * 31 + z * 17, seed, 0x83) * 3));
					} else if (fates[k] == 2) {
						// (its crown gone, a burnt pole left)
						b.run(x, z, c.g + 1 + c.trunk, c.top, "minecraft:air");
						b.put(x, z, c.g + 1, c.g + c.trunk, "minecraft:dark_oak_log", Land.LOG_Y[c.wood], false);
						dig.trunk(x, z, c);
						c.leaves = Land.NO_LEAVES;
						c.crown = 0;
						c.top = c.g + c.trunk;
					}
				} else if (p >= 0 && c.leaves != Land.NO_LEAVES && fates[k] != 3) {
					dig.sweep(b, x, z, c, 0);
				} else if (p >= 0 && c.top == c.g + 1 && !g.has(x, z, NlGround.USED) && mh(x * 31 + z * 17, seed, 0x432) < 0.4 + 0.6 * p) {
					dig.sweep(b, x, z, c, 0);
				}
			}
			if (c.fluid || g.has(x, z, NlGround.CUT) || c.g != g.before(x, z)) {
				continue;
			}
			if (c.ground > 0) {
				String m = u < NkLandShape.RIM * 1.3 ? NlFlake.scorch(x, z, 0.42 * (r - NlClock.CRATER_R), 34, seed) : null;
				if (m == null) {
					m = NkLandShape.charred(x, z, r, a, seed);
				}
				if (m != null) {
					b.run(x, z, c.g, c.g, m);
					c.ground = 0;
				}
			}
		}
		dig.strip(b);
		float at = sec.when(wave);
		for (Blocks.Timed e : b.splitBy((x, z) -> g.due(x, z, Math.max(at, wave.chunk(cx, cz, x, z))))) {
			q.act(e.t(), new Plan.Edit(e.blocks()));
		}
		Due due = new Due();
		for (int[] t : trees) {
			float wait = 0.1f + 0.3f * (float) mh(t[0] * 31 + t[1], seed, 0x433);
			// (one log in three lies out a good way, thrown on by the blast)
			dig.fell(due, NlClock.HIT, t[0], t[1], t[2], t[3], t[4], t[0] + 0.5 - cx, t[1] + 0.5 - cz, true, (x, z, c) -> c.g == g.before(x, z) && g.fromPlayer(x, z) > 3,
					(x, z) -> Math.max(at, wave.chunk(cx, cz, x, z)) + wait);
		}
		due.push(q);
		return 1;
	}

	/** Snow, ice, coal and wrapping thrown up out of it. */
	void thrown(Plan q) {
		Rng rng = new Rng((seed & 0xFFFFFFFFL) ^ 0x7b10L);
		String[] of = {"minecraft:snow_block", "minecraft:blackstone", "minecraft:coal_block", "minecraft:red_concrete", "minecraft:white_concrete", "minecraft:green_concrete", "minecraft:packed_ice",
				"minecraft:gold_block"};
		for (int i = 0; i < 170; i++) {
			double a = rng.uniform(0, 2 * Math.PI), r = 20 + 72 * Math.sqrt(rng.next()), v = 1.0 + 1.5 * rng.next();
			double x = shape.cx + Math.cos(a) * r, z = shape.cz + Math.sin(a) * r;
			int y = g.before((int) Math.floor(x), (int) Math.floor(z));
			if (y == NlGround.KEPT) {
				continue;
			}
			double k = rng.next();
			String b = of[k < 0.38 ? 0 : k < 0.5 ? 1 : k < 0.62 ? 2 : k < 0.72 ? 3 : k < 0.77 ? 4 : k < 0.83 ? 5 : k < 0.97 ? 6 : 7];
			q.at(NlClock.HIT + 0.05f + 0.25f * (float) rng.next(), NlCraters.falling(x, y + 3 + 5 * rng.next(), z, b, Math.cos(a) * v, 0.9 + 1.2 * rng.next(), Math.sin(a) * v, true));
		}
	}

	/** Coal, torn paper and ribbon in rays out over the flattened land, and a few fires' worth of embers. */
	void rubble(Plan q) {
		Rng rng = new Rng((seed & 0xFFFFFFFFL) ^ 0x7b11L);
		Due due = new Due();
		for (int i = 0; i < 1500; i++) {
			double ray = Math.floor(rng.next() * 19), a = ray * 0.3307 + 0.8 * mh((int) ray, seed, 0x441) + 0.11 * (rng.next() + rng.next() - 1);
			double r = NlClock.CRATER_R * 0.9 + 185 * Math.pow(rng.next(), 1.25);
			int x = (int) Math.floor(shape.cx + Math.cos(a) * r), z = (int) Math.floor(shape.cz + Math.sin(a) * r);
			float t = wave.at(r) + 0.6f + 2.2f * (float) rng.next();
			double k = rng.next();
			String[] w = NlCraters.paper(rng.integer(0, NlModel.wraps() - 1));
			if (k < 0.42) {
				// (a lump of coal, now and then a heap of it)
				NlCraters.scrap(due, g, x, z, NlClock.HIT, t, "minecraft:coal_block");
				if (k < 0.14) {
					for (int[] d : new int[][] {{1, 0}, {0, 1}, {-1, 0}}) {
						NlCraters.scrap(due, g, x + d[0], z + d[1], NlClock.HIT, t, "minecraft:coal_block");
					}
				}
			} else if (k < 0.62) {
				NlCraters.scrap(due, g, x, z, NlClock.HIT, t, k < 0.52 ? "minecraft:blackstone" : k < 0.58 ? "minecraft:packed_ice" : "minecraft:snow_block");
			} else if (k < 0.92) {
				for (int j = 0; j < 4; j++) {
					NlCraters.scrap(due, g, x + rng.integer(-1, 1), z + rng.integer(-1, 1), NlClock.HIT, t, w[1]);
				}
			} else {
				double b = rng.uniform(0, 2 * Math.PI), turn = rng.uniform(-0.5, 0.5), px = x + 0.5, pz = z + 0.5;
				for (int j = 0; j < 12; j++) {
					NlCraters.scrap(due, g, (int) Math.floor(px), (int) Math.floor(pz), NlClock.HIT, t, w[2]);
					px += Math.cos(b);
					pz += Math.sin(b);
					b += turn;
				}
			}
		}
		due.push(q);
	}

	/** Bent girders of the sleigh's bomb rack, striped like candy, driven into the ground round the crater and into its wall. */
	void girders(Plan q, int n) {
		for (int i = tried; i < tried + n && made < 15; i++) {
			boolean in = made < 3;
			double a = 6.2832 * mh(i, seed, 0x451), r = in ? 56 + 30 * mh(i, seed, 0x452) : 112 + 105 * mh(i, seed, 0x452);
			double x0 = shape.cx + Math.cos(a) * r, z0 = shape.cz + Math.sin(a) * r;
			if (girder(q, i, x0, z0, a + 1.6 * (mh(i, seed, 0x453) - 0.5) + (in ? Math.PI : 0), 17 + 15 * mh(i, seed, 0x454), 1.25 + 0.75 * mh(i, seed, 0x455))) {
				made++;
			}
		}
		tried += n;
	}

	/** Places tried for a girder, and girders standing. */
	private int tried, made;

	private boolean girder(Plan q, int id, double x0, double z0, double a, double len, double thick) {
		Land.Column foot = g.at((int) Math.floor(x0), (int) Math.floor(z0));
		if (foot == null || foot.fluid) {
			return false;
		}
		// (leant over, bent further where it buckled, its end curling)
		double up = 1.15 - 0.5 * mh(id, seed, 0x461), turn = -(0.035 + 0.05 * mh(id, seed, 0x462)), side = 0.03 * (mh(id, seed, 0x463) - 0.5), kink = len * (0.35 + 0.3 * mh(id, seed, 0x464));
		double x = x0, z = z0, y = foot.g + 0.5 - Math.sin(up) * 6;
		x -= Math.cos(a) * Math.cos(up) * 6;
		z -= Math.sin(a) * Math.cos(up) * 6;
		String other = mh(id, seed, 0x465) < 0.3 ? "minecraft:green_concrete" : "minecraft:red_concrete";
		java.util.Map<Long, java.util.TreeMap<Integer, String>> cols = new java.util.HashMap<>();
		int rr = (int) Math.ceil(thick) + 1;
		for (double s = 0; s < len + 6; s += 0.4) {
			double ux = Math.cos(a) * Math.cos(up), uy = Math.sin(up), uz = Math.sin(a) * Math.cos(up);
			for (int i = -rr; i <= rr; i++) {
				for (int j = -rr; j <= rr; j++) {
					for (int k = -rr; k <= rr; k++) {
						int bx = (int) Math.floor(x) + i, by = (int) Math.floor(y) + j, bz = (int) Math.floor(z) + k;
						double ex = bx + 0.5 - x, ey = by + 0.5 - y, ez = bz + 0.5 - z;
						if (ex * ex + ey * ey + ez * ez > thick * thick) {
							continue;
						}
						double band = (s + ex * ux + ey * uy + ez * uz + 0.8 * (ex * -Math.sin(a) + ez * Math.cos(a))) / 4.4;
						cols.computeIfAbsent(RustMath.key(bx, bz), o -> new java.util.TreeMap<>()).put(by, band - Math.floor(band) < 0.5 ? other : "minecraft:white_concrete");
					}
				}
			}
			x += ux * 0.4;
			y += uy * 0.4;
			z += uz * 0.4;
			double hard = s > kink && s < kink + 3 ? 5 : 1;
			up += turn * 0.4 * hard;
			a += side * 0.4 * hard;
		}
		for (long k : cols.keySet()) {
			int bx = NlGround.keyX(k), bz = NlGround.keyZ(k);
			for (int dz = -2; dz <= 2; dz++) {
				for (int dx = -2; dx <= 2; dx++) {
					if (g.has(bx + dx, bz + dz, NlGround.STANDS)) {
						return false;
					}
				}
			}
			Land.Column c = g.at(bx, bz);
			if (c == null || c.fluid || g.fromPlayer(bx, bz) < 12 || g.has(bx, bz, NlGround.CUT) || Math.hypot(bx - g.bx, bz - g.bz) < NlTree.LEVEL + 12) {
				return false;
			}
		}
		Blocks b = new Blocks();
		b.clearOfPlayer = true;
		float t = 0;
		for (var e : cols.entrySet()) {
			int bx = NlGround.keyX(e.getKey()), bz = NlGround.keyZ(e.getKey());
			Land.Column c = g.at(bx, bz);
			if (c.top > c.g) {
				b.run(bx, bz, c.g + 1, c.top, "minecraft:air");
				NlGround.bare(c);
			}
			for (var v : e.getValue().entrySet()) {
				if (v.getKey() >= c.g - 2) {
					b.run(bx, bz, v.getKey(), v.getKey(), v.getValue());
					c.top = Math.max(c.top, v.getKey());
				}
			}
			g.mark(bx, bz, NlGround.STANDS);
			t = Math.max(t, wave.at(Math.hypot(bx - g.bx, bz - g.bz)));
		}
		q.blocks(t + 0.4f, b);
		return true;
	}
}
