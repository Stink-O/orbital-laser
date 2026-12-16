package dev.orbital.skybreak;

import static dev.orbital.skybreak.SbMesh.SB_H;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.smooth;
import dev.orbital.util.RustMath;

/**
 * The Sky Breaks' arm (sb_hand.rs: the poses, worked out here and handed to the pass a frame each 30th of a second). The hand and
 * its arm always come and go through the hole. The arm is a chain hung from a shoulder far up in the dark, and it is the shoulder
 * that is moved; `hang` is the chain from the shoulder down, `shoulderFor` the shoulder that puts the wrist at a place. Nothing is
 * held dead still (`drift`), nothing rings: what follows a blow is a critically damped settle, once.
 */
final class SbArm {
	/** Its size, blocks to its bones' unit (skybreak.wgsl's HD_SC). */
	static final double SB_SC = 2.8;
	static final double SB_DEEP = 12.0;
	/** The arm's bones (its bones' units; times SB_SC for blocks). */
	static final double HD_FORE = 96.0;
	static final double HD_UPPER = 138.0;
	static final double HD_REACH = 36.0;
	static final double HD_PALM = 24.0;
	/** The fist's middle is this far in from the wrist's line, towards the palm (its bones' units). */
	static final double HD_FIST_MID = 6.0;
	/** The finale's moments after the blow: the fist leaves the land; the arm is gone. */
	static final double SB_LIFT = 38.9;
	static final double SB_GONE = 42.6;
	/** Its poses in the pass's table: two stretches (from, how many) a 30th of a second apart, SB_HP_W words each. */
	static final double SB_HP_RATE = 30.0;
	static final int SB_HP_W = 26;
	static final double[][] SB_HP_WIN = {{6.3, 199}, {33.8, 277}};
	private static final double[] SLAM_BEND = {0.56, 0.29};
	private static final double SLAM_TOP = 200.0;
	private static final double SLAM_WHIP = 2.4;
	private static final double[] UP = {0.0, 1.0, 0.0};

	static double[] vadd(double[] a, double[] b) {
		return new double[] {a[0] + b[0], a[1] + b[1], a[2] + b[2]};
	}

	static double[] vsub(double[] a, double[] b) {
		return new double[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]};
	}

	static double[] vmul(double[] a, double k) {
		return new double[] {a[0] * k, a[1] * k, a[2] * k};
	}

	static double vdot(double[] a, double[] b) {
		return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
	}

	static double[] vcross(double[] a, double[] b) {
		return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
	}

	static double[] vnorm(double[] a) {
		return vmul(a, 1.0 / Math.max(Math.sqrt(vdot(a, a)), 1e-9));
	}

	static double[] vmix(double[] a, double[] b, double u) {
		return vadd(a, vmul(vsub(b, a), u));
	}

	static double ease(double u) {
		double x = RustMath.maxMin(u, 0.0, 1.0);
		return x * x * (3.0 - 2.0 * x);
	}

	/** A channel through knots (when, its value, how fast it is changing there): a quintic between two that leaves and arrives without acceleration. */
	static double chan(double[][] k, double t) {
		if (t <= k[0][0]) {
			return k[0][1];
		}
		for (int i = 1; i < k.length; i++) {
			if (t < k[i][0]) {
				double t0 = k[i - 1][0], p0 = k[i - 1][1], v0 = k[i - 1][2];
				double t1 = k[i][0], p1 = k[i][1], v1 = k[i][2];
				double d = t1 - t0;
				double u = (t - t0) / d;
				double u3 = u * u * u, u4 = u * u * u * u, u5 = u * u * u * u * u;
				double h01 = 10.0 * u3 - 15.0 * u4 + 6.0 * u5;
				return p0 + (p1 - p0) * h01 + (u - 6.0 * u3 + 8.0 * u4 - 3.0 * u5) * d * v0 + (-4.0 * u3 + 7.0 * u4 - 3.0 * u5) * d * v1;
			}
		}
		return k[k.length - 1][1];
	}

	/** 0 to 1 with no speed or acceleration at either end. */
	static double ease5(double u) {
		double x = RustMath.maxMin(u, 0.0, 1.0);
		return x * x * x * (x * (x * 6.0 - 15.0) + 10.0);
	}

	private static double dh(double i) {
		long n = ((long) i) * 0x9E3779B97F4A7C15L;
		n ^= n >>> 29;
		n *= 0xBF58476D1CE4E5B9L;
		n ^= n >>> 32;
		return (double) (n & 0xFFFF) / 32767.5 - 1.0;
	}

	private static double n1(double x) {
		double i = Math.floor(x);
		return dh(i) + (dh(i + 1.0) - dh(i)) * ease5(x - i);
	}

	/** A slow wander in -1..1 that never repeats and is no wave (a held arm is never still, and never rings). */
	static double drift(double x) {
		return 0.7 * n1(x) + 0.3 * n1(x * 2.17 + 31.4);
	}

	static double[] rotTo(double[] a, double[] b, double[] v) {
		double[] k = vcross(a, b);
		double c = vdot(a, b);
		return vadd(vadd(vmul(v, c), vcross(k, v)), vmul(k, vdot(k, v) / Math.max(1.0 + c, 1e-6)));
	}

	static double[] rotAbout(double[] k, double ang, double[] v) {
		double s = Math.sin(ang), c = Math.cos(ang);
		return vadd(vadd(vmul(v, c), vmul(vcross(k, v), s)), vmul(k, vdot(k, v) * (1.0 - c)));
	}

	static double[] squareTo(double[] v, double[] n) {
		return vnorm(vsub(v, vmul(n, vdot(v, n))));
	}

	/** A hand's frame (the way to its fingers, the way its back faces) turned from `(az, ay)`: rolled by `roll` about the forearm, then bent at the wrist. */
	static double[][] handFrame(double[] az0, double[] ay0, double[] f, double roll, double flex) {
		double[] az = rotAbout(f, roll, az0), ay = rotAbout(f, roll, ay0);
		double s = Math.sin(flex), c = Math.cos(flex);
		return frame(vsub(vmul(az, c), vmul(ay, s)), vadd(vmul(ay, c), vmul(az, s)));
	}

	static double[] curl(double m, double p) {
		return new double[] {0.5 * (m + p), p - m};
	}

	/** A vector's channel through knots (when, where, how fast), each part as `chan`. */
	static double[] chan3(double[][][] k, double t) {
		double[] out = new double[3];
		for (int i = 0; i < 3; i++) {
			double[][] one = new double[Math.min(k.length, 8)][];
			for (int j = 0; j < one.length; j++) {
				one[j] = new double[] {k[j][0][0], k[j][1][i], k[j][2][i]};
			}
			out[i] = chan(one, t);
		}
		return out;
	}

	/** `x` where it is well over nothing, nothing where it is well under, and a smooth bend between (within `r` of nothing). */
	static double corner(double x, double r) {
		if (x <= -r) {
			return 0.0;
		} else if (x >= r) {
			return x;
		}
		double u = (x + r) / (2.0 * r);
		return r * u * u * u * (2.0 - u);
	}

	/** An arm hung from its shoulder `s` down through the hole at `p`, its elbow bent by `beta` towards `hint`: its elbow and its wrist. */
	static double[][] hang(double[] s, double[] p, double beta, double[] hint, double lu, double lf) {
		double[] n0 = vsub(p, s);
		double dd = Math.max(Math.sqrt(vdot(n0, n0)), 1e-6);
		double[] n = vmul(n0, 1.0 / dd);
		double[] b = squareTo(hint, n);
		double sb = Math.sin(beta), cb = Math.cos(beta);
		double x = -lu * cb + Math.sqrt(Math.max(dd * dd - lu * lu * sb * sb, 0.0));
		double g = Math.asin(RustMath.maxMin(corner(x, 30.0) * sb / dd, -1.0, 1.0));
		double[] u = vsub(vmul(n, Math.cos(g)), vmul(b, Math.sin(g)));
		double[] f = vadd(vmul(n, Math.cos(beta - g)), vmul(b, Math.sin(beta - g)));
		double[] el = vadd(s, vmul(u, lu));
		return new double[][] {el, vadd(el, vmul(f, lf))};
	}

	/** The shoulder that puts such an arm's wrist at `w` (its elbow under the glass, its upper arm through `p`). */
	static double[] shoulderFor(double[] w, double[] p, double beta, double[] hint, double lu, double lf) {
		double[] pw = vsub(w, p);
		double r = Math.max(Math.sqrt(vdot(pw, pw)), 1e-6);
		double[] n = vmul(pw, 1.0 / r);
		double[] b = squareTo(hint, n);
		double sb = Math.sin(beta);
		double a = -lf * Math.cos(beta) + Math.sqrt(Math.max(r * r - lf * lf * sb * sb, 0.0));
		double g = Math.asin(RustMath.maxMin(lf * sb / r, -1.0, 1.0));
		double[] u = vsub(vmul(n, Math.cos(g)), vmul(b, Math.sin(g)));
		return vsub(p, vmul(u, lu - a));
	}

	/** An arm thrown down through the hole at `p`, its wrist `r` along the line `n` from it, its elbow bent by `beta` towards `hint`: its shoulder, its elbow and its wrist. */
	static double[][] thrown(double[] p, double[] n, double r, double beta, double[] hint, double lu, double lf) {
		double[] b = squareTo(hint, n);
		double g = Math.asin(RustMath.maxMin(lf * Math.sin(beta) / (lf + corner(r - lf, 70.0)), -1.0, 1.0));
		double[] f = vadd(vmul(n, Math.cos(beta - g)), vmul(b, Math.sin(beta - g)));
		double[] u = vsub(vmul(n, Math.cos(g)), vmul(b, Math.sin(g)));
		double[] w = vadd(p, vmul(n, r));
		double[] el = vsub(w, vmul(f, lf));
		return new double[][] {vsub(el, vmul(u, lu)), el, w};
	}

	/** A hand's frame from the way to its fingers and a hint of the way its back faces. */
	static double[][] frame(double[] az0, double[] back) {
		double[] az = vnorm(az0);
		double[] ay = vnorm(vadd(vsub(back, vmul(az, vdot(back, az))), new double[] {1e-6, 0.0, 0.0}));
		return new double[][] {az, ay};
	}

	/** Where the arm is at a moment (blocks, from the target's ground point). */
	static final class ArmPose {
		double[] w, el, sh, az, ay;
		/** each finger's curl (the mean of its knuckle's and its joints'), and how far its joints lead its knuckle */
		double[] fl = new double[4], hk = new double[4];
		double th, spread, k;

	}

	private final double[] fw;
	private final double[] site, dir;
	private final double side, g0, ph;
	private double[][][] keyLift;
	private double keyBr, keyVbr;

	SbArm(SbHand.Print print, double[] me) {
		double l = Math.hypot(me[0], me[2]);
		fw = l > 1.0 ? new double[] {me[0] / l, 0.0, me[2] / l} : new double[] {0.0, 0.0, 1.0};
		ph = 40.0 * mh(5, print.seed, 0x1a4);
		site = print.site;
		dir = print.dir;
		side = print.side;
		g0 = print.g0;
		slamKeys();
	}

	/** The slam's lines: the way the fist faces along the land, and square to it. */
	private double[][] slamDirs() {
		double[] d = {dir[0], 0.0, dir[1]};
		return new double[][] {d, {-d[2], 0.0, d[0]}};
	}

	/** Where in the hole the slam's arm passes: its middle, never quite still. */
	private double[] slamPort(double t) {
		return vadd(new double[] {0.0, SB_H, 0.0}, vmul(slamDirs()[0], 2.5 * drift(t * 0.4 + ph + 40.0)));
	}

	private double[] slamHeights() {
		double top = g0 + HD_REACH * SB_SC;
		return new double[] {top - SB_DEEP * SB_SC * 0.55, top - SB_DEEP * SB_SC};
	}

	private double[] slamAt(double k, double y) {
		double[] d = slamDirs()[0];
		double[] wxz = vadd(new double[] {site[0], 0.0, site[1]}, vmul(d, HD_FIST_MID * SB_SC));
		return new double[] {wxz[0] * k, y, wxz[2] * k};
	}

	private double[] slamIk(double[] w, double t, double beta) {
		return shoulderFor(w, slamPort(t), beta, vmul(slamDirs()[0], -1.0), HD_UPPER * SB_SC, HD_FORE * SB_SC);
	}

	/** A shoulder as the arm has it: how much of the arm is still over the hole, how far it leans out from it, how far off to a side it is. */
	private double[] slamPolar(double[] sh, double t) {
		double[][] ds = slamDirs();
		double[] d = ds[0], s = ds[1];
		double[] r = vsub(sh, slamPort(t));
		double x = vdot(r, d), y = r[1];
		return new double[] {Math.hypot(x, y), Math.atan2(-x, y), vdot(r, s)};
	}

	/** The slam's fist in the land: the shoulder and the elbow's bend. */
	private double[][] planted(double t) {
		double a = t - SbHand.SB_PRESS;
		double[] hts = slamHeights();
		double wHit = hts[0], wIn = hts[1];
		double bHit = SLAM_BEND[1];
		double y = wHit + (wIn - wHit) * (0.85 * (1.0 - Math.exp(-a / 0.07)) + 0.15 * ease5(a / 1.1));
		double x = a / 0.2;
		double beta = bHit + 0.18 * (1.0 - Math.exp(-a / 0.05)) - 0.12 * (1.0 - (1.0 + x) * Math.exp(-x))
				+ 0.012 * ease5((a - 0.3) / 0.5) * drift(t * 0.8 + ph + 40.0)
				- (bHit + 0.06 - 0.11) * ease5((a - 0.9) / 0.9);
		return new double[][] {slamIk(slamAt(1.0, y), t, beta), {beta}};
	}

	private double[] polarPose(double k, double y, double t, double beta) {
		return slamPolar(slamIk(slamAt(k, y), t, beta), t);
	}

	private void slamKeys() {
		SbUtil.Meter.spend(12_000);
		double wIn = slamHeights()[1];
		double h = 1.0 / 240.0;
		double[] z = new double[3];
		double[][] p0 = planted(SB_LIFT - h), p1 = planted(SB_LIFT + h), pr = planted(SB_LIFT);
		double b0 = p0[1][0], b1 = p1[1][0], bR = pr[1][0];
		double[][][] k = {
			{{SB_LIFT}, slamPolar(pr[0], SB_LIFT), vmul(vsub(slamPolar(p1[0], SB_LIFT + h), slamPolar(p0[0], SB_LIFT - h)), 0.5 / h)},
			{{SB_LIFT + 0.45}, polarPose(0.98, wIn + 34.0, SB_LIFT + 0.45, 0.12), z},
			{{SB_LIFT + 0.95}, polarPose(0.66, g0 + 215.0, SB_LIFT + 0.95, 0.2), z},
			{{SB_LIFT + 1.65}, {700.0, 0.006, 0.0}, z},
			{{SB_LIFT + 2.6}, {1080.0, 0.0, 0.0}, z},
			{{SB_LIFT + 3.8}, {1300.0, 0.0, 0.0}, z}};
		double[][][] lift = new double[6][][];
		for (int i = 0; i < 6; i++) {
			lift[i] = new double[][] {k[i][0], k[i][1], k[i][2]};
		}
		for (int i = 1; i < k.length - 1; i++) {
			lift[i][2] = vmul(vsub(k[i + 1][1], k[i - 1][1]), 1.0 / (k[i + 1][0][0] - k[i - 1][0][0]));
		}
		keyLift = lift;
		keyBr = bR;
		keyVbr = (b1 - b0) * 0.5 / h;
	}

	double side() {
		return side;
	}

	ArmPose pose(double t) {
		SbUtil.Meter.spend(t < 25.0 ? 6_000 : 16_000);
		return t < 25.0 ? punch(t) : slam(t);
	}

	/** The punch, as a man throws one down through a pane (see sb_hand.rs). */
	private ArmPose punch(double t) {
		double a = t - SbMesh.SB_CRACK;
		double sc = SB_SC;
		double lf = HD_FORE * sc, lu = HD_UPPER * sc;
		double[] out = {-fw[2], 0.0, fw[0]};
		double live = ease5((a - 0.1) / 0.5);
		final double V_HIT = 1150.0;
		final double PR_FROM = -2.7, PR_TOUCH = -1.85, PR_LEAN = -1.5, PR_FIST = -1.08, PR_FLAT = -1.0;
		double reach = HD_REACH * sc;
		double far = 214.0, tau = 0.16;
		double dk;
		if (a < 0.0) {
			dk = chan(new double[][] {{PR_FROM, reach - 430.0, 480.0}, {PR_TOUCH, reach - 24.0, 0.0}, {PR_LEAN, reach - 21.0, 0.0}, {PR_FIST, 3.0, 0.0},
				{-0.42, -286.0, 0.0}, {0.0, 0.0, V_HIT}}, a);
		} else {
			dk = far - (far + (far / tau - V_HIT) * a) * Math.exp(-a / tau);
		}
		dk -= chan(new double[][] {{0.4, 0.0, 0.0}, {1.3, 26.0, 55.0}, {2.35, 222.0, 330.0}, {3.75, 800.0, 420.0}}, a);
		dk += 2.5 * live * drift(a * 0.9 + ph);
		double leanOut = chan(new double[][] {{PR_FROM, 0.14, 0.0}, {PR_TOUCH, 0.1, 0.0}, {PR_FIST, 0.09, 0.0}, {-0.3, 0.11, 0.0}, {0.0, 0.06, -0.35},
			{0.45, -0.015, 0.0}, {1.4, 0.01, 0.05}, {2.5, 0.13, 0.12}, {3.8, 0.2, 0.0}}, a) + 0.012 * live * drift(a * 0.7 + ph + 3.1);
		double leanBack = chan(new double[][] {{PR_FROM, 0.6, 0.0}, {PR_TOUCH, 0.7, 0.0}, {PR_LEAN, 0.74, 0.0}, {PR_FIST, 0.12, 0.0}, {-0.3, 0.085, 0.0},
			{0.0, 0.045, -0.3}, {0.5, -0.03, 0.0}, {1.4, -0.01, 0.04}, {2.6, 0.1, 0.1}, {3.8, 0.16, 0.0}}, a) + 0.01 * live * drift(a * 0.6 + ph + 7.7);
		double[] f0 = fore(0.06, 0.045), f = fore(leanOut, leanBack);
		double slide = chan(new double[][] {{0.0, 0.0, 0.0}, {0.5, -9.0, 0.0}, {1.4, -7.0, 6.0}, {2.3, 14.0, 14.0}, {3.3, 22.0, 0.0}}, a);
		double back = chan(new double[][] {{PR_FROM, 100.0, 0.0}, {PR_TOUCH, 78.0, 0.0}, {PR_LEAN, 76.0, 0.0}, {PR_FIST, 0.0, 0.0}}, a);
		double[] port = vadd(
				vadd(vmul(fw, HD_FIST_MID * sc + slide - back), vmul(new double[] {f0[0], 0.0, f0[2]}, reach / -f0[1])),
				vadd(vmul(fw, 2.5 * live * drift(a * 0.5 + ph + 11.0)), vmul(out, 3.0 * live * drift(a * 0.45 + ph + 19.0))));
		double below = dk - reach;
		double[] w = vadd(new double[] {port[0], SB_H, port[2]}, vmul(f, below / -f[1]));
		double[] el = vsub(w, vmul(f, lf));
		double beta = chan(new double[][] {{PR_FROM, 1.1, 0.0}, {PR_TOUCH, 1.3, 0.0}, {PR_LEAN, 1.4, 0.0}, {PR_FIST, 1.62, 0.0}, {-0.4, 1.85, 0.0},
			{0.0, 0.8, -2.6}, {0.42, 0.3, 0.0}, {1.3, 0.36, 0.12}, {2.6, 0.85, 0.4}, {3.8, 1.1, 0.0}}, a);
		double[] bend = squareTo(vadd(vmul(fw, 0.9), vmul(out, -0.4)), f);
		double[] sh = vsub(el, vmul(vadd(vmul(f, Math.cos(beta)), vmul(bend, Math.sin(beta))), lu));
		double carry = 1.0 - 0.45 * ease5((a - 1.3) / 1.4);
		double[] fh = vnorm(vmix(f0, f, carry));
		double roll = chan(new double[][] {{PR_FIST - 0.1, 0.0, 0.0}, {-0.34, 0.55, 0.0}, {0.0, 0.0, -2.0}, {0.32, -0.28, 0.0}, {1.2, -0.12, 0.08},
			{2.4, 0.1, 0.25}, {3.8, 0.4, 0.0}}, a) + 0.03 * live * drift(a * 0.55 + ph + 23.0);
		double flex = chan(new double[][] {{PR_FROM, -0.74, 0.0}, {PR_TOUCH + 0.08, PR_FLAT, 0.0}, {PR_LEAN, PR_FLAT - 0.015, 0.0}, {PR_FIST, -0.12, 0.0},
			{-0.3, -0.16, 0.0}, {0.0, 0.0, 0.9}, {0.24, 0.13, 0.0}, {0.8, 0.04, -0.03}, {1.5, 0.06, 0.08}, {2.35, 0.2, 0.2}, {3.1, 0.5, 0.2}, {3.8, 0.6, 0.0}}, a)
				+ 0.02 * live * drift(a * 0.65 + ph + 29.0);
		double[][] fr = handFrame(rotTo(f0, fh, new double[] {0.0, -1.0, 0.0}), rotTo(f0, fh, fw), f, roll, flex);
		double[] az = fr[0], ay = fr[1];
		double sq = 0.05 * chan(new double[][] {{-0.1, 0.0, 0.0}, {0.22, 1.0, 0.0}, {1.3, 0.5, -0.4}, {2.3, 0.0, 0.0}}, a);
		double[] open = {0.32, 0.42, 0.5, 0.62};
		double[] fl = new double[4], hk = new double[4];
		double[] la = {0.22, 0.24, 0.27, 0.32}, lb = {0.07, 0.08, 0.09, 0.11}, tt = {0.0, 0.09, 0.19, 0.31};
		for (int i = 0; i < 4; i++) {
			double shut = 1.0 + sq * (0.75 + 0.25 * i);
			double t0 = 2.45 + tt[i];
			double laid = la[i] + (lb[i] - la[i]) * ease5((a - PR_TOUCH + 0.4) / 0.45);
			double tc = PR_LEAN + 0.03 * i;
			double m = laid + (shut - laid) * ease5((a - tc) / 0.42) + (open[i] - shut) * ease5((a - t0) / 0.8);
			double p = laid + (shut - laid) * ease5((a - tc + 0.08) / 0.42) + (open[i] - shut) * ease5((a - t0 - 0.2) / 0.85);
			double[] c = curl(m, p);
			fl[i] = c[0];
			hk[i] = c[1];
		}
		double th = Math.min(0.12 * (1.0 - ease5((a - PR_TOUCH + 0.35) / 0.4)) + ease5((a - PR_LEAN - 0.1) / 0.45), 1.0) * (1.0 - 0.6 * ease5((a - 2.8) / 0.9));
		double spread = (0.25 + 0.4 * ease5((a - PR_TOUCH + 0.3) / 0.4)) * (1.0 - ease5((a - PR_LEAN) / 0.3));
		double k = ease((a + 0.6) / 0.3) * (1.0 - ease((a - 2.9) / 0.7));
		ArmPose o = new ArmPose();
		o.w = w;
		o.el = el;
		o.sh = sh;
		o.az = az;
		o.ay = ay;
		o.fl = fl;
		o.hk = hk;
		o.th = th;
		o.spread = spread;
		o.k = k;
		return o;
	}

	private double[] fore(double lo, double lb) {
		double[] out = {-fw[2], 0.0, fw[0]};
		return vnorm(vadd(new double[] {0.0, -1.0, 0.0}, vsub(vmul(fw, lb), vmul(out, lo))));
	}

	/** One blow, straight down (see sb_hand.rs). */
	private ArmPose slam(double t) {
		double sc = SB_SC;
		double lf = HD_FORE * sc, lu = HD_UPPER * sc;
		double[][] ds = slamDirs();
		double[] d = ds[0], s = ds[1];
		double ph2 = ph + 40.0;
		double down = SbHand.SB_DOWN, hit = SbHand.SB_PRESS;
		double[] hint0 = vmul(d, -1.0);
		double bUp = SLAM_BEND[0], bHit = SLAM_BEND[1];
		double[][] arm = armAt(t, d, s, ph2, down, hit, bUp, bHit, hint0, lu, lf);
		double[] sh = arm[0], el = arm[1], w = arm[2];
		double live = ease5((t - SB_LIFT - 0.1) / 0.9);
		double[][] prev = armAt(t - 0.12, d, s, ph2, down, hit, bUp, bHit, hint0, lu, lf);
		double[] trail = vnorm(vsub(prev[2], prev[1]));
		double c = chan(new double[][] {{hit - 0.45, 0.34, 0.0}, {hit, 0.0, -1.8}}, t);
		double[] azT = vadd(vmul(UP, -Math.cos(c)), vmul(d, Math.sin(c)));
		double[] backT = vadd(vmul(d, Math.cos(c)), vmul(UP, Math.sin(c)));
		double[] azH = vnorm(vmix(trail, vmul(UP, -1.0), 0.55));
		double wH = ease5((t - SB_LIFT - 0.05) / 1.1);
		double[] az0 = vmix(azT, azH, wH);
		double[] back = vadd(vmix(backT, d, wH), vmul(s, 0.035 * live * drift(t * 0.7 + ph2 + 37.0)));
		double[][] fr = frame(az0, back);
		double[] az = fr[0], ay = fr[1];
		double tOpen = SB_LIFT + 1.95;
		double[] fl = new double[4], hk = new double[4];
		double[] sl = {0.2, 0.17, 0.14, 0.12}, o1 = {0.0, 0.09, 0.19, 0.31}, mo = {0.2, 0.26, 0.32, 0.4}, po = {0.4, 0.46, 0.52, 0.6};
		for (int i = 0; i < 4; i++) {
			double fi = i;
			double tight = 1.0 + 0.04 * ease5((t - hit + 0.6) / 0.45);
			double slack = ease5((t - SB_LIFT - 0.2 - 0.07 * fi) / 0.9);
			double m = tight - sl[i] * slack;
			double p = tight - 0.06 * slack;
			double off = o1[i];
			m += (mo[i] - m) * ease5((t - tOpen - off) / 0.8);
			p += (po[i] - p) * ease5((t - tOpen - off - 0.2) / 0.85);
			double[] cc = curl(m, p);
			fl[i] = cc[0];
			hk[i] = cc[1];
		}
		double th = 1.0 - 0.7 * ease5((t - tOpen - 0.25) / 0.9);
		double spread = 0.2 * ease5((t - tOpen - 0.3) / 0.9);
		double k = ease((t - down) / 0.4) * (1.0 - ease((t - (SB_GONE - 1.4)) / 1.4));
		ArmPose o = new ArmPose();
		o.w = w;
		o.el = el;
		o.sh = sh;
		o.az = az;
		o.ay = ay;
		o.fl = fl;
		o.hk = hk;
		o.th = th;
		o.spread = spread;
		o.k = k;
		return o;
	}

	private double[] unpolar(double[] q, double t, double[] d, double[] s) {
		return vadd(slamPort(t), vadd(vadd(vmul(d, -q[0] * Math.sin(q[1])), vmul(UP, q[0] * Math.cos(q[1]))), vmul(s, q[2])));
	}

	/** (shoulder, elbow, wrist) at `t`: thrown down the line to where it lands until it hits, then hung from a shoulder far up in the dark. */
	private double[][] armAt(double t, double[] d, double[] s, double ph, double down, double hit, double bUp, double bHit, double[] hint0, double lu, double lf) {
		if (t <= hit) {
			double[] hts = slamHeights();
			double[] line = vsub(slamAt(1.0, hts[0]), slamPort(hit));
			double far = Math.sqrt(vdot(line, line));
			double v = SLAM_WHIP / (hit - down);
			double r = chan(new double[][] {{down, -SLAM_TOP, 0.0}, {hit, far, v * (far + SLAM_TOP)}}, t);
			double beta = chan(new double[][] {{down, bUp, 0.0}, {hit, bHit, v * (bHit - bUp)}}, t);
			return thrown(slamPort(t), vmul(line, 1.0 / far), r, beta, hint0, lu, lf);
		}
		double live = ease5((t - SB_LIFT - 0.1) / 0.9);
		double[] sh;
		double beta;
		if (t >= SB_LIFT) {
			double bt = chan(new double[][] {{SB_LIFT, keyBr, keyVbr}, {SB_LIFT + 0.45, 0.12, 0.0}, {SB_LIFT + 0.95, 0.2, 0.0}, {SB_LIFT + 1.65, 0.12, -0.05},
				{SB_LIFT + 2.6, 0.1, 0.0}}, t);
			sh = unpolar(chan3(keyLift, t), t, d, s);
			beta = bt;
		} else {
			double[][] pl = planted(t);
			sh = pl[0];
			beta = pl[1][0];
		}
		sh = vadd(sh, vmul(d, 3.0 * live * drift(t * 0.5 + ph + 3.0)));
		sh = vadd(sh, vmul(UP, 3.0 * live * drift(t * 0.43 + ph + 7.0)));
		sh = vadd(sh, vmul(s, 4.0 * live * drift(t * 0.37 + ph + 11.0)));
		beta += 0.012 * live * drift(t * 0.6 + ph + 17.0);
		double[] hint = vnorm(vadd(hint0, vmul(s, 0.14 * live * drift(t * 0.33 + ph + 23.0))));
		double[] p = vadd(slamPort(t), vmul(s, 2.0 * live * drift(t * 0.29 + ph + 29.0)));
		double[][] ew = hang(sh, p, beta, hint, lu, lf);
		return new double[][] {sh, ew[0], ew[1]};
	}

	/** The pass's poses (SB_HP on): the punch's stretch, or the slam's. */
	int[] table(int which) {
		double t0 = SB_HP_WIN[which][0];
		int n = (int) SB_HP_WIN[which][1];
		int[] out = new int[n * SB_HP_W];
		for (int i = 0; i < n; i++) {
			ArmPose p = pose(t0 + i / SB_HP_RATE);
			double[] w = new double[SB_HP_W];
			System.arraycopy(p.w, 0, w, 0, 3);
			System.arraycopy(p.el, 0, w, 3, 3);
			System.arraycopy(p.sh, 0, w, 6, 3);
			System.arraycopy(p.az, 0, w, 9, 3);
			System.arraycopy(p.ay, 0, w, 12, 3);
			System.arraycopy(p.fl, 0, w, 15, 4);
			w[19] = p.th;
			w[20] = p.spread;
			w[21] = p.k;
			System.arraycopy(p.hk, 0, w, 22, 4);
			for (int j = 0; j < SB_HP_W; j++) {
				out[i * SB_HP_W + j] = Float.floatToRawIntBits((float) w[j]);
			}
		}
		return out;
	}

	/** Where its stretch of the table starts. */
	static int tableIndex(int which) {
		return SbHand.SB_HP + (which == 0 ? 0 : (int) SB_HP_WIN[0][1] * SB_HP_W);
	}
}
