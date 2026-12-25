package dev.orbital.parity;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.world.Columns;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * Every laser's camera jolts and shoves, as Horizon 0.5.20's plan makes them: `shakes-0.5.20.txt` holds, for each laser and each
 * scenario, the `shake` (when, how hard 0-1, how long) and `shove` (when, from where, out, up, reach) lines of the Rust dump
 * (tools/parity: the target is block (10, 64, -3), the player (10.5, 66, Z), the shader seed 37, terrain off, over land.txt.gz). The
 * Java plan, played as ParityDump plays it, must write exactly those lines: a laser with no jolt, one at the wrong time or too soft,
 * one that does not fall off with distance as Horizon's does, fails here. (Regenerate the table from a 0.5.20 checkout with the
 * parity dump: see tools/parity/README.md, "The shake table".)
 *
 * <p>Block header: `== laser scenario variant Z`; then that scenario's lines.
 */
class ShakeTableTest {
	private record Block(String laser, String name, boolean terrain, int variant, double z, int ox, int oz, String land, List<String> lines) {}

	private static final String TABLE = "/dev/orbital/parity/shakes-0.5.20.txt";

	private static List<Block> table() throws Exception {
		List<Block> out = new ArrayList<>();
		try (BufferedReader r = new BufferedReader(new InputStreamReader(ShakeTableTest.class.getResourceAsStream(TABLE), StandardCharsets.UTF_8))) {
			String line;
			String[] head = null;
			List<String> lines = null;
			while ((line = r.readLine()) != null) {
				if (line.startsWith("== ")) {
					if (head != null) {
						out.add(block(head, lines));
					}
					head = line.split(" ");
					lines = new ArrayList<>();
				} else if (!line.isEmpty() && !line.startsWith("#")) {
					lines.add(line);
				}
			}
			if (head != null) {
				out.add(block(head, lines));
			}
		}
		return out;
	}

	private static Block block(String[] h, List<String> lines) {
		return new Block(h[1], h[2], h[3].equals("1"), Integer.parseInt(h[4]), Double.parseDouble(h[5]), Integer.parseInt(h[6]), Integer.parseInt(h[7]), h[8], lines);
	}

	/** The scenario's shake and shove lines, as the Java plan writes them. */
	private static List<String> played(ParityLand land, Block b) throws Exception {
		Laser laser = Laser.byKey(b.laser);
		Assertions.assertNotNull(laser, "no laser " + b.laser);
		Columns.clear();
		land.offset(b.ox, b.oz);
		land.water = laser.key().equals("earthquake");
		land.lake = land.water && b.variant == 1;
		land.tx = 10 + b.ox;
		land.tz = -3 + b.oz;
		List<Plan.Ev> ev = LaserParityTest.plan(laser, b.terrain, new double[] {10.5 + b.ox, 66.0, b.z + b.oz}, b.variant, b.ox, b.oz, 37.0f);
		List<String> problems = new ArrayList<>();
		StringWriter w = new StringWriter();
		ParityDump.play(ev, land, problems, w, ParityDump.Limits.of(laser.length()));
		List<String> got = new ArrayList<>();
		for (String l : w.toString().split("\n")) {
			if (l.startsWith("shake ") || l.startsWith("shove ")) {
				got.add(l);
			}
		}
		return got;
	}

	/** The land files compare.py's scenarios use (committed: the small one; the others `make_land.py --big` and `--village` make, git-ignored). */
	private static final java.util.Map<String, String> LANDS = java.util.Map.of("small", "land.txt.gz", "big", "land-big.txt.gz", "village", "land-village.txt.gz");

	@Test
	void everyLasersJoltsAndShovesAreHorizons() throws Exception {
		Path small = Path.of("tools/parity/" + LANDS.get("small"));
		Assumptions.assumeTrue(Files.exists(small), "the parity land");
		java.util.Map<String, ParityLand> lands = new java.util.HashMap<>();
		List<Block> blocks = table();
		Assertions.assertTrue(blocks.size() > 100, "the table: " + blocks.size());
		List<String> bad = new ArrayList<>();
		java.util.Set<String> lasers = new java.util.TreeSet<>();
		int played = 0, skipped = 0;
		for (Block b : blocks) {
			Path file = Path.of("tools/parity/" + LANDS.get(b.land));
			if (!Files.exists(file)) {
				// (a scenario on a land that is not made here: `python3 tools/parity/make_land.py --big` / `--village` make them)
				skipped++;
				continue;
			}
			ParityLand land = lands.get(b.land);
			if (land == null) {
				land = ParityLand.load(file);
				lands.put(b.land, land);
			}
			lasers.add(b.laser);
			played++;
			List<String> got = played(land, b);
			if (!got.equals(b.lines)) {
				int i = 0;
				while (i < got.size() && i < b.lines.size() && got.get(i).equals(b.lines.get(i))) {
					i++;
				}
				bad.add(b.laser + " " + b.name + (b.terrain ? " (terrain on)" : "") + ": Horizon has " + b.lines.size() + " lines, Java " + got.size() + "; first difference at line " + (i + 1)
						+ "\n      Horizon: " + (i < b.lines.size() ? b.lines.get(i) : "(none)") + "\n      Java:    " + (i < got.size() ? got.get(i) : "(none)"));
			}
		}
		// every laser but the Naughty List (the port's own: Horizon has none) and the Orrery (tools/parity/compare.py orrery: Horizon's own dumps, its branch) is in the table, and every one of them jolts
		for (Laser l : Laser.ALL) {
			if (!l.key().equals("orrery") && !l.key().equals("naughtylist") && l != Laser.PLASMA) { // (the Naughty List and the remade Plasma: Java alone)
				Assertions.assertTrue(lasers.contains(l.key()), l.key() + " is in the table");
			}
		}
		System.out.println("shake table: " + played + " scenarios played, " + skipped + " on a land that is not here");
		Assertions.assertTrue(bad.isEmpty(), () -> bad.size() + " scenarios differ:\n  " + String.join("\n  ", bad));
	}
}
