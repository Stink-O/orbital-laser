package dev.orbital.worldeater;

import static dev.orbital.worldeater.WePath.WE_ARCS_MAX;
import static dev.orbital.worldeater.WePath.WE_BREACH;
import static dev.orbital.worldeater.WePath.WE_LEN;
import static dev.orbital.worldeater.WePath.WE_R;
import static dev.orbital.worldeater.WePath.WE_RUN_DEPTH;
import static dev.orbital.worldeater.WePath.WE_RUN_MAX;
import static dev.orbital.worldeater.WePath.WE_RUN_MIN;
import static dev.orbital.worldeater.WePath.WE_V_HOLD;
import static dev.orbital.worldeater.WePath.weArcTable;

import dev.orbital.worldeater.WePath.WeArch;
import dev.orbital.worldeater.WePath.WeKnot;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * The World Eater's hunt (we_land_hunt.rs): where the worm breaks out next and where it dives, from where the player is. Pure:
 * no world in here.
 */
public final class WeHunt {
	private WeHunt() {}

	public static final double WE_HUNT_LEN = 90.0, LAST_T_IN = 52.0, LAST_T_IN_SPIT = 58.0, RUN_TURN = 120.0, TURN_MAX = 80.0, TURN_FIRST = 100.0, KNOT_GAP = 110.0;
	public static final double CLEAR = 2.0 * WE_R + 8.0;
	public static final double SPIT_HOLD = 4.4, SPIT_HV = 8.0, RUN_V_CAUGHT = 85.0, RUN_CAUGHT = 320.0;

	public enum Kind {
		HOP, BIG, SPIT;

		/** Its spans (least, most). */
		public double[] span() {
			return switch (this) {
				case HOP -> new double[] {130.0, 230.0};
				case BIG -> new double[] {170.0, 320.0};
				case SPIT -> new double[] {200.0, 230.0};
			};
		}

		/** Its speeds out and in (blocks a second). */
		public double[] speeds() {
			return switch (this) {
				case HOP -> new double[] {125.0, 132.0};
				case BIG -> new double[] {140.0, 153.0};
				case SPIT -> new double[] {70.0, 110.0};
			};
		}

		public double apex(double span, double r) {
			return switch (this) {
				case HOP -> Math.max(60.0, Math.min(150.0, span * (0.42 + 0.25 * r)));
				case BIG -> 230.0 + 40.0 * r;
				case SPIT -> 60.0;
			};
		}
	}

	/** An arch's times from its `t_out`: t_in and the hold (h0, h1, middle, speed) or null. */
	public record ArchTimes(double tIn, double[] hold) {}

	public static ArchTimes archTimes(double len, Kind kind, double tOut, double vOut) {
		double vIn = kind.speeds()[1];
		if (kind == Kind.BIG) {
			double half = 0.5 * len;
			double hv = WE_V_HOLD;
			double h0 = tOut + (half - hv) / (0.5 * (vOut + hv) * 1.13);
			double h1 = h0 + 2.0;
			return new ArchTimes(h1 + (half - hv) / (0.5 * (hv + vIn) * 0.81), new double[] {h0, h1, half, hv});
		}
		if (kind == Kind.SPIT) {
			double half = 0.5 * len;
			double hv = SPIT_HV;
			double h0 = tOut + (half - hv) / (0.5 * (vOut + hv) * 1.05);
			double h1 = h0 + SPIT_HOLD;
			return new ArchTimes(h1 + (half - hv) / (0.5 * (hv + vIn) * 0.81), new double[] {h0, h1, half, hv});
		}
		return new ArchTimes(tOut + len / (0.82 * 0.5 * (vOut + vIn)), null);
	}

	public static double hopGap(double r) {
		return 130.0 + 40.0 * r;
	}

	/** The run before an arch: the length the seed would like and the head's mean speed. */
	public static double[] runWant(double r) {
		return r < 0.4 ? new double[] {180.0 + 80.0 * r, 170.0 + 40.0 * r} : new double[] {300.0 + 280.0 * (r - 0.4), 80.0 + 50.0 * r};
	}

	/** A candidate: the next breach A and the dive D beyond it (from the origin), how it scores. */
	public static final class Pick {
		public double[] a, d;
		public double score;

		public Pick(double[] a, double[] d, double score) {
			this.a = a;
			this.d = d;
			this.score = score;
		}

		public Pick copy() {
			return new Pick(a.clone(), d.clone(), score);
		}
	}

	private static double[] rot(double[] d, double deg) {
		double rad = Math.toRadians(deg);
		double s = Math.sin(rad), c = Math.cos(rad);
		return new double[] {d[0] * c - d[1] * s, d[0] * s + d[1] * c};
	}

	private static double dist2(double[] a, double[] b) {
		double x = a[0] - b[0], z = a[1] - b[1];
		return Math.sqrt(x * x + z * z);
	}

	private record Breach(double[] a, double[] rd, double runScore) {}

	private record Way(double off, double[] d, Double exact) {}

	/**
	 * The candidates for the next arch, best first: `kind`, aimed at the player's place `aim`; `next` the kind of the arch after it
	 * (null for none); `runLen` the run the seed would like; `caught` a swallowed player rides the run.
	 */
	public static List<Pick> picks(WePath path, double[] aim, Kind kind, Kind next, double runLen, boolean caught, double r) {
		List<double[]> holes = new ArrayList<>();
		for (WeArch a : path.arches) {
			holes.add(new double[] {a.from[0], a.from[2]});
			holes.add(new double[] {a.to[0], a.to[2]});
		}
		Predicate<double[]> clear = p -> {
			for (double[] h : holes) {
				if ((h[0] - p[0]) * (h[0] - p[0]) + (h[1] - p[1]) * (h[1] - p[1]) < KNOT_GAP * KNOT_GAP) {
					return false;
				}
			}
			return true;
		};
		List<Breach> aa = new ArrayList<>();
		boolean first;
		if (path.arches.isEmpty()) {
			aa.add(new Breach(new double[] {0.0, 0.0}, path.signDir, 0.0));
			first = true;
		} else {
			WeArch l = path.arches.get(path.arches.size() - 1);
			double dx = l.to[0] - l.from[0], dz = l.to[2] - l.from[2];
			double w = Math.max(Math.sqrt(dx * dx + dz * dz), 1e-6);
			double[] came = {dx / w, dz / w};
			double hi = caught ? RUN_CAUGHT : WE_RUN_MAX;
			for (int k = -8; k <= 8; k++) {
				double off = k * 15.0;
				double[] d = rot(came, off);
				double len = WE_RUN_MIN + 1.0;
				while (len <= hi + 1e-9) {
					double[] a = {l.to[0] + d[0] * len, l.to[2] + d[1] * len};
					if (clear.test(a)) {
						aa.add(new Breach(a, d, 0.1 * Math.abs(off) + 0.25 * Math.abs(len - runLen)));
					}
					len += 40.0;
				}
			}
			if (kind == Kind.BIG) {
				double[] sp = kind.span();
				double lo = sp[0], hiSpan = sp[1];
				double span = lo + 10.0;
				while (span <= hiSpan) {
					for (int k = 0; k < 24; k++) {
						double rad = Math.toRadians(k * 15.0);
						double s = Math.sin(rad), c = Math.cos(rad);
						double[] a = {aim[0] + c * span, aim[1] + s * span};
						double rx = a[0] - l.to[0], rz = a[1] - l.to[2];
						double len = Math.sqrt(rx * rx + rz * rz);
						if (!(len >= WE_RUN_MIN + 1.0 && len <= hi - 1.0) || !clear.test(a)) {
							continue;
						}
						double[] d = {rx / len, rz / len};
						double off = Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, d[0] * came[0] + d[1] * came[1]))));
						double[] lunge = {(aim[0] - a[0]) / span, (aim[1] - a[1]) / span};
						if (off > RUN_TURN || lunge[0] * d[0] + lunge[1] * d[1] < Math.cos(Math.toRadians(TURN_FIRST))) {
							continue;
						}
						aa.add(new Breach(a, d, 0.1 * off + 0.25 * Math.abs(len - runLen)));
					}
					span += 50.0;
				}
			}
			first = false;
		}
		double turn = first ? TURN_FIRST : TURN_MAX;
		int steps = WeUtil.i32(Math.floor(turn / 10.0));
		List<double[]> turns = new ArrayList<>();
		for (int k = -steps; k <= steps; k++) {
			double rad = Math.toRadians(k * 10.0);
			turns.add(new double[] {k * 10.0, Math.cos(rad), Math.sin(rad)});
		}
		double[] sp = kind.span();
		double lo = sp[0], hi = sp[1];
		double gap = hopGap(r);
		List<Pick> out = new ArrayList<>();
		List<Pick> each = new ArrayList<>();
		for (Breach br : aa) {
			double[] a = br.a(), rd = br.rd();
			int firstOfA = out.size();
			double da = dist2(a, aim);
			double aScore = switch (kind) {
				case HOP -> !first ? Math.abs(da - gap) : 0.0;
				case BIG -> Math.abs(Math.max(lo, Math.min(hi, da)) - da);
				default -> 0.0;
			};
			List<Way> ways = new ArrayList<>();
			for (double[] t : turns) {
				ways.add(new Way(t[0], new double[] {rd[0] * t[1] - rd[1] * t[2], rd[0] * t[2] + rd[1] * t[1]}, null));
			}
			if (kind == Kind.BIG && da >= lo && da <= hi) {
				double[] d = {(aim[0] - a[0]) / da, (aim[1] - a[1]) / da};
				double c = d[0] * rd[0] + d[1] * rd[1];
				if (c >= Math.cos(Math.toRadians(TURN_FIRST))) {
					ways.add(new Way(Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, c)))), d, da));
				}
			}
			for (Way wy : ways) {
				double off = wy.off();
				double[] d = wy.d();
				double span = wy.exact() != null ? wy.exact() : lo;
				double spanEnd = (wy.exact() != null ? wy.exact() : hi) + 1e-9;
				while (span <= spanEnd) {
					double[] dd = {a[0] + d[0] * span, a[1] + d[1] * span};
					span += 20.0;
					if (!clear.test(dd)) {
						continue;
					}
					double dp = dist2(dd, aim);
					double dScore;
					switch (kind) {
						case BIG -> dScore = 4.0 * dp;
						case SPIT -> dScore = Math.max(110.0 - dp, 0.0) * 2.0;
						default -> {
							double near = Math.max(110.0 - dp, 0.0) * 3.0;
							double c2 = dp > 1.0 ? ((aim[0] - dd[0]) * d[0] + (aim[1] - dd[1]) * d[1]) / dp : 1.0;
							double behind = next == Kind.BIG ? 300.0 * Math.max(0.5 - c2, 0.0) : 60.0 * Math.max(-0.5 - c2, 0.0);
							double far = next == Kind.BIG ? Math.max(250.0 - dp, 0.0) + Math.max(dp - 650.0, 0.0) : Math.max(dp - 600.0, 0.0);
							dScore = near + behind + far;
						}
					}
					double firstScore = first && kind == Kind.HOP ? 0.5 * dp : 0.0;
					out.add(new Pick(new double[] {a[0], 0.0, a[1]}, new double[] {dd[0], 0.0, dd[1]},
							br.runScore() + aScore + dScore + firstScore + 0.12 * Math.abs(off)));
				}
			}
			Pick best = null;
			for (int i = firstOfA; i < out.size(); i++) {
				if (best == null || Double.compare(out.get(i).score, best.score) < 0) {
					best = out.get(i);
				}
			}
			if (best != null) {
				each.add(best.copy());
			}
		}
		WeUtil.Meter.spend(450L * out.size() + 400L * aa.size());
		if (out.size() > 60) {
			// (the best 60, partitioned as the Rust's `select_nth_unstable_by` leaves them: which of the equal scores at the 60th
			// are kept, and their order, which the stable sort below keeps, are the Rust's)
			WeUtil.selectNth(out, 60, (p, q) -> Double.compare(p.score, q.score));
			out = new ArrayList<>(out.subList(0, 60));
		}
		if (kind == Kind.HOP && next == Kind.BIG) {
			for (Pick p : out) {
				if (!bigCanReach(p, aim, clear)) {
					p.score += 400.0;
				}
			}
			for (Pick p : each) {
				if (!bigCanReach(p, aim, clear)) {
					p.score += 400.0;
				}
			}
		}
		out.sort(Comparator.comparingDouble(p -> p.score));
		each.sort(Comparator.comparingDouble(p -> p.score));
		out.addAll(each);
		return out;
	}

	/** Whether a big arch after a hop with pick `p` could breach somewhere it can lunge from straight onto `aim`. */
	public static boolean bigCanReach(Pick p, double[] aim, Predicate<double[]> clear) {
		double dx = p.d[0] - p.a[0], dz = p.d[2] - p.a[2];
		double w = Math.max(Math.sqrt(dx * dx + dz * dz), 1e-6);
		double[] came = {dx / w, dz / w};
		double[] sp = Kind.BIG.span();
		double lo = sp[0], hi = sp[1];
		double turn = Math.cos(Math.toRadians(RUN_TURN)), lungeTurn = Math.cos(Math.toRadians(TURN_FIRST));
		WeUtil.Meter.spend(24 * 4 * 60);
		double span = lo + 10.0;
		while (span <= hi) {
			for (int k = 0; k < 24; k++) {
				double rad = Math.toRadians(k * 15.0);
				double s = Math.sin(rad), c = Math.cos(rad);
				double[] a = {aim[0] + c * span, aim[1] + s * span};
				double rx = a[0] - p.d[0], rz = a[1] - p.d[2];
				double len = Math.sqrt(rx * rx + rz * rz);
				if (!(len >= WE_RUN_MIN + 1.0 && len <= WE_RUN_MAX - 1.0)) {
					continue;
				}
				double[] d = {rx / len, rz / len};
				if (d[0] * came[0] + d[1] * came[1] >= turn && ((aim[0] - a[0]) * d[0] + (aim[1] - a[1]) * d[1]) / span >= lungeTurn
						&& offHop(new double[] {p.a[0], p.a[2]}, a) && offHop(new double[] {p.d[0], p.d[2]}, a) && clear.test(a)) {
					return true;
				}
			}
			span += 50.0;
		}
		return false;
	}

	private static boolean offHop(double[] h, double[] a) {
		return (h[0] - a[0]) * (h[0] - a[0]) + (h[1] - a[1]) * (h[1] - a[1]) >= KNOT_GAP * KNOT_GAP;
	}

	/** The path with pick `p` appended as an arch of `kind`, its breach as soon after `tMin` as the run allows; null if it cannot be made. */
	public static WePath withPick(WePath path, Pick p, Kind kind, double vOut, double vRun, double tMin, double r) {
		if (path.arches.size() >= WE_ARCS_MAX) {
			return null;
		}
		double tOut;
		if (path.arches.isEmpty()) {
			tOut = WE_BREACH;
		} else {
			WeArch last = path.arches.get(path.arches.size() - 1);
			double[] w = path.nextWindow(p.a, vOut);
			if (w == null) {
				return null;
			}
			double hd = Math.hypot(p.a[0] - last.to[0], p.a[2] - last.to[2]);
			double want = last.tIn + (hd + 2.0 * WE_RUN_DEPTH) / Math.max(vRun, 1.0);
			double t = Math.max(Math.max(want, tMin), w[0]);
			t = Math.min(t, w[1]);
			if (t < tMin - 1e-6) {
				return null;
			}
			tOut = t;
		}
		double span = Math.hypot(p.d[0] - p.a[0], p.d[2] - p.a[2]);
		double apex = kind.apex(span, r);
		double len = weArcTable(0.5 * span, apex)[0];
		ArchTimes at = archTimes(len, kind, tOut, vOut);
		double vIn = kind.speeds()[1];
		WePath np = path.copy();
		String err = np.tryPush(p.a, p.d, apex, tOut, vOut, at.tIn(), vIn, at.hold());
		if (err != null) {
			return null;
		}
		WeUtil.Meter.spend(150_000);
		return np;
	}

	/** The head's `s` and speed at `t` from the schedule's knots: [s, v]. */
	public static double[] headAt(List<WeKnot> k, double t) {
		if (k.isEmpty()) {
			return new double[] {-1.0e4, 0.0};
		}
		WeKnot first = k.get(0);
		if (t <= first.t()) {
			return new double[] {first.s() + first.v() * (t - first.t()), first.v()};
		}
		int lo = 0, hi = k.size();
		while (lo < hi) {
			int m = (lo + hi) >>> 1;
			if (k.get(m).t() < t) {
				lo = m + 1;
			} else {
				hi = m;
			}
		}
		int i = lo;
		if (i >= k.size()) {
			WeKnot l = k.get(k.size() - 1);
			return new double[] {l.s() + l.v() * (t - l.t()), l.v()};
		}
		WeKnot a = k.get(i - 1), b = k.get(i);
		double dt = b.t() - a.t();
		double u = Math.max(0.0, Math.min(1.0, (t - a.t()) / dt));
		double u2 = u * u, u3 = u * u * u;
		double p = (2.0 * u3 - 3.0 * u2 + 1.0) * a.s() + (u3 - 2.0 * u2 + u) * dt * a.v() + (-2.0 * u3 + 3.0 * u2) * b.s() + (u3 - u2) * dt * b.v();
		double v = (6.0 * u2 - 6.0 * u) / dt * a.s() + (3.0 * u2 - 4.0 * u + 1.0) * a.v() + (-6.0 * u2 + 6.0 * u) / dt * b.s() + (3.0 * u2 - 2.0 * u) * b.v();
		return new double[] {p, v};
	}

	/** When the head is at `s` (the schedule's monotone). */
	public static double timeAt(List<WeKnot> k, double s) {
		double lo = -200.0, hi = 400.0;
		for (int i = 0; i < 60; i++) {
			double m = 0.5 * (lo + hi);
			if (headAt(k, m)[0] < s) {
				lo = m;
			} else {
				hi = m;
			}
		}
		WeUtil.Meter.spend(60 * 400);
		return 0.5 * (lo + hi);
	}

	/** Whether the arch just pushed (the path's last) passes clear of every arch of the path still standing while it is up. */
	public static boolean clearOfItself(WePath p) {
		int n = p.arches.size();
		if (n < 2) {
			return true;
		}
		List<WeKnot> kn = p.knots();
		WeArch nw = p.arches.get(n - 1);
		double newOut = nw.tOut, newIn = timeAt(kn, nw.s1() + WE_LEN);
		List<double[]> mine = sample(p, nw);
		for (int i = 0; i < n - 1; i++) {
			WeArch a = p.arches.get(i);
			double out = a.tOut, tailIn = timeAt(kn, a.s1() + WE_LEN);
			if (tailIn < newOut || out > newIn) {
				continue;
			}
			WeUtil.Meter.spend(23 * 23 * 40 + 46 * 2_000);
			List<double[]> theirs = sample(p, a);
			for (double[] q : mine) {
				for (double[] r : theirs) {
					double d = Math.sqrt((q[0] - r[0]) * (q[0] - r[0]) + (q[1] - r[1]) * (q[1] - r[1]) + (q[2] - r[2]) * (q[2] - r[2]));
					if (d < CLEAR) {
						return false;
					}
				}
			}
		}
		return true;
	}

	private static List<double[]> sample(WePath p, WeArch a) {
		List<double[]> v = new ArrayList<>();
		for (int k = 1; k < 24; k++) {
			double[] pt = p.point(a.s0 + a.len * k / 24.0);
			v.add(new double[] {pt[0], pt[1], pt[2]});
		}
		return v;
	}

	/** The arch the hunt plans as arch `k` (`hops` low hops, then the big one); null past it. */
	public static Kind kindOf(int k, int hops) {
		if (k < hops) {
			return Kind.HOP;
		}
		return k == hops ? Kind.BIG : null;
	}
}
