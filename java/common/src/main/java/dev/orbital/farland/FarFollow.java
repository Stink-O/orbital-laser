package dev.orbital.farland;

/**
 * The far land that follows the player (FAR LAND: ALWAYS; the port's own): when it is asked for again, and how the server keeps from
 * being swamped by it. Plain Java, no game classes (FarFollowTest), shared by the client that decides ({@link Gate}) and the server that
 * makes the field ({@link #hole}).
 *
 * <p><b>Why a field goes stale.</b> A field is made round a middle on the 64-block grid and leaves a hole there: nothing is made within
 * `hole` blocks of the middle, where the game's own chunks are (the client draws none inside the render distance). Once the player has
 * walked `rd * 16 - hole` blocks from the middle the hole reaches past their own chunks and a crescent of sky shows between the chunks
 * and the far land (the slack, {@link #slack}); a strike's field (hole = the render distance less three chunks) has 48 blocks of it. So a
 * field made to be followed (`follow`) leaves a smaller hole, {@link #hole}: {@link #LEAD} + {@link #threshold} blocks of slack. And the
 * field's own levels are finest at its middle (4-block cells to 256 blocks, then 8, 16 and 32 to 2,048): far from it the land past the
 * render distance is drawn coarser than it need be. The threshold, how far from the middle the player may be, is half a render distance
 * (the land they see begins at the render distance) between 96 blocks and the finest level's reach (256).
 *
 * <p><b>When it asks</b> ({@link Gate#decide}): joining a world (after {@link Gate#JOIN_DELAY_MS}), a new dimension, the player more
 * than the threshold from the middle or less than {@link #LEAD} from the edge of the slack, and a render distance smaller than the one
 * the field was made for (once it has settled for {@link Gate#RD_SETTLE_MS}, so a slider being dragged asks once; a larger one needs
 * nothing: the field has land wherever the game's chunks now end). With hysteresis: past the threshold
 * it asks and stays asking (one field in flight, {@link Gate#MIN_GAP_MS} between asks) until a field comes or the player is back
 * within half the threshold, so one stepping across the line does not ask each time.
 */
public final class FarFollow {
	private FarFollow() {}

	/** Ask.laser's value for an ask made because the player joined, changed dimension or moved (not for a strike, nor ahead of one). */
	public static final int FOLLOW = -2;
	/** Blocks of slack kept in hand: a field is asked for this far before the player would see the hole's edge. */
	public static final int LEAD = 48;
	/** The least the threshold is, blocks (6 chunks). */
	public static final int MIN_THRESHOLD = 96;
	/** The most it is, blocks (the finest level reached 256 before it reached 384, 2026-12-13: kept, so its finest land stays round the player). */
	public static final int MAX_THRESHOLD = 256;

	/** How far from the field's middle the player may be before another is asked for (blocks): half a render distance, 96 to 256. */
	public static int threshold(int rd) {
		return Math.max(MIN_THRESHOLD, Math.min(MAX_THRESHOLD, rd * 8));
	}

	/**
	 * The radius round the middle the server makes nothing in (blocks): none, for every field (2026-12-12). It left out the land inside
	 * the render distance (less 64 and the threshold for a field to follow, less three chunks for a strike's), which took the game to
	 * have drawn all of its chunks there; just after joining, flying fast or after a teleport it has not, and Kyle saw the sky in a band
	 * and a disc round him ("the far lands tends to unload earlier than the chunks are loading"). Now the client leaves the far land out
	 * only over the chunks the game has really drawn (client/farland/FarMask), and the field has land everywhere to stand in for the rest
	 * (inside the render distance the server mostly reads it from its loaded chunks: cheap). `rd` and `follow` are kept for the callers.
	 */
	public static int hole(int rd, boolean follow) {
		return 0;
	}

	/** How far from the middle the player may walk before land is missing past their chunks, blocks: infinite for a field with no hole. */
	public static double slack(int rd, int hole) {
		return hole <= 0 ? Double.POSITIVE_INFINITY : rd * 16.0 - hole;
	}

	/** Why a field is asked for. */
	public enum Why {
		JOIN, DIM, MOVED, RD
	}

	/**
	 * The client's side of it: given what the player and the field are now, whether to ask. One per game (reset on leaving a world).
	 * All times are milliseconds on any steady clock.
	 */
	public static final class Gate {
		/** Between two asks (the server answers one in {@link FarLimit#GAP_NS}, a little less), for a new world or dimension and for a move. */
		public static final long NEW_GAP_MS = 5_000, MIN_GAP_MS = 10_000;
		/** A field asked for that has not come after this long is given up on (the next ask may go). */
		public static final long TIMEOUT_MS = 25_000;
		/** After a refusal (the server has no far land for this player, or is at its cap) nothing is asked for this long. */
		public static final long REFUSED_MS = 60_000;
		/** After the player is in a world, before the first ask (its first chunks are the server's first work). */
		public static final long JOIN_DELAY_MS = 2_000;
		/** A render distance stays this long before a field for it is asked for. */
		public static final long RD_SETTLE_MS = 2_000;
		private static final long NEVER = Long.MIN_VALUE / 4;

		private long seenMs = NEVER, lastAskMs = NEVER, sentMs = NEVER, blockedUntilMs = NEVER, rdSinceMs = NEVER;
		private boolean inFlight, latched;
		private Why latchedFor = Why.MOVED;
		private int rdSeen = -1;

		/** Forgets everything (the player left the world). */
		public void reset() {
			seenMs = lastAskMs = sentMs = blockedUntilMs = rdSinceMs = NEVER;
			inFlight = latched = false;
			rdSeen = -1;
		}

		/**
		 * Whether to ask now, and why (null: no). The caller sends the ask and tells {@link #asked}.
		 *
		 * @param have whether a field is held
		 * @param sameDim whether it is this dimension's
		 * @param dx the player's distance from the field's middle (x), blocks
		 * @param dz the same (z)
		 * @param fieldRd the render distance the field was made for
		 * @param hole the hole the field was made with, blocks
		 * @param rd the player's render distance now, chunks
		 */
		public Why decide(long now, boolean have, boolean sameDim, double dx, double dz, int fieldRd, int hole, int rd) {
			if (seenMs == NEVER) {
				seenMs = now;
			}
			if (rd != rdSeen) {
				rdSeen = rd;
				rdSinceMs = now;
			}
			if (inFlight && now - sentMs > TIMEOUT_MS) {
				inFlight = false;
			}
			Why why = null;
			if (!have) {
				why = Why.JOIN;
			} else if (!sameDim) {
				why = Why.DIM;
			} else {
				double m = Math.hypot(dx, dz), t = threshold(rd), margin = slack(rd, hole) - m;
				boolean settled = now - rdSinceMs >= RD_SETTLE_MS;
				// (a smaller render distance than the field's: its hole may now show past the player's chunks; a larger one needs nothing, the
				// field has land where the game's chunks reach further)
				boolean far = m > t, edge = margin < LEAD, rdOff = fieldRd > rd;
				if (far) {
					latched = true;
					latchedFor = Why.MOVED;
				} else if ((edge || rdOff) && settled && !latched) {
					latched = true;
					latchedFor = Why.RD;
				} else if (latched && m < t / 2 && margin >= 2 * LEAD && !rdOff) {
					latched = false;
				}
				if (latched) {
					why = latchedFor;
					if (why == Why.RD && !settled) {
						why = null;
					}
				}
			}
			if (why == null || inFlight || now < blockedUntilMs || now - seenMs < JOIN_DELAY_MS) {
				return null;
			}
			long gap = why == Why.JOIN || why == Why.DIM ? NEW_GAP_MS : MIN_GAP_MS;
			return now - lastAskMs < gap ? null : why;
		}

		/** An ask went out (the gate's or a strike's): one in flight until a field comes or it is given up on. */
		public void asked(long now) {
			lastAskMs = now;
			sentMs = now;
			inFlight = true;
		}

		/** A field came: the next ask may go, and the move that made it is over. */
		public void arrived() {
			inFlight = false;
			latched = false;
		}

		/** The server refused (an empty field): nothing is asked for {@link #REFUSED_MS}. */
		public void refused(long now) {
			inFlight = false;
			blockedUntilMs = now + REFUSED_MS;
		}

		public boolean inFlight() {
			return inFlight;
		}
	}
}
