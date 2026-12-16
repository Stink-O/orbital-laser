package dev.orbital.worldeater;

import dev.orbital.world.Pace;
import java.util.ArrayDeque;

/**
 * [perf] What QUALITY changes on the server for the World Eater (Horizon 0.5.19): its tier (lib.rs's `we_tier`, the Rust's
 * `strike::we_set_tier`: 2 FULL, 1 FAST, 0 PERFORMANCE; at PERFORMANCE the land's dressing is left out, WeWorld's pump), and at
 * PERFORMANCE only a cap on the falling blocks it summons (`fallgov.rs`, used from lib.rs's `carve`), halved while the frames run
 * long. The tier is the firer's QUALITY, set by `Strike` before each World Eater strike's tick, so a change takes effect at once
 * for a strike under way, as Horizon's.
 */
public final class WeQuality {
	private WeQuality() {}

	/** The tier the World Eater strike being stepped plays at (the Rust's thread-local TIER, 1 until set: the parity dumps' and the tests'). */
	private static int tier = 1;

	/** QUALITY's tier for a player's choice: 2 FULL, 1 FAST, 0 PERFORMANCE (lib.rs's `we_tier`). */
	public static int tierOf(boolean full, boolean lite) {
		return full ? 2 : lite ? 0 : 1;
	}

	/** Set before a World Eater strike's tick (lib.rs's `tick`: `strike::we_set_tier`). */
	public static void set(int t) {
		tier = t;
	}

	static int tier() {
		return tier;
	}

	// ---- fallgov.rs ----

	/** Ticks a summoned block is counted alive (most land within three or four seconds). */
	public static final long LIFE = 80;

	/** {per tick, alive at once} for a tier (2 FULL, 1 FAST, 0 PERFORMANCE), halved while the frames are slow (fallgov.rs's `limits`). */
	public static int[] limits(int tier, boolean slow) {
		int n, alive;
		switch (tier) {
			case 2 -> {
				n = 12;
				alive = 260;
			}
			case 1 -> {
				n = 6;
				alive = 140;
			}
			default -> {
				n = 3;
				alive = 60;
			}
		}
		return slow ? new int[] {(n + 1) / 2, alive / 2} : new int[] {n, alive};
	}

	/** Whether a command summons a falling block (through any `execute ... run`). */
	public static boolean isFalling(String cmd) {
		return cmd.contains("summon minecraft:falling_block");
	}

	/** fallgov.rs's `FallGov`: one a strike. Those over the cap are left out, never delayed. */
	public static final class FallGov {
		private final ArrayDeque<Long> alive = new ArrayDeque<>();
		private long tick = Long.MIN_VALUE;
		private int thisTick;
		public long made, dropped;

		/** Whether one more falling block may be summoned on `tick` under `limits` ({per tick, alive}). */
		public boolean allow(long tick, int[] limits) {
			if (tick != this.tick) {
				this.tick = tick;
				thisTick = 0;
			}
			while (!alive.isEmpty() && alive.peekFirst() + LIFE <= tick) {
				alive.pollFirst();
			}
			if (thisTick >= limits[0] || alive.size() >= limits[1]) {
				dropped++;
				return false;
			}
			thisTick++;
			alive.addLast(tick);
			made++;
			return true;
		}
	}

	// ---- whether the frames run long (lib.rs's `self.pace.slow()`) ----

	/**
	 * The frames' pace, as `BlockEdits` keeps its own (the same `Pace`, its thresholds, fed the same frames, and the server's
	 * smoothed tick time when no frame has come for 2 s: a dedicated server). The Rust reads the one pace its edits use; the port's
	 * is BlockEdits' own and private, so this keeps a second, told each tick whether the strike's edits wait (its `busy`).
	 */
	private static final Pace FRAMES = new Pace(0.025f, 0.018f), TICKS = new Pace(0.040f, 0.030f);
	private static volatile long lastFrameNanos;
	private static final long FRESH_NANOS = 2_000_000_000L;

	/** A frame of `seconds` was drawn (the client's frame hook, `FramePace`). */
	public static void frame(float seconds) {
		lastFrameNanos = System.nanoTime();
		FRAMES.frame(seconds);
	}

	/** Once a World Eater tick: whether the frames run long now; `busy` whether the strike's edits wait, `tickSeconds` the server's smoothed tick. */
	public static boolean slow(boolean busy, float tickSeconds) {
		boolean fresh = System.nanoTime() - lastFrameNanos < FRESH_NANOS;
		Pace p = fresh ? FRAMES : TICKS;
		if (!fresh) {
			TICKS.frame(tickSeconds);
		}
		p.tick(busy);
		return p.slow();
	}
}
