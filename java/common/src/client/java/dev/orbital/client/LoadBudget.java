package dev.orbital.client;

/**
 * One heavy hand-over to the driver a frame, of everything that loads a laser on the render thread: a program's binary taken
 * (GlPrograms: glProgramBinary), its link status asked, the game finishing a pipeline with it (ShaderWarmup), a program compiled or
 * linked here where the builder can't be used, and a program's first draw (StrikePrime, and the world warps' own: WarpRender, DhWarp,
 * DhBlazeWarp, FoldFar), where the driver finishes it.
 *
 * Until 2026-12-12 the budget was one a client tick, and the first draw had none: after a long frame the game runs up to ten ticks in
 * the next to catch up, so several programs were taken in one frame (the owner's log: the World Eater's half stage 187 ms and its other
 * side 144 ms in the same moment), and a pass's first draw fell in the frame that had just taken another program. Now the frame is
 * the unit: the ticks of a frame (which run before it is drawn) and its drawing share one.
 *
 * Frames are counted at the end of the level's drawing (StrikeShader.render: {@link #frameEnd}), and under a world's loading screen by
 * LoadScreen. Where nothing is drawn (no world
 * open), each tick counts as a frame. `-Dorbital.load.budget=tick` is the old way (one a tick, the first draw outside it).
 * Render thread only.
 */
public final class LoadBudget {
	private LoadBudget() {}

	static final boolean BY_FRAME = !"tick".equals(System.getProperty("orbital.load.budget"));
	/** No frame drawn for this long: each tick is a frame of its own. */
	private static final long NO_FRAMES_NS = 250_000_000L;

	private static long frame;
	private static long usedIn = -1L;
	private static long lastFrameEnd;
	/** What took this frame's (for the log). */
	private static String usedBy = "";

	/** End of a frame's drawing (after the strikes and the first draws). */
	static void frameEnd() {
		frame++;
		lastFrameEnd = System.nanoTime();
	}

	/** The start of a client tick. */
	static void tick() {
		if (!BY_FRAME || lastFrameEnd == 0L || System.nanoTime() - lastFrameEnd > NO_FRAMES_NS) {
			frame++;
		}
	}

	/** Whether this frame's hand-over is still free (nothing taken). */
	static boolean free() {
		return usedIn != frame;
	}

	/** This frame's hand-over, if it is free: true, and it is taken by `who`. */
	static boolean take(String who) {
		if (usedIn == frame) {
			return false;
		}
		usedIn = frame;
		usedBy = who;
		return true;
	}

	/** For a program's first draw (StrikePrime, the world warps'): as {@link #take}, or always true the old way (`-Dorbital.load.budget=tick`). */
	public static boolean takeForDraw(String who) {
		return !BY_FRAME || take(who);
	}

	static String usedBy() {
		return usedBy;
	}
}
