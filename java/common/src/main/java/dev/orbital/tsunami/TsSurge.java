package dev.orbital.tsunami;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import dev.orbital.util.RustMath;

/**
 * The Tsunami's surge (surge.rs): once the water has the player (its surface over their head), it carries them. Not a snap:
 * eased in, thrown along with the flow, tumbled and buffeted in the deep of it, drawn up as it holds; at SURF seconds they break
 * the surface, and from there they ride it down as it falls, the backwash bringing them back to about where it found them, their
 * view turned to look the way the water is going; and put down there just over where they stood.
 *
 * The Rust carries them through the fork's `world.carry-player` (each tick their move in place of their own). Here each tick's
 * move is sent to their client (`Net.Carry`), which makes it and keeps the game's own movement from adding to it; `TsCarrier`
 * plays this on the server. A deliberate break-free (sneak held half a second) lets go at once; they are left alone while they
 * fly, and once they stop flying for REARM ticks while the water still has the place they are at, it takes them again. Put down
 * by the water they are let go with a small throw (`setDown`).
 *
 * The water is the strike's closed-form model (`TsGeo`), so this needs nothing from the world: its depth over them is `level`
 * less their height.
 */
public final class TsSurge {
	/** The most it carries them a tick on any axis (the game's own clamp is 4). */
	static final double STEP = 3.2;
	/** Broken free, how long they must be out of flight before the water can have them again (ticks). */
	static final int REARM = 20;
	/** How deep the water must be over their feet for it to take them. */
	static final double TAKE = 2.5;
	/** When their head breaks the surface, seconds after it took them, and how far under the surface their feet ride from then on. */
	public static final double SURF = 6.5;
	static final double RIDE = 1.1;
	/** The most of its move across they keep as it sets them down (blocks a tick). */
	static final double RELEASE = 0.3;
	/** How far over where it took them it puts them down. */
	static final double SET = 2.0;
	/** How fast their view turns to look the way the water goes (degrees a tick at most). */
	static final double FACE = 2.2;

	/** What a tick of the carry does: the move to carry the player by (blocks, this tick) and the turn of their view (degrees of yaw), the throw to let them go with (blocks a tick), the commands to run. */
	public static final class Tick {
		public float[] carry;
		public float turn;
		public float[] throwV;
		public final List<String> cmds = new ArrayList<>();
	}

	private static final class Lift {
		double t0, y0;
		double[] home;
		double ph;
		boolean flew;
	}

	private final TsGeo geo;
	private Lift lift;
	private boolean done, free;
	private int grounded;
	private boolean[] asked = new boolean[2];
	private double sway;
	private int n;
	/** Where their feet were a tick ago and the rise or fall it asked for then; the ticks the land has held them up. */
	private double lastY, lastDy;
	private int heldUp;
	/** The move across it asked for last. */
	private final double[] drift = new double[2];
	public double freedAt = Double.NaN;
	/** When it let them go. */
	public double leftAt = Double.NaN;

	public TsSurge(TsGeo geo) {
		this.geo = geo;
	}

	private static double ease(double a, double b, double t) {
		double x = RustMath.maxMin((t - a) / (b - a), 0.0, 1.0);
		return x * x * x * (x * (6.0 * x - 15.0) + 10.0);
	}

	/** Whether it is over: the water gone from them, or the strike's end near. */
	public boolean over(double t) {
		return done || t > (double) TsGeo.TS_LEN - 0.2;
	}

	public boolean lifted() {
		return lift != null && !done && !free;
	}

	/** What to let them go with (`Net.Push` while carried, blocks a tick): a little of its drift, falling. None for one who was flying when it took them. */
	public float[] setDown() {
		if (lift == null || lift.flew || free) {
			return null;
		}
		double x = drift[0] * 0.35, z = drift[1] * 0.35;
		double k = Math.min(RELEASE / Math.max(Math.hypot(x, z), 1e-6), 1.0);
		return new float[] {(float) (x * k), -0.08f, (float) (z * k)};
	}

	/** The water over a point at `t`: its surface less the height given (`y`), none where there is none. */
	private OptionalDouble depth(double x, double y, double z, double t) {
		OptionalDouble l = geo.level(geo.sOf(x, z), geo.uOf(x, z), t);
		return l.isPresent() ? OptionalDouble.of(l.getAsDouble() - (y - geo.t[1])) : OptionalDouble.empty();
	}

	/** The flow's velocity at (x, z) at `t`, blocks a second, along the wave's way (the pass's ts_flow). */
	private double[] flow(double x, double z, double t) {
		double s = geo.sOf(x, z), u = geo.uOf(x, z);
		double tau = t - geo.arr(s, u);
		double v = TsGeo.vel(s);
		double tr = TsGeo.riseT(s);
		double rise = 0.25 * v * (1.0 - 0.8 * ease(tr, tr + TsGeo.TS_HOLD, tau));
		double xd = geo.drained(t, s);
		double drain = ease(0.0, 0.5, xd);
		double along = rise * (1.0 - drain) - 24.0 * drain * (1.0 - ease(0.8, 1.0, xd));
		return new double[] {geo.m[0] * along, geo.m[1] * along};
	}

	/**
	 * One tick, the strike `t` seconds in, the player's feet at `feet`, their yaw; `held`: whether they are not breaking free (the
	 * sneak counted for half a second); `flying`: whether the game has them flying; `turn`: whether their view turns and sways with them.
	 */
	public Tick tick(double t, double[] feet, double yaw, boolean held, boolean flying, boolean turn) {
		Tick out = new Tick();
		if (done) {
			return out;
		}
		boolean askedBefore = asked[1];
		asked = new boolean[] {false, asked[0]};
		OptionalDouble depth = depth(feet[0], feet[1], feet[2], t);
		if (free) {
			grounded = flying ? 0 : grounded + 1;
			if (grounded < REARM || depth.isEmpty() || depth.getAsDouble() < TAKE) {
				return out;
			}
			free = false;
			lift = null;
			asked = new boolean[2];
		}
		if (lift == null) {
			// (taken: the water over their head and rising or holding, not a thin film)
			double s = geo.sOf(feet[0], feet[2]), u = geo.uOf(feet[0], feet[2]);
			double tau = t - geo.arr(s, u);
			if (depth.isPresent() && depth.getAsDouble() >= TAKE && tau < TsGeo.riseT(s) + TsGeo.TS_HOLD + 2.0) {
				Lift l = new Lift();
				l.t0 = t;
				l.y0 = feet[1];
				l.home = new double[] {feet[0], feet[2]};
				l.ph = (double) n;
				l.flew = flying;
				lift = l;
				// (a soft landing wherever it sets them down; the creative and spectators need none)
				out.cmds.add("effect give @s[gamemode=!creative,gamemode=!spectator] minecraft:resistance 28 4 true");
				out.cmds.add("effect give @s[gamemode=!creative,gamemode=!spectator] minecraft:slow_falling 26 0 true");
			} else {
				return out;
			}
		} else if (askedBefore && !held) {
			// (broken free: sneak held; let go at once)
			free = true;
			freedAt = t;
			grounded = 0;
			return out;
		}
		Lift l = lift;
		double tau = Math.max(t - l.t0, 0.0);
		// (put down: the water gone from under them as it drains)
		double d = depth.isPresent() ? depth.getAsDouble() : 0.0;
		double s = geo.sOf(feet[0], feet[2]);
		boolean draining = geo.drained(t, s) > 0.0;
		boolean late = geo.drained(t, s) > 0.85;
		// (they ride down with the surface until the land stops them going any lower)
		if (lastDy < -0.08 && feet[1] - lastY > lastDy * 0.4) {
			heldUp++;
		} else {
			heldUp = 0;
		}
		double down = l.y0 + SET;
		if (((draining && (heldUp >= 4 || (feet[1] <= down + 0.2 && feet[1] + d - RIDE < down))) || depth.isEmpty() || late) && tau > SURF + 1.0) {
			out.throwV = setDown();
			done = true;
			leftAt = t;
			return out;
		}
		double k = ease(0.0, 1.6, tau);
		// where they should be a tick on: borne along with the flow, and up: most of the way drawn up in the deep, then hauled the
		// rest; from SURF they stay with the surface
		double[] v = flow(feet[0], feet[2], t);
		double up = ease(SURF - 0.6, SURF + 0.4, tau);
		double[] buffet = {(1.7 * StrictMath.sin(2.3 * tau + l.ph) + 0.8 * StrictMath.sin(4.1 * tau + 2.0)) * 0.4,
				(1.5 * StrictMath.sin(1.9 * tau + 1.0 + l.ph) + 0.7 * StrictMath.sin(3.7 * tau)) * 0.4};
		double nx = -geo.m[1], nz = geo.m[0];
		double shake = 1.0 - 0.8 * up;
		// (from the surface on, the backwash brings them home)
		double back = ease(SURF - 0.5, SURF + 3.5, tau);
		double[] home = {RustMath.maxMin((l.home[0] - feet[0]) * 0.06, -1.2, 1.2), RustMath.maxMin((l.home[1] - feet[2]) * 0.06, -1.2, 1.2)};
		double[] wantH = {
			(v[0] * 0.05 * k + nx * buffet[0] * 0.05 * 6.0 * k * shake) * (1.0 - back) + home[0] * back,
			(v[1] * 0.05 * k + nz * buffet[0] * 0.05 * 6.0 * k * shake) * (1.0 - back) + home[1] * back};
		// (where the surface will be a tick on: following it, not chasing it)
		OptionalDouble d1o = depth(feet[0], feet[1], feet[2], t + 0.05);
		double d1 = d1o.isPresent() ? d1o.getAsDouble() : d;
		double surf = feet[1] + d1 - RIDE;
		double frac = 0.42 * ease(0.6, SURF - 1.3, tau) + 0.58 * ease(SURF - 1.75, SURF - 0.05, tau);
		double bob = 0.25 * StrictMath.sin(1.3 * tau) * up;
		double yT = l.y0 + Math.max(surf - l.y0, 0.0) * frac + bob;
		double dy = tau >= SURF ? Math.max(Math.min(yT, surf + 0.6), down) - feet[1] : (yT - feet[1]) * 0.5;
		dy = RustMath.maxMin(dy, -2.6, STEP) + buffet[1] * 0.05 * shake;
		double[] want = {wantH[0], dy, wantH[1]};
		double m = 0.0;
		for (double w : want) {
			m = Math.max(m, Math.abs(w));
		}
		if (m > STEP) {
			double sc = STEP / m;
			for (int i = 0; i < 3; i++) {
				want[i] *= sc;
			}
		}
		out.carry = new float[] {(float) want[0], (float) want[1], (float) want[2]};
		asked[0] = true;
		lastY = feet[1];
		lastDy = want[1];
		drift[0] = want[0];
		drift[1] = want[2];
		// (their view: tumbled a little by the flow, gusting; up, turned to look the way the water is going)
		if (turn) {
			double swayNow = 3.2 * (StrictMath.sin(0.9 * tau + l.ph) + 0.5 * StrictMath.sin(2.1 * tau + 1.0)) * k * shake;
			double w = swayNow - sway;
			sway = swayNow;
			if (tau > SURF - 0.3) {
				// (yaw 0 looks along +z, 90 along -x; the way the water goes is back along m)
				double wantYaw = Math.toDegrees(StrictMath.atan2(geo.m[0], -geo.m[1]));
				double diff = RustMath.remEuclid(wantYaw - yaw + 540.0, 360.0) - 180.0;
				w += RustMath.maxMin(diff * 0.06, -FACE, FACE);
				out.turn = (float) RustMath.maxMin(w, -3.2, 3.2);
			} else {
				out.turn = (float) RustMath.maxMin(w, -1.6, 1.6);
			}
		}
		n++;
		return out;
	}
}
