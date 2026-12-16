package dev.orbital.farland;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The far land that follows the player (FAR LAND: ALWAYS): how far from its middle the player may be (the threshold, which follows the
 * render distance and the field's levels), the hole a field to be followed leaves, and the client's gate: when it asks again, with
 * hysteresis, one field in flight, a gap between asks, a render distance settled, a dimension changed, a refusal left alone.
 */
class FarFollowTest {
	@Test
	void theThresholdIsHalfARenderDistanceBetween96AndTheFinestLevelsReach() {
		assertEquals(96, FarFollow.threshold(2));
		assertEquals(96, FarFollow.threshold(8));
		assertEquals(96, FarFollow.threshold(12));
		assertEquals(128, FarFollow.threshold(16));
		assertEquals(192, FarFollow.threshold(24));
		assertEquals(256, FarFollow.threshold(32));
		assertEquals(256, FarFollow.threshold(64));
		for (int rd = 2; rd <= 64; rd++) {
			int t = FarFollow.threshold(rd);
			assertTrue(t >= FarFollow.MIN_THRESHOLD && t <= FarField.half(0), "rd " + rd);
			assertTrue(rd == 2 || t >= FarFollow.threshold(rd - 1), "never less for a larger render distance: rd " + rd);
		}
	}

	@Test
	void noFieldLeavesAHoleTheClientCutsByWhatTheGameHasDrawn() {
		// (2026-12-12: the far land is left out only over the chunks the game has drawn (client/farland/FarMask), so every field has land
		// inside the render distance too, to stand in while the game's chunks come)
		for (int rd = 2; rd <= 64; rd++) {
			assertEquals(0, FarFollow.hole(rd, true), "rd " + rd);
			assertEquals(0, FarFollow.hole(rd, false), "rd " + rd);
			assertEquals(Double.POSITIVE_INFINITY, FarFollow.slack(rd, FarFollow.hole(rd, true)));
			assertTrue(FarFollow.threshold(rd) < FarField.reach() / 4, "far from the field's own edge");
		}
		// (a field with a hole (an older server's) still has its slack worked out)
		assertEquals(48, FarFollow.slack(12, 12 * 16 - 48));
	}

	private static final long S = 1000L;
	private static final int RD = 12;

	/** A gate whose first look was at `t0`: the join delay over after that. */
	private static FarFollow.Gate settled(long t0) {
		FarFollow.Gate g = new FarFollow.Gate();
		assertNull(g.decide(t0, true, true, 0, 0, RD, FarFollow.hole(RD, true), RD));
		return g;
	}

	private static FarFollow.Why ask(FarFollow.Gate g, long t, double dx, double dz) {
		return g.decide(t, true, true, dx, dz, RD, FarFollow.hole(RD, true), RD);
	}

	@Test
	void joiningAsksOnceAfterTheDelayAndIsLeftAloneTillTheFieldComes() {
		FarFollow.Gate g = new FarFollow.Gate();
		assertNull(g.decide(0, false, false, 0, 0, 0, 0, RD), "not in the first moments: the first chunks are the server's first work");
		assertNull(g.decide(FarFollow.Gate.JOIN_DELAY_MS - 1, false, false, 0, 0, 0, 0, RD));
		assertEquals(FarFollow.Why.JOIN, g.decide(FarFollow.Gate.JOIN_DELAY_MS, false, false, 0, 0, 0, 0, RD));
		g.asked(FarFollow.Gate.JOIN_DELAY_MS);
		assertTrue(g.inFlight());
		// (one in flight a player: nothing more while it comes)
		for (long t = 3 * S; t < 20 * S; t += S) {
			assertNull(g.decide(t, false, false, 0, 0, 0, 0, RD), "at " + t);
		}
		g.arrived();
		assertNull(g.decide(21 * S, true, true, 0, 0, RD, FarFollow.hole(RD, true), RD), "a field here and the player on it: no more");
	}

	@Test
	void aGivenUpAskGoesAgainAfterTheTimeout() {
		FarFollow.Gate g = new FarFollow.Gate();
		g.decide(0, false, false, 0, 0, 0, 0, RD);
		g.asked(2 * S);
		assertNull(g.decide(2 * S + FarFollow.Gate.TIMEOUT_MS, false, false, 0, 0, 0, 0, RD));
		assertEquals(FarFollow.Why.JOIN, g.decide(2 * S + FarFollow.Gate.TIMEOUT_MS + 1, false, false, 0, 0, 0, 0, RD));
	}

	@Test
	void movingPastTheThresholdAsksWithHysteresis() {
		FarFollow.Gate g = settled(0);
		int t = FarFollow.threshold(RD);
		long now = 5 * S;
		// (inside the threshold: nothing, however far round it walks)
		assertNull(ask(g, now, t - 1, 0));
		assertNull(ask(g, now += S, 0, -(t - 1)));
		assertNull(ask(g, now += S, 60, 60));
		assertEquals(FarFollow.Why.MOVED, ask(g, now += S, t + 1, 0));
		g.asked(now);
		long askedAt = now;
		// (stepping back and forth across the line while it comes asks no more)
		assertNull(ask(g, now += S, t - 5, 0));
		assertNull(ask(g, now += S, t + 5, 0));
		g.arrived();
		assertNull(ask(g, now += S, 0, 0), "the new field is round the player");
		// (and it asks again from the new middle, once the gap since the last ask has passed)
		assertNull(ask(g, askedAt + FarFollow.Gate.MIN_GAP_MS - 1, t + 1, 0), "not before the gap");
		assertEquals(FarFollow.Why.MOVED, ask(g, askedAt + FarFollow.Gate.MIN_GAP_MS, t + 1, 0));
	}

	@Test
	void anAskPastTheThresholdStaysAskedForUntilTheFieldComesOrThePlayerIsWellBack() {
		FarFollow.Gate g = settled(0);
		int t = FarFollow.threshold(RD);
		long now = 5 * S;
		assertEquals(FarFollow.Why.MOVED, ask(g, now, t + 10, 0));
		g.asked(now);
		g.refused(now); // (it will not come: left alone a minute)
		assertNull(ask(g, now + 30 * S, t + 10, 0));
		assertEquals(FarFollow.Why.MOVED, ask(g, now + FarFollow.Gate.REFUSED_MS, t + 10, 0), "still past the line after the minute: it asks again");
		// (a player who came back within half the threshold needs nothing, and a later step across the line is a new ask all the same)
		FarFollow.Gate h = settled(0);
		assertEquals(FarFollow.Why.MOVED, ask(h, now, t + 10, 0));
		h.asked(now);
		h.refused(now);
		assertNull(ask(h, now + FarFollow.Gate.REFUSED_MS, t / 2 - 1, 0), "back inside half: no more asking");
		assertNull(ask(h, now + FarFollow.Gate.REFUSED_MS + 30 * S, t - 1, 0), "and not before the line again");
		assertNotNull(ask(h, now + FarFollow.Gate.REFUSED_MS + 60 * S, t + 1, 0));
	}

	@Test
	void aSmallerRenderDistanceAsksOnceItHasSettledALargerOneNeverDoes() {
		FarFollow.Gate g = settled(0);
		int fieldRd = RD, hole = FarFollow.hole(RD, true);
		long now = 5 * S;
		// (the slider dragged down: each step a new value, nothing asked while it moves)
		assertNull(g.decide(now, true, true, 0, 0, fieldRd, hole, 10));
		assertNull(g.decide(now + S, true, true, 0, 0, fieldRd, hole, 9));
		assertNull(g.decide(now + 2 * S, true, true, 0, 0, fieldRd, hole, 8));
		assertEquals(FarFollow.Why.RD, g.decide(now + 2 * S + FarFollow.Gate.RD_SETTLE_MS, true, true, 0, 0, fieldRd, hole, 8));
		FarFollow.Gate up = settled(0);
		for (long t = 5 * S; t < 60 * S; t += S) {
			assertNull(up.decide(t, true, true, 10, 10, 8, FarFollow.hole(8, true), 16), "a larger render distance: the field covers more than it must");
		}
	}

	@Test
	void aFieldWithABigHoleIsReplacedAsSoonAsThePlayerWalksOffItsMiddle() {
		// (a strike's field has 48 blocks of slack: with the lead, any walking at all asks for one that follows)
		FarFollow.Gate g = settled(0);
		int strikeHole = RD * 16 - 48; // (an older server's strike field)
		assertNull(g.decide(5 * S, true, true, 0, 0, RD, strikeHole, RD));
		assertEquals(FarFollow.Why.RD, g.decide(6 * S + FarFollow.Gate.RD_SETTLE_MS, true, true, 20, 0, RD, strikeHole, RD));
	}

	@Test
	void aNewDimensionAsksAtOnceOnTheShortGap() {
		FarFollow.Gate g = settled(0);
		long now = 5 * S;
		assertEquals(FarFollow.Why.DIM, g.decide(now, true, false, 0, 0, RD, FarFollow.hole(RD, true), RD));
		g.asked(now);
		g.arrived();
		assertNull(g.decide(now + FarFollow.Gate.NEW_GAP_MS - 1, true, false, 0, 0, RD, FarFollow.hole(RD, true), RD));
		assertEquals(FarFollow.Why.DIM, g.decide(now + FarFollow.Gate.NEW_GAP_MS, true, false, 0, 0, RD, FarFollow.hole(RD, true), RD));
	}

	@Test
	void leavingAWorldForgetsEverything() {
		FarFollow.Gate g = settled(0);
		g.asked(5 * S);
		g.refused(5 * S);
		g.reset();
		assertFalse(g.inFlight());
		long t = 100 * S;
		assertNull(g.decide(t, false, false, 0, 0, 0, 0, RD), "the delay again");
		assertEquals(FarFollow.Why.JOIN, g.decide(t + FarFollow.Gate.JOIN_DELAY_MS, false, false, 0, 0, 0, 0, RD));
	}

	@Test
	void theGateIsFasterThanTheServersGap() {
		// (so a client that keeps its own gap never meets the server's, which drops an ask without an answer)
		assertTrue(FarFollow.Gate.NEW_GAP_MS * 1_000_000L > FarLimit.GAP_NS);
		assertTrue(FarFollow.Gate.MIN_GAP_MS >= FarFollow.Gate.NEW_GAP_MS);
	}
}
