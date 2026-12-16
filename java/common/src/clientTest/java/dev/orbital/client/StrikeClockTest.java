package dev.orbital.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * The picture's strike clock (StrikeClock) played against server ticks that come as the integrated server sends them: late when a
 * tick is heavy, bunched as it catches up, stopped. The picture's clock keeps with the wall clock, never goes back, never runs
 * more than LEAD_MAX past the server's, and its speed changes over frames, not in one.
 */
class StrikeClockTest {
	private static final long MS = 1_000_000L;
	private static final long FRAME = 8_333_333L; // (120 frames a second)

	@AfterEach
	void reset() {
		StrikeClock.smooth = true;
	}

	/** The arrival times of server ticks 1, 2, 3...: tick k ends at k * 50 ms plus its work (`work[k]` ms). */
	private static long[] arrivals(double[] work) {
		long[] at = new long[work.length];
		long free = 0; // (when the server thread is free: a tick starts at its slot or when the last one ended, whichever is later)
		for (int k = 0; k < work.length; k++) {
			long slot = (long) k * 50 * MS;
			long start = Math.max(slot, free);
			at[k] = start + (long) (work[k] * MS);
			free = at[k];
		}
		return at;
	}

	private record Run(List<Float> shown, List<Float> server, List<Long> wall) {}

	/** Frames at 120 a second for `seconds`, the ticks taken in as they arrive (before each frame, as the client's tasks run). */
	private static Run play(long[] arrivals, double seconds, java.util.function.LongPredicate paused) {
		StrikeClock c = new StrikeClock(0, 0L);
		Run r = new Run(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
		int next = 0;
		for (long now = FRAME; now < (long) (seconds * 1e9); now += FRAME) {
			while (next < arrivals.length && arrivals[next] <= now) {
				c.server(next + 1, now);
				next++;
			}
			r.shown.add(c.frame(now, paused.test(now)));
			r.server.add(c.serverClock(now));
			r.wall.add(now);
		}
		return r;
	}

	private static void steady(Run r, int from) {
		for (int i = Math.max(1, from); i < r.shown.size(); i++) {
			float d = r.shown.get(i) - r.shown.get(i - 1);
			assertTrue(d >= 0f, "never back: frame " + i);
			assertTrue(r.shown.get(i) <= r.server.get(i) + StrikeClock.LEAD_MAX + 1e-4f, "never far past the server's clock: frame " + i);
		}
	}

	@Test
	void heavyTicksOfDifferentLengthsNoLongerShakeThePicture() {
		Random rnd = new Random(5);
		double[] work = new double[400];
		for (int k = 0; k < work.length; k++) {
			work[k] = 2 + rnd.nextDouble() * 43; // (each tick 2-45 ms of work: still keeping up)
		}
		Run r = play(arrivals(work), 19.0, t -> false);
		steady(r, 1);
		int serverStops = 0;
		double worstSpeed = 0, worstServer = 0;
		for (int i = 121; i < r.shown.size(); i++) {
			double dw = FRAME / 1e9;
			double v = (r.shown.get(i) - r.shown.get(i - 1)) / dw, vs = (r.server.get(i) - r.server.get(i - 1)) / dw;
			worstSpeed = Math.max(worstSpeed, Math.abs(v - 1));
			worstServer = Math.max(worstServer, Math.abs(vs - 1));
			serverStops += vs < 0.01 ? 1 : 0;
		}
		// (the server's clock as it comes stands still for frames and jumps at every tick of more work than the last)
		assertTrue(serverStops > 100 && worstServer > 1.5, "the old clock shook: " + serverStops + " stops, " + worstServer);
		assertTrue(worstSpeed < 0.2, "the picture's speed within 20% of the wall's: " + worstSpeed);
	}

	@Test
	void aStallIsRiddenThroughAndCaughtUpSmoothly() {
		double[] work = new double[200];
		java.util.Arrays.fill(work, 10);
		work[40] = 400; // (a tick of 0.4 s at 2 s: the land loaded and read; then the server runs the ticks it owes back to back)
		Run r = play(arrivals(work), 9.0, t -> false);
		steady(r, 1);
		double minSpeed = 9, maxJerk = 0, prevV = 1;
		for (int i = 1; i < r.shown.size(); i++) {
			double v = (r.shown.get(i) - r.shown.get(i - 1)) / (FRAME / 1e9);
			minSpeed = Math.min(minSpeed, v);
			if (i > 1) {
				maxJerk = Math.max(maxJerk, Math.abs(v - prevV));
			}
			prevV = v;
		}
		assertTrue(minSpeed > 0.4, "slowed, never stopped, by a 0.4 s stall: " + minSpeed);
		assertTrue(maxJerk < 0.15, "its speed changed over frames: " + maxJerk);
		// (level with the server's again within two seconds of the stall)
		int after = (int) (4.5e9 / FRAME);
		for (int i = after; i < r.shown.size(); i++) {
			assertTrue(Math.abs(r.shown.get(i) - r.server.get(i)) < 0.06f, "level again by 4.5 s: frame " + i);
		}
	}

	@Test
	void aServerThatStopsStopsThePictureEased() {
		double[] work = new double[60]; // (three seconds of ticks, then none: the game paused, or the server stuck)
		java.util.Arrays.fill(work, 5);
		Run r = play(arrivals(work), 6.0, t -> false);
		steady(r, 1);
		float last = r.shown.get(r.shown.size() - 1);
		assertTrue(last <= 3.05f + StrikeClock.LEAD_MAX && last > 3.05f + StrikeClock.LEAD_SOFT, "stood still between LEAD_SOFT and LEAD_MAX past it: " + last);
		assertEquals(last, r.shown.get(r.shown.size() - 2), 1e-4f);
	}

	@Test
	void pausedItStandsStill() {
		double[] work = new double[100];
		java.util.Arrays.fill(work, 5);
		Run r = play(arrivals(work), 3.0, t -> t > 1_000_000_000L && t < 1_500_000_000L);
		int a = (int) (1.1e9 / FRAME), b = (int) (1.45e9 / FRAME);
		assertEquals(r.shown.get(a), r.shown.get(b), 1e-6f);
	}

	@Test
	void theServersClockAsBeforeWhenAsked() {
		StrikeClock.smooth = false;
		double[] work = new double[100];
		java.util.Arrays.fill(work, 30);
		Run r = play(arrivals(work), 3.0, t -> false);
		for (int i = 0; i < r.shown.size(); i++) {
			assertEquals(r.server.get(i), r.shown.get(i), 0f);
		}
		// (and the rate law: a little faster behind, 10% slower at LEAD_SOFT ahead, still at LEAD_MAX)
		assertEquals(1f, StrikeClock.rate(0f), 0f);
		assertEquals(0.9f, StrikeClock.rate(-StrikeClock.LEAD_SOFT), 1e-6f);
		assertEquals(0f, StrikeClock.rate(-StrikeClock.LEAD_MAX), 1e-6f);
		assertEquals(1f + StrikeClock.CATCH_MAX, StrikeClock.rate(5f), 0f);
	}
}
