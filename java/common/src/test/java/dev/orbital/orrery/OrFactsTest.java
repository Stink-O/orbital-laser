package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The facts' contract: each part written as words and read back is the same, in the block as the table holds it; a part half in, or
 * damaged, or missing, reads as not there; the rubble cut into batches comes back whole in order.
 */
class OrFactsTest {
	private static float[] ramp(int n, float from) {
		float[] f = new float[n];
		for (int i = 0; i < n; i++) {
			f[i] = from + i * 0.25f;
		}
		return f;
	}

	private static int[] ints(int n, int from) {
		int[] w = new int[n];
		for (int i = 0; i < n; i++) {
			w[i] = from * 31 + i * 7919;
		}
		return w;
	}

	/** Every kind of part, full size. */
	static List<OrFacts.Part> samples() {
		List<OrFacts.Part> out = new ArrayList<>();
		out.add(new OrFacts.Land(ramp(18, 1f), ramp(54, 2f), ramp(72, 3f), ramp(54, 4f)));
		out.add(new OrFacts.Gears(ramp(12, 5f)));
		int[] counts = new int[OrWords.ISLANDS];
		counts[0] = 2;
		counts[5] = 1;
		counts[17] = OrWords.KNOCKS_PER_ISLAND;
		int total = 3 + OrWords.KNOCKS_PER_ISLAND;
		out.add(new OrFacts.Knocks(counts, ramp(total * OrWords.KNOCK, 6f)));
		out.add(new OrFacts.Contacts(ramp(OrWords.CONTACTS_MAX * OrWords.CONTACT, 7f)));
		out.add(new OrFacts.Cracks(ramp(OrWords.SEGS_MAX * OrWords.SEG, 8f), ints(OrWords.MAP_WORDS, 9), ramp(OrWords.PUFFS_MAX * OrWords.PUFF, 10f)));
		out.add(new OrFacts.Shade(ramp(OrWords.ISLANDS * 3, 11f), ints(OrWords.SH_CELLS, 12)));
		out.add(new OrFacts.Rubble(0, ramp(OrWords.BATCH_PIECES * OrRender.Piece.STRIDE, 13f)));
		out.add(new OrFacts.Rubble(15, ramp(3 * OrRender.Piece.STRIDE, 14f)));
		return out;
	}

	/** The block as the server's Plan.Words would build it, each part at its place. */
	static int[] block(List<OrFacts.Part> parts, int base) {
		int[] words = new int[base + OrWords.FACTS_LEN];
		System.arraycopy(OrFacts.header(), 0, words, base, OrWords.HEADER_LEN);
		for (OrFacts.Part p : parts) {
			int[] w = p.encode();
			System.arraycopy(w, 0, words, base + p.at(), w.length);
		}
		return words;
	}

	@Test
	void everyPartComesBackAsItWentAtItsPlace() {
		List<OrFacts.Part> parts = samples();
		for (int base : new int[] {0, OrWords.FACTS_AT}) {
			int[] words = block(parts, base);
			assertTrue(OrFacts.headerOk(words, base));
			for (OrFacts.Part p : parts) {
				int index = p instanceof OrFacts.Rubble r ? r.batch() : 0;
				OrFacts.Part back = OrFacts.decode(words, base, p.kind(), index);
				assertNotNull(back, p.kind() + " " + index);
				assertArrayEquals(p.payload(), back.payload(), p.kind() + " " + index);
				assertEquals(p.at(), back.at());
				assertEquals(p.getClass(), back.getClass());
			}
		}
	}

	@Test
	void aPartNotYetInOrHalfInOrDamagedIsNotThere() {
		List<OrFacts.Part> parts = samples();
		int[] words = block(parts, OrWords.FACTS_AT);
		int base = OrWords.FACTS_AT;
		// (nothing sent: zeros)
		for (OrFacts.Kind k : OrFacts.Kind.values()) {
			assertNull(OrFacts.decode(new int[base + OrWords.FACTS_LEN], base, k, 0), k + " in an empty block");
		}
		assertNull(OrFacts.decode(null, base, OrFacts.Kind.LAND, 0));
		assertNull(OrFacts.decode(new int[10], base, OrFacts.Kind.LAND, 0), "a table that stops short of the block");
		assertFalse(OrFacts.headerOk(new int[base + 16], base));
		// (the stamp last, so one that has not come: a part whose words are in but not its stamp)
		int at = base + OrFacts.Kind.SHADE.at;
		int len = words[at];
		int saved = words[at + 1 + len];
		words[at + 1 + len] = 0;
		assertNull(OrFacts.decode(words, base, OrFacts.Kind.SHADE, 0));
		words[at + 1 + len] = saved;
		assertNotNull(OrFacts.decode(words, base, OrFacts.Kind.SHADE, 0));
		// (half in: the first words of a part sent again, the rest still the old)
		words[at + 100] ^= 1;
		assertNull(OrFacts.decode(words, base, OrFacts.Kind.SHADE, 0), "a word changed under its stamp");
		// (a length that cannot be)
		int[] bad = block(parts, base);
		bad[base + OrFacts.Kind.LAND.at] = 5;
		assertNull(OrFacts.decode(bad, base, OrFacts.Kind.LAND, 0));
		bad[base + OrFacts.Kind.LAND.at] = OrWords.CAP_LAND;
		assertNull(OrFacts.decode(bad, base, OrFacts.Kind.LAND, 0));
		bad[base + OrFacts.Kind.LAND.at] = -1;
		assertNull(OrFacts.decode(bad, base, OrFacts.Kind.LAND, 0));
	}

	@Test
	void aPartThatGrowsHasANewStampAndTheOldOneIsReplacedWhole() {
		OrFacts.Part a = new OrFacts.Contacts(ramp(3 * OrWords.CONTACT, 1f));
		OrFacts.Part b = new OrFacts.Contacts(ramp(4 * OrWords.CONTACT, 1f));
		int[] wa = a.encode(), wb = b.encode();
		assertTrue(wa[wa.length - 1] != wb[wb.length - 1], "a bigger set has another stamp");
		int[] words = new int[OrWords.FACTS_LEN];
		System.arraycopy(wa, 0, words, a.at(), wa.length);
		assertEquals(3, ((OrFacts.Contacts) OrFacts.decode(words, 0, OrFacts.Kind.CONTACTS, 0)).blows().length / OrWords.CONTACT);
		System.arraycopy(wb, 0, words, b.at(), wb.length);
		assertEquals(4, ((OrFacts.Contacts) OrFacts.decode(words, 0, OrFacts.Kind.CONTACTS, 0)).blows().length / OrWords.CONTACT);
	}

	@Test
	void aPartTooBigForItsRoomIsRefused() {
		assertThrows(IllegalStateException.class, () -> new OrFacts.Contacts(ramp((OrWords.CONTACTS_MAX + 40) * OrWords.CONTACT, 0f)).encode());
		assertThrows(IllegalArgumentException.class, () -> OrWords.rubbleAt(OrWords.RUBBLE_BATCHES));
	}

	@Test
	void theRubbleCutIntoBatchesComesBackWhole() {
		int n = OrWords.BATCH_PIECES * 2 + 123;
		float[] all = ramp(n * OrRender.Piece.STRIDE, 0.5f);
		List<OrFacts.Rubble> batches = OrFacts.split(all);
		assertEquals(3, batches.size());
		assertEquals(OrWords.BATCH_PIECES * OrRender.Piece.STRIDE, batches.get(0).pieces().length);
		assertEquals(123 * OrRender.Piece.STRIDE, batches.get(2).pieces().length);
		int[] words = new int[OrWords.FACTS_LEN];
		for (OrFacts.Rubble r : batches) {
			int[] w = r.encode();
			System.arraycopy(w, 0, words, r.at(), w.length);
		}
		List<OrFacts.Rubble> back = new ArrayList<>();
		for (int k = 0; k < OrWords.RUBBLE_BATCHES; k++) {
			OrFacts.Part p = OrFacts.decode(words, 0, OrFacts.Kind.RUBBLE, k);
			if (p == null) {
				break;
			}
			back.add((OrFacts.Rubble) p);
		}
		assertEquals(3, back.size());
		assertArrayEquals(all, OrFacts.pieces(back));
		assertEquals(0, OrFacts.split(new float[0]).size());
	}

	@Test
	void theBatchesHoldExactlyWhatTheEngineDraws() {
		assertEquals(OrRender.MAX_PIECES, OrWords.RUBBLE_BATCHES * OrWords.BATCH_PIECES);
	}
}
