package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** OrLandGate (job D2b): the word that tells every viewer the swap's land is all in, and the server's gate that gives it. */
class OrLandGateTest {
	@Test
	void theWordLiesInTheGapBeforeTheRubbleAndReadsOnlyItsValues() {
		assertTrue(OrLandGate.WORD_AT >= OrWords.FACTS_AT + OrWords.F_END && OrLandGate.WORD_AT < OrWords.FACTS_AT + OrWords.F_RUBBLE,
				"past the facts' last part, before the rubble's batches");
		assertEquals(OrLandGate.NOT_TOLD, OrLandGate.read(null));
		assertEquals(OrLandGate.NOT_TOLD, OrLandGate.read(new int[OrLandGate.WORD_AT]), "not long enough to hold it");
		int[] w = new int[OrLandGate.WORD_AT + 1];
		assertEquals(OrLandGate.NOT_TOLD, OrLandGate.read(w));
		w[OrLandGate.WORD_AT] = OrLandGate.OUT;
		assertEquals(OrLandGate.OUT, OrLandGate.read(w));
		w[OrLandGate.WORD_AT] = OrLandGate.IN;
		assertEquals(OrLandGate.IN, OrLandGate.read(w));
		w[OrLandGate.WORD_AT] = 7;
		assertEquals(OrLandGate.NOT_TOLD, OrLandGate.read(w), "a value that is not one of ours says nothing");
	}

	@Test
	void theGateSaysOutFirstAndInOnlyOnceTheSwapsEditsAreAllPlayedAndInTheWorld() {
		OrLandGate.Gate g = new OrLandGate.Gate();
		float end = OrLandGate.SWAP_EDITS_END;
		assertEquals(OrLandGate.OUT, g.step(0f, 3f, () -> false), "told out on the first tick");
		assertEquals(-1, g.step(0.05f, 3f, () -> false), "and not again");
		assertEquals(-1, g.step(end - 0.05f, Float.POSITIVE_INFINITY, () -> false), "not before the swap's last edit is due");
		// (events due by then still unplayed: the server is behind)
		assertEquals(-1, g.step(end + 0.5f, end - 0.1f, () -> false));
		// (played, but an edit or a chunk still waits)
		assertEquals(-1, g.step(end + 0.55f, end + 0.4f, () -> true));
		assertEquals(OrLandGate.IN, g.step(end + 0.6f, end + 0.4f, () -> false), "all played and in: told in");
		assertEquals(-1, g.step(end + 0.65f, end - 1f, () -> true), "and once in, it stays in");
	}

	@Test
	void theSwapsLandIsLaidWideFromTheHoldsStartUntilItIsInOrFarPastTheSwap() {
		OrLandGate.Gate g = new OrLandGate.Gate();
		float start = OrGeo.OR_T_SWAP - OrFrame.HOLD_LEAD;
		assertFalse(g.laying(start - 0.05f));
		assertTrue(g.laying(start + 0.05f));
		assertTrue(g.laying(OrGeo.OR_T_SWAP + 1f), "the land late: still wide");
		assertFalse(g.laying(OrGeo.OR_T_SWAP + OrFrame.LATE_MAX + 0.1f), "not for ever");
		g.step(0f, 3f, () -> false);
		g.step(OrLandGate.SWAP_EDITS_END + 0.1f, Float.POSITIVE_INFINITY, () -> false);
		assertFalse(g.laying(OrGeo.OR_T_SWAP - 0.1f), "told in: no more");
	}

	@Test
	void theServerCanAskWhetherTheLandIsIn() {
		assertTrue(OrLandGate.landIn(), "no Orrery playing: nothing to wait for");
		OrLandGate.Gate g = new OrLandGate.Gate();
		OrLandGate.begin(g);
		try {
			g.step(0f, 3f, () -> false);
			assertFalse(OrLandGate.landIn(), "told out: not in");
			g.step(OrLandGate.SWAP_EDITS_END + 0.1f, Float.POSITIVE_INFINITY, () -> false);
			assertTrue(OrLandGate.landIn() && g.in(), "told in");
			OrLandGate.Gate next = new OrLandGate.Gate();
			OrLandGate.begin(next);
			assertFalse(OrLandGate.landIn() && next.in(), "a new strike: its own land");
			OrLandGate.end(g);
			assertFalse(OrLandGate.landIn() && next.in(), "the old one's end does not clear the new one's");
			OrLandGate.end(next);
		} finally {
			OrLandGate.end(g);
		}
		assertTrue(OrLandGate.landIn(), "none playing again");
	}

	@Test
	void theGateDoesNotAskWhetherEditsWaitBeforeTheSwapIsDue() {
		OrLandGate.Gate g = new OrLandGate.Gate();
		g.step(0f, 1f, () -> false);
		for (float t = 0.05f; t < OrLandGate.SWAP_EDITS_END; t += 0.05f) {
			final float at = t;
			g.step(t, Float.POSITIVE_INFINITY, () -> {
				throw new AssertionError("asked at " + at + " s: the walk of every tick over the queue is for the swap's moment only");
			});
		}
		assertFalse(OrLandGate.SWAP_EDITS_END >= OrGeo.OR_T_SWAP, "the word is given before the swap itself");
		assertTrue(OrLandGate.SWAP_EDITS_END > OrGeo.OR_T_SWAP - OrGeo.SWAP_LEAD + 1.45f + 0.28f, "after the star's blocks are due");
	}
}
