package dev.orbital.parity;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.world.Columns;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * How much a plan costs to work out: for the first five lasers (the standard three, the Meteor Storm, the Mothership), the plan
 * as Strike.start makes it (the fire tick's work) and then every stage of it run as it comes due (the later ticks' work), timed
 * (median and p90 of many runs, after a warm-up), its allocation counted (the thread's allocated bytes) and the heap it holds
 * (what Strike keeps queued at the fire: the plan as returned; and every event of the strike, stages run). With a Java Flight
 * Recorder recording of the timed runs, its allocation samples summed by class. Off unless BENCH_OUT is set:
 * <pre>
 * BENCH_OUT=DIR ./gradlew :common:parityDump --tests dev.orbital.parity.PlanBenchTest
 * </pre>
 */
@Tag("parity")
class PlanBenchTest {
	private record Case(String laser, String name, boolean terrain, int variant, double z) {}

	private static final List<Case> CASES = List.of(
			new Case("plasma", "near", true, 0, 300), new Case("plasma", "noterrain", false, 0, 300),
			new Case("godly", "near", true, 0, 300), new Case("godly", "noterrain", false, 0, 300),
			new Case("blackhole", "near", true, 0, 300), new Case("blackhole", "noterrain", false, 0, 300),
			new Case("meteor", "near", true, 0, 300), new Case("meteor", "noterrain", false, 0, 300),
			new Case("mothership", "main", true, 0, 300), new Case("mothership", "noterrain", false, 0, 300));

	private record Node(float t, long seq, Plan.Ev ev) {}

	/** Every stage run in time order (no land: these five read none); returns every event made, stages included. */
	static List<Plan.Ev> expand(List<Plan.Ev> top) {
		List<Plan.Ev> all = new ArrayList<>(top.size() * 8);
		PriorityQueue<Node> q = new PriorityQueue<>((a, b) -> {
			int c = Float.compare(a.t, b.t);
			return c != 0 ? c : Long.compare(a.seq, b.seq);
		});
		long seq = 0;
		for (Plan.Ev e : top) {
			q.add(new Node(e.t(), seq++, e));
		}
		while (!q.isEmpty()) {
			Plan.Ev e = q.poll().ev;
			all.add(e);
			if (e.job() != null) {
				for (Plan.Ev m : e.job().get()) {
					q.add(new Node(m.t(), seq++, m));
				}
			}
		}
		return all;
	}

	private static List<Plan.Ev> plan(Case c) {
		Columns.clear();
		return LaserParityTest.plan(Laser.byKey(c.laser), c.terrain, new double[] {10.5, 66.0, c.z}, c.variant, 0, 0, 37.0f);
	}

	private static long used() {
		Runtime r = Runtime.getRuntime();
		for (int i = 0; i < 4; i++) {
			System.gc();
		}
		return r.totalMemory() - r.freeMemory();
	}

	@Test
	void bench() throws Exception {
		String outDir = System.getenv("BENCH_OUT");
		Assumptions.assumeTrue(outDir != null && !outDir.isEmpty(), "BENCH_OUT not set");
		Path out = Path.of(outDir);
		Files.createDirectories(out);
		int warm = Integer.parseInt(System.getenv().getOrDefault("BENCH_WARM", "40"));
		int reps = Integer.parseInt(System.getenv().getOrDefault("BENCH_REPS", "60"));
		com.sun.management.ThreadMXBean mx = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
		long tid = Thread.currentThread().threadId();
		StringBuilder table = new StringBuilder(
				"laser scenario | events (all) | fire ms p50 / p90 | stages ms p50 / p90 | fire alloc KB | stages alloc KB | held at fire KB | all events KB\n");
		jdk.jfr.Recording rec = new jdk.jfr.Recording(jdk.jfr.Configuration.getConfiguration("profile"));
		rec.enable("jdk.ObjectAllocationSample").with("throttle", "1000/s");
		Path jfr = out.resolve("plans.jfr");
		for (Case c : CASES) {
			for (int i = 0; i < warm; i++) {
				expand(plan(c));
			}
		}
		rec.start();
		for (Case c : CASES) {
			long[] fire = new long[reps], stages = new long[reps];
			long fireAlloc = 0, stageAlloc = 0;
			int n = 0;
			for (int i = 0; i < reps; i++) {
				long a0 = mx.getThreadAllocatedBytes(tid);
				long t0 = System.nanoTime();
				List<Plan.Ev> top = plan(c);
				long t1 = System.nanoTime();
				long a1 = mx.getThreadAllocatedBytes(tid);
				List<Plan.Ev> all = expand(top);
				long t2 = System.nanoTime();
				long a2 = mx.getThreadAllocatedBytes(tid);
				fire[i] = t1 - t0;
				stages[i] = t2 - t1;
				fireAlloc += a1 - a0;
				stageAlloc += a2 - a1;
				n = all.size();
			}
			java.util.Arrays.sort(fire);
			java.util.Arrays.sort(stages);
			long base = used();
			List<Plan.Ev> held = plan(c);
			long heldBytes = used() - base;
			List<Plan.Ev> all = expand(held);
			long allBytes = used() - base;
			table.append(String.format(Locale.ROOT, "%s %s | %d | %.3f / %.3f | %.3f / %.3f | %d | %d | %d | %d%n", c.laser, c.name, n,
					fire[reps / 2] / 1e6, fire[reps * 9 / 10] / 1e6, stages[reps / 2] / 1e6, stages[reps * 9 / 10] / 1e6,
					fireAlloc / reps / 1024, stageAlloc / reps / 1024, heldBytes / 1024, allBytes / 1024));
			if (held.size() + all.size() < 0) {
				System.out.println(); // (kept reachable until measured)
			}
		}
		rec.stop();
		rec.dump(jfr);
		rec.close();
		// the allocation samples (their weights: an estimate of the bytes) by what allocated them: the first frame of the mod's own
		// code (the bench's own playback set apart), and the class allocated
		Map<String, Long> bySite = new HashMap<>(), byClass = new HashMap<>();
		long total = 0, mod = 0;
		for (jdk.jfr.consumer.RecordedEvent e : jdk.jfr.consumer.RecordingFile.readAllEvents(jfr)) {
			if (!e.getEventType().getName().equals("jdk.ObjectAllocationSample") || e.getStackTrace() == null) {
				continue;
			}
			String site = null;
			for (jdk.jfr.consumer.RecordedFrame f : e.getStackTrace().getFrames()) {
				String c = f.getMethod().getType().getName();
				if (c.startsWith("dev.orbital.")) {
					site = c.substring(c.lastIndexOf('.') + 1) + "." + f.getMethod().getName();
					break;
				}
			}
			if (site == null) {
				continue;
			}
			long w = e.getLong("weight");
			total += w;
			if (!site.startsWith("PlanBenchTest")) {
				mod += w;
			}
			bySite.merge(site, w, Long::sum);
			byClass.merge(e.getClass("objectClass").getName(), w, Long::sum);
		}
		long all = Math.max(1, total);
		table.append("\nJFR allocation samples under the mod's code, all timed runs: ").append(total >> 20).append(" MB (the plans' own: ")
				.append(mod >> 20).append(" MB)\n  by site:\n");
		bySite.entrySet().stream().sorted((a, b) -> Long.compare(b.getValue(), a.getValue())).limit(12)
				.forEach(e -> table.append(String.format(Locale.ROOT, "  %5.1f%% %s%n", 100.0 * e.getValue() / all, e.getKey())));
		table.append("  by class:\n");
		byClass.entrySet().stream().sorted((a, b) -> Long.compare(b.getValue(), a.getValue())).limit(10)
				.forEach(e -> table.append(String.format(Locale.ROOT, "  %5.1f%% %s%n", 100.0 * e.getValue() / all, e.getKey())));
		System.out.println(table);
		Files.writeString(out.resolve("bench.txt"), table);
	}
}
