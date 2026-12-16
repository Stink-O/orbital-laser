package dev.orbital.crystalbloom;

import static dev.orbital.crystalbloom.CbGeo.BLAST;
import static dev.orbital.crystalbloom.CbGeo.DET;
import static dev.orbital.crystalbloom.CbGeo.G;
import static dev.orbital.crystalbloom.CbGeo.LAND_SCALE;
import static dev.orbital.crystalbloom.CbGeo.bowlDep;
import static dev.orbital.crystalbloom.CbGeo.depth;
import static dev.orbital.crystalbloom.CbGeo.digT;
import static dev.orbital.util.RustMath.round;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.Blocks;
import dev.orbital.crystalbloom.CbChunk.Plane;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import dev.orbital.util.RustMath;
import dev.orbital.Tidy;

/**
 * Where the pieces the spires broke into come down and what they are made of there (crystal.rs's `CbLand`, `CbGrid`,
 * `cb_rest_on`, `cb_rested_blocks`, `cb_draped_blocks`, `cb_footprint` and the stumps' boxes): each piece rested on the
 * ground the world gave, whole, none of it under the ground.
 */
final class CbRest {
	private CbRest() {}

	/** How far a piece's lowest face may stand over the ground (no more than half a block) and how much of what would stand out it keeps. */
	private static final double REST_GAP = 0.5;
	private static final double REST_OUT = 0.5;
	/** How far a piece reaches (its box half as wide) past which it is rested and built on two stages. */
	static final double BIG = 18.0;
	private static final int UNKNOWN = Integer.MIN_VALUE;
	private static final int NONE = Integer.MIN_VALUE + 1;

	/** Each colour's landed crystal, dimmed: its body, its glassy skin, and patches through it (no light in them now). */
	static final String[][] LANDED = {
		{"minecraft:amethyst_block", "minecraft:purple_stained_glass", "minecraft:tinted_glass"},
		{"minecraft:amethyst_block", "minecraft:magenta_stained_glass", "minecraft:purple_stained_glass"},
		{"minecraft:calcite", "minecraft:pink_stained_glass", "minecraft:magenta_stained_glass"},
		{"minecraft:quartz_block", "minecraft:light_gray_stained_glass", "minecraft:light_blue_stained_glass"},
		{"minecraft:packed_ice", "minecraft:cyan_stained_glass", "minecraft:light_blue_stained_glass"},
		{"minecraft:blue_ice", "minecraft:blue_stained_glass", "minecraft:tinted_glass"},
	};

	/**
	 * What a piece comes down on: the ground the world gave, as it will be once the land under it is dug and blown clear (where
	 * it is by the time the piece is built there).
	 */
	record Land(int by, int floorY, int seed, CbGround ground) {
		/** Column (x, z)'s ground, the first air over it in the world, when something built at strike time `t` goes in (null: the world did not say). */
		Integer at(double[] point, int x, int z, float t) {
			Integer g = ground.at(x, z);
			if (g == null) {
				return null;
			}
			double dx = x + 0.5 - point[0], dz = z + 0.5 - point[2];
			double r = Math.hypot(dx, dz);
			if (r > BLAST * 1.07 + 1.0 || digT(r) + 0.06f > t) {
				return g;
			}
			// (cb_dig_cell's: blown clear over the target's ground, or dug to the crater's floor, the land lower than that left as it lies)
			int dd = depth(dx, dz, seed, by - floorY);
			double blast = BLAST * (0.93 + 0.14 * vnoise(dx, dz, 50.0, seed ^ 0x505));
			if (r < blast || dd > 0) {
				int top = dd >= by - floorY ? floorY + 1 : by - dd + 1;
				return Math.min(g, top);
			}
			return g;
		}
	}

	/** The ground under a piece as it is when it is built (`cb_rest_on`), for its blocks. */
	static final class Grid {
		final Land land;
		final double[] point;
		final float t;
		final int x0, z0, w;
		/** What each column's ground came to, once worked out (UNKNOWN: not yet; NONE: the world did not say). */
		final int[] memo;

		Grid(Land land, double[] point, float t, int x0, int z0, int w, int h) {
			this.land = land;
			this.point = point;
			this.t = t;
			this.x0 = x0;
			this.z0 = z0;
			this.w = w;
			this.memo = new int[w * h];
			Arrays.fill(memo, UNKNOWN);
		}

		Integer at(int x, int z) {
			int i = x - x0, j = z - z0;
			long k = (long) j * w + i;
			if (i < 0 || j < 0 || i >= w || k >= memo.length) {
				return land.at(point, x, z, t);
			}
			int v = memo[(int) k];
			if (v == UNKNOWN) {
				Integer g = land.at(point, x, z, t);
				v = g == null ? NONE : g;
				memo[(int) k] = v;
			}
			return v == NONE ? null : v;
		}
	}

	/** How far up (off the target's height) a piece comes to rest, and the ground it rests on. */
	record Rest(double dy, Grid grid) {}

	/** The columns a piece may come to rest over: the box round where it lies at the target's height, and three round that. */
	static int[] footprint(double[] point, CbChunk c) {
		double[] pe = c.rest();
		double reach = (0.62 * c.len + 1.1 * c.wid + 2.0) * LAND_SCALE + 1.0 + 3.0;
		int x0 = (int) Math.floor(point[0] + pe[0] - reach), x1 = (int) Math.ceil(point[0] + pe[0] + reach);
		int z0 = (int) Math.floor(point[2] + pe[2] - reach), z1 = (int) Math.ceil(point[2] + pe[2] + reach);
		int[] out = new int[Math.max(0, x1 - x0 + 1) * Math.max(0, z1 - z0 + 1) * 2];
		int n = 0;
		for (int z = z0; z <= z1; z++) {
			for (int x = x0; x <= x1; x++) {
				out[n++] = x;
				out[n++] = z;
			}
		}
		return out;
	}

	/** The boxes a stump and the crystals round it reach over (x0, z0, x1, z1). */
	static List<int[]> stumpBoxes(List<CbSolid> g) {
		List<int[]> out = new ArrayList<>();
		for (CbSolid c : g) {
			out.add(new int[] {(int) Math.floor(c.b[0] - c.reach), (int) Math.floor(c.b[2] - c.reach), (int) Math.ceil(c.b[0] + c.reach),
					(int) Math.ceil(c.b[2] + c.reach)});
		}
		return out;
	}

	/** The columns of rows za..=zb in any of `boxes`, each once. */
	static int[] boxColumns(List<int[]> boxes, int za, int zb) {
		int x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE;
		for (int[] b : boxes) {
			x0 = Math.min(x0, b[0]);
			x1 = Math.max(x1, b[2]);
		}
		if (boxes.isEmpty()) {
			x0 = 0;
			x1 = -1;
		}
		List<Integer> out = new ArrayList<>();
		for (int z = za; z <= zb; z++) {
			for (int x = x0; x <= x1; x++) {
				for (int[] b : boxes) {
					if (x >= b[0] && x <= b[2] && z >= b[1] && z <= b[3]) {
						out.add(x);
						out.add(z);
						break;
					}
				}
			}
		}
		int[] r = new int[out.size()];
		for (int i = 0; i < r.length; i++) {
			r[i] = out.get(i);
		}
		return r;
	}

	/**
	 * Where the column at (fx, fz) (off the target) runs through the solid `planes` (normalised: inside where n . x <= w), each
	 * grown `grow` out: from ya up to yb (null: it misses).
	 */
	static double[] span(List<Plane> planes, double fx, double fz, double grow) {
		double ya = -1.0e9, yb = 1.0e9;
		for (Plane pl : planes) {
			double[] nn = pl.n();
			double num = pl.w() + grow - nn[0] * fx - nn[2] * fz;
			if (Math.abs(nn[1]) < 1e-9) {
				if (num < 0.0) {
					return null;
				}
				continue;
			}
			double t = num / nn[1];
			if (nn[1] < 0.0) {
				ya = Math.max(ya, t);
			} else {
				yb = Math.min(yb, t);
			}
		}
		return ya <= yb ? new double[] {ya, yb} : null;
	}

	/**
	 * How far up piece `c` comes to rest on the ground as it lies, and the ground it rests on; null if the world did not say what
	 * most of the ground under it is. It is rigid: it comes down as the pass drew it in the air, only higher or lower. It comes to
	 * rest on a low point of the ground under where it would have been in the ground (the lowest quarter of it), so it is wedged in
	 * rather than hovering, and lower still if that would leave it standing over the ground anywhere there, but never so far that
	 * it stands out less than half as far as it would have.
	 */
	static Rest restOn(double[] point, CbChunk c, Land land) {
		List<Plane> planes = c.restWorldAt(0.0);
		double[] pe = c.rest();
		float t = DET + (float) c.tp;
		double tl = c.tl;
		// (the land at the target's height it was thrown to come down on, the crater's floor in it)
		double lvl = c.c0[1] + c.v[1] * tl - 0.5 * G * tl * tl - Math.min(c.c0[1], 0.0);
		double reach = (0.62 * c.len + 1.1 * c.wid + 2.0) * LAND_SCALE + 1.0;
		int x0 = (int) Math.floor(point[0] + pe[0] - reach), x1 = (int) Math.ceil(point[0] + pe[0] + reach);
		int z0 = (int) Math.floor(point[2] + pe[2] - reach), z1 = (int) Math.ceil(point[2] + pe[2] + reach);
		List<double[]> cols = new ArrayList<>();
		int all = 0;
		// (each column's ground worked out once, for its blocks too, a little round it as it may lie a little off this)
		int w = x1 - x0 + 7;
		Grid grid = new Grid(land, point, t, x0 - 3, z0 - 3, w, z1 - z0 + 7);
		for (int z = z0; z <= z1; z++) {
			// (it is convex: across a row it is over one run of columns, and the row is done once it has been left)
			boolean seen = false;
			for (int x = x0; x <= x1; x++) {
				double fx = x + 0.5 - point[0], fz = z + 0.5 - point[2];
				double[] s = span(planes, fx, fz, 0.0);
				if (s == null) {
					if (seen) {
						break;
					}
					continue;
				}
				seen = true;
				all++;
				Integer g = grid.at(x, z);
				if (g != null) {
					cols.add(new double[] {s[0], s[1], (double) g - point[1]});
				}
			}
		}
		if (cols.isEmpty() || cols.size() * 10 < all * 7) {
			return null;
		}
		// (where it would have been in the ground)
		List<double[]> contact = new ArrayList<>();
		for (double[] c3 : cols) {
			if (c3[0] - lvl <= REST_GAP) {
				contact.add(c3);
			}
		}
		if (contact.isEmpty()) {
			contact = new ArrayList<>(cols);
		}
		double[] gs = new double[contact.size()];
		for (int i = 0; i < gs.length; i++) {
			gs[i] = contact.get(i)[2];
		}
		Arrays.sort(gs);
		double low = gs[gs.length / 4];
		double dy = low - lvl;
		for (double[] c3 : contact) {
			dy = Math.min(dy, c3[2] + REST_GAP - c3[0]);
		}
		double out = -Double.MAX_VALUE, over = -Double.MAX_VALUE;
		for (double[] c3 : cols) {
			out = Math.max(out, c3[1] - lvl);
			over = Math.max(over, c3[1] - c3[2]);
		}
		// (a piece that would have been wholly in the ground stays so)
		if (out > 0.0) {
			dy = Math.max(dy, REST_OUT * out - over);
		}
		return new Rest(RustMath.clamp(dy, -60.0, 60.0), grid);
	}

	/** Piece `c` as blocks where it lies, from what `restOn` gave (null: as on land at the target's height): [dy or none], blocks. */
	static Blocks landedBlocks(double[] point, CbChunk c, float seed, int n, Rest rest) {
		return rest != null ? restedBlocks(point, c, seed, n, rest.grid(), rest.dy()) : drapedBlocks(point, c, seed, n);
	}

	/** Piece `c` rested `dy` up (`restOn`), as blocks where it then lies in the world: a shell of it over the ground. */
	static Blocks restedBlocks(double[] point, CbChunk c, float seed, int n, Grid grid, double dy) {
		List<Plane> planes = c.restWorldAt(dy);
		List<Plane> inner = new ArrayList<>();
		for (Plane p : planes) {
			double[] nn = p.n();
			inner.add(new Plane(nn, p.w() - Math.max(Math.max(Math.abs(nn[0]), Math.abs(nn[1])), Math.abs(nn[2]))));
		}
		double[] pe = c.restAt(dy)[0];
		double lvl = c.c0[1] + c.v[1] * c.tl - 0.5 * G * c.tl * c.tl + dy;
		String[] lf = LANDED[c.family];
		String body = lf[0], skin = lf[1], patch = lf[2];
		double reach = (0.62 * c.len + 1.1 * c.wid + 2.0) * LAND_SCALE + 1.0;
		Blocks b = new Blocks();
		int x0 = (int) Math.floor(point[0] + pe[0] - reach), x1 = (int) Math.ceil(point[0] + pe[0] + reach);
		int z0 = (int) Math.floor(point[2] + pe[2] - reach), z1 = (int) Math.ceil(point[2] + pe[2] + reach);
		int s = RustMath.u32(seed) ^ (n * 0x9e37);
		// (its highest point over the ground, and where: a sliver standing out less than a block is still put down there)
		double topH = -Double.MAX_VALUE;
		int topX = 0, topZ = 0, topG = 0;
		boolean built = false;
		for (int z = z0; z <= z1; z++) {
			boolean seen = false;
			for (int x = x0; x <= x1; x++) {
				double fx = x + 0.5 - point[0], fz = z + 0.5 - point[2];
				double[] sp = span(planes, fx, fz, 0.0);
				if (sp == null) {
					if (seen) {
						break;
					}
					continue;
				}
				seen = true;
				double ya = sp[0], yb = sp[1];
				// (the ground there, or where none was given, the low point it was rested on)
				Integer gg = grid.at(x, z);
				int g = gg != null ? gg : (int) round(point[1] + lvl);
				double gy = (double) g - point[1];
				if (yb - gy > topH) {
					topH = yb - gy;
					topX = x;
					topZ = z;
					topG = g;
				}
				int lo = Math.max((int) Math.ceil(ya + point[1] - 0.5), g);
				int hi = (int) Math.floor(yb + point[1] - 0.5);
				if (hi < lo) {
					continue;
				}
				// (the plants and leaves it comes down through or on, and what of them would be left over it, cleared first)
				for (String only : new String[] {Tidy.LOOSE, Tidy.FLOWERS}) {
					b.put(x, z, 0, hi - g + 2, "minecraft:air", only, true);
				}
				double pz = vnoise(fx + point[0], fz + point[2], 3.0, s ^ 0x540);
				// (a shell a block thick: its blocks those not inside it shrunk by that, each face as far in as it is deep as a naive
				// digital plane; worked out at once for the column, the solid being convex)
				double[] ib = span(inner, fx, fz, 0.0);
				double ia = ib == null ? 1.0 : ib[0], ibb = ib == null ? 0.0 : ib[1];
				for (int y = lo; y <= hi; y++) {
					double fy = y + 0.5 - point[1];
					if (fy >= ia && fy <= ibb) {
						continue;
					}
					int yp = y - (int) Math.floor(point[1]);
					String blk = pz > 0.72 && Math.floorMod(yp + (x ^ z), 3) != 0 ? patch : Math.floorMod(yp ^ x ^ z, 4) == 0 ? skin : body;
					b.put(x, z, y, y, blk, null, false);
					built = true;
				}
			}
		}
		if (!built && topH > 0.15) {
			for (String only : new String[] {Tidy.LOOSE, Tidy.FLOWERS}) {
				b.put(topX, topZ, 0, 1, "minecraft:air", only, true);
			}
			b.put(topX, topZ, topG, topG, LANDED[c.family][1], null, false);
		}
		return b;
	}

	/** Piece `c` as blocks where it lies come down at the target's height, its columns counted from the ground. */
	static Blocks drapedBlocks(double[] point, CbChunk c, float seed, int n) {
		List<Plane> planes = c.restWorldAt(0.0);
		double[] pe = c.rest();
		String[] lf = LANDED[c.family];
		String body = lf[0], skin = lf[1], patch = lf[2];
		double reach = (0.62 * c.len + 1.1 * c.wid + 2.0) * LAND_SCALE + 1.0;
		Blocks b = new Blocks();
		int x0 = (int) Math.floor(point[0] + pe[0] - reach), x1 = (int) Math.ceil(point[0] + pe[0] + reach);
		int z0 = (int) Math.floor(point[2] + pe[2] - reach), z1 = (int) Math.ceil(point[2] + pe[2] + reach);
		int s = RustMath.u32(seed) ^ (n * 0x9e37);
		double topH = -Double.MAX_VALUE;
		int topX = 0, topZ = 0;
		boolean built = false;
		for (int z = z0; z <= z1; z++) {
			for (int x = x0; x <= x1; x++) {
				double fx = x + 0.5 - point[0], fz = z + 0.5 - point[2];
				// (where the column through it runs, up from the target's ground)
				double ya = -1.0e9, yb = 1.0e9;
				boolean miss = false;
				for (Plane pl : planes) {
					double[] nn = pl.n();
					double num = pl.w() - nn[0] * fx - nn[2] * fz;
					if (Math.abs(nn[1]) < 1e-9) {
						if (num < 0.0) {
							miss = true;
							break;
						}
						continue;
					}
					double t = num / nn[1];
					if (nn[1] < 0.0) {
						ya = Math.max(ya, t);
					} else {
						yb = Math.min(yb, t);
					}
				}
				if (miss || ya > yb) {
					continue;
				}
				// (counted from the ground there, the crater's floor in it; no more than a block or so of it under)
				double g = -bowlDep(Math.hypot(fx, fz));
				if (yb - g > topH) {
					topH = yb - g;
					topX = x;
					topZ = z;
				}
				int lo = Math.max((int) Math.ceil(ya - g - 0.5), 0);
				int hi = (int) Math.floor(yb - g - 0.5);
				if (hi < lo) {
					continue;
				}
				for (String only : new String[] {Tidy.LOOSE, Tidy.FLOWERS}) {
					b.put(x, z, 0, hi + 2, "minecraft:air", only, true);
				}
				double pz = vnoise(fx + point[0], fz + point[2], 3.0, s ^ 0x540);
				int y = lo;
				while (y <= hi) {
					// (a shell a block thick, just thick enough everywhere that no gap a face wide opens in it)
					double fy = g + y + 0.5;
					double side = Double.MAX_VALUE;
					for (Plane pl : planes) {
						double[] nn = pl.n();
						side = Math.min(side, pl.w() - CbUtil.dot(nn, new double[] {fx, fy, fz})
								- Math.max(Math.max(Math.abs(nn[0]), Math.abs(nn[1])), Math.abs(nn[2])));
					}
					if (side < 0.0) {
						String blk = pz > 0.72 && Math.floorMod(y + (x ^ z), 3) != 0 ? patch : Math.floorMod(y ^ x ^ z, 4) == 0 ? skin : body;
						b.put(x, z, y, y, blk, null, true);
						built = true;
						y += 1;
					} else {
						// (on up to where it comes within reach of a face again: the nearest face's distance tells how far)
						y += Math.max((int) Math.floor(side), 1);
					}
				}
			}
		}
		if (!built && topH > 0.15) {
			for (String only : new String[] {Tidy.LOOSE, Tidy.FLOWERS}) {
				b.put(topX, topZ, 0, 1, "minecraft:air", only, true);
			}
			b.put(topX, topZ, 0, 0, LANDED[c.family][1], null, true);
		}
		return b;
	}
}
