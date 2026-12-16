package dev.orbital.hurricane;

import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.smooth;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleBinaryOperator;
import dev.orbital.util.RustMath;

/**
 * The storm's model that the plan, the carry and the pass share (hurricane.rs's `HU_*`, `spin`, `omega`, `front_t`, the rings'
 * numbers, `TreeRec` and its path): keep the numbers in step with hurricane.fsh's.
 */
public final class HuGeo {
	private HuGeo() {}

	static final double TAU = 2.0 * Math.PI;

	// ---- the storm's life ----
	public static final float HU_LEN = 64.0f;
	public static final double HU_F0 = 15.0;
	public static final double HU_F1 = 35.0;
	public static final double HU_FLING = 46.0;
	public static final double HU_CLEAR = 54.0;
	/** The eye (calm), the inner edge of what the wind tears at, the eyewall, how far out trees are uprooted and plants and leaves are stripped. */
	public static final double HU_R_EYE = 26.0;
	public static final double HU_R_IN = 32.0;
	public static final double HU_R_W = 62.0;
	public static final double HU_R_LIFT = 150.0;
	public static final double HU_R_PLANTS = 175.0;
	/** The band whose ground is torn up. */
	static final double HU_DIG0 = 34.0;
	static final double HU_DIG1 = 105.0;
	/** The wind at the eyewall at its height, blocks a second; the storm turns cyclonically. */
	public static final double HU_V = 40.0;
	static final double HU_SPIN = -1.0;
	/** How hard the wind blows (0 to 1) through the strike, at these times, straight between them. */
	private static final double[][] SPIN_K = {{0.0, 0.04}, {8.0, 0.15}, {26.0, 1.0}, {44.0, 1.0}, {50.0, 0.35}, {58.0, 0.08}, {64.0, 0.0}};

	public static double spin(double t) {
		for (int i = 0; i + 1 < SPIN_K.length; i++) {
			double t0 = SPIN_K[i][0], s0 = SPIN_K[i][1], t1 = SPIN_K[i + 1][0], s1 = SPIN_K[i + 1][1];
			if (t <= t1) {
				return s0 + (s1 - s0) * RustMath.clamp((t - t0) / (t1 - t0), 0.0, 1.0);
			}
		}
		return 0.0;
	}

	/** The wind's strength summed over the strike so far (seconds at full strength): how far round it has turned things. */
	static double spinInt(double t) {
		double s = 0.0;
		for (int i = 0; i + 1 < SPIN_K.length; i++) {
			double t0 = SPIN_K[i][0], s0 = SPIN_K[i][1], t1 = SPIN_K[i + 1][0], s1 = SPIN_K[i + 1][1];
			if (t <= t0) {
				break;
			}
			double e = Math.min(t, t1);
			double se = s0 + (s1 - s0) * (e - t0) / (t1 - t0);
			s += 0.5 * (s0 + se) * (e - t0);
		}
		return s;
	}

	/** The wind's shape out from the middle (a Rankine vortex, softened): rising to the eyewall, falling off past it. */
	static double windShape(double r) {
		return r < HU_R_W ? r / HU_R_W : StrictMath.pow(HU_R_W / r, 0.55);
	}

	/** How fast the wind turns round the middle at r at full strength (radians a second). */
	public static double omega(double r) {
		return HU_V * windShape(r) / Math.max(r, 1.0);
	}

	/** When the wind's front reaches r (it starts to tear at the land there); NaN in the eye and past HU_R_PLANTS. */
	public static double frontT(double r) {
		if (!(r >= HU_R_IN && r <= HU_R_PLANTS)) {
			return Double.NaN;
		}
		return r < HU_R_W ? HU_F0 + 3.0 * (HU_R_W - r) / (HU_R_W - HU_R_IN)
				: HU_F0 + (HU_F1 - HU_F0) * StrictMath.pow((r - HU_R_W) / (HU_R_LIFT - HU_R_W), 1.25);
	}

	// ---- the field of blocks round the eyewall ----
	static final int HU_NR = 13;
	static final double HU_RING0 = 30.0;
	static final double HU_RING_W = 10.0;
	static final double HU_CELL = 3.0;

	static double ringR(int k) {
		return HU_RING0 + HU_RING_W * ((double) k + 0.5);
	}

	/** How high a ring's blocks go. */
	static double ringH(double r) {
		return 30.0 + 218.0 * (1.0 - smooth(70.0, 150.0, r));
	}

	static double ringDens(double r) {
		return 0.045 + 0.115 * (1.0 - smooth(105.0, 160.0, r));
	}

	// ---- the table the pass reads ----
	static final int HU_PAL = 64;
	static final int HU_PN = 32;
	public static final int HU_BK = 512;
	public static final int HU_BKW = 12;
	public static final int HU_NBK = 512;
	static final int HU_T = HU_BK + HU_BKW * HU_NBK;
	static final int HU_TW = 28;
	static final int HU_NT = 128;
	static final int HU_G = HU_T + HU_TW * HU_NT;
	static final int HU_GR = 16;
	static final int HU_GA = 64;
	static final double HU_G_STEP = 11.0;
	static final int HU_WORDS = HU_G + HU_GR * HU_GA;

	/**
	 * A rigid tree as the pass draws it: where it stood (off the middle), its ground over the middle's, when it is torn up, its trunk
	 * (its height, its block) and its leaves' block, and its canopy over the 7 by 7 columns round its trunk (each column's lowest and
	 * highest leaf over its ground, 0 to 31; none where the lowest is over the highest).
	 */
	static final class TreeRec {
		double x, z, gdy, tUp;
		int trunk;
		/** Its trunk's and its leaves' block types (`Kinds`), and their blocks (HU_BLOCKS). */
		int woodBk, leafBk, wood, leaf;
		/** Its canopy: low and high of each of the 49 columns (31, 0: none). */
		int[] lo = new int[49], hi = new int[49];
		/** Where it comes down: when, the real ground's top there, the way it lies; 1e9, 0, 0 if it is never flung. */
		double tLand = 1e9, yl, yaw;
		/** When it breaks apart in the air; 1e9 if it stays whole. */
		double tBreak = 1e9;

		TreeRec() {
			java.util.Arrays.fill(lo, 31);
		}

		TreeRec copy() {
			TreeRec c = new TreeRec();
			c.x = x;
			c.z = z;
			c.gdy = gdy;
			c.tUp = tUp;
			c.trunk = trunk;
			c.woodBk = woodBk;
			c.leafBk = leafBk;
			c.wood = wood;
			c.leaf = leaf;
			c.lo = lo.clone();
			c.hi = hi.clone();
			c.tLand = tLand;
			c.yl = yl;
			c.yaw = yaw;
			c.tBreak = tBreak;
			return c;
		}

		int[] words() {
			int[] w = new int[HU_TW];
			w[0] = Float.floatToRawIntBits((float) x);
			w[1] = Float.floatToRawIntBits((float) z);
			w[2] = Float.floatToRawIntBits((float) gdy);
			w[3] = Float.floatToRawIntBits((float) tUp);
			int top = 0;
			for (int i = 0; i < 49; i++) {
				if (lo[i] <= hi[i]) {
					top = Math.max(top, hi[i]);
				}
			}
			top = Math.max(top, trunk);
			w[4] = Math.min(trunk, 31) | Math.min(top, 31) << 5;
			w[5] = woodBk | leafBk << 16;
			w[6] = Float.floatToRawIntBits((float) tBreak);
			// (how far the wind has turned things by the time it is torn up: its path's angle counts from it)
			w[7] = Float.floatToRawIntBits((float) spinInt(tUp));
			for (int c = 0; c < 49; c++) {
				int v = lo[c] <= hi[c] ? Math.min(lo[c], 31) | Math.min(hi[c], 31) << 5 : 31;
				w[8 + c / 3] |= v << (10 * (c % 3));
			}
			w[25] = Float.floatToRawIntBits((float) tLand);
			w[26] = Float.floatToRawIntBits((float) yl);
			w[27] = Float.floatToRawIntBits((float) yaw);
			return w;
		}
	}

	/** Tree `i`'s orbit (`seed` the strike's): how far out from the middle and how high over its ground. */
	static double[] treeOrbit(int i, int seed) {
		return new double[] {70.0 + 50.0 * mh(i, seed, 0xa1), 25.0 + 115.0 * StrictMath.pow(mh(i, seed, 0xa2), 1.4)};
	}

	private static double[] treeLifted(TreeRec tr, int i, int seed, double t) {
		double[] o = treeOrbit(i, seed);
		double rOrb = o[0], yOrb = o[1];
		double tau = Math.max(t - tr.tUp, 0.0);
		double r0 = StrictMath.hypot(tr.x, tr.z);
		double a0 = StrictMath.atan2(tr.z, tr.x);
		double r = rOrb + (r0 - rOrb) * StrictMath.exp(-tau / 5.0);
		double ly = 1.0 - StrictMath.exp(-Math.max(tau - 0.5, 0.0) / 3.5);
		double cm = 0.6 * (double) Math.max(tr.trunk, 3);
		double y = tr.gdy + cm + (yOrb - tr.gdy) * ly;
		double a = a0 + HU_SPIN * omega(r) * (spinInt(t) - spinInt(tr.tUp));
		return new double[] {r * StrictMath.cos(a), y, r * StrictMath.sin(a)};
	}

	/** Where a flung tree comes down and how it lies there (`Landing`). */
	static final class Landing {
		double t, yl, yaw;
		/** Its middle where it lands (off the target's middle), and the way it lies (a unit vector over the land). */
		double[] m, d;
	}

	/** Where tree `i` is as it is flung out, and how fast it goes (blocks a second): {pf, v}. */
	private static double[][] treeFling(TreeRec tr, int i, int seed) {
		double[] pf = treeLifted(tr, i, seed, HU_FLING);
		double rf = Math.max(StrictMath.hypot(pf[0], pf[2]), 1.0);
		double ox = pf[0] / rf, oz = pf[2] / rf;
		// (flung: on along the wind (its tangent the way the storm turns), out and up, then falling)
		double tx = -oz * HU_SPIN, tz = ox * HU_SPIN;
		double vt = omega(rf) * rf * spin(HU_FLING) * 0.6;
		double vo = 6.0 + 6.0 * mh(i, seed, 0xa3);
		double vu = 3.0 + 4.0 * mh(i, seed, 0xa4);
		return new double[][] {pf, {tx * vt + ox * vo, vu, tz * vt + oz * vo}};
	}

	/** Where a flung tree comes down (null if it is not flung): flung at HU_FLING from `pf` at `v`, it lands when its middle is `yl` + 0.5. */
	static Landing treeLanding(TreeRec tr, int i, int seed, DoubleBinaryOperator ground) {
		if (tr.tUp >= HU_FLING || tr.tBreak < 1e8) {
			return null;
		}
		double[][] f = treeFling(tr, i, seed);
		double[] pf = f[0], v = f[1];
		java.util.function.DoubleUnaryOperator solve = yl -> (v[1] + StrictMath.sqrt(v[1] * v[1] + 28.0 * Math.max(pf[1] - yl - 0.5, 0.0))) / 14.0;
		double yl = tr.gdy;
		for (int k = 0; k < 2; k++) {
			double s = solve.applyAsDouble(yl);
			yl = ground.applyAsDouble(pf[0] + v[0] * s, pf[2] + v[2] * s);
		}
		double s = solve.applyAsDouble(yl);
		double h = Math.max(StrictMath.hypot(v[0], v[2]), 1e-9);
		double[] d = {v[0] / h, v[2] / h};
		Landing l = new Landing();
		l.t = HU_FLING + s;
		l.yl = yl;
		l.yaw = StrictMath.atan2(d[1], d[0]);
		l.m = new double[] {pf[0] + v[0] * s, pf[2] + v[2] * s};
		l.d = d;
		return l;
	}

	/** Its landing, set on the record (for the pass's words). */
	static void setLanding(TreeRec tr, int i, int seed, DoubleBinaryOperator ground) {
		Landing l = treeLanding(tr, i, seed, ground);
		if (l != null) {
			tr.tLand = l.t;
			tr.yl = l.yl;
			tr.yaw = l.yaw;
		} else {
			tr.tLand = 1e9;
			tr.yl = 0.0;
			tr.yaw = 0.0;
		}
	}

	/** A cell of a landed tree: {x, y, z} off the target block and over the middle's ground, and whether it is a trunk block. */
	record Cell(int x, int y, int z, boolean trunk) {}

	/**
	 * The cells of a landed tree (or piece) as blocks of the world (off the target block, over the middle's ground: add the
	 * target block's x and z, and `gy`): lying along `d`, its trunk along d, its local z up; its foot at the landed middle less
	 * `cm` along d, `yl` + 0.5 up. Those in the ground (under `yl`) left out, and each block once; the trunk first, then the canopy
	 * (or the piece) from its lowest, at most `cap` of them.
	 */
	static List<Cell> treeCells(TreeRec tr, Landing l, int cap) {
		double cm = 0.6 * (double) Math.max(tr.trunk, 3);
		double[] d = l.d;
		double[] a = {-l.d[1], l.d[0]};
		double[] foot = {l.m[0] - d[0] * cm, l.yl + 0.5, l.m[1] - d[1] * cm};
		int floor = (int) Math.floor(l.yl);
		List<Cell> out = new ArrayList<>();
		for (int y = 0; y < tr.trunk; y++) {
			put(at(foot, a, d, 3, y, 3), true, floor, cap, out);
		}
		// (the canopy's cells as the pass's hu_tree_cell has them: column (i, j)'s from its lowest - 1 to its highest - 1)
		for (int j = 3; j < 7; j++) {
			for (int i = 0; i < 7; i++) {
				int lo = tr.lo[j * 7 + i], hi = tr.hi[j * 7 + i];
				if (lo > hi) {
					continue;
				}
				for (int y = lo - 1; y < hi; y++) {
					if (y < 0 || (i == 3 && j == 3 && y < tr.trunk)) {
						continue;
					}
					put(at(foot, a, d, i, y, j), false, floor, cap, out);
				}
			}
		}
		HuUtil.Meter.spend(200 + 80L * out.size());
		return out;
	}

	private static int[] at(double[] foot, double[] a, double[] d, int i, int y, int j) {
		double u = (double) (i - 3), w = (double) y + 0.5, h = (double) (j - 3);
		// (the target's middle half a block into its block)
		return new int[] {(int) Math.floor(0.5 + foot[0] + a[0] * u + d[0] * w), (int) Math.floor(foot[1] + h), (int) Math.floor(0.5 + foot[2] + a[1] * u + d[1] * w)};
	}

	private static void put(int[] p, boolean trunk, int floor, int cap, List<Cell> out) {
		if (p[1] < floor || out.size() >= cap) {
			return;
		}
		for (Cell c : out) {
			if (c.x == p[0] && c.y == p[1] && c.z == p[2]) {
				return;
			}
		}
		out.add(new Cell(p[0], p[1], p[2], trunk));
	}
}
