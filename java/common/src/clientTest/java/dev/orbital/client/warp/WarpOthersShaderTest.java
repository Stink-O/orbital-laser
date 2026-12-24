package dev.orbital.client.warp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The world warps joined to Sodium's terrain shader after another mod has changed it. Sodium Extra (0.9.6) puts its fog's shapes in as the
 * shader is read: varyings 4 and 5, and a function of its own in place of `_linearFog`. The warps looked for `return _linearFog(` and used
 * varying 5 themselves, so with Sodium Extra installed every warp was refused and the Fold, the Earthquake, the World Eater and the Orrery
 * left the land as it was (2026-12-17).
 */
class WarpOthersShaderTest {
	private static final Path WARPS = Path.of("common/src/client/resources/assets/orbitallaser/shaders/warp");
	private static final Pattern VARYING = Pattern.compile("^layout\\(location = (\\d+)\\) (?:flat )?(in|out) (\\w+) (\\w+);", Pattern.MULTILINE);

	private static String sodium(String stage) throws IOException {
		return shader("/assets/sodium/shaders/blocks/block_layer_opaque." + stage);
	}

	private static String shader(String path) throws IOException {
		try (InputStream in = WarpOthersShaderTest.class.getResourceAsStream(path)) {
			assertNotNull(in, path + " is not on the test's class path");
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static String swap(String s, String from, String to) {
		assertTrue(s.contains(from), "not in Sodium's shader: " + from);
		return s.replace(from, to);
	}

	/** The places Sodium Extra changes, changed as it changes them (its own code is not here). */
	private static String withFogShapes(String s, boolean fragment) {
		String dir = fragment ? "in" : "out", uv = "layout(location = 1) " + dir + " vec2 v_TexCoord;";
		s = swap(s, uv, uv + "\nlayout(location = 4) " + dir + " float v_Other;\nlayout(location = 5) " + dir + " vec2 v_OtherToo;"
				+ (fragment ? "\nvec4 other_mods_linear_fog(vec4 c, vec2 d, vec4 f, vec2 e, vec2 r, float a) {\n    return _linearFog(c, d, f, e, r, a);\n}" : ""));
		return fragment ? swap(s, "return _linearFog(color,", "return other_mods_linear_fog(color,") : s;
	}

	private static String warp(String name, boolean fragment) throws IOException {
		return Files.readString(WARPS.resolve(name + (fragment ? "_fragment.glsl" : "_vertex.glsl")));
	}

	@Test
	void everyWarpJoinsAShaderWithAnothersFog() throws IOException {
		for (String w : WorldWarp.names()) {
			String v = WarpShaders.patch(WarpShaders.Kind.SODIUM, false, withFogShapes(sodium("vsh"), false), warp(w, false));
			String f = WarpShaders.patch(WarpShaders.Kind.SODIUM, true, withFogShapes(sodium("fsh"), true), warp(w, true));
			assertTrue(f.contains("return orbBlend(other_mods_linear_fog(color, v_FragDistance"), w + ": the other mod's fog is kept, inside the warp's blend");
			for (String name : new String[] {"orbHome", "orbAt", "orbLight", "orbCut", "orbCopy"}) {
				assertEquals(locations(v, "out").get(name), locations(f, "in").get(name), w + ": " + name + " at one place in both stages");
			}
		}
	}

	/** On Sodium's own shader nothing moves: the warps' varyings are 5 to 9, as they were. */
	@Test
	void sodiumsOwnShaderKeepsThePlaces() throws IOException {
		assertEquals(5, WarpShaders.firstVarying(sodium("vsh"), false));
		assertEquals(5, WarpShaders.firstVarying(sodium("fsh"), true));
		assertEquals(6, WarpShaders.firstVarying(withFogShapes(sodium("vsh"), false), false));
		assertEquals(6, WarpShaders.firstVarying(withFogShapes(sodium("fsh"), true), true));
	}

	/**
	 * The game's own terrain shader: its vertex stage takes an attribute at input 5 and that is not a varying (the shift made of it once
	 * left the Orrery's pipelines on the game's terrain uncompiled, "missing output at location 5", 2026-12-18).
	 */
	@Test
	void theGamesOwnShaderKeepsThePlaces() throws IOException {
		String v = shader("/assets/minecraft/shaders/core/terrain.vsh"), f = shader("/assets/minecraft/shaders/core/terrain.fsh");
		assertEquals(5, WarpShaders.firstVarying(v, false));
		assertEquals(5, WarpShaders.firstVarying(f, true));
		for (String w : WorldWarp.names()) {
			String pv = WarpShaders.patch(WarpShaders.Kind.VANILLA, false, v, warp(w, false));
			String pf = WarpShaders.patch(WarpShaders.Kind.VANILLA, true, f, warp(w, true));
			for (String name : new String[] {"orbHome", "orbAt", "orbLight", "orbCut", "orbCopy"}) {
				assertEquals(locations(pv, "out").get(name), locations(pf, "in").get(name), w + ": " + name + " at one place in both stages");
			}
		}
	}

	/** Each varying's place by name, no place taken twice. */
	private static java.util.Map<String, Integer> locations(String s, String dir) {
		java.util.Map<String, Integer> out = new java.util.HashMap<>();
		Set<Integer> taken = new HashSet<>();
		Matcher m = VARYING.matcher(s);
		while (m.find()) {
			if (m.group(2).equals(dir)) {
				int at = Integer.parseInt(m.group(1));
				assertTrue(taken.add(at), m.group(4) + ": varying " + at + " is taken twice");
				out.put(m.group(4), at);
			}
		}
		return out;
	}
}
