package dev.orbital.world;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * For measuring (`-Dorbital.pace.trace=FILE`): a line a server tick of the block edits' pacing, as a CSV, with the frames drawn since
 * the tick before. Off (nothing kept, nothing written) unless the property is set.
 *
 * Callers: `BlockEdits` (a line a tick, `frame`, `flush` while nothing waits), `earthquake/EqLand` (`waiting`).
 */
public final class PaceTrace {
	private PaceTrace() {}

	private static final String PATH = System.getProperty("orbital.pace.trace");
	public static final boolean ON = PATH != null && !PATH.isEmpty();
	private static BufferedWriter out;
	private static long t0;
	/** The frames since the last line: how many, their sum and the longest (ns). */
	private static int frames;
	private static long frameSum, frameMax;
	/** What a laser's land says waits beyond the engine's queue (the Earthquake's runs made and not yet in), -1 none. */
	public static volatile int waiting = -1;

	/** A frame of `nanos` drawn (render thread). */
	public static synchronized void frame(long nanos) {
		frames++;
		frameSum += nanos;
		frameMax = Math.max(frameMax, nanos);
	}

	/** One tick's line (server thread). */
	public static synchronized void tick(float clock, boolean fresh, float[] pace, boolean slow, boolean hidden, int budget, int urgent, int released,
			int made, int queued, int urgentQueued, int inFlight, long editNanos) {
		try {
			if (out == null) {
				out = Files.newBufferedWriter(Path.of(PATH));
				out.write("wall_s,clock,fresh,frame_ms,calm_ms,slow,hidden,budget,urgent_units,released,made,queued,urgent_queued,in_flight,edit_ms,"
						+ "frames,frame_mean_ms,frame_max_ms,eq_waiting\n");
				t0 = System.nanoTime();
			}
			out.write(String.format(Locale.ROOT, "%.3f,%.2f,%d,%.1f,%.1f,%d,%d,%d,%d,%d,%d,%d,%d,%d,%.2f,%d,%.1f,%.1f,%d\n", (System.nanoTime() - t0) / 1e9,
					clock, fresh ? 1 : 0, pace[0] * 1000, pace[1] * 1000, slow ? 1 : 0, hidden ? 1 : 0, budget, urgent, released == Integer.MAX_VALUE ? -1 : released, made,
					queued, urgentQueued, inFlight, editNanos / 1e6, frames, frames == 0 ? 0 : frameSum / 1e6 / frames, frameMax / 1e6, waiting));
			if (++lines % 20 == 0) {
				out.flush();
			}
		} catch (IOException e) {
			// (measuring only)
		}
		frames = 0;
		frameSum = 0;
		frameMax = 0;
	}

	private static int lines;

	/** Written out (the strike's edits all in, or the game leaving). */
	public static synchronized void flush() {
		try {
			if (out != null) {
				out.flush();
			}
		} catch (IOException e) {
			// (measuring only)
		}
	}
}
