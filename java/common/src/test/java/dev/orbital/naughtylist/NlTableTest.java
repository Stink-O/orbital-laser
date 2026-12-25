package dev.orbital.naughtylist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** The pass's table: its words in the shader's places, and what they say where the shader looks. */
class NlTableTest {
	private static final float SEED = 37f;

	private static String pass() throws Exception {
		for (Path p = Path.of("").toAbsolutePath(); p != null; p = p.getParent()) {
			Path f = p.resolve("mod/shaders/naughtylist.wgsl");
			if (Files.exists(f)) {
				return Files.readString(f);
			}
		}
		throw new IllegalStateException("no mod/shaders/naughtylist.wgsl above " + Path.of("").toAbsolutePath());
	}

	private static double constant(String src, String name) {
		Matcher m = Pattern.compile("const " + name + ": \\w+ = ([-0-9.]+)u?;").matcher(src);
		assertTrue(m.find(), "the pass has no " + name);
		return Double.parseDouble(m.group(1));
	}

	private static float at(int[] w, int i) {
		return Float.intBitsToFloat(w[i]);
	}

	@Test
	void passKeepsTheClockAndTheWords() throws Exception {
		String s = pass();
		Object[][] same = {{"NL_LEN", NlClock.LEN}, {"NL_MOON_IN", NlClock.MOON_IN}, {"NL_MOON_UP", NlClock.MOON_UP}, {"NL_DROP", NlClock.DROP}, {"NL_HIT", NlClock.HIT}, {"NL_BURST", NlClock.BURST}, {"NL_STAR", NlClock.STAR},
				{"NL_TREE_H", NlClock.TREE_H}, {"NL_STAR_Y", NlTree.STAR_Y + 0.5}, {"NL_ARM", NlClock.ARM}, {"NL_V", NlClock.SOUND}, {"NL_G", NlDebris.G}, {"NL_THROWS", NlClock.THROWS.length},
				{"NL_DUD", NlClock.DUD}, {"NL_SLEIGH", NlWords.SLEIGH}, {"NL_LAST", NlWords.LAST}, {"NL_STARW", NlWords.STARW}, {"NL_BEAM", NlWords.BEAM},
				{"NL_BEAM_W", NlWords.BEAM_W}, {"NL_THROWN", NlWords.THROWN}, {"NL_THROW_Y", NlWords.THROW_Y}, {"NL_TRAIL", NlWords.TRAIL}, {"NL_TRAIL_W", NlWords.TRAIL_W},
				{"NL_TRAILS", NlWords.TRAILS}, {"PL_HF", NlTable.HF}, {"NL_WAY", NlTable.WAY}, {"NL_FALL", NlTable.FALL}, {"NL_CUT", NlTable.CUT}, {"NL_CUT_W", NlTable.CUT_W},
				{"NL_CUTS", NlTable.CUTS}, {"NL_ORN", NlTable.ORN}, {"NL_ORNS", NlTable.ORNS}, {"NL_DB", NlTable.DB}, {"NL_DW", NlTable.DB_W}, {"NL_DEBRIS", NlTable.DEBRIS},
				{"NL_CLUMP", NlTable.CLUMP}, {"NL_CLUMPS", NlTable.CLUMPS}, {"NL_DC", NlTable.DC}, {"NL_DC_W", NlTable.DC_W},
				{"NL_THR", NlTable.THR}, {"NL_FROST", NlWords.FROST}, {"NL_FROST_W", NlFrost.W}, {"NL_FROST_H", NlFrost.H}, {"NL_GLINT", NlClock.GLINT},
				{"NL_SNOWLIT", NlWords.SNOWLIT}, {"NL_SNOWHAZE", NlWords.SNOWHAZE}, {"NL_CAME", NlWords.CAME}, {"NL_CHUNKS", NlWords.CHUNKS}, {"NL_CAME_T0", NlWords.CAME_T0}, {"NL_CAME_DT", NlWords.CAME_DT}, {"NL_SNOW_R", NlSnow.REACH},
				{"NL_NEAR_G0", NlNear.G0}, {"NL_NEAR_STEP", NlNear.STEP}, {"NL_NEAR_TRAIL", NlNear.TRAIL_ALL}, {"NL_NEAR_SIX", NlNear.TRAIL_BALL}, {"NL_NEAR_NODE", NlNear.NODE},
				{"NL_NEAR_SMOKING", NlNear.SMOKING}, {"NL_NEAR_FOUR", NlNear.BITS}, {"NL_NEAR_CLUMP", NlNear.CLUMP}, {"NL_NEAR_BIT", NlNear.BIT}};
		for (Object[] e : same) {
			assertEquals(((Number) e[1]).doubleValue(), constant(s, (String) e[0]), 1e-3, (String) e[0]);
		}
		assertTrue(NlWords.THROWN + NlWords.THROWN_W * NlClock.THROWS.length <= NlWords.SNOWLIT && NlWords.SNOWLIT + 3 <= NlWords.SNOWHAZE && NlWords.SNOWHAZE + 2 + NlWords.HAZE_AT.length <= NlWords.THROW_Y, "the live words overlap");
		assertTrue(NlTable.THR + NlTable.THR_W * NlClock.THROWS.length <= NlWords.SLEIGH, "the header runs into the live words");
		assertTrue(NlTable.DC + NlTable.DC_W * NlTable.CLUMPS <= NlWords.REST, "the pass's words run into the rests");
	}

	@Test
	void tableHoldsTheFlight() {
		for (double[] me : new double[][] {{0, 0, 260}, {-130, 9, 80}, {700, -20, 400}}) {
			NlGeo g = new NlGeo(SEED, me, null);
			int[] w = NlTable.table(g, SEED);
			assertEquals(NlWords.SIZE, w.length);
			assertTrue(NlTable.WAY_T0 + NlTable.WAY_DT * (NlTable.WAYS - 1) > NlClock.LEN + 1, "the way ends before the strike");
			for (int i = 0; i < NlWords.FROST; i++) {
				assertTrue(i >= NlTable.CUT && i < NlTable.ORN || Float.isFinite(at(w, i)), "word " + i);
			}
			// (the fall ends on the burst)
			int e = NlTable.FALL + 3 * (NlTable.FALLS - 1);
			assertEquals(0, at(w, e), 0.01);
			assertEquals(NlClock.BURST, at(w, e + 1), 0.01);
			assertEquals(0, at(w, e + 2), 0.01);
			// (the cuts in order: the pass stops at the first that has not started)
			for (int i = 1; i < NlTable.CUTS; i++) {
				assertTrue(at(w, NlTable.CUT + i * NlTable.CUT_W + 4) >= at(w, NlTable.CUT + (i - 1) * NlTable.CUT_W + 4));
			}
			assertEquals(1, Math.hypot(Math.hypot(at(w, 9), at(w, 10)), at(w, 11)), 1e-4);
		}
	}

	@Test
	void aLiftedWayIsTheTablesOwnWhereNothingIsLifted() {
		NlGeo g = new NlGeo(SEED, new double[] {0, 0, 260}, null);
		int[] w = NlTable.table(g, SEED), v = NlTable.way(g);
		for (int i = 0; i < v.length; i++) {
			assertEquals(w[NlTable.WAY + i], v[i]);
		}
	}
}
