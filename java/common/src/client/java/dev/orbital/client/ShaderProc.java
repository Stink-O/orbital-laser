package dev.orbital.client;

import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.lwjgl.opengl.ARBParallelShaderCompile;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GL41C;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.opengl.KHRParallelShaderCompile;
import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDLHints;
import org.lwjgl.sdl.SDLInit;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.SharedLibrary;

/**
 * The shader builder: a small program of its own, started by the game (GlBuilder), that has the graphics driver compile and
 * link one OpenGL program at a time in a context of its own and writes each as a program binary to a file, which the game then
 * loads (GlPrograms). It is not part of the game: nothing of Minecraft or Fabric is on its path, only LWJGL (SDL and OpenGL,
 * as the game makes its own window and context).
 *
 * Why a process: the NVIDIA driver links a program on the thread that asks its link status, seconds for a big pass the first
 * time, and while one thread of a process links, every other thread of that process waits at its next OpenGL call, whichever
 * context it draws in and whether or not the two share anything (measured, java/docs/round-2026-11-29-catchup/speed.md: the
 * game's frame was as long as the link with the link on a second context, shared or not; with the link in another process its
 * frames went on, none over 60 ms). The compiler's memory (gigabytes for the biggest passes) is this program's too, not the
 * game's, and goes back whole when it ends.
 *
 * It reads one request a line from its input (`BUILD ID FILE`: FILE holds where the binary goes, the two shaders' GLSL and the
 * vertex attributes' names), and answers a line each on its output (`ORB1 ...`). It ends when its input does (the game has
 * gone), or after {@link #IDLE} seconds with nothing to do (the game starts another when it next needs one, in under a second).
 *
 * Started with `prime` it is the primer (GlBuilder.Primer says what for): it compiles nothing, loads and draws the programs it is
 * told to (`PRIME ID FILE`), and ends at `QUIT`. The driver writes its disk cache as a process ends normally, so what the next start
 * may count on is this: it ends normally only at QUIT, with no draw under way, and with exit code 0; if the game goes at any other
 * time it ends at once with nothing written; and from before its driver is loaded until it has gone it holds a lock on
 * `FOLDER.lock`, FOLDER the cache folder it writes (`__GL_SHADER_DISK_CACHE_PATH`), so there is one primer to a folder at a time,
 * and whoever can take that lock knows that none is writing there.
 */
public final class ShaderProc {
	private ShaderProc() {}

	static final int MAGIC = 0x4F524250; // "ORBP": a program binary's file (then the binary's format, then its bytes)
	private static final int IDLE = 120;
	/** The primer's normal end takes no longer than this once the game has gone. */
	private static final long END_MS = 10_000L;

	public static void main(String[] args) {
		// (the answers go out on the real output; anything else that prints, here or in a library, goes to the error stream)
		PrintStream answers = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
		System.setOut(System.err);
		int code = 0;
		boolean primer = args.length > 1 && args[1].equals("prime");
		try {
			if (primer) {
				lowest();
				lock(System.getenv("__GL_SHADER_DISK_CACHE_PATH"));
			}
			run(answers, args.length > 0 ? Integer.parseInt(args[0]) : 1, primer);
		} catch (Throwable t) {
			t.printStackTrace();
			answers.println("ORB1 dead " + String.valueOf(t).replace('\n', ' '));
			code = 1;
		}
		if (primer) {
			Runtime.getRuntime().halt(code);
		}
		vanish(code); // (the builder's work is in its files; with the driver's messages on, a normal end can hang: see run)
	}

	/** The primer was told to end (QUIT): the driver is about to write its cache, or does. */
	private static volatile boolean ending;
	/** Held until this process ends. */
	private static java.nio.channels.FileLock lock;

	/** The primer: one at a time to the cache folder `folder` (null: the driver's own), as the class comment says. */
	private static void lock(String folder) throws Exception {
		if (folder == null) {
			return;
		}
		Path file = Path.of(folder + ".lock").toAbsolutePath();
		Files.createDirectories(file.getParent());
		lock = java.nio.channels.FileChannel.open(file, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.WRITE).tryLock();
		if (lock == null) {
			throw new IllegalStateException("another primer has " + folder);
		}
	}

	/**
	 * The primer: this thread at the lowest priority (nice 19), before anything of SDL's or the driver's is loaded: on Linux a thread's
	 * priority is its own, and the threads it starts take it on.
	 */
	private static void lowest() {
		try {
			long fn = libc("setpriority");
			if (fn != 0L) {
				org.lwjgl.system.JNI.invokeI(0, 0, 19, fn);
			}
		} catch (Throwable ignored) {
			// (at the game's own priority)
		}
	}

	/** Ends this process now, with nothing run that runs as a process ends normally: the driver's own ending neither. */
	private static void vanish(int code) {
		try {
			long fn = libc("_exit");
			if (fn != 0L) {
				org.lwjgl.system.JNI.invokeV(code, fn);
			}
		} catch (Throwable ignored) {
			// (below)
		}
		Runtime.getRuntime().halt(code);
	}

	/** The address of the C library's function `name`; 0 if it has none, or not on Linux. */
	private static long libc(String name) {
		if (org.lwjgl.system.Platform.get() != org.lwjgl.system.Platform.LINUX) {
			return 0L;
		}
		long self = org.lwjgl.system.linux.DynamicLinkLoader.ndlopen(0L, org.lwjgl.system.linux.DynamicLinkLoader.RTLD_LAZY);
		return self == 0L ? 0L : org.lwjgl.system.linux.DynamicLinkLoader.dlsym(self, name);
	}

	private static void run(PrintStream answers, int compilerThreads, boolean primer) throws Exception {
		LinkedBlockingQueue<String> lines = new LinkedBlockingQueue<>();
		Thread reader = new Thread(() -> {
			try (BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
				String line;
				while ((line = in.readLine()) != null) {
					if (line.equals("QUIT")) {
						ending = true;
					}
					lines.add(line);
				}
			} catch (Throwable ignored) {
				// (the same as its end)
			}
			if (primer) {
				// (the game has gone: at once, unless this is ending as it was told to, which it finishes)
				if (ending) {
					try {
						Thread.sleep(END_MS);
					} catch (InterruptedException ignored) {
						// (now, then)
					}
				}
				vanish(3);
			}
			Runtime.getRuntime().halt(0); // (the game has gone: at once, whatever the driver is in the middle of)
		}, "input");
		reader.setDaemon(true);
		reader.start();

		SDLHints.SDL_SetHint("SDL_NO_SIGNAL_HANDLERS", "1");
		SDLHints.SDL_SetHint("SDL_QUIT_ON_LAST_WINDOW_CLOSE", "0");
		if (!SDLInit.SDL_Init(SDLInit.SDL_INIT_VIDEO)) {
			throw new IllegalStateException("SDL: " + SDLError.SDL_GetError());
		}
		// (as the game's GlBackend makes its context: the same library, version and profile, so the same driver's binaries)
		if (!SDLVideo.SDL_GL_LoadLibrary(((SharedLibrary) GL.getFunctionProvider()).getPath())) {
			throw new IllegalStateException("OpenGL: " + SDLError.SDL_GetError());
		}
		SDLVideo.SDL_GL_SetAttribute(SDLVideo.SDL_GL_CONTEXT_MAJOR_VERSION, 3);
		SDLVideo.SDL_GL_SetAttribute(SDLVideo.SDL_GL_CONTEXT_MINOR_VERSION, 3);
		SDLVideo.SDL_GL_SetAttribute(SDLVideo.SDL_GL_CONTEXT_PROFILE_MASK, 1);
		SDLVideo.SDL_GL_SetAttribute(SDLVideo.SDL_GL_CONTEXT_FLAGS, 2);
		SDLVideo.SDL_GL_SetAttribute(SDLVideo.SDL_GL_FRAMEBUFFER_SRGB_CAPABLE, 1); // (as GlBackend.createWindow: the same pixel format)
		long window = SDLVideo.SDL_CreateWindow("Orbital Laser - shader builder (hidden)", 16, 16,
				SDLVideo.SDL_WINDOW_OPENGL | SDLVideo.SDL_WINDOW_HIDDEN | SDLVideo.SDL_WINDOW_UTILITY | SDLVideo.SDL_WINDOW_NOT_FOCUSABLE);
		if (window == 0L) {
			throw new IllegalStateException("window: " + SDLError.SDL_GetError());
		}
		long context = SDLVideo.SDL_GL_CreateContext(window);
		if (context == 0L) {
			throw new IllegalStateException("context: " + SDLError.SDL_GetError());
		}
		GLCapabilities caps = GL.createCapabilities();
		boolean binaries = (caps.OpenGL41 || caps.GL_ARB_get_program_binary) && GL11C.glGetInteger(GL41C.GL_NUM_PROGRAM_BINARY_FORMATS) > 0;
		if (caps.GL_KHR_parallel_shader_compile) {
			KHRParallelShaderCompile.glMaxShaderCompilerThreadsKHR(compilerThreads);
		} else if (caps.GL_ARB_parallel_shader_compile) {
			ARBParallelShaderCompile.glMaxShaderCompilerThreadsARB(compilerThreads);
		}
		// (the game's global state, as GlDevice sets it once: seamless cube maps, the program's point size, and clip control's 0..1
		// depth with the origin low left. The primer draws as the game does)
		GL11C.glEnable(GL32C.GL_TEXTURE_CUBE_MAP_SEAMLESS);
		GL11C.glEnable(GL32C.GL_PROGRAM_POINT_SIZE);
		if (caps.GL_ARB_clip_control) {
			org.lwjgl.opengl.ARBClipControl.glClipControl(org.lwjgl.opengl.ARBClipControl.GL_LOWER_LEFT, org.lwjgl.opengl.ARBClipControl.GL_ZERO_TO_ONE);
		}
		// (and its debug output, as GlDebug.enableDebugCallback sets it for the game's glDebugVerbosity: the driver may build its
		// programs otherwise with it on; what it says goes to this log)
		// (not in the primer, which must end normally: a driver thread that has called into Java for a message is waited for by the
		// driver as the process ends, and itself waits for Java, which has stopped: it never ended, found 2026-12-24)
		int verbosity = primer ? 0 : Integer.getInteger("orbital.builder.gldebug", 0);
		if (verbosity > 0 && caps.GL_KHR_debug) {
			GL11C.glEnable(org.lwjgl.opengl.KHRDebug.GL_DEBUG_OUTPUT);
			int[] levels = {org.lwjgl.opengl.KHRDebug.GL_DEBUG_SEVERITY_HIGH, org.lwjgl.opengl.KHRDebug.GL_DEBUG_SEVERITY_MEDIUM,
					org.lwjgl.opengl.KHRDebug.GL_DEBUG_SEVERITY_LOW, org.lwjgl.opengl.KHRDebug.GL_DEBUG_SEVERITY_NOTIFICATION};
			for (int i = 0; i < levels.length; i++) {
				// (every level let through to this log, whatever the game shows: the filter is only what is said, and the driver's notes on
				// recompiling a program for its state are worth having in it)
				org.lwjgl.opengl.KHRDebug.glDebugMessageControl(GL11C.GL_DONT_CARE, GL11C.GL_DONT_CARE, levels[i], (int[]) null, true);
			}
			org.lwjgl.opengl.KHRDebug.glDebugMessageCallback(org.lwjgl.opengl.GLDebugMessageCallback.create((source, type, id, severity, length, message, user) ->
					System.err.println(java.time.Instant.now() + " GL: " + org.lwjgl.opengl.GLDebugMessageCallback.getMessage(length, message))), 0L);
		}
		// (the game checks that this is its own driver: a binary of another is of no use to it)
		String driver = driver();
		answers.println("ORB1 ready " + (binaries ? "binaries " : "nobinaries ") + driver);
		// (its log, appended to from start to start by the game: what it was doing when it last wrote, for a tester to send)
		System.err.println(java.time.Instant.now() + " shader builder up, pid " + ProcessHandle.current().pid() + ", " + driver
				+ (binaries ? "" : ", no program binaries") + ", " + compilerThreads + " compiler threads, " + memory());

		try {
			serve(answers, lines, binaries, driver, primer);
		} finally {
			// (a normal end: the context and window gone, then SDL, so the driver writes its disk cache; the game waits for a primer's)
			GL11C.glFinish();
			SDLVideo.SDL_GL_MakeCurrent(window, 0L);
			SDLVideo.SDL_GL_DestroyContext(context);
			SDLVideo.SDL_DestroyWindow(window);
			SDLInit.SDL_Quit();
			System.err.println(java.time.Instant.now() + " ended" + (primer ? " (primer)" : ""));
		}
	}

	private static void serve(PrintStream answers, LinkedBlockingQueue<String> lines, boolean binaries, String driver, boolean primer) throws Exception {
		while (true) {
			String line = lines.poll(IDLE, TimeUnit.SECONDS);
			if (line == null && primer) {
				continue; // (it ends only when told to)
			}
			if (line == null || line.equals("QUIT")) {
				return;
			}
			String[] w = line.split(" ", 3);
			int version = w.length != 3 ? 0 : switch (w[0]) {
				case "BUILD" -> 1;
				case "BUILD2" -> 2;
				case "BUILD3" -> 3;
				case "PRIME" -> 9;
				default -> 0;
			};
			if (version == 0) {
				continue;
			}
			long t0 = System.nanoTime();
			String answer;
			try {
				answer = version == 9 ? prime(Path.of(w[2]), driver) : build(Path.of(w[2]), binaries, version, driver);
			} catch (Throwable t) {
				t.printStackTrace();
				answer = "error " + String.valueOf(t).replace('\n', ' ');
			}
			long ms = (System.nanoTime() - t0) / 1_000_000L;
			System.err.println(java.time.Instant.now() + " done in " + ms + " ms: " + answer + "; " + memory());
			answers.println("ORB1 done " + w[1] + " " + ms + " " + answer);
			trim();
		}
	}

	private static long trimFn = -1L;

	/**
	 * The driver's compiler frees what it took for a program into the C library's heap, which keeps it (gigabytes after a big
	 * pass): handed back to the system here (glibc's malloc_trim, Linux only), so this program is small again while it waits.
	 */
	private static void trim() {
		try {
			if (trimFn == -1L) {
				trimFn = libc("malloc_trim");
			}
			if (trimFn != 0L) {
				org.lwjgl.system.JNI.invokePI(0L, trimFn);
			}
		} catch (Throwable t) {
			trimFn = 0L;
		}
	}

	/** This process's memory for its log: Linux its resident and peak resident sizes, elsewhere its committed memory. */
	private static String memory() {
		try {
			java.nio.file.Path status = java.nio.file.Path.of("/proc/self/status");
			if (java.nio.file.Files.isReadable(status)) {
				String rss = "?", hwm = "?";
				for (String l : java.nio.file.Files.readAllLines(status)) {
					if (l.startsWith("VmRSS:")) {
						rss = l.substring(6).trim();
					} else if (l.startsWith("VmHWM:")) {
						hwm = l.substring(6).trim();
					}
				}
				return "resident " + rss + ", peak " + hwm;
			}
			if (java.lang.management.ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os) {
				return "committed " + (os.getCommittedVirtualMemorySize() >> 20) + " MiB, machine free " + (os.getFreeMemorySize() >> 20) + " MiB";
			}
		} catch (Throwable ignored) {
			// (not told)
		}
		return "memory not told";
	}

	/** The driver's name and version, as the game's side reads its own (GlPrograms.driver). */
	static String driver() {
		return (GL11C.glGetString(GL11C.GL_VENDOR) + "|" + GL11C.glGetString(GL11C.GL_RENDERER) + "|" + GL11C.glGetString(GL11C.GL_VERSION)).replace('\n', ' ');
	}

	/**
	 * Builds the program a request file describes and writes its binary where the request says. Answers `ok LINKMS`,
	 * `nobinary` (it links, but the driver hands no binary out), or `fail` with the driver's words in the binary's file name + ".err".
	 * Requests: BUILD (version 1 file), BUILD2 (its name, a version 2 file: dev.orbital.safe.ProgramFile), BUILD3 (its name, and
	 * whether the file is version 2).
	 */
	private static String build(Path request, boolean binaries, int version, String driver) throws Exception {
		String out, vertex, fragment, name = "?";
		boolean checked = version == 2;
		String[] attribs;
		try (DataInputStream in = new DataInputStream(Files.newInputStream(request))) {
			out = in.readUTF();
			vertex = new String(in.readNBytes(in.readInt()), StandardCharsets.UTF_8);
			fragment = new String(in.readNBytes(in.readInt()), StandardCharsets.UTF_8);
			attribs = new String[in.readInt()];
			for (int i = 0; i < attribs.length; i++) {
				attribs[i] = in.readUTF();
			}
			if (version >= 2) {
				name = in.readUTF();
			}
			if (version >= 3) {
				checked = in.readBoolean();
			}
		}
		Files.deleteIfExists(request);
		// (said before the driver is handed it: if the driver's compiler dies, this is the log's last line)
		System.err.println(java.time.Instant.now() + " compiling " + name + " (" + (vertex.length() + fragment.length()) / 1024 + " KB of GLSL)");
		Path file = Path.of(out);
		int program = GL33C.glCreateProgram();
		int v = GL33C.glCreateShader(GL33C.GL_VERTEX_SHADER);
		int f = GL33C.glCreateShader(GL33C.GL_FRAGMENT_SHADER);
		try {
			if (binaries) {
				GL41C.glProgramParameteri(program, GL41C.GL_PROGRAM_BINARY_RETRIEVABLE_HINT, GL11C.GL_TRUE);
			}
			GL33C.glShaderSource(v, vertex);
			GL33C.glCompileShader(v);
			GL33C.glAttachShader(program, v);
			GL33C.glShaderSource(f, fragment);
			GL33C.glCompileShader(f);
			GL33C.glAttachShader(program, f);
			for (int i = 0; i < attribs.length; i++) {
				GL33C.glBindAttribLocation(program, i, attribs[i]);
			}
			GL33C.glLinkProgram(program);
			// (the shaders' compile, however the driver threads it, is waited for here; then its link, which is this question)
			boolean compiled = GL33C.glGetShaderi(v, GL33C.GL_COMPILE_STATUS) != 0 & GL33C.glGetShaderi(f, GL33C.GL_COMPILE_STATUS) != 0;
			long l0 = System.nanoTime();
			boolean linked = GL33C.glGetProgrami(program, GL33C.GL_LINK_STATUS) != 0;
			long linkMs = (System.nanoTime() - l0) / 1_000_000L;
			if (!compiled || !linked) {
				String log = GL33C.glGetProgramInfoLog(program, 32768);
				for (int s : new int[] {v, f}) {
					if (GL33C.glGetShaderi(s, GL33C.GL_COMPILE_STATUS) == 0) {
						log += "\n" + GL33C.glGetShaderInfoLog(s, 32768);
					}
				}
				Files.writeString(Path.of(out + ".err"), log.isBlank() ? "the driver gave no message" : log);
				return "fail";
			}
			if (!binaries) {
				return "nobinary";
			}
			int written = save(program, file, checked ? driver : null);
			if (written <= 0) {
				return "nobinary";
			}
			// (never drawn here: this process has the program finished from its link, so a draw does none of the work the game's first draw
			// of the binary does. The primer, a process that compiled nothing, does that)
			return "ok " + linkMs;
		} finally {
			GL33C.glUseProgram(0);
			GL33C.glDeleteShader(v);
			GL33C.glDeleteShader(f);
			GL33C.glDeleteProgram(program);
			GL11C.glFinish();
			GL11C.glGetError();
		}
	}

	/**
	 * A PRIME request (the primer, which never compiled the program): the program file the request names loaded as the game loads it
	 * (glProgramBinary of its bytes) and drawn once with the game's draw state (Prime.draw), so that the driver finishes it. Answers
	 * `ok MS WORDS` or `skipped WORDS`.
	 */
	private static String prime(Path request, String driver) throws Exception {
		String file, name, spec;
		try (DataInputStream in = new DataInputStream(Files.newInputStream(request))) {
			file = in.readUTF();
			name = in.readUTF();
			spec = in.readUTF();
		}
		Files.deleteIfExists(request);
		byte[] b = Files.readAllBytes(Path.of(file));
		dev.orbital.safe.ProgramFile.Parsed pf = dev.orbital.safe.ProgramFile.parse(b, driver);
		if (pf == null) {
			return "skipped: its file is not this driver's (" + dev.orbital.safe.ProgramFile.why(b, driver) + ")";
		}
		System.err.println(java.time.Instant.now() + " priming " + name + " (" + spec + ")");
		long p0 = System.nanoTime();
		int program = GL33C.glCreateProgram();
		String said;
		try {
			ByteBuffer bin = MemoryUtil.memAlloc(pf.length());
			try {
				bin.put(0, b, pf.offset(), pf.length());
				GL11C.glGetError();
				GL41C.glProgramBinary(program, pf.format(), bin);
			} finally {
				MemoryUtil.memFree(bin);
			}
			if (GL11C.glGetError() != GL11C.GL_NO_ERROR || GL33C.glGetProgrami(program, GL33C.GL_LINK_STATUS) == 0) {
				said = "skipped: the driver did not take the binary";
			} else {
				said = Prime.draw(program, spec);
			}
		} finally {
			GL33C.glUseProgram(0);
			GL33C.glDeleteProgram(program);
			GL11C.glFinish();
			GL11C.glGetError();
		}
		long ms = (System.nanoTime() - p0) / 1_000_000L;
		System.err.println(java.time.Instant.now() + " prime " + said + " in " + ms + " ms; " + memory());
		return said.startsWith("drawn") ? "ok " + ms + " " + said : said;
	}

	/** Writes `program`'s binary to `file` (`checkedFor`: a version 2 file for that driver, else version 1). Its length, or 0. */
	private static int save(int program, Path file, String checkedFor) throws Exception {
		int len = GL33C.glGetProgrami(program, GL41C.GL_PROGRAM_BINARY_LENGTH);
		if (len <= 0) {
			return 0;
		}
		ByteBuffer buf = MemoryUtil.memAlloc(len);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			java.nio.IntBuffer length = stack.mallocInt(1), format = stack.mallocInt(1);
			GL11C.glGetError();
			GL41C.glGetProgramBinary(program, length, format, buf);
			if (GL11C.glGetError() != GL11C.GL_NO_ERROR || length.get(0) <= 0) {
				return 0;
			}
			int n = length.get(0);
			byte[] b;
			if (checkedFor != null) {
				// (version 2: its length, CRC and driver, checked before the game hands it to its driver: dev.orbital.safe.ProgramFile)
				byte[] bin = new byte[n];
				buf.get(0, bin, 0, n);
				b = dev.orbital.safe.ProgramFile.write(format.get(0), bin, n, checkedFor);
			} else {
				b = new byte[8 + n];
				ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).putInt(MAGIC).putInt(format.get(0));
				buf.get(0, b, 8, n);
			}
			Files.createDirectories(file.getParent());
			Path tmp = Path.of(file + ".tmp");
			Files.write(tmp, b);
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			return n;
		} finally {
			MemoryUtil.memFree(buf);
		}
	}

	/**
	 * The prime's draw (GlBuilder.Prime has the spec's form): what the game's GL backend sets for a draw of the pipeline
	 * (GlCommandEncoder.createRenderPass and setupDraw, GlRenderPipeline.bind in 26.3), into 1x1 pictures of the pipeline's
	 * formats: its program, a framebuffer of its color targets and their draw buffers, an empty vertex array (the passes make
	 * their triangle from gl_VertexID), depth test off, its cull, each target's color mask and blend, polygon fill, a 1x1
	 * scissor; its uniform blocks bound to zeroed buffers; each sampler bound to a 1x1 texture of the format the game binds there
	 * (by name, from the spec; else by the sampler's type) with a sampler object of its filter. One pixel drawn, then glFinish.
	 * Everything made here is deleted. Never throws for GL's sake: GL errors are cleared and said.
	 */
	static final class Prime {
		private Prime() {}

		static String draw(int program, String spec) {
			java.util.Map<String, String> part = new java.util.HashMap<>();
			for (String kv : spec.split(";")) {
				int eq = kv.indexOf('=');
				if (eq > 0) {
					part.put(kv.substring(0, eq), kv.substring(eq + 1));
				}
			}
			java.util.List<int[]> targets = new java.util.ArrayList<>(); // {format, mask, blend}
			for (String t : part.getOrDefault("targets", "").split(",")) {
				if (!t.isEmpty()) {
					String[] f = t.split("/");
					targets.add(new int[] {Integer.parseInt(f[0]), f.length > 1 ? Integer.parseInt(f[1]) : 15, f.length > 2 ? Integer.parseInt(f[2]) : 0});
				}
			}
			java.util.Map<String, int[]> samplers = new java.util.HashMap<>(); // name -> {format, linear}
			for (String t : part.getOrDefault("samplers", "").split(",")) {
				if (!t.isEmpty()) {
					String[] f = t.split("/");
					samplers.put(f[0], new int[] {Integer.parseInt(f[1]), f.length > 2 && f[2].equals("L") ? 1 : 0});
				}
			}
			if (targets.isEmpty()) {
				return "skipped: no color targets";
			}
			java.util.List<Integer> textures = new java.util.ArrayList<>(), samplerObjs = new java.util.ArrayList<>(), buffers = new java.util.ArrayList<>();
			int fbo = 0, vao = 0;
			int matched = 0, guessed = 0;
			GL11C.glGetError();
			try {
				// the targets
				fbo = GL33C.glGenFramebuffers();
				GL33C.glBindFramebuffer(GL33C.GL_FRAMEBUFFER, fbo);
				int[] bufs = new int[targets.size()];
				for (int i = 0; i < targets.size(); i++) {
					int tex = texture(targets.get(i)[0]);
					textures.add(tex);
					GL33C.glFramebufferTexture2D(GL33C.GL_FRAMEBUFFER, GL33C.GL_COLOR_ATTACHMENT0 + i, GL11C.GL_TEXTURE_2D, tex, 0);
					bufs[i] = targets.get(i)[0] != 0 ? GL33C.GL_COLOR_ATTACHMENT0 + i : GL11C.GL_NONE;
				}
				GL33C.glDrawBuffers(bufs);
				int status = GL33C.glCheckFramebufferStatus(GL33C.GL_FRAMEBUFFER);
				if (status != GL33C.GL_FRAMEBUFFER_COMPLETE) {
					return "skipped: the targets' framebuffer is incomplete (0x" + Integer.toHexString(status) + ")";
				}
				GL33C.glUseProgram(program);
				// the uniform blocks and samplers numbered as the game numbers them (GlProgram.setupBindGroupLayouts in 26.3): the push
				// constants' block first, then `_uniform_00_NN` in order, each block the next binding and each sampler the next unit. Blocks get zeroed buffers as big as each; samplers a 1x1 texture of the
				// format the game binds there (by type when the spec does not say) and a sampler object of its filter
				int blocks = 0, unit = 0;
				int pc = GL33C.glGetUniformBlockIndex(program, "_push_constants");
				if (pc != -1) {
					buffers.add(block(program, pc, blocks++));
				}
				try (MemoryStack stack = MemoryStack.stackPush()) {
					java.nio.IntBuffer index = stack.mallocInt(1), type = stack.mallocInt(1);
					for (int i = 0; i < 64; i++) {
						String uname = String.format(java.util.Locale.ROOT, "_uniform_00_%02d", i);
						int bi = GL33C.glGetUniformBlockIndex(program, uname);
						if (bi != -1) {
							buffers.add(block(program, bi, blocks++));
							continue;
						}
						int loc = GL33C.glGetUniformLocation(program, uname);
						if (loc == -1) {
							continue; // (one the shaders do not use, or none: the game skips it too, without a number)
						}
						GL33C.glGetUniformIndices(program, new CharSequence[] {uname}, index);
						GL33C.glGetActiveUniformsiv(program, index, GL33C.GL_UNIFORM_TYPE, type);
						int fmt = switch (type.get(0)) {
							case GL33C.GL_SAMPLER_2D -> GL11C.GL_RGBA8;
							case GL33C.GL_INT_SAMPLER_2D -> GL33C.GL_R32I;
							case GL33C.GL_UNSIGNED_INT_SAMPLER_2D -> GL33C.GL_R32UI;
							default -> 0;
						};
						int[] want = samplers.get(uname);
						boolean linear = false;
						if (want != null && want[0] != 0) {
							fmt = want[0];
							linear = want[1] == 1;
							matched++;
						} else {
							guessed++;
						}
						GL33C.glUniform1i(loc, unit);
						if (fmt != 0) {
							int tex = texture(fmt);
							textures.add(tex);
							GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + unit);
							GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, tex);
							int smp = GL33C.glGenSamplers();
							samplerObjs.add(smp);
							int filter = linear ? GL11C.GL_LINEAR : GL11C.GL_NEAREST;
							GL33C.glSamplerParameteri(smp, GL11C.GL_TEXTURE_MIN_FILTER, filter);
							GL33C.glSamplerParameteri(smp, GL11C.GL_TEXTURE_MAG_FILTER, filter);
							GL33C.glSamplerParameteri(smp, GL11C.GL_TEXTURE_WRAP_S, GL12C.GL_CLAMP_TO_EDGE);
							GL33C.glSamplerParameteri(smp, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_CLAMP_TO_EDGE);
							GL33C.glBindSampler(unit, smp);
						}
						unit++;
					}
				}
				// the draw state, as GlRenderPipeline.bind and the render pass set it
				vao = GL33C.glGenVertexArrays();
				GL33C.glBindVertexArray(vao);
				boolean depth = "1".equals(part.get("depth"));
				if (depth) {
					GL11C.glEnable(GL11C.GL_DEPTH_TEST);
				} else {
					GL11C.glDisable(GL11C.GL_DEPTH_TEST);
					GL11C.glDepthMask(false);
				}
				GL11C.glDisable(GL11C.GL_POLYGON_OFFSET_FILL);
				if ("1".equals(part.get("cull"))) {
					GL11C.glEnable(GL11C.GL_CULL_FACE);
				} else {
					GL11C.glDisable(GL11C.GL_CULL_FACE);
				}
				for (int i = 0; i < targets.size(); i++) {
					int m = targets.get(i)[1];
					GL33C.glColorMaski(i, (m & 1) != 0, (m & 2) != 0, (m & 4) != 0, (m & 8) != 0);
					if (targets.get(i)[2] != 0) {
						GL33C.glEnablei(GL11C.GL_BLEND, i);
					} else {
						GL33C.glDisablei(GL11C.GL_BLEND, i);
					}
				}
				GL11C.glPolygonMode(GL11C.GL_FRONT_AND_BACK, GL11C.GL_FILL);
				GL11C.glViewport(0, 0, 1, 1);
				GL11C.glEnable(GL11C.GL_SCISSOR_TEST);
				GL11C.glScissor(0, 0, 1, 1);
				GL33C.glDrawArraysInstanced(GL11C.GL_TRIANGLES, 0, 3, 1); // (as the game draws a render pass's draw(3, 1, 0, 0): GlCommandEncoder.executeDraw)
				GL11C.glFinish();
				int err = GL11C.glGetError();
				return (err == GL11C.GL_NO_ERROR ? "drawn" : "drawn with GL error 0x" + Integer.toHexString(err)) + " (" + targets.size() + " targets, "
						+ blocks + " blocks, " + matched + " samplers as the game's, " + guessed + " by type)";
			} finally {
				GL11C.glDisable(GL11C.GL_SCISSOR_TEST);
				GL11C.glDepthMask(true);
				GL33C.glBindVertexArray(0);
				if (vao != 0) {
					GL33C.glDeleteVertexArrays(vao);
				}
				GL33C.glBindFramebuffer(GL33C.GL_FRAMEBUFFER, 0);
				if (fbo != 0) {
					GL33C.glDeleteFramebuffers(fbo);
				}
				for (int i = 0; i < samplerObjs.size(); i++) {
					GL33C.glBindSampler(i, 0);
					GL33C.glDeleteSamplers(samplerObjs.get(i));
				}
				for (int t : textures) {
					GL11C.glDeleteTextures(t);
				}
				for (int b : buffers) {
					GL33C.glDeleteBuffers(b);
				}
				GL13C.glActiveTexture(GL13C.GL_TEXTURE0);
				GL11C.glGetError();
			}
		}

		/** A zeroed buffer as big as block `block` of `program`, bound to `binding` (the buffer, to delete). */
		private static int block(int program, int block, int binding) {
			int size = GL33C.glGetActiveUniformBlocki(program, block, GL33C.GL_UNIFORM_BLOCK_DATA_SIZE);
			GL33C.glUniformBlockBinding(program, block, binding);
			int buf = GL33C.glGenBuffers();
			GL33C.glBindBuffer(GL33C.GL_UNIFORM_BUFFER, buf);
			GL33C.glBufferData(GL33C.GL_UNIFORM_BUFFER, Math.max(16, size), GL33C.GL_STATIC_DRAW);
			GL33C.glBindBufferBase(GL33C.GL_UNIFORM_BUFFER, binding, buf);
			return buf;
		}

		/** A 1x1 texture of internal format `fmt` (its pixel left undefined: one pixel is drawn, whatever it reads). */
		private static int texture(int fmt) {
			int tex = GL11C.glGenTextures();
			GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, tex);
			int[] ft = formatAndType(fmt);
			GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, fmt, 1, 1, 0, ft[0], ft[1], (java.nio.ByteBuffer) null);
			GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL12C.GL_TEXTURE_MAX_LEVEL, 0);
			return tex;
		}

		/** The pixel format and type a texture of internal format `fmt` is made with. */
		private static int[] formatAndType(int fmt) {
			return switch (fmt) {
				case GL33C.GL_R32UI, GL33C.GL_R16UI, GL33C.GL_R8UI -> new int[] {GL33C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_INT};
				case GL33C.GL_R32I, GL33C.GL_R16I, GL33C.GL_R8I -> new int[] {GL33C.GL_RED_INTEGER, GL11C.GL_INT};
				case GL33C.GL_RGBA32UI, GL33C.GL_RGBA16UI, GL33C.GL_RGBA8UI -> new int[] {GL33C.GL_RGBA_INTEGER, GL11C.GL_UNSIGNED_INT};
				case GL33C.GL_RGBA32I, GL33C.GL_RGBA16I, GL33C.GL_RGBA8I -> new int[] {GL33C.GL_RGBA_INTEGER, GL11C.GL_INT};
				case GL33C.GL_R32F, GL33C.GL_R16F, GL33C.GL_R8, GL33C.GL_R16 -> new int[] {GL11C.GL_RED, GL11C.GL_FLOAT};
				case GL33C.GL_RG32F, GL33C.GL_RG16F, GL33C.GL_RG8 -> new int[] {GL33C.GL_RG, GL11C.GL_FLOAT};
				case GL33C.GL_DEPTH_COMPONENT32F, GL14C.GL_DEPTH_COMPONENT24, GL14C.GL_DEPTH_COMPONENT32, GL14C.GL_DEPTH_COMPONENT16 -> new int[] {GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT};
				case GL33C.GL_DEPTH24_STENCIL8 -> new int[] {GL33C.GL_DEPTH_STENCIL, GL33C.GL_UNSIGNED_INT_24_8};
				case GL33C.GL_DEPTH32F_STENCIL8 -> new int[] {GL33C.GL_DEPTH_STENCIL, GL33C.GL_FLOAT_32_UNSIGNED_INT_24_8_REV};
				default -> new int[] {GL11C.GL_RGBA, GL11C.GL_FLOAT};
			};
		}
	}
}
