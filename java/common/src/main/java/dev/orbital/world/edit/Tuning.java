package dev.orbital.world.edit;

/**
 * The block-edit engine's switches and caps. Each comes from a system property (so a run can compare ways with
 * `-Dorbital.edit.light=legacy`) and the defaults are what ships. Read once, at class load.
 *
 * Read by the engine's classes only. `orbital.edit.columns` and `columnsCheck` are in AGENTS.md; the rest are for measuring
 * (docs/round-2026-11-23-cleanup/perf.md), passed to the server game test as `-Porbital.edit.NAME=...` (fabric/build.gradle).
 */
public final class Tuning {
	private Tuning() {}

	/** The old light way: a `checkBlock` on the skin of every changed region, both ways, and no `propagateLightSources`. */
	public static volatile boolean legacyLight = "legacy".equals(System.getProperty("orbital.edit.light"));
	/** A block opened under the open sky at a chunk's edge needs no check either (`propagateLightSources` reads the neighbours' sky sources too). */
	public static volatile boolean openEdges = !"off".equals(System.getProperty("orbital.edit.openEdges"));
	/** Rebuild a chunk's heightmaps once at the end when many blocks changed (false: update them per block, as before). */
	public static volatile boolean primeHeightmaps = !"block".equals(System.getProperty("orbital.edit.heightmaps"));
	/**
	 * A finished chunk's heightmaps and sky-light sources worked out again for the columns its edit changed only, and its light
	 * checks queued as one task (ColumnFix); `-Dorbital.edit.columns=off`: the whole chunk, and a task a check, as before.
	 */
	public static volatile boolean columns = !"off".equals(System.getProperty("orbital.edit.columns"));
	/**
	 * TEST HOOK: after each chunk ColumnFix worked out, every column of the chunk is worked out again the whole-chunk way (each
	 * heightmap from the top down, a fresh ChunkSkyLightSources filled from the chunk) and compared; the differences are counted in
	 * the engine's log line (`-Dorbital.edit.columnsCheck=true`).
	 */
	public static volatile boolean columnsCheck = Boolean.getBoolean("orbital.edit.columnsCheck");
	/** Changed blocks in a chunk past which its heightmaps are rebuilt whole instead of kept per block. */
	public static volatile int primeOver = Integer.getInteger("orbital.edit.primeOver", 96);
	/**
	 * A finished chunk's light sources queued as one task that first tells the engine every section's emptiness as it is when the task
	 * runs (`ColumnFix.propagate`); `-Dorbital.edit.propagate=vanilla`: the game's own `propagateLightSources`, as before 2026-12-11 (a test
	 * hook: the light thread's crash, docs/light-crash.md).
	 */
	public static volatile boolean propagateSynced = !"vanilla".equals(System.getProperty("orbital.edit.propagate"));
	/** Most chunks in flight (queued for light, or lit and waiting to be sent) before more are let into the light engine. */
	public static volatile int maxInFlight = Integer.getInteger("orbital.edit.inflight", 96);
	/** Most chunk packets built in a tick while the game keeps up, and while it falls behind. */
	public static volatile int sendsPerTick = Integer.getInteger("orbital.edit.sends", 8);
	/**
	 * The same while the edits are hidden with a wide budget (the Orrery's hold: the player is shown the old land over them, and the swap's
	 * 340 chunks have to be sent in the 2.5 s it is hidden for: `BlockEdits.hiddenWide`).
	 */
	public static volatile int hiddenInFlight = Integer.getInteger("orbital.edit.hiddenInflight", 512);
	/** Ticks a chunk is lit without another edit's ask before it is sent, while the edits are hidden with a wide budget (`Resend.send`). */
	public static volatile int hiddenSettle = Integer.getInteger("orbital.edit.hiddenSettle", 6);
	public static volatile int hiddenSends = Integer.getInteger("orbital.edit.hiddenSends", 10);
	public static volatile int sendsPerTickSlow = Integer.getInteger("orbital.edit.sendsSlow", 3);
	/** Chunks within this many (Chebyshev) of a seed chunk go out in the same tick as it. */
	public static volatile int cluster = Integer.getInteger("orbital.edit.cluster", 2);
	/** Chunks this near a player (chunks) go out apart from the rest, last. */
	public static volatile int nearChunks = Integer.getInteger("orbital.edit.near", 2);
	/** How long (ticks) a near chunk may wait behind the others before it goes out alone. */
	public static volatile int nearWait = Integer.getInteger("orbital.edit.nearWait", 60);
	/** Clear the light-update packets the light engine would send for a chunk we send whole (false: leave them, count them). */
	public static volatile boolean dropLightPackets = !"keep".equals(System.getProperty("orbital.edit.lightpackets"));
	/** After a strike, check the light of a few changed chunks against a full relight of them (tests). */
	public static volatile boolean oracle = Boolean.getBoolean("orbital.edit.oracle");
	/** Build the chunk packet even when no player is near to get it (tests: the mock player is not tracked, and the cost would go unseen). */
	public static volatile boolean buildAll = Boolean.getBoolean("orbital.edit.buildAll");
	/** Ticks a chunk waits before it is sent when the light engine cannot be waited on (an engine that throws). */
	public static final int FALLBACK_TICKS = 40;
}
