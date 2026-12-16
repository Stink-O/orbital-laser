package dev.orbital.parity;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.LaserSpec;
import dev.orbital.world.Columns;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * A Java laser against the Rust one: the scenarios given (tools/parity/compare.py passes the same list to the Rust side),
 * played over the same synthetic land, each written to `java-LASER[-name].txt` (`./gradlew parityDump`, then compare.py
 * reads them). The test itself asserts only that the plan could be played; compare.py judges the dumps.
 *
 * System properties (set by the `parityDump` task from -Plaser=, -Pscenarios=, -Pland=): `parity.laser` (a Laser key,
 * default payload), `parity.scenarios` (`name,terrain(0|1),variant,Z` joined with `:`: the player stands at
 * (10.5, 66, Z); an optional `,OX,OZ` moves target, player and land that far; variant is the approach, 1 the Payload's and the Nuke's alt blast; a scenario named `main` has no
 * file-name suffix), `parity.land`, `parity.out`.
 */
@Tag("parity")
class LaserParityTest {
	/**
	 * The Orrery's dump of Horizon's leaves the last 14 runs of its edit at 37.0100 s (the causeway's, the single blocks placed after it)
	 * out of its lines, its `edit` line counting them. The Java plan places them (OrWreck.stages), and its dump leaves the same runs out.
	 */
	static final boolean ORRERY_UNLISTED_PLACED = true;
	static final java.util.Map<String, Integer> ORRERY_UNLISTED = java.util.Map.of("37.0100", 14);

	private static final String PAYLOAD_SCENARIOS = "main,1,0,300:alt,1,1,300:noterrain,0,0,300:far,1,0,2500";

	/** The shader seed the dumps use: 37, or `PARITY_SEED` from the environment (rust/parity.rs reads the same). */
	static float seed() {
		String s = System.getenv("PARITY_SEED");
		return s == null || s.isEmpty() ? 37.0f : Float.parseFloat(s);
	}

	/** One laser's plan, called as Strike.start calls it (the target block (10, 64, -3), its point (10.5, 65, -2.5), shader seed `seed()`). */
	private static List<Plan.Ev> plan(Laser laser, boolean terrain, double[] me, int variant, int ox, int oz) {
		return plan(laser, terrain, me, variant, ox, oz, seed());
	}

	/** As above with the shader seed given (GoldenPlanTest plays several). */
	static List<Plan.Ev> plan(Laser laser, boolean terrain, double[] me, int variant, int ox, int oz, float seed) {
		int bx = 10 + ox, by = 64, bz = -3 + oz;
		double px = 10.5 + ox, py = 65.0, pz = -2.5 + oz;
		String dim = "minecraft:overworld";
		// (the Sinkhole's and the Sky Breaks' reads: the Rust test's answers carry the biome tints of a dappled forest east of x 40, the
		// plains' elsewhere: grass, foliage, water)
		if (laser == Laser.SINKHOLE) {
			dev.orbital.sinkhole.ShPlan.setTints((a, i) -> a.x(i) > 40 ? new int[] {0xDF6827, 0xE68E30, 0x375154} : new int[] {0x91BD59, 0x77AB2F, 0x3F76E4});
		} else if (laser == Laser.SKYBREAK) {
			dev.orbital.skybreak.SbPlan.setTints((a, i) -> a.x(i) > 40 ? new int[] {0xDF6827, 0xE68E30, 0x375154} : new int[] {0x91BD59, 0x77AB2F, 0x3F76E4});
		}
		// (the plan as the Rust's: `live` false, so the Earthquake's leaves out the hand lib.rs plays beside it; the variant is the
		// scenario's: the ship lasers' approach, the Payload's and the Nuke's blast, the Fold's crease pattern)
		return LaserSpec.require(laser).plan(new LaserSpec.Shot(laser, bx, by, bz, px, py, pz, terrain, dim, seed, me, variant, false, () -> null));
	}

	private static void scenario(ParityLand land, Laser laser, String name, boolean terrain, double[] me, int variant, int ox, int oz, Path out) throws Exception {
		Columns.clear();
		// (a scenario moved from the world's origin: target, player and land together)
		land.offset(ox, oz);
		// (the Earthquake's surveys carry the water over the ground, as ground.rs's do in the game; its variant 1 lays a made-up lake
		// over the land too, so its cut has water to seal and falls to draw: ParityLand.water, the Rust harness's `wet`)
		land.water = laser.key().equals("earthquake");
		land.lake = land.water && variant == 1;
		land.tx = 10 + ox;
		land.tz = -3 + oz;
		List<Plan.Ev> ev = plan(laser, terrain, new double[] {me[0] + ox, me[1], me[2] + oz}, variant, ox, oz);
		List<String> problems = new ArrayList<>();
		String file = name.equals("main") ? "java-" + laser.key() + ".txt" : "java-" + laser.key() + "-" + name + ".txt";
		// (written to its file as it goes and bounded as the Rust dump is: see ParityDump.Limits)
		java.util.TreeMap<String, Integer> kinds;
		try (java.io.Writer w = Files.newBufferedWriter(out.resolve(file))) {
			ParityDump.Limits lim = ParityDump.Limits.of(laser.length());
			kinds = ParityDump.play(ev, land, problems, w, laser == Laser.ORRERY && ORRERY_UNLISTED_PLACED ? lim.unlisting(ORRERY_UNLISTED) : lim);
		}
		System.out.println(laser.key() + " " + name + ": " + kinds);
		Assertions.assertTrue(problems.isEmpty(), () -> String.join("\n", problems.subList(0, Math.min(5, problems.size()))));
	}

	@Test
	void dump() throws Exception {
		String key = System.getProperty("parity.laser", "payload");
		Laser laser = Laser.byKey(key);
		Assertions.assertNotNull(laser, "no laser " + key);
		String landPath = System.getProperty("parity.land", "tools/parity/land.txt.gz");
		Path out = Path.of(System.getProperty("parity.out", "build/parity"));
		Files.createDirectories(out);
		ParityLand land = ParityLand.load(Path.of(landPath));
		Assertions.assertTrue(land.size() > 60000, "the land loaded: " + land.size());
		String scen = System.getProperty("parity.scenarios", "");
		for (String spec : (scen.isEmpty() ? PAYLOAD_SCENARIOS : scen).split(":")) {
			String[] f = spec.split(",");
			int ox = f.length >= 6 ? Integer.parseInt(f[4]) : 0, oz = f.length >= 6 ? Integer.parseInt(f[5]) : 0;
			scenario(land, laser, f[0], f[1].equals("1"), new double[] {10.5, 66.0, Double.parseDouble(f[3])}, Integer.parseInt(f[2]), ox, oz, out);
		}
	}
}
