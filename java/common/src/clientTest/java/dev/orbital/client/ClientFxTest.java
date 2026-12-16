package dev.orbital.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.AxisAngle4f;
import org.joml.Matrix4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * The camera shake as Horizon's own (horizon-client's camera.rs, its `camera_shake_fades_out` test and the numbers the doc says: the
 * view turns by at most a few degrees, jolts add as the root of their squares, the Distortion Effects option scales it). The clock is
 * the client's ticks, which no test advances: `partial` here is ticks past the jolt's start (20 a second).
 */
class ClientFxTest {
	@AfterEach
	void reset() {
		ClientFx.clear();
	}

	/** How far the pose turns the view, degrees. */
	private static float turn(Matrix4f m) {
		return (float) Math.toDegrees(new AxisAngle4f().set(m).angle);
	}

	@Test
	void aJoltTurnsTheViewAndFadesOut() {
		// (camera.rs: add(1.0, 1.0, 2.0); pose Some at 1.2, none at 3.5 and with the option at 0)
		assertNull(ClientFx.pose(0f, 1f), "no jolt, no turn");
		ClientFx.shake(1f, 2f);
		assertNotNull(ClientFx.pose(0f, 1f), "a jolt turns the view at once");
		assertNotNull(ClientFx.pose(24f, 1f), "and still at 1.2 s");
		assertNull(ClientFx.pose(0f, 0f), "Distortion Effects at 0 leaves the view still");
		assertNull(ClientFx.pose(70f, 1f), "and it is gone once it has faded out (3.5 s)");
		assertNull(ClientFx.pose(40f, 1f), "exactly at its end");
	}

	@Test
	void theFullJoltTopsOutAtAFewDegrees() {
		// (the view's turn at full strength: pitch 3.2, yaw 3.6, roll 2.4 degrees at most, times the noise's ~0.8)
		ClientFx.shake(1f, 30f);
		float most = 0f;
		for (int i = 0; i <= 400; i++) {
			// (the first fifth of a second, a hundred and fifty-odd samples: the jolt is all but at full strength)
			Matrix4f m = ClientFx.pose(i * 0.01f, 1f);
			if (m != null) {
				most = Math.max(most, turn(m));
			}
		}
		assertTrue(most > 0.8f, "a full jolt is seen: " + most);
		assertTrue(most < 4.4f, "and tops out at a few degrees: " + most);
	}

	@Test
	void joltsAddAsTheRootOfTheirSquaresAndSmallOnesAreSubtle() {
		ClientFx.shake(0.6f, 3f);
		ClientFx.shake(0.8f, 3f);
		Matrix4f two = ClientFx.pose(2f, 1f);
		ClientFx.clear();
		ClientFx.shake(1.0f, 3f);
		Matrix4f one = ClientFx.pose(2f, 1f);
		assertNotNull(two);
		assertNotNull(one);
		assertEquals(turn(one), turn(two), 1e-3f, "0.6 and 0.8 together are a jolt of 1.0 (sqrt of 0.36 + 0.64)");
		// (the game squares a jolt's strength: a third of the strength is a ninth of the turn, near enough, at the same moment)
		ClientFx.clear();
		ClientFx.shake(0.3f, 3f);
		float third = turn(ClientFx.pose(2f, 1f));
		assertTrue(third < 0.35f * turn(one) + 0.05f, "a faint jolt is a faint tremor: " + third + " against " + turn(one));
	}

	@Test
	void theOptionScalesTheTurn() {
		ClientFx.shake(1f, 3f);
		float full = turn(ClientFx.pose(2f, 1f));
		float half = turn(ClientFx.pose(2f, 0.5f));
		assertTrue(half < full && half > 0f, full + " " + half);
	}

	@Test
	void aTickOfJoltsPastTheLimitIsLeftOutAsHorizonsAre() {
		// (camera.rs keeps at most 64 jolts a time; the rest are left out, never an error)
		for (int i = 0; i < 100; i++) {
			ClientFx.shake(0.5f, 5f);
		}
		assertNotNull(ClientFx.pose(1f, 1f));
		ClientFx.shake(Float.NaN, 1f);
		ClientFx.shake(0f, 1f);
	}
}
