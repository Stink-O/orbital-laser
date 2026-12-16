package dev.orbital.world;

import dev.orbital.Blocks;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.PrimitiveIterator;

/**
 * Adaptive pacing of a strike's block edits by the game's frame time (the Rust mod's pace.rs). Every chunk an edit changes
 * is sent to the client whole and worked out again there (relit, remeshed, uploaded), so a wave's cost to the frame follows
 * the chunks it changes a tick. The edits wait in order and each tick lets through as many as a budget allows: none held
 * back while the frames are quick, fewer while they run long (a smoothed frame time well over what it was before the edits
 * began, and over `slow`), down to a floor so a strike never stalls. Throttling only stretches the sweep.
 *
 * Plain Java with no game classes, so it can be checked without a world. Frames come from the render thread and ticks from
 * the server thread: the methods are synchronized.
 *
 * Rust: pace.rs. Caller: `BlockEdits` (one for the frames, one for the ticks); `LowSpecTest`, `tools/EditCheck.java`.
 */
public final class Pace {
	/** The fewest cost units a tick lets through: the slowest a sweep goes. */
	public static final int FLOOR = 8;
	/** The budget at or over which nothing is held back. */
	public static final int MAX = 96;
	/** No limit (what `tick` answers while nothing is held back). */
	public static final int NONE = -1;
	/** The budget while the edits can't be seen going in (`tick`'s `hidden`): a wave's busiest tick and a little over (pace.rs's HIDDEN). */
	public static final int HIDDEN = 130;
	private static final float SLOW_OVER_CALM = 1.4f;
	private static final float FAST_OVER_CALM = 1.15f;
	private static final float CUT = 0.7f;
	private static final int GROW = MAX / 16;
	/** Frames longer than this count as this long (a pause, a window being dragged). */
	private static final float LONGEST = 0.2f;

	private final float slow;
	private final float fast;
	private float frame = 1f / 60f;
	private float calm = 1f / 60f;
	private int budget = NONE;
	private boolean busy;

	/** `slow` and `fast` in seconds: a smoothed time over `slow` is long, under `fast` quick (frames: 0.025, 0.018). */
	public Pace(float slow, float fast) {
		this.slow = slow;
		this.fast = fast;
	}

	/** A frame (or tick) drawn, `seconds` long. */
	public synchronized void frame(float seconds) {
		float s = Math.max(0f, Math.min(LONGEST, seconds));
		frame += (s - frame) * 0.15f;
		if (!busy) {
			calm += (s - calm) * 0.05f;
		}
	}

	/** The smoothed frame time and the calm one (seconds), for measuring (`PaceTrace`). */
	public synchronized float[] state() {
		return new float[] {frame, calm};
	}

	/** Whether the frames run long now. */
	public synchronized boolean slow() {
		return frame > Math.max(slow, calm * SLOW_OVER_CALM);
	}

	/** A tick's budget in cost units, `busy` when edits wait or went in on the tick before: `NONE` for no limit. */
	public synchronized int tick(boolean busy) {
		return tick(busy, false);
	}

	/**
	 * As `tick(busy)`; `hidden`: the land the edits change can't be seen going in (the player is shown the old land over it: the
	 * Earthquake's hold), so the frames are not judged and HIDDEN goes in a tick (pace.rs's `hidden`, which lib.rs sets to the
	 * Earthquake's hold and the Fold's hidden span). Not unlimited: land that came late would all go in on one tick.
	 */
	public synchronized int tick(boolean busy, boolean hidden) {
		return tick(busy, hidden, false);
	}

	/**
	 * As `tick(busy, hidden)`; `short_`: the Java heap is short (`HeapPressure`): the edits are cut back as while the frames run long,
	 * whatever the frames, so less changed land is in flight at once. Not while `hidden` (the land behind a hold must be in by the
	 * swap, and is never seen going in).
	 */
	public synchronized int tick(boolean busy, boolean hidden, boolean short_) {
		this.busy = busy;
		if (!busy) {
			budget = NONE;
			return NONE;
		}
		if (hidden) {
			budget = NONE;
			return HIDDEN;
		}
		boolean isSlow = short_ || frame > Math.max(slow, calm * SLOW_OVER_CALM);
		boolean isFast = !short_ && frame < Math.max(fast, calm * FAST_OVER_CALM);
		if (isSlow) {
			budget = Math.max((int) ((budget == NONE ? MAX : budget) * CUT), FLOOR);
		} else if (budget != NONE && isFast) {
			budget = budget + GROW < MAX ? budget + GROW : NONE;
		}
		return budget;
	}

	/** How many of `costs` (the waiting edits, in order) go in this tick under `budget`: at least one. */
	public static int release(int budget, PrimitiveIterator.OfInt costs) {
		if (budget == NONE) {
			return Integer.MAX_VALUE;
		}
		long spent = 0;
		int n = 0;
		while (costs.hasNext()) {
			int c = costs.nextInt();
			if (n > 0 && spent + c > budget) {
				break;
			}
			spent += c;
			n++;
		}
		return n;
	}

	/**
	 * What an edit costs in budget units: the chunks it changes (each is sent and worked out again whole by the client) and a
	 * unit for every 2,048 blocks it touches (the server's share).
	 */
	public static int cost(Blocks b) {
		LongOpenHashSet chunks = new LongOpenHashSet();
		long blocks = 0;
		for (Blocks.Run r : b.runs) {
			chunks.add(((long) (r.x() >> 4) << 32) ^ ((r.z() >> 4) & 0xffffffffL));
			blocks += r.height();
		}
		return (int) Math.min(Integer.MAX_VALUE, chunks.size() + blocks / 2048);
	}
}
