package dev.orbital.client.warp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Every world warp joins Distant Horizons' Blaze terrain shader (the build compiled against, from its jar) as DhBlazeShaders joins it in
 * the game, and the result keeps the game's rules for a Blaze shader (shaderc to SPIR-V for Vulkan 1.2): no plain uniform outside a block
 * but the samplers, every varying of the warp placed, the warp's block declared once in each stage. A Distant Horizons whose shader no
 * longer matches fails here, not in the game (where the far land would only stand still, logged once). glslc itself checks the text in
 * tools/maccheck/dhblaze-check.sh.
 */
class DhBlazeShadersTest {
	static final String[] WARPS = {"fold", "worldeater", "earthquake", "orrery", "foldripple", "foldfar", "foldswell", "foldshut", "foldback", "foldslam", "foldafter"};

	static String text(String resource) throws IOException {
		try (InputStream in = DhBlazeShadersTest.class.getClassLoader().getResourceAsStream(resource)) {
			assertNotNull(in, resource + " is not on the test's class path");
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	@Test
	void everyWarpJoinsBothStages() throws IOException {
		String vert = text("assets/distanthorizons/shaders/terrain/blaze/vert.vsh");
		String frag = text("assets/distanthorizons/shaders/terrain/blaze/frag.fsh");
		Pattern plain = Pattern.compile("(?m)^\\s*uniform\\s+(?!sampler|usampler|isampler)\\w+\\s+\\w+");
		for (String w : WARPS) {
			String wv = text("assets/orbitallaser/shaders/warp/" + w + "_vertex.glsl");
			String wf = text("assets/orbitallaser/shaders/warp/" + w + "_fragment.glsl");
			boolean ripple = w.equals("foldripple") || w.equals("foldfar");
			for (String s : new String[] {DhBlazeShaders.vertex(vert, wv), DhBlazeShaders.fragment(frag, wf, ripple)}) {
				Matcher m = plain.matcher(s);
				assertFalse(m.find(), w + ": a plain uniform outside a block (shaderc for Vulkan refuses it): " + (m.find(0) ? m.group() : ""));
				assertEquals(1, count(s, "uniform " + DhBlazeShaders.BLOCK_NAME + " {"), w + ": the warp's block once");
				assertFalse(s.contains("orbSeal."), w + ": the OpenGL program's orbSeal uniform left in");
				assertFalse(s.contains("irisData"), w + ": the OpenGL shader's irisData left in");
				for (String v : new String[] {"orbHome;", "orbAt;", "orbLight;", "orbCut;"}) {
					assertTrue(Pattern.compile("layout\\(location = \\d+\\) (in|out) \\w+ " + Pattern.quote(v)).matcher(s).find(), w + ": " + v + " not placed");
				}
			}
			assertTrue(DhBlazeShaders.vertex(vert, wv).contains("float orbBufW;"), w + ": the buffer's width in its block");
		}
	}

	/** From 3.5 its vertex comes out of a texture (`DhVertex vertex`), by functions included in an #if of their own: the warp joins after them. */
	@Test
	void joinsAShaderThatDecodesItsVertices() throws IOException {
		String vert = text("assets/distanthorizons/shaders/terrain/blaze/vert.vsh").replace("\r\n", "\n");
		int out = vert.indexOf("layout(location = 0) out ");
		int main = vert.indexOf("void main()");
		assertTrue(out >= 0 && main > out);
		int body = vert.indexOf('{', main) + 1;
		String include = "#ifdef DH_COMPILED_WITH_SHADERC\n#else\nDhVertex dh_decodeVertex(int i) {\n    return DhVertex(0u);\n}\n#endif\n";
		String s = DhBlazeShaders.vertex(vert.substring(0, out) + include + vert.substring(out, body) + "\n    DhVertex vertex = dh_decodeVertex(gl_VertexID);\n"
				+ vert.substring(body), text("assets/orbitallaser/shaders/warp/earthquake_vertex.glsl"));
		assertTrue(s.contains("min((vertex.material == 12u ?"), "the seal's material is the decoded vertex's");
		assertTrue(s.indexOf("uniform " + DhBlazeShaders.BLOCK_NAME) > s.indexOf("#endif\n"), "the warp lies outside the include's #if");
	}

	private static int count(String s, String what) {
		int n = 0;
		for (int at = s.indexOf(what); at >= 0; at = s.indexOf(what, at + 1)) {
			n++;
		}
		return n;
	}
}
