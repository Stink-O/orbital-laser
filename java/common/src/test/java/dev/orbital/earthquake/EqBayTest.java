package dev.orbital.earthquake;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.earthquake.EqTrees.EqBay;
import dev.orbital.earthquake.EqTrees.EqSlab;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The blocks of the low side and the eruption (0.5.19), as the Rust's own tests hold them: eq_trees.rs's
 * `eq_bay_plan_packs_and_its_pieces_never_touch`, eq_erupt.rs's `eqe_vents_stand_on_the_lake` and `eqe_bombs_count_and_timing`.
 */
class EqBayTest {
	/** A block of the low side leaning the way `dir`: three pieces of seven, sheared, two rows. */
	private static EqSlab bay(int dir, int shear) {
		EqBay plan = new EqBay(7, shear, new int[] {4, 6}, 12, new int[] {20, 22, 24, 0});
		int[] lo = dir >= 2 ? new int[] {-20, 5} : new int[] {5, -20}, hi = dir >= 2 ? new int[] {2, 50} : new int[] {50, 2};
		return new EqSlab(lo, hi, 3, dir, 13, 18.7f, plan.packFronts(), plan.pack());
	}

	@Test
	void aBlocksPlanPacksAndItsPiecesNeverTouch() {
		int[][] cases = {{0, 0}, {0, 13}, {1, -21}, {2, 32}, {3, -32}, {2, -7}, {3, 5}};
		for (int[] c : cases) {
			int dir = c[0], shear = c[1];
			EqSlab s = bay(dir, shear);
			EqBay plan = s.bay();
			assertNotNull(plan);
			assertEquals(7, plan.w());
			assertEquals(shear, plan.shear());
			assertEquals(4, plan.rows()[0]);
			assertEquals(6, plan.rows()[1]);
			assertEquals(12, plan.lava());
			assertEquals(22, plan.fronts()[1]);
			assertEquals(3, s.pieces());
			assertEquals(shear == 0 ? 1 : 2, plan.gap());
			int[] ax = s.axes();
			assertEquals(dir >= 2 ? 0 : 1, ax[0]);
			Map<Integer, Integer> count = new HashMap<>();
			for (int z = s.lo()[1] - 6; z <= s.hi()[1] + 6; z++) {
				for (int x = s.lo()[0] - 6; x <= s.hi()[0] + 6; x++) {
					int p = s.piece(x, z);
					if (p >= 0) {
						count.merge(p, 1, Integer::sum);
						assertTrue(s.holds(x, z) && !s.split(x, z));
						assertFalse(s.cuts(x, z));
					}
					// (no two pieces touch, even at a corner)
					for (int[] d : new int[][] {{1, 0}, {0, 1}, {1, 1}, {1, -1}}) {
						int q = s.piece(x + d[0], z + d[1]);
						assertTrue(p < 0 || q < 0 || p == q, "dir " + dir + " shear " + shear + ": " + x + "," + z + " touches another piece");
					}
					// (the column round a piece is cut)
					boolean near = false;
					for (int dx = -1; dx <= 1; dx++) {
						for (int dz = -1; dz <= 1; dz++) {
							near |= s.piece(x + dx, z + dz) >= 0;
						}
					}
					assertTrue(!(p < 0 && near) || s.cuts(x, z), "dir " + dir + " shear " + shear + ": " + x + "," + z + " beside a piece is not cut");
				}
			}
			// (six pieces, each of seven columns along by its row's depth)
			for (int i = 0; i < 3; i++) {
				int[] rows = plan.rowsOf(i);
				assertTrue(rows[0] >= 3 && rows[0] <= 5 && rows[1] >= 5 && rows[1] <= 7 && plan.deepOf(i) == rows[0] + plan.gap() + rows[1]);
				assertEquals(7 * rows[0], count.getOrDefault(i * 2, 0), "dir " + dir + " shear " + shear + ": piece " + i + " front row");
				assertEquals(7 * rows[1], count.getOrDefault(i * 2 + 1, 0), "dir " + dir + " shear " + shear + ": piece " + i + " back row");
			}
			// (every column the land's cut names for it is a piece's or one cut with it)
			int named = 0;
			for (int z = s.lo()[1] - 6; z <= s.hi()[1] + 6; z++) {
				for (int x = s.lo()[0] - 6; x <= s.hi()[0] + 6; x++) {
					named += s.piece(x, z) >= 0 || s.cuts(x, z) ? 1 : 0;
				}
			}
			assertEquals(named, EqLand.bayColumns(s).size());
			// (a slab of the lip is none of this)
			EqSlab small = new EqSlab(s.lo(), s.hi(), s.yb(), s.dir(), s.plate(), s.t0(), 40.0f, 4.0f);
			assertNull(small.bay());
			assertTrue(small.piece(s.lo()[0], s.lo()[1]) < 0 && !small.cuts(s.lo()[0] - 1, s.lo()[1]) && small.pieces() == 0);
		}
		EqSlab s = bay(0, 13);
		assertEquals(18.7f + 2.0f * EqTrees.EQ_BAY_NEXT + EqTrees.EQ_BAY_ROW + 2.0f * EqTrees.EQ_BAY_LATE, s.last()[0], 1e-5f);
		assertEquals(18.7f + EqTrees.EQ_BAY_T, s.last()[1], 0.0f);
	}

	@Test
	void theVentsStandOnTheLakeAndTheBombsComeDownInTime() {
		int[] block = {10, 64, -3};
		for (int seed : new int[] {1, 37, 123, 500, 997}) {
			for (double[] me : new double[][] {{10.5, 66.0, 247.5}, {-27.1, 66.0, -16.2}, {699.9, 66.0, 119.0}}) {
				EqPlates dry = EqPlates.create(block, me, seed, false, EqPlates.Tune.DEFAULT);
				assertTrue(EqErupt.vents(dry).isEmpty() && EqErupt.bombs(dry, List.of(), me).isEmpty(), "no lake: no eruption");
				EqPlates pl = EqPlates.create(block, me, seed, true, EqPlates.Tune.DEFAULT);
				List<EqErupt.Vent> v = EqErupt.vents(pl);
				assertTrue(v.size() >= 8 && v.size() <= EqErupt.EQE_VENTS, "seed " + seed + ": " + v.size() + " vents");
				float lake = (float) pl.lake() + 0.9f - (float) (block[1] + 1);
				for (int i = 0; i < v.size(); i++) {
					EqErupt.Vent x = v.get(i);
					assertTrue(i == 0 || v.get(i - 1).u() < x.u(), "in order along the fault");
					assertTrue(x.h() >= EqErupt.H_MIN && x.h() <= EqErupt.H_MAX && x.half() > 0.0f);
					assertTrue(Math.abs(x.y() - lake) < 1e-3f && Math.abs(x.v() - x.mid()) < x.half() - 1.0f, "seed " + seed + ": on the lake");
					assertTrue(EqErupt.EQE_ON + Math.abs(x.ub()) / EqErupt.EQE_V < 22.0f);
				}
				List<EqErupt.Bomb> b = EqErupt.bombs(pl, v, me);
				assertTrue(b.size() >= 16 && b.size() <= EqErupt.EQE_BOMBS, "seed " + seed + ": " + b.size() + " bombs");
				for (EqErupt.Bomb x : b) {
					assertTrue(x.t0() >= EqErupt.EQE_ON + 0.4f && x.t0() <= EqPlates.EQ_AFTER + 0.75f && x.fly() > 1.0f && x.t0() + x.fly() <= EqErupt.EQE_END - EqErupt.GLOW);
					// (it comes down where it was sent)
					assertTrue(Math.abs(x.from()[0] + x.vel()[0] * x.fly() - x.to()[0]) < 0.05f && Math.abs(x.from()[1] + x.vel()[1] * x.fly() - x.to()[1]) < 0.05f);
				}
				float[] w = EqErupt.extend(new float[100], pl, me);
				assertEquals(EqErupt.EQE_CALVE + EqErupt.EQE_CALVES * EqErupt.EQE_CALVE_W, w.length);
				assertEquals(1.0f, w[EqErupt.EQE]);
				assertEquals((float) b.size(), w[EqErupt.EQE + 2]);
			}
		}
	}
}
