package dev.orbital.sixstars;

import static dev.orbital.sixstars.SsShape.KEPT;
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

/**
 * The stages that work out the blast's edits (sixstars.rs's `ss_blast_col`, `ss_blast_part`, `ss_fell`, `ss_rubble`, `ss_thrown`): the
 * star-shaped crater dug and lined, lava in its cracks, fires in its trenches, the points' wrecks, the rim, the black band, the
 * charred and flattened land, the felled trees, the rubble, the thrown blocks.
 */
final class SsBlast {
	private SsBlast() {}

	private static final double TAU = SsShape.TAU;
	private static final int READ = SsLand.READ;
	private static final double FLAT = SsShape.FLAT, TIP = SsShape.TIP;
	/** Real blocks thrown out of the crater as it strikes (SS_THROWN). */
	static final int THROWN = 200;

	private static final int[][] FAR_WET = {{4, 0}, {-4, 0}, {0, 4}, {0, -4}, {6, 0}, {-6, 0}, {0, 6}, {0, -6}, {4, 4}, {-4, 4}, {4, -4}, {-4, -4}};
	private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

	/** The blast's edits to column (x, z): dug into `cv` (the carve's), the rest into `b` (the lining's). */
	static void blastCol(Blocks b, Blocks cv, SsLand land, SsShape s, int bx, int bz, int x, int z, boolean[] grid, int gi) {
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
			// the crater: dug out first (air over its floor, the lava it bares sealed), then lined black
			cv.run(x, z, top + 1, Math.max(c.top, c.g), "minecraft:air");
			int lo = s.sealLo(land, bx, bz, x, z, top);
			cv.put(x, z, lo, top - 1, "minecraft:stone", "minecraft:lava", false);
			int d = u < 0.7 ? 1 : 0;
			for (int y = top - d; y <= top; y++) {
				b.run(x, z, y, y, SsShape.scorched(x, y, z, u, s.seed));
			}
			// (lava in its cracks, only where it lies no higher than the floor round it and no water is near; magma where it would run)
			if (u < 0.88 && SsShape.crack(x, z, s.seed)) {
				boolean farWet = false;
				for (int[] dd : FAR_WET) {
					Land.Column n = land.at(bx, bz, x + dd[0], z + dd[1]);
					if (n != null && n.fluid) {
						farWet = true;
						break;
					}
				}
				boolean safe = !wet && !farWet;
				if (safe) {
					for (int[] dd : SIDES) {
						int f = s.floorOf(land, bx, bz, x + dd[0], z + dd[1]);
						if (f == KEPT || f < top) {
							safe = false;
							break;
						}
					}
				}
				b.run(x, z, top, top, safe ? "minecraft:lava" : "minecraft:magma_block");
			} else if (r > SsShape.R && u < 0.75 && mh(x * 19_349_663 ^ z * 83_492_791, s.seed, 0x4f) < 0.0035) {
				// (a fire burning in a trench, on netherrack: nothing round it burns)
				b.run(x, z, top, top, "minecraft:netherrack");
				b.run(x, z, top + 1, top + 1, "minecraft:fire");
			}
			// (the point's wreck at its trench's end)
			int h = s.wreck(x, z, r, ang);
			for (int y = top + 1; y <= top + h; y++) {
				b.run(x, z, y, y, SsShape.wreckBlock(x, y, z, s.seed));
			}
		} else if (ng != KEPT && ng > c.g && !wet && !c.fluid) {
			int top = ng;
			// the rim: earth heaped on it, what stood there swept off
			double hk = (double) Math.max(top - c.g, 1);
			for (int y = c.g + 1; y <= top; y++) {
				b.run(x, z, y, y, SsShape.ejecta(x, y, z, (double) (y - c.g) / hk, s.seed));
			}
			if (c.top > top) {
				b.run(x, z, top + 1, c.top, "minecraft:air");
			}
			if (u < 1.06) {
				int lo = s.sealLo(land, bx, bz, x, z, c.g);
				if (lo < c.g - 3) {
					b.put(x, z, lo, c.g, "minecraft:stone", "minecraft:lava", false);
				}
			}
		} else if (c.fluid) {
			// (left alone)
		} else if (ng != KEPT) {
			// flattened: everything standing swept off (a felled tree's stump left), the ground burnt black round the star, charred further out
			int stump = c.trunk > 0 ? 1 + (int) (mh(x * 31 + z * 17, s.seed, 0x81) * 2.0) : 0;
			if (c.top > c.g + stump) {
				b.run(x, z, c.g + 1 + stump, c.top, "minecraft:air");
			}
			String m = SsShape.burnt(x, z, u, s.seed);
			if (m != null) {
				if (stump == 0) {
					b.run(x, z, c.g, c.g, m);
				}
			} else if (c.ground == 1) {
				String ch = s.charred(x, z, r, ang, s.seed);
				if (ch != null) {
					b.put(x, z, c.g, c.g, ch, "minecraft:grass_block", false);
				}
			}
		} else {
			if (c.ground == 1) {
				String ch = s.charred(x, z, r, ang, s.seed);
				if (ch != null) {
					b.put(x, z, c.g, c.g, ch, "minecraft:grass_block", false);
				}
			}
			double p;
			if (c.leaves != Land.NO_LEAVES && (p = s.bandRa(r, ang)) >= 0.0
					&& vnoise((double) x, (double) z, 5.0, s.seed ^ 0x93) < 0.25 + 0.75 * p) {
				int keep = (int) Math.floor((double) (c.top - c.g) * (1.0 - Math.min(0.35 + 0.8 * p, 1.0)));
				b.put(x, z, c.g + 1 + keep, c.top, "minecraft:air", Land.LEAF_NAMES[c.leaves], false);
			}
		}
	}

	/** One part of a ring of the blast: its edits as the waves reach it, what they leave hanging tidied, the trees in it felled. */
	static double blastPart(Plan q, SsLand land, SsShape s, Set<Long> used, byte[] cache, SsWave wave, Sector sec) {
		int bx = q.bx, bz = q.bz;
		Wave.Cells cs = sec.cells(s.cx, s.cz);
		int x0 = cs.x0(), z0 = cs.z0(), x1 = cs.x1(), z1 = cs.z1();
		int[] xz = cs.xz();
		int n = cs.count();
		float t = sec.when(wave);
		Blocks b = new Blocks(), cv = new Blocks();
		int gw = x1 - x0 + 1;
		boolean[] grid = new boolean[gw * (z1 - z0 + 1)];
		for (int i = 0; i < n; i++) {
			int x = xz[2 * i], z = xz[2 * i + 1];
			int gi = (z - z0) * gw + (x - x0);
			blastCol(b, cv, land, s, bx, bz, x, z, grid, gi >= 0 && gi < grid.length ? gi : -1);
		}
		for (Blocks.Timed e : cv.splitBy((x, z) -> wave.carveChunk(s.cx, s.cz, x, z))) {
			q.act(e.t(), new Plan.Edit(e.blocks()));
		}
		dev.orbital.Blocks.When when = (x, z) -> Math.max(wave.chunk(s.cx, s.cz, x, z), t);
		for (Blocks.Timed e : b.splitBy(when)) {
			q.act(e.t(), new Plan.Edit(e.blocks()));
		}
		boolean inner = sec.r1() + (double) Tidy.BORDER + 1.0 < 0.86 * FLAT;
		boolean need = !inner || Hanging.anyUncleared(grid, gw, x0, z0, s.cx, s.cz, sec)
				|| Hanging.anyOpen(land, bx, bz, x0, z0, x1, z1, Tidy.BORDER);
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
					if (c == null || c.fluid) {
						cleared = false;
					} else if (dx * dx + dz * dz < (0.86 * FLAT) * (0.86 * FLAT)) {
						cleared = true;
					} else if (dx * dx + dz * dz > (1.14 * FLAT) * (1.14 * FLAT) && c.trunk < 3) {
						cleared = false;
					} else {
						cleared = s.newGround(c, x, z) != KEPT;
					}
					cache[ix] = (byte) (cleared ? 3 : 4);
				}
				return cache[ix] == 1 || cache[ix] == 3 ? Tidy.Col.CLEARED : Tidy.Col.KEPT;
			});
		}
		Hanging.cutToRead(tb, land, bx, bz, cache);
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

	/** A column a log may lie on: flattened, past the black band, dry, its ground near the last one's (KEPT: none). */
	private static int lie(SsLand land, int bx, int bz, SsShape s, int x, int z, int gy) {
		Land.Column c = land.at(bx, bz, x, z);
		if (c == null) {
			return KEPT;
		}
		double[] t = s.at(x, z);
		double r = t[0], a = t[1], u = t[2];
		if (c.fluid || u < SsShape.BURN || Math.abs(c.g - gy) > 1 || land.wetNear(bx, bz, x, z)) {
			return KEPT;
		}
		if (r > s.flat(a) - 1.0 && (s.band(x, z) < 0.0 || c.trunk > 0 || c.top > c.g + 1)) {
			return KEPT;
		}
		return c.g;
	}

	/** The trees standing on `cells` felled, lying on the land pointing away from the blast (rod.rs's rd_fell). */
	static void fell(Due due, SsLand land, SsShape s, Set<Long> used, SsWave wave, int bx, int bz, int[] cells) {
		for (int ci = 0; ci < cells.length / 2; ci++) {
			int x = cells[2 * ci], z = cells[2 * ci + 1];
			Land.Column c = land.at(bx, bz, x, z);
			if (c == null || c.trunk < 3 || c.fluid) {
				continue;
			}
			double[] t = s.at(x, z);
			double r = t[0], a = t[1], u = t[2];
			if (u < SsShape.BURN || (r > s.flat(a) - 1.0 && !s.knocked(c, x, z))) {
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
			List<Object[]> put = new ArrayList<>();
			for (int k = 1; k <= want; k++) {
				int lx = x + sx * k, lz = z + sz * k;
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
			if (any && r > 150.0 && c.leaves != Land.NO_LEAVES) {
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
			double far = 0.0;
			for (Object[] p : put) {
				far = Math.max(far, Math.hypot((double) (int) p[0] + 0.5 - s.cx, (double) (int) p[1] + 0.5 - s.cz));
			}
			float tt = wave.at(far + SsWave.RING + 1.0);
			for (Object[] p : put) {
				tt = Math.max(tt, wave.chunk(s.cx, s.cz, (int) p[0], (int) p[1]));
			}
			Blocks bl = due.get(tt + 0.05f);
			for (Object[] p : put) {
				int y = (int) p[2];
				bl.run((int) p[0], (int) p[1], y, y, (String) p[3]);
			}
		}
	}

	/** Blackened earth and white pieces of the star. */
	private static final String[] RUBBLE = {
		"minecraft:blackstone", "minecraft:blackstone", "minecraft:basalt", "minecraft:coal_block", "minecraft:cobblestone",
		"minecraft:cobbled_deepslate", "minecraft:coarse_dirt", "minecraft:tuff", "minecraft:calcite", "minecraft:quartz_block",
		"minecraft:white_concrete", "minecraft:magma_block"};

	private static float lands(SsWave wave, double r, double k) {
		return wave.at(r + 2.0 * SsWave.RING) + (float) (0.2 + 0.3 * k);
	}

	/** The rubble: blackened earth and white pieces of the star thrown out, more near it, in rays, landing just after the wave. */
	static void rubble(Plan q, SsLand land, SsShape s, Set<Long> used, SsWave wave) {
		int bx = q.bx, bz = q.bz;
		Rng rng = new Rng((s.seed & 0xFFFFFFFFL) ^ 0x7e57L);
		Due due = new Due();
		for (int it = 0; it < 2200; it++) {
			double r = TIP * 0.6 + (SsShape.RUBBLE - TIP * 0.6) * Math.pow(rng.next(), 1.3);
			double a = rng.uniform(0.0, TAU);
			double ray = s.ray(a);
			double reach = TIP + (SsShape.RUBBLE - TIP) * ray;
			int x = (int) Math.floor(s.cx + Math.cos(a) * r), z = (int) Math.floor(s.cz + Math.sin(a) * r);
			Land.Column c = land.at(bx, bz, x, z);
			if (c == null) {
				continue;
			}
			double u = s.at(x, z)[2];
			if (u < SsShape.RIM || (r > TIP * 1.1 && (r > reach || rng.next() > 0.12 + 0.88 * ray))) {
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
				y = c.g + 1;
			} else {
				continue;
			}
			String m = rng.pick(RUBBLE);
			float t = lands(wave, r, rng.next());
			due.get(t).run(x, z, y, y, m);
			used.add(key(x, z));
			if (rng.next() < 0.25 && r < 200.0) {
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
		int wood = land.commonWood();
		if (land.woods[wood] > 0) {
			for (int n = 0; n < 1200; n++) {
				double r = TIP * 1.1 + (FLAT * 1.1 + SsShape.BAND - TIP * 1.1) * Math.pow(rng.next(), 0.8);
				double a = rng.uniform(0.0, TAU);
				int x = (int) Math.floor(s.cx + Math.cos(a) * r), z = (int) Math.floor(s.cz + Math.sin(a) * r);
				Land.Column c = land.at(bx, bz, x, z);
				if (c == null) {
					continue;
				}
				if (c.fluid || used.contains(key(x, z)) || land.wetNear(bx, bz, x, z)) {
					continue;
				}
				if (s.at(x, z)[2] < SsShape.BURN) {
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

	/** Real blocks thrown out of the crater as it strikes: the ground that was there and white pieces of the star. */
	static void thrown(Plan q, SsLand land, SsShape s, long part) {
		int bx = q.bx, bz = q.bz;
		Rng rng = new Rng((s.seed & 0xFFFFFFFFL) ^ 0x7410L ^ (part << 20));
		int w = land.commonWood();
		int wood = land.woods[w] > 0 ? w : -1;
		int n = 0;
		for (int tries = 0; tries < THROWN * 3 / 2; tries++) {
			if (n >= THROWN / 2) {
				break;
			}
			double r = 4.0 + (SsShape.IN * 0.9 - 4.0) * Math.sqrt(rng.next());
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
			} else if (c.ground == 1 && deep < 0.3) {
				blk = "minecraft:grass_block";
			} else if ((c.ground == 1 || c.ground == 2) && deep < 0.5) {
				blk = "minecraft:dirt";
			} else if (deep < 0.6) {
				blk = "minecraft:coarse_dirt";
			} else if (deep < 0.7) {
				blk = "minecraft:calcite";
			} else if (deep < 0.78) {
				blk = "minecraft:white_concrete";
			} else if (deep < 0.86) {
				blk = "minecraft:blackstone";
			} else if (deep < 0.93) {
				blk = "minecraft:stone";
			} else if (deep < 0.97) {
				blk = "minecraft:magma_block";
			} else {
				blk = "minecraft:cobblestone";
			}
			double ang = r > 1.0 ? a : rng.uniform(0.0, TAU);
			double h = 0.6 + 2.0 * Math.pow(rng.next(), 1.2);
			double vy = 1.6 + 2.4 * rng.next();
			double vx = Math.cos(ang) * h, vz = Math.sin(ang) * h;
			double y = (double) c.g + 2.0 + 3.0 * rng.next();
			float t = SsShape.HIT + 0.1f + (float) (r / 343.0) + 1.25f * (float) Math.pow(rng.next(), 1.3);
			String keep = rng.next() < 0.45 ? "" : ",CancelDrop:1b";
			q.at(t, "summon minecraft:falling_block " + fmt(x, 2) + " " + fmt(y, 2) + " " + fmt(z, 2) + " {BlockState:"
					+ Plan.fallingState(blk) + ",Time:1,DropItem:0b" + keep + ",Motion:[" + fmt(vx, 3) + "d," + fmt(vy, 3) + "d," + fmt(vz, 3)
					+ "d]}");
			n++;
		}
	}
}
