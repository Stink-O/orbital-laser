package dev.orbital.convergence;

import static dev.orbital.convergence.CvLandShape.KEPT;
import static dev.orbital.util.RustMath.fmt;
import static dev.orbital.util.RustMath.key;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.land.Due;
import dev.orbital.land.Hanging;
import dev.orbital.land.Land;
import dev.orbital.land.Wave;
import dev.orbital.land.Wave.Sector;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import dev.orbital.util.RustMath;
import dev.orbital.Tidy;

/** The stages that work out the blast's edits: the crater dug and lined (by half), the flattened land, what hangs round them, the felled trees, the rubble, the basalt left after, the thrown blocks (convergence.rs). */
final class CvBlast {
	private CvBlast() {}

	private static final double TAU = CvLandShape.TAU;
	private static final int READ = CvLand.READ;
	private static final double FLAT = CvLandShape.FLAT, CRATER_R = CvLandShape.CRATER_R;
	/** Real blocks thrown out of the crater as it strikes (convergence.rs's CV_THROWN). */
	static final int THROWN = 240;

	/**
	 * The blast's edits to column (x, z): the crater dug (into `cv`, the carve's: air over its floor, the lava it bares sealed) and lined
	 * (its floor, by half), its rim heaped, the land flattened and charred, the crowns stripped (into `b`, the lining's).
	 * `grid`/`gi`: where to note it was cleared through (gi < 0: nowhere).
	 */
	static void blastCol(Blocks b, Blocks cv, CvLand land, CvLandShape s, int bx, int bz, int x, int z, boolean[] grid, int gi) {
		Land.Column c = land.at(bx, bz, x, z);
		if (c == null) {
			return;
		}
		double[] t = s.at(x, z);
		double r = t[0], ang = t[1], u = t[2];
		if (r > (double) READ) {
			return;
		}
		// (the rim's heap is kept off water only: lava is dug and heaped over like dry land)
		boolean wet = CvLandShape.waterNear(land, bx, bz, x, z);
		int ng = s.newGroundAt(c, x, z, r, ang, u);
		boolean worked = !c.fluid || CvLandShape.lavaWorked(c, u);
		if (gi >= 0) {
			grid[gi] = worked && ng != KEPT;
		}
		// (lava by the crater not dug out with it (its rim, the edge where the bowl rounds to nothing), a pool the crater cuts through:
		// cooled as the crater is dug, so none pours in over the open pit before the rim is heaped; basalt with a crust of magma at the
		// pool's surface, the rim's heap then put over it. The pool past the rim stays lava, held back by it.)
		int crust = CvLandShape.lavaWorked(c, u) && ng != KEPT && ng >= c.g ? c.wtop : c.g;
		if (crust > c.g) {
			cv.put(x, z, c.g + 1, crust - 1, "minecraft:basalt", "minecraft:lava", false);
			cv.put(x, z, crust, crust, "minecraft:magma_block", "minecraft:lava", false);
		}
		if (ng != KEPT && ng < c.g) {
			int top = ng;
			// the crater: dug, everything over it gone, its new face scorched (two deep near the middle), the water and lava in the
			// ground it bares sealed (water it cuts into goes like any other block: what is left of it flows in, as round a TNT blast)
			// (dug out first, as it strikes: the pit open to its floor before any of it is lined)
			cv.run(x, z, top + 1, Math.max(c.top, c.g), "minecraft:air");
			// (the lava in the ground it bares sealed as it is dug: lava pouring in would burn everything)
			int lo = CvLandShape.sealLo(land, bx, bz, x, z, top, r, ang, u);
			cv.put(x, z, lo, top - 1, "minecraft:stone", "minecraft:lava", false);
			// (then lined, by half: the Nether's, the Aether's, the seam between; a soul fire now and then on the Nether's soul soil,
			// which never spreads)
			int side = s.side(x, z);
			for (int y = top - 1; y <= top; y++) {
				b.run(x, z, y, y, CvLandShape.scorched(x, y, z, u, s.seed, side));
			}
			// (fire on the Nether half's floor: soul fire on soul soil, fire on netherrack, which burns on it for good; nothing in the
			// crater burns, so neither spreads)
			String fl = CvLandShape.scorched(x, top, z, u, s.seed, side);
			double hf = mh(x * 31 + z * 17, s.seed, 0x82);
			if (side == 0 && fl.equals("minecraft:soul_soil") && hf < 0.3) {
				b.run(x, z, top + 1, top + 1, "minecraft:soul_fire");
			} else if (side == 0 && fl.equals("minecraft:netherrack") && u < 0.85 && hf < 0.035) {
				b.run(x, z, top + 1, top + 1, "minecraft:fire");
			}
		} else if (ng != KEPT && ng > c.g && !wet && worked) {
			int top = ng;
			// the rim: earth heaped on it, what stood there swept off (none heaped in or by the water); right by the crater's edge, what
			// its wall bares sealed
			double hk = (double) Math.max(top - c.g, 1);
			for (int y = c.g + 1; y <= top; y++) {
				b.run(x, z, y, y, CvLandShape.ejecta(x, y, z, (double) (y - c.g) / hk, s.seed, s.side(x, z)));
			}
			// (over a cooled pool: only what stood over its surface)
			if (c.top > Math.max(top, crust)) {
				b.run(x, z, Math.max(top, crust) + 1, c.top, "minecraft:air");
			}
			if (u < 1.08) {
				int lo = CvLandShape.sealLo(land, bx, bz, x, z, c.g, r, ang, u);
				if (lo < c.g - 3) {
					b.put(x, z, lo, c.g, "minecraft:stone", "minecraft:lava", false);
				}
			}
		} else if (c.fluid && !c.lava) {
			// (left alone)
		} else if (ng != KEPT) {
			// flattened: everything standing on the land swept off (a felled tree's stump left), the grass charred; over lava (a pool on
			// the flattened land, or the rim's where no heap went on it) only what stood over its surface
			int stump = c.trunk > 0 ? 1 + (int) (mh(x * 31 + z * 17, s.seed, 0x81) * 2.0) : 0;
			int base = c.lava ? Math.max(c.wtop, crust) : c.g + stump;
			if (c.top > base) {
				b.run(x, z, base + 1, c.top, "minecraft:air");
			}
			if (c.ground == 1 && !c.lava) {
				turned(b, c, s, x, z, r, ang);
			}
		} else {
			if (c.ground == 1) {
				turned(b, c, s, x, z, r, ang);
			}
			// in the band past it: the crowns stripped, in patches, wholly near it and their tops further out
			double p;
			if (c.leaves != Land.NO_LEAVES && (p = s.bandRa(r, ang)) >= 0.0
					&& vnoise((double) x, (double) z, 5.0, s.seed ^ 0x93) < 0.25 + 0.75 * p) {
				int keep = (int) Math.floor((double) (c.top - c.g) * (1.0 - Math.min(0.35 + 0.8 * p, 1.0)));
				b.put(x, z, c.g + 1 + keep, c.top, "minecraft:air", Land.LEAF_NAMES[c.leaves], false);
				// (and the snow that lay on them: it would be left in the air)
				b.put(x, z, c.g + 1 + keep, c.top + 1, "minecraft:air", Tidy.SNOW, false);
			}
		}
	}

	/** The grass turned (the Nether's one side, the Aether's the other, the seam's between), and what grows on it. */
	private static void turned(Blocks b, Land.Column c, CvLandShape s, int x, int z, double r, double ang) {
		String[] m = s.charred(x, z, r, ang, s.seed);
		if (m != null) {
			b.put(x, z, c.g, c.g, m[0], "minecraft:grass_block", false);
			if (m[1] != null) {
				b.put(x, z, c.g + 1, c.g + 1, m[1], "minecraft:air", false);
			}
		}
	}

	/**
	 * One part of a ring of the blast: its edits as the wave reaches it, what they leave hanging tidied the tick after, and the
	 * trees standing in it felled (lying out over the land past it, once the wave has swept that too). Returns how much more than
	 * its estimate it cost (1 for land of the usual height: tall forest is dearer).
	 */
	static double blastPart(Plan q, CvLand land, CvLandShape s, Set<Long> used, byte[] cache, CvWave wave, Sector sec) {
		int bx = q.bx, bz = q.bz;
		Wave.Cells cs = sec.cells(s.cx, s.cz);
		int x0 = cs.x0(), z0 = cs.z0(), x1 = cs.x1(), z1 = cs.z1();
		int[] xz = cs.xz();
		int n = cs.count();
		float t = sec.when(wave);
		Blocks b = new Blocks(), cv = new Blocks();
		// (what each column was made, for the tidying: cleared through or left)
		int gw = x1 - x0 + 1;
		boolean[] grid = new boolean[gw * (z1 - z0 + 1)];
		for (int i = 0; i < n; i++) {
			int x = xz[2 * i], z = xz[2 * i + 1];
			int gi = (z - z0) * gw + (x - x0);
			blastCol(b, cv, land, s, bx, bz, x, z, grid, gi >= 0 && gi < grid.length ? gi : -1);
		}
		// (each chunk's edits on the tick each wave has swept all of it: its sections redrawn once a wave; the crater's dug out on the
		// carve's, as it reaches the chunk's middle, well before the lining's)
		for (Blocks.Timed e : cv.splitBy((x, z) -> wave.carveChunk(s.cx, s.cz, x, z))) {
			q.act(e.t(), new Plan.Edit(e.blocks()));
		}
		dev.orbital.Blocks.When when = (x, z) -> Math.max(wave.chunk(s.cx, s.cz, x, z), t);
		for (Blocks.Timed e : b.splitBy(when)) {
			q.act(e.t(), new Plan.Edit(e.blocks()));
		}
		// (what is left hanging round what changed: leaves of a tree whose trunk went, plants whose ground went)
		// (well within the flattened land, where every column is cleared through, nothing is left hanging: only by water, lava or a
		// column not read)
		boolean inner = sec.r1() + (double) Tidy.BORDER + 1.0 < 0.86 * FLAT;
		boolean need = !inner || Hanging.anyUncleared(grid, gw, x0, z0, s.cx, s.cz, sec)
				|| Hanging.anyOpen(land, bx, bz, x0, z0, x1, z1, Tidy.BORDER);
		// (the columns round it, outside it, as the wave leaves them: so nothing is tidied twice; what each is made of worked out once
		// and kept)
		Hanging.note(cache, land, bx, bz, xz, grid, gw, x0, z0);
		Blocks tb;
		if (!need) {
			tb = new Blocks();
		} else {
			tb = Tidy.tidy(x0, z0, x1, z1, 40, -1, (x, z) -> {
				int ix = Hanging.index(land, bx, bz, x, z);
				if (ix < 0) {
					return Tidy.Col.KEPT;
				}
				if (cache[ix] == 0) {
					double dx = (double) x + 0.5 - s.cx, dz = (double) z + 0.5 - s.cz;
					boolean cleared;
					Land.Column c = land.cols[ix];
					if (c == null) {
						cleared = false;
					} else if (c.fluid && !(c.lava && CvLandShape.lavaWorked(c, s.at(x, z)[2]))) {
						cleared = false;
					} else if (dx * dx + dz * dz < (0.86 * FLAT) * (0.86 * FLAT)) {
						// (well within the flattened land: cleared through, whatever its edge does)
						cleared = true;
					} else if (dx * dx + dz * dz > (1.14 * FLAT) * (1.14 * FLAT) && c.trunk < 3) {
						// (well past it: only a tree knocked flat)
						cleared = false;
					} else {
						cleared = s.newGround(c, x, z) != KEPT;
					}
					// (3, 4: what the wave will make of it, not reached yet)
					cache[ix] = (byte) (cleared ? 3 : 4);
				}
				return cache[ix] == 1 || cache[ix] == 3 ? Tidy.Col.CLEARED : Tidy.Col.KEPT;
			});
		}
		// (what hangs over a column left as it was reaches no higher than what the read saw on it: the runs cut to that, and none
		// where nothing stood over its ground)
		Hanging.cutToRead(tb, land, bx, bz, cache);
		// (on the same tick as the chunk's edits, after them: one redraw)
		for (Blocks.Timed e : tb.splitBy(when)) {
			q.act(e.t(), new Plan.Edit(e.blocks()));
		}
		Due due = new Due();
		fell(due, land, s, used, wave, bx, bz, xz);
		due.push(q);
		int tall = 0;
		for (int i = 0; i < n; i++) {
			Land.Column c = land.at(bx, bz, xz[2 * i], xz[2 * i + 1]);
			if (c != null && (!c.fluid || c.lava)) {
				tall += Math.max(c.top - c.g, 0);
			}
		}
		return 1.0 + (double) tall / (double) Math.max(n, 1) / 35.0;
	}

	/** A column a log may lie on: flattened, not the crater or its rim, dry, its ground near the last one's (KEPT: none). */
	private static int lie(CvLand land, int bx, int bz, CvLandShape s, int x, int z, int gy) {
		Land.Column c = land.at(bx, bz, x, z);
		if (c == null) {
			return KEPT;
		}
		double[] t = s.at(x, z);
		double r = t[0], a = t[1], u = t[2];
		if (c.fluid || u < CvLandShape.RIM || Math.abs(c.g - gy) > 1 || land.wetNear(bx, bz, x, z)) {
			return KEPT;
		}
		// (past the flattened land: only on open ground)
		if (r > s.flat(a) - 1.0 && (s.band(x, z) < 0.0 || c.trunk > 0 || c.top > c.g + 1)) {
			return KEPT;
		}
		return c.g;
	}

	/**
	 * The trees standing on `cells` felled, lying on the land pointing away from the blast (their leaves crushed round their
	 * crowns, stripped off near it), each put in once the wave has swept the land it lies on.
	 */
	static void fell(Due due, CvLand land, CvLandShape s, Set<Long> used, CvWave wave, int bx, int bz, int[] cells) {
		for (int ci = 0; ci < cells.length / 2; ci++) {
			int x = cells[2 * ci], z = cells[2 * ci + 1];
			Land.Column c = land.at(bx, bz, x, z);
			if (c == null || c.trunk < 3 || c.fluid) {
				continue;
			}
			double[] t = s.at(x, z);
			double r = t[0], a = t[1], u = t[2];
			if (u < CvLandShape.RIM || (r > s.flat(a) - 1.0 && !s.knocked(c, x, z))) {
				continue;
			}
			double dx = Math.cos(a), dz = Math.sin(a);
			int sx, sz;
			String log;
			if (Math.abs(dx) > Math.abs(dz)) {
				sx = RustMath.sign(dx);
				sz = 0;
				log = Land.LOG_X[c.wood];
			} else {
				sx = 0;
				sz = RustMath.sign(dz);
				log = Land.LOG_Z[c.wood];
			}
			int hk = x * 73_856_093 ^ z * 19_349_663;
			int want = Math.min(Math.max(c.trunk - 1, 2), 4 + (int) (mh(hk, s.seed, 1) * 4.0));
			boolean any = false;
			int lastX = 0, lastZ = 0;
			int gy = c.g;
			// (lx, lz, y, block of each log or leaf laid)
			List<Object[]> put = new ArrayList<>();
			for (int n = 1; n <= want; n++) {
				int lx = x + sx * n, lz = z + sz * n;
				if (used.contains(key(lx, lz))) {
					break;
				}
				int g2 = lie(land, bx, bz, s, lx, lz, gy);
				if (g2 == KEPT) {
					break;
				}
				put.add(new Object[] {lx, lz, g2 + 1, log});
				used.add(key(lx, lz));
				gy = g2;
				any = true;
				lastX = lx;
				lastZ = lz;
			}
			// (the crown crushed round its end, further out where the blast has not stripped it)
			if (any && r > 110.0 && c.leaves != Land.NO_LEAVES) {
				String leaves = Land.LEAVES[c.leaves];
				int[][] offs = {{sx, sz}, {sz, sx}, {-sz, -sx}, {sx + sz, sz + sx}, {sx - sz, sz - sx}};
				for (int[] o : offs) {
					int fx = lastX + o[0], fz = lastZ + o[1];
					if (used.contains(key(fx, fz))) {
						continue;
					}
					int g2 = lie(land, bx, bz, s, fx, fz, gy);
					if (g2 != KEPT) {
						put.add(new Object[] {fx, fz, g2 + 1, leaves});
						used.add(key(fx, fz));
					}
				}
			}
			if (put.isEmpty()) {
				continue;
			}
			// (down once the wave has swept the farthest of it, a ring past)
			double far = 0.0;
			for (Object[] p : put) {
				far = Math.max(far, Math.hypot((double) (int) p[0] + 0.5 - s.cx, (double) (int) p[1] + 0.5 - s.cz));
			}
			float tt = wave.at(far + CvWave.RING + 1.0);
			for (Object[] p : put) {
				tt = Math.max(tt, wave.chunk(s.cx, s.cz, (int) p[0], (int) p[1]));
			}
			Blocks b = due.get(tt + 0.05f);
			for (Object[] p : put) {
				int y = (int) p[2];
				b.run((int) p[0], (int) p[1], y, y, (String) p[3]);
			}
		}
	}

	/** By half: what each side's lining threw out. */
	private static final String[] RUBBLE_N = {
		"minecraft:netherrack", "minecraft:netherrack", "minecraft:blackstone", "minecraft:basalt", "minecraft:magma_block", "minecraft:cobblestone"};
	private static final String[] RUBBLE_P = {
		"minecraft:diorite", "minecraft:andesite", "minecraft:diorite", "minecraft:calcite", "minecraft:raw_gold_block", "minecraft:cobblestone"};
	/** The rubble goes in this many parts (each a stage's job, one stream of `rng` carried from one to the next): two of the stones, two of the leaves and branches. */
	static final int RUBBLE_PARTS = 4;

	/** Each rubble piece lands just after the wave has swept where it lands, the nearer sooner. */
	private static float lands(CvWave wave, double r, double k) {
		return wave.at(r + 2.0 * CvWave.RING) + (float) (0.2 + 0.3 * k);
	}

	/** The rubble: chunks of the ground thrown out, more near it, landing over a few seconds (part `part` of RUBBLE_PARTS). */
	static void rubble(Plan q, CvLand land, CvLandShape s, Set<Long> used, CvWave wave, Rng rng, int part) {
		int bx = q.bx, bz = q.bz;
		Due due = new Due();
		int from = part < 2 ? part * 1100 : 0, to = part < 2 ? (part + 1) * 1100 : 0;
		for (int n = from; n < to; n++) {
			// (in rays out from the crater: all round it near the rim, further out only along them, the longest out to RUBBLE)
			double r = CRATER_R * 1.05 + (CvLandShape.RUBBLE - CRATER_R * 1.05) * Math.pow(rng.next(), 1.5);
			double a = rng.uniform(0.0, TAU);
			double ray = s.ray(a);
			double reach = CRATER_R * 2.0 + (CvLandShape.RUBBLE - CRATER_R * 2.0) * ray;
			if (r > CRATER_R * 1.8 && (r > reach || rng.next() > 0.1 + 0.9 * ray)) {
				continue;
			}
			int x = (int) Math.floor(s.cx + Math.cos(a) * r), z = (int) Math.floor(s.cz + Math.sin(a) * r);
			Land.Column c = land.at(bx, bz, x, z);
			if (c == null) {
				continue;
			}
			if (c.fluid || used.contains(key(x, z)) || land.wetNear(bx, bz, x, z)) {
				continue;
			}
			int top = s.newGround(c, x, z);
			int y;
			if (top != KEPT) {
				y = top + 1;
			} else if (c.top <= c.g + 1 && c.trunk == 0) {
				// (past the flattened land: only where nothing taller than a plant stands)
				y = c.g + 1;
			} else {
				continue;
			}
			String m = s.side(x, z) == 0 ? rng.pick(RUBBLE_N) : rng.pick(RUBBLE_P);
			float t = lands(wave, r, rng.next());
			due.get(t).run(x, z, y, y, m);
			used.add(key(x, z));
			// (now and then a bigger chunk: two side by side)
			if (rng.next() < 0.25 && r < 140.0) {
				int x2 = x + rng.integer(-1, 1);
				int z2 = z + rng.integer(-1, 1);
				if (!used.contains(key(x2, z2))) {
					Land.Column c2 = land.at(bx, bz, x2, z2);
					if (c2 != null && !c2.fluid) {
						int t2 = s.newGround(c2, x2, z2);
						if (t2 != KEPT && t2 + 1 == y) {
							due.get(t).run(x2, z2, y, y, m);
							used.add(key(x2, z2));
						}
					}
				}
			}
		}
		// leaves and broken branches strewn over the outer land and the band, of the wood that grows here
		int wood = land.commonWood();
		if (land.woods[wood] > 0 && part >= 2) {
			for (int n = (part - 2) * 600; n < (part - 1) * 600; n++) {
				double r = CRATER_R * 1.45 + (FLAT * 1.1 + CvLandShape.BAND - CRATER_R * 1.45) * Math.pow(rng.next(), 0.8);
				double a = rng.uniform(0.0, TAU);
				int x = (int) Math.floor(s.cx + Math.cos(a) * r), z = (int) Math.floor(s.cz + Math.sin(a) * r);
				Land.Column c = land.at(bx, bz, x, z);
				if (c == null) {
					continue;
				}
				if (c.fluid || used.contains(key(x, z)) || land.wetNear(bx, bz, x, z)) {
					continue;
				}
				int top = s.newGround(c, x, z);
				int y;
				if (top != KEPT && top == c.g) {
					y = top + 1;
				} else if (top == KEPT && c.top <= c.g + 1 && c.trunk == 0) {
					y = c.g + 1;
				} else {
					continue;
				}
				String m = n % 6 == 0 ? (rng.next() < 0.5 ? Land.LOG_X[wood] : Land.LOG_Z[wood]) : Land.LEAVES[wood];
				due.get(lands(wave, r, rng.next())).run(x, z, y, y, m);
				used.add(key(x, z));
			}
		}
		due.push(q);
	}

	/** The basalt rises over this many steps, each this long apart, in the aftermath and before the blast. */
	static final int RISE_STEPS = 7;
	static final float PRE_STEP = 0.4f;
	/** The Nether's basalt the aftermath leaves round its half of the crater: this many clusters on the land past the rim. */
	static final int AFTER_PILLARS = 11;

	/**
	 * The basalt the Nether leaves round its half of the crater: AFTER_PILLARS clusters on the land past the rim, taller nearer it, each
	 * rising out of the ground over RISE_STEPS steps once the blast's wave has swept it and the aftermath has begun (on the ground the
	 * blast left: its rim's heap, the flattened land).
	 */
	static void afterPillars(Plan q, CvLand land, CvLandShape s, Set<Long> used, CvWave wave) {
		int bx = q.bx, bz = q.bz;
		Due due = new Due();
		for (int k = 0; k < AFTER_PILLARS; k++) {
			double a = s.seam + 0.25 + (Math.PI - 0.5) * ((double) k + 0.15 + 0.7 * mh(k, s.seed, 0x61)) / (double) AFTER_PILLARS;
			double r = CRATER_R * (1.1 + 0.85 * Math.pow(mh(k, s.seed, 0x62), 0.8));
			double pr = 1.6 + 1.8 * mh(k, s.seed, 0x63);
			double tall = Math.max((9.0 + 15.0 * (1.0 - (r / CRATER_R - 1.1) / 0.85) * (0.6 + 0.4 * mh(k, s.seed, 0x64))), 6.0);
			double px = s.cx + Math.cos(a) * r, pz = s.cz + Math.sin(a) * r;
			int n = (int) Math.ceil(pr) + 1;
			List<int[]> cols = new ArrayList<>();
			for (int oz = -n; oz <= n; oz++) {
				for (int ox = -n; ox <= n; ox++) {
					int x = (int) Math.floor(px) + ox, z = (int) Math.floor(pz) + oz;
					double d = Math.hypot((double) x + 0.5 - px, (double) z + 0.5 - pz);
					if (d >= pr) {
						continue;
					}
					Land.Column c = land.at(bx, bz, x, z);
					if (c == null) {
						continue;
					}
					if (c.fluid || land.wetNear(bx, bz, x, z) || s.side(x, z) != 0) {
						continue;
					}
					int g;
					int ng = s.newGround(c, x, z);
					if (ng != KEPT) {
						g = ng;
					} else if (c.top <= c.g + 1) {
						g = c.g;
					} else {
						continue;
					}
					double jag = mh(x * 92_821 ^ z * 68_917, s.seed, 0x65);
					int hh = (int) Math.max(RustMath.round(tall * (1.0 - 0.4 * d / pr) * (0.8 + 0.4 * jag)), 2.0);
					cols.add(new int[] {x, z, g, hh});
				}
			}
			if (cols.isEmpty()) {
				continue;
			}
			// (after the wave and its tidying have been through every chunk it stands in)
			float t0 = CvGeo.CLOSE + 4.0f * (float) mh(k, s.seed, 0x66);
			for (int[] c : cols) {
				t0 = Math.max(t0, wave.chunk(s.cx, s.cz, c[0], c[1]));
			}
			t0 += 0.3f;
			for (int[] c : cols) {
				int x = c[0], z = c[1], g = c[2], hh = c[3];
				used.add(key(x, z));
				int last = 0;
				for (int st = 1; st <= RISE_STEPS; st++) {
					int y = hh * st / RISE_STEPS;
					if (y > last) {
						due.get(t0 + PRE_STEP * (float) (st - 1)).run(x, z, g + 1 + last, g + y, "minecraft:basalt");
						last = y;
					}
				}
			}
		}
		due.push(q);
	}

	/**
	 * Real blocks thrown out of the crater as it is blasted open: the ground that was there (grass and dirt off its top, the stone and
	 * tuff under it, now and then a log of the wood growing round it), flung outward and up over the first second and a half, at all
	 * speeds, so some come down by the rim and some arc far out over the flattened land. Some land as blocks, the rest break up where they
	 * land (CancelDrop); none drops an item.
	 */
	static void thrown(Plan q, CvLand land, CvLandShape s, long part) {
		int bx = q.bx, bz = q.bz;
		Rng rng = new Rng((s.seed & 0xFFFFFFFFL) ^ 0x7410L ^ (part << 20));
		int w = land.commonWood();
		int wood = land.woods[w] > 0 ? w : -1;
		int n = 0;
		for (int tries = 0; tries < THROWN * 3 / 2; tries++) {
			if (n >= THROWN / 2) {
				break;
			}
			// (from anywhere in the crater, more from its middle)
			double r = 4.0 + (CRATER_R * 0.85 - 4.0) * Math.sqrt(rng.next());
			double a = rng.uniform(0.0, TAU);
			double x = s.cx + Math.cos(a) * r, z = s.cz + Math.sin(a) * r;
			int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
			Land.Column c = land.at(bx, bz, ix, iz);
			if (c == null || c.fluid || land.wetNear(bx, bz, ix, iz)) {
				continue;
			}
			double deep = rng.next();
			boolean nether = s.side(ix, iz) == 0;
			String blk;
			if (deep < 0.08 && wood >= 0) {
				blk = Land.LOG_Y[wood];
			} else if (c.ground == 1 && deep < 0.3) {
				blk = "minecraft:grass_block";
			} else if ((c.ground == 1 || c.ground == 2) && deep < 0.5) {
				blk = "minecraft:dirt";
			} else if (deep < 0.75) {
				blk = nether ? "minecraft:netherrack" : "minecraft:calcite";
			} else if (deep < 0.85) {
				blk = nether ? "minecraft:blackstone" : "minecraft:diorite";
			} else if (deep < 0.92) {
				blk = "minecraft:stone";
			} else {
				blk = nether ? "minecraft:magma_block" : "minecraft:raw_gold_block";
			}
			// (outward from the middle (straight up near it, leaning out further off), at speeds from a lob that lands by the rim to a
			// hard throw that comes down a hundred blocks off; blocks a tick)
			double ang = r > 1.0 ? a : rng.uniform(0.0, TAU);
			double h = 0.3 + 1.6 * Math.pow(rng.next(), 1.3);
			double vy = 2.0 + 2.6 * rng.next();
			double vx = Math.cos(ang) * h, vz = Math.sin(ang) * h;
			double y = (double) c.g + 1.2 + 2.5 * rng.next();
			// (as it strikes, with the shock and the carve)
			float t = CvLandShape.HIT + 0.1f + (float) (r / 343.0) + 1.25f * (float) Math.pow(rng.next(), 1.3);
			String keep = rng.next() < 0.45 ? "" : ",CancelDrop:1b";
			q.at(t, "summon minecraft:falling_block " + fmt(x, 2) + " " + fmt(y, 2) + " " + fmt(z, 2) + " {BlockState:"
					+ Plan.fallingState(blk) + ",Time:1,DropItem:0b" + keep + ",Motion:[" + fmt(vx, 3) + "d," + fmt(vy, 3) + "d," + fmt(vz, 3)
					+ "d]}");
			n++;
		}
	}
}
