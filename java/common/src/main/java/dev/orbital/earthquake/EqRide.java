package dev.orbital.earthquake;

import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The Earthquake's walk (eq_ride.rs): a player on a moving plate walks, jumps and collides on it while it moves. The plates are only
 * drawn moved (the world warp); their real blocks stay where they were until the swap at EQ_REST. So the player stays where the land
 * really is and only the picture moves: each frame the camera is drawn from the displacement of the plate under their real feet
 * (`frame`, on the client: the server sends it the walk's state each tick, `view`), and the warp keeps that plate from rocking. Before
 * the land at rest goes in under them they are handed over: put where they are seen (`shift`) and held there with their plate (the
 * carry) until the real land is swapped in. The ticks run on the server (EqHand); `frame` on the client (EqClient).
 */
public final class EqRide {
	private static final double STEP = 3.5;
	private static final double LEAD = 0.1;
	private static final double TELEPORT = 6.0;
	public static final double EASE = 0.25;
	private static final double LOOK = 0.15;
	private static final double HAND = 0.15;
	private static final double REACH = 2.0;
	private static final double SLACK = 0.5;
	private static final double SKIM = 3.0;
	private static final double CLOSE = 0.35;
	private static final double CLOSE_MIN = 1.5;
	private static final double FALL = 40.0;
	private static final double TICK = 0.05;
	/** The strike's length (lasers.rs's EARTHQUAKE.length). */
	private static final double LENGTH = 50.0;

	/** What the client's frame needs of the walk (sent each tick). */
	public record View(int cur, int prev, double since, double[] gap, double gapSince, double gapDur, boolean fly, double[] held0,
			double[] held1, double heldT, boolean walking) {
		public static final View NONE = new View(-1, -1, Double.NEGATIVE_INFINITY, new double[3], Double.NEGATIVE_INFINITY, EASE, false,
				new double[3], new double[3], Double.NEGATIVE_INFINITY, false);
	}

	/** What a frame gives the game: the view's offset and the warp's params 13 and 14. */
	public record Frame(double[] offset, float p13, float p14) {}

	/** One tick's asks: a carry (null none), the throw to let go with (null none), commands, and the shift at the hand-over. */
	public static final class Tick {
		public float[] carry;
		public float[] throwWith;
		public final List<String> cmds = new ArrayList<>();
		public double[] shift;
	}

	private final EqPlates pl;
	private int cur = -1, prev = -1;
	private double since = Double.NEGATIVE_INFINITY;
	private double[] gap = new double[3];
	private double gapSince = Double.NEGATIVE_INFINITY, gapDur = EASE;
	private boolean fly;
	private double[][] held = new double[2][3];
	private double heldT = Double.NEGATIVE_INFINITY;
	private double[] anchor;
	private double[] last;
	private boolean resisted, flew, free, done;
	private final boolean[] asked = new boolean[2];
	private double[] expect;
	public double handedAt = Double.NaN, freedAt = Double.NaN, leftAt = Double.NaN;

	public EqRide(EqPlates pl) {
		this.pl = pl;
	}

	public boolean over(double t) {
		return done || t > LENGTH - 0.2;
	}

	public boolean carried() {
		return anchor != null && !free && !done;
	}

	public int plate() {
		return cur;
	}

	/** What to let them go with while carried (blocks a tick): a little down; null for one who was flying when handed over. */
	public float[] setDown() {
		return !flew && carried() ? new float[] {0.0f, -0.08f, 0.0f} : null;
	}

	/** The walk's state for the client's frame. */
	public View view() {
		return new View(cur, prev, since, gap.clone(), gapSince, gapDur, fly, held[0].clone(), held[1].clone(), heldT, !done && anchor == null);
	}

	private static double[] drawn(EqPlates pl, int i, double t) {
		if (i < 0) {
			return new double[3];
		}
		float[] d = pl.drawn(i, (float) t);
		return new double[] {d[0], d[1], d[2]};
	}

	private static double[] walkOffset(EqPlates pl, View v, double t) {
		if (v.fly()) {
			double k = RustMath.clamp((t - v.heldT()) / TICK, 0.0, 1.0);
			double[] a = v.held0(), b = v.held1();
			return new double[] {a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k};
		}
		double[] d = drawn(pl, v.cur(), t);
		double k = 1.0 - RustMath.smooth01((t - v.gapSince()) / v.gapDur());
		return new double[] {d[0] + v.gap()[0] * k, d[1] + v.gap()[1] * k, d[2] + v.gap()[2] * k};
	}

	private double[] walkOffset(double t) {
		return walkOffset(pl, new View(cur, prev, since, gap, gapSince, gapDur, fly, held[0], held[1], heldT, true), t);
	}

	/** One frame, the strike `t` seconds in (`frame`): the view's offset and the warp's params 13 and 14. */
	public static Frame frame(EqPlates pl, View v, double t, boolean warp) {
		float s = (float) RustMath.smooth01((t - v.since()) / EASE);
		float p13 = EqPlates.rigidParam(v.cur(), s);
		float p14 = EqPlates.rigidParam(v.prev(), 1.0f - s);
		boolean walking = warp && v.walking();
		return new Frame(walking ? walkOffset(pl, v, t) : new double[3], p13, p14);
	}

	private void flyTick(double t, double[] feet, double[] from, double fell) {
		double[] d0 = drawn(pl, cur, t), d1 = drawn(pl, cur, t + TICK);
		double g = EqGround.height(feet[0], feet[2]);
		double room = Double.isNaN(g) ? 0.0 : SLACK * Math.max(feet[1] - g - SKIM, 0.0);
		double[] to = from.clone();
		for (int k = 0; k < 3; k++) {
			double need = RustMath.clamp(from[k], d1[k] - room, d1[k] + room) - from[k];
			double step = Math.min(Math.abs(d1[k] - d0[k]) + SLACK * fell + Math.max(Math.abs(need) * CLOSE, CLOSE_MIN), Math.abs(need));
			to[k] = from[k] + Math.signum(need) * step;
		}
		held = new double[][] {from, to};
		heldT = t;
	}

	/** When a chunk's edit at rest is due (NaN: none). */
	public interface Due {
		float at(int cx, int cz);
	}

	/** One tick (`tick`): `held` the game's last answer about the carry asked before; `swapped` the real land is in at rest. */
	public Tick tick(double t, double[] feet, boolean heldNow, boolean flying, boolean swapped, Due due) {
		Tick out = new Tick();
		if (done) {
			return out;
		}
		boolean askedThen = asked[1];
		asked[1] = asked[0];
		asked[0] = false;
		double moved = last == null ? 0.0 : Math.hypot(feet[0] - last[0], feet[2] - last[2]);
		double fell = last == null ? 0.0 : Math.abs(feet[1] - last[1]);
		last = feet.clone();
		if (free) {
			return out;
		}
		if (anchor == null) {
			int hx = ((int) Math.floor(feet[0])) >> 4, hz = ((int) Math.floor(feet[2])) >> 4;
			float dHere = due.at(hx, hz);
			boolean atRest = pl.rest && !Float.isNaN(dHere) && (double) dHere <= t;
			int under = atRest ? -1 : pl.column((int) Math.floor(feet[0]), (int) Math.floor(feet[2]));
			double[] v = walkOffset(t);
			if (under != cur) {
				double[] d = drawn(pl, under, t);
				prev = cur;
				cur = under;
				since = t;
				if (!fly) {
					gap = new double[] {v[0] - d[0], v[1] - d[1], v[2] - d[2]};
					gapSince = t;
					gapDur = EASE;
				}
			}
			if (flying != fly) {
				fly = flying;
				if (!flying) {
					double[] d = drawn(pl, cur, t);
					gap = new double[] {v[0] - d[0], v[1] - d[1], v[2] - d[2]};
					double far = Math.max(Math.abs(gap[0]), Math.max(Math.abs(gap[1]), Math.abs(gap[2])));
					gapSince = t;
					gapDur = Math.max(EASE, far / FALL);
				}
			}
			if (fly) {
				flyTick(t, feet, v, fell);
			}
			if (!resisted && cur >= 0 && t + LEAD >= EqPlates.EQ_HEAVE) {
				resisted = true;
				int secs = (int) Math.max(Math.ceil(LENGTH - t), 1.0);
				out.cmds.add("effect give @s[gamemode=!creative,gamemode=!spectator] minecraft:resistance " + secs + " 4 true");
			}
			boolean nonzero = v[0] != 0.0 || v[1] != 0.0 || v[2] != 0.0;
			if (!pl.rest) {
				boolean lifted = fly && nonzero && t + TICK >= EqPlates.EQ_BACK_END;
				if (lifted) {
					out.shift = v;
					handedAt = t;
				}
				if (lifted || t >= EqPlates.EQ_BACK_END) {
					done = true;
					leftAt = t;
				}
				return out;
			}
			if (t >= EqPlates.EQ_REST && swapped) {
				done = true;
				leftAt = t;
				return out;
			}
			double r = REACH + 3.0 * moved;
			float soon = (float) (t + LOOK);
			int a0 = ((int) Math.floor(feet[0] - r)) >> 4, a1 = ((int) Math.floor(feet[0] + r)) >> 4;
			int b0 = ((int) Math.floor(feet[2] - r)) >> 4, b1 = ((int) Math.floor(feet[2] + r)) >> 4;
			boolean near = false;
			for (int a = a0; a <= a1 && !near; a++) {
				for (int b = b0; b <= b1; b++) {
					float d = due.at(a, b);
					if (!Float.isNaN(d) && d <= soon) {
						near = true;
						break;
					}
				}
			}
			boolean onMoved = cur >= 0 && !EqPlates.isZero(pl.offset(cur));
			boolean lastCall = t + HAND >= EqLand.EQ_RIDER_FROM;
			boolean lifted = fly && nonzero;
			if (!((onMoved || lifted) && (near || lastCall))) {
				return out;
			}
			anchor = feet.clone();
			flew = flying;
			handedAt = t;
			out.shift = v;
			if (flying) {
				free = true;
				freedAt = t;
				prev = cur;
				cur = -1;
				since = t;
				return out;
			}
			expect = null;
			return carry(out, t, new double[] {feet[0] + v[0], feet[1] + v[1], feet[2] + v[2]});
		}
		if (expect != null && Math.sqrt(Math.pow(feet[0] - expect[0], 2) + Math.pow(feet[1] - expect[1], 2) + Math.pow(feet[2] - expect[2], 2)) > TELEPORT) {
			anchor = new double[] {anchor[0] + feet[0] - expect[0], anchor[1] + feet[1] - expect[1], anchor[2] + feet[2] - expect[2]};
		}
		if (askedThen && !heldNow) {
			free = true;
			freedAt = t;
			return out;
		}
		if ((t >= EqPlates.EQ_REST && swapped) || t > LENGTH - 0.3) {
			out.throwWith = setDown();
			done = true;
			leftAt = t;
			return out;
		}
		return carry(out, t, feet);
	}

	private Tick carry(Tick out, double t, double[] feet) {
		double[] a = anchor;
		if (a == null) {
			return out;
		}
		double[] d = drawn(pl, cur, t + 0.05);
		double[] want = {a[0] + d[0] - feet[0], a[1] + d[1] - feet[1], a[2] + d[2] - feet[2]};
		double m = Math.max(Math.abs(want[0]), Math.max(Math.abs(want[1]), Math.abs(want[2])));
		if (m > STEP) {
			for (int k = 0; k < 3; k++) {
				want[k] *= STEP / m;
			}
		}
		out.carry = new float[] {(float) want[0], (float) want[1], (float) want[2]};
		asked[0] = true;
		expect = new double[] {feet[0] + want[0], feet[1] + want[1], feet[2] + want[2]};
		return out;
	}
}
