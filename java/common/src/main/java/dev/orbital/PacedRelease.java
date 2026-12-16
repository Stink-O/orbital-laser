package dev.orbital;

/**
 * [stop pacing] The chunk tickets of stopped strikes, let go a few chunks a tick rather than all at once (StrikeLand.releaseAll(true),
 * StrikeLand.releaseTick). Until 2026-12-12 `/orbital stop` let go every ticket a strike held in one tick: thousands on the big lasers,
 * and with more than 2,000 chunks waiting to unload vanilla's ChunkMap.processUnloads ignores its time budget and saves them all in that
 * tick (a Supervolcano stopped at 40 s: a 1,108 ms server tick). A strike that ends by itself lets its land go FORCE_A_TICK chunks a tick
 * (StrikeLand.releaseSome); a stopped one now does the same, through this.
 *
 * <p>Plain Java (PacedReleaseTest): a queue of batches, one a stopped strike, each its chunks in the order they go and, for each, the
 * kinds of hold it had there (a bit a kind). The holds' counts stay where they were until a chunk's turn comes, so a strike fired over
 * the same land meanwhile shares the ticket as it would with a strike still on, and the ticket goes only when the last lets go.
 */
final class PacedRelease {
	/** What letting go of one hold is (StrikeLand.letGoHeld). */
	interface LetGo {
		void letGo(byte kind, long chunk);
	}

	private static final class Batch {
		final long[] keys;
		final byte[] kinds;
		int at;

		Batch(long[] keys, byte[] kinds) {
			this.keys = keys;
			this.kinds = kinds;
		}
	}

	private final java.util.ArrayDeque<Batch> batches = new java.util.ArrayDeque<>();
	private int left;
	/** Holds still to give back (a chunk held two ways counts two). */
	private int holds;

	/** A stopped strike's chunks (in the order they are to go) and the kinds held on each (bit `1 << kind`). */
	void add(long[] keys, byte[] kinds) {
		if (keys.length != kinds.length) {
			throw new IllegalArgumentException("keys and kinds differ in length");
		}
		if (keys.length == 0) {
			return;
		}
		batches.add(new Batch(keys, kinds));
		left += keys.length;
		for (byte m : kinds) {
			holds += Integer.bitCount(m & 0xff);
		}
	}

	/** Up to `chunks` chunks let go, oldest batch first, every kind held on each; how many were. */
	int drain(int chunks, LetGo g) {
		int n = 0;
		while (n < chunks && !batches.isEmpty()) {
			Batch b = batches.peek();
			long k = b.keys[b.at];
			byte m = b.kinds[b.at];
			b.at++;
			left--;
			holds -= Integer.bitCount(m & 0xff);
			if (b.at >= b.keys.length) {
				batches.poll();
			}
			for (byte kind = 0; kind < 8; kind++) {
				if ((m & (1 << kind)) != 0) {
					g.letGo(kind, k);
				}
			}
			n++;
		}
		return n;
	}

	/** Everything let go now (the server stopping). */
	int drainAll(LetGo g) {
		return drain(Integer.MAX_VALUE, g);
	}

	/** Chunks still to go. */
	int size() {
		return left;
	}

	/** Holds still to give back: a chunk's every kind counted. */
	int holds() {
		return holds;
	}

	boolean isEmpty() {
		return left == 0;
	}
}
