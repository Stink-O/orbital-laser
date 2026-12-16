package dev.orbital.earthquake;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import dev.orbital.util.RustMath;

/**
 * The Earthquake's trees that fall (terrain on): strike/eq_trees.rs. Some trees on the plates that move a lot fall over while the
 * plates move and lie there as real blocks afterwards.
 *
 * A tree that falls is a box of the world turned a quarter turn about a level line through the middle of its lowest log (the
 * hinge), toward one of +x, -x, +z, -z. The box is its trunk's lowest two logs' cells and the crown over them (`inBox`). A quarter
 * turn about a line through a block's middle maps the block grid onto itself (`turn`), so the tree lying is real blocks.
 *
 * The land's work (EqLand) finds them from the read and changes the read as if each had fallen (`edits`); it publishes them and the
 * slabs of the lip (`publish`, `publishSlabs`) for the client's warp (`now`, `slabsNow`, `data`, `copy`). One strike's at a time,
 * as the Rust's thread-locals.
 */
public final class EqTrees {
	private EqTrees() {}

	/** How many trees fall at most, and how many slabs of the lip (the warp's data holds 63 vec4 after the count). */
	public static final int EQ_TREES = 21;
	public static final int EQ_SLABS = 10;
	/** How long a slab takes to lean over and go under the lake's lava, seconds (the warp's EQ_SLAB_T). */
	public static final float EQ_SLAB_T = 3.6f;
	/** How many of the slabs are blocks of the low side at most (`EqBay`). */
	public static final int EQ_BAYS = 4;
	/**
	 * How long a block's pieces take to give way, one after another, and go under (the warp's EQ_BAY_T); a piece along the fault goes
	 * EQ_BAY_NEXT after the one beside it, the back row EQ_BAY_ROW after the front, each up to EQ_BAY_LATE more. A piece gives way
	 * with a jerk (it drops EQ_BAY_DROP over EQ_BAY_SET and leans a little), then goes: it sinks EQ_BAY_G times the square of the
	 * seconds since, leaning out over the lake as it does (`EqSlab.sunk`).
	 */
	public static final float EQ_BAY_T = 4.8f;
	public static final float EQ_BAY_NEXT = 0.14f;
	public static final float EQ_BAY_ROW = 0.7f;
	public static final float EQ_BAY_LATE = 0.1f;
	public static final float EQ_BAY_SET = 0.45f;
	public static final float EQ_BAY_DROP = 1.2f;
	public static final float EQ_BAY_G = 6.5f;
	/**
	 * The land in front of a block's piece (toward the trench) is cut with the trench this far: where the trench's edge bends away
	 * from the piece's straight front no sliver of land is left between them.
	 */
	public static final int EQ_BAY_FRONT = 3;
	/**
	 * A fall's length, seconds; the share of it before the crown hits the land; how far it bounces back. The warp turns the trees
	 * (earthquake_warp.wgsl's `eq_tree_turn`); these are its numbers, kept here with the Rust's.
	 */
	public static final float EQ_TREE_FALL = 0.9f;
	static final float EQ_TREE_A = 0.82f;
	static final float EQ_TREE_BOUNCE = 0.05f;
	/** A tree falls this long into its lurch at the soonest, and up to this much more. */
	public static final float EQ_TREE_IN = 0.05f;
	public static final float EQ_TREE_LATE = 0.45f;
	/** Trees fall only within this far of the target, on a plate whose offset is this long at least. */
	public static final float EQ_TREE_REACH = 110.0f;
	public static final float EQ_TREE_MOVE = 4.0f;
	/** A tree's trunk stands this far inside its plate at least (in columns). */
	public static final int EQ_TREE_SPARE = 1;
	static final int EQ_TREE_GAP = 2;
	static final int EQ_TREE_HANG = 4;
	/** A trunk's logs at least and at most; the crown's reach from the trunk at most; how far over the top log it looks. */
	public static final int EQ_TREE_LOGS_MIN = 4;
	public static final int EQ_TREE_LOGS_MAX = 14;
	static final int EQ_TREE_R = 3;
	static final int EQ_TREE_OVER = 5;
	/** Vines under a tree's crown go with it this far under its hinge. */
	public static final int EQ_TREE_HUNG = 6;
	/** A tree is known this long before its fall at least. */
	static final float EQ_TREE_KNOWN = 0.5f;

	/** What a block of the read is, to a tree. */
	public enum Kind {
		AIR,
		/** What stands on the land and is no tree (grass, flowers): a lying tree may go where it is. */
		PLANT,
		/** A vine: it hangs on a tree and goes when the tree does. */
		VINE,
		LOG,
		LEAVES,
		FLUID,
		/** The land, or anything else (a bee nest, cocoa): a box holding one doesn't fall. */
		OTHER
	}

	/** What the finding asks of the land as read (world blocks and columns). */
	public interface Look {
		Kind kind(int x, int y, int z);

		/** The column's ground: one over its highest block that is the land (Integer.MIN_VALUE: not read). */
		int ground(int x, int z);

		/** The column's plate (-1: fixed land, a fault's cut or its lining, not read). */
		int plate(int x, int z);
	}

	static final int NO_GROUND = Integer.MIN_VALUE;

	/**
	 * A block's plan (`EqBay`). Its pieces lie side by side along the fault (along the world axis the fault runs nearest: the one the
	 * block does not lean along), up to four, `w` columns each with a column of air between two; each in a front row (at the trench)
	 * `rows[0]` columns deep and a back row `rows[1]` deep (0: none) behind a seam of air (one column; two when the pieces are
	 * sheared, so no two pieces touch even at a corner), each row a column more or less by the piece (`rowsOf`). A piece is sheared
	 * to follow the fault: its front column, `fronts[i]` from the box's first column across at the piece's first column along, moves
	 * `shear` columns across in 32 along. All of it whole numbers, so the land's cut (EqLandCut) and the warp
	 * (shaders/earthquake_warp.wgsl's `eq_bay_piece`) name the same blocks. `lava`: how far over the block's lowest the lake's lava
	 * stands as it goes, in twos: its pieces turn about that height.
	 */
	public record EqBay(int w, int shear, int[] rows, int lava, int[] fronts) {
		private static int cl(int v, int lo, int hi) {
			return Math.max(lo, Math.min(hi, v));
		}

		/** The plan as the slab's `fall` and the warp's word: the lava, the rows, the shear and the pieces' length. */
		public float pack() {
			return (float) (cl(lava, 0, 31) | cl(rows[1], 0, 15) << 5 | cl(rows[0], 1, 15) << 9 | (cl(shear, -32, 32) + 32) << 13 | cl(w, 4, 15) << 20);
		}

		/** The fronts as the slab's `amax` and the warp's word: six bits a piece. */
		public float packFronts() {
			int v = 0;
			for (int i = 0; i < 4; i++) {
				v += cl(fronts[i], 0, 63) << (6 * i);
			}
			return (float) v;
		}

		static EqBay unpack(float fall, float fronts) {
			if (fall < 1_048_576.0f) {
				return null;
			}
			int p = (int) fall, f = (int) fronts;
			return new EqBay(p >> 20, (p >> 13 & 127) - 32, new int[] {p >> 9 & 15, p >> 5 & 15}, p & 31, new int[] {f & 63, f >> 6 & 63, f >> 12 & 63, f >> 18 & 63});
		}

		EqBay with(int[] rows2, int lava2) {
			return new EqBay(w, shear, rows2, lava2, fronts);
		}

		/** How wide the seam between its rows is. */
		public int gap() {
			return shear == 0 ? 1 : 2;
		}

		/** How deep its pieces reach from their fronts, both rows and the seam, before each piece's own jog. */
		public int deep() {
			return rows[0] + (rows[1] > 0 ? gap() + rows[1] : 0);
		}

		/** The rows' depths of its piece `i` along the fault: each a column more or less than `rows`, by the block's plan. */
		public int[] rowsOf(int i) {
			int h = w * 3 + i * 5 + Math.abs(shear);
			return new int[] {rows[0] + h % 3 - 1, rows[1] > 0 ? rows[1] + (h / 3 + i) % 3 - 1 : 0};
		}

		/** How deep its piece `i` reaches from its front. */
		public int deepOf(int i) {
			int[] r = rowsOf(i);
			return r[0] + (r[1] > 0 ? gap() + r[1] : 0);
		}

		/** How far across a piece's front lies at its column `jr` along from its first. */
		public int sheared(int jr) {
			return Math.floorDiv(jr * shear, 32);
		}
	}

	/**
	 * A slab of the low side's lip that comes away: a box of the world's columns (lo to hi, x and z, inclusive) left standing in
	 * the main fault's trench as it is cut. From `t0` it goes toward the fault (`dir`: 0 +x, 1 -x, 2 +z, 3 -z); `amax` is how far
	 * it leans at the most, degrees (no longer drawn); `fall` how many of its layers have a seam over them (the rest, up to its land,
	 * go as its top piece). Its lowest block is at `yb`.
	 *
	 * A block of the low side (`bay`): many times a slab's size, the land behind the trench's edge left standing over the lake's
	 * lava as a slab is, a column of open cut round it (EqLandCut widens the cut under it and round it: `cuts`). It goes once the
	 * plates are still, in pieces (`piece`). Its `amax` is its pieces' fronts (`EqBay.packFronts`), its `fall` its plan
	 * (`EqBay.pack`, a million and more), its lo and hi the box round its pieces.
	 */
	public record EqSlab(int[] lo, int[] hi, int yb, int dir, int plate, float t0, float amax, float fall) {
		public boolean holds(int x, int z) {
			return x >= lo[0] && x <= hi[0] && z >= lo[1] && z <= hi[1];
		}

		EqSlab withFall(float f) {
			return new EqSlab(lo, hi, yb, dir, plate, t0, amax, f);
		}

		EqSlab withT0(float t) {
			return new EqSlab(lo, hi, yb, dir, plate, t, amax, fall);
		}

		/** Whether it is a block of the low side. */
		public boolean isBay() {
			return fall >= 1_048_576.0f;
		}

		/** Its plan, if it is a block of the low side (null: a slab). Unpacked once a plan: asked of every column of the cut. */
		public EqBay bay() {
			if (fall < 1_048_576.0f) {
				return null;
			}
			return BAYS.computeIfAbsent((long) Float.floatToRawIntBits(fall) << 32 | (Float.floatToRawIntBits(amax) & 0xFFFF_FFFFL), k -> EqBay.unpack(fall, amax));
		}

		/**
		 * The world axes it lies by: {the one its pieces are counted along, the one it leans along (0 x, 1 z), the way along the
		 * second its front faces (toward the trench), 1 or -1}.
		 */
		public int[] axes() {
			int ac = dir >= 2 ? 1 : 0;
			return new int[] {1 - ac, ac, (dir & 1) == 0 ? 1 : -1};
		}

		/** How many pieces a block has along the fault. */
		public int pieces() {
			EqBay b = bay();
			int al = axes()[0];
			return b == null ? 0 : (hi[al] - lo[al] + 2) / (b.w() + 1);
		}

		/**
		 * The piece of a block column (x, z) is of: its number along the fault * 2 + its row. -1: no block's column, or one of the
		 * seams between its pieces, or a column of its box no piece reaches.
		 */
		public int piece(int x, int z) {
			if (fall < 1_048_576.0f || x < lo[0] || x > hi[0] || z < lo[1] || z > hi[1]) {
				return -1;
			}
			EqBay b = bay();
			// (the axis its pieces are counted along, the one it leans along, the way its front faces: `axes`, without the array)
			int ac = dir >= 2 ? 1 : 0, e = (dir & 1) == 0 ? 1 : -1;
			int along = ac == 1 ? x : z, across = ac == 1 ? z : x;
			int j = along - lo[1 - ac];
			int i = j / (b.w() + 1), jr = j % (b.w() + 1);
			if (jr == b.w() || i > 3) {
				return -1;
			}
			int dd = (lo[ac] + b.fronts()[i] + b.sheared(jr) - across) * e;
			// (the piece's rows: `rowsOf`, without the array)
			int h = b.w() * 3 + i * 5 + Math.abs(b.shear());
			int r0 = b.rows()[0] + h % 3 - 1, r1 = b.rows()[1] > 0 ? b.rows()[1] + (h / 3 + i) % 3 - 1 : 0;
			if (dd >= 0 && dd < r0) {
				return i * 2;
			}
			if (r1 > 0 && dd >= r0 + b.gap() && dd < r0 + b.gap() + r1) {
				return i * 2 + 1;
			}
			return -1;
		}

		/**
		 * Whether column (x, z) is cut open with a block though it is none of its pieces': the seams between them, a column all
		 * round each (corners too), and the land EQ_BAY_FRONT in front of each toward the trench.
		 */
		public boolean cuts(int x, int z) {
			if (!isBay() || piece(x, z) >= 0) {
				return false;
			}
			int[] ax = axes();
			int al = ax[0], ac = ax[1], e = ax[2];
			int f = EQ_BAY_FRONT + 1;
			if (x < lo[0] - f || x > hi[0] + f || z < lo[1] - f || z > hi[1] + f) {
				return false;
			}
			for (int da = -1; da <= 1; da++) {
				for (int dk = -1; dk <= 1; dk++) {
					if (pieceBy(x, z, al, ac, da, dk)) {
						return true;
					}
				}
				for (int t = 2; t <= EQ_BAY_FRONT; t++) {
					if (pieceBy(x, z, al, ac, da, -e * t)) {
						return true;
					}
				}
			}
			return false;
		}

		private boolean pieceBy(int x, int z, int al, int ac, int da, int dk) {
			int[] c = {x, z};
			c[al] += da;
			c[ac] += dk;
			return piece(c[0], c[1]) >= 0;
		}

		/** The column of air between its two halves (along the fault: the axis it does not lean along), as x or z. */
		private int mid() {
			int a = dir >= 2 ? lo[0] : lo[1], b = dir >= 2 ? hi[0] : hi[1];
			return a + (b + 1 - a) / 2;
		}

		/** Whether its column (x, z) is cut open as the trench is: the one between a slab's halves; a block's box's columns that are no piece's. */
		public boolean split(int x, int z) {
			if (isBay()) {
				return piece(x, z) < 0;
			}
			return (dir >= 2 ? x : z) == mid();
		}

		/** Whether a block's column (x, z), a piece's, has a face: one of the four columns beside it is no column of its piece. */
		public boolean faced(int x, int z) {
			int p = piece(x, z);
			return p >= 0 && (piece(x + 1, z) != p || piece(x - 1, z) != p || piece(x, z + 1) != p || piece(x, z - 1) != p);
		}

		/** Whether a block's column (x, z) is one of its front at the trench: of a piece of its front row, the column before it none of that piece. */
		public boolean fronts(int x, int z) {
			int[] ax = axes();
			int[] c = {x, z};
			c[ax[1]] += ax[2];
			int p = piece(x, z);
			return p >= 0 && (p & 1) == 0 && piece(c[0], c[1]) != p;
		}

		/** Whether block (x, y, z) of its columns is the air over one of its layers. */
		public boolean seam(int x, int y, int z) {
			if (isBay()) {
				return false;
			}
			int h = (dir >= 2 ? x : z) > mid() ? 1 : 0;
			int rel = y - yb + EQ_SLAB_STEP * h;
			return rel >= 0 && Math.floorMod(rel, EQ_SLAB_LAYER) == EQ_SLAB_LAYER - 1 && rel / EQ_SLAB_LAYER < (int) fall;
		}

		/** How far a block's piece has sunk `sx` seconds after it gave way (the warp's `eq_bay_move`). */
		public static float sunk(float sx) {
			float u = RustMath.clampF(sx / EQ_BAY_SET, 0.0f, 1.0f);
			float q = Math.max(sx - EQ_BAY_SET, 0.0f);
			float k = 1.0f - u;
			return EQ_BAY_DROP * (1.0f - k * k * k) + EQ_BAY_G * q * q;
		}

		/** When the last of it has given way at the latest, and when it is drawn no more (all of it under the lava): {last, gone}. */
		public float[] last() {
			if (isBay()) {
				return new float[] {t0 + EQ_BAY_NEXT * (float) Math.max(pieces() - 1, 0) + EQ_BAY_ROW + 2.0f * EQ_BAY_LATE, t0 + EQ_BAY_T};
			}
			return new float[] {t0 + 0.13f * fall + 0.1f, t0 + EQ_SLAB_T};
		}
	}

	/** The blocks' plans unpacked, by their two words (a handful a strike). */
	private static final java.util.concurrent.ConcurrentHashMap<Long, EqBay> BAYS = new java.util.concurrent.ConcurrentHashMap<>();

	/**
	 * A slab is cut into pieces as the crack passes: two halves along the fault, a column of air between them, each in layers
	 * EQ_SLAB_LAYER high with a block of air over each (the second half's set EQ_SLAB_STEP lower, as bricks are). The pieces go one
	 * by one from the foot up, each on its own (shaders/earthquake_warp.wgsl's `eq_slab_piece`).
	 */
	public static final int EQ_SLAB_LAYER = 12;
	public static final int EQ_SLAB_STEP = 6;

	/**
	 * One tree that falls (world blocks): the hinge `h` (the trunk's lowest log), the crown's box from the trunk (`lo` toward -x and
	 * -z, `hi` toward +x and +z), the crown's top over the hinge, the way it falls (0 +x, 1 -x, 2 +z, 3 -z), its plate, when it
	 * starts to fall (strike seconds).
	 */
	public record EqTree(int[] h, int[] lo, int[] hi, int top, int dir, int plate, float t0) {
		EqTree withDir(int d) {
			return new EqTree(h, lo, hi, top, d, plate, t0);
		}

		EqTree withT0(float t) {
			return new EqTree(h, lo, hi, top, dir, plate, t);
		}

		/** The way it falls, a unit step (x, z). */
		public int[] e() {
			return switch (dir & 3) {
				case 0 -> new int[] {1, 0};
				case 1 -> new int[] {-1, 0};
				case 2 -> new int[] {0, 1};
				default -> new int[] {0, -1};
			};
		}

		/** Whether block b is in the box: the trunk's cells at the hinge and over it, or the crown's box from two over it. */
		public boolean inBox(int[] b) {
			int hx = h[0], hy = h[1], hz = h[2];
			if (b[0] == hx && b[2] == hz && b[1] >= hy && b[1] <= hy + 1) {
				return true;
			}
			return b[0] >= hx - lo[0] && b[0] <= hx + hi[0] && b[1] >= hy + 2 && b[1] <= hy + top && b[2] >= hz - lo[1] && b[2] <= hz + hi[1];
		}

		/** Where block b lies once the tree has fallen: (along the fall, up) -> (up, -along) from the hinge. */
		public int[] turn(int[] b) {
			int[] e = e();
			int d0 = b[0] - h[0], d1 = b[1] - h[1], d2 = b[2] - h[2];
			int along = d0 * e[0] + d2 * e[1];
			int s0 = d0 - along * e[0], s1 = d2 - along * e[1];
			return new int[] {h[0] + s0 + d1 * e[0], h[1] - along, h[2] + s1 + d1 * e[1]};
		}

		/** Every block of the box, low to high. */
		public List<int[]> cells() {
			int hx = h[0], hy = h[1], hz = h[2];
			List<int[]> v = new ArrayList<>();
			v.add(new int[] {hx, hy, hz});
			v.add(new int[] {hx, hy + 1, hz});
			for (int y = hy + 2; y <= hy + top; y++) {
				for (int z = hz - lo[1]; z <= hz + hi[1]; z++) {
					for (int x = hx - lo[0]; x <= hx + hi[0]; x++) {
						v.add(new int[] {x, y, z});
					}
				}
			}
			return v;
		}

		/** The columns the tree takes up, standing and lying: (x0, z0, x1, z1), inclusive. */
		public int[] rect() {
			int hx = h[0], hz = h[2];
			int x0 = hx - lo[0], z0 = hz - lo[1], x1 = hx + hi[0], z1 = hz + hi[1];
			int[] e = e();
			int reach = top;
			int lx0, lx1, lz0, lz1;
			if (e[0] != 0) {
				lx0 = Math.min(hx, hx + reach * e[0]);
				lx1 = Math.max(hx, hx + reach * e[0]);
			} else {
				lx0 = x0;
				lx1 = x1;
			}
			if (e[1] != 0) {
				lz0 = Math.min(hz, hz + reach * e[1]);
				lz1 = Math.max(hz, hz + reach * e[1]);
			} else {
				lz0 = z0;
				lz1 = z1;
			}
			return new int[] {Math.min(x0, lx0), Math.min(z0, lz0), Math.max(x1, lx1), Math.max(z1, lz1)};
		}
	}

	/**
	 * The warp's data for these trees (`render.set-warp-data`), from `origin` (the target block's corner, the land one over it): see
	 * eq_trees.rs's `eq_tree_data` for the layout (the count, a circle round them, two vec4 a tree, two a slab, the trees' own circle
	 * last of 64 vec4).
	 */
	public static float[] data(List<EqTree> trees, List<EqSlab> slabs, int[] origin) {
		int n = Math.min(trees.size(), EQ_TREES);
		int m = Math.min(slabs.size(), EQ_SLABS);
		int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
		for (int i = 0; i < n; i++) {
			int[] r = trees.get(i).rect();
			x0 = Math.min(x0, r[0]);
			z0 = Math.min(z0, r[1]);
			x1 = Math.max(x1, r[2] + 1);
			z1 = Math.max(z1, r[3] + 1);
		}
		for (int i = 0; i < m; i++) {
			EqSlab s = slabs.get(i);
			x0 = Math.min(x0, s.lo()[0]);
			z0 = Math.min(z0, s.lo()[1]);
			x1 = Math.max(x1, s.hi()[0] + 1);
			z1 = Math.max(z1, s.hi()[1] + 1);
		}
		List<Float> v = new ArrayList<>();
		if (n + m == 0) {
			for (int i = 0; i < 4; i++) {
				v.add(0.0f);
			}
		} else {
			float cx = (float) (x0 + x1) * 0.5f, cz = (float) (z0 + z1) * 0.5f;
			v.add((float) (n + 64 * m));
			v.add(cx - (float) origin[0]);
			v.add(cz - (float) origin[2]);
			v.add(0.5f * EqUtil.hypot((float) (x1 - x0), (float) (z1 - z0)) + 1.0f);
		}
		for (int i = 0; i < n; i++) {
			EqTree t = trees.get(i);
			v.add((float) (t.h()[0] - origin[0]));
			v.add((float) (t.h()[1] - origin[1]));
			v.add((float) (t.h()[2] - origin[2]));
			v.add(t.t0());
			v.add((float) (t.lo()[0] + 16 * t.lo()[1]));
			v.add((float) (t.hi()[0] + 16 * t.hi()[1]));
			v.add(EqUtil.f32u(t.dir() + 4 * t.plate()));
			v.add((float) t.top());
		}
		for (int i = 0; i < m; i++) {
			EqSlab s = slabs.get(i);
			v.add((float) (s.lo()[0] - origin[0]));
			v.add((float) (s.lo()[1] - origin[2]));
			v.add((float) (s.hi()[0] - origin[0]));
			v.add((float) (s.hi()[1] - origin[2]));
			v.add(s.isBay() ? s.amax() : 0.0f);
			v.add(s.t0());
			v.add(EqUtil.f32u(s.dir() + 4 * s.plate()));
			v.add(s.fall());
		}
		if (n + m > 0) {
			while (v.size() < 4 * 63) {
				v.add(0.0f);
			}
			while (v.size() > 4 * 63) {
				v.remove(v.size() - 1);
			}
			int a0 = Integer.MAX_VALUE, b0 = Integer.MAX_VALUE, a1 = Integer.MIN_VALUE, b1 = Integer.MIN_VALUE;
			for (int i = 0; i < n; i++) {
				int[] r = trees.get(i).rect();
				a0 = Math.min(a0, r[0]);
				b0 = Math.min(b0, r[1]);
				a1 = Math.max(a1, r[2] + 1);
				b1 = Math.max(b1, r[3] + 1);
			}
			// (and the slabs' lowest block's y from the origin: the same for all, two over the lake's lava)
			float yb = m == 0 ? 0.0f : (float) (slabs.get(0).yb() - origin[1]);
			if (n == 0) {
				for (int i = 0; i < 3; i++) {
					v.add(0.0f);
				}
				v.add(yb);
			} else {
				v.add((float) (a0 + a1) * 0.5f - (float) origin[0]);
				v.add((float) (b0 + b1) * 0.5f - (float) origin[2]);
				v.add(0.5f * EqUtil.hypot((float) (a1 - a0), (float) (b1 - b0)) + 2.0f);
				v.add(yb);
			}
		}
		float[] out = new float[v.size()];
		for (int i = 0; i < out.length; i++) {
			out[i] = v.get(i);
		}
		return out;
	}

	/**
	 * A block's middle over its lowest block and how far up and down from it the copy holds it: from where the lava stands over its
	 * foot as it goes to over what stands on its land.
	 */
	static final int EQ_BAY_MID = 54;
	static final int EQ_BAY_TALL = 34;

	/** The copy's anchor (world) and radius for the trees and slabs (`eq_trees_copy`): null for none. */
	public record Copy(double[] mid, float r) {}

	/**
	 * The copy's anchor (world) and radius for these trees: every column of theirs, standing and lying, and where their plates move
	 * them (`render.warp-on`'s copies).
	 */
	public static Copy copy(List<EqTree> trees, List<EqSlab> slabs, EqPlates pl) {
		if (trees.isEmpty() && slabs.isEmpty()) {
			return null;
		}
		// (a block's as high as it stands too, which is far over a slab)
		List<int[]> rects = new ArrayList<>();
		List<Integer> ys = new ArrayList<>();
		List<Integer> talls = new ArrayList<>();
		for (EqTree t : trees) {
			rects.add(t.rect());
			ys.add(t.h()[1]);
			talls.add(0);
		}
		for (EqSlab s : slabs) {
			rects.add(new int[] {s.lo()[0], s.lo()[1], s.hi()[0], s.hi()[1]});
			ys.add(s.yb() + (s.isBay() ? EQ_BAY_MID : 20));
			talls.add(s.isBay() ? EQ_BAY_TALL : 0);
		}
		double n = rects.size();
		double sx = 0.0, sy = 0.0, sz = 0.0;
		for (int i = 0; i < rects.size(); i++) {
			int[] r = rects.get(i);
			sx += (double) (r[0] + r[2]) * 0.5;
			sy += (double) ys.get(i);
			sz += (double) (r[1] + r[3]) * 0.5;
		}
		double[] mid = {sx / n, sy / n, sz / n};
		double r = 0.0;
		for (int i = 0; i < rects.size(); i++) {
			int[] q = rects.get(i);
			int tall = talls.get(i);
			int[][] corners = {{q[0], q[1]}, {q[2] + 1, q[1]}, {q[0], q[3] + 1}, {q[2] + 1, q[3] + 1}};
			for (int[] c : corners) {
				double level = EqUtil.hypot64((double) c[0] - mid[0], (double) c[1] - mid[2]);
				r = Math.max(r, tall > 0 ? EqUtil.hypot64(level, Math.abs((double) ys.get(i) - mid[1]) + (double) tall) : level);
			}
		}
		double far = 0.0;
		for (int i = 0; i < EqPlates.EQ_PLATES; i++) {
			int[] o = pl.offset(i);
			far = Math.max(far, EqUtil.hypot64(o[0], o[2]));
		}
		return new Copy(mid, (float) (r + far + 4.0));
	}

	/**
	 * A tree whose trunk stands at h with `logs` logs (found from the read), if it can fall on plate `plate` and its standing and
	 * lying both lie on it (`eq_tree_at`). null: none. Its time is the caller's (`when`).
	 */
	public static EqTree at(Look look, int[] h, int logs, int plate, int[] ways) {
		int hx = h[0], hy = h[1], hz = h[2];
		if (logs < EQ_TREE_LOGS_MIN || logs > EQ_TREE_LOGS_MAX) {
			why(0);
			return null;
		}
		// (first what costs least: its trunk's own plate round it with room to spare)
		int s = EQ_TREE_SPARE;
		for (int z = hz - s; z <= hz + s; z++) {
			for (int x = hx - s; x <= hx + s; x++) {
				if (look.plate(x, z) != plate) {
					why(1);
					return null;
				}
			}
		}
		// (a single trunk: no log beside its lowest two)
		int[][] round = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
		for (int[] d : round) {
			for (int y = hy; y <= hy + 1; y++) {
				if (look.kind(hx + d[0], y, hz + d[1]) == Kind.LOG) {
					why(3);
					return null;
				}
			}
		}
		// (how far its box may reach each way, as far as EQ_TREE_R: short of any other trunk standing there)
		int[] farLo = {EQ_TREE_R, EQ_TREE_R}, farHi = {EQ_TREE_R, EQ_TREE_R};
		for (int dz = -EQ_TREE_R; dz <= EQ_TREE_R; dz++) {
			for (int dx = -EQ_TREE_R; dx <= EQ_TREE_R; dx++) {
				if ((dx == 0 && dz == 0) || dx < -farLo[0] || dx > farHi[0] || dz < -farLo[1] || dz > farHi[1]) {
					continue;
				}
				int x = hx + dx, z = hz + dz;
				int g = look.ground(x, z);
				if (g != NO_GROUND && look.kind(x, g, z) == Kind.LOG) {
					if (Math.abs(dx) >= Math.abs(dz)) {
						if (dx > 0) {
							farHi[0] = dx - 1;
						} else {
							farLo[0] = -dx - 1;
						}
					} else if (dz > 0) {
						farHi[1] = dz - 1;
					} else {
						farLo[1] = -dz - 1;
					}
				}
			}
		}
		// (the crown: the columns round the trunk with a log or leaves from two over the hinge, that far; and with a vine)
		int ytop = hy + logs - 1 + EQ_TREE_OVER;
		int[] lo = {0, 0}, hi = {0, 0};
		int top = logs - 1;
		for (int dz = -farLo[1]; dz <= farHi[1]; dz++) {
			for (int dx = -farLo[0]; dx <= farHi[0]; dx++) {
				boolean any = false;
				for (int y = hy + 2; y <= ytop; y++) {
					Kind k = look.kind(hx + dx, y, hz + dz);
					if (k == Kind.LOG || k == Kind.LEAVES) {
						any = true;
						top = Math.max(top, y - hy);
					} else if (k == Kind.VINE) {
						any = true;
					}
				}
				if (any) {
					lo = new int[] {Math.max(lo[0], -dx), Math.max(lo[1], -dz)};
					hi = new int[] {Math.max(hi[0], dx), Math.max(hi[1], dz)};
				}
			}
		}
		EqTree base = new EqTree(h.clone(), lo, hi, top, 0, plate, 0.0f);
		// (nothing in it but the tree, plants and air; no other trunk)
		for (int[] b : base.cells()) {
			Kind k = look.kind(b[0], b[1], b[2]);
			switch (k) {
				case AIR, LEAVES, PLANT, VINE -> {}
				default -> {
					if (!(k == Kind.LOG && (b[1] >= hy + 2 || (b[0] == hx && b[2] == hz)))) {
						why(4);
						return null;
					}
				}
			}
		}
		for (int z = hz - lo[1]; z <= hz + hi[1]; z++) {
			for (int x = hx - lo[0]; x <= hx + hi[0]; x++) {
				int g = look.ground(x, z);
				if (g == NO_GROUND || g > hy + 2) {
					why(5);
					return null;
				}
				// (another trunk under the crown still: it would be cut through)
				if (!(x == hx && z == hz)) {
					boolean other = look.kind(x, hy, z) == Kind.LOG || look.kind(x, hy + 1, z) == Kind.LOG;
					if (!other) {
						int g2 = look.ground(x, z);
						other = g2 != NO_GROUND && look.kind(x, g2, z) == Kind.LOG;
					}
					if (other) {
						why(6);
						return null;
					}
				}
			}
		}
		ways:
		for (int dir : ways) {
			EqTree t = base.withDir(dir);
			int[] e = t.e();
			// (all of it, standing and lying, on its plate: what costs least first)
			int[] rc = t.rect();
			for (int z = rc[1]; z <= rc[3]; z++) {
				for (int x = rc[0]; x <= rc[2]; x++) {
					if (look.plate(x, z) != plate) {
						why(10);
						continue ways;
					}
				}
			}
			// (its trunk: on air or plants all its length, the land under it no higher than the hinge, nowhere far under it)
			for (int k = 1; k < logs; k++) {
				int x = hx + k * e[0], z = hz + k * e[1];
				int g = look.ground(x, z);
				boolean bad = g == NO_GROUND || g > hy || hy - g > EQ_TREE_GAP;
				if (!bad) {
					Kind kk = look.kind(x, hy, z);
					bad = !(kk == Kind.AIR || kk == Kind.PLANT || kk == Kind.VINE);
				}
				if (bad) {
					why(8);
					continue ways;
				}
			}
			// (where its crown lies: the land no higher than two over the hinge, no further down than EQ_TREE_HANG, no other trunk)
			int s0, s1;
			if (e[0] != 0) {
				s0 = hz - lo[1];
				s1 = hz + hi[1];
			} else {
				s0 = hx - lo[0];
				s1 = hx + hi[0];
			}
			for (int k = 2; k <= t.top(); k++) {
				for (int w = s0; w <= s1; w++) {
					int x, z;
					if (e[0] != 0) {
						x = hx + k * e[0];
						z = w;
					} else {
						x = w;
						z = hz + k * e[1];
					}
					int g = look.ground(x, z);
					if (g == NO_GROUND || g > hy + 2 || hy - g > EQ_TREE_HANG) {
						why(9);
						continue ways;
					}
					for (int y = hy; y <= hy + 1; y++) {
						if (look.kind(x, y, z) == Kind.LOG && !t.inBox(new int[] {x, y, z})) {
							why(9);
							continue ways;
						}
					}
				}
			}
			return t;
		}
		why(7);
		return null;
	}

	/** The ways a tree on a plate with offset `o` tries to fall: away from the way the plate jumps, across it either way, then with it. */
	public static int[] ways(int[] o, int salt) {
		int away = Math.abs(o[0]) >= Math.abs(o[2]) ? (o[0] > 0 ? 1 : 0) : (o[2] > 0 ? 3 : 2);
		int[] across = away < 2 ? new int[] {2, 3} : new int[] {0, 1};
		return (salt & 1) == 0 ? new int[] {away, across[0], across[1], away ^ 1} : new int[] {away, across[1], across[0], away ^ 1};
	}

	/**
	 * When a tree on plate `plate` falls, known at strike second `now`: with one of its plate's lurches after then. NaN: too late for
	 * any.
	 */
	public static float when(EqPlates pl, int plate, float now, int salt) {
		int h = EqUtil.h(pl.seed, 400 + (salt & 0xffff), salt >>> 16);
		int r = Integer.remainderUnsigned(h, 20);
		int first = r <= 3 ? 0 : r <= 7 ? 1 : r <= 11 ? 2 : 3;
		int[] ks = {1, 2, 3, EqPlates.EQ_K_CLIMAX};
		float u = (float) ((h >>> 8) & 1023) / 1023.0f;
		for (int i = first; i < ks.length; i++) {
			float t0 = pl.lurch(plate, ks[i]).t() + EQ_TREE_IN + EQ_TREE_LATE * u;
			if (t0 >= now + EQ_TREE_KNOWN) {
				return t0;
			}
		}
		return Float.NaN;
	}

	/** One block the fall changes: `to`, and the block of the box whose block goes there (`from`; null: air). */
	public record Edit(int[] to, int[] from) {}

	private static int cmp(int[] a, int[] b) {
		for (int i = 0; i < 3; i++) {
			if (a[i] != b[i]) {
				return Integer.compare(a[i], b[i]);
			}
		}
		return 0;
	}

	/**
	 * The read changed as if the tree had fallen (`eq_tree_edits`): (block, the block of the box whose block goes there; null: air)
	 * for each block that changes, in the order of the blocks (x, then y, then z), as the Rust's BTreeMap has them.
	 */
	public static List<Edit> edits(Look look, EqTree t) {
		TreeMap<int[], int[]> out = new TreeMap<>(EqTrees::cmp);
		// (a TreeMap can't hold a null value apart from a missing one: air is kept as this)
		final int[] air = new int[0];
		List<int[]> cells = t.cells();
		List<Kind> kinds = new ArrayList<>(cells.size());
		for (int[] b : cells) {
			kinds.add(look.kind(b[0], b[1], b[2]));
		}
		for (int i = 0; i < cells.size(); i++) {
			Kind k = kinds.get(i);
			if (k == Kind.LOG || k == Kind.LEAVES || k == Kind.PLANT || k == Kind.VINE) {
				out.put(cells.get(i), air);
			}
		}
		for (int[] b : cells) {
			int[] to = t.turn(b);
			for (int[] p : new int[][] {to, {to[0], to[1] + 1, to[2]}}) {
				if (!out.containsKey(p)) {
					Kind k = look.kind(p[0], p[1], p[2]);
					if (k == Kind.PLANT || k == Kind.VINE) {
						out.put(p, air);
					}
				}
			}
		}
		// (the vines that hung from its crown, under the box)
		int hx = t.h()[0], hy = t.h()[1], hz = t.h()[2];
		for (int z = hz - t.lo()[1]; z <= hz + t.hi()[1]; z++) {
			for (int x = hx - t.lo()[0]; x <= hx + t.hi()[0]; x++) {
				for (int y = hy - EQ_TREE_HUNG; y <= hy + 1; y++) {
					int[] p = {x, y, z};
					if (!out.containsKey(p) && look.kind(x, y, z) == Kind.VINE) {
						out.put(p, air);
					}
				}
			}
		}
		for (int i = 0; i < cells.size(); i++) {
			Kind k = kinds.get(i);
			if (!(k == Kind.LOG || k == Kind.LEAVES)) {
				continue;
			}
			int[] b = cells.get(i);
			int[] to = t.turn(b);
			if (t.inBox(to) || out.containsKey(to) || look.kind(to[0], to[1], to[2]) == Kind.AIR) {
				out.put(to, b);
			}
		}
		List<Edit> list = new ArrayList<>(out.size());
		out.forEach((k, v) -> list.add(new Edit(k, v == air ? null : v)));
		return list;
	}

	// ---- one strike's trees and slabs, as the Rust's thread-locals ------------------------------------------------------------

	private static final int[] WHY = new int[13];

	/** A published set: a count that changes with them, the trees, the warp's origin. */
	public record Published(int count, List<EqTree> trees, int[] origin) {}

	private static volatile Published set = new Published(0, List.of(), new int[3]);
	private static volatile List<EqSlab> slabs = List.of();

	/** One more trunk that could not fall for reason `k`. */
	static void why(int k) {
		WHY[k]++;
	}

	/** The counts so far, cleared. */
	static int[] whyTake() {
		int[] v = WHY.clone();
		java.util.Arrays.fill(WHY, 0);
		return v;
	}

	/** No trees (a new strike): `eq_trees_reset`. */
	public static synchronized void reset() {
		slabs = List.of();
		Published s = set;
		set = new Published(s.count() + 1, List.of(), s.origin());
	}

	/** These trees fall in the strike under way, the warp's origin `origin` (`eq_trees_publish`). */
	public static synchronized void publish(List<EqTree> trees, int[] origin) {
		set = new Published(set.count() + 1, List.copyOf(trees), origin.clone());
	}

	/** The trees as published (`eq_trees_now`): a count that changes with them (and with the slabs), the trees, the warp's origin. */
	public static Published now() {
		return set;
	}

	/** These slabs come away in the strike under way (`eq_slabs_publish`). */
	public static synchronized void publishSlabs(List<EqSlab> list, int[] origin) {
		slabs = List.copyOf(list);
		Published s = set;
		set = new Published(s.count() + 1, s.trees(), origin.clone());
	}

	/** The slabs as published (`eq_slabs_now`). */
	public static List<EqSlab> slabsNow() {
		return slabs;
	}
}
