package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * OrWords (and the numbers OrGeo shares with the pass) against the pass itself: the generated shaders/post/orrery.fsh (made by
 * tools/build_shader.py orrery from Horizon's mod/shaders/orrery.wgsl) is read, and a layout number here that is not the shader's
 * fails. The shader's named layout constants ({@code OP_*}, {@code OS_*}) are compared one by one; the offsets it writes as bare
 * literals ({@code op_f(148)}, {@code op_f(458)}, {@code op_f(220 + 2 * i)}) are looked for in its text, which is a weaker guard (a
 * changed literal that is still somewhere in it passes): when the shader's layout changes, read its header comment and OrWords' table
 * again. Also the facts' block: parts in their places, none over another, none past the block.
 */
class OrWordsTest {
	static final Path POST = Path.of("common/src/client/resources/assets/orbitallaser/shaders/post");

	/** The pass's named constants, `const int|uint|float NAME = VALUE;`, as numbers. */
	static Map<String, Double> shaderConstants(String fsh) {
		Map<String, Double> out = new LinkedHashMap<>();
		Matcher m = Pattern.compile("(?m)^const (?:int|uint|float) ((?:OP|OS)_\\w+) = (-?[0-9.e+-]+)u?;").matcher(fsh);
		while (m.find()) {
			out.put(m.group(1), Double.parseDouble(m.group(2)));
		}
		return out;
	}

	@Test
	void theNamedLayoutIsTheShaders() throws IOException {
		String fsh = Files.readString(POST.resolve("orrery.fsh"));
		Map<String, Double> c = shaderConstants(fsh);
		Map<String, Number> mine = new LinkedHashMap<>();
		mine.put("OP_N", OrWords.ISLANDS);
		mine.put("OP_R", OrGeo.OR_R);
		mine.put("OP_CRACK", OrGeo.OR_CRACK);
		mine.put("OP_PUFF_AT", OrWords.PUFF_AT);
		mine.put("OP_SEG_AT", OrWords.SEG_AT);
		mine.put("OP_BASE_AT", OrWords.BASE_AT);
		mine.put("OP_MAP_AT", OrWords.MAP_AT);
		mine.put("OP_MAP_HALF", OrWords.MAP_HALF);
		mine.put("OP_MAP_GAP", OrWords.MAP_GAP);
		mine.put("OP_MAP_SIDE", OrWords.MAP_SIDE);
		mine.put("OP_MAP_SPAN", OrCracks.SPAN);
		mine.put("OP_MAP_END", OrWords.MAP_END);
		mine.put("OP_SH_POSE", OrWords.SH_POSE_AT);
		mine.put("OP_SH_AT", OrWords.SH_AT);
		mine.put("OP_SH_END", OrWords.SH_END);
		mine.put("OP_MC_AT", OrWords.MC_AT);
		mine.put("OP_MC_RODS", OrWords.MC_RODS);
		mine.put("OP_MC_WHEELS_AT", OrWords.MC_WHEELS_AT);
		mine.put("OP_MC_END", OrWords.MC_END);
		// (the wound sky's turn: OrGeo.skyTurn is kept in step with the shader's os_plan and os_turn by these)
		mine.put("OS_GO", OrGeo.OS_GO);
		mine.put("OS_SPIN", OrGeo.OS_SPIN);
		mine.put("OS_FAST", OrGeo.OS_FAST);
		mine.put("OS_JAM", OrGeo.OS_JAM);
		mine.put("OS_PEAK", OrGeo.OS_PEAK);
		mine.put("OS_BURST", OrGeo.OS_BURST);
		mine.put("OS_DOWN", OrGeo.OS_DOWN);
		mine.put("OS_KEEP", OrGeo.OS_KEEP);
		mine.put("OS_STUCK", OrGeo.OS_STUCK);
		for (Map.Entry<String, Number> e : mine.entrySet()) {
			Double got = c.get(e.getKey());
			assertTrue(got != null, "the shader has no constant " + e.getKey() + " (renamed or removed: OrWords or OrGeo is out of step)");
			assertEquals(e.getValue().doubleValue(), got, 1e-6 * Math.max(1.0, Math.abs(got)), e.getKey());
		}
	}

	@Test
	void theLiteralOffsetsAreInTheShader() throws IOException {
		String fsh = Files.readString(POST.resolve("orrery.fsh"));
		// (what the shader reads by a bare number or an expression of them, as naga writes it into the GLSL: the header, the islands' rows,
		// their landings, their seed points, the blows, the dust, the splits, the machine's rods and wheels)
		String[] reads = {"op_f(0)", "op_f(1)", "op_f(2)", "op_f(" + OrWords.EVENT_AT + ")", "op_f(" + OrWords.MOON_AT + ")", "op_f(" + OrWords.WIND_AT + ")",
				"op_f(" + OrWords.LAND_AT + ")", "op_f(" + (OrWords.LAND_AT + 3) + ")", "op_f((" + OrWords.SEED_AT + " + (" + OrWords.SEED + " * ",
				"op_f((" + (OrWords.SEED_AT + 1) + " + (" + OrWords.SEED + " * ", "op_f(OP_PUFF_AT)", "op_f(OP_SEG_AT)",
				"op_v((" + OrWords.ISLAND_AT + " + (" + OrWords.ISLAND + " * ", "op_v((" + OrWords.LAND_AT + " + (" + OrWords.LAND + " * ",
				"(" + (OrWords.EVENT_AT + 1) + " + (" + OrWords.EVENT + " * ", "(" + (OrWords.PUFF_AT + 1) + " + (" + OrWords.PUFF + " * ",
				"(" + (OrWords.SEG_AT + 1) + " + (" + OrWords.SEG + " * ", "(" + OrWords.MC_RODS_AT + " + (" + OrWords.MC_ROD + " * ",
				"(OP_SH_POSE + (" + OrWords.SH_POSE + " * ", "(OP_MC_WHEELS_AT + (" + OrWords.MC_WHEEL + " * "};
		for (String read : reads) {
			assertTrue(fsh.contains(read), "the shader no longer reads " + read + ": OrWords' constants and its Javadoc table may be out of date");
		}
		// (its gates: the table must be this long for the cracks' map, the shadow pose and map and the machine's solids)
		assertTrue(fsh.contains("OP_SH_END") && fsh.contains("OP_MC_END") && fsh.contains("OP_MAP_END"), "the pass's length gates");
	}

	@Test
	void thePassWordsFitTogether() {
		assertEquals(OrWords.PASS_LEN, OrWords.MC_END);
		assertEquals(OrWords.MC_END, OrWords.MC_AT + OrWords.MC_LEN);
		assertEquals(OrWords.MC_WHEELS_AT, OrWords.MC_AT + 4 + OrWords.MC_RODS * OrWords.MC_ROD);
		assertEquals(OrWords.SH_END, OrWords.SH_AT + OrWords.SH_CELLS);
		assertEquals(OrWords.MAP_END, OrWords.MAP_AT + OrWords.MAP_WORDS);
		assertEquals(OrWords.MAP_WORDS, (OrWords.MAP_SIDE * OrWords.MAP_SIDE + 3) / 4);
		assertEquals(OrCracks.SIDE, OrWords.MAP_SIDE);
		assertEquals(OrCracks.HALF, OrWords.MAP_HALF);
		assertEquals(OrCracks.GAP, OrWords.MAP_GAP);
		assertEquals(OrCracks.SEG, OrWords.SEG);
		assertEquals(OrCracks.SEGS, OrWords.SEGS_MAX);
		assertEquals(OrShadow.CELLS, OrWords.MAP_SIDE * OrWords.MAP_SIDE);
		assertEquals(OrGeo.OR_N, OrWords.ISLANDS);
		// (each region ends where the next begins or before it)
		int[][] regions = {
			{OrWords.N_AT, OrWords.ISLAND_AT}, {OrWords.ISLAND_AT, OrWords.ISLAND_AT + OrWords.ISLANDS * OrWords.ISLAND},
			{OrWords.LAND_AT, OrWords.LAND_AT + OrWords.ISLANDS * OrWords.LAND}, {OrWords.SEED_AT, OrWords.SEED_AT + OrWords.ISLANDS * OrWords.SEED},
			{OrWords.EVENT_AT, OrWords.EVENT_AT + 1 + OrWords.EVENTS_MAX * OrWords.EVENT}, {OrWords.MOON_AT, OrWords.WIND_AT + 1},
			{OrWords.SPARK_AT, OrWords.SPARK_AT + OrWords.SPARKS_MAX * OrWords.SPARK}, {OrWords.PUFF_AT, OrWords.PUFF_AT + 1 + OrWords.PUFFS_MAX * OrWords.PUFF},
			{OrWords.SEG_AT, OrWords.SEG_AT + 1 + OrWords.SEGS_MAX * OrWords.SEG}, {OrWords.BASE_AT, OrWords.BASE_AT + OrWords.ISLANDS},
			{OrWords.MAP_AT, OrWords.MAP_END}, {OrWords.SH_POSE_AT, OrWords.SH_POSE_AT + OrWords.ISLANDS * OrWords.SH_POSE},
			{OrWords.SH_AT, OrWords.SH_END}, {OrWords.MC_AT, OrWords.MC_END}};
		int end = 0;
		for (int[] r : regions) {
			assertTrue(r[0] >= end || r[0] == OrWords.ISLAND_AT, "a region at " + r[0] + " begins before the last one ends at " + end);
			assertTrue(r[1] > r[0], "a region " + r[0] + " to " + r[1]);
			end = Math.max(end, r[1]);
		}
		assertEquals(OrWords.PASS_LEN, end);
	}

	@Test
	void theFactsBlockHasRoomForEveryPartAndNoneOverlaps() {
		int end = OrWords.HEADER_LEN;
		for (OrFacts.Kind k : OrFacts.Kind.values()) {
			if (k == OrFacts.Kind.RUBBLE) {
				continue;
			}
			assertTrue(k.at >= end, k + " begins at " + k.at + ", before the last part ends at " + end);
			end = k.at + k.cap;
		}
		assertEquals(OrWords.F_END, end);
		assertTrue(OrWords.F_RUBBLE >= OrWords.F_END);
		assertEquals(OrWords.F_RUBBLE + OrWords.RUBBLE_BATCHES * OrWords.CAP_RUBBLE, OrWords.FACTS_LEN);
		assertEquals(OrWords.FACTS_AT, 4 * 4096, "the facts start on a row of their own, after the pass's four");
		assertTrue(OrWords.FACTS_AT >= OrWords.PASS_LEN);
		assertEquals(OrWords.RUBBLE_MAX, OrRender.MAX_PIECES);
		// (the biggest each part can be)
		assertTrue(2 + 198 <= OrWords.CAP_LAND);
		assertTrue(2 + 12 <= OrWords.CAP_GEARS);
		assertTrue(2 + OrWords.ISLANDS + OrWords.KNOCKS_MAX * OrWords.KNOCK <= OrWords.CAP_KNOCKS);
		assertTrue(2 + 1 + OrWords.CONTACTS_MAX * OrWords.CONTACT <= OrWords.CAP_CONTACTS);
		assertTrue(2 + 1 + OrWords.SEGS_MAX * OrWords.SEG + OrWords.MAP_WORDS + 1 + OrWords.PUFFS_MAX * OrWords.PUFF <= OrWords.CAP_CRACKS);
		assertTrue(2 + OrWords.ISLANDS * 3 + OrWords.SH_CELLS <= OrWords.CAP_SHADE);
		assertTrue(2 + 1 + OrWords.BATCH_PIECES * OrRender.Piece.STRIDE <= OrWords.CAP_RUBBLE);
		assertEquals(OrWords.F_RUBBLE + 3 * OrWords.CAP_RUBBLE, OrWords.rubbleAt(3));
	}
}
