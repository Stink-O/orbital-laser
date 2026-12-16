package dev.orbital.skybreak;

import static dev.orbital.util.RustMath.smooth01;
import static dev.orbital.skybreak.SbUtil.TAU;
import static dev.orbital.util.RustMath.mh;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import dev.orbital.util.RustMath;

/**
 * The crack pattern, the panes and the pieces of the shattered middle (skybreak.rs: `Mesh`, `sb_shards`, `sb_fragments`,
 * `sb_crushed`, `sb_table`) and the constants the pass's table is laid out by (keep the SB_* offsets in step with
 * skybreak.wgsl's).
 */
final class SbMesh {
	private SbMesh() {}

	/** The sky's pane, this far over the target's ground. */
	static final double SB_H = 560.0;
	static final int SB_K = 15;
	static final int SB_NC = 14;
	static final int SB_NS2 = 10;
	static final double SB_FAR = 7000.0;
	static final double SB_MIDDLE = 105.0;
	private static final double SB_INNER = 0.8;
	static final double SB_OPEN = 75.0;
	/** The strike's length. */
	static final float SB_LEN = 49.5f;
	static final float SB_LEAD = 8.75f;
	static final float SB_CRACK = SB_LEAD + 0.25f;
	static final float SB_COLLAPSE = SB_CRACK + 0.03f;
	private static final float SB_FIRST = SB_LEAD + 8.0f;
	private static final float SB_EVERY = 1.45f;
	private static final float SB_FALL = 5.3f;
	static final int SB_NS = 7;
	static final double SB_APART = 118.0;
	static final double SB_BIG = 92.0;
	static final double SB_ME = 120.0;
	static final double SB_IN = 0.12;
	static final float SB_LOCK = SB_LEAD + 10.4f;
	static final float SB_SLAM = 0.34f;
	static final float SB_SETTLE = 0.85f;
	static final float SB_HEAL = 40.0f;
	static final int SB_KILL = 70;
	static final int SB_THROWN = 26;
	/** A pane sags this long before it breaks free; the fall's roar starts this long before its pane lands. */
	static final float SB_SAG = 1.3f;
	static final float SB_FALL_SND = 4.6f;

	// ---- the table (render.set-data) ----
	static final int SB_SEC = 32;
	static final int SB_SECW = 8 + 2 * (SB_NC + 2 * SB_NS2);
	static final int SB_RAD = SB_SEC + SB_K * SB_SECW;
	static final int SB_CELL = SB_RAD + 4 * SB_K;
	static final int SB_CPS = 64;
	static final int SB_SH = SB_CELL + SB_K * SB_CPS;
	static final int SB_SW = 40;
	static final int SB_FR = SB_SH + SB_NS * SB_SW;
	static final int SB_FW = 16;
	static final int SB_NF = 40;
	static final int SB_HF = SB_FR + SB_NF * SB_FW;
	static final int SB_HF_N = 48;
	static final double SB_HF_STEP = 16.0;
	static final int SB_WORDS = SB_HF + SB_HF_N * SB_HF_N;

	static final int SB_NF_OUTER = 14;
	static final int SB_DRAGGED = 3;

	/** How far out the middle falls in sector k: uneven, so the hole it leaves is ragged, not round. */
	static double middle(int seed, int k) {
		return SB_MIDDLE * (0.65 + 0.7 * mh(k, seed, 0x5f));
	}

	/** How near the middle a cell comes (0 if it holds it). */
	static double near(double[][] p) {
		boolean inside = true;
		for (int i = 0; i < p.length; i++) {
			double[] a = p[i], b = p[(i + 1) % p.length];
			if (!(a[0] * b[1] - b[0] * a[1] >= 0.0)) {
				inside = false;
				break;
			}
		}
		if (inside) {
			return 0.0;
		}
		double best = Double.MAX_VALUE;
		for (int i = 0; i < p.length; i++) {
			double[] a = p[i], b = p[(i + 1) % p.length];
			double ex = b[0] - a[0], ez = b[1] - a[1];
			double h = RustMath.maxMin((-a[0] * ex - a[1] * ez) / Math.max(ex * ex + ez * ez, 1e-9), 0.0, 1.0);
			best = Math.min(best, Math.hypot(a[0] + ex * h, a[1] + ez * h));
		}
		return best;
	}

	/** One sector: its radial's bearing, its whole chords, its fork and the chords either side of it. */
	static final class Sector {
		double a;
		List<double[]> full = new ArrayList<>();
		int fork;
		double b, tf;
		List<double[]> ca = new ArrayList<>(), cb = new ArrayList<>();
	}

	/** A crack running straight out: where it starts, its bearing. */
	record Line(double[] o, double[] d) {
		double[] at(double t) {
			return new double[] {o[0] + d[0] * t, o[1] + d[1] * t};
		}
	}

	static double[] unit(double a) {
		return new double[] {Math.cos(a), Math.sin(a)};
	}

	/** Chords out from radius `r0` to `r1`, as glass breaks (see skybreak.rs). */
	static List<double[]> chords(int seed, int key, double r0, double r1, int most) {
		List<double[]> out = new ArrayList<>();
		final int kk = key * 64;
		double dens = 0.7 + 0.8 * mh(kk + 63, seed, 0x75);
		double r = r0;
		int n = 0;
		double lo = 0.0, ro = 0.0;
		while (out.size() < most && n < 60) {
			double g = 0.2 + 0.6 * smooth01((r - 40.0) / 300.0) + 0.5 * smooth01((r - 400.0) / 1500.0);
			double step = Math.max(r, 6.0) * g * dens * (0.6 + 0.8 * mh(kk + n, seed, 0x70));
			r += Math.max(step, 4.0);
			if (r >= r1) {
				break;
			}
			double sl = step * (0.55 + 0.45 * smooth01((r - 80.0) / 300.0)) * (mh(kk + n, seed, 0x71) - 0.5);
			double tl = r + sl, tr = r - sl;
			n += 1;
			if (out.size() > 1 && mh(kk + n, seed, 0x72) < 0.22 + 0.35 * smooth01((r - 150.0) / 1200.0)) {
				continue;
			}
			if (tl > lo + 3.0 && tr > ro + 3.0) {
				out.add(new double[] {tl, tr});
				lo = tl;
				ro = tr;
			}
		}
		return out;
	}

	/** One cell of the pattern: (part 0 whole, 1 the fork's near side, 2 its far side; n; corners, counter-clockwise). */
	record Cell(int part, int n, double[][] poly) {}

	/** The crack pattern. */
	static final class Mesh {
		final List<Sector> sec = new ArrayList<>();
		final double[] t0 = new double[SB_K], dur = new double[SB_K], bt0 = new double[SB_K], bdur = new double[SB_K];

		/** The mesh for a player at `me` (from the target's ground point). */
		Mesh(int seed, double[] me) {
			double step = TAU / SB_K;
			double a0 = TAU * mh(0, seed, 0x50);
			double[] base = new double[SB_K];
			for (int k = 0; k < SB_K; k++) {
				base[k] = a0 + step * (k + 0.62 * (mh(k, seed, 0x51) - 0.5));
			}
			for (int k = 0; k < SB_K; k++) {
				double a = base[k], a1 = k + 1 < SB_K ? base[k + 1] : base[0] + TAU;
				double width = a1 - a;
				int ku = k;
				boolean forked = mh(ku, seed, 0x57) < 0.82;
				double rf = 60.0 + 200.0 * Math.pow(mh(ku, seed, 0x58), 1.3);
				Sector s = new Sector();
				s.a = a;
				s.full = chords(seed, ku * 3, 6.0 + 6.0 * mh(ku, seed, 0x59), forked ? rf : 0.6 * SB_FAR, SB_NC);
				if (forked && !s.full.isEmpty()) {
					s.fork = mh(ku, seed, 0x5a) < 0.5 ? 1 : 2;
					double alpha = width * (0.25 + 0.2 * mh(ku, seed, 0x5b));
					s.b = s.fork == 1 ? a + alpha : a1 - alpha;
					double[] last = s.full.get(s.full.size() - 1);
					s.tf = s.fork == 1 ? last[0] : last[1];
					double[] f = new Line(new double[2], unit(s.fork == 1 ? a : a1)).at(s.tf);
					double[] bd = unit(s.b);
					double fd = f[0] * bd[0] + f[1] * bd[1];
					double ff = f[0] * f[0] + f[1] * f[1];
					java.util.function.DoubleUnaryOperator along = r -> Math.sqrt(Math.max(fd * fd - ff + r * r, 0.0)) - fd;
					double r0 = Math.max(last[0], last[1]);
					List<double[]> ca = chords(seed, ku * 3 + 1, r0 + 6.0, 0.6 * SB_FAR, SB_NS2);
					List<double[]> cb = chords(seed, ku * 3 + 2, r0, 0.6 * SB_FAR, SB_NS2);
					if (s.fork == 1) {
						s.ca = conv(ca, true, along);
						s.cb = conv(cb, false, along);
					} else {
						s.ca = conv(ca, false, along);
						s.cb = conv(cb, true, along);
					}
				}
				sec.add(s);
			}
			double away = Math.hypot(me[0], me[2]) > 1.0 ? Math.atan2(-me[2], -me[0]) : TAU * mh(1, seed, 0x54);
			int ka = nearest(base, away - 0.3);
			int kcRaw = nearest(base, away + 0.3);
			int kc = kcRaw != ka ? kcRaw : -1;
			int kb = nearest(base, away + Math.PI);
			for (int k = 0; k < SB_K; k++) {
				double off = Math.min(angOff(base[k], base[ka]), angOff(base[k], base[kb]));
				if (k == ka || k == kb || k == kc) {
					t0[k] = (double) SB_CRACK + (k == kb ? 0.006 : k == kc ? 0.012 : 0.0);
					dur[k] = 0.26;
				} else {
					t0[k] = (double) SB_CRACK + 0.008 + 0.018 * off / Math.PI * 2.0 + 0.014 * mh(k, seed, 0x55);
					dur[k] = 0.28 + 0.08 * mh(k, seed, 0x56);
				}
			}
			Arrays.fill(bt0, 1.0e9);
			Arrays.fill(bdur, 1.0);
			for (int k = 0; k < SB_K; k++) {
				if (sec.get(k).fork != 0) {
					int kr = sec.get(k).fork == 1 ? k : (k + 1) % SB_K;
					bt0[k] = reachRadial(kr, sec.get(k).tf) + 0.004 + 0.012 * mh(k, seed, 0x5c);
					bdur[k] = 0.3 + 0.08 * mh(k, seed, 0x5d);
				}
			}
		}

		private static List<double[]> conv(List<double[]> c, boolean branchRight, java.util.function.DoubleUnaryOperator along) {
			List<double[]> out = new ArrayList<>();
			for (double[] e : c) {
				out.add(branchRight ? new double[] {e[0], along.applyAsDouble(e[1])} : new double[] {along.applyAsDouble(e[0]), e[1]});
			}
			return out;
		}

		private static int nearest(double[] base, double a) {
			int best = 0;
			for (int x = 1; x < SB_K; x++) {
				if (Double.compare(angOff(base[x], a), angOff(base[best], a)) < 0) {
					best = x;
				}
			}
			return best;
		}

		/** When radial k's crack reaches `t` out. */
		double reachRadial(int k, double t) {
			return t0[k] + dur[k] * (1.0 - Math.sqrt(Math.max(1.0 - t / SB_FAR, 0.0)));
		}

		/** Sector k's cracks: its two radials and its branch. */
		Line[] lines(int k) {
			Sector s = sec.get(k);
			double a1 = k + 1 < SB_K ? sec.get(k + 1).a : sec.get(0).a + TAU;
			Line l0 = new Line(new double[2], unit(s.a));
			Line l1 = new Line(new double[2], unit(a1));
			double[] f = s.fork == 2 ? l1.at(s.tf) : l0.at(s.tf);
			return new Line[] {l0, l1, new Line(f, unit(s.b))};
		}

		/** The cells of sector k, the open ones out to the horizon left out. */
		List<Cell> cells(int k) {
			Sector s = sec.get(k);
			Line[] ls = lines(k);
			Line l0 = ls[0], l1 = ls[1], lb = ls[2];
			List<Cell> out = new ArrayList<>();
			java.util.function.BiConsumer<int[], double[][]> push = (pn, c) -> {
				if (area(c) < 0.0) {
					for (int i = 0, j = c.length - 1; i < j; i++, j--) {
						double[] t = c[i];
						c[i] = c[j];
						c[j] = t;
					}
				}
				out.add(new Cell(pn[0], pn[1], c));
			};
			for (int n = 0; n < s.full.size(); n++) {
				double tl = s.full.get(n)[0], tr = s.full.get(n)[1];
				if (n == 0) {
					push.accept(new int[] {0, 0}, new double[][] {{0.0, 0.0}, l1.at(tr), l0.at(tl)});
				} else {
					double pl = s.full.get(n - 1)[0], pr = s.full.get(n - 1)[1];
					push.accept(new int[] {0, n}, new double[][] {l0.at(pl), l1.at(pr), l1.at(tr), l0.at(tl)});
				}
			}
			if (s.fork != 0) {
				Line al = s.fork == 1 ? l0 : lb, ar = s.fork == 1 ? lb : l1;
				Line bl = s.fork == 1 ? lb : l0, brl = s.fork == 1 ? l1 : lb;
				double[] f = lb.o();
				for (int n = 0; n < s.ca.size(); n++) {
					double tl = s.ca.get(n)[0], tr = s.ca.get(n)[1];
					if (n == 0) {
						push.accept(new int[] {1, 0}, new double[][] {f, ar.at(tr), al.at(tl)});
					} else {
						double pl = s.ca.get(n - 1)[0], pr = s.ca.get(n - 1)[1];
						push.accept(new int[] {1, n}, new double[][] {al.at(pl), ar.at(pr), ar.at(tr), al.at(tl)});
					}
				}
				double[] last = s.full.get(s.full.size() - 1);
				for (int n = 0; n < s.cb.size(); n++) {
					double tl = s.cb.get(n)[0], tr = s.cb.get(n)[1];
					if (n == 0) {
						double[][] inner = s.fork == 1 ? new double[][] {f, l1.at(last[1])} : new double[][] {l0.at(last[0]), f};
						push.accept(new int[] {2, 0}, new double[][] {inner[0], inner[1], brl.at(tr), bl.at(tl)});
					} else {
						double pl = s.cb.get(n - 1)[0], pr = s.cb.get(n - 1)[1];
						push.accept(new int[] {2, n}, new double[][] {bl.at(pl), brl.at(pr), brl.at(tr), bl.at(tl)});
					}
				}
			}
			return out;
		}
	}

	/** How far apart two bearings are, 0 to PI. */
	static double angOff(double a, double b) {
		double d = RustMath.remEuclid(a - b, TAU);
		return Math.min(d, TAU - d);
	}

	/** A polygon's signed area (positive counter-clockwise, x right and z up). */
	static double area(double[][] p) {
		double s = 0.0;
		for (int i = 0; i < p.length; i++) {
			double[] a = p[i], b = p[(i + 1) % p.length];
			s += a[0] * b[1] - b[0] * a[1];
		}
		return s * 0.5;
	}

	static double[] centroid(double[][] p) {
		double cx = 0.0, cz = 0.0, a = 0.0;
		for (int i = 0; i < p.length; i++) {
			double[] u = p[i], v = p[(i + 1) % p.length];
			double c = u[0] * v[1] - v[0] * u[1];
			a += c;
			cx += (u[0] + v[0]) * c;
			cz += (u[1] + v[1]) * c;
		}
		return new double[] {cx / (3.0 * a), cz / (3.0 * a)};
	}

	static boolean convex(double[][] p) {
		for (int i = 0; i < p.length; i++) {
			double[] a = p[i], b = p[(i + 1) % p.length], c = p[(i + 2) % p.length];
			if (!((b[0] - a[0]) * (c[1] - b[1]) - (b[1] - a[1]) * (c[0] - b[0]) > 1.0)) {
				return false;
			}
		}
		return true;
	}

	/** A cell's place in the table. */
	static int cellId(int k, int part, int n) {
		return k * SB_CPS + part * 21 + Math.min(n, 20);
	}

	private static double maxReach(double[][] poly, double[] c) {
		double r = 0.0;
		for (double[] v : poly) {
			r = Math.max(r, Math.hypot(v[0] - c[0], v[1] - c[1]));
		}
		return r;
	}

	private record Cand(double key, int id, double[][] poly, double[] c, double reach) {}

	private record Kept(int id, double[][] poly, double[] c, double[] site) {}

	/** The panes that come down: cells of the pattern 110 to 380 out, the long ones first, where they land, when; in the order they break free. */
	static List<SbShard> shards(Mesh mesh, int seed, double[] me) {
		List<Cand> cand = new ArrayList<>();
		for (int k = 0; k < SB_K; k++) {
			for (Cell cell : mesh.cells(k)) {
				double[][] poly = cell.poly();
				boolean all = true;
				for (double[] v : poly) {
					if (!(Math.hypot(v[0], v[1]) <= middle(seed, k))) {
						all = false;
						break;
					}
				}
				if (poly.length > 4 || !convex(poly) || all) {
					continue;
				}
				double[] c = centroid(poly);
				double rc = Math.hypot(c[0], c[1]);
				if (!(rc >= 95.0 && rc <= 440.0)) {
					continue;
				}
				double reach = maxReach(poly, c);
				if (!(reach >= 26.0 && reach <= SB_BIG + 8.0)) {
					continue;
				}
				double ux = c[0] / rc, uz = c[1] / rc;
				double a0 = Double.MAX_VALUE, a1 = -Double.MAX_VALUE, w0 = Double.MAX_VALUE, w1 = -Double.MAX_VALUE;
				for (double[] v : poly) {
					double s = (v[0] - c[0]) * ux + (v[1] - c[1]) * uz, w = (v[1] - c[1]) * ux - (v[0] - c[0]) * uz;
					a0 = Math.min(a0, s);
					a1 = Math.max(a1, s);
					w0 = Math.min(w0, w);
					w1 = Math.max(w1, w);
				}
				if (w1 - w0 < 18.0 || area(poly) < 1500.0) {
					continue;
				}
				boolean usual = rc >= 105.0 && rc <= 400.0 && reach >= 30.0 && reach <= SB_BIG && w1 - w0 >= 24.0 && area(poly) >= 1700.0;
				double aspect = Math.min((a1 - a0) / Math.max(w1 - w0, 1.0), 4.0);
				int id = cellId(k, cell.part(), cell.n());
				cand.add(new Cand(mh(id, seed, 0x60) - 0.22 * aspect + (usual ? 0.0 : 10.0), id, poly, c, reach));
			}
		}
		cand.sort((x, y) -> Double.compare(x.key, y.key));
		List<Kept> kept = new ArrayList<>();
		for (Cand cd : cand) {
			if (kept.size() >= SB_NS) {
				break;
			}
			double[] site = {cd.c[0] * (1.0 - SB_IN), cd.c[1] * (1.0 - SB_IN)};
			if (Math.hypot(site[0] - me[0], site[1] - me[2]) < SB_ME + cd.reach) {
				continue;
			}
			boolean close = false;
			for (Kept s : kept) {
				if (Math.hypot(s.site[0] - site[0], s.site[1] - site[1]) < SB_APART) {
					close = true;
					break;
				}
			}
			if (close) {
				continue;
			}
			kept.add(new Kept(cd.id, cd.poly, cd.c, site));
		}
		kept.sort((a, b) -> Double.compare(Math.hypot(b.site[0] - me[0], b.site[1] - me[2]), Math.hypot(a.site[0] - me[0], a.site[1] - me[2])));
		List<SbShard> out = new ArrayList<>();
		for (int i = 0; i < kept.size(); i++) {
			Kept kp = kept.get(i);
			double[][] local = new double[kp.poly.length][];
			for (int j = 0; j < local.length; j++) {
				local[j] = new double[] {kp.poly[j][0] - kp.c[0], kp.poly[j][1] - kp.c[1]};
			}
			float tr = SB_FIRST + SB_EVERY * (float) i + 0.4f * ((float) mh(i, seed, 0x61) - 0.5f);
			float hit = tr + SB_FALL + 0.5f * (float) mh(i, seed, 0x62);
			double th = 6.0 + 2.0 * mh(i, seed, 0x63);
			double n = Math.max(Math.hypot(kp.site[0], kp.site[1]), 1.0);
			double[] lay = {-kp.site[0] / n, -kp.site[1] / n};
			out.add(new SbShard(i, kp.id, local, th, kp.c, kp.site, tr, hit, lay, seed));
		}
		return out;
	}

	/** A fragment of the middle: its cell, corners from its middle, middle, when it falls, whether the hand drags it first. */
	static final class Frag {
		final int id;
		final double[][] poly;
		final double[] c;
		float t;
		boolean dragged;

		Frag(int id, double[][] poly, double[] c, float t, boolean dragged) {
			this.id = id;
			this.poly = poly;
			this.c = c;
			this.t = t;
			this.dragged = dragged;
		}

		double radius() {
			double r = 0.0;
			for (double[] v : poly) {
				r = Math.max(r, Math.hypot(v[0], v[1]));
			}
			return r;
		}
	}

	/** The pieces of the shattered middle (every cell no further out than SB_MIDDLE). */
	static List<Frag> fragments(Mesh mesh, int seed) {
		List<Frag> inner = new ArrayList<>(), outer = new ArrayList<>();
		for (int k = 0; k < SB_K; k++) {
			double rm = middle(seed, k), ri = SB_INNER * middle(seed, k);
			for (Cell cell : mesh.cells(k)) {
				double[][] poly = cell.poly();
				double far = 0.0;
				for (double[] v : poly) {
					far = Math.max(far, Math.hypot(v[0], v[1]));
				}
				double nr = near(poly);
				if ((far > rm && nr >= SB_OPEN) || poly.length > 4) {
					continue;
				}
				double[] c = centroid(poly);
				double reach = maxReach(poly, c);
				if (reach < 7.0) {
					continue;
				}
				int id = cellId(k, cell.part(), cell.n());
				double rc = Math.hypot(c[0], c[1]);
				double[][] local = new double[poly.length][];
				for (int j = 0; j < local.length; j++) {
					local[j] = new double[] {poly[j][0] - c[0], poly[j][1] - c[1]};
				}
				if (nr < SB_OPEN) {
					inner.add(new Frag(id, local, c, SB_CRACK + 0.015f * (float) (nr / SB_OPEN), false));
				} else if (far <= ri) {
					float t = SB_COLLAPSE + 0.3f * (float) Math.pow(Math.min(rc / ri, 1.0), 1.2) + 0.08f * (float) mh(id, seed, 0x64);
					inner.add(new Frag(id, local, c, t, false));
				} else {
					double u = RustMath.maxMin((rc - ri) / Math.max(rm - ri, 1.0), 0.0, 1.0);
					float t = SbHand.SB_KNOCK + 0.55f * (float) u + 0.3f * (float) mh(id, seed, 0x64);
					outer.add(new Frag(id, local, c, t, false));
				}
			}
		}
		java.util.Comparator<Frag> big = (a, b) -> Double.compare(b.radius(), a.radius());
		inner.sort(big);
		outer.sort(big);
		while (outer.size() > SB_NF_OUTER) {
			outer.remove(outer.size() - 1);
		}
		while (inner.size() > SB_NF - outer.size()) {
			inner.remove(inner.size() - 1);
		}
		int drag = 0;
		for (Frag f : inner) {
			double rc = Math.hypot(f.c[0], f.c[1]);
			if (drag < SB_DRAGGED && rc >= 16.0 && rc < 60.0) {
				f.t = SbHand.SB_LET_GO + 0.3f * (float) drag + 0.2f * (float) mh(f.id, seed, 0x68);
				f.dragged = true;
				drag++;
			}
		}
		List<Frag> out = new ArrayList<>(inner);
		out.addAll(outer);
		out.sort((a, b) -> Float.compare(a.t, b.t));
		return out;
	}

	/** The cells of the middle too small to fall as pieces: (cell, 63 or 62). */
	static List<int[]> crushed(Mesh mesh, int seed) {
		List<int[]> out = new ArrayList<>();
		for (int k = 0; k < SB_K; k++) {
			for (Cell cell : mesh.cells(k)) {
				double far = 0.0;
				for (double[] v : cell.poly()) {
					far = Math.max(far, Math.hypot(v[0], v[1]));
				}
				double nr = near(cell.poly());
				if (far <= middle(seed, k) || nr < SB_OPEN) {
					out.add(new int[] {cellId(k, cell.part(), cell.n()), far <= SB_INNER * middle(seed, k) || nr < SB_OPEN ? 63 : 62});
				}
			}
		}
		return out;
	}

	/** The pass's table: the sectors, the cracks' runs, the cells, the panes and the fragments (the land's heights later). */
	static int[] table(Mesh mesh, List<SbShard> shards, List<Frag> frags, int seed, boolean terrain) {
		int[] w = new int[SB_HF];
		w[0] = RustMath.bits(shards.size());
		w[1] = RustMath.bits(frags.size());
		w[2] = RustMath.bits(terrain ? 1.0 : 0.0);
		for (int k = 0; k < mesh.sec.size(); k++) {
			Sector s = mesh.sec.get(k);
			int b = SB_SEC + k * SB_SECW;
			w[b] = RustMath.bits(s.a);
			w[b + 1] = RustMath.bits(s.full.size());
			w[b + 2] = RustMath.bits(s.fork);
			w[b + 3] = RustMath.bits(s.b);
			w[b + 4] = RustMath.bits(s.tf);
			w[b + 5] = RustMath.bits(s.ca.size());
			w[b + 6] = RustMath.bits(s.cb.size());
			for (int n = 0; n < s.full.size(); n++) {
				w[b + 8 + 2 * n] = RustMath.bits(s.full.get(n)[0]);
				w[b + 9 + 2 * n] = RustMath.bits(s.full.get(n)[1]);
			}
			for (int n = 0; n < s.ca.size(); n++) {
				w[b + 8 + 2 * SB_NC + 2 * n] = RustMath.bits(s.ca.get(n)[0]);
				w[b + 9 + 2 * SB_NC + 2 * n] = RustMath.bits(s.ca.get(n)[1]);
			}
			for (int n = 0; n < s.cb.size(); n++) {
				w[b + 8 + 2 * (SB_NC + SB_NS2) + 2 * n] = RustMath.bits(s.cb.get(n)[0]);
				w[b + 9 + 2 * (SB_NC + SB_NS2) + 2 * n] = RustMath.bits(s.cb.get(n)[1]);
			}
			w[SB_RAD + 4 * k] = RustMath.bits(mesh.t0[k]);
			w[SB_RAD + 4 * k + 1] = RustMath.bits(mesh.dur[k]);
			w[SB_RAD + 4 * k + 2] = RustMath.bits(mesh.bt0[k]);
			w[SB_RAD + 4 * k + 3] = RustMath.bits(mesh.bdur[k]);
		}
		for (int[] c : crushed(mesh, seed)) {
			w[SB_CELL + c[0]] = c[1];
		}
		for (int i = 0; i < shards.size(); i++) {
			SbShard s = shards.get(i);
			w[SB_CELL + s.cell] = 1 + i;
			System.arraycopy(s.words(0.0), 0, w, SB_SH + i * SB_SW, SB_SW);
		}
		for (int i = 0; i < frags.size(); i++) {
			Frag f = frags.get(i);
			w[SB_CELL + f.id] = 64 + i;
			int b = SB_FR + i * SB_FW;
			for (int n = 0; n < Math.min(f.poly.length, 4); n++) {
				w[b + 2 * n] = RustMath.bits(f.poly[n][0]);
				w[b + 2 * n + 1] = RustMath.bits(f.poly[n][1]);
			}
			if (f.poly.length == 3) {
				w[b + 6] = RustMath.bits(f.poly[2][0]);
				w[b + 7] = RustMath.bits(f.poly[2][1]);
			}
			w[b + 8] = RustMath.bits(f.poly.length);
			w[b + 9] = RustMath.bits(f.c[0]);
			w[b + 10] = RustMath.bits(f.c[1]);
			w[b + 11] = RustMath.bits((double) f.t);
			w[b + 12] = RustMath.bits(TAU * mh(i, seed, 0x65));
			w[b + 13] = RustMath.bits(1.4 + 2.2 * mh(i, seed, 0x66));
			w[b + 14] = RustMath.bits(2.4 + 1.3 * mh(i, seed, 0x67));
			w[b + 15] = RustMath.bits(f.dragged ? 1.0 : 0.0);
		}
		return w;
	}

	/** The land's heights round the target for the pass (its dust follows them): SB_HF_N by SB_HF_N columns, SB_HF_STEP apart. */
	static int[] hfColumns(int bx, int bz) {
		double h = (SB_HF_N - 1.0) * 0.5;
		int[] out = new int[2 * SB_HF_N * SB_HF_N];
		int n = 0;
		for (int k = 0; k < SB_HF_N; k++) {
			for (int i = 0; i < SB_HF_N; i++) {
				out[n++] = bx + (int) RustMath.round((i - h) * SB_HF_STEP);
				out[n++] = bz + (int) RustMath.round((k - h) * SB_HF_STEP);
			}
		}
		return out;
	}

	/** The chunk rows (x0, z0, x1, z1) that hold every chunk within its `r` of any of `sites` (from the target's column `c`). */
	static List<int[]> loadRows(double[] c, List<double[]> sites) {
		TreeSet<int[]> set = new TreeSet<>((a, b) -> a[0] != b[0] ? Integer.compare(a[0], b[0]) : Integer.compare(a[1], b[1]));
		for (double[] st : sites) {
			double r = st[2];
			double x = c[0] + st[0], z = c[1] + st[1];
			int c0x = ((int) Math.floor(x - r)) >> 4, c1x = ((int) Math.floor(x + r)) >> 4;
			int c0z = ((int) Math.floor(z - r)) >> 4, c1z = ((int) Math.floor(z + r)) >> 4;
			for (int cz = c0z; cz <= c1z; cz++) {
				for (int cx = c0x; cx <= c1x; cx++) {
					double x0 = cx * 16, z0 = cz * 16;
					double nx = RustMath.maxMin(x - x0, 0.0, 16.0) + x0 - x;
					double nz = RustMath.maxMin(z - z0, 0.0, 16.0) + z0 - z;
					if (nx * nx + nz * nz <= r * r) {
						set.add(new int[] {cz, cx});
					}
				}
			}
		}
		List<int[]> out = new ArrayList<>();
		int[] run = null;
		for (int[] e : set) {
			int cz = e[0], cx = e[1];
			if (run != null && run[0] == cz && run[2] + 1 == cx) {
				run[2] = cx;
			} else {
				if (run != null) {
					out.add(new int[] {run[1] * 16, run[0] * 16, run[2] * 16 + 15, run[0] * 16 + 15});
				}
				run = new int[] {cz, cx, cx};
			}
		}
		if (run != null) {
			out.add(new int[] {run[1] * 16, run[0] * 16, run[2] * 16 + 15, run[0] * 16 + 15});
		}
		return out;
	}
}
