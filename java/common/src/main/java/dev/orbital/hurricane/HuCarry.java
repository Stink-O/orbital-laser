package dev.orbital.hurricane;

import static dev.orbital.hurricane.HuGeo.HU_FLING;
import static dev.orbital.hurricane.HuGeo.HU_R_EYE;

import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The Hurricane's carry (carry.rs): a player the wind reaches is picked up and carried round the storm with the debris, round and
 * round the eyewall, then thrown out as it flings everything.
 *
 * The Rust carries them through the fork's `world.carry-player`: each tick their move in place of their own (the game's collision
 * move, no gravity, no drag, their fall distance kept at nothing, out of creative flight and any glide). Here each tick's move is
 * sent to their client through `CarryLink` (and made there in their own travel by `client/CarryClient`); `HuCarrier`
 * plays this on the server. Their path: as the wind's front reaches where they stand (none in the calm eye, none past CARRY_R),
 * lifted off the land, eased into the spin and drawn in towards ORBIT_R round the middle, ORBIT_H over its ground, turning with the
 * wind, buffeted by slow gusts, never drawn into the eye; at the fling (HU_FLING) swept out, faster and faster, round with the wind,
 * out and up, and over THROW seconds into the throw (THROW_V: out, round with the wind, up), then let go with it: the game's own
 * physics from there, falling where it throws them. A player who may not fly is given a few seconds of Resistance V as they are
 * thrown. Their view turns a little with them round the storm and sways with the gusts (CARRY_TURN of the turn round it).
 *
 * Only a deliberate break-free lets go (sneak held half a second): the carry lets go at once (a gust's whoosh) and puts a creative
 * player back into flight. Free, they are left alone while they fly; once they stop flying for REARM ticks, still in the wind's
 * reach while it blows, it picks them up again, eased in afresh, as often as they break free.
 */
public final class HuCarry {
	/** How far out the wind picks the player up, and the orbit it carries them on (out from the middle, up over its ground). */
	public static final double CARRY_R = 175.0;
	public static final double ORBIT_R = 108.0;
	public static final double ORBIT_H = 50.0;
	/** From the fling, how long they are swept out before they are let go, and the throw they are let go with (blocks a tick: out, round with the wind, up). */
	public static final double THROW = 1.4;
	public static final double[] THROW_V = {2.1, 2.2, 0.95};
	/** How much of their turn round the storm their view turns with them, the most it turns a tick (degrees), and how far the gusts sway it (degrees). */
	public static final double CARRY_TURN = 0.55;
	private static final double TURN_MAX = 1.5;
	private static final double SWAY = 2.5;
	/** The most it carries them a tick on any axis (the game's own clamp is 4). */
	private static final double STEP = 3.5;
	/** Broken free, how long they must be out of flight before the wind can have them again (ticks). */
	private static final int REARM = 20;

	/** A sound the carry plays: event, volume, pitch. */
	public record Sound(String event, float volume, float pitch) {}

	/** What a tick of the carry does (carry.rs's `CarryTick`). */
	public static final class Tick {
		public float[] carry;
		public float turn;
		public float[] throwV;
		public final List<String> cmds = new ArrayList<>();
		public final List<Sound> sounds = new ArrayList<>();
	}

	private static final class Lift {
		double t0, r0, y0, a;
	}

	/** The storm's middle on its ground. */
	private final double[] c;
	private Lift lift;
	private boolean done;
	private double nextWhoosh;
	private int n;
	/** Where the last tick sent them (for the tests). */
	public double[] target;
	private boolean free;
	private int grounded;
	/** Whether a carry was asked for one and two ticks ago (the game's answer is about the one asked two ticks ago). */
	private boolean[] asked = new boolean[2];
	/** The sway of their view last tick (degrees). */
	private double sway;
	/** When they broke free, and when and with what they were thrown (for the tests). */
	public double freedAt = Double.NaN;
	public double thrownAt = Double.NaN;
	public double[] thrown;

	public HuCarry(double[] c) {
		this.c = c;
	}

	private static double ease(double a, double b, double t) {
		double x = RustMath.clamp((t - a) / (b - a), 0.0, 1.0);
		return x * x * x * (x * (6.0 * x - 15.0) + 10.0);
	}

	/** A step from 0 to 1 with no kick at its start (a critically damped approach, `k` seconds its time constant). */
	private static double approach(double tau, double k) {
		double x = Math.max(tau, 0.0) / k;
		return 1.0 - (1.0 + x) * StrictMath.exp(-x);
	}

	/** Whether it is over (the player thrown, or never picked up and the wind dropping). */
	public boolean over(double t) {
		return done || (lift == null && t > HU_FLING - 4.0);
	}

	/** How hard the wind has them at `t` (0 still, 1 in its full spin): eased in as they are picked up. */
	private static double grip(Lift l, double t) {
		return ease(0.0, 2.5, Math.max(t - l.t0, 0.0));
	}

	/** How far out from the middle they are carried at `t`. */
	private static double radius(Lift l, double t) {
		double tau = Math.max(t - l.t0, 0.0);
		double buffet = (1.6 * StrictMath.sin(2.3 * tau + 0.7) + 0.8 * StrictMath.sin(4.1 * tau + 2.0)) * ease(0.0, 2.5, tau);
		return l.r0 + (ORBIT_R - l.r0) * approach(tau, 3.0) + buffet;
	}

	/** Where their feet should be at `t` (once they are picked up), at angle `a` round the middle. */
	private double[] at(double t, double a) {
		Lift l = lift;
		if (l == null) {
			return null;
		}
		double tau = Math.max(t - l.t0, 0.0);
		double r = radius(l, t);
		double rise = approach(tau, 1.8);
		double gust = (5.0 * StrictMath.sin(0.7 * tau) + 1.5 * StrictMath.sin(1.9 * tau) + 0.6 * StrictMath.sin(3.1 * tau + 1.0)) * ease(0.0, 2.5, tau);
		double peak = c[1] + ORBIT_H + gust;
		double y = l.y0 + (peak - l.y0) * rise;
		return new double[] {c[0] + r * StrictMath.cos(a), y, c[2] + r * StrictMath.sin(a)};
	}

	/** The throw at angle `a` round the middle (blocks a tick): out, round with the wind (the way the angle falls), up. */
	private static double[] throwAt(double a) {
		double cs = StrictMath.cos(a), sn = StrictMath.sin(a);
		double o = THROW_V[0], w = THROW_V[1], u = THROW_V[2];
		return new double[] {o * cs + w * sn, u, o * sn - w * cs};
	}

	/**
	 * One tick, the strike `t` seconds in, the player's feet at `feet`; `held`: the game's last answer (about the carry asked two
	 * ticks ago; false: they broke free); `flying`: whether the game has them flying; `turn`: whether their view turns with them.
	 */
	public Tick tick(double t, double[] feet, boolean held, boolean flying, boolean turn) {
		Tick out = new Tick();
		if (done) {
			return out;
		}
		boolean askedBefore = asked[1];
		asked = new boolean[] {false, asked[0]};
		// (free: left alone while they fly; out of flight a second running (landed, or stopped flying in mid-air), the wind may have
		// them again: picked up afresh below if it still blows where they are)
		if (free) {
			grounded = flying ? 0 : grounded + 1;
			if (grounded < REARM) {
				return out;
			}
			free = false;
			lift = null;
			asked = new boolean[2];
		}
		if (lift == null) {
			double dx = feet[0] - c[0], dz = feet[2] - c[2];
			double d = StrictMath.hypot(dx, dz);
			double f = HuGeo.frontT(d);
			boolean reached = !Double.isNaN(f) && t >= f;
			if (t < HU_FLING - 4.0 && reached && d > HU_R_EYE + 4.0 && d <= CARRY_R) {
				Lift l = new Lift();
				l.t0 = t;
				l.r0 = d;
				l.y0 = feet[1];
				l.a = StrictMath.atan2(dz, dx);
				lift = l;
				nextWhoosh = t + 0.4;
				sway = 0.0;
			} else {
				return out;
			}
		} else if (askedBefore && !held) {
			// (broken free: sneak held; let go at once, the gust heard)
			free = true;
			freedAt = t;
			grounded = 0;
			out.sounds.add(new Sound("orbitallaser:hurricane.whoosh2", 0.9f, 0.75f));
			out.sounds.add(new Sound("orbitallaser:hurricane.whoosh4", 0.7f, 1.1f));
			return out;
		}
		Lift l = lift;
		// (thrown: let go with the throw, no carry asked, the game's physics from here; spared the landing's worst)
		if (t >= HU_FLING + THROW) {
			double[] v = throwAt(l.a);
			done = true;
			thrownAt = t;
			thrown = v;
			out.throwV = new float[] {(float) v[0], (float) v[1], (float) v[2]};
			out.cmds.add("effect give @s[gamemode=!creative,gamemode=!spectator] minecraft:resistance 12 4 true");
			out.sounds.add(new Sound("orbitallaser:hurricane.whoosh1", 1.0f, 0.7f));
			out.sounds.add(new Sound("orbitallaser:hurricane.whoosh3", 0.8f, 0.95f));
			return out;
		}
		// (turned on round the middle with the wind where they are, a little behind it, eased in as they are picked up)
		double r = radius(l, t);
		double tau = Math.max(t - l.t0, 0.0);
		double da = 0.8 * -1.0 * HuGeo.omega(r) * HuGeo.spin(t) * 0.05 * ease(0.0, 2.5, tau);
		l.a += da;
		double a = l.a;
		double grip = grip(l, t);
		double[] next = at(t + 0.05, a);
		if (next == null) {
			return out;
		}
		target = next;
		double[] want = {next[0] - feet[0], next[1] - feet[1], next[2] - feet[2]};
		// (swept out from the fling: more and more of the throw in place of the orbit, so they leave with it)
		double k = ease(HU_FLING, HU_FLING + THROW, t + 0.05);
		if (k > 0.0) {
			double[] v = throwAt(a);
			for (int i = 0; i < 3; i++) {
				want[i] = want[i] * (1.0 - k) + v[i] * k;
			}
		}
		double m = 0.0;
		for (double w : want) {
			m = Math.max(m, Math.abs(w));
		}
		double s = m > STEP ? STEP / m : 1.0;
		out.carry = new float[] {(float) (want[0] * s), (float) (want[1] * s), (float) (want[2] * s)};
		asked[0] = true;
		// (their view: turned with a share of their turn round the storm (yaw grows as the angle round it does), and swayed by the
		// gusts, both as hard as the wind has them)
		if (turn) {
			double swayNow = SWAY * (StrictMath.sin(0.8 * tau) + 0.45 * StrictMath.sin(1.9 * tau + 1.0)) * grip;
			double w = CARRY_TURN * Math.toDegrees(da) + (swayNow - sway);
			sway = swayNow;
			out.turn = (float) RustMath.clamp(w, -TURN_MAX, TURN_MAX);
		}
		// (the debris rushing past them)
		if (t >= nextWhoosh && t < HU_FLING + THROW) {
			n++;
			int nn = n;
			java.util.function.IntToDoubleFunction h = kk -> HuUtil.hash01(nn * 7 ^ kk);
			int pick = (int) (Integer.toUnsignedLong(RustMath.u32(h.applyAsDouble(1) * 4.0)) % 4);
			out.sounds.add(new Sound("orbitallaser:hurricane.whoosh" + (1 + pick), 0.35f + 0.2f * (float) h.applyAsDouble(2), 0.88f + 0.24f * (float) h.applyAsDouble(3)));
			nextWhoosh = t + 1.1 + 1.2 * h.applyAsDouble(4);
		}
		return out;
	}
}
