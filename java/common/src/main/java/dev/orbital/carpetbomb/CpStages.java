package dev.orbital.carpetbomb;

import dev.orbital.payload.PlShape;
import dev.orbital.payload.PlLand;
import static dev.orbital.carpetbomb.CpLand.DUG;
import static dev.orbital.carpetbomb.CpLand.FELLED;
import static dev.orbital.carpetbomb.CpLand.FELL_NOW;
import static dev.orbital.carpetbomb.CpLand.HEAPED;
import static dev.orbital.carpetbomb.CpLand.LAID;
import static dev.orbital.util.RustMath.fmt;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.round;
import static dev.orbital.util.RustMath.sign;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.Tidy;

/**
 * The stages that work out one blast's edits (carpet.rs's `cp_blast_rows`, `cp_tidy`, `cp_felled`,
 * `cp_rubble_and_thrown`): its crater, rim, flattened land and charred grass over a band of rows a stage, what it leaves
 * hanging, the trees it felled, its rubble and the blocks it throws.
 */
final class CpStages {
	private CpStages() {}

	private static final double TAU = CpBlast.TAU;

	/**
	 * Blast `b` (the `n`th) over rows k0..k1 of its square: its crater, its rim's heap, the land it flattens, the grass it chars
	 * and the crowns it strips past that, on the land as the blasts before it left it.
	 */
	static void blastRows(Plan q, CpLand land, CpBlast b, int n, int k0, int k1) {
		int rr = (int) Math.ceil(b.reach());
		int ix = (int) Math.floor(b.cx), iz = (int) Math.floor(b.cz);
		Blocks out = new Blocks();
		double reach2 = b.reach() * b.reach();
		for (int z = iz - rr + k0; z < iz - rr + k1; z++) {
			double dz = z + 0.5 - b.cz;
			for (int x = ix - rr; x <= ix + rr; x++) {
				// (out of its reach: nothing worked out at all)
				double dx = x + 0.5 - b.cx;
				if (dx * dx + dz * dz > reach2) {
					continue;
				}
				int i = land.known(x, z);
				if (i < 0) {
					continue;
				}
				PlLand.Column c = land.cols[i];
				double[] t = b.at(x, z);
				double r = t[0], ang = t[1], u = t[2];
				// (port: a lava pool a crater cuts into dug with it, its lava under the floor sealed: Land.FLUID_COLS)
				if (c.lava && !(dev.orbital.land.Land.FLUID_COLS && u < 1.0)) {
					continue;
				}
				int gc = land.g[i], tc = land.top[i], fl = land.flag[i];
				if (u < 1.0) {
					// the crater: dug (deeper where an earlier one was), everything over it gone, its new face scorched, the lava
					// under it sealed; cut into water as into land, as the Payload's
					int floor = Math.min(c.g - (int) round(b.bowl(u)), gc);
					out.run(x, z, floor + 1, Math.max(tc, gc), "minecraft:air");
					out.put(x, z, floor - 3, floor - 1, "minecraft:stone", "minecraft:lava", false);
					int d = u < 0.6 ? 1 : 0;
					for (int y = floor - d; y <= floor; y++) {
						out.run(x, z, y, y, PlShape.scorched(x, y, z, u, b.seed));
					}
					land.g[i] = floor;
					land.top[i] = floor;
					land.flag[i] = DUG;
					land.last[i] = n + 1;
					continue;
				}
				boolean wet = land.wetNear(x, z);
				if (u < CpBlast.CP_RIM && !wet && !c.fluid) {
					// the rim: earth heaped on it, what stood there swept off; never over an earlier crater
					if ((fl & DUG) != 0) {
						continue;
					}
					int top = Math.max(c.g + (int) round(b.heap(u)), gc);
					for (int y = gc + 1; y <= top; y++) {
						out.run(x, z, y, y, PlShape.ejecta(x, y, z, b.seed));
					}
					if (tc > top) {
						out.run(x, z, top + 1, tc, "minecraft:air");
					}
					land.g[i] = top;
					land.top[i] = top;
					land.flag[i] = (fl & ~(FELL_NOW | LAID)) | HEAPED;
					land.last[i] = n + 1;
					continue;
				}
				if (c.fluid) {
					continue;
				}
				double band = b.bandRa(r, ang);
				if (r < b.flat(ang) || ((fl & (FELLED | DUG | HEAPED)) == 0 && b.knockedRa(c, x, z, r, ang))) {
					// flattened: what stands on the land swept off (a felled tree's stump left, what an earlier blast laid left
					// lying), the grass charred
					int keep = (fl & (FELLED | LAID | DUG | HEAPED)) != 0 ? tc
							: gc + (c.trunk > 0 ? 1 + (int) (mh((x * 31 + z * 17), b.seed, 0x81) * 2.0) : 0);
					if (tc > keep) {
						out.run(x, z, keep + 1, tc, "minecraft:air");
						land.last[i] = n + 1;
					}
					land.top[i] = Math.min(keep, tc);
					if (c.trunk >= 3 && (fl & (FELLED | DUG | HEAPED)) == 0) {
						land.flag[i] |= FELLED | FELL_NOW;
					}
				} else if ((fl & (FELLED | LAID)) == 0 && band >= 0.0 && c.leaves != PlLand.NO_LEAVES && tc > gc + 1
						&& vnoise(x, z, 5.0, b.seed ^ 0x93) < 0.25 + 0.75 * band) {
					// in the band past it: the crowns stripped, in patches, wholly near it and their tops further out
					int keep = (int) Math.floor((double) (tc - gc) * (1.0 - Math.min(0.35 + 0.8 * band, 1.0)));
					out.put(x, z, gc + 1 + keep, tc, "minecraft:air", PlLand.LEAF_NAMES[c.leaves], false);
				}
				if (c.ground == 1 && gc == c.g && (fl & (DUG | HEAPED)) == 0) {
					String m = b.charred(x, z, r);
					if (m != null) {
						out.put(x, z, c.g, c.g, m, "minecraft:grass_block", false);
					}
				}
			}
		}
		for (Blocks.Timed e : out.splitBy(b::waveAt)) {
			q.blocks(e.t(), e.blocks());
		}
	}

	/** What blast `n` left hanging round what it changed (leaves of a tree whose trunk went, plants whose ground went). */
	static void tidy(Plan q, CpLand land, CpBlast b, int n, int k0, int k1) {
		int rr = (int) Math.ceil(b.reach());
		int ix = (int) Math.floor(b.cx), iz = (int) Math.floor(b.cz);
		Blocks t = Tidy.tidy(ix - rr, iz - rr + k0, ix + rr, iz - rr + k1 - 1, 40, -1, (x, z) -> {
			int i = land.idx(x, z);
			return i >= 0 && land.last[i] == n + 1 && !(land.cols[i] != null && land.cols[i].fluid) ? Tidy.Col.CLEARED : Tidy.Col.KEPT;
		});
		for (Blocks.Timed e : t.splitBy((x, z) -> b.waveAt(x, z) + 0.15f)) {
			q.blocks(e.t(), e.blocks());
		}
	}

	/**
	 * The trees blast `b` felled, lying on the land pointing away from it (their crowns crushed round their ends further out),
	 * each down once its front has swept where it lies.
	 */
	static void felled(Plan q, CpLand land, CpBlast b, int k0, int k1) {
		int rr = (int) Math.ceil(b.reach());
		int ix = (int) Math.floor(b.cx), iz = (int) Math.floor(b.cz);
		Blocks out = new Blocks();
		out.clearOfPlayer = true;
		for (int z = iz - rr + k0; z < iz - rr + k1; z++) {
			for (int x = ix - rr; x <= ix + rr; x++) {
				int i = land.known(x, z);
				if (i < 0 || (land.flag[i] & FELL_NOW) == 0) {
					continue;
				}
				land.flag[i] &= ~FELL_NOW;
				PlLand.Column c = land.cols[i];
				double[] t = b.at(x, z);
				double r = t[0], a = t[1];
				double dx = StrictMath.cos(a), dz = StrictMath.sin(a);
				int sx, sz;
				String log;
				if (Math.abs(dx) > Math.abs(dz)) {
					sx = sign(dx);
					sz = 0;
					log = PlLand.LOG_X[c.wood];
				} else {
					sx = 0;
					sz = sign(dz);
					log = PlLand.LOG_Z[c.wood];
				}
				int hk = x * 73_856_093 ^ z * 19_349_663;
				int want = Math.min(Math.max(c.trunk - 1, 2), 3 + (int) (mh(hk, b.seed, 1) * 4.0));
				int gy = c.g;
				boolean any = false;
				int lastX = 0, lastZ = 0;
				for (int k = 1; k <= want; k++) {
					int lx = x + sx * k, lz = z + sz * k;
					int j = land.known(lx, lz);
					if (j < 0) {
						break;
					}
					if (!land.open(j) || Math.abs(land.g[j] - gy) > 1 || land.wetNear(lx, lz)) {
						break;
					}
					int g2 = land.g[j];
					out.run(lx, lz, g2 + 1, g2 + 1, log);
					land.top[j] = g2 + 1;
					land.flag[j] |= LAID;
					gy = g2;
					any = true;
					lastX = lx;
					lastZ = lz;
				}
				// (its crown crushed round its end, out where the blast has not stripped it)
				if (any && r > 0.55 * b.flatR() && c.leaves != PlLand.NO_LEAVES) {
					int[][] offs = {{sx, sz}, {sz, sx}, {-sz, -sx}, {sx + sz, sz + sx}};
					for (int[] o : offs) {
						int fx = lastX + o[0], fz = lastZ + o[1];
						int j = land.known(fx, fz);
						if (j < 0) {
							continue;
						}
						if (land.open(j) && Math.abs(land.g[j] - gy) <= 1 && !land.wetNear(fx, fz)) {
							int g2 = land.g[j];
							out.run(fx, fz, g2 + 1, g2 + 1, PlLand.LEAVES[c.leaves]);
							land.top[j] = g2 + 1;
							land.flag[j] |= LAID;
						}
					}
				}
			}
		}
		for (Blocks.Timed e : out.splitBy((x, z) -> b.waveAt(x, z) + 0.3f)) {
			q.blocks(e.t(), e.blocks());
		}
	}

	private static final String[] RUBBLE = {"minecraft:cobblestone", "minecraft:cobblestone", "minecraft:stone", "minecraft:coarse_dirt",
		"minecraft:dirt", "minecraft:cobbled_deepslate", "minecraft:tuff", "minecraft:andesite"};

	/**
	 * Blast `b`'s rubble, landing over a couple of seconds after it, and the real blocks it throws out of its crater (some landing
	 * as blocks, the rest breaking up where they land; none dropping an item).
	 */
	static void rubbleAndThrown(Plan q, CpLand land, CpBlast b, boolean big) {
		Rng rng = new Rng((b.seed & 0xFFFFFFFFL) ^ 0x7e57L);
		Blocks[] waves = new Blocks[3];
		for (int i = 0; i < 3; i++) {
			waves[i] = new Blocks();
			waves[i].clearOfPlayer = true;
		}
		double reach = b.flatR() * 1.3;
		for (int n = 0; n < (big ? 320 : 60); n++) {
			double r = b.craterR() * 1.05 + (reach - b.craterR() * 1.05) * StrictMath.pow(rng.next(), 1.6);
			double a = rng.uniform(0.0, TAU);
			int x = (int) Math.floor(b.cx + StrictMath.cos(a) * r), z = (int) Math.floor(b.cz + StrictMath.sin(a) * r);
			int i = land.known(x, z);
			if (i < 0) {
				continue;
			}
			if (!land.open(i) || land.wetNear(x, z)) {
				continue;
			}
			int y = land.g[i] + 1;
			waves[(int) ((r / reach) * 2.99)].run(x, z, y, y, rng.pick(RUBBLE));
			land.top[i] = y;
			land.flag[i] |= LAID;
		}
		for (int k = 0; k < 3; k++) {
			if (!waves[k].runs.isEmpty()) {
				q.act(b.t + 1.4f + 0.9f * k, new Plan.Edit(waves[k]));
			}
		}
		// (the last's few fires left burning on its rim: on netherrack, out in the heaped earth, nothing that burns within two
		// blocks of them, so they burn on and spread to nothing)
		if (big) {
			Blocks fires = new Blocks();
			fires.clearOfPlayer = true;
			int lit = 0;
			for (int n = 0; n < 80; n++) {
				if (lit >= 8) {
					break;
				}
				double a = rng.uniform(0.0, TAU);
				double r = b.craterR() * rng.uniform(1.08, 1.28);
				int x = (int) Math.floor(b.cx + StrictMath.cos(a) * r), z = (int) Math.floor(b.cz + StrictMath.sin(a) * r);
				int i = land.known(x, z);
				if (i < 0) {
					continue;
				}
				boolean safe = true;
				for (int dz = -2; dz <= 2 && safe; dz++) {
					for (int dx = -2; dx <= 2 && safe; dx++) {
						int j = land.known(x + dx, z + dz);
						safe = j >= 0 && (land.flag[j] & (DUG | HEAPED)) != 0 && (land.flag[j] & LAID) == 0 && !land.cols[j].fluid;
					}
				}
				if (!safe || (land.flag[i] & HEAPED) == 0 || land.top[i] != land.g[i]) {
					continue;
				}
				int g = land.g[i];
				fires.run(x, z, g, g, "minecraft:netherrack");
				fires.run(x, z, g + 1, g + 1, "minecraft:fire");
				land.top[i] = g + 1;
				land.flag[i] |= LAID;
				lit++;
			}
			if (!fires.runs.isEmpty()) {
				q.act(b.t + 2.2f, new Plan.Edit(fires));
			}
		}
		// (thrown: the ground that was there, a log of the wood round about now and then)
		int[] woods = new int[9];
		int rr = (int) Math.ceil(b.craterR()) * 3;
		for (int z = (int) b.cz - rr; z <= (int) b.cz + rr; z += 3) {
			for (int x = (int) b.cx - rr; x <= (int) b.cx + rr; x += 3) {
				int i = land.known(x, z);
				if (i >= 0 && land.cols[i].trunk > 0) {
					woods[land.cols[i].wood]++;
				}
			}
		}
		int best = 0;
		for (int i = 0; i < 9; i++) {
			if (woods[i] >= woods[best]) {
				best = i;
			}
		}
		int wood = woods[best] > 0 ? best : -1;
		int want = big ? 120 : 24;
		int n = 0;
		for (int tries = 0; tries < want * 3; tries++) {
			if (n >= want) {
				break;
			}
			double r = b.craterR() * 0.85 * StrictMath.sqrt(rng.next());
			double a = rng.uniform(0.0, TAU);
			double x = b.cx + StrictMath.cos(a) * r, z = b.cz + StrictMath.sin(a) * r;
			int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
			int i = land.known(ix, iz);
			if (i < 0) {
				continue;
			}
			PlLand.Column c = land.cols[i];
			if (c.fluid || land.wetNear(ix, iz)) {
				continue;
			}
			double deep = rng.next();
			String blk;
			if (deep < 0.07 && wood >= 0) {
				blk = PlLand.LOG_Y[wood];
			} else if (c.ground == 1 && deep < 0.4) {
				blk = "minecraft:grass_block";
			} else if ((c.ground == 1 || c.ground == 2) && deep < 0.62) {
				blk = "minecraft:dirt";
			} else if (deep < 0.74) {
				blk = "minecraft:coarse_dirt";
			} else if (deep < 0.86) {
				blk = "minecraft:cobblestone";
			} else if (deep < 0.94) {
				blk = "minecraft:stone";
			} else {
				blk = "minecraft:tuff";
			}
			double ang = r > 1.0 ? a : rng.uniform(0.0, TAU);
			// (thrown out of a crater this big further and higher)
			double k = StrictMath.sqrt(b.s) * (big ? 1.5 : 1.25);
			double hs = (0.3 + 1.3 * StrictMath.pow(rng.next(), 1.4)) * k;
			double vy = (0.6 + 1.0 * rng.next()) * k;
			double vx = StrictMath.cos(ang) * hs, vz = StrictMath.sin(ang) * hs;
			double y = (double) c.g + 1.2 + 2.0 * rng.next();
			float t = b.t + 0.05f + 1.2f * (float) StrictMath.pow(rng.next(), 1.3);
			String keep = rng.next() < 0.45 ? "" : ",CancelDrop:1b";
			q.at(t, "summon minecraft:falling_block " + fmt(x, 2) + " " + fmt(y, 2) + " " + fmt(z, 2) + " {BlockState:" + Plan.fallingState(blk)
					+ ",Time:1,DropItem:0b" + keep + ",Motion:[" + fmt(vx, 3) + "d," + fmt(vy, 3) + "d," + fmt(vz, 3) + "d]}");
			n++;
		}
	}
}
