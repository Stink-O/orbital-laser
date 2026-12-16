package dev.orbital.hurricane;

import dev.orbital.util.BlockTable;
import static dev.orbital.hurricane.HuBlocks.NONE;
import static dev.orbital.hurricane.HuGeo.HU_DIG0;
import static dev.orbital.hurricane.HuGeo.HU_DIG1;
import static dev.orbital.hurricane.HuGeo.HU_NBK;
import static dev.orbital.hurricane.HuGeo.HU_NR;
import static dev.orbital.hurricane.HuGeo.HU_PN;
import static dev.orbital.hurricane.HuGeo.HU_RING0;
import static dev.orbital.hurricane.HuGeo.HU_RING_W;
import static dev.orbital.hurricane.HuGeo.HU_R_IN;
import static dev.orbital.hurricane.HuGeo.HU_R_LIFT;
import static dev.orbital.hurricane.HuGeo.HU_R_PLANTS;
import static dev.orbital.hurricane.HuGeo.HU_R_W;
import static dev.orbital.hurricane.HuGeo.TAU;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.smooth;

import dev.orbital.Blocks;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The land the Hurricane works on (hurricane.rs's "the land, read from the world" and "what the wind takes"): the columns read
 * from the world, what stands on them that the wind takes, the colours of what is torn up, the rings it is worked in, and the
 * numbers that say how hard the wind tears at a column.
 */
final class HuLand {
	private HuLand() {}

	/** How far out the land is read (and the chunks forceloaded), and how much of each column round its top. */
	static final int HU_READ = 180;
	static final int HU_GW = 2 * HU_READ + 1;
	static final int HU_BELOW = 36;
	static final int HU_ABOVE = 1;
	/** The reads: rings from the middle out, as many columns in each. */
	static final int HU_PARTS = 24;
	/** How long the land's work waits for columns the world has not loaded before it leaves them out. */
	static final double HU_LAND_BY = 40.0;

	/** What the wind knows of a column it has read (the Rust's `Col`; a column not read is a null). */
	static final class Col {
		/** Water (or lava) over its ground: its bed left alone, and what grows in the water. */
		boolean fluid;
		/** Its ground block's height (the first block down from its top that the wind can't tear up), and its highest block. */
		int g, top;
		/** Its ground block, the one under it (HU_BLOCKS; NONE for a block the table doesn't know), and whether its ground is the land's own. */
		int ground = NONE, under = NONE;
		boolean natural;
		/** The logs standing straight up off its ground and their block; its leaves' block and the lowest and highest leaf over its ground (0 none). */
		int trunk, wood = NONE, leaf = NONE, leafLo, leafHi;
		/** What stands on it that the wind takes, as runs of one block up the column (`Land.segs`, from `seg`, `segs` of them). */
		int seg, segs;
		/** Its biome's grass and foliage tints (0xRRGGBB). */
		int grass, foliage;
	}

	/** A run of one block up a column: its lowest and highest, the block, and its class. */
	static final class Seg {
		int y0, y1, b, cls;

		Seg(int y0, int y1, int b, int cls) {
			this.y0 = y0;
			this.y1 = y1;
			this.b = b;
			this.cls = cls;
		}
	}

	static final class Land {
		final Col[] cols = new Col[HU_GW * HU_GW];
		/** Whether a column's edits have been worked out (kept for a slot whether or not it was read). */
		final boolean[] done = new boolean[HU_GW * HU_GW];
		final List<Seg> segs = new ArrayList<>();
		/** The columns of each part the world had not loaded when it answered, asked again till it has. */
		final List<List<int[]>> missing = new ArrayList<>();
		/** Columns that came in late, whose part's edits were already worked out. */
		final List<int[]> late = new ArrayList<>();
		/** The middle's ground over the target block's top. */
		int gdy0;

		Land() {
			for (int i = 0; i < HU_PARTS; i++) {
				missing.add(new ArrayList<>());
			}
		}

		static int idx(int bx, int bz, int x, int z) {
			int i = x - bx + HU_READ, k = z - bz + HU_READ;
			return i >= 0 && k >= 0 && i < HU_GW && k < HU_GW ? k * HU_GW + i : -1;
		}

		Col at(int bx, int bz, int x, int z) {
			HuUtil.Meter.spend(30);
			int i = idx(bx, bz, x, z);
			return i < 0 ? null : cols[i];
		}
	}

	static double readReach(int part) {
		return (double) HU_READ * StrictMath.sqrt((double) (part + 1) / (double) HU_PARTS);
	}

	/** The columns of read part `part`: its ring's (x0, z0, x1, z1, ...). */
	static int[] readColumns(int bx, int bz, int part) {
		double r1 = readReach(part);
		double q0 = part == 0 ? -1.0 : readReach(part - 1) * readReach(part - 1);
		double q1 = r1 * r1;
		int n = (int) Math.ceil(r1);
		int[] out = new int[16];
		int len = 0;
		for (int dz = -n; dz <= n; dz++) {
			double d = (double) (dz * dz);
			if (d > q1) {
				continue;
			}
			int wo = (int) Math.floor(StrictMath.sqrt(q1 - d));
			int wi = q0 >= d ? (int) Math.floor(StrictMath.sqrt(q0 - d)) : -1;
			int[][] spans = wi < 0 ? new int[][] {{-wo, wo}} : new int[][] {{-wo, -wi - 1}, {wi + 1, wo}};
			for (int[] sp : spans) {
				for (int dx = sp[0]; dx <= sp[1]; dx++) {
					double e = d + (double) (dx * dx);
					if (e > q0 && e <= q1) {
						if (len + 2 > out.length) {
							out = java.util.Arrays.copyOf(out, out.length * 2);
						}
						out[len++] = bx + dx;
						out[len++] = bz + dz;
					}
				}
			}
		}
		HuUtil.Meter.spend(60L * (len / 2) + 200L * (2 * n + 1));
		return java.util.Arrays.copyOf(out, len);
	}

	/**
	 * An answer taken in: each column's ground, what stands on it that the wind takes (by its block), its trunk, its leaves and its
	 * tints (those not loaded kept to be asked again; with `late`, the ones that come in after their edits were worked out kept for
	 * those too). Down each column from its top: what the wind can take, down to the land's own ground, or to a block that stays
	 * (and any block the table doesn't know, a mod's: left as it is, and nothing under it touched).
	 */
	static void takeIn(Land land, Columns.Answer a, int bx, int bz, int part, int gy, boolean late) {
		List<String> pal = a.palette();
		int[][] kinds = new int[pal.size()][];
		for (int i = 0; i < kinds.length; i++) {
			kinds[i] = HuBlocks.kind(pal.get(i));
		}
		HuUtil.Meter.spend(2_000 + 6_000L * pal.size());
		for (int i = 0; i < a.count(); i++) {
			int x = a.x(i), z = a.z(i);
			if (!a.known(i)) {
				HuUtil.Meter.spend(60);
				land.missing.get(part).add(new int[] {x, z});
				continue;
			}
			int surface = a.surface(i);
			int per = a.per();
			HuUtil.Meter.spend(260 + 16L * per);
			int base = surface - a.below();
			Col c = new Col();
			int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
			int ground = -1;
			boolean haveTop = false;
			int top = 0;
			int seg0 = land.segs.size();
			for (int j = per - 1; j >= 0; j--) {
				int idx = a.block(i, j);
				int[] k = idx < kinds.length ? kinds[idx] : new int[] {NONE, 8};
				int b = k[0], cls = k[1];
				int y = base + j;
				if (cls == 0) {
					continue;
				} else if (cls == 1) {
					c.fluid = true;
				} else if (cls == 2 || cls == 8) {
					if (!haveTop) {
						top = y;
						haveTop = true;
					}
					ground = j;
					c.ground = b;
					c.natural = cls == 2;
					break;
				} else {
					if (cls == 4) {
						c.leaf = b;
						lo = Math.min(lo, y);
						hi = Math.max(hi, y);
					}
					// (runs of one block down the column: one edit run each)
					boolean more = land.segs.size() > seg0;
					Seg last = land.segs.isEmpty() ? null : land.segs.get(land.segs.size() - 1);
					if (last != null && more && last.b == b && last.y0 == y + 1) {
						last.y0 = y;
					} else {
						land.segs.add(new Seg(y, y, b, cls));
					}
				}
				if (!haveTop) {
					top = y;
					haveTop = true;
				}
			}
			if (ground < 0) {
				while (land.segs.size() > seg0) {
					land.segs.remove(land.segs.size() - 1);
				}
				continue;
			}
			int gj = ground;
			c.g = base + gj;
			c.top = haveTop ? top : c.g;
			if (gj >= 1) {
				int idx = a.block(i, gj - 1);
				c.under = idx < kinds.length ? (kinds[idx][1] == 2 ? kinds[idx][0] : c.ground) : c.ground;
			} else {
				c.under = c.ground;
			}
			int n = 0;
			while (gj + 1 + n < per) {
				int idx = a.block(i, gj + 1 + n);
				if (idx < kinds.length && kinds[idx][1] == 3) {
					c.wood = kinds[idx][0];
					n++;
				} else {
					break;
				}
			}
			c.trunk = Math.min(n, 31);
			if (c.leaf != NONE) {
				c.leafLo = (int) RustMath.clamp(lo - c.g, 1, 31);
				c.leafHi = (int) RustMath.clamp(hi - c.g, 1, 31);
			}
			c.seg = seg0;
			c.segs = Math.min(land.segs.size() - seg0, 255);
			int[] t = a.tintsAt(i);
			c.grass = t[0];
			c.foliage = t[1];
			int k = Land.idx(bx, bz, x, z);
			if (k >= 0) {
				if (late && land.cols[k] == null && land.done[k]) {
					land.late.add(new int[] {x, z});
				}
				land.cols[k] = c;
			}
			if (x == bx && z == bz) {
				land.gdy0 = c.g + 1 - gy;
			}
		}
	}

	// ---- what the wind takes ----

	/** The block types a strike's table holds (each a block as tinted where it was torn up), by what they are. */
	static final class Kinds {
		/** Each type: block, grass tint, foliage tint (as quantised). */
		final List<int[]> list = new ArrayList<>();
		int told;

		/**
		 * Block `b`'s type as tinted by `grass` and `foliage` (quantised, so a wood's leaves are a few types, not one a column); the
		 * last type once the table's room is taken.
		 */
		int of(int b, int grass, int foliage) {
			HuUtil.Meter.spend(150);
			int g = 0, f = 0;
			switch (BlockTable.BLOCKS.get(b).tint()) {
				case 1 -> g = grass & 0xF0F0F0;
				case 2 -> f = foliage & 0xF0F0F0;
				default -> {
				}
			}
			for (int i = 0; i < list.size(); i++) {
				int[] e = list.get(i);
				if (e[0] == b && e[1] == g && e[2] == f) {
					return i;
				}
			}
			if (list.size() >= HU_NBK) {
				return HU_NBK - 1;
			}
			list.add(new int[] {b, g, f});
			return list.size() - 1;
		}
	}

	/** The block types every strike's table starts with (its rings' blocks until the land is read): grass, dirt, oak leaves, an oak log, coarse dirt. */
	static Kinds defaultKinds() {
		Kinds k = new Kinds();
		for (String n : new String[] {"minecraft:grass_block", "minecraft:dirt", "minecraft:oak_leaves", "minecraft:oak_log", "minecraft:coarse_dirt"}) {
			int b = HuBlocks.hu(n);
			if (b != NONE) {
				k.of(b, 0, 0);
			}
		}
		k.told = k.list.size();
		return k;
	}

	/**
	 * Each ring's colours: a sample of what was torn up under it (`keep`: the HU_PN with the highest keys, a block's key its own hash
	 * to the power of one over its weight, so the sample is weighted as the land is), and the names of the blocks sampled.
	 */
	static final class Pal {
		/** (key, the block type's number, the block). */
		final List<double[]> keep = new ArrayList<>();

		void add(double key, int word, int name) {
			HuUtil.Meter.spend(120);
			if (keep.size() < HU_PN) {
				keep.add(new double[] {key, word, name});
				return;
			}
			int lo = 0;
			double lov = Double.MAX_VALUE;
			for (int i = 0; i < keep.size(); i++) {
				if (keep.get(i)[0] < lov) {
					lo = i;
					lov = keep.get(i)[0];
				}
			}
			if (key > keep.get(lo)[0]) {
				keep.set(lo, new double[] {key, word, name});
			}
		}
	}

	static int ringOf(double r) {
		double k = Math.floor((r - HU_RING0) / HU_RING_W);
		return k >= 0.0 && (int) k < HU_NR ? (int) k : -1;
	}

	/** How deep the ground is torn up at r (0 outside the band; deepest under the eyewall), in whole blocks. */
	static int digAt(double r, int x, int z, int seed) {
		if (!(r >= HU_DIG0 && r < HU_DIG1)) {
			return 0;
		}
		double q = (r - 70.0) / 26.0;
		double bell = StrictMath.exp(-(q * q));
		double n = HuUtil.vnoise((double) x, (double) z, 6.0, seed ^ 0x6d);
		double e = smooth(HU_DIG0, HU_DIG0 + 6.0, r) * (1.0 - smooth(HU_DIG1 - 10.0, HU_DIG1, r));
		return (int) Math.floor((0.5 + 2.8 * bell * (0.6 + 0.8 * n)) * e);
	}

	static double chance(int x, int z, int seed, int k) {
		return mh(x * 73_856_093 ^ z * 19_349_663, seed, k);
	}

	/**
	 * When a column's chunk is torn at: as the front reaches the chunk's middle (every edit to a chunk on one tick, so the game
	 * redraws its sections once). NaN in the eye.
	 */
	static double chunkT(int bx, int bz, int x, int z) {
		double mx = (double) ((x >> 4) * 16) + 8.0, mz = (double) ((z >> 4) * 16) + 8.0;
		double r = StrictMath.hypot(mx - (double) bx - 0.5, mz - (double) bz - 0.5);
		double rc = StrictMath.hypot((double) (x - bx), (double) (z - bz));
		// (a column the wind tears at in a chunk whose middle it doesn't: the chunk's time from the nearest the front's)
		double f = HuGeo.frontT(RustMath.clamp(r, HU_R_IN, HU_R_PLANTS));
		return Double.isNaN(HuGeo.frontT(rc)) ? Double.NaN : f;
	}

	/** The rings of the land the edits go over (6 wide), split by angle into parts of about 450 columns, from the middle out: {r0, r1, a0, da}. */
	static java.util.ArrayDeque<double[]> sectors() {
		java.util.ArrayDeque<double[]> out = new java.util.ArrayDeque<>();
		double r = HU_R_IN - 1.0;
		int k = 0;
		while (r < HU_R_PLANTS) {
			double e = Math.min(r + 6.0, HU_R_PLANTS + 1.0);
			double n = Math.max(Math.ceil(Math.PI * (e * e - r * r) / 450.0), 1.0);
			double f = (double) k * 0.618_034;
			double turn = TAU * (f - Math.floor(f));
			for (int j = 0; j < (int) n; j++) {
				out.addLast(new double[] {r, e, turn + TAU * (double) j / n, TAU / n});
			}
			r = e;
			k++;
		}
		return out;
	}

	/** The columns of a sector (x0, z0, x1, z1, ...). */
	static int[] sectorCells(int bx, int bz, double[] sec) {
		double r0 = sec[0], r1 = sec[1], a0 = sec[2], da = sec[3];
		int n = (int) Math.ceil(r1) + 1;
		int[] out = new int[16];
		int len = 0;
		double q0 = r0 * r0, q1 = r1 * r1;
		for (int dz = -n; dz <= n; dz++) {
			double z2 = (double) dz * (double) dz;
			if (z2 > q1) {
				continue;
			}
			int xo = (int) Math.ceil(StrictMath.sqrt(q1 - z2));
			int xi = q0 > z2 ? Math.max((int) Math.floor(StrictMath.sqrt(q0 - z2)) - 1, 0) : -1;
			int[][] spans = xi < 0 ? new int[][] {{-xo, xo}} : new int[][] {{-xo, -xi}, {xi, xo}};
			for (int[] sp : spans) {
				for (int dx = sp[0]; dx <= sp[1]; dx++) {
					double q = (double) (dx * dx) + z2;
					if (q < q0 || q >= q1) {
						continue;
					}
					if (da < TAU - 1e-9 && RustMath.remEuclid(StrictMath.atan2((double) dz, (double) dx) - a0, TAU) >= da) {
						continue;
					}
					if (len + 2 > out.length) {
						out = java.util.Arrays.copyOf(out, out.length * 2);
					}
					out[len++] = bx + dx;
					out[len++] = bz + dz;
				}
			}
		}
		HuUtil.Meter.spend(40L * (len / 2) + 400L * (2 * n + 1));
		return java.util.Arrays.copyOf(out, len);
	}

	/** How long after a column's roof its walls go: a second near the eyewall, four at the trees' reach, by the distance of its chunk's middle. */
	static double wallDelay(int bx, int bz, int x, int z) {
		double mx = (double) ((x >> 4) * 16) + 8.0, mz = (double) ((z >> 4) * 16) + 8.0;
		double r = StrictMath.hypot(mx - (double) bx - 0.5, mz - (double) bz - 0.5);
		return 1.0 + 3.0 * smooth(HU_R_W, HU_R_LIFT, r);
	}

	/**
	 * Whether the wind tears a building's run of blocks off a column r out, its top `h` over the land's own ground, `roof` if it is
	 * the column's highest (`u` the column's own chance, so a column is stripped from its top down). All of it in the strong wind
	 * round the eyewall, further out its roofs and its high blocks first, a fewer the further out, none past the trees' reach.
	 */
	static boolean torn(double r, int h, boolean roof, double u) {
		if (!(r >= HU_R_IN && r < HU_R_LIFT)) {
			return false;
		}
		double exposed = Math.min(0.15 + 0.07 * (double) Math.max(h, 0) + (roof ? 0.35 : 0.0), 1.0);
		double p = (1.0 - smooth(128.0, HU_R_LIFT, r)) * (1.0 + (exposed - 1.0) * smooth(95.0, 125.0, r));
		return u < p;
	}

	/** Column (x, z)'s highest block once the strike is done with it (`left_top`). */
	static int colTop(HuWork w, Col c, int bx, int bz, int x, int z) {
		HuUtil.Meter.spend(300 + 80L * c.segs);
		if (!w.terrain) {
			return c.top;
		}
		if (c.fluid) {
			return Math.max(c.top, c.g);
		}
		double r = StrictMath.hypot((double) (x - bx), (double) (z - bz));
		int seed = w.seed;
		int g = c.g;
		double u = chance(x, z, seed, 0x70);
		double leavesAll = HU_R_LIFT + 8.0;
		boolean strip = chance(x, z, seed, 0x52) < 0.6 * (1.0 - (r - leavesAll) / (HU_R_PLANTS - leavesAll));
		int top = Integer.MIN_VALUE;
		int n7 = 0;
		boolean builtLeft = false;
		for (int i = c.seg; i < c.seg + c.segs; i++) {
			Seg sg = w.land.segs.get(i);
			boolean take;
			switch (sg.cls) {
				case 3, 6 -> take = r < HU_R_LIFT;
				case 4 -> take = r < leavesAll || strip;
				case 5 -> take = r < HU_R_PLANTS;
				case 7 -> {
					n7++;
					take = torn(r, sg.y1 - g, n7 == 1, u);
					builtLeft |= !take;
				}
				default -> take = false;
			}
			if (!take) {
				top = Math.max(top, sg.y1);
			}
		}
		int dig = !c.natural || builtLeft ? 0 : digAt(r, x, z, seed);
		return Math.max(top, g - dig);
	}

	/** The result of `left_top`: the real ground's top as a height over the middle's ground, and whether it is water. */
	record Top(double y, boolean water) {}

	/**
	 * The real ground's top at (xo, zo) off the target's middle, as the strike leaves it (over the middle's ground: the height of
	 * the first block of air over it), and whether it is water: the land's own ground less what the wind digs out of it, or what it
	 * leaves standing on it; with the terrain off, what stands there. A column not read: the nearest read on the way in to the
	 * middle, if any within some 60 (null if none).
	 */
	static Top leftTop(HuWork w, int bx, int bz, double xo, double zo) {
		double r0 = StrictMath.hypot(xo, zo);
		for (int k = 0; k < 30; k++) {
			double f = r0 > 1e-9 ? Math.max(r0 - 2.0 * (double) k, 0.0) / r0 : 0.0;
			int x = (int) Math.floor((double) bx + 0.5 + xo * f), z = (int) Math.floor((double) bz + 0.5 + zo * f);
			Col c = w.land.at(bx, bz, x, z);
			if (c != null) {
				return new Top((double) (colTop(w, c, bx, bz, x, z) + 1 - w.gy), c.fluid);
			}
			if (f == 0.0) {
				break;
			}
		}
		return null;
	}

	/** `Blocks::put`, with the fuel it spends (60 + 8 for each block type so far, before anything is checked). */
	static void put(Blocks b, int x, int z, int y0, int y1, String block, String only) {
		HuUtil.Meter.spend(60 + 8L * b.palette.size());
		b.put(x, z, y0, y1, block, only, false);
	}
}
