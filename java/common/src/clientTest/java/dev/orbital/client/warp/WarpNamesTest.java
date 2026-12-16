package dev.orbital.client.warp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.client.fx.Look;
import dev.orbital.uplink.PassList;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The world warps' lists agree: passes.txt's warp column (what a laser drives), {@code Look.Warp} (its enum), {@code WorldWarp.NAMES}
 * (what the game can be told to set), tools/build_warp.py's WARPS (what is generated) and the generated files in the jar
 * ({@code shaders/warp/NAME_vertex.glsl}, {@code NAME_fragment.glsl}). A warp one of them lacks is a laser whose land stays still
 * with a line in a log, or a build that never makes its file; nothing else would say so before a player fired it.
 */
class WarpNamesTest {
	private static final Path WARP_FILES = Path.of("common/src/client/resources/assets/orbitallaser/shaders/warp");

	/** The names tools/build_warp.py's WARPS dict has, read as text. */
	private static Set<String> builtByTheScript() throws IOException {
		String src = Files.readString(Path.of("tools/build_warp.py"));
		int at = src.indexOf("\nWARPS = {");
		assertTrue(at >= 0, "tools/build_warp.py has no WARPS dict");
		String body = src.substring(at, src.indexOf('}', at));
		Set<String> out = new HashSet<>();
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"(\\w+)\": \"\\w+\\.wgsl\"").matcher(body);
		while (m.find()) {
			out.add(m.group(1));
		}
		return out;
	}

	@Test
	void everyWarpAPassNamesIsKnownBuiltAndInTheJar() throws IOException {
		Set<String> known = new HashSet<>(Arrays.asList(WorldWarp.names()));
		Set<String> script = builtByTheScript();
		for (PassList.Row r : PassList.rows()) {
			if (r.warp() == null) {
				continue;
			}
			String w = r.warp();
			assertTrue(known.contains(w), "passes.txt's " + r.name() + " names the warp " + w + ", which WorldWarp.NAMES does not have");
			assertTrue(script.contains(w), "passes.txt's " + r.name() + " names the warp " + w + ", which tools/build_warp.py does not build (its WARPS)");
			for (String stage : new String[] {"vertex", "fragment"}) {
				assertNotNull(WarpNamesTest.class.getClassLoader().getResource("assets/orbitallaser/shaders/warp/" + w + "_" + stage + ".glsl"),
						"the jar has no shaders/warp/" + w + "_" + stage + ".glsl (run tools/build_warp.py " + w + ")");
				assertTrue(Files.exists(WARP_FILES.resolve(w + "_" + stage + ".glsl")), w + "_" + stage + ".glsl");
			}
		}
	}

	@Test
	void everyWarpHasALookAndEveryLookItsRow() {
		Set<String> columns = new HashSet<>();
		for (Look.Warp w : Look.Warp.values()) {
			if (w != Look.Warp.NONE) {
				columns.add(w.column);
				assertTrue(PassList.WARPS.contains(w.column), w + " is not a warp PassList reads");
			}
		}
		for (PassList.Row r : PassList.rows()) {
			if (r.warp() != null) {
				assertTrue(columns.contains(r.warp()), r.name() + "'s warp " + r.warp() + " has no Look.Warp");
			}
		}
		// (a warp's own name is what the game is told: `set` takes the names of WorldWarp.NAMES, and the columns are the same words)
		for (String w : columns) {
			assertTrue(Arrays.asList(WorldWarp.names()).contains(w), "Look.Warp " + w + " is not in WorldWarp.NAMES");
		}
		assertEquals("orrery", Look.Warp.of("orrery").column);
	}
}
