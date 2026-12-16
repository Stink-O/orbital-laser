package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * [stop pacing] PacedRelease: a stopped strike's land let go FORCE_A_TICK chunks a tick, in its order, every kind held on each chunk, and
 * nothing left over whatever comes between (a strike fired over the same land, a second stop, the server stopping). The hold counting is
 * StrikeLand's (a ticket made at a chunk's first hold, gone at its last), played here on a plain map.
 */
class PacedReleaseTest {
	/** StrikeLand's counting by kind, with the tickets made and removed recorded. */
	private static final class Holds {
		final Long2IntOpenHashMap[] counts = {new Long2IntOpenHashMap(), new Long2IntOpenHashMap(), new Long2IntOpenHashMap(), new Long2IntOpenHashMap()};
		int made, removed;

		void hold(byte kind, long k) {
			if (counts[kind].addTo(k, 1) == 0) {
				made++;
			}
		}

		void letGo(byte kind, long k) {
			int was = counts[kind].addTo(k, -1);
			assertTrue(was >= 1, "a hold given back that was never held: kind " + kind + " chunk " + k);
			if (was <= 1) {
				counts[kind].remove(k);
				removed++;
			}
		}

		int tickets() {
			int n = 0;
			for (var c : counts) {
				n += c.size();
			}
			return n;
		}
	}

	/** A strike's land: `n` chunks, each held FORCED and, every third, SIM too (as StrikeLand's sets are). */
	private static long[][] strike(Holds h, int n, int from) {
		long[] keys = new long[n];
		long[] masks = new long[n];
		for (int i = 0; i < n; i++) {
			long k = from + i;
			keys[i] = k;
			h.hold((byte) 0, k);
			masks[i] = 1;
			if (i % 3 == 0) {
				h.hold((byte) 3, k);
				masks[i] |= 1 << 3;
			}
		}
		return new long[][] {keys, masks};
	}

	private static void stop(PacedRelease r, long[][] s) {
		byte[] m = new byte[s[1].length];
		for (int i = 0; i < m.length; i++) {
			m[i] = (byte) s[1][i];
		}
		r.add(s[0], m);
	}

	@Test
	void letsGoAtTheRateInOrderEveryKind() {
		PacedRelease r = new PacedRelease();
		List<long[]> seen = new ArrayList<>();
		r.add(new long[] {5, 1, 9}, new byte[] {1, 1 | 8, 4});
		r.add(new long[] {7}, new byte[] {2});
		assertEquals(4, r.size());
		assertEquals(5, r.holds());
		assertEquals(2, r.drain(2, (kind, k) -> seen.add(new long[] {k, kind})));
		// (in the order given: 5 forced, then 1 forced and sim)
		assertEquals(3, seen.size());
		assertEquals(5, seen.get(0)[0]);
		assertEquals(1, seen.get(1)[0]);
		assertEquals(0, seen.get(1)[1]);
		assertEquals(1, seen.get(2)[0]);
		assertEquals(3, seen.get(2)[1]);
		assertEquals(2, r.size());
		assertEquals(2, r.holds());
		// (across batches in one tick)
		assertEquals(2, r.drain(64, (kind, k) -> seen.add(new long[] {k, kind})));
		assertEquals(9, seen.get(3)[0]);
		assertEquals(2, seen.get(3)[1]);
		assertEquals(7, seen.get(4)[0]);
		assertEquals(1, seen.get(4)[1]);
		assertTrue(r.isEmpty());
		assertEquals(0, r.holds());
		assertEquals(0, r.drain(64, (kind, k) -> seen.add(new long[] {k, kind})));
	}

	@Test
	void aBigStopTakesItsTicks() {
		Holds h = new Holds();
		PacedRelease r = new PacedRelease();
		stop(r, strike(h, 4000, 0));
		int ticks = 0;
		while (!r.isEmpty()) {
			int before = h.removed;
			int n = r.drain(StrikeLand.FORCE_A_TICK, h::letGo);
			assertTrue(n <= StrikeLand.FORCE_A_TICK);
			// (never more than FORCE_A_TICK chunks' tickets a tick, a chunk's kinds together)
			assertTrue(h.removed - before <= 2 * StrikeLand.FORCE_A_TICK);
			ticks++;
		}
		assertEquals((4000 + StrikeLand.FORCE_A_TICK - 1) / StrikeLand.FORCE_A_TICK, ticks);
		assertEquals(0, h.tickets());
		assertEquals(h.made, h.removed);
	}

	@Test
	void aStrikeFiredOverTheLandBeingLetGoKeepsItsTicketsThenAllGo() {
		Holds h = new Holds();
		PacedRelease r = new PacedRelease();
		stop(r, strike(h, 1000, 0));
		r.drain(StrikeLand.FORCE_A_TICK, h::letGo);
		// (a new strike over half the same land, made while the first's is still going: it shares the tickets left)
		long[][] second = strike(h, 1000, 500);
		int madeBefore = h.made;
		while (!r.isEmpty()) {
			r.drain(StrikeLand.FORCE_A_TICK, h::letGo);
		}
		// (its land still all held: every chunk of it has its ticket)
		for (long k : second[0]) {
			assertTrue(h.counts[0].get(k) == 1, "chunk " + k + " of the strike on lost its ticket");
		}
		assertEquals(madeBefore, h.made);
		// (then it is stopped too, and a third stop of nothing comes while it goes; then the server stops)
		stop(r, second);
		r.add(new long[0], new byte[0]);
		r.drain(StrikeLand.FORCE_A_TICK, h::letGo);
		assertTrue(h.tickets() > 0);
		r.drainAll(h::letGo);
		assertTrue(r.isEmpty());
		assertEquals(0, h.tickets());
		assertEquals(h.made, h.removed);
	}

	@Test
	void twoStopsOverTheSameLandEachGiveBackTheirOwn() {
		Holds h = new Holds();
		PacedRelease r = new PacedRelease();
		long[][] a = strike(h, 300, 0), b = strike(h, 300, 100);
		stop(r, a);
		stop(r, b);
		while (!r.isEmpty()) {
			r.drain(StrikeLand.FORCE_A_TICK, h::letGo);
		}
		assertEquals(0, h.tickets());
		assertEquals(h.made, h.removed);
	}
}
