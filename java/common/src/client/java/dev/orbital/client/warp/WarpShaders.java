package dev.orbital.client.warp;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Joins a world warp (the GLSL tools/build_warp.py translates from the original's WGSL) to a terrain shader's source: the game's
 * own terrain shader (core/terrain.vsh and .fsh) or Sodium's (blocks/block_layer_opaque). Only text: it knows nothing of the game,
 * so tools/WarpDump.java can run it to check every variant with the same compiler the game uses.
 *
 * The fork's warp goes in `terrain_vertex` and the fragments (gfx/warp.rs): `world_warp` moves every vertex and gives it a tint
 * (red under 0 leaves its faces out), `world_fragment` paints every pixel with where it really is, where it is drawn, its texture,
 * light and colour. Here that is: the vertex's camera-relative position goes through `world_warp`, the pre-warp position, the
 * drawn one, the light, the cut and the copy's number go to the fragment shader through varyings 5 to 9 (firstVarying), and the fragment shader
 * runs `world_fragment` in place of its texture read. The copy's number is the block's `orbCopyNow.x`: 0 for the land, 1 for the
 * second draw of the land render.warp-on's copies ask for (WarpRender.copyPass).
 *
 * `sprite(uv, layer)`: the fork's sprites are an array texture, every face's uv 0 to 1 over its sprite, repeating. Minecraft's are
 * one atlas, so the fragment shader finds the sprite's rectangle in the OrbitalSprites texture (WarpSprites writes it: per 4 by 4
 * texels of the atlas, the rectangle of the sprite there, as two words) and gives the warp a uv local to it; `sprite` takes that
 * uv back to the atlas, repeating inside the rectangle.
 *
 * A patch that does not find the text it changes throws IllegalStateException (a game or Sodium of another version): the caller
 * leaves the warp off and says so once.
 */
public final class WarpShaders {
	private WarpShaders() {}

	public enum Kind {
		/** The game's terrain shader: core/terrain, a uniform block for the camera, `Sampler0` for the atlas. */
		VANILLA,
		/** Sodium's: blocks/block_layer_opaque, a uniform block `u_Globals`, `u_BlockTex` for the atlas. */
		SODIUM
	}

	/**
	 * Whether a warp's terrain pipelines keep the pipeline's own back-face culling (the game's and Sodium's both cull). The fork's warp
	 * pipelines draw every face's back too, "since what the warp turns over stays drawn"; but the game's meshes draw a crossed plant (short
	 * grass, flowers, crops, sugar cane, ...) as two quads on each plane, one facing each way, expecting the culling to leave one of them
	 * out. Drawn both, the two sit at the same depth within a rounding or two and fight for every pixel (each with its texture the other
	 * way round: the grass "z-fights with itself"), on the land the warp moves and on the land it leaves alone. `-Dorbital.warp.cull=off`
	 * draws every warp's pipelines with no culling, as before 2026-12-12, for comparing. A warp that turns no
	 * face over needs no backs, so it culls as the game does and draws unmoved land exactly as the game does. The others deal with
	 * backs in their pixels (the World Eater and the Earthquake drop them in `world_fragment`; the Fold shows some on purpose, the
	 * sheet's underside, and drops the rest). The Orrery turns islands as a whole (a rotation and a move,
	 * then a snap to the block grid, which cannot turn a face over), and has no use for a back.
	 */
	public static boolean culls(String warp) {
		return CULLED.contains(warp) && !"off".equals(System.getProperty("orbital.warp.cull"));
	}

	private static final java.util.Set<String> CULLED = java.util.Set.of("orrery");

	/**
	 * Whether the joined fragment shader drops the backs of faces for a warp (`ORB_DROP_BACKS`, WarpRender.build defines it), in the layers
	 * where the game's meshes draw faces in pairs (cutout, translucent: `ALPHA_CUTOUT` is defined there, not in the solid layer, whose
	 * lean variants must not discard): the Fold's, which cannot cull (it turns land over and draws the sheet's underside) and whose own
	 * pixels leave out the backs of caves and sealed rooms only in the sheet's seconds. What it keeps is the Fold's own idea of an
	 * underside: a top face seen from under (`orbN3` pointing down), the rock the land shows from below. `-Dorbital.warp.backs=off`:
	 * left out, for comparing.
	 */
	public static boolean dropsBacks(String warp) {
		return DROPPED.contains(warp) && !"off".equals(System.getProperty("orbital.warp.backs"));
	}

	private static final java.util.Set<String> DROPPED = java.util.Set.of("fold");

	/** The warp's uniform block, which both stages declare: the fork's `globals.warp` and the few fields the warps read besides. */
	public static final String BLOCK = "layout(std140) uniform OrbitalWarp {\n"
			+ "    vec4 orbWarp[6];\n"
			+ "    vec4 orbSky;\n"
			+ "    vec4 orbSun;\n"
			+ "    mat4 orbViewProj;\n"
			+ "    vec4 orbWarpData[64];\n"
			+ "    vec4 orbCopyNow;\n"
			// (Fold round 2, `after`: the band where the real land thins out into FoldNative's grid (in, out, blocks across the ground; out 0:
			// none; z 1: blended into the seam's picture; w 1: that picture is the far land's, FoldFar's), and the zone round the target the real
			// land is kept in (x, z from the camera, radius, its share): FoldNative.seamNow)
			+ "    vec4 orbSeam;\n"
			+ "    vec4 orbZone;\n"
			// (Fold round 2, `blend`: where FoldNative's field holds land (its corner x, z from the camera, 1 / its size, on): FoldNative.fieldHasNow)
			+ "    vec4 orbFieldHas;\n"
			+ "};\n";

	/** Where a function definition begins: the glue goes before the first one, so every declaration of the shader is above it. */
	private static final Pattern FIRST_FUNCTION = Pattern.compile("^(?:float|vec2|vec3|vec4|void|int|uint|uvec3|bool)\\s+\\w+\\s*\\(", Pattern.MULTILINE);
	private static final Pattern MAIN = Pattern.compile("^void\\s+main\\s*\\(\\s*\\)\\s*\\{", Pattern.MULTILINE);

	/** The shader `source` of `kind` and stage with the warp in `warp` (the generated GLSL for that stage) joined to it. */
	public static String patch(Kind kind, boolean fragment, String source, String warp) {
		String s = source.replace("\r\n", "\n");
		int base = firstVarying(s, fragment);
		return fragment ? fragment(kind, s, warp, base) : vertex(kind, s, warp, base);
	}

	private static final Pattern LOCATION = Pattern.compile("^layout\\s*\\(\\s*location\\s*=\\s*(\\d+)\\s*\\)\\s*(?:flat\\s+)?(in|out)\\b", Pattern.MULTILINE);

	/**
	 * The first of the five varyings the warp's two stages share: 5, or past the highest the shader uses. Another mod may have added its
	 * own by the time the source gets here: Sodium Extra (its fog's shapes) takes 4 and 5 of Sodium's, in both stages alike. Only what
	 * passes between the stages counts (the vertex stage's outputs, the fragment stage's inputs): the game's vertex stage takes its
	 * vertices' attributes at inputs 0 to 5 and its fragment stage writes its colours at outputs from 0.
	 */
	static int firstVarying(String source, boolean fragment) {
		int first = 5;
		Matcher m = LOCATION.matcher(source);
		while (m.find()) {
			if (m.group(2).equals(fragment ? "in" : "out")) {
				first = Math.max(first, Integer.parseInt(m.group(1)) + 1);
			}
		}
		return first;
	}

	/**
	 * The fork's `globals.fog`, of which the warps read where the land ends (the Fold: the least of its two ends). The game's own
	 * fog, or, while far land is drawn past it (`orbCopyNow.y` over 0: Distant Horizons', DhWarp), that land's reach in blocks, as
	 * Horizon's fog is its far terrain's.
	 */
	private static String fogOf(Kind kind) {
		String game = kind == Kind.VANILLA
				? "vec4(FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd)"
				: "vec4(u_EnvironmentFog, u_RenderFog)";
		return "(orbCopyNow.y > 0.0 ? vec4(0.0, orbCopyNow.y, 0.0, orbCopyNow.y) : " + game + ")";
	}

	// ---- Distant Horizons' far land (its OpenGL renderer's terrain shader, terrain/gl/vert.vert and frag.frag of 3.3.4) ----------

	/**
	 * The Orrery's saved copy of the land (job W2, CopyClient.clipMask): 22 by 22 chunks' bits from the corner orbCopyGrid.xy (blocks, from the camera, as orbHome is), which the far land's fragment
	 * shader leaves out (the copy draws that land). Plain uniforms in the OpenGL program; fields of the block in the Blaze one (DhBlazeShaders).
	 */
	static final String COPY_UNIFORMS = "uniform uvec4 orbCopyBits[4];\nuniform vec4 orbCopyGrid;\n";

	/** What both stages of Distant Horizons' terrain program declare: the OrbitalWarp block's fields as plain uniforms (DhWarp sets them). */
	private static final String DH_UNIFORMS = "uniform vec4 orbWarp[6];\n"
			+ "uniform vec4 orbSky;\n"
			+ "uniform vec4 orbSun;\n"
			+ "uniform mat4 orbViewProj;\n"
			+ "uniform vec4 orbWarpData[64];\n"
			+ "uniform vec4 orbCopyNow;\n"
			+ "uniform vec4 orbFogU;\n"
			+ "uniform float orbOwnY;\n"
			+ "uniform vec4 orbPlain;\n"
			+ "#define orbFog orbFogU\n";

	/** The OrbitalWarp block's fields as plain uniforms, as Distant Horizons' terrain program declares them (FoldNative's grid too). */
	static String dhUniforms() {
		return DH_UNIFORMS;
	}

	/**
	 * Distant Horizons' terrain vertex shader with the warp in `warp` joined to it: its camera-relative position (after its own
	 * small offsets and earth curve) goes through `world_warp` as the game's terrain's does, `warp_section` the corner of the LOD
	 * buffer the vertex is of (the fork's "corner of the section or far tile": its height is the level's lowest, so a warp can
	 * tell far land from a section's, as the Earthquake's does to leave it where it is). `orbOwnY` 1 gives the vertex's own height
	 * in its place, so such a warp moves the far land too (`/orbital dhwarp all`, for trying).
	 */
	public static String dhVertex(String source, String warp) {
		String s = source.replace("\r\n", "\n");
		String early = "\n// ---- Orbital Laser: the world warp ----\n"
				+ DH_UNIFORMS
				+ "out vec3 orbHome;\n"
				+ "out vec3 orbAt;\n"
				+ "out vec2 orbLight;\n"
				+ "out float orbCut;\n"
				+ warp
				+ "// ---- end of the world warp ----\n\n";
		early += (DEBUG ? "flat out uint orbMat;\n" : "") + "uniform vec3 orbSeal;\n";
		// (from 3.5 it reads its vertices out of a texture, with functions it includes first, in an #if of its own: the warp goes after them)
		boolean decoded = s.contains("DhVertex vertex = dh_decodeVertex(");
		int own = decoded ? s.indexOf("layout(location = 0) out ") : 0;
		if (own < 0) {
			throw new IllegalStateException("Distant Horizons' terrain shader's outputs were not found");
		}
		s = s.substring(0, own) + insertBeforeFirstFunction(s.substring(own), early);
		String material = decoded ? "vertex.material" : "irisData.x";
		// (the seal, DhWarp.seal: each quad's corners pushed out further along Distant Horizons' own small offset, its water's by
		// orbSeal.x and the rest by orbSeal.y blocks for every 1,000 blocks it lies from the player, before the warp: neighbours overlap,
		// so the long edges of its merged quads, drawn straight between their warped ends, leave no gap where a shorter neighbour's corner
		// lies on them (a T-junction) and the land is bent. 0 and 0: as Distant Horizons draws it)
		s = replaceOnce(s, "    float mx = (mirco & 1u)!=0u ? uMircoOffset : 0.0;",
				"    float orbMicro = uMircoOffset + min((" + material + " == 12u ? orbSeal.x : orbSeal.y) * length(vertexWorldPos.xz) * 0.001, orbSeal.z);\n"
				+ "    float mx = (mirco & 1u)!=0u ? orbMicro : 0.0;");
		s = replaceOnce(s, "    float mz = (mirco & 16u)!=0u ? uMircoOffset : 0.0;", "    float mz = (mirco & 16u)!=0u ? orbMicro : 0.0;");
		s = replaceOnce(s, "    gl_Position = uCombinedMatrix * vec4(vertexWorldPos, 1.0);",
				(DEBUG ? "    orbMat = " + material + ";\n" : "")
				+ "    vec3 orbPos = vertexWorldPos;\n"
				+ "    warp_section = vec3(uModelOffset.x, mix(uModelOffset.y, orbPos.y, orbOwnY), uModelOffset.z);\n"
				+ "    Warped orbW = Warped(orbPos, vec3(1.0));\n"
				+ "    if (orbPlain.x < 0.5) {\n"
				+ "        orbW = world_warp(orbPos, 0u);\n"
				+ "    }\n"
				+ "    orbHome = orbPos;\n"
				+ "    orbAt = orbW.pos;\n"
				// (its light byte is block light over sky light, whatever its shader calls them: LodQuadBuilder packs `sky | block << 4`)
				+ "    orbLight = vec2(float(lights % 16u), float(lights / 16u));\n"
				+ "    orbCut = orbW.tint.r < 0.0 ? 1.0 : 0.0;\n"
				+ "    vertexColor.rgb *= orbW.tint;\n"
				+ "    vertexWorldPos = orbW.pos;\n"
				+ "    gl_Position = uCombinedMatrix * vec4(vertexWorldPos, 1.0);\n"
				// (FoldNative's later reads after the reveal (Fold round 2, `blend`): its land drawn only to be recorded, every vertex off the screen)
				+ "    if (orbPlain.w > 0.5) {\n"
				+ "        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);\n"
				+ "    }");
		return s;
	}

	/**
	 * Distant Horizons' terrain fragment shader with the warp in `warp` joined to it: every pixel goes through `world_fragment`
	 * with the LOD's own colour as its texture and tint (`sprite` is white: a LOD has no block texture to read again; its alpha is
	 * the LOD's, so the Fold makes its water solid as it does the game's), and its clip near the real chunks goes by where the land
	 * really is, not where it is drawn, so the same land is left to them. The fog a warp's pixel takes (`Painted.fog`) is not used:
	 * Distant Horizons fogs its picture afterwards, by its depth.
	 */
	public static String dhFragment(String source, String warp) {
		return dhFragment(source, warp, false);
	}

	/**
	 * As {@link #dhFragment(String, String)}; `clipFirst`: its clip tested before the warp's paint, for the Fold's ripple programs only
	 * (`foldripple`, `foldfar`): left in a whole warp's program, switched off, it still cost the sphere's far land a few ms a frame.
	 */
	public static String dhFragment(String source, String warp, boolean clipFirst) {
		String s = source.replace("\r\n", "\n");
		// (its clip near the real chunks tested before the warp's paint, not after: a pixel it drops costs nothing then. The same test,
		// so the same pixels; the warp's derivatives of the land's place, its only ones, are taken first, where every pixel of the
		// quad is still there, and read after. Only when the warp has no other derivative and the clip is the one this was written for.)
		String hoisted = warp.replaceAll("dFdx\\(f_\\d+\\.home\\)", "orbHomeDx").replaceAll("orbDdy\\(f_\\d+\\.home\\)", "(-orbHomeDy)");
		String body = hoisted.replaceAll("(?m)^\\w+ orbDdy\\(\\w+ v\\) \\{ return -dFdy\\(v\\); \\}$", "");
		boolean earlyClip = clipFirst && !hoisted.equals(warp) && !body.contains("dFdx(") && !body.contains("dFdy(") && !body.contains("orbDdy(")
				&& !body.contains("fwidth(") && s.contains("float worldNoise = bayerMatrix4x4(gl_FragCoord.xy);")
				&& s.contains("if (viewDist < uClipDistance && uClipDistance > 0.0)");
		String early = "\n// ---- Orbital Laser: the world warp ----\n"
				+ DH_UNIFORMS
				+ "in vec3 orbHome;\n"
				+ "in vec3 orbAt;\n"
				+ "in vec2 orbLight;\n"
				+ "in float orbCut;\n"
				// (the Orrery's saved copy of the land (job W2, CopyClient.clipMask): 16 by 16 chunks' bits from the chunk orbCopyGrid.xy; a pixel of
				// land whose home lies in a chunk the copy draws is left to it)
				+ COPY_UNIFORMS
				+ (earlyClip ? "vec3 orbHomeDx;\nvec3 orbHomeDy;\n" : "")
				+ (clipFirst ? "uniform vec4 orbKeep;\n" : "")
				+ "vec4 sprite(vec2 uv, uint layer) {\n"
				+ "    return vec4(1.0);\n"
				+ "}\n"
				+ (earlyClip ? hoisted : warp)
				+ "// ---- end of the world warp ----\n\n";
		s = insertBeforeFirstFunction(s, early + (DEBUG ? DEBUG_DECL : ""));
		// (FoldNative's `early` (Fold round 2): in the ripples' programs its land drawn only in the zone kept round the target, dithered out by
		// its share as the grid takes over; orbKeep's radius 0, as whenever that is off, draws all of it as ever)
		String keep = !clipFirst ? "" : "    if (orbKeep.z > 0.0) {\n"
				+ "        vec2 orbKo = orbHome.xz - orbKeep.xy;\n"
				+ "        float orbN = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));\n"
				+ "        float orbE = fract(52.9829189 * fract(dot(gl_FragCoord.xy + vec2(5.588238, 3.137), vec2(0.06711056, 0.00583715))));\n"
				// (FoldAuto handing over to the grid or back: its share outside the zone in w's whole part, floor(w / 2) / 255; 0, none, as before)
				+ "        float orbO = floor(orbKeep.w * 0.5);\n"
				+ "        if (length(orbKo) >= orbKeep.z * (1.0 - 0.08 * orbE) ? orbN >= orbO / 255.0 : orbN >= orbKeep.w - 2.0 * orbO) {\n"
				+ "            discard;\n"
				+ "        }\n"
				+ "    }\n";
		String clip = !earlyClip ? "" : "    orbHomeDx = dFdx(orbHome);\n"
				+ "    orbHomeDy = dFdy(orbHome);\n"
				+ "    if (orbPlain.z < 0.5) {\n"
				+ "        float orbDist = length(orbHome);\n"
				+ "        if (uDitherDhRendering) {\n"
				+ "            if (smoothstep(uClipDistance, uClipDistance * 1.5, orbDist) <= bayerMatrix4x4(gl_FragCoord.xy) + 0.001) {\n"
				+ "                discard;\n"
				+ "            }\n"
				+ "        } else if (orbDist < uClipDistance && uClipDistance > 0.0) {\n"
				+ "            discard;\n"
				+ "        }\n"
				+ "    }\n";
		String copyClip = "    if (orbCopyGrid.z > 0.5) {\n"
				+ "        ivec2 orbCc = ivec2(floor((orbHome.xz - orbCopyGrid.xy) / 16.0));\n"
				+ "        if (orbCc.x >= 0 && orbCc.x < 22 && orbCc.y >= 0 && orbCc.y < 22) {\n"
				+ "            int orbCi = orbCc.x + orbCc.y * 22;\n"
				+ "            if (((orbCopyBits[orbCi >> 7][(orbCi >> 5) & 3] >> uint(orbCi & 31)) & 1u) != 0u) {\n"
				+ "                discard;\n"
				+ "            }\n"
				+ "        }\n"
				+ "    }\n";
		// (from 3.4 its blockFaceUv counts on from block to block, not from 0 to 1 in each)
		String uv = s.contains("vec3 pos = fract(") ? "blockFaceUv()" : "fract(blockFaceUv())";
		s = replaceOnce(s, "    float viewDist = length(vertexWorldPos);",
				copyClip
				+ clip
				+ (earlyClip ? keep : "")
				+ "    if (orbPlain.y < 0.5) {\n"
				+ "        Painted orbP = world_fragment(Fragment(orbHome, orbAt, " + uv + ", 0u, fragColor, orbLight, orbCut, 0u, gl_FrontFacing));\n"
				+ "        if (orbP.color.a < 0.0) {\n"
				+ "            discard;\n"
				+ "        }\n"
				+ "        fragColor = orbP.color;\n"
				+ "    }\n"
				+ (earlyClip ? "" : keep)
				+ (DEBUG ? DEBUG_PAINT : "")
				+ "    float viewDist = length(orbHome);");
		return s;
	}

	/**
	 * For finding what shows where (`-Dorbital.dhwarp.debug=on`, then `mcctl dhwarp debug N`; measuring only, never on by default): the
	 * far land's pixels painted by what they are. 1 the faces the sky doesn't reach seen from the front (the warp paints them near black
	 * from the fold on: "no window on the void"), 2 faces seen from behind, 3 water, 4 each buffer its own colour, 5 by the face's side
	 * (down yellow, north/south green, west/east blue), 7 the land the sky reaches white and the rest as 1.
	 */
	public static final boolean DEBUG = "on".equals(System.getProperty("orbital.dhwarp.debug"));
	private static final String DEBUG_DECL = "flat in uint orbMat;\nuniform vec4 orbDebug;\nuniform vec3 uModelOffset;\n";
	private static final String DEBUG_PAINT = "    {\n"
			+ "        int orbDm = int(orbDebug.x + 0.5);\n"
			+ "        bool orbDim = orbLight.x < 5.0;\n"
			+ "        if (orbDm == 1 && orbDim && gl_FrontFacing) { fragColor = vec4(1.0, 0.0, 1.0, 1.0); }\n"
			+ "        if (orbDm == 2 && !gl_FrontFacing) { fragColor = vec4(1.0, 0.0, 0.0, 1.0); }\n"
			+ "        if (orbDm == 3 && orbMat == 12u) { fragColor = vec4(0.0, 1.0, 1.0, 1.0); }\n"
			+ "        if (orbDm == 4) { vec3 h = fract(sin(vec3(dot(uModelOffset.xz, vec2(12.9898, 78.233)), dot(uModelOffset.xz, vec2(39.3468, 11.135)), dot(uModelOffset.xz, vec2(73.156, 52.235)))) * 43758.5453); fragColor = vec4(h, 1.0); }\n"
			+ "        if (orbDm == 5) { if (vNormalIndex == 0u) { fragColor = vec4(1.0, 1.0, 0.0, 1.0); } else if (vNormalIndex == 2u || vNormalIndex == 3u) { fragColor = vec4(0.0, 0.8, 0.0, 1.0); } else if (vNormalIndex >= 4u) { fragColor = vec4(0.0, 0.0, 1.0, 1.0); } }\n"
			+ "        if (orbDm == 7) { fragColor = orbDim ? (gl_FrontFacing ? vec4(1.0, 0.0, 1.0, 1.0) : vec4(1.0, 0.0, 0.0, 1.0)) : vec4(1.0); }\n"
			+ "    }\n";

	private static String vertex(Kind kind, String s, String warp, int base) {
		String early = "\n// ---- Orbital Laser: the world warp ----\n"
				+ "#define orbFog " + fogOf(kind) + "\n"
				+ BLOCK
				+ "layout(location = " + base + ") out vec3 orbHome;\n"
				+ "layout(location = " + (base + 1) + ") out vec3 orbAt;\n"
				+ "layout(location = " + (base + 2) + ") out vec2 orbLight;\n"
				+ "layout(location = " + (base + 3) + ") out float orbCut;\n"
				+ "layout(location = " + (base + 4) + ") flat out uint orbCopy;\n"
				+ warp
				+ "// ---- end of the world warp ----\n\n";
		s = insertBeforeFirstFunction(s, early);
		if (kind == Kind.VANILLA) {
			// (the camera-relative position: through the warp, the section's corner for its `warp_section`)
			s = replaceOnce(s, "vec3 pos = Position + (ChunkPosition - CameraBlockPos) + CameraOffset;",
					"vec3 orbPos = Position + (ChunkPosition - CameraBlockPos) + CameraOffset;\n"
					+ "    warp_section = vec3(ChunkPosition - CameraBlockPos) + CameraOffset;\n"
					+ "    Warped orbW = world_warp(orbPos, uint(orbCopyNow.x + 0.5));\n"
					+ "    vec3 pos = orbW.pos;");
			s = replaceAll(s, "(?m)^(\\s*)vertexColor = (.*);$", "$1vertexColor = ($2) * vec4(orbW.tint, 1.0);", 2);
			s = replaceOnce(s, "texCoord0 = UV0;",
					"texCoord0 = UV0;\n"
					+ "    orbHome = orbPos;\n"
					+ "    orbAt = pos;\n"
					+ "    orbLight = vec2(UV2.y, UV2.x) / 16.0;\n"
					+ "    orbCut = orbW.tint.r < 0.0 ? 1.0 : 0.0;\n"
					+ "    orbCopy = uint(orbCopyNow.x + 0.5);");
		} else {
			if (s.contains("vec3 position = _vert_position + translation;")) {
				s = replaceOnce(s, "vec3 position = _vert_position + translation;",
						"vec3 orbPos = _vert_position + translation;\n"
						+ "    warp_section = translation;\n"
						+ "    Warped orbW = world_warp(orbPos, uint(orbCopyNow.x + 0.5));\n"
						+ "    vec3 position = orbW.pos;");
			} else {
				// (Sodium 0.9.3 and later, the NeoForge 26.3.0.119 builds' only working ones: the translation is from the camera's block
				// and the camera's place within it is taken away after, as vanilla's CameraOffset; the section's corner is the same)
				s = replaceOnce(s, "vec3 position = (_vert_position + translation) - u_CameraOffset;",
						"vec3 orbPos = (_vert_position + translation) - u_CameraOffset;\n"
						+ "    warp_section = translation - u_CameraOffset;\n"
						+ "    Warped orbW = world_warp(orbPos, uint(orbCopyNow.x + 0.5));\n"
						+ "    vec3 position = orbW.pos;");
			}
			s = replaceAll(s, "(?m)^(\\s*)v_Color = (.*);$", "$1v_Color = ($2) * vec4(orbW.tint, 1.0);", 2);
			s = replaceOnce(s, "v_TexCoord = (_vert_tex_diffuse_coord_bias * u_TexCoordShrink) + _vert_tex_diffuse_coord;",
					"v_TexCoord = (_vert_tex_diffuse_coord_bias * u_TexCoordShrink) + _vert_tex_diffuse_coord;\n"
					+ "    orbHome = orbPos;\n"
					+ "    orbAt = position;\n"
					+ "    orbLight = vec2(_vert_tex_light_coord.y, _vert_tex_light_coord.x) * 16.0;\n"
					+ "    orbCut = orbW.tint.r < 0.0 ? 1.0 : 0.0;\n"
					+ "    orbCopy = uint(orbCopyNow.x + 0.5);");
		}
		return s;
	}

	private static String fragment(Kind kind, String s, String warp, int base) {
		boolean vanilla = kind == Kind.VANILLA;
		String sampler = vanilla ? "Sampler0" : "u_BlockTex";
		String atlas = vanilla ? "vec2(TextureSize)" : "(vec2(1.0) / u_TexelSize)";
		String pixel = vanilla ? "1.0f / TextureSize" : "u_TexelSize";
		String uv = vanilla ? "texCoord0" : "v_TexCoord";
		String early = "\n// ---- Orbital Laser: the world warp ----\n"
				+ "#define orbFog " + fogOf(kind) + "\n"
				+ BLOCK
				+ "uniform usampler2D OrbitalSprites;\n"
				// (Fold round 2, `blend`: Distant Horizons' picture as it drew it this frame (FoldNative's grid in it, under the real land's
				// band), which the band's real land is crossfaded into; its share of the picture there, and orbBlend after the fog)
				+ "uniform sampler2D OrbitalSeamColor;\n"
				+ "uniform sampler2D OrbitalFieldHas;\n"
				+ "float orbBlendK = 0.0;\n"
				+ "vec4 orbBlend(vec4 c);\n"
				+ "layout(location = " + base + ") in vec3 orbHome;\n"
				+ "layout(location = " + (base + 1) + ") in vec3 orbAt;\n"
				+ "layout(location = " + (base + 2) + ") in vec2 orbLight;\n"
				+ "layout(location = " + (base + 3) + ") in float orbCut;\n"
				+ "layout(location = " + (base + 4) + ") flat in uint orbCopy;\n"
				+ "vec4 orbRect = vec4(0.0, 0.0, 1.0, 1.0);\n"
				+ "float orbFogTake = 1.0;\n"
				+ "vec4 sprite(vec2 uv, uint layer);\n"
				+ warp
				+ "// ---- end of the world warp ----\n\n";
		s = insertBeforeFirstFunction(s, early);
		// (the fork's `sprite`, here: a texture of the block atlas, in the rectangle of the sprite the pixel is of, repeating)
		String late = "// ---- Orbital Laser: the world warp's pixels ----\n"
				+ "vec4 sprite(vec2 uv, uint layer) {\n"
				+ "    vec2 size = orbRect.zw - orbRect.xy;\n"
				+ "    vec2 at = orbRect.xy + (uv - floor(uv)) * size;\n"
				+ "    vec2 du = dFdx(uv) * size;\n"
				+ "    vec2 dv = dFdy(uv) * size;\n"
				+ "    return sampleNearest(" + sampler + ", at, " + pixel + ", du, dv, sqrt(du * du + dv * dv));\n"
				+ "}\n"
				+ "vec4 orbPaint(vec4 vcolor) {\n"
				+ "    vec2 size = " + atlas + ";\n"
				+ "    uvec2 r = texelFetch(OrbitalSprites, ivec2(clamp(" + uv + ", 0.0, 0.9999) * size * 0.25), 0).rg;\n"
				+ "    if ((r.x | r.y) != 0u) {\n"
				+ "        orbRect = vec4(float(r.x & 0xFFFFu), float(r.x >> 16u), float(r.y & 0xFFFFu), float(r.y >> 16u)) / size.xyxy;\n"
				+ "    }\n"
				+ "    vec2 local = (" + uv + " - orbRect.xy) / (orbRect.zw - orbRect.xy);\n"
				// (FoldNative's band: past its inner edge the land thins out column by column (a hash of the block's column: the face's own
				// block, found a half block in from the face, away from the eye) to nothing at its outer edge, the grid under it; inside the
				// zone kept round the target, by the zone's share. Before the warp's paint, so a column left out costs nothing more)
				+ "    vec3 orbN3 = cross(dFdx(orbHome), dFdy(orbHome));\n"
				+ "    if (orbSeam.y > 0.0 && orbCopy == 0u) {\n"
				// (`blend` (orbSeam.z 1): the band's land crossfaded, eased (a quintic smoothstep: slow at both edges), into Distant Horizons'
				// picture of the grid under it, pixel by pixel, after the fog (orbBlend); no pixel is dropped. Else the columns as before)
				+ "        float orbU = clamp((length(orbHome.xz) - orbSeam.x) / max(orbSeam.y - orbSeam.x, 0.001), 0.0, 1.0);\n"
				+ "        float orbK = orbSeam.z > 0.5 ? orbU * orbU * orbU * (orbU * (orbU * 6.0 - 15.0) + 10.0) : smoothstep(orbSeam.x, orbSeam.y, length(orbHome.xz));\n"
				+ "        if (orbZone.z > 0.0 && length(orbHome.xz - orbZone.xy) < orbZone.z) {\n"
				+ "            orbK = min(orbK, 1.0 - orbZone.w);\n"
				+ "        }\n"
				// (where the field the grid draws from holds no land (Distant Horizons had none there when it was read: fresh land), the real land
				// stays whole: the grid can't stand in for it there, and Sodium's sections there are not cut (FoldNative.pastCut))
				+ "        if (orbFieldHas.w > 0.5) {\n"
				+ "            vec2 orbFu = (orbHome.xz - orbFieldHas.xy) * orbFieldHas.z;\n"
				+ "            if (all(greaterThanEqual(orbFu, vec2(0.0))) && all(lessThan(orbFu, vec2(1.0))) && textureLod(OrbitalFieldHas, orbFu, 0.0).r < 0.5) {\n"
				+ "                orbK = 0.0;\n"
				+ "            }\n"
				+ "        }\n"
				+ "        if (orbSeam.z > 0.5) {\n"
				+ "            orbBlendK = orbK;\n"
				// (polish-far: the far land's picture (FoldFar's grid, orbSeam.w 1) holds nothing at this pixel (its field has no land there):
				// the real land kept whole, not faded to the fog's colour (a pale patch over a lake))
				+ "            if (orbSeam.w > 0.5 && orbK > 0.0 && texelFetch(OrbitalSeamColor, clamp(ivec2(gl_FragCoord.xy), ivec2(0), textureSize(OrbitalSeamColor, 0) - 1), 0).a <= 0.004) {\n"
				+ "                orbBlendK = 0.0;\n"
				+ "            }\n"
				+ "        } else if (orbK > 0.0) {\n"
				+ "            vec3 orbFn = orbN3 * (dot(orbN3, orbHome) > 0.0 ? -1.0 : 1.0) / max(length(orbN3), 1.0e-9);\n"
				+ "            vec2 orbB = floor(orbHome.xz - 0.5 * orbFn.xz + orbWarp[4].xz + orbWarp[5].xz);\n"
				+ "            uint orbH = uint(int(orbB.x)) * 1664525u + uint(int(orbB.y)) * 1013904223u;\n"
				+ "            orbH ^= orbH >> 16u; orbH *= 2246822519u; orbH ^= orbH >> 13u; orbH *= 3266489917u; orbH ^= orbH >> 16u;\n"
				+ "            if (float(orbH >> 8u) * (1.0 / 16777216.0) < orbK) {\n"
				+ "                discard;\n"
				+ "            }\n"
				+ "        }\n"
				+ "    }\n"
				// (the backs a warp does not cull or drop itself, `dropsBacks`: in the layers that draw faces in pairs, a back that is not a top face seen
				// from under; orbN3 points at the eye for a face the way the game draws it, so an underside's points down)
				+ "#if defined(ORB_DROP_BACKS) && defined(ALPHA_CUTOUT)\n"
				+ "    if (!gl_FrontFacing && !(orbN3.y < -0.9 * length(orbN3))) {\n"
				+ "        discard;\n"
				+ "    }\n"
				+ "#endif\n"
				+ "    Painted p = world_fragment(Fragment(orbHome, orbAt, local, 0u, vcolor, orbLight, orbCut, orbCopy, gl_FrontFacing));\n"
				// (ORB_NO_DISCARD: the Fold's lean variants, WarpRender.lean, drawn only while the warp drops no pixel)
				+ "#ifndef ORB_NO_DISCARD\n"
				+ "    if (p.color.a < 0.0) {\n"
				+ "        discard;\n"
				+ "    }\n"
				+ "#endif\n"
				// (`blend`: the translucent layers (water, glass) faded out by their alpha over the band, onto the crossfaded land under them)
				+ "#ifdef ALPHA_CUTOUT\n"
				// (polish-far: over the far land's picture (orbSeam.w 1), which is laid only where the game's depth is sky, the water is made
				// opaque instead and crossfaded into the grid's colour (orbBlend): faded out, it still hid what lay behind it, and over land
				// cut away there the sky's colour showed through it, a pale patch)
				+ "    if (ALPHA_CUTOUT < 0.3 && orbSeam.w > 0.5) {\n"
				+ "        p.color.a = mix(p.color.a, 1.0, orbBlendK);\n"
				+ "    } else if (ALPHA_CUTOUT < 0.3) {\n"
				+ "        p.color.a *= 1.0 - orbBlendK;\n"
				+ "        orbBlendK = 0.0;\n"
				+ "    }\n"
				+ "#endif\n"
				+ "    orbFogTake = p.fog;\n"
				+ "    return p.color;\n"
				+ "}\n\n"
				// (`blend`: the fogged colour mixed with Distant Horizons' picture at this pixel by the band's share; where it drew nothing,
				// the sky behind is taken as the fog's colour)
				+ "vec4 orbBlend(vec4 c) {\n"
				+ "    if (orbBlendK <= 0.0) {\n"
				+ "        return c;\n"
				+ "    }\n"
				+ "    vec4 g = texelFetch(OrbitalSeamColor, clamp(ivec2(gl_FragCoord.xy), ivec2(0), textureSize(OrbitalSeamColor, 0) - 1), 0);\n"
				+ "    vec3 behind = g.a > 0.004 ? g.rgb : " + (vanilla ? "FogColor.rgb" : "u_FogColor.rgb") + ";\n"
				+ "    return vec4(mix(c.rgb, behind, orbBlendK), c.a);\n"
				+ "}\n\n";
		Matcher m = MAIN.matcher(s);
		if (!m.find()) {
			throw new IllegalStateException("no main() in the fragment shader");
		}
		s = s.substring(0, m.start()) + late + s.substring(m.start());
		if (vanilla) {
			s = replaceOnce(s, "vec4 color = (UseRgss == 1 ? sampleRGSS(Sampler0, texCoord0, 1.0f / TextureSize) : sampleNearest(Sampler0, texCoord0, 1.0f / TextureSize)) * vertexColor;",
					"vec4 color = orbPaint(vertexColor);");
			s = replaceAll(s, "return (apply_fog\\(color, sphericalVertexDistance[^;]*);",
					"fogColor.a *= orbFogTake;\n    return orbBlend($1);", 1);
		} else {
			s = replaceOnce(s, "vec4 color = u_UseRGSS ? sampleRGSS(u_BlockTex, v_TexCoord, u_TexelSize) : sampleNearest(u_BlockTex, v_TexCoord, u_TexelSize);\n    color *= v_Color;",
					"vec4 color = orbPaint(v_Color);");
			// (its fog by whatever name: Sodium Extra puts a function of its own in between, sodium_extra_linear_fog)
			s = replaceAll(s, "return (\\w*_?linear_?[Ff]og\\(color, v_FragDistance[^;]*);",
					"fogColor.a *= orbFogTake;\n    return orbBlend($1);", 1);
		}
		return s;
	}

	private static String insertBeforeFirstFunction(String s, String text) {
		Matcher m = FIRST_FUNCTION.matcher(s);
		if (!m.find()) {
			throw new IllegalStateException("no function in the shader to put the warp before");
		}
		return s.substring(0, m.start()) + text + s.substring(m.start());
	}

	private static String replaceOnce(String s, String from, String to) {
		int at = s.indexOf(from);
		if (at < 0) {
			throw new IllegalStateException("not found in the shader: " + from);
		}
		return s.substring(0, at) + to + s.substring(at + from.length());
	}

	private static String replaceAll(String s, String regex, String to, int expected) {
		Matcher m = Pattern.compile(regex).matcher(s);
		int n = 0;
		while (m.find()) {
			n++;
		}
		if (n != expected) {
			throw new IllegalStateException("expected " + expected + " of " + regex + " in the shader, found " + n);
		}
		return Pattern.compile(regex).matcher(s).replaceAll(to);
	}
}
