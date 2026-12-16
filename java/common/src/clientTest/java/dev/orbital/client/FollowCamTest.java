package dev.orbital.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import dev.orbital.Laser;
import dev.orbital.nuke.NkGeo;
import dev.orbital.payload.PlGeo;
import dev.orbital.uplink.LaserUi;
import org.junit.jupiter.api.Test;

/**
 * The follow camera's bombs (FollowCam.BOMBS) are the lasers with a FOLLOW CAMERA row on the wheel, and each rides its plan's own
 * path and clock: before 2026-12-04 FollowCam picked them by `index == Laser.NUKE.index()` checks of its own.
 */
class FollowCamTest {
	@Test
	void theBombsAreTheLasersWithAFollowRow() {
		for (Laser l : Laser.ALL) {
			boolean row = LaserUi.of(l.key()).follows();
			assertEquals(row, FollowCam.bombOf(l.index()) != null, l.key() + ": a FOLLOW CAMERA row on the wheel against a bomb to follow");
		}
		assertNull(FollowCam.bombOf(-1));
		assertNull(FollowCam.Path.of(Laser.ROD.index(), 0, 64, 0, 1f, new double[] {100, 70, 0}));
	}

	@Test
	void eachBombIsItsPlansPathAndClock() {
		FollowCam.Bomb nuke = FollowCam.bombOf(Laser.NUKE.index());
		assertEquals((double) NkGeo.NK_SEEN, nuke.seen());
		assertEquals((double) NkGeo.NK_HIT, nuke.hit());
		assertSame(FollowCam.NUKE, nuke.shot());
		FollowCam.Bomb payload = FollowCam.bombOf(Laser.PAYLOAD.index());
		assertEquals((double) PlGeo.PL_SEEN, payload.seen());
		assertEquals((double) PlGeo.PL_HIT, payload.hit());
		assertSame(FollowCam.PAYLOAD, payload.shot());
		// (the path's points are the plan's: as the old code worked them out, NkGeo's own pos from the target's ground)
		double[] me = {130.5, 80.0, -40.25};
		FollowCam.Path p = FollowCam.Path.of(Laser.NUKE.index(), 10, 64, -5, 0.37f, me);
		double[] ground = {10.5, 65.0, -4.5};
		NkGeo g = new NkGeo(0.37f, new double[] {me[0] - ground[0], me[1] - ground[1], me[2] - ground[2]});
		for (int i : new int[] {0, 1, 517, p.pts().length - 1}) {
			double[] q = g.pos(NkGeo.NK_SEEN + 0.01 * i);
			assertArrayEquals(new double[] {q[0] + ground[0], q[1] + ground[1], q[2] + ground[2]}, p.pts()[i], 0.0);
		}
		assertSame(FollowCam.NUKE, p.shot());
	}
}
