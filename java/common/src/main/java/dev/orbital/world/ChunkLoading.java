package dev.orbital.world;

/**
 * How many chunks the game lets a level's players' land load through at once, while a strike is on.
 *
 * The game hands a player's chunks their loading tickets a few at a time: `DistanceManager`'s ticket dispatcher is a
 * `ThrottlingChunkTaskDispatcher` that keeps at most 4 chunks "in execution" (a chunk's player ticket is made, and the next chunk's
 * waits until that chunk is entity ticking, which its release takes through the server thread's task queue). Four chunks a round
 * trip is plenty for a quiet server. While a strike runs the round trip is long: the server thread's queue is full of the strike's
 * chunk promotions, fluid ticks and edits (`mainq` over 1,000 in an Earthquake), the worker pool may be held to a third
 * ({@link WorkerCap}), and a player flying into new land is waiting on 4 chunks a trip: measured at render distance 23 on the
 * Earthquake (2026-12-13, docs/round-2026-12-13-eq-loading/NOTES.md), the 47-chunk strip ahead of a flying player ran 5 and more
 * chunks short for most of a minute, the worker pool idle the whole time, where the same flight with no strike was 1 short. So
 * while a strike is on the width is raised ({@link #WIDTH}, `-Dorbital.load.playerwidth=N`, 0 keeps the game's own 4); the same
 * chunks load in the same order, more of them at once, as the game does when its server thread keeps up.
 *
 * Callers: `mixin/PlayerLoadingWidthMixin` (`width`, from any thread), `StrikeLand.loadTick` (`strikes`, each server tick),
 * `client/OrbitalCtl` (`tune`, a test hook), `client/ChunkCount`. Test: `ChunkLoadingTest`.
 */
public final class ChunkLoading {
	private ChunkLoading() {}

	/** The width while a strike is on: how many chunks may be in execution at once (the game's own: 4). */
	public static final int WIDTH = Integer.getInteger("orbital.load.playerwidth", 16);
	private static volatile int widthNow = WIDTH;
	private static volatile boolean strikes;

	/** Whether any strike is on (each server tick, `StrikeLand.loadTick`). */
	public static void strikes(int n) {
		strikes = n > 0;
	}

	/** The chunks the game may load a player's land through at once now: `vanilla` (its own) unless a strike is on. Any thread. */
	public static int width(int vanilla) {
		int w = widthNow;
		return strikes && w > vanilla ? w : vanilla;
	}

	/** TEST HOOK (`mcctl tune playerwidth N`): the width from now on (0 or less: the switch's, `-Dorbital.load.playerwidth`). */
	public static void tune(int n) {
		widthNow = n <= 0 ? WIDTH : n;
	}

	/** The width while a strike is on, now (for `mcctl chunks`). */
	public static int widthNow() {
		return widthNow;
	}
}
