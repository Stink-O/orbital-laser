package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** OrCopySched (job W2): who is owed which chunk of the saved copy, in what order, and again when it changes. */
class OrCopySchedTest {
	private static final double PX = 100.5, PZ = 100.5;

	private static OrCopySched<String> sched() {
		return new OrCopySched<>(OrCopyPlan.initial(PX, PZ));
	}

	private static long drain(OrCopySched<String> s, String v, int perTick, Set<Long> out) {
		long ticks = 0;
		while (s.owed(v) > 0) {
			for (long k : s.take(v, perTick)) {
				out.add(k);
				s.sent(v, k, s.version(k));
			}
			ticks++;
		}
		return ticks;
	}

	@Test
	void aViewerWhoHasNothingIsOwedTheWholeInitialSetAndGetsItAtTheBudget() {
		var s = sched();
		int n = OrCopyPlan.initial(PX, PZ).length;
		s.review("a", k -> false, 100.0, 100.0);
		assertEquals(n, s.owed("a"));
		Set<Long> got = new HashSet<>();
		long ticks = drain(s, "a", 8, got);
		assertEquals(n, got.size());
		assertEquals((n + 7) / 8, ticks, "at most eight a tick");
		assertEquals(0, s.owed("a"));
		assertEquals(n, s.held("a"));
		// a second look finds nothing owed
		s.review("a", k -> false, 100.0, 100.0);
		assertEquals(0, s.owed("a"));
	}

	@Test
	void theNearestToTheViewerGoFirst() {
		var s = sched();
		s.review("a", k -> false, PX + 300.0, PZ);
		long first = s.take("a", 1)[0];
		double d0 = Math.hypot(OrCopyPlan.keyX(first) * 16.0 + 8.0 - (PX + 300.0), OrCopyPlan.keyZ(first) * 16.0 + 8.0 - PZ);
		for (long k : OrCopyPlan.initial(PX, PZ)) {
			double d = Math.hypot(OrCopyPlan.keyX(k) * 16.0 + 8.0 - (PX + 300.0), OrCopyPlan.keyZ(k) * 16.0 + 8.0 - PZ);
			assertTrue(d >= d0 - 1e-9);
		}
	}

	@Test
	void chunksTheViewerHasForRealAreNotOwedAndTheOthersAre() {
		var s = sched();
		long[] set = OrCopyPlan.initial(PX, PZ);
		Set<Long> real = new HashSet<>();
		for (int i = 0; i < set.length; i += 2) {
			real.add(set[i]);
		}
		s.review("a", real::contains, 100.0, 100.0);
		assertEquals(set.length - real.size(), s.owed("a"));
	}

	@Test
	void aChangedChunkIsSentAgainToThoseWhoHoldItOnly() {
		var s = sched();
		s.review("a", k -> false, 0, 0);
		s.review("b", k -> false, 0, 0);
		drain(s, "a", 50, new HashSet<>());
		long key = OrCopyPlan.initial(PX, PZ)[3];
		s.changed(key, PX, PZ);
		assertEquals(2, s.version(key));
		s.review("a", k -> false, 0, 0);
		s.review("b", k -> false, 0, 0);
		assertEquals(1, s.owed("a"), "a holds version 1 of it");
		assertEquals(OrCopyPlan.initial(PX, PZ).length, s.owed("b"), "b was never sent anything: it is owed all of them, once");
		long got = s.take("a", 5)[0];
		assertEquals(key, got);
		s.sent("a", got, s.version(got));
		assertEquals(2, s.sentVersion("a", key));
		s.review("a", k -> false, 0, 0);
		assertEquals(0, s.owed("a"));
		// a change before the chunk went out: one send, at the newer version
		s.changed(key, PX, PZ);
		s.changed(key, PX, PZ);
		s.review("a", k -> false, 0, 0);
		assertEquals(1, s.owed("a"));
		assertEquals(4, s.version(key));
	}

	@Test
	void aChunkBeyondTheDiscIsOwedOnlyOnceItChanges() {
		var s = sched();
		int tx = (int) Math.floor(PX / 16.0), tz = (int) Math.floor(PZ / 16.0);
		long far = OrCopyPlan.key(tx + 9, tz);
		assertFalse(OrCopyPlan.isInitial(tx + 9, tz, PX, PZ));
		s.review("a", k -> false, 0, 0);
		drain(s, "a", 50, new HashSet<>());
		s.review("a", k -> false, 0, 0);
		assertEquals(0, s.owed("a"));
		s.changed(far, PX, PZ);
		s.review("a", k -> false, 0, 0);
		assertEquals(1, s.owed("a"));
		assertEquals(far, s.take("a", 1)[0]);
		s.sent("a", far, s.version(far));
		// one that the copy does not cover is never taken in
		s.changed(OrCopyPlan.key(tx + 40, tz), PX, PZ);
		s.review("a", k -> false, 0, 0);
		assertEquals(0, s.owed("a"));
	}

	@Test
	void aViewerWhoWalksIsOwedAChunkWhenItLeavesTheirViewAndForgottenWhileItIsIn() {
		var s = sched();
		long key = OrCopyPlan.initial(PX, PZ)[0];
		Set<Long> inView = new HashSet<>();
		s.review("a", inView::contains, 0, 0);
		drain(s, "a", 500, new HashSet<>());
		assertEquals(OrCopyPlan.initial(PX, PZ).length, s.held("a"));
		// the chunk comes into their view: the copy is dropped for them
		inView.add(key);
		s.review("a", inView::contains, 0, 0);
		assertEquals(OrCopyPlan.initial(PX, PZ).length - 1, s.held("a"));
		assertEquals(0, s.owed("a"));
		// ... changes while they have it for real, then leaves their view: owed again, at the newer version
		s.changed(key, PX, PZ);
		inView.clear();
		s.review("a", inView::contains, 0, 0);
		assertEquals(1, s.owed("a"));
		assertEquals(key, s.take("a", 1)[0]);
	}

	@Test
	void aViewerWhoJoinsLateIsOwedEverythingAtTheNewestVersionsAndAnotherIsUntouched() {
		var s = sched();
		s.review("a", k -> false, 0, 0);
		drain(s, "a", 500, new HashSet<>());
		long key = OrCopyPlan.initial(PX, PZ)[5];
		s.changed(key, PX, PZ);
		s.review("late", k -> false, 0, 0);
		assertEquals(OrCopyPlan.initial(PX, PZ).length, s.owed("late"));
		assertEquals(0, s.owed("a"), "a is owed only once it looks again");
		s.forget("late");
		assertEquals(0, s.owed("late"));
	}

	@Test
	void aChunkThatCannotBeBuiltYetIsTriedAgainLast() {
		var s = sched();
		s.review("a", k -> false, 0, 0);
		long[] first = s.take("a", 2);
		s.retry("a", first[0]);
		int n = OrCopyPlan.initial(PX, PZ).length;
		assertEquals(n - 1, s.owed("a"));
		long[] rest = s.take("a", n);
		assertEquals(first[0], rest[rest.length - 1], "last");
		assertEquals(0, s.owed("a"));
	}

	@Test
	void aChangedChunkIsHeldBackForTheGapAndThenOwed() {
		var s = sched();
		long key = OrCopyPlan.initial(PX, PZ)[7];
		s.review("a", k -> false, 0, 0, 100, 60);
		long[] all = s.take("a", 1000);
		for (long k : all) {
			s.sent("a", k, s.version(k), 100);
		}
		s.changed(key, PX, PZ);
		s.review("a", k -> false, 0, 0, 130, 60);
		assertEquals(0, s.owed("a"), "sent 30 ticks ago: held back");
		s.changed(key, PX, PZ);
		s.review("a", k -> false, 0, 0, 159, 60);
		assertEquals(0, s.owed("a"));
		s.review("a", k -> false, 0, 0, 160, 60);
		assertEquals(1, s.owed("a"), "60 ticks on: owed, at the newest version");
		assertEquals(3, s.version(key));
		s.take("a", 1);
		s.sent("a", key, 3, 160);
		// no gap (the swap's hold, the tail): at once
		s.changed(key, PX, PZ);
		s.review("a", k -> false, 0, 0, 161, 0);
		assertEquals(1, s.owed("a"));
	}
}
