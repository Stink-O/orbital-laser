package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** OrFactsReader (package D): the facts read out of a table that fills in packets, each part once and again when it changes. */
class OrFactsReaderTest {
	private static void put(int[] table, int at, int[] words) {
		System.arraycopy(words, 0, table, at, words.length);
	}

	private static OrFacts.Land land(float v) {
		float[] base = new float[18], land = new float[54], q = new float[72], rest = new float[54];
		java.util.Arrays.fill(base, v);
		return new OrFacts.Land(base, land, q, rest);
	}

	@Test
	void aPartIsReadOnceWhenAllOfItIsInAndAgainWhenItChanges() {
		int[] table = new int[OrWords.FACTS_AT + OrWords.F_RUBBLE];
		OrFactsReader r = new OrFactsReader();
		assertTrue(r.poll(table).isEmpty(), "before the header: nothing");
		put(table, OrWords.FACTS_AT, OrFacts.header());
		assertTrue(r.poll(table).isEmpty(), "the header and no part");
		int[] w = land(-10f).encode();
		// (the part arrives in two packets: its first half, then the rest with the stamp)
		put(table, OrWords.FACTS_AT + OrWords.F_LAND, java.util.Arrays.copyOf(w, 100));
		assertTrue(r.poll(table).isEmpty(), "half a part is not a part");
		assertTrue(r.poll(table).isEmpty(), "and is not looked at again");
		put(table, OrWords.FACTS_AT + OrWords.F_LAND, w);
		List<OrFacts.Part> got = r.poll(table);
		assertEquals(1, got.size());
		assertEquals(OrFacts.Kind.LAND, got.get(0).kind());
		assertArrayEquals(w, got.get(0).encode());
		assertTrue(r.poll(table).isEmpty(), "once");
		put(table, OrWords.FACTS_AT + OrWords.F_LAND, land(-12f).encode());
		got = r.poll(table);
		assertEquals(1, got.size(), "the same part sent again with other numbers is read again");
		assertTrue(((OrFacts.Land) got.get(0)).base()[0] == -12f);
	}

	@Test
	void theRubbleComesInBatchesFromTheFirstNoneMissing() {
		int[] table = new int[OrWords.FACTS_AT + OrWords.F_RUBBLE + 3 * OrWords.CAP_RUBBLE];
		put(table, OrWords.FACTS_AT, OrFacts.header());
		OrFactsReader r = new OrFactsReader();
		int n = OrWords.BATCH_PIECES + 10;
		float[] pieces = new float[n * OrRender.Piece.STRIDE];
		for (int i = 0; i < pieces.length; i++) {
			pieces[i] = i * 0.5f;
		}
		List<OrFacts.Rubble> batches = OrFacts.split(pieces);
		assertEquals(2, batches.size());
		// (the second batch first: nothing to draw before the first)
		put(table, OrWords.FACTS_AT + OrWords.rubbleAt(1), batches.get(1).encode());
		assertTrue(r.poll(table).isEmpty(), "the rubble is not among the parts");
		assertEquals(0, r.rubble().length);
		put(table, OrWords.FACTS_AT + OrWords.rubbleAt(0), batches.get(0).encode());
		r.poll(table);
		assertArrayEquals(pieces, r.rubble());
		assertNull(r.rubble(), "given once");
		r.poll(table);
		assertNull(r.rubble(), "and not again while nothing changes");
	}
}
