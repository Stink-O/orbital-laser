package dev.orbital.naughtylist;

import static dev.orbital.util.RustMath.fmt;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.land.Due;
import dev.orbital.land.Land;
import dev.orbital.land.Wave;
import dev.orbital.util.RustMath;
import java.util.ArrayList;
import java.util.List;

/**
 * The thrown presents going off: a black crater each, some 34 across and 9 deep, a heaped rim, the trees round it felled pointing away,
 * and what they were wrapped in blown over the land: torn paper, lengths of ribbon, lumps of coal. The one thrown at the player digs
 * nothing within twenty of where they stood.
 */
final class NlCraters {
	private NlCraters() {}

	/** A present's crater: its radius, depth, how far its rim, the swept land and the felled trees reach, for one of size 1. */
	static final double R = 17, D = 9, RIM = 1.5, FLAT = 26, FELL = 40;
	/** No digging and no heaping this near the player. */
	static final double CLEAR = 20;

	/** The wrap each was thrown in (NlCast's order), and each wrap's paper, its scraps and its ribbon. */
	private static final int[] WRAPPED = {0, 1, 4, 2, 9, 3, 8, 5, 6, 0};
	private static final String[][] PAPER = {{"red_concrete", "red_carpet", "yellow_carpet"}, {"green_concrete", "green_carpet", "red_carpet"},
			{"white_concrete", "white_carpet", "red_carpet"}, {"blue_concrete", "blue_carpet", "white_carpet"}, {"gold_block", "yellow_carpet", "red_carpet"},
			{"purple_concrete", "purple_carpet", "yellow_carpet"}, {"black_concrete", "black_carpet", "red_carpet"}, {"light_blue_concrete", "light_blue_carpet", "white_carpet"},
			{"red_concrete", "red_carpet", "white_carpet"}, {"green_concrete", "green_carpet", "yellow_carpet"}};

	/** The paper, scrap and ribbon of wrap `w`. */
	static String[] paper(int w) {
		String[] p = PAPER[Math.floorMod(w, PAPER.length)];
		return new String[] {"minecraft:" + p[0], "minecraft:" + p[1], "minecraft:" + p[2]};
	}

	/** A part of present `i`'s blast: its ring and angle (null: what it throws and strews, the last). */
	record Part(int i, Wave.Sector sec) {}

	static float due(int i) {
		return NlClock.THROWS[i][1];
	}

	static List<Part> parts(int i) {
		double s = NlClock.THROWS[i][4];
		List<Part> out = new ArrayList<>();
		for (Wave.Sector sec : Wave.sectors(0, FELL * s + 5, 9, 800, 1000, 20)) {
			out.add(new Part(i, sec));
		}
		out.add(new Part(i, null));
		return out;
	}

	private static double wob(double a, int i, int seed) {
		return 1 + 0.1 * Math.sin(3 * a + 6 * mh(i, seed, 0x201)) + 0.06 * Math.sin(5 * a + 6 * mh(i, seed, 0x202));
	}

	static void part(Plan q, NlGround g, NlDig dig, NlGeo geo, Part p, int seed) {
		int i = p.i;
		double s = NlClock.THROWS[i][4], cx = g.bx + 0.5 + geo.lands(i)[0], cz = g.bz + 0.5 + geo.lands(i)[1];
		if (p.sec == null) {
			strew(q, g, i, s, cx, cz, seed);
			return;
		}
		float hit = due(i);
		Wave.Cells cells = p.sec.cells(cx, cz);
		int[] xz = known(g, cells.xz());
		Blocks b = new Blocks();
		b.urgent = true;
		b.clearOfPlayer = true;
		NlDig.Top top = (x, z) -> {
			double dx = x + 0.5 - cx, dz = z + 0.5 - cz, r = Math.hypot(dx, dz), a = Math.atan2(dz, dx);
			double u = r / (R * s * wob(a, i, seed) * (0.92 + 0.16 * vnoise(x, z, 4, seed ^ 0x211)));
			Land.Column c = g.at(x, z);
			int now = NlGround.surface(c);
			double safe = RustMath.smooth(CLEAR, CLEAR + 9, g.fromPlayer(x, z));
			if (u < 1) {
				int d = (int) Math.round((D * s * Math.pow(1 - u * u, 0.75) + 1.6 * (vnoise(x, z, 3, seed ^ 0x212) - 0.5) * (1 - u)) * safe);
				return d < 1 ? NlGround.KEPT : Math.min(now, g.before(x, z) - d);
			}
			if (u < RIM && !c.fluid && safe > 0.99 && !g.has(x, z, NlGround.CUT) && !g.wetNear(x, z)) {
				double e = u - 1.13;
				int h = (int) Math.round((3.6 * s * Math.exp(-e * e / 0.045) + 0.5) * (0.35 + 0.9 * vnoise(x, z, 3.2, seed ^ 0x213)));
				return h < 1 ? NlGround.KEPT : Math.max(now, g.before(x, z) + h);
			}
			return NlGround.KEPT;
		};
		List<int[]> trees = new ArrayList<>();
		int n = xz.length / 2;
		for (int k = 0; k < n; k++) {
			int x = xz[2 * k], z = xz[2 * k + 1];
			Land.Column c = g.at(x, z);
			double r = Math.hypot(x + 0.5 - cx, z + 0.5 - cz);
			if (c.trunk >= 3 && !c.fluid && r > R * s * 1.3 && r < FELL * s * (0.8 + 0.3 * vnoise(x, z, 8, seed ^ 0x214))) {
				trees.add(new int[] {x, z, c.trunk, c.wood, c.leaves});
			}
		}
		dig.dig(b, xz, top, (x, y, z, depth) -> depth < 0 ? thrown(x, y, z, seed) : NlFlake.burnt(x, y, z, 0.1 + depth / (D * s), seed));
		for (int k = 0; k < n; k++) {
			int x = xz[2 * k], z = xz[2 * k + 1];
			Land.Column c = g.at(x, z);
			double r = Math.hypot(x + 0.5 - cx, z + 0.5 - cz);
			if (c.fluid) {
				continue;
			}
			if (r < R * s * 0.55 && c.g < g.before(x, z) - 3 && g.fromPlayer(x, z) > CLEAR && !g.has(x, z, NlGround.VEIN)) {
				// (embers left in its middle)
				double e = Math.abs(vnoise(x, z, 3.7, seed ^ 0x215) - 0.5);
				if (e < 0.045) {
					b.run(x, z, c.g, c.g, "minecraft:magma_block");
					g.mark(x, z, NlGround.VEIN);
				}
			}
			if (r < FLAT * s * (0.85 + 0.35 * vnoise(x, z, 7, seed ^ 0x216)) && c.top > c.g) {
				dig.sweep(b, x, z, c, 0);
			}
			if (c.ground > 0 && !g.has(x, z, NlGround.CUT)) {
				String m = NlFlake.scorch(x, z, Math.max(0, r - R * s * 1.1), 24 * s, seed);
				if (m != null) {
					b.put(x, z, c.g, c.g, m, c.ground == 1 ? "minecraft:grass_block" : "minecraft:dirt", false);
					if (c.top == c.g + 1 && !g.has(x, z, NlGround.USED)) {
						b.run(x, z, c.g + 1, c.g + 1, "minecraft:air");
						c.top = c.g;
					}
					c.ground = 0;
				}
			}
		}
		for (int[] t : trees) {
			Land.Column c = g.at(t[0], t[1]);
			if (c.trunk > 0) {
				dig.sweep(b, t[0], t[1], c, 1 + (int) (mh(t[0] * 31 + t[1] * 17, seed, 0x82) * 2));
			}
		}
		dig.strip(b);
		Blocks.When when = (x, z) -> hit + (float) (Math.hypot(x + 0.5 - cx, z + 0.5 - cz) / NlClock.SOUND);
		for (Blocks.Timed e : b.splitBy((x, z) -> g.due(x, z, when.at(x, z)))) {
			q.act(e.t(), new Plan.Edit(e.blocks()));
		}
		Due due = new Due();
		for (int[] t : trees) {
			float wait = 0.12f + 0.45f * (float) mh(t[0] * 31 + t[1], seed, 0x217);
			dig.fell(due, hit + 0.01f, t[0], t[1], t[2], t[3], t[4], t[0] + 0.5 - cx, t[1] + 0.5 - cz, false, (x, z, k) -> k.g == g.before(x, z) && g.fromPlayer(x, z) > 4,
					(x, z) -> when.at(x, z) + wait);
		}
		due.push(q);
	}

	/** The columns of `xz` whose land is known. */
	static int[] known(NlGround g, int[] xz) {
		Land.IntList out = new Land.IntList();
		for (int k = 0; k < xz.length / 2; k++) {
			if (g.at(xz[2 * k], xz[2 * k + 1]) != null) {
				out.add(xz[2 * k]);
				out.add(xz[2 * k + 1]);
			}
		}
		return out.toArray();
	}

	/** What a rim is heaped of. */
	static String thrown(int x, int y, int z, int seed) {
		double n = vnoise(x * 1.3 + y * 0.71, z * 1.3, 3, seed ^ 0x221), m = mh(x * 7_919 + z * 104_729 + y * 31, seed, 0x222);
		if (n < 0.27) {
			return m < 0.7 ? "minecraft:coarse_dirt" : "minecraft:rooted_dirt";
		} else if (n < 0.45) {
			return m < 0.6 ? "minecraft:cobbled_deepslate" : "minecraft:tuff";
		} else if (n < 0.62) {
			return m < 0.6 ? "minecraft:gravel" : "minecraft:coarse_dirt";
		}
		return m < 0.55 ? "minecraft:blackstone" : m < 0.75 ? "minecraft:basalt" : "minecraft:coal_block";
	}

	/** A dry column nothing lies or stands on, open to the sky (null otherwise). */
	static Land.Column open(NlGround g, int x, int z) {
		Land.Column c = g.at(x, z);
		return c == null || c.fluid || c.top > c.g || g.has(x, z, NlGround.USED | NlGround.STANDS | NlGround.VEIN) || g.fromPlayer(x, z) < 3 ? null : c;
	}

	/** Its paper, ribbon and coal strewn round it, and the blocks it throws. */
	private static void strew(Plan q, NlGround g, int i, double s, double cx, double cz, int seed) {
		Rng rng = new Rng((seed & 0xFFFFFFFFL) ^ 0x5c4a9L ^ (long) i << 24);
		String[] wrap = paper(WRAPPED[i]);
		float hit = due(i);
		Due due = new Due();
		for (int n = 0; n < 110; n++) {
			double r = R * s * (0.35 + 2.3 * Math.pow(rng.next(), 1.3)), a = rng.uniform(0, 2 * Math.PI);
			int x = (int) Math.floor(cx + Math.cos(a) * r), z = (int) Math.floor(cz + Math.sin(a) * r);
			float t = hit + 0.35f + (float) (r / 60) + 0.8f * (float) rng.next();
			if (n % 11 == 0) {
				// (a length of ribbon, curling)
				double b = rng.uniform(0, 2 * Math.PI), turn = rng.uniform(-0.6, 0.6);
				double px = x + 0.5, pz = z + 0.5;
				for (int k = 0; k < 9; k++) {
					scrap(due, g, (int) Math.floor(px), (int) Math.floor(pz), hit + 0.01f, t, wrap[2]);
					px += Math.cos(b);
					pz += Math.sin(b);
					b += turn;
				}
			} else {
				String m = n % 5 == 0 ? "minecraft:coal_block" : n % 7 == 0 ? wrap[0] : n % 13 == 0 ? "minecraft:blackstone" : wrap[1];
				scrap(due, g, x, z, hit + 0.01f, t, m);
				if (n % 5 > 2 && rng.next() < 0.6) {
					scrap(due, g, x + rng.integer(-1, 1), z + rng.integer(-1, 1), hit + 0.01f, t, m);
				}
			}
		}
		due.push(q);
		for (int n = 0; n < 30; n++) {
			double r = R * s * 0.7 * Math.sqrt(rng.next()), a = rng.uniform(0, 2 * Math.PI), h = 0.35 + 0.9 * rng.next();
			double x = cx + Math.cos(a) * r, z = cz + Math.sin(a) * r;
			if (g.fromPlayer((int) Math.floor(x), (int) Math.floor(z)) < CLEAR) {
				continue;
			}
			int y = g.before((int) Math.floor(x), (int) Math.floor(z));
			if (y == NlGround.KEPT) {
				continue;
			}
			double k = rng.next();
			String blk = k < 0.3 ? "minecraft:coarse_dirt" : k < 0.5 ? "minecraft:coal_block" : k < 0.65 ? "minecraft:blackstone" : k < 0.88 ? wrap[0] : "minecraft:dirt";
			q.at(hit + 0.05f + 0.1f * (float) rng.next(), falling(x, y + 1.5 + 2 * rng.next(), z, blk, Math.cos(a) * h, 0.6 + 0.8 * rng.next(), Math.sin(a) * h, k > 0.4));
		}
	}

	static String falling(double x, double y, double z, String blk, double vx, double vy, double vz, boolean breaks) {
		return "summon minecraft:falling_block " + fmt(x, 2) + " " + fmt(y, 2) + " " + fmt(z, 2) + " {BlockState:" + Plan.fallingState(blk) + ",Time:1,DropItem:0b"
				+ (breaks ? ",CancelDrop:1b" : "") + ",Motion:[" + fmt(vx, 3) + "d," + fmt(vy, 3) + "d," + fmt(vz, 3) + "d]}";
	}

	/** One thing a block high laid on (x, z) at `t`, where nothing is and nothing strikes between `from` and then. */
	static boolean scrap(Due due, NlGround g, int x, int z, float from, float t, String block) {
		Land.Column c = open(g, x, z);
		if (c == null || g.soon(x, z, from, t)) {
			return false;
		}
		Blocks b = due.get(g.due(x, z, t));
		b.clearOfPlayer = true;
		b.run(x, z, c.g + 1, c.g + 1, block);
		g.laid(x, z);
		return true;
	}
}
