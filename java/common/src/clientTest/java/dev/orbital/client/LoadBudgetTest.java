package dev.orbital.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * LoadBudget gives one heavy hand-over a frame, whatever the number of ticks in it: the owner's 0.6.0 log had two programs taken in one
 * moment (187 + 144 ms), the catch-up ticks after a long frame each taking one under the old budget of one a tick.
 */
class LoadBudgetTest {
	@Test
	void oneAFrameHoweverManyTicks() {
		LoadBudget.frameEnd(); // (frames are being drawn)
		LoadBudget.tick();
		assertTrue(LoadBudget.take("binary a"));
		// (the catch-up ticks of the same frame)
		for (int i = 0; i < 9; i++) {
			LoadBudget.tick();
			assertFalse(LoadBudget.take("binary b"), "a second program in the same frame");
		}
		// (the frame's first draw waits too)
		assertFalse(LoadBudget.free());
		LoadBudget.frameEnd();
		LoadBudget.tick();
		assertTrue(LoadBudget.take("finish a"));
		LoadBudget.frameEnd();
		// (a frame with no tick: its first draw has the hand-over)
		assertTrue(LoadBudget.free());
		assertTrue(LoadBudget.takeForDraw("first draw a"));
		LoadBudget.tick(); // (the next frame's ticks: that one was the last frame's)
		assertFalse(LoadBudget.take("binary c"), "the first draw's frame is not over until frameEnd");
		LoadBudget.frameEnd();
		assertTrue(LoadBudget.take("binary c"));
	}

	@Test
	void eachTickIsAFrameWhenNothingIsDrawn() throws InterruptedException {
		LoadBudget.frameEnd();
		Thread.sleep(300L); // (no frame for longer than NO_FRAMES_NS: no world drawn)
		LoadBudget.tick();
		assertTrue(LoadBudget.take("binary a"));
		LoadBudget.tick();
		assertTrue(LoadBudget.take("binary b"));
	}
}
