package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.world.edit.Spans;
import org.junit.jupiter.api.Test;

/**
 * {@code Blocks.clearToAir} (the Rust's {@code clear_to_air}): a run that would fill a player is split, air where they are and the run's
 * own block under and over; the split's arithmetic, {@code Spans.airSpans} (the engine, {@code ActiveEdit}, makes the runs it gives).
 */
class ClearToAirTest {
	private static final double NOBODY = Double.NaN;

	@Test
	void aPlayerStandingInARunGetsAirForTheirBodyAndHeadroom() {
		// (feet at 70.4 in column (5, 7): blocks 70, 71 and 72)
		double[] feet = {5.5, 70.4, 7.5};
		assertArrayEquals(new int[] {70, 72}, Spans.airSpans(5, 7, 60, 90, feet));
		// (a run that ends inside them: only the part that is there)
		assertArrayEquals(new int[] {70, 71}, Spans.airSpans(5, 7, 60, 71, feet));
		assertArrayEquals(new int[] {71, 72}, Spans.airSpans(5, 7, 71, 90, feet));
		// (above them, below them, or in another column: none)
		assertArrayEquals(new int[0], Spans.airSpans(5, 7, 73, 90, feet));
		assertArrayEquals(new int[0], Spans.airSpans(5, 7, 60, 69, feet));
		assertArrayEquals(new int[0], Spans.airSpans(9, 7, 60, 90, feet));
	}

	@Test
	void theColumnsTheirBoxReaches() {
		// (0.3 out from their middle: standing at 5.9 they are over columns 5 and 6, at 5.5 over 5 only)
		assertArrayEquals(new int[] {70, 72}, Spans.airSpans(6, 7, 60, 90, new double[] {5.9, 70.0, 7.5}));
		assertArrayEquals(new int[] {70, 72}, Spans.airSpans(5, 7, 60, 90, new double[] {5.9, 70.0, 7.5}));
		assertArrayEquals(new int[0], Spans.airSpans(6, 7, 60, 90, new double[] {5.5, 70.0, 7.5}));
	}

	@Test
	void severalPlayersAndSpectators() {
		double[] feet = {5.5, 70.0, 7.5, 5.5, 72.0, 7.5, 5.5, 80.0, 7.5, NOBODY, 65.0, 7.5};
		// (the first two touch and are one; the third stands apart; the spectator is no one)
		assertArrayEquals(new int[] {70, 74, 80, 82}, Spans.airSpans(5, 7, 60, 90, feet));
		assertEquals(0, Spans.airSpans(5, 7, 60, 90, new double[] {NOBODY, 65.0, 7.5}).length);
		assertEquals(0, Spans.airSpans(5, 7, 60, 90, new double[0]).length);
	}

	@Test
	void theFlagTravelsWithTheEdit() {
		Blocks b = new Blocks();
		b.clearOfPlayer = true;
		b.clearToAir = true;
		b.run(1, 2, 3, 4, "minecraft:stone");
		Blocks like = b.like();
		assertTrue(like.clearOfPlayer && like.clearToAir, "a split edit keeps it");
		assertTrue(b.splitBy((x, z) -> 1.0f).get(0).blocks().clearToAir);
		assertTrue(!new Blocks().like().clearToAir);
	}
}
