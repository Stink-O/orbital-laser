package dev.orbital.client;

import dev.orbital.client.platform.ClientPlatform;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.backend.api.BackendRenderPipeline;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import dev.orbital.OrbitalMod;
import dev.orbital.client.mixin.GlProgramInvoker;
import dev.orbital.client.mixin.PipelineCacheAccessor;
import dev.orbital.client.mixin.RenderSystemAccessor;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.util.Util;
import org.lwjgl.opengl.ARBParallelShaderCompile;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.opengl.KHRParallelShaderCompile;

/**
 * Builds the port's pipelines (every strike pass, their half-size stages, the depth merge, the world warp's terrain) in the
 * background, so the game never stops to compile one. A pass's shader is big (Sky Breaks' is 400 KB of GLSL) and the driver
 * takes 40 s and more to compile one; the game compiles a mod's pipeline on the render thread the first time it is used, so
 * every new laser froze the picture that long on its first strike.
 *
 * Here: the game's own pipeline builder turns a pipeline's shaders into the driver's GLSL on a background thread (as it does
 * for any pipeline); GlPipelineRecompilerMixin catches that text, and this has the driver build the program from it off the
 * render thread (GlPrograms: compiled and linked in a process of its own and handed over as a program binary, or loaded
 * from the binaries kept on disk; where the driver allows neither, compiled on the driver's threads and linked here), asks each tick whether it is done, and only then lets the game finish the pipeline, which takes the finished
 * program (GlPipelineRecompilerMixin again): no compile on the render thread, and no link. Until a pipeline is ready its
 * strike draws nothing (the land and the sounds go on); `ready` says so, and a fire waits for it (dev.orbital.FireHold).
 * Only the chosen laser's passes are asked for (StrikePasses.wantChosen): at the start the laser the wheel last picked (kept
 * between sessions), then each laser the wheel picks as it is picked, and QUALITY's choice of its stages. The driver's compiler
 * takes gigabytes of native memory on one of these passes (each pass its own amount: java/docs/round-2026-11-22/perf-client.md),
 * so building every laser's at the start set a first start's peak by the largest of them all; now it is the largest of the lasers
 * a player picks. A laser fired before its pass is built draws nothing till it is (and moves it to the front). The driver's own
 * shader cache makes later starts quick. `-Dorbital.warmup.all=true` builds every pass at the start, as before.
 */
public final class ShaderWarmup {
	/** HELD: asked for, but not for the laser chosen (a world warp's terrain pipeline): built only once that laser is chosen or it is wanted now. */
	private enum State { HELD, QUEUED, TRANSLATING, COMPILING, READY, FAILED }

	private static final class Job {
		final RenderPipeline pipe;
		State state = State.QUEUED;
		CompletableFuture<CompiledRenderPipeline.Pending> future;
		long since;
		/** When its shaders were translated and handed to the driver. */
		long handed;
		int tries;
		/** The driver's binary of its program, bytes (GL_PROGRAM_BINARY_LENGTH, once built): what keeping it costs, roughly. */
		long bytes;

		Job(RenderPipeline pipe) {
			this.pipe = pipe;
		}
	}

	/** A pipeline's program the driver is building (or has): how it was asked for. */
	private static final class Program {
		final GlPrograms.Task task;
		final BackendRenderPipeline.CreateInfo info;
		boolean taken;
		/** Compiled with the driver's inlining set (NO_INLINE, INLINE_ALL), and the source to compile again as usual if it fails. */
		final Map<BackendRenderPipeline.CreateInfo.Shader, String> retry;

		Program(GlPrograms.Task task, BackendRenderPipeline.CreateInfo info, Map<BackendRenderPipeline.CreateInfo.Shader, String> retry) {
			this.task = task;
			this.info = info;
			this.retry = retry;
		}
	}

	private static final Map<RenderPipeline, Job> JOBS = new LinkedHashMap<>();
	/** The driver's GLSL of each pipeline being built here, by its name (caught on the builder's thread). */
	private static final Map<String, Map<BackendRenderPipeline.CreateInfo.Shader, String>> SOURCES = new ConcurrentHashMap<>();
	private static final Map<String, BackendRenderPipeline.CreateInfo> INFOS = new ConcurrentHashMap<>();
	private static final Map<String, Program> PROGRAMS = new LinkedHashMap<>();
	/** Names of the pipelines being built here: only these are caught and taken. */
	private static final Map<String, Boolean> OURS = new ConcurrentHashMap<>();

	/** Whether the game has asked for pipeline `name` (BakeAhead leaves those to it: the game's build keeps their binaries too). */
	static boolean wanted(String name) {
		return OURS.containsKey(name);
	}

	/**
	 * At most this many with the driver at once, and this many started a frame (each hands the driver a few hundred KB). The
	 * driver's compiler takes gigabytes of native memory on these passes: six at once, with as many compiler threads as it liked,
	 * grew the game by 1-3 GB a second to 10 GB and more on a first start (NVIDIA 615, Linux), and on 2026-11-16 an uncapped
	 * test run took the machine down. So: one at a time; two (a smoke laser's half-size stage and its join side by side: the
	 * wait is the longer of the two, not their sum) only while they are built in a process of their own (GlPrograms.apart: the
	 * memory is that process's, and goes back whole) and the machine has {@link #ROOM_FOR_TWO} of memory to spare.
	 * `-Dorbital.warmup.atOnce=N` sets it whatever the memory, `-Dorbital.warmup.threads=N` the driver's compiler threads.
	 */
	private static final int AT_ONCE_SET = Integer.getInteger("orbital.warmup.atOnce", 0);
	/** Memory free for use (bytes) before two are built at once: the two biggest together take 7 GB (the World Eater's). */
	private static final long ROOM_FOR_TWO = 12L << 30;
	private static long roomAsked;
	private static boolean room;

	/** Whether the machine has the memory free for two of the driver's compiles at once (ROOM_FOR_TWO), asked at most every 2 s. */
	static boolean roomForTwo() {
		long now = System.nanoTime();
		if (roomAsked == 0L || now - roomAsked > 2_000_000_000L) {
			roomAsked = now;
			room = available() >= ROOM_FOR_TWO;
		}
		return room;
	}

	private static int atOnce() {
		if (AT_ONCE_SET > 0) {
			return AT_ONCE_SET;
		}
		if (!GlPrograms.apart()) {
			return 1;
		}
		return roomForTwo() ? 2 : 1;
	}

	/** The machine's memory that is free for use now, bytes (Linux: MemAvailable; elsewhere the free physical memory). 0 if it can't be told. */
	static long available() {
		try {
			java.nio.file.Path info = java.nio.file.Path.of("/proc/meminfo");
			if (java.nio.file.Files.isReadable(info)) {
				for (String line : java.nio.file.Files.readAllLines(info)) {
					if (line.startsWith("MemAvailable:")) {
						return Long.parseLong(line.replaceAll("[^0-9]", "")) << 10;
					}
				}
			}
			if (java.lang.management.ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os) {
				return os.getFreeMemorySize();
			}
		} catch (Throwable ignored) {
			// (one at a time)
		}
		return 0L;
	}

	/** The driver's compiler threads (GL_KHR_parallel_shader_compile). */
	private static final int THREADS = Integer.getInteger("orbital.warmup.threads", 1);
	private static final int STARTS_A_FRAME = 2;
	private static boolean parallel;
	private static boolean initialised;
	private static boolean broken;
	private static long t0;
	private static int done;
	private static int quietTicks;
	private static PipelineCache lastCache;
	/** `-Dorbital.warmup.all=true`: every laser's passes at the start (the old way: the most memory a first start takes). */
	static final boolean ALL = Boolean.getBoolean("orbital.warmup.all");
	/** The laser and QUALITY the chosen passes were last asked for with (the wheel changes them: their passes are asked for then). */
	private static String chosenLaser;
	private static boolean chosenFull;
	private static int chosenVersion; // (the Plasma's, test builds)
	/** The world warps whose terrain pipelines may be built (the chosen lasers' own: a warp's name is its laser's pass's). */
	private static final java.util.Set<String> WARPS = new java.util.HashSet<>();

	/**
	 * A program built outside the game's pipelines (Distant Horizons' terrain with a world warp, client/warp/DhWarp), queued here so
	 * the driver still compiles one thing at a time, and built as the pipelines' are (GlPrograms): started when nothing else is with
	 * the driver, handed back linked.
	 */
	public interface Extra {
		String name();

		/** Its vertex and its fragment shader's GLSL (render thread, as its turn comes). Throws if they can't be put together. */
		String[] sources() throws Exception;

		/** Its vertex attributes' names, bound to locations 0, 1, ... before the link (null: as the shaders say). */
		String[] attribs();

		/** Render thread: `program` is linked and its own to keep; 0 if it failed (`log` says why: the driver's words, or the exception's). */
		void built(int program, String log);
	}

	/** An extra that has been started. */
	private record ExtraRun(Extra extra, GlPrograms.Task task, long since) {}

	private static final List<Extra> EXTRA_QUEUE = new ArrayList<>();
	private static final List<ExtraRun> EXTRA_BUSY = new ArrayList<>();

	/** Queues `e` behind what is waiting. Render thread. */
	public static void extra(Extra e) {
		EXTRA_QUEUE.add(e);
	}

	/** Whether the driver compiles on its own threads (GL_KHR_parallel_shader_compile): a program's completion can be polled. */
	public static boolean parallel() {
		return parallel;
	}

	/** The extras' turn of a tick: those started are asked whether they are done; one waiting is started if the driver is free. */
	private static void stepExtras(int busy) {
		for (java.util.Iterator<ExtraRun> it = EXTRA_BUSY.iterator(); it.hasNext();) {
			ExtraRun r = it.next();
			try {
				if (!GlPrograms.poll(r.task())) {
					continue;
				}
				said(r.extra().name(), r.task());
				if (r.task().id == 0) {
					OrbitalMod.LOGGER.error("orbital: shader {} left out: the driver did not compile it: {}", r.extra().name(), String.valueOf(r.task().log).trim());
				} else {
					OrbitalMod.LOGGER.info("orbital: shader {} ready in {} s", r.extra().name(), String.format("%.1f", (System.nanoTime() - r.since()) / 1e9));
				}
				r.extra().built(r.task().id, r.task().log);
			} catch (Throwable t) {
				OrbitalMod.LOGGER.error("orbital: shader {} left out", r.extra().name(), t);
			}
			it.remove();
		}
		if (busy + EXTRA_BUSY.size() < atOnce() && !EXTRA_QUEUE.isEmpty()) {
			Extra e = EXTRA_QUEUE.remove(0);
			try {
				String[] src = e.sources();
				EXTRA_BUSY.add(new ExtraRun(e, GlPrograms.start(e.name(), src[0], src[1], e.attribs()), System.nanoTime()));
				OrbitalMod.LOGGER.info("orbital: shader {}: compiling", e.name());
			} catch (Throwable t) {
				OrbitalMod.LOGGER.error("orbital: shader {} left out", e.name(), t);
				try {
					e.built(0, t.toString());
				} catch (Throwable ignored) {
					// (said)
				}
			}
		}
	}

	/**
	 * The log's word on a pause: any program whose building held the render thread a quarter of a second or more. And one the
	 * driver compiled in the game itself has left its compiler's freed memory with the game's C library: handed back once idle.
	 */
	private static void said(String name, GlPrograms.Task t) {
		if ("on the render thread".equals(t.how)) {
			trimSoon = true;
		}
		if (t.heldMs >= 250L) {
			dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: shader {}: building it held the render thread {} ms (its link {} ms, {})", name, t.heldMs, t.linkMs, t.how);
		}
	}

	private ShaderWarmup() {}

	/** Asks for `pipe` to be built in the background (first come, first built). Render thread. */
	public static void want(RenderPipeline pipe) {
		if (pipe != null && BakeAhead.capture(pipe)) {
			return; // (the pipeline BakeAhead has StrikeShader make, to bake: never built into the game)
		}
		if (pipe == null || broken) {
			return;
		}
		JOBS.computeIfAbsent(pipe, p -> {
			OURS.put(p.getLocation().toString(), Boolean.TRUE);
			Job j = new Job(p);
			String warp = warpOf(p);
			if (warp != null && !ALL && !WARPS.contains(warp)) {
				j.state = State.HELD;
			}
			return j;
		});
	}

	/**
	 * The world warp a pipeline is the terrain's version for (WarpRender names them `pipeline/warp_NAME/...`, its variants
	 * `pipeline/warp_NAME_VARIANT/...`: the Fold's `_lean1`, `_foldswell` and so on), or null. A variant is its warp's: built with it
	 * once its laser is chosen, and waited for with it (until jc11-foldphases a variant's name was taken for a warp of its own, never
	 * chosen, so the Fold's ripple and phase programs were built only as the strike first wanted them, and drawn as the whole warp
	 * till then).
	 */
	private static String warpOf(RenderPipeline p) {
		String path = p.getLocation().getPath();
		if (!path.startsWith("pipeline/warp_")) {
			return null;
		}
		int end = path.indexOf('/', 14);
		String name = end < 0 ? path.substring(14) : path.substring(14, end);
		int us = name.indexOf('_');
		return us < 0 ? name : name.substring(0, us);
	}

	/** The world warp `name`'s terrain pipelines may be built now (its laser was chosen): those held are queued. */
	static void allowWarp(String name) {
		if (WARPS.add(name)) {
			for (Job j : JOBS.values()) {
				if (j.state == State.HELD && name.equals(warpOf(j.pipe))) {
					j.state = State.QUEUED;
				}
			}
		}
	}

	/**
	 * Whether the world warp `name`'s terrain pipelines are all built or given up on: those made so far, which are the ones for
	 * the terrain pipelines the game has drawn with (WarpRender.prewarm: the game's own, or Sodium's when it draws the land). True
	 * with no such warp.
	 */
	static boolean warpReady(String name) {
		if (broken) {
			return true;
		}
		for (Job j : JOBS.values()) {
			if (j.state != State.READY && j.state != State.FAILED && name.equals(warpOf(j.pipe))) {
				return false;
			}
		}
		return true;
	}

	/** Moves `pipe` to the front of the queue, if it is still waiting (the laser picked or a strike that wants it now). */
	public static void urgent(RenderPipeline pipe) {
		want(pipe);
		Job j = JOBS.get(pipe);
		if (j != null && j.state == State.HELD) {
			j.state = State.QUEUED;
		}
		if (j != null && j.state == State.QUEUED) {
			JOBS.remove(pipe);
			LinkedHashMap<RenderPipeline, Job> rest = new LinkedHashMap<>(JOBS);
			JOBS.clear();
			JOBS.put(pipe, j);
			JOBS.putAll(rest);
		}
	}

	/** Whether the game has nothing of its own with this builder now (BakeAhead bakes only then): every pass asked for built. */
	static boolean idle() {
		return initialised && !broken && allDone();
	}

	/** Whether every pass asked for is built or given up (the client test waits for it, so a strike's numbers are its own). */
	public static boolean allDone() {
		if (broken) {
			return true;
		}
		if (!initialised) {
			return false;
		}
		if (!EXTRA_QUEUE.isEmpty() || !EXTRA_BUSY.isEmpty()) {
			return false;
		}
		for (Job j : JOBS.values()) {
			if (j.state != State.READY && j.state != State.FAILED && j.state != State.HELD) {
				return false;
			}
		}
		return true;
	}

	/** Whether `pipe` can be drawn with now without the game compiling it there and then. */
	public static boolean ready(RenderPipeline pipe) {
		if (broken) {
			return true; // (the old way: the game compiles it when asked)
		}
		Job j = JOBS.get(pipe);
		return j != null && (j.state == State.READY || j.state == State.FAILED);
	}

	/** The driver's binary length of `program` (bytes), 0 if it can't say. */
	private static long binaryLength(int program) {
		try {
			return program == 0 ? 0L : Math.max(0, org.lwjgl.opengl.GL41C.glGetProgrami(program, org.lwjgl.opengl.GL41C.GL_PROGRAM_BINARY_LENGTH));
		} catch (Throwable t) {
			return 0L;
		}
	}

	/** The bytes `pipe`'s program holds (its binary's length), 0 if it is not built here. */
	public static long bytes(RenderPipeline pipe) {
		Job j = pipe == null ? null : JOBS.get(pipe);
		return j != null && j.state == State.READY ? j.bytes : 0L;
	}

	/**
	 * Lets `pipe`'s built program go (LaserResidency: a laser no longer kept): the game's compiled pipeline is taken out of its cache
	 * and closed (the driver frees the program), and it counts as not built, so it is built again when next wanted, from the
	 * programs kept on disk (GlPrograms: about a second). A world warp's goes back to waiting for its laser to be chosen again
	 * (holdWarp). True if there was one to let go. Render thread; never for a pipeline a strike on screen draws with.
	 */
	public static boolean release(RenderPipeline pipe) {
		Job j = pipe == null ? null : JOBS.get(pipe);
		if (j == null || j.state != State.READY || lastCache == null) {
			return false;
		}
		CompiledRenderPipeline c = ((PipelineCacheAccessor) lastCache).orbital$cache().remove(pipe);
		if (c != null && !c.isClosed()) {
			c.close();
		}
		if (warpOf(pipe) != null) {
			j.state = State.HELD;
			j.future = null;
			j.bytes = 0L;
		} else {
			JOBS.remove(pipe);
		}
		released++;
		return true;
	}

	/** The world warp `name`'s held pipelines wait again for its laser to be chosen (allowWarp), rather than being built at once. */
	public static void holdWarp(String name) {
		WARPS.remove(name);
	}

	/** Pipelines let go so far (release), for the log and `mcctl memory`. */
	static int released;

	/** Whether `pipe` failed to build (it is then left out, as a shader that does not compile always was). */
	public static boolean failed(RenderPipeline pipe) {
		Job j = JOBS.get(pipe);
		return j != null && j.state == State.FAILED;
	}

	/** Each client tick (render thread): starts what is waiting, hands translated shaders to the driver, finishes what it compiled. */
	public static void tick() {
		if (broken) {
			try {
				GlPrograms.tick();
				stepExtras(0); // (the game compiles its pipelines itself now; these still go to the driver one at a time)
			} catch (Throwable t) {
				EXTRA_QUEUE.clear();
			}
			return;
		}
		try {
			if (!initialised) {
				if (!init()) {
					return;
				}
			}
			if (!ClientState.laser.equals(chosenLaser) || chosenVersion != dev.orbital.plasma.PsTable.version || ClientState.qualityFull != chosenFull) {
				// (the wheel picked another laser, or QUALITY changed: its passes, ahead of what else is waiting)
				chosenLaser = ClientState.laser;
		chosenVersion = dev.orbital.plasma.PsTable.version;
				chosenFull = ClientState.qualityFull;
				StrikePasses.wantChosen(true);
			}
			step();
		} catch (Throwable t) {
			broken = true;
			OrbitalMod.LOGGER.error("orbital: building the shaders in the background failed; they are compiled when first used instead (a pause)", t);
		}
		report();
		if (!broken) {
			BakeAhead.tick();
		}
	}

	/**
	 * A frame of a world's loading screen with no world yet (LoadScreen): the same step, as the game runs no client ticks while it waits for
	 * the integrated server. Only where programs are built in a process of their own: a driver that compiles here would hold the loading
	 * screen up for as long as that takes.
	 */
	static void loadingFrame() {
		if (broken) {
			return;
		}
		try {
			if ((initialised || init()) && GlPrograms.apart()) {
				step();
			}
		} catch (Throwable t) {
			broken = true;
			OrbitalMod.LOGGER.error("orbital: building the shaders in the background failed; they are compiled when first used instead (a pause)", t);
		}
	}

	/** Whether what is asked for comes off the disk alone, as far as is known yet: nothing with the compiler, there or here (LoadScreen.hold). */
	static boolean offDisk() {
		return initialised && !broken && GlPrograms.apart() && !GlPrograms.gameBuilding();
	}

	/** What the server was last told (the laser and whether its effects are built), and in which world. */
	private static String saidLaser;
	private static boolean saidBuilt;
	private static Object saidTo;
	/** When the chosen laser's effects were last found not built, and the longest frame since (the log's, as they become built). */
	private static long waitSince;
	private static String waitLaser;
	private static long waitDone;
	private static long waitFrameNs;
	private static long lastFrameNs;
	private static volatile boolean builtLast = true;

	/** Whether the chosen laser's effects were built at the last tick (the status panel's, the control channel's). */
	static boolean builtNow() {
		return builtLast;
	}

	/**
	 * Tells the server whether everything a strike of the chosen laser draws with is built here, whenever that changes (and as a
	 * world is joined): the server holds a fire of this player's until it is (dev.orbital.FireHold), so a strike never runs ahead
	 * of its picture. Built is also said when this builder has failed (the game then compiles a pass when it is first drawn).
	 */
	private static void report() {
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
		if (mc.player == null || mc.getConnection() == null) {
			saidTo = null;
			return;
		}
		boolean built;
		try {
			built = broken || (initialised && StrikePasses.chosenBuilt());
		} catch (Throwable t) {
			built = true; // (never a strike kept waiting by a fault here)
		}
		builtLast = built;
		long now = System.nanoTime();
		String laser = ClientState.laser;
		if (!built) {
			if (waitSince == 0L || !laser.equals(waitLaser)) {
				OrbitalMod.LOGGER.info("orbital: building {}'s effects", laser);
				waitSince = now;
				waitFrameNs = 0L;
				waitLaser = laser;
			}
			waitDone = 0L;
		} else if (waitSince != 0L && waitDone == 0L) {
			// (said at the end of the frame this tick is in: a pass's link, which holds the render thread, is in this very tick)
			waitDone = now;
		}
		if (saidTo == mc.getConnection() && laser.equals(saidLaser) && built == saidBuilt) {
			return;
		}
		if (!ClientPlatform.CLIENT.canSend(dev.orbital.FireHold.Built.TYPE)) {
			return;
		}
		ClientPlatform.CLIENT.send(new dev.orbital.FireHold.Built(laser, built));
		saidTo = mc.getConnection();
		saidLaser = laser;
		saidBuilt = built;
	}

	/** Each frame (render thread): the longest frame while the chosen laser's effects are being built, for the log. */
	static void frame() {
		long now = System.nanoTime();
		if (waitSince != 0L && lastFrameNs != 0L) {
			waitFrameNs = Math.max(waitFrameNs, now - lastFrameNs);
		}
		lastFrameNs = now;
		if (waitDone != 0L) {
			OrbitalMod.LOGGER.info("orbital: {}'s effects built {} s after it was picked (the longest frame meanwhile {} ms)", waitLaser,
					String.format("%.1f", (waitDone - waitSince) / 1e9), waitFrameNs / 1_000_000L);
			waitSince = 0L;
			waitDone = 0L;
		}
	}

	private static boolean init() {
		// (not before the game has loaded its resources: the shaders' text comes from them, and before the loading screen is done
		// every pipeline's source is missing)
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
		if (!mc.isGameLoadFinished() || mc.gui.overlay() != null || ++quietTicks < 20) {
			return false;
		}
		PipelineCache cache = RenderSystemAccessor.orbital$currentCache();
		if (RenderSystem.tryGetDevice() == null || cache == null) {
			return false;
		}
		initialised = true;
		t0 = System.nanoTime();
		if (GraphicsApi.notOpenGl()) {
			// (Vulkan: nothing here can build its pipelines; the game compiles each when first drawn, and the wheel's plate says the
			// effects need OpenGL)
			broken = true;
			OrbitalMod.LOGGER.warn("orbital: the game draws with {}, not OpenGL: the strike effects are made for OpenGL (Video Settings > Graphics API)",
					GraphicsApi.backend());
			return false;
		}
		GLCapabilities caps = GL.getCapabilities();
		GlDiag.driver();
		if (caps.GL_KHR_parallel_shader_compile) {
			KHRParallelShaderCompile.glMaxShaderCompilerThreadsKHR(THREADS);
			parallel = true;
		} else if (caps.GL_ARB_parallel_shader_compile) {
			ARBParallelShaderCompile.glMaxShaderCompilerThreadsARB(THREADS);
			parallel = true;
		}
		GlPrograms.setup(THREADS);
		OrbitalMod.LOGGER.info("orbital: building the shaders in the background ({}; {} at once, {} compiler threads; {})",
				GlPrograms.apart() ? "compiled and linked in a process of their own, then kept on disk" : parallel ? "the driver compiles them on its own threads and links them on the render thread"
						: "this driver compiles on the render thread: expect short pauses now, none at a strike",
				atOnce(), THREADS, ALL ? "every laser's passes" : "the chosen laser's passes, then each laser's as the wheel picks it");
		chosenLaser = ClientState.laser;
		chosenVersion = dev.orbital.plasma.PsTable.version;
		chosenFull = ClientState.qualityFull;
		if (ALL) {
			StrikePasses.wantAll();
		} else {
			StrikePasses.wantChosen(false);
		}
		return true;
	}

	private static void step() {
		GlPrograms.tick();
		PipelineCache cache = RenderSystemAccessor.orbital$currentCache();
		if (cache == null) {
			return;
		}
		if (cache != lastCache) {
			// (the resources were reloaded: a new cache, without what was built into the last one; everything again, which the
			// driver's own cache makes quick)
			if (lastCache != null) {
				for (Job j : JOBS.values()) {
					if (j.state == State.READY || j.state == State.FAILED) {
						j.state = State.QUEUED;
						j.tries = 0;
					}
				}
				OrbitalMod.LOGGER.info("orbital: the resources were reloaded: building the shaders again");
				StrikePrime.forgetAll(); // (new programs: each drawn once ahead again)
				dev.orbital.client.warp.WarpRender.forgetPrimed();
			}
			lastCache = cache;
		}
		ShaderSource source = ((PipelineCacheAccessor) cache).orbital$shaderSource();
		int busy = EXTRA_BUSY.size(), started = 0;
		for (Job j : JOBS.values()) {
			if (j.state == State.TRANSLATING || j.state == State.COMPILING) {
				busy++;
			}
		}
		for (Job j : new ArrayList<>(JOBS.values())) {
			switch (j.state) {
				case QUEUED -> {
					// (not while BakeAhead's translation of the same pipeline is under way: the two would be taken for each other)
					if (busy < atOnce() && started < STARTS_A_FRAME && !BakeAhead.translating(j.pipe.getLocation().toString())) {
						j.future = RenderSystem.getDevice().compilePipeline(j.pipe, source, Util.backgroundExecutor());
						j.state = State.TRANSLATING;
						j.since = System.nanoTime();
						busy++;
					}
				}
				case TRANSLATING -> {
					if (j.future.isDone()) {
						String name = j.pipe.getLocation().toString();
						Map<BackendRenderPipeline.CreateInfo.Shader, String> src = SOURCES.remove(name);
						BackendRenderPipeline.CreateInfo info = INFOS.remove(name);
						if (j.future.isCompletedExceptionally() || src == null || info == null) {
							if (++j.tries < 3) {
								j.state = State.QUEUED; // (the resources may have been reloading: again, a little later)
								busy--;
							} else {
								fail(j, "its shaders could not be translated (the log above says why)");
							}
						} else if (started < STARTS_A_FRAME) {
							PROGRAMS.put(name, start(src, info, inlining(name)));
							OrbitalMod.LOGGER.info("orbital: shader {}: compiling", name);
							j.state = State.COMPILING;
							j.handed = System.nanoTime();
							started++;
						} else {
							SOURCES.put(name, src); // (next frame: this one has handed the driver enough)
							INFOS.put(name, info);
						}
					}
				}
				case COMPILING -> {
					String name = j.pipe.getLocation().toString();
					Program p = PROGRAMS.get(name);
					if (GlPrograms.poll(p.task)) {
						if (p.task.id != 0 && !LoadBudget.take("finish " + name)) {
							continue; // (the game finishes its pipeline in a frame of its own: this frame took its binary or another's)
						}
						said(name, p.task);
						if (p.task.id == 0) {
							String log = String.valueOf(p.task.log);
							Map<BackendRenderPipeline.CreateInfo.Shader, String> again = p.retry;
							PROGRAMS.remove(name);
							if (again != null) {
								// (the driver's compiler with its inlining set has failed on a pass (inlined whole, a pass past its ~64K
								// instructions; inlining off, a fault of its own): the same, as the driver builds it by default)
								OrbitalMod.LOGGER.info("orbital: shader {} did not compile with the driver's inlining set; compiling it as usual ({})", name,
										log.trim().lines().filter(l -> l.contains("error")).findFirst().orElse("no message"));
								PROGRAMS.put(name, start(again, p.info, null));
								j.since = System.nanoTime();
								j.handed = j.since;
							} else {
								fail(j, "the driver did not compile it: " + log.trim());
							}
						} else {
							// (the game finishes the pipeline now, taking this program: GlPipelineRecompilerMixin)
							long f0 = System.nanoTime();
							CompiledRenderPipeline compiled = j.future.join().finishCompile();
							long fms = (System.nanoTime() - f0) / 1_000_000L;
							if (fms >= 100L) {
								dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: shader {}: the game took the finished program on the render thread in {} ms", name, fms);
							}
							Program left = PROGRAMS.remove(name);
							if (left != null && !left.taken) {
								GL33C.glDeleteProgram(left.task.id);
							}
							if (compiled == null) {
								fail(j, "the game could not finish it");
							} else {
								lastCache.insert(j.pipe, compiled);
								j.state = State.READY;
								j.bytes = binaryLength(p.task.id);
								done++;
								long now = System.nanoTime();
								OrbitalMod.LOGGER.info("orbital: shader {} ready in {} s (translated in {} s; the driver {} s, its link {} ms {}; the render thread held {} ms to take it: its binary {} ms, its link status {} ms, the game's finish {} ms, each in a frame of its own; {} of {}, {} s since the start)", name,
										String.format("%.1f", (now - j.since) / 1e9), String.format("%.1f", (j.handed - j.since) / 1e9),
										String.format("%.1f", (now - j.handed) / 1e9), p.task.linkMs, p.task.how, p.task.heldMs + fms,
										p.task.binaryMs, p.task.statusMs, fms,
										done, JOBS.values().stream().filter(x -> x.state != State.HELD).count(),
										String.format("%.0f", (now - t0) / 1e9));
							}
						}
					}
				}
				default -> {
				}
			}
		}
		int with = 0;
		for (Job j : JOBS.values()) {
			if (j.state == State.TRANSLATING || j.state == State.COMPILING) {
				with++;
			}
		}
		stepExtras(with);
		trimIfIdle();
	}

	/**
	 * The driver's compiler frees what it took for a pass, but into the C library's heap, which keeps it: the game stayed as big as the
	 * largest compile had made it (a cold Sky Breaks half stage: 3.5 GB held after it was done, 0.16 GB after malloc_trim). So once
	 * nothing is with the driver, the C library is asked to give the free memory back (glibc's malloc_trim, Linux only), off the
	 * render thread. `-Dorbital.warmup.trim=false` leaves it.
	 */
	private static boolean trimSoon;
	private static final boolean TRIM = !"false".equals(System.getProperty("orbital.warmup.trim"));
	private static long trimFn = -1L;

	private static void trimIfIdle() {
		if (!trimSoon || !TRIM || !EXTRA_BUSY.isEmpty()) {
			return;
		}
		for (Job j : JOBS.values()) {
			if (j.state == State.TRANSLATING || j.state == State.COMPILING) {
				return;
			}
		}
		trimSoon = false;
		if (trimFn == -1L) {
			trimFn = 0L;
			try {
				if (org.lwjgl.system.Platform.get() == org.lwjgl.system.Platform.LINUX) {
					// (the program's own handle: its symbols and the libraries it loaded, the C library among them; none where it is
					// not glibc)
					long self = org.lwjgl.system.linux.DynamicLinkLoader.ndlopen(0L, org.lwjgl.system.linux.DynamicLinkLoader.RTLD_LAZY);
					if (self != 0L) {
						trimFn = org.lwjgl.system.linux.DynamicLinkLoader.dlsym(self, "malloc_trim");
					}
				}
			} catch (Throwable t) {
				trimFn = 0L;
				OrbitalMod.LOGGER.info("orbital: malloc_trim not found ({}): the shader compiler's freed memory stays with the C library", t.toString());
			}
		}
		if (trimFn == 0L) {
			return;
		}
		long fn = trimFn;
		Util.backgroundExecutor().execute(() -> {
			long t = System.nanoTime();
			org.lwjgl.system.JNI.invokePI(0L, fn); // malloc_trim(0)
			dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: the shader compiler's freed memory handed back ({} ms)", (System.nanoTime() - t) / 1_000_000L);
		});
	}

	private static void fail(Job j, String why) {
		j.state = State.FAILED;
		OrbitalMod.LOGGER.error("orbital: shader {} left out: {}", j.pipe.getLocation(), why);
	}

	/** Has the driver build a pipeline's program from its shaders' GLSL (GlPrograms): `step` asks each tick whether it is done. */
	private static Program start(Map<BackendRenderPipeline.CreateInfo.Shader, String> src, BackendRenderPipeline.CreateInfo info, String inline) {
		String[] vf = texts(src, info, inline);
		return new Program(GlPrograms.start(info.name(), vf[0], vf[1], null), info, inline != null ? src : null);
	}

	/**
	 * The vertex and the fragment shader's GLSL the driver is handed for a pipeline, from the game's translation: the fragment's with
	 * the driver's inlining (`inline`: "none", "all" or null) and any measuring pragma. BakeAhead hands the builder the same text, so its
	 * binary is the one the game looks for (GlPrograms.key).
	 */
	static String[] texts(Map<BackendRenderPipeline.CreateInfo.Shader, String> src, BackendRenderPipeline.CreateInfo info, String inline) {
		String vertex = null, fragment = null;
		for (BackendRenderPipeline.CreateInfo.Shader s : info.shaders()) {
			switch (s.module().type()) {
				case VERTEX -> vertex = src.get(s);
				case FRAGMENT -> fragment = withPragma(info.name(), inline != null ? withInlining(src.get(s), inline) : src.get(s));
			}
		}
		return new String[] {vertex, fragment};
	}

	/**
	 * The passes compiled with the NVIDIA compiler's inlining off (`#pragma optionNV(inline none)`): what the driver's compiler holds
	 * while it builds a pass is set by its inlining (the World Eater's and Sky Breaks' passes take 6.1-6.6 GB with it, 2.4-2.6 GB without;
	 * unrolling makes no difference), so the biggest passes are built without it. Other drivers ignore the pragma. A pass that fails so
	 * (the driver's compiler has failed on one) is compiled again as usual. `-Dorbital.warmup.noinline=NAME,NAME` (pass names, `all`,
	 * or `none`) changes the list.
	 */
	private static final String NO_INLINE_DEFAULT = "none";
	static final java.util.Set<String> NO_INLINE = java.util.Set.of(System.getProperty("orbital.warmup.noinline", NO_INLINE_DEFAULT).split(","));

	/**
	 * The passes compiled with everything inlined (`#pragma optionNV(inline all)`). NVIDIA's OpenGL compiler goes through its own
	 * assembly (NV_gpu_program5, the program binary's `!!NVfp5.0`), which holds at most ~64K instructions: a pass bigger than that
	 * inlined has its commonest small pieces (the table read, smoothstep, a hash) made subroutines, called hundreds of times, and runs
	 * ~3x slower than the same code on Vulkan, whatever the pragmas (tools/passbench, java/docs/round-2026-12-01-port/passes.md). A
	 * pass that fits inlined whole is told to be (by default the driver inlines only as far as it judges fit, and gives up too early on
	 * these); one that does not fit fails ("too many instructions") and is compiled again as usual, as with NO_INLINE. The World Eater's
	 * half-size stage fits since tools/build_shader.py splits it in two (4f); the Convergence's FULL pass fits as it is (outlined: 648 calls,
	 * 10-36 ms on Horizon's preview's inputs; inlined: none, 5-13 ms, the same pixels, and compiled in 13 s and 3.3 GB against 18 s and
	 * 4.9 GB: java/docs/round-2026-12-01-port/passes2.md); the Downfall's fits since tools/build_shader.py traces and shades its wreck
	 * from one place each (3j, downfall_gl: outlined 693 calls, 6.6-33 ms; inlined none, 3.8-14 ms, compiled in 10 s and 1.9 GB against
	 * 16 s and 4.0 GB: java/docs/round-2026-12-01-port/passes3.md). Other drivers ignore the pragma.
	 * `-Dorbital.warmup.inlineall=NAME,NAME` (pass names, `all`, or `none`) changes the list.
	 */
	private static final String INLINE_ALL_DEFAULT = "worldeater_half,worldeater_halfin,convergence,downfall";
	static final java.util.Set<String> INLINE_ALL = java.util.Set.of(System.getProperty("orbital.warmup.inlineall", INLINE_ALL_DEFAULT).split(","));

	/**
	 * A pass's pipeline's name before the pass's own (`orbitallaser:pipeline/`). Its length was written as 17 (`orbital:pipeline/`)
	 * until 2026-12-03: after the mod id became orbitallaser no pass matched INLINE_ALL (nor a NO_INLINE or nvpragma list), and the
	 * World Eater's half stage, the Convergence and the Downfall were drawn outlined again (the World Eater ~10x slower).
	 */
	static final String PASS_PREFIX = dev.orbital.OrbitalMod.MOD_ID + ":pipeline/";

	/** The driver's inlining for pipeline `name`: "none", "all", or null (as the driver chooses). */
	static String inlining(String name) {
		if (noInline(name)) {
			return "none";
		}
		if (INLINE_ALL.contains("none") || !name.startsWith(PASS_PREFIX) || !name.endsWith("_post")) {
			return null;
		}
		String pass = name.substring(PASS_PREFIX.length(), name.length() - 5);
		return INLINE_ALL.contains("all") || INLINE_ALL.contains(pass) ? "all" : null;
	}

	/** Whether pipeline `name` (`orbitallaser:pipeline/PASS_post`, `PASS_half_post`, `PASS_join_post`) is compiled with inlining off. */
	private static boolean noInline(String name) {
		if (NO_INLINE.contains("none") || !name.startsWith(PASS_PREFIX) || !name.endsWith("_post")) {
			return false;
		}
		if (NO_INLINE.contains("all")) {
			return true;
		}
		return names(NO_INLINE, name.substring(PASS_PREFIX.length(), name.length() - 5));
	}

	/**
	 * Whether a list of pass names (NO_INLINE's, nvpragmaPasses') names program `program` (a pass, or one of its stages:
	 * PASS_half, PASS_halfin, PASS_join): by its own name, or by its pass's. One rule for both lists (until 2026-12-04 the nvpragma
	 * list's left `_halfin` out, so `worldeater` missed the World Eater's other half stage).
	 */
	static boolean names(java.util.Set<String> list, String program) {
		return list.contains(program) || list.contains(program.replaceAll("_(half|halfin|join)$", ""));
	}

	/** The GLSL with the NVIDIA pragma that sets the compiler's inlining (`none` or `all`), after its #version line. */
	private static String withInlining(String glsl, String how) {
		int eol = glsl.startsWith("#version") ? glsl.indexOf('\n') : -1;
		String line = "#pragma optionNV(inline " + how + ")\n";
		return eol < 0 ? line + glsl : glsl.substring(0, eol + 1) + line + glsl.substring(eol + 1);
	}

	/**
	 * `-Dorbital.warmup.nvpragma="unroll none"` (for measuring; off by default): `#pragma optionNV(...)` with that text put after the
	 * #version line of the passes named in `-Dorbital.warmup.nvpragmaPasses=NAME,NAME` (as noinline's names; default all). Only the
	 * NVIDIA driver reads it (others ignore an unknown pragma); it is part of the text, so the program cache keys it apart.
	 */
	private static final String NV_PRAGMA = System.getProperty("orbital.warmup.nvpragma", "").replace('_', ' '); // (unroll_none: an underscore for the space)
	private static final java.util.Set<String> NV_PRAGMA_PASSES = java.util.Set.of(System.getProperty("orbital.warmup.nvpragmaPasses", "all").split(","));

	private static String withPragma(String name, String glsl) {
		return withPragma(name, glsl, NV_PRAGMA, NV_PRAGMA_PASSES);
	}

	/** {@link #withPragma(String, String)} with the pragma's text and its passes given (InlineAllTest). */
	static String withPragma(String name, String glsl, String pragma, java.util.Set<String> passes) {
		if (pragma.isEmpty() || !name.startsWith(PASS_PREFIX) || !name.endsWith("_post")) {
			return glsl;
		}
		if (!passes.contains("all") && !names(passes, name.substring(PASS_PREFIX.length(), name.length() - 5))) {
			return glsl;
		}
		int eol = glsl.startsWith("#version") ? glsl.indexOf('\n') : -1;
		String line = "#pragma optionNV(" + pragma + ")\n";
		return eol < 0 ? line + glsl : glsl.substring(0, eol + 1) + line + glsl.substring(eol + 1);
	}

	/**
	 * `-Dorbital.warmup.dump=DIR`: the driver's GLSL of every pipeline built here written to DIR (NAME.vert, NAME.frag), as the
	 * driver is handed it, for measuring its compile outside the game (tools/glcompile).
	 */
	private static final String DUMP = System.getProperty("orbital.warmup.dump");

	private static void dump(BackendRenderPipeline.CreateInfo info, Map<BackendRenderPipeline.CreateInfo.Shader, String> src) {
		try {
			java.nio.file.Path dir = java.nio.file.Path.of(DUMP);
			java.nio.file.Files.createDirectories(dir);
			String base = info.name().replaceAll("[^A-Za-z0-9_.-]", "_");
			for (Map.Entry<BackendRenderPipeline.CreateInfo.Shader, String> e : src.entrySet()) {
				String ext = switch (e.getKey().module().type()) {
					case VERTEX -> ".vert";
					case FRAGMENT -> ".frag";
				};
				java.nio.file.Files.writeString(dir.resolve(base + ext), e.getValue());
			}
		} catch (Exception e) {
			OrbitalMod.LOGGER.info("orbital: could not dump {}'s shaders: {}", info.name(), e.toString());
		}
	}

	// ---- for GlPipelineRecompilerMixin ---------------------------------------------------------------------------------------

	/** The builder's thread has the driver's GLSL of pipeline `name`: kept if it is one being built here. */
	public static void translated(BackendRenderPipeline.CreateInfo info, Map<BackendRenderPipeline.CreateInfo.Shader, String> src) {
		if (BakeAhead.translated(info, src)) {
			return; // (BakeAhead's own translation of it: never the game's at the same time, step sees to that)
		}
		if (src != null && OURS.containsKey(info.name())) {
			SOURCES.put(info.name(), src);
			INFOS.put(info.name(), info);
			if (DUMP != null) {
				dump(info, src);
			}
		}
	}

	/** The finished program for pipeline `name`, if one was compiled here (the game then skips compiling it). Render thread. */
	public static GlProgram take(BackendRenderPipeline.CreateInfo info) {
		Program p = PROGRAMS.get(info.name());
		if (p == null || p.taken || p.task.id == 0) {
			return null;
		}
		p.taken = true;
		GlProgram program = GlProgramInvoker.orbital$create(p.task.id, info.name());
		program.setupBindGroupLayouts(info.uniforms());
		return program;
	}
}
