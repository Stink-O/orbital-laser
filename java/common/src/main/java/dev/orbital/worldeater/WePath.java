package dev.orbital.worldeater;

import java.util.ArrayList;
import java.util.List;

/**
 * The World Eater's path (we_path.rs, contract v2): the numbers every part of it shares (the WE_* constants) and where the
 * worm is: a chain of arches with the head's schedule. The path is data: `words()` and `fromWords()` are the table the pass reads.
 */
public final class WePath {
	// ---- the shared numbers ----
	public static final double WE_R = 34.0;
	public static final double WE_LEN = 1836.0;
	public static final double WE_SPAN = 260.0;
	public static final double WE_APEX = 250.0;
	public static final double WE_SIGN = 420.0;
	public static final double WE_SIGN_T0 = 0.0;
	public static final double WE_V_SIGN = 30.0;
	public static final double WE_MOUND_R = 25.0;
	public static final double WE_MOUND_H = 9.0;
	public static final double WE_DOME_LEAD = 1.5;
	public static final double WE_DOME_R = 45.0;
	public static final double WE_DOME_H = 10.0;
	public static final double WE_SIGN_T = 8.5;
	public static final double WE_DOME_T0 = 7.5;
	public static final double WE_BREACH = 9.0;
	public static final double[] WE_BELLOW = {12.5, 14.5};
	public static final double WE_BITE = 19.0;
	public static final double WE_TAIL_OUT = 27.0;
	public static final double WE_TAIL_IN = 31.0;
	public static final double[] WE_SINK = {31.0, 40.0};
	public static final double WE_LEN_S = 46.0;
	public static final double WE_V_BREACH = 140.0;
	public static final double WE_V_HOLD = 10.0;
	public static final double WE_RUN_TURN = 67.6;
	public static final double WE_RUN_DEPTH = 80.0;
	public static final double WE_RUN_MIN = 160.0;
	public static final double WE_RUN_MAX = 600.0;
	public static final double WE_V_RUN_MAX = 260.0;
	public static final double WE_V_RUN_MIN = 5.0;

	// ---- the table's layout ----
	public static final int WE_ARCS_MAX = 6;
	public static final int WE_T_COUNT = 0, WE_T_MAGIC = 1, WE_T_SIGN = 2, WE_T_LEN = 4, WE_T_T0 = 5, WE_T_V0 = 6;
	public static final int WE_A0 = 16, WE_AW = 48;
	public static final int WE_R_FROM = 0, WE_R_TO = 3, WE_R_APEX = 6, WE_R_LEN = 7, WE_R_S = 8, WE_R_RUN = 9, WE_R_TOUT = 11, WE_R_VOUT = 12,
			WE_R_TIN = 13, WE_R_VIN = 14, WE_R_H0 = 15, WE_R_H1 = 16, WE_R_HC = 17, WE_R_HV = 18, WE_R_TH = 19;
	public static final int WE_TN = 16;
	public static final int WE_R_RUN_LEN = 36, WE_R_RUN_DIVE = 37, WE_R_RUN_LAND = 38, WE_R_RUN_Y = 39, WE_R_RUN_T = 40, WE_R_RUN_V = 41;
	public static final int WE_PATH_END = 512, WE_BODY_T = 512, WE_FX_T = 2048, WE_LAND_T = 8192, WE_DBG_T = 16384, WE_EYE_T = 8704, WE_EYE_MAX = 64;

	// ---- the geometry of a strike ----

	/** Where a strike is: its origin, the player from it, the seed, the line's way, and B, D and W0 from the origin. */
	public static final class WeGeo {
		public final double[] origin, me;
		public final int seed;
		public final double[] dir;
		public final double[] b, d, w0;

		WeGeo(double[] origin, double[] me, int seed, double[] dir, double[] b, double[] d, double[] w0) {
			this.origin = origin;
			this.me = me;
			this.seed = seed;
			this.dir = dir;
			this.b = b;
			this.d = d;
			this.w0 = w0;
		}

	}

	/** The line's way, from where the player is from the origin and the seed (worldeater_path.wgsl's we_dir_rule). */
	public static double[] weDirRule(double[] me, int seed) {
		double vx = -me[0], vz = -me[2];
		double l = Math.sqrt(vx * vx + vz * vz);
		double[] v = l > 1.0 ? new double[] {vx / l, vz / l} : new double[] {0.0, -1.0};
		double side = Integer.remainderUnsigned(seed, 2) == 1 ? 1.0 : -1.0;
		return new double[] {-v[1] * side, v[0] * side};
	}

	public static WeGeo weGeo(double[] target, double[] player, int seed) {
		double[] me = {player[0] - target[0], player[1] - target[1], player[2] - target[2]};
		double[] dir = weDirRule(me, seed);
		return new WeGeo(target, me, seed, dir, new double[3], new double[] {dir[0] * WE_SPAN, 0.0, dir[1] * WE_SPAN},
				new double[] {-dir[0] * WE_SIGN, 0.0, -dir[1] * WE_SIGN});
	}

	// ---- the path ----

	/** One arch of the chain and the run into it. */
	public static final class WeArch {
		public double[] from, to;
		public double apex, len, s0;
		public double[] runFrom;
		public double runY, runLen;
		public boolean runDive;
		public double runT, runV, tOut, vOut, tIn, vIn;
		/** (h0, h1, its middle in blocks into the arch, its speed), or null. */
		public double[] hold;
		public double[] theta = new double[WE_TN + 1];

		WeArch copy() {
			WeArch a = new WeArch();
			a.from = from.clone();
			a.to = to.clone();
			a.apex = apex;
			a.len = len;
			a.s0 = s0;
			a.runFrom = runFrom.clone();
			a.runY = runY;
			a.runLen = runLen;
			a.runDive = runDive;
			a.runT = runT;
			a.runV = runV;
			a.tOut = tOut;
			a.vOut = vOut;
			a.tIn = tIn;
			a.vIn = vIn;
			a.hold = hold == null ? null : hold.clone();
			a.theta = theta.clone();
			return a;
		}

		/** Its width and its level direction. */
		double[] span() {
			double dx = to[0] - from[0], dz = to[2] - from[2];
			double w = Math.max(Math.sqrt(dx * dx + dz * dz), 1e-6);
			return new double[] {w, dx / w, dz / w};
		}

		public double s1() {
			return s0 + len;
		}

		public double runS() {
			return s0 - runLen;
		}
	}

	public List<WeArch> arches = new ArrayList<>();
	public double[] signDir;

	public WePath(double[] signDir) {
		this.signDir = signDir;
	}

	public WePath copy() {
		WePath p = new WePath(signDir.clone());
		for (WeArch a : arches) {
			p.arches.add(a.copy());
		}
		return p;
	}

	private static double runLength(double[] start, double[] to, double y, boolean dive) {
		double rt = WE_RUN_TURN;
		double dx = to[0] - start[0], dz = to[2] - start[2];
		double hd = Math.sqrt(dx * dx + dz * dz);
		double q = 0.5 * Math.PI * rt;
		double v2 = to[1] - (y + rt);
		return dive ? (start[1] - (y + rt)) + q + (hd - 2.0 * rt) + q + v2 : (hd - rt) + q + v2;
	}

	/** The level half-ellipse's arc length and its angle at WE_TN + 1 even steps of it: [len, theta...]. */
	public static double[] weArcTable(double a, double b) {
		final int n = 512;
		double h = Math.PI / n;
		double sh = Math.sin(0.5 * h), ch = Math.cos(0.5 * h);
		double[] cum = new double[n + 1];
		double s = 0.0, c = 1.0;
		double f0 = speed(a, b, s, c);
		for (int i = 0; i < n; i++) {
			double sm = s * ch + c * sh, cm = c * ch - s * sh;
			double s1 = sm * ch + cm * sh, c1 = cm * ch - sm * sh;
			double f1 = speed(a, b, s1, c1);
			cum[i + 1] = cum[i] + h / 6.0 * (f0 + 4.0 * speed(a, b, sm, cm) + f1);
			s = s1;
			c = c1;
			f0 = f1;
		}
		double len = cum[n];
		double[] out = new double[WE_TN + 2];
		out[0] = len;
		int j = 0;
		for (int k = 0; k <= WE_TN; k++) {
			double want = len * k / WE_TN;
			while (j < n - 1 && cum[j + 1] < want) {
				j++;
			}
			double f = Math.max(0.0, Math.min(1.0, (want - cum[j]) / (cum[j + 1] - cum[j])));
			out[1 + k] = (j + f) * h;
		}
		out[1 + WE_TN] = Math.PI;
		return out;
	}

	private static double speed(double a, double b, double s, double c) {
		return Math.sqrt((a * s) * (a * s) + (b * c) * (b * c));
	}

	private static double[] hermite(double t0, double p0, double v0, double t1, double p1, double v1, double t) {
		double dt = t1 - t0;
		double u = Math.max(0.0, Math.min(1.0, (t - t0) / dt));
		double u2 = u * u, u3 = u * u * u;
		double p = (2.0 * u3 - 3.0 * u2 + 1.0) * p0 + (u3 - 2.0 * u2 + u) * dt * v0 + (-2.0 * u3 + 3.0 * u2) * p1 + (u3 - u2) * dt * v1;
		double v = (6.0 * u2 - 6.0 * u) / dt * p0 + (3.0 * u2 - 4.0 * u + 1.0) * v0 + (-6.0 * u2 + 6.0 * u) / dt * p1 + (3.0 * u2 - 2.0 * u) * v1;
		return new double[] {p, v};
	}

	private static double[] hermVrange(double dt, double ds, double va, double vb) {
		double d = ds / dt;
		double a2 = -6.0 * d + 3.0 * va + 3.0 * vb, a1 = 6.0 * d - 4.0 * va - 2.0 * vb, a0 = va;
		double lo = Math.min(va, vb), hi = Math.max(va, vb);
		if (Math.abs(a2) > 1e-12) {
			double u = -a1 / (2.0 * a2);
			if (u > 0.0 && u < 1.0) {
				double v = a2 * u * u + a1 * u + a0;
				lo = Math.min(lo, v);
				hi = Math.max(hi, v);
			}
		}
		return new double[] {lo, hi};
	}

	private static double[] segWindow(double ds, double va, double vb, double vmin, double vmax) {
		if (va > vmax || vb > vmax || va < vmin || vb < vmin || ds <= 0.0) {
			return null;
		}
		double lo = 1e-3, hi = 600.0;
		if (hermVrange(hi, ds, va, vb)[1] > vmax) {
			return null;
		}
		for (int i = 0; i < 60; i++) {
			double m = 0.5 * (lo + hi);
			if (hermVrange(m, ds, va, vb)[1] > vmax) {
				lo = m;
			} else {
				hi = m;
			}
		}
		double early = hi;
		lo = early;
		hi = 600.0;
		if (hermVrange(lo, ds, va, vb)[0] < vmin) {
			return null;
		}
		for (int i = 0; i < 60; i++) {
			double m = 0.5 * (lo + hi);
			if (hermVrange(m, ds, va, vb)[0] >= vmin) {
				lo = m;
			} else {
				hi = m;
			}
		}
		return new double[] {early, lo};
	}

	private static double[] norm(double[] a) {
		double l = Math.max(Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]), 1e-12);
		return new double[] {a[0] / l, a[1] / l, a[2] / l};
	}

	static double ss(double a, double b, double x) {
		double t = Math.max(0.0, Math.min(1.0, (x - a) / (b - a)));
		return t * t * (3.0 - 2.0 * t);
	}

	/** A schedule knot: strike time, the head's s, its speed. */
	public record WeKnot(double t, double s, double v) {}

	public enum WeHoleKind { BREACH, BITE }

	/** A hole as the land sees it. */
	public record WeHole(WeHoleKind kind, int arch, double[] at, double first, double last) {}

	/** An arch as the land sees it. */
	public record WeRun(double[] from, double[] to, double headOut, double headIn, double tailOut, double tailIn) {}

	/** A run underground, into arch `arch`, as the land sees it. */
	public record WeTunnel(int arch, double[] from, double[] to, double y, double headIn, double headOut, double tailIn, double tailOut) {}

	/** Where the head is while underground: the land over it, the mound's height, the dome's and where, which arch's run (-1: none). */
	public record WeMound(double[] at, double h, double dome, double[] domeAt, int arch) {}

	public double[] endKnot() {
		return arches.isEmpty() ? new double[3] : arches.get(arches.size() - 1).to;
	}

	public double sEnd() {
		return arches.isEmpty() ? 0.0 : arches.get(arches.size() - 1).s1();
	}

	/** [start x, y, z, y level, length, dive (0/1), t, v] of the run into an arch breaching at `from`. */
	private double[] runInto(double[] from, double w0y) {
		if (arches.isEmpty()) {
			double[] st = {from[0] - signDir[0] * WE_SIGN, w0y, from[2] - signDir[1] * WE_SIGN};
			double y = Math.min(st[1], from[1]) - WE_RUN_DEPTH;
			return new double[] {st[0], st[1], st[2], y, runLength(st, from, y, false), 0, WE_SIGN_T0, WE_V_SIGN};
		}
		WeArch p = arches.get(arches.size() - 1);
		double y = Math.min(p.to[1], from[1]) - WE_RUN_DEPTH;
		return new double[] {p.to[0], p.to[1], p.to[2], y, runLength(p.to, from, y, true), 1, p.tIn, p.vIn};
	}

	/** Which t_out's an arch breaching at `from` can have: [earliest, latest], or null. */
	public double[] nextWindow(double[] from, double vOut) {
		if (!arches.isEmpty()) {
			WeArch p = arches.get(arches.size() - 1);
			double dx = from[0] - p.to[0], dz = from[2] - p.to[2];
			double hd = Math.sqrt(dx * dx + dz * dz);
			if (!(hd >= WE_RUN_MIN && hd <= WE_RUN_MAX)) {
				return null;
			}
		}
		double[] r = runInto(from, 0.0);
		double[] w = segWindow(r[4], r[7], vOut, WE_V_RUN_MIN, WE_V_RUN_MAX);
		return w == null ? null : new double[] {r[6] + w[0], r[6] + w[1]};
	}

	/** An arch from `from` (A) to `to` (D), or an error text (and nothing changed). */
	public String tryPush(double[] from, double[] to, double apex, double tOut, double vOut, double tIn, double vIn, double[] hold) {
		if (arches.size() >= WE_ARCS_MAX) {
			return "at most " + WE_ARCS_MAX + " arches";
		}
		if (arches.isEmpty() && (Math.abs(from[0]) > 1e-6 || Math.abs(from[2]) > 1e-6)) {
			return "the first arch breaches at the origin";
		}
		double dx = to[0] - from[0], dz = to[2] - from[2];
		double w = Math.sqrt(dx * dx + dz * dz);
		if (w <= 2.0 * WE_R || apex <= WE_R) {
			return "an arch spans more than the body is wide and stands higher";
		}
		if (!arches.isEmpty()) {
			WeArch p = arches.get(arches.size() - 1);
			double ex = from[0] - p.to[0], ez = from[2] - p.to[2];
			double hd = Math.sqrt(ex * ex + ez * ez);
			if (!(hd >= WE_RUN_MIN && hd <= WE_RUN_MAX)) {
				return "the next breach is " + hd + " from the last bite";
			}
		}
		if (!(tIn > tOut)) {
			return "t_in is not after t_out";
		}
		if (hold != null && !(tOut < hold[0] && hold[0] < hold[1] && hold[1] < tIn && hold[3] > 0.0 && hold[2] > 0.0)) {
			return "the hold is not within t_out..t_in";
		}
		double[] r = runInto(from, arches.isEmpty() ? 0.0 : arches.get(0).runFrom[1]);
		double[] runFrom = {r[0], r[1], r[2]};
		double runY = r[3], runLen = r[4], runT = r[6], runV = r[7];
		boolean runDive = r[5] > 0.5;
		double[] win = segWindow(runLen, runV, vOut, WE_V_RUN_MIN, WE_V_RUN_MAX);
		if (win == null) {
			return "the run can't come out at that speed";
		}
		if (!(tOut >= runT + win[0] && tOut <= runT + win[1])) {
			return "the run can come out at " + (runT + win[0]) + " to " + (runT + win[1]) + ", not " + tOut;
		}
		double[] tab = weArcTable(0.5 * w, apex);
		double len = tab[0];
		double s0 = arches.isEmpty() ? 0.0 : sEnd() + runLen;
		WeArch arch = new WeArch();
		arch.from = from.clone();
		arch.to = to.clone();
		arch.apex = apex;
		arch.len = len;
		arch.s0 = s0;
		arch.runFrom = runFrom;
		arch.runY = runY;
		arch.runLen = runLen;
		arch.runDive = runDive;
		arch.runT = runT;
		arch.runV = runV;
		arch.tOut = tOut;
		arch.vOut = vOut;
		arch.tIn = tIn;
		arch.vIn = vIn;
		arch.hold = hold == null ? null : hold.clone();
		System.arraycopy(tab, 1, arch.theta, 0, WE_TN + 1);
		List<double[]> ks = new ArrayList<>();
		ks.add(new double[] {tOut, 0.0, vOut});
		if (hold != null) {
			double half = 0.5 * hold[3] * (hold[1] - hold[0]);
			ks.add(new double[] {hold[0], hold[2] - half, hold[3]});
			ks.add(new double[] {hold[1], hold[2] + half, hold[3]});
		}
		ks.add(new double[] {tIn, len, vIn});
		for (int i = 0; i + 1 < ks.size(); i++) {
			double[] a = ks.get(i), b = ks.get(i + 1);
			double lo = hermVrange(b[0] - a[0], b[1] - a[1], a[2], b[2])[0];
			if (lo <= 0.0 || b[1] <= a[1]) {
				return "the head would stop on the arch";
			}
		}
		arches.add(arch);
		return null;
	}

	/** `tryPush`, its refusal an exception (for plans whose numbers are known to hold). */
	public WePath push(double[] from, double[] to, double apex, double tOut, double vOut, double tIn, double vIn, double[] hold) {
		String e = tryPush(from, to, apex, tOut, vOut, tIn, vIn, hold);
		if (e != null) {
			throw new IllegalStateException("World Eater path: " + e);
		}
		return this;
	}

	private void relayout() {
		for (int i = 0; i < arches.size(); i++) {
			double[] st;
			double y, len;
			boolean dive;
			if (i == 0) {
				WeArch a = arches.get(0);
				st = a.runFrom;
				y = Math.min(st[1], a.from[1]) - WE_RUN_DEPTH;
				len = runLength(st, a.from, y, false);
				dive = false;
			} else {
				double[] p = arches.get(i - 1).to;
				WeArch a = arches.get(i);
				st = p;
				y = Math.min(p[1], a.from[1]) - WE_RUN_DEPTH;
				len = runLength(p, a.from, y, true);
				dive = true;
			}
			double s0 = i == 0 ? 0.0 : arches.get(i - 1).s1() + len;
			WeArch a = arches.get(i);
			a.runFrom = st.clone();
			a.runY = y;
			a.runLen = len;
			a.runDive = dive;
			a.s0 = s0;
		}
	}

	/** Hole h's land height (2 i arch i's breach, 2 i + 1 its bite). */
	public void setHoleHeight(int h, double y) {
		int i = h / 2;
		if (i < arches.size()) {
			WeArch a = arches.get(i);
			if (h % 2 == 0) {
				a.from[1] = y;
			} else {
				a.to[1] = y;
			}
		}
		relayout();
	}

	public void setSignHeight(double y) {
		if (!arches.isEmpty()) {
			arches.get(0).runFrom[1] = y;
		}
		relayout();
	}

	private WeKnot[] knotsArr() {
		List<WeKnot> out = new ArrayList<>();
		if (!arches.isEmpty()) {
			WeArch a = arches.get(0);
			out.add(new WeKnot(a.runT, a.runS(), a.runV));
		}
		for (WeArch a : arches) {
			out.add(new WeKnot(a.tOut, a.s0, a.vOut));
			if (a.hold != null) {
				double half = 0.5 * a.hold[3] * (a.hold[1] - a.hold[0]);
				out.add(new WeKnot(a.hold[0], a.s0 + a.hold[2] - half, a.hold[3]));
				out.add(new WeKnot(a.hold[1], a.s0 + a.hold[2] + half, a.hold[3]));
			}
			out.add(new WeKnot(a.tIn, a.s1(), a.vIn));
		}
		return out.toArray(new WeKnot[0]);
	}

	public List<WeKnot> knots() {
		return List.of(knotsArr());
	}

	/** The head's s and speed at strike time t: [s, v]. */
	public double[] head(double t) {
		WeKnot[] k = knotsArr();
		int n = k.length;
		if (n == 0) {
			return new double[] {-1.0e4, 0.0};
		}
		if (t <= k[0].t) {
			return new double[] {k[0].s + k[0].v * (t - k[0].t), k[0].v};
		}
		for (int i = 1; i < n; i++) {
			if (t <= k[i].t) {
				return hermite(k[i - 1].t, k[i - 1].s, k[i - 1].v, k[i].t, k[i].s, k[i].v, t);
			}
		}
		WeKnot l = k[n - 1];
		return new double[] {l.s + l.v * (t - l.t), l.v};
	}

	public double timeAt(double s) {
		double lo = -200.0, hi = 400.0;
		for (int i = 0; i < 50; i++) {
			double m = 0.5 * (lo + hi);
			if (head(m)[0] < s) {
				lo = m;
			} else {
				hi = m;
			}
		}
		return 0.5 * (lo + hi);
	}

	/** The point at s along the centreline and its unit tangent: [x, y, z, tx, ty, tz]. */
	public double[] point(double s) {
		if (arches.isEmpty()) {
			return new double[] {0.0, s, 0.0, 0.0, 1.0, 0.0};
		}
		for (WeArch a : arches) {
			if (s < a.s0) {
				return runAt(a, s - a.runS());
			}
			if (s <= a.s1()) {
				return archAt(a, s - a.s0);
			}
		}
		double[] k = endKnot();
		return new double[] {k[0], k[1] - (s - sEnd()), k[2], 0.0, -1.0, 0.0};
	}

	public List<WeHole> holes() {
		List<WeHole> out = new ArrayList<>();
		for (int i = 0; i < arches.size(); i++) {
			WeArch a = arches.get(i);
			out.add(new WeHole(WeHoleKind.BREACH, i, a.from, a.tOut, timeAt(a.s0 + WE_LEN)));
			out.add(new WeHole(WeHoleKind.BITE, i, a.to, a.tIn, timeAt(a.s1() + WE_LEN)));
		}
		return out;
	}

	public List<WeRun> runs() {
		List<WeRun> out = new ArrayList<>();
		for (WeArch a : arches) {
			out.add(new WeRun(a.from, a.to, a.tOut, a.tIn, timeAt(a.s0 + WE_LEN), timeAt(a.s1() + WE_LEN)));
		}
		return out;
	}

	public List<WeTunnel> tunnels() {
		List<WeTunnel> out = new ArrayList<>();
		for (int i = 0; i < arches.size(); i++) {
			WeArch a = arches.get(i);
			out.add(new WeTunnel(i, a.runFrom, a.from, a.runY, a.runT, a.tOut, timeAt(a.runS() + WE_LEN), timeAt(a.s0 + WE_LEN)));
		}
		return out;
	}

	public WeMound mound(double t) {
		WeMound none = new WeMound(new double[3], 0.0, 0.0, new double[3], -1);
		double s = head(t)[0];
		for (int i = 0; i < arches.size(); i++) {
			WeArch a = arches.get(i);
			if (s > a.s1()) {
				continue;
			}
			if (s >= a.s0) {
				return none;
			}
			if (i > 0 && s < a.runS()) {
				return none;
			}
			double[] p = runAt(a, s - a.runS());
			double ex = a.from[0] - a.runFrom[0], ez = a.from[2] - a.runFrom[2];
			double hd2 = Math.max(ex * ex + ez * ez, 1e-9);
			double f = Math.max(0.0, Math.min(1.0, ((p[0] - a.runFrom[0]) * ex + (p[2] - a.runFrom[2]) * ez) / hd2));
			double land = a.runFrom[1] + (a.from[1] - a.runFrom[1]) * f;
			double rise = a.runDive ? ss(a.runT + 0.5, a.runT + 2.1, t) : ss(a.runT, a.runT + 1.6, t);
			double h = WE_MOUND_H * rise * (1.0 - ss(a.tOut - 1.4, a.tOut - 0.4, t));
			double dome = WE_DOME_H * ss(a.tOut - WE_DOME_LEAD, a.tOut, t);
			return new WeMound(new double[] {p[0], land, p[2]}, h, dome, a.from, i);
		}
		return none;
	}

	// ---- the table's words ----

	public int[] words() {
		float[] w = new float[WE_A0 + arches.size() * WE_AW];
		w[WE_T_COUNT] = arches.size();
		w[WE_T_MAGIC] = 1.0f;
		w[WE_T_SIGN] = (float) signDir[0];
		w[WE_T_SIGN + 1] = (float) signDir[1];
		w[WE_T_LEN] = (float) WE_LEN;
		w[WE_T_T0] = (float) (arches.isEmpty() ? WE_SIGN_T0 : arches.get(0).runT);
		w[WE_T_V0] = (float) (arches.isEmpty() ? WE_V_SIGN : arches.get(0).runV);
		for (int i = 0; i < arches.size(); i++) {
			WeArch a = arches.get(i);
			int r = WE_A0 + i * WE_AW;
			for (int j = 0; j < 3; j++) {
				w[r + WE_R_FROM + j] = (float) a.from[j];
				w[r + WE_R_TO + j] = (float) a.to[j];
			}
			w[r + WE_R_APEX] = (float) a.apex;
			w[r + WE_R_LEN] = (float) a.len;
			w[r + WE_R_S] = (float) a.s0;
			w[r + WE_R_RUN] = (float) a.runFrom[0];
			w[r + WE_R_RUN + 1] = (float) a.runFrom[2];
			w[r + WE_R_TOUT] = (float) a.tOut;
			w[r + WE_R_VOUT] = (float) a.vOut;
			w[r + WE_R_TIN] = (float) a.tIn;
			w[r + WE_R_VIN] = (float) a.vIn;
			double[] h = a.hold != null ? a.hold : new double[] {-1.0, -1.0, 0.0, 0.0};
			w[r + WE_R_H0] = (float) h[0];
			w[r + WE_R_H1] = (float) h[1];
			w[r + WE_R_HC] = (float) h[2];
			w[r + WE_R_HV] = (float) h[3];
			for (int k = 0; k <= WE_TN; k++) {
				w[r + WE_R_TH + k] = (float) a.theta[k];
			}
			w[r + WE_R_RUN_LEN] = (float) a.runLen;
			w[r + WE_R_RUN_DIVE] = a.runDive ? 1.0f : 0.0f;
			w[r + WE_R_RUN_LAND] = (float) a.runFrom[1];
			w[r + WE_R_RUN_Y] = (float) a.runY;
			w[r + WE_R_RUN_T] = (float) a.runT;
			w[r + WE_R_RUN_V] = (float) a.runV;
		}
		int[] out = new int[w.length];
		for (int i = 0; i < w.length; i++) {
			out[i] = Float.floatToRawIntBits(w[i]);
		}
		return out;
	}

	private static double fw(int[] words, int i) {
		return i < words.length ? (double) Float.intBitsToFloat(words[i]) : 0.0;
	}

	/** The path back from its words (as the pass reads them: f32). */
	public static WePath fromWords(int[] words) {
		int n = (int) Math.min(Math.max(Math.round(fw(words, WE_T_COUNT)), 0), WE_ARCS_MAX);
		WePath p = new WePath(new double[] {fw(words, WE_T_SIGN), fw(words, WE_T_SIGN + 1)});
		for (int i = 0; i < n; i++) {
			int o = WE_A0 + i * WE_AW;
			WeArch a = new WeArch();
			a.from = new double[] {fw(words, o + WE_R_FROM), fw(words, o + WE_R_FROM + 1), fw(words, o + WE_R_FROM + 2)};
			a.to = new double[] {fw(words, o + WE_R_TO), fw(words, o + WE_R_TO + 1), fw(words, o + WE_R_TO + 2)};
			a.apex = fw(words, o + WE_R_APEX);
			a.len = fw(words, o + WE_R_LEN);
			a.s0 = fw(words, o + WE_R_S);
			a.runFrom = new double[] {fw(words, o + WE_R_RUN), fw(words, o + WE_R_RUN_LAND), fw(words, o + WE_R_RUN + 1)};
			a.runY = fw(words, o + WE_R_RUN_Y);
			a.runLen = fw(words, o + WE_R_RUN_LEN);
			a.runDive = fw(words, o + WE_R_RUN_DIVE) > 0.5;
			a.runT = fw(words, o + WE_R_RUN_T);
			a.runV = fw(words, o + WE_R_RUN_V);
			a.tOut = fw(words, o + WE_R_TOUT);
			a.vOut = fw(words, o + WE_R_VOUT);
			a.tIn = fw(words, o + WE_R_TIN);
			a.vIn = fw(words, o + WE_R_VIN);
			double h0 = fw(words, o + WE_R_H0);
			a.hold = h0 >= 0.0 ? new double[] {h0, fw(words, o + WE_R_H1), fw(words, o + WE_R_HC), fw(words, o + WE_R_HV)} : null;
			for (int k = 0; k <= WE_TN; k++) {
				a.theta[k] = fw(words, o + WE_R_TH + k);
			}
			p.arches.add(a);
		}
		return p;
	}

	// ---- positions along it ----

	private static double[] archAt(WeArch a, double sp) {
		double[] sd = a.span();
		double w = sd[0];
		double ax = 0.5 * w, by = a.apex;
		double h = a.len / WE_TN;
		double x = Math.max(0.0, Math.min((double) WE_TN, sp / h));
		int k = Math.min((int) Math.floor(x), WE_TN - 1);
		double t0 = a.theta[k], t1 = a.theta[k + 1];
		double th = hermite(0.0, t0, archM(t0, h, ax, by), 1.0, t1, archM(t1, h, ax, by), x - k)[0];
		double s = Math.sin(th), c = Math.cos(th);
		double along = ax * (1.0 - c);
		double[] tan = norm(new double[] {sd[1] * ax * s, (a.to[1] - a.from[1]) * 0.5 * s + by * c, sd[2] * ax * s});
		return new double[] {a.from[0] + sd[1] * along, a.from[1] + (a.to[1] - a.from[1]) * 0.5 * (1.0 - c) + by * s, a.from[2] + sd[2] * along,
				tan[0], tan[1], tan[2]};
	}

	private static double archM(double th, double h, double ax, double by) {
		double s = Math.sin(th), c = Math.cos(th);
		return h / Math.max(Math.sqrt((ax * s) * (ax * s) + (by * c) * (by * c)), 1e-6);
	}

	private static double[] runAt(WeArch a, double u0) {
		double rt = WE_RUN_TURN;
		double q = 0.5 * Math.PI * rt;
		double[] st = a.runFrom;
		double dx = a.from[0] - st[0], dz = a.from[2] - st[2];
		double hd = Math.max(Math.sqrt(dx * dx + dz * dz), 1e-6);
		double ex = dx / hd, ez = dz / hd;
		double y = a.runY;
		double u = u0;
		double x0 = 0.0;
		if (a.runDive) {
			double v1 = st[1] - (y + rt);
			if (u < v1) {
				return new double[] {st[0], st[1] - u, st[2], 0.0, -1.0, 0.0};
			}
			u -= v1;
			if (u < q) {
				double s = Math.sin(u / rt), c = Math.cos(u / rt);
				return new double[] {st[0] + ex * (rt - rt * c), y + rt - rt * s, st[2] + ez * (rt - rt * c), ex * s, -c, ez * s};
			}
			u -= q;
			x0 = rt;
		}
		double lv = hd - rt - x0;
		if (u < lv) {
			return new double[] {st[0] + ex * (x0 + u), y, st[2] + ez * (x0 + u), ex, 0.0, ez};
		}
		u -= lv;
		if (u < q) {
			double s = Math.sin(u / rt), c = Math.cos(u / rt);
			double xx = hd - rt + rt * s;
			return new double[] {st[0] + ex * xx, y + rt - rt * c, st[2] + ez * xx, ex * c, s, ez * c};
		}
		u -= q;
		return new double[] {a.from[0], y + rt + u, a.from[2], 0.0, 1.0, 0.0};
	}

	// ---- the default plan (the scripted take's) ----

	public static WePath defaultPlan(WeGeo geo) {
		double len = weArcTable(0.5 * WE_SPAN, WE_APEX)[0];
		double pour = len / (WE_TAIL_IN - WE_TAIL_OUT);
		WePath p = new WePath(geo.dir);
		p.push(new double[3], geo.d, WE_APEX, WE_BREACH, WE_V_BREACH, WE_BITE, pour, new double[] {WE_BELLOW[0], WE_BELLOW[1], 0.5 * len, WE_V_HOLD});
		return p;
	}

	// ---- the caught eye ----

	/** A caught player's eye (we_path.rs's WeEye): on the centreline at s(t), a cubic through its knots, blended from where they stood. */
	public static final class WeEye {
		public double tClose, tFree, beat, blend;
		public double[] stand = new double[3];
		/** Out of the mouth at [0], at [1..4] moving [4..7], to the let-go at [7..10] moving [10..13]; or null. */
		public double[] flight;
		public List<double[]> knots = new ArrayList<>();
		static final int WE_EYE_K = 24;

		/** A copy of its own (its arrays and knots not shared). */
		public WeEye copy() {
			WeEye c = new WeEye();
			c.tClose = tClose;
			c.tFree = tFree;
			c.beat = beat;
			c.blend = blend;
			c.stand = stand.clone();
			c.flight = flight == null ? null : flight.clone();
			c.knots = new ArrayList<>(knots);
			return c;
		}

		public int[] words() {
			int n = Math.min(knots.size(), WE_EYE_MAX);
			List<Double> w = new ArrayList<>(List.of(tClose, tFree, (double) n, beat, blend, stand[0], stand[1], stand[2]));
			double[] f = flight != null ? flight : new double[13];
			for (double v : f) {
				w.add(v);
			}
			while (w.size() < WE_EYE_K) {
				w.add(0.0);
			}
			for (int i = 0; i < n; i++) {
				for (double v : knots.get(i)) {
					w.add(v);
				}
			}
			int[] out = new int[w.size()];
			for (int i = 0; i < out.length; i++) {
				out[i] = Float.floatToRawIntBits((float) (double) w.get(i));
			}
			return out;
		}

		public static WeEye fromWords(int[] data) {
			double[] w = new double[WE_EYE_K + 3 * WE_EYE_MAX];
			for (int i = 0; i < w.length; i++) {
				w[i] = fw(data, WE_EYE_T + i);
			}
			if (w[0] <= 0.0) {
				return null;
			}
			int n = (int) Math.min(Math.max(w[2], 0.0), WE_EYE_MAX);
			WeEye e = new WeEye();
			e.tClose = w[0];
			e.tFree = w[1];
			e.beat = w[3];
			e.blend = w[4];
			e.stand = new double[] {w[5], w[6], w[7]};
			if (w[8] > 0.0) {
				e.flight = new double[13];
				System.arraycopy(w, 8, e.flight, 0, 13);
			}
			for (int k = 0; k < n; k++) {
				e.knots.add(new double[] {w[WE_EYE_K + 3 * k], w[WE_EYE_K + 1 + 3 * k], w[WE_EYE_K + 2 + 3 * k]});
			}
			return e;
		}

		public double s(double t) {
			if (knots.isEmpty()) {
				return 0.0;
			}
			if (t <= knots.get(0)[0]) {
				return knots.get(0)[1];
			}
			int i = 0;
			while (i < knots.size() && knots.get(i)[0] <= t) {
				i++;
			}
			if (i >= knots.size()) {
				return knots.get(knots.size() - 1)[1];
			}
			double[] a = knots.get(i - 1), b = knots.get(i);
			double dt = Math.max(b[0] - a[0], 1e-6);
			double u = (t - a[0]) / dt;
			double u2 = u * u, u3 = u * u * u;
			return (2.0 * u3 - 3.0 * u2 + 1.0) * a[1] + (u3 - 2.0 * u2 + u) * a[2] * dt + (-2.0 * u3 + 3.0 * u2) * b[1] + (u3 - u2) * b[2] * dt;
		}

		public double mix(double t) {
			double u = Math.max(0.0, Math.min(1.0, (t - tClose - beat) / Math.max(blend, 1e-3)));
			return u * u * u * (u * (6.0 * u - 15.0) + 10.0);
		}

		/** Its flight's place and velocity at t: [x, y, z, vx, vy, vz], or null. */
		public double[] flying(double t) {
			if (flight == null || t < flight[0]) {
				return null;
			}
			double[] f = flight;
			double d = Math.max(tFree - f[0], 1e-3);
			double u = Math.max(0.0, Math.min(1.0, (t - f[0]) / d));
			double u2 = u * u, u3 = u * u * u;
			double h00 = 2.0 * u3 - 3.0 * u2 + 1.0, h10 = u3 - 2.0 * u2 + u, h01 = -2.0 * u3 + 3.0 * u2, h11 = u3 - u2;
			double d00 = 6.0 * u2 - 6.0 * u, d10 = 3.0 * u2 - 4.0 * u + 1.0, d01 = -6.0 * u2 + 6.0 * u, d11 = 3.0 * u2 - 2.0 * u;
			double[] o = new double[6];
			for (int i = 0; i < 3; i++) {
				o[i] = h00 * f[1 + i] + h10 * f[4 + i] * d + h01 * f[7 + i] + h11 * f[10 + i] * d;
				o[3 + i] = (d00 * f[1 + i] + d01 * f[7 + i]) / d + d10 * f[4 + i] + d11 * f[10 + i];
			}
			return o;
		}

		/** The eye's place on `path` at t and 1 from the shut to the let-go (else 0). */
		public double[] at(WePath path, double t) {
			double[] fl = flying(t);
			if (fl != null) {
				return new double[] {fl[0], fl[1], fl[2], t <= tFree ? 1.0 : 0.0};
			}
			double[] p = path.point(s(t));
			double m = mix(t);
			double w = t >= tClose && t <= tFree ? 1.0 : 0.0;
			return new double[] {stand[0] + (p[0] - stand[0]) * m, stand[1] + (p[1] - stand[1]) * m, stand[2] + (p[2] - stand[2]) * m, w};
		}

		public double[] dir(WePath path, double t) {
			double[] fl = flying(t);
			if (fl != null) {
				double l = Math.max(Math.sqrt(fl[3] * fl[3] + fl[4] * fl[4] + fl[5] * fl[5]), 1e-9);
				return new double[] {fl[3] / l, fl[4] / l, fl[5] / l};
			}
			double[] p = path.point(s(t));
			return new double[] {p[3], p[4], p[5]};
		}
	}
}
