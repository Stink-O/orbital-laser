package dev.orbital.worldeater;

import static dev.orbital.util.RustMath.fmt;

import dev.orbital.worldeater.WePath.WeEye;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The World Eater's catch (we_land_catch.rs): a player the mouth closes over is carried inside the body and spat out. Pure:
 * the per-tick hook hands the moves to the game (`Plan.HandEnv.carry`).
 */
public final class WeCatch {
	private WeCatch() {}

	public static final double SWALLOW = 1.4, SPIT_T = 1.5, SPIT_OUT = 64.0, SPIT_UP = 30.0;
	public static final double[] THROW = {0.8, 0.35};
	public static final double CLEAR_PAD = 12.0, SPIT_FROM = 14.0, IN_MOUTH = 8.0, DEPTH = 26.0, BREACH_HOLD = 2.0, BREACH_RISE = 2.5, CARRY_V = 64.0;
	private static final double STEP = 3.9;

	public enum CatchKind { BITE, BREACH }

	/** The Rust's `CarryTick`: what a tick of the carry asks of the game (`throwV` is the Rust's `throw`). */
	public static final class CarryTick {
		/** The move (blocks this tick) or null. */
		public float[] carry;
		public float turn;
		public float[] throwV;
		public List<String> cmds = new ArrayList<>();
	}

	static double ease(double x) {
		x = Math.max(0.0, Math.min(1.0, x));
		return x * x * x * (x * (6.0 * x - 15.0) + 10.0);
	}

	/** A breach's track: held on the axis `depth` under its ground, then carried up it to SPIT_FROM over it. */
	public static List<double[]> breachTrack(double[] axis, double depth) {
		int hold = WeUtil.i32(RustMath.round((SWALLOW + BREACH_HOLD) / 0.05));
		int rise = WeUtil.i32(Math.ceil((depth + SPIT_FROM) / BREACH_RISE));
		List<double[]> out = new ArrayList<>();
		for (int k = 0; k < hold; k++) {
			double tau = k * 0.05;
			double sway = ease(tau / 2.0);
			out.add(new double[] {axis[0] + 1.2 * Math.sin(0.9 * tau) * sway, axis[1] - depth, axis[2] + 1.2 * Math.cos(0.7 * tau + 1.3) * sway});
		}
		for (int k = 1; k <= rise; k++) {
			double f = (double) k / rise;
			out.add(new double[] {axis[0], axis[1] - depth + (depth + SPIT_FROM) * f, axis[2]});
		}
		return out;
	}

	/** The command that puts the player on the land's top at (x, z) (world), a block over it. */
	public static String onLand(double x, double z) {
		return "execute positioned " + fmt(x, 2) + " 0 " + fmt(z, 2) + " positioned over motion_blocking_no_leaves run tp @s ~ ~1 ~";
	}

	public static final class Catch {
		public CatchKind kind;
		/** The hole they are spat out of: its middle (world), its ground's height. */
		public double[] axis;
		public double tClose;
		/** Where their feet go a tick at a time from `tClose` (world). */
		public List<double[]> track;
		public double tSpit;
		/** The way they are spat (level, unit). */
		public double[] dir;
		/** Where they were as the jaws shut (world), or null. */
		public double[] start;
		public boolean done;
		public boolean freed;
		/** [t, vx, vy, vz] or null. */
		public double[] thrown;
		public double clear;
		/** The top of the spit's arc (world), or null. */
		public Double top;
		/** A bite's carry out through the mouth: [t, vx, vy, vz] (the let-go time and the throw), or null. */
		public double[] exit;
		/** A bite's carry: the eye it follows, the path it is on and the origin (world); null for none. */
		public WeEye eye;
		public WePath eyePath;
		public double[] eyeOrigin;
		private boolean[] asked = new boolean[2];

		public Catch(CatchKind kind, double[] axis, double tClose, List<double[]> track, double[] dir) {
			this.kind = kind;
			this.axis = axis;
			this.tClose = tClose;
			this.track = track;
			this.tSpit = tClose + 0.05 * track.size();
			this.dir = dir;
			this.clear = SPIT_OUT - 10.0;
		}

		/** When they are let go, thrown. */
		public double tFree() {
			return exit != null ? exit[0] : tSpit + SPIT_T;
		}

		/** Where their feet should be at `t`. */
		public double[] target(double t) {
			if (eye != null) {
				WeEye e = eye.copy();
				if (start != null) {
					e.stand = new double[] {start[0] - eyeOrigin[0], start[1] - eyeOrigin[1], start[2] - eyeOrigin[2]};
				}
				double[] p = e.at(eyePath, Math.min(t, e.tFree));
				return new double[] {eyeOrigin[0] + p[0], eyeOrigin[1] + p[1], eyeOrigin[2] + p[2]};
			}
			if ((t >= tSpit && exit == null) || track.isEmpty()) {
				double u = Math.max(0.0, Math.min(1.0, (t - tSpit) / SPIT_T));
				double out = spitOut() * Math.pow(u, 1.6);
				double tp = Math.max(top != null ? top : axis[1] + SPIT_UP, axis[1] + SPIT_UP);
				double y = axis[1] + SPIT_FROM + (tp - axis[1] - SPIT_FROM) * Math.sin(u * (Math.PI / 2));
				return new double[] {axis[0] + dir[0] * out, y, axis[2] + dir[1] * out};
			}
			double tau = Math.max(t - tClose, 0.0);
			int k = Math.min(WeUtil.i32(tau / 0.05), track.size() - 1);
			double[] h = track.get(k);
			if (tau >= SWALLOW) {
				return h;
			}
			double[] st = start != null ? start : h;
			double a = ease(tau / (0.7 * SWALLOW)), b = ease(tau / SWALLOW);
			return new double[] {st[0] + (h[0] - st[0]) * a, st[1] + (h[1] - st[1]) * b, st[2] + (h[2] - st[2]) * a};
		}

		/** How far out (level) the spit's arc ends: past `clear`. */
		public double spitOut() {
			return Math.max(SPIT_OUT, clear + 8.0);
		}

		/** Where the spit's arc ends (world). */
		public double[] spitEnd() {
			if (eye != null && eye.flight != null) {
				double[] f = eye.flight;
				return new double[] {eyeOrigin[0] + f[7], eyeOrigin[1] + f[8], eyeOrigin[2] + f[9]};
			}
			if (exit != null) {
				return track.isEmpty() ? axis : track.get(track.size() - 1);
			}
			return target(tFree());
		}

		/** Where (level, world) the land along the spit's arc is to be asked: x, z pairs. */
		public List<int[]> arcColumns() {
			List<int[]> v = new ArrayList<>();
			if (eye != null && eye.flight != null) {
				double[] f = eye.flight;
				double[] o = eyeOrigin;
				for (int k = 0; k <= 16; k++) {
					double u = k / 16.0;
					double x = o[0] + f[1] + (f[7] - f[1]) * u, z = o[2] + f[3] + (f[9] - f[3]) * u;
					v.add(new int[] {WeUtil.i32(Math.floor(x)), WeUtil.i32(Math.floor(z))});
				}
				for (int[] d : new int[][] {{4, 0}, {-4, 0}, {0, 4}, {0, -4}, {8, 8}, {-8, -8}, {8, -8}, {-8, 8}}) {
					v.add(new int[] {WeUtil.i32(Math.floor(o[0] + f[7])) + d[0], WeUtil.i32(Math.floor(o[2] + f[9])) + d[1]});
				}
				return v;
			}
			double out = spitOut();
			for (int k = 4; k <= 20; k++) {
				double r = out * k / 20.0;
				for (double o : new double[] {-1.5, 0.0, 1.5}) {
					double x = axis[0] + dir[0] * r - dir[1] * o, z = axis[2] + dir[1] * r + dir[0] * o;
					v.add(new int[] {WeUtil.i32(Math.floor(x)), WeUtil.i32(Math.floor(z))});
				}
			}
			return v;
		}

		/** The land along the arc known (its highest first air): the arc's top lifted to clear it by 6. */
		public void lift(double highest) {
			top = Math.max(highest + 6.0, axis[1] + SPIT_UP);
		}

		/** Whether they are inside the body at `t`. */
		public boolean inside(double t) {
			return !done && t >= tClose && t < tSpit + 0.4;
		}

		/** One tick, `t`, their feet at `feet`; `held`: the game's last answer (false: they broke free). */
		public CarryTick tick(double t, double[] feet, boolean held) {
			CarryTick out = new CarryTick();
			if (done || t < tClose) {
				return out;
			}
			boolean wasAsked = asked[1];
			asked = new boolean[] {false, asked[0]};
			if (start == null) {
				start = feet;
				out.cmds.add("effect give @s[gamemode=!creative,gamemode=!spectator] minecraft:resistance 40 4 true");
			} else if (wasAsked && !held) {
				freed = true;
				done = true;
				return out;
			}
			if (t >= tFree()) {
				double[] v = exit != null ? new double[] {exit[1], exit[2], exit[3]} : new double[] {dir[0] * THROW[0], THROW[1], dir[1] * THROW[0]};
				done = true;
				thrown = new double[] {t, v[0], v[1], v[2]};
				double[] end = spitEnd();
				double off = Math.hypot(feet[0] - axis[0], feet[2] - axis[2]);
				if (off < clear || Math.hypot(feet[0] - end[0], feet[2] - end[2]) > 8.0) {
					out.cmds.add(onLand(end[0], end[2]));
				}
				out.throwV = new float[] {(float) v[0], (float) v[1], (float) v[2]};
				int secs = 15 + WeUtil.i32(Math.ceil(Math.max(feet[1] - axis[1], 0.0) / 10.0));
				out.cmds.add("effect give @s[gamemode=!creative,gamemode=!spectator] minecraft:resistance " + secs + " 4 true");
				return out;
			}
			double[] next = target(t + 0.05);
			double[] want = {next[0] - feet[0], next[1] - feet[1], next[2] - feet[2]};
			double m = 0.0;
			for (double w : want) {
				m = Math.max(m, Math.abs(w));
			}
			double s = m > STEP ? STEP / m : 1.0;
			out.carry = new float[] {(float) (want[0] * s), (float) (want[1] * s), (float) (want[2] * s)};
			asked[0] = true;
			if (inside(t)) {
				double k = ease((t - tClose) / 1.5) * (1.0 - ease((t - tSpit + 0.6) / 0.6));
				out.turn = (float) (0.7 * k);
			}
			return out;
		}
	}
}
