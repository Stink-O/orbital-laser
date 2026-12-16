import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.shaderc.Shaderc;
import org.lwjgl.util.spvc.Spvc;
import org.lwjgl.util.spvc.SpvcReflectedResource;

/**
 * The GLSL the OpenGL driver is handed for each of the port's pipelines, made offline the way Minecraft 26.3 makes it: the
 * pipeline's shaders through shaderc with GlslCompiler's options, then SPIRV-Cross with GlPipelineRecompiler.decompileShader's
 * (GLSL 330, no 420pack, interface variables renamed `_interface_variable_NN` by location, descriptors `_uniform_SS_BB`), as on a
 * Mac (no ARB_shader_draw_parameters: GLSL_SUPPORT_NONZERO_BASE_INSTANCE off). Writes NAME.vert and NAME.frag per pipeline, and
 * checks that every fragment input has a vertex output OF THE SAME NAME and type (Apple's GL links them by name, whatever their
 * locations), printing a line per pipeline. tools/maccheck/run.sh compiles and links the result on Mesa set up as a Mac.
 *
 *   java -cp LWJGL(core, shaderc, spvc + natives) tools/maccheck/MacGlTranslate.java ASSETS OUT PAIRS...
 *
 * ASSETS holds the game's `assets/minecraft/shaders` (unzipped from its jar: the includes). A PAIR is NAME=VERT,FRAG[,DEFINE...]
 * (files; DEFINE is NAME or NAME=VALUE). Exit 1 if any pipeline fails to translate or its names don't match.
 */
public class MacGlTranslate {
	static Path assets;

	public static void main(String[] args) throws Exception {
		assets = Path.of(args[0]);
		Path out = Path.of(args[1]);
		Files.createDirectories(out);
		int bad = 0;
		for (int i = 2; i < args.length; i++) {
			String a = args[i];
			String name = a.substring(0, a.indexOf('='));
			String[] p = a.substring(a.indexOf('=') + 1).split(",");
			List<String> defines = new ArrayList<>(List.of(p).subList(2, p.length));
			try {
				// (as PipelineBuilder: each uniform, by name, one binding across both stages, in set 0)
				Map<String, Integer> bindings = new LinkedHashMap<>();
				ByteBuffer vspv = spv(Path.of(p[0]), false, defines), fspv = spv(Path.of(p[1]), true, defines);
				bind(vspv, bindings);
				bind(fspv, bindings);
				String vert = toGl(vspv, false);
				String frag = toGl(fspv, true);
				Files.writeString(out.resolve(name + ".vert"), vert);
				Files.writeString(out.resolve(name + ".frag"), frag);
				String why = names(vert, frag);
				if (why != null) {
					bad++;
				}
				System.out.println((why == null ? "OK    " : "NAMES ") + name + "  " + head(frag) + (why == null ? "" : "  " + why));
			} catch (Exception e) {
				bad++;
				System.out.println("FAIL  " + name + "  " + e.getMessage().replace('\n', ' '));
			}
		}
		System.exit(bad == 0 ? 0 : 1);
	}

	/** The #version and #extension lines. */
	static String head(String glsl) {
		List<String> h = new ArrayList<>();
		for (String l : glsl.split("\n")) {
			if (l.startsWith("#version") || l.startsWith("#extension")) {
				h.add(l.trim());
			}
		}
		return String.join("; ", h);
	}

	static final Pattern VARYING = Pattern.compile("^\\s*((?:flat|noperspective|smooth|centroid|sample|\\s)*)(in|out)\\s+(\\w+)\\s+(\\w+)\\s*(\\[[^\\]]*\\])?\\s*;", Pattern.MULTILINE);

	/** Null if every fragment input has a vertex output of its name, type and interpolation; else what doesn't. */
	static String names(String vert, String frag) {
		Map<String, String> outs = new TreeMap<>(), ins = new TreeMap<>();
		Matcher m = VARYING.matcher(vert);
		while (m.find()) {
			if (m.group(2).equals("out")) {
				outs.put(m.group(4), m.group(1).trim() + " " + m.group(3) + (m.group(5) == null ? "" : m.group(5)));
			}
		}
		m = VARYING.matcher(frag);
		while (m.find()) {
			if (m.group(2).equals("in")) {
				ins.put(m.group(4), m.group(1).trim() + " " + m.group(3) + (m.group(5) == null ? "" : m.group(5)));
			}
		}
		List<String> wrong = new ArrayList<>();
		for (Map.Entry<String, String> e : ins.entrySet()) {
			String o = outs.get(e.getKey());
			if (o == null) {
				wrong.add("fragment input " + e.getKey() + " (" + e.getValue().trim() + ") has no vertex output of that name (outputs: " + outs.keySet() + ")");
			} else if (!o.equals(e.getValue())) {
				wrong.add(e.getKey() + ": vertex '" + o.trim() + "', fragment '" + e.getValue().trim() + "'");
			}
		}
		return wrong.isEmpty() ? null : String.join("; ", wrong) + " [ins " + ins.keySet() + "]";
	}

	static final Pattern INCLUDE = Pattern.compile("^#include\\s+<(\\w+):([\\w/.]+)>\\s*$", Pattern.MULTILINE);

	/** `#include <minecraft:x.glsl>` inlined from the game's assets (the game resolves the same through shaderc's callback). */
	static String inline(String src, int depth) throws Exception {
		Matcher m = INCLUDE.matcher(src);
		StringBuilder b = new StringBuilder();
		while (m.find()) {
			Path f = assets.resolve("assets").resolve(m.group(1)).resolve("shaders/include").resolve(m.group(2));
			if (!Files.isRegularFile(f)) {
				f = assets.resolve(m.group(1)).resolve("shaders/include").resolve(m.group(2));
			}
			String inc = depth > 8 ? "" : inline(Files.readString(f), depth + 1);
			m.appendReplacement(b, Matcher.quoteReplacement("#line 1\n" + inc.replaceAll("(?m)^#version.*$", "") + "\n"));
		}
		m.appendTail(b);
		return b.toString();
	}

	/** PipelineBuilder.generateBackendCreateInfo's binding of each descriptor (SPIRVModule.Descriptor.binding: the SPIR-V's words). */
	static void bind(ByteBuffer spv, Map<String, Integer> bindings) {
		long ctx = 0L;
		try (MemoryStack stack = MemoryStack.stackPush()) {
			PointerBuffer out = stack.callocPointer(1);
			IntBuffer words = spv.asIntBuffer();
			check(Spvc.spvc_context_create(out), "context");
			ctx = out.get(0);
			check(Spvc.spvc_context_parse_spirv(ctx, words, words.remaining(), out), "parse");
			long ir = out.get(0);
			check(Spvc.spvc_context_create_compiler(ctx, 0, ir, 0, out), "compiler");
			long compiler = out.get(0);
			check(Spvc.spvc_compiler_create_shader_resources(compiler, out), "resources");
			long res = out.get(0);
			IntBuffer off = stack.callocInt(1);
			for (int type : new int[] {1, 2, 6, 7, 10, 11}) {
				PointerBuffer list = stack.callocPointer(1), count = stack.callocPointer(1);
				check(Spvc.spvc_resources_get_resource_list_for_type(res, type, list, count), "list");
				SpvcReflectedResource.Buffer rs = SpvcReflectedResource.create(list.get(0), (int) count.get(0));
				for (int i = 0; i < count.get(0); i++) {
					SpvcReflectedResource r = rs.get(i);
					int b = bindings.computeIfAbsent(r.nameString(), k -> bindings.size());
					Spvc.spvc_compiler_get_binary_offset_for_decoration(compiler, r.id(), 34, off);
					words.put(off.get(0), 0);
					Spvc.spvc_compiler_get_binary_offset_for_decoration(compiler, r.id(), 33, off);
					words.put(off.get(0), b);
				}
			}
		} finally {
			if (ctx != 0L) {
				Spvc.spvc_context_destroy(ctx);
			}
		}
	}

	/** The shader's SPIR-V as GlslCompiler.compileToSpv makes it (a copy the caller owns). */
	static ByteBuffer spv(Path file, boolean fragment, List<String> defines) throws Exception {
		String source = inline(Files.readString(file, StandardCharsets.UTF_8), 0);
		ByteBuffer src = MemoryUtil.memUTF8(source, false);
		ByteBuffer name = MemoryUtil.memUTF8(file.getFileName().toString());
		ByteBuffer entry = MemoryUtil.memUTF8("main");
		long options = Shaderc.shaderc_compile_options_initialize();
		// (GlslCompiler.createBaseShaderOptions; the GL backend's depth is -1 to 1, so no RENDERPEARL_DEPTH_IS_ZERO_TO_ONE, and a Mac has
		// no ARB_shader_draw_parameters, so no RENDERPEARL_INSTANCE_INDEX_INCLUDES_BASE_INSTANCE)
		Shaderc.shaderc_compile_options_set_target_env(options, 0, 4202496);
		Shaderc.shaderc_compile_options_set_auto_bind_uniforms(options, true);
		Shaderc.shaderc_compile_options_set_preserve_bindings(options, false);
		Shaderc.shaderc_compile_options_set_generate_debug_info(options);
		Shaderc.shaderc_compile_options_set_optimization_level(options, 0);
		for (String d : defines) {
			int eq = d.indexOf('=');
			Shaderc.shaderc_compile_options_add_macro_definition(options, eq < 0 ? d : d.substring(0, eq), eq < 0 ? "" : d.substring(eq + 1));
		}
		long compiler = Shaderc.shaderc_compiler_initialize();
		long result = Shaderc.shaderc_compile_into_spv(compiler, src, fragment ? 1 : 0, name, entry, options);
		try {
			if (Shaderc.shaderc_result_get_compilation_status(result) != 0) {
				throw new IllegalStateException("shaderc: " + Shaderc.shaderc_result_get_error_message(result));
			}
			ByteBuffer bytes = Shaderc.shaderc_result_get_bytes(result);
			ByteBuffer copy = MemoryUtil.memCalloc(bytes.remaining());
			MemoryUtil.memCopy(bytes, copy);
			return copy;
		} finally {
			Shaderc.shaderc_result_release(result);
			Shaderc.shaderc_compile_options_release(options);
			Shaderc.shaderc_compiler_release(compiler);
		}
	}

	/** GlPipelineRecompiler.decompileShader, call for call (SHADER_DEBUG_MODE off, drawParametersSupported false). */
	static String toGl(ByteBuffer spv, boolean fragment) {
		long ctx = 0L;
		try (MemoryStack stack = MemoryStack.stackPush()) {
			PointerBuffer out = stack.callocPointer(1);
			IntBuffer words = spv.asIntBuffer();
			check(Spvc.spvc_context_create(out), "context");
			ctx = out.get(0);
			check(Spvc.spvc_context_parse_spirv(ctx, words, words.remaining(), out), "parse");
			long ir = out.get(0);
			check(Spvc.spvc_context_create_compiler(ctx, 1, ir, 0, out), "compiler");
			long compiler = out.get(0);
			Spvc.spvc_compiler_create_compiler_options(compiler, out);
			long options = out.get(0);
			Spvc.spvc_compiler_options_set_uint(options, 33554440, 330);
			Spvc.spvc_compiler_options_set_bool(options, 33554439, false);
			Spvc.spvc_compiler_options_set_bool(options, 33554465, true);
			Spvc.spvc_compiler_options_set_bool(options, 33554437, false);
			Spvc.spvc_compiler_options_set_bool(options, 16777270, true);
			Spvc.spvc_compiler_options_set_bool(options, 16777218, true);
			check(Spvc.spvc_compiler_create_shader_resources(compiler, out), "resources");
			long res = out.get(0);
			if (!fragment) {
				rename(compiler, res, 3, "_vert_input_%02d");
			} else {
				rename(compiler, res, 4, "_frag_output_%02d");
			}
			rename(compiler, res, fragment ? 3 : 4, "_interface_variable_%02d");
			for (int type : new int[] {1, 2, 6, 7, 10, 11, 9}) {
				descriptors(compiler, res, type);
			}
			Spvc.spvc_compiler_set_entry_point(compiler, "main", fragment ? 4 : 0);
			Spvc.spvc_compiler_install_compiler_options(compiler, options);
			if (Spvc.spvc_compiler_compile(compiler, out) != 0) {
				throw new IllegalStateException("SPIRV-Cross: " + Spvc.spvc_context_get_last_error_string(ctx));
			}
			return MemoryUtil.memASCII(out.get(0));
		} finally {
			if (ctx != 0L) {
				Spvc.spvc_context_destroy(ctx);
			}
		}
	}

	static void rename(long compiler, long res, int type, String format) {
		try (MemoryStack stack = MemoryStack.stackPush()) {
			PointerBuffer list = stack.callocPointer(1), count = stack.callocPointer(1);
			check(Spvc.spvc_resources_get_resource_list_for_type(res, type, list, count), "list");
			SpvcReflectedResource.Buffer vars = SpvcReflectedResource.create(list.get(0), (int) count.get(0));
			for (int i = 0; i < count.get(0); i++) {
				int location = Spvc.spvc_compiler_get_decoration(compiler, vars.get(i).id(), 30);
				Spvc.spvc_compiler_set_name(compiler, vars.get(i).id(), String.format(Locale.ROOT, format, location));
			}
		}
	}

	static void descriptors(long compiler, long res, int type) {
		try (MemoryStack stack = MemoryStack.stackPush()) {
			PointerBuffer list = stack.callocPointer(1), count = stack.callocPointer(1);
			check(Spvc.spvc_resources_get_resource_list_for_type(res, type, list, count), "list");
			SpvcReflectedResource.Buffer rs = SpvcReflectedResource.create(list.get(0), (int) count.get(0));
			for (int i = 0; i < count.get(0); i++) {
				SpvcReflectedResource r = rs.get(i);
				int set = Spvc.spvc_compiler_get_decoration(compiler, r.id(), 34);
				int binding = Spvc.spvc_compiler_get_decoration(compiler, r.id(), 33);
				switch (type) {
					case 1, 2 -> {
						Spvc.spvc_compiler_set_name(compiler, r.id(), String.format(Locale.ROOT, "_uniform_instance_%02d_%02d", set, binding));
						Spvc.spvc_compiler_set_name(compiler, r.base_type_id(), String.format(Locale.ROOT, "_uniform_%02d_%02d", set, binding));
					}
					case 6, 7, 10, 11 -> Spvc.spvc_compiler_set_name(compiler, r.id(), String.format(Locale.ROOT, "_uniform_%02d_%02d", set, binding));
					case 9 -> {
						Spvc.spvc_compiler_set_name(compiler, r.id(), "_push_constants_instance");
						Spvc.spvc_compiler_set_name(compiler, r.base_type_id(), "_push_constants");
					}
					default -> {
					}
				}
			}
		}
	}

	static void check(int r, String what) {
		if (r != 0) {
			throw new IllegalStateException(what + " (" + r + ")");
		}
	}
}
