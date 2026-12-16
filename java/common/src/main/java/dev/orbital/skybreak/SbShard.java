package dev.orbital.skybreak;

import static dev.orbital.skybreak.SbMesh.SB_SW;
import static dev.orbital.skybreak.SbUtil.TAU;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.smooth;

import dev.orbital.Blocks;
import dev.orbital.skybreak.SbCol.Col;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import dev.orbital.util.RustMath;

/**
 * A pane that comes down, and the real land it leaves (sb_lodge.rs's `Shard`, `Pose`): the pass flies it down from the sky into
 * a pose it settles in (lying low on a plane fitted to the ground under it, its leading end a third of its length in the ground),
 * and this works out the blocks: its ground (heaped, cracked, strewn), the pane itself, what is packed under it and heaped
 * against its edges.
 */
final class SbShard {
	/** How much of its length goes into the ground. */
	private static final double SB_BURY = 0.38;
	/** How steeply it lies, degrees, from and to; the steepest bank of ground it follows. */
	private static final double SB_LOW = 11.0, SB_STEEP = 24.0, SB_BANK = 16.0;
	/** How the earth it shoved up falls away from it: blocks down a block out, on a grid this far apart. */
	private static final double SB_FALLOFF = 1.2;
	private static final int SB_TS = 6;
	/** How far up its edge the earth is heaped (a share of its height there). */
	private static final double SB_UP = 0.55;
	private static final double SB_TALL = 34.0;
	/** How far round a site its chunks are force-loaded. */
	static final double SB_PATCH = 152.0;
	/** Everything standing within this (plus half its length) of where it lands is gone; for this much further the trees are felled. */
	static final double SB_CLEAR = 30.0;
	static final double SB_FELL = 32.0;

	static final String[] SKY = {"minecraft:blue_ice", "minecraft:packed_ice", "minecraft:snow_block"};
	static final String CORE = "minecraft:packed_ice";
	static final String RIM = "minecraft:light_blue_stained_glass";
	static final String BACK = "minecraft:obsidian";
	static final String BACK_FLECK = "minecraft:crying_obsidian";

	// ---- what the pane is made of: keep in step with skybreak.wgsl's sb_hash, sb_vn, sb_sky ----
	static double sbHash(int i, int k, int seed) {
		return (RustMath.pcg(i * 73_856_093 ^ k * 19_349_663 ^ seed) & 0xFFFFFFFFL) / 4_294_967_296.0;
	}

	static double sbVn(double x, double z, int seed) {
		double ix = Math.floor(x), iz = Math.floor(z);
		double tx = x - ix, tz = z - iz;
		double sx = tx * tx * (3.0 - 2.0 * tx), sz = tz * tz * (3.0 - 2.0 * tz);
		int i = (int) ix, k = (int) iz;
		double a = sbHash(i, k, seed), b = sbHash(i + 1, k, seed), c = sbHash(i, k + 1, seed), d = sbHash(i + 1, k + 1, seed);
		return a + (b - a) * sx + (c - a) * sz + (a - b - c + d) * sx * sz;
	}

	/** What the sky on a pane shows at (qx, qz) of the pane: 0 its blue, 1 a paler haze, 2 cloud (blocky, in cells of six blocks). */
	static int sbSky(double qx, double qz, int seed) {
		SbUtil.Meter.spend(400);
		double cx = Math.floor(qx / 6.0), cz = Math.floor(qz / 6.0);
		double n = sbVn((cx + 0.5) / 6.0, (cz + 0.5) / 6.0, seed ^ 0x3c1) + 0.16 * (sbHash((int) cx, (int) cz, seed ^ 0x3c2) - 0.5);
		if (n > 0.62) {
			return 2;
		}
		return sbVn(qx / 23.0, qz / 23.0, seed ^ 0x3c3) > 0.66 ? 1 : 0;
	}

	/** Smooth noise from 0 to 1, cheap (one hash a corner): thousands of these a chunk. */
	static double qnoise(double x, double z, double scale, int seed) {
		SbUtil.Meter.spend(110);
		return sbVn(x / scale, z / scale, seed);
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

	private static String boulderBlock(int m, double n) {
		return switch (m) {
			case 0 -> "minecraft:stone";
			case 1 -> "minecraft:tuff";
			case 2 -> n < 0.5 ? "minecraft:coarse_dirt" : "minecraft:dirt";
			case 3 -> "minecraft:cobblestone";
			default -> "minecraft:andesite";
		};
	}

	// ---- vectors ----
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

	/** Its pose: a turn and where it is (its own frame to the world's). */
	static final class Pose {
		double[][] r = {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}};
		double[] c = new double[3];

		double[] world(double[] lp) {
			double[] o = new double[3];
			for (int i = 0; i < 3; i++) {
				o[i] = c[i] + r[i][0] * lp[0] + r[i][1] * lp[1] + r[i][2] * lp[2];
			}
			return o;
		}

		double[] local(double[] w) {
			double[] d = {w[0] - c[0], w[1] - c[1], w[2] - c[2]};
			double[] o = new double[3];
			for (int i = 0; i < 3; i++) {
				o[i] = r[0][i] * d[0] + r[1][i] * d[1] + r[2][i] * d[2];
			}
			return o;
		}

		/** As a quaternion (x, y, z, w) turning its own frame into the world's. */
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
			for (int i = 0; i < 4; i++) {
				q[i] /= n;
			}
			return q;
		}
	}

	private static final class Boulder {
		double x, z, r, h, c, s;
		int m;
	}

	/** A broken piece of it stuck in the ground round the foot: a box turned its own way. */
	private static final class Spall {
		double[] c;
		double[][] e;
		double[] half;
		boolean cloud;
	}

	/** A stretch of a world column inside the pane, from the target's ground. */
	record Stretch(double y0, double y1, double[] a, double[] b) {}

	/** How high the earth stands round it: a grid from `o`, `n` by `m`, `SB_TS` apart. */
	private static final class Fall {
		double ox, oz;
		int n, m;
		float[] t = new float[0];
	}

	/** What of its rubble, broken pieces and cracks reach a chunk. */
	private record Near(List<Integer> rocks, List<Integer> spalls, List<Integer> cracks) {}

	final int i;
	final int cell;
	/** Its corners (x, z) from its middle, counter-clockwise, as it was in the sky. */
	final double[][] poly;
	private final double[][] edges;
	final double th;
	/** Its middle in the sky, when it breaks free, when it lands, where (x, z). */
	final double[] sky;
	float tr, hit;
	final double[] site;
	double[] lay;
	private final double tilt, roll;
	/** Its long way (its own x, z) and how far it reaches along it and across, from its middle. */
	private final double[] along;
	private final double s0, s1, w0, w1;
	Pose pose = new Pose();
	/** Where it comes down (from the target's ground). */
	double[] foot;
	private double slopeA, slopeB;
	private double uTop;
	private Fall fall = new Fall();
	private List<int[]> list;
	private Set<Long> listSet;
	private final Set<Long> done = new HashSet<>();
	private final Map<Long, List<int[]>> spill = new HashMap<>();
	private final List<String> spillBlock = new ArrayList<>();
	private final List<Boulder> rocks = new ArrayList<>();
	private final List<Spall> spalls = new ArrayList<>();
	private final List<double[]> cracks = new ArrayList<>();

	SbShard(int i, int cell, double[][] poly, double th, double[] sky, double[] site, float tr, float hit, double[] lay0, int seed) {
		double xx = 0.0, xz = 0.0, zz = 0.0;
		for (double[] v : poly) {
			xx += v[0] * v[0];
			xz += v[0] * v[1];
			zz += v[1] * v[1];
		}
		double a = 0.5 * Math.atan2(2.0 * xz, xx - zz);
		double[] lg = {Math.cos(a), Math.sin(a)};
		if (lg[0] * lay0[0] + lg[1] * lay0[1] < 0.0) {
			lg = new double[] {-lg[0], -lg[1]};
		}
		double a0 = Double.MAX_VALUE, a1 = -Double.MAX_VALUE, b0 = Double.MAX_VALUE, b1 = -Double.MAX_VALUE;
		for (double[] v : poly) {
			double s = v[0] * lg[0] + v[1] * lg[1];
			double w = -v[0] * lg[1] + v[1] * lg[0];
			a0 = Math.min(a0, s);
			a1 = Math.max(a1, s);
			b0 = Math.min(b0, w);
			b1 = Math.max(b1, w);
		}
		edges = new double[poly.length][];
		for (int k = 0; k < poly.length; k++) {
			double[] p = poly[k], q = poly[(k + 1) % poly.length];
			double ex = q[0] - p[0], ez = q[1] - p[1];
			double l = Math.max(Math.hypot(ex, ez), 1e-9);
			edges[k] = new double[] {p[0], p[1], -ez / l, ex / l};
		}
		int k = i;
		this.tilt = Math.toRadians(SB_LOW + (SB_STEEP - SB_LOW) * Math.pow(mh(k, seed, 0xd6), 1.4));
		this.roll = Math.toRadians(12.0 * (2.0 * mh(k, seed, 0xd7) - 1.0));
		double yaw = Math.toRadians(35.0 * (2.0 * mh(k, seed, 0xd8) - 1.0));
		this.lay = new double[] {lay0[0] * Math.cos(yaw) - lay0[1] * Math.sin(yaw), lay0[0] * Math.sin(yaw) + lay0[1] * Math.cos(yaw)};
		this.i = i;
		this.cell = cell;
		this.poly = poly;
		this.th = th;
		this.sky = sky;
		this.tr = tr;
		this.hit = hit;
		this.site = site;
		this.along = lg;
		this.s0 = a0;
		this.s1 = a1;
		this.w0 = b0;
		this.w1 = b1;
		this.foot = new double[] {site[0], 0.0, site[1]};
		setPose(0.0, 0.0, 0.0);
	}

	/** Its length along its long way. */
	double size() {
		return s1 - s0;
	}

	private double wide() {
		return w1 - w0;
	}

	/** The pose with the ground `gs` at its foot sloping (sa, sb): its long way down the way it lies at its tilt, its sky turned up. */
	void setPose(double gs, double sa, double sb) {
		list = null;
		listSet = null;
		double[] d = {lay[0], 0.0, lay[1]};
		double cs = Math.cos(tilt), sn = Math.sin(tilt);
		double[] fl = {cs * d[0], -sn, cs * d[2]};
		double[] fn0 = {sn * d[0], cs, sn * d[2]};
		double[] fw0 = norm(cross(fl, fn0));
		double cr = Math.cos(roll), sr = Math.sin(roll);
		double[] fnr = norm(new double[] {fn0[0] * cr + fw0[0] * sr, fn0[1] * cr + fw0[1] * sr, fn0[2] * cr + fw0[2] * sr});
		double[] gn = norm(new double[] {-sa, 1.0, -sb});
		double sf = Math.hypot(gn[0], gn[2]);
		if (sf > 1e-6) {
			double[] k = {gn[2] / sf, 0.0, -gn[0] / sf};
			fl = tip(k, gn, sf, fl);
			fnr = tip(k, gn, sf, fnr);
		}
		double[] el = {along[0], 0.0, along[1]};
		double[] en = {0.0, 1.0, 0.0};
		double[] ew = cross(el, en);
		double[] nf = {-fnr[0], -fnr[1], -fnr[2]};
		double[] wf = cross(fl, nf);
		Pose p = new Pose();
		for (int a = 0; a < 3; a++) {
			for (int b = 0; b < 3; b++) {
				p.r[a][b] = fl[a] * el[b] + nf[a] * en[b] + wf[a] * ew[b];
			}
		}
		double sp = s1 - SB_BURY * (s1 - s0);
		double[] lp = {along[0] * sp, 0.0, along[1] * sp};
		double[] w = p.world(lp);
		p.c = new double[] {site[0] - w[0], gs - w[1], site[1] - w[2]};
		pose = p;
		foot = new double[] {site[0], gs, site[1]};
		slopeA = sa;
		slopeB = sb;
		uTop = Math.min(0.5 * th / sn, SB_BURY * (s1 - s0));
	}

	private static double[] tip(double[] k, double[] gn, double sf, double[] v) {
		double[] c = cross(k, v);
		double x = gn[1], d = dot(k, v);
		return new double[] {v[0] * x + c[0] * sf + k[0] * d * (1.0 - x), v[1] * x + c[1] * sf + k[1] * d * (1.0 - x), v[2] * x + c[2] * sf + k[2] * d * (1.0 - x)};
	}

	/** The ground under the whole of it: {height at its site, slope a, slope b} from what is known of the land's heights. */
	private double[] bed(List<double[]> pts, int bx, int bz) {
		double n = pts.size(), sx = 0.0, sz = 0.0, sh = 0.0, xx = 0.0, xz = 0.0, zz = 0.0, xh = 0.0, zh = 0.0;
		if (pts.isEmpty()) {
			return null;
		}
		for (double[] p : pts) {
			double dx = (p[0] - bx) - site[0], dz = (p[1] - bz) - site[1], h = p[2];
			sx += dx;
			sz += dz;
			sh += h;
			xx += dx * dx;
			xz += dx * dz;
			zz += dz * dz;
			xh += dx * h;
			zh += dz * h;
		}
		if (n < 8.0) {
			return new double[] {sh / n, 0.0, 0.0};
		}
		double mx = sx / n, mz = sz / n, mh = sh / n;
		double cxx = xx - n * mx * mx, cxz = xz - n * mx * mz, czz = zz - n * mz * mz, cxh = xh - n * mx * mh, czh = zh - n * mz * mh;
		double det = cxx * czz - cxz * cxz;
		double a = 0.0, b = 0.0;
		if (Math.abs(det) > 1.0) {
			a = (cxh * czz - czh * cxz) / det;
			b = (czh * cxx - cxh * cxz) / det;
		}
		double t = Math.hypot(a, b);
		double most = Math.tan(Math.toRadians(SB_BANK));
		if (t > most) {
			a *= most / t;
			b *= most / t;
		}
		double c = mh - a * mx - b * mz;
		double e = 0.0;
		for (double[] p : pts) {
			double r = p[2] - (c + a * ((p[0] - bx) - site[0]) + b * ((p[1] - bz) - site[1]));
			e += r * r;
		}
		return new double[] {c - Math.min(0.4 * Math.sqrt(e / n), 8.0), a, b};
	}

	/** The pass's words for it (`gone`: when its blocks are all in, 0 not yet, under 0 never: it stays drawn). */
	int[] words(double gone) {
		double[] w = new double[SB_SW];
		for (int n = 0; n < Math.min(poly.length, 4); n++) {
			w[2 * n] = poly[n][0];
			w[2 * n + 1] = poly[n][1];
		}
		if (poly.length == 3) {
			w[6] = poly[2][0];
			w[7] = poly[2][1];
		}
		w[8] = poly.length;
		w[9] = th;
		w[10] = sky[0];
		w[11] = sky[1];
		w[12] = tr;
		w[13] = hit;
		w[14] = gone;
		w[15] = cell;
		double[] q = pose.quat();
		System.arraycopy(q, 0, w, 16, 4);
		System.arraycopy(pose.c, 0, w, 20, 3);
		w[23] = lay[0];
		w[24] = lay[1];
		System.arraycopy(foot, 0, w, 25, 3);
		w[28] = size();
		SbUtil.Meter.spend(2_000);
		int[] o = new int[SB_SW];
		for (int k = 0; k < SB_SW; k++) {
			o[k] = Float.floatToRawIntBits((float) w[k]);
		}
		return o;
	}

	/** The vertical line through (wx, wz) from the target's column: where it is inside the pane, if anywhere. */
	Stretch span(double wx, double wz) {
		SbUtil.Meter.spend(900);
		double[] a = pose.local(new double[] {wx, 0.0, wz});
		double[][] r = pose.r;
		double[] b = {r[1][0], r[1][1], r[1][2]};
		double t0 = -1.0e9, t1 = 1.0e9;
		double h = 0.5 * th - 2e-3;
		if (Math.abs(b[1]) < 1e-6) {
			return null;
		}
		double u = (-h - a[1]) / b[1], v = (h - a[1]) / b[1];
		t0 = Math.max(t0, Math.min(u, v));
		t1 = Math.min(t1, Math.max(u, v));
		int n = poly.length;
		for (int k = 0; k < n; k++) {
			double[] p = poly[k], q = poly[(k + 1) % n];
			double ex = q[0] - p[0], ez = q[1] - p[1];
			double al = ex * (a[2] - p[1]) - ez * (a[0] - p[0]) - 2e-3 * (Math.abs(ex) + Math.abs(ez));
			double be = ex * b[2] - ez * b[0];
			if (Math.abs(be) < 1e-9) {
				if (al < 0.0) {
					return null;
				}
				continue;
			}
			double c = -al / be;
			if (be > 0.0) {
				t0 = Math.max(t0, c);
			} else {
				t1 = Math.min(t1, c);
			}
		}
		return t1 > t0 ? new Stretch(t0, t1, a, b) : null;
	}

	/** How far (its own x, z) is in from its nearest edge. */
	private double inset(double x, double z) {
		double d = Double.MAX_VALUE;
		for (double[] e : edges) {
			d = Math.min(d, (x - e[0]) * e[2] + (z - e[1]) * e[3]);
		}
		return d;
	}

	private String paneBlock(double[] l, double inset, String[] sky0, int x, int y, int z, int seed) {
		double d = l[1] + 0.5 * th;
		if (inset < 1.0) {
			return RIM;
		}
		if (d < 1.15) {
			if (sky0[0] == null) {
				sky0[0] = SKY[sbSky(l[0] + sky[0], l[2] + sky[1], seed)];
			}
			return sky0[0];
		}
		if (d > th - 1.15) {
			return sbHash(x * 7 + y, z, seed ^ 0x3c5) < 0.07 ? BACK_FLECK : BACK;
		}
		return CORE;
	}

	/** One column of the pane, blocks from the world's `gy` up (`floor`: the lowest worth laying, null: all of it). */
	private Stretch paneCol(Blocks b, int x, int z, double wx, double wz, int gy, Integer floor, int seed) {
		Stretch s = span(wx, wz);
		if (s == null) {
			return null;
		}
		int y0 = (int) Math.ceil(s.y0() + gy - 0.5);
		int y1 = Math.min((int) Math.floor(s.y1() + gy - 0.5), 318);
		if (floor != null) {
			y0 = Math.max(y0, floor);
		}
		String runBlock = null;
		int runFrom = 0;
		double[][] lines = new double[6][2];
		for (int k = 0; k < Math.min(edges.length, 6); k++) {
			double[] e = edges[k];
			lines[k] = new double[] {(s.a()[0] - e[0]) * e[2] + (s.a()[2] - e[1]) * e[3], s.b()[0] * e[2] + s.b()[2] * e[3]};
		}
		int ne = Math.min(edges.length, 6);
		String[] sk = {null};
		for (int y = y0; y <= y1; y++) {
			double t = y + 0.5 - gy;
			double[] l = {s.a()[0] + s.b()[0] * t, s.a()[1] + s.b()[1] * t, s.a()[2] + s.b()[2] * t};
			double inset = Double.MAX_VALUE;
			for (int k = 0; k < ne; k++) {
				inset = Math.min(inset, lines[k][0] + lines[k][1] * t);
			}
			String m = paneBlock(l, inset, sk, x, y, z, seed);
			if (runBlock == null) {
				runBlock = m;
				runFrom = y;
			} else if (!runBlock.equals(m)) {
				SbUtil.run(b, x, z, runFrom, y - 1, runBlock);
				runBlock = m;
				runFrom = y;
			}
		}
		if (runBlock != null) {
			SbUtil.run(b, x, z, runFrom, y1, runBlock);
		}
		SbUtil.Meter.spend(600L * Math.max(y1 - y0 + 1, 0) + 1_500);
		return s;
	}

	/** What it does to the ground: the rubble, the broken pieces of it and the cracks round it, once it is known where it stands. */
	void litter(int seed) {
		makeFall();
		rocks.clear();
		spalls.clear();
		cracks.clear();
		int s = seed ^ (i * 0x9e37);
		double dx = lay[0], dz = lay[1];
		double ax = -dz, az = dx;
		double w = 0.5 * wide();
		double ut = uTop;
		double[] f = foot;
		for (int k = 0; k < 46; k++) {
			double a = mh(k, s, 0xe0);
			double u = a < 0.6 ? ut + 4.0 + 36.0 * sq(mh(k, s, 0xe1)) : -ut - 50.0 + (2.0 * ut + 110.0) * mh(k, s, 0xe1);
			double v = (w + 36.0) * (2.0 * mh(k, s, 0xe2) - 1.0);
			double x = f[0] + dx * u + ax * v, z = f[2] + dz * u + az * v;
			double r = 1.5 + 4.5 * cube(mh(k, s, 0xe3));
			double ang = TAU * mh(k, s, 0xe9);
			Boulder bo = new Boulder();
			bo.x = x;
			bo.z = z;
			bo.r = r;
			bo.h = r * (0.5 + 0.5 * mh(k, s, 0xe4));
			bo.m = (int) (mh(k, s, 0xe5) * 5.0);
			bo.c = Math.cos(ang);
			bo.s = Math.sin(ang);
			rocks.add(bo);
		}
		for (int k = 0; k < 12; k++) {
			double u = -ut * 0.5 + (2.0 * ut + 40.0) * mh(k, s, 0xe6);
			double side = mh(k, s, 0xe7) < 0.5 ? -1.0 : 1.0;
			double v = side * (w * (0.3 + 0.8 * mh(k, s, 0xe8)) + 8.0);
			double x = f[0] + dx * u + ax * v, z = f[2] + dz * u + az * v;
			double len = 6.0 + 8.0 * mh(k, s, 0xe9), wid = 4.0 + 6.0 * mh(k, s, 0xea), thk = 2.0 + 2.0 * mh(k, s, 0xeb);
			double yaw = TAU * mh(k, s, 0xec), dip = Math.toRadians(12.0 + 26.0 * mh(k, s, 0xed));
			double[] l = {Math.cos(yaw) * Math.cos(dip), -Math.sin(dip), Math.sin(yaw) * Math.cos(dip)};
			double[] n = norm(new double[] {Math.cos(yaw) * Math.sin(dip), Math.cos(dip), Math.sin(yaw) * Math.sin(dip)});
			double[] e = norm(cross(l, n));
			double gyk = f[1] + slopeA * (x - f[0]) + slopeB * (z - f[2]);
			Spall sp = new Spall();
			sp.c = new double[] {x, gyk + 0.05 * len * Math.sin(dip), z};
			sp.e = new double[][] {l, n, e};
			sp.half = new double[] {len * 0.5, thk * 0.5, wid * 0.5};
			sp.cloud = mh(k, s, 0xee) < 0.3;
			spalls.add(sp);
		}
		double reach = 0.5 * size();
		for (int k = 0; k < 9; k++) {
			double a = TAU * (k + 0.8 * mh(k, s, 0xf0)) / 9.0;
			double x = f[0] - dx * 0.3 * reach + (0.55 * reach) * Math.cos(a), z = f[2] - dz * 0.3 * reach + (0.55 * reach) * Math.sin(a);
			double len = 18.0 + 40.0 * sq(mh(k, s, 0xf1));
			double bb = a;
			double left = len;
			double wd = 1.6 + 1.6 * mh(k, s, 0xf2);
			int j = 0;
			while (left > 0.0) {
				double st = 4.0 + 6.0 * mh(k * 7 + j, s, 0xf3);
				bb += 1.5 * (mh(k * 7 + j, s, 0xf4) - 0.5);
				double nx = x + st * Math.cos(bb), nz = z + st * Math.sin(bb);
				cracks.add(new double[] {x, z, nx, nz, wd});
				x = nx;
				z = nz;
				left -= st;
				wd = Math.max(wd * 0.9, 0.7);
				j++;
			}
		}
	}

	/** How high the ground is heaped at (u, v) from the foot, u along its way (negative: dug). */
	private double heap(double u, double v, double n) {
		double w = 0.5 * wide();
		double ut = uTop;
		double size = Math.min(0.7 + size() / 300.0, 1.3);
		double e = 1.0 - smooth(w - 8.0, w + 24.0, Math.abs(v));
		java.util.function.DoubleUnaryOperator bell = x -> {
			double k = 1.0 + 0.5 * x * x;
			return 1.0 / (k * k);
		};
		double f = (u - ut - 6.0) / (u > ut + 6.0 ? 13.0 : 6.0);
		double lip = 11.0 * size * bell.applyAsDouble(f) * e;
		double sv = (Math.abs(v) - w - 6.0) / 10.0;
		double side = 5.0 * size * bell.applyAsDouble(sv) * smooth(-ut - 40.0, -ut - 8.0, u) * (1.0 - smooth(ut, ut + 18.0, u));
		double dc = Math.hypot(u - 0.3 * ut, v * 0.8) / (0.45 * size() + 6.0);
		double crater = 7.0 * size * Math.max(1.0 - dc * dc, 0.0);
		double bu = (u + ut + 16.0) / 24.0;
		double dug = 4.0 * bell.applyAsDouble(bu) * e;
		return (lip + side) * (0.45 + 1.1 * n) - (dug + crater) * (0.6 + 0.8 * n);
	}

	/** Whether (wx, wz) is in the band past the cleared ground where the trees are felled. */
	boolean felled(double wx, double wz) {
		return Math.hypot(wx - foot[0], wz - foot[2]) < SB_CLEAR + 0.5 * size() + SB_FELL;
	}

	/** Whether (wx, wz) is near enough where it lands that what stood there is gone. */
	boolean cleared(double u, double v, double wx, double wz) {
		double w = 0.5 * wide();
		double len = size();
		return (u > -uTop - 60.0 - 0.3 * len && u < uTop + 70.0 && Math.abs(v) < w + 44.0) || Math.hypot(wx - foot[0], wz - foot[2]) < SB_CLEAR + 0.5 * len;
	}

	/**
	 * A column's ground: heaped or dug, what stood on it gone, its cracks, its rubble, the broken pieces of the pane: the world's Y
	 * its ground is at afterwards (MIN_VALUE where it isn't known). `col`: what the read said stands there.
	 */
	private int groundCol(Blocks b, int x, int z, double wx, double wz, int gy, Col col, int seed, Near near) {
		double dx = lay[0], dz = lay[1];
		double ox = wx - foot[0], oz = wz - foot[2];
		double u = ox * dx + oz * dz, v = oz * dx - ox * dz;
		SbUtil.Meter.spend(1_400);
		if (!cleared(u, v, wx, wz)) {
			if (col != null && felled(wx, wz)) {
				int g = col.fluid() ? col.top() : col.g();
				if (col.top() > g) {
					SbUtil.run(b, x, z, g + 1, col.top(), "minecraft:air");
				}
				return g;
			}
			return col != null ? col.g() : Integer.MIN_VALUE;
		}
		double n = qnoise(wx, wz, 9.0, seed ^ 0x51);
		double n2 = qnoise(wx, wz, 3.5, seed ^ 0x52);
		double h = heap(u, v, 0.65 * n + 0.35 * n2);
		String air = "minecraft:air";
		double cracked = 2.0e9;
		for (int ci : near.cracks()) {
			double[] c = cracks.get(ci);
			double sx = c[2] - c[0], sz = c[3] - c[1];
			double t = RustMath.maxMin(((wx - c[0]) * sx + (wz - c[1]) * sz) / (sx * sx + sz * sz), 0.0, 1.0);
			double ex = wx - c[0] - t * sx, ez = wz - c[1] - t * sz;
			cracked = Math.min(cracked, (ex * ex + ez * ez) / (c[4] * c[4]));
		}
		SbUtil.Meter.spend(30L * near.cracks().size());
		int hh = (int) RustMath.round(h);
		int g;
		if (col != null) {
			g = col.fluid() ? col.top() : col.g();
			if (col.top() > g) {
				SbUtil.run(b, x, z, g + 1, col.top(), air);
			}
		} else {
			if (hh > 0) {
				SbUtil.put(b, x, z, 0, hh - 1, heapBlock(n, n2), null, true);
			} else if (hh < 0) {
				SbUtil.put(b, x, z, hh, -1, air, null, true);
			}
			return Integer.MIN_VALUE;
		}
		int top = g + hh;
		if (hh > 0) {
			SbUtil.run(b, x, z, g + 1, top - 1, "minecraft:dirt");
			SbUtil.run(b, x, z, top, top, heapBlock(n, n2));
		} else if (hh < 0) {
			SbUtil.run(b, x, z, top + 1, g, air);
			SbUtil.run(b, x, z, top, top, heapBlock(n, n2));
		}
		if (cracked < 1.0) {
			if (cracked < 0.2) {
				SbUtil.run(b, x, z, top - 6, top - 5, "minecraft:tuff");
				SbUtil.run(b, x, z, top - 4, top, air);
				top -= 5;
			} else {
				SbUtil.run(b, x, z, top - 3, top, "minecraft:tuff");
			}
		}
		for (int ri : near.rocks()) {
			Boulder r = rocks.get(ri);
			double ex = (wx - r.x) / r.r, ez = (wz - r.z) / r.r;
			if (Math.abs(ex) > 1.5 || Math.abs(ez) > 1.5) {
				continue;
			}
			double q = 0.55 * Math.abs(ex * r.c + ez * r.s) + 0.55 * Math.abs(ez * r.c - ex * r.s) + 0.4 * Math.sqrt(ex * ex + ez * ez);
			if (q < 1.0) {
				int y = top + (int) RustMath.round(r.h * Math.sqrt(1.0 - q * q) * (0.7 + 0.6 * n2));
				SbUtil.run(b, x, z, top, y, boulderBlock(r.m, n2));
				top = y;
			}
		}
		SbUtil.Meter.spend(20L * near.rocks().size());
		for (int si : near.spalls()) {
			Spall s = spalls.get(si);
			double far = s.half[0] + s.half[2] + 2.0;
			if (Math.abs(wx - s.c[0]) > far || Math.abs(wz - s.c[2]) > far) {
				continue;
			}
			double[] sp = boxSpan(s, wx, wz);
			if (sp != null) {
				int a = (int) Math.ceil(sp[0] + gy - 0.5), c = (int) Math.floor(sp[1] + gy - 0.5);
				int lo = Math.max(a, top - 2);
				SbUtil.run(b, x, z, lo, c, CORE);
				if (c >= lo) {
					SbUtil.run(b, x, z, c, c, s.cloud ? SKY[2] : SKY[0]);
				}
			}
		}
		SbUtil.Meter.spend(60L * near.spalls().size());
		return top;
	}

	/** The vertical line (x, z) through a box. */
	private static double[] boxSpan(Spall s, double wx, double wz) {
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
			double a = (-h - base) / e[1], bb = (h - base) / e[1];
			y0 = Math.max(y0, Math.min(a, bb));
			y1 = Math.min(y1, Math.max(a, bb));
		}
		return y1 > y0 ? new double[] {y0, y1} : null;
	}

	/** What lies under it where it stands clear of the ground: the land it came down on, crushed and shoved up under it. */
	private void under(Blocks b, int x, int z, double wx, double wz, int gy, int g, Col c, Stretch s, int seed) {
		int y = (int) Math.ceil(s.y0() + gy - 0.5) - 1;
		if (y <= g) {
			return;
		}
		double n = qnoise(wx, wz, 17.0, seed ^ 0x53);
		int bed = c.fluid() ? c.g() + 1 : g + 1;
		double h = y - bed + 1;
		int a = bed + (int) (h * (0.35 + 0.3 * n));
		int d = Math.max(y - 1 - (int) (2.0 + 3.0 * n), a);
		SbUtil.run(b, x, z, bed, a, n < 0.5 ? "minecraft:tuff" : "minecraft:cobblestone");
		SbUtil.run(b, x, z, a + 1, d, n < 0.4 ? "minecraft:dirt" : "minecraft:coarse_dirt");
		SbUtil.run(b, x, z, d + 1, y, "minecraft:coarse_dirt");
		if (c.top() > y) {
			SbUtil.run(b, x, z, y + 1, c.top(), "minecraft:air");
		}
		SbUtil.Meter.spend(800);
	}

	/** How high the earth shoved up against it stands round it, coarsely. Once, as it comes to rest. */
	private void makeFall() {
		double st = SB_TS;
		double x0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
		for (double[] v : poly) {
			for (double d : new double[] {-0.5 * th, 0.5 * th}) {
				double[] w = pose.world(new double[] {v[0], d, v[1]});
				x0 = Math.min(x0, w[0]);
				z0 = Math.min(z0, w[2]);
				x1 = Math.max(x1, w[0]);
				z1 = Math.max(z1, w[2]);
			}
		}
		double ox = Math.floor((x0 - SB_TALL) / st) * st, oz = Math.floor((z0 - SB_TALL) / st) * st;
		int n = (int) ((x1 + SB_TALL - ox) / st) + 2, m = (int) ((z1 + SB_TALL - oz) / st) + 2;
		final float none = -Float.MAX_VALUE;
		float[] t = new float[n * m];
		java.util.Arrays.fill(t, none);
		for (int k = 0; k < m; k++) {
			for (int ii = 0; ii < n; ii++) {
				Stretch s = span(ox + st * ii, oz + st * k);
				if (s != null) {
					double gk = foot[1] + slopeA * (ox + st * ii - foot[0]) + slopeB * (oz + st * k - foot[2]);
					t[k * n + ii] = (float) (Math.max(gk, s.y0()) + SB_UP * Math.max(s.y0() - gk, 0.0));
				}
			}
		}
		float d1 = (float) (SB_FALLOFF * st), d2 = (float) (SB_FALLOFF * st * 1.4142);
		int[][] fwd = {{-1, 0, 1}, {0, -1, 1}, {-1, -1, 2}, {1, -1, 2}};
		int[][] bwd = {{1, 0, 1}, {0, 1, 1}, {1, 1, 2}, {-1, 1, 2}};
		for (int k = 0; k < m; k++) {
			for (int ii = 0; ii < n; ii++) {
				relax(t, n, m, k, ii, fwd, d1, d2, none);
			}
		}
		for (int k = m - 1; k >= 0; k--) {
			for (int ii = n - 1; ii >= 0; ii--) {
				relax(t, n, m, k, ii, bwd, d1, d2, none);
			}
		}
		SbUtil.Meter.spend(2_600L * n * m);
		Fall f = new Fall();
		f.ox = ox;
		f.oz = oz;
		f.n = n;
		f.m = m;
		f.t = t;
		fall = f;
	}

	private static void relax(float[] t, int n, int m, int k, int i, int[][] rel, float d1, float d2, float none) {
		for (int[] r : rel) {
			int ii = i + r[0], kk = k + r[1];
			float d = r[2] == 1 ? d1 : d2;
			if (ii >= 0 && kk >= 0 && ii < n && kk < m) {
				float v = t[kk * n + ii];
				if (v != none && v - d > t[k * n + i]) {
					t[k * n + i] = v - d;
				}
			}
		}
	}

	/** A column beside it: the earth it shoved up, heaped against its edge so no wall of it stands sheer. */
	private void talus(Blocks b, int x, int z, double wx, double wz, int gy, int g, Col c, int seed) {
		double st = SB_TS;
		Fall f = fall;
		double u = (wx - f.ox) / st, v = (wz - f.oz) / st;
		if (u < 0.0 || v < 0.0 || (int) u + 1 >= f.n || (int) v + 1 >= f.m) {
			return;
		}
		int i = (int) u, k = (int) v;
		final float none = -Float.MAX_VALUE;
		float a00 = f.t[k * f.n + i], a10 = f.t[k * f.n + i + 1], a01 = f.t[(k + 1) * f.n + i], a11 = f.t[(k + 1) * f.n + i + 1];
		if (a00 == none || a10 == none || a01 == none || a11 == none) {
			return;
		}
		double fu = u - i, fv = v - k;
		double h = (a00 * (1.0 - fu) + a10 * fu) * (1.0 - fv) + (a01 * (1.0 - fu) + a11 * fu) * fv;
		if (h + gy + 4.0 < g) {
			return;
		}
		double n1 = qnoise(wx, wz, 7.0, seed ^ 0x54);
		double n2 = qnoise(wx, wz, 3.0, seed ^ 0x55);
		SbUtil.Meter.spend(900);
		int y = (int) RustMath.round(h + gy + 4.0 * (n1 - 0.5) + 2.0 * (n2 - 0.5));
		if (y <= g) {
			return;
		}
		int bed = c.fluid() ? c.g() + 1 : g + 1;
		SbUtil.run(b, x, z, bed, y - 1, n1 < 0.5 ? "minecraft:dirt" : "minecraft:coarse_dirt");
		SbUtil.run(b, x, z, y, y, heapBlock(n1, n2));
		if (c.top() > y) {
			SbUtil.run(b, x, z, y + 1, c.top(), "minecraft:air");
		}
	}

	private static double sq(double x) {
		return x * x;
	}

	private static double cube(double x) {
		return x * (x * x);
	}

	private static long ck(int x0, int z0) {
		return ((long) x0 << 32) | (z0 & 0xFFFFFFFFL);
	}

	/** The edits of the chunk with corner (x0, z0): its ground, then the pane. `read`: what stands on each of its columns (x then z), null where the world has not said. */
	Blocks chunk(int x0, int z0, int bx, int bz, int gy, int seed, Col[] read) {
		Blocks b = new Blocks();
		double mx = (x0 - bx) + 8.0, mz = (z0 - bz) + 8.0;
		List<Integer> nr = new ArrayList<>(), ns = new ArrayList<>(), nc = new ArrayList<>();
		for (int k = 0; k < rocks.size(); k++) {
			Boulder r = rocks.get(k);
			if (Math.abs(r.x - mx) < r.r + 8.5 && Math.abs(r.z - mz) < r.r + 8.5) {
				nr.add(k);
			}
		}
		for (int k = 0; k < spalls.size(); k++) {
			Spall r = spalls.get(k);
			double rr = r.half[0] + r.half[2];
			if (Math.abs(r.c[0] - mx) < rr + 8.5 && Math.abs(r.c[2] - mz) < rr + 8.5) {
				ns.add(k);
			}
		}
		for (int k = 0; k < cracks.size(); k++) {
			double[] c = cracks.get(k);
			double rr = 0.5 * Math.hypot(c[0] - c[2], c[1] - c[3]) + c[4];
			if (Math.abs(0.5 * (c[0] + c[2]) - mx) < rr + 8.5 && Math.abs(0.5 * (c[1] + c[3]) - mz) < rr + 8.5) {
				nc.add(k);
			}
		}
		Near near = new Near(nr, ns, nc);
		SbUtil.Meter.spend(30L * (rocks.size() + spalls.size() + cracks.size()));
		int NONE = Integer.MIN_VALUE;
		int[] gs = new int[256];
		for (int z = z0; z < z0 + 16; z++) {
			for (int x = x0; x < x0 + 16; x++) {
				double wx = x - bx, wz = z - bz;
				int j = (z - z0) * 16 + x - x0;
				Col col = read == null ? null : read[j];
				gs[j] = groundCol(b, x, z, wx, wz, gy, col, seed, near);
			}
		}
		done.add(ck(x0, z0));
		final int fx0 = x0, fz0 = z0;
		java.util.function.BiPredicate<Integer, Integer> inside = (lx, lz) -> lx >= fx0 && lz >= fz0 && lx < fx0 + 16 && lz < fz0 + 16;
		java.util.function.BinaryOperator<Integer> atf = (lx, lz) -> (lz - fz0) * 16 + lx - fx0;
		List<int[]> sp = spill.remove(ck(x0, z0));
		if (sp != null) {
			for (int[] e : sp) {
				int g = gs[atf.apply(e[0], e[1])];
				if (g != NONE) {
					SbUtil.run(b, e[0], e[1], g + e[2], g + e[3], spillBlock.get(e[4]));
				}
			}
		}
		if (read != null) {
			java.util.function.BiPredicate<Integer, Integer> later = (lx, lz) -> {
				long c = ck((lx >> 4) * 16, (lz >> 4) * 16);
				return !done.contains(c) && listSet != null && listSet.contains(c);
			};
			java.util.function.BiPredicate<Integer, Integer> ok = (lx, lz) -> inside.test(lx, lz) ? gs[atf.apply(lx, lz)] != NONE : later.test(lx, lz);
			List<Object[]> spilled = new ArrayList<>();
			for (int z = z0; z < z0 + 16; z++) {
				for (int x = x0; x < x0 + 16; x++) {
					int j = atf.apply(x, z);
					Col c = read[j];
					if (c == null || gs[j] == NONE) {
						continue;
					}
					double wx = x - bx, wz = z - bz;
					double ox = wx - foot[0], oz = wz - foot[2];
					double u = ox * lay[0] + oz * lay[1], v = oz * lay[0] - ox * lay[1];
					if (c.trunk() < 3 || c.fluid() || cleared(u, v, wx, wz) || !felled(wx, wz)) {
						continue;
					}
					final int jj = j;
					java.util.function.DoubleFunction<Integer> sgn = d -> d > 0.0 || (d == 0.0 && mh(jj, seed, 0xe1) < 0.5) ? 1 : -1;
					int[][] ways = Math.abs(ox) >= Math.abs(oz)
							? new int[][] {{sgn.apply(ox), 0}, {0, sgn.apply(oz)}}
							: new int[][] {{0, sgn.apply(oz)}, {sgn.apply(ox), 0}};
					int full = Math.min(c.trunk(), 10);
					int[] pickW = null;
					int pickLen = 0;
					for (int[] w : ways) {
						if (fits(ok, x, z, w, full)) {
							pickW = w;
							pickLen = full;
							break;
						}
					}
					if (pickW == null) {
						search:
						for (int len = full - 1; len >= 3; len--) {
							for (int[] w : ways) {
								if (fits(ok, x, z, w, len)) {
									pickW = w;
									pickLen = len;
									break search;
								}
							}
						}
					}
					if (pickW == null) {
						continue;
					}
					int sx = pickW[0], sz = pickW[1], len = pickLen;
					String log = sx != 0 ? SbCol.LOG_X[c.wood() % 9] : SbCol.LOG_Z[c.wood() % 9];
					String leaves = SbCol.LEAVES[c.wood() % 9];
					for (int k = 1; k <= len; k++) {
						putTree(b, inside, atf, gs, later, spilled, x + sx * k, z + sz * k, 1, 1, log);
					}
					int ex = x + sx * len, ez = z + sz * len;
					int[][] crown = {{0, 0}, {sx, sz}, {sz, sx}, {-sz, -sx}, {sx + sz, sz + sx}, {sx - sz, sz - sx}};
					for (int[] d : crown) {
						boolean mid = d[0] == 0 && d[1] == 0;
						putTree(b, inside, atf, gs, later, spilled, ex + d[0], ez + d[1], 1 + (mid ? 1 : 0), mid ? 2 : 1, leaves);
					}
					SbUtil.Meter.spend(4_000);
				}
			}
			for (Object[] e : spilled) {
				int lx = (Integer) e[0], lz = (Integer) e[1];
				spillBlock.add((String) e[4]);
				spill.computeIfAbsent(ck((lx >> 4) * 16, (lz >> 4) * 16), kk -> new ArrayList<>())
						.add(new int[] {lx, lz, (Integer) e[2], (Integer) e[3], spillBlock.size() - 1});
			}
		}
		Stretch[] spn = new Stretch[256];
		for (int z = z0; z < z0 + 16; z++) {
			for (int x = x0; x < x0 + 16; x++) {
				double wx = x - bx, wz = z - bz;
				int j = (z - z0) * 16 + x - x0;
				spn[j] = paneCol(b, x, z, wx, wz, gy, gs[j] == NONE ? null : (Integer) (gs[j] - 1), seed);
			}
		}
		for (int z = z0; z < z0 + 16; z++) {
			for (int x = x0; x < x0 + 16; x++) {
				double wx = x - bx, wz = z - bz;
				int j = (z - z0) * 16 + x - x0;
				Col col = read == null ? null : read[j];
				if (gs[j] != NONE && col != null) {
					if (spn[j] == null) {
						talus(b, x, z, wx, wz, gy, gs[j], col, seed);
					} else {
						under(b, x, z, wx, wz, gy, gs[j], col, spn[j], seed);
					}
				}
			}
		}
		return b;
	}

	private static boolean fits(java.util.function.BiPredicate<Integer, Integer> ok, int x, int z, int[] w, int len) {
		for (int k = 1; k <= len + 1; k++) {
			if (!ok.test(x + w[0] * k, z + w[1] * k)) {
				return false;
			}
		}
		return true;
	}

	private static void putTree(Blocks b, java.util.function.BiPredicate<Integer, Integer> inside, java.util.function.BinaryOperator<Integer> atf,
			int[] gs, java.util.function.BiPredicate<Integer, Integer> later, List<Object[]> spilled, int lx, int lz, int lo, int hi, String blk) {
		if (inside.test(lx, lz)) {
			int g = gs[atf.apply(lx, lz)];
			if (g != Integer.MIN_VALUE) {
				SbUtil.run(b, lx, lz, g + lo, g + hi, blk);
			}
		} else if (later.test(lx, lz)) {
			spilled.add(new Object[] {lx, lz, lo, hi, blk});
		}
	}

	/** The chunks it changes (corners x0, z0), nearest its foot first. */
	List<int[]> chunks(int bx, int bz) {
		if (list != null) {
			return list;
		}
		List<int[]> l = workOutChunks(bx, bz);
		list = l;
		listSet = new HashSet<>();
		for (int[] c : l) {
			listSet.add(ck(c[0], c[1]));
		}
		return l;
	}

	private List<int[]> workOutChunks(int bx, int bz) {
		SbFx set = new SbFx();
		java.util.function.BiConsumer<Double, Double> add = (x, z) -> set.insert((int) Math.floor(x) + bx >> 4, (int) Math.floor(z) + bz >> 4);
		double lx0 = Double.MAX_VALUE, lz0 = Double.MAX_VALUE, lx1 = -Double.MAX_VALUE, lz1 = -Double.MAX_VALUE;
		for (double[] v : poly) {
			lx0 = Math.min(lx0, v[0]);
			lz0 = Math.min(lz0, v[1]);
			lx1 = Math.max(lx1, v[0]);
			lz1 = Math.max(lz1, v[1]);
		}
		double lx = lx0;
		while (lx <= lx1 + 4.0) {
			double lz = lz0;
			while (lz <= lz1 + 4.0) {
				if (inset(Math.min(lx, lx1), Math.min(lz, lz1)) > -4.0) {
					for (double d : new double[] {-0.5 * th, 0.5 * th}) {
						double[] w = pose.world(new double[] {Math.min(lx, lx1), d, Math.min(lz, lz1)});
						add.accept(w[0], w[2]);
					}
				}
				lz += 4.0;
			}
			lx += 4.0;
		}
		double dx = lay[0], dz = lay[1];
		double ax = -dz, az = dx;
		double w = 0.5 * wide() + 46.0;
		double u = -uTop - 64.0 - 0.3 * size();
		while (u < uTop + 74.0) {
			double v = -w;
			while (v <= w) {
				if (u * u + v * v < (SB_PATCH - 12.0) * (SB_PATCH - 12.0)) {
					add.accept(foot[0] + dx * u + ax * v, foot[2] + dz * u + az * v);
				}
				v += 8.0;
			}
			u += 8.0;
		}
		double r = SB_CLEAR + 0.5 * size() + SB_FELL + 4.0;
		double ddz = -r;
		while (ddz <= r + 8.0) {
			double ddx = -r;
			while (ddx <= r + 8.0) {
				double ex = RustMath.maxMin(ddx, -r, r), ez = RustMath.maxMin(ddz, -r, r);
				double lim = Math.min(r + 6.0, SB_PATCH - 10.0);
				if (ex * ex + ez * ez <= lim * lim) {
					add.accept(foot[0] + ex, foot[2] + ez);
				}
				ddx += 8.0;
			}
			ddz += 8.0;
		}
		double fx = foot[0], fz = foot[2];
		for (double[] c : cracks) {
			if (sq(c[2] - fx) + sq(c[3] - fz) < (SB_PATCH - 12.0) * (SB_PATCH - 12.0)) {
				add.accept(c[0], c[1]);
				add.accept(c[2], c[3]);
			}
		}
		Fall f = fall;
		for (int k = 0; k < f.m; k++) {
			for (int i = 0; i < f.n; i++) {
				double x = f.ox + (double) (i * SB_TS), z = f.oz + (double) (k * SB_TS);
				double ox = x - foot[0], oz = z - foot[2];
				double y = foot[1] + slopeA * ox + slopeB * oz;
				if ((double) f.t[k * f.n + i] > y - 12.0 && ox * ox + oz * oz < (SB_PATCH - 6.0) * (SB_PATCH - 6.0)) {
					add.accept(x, z);
				}
			}
		}
		List<int[]> out = new ArrayList<>();
		for (int[] c : set.keys()) {
			out.add(new int[] {c[0] * 16, c[1] * 16});
		}
		double cfx = foot[0] + bx, cfz = foot[2] + bz;
		out.sort((a, b) -> Long.compare(dkey(a, cfx, cfz), dkey(b, cfx, cfz)));
		SbUtil.Meter.spend(300L * (out.size() + 400));
		return out;
	}

	private static long dkey(int[] c, double fx, double fz) {
		return (long) (sq(c[0] + 8.0 - fx) + sq(c[1] + 8.0 - fz));
	}

	/** Whether any of the pane itself is in the chunk with corner (x0, z0). */
	boolean inChunk(int x0, int z0, int bx, int bz) {
		SbUtil.Meter.spend(30_000);
		for (int k = 0; k < 25; k++) {
			if (span((x0 - bx) + 1.5 + 3.25 * (k % 5), (z0 - bz) + 1.5 + 3.25 * (k / 5)) != null) {
				return true;
			}
		}
		return false;
	}

	/** Whether the player is in or right by it as it comes down. */
	boolean nearPlayer(double[] p) {
		double[][] offs = {{0, 0}, {6, 0}, {-6, 0}, {0, 6}, {0, -6}};
		for (double[] o : offs) {
			Stretch s = span(p[0] + o[0], p[2] + o[1]);
			if (s != null && s.y1() > p[1] - 8.0 && s.y0() < p[1] + 8.0) {
				return true;
			}
		}
		return Math.hypot(p[0] - foot[0], p[2] - foot[2]) < 0.5 * size() + 8.0;
	}

	/** The columns asked about it: across the way it comes down, where it meets the ground, and a column of each chunk (x, z, x, z, ...). */
	int[] askedCols(int bx, int bz) {
		double dx = lay[0], dz = lay[1];
		double ax = -dz, az = dx;
		double w = 0.5 * wide() + 8.0;
		double ut = 0.5 * size() + 8.0;
		List<Integer> out = new ArrayList<>();
		double u = -ut;
		while (u <= ut) {
			double v = -w;
			while (v <= w) {
				out.add((int) Math.floor(foot[0] + dx * u + ax * v) + bx);
				out.add((int) Math.floor(foot[2] + dz * u + az * v) + bz);
				v += 7.0;
			}
			u += 7.0;
		}
		for (int[] c : chunks(bx, bz)) {
			out.add(c[0] + 8);
			out.add(c[1] + 8);
		}
		SbUtil.Meter.spend(100L * (out.size() / 2));
		int[] a = new int[out.size()];
		for (int i = 0; i < a.length; i++) {
			a[i] = out.get(i);
		}
		return a;
	}

	/** The ground it comes down on, from the query's answers (its ground and water, a value a column of `asked`; MIN_VALUE not loaded): {gs, slopeA, slopeB} or null, and how much of what was asked answered. */
	record Ground(double[] bed, double share) {}

	Ground groundOf(int[] asked, int[] ground, int[] water, int bx, int bz, int gy) {
		int n = asked.length / 2;
		double got = 0.0, under = 0.0;
		List<double[]> pts = new ArrayList<>(n);
		double dx = lay[0], dz = lay[1];
		for (int c = 0; c < n; c++) {
			int x = asked[2 * c], z = asked[2 * c + 1];
			double ox = (x - bx) - foot[0], oz = (z - bz) - foot[2];
			double u = ox * dx + oz * dz, v = oz * dx - ox * dz;
			if (Math.abs(u) >= 0.5 * size() + 8.0 || Math.abs(v) >= 0.5 * wide() + 8.0) {
				continue;
			}
			under += 1.0;
			if (ground == null || c >= ground.length || ground[c] == Integer.MIN_VALUE) {
				continue;
			}
			got += 1.0;
			int wt = water != null && c < water.length ? water[c] : 0;
			pts.add(new double[] {x, z, ground[c] + wt - gy});
		}
		SbUtil.Meter.spend(160L * n);
		return new Ground(bed(pts, bx, bz), got / Math.max(under, 1.0));
	}
}
