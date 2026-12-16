import static org.lwjgl.system.MemoryUtil.memASCII;
import static org.lwjgl.system.MemoryUtil.memFree;
import static org.lwjgl.system.MemoryUtil.memUTF8;
import static org.lwjgl.util.shaderc.Shaderc.*;

import java.io.IOException;
import java.nio.*;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.spvc.Spvc;
// Compiles shader files as Minecraft 26.3 compiles a pipeline's shaders: Vulkan GLSL through shaderc into SPIR-V, with the options
// of its GlslCompiler (Vulkan 1.2 target, uniforms bound automatically, bindings not kept, debug info, no optimisation). The stage
// is the file's extension: .vsh a vertex shader, .fsh a fragment shader. Without a graphics card or the game.
//
//   java ShaderCheck.java [--gl] FILE.fsh|FILE.vsh ...
//
// With --gl a shader that compiles is also cross-compiled from its SPIR-V to GLSL 330 with SPIRV-Cross (the game's OpenGL backend
// does that, with these options: GlPipelineRecompiler.decompileShader) and the `#extension` lines it needs are listed: the GL
// path's own limits then show here too (not the driver's compile of the result, which only a GPU does). Needs the lwjgl-spvc jars.
//
// One line a file: `OK` or `FAIL` and shaderc's messages (file:line: error), then a count. Exits 1 if any file failed, 2 on bad
// arguments. The classpath needs LWJGL's core, shaderc and spvc jars with their natives (tools/README.md has the command).
public final class ShaderCheck {
	private ShaderCheck() {}

	public static void main(String... argv) throws Exception {
		boolean gl = false;
		List<Path> files = new ArrayList<>();
		for (String arg : argv) {
			if (arg.equals("--gl")) {
				gl = true;
			} else {
				files.add(Path.of(arg));
			}
		}
		if (files.isEmpty()) {
			System.err.println("usage: java ShaderCheck.java [--gl] FILE.fsh|FILE.vsh ...");
			System.exit(2);
		}
		int ok = 0;
		long compiler = shaderc_compiler_initialize();
		try {
			for (Path file : files) {
				ok += check(compiler, file, gl) ? 1 : 0;
			}
		} finally {
			shaderc_compiler_release(compiler);
		}
		System.out.println(ok + " of " + files.size() + " compiled");
		System.exit(ok == files.size() ? 0 : 1);
	}

	/** One file through shaderc as the game's GlslCompiler.compileToSpv; prints its line and says whether it compiled. */
	static boolean check(long compiler, Path file, boolean gl) throws IOException {
		String name = file.getFileName().toString();
		int kind = name.endsWith(".fsh") ? shaderc_glsl_fragment_shader : name.endsWith(".vsh") ? shaderc_glsl_vertex_shader : -1;
		if (kind < 0) {
			System.out.println("FAIL  " + file + "  (not a .fsh or .vsh)");
			return false;
		}
		ByteBuffer text = memUTF8(Files.readString(file), false), fileName = memUTF8(name), main = memUTF8("main");
		long opts = shaderc_compile_options_initialize(), result = 0L;
		try {
			shaderc_compile_options_set_target_env(opts, shaderc_target_env_vulkan, shaderc_env_version_vulkan_1_2);
			shaderc_compile_options_set_auto_bind_uniforms(opts, true);
			shaderc_compile_options_set_preserve_bindings(opts, false);
			shaderc_compile_options_set_generate_debug_info(opts); // (as the game's GlslCompiler)
			shaderc_compile_options_set_optimization_level(opts, shaderc_optimization_level_zero);
			result = shaderc_compile_into_spv(compiler, text, kind, fileName, main, opts);
			if (shaderc_result_get_compilation_status(result) != shaderc_compilation_status_success) {
				System.out.println("FAIL  " + file + System.lineSeparator() + shaderc_result_get_error_message(result).strip());
				return false;
			}
			String more = gl ? "  " + toGl(shaderc_result_get_bytes(result), kind == shaderc_glsl_fragment_shader) : "";
			System.out.println("OK    " + file + "  (" + shaderc_result_get_length(result) + " bytes of SPIR-V)" + more);
			return !more.contains("GL330 FAIL");
		} finally {
			if (result != 0L) shaderc_result_release(result);
			shaderc_compile_options_release(opts);
			memFree(text);
			memFree(fileName);
			memFree(main);
		}
	}

	/** SPIR-V to GLSL 330 as the game's GL backend does it; what it says of the result. */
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
			// (and the two the game sets outside its shader debug mode, FLATTEN_MULTIDIMENSIONAL_ARRAYS and
			// FORCE_ZERO_INITIALIZED_VARIABLES: the GLSL here is then the game's but for the names it gives the bindings and interface)
			Spvc.spvc_compiler_options_set_bool(options, 16777270, true);
			Spvc.spvc_compiler_options_set_bool(options, 16777218, true);
			Spvc.spvc_compiler_install_compiler_options(compiler, options);
			Spvc.spvc_compiler_set_entry_point(compiler, "main", fragment ? 4 : 0);
			int r = Spvc.spvc_compiler_compile(compiler, out);
			if (r != 0) {
				String m = Spvc.spvc_context_get_last_error_string(ctx);
				return "GL330 FAIL " + m;
			}
			String glsl = memASCII(out.get(0));
			String dump = System.getProperty("shadercheck.out");
			if (dump != null) {
				// (the GLSL 330 the driver is handed, for compiling it outside the game: -Dshadercheck.out=FILE)
				java.nio.file.Files.writeString(java.nio.file.Path.of(dump), glsl);
			}
			List<String> ext = new ArrayList<>();
			for (String line : glsl.split("\n")) {
				if (line.startsWith("#extension") || line.startsWith("#version")) {
					ext.add(line.trim());
				}
			}
			return "GL330 OK (" + glsl.length() + " chars; " + String.join("; ", ext) + ")";
		} catch (Throwable t) {
			return "GL330 FAIL " + t;
		} finally {
			if (ctx != 0L) {
				Spvc.spvc_context_destroy(ctx);
			}
		}
	}

	static void check(int r, String what) {
		if (r != 0) {
			throw new IllegalStateException(what + " (" + r + ")");
		}
	}
}
