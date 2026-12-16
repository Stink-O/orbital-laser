package dev.orbital.sinkhole;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Laser;
import dev.orbital.Plan;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The Sinkhole's plan against what sinkhole.rs's own tests assert (the rest is proved by tools/parity). */
class ShPlanTest {
	/** Plays every stage in time order, keeping the one-word and many-word data the plan hands the pass. */
	private static Map<Integer, Integer> play(List<Plan.Ev> first) {
		Map<Integer, Integer> data = new HashMap<>();
		List<Plan.Ev> q = new ArrayList<>(first);
		while (!q.isEmpty()) {
			q.sort((a, b) -> Float.compare(a.t(), b.t()));
			Plan.Ev e = q.remove(0);
			if (e.job() != null) {
				q.addAll(e.job().get());
			} else if (e.act() instanceof Plan.Words w) {
				for (int i = 0; i < w.words().length && w.words().length < 8; i++) {
					data.put(w.index() + i, w.words()[i]);
				}
			}
		}
		return data;
	}

	@Test
	void waterAtTheRimBecomesAWaterfall() {
		// water standing at the rim becomes a waterfall the pass pours, once the slab there has gone (sinkhole.rs's own test)
		int bx = 10, by = 64, bz = -3;
		ShGeo g = new ShGeo(7.0f);
		int[] xz = ShPlan.surveyColumns(g, bx, bz);
		int n = xz.length / 2;
		int[] ground = new int[n];
		java.util.Arrays.fill(ground, 64);
		int[] depth = new int[n];
		List<double[]> rim = ShPlan.rimSamples(g);
		for (int i = 0; i < rim.size(); i++) {
			if (Math.abs(Math.atan2(rim.get(i)[1], rim.get(i)[0])) < 0.15) {
				depth[n - rim.size() + i] = 3;
			}
		}
		ShPlan.water = tag -> depth;
		try {
			int[] tag = {0};
			List<Plan.Ev> ev = ShPlan.plan(Laser.byKey("sinkhole"), bx, by, bz, true, "minecraft:overworld", 7.0f, new double[] {10.5, 66.0, 330.0},
					() -> ++tag[0], t -> ground, t -> null);
			Map<Integer, Integer> data = play(ev);
			assertEquals(1.0f, Float.intBitsToFloat(data.get(ShTable.SH_WF)));
			float a = Float.intBitsToFloat(data.get(ShTable.SH_WF + 4));
			assertTrue(Math.abs(a) < 0.05 || Math.abs(a - (float) ShGeo.TAU) < 0.05, "angle " + a);
			assertEquals(2.0f, Float.intBitsToFloat(data.get(ShTable.SH_WF + 6)));
		} finally {
			ShPlan.water = tag -> null;
		}
	}

	@Test
	void slabsTileThePitAndLetGoFromTheMiddleOut() {
		for (float seed : new float[] {7.0f, 37.0f, 501.0f}) {
			ShGeo g = new ShGeo(seed);
			assertTrue(g.slabs.size() > 100 && g.slabs.size() < 260, g.slabs.size() + " slabs");
			assertTrue(ShTable.SH_SB + g.slabs.size() * ShTable.SH_SW < ShLand.SH_MAT);
			for (ShGeo.Slab s : g.slabs) {
				assertTrue(s.t() >= ShGeo.SH_C0 && s.t() < 16.0f, "" + s.t());
			}
			for (int x = -140; x < 140; x++) {
				for (int z = -140; z < 140; z++) {
					int k = g.slabAt(x + 0.5, z + 0.5);
					if (k >= 0) {
						assertTrue(Math.hypot(x + 0.5, z + 0.5) < g.rim(Math.atan2(z + 0.5, x + 0.5)));
					}
				}
			}
		}
	}

	@Test
	void aColumnRoundTrips() {
		// snow on a grass block over dirt over stone, a spruce standing on it (sh_land.rs's own test)
		String[] names = {"minecraft:air", "minecraft:stone", "minecraft:dirt", "minecraft:grass_block", "minecraft:snow", "minecraft:spruce_log",
			"minecraft:spruce_leaves"};
		ShMats.Mat[] m = ShLand.mats(List.of(names));
		short[] stack = new short[25];
		java.util.Arrays.fill(stack, (short) 1);
		stack[10] = 2;
		stack[11] = 2;
		stack[12] = 3;
		stack[13] = 4;
		for (int i = 13; i <= 18; i++) {
			stack[i] = 5;
		}
		for (int i = 19; i <= 21; i++) {
			stack[i] = 6;
		}
		stack[22] = 0;
		stack[23] = 0;
		stack[24] = 0;
		ShLand.ColInfo c = ShLand.colInfo(stack, 0, 25, 100, 24, m, 64);
		int gyb = 100 - 24 + 12;
		assertEquals(gyb + 1 - 64, c.h);
		assertEquals(1, c.top);
		assertEquals(2, c.under);
		assertEquals(12, c.deep);
		assertEquals(29, c.log);
		assertEquals(6, c.logTop);
		assertEquals(34, c.leaf);
		assertEquals(7, c.leafLo);
		assertEquals(9, c.leafHi);
		assertTrue(!c.snow);
		assertEquals(null, ShLand.colInfo(new short[25], 0, 25, 70, 24, m, 64));
	}
}
