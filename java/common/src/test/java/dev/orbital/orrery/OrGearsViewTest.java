package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The wreck's gears on the client (OrGearsView) against a fake renderer: the boxes given and posed at once, posed every frame from the run's
 * clock, the clock steered by each turn, fewer boxes as a gear is put away, none, another world, and leaving.
 */
class OrGearsViewTest {
	static final double[] ANCHOR = {120.5, 70.0, -33.5};
	static final Object WORLD = new Object();

	static OrWreck.GearRun run(int k, float start) {
		return new OrWreck.GearRun(k, new float[] {4.0f * k, 1.0f, 2.0f}, new float[] {0.0f, 0.0f, 0.0f, 1.0f}, 12.0f, start);
	}

	/** {@code n} gears' worth of boxes (two each). */
	static OrNet.Gears gears(int n, float since) {
		float[] boxes = new float[n * 2 * OrRender.Box.STRIDE];
		List<OrWreck.GearRun> runs = new java.util.ArrayList<>();
		for (int g = 0; g < n; g++) {
			for (int b = 0; b < 2; b++) {
				new OrRender.Box(b, 0, 0, 1, 1, 1, 0, g).put(boxes, (g * 2 + b) * OrRender.Box.STRIDE);
			}
			runs.add(run(g, 0.5f * g));
		}
		return new OrNet.Gears(ANCHOR, boxes, runs, since);
	}

	@Test
	void theBoxesAreGivenAndPosedAtOnceAndEveryFrameFromTheRunsClock() {
		FakeOrRender r = new FakeOrRender();
		OrGearsView v = new OrGearsView(r);
		assertFalse(v.out());
		v.frame(0.016, WORLD);
		assertEquals(0, r.poseCalls, "nothing out, nothing posed");
		v.given(gears(3, 4.0f), WORLD);
		assertTrue(v.out());
		assertEquals(3, v.gears());
		assertEquals(6, r.boxCount());
		assertEquals(OrMachine.palette().blocks(), r.boxPalette.blocks());
		assertEquals(1, r.poseCalls, "posed as given");
		assertEquals(ANCHOR[0], r.poseAnchor[0]);
		assertEquals(ANCHOR[2], r.poseAnchor[2]);
		assertTrue(r.posedGroups() > 0);
		float[] at4 = r.poses.clone();
		for (int i = 0; i < 30; i++) {
			v.frame(0.0167, WORLD);
		}
		assertEquals(31, r.poseCalls, "a pose each frame");
		assertEquals(4.0f + 30 * 0.0167f, v.since(), 1e-4);
		assertFalse(java.util.Arrays.equals(at4, r.poses), "the gears have turned");
		float[] expect = OrWreck.poses(List.of(run(0, 0.0f), run(1, 0.5f), run(2, 1.0f)), v.since());
		assertTrue(java.util.Arrays.equals(expect, r.poses), "posed as the server's own function has them at that clock");
		assertEquals(1, r.boxCalls, "the boxes were given once");
	}

	@Test
	void theTurnSetsTheClockRightAndASmallDifferenceIsSteeredNotSnapped() {
		FakeOrRender r = new FakeOrRender();
		OrGearsView v = new OrGearsView(r);
		v.turn(9.0f);
		assertEquals(0.0f, v.since(), "no boxes out: no clock");
		v.given(gears(1, 2.0f), WORLD);
		v.turn(2.04f);
		assertEquals(2.0f + 0.25f * 0.04f, v.since(), 1e-5, "steered a quarter of the way");
		v.turn(5.0f);
		assertEquals(5.0f, v.since(), 0.0f, "a long way off: taken whole");
		v.frame(0.0, WORLD);
		assertEquals(5.0f, v.since(), 0.0f, "a paused game's frame (no length) leaves the clock");
	}

	@Test
	void fewerBoxesWhenAGearIsPutAwayThenNone() {
		FakeOrRender r = new FakeOrRender();
		OrGearsView v = new OrGearsView(r);
		v.given(gears(4, 10.0f), WORLD);
		assertEquals(8, r.boxCount());
		v.given(gears(3, 10.5f), WORLD);
		assertEquals(6, r.boxCount());
		assertEquals(3, v.gears());
		assertEquals(10.5f, v.since(), 0.0f, "given again whole: the clock as the packet says");
		v.given(gears(1, 11.0f), WORLD);
		assertEquals(2, r.boxCount());
		v.given(OrNet.Gears.none(ANCHOR), WORLD);
		assertFalse(v.out());
		assertEquals(0, r.boxCount(), "put away");
		assertEquals(0, r.posedGroups());
		int calls = r.calls.size();
		v.frame(0.016, WORLD);
		v.turn(12.0f);
		assertEquals(calls, r.calls.size(), "nothing after: no poses, no clock");
	}

	@Test
	void aPacketSayingNoneWhileNoneAreOutTouchesNothingOfWhatTheRendererHolds() {
		// (the previous wreck ended as another strike began: the strike's own machine boxes are what the renderer holds, not the gears')
		FakeOrRender r = new FakeOrRender();
		r.setBoxes(OrMachine.palette(), new float[OrRender.Box.STRIDE * 5]);
		int calls = r.calls.size();
		OrGearsView v = new OrGearsView(r);
		v.given(OrNet.Gears.none(ANCHOR), WORLD);
		assertEquals(calls, r.calls.size());
		assertEquals(5, r.boxCount());
	}

	@Test
	void anotherWorldPutsThemAwayAndLeavingForgetsThem() {
		FakeOrRender r = new FakeOrRender();
		OrGearsView v = new OrGearsView(r);
		v.given(gears(2, 3.0f), WORLD);
		Object other = new Object();
		v.frame(0.016, other);
		assertFalse(v.out(), "the dimension changed: gone");
		assertEquals(0, r.boxCount());
		assertEquals(0, r.posedGroups());
		// (given in a world, then the player leaves: the owner clears the renderer and forgets)
		v.given(gears(2, 3.0f), WORLD);
		v.clear();
		assertFalse(v.out());
		int calls = r.calls.size();
		v.frame(0.016, WORLD);
		assertEquals(calls, r.calls.size(), "forgotten: no more poses");
		// (and the world gone altogether: no level)
		v.given(gears(1, 1.0f), WORLD);
		v.frame(0.016, null);
		assertFalse(v.out());
		assertEquals(0, r.boxCount());
	}

	@Test
	void theyOutliveTheStrike() {
		// (nothing of a strike's end reaches the view: only the packet, a world, leaving or another strike clears it)
		FakeOrRender r = new FakeOrRender();
		OrGearsView v = new OrGearsView(r);
		v.given(gears(2, 40.0f), WORLD);
		for (int i = 0; i < 1200; i++) {
			v.frame(0.0167, WORLD);
		}
		assertTrue(v.out(), "20 s of frames on");
		assertTrue(r.posedGroups() > 0);
	}
}
