package dev.orbital.supervolcano;

import static dev.orbital.util.RustMath.bits;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.smooth;

import dev.orbital.Plan;
import dev.orbital.sinkhole.ShMats;
import dev.orbital.sinkhole.ShMats.Class;
import dev.orbital.sinkhole.ShMats.Mat;
import dev.orbital.supervolcano.VcSlab.Rock;
import dev.orbital.supervolcano.VcSlab.RockCol;
import dev.orbital.supervolcano.VcSlab.Site;
import dev.orbital.supervolcano.VcSlab.Slab;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The Supervolcano's mount (vc_mount.rs): the land swelling into a dome some 800 across and 225 high (VC_SWELL to VC_HUSH), then
 * bursting (VC_ERUPT). Nothing of it is real: the pass draws it (volcano_mount.wgsl) over the real land on the land's own heights
 * and colours. What the pass reads is everything from VM_BASE (keep in step with the shader's VM_*); the columns run from the
 * vent's less VM_HALF, every VM_STEP, x then z. The field is worked out in `Geo`, the land read in stages, the plates' words
 * and the plates that come down as real land (VcLodge) made after it.
 *
 * Deviation: the pass's head word `facing.cos()` and `.sin()` are the Rust's f32 functions; here the f32 of the f64 StrictMath
 * value (an ulp may differ). The test-only `table` helpers are not ported.
 */
public final class VcMount {
	private VcMount() {}

	static final double TAU = 2.0 * Math.PI;
	static final double PI = Math.PI;
	public static final int VM_BASE = 65_536;
	public static final int VM_HALF = 480;
	public static final int VM_STEP = 4;
	public static final int VM_GW = 241;
	static final int VM_COLS = VM_GW * VM_GW;
	static final int VM_TC = 16;
	static final int VM_TN = 15;
	static final int VM_TILE = VM_BASE + 16;
	static final int VM_SHARD = VM_BASE + 512;
	public static final int VM_SHARDS = 56;
	static final int VM_SW = 26;
	static final int VM_FOUNT = VM_BASE + 2200;
	public static final int VM_FOUNTS = 44;
	static final int VM_BOULD = VM_BASE + 2800;
	public static final int VM_BOULDS = 40;
	static final int VM_BW = 16;
	public static final int VM_PLATE = VM_BASE + 3500;
	public static final int VM_PW = 16;
	public static final int VM_FLY = 95;
	public static final int VM_FLT = VM_BASE + 6200;
	static final int VM_SLAB = VM_BASE + 6600;
	public static final int VM_W0 = VM_BASE + 8192;
	static final int VM_W1 = VM_W0 + VM_COLS;
	public static final int VM_W2 = VM_W1 + VM_COLS;
	static final double VM_RAD = 400.0;
	static final double VM_H = 285.0;
	static final double VC_SWELL = VolcanoPlan.VC_SWELL;
	static final double VC_HUSH = VolcanoPlan.VC_HUSH;
	static final int READ_BELOW = 12;
	static final int READ_ABOVE = 1;
	static final int PER_STAGE = 2_400;
	static final int PACK_COLS = 8_000;
	static final int READ_COLS = 8_000;
	static final int VM_TAB = 1 << 12;

	static float[] vmTab(int seed) {
		float[] t = new float[VM_TAB];
		for (int i = 0; i < VM_TAB; i++) {
			t[i] = (float) mh(i, seed, 0x6d);
		}
		return t;
	}

	static final class Plate {
		double x, z, s, gx, gz;
		int phase;
	}

	static final class Ring {
		final double r0, r1;
		final int n, first;

		Ring(double r0, double r1, int n, int first) {
			this.r0 = r0;
			this.r1 = r1;
			this.n = n;
			this.first = first;
		}
	}

	/** A column of rock thrust up through the land: a tapered prism with five straight sides, leaning, its top broken. */
	public static final class Shard {
		public double t0, h, x, z, rad;
		public double[] lean = new double[2];
		public double[] tilt = new double[2];
		public double[][] face = new double[5][2];
	}

	/** A burst of lava from a crack. */
	static final class Fount {
		double x, z, land, p, t0, dur, h, seed;
	}

	/** A column of the field. */
	public static final class Cell {
		public double p, d, d2;
		public int plate, phase;
	}

	/** The dome and how it breaks, for a seed. */
	public static final class Geo {
		final int seed;
		final double facing;
		final float[] tab;
		final double[] radii = new double[513];
		final List<Ring> rings = new ArrayList<>();
		final List<Plate> plates = new ArrayList<>();
		public List<Shard> shards = new ArrayList<>();

		public Geo(int seed, double facing) {
			this.seed = seed;
			this.facing = facing;
			this.tab = vmTab(seed);
			double p1 = TAU * mh(2, seed, 0x700), p2 = TAU * mh(3, seed, 0x700);
			for (int i = 0; i <= 512; i++) {
				double a = -PI + TAU * (double) i / 512.0;
				radii[i] = VM_RAD * (1.0 - 0.16 * StrictMath.cos(2.0 * (a - facing)) + 0.05 * StrictMath.sin(3.0 * a + p1)
						+ 0.03 * StrictMath.sin(5.0 * a + p2));
			}
			int first = 0;
			double[][] spec = {{0.0, 80.0, 8}, {80.0, 167.0, 13}, {167.0, 260.0, 19}, {260.0, 353.0, 25}, {353.0, 453.0, 30},
					{453.0, 573.0, 34}, {573.0, 720.0, 35}};
			for (double[] s : spec) {
				rings.add(new Ring(s[0], s[1], (int) s[2], first));
				first += (int) s[2];
			}
			for (int j = 0; j < rings.size(); j++) {
				double r0 = rings.get(j).r0, r1 = rings.get(j).r1;
				int n = rings.get(j).n;
				for (int i = 0; i < n; i++) {
					int k = plates.size();
					double a = TAU * ((double) i + 0.25 + 0.5 * mh(k, seed, 0x701)) / (double) n + 0.37 * (double) j;
					double r = r0 + (r1 - r0) * (0.3 + 0.4 * mh(k, seed, 0x702));
					double x = r * StrictMath.cos(a), z = r * StrictMath.sin(a);
					double s = dome(x, z);
					double e = 16.0;
					double gx = (dome(x + e, z) - dome(x - e, z)) / (2.0 * e);
					double gz = (dome(x, z + e) - dome(x, z - e)) / (2.0 * e);
					double big = (mh(k, seed, 0x703) - 0.5) * 2.0;
					double heave = mh(k, seed, 0x704) < 0.14 ? 0.09 * (0.3 + s) : 0.0;
					double tilt = 0.0003 + 0.0006 * s;
					double ta = TAU * mh(k, seed, 0x705);
					Plate pl = new Plate();
					pl.x = x;
					pl.z = z;
					pl.s = s + big * (0.012 + 0.05 * s) + heave;
					pl.gx = gx + tilt * StrictMath.cos(ta) * mh(k, seed, 0x706);
					pl.gz = gz + tilt * StrictMath.sin(ta) * mh(k, seed, 0x706);
					pl.phase = (int) (mh(k, seed, 0x707) * 4.0);
					plates.add(pl);
				}
			}
			int clumps = VM_SHARDS / 4;
			List<Shard> list = new ArrayList<>();
			for (int c = 0; c < clumps; c++) {
				int k = c;
				double u = ((double) c + 0.6 * mh(k, seed, 0x710)) / (double) clumps;
				double a = TAU * (0.618_034 * (double) c + 0.2 * mh(k, seed, 0x711));
				double r = 100.0 + 250.0 * StrictMath.pow(0.2 + 0.8 * mh(k, seed, 0x712), 0.8);
				double t0 = 11.4 + 5.0 * StrictMath.pow(u, 0.8);
				double tall = (49.0 + 79.0 * StrictMath.pow(mh(k, seed, 0x713), 1.3)) * (1.0 - 0.35 * r / 330.0);
				double rad = 18.0 + 18.0 * mh(k, seed, 0x714);
				for (int b = 0; b < 4; b++) {
					final int kb = k * 7 + b;
					double oa = TAU * mh(kb, seed, 0x730);
					double o = b == 0 ? 0.0 : rad * (0.9 + 1.0 * mh(kb, seed, 0x731));
					double rot = TAU * mh(kb, seed, 0x734);
					Shard sh = new Shard();
					for (int i = 0; i < 5; i++) {
						double t = rot + (double) i * TAU / 5.0 + 0.5 * (mh(k * 13 + b + i, seed, 0x735) - 0.5);
						sh.face[i][0] = StrictMath.cos(t);
						sh.face[i][1] = StrictMath.sin(t);
					}
					double lx = StrictMath.cos(oa), lz = StrictMath.sin(oa);
					double le = b == 0 ? 0.06 * mh(kb, seed, 0x736) : 0.1 + 0.22 * mh(kb, seed, 0x736);
					double ta = TAU * mh(kb, seed, 0x737);
					sh.t0 = t0 + 0.5 * mh(kb, seed, 0x738) * (b > 0 ? 1.0 : 0.0);
					sh.h = tall * (b == 0 ? 1.0 : 0.42 + 0.46 * mh(kb, seed, 0x732));
					sh.x = r * StrictMath.cos(a) + o * StrictMath.cos(oa);
					sh.z = r * StrictMath.sin(a) + o * StrictMath.sin(oa);
					sh.rad = rad * (b == 0 ? 1.0 : 0.5 + 0.4 * mh(kb, seed, 0x733));
					sh.lean = new double[] {le * lx, le * lz};
					sh.tilt = new double[] {0.5 * StrictMath.cos(ta), 0.5 * StrictMath.sin(ta)};
					list.add(sh);
				}
			}
			list.sort((x, y) -> Double.compare(x.t0, y.t0));
			shards = list;
		}

		/** A smooth bump of noise, 0 to 1 (layer `s` of it). */
		private double vn(double x, double z, int s) {
			double i = Math.floor(x), k = Math.floor(z);
			double u = x - i, v = z - k;
			u = u * u * (3.0 - 2.0 * u);
			v = v * v * (3.0 - 2.0 * v);
			int ci = (int) i, ck = (int) k;
			double a = h(ci, ck, s), b = h(ci + 1, ck, s), c = h(ci, ck + 1, s), d = h(ci + 1, ck + 1, s);
			return (a * (1.0 - u) + b * u) * (1.0 - v) + (c * (1.0 - u) + d * u) * v;
		}

		private double h(int a, int b, int s) {
			return (double) tab[(a * 61 + b * 1021 + s * 379) & (VM_TAB - 1)];
		}

		/** The dome at (x, z) from the vent: its share of the height, 0 past its foot, about 1 at the top. */
		public double dome(double x, double z) {
			double r2 = x * x + z * z;
			if (r2 > 570.0 * 570.0) {
				return 0.0;
			}
			int ix = Math.min(Math.max((int) ((StrictMath.atan2(z, x) + PI) / TAU * 512.0), 0), 512);
			double rad = radii[ix];
			double u2 = r2 / (rad * rad);
			if (u2 >= 1.0) {
				return 0.0;
			}
			double v2 = u2 / 0.16;
			double b = 0.94 * (1.0 - u2) * (1.0 - 0.55 * u2) + (v2 < 1.0 ? 0.16 * (1.0 - v2) * (1.0 - v2) : 0.0);
			double ridges = vn(x / 227.0 + 3.3, z / 227.0, 1) - 0.5;
			double fine = vn(x / 88.0, z / 88.0 + 7.1, 2) - 0.5;
			return b * (1.0 + 0.42 * ridges + 0.17 * fine);
		}

		/** The field at column (x, z) from the vent. */
		public Cell cell(double x, double z) {
			double wx = x + 29.0 * (vn(x / 128.0, z / 128.0, 11) - 0.5) + 7.5 * (vn(x / 33.0, z / 33.0, 12) - 0.5)
					+ 2.2 * (vn(x / 11.0, z / 11.0, 15) - 0.5);
			double wz = z + 29.0 * (vn(x / 128.0 + 5.0, z / 128.0, 13) - 0.5) + 7.5 * (vn(x / 33.0, z / 33.0 + 3.0, 14) - 0.5)
					+ 2.2 * (vn(x / 11.0, z / 11.0 + 1.0, 16) - 0.5);
			double r = Math.max(Math.sqrt(wx * wx + wz * wz), 1.0);
			double ux = wx / r, uz = wz / r;
			double a = StrictMath.atan2(wz, wx);
			int j = rings.size() - 1;
			for (int q = 0; q < rings.size(); q++) {
				if (r < rings.get(q).r1) {
					j = q;
					break;
				}
			}
			double d1 = 1.0e18, d2 = 1.0e18;
			int best = 0;
			for (int q = Math.max(j - 1, 0); q < Math.min(j + 2, rings.size()); q++) {
				Ring g = rings.get(q);
				long w = (long) Math.floor(RustMath.remEuclid(a / TAU, 1.0) * (double) g.n);
				long n = g.n;
				for (int o = -3; o <= 3; o++) {
					int i = g.first + (int) Math.floorMod(w + o, n);
					Plate p = plates.get(i);
					double dx = wx - p.x, dz = wz - p.z;
					double dr = dx * ux + dz * uz;
					double dt = dz * ux - dx * uz;
					double d = Math.sqrt(0.3136 * dr * dr + dt * dt);
					if (d < d1) {
						d2 = d1;
						d1 = d;
						best = i;
					} else if (d < d2) {
						d2 = d;
					}
				}
			}
			Plate k = plates.get(best);
			double s0 = dome(x, z);
			double plane = k.s + k.gx * (x - k.x) + k.gz * (z - k.z);
			double on = smooth(0.012, 0.16, s0);
			double p = s0 + (plane - s0) * on;
			double dIn = 31.0;
			if (s0 > 0.0) {
				double cx = Math.floor(x / 46.0), cz = Math.floor(z / 46.0);
				double dn = 1.0e18, dn2 = 1.0e18, v = 0.0;
				for (int b = -1; b <= 1; b++) {
					for (int c = -1; c <= 1; c++) {
						double ci = cx + (double) b, ck = cz + (double) c;
						int id = ((int) ci * 53 + (int) ck * 907) & (VM_TAB - 4);
						double px = (ci + (double) tab[id]) * 46.0, pz = (ck + (double) tab[id + 1]) * 46.0;
						double d = Math.sqrt((x - px) * (x - px) + (z - pz) * (z - pz));
						if (d < dn) {
							dn2 = dn;
							dn = d;
							v = (double) tab[id + 2] - 0.5;
						} else if (d < dn2) {
							dn2 = d;
						}
					}
				}
				p += v * 0.03 * on * (0.4 + s0);
				dIn = 0.5 * (dn2 - dn);
			}
			Cell out = new Cell();
			out.p = p;
			out.d = 0.5 * (d2 - d1);
			out.plate = best;
			out.phase = k.phase;
			out.d2 = dIn;
			return out;
		}
	}

	/** What a column of the land comes to. */
	public static final class Col {
		/** What stands highest on it and how much of that is a tree, from the vent's ground. */
		public int top, canopy;
		public int c0, c1;
		/** 0 ground, 1 a tree, 2 water, 3 snow, 4 sand or bare stone. */
		public int kind;
		public int m;
	}

	static int c565(double[] c) {
		int r = (int) Math.min(Math.max(c[0], 0.0), 255.0), g = (int) Math.min(Math.max(c[1], 0.0), 255.0),
				b = (int) Math.min(Math.max(c[2], 0.0), 255.0);
		return Math.max(((r >> 3) << 11) | ((g >> 2) << 5) | (b >> 3), 1);
	}

	static double[] tinted(int m, int grass, int foliage) {
		float[] mat = ShMats.MATS[m];
		double[] c = {mat[0], mat[1], mat[2]};
		int k = (int) mat[7] >> 3;
		int t;
		if (k == 1 && grass != 0) {
			t = grass;
		} else if (k == 1) {
			t = 0x91BD59;
		} else if (k == 2 && foliage != 0) {
			t = foliage;
		} else if (k == 2) {
			t = 0x77AB2F;
		} else {
			return c;
		}
		return new double[] {c[0] * (double) ((t >> 16) & 255) / 255.0, c[1] * (double) ((t >> 8) & 255) / 255.0, c[2] * (double) (t & 255) / 255.0};
	}

	/** What a column's stack read comes to; null where it holds nothing but air. */
	public static Col readCol(int[] stack, int base, int below, Mat[] mats, int grass, int foliage, int gy) {
		int y0 = base - below;
		boolean haveTop = false;
		int top = 0, sm = 0;
		Class sc = null;
		boolean haveGround = false;
		int gyy = 0, gm = 0, gi = 0;
		for (int i = stack.length - 1; i >= 0; i--) {
			int m = 0;
			Class cl = Class.GROUND;
			if (stack[i] >= 0 && stack[i] < mats.length) {
				m = mats[stack[i]].m();
				cl = mats[stack[i]].c();
			}
			if (cl == Class.AIR) {
				continue;
			}
			if (!haveTop) {
				haveTop = true;
				top = y0 + i + 1;
				sm = m;
				sc = cl;
			}
			if (cl == Class.GROUND) {
				haveGround = true;
				gyy = y0 + i + 1;
				gm = m;
				gi = i;
				break;
			}
		}
		if (!haveTop) {
			return null;
		}
		Col c = new Col();
		c.top = top - gy;
		double[] col = tinted(sm, grass, foliage);
		c.c0 = c565(sc == Class.LEAVES ? new double[] {col[0] * 0.82, col[1] * 0.82, col[2] * 0.82} : col);
		c.kind = switch (sc) {
			case LEAVES, LOG -> 1;
			case WATER -> 2;
			case SNOW -> 3;
			default -> (sm >= 12 && sm <= 23) || (sm >= 44 && sm <= 52) ? 4 : 0;
		};
		if (sm == 10) {
			c.kind = 3;
		}
		c.m = haveGround ? gm : sm;
		int under;
		if (haveGround) {
			c.canopy = Math.min(Math.max(top - gyy, 0), 31);
			int u = gi >= 1 ? stack[gi - 1] : stack[gi];
			under = u >= 0 && u < mats.length ? mats[u].m() : 2;
		} else {
			under = 2;
		}
		c.c1 = c565(tinted(Math.max(under, 2), 0, 0));
		return c;
	}

	/** The mount's work, as it goes. */
	static final class Work {
		final Geo geo;
		final Cell[] cells = new Cell[VM_COLS];
		int nextCell;
		final Col[] cols = new Col[VM_COLS];
		int known;

		Work(int seed, double facing) {
			geo = new Geo(seed, facing);
			for (int i = 0; i < VM_COLS; i++) {
				cells[i] = new Cell();
			}
		}

		/** The next `n` columns of the field; whether that was the last of them. */
		boolean field(int n) {
			int end = Math.min(nextCell + n, VM_COLS);
			VcUtil.Meter.spend(3_000L * (end - nextCell));
			for (int j = nextCell; j < end; j++) {
				double[] xz = colXz(j);
				cells[j] = geo.cell(xz[0], xz[1]);
			}
			nextCell = end;
			return end == VM_COLS;
		}
	}

	static double[] colXz(int j) {
		int i = j % VM_GW, k = j / VM_GW;
		return new double[] {(double) (i * VM_STEP - VM_HALF), (double) (k * VM_STEP - VM_HALF)};
	}

	/** The land's height where a column was not read. */
	interface Land {
		double at(double x, double z);
	}

	/** The pass's columns as they are packed: in stages. */
	static final class Pack {
		final int[] c0 = new int[VM_COLS], c1 = new int[VM_COLS], kk = new int[VM_COLS];
		float[] blur;
		final int[] w0 = new int[VM_COLS], w1 = new int[VM_COLS], w2 = new int[VM_COLS];
		int n0, n1, n2;
		final float[][] tiles = new float[VM_TN * VM_TN][2];
		float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
		final float facing;
		int done;

		Pack(Work w) {
			VcUtil.Meter.spend(180L * VM_COLS);
			for (int j = 0; j < VM_COLS; j++) {
				Col c = w.cols[j];
				if (c != null) {
					c0[j] = c.c0;
					c1[j] = c.c1;
					kk[j] = c.kind;
				}
			}
			if (w.known < VM_COLS) {
				for (int j = 0; j < VM_COLS; j++) {
					if (j % VM_GW > 0) {
						spread(j, j - 1);
					}
					if (j >= VM_GW) {
						spread(j, j - VM_GW);
					}
				}
				for (int j = VM_COLS - 1; j >= 0; j--) {
					if (j % VM_GW + 1 < VM_GW) {
						spread(j, j + 1);
					}
					if (j + VM_GW < VM_COLS) {
						spread(j, j + VM_GW);
					}
				}
			}
			for (float[] t : tiles) {
				t[0] = -Float.MAX_VALUE;
				t[1] = -Float.MAX_VALUE;
			}
			facing = (float) w.geo.facing;
		}

		private void spread(int j, int from) {
			if (c0[j] == 0 && c0[from] != 0) {
				c0[j] = c0[from];
				c1[j] = c1[from];
				kk[j] = kk[from];
			}
		}

		/** (trees are no shape at three blocks a column: a wood is a low, soft roof over the ground) */
		void soften(Work w) {
			VcUtil.Meter.spend(120L * VM_COLS);
			int[] can = new int[VM_COLS];
			for (int j = 0; j < VM_COLS; j++) {
				can[j] = w.cols[j] == null ? 0 : w.cols[j].canopy;
			}
			int[] run = new int[VM_GW + 1];
			for (int k = 0; k < VM_GW; k++) {
				int o = k * VM_GW;
				for (int i = 0; i < VM_GW; i++) {
					run[i + 1] = run[i] + can[o + i];
				}
				for (int i = 0; i < VM_GW; i++) {
					can[o + i] = run[Math.min(i + 3, VM_GW)] - run[Math.max(i - 2, 0)];
				}
			}
			blur = new float[VM_COLS];
			for (int j = 0; j < VM_COLS; j++) {
				int up = j >= VM_GW ? can[j - VM_GW] : can[j];
				int down = j + VM_GW < VM_COLS ? can[j + VM_GW] : can[j];
				blur[j] = ((float) up + (float) can[j] + (float) down) / 15.0f;
			}
		}

		/** The next `n` columns (`land` gives one not read); whether that was the last of them. */
		boolean rows(Work w, int n, Land land) {
			int end = Math.min(done + n, VM_COLS);
			VcUtil.Meter.spend(600L * (end - done));
			for (int j = done; j < end; j++) {
				double[] xz = colXz(j);
				double x = xz[0], z = xz[1];
				Cell cell = w.cells[j];
				Col c = w.cols[j];
				double top;
				int canopy;
				if (c == null) {
					top = land.at(x, z);
					canopy = 0;
				} else {
					top = (double) (c.top - c.canopy) + 0.7 * (double) blur[j];
					canopy = c.canopy;
				}
				int h = (int) Math.min(Math.max(RustMath.round((top + 512.0) * 2.0), 0.0), 2047.0);
				int p = (int) Math.min(Math.max(RustMath.round(((cell.p + 0.25) / 1.6) * 2047.0), 0.0), 2047.0);
				int d = (int) Math.min(Math.max(RustMath.round(cell.d * 4.0), 0.0), 127.0);
				w0[n0++] = h | p << 11 | d << 22 | (cell.phase & 3) << 29;
				w1[n1++] = c0[j] != 0 ? c0[j] | c1[j] << 16 : c565(new double[] {95.0, 135.0, 60.0}) | c565(new double[] {134.0, 96.0, 67.0}) << 16;
				int d2 = (int) Math.min(Math.max(RustMath.round(cell.d2 * 8.0), 0.0), 255.0);
				w2[n2++] = cell.plate | d2 << 8 | (kk[j] & 7) << 24 | Math.min(canopy, 31) << 27;
				int i = j % VM_GW, k = j / VM_GW;
				int ti = Math.min(i / VM_TC, VM_TN - 1), tk = Math.min(k / VM_TC, VM_TN - 1);
				float tl = (float) top, pl = (float) cell.p;
				lo = Math.min(lo, tl);
				hi = Math.max(hi, tl);
				float[] t = tiles[tk * VM_TN + ti];
				t[0] = Math.max(t[0], tl);
				t[1] = Math.max(t[1], pl);
			}
			done = end;
			return end == VM_COLS;
		}

		/** The whole of it, for the pass (a tile's words take in the tiles round it): {index, words} pairs. */
		List<Object[]> finish() {
			float[][] own = new float[tiles.length][];
			for (int i = 0; i < tiles.length; i++) {
				own[i] = tiles[i].clone();
			}
			for (int tk = 0; tk < VM_TN; tk++) {
				for (int ti = 0; ti < VM_TN; ti++) {
					for (int c = Math.max(tk - 1, 0); c < Math.min(tk + 2, VM_TN); c++) {
						for (int b = Math.max(ti - 1, 0); b < Math.min(ti + 2, VM_TN); b++) {
							float[] o = own[c * VM_TN + b];
							float[] t = tiles[tk * VM_TN + ti];
							t[0] = Math.max(t[0], o[0]);
							t[1] = Math.max(t[1], o[1]);
						}
					}
				}
			}
			int[] tw = new int[tiles.length * 2];
			for (int i = 0; i < tiles.length; i++) {
				tw[2 * i] = Float.floatToRawIntBits(tiles[i][0]);
				tw[2 * i + 1] = Float.floatToRawIntBits(tiles[i][1]);
			}
			int[] head = {Float.floatToRawIntBits(1f), Float.floatToRawIntBits(lo), Float.floatToRawIntBits(hi),
					Float.floatToRawIntBits((float) StrictMath.cos((double) facing)), Float.floatToRawIntBits((float) StrictMath.sin((double) facing))};
			List<Object[]> out = new ArrayList<>();
			out.add(new Object[] {VM_BASE, head});
			out.add(new Object[] {VM_TILE, tw});
			out.add(new Object[] {VM_W0, w0});
			out.add(new Object[] {VM_W1, w1});
			out.add(new Object[] {VM_W2, w2});
			return out;
		}
	}

	/** How far a shard reaches from the middle it tumbles about: its corners. */
	static double shardFit(Shard s, double fx, double fz, double down) {
		double taper = 0.62 * s.rad / s.h;
		double[] mid = {0.5 * s.lean[0] * s.h, 0.25 * s.h, 0.5 * s.lean[1] * s.h};
		double far = 0.0;
		for (int i = 0; i < 5; i++) {
			double[] a = s.face[i], b = s.face[(i + 1) % 5];
			double det = a[0] * b[1] - a[1] * b[0];
			double vx = (b[1] - a[1]) / det, vz = (a[0] - b[0]) / det;
			double tl = s.tilt[0] * vx + s.tilt[1] * vz;
			double fl = fx * vx + fz * vz;
			double[] ys = {(s.h - s.rad * tl) / (1.0 - taper * tl), (-down - s.rad * fl) / (1.0 - taper * fl)};
			for (double y : ys) {
				double r = s.rad - taper * y;
				double dx = vx * r + s.lean[0] * y - mid[0], dy = y - mid[1], dz = vz * r + s.lean[1] * y - mid[2];
				far = Math.max(far, Math.sqrt(dx * dx + dy * dy + dz * dz));
			}
		}
		return far + 1.0;
	}

	interface Foot {
		double[] at(double x, double z);
	}

	/** The pass's tables that stand on the land: the shards, the fountains, the boulders, the plates. */
	static List<Object[]> vmTables(Work w, PlateSums p, Land land) {
		VcUtil.Meter.spend(500_000);
		Foot foot = (x, z) -> {
			int j = colIndex(x, z);
			Col c = w.cols[j];
			return new double[] {c == null ? land.at(x, z) : (double) (c.top - c.canopy), w.cells[j].p};
		};
		int[] shards = new int[w.geo.shards.size() * VM_SW];
		int si = 0;
		for (Shard s : w.geo.shards) {
			double[] lp = foot.at(s.x, s.z);
			List<Double> f = new ArrayList<>(List.of(s.x, s.z, lp[0], lp[1], s.t0, s.h, s.rad, s.lean[0], s.lean[1], s.tilt[0], s.tilt[1],
					0.62 * s.rad / s.h));
			for (double[] c : s.face) {
				f.add(c[0]);
				f.add(c[1]);
			}
			double e = 24.0;
			Foot at = (x, z) -> {
				double[] q = foot.at(x, z);
				return new double[] {q[0] + q[1] * VM_H};
			};
			double sx = (at.at(s.x + e, s.z)[0] - at.at(s.x - e, s.z)[0]) / (2.0 * e);
			double sz = (at.at(s.x, s.z + e)[0] - at.at(s.x, s.z - e)[0]) / (2.0 * e);
			double k = Math.min(1.0, 0.25 * s.h / (0.62 * s.rad)) / Math.max(StrictMath.hypot(sx, sz), 1.0e-3);
			sx *= Math.min(k, 1.0);
			sz *= Math.min(k, 1.0);
			double down = 0.37 * s.h + 0.3 * s.rad;
			f.add(-sx);
			f.add(-sz);
			f.add(down);
			f.add(shardFit(s, -sx, -sz, down));
			for (double v : f) {
				shards[si++] = bits(v);
			}
		}
		int[] plates = vmPlates(w, p);
		int[] flights = vmFlights(plates, w.geo.seed, land);
		List<Object[]> out = new ArrayList<>();
		out.add(new Object[] {VM_SHARD, shards});
		out.add(new Object[] {VM_FOUNT, vmFounts(w, foot)});
		out.add(new Object[] {VM_BOULD, vmBoulders(w, foot)});
		out.add(new Object[] {VM_PLATE, plates});
		out.add(new Object[] {VM_FLT, flights});
		out.add(new Object[] {VM_SLAB, vmSlabs(w, p)});
		return out;
	}

	/** The bursts of lava: on the cracks, few and high up at first, more and all over as it goes on, none past the hush. */
	static int[] vmFounts(Work w, Foot foot) {
		int s = w.geo.seed;
		List<Fount> list = new ArrayList<>();
		for (int k = 0; k < VM_FOUNTS; k++) {
			double u = ((double) k + 0.7 * mh(k, s, 0x740)) / (double) VM_FOUNTS;
			double t0 = 10.4 + 6.4 * StrictMath.pow(u, 0.7);
			double a0 = TAU * mh(k, s, 0x741);
			double r = 40.0 + 300.0 * StrictMath.pow(mh(k, s, 0x742), 0.9) * (0.45 + 0.55 * u);
			double bd = 1.0e9, bx = r * StrictMath.cos(a0), bz = r * StrictMath.sin(a0);
			for (int b = -16; b <= 16; b++) {
				double a = a0 + (double) b * 5.0 / r;
				double x = r * StrictMath.cos(a), z = r * StrictMath.sin(a);
				int j = colIndex(x, z);
				if (w.cells[j].d < bd) {
					bd = w.cells[j].d;
					bx = x;
					bz = z;
				}
			}
			double[] lp = foot.at(bx, bz);
			double dur = 1.2 + 1.8 * mh(k, s, 0x743);
			Fount f = new Fount();
			f.x = bx;
			f.z = bz;
			f.land = lp[0];
			f.p = lp[1];
			f.t0 = t0;
			f.dur = Math.min(dur, Math.max(17.15 - t0, 0.25));
			double m = mh(k, s, 0x744);
			f.h = 70.0 + 150.0 * (m * m) + 60.0 * u;
			f.seed = (double) k * 1.37;
			list.add(f);
		}
		list.sort((a, b) -> Double.compare(a.t0, b.t0));
		int[] out = new int[VM_FOUNTS * 8];
		int i = 0;
		for (Fount f : list) {
			for (double v : new double[] {f.x, f.z, f.land, f.p, f.t0, f.dur, f.h, f.seed}) {
				out[i++] = bits(v);
			}
		}
		return out;
	}

	/** The boulders breaking off and rolling down. */
	static int[] vmBoulders(Work w, Foot foot) {
		int s = w.geo.seed;
		int[] out = new int[VM_BOULDS * VM_BW];
		int oi = 0;
		for (int k = 0; k < VM_BOULDS; k++) {
			double a = TAU * mh(k, s, 0x750);
			double r0 = 90.0 + 200.0 * mh(k, s, 0x751);
			double r1 = Math.min(r0 + 260.0, 350.0);
			double t0 = 10.5 + 6.0 * mh(k, s, 0x752);
			double acc = 13.0 + 18.0 * mh(k, s, 0x753);
			double m = mh(k, s, 0x754);
			double size = 6.0 + 11.0 * (m * m);
			List<Double> f = new ArrayList<>(List.of(StrictMath.cos(a), StrictMath.sin(a), r0, r1, t0, acc, size, (double) k));
			for (int i = 0; i < 4; i++) {
				double r = r0 + (r1 - r0) * (double) i / 3.0;
				double[] lp = foot.at(r * StrictMath.cos(a), r * StrictMath.sin(a));
				f.add(lp[0]);
				f.add(lp[1]);
			}
			for (double v : f) {
				out[oi++] = bits(v);
			}
		}
		return out;
	}

	/** What the plates' words need of every column, in stages. */
	static final class PlateSums {
		final double[][] sum;
		final double[] rad, off, lift;
		final double[][] fit;
		final double[][] span;
		int done;

		PlateSums(Work w) {
			int n = w.geo.plates.size();
			sum = new double[n][4];
			rad = new double[n];
			off = new double[n];
			fit = new double[n][5];
			span = new double[n][];
			for (int i = 0; i < n; i++) {
				span[i] = new double[] {Double.MAX_VALUE, -Double.MAX_VALUE};
			}
			lift = new double[n];
		}

		/** The plane that fits plate c's tops, from its middle: (dy/dx, dy/dz). */
		double[] plane(int c) {
			double[] f = fit[c];
			double xx = f[0], xz = f[1], zz = f[2], xy = f[3], zy = f[4];
			double det = xx * zz - xz * xz;
			if (Math.abs(det) < 1.0) {
				return new double[] {0.0, 0.0};
			}
			return new double[] {(xy * zz - zy * xz) / det, (zy * xx - xy * xz) / det};
		}

		/** The next `n` columns of the three rounds; whether that was the last of them. */
		boolean rows(Work w, int n, Land land) {
			int end = Math.min(done + n, 3 * VM_COLS);
			VcUtil.Meter.spend(500L * (end - done));
			for (int i = done; i < end; i++) {
				int j = i % VM_COLS;
				Cell cell = w.cells[j];
				int c = cell.plate;
				double[] xz = colXz(j);
				double x = xz[0], z = xz[1];
				Col col = w.cols[j];
				if (i < VM_COLS) {
					double[] t = sum[c];
					t[0] += x;
					t[1] += z;
					t[2] += col == null ? land.at(x, z) : (double) (col.top - col.canopy);
					t[3] += 1.0;
					continue;
				}
				double[] t = sum[c];
				if (t[3] > 0.0) {
					double cx = t[0] / t[3], cz = t[1] / t[3], l = t[2] / t[3];
					double dx = x - cx, dz = z - cz;
					double dy = (col == null ? land.at(x, z) : (double) (col.top - col.canopy)) + cell.p * vmBurstH() - l;
					if (i < 2 * VM_COLS) {
						rad[c] = Math.max(rad[c], dx * dx + dz * dz);
						Plate g = w.geo.plates.get(c);
						double pc = g.s + g.gx * (cx - g.x) + g.gz * (cz - g.z);
						double top = (col == null ? l : (double) (col.top - col.canopy)) + cell.p * VM_H;
						double plane = l + VM_H * (pc + g.gx * dx + g.gz * dz);
						off[c] = Math.max(off[c], Math.abs(top - plane));
						double[] f = fit[c];
						f[0] += dx * dx;
						f[1] += dx * dz;
						f[2] += dz * dz;
						f[3] += dx * dy;
						f[4] += dz * dy;
					} else {
						double[] ab = plane(c);
						double u = dy - ab[0] * dx - ab[1] * dz;
						double wood = 0.7 * (col == null ? 0.0 : (double) col.canopy);
						double[] s = span[c];
						s[0] = Math.min(s[0], u);
						s[1] = Math.max(s[1], u + wood);
						lift[c] += dy;
					}
				}
			}
			done = end;
			return end == 3 * VM_COLS;
		}
	}

	/** The plates as thrown at the burst: from the top first, up and out, each turning its own way. */
	static int[] vmPlates(Work w, PlateSums p) {
		int s = w.geo.seed;
		int n = w.geo.plates.size();
		int[] out = new int[VM_PW * n];
		int oi = 0;
		for (int k = 0; k < n; k++) {
			double rad = Math.sqrt(p.rad[k]);
			double[] t = p.sum[k];
			int m = k;
			double cx = 0.0, cz = 0.0, l = 0.0;
			if (t[3] > 0.0) {
				cx = t[0] / t[3];
				cz = t[1] / t[3];
				l = t[2] / t[3];
			}
			Plate g = w.geo.plates.get(k);
			double pc = g.s + g.gx * (cx - g.x) + g.gz * (cz - g.z);
			double r = Math.max(StrictMath.hypot(cx, cz), 1.0);
			double ux = cx / r, uz = cz / r;
			double tr = 18.03 + r / 1300.0 + 0.03 * mh(m, s, 0x760);
			double up = (170.0 + 330.0 * Math.min(Math.max(1.0 - r / 430.0, 0.0), 1.0)) * (0.7 + 0.6 * mh(m, s, 0x761));
			double outV = (80.0 + 200.0 * StrictMath.sin(PI * Math.min(r / 440.0, 1.0))) * (0.75 + 0.5 * mh(m, s, 0x762));
			double aa = TAU * mh(m, s, 0x763);
			double[] f = {cx, cz, l, pc, g.gx, g.gz, rad, 14.0 + 22.0 * mh(m, s, 0x764), k < VM_FLY ? tr : 1.0e6, ux * outV, up, uz * outV,
					StrictMath.cos(aa), StrictMath.sin(aa), (0.2 + 0.55 * mh(m, s, 0x765)) * (mh(m, s, 0x766) < 0.5 ? 1.0 : -1.0),
					p.off[k] + 4.0};
			for (double v : f) {
				out[oi++] = bits(v);
			}
		}
		return out;
	}

	private static double word(int[] t, int k, int i) {
		return (double) Float.intBitsToFloat(t[k * VM_PW + i]);
	}

	/** How the plates come down, the pass's `vm_flown`. */
	static int[] vmFlights(int[] t, int s, Land land) {
		final double VM_BRK = 18.7, VM_G = 34.0, VM_TH = 2.5, H = 300.0;
		double big = 1.0;
		for (int k = 0; k < VM_FLY; k++) {
			big = Math.max(big, word(t, k, 6));
		}
		int[] out = new int[4 * VM_FLY];
		for (int k = 0; k < VM_FLY; k++) {
			double q0 = word(t, k, 6) / big;
			double q = q0 * q0;
			double a = VM_BRK - word(t, k, 8);
			double vx = word(t, k, 9), vy = word(t, k, 10) - VM_G * a, vz = word(t, k, 11);
			double y = word(t, k, 2) + word(t, k, 3) * H + word(t, k, 10) * a - 0.5 * VM_G * a * a;
			double hit = 28.0 + 6.0 * q + 1.5 * mh(k, s, 0x767);
			double tau = 1.0 + 6.0 * q;
			double sec = hit - VM_BRK;
			double e = tau * (1.0 - StrictMath.exp(-sec / tau));
			double eh = VM_TH * (1.0 - StrictMath.exp(-sec / VM_TH));
			double x = word(t, k, 0) + vx * (a + eh), z = word(t, k, 1) + vz * (a + eh);
			double g = (y + vy * e - land.at(x, z)) / (tau * (sec - e));
			double h4 = H * word(t, k, 4), h5 = H * word(t, k, 5);
			double fit = word(t, k, 6) * Math.sqrt(1.0 + h4 * h4 + h5 * h5) + word(t, k, 15) + word(t, k, 7);
			out[4 * k] = bits(tau);
			out[4 * k + 1] = bits(g);
			out[4 * k + 2] = bits(hit);
			out[4 * k + 3] = bits(fit);
		}
		return out;
	}

	/** The slab each thrown plate is, in its own frame. */
	static int[] vmSlabs(Work w, PlateSums p) {
		int[] out = new int[4 * VM_FLY];
		for (int k = 0; k < VM_FLY; k++) {
			double[] t = p.sum[k];
			double cx = 0.0, cz = 0.0;
			if (t[3] > 0.0) {
				cx = t[0] / t[3];
				cz = t[1] / t[3];
			}
			Plate g = w.geo.plates.get(k);
			double y0 = vmBurstH() * (g.s + g.gx * (cx - g.x) + g.gz * (cz - g.z));
			double[] ab = p.plane(k);
			double m = 3.0 + 8.0 * StrictMath.hypot(ab[0], ab[1]);
			double lo = p.span[k][0], hi = p.span[k][1];
			out[4 * k] = bits(ab[0]);
			out[4 * k + 1] = bits(ab[1]);
			out[4 * k + 2] = bits(lo - y0 - m);
			out[4 * k + 3] = bits(hi - y0 + m);
		}
		return out;
	}

	/** The dome's height from the burst on: the pass's vm_hgt, its plates' phase 0, once it has stopped (keep in step). */
	public static double vmBurstH() {
		double s = VC_HUSH - VC_SWELL;
		double a = TAU * (0.42 * s + 0.03 * s * s);
		double da = TAU * (0.42 + 0.06 * s);
		double u = Math.min(Math.max((s - 0.8 * StrictMath.sin(a) / da) / 10.0, 0.0), 1.0);
		double u2 = u * u;
		return VM_H * (0.62 * u + 0.08 * u2 + 0.3 * (u2 * u2)) * 0.988 * 1.09;
	}

	/** The column nearest (x, z) from the vent. */
	static int colIndex(double x, double z) {
		int i = (int) RustMath.round((x + (double) VM_HALF) / (double) VM_STEP);
		int k = (int) RustMath.round((z + (double) VM_HALF) / (double) VM_STEP);
		return Math.min(Math.max(k, 0), VM_GW - 1) * VM_GW + Math.min(Math.max(i, 0), VM_GW - 1);
	}

	/** A round of the land's read: its queries, two in flight at a time. */
	static final class Round {
		final int[] tags;
		final List<int[]> cols = new ArrayList<>();

		Round(int[] xz) {
			int n = xz.length / 2;
			for (int a = 0; a < n; a += READ_COLS) {
				int b = Math.min(a + READ_COLS, n);
				cols.add(java.util.Arrays.copyOfRange(xz, 2 * a, 2 * b));
			}
			tags = new int[cols.size()];
			for (int i = 0; i < tags.length; i++) {
				tags[i] = Columns.newTag();
			}
		}

		void ask(Plan q, int part, float at) {
			if (part < tags.length) {
				q.act(at, new Plan.Read(tags[part], cols.get(part).clone(), READ_BELOW, READ_ABOVE));
			}
		}
	}

	private static int[] allColumns(int bx, int bz, boolean[] only) {
		int n = 0;
		for (int j = 0; j < VM_COLS; j++) {
			if (only == null || only[j]) {
				n++;
			}
		}
		int[] xz = new int[2 * n];
		int o = 0;
		for (int j = 0; j < VM_COLS; j++) {
			if (only == null || only[j]) {
				xz[o++] = bx + (j % VM_GW) * VM_STEP - VM_HALF;
				xz[o++] = bz + (j / VM_GW) * VM_STEP - VM_HALF;
			}
		}
		return xz;
	}

	/** The mount's part of the plan: the field worked out as it starts, the land read, whatever the terrain setting. */
	public static void vmPlan(Plan p, int seed, VcHf hf, double facing, VcLodge lodge) {
		Work w = new Work(seed, facing);
		p.later(0.1f, q -> vmFieldStep(q, w, 0.1f));
		p.later(0.6f, q -> {
			Round r = new Round(allColumns(q.bx, q.bz, null));
			r.ask(q, 0, 0.6f);
			r.ask(q, 1, 0.6f);
			q.later(0.7f, q2 -> vmLandStep(q2, w, hf, r, lodge, 0, 0, 0.7f, 0));
		});
	}

	private static void vmFieldStep(Plan q, Work w, float at) {
		VcUtil.Meter.reset();
		if (!w.field(PER_STAGE)) {
			q.later(at + 0.05f, q2 -> vmFieldStep(q2, w, at + 0.05f));
		}
	}

	/**
	 * The land's answers worked through, a part at a time, waiting for each; columns not loaded yet asked again until 5 s; the pass
	 * given what there is after each round and in any case by 5.6 s.
	 */
	private static void vmLandStep(Plan q, Work w, VcHf hf, Round r, VcLodge lodge, int part, int start, float at, int round) {
		VcUtil.Meter.reset();
		if (part >= r.tags.length) {
			vmSend(q, w, hf, lodge, at);
			int bx = q.bx, bz = q.bz;
			if (round < 3 && at < 4.6f) {
				boolean[] missing = new boolean[VM_COLS];
				boolean any = false;
				for (int j = 0; j < VM_COLS; j++) {
					missing[j] = w.cols[j] == null;
					any |= missing[j];
				}
				VcUtil.Meter.spend(30L * VM_COLS);
				if (any) {
					int[] xz = allColumns(bx, bz, missing);
					float t = at + 0.5f;
					q.later(t, q2 -> {
						Round r2 = new Round(xz);
						r2.ask(q2, 0, t);
						r2.ask(q2, 1, t);
						vmLandStep(q2, w, hf, r2, lodge, 0, 0, t + 0.1f, round + 1);
					});
				}
			}
			return;
		}
		Columns.Answer a = Columns.get(r.tags[part]);
		if (a == null) {
			if (at < 5.2f) {
				q.later(at + 0.05f, q2 -> vmLandStep(q2, w, hf, r, lodge, part, start, at + 0.05f, round));
			} else {
				vmSend(q, w, hf, lodge, at);
			}
			return;
		}
		Mat[] mats = new Mat[a.palette().size()];
		for (int i = 0; i < mats.length; i++) {
			mats[i] = ShMats.material(a.palette().get(i));
		}
		int count = a.count();
		int end = Math.min(start + PER_STAGE, count);
		VcUtil.Meter.spend(500L * (end - start));
		int bx = q.bx, bz = q.bz, gy = q.by + 1;
		for (int i = start; i < end; i++) {
			if (!a.known(i)) {
				continue;
			}
			int[] stack = new int[a.per()];
			for (int k = 0; k < stack.length; k++) {
				stack[k] = a.block(i, k);
			}
			int ci = a.x(i) - bx + VM_HALF, ck = a.z(i) - bz + VM_HALF;
			int[] tints = a.tintsAt(i);
			Col c = readCol(stack, a.surface(i), a.below(), mats, tints[0], tints[1], gy);
			if (c != null) {
				int j = (ck / VM_STEP) * VM_GW + (ci / VM_STEP);
				w.cols[j] = c;
				w.known++;
			}
		}
		if (end >= count) {
			Columns.take(r.tags[part]);
			r.ask(q, part + 2, at);
			q.later(at + 0.05f, q2 -> vmLandStep(q2, w, hf, r, lodge, part + 1, 0, at + 0.05f, round));
		} else {
			q.later(at + 0.05f, q2 -> vmLandStep(q2, w, hf, r, lodge, part, end, at + 0.05f, round));
		}
	}

	/** The land as it stands given to the pass, over a few ticks. */
	private static void vmSend(Plan q, Work w, VcHf hf, VcLodge lodge, float at) {
		if (w.nextCell < VM_COLS) {
			return;
		}
		q.later(at + 0.05f, q2 -> {
			VcUtil.Meter.reset();
			Pack p = new Pack(w);
			q2.later(at + 0.1f, q3 -> {
				VcUtil.Meter.reset();
				p.soften(w);
				vmSendRows(q3, w, hf, p, lodge, at + 0.15f);
			});
		});
	}

	private static void vmSendRows(Plan q, Work w, VcHf hf, Pack p, VcLodge lodge, float at) {
		q.later(at, q2 -> {
			VcUtil.Meter.reset();
			boolean last = p.rows(w, PACK_COLS, hf::at);
			if (!last) {
				vmSendRows(q2, w, hf, p, lodge, at + 0.05f);
				return;
			}
			int[] w0 = null, w2 = null;
			for (Object[] e : p.finish()) {
				int index = (Integer) e[0];
				int[] words = (int[]) e[1];
				if (index == VM_W0) {
					w0 = words.clone();
				} else if (index == VM_W2 && w0 != null) {
					w2 = words.clone();
				}
				q2.act(at, new Plan.Words(index, words));
			}
			PlateSums sums = new PlateSums(w);
			vmSendTables(q2, w, hf, sums, lodge, new int[][] {w0 == null ? new int[0] : w0, w2 == null ? new int[0] : w2}, at + 0.05f);
		});
	}

	/** The tables that stand on the land, once the plates are summed. */
	private static void vmSendTables(Plan q, Work w, VcHf hf, PlateSums sums, VcLodge lodge, int[][] words, float at) {
		q.later(at, q2 -> {
			VcUtil.Meter.reset();
			boolean last = sums.rows(w, PACK_COLS, hf::at);
			if (!last) {
				vmSendTables(q2, w, hf, sums, lodge, words, at + 0.05f);
				return;
			}
			List<Object[]> tables = vmTables(w, sums, hf::at);
			int[] plates = new int[0], flights = new int[0];
			for (Object[] t : tables) {
				if ((Integer) t[0] == VM_PLATE) {
					plates = ((int[]) t[1]).clone();
				}
				if ((Integer) t[0] == VM_FLT) {
					flights = ((int[]) t[1]).clone();
				}
			}
			for (Object[] t : tables) {
				q2.act(at, new Plan.Words((Integer) t[0], (int[]) t[1]));
			}
			List<Pick> picks = vlPick(w, sums, lodge.sites);
			Make make = new Make(w, hf, sums, words, lodge, plates, flights, picks);
			vlMake(q2, make, at + 0.05f);
		});
	}

	// ---- the plates that come down as real land: VcLodge ------------------------------------------------------------

	record Pick(int plate, Site site, double hit, double th) {}

	/**
	 * Which plates (`VM_FLY`), with their sites: the biggest that are whole, none whose middle flies far off the rock it carries, nor
	 * a thin sliver. The biggest near the player. (plate, site, when it hits, how thick.)
	 */
	static List<Pick> vlPick(Work w, PlateSums p, List<Site> sites) {
		VcUtil.Meter.spend(100_000);
		int seed = w.geo.seed;
		// (area, plate, bearing)
		List<double[]> c = new ArrayList<>();
		double[][] tries = {{0.33, 45.0}, {0.26, 90.0}, {0.0, 1.0e6}};
		for (double[] ty : tries) {
			c.clear();
			for (int k = 0; k < VM_FLY; k++) {
				double n = p.sum[k][3];
				if (n < 200.0) {
					continue;
				}
				double area = n * (double) (VM_STEP * VM_STEP);
				double rad = Math.sqrt(p.rad[k]);
				double fill = area / (PI * rad * rad);
				Plate g = w.geo.plates.get(k);
				double off = Math.abs(p.lift[k] / n - vmBurstH() * (g.s + g.gx * (p.sum[k][0] / n - g.x) + g.gz * (p.sum[k][1] / n - g.z)));
				double span = p.span[k][1] - p.span[k][0];
				if (fill >= ty[0] && off <= ty[1] && rad < 128.0 && span < 90.0) {
					c.add(new double[] {area, k, StrictMath.atan2(p.sum[k][1], p.sum[k][0])});
				}
			}
			if (c.size() >= sites.size()) {
				break;
			}
		}
		c.sort((a, b) -> Double.compare(b[0], a[0]));
		while (c.size() > sites.size()) {
			c.remove(c.size() - 1);
		}
		List<double[]> order = new ArrayList<>();
		for (double[] e : c) {
			order.add(new double[] {e[0], e[1]});
		}
		order.sort((a, b) -> Double.compare(a[0], b[0]));
		java.util.function.IntToDoubleFunction hit = k -> {
			int r = 0;
			for (int i = 0; i < order.size(); i++) {
				if ((int) order.get(i)[1] == k) {
					r = i;
					break;
				}
			}
			return 29.2 + 0.74 * (double) r + 0.34 * mh(k, seed, 0x76a);
		};
		List<double[]> left = new ArrayList<>(c);
		List<Pick> out = new ArrayList<>();
		for (int j = 0; j < sites.size(); j++) {
			Site s = sites.get(j);
			double a = StrictMath.atan2(s.z(), s.x());
			int span = s.near() ? Math.min(sites.size() / 2 - Math.min(j, sites.size() / 2 - 1), left.size()) : left.size();
			if (span <= 0) {
				break;
			}
			int bi = 0;
			double bo = Math.abs(RustMath.remEuclid(left.get(0)[2] - a, TAU) - PI);
			for (int i = 1; i < span; i++) {
				double o = Math.abs(RustMath.remEuclid(left.get(i)[2] - a, TAU) - PI);
				if (Double.compare(o, bo) > 0) {
					bi = i;
					bo = o;
				}
			}
			double[] e = left.remove(bi);
			int plate = (int) e[1];
			out.add(new Pick(plate, s, hit.applyAsDouble(plate), 30.0 + 10.0 * mh(plate, seed, 0x76b)));
		}
		return out;
	}

	/** What's being worked out of those plates, a stage each. */
	static final class Make {
		final Work w;
		final VcHf hf;
		final PlateSums sums;
		final int[][] words;
		final VcLodge lodge;
		final int[] plates, flights;
		final List<Pick> picks;
		final List<Slab> slabs = new ArrayList<>();

		Make(Work w, VcHf hf, PlateSums sums, int[][] words, VcLodge lodge, int[] plates, int[] flights, List<Pick> picks) {
			this.w = w;
			this.hf = hf;
			this.sums = sums;
			this.words = words;
			this.lodge = lodge;
			this.plates = plates;
			this.flights = flights;
			this.picks = picks;
		}

		int seed() {
			return w.geo.seed;
		}
	}

	/** Plate `n` of the picks as a rock, a slab and its flight (the words of the plate and its flight changed). */
	static Slab vlOne(int n, Make m) {
		Pick pk = m.picks.get(n);
		int k = pk.plate();
		Site site = pk.site();
		double hit = pk.hit(), th = pk.th();
		double cx = word(m.plates, k, 0), cz = word(m.plates, k, 1), l = word(m.plates, k, 2), pc = word(m.plates, k, 3);
		double hb = vmBurstH();
		Work wb = m.w;
		int[] w0 = m.words[0], w2 = m.words[1];
		List<RockCol> cols = new ArrayList<>();
		VcUtil.Meter.spend(40L * VM_COLS);
		if (w0.length > 0 && w2.length > 0) {
			for (int j = 0; j < VM_COLS; j++) {
				if ((w2[j] & 255) == k) {
					int a = w0[j];
					double land = (double) (a & 0x7ff) * 0.5 - 512.0;
					double p = (double) ((a >>> 11) & 0x7ff) * (1.6 / 2047.0) - 0.25;
					int kk = (w2[j] >>> 24) & 7;
					float d2 = (float) ((w2[j] >>> 8) & 255) / 8.0f;
					int mm = wb.cols[j] == null ? 1 : wb.cols[j].m;
					cols.add(new RockCol(j % VM_GW, j / VM_GW, (float) (land + p * hb), mm, kk, d2));
					VcUtil.Meter.spend(60);
				}
			}
		}
		double big = 1.0;
		for (int q = 0; q < VM_FLY; q++) {
			big = Math.max(big, word(m.plates, q, 6));
		}
		double q0 = word(m.plates, k, 6) / big;
		double q = q0 * q0;
		Rock rock = new Rock();
		rock.id = k;
		rock.rest = new double[] {cx, l + pc * hb, cz};
		rock.v = new double[] {word(m.plates, k, 9), word(m.plates, k, 10), word(m.plates, k, 11)};
		rock.tr = word(m.plates, k, 8);
		rock.tau = 1.0 + 6.0 * q;
		rock.axis = new double[] {word(m.plates, k, 12), word(m.plates, k, 13)};
		rock.spin = word(m.plates, k, 14);
		rock.th = th;
		rock.plane = m.sums.plane(k);
		rock.cols = cols;
		Slab s = new Slab(rock, site, hit, wb.geo.seed, 0.0);
		double gs = m.hf.at(site.x(), site.z());
		double[] v = s.fly(gs);
		m.plates[k * VM_PW + 7] = bits(th);
		m.plates[k * VM_PW + 9] = bits(v[0]);
		m.plates[k * VM_PW + 11] = bits(v[2]);
		int e = k * 4;
		double h4 = 300.0 * word(m.plates, k, 4), h5 = 300.0 * word(m.plates, k, 5);
		double fit = word(m.plates, k, 6) * Math.sqrt(1.0 + h4 * h4 + h5 * h5) + word(m.plates, k, 15) + th;
		m.flights[e] = bits(rock.tau);
		m.flights[e + 1] = bits(s.g);
		m.flights[e + 2] = bits(hit);
		m.flights[e + 3] = bits(fit);
		return s;
	}

	static void vlMake(Plan q, Make m, float at) {
		q.later(at, q2 -> {
			VcUtil.Meter.reset();
			int n = m.slabs.size();
			if (n < m.picks.size()) {
				Slab s = vlOne(n, m);
				int[] w2 = m.words[1];
				int id = s.rockId;
				int[] g = s.gridCells();
				int i0 = g[0], k0 = g[1];
				s.setBits((i, k) -> {
					long idx = (long) (k0 + k) * VM_GW + i0 + i;
					return idx >= 0 && idx < w2.length && (w2[(int) idx] & 255) == id;
				}, m.seed());
				m.slabs.add(s);
				vlMake(q2, m, at + 0.05f);
				return;
			}
			for (Slab s : m.slabs) {
				int k = s.rockId;
				q2.act(at, new Plan.Words(VM_PLATE + k * VM_PW, java.util.Arrays.copyOfRange(m.plates, k * VM_PW, (k + 1) * VM_PW)));
				q2.act(at, new Plan.Words(VM_FLT + k * 4, java.util.Arrays.copyOfRange(m.flights, k * 4, (k + 1) * 4)));
			}
			m.lodge.setSlabs(m.slabs);
			int[][] mw = m.lodge.words();
			q2.act(at, new Plan.Words(VM_BASE + 5, new int[] {Float.floatToRawIntBits(1.0f)}));
			q2.act(at, new Plan.Words(VcLodge.VL_MAP, mw[0]));
			q2.act(at, new Plan.Words(VcLodge.VL_BASE, mw[1]));
		});
	}
}
