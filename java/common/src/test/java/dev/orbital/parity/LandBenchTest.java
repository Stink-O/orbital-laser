package dev.orbital.parity;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.world.Columns;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.PriorityQueue;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * What the land lasers' plans cost to work out (the shared land engine's lasers: the Rod, the Nuke, the Convergence, the Six
 * Stars, the Fold; `dev.orbital.land`): each plan played as GoldenPlanTest plays it over the big synthetic land (a stage when it
 * is due, every read answered at once), only the stages' own work timed (the answers are made outside the clock), many runs after
 * a warm-up. Per laser: the median and p90 of the whole plan's stage time, the median of its dearest single stage, and the
 * allocation a run. Off unless LAND_BENCH_OUT is set:
 * <pre>
 * LAND_BENCH_OUT=DIR [LAND_BENCH_WARM=3 LAND_BENCH_REPS=11 LAND_BENCH_LASERS=rod,nuke] ./gradlew :common:parityDump --tests dev.orbital.parity.LandBenchTest
 * </pre>
 */
@Tag("parity")
class LandBenchTest {
	private record Node(float t, long seq, Plan.Ev ev) {}

	/** One run's numbers: every stage's time summed, the dearest stage, the bytes allocated in stages, how many events. */
	private record Run(long stages, long worst, long alloc, long events) {}

	private static Run play(ParityLand land, Laser laser, com.sun.management.ThreadMXBean mx, long tid) {
		Columns.clear();
		land.offset(0, 0);
		land.water = false;
		land.lake = false;
		land.tx = 10;
		land.tz = -3;
		long a0 = mx.getThreadAllocatedBytes(tid);
		long t0 = System.nanoTime();
		List<Plan.Ev> ev = LaserParityTest.plan(laser, true, new double[] {10.5, 66.0, 300.0}, 0, 0, 0, 37.0f);
		long stages = System.nanoTime() - t0, worst = stages;
		long alloc = mx.getThreadAllocatedBytes(tid) - a0;
		PriorityQueue<Node> q = new PriorityQueue<>((a, b) -> {
			int c = Float.compare(a.t, b.t);
			return c != 0 ? c : Long.compare(a.seq, b.seq);
		});
		long seq = 0, events = 0;
		for (Plan.Ev e : ev) {
			q.add(new Node(e.t(), seq++, e));
		}
		float stop = laser.length() + 120f;
		while (!q.isEmpty()) {
			Plan.Ev e = q.poll().ev;
			events++;
			if (e.t() > stop && e.t() < 1.0e8f) {
				break;
			}
			if (e.job() != null) {
				long b0 = mx.getThreadAllocatedBytes(tid);
				long s0 = System.nanoTime();
				List<Plan.Ev> more = e.job().get();
				long d = System.nanoTime() - s0;
				alloc += mx.getThreadAllocatedBytes(tid) - b0;
				stages += d;
				worst = Math.max(worst, d);
				for (Plan.Ev m : more) {
					q.add(new Node(m.t(), seq++, m));
				}
			} else if (e.act() instanceof Plan.Read r) {
				Columns.testAnswer(r.tag(), land.answer(r.xz(), r.below(), r.above()));
			} else if (e.act() instanceof Plan.Survey sv) {
				int[] h = new int[sv.xz().length / 2];
				for (int i = 0; i < h.length; i++) {
					h[i] = land.ground(sv.xz()[2 * i], sv.xz()[2 * i + 1]);
				}
				Columns.testGround(sv.tag(), h);
			} else if (e.act() instanceof Plan.Edit ed && ed.blocks().made != null) {
				ed.blocks().made.run();
			}
		}
		return new Run(stages, worst, alloc, events);
	}

	@Test
	void bench() throws Exception {
		String outDir = System.getenv("LAND_BENCH_OUT");
		Assumptions.assumeTrue(outDir != null && !outDir.isEmpty(), "LAND_BENCH_OUT not set");
		Path out = Path.of(outDir);
		Files.createDirectories(out);
		int warm = Integer.parseInt(System.getenv().getOrDefault("LAND_BENCH_WARM", "3"));
		int reps = Integer.parseInt(System.getenv().getOrDefault("LAND_BENCH_REPS", "11"));
		List<String> lasers = List.of(System.getenv().getOrDefault("LAND_BENCH_LASERS", "rod,nuke,convergence,sixstars,fold").split(","));
		Path parity = Path.of(System.getProperty("user.dir")).resolve("tools/parity");
		ParityLand land = ParityLand.load(parity.resolve("land-big.txt.gz"));
		com.sun.management.ThreadMXBean mx = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
		long tid = Thread.currentThread().threadId();
		StringBuilder table = new StringBuilder("laser | events | stages ms p50 / p90 | dearest stage ms p50 | alloc MB a run\n");
		for (String key : lasers) {
			Laser laser = Laser.byKey(key);
			for (int i = 0; i < warm; i++) {
				play(land, laser, mx, tid);
			}
			long[] st = new long[reps], wo = new long[reps];
			long alloc = 0, events = 0;
			for (int i = 0; i < reps; i++) {
				Run r = play(land, laser, mx, tid);
				st[i] = r.stages;
				wo[i] = r.worst;
				alloc += r.alloc;
				events = r.events;
			}
			Arrays.sort(st);
			Arrays.sort(wo);
			String line = String.format(Locale.ROOT, "%s | %d | %.1f / %.1f | %.2f | %.1f", key, events, st[reps / 2] / 1e6, st[reps * 9 / 10] / 1e6,
					wo[reps / 2] / 1e6, alloc / (double) reps / (1 << 20));
			System.out.println("landbench " + line);
			table.append(line).append('\n');
			if ("1".equals(System.getenv("LAND_BENCH_JFR"))) {
				table.append(hotSpots(land, laser, mx, tid, out.resolve(key + ".jfr")));
			}
		}
		System.out.println(table);
		Files.writeString(out.resolve("landbench.txt"), table);
	}

	/**
	 * With LAND_BENCH_JFR=1: a few more runs under a Java Flight Recorder recording of CPU samples, summed by the innermost frame of
	 * the mod's own code (where the stages spend their time).
	 */
	private static String hotSpots(ParityLand land, Laser laser, com.sun.management.ThreadMXBean mx, long tid, Path jfr) throws Exception {
		jdk.jfr.Recording rec = new jdk.jfr.Recording();
		rec.enable("jdk.ExecutionSample").withPeriod(java.time.Duration.ofMillis(2));
		rec.start();
		for (int i = 0; i < 5; i++) {
			play(land, laser, mx, tid);
		}
		rec.stop();
		rec.dump(jfr);
		rec.close();
		java.util.Map<String, Long> self = new java.util.HashMap<>();
		long total = 0;
		for (jdk.jfr.consumer.RecordedEvent e : jdk.jfr.consumer.RecordingFile.readAllEvents(jfr)) {
			if (!e.getEventType().getName().equals("jdk.ExecutionSample") || e.getStackTrace() == null) {
				continue;
			}
			String site = null;
			for (jdk.jfr.consumer.RecordedFrame f : e.getStackTrace().getFrames()) {
				String c = f.getMethod().getType().getName();
				if (c.startsWith("dev.orbital.") && !c.contains(".parity.")) {
					site = c.substring(c.lastIndexOf('.') + 1) + "." + f.getMethod().getName();
					break;
				}
			}
			if (site != null) {
				self.merge(site, 1L, Long::sum);
				total++;
			}
		}
		long all = Math.max(total, 1);
		StringBuilder sb = new StringBuilder("  CPU samples in the mod's code (innermost frame), " + total + ":\n");
		self.entrySet().stream().sorted((a, b) -> Long.compare(b.getValue(), a.getValue())).limit(15)
				.forEach(en -> sb.append(String.format(Locale.ROOT, "  %5.1f%% %s%n", 100.0 * en.getValue() / all, en.getKey())));
		return sb.toString();
	}
}
