package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.joml.Matrix4d;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

/**
 * Package D's carrying of entities and block entities with their islands ({@link OrCarry}, over {@link OrCut}'s fast paths): which island a thing is
 * of, that it does not jump between two at an edge, and that what is drawn from the pose it is given lies exactly where {@code OrGeo}'s own island
 * puts the land under it (an independent path to the numbers the terrain's shader reads).
 */
class OrCarryTest {
	static final int[] BLOCK = {10, 64, -3};
	static final float SEED = 37.0f;
	static final double[] ME = {BLOCK[0] + 0.5, 66.0, BLOCK[2] + 0.5 + 40.0};

	static OrGeo geo() {
		return OrGeo.of(BLOCK, ME, SEED, true);
	}

	static OrCarry carryAt(OrGeo g, float t) {
		OrCarry c = new OrCarry(g.origin, g.seed);
		c.frame(g.warpData(t), t);
		return c;
	}

	@Test
	void theAllocationFreePathsAnswerAsTheOnesThatAllocate() {
		OrGeo g = geo();
		float[] data = g.warpData(12.0f);
		OrCut cut = new OrCut(OrCut.seedOf(SEED), data);
		Random rnd = new Random(7);
		int islands = 0, none = 0;
		for (int n = 0; n < 20000; n++) {
			float x = (rnd.nextFloat() - 0.5f) * 230.0f, z = (rnd.nextFloat() - 0.5f) * 230.0f, y = (rnd.nextFloat() - 0.7f) * 40.0f;
			int a = cut.island(x, y, z), b = cut.islandAt(x, y, z);
			assertEquals(a, b, "island at (" + x + ", " + y + ", " + z + ")");
			if (a >= 0) {
				islands++;
				float[] p = cut.apply(a, x, y, z), q = new float[3];
				cut.applyTo(a, x, y, z, q);
				assertEquals(p[0], q[0], 0.0f);
				assertEquals(p[1], q[1], 0.0f);
				assertEquals(p[2], q[2], 0.0f);
			} else {
				none++;
			}
		}
		assertTrue(islands > 3000 && none > 3000, "both kinds were drawn: " + islands + " on islands, " + none + " not");
	}

	@Test
	void whatIsCarriedLiesWhereItsLandLies() {
		OrGeo g = geo();
		Random rnd = new Random(11);
		for (float t : new float[] {3.0f, 8.0f, 12.0f, 20.0f, 30.0f, 36.0f}) {
			OrCarry c = carryAt(g, t);
			int checked = 0, moved = 0;
			for (int n = 0; n < 3000 && checked < 300; n++) {
				int bx = BLOCK[0] + rnd.nextInt(170) - 85, bz = BLOCK[2] + rnd.nextInt(170) - 85, by = BLOCK[1] + rnd.nextInt(7) - 3;
				int i = c.ofBlock(bx, by, bz);
				if (i < 0) {
					continue;
				}
				// (an entity's feet somewhere on the block's top, or a block entity's corner)
				double px = bx + rnd.nextDouble(), py = by + 1.0, pz = bz + rnd.nextDouble();
				boolean any = c.pose(i, px, py, pz, bx, by, bz);
				moved += any ? 1 : 0;
				Matrix4d m = new Matrix4d().translate(c.tx, c.ty, c.tz).rotate(new Quaterniond(c.qx, c.qy, c.qz, c.qw));
				for (int k = 0; k < 6; k++) {
					// (a point of the thing, in its own frame: where the game's model puts it relative to the origin it is drawn from)
					Vector3d v = new Vector3d(rnd.nextDouble() * 4 - 2, rnd.nextDouble() * 4 - 2, rnd.nextDouble() * 4 - 2);
					Vector3d drawn = m.transformPosition(new Vector3d(v)).add(px, py, pz);
					float[] want = g.apply(i, t, g.rel(new double[] {px + v.x, py + v.y, pz + v.z}));
					double[] w = {want[0] + g.origin[0] + 0.5, want[1] + g.origin[1], want[2] + g.origin[2] + 0.5};
					assertEquals(w[0], drawn.x, 3e-3, "x on island " + i + " at " + t + " s");
					assertEquals(w[1], drawn.y, 3e-3, "y on island " + i + " at " + t + " s");
					assertEquals(w[2], drawn.z, 3e-3, "z on island " + i + " at " + t + " s");
				}
				checked++;
			}
			assertTrue(checked > 100, "blocks of islands were found at " + t + " s: " + checked);
			if (t >= 8.0f) {
				assertTrue(moved > checked / 2, "most of them are carried somewhere by " + t + " s: " + moved + " of " + checked);
			}
		}
	}

	@Test
	void theIslandsNotYetMovedCarryNothing() {
		OrGeo g = geo();
		OrCarry c = carryAt(g, 0.5f);
		assertTrue(c.ready());
		int i = -1, bx = 0, bz = 0;
		for (int x = -60; x < 60 && i < 0; x++) {
			for (int z = -60; z < 60 && i < 0; z++) {
				i = c.ofBlock(BLOCK[0] + x, BLOCK[1], BLOCK[2] + z);
				bx = BLOCK[0] + x;
				bz = BLOCK[2] + z;
			}
		}
		assertTrue(i >= 0, "an island block");
		assertFalse(c.pose(i, bx + 0.5, BLOCK[1] + 1.0, bz + 0.5, bx, BLOCK[1], bz), "nothing has moved at 0.5 s");
	}

	@Test
	void whatStandsOutsideTheDiscOrUnderAnIslandIsOfNone() {
		OrGeo g = geo();
		OrCarry c = carryAt(g, 12.0f);
		assertEquals(-1, c.ofBlock(BLOCK[0] + 400, BLOCK[1], BLOCK[2]));
		assertEquals(-1, c.ofBlock(BLOCK[0], BLOCK[1], BLOCK[2] - 300));
		// (far under the islands: below every base)
		assertEquals(-1, c.ofBlock(BLOCK[0] + 30, BLOCK[1] - 80, BLOCK[2] + 20));
		int in = 0, out = 0;
		for (int x = -90; x <= 90; x++) {
			for (int z = -90; z <= 90; z++) {
				if (c.ofBlock(BLOCK[0] + x, BLOCK[1], BLOCK[2] + z) >= 0) {
					in++;
				} else {
					out++;
				}
			}
		}
		assertTrue(in > 15000 && out > 3000, "most of the disc is islands, with cracks and the land beyond: " + in + " / " + out);
	}

	/** Finds two blocks side by side along x, at the origin's height, whose islands differ ({@code from} in {@code a}, the next in {@code b}). */
	static int[] edge(OrCarry c, boolean needBothIslands) {
		for (int z = -50; z < 50; z++) {
			for (int x = -50; x < 50; x++) {
				int a = c.ofBlock(BLOCK[0] + x, BLOCK[1], BLOCK[2] + z), b = c.ofBlock(BLOCK[0] + x + 1, BLOCK[1], BLOCK[2] + z);
				if (a != b && (!needBothIslands || (a >= 0 && b >= 0)) && a >= 0) {
					return new int[] {BLOCK[0] + x, BLOCK[2] + z, a, b};
				}
			}
		}
		throw new AssertionError("no edge");
	}

	@Test
	void anEntityAtAnEdgeDoesNotFlickerAndCrossesOnce() {
		OrGeo g = geo();
		OrCarry c = carryAt(g, 12.0f);
		int[] e = edge(c, false);
		int bx = e[0], bz = e[1], a = e[2];
		Object who = new Object();
		double y = BLOCK[1] + 1.0, z = bz + 0.5;
		// (walks from the middle of block a to the middle of the next and on: the island changes once, and not before its feet are well inside)
		assertEquals(a, c.ofBlock(bx, BLOCK[1], bz), "the walk starts on the first block's island");
		int changes = 0, last = -2;
		double changedAt = Double.NaN;
		for (double x = bx + 0.5; x <= bx + 1.9; x += 0.01) {
			c.frame(g.warpData(12.0f), 12.0f);
			int i = c.ofEntity(77, who, x, y, z);
			if (last != -2 && i != last) {
				changes++;
				changedAt = x;
			}
			last = i;
		}
		int farSide = c.ofBlock(bx + 1, BLOCK[1], bz);
		assertEquals(farSide, last, "ends with the island of the block it reached");
		if (a != farSide) {
			assertEquals(1, changes, "the island changed once");
			assertTrue(changedAt >= bx + 1.0 + OrCarry.HOLD - 0.02, "and not until the feet were well inside the next column: " + (changedAt - bx));
		}
		// (stands on the line between the two and shakes by a fifth of a block, a thousand frames: never a change)
		Random rnd = new Random(5);
		Object who2 = new Object();
		int seeded = c.ofEntity(78, who2, bx + 0.5, y, z);
		for (int n = 0; n < 1000; n++) {
			c.frame(g.warpData(12.0f), 12.0f);
			int i = c.ofEntity(78, who2, bx + 1.0 + (rnd.nextDouble() - 0.5) * 0.4, y + rnd.nextDouble() * 0.1, z + (rnd.nextDouble() - 0.5) * 0.4);
			assertEquals(seeded, i, "frame " + n + ": the island it was given holds while it shakes on the border");
		}
	}

	@Test
	void anEntityTakesTheIslandOfTheBlockUnderItsFeetWhenFirstSeen() {
		OrGeo g = geo();
		OrCarry c = carryAt(g, 12.0f);
		for (int n = 0; n < 200; n++) {
			Random rnd = new Random(n);
			int bx = BLOCK[0] + rnd.nextInt(160) - 80, bz = BLOCK[2] + rnd.nextInt(160) - 80;
			double x = bx + rnd.nextDouble(), z = bz + rnd.nextDouble(), y = BLOCK[1] + 1.0 + rnd.nextDouble() * 0.5;
			// (the block under the feet: the one the feet are over, or in)
			int want = c.ofBlock(bx, (int) Math.floor(y - 0.001), bz);
			assertEquals(want, c.ofEntity(1000 + n, new Object(), x, y, z), "(" + bx + ", " + bz + ")");
		}
	}

	@Test
	void theCrunchAtTheSwapPutsACarriedCornerOnTheGrid() {
		OrGeo g = geo();
		Random rnd = new Random(3);
		for (float t : new float[] {37.4f, 37.55f, 37.78f}) {
			OrCarry c = carryAt(g, t);
			int checked = 0, onGrid = 0;
			for (int n = 0; n < 3000 && checked < 100; n++) {
				int bx = BLOCK[0] + rnd.nextInt(170) - 85, bz = BLOCK[2] + rnd.nextInt(170) - 85, by = BLOCK[1];
				int i = c.ofBlock(bx, by, bz);
				if (i < 0) {
					continue;
				}
				c.pose(i, bx, by, bz, bx, by, bz);
				double x = bx + c.tx, y = by + c.ty, z = bz + c.tz;
				double off = Math.max(Math.abs(x - Math.rint(x)), Math.max(Math.abs(y - Math.rint(y)), Math.abs(z - Math.rint(z))));
				checked++;
				if (off < 2e-3) {
					onGrid++;
				}
			}
			if (t > 37.7f) {
				assertEquals(checked, onGrid, "at " + t + " s every block's corner lies on a whole coordinate");
			} else {
				assertTrue(onGrid < checked, "at " + t + " s the crunch is part of the way");
			}
		}
		OrCarry before = carryAt(g, 37.0f);
		assertEquals(0.0f, before.crunch(), 0.0f);
		assertEquals(1.0f, carryAt(g, 37.78f).crunch(), 0.0f);
	}

	@Test
	void theCameraPutBackIsTheInverseOfTheMove() {
		OrGeo g = geo();
		Random rnd = new Random(19);
		OrCarry c = carryAt(g, 20.0f);
		int checked = 0;
		for (int n = 0; n < 3000 && checked < 100; n++) {
			int bx = BLOCK[0] + rnd.nextInt(170) - 85, bz = BLOCK[2] + rnd.nextInt(170) - 85;
			int i = c.ofBlock(bx, BLOCK[1], bz);
			if (i < 0) {
				continue;
			}
			double px = bx + 0.5, py = BLOCK[1] + 1.0, pz = bz + 0.5;
			c.moved(i, px, py, pz, bx, BLOCK[1], bz);
			double mx = c.wx, my = c.wy, mz = c.wz;
			c.unmoved(i, mx, my, mz);
			assertEquals(px, c.wx, 2e-3);
			assertEquals(py, c.wy, 2e-3);
			assertEquals(pz, c.wz, 2e-3);
			// (a rigid move: how far a thing is from the camera is how far its unmoved place is from the camera put back)
			double cx = BLOCK[0] + rnd.nextInt(300) - 150, cy = 120.0 + rnd.nextInt(100), cz = BLOCK[2] + rnd.nextInt(300) - 150;
			double drawn = Math.sqrt((mx - cx) * (mx - cx) + (my - cy) * (my - cy) + (mz - cz) * (mz - cz));
			c.unmoved(i, cx, cy, cz);
			double back = Math.sqrt((px - c.wx) * (px - c.wx) + (py - c.wy) * (py - c.wy) + (pz - c.wz) * (pz - c.wz));
			assertEquals(drawn, back, 5e-3, "distances are kept");
			checked++;
		}
		assertTrue(checked >= 100);
	}

	@Test
	void theMemoryIsKeptWhileAskedOfAndForgottenAfterwards() {
		OrGeo g = geo();
		OrCarry c = carryAt(g, 12.0f);
		Object[] who = new Object[1000];
		for (int n = 0; n < who.length; n++) {
			who[n] = new Object();
			c.ofEntity(n, who[n], BLOCK[0] + (n % 50) + 0.5, BLOCK[1] + 1.0, BLOCK[2] + (n / 50) + 0.5);
		}
		assertEquals(1000, c.remembered());
		// (a different object under the same id is another entity: classified afresh, the memory not lent)
		int again = c.ofEntity(5, new Object(), BLOCK[0] + 5.5, BLOCK[1] + 1.0, BLOCK[2] + 0.5);
		assertEquals(c.ofBlock(BLOCK[0] + 5, BLOCK[1], BLOCK[2]), again);
		// (ten of them asked of each frame; the rest forgotten after KEEP frames)
		for (int f = 0; f < OrCarry.KEEP + 140; f++) {
			c.frame(g.warpData(12.0f), 12.0f);
			for (int n = 0; n < 10; n++) {
				c.ofEntity(n, who[n], BLOCK[0] + (n % 50) + 0.5, BLOCK[1] + 1.0, BLOCK[2] + (n / 50) + 0.5);
			}
		}
		assertTrue(c.remembered() <= 20, "only what is still seen is kept: " + c.remembered());
	}

	@Test
	void whenTheIslandsDepthsArriveWhatWasRememberedIsAskedAgain() {
		OrGeo g = geo();
		OrCarry c = carryAt(g, 12.0f);
		int gen = c.generation();
		c.frame(g.warpData(12.1f), 12.1f);
		assertEquals(gen, c.generation(), "the same depths: the memory stands");
		float[] d = g.warpData(12.2f);
		d[7] -= 5.0f; // (island 0's base)
		c.frame(d, 12.2f);
		assertNotEquals(gen, c.generation(), "other depths: remembered islands are not trusted");
	}

	/** Bytes this thread has allocated (HotSpot's). */
	private static long allocated() {
		return ((com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean()).getThreadAllocatedBytes(Thread.currentThread().threadId());
	}

	@Test
	void nothingIsAllocatedForAnEntityAFrame() {
		OrGeo g = geo();
		OrCarry c = carryAt(g, 20.0f);
		Object[] who = new Object[300];
		for (int n = 0; n < who.length; n++) {
			who[n] = new Object();
		}
		double sink = 0;
		// (a frame of 300 entities: its island, its pose, where its box goes, the camera put back; 40,000 frames' worth, after a warm-up)
		for (int round = 0; round < 2; round++) {
			long before = allocated();
			for (int f = 0; f < (round == 0 ? 3000 : 40000); f++) {
				for (int n = 0; n < who.length; n++) {
					double x = BLOCK[0] + (n % 40) * 2 - 38 + 0.5, z = BLOCK[2] + (n / 40) * 9 - 30 + 0.5;
					int i = c.ofEntity(n, who[n], x, BLOCK[1] + 1.0, z);
					if (i >= 0) {
						c.pose(i, x, BLOCK[1] + 1.0, z, (int) Math.floor(x), BLOCK[1], (int) Math.floor(z));
						c.moved(i, x, BLOCK[1] + 2.0, z, (int) Math.floor(x), BLOCK[1], (int) Math.floor(z));
						c.unmoved(i, 100.0, 140.0, 0.0);
						sink += c.tx + c.wx;
					}
				}
			}
			long used = allocated() - before;
			if (round == 1) {
				assertTrue(used < 200_000, "the hot path allocated " + used + " bytes in 12 million entity frames (" + sink + ")");
			}
		}
	}

	@Test
	void aHangingThingIsOfTheBlockItHangsOn() {
		OrGeo g = geo();
		OrCarry c = carryAt(g, 12.0f);
		for (int x = -40; x < 40; x += 7) {
			int bx = BLOCK[0] + x, bz = BLOCK[2] + 5;
			assertEquals(c.ofBlock(bx, BLOCK[1] + 2, bz), c.ofFixed(900 + x, new Object(), bx, BLOCK[1] + 2, bz));
		}
	}
}
