package dev.orbital.world;

import dev.orbital.OrbitalMod;
import java.util.concurrent.ForkJoinPool;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Util;

/**
 * The game's worker pool (Worker-Main: chunk generation among much else) held to fewer threads while a strike's force-loaded land
 * is being generated and the game visibly suffers for it, then given back.
 *
 * A strike far off force-loads hundreds of chunks as it fires (the Nuke ~1,200, the Convergence, the Tsunami, the Earthquake, the
 * Rod...), mostly land never generated, and the pool generates them all at once on every one of its threads (one fewer than the
 * machine has: 19 on a 20-thread processor), 5-13 cores busy for 1-2.5 s. Each of those seconds' frames ran 40-130 ms in the playtest
 * set-up (Sodium, Iris, Distant Horizons), the render thread waiting inside the graphics driver, and the server's ticks ran long
 * with it (java/docs/round-2026-12-01-port/spikes.md). Lowering the pool's CPU priority did nothing; fewer threads did: the same land
 * is generated over a few seconds instead of one. Nothing the strike does changes: the same chunks are loaded in the same order,
 * only less of the machine generates them at once.
 *
 * [server at scale] Until 2026-12-04 it held the pool to a third of the threads for 12 s after every strike, whatever the machine:
 * on a dedicated server (all of its players' chunk generation), and on an 8-thread laptop or Mac (2 threads, while Distant Horizons
 * and a render distance of 32 wanted generation: a tester's server ran up to 50 s behind). Now:
 * - never on a dedicated server (no frames to save, and its players' land is the pool's whole job);
 * - never under `cores - 2` threads on a small machine (`cap`: 6 on 8 threads, 2 on 4; 6 on 20, as before; a third on bigger);
 * - only while it is needed: in the HOLD_NS after a strike begins, and only while the frames (the client's, `frame`) or the server's
 *   ticks run long, or (since 2026-12-05) a single frame has spiked (`spike`) or the strikes' own land is loading while a client
 *   draws (`LOADING`); given back RELEASE_NS after they are quick again and the land is in.
 *
 * `-Dorbital.workers.cap=N` (threads; 0 leaves the pool alone), `-Dorbital.workers.capSeconds=S` (how long after the last strike
 * began it may be held, default 12), `-Dorbital.workers.adaptive=off` (held for the whole window from the strike on, as before,
 * though never on a dedicated server and never under `cap`).
 *
 * The port's own. Callers: `Strike` (`strike`, `tick`), `client/FramePace` (`frame`), `OrbitalMod` (`release` as the server stops);
 * `WorkerCapTest`, the server game test `MultiStrikeTests`.
 */
public final class WorkerCap {
	private WorkerCap() {}

	private static final int CORES = Runtime.getRuntime().availableProcessors();
	private static final int CAP = Integer.getInteger("orbital.workers.cap", cap(CORES));
	/** The threads it holds the pool to now: CAP, or what `mcctl tune workers N` set (TEST HOOK; 0: never). */
	private static volatile int capNow = CAP;
	private static final long HOLD_NS = (long) (Double.parseDouble(System.getProperty("orbital.workers.capSeconds", "12")) * 1e9);
	private static final boolean ADAPTIVE = !"off".equals(System.getProperty("orbital.workers.adaptive"));
	/** Long ticks (the server's smoothed tick time, ms) and long frames (smoothed, seconds, and against the calm before the strike). */
	private static final float TICK_SLOW_MS = 40f, FRAME_SLOW_S = 0.025f, FRAME_OVER_CALM = 1.4f;
	/** How long the game must run quick again before the pool is given back. */
	private static final long RELEASE_NS = 1_500_000_000L;
	/** `-Dorbital.workers.spikes=off`: only the smoothed frame time counts (before 2026-12-05). */
	private static final boolean SPIKES = !"off".equals(System.getProperty("orbital.workers.spikes"));

	private static ForkJoinPool pool;
	/** The pool's own parallelism while it is held (-1: not held). */
	private static int before = -1;
	/** The strike window's end (System.nanoTime), and when the game last ran long in it. */
	private static long until, lastSlow;
	private static volatile boolean armed;
	private static boolean broken;
	/** The client's frames, smoothed, and as they were while no strike was being generated (seconds; the render thread writes). */
	private static volatile float frame = 1f / 60f, calm = 1f / 60f;
	private static volatile long lastFrameNs;
	/** How long the pool was held in all, and how many times (for the log and the tests). */
	private static long heldNs, heldSince;
	private static int holds;

	/**
	 * The threads the pool is held to: a third of the machine's on a big one, but never under `cores - 2` on a small one (nor over
	 * 6 there: on 20 threads it is 6, as before 2026-12-04), and at least 1.
	 */
	static int cap(int cores) {
		return Math.max(1, Math.max(cores / 3, Math.min(cores - 2, 6)));
	}

	/** A frame drawn (the client's frame hook, render thread), `seconds` long. */
	public static void frame(float seconds) {
		float s = Math.max(0f, Math.min(0.2f, seconds));
		frame += (s - frame) * 0.15f;
		if (!armed) {
			calm += (s - calm) * 0.05f;
		} else if (spike(s, calm)) {
			lastSpikeNs = System.nanoTime();
		}
		lastFrameNs = System.nanoTime();
	}

	/**
	 * One frame long enough to see (over FRAME_SLOW_S and SPIKE_OVER_CALM times the calm): the pool's first burst of generation (the
	 * Fold's land, at its clock 1.2-2 s, in its droplet's fall) made single frames of 30-58 ms between frames at the 120 cap, which the
	 * smoothed frame time never took for slow, so the pool was held only 4 s later, once the warp made every frame long
	 * (docs/round-2026-12-05-fold2/drop.md). A spike in the strike's window counts as slow for SPIKE_NS.
	 */
	static boolean spike(float frameS, float calmS) {
		return frameS > FRAME_SLOW_S && frameS > calmS * SPIKE_OVER_CALM;
	}

	/**
	 * While a client draws, the pool is also held from the moment the strikes' own land is loading (LOADING_MIN chunks or more whose
	 * tickets are made and which have not loaded: StrikeLand.loadTick tells it), before a frame goes long: the Fold's burst of generation
	 * made frames of 80-94 ms in the one or two frames before the spike held it. `-Dorbital.workers.loading=off`: not.
	 */
	private static final boolean LOADING = !"off".equals(System.getProperty("orbital.workers.loading"));
	private static final int LOADING_MIN = 32;
	private static volatile int landLoading;

	/** The strikes' chunks whose tickets are made and which have not loaded yet (StrikeLand.loadTick, each tick before `tick`). */
	public static void landLoading(int chunks) {
		landLoading = chunks;
	}
	private static final float SPIKE_OVER_CALM = 2.0f;
	private static final long SPIKE_NS = 500_000_000L;
	private static volatile long lastSpikeNs = Long.MIN_VALUE / 2;

	/** A strike has begun (server thread): the pool may be held for HOLD_NS from now, while the game runs long. */
	public static synchronized void strike(MinecraftServer server) {
		if (capNow <= 0 || broken) {
			return;
		}
		if (server != null && server.isDedicatedServer()) {
			return;
		}
		try {
			if (pool == null) {
				if (!(Util.backgroundExecutor().service() instanceof ForkJoinPool p)) {
					broken = true;
					return;
				}
				pool = p;
			}
			until = System.nanoTime() + HOLD_NS;
			armed = true;
			if (!ADAPTIVE) {
				hold();
			}
		} catch (Throwable t) {
			broken = true;
			OrbitalMod.LOGGER.warn("orbital: the worker pool could not be held for a strike ({}): it is left as it is", t.toString());
		}
	}

	/** Whether the game runs long now: the server's ticks, or (while a client draws) its frames against their calm. */
	static boolean slow(float tickMs, float frameS, float calmS, boolean frames) {
		return tickMs > TICK_SLOW_MS || (frames && frameS > FRAME_SLOW_S && frameS > calmS * FRAME_OVER_CALM);
	}

	/** Each server tick: the pool held while the strike's window is open and the game runs long, given back once it is quick again. */
	public static void tick() {
		if (!armed) {
			return;
		}
		long now = System.nanoTime();
		if (now > until) {
			armed = false;
			release();
			return;
		}
		if (!ADAPTIVE) {
			return;
		}
		boolean frames = now - lastFrameNs < 1_000_000_000L;
		if (slow(TickLoad.serverMs(), frame, calm, frames) || (frames && SPIKES && now - lastSpikeNs < SPIKE_NS)
				|| (frames && LOADING && landLoading >= LOADING_MIN)) {
			lastSlow = now;
			if (before < 0) {
				synchronized (WorkerCap.class) {
					hold();
				}
			}
		} else if (before >= 0 && now - lastSlow > RELEASE_NS) {
			release();
		}
	}

	private static void hold() {
		if (before >= 0 || pool == null || broken) {
			return;
		}
		try {
			int own = pool.getParallelism();
			if (own <= capNow) {
				return;
			}
			before = own;
			pool.setParallelism(capNow);
			holds++;
			heldSince = System.nanoTime();
			dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: the worker pool held to {} threads of {} while a strike's land is generated (server tick {} ms, frame {} ms; -Dorbital.workers.cap=0 leaves it)",
					capNow, own, String.format(java.util.Locale.ROOT, "%.0f", TickLoad.serverMs()), String.format(java.util.Locale.ROOT, "%.0f", frame * 1000));
		} catch (Throwable t) {
			broken = true;
		}
	}

	/** Gives the pool its own parallelism back (also as the server stops). */
	public static synchronized void release() {
		if (before < 0 || pool == null) {
			return;
		}
		try {
			pool.setParallelism(before);
		} catch (Throwable t) {
			broken = true;
		}
		long ns = System.nanoTime() - heldSince;
		heldNs += ns;
		before = -1;
		dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: the worker pool given back after {} ms held (landLoading {}, server tick {} ms)", ns / 1_000_000, landLoading,
				String.format(java.util.Locale.ROOT, "%.0f", TickLoad.serverMs()));
	}

	/** Whether the pool is held now, how many times it was and for how long in all (ms): for the tests. */
	public static boolean held() {
		return before >= 0;
	}

	public static int holds() {
		return holds;
	}

	public static long heldMs() {
		return (heldNs + (before >= 0 ? System.nanoTime() - heldSince : 0)) / 1_000_000;
	}

	/** The threads it holds the pool to (0: never). */
	public static int capThreads() {
		return capNow;
	}

	/** TEST HOOK (`mcctl tune workers N`): the pool is given back and held to N threads from now on (0: never, -1: as the switches say). */
	public static synchronized void tune(int n) {
		release();
		capNow = n < 0 ? CAP : n;
	}

	/** The strikes' chunks loading now (StrikeLand.loadTick's last count): for `mcctl chunks`. */
	public static int landLoadingNow() {
		return landLoading;
	}

	/** The game's worker pool as it is now (parallelism, threads active and running, tasks queued) and whether this holds it: for `mcctl chunks`. */
	public static String describePool() {
		try {
			if (Util.backgroundExecutor().service() instanceof ForkJoinPool p) {
				return String.format(java.util.Locale.ROOT, "pool par %d/%d act %d run %d queued %d sub %d held %s holds %d", p.getParallelism(), CORES,
						p.getActiveThreadCount(), p.getRunningThreadCount(), p.getQueuedTaskCount(), p.getQueuedSubmissionCount(), held(), holds);
			}
		} catch (Throwable t) {
			return "pool ?";
		}
		return "pool ?";
	}
}
