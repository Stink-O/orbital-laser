package dev.orbital.client.warp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * What every world warp does about the BACKS of faces (tools/build_warp.py's BACKS; {@link WarpShaders#culls}). The game's and Sodium's
 * terrain pipelines cull the backs of faces, and the game's meshes rely on it: a crossed plant is two quads in one plane facing opposite
 * ways, two leaf blocks share a plane the same way, and water's surface is laid twice, so drawn from both sides each pair sits at the same
 * depth within a rounding or two and fights for every pixel, with its texture the other way round on one of them (the land's grass
 * "z-fights with itself": 2026-12-12, the Orrery, whose pipelines drew every face from both sides and whose pixels never looked at which
 * side they drew). A warp whose pipelines don't cull must drop the backs it has no use for in its own pixels (they read `Fragment.front`),
 * and one that culls needs not. A warp that does neither draws every plant twice.
 */
class WarpBacksTest {
	private static final Path WARP_FILES = Path.of("common/src/client/resources/assets/orbitallaser/shaders/warp");

	/** tools/build_warp.py's BACKS dict, read as text. */
	private static Map<String, String> declared() throws IOException {
		String src = Files.readString(Path.of("tools/build_warp.py"));
		int at = src.indexOf("\nBACKS = {");
		assertTrue(at >= 0, "tools/build_warp.py has no BACKS dict");
		Map<String, String> out = new HashMap<>();
		Matcher m = Pattern.compile("\"(\\w+)\": \"(culls|drops|splice)\"").matcher(src.substring(at, src.indexOf('}', at)));
		while (m.find()) {
			out.put(m.group(1), m.group(2));
		}
		return out;
	}

	@Test
	void everyWarpCullsOrDropsItsBacks() throws IOException {
		Map<String, String> declared = declared();
		for (String w : WorldWarp.names()) {
			String how = declared.get(w);
			assertTrue(how != null, w + " is not in tools/build_warp.py's BACKS: say whether its pipelines cull or its pixels drop the backs of faces");
			String fragment = Files.readString(WARP_FILES.resolve(w + "_fragment.glsl"));
			boolean looksAtFront = Pattern.compile("\\.front\\b").matcher(fragment).find();
			assertEquals(how.equals("culls"), WarpShaders.culls(w), w + ": BACKS says " + how + "; WarpShaders.culls says otherwise (a warp that culls and one that does not are listed in both)");
			assertEquals(how.equals("splice"), WarpShaders.dropsBacks(w), w + ": BACKS says " + how + "; WarpShaders.dropsBacks says otherwise");
			if (!how.equals("culls")) {
				assertTrue(looksAtFront, w + ": BACKS says its world_fragment drops (some of) the backs of faces, but it never reads Fragment.front");
			}
		}
		assertEquals(new java.util.HashSet<>(java.util.Arrays.asList(WorldWarp.names())), declared.keySet(), "BACKS and WorldWarp.NAMES name different warps");
	}
}
