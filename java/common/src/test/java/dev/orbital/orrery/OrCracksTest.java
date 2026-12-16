package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The Orrery's cracks (OrCracks, package C) against Horizon's golden dumps: the walk over a real {@code OrGeo} (the islands'
 * {@code cell2} and seeds are package A's, bit-exact to the golden) gives the pass's cracks map (2,257 packed words, word 1880 on) and
 * its splits (up to 128 of 8 floats: word 832 on) exactly as Horizon's {@code pass_data} has them, for both seeds (37 and 911) and the
 * three played cases of each ({@code near}, {@code rider}, {@code core}: the fracture is the same wherever the player stands, so the
 * three of a seed agree, and the two seeds differ). And the lip of the crack: the dust the heaves knock out of it (the golden's
 * {@code puff} lines, worked out by {@code OrGeo.setCracks} from {@code Cracks.lip}) is the golden's, to the bit.
 *
 * <p>Not covered: {@code Cracks.cutAt} and {@code arrive} (the real cracks' cut order; the golden has the arrive times only as the map's
 * bytes, which {@code words} is, and the cut is package A's stamps), and {@code owner} and {@code edge} (the shadows' map is made from
 * them: package B's, and the golden has the map but not its inputs) beyond their sanity here.
 */
class OrCracksTest {
	static final Path GOLDEN_37 = Path.of("tools/parity/orrery-golden/rust-orrery-golden-seed37.txt.gz");
	static final Path GOLDEN_911 = Path.of("tools/parity/orrery-golden/rust-orrery-golden-seed911.txt.gz");
	static final String[] CASES = {"near", "rider", "core"};

	/** A geo as a client of the golden's case has it, without the cracks (the walk makes those). */
	static OrGeo geoOf(OrGoldenFile.Case c) {
		OrGeo g = OrGeo.of(new int[] {c.origin[0], c.origin[1] - 1, c.origin[2]}, c.player, (float) c.seed, c.terrain);
		for (OrFacts.Part p : c.facts()) {
			if (!(p instanceof OrFacts.Cracks)) {
				g.apply(p);
			}
		}
		return g;
	}

	static OrCracks.Cracks walk(OrGeo g) {
		OrCracks.Walk w = new OrCracks.Walk();
		for (int part = 0; part < OrCracks.PARTS; part++) {
			w.part(g, part);
		}
		return w.finish(g);
	}

	private static OrFacts.Cracks golden(OrGoldenFile.Case c) {
		for (OrFacts.Part p : c.facts()) {
			if (p instanceof OrFacts.Cracks k) {
				return k;
			}
		}
		throw new AssertionError("the golden's case " + c.name + " has no frame with the cracks' words");
	}

	@Test
	void theWalkIsHorizonsPassWordsForBothSeedsAndEveryPlayedCase() throws IOException {
		int[] seeds = {37, 911};
		int checked = 0;
		int[][] firstWords = new int[2][];
		for (int s = 0; s < 2; s++) {
			Path file = s == 0 ? GOLDEN_37 : GOLDEN_911;
			for (String name : CASES) {
				OrGoldenFile.Case c = OrGoldenFile.read(file, name);
				assertNotNull(c, name);
				assertEquals(seeds[s], c.seed);
				OrFacts.Cracks want = golden(c);
				OrGeo g = geoOf(c);
				OrCracks.Cracks got = walk(g);
				assertEquals(OrWords.MAP_WORDS, got.words.length);
				assertArrayEquals(want.map(), got.words, "seed " + seeds[s] + " " + name + ": the cracks' map (when the fracture reaches each column)");
				assertEquals(want.segs().length, got.segs.length, "seed " + seeds[s] + " " + name + ": the number of splits");
				for (int i = 0; i < got.segs.length; i++) {
					assertEquals(Float.floatToRawIntBits(want.segs()[i]), Float.floatToRawIntBits(got.segs[i]),
							"seed " + seeds[s] + " " + name + ": split float " + i + " (" + want.segs()[i] + " against " + got.segs[i] + ")");
				}
				assertTrue(got.segs.length >= 5 * OrCracks.SEG && got.segs.length <= OrCracks.SEGS * OrCracks.SEG, "the splits: " + got.segs.length / OrCracks.SEG);
				// the dust the heaves knock out of the lips: setCracks's, from Cracks.lip
				g.setCracks(got);
				assertEquals(c.puffs.size() * OrWords.PUFF, g.puffs.length, "seed " + seeds[s] + " " + name + ": the dust's count");
				for (int i = 0; i < c.puffs.size(); i++) {
					for (int k = 0; k < OrWords.PUFF; k++) {
						assertEquals(Float.floatToRawIntBits(c.puffs.get(i)[k]), Float.floatToRawIntBits(g.puffs[i * OrWords.PUFF + k]),
								"seed " + seeds[s] + " " + name + ": puff " + i + " float " + k);
					}
				}
				assertTrue(c.puffs.size() > 10, "the golden has dust to check: " + c.puffs.size());
				if (name.equals("near")) {
					firstWords[s] = got.words;
				} else {
					assertArrayEquals(firstWords[s], got.words, "the fracture is the same wherever the player stands");
				}
				checked++;
			}
		}
		assertEquals(6, checked);
		assertTrue(!java.util.Arrays.equals(firstWords[0], firstWords[1]), "the two seeds break differently");
	}

	@Test
	void theWalkSeesTheIslandsAndTheServersMethodsAreTheServers() throws IOException {
		OrGoldenFile.Case c = OrGoldenFile.read(GOLDEN_37, "near");
		OrGeo g = geoOf(c);
		OrCracks.Cracks cr = walk(g);
		// (the grid: every other column, the middle's own island 0)
		assertEquals(OrCracks.SIDE * OrCracks.SIDE, cr.owner.length);
		int mid = OrCracks.index(0, 0);
		assertEquals(0, cr.owner[mid] & 0xFF, "the middle column is the first island's");
		assertEquals(0, OrCracks.column(mid)[0]);
		assertEquals(255, cr.owner[OrCracks.index(-OrCracks.HALF, -OrCracks.HALF)] & 0xFF, "a corner of the grid is outside the disc");
		// (the fracture reaches the middle first and the rest of the disc by TO; a column cut just after it, between the cut's bounds)
		assertTrue(cr.arrive(0, 0) <= OrCracks.FROM + 0.01f, "the fracture starts at the middle: " + cr.arrive(0, 0));
		for (int x = -80; x <= 80; x += 7) {
			for (int z = -80; z <= 80; z += 7) {
				float a = cr.arrive(x, z), cut = cr.cutAt(x, z);
				assertTrue(a >= OrCracks.FROM - 1e-4f && a <= OrCracks.TO + 1e-4f, "arrive " + a);
				assertTrue(cut >= OrCracks.CUT_FROM && cut <= OrCracks.CUT_TO && cut >= Math.min(a + 0.15f, OrCracks.CUT_TO) - 1e-4f, "cut " + cut + " after arrive " + a);
			}
		}
		assertEquals(OrCracks.TO, cr.arrive(500, 0), "outside the grid: the last of it");
		// (a lip is where the ground under the way out is a crack, five to forty blocks out, or the eighteen-block fallback)
		float[] lip = cr.lip(g.seeds[7], 0.0f);
		assertTrue(lip[0] > g.seeds[7][0] + 4.9f && lip[0] < g.seeds[7][0] + 40.1f && lip[1] == g.seeds[7][1], "lip " + java.util.Arrays.toString(lip));
		// (a client's cracks have what the pass reads and nothing of the walk)
		OrCracks.Cracks client = OrCracks.Cracks.ofFacts(cr.segs, cr.words);
		assertArrayEquals(cr.words, client.words);
		assertThrows(IllegalStateException.class, () -> client.lip(new float[] {0.0f, 0.0f}, 1.0f));
		assertThrows(IllegalStateException.class, () -> client.arrive(0, 0));
		assertThrows(IllegalStateException.class, () -> client.cutAt(0, 0));
	}

	@Test
	void theGridIsTheWalks() {
		assertEquals(95, OrCracks.SIDE);
		assertEquals(94, OrCracks.HALF);
		for (int i : List.of(0, 1, 94, 95, 4512, 9024)) {
			int[] c = OrCracks.column(i);
			assertEquals(i, OrCracks.index(c[0], c[1]));
		}
		assertEquals(-1, OrCracks.index(95, 0));
		assertEquals(OrCracks.index(2, 0), OrCracks.index(1, 0), "an odd column takes the one above");
		assertEquals(OrCracks.index(0, 0), OrCracks.index(-1, 0));
	}
}
