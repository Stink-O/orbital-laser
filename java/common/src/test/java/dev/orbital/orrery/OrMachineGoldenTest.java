package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;

/**
 * Package B's machine ({@code OrMachine}) against Horizon's per-frame golden dumps of the same code
 * ({@code tools/parity/orrery-golden/rust-orrery-golden-seed{37,911}.txt.gz}: Horizon's {@code orrery_golden_dump}, every float as its f32
 * bits). Four cases a seed: {@code pure} (a fresh geo), {@code near}, {@code rider} (the player on an outer island) and {@code core} (on the
 * middle island: its own way of being ridden); each geo is built as a client builds it, from the announcement and then the facts the golden
 * gives (the lands, the knocks, the gears' ground, the dust and the fracture, the blows), as package A's {@code OrGoldenTest} does.
 *
 * <p><b>Compared</b>, per case: {@code boxes} (every float of the 2,600 boxes), the machine's {@code events} (when, where, kind); per frame
 * (16 strike seconds from 1 to 51): {@code poses} (every float of the 58 + 136 groups), {@code solid_words} (the shadows' rods and wheels:
 * all {@code OrWords.MC_LEN} words), {@code sparks} (their number and every float); {@code apply} and the pass's words are package A's test's
 * (it runs the machine from the same geo: {@code OrGoldenTest.everyFrameWithPackageBsMachineIsTheRusts}). Every comparison is in ulps (floats
 * lying between the two); each test prints how many floats were compared, how many were the same to the bit, and the worst difference and where.
 *
 * <p><b>The rider case's motion is the port's own</b> (the owner's decision, 2026-12-12; PARITY.md): Horizon hangs the rider's island still out past
 * the rings, the port takes it round the machine with its ring ({@code OrRideOrbitTest}), and the machine's arm holds it and drags after it, so
 * the {@code rider} case's events and per-frame poses, solids and sparks are not held to the dump ({@link #moving}); its boxes still are, and
 * every other case is the Rust's to the bit.
 *
 * <p><b>Not compared</b>: the shadows' map and poses (OrShadow: its own test), anything the golden does not hold (the machine at a moment
 * between the 16 frames: its other checks are the properties of {@code OrMachineTest}).
 */
class OrMachineGoldenTest {
	/** The widest a float of the machine's may differ from the Rust's, in ulps (what the dumps show is printed). */
	static final long MAX_ULPS = 0;

	/** One kind of float compared: how many, how many to the bit, the worst and where. */
	private static final class Stat {
		final String what;
		int n, exact;
		long worst;
		String where = "";

		Stat(String what) {
			this.what = what;
		}

		void see(String at, int wantBits, float mine) {
			float want = Float.intBitsToFloat(wantBits);
			long u = OrGolden.ulps(want, mine);
			n++;
			if (u == 0) {
				exact++;
			}
			if (u > worst) {
				worst = u;
				where = at + ": the Rust has " + want + " (" + Integer.toHexString(wantBits) + "), Java " + mine;
			}
		}

		void check() {
			assertTrue(worst <= MAX_ULPS, what + " differs by " + worst + " ulps at " + where);
		}

		@Override
		public String toString() {
			return what + " " + n + " floats, " + exact + " to the bit, worst " + worst + " ulps" + (worst > 0 ? " (" + where + ")" : "");
		}
	}

	/** The geo of a case as a client has it: the islands from the announcement, then the facts (as {@code OrGoldenTest.played}). */
	static OrGeo played(OrGolden.Case c) {
		return played(c, true);
	}

	/** {@link #played(OrGolden.Case)}; {@code gears} false leaves the great gears' ground unset, to be seated from the land (the plan's own stage). */
	static OrGeo played(OrGolden.Case c, boolean gears) {
		OrGeo g = OrGeo.of(new int[] {c.origin[0], c.origin[1] - 1, c.origin[2]}, c.player, c.seed, c.terrain);
		if (c.sky != null) {
			g.sky = new float[] {Float.intBitsToFloat(c.sky[0]), Float.intBitsToFloat(c.sky[1]), Float.intBitsToFloat(c.sky[2])};
		}
		if (c.name.equals("pure")) {
			return g;
		}
		float[] base = new float[OrGeo.OR_N], land = new float[3 * OrGeo.OR_N], landq = new float[4 * OrGeo.OR_N], rest = new float[3 * OrGeo.OR_N];
		for (int i = 0; i < OrGeo.OR_N; i++) {
			base[i] = c.base[i][0];
			System.arraycopy(c.land[i], 0, land, 3 * i, 3);
			System.arraycopy(c.landq[i], 0, landq, 4 * i, 4);
			System.arraycopy(c.rest[i], 0, rest, 3 * i, 3);
		}
		g.apply(new OrFacts.Land(base, land, landq, rest));
		float[] seats = new float[12];
		for (int k = 0; k < 4; k++) {
			if (gears && c.gear[k] != null) {
				seats[3 * k] = 1.0f;
				seats[3 * k + 1] = c.gear[k][0];
				seats[3 * k + 2] = c.gear[k][1];
			}
		}
		g.apply(new OrFacts.Gears(seats));
		for (float[] k : c.knocks) {
			g.addKnock((int) k[0], new OrGeo.Knock(k[1], k[2], new float[] {k[3], k[4], k[5]}, k[6]));
		}
		return g;
	}

	/** {@code boxes}: every float of {@code or_machine::boxes()} of each case, from the {@code b INDEX HEX VALUE} lines (package A's reader leaves them out). */
	static Map<String, int[]> boxBits(int seed) throws IOException {
		Map<String, int[]> out = new HashMap<>();
		try (BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(Files.newInputStream(OrGolden.file(seed))), StandardCharsets.UTF_8))) {
			String line, name = null;
			int[] cur = null;
			while ((line = r.readLine()) != null) {
				if (line.startsWith("case ")) {
					name = line.split(" ")[1];
				} else if (line.startsWith("boxes ")) {
					cur = new int[Integer.parseInt(line.split(" ")[1])];
					out.put(name, cur);
				} else if (line.startsWith("b ")) {
					String[] t = line.split(" ");
					cur[Integer.parseInt(t[1])] = OrGolden.bits(t[2]);
				} else if (line.startsWith("events ")) {
					cur = null;
				}
			}
		}
		return out;
	}

	private static List<String> cases(OrGolden gold) {
		assertEquals(List.of("pure", "near", "rider", "core"), new ArrayList<>(gold.cases.keySet()));
		return new ArrayList<>(gold.cases.keySet());
	}

	/** The cases whose machine in motion is held to the dump: all but {@code rider} (the port's rider's island goes round: see the class doc). */
	private static List<String> moving(OrGolden gold) {
		List<String> out = cases(gold);
		out.remove("rider");
		return out;
	}

	@Test
	void theMachinesBoxesAreTheRusts() throws IOException {
		for (int seed : new int[] {37, 911}) {
			OrGolden gold = OrGolden.load(seed);
			Map<String, int[]> boxes = boxBits(seed);
			Stat st = new Stat("seed " + seed + " boxes");
			for (String name : cases(gold)) {
				OrGolden.Case c = gold.cases.get(name);
				float[] mine = OrMachine.boxes(played(c));
				int[] want = boxes.get(name);
				assertEquals(c.boxesN, want.length, name + ": the dump's own count");
				assertEquals(want.length, mine.length, name + ": how many floats of boxes (" + want.length / 8 + " boxes in the Rust)");
				assertTrue(mine.length / 8 <= OrRender.MAX_BOXES, name + ": " + mine.length / 8 + " boxes");
				for (int k = 0; k < mine.length; k++) {
					st.see(name + " box " + k / 8 + "[" + k % 8 + "]", want[k], mine[k]);
				}
			}
			System.out.println("golden " + st);
			st.check();
		}
	}

	@Test
	void theMachinesEventsAreTheRusts() throws IOException {
		for (int seed : new int[] {37, 911}) {
			OrGolden gold = OrGolden.load(seed);
			Stat st = new Stat("seed " + seed + " events");
			int total = 0;
			for (String name : moving(gold)) {
				OrGolden.Case c = gold.cases.get(name);
				List<OrMachine.Event> mine = OrMachine.events(played(c));
				assertEquals(c.eventsN, c.events.size(), name + ": the dump's own count");
				assertEquals(c.events.size(), mine.size(), name + ": how many events");
				for (int n = 0; n < mine.size(); n++) {
					int[] want = c.events.get(n);
					OrMachine.Event e = mine.get(n);
					String at = name + " event " + n;
					assertEquals(want[4], e.kind(), at + " kind");
					st.see(at + " t", want[0], e.t());
					for (int k = 0; k < 3; k++) {
						st.see(at + " at[" + k + "]", want[1 + k], e.at()[k]);
					}
				}
				total += mine.size();
			}
			System.out.println("golden " + st + "; " + total + " events in 3 cases (not the rider's: the port's own), every kind and order the Rust's");
			st.check();
		}
	}

	@Test
	void everyFrameOfTheMachineIsTheRusts() throws IOException {
		for (int seed : new int[] {37, 911}) {
			OrGolden gold = OrGolden.load(seed);
			Stat poses = new Stat("seed " + seed + " poses"), solids = new Stat("solid_words"), sparks = new Stat("sparks");
			int frames = 0, sparkCount = 0;
			for (String name : moving(gold)) {
				OrGolden.Case c = gold.cases.get(name);
				OrGeo g = played(c);
				for (OrGolden.Frame f : c.frames) {
					String at = name + " t " + f.t;
					frames++;
					// poses: every float of every group
					float[] p = OrMachine.poses(g, f.t);
					assertEquals(f.posesN, p.length, at + " poses' length");
					for (int k = 0; k < p.length; k++) {
						poses.see(at + " pose " + k / 8 + "[" + k % 8 + "]", f.poses.getOrDefault(k, 0), p[k]);
					}
					for (int k : f.poses.keySet()) {
						assertTrue(k < p.length, at + " a pose word past the end: " + k);
					}
					// the shadows' solids: the header (counts), 40 rods of 8 and 4 wheels of 16
					int[] s = OrMachine.solidWords(g, f.t);
					assertEquals(f.solidsN, s.length, at + " solids' length");
					for (int k = 0; k < s.length; k++) {
						solids.see(at + " solid word " + k, f.solids.getOrDefault(k, 0), Float.intBitsToFloat(s[k]));
					}
					// the sparks: how many, then x, y, z and how hard of each (the hardest first)
					List<float[]> sp = OrMachine.sparks(g, f.t);
					assertEquals(f.sparksN, sp.size(), at + " how many sparks");
					assertTrue(sp.size() <= OrWords.SPARKS_MAX);
					for (int n = 0; n < sp.size(); n++) {
						for (int k = 0; k < 4; k++) {
							sparks.see(at + " spark " + n + "[" + k + "]", f.sparks.getOrDefault(4 * n + k, 0), sp.get(n)[k]);
						}
					}
					sparkCount += sp.size();
				}
			}
			System.out.println("golden " + poses + "; " + solids + "; " + sparks + " (" + sparkCount + " sparks) in " + frames + " frames of 3 cases (not the rider's: the port's own)");
			poses.check();
			solids.check();
			sparks.check();
		}
	}

	// ---- the great gears' seats (OrMachine.gearLooks, gearSeats) -------------------------------------------------------------

	/** The big parity land, which the golden's plans were played over: {@code tools/parity/land-big.txt.gz}, made by make_land.py as compare.py makes it when it is not there. */
	static Path landBig() throws IOException, InterruptedException {
		Path p = Path.of("tools/parity/land-big.txt.gz");
		if (!Files.exists(p)) {
			Process proc = new ProcessBuilder("python3", "tools/parity/make_land.py", "--big").redirectErrorStream(true).start();
			proc.getInputStream().readAllBytes();
			assertEquals(0, proc.waitFor(), "make_land.py --big");
		}
		return p;
	}

	static long colKey(int x, int z) {
		return ((long) x << 32) ^ (z & 0xFFFF_FFFFL);
	}

	/**
	 * The harness's {@code ground(x, z)} (strike/parity.rs; what its survey answers: one above the highest block that is not air, a plant, leaves or
	 * a fluid) of some columns of the land, read straight from the land file. Columns the file lacks are not in the map (not loaded).
	 */
	private static Map<Long, Integer> ground(Path land, Set<Long> want) throws IOException {
		Map<Long, Integer> out = new HashMap<>();
		try (BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(Files.newInputStream(land)), StandardCharsets.UTF_8))) {
			String line;
			while ((line = r.readLine()) != null) {
				String[] t = line.split(" ");
				int x = Integer.parseInt(t[0]), z = Integer.parseInt(t[1]);
				if (!want.contains(colKey(x, z))) {
					continue;
				}
				int top = Integer.parseInt(t[2]);
				int[] starts = new int[t.length - 3];
				String[] names = new String[t.length - 3];
				for (int i = 3; i < t.length; i++) {
					int c = t[i].indexOf(':');
					starts[i - 3] = Integer.parseInt(t[i].substring(0, c));
					names[i - 3] = t[i].substring(c + 1);
				}
				int found = starts[0];
				for (int y = top - 1; y >= starts[0]; y--) {
					String n = "minecraft:stone";
					for (int i = starts.length - 1; i >= 0; i--) {
						if (starts[i] <= y) {
							n = names[i];
							break;
						}
					}
					if (n.endsWith("air") || n.endsWith("_leaves") || n.endsWith("water") || n.endsWith("lava") || n.endsWith("short_grass") || n.endsWith("poppy")
							|| n.endsWith("fern") || n.endsWith("tall_grass") || n.endsWith("dead_bush")) {
						continue;
					}
					found = y + 1;
					break;
				}
				out.put(colKey(x, z), found);
			}
		}
		return out;
	}

	/**
	 * The plan's gear stage ({@code seat_gears}): the ground under each great gear's resting places read, and the gears seated on it. Each played
	 * case's geo is given its islands' lands (the facts) and not its gears' ground, which {@code gearSeats} works out from the parity land's heights
	 * at {@code gearLooks}' columns; it must come out as the Rust's (the golden's {@code geo gear} lines) to the bit, which also holds the columns
	 * {@code gearLooks} asks for to the Rust's (a different column would read another height).
	 */
	@Test
	void theGearsAreSeatedOnTheLandAsTheRustSeatsThem() throws Exception {
		Path land = landBig();
		for (int seed : new int[] {37, 911}) {
			OrGolden gold = OrGolden.load(seed);
			int seated = 0, unread = 0;
			for (String name : List.of("near", "rider", "core")) {
				OrGolden.Case c = gold.cases.get(name);
				OrGeo g = played(c, false);
				for (float[] none : g.gearGround) {
					assertTrue(none == null, "no gear seated yet");
				}
				List<int[]> looks = OrMachine.gearLooks(g);
				assertEquals(20, looks.size(), "five places for each of four gears");
				Set<Long> need = new HashSet<>();
				for (int[] l : looks) {
					need.add(colKey(g.origin[0] + l[0], g.origin[2] + l[1]));
				}
				Map<Long, Integer> heights = ground(land, need);
				OrMachine.gearSeats(g, (x, z) -> {
					Integer h = heights.get(colKey(g.origin[0] + x, g.origin[2] + z));
					return h == null ? Float.NaN : (float) (h - g.origin[1]);
				});
				for (int k = 0; k < 4; k++) {
					float[] want = c.gear[k], got = g.gearGround[k];
					assertEquals(want == null, got == null, seed + " " + name + " gear " + k + " seated or not");
					if (want == null) {
						unread++;
						continue;
					}
					for (int m = 0; m < 2; m++) {
						assertEquals(Float.floatToRawIntBits(want[m]), Float.floatToRawIntBits(got[m]), seed + " " + name + " gear " + k + " [" + m + "]: the Rust has " + want[m] + ", Java "
								+ got[m]);
					}
					seated++;
				}
			}
			System.out.println("golden seed " + seed + " gears: " + seated + " seated to the bit from the parity land, " + unread + " with nothing read");
			assertTrue(seated >= 8, "gears seated: " + seated);
		}
		// (a column not read is left out; with none read the gear is not seated)
		OrGeo g = played(OrGolden.load(37).cases.get("near"), false);
		OrMachine.gearSeats(g, (x, z) -> Float.NaN);
		for (float[] seat : g.gearGround) {
			assertTrue(seat == null);
		}
	}
}
