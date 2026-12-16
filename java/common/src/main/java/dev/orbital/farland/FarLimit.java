package dev.orbital.farland;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * What keeps FAR LAND: ALWAYS from swamping a server (the server side of FarFollow, plain Java, FarFollowTest): one field in flight a
 * player, {@link #GAP_NS} between a player's asks, and at most `cap` fields being made for followers at once on the whole server (a
 * field a second player shares, made for the same place, costs nothing more and is not counted again). A field takes seconds of the
 * generator's time on the server's worker threads (FarLandServer), which a hundred walkers would otherwise queue up for good. Not
 * thread-safe: the server thread's.
 */
public final class FarLimit {
	/** The least between two asks of a follower; the client's own gap (FarFollow.Gate.NEW_GAP_MS) is longer, so it never meets it. */
	public static final long GAP_NS = 4_000_000_000L;

	public enum Verdict {
		/** Make (or join) the field. */
		OK,
		/** This player asked less than GAP_NS ago: dropped without an answer. */
		TOO_SOON,
		/** This player already has a field in flight: dropped without an answer. */
		BUSY,
		/** The server is making `cap` fields for followers: refused (the client leaves it a while). */
		CAPPED
	}

	private final long gapNs;
	private final Map<UUID, Long> last = new HashMap<>();

	public FarLimit(long gapNs) {
		this.gapNs = gapNs;
	}

	/**
	 * Whether `player` may have a follower's field made now (the ask is then {@link #took}).
	 *
	 * @param playerHasField the player has a field being made already
	 * @param joinsOne the field they ask for is one being made already (shared: it costs nothing more)
	 * @param followFields how many fields for followers are being made now
	 * @param cap the most at once on the server (0: no cap)
	 */
	public Verdict check(UUID player, long nowNs, boolean playerHasField, boolean joinsOne, int followFields, int cap) {
		Long l = last.get(player);
		if (l != null && nowNs - l < gapNs) {
			return Verdict.TOO_SOON;
		}
		if (playerHasField) {
			return Verdict.BUSY;
		}
		if (!joinsOne && cap > 0 && followFields >= cap) {
			return Verdict.CAPPED;
		}
		return Verdict.OK;
	}

	/** `player`'s ask was taken (made or joined). */
	public void took(UUID player, long nowNs) {
		last.put(player, nowNs);
	}

	/** The player left. */
	public void forget(UUID player) {
		last.remove(player);
	}

	/** Everyone forgotten (the server stopped). */
	public void clear() {
		last.clear();
	}

	public int tracked() {
		return last.size();
	}
}
