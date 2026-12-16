package dev.orbital.parity;

import dev.orbital.Laser;
import dev.orbital.Plan;
import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;
import java.util.TreeMap;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * How long the Planet Killer's stages take: its plan played as the game does (every stage due in a tick worked out in that
 * tick), the plan run twice so the second pass is warm. Prints each tick's stage work over 8 ms and the worst stage. Run with
 * `./gradlew parityDump --tests '*PkStageTimes*'`; it asserts nothing.
 */
@Tag("parity")
class PkStageTimes {
	private record Node(float t, long seq, Plan.Ev ev) {}

	@Test
	void times() {
		Laser laser = Laser.byKey("planetkiller");
		for (int pass = 0; pass < 2; pass++) {
			long t0 = System.nanoTime();
			List<Plan.Ev> first = dev.orbital.planetkiller.PkPlan.plan(laser, 10, 64, -3, 10.5, 65.0, -2.5, true, "minecraft:overworld", 37.0f,
					new double[] {10.5, 66.0, 150.0}, 0);
			System.out.println("PK plan " + (System.nanoTime() - t0) / 1_000_000 + " ms");
			PriorityQueue<Node> q = new PriorityQueue<>((a, b) -> a.t != b.t ? Float.compare(a.t, b.t) : Long.compare(a.seq, b.seq));
			long[] seq = {0};
			for (Plan.Ev e : first) {
				q.add(new Node(e.t(), seq[0]++, e));
			}
			TreeMap<Integer, Long> perTick = new TreeMap<>();
			long worst = 0;
			float worstAt = 0;
			long blocks = 0;
			while (!q.isEmpty()) {
				Plan.Ev e = q.poll().ev;
				if (e.job() != null) {
					long s = System.nanoTime();
					List<Plan.Ev> more = e.job().get();
					long d = System.nanoTime() - s;
					perTick.merge((int) Math.floor(e.t() / 0.05f), d, Long::sum);
					if (d > worst) {
						worst = d;
						worstAt = e.t();
					}
					for (Plan.Ev m : more) {
						q.add(new Node(m.t(), seq[0]++, m));
					}
				}
			}
			if (pass == 1) {
				List<String> bad = new ArrayList<>();
				perTick.forEach((k, v) -> {
					if (v > 8_000_000L) {
						bad.add(String.format("%.2f s: %d ms", k * 0.05, v / 1_000_000));
					}
				});
				long total = perTick.values().stream().mapToLong(Long::longValue).sum();
				System.out.println("PK stage work total " + total / 1_000_000 + " ms; worst stage " + worst / 1_000_000 + " ms at " + worstAt + " s; ticks over 8 ms: " + bad.size());
				System.out.println("PK " + String.join(", ", bad.subList(0, Math.min(40, bad.size()))));
			}
		}
	}
}
