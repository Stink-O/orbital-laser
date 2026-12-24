package dev.orbital.client.warp;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Joins a world warp to a shader pack's terrain program, as Iris has it after its own patching for Sodium's terrain (its
 * SodiumTransformer: `_vert_init()` unpacks the vertex, everything of the pack reads what it left in `_vert_position`,
 * `_vert_color`, `irs_Normal`). Only text, as {@link WarpShaders}: it knows nothing of the game or of Iris.
 *
 * <ul>
 * <li>Vertex: straight after `_vert_init();` the vertex goes through `world_warp` and the moved one is put back in the same globals,
 * with its normal and tangent turned the way the land round it turned: the pack then lights, waves and shades land that is simply
 * somewhere else, in its shadow map too.</li>
 * <li>Fragment: what the pack reads from the block atlas goes through `world_fragment`, so cracks, rock and embers are painted into
 * the pack's own albedo and the pixels the warp leaves out are left out. `sprite` is white and the texel stands in for the tint, as
 * for Distant Horizons' land (WarpShaders.dhFragment).</li>
 * </ul>
 *
 * The warp's own names get a prefix first: a pack is free to have an `hash` or a struct of the same name. A text that is not as
 * expected throws IllegalStateException: the caller leaves the land still.
 */
public final class IrisWarpText {
	private IrisWarpText() {}

	private static final Pattern INIT = Pattern.compile("_vert_init\\s*\\(\\s*\\)\\s*;");
	private static final Pattern MAIN = Pattern.compile("\\bvoid\\s+main\\s*\\(\\s*(?:void)?\\s*\\)\\s*\\{");
	/** A read of the block atlas, by the names Iris gives unit 0. */
	private static final Pattern READ = Pattern.compile("\\b(texture|textureLod|textureGrad)\\s*\\(\\s*(gtexture|tex|u_BlockTex|Sampler0)\\s*,");
	private static final Pattern GLOBAL = Pattern.compile("^(?:(?:struct)\\s+(\\w+)|(?:const\\s+)?\\w+(?:\\[\\d*\\])?\\s+(\\w+)\\s*(?:\\[\\d*\\])?\\s*[(=;])", Pattern.MULTILINE);
	/** What the two halves share with the code round them: not the warp's own. */
	private static final Set<String> KEPT = Set.of("sprite", "main");
	/** How far from the vertex, blocks, the land is asked where it went for the way it turned. */
	private static final String STEP = "0.1";

	/** The names `warp` declares at the top level (functions, constants, structs, globals). */
	static Set<String> globals(String warp) {
		Set<String> out = new LinkedHashSet<>();
		Matcher m = GLOBAL.matcher(topLevel(warp));
		while (m.find()) {
			String n = m.group(1) != null ? m.group(1) : m.group(2);
			if (!KEPT.contains(n)) {
				out.add(n);
			}
		}
		return out;
	}

	/** `s` with what is inside braces left out. */
	private static String topLevel(String s) {
		StringBuilder b = new StringBuilder();
		int depth = 0;
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c == '}') {
				depth--;
			}
			if (depth == 0 || c == '\n') {
				b.append(c);
			}
			if (c == '{') {
				depth++;
			}
		}
		return b.toString();
	}

	/** The warp's GLSL with its top-level names prefixed `orbw_`, its comments gone and the fog it reads written out (there are no macros here). */
	static String own(String warp) {
		String s = warp.replace("\r\n", "\n").replaceAll("(?m)//.*$", "").replaceAll("(?s)/\\*.*?\\*/", "");
		if (s.contains("#")) {
			throw new IllegalStateException("the warp's GLSL has a directive");
		}
		Set<String> names = globals(s);
		StringBuilder b = new StringBuilder(s.length() + 8192);
		Matcher m = Pattern.compile("\\b[A-Za-z_]\\w*\\b").matcher(s);
		while (m.find()) {
			String n = m.group();
			m.appendReplacement(b, names.contains(n) ? "orbw_" + n : n.equals("orbFog") ? "vec4(0.0, orbCopyNow.y, 0.0, orbCopyNow.y)" : n);
		}
		return m.appendTail(b).toString();
	}

	private static String afterHeader(String source, String insert) {
		Matcher m = Pattern.compile("(?m)^[ \\t]*#(?:version|extension)\\b.*$").matcher(source);
		int at = -1;
		while (m.find()) {
			at = m.end();
		}
		if (at < 0) {
			throw new IllegalStateException("a shader pack's terrain shader has no #version");
		}
		return source.substring(0, at) + "\n" + insert + source.substring(at);
	}

	/**
	 * Iris' patched vertex shader with the warp joined. `varyings`: hand the fragment shader where the pixel is and was (not with a
	 * geometry or tessellation stage between them, which would not pass them on).
	 */
	public static String vertex(String source, String warp, boolean varyings) {
		Matcher m = INIT.matcher(source);
		if (!m.find()) {
			throw new IllegalStateException("_vert_init() not found in Iris' terrain vertex shader");
		}
		String call = m.group();
		int at = m.start();
		if (m.find()) {
			throw new IllegalStateException("_vert_init() is called twice in Iris' terrain vertex shader");
		}
		if (!source.contains("iris_RegionOffset") || !source.contains("_get_draw_translation")) {
			throw new IllegalStateException("Iris' terrain vertex shader does not place its sections as expected");
		}
		boolean offset = Pattern.compile("_get_draw_translation\\s*\\(\\s*_draw_id\\s*\\)\\s*\\)\\s*-\\s*u_CameraOffset").matcher(source).find();
		boolean normal = Pattern.compile("\\birs_Normal\\s*=\\s*decodeOct24").matcher(source).find();
		StringBuilder j = new StringBuilder(call).append("\n{\n")
				.append("vec3 orbT = iris_RegionOffset + _get_draw_translation(_draw_id)").append(offset ? " - u_CameraOffset" : "").append(";\n")
				.append("vec3 orbPos = _vert_position + orbT;\n")
				.append("uint orbC = uint(orbCopyNow.x + 0.5);\n")
				.append("orbw_warp_section = orbT;\n")
				.append("orbw_Warped orbW = orbw_world_warp(orbPos, orbC);\n");
		if (normal) {
			// (only where the land moved: two points beside the vertex in its face, asked where they went; a point across a tear from it
			// went elsewhere, and says nothing of how this face turned)
			j.append("if (dot(orbW.pos - orbPos, orbW.pos - orbPos) > 0.0001) {\n")
					.append("vec3 orbTn = irs_Tangent.xyz;\n")
					.append("vec3 orbBn = cross(irs_Normal, orbTn);\n")
					.append("vec3 orbA = orbw_world_warp(orbPos + orbTn * ").append(STEP).append(", orbC).pos - orbW.pos;\n")
					.append("vec3 orbB = orbw_world_warp(orbPos + orbBn * ").append(STEP).append(", orbC).pos - orbW.pos;\n")
					.append("float orbLa = length(orbA);\nfloat orbLb = length(orbB);\n")
					.append("vec3 orbN = cross(orbA, orbB);\n")
					.append("if (orbLa > 0.02 && orbLa < 0.5 && orbLb > 0.02 && orbLb < 0.5 && length(orbN) > 0.0001) {\n")
					.append("irs_Normal = normalize(orbN);\n")
					.append("irs_Tangent.xyz = orbA / orbLa;\n")
					.append("}\n}\n");
		}
		j.append("_vert_position = orbW.pos - orbT;\n")
				.append("_vert_color.rgb *= max(orbW.tint, vec3(0.0));\n");
		if (varyings) {
			j.append("orbHome = orbPos;\norbAt = orbW.pos;\n")
					.append("orbLight = vec2(_vert_tex_light_coord.y, _vert_tex_light_coord.x) / 16.0;\n")
					.append("orbCut = orbW.tint.r < 0.0 ? 1.0 : 0.0;\n");
		}
		j.append("}\n");
		String s = source.substring(0, at) + j + source.substring(at + call.length());
		return afterHeader(s, WarpShaders.BLOCK
				+ (varyings ? "out vec3 orbHome;\nout vec3 orbAt;\nout vec2 orbLight;\nout float orbCut;\n" : "")
				+ own(warp) + "\n");
	}

	/** Iris' patched fragment shader with the warp joined (only with the varyings of {@link #vertex}). */
	public static String fragment(String source, String warp) {
		String body = source;
		StringBuilder b = new StringBuilder(body.length() + 256);
		Matcher m = READ.matcher(body);
		int from = 0;
		int reads = 0;
		while (m.find(from)) {
			int end = close(body, body.indexOf('(', m.start()));
			b.append(body, from, m.start()).append("orbRead(").append(body, m.start(), end + 1).append(")");
			from = end + 1;
			reads++;
		}
		body = b.append(body.substring(from)).toString();
		if (reads == 0) {
			// (no read it knows: at least the pixels the warp leaves out)
			Matcher mm = MAIN.matcher(body);
			if (!mm.find()) {
				throw new IllegalStateException("no main in Iris' terrain fragment shader");
			}
			body = body.substring(0, mm.end()) + "\norbRead(vec4(1.0));\n" + body.substring(mm.end());
		}
		return afterHeader(body, WarpShaders.BLOCK
				+ "in vec3 orbHome;\nin vec3 orbAt;\nin vec2 orbLight;\nin float orbCut;\n"
				+ "vec4 sprite(vec2 uv, uint layer) {\nreturn vec4(1.0);\n}\n"
				+ own(warp) + "\n"
				+ "vec4 orbRead(vec4 c) {\n"
				+ "vec3 n = abs(cross(dFdx(orbHome), dFdy(orbHome)));\n"
				+ "vec3 w = orbHome + orbWarp[4].xyz + orbWarp[5].xyz;\n"
				+ "vec2 uv = fract(n.y >= n.x && n.y >= n.z ? w.xz : n.x >= n.z ? w.zy : w.xy);\n"
				+ "orbw_Painted p = orbw_world_fragment(orbw_Fragment(orbHome, orbAt, uv, 0u, c, orbLight, orbCut, uint(orbCopyNow.x + 0.5), gl_FrontFacing));\n"
				+ "if (p.color.a < 0.0) {\ndiscard;\n}\n"
				+ "return vec4(p.color.rgb, c.a);\n"
				+ "}\n");
	}

	/** The index of the bracket that closes the one at `open`. */
	private static int close(String s, int open) {
		int depth = 0;
		for (int i = open; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c == '(') {
				depth++;
			} else if (c == ')' && --depth == 0) {
				return i;
			}
		}
		throw new IllegalStateException("an unclosed call in Iris' terrain fragment shader");
	}
}
