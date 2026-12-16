package dev.orbital.world;

import net.minecraft.server.MinecraftServer;

/**
 * [forceload] How much of a server tick the mod's own work may take, from how long the server's ticks are running (Horizon's
 * pace.rs paced the edits by the frame time; this paces the strikes' time caps by the tick time). The mod's caps (the plans'
 * stages, block commands and spare commands 20 ms; the block edits 12-20 ms) were set for a server whose own tick is short. On
 * one already near or past 50 ms (a slow machine, a big modpack, a far strike's land being generated: a tester's Mac ran 20 to
 * 50 s behind), adding them made each tick longer still and the server fell further behind, the strike and every input with it.
 *
 * So each tick the time the rest of the server took (its smoothed tick time less the mod's own, both smoothed alike) is taken from
 * the 50 ms a tick has, and the mod's caps are cut to what is left, down to a floor that still moves the strike on (`scale`):
 * the same work in the same order, over more ticks. While the rest of the tick is short (under ~8 ms) nothing changes.
 * `-Dorbital.tickload=off` keeps the caps as they were (to compare).
 */
public final class TickLoad {
	// Callers: Strike.tickAll (begin/end round the mod's tick), BlockEdits and Strike's caps (scale), WorkerCap (serverMs).
	private TickLoad() {}

	private static final boolean OFF = "off".equals(System.getProperty("orbital.tickload"));
	/** The tick the mod aims to keep the whole server tick within (ms), and the mod's own work at its full caps (ms). */
	private static final float TARGET_MS = 48f, FULL_MS = 40f;
	/** The least share of its caps the mod keeps however slow the server is (so a strike always moves on). */
	private static final float MIN_SHARE = 0.15f;

	/** The mod's own tick work (ms), smoothed as the server smooths its tick time (MinecraftServer: 0.8 / 0.2), and the last tick's. */
	private static float oursMs, lastMs;
	private static float share = 1f;
	/** The server's smoothed tick time as last read (ms). */
	private static float serverMs;

	/** The start of the mod's tick: the share of its caps for this tick. */
	public static void begin(MinecraftServer s) {
		serverMs = s.getCurrentSmoothedTickTime();
		float othersMs = Math.max(0f, serverMs - oursMs);
		share = OFF ? 1f : Math.max(MIN_SHARE, Math.min(1f, (TARGET_MS - othersMs) / FULL_MS));
	}

	/** The end of the mod's tick: how long it took (ns). */
	public static void end(long ns) {
		lastMs = ns / 1e6f;
		oursMs = oursMs * 0.8f + lastMs * 0.2f;
	}

	/** The mod's own work in the last tick (ms): for the tests. */
	public static float lastMs() {
		return lastMs;
	}

	/** `full` (ns) cut to this tick's share, never under `floor`. */
	public static long scale(long full, long floor) {
		return share >= 1f ? full : Math.max(floor, (long) (full * share));
	}

	/** This tick's share of the mod's caps (1 while the server keeps up). */
	public static float share() {
		return share;
	}

	/** The server's smoothed tick time as last read (ms): `WorkerCap` judges the ticks by it. */
	public static float serverMs() {
		return serverMs;
	}
}
