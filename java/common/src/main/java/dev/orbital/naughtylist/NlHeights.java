package dev.orbital.naughtylist;

import dev.orbital.Plan;
import dev.orbital.payload.PlTable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;

/**
 * The land's heights for the pass (NlTable.HF), asked as the strike starts, with the terrain on or off: the dust of the last blast and
 * the cuts' glow lie on them. Without them the pass takes the land as level from the target to the player.
 */
public final class NlHeights {
	private NlHeights() {}

	/** Asks 0.15 s in and sends the words once the world has answered, up to HIT. `ground`: Columns.ground, or a test's. */
	public static void schedule(Plan p, NlGeo g, IntSupplier newTag, IntFunction<int[]> ground) {
		double reach = NlTable.hfReach(Math.hypot(g.me[0], g.me[2]));
		int[] xz = PlTable.hfColumns(p.bx, p.bz, reach);
		int tag = newTag.getAsInt();
		p.later(NlPlan.IN + 0.15f, q -> q.act(NlPlan.IN + 0.15f, new Plan.Survey(tag, xz)));
		p.later(NlPlan.IN + 0.4f, q -> answer(q, tag, reach, NlPlan.IN + 0.4f, ground));
	}

	private static void answer(Plan q, int tag, double reach, float at, IntFunction<int[]> ground) {
		int[] y = ground.apply(tag);
		if (y == null) {
			if (at < NlClock.HIT) {
				q.later(at + 0.2f, qq -> answer(qq, tag, reach, at + 0.2f, ground));
			}
			return;
		}
		Double[] heights = new Double[y.length];
		for (int i = 0; i < y.length; i++) {
			heights[i] = y[i] == Integer.MIN_VALUE ? null : Double.valueOf(y[i] - (q.by + 1.0));
		}
		double[] h = PlTable.hfGround(heights);
		List<Double> shelter = new ArrayList<>();
		// (its shelter in three goes, each a small part of a tick)
		int parts = 3;
		for (int j = 0; j < parts; j++) {
			int part = j;
			float t = at + 0.05f * (j + 1);
			q.later(t, qq -> {
				for (double s : PlTable.hfShelter(h, reach, part * PlTable.PL_HN / parts, (part + 1) * PlTable.PL_HN / parts)) {
					shelter.add(s);
				}
				if (part == parts - 1) {
					qq.act(t, new Plan.Words(NlTable.HF, PlTable.hfPack(h, shelter, reach)));
				}
			});
		}
	}
}
