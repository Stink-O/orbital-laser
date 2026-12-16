import dev.orbital.client.warp.WarpShaders;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Writes every variant of the warped terrain shaders as one flat GLSL file each (includes inlined, the pipeline's defines on top),
 * so tools/ShaderCheck.java can compile them with the game's own compiler options. Needs the shaders of the game and of Sodium,
 * which are not in this repository: unzip `assets/minecraft/shaders` from the game's jar and `assets/sodium/shaders` from Sodium's.
 *
 *   javac -d build/warpdump common/src/client/java/dev/orbital/client/warp/WarpShaders.java tools/WarpDump.java
 *   java -cp build/warpdump WarpDump ASSETS_DIR OUT_DIR
 *   java ... tools/ShaderCheck.java OUT_DIR/*.vsh OUT_DIR/*.fsh
 *
 * ASSETS_DIR holds `minecraft/shaders/...` and `sodium/shaders/...`. Each variant is written twice: warped (`warp_`) and, as a
 * control that the flattening is right, as the game has it (`plain_`), so a failure of only the warped one is the warp's.
 */
public class WarpDump {
	static Path assets;

	public static void main(String[] args) throws Exception {
		assets = Path.of(args[0]);
		Path out = Path.of(args[1]);
		Files.createDirectories(out);
		Path warps = Path.of("common/src/client/resources/assets/orbitallaser/shaders/warp");
		List<String[]> variants = new ArrayList<>();
		// (the game's terrain pipelines: RenderPipelines' SOLID/CUTOUT/TRANSLUCENT_TERRAIN with and without multi-draw, OIT_TERRAIN's stages)
		Map<String, String> game = new LinkedHashMap<>();
		game.put("solid", "");
		game.put("cutout", "#define ALPHA_CUTOUT 0.5\n");
		game.put("translucent", "#define ALPHA_CUTOUT 0.1\n");
		String oit = "#define OIT\n#define OIT_WAVELET_RANK 2\n#define OIT_COEFF_COUNT 8\n#define OIT_COEFF_ATTACHMENT_COUNT 2\n#define ALPHA_CUTOUT 0.1\n";
		game.put("oit_depth_bounds", oit + "#define OIT_ALPHA_ONLY\n#define OIT_DEPTH_BOUNDS\n");
		game.put("oit_transmittance", oit + "#define OIT_ALPHA_ONLY\n#define OIT_TRANSMITTANCE\n");
		game.put("oit_accumulate", oit + "#define OIT_ACCUMULATE\n");
		Map<String, String> sodium = new LinkedHashMap<>();
		String sod = "#define USE_VERTEX_COMPRESSION\n#define USE_FOG\n";
		sodium.put("solid", sod);
		sodium.put("cutout", sod + "#define ALPHA_CUTOUT 0.5\n");
		sodium.put("translucent", sod + "#define ALPHA_CUTOUT 0.01\n");
		sodium.put("oit_depth_bounds", sod + oit + "#define OIT_ALPHA_ONLY\n#define OIT_DEPTH_BOUNDS\n");
		sodium.put("oit_transmittance", sod + oit + "#define OIT_ALPHA_ONLY\n#define OIT_TRANSMITTANCE\n");
		sodium.put("oit_accumulate", sod + oit + "#define OIT_ACCUMULATE\n");
		for (String name : new String[] {"fold", "worldeater", "earthquake", "orrery"}) {
			String vwarp = Files.readString(warps.resolve(name + "_vertex.glsl"));
			String fwarp = Files.readString(warps.resolve(name + "_fragment.glsl"));
			for (WarpShaders.Kind kind : WarpShaders.Kind.values()) {
				boolean vanilla = kind == WarpShaders.Kind.VANILLA;
				Path base = assets.resolve(vanilla ? "minecraft/shaders/core/terrain" : "sodium/shaders/blocks/block_layer_opaque");
				String vsh = Files.readString(Path.of(base + ".vsh"));
				String fsh = Files.readString(Path.of(base + ".fsh"));
				for (Map.Entry<String, String> v : (vanilla ? game : sodium).entrySet()) {
					for (boolean multi : vanilla ? new boolean[] {false, true} : new boolean[] {false}) {
						// (ORB_DROP_BACKS: the pipelines of a warp WarpShaders.dropsBacks, WarpRender.build)
						String defs = v.getValue() + (multi ? "#define MULTIDRAW_TERRAIN\n" : "") + (WarpShaders.dropsBacks(name) ? "#define ORB_DROP_BACKS\n" : "");
						String tag = kind.name().toLowerCase() + "_" + v.getKey() + (multi ? "_multi" : "");
						write(out, "plain_" + tag + ".vsh", flatten(vsh, defs));
						write(out, "plain_" + tag + ".fsh", flatten(fsh, defs));
						write(out, "warp_" + name + "_" + tag + ".vsh", flatten(WarpShaders.patch(kind, false, vsh, vwarp), defs));
						write(out, "warp_" + name + "_" + tag + ".fsh", flatten(WarpShaders.patch(kind, true, fsh, fwarp), defs));
					}
				}
			}
		}
		System.out.println("wrote the variants to " + out);
	}

	static void write(Path dir, String name, String text) throws Exception {
		Files.writeString(dir.resolve(name), text);
	}

	static final Pattern INCLUDE = Pattern.compile("^\\s*#include\\s*<([^:>]+):([^>]+)>\\s*$", Pattern.MULTILINE);

	/** The source with its includes inlined and `defs` after its `#version` line (as the game's compiler gives the pipeline's defines). */
	static String flatten(String source, String defs) throws Exception {
		String s = inline(source.replace("\r\n", "\n"), 0);
		int nl = s.indexOf('\n');
		int extensions = nl;
		// (`#version` first, then the defines: the extension lines may come between, and stay in front of them)
		return s.substring(0, nl + 1) + defs + s.substring(nl + 1);
	}

	static String inline(String s, int depth) throws Exception {
		if (depth > 8) {
			throw new IllegalStateException("includes too deep");
		}
		Matcher m = INCLUDE.matcher(s);
		StringBuilder out = new StringBuilder();
		int at = 0;
		while (m.find()) {
			out.append(s, at, m.start());
			Path file = assets.resolve(m.group(1) + "/shaders/include/" + m.group(2));
			out.append("\n").append(inline(Files.readString(file).replace("\r\n", "\n"), depth + 1)).append("\n");
			at = m.end();
		}
		out.append(s.substring(at));
		return out.toString();
	}
}
