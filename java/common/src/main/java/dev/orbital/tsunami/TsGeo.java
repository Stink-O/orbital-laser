package dev.orbital.tsunami;

import static dev.orbital.util.RustMath.maxMin;
import static dev.orbital.util.RustMath.smooth;

import java.util.OptionalDouble;

/**
 * The Tsunami's model (tsunami.rs's `TsGeo`; the pass, tsunami.wgsl, keeps the same functions): the front reaches a point at
 * `arr`, the water there rises over the face, holds, then drains (`prof`, `drained`, `fall`), its height by `env`. Nothing is
 * kept from frame to frame: the land's work, the sounds, the carry and the shakes all take their times from these.
 */
public final class TsGeo {
	public static final float TS_LEN = 42.0f;
	/** When the front crosses the target, its speed there (it slows past it by TS_C), the sea level it rises from under the target's ground, its amplitude over that, the face's width, the seconds the water holds, then drains over, and how far the water behind the crest sits under it. */
	public static final double TS_T = 9.0, TS_V0 = 100.0, TS_C = 1.07e-5, TS_SEA = 100.0, TS_A = 420.0, TS_FACE = 105.0, TS_HOLD = 6.5,
			TS_DRAIN = 14.0, TS_LOW = 0.15;

	/** The target's ground (x, y, z), the way the wave moves (towards the player), across it, how far the player stood from the target, how far past it the wave runs before it is spent. */
	public final double[] t;
	public final double[] m;
	public final double[] n;
	public final double dp;
	public final double send;
	public final float sd;

	/** `point`: the target's point; `me`: where the player stood as it fired. */
	public TsGeo(int bx, int by, int bz, double[] point, double[] me, float shaderSeed) {
		double tx = bx + 0.5, tz = bz + 0.5;
		float a = (float) StrictMath.atan2(me[2] - point[2], me[0] - point[0]);
		double ad = a;
		this.m = new double[] {StrictMath.cos(ad), StrictMath.sin(ad)};
		this.n = new double[] {-m[1], m[0]};
		this.dp = Math.hypot(me[0] - tx, me[2] - tz);
		this.t = new double[] {tx, by + 1.0, tz};
		this.send = Math.min(dp + 160.0, 720.0);
		float s = shaderSeed * 0.618_034f;
		this.sd = (s - (float) Math.floor(s)) * 40.0f;
	}

	public double sOf(double x, double z) {
		return (x - t[0]) * m[0] + (z - t[2]) * m[1];
	}

	public double uOf(double x, double z) {
		return (x - t[0]) * n[0] + (z - t[2]) * n[1];
	}

	public static double tau(double s) {
		double sp = Math.max(s, 0.0);
		return s / TS_V0 + TS_C * sp * sp;
	}

	/** How long the face takes to go over a point `s` out (seconds). */
	public static double riseT(double s) {
		return TS_FACE / vel(s);
	}

	public static double vel(double s) {
		return 1.0 / (1.0 / TS_V0 + 2.0 * TS_C * Math.max(s, 0.0));
	}

	public double lag(double s, double u) {
		TsUtil.Meter.spend(60);
		double sd = this.sd;
		return 3.0e-7 * u * u + (0.34 * StrictMath.sin(u * 0.0043 + sd + s * 0.0011) + 0.13 * StrictMath.sin(u * 0.0127 + sd * 1.7 - s * 0.0023)
				+ 0.05 * StrictMath.sin(u * 0.0331 + sd * 0.6 + s * 0.0041)) * smooth(-650.0, -150.0, s);
	}

	/** When the front reaches (s, u). */
	public double arr(double s, double u) {
		return TS_T + tau(s) + lag(s, u);
	}

	/** How strong the wave is at (s, u), 0 to about 1. */
	public double env(double s, double u) {
		TsUtil.Meter.spend(60);
		double sd = this.sd;
		double up = 0.22 + 0.78 * (s > -380.0 ? 1.0
				: smooth(-950.0, -600.0, s + 20.0 * StrictMath.sin(u * 0.0031 + sd * 2.1) + 12.0 * StrictMath.sin(u * 0.0083 + sd * 0.7)));
		double dec = 1.0 - 0.345 * smooth(-640.0, -40.0, s);
		double run = 1.0 - 0.13 * smooth(0.0, send, s);
		double end = 1.0 - smooth(send - 80.0, send + 30.0, s);
		double lat = 1.0 - smooth(1900.0, 3300.0, Math.abs(u));
		double lump = 1.0 + 0.028 * StrictMath.sin(u * 0.0063 + sd * 1.7 + s * 0.0016) + 0.024 * StrictMath.sin(u * 0.0171 + sd * 0.9 - s * 0.0031)
				+ 0.016 * StrictMath.sin(u * 0.0419 + sd * 2.3 + s * 0.0047);
		return up * dec * run * end * lat * lump;
	}

	/** How far it has drained at `s` at `t`, 0 to 1 (the pass's ts_x): all the land's water goes together, the seaward side a little first. */
	public double drained(double time, double s) {
		double t0 = TS_T + tau(dp) + riseT(dp) + TS_HOLD + 0.0016 * (s - dp);
		return maxMin((time - t0) / TS_DRAIN, 0.0, 1.0);
	}

	/** The level `lv` (over the target's ground) as it drains, `x`: down hard at first, slowing as it nears the land (the pass's ts_fall). */
	public static double fall(double lv, double x) {
		if (x <= 0.0) {
			return lv;
		}
		double e = smooth(0.0, 0.42, x);
		return lv + (12.0 - 118.0 * x * x - lv) * e;
	}

	/** The water's height over its sea (0 to 1) `tau` seconds after the front reached a point `s` out. */
	public static double prof(double tau, double s) {
		if (tau <= 0.0) {
			return 0.0;
		}
		double tr = TS_FACE / vel(s);
		double rr = maxMin(tau / tr, 0.0, 1.0);
		return StrictMath.pow(rr, 1.7) * (1.0 - TS_LOW * smooth(tr, tr * 3.0, tau));
	}

	/** The level the water holds at (s, u), over the target's ground (a column's ground is `g - t[1]` over it). */
	public double peak(double s, double u) {
		return TS_A * env(s, u) - TS_SEA;
	}

	/** The surface's height over the target's ground at (s, u) at `time`, none where there is no water. */
	public OptionalDouble level(double s, double u, double time) {
		double env = env(s, u);
		if (env < 0.03) {
			return OptionalDouble.empty();
		}
		double p = prof(time - arr(s, u), s);
		double x = drained(time, s);
		return p > 0.0 && x < 1.0 ? OptionalDouble.of(fall(TS_A * env * p - TS_SEA, x)) : OptionalDouble.empty();
	}

	/** Where the middle of the front is at `time` (the inverse of tau). */
	public static double front(double time) {
		double tt = time - TS_T;
		if (tt < 0.0) {
			return tt * TS_V0;
		}
		double b = 1.0 / TS_V0;
		return (-b + Math.sqrt(b * b + 4.0 * TS_C * tt)) / (2.0 * TS_C);
	}

	/** When the front reaches the player's place and when the water there first reaches their eye (feet at `feetY`): none if the wave never gets that high there. */
	public record AtPlayer(double arrives, OptionalDouble immersed) {}

	public AtPlayer atPlayer(double feetY) {
		double s = dp, u = 0.0;
		double a = arr(s, u);
		double want = feetY + 1.62 - t[1];
		double lo = a, hi = a + TS_FACE / vel(s) + TS_HOLD;
		OptionalDouble top = level(s, u, hi);
		if (top.isEmpty() || top.getAsDouble() < want) {
			return new AtPlayer(a, OptionalDouble.empty());
		}
		for (int i = 0; i < 24; i++) {
			double mid = 0.5 * (lo + hi);
			OptionalDouble l = level(s, u, mid);
			if (l.isPresent() && l.getAsDouble() >= want) {
				hi = mid;
			} else {
				lo = mid;
			}
		}
		return new AtPlayer(a, OptionalDouble.of(hi));
	}

	/** When the water falls past `y` over the target's ground at `s` (it stands there till then), or NaN if it never covers it. */
	public double fallsPast(double s, double y) {
		double top = TS_A * env(s, 0.0) * (1.0 - TS_LOW) - TS_SEA;
		if (top < y) {
			return Double.NaN;
		}
		double lo = 0.0, hi = 1.0;
		for (int i = 0; i < 14; i++) {
			double mid = 0.5 * (lo + hi);
			if (fall(top, mid) > y) {
				lo = mid;
			} else {
				hi = mid;
			}
		}
		return TS_T + tau(dp) + riseT(dp) + TS_HOLD + 0.0016 * (s - dp) + lo * TS_DRAIN;
	}
}
