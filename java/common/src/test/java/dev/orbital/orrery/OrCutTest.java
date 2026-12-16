package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * OrCut (package D: the warp's cut and move in plain Java, which carries entities with the islands) against Horizon's golden: the
 * file's {@code cells} (the Rust's {@code OrGeo::cell2} and {@code bottom} over a grid of the disc, 2,178 points of seed 37) and the
 * warp's own data at the golden's strike seconds ({@code warp_data}: where each island is, which the cut then moves a point by).
 */
class OrCutTest {
	static final Path GOLDEN = OrTableTest.GOLDEN;

	/** The 216 floats of a pure geo's warp data the cut reads, at the golden's frame; the rest are the golden's. */
	private static float[] warpAt(OrGoldenFile.Case c, float t) {
		return c.at(t).warp();
	}

	@Test
	void theCellsAndTheirBottomsAreTheRusts() throws IOException {
		OrGoldenFile.Case pure = OrGoldenFile.read(GOLDEN, "pure");
		float[] data = warpAt(pure, 2f).clone();
		// (the cells are the geometry of the seed: seed points and depths, which the warp data has at every frame)
		OrCut cut = new OrCut(37, data);
		assertTrue(cut.ready(), "the golden's warp data says it has islands");
		List<OrGoldenFile.Cell> cells = OrGoldenFile.cells(GOLDEN);
		assertEquals(2178, cells.size(), "the golden's grid");
		int inside = 0;
		for (OrGoldenFile.Cell g : cells) {
			OrCut.Cell c = cut.cell2(g.x(), g.z());
			String at = " at (" + g.x() + ", " + g.z() + ")";
			if (g.island() < 0) {
				assertNull(c, "outside the disc" + at);
				continue;
			}
			inside++;
			assertNotNull(c, "inside the disc" + at);
			assertEquals(g.island(), c.island(), "island" + at);
			assertEquals(g.other(), c.other(), "the island beside" + at);
			assertEquals(Float.floatToRawIntBits(g.edge()), Float.floatToRawIntBits(c.edge()), "edge" + at + ": " + g.edge() + " vs " + c.edge());
			float bottom = cut.bottom(c.island(), g.x(), g.z(), c.edge());
			assertEquals(Float.floatToRawIntBits(g.bottom()), Float.floatToRawIntBits(bottom), "bottom" + at + ": " + g.bottom() + " vs " + bottom);
		}
		assertTrue(inside > 1000, "a good part of the grid is inside the disc: " + inside);
	}

	@Test
	void aPointIsOfTheIslandTheCellSaysAndMovesAsItsPoseSays() throws IOException {
		OrGoldenFile.Case pure = OrGoldenFile.read(GOLDEN, "pure");
		for (OrGoldenFile.Frame f : pure.frames) {
			OrCut cut = new OrCut(37, f.warp().clone());
			// (an island's seed point, at its pivot's own height: of that island, and where its pose puts the pivot is the pose's own centre)
			for (int i = 0; i < OrGeo.OR_N; i++) {
				float sx = f.warp()[12 * i + 8], sz = f.warp()[12 * i + 9], base = f.warp()[12 * i + 7];
				// (the island's own block: a little over its depth at its middle)
				int is = cut.island(sx, base + 5.0f, sz);
				if (is >= 0 && is == i) {
					float[] at = cut.apply(i, sx, f.warp()[12 * i + 10], sz);
					assertEquals(f.warp()[12 * i + 4], at[0], 1e-3f, "island " + i + " at " + f.t() + " s: its pivot goes to where the pose puts it");
					assertEquals(f.warp()[12 * i + 5], at[1], 1e-3f);
					assertEquals(f.warp()[12 * i + 6], at[2], 1e-3f);
				}
			}
		}
	}

	@Test
	void landThatStaysIsNotAnIslandAndSeedsAreWhole() {
		float[] data = new float[216];
		for (int i = 0; i < 18; i++) {
			data[12 * i + 3] = 1f; // (the identity turn)
			data[12 * i + 11] = 1f;
		}
		OrCut cut = new OrCut(OrCut.seedOf(37.0f), data);
		assertEquals(-1, cut.island(500f, 0f, 0f), "far outside the disc");
		assertEquals(37, OrCut.seedOf(36.9999f));
		assertEquals(0, OrCut.seedOf(-5f));
		float[] r = OrCut.qrot(0f, 0f, 0f, 1f, 1f, 2f, 3f);
		assertEquals(1f, r[0]);
		assertEquals(3f, r[2]);
		// (a quarter turn about y: x to -z)
		float s = (float) Math.sqrt(0.5);
		float[] q = OrCut.qrot(0f, s, 0f, s, 1f, 0f, 0f);
		assertEquals(0f, q[0], 1e-6f);
		assertEquals(-1f, q[2], 1e-6f);
	}
}
