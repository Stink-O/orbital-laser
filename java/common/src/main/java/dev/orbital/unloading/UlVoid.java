package dev.orbital.unloading;

import static dev.orbital.util.RustMath.remEuclid;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The Unloading's void (src/void.rs): a player whose chunk is switched off under them falls with it, and the void catches them.
 * Their fall is slowed to a stop, then they are drawn up out of the hole, carried over the land that is left to the last chunk, and
 * put down on it: wherever they stood, they end up on the last chunk. It happens again if they walk off it onto a chunk that then
 * goes. One standing on far land (seen to go, never taken out: the last chunk is the one aimed at, however far) is taken from it the
 * same way once it has gone from the picture.
 *
 * <p>It carries them as the Tsunami's surge does (the port's carry: `Plan.HandEnv.carry`, the fork's `world.carry-player`): each
 * tick their move in place of their own (the game's collision move, no gravity, no drag), never faster than a few blocks a tick.
 * Only with the terrain on (else nothing goes out from under them) and the KNOCKBACK switch on; a flying player is left alone, and
 * sneak held half a second breaks free, after which they fall as the hole lets them. `UlHand` plays it on the firer.
 */
public final class UlVoid {
	/** The most it carries them a tick: up, and across (the game's own clamp is 4 an axis). */
	static final double UP = 2.4;
	static final double ACROSS = 2.8;
	/** Ticks in a chunk that has gone, falling or down in its hole, before the void has them (some four blocks down). */
	private static final int FALLING = 8;
	/** How long their fall is slowed over, seconds. */
	private static final double CATCH = 0.8;
	/** How high over the higher of where it caught them and the last chunk's top it carries them across. */
	private static final double OVER = 26.0;
	/** How far over the last chunk's top they are let go. */
	static final double DROP = 1.0;
	/** Broken free, how long they must stand on land that is still there before it can have them again (ticks). */
	private static final int REARM = 20;
	/** How far under the last chunk's top someone in a chunk that has gone counts as in the hole, falling or not. */
	private static final double SUNK = 3.0;
	/** The way across barred (land in it higher than they are carried): after this many ticks of getting nowhere it is raised, this much a tick, up to MOST_RAISED over where it began. */
	private static final int BARRED = 4;
	private static final double RAISE = 2.5;
	private static final double MOST_RAISED = 120.0;
	/** The last stretch (blocks from the last chunk's middle) over which they come down onto it, and the rise's last stretch (blocks under the height they cross at) over which they begin to move across. */
	private static final double DESCENT = 48.0;
	private static final double TURN = 12.0;
	/** The most its move changes from one tick to the next, on any axis (blocks a tick): no jerk. */
	static final double SLEW = 0.22;
	/** How fast their view is brought round as they come in (degrees a tick at most). */
	private static final double FACE = 3.0;
	/** It gives up (lets go where they are) this long after it began to carry them, seconds, and this much longer a block of the way. */
	private static final double GIVE_UP = 16.0;
	private static final double GIVE_UP_A_BLOCK = 0.03;

	/** What a tick of the carry does (carry.rs's CarryTick): the move to carry the player by and the turn of their view, the throw to let them go with, the commands to run, the sounds to play (event, volume, pitch). */
	public static final class Tick {
		public float[] carry;
		public float turn;
		public float[] throwV;
		public final List<String> cmds = new ArrayList<>();
		public final List<Object[]> sounds = new ArrayList<>();
	}

	private enum State {
		IDLE, CATCH, LIFT
	}

	private final UlGeo geo;
	private State state = State.IDLE;
	// (caught: falling at `v` blocks a tick as it took them at `t0`)
	private double t0, v;
	// (drawn up to `h` and across to `to`, given up at `by`; `vel` the move it asked for a tick ago and `went` where they were then;
	// `barred` the ticks it has made no headway across; `h0` the height it first meant to cross at)
	private double by, h, h0;
	private final double[] vel = new double[3];
	private final double[] went = new double[2];
	private int barred;
	private double[] to;
	private int fall;
	private double lastY;
	private final boolean[] asked = new boolean[2];
	private boolean free;
	private int steady;
	/** How many times it has taken them, and when it last put them down (for the tests and the log). */
	public int taken;
	public double putDown = Double.NaN;

	private static double ease(double x) {
		x = RustMath.maxMin(x, 0.0, 1.0);
		return x * x * x * (x * (6.0 * x - 15.0) + 10.0);
	}

	public UlVoid(UlGeo geo, double[] feet) {
		this.geo = geo;
		this.lastY = feet[1];
	}

	/** Whether it is over: the world loading back and no one in its hands. */
	public boolean over(double t) {
		return state == State.IDLE && t > geo.until();
	}

	public boolean lifted() {
		return state != State.IDLE;
	}

	/** What to let them go with while carried: a small fall, which keeps the game from putting a creative player back into flight as the carry stops. */
	public float[] setDown() {
		return lifted() ? new float[] {0.0f, -0.08f, 0.0f} : null;
	}

	/**
	 * One tick, the strike `t` seconds in, the player's feet at `feet`; `held`: the game's last answer (false: they broke free);
	 * `flying`: whether the game has them flying; `yaw` their view's, and `turn` whether it may be turned (`/orbital carryview`): as
	 * they come in over the last chunk it is brought round to look out from it, over what is left, the way they came.
	 */
	public Tick tick(double t, double[] feet, boolean held, boolean flying, double yaw, boolean turn) {
		Tick out = new Tick();
		boolean was = asked[1];
		asked[1] = asked[0];
		asked[0] = false;
		double dy = feet[1] - lastY;
		lastY = feet[1];
		if (lifted() && was && !held) {
			// (broken free: sneak held; let go at once)
			state = State.IDLE;
			free = true;
			fall = 0;
			steady = 0;
			return out;
		}
		if (state == State.IDLE) {
			// (in a chunk that has gone and falling, or already down in the hole it left; or on far land that has gone from the
			// picture, which is still under them)
			boolean far = geo.farGone(feet[0], feet[2], t);
			boolean gone = geo.gone(feet[0], feet[2], t) || far;
			boolean falling = !flying && gone && (far || dy < -0.25 || feet[1] < geo.top() - SUNK);
			fall = falling ? fall + 1 : 0;
			// (one who broke free is left alone until they stand on land that is still there)
			steady = gone || flying ? 0 : steady + 1;
			if (free && steady >= REARM) {
				free = false;
			}
			if (fall < FALLING || free || t >= geo.until()) {
				return out;
			}
			state = State.CATCH;
			t0 = t;
			v = RustMath.maxMin(dy, -UP, 0.0);
			taken++;
			fall = 0;
			// (a soft landing wherever it lets them go; the creative and spectators need none)
			out.cmds.add("effect give @s[gamemode=!creative,gamemode=!spectator] minecraft:resistance 30 4 true");
			out.sounds.add(new Object[] {"orbitallaser:unloading.caught", 0.9f, 1.0f});
		}
		double[] want;
		if (state == State.CATCH) {
			double tau = t - t0;
			if (tau >= CATCH) {
				to = geo.putDown(feet[0], feet[2]);
				h = Math.max(feet[1], to[1] + DROP) + OVER;
				h0 = h;
				by = t + GIVE_UP + GIVE_UP_A_BLOCK * Math.hypot(to[0] - feet[0], to[2] - feet[2]);
				vel[0] = 0.0;
				vel[1] = 0.0;
				vel[2] = 0.0;
				went[0] = feet[0];
				went[1] = feet[2];
				barred = 0;
				state = State.LIFT;
				want = new double[] {0.0, 0.0, 0.0};
			} else {
				want = new double[] {0.0, v * (1.0 - ease(tau / CATCH)), 0.0};
			}
		} else {
			double lx = to[0], lz = to[2], ty = to[1] + DROP;
			double dx = lx - feet[0], dz = lz - feet[2];
			double rem = Math.hypot(dx, dz);
			if ((rem < 0.7 && feet[1] - ty < 1.2) || t > by) {
				// (put down over the last chunk; or it could not get them there: let go where they are)
				out.throwV = new float[] {0.0f, -0.08f, 0.0f};
				state = State.IDLE;
				putDown = t;
				steady = 0;
				return out;
			}
			// (barred: it asked for a move across and they made less than a third of it; the height they cross at is raised until the
			// way is clear)
			double askedH = Math.hypot(vel[0], vel[2]);
			double made = Math.hypot(feet[0] - went[0], feet[2] - went[1]);
			barred = askedH > 0.5 && made < 0.33 * askedH ? barred + 1 : 0;
			if (barred >= BARRED && h < h0 + MOST_RAISED) {
				h += RAISE;
			}
			// the height to be at for where they are: the crossing height, coming down over the last stretch
			double level = ty + (h - ty) * ease(rem / DESCENT);
			double up = RustMath.maxMin((level - feet[1]) * 0.1, -UP, UP);
			// across: none until near the crossing height (so the hole's side is cleared first), then easing in, and easing out onto
			// the last chunk
			double go = rem > DESCENT ? ease(1.0 - (h - feet[1] - 1.0) / TURN) : 1.0;
			double across = Math.min(Math.min(rem * 0.075 + 0.1, ACROSS), rem) * go;
			double k = rem > 1e-6 ? across / rem : 0.0;
			// (its move eased from the last: never a jerk)
			double[] w = {dx * k, up, dz * k};
			for (int a = 0; a < 3; a++) {
				vel[a] += RustMath.maxMin(w[a] - vel[a], -SLEW, SLEW);
			}
			went[0] = feet[0];
			went[1] = feet[2];
			if (turn && go > 0.5 && rem > 0.05) {
				// (yaw 0 looks along +z, 90 along -x; out from the last chunk is back along the way they come)
				double wantYaw = Math.toDegrees(Math.atan2(dx, -dz));
				double diff = remEuclid(wantYaw - yaw + 540.0, 360.0) - 180.0;
				out.turn = (float) RustMath.maxMin(diff * 0.07, -FACE, FACE);
			}
			want = vel.clone();
		}
		out.carry = new float[] {(float) want[0], (float) want[1], (float) want[2]};
		asked[0] = true;
		return out;
	}

}
