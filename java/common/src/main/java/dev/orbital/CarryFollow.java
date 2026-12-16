package dev.orbital;

import java.util.ArrayDeque;

/**
 * The order a carry's moves are made in on the player's own client (`client/CarryClient`), with no game classes in it, so the
 * tests play it as the client does.
 *
 * <p>In Horizon a carry is worked out in the client's own tick from where the player is that very tick (the mod runs in the
 * client: `world.carry-player`), so each move lands them on the carry's path and one is made every tick. Here the server works
 * the moves out (`CarryLink`), one a server tick, and they reach the client on its next frame: sometimes two in one tick, sometimes
 * none (the two ticks are not in step, and a long server tick holds them back). So the client makes them one a tick, in order:
 * <ul>
 * <li>a move that has come is made on the next tick; if more than CATCH_UP are waiting (the client fell behind), two in one tick,
 * as long as the two together stay under CATCH_MAX on every axis (the server's own "moved too quickly" check);</li>
 * <li>a tick with none come yet makes a guess in its place: the last move again (the carry's path is smooth, so the next move is
 * nearly the last), at most MAX_GUESS running; when the move it stood for comes, only the difference is made, on the next tick.
 * A tick with no guess left is held still (no gravity, no drift), as a carry waiting for its chunk is in Horizon;</li>
 * <li>an end (END or END_FLY) comes in the same order, after the moves before it.</li>
 * </ul>
 * Each tick the client tells the server (`ack`) where the moves up to `ackSeq()` left the player, guesses not counted
 * (`guessed()`), and the server works its next move out from there plus the moves it has sent since: the moves lead the player
 * onto the path, instead of chasing where the server last saw them (two ticks late, which rang).
 */
public final class CarryFollow {
	public static final byte MOVE = 0, END_FLY = 1, END = 2;
	/** Guesses made at most before the client is held to wait for the server. */
	static final int MAX_GUESS = 3;
	/** Moves waiting over which the client makes two in one tick, and the most the two may come to on an axis (blocks). */
	static final int CATCH_UP = 3;
	static final double CATCH_MAX = 4.0;
	/** Ticks with no move to make (and no guess) after which the carry is taken as lost and lets go. */
	public static final int LOST = 40;

	/** A packet: its place in the run, the move (or the throw, for END), the turn of the view, the mode. */
	public record Entry(int seq, double x, double y, double z, double turn, byte mode) {}

	/** What a tick of the carry does: the move and turn to make (held: true), or the end to let go with (end: not null). */
	public static final class Step {
		public double x, y, z, turn;
		public boolean held;
		public Entry end;
		/** Whether this tick's move was a guess, and how many moves were waiting (for the trace). */
		public boolean guess;
		public int waiting;
	}

	private final ArrayDeque<Entry> queue = new ArrayDeque<>();
	/** The guesses not yet answered: {seq, x, y, z, turn}, in order, contiguous. */
	private final ArrayDeque<double[]> guesses = new ArrayDeque<>();
	private boolean carrying;
	/** Broken free (or refused): moves dropped until the server ends the carry. */
	private boolean free;
	private int next;
	private double[] last;
	private double cx, cy, cz, cturn;
	private Entry end;
	private int idle;
	/** Client ticks free with no move come: past QUIET the server has stopped asking, and the next carry picks them up afresh. */
	private int quiet;
	static final int QUIET = 3;

	public boolean carrying() {
		return carrying;
	}

	public boolean free() {
		return free;
	}

	/**
	 * A packet from the server, in the order it sent them. Returns false when it was dropped: a move while the player is free
	 * (the server is answered at once that they are), or an end with no carry on.
	 */
	public boolean receive(Entry e) {
		if (free) {
			if (e.mode() != MOVE) {
				// (the server has let go too: the next carry picks them up afresh)
				free = false;
			}
			quiet = 0;
			return false;
		}
		if (!carrying) {
			if (e.mode() != MOVE) {
				return false;
			}
			carrying = true;
			next = e.seq();
			queue.clear();
			guesses.clear();
			last = null;
			cx = cy = cz = cturn = 0.0;
			end = null;
			idle = 0;
		}
		// (a move a guess stood for: only the difference is still to make)
		while (!guesses.isEmpty() && guesses.peekFirst()[0] < e.seq()) {
			guesses.pollFirst();
		}
		if (!guesses.isEmpty() && guesses.peekFirst()[0] == e.seq()) {
			double[] g = guesses.pollFirst();
			if (e.mode() == MOVE) {
				cx += e.x() - g[1];
				cy += e.y() - g[2];
				cz += e.z() - g[3];
				cturn += e.turn() - g[4];
				last = new double[] {e.x(), e.y(), e.z(), e.turn()};
			} else {
				// (the carry ended where a guess went on: let go from where the guesses took them)
				end = e;
				guesses.clear();
			}
			return true;
		}
		queue.add(e);
		return true;
	}

	/** One client tick while carried: the move to make, or the end to make. */
	public Step tick() {
		Step s = new Step();
		s.waiting = queue.size();
		if (!carrying) {
			return s;
		}
		if (end == null && !queue.isEmpty() && queue.peekFirst().mode() != MOVE && queue.peekFirst().seq() <= next) {
			end = queue.pollFirst();
		}
		if (end != null) {
			s.end = end;
			// (what an answered guess still owed goes with the end)
			s.x = cx;
			s.y = cy;
			s.z = cz;
			s.turn = cturn;
			reset();
			return s;
		}
		s.held = true;
		Entry m = queue.peekFirst();
		if (m != null && guesses.isEmpty() && m.seq() > next) {
			// (a gap: never in order, but keep going)
			next = m.seq();
		}
		if (m != null && m.seq() == next && m.mode() == MOVE) {
			queue.pollFirst();
			next++;
			s.x = m.x();
			s.y = m.y();
			s.z = m.z();
			s.turn = m.turn();
			last = new double[] {m.x(), m.y(), m.z(), m.turn()};
			idle = 0;
			// (behind: two in one tick, while the two stay modest)
			Entry n = queue.peekFirst();
			if (queue.size() >= CATCH_UP && n != null && n.mode() == MOVE && n.seq() == next && Math.abs(s.x + n.x()) <= CATCH_MAX
					&& Math.abs(s.y + n.y()) <= CATCH_MAX && Math.abs(s.z + n.z()) <= CATCH_MAX) {
				queue.pollFirst();
				next++;
				s.x += n.x();
				s.y += n.y();
				s.z += n.z();
				s.turn += n.turn();
				last = new double[] {n.x(), n.y(), n.z(), n.turn()};
			}
		} else if (m == null && last != null && guesses.size() < MAX_GUESS) {
			guesses.addLast(new double[] {next, last[0], last[1], last[2], last[3]});
			next++;
			s.x = last[0];
			s.y = last[1];
			s.z = last[2];
			s.turn = last[3];
			s.guess = true;
			idle = 0;
		} else {
			idle++;
		}
		s.x += cx;
		s.y += cy;
		s.z += cz;
		s.turn += cturn;
		cx = cy = cz = cturn = 0.0;
		return s;
	}

	/** Whether no move has been made for LOST ticks: the server has stopped sending (a stop, a lost strike). */
	public boolean lost() {
		return carrying && idle > LOST;
	}

	/** The run's last move whose effect on the player's feet is known for sure (none of the guesses after it counted). */
	public int ackSeq() {
		return guesses.isEmpty() ? next - 1 : (int) guesses.peekFirst()[0] - 1;
	}

	/** What the guesses not yet answered moved the player by: taken off their feet in the answer to the server. */
	public double[] guessed() {
		double[] g = new double[3];
		for (double[] q : guesses) {
			g[0] += q[1];
			g[1] += q[2];
			g[2] += q[3];
		}
		return g;
	}

	/** The last move made (for the drift a player let go keeps), or null. */
	public double[] last() {
		return last;
	}

	/** Broken free (sneak held), or refused (a spectator): let go here and now, the moves after dropped until the server lets go. */
	public void breakFree() {
		reset();
		free = true;
		quiet = 0;
	}

	/**
	 * Each client tick: free and no move come for QUIET ticks, the carry is over (Horizon: free until a tick with no carry asked;
	 * not every carry's server side sends an end when it lets a player who broke free go).
	 */
	public void tickFree() {
		if (free && ++quiet > QUIET) {
			free = false;
		}
	}

	/** Everything forgotten (left the world, or the carry lost). */
	public void reset() {
		carrying = false;
		queue.clear();
		guesses.clear();
		end = null;
		idle = 0;
		cx = cy = cz = cturn = 0.0;
	}

	/** Forget even a break-free (left the world). */
	public void clear() {
		reset();
		free = false;
		last = null;
	}
}
