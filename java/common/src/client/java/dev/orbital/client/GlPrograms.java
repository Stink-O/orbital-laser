package dev.orbital.client;

import dev.orbital.OrbitalMod;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.util.Util;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GL41C;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.opengl.KHRParallelShaderCompile;
import org.lwjgl.system.MemoryUtil;

/**
 * One linked OpenGL program in the game's context from a vertex and a fragment shader's GLSL, without the driver's compile or
 * its link ever holding the render thread, where the driver allows it. ShaderWarmup's (every pass, the world warp's terrain
 * pipelines, Distant Horizons' terrain under a warp).
 *
 * The NVIDIA driver compiles a shader on a thread of its own (GL_KHR_parallel_shader_compile) but links the program on the
 * thread that first asks its link status, seconds for a big pass with the driver's cache cold, and while it links every other
 * thread of the process waits at its next OpenGL call (ShaderProc's comment has the measurements). So a program is built in
 * another process (GlBuilder, ShaderProc) and comes over as a program binary in a file (glGetProgramBinary there,
 * glProgramBinary here), which the driver takes in milliseconds. The files are kept, by the driver's name and version and the
 * shaders' text, so from the second start on a program is loaded with no compile at all, whatever the driver's own shader
 * cache holds (`.orbital/programs` in the game folder; `-Dorbital.warmup.cache=DIR`, or `off`: built again every start).
 *
 * Where the builder can't be used, or the driver hands out no binaries, or it refuses one: as before this class, the driver's
 * threads compile and the render thread asks the link status when they are done (a pause the first time).
 */
final class GlPrograms {
	private GlPrograms() {}

	/** One program being built. Made and polled on the render thread. */
	static final class Task {
		final String name;
		final String vertex, fragment;
		/** Vertex attributes bound to locations 0, 1, ... before the link (null: as the shaders say). */
		final String[] attribs;
		private Step step = Step.NEW;
		private String key;
		private CompletableFuture<byte[]> read;
		private CompletableFuture<GlBuilder.Result> built;
		private long builtSince;
		private boolean fresh;
		private int[] shaders = new int[0];
		private long t0;
		/** The linked program in the game's context (0 until done, and if it failed). */
		int id;
		/** What the driver said, if it failed. */
		String log;
		/** How long the driver's link took, and on which thread: "off the render thread", "on the render thread", "from the program cache". */
		long linkMs;
		String how = "";
		/** How long the render thread was held for it in all. */
		long heldMs;
		/** Of that: glProgramBinary, and the link status asked after it (a later frame: LoadBudget). */
		long binaryMs, statusMs;
		/** Builds that came back with no binary (the builder ended under it) and were sent to the builder again. */
		private int retries;
		/** Whether it was with the builder past LIMIT_NS (then built here, as before). */
		private boolean timedOut;

		private Task(String name, String vertex, String fragment, String[] attribs) {
			this.name = name;
			this.vertex = vertex;
			this.fragment = fragment;
			this.attribs = attribs;
		}

		boolean failed() {
			return step == Step.DONE && id == 0;
		}
	}

	private enum Step { NEW, READING, BINARY, BUILDING, WAIT_HERE, ROOM, HERE, DONE }

	private static boolean checked;
	private static boolean binaries;
	/** Whether the binaries are kept for later starts (not with `-Dorbital.warmup.cache=off`: each is then deleted once loaded). */
	private static boolean keep;
	private static Path dir;
	/** The game's driver string (ShaderProc.driver): a program file must be this driver's (safe/ProgramFile). */
	private static String driver;
	private static final String CACHE = System.getProperty("orbital.warmup.cache", "");
	/** A program is with the builder no longer than this (the slowest measured, the World Eater's half stage cold, takes it half a minute). */
	private static final long LIMIT_NS = 600_000_000_000L;

	/**
	 * Render thread, the game's context current, once (ShaderWarmup, as it starts): whether binaries can be loaded here, and where
	 * they are kept. `threads`: the driver's shader compiler threads in the builder.
	 */
	static void setup(int threads) {
		if (checked) {
			return;
		}
		checked = true;
		try {
			GLCapabilities caps = GL.getCapabilities();
			binaries = (caps.OpenGL41 || caps.GL_ARB_get_program_binary) && GL11C.glGetInteger(GL41C.GL_NUM_PROGRAM_BINARY_FORMATS) > 0;
			if (!binaries) {
				return;
			}
			driver = ShaderProc.driver();
			keep = !"off".equals(CACHE);
			Path root = !keep ? Path.of(System.getProperty("java.io.tmpdir"), "orbital-programs-" + ProcessHandle.current().pid())
					: CACHE.isEmpty() ? dev.orbital.platform.Services.PLATFORM.gameDir().resolve(".orbital").resolve("programs") : Path.of(CACHE);
			Path mine = root.resolve(hash(driver).substring(0, 16));
			dir = mine;
			GlBuilder.setup(driver, root, threads);
			GlBuilder.writeChecked(true); // (the files are checked here, in READING: the builder writes version 2 from now on)
			Util.backgroundExecutor().execute(() -> tidy(root, mine));
		} catch (Throwable t) {
			OrbitalMod.LOGGER.info("orbital: no program cache ({})", t.toString());
		}
	}

	/**
	 * At most this many bytes of binaries are kept for this driver (oldest first out). Every laser's programs, all baked (BakeAhead),
	 * take 15-30 MB on NVIDIA (72 programs: 17 MB), so this only bounds a folder that grew past any use. `-Dorbital.warmup.cacheMb=N`.
	 */
	private static final long CACHE_MAX = Long.getLong("orbital.warmup.cacheMb", 512L) << 20;

	/**
	 * Another driver's or driver version's binaries are of no use to this one (a driver update leaves its old folder: gone); nor is one
	 * not loaded for 90 days; and the folder is kept under {@link #CACHE_MAX}, the least recently loaded first out.
	 */
	private static void tidy(Path root, Path mine) {
		try {
			Files.createDirectories(mine);
			long old = System.currentTimeMillis() - 90L * 86_400_000L;
			try (Stream<Path> all = Files.list(root)) {
				for (Path p : (Iterable<Path>) all::iterator) {
					if (!p.equals(mine) && Files.isDirectory(p)) {
						try (Stream<Path> files = Files.list(p)) {
							for (Path f : (Iterable<Path>) files::iterator) {
								Files.deleteIfExists(f);
							}
						}
						Files.deleteIfExists(p);
					}
				}
			}
			java.util.List<Path> kept = new java.util.ArrayList<>();
			try (Stream<Path> files = Files.list(mine)) {
				for (Path f : (Iterable<Path>) files::iterator) {
					String n = f.getFileName().toString();
					// (a .fail is BakeAhead's note that a program does not build with the driver's inlining set: see markFailed; a .primed its
					// note that the binary was drawn once in the primer: markPrimed)
					if (Files.getLastModifiedTime(f).toMillis() < old || !(n.endsWith(".bin") || n.endsWith(".fail") || n.endsWith(".primed"))) {
						Files.deleteIfExists(f);
					} else {
						kept.add(f);
					}
				}
			}
			long total = 0L;
			for (Path f : kept) {
				total += Files.size(f);
			}
			if (total > CACHE_MAX) {
				kept.sort(java.util.Comparator.comparingLong(f -> {
					try {
						return Files.getLastModifiedTime(f).toMillis();
					} catch (IOException e) {
						return 0L;
					}
				}));
				for (Path f : kept) {
					if (total <= CACHE_MAX) {
						break;
					}
					total -= Files.size(f);
					Files.deleteIfExists(f);
				}
			}
			// (requests a game that was killed left behind)
			try (Stream<Path> files = Files.list(root)) {
				for (Path f : (Iterable<Path>) files::iterator) {
					if (f.getFileName().toString().startsWith("request-") && Files.getLastModifiedTime(f).toMillis() < System.currentTimeMillis() - 3_600_000L) {
						Files.deleteIfExists(f);
					}
				}
			}
		} catch (IOException e) {
			OrbitalMod.LOGGER.info("orbital: the program cache could not be tidied ({})", e.toString());
		}
	}

	private static String hash(String text) {
		try {
			byte[] d = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
			StringBuilder b = new StringBuilder();
			for (byte x : d) {
				b.append(String.format("%02x", x));
			}
			return b.toString();
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	/** The name of a program's binary in the cache: its two shaders' text and its attributes, hashed (the driver is the folder's). */
	static String key(String vertex, String fragment, String[] attribs) {
		return hash(vertex + "\u0000" + fragment + "\u0000" + (attribs == null ? "" : String.join(",", attribs)));
	}

	// ---- for BakeAhead: binaries written to the cache by the builder, never loaded here ------------------------------------------

	/** Whether programs can be baked: the driver hands out binaries, they are kept between starts, and the builder is up. */
	static boolean bakeable() {
		return binaries && keep && dir != null && GlBuilder.usable();
	}

	/** What the cache holds for `key`: {@link #NOTHING}, {@link #BINARY}, or {@link #FAILS} (it does not build as asked: markFailed). */
	static int onDisk(String key) {
		if (dir == null) {
			return NOTHING;
		}
		if (Files.isRegularFile(dir.resolve(key + ".bin"))) {
			return BINARY;
		}
		return Files.isRegularFile(dir.resolve(key + ".fail")) ? FAILS : NOTHING;
	}

	static final int NOTHING = 0, BINARY = 1, FAILS = 2;

	/** Has the builder write `key`'s binary to the cache (BakeAhead); nothing comes into the game. */
	static CompletableFuture<GlBuilder.Result> bake(String name, String vertex, String fragment, String key) {
		return GlBuilder.build(name, vertex, fragment, null, dir.resolve(key + ".bin"));
	}

	/** Whether `key`'s binary has been drawn once in the primer (BakeAhead: markPrimed), so the driver's disk cache holds it finished. */
	static boolean primedOnDisk(String key) {
		return dir != null && Files.isRegularFile(dir.resolve(key + ".primed"));
	}

	/** Has the primer draw `key`'s binary once (BakeAhead, GlBuilder.primeAhead): finished in the driver's disk cache for the next start. */
	static CompletableFuture<Boolean> primeAhead(String name, String key) {
		return dir == null ? CompletableFuture.completedFuture(false) : GlBuilder.primeAhead(name, dir.resolve(key + ".bin"));
	}

	/** Notes that `key`'s binary was drawn once in the primer (BakeAhead), so it is not primed again; tidied as a binary. */
	static void markPrimed(String key) {
		try {
			Files.writeString(dir.resolve(key + ".primed"), "");
		} catch (IOException ignored) {
			// (primed again next session)
		}
	}

	/**
	 * Notes that `key` did not build with the driver (BakeAhead: a pass built with the driver's inlining set that does not fit, so that
	 * the game compiles it as usual, and the bake goes on to that version), so the next session does not try it again. Tidied as a binary.
	 */
	static void markFailed(String key) {
		try {
			Files.writeString(dir.resolve(key + ".fail"), "");
		} catch (IOException ignored) {
			// (tried again next session)
		}
	}

	/** Whether programs are built in a process of their own (GlBuilder), so more than one at a time costs the game's own memory nothing. */
	static boolean apart() {
		return binaries && dir != null && GlBuilder.usable();
	}

	/** Starts building a program (render thread). {@link #poll} it each tick until it says done. */
	static Task start(String name, String vertex, String fragment, String[] attribs) {
		setup(1);
		Task t = new Task(name, vertex, fragment, attribs);
		t.t0 = System.nanoTime();
		return t;
	}

	/**
	 * The driver takes a big program's binary in 100 to 200 ms (the World Eater's half stage), on the render thread, as it must:
	 * one a frame at most (LoadBudget: until 2026-12-12 one a tick, and a frame after a long one runs several ticks), so two that are
	 * ready together (a laser's half-size stage and its join, both from the cache) are two frames' work, not one frame twice as long;
	 * its link status is asked in a later frame, and the game finishes its pipeline in another (ShaderWarmup). ShaderWarmup says when a
	 * tick begins. The same budget holds the driver's work that is
	 * done here when it can't be done elsewhere (a driver without binaries: a Mac, or the builder off): handing a program's shaders
	 * to a driver that compiles on the calling thread (no GL_KHR_parallel_shader_compile), and asking a link status, which links it
	 * there and then. So on a Mac, where every program is compiled and linked on the render thread, it is one program's step a tick,
	 * never two programs' (a laser's pass and the world warp's, or its half-size stage and join) in one frame.
	 */
	static void tick() {
		LoadBudget.tick();
	}

	/** Render thread, each tick: moves `t` on. True once it is done: `t.id` is the program, or 0 with `t.log` if it failed. */
	static boolean poll(Task t) {
		long h0 = System.nanoTime();
		try {
			return step(t);
		} finally {
			t.heldMs += (System.nanoTime() - h0) / 1_000_000L;
		}
	}

	private static boolean step(Task t) {
		switch (t.step) {
			case NEW -> {
				if (binaries && dir != null) {
					t.key = key(t.vertex, t.fragment, t.attribs);
					BakeAhead.check(t.name, t.key);
					if (avoid(t.name)) {
						// (played safe after a session that ended inside this pass: its binary goes now, before a new one is written, and
						// it is built anew: in the game if the last session died as the game loaded or drew it, else still in the builder,
						// which keeps a compile of gigabytes out of the game's process: GlBuilder.build asks SafeMode.inGame)
						try {
							Files.deleteIfExists(dir.resolve(t.key + ".bin"));
						} catch (IOException ignored) {
							// (built anew all the same: the new file replaces it)
						}
						build(t);
					} else if (keep) {
						read(t);
					} else {
						build(t);
					}
				} else {
					hereSoon(t);
				}
			}
			case READING -> {
				if (!t.read.isDone() || !LoadBudget.take("binary " + t.name)) {
					return false;
				}
				byte[] b = t.read.getNow(null);
				t.read = null;
				if (b != null && b.length > 8) {
					// (checked before the driver has it: its length, CRC and driver, safe/ProgramFile; version 1 files as far as they can be)
					dev.orbital.safe.ProgramFile.Parsed pf = dev.orbital.safe.ProgramFile.parse(b, driver);
					if (pf == null) {
						OrbitalMod.LOGGER.info("orbital: shader {}: its saved program is not loaded ({}): built again", t.name, dev.orbital.safe.ProgramFile.why(b, driver));
					}
					boolean handed = false;
					if (pf != null) {
						long b0 = System.nanoTime();
						enter("binary load", t.name);
						try {
							handed = hand(t, pf.format(), b, pf.offset());
						} finally {
							leave();
							t.binaryMs = (System.nanoTime() - b0) / 1_000_000L;
						}
					}
					if (handed) {
						// (its link status is asked in a later frame: the driver's work on a big binary is 100-200 ms, and asking at once
						// put whatever of it the driver leaves till then in the same frame)
						t.step = Step.BINARY;
						return false;
					}
					// (a binary the driver does not take, or no longer: gone)
					drop(t);
				}
				notTaken(t);
			}
			case BINARY -> {
				if (parallel() && GL33C.glGetProgrami(t.id, KHRParallelShaderCompile.GL_COMPLETION_STATUS_KHR) == 0) {
					return false; // (a driver that takes a binary on its own threads: not done yet)
				}
				if (!LoadBudget.take("link status " + t.name)) {
					return false;
				}
				long s0 = System.nanoTime();
				boolean linked;
				enter("binary load", t.name);
				try {
					linked = GL33C.glGetProgrami(t.id, GL33C.GL_LINK_STATUS) != 0;
				} finally {
					leave();
					t.statusMs = (System.nanoTime() - s0) / 1_000_000L;
				}
				if (linked) {
					if (!t.fresh) {
						t.how = "from the program cache";
					}
					t.step = Step.DONE;
					if (!keep) {
						drop(t);
					}
					return true;
				}
				GL33C.glDeleteProgram(t.id);
				t.id = 0;
				drop(t);
				notTaken(t);
			}
			case BUILDING -> {
				if (!t.built.isDone()) {
					if (System.nanoTime() - t.builtSince > LIMIT_NS && !t.timedOut) {
						t.timedOut = true;
						GlBuilder.giveUp(t.built);
					}
					return false;
				}
				GlBuilder.Result r = t.built.getNow(null);
				t.built = null;
				if (r != null && r.kind() == GlBuilder.Kind.OK) {
					t.linkMs = r.linkMs();
					t.how = "off the render thread";
					t.fresh = true;
					read(t);
				} else if (r != null && r.kind() == GlBuilder.Kind.FAILED) {
					// (it does not compile, or does not link: it won't here either)
					t.log = r.log();
					t.step = Step.DONE;
					return true;
				} else if (!t.timedOut && t.retries < RETRIES && GlBuilder.usable() && !SafeMode.inGame(t.name)) {
					// (no binary: the builder ended under it (the game ended it, it died). Again in the builder, which starts anew, rather than
					// compiled here: a compile in the game holds the render thread seconds, and its gigabytes are the game's)
					t.retries++;
					OrbitalMod.LOGGER.info("orbital: shader {}: the builder gave no program; sent to it again ({} of {})", t.name, t.retries, RETRIES);
					build(t);
				} else {
					hereSoon(t);
				}
			}
			case WAIT_HERE -> {
				if (!spend()) {
					return false;
				}
				here(t);
			}
			case ROOM -> hereSoon(t); // (asked again: SafeMode.room in here)
			case HERE -> {
				if (parallel() && GL33C.glGetProgrami(t.id, KHRParallelShaderCompile.GL_COMPLETION_STATUS_KHR) == 0) {
					return false;
				}
				if (!spend()) {
					return false; // (another program's driver work was this tick's: this one's link the next)
				}
				// (the driver links it now, on this thread: a pause as long, the first time)
				long l0 = System.nanoTime();
				boolean linked;
				enter("game compile", t.name);
				try {
					linked = GL33C.glGetProgrami(t.id, GL33C.GL_LINK_STATUS) != 0;
				} finally {
					leave();
				}
				t.linkMs = (System.nanoTime() - l0) / 1_000_000L;
				t.how = "on the render thread";
				if (!linked) {
					t.log = failLog(t.id, t.shaders);
				} else {
					linkNote(t);
				}
				for (int s : t.shaders) {
					if (linked) {
						GL33C.glDetachShader(t.id, s);
					}
					GL33C.glDeleteShader(s);
				}
				t.shaders = new int[0];
				if (!linked) {
					GL33C.glDeleteProgram(t.id);
					t.id = 0;
				}
				t.step = Step.DONE;
				return true;
			}
			case DONE -> {
				return true;
			}
		}
		return t.step == Step.DONE;
	}

	/** Reads `t`'s binary from its file, off this thread. */
	private static void read(Task t) {
		Path file = dir.resolve(t.key + ".bin");
		t.read = CompletableFuture.supplyAsync(() -> {
			try {
				if (!Files.isRegularFile(file)) {
					return null;
				}
				byte[] b = Files.readAllBytes(file);
				Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis()));
				return b;
			} catch (IOException e) {
				return null;
			}
		}, Util.backgroundExecutor());
		t.step = Step.READING;
	}

	private static void drop(Task t) {
		Path file = dir.resolve(t.key + ".bin");
		Util.backgroundExecutor().execute(() -> {
			try {
				Files.deleteIfExists(file);
			} catch (IOException ignored) {
				// (tidied another time)
			}
		});
	}

	/**
	 * Builds `t` where it can be: in the builder's process when binaries can come from it, else here. The game's program first: a
	 * bake of the same program under way is waited for rather than started again, and another bake gives way (BakeAhead.giveWay).
	 */
	private static void build(Task t) {
		if (!GlBuilder.usable()) {
			hereSoon(t);
			return;
		}
		CompletableFuture<GlBuilder.Result> same = BakeAhead.giveWay(t.key, gameBuilding());
		t.built = same != null ? same : GlBuilder.build(t.name, t.vertex, t.fragment, t.attribs, dir.resolve(t.key + ".bin"));
		t.builtSince = System.nanoTime();
		t.step = Step.BUILDING;
		BUILDING.add(t.built);
	}

	/** The game's programs with the builder (not BakeAhead's): those not done yet. Render thread. */
	private static final java.util.List<CompletableFuture<GlBuilder.Result>> BUILDING = new java.util.ArrayList<>();

	/** Whether the game has a program with the builder now (BakeAhead starts none while it has). Render thread. */
	static boolean gameBuilding() {
		BUILDING.removeIf(CompletableFuture::isDone);
		return !BUILDING.isEmpty();
	}

	/** This frame's driver work on the render thread, if it is still free (LoadBudget): true, and it is taken. */
	private static boolean spend() {
		return LoadBudget.take("compile here");
	}

	/** Times a program that came back with no binary is sent to the builder again before it is built here. */
	private static final int RETRIES = 2;

	/** `t`'s binary was not taken (or there was none to take): built anew in the builder, or here if it was just built there. */
	private static void notTaken(Task t) {
		if (t.fresh) {
			hereSoon(t); // (just built, and still not taken: built here, as before)
		} else {
			build(t);
		}
	}

	private static boolean parallel() {
		return ShaderWarmup.parallel();
	}

	/** `here(t)` now, or the next tick whose driver work is free if the driver compiles on this thread (no parallel compile). */
	private static void hereSoon(Task t) {
		if (!parallel() && !spend()) {
			t.step = Step.WAIT_HERE;
			return;
		}
		here(t);
	}

	// ---- SafeMode (package 1, round 2026-12-04): the session marker and safe mode ---------------------------------------------------

	/** Whether pipeline `name`'s pass is played safe this session (its binary dropped, built here). */
	static boolean avoid(String name) {
		return SafeMode.avoid(passOf(name));
	}

	/** A risky step of pipeline `name` begins (the session marker). */
	private static void enter(String phase, String name) {
		SafeMode.enter(phase, name);
	}

	/** It has ended. */
	private static void leave() {
		SafeMode.leave();
	}

	/**
	 * The pass a pipeline's name is of (`orbitallaser:pipeline/worldeater_halfin_post` is the World Eater's `worldeater`); a world warp's
	 * (`orbitallaser:pipeline/warp_fold/...`, `orbitallaser:warp_fold/distanthorizons/terrain`) its laser's pass's; anything else its
	 * own name.
	 */
	static String passOf(String name) {
		String n = name.startsWith(ShaderWarmup.PASS_PREFIX) ? name.substring(ShaderWarmup.PASS_PREFIX.length()) : name.replaceFirst("^[a-z_]+:", "");
		if (n.startsWith("warp_")) {
			int end = n.indexOf('/');
			n = end < 0 ? n.substring(5) : n.substring(5, end);
			int us = n.indexOf('_');
			return us < 0 ? n : n.substring(0, us);
		}
		if (n.endsWith("_post")) {
			n = n.substring(0, n.length() - 5);
		}
		return n.replaceAll("_(half|halfin|join)$", "");
	}

	/** Builds `t` in the game's own context: the driver's threads compile, and `step` asks its link status once they are done. */
	private static void here(Task t) {
		// (the machine's memory first, SafeMode.room: a compile of gigabytes into a nearly full machine can end the game)
		if (!SafeMode.room(t.name, (long) t.vertex.length() + t.fragment.length())) {
			t.step = Step.ROOM;
			return;
		}
		enter("game compile", t.name);
		try {
			t.id = GL33C.glCreateProgram();
			t.shaders = hand(t.id, t);
		} finally {
			leave();
		}
		t.step = Step.HERE;
	}

	/** Hands the driver a program's shaders and asks for the link, without waiting for either (in the context current here). */
	private static int[] hand(int program, Task t) {
		int v = GL33C.glCreateShader(GL33C.GL_VERTEX_SHADER);
		GL33C.glShaderSource(v, t.vertex);
		GL33C.glCompileShader(v);
		GL33C.glAttachShader(program, v);
		int f = GL33C.glCreateShader(GL33C.GL_FRAGMENT_SHADER);
		GL33C.glShaderSource(f, t.fragment);
		GL33C.glCompileShader(f);
		GL33C.glAttachShader(program, f);
		if (t.attribs != null) {
			for (int i = 0; i < t.attribs.length; i++) {
				GL33C.glBindAttribLocation(program, i, t.attribs[i]);
			}
		}
		GL33C.glLinkProgram(program);
		return new int[] {v, f};
	}

	private static final boolean MAC = org.lwjgl.system.Platform.get() == org.lwjgl.system.Platform.MACOSX;

	/**
	 * What the driver said of a program that did link (its warnings), once a program: the game logs its own pipelines' (GlProgram.link),
	 * but takes ours already linked (ShaderWarmup.take), so without this nothing of the driver's words on our passes reached the log.
	 * On a Mac at WARN (the port's least tried driver), elsewhere at INFO.
	 */
	private static void linkNote(Task t) {
		try {
			String log = GL33C.glGetProgramInfoLog(t.id, 32768).trim();
			if (log.isEmpty()) {
				return;
			}
			if (log.length() > 2000) {
				log = log.substring(0, 2000) + " ...";
			}
			if (MAC) {
				OrbitalMod.LOGGER.warn("orbital: shader {}: the driver's link log: {}", t.name, log);
			} else {
				OrbitalMod.LOGGER.info("orbital: shader {}: the driver's link log: {}", t.name, log);
			}
		} catch (Throwable ignored) {
			// (only words)
		}
	}

	/** What the driver says of a program that did not link, and of its shaders that did not compile. */
	private static String failLog(int program, int[] shaders) {
		String log = GL33C.glGetProgramInfoLog(program, 32768);
		for (int s : shaders) {
			if (GL33C.glGetShaderi(s, GL33C.GL_COMPILE_STATUS) == 0) {
				log += "\n" + GL33C.glGetShaderInfoLog(s, 32768);
			}
		}
		return log.isBlank() ? "the driver gave no message" : log;
	}

	/**
	 * A program in the game's context from a binary (`bytes` from `from` on), its link status not asked yet (step BINARY asks, in a
	 * later frame). False, and nothing left behind, if the driver refuses it at once.
	 */
	private static boolean hand(Task t, int format, byte[] bytes, int from) {
		int program = GL33C.glCreateProgram();
		ByteBuffer buf = MemoryUtil.memAlloc(bytes.length - from);
		try {
			buf.put(0, bytes, from, bytes.length - from);
			GL11C.glGetError();
			GL41C.glProgramBinary(program, format, buf);
			if (GL11C.glGetError() == GL11C.GL_NO_ERROR) {
				t.id = program;
				return true;
			}
		} catch (Throwable e) {
			// (below)
		} finally {
			MemoryUtil.memFree(buf);
		}
		GL33C.glDeleteProgram(program);
		return false;
	}

}
