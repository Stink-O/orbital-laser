package dev.orbital.client;

/**
 * A strike's clock as its picture shows it (LiveStrike's, the pass's params[3]). Plain Java: no game classes, so a unit test drives it.
 *
 * <p>Horizon's clock is its game's own ticks and the part of a tick since the last (lib.rs: `ticks * 0.05 + since_tick.min(0.05)`),
 * and those ticks are the client's: they keep to the wall clock (a long frame runs the ticks it owes), whatever the world's work
 * costs. Here the ticks are the server's, sent a tick at a time (Net.StrikeClock), and the integrated server's ticks end late
 * when they are heavy (the Fold's land loaded and read in its droplet's fall, from strike second 0) and then come bunched as it
 * catches up. Taken as they come (`server`: the clock the port had until 2026-12-05), the picture stopped at each late tick and
 * jumped at each bunch: the droplet "lags, or slows down unexpectedly when it's falling".
 *
 * <p>`smooth` (the default): the picture's clock runs with the wall clock and is steered to the server's. Each frame it moves on by
 * the frame's length; behind the server's clock it moves a little faster till it is level (CATCH), and past it by more than
 * LEAD_SOFT it slows down smoothly, to a stop LEAD_MAX past it, so a server that stops (paused, or far behind) still stops the
 * picture, eased rather than cut. It never goes back. More than SNAP from the server's clock it takes the server's at once (a
 * strike started part way in, a long stop). While the game is paused it stands still.
 */
final class StrikeClock {
	/** Past the server's clock by more than this, the picture slows down (s): over a tick and a heavy tick's lateness. */
	static final float LEAD_SOFT = 0.12f;
	/** ...and stands still this far past it (s). */
	static final float LEAD_MAX = 0.6f;
	/** Behind the server's clock, its speed goes up by this much a second of lag (1/s), up to CATCH_MAX more than the wall's. */
	static final float CATCH = 3.0f, CATCH_MAX = 1.5f;
	/** More than this from the server's clock, the server's taken at once (s). */
	static final float SNAP = 1.5f;
	/** The longest frame counted whole (s): a longer stall (a minimised window) moves it this much, the steering does the rest. */
	static final float FRAME_MAX = 0.25f;

	/**
	 * Which clock pictures follow: smooth (default) or server (each server tick as it comes, the port's clock until 2026-12-05).
	 * `-Dorbital.clock=smooth|server`, `tools/mcctl.py clock smooth|server`. The client game tests step the game a tick at a time
	 * by their own clock, not the wall's, and compare pictures at the server's ticks: they keep the server's unless told.
	 */
	static volatile boolean smooth = defaultSmooth();

	private static boolean defaultSmooth() {
		String v = System.getProperty("orbital.clock");
		if (v != null) {
			return !v.equals("server");
		}
		return System.getProperty("fabric.client.gametest.modid") == null;
	}

	/** The server's last tick (the clock in whole ticks) and when it came. */
	int tick;
	long tickNs;
	/** The picture's clock (s) and the frame it was moved on at; started: it has been set once. */
	private float shown;
	private long shownNs;
	private boolean started;

	StrikeClock(int tick, long now) {
		this.tick = tick;
		this.tickNs = now;
	}

	/** A tick from the server (later ones only). */
	void server(int t, long now) {
		if (t > tick) {
			tick = t;
			tickNs = now;
		}
	}

	/** The server's clock: its last tick and the part of a tick since it came, never more than a tick past it (Horizon's formula). */
	float serverClock(long now) {
		return tick * 0.05f + Math.min((now - tickNs) / 1e9f, 0.05f);
	}

	/** The picture's clock as last moved on (frame), or the server's before the first frame. */
	float shown(long now) {
		return smooth && started ? shown : serverClock(now);
	}

	/** The picture's clock in whole ticks (the Rust's params[3] before the part of a tick: the warps' switches, the tables' writers). */
	int shownTick(long now) {
		return smooth && started ? (int) Math.floor(shown * 20.0f + 1e-3f) : tick;
	}

	/** Once a frame: the picture's clock moved on to `now` (`paused`: the game is, and the picture stands still). */
	float frame(long now, boolean paused) {
		float srv = serverClock(now);
		if (!smooth) {
			started = false;
			return srv;
		}
		if (!started || Math.abs(srv - shown) > SNAP) {
			started = true;
			shown = srv;
			shownNs = now;
			rate = 1f;
			return shown;
		}
		float dt = paused ? 0f : Math.max(0f, Math.min((now - shownNs) / 1e9f, FRAME_MAX));
		shownNs = now;
		float want = rate(srv - (shown + dt));
		// (the speed itself eased, so a bunch of ticks after a stop speeds the picture up over a few frames, not in one)
		rate += (want - rate) * Math.min(1f, dt / EASE);
		shown += dt * Math.max(0f, rate);
		return shown;
	}

	// ---- for measuring: `-Dorbital.clock.trace=FILE`, `tools/mcctl.py clock trace FILE|off` -------------------------------------

	/**
	 * Every server tick as it came (`T ns id tick`) and every frame's clocks for each strike drawn (`F ns id server shown`): the picture's
	 * clock against the wall's, for tools/sweep/clock-trace.py. Render thread only.
	 */
	private static java.io.PrintWriter trace;

	static {
		String f = System.getProperty("orbital.clock.trace");
		if (f != null && !f.isBlank()) {
			trace(f);
		}
	}

	static synchronized String trace(String file) {
		if (trace != null) {
			trace.close();
			trace = null;
		}
		if (file.equals("off")) {
			return "off";
		}
		try {
			trace = new java.io.PrintWriter(java.nio.file.Files.newBufferedWriter(java.nio.file.Path.of(file)));
			trace.println("# T ns id tick | F ns id server shown (s); clock " + (smooth ? "smooth" : "server"));
			return "tracing to " + file;
		} catch (java.io.IOException e) {
			return "error " + e;
		}
	}

	static void traceTick(long now, int id, int t) {
		java.io.PrintWriter w = trace;
		if (w != null) {
			w.println("T " + now + " " + id + " " + t);
		}
	}

	static void traceFrame(long now, int id, float srv, float shown) {
		java.io.PrintWriter w = trace;
		if (w != null) {
			w.println("F " + now + " " + id + " " + srv + " " + shown);
		}
	}

	/** How long the picture's speed takes to follow the steering (s). */
	static final float EASE = 0.12f;
	/** The picture's speed against the wall clock's, eased (frame). */
	private float rate = 1f;

	/**
	 * The speed the picture's clock is steered to with it `lag` behind the server's (s; under 0: ahead): a little faster behind it;
	 * ahead, 10% slower at LEAD_SOFT and still at LEAD_MAX, in straight lines between.
	 */
	static float rate(float lag) {
		if (lag >= 0f) {
			return 1f + Math.min(lag * CATCH, CATCH_MAX);
		}
		float ahead = -lag;
		if (ahead <= LEAD_SOFT) {
			return 1f - 0.1f * ahead / LEAD_SOFT;
		}
		return Math.max(0f, 0.9f * (1f - (ahead - LEAD_SOFT) / (LEAD_MAX - LEAD_SOFT)));
	}
}
