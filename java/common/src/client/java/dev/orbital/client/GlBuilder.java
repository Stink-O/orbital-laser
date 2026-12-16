package dev.orbital.client;

import dev.orbital.OrbitalMod;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.DataOutputStream;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The game's side of the shader builder (ShaderProc, a process of its own: its comment says why): starts it when a program is
 * first to be built, hands it one program at a time, and says when its binary is written. One process a slot, {@link #SLOTS}
 * at most, each with a thread here that talks to it; a process that has nothing to do for two minutes ends, and another is
 * started when next needed (under a second).
 *
 * Nothing here may stop the game: a builder that does not start, is another driver's (a laptop's second graphics card), dies
 * or says nothing leaves GlPrograms building in the game's own context as before, and after two such failures the builder is
 * left off until the game restarts. `-Dorbital.warmup.builder=off` leaves it off from the start.
 */
final class GlBuilder {
	private GlBuilder() {}

	static final boolean OFF = "off".equals(System.getProperty("orbital.warmup.builder"));
	/** The most builder processes at once (ShaderWarmup hands over no more programs than this at a time). */
	static final int SLOTS = 2;

	/** What became of one program. */
	record Result(Kind kind, long linkMs, String log) {}

	enum Kind {
		/** Its binary is in the file asked for. */
		OK,
		/** The driver did not compile or link it: `log` has its words. */
		FAILED,
		/** No binary came of it (the driver hands none out, the builder died or is off): to be built in the game's context. */
		NONE
	}

	private static final Slot[] ALL = new Slot[SLOTS];
	private static final AtomicInteger IDS = new AtomicInteger();
	private static volatile boolean disabled = OFF;
	private static final AtomicInteger FAILURES = new AtomicInteger();
	private static volatile String driver;
	private static volatile Path work;
	private static volatile int compilerThreads = 1;
	private static boolean hooked;
	/**
	 * Whether the builder writes version 2 program files (safe/ProgramFile: length, CRC and driver checked before the game loads
	 * one). Off until the game's reader checks them (GlPrograms calls {@link #writeChecked}): a reader that knows only version 1
	 * would refuse every version 2 file and build each program on the render thread instead.
	 */
	private static volatile boolean checked;

	/**
	 * The prime: after a program is built, its binary is loaded by the primer (a builder process that compiles nothing, `Primer`), as
	 * the game will load it, and drawn once into 1x1 pictures with the formats and draw state its pipeline draws with in the game
	 * (`Prime.spec`), as StrikeShader's prime does there. NVIDIA's driver finishes a program taken from a binary at its first draw
	 * (seconds for a big pass: the 11 s frame of the World Eater's first pick, baked, docs/round-2026-12-04-audit/firstuse.md) and
	 * keeps the finished program in its disk cache, which every process of the user's shares: done there, the game's first draw of
	 * the same bytes finds it. A primer that dies or hangs turns it off for the session (the binary is used all the same).
	 *
	 * <p>OFF by default (`-Dorbital.builder.prime=on` turns it on): measured 2026-12-04 on an RTX 4070 SUPER, driver 620.70, the
	 * primer does the work (the World Eater's half stage 9 s, its other side 5-7 s, the Sky Breaks' join 5-6 s) and the driver writes
	 * it to its disk cache, but the game's own first draw does it all again (its frame 10.7-11.5 s and 4.3-5.0 s, as without): some
	 * part of the driver's key still differs from the game's, after matching the targets, formats, cull, masks, blend, the bindings'
	 * numbering, the draw call, clip control, seamless cube maps, point size and GL debug output. On, it only adds the primer's time
	 * to a cold pick's LOADING (crash.md, "The prime").
	 *
	 * <p>Why (found 2026-12-08, java/docs/rc-fix-2026-12-08/client/REPORT.md): NVIDIA's driver reads its disk cache once, as a process
	 * opens it. What another process writes there afterwards is found by every process started later, never by one already running:
	 * the game's own first draw could not find the primer's work (the draw state is not in the key: a harness process finds another's
	 * whatever was varied). So a prime in another process could only help the game's NEXT start. BakeAhead can do that
	 * ({@link #primeAhead}, `-Dorbital.bake.prime=on`), but measured it did not: the next start found its own earlier draws (Sky Breaks
	 * 129 ms, Downfall 285 ms) and none of the primer's (World Eater, Supervolcano, Unloading, Six Stars as cold), so some part of the
	 * key still differs between the game's process and the primer's. OFF by default until that is found (rc-fix 2026-12-08, client).
	 */
	static final boolean PRIME = "on".equals(System.getProperty("orbital.builder.prime"));
	/** Whether BakeAhead has each program it bakes primed in the primer for the next start (`-Dorbital.bake.prime=on`; off by default: above). */
	static final boolean BAKE_PRIME = "on".equals(System.getProperty("orbital.bake.prime"));
	private static volatile boolean primeOff;
	/** The primer's own thread for BakeAhead's primes (one at a time: Primer.prime is one program at a time anyway). */
	private static final java.util.concurrent.ExecutorService PRIMING = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Orbital shader primer");
		t.setDaemon(true);
		return t;
	});

	/**
	 * BakeAhead: the program file `file` (pipeline `name`'s, on disk) loaded and drawn once in the primer, a process of its own that then
	 * ends, so that the driver's disk cache holds it finished for the game's next start (see above). True once that is done. Never fails
	 * exceptionally; false where the primer is off or failed.
	 */
	static CompletableFuture<Boolean> primeAhead(String name, Path file) {
		if (!BAKE_PRIME || PRIME || primeOff || disabled || driver == null || work == null) {
			return CompletableFuture.completedFuture(false);
		}
		// (its pipeline's draw state where it was registered; else one RGBA8 target, which does as well: the driver's key has no draw state)
		String spec = PRIMES.getOrDefault(name, "targets=32856/15/0;cull=0;depth=0;samplers=");
		return CompletableFuture.supplyAsync(() -> Primer.prime(name, file, spec), PRIMING).exceptionally(t -> false);
	}
	/** Each pipeline's prime spec by its name (the name GlPrograms and BakeAhead build it under): registered as it is made. */
	private static final java.util.Map<String, String> PRIMES = new java.util.concurrent.ConcurrentHashMap<>();

	/** Pipeline `name` is to be drawn once in the builder after its link, with draw state `spec` (Prime.spec); null: not. */
	static void primeWith(String name, String spec) {
		if (name == null) {
			return;
		}
		if (spec == null) {
			PRIMES.remove(name);
		} else {
			PRIMES.put(name, spec);
		}
	}

	/**
	 * A pipeline's draw state as the builder's prime takes it, one line: `targets=FMT/MASK/BLEND,...;cull=0|1;depth=0|1;samplers=NAME/FMT/L|N,...`
	 * (formats as OpenGL's internal format numbers, GlConst.toGlInternalId: the builder has none of the game's classes). The
	 * samplers are the textures the game binds at the draw, by uniform name, with their formats and filters.
	 */
	static final class Prime {
		private Prime() {}

		static String spec(com.mojang.renderpearl.api.pipeline.RenderPipeline pipe, java.util.Map<String, com.mojang.renderpearl.api.GpuFormat> samplers,
				java.util.Set<String> linear) {
			try {
				StringBuilder b = new StringBuilder("targets=");
				boolean first = true;
				for (com.mojang.renderpearl.api.pipeline.ColorTargetState c : pipe.getColorTargetStates()) {
					b.append(first ? "" : ",").append(c == null ? 0 : com.mojang.renderpearl.backend.opengl.GlConst.toGlInternalId(c.format())).append('/')
							.append(c == null ? 0 : c.writeMask() & 15).append('/').append(c != null && c.blendFunction().isPresent() ? 1 : 0);
					first = false;
				}
				b.append(";cull=").append(pipe.isCull() ? 1 : 0);
				b.append(";depth=").append(pipe.getDepthStencilState() != null ? 1 : 0);
				b.append(";samplers=");
				first = true;
				// (by the names the game's GLSL gives them: `_uniform_00_NN`, NN the uniform's place in the pipeline's layouts flattened,
				// GlPipelineRecompiler and GlProgram.setupBindGroupLayouts in 26.3)
				var all = com.mojang.renderpearl.api.pipeline.BindGroupLayout.flattenUniforms(pipe.getBindGroupLayouts());
				for (int i = 0; i < all.size(); i++) {
					String n = all.get(i).name();
					com.mojang.renderpearl.api.GpuFormat f = samplers.get(n);
					if (f == null) {
						continue;
					}
					b.append(first ? "" : ",").append(String.format(java.util.Locale.ROOT, "_uniform_00_%02d", i)).append('/')
							.append(com.mojang.renderpearl.backend.opengl.GlConst.toGlInternalId(f)).append('/').append(linear.contains(n) ? 'L' : 'N');
					first = false;
				}
				return b.toString();
			} catch (Throwable t) {
				return null; // (no prime: as before)
			}
		}
	}

	/** GlPrograms reads version 2 program files (ProgramFile.parse): the builder writes them from now on. */
	static void writeChecked(boolean on) {
		checked = on;
	}

	/** Whether programs can be handed to the builder (it may still fail one: Kind.NONE). */
	static boolean usable() {
		return !disabled && driver != null;
	}

	/**
	 * Render thread, once: the game's driver (as ShaderProc.driver reads its own, to tell another card's builder), a folder for
	 * the requests and the builder's log, and the driver's compiler threads in the builder.
	 */
	static void setup(String gameDriver, Path workDir, int threads) {
		driver = gameDriver;
		work = workDir;
		compilerThreads = threads;
		try {
			// (the game's GL debug output, which GlDebug turns on by this option: the builder's context the same, for the prime)
			glDebug = net.minecraft.client.Minecraft.getInstance().options.glDebugVerbosity;
		} catch (Throwable t) {
			glDebug = 0;
		}
	}

	private static volatile int glDebug;

	/**
	 * Has the builder build a program and write its binary to `out`. Any thread. The future is never completed exceptionally.
	 */
	static CompletableFuture<Result> build(String name, String vertex, String fragment, String[] attribs, Path out) {
		CompletableFuture<Result> done = new CompletableFuture<>();
		if (!usable()) {
			done.complete(new Result(Kind.NONE, 0L, null));
			return done;
		}
		if (SafeMode.inGame(name)) {
			// (its pass is played safe after the last session ended while the game drew or loaded it: built in the game, SafeMode)
			dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: shader {}: played safe, built in the game", name);
			done.complete(new Result(Kind.NONE, 0L, null));
			return done;
		}
		Job job = new Job(name, vertex, fragment, attribs == null ? new String[0] : attribs, out, done);
		synchronized (ALL) {
			if (!hooked) {
				hooked = true;
				Runtime.getRuntime().addShutdownHook(new Thread(GlBuilder::stopAll, "Orbital shader builder shutdown"));
			}
			Slot pick = null;
			for (int i = 0; i < SLOTS; i++) {
				if (ALL[i] == null) {
					ALL[i] = new Slot(i);
				}
				if (ALL[i].waiting.get() == 0) {
					pick = ALL[i];
					break;
				}
			}
			if (pick == null) {
				pick = ALL[0];
			}
			pick.waiting.incrementAndGet();
			pick.jobs.add(job);
		}
		return done;
	}

	/** A program has been with the builder too long (GlPrograms' limit): its process is ended, and the program comes back Kind.NONE. */
	static void giveUp(CompletableFuture<Result> job) {
		end(job, "ended by the game: one program took too long", false);
	}

	/**
	 * A bake gives way to a program the game needs now (BakeAhead.giveWay, BakeAhead.clear): its process is ended and the bake comes
	 * back Kind.NONE, to be baked again later. Not a failure of the builder: it is not counted towards leaving the builder off (until
	 * 2026-12-12 two such ends with no build finished between turned the builder off for the session, so every later program was
	 * compiled in the game, a freeze each), and nothing is built in the game for it.
	 */
	static void giveWay(CompletableFuture<Result> job) {
		end(job, "ended by the game: a program baked ahead gave way to one the game needs now", true);
	}

	private static void end(CompletableFuture<Result> job, String why, boolean gaveWay) {
		synchronized (ALL) {
			for (Slot s : ALL) {
				if (s != null && s.current == job) {
					Process p = s.process;
					if (p != null) {
						s.ending = why;
						s.gaveWay = gaveWay;
						p.destroyForcibly();
					}
				}
			}
		}
	}

	private static void stopAll() {
		Primer.stop();
		for (Slot s : ALL) {
			Process p = s == null ? null : s.process;
			if (p != null) {
				s.ending = "the game is closing";
				p.destroyForcibly();
			}
		}
	}

	private record Job(String name, String vertex, String fragment, String[] attribs, Path out, CompletableFuture<Result> done) {}

	/**
	 * The primer: one more builder process (ShaderProc, its log `builder-prime.log`) that never compiles anything, only takes a
	 * program file just built, loads it as the game will (glProgramBinary) and draws it once with the game's draw state (PRIME). The
	 * NVIDIA driver finishes a program taken from a binary at its first draw in a process, seconds for a big pass, and keeps the
	 * finished program in its disk cache: done here, off the game's render thread, the first draw of the same bytes is quick in every
	 * game started after it (not in the game running now: the driver reads its disk cache once, as a process opens it). It must be a process that did not compile the program (one that did has it finished already and does nothing), and
	 * one that ends normally (the driver writes its disk cache then): a primer is started for each program and ends after it
	 * (about a second). One program at a time; one that takes over {@link #LIMIT_MS} is ended; one that dies turns priming off for
	 * the session. The program's binary stands whatever becomes of its prime.
	 */
	private static final class Primer {
		private Primer() {}

		static final long LIMIT_MS = 120_000L;
		private static Process process;
		private static BufferedReader from;
		private static BufferedWriter to;
		private static int starts;

		static synchronized boolean prime(String name, Path file, String spec) {
			if (primeOff || disabled) {
				return false;
			}
			long t0 = System.nanoTime();
			Path request = null;
			java.util.concurrent.atomic.AtomicBoolean answered = new java.util.concurrent.atomic.AtomicBoolean();
			try {
				if (process == null || !process.isAlive()) {
					String why = start();
					if (why != null) {
						primeOff = true;
						OrbitalMod.LOGGER.info("orbital: the shader primer did not start ({}): programs are finished at their first draw in the game", why);
						return false;
					}
				}
				int id = IDS.incrementAndGet();
				request = work.resolve("prime-" + ProcessHandle.current().pid() + "-" + id + ".bin");
				try (DataOutputStream out = new DataOutputStream(Files.newOutputStream(request))) {
					out.writeUTF(file.toAbsolutePath().toString());
					out.writeUTF(name);
					out.writeUTF(spec);
				}
				Process p = process;
				// (one that hangs is ended, which ends the read below)
				CompletableFuture.runAsync(() -> {
				}, CompletableFuture.delayedExecutor(LIMIT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)).thenRun(() -> {
					if (p.isAlive() && !answered.get()) {
						p.destroyForcibly();
					}
				});
				to.write("PRIME " + id + " " + request.toAbsolutePath() + "\n");
				to.flush();
				String want = "ORB1 done " + id + " ", line;
				while ((line = from.readLine()) != null) {
					if (line.startsWith(want)) {
						// ORB1 done ID TOTALMS (ok PRIMEMS WORDS | skipped WORDS)
						String[] w = line.substring(want.length()).split(" ", 3);
						// (it ends now, and the driver writes what it finished to its disk cache as it does: waited for, so the game's first
						// draw comes after it)
						boolean ended = p.waitFor(15, java.util.concurrent.TimeUnit.SECONDS);
						process = null;
						dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: shader {}: drawn once in the shader primer ({} ms{}): {}", name,
								(System.nanoTime() - t0) / 1_000_000L, ended ? "" : "; it had not ended 15 s after", w.length > 2 ? w[1] + " " + w[2] : line);
						return ended && w.length > 1 && w[1].equals("ok");
					}
				}
				primeOff = true;
				process = null;
				OrbitalMod.LOGGER.warn("orbital: the shader primer ended while drawing {} (see {}): programs are finished at their first draw in the game from now on",
						name, work.resolve("builder-prime.log"));
				SafeMode.event("the shader primer died priming " + name + ": priming off");
				return false;
			} catch (Throwable t) {
				primeOff = true;
				OrbitalMod.LOGGER.info("orbital: the shader primer failed ({}): programs are finished at their first draw in the game", t.toString());
				return false;
			} finally {
				answered.set(true);
				if (request != null) {
					try {
						Files.deleteIfExists(request);
					} catch (Exception ignored) {
						// (tidied with the requests)
					}
				}
			}
		}

		/** Starts the primer and waits for it to say it is ready (its driver the game's). Null, or why not. */
		private static String start() throws Exception {
			Files.createDirectories(work);
			List<String> cmd = command();
			cmd.add("prime"); // (one program, then it ends normally: ShaderProc.run's `primer`)
			ProcessBuilder pb = new ProcessBuilder(cmd);
			Path log = work.resolve("builder-prime.log");
			if (Files.isRegularFile(log) && Files.size(log) > (1L << 20)) {
				Files.move(log, work.resolve("builder-prime.old.log"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			}
			pb.redirectError(ProcessBuilder.Redirect.appendTo(log.toFile()));
			Process p = pb.start();
			starts++;
			from = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8));
			to = new BufferedWriter(new OutputStreamWriter(p.getOutputStream(), StandardCharsets.UTF_8));
			process = p;
			CompletableFuture.runAsync(() -> {
			}, CompletableFuture.delayedExecutor(30, java.util.concurrent.TimeUnit.SECONDS)).thenRun(() -> {
				if (p.isAlive() && !primerReady) {
					p.destroyForcibly();
				}
			});
			primerReady = false;
			String line;
			while ((line = from.readLine()) != null) {
				if (line.startsWith("ORB1 dead")) {
					return line.substring(9).trim();
				}
				if (line.startsWith("ORB1 ready ")) {
					primerReady = true;
					String[] w = line.substring(11).split(" ", 2);
					if (!(w.length > 1 ? w[1] : "").equals(driver)) {
						p.destroyForcibly();
						return "another graphics driver";
					}
					return null;
				}
			}
			return "it ended as it started: see " + log;
		}

		private static volatile boolean primerReady;

		static void stop() {
			Process p = process;
			if (p != null) {
				p.destroyForcibly();
			}
		}
	}

	/** One builder process and the thread that talks to it. */
	private static final class Slot implements Runnable {
		final int index;
		final LinkedBlockingQueue<Job> jobs = new LinkedBlockingQueue<>();
		final AtomicInteger waiting = new AtomicInteger();
		volatile Process process;
		volatile CompletableFuture<Result> current;
		BufferedReader from;
		BufferedWriter to;

		Slot(int index) {
			this.index = index;
			Thread t = new Thread(this, "Orbital shader builder " + (index + 1));
			t.setDaemon(true);
			t.start();
		}

		@Override
		public void run() {
			while (true) {
				Job job;
				try {
					job = jobs.take();
				} catch (InterruptedException e) {
					return;
				}
				Result r;
				// (the machine's memory first: a compile of gigabytes into a nearly full machine can end the game, SafeMode, safe/Room)
				long claimed = roomFor(job);
				current = job.done;
				SafeMode.enter("builder", job.name);
				try {
					r = serve(job);
				} catch (Throwable t) {
					r = lost("shader " + job.name + ": the builder failed (" + t + ")");
				} finally {
					SafeMode.leave();
					SafeMode.done(claimed);
				}
				current = null;
				waiting.decrementAndGet();
				job.done.complete(r);
			}
		}

		/** Waits until the machine has the memory to compile `job` (SafeMode.claim): the bytes claimed, handed back once it is built. */
		private long roomFor(Job job) {
			long bytes = (long) job.vertex.length() + job.fragment.length();
			long claimed;
			while ((claimed = SafeMode.claim(job.name, bytes)) < 0L && !disabled) {
				try {
					Thread.sleep(1000L);
				} catch (InterruptedException e) {
					return 0L;
				}
			}
			return Math.max(claimed, 0L);
		}

		private Result serve(Job job) throws Exception {
			if (disabled) {
				return new Result(Kind.NONE, 0L, null);
			}
			if (process == null || !process.isAlive()) {
				String why = start();
				if (why != null) {
					return lost("the shader builder did not start (" + why + ")");
				}
			}
			int id = IDS.incrementAndGet();
			boolean v2 = checked;
			String prime = PRIME && !primeOff ? PRIMES.get(job.name) : null;
			long t0 = System.currentTimeMillis();
			Path request = work.resolve("request-" + ProcessHandle.current().pid() + "-" + id + ".bin");
			try (DataOutputStream out = new DataOutputStream(Files.newOutputStream(request))) {
				out.writeUTF(job.out.toAbsolutePath().toString());
				byte[] v = job.vertex.getBytes(StandardCharsets.UTF_8), f = job.fragment.getBytes(StandardCharsets.UTF_8);
				out.writeInt(v.length);
				out.write(v);
				out.writeInt(f.length);
				out.write(f);
				out.writeInt(job.attribs.length);
				for (String a : job.attribs) {
					out.writeUTF(a);
				}
				// (BUILD3: its name, for the builder's log; whether the binary goes in a checked file, ProgramFile; its prime, "" none)
				out.writeUTF(job.name);
				out.writeBoolean(v2);
				out.writeUTF(""); // (no prime in the process that compiled it: the primer does it, below)
			}
			try {
				to.write("BUILD3 " + id + " " + request.toAbsolutePath() + "\n");
				to.flush();
				String want = "ORB1 done " + id + " ";
				String line;
				while ((line = from.readLine()) != null) {
					if (line.startsWith("ORB1 dead")) {
						break;
					}
					if (!line.startsWith(want)) {
						continue;
					}
					// ORB1 done ID TOTALMS (ok LINKMS [PRIMEMS] | fail | nobinary | error WORDS)
					String[] w = line.substring(want.length()).split(" ", 3);
					FAILURES.set(0);
					switch (w.length > 1 ? w[1] : "") {
						case "ok": {
							String[] ms = w.length > 2 ? w[2].trim().split(" ") : new String[0];
							if (prime != null) {
								// (its binary loaded and drawn once in the primer, a process that did not compile it, as the game will: Primer)
								Primer.prime(job.name, job.out, prime);
							}
							return new Result(Kind.OK, ms.length > 0 ? Long.parseLong(ms[0]) : 0L, null);
						}
						case "fail": {
							Path err = Path.of(job.out.toAbsolutePath() + ".err");
							String log = Files.isRegularFile(err) ? Files.readString(err) : "the driver gave no message";
							Files.deleteIfExists(err);
							return new Result(Kind.FAILED, 0L, log);
						}
						default:
							if ("error".equals(w.length > 1 ? w[1] : "")) {
								OrbitalMod.LOGGER.info("orbital: shader {}: the builder could not build it ({}): built in the game instead", job.name, w.length > 2 ? w[2] : "");
							}
							return new Result(Kind.NONE, 0L, null);
					}
				}
				if (gaveWay) {
					// (ended for the game's own program: BakeAhead bakes it again later; the builder is started again for the next)
					gaveWay = false;
					closeQuietly();
					OrbitalMod.LOGGER.info("orbital: the shader builder left {} for a program the game needs now (baked again later)", job.name);
					return new Result(Kind.NONE, 0L, null);
				}
				Result r = lost("the shader builder ended while building " + job.name);
				if (prime != null && Files.isRegularFile(job.out) && Files.getLastModifiedTime(job.out).toMillis() >= t0 - 2000L) {
					// (it died after writing the binary, in the prime's draw: the binary stands, and no builder primes again this session)
					primeOff = true;
					OrbitalMod.LOGGER.warn("orbital: the shader builder died drawing {} once after building it: its program is used, and the builder draws nothing from now on", job.name);
					SafeMode.event("the builder died priming " + job.name + ": priming off");
					return new Result(Kind.OK, 0L, null);
				}
				return r;
			} finally {
				Files.deleteIfExists(request);
			}
		}

		/** A builder that is not there: said, counted, and after two in a row left off for good. */
		private Result lost(String what) {
			Process p = process;
			if (p != null) {
				// (one that died on its own, whose end closed its output, is left so: its exit is said as a death above, not as ours)
				boolean dead = false;
				try {
					dead = p.waitFor(300, java.util.concurrent.TimeUnit.MILLISECONDS);
				} catch (InterruptedException ignored) {
					// (taken as alive)
				}
				if (!dead) {
					ending = "ended by the game: " + what;
					p.destroyForcibly();
				}
			}
			process = null;
			if (FAILURES.incrementAndGet() >= 2 && !disabled) {
				disabled = true;
				OrbitalMod.LOGGER.warn("orbital: {}: the shader builder is left off until the game restarts; shaders are built in the game (a pause each, the first time)", what);
			} else {
				OrbitalMod.LOGGER.info("orbital: {}: this one is built in the game", what);
			}
			return new Result(Kind.NONE, 0L, null);
		}

		/** Starts the process and waits for it to say it is ready. Null, or why not. */
		private String start() throws Exception {
			Files.createDirectories(work);
			List<String> cmd = command();
			ProcessBuilder pb = new ProcessBuilder(cmd);
			pb.redirectErrorStream(false);
			// (appended from start to start, so the log of a builder that died is still there after the next starts; rotated past 1 MB)
			Path log = work.resolve("builder-" + (index + 1) + ".log");
			try {
				if (Files.isRegularFile(log) && Files.size(log) > (1L << 20)) {
					Files.move(log, work.resolve("builder-" + (index + 1) + ".old.log"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
				}
			} catch (Exception ignored) {
				// (appended to as it is)
			}
			pb.redirectError(ProcessBuilder.Redirect.appendTo(log.toFile()));
			long t0 = System.nanoTime();
			Process p = pb.start();
			process = p;
			ending = null;
			gaveWay = false;
			int nth = ++starts;
			if (nth > 1) {
				OrbitalMod.LOGGER.info("orbital: starting shader builder {} again (start {})", index + 1, nth);
			}
			// (its end, whenever it comes, with its exit code: a crash of the driver's compiler shows here, its own words in builder-N.log)
			p.onExit().thenAccept(x -> {
				String why = ending;
				int code = x.exitValue();
				if (why == null && code != 0) {
					// (it died on its own: the driver's compiler crashed, or the system ended it; its last words are in its log)
					OrbitalMod.LOGGER.warn("orbital: shader builder {} died (exit code {}){}; see {}", index + 1, code,
							current != null ? " while compiling" : "", log);
					SafeMode.event("shader builder " + (index + 1) + " died, exit code " + code);
				} else {
					OrbitalMod.LOGGER.info("orbital: shader builder {} ended (exit code {}{})", index + 1, code, why != null ? "; " + why : "; idle");
				}
			});
			from = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8));
			to = new BufferedWriter(new OutputStreamWriter(p.getOutputStream(), StandardCharsets.UTF_8));
			// (one that hangs as it starts is ended, which ends the read below)
			Thread guard = new Thread(() -> {
				try {
					Thread.sleep(30_000L);
					if (process == p && from != null && !ready) {
						p.destroyForcibly();
					}
				} catch (InterruptedException ignored) {
					// (ready)
				}
			}, "Orbital shader builder start");
			guard.setDaemon(true);
			ready = false;
			guard.start();
			String line;
			try {
				while ((line = from.readLine()) != null) {
					if (line.startsWith("ORB1 dead")) {
						return line.substring(9).trim();
					}
					if (!line.startsWith("ORB1 ready ")) {
						continue;
					}
					ready = true;
					String[] w = line.substring(11).split(" ", 2);
					String theirs = w.length > 1 ? w[1] : "";
					if (!"binaries".equals(w[0])) {
						disabled = true;
						return "its driver hands out no program binaries";
					}
					if (!theirs.equals(driver)) {
						// (a second graphics card: its programs are of no use to the game's)
						disabled = true;
						OrbitalMod.LOGGER.info("orbital: the shader builder got another graphics driver ({}) than the game's ({})", theirs, driver);
						return "another graphics driver";
					}
					OrbitalMod.LOGGER.info("orbital: the shader builder is up ({} ms): shaders are compiled and linked in a process of their own", (System.nanoTime() - t0) / 1_000_000L);
					return null;
				}
				return "it ended as it started: see " + work.resolve("builder-" + (index + 1) + ".log");
			} finally {
				ready = true;
				guard.interrupt();
			}
		}

		private volatile boolean ready;
		/** Why the game ended this slot's process, if it did (null: it ended by itself). */
		volatile String ending;
		/** The game ended it for a bake that gave way (giveWay): not a failure. */
		volatile boolean gaveWay;

		/** The process the game ended (giveWay): waited for briefly, then forgotten, so the next job starts a new one. */
		private void closeQuietly() {
			Process p = process;
			if (p != null) {
				try {
					p.waitFor(300, java.util.concurrent.TimeUnit.MILLISECONDS);
				} catch (InterruptedException ignored) {
					// (forgotten all the same)
				}
				if (p.isAlive()) {
					p.destroyForcibly();
				}
			}
			process = null;
		}
		private int starts;
	}

	/**
	 * The command that starts the builder: this Java, a small heap, and on its path only LWJGL (found on the game's own path, and
	 * by where the game's LWJGL classes came from) and this mod.
	 */
	private static List<String> command() {
		boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
		Path exe = Path.of(System.getProperty("java.home"), "bin", windows ? "javaw.exe" : "java");
		Set<String> path = new LinkedHashSet<>();
		for (Path p : dev.orbital.platform.Services.PLATFORM.modPaths()) {
			path.add(p.toAbsolutePath().toString());
		}
		for (String e : System.getProperty("java.class.path", "").split(File.pathSeparator)) {
			if (!e.isEmpty() && new File(e).getName().toLowerCase(Locale.ROOT).contains("lwjgl")) {
				path.add(new File(e).getAbsolutePath());
			}
		}
		for (Class<?> c : new Class<?>[] {org.lwjgl.Version.class, org.lwjgl.opengl.GL.class, org.lwjgl.sdl.SDLVideo.class}) {
			try {
				java.security.CodeSource src = c.getProtectionDomain().getCodeSource();
				if (src != null && src.getLocation() != null) {
					path.add(Path.of(src.getLocation().toURI()).toAbsolutePath().toString());
				}
			} catch (Exception ignored) {
				// (found on the path above, or the builder says what it lacks)
			}
		}
		List<String> cmd = new ArrayList<>();
		cmd.add(exe.toString());
		cmd.add("-Xmx192m");
		cmd.add("-Xss2m");
		if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac")) {
			cmd.add("-XstartOnFirstThread"); // (macOS gives windows and GL contexts only to the first thread, as the game's launcher knows)
		}
		cmd.add("-XX:+UseSerialGC");
		cmd.add("-XX:TieredStopAtLevel=1");
		cmd.add("-Djava.awt.headless=true");
		cmd.add("--enable-native-access=ALL-UNNAMED"); // (LWJGL's native calls, without Java's "restricted method" warnings in its log)
		for (String k : System.getProperties().stringPropertyNames()) {
			if (k.startsWith("org.lwjgl.") || k.equals("java.library.path")) {
				cmd.add("-D" + k + "=" + System.getProperty(k));
			}
		}
		cmd.add("-Dorbital.builder.gldebug=" + glDebug);
		cmd.add("-cp");
		cmd.add(String.join(File.pathSeparator, path));
		cmd.add(ShaderProc.class.getName());
		cmd.add(Integer.toString(compilerThreads));
		return cmd;
	}
}
