package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The client's way to the pass's words (package D, the same calls {@code OrClient} makes, without the game): the golden's facts as the
 * table words a server would send ({@code OrFacts}), read out of the table by {@code OrFactsReader}, given to a real {@code OrGeo}
 * ({@code apply}), and the pass's words written by {@code OrTable.write}; against the golden's {@code pass_data} of Horizon's {@code near}
 * case at its sixteen strike seconds. Compared: every word the geometry produces from the facts (the islands, the lands, the sky's three
 * words, the dust, the cracks'), to a few ulps (the floats) or exactly (the packed words). Not compared, and why: the clockwork's blows
 * and places it grinds and its solids (package B: {@code OrStandIn} leaves them zero), the islands' shadow poses and map (package B's
 * {@code OrShadow}; the golden has the map but not each island's reach, so no SHADE fact is made), and the contacts' blows (not in the golden).
 */
class OrClientPathTest {
	private static boolean packed(int i) {
		return i >= OrWords.MAP_AT && i < OrWords.MAP_END;
	}

	@Test
	void theFactsComeThroughTheTableAndTheWordsAreTheGoldens() throws IOException {
		OrGoldenFile.Case c = OrGoldenFile.read(OrTableTest.GOLDEN, "near");
		assertNotNull(c);
		OrGeo geo = OrGeo.of(new int[] {c.origin[0], c.origin[1] - 1, c.origin[2]}, c.player, (float) c.seed, c.terrain);
		geo.sky = c.sky.clone();
		boolean standIn = OrStandIn.install(geo);

		// (what the server sends: the header, then each part where OrWords says, as words of the table)
		int[] table = new int[OrWords.FACTS_AT + OrWords.F_RUBBLE];
		System.arraycopy(OrFacts.header(), 0, table, OrWords.FACTS_AT, OrWords.HEADER_LEN);
		List<OrFacts.Part> sent = c.facts();
		assertTrue(sent.size() >= 3, "the golden's facts: land, knocks, cracks" + (sent.size() > 3 ? ", gears" : ""));
		for (OrFacts.Part p : sent) {
			int[] w = p.encode();
			System.arraycopy(w, 0, table, OrWords.FACTS_AT + p.at(), w.length);
		}
		OrFactsReader reader = new OrFactsReader();
		List<OrFacts.Part> got = reader.poll(table);
		assertEquals(sent.size(), got.size(), "every part sent is read, once");
		assertTrue(reader.poll(table).isEmpty(), "and not again");
		for (OrFacts.Part p : got) {
			geo.apply(p);
		}
		geo.noteEvents();

		int[] words = table;
		int[] ch = new int[3];
		int compared = 0;
		long worst = 0;
		StringBuilder bad = new StringBuilder();
		for (OrGoldenFile.Frame f : c.frames) {
			words = OrTable.write(geo, words, f.t(), ch);
			int len = ch[OrTable.LENGTH];
			if (f.pass().length == OrWords.PASS_LEN) {
				assertEquals(OrWords.PASS_LEN, len, "the length at " + f.t() + " s: the golden's is the whole pass");
			}
			assertFalse(len > f.pass().length, "at " + f.t() + " s the client's pass is longer (" + len + ") than the golden's (" + f.pass().length + ")");
			for (int i = 0; i < Math.min(len, OrWords.SH_POSE_AT); i++) {
				if (i >= OrWords.EVENT_AT && i < OrWords.MOON_AT || i >= OrWords.SPARK_AT && i < OrWords.PUFF_AT) {
					continue; // (the machine's: package B)
				}
				if (i >= OrWords.MAP_END) {
					continue;
				}
				int a = words[i], b = f.pass()[i];
				compared++;
				if (a == b) {
					continue;
				}
				// (island 0's turn is the machine's cog's: with the stand-in its yaw is 0, which moves its up vector by a hair; held to 1e-3 of a block)
				if (standIn && i >= OrWords.ISLAND_AT && i < OrWords.ISLAND_AT + OrWords.ISLAND && Math.abs(Float.intBitsToFloat(a) - Float.intBitsToFloat(b)) < 1e-3f) {
					continue;
				}
				long u = packed(i) ? Long.MAX_VALUE : OrTableTest.ulps(Float.intBitsToFloat(a), Float.intBitsToFloat(b));
				worst = Math.max(worst, packed(i) ? 0 : u);
				if (u > 4 && bad.length() < 900) {
					bad.append(String.format("t=%s word %d: %s (%08x), the Rust's %s (%08x)%n", f.t(), i, Float.intBitsToFloat(a), a, Float.intBitsToFloat(b), b));
				}
			}
			// (nothing past the pass's words is the facts' or anyone's but the table's own: the facts are where they were)
			assertEquals(table[OrWords.FACTS_AT], OrWords.MAGIC);
		}
		System.out.println("OrClientPathTest: " + compared + " words compared (the machine's and the shadows' left out: stand-in " + standIn + "), worst " + worst + " ulps");
		assertEquals("", bad.toString(), "words that differ from the golden's pass_data");
		assertTrue(compared > 20_000, "words compared: " + compared);
	}
}
