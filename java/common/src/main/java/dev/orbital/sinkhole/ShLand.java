package dev.orbital.sinkhole;

import static dev.orbital.util.BlockTable.tint565;
import dev.orbital.sinkhole.ShMats.Class;
import dev.orbital.sinkhole.ShMats.Mat;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The sinkhole's land as it really is (sh_land.rs): the blocks round the top of every column of the pit, read from the world
 * (`Plan.Read`, `world.Columns`) as it starts, worked out a few thousand columns a tick into what the pass draws each falling slab
 * with (its ground's height, the blocks on top, under them and deeper, the snow on it, the trunk and the leaves of a tree standing
 * on it), and each column's top, which the dig clears up to (nothing is left hanging over the pit, however high the mountain).
 *
 * What the pass reads: from SH_MAT the materials, two words each (`ShMats.matWords`); from SH_GRID a square of SH_GW by SH_GW
 * columns round the target (x then z, from the target's less SH_G), three words a column (`ColInfo.words`). Keep the two in step
 * with shaders/sinkhole.wgsl's `sh_col` and `sh_mat`.
 */
final class ShLand {
	private ShLand() {}

	/** The square of columns round the target the land is read over: SH_G either side (the rim at its widest, and more). */
	static final int SH_G = 134;
	static final int SH_GW = 2 * SH_G + 1;
	/** Where the materials and the columns are in the pass's data. */
	static final int SH_MAT = 7936;
	static final int SH_GRID = 8192;
	/** How deep under each column's top it is read, and how high (just the top's own air). */
	static final int READ_BELOW = 24;
	static final int READ_ABOVE = 1;
	/** How far past the rim the land is read. */
	static final double READ_PAST = 12.0;
	/** The rows of the square asked about in a query (six queries for all of it, a tick each), and the columns worked out a tick. */
	static final int READ_ROWS = 45;
	static final int PER_TICK = 3000;

	/**
	 * Where the biome tints of a read's columns come from: for column `i` of the answer, {grass, foliage, water} as 0xRRGGBB (0:
	 * not known, the pass then uses its own plains colours and the water's vanilla blue). The Rust mod's read answers carry them
	 * (`world.read-columns`' `tints`); `Columns.Answer` carries none yet, so until it does (a `tints` array, three a column, and
	 * the lead hands it in here) the default knows none.
	 */
	/** No tints known: the pass uses its own. */
	static final ShPlan.Tints NO_TINTS = (a, i) -> new int[] {0, 0, 0};

	/**
	 * A column as a slab carries it: its ground's top (one above its highest ground block, from the target's ground), the ground
	 * block's material, the one under it and the one deeper; snow lying on it; the trunk standing on it (its material and its top,
	 * over the ground block) and the leaves over it (their material, lowest and highest).
	 */
	static final class ColInfo {
		int h;
		int top, under, deep;
		boolean snow;
		int log, logTop, leaf, leafLo, leafHi;
		boolean wet;
		/** The biome's grass and foliage tints there (0xRRGGBB; 0 not known). */
		int grass, foliage;

		/** Its three words for the pass, it being slab `slab`'s (-1: no slab's): see shaders/sinkhole.wgsl's sh_col. */
		void words(int slab, int[] out, int at) {
			int hh = Math.min(Math.max(h, -256), 255) + 256;
			int s = slab < 0 ? 0 : Math.min(slab + 1, 511);
			out[at] = hh | (top & 63) << 9 | (under & 63) << 15 | s << 21 | (snow ? 1 : 0) << 30 | 1 << 31;
			out[at + 1] = (deep & 63) | (log & 63) << 6 | Math.min(logTop, 15) << 12 | (leaf & 63) << 16 | Math.min(leafLo, 15) << 22
					| Math.min(leafHi, 15) << 26 | (wet ? 1 : 0) << 30;
			out[at + 2] = tint565(grass) | tint565(foliage) << 16;
		}

		/** The highest block of it a slab draws (from the target's ground): its ground, its trunk or its leaves. */
		int highest() {
			int g = h - 1;
			int t = g;
			if (log > 0) {
				t = Math.max(t, g + logTop);
			}
			if (leaf > 0) {
				t = Math.max(t, g + leafHi);
			}
			return t;
		}
	}

	/**
	 * A column worked out from its blocks (`stack`, from `off`, `per` of them, bottom first, its top `base`: one above its highest
	 * block that is not air; `below` of them under it), each block's material and class given by `mats`, `gy` the target's ground:
	 * null for one with nothing in it.
	 */
	static ColInfo colInfo(short[] stack, int off, int per, int base, int below, Mat[] mats, int gy) {
		int y0 = base - below;
		ColInfo c = new ColInfo();
		int leafLo = Integer.MAX_VALUE, leafHi = Integer.MIN_VALUE, logHi = Integer.MIN_VALUE;
		boolean snow = false;
		int ground = -1;
		for (int i = per - 1; i >= 0; i--) {
			Mat mm = matOf(mats, stack[off + i]);
			int y = y0 + i;
			switch (mm.c()) {
				case AIR -> {
				}
				case SNOW -> snow = true;
				case WATER -> c.wet = true;
				case LEAVES -> {
					c.leaf = mm.m();
					leafLo = Math.min(leafLo, y);
					leafHi = Math.max(leafHi, y);
				}
				case LOG -> {
					c.log = mm.m();
					logHi = Math.max(logHi, y);
				}
				case GROUND -> ground = i;
			}
			if (ground >= 0) {
				break;
			}
		}
		// (a tree too tall for what was read: its ground taken as the lowest block of it)
		int gi;
		if (ground >= 0) {
			gi = ground;
		} else {
			if (c.log == 0 && c.leaf == 0) {
				return null;
			}
			gi = 0;
		}
		int gyb = y0 + gi;
		c.top = ground >= 0 ? groundMat(mats, stack[off + gi]) : Math.max(c.log, c.leaf);
		c.under = gi >= 1 ? groundMat(mats, stack[off + gi - 1]) : c.top;
		c.deep = gi >= 4 ? groundMat(mats, stack[off + gi - 4]) : c.under;
		if (c.under == 0) {
			c.under = c.top;
		}
		if (c.deep == 0) {
			c.deep = c.under;
		}
		c.h = gyb + 1 - gy;
		// (snow lying on the ground block; snow on leaves alone is left to them)
		c.snow = snow && gi + 1 < per && matOf(mats, stack[off + gi + 1]).c() == Class.SNOW;
		if (c.log > 0) {
			c.logTop = Math.min(Math.max(logHi - gyb, 1), 15);
		}
		if (c.leaf > 0) {
			c.leafLo = Math.min(Math.max(leafLo - gyb, 1), 15);
			c.leafHi = Math.min(Math.max(leafHi - gyb, 1), 15);
		}
		return c;
	}

	private static final Mat OTHER = new Mat(0, Class.GROUND);

	private static Mat matOf(Mat[] mats, int i) {
		return i >= 0 && i < mats.length ? mats[i] : OTHER;
	}

	private static int groundMat(Mat[] mats, int i) {
		Mat m = i >= 0 && i < mats.length ? mats[i] : null;
		return m != null && m.c() == Class.GROUND ? m.m() : 0;
	}

	/**
	 * The land worked out so far: the pass's words for the square of columns, each column's top (the dig clears up to it:
	 * Integer.MIN_VALUE where it is not known) and each slab's bounds (the columns it covers, lowest first, and the heights its
	 * ground and what stands on it reach, from the target's ground).
	 */
	static final class Land {
		final int[] words = new int[SH_GW * SH_GW * 3];
		final int[] top = new int[SH_GW * SH_GW];
		final int[][] bounds;
		final int[] lowest;
		/** The columns the world could not read (their chunks not loaded yet: asked again), and how many of each slab's. */
		List<int[]> missing = new ArrayList<>();
		final int[] missingN;
		/** How far the middle's slabs went down before they fall (the give and the sag; none with the terrain off). */
		final int give;
		/** The water's tint where it was read (summed, and how many columns). */
		final long[] water = new long[4];

		Land(int slabs, int give) {
			Arrays.fill(top, Integer.MIN_VALUE);
			bounds = new int[slabs][];
			for (int k = 0; k < slabs; k++) {
				bounds[k] = new int[] {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE};
			}
			lowest = new int[slabs];
			Arrays.fill(lowest, Integer.MAX_VALUE);
			missingN = new int[slabs];
			this.give = give;
		}

		/** Column (x, z)'s index in the square round the target (bx, bz), -1 if it is not in it. */
		static int index(int bx, int bz, int x, int z) {
			int i = x - bx + SH_G, k = z - bz + SH_G;
			return i >= 0 && k >= 0 && i < SH_GW && k < SH_GW ? k * SH_GW + i : -1;
		}

		/** Column (x, z)'s top, if it was read (else Integer.MIN_VALUE). */
		int topAt(int bx, int bz, int x, int z) {
			int i = index(bx, bz, x, z);
			return i < 0 ? Integer.MIN_VALUE : top[i];
		}

		/** Column (x, z)'s ground (one above its highest ground block), if it was read (else Integer.MIN_VALUE). */
		int groundAt(int bx, int bz, int x, int z, int gy) {
			int i = index(bx, bz, x, z);
			if (i < 0) {
				return Integer.MIN_VALUE;
			}
			int a = words[3 * i];
			return a >>> 31 == 1 ? (a & 511) - 256 + gy : Integer.MIN_VALUE;
		}

		/** Column (x, z), worked out: kept, and counted into its slab's bounds. */
		void put(int bx, int bz, int x, int z, int topY, ColInfo c, int slab) {
			int i = index(bx, bz, x, z);
			if (i < 0) {
				return;
			}
			top[i] = topY;
			if (c == null) {
				return;
			}
			c.words(slab, words, 3 * i);
			if (slab >= 0) {
				int ci = i % SH_GW, ck = i / SH_GW;
				int[] b = bounds[slab];
				b[0] = Math.min(b[0], ci);
				b[1] = Math.min(b[1], ck);
				b[2] = Math.max(b[2], ci);
				b[3] = Math.max(b[3], ck);
				b[5] = Math.max(b[5], c.highest() + 1);
				lowest[slab] = Math.min(lowest[slab], c.h);
			}
		}

		/** The water's tint (0xRRGGBB), the average where it was read; vanilla's where none was. */
		int waterTint() {
			long n = water[3];
			if (n == 0) {
				return 0x3F76E4;
			}
			return (int) ((water[0] / n) << 16 | (water[1] / n) << 8 | (water[2] / n));
		}
	}

	/**
	 * The columns of the square the land is read over, in rows k0..k1 of it: those inside the rim, and READ_PAST past it (ground
	 * left standing: the pass lights the slabs as it sees that lit). x0, z0, x1, z1, ...
	 */
	static int[] readColumns(ShGeo g, int bx, int bz, int k0, int k1) {
		final double in2 = (ShGeo.SH_R * 0.84) * (ShGeo.SH_R * 0.84);
		final double out2 = (ShGeo.SH_R * 1.16 + READ_PAST) * (ShGeo.SH_R * 1.16 + READ_PAST);
		int[] out = new int[0];
		int n = 0;
		for (int k = k0; k < Math.min(k1, SH_GW); k++) {
			int z = bz - SH_G + k;
			double dz = (double) (z - bz);
			for (int i = 0; i < SH_GW; i++) {
				int x = bx - SH_G + i;
				double dx = (double) (x - bx);
				double r2 = dx * dx + dz * dz;
				// (well inside the narrowest the rim gets, or past the widest: no need to work out the rim there)
				if (r2 > out2) {
					continue;
				}
				if (r2 > in2 && Math.sqrt(r2) > g.rim(Math.atan2(dz, dx)) + READ_PAST) {
					continue;
				}
				if (n + 2 > out.length) {
					out = Arrays.copyOf(out, Math.max(64, out.length * 2));
				}
				out[n++] = x;
				out[n++] = z;
			}
		}
		return Arrays.copyOf(out, n);
	}

	/** The materials of an answer's palette, by name. */
	static Mat[] mats(List<String> palette) {
		Mat[] m = new Mat[palette.size()];
		for (int i = 0; i < m.length; i++) {
			m[i] = ShMats.material(palette.get(i));
		}
		return m;
	}

	/**
	 * Answer `a`'s columns from `start` on, up to PER_TICK of them, worked out into `land`; where it got to. `retry`: the answer to
	 * asking again for columns missing before.
	 */
	static int work(Land land, ShGeo g, Columns.Answer a, Mat[] mats, int bx, int gy, int bz, int start, boolean retry, ShPlan.Tints tints) {
		int end = Math.min(start + PER_TICK, a.count());
		for (int i = start; i < end; i++) {
			int x = a.x(i), z = a.z(i);
			double dx = (double) (x - bx), dz = (double) (z - bz);
			int slab = g.slabAt(dx, dz);
			if (!a.known(i)) {
				// (not loaded yet: asked again)
				land.missing.add(new int[] {x, z});
				if (slab >= 0 && !retry) {
					land.missingN[slab]++;
				}
				continue;
			}
			if (slab >= 0 && retry) {
				land.missingN[slab] = Math.max(land.missingN[slab] - 1, 0);
			}
			int base = a.surface(i);
			ColInfo c = colInfo(a.blocks(), i * a.per(), a.per(), base, a.below(), mats, gy);
			if (c != null) {
				int[] t = tints.at(a, i);
				c.grass = t[0];
				c.foliage = t[1];
				int w = t[2];
				if (c.wet && w != 0) {
					land.water[0] += (w >> 16) & 255;
					land.water[1] += (w >> 8) & 255;
					land.water[2] += w & 255;
					land.water[3] += 1;
				}
			}
			// (the middle went down with the give and the sag, seven blocks, before any of it falls)
			if (c != null && slab >= 0 && g.slabs.get(slab).ring() == 0) {
				c.h -= land.give;
			}
			land.put(bx, bz, x, z, base, c, slab);
		}
		return end;
	}
}
