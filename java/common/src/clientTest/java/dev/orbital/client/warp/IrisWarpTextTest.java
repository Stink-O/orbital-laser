package dev.orbital.client.warp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * The world warp joined to a shader pack's terrain program ({@link IrisWarpText}). The shaders here are small stand-ins with the names
 * Iris' own patching leaves (its SodiumTransformer); no pack's text is in this repository. Each joined pair is written to
 * build/iriswarp, so `glslangValidator build/iriswarp/*` can compile them.
 */
class IrisWarpTextTest {
	private static final Path WARP_FILES = Path.of("common/src/client/resources/assets/orbitallaser/shaders/warp");
	private static final Path OUT = Path.of("build/iriswarp");

	private static String vsh(String cameraOffset) {
		return "#version 330 core\n#extension GL_ARB_shading_language_packing : enable\n"
				+ "layout(std140) uniform iris_SodiumPushConstants { vec3 iris_RegionOffset; int iris_CurrentTime; uint iris_RegionID; };\n"
				+ "layout(std140) uniform u_Globals { mat4 u_ProjectionMatrix; mat4 u_ModelViewMatrix; vec3 u_CameraOffset; };\n"
				+ "in vec3 a_Position; in vec4 a_Color; in uvec4 a_LightAndData; in uint iris_Normal;\n"
				+ "vec3 _vert_position; vec2 _vert_tex_light_coord; vec4 _vert_color; uint _draw_id; vec3 irs_Normal; vec4 irs_Tangent;\n"
				+ "vec3 decodeOct24(uint p) { return vec3(0.0, 1.0, float(p) * 0.0); }\n"
				+ "float hash(float x) { return fract(x); }\n"
				+ "vec3 _get_draw_translation(uint pos) { return vec3(pos) * vec3(16.0f); }\n"
				+ "vec4 getVertexPosition() { return vec4(" + (cameraOffset.isEmpty() ? "_vert_position + iris_RegionOffset + _get_draw_translation(_draw_id)"
						: "(_vert_position + iris_RegionOffset + _get_draw_translation(_draw_id))" + cameraOffset) + ", 1.0); }\n"
				+ "void _vert_init() { _vert_position = a_Position; _vert_color = a_Color; _vert_tex_light_coord = vec2(a_LightAndData.xy); "
				+ "irs_Normal = decodeOct24(iris_Normal); irs_Tangent = vec4(1.0, 0.0, 0.0, 1.0); _draw_id = a_LightAndData[3]; }\n"
				+ "out vec2 uv; out vec3 normal; out vec4 tint;\n"
				+ "void main() {\n_vert_init();\nuv = _vert_tex_light_coord; normal = irs_Normal; tint = _vert_color;\n"
				+ "gl_Position = u_ProjectionMatrix * u_ModelViewMatrix * getVertexPosition();\n}\n";
	}

	private static final String FSH = "#version 330 core\nuniform sampler2D gtexture;\nuniform sampler2D specular;\nin vec2 uv; in vec3 normal; in vec4 tint;\n"
			+ "out vec4 fragData0;\nfloat hash(float x) { return fract(x); }\n"
			+ "void main() {\nvec4 a = texture(gtexture, (uv + vec2(0.0)), hash(1.0)) * tint;\nvec4 s = texture(specular, uv);\nfragData0 = a + s * 0.0 + vec4(normal, 0.0) * 0.0;\n}\n";

	private static String warp(String name, String stage) throws IOException {
		return Files.readString(WARP_FILES.resolve(name + "_" + stage + ".glsl"));
	}

	@Test
	void everyWarpJoins() throws IOException {
		Files.createDirectories(OUT);
		for (String w : WorldWarp.names()) {
			for (String offset : new String[] {"", " - u_CameraOffset"}) {
				String v = IrisWarpText.vertex(vsh(offset), warp(w, "vertex"), true);
				assertTrue(v.startsWith("#version 330 core\n#extension"), w + ": the header stays first");
				assertTrue(v.contains("_get_draw_translation(_draw_id)" + offset + ";\nvec3 orbPos"), w + ": the section's corner as Iris places it");
				assertTrue(v.contains("orbw_Warped orbw_world_warp(vec3 pos"), w + ": the warp's names prefixed");
				Files.writeString(OUT.resolve(w + (offset.isEmpty() ? "" : "_offset") + ".vert"), v);
			}
			String f = IrisWarpText.fragment(FSH, warp(w, "fragment"));
			assertTrue(f.contains("orbRead(texture(gtexture, (uv + vec2(0.0)), hash(1.0))) * tint"), w + ": the atlas' read painted");
			assertTrue(f.contains("vec4 s = texture(specular, uv);"), w + ": no other texture's");
			assertFalse(f.contains("orbFog"), w + ": no macro left to fill in");
			Files.writeString(OUT.resolve(w + ".frag"), f);
		}
	}

	@Test
	void noVaryingsPastAGeometryStage() throws IOException {
		String v = IrisWarpText.vertex(vsh(""), warp("orrery", "vertex"), false);
		assertFalse(v.contains("orbHome"));
		assertTrue(v.contains("_vert_position = orbW.pos - orbT;"));
	}

	@Test
	void aPackWithNoReadStillDropsPixels() throws IOException {
		String f = IrisWarpText.fragment("#version 330 core\nout vec4 c;\nvoid main() {\nc = vec4(1.0);\n}\n", warp("worldeater", "fragment"));
		assertTrue(f.contains("void main() {\norbRead(vec4(1.0));"));
	}

	@Test
	void anotherShaderIsRefused() throws IOException {
		String w = warp("orrery", "vertex");
		assertThrows(IllegalStateException.class, () -> IrisWarpText.vertex("#version 330 core\nvoid main() {}\n", w, true));
		assertEquals(java.util.Set.of("A", "f", "S", "g"), IrisWarpText.globals("const float A = 1.0;\nstruct S {\n vec3 p;\n};\nvec3 g = vec3(0.0);\nfloat f(float x) {\n float y = x;\n return y;\n}\n"));
	}
}
