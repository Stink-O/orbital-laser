package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * OrTable (package D): the table the pass reads, its length rule and its changed range, against Horizon's golden {@code pass_data}
 * ({@code tools/parity/orrery-golden}: the {@code pure} case of seed 37 at sixteen strike seconds), plus the end-to-end comparison
 * of {@code OrGeo.passWords} with the same golden, which waits for package A's geometry (skipped, saying so, until
 * {@code OrGeo.of} is written) and then holds A's words to the Rust's within a few ulps.
 */
class OrTableTest {
	static final Path GOLDEN = Path.of("tools/parity/orrery-golden/rust-orrery-golden-seed37.txt.gz");

	private static OrGoldenFile.Case pure() throws IOException {
		OrGoldenFile.Case c = OrGoldenFile.read(GOLDEN, "pure");
		assertNotNull(c, "the golden dump has no pure case");
		assertEquals(16, c.frames.size(), "the golden's strike seconds");
		return c;
	}

	/** The golden frame's pass as the source of the words, by the clock it was taken at. */
	private static OrTable.Source golden(OrGoldenFile.Case c) {
		return t -> c.at(t).pass();
	}

	@Test
	void theGoldenWordsGoInAndTheLengthIsTheRusts() throws IOException {
		OrGoldenFile.Case c = pure();
		OrTable.Source src = golden(c);
		int[] words = null;
		int[] ch = new int[3];
		boolean sawShort = false, sawFull = false;
		for (OrGoldenFile.Frame f : c.frames) {
			int[] prev = words == null ? new int[OrWords.PASS_LEN] : words.clone();
			words = OrTable.write(src, words, f.t(), ch);
			assertEquals(f.pass().length, ch[OrTable.LENGTH], "the pass's length at " + f.t() + " s is the Rust's pass_data length");
			sawShort |= f.pass().length < OrWords.PASS_LEN;
			sawFull |= f.pass().length == OrWords.PASS_LEN;
			for (int i = 0; i < f.pass().length; i++) {
				assertEquals(f.pass()[i], words[i], "word " + i + " at " + f.t() + " s");
			}
			for (int i = f.pass().length; i < OrWords.PASS_LEN; i++) {
				assertEquals(0, words[i], "word " + i + " past the length is 0 at " + f.t() + " s");
			}
			// the range it says changed holds every word that differs from the table before it, and starts and ends on one
			int lo = Integer.MAX_VALUE, hi = 0;
			for (int i = 0; i < OrWords.PASS_LEN; i++) {
				if (prev[i] != words[i]) {
					lo = Math.min(lo, i);
					hi = i + 1;
				}
			}
			assertEquals(hi == 0 ? 0 : lo, ch[0], "the first changed word at " + f.t() + " s");
			assertEquals(hi, ch[1], "one past the last changed word at " + f.t() + " s");
		}
		assertTrue(sawShort && sawFull, "the golden has frames shorter than the pass's words (before the shade, or 508) and full ones");
	}

	@Test
	void theSameFrameAgainChangesNothingAndTheFactsAreLeftAlone() throws IOException {
		OrGoldenFile.Case c = pure();
		OrTable.Source src = golden(c);
		int[] table = new int[OrWords.FACTS_AT + OrWords.F_LAND + 300];
		int[] header = OrFacts.header();
		System.arraycopy(header, 0, table, OrWords.FACTS_AT, header.length);
		for (int i = 0; i < 300; i++) {
			table[OrWords.FACTS_AT + OrWords.F_LAND + i] = 0x1000 + i;
		}
		int[] facts = Arrays.copyOfRange(table, OrWords.FACTS_AT, table.length);
		int[] ch = new int[3];
		int[] out = OrTable.write(src, table, 24f, ch);
		assertSame(table, out, "a table that is long enough is written in place");
		assertTrue(ch[1] > ch[0]);
		assertArrayEquals(facts, Arrays.copyOfRange(out, OrWords.FACTS_AT, out.length), "nothing past the pass's words is touched");
		out = OrTable.write(src, out, 24f, ch);
		assertEquals(0, ch[0]);
		assertEquals(0, ch[1], "the same frame again: nothing changed");
		assertEquals(c.at(24f).pass().length, ch[OrTable.LENGTH]);
	}

	@Test
	void aShorterPassZeroesWhatTheLongerOneWroteAndAShortTableGrows() throws IOException {
		OrGoldenFile.Case c = pure();
		OrTable.Source src = golden(c);
		int[] ch = new int[3];
		int[] full = OrTable.write(src, new int[40], 24f, ch);
		assertEquals(OrWords.PASS_LEN, full.length, "a table shorter than the pass's words is grown to them");
		assertEquals(OrWords.PASS_LEN, ch[OrTable.LENGTH]);
		// (the cracks' words and the machine's go, the length falls to 508: 1.0 s in the golden)
		int[] shorter = OrTable.write(src, full, 1f, ch);
		assertSame(full, shorter);
		assertEquals(508, ch[OrTable.LENGTH]);
		for (int i = 508; i < OrWords.PASS_LEN; i++) {
			assertEquals(0, shorter[i], "word " + i);
		}
		assertTrue(ch[1] > OrWords.MC_AT, "the range reaches into the machine's solids, which were wiped");
	}

	@Test
	void aTableWithNoWordsYetGetsThePassesAndAShortLengthArrayIsFine() throws IOException {
		int[] ch = new int[2]; // (no room for the length: allowed)
		int[] t = OrTable.write(t0 -> new int[] {1, 2, 3}, null, 0f, ch);
		assertEquals(OrWords.PASS_LEN, t.length);
		assertEquals(1, t[0]);
		assertEquals(0, ch[0]);
		assertEquals(3, ch[1]);
		assertThrows(IllegalStateException.class, () -> OrTable.write(t0 -> new int[OrWords.PASS_LEN + 1], null, 0f, new int[3]));
	}

	// ---- OrGeo.passWords through OrTable against the golden's pure case -------------------------------------------------------------------

	/** The distance between two floats in steps of the last place (0 for equal, including both zero). */
	static long ulps(float a, float b) {
		if (a == b) {
			return 0;
		}
		if (Float.isNaN(a) || Float.isNaN(b)) {
			return Long.MAX_VALUE;
		}
		int x = Float.floatToIntBits(a), y = Float.floatToIntBits(b);
		long ox = x < 0 ? 0x80000000L - (x & 0x7fffffffL) : 0x80000000L + x;
		long oy = y < 0 ? 0x80000000L - (y & 0x7fffffffL) : 0x80000000L + y;
		return Math.abs(ox - oy);
	}

	@Test
	void theGeosPassWordsAreTheGoldensWithinAFewUlps() throws IOException {
		OrGoldenFile.Case c = pure();
		OrGeo geo = OrGeo.of(new int[] {c.origin[0], c.origin[1] - 1, c.origin[2]}, c.player, (float) c.seed, c.terrain);
		// (package B's machine is not written: its words stay zero; what the geometry makes of the rest is held to the Rust's)
		boolean standIn = OrStandIn.install(geo);
		int[] words = null;
		int[] ch = new int[3];
		StringBuilder bad = new StringBuilder();
		int compared = 0;
		for (OrGoldenFile.Frame f : c.frames) {
			words = OrTable.write(geo, words, f.t(), ch);
			int len = ch[OrTable.LENGTH];
			for (int i = 0; i < Math.min(len, f.pass().length) && i < OrWords.SH_POSE_AT; i++) {
				if (i >= OrWords.EVENT_AT && i < OrWords.MOON_AT || i >= OrWords.SPARK_AT && i < OrWords.PUFF_AT) {
					continue; // (the machine's blows and sparks)
				}
				boolean packed = i >= OrWords.MAP_AT && i < OrWords.MAP_END;
				compared++;
				if (words[i] != f.pass()[i] && (packed || ulps(Float.intBitsToFloat(words[i]), Float.intBitsToFloat(f.pass()[i])) > 4)) {
					if (standIn && i >= OrWords.ISLAND_AT && i < OrWords.ISLAND_AT + OrWords.ISLAND
							&& Math.abs(Float.intBitsToFloat(words[i]) - Float.intBitsToFloat(f.pass()[i])) < 1e-3f) {
						continue; // (island 0's yaw is the machine's cog's turn, 0 with the stand-in)
					}
					if (bad.length() < 600) {
						bad.append(String.format("t=%s: word %d is %s (%08x), the Rust's %s (%08x)%n", f.t(), i, Float.intBitsToFloat(words[i]), words[i],
								Float.intBitsToFloat(f.pass()[i]), f.pass()[i]));
					}
				}
			}
		}
		assertTrue(compared > 5000, "words compared: " + compared);
		assertEquals("", bad.toString(), "OrGeo.passWords against the golden pass_data of the pure case");
	}
}
