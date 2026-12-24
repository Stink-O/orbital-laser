package dev.orbital.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** LoadScreen's limit: what the hand-overs cost is counted, not how long the loading screen is up, and each screen has its own. */
class LoadScreenTest {
	private static final long S = 1_000_000_000L;

	@Test
	void onlyTheHandOversCount() {
		LoadScreen.Spent s = new LoadScreen.Spent();
		Object screen = new Object();
		// (a slow server: a minute of frames with nothing handed over)
		for (long t = 0; t < 60; t++) {
			assertTrue(s.may(screen, t * S));
		}
		assertTrue(s.may(screen, 60 * S));
		s.worked(60 * S);
		assertTrue(s.may(screen, 67 * S), "one of 7 s is under the limit");
		assertTrue(s.may(screen, 90 * S), "the frames after it cost nothing");
		s.worked(90 * S);
		assertFalse(s.may(screen, 92 * S), "9 s in all");
		assertFalse(s.may(screen, 200 * S), "and none is begun again under this screen");
	}

	@Test
	void aHoldEndsForGood() {
		LoadScreen.Hold h = new LoadScreen.Hold();
		Object world = new Object();
		assertTrue(h.on(world, true, 0L));
		assertTrue(h.on(world, true, 4 * S));
		assertFalse(h.on(world, true, 5 * S), "its limit");
		assertFalse(h.on(world, true, 5 * S + 1));
		Object next = new Object();
		assertTrue(h.on(next, true, 60 * S), "another world's own");
		assertFalse(h.on(next, false, 61 * S), "done, or a program has to be compiled");
		assertFalse(h.on(next, true, 61 * S + 1), "the screen has closed: never up again");
	}

	@Test
	void eachScreenHasItsOwn() {
		LoadScreen.Spent s = new LoadScreen.Spent();
		Object first = new Object();
		assertTrue(s.may(first, 0L));
		s.worked(0L);
		assertFalse(s.may(first, 20 * S));
		assertTrue(s.may(new Object(), 21 * S), "another world's");
		s.worked(21 * S);
		s.none();
		assertTrue(s.may(first, 60 * S), "the time between two screens is no hand-over's");
	}
}
