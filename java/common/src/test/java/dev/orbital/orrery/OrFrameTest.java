package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** OrFrame (package D): the Rust's windows for the warp, the hold and the machine, and the port's wait for a land not all in. */
class OrFrameTest {
	@Test
	void theRustsWindows() {
		// (terrain on: the warp from the first island's move to the swap; the terrain held for the 2.7 s before it; the machine until it)
		assertFalse(OrFrame.of(1.84f, true, false, false, false).warp());
		assertTrue(OrFrame.of(1.86f, true, false, false, false).warp());
		assertFalse(OrFrame.of(10f, true, false, false, false).hold());
		assertFalse(OrFrame.of(OrGeo.OR_T_SWAP - OrFrame.HOLD_LEAD - 0.01f, true, false, false, false).hold());
		OrFrame.Out held = OrFrame.of(OrGeo.OR_T_SWAP - OrFrame.HOLD_LEAD + 0.01f, true, false, false, false);
		assertTrue(held.hold() && held.warp() && held.machine());
		OrFrame.Out after = OrFrame.of(OrGeo.OR_T_SWAP, true, false, false, false);
		assertFalse(after.warp() || after.hold() || after.machine(), "at the swap: the warp and the hold let go together, the machine gone");
		assertEquals(OrGeo.OR_T_SWAP, after.at());
		assertEquals(20f, OrFrame.of(20f, true, false, false, false).at());
		// (terrain off: the land never moves)
		for (float t = 0; t < 52f; t += 0.5f) {
			OrFrame.Out o = OrFrame.of(t, false, false, false, false);
			assertFalse(o.warp() || o.hold() || o.machine(), "terrain off at " + t);
		}
	}

	@Test
	void aLandNotAllInKeepsTheHoldAndTheWarpAsAtTheSwapButOnlyForLongEnough() {
		float swap = OrGeo.OR_T_SWAP;
		OrFrame.Out late = OrFrame.of(swap + 3f, true, true, false, false);
		assertTrue(late.warp() && late.hold() && late.machine());
		assertEquals(swap, late.at(), "drawn as at the swap");
		assertFalse(OrFrame.of(swap + 3f, true, true, true, false).hold(), "told it is all in: let go");
		assertFalse(OrFrame.of(swap + 3f, true, false, false, false).hold(), "told nothing: the Rust's, let go at the swap");
		assertFalse(OrFrame.of(swap + OrFrame.LATE_MAX + 0.1f, true, true, false, false).hold(), "not for ever");
		OrFrame.Out lost = OrFrame.of(swap - 1f, true, false, false, true);
		assertFalse(lost.warp() || lost.hold(), "a hold that ended by itself takes the warp with it");
	}
}
