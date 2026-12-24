package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The rider's island ORBITS (the owner's decision, 2026-12-12; PARITY.md: Horizon hangs it still, the port departs from it here). It rises and
 * swings out to {@code RIDE_R} 150 blocks from the middle and {@code RIDE_H} 76 up, as Horizon's, and there goes round the machine with its
 * ring, at its ring's speed (so it keeps its place among its ring's islands and their arms), turned as far as it has gone round so it faces
 * the machine all the way; it comes down with its ring a little further on and lands among them, facing the machine, where the swap lays it.
 * The rider's camera is carried with its turn ({@link OrRide#turn}): a step forward on the real land is a step forward in the picture.
 */
class OrRideOrbitTest {
	static final int[] BLOCK = OrRideTest.BLOCK;

	private static double radius(float[] c) {
		return Math.hypot(c[0], c[2]);
	}

	private static double bearing(float[] c) {
		return Math.atan2(c[2], c[0]);
	}

	private static double turned(double a, double b) {
		return Math.IEEEremainder(b - a, 2.0 * Math.PI);
	}

	/** Every ring island a player can stand on and ride, once each: the geo with that island the rider's. */
	private static java.util.List<OrGeo> riders() {
		java.util.List<OrGeo> out = new java.util.ArrayList<>();
		boolean[] seen = new boolean[OrGeo.OR_N];
		for (double r = 8; r < 80; r += 3) {
			for (double a = 0; a < 6.28; a += 0.2) {
				double[] me = {BLOCK[0] + 0.5 + r * Math.cos(a), 66.0, BLOCK[2] + 0.5 + r * Math.sin(a)};
				OrGeo g = OrGeo.of(BLOCK, me, OrRideTest.SEED, true);
				if (g.rider >= 1 && !seen[g.rider]) {
					seen[g.rider] = true;
					out.add(g);
				}
			}
		}
		return out;
	}

	@Test
	void theRidersIslandGoesRoundWithItsRingOutPastTheRingsFacingTheMachine() {
		int checked = 0;
		for (OrGeo g : riders()) {
			int ride = g.rider;
			// (a ring-mate: it goes round its ring at the ring's speed)
			int mate = ride <= 6 ? (ride % 6) + 1 : (ride == 17 ? 7 : ride + 1);
			float from = g.lift[ride] + 7.0f, to = Math.min(g.fall[ride], g.fall[mate]) - 1.0f;
			float[] c0 = g.pose(ride, from).c(), m0 = g.pose(mate, from).c();
			double seedBearing = Math.atan2(g.seeds[ride][1], g.seeds[ride][0]);
			double went = 0.0;
			for (float t = from; t <= to; t += 0.5f) {
				OrGeo.Pose p = g.pose(ride, t);
				float[] c = p.c();
				assertEquals(150.0, radius(c), 1.0, "island " + ride + " at " + t + ": out past the rings");
				assertEquals(76.0, c[1], 2.0, "island " + ride + " at " + t + ": its height");
				// (as far round as its ring-mate has gone: the ring's turn)
				double own = turned(bearing(c0), bearing(c)), ring = turned(bearing(m0), bearing(g.pose(mate, t).c()));
				assertEquals(ring, own, 2e-3, "island " + ride + " at " + t + ": round with its ring");
				// (facing the machine: its turn about the vertical is how far round it is from where it lay)
				double face = OrRide.heading(p.q()), round = turned(seedBearing, bearing(c));
				assertEquals(0.0, turned(round, face), 0.03, "island " + ride + " at " + t + ": facing the machine");
				went = Math.max(went, Math.abs(own));
			}
			assertTrue(went > 0.5, "island " + ride + " goes round: " + went + " radians from " + from + " to " + to + " s");
			checked++;
		}
		assertTrue(checked >= 10, "riders' islands: " + checked);
		System.out.println("OrRideOrbitTest: " + checked + " riders' islands go round 150 out and 76 up with their rings, facing the machine");
	}

	@Test
	void itComesDownWithItsRingFurtherOnWithoutAJumpAndLandsFacingTheMachine() {
		int checked = 0;
		double worstAcc = 0.0, worstTurnAcc = 0.0, worstOrbit = 0.0;
		String where = "";
		for (OrGeo g : riders()) {
			int ride = g.rider;
			float fall = g.fall[ride];
			float[] atFall = g.pose(ride, fall).c(), atSwap = g.pose(ride, OrGeo.OR_T_SWAP).c();
			int sign = OrGeo.ring(ride) == 1 ? -1 : 1;
			// (carried on round the way it was going, never back, less than a radian; and in, onto the ground of its ring's landings)
			double on = turned(bearing(atFall), bearing(atSwap)) * sign;
			assertTrue(on > 0.1 && on < 1.0, "island " + ride + ": carried on " + on + " radians as it comes down");
			assertTrue(radius(atSwap) < 125.0, "island " + ride + " lands with its ring: " + radius(atSwap));
			// (where it rests is where it strikes (it does not slide), and the swap lays it where it is then)
			assertEquals(g.rest[ride][0], g.land[ride][0], 1e-6);
			assertEquals(g.rest[ride][2], g.land[ride][2], 1e-6);
			assertEquals(0.0, turned(bearing(g.land[ride]), bearing(atSwap)), 1e-3, "island " + ride + ": at the swap where it landed");
			// (facing the machine where it lies)
			double face = OrRide.heading(g.landQ[ride]), round = turned(Math.atan2(g.seeds[ride][1], g.seeds[ride][0]), bearing(g.land[ride]));
			assertEquals(0.0, turned(round, face), 1e-3, "island " + ride + ": lies facing the machine");
			// (no jump anywhere from the ground to the swap: its centre's and its turn's second differences at 240 a second stay small)
			float h = 1.0f / 240.0f;
			for (float t = g.lift[ride]; t < OrGeo.OR_T_SWAP - 2 * h; t += h) {
				// (the blow as it strikes the land is a real knock: left out, a short while round when it hits)
				if (Math.abs(t - g.hit(ride)) < 0.4f) {
					continue;
				}
				OrGeo.Pose pa = g.pose(ride, t), pb = g.pose(ride, t + h), pc = g.pose(ride, t + 2 * h);
				double acc = 0.0;
				for (int k = 0; k < 3; k++) {
					double d = (pa.c()[k] - 2.0 * pb.c()[k] + pc.c()[k]) / (h * h);
					acc += d * d;
				}
				if (Math.sqrt(acc) > worstAcc) {
					worstAcc = Math.sqrt(acc);
					where = "island " + ride + " at " + t + " s (lift " + g.lift[ride] + ", fall " + g.fall[ride] + ", hit " + g.hit(ride) + ")";
				}
				if (t > g.lift[ride] + 7.0f && t < g.fall[ride]) {
					worstOrbit = Math.max(worstOrbit, Math.sqrt(acc));
				}
				double ta = OrRide.heading(pa.q()), tb = OrRide.heading(pb.q()), tc = OrRide.heading(pc.q());
				worstTurnAcc = Math.max(worstTurnAcc, Math.abs(turned(tb, tc) - turned(ta, tb)) / (h * h));
			}
			checked++;
		}
		// (what the island's own heaves, climb and dive give: tens of blocks a second squared; a jump of a tenth of a block in one 240th
		// of a second would be over 5,000)
		System.out.printf("OrRideOrbitTest: %d riders' islands come down with their rings, land facing the machine; greatest acceleration %.1f blocks/s^2 (%s; going round, %.1f), of the turn %.3f rad/s^2%n",
				checked, worstAcc, where, worstOrbit, worstTurnAcc);
		assertTrue(worstAcc < 600.0, "the centre's greatest acceleration: " + worstAcc);
		assertTrue(worstTurnAcc < 5.0, "the turn's greatest acceleration, radians a second squared: " + worstTurnAcc);
		assertTrue(checked >= 10);
	}

	@Test
	void theCameraIsCarriedWithTheTurnAndForwardIsForward() {
		double[] me = OrRideTest.placeOn(-1);
		OrGeo g = OrRideTest.geo(me);
		OrRide ride = new OrRide();
		ride.ride(g.rider);
		double worst = 0.0, worstTurn = 0.0;
		int probes = 0;
		float next = 6.0f;
		for (float t = 1.0f; t < OrGeo.OR_T_SWAP - 1.0f; t += 0.05f) {
			ride.frame(g, t, me, 0.05);
			if (t < next) {
				continue;
			}
			next += 0.5f;
			// (the camera's turn is the island's)
			worstTurn = Math.max(worstTurn, Math.abs(Math.IEEEremainder(Math.toRadians(ride.turn()) - OrRide.heading(g.pose(g.rider, t).q()), 2.0 * Math.PI)));
			double[] c0 = OrRideTest.cam(me, ride.offset());
			double want0 = Math.toRadians(ride.turn());
			// (a step along each of eight headings of the player's own (Minecraft's yaw: (-sin, cos)) is drawn along that heading plus the turn)
			for (int k = 0; k < 8; k++) {
				double yaw = Math.toRadians(45.0 * k);
				double[] step = {me[0] - 0.2 * Math.sin(yaw), me[1], me[2] + 0.2 * Math.cos(yaw)};
				double[] c1 = OrRideTest.cam(step, ride.frame(g, t, step, 0.0));
				double drawn = Math.atan2(-(c1[0] - c0[0]), c1[2] - c0[2]);
				worst = Math.max(worst, Math.abs(Math.IEEEremainder(drawn - (yaw + want0), 2.0 * Math.PI)));
				probes++;
			}
			ride.frame(g, t, me, 0.0);
		}
		System.out.printf("OrRideOrbitTest: the camera turns with the island; %d steps drawn along the camera's heading within %.3f degrees%n", probes, Math.toDegrees(worst));
		assertTrue(probes > 400);
		assertTrue(worstTurn < 1e-6, "the camera's turn against the island's: " + worstTurn);
		// (the island's lean and bank tip a step a little up or down, which turns its heading by a hair)
		assertTrue(worst < Math.toRadians(2.0), "a step forward is drawn forward: off by " + Math.toDegrees(worst) + " degrees");
	}

	@Test
	void theTurnIsHandedToThePlayerWhenTheyArePutDownAndNotWhenTheStrikeStops() {
		double[] me = OrRideTest.placeOn(-1);
		OrGeo g = OrRideTest.geo(me);
		// (put down where they were seen: the turn drawn is theirs now, in the same frame)
		OrRide ride = new OrRide();
		ride.ride(g.rider);
		float t = 1.0f;
		for (; t < 20.0f; t += 0.0167f) {
			ride.frame(g, t, me, 0.0167);
		}
		double drawn = ride.turn();
		assertTrue(Math.abs(drawn) > 10.0, "the island has turned: " + drawn + " degrees");
		ride.over();
		float[] rel = g.rel(me), to = g.apply(g.rider, t, rel);
		double[] moved = {me[0] + to[0] - rel[0], me[1] + to[1] - rel[1], me[2] + to[2] - rel[2]};
		ride.frame(g, t, moved, 0.0167);
		assertEquals(0.0, ride.turn(), 0.0, "the camera's own turn goes");
		assertEquals(drawn, ride.takeGiven(), 1e-9, "and is the player's");
		assertEquals(0.0, ride.takeGiven(), 0.0, "once");
		// (the strike stopped, the player not moved: the view is theirs at once, as the world is; nothing handed over)
		OrRide stopped = new OrRide();
		stopped.ride(g.rider);
		for (float u = 1.0f; u < 20.0f; u += 0.0167f) {
			stopped.frame(g, u, me, 0.0167);
		}
		stopped.over();
		stopped.frame(g, 20.0f, me, 0.0167);
		assertEquals(0.0, stopped.turn(), 0.0);
		assertEquals(0.0, stopped.takeGiven(), 0.0);
	}
}
