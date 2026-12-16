package dev.orbital.payload;

import static dev.orbital.payload.PlShape.KEPT;
import static dev.orbital.util.RustMath.fmt;
import static dev.orbital.util.RustMath.key;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.Rng;
import java.util.Set;
import dev.orbital.util.RustMath;
import dev.orbital.Tidy;

/** The stages that work out the blast's edits: the crater and the flattened land, what hangs round them, the felled trees, the rubble, the thrown blocks. */
final class PlBlast {
	private PlBlast() {}

	private static final double TAU = PlShape.TAU;
	private static final int READ = PlLand.READ, GW = PlLand.GW;
	private static final float PL_HIT = PayloadLand.PL_HIT;
	/** Real blocks thrown out of the crater as it strikes. */
	static final int THROWN = 90;

	/** The crater, the rim's heap, the flattened land and the charred grass, over rows k0..k1 of the land's square. */
	static void blastRows(Plan q, PlLand land, PlShape s, int k0, int k1) {
		int bx = q.bx, bz = q.bz;
		Blocks b = new Blocks();
		for (int k = k0; k < k1; k++) {
			for (int i = 0; i < GW; i++) {
				int x = bx - READ + i, z = bz - READ + k;
				PlLand.Column c = land.at(bx, bz, x, z);
				if (c == null) {
					continue;
				}
				double[] t = s.at(x, z);
				double r = t[0], ang = t[1], u = t[2];
				if (r > READ || (c.lava && !dev.orbital.land.Land.FLUID_COLS)) {
					continue;
				}
				boolean wet = PlShape.wetNear(land, bx, bz, x, z);
				int top = s.newGround(c, x, z);
				// (port: a lava pool the crater cuts into dug with it, its lava under the floor sealed: Land.FLUID_COLS)
				if (c.lava && !(top != KEPT && top < c.g)) {
					continue;
				}
				if (top != KEPT && top < c.g) {
					// the crater: dug, everything over it gone, its new face scorched (two deep near the middle), the lava under it
					// sealed; cut into the water as into the land (what is left of it flows in)
					b.run(x, z, top + 1, Math.max(c.top, c.g), "minecraft:air");
					int lo = PlShape.sealLo(land, bx, bz, x, z, top, r, ang, u);
					b.put(x, z, lo, top - 1, "minecraft:stone", "minecraft:lava", false);
					int d = u < 0.6 ? 1 : 0;
					for (int y = top - d; y <= top; y++) {
						b.run(x, z, y, y, PlShape.scorched(x, y, z, u, s.seed));
					}
				} else if (top != KEPT && top > c.g && !wet && !c.fluid) {
					// the rim: earth heaped on it, what stood there swept off (none heaped in or by the water)
					for (int y = c.g + 1; y <= top; y++) {
						b.run(x, z, y, y, PlShape.ejecta(x, y, z, s.seed));
					}
					if (c.top > top) {
						b.run(x, z, top + 1, c.top, "minecraft:air");
					}
					if (u < 1.1) {
						int lo = PlShape.sealLo(land, bx, bz, x, z, c.g, r, ang, u);
						if (lo < c.g - 3) {
							b.put(x, z, lo, c.g, "minecraft:stone", "minecraft:lava", false);
						}
					}
				} else if (c.fluid) {
					// (left alone)
				} else if (top != KEPT) {
					// flattened: everything standing on the land swept off (a felled tree's stump left), the grass charred
					int stump = c.trunk > 0 ? 1 + (int) (mh(x * 31 + z * 17, s.seed, 0x81) * 2.0) : 0;
					if (c.top > c.g + stump) {
						b.run(x, z, c.g + 1 + stump, c.top, "minecraft:air");
					}
					if (c.ground == 1) {
						String m = PlShape.charred(x, z, r, s.seed);
						if (m != null) {
							b.put(x, z, c.g, c.g, m, "minecraft:grass_block", false);
						}
					}
				} else {
					if (c.ground == 1) {
						String m = PlShape.charred(x, z, r, s.seed);
						if (m != null) {
							b.put(x, z, c.g, c.g, m, "minecraft:grass_block", false);
						}
					}
					// in the band past it: the crowns stripped, in patches, wholly near it and their tops further out
					double p = s.band(x, z);
					if (p >= 0.0 && c.leaves != PlLand.NO_LEAVES && vnoise(x, z, 5.0, s.seed ^ 0x93) < 0.25 + 0.75 * p) {
						int keep = (int) Math.floor((double) (c.top - c.g) * (1.0 - Math.min(0.35 + 0.8 * p, 1.0)));
						b.put(x, z, c.g + 1 + keep, c.top, "minecraft:air", PlLand.LEAF_NAMES[c.leaves], false);
					}
				}
			}
		}
		// (in from the middle out, as the shockwave reaches each column)
		for (Blocks.Timed t : b.splitBy(s::waveAt)) {
			q.blocks(t.t(), t.blocks());
		}
	}

	/** What is left hanging round what changed over rows k0..k1 (leaves of a tree whose trunk went, plants whose ground went). */
	static void tidyRows(Plan q, PlLand land, PlShape s, int k0, int k1) {
		int bx = q.bx, bz = q.bz;
		Blocks t = Tidy.tidy(bx - READ, bz - READ + k0, bx + READ, bz - READ + k1 - 1, 40, -1, (x, z) -> {
			PlLand.Column c = land.at(bx, bz, x, z);
			return c != null && !c.fluid && s.newGround(c, x, z) != KEPT ? Tidy.Col.CLEARED : Tidy.Col.KEPT;
		});
		for (Blocks.Timed e : t.splitBy((x, z) -> s.waveAt(x, z) + 0.15f)) {
			q.blocks(e.t(), e.blocks());
		}
	}

	/** A column a log may lie on: flattened, not the crater or its rim, dry, its ground near the last one's (KEPT: none). */
	private static int lie(PlLand land, int bx, int bz, PlShape s, int x, int z, int gy) {
		PlLand.Column c = land.at(bx, bz, x, z);
		if (c == null) {
			return KEPT;
		}
		double[] t = s.at(x, z);
		double r = t[0], a = t[1], u = t[2];
		if (c.fluid || u < PlShape.RIM || Math.abs(c.g - gy) > 1 || PlShape.wetNear(land, bx, bz, x, z)) {
			return KEPT;
		}
		// (past the flattened land: only on open ground)
		if (r > s.flat(a) - 1.0 && (s.band(x, z) < 0.0 || c.trunk > 0 || c.top > c.g + 1)) {
			return KEPT;
		}
		return c.g;
	}

	/** The trees felled, lying on the land pointing away from the blast (their leaves crushed round their crowns, stripped off near it). */
	static void felled(Plan q, PlLand land, PlShape s, Set<Long> used, int k0, int k1) {
		int bx = q.bx, bz = q.bz;
		Blocks b = new Blocks();
		for (int k = k0; k < k1; k++) {
			for (int i = 0; i < GW; i++) {
				int x = bx - READ + i, z = bz - READ + k;
				PlLand.Column c = land.at(bx, bz, x, z);
				if (c == null || c.trunk < 3 || c.fluid) {
					continue;
				}
				double[] t = s.at(x, z);
				double r = t[0], a = t[1], u = t[2];
				if (u < PlShape.RIM || (r > s.flat(a) - 1.0 && !s.knocked(c, x, z))) {
					continue;
				}
				double dx = Math.cos(a), dz = Math.sin(a);
				int sx, sz;
				String log;
				if (Math.abs(dx) > Math.abs(dz)) {
					sx = RustMath.sign(dx);
					sz = 0;
					log = PlLand.LOG_X[c.wood];
				} else {
					sx = 0;
					sz = RustMath.sign(dz);
					log = PlLand.LOG_Z[c.wood];
				}
				int hk = x * 73_856_093 ^ z * 19_349_663;
				int want = Math.min(Math.max(c.trunk - 1, 2), 4 + (int) (mh(hk, s.seed, 1) * 4.0));
				boolean any = false;
				int lastX = 0, lastZ = 0;
				int gy = c.g;
				for (int n = 1; n <= want; n++) {
					int lx = x + sx * n, lz = z + sz * n;
					if (used.contains(key(lx, lz))) {
						break;
					}
					int g2 = lie(land, bx, bz, s, lx, lz, gy);
					if (g2 == KEPT) {
						break;
					}
					b.run(lx, lz, g2 + 1, g2 + 1, log);
					used.add(key(lx, lz));
					gy = g2;
					any = true;
					lastX = lx;
					lastZ = lz;
				}
				// (the crown crushed round its end, further out where the blast has not stripped it)
				if (any && r > 46.0 && c.leaves != PlLand.NO_LEAVES) {
					String leaves = PlLand.LEAVES[c.leaves];
					int[][] offs = {{sx, sz}, {sz, sx}, {-sz, -sx}, {sx + sz, sz + sx}, {sx - sz, sz - sx}};
					for (int[] o : offs) {
						int fx = lastX + o[0], fz = lastZ + o[1];
						if (used.contains(key(fx, fz))) {
							continue;
						}
						int g2 = lie(land, bx, bz, s, fx, fz, gy);
						if (g2 != KEPT) {
							b.run(fx, fz, g2 + 1, g2 + 1, leaves);
							used.add(key(fx, fz));
						}
					}
				}
			}
		}
		// (each log down once the blast has swept where it lies)
		for (Blocks.Timed e : b.splitBy((x, z) -> s.waveAt(x, z) + 0.3f)) {
			q.blocks(e.t(), e.blocks());
		}
	}

	private static final String[] RUBBLE = {
		"minecraft:cobblestone", "minecraft:cobblestone", "minecraft:stone", "minecraft:coarse_dirt", "minecraft:dirt",
		"minecraft:cobbled_deepslate", "minecraft:tuff", "minecraft:andesite", "minecraft:mossy_cobblestone"};

	/** The wood that grows most here (the last of equals, as Rust's max_by_key), or -1 where no tree stands. */
	private static int commonWood(PlLand land) {
		int[] woods = new int[9];
		for (PlLand.Column c : land.cols) {
			if (c != null && c.trunk > 0) {
				woods[c.wood]++;
			}
		}
		int best = 0;
		for (int i = 0; i < 9; i++) {
			if (woods[i] >= woods[best]) {
				best = i;
			}
		}
		return woods[best] > 0 ? best : -1;
	}

	/** The rubble: chunks of the ground thrown out, more near it, landing over a few seconds. */
	static void rubble(Plan q, PlLand land, PlShape s, Set<Long> used) {
		int bx = q.bx, bz = q.bz;
		Rng rng = new Rng((s.seed & 0xFFFFFFFFL) ^ 0x7e57L);
		Blocks[] waves = new Blocks[4];
		for (int i = 0; i < 4; i++) {
			waves[i] = new Blocks();
		}
		for (int n = 0; n < 220; n++) {
			double r = PlShape.CRATER_R * 1.05 + (PlShape.RUBBLE - PlShape.CRATER_R * 1.05) * Math.pow(rng.next(), 1.7);
			double a = rng.uniform(0.0, TAU);
			int x = (int) Math.floor(s.cx + Math.cos(a) * r), z = (int) Math.floor(s.cz + Math.sin(a) * r);
			PlLand.Column c = land.at(bx, bz, x, z);
			if (c == null) {
				continue;
			}
			if (c.fluid || used.contains(key(x, z)) || PlShape.wetNear(land, bx, bz, x, z)) {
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
			int w = (int) ((r / PlShape.RUBBLE) * 3.99);
			waves[Math.min(w, 3)].run(x, z, y, y, m);
			used.add(key(x, z));
			// (now and then a bigger chunk: two side by side)
			if (rng.next() < 0.25 && r < 60.0) {
				int x2 = x + rng.integer(-1, 1);
				int z2 = z + rng.integer(-1, 1);
				if (!used.contains(key(x2, z2))) {
					PlLand.Column c2 = land.at(bx, bz, x2, z2);
					if (c2 != null && !c2.fluid) {
						int t2 = s.newGround(c2, x2, z2);
						if (t2 != KEPT && t2 + 1 == y) {
							waves[Math.min(w, 3)].run(x2, z2, y, y, m);
							used.add(key(x2, z2));
						}
					}
				}
			}
		}
		// leaves and broken branches strewn over the outer land and the band, of the wood that grows here
		int wood = commonWood(land);
		if (wood >= 0) {
			for (int n = 0; n < 300; n++) {
				double r = 45.0 + (PlShape.FLAT * 1.1 + PlShape.BAND - 45.0) * Math.pow(rng.next(), 0.8);
				double a = rng.uniform(0.0, TAU);
				int x = (int) Math.floor(s.cx + Math.cos(a) * r), z = (int) Math.floor(s.cz + Math.sin(a) * r);
				PlLand.Column c = land.at(bx, bz, x, z);
				if (c == null) {
					continue;
				}
				if (c.fluid || used.contains(key(x, z)) || PlShape.wetNear(land, bx, bz, x, z)) {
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
				String m = n % 6 == 0 ? (rng.next() < 0.5 ? PlLand.LOG_X[wood] : PlLand.LOG_Z[wood]) : PlLand.LEAVES[wood];
				waves[3].run(x, z, y, y, m);
				used.add(key(x, z));
			}
		}
		for (int i = 0; i < 4; i++) {
			q.blocks(PL_HIT + 1.6f + 1.1f * i, waves[i]);
		}
	}

	/**
	 * Real blocks thrown out of the crater as it is blasted open: the ground that was there, flung outward and up over the first
	 * second and a half, at all speeds. Some land as blocks, the rest break up where they land (CancelDrop); none drops an item.
	 */
	static void thrown(Plan q, PlLand land, PlShape s) {
		int bx = q.bx, bz = q.bz;
		Rng rng = new Rng((s.seed & 0xFFFFFFFFL) ^ 0x7410L);
		int wood = commonWood(land);
		int n = 0;
		for (int tries = 0; tries < THROWN * 3; tries++) {
			if (n >= THROWN) {
				break;
			}
			// (from anywhere in the crater, more from its middle)
			double r = PlShape.CRATER_R * 0.85 * Math.sqrt(rng.next());
			double a = rng.uniform(0.0, TAU);
			double x = s.cx + Math.cos(a) * r, z = s.cz + Math.sin(a) * r;
			int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
			PlLand.Column c = land.at(bx, bz, ix, iz);
			if (c == null || c.fluid || PlShape.wetNear(land, bx, bz, ix, iz)) {
				continue;
			}
			double deep = rng.next();
			String blk;
			if (deep < 0.08 && wood >= 0) {
				blk = PlLand.LOG_Y[wood];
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
			// (outward from the middle (straight up near it, leaning out further off), at speeds from a lob that lands by the rim
			// to a hard throw that comes down a hundred blocks off; blocks a tick)
			double ang = r > 1.0 ? a : rng.uniform(0.0, TAU);
			double h = 0.35 + 2.0 * Math.pow(rng.next(), 1.4);
			double vy = 0.7 + 1.3 * rng.next();
			double vx = Math.cos(ang) * h, vz = Math.sin(ang) * h;
			double y = c.g + 1.2 + 2.5 * rng.next();
			// (most in the first half second, the last ones at a second and a half)
			float t = PL_HIT + 0.05f + 1.5f * (float) Math.pow(rng.next(), 1.3);
			String keep = rng.next() < 0.45 ? "" : ",CancelDrop:1b";
			q.at(t, "summon minecraft:falling_block " + fmt(x, 2) + " " + fmt(y, 2) + " " + fmt(z, 2) + " {BlockState:" + Plan.fallingState(blk)
					+ ",Time:1,DropItem:0b" + keep + ",Motion:[" + fmt(vx, 3) + "d," + fmt(vy, 3) + "d," + fmt(vz, 3) + "d]}");
			n++;
		}
	}
}
