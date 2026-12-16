package dev.orbital.farland;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/** What keeps FAR LAND: ALWAYS from swamping a server: a gap between a player's asks, one field in flight a player, a cap at once. */
class FarLimitTest {
	private static final long S = 1_000_000_000L;
	private final UUID a = UUID.randomUUID(), b = UUID.randomUUID();

	@Test
	void aPlayerAsksOnceAGap() {
		FarLimit l = new FarLimit(4 * S);
		assertEquals(FarLimit.Verdict.OK, l.check(a, 10 * S, false, false, 0, 2));
		l.took(a, 10 * S);
		assertEquals(FarLimit.Verdict.TOO_SOON, l.check(a, 10 * S + 3 * S, false, false, 0, 2));
		assertEquals(FarLimit.Verdict.OK, l.check(a, 14 * S, false, false, 0, 2));
		// (another player's own gap)
		assertEquals(FarLimit.Verdict.OK, l.check(b, 10 * S + 1, false, false, 0, 2));
	}

	@Test
	void onlyOneFieldInFlightAPlayer() {
		FarLimit l = new FarLimit(4 * S);
		assertEquals(FarLimit.Verdict.BUSY, l.check(a, 100 * S, true, false, 1, 2));
		assertEquals(FarLimit.Verdict.BUSY, l.check(a, 100 * S, true, true, 1, 2));
	}

	@Test
	void theCapIsOnFieldsMadeAtOnceAndASharedFieldCostsNothingMore() {
		FarLimit l = new FarLimit(4 * S);
		assertEquals(FarLimit.Verdict.OK, l.check(a, 100 * S, false, false, 1, 2));
		assertEquals(FarLimit.Verdict.CAPPED, l.check(a, 100 * S, false, false, 2, 2));
		assertEquals(FarLimit.Verdict.CAPPED, l.check(a, 100 * S, false, false, 9, 2));
		assertEquals(FarLimit.Verdict.OK, l.check(a, 100 * S, false, true, 2, 2), "the same place as one being made: shared");
		assertEquals(FarLimit.Verdict.OK, l.check(a, 100 * S, false, false, 50, 0), "0: no cap");
	}

	@Test
	void aPlayerWhoLeavesIsForgotten() {
		FarLimit l = new FarLimit(4 * S);
		l.took(a, 1);
		l.took(b, 1);
		assertEquals(2, l.tracked());
		l.forget(a);
		assertEquals(1, l.tracked());
		assertEquals(FarLimit.Verdict.OK, l.check(a, 2, false, false, 0, 2));
	}
}
