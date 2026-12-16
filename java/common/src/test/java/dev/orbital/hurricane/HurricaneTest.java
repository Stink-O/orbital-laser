package dev.orbital.hurricane;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Blocks;
import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;
import org.junit.jupiter.api.Test;

/** The Hurricane's checks, from hurricane.rs's and carry.rs's own tests. */
class HurricaneTest {
	/** The land: ground at 64 (its top 65), an oak (trunk 5, leaves from 4 to 8 up, a diamond round it) every 17 blocks. */
	private static Columns.Answer land(int[] xz, int below, int above) {
		List<String> palette = new ArrayList<>(List.of("minecraft:air", "minecraft:stone", "minecraft:dirt", "minecraft:grass_block", "minecraft:oak_log", "minecraft:oak_leaves"));
		int n = xz.length / 2, per = below + above;
		int[] bases = new int[n];
		short[] blocks = new short[n * per];
		for (int i = 0; i < n; i++) {
			int x = xz[2 * i], z = xz[2 * i + 1];
			int tx = Math.floorMod(x + 8, 17) - 8, tz = Math.floorMod(z + 8, 17) - 8;
			int trunk = tx == 0 && tz == 0 ? 5 : 0;
			boolean crown = Math.abs(tx) + Math.abs(tz) <= 2;
			int top = 65 + (crown ? 8 : 0) - (crown ? 0 : 0);
			bases[i] = top;
			for (int j = 0; j < per; j++) {
				int y = top - below + j;
				int b;
				if (y > top - 1 && y >= top) {
					b = 0;
				} else if (y < 60) {
					b = 1;
				} else if (y < 64) {
					b = 2;
				} else if (y == 64) {
					b = 3;
				} else if (y >= 65 && y < 65 + trunk) {
					b = 4;
				} else if (crown && y >= 69 && y < 73) {
					b = 5;
				} else {
					b = 0;
				}
				blocks[i * per + j] = (short) b;
			}
		}
		return new Columns.Answer(xz, palette, bases, blocks, per, below);
	}

	private record Played(List<Plan.Ev> flat, List<float[]> edits, int[] table, long[] counts) {}

	/** The plan played as the mod plays it: stages when due, reads answered at once from the land. */
	private static Played play(boolean terrain, double[] me) {
		Columns.clear();
		List<Plan.Ev> first = HuPlan.plan(Laser.HURRICANE, 10, 64, -3, 10.5, 65.0, -2.5, terrain, "minecraft:overworld", 37.0f, me);
		PriorityQueue<Object[]> q = new PriorityQueue<>((a, b) -> {
			int c = Float.compare(((Plan.Ev) a[1]).t(), ((Plan.Ev) b[1]).t());
			return c != 0 ? c : Long.compare((Long) a[0], (Long) b[0]);
		});
		long[] seq = {0};
		for (Plan.Ev e : first) {
			q.add(new Object[] {seq[0]++, e});
		}
		List<Plan.Ev> flat = new ArrayList<>();
		List<float[]> edits = new ArrayList<>();
		int[] table = new int[HuGeo.HU_WORDS];
		long[] counts = new long[3];
		while (!q.isEmpty()) {
			Plan.Ev e = (Plan.Ev) q.poll()[1];
			if (e.job() != null) {
				for (Plan.Ev m : e.job().get()) {
					q.add(new Object[] {seq[0]++, m});
				}
				continue;
			}
			flat.add(e);
			if (e.act() instanceof Plan.Read r) {
				Columns.testAnswer(r.tag(), land(r.xz(), r.below(), r.above()));
			} else if (e.act() instanceof Plan.Table t) {
				System.arraycopy(t.words(), 0, table, 0, t.words().length);
			} else if (e.act() instanceof Plan.Words w) {
				System.arraycopy(w.words(), 0, table, w.index(), w.words().length);
			} else if (e.act() instanceof Plan.Edit ed) {
				Blocks b = ed.blocks();
				counts[0]++;
				counts[1] += b.runs.size();
				for (Blocks.Run run : b.runs) {
					edits.add(new float[] {e.t(), run.x(), run.z(), run.y(), run.height(), b.palette.get(run.block()).contains("air") ? 1 : 0, b.clearOfPlayer ? 1 : 0});
				}
			}
		}
		return new Played(flat, edits, table, counts);
	}

	@Test
	void theWindSpinsUpPeaksAndDiesAway() {
		assertTrue(HuGeo.spin(0.0) < 0.1 && HuGeo.spin(8.0) < 0.2 && HuGeo.spin(26.0) == 1.0 && HuGeo.spin(44.0) == 1.0);
		assertTrue(HuGeo.spin(50.0) < 0.4 && HuGeo.spin(64.0) == 0.0 && HuGeo.spin(70.0) == 0.0);
		assertTrue(Double.isNaN(HuGeo.frontT(20.0)) && Double.isNaN(HuGeo.frontT(200.0)));
		double last = 0.0;
		for (double r = 32.0; r <= 175.0; r += 1.0) {
			double f = HuGeo.frontT(r);
			assertFalse(Double.isNaN(f));
			if (r >= 62.0) {
				assertTrue(f >= last - 1e-9);
				last = f;
			}
		}
		assertEquals(HuGeo.HU_F0, HuGeo.frontT(62.0), 1e-9);
	}

	@Test
	void theTablesLayoutHasRoomForWhatItHolds() {
		int[] w = HuPlan.tableEmpty(true);
		assertEquals(HuGeo.HU_WORDS, w.length);
		assertEquals(5, w[3]);
		assertEquals(Float.floatToRawIntBits(1.0f), w[2]);
		assertEquals(Float.floatToRawIntBits(Float.NaN), w[HuGeo.HU_G]);
		assertTrue(HuGeo.HU_T + HuGeo.HU_TW * HuGeo.HU_NT == HuGeo.HU_G);
		// grass block: its top tinted by the plains', its sides its dirt's
		int grass = HuBlocks.hu("minecraft:grass_block");
		int[] g = HuBlocks.words(grass, 0, 0);
		assertEquals(grass, g[1] >>> 16);
	}

	@Test
	void thePlanLeavesTheLandAloneWithTheTerrainOff() {
		Played p = play(false, new double[] {10.5, 66.0, 300.5});
		assertEquals(0, p.counts[0]);
		assertTrue(p.flat.stream().noneMatch(e -> e.cmd() != null && (e.cmd().startsWith("forceload") || e.cmd().contains("data merge"))));
	}

	@Test
	void thePlanTearsUpTheTreesAndTheGroundAndLaysThemDown() {
		Played p = play(true, new double[] {10.5, 66.0, 300.5});
		// (the trees' logs and leaves out of the world, the ground dug under the eyewall, trees and rubble laid back)
		assertTrue(p.counts[0] > 300, p.counts[0] + " edits");
		long air = p.edits.stream().filter(e -> e[5] == 1).count();
		long laid = p.edits.stream().filter(e -> e[6] == 1).count();
		assertTrue(air > 2000, air + " runs of air");
		assertTrue(laid > 1000, laid + " runs laid");
		// (trees recorded in the table, within its room)
		int trees = (int) Float.intBitsToFloat(p.table[0]);
		assertTrue(trees > 20 && trees <= HuGeo.HU_NT, trees + " trees");
		// (no edit before the front could reach it: the first at about HU_F0 - 1.5, none late)
		float first = (float) p.edits.stream().mapToDouble(e -> e[0]).min().getAsDouble();
		assertTrue(first > 13.0f && first < 20.0f, "the first edit at " + first);
		// (the carried mobs' commands and the flung ones' are there)
		assertTrue(p.flat.stream().anyMatch(e -> e.cmd() != null && e.cmd().contains("tp @s ^")));
		assertTrue(p.flat.stream().anyMatch(e -> e.cmd() != null && e.cmd().contains("Motion:[0.")));
		// (and the forceloads taken and let go)
		assertEquals(p.flat.stream().filter(e -> e.cmd() != null && e.cmd().startsWith("forceload add")).count(),
				p.flat.stream().filter(e -> e.act() instanceof Plan.Spare).count());
	}

	@Test
	void theSoundsAreTheBedsTheDebrisAndTheThunder() {
		Played p = play(false, new double[] {10.5, 66.0, 150.5});
		for (String bed : new String[] {"wind", "roar", "rain"}) {
			assertTrue(p.flat.stream().anyMatch(e -> e.cmd() != null && e.t() == 0.0f && e.cmd().startsWith("playsound orbitallaser:hurricane." + bed + " ")), bed);
		}
		long debris = p.flat.stream().filter(e -> e.cmd() != null && e.cmd().startsWith("playsound orbitallaser:hurricane.debris")).count();
		assertTrue(debris > 5 && debris < 20, debris + " debris sounds");
		List<HuThunder.Heard> th = HuThunder.thunder(37, new double[] {10.5, 65.0, -2.5}, new double[] {10.5, 66.0, 150.5});
		assertTrue(th.size() > 5, th.size() + " claps");
		for (HuThunder.Heard h : th) {
			assertTrue(h.volume() > 0f && h.volume() <= 1f && h.t() > 11f);
		}
	}

	// ---- the carry ----

	/** The game's part, as the fork plays a carry: moved by what is asked (no gravity), let go otherwise. */
	private static double[] carryRun(double[] start, boolean sneakAfter, double[] thrown) {
		HuCarry c = new HuCarry(new double[] {0.5, 65.0, 0.5});
		double[] feet = start.clone();
		double pickedAt = Double.NaN;
		double eyeMin = 1e9;
		for (int n = 1; n <= 70 * 20; n++) {
			double t = n * 0.05;
			HuCarry.Tick o = c.tick(t, feet, !(sneakAfter && t > 30.0), false, true);
			if (o.carry != null) {
				if (Double.isNaN(pickedAt)) {
					pickedAt = t;
				}
				for (int i = 0; i < 3; i++) {
					assertTrue(Math.abs(o.carry[i]) <= 3.5001, "a step of " + o.carry[i]);
				}
				feet[0] += o.carry[0];
				feet[1] += o.carry[1];
				feet[2] += o.carry[2];
				if (t > 20.0 && t < 45.0) {
					eyeMin = Math.min(eyeMin, Math.hypot(feet[0] - 0.5, feet[2] - 0.5));
				}
			}
			if (o.throwV != null) {
				thrown[0] = t;
				thrown[1] = o.throwV[0];
				thrown[2] = o.throwV[1];
				thrown[3] = o.throwV[2];
				break;
			}
			if (c.over(t)) {
				break;
			}
		}
		return new double[] {pickedAt, eyeMin};
	}

	@Test
	void theWindCarriesThePlayerRoundTheEyewallAndThrowsThem() {
		double[] thrown = new double[4];
		double[] r = carryRun(new double[] {0.5, 66.0, 100.5}, false, thrown);
		// (picked up as the front reaches them, at 100 out: about 22 s; never drawn into the eye; thrown at the fling's end)
		assertTrue(r[0] > 20.0 && r[0] < 26.0, "picked up at " + r[0]);
		assertTrue(r[1] > HuGeo.HU_R_EYE + 40.0, "drawn in to " + r[1]);
		assertEquals(HuGeo.HU_FLING + HuCarry.THROW, thrown[0], 0.06);
		assertTrue(thrown[2] > 0.5 && Math.hypot(thrown[1], thrown[3]) > 2.5, "thrown with " + thrown[1] + " " + thrown[2] + " " + thrown[3]);
	}

	@Test
	void noOneInTheEyeOrBeyondTheWindsReachIsCarried() {
		double[] thrown = new double[4];
		assertTrue(Double.isNaN(carryRun(new double[] {0.5, 66.0, 15.5}, false, thrown)[0]));
		assertTrue(Double.isNaN(carryRun(new double[] {0.5, 66.0, 260.5}, false, thrown)[0]));
	}

	@Test
	void onlyASneakHeldLetsGo() {
		double[] thrown = new double[4];
		carryRun(new double[] {0.5, 66.0, 100.5}, true, thrown);
		assertEquals(0.0, thrown[0], 0.0, "no throw once they broke free");
	}
}
