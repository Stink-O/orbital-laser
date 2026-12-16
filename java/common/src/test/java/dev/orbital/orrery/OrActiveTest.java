package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * OrActive (job F1): what the pass's loops may skip, against the conditions the pass itself tests (orrery.wgsl's op_gather, op_picture:
 * {@code tau <= 0.0 || tau > X} on {@code time - landing}), on every frame of Horizon's golden dump (both seeds, every case): nothing the pass
 * would take is ever left out, and the block sits where the shader reads it.
 */
class OrActiveTest {
	static final Path GOLDEN37 = Path.of("tools/parity/orrery-golden/rust-orrery-golden-seed37.txt.gz");
	static final Path GOLDEN911 = Path.of("tools/parity/orrery-golden/rust-orrery-golden-seed911.txt.gz");
	static final Path POST = Path.of("common/src/client/resources/assets/orbitallaser/shaders/post");

	/** The table as the pass sees it at a golden frame: its words, zero-padded to the block's end. */
	private static int[] table(int[] pass) {
		return java.util.Arrays.copyOf(pass, OrActive.END);
	}

	private static float f(int[] w, int i) {
		return Float.intBitsToFloat(w[i]);
	}

	private static List<OrGoldenFile.Frame> frames() throws IOException {
		List<OrGoldenFile.Frame> out = new ArrayList<>();
		for (Path p : new Path[] {GOLDEN37, GOLDEN911}) {
			for (String name : new String[] {"pure", "near", "far", "close", "rider", "core", "noterrain"}) {
				OrGoldenFile.Case c;
				try {
					c = OrGoldenFile.read(p, name);
				} catch (IOException | RuntimeException e) {
					continue;
				}
				if (c != null) {
					out.addAll(c.frames);
				}
			}
		}
		assertTrue(out.size() >= 16, "the golden dumps' frames: " + out.size());
		return out;
	}

	@Test
	void theBlockLiesBetweenThePassAndItsFactsAndTheShaderReadsItThere() throws IOException {
		assertTrue(OrActive.AT > OrWords.LEN_AT && OrActive.END <= OrWords.FACTS_AT, "the block is in the gap between the pass's words and the facts");
		for (String f : new String[] {"orrery.fsh", "orrery_half.fsh", "orrery_join.fsh"}) {
			String fsh = Files.readString(POST.resolve(f));
			Matcher m = Pattern.compile("(?m)^const int OP_DER = (\\d+);").matcher(fsh);
			assertTrue(m.find(), f + " has no OP_DER");
			assertEquals(OrActive.AT, Integer.parseInt(m.group(1)), f + ": OP_DER is where OrActive writes");
			// (the shader reads the skip word of a loop at OP_DER + k, k as here)
			assertEquals(0, OrActive.SKIP_GATHER);
			assertEquals(1, OrActive.SKIP_FLASH);
			assertEquals(2, OrActive.SKIP_DUST);
			assertEquals(3, OrActive.SKIP_THROW);
			assertEquals(4, OrActive.SKIP_SPARKS);
			// (the whole pass has every loop; its half-size stage only the clouds' (0), its join the others)
			for (int k = 0; k < 5; k++) {
				boolean has = fsh.contains("op_skip(" + k + ")");
				boolean should = f.equals("orrery.fsh") || (f.equals("orrery_half.fsh") ? k == 0 : k > 0);
				assertEquals(should, has, f + (should ? " reads" : " does not read") + " skip word " + k);
			}
		}
	}

	@Test
	void nothingThePassWouldTakeIsLeftOut() throws IOException {
		int skippedSomething = 0;
		for (OrGoldenFile.Frame fr : frames()) {
			int[] w = table(fr.pass());
			float t = fr.t();
			int[] range = new int[2];
			assertSame(w, OrActive.write(w, t, range), "a table long enough is written in place");
			// the islands: the pass's windows, one loop at a time
			for (int i = 0; i < OrWords.ISLANDS; i++) {
				float tau = t - f(w, OrWords.LAND_AT + OrWords.LAND * i + 3);
				boolean big = i == 0;
				check(w, OrActive.SKIP_GATHER, i, i > 0 && !(tau <= 0.0f || tau > 8.5f), "gather", t);
				check(w, OrActive.SKIP_FLASH, i, !(tau <= 0.0f || tau > 2.0f), "flash", t);
				check(w, OrActive.SKIP_DUST, i, !(tau <= 0.0f || tau > (big ? 14.2f : 9.0f)), "dust", t);
				check(w, OrActive.SKIP_THROW, i, !(tau <= 0.0f || tau > (big ? 4.8f : 2.5f)), "throw", t);
				skippedSomething += (w[OrActive.AT + OrActive.SKIP_DUST] >>> i & 1) != 0 ? 1 : 0;
			}
			for (int j = 0; j < OrWords.SPARKS_MAX; j++) {
				float s = f(w, OrWords.SPARK_AT + OrWords.SPARK * j + 3);
				if (!(s <= 0.01f)) {
					assertEquals(0, w[OrActive.AT + OrActive.SKIP_SPARKS] >>> j & 1, "a grinding place the pass draws (" + s + ") is not skipped at " + t + " s");
				}
			}
			// the same table again changes nothing, and says so
			int[] again = new int[2];
			OrActive.write(w, t, again);
			assertEquals(0, again[1] - again[0], "writing the same frame twice changes no word");
		}
		assertTrue(skippedSomething > 0, "and islands to skip");
	}

	/** Whether the pass takes island `i` in this loop (`takes`): its skip bit must then be 0. */
	private static void check(int[] w, int k, int i, boolean takes, String loop, float t) {
		if (takes) {
			assertEquals(0, w[OrActive.AT + k] >>> i & 1, "island " + i + " is taken by the pass's " + loop + " loop at " + t + " s and must not be skipped");
		}
	}

	@Test
	void aTableTooShortIsGrownAndTheRangeSaysWhatChanged() {
		int[] w = new int[OrWords.PASS_LEN];
		for (int i = 0; i < OrWords.ISLANDS; i++) {
			w[OrWords.LAND_AT + OrWords.LAND * i + 3] = Float.floatToIntBits(30f + i);
		}
		int[] range = new int[2];
		int[] g = OrActive.write(w, 10.5f, range);
		assertTrue(g != w && g.length == OrActive.END, "a short table is copied to the block's end");
		assertEquals((1 << OrWords.ISLANDS) - 1, g[OrActive.AT + OrActive.SKIP_DUST], "no island has landed: all skipped");
		assertEquals(OrActive.AT, range[0]);
		int[] none = OrActive.write(g, 10.5f, range);
		assertSame(g, none);
		assertEquals(range[0], range[1], "nothing changed the second time");
		// at 30.5 s the first island is in every window
		OrActive.write(g, 30.5f, range);
		assertEquals(0, g[OrActive.AT + OrActive.SKIP_DUST] & 1, "island 0 is on in the dust's loop");
		assertEquals(0, g[OrActive.AT + OrActive.SKIP_THROW] & 1, "and in what it throws");
		assertEquals(1, g[OrActive.AT + OrActive.SKIP_GATHER] & 1, "but not in the clouds' (the pass makes none for the great one)");
		assertNotNull(g);
	}
}
