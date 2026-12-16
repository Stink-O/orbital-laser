package dev.orbital.parity;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.world.Columns;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * How long a laser's whole plan takes to work out on the CPU, land and all: the plan made, then every stage run as it comes due,
 * reads and surveys answered from the synthetic land at once (as GoldenPlanTest plays it, without writing anything down), timed
 * end to end, many runs after a warm-up; the median and p90 printed. For before/after numbers of a change to the code a plan runs
 * through (the shared Rust helpers of wave 2: docs/round-2026-12-04-refactor/w2-helpers.md). Off unless PLANCPU is set:
 * <pre>
 * PLANCPU=nuke,crystalbloom,hurricane PLANCPU_WARM=8 PLANCPU_REPS=25 ./gradlew :common:parityDump --tests dev.orbital.parity.PlanCpuTest
 * </pre>
 */
@Tag("parity")
class PlanCpuTest {
	/** The land each laser's parity scenarios use (compare.py's), and its near scenario's player z. */
	private static final Map<String, String> LAND = Map.ofEntries(Map.entry("nuke", "land-big.txt.gz"), Map.entry("rod", "land-big.txt.gz"),
			Map.entry("crystalbloom", "land-big.txt.gz"), Map.entry("planetkiller", "land-big.txt.gz"), Map.entry("sinkhole", "land-big.txt.gz"),
			Map.entry("hurricane", "land-village.txt.gz"), Map.entry("payload", "land.txt.gz"), Map.entry("supercell", "land.txt.gz"),
			Map.entry("downfall", "land.txt.gz"), Map.entry("carpetbomb", "land-big.txt.gz"), Map.entry("skybreak", "land-big.txt.gz"),
			Map.entry("tsunami", "land-big.txt.gz"), Map.entry("worldeater", "land-big.txt.gz"), Map.entry("colossi", "land-big.txt.gz"));

	private record Node(float t, long seq, Plan.Ev ev) {}

	/** One whole play of the laser's near scenario (terrain on, the player 300 off); returns how many events it made. */
	private static long play(ParityLand land, Laser laser) {
		Columns.clear();
		land.offset(0, 0);
		land.water = laser.key().equals("earthquake");
		land.lake = false;
		land.tx = 10;
		land.tz = -3;
		List<Plan.Ev> ev = LaserParityTest.plan(laser, true, new double[] {10.5, 66.0, 300.0}, 0, 0, 0, 37.0f);
		PriorityQueue<Node> q = new PriorityQueue<>((a, b) -> {
			int c = Float.compare(a.t, b.t);
			return c != 0 ? c : Long.compare(a.seq, b.seq);
		});
		long seq = 0, n = 0;
		for (Plan.Ev e : ev) {
			q.add(new Node(e.t(), seq++, e));
		}
		float stop = laser.length() + 120f;
		while (!q.isEmpty()) {
			Plan.Ev e = q.poll().ev;
			n++;
			if (e.t() > stop && e.t() < 1.0e8f) {
				break;
			}
			if (e.job() != null) {
				for (Plan.Ev m : e.job().get()) {
					q.add(new Node(m.t(), seq++, m));
				}
			} else if (e.cmd() == null) {
				switch (e.act()) {
					case Plan.Edit ed -> {
						if (ed.blocks().made != null) {
							ed.blocks().made.run();
						}
					}
					case Plan.Read r -> Columns.testAnswer(r.tag(), land.answer(r.xz(), r.below(), r.above()));
					case Plan.Survey sv -> {
						int[] h = new int[sv.xz().length / 2];
						for (int i = 0; i < h.length; i++) {
							h[i] = land.ground(sv.xz()[2 * i], sv.xz()[2 * i + 1]);
						}
						Columns.testGround(sv.tag(), h);
					}
					default -> {
					}
				}
			}
		}
		return n;
	}

	@Test
	void time() throws Exception {
		String set = System.getenv("PLANCPU");
		Assumptions.assumeTrue(set != null && !set.isEmpty(), "PLANCPU not set");
		int warm = Integer.parseInt(System.getenv().getOrDefault("PLANCPU_WARM", "8"));
		int reps = Integer.parseInt(System.getenv().getOrDefault("PLANCPU_REPS", "25"));
		Path parity = Path.of(System.getProperty("user.dir")).resolve("tools/parity");
		if (!Files.isDirectory(parity)) {
			parity = Path.of(System.getProperty("user.dir")).getParent().resolve("tools/parity");
		}
		List<String> lines = new ArrayList<>();
		for (String key : set.split(",")) {
			Laser laser = Laser.byKey(key);
			ParityLand land = ParityLand.load(parity.resolve(LAND.getOrDefault(key, "land-big.txt.gz")));
			long events = 0;
			for (int i = 0; i < warm; i++) {
				events = play(land, laser);
			}
			long[] ns = new long[reps];
			for (int i = 0; i < reps; i++) {
				long t0 = System.nanoTime();
				play(land, laser);
				ns[i] = System.nanoTime() - t0;
			}
			Arrays.sort(ns);
			String line = String.format(Locale.ROOT, "plancpu %s near: %d events, ms p50 %.2f p90 %.2f min %.2f (%d runs after %d)", key, events,
					ns[reps / 2] / 1e6, ns[reps * 9 / 10] / 1e6, ns[0] / 1e6, reps, warm);
			System.out.println(line);
			lines.add(line);
		}
		String out = System.getenv("PLANCPU_OUT");
		if (out != null && !out.isEmpty()) {
			Files.write(Path.of(out), lines);
		}
	}
}
