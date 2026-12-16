package dev.orbital.hurricane;

import dev.orbital.util.BlockTable;
import static dev.orbital.hurricane.HuBlocks.NONE;
import static dev.orbital.hurricane.HuGeo.HU_FLING;
import static dev.orbital.hurricane.HuGeo.HU_GA;
import static dev.orbital.hurricane.HuGeo.HU_GR;
import static dev.orbital.hurricane.HuGeo.HU_G_STEP;
import static dev.orbital.hurricane.HuGeo.HU_NT;
import static dev.orbital.hurricane.HuGeo.HU_R_LIFT;
import static dev.orbital.hurricane.HuGeo.HU_R_PLANTS;
import static dev.orbital.hurricane.HuGeo.TAU;
import static dev.orbital.hurricane.HuLand.chance;
import static dev.orbital.hurricane.HuLand.put;
import static dev.orbital.util.RustMath.smooth;

import dev.orbital.Blocks;
import dev.orbital.hurricane.HuGeo.TreeRec;
import dev.orbital.hurricane.HuLand.Col;
import dev.orbital.hurricane.HuLand.Seg;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/** One column's share of the wind's work (hurricane.rs's `hu_column`, `house_piece`, `land_it`). */
final class HuColumn {
	private HuColumn() {}

	/** How many of the rigid groups can be pieces of buildings (the rest of HU_NT left for the trees). */
	static final int HU_PIECES = 48;
	/** At most this many trees uprooted whole. */
	static final int HU_WHOLE = 36;

	/**
	 * One column's share of the wind's work, torn at at `t`: what it takes out of the world (`b` at once, `b2` its walls a little
	 * later, `wall_delay`), whether a rigid tree or a piece of a building stands on it, what it adds to its ring's blocks, the
	 * land's height under it.
	 *
	 * What it takes is what was read standing on the column, block by block (each an edit run over just that block, so whatever
	 * else is there now is left): out to HU_R_LIFT the trees and the light things people put up; out to HU_R_PLANTS the plants
	 * and what lies on the land, the leaves all the way out to HU_R_LIFT + 8 and in patches past it. Buildings go by how hard the
	 * wind blows and how exposed they are (`torn`): their roofs as the front reaches them, their walls and floors a second or few
	 * later; now and then a piece of one whole, lifted off where it stood (a rigid group, as a tree is). What stays stays. Water
	 * and what grows in it are left alone; the ground is torn up (its top one to three blocks) only where it is the land's own
	 * and nothing built on it is left standing.
	 */
	static void column(HuWork w, Blocks b, Blocks b2, int bx, int bz, int x, int z, double t) {
		Col c = w.land.at(bx, bz, x, z);
		if (c == null) {
			return;
		}
		HuUtil.Meter.spend(900 + 120L * c.segs);
		double dx = (double) (x - bx), dz = (double) (z - bz);
		double r = StrictMath.hypot(dx, dz);
		int seed = w.seed;
		// (the land's height round the middle)
		int gi = (int) (r / HU_G_STEP);
		if (gi < HU_GR) {
			int ai = (int) (RustMath.remEuclid(StrictMath.atan2(dz, dx) / TAU, 1.0) * (double) HU_GA) % HU_GA;
			int top = c.fluid ? c.top : c.g;
			w.gridSum[gi * HU_GA + ai] += (double) (top + 1 - w.gy);
			w.gridN[gi * HU_GA + ai] += 1;
			w.gridDirty = true;
		}
		int g = c.g;
		// (what of its buildings the wind takes: from its highest run of them down, `torn`; the rest left standing)
		double u = chance(x, z, seed, 0x70);
		int built = 0;
		boolean builtLeft = false;
		int builtTop = 0;
		for (int i = c.seg; i < c.seg + c.segs; i++) {
			Seg sg = w.land.segs.get(i);
			if (sg.cls == 7) {
				boolean go = HuLand.torn(r, sg.y1 - g, built == 0, u);
				built++;
				builtLeft |= !go;
				if (go) {
					builtTop = Math.max(builtTop, sg.y1 - g);
				}
			}
		}
		int ring = HuLand.ringOf(r);
		int dig = c.fluid || !c.natural || builtLeft ? 0 : HuLand.digAt(r, x, z, seed);
		// (what it adds to its ring's blocks: the ground torn up, the trunk, the leaves, what was built)
		if (ring >= 0) {
			if (dig > 0) {
				add(w, c, ring, x, z, 1.0 + (double) dig, 0, c.ground);
				if (dig > 1) {
					add(w, c, ring, x, z, 0.6 * (double) dig, 1, c.under);
				}
			}
			if (r < HU_R_LIFT && c.trunk > 0) {
				add(w, c, ring, x, z, (double) c.trunk * 0.4, 2, c.wood);
			}
			if (c.leaf != NONE && r < HU_R_LIFT + 10.0) {
				add(w, c, ring, x, z, (double) (Math.max(c.leafHi - c.leafLo, 0) + 1) * 0.5, 3, c.leaf);
			}
			if (built > 0) {
				int n = 0;
				for (int i = c.seg; i < c.seg + c.segs; i++) {
					Seg sg = w.land.segs.get(i);
					if (sg.cls == 7 && HuLand.torn(r, sg.y1 - g, n == 0, u)) {
						add(w, c, ring, x, z, 0.9 * (double) (sg.y1 - sg.y0 + 1), 4 + Math.min(n, 8), sg.b);
					}
					n += sg.cls == 7 ? 1 : 0;
				}
			}
		}
		if (!w.terrain) {
			return;
		}
		// a tree's fate (its trunk three or more high, now and then, none within 6 of another, while there is room): most are shredded
		// where they stand (no record: their logs and leaves go up as the field's blocks); of the rest, a few uprooted whole (the bigger,
		// nearer the eyewall, the likelier), some snapped at the trunk (the crown and the upper trunk carried off whole, a jagged stump of
		// 1-4 logs left standing as real blocks), some lifted whole to break apart in the air
		int fate = -1;
		if (r < HU_R_LIFT && c.trunk >= 3 && c.wood != NONE && w.trees.size() < HU_NT && chance(x, z, seed, 0x51) < (r < 105.0 ? 0.16 : 0.1)
				&& !near(w, dx, dz, 6.0)) {
			double size = ((double) c.trunk + (double) c.leafHi) / 16.0;
			double f = chance(x, z, seed, 0x59);
			double whole = (0.12 + 0.3 * HuGeo.windShape(r) * Math.min(size, 1.2)) * (w.whole < HU_WHOLE ? 1.0 : 0.0);
			fate = f < whole ? 0 : f < whole + 0.45 ? 1 : 2;
		}
		int stump = fate == 1 ? Math.min(1 + (int) (chance(x, z, seed, 0x5a) * 4.0), c.trunk - 2) : 0;
		// what stands on it, block by block, as far out as the wind takes each kind
		double leavesAll = HU_R_LIFT + 8.0;
		boolean strip = chance(x, z, seed, 0x52) < 0.6 * (1.0 - (r - leavesAll) / (HU_R_PLANTS - leavesAll));
		int n7 = 0;
		for (int i = c.seg; i < c.seg + c.segs; i++) {
			Seg sg = w.land.segs.get(i);
			boolean take, late = false;
			switch (sg.cls) {
				case 3, 6 -> take = r < HU_R_LIFT;
				case 4 -> take = r < leavesAll || strip;
				case 5 -> take = r < HU_R_PLANTS;
				// (a building's: its roof as the front reaches it, the rest a little later)
				case 7 -> {
					n7++;
					take = HuLand.torn(r, sg.y1 - g, n7 == 1, u);
					late = n7 > 1;
				}
				default -> take = false;
			}
			// (a snapped tree's stump left standing)
			int y0 = sg.cls == 3 && stump > 0 ? Math.max(sg.y0, g + 1 + stump) : sg.y0;
			if (take && y0 <= sg.y1) {
				put(late ? b2 : b, x, z, y0, sg.y1, "minecraft:air", BlockTable.BLOCKS.get(sg.b).name());
				w.gone[sg.cls] += (long) (sg.y1 - y0 + 1);
			}
		}
		if (r < HU_R_LIFT) {
			// a rigid tree (whole, its snapped crown, or one to break apart in the air)
			if (fate >= 0) {
				TreeRec tr = new TreeRec();
				int leaf = c.leaf;
				for (int j = 0; j < 7; j++) {
					for (int i = 0; i < 7; i++) {
						Col n = w.land.at(bx, bz, x + i - 3, z + j - 3);
						if (n != null && n.leaf != NONE) {
							// (its leaves over this tree's ground)
							tr.lo[j * 7 + i] = (int) RustMath.clamp((double) (n.leafLo + n.g - g), 0.0, 31.0);
							tr.hi[j * 7 + i] = (int) RustMath.clamp((double) (n.leafHi + n.g - g), 0.0, 31.0);
							if (leaf == NONE) {
								leaf = n.leaf;
							}
						}
					}
				}
				if (leaf == NONE) {
					int o = HuBlocks.hu("minecraft:oak_leaves");
					leaf = o == NONE ? 0 : o;
				}
				int woodBk = w.kinds.of(c.wood, c.grass, c.foliage);
				int leafBk = w.kinds.of(leaf, c.grass, c.foliage);
				tr.x = dx;
				tr.z = dz;
				tr.gdy = (double) (g + 1 - w.gy);
				tr.tUp = t;
				tr.trunk = c.trunk;
				tr.woodBk = woodBk;
				tr.leafBk = leafBk;
				tr.wood = c.wood;
				tr.leaf = leaf;
				switch (fate) {
					case 0 -> w.whole++;
					// (snapped: what is over the stump, its foot the stump's top)
					case 1 -> {
						int st = stump;
						tr.trunk -= st;
						tr.gdy += (double) stump;
						for (int k = 0; k < 49; k++) {
							int lo = tr.lo[k], hi = tr.hi[k];
							if (lo > hi || hi < st) {
								tr.lo[k] = 31;
								tr.hi[k] = 0;
							} else {
								tr.lo[k] = Math.max(lo - st, 0);
								tr.hi[k] = hi - st;
							}
						}
					}
					// (to break apart in the air some seconds after it is lifted, before the fling)
					default -> tr.tBreak = Math.max(Math.min(t + 2.5 + 4.5 * chance(x, z, seed, 0x5b), HU_FLING - 1.0), t + 1.5);
				}
				landIt(w, tr, bx, bz);
				w.trees.add(tr);
				double d = StrictMath.hypot((double) x + 0.5 - w.me[0], (double) z + 0.5 - w.me[2]);
				if (d < 230.0) {
					w.cracks.add(new double[] {t, (double) x + 0.5, (double) g + 3.0, (double) z + 0.5});
				}
			} else if (built > 0 && builtTop >= 3 && !builtLeft && r < 110.0 && w.trees.size() < HU_NT && w.pieces < HU_PIECES
					&& chance(x, z, seed, 0x58) < 0.22 && !near(w, dx, dz, 7.0)) {
				housePiece(w, bx, bz, x, z, c, t + HuLand.wallDelay(bx, bz, x, z));
			}
		}
		if (dig > 0) {
			// the ground torn up, the dirt under it laid bare, scoured to coarse dirt and gravel here and there (under what was built, with its walls)
			Blocks bb = built > 0 ? b2 : b;
			put(bb, x, z, g - dig + 1, g, "minecraft:air", null);
			w.gone[2] += (long) dig;
			double n = chance(x, z, seed, 0x53);
			if (n < 0.3) {
				put(bb, x, z, g - dig, g - dig, "minecraft:coarse_dirt", "minecraft:dirt");
			} else if (n < 0.38) {
				put(bb, x, z, g - dig, g - dig, "minecraft:gravel", "minecraft:dirt");
			}
		} else if (!c.fluid && c.natural && built == 0 && r < HU_R_LIFT + 10.0
				&& chance(x, z, seed, 0x55) < 0.65 * (1.0 - smooth(HuGeo.HU_DIG1, HU_R_LIFT + 10.0, r))) {
			// past the torn band the grass scoured off in streaks
			String to = chance(x, z, seed, 0x56) < 0.5 ? "minecraft:coarse_dirt" : "minecraft:dirt";
			put(b, x, z, g, g, to, "minecraft:grass_block");
		}
	}

	private static boolean near(HuWork w, double dx, double dz, double d) {
		for (TreeRec t : w.trees) {
			if (Math.abs(t.x - dx) < d && Math.abs(t.z - dz) < d) {
				return true;
			}
		}
		return false;
	}

	/** What a column adds to its ring's colours (the Rust's `add`): block `blk` (not NONE) with weight `wt` and number `j` for the key. */
	private static void add(HuWork w, Col c, int ring, int x, int z, double wt, int j, int blk) {
		if (blk == NONE) {
			return;
		}
		int kind = w.kinds.of(blk, c.grass, c.foliage);
		double key = StrictMath.pow(Math.max(chance(x, z, w.seed, 0x100 + j), 1e-9), 1.0 / Math.max(wt, 1e-3));
		w.pal[ring].add(key, kind, blk);
		w.palDirty = true;
	}

	/**
	 * A piece of a building torn off whole where column (x, z) stands (`c`), lifted at `t_up` with its walls: what was built on the 7
	 * by 7 columns round it, below their roofs (each column's runs of building from its lowest to its highest under the roof, over
	 * this column's ground), all of its commonest whole block, drawn by the pass as a rigid group as a tree is (a TreeRec with no
	 * trunk). Its blocks go out of the world with their columns' walls.
	 */
	private static void housePiece(HuWork w, int bx, int bz, int x, int z, Col c, double tUp) {
		int g = c.g;
		TreeRec tr = new TreeRec();
		List<int[]> count = new ArrayList<>();
		int any = 0;
		for (int j = 0; j < 7; j++) {
			for (int i = 0; i < 7; i++) {
				Col n = w.land.at(bx, bz, x + i - 3, z + j - 3);
				if (n == null) {
					continue;
				}
				HuUtil.Meter.spend(40 + 60L * n.segs);
				List<Seg> runs = new ArrayList<>();
				for (int s = n.seg; s < n.seg + n.segs; s++) {
					if (w.land.segs.get(s).cls == 7) {
						runs.add(w.land.segs.get(s));
					}
				}
				// (under its roof, if it has more than the one run)
				List<Seg> walls = runs.size() > 1 ? runs.subList(1, runs.size()) : runs;
				if (walls.isEmpty()) {
					continue;
				}
				// (over this column's ground: the first block over it 1, as a tree's leaves are counted)
				int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
				for (Seg s : walls) {
					lo = Math.min(lo, s.y0);
					hi = Math.max(hi, s.y1);
				}
				lo -= g;
				hi -= g;
				if (hi < 1) {
					continue;
				}
				tr.lo[j * 7 + i] = (int) RustMath.clamp((double) lo, 1.0, 31.0);
				tr.hi[j * 7 + i] = (int) RustMath.clamp((double) hi, 1.0, 31.0);
				any++;
				for (Seg s : walls) {
					if (HuBlocks.whole(s.b)) {
						int len = s.y1 - s.y0 + 1;
						int[] e = null;
						for (int[] q : count) {
							if (q[0] == s.b) {
								e = q;
								break;
							}
						}
						if (e != null) {
							e[1] += len;
						} else {
							count.add(new int[] {s.b, len});
						}
					}
				}
			}
		}
		// (the commonest; the last of equals, as Rust's max_by_key takes it)
		int[] best = null;
		for (int[] e : count) {
			if (best == null || e[1] >= best[1]) {
				best = e;
			}
		}
		if (best == null || any < 6) {
			return;
		}
		int mat = best[0];
		int bk = w.kinds.of(mat, c.grass, c.foliage);
		tr.x = (double) (x - bx);
		tr.z = (double) (z - bz);
		tr.gdy = (double) (g + 1 - w.gy);
		tr.tUp = tUp;
		tr.trunk = 0;
		tr.woodBk = bk;
		tr.leafBk = bk;
		tr.wood = mat;
		tr.leaf = mat;
		landIt(w, tr, bx, bz);
		w.trees.add(tr);
		w.pieces++;
	}

	/**
	 * A new tree's (or piece's) landing, from the land as read so far (`left_top`; where it isn't, its own ground's height): worked
	 * out again as the strike flings them, the pass told again if it has changed (`hu_landings`).
	 */
	static void landIt(HuWork w, TreeRec tr, int bx, int bz) {
		int i = w.trees.size();
		double g0 = tr.gdy;
		HuGeo.setLanding(tr, i, w.seed, (x, z) -> {
			HuLand.Top v = HuLand.leftTop(w, bx, bz, x, z);
			return v == null ? g0 : v.y();
		});
	}
}
