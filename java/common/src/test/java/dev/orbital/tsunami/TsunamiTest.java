package dev.orbital.tsunami;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Laser;
import dev.orbital.Plan;
import java.util.List;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;
import dev.orbital.util.RustMath;

/** The Tsunami's checks, from tsunami.rs's and surge.rs's own tests. */
class TsunamiTest {
	private static TsGeo geo(double dp, float seed) {
		return new TsGeo(0, 64, 0, new double[] {0.5, 65.0, 0.5}, new double[] {0.5, 65.0, dp}, seed);
	}

	@Test
	void theFrontComesInOrderAndTheWaterRisesHoldsAndDrains() {
		for (float seed : new float[] {1.0f, 37.0f, 80.0f}) {
			TsGeo g = geo(400.0, seed);
			double last = -1e300;
			for (int s = -900; s < 700; s += 20) {
				double a = g.arr(s, 0.0);
				assertTrue(a > last - 0.6, s + ": " + a + " after " + last);
				last = Math.max(last, a);
				assertTrue(Math.abs(TsGeo.front(a - g.lag(s, 0.0)) - s) < 1.0);
			}
			assertTrue(Math.abs(g.arr(0.0, 0.0) - TsGeo.TS_T) < 0.7);
			double s = 200.0, u = 0.0;
			double a = g.arr(s, u);
			assertTrue(g.level(s, u, a - 0.5).isEmpty());
			double rise = TsGeo.riseT(s);
			double l1 = g.level(s, u, a + 0.5 * rise).getAsDouble(), l2 = g.level(s, u, a + rise + 1.0).getAsDouble();
			assertTrue(l2 > l1 && l2 > 60.0 && l2 < 190.0, l1 + " " + l2);
			assertTrue(g.level(s, u, a + rise + TsGeo.TS_HOLD + TsGeo.TS_DRAIN + 4.0).isEmpty());
			assertTrue(g.peak(g.send + 60.0, 0.0) < -50.0);
			assertTrue(g.peak(100.0, 3250.0) < -50.0);
			assertTrue(g.peak(-300.0, 0.0) > 100.0);
		}
	}

	@Test
	void itReachesThePlayerWhenTheSoundsSay() {
		TsGeo g = geo(400.0, 37.0f);
		TsGeo.AtPlayer ap = g.atPlayer(65.0);
		double imm = ap.immersed().getAsDouble();
		assertTrue(ap.arrives() > 14.0 && ap.arrives() < 15.5 && imm >= ap.arrives() && imm < ap.arrives() + 2.0, ap.arrives() + " " + imm);
		assertTrue(g.atPlayer(400.0).immersed().isEmpty());
	}

	@Test
	void theSwathCoversThePathInTheOrderTheFrontComes() {
		TsGeo g = geo(400.0, 37.0f);
		List<TsPlan.Chunk> c = TsPlan.swathChunks(g);
		assertTrue(c.size() > 800 && c.size() < 3300, c.size() + " chunks");
		for (int i = 1; i < c.size(); i++) {
			assertTrue(c.get(i - 1).arr() <= c.get(i).arr());
		}
		List<int[]> rows = TsPlan.loadRows(c);
		assertTrue(rows.size() < 400, rows.size() + " forceloads");
		for (int[] r : rows) {
			assertTrue((r[2] - r[0] + 1) / 16 * ((r[3] - r[1] + 1) / 16) <= 256);
		}
	}

	@Test
	void thePlanSoundsInTheOrderTheWaveReachesThem() {
		List<Plan.Ev> plan = TsPlan.plan(Laser.TSUNAMI, 0, 64, 0, 0.5, 65.0, 0.5, false, "minecraft:overworld", 37.0f, new double[] {0.5, 65.0, 400.0});
		java.util.function.Function<String, Double> at = name -> plan.stream().filter(e -> e.cmd() != null && e.cmd().startsWith("playsound orbitallaser:tsunami." + name + " "))
				.map(e -> (double) e.t()).findFirst().orElseThrow();
		double rupture = at.apply("rupture"), rumble = at.apply("rumble"), crash = at.apply("crash"), engulf = at.apply("engulf"), under = at.apply("under"),
				drain = at.apply("drain");
		assertTrue(rupture == 0.0 && rumble == 1.5 && crash > 9.0 && crash < 11.0 && engulf > 14.0 && under > engulf && drain > under + 8.0);
		assertTrue(plan.stream().noneMatch(e -> e.act() instanceof Plan.Read || e.act() instanceof Plan.Edit));
		assertEquals(1, plan.stream().filter(e -> e.job() != null).count(), "only the table's stage");
		assertTrue(plan.stream().noneMatch(e -> e.cmd() != null && e.cmd().contains("forceload")));
	}

	/** Any land, any drains: every pond held on all four sides by the same water or by land at least its height, none on the tile's edge. */
	@Test
	void noPondLeaks() {
		int rng = 0x1234_5678;
		int filled = 0;
		for (int round = 0; round < 300; round++) {
			int n = 32;
			short[] h = new short[n * n];
			boolean[] fill = new boolean[n * n], drains = new boolean[n * n];
			java.util.Arrays.fill(fill, true);
			for (int i = 0; i < h.length; i++) {
				float x = i % n, z = i / n, k = round;
				h[i] = (short) (64.0f + 5.0f * (float) Math.sin(x * 0.31f + k) * (float) Math.cos(z * 0.27f - k * 0.7f) + 2.5f * (float) Math.sin(x * 0.13f - z * 0.21f + k));
				rng = RustMath.pcg(rng);
				h[i] += (short) (Integer.remainderUnsigned(rng, 3) - 1);
				if (Integer.remainderUnsigned(rng, 97) == 0) {
					fill[i] = false;
				}
				if (Integer.remainderUnsigned(rng, 211) == 0) {
					h[i] = Short.MIN_VALUE;
					fill[i] = false;
					drains[i] = true;
				}
			}
			List<int[]> found = TsLand.ponds(h, fill, drains, n);
			short[] lv = new short[n * n];
			java.util.Arrays.fill(lv, Short.MIN_VALUE);
			for (int[] f : found) {
				assertTrue(fill[f[0]] && !drains[f[0]] && h[f[0]] < f[1]);
				assertTrue(f[1] - h[f[0]] <= TsLand.TS_POND_DEEP);
				lv[f[0]] = (short) f[1];
				filled++;
			}
			for (int[] f : found) {
				int i = f[0], x = i % n, z = i / n;
				assertTrue(x > 0 && z > 0 && x + 1 < n && z + 1 < n, "water on the edge");
				for (int j : new int[] {i - 1, i + 1, i - n, i + n}) {
					assertTrue(lv[j] == f[1] || h[j] >= f[1], i + " at " + f[1] + ", " + j + ": land " + h[j] + " water " + lv[j]);
				}
			}
		}
		assertTrue(filled > 2000, "only " + filled + " columns held water");
	}

	@Test
	void theWaterFallsPastTheLandWhenItShould() {
		TsGeo g = geo(400.0, 37.0f);
		double t = g.fallsPast(300.0, 10.0);
		assertFalse(Double.isNaN(t));
		assertTrue(g.level(300.0, 0.0, t - 0.3).getAsDouble() > 10.0 && g.level(300.0, 0.0, t + 0.6).getAsDouble() < 11.0, "" + t);
		assertTrue(Double.isNaN(g.fallsPast(300.0, 400.0)));
	}

	@Test
	void theWaterTakesThePlayerCarriesThemAndPutsThemDown() {
		TsGeo g = geo(400.0, 37.0f);
		TsSurge s = new TsSurge(g);
		double[] feet = {0.5, 65.0, 400.0};
		double taken = Double.NaN, maxStep = 0.0, yaw = 180.0, surfaced = Double.NaN;
		int ticks = 0;
		boolean held = true;
		for (int i = 0; i < (int) (42.0 / 0.05); i++) {
			double t = i * 0.05;
			if (s.over(t)) {
				break;
			}
			TsSurge.Tick o = s.tick(t, feet, yaw, held, false, true);
			if (o.carry != null) {
				yaw += o.turn;
				if (Double.isNaN(taken)) {
					taken = t;
				}
				double head = feet[1] + 1.62 - g.t[1];
				OptionalDouble l = g.level(g.sOf(feet[0], feet[2]), g.uOf(feet[0], feet[2]), t);
				if (Double.isNaN(surfaced) && l.isPresent() && head >= l.getAsDouble()) {
					surfaced = t;
				}
				ticks++;
				for (int k = 0; k < 3; k++) {
					maxStep = Math.max(maxStep, Math.abs(o.carry[k]));
					feet[k] += o.carry[k];
				}
				feet[1] = Math.max(feet[1], 65.0);
				held = true;
			}
		}
		TsGeo.AtPlayer ap = g.atPlayer(65.0);
		double imm = ap.immersed().getAsDouble();
		assertFalse(Double.isNaN(taken));
		assertTrue(taken >= imm - 0.1 && taken < ap.arrives() + 3.0, "taken at " + taken + ", the face reached them at " + ap.arrives());
		assertTrue(maxStep <= TsSurge.STEP + 1e-9, "steps of " + maxStep);
		assertTrue(ticks > 100, ticks + " ticks carried");
		assertFalse(Double.isNaN(s.leftAt));
		assertTrue(s.leftAt > ap.arrives() + 8.0 && s.leftAt < 38.0, "put down at " + s.leftAt);
		assertTrue(Math.abs(surfaced - (imm + TsSurge.SURF)) < 0.5, "surfaced at " + surfaced + ", the water closed at " + imm);
		double dx = -Math.sin(Math.toRadians(yaw)), dz = Math.cos(Math.toRadians(yaw));
		assertTrue(dx * g.m[0] + dz * g.m[1] < -0.95, "looking " + dx + " " + dz);
		assertTrue(Math.hypot(feet[0] - 0.5, feet[2] - 400.0) < 12.0 && Math.abs(feet[1] - 67.0) < 1.0, "put down at " + java.util.Arrays.toString(feet));
		// (it never carries them when the water is not over them: far past its reach)
		TsSurge far = new TsSurge(geo(900.0, 37.0f));
		for (int i = 0; i < 800; i++) {
			assertTrue(far.tick(i * 0.05, new double[] {0.5, 65.0, 900.0}, 0.0, true, false, true).carry == null);
		}
	}

	@Test
	void sneakingBreaksFree() {
		TsGeo g = geo(300.0, 37.0f);
		TsSurge s = new TsSurge(g);
		TsGeo.AtPlayer ap = g.atPlayer(65.0);
		double t = ap.immersed().getAsDouble() + 0.1;
		assertNotNull(s.tick(t, new double[] {0.5, 65.0, 300.0}, 0.0, true, false, false).carry);
		boolean free = false;
		for (int i = 0; i < 6; i++) {
			t += 0.05;
			free |= s.tick(t, new double[] {0.5, 66.0, 300.0}, 0.0, false, false, false).carry == null;
		}
		assertTrue(free && !Double.isNaN(s.freedAt) && ap.arrives() < t);
	}

	/** The water lets go of a creative player with a throw (which keeps the game from putting them into flight); of one who was flying when it took them, without. */
	@Test
	void itSetsThemDownOutOfFlight() {
		for (boolean flew : new boolean[] {false, true}) {
			TsGeo g = geo(300.0, 37.0f);
			TsSurge s = new TsSurge(g);
			double t = g.atPlayer(65.0).immersed().getAsDouble() + 0.1;
			double[] feet = {0.5, 65.0, 300.0};
			float[] thrown = null;
			while (Double.isNaN(s.leftAt) && t < TsGeo.TS_LEN) {
				TsSurge.Tick o = s.tick(t, feet, 0.0, true, flew, false);
				if (thrown == null) {
					thrown = o.throwV;
				}
				if (o.carry != null) {
					for (int i = 0; i < 3; i++) {
						feet[i] += o.carry[i];
					}
				}
				t += 0.05;
			}
			assertFalse(Double.isNaN(s.leftAt));
			if (thrown != null) {
				assertTrue(!flew && thrown[1] < 0.0 && Math.hypot(thrown[0], thrown[2]) <= TsSurge.RELEASE + 1e-6);
			} else {
				assertTrue(flew);
			}
		}
	}
}
