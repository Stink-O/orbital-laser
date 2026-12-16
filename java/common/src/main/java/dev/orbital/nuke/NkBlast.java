package dev.orbital.nuke;

import static dev.orbital.nuke.NkLandShape.KEPT;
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

/** The stages that work out the blast's edits: the crater and the flattened land, what hangs round them, the felled trees, the rubble, the thrown blocks (nuke.rs). */
final class NkBlast {
	private NkBlast() {}

	private static final double TAU = NkLandShape.TAU;
	private static final int READ = NkLand.READ;
	private static final double FLAT = NkLandShape.FLAT, CRATER_R = NkLandShape.CRATER_R;
	/** Real blocks thrown out of the crater as it bursts (nuke.rs's NK_THROWN). */
	static final int THROWN = 160;

	/** The blast's edits to column (x, z): the crater dug, its rim heaped, the land flattened and charred, the crowns stripped. `grid`/`gi`: where to note it was cleared through (gi < 0: nowhere). */
	static void blastCol(Blocks b, NkLand land, NkLandShape s, int bx, int bz, int x, int z, boolean[] grid, int gi) {
		Land.Column c = land.at(bx, bz, x, z);
		if (c == null) {
			return;
		}
		double[] t = s.at(x, z);
		double r = t[0], ang = t[1], u = t[2];
		if (r > (double) READ || (c.lava && !Land.FLUID_COLS)) {
			return;
		}
		boolean wet = land.wetNear(bx, bz, x, z);
		int ng = s.newGroundAt(c, x, z, r, ang, u);
		// (port: a lava pool the crater cuts into is dug with it, its lava under the floor sealed, rather than left standing in the pit
		// as a pillar of the land it lay on; anywhere else it is left as the Rust leaves it: Land.FLUID_COLS)
		if (c.lava && !(ng != KEPT && ng < c.g)) {
			return;
		}
		if (gi >= 0) {
			grid[gi] = !c.fluid && ng != KEPT;
		}
		if (ng != KEPT && ng < c.g) {
			int top = ng;
			// the crater: dug, everything over it gone, its new face scorched (two deep near the middle), the water and lava in the
			// ground it bares sealed (water it cuts into goes like any other block: what is left of it flows in, as round a TNT blast)
			b.run(x, z, top + 1, Math.max(c.top, c.g), "minecraft:air");
			// (the lava in the ground it bares sealed: lava pouring in would burn everything)
			int lo = NkLandShape.sealLo(land, bx, bz, x, z, top, r, ang, u);
			b.put(x, z, lo, top - 1, "minecraft:stone", "minecraft:lava", false);
			int d = u < 0.75 ? 1 : 0;
			for (int y = top - d; y <= top; y++) {
				b.run(x, z, y, y, NkLandShape.scorched(x, y, z, u, s.seed));
			}
		} else if (ng != KEPT && ng > c.g && !wet && !c.fluid) {
			int top = ng;
			// the rim: earth heaped on it, what stood there swept off (none heaped in or by the water); right by the crater's
			// edge, what its wall bares sealed
			for (int y = c.g + 1; y <= top; y++) {
				b.run(x, z, y, y, NkLandShape.ejecta(x, y, z, s.seed));
			}
			if (c.top > top) {
				b.run(x, z, top + 1, c.top, "minecraft:air");
			}
			if (u < 1.08) {
				int lo = NkLandShape.sealLo(land, bx, bz, x, z, c.g, r, ang, u);
				if (lo < c.g - 3) {
					b.put(x, z, lo, c.g, "minecraft:stone", "minecraft:lava", false);
				}
			}
		} else if (c.fluid) {
			// (left alone)
		} else if (ng != KEPT) {
			// flattened: everything standing on the land swept off (a felled tree's stump left), the grass charred
			int stump = c.trunk > 0 ? 1 + (int) (mh(x * 31 + z * 17, s.seed, 0x81) * 2.0) : 0;
			if (c.top > c.g + stump) {
				b.run(x, z, c.g + 1 + stump, c.top, "minecraft:air");
			}
			if (c.ground == 1) {
				String m = NkLandShape.charred(x, z, r, ang, s.seed);
				if (m != null) {
					b.put(x, z, c.g, c.g, m, "minecraft:grass_block", false);
				}
			}
		} else {
			if (c.ground == 1) {
				String m = NkLandShape.charred(x, z, r, ang, s.seed);
				if (m != null) {
					b.put(x, z, c.g, c.g, m, "minecraft:grass_block", false);
				}
			}
			// in the band past it: the crowns stripped, in patches, wholly near it and their tops further out
			double p;
			if (c.leaves != Land.NO_LEAVES && (p = s.bandRa(r, ang)) >= 0.0
					&& vnoise((double) x, (double) z, 5.0, s.seed ^ 0x93) < 0.25 + 0.75 * p) {
				int keep = (int) Math.floor((double) (c.top - c.g) * (1.0 - Math.min(0.35 + 0.8 * p, 1.0)));
				b.put(x, z, c.g + 1 + keep, c.top, "minecraft:air", Land.LEAF_NAMES[c.leaves], false);
			}
		}
	}

	/**
	 * One part of a ring of the blast: its edits as the wave reaches it, what they leave hanging tidied the tick after, and the
	 * trees standing in it felled (lying out over the land past it, once the wave has swept that too). Returns how much more than
	 * its estimate it cost (1 for land of the usual height: tall forest is dearer).
	 */
	static double blastPart(Plan q, NkLand land, NkLandShape s, Set<Long> used, byte[] cache, NkWave wave, Sector sec) {
		int bx = q.bx, bz = q.bz;
		Wave.Cells cs = sec.cells(s.cx, s.cz);
		int x0 = cs.x0(), z0 = cs.z0(), x1 = cs.x1(), z1 = cs.z1();
		int[] xz = cs.xz();
		int n = cs.count();
		float t = sec.when(wave);
		Blocks b = new Blocks();
		// (what each column was made, for the tidying: cleared through or left)
		int gw = x1 - x0 + 1;
		boolean[] grid = new boolean[gw * (z1 - z0 + 1)];
		for (int i = 0; i < n; i++) {
			int x = xz[2 * i], z = xz[2 * i + 1];
			int gi = (z - z0) * gw + (x - x0);
			blastCol(b, land, s, bx, bz, x, z, grid, gi >= 0 && gi < grid.length ? gi : -1);
		}
		// (each chunk's edits on the tick the wave has swept all of it: its sections redrawn once)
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
					} else if (c.fluid) {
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
			if (c != null && !c.fluid) {
				tall += Math.max(c.top - c.g, 0);
			}
		}
		return 1.0 + (double) tall / (double) Math.max(n, 1) / 35.0;
	}

	/** A column a log may lie on: flattened, not the crater or its rim, dry, its ground near the last one's (KEPT: none). */
	private static int lie(NkLand land, int bx, int bz, NkLandShape s, int x, int z, int gy) {
		Land.Column c = land.at(bx, bz, x, z);
		if (c == null) {
			return KEPT;
		}
		double[] t = s.at(x, z);
		double r = t[0], a = t[1], u = t[2];
		if (c.fluid || u < NkLandShape.RIM || Math.abs(c.g - gy) > 1 || land.wetNear(bx, bz, x, z)) {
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
	static void fell(Due due, NkLand land, NkLandShape s, Set<Long> used, NkWave wave, int bx, int bz, int[] cells) {
		for (int ci = 0; ci < cells.length / 2; ci++) {
			int x = cells[2 * ci], z = cells[2 * ci + 1];
			Land.Column c = land.at(bx, bz, x, z);
			if (c == null || c.trunk < 3 || c.fluid) {
				continue;
			}
			double[] t = s.at(x, z);
			double r = t[0], a = t[1], u = t[2];
			if (u < NkLandShape.RIM || (r > s.flat(a) - 1.0 && !s.knocked(c, x, z))) {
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
			float tt = wave.at(far + NkWave.RING + 1.0);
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

	private static final String[] RUBBLE = {
		"minecraft:cobblestone", "minecraft:cobblestone", "minecraft:stone", "minecraft:coarse_dirt", "minecraft:dirt",
		"minecraft:cobbled_deepslate", "minecraft:tuff", "minecraft:andesite", "minecraft:mossy_cobblestone"};

	/** Each rubble piece lands just after the wave has swept where it lands, the nearer sooner. */
	private static float lands(NkWave wave, double r, double k) {
		return wave.at(r + 2.0 * NkWave.RING) + (float) (0.2 + 0.3 * k);
	}

	/** The rubble: chunks of the ground thrown out, more near it, landing over a few seconds. */
	static void rubble(Plan q, NkLand land, NkLandShape s, Set<Long> used, NkWave wave) {
		int bx = q.bx, bz = q.bz;
		Rng rng = new Rng((s.seed & 0xFFFFFFFFL) ^ 0x7e57L);
		Due due = new Due();
		for (int n = 0; n < 1200; n++) {
			double r = CRATER_R * 1.05 + (NkLandShape.RUBBLE - CRATER_R * 1.05) * Math.pow(rng.next(), 1.7);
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
			if (top != KEPT) {
				y = top + 1;
			} else if (c.top <= c.g + 1 && c.trunk == 0) {
				// (past the flattened land: only where nothing taller than a plant stands)
				y = c.g + 1;
			} else {
				continue;
			}
			String m = rng.pick(RUBBLE);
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
		if (land.woods[wood] > 0) {
			for (int n = 0; n < 1200; n++) {
				double r = CRATER_R * 1.45 + (FLAT * 1.1 + NkLandShape.BAND - CRATER_R * 1.45) * Math.pow(rng.next(), 0.8);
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

	/**
	 * Real blocks thrown out of the crater as it is blasted open: the ground that was there, flung outward and up over the first
	 * second and a half, at all speeds, so some come down by the rim and some arc far out over the flattened land. Some land as
	 * blocks, the rest break up where they land (CancelDrop); none drops an item.
	 */
	static void thrown(Plan q, NkLand land, NkLandShape s, NkWave wave, long part) {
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
			double r = CRATER_R * 0.85 * Math.sqrt(rng.next());
			double a = rng.uniform(0.0, TAU);
			double x = s.cx + Math.cos(a) * r, z = s.cz + Math.sin(a) * r;
			int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
			Land.Column c = land.at(bx, bz, ix, iz);
			if (c == null || c.fluid || land.wetNear(bx, bz, ix, iz)) {
				continue;
			}
			double deep = rng.next();
			String blk;
			if (deep < 0.08 && wood >= 0) {
				blk = Land.LOG_Y[wood];
			} else if (c.ground == 1 && deep < 0.4) {
				blk = "minecraft:grass_block";
			} else if ((c.ground == 1 || c.ground == 2) && deep < 0.62) {
				blk = "minecraft:dirt";
			} else if (deep < 0.72) {
				blk = "minecraft:coarse_dirt";
			} else if (deep < 0.82) {
				blk = "minecraft:cobblestone";
			} else if (deep < 0.9) {
				blk = "minecraft:stone";
			} else if (deep < 0.96) {
				blk = "minecraft:tuff";
			} else {
				blk = "minecraft:cobbled_deepslate";
			}
			// (outward from the middle (straight up near it, leaning out further off), at speeds from a lob that lands by the rim to a
			// hard throw that comes down a hundred blocks off; blocks a tick)
			double ang = r > 1.0 ? a : rng.uniform(0.0, TAU);
			double h = 0.6 + 3.2 * Math.pow(rng.next(), 1.4);
			double vy = 1.0 + 1.8 * rng.next();
			double vx = Math.cos(ang) * h, vz = Math.sin(ang) * h;
			double y = (double) c.g + 1.2 + 2.5 * rng.next();
			// (as the wave digs the crater out there, the middle's first, a few at a time over the next second)
			float t = wave.at(r) + 0.05f + 1.2f * (float) Math.pow(rng.next(), 1.3);
			String keep = rng.next() < 0.45 ? "" : ",CancelDrop:1b";
			q.at(t, "summon minecraft:falling_block " + fmt(x, 2) + " " + fmt(y, 2) + " " + fmt(z, 2) + " {BlockState:"
					+ Plan.fallingState(blk) + ",Time:1,DropItem:0b" + keep + ",Motion:[" + fmt(vx, 3) + "d," + fmt(vy, 3) + "d," + fmt(vz, 3)
					+ "d]}");
			n++;
		}
	}
}
