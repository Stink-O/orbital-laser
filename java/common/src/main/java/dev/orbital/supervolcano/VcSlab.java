package dev.orbital.supervolcano;

import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.smooth;

import dev.orbital.Blocks;
import dev.orbital.supervolcano.VcLand.Col;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.BiPredicate;
import dev.orbital.util.RustMath;

/**
 * The ten biggest plates the Supervolcano's mount throws, come down as real land (vc_lodge.rs's `Site`, `Pose`, `Rock`,
 * `Slab` and the blocks they make). The pass flies them as it does all 95 (volcano_mount.wgsl's vm_plates), but these are aimed
 * (`Site`), eased into a pose (`Pose`, lying low on the land, its low end in the ground and what it lifts packed under with
 * crushed earth) and stay there as real blocks.
 */
public final class VcSlab {
	private VcSlab() {}

	static final double TAU = 2.0 * Math.PI;
	public static final int VL_N = 10;
	/** How many are aimed at the player's side. */
	static final int VL_NEAR = 5;
	/** Seconds before it hits that the tumble and the way begin to ease into where it comes to rest. */
	static final double VL_EASE = 3.5;
	/** How far it slides along the way it comes down in those seconds, faster and faster. */
	static final double VL_SLIDE = 110.0;
	/** How much of its length goes into the ground. */
	static final double VL_BURY = 0.42;
	static final double VL_LOW = 7.0;
	static final double VL_STEEP = 20.0;
	/** The steepest bank of ground it follows. */
	static final double VL_BANK = 16.0;
	static final double VL_FALL = 1.25;
	static final double VL_UP = 0.62;
	static final int VL_TS = 8;
	static final double VL_TALL = 44.0;
	/** How far round a site its chunks are force-loaded. */
	public static final double VL_PATCH = 160.0;
	static final double VL_R0 = 570.0;
	static final double VL_R1 = 860.0;
	static final double VL_ME0 = 310.0;
	static final double VL_ME1 = 460.0;
	static final double VL_G = 34.0;
	static final double VL_BRK = 18.7;
	static final double VL_TH = 2.5;

	static final double STEP = VcMount.VM_STEP;
	static final double HALF = VcMount.VM_HALF;

	/** Rust's `f64::to_radians`. */
	static double rad(double d) {
		return d * (Math.PI / 180.0);
	}

	/** Where one comes down and the way it travels. */
	public record Site(double x, double z, double dx, double dz, boolean near) {}

	/**
	 * The ten sites for a player at `me` from the vent: five on their side, within sight of them, the others round the mount.
	 */
	public static List<Site> vlSites(int seed, double[] me) {
		double phi = StrictMath.atan2(me[2], me[0]);
		double dist = Math.max(StrictMath.hypot(me[0], me[2]), 1.0);
		List<Site> out = new ArrayList<>(VL_N);
		for (int i = 0; i < VL_NEAR; i++) {
			int k = i;
			double bestOver = Double.MAX_VALUE, bestX = 0.0, bestZ = 0.0;
			for (int n = 0; n < 160; n++) {
				int kn = k * 100 + n;
				double rho = VL_ME0 + (VL_ME1 - VL_ME0) * mh(kn, seed, 0xd0);
				double psi = 1.15 * (2.0 * mh(kn, seed, 0xd1) - 1.0);
				double x = me[0] - rho * StrictMath.cos(phi + psi), z = me[2] - rho * StrictMath.sin(phi + psi);
				if (Math.max(rho, dist - VL_R1) > VL_ME1) {
					// (a player far off: as near them as the sites go)
					double a = phi + 0.4 * (2.0 * mh(kn, seed, 0xd1) - 1.0);
					x = (VL_R1 - 30.0 * mh(kn, seed, 0xd0)) * StrictMath.cos(a);
					z = (VL_R1 - 30.0 * mh(kn, seed, 0xd0)) * StrictMath.sin(a);
				}
				double r = StrictMath.hypot(x, z);
				double sep = 1.0e9;
				for (Site s : out) {
					sep = Math.min(sep, StrictMath.hypot(s.x - x, s.z - z));
				}
				double over = 8.0 * Math.max(Math.max(VL_R0 - r, r - VL_R1), 0.0) + 3.0 * Math.max(175.0 - sep, 0.0)
						+ Math.max(VL_ME0 - StrictMath.hypot(me[0] - x, me[2] - z), 0.0);
				if (over < bestOver) {
					bestOver = over;
					bestX = x;
					bestZ = z;
				}
				if (over == 0.0) {
					break;
				}
			}
			double x = bestX, z = bestZ;
			double sx = x - me[0], sz = z - me[2];
			double sn = Math.max(StrictMath.hypot(sx, sz), 1.0);
			double a = StrictMath.atan2(sz, sx) + (0.8 + 0.6 * mh(k, seed, 0xd2)) * (x * sz / sn - z * sx / sn > 0.0 ? -1.0 : 1.0);
			out.add(new Site(x, z, StrictMath.cos(a), StrictMath.sin(a), true));
		}
		for (int i = VL_NEAR; i < VL_N; i++) {
			int k = i;
			double u = ((double) (i - VL_NEAR) + 0.5 + 0.55 * (mh(k, seed, 0xd3) - 0.5)) / (double) (VL_N - VL_NEAR);
			double a = phi + 1.1 + (TAU - 2.2) * u;
			double r = VL_R0 + 15.0 + (VL_R1 - VL_R0 - 15.0) * mh(k, seed, 0xd4);
			double d = a + 0.8 * (mh(k, seed, 0xd5) - 0.5);
			out.add(new Site(r * StrictMath.cos(a), r * StrictMath.sin(a), StrictMath.cos(d), StrictMath.sin(d), false));
		}
		return out;
	}

	/** The forceloads that hold a site's chunks (one row of chunks each): x0, z0, x1, z1. */
	public static List<int[]> vlPatch(double[] point, Site s) {
		return VcLand.loadRows(new double[] {point[0] + s.x, point[1], point[2] + s.z}, VL_PATCH);
	}

	/** Where a plate comes to rest: `r` turns its own frame (rows), `c` where its middle lies, from the vent's ground. */
	public static final class Pose {
		public final double[][] r = {{1.0, 0.0, 0.0}, {0.0, 1.0, 0.0}, {0.0, 0.0, 1.0}};
		public double[] c = new double[3];

		public double[] world(double[] lp) {
			double[] o = new double[3];
			for (int i = 0; i < 3; i++) {
				o[i] = c[i] + r[i][0] * lp[0] + r[i][1] * lp[1] + r[i][2] * lp[2];
			}
			return o;
		}

		public double[] local(double[] w) {
			double[] d = {w[0] - c[0], w[1] - c[1], w[2] - c[2]};
			double[] o = new double[3];
			for (int i = 0; i < 3; i++) {
				o[i] = r[0][i] * d[0] + r[1][i] * d[1] + r[2][i] * d[2];
			}
			return o;
		}

		double[] quat() {
			double[][] m = r;
			double t = m[0][0] + m[1][1] + m[2][2];
			double[] q;
			if (t > 0.0) {
				double s = 2.0 * Math.sqrt(1.0 + t);
				q = new double[] {(m[2][1] - m[1][2]) / s, (m[0][2] - m[2][0]) / s, (m[1][0] - m[0][1]) / s, 0.25 * s};
			} else if (m[0][0] > m[1][1] && m[0][0] > m[2][2]) {
				double s = 2.0 * Math.sqrt(1.0 + m[0][0] - m[1][1] - m[2][2]);
				q = new double[] {0.25 * s, (m[0][1] + m[1][0]) / s, (m[0][2] + m[2][0]) / s, (m[2][1] - m[1][2]) / s};
			} else if (m[1][1] > m[2][2]) {
				double s = 2.0 * Math.sqrt(1.0 + m[1][1] - m[0][0] - m[2][2]);
				q = new double[] {(m[0][1] + m[1][0]) / s, 0.25 * s, (m[1][2] + m[2][1]) / s, (m[0][2] - m[2][0]) / s};
			} else {
				double s = 2.0 * Math.sqrt(1.0 + m[2][2] - m[0][0] - m[1][1]);
				q = new double[] {(m[0][2] + m[2][0]) / s, (m[1][2] + m[2][1]) / s, 0.25 * s, (m[1][0] - m[0][1]) / s};
			}
			double n = Math.sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3]);
			return new double[] {q[0] / n, q[1] / n, q[2] / n, q[3] / n};
		}
	}

	static double[] cross(double[] a, double[] b) {
		return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
	}

	static double[] norm(double[] a) {
		double l = Math.max(Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]), 1e-12);
		return new double[] {a[0] / l, a[1] / l, a[2] / l};
	}

	static double dot(double[] a, double[] b) {
		return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
	}

	/** A plate as it was on the mount: what `Slab::new` needs of the mount's tables. */
	public static final class Rock {
		public int id;
		public double[] rest;
		public double[] v;
		public double tr, tau;
		/** (x, z) */
		public double[] axis;
		public double spin, th;
		/** (a, b) */
		public double[] plane;
		/** Its columns: their place from the vent (the mount's grid, VM_STEP apart), the land's top at the burst, the material, how far from the smaller breaks. */
		public List<RockCol> cols = new ArrayList<>();
	}

	public record RockCol(int i, int k, float top, int m, int kind, float d2) {}

	/** How thick a thrown plate is at (x, z) of the mount, a share of its thickness (volcano_mount.wgsl's vl_thk). */
	public static double vlThk(double x, double z) {
		double a = StrictMath.sin(x * 0.083 + 1.3 * StrictMath.sin(z * 0.047)) * StrictMath.sin(z * 0.071 - 0.9);
		double b = StrictMath.sin(x * 0.19 - z * 0.13 + 0.7) * StrictMath.sin(z * 0.17 + x * 0.05);
		return 0.82 + 0.13 * a + 0.05 * b;
	}

	/** How high the earth stands round a plate: a grid from `o`, `n` by `m`, `VL_TS` apart. */
	static final class Fall {
		double ox, oz;
		int n, m;
		float[] t = new float[0];
	}

	/** A stretch of a world column inside a plate, from the vent's ground, with how high the plate's top is along that line. */
	static final class Stretch {
		double y0, y1, top, h1;

		Stretch(double y0, double y1, double top, double h1) {
			this.y0 = y0;
			this.y1 = y1;
			this.top = top;
			this.h1 = h1;
		}
	}

	record Cell(int j, float u, float v) {}

	static final class Boulder {
		double x, z, r, h, c, s;
		int m;
	}

	/** A broken piece of it stuck in the ground round the foot: a box turned its own way. */
	static final class Spall {
		double[] c;
		double[][] e;
		double[] half;
		String top;
	}

	/** What of its rubble and cracks reach a chunk. */
	static final class Near {
		final List<Integer> rocks = new ArrayList<>(), spalls = new ArrayList<>(), cracks = new ArrayList<>();
	}

	/** A plate come down. */
	public static final class Slab {
		public final int rockId;
		public final Site site;
		public final double hit;
		final double tilt, roll;
		/** The way it lies, its low end first: near the way it came down. */
		public final double[] lay;
		public final double[] rest;
		public final double[] v;
		final double tr, tau;
		public double g;
		final double[] axis;
		final double spin;
		public final double th;
		final double[] plane;
		final int gw, gh;
		final double g0x, g0z;
		final float[] t, thick;
		final int[] mat, cr;
		final float[][] nz = new float[4][];
		int bw, bh, b0x, b0z;
		long[] bits = new long[0];
		final double tmean;
		final double[] longv;
		double s0, s1, wide;
		public final Pose pose = new Pose();
		Fall fall = new Fall();
		double slopeA, slopeB;
		/** Where it comes down (from the vent's ground). */
		public final double[] foot;
		double uTop;
		boolean bitsDone;
		List<int[]> list;
		final List<Boulder> rocks = new ArrayList<>();
		final List<Spall> spalls = new ArrayList<>();
		final List<double[]> cracks = new ArrayList<>();

		public Slab(Rock rock, Site site, double hit, int seed, double g) {
			int i0 = Integer.MAX_VALUE, k0 = Integer.MAX_VALUE, i1 = Integer.MIN_VALUE, k1 = Integer.MIN_VALUE;
			for (RockCol c : rock.cols) {
				i0 = Math.min(i0, c.i);
				k0 = Math.min(k0, c.k);
				i1 = Math.max(i1, c.i);
				k1 = Math.max(k1, c.k);
			}
			// (a row round it: the pass's corners and a walk off its edge find a height there)
			i0 -= 2;
			k0 -= 2;
			gw = i1 + 3 - i0;
			gh = k1 + 3 - k0;
			int n = gw * gh;
			VcUtil.Meter.spend(600L * n);
			g0x = (double) i0 * STEP - HALF;
			g0z = (double) k0 * STEP - HALF;
			double pa = rock.plane[0], pb = rock.plane[1];
			t = new float[n];
			java.util.Arrays.fill(t, Float.MAX_VALUE);
			mat = new int[n];
			cr = new int[n];
			java.util.Arrays.fill(cr, 255);
			double sum = 0.0, xx = 0.0, xz = 0.0, zz = 0.0;
			for (RockCol c : rock.cols) {
				int j = (c.k - k0) * gw + (c.i - i0);
				double dx = (double) c.i * STEP - HALF - rock.rest[0], dz = (double) c.k * STEP - HALF - rock.rest[2];
				double v = (double) c.top - rock.rest[1] - pa * dx - pb * dz;
				t[j] = (float) v;
				mat[j] = (c.m | c.kind << 6) & 0xff;
				cr[j] = (int) Math.min(Math.max(Math.min(c.d2 * 8.0f, 255.0f), 0.0f), 255.0f);
				sum += v;
				xx += dx * dx;
				xz += dx * dz;
				zz += dz * dz;
			}
			tmean = sum / (double) Math.max(rock.cols.size(), 1);
			// (out to the rows round it, from the columns beside each)
			for (int rep = 0; rep < 4; rep++) {
				float[] old = t.clone();
				int[] om = mat.clone();
				for (int k = 0; k < gh; k++) {
					for (int i = 0; i < gw; i++) {
						int j = k * gw + i;
						if (old[j] != Float.MAX_VALUE) {
							continue;
						}
						float s = 0.0f, c = 0.0f;
						int m = 0;
						int[][] nb = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
						for (int[] ab : nb) {
							int ii = i + ab[0], kk = k + ab[1];
							if (ii >= 0 && kk >= 0 && ii < gw && kk < gh) {
								int q = kk * gw + ii;
								if (old[q] != Float.MAX_VALUE) {
									s += old[q];
									c += 1.0f;
									m = om[q];
								}
							}
						}
						if (c > 0.0f) {
							t[j] = s / c;
							mat[j] = m;
						}
					}
				}
			}
			for (int j = 0; j < n; j++) {
				if (t[j] == Float.MAX_VALUE) {
					t[j] = (float) tmean;
				}
			}
			thick = new float[n];
			for (int j = 0; j < n; j++) {
				double x = g0x + (double) (j % gw) * STEP, z = g0z + (double) (j / gw) * STEP;
				thick[j] = (float) (rock.th * vlThk(x, z));
			}
			// (its long way: along it the thing goes into the ground)
			double a = 0.5 * StrictMath.atan2(2.0 * xz, xx - zz);
			double lx = StrictMath.cos(a), lz = StrictMath.sin(a);
			double nx = -pa, nz2 = -pb;
			longv = norm(new double[] {lx, -(nx * lx + nz2 * lz), lz});
			double ss0 = Double.MAX_VALUE, ss1 = -Double.MAX_VALUE, w0 = Double.MAX_VALUE, w1 = -Double.MAX_VALUE;
			for (RockCol c : rock.cols) {
				double dx = (double) c.i * STEP - HALF - rock.rest[0], dz = (double) c.k * STEP - HALF - rock.rest[2];
				double s = dx * longv[0] + dz * longv[2];
				double w = -dx * longv[2] + dz * longv[0];
				ss0 = Math.min(ss0, s);
				ss1 = Math.max(ss1, s);
				w0 = Math.min(w0, w);
				w1 = Math.max(w1, w);
			}
			s0 = ss0;
			s1 = ss1;
			wide = w1 - w0;
			int k = rock.id;
			// (each as it happened to land: most low, the odd one higher; not all lying the way they came, or over the same side)
			tilt = rad(VL_LOW + (VL_STEEP - VL_LOW) * StrictMath.pow(mh(k, seed, 0xd6), 1.6));
			roll = rad(15.0 * (2.0 * mh(k, seed, 0xd7) - 1.0));
			double yaw = rad(42.0 * (2.0 * mh(k, seed, 0xd8) - 1.0));
			lay = new double[] {site.dx * StrictMath.cos(yaw) - site.dz * StrictMath.sin(yaw), site.dx * StrictMath.sin(yaw) + site.dz * StrictMath.cos(yaw)};
			this.rockId = rock.id;
			this.site = site;
			this.hit = hit;
			this.rest = rock.rest.clone();
			this.v = rock.v.clone();
			this.tr = rock.tr;
			this.tau = rock.tau;
			this.g = g;
			this.axis = rock.axis;
			this.spin = rock.spin;
			this.th = rock.th;
			this.plane = rock.plane;
			this.foot = new double[] {site.x, 0.0, site.z};
			setPose(0.0, 0.0, 0.0);
		}

		/**
		 * The pose with the ground `gs` at its foot: its plane to the way it comes down at its tilt, the leading end of its length
		 * the one nearer how it is tumbling, `VL_BURY` of it past where it meets the ground.
		 */
		void setPose(double gs, double slopeA, double slopeB) {
			list = null;
			double[] d = {lay[0], 0.0, lay[1]};
			double cs = StrictMath.cos(tilt), sn = StrictMath.sin(tilt);
			double[] fl = {cs * d[0], -sn, cs * d[2]};
			double[] fn0 = {sn * d[0], cs, sn * d[2]};
			double[] fw0 = norm(cross(fl, fn0));
			double cr2 = StrictMath.cos(roll), sr = StrictMath.sin(roll);
			double[] fnr = new double[3];
			for (int i = 0; i < 3; i++) {
				fnr[i] = fn0[i] * cr2 + fw0[i] * sr;
			}
			double[] fw = norm(cross(fl, fnr));
			// (all of that on the ground it comes down on, not on the level)
			double[] gn = norm(new double[] {-slopeA, 1.0, -slopeB});
			double sf = StrictMath.hypot(gn[0], gn[2]);
			if (sf > 1e-6) {
				double[] k = {gn[2] / sf, 0.0, -gn[0] / sf};
				fl = tip(k, gn, sf, fl);
				fnr = tip(k, gn, sf, fnr);
				fw = tip(k, gn, sf, fw);
			}
			double[] en = norm(new double[] {-plane[0], 1.0, -plane[1]});
			double bestD = 0.0;
			boolean have = false;
			double[][] bestR = null;
			double[] bestC = null;
			double[] qEnd = spinQuat(hit);
			for (double sign : new double[] {1.0, -1.0}) {
				double[] el0 = {longv[0] * sign, longv[1] * sign, longv[2] * sign};
				double dd = dot(el0, en);
				double[] el = norm(new double[] {el0[0] - en[0] * dd, el0[1] - en[1] * dd, el0[2] - en[2] * dd});
				double[] ew = norm(cross(el, en));
				Pose p = new Pose();
				for (int i = 0; i < 3; i++) {
					for (int j = 0; j < 3; j++) {
						p.r[i][j] = fl[i] * el[j] + fnr[i] * en[j] + fw[i] * ew[j];
					}
				}
				// (the point of its middle sheet that stays at the ground: `VL_BURY` back from its leading end)
				double a = sign > 0.0 ? s1 : -s0;
				double b = s1 - s0;
				double sp = sign * (a - VL_BURY * b);
				double mid = tmean - 0.5 * th;
				double[] lp = {longv[0] * sp, longv[1] * sp + mid, longv[2] * sp};
				double[] w = p.world(lp);
				p.c = new double[] {site.x - w[0], gs - w[1], site.z - w[2]};
				double[] q = p.quat();
				double dq = Math.abs(q[0] * qEnd[0] + q[1] * qEnd[1] + q[2] * qEnd[2] + q[3] * qEnd[3]);
				if (!have || dq > bestD) {
					have = true;
					bestD = dq;
					bestR = p.r;
					bestC = p.c;
				}
			}
			for (int i = 0; i < 3; i++) {
				pose.r[i] = bestR[i].clone();
			}
			pose.c = bestC;
			foot[0] = site.x;
			foot[1] = gs;
			foot[2] = site.z;
			this.slopeA = slopeA;
			this.slopeB = slopeB;
			uTop = Math.min(0.5 * th / sn, VL_BURY * (s1 - s0));
		}

		private static double[] tip(double[] k, double[] gn, double sf, double[] v) {
			double[] c = cross(k, v);
			double x = gn[1], d = dot(k, v);
			double[] o = new double[3];
			for (int i = 0; i < 3; i++) {
				o[i] = v[i] * x + c[i] * sf + k[i] * d * (1.0 - x);
			}
			return o;
		}

		/**
		 * The ground under the whole of it, from what's known of the land's height at (x, z): how high at its site and how it
		 * slopes, a plane through what lies under the plate, a little low where the land is rough. {c, a, b} or null.
		 */
		double[] bed(List<double[]> pts, int bx, int bz) {
			double cx = (double) bx + 0.5, cz = (double) bz + 0.5;
			List<Stretch> sp = new ArrayList<>();
			double n = 0.0, sx = 0.0, sz = 0.0, sh = 0.0, xx = 0.0, xz = 0.0, zz = 0.0, xh = 0.0, zh = 0.0;
			double all = 0.0, alls = 0.0;
			for (double[] pt : pts) {
				double h = pt[2];
				all += 1.0;
				alls += h;
				double wx = pt[0] + 0.5 - cx, wz = pt[1] + 0.5 - cz;
				spans(wx, wz, sp);
				if (sp.isEmpty()) {
					continue;
				}
				double dx = wx - site.x, dz = wz - site.z;
				n += 1.0;
				sx += dx;
				sz += dz;
				sh += h;
				xx += dx * dx;
				xz += dx * dz;
				zz += dz * dz;
				xh += dx * h;
				zh += dz * h;
			}
			if (all == 0.0) {
				return null;
			}
			if (n < 8.0) {
				return new double[] {alls / all, 0.0, 0.0};
			}
			// (the plane h = c + a dx + b dz, by least squares, its slope no steeper than the land's own hills)
			double mx = sx / n, mz = sz / n, mhh = sh / n;
			double cxx = xx - n * mx * mx, cxz = xz - n * mx * mz, czz = zz - n * mz * mz, cxh = xh - n * mx * mhh, czh = zh - n * mz * mhh;
			double det = cxx * czz - cxz * cxz;
			double a = 0.0, b = 0.0;
			if (Math.abs(det) > 1.0) {
				a = (cxh * czz - czh * cxz) / det;
				b = (czh * cxx - cxh * cxz) / det;
			}
			double tt = StrictMath.hypot(a, b);
			double most = StrictMath.tan(rad(VL_BANK));
			if (tt > most) {
				a *= most / tt;
				b *= most / tt;
			}
			double c = mhh - a * mx - b * mz;
			double e = 0.0;
			for (double[] pt : pts) {
				double wx = pt[0] + 0.5 - cx, wz = pt[1] + 0.5 - cz;
				spans(wx, wz, sp);
				if (!sp.isEmpty()) {
					double r = pt[2] - (c + a * (wx - site.x) + b * (wz - site.z));
					e += r * r;
				}
			}
			return new double[] {c - Math.min(0.4 * Math.sqrt(e / n), 10.0), a, b};
		}

		/** How the tumble has turned it `t` into the strike, the pass's way. */
		double[] spinQuat(double tt) {
			double a = 0.5 * spin * (tt - tr);
			double s = StrictMath.sin(a), c = StrictMath.cos(a);
			return new double[] {axis[0] * s, 0.0, axis[1] * s, c};
		}

		/** Its middle at `t`, as the pass flies it (vm_flown), before the ease. */
		double[] flown(double tt) {
			double s = Math.max(tt - VL_BRK, 0.0);
			double a = tt - tr - s;
			double eh = VL_TH * (1.0 - StrictMath.exp(-s / VL_TH));
			double vy = v[1] - VL_G * a;
			double[] c = {rest[0] + v[0] * (a + eh), rest[1] + (v[1] - 0.5 * VL_G * a) * a, rest[2] + v[2] * (a + eh)};
			if (s > 0.0) {
				double vt = g * tau;
				c[1] += (vy + vt) * tau * (1.0 - StrictMath.exp(-s / tau)) - vt * s;
			}
			return c;
		}

		/** The aim of its flight: where its middle has to be as it hits, before the ease slides it in. */
		public double[] aim() {
			return new double[] {pose.c[0] - VL_SLIDE * lay[0], pose.c[1], pose.c[2] - VL_SLIDE * lay[1]};
		}

		/** Its pose over ground at `gs`, and the flight that takes it there: how fast it is thrown (its gravity set too). */
		public double[] fly(double gs) {
			setPose(gs, 0.0, 0.0);
			double[] aim = aim();
			double a = VL_BRK - tr;
			double sec = hit - VL_BRK;
			double eh = VL_TH * (1.0 - StrictMath.exp(-sec / VL_TH));
			v[0] = (aim[0] - rest[0]) / (a + eh);
			v[2] = (aim[2] - rest[2]) / (a + eh);
			double vy = v[1] - VL_G * a;
			double y = rest[1] + (v[1] - 0.5 * VL_G * a) * a;
			double e = tau * (1.0 - StrictMath.exp(-sec / tau));
			g = (y + vy * e - aim[1]) / (tau * (sec - e));
			return v.clone();
		}

		/** The pass's words for it (`gone`: when it goes, 0 not yet, under 0 it goes into the ground). */
		public int[] words(double gone) {
			double[] q = pose.quat();
			double[] f = flown(hit);
			double[] d = {pose.c[0] - f[0], pose.c[1] - f[1], pose.c[2] - f[2]};
			double[] w = {q[0], q[1], q[2], q[3], d[0], d[1], d[2], gone, hit - VL_EASE, foot[0], foot[1], foot[2], rockId, lay[0], lay[1], 0.5 * (s1 - s0)};
			VcUtil.Meter.spend(2_000);
			int[] o = new int[w.length];
			for (int i = 0; i < w.length; i++) {
				o[i] = Float.floatToRawIntBits((float) w[i]);
			}
			return o;
		}

		/** Whose columns are whose, block by block, as the pass's broken edges have it. */
		public void setBits(BiPredicate<Integer, Integer> own, int seed) {
			int sd = seed ^ rockId;
			int n = gw * gh;
			double[] scales = {13.0, 8.0, 27.0, 61.0};
			int[] salts = {0x41, 0x42, 0x45, 0x46};
			for (int a = 0; a < 4; a++) {
				nz[a] = new float[n];
				for (int j = 0; j < n; j++) {
					nz[a][j] = (float) VcLand.qnoise(g0x + (double) (j % gw) * STEP, g0z + (double) (j / gw) * STEP, scales[a], sd ^ salts[a]);
				}
			}
			VcUtil.Meter.spend(1_000L * n);
			int istep = (int) STEP;
			bw = (gw - 1) * istep;
			bh = (gh - 1) * istep;
			b0x = (int) g0x;
			b0z = (int) g0z;
			bits = new long[(bw * bh + 63) / 64];
			VcUtil.Meter.spend(2_000L * (gw * gh) + 60L * ((long) bw * bh));
			float[] jx0 = new float[gw * gh], jz0 = new float[gw * gh];
			for (int k = 0; k < gh; k++) {
				for (int i = 0; i < gw; i++) {
					double x = g0x + (double) i * STEP, z = g0z + (double) k * STEP;
					jx0[k * gw + i] = (float) (StrictMath.sin(z * 0.43 + x * 0.11) * 0.8);
					jz0[k * gw + i] = (float) (StrictMath.sin(x * 0.47 - z * 0.13) * 0.8);
				}
			}
			float fstep = (float) STEP;
			for (int bz = 0; bz < bh; bz++) {
				int k = bz / istep;
				float fz = (float) (bz % istep) / fstep;
				for (int bx = 0; bx < bw; bx++) {
					int i = bx / istep;
					float fx = (float) (bx % istep) / fstep;
					int j = k * gw + i;
					float jx = bil(jx0[j], jx0[j + 1], jx0[j + gw], jx0[j + gw + 1], fx, fz);
					float jz = bil(jz0[j], jz0[j + 1], jz0[j + gw], jz0[j + gw + 1], fx, fz);
					// (the pass's: the corner nearest the block, the wander added)
					float gi = (float) i + fx + 0.5f + jx, gk = (float) k + fz + 0.5f + jz;
					if (own.test((int) Math.max(gi, 0.0f), (int) Math.max(gk, 0.0f))) {
						int q = bz * bw + bx;
						bits[q / 64] |= 1L << (q % 64);
					}
				}
			}
			bitsDone = true;
		}

		private static float bil(float a, float b, float c, float d, float fx, float fz) {
			return (a * (1.0f - fx) + b * fx) * (1.0f - fz) + (c * (1.0f - fx) + d * fx) * fz;
		}

		/** The mount's column its grid starts at (for `setBits`): {i0, k0}. */
		public int[] gridCells() {
			return new int[] {(int) ((g0x + HALF) / STEP), (int) ((g0z + HALF) / STEP)};
		}

		private boolean own(double lx, double lz) {
			int x = (int) (lx + rest[0] - (double) b0x), z = (int) (lz + rest[2] - (double) b0z);
			if (x < 0 || z < 0 || x >= bw || z >= bh) {
				return false;
			}
			int q = z * bw + x;
			return (bits[q / 64] >>> (q % 64) & 1L) != 0;
		}

		/** The nearest grid cell and how far into it, at (lx, lz) of its own frame. */
		private Cell cell(double lx, double lz) {
			double u = (lx + rest[0] - g0x) / STEP;
			double v = (lz + rest[2] - g0z) / STEP;
			u = Math.min(Math.max(u, 0.0), (double) (gw - 2) + 0.999);
			v = Math.min(Math.max(v, 0.0), (double) (gh - 2) + 0.999);
			int i = (int) u, k = (int) v;
			return new Cell(k * gw + i, (float) (u - (double) i), (float) (v - (double) k));
		}

		private double lerp(float[] a, Cell c) {
			int j = c.j, w = gw;
			float u = c.u, v = c.v;
			return (double) ((a[j] * (1.0f - u) + a[j + 1] * u) * (1.0f - v) + (a[j + w] * (1.0f - u) + a[j + w + 1] * u) * v);
		}

		/**
		 * The column of the world (wx, wz) from the vent through it: the stretches (from, to) of height that are in it, from the
		 * vent's ground, and for each how high its top and underside are along that line.
		 */
		void spans(double wx, double wz, List<Stretch> out) {
			out.clear();
			Pose p = pose;
			double dx = wx - p.c[0], dy = -p.c[1], dz = wz - p.c[2];
			double[][] r = p.r;
			double[] a = {r[0][0] * dx + r[1][0] * dy + r[2][0] * dz, r[0][1] * dx + r[1][1] * dy + r[2][1] * dz, r[0][2] * dx + r[1][2] * dy + r[2][2] * dz};
			double[] b = {r[1][0], r[1][1], r[1][2]};
			double pa = plane[0], pb = plane[1];
			double h0 = a[1] - pa * a[0] - pb * a[2];
			double h1 = b[1] - pa * b[0] - pb * b[2];
			// (the two faces, each found in a few steps: what's along the line is as good as flat for that)
			double yt = (tmean - h0) / h1;
			for (int i = 0; i < 5; i++) {
				Cell c = cell(a[0] + b[0] * yt, a[2] + b[2] * yt);
				yt = 0.5 * yt + 0.5 * (lerp(t, c) - h0) / h1;
			}
			double yb = yt - th / h1;
			for (int i = 0; i < 6; i++) {
				Cell c = cell(a[0] + b[0] * yb, a[2] + b[2] * yb);
				yb = 0.5 * yb + 0.5 * (lerp(t, c) - lerp(thick, c) - h0) / h1;
			}
			if (yb >= yt) {
				return;
			}
			// (a line through its broken edge is in it only part of the way)
			double y = yb;
			boolean has = false;
			double start = 0.0;
			while (y < yt + 2.9) {
				double yy = Math.min(y, yt);
				boolean inside = own(a[0] + b[0] * yy, a[2] + b[2] * yy);
				if (inside && !has) {
					// (its edge found to within a block and a half)
					double m = yy - 1.5;
					start = m > yb && own(a[0] + b[0] * m, a[2] + b[2] * m) ? m : yy;
					has = true;
				} else if (!inside && has) {
					double m = yy - 1.5;
					out.add(new Stretch(start, own(a[0] + b[0] * m, a[2] + b[2] * m) ? yy : m, yt, h1));
					has = false;
				}
				y += 3.0;
			}
			if (has) {
				out.add(new Stretch(start, yt, yt, h1));
			}
			VcUtil.Meter.spend(1_500);
		}

		/** The material under what stood on it, at the plate's own (lx, lz): {m, kind, crack}. */
		private int[] topMat(double lx, double lz) {
			int u = (int) Math.min(Math.max((lx + rest[0] - g0x) / STEP + 0.5, 0.0), (double) (gw - 1));
			int v = (int) Math.min(Math.max((lz + rest[2] - g0z) / STEP + 0.5, 0.0), (double) (gh - 1));
			int m = mat[v * gw + u];
			return new int[] {m & 63, m >> 6, cr[v * gw + u]};
		}

		/** One column of the plate, blocks from the world's `base` up. `floor`: the lowest worth laying (null: all of it). */
		private void plateCol(Blocks b, int x, int z, double wx, double wz, int gy, Integer floor, List<Stretch> sp) {
			spans(wx, wz, sp);
			for (Stretch s : sp) {
				VcUtil.Meter.spend(1_200);
				int y0 = (int) Math.ceil(s.y0 + (double) gy - 0.5);
				int y1 = Math.min((int) Math.floor(s.y1 + (double) gy - 0.5), 318);
				if (floor != null) {
					y0 = Math.max(y0, floor);
				}
				if (y1 < y0) {
					continue;
				}
				// (what it is at this point of the plate: from the point of the line in the middle of the stretch)
				double[] lp = pose.local(new double[] {wx, 0.5 * (s.y0 + s.y1), wz});
				int[] tm = topMat(lp[0], lp[2]);
				int m = tm[0], kind = tm[1], crack = tm[2];
				Cell c = cell(lp[0], lp[2]);
				double n = lerp(nz[0], c), n2 = lerp(nz[1], c);
				double thk = lerp(thick, c);
				String[] top = lodgedTop(m, kind, n2);
				String surface = top[0], soil = top[1];
				boolean atTop = s.y1 >= s.top - 0.01;
				// (the small breaks in it opened: its top cut down along them, as the pass draws them dark)
				int cut = atTop && crack < 10 ? 2 + (int) (4.0 * (1.0 - (double) crack / 10.0)) : 0;
				y1 -= cut;
				if (y1 < y0) {
					continue;
				}
				// (down from its top: its surface, as thick as its slope's steps; the soil; the rock, darker the deeper; the torn underside)
				int step = 1 + (int) (1.0 / Math.max(Math.abs(pose.r[1][1]), 0.3) - 0.4);
				int topOfSoil = y1 - step;
				double soilD = soil != null ? 3.0 + 4.0 * n : 0.0;
				int ySoil = Math.min(wy(s, soilD + 1.0, gy), topOfSoil);
				int yRock = wy(s, 0.55 * thk + 7.0 * (n2 - 0.5), gy);
				int yUnder = wy(s, thk - 3.0 - 4.0 * n2, gy);
				String burnt = vlBurnt(lerp(nz[2], c), lerp(nz[3], c), n);
				String[] rk = rocks(n, n2);
				String rock = rk[0], deep = rk[1];
				VcLandShape.run(b, x, z, y0, Math.min(yUnder, y1), burnt);
				VcLandShape.run(b, x, z, Math.max(y0, yUnder + 1), Math.min(yRock, y1), deep);
				VcLandShape.run(b, x, z, Math.max(y0, yRock + 1), Math.min(ySoil, y1), rock);
				if (atTop) {
					if (soil != null) {
						VcLandShape.run(b, x, z, Math.max(y0, ySoil + 1), topOfSoil, soil);
					} else {
						VcLandShape.run(b, x, z, Math.max(y0, ySoil + 1), topOfSoil, rock);
					}
					VcLandShape.run(b, x, z, Math.max(y0, topOfSoil + 1), y1, cut > 0 ? "minecraft:tuff" : surface);
				} else {
					VcLandShape.run(b, x, z, Math.max(y0, ySoil + 1), y1, soil != null ? soil : rock);
				}
			}
		}

		private static int wy(Stretch s, double d, int gy) {
			return (int) Math.floor(s.top - d / s.h1 + (double) gy - 0.5);
		}

		/** What it does to the ground: the rubble and cracks round it, worked out once it is known where it stands. */
		void litter(int seed) {
			makeFall();
			int s = seed ^ rockId * 0x9e37;
			double dx = lay[0], dz = lay[1];
			double ax = -dz, az = dx;
			double w = 0.5 * wide;
			double ut = uTop;
			double[] f = foot;
			for (int k = 0; k < 60; k++) {
				double a = mh(k, s, 0xe0);
				// (most heaped at its foot, in front; the rest strewn)
				double u;
				if (a < 0.6) {
					double q = mh(k, s, 0xe1);
					u = ut + 4.0 + 42.0 * (q * q);
				} else {
					u = -ut - 50.0 + (2.0 * ut + 130.0) * mh(k, s, 0xe1);
				}
				double v = (w + 42.0) * (2.0 * mh(k, s, 0xe2) - 1.0);
				double x = f[0] + dx * u + ax * v, z = f[2] + dz * u + az * v;
				double q3 = mh(k, s, 0xe3);
				double r = 1.5 + 6.0 * (q3 * q3 * q3);
				double ang = TAU * mh(k, s, 0xe9);
				Boulder bo = new Boulder();
				bo.x = x;
				bo.z = z;
				bo.r = r;
				bo.h = r * (0.5 + 0.5 * mh(k, s, 0xe4));
				bo.m = (int) (mh(k, s, 0xe5) * 5.0);
				bo.c = StrictMath.cos(ang);
				bo.s = StrictMath.sin(ang);
				rocks.add(bo);
			}
			for (int k = 0; k < 14; k++) {
				double u = -ut * 0.5 + (2.0 * ut + 34.0) * mh(k, s, 0xe6);
				double side = mh(k, s, 0xe7) < 0.5 ? -1.0 : 1.0;
				double v = side * (w * (0.35 + 0.8 * mh(k, s, 0xe8)) + 8.0);
				double x = f[0] + dx * u + ax * v, z = f[2] + dz * u + az * v;
				double len = 9.0 + 15.0 * mh(k, s, 0xe9), wid = 6.0 + 9.0 * mh(k, s, 0xea), thk = 2.5 + 3.0 * mh(k, s, 0xeb);
				double yaw = TAU * mh(k, s, 0xec), dip = rad(30.0 + 40.0 * mh(k, s, 0xed));
				double[] l = {StrictMath.cos(yaw) * StrictMath.cos(dip), -StrictMath.sin(dip), StrictMath.sin(yaw) * StrictMath.cos(dip)};
				double[] n = norm(new double[] {StrictMath.cos(yaw) * StrictMath.sin(dip), StrictMath.cos(dip), StrictMath.sin(yaw) * StrictMath.sin(dip)});
				double[] e = norm(cross(l, n));
				Spall sp = new Spall();
				sp.c = new double[] {x, f[1] + 0.25 * len * StrictMath.sin(dip), z};
				sp.e = new double[][] {l, n, e};
				sp.half = new double[] {len * 0.5, thk * 0.5, wid * 0.5};
				sp.top = mh(k, s, 0xee) < 0.5 ? "minecraft:dirt" : "minecraft:stone";
				spalls.add(sp);
			}
			// (cracks of tuff, out from round it)
			double reach = 0.5 * (s1 - s0);
			for (int k = 0; k < 11; k++) {
				double a = TAU * ((double) k + 0.8 * mh(k, s, 0xf0)) / 11.0;
				double x = f[0] - dx * 0.3 * reach + (0.55 * reach) * StrictMath.cos(a);
				double z = f[2] - dz * 0.3 * reach + (0.55 * reach) * StrictMath.sin(a);
				double q1 = mh(k, s, 0xf1);
				double len = 22.0 + 52.0 * (q1 * q1);
				double bb = a;
				double left = len;
				double wd = 1.8 + 1.8 * mh(k, s, 0xf2);
				int j = 0;
				while (left > 0.0) {
					double st = 4.0 + 6.0 * mh(k * 7 + j, s, 0xf3);
					bb += 1.5 * (mh(k * 7 + j, s, 0xf4) - 0.5);
					double nx = x + st * StrictMath.cos(bb), nz2 = z + st * StrictMath.sin(bb);
					cracks.add(new double[] {x, z, nx, nz2, wd});
					x = nx;
					z = nz2;
					left -= st;
					wd = Math.max(wd * 0.9, 0.7);
					j++;
				}
			}
		}

		/** How high the ground is heaped at (u, v) from the foot, u along its way (negative: dug). */
		private double heap(double u, double v, double n) {
			double w = 0.5 * wide;
			double ut = uTop;
			double size = Math.min(0.7 + (s1 - s0) / 300.0, 1.3);
			double e = 1.0 - smooth(w - 8.0, w + 26.0, Math.abs(v));
			// (a lip in front: what it ploughed up, against its face; and down its sides, less)
			double f = (u - ut - 7.0) / (u > ut + 7.0 ? 15.0 : 7.0);
			double lip = 15.0 * size * bell(f) * e;
			double sv = (Math.abs(v) - w - 8.0) / 11.0;
			double side = 6.0 * size * bell(sv) * smooth(-ut - 50.0, -ut - 10.0, u) * (1.0 - smooth(ut, ut + 20.0, u));
			// (behind it the ground it tore open as it went in, under the overhang)
			double bu = (u + ut + 20.0) / 28.0;
			double dug = 5.0 * bell(bu) * e;
			return (lip + side) * (0.45 + 1.1 * n) - dug * (0.5 + n);
		}

		private static double bell(double x) {
			double k = 1.0 + 0.5 * x * x;
			return 1.0 / (k * k);
		}

		/**
		 * A column's ground: heaped or dug, the trees on it gone, its cracks, its rubble: the world's Y its ground is at afterwards
		 * (null: unknown). `col`: what the read said stands there.
		 */
		private Integer groundCol(Blocks b, int x, int z, double wx, double wz, int gy, Col col, int seed, Near nearOnes) {
			double dx = lay[0], dz = lay[1];
			double ox = wx - foot[0], oz = wz - foot[2];
			double u = ox * dx + oz * dz, v = oz * dx - ox * dz;
			double w = 0.5 * wide;
			double len = s1 - s0;
			boolean near = u > -uTop - 70.0 - 0.3 * len && u < uTop + 90.0 && Math.abs(v) < w + 56.0;
			VcUtil.Meter.spend(420);
			if (!near) {
				return col != null ? Integer.valueOf(col.g) : null;
			}
			double n = VcLand.qnoise(wx, wz, 9.0, seed ^ 0x51);
			double n2 = VcLand.qnoise(wx, wz, 3.5, seed ^ 0x52);
			double h = heap(u, v, 0.65 * n + 0.35 * n2);
			String air = "minecraft:air";
			double cracked = 2.0e9;
			for (int ci : nearOnes.cracks) {
				double[] c = cracks.get(ci);
				double sx = c[2] - c[0], sz = c[3] - c[1];
				double t = Math.min(Math.max(((wx - c[0]) * sx + (wz - c[1]) * sz) / (sx * sx + sz * sz), 0.0), 1.0);
				double ex = wx - c[0] - t * sx, ez = wz - c[1] - t * sz;
				cracked = Math.min(cracked, (ex * ex + ez * ez) / (c[4] * c[4]));
			}
			VcUtil.Meter.spend(30L * nearOnes.cracks.size());
			int hh = (int) RustMath.round(h);
			int g;
			if (col != null) {
				g = col.fluid ? col.top : col.g;
				if (col.top > g) {
					VcLandShape.run(b, x, z, g + 1, col.top, air);
				}
			} else {
				if (hh > 0) {
					VcLandShape.put(b, x, z, 0, hh - 1, heapBlock(n, n2), null, true);
				} else if (hh < 0) {
					VcLandShape.put(b, x, z, hh, -1, air, null, true);
				}
				return null;
			}
			int top = g + hh;
			if (hh > 0) {
				VcLandShape.run(b, x, z, g + 1, top - 1, "minecraft:dirt");
				VcLandShape.run(b, x, z, top, top, heapBlock(n, n2));
			} else if (hh < 0) {
				VcLandShape.run(b, x, z, top + 1, g, air);
				VcLandShape.run(b, x, z, top, top, heapBlock(n, n2));
			}
			if (cracked < 1.0) {
				// (open down the middle, tuff either side)
				if (cracked < 0.2) {
					VcLandShape.run(b, x, z, top - 6, top - 5, "minecraft:tuff");
					VcLandShape.run(b, x, z, top - 4, top, air);
					top -= 5;
				} else {
					VcLandShape.run(b, x, z, top - 3, top, "minecraft:tuff");
				}
			}
			for (int ri : nearOnes.rocks) {
				Boulder r = rocks.get(ri);
				// (broken, not round: its corners by the way it lies, its top in steps)
				double ex = (wx - r.x) / r.r, ez = (wz - r.z) / r.r;
				if (Math.abs(ex) > 1.5 || Math.abs(ez) > 1.5) {
					continue;
				}
				double q = 0.55 * Math.abs(ex * r.c + ez * r.s) + 0.55 * Math.abs(ez * r.c - ex * r.s) + 0.4 * Math.sqrt(ex * ex + ez * ez);
				if (q < 1.0) {
					int y = top + (int) RustMath.round(r.h * Math.sqrt(1.0 - q * q) * (0.7 + 0.6 * n2));
					VcLandShape.run(b, x, z, top, y, boulderBlock(r.m, n2));
					top = y;
				}
			}
			VcUtil.Meter.spend(20L * nearOnes.rocks.size());
			for (int si : nearOnes.spalls) {
				Spall s = spalls.get(si);
				double far = s.half[0] + s.half[2] + 2.0;
				if (Math.abs(wx - s.c[0]) > far || Math.abs(wz - s.c[2]) > far) {
					continue;
				}
				double[] sp = boxSpan(s, wx, wz);
				if (sp != null) {
					int a = (int) Math.ceil(sp[0] + (double) gy - 0.5), c = (int) Math.floor(sp[1] + (double) gy - 0.5);
					int lo = Math.max(a, top - 2);
					VcLandShape.run(b, x, z, lo, c, "minecraft:stone");
					if (c >= lo) {
						VcLandShape.run(b, x, z, c, c, s.top);
					}
				}
			}
			VcUtil.Meter.spend(60L * nearOnes.spalls.size());
			return top;
		}

		/**
		 * What lies under it where it stands clear of the ground: the land it came down on, crushed and shoved up under it, so
		 * nothing of it is held up by air. `sp`: its stretches in this column, `g` the ground's top as `groundCol` left it.
		 */
		private void under(Blocks b, int x, int z, double wx, double wz, int gy, int g, Col c, List<Stretch> sp, int seed) {
			if (sp.isEmpty()) {
				return;
			}
			double low = sp.get(0).y0;
			for (Stretch s : sp) {
				low = Math.min(low, s.y0);
			}
			int y = (int) Math.ceil(low + (double) gy - 0.5) - 1;
			if (y <= g) {
				return;
			}
			double n = VcLand.qnoise(wx, wz, 17.0, seed ^ 0x53);
			int bed = c.fluid ? c.g + 1 : g + 1;
			// (in beds, whose edges wander: a stripe of its own to a column would show as bars down its face)
			double h = (double) (y - bed + 1);
			int a = bed + (int) (h * (0.35 + 0.3 * n));
			int d = Math.max(y - 1 - (int) (2.0 + 4.0 * n), a);
			VcLandShape.run(b, x, z, bed, a, "minecraft:tuff");
			VcLandShape.run(b, x, z, a + 1, d, "minecraft:cobbled_deepslate");
			VcLandShape.run(b, x, z, d + 1, y, "minecraft:coarse_dirt");
			if (c.top > y) {
				VcLandShape.run(b, x, z, y + 1, c.top, "minecraft:air");
			}
			VcUtil.Meter.spend(800);
		}

		/**
		 * How high the earth shoved up against it stands round it, coarsely, from the vent's ground: most of the way up it,
		 * falling away `VL_FALL` a block from there. Once, as it comes to rest.
		 */
		private void makeFall() {
			double st = VL_TS;
			double x0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
			for (int k = 0; k < gh; k++) {
				for (int i = 0; i < gw; i++) {
					if (cr[k * gw + i] != 255) {
						double lx = g0x + (double) i * STEP - rest[0], lz = g0z + (double) k * STEP - rest[2];
						double[] w = pose.world(new double[] {lx, (double) t[k * gw + i] + plane[0] * lx + plane[1] * lz, lz});
						x0 = Math.min(x0, w[0]);
						z0 = Math.min(z0, w[2]);
						x1 = Math.max(x1, w[0]);
						z1 = Math.max(z1, w[2]);
					}
				}
			}
			double ox = Math.floor((x0 - VL_TALL) / st) * st, oz = Math.floor((z0 - VL_TALL) / st) * st;
			int n = (int) ((x1 + VL_TALL - ox) / st) + 2, m = (int) ((z1 + VL_TALL - oz) / st) + 2;
			float[] tt = new float[n * m];
			java.util.Arrays.fill(tt, -Float.MAX_VALUE);
			List<Stretch> sp = new ArrayList<>(3);
			for (int k = 0; k < m; k++) {
				for (int i = 0; i < n; i++) {
					spans(ox + st * (double) i, oz + st * (double) k, sp);
					// (up its edge a good way, so its broken side stands out of a slope of its own wreckage, never a bare wall)
					if (!sp.isEmpty()) {
						double lo = sp.get(0).y0, hi = sp.get(0).y1;
						for (Stretch s : sp) {
							lo = Math.min(lo, s.y0);
							hi = Math.max(hi, s.y1);
						}
						tt[k * n + i] = (float) (lo + VL_UP * (hi - lo));
					}
				}
			}
			float d1 = (float) (VL_FALL * st), d2 = (float) (VL_FALL * st * Math.sqrt(2.0));
			int[][] fwd = {{-1, 0}, {0, -1}, {-1, -1}, {1, -1}};
			float[] fd = {d1, d1, d2, d2};
			int[][] bwd = {{1, 0}, {0, 1}, {1, 1}, {-1, 1}};
			for (int k = 0; k < m; k++) {
				for (int i = 0; i < n; i++) {
					relax(tt, n, m, k, i, fwd, fd);
				}
			}
			for (int k = m - 1; k >= 0; k--) {
				for (int i = n - 1; i >= 0; i--) {
					relax(tt, n, m, k, i, bwd, fd);
				}
			}
			VcUtil.Meter.spend(40L * ((long) n * m));
			Fall f = new Fall();
			f.ox = ox;
			f.oz = oz;
			f.n = n;
			f.m = m;
			f.t = tt;
			fall = f;
		}

		private static void relax(float[] t, int n, int m, int k, int i, int[][] rel, float[] d) {
			for (int q = 0; q < 4; q++) {
				int ii = i + rel[q][0], kk = k + rel[q][1];
				if (ii >= 0 && kk >= 0 && ii < n && kk < m) {
					float v = t[kk * n + ii];
					if (v != -Float.MAX_VALUE && v - d[q] > t[k * n + i]) {
						t[k * n + i] = v - d[q];
					}
				}
			}
		}

		/** A column beside it: the earth it shoved up, heaped against its edge so no wall of it stands sheer. */
		private void talus(Blocks b, int x, int z, double wx, double wz, int gy, int g, Col c, int seed) {
			double st = VL_TS;
			Fall f = fall;
			double u = (wx - f.ox) / st, v = (wz - f.oz) / st;
			if (u < 0.0 || v < 0.0 || (int) u + 1 >= f.n || (int) v + 1 >= f.m) {
				return;
			}
			int i = (int) u, k = (int) v;
			float a00 = f.t[k * f.n + i], a10 = f.t[k * f.n + i + 1], a01 = f.t[(k + 1) * f.n + i], a11 = f.t[(k + 1) * f.n + i + 1];
			if (a00 == -Float.MAX_VALUE || a10 == -Float.MAX_VALUE || a01 == -Float.MAX_VALUE || a11 == -Float.MAX_VALUE) {
				return;
			}
			double fu = u - (double) i, fv = v - (double) k;
			double h = ((double) a00 * (1.0 - fu) + (double) a10 * fu) * (1.0 - fv) + ((double) a01 * (1.0 - fu) + (double) a11 * fu) * fv;
			if (h + (double) gy + 4.0 < (double) g) {
				return;
			}
			double n1 = VcLand.qnoise(wx, wz, 7.0, seed ^ 0x54);
			double n2 = VcLand.qnoise(wx, wz, 3.0, seed ^ 0x55);
			VcUtil.Meter.spend(900);
			int y = (int) RustMath.round(h + (double) gy + 5.0 * (n1 - 0.5) + 2.5 * (n2 - 0.5));
			if (y <= g) {
				return;
			}
			int bed = c.fluid ? c.g + 1 : g + 1;
			VcLandShape.run(b, x, z, bed, y - 1, n1 < 0.45 ? "minecraft:dirt" : "minecraft:tuff");
			VcLandShape.run(b, x, z, y, y, heapBlock(n1, n2));
			if (c.top > y) {
				VcLandShape.run(b, x, z, y + 1, c.top, "minecraft:air");
			}
		}

		/** The edits of the chunk with corner (x0, z0): its ground, then the plate. `read`: what stands on each column (null: not said). */
		public Blocks chunk(int x0, int z0, int bx, int bz, int gy, int seed, Col[] read) {
			double cx = (double) bx + 0.5, cz = (double) bz + 0.5;
			Blocks b = new Blocks();
			List<Stretch> sp = new ArrayList<>(3);
			// (what lies round the chunk: most of it lies nowhere near)
			double mx = (double) x0 + 8.0 - cx, mz = (double) z0 + 8.0 - cz;
			Near near = new Near();
			for (int i = 0; i < rocks.size(); i++) {
				Boulder r = rocks.get(i);
				if (inReach(r.x, r.z, r.r, mx, mz)) {
					near.rocks.add(i);
				}
			}
			for (int i = 0; i < spalls.size(); i++) {
				Spall r = spalls.get(i);
				if (inReach(r.c[0], r.c[2], r.half[0] + r.half[2], mx, mz)) {
					near.spalls.add(i);
				}
			}
			for (int i = 0; i < cracks.size(); i++) {
				double[] c = cracks.get(i);
				if (inReach(0.5 * (c[0] + c[2]), 0.5 * (c[1] + c[3]), 0.5 * StrictMath.hypot(c[0] - c[2], c[1] - c[3]) + c[4], mx, mz)) {
					near.cracks.add(i);
				}
			}
			VcUtil.Meter.spend(30L * (rocks.size() + spalls.size() + cracks.size()));
			for (int z = z0; z < z0 + 16; z++) {
				for (int x = x0; x < x0 + 16; x++) {
					double wx = (double) x + 0.5 - cx, wz = (double) z + 0.5 - cz;
					Col col = read != null ? read[(z - z0) * 16 + x - x0] : null;
					Integer g = groundCol(b, x, z, wx, wz, gy, col, seed, near);
					plateCol(b, x, z, wx, wz, gy, g != null ? Integer.valueOf(g - 1) : null, sp);
					if (g != null && col != null) {
						if (sp.isEmpty()) {
							talus(b, x, z, wx, wz, gy, g, col, seed);
						} else {
							under(b, x, z, wx, wz, gy, g, col, sp, seed);
						}
					}
				}
			}
			return b;
		}

		private static boolean inReach(double x, double z, double r, double mx, double mz) {
			return Math.abs(x - mx) < r + 8.5 && Math.abs(z - mz) < r + 8.5;
		}

		/** The chunks it changes (x0, z0 of each), nearest its foot first. */
		public List<int[]> chunks(int bx, int bz) {
			if (list == null) {
				list = workOutChunks(bx, bz);
			}
			return new ArrayList<>(list);
		}

		private List<int[]> workOutChunks(int bx, int bz) {
			double cx = (double) bx + 0.5, cz = (double) bz + 0.5;
			LinkedHashSet<Long> set = new LinkedHashSet<>();
			java.util.function.BiConsumer<Double, Double> add = (x, z) -> {
				int a = ((int) Math.floor(x + cx)) >> 4, c = ((int) Math.floor(z + cz)) >> 4;
				set.add(((long) a << 32) | (c & 0xFFFFFFFFL));
			};
			// (the plate: every cell of its grid that's its own, its top and underside)
			for (int k = 0; k < gh; k++) {
				for (int i = 0; i < gw; i++) {
					if (cr[k * gw + i] == 255) {
						continue;
					}
					double lx = g0x + (double) i * STEP - rest[0], lz = g0z + (double) k * STEP - rest[2];
					double tv = (double) t[k * gw + i];
					double y = tv + plane[0] * lx + plane[1] * lz;
					for (double d : new double[] {0.0, th}) {
						double[] w = pose.world(new double[] {lx, y - d, lz});
						add.accept(w[0], w[2]);
					}
				}
			}
			// (the ground round its foot)
			double dx = lay[0], dz = lay[1];
			double ax = -dz, az = dx;
			double w = 0.5 * wide + 50.0;
			double u = -uTop - 60.0;
			while (u < uTop + 90.0) {
				double v = -w;
				while (v <= w) {
					// (no further than its site's chunks are held)
					if (u * u + v * v < (VL_PATCH - 12.0) * (VL_PATCH - 12.0)) {
						add.accept(foot[0] + dx * u + ax * v, foot[2] + dz * u + az * v);
					}
					v += 8.0;
				}
				u += 8.0;
			}
			double fx0 = foot[0], fz0 = foot[2];
			for (double[] c : cracks) {
				if ((c[2] - fx0) * (c[2] - fx0) + (c[3] - fz0) * (c[3] - fz0) < (VL_PATCH - 12.0) * (VL_PATCH - 12.0)) {
					add.accept(c[0], c[1]);
					add.accept(c[2], c[3]);
				}
			}
			// (and all the earth it shoved up reaches: a chunk left out would cut its heap off in a straight wall)
			Fall f = fall;
			for (int k = 0; k < f.m; k++) {
				for (int i = 0; i < f.n; i++) {
					double x = f.ox + (double) (i * VL_TS), z = f.oz + (double) (k * VL_TS);
					double ox = x - foot[0], oz = z - foot[2];
					double y = foot[1] + slopeA * ox + slopeB * oz;
					if ((double) f.t[k * f.n + i] > y - 12.0 && ox * ox + oz * oz < (VL_PATCH - 6.0) * (VL_PATCH - 6.0)) {
						add.accept(x, z);
					}
				}
			}
			List<int[]> out = new ArrayList<>();
			for (long key : set) {
				out.add(new int[] {((int) (key >> 32)) * 16, ((int) key) * 16});
			}
			double fx = foot[0] + cx, fz = foot[2] + cz;
			out.sort(java.util.Comparator.comparingLong(c -> (long) (((double) c[0] + 8.0 - fx) * ((double) c[0] + 8.0 - fx)
					+ ((double) c[1] + 8.0 - fz) * ((double) c[1] + 8.0 - fz))));
			VcUtil.Meter.spend(200L * ((long) gw * gh + out.size()));
			return out;
		}

		/** Whether (wx, wz) from the vent lies in its reach: the land's work leaves it alone. */
		public boolean covers(double wx, double wz) {
			double ox = wx - foot[0], oz = wz - foot[2];
			double u = ox * lay[0] + oz * lay[1], v = oz * lay[0] - ox * lay[1];
			return Math.abs(v) < 0.5 * wide + 40.0 && u > -(s1 - s0) - 10.0 && u < uTop + 70.0;
		}

		/** The columns asked about it: across the way it comes down, where it meets the ground, and a column of each chunk. */
		int[] askedCols(int bx, int bz) {
			double cx = (double) bx + 0.5, cz = (double) bz + 0.5;
			double dx = lay[0], dz = lay[1];
			double ax = -dz, az = dx;
			double w = 0.5 * wide + 8.0;
			double ut = Math.min(uTop, 32.0) + 8.0;
			List<int[]> out = new ArrayList<>();
			double u = -ut;
			while (u <= ut) {
				double v = -w;
				while (v <= w) {
					out.add(new int[] {(int) Math.floor(foot[0] + dx * u + ax * v + cx), (int) Math.floor(foot[2] + dz * u + az * v + cz)});
					v += 7.0;
				}
				u += 7.0;
			}
			for (int[] c : chunks(bx, bz)) {
				out.add(new int[] {c[0] + 8, c[1] + 8});
			}
			VcUtil.Meter.spend(100L * out.size());
			int[] flat = new int[out.size() * 2];
			for (int i = 0; i < out.size(); i++) {
				flat[2 * i] = out.get(i)[0];
				flat[2 * i + 1] = out.get(i)[1];
			}
			return flat;
		}

		/** Whether the player (`p`, from the vent) is in or right by the plate as it comes down. */
		boolean nearPlayer(double[] p) {
			List<Stretch> sp = new ArrayList<>();
			double[][] off = {{0.0, 0.0}, {6.0, 0.0}, {-6.0, 0.0}, {0.0, 6.0}, {0.0, -6.0}};
			for (double[] ab : off) {
				spans(p[0] + ab[0], p[2] + ab[1], sp);
				for (Stretch t : sp) {
					if (t.y1 > p[1] - 8.0 && t.y0 < p[1] + 8.0) {
						return true;
					}
				}
			}
			return false;
		}
	}

	/** The vertical line (x, z) through a box: {y0, y1} or null. */
	static double[] boxSpan(Spall s, double wx, double wz) {
		double y0 = -1.0e9, y1 = 1.0e9;
		for (int i = 0; i < 3; i++) {
			double[] e = s.e[i];
			double base = (wx - s.c[0]) * e[0] + (wz - s.c[2]) * e[2] - s.c[1] * e[1];
			double h = s.half[i];
			if (Math.abs(e[1]) < 1e-6) {
				if (Math.abs(base) > h) {
					return null;
				}
				continue;
			}
			double a = (-h - base) / e[1], b = (h - base) / e[1];
			y0 = Math.max(y0, Math.min(a, b));
			y1 = Math.min(y1, Math.max(a, b));
		}
		return y1 > y0 ? new double[] {y0, y1} : null;
	}

	/** What its top is: {the block on top, the soil under that (null: rock to the top)}. */
	static String[] lodgedTop(int m, int kind, double n) {
		String dirt = "minecraft:dirt";
		if (kind == 3 || m == 10 || m == 11) {
			return new String[] {"minecraft:snow_block", dirt};
		}
		switch (m) {
			case 3:
				return new String[] {"minecraft:coarse_dirt", dirt};
			case 4:
				return new String[] {"minecraft:podzol", dirt};
			case 6:
				return new String[] {"minecraft:mud", dirt};
			case 9:
				return new String[] {"minecraft:mycelium", dirt};
			case 12:
			case 13:
				return new String[] {"minecraft:stone", null};
			case 14:
				return new String[] {"minecraft:andesite", null};
			case 15:
				return new String[] {"minecraft:diorite", null};
			case 16:
				return new String[] {"minecraft:granite", null};
			case 17:
				return new String[] {"minecraft:tuff", null};
			case 19:
				return new String[] {"minecraft:calcite", null};
			case 20:
				return new String[] {"minecraft:gravel", null};
			case 21:
				return new String[] {"minecraft:sand", "minecraft:sandstone"};
			case 22:
				return new String[] {"minecraft:red_sand", "minecraft:red_sandstone"};
			case 23:
				return new String[] {"minecraft:clay", dirt};
			default:
				break;
		}
		// (what was water drained off it: its bed)
		if (kind == 2 || m == 25) {
			return new String[] {n < 0.5 ? "minecraft:gravel" : "minecraft:clay", null};
		}
		return new String[] {"minecraft:grass_block", dirt};
	}

	/** The rock in it: the upper and the deeper, in patches. */
	static String[] rocks(double n, double n2) {
		String rock = n < 0.34 ? "minecraft:andesite" : n2 > 0.72 ? "minecraft:cobblestone" : "minecraft:stone";
		String deep = n < 0.42 ? "minecraft:tuff" : n2 > 0.6 ? "minecraft:cobbled_deepslate" : "minecraft:deepslate";
		return new String[] {rock, deep};
	}

	/** Its underside: torn dark rock, a few veins of what still burns. */
	static String vlBurnt(double n27, double n61, double n) {
		boolean vein = Math.abs(n27 - 0.5) < 0.022 && n61 > 0.46;
		if (vein) {
			return "minecraft:magma_block";
		} else if (n < 0.45) {
			return "minecraft:basalt";
		} else if (n < 0.72) {
			return "minecraft:blackstone";
		}
		return "minecraft:smooth_basalt";
	}

	static String heapBlock(double n, double n2) {
		if (n2 > 0.74) {
			return "minecraft:gravel";
		} else if (n < 0.3) {
			return "minecraft:rooted_dirt";
		} else if (n2 < 0.28) {
			return "minecraft:cobblestone";
		}
		return "minecraft:coarse_dirt";
	}

	static String boulderBlock(int m, double n) {
		switch (m) {
			case 0:
				return "minecraft:stone";
			case 1:
				return "minecraft:tuff";
			case 2:
				return n < 0.5 ? "minecraft:basalt" : "minecraft:blackstone";
			case 3:
				return "minecraft:cobbled_deepslate";
			default:
				return "minecraft:andesite";
		}
	}
}
