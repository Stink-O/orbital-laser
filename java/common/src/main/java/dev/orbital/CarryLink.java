package dev.orbital;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/**
 * A carry's server side, one for each player carried (the fork's `world.carry-player`, which the Tsunami's surge, the Hurricane's
 * wind, the World Eater's swallow, the Unloading's void and the Earthquake's walk carry the player through).
 *
 * <p>The carries' plans work each tick's move out as "where the player should be a tick on, less where they are" (carry.rs,
 * surge.rs...). In Horizon "where they are" is the client's own player that very tick, so each move lands them on the path. Here
 * the plan runs on the server, and the server's copy of the player is where their client was two ticks or so before, the moves
 * sent since not in it yet: a move worked out from there lands them past the path by the moves still on their way, the next pulls
 * them back, and the carry rang round its path about three times a second (CarryFeelTest has it). So the server keeps the moves it
 * sent (`Book`), the client answers each tick with where the moves up to one of them left the player (`CarryNet.Ack`), and `feet` is
 * that plus the moves sent after it: where the player will be when this tick's move is made.
 *
 * <p>While a carry holds them the server also keeps their fall distance at nothing (as Horizon's carry does; the server works fall
 * damage out from the moves the client sends, the carry's long falls among them) and their floating ticks at nothing (a dedicated
 * server without allow-flight kicks a survival player off the ground for four seconds, and a carry lasts tens).
 */
public final class CarryLink {
	private static final Map<UUID, CarryLink> LINKS = new HashMap<>();
	/** How far an answer may be from where the server has the player before it is not believed (blocks). */
	private static final double BELIEVE = 32.0;
	/** Moves sent and not answered after which the client is taken as not answering (it is not carrying them). */
	private static final int UNANSWERED = 100;

	/** The moves' bookkeeping (no game classes, for the tests). */
	public static final class Book {
		private int seq;
		private final ArrayDeque<double[]> sent = new ArrayDeque<>();
		private double[] ackPos;
		private int from;

		/** A move sent: its place in the run. */
		public int send(double x, double y, double z) {
			sent.addLast(new double[] {seq, x, y, z});
			if (sent.size() > UNANSWERED) {
				// (the client is not answering: the server's own copy of the player from here)
				sent.clear();
				ackPos = null;
				from = seq + 1;
			}
			return seq++;
		}

		/** An end sent: its place in the run; what was waiting forgotten (the next carry starts afresh). */
		public int end() {
			int s = seq++;
			sent.clear();
			ackPos = null;
			from = seq;
			return s;
		}

		/** The client's answer: the moves up to `s` left the player at `pos`. */
		public void ack(int s, double[] pos) {
			if (s < from || s >= seq) {
				return;
			}
			while (!sent.isEmpty() && sent.peekFirst()[0] <= s) {
				sent.pollFirst();
			}
			ackPos = pos;
		}

		/** The player teleported by the server: the answers before this are not about where they are now. */
		public void resync() {
			from = seq;
			sent.clear();
			ackPos = null;
		}

		/** Where the player will be when the next move is made: the last answer (or the server's copy) and the moves sent since. */
		public double[] feet(double[] server) {
			double[] f = ackPos != null && Math.abs(ackPos[0] - server[0]) < BELIEVE && Math.abs(ackPos[1] - server[1]) < BELIEVE
					&& Math.abs(ackPos[2] - server[2]) < BELIEVE ? ackPos.clone() : server.clone();
			for (double[] m : sent) {
				f[0] += m[1];
				f[1] += m[2];
				f[2] += m[3];
			}
			return f;
		}

		public int waiting() {
			return sent.size();
		}
	}

	private ServerPlayer player;
	private final Book book = new Book();
	private boolean carrying;
	private boolean clientFree;
	/** The server tick the last move was sent on: a carry that sent none for a few ticks holds nobody any more. */
	private int movedAt;

	private CarryLink(ServerPlayer player) {
		this.player = player;
	}

	/** The player's link (made on first use; the player object kept up to date across respawns). */
	public static CarryLink of(ServerPlayer player) {
		CarryLink l = LINKS.computeIfAbsent(player.getUUID(), k -> new CarryLink(player));
		l.player = player;
		return l;
	}

	/** Where the player's feet will be when a carry's next move is made (the server's copy where no carry holds them). */
	public static double[] feet(ServerPlayer player) {
		CarryLink l = LINKS.get(player.getUUID());
		double[] server = {player.getX(), player.getY(), player.getZ()};
		return l == null || !l.active() ? server : l.book.feet(server);
	}

	private int now() {
		return player.level().getServer().getTickCount();
	}

	/** Whether a carry holds them: one started, not ended, and a move sent in the last few ticks. */
	private boolean active() {
		return carrying && now() - movedAt <= 3;
	}

	/** The client's answer (on the server thread). */
	public static void ack(CarryNet.Ack a, ServerPlayer player) {
		CarryLink l = LINKS.get(player.getUUID());
		if (l == null || !l.active()) {
			return;
		}
		if (a.free()) {
			l.clientFree = true;
		}
		if (Double.isFinite(a.x()) && Double.isFinite(a.y()) && Double.isFinite(a.z())) {
			l.book.ack(a.seq(), new double[] {a.x(), a.y(), a.z()});
		}
	}

	public boolean carrying() {
		return carrying;
	}

	/** Whether the client said they broke free (sneak held half a second) or may not be carried. */
	public boolean clientFree() {
		return clientFree;
	}

	/**
	 * Carry them (x, y, z) blocks this tick, turning their view `turn` degrees. Returns whether the carry still holds them (not
	 * a spectator, gone, or broken free on their client).
	 */
	public boolean move(float x, float y, float z, float turn) {
		if (player.isSpectator() || player.isRemoved()) {
			return false;
		}
		if (!active()) {
			// (a carry starting: nothing the client said before counts)
			book.resync();
			clientFree = false;
		}
		int s = book.send(x, y, z);
		dev.orbital.platform.Services.PLATFORM.send(player, new CarryNet.Carry(s, x, y, z, turn, CarryNet.MOVE));
		carrying = true;
		movedAt = now();
		hold();
		return !clientFree;
	}

	/** The carry over: thrown with `throwV` (blocks a tick, out of flight), or with none let go gently, back into flight. */
	public void end(float[] throwV) {
		if (!carrying && throwV == null) {
			return;
		}
		if (!player.isRemoved()) {
			int s = book.end();
			dev.orbital.platform.Services.PLATFORM.send(player, throwV != null
					? new CarryNet.Carry(s, throwV[0], throwV[1], throwV[2], 0f, CarryNet.END)
					: new CarryNet.Carry(s, 0f, 0f, 0f, 0f, CarryNet.END_FLY));
			hold();
		}
		carrying = false;
		clientFree = false;
	}

	/** The server teleported them (`tp`, the Earthquake's hand-over): what the client answered before is not where they are. */
	public void shifted() {
		book.resync();
	}

	/** The server's own checks kept off a carried player: their fall so far, and the floating kick. */
	private void hold() {
		player.resetFallDistance();
		if (player.connection != null) {
			player.connection.resetFlyingTicks();
		}
	}

	/** Every link forgotten (the server stopping). */
	public static void clearAll() {
		LINKS.clear();
	}
}
