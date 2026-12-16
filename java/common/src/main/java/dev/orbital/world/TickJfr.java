package dev.orbital.world;

/**
 * For measuring only: each server tick (TickClock's whole tick, START_SERVER_TICK to the end of the strikes' END_SERVER_TICK
 * hook) as a Java Flight Recorder event, `orbital.Tick`, so a recording shows which method samples of the server thread fell in
 * which tick (tools/sweep/TickJfr.java). Nothing but a check while no recording runs; on a Java without jdk.jfr nothing at all.
 *
 * Caller: `TickClock`. Read by `tools/sweep/TickJfr.java`.
 */
public final class TickJfr {
	private TickJfr() {}

	private static final boolean HAVE = have();

	private static boolean have() {
		if ("off".equals(System.getProperty("orbital.prof"))) {
			return false;
		}
		try {
			Class.forName("jdk.jfr.Event", false, TickJfr.class.getClassLoader());
			return true;
		} catch (Throwable t) {
			return false;
		}
	}

	/** A tick begins (server thread only): hand what this returns to `end`. */
	static Object begin() {
		return HAVE ? J.begin() : null;
	}

	static void end(Object tick) {
		if (tick != null) {
			J.end(tick);
		}
	}

	private static final class J {
		@jdk.jfr.Name("orbital.Tick")
		@jdk.jfr.Label("Orbital server tick")
		@jdk.jfr.Category("Orbital")
		@jdk.jfr.StackTrace(false)
		static final class TickEvent extends jdk.jfr.Event {}

		static Object begin() {
			TickEvent e = new TickEvent();
			if (!e.isEnabled()) {
				return null;
			}
			e.begin();
			return e;
		}

		static void end(Object o) {
			TickEvent e = (TickEvent) o;
			e.end();
			e.commit();
		}
	}
}
