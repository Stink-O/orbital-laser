package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * The rider's view (OrRide) against the islands themselves: the offset nothing as the ride begins, the picture continuous from frame
 * to frame at uneven frame lengths, no jump where the server hands the player over (at the swap, with the block's lift it puts them
 * at; where they go over an edge) and the view the player's own at once where a ride is stopped.
 */
class OrRideTest {
	static final int[] BLOCK = {10, 64, -3};
	static final float SEED = 37.0f;
	static final float EYE = 1.62f;
	static final float SWAP = OrGeo.OR_T_SWAP;

	/** A place on island {@code want} (or any ring island when negative): scanned for, so no island's number is assumed. */
	static double[] placeOn(int want) {
		for (double r = 8; r < 80; r += 3) {
			for (double a = 0; a < 6.28; a += 0.17) {
				double[] me = {BLOCK[0] + 0.5 + r * Math.cos(a), 66.0, BLOCK[2] + 0.5 + r * Math.sin(a)};
				int rider = OrGeo.of(BLOCK, me, SEED, true).rider;
				if (rider >= 0 && (want < 0 ? rider >= 7 : rider == want)) {
					return me;
				}
			}
		}
		throw new AssertionError("no place on island " + want);
	}

	static OrGeo geo(double[] me) {
		return OrGeo.of(BLOCK, me, SEED, true);
	}

	/** Frame clocks as a loaded game gives them: lengths of 16, 33 and 50 ms in a seeded order. */
	static List<Float> clocks(float from, float to, long seed) {
		Random rnd = new Random(seed);
		List<Float> out = new ArrayList<>();
		float[] len = {0.0167f, 0.0333f, 0.05f};
		for (float t = from; t < to; t += len[rnd.nextInt(3)]) {
			out.add(t);
		}
		return out;
	}

	static double dist(double[] a, double[] b) {
		return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
	}

	static double[] cam(double[] feet, double[] off) {
		return new double[] {feet[0] + off[0], feet[1] + EYE + off[1], feet[2] + off[2]};
	}

	/** The camera against the island: the feet, plus the eye as the island's turn gives it (what stays still when the picture follows). */
	static double[] local(OrGeo g, int island, float at, double[] feet) {
		float[] rel = g.rel(feet);
		float[] e = OrQuat.rot(OrQuat.conj(g.pose(island, at).q()), new float[] {0.0f, EYE, 0.0f});
		return new double[] {rel[0] + e[0], rel[1] + e[1], rel[2] + e[2]};
	}

	@Test
	void theOffsetIsNothingAsTheRideBeginsOnEveryIsland() {
		int checked = 0;
		boolean[] seen = new boolean[OrGeo.OR_N];
		for (double r = 5; r < 80; r += 2.5) {
			for (double a = 0; a < 6.28; a += 0.23) {
				double[] me = {BLOCK[0] + 0.5 + r * Math.cos(a), 66.0, BLOCK[2] + 0.5 + r * Math.sin(a)};
				OrGeo g = geo(me);
				if (g.rider < 0) {
					continue;
				}
				seen[g.rider] = true;
				OrRide ride = new OrRide();
				ride.ride(g.rider);
				// (the ride begins as the strike's first tick plays; nothing has moved before the first shudder)
				for (float t = 0.0f; t < OrGeo.OR_T_SHUDDER - 0.05f; t += 0.0167f) {
					double[] o = ride.frame(g, t, me, 0.0167);
					assertTrue(Math.abs(o[0]) < 0.01 && Math.abs(o[1]) < 0.01 && Math.abs(o[2]) < 0.01, "island " + g.rider + " at " + t + ": " + java.util.Arrays.toString(o));
				}
				checked++;
			}
		}
		int islands = 0;
		for (boolean b : seen) {
			islands += b ? 1 : 0;
		}
		assertTrue(islands >= 12, "the scan reached " + islands + " islands");
		System.out.println("OrRideTest: the offset is under 0.01 before the first shudder for " + checked + " riders on " + islands + " islands");
	}

	@Test
	void theViewIsContinuousAgainstTheIslandFromFrameToFrameAtUnevenFrameLengths() {
		double worst = 0.0, worstWorld = 0.0;
		int n = 0;
		for (int want : new int[] {0, -1, 9, 14}) {
			double[] me = placeOn(want);
			OrGeo g = geo(me);
			OrRide ride = new OrRide();
			ride.ride(g.rider);
			double[] prev = null;
			double[] prevWorld = null;
			float prevAt = 0;
			for (float t : clocks(0.0f, SWAP - 0.05f, 11L + want)) {
				float at = Math.min(t, SWAP);
				double[] o = ride.frame(g, at, me, prev == null ? 0.0 : at - prevAt);
				double[] l = local(g, g.rider, at, me);
				double[] w = cam(me, o);
				if (prev != null) {
					// (the camera against the island: the feet's, moved only by how the island's turn takes the eye round them)
					worst = Math.max(worst, dist(l, prev));
					// (and in the world: as fast as the island, no more; a jump would show here as a speed)
					worstWorld = Math.max(worstWorld, dist(w, prevWorld) / (at - prevAt));
				}
				prev = l;
				prevWorld = w;
				prevAt = at;
				n++;
			}
		}
		System.out.println("OrRideTest: " + n + " frames, the camera moves against the island at most " + worst + " blocks a frame (its eye turned by the island's tilt); fastest in the world " + worstWorld + " blocks/s");
		assertTrue(worst < 0.06, "the view jumped against the island: " + worst);
	}

	/** The clocks a real client's frames had (a vanilla run of OrRideClientTest: a 60 fps limit, the 16 to 64 ms frames of a loaded game, some clocks twice). */
	private static List<Float> recorded(String window) throws java.io.IOException {
		try (var in = OrRideTest.class.getResourceAsStream("/orrery/ride-clocks.txt")) {
			for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\n")) {
				if (line.startsWith(window + " ")) {
					List<Float> out = new ArrayList<>();
					for (String t : line.substring(window.length() + 1).trim().split(" ")) {
						out.add(Float.parseFloat(t));
					}
					return out;
				}
			}
		}
		throw new AssertionError("no window " + window);
	}

	@Test
	void aRecordedRunsClocksAtTheStartAndTheSwapGiveNoJump() throws java.io.IOException {
		// (the real run's place: the player 60 from the target, the golden's seed there; the geo here has no facts, so the rest pose is the plan's guess,
		// but the clocks, the frame lengths and the order of things are the real ones)
		int[] block = {0, 63, 0};
		double[] me = {-59.5, 67.0, 0.5};
		OrGeo g = OrGeo.of(block, me, 63.0f, true);
		assertTrue(g.rider >= 0, "on an island");
		OrRide ride = new OrRide();
		ride.ride(g.rider);
		List<Float> start = recorded("START");
		double prevT = Double.NaN;
		double worst = 0.0;
		for (float t : start) {
			double[] o = ride.frame(g, Math.min(t, SWAP), me, Double.isNaN(prevT) ? 0.0 : t - prevT);
			worst = Math.max(worst, Math.max(Math.abs(o[0]), Math.max(Math.abs(o[1]), Math.abs(o[2]))));
			prevT = t;
		}
		assertTrue(worst < 0.01, "the first " + start.size() + " frames: the offset " + worst);
		System.out.println("OrRideTest: the recorded run's first " + start.size() + " frames: the offset at most " + worst + " blocks");
		// (to the swap: the same clock sequence as the real run's, then the server's move in the frame the real run's was in)
		OrRide late = new OrRide();
		late.ride(g.rider);
		for (float t : clocks(SWAP - 2.0f, 36.9f, 2L)) {
			late.frame(g, t, me, 0.0167);
		}
		List<Float> swap = recorded("SWAP");
		double[] feet = me.clone();
		double[] prevCam = null;
		double restY = 0.0, worstCut = 0.0, worstAfter = 0.0, vy = 0.0;
		prevT = Double.NaN;
		boolean cut = false;
		for (float t : swap) {
			double dt = Double.isNaN(prevT) ? 0.0 : Math.max(0.0, t - prevT);
			boolean handover = !cut && t >= 37.85f;
			if (handover) {
				late.over();
				feet = moveAtSwap(g, feet, t, 1.0);
				cut = true;
			} else if (cut) {
				vy = (vy - 32.0 * dt) * Math.pow(0.98, 20.0 * dt);
				feet[1] = Math.max(restY, feet[1] + vy * dt);
			}
			double[] o = late.frame(g, Math.min(t, SWAP), feet, dt);
			if (!cut) {
				restY = feet[1] + o[1];
			}
			double[] c = cam(feet, o);
			if (prevCam != null) {
				if (handover) {
					worstCut = Math.max(worstCut, dist(c, prevCam));
				} else if (cut) {
					worstAfter = Math.max(worstAfter, dist(c, prevCam));
				}
			}
			prevCam = c;
			prevT = t;
		}
		System.out.println("OrRideTest: the recorded run's " + swap.size() + " frames round the swap: the camera moves " + worstCut + " in the frame of the handover, up to " + worstAfter + " after it");
		assertTrue(worstCut < 0.01, "the handover jumped: " + worstCut);
		assertTrue(worstAfter < 0.01, "after the handover: " + worstAfter);
	}

	@Test
	void aRideBegunLateIsEasedInNotJumpedTo() {
		double[] me = placeOn(-1);
		OrGeo g = geo(me);
		OrRide ride = new OrRide();
		ride.ride(g.rider);
		double[] full = new double[3];
		float[] rel = g.rel(me);
		float[] to = g.apply(g.rider, 20.0f, rel);
		for (int i = 0; i < 3; i++) {
			full[i] = to[i] - rel[i];
		}
		assertTrue(Math.abs(full[0]) + Math.abs(full[1]) + Math.abs(full[2]) > 5.0, "the island is away by 20 s");
		double[] first = ride.frame(g, 20.0f, me, 0.0);
		assertEquals(0.0, Math.abs(first[0]) + Math.abs(first[1]) + Math.abs(first[2]), 1e-9, "nothing at the first frame");
		double[] last = first;
		double[] before = first;
		for (int k = 1; k <= 40; k++) {
			last = ride.frame(g, 20.0f, me, 0.02);
			assertTrue(Math.abs(last[0]) >= Math.abs(before[0]) - 1e-9 || Math.abs(full[0]) < 1e-6, "coming in");
			before = last;
		}
		for (int i = 0; i < 3; i++) {
			assertEquals(full[i], last[i], 1e-6, "all in after the ease");
		}
	}

	/** One handover as the server does it ({@code OrHand}): the player moved by the island's offset at the swap and a block more. */
	private static double[] moveAtSwap(OrGeo g, double[] feet, float tServer, double lift) {
		float[] rel = g.rel(feet);
		float[] to = g.apply(g.rider, tServer, rel);
		return new double[] {feet[0] + (to[0] - rel[0]), feet[1] + (to[1] - rel[1]) + lift, feet[2] + (to[2] - rel[2])};
	}

	@Test
	void theHandoverAtTheSwapHasNoJumpAndTheCameraStaysLevelWhileTheyFallTheBlock() {
		double worstCut = 0.0, worstAfter = 0.0, worstBefore = 0.0;
		int frames = 0;
		for (int want : new int[] {0, -1, 9, 14, 12}) {
			double[] me = placeOn(want);
			OrGeo g = geo(me);
			OrRide ride = new OrRide();
			ride.ride(g.rider);
			double[] feet = me.clone();
			double[] prevCam = null;
			double prevT = Double.NaN, vy = 0.0, restY = 0.0;
			boolean cut = false;
			double[] o = {0, 0, 0};
			for (float t : clocks(SWAP - 1.0f, SWAP + 0.6f, 5L + want)) {
				double dt = Double.isNaN(prevT) ? 0.0 : t - prevT;
				float at = Math.min(t, SWAP);
				boolean handover = !cut && t >= SWAP + 0.07f;
				if (handover) {
					// (the server's tick: the packet, then the move to a block over where the island rests, and the carry's end)
					ride.over();
					feet = moveAtSwap(g, feet, t, 1.0);
					cut = true;
					vy = 0.0;
				} else if (cut) {
					// (falling the block: the game's gravity and drag, to the rest pose)
					vy = (vy - 32.0 * dt) * Math.pow(0.98, 20.0 * dt);
					feet[1] += vy * dt;
					if (feet[1] <= restY) {
						feet[1] = restY;
						vy = 0.0;
					}
				}
				o = ride.frame(g, at, feet, dt);
				if (!cut) {
					restY = feet[1] + o[1];
				}
				double[] c = cam(feet, o);
				if (prevCam != null) {
					double d = dist(c, prevCam);
					if (handover) {
						worstCut = Math.max(worstCut, d);
					} else if (cut) {
						worstAfter = Math.max(worstAfter, d);
					} else {
						worstBefore = Math.max(worstBefore, d);
					}
				}
				prevCam = c;
				prevT = t;
				frames++;
			}
			// (long since landed: the camera is the player's own)
			assertEquals(0.0, Math.abs(o[0]) + Math.abs(o[1]) + Math.abs(o[2]), 1e-9, "no offset left for island " + g.rider);
			assertFalse(ride.active());
			assertEquals(restY, feet[1], 1e-9, "landed on the rest pose");
		}
		System.out.println("OrRideTest: " + frames + " frames; at the swap the camera moves " + worstCut + " blocks in the frame of the handover (before it up to " + worstBefore
				+ " a frame, the island settling), after it up to " + worstAfter + " while they fall onto the rest pose");
		assertTrue(worstCut < 0.01, "the handover jumped: " + worstCut);
		assertTrue(worstAfter < 0.01, "the view moved after the handover: " + worstAfter);
	}

	@Test
	void whereTheyGoOverAnEdgeTheyArePutWhereTheyWereSeenAndThereIsNoJump() {
		double[] me = placeOn(-1);
		OrGeo g = geo(me);
		OrRide ride = new OrRide();
		ride.ride(g.rider);
		double[] prev = null;
		float t = 12.0f;
		for (int k = 0; k < 60; k++, t += 0.0167f) {
			double[] o = ride.frame(g, t, me, 0.0167);
			prev = cam(me, o);
		}
		// (the server's put-down: the whole offset, no lift; the ride's -1 first)
		ride.over();
		double[] moved = moveAtSwap(g, me, t, 0.0);
		double[] o = ride.frame(g, t, moved, 0.0167);
		double[] c = cam(moved, o);
		// (the island moved a frame on between: that much, not a jump)
		float[] rel = g.rel(me);
		float[] a = g.apply(g.rider, t, rel), b = g.apply(g.rider, t - 0.0167f, rel);
		double motion = Math.sqrt(Math.pow(a[0] - b[0], 2) + Math.pow(a[1] - b[1], 2) + Math.pow(a[2] - b[2], 2));
		assertEquals(0.0, dist(c, prev), motion + 0.01, "no jump where they are put down");
		// (what is left is that frame's motion of the island, which eases out)
		// (its length: the island goes round now (OrRideOrbitTest), so that frame's motion is a few tenths of a block, in any direction)
		assertEquals(0.0, Math.sqrt(o[0] * o[0] + o[1] * o[1] + o[2] * o[2]), motion + 0.01, "the offset is gone with the move");
		for (int k = 0; k < 40; k++) {
			o = ride.frame(g, t, moved, 0.0167);
		}
		assertEquals(0.0, Math.abs(o[0]) + Math.abs(o[1]) + Math.abs(o[2]), 1e-9);
		assertFalse(ride.active());
	}

	@Test
	void aRideThatIsStoppedGivesTheViewBackAtOnce() {
		double[] me = placeOn(-1);
		OrGeo g = geo(me);
		OrRide ride = new OrRide();
		ride.ride(g.rider);
		double[] o = {0, 0, 0};
		for (float t = 10.0f; t < 12.0f; t += 0.0167f) {
			o = ride.frame(g, t, me, 0.0167);
		}
		assertTrue(Math.abs(o[0]) + Math.abs(o[1]) + Math.abs(o[2]) > 1.0, "the island is away");
		// (the strike stopped: -1, and no move of the player)
		ride.over();
		double[] after = ride.frame(g, 12.0f, me, 0.0167);
		assertEquals(0.0, Math.abs(after[0]) + Math.abs(after[1]) + Math.abs(after[2]), 0.0);
		assertFalse(ride.active());
		// (and one that never began, or is reset: nothing)
		OrRide none = new OrRide();
		assertFalse(none.active());
		none.over();
		assertFalse(none.active());
		ride.ride(g.rider);
		ride.reset();
		assertFalse(ride.active());
		assertEquals(0.0, ride.frame(g, 15.0f, me, 0.0167)[1], 0.0);
	}

	/**
	 * Under an Iris shader pack the islands cannot move (the world warp is off), so the client does not carry the view: it tells the ride
	 * {@code unmoved} every frame. The server's ride is the same (its word still begins and ends it), but nothing is kept of the camera
	 * when it puts the player down at the swap, and a pack switched on mid-ride leaves no offset to ease out.
	 */
	@Test
	void underAShaderPackTheViewStaysThePlayersOwnAndTheHandoverKeepsNothing() {
		double[] me = placeOn(-1);
		OrGeo g = geo(me);
		OrRide ride = new OrRide();
		ride.ride(g.rider);
		for (float t = 2.0f; t < 30.0f; t += 0.0167f) {
			ride.unmoved();
			assertEquals(0.0, Math.abs(ride.offset()[0]) + Math.abs(ride.offset()[1]) + Math.abs(ride.offset()[2]), 0.0);
		}
		assertTrue(ride.active(), "the server's word has not ended it");
		assertEquals(g.rider, ride.island());
		// (the server's word, and the player put down on the island where it lies: a move of tens of blocks)
		ride.over();
		ride.unmoved();
		assertFalse(ride.active(), "nothing to ease out");
		double[] feet = {me[0] + 30.0, me[1] + 7.0, me[2] - 1.0};
		double[] o = ride.frame(g, SWAP, feet, 0.0167);
		assertEquals(0.0, Math.abs(o[0]) + Math.abs(o[1]) + Math.abs(o[2]), 0.0, "the camera is where the player is");
		assertFalse(ride.active());

		// (a pack switched on part way: the camera the island carried is not kept at the handover)
		OrRide late = new OrRide();
		late.ride(g.rider);
		double[] away = {0, 0, 0};
		for (float t = 10.0f; t < 12.0f; t += 0.0167f) {
			away = late.frame(g, t, me, 0.0167);
		}
		assertTrue(Math.abs(away[0]) + Math.abs(away[1]) + Math.abs(away[2]) > 1.0, "the island is away");
		late.unmoved();
		late.over();
		o = late.frame(g, SWAP, feet, 0.0167);
		assertEquals(0.0, Math.abs(o[0]) + Math.abs(o[1]) + Math.abs(o[2]), 0.0, "no leftover offset after a pack");
		assertFalse(late.active());
	}

	@Test
	void aPlayerWhoRisesAfterTheHandoverGetsTheViewBackEasedNotJumped() {
		double[] me = placeOn(9);
		OrGeo g = geo(me);
		OrRide ride = new OrRide();
		ride.ride(g.rider);
		float at = SWAP;
		double[] o = {0, 0, 0};
		for (float t : clocks(SWAP - 2.0f, SWAP, 3L)) {
			o = ride.frame(g, Math.min(t, SWAP), me, 0.0167);
		}
		o = ride.frame(g, at, me, 0.0167);
		ride.over();
		double[] feet = moveAtSwap(g, me, SWAP + 0.1f, 1.0);
		double[] c0 = cam(me, o);
		o = ride.frame(g, at, feet, 0.0167);
		assertEquals(0.0, dist(cam(feet, o), c0), 0.01);
		// (flying: up the whole time; the camera held level for a second at most, then eased to the player's own)
		double worst = 0.0;
		double[] prev = cam(feet, o);
		for (int k = 0; k < 200; k++) {
			feet[1] += 0.002;
			o = ride.frame(g, at, feet, 0.0167);
			double[] c = cam(feet, o);
			worst = Math.max(worst, dist(c, prev) - 0.002);
			prev = c;
		}
		assertEquals(0.0, Math.abs(o[0]) + Math.abs(o[1]) + Math.abs(o[2]), 1e-9);
		assertTrue(worst < 0.1, "eased, not jumped: " + worst);
	}
}
