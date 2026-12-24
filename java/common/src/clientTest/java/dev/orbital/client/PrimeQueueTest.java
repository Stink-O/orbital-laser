package dev.orbital.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** PrimeQueue: the order programs are primed in, and that only those of a primer that ended normally count as primed. */
class PrimeQueueTest {
	private static PrimeQueue.Program p(String pass, String key) {
		return new PrimeQueue.Program("orbitallaser:pipeline/" + pass + "_post", key, pass);
	}

	private static PrimeQueue of(PrimeQueue.Program... all) {
		PrimeQueue q = new PrimeQueue();
		for (PrimeQueue.Program x : all) {
			q.add(x);
		}
		return q;
	}

	private static List<String> keys(List<PrimeQueue.Program> l) {
		return l.stream().map(PrimeQueue.Program::key).toList();
	}

	@Test
	void theChosenLaserFirstThenAsTheyCame() {
		PrimeQueue q = of(p("nuke", "n"), p("rod", "r1"), p("rod", "r2"), p("fold", "f"));
		StringBuilder order = new StringBuilder();
		for (PrimeQueue.Program x; (x = q.next("rod")) != null; ) {
			order.append(x.key()).append(' ');
			q.drawn(10L);
		}
		assertEquals("r1 r2 n f ", order.toString());
	}

	@Test
	void primedOnlyOnceSavedAndNeverTwice() {
		PrimeQueue q = of(p("rod", "r"), p("nuke", "n"));
		q.next("rod");
		assertTrue(q.saved().isEmpty(), "under way is not drawn");
		q.drawn(10L);
		q.add(p("rod", "r")); // (the game has it too)
		assertEquals("n", q.next("rod").key());
		q.skipped();
		assertEquals(List.of("r"), keys(q.saved()));
		assertTrue(q.saved().isEmpty());
		assertFalse(q.waits());
		q.add(p("rod", "r"));
		q.add(p("nuke", "n"));
		assertNull(q.next("rod"), "neither the primed nor the one left out comes again");
	}

	@Test
	void anEndedPrimersWorkIsDoneAgainFirst() {
		PrimeQueue q = of(p("a", "a"), p("b", "b"), p("c", "c"));
		q.next("");
		q.drawn(10L);
		q.next("");
		q.lost(false);
		assertTrue(q.saved().isEmpty());
		for (String key : new String[] {"a", "b", "c"}) {
			assertEquals(key, q.next("").key());
			q.drawn(10L);
		}
	}

	@Test
	void aProgramThePrimerDiesOnIsLeftOutAndTwoDeathsEndIt() {
		PrimeQueue q = of(p("a", "a"), p("b", "b"), p("c", "c"), p("d", "d"));
		q.next("");
		q.drawn(10L);
		q.next("");
		q.lost(true);
		assertEquals("a", q.next("").key());
		q.drawn(10L);
		assertEquals("c", q.next("").key(), "not b again");
		q.lost(true);
		assertNull(q.next(""));
		q.add(p("e", "e"));
		assertNull(q.next(""));
	}

	@Test
	void aBatchIsFullByNumberOrByTime() {
		PrimeQueue q = new PrimeQueue();
		for (int i = 0; i < PrimeQueue.BATCH; i++) {
			assertFalse(q.full());
			q.add(p("a", "k" + i));
			q.next("");
			q.drawn(1L);
		}
		assertTrue(q.full());
		q.saved();
		assertFalse(q.full());
		q.add(p("a", "slow"));
		q.next("");
		q.drawn(PrimeQueue.BATCH_MS);
		assertTrue(q.full());
	}
}
