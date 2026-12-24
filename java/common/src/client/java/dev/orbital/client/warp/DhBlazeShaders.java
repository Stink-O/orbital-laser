package dev.orbital.client.warp;

/**
 * A world warp joined to Distant Horizons' terrain shader for its BLAZE_3D renderer (terrain/blaze/vert.vsh and frag.fsh of 3.3.4), as
 * {@link WarpShaders#dhVertex} and {@link WarpShaders#dhFragment} join it to its OpenGL renderer's: the same patches, run on the Blaze
 * shader's text (its body is the OpenGL one's line for line), then the few things the Blaze shader does its own way put right. Only text:
 * it knows nothing of the game, so tools/maccheck/DhBlazeJoin.java can run it and glslc (the game's own shader compiler, shaderc) check it.
 *
 * What differs from the OpenGL shader, and what that changes here:
 * <ul>
 * <li>The game compiles a Blaze shader through shaderc to SPIR-V and back: no plain uniforms outside a block, and every varying placed
 * (`layout(location = N)`). The warp's numbers, the OpenGL program's plain uniforms (WarpShaders' DH_UNIFORMS, orbSeal), are one
 * uniform block here, {@link #BLOCK} (written by DhBlazeWarp), and the warp's varyings take locations 8 to 11 (Distant Horizons' own
 * take 0 to 6).</li>
 * <li>Its buffer's corner (`uModelOffset`, a block of its own a buffer) is in the world, not from the camera: `uModelOffset - uCameraPos`
 * is the OpenGL shader's `uModelOffset`, the warp's `warp_section`.</li>
 * <li>Its vertex's material is an attribute of its own (`irisMaterial`), the OpenGL one's `irisData.x`.</li>
 * <li>The seal's cap by the buffer's cells (DhWarp.sealCap, which the OpenGL program is handed buffer by buffer) is worked out in the
 * shader from the buffer's width, which DhBlazeUniformMixin puts in that buffer's block beside its corner (`orbBufW`).</li>
 * </ul>
 * The debug paints (WarpShaders.DEBUG, measuring only) are not offered on Blaze: the join throws, and the far land stays still.
 */
public final class DhBlazeShaders {
	private DhBlazeShaders() {}

	/** The block's name, as the pipelines' bind group and DhBlazeWarp's setUniform give it. */
	public static final String BLOCK_NAME = "OrbitalDhWarp";

	/**
	 * The warp's numbers, both stages: the OrbitalWarp block's fields (WarpShaders.BLOCK, in its order, so the same writer lays them
	 * out) and then what Distant Horizons' OpenGL program has as plain uniforms besides.
	 */
	public static final String BLOCK = "layout(std140) uniform " + BLOCK_NAME + " {\n"
			+ "    vec4 orbWarp[6];\n"
			+ "    vec4 orbSky;\n"
			+ "    vec4 orbSun;\n"
			+ "    mat4 orbViewProj;\n"
			+ "    vec4 orbWarpData[64];\n"
			+ "    vec4 orbCopyNow;\n"
			+ "    vec4 orbFogU;\n"
			+ "    vec4 orbPlain;\n"
			// (x, y: the seal's water and land rates now (DhWarp.sealWater/sealLand times its ramp); z: its cap in the buffer's cells, 0 none)
			+ "    vec4 orbSealU;\n"
			// (x: orbOwnY)
			+ "    vec4 orbMisc;\n"
			// (FoldNative's zone round the target, `early` (Fold round 2): the OpenGL ripple programs' `uniform vec4 orbKeep`)
			+ "    vec4 orbKeep;\n"
			// (the Orrery's saved copy of the land (job W2): the chunks it draws, which the far land leaves out: WarpShaders.COPY_UNIFORMS)
			+ "    vec4 orbCopyGrid;\n"
			+ "    uvec4 orbCopyBits[4];\n"
			+ "};\n"
			+ "#define orbFog orbFogU\n"
			+ "#define orbOwnY orbMisc.x\n";

	/** The block's size, bytes (std140): 6 + 1 + 1 + 4 + 64 + 1 + 5 + 1 + 4 vec4s. */
	public static final int BLOCK_BYTES = (6 + 1 + 1 + 4 + 64 + 1 + 5 + 1 + 4) * 16;

	/** Where the warp's varyings go: past Distant Horizons' own (0 to 5, 6 its fragment shader gives gl_FragCoord, 7 and 8 its models' from 3.4). */
	private static final String[][] VARYINGS = {
			{"vec3 orbHome;", "9"}, {"vec3 orbAt;", "10"}, {"vec2 orbLight;", "11"}, {"float orbCut;", "12"}};

	/** Distant Horizons' Blaze terrain vertex shader with the warp in `warp` (the generated GLSL for the vertex stage) joined to it. */
	public static String vertex(String source, String warp) {
		if (WarpShaders.DEBUG) {
			throw new IllegalStateException("the far land's debug paints (orbital.dhwarp.debug) are for Distant Horizons' OpenGL renderer only");
		}
		String s = source.replace("\r\n", "\n");
		// (its per-buffer block given the buffer's width, which DhBlazeUniformMixin writes after its corner: std140 packs a float there)
		// (3.4 has the corner and the camera's block in whole numbers, the rest of the camera's place apart, and a vertex's material, its
		// face and its tile in one attribute)
		boolean whole = s.contains("    ivec3 uModelOffset;\n};");
		String corner = whole ? "    ivec3 uModelOffset;\n" : "    vec3 uModelOffset;\n";
		s = once(s, corner + "};", corner + "    float orbBufW;\n};");
		// (from 3.5 a vertex is read out of a texture: its material comes with it)
		String decoded = s.contains("DhVertex vertex = dh_decodeVertex(") ? "vertex.material" : null;
		s = WarpShaders.dhVertex(s, warp);
		s = once(s, WarpShaders.dhUniforms(), BLOCK);
		s = once(s, "uniform vec3 orbSeal;\n", "");
		s = once(s, "min((" + (decoded != null ? decoded : "irisData.x") + " == 12u ? orbSeal.x : orbSeal.y) * length(vertexWorldPos.xz) * 0.001, orbSeal.z)",
				"min((" + (decoded != null ? decoded : whole ? "materialNormalTile.x" : "irisMaterial") + " == 12u ? orbSealU.x : orbSealU.y) * length(vertexWorldPos.xz) * 0.001,"
				+ " orbSealU.z > 0.0 && orbBufW > 0.0 ? orbBufW / 64.0 * orbSealU.z : 1.0e6)");
		s = once(s, "warp_section = vec3(uModelOffset.x, mix(uModelOffset.y, orbPos.y, orbOwnY), uModelOffset.z);",
				"vec3 orbCorner = " + (whole ? "vec3(uModelOffset - uCorseCameraPos) - uFineCameraPos" : "uModelOffset - uCameraPos") + ";\n"
				+ "    warp_section = vec3(orbCorner.x, mix(orbCorner.y, orbPos.y, orbOwnY), orbCorner.z);");
		for (String[] v : VARYINGS) {
			s = once(s, "out " + v[0] + "\n", "layout(location = " + v[1] + ") out " + v[0] + "\n");
		}
		return s;
	}

	/**
	 * Distant Horizons' Blaze terrain fragment shader with the warp in `warp` joined to it; `clipFirst` as WarpShaders.dhFragment's
	 * (the Fold's ripple programs).
	 */
	public static String fragment(String source, String warp, boolean clipFirst) {
		if (WarpShaders.DEBUG) {
			throw new IllegalStateException("the far land's debug paints (orbital.dhwarp.debug) are for Distant Horizons' OpenGL renderer only");
		}
		String s = WarpShaders.dhFragment(source.replace("\r\n", "\n"), warp, clipFirst);
		s = once(s, WarpShaders.COPY_UNIFORMS, "");
		s = once(s, WarpShaders.dhUniforms(), BLOCK);
		if (clipFirst) {
			s = once(s, "uniform vec4 orbKeep;\n", ""); // (in the block)
		}
		for (String[] v : VARYINGS) {
			s = once(s, "in " + v[0] + "\n", "layout(location = " + v[1] + ") in " + v[0] + "\n");
		}
		return s;
	}

	private static String once(String s, String from, String to) {
		int at = s.indexOf(from);
		if (at < 0 || s.indexOf(from, at + 1) >= 0) {
			throw new IllegalStateException("not found once in Distant Horizons' Blaze terrain shader: " + from.trim());
		}
		return s.substring(0, at) + to + s.substring(at + from.length());
	}
}
