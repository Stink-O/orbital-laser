package dev.orbital.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Laser;
import dev.orbital.client.fx.Looks;
import dev.orbital.uplink.PassList;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The strike passes' lists agree between the client and tools/build_shader.py, and every program either names is in the jar. Which
 * pass a laser draws, which read their table and which have a half-size stage are one list, passes.txt (client/fx/Looks), which the
 * build script reads too; the script's own lists (SPLIT, ATLAS and its per-stage lists) are held against the jar and the client
 * here. A pass the two disagree on draws without its table, its half stage or its atlas, or not at all, and nothing else would say
 * so before a player picked it.
 */
class PassListsTest {
	static final Path POST = Path.of("common/src/client/resources/assets/orbitallaser/shaders/post");

	/** Every post program in the jar (NAME.fsh), by name. */
	static Set<String> files() throws IOException {
		try (Stream<Path> s = Files.list(POST)) {
			return s.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".fsh")).map(n -> n.substring(0, n.length() - 4))
					.collect(Collectors.toCollection(TreeSet::new));
		}
	}

	/** passes.txt's passes (build_shader.py's PASSES). */
	static Set<String> passes() {
		return Looks.passes().stream().map(PassList.Row::name).collect(Collectors.toCollection(TreeSet::new));
	}

	/**
	 * The pass each laser draws (Looks.passOf), as the game picks it, and `strike`: every laser now has a pass of its own, but the
	 * measuring switches (`-Dorbital.stown=off`, `-Dorbital.sttables=off`) still draw the first five with strike.fsh.
	 */
	static Set<String> lasersPasses() {
		Set<String> out = new TreeSet<>();
		out.add("strike");
		for (Laser l : Laser.ALL) {
			out.add(Looks.passOf(l.index()));
		}
		return out;
	}

	@Test
	void buildShaderReadsThePassList() throws IOException {
		String src = PyNames.source();
		assertTrue(src.contains("assets/orbitallaser/data/passes.txt"), "tools/build_shader.py no longer reads assets/orbitallaser/data/passes.txt: the client and the build would keep two lists");
		for (String own : List.of("PASSES = [\"", "TABLE = {\"", "HALF = {\"")) {
			assertFalse(src.contains("\n" + own), "tools/build_shader.py has a list of its own again (`" + own + "...`): take it from passes.txt");
		}
	}

	@Test
	void everyLaserHasItsPassInTheJar() throws IOException {
		Set<String> files = files();
		for (Laser l : Laser.ALL) {
			String p = Looks.passOf(l.index());
			assertTrue(files.contains(p), l.key() + " draws pass " + p + ", which has no " + p + ".fsh");
		}
		assertEquals(passes(), lasersPasses(), "passes.txt's passes against the passes the lasers draw (Looks.passOf, and strike)");
	}

	@Test
	void halfStagesAreThereAndSplitsAgree() throws IOException {
		Set<String> split = PyNames.names(PyNames.source(), "SPLIT");
		Set<String> files = files();
		for (String p : lasersPasses()) {
			if (Looks.hasHalf(p)) {
				assertTrue(files.contains(p + "_half") && files.contains(p + "_join"), p + " has QUALITY FAST but no " + p + "_half.fsh or " + p + "_join.fsh");
			}
			assertEquals(split.contains(p), StrikePasses.splitHalf(p),
					p + ": tools/build_shader.py's SPLIT and StrikePasses.splitHalf (" + p + "_halfin.fsh in the jar) disagree");
		}
		for (Map.Entry<String, String[]> e : Looks.LITE_FILES.entrySet()) {
			for (String f : e.getValue()) {
				assertTrue(f == null || files.contains(f), "Looks.LITE_FILES' " + e.getKey() + " names " + f + ", which is not in the jar");
			}
		}
	}

	@Test
	void buildShaderStageListsNameRealStages() throws IOException {
		String src = PyNames.source();
		Set<String> files = files();
		for (String list : List.of("SPLIT", "ATLAS", "LEN_AT_EACH_READ", "TABLES", "LOOPS", "REGS", "U32_INDEX")) {
			for (String n : PyNames.names(src, list)) {
				assertTrue(files.contains(n), "tools/build_shader.py's " + list + " names " + n + ", which is no pass or stage in the jar (a typo there does nothing, silently)");
			}
		}
		for (String stage : PyNames.names(src, "LEN_AT_EACH_READ")) {
			String base = stage.replaceAll("_(half|halfin|join)$", "");
			assertTrue(Looks.readsTable(base), "tools/build_shader.py's LEN_AT_EACH_READ names " + stage + ", whose pass reads no table (passes.txt)");
		}
	}

	@Test
	void atlasPassesAgree() throws IOException {
		Set<String> atlas = PyNames.names(PyNames.source(), "ATLAS");
		List<String> wrong = new ArrayList<>();
		for (String f : files()) {
			boolean draws = StrikePasses.drawsBlocks(f);
			String base = f.replaceAll("_(lite_)?(half|halfin|join)$", "");
			if (draws && !atlas.contains(base)) {
				wrong.add(f + " samples the block atlas but its pass is not in tools/build_shader.py's ATLAS");
			}
		}
		for (String p : atlas) {
			boolean any = files().stream().filter(f -> f.equals(p) || f.startsWith(p + "_")).anyMatch(StrikePasses::drawsBlocks);
			if (!any) {
				wrong.add(p + " is in ATLAS but none of its programs samples the atlas (StrikePasses.drawsBlocks)");
			}
		}
		assertTrue(wrong.isEmpty(), String.join("\n", wrong));
	}

	@Test
	void noProgramLeftOver() throws IOException {
		Set<String> known = new TreeSet<>(Set.of("groundmerge", "dhmerge", "farmerge", "pcbench")); // (StrikeDepth's three depth merges ([farland] farmerge), PcCheck's bench)
		Set<String> split = PyNames.names(PyNames.source(), "SPLIT");
		for (PassList.Row r : Looks.passes()) {
			known.add(r.name());
			if (r.half()) {
				known.add(r.name() + "_half");
				known.add(r.name() + "_join");
				if (split.contains(r.name())) {
					known.add(r.name() + "_halfin");
				}
			}
		}
		for (String[] fs : Looks.LITE_FILES.values()) {
			for (String f : fs) {
				if (f != null) {
					known.add(f);
				}
			}
		}
		Set<String> left = new TreeSet<>(files());
		left.removeAll(known);
		assertTrue(left.isEmpty(), "post programs in the jar that nothing builds a pipeline from: " + left);
	}
}
