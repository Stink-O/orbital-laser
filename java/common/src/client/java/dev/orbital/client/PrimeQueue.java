package dev.orbital.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which programs BakeAhead has the primer (GlBuilder.Primer) draw for the next start, and which of them are kept. The driver writes
 * what a process finished only as that process ends normally, so a program drawn is not primed yet: the batch the primer has drawn is
 * handed out by {@link #saved} once it has ended so, and goes back in the queue ({@link #lost}) if it was ended or died instead.
 * No GL and nothing of the game in here (PrimeQueueTest). Render thread.
 */
final class PrimeQueue {
	/** One program: its pipeline's name, its key (GlPrograms.key) and the pass it is of (GlPrograms.passOf). */
	record Program(String name, String key, String pass) {}

	/** The most drawn by one primer before it ends, by number and by the time their draws took: what an end that is not normal can lose. */
	static final int BATCH = 8;
	static final long BATCH_MS = 20_000L;
	/** A primer that died this often in a session is not started again in it. */
	private static final int DEATHS = 2;

	private Map<String, Program> waiting = new LinkedHashMap<>();
	private final List<Program> drawn = new ArrayList<>();
	private long drawnMs;
	private Program current;
	/** Done with this session: primed, or not to be tried again. */
	private final Set<String> done = new HashSet<>();
	private int deaths;
	private boolean off;

	/** Queues `p`, unless this session has it already. */
	void add(Program p) {
		if (!off && !done.contains(p.key()) && !p.equals(current) && !drawn.contains(p)) {
			waiting.putIfAbsent(p.key(), p);
		}
	}

	/** The next to draw, under way until `drawn`, `skipped` or `lost`: the pass `chosen`'s first, then in the order they came. Null: none. */
	Program next(String chosen) {
		Program first = null;
		for (Program p : waiting.values()) {
			if (p.pass().equals(chosen)) {
				first = p;
				break;
			}
			if (first == null) {
				first = p;
			}
		}
		if (first != null) {
			waiting.remove(first.key());
			current = first;
		}
		return first;
	}

	/** The one under way was drawn, in `ms`. */
	void drawn(long ms) {
		drawn.add(current);
		drawnMs += ms;
		current = null;
	}

	/** The one under way can't be primed (its file is gone, or the driver does not take it): not tried again this session. */
	void skipped() {
		done.add(current.key());
		current = null;
	}

	/** Whether any waits to be drawn. */
	boolean waits() {
		return !waiting.isEmpty();
	}

	/** Whether it has drawn enough to be ended. */
	boolean full() {
		return drawn.size() >= BATCH || drawnMs >= BATCH_MS;
	}

	/** The primer ended normally: the programs that are primed now. */
	List<Program> saved() {
		List<Program> out = List.copyOf(drawn);
		for (Program p : out) {
			done.add(p.key());
		}
		drawn.clear();
		drawnMs = 0L;
		return out;
	}

	/**
	 * The primer ended otherwise, and what it had drawn went with it: that comes first again. `died`: by itself, not ended for the game,
	 * so the program under way is not tried again this session, and after two such ends none is.
	 */
	void lost(boolean died) {
		Map<String, Program> again = new LinkedHashMap<>();
		for (Program p : drawn) {
			again.put(p.key(), p);
		}
		if (current != null) {
			if (died) {
				done.add(current.key());
			} else {
				again.put(current.key(), current);
			}
		}
		again.putAll(waiting);
		waiting = again;
		drawn.clear();
		drawnMs = 0L;
		current = null;
		if (died && ++deaths >= DEATHS) {
			stop();
		}
	}

	/** Nothing more is primed this session. */
	void stop() {
		off = true;
		waiting.clear();
		drawn.clear();
		drawnMs = 0L;
		current = null;
	}
}
