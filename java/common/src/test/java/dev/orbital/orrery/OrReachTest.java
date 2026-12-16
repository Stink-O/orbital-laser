package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * The culling rule for the world warp's islands (job D2a): which islands take land from a box of the world, how far from its posed pivot
 * the land of a box can be, and when the warp may show land of a box in view. The warp's own mapping is the geo's ({@code OrGeo.apply}:
 * the pose's turn about the pivot, then the pivot's place), so the bound is checked against that, island by island, over the strike.
 */
class OrReachTest {
	private static final int[] BLOCK = {-37, 64, 25};
	private static final double[] ME = {-200.5, 70.0, 30.5};

	/** A geo with ground under its landings (as the surveys would give it) and the islands' depths. */
	private static OrGeo geo() {
		OrGeo g = OrGeo.of(BLOCK, ME, 37.0f, true);
		float[] grounds = new float[OrGeo.OR_N], rests = new float[OrGeo.OR_N];
		for (int i = 0; i < OrGeo.OR_N; i++) {
			grounds[i] = 3.0f * (float) Math.sin(i) + (i < 7 ? -9.0f : 2.0f);
			rests[i] = grounds[i] + 1.25f;
			g.base[i] = -12.0f + i * 0.5f;
		}
		g.landings(grounds);
		g.restGrounds(rests);
		return g;
	}

	@Test
	void everyIslandHasColumnsAndNoneOutsideTheDisc() {
		OrGeo g = geo();
		OrReach r = OrReach.of(g).withPivots(g);
		int seen = 0;
		for (int cz = -12; cz <= 12; cz++) {
			for (int cx = -12; cx <= 12; cx++) {
				double x0 = cx * 16.0, z0 = cz * 16.0;
				int m = r.maskOf(x0, z0, x0 + 16.0, z0 + 16.0);
				seen |= m;
				double nearest = Math.hypot(Math.max(Math.abs(x0 + 8.0 - (BLOCK[0] + 0.5)) - 8.0, 0.0), Math.max(Math.abs(z0 + 8.0 - (BLOCK[2] + 0.5)) - 8.0, 0.0));
				if (nearest > OrReach.DISC_R + 8.0) {
					assertEquals(0, m, "a column wholly past the disc has no island: " + cx + "," + cz);
				}
			}
		}
		assertEquals((1 << OrGeo.OR_N) - 1, seen, "every island takes land from some column");
		assertEquals(0, r.maskOf(1.0e5, 1.0e5, 1.0e5 + 16.0, 1.0e5 + 16.0));
	}

	@Test
	void aColumnsMaskHoldsTheIslandOfEveryPointInIt() {
		OrGeo g = geo();
		OrReach r = OrReach.of(g);
		Random rnd = new Random(7);
		int checked = 0;
		for (int k = 0; k < 20000; k++) {
			double x = BLOCK[0] + 0.5 + (rnd.nextDouble() * 2.0 - 1.0) * 100.0, z = BLOCK[2] + 0.5 + (rnd.nextDouble() * 2.0 - 1.0) * 100.0;
			OrGeo.Cell c = g.cell((float) (x - BLOCK[0] - 0.5), (float) (z - BLOCK[2] - 0.5));
			if (c == null) {
				continue;
			}
			checked++;
			// (a box of any size round the point: a block, a section, a region)
			double half = 0.5 + rnd.nextInt(70);
			int m = r.maskOf(x - half, z - half, x + half, z + half);
			assertTrue((m & (1 << c.island())) != 0, "island " + c.island() + " at " + x + ", " + z + " is in the mask of a box round it");
		}
		assertTrue(checked > 10000, "the sample is mostly inside the disc: " + checked);
	}

	@Test
	void theLandOfABoxStaysWithinItsRadiusOfThePosedPivot() {
		OrGeo g = geo();
		OrReach r = OrReach.of(g).withPivots(g);
		Random rnd = new Random(11);
		int checked = 0;
		for (float t : new float[] {2.0f, 3.6f, 5.5f, 9.0f, 14.0f, 18.0f, 22.5f, 26.0f, 28.7f, 31.0f, 34.0f, 37.7f}) {
			float[] data = g.warpData(t);
			double[] posed = r.posedFrom(data);
			for (int k = 0; k < 3000; k++) {
				double rx = (rnd.nextDouble() * 2.0 - 1.0) * 98.0, rz = (rnd.nextDouble() * 2.0 - 1.0) * 98.0, ry = -30.0 + rnd.nextDouble() * 150.0;
				OrGeo.Cell c = g.cell((float) rx, (float) rz);
				// (a point of the island: inside its cell and not under its base, as the shader's `orr_island` has it)
				if (c == null || ry < g.bottom(c.island(), (float) rx, (float) rz, c.edge()) - 1.0) {
					continue;
				}
				checked++;
				double wx = BLOCK[0] + 0.5 + rx, wy = BLOCK[1] + 1 + ry, wz = BLOCK[2] + 0.5 + rz;
				// (a box of any size that holds the point, its section's or its region's)
				double hx = rnd.nextInt(60), hz = rnd.nextInt(60), hy = rnd.nextInt(60);
				double x0 = wx - rnd.nextDouble() * hx, x1 = wx + rnd.nextDouble() * hx, z0 = wz - rnd.nextDouble() * hz, z1 = wz + rnd.nextDouble() * hz;
				double y0 = wy - rnd.nextDouble() * hy, y1 = wy + rnd.nextDouble() * hy;
				float[] at = g.apply(c.island(), t, new float[] {(float) rx, (float) ry, (float) rz});
				double dx = BLOCK[0] + 0.5 + at[0] - posed[3 * c.island()], dy = BLOCK[1] + 1 + at[1] - posed[3 * c.island() + 1], dz = BLOCK[2] + 0.5 + at[2] - posed[3 * c.island() + 2];
				// (`at` is the point's place from the origin: the pivot's posed place is from it too)
				double flown = Math.sqrt(dx * dx + dy * dy + dz * dz);
				assertTrue(flown <= r.radius(c.island(), x0, y0, z0, x1, y1, z1), "island " + c.island() + " at " + t + " s: the point is " + flown + " from the posed pivot, the box's radius "
						+ r.radius(c.island(), x0, y0, z0, x1, y1, z1));
				// (and the rule finds it: a view that holds the point holds the box's ball, so the box is shown)
				final double fx = BLOCK[0] + 0.5 + at[0], fy = BLOCK[1] + 1 + at[1], fz = BLOCK[2] + 0.5 + at[2];
				OrReach.View holdsPoint = (x, y, z, rad) -> Math.sqrt((x - fx) * (x - fx) + (y - fy) * (y - fy) + (z - fz) * (z - fz)) <= rad;
				assertTrue(r.mayShow(x0, y0, z0, x1, y1, z1, posed, holdsPoint), "a view of the island's land at " + t + " s shows the box that land comes from");
			}
		}
		assertTrue(checked > 15000, "checked " + checked);
	}

	@Test
	void aViewOfNoIslandShowsNothingAndAViewOfOneShowsItsBoxesOnly() {
		OrGeo g = geo();
		OrReach r = OrReach.of(g).withPivots(g);
		double[] posed = r.posedFrom(g.warpData(20.0f));
		OrReach.View none = (x, y, z, rad) -> false;
		OrReach.View all = (x, y, z, rad) -> true;
		// (a box of the disc: shown by a view of everything, never by a view of nothing; a box outside it, by neither: it is not the rule's)
		double mx = BLOCK[0] + 0.5, mz = BLOCK[2] + 0.5;
		assertFalse(r.mayShow(mx - 8.0, 40.0, mz - 8.0, mx + 8.0, 56.0, mz + 8.0, posed, none));
		assertTrue(r.mayShow(mx - 8.0, 40.0, mz - 8.0, mx + 8.0, 56.0, mz + 8.0, posed, all));
		assertFalse(r.mayShow(mx + 400.0, 40.0, mz + 400.0, mx + 416.0, 56.0, mz + 416.0, posed, all));
		// (a view of island 4 alone: the boxes it takes land from are shown, those of islands far from it are not)
		final double[] p = posed;
		OrReach.View four = (x, y, z, rad) -> Math.abs(x - p[12]) < 1e-9 && Math.abs(y - p[13]) < 1e-9 && Math.abs(z - p[14]) < 1e-9;
		int shown = 0, hidden = 0;
		for (int cz = -7; cz <= 6; cz++) {
			for (int cx = -7; cx <= 6; cx++) {
				double x0 = Math.floor(mx / 16.0) * 16.0 + cx * 16.0, z0 = Math.floor(mz / 16.0) * 16.0 + cz * 16.0;
				boolean takes = (r.maskOf(x0, z0, x0 + 16.0, z0 + 16.0) & (1 << 4)) != 0;
				boolean shows = r.mayShow(x0, 30.0, z0, x0 + 16.0, 46.0, z0 + 16.0, posed, four);
				assertEquals(takes, shows, "column " + cx + "," + cz);
				if (shows) {
					shown++;
				} else {
					hidden++;
				}
			}
		}
		assertTrue(shown > 0 && hidden > shown, "island 4 takes land from some of the disc's columns, not from most: " + shown + " of " + (shown + hidden));
		assertNotEquals(r.pivot(4, 0), r.pivot(5, 0));
	}
}
