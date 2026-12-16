package dev.orbital.worldeater;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class WePiecesTest {
	@Test
	void tickStaysInsideAndWritesPieces() {
		WePath.WeGeo geo = WePath.weGeo(new double[] {0, 64, 0}, new double[] {50, 66, 300}, 37);
		int[] table = WePath.defaultPlan(geo).words();
		boolean any = false;
		for (float t = 0f; t < 46f; t += 0.05f) {
			int[] d = WePieces.tick(table, t, 37f);
			assertEquals(WePieces.WE_PCS_T + WePieces.PCS_LEN, d.length);
			assertEquals(1, d[WePieces.WE_PCS_T]);
			if (d[WePieces.WE_PCS_T + 5] > 0) {
				any = true;
			}
			table = d;
		}
		assertTrue(any, "the breach and the bite throw pieces");
	}

	@Test
	void warpParamsOnTheApproach() {
		WePath.WeGeo geo = WePath.weGeo(new double[] {0, 64, 0}, new double[] {50, 66, 300}, 37);
		int[] table = WePath.defaultPlan(geo).words();
		assertNotNull(WeWarp.params(table, 4f, 0f));
		assertNull(WeWarp.params(table, 20f, 0f));
		assertFalse(WeWarp.quiet(table, 4f));
	}
}
