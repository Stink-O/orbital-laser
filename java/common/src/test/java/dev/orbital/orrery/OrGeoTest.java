package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * What stage 0 wrote of OrGeo (the numbers shared with the warp and the pass: the hash, the noise, the cells' coordinates, the heave's
 * curve, the turning seconds) against values worked out by an independent float32 port of orrery.rs's lines 100 to 236 (numpy); package A's own checks of the rest (the Rust's goldens, the
 * landings' rules, the facts' round trip) follow.
 */
class OrGeoTest {
	@Test
	void theHashIsTheShadersToTheBit() {
		assertEquals(0.02515023946762085f, OrGeo.h(37, 0, 0, 1));
		assertEquals(0.9532926678657532f, OrGeo.h(37, 5, -7, 12));
		assertEquals(0.6253942847251892f, OrGeo.h(1234567, -3, 100, 77));
		assertEquals(0.49947667121887207f, OrGeo.h(0, 0, 0, 0));
	}

	@Test
	void theNoiseAndTheWarpedCoordinates() {
		assertEquals(0.3945728838443756f, OrGeo.vn(37, 0.5f, 0.5f, 1));
		assertEquals(0.7574324607849121f, OrGeo.vn(37, -12.75f, 33.2f, 5));
		assertEquals(0.6119526028633118f, OrGeo.vn(99, 100.3f, -0.7f, 6));
		assertArrayEquals(new float[] {8.21294116973877f, -24.928735733032227f}, OrGeo.warped(37, 10.0f, -20.0f));
		assertArrayEquals(new float[] {-5.68060302734375f, 8.072282791137695f}, OrGeo.warped(37, -0.25f, 3.5f));
		assertArrayEquals(new float[] {65.16527557373047f, 36.89946746826172f}, OrGeo.warped(555, 61.5f, 40.25f));
	}

	@Test
	void theRingsTheTurnAndTheHeave() {
		assertEquals(0, OrGeo.ring(0));
		assertEquals(1, OrGeo.ring(1));
		assertEquals(1, OrGeo.ring(6));
		assertEquals(2, OrGeo.ring(7));
		assertEquals(2, OrGeo.ring(17));
		assertEquals(0f, OrGeo.phi(0f));
		assertEquals(0f, OrGeo.phi(5f));
		assertEquals(2.5f, OrGeo.phi(10f), 1e-6f);
		assertEquals(32.0f, OrGeo.phi(30f), 1e-5f);
		assertEquals(0f, OrGeo.heave(-1f, 0.5f));
		assertEquals(1f, OrGeo.heave(0.17f, 0.5f), 1e-6f);
		assertEquals(0.5f, OrGeo.heave(OrGeo.HEAVE_THUD, 0.5f), 1e-6f);
		assertEquals(0.4604f, OrGeo.heave(0.5f, 0.5f), 1e-5f);
		assertEquals(0.5f, OrGeo.heave(5f, 0.5f));
		assertEquals(0f, OrGeo.smooth(-3f));
		assertEquals(1f, OrGeo.smooth(3f));
		assertEquals(0.5f, OrGeo.smoother(0.5f), 1e-6f);
	}

	@Test
	void aPointFromTheOrigin() {
		// (the origin is the target block's column middle, one over its block: bx + 0.5, by + 1, bz + 0.5)
		OrGeo g = OrGeo.of(new int[] {10, 64, 7}, new double[] {0.0, 0.0, 0.0}, 37.0f, true);
		assertArrayEquals(new int[] {10, 65, 7}, g.origin);
		assertArrayEquals(new float[] {1.0f, -1.0f, -0.25f}, g.rel(new double[] {11.5, 64.0, 7.25}));
	}

	/** The rider is the island the firer stood on, and only with terrain on, and only inside an island (not near a crack, not far under it). */
	@Test
	void theRiderIsAClosedFormOfTheFirer() {
		int[] block = {10, 64, -3};
		OrGeo far = OrGeo.of(block, new double[] {10.5, 66.0, 300.0}, 37.0f, true);
		assertEquals(-1, far.rider);
		// (the middle one: the target's own column, a block over it)
		OrGeo core = OrGeo.of(block, new double[] {10.5, 66.0, -2.5}, 37.0f, true);
		assertEquals(0, core.rider);
		assertEquals(-1, OrGeo.of(block, new double[] {10.5, 66.0, -2.5}, 37.0f, false).rider, "no terrain, no rider");
		// (any height over the island's base counts, a good way under it does not)
		assertEquals(OrGeo.of(block, new double[] {10.5, 66.0, -2.5}, 37.0f, true).rider, OrGeo.of(block, new double[] {10.5, 70.0, -2.5}, 37.0f, true).rider);
		assertEquals(-1, OrGeo.of(block, new double[] {10.5, 40.0, -2.5}, 37.0f, true).rider);
		// (the same numbers, the same islands: a client rebuilds the server's)
		OrGeo again = OrGeo.of(block, new double[] {10.5, 66.0, -2.5}, 37.0f, true);
		assertArrayEquals(core.seeds[7], again.seeds[7]);
		assertArrayEquals(core.land[16], again.land[16]);
		assertEquals(core.heaves[5][0].t(), again.heaves[5][0].t());
		assertArrayEquals(core.heaves[5][0].slide(), again.heaves[5][0].slide());
	}

	@Test
	void theQuaternions() {
		float[] turn = OrQuat.axis(new float[] {0f, 1f, 0f}, (float) (Math.PI / 2));
		assertArrayEquals(new float[] {0f, 0f, -1f}, OrQuat.rot(turn, new float[] {1f, 0f, 0f}), 1e-6f);
		assertArrayEquals(new float[] {1f, 0f, 0f}, OrQuat.rot(OrQuat.mul(turn, OrQuat.conj(turn)), new float[] {1f, 0f, 0f}), 1e-6f);
		assertArrayEquals(OrQuat.id(), OrQuat.mul(turn, OrQuat.conj(turn)), 1e-6f);
		float[] half = OrQuat.slerp(OrQuat.id(), turn, 0.5f);
		assertArrayEquals(new float[] {0f, 0f, -1f}, OrQuat.rot(OrQuat.mul(half, half), new float[] {1f, 0f, 0f}), 1e-5f);
	}
}
