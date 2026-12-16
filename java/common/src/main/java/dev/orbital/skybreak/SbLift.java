package dev.orbital.skybreak;

import dev.orbital.util.BlockTable;
import static dev.orbital.skybreak.SbUtil.TAU;
import static dev.orbital.util.RustMath.bits;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.smooth;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.land.Land.Kind;
import dev.orbital.land.Land.KindOf;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.DoubleUnaryOperator;
import dev.orbital.util.RustMath;

/**
 * The Sky Breaks' opening (sb_lift.rs): everything before the hand punches through the sky. A disc of the land round the target
 * cracks round its rim and tears free; its real blocks are taken out of the world and the pass draws them as an island, block for
 * block in their colours (as read: `world.read-columns`), the trees on it whole. It hangs a moment, rising slowly, dirt and
 * pebbles falling off its underside (the first of them real falling blocks), then speeds up, brakes under the sky and sinks into
 * it. The sky rings like a pane struck, a small star crack is left where it went in; then something presses on the sky from behind.
 *
 * The pass's words from SB_LF (keep the LF_* in step with skybreak.wgsl's).
 */
public final class SbLift {
	private SbLift() {}

	static final int SB_LF = 12288;
	static final int LF_RIM = SB_LF + 32;
	static final int LF_NRIM = 32;
	static final int LF_PATH = SB_LF + 64;
	static final int LF_NP = 200;
	static final int LF_PW = 8;
	static final double LF_DT = 1.0 / 30.0;
	static final int LF_BITS = LF_PATH + LF_NP * LF_PW;
	static final int LF_NB = 48;
	static final int LF_BW = 12;
	static final int LF_ORB = LF_BITS + LF_NB * LF_BW;
	static final int LF_NO = 16;
	static final int LF_OW = 8;
	public static final int LF_PAL = LF_ORB + LF_NO * LF_OW;
	public static final int LF_NK = 48;
	public static final int LF_KW = 12;
	static final int LF_GRID = LF_PAL + LF_NK * LF_KW;
	static final int LF_N = 24;
	static final int LF_H = 12;
	static final int LF_NY = 48;
	static final int LF_WORDS = LF_GRID + LF_N * LF_N * LF_NY / 4;

	/** The disc's radius (its edge wanders from about 0.85 to 1.15 of it round it). */
	static final double LF_R = 7.0;
	private static final double LF_DEEP = 14.0;
	private static final double LF_SHALLOW = 3.0;
	private static final double LF_CANOPY = 3.5;
	private static final int LF_BELOW = 48;

	/**
	 * The opening's beats, strike seconds (sb_lift.rs's; package-info's timeline says what each is). LF_PRESS, LF_CURL and LF_PUNCH
	 * are the pass's alone (nothing here reads them): kept as the Rust's.
	 */
	static final float LF_RING = 0.08f;
	static final float LF_CUT = 0.55f;
	static final float LF_TEAR = 0.6f;
	static final float LF_CLIMB = 2.0f;
	static final float LF_TOUCH = 4.2f;
	static final float LF_IN = 5.15f;
	static final float LF_STAR = 5.3f;
	static final float LF_RIPPLE = 5.4f;
	static final float LF_PRESS = 7.0f;
	static final float LF_CURL = 8.35f;
	static final float LF_PUNCH = 8.75f;
	private static final int LF_REAL = 10;

	/** The disc's radius at bearing `a` (from +x towards +z): its ragged edge. */
	static double lfRim(int seed, double a) {
		double u = RustMath.remEuclid(a / TAU, 1.0) * LF_NRIM;
		int i = (int) Math.floor(u);
		double f = u - Math.floor(u);
		double s = f * f * (3.0 - 2.0 * f);
		double r0 = rimAt(seed, i % LF_NRIM), r1 = rimAt(seed, (i + 1) % LF_NRIM);
		return r0 + (r1 - r0) * s;
	}

	static double rimAt(int seed, int k) {
		double a = TAU * k / LF_NRIM;
		double ph = TAU * mh(1, seed, 0x1f1);
		double lobes = 0.12 * Math.sin(2.0 * a + ph) + 0.08 * Math.sin(3.0 * a + 2.0 * ph) + 0.05 * Math.sin(5.0 * a + 3.0 * ph);
		return LF_R * (1.0 + lobes + 0.2 * (mh(k, seed, 0x1f2) - 0.5));
	}

	/** How deep under its ground column (dx, dz) is taken: deepest in the middle, a ragged taper to its edge; -1 outside it. */
	private static int depthAt(int seed, int dx, int dz) {
		double x = dx, z = dz;
		double r = Math.hypot(x, z);
		int hk = (dx & 0xffff) | (dz << 16);
		double edge = lfRim(seed, Math.atan2(z, x)) + 1.4 * (mh(hk, seed, 0x1f3) - 0.5);
		if (r > edge) {
			return -1;
		}
		double u = Math.min(r / edge, 1.0);
		double jag = 2.2 * (mh(hk, seed, 0x1f4) - 0.5) + 1.6 * (SbUtil.vnoise(x, z, 3.5, seed ^ 0x1f5) - 0.5);
		return (int) Math.max(RustMath.round(LF_SHALLOW + (LF_DEEP - LF_SHALLOW) * Math.pow(Math.max(1.0 - u * u, 0.0), 0.8) + jag * (0.3 + 0.7 * u)), 2.0);
	}

	/** One block type of the island: HU_BLOCKS's place, the grass and foliage tints. */
	record KindE(int b, int grass, int foliage) {}

	/** The island as read: its cells, its kinds (HU_BLOCKS's, with their tints), where it is. */
	static final class Island {
		final byte[] grid = new byte[LF_N * LF_N * LF_NY];
		final List<KindE> kinds = new ArrayList<>();
		/** The world's y of the grid's bottom row. */
		int y0;
		/** The world blocks taken out (x, z, from, to): a run up a column each. */
		final List<int[]> runs = new ArrayList<>();
		/** The cells it fills (i0, j0, k0, i1, j1, k1: from, to past). */
		int[] bounds = new int[6];
		boolean real;

		static int at(int i, int j, int k) {
			return (j * LF_N + k) * LF_N + i;
		}

		int cell(int i, int j, int k) {
			return grid[at(i, j, k)] & 0xFF;
		}

		/** Kind `b` as tinted by `grass` and `foliage`, its number + 1 for the grid; the last once the table's room is taken. */
		int kindOf(int b, int grass, int foliage) {
			SbUtil.Meter.spend(120);
			int g = 0, f = 0;
			switch (BlockTable.BLOCKS.get(b).tint()) {
				case 1 -> g = grass & 0xF0F0F0;
				case 2 -> f = foliage & 0xF0F0F0;
				default -> {
				}
			}
			KindE e = new KindE(b, g, f);
			int i = kinds.indexOf(e);
			if (i >= 0) {
				return i + 1;
			}
			if (kinds.size() >= LF_NK) {
				return LF_NK;
			}
			kinds.add(e);
			return kinds.size();
		}

		void bound() {
			int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, 0, 0, 0};
			SbUtil.Meter.spend(4L * grid.length);
			for (int j = 0; j < LF_NY; j++) {
				for (int k = 0; k < LF_N; k++) {
					for (int i = 0; i < LF_N; i++) {
						if (grid[at(i, j, k)] != 0) {
							b = new int[] {Math.min(b[0], i), Math.min(b[1], j), Math.min(b[2], k), Math.max(b[3], i + 1), Math.max(b[4], j + 1), Math.max(b[5], k + 1)};
						}
					}
				}
			}
			bounds = b[0] == Integer.MAX_VALUE ? new int[6] : b;
		}

		/** The middle of its cells (from the target's ground point at height `gy`), and its top and bottom over and under it: {x, y, z, top, bot}. */
		double[] pivot(int gy) {
			double[] s = new double[3];
			double n = 0.0;
			double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
			SbUtil.Meter.spend(3L * grid.length);
			for (int j = bounds[1]; j < bounds[4]; j++) {
				for (int k = bounds[2]; k < bounds[5]; k++) {
					for (int i = bounds[0]; i < bounds[3]; i++) {
						if (grid[at(i, j, k)] != 0) {
							double[] c = rel(i, j, k, gy);
							for (int q = 0; q < 3; q++) {
								s[q] += c[q];
							}
							n += 1.0;
							lo = Math.min(lo, c[1] - 0.5);
							hi = Math.max(hi, c[1] + 0.5);
						}
					}
				}
			}
			if (n == 0.0) {
				return new double[] {0.0, -4.0, 0.0, 1.0, 1.0};
			}
			double[] p = {s[0] / n, s[1] / n, s[2] / n};
			return new double[] {p[0], p[1], p[2], hi - p[1], p[1] - lo};
		}

		/** Cell (i, j, k)'s middle, from the target's ground point. */
		double[] rel(int i, int j, int k, int gy) {
			return new double[] {i - (double) LF_H, (double) (y0 + j - gy) + 0.5, k - (double) LF_H};
		}
	}

	/** The island from the land as read (`a`, the columns asked in `cols` order), round the target's block (bx, by, bz). */
	static Island islandFrom(Columns.Answer a, int bx, int by, int bz, int seed) {
		KindOf[] kinds = SbCol.kinds(a.palette());
		SbUtil.Meter.spend(3_000L * a.palette().size() + 400L * a.count());
		int[] known = new int[a.palette().size()];
		for (int i = 0; i < known.length; i++) {
			known[i] = BlockTable.index(a.palette().get(i));
		}
		boolean[] bedrock = new boolean[known.length];
		for (int i = 0; i < known.length; i++) {
			bedrock[i] = a.palette().get(i).contains("bedrock");
		}
		record C(int dx, int dz, int base, int g, int i) {}
		List<C> cols = new ArrayList<>();
		for (int i = 0; i < a.count(); i++) {
			if (!a.known(i)) {
				continue;
			}
			int base = a.surface(i) - a.below();
			int per = a.per();
			SbUtil.Meter.spend(20L * per);
			int gj = -1;
			for (int j = per - 1; j >= 0; j--) {
				int pi = a.block(i, j);
				if (base + j <= by + 10 && pi < kinds.length && kinds[pi].kind() == Kind.GROUND) {
					gj = j;
					break;
				}
			}
			if (gj >= 0) {
				cols.add(new C(a.x(i) - bx, a.z(i) - bz, base, base + gj, i));
			}
		}
		C mid = null;
		for (C c : cols) {
			if (mid == null || c.dx() * c.dx() + c.dz() * c.dz() < mid.dx() * mid.dx() + mid.dz() * mid.dz()) {
				mid = c;
			}
		}
		if (mid == null) {
			return null;
		}
		int[] tints = SbPlan.tints.apply(a, mid.i());
		int grass = tints[0], foliage = tints[1];
		Island isl = new Island();
		Integer low = null;
		for (C c : cols) {
			int d = depthAt(seed, c.dx(), c.dz());
			if (d >= 0) {
				int v = c.g() - d + 1;
				low = low == null ? v : Math.min(low, v);
			}
		}
		if (low == null) {
			return null;
		}
		isl.y0 = low;
		int dirt = BlockTable.index("minecraft:dirt");
		java.util.function.Predicate<int[]> put = e -> {
			int dx = e[0], dz = e[1], y = e[2], p = e[3];
			int i = dx + LF_H, k = dz + LF_H, j = y - isl.y0;
			if (i < 0 || i >= LF_N || k < 0 || k >= LF_N || j < 0 || j >= LF_NY) {
				return false;
			}
			int b = known[p] >= 0 ? known[p] : Math.max(dirt, 0);
			int v = isl.kindOf(b, grass, foliage);
			isl.grid[Island.at(i, j, k)] = (byte) v;
			return true;
		};
		List<int[]> trees = new ArrayList<>();
		for (C c : cols) {
			int d = depthAt(seed, c.dx(), c.dz());
			if (d < 0) {
				continue;
			}
			int from = c.g() - d + 1;
			int[] run = null;
			for (int j = 0; j < a.per(); j++) {
				int y = c.base() + j;
				if (y < from) {
					continue;
				}
				int p = a.block(c.i(), j);
				Kind k = p < kinds.length ? kinds[p].kind() : Kind.AIR;
				if (bedrock[p]) {
					run = null;
					continue;
				}
				if (k == Kind.AIR || k == Kind.FLUID) {
					if (run != null) {
						isl.runs.add(new int[] {c.dx() + bx, c.dz() + bz, run[0], run[1]});
						run = null;
					}
					continue;
				}
				if (!put.test(new int[] {c.dx(), c.dz(), y, p})) {
					if (run != null) {
						isl.runs.add(new int[] {c.dx() + bx, c.dz() + bz, run[0], run[1]});
						run = null;
					}
					continue;
				}
				if ((k == Kind.LOG || k == Kind.LEAVES) && y > c.g()) {
					trees.add(new int[] {c.dx(), y, c.dz()});
				}
				run = run == null ? new int[] {y, y} : new int[] {run[0], y};
			}
			if (run != null) {
				isl.runs.add(new int[] {c.dx() + bx, c.dz() + bz, run[0], run[1]});
			}
		}
		if (!trees.isEmpty()) {
			Set<Long> seen = new HashSet<>();
			for (int[] t : trees) {
				seen.add(((long) t[0] << 40) ^ ((long) t[1] << 20) ^ (t[2] & 0xFFFFFL));
			}
			for (C c : cols) {
				if (depthAt(seed, c.dx(), c.dz()) >= 0) {
					continue;
				}
				double x = c.dx(), z = c.dz();
				if (Math.hypot(x, z) > lfRim(seed, Math.atan2(z, x)) + LF_CANOPY) {
					continue;
				}
				for (int j = 0; j < a.per(); j++) {
					int y = c.base() + j;
					int p = a.block(c.i(), j);
					if (y <= c.g() + 1 || p >= kinds.length || kinds[p].kind() != Kind.LEAVES) {
						continue;
					}
					SbUtil.Meter.spend(400);
					boolean near = false;
					for (int[] t : trees) {
						if (Math.abs(t[0] - c.dx()) + Math.abs(t[1] - y) + Math.abs(t[2] - c.dz()) <= 3) {
							near = true;
							break;
						}
					}
					if (near && put.test(new int[] {c.dx(), c.dz(), y, p})) {
						isl.runs.add(new int[] {c.dx() + bx, c.dz() + bz, y, y});
					}
				}
			}
		}
		isl.bound();
		if (isl.bounds[3] == 0) {
			return null;
		}
		isl.real = true;
		return isl;
	}

	/** An island made up where the land never answered: grass on dirt on stone, a few flowers. */
	static Island islandMadeUp(int seed, int gy) {
		Island isl = new Island();
		isl.y0 = gy - (int) LF_DEEP - 3;
		String[] names = {"minecraft:grass_block", "minecraft:dirt", "minecraft:stone", "minecraft:short_grass", "minecraft:dandelion", "minecraft:poppy", "minecraft:gravel"};
		int[] ids = new int[names.length];
		for (int i = 0; i < ids.length; i++) {
			ids[i] = Math.max(BlockTable.index(names[i]), 0);
		}
		for (int dz = -LF_H; dz < LF_H; dz++) {
			for (int dx = -LF_H; dx < LF_H; dx++) {
				int d = depthAt(seed, dx, dz);
				if (d < 0) {
					continue;
				}
				double h = mh((dx & 0xffff) | (dz << 16), seed, 0x1f6);
				for (int y = gy - d; y < gy; y++) {
					int b = y == gy - 1 ? 0 : y >= gy - 4 ? 1 : h > 0.85 && y < gy - 6 ? 6 : 2;
					int v = isl.kindOf(ids[b], 0, 0);
					isl.grid[Island.at(dx + LF_H, y - isl.y0, dz + LF_H)] = (byte) v;
				}
				if (h < 0.22) {
					int b = h < 0.04 ? 4 : h < 0.07 ? 5 : 3;
					int v = isl.kindOf(ids[b], 0, 0);
					isl.grid[Island.at(dx + LF_H, gy - isl.y0, dz + LF_H)] = (byte) v;
				}
			}
		}
		isl.bound();
		return isl;
	}

	// ---- its way up ----

	static double[] qmul(double[] a, double[] b) {
		return new double[] {
			a[3] * b[0] + b[3] * a[0] + a[1] * b[2] - a[2] * b[1],
			a[3] * b[1] + b[3] * a[1] + a[2] * b[0] - a[0] * b[2],
			a[3] * b[2] + b[3] * a[2] + a[0] * b[1] - a[1] * b[0],
			a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2]};
	}

	static double[] qaxis(double[] ax, double ang) {
		double s = Math.sin(0.5 * ang);
		return new double[] {ax[0] * s, ax[1] * s, ax[2] * s, Math.cos(0.5 * ang)};
	}

	static double[] qrot(double[] q, double[] v) {
		double[] t = {2.0 * (q[1] * v[2] - q[2] * v[1]), 2.0 * (q[2] * v[0] - q[0] * v[2]), 2.0 * (q[0] * v[1] - q[1] * v[0])};
		return new double[] {
			v[0] + q[3] * t[0] + q[1] * t[2] - q[2] * t[1],
			v[1] + q[3] * t[1] + q[2] * t[0] - q[0] * t[2],
			v[2] + q[3] * t[2] + q[0] * t[1] - q[1] * t[0]};
	}

	private static final double LF_STEP = 1.0 / 200.0;
	private static final double LF_WAY_END = 7.0;

	private static double hangV(double t) {
		double tear = LF_TEAR;
		double lurch = 14.0 * smooth(tear, tear + 0.05, t) * (t > tear + 0.06 ? Math.exp(-(t - tear - 0.06) / 0.12) : 1.0);
		return lurch + (5.0 * smooth(tear + 0.02, 0.9, t) + 14.0 * smooth(1.0, 2.2, t)) * (1.0 - smooth(2.8, 3.8, t));
	}

	private static double climbV(double t) {
		double u = (t - LF_CLIMB) / (double) (LF_TOUCH - LF_CLIMB);
		return u <= 0.0 || u >= 1.0 ? 0.0 : Math.pow(u, 2.4) * Math.pow(1.0 - u, 1.7);
	}

	private static double sinkV(double t) {
		return smooth(4.0, 4.25, t) * (1.0 - smooth(4.55, 6.3, t));
	}

	private static double integral(DoubleUnaryOperator f, double a, double b) {
		int n = 400;
		double h = (b - a) / n;
		SbUtil.Meter.spend(n * 60L);
		double s = 0.0;
		for (int i = 0; i < n; i++) {
			s += f.applyAsDouble(a + (i + 0.5) * h);
		}
		return s * h;
	}

	/** The island's way: its pivot (from the target's ground point) and its turn at `t`. */
	static final class Way {
		final double[] piv;
		final double top, bot;
		final int seed;
		final double climb, sink;
		final double[] ys, yaw;

		Way(double[] piv, double top, double bot, int seed) {
			this.piv = piv;
			this.top = top;
			this.bot = bot;
			this.seed = seed;
			double tear = LF_TEAR, touch = LF_TOUCH, inn = LF_IN;
			double y = SbMesh.SB_H - top - piv[1];
			sink = (top + bot + 1.0) / integral(SbLift::sinkV, touch, inn);
			climb = (y - integral(SbLift::hangV, tear, touch) - sink * integral(SbLift::sinkV, 4.0, touch)) / integral(SbLift::climbV, LF_CLIMB, touch);
			int n = (int) (LF_WAY_END / LF_STEP) + 1;
			SbUtil.Meter.spend(n * 400L);
			ys = new double[n];
			yaw = new double[n];
			DoubleUnaryOperator spin = u -> Math.max(0.4 * smooth(0.7, 2.0, u) + 0.5 * smooth(2.4, 3.8, u) - 0.9 * smooth(4.2, 5.4, u), 0.0);
			for (int i = 1; i < n; i++) {
				double t = (i - 0.5) * LF_STEP;
				double v = 0.0, w = 0.0;
				if (!(t < tear)) {
					v = hangV(t) + climb * climbV(t) + sink * sinkV(t);
					w = spin.applyAsDouble(t);
				}
				ys[i] = ys[i - 1] + v * LF_STEP;
				yaw[i] = yaw[i - 1] + w * LF_STEP;
			}
		}

		private static double table(double[] v, double t) {
			double x = RustMath.maxMin(t / LF_STEP, 0.0, v.length - 1);
			int i = Math.min((int) Math.floor(x), v.length - 2);
			return v[i] + (v[i + 1] - v[i]) * (x - i);
		}

		double rise(double t) {
			return table(ys, t);
		}

		/** Its pivot at `t`. */
		double[] at(double t) {
			double a0 = TAU * mh(2, seed, 0x1f7);
			double hang = smooth(LF_TEAR, 1.4, t) * (1.0 - smooth(2.2, 3.4, t));
			double wx = hang * 1.1 * Math.cos(a0 + 0.9 * t);
			double wz = hang * 1.1 * Math.sin(a0 + 0.9 * t);
			double home = 1.0 - smooth(2.0, 3.6, t);
			return new double[] {piv[0] * home + wx, piv[1] + rise(t), piv[2] * home + wz};
		}

		/** Its turn at `t` (x, y, z, w). */
		double[] turn(double t) {
			int s = seed;
			double lurch = 0.06 * smooth(LF_TEAR, 0.75, t) * (1.0 - 0.6 * smooth(0.75, 1.2, t));
			double hang = 0.1 * smooth(0.8, 2.0, t) + 0.05 * Math.sin(TAU * (t - 0.8) / 2.6) * smooth(0.8, 1.4, t);
			double climbT = 0.2 * smooth(2.0, 3.8, t);
			double ease = 1.0 - 0.6 * smooth(LF_TOUCH, (double) LF_IN + 0.3, t);
			double tilt = (lurch + hang + climbT) * ease;
			double bear = TAU * mh(3, s, 0x1f8) + 0.5 * smooth(0.8, 5.0, t) * (t - 0.8);
			double[] axis = {Math.cos(bear), 0.0, Math.sin(bear)};
			double spinDir = mh(4, s, 0x1f9) < 0.5 ? -1.0 : 1.0;
			double yw = table(yaw, t);
			return qmul(qaxis(axis, tilt), qaxis(new double[] {0.0, 1.0, 0.0}, spinDir * yw));
		}

		/** Where a point of it at rest (from the target's ground point) is at `t`. */
		double[] place(double[] p, double t) {
			double[] c = at(t);
			double[] r = qrot(turn(t), new double[] {p[0] - piv[0], p[1] - piv[1], p[2] - piv[2]});
			return new double[] {c[0] + r[0], c[1] + r[1], c[2] + r[2]};
		}
	}

	/** A bit that falls off the island: when, where at rest, its kind (the grid's number), its size, its fling. */
	record Bit(float t, double[] p, int kind, double size, double fling, double speed) {
		/** Where it comes off the island and how fast it is going then: {x, y, z, vx, vy, vz}. */
		double[] off(Way way) {
			double tt = t;
			double[] pl = way.place(p, tt);
			double[] a = way.place(p, tt - 0.02), b = way.place(p, tt + 0.02);
			double k = 0.7;
			return new double[] {pl[0], pl[1], pl[2], (b[0] - a[0]) / 0.04 * k + Math.cos(fling) * speed, (b[1] - a[1]) / 0.04 * k,
				(b[2] - a[2]) / 0.04 * k + Math.sin(fling) * speed};
		}
	}

	/** What falls off it: from its rim as it tears free, then from its underside as it rises. */
	static List<Bit> fallBits(Island isl, int gy, int seed) {
		int[] b = isl.bounds;
		List<double[]> under = new ArrayList<>();
		SbUtil.Meter.spend(30L * LF_N * LF_N * LF_NY);
		for (int k = b[2]; k < b[5]; k++) {
			for (int i = b[0]; i < b[3]; i++) {
				int jj = -1;
				for (int j = b[1]; j < b[4]; j++) {
					if (isl.cell(i, j, k) != 0) {
						jj = j;
						break;
					}
				}
				if (jj >= 0) {
					double[] c = isl.rel(i, jj, k, gy);
					under.add(new double[] {c[0], c[1] - 0.5, c[2], isl.cell(i, jj, k), Math.hypot(c[0], c[2])});
				}
			}
		}
		if (under.isEmpty()) {
			return new ArrayList<>();
		}
		Rng rng = new Rng((seed & 0xFFFFFFFFL) ^ 0x1fb175L);
		List<double[]> rim = new ArrayList<>();
		for (double[] u : under) {
			if (u[4] > LF_R * 0.7) {
				rim.add(u);
			}
		}
		if (rim.isEmpty()) {
			rim = under;
		}
		List<Bit> out = new ArrayList<>(LF_NB);
		for (int n = 0; n < LF_NB; n++) {
			boolean tear = n < 14;
			float t = tear ? LF_TEAR + 0.02f + 0.5f * (n / 14.0f) + 0.06f * (float) rng.next()
					: LF_TEAR + 0.6f + 3.0f * (float) Math.pow((n - 14) / (double) (LF_NB - 14), 1.3) + 0.08f * (float) rng.next();
			double[] src = tear ? rim.get((int) (rng.next() * rim.size()) % rim.size()) : under.get((int) (rng.next() * under.size()) % under.size());
			double[] p = tear ? new double[] {src[0], src[1] + 0.5 + 2.0 * rng.next(), src[2]} : new double[] {src[0], src[1], src[2]};
			double size = n < LF_REAL || rng.next() < 0.2 ? 1.0 : 0.3 + 0.4 * rng.next();
			double fling = Math.atan2(src[2], src[0]) + 0.8 * (rng.next() - 0.5);
			out.add(new Bit(t, p, (int) src[3], size, fling, 0.6 + 2.2 * rng.next()));
		}
		return out;
	}

	/** A bit of the rim that lifts after it and circles it. */
	record Orbiter(float t, double bear, double ground, double r, double h, double w, int kind, double size) {}

	private static List<Orbiter> orbiters(Island isl, int seed, DoubleUnaryOperator ground) {
		Rng rng = new Rng((seed & 0xFFFFFFFFL) ^ 0x1f0b17L);
		List<Integer> ks = new ArrayList<>();
		for (int n = 0; n < isl.kinds.size(); n++) {
			if (BlockTable.BLOCKS.get(isl.kinds.get(n).b()).cls() == 2) {
				ks.add(n + 1);
			}
		}
		if (ks.isEmpty()) {
			ks.add(1);
		}
		double dir = mh(4, seed, 0x1f9) < 0.5 ? -1.0 : 1.0;
		List<Orbiter> out = new ArrayList<>();
		for (int n = 0; n < LF_NO; n++) {
			double bear = TAU * (n + 0.6 * rng.next()) / LF_NO;
			float t = LF_TEAR + 0.08f + 1.1f * (float) rng.next();
			double g = ground.applyAsDouble(bear);
			double r = lfRim(seed, bear) + 2.5 + 6.0 * rng.next();
			double h = -5.0 + 8.0 * rng.next();
			double w = dir * (0.55 + 0.6 * rng.next());
			int kind = ks.get((int) (rng.next() * ks.size()) % ks.size());
			double size = 0.3 + 0.55 * Math.pow(rng.next(), 1.5);
			out.add(new Orbiter(t, bear, g, r, h, w, kind, size));
		}
		return out;
	}

	/** The pass's words for the island (from SB_LF; the rim's included). */
	static int[] lfWords(Island isl, Way way, List<Bit> bitsL, List<Orbiter> orb, int gy, int seed, boolean cut, int real) {
		int[] w = new int[LF_WORDS - SB_LF];
		int[] b = isl.bounds;
		w[0] = bits(isl.real ? 1.0 : 2.0);
		w[1] = bits(isl.kinds.size());
		w[2] = bits(cut ? 1.0 : 0.0);
		w[3] = bits(way.top + way.bot);
		double[] g0 = {-(double) LF_H - 0.5, isl.y0 - gy, -(double) LF_H - 0.5};
		for (int q = 0; q < 3; q++) {
			w[4 + q] = bits(g0[q]);
			w[7 + q] = bits(way.piv[q]);
		}
		for (int q = 0; q < 6; q++) {
			w[10 + q] = bits(b[q]);
		}
		w[16] = bits(way.top);
		double reach = 0.0;
		int[][] corners = {{b[0], b[1], b[2]}, {b[3], b[4], b[5]}, {b[0], b[4], b[5]}, {b[3], b[1], b[2]}, {b[0], b[1], b[5]}, {b[3], b[4], b[2]},
			{b[0], b[4], b[2]}, {b[3], b[1], b[5]}};
		for (int[] c : corners) {
			double[] p = {g0[0] + c[0], g0[1] + c[1], g0[2] + c[2]};
			reach = Math.max(reach, Math.sqrt(Math.pow(p[0] - way.piv[0], 2) + Math.pow(p[1] - way.piv[1], 2) + Math.pow(p[2] - way.piv[2], 2)));
		}
		w[17] = bits(reach);
		w[18] = bits(bitsL.size());
		w[19] = bits(orb.size());
		w[20] = bits(real);
		w[21] = bits(way.bot);
		for (int k = 0; k < LF_NRIM; k++) {
			w[LF_RIM - SB_LF + k] = bits(rimAt(seed, k));
		}
		SbUtil.Meter.spend(LF_NP * 6_000L);
		for (int n = 0; n < LF_NP; n++) {
			double t = n * LF_DT;
			double[] c = way.at(t);
			double[] q = way.turn(t);
			int at = LF_PATH - SB_LF + n * LF_PW;
			for (int k = 0; k < 3; k++) {
				w[at + k] = bits(c[k]);
			}
			for (int k = 0; k < 4; k++) {
				w[at + 3 + k] = bits(q[k]);
			}
		}
		for (int n = 0; n < Math.min(bitsL.size(), LF_NB); n++) {
			Bit bt = bitsL.get(n);
			int at = LF_BITS - SB_LF + n * LF_BW;
			double[] pv = bt.off(way);
			w[at] = bits((double) bt.t());
			for (int k = 0; k < 3; k++) {
				w[at + 1 + k] = bits(pv[k]);
				w[at + 4 + k] = bits(pv[3 + k]);
			}
			w[at + 7] = bits(bt.kind());
			w[at + 8] = bits(bt.size());
			w[at + 9] = bits(bt.fling() * 1.7 + 0.4);
			w[at + 10] = bits(2.0 + 3.0 * bt.speed());
		}
		for (int n = 0; n < Math.min(orb.size(), LF_NO); n++) {
			Orbiter ob = orb.get(n);
			int at = LF_ORB - SB_LF + n * LF_OW;
			double[] v = {ob.t(), ob.bear(), ob.ground(), ob.r(), ob.h(), ob.w(), ob.kind(), ob.size()};
			for (int k = 0; k < LF_OW; k++) {
				w[at + k] = bits(v[k]);
			}
		}
		SbUtil.Meter.spend(isl.kinds.size() * 60_000L);
		for (int n = 0; n < isl.kinds.size(); n++) {
			KindE e = isl.kinds.get(n);
			int at = LF_PAL - SB_LF + n * LF_KW;
			int[] k = BlockTable.words(e.b(), e.grass(), e.foliage());
			if (BlockTable.BLOCKS.get(e.b()).cls() == 5) {
				// (no textures known: its colour, as a plant, drawn as crossed planes)
				SbUtil.Meter.spend(40_000);
				k[1] |= 1 << 31;
				k[2] = 0;
				k[3] = 0;
				k[4] = 1 | 2 << 2 | 2 << 4 | 1 << 6 | 1 << 8;
			}
			System.arraycopy(k, 0, w, at, LF_KW);
		}
		SbUtil.Meter.spend(isl.grid.length * 2L);
		for (int n = 0; n < isl.grid.length; n++) {
			w[LF_GRID - SB_LF + n / 4] |= (isl.grid[n] & 0xFF) << (8 * (n % 4));
		}
		return w;
	}

	// ---- the plan ----

	/** The columns read for it: the disc and its canopy's reach round it (x, z, x, z, ...). */
	static int[] lfColumns(int bx, int bz) {
		double r = LF_R * 1.25 + LF_CANOPY + 1.0;
		int n = (int) Math.ceil(r);
		List<Integer> out = new ArrayList<>();
		for (int dz = -n; dz <= n; dz++) {
			for (int dx = -n; dx <= n; dx++) {
				if (Math.hypot(dx, dz) <= r && dx >= -LF_H && dx < LF_H && dz >= -LF_H && dz < LF_H) {
					out.add(bx + dx);
					out.add(bz + dz);
				}
			}
		}
		int[] a = new int[out.size()];
		for (int i = 0; i < a.length; i++) {
			a[i] = out.get(i);
		}
		return a;
	}

	/** The lift's part of the plan: the land read as it fires, the island's table once it is, its blocks taken out at LF_CUT, what falls off it, the dust, the jolts. */
	static void plan(Plan p, int seed, boolean terrain, double[] me) {
		int bx = p.bx, by = p.by, bz = p.bz;
		int gy = by + 1;
		double cx = bx + 0.5, cz = bz + 0.5;
		int[] rim = new int[LF_NRIM];
		for (int k = 0; k < LF_NRIM; k++) {
			rim[k] = bits(rimAt(seed, k));
		}
		p.act(0.05f, new Plan.Words(LF_RIM, rim));
		int tag = Columns.newTag();
		p.act(0.0f, new Plan.Read(tag, lfColumns(bx, bz), LF_BELOW, 0));
		SbUtil.later(p, 0.1f, q -> waitForLand(q, tag, seed, terrain, me, 0.1f));

		double dist = Math.sqrt(me[0] * me[0] + me[1] * me[1] + me[2] * me[2]);
		float near = (float) RustMath.maxMin(1.4 / (1.0 + dist / 45.0), 0.0, 1.0);
		for (int n = 0; n < 6; n++) {
			p.shake(LF_RING + 0.08f * n, (0.12f + 0.05f * n) * near, 0.12f);
		}
		p.shake(LF_TEAR, 0.55f * near + 0.05f, 0.4f);
		p.shake(LF_STAR, 0.12f, 0.2f);
		float[][] ks = {{7.55f, 0.08f}, {7.95f, 0.1f}, {8.3f, 0.1f}, {8.8f, 0.14f}, {8.9f, 0.18f}};
		for (float[] k : ks) {
			p.shake(k[0], k[1], 0.25f);
		}
		double y = gy;
		double r8 = LF_R * 0.8;
		for (int n = 0; n < 4; n++) {
			SbUtil.at(p, LF_RING + 0.12f * n, "particle minecraft:block{block_state:\"minecraft:dirt\"} " + RustMath.fmt(cx, 1) + " " + RustMath.fmt(y + 0.2, 1) + " "
					+ RustMath.fmt(cz, 1) + " " + RustMath.fmt(r8, 1) + " 0.2 " + RustMath.fmt(r8, 1) + " 0.05 40 force");
		}
		SbUtil.at(p, LF_TEAR, "particle minecraft:block{block_state:\"minecraft:dirt\"} " + RustMath.fmt(cx, 1) + " " + RustMath.fmt(y + 0.5, 1) + " " + RustMath.fmt(cz, 1) + " "
				+ RustMath.fmt(LF_R, 1) + " 1.0 " + RustMath.fmt(LF_R, 1) + " 0.3 300 force");
		SbUtil.at(p, LF_TEAR + 0.05f, "particle minecraft:poof " + RustMath.fmt(cx, 1) + " " + RustMath.fmt(y + 0.4, 1) + " " + RustMath.fmt(cz, 1) + " "
				+ RustMath.fmt(LF_R + 1.0, 1) + " 0.4 " + RustMath.fmt(LF_R + 1.0, 1) + " 0.08 80 force");
	}

	private static void waitForLand(Plan q, int tag, int seed, boolean terrain, double[] me, float at) {
		float now = at;
		int bx = q.bx, by = q.by, bz = q.bz;
		Columns.Answer got = Columns.get(tag);
		// (it waits for the land until a little past the cut (0.5.17): a server taking the strike's forceloads in can answer a few
		// ticks late, and the cut goes in as the answer does, up to LF_CUT + 0.3 (`cut` below); after, it makes one up)
		if (got == null && now < LF_CUT + 0.25f) {
			float t = now + 0.05f;
			SbUtil.later(q, t, qq -> waitForLand(qq, tag, seed, terrain, me, t));
			return;
		}
		Columns.take(tag);
		Island isl = got == null ? null : islandFrom(got, bx, by, bz, seed);
		boolean madeUp = isl == null;
		if (isl == null) {
			isl = islandMadeUp(seed, by + 1);
		}
		boolean cut = terrain && !madeUp && now <= LF_CUT + 0.3f;
		liftOut(q, isl, seed, cut, now);
		int blocks = 0;
		for (byte c : isl.grid) {
			if (c != 0) {
				blocks++;
			}
		}
		String what = madeUp ? "made up (the land never answered)" : cut ? "taken out of the land" : "drawn, the land left alone";
		SbPlan.log("skybreak: the island, " + blocks + " blocks of " + isl.kinds.size() + " kinds, " + what);
	}

	/** The island in: its words, its blocks out of the world, what falls off it for real, the dust under it. */
	private static void liftOut(Plan q, Island isl, int seed, boolean cut, float now) {
		int bx = q.bx, by = q.by, bz = q.bz;
		int gy = by + 1;
		double cx = bx + 0.5, cz = bz + 0.5;
		double[] pv = isl.pivot(gy);
		double[] piv = {pv[0], pv[1], pv[2]};
		double top = pv[3], bot = pv[4];
		Way way = new Way(piv, top, bot, seed);
		List<Bit> bitsL = fallBits(isl, gy, seed);
		DoubleUnaryOperator ground = a -> {
			double r = lfRim(seed, a) - 1.5;
			int i = (int) RustMath.round(r * Math.cos(a)) + LF_H, k = (int) RustMath.round(r * Math.sin(a)) + LF_H;
			if (i < 0 || i >= LF_N || k < 0 || k >= LF_N) {
				return 0.0;
			}
			for (int j = LF_NY - 1; j >= 0; j--) {
				int c = isl.cell(i, j, k);
				if (c != 0 && c - 1 < isl.kinds.size() && BlockTable.BLOCKS.get(isl.kinds.get(c - 1).b()).cls() == 2) {
					return isl.rel(i, j, k, gy)[1] + 0.5;
				}
			}
			return 0.0;
		};
		List<Orbiter> orb = orbiters(isl, seed, ground);
		int real = cut ? Math.min(LF_REAL, bitsL.size()) : 0;
		int[] words = lfWords(isl, way, bitsL, orb, gy, seed, cut, real);
		q.act(now, new Plan.Words(SB_LF, words));
		if (!cut) {
			return;
		}
		Blocks b = new Blocks();
		for (int[] r : isl.runs) {
			SbUtil.run(b, r[0], r[1], r[2], r[3], "minecraft:air");
		}
		q.act(LF_CUT, new Plan.Edit(b));
		for (int n = 0; n < Math.min(real, bitsL.size()); n++) {
			Bit bt = bitsL.get(n);
			int k = isl.kinds.get(bt.kind() - 1).b();
			String name = BlockTable.BLOCKS.get(k).name();
			if (BlockTable.BLOCKS.get(k).cls() != 2) {
				continue;
			}
			double[] ov = bt.off(way);
			double vx = ov[3] / 20.0, vy = ov[4] / 20.0, vz = ov[5] / 20.0;
			String keep = n % 2 == 0 ? "" : ",CancelDrop:1b";
			q.at(bt.t(), "summon minecraft:falling_block " + RustMath.fmt(cx + ov[0], 2) + " " + RustMath.fmt(gy + ov[1] - 0.5, 2) + " " + RustMath.fmt(cz + ov[2], 2)
					+ " {BlockState:" + Plan.fallingState(name) + ",Time:1,DropItem:0b" + keep + ",Motion:[" + RustMath.fmt(vx, 3) + "d," + RustMath.fmt(vy, 3) + "d,"
					+ RustMath.fmt(vz, 3) + "d]}");
		}
		float t = LF_TEAR + 0.15f;
		while (t < 2.4f) {
			double[] c = way.at(t);
			double yb = gy + c[1] - bot - 1.0;
			q.at(t, "particle minecraft:falling_dust{block_state:\"minecraft:dirt\"} " + RustMath.fmt(cx + c[0], 1) + " " + RustMath.fmt(yb, 1) + " "
					+ RustMath.fmt(cz + c[2], 1) + " 3.5 0.6 3.5 0 30 force");
			SbUtil.Meter.spend(2_500);
			t += 0.15f;
		}
	}
}
