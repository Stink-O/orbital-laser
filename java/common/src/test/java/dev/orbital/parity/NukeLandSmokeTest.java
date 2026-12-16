package dev.orbital.parity;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.nuke.NukePlan;
import dev.orbital.world.Columns;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Plays the Nuke's plan with terrain on over the synthetic land and writes the dump (build/parity/java-nuke-smoke.txt). */
@Tag("parity")
class NukeLandSmokeTest {
	@Test
	void play() throws Exception {
		Path out = Path.of(System.getProperty("parity.out", "build/parity"));
		Files.createDirectories(out);
		ParityLand land = ParityLand.load(Path.of(System.getProperty("parity.land", "tools/parity/land.txt.gz")));
		Columns.clear();
		List<Plan.Ev> ev = NukePlan.plan(Laser.NUKE, 10, 64, -3, 10.5, 65.0, -2.5, true, "minecraft:overworld", 37.0f,
				new double[] {10.5, 66.0, 300.0}, false);
		List<String> problems = new ArrayList<>();
		long t0 = System.nanoTime();
		String dump = ParityDump.play(ev, land, problems);
		System.out.println("nuke smoke: " + ParityDump.kinds(dump) + " in " + (System.nanoTime() - t0) / 1_000_000 + " ms");
		Files.writeString(out.resolve("java-nuke-smoke.txt"), dump);
		Assertions.assertTrue(problems.isEmpty(), () -> String.join("\n", problems.subList(0, Math.min(5, problems.size()))));
	}
}
