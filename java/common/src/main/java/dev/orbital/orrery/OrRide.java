package dev.orbital.orrery;

/**
 * The rider's view (lib.rs's {@code riding} in the Orrery's {@code frame}, as plain arithmetic so it is tested without a game): the
 * firer's camera drawn where the island they stand on has carried the point under their feet, so the picture follows the island while
 * the player, who stands on the real land (which only the world warp moves), stays where they are.
 *
 * <p>Each frame: {@code offset = apply(island, at, rel) - rel}, with {@code rel} their feet (lerped to the frame, as the camera's own
 * position is) from the strike's origin and {@code at} the frame's one clock, the same the warp's data and the pass are given
 * ({@code OrFrame.Out#at}: it stops at the swap, so until the server says the ride is over the offset stays what the island's rest
 * pose gives; the Rust's {@code frame} cut it there, the port's cut is the server's hand-over: {@link OrNet.Ride} -1).
 *
 * <p><b>No jump at the start.</b> The ride begins as the strike's first tick plays, when the island has not moved (nothing moves before
 * {@link OrGeo#OR_T_SHUDDER}), so the offset is nothing then; a packet that comes late (the island already away) has the offset
 * eased in over {@link #EASE_IN} seconds rather than the picture jumping.
 *
 * <p><b>No jump at the end.</b> {@link #over} (the packet's -1) takes the pose's offset away in the frame it is handled. Where the
 * server has moved the player (their put-down on the island's rest pose, or where they were seen as they went over an edge or into a
 * crack: the player's position jumps in the same frame) the camera is kept where it was drawn: what the move leaves over
 * ({@code feet before + offset - feet after}: the server puts them a block over the rest pose, to fall onto it) is a residual. Its
 * horizontal part eases out over {@link #EASE_OUT} seconds; its vertical part holds the camera level while they fall the block (their
 * feet above where the camera was, not rising), and eases out when they rise, fly, or after {@link #HOLD_Y} seconds. Where the player did
 * not move (the strike was stopped or ended while they rode) the picture is back where they are at once, as the world is.
 *
 * <p><b>What the rider's island does, and what a rider sees.</b> The island they stand on rises, swings out to {@code RIDE_R} 150 blocks
 * from the middle and {@code RIDE_H} 76 up, and goes round the machine there with its ring, at its ring's speed, turning as it goes so it
 * faces the machine all the way; it comes down with its ring, a little on round, and lands among them ({@link OrGeo}; pinned by
 * {@code OrRideOrbitTest}). Horizon hangs it there still (its view carried only the camera's place); the port departs from it here by the owner's
 * decision of 2026-12-12 (PARITY.md), and so carries the island's <b>turn</b> too ({@link #turn}): the camera's heading is the player's
 * own plus the island's turn about the vertical since the strike began (its twist, {@link #heading}). The player walks and looks on the
 * real land as ever: their mouse turns their own heading, which the camera follows one for one, and their steps, taken along their own
 * heading on the real land, are drawn turned by the island's turn, so along the camera's: forward is forward. The island's lean and bank
 * are not given to the camera (only its place shows them). At a handover where the server moves the player (the swap, an edge) the
 * turn drawn is handed to the player's own heading in the same frame ({@link #takeGiven}), so the view does not swing. A rider who is off
 * their island's footprint (walked or flew sideways off it) when it lifts ({@link OrHand}: {@code lift + 0.6} s) or later is let go
 * there: the island goes round without them.
 *
 * <p>One object a strike, on the render thread. <b>Owner: package B3b</b> (the client's half of the ride; the server's is {@link OrHand}).
 */
public final class OrRide {
	/** How far the player's feet must jump in one frame for it to be the server's move of them, blocks. */
	static final double MOVED = 0.25;
	/** A first offset over this is a ride begun late, and eased in, blocks. */
	static final double LATE = 0.02;
	/** How long a late ride's offset takes to come in, seconds. */
	public static final float EASE_IN = 0.5f;
	/** How long a handover's leftover offset takes to ease out (the horizontal part; the vertical's once it is let go), seconds. */
	public static final float EASE_OUT = 0.4f;
	/** How far up from their lowest height since the handover the feet must come for them to be rising, blocks. */
	static final double RISE = 0.15;
	/** The longest the camera is held level over a player falling onto the rest pose, seconds. */
	public static final float HOLD_Y = 1.0f;

	/** The island they ride, -1 none (not begun, or over). */
	private int island = -1;
	/** The island they last rode (for the logs), -1 none. */
	private int rode = -1;
	/** The ride has begun and no frame has been taken yet. */
	private boolean fresh;
	/** Seconds since a late ride was first drawn; at or over {@link #EASE_IN}: in. */
	private float into = EASE_IN;
	/** The ride is over and its leftover has not been worked out: the next frame does. */
	private boolean cut;
	/** The feet and the pose's offset of the last frame (valid once {@link #seen}). */
	private final double[] lastFeet = new double[3], lastOff = new double[3];
	private boolean seen;
	/** What the last frame gave. */
	private final double[] out = new double[3];
	/** The camera's turn the last frame gave (degrees, added to the player's own heading), and the island's turn unwrapped (radians). */
	private double turnOut, lastTurn, heading;
	/** Whether {@link #heading} has been taken this ride. */
	private boolean headed;
	/** The turn to add to the player's own heading once, at a handover that moved them (degrees; 0 none). */
	private double given;
	/** The leftover of a handover: from the move, its first value, the camera's height at the cut, the seconds since, the feet's last height. */
	private final double[] resid = new double[3], resid0 = new double[3];
	private boolean leftover;
	private double holdY, lowY;
	private float since;

	/** {@link OrNet.Ride} island 0 to 17: the ride begins. */
	public void ride(int island) {
		reset();
		this.island = island;
		rode = island;
		fresh = true;
	}

	/** {@link OrNet.Ride} -1: the ride is over, as of the next frame. */
	public void over() {
		if (island >= 0) {
			island = -1;
			cut = true;
		}
	}

	/** Everything forgotten (the strike's end, another one beginning, the world changing): the picture is as the player's own. */
	public void reset() {
		island = -1;
		rode = -1;
		fresh = false;
		into = EASE_IN;
		cut = false;
		seen = false;
		leftover = false;
		java.util.Arrays.fill(out, 0.0);
		java.util.Arrays.fill(resid, 0.0);
		java.util.Arrays.fill(resid0, 0.0);
		since = 0.0f;
		turnOut = lastTurn = heading = given = 0.0;
		headed = false;
	}

	/**
	 * The islands cannot move (an Iris shader pack is drawing the world: the world warp stays off for it): the picture shows the land where
	 * it lies, so the view is the player's own, and nothing is left to ease out when the server puts them down. The ride's end ({@link #over})
	 * is still the server's word, and the player's own jump at it is not a camera to keep.
	 */
	public void unmoved() {
		seen = false;
		turnOut = lastTurn = given = 0.0;
		cut = false;
		leftover = false;
		into = EASE_IN;
		java.util.Arrays.fill(out, 0.0);
		java.util.Arrays.fill(resid, 0.0);
		java.util.Arrays.fill(resid0, 0.0);
	}

	/** The island they ride, -1 if none. */
	public int island() {
		return island;
	}

	/** The island they last rode, -1 if none. */
	public int rode() {
		return rode;
	}

	/** Whether the view is moved now (riding, or a handover's leftover still easing out). */
	public boolean active() {
		return island >= 0 || cut || leftover;
	}

	/** What the last {@link #frame} gave. */
	public double[] offset() {
		return out.clone();
	}

	/** The camera's turn the last {@link #frame} gave: degrees added to the player's own heading (yaw) to draw the view (0: none). */
	public double turn() {
		return turnOut;
	}

	/**
	 * Degrees to add to the player's own heading now, once (0: none): the island's turn as it was drawn, handed to the player as the server puts
	 * them where they were seen (the swap, an edge), so that the view keeps its heading as the camera's turn goes.
	 */
	public double takeGiven() {
		double g = given;
		given = 0.0;
		return g;
	}

	/**
	 * How far turn {@code q} turns things about the vertical (its twist, radians, as a bearing {@code atan2(z, x)} goes): what it does to a
	 * level heading. In Minecraft's yaw (degrees, {@code (-sin, cos)}) a view's heading goes up by the same.
	 */
	public static double heading(float[] q) {
		double y = q[1], w = q[3];
		double n = Math.sqrt(y * y + w * w);
		if (n < 1e-9) {
			return 0.0;
		}
		float[] tw = {0.0f, (float) (y / n), 0.0f, (float) (w / n)};
		float[] v = OrQuat.rot(tw, new float[] {1.0f, 0.0f, 0.0f});
		return Math.atan2(v[2], v[0]);
	}

	/**
	 * One frame: the camera's offset from where the player's eyes are.
	 *
	 * @param g the strike's islands
	 * @param at the frame's clock ({@code OrFrame.Out#at})
	 * @param feet the player's feet, lerped to this frame
	 * @param dt the seconds since the last frame (0 for the first)
	 */
	public double[] frame(OrGeo g, float at, double[] feet, double dt) {
		if (island >= 0) {
			float[] rel = g.rel(feet);
			// (g.apply, with the pose taken once for its turn too)
			OrGeo.Pose pose = g.pose(island, at);
			float[] pv = g.pivot(island);
			float[] r = OrQuat.rot(pose.q(), new float[] {rel[0] - pv[0], rel[1] - pv[1], rel[2] - pv[2]});
			float[] to = {pose.c()[0] + r[0], pose.c()[1] + r[1], pose.c()[2] + r[2]};
			double[] off = {to[0] - rel[0], to[1] - rel[1], to[2] - rel[2]};
			double h = heading(pose.q());
			// (unwrapped: it goes round more than half a turn)
			heading = headed ? heading + wrap(h - heading) : h;
			headed = true;
			if (fresh) {
				fresh = false;
				into = Math.max(Math.abs(off[0]), Math.max(Math.abs(off[1]), Math.abs(off[2]))) > LATE ? 0.0f : EASE_IN;
			} else if (into < EASE_IN) {
				into += (float) dt;
			}
			// (the island's own offset in all its motion once in; what is drawn is what a handover takes away from)
			double k = into >= EASE_IN ? 1.0 : OrGeo.smooth(into / EASE_IN);
			for (int i = 0; i < 3; i++) {
				out[i] = off[i] * k;
			}
			turnOut = Math.toDegrees(heading) * k;
			lastTurn = turnOut;
			System.arraycopy(out, 0, lastOff, 0, 3);
			System.arraycopy(feet, 0, lastFeet, 0, 3);
			seen = true;
			return out.clone();
		}
		boolean first = false;
		turnOut = 0.0;
		if (cut) {
			cut = false;
			startLeftover(feet);
			first = true;
		}
		if (leftover) {
			if (!first) {
				stepLeftover(feet, dt);
			}
			System.arraycopy(resid, 0, out, 0, 3);
		} else {
			java.util.Arrays.fill(out, 0.0);
		}
		return out.clone();
	}

	/** The ride is over: if the player has been moved, the camera stays where it was drawn. */
	private void startLeftover(double[] feet) {
		leftover = false;
		if (!seen) {
			return;
		}
		double jump = Math.sqrt(sq(feet[0] - lastFeet[0]) + sq(feet[1] - lastFeet[1]) + sq(feet[2] - lastFeet[2]));
		if (jump <= MOVED) {
			return;
		}
		// (the turn drawn goes to the player's own heading, in this same frame)
		given = lastTurn;
		// (where the camera was drawn, less where the player is now)
		for (int i = 0; i < 3; i++) {
			resid0[i] = lastFeet[i] + lastOff[i] - feet[i];
		}
		holdY = lastFeet[1] + lastOff[1];
		lowY = feet[1];
		since = 0.0f;
		// (put a block over the rest pose to fall: the camera held level till they have fallen onto it)
		ymode = resid0[1] < -1e-4 ? HOLD : EASE;
		System.arraycopy(resid0, 0, resid, 0, 3);
		leftover = Math.abs(resid0[0]) + Math.abs(resid0[1]) + Math.abs(resid0[2]) > 1e-4;
	}

	private static final int EASE = 0, HOLD = 1, LET = 2;
	/** How the vertical part goes: eased out from the cut, held level, or eased out from where it was let go (from {@link #letAt}, {@link #letFrom}). */
	private int ymode;
	private float letAt;
	private double letFrom;

	private void stepLeftover(double[] feet, double dt) {
		since += (float) dt;
		double k = since >= EASE_OUT ? 0.0 : 1.0 - OrGeo.smooth(since / EASE_OUT);
		resid[0] = resid0[0] * k;
		resid[2] = resid0[2] * k;
		if (ymode == HOLD) {
			double above = feet[1] - holdY;
			if (above <= 0.0) {
				// (they have fallen onto the rest pose: the camera is the player's again, exactly where it was held)
				resid[1] = 0.0;
				ymode = EASE;
				resid0[1] = 0.0;
			} else if (feet[1] > lowY + RISE || since > HOLD_Y) {
				// (risen from their lowest, or flying, or held long enough: eased out from where it is. The game's own steps of their position
				// (a client's fall corrected by the server's) move it a tenth of a block either way: only a real rise lets the camera go)
				ymode = LET;
				letAt = since;
				letFrom = resid[1];
				resid[1] = letFrom;
			} else {
				resid[1] = holdY - feet[1];
			}
			lowY = Math.min(lowY, feet[1]);
		} else if (ymode == LET) {
			float u = (since - letAt) / EASE_OUT;
			resid[1] = u >= 1.0f ? 0.0 : letFrom * (1.0 - OrGeo.smooth(u));
		} else {
			resid[1] = resid0[1] * k;
		}
		if (Math.abs(resid[0]) + Math.abs(resid[1]) + Math.abs(resid[2]) < 1e-4 && ymode != HOLD) {
			leftover = false;
			java.util.Arrays.fill(resid, 0.0);
		}
	}

	private static double wrap(double a) {
		return Math.IEEEremainder(a, 2.0 * Math.PI);
	}

	private static double sq(double a) {
		return a * a;
	}
}
