package dev.orbital.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** [server at scale] WorkerCap's threads on a machine of each size, and when the game counts as running long. */
class WorkerCapTest {
	@Test
	void neverUnderCoresLessTwoOnASmallMachine() {
		assertEquals(1, WorkerCap.cap(2));
		assertEquals(2, WorkerCap.cap(4));
		assertEquals(4, WorkerCap.cap(6));
		assertEquals(6, WorkerCap.cap(8));
		assertEquals(6, WorkerCap.cap(12));
		// (the 20-thread machine it was tuned on: 6, as before)
		assertEquals(6, WorkerCap.cap(20));
		assertEquals(10, WorkerCap.cap(32));
	}

	@Test
	void heldOnlyWhileTheGameRunsLong() {
		// (quick ticks and frames: not held)
		assertFalse(WorkerCap.slow(10f, 0.016f, 0.016f, true));
		// (long ticks, with or without a client)
		assertTrue(WorkerCap.slow(45f, 0.016f, 0.016f, false));
		// (long frames against a quick calm; not when the game always ran that slowly, nor without frames)
		assertTrue(WorkerCap.slow(10f, 0.040f, 0.016f, true));
		assertFalse(WorkerCap.slow(10f, 0.040f, 0.035f, true));
		assertFalse(WorkerCap.slow(10f, 0.040f, 0.016f, false));
	}

	@Test
	void oneLongFrameAmongQuickOnesIsASpike() {
		// (the Fold's generation burst: single frames of 30-58 ms between 8.4 ms ones, the 120 cap)
		assertTrue(WorkerCap.spike(0.030f, 0.0084f));
		assertTrue(WorkerCap.spike(0.058f, 0.0084f));
		// (not a frame the game always takes, nor a short one)
		assertFalse(WorkerCap.spike(0.030f, 0.020f));
		assertFalse(WorkerCap.spike(0.020f, 0.0084f));
	}
}
