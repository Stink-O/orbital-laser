package dev.orbital.client;

/**
 * For measuring only: the port's own stretches of work as Java Flight Recorder events, so a recording (tools/sweep/spikes.jfc,
 * tools/sweep/spikes-table.py) shows what a long frame was spent on beside the method samples. Nothing is kept, and nothing costs
 * more than a check, while no recording is running; on a Java without the flight recorder (jdk.jfr) nothing at all.
 *
 *   orbital.Span   a named stretch on whatever thread it ran (the strike passes, the warp, the merges, a sound handed to the engine)
 *   orbital.Frame  each frame's length, at its end (FramePace's, END_MAIN to END_MAIN)
 *   orbital.Mark   a moment: a strike announced to the client
 */
public final class Prof {
	private Prof() {}

	/** Whether this Java has the flight recorder (a player's runtime may not): the events' classes are touched only if so. */
	private static final boolean HAVE = have();

	private static boolean have() {
		if ("off".equals(System.getProperty("orbital.prof"))) {
			return false;
		}
		try {
			Class.forName("jdk.jfr.Event", false, Prof.class.getClassLoader());
			return true;
		} catch (Throwable t) {
			return false;
		}
	}

	/** A stretch called `name` begins: hand what this returns to `end` (null while no recording wants it). */
	public static Object begin(String name) {
		return HAVE ? J.begin(name) : null;
	}

	public static void end(Object span) {
		if (span != null) {
			J.end(span);
		}
	}

	/** A frame ended, `ns` long. */
	public static void frame(long ns) {
		if (HAVE) {
			J.frame(ns);
		}
	}

	public static void mark(String what) {
		if (HAVE) {
			J.mark(what);
		}
	}

	/** Everything that names the flight recorder's classes, loaded only where it is there. */
	private static final class J {
		@jdk.jfr.Name("orbital.Span")
		@jdk.jfr.Label("Orbital span")
		@jdk.jfr.Category("Orbital")
		@jdk.jfr.StackTrace(false)
		static final class SpanEvent extends jdk.jfr.Event {
			@jdk.jfr.Label("name")
			String name;
		}

		@jdk.jfr.Name("orbital.Frame")
		@jdk.jfr.Label("Orbital frame")
		@jdk.jfr.Category("Orbital")
		@jdk.jfr.StackTrace(false)
		static final class FrameEvent extends jdk.jfr.Event {
			@jdk.jfr.Label("ms")
			double ms;
		}

		@jdk.jfr.Name("orbital.Mark")
		@jdk.jfr.Label("Orbital mark")
		@jdk.jfr.Category("Orbital")
		@jdk.jfr.StackTrace(false)
		static final class MarkEvent extends jdk.jfr.Event {
			@jdk.jfr.Label("what")
			String what;
		}

		static Object begin(String name) {
			SpanEvent e = new SpanEvent();
			if (!e.isEnabled()) {
				return null;
			}
			e.name = name;
			e.begin();
			return e;
		}

		static void end(Object span) {
			SpanEvent e = (SpanEvent) span;
			e.end();
			e.commit();
		}

		static void frame(long ns) {
			FrameEvent e = new FrameEvent();
			if (e.isEnabled()) {
				e.ms = ns / 1e6;
				e.commit();
			}
		}

		static void mark(String what) {
			MarkEvent e = new MarkEvent();
			if (e.isEnabled()) {
				e.what = what;
				e.commit();
			}
		}
	}
}
