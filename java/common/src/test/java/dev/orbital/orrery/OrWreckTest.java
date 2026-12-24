package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Blocks;
import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;

/**
 * The wreck's star and the machine's wreck (OrMachine.wreck), against Horizon's plan dumps and by their properties.
 *
 * <p><b>Against the dumps</b> ({@code tools/parity/rust-orrery-{near,rider,core}.txt.gz}: Horizon's plan of the same strike, seed 37, the
 * player 300, 60 and 0 blocks off, every edit and every run of it as the game is told): the geo is the golden's (each case as the plan
 * leaves it) and the plan is made as the Rust makes it at the swap: the clockwork's twelve parts ({@code OrMachine.wreck} at 36.28 s and every
 * 0.03 s on), then the star's stages ({@code OrWreck.stages} from 36.73 s: its four parts at 36.98 s and its causeway at 37.01 s). What
 * comes out is compared run for run (position, height, block, the filter) with the dump's, as sets of lines for each moment. The star's two
 * edits are the Rust's, whose dump leaves some single blocks out of its lines (the star's fittings) though its header counts them: the
 * test takes the dump's lines to be a part of Java's, Java's extra lines to be single blocks and at most as many as the dump's header says it
 * left out, and that count to be 14, with the same number of runs as the header says.
 *
 * <p><b>By their properties</b>: the star's patches, their cooling to a crust with a few seams alight, the chamber's air, a way on foot from
 * the causeway's far end to the chamber's floor, what a tick of the wreck does, and the flags of the edits (never where the player is,
 * air where they would have been).
 *
 * <p><b>Not covered</b>: the tick's timing against the game, what the blocks look like, and the star's edits in a world (the engine's
 * {@code clearToAir} is its own test).
 */
class OrWreckTest {
	private static final float T0 = OrGeo.OR_T_SWAP - OrGeo.SWAP_LEAD;
	/** The single blocks the dump leaves out of its lines (the causeway's edit ends in them; its header counts them, and Java's edit has them). */
	private static final int ADDED = 14;

	private static String ts(float t) {
		return new BigDecimal((double) t).setScale(4, RoundingMode.HALF_EVEN).toPlainString();
	}

	/** One of the dump's edits at a moment: how many runs its header says, and its lines (without the moment). */
	private record DumpAt(int header, List<String> lines) {}

	private static Map<String, DumpAt> dump(String scenario, Set<String> moments) throws IOException {
		Map<String, int[]> header = new HashMap<>();
		Map<String, List<String>> lines = new HashMap<>();
		try (BufferedReader r = new BufferedReader(
				new InputStreamReader(new GZIPInputStream(Files.newInputStream(Path.of("tools/parity/rust-orrery-" + scenario + ".txt.gz"))), StandardCharsets.UTF_8))) {
			String line;
			while ((line = r.readLine()) != null) {
				boolean edit = line.startsWith("edit ");
				if (!edit && !line.startsWith("run ")) {
					continue;
				}
				int a = line.indexOf(' ') + 1, b = line.indexOf(' ', a);
				String t = line.substring(a, b);
				if (!moments.contains(t)) {
					continue;
				}
				if (edit) {
					int c = line.indexOf(' ', b + 1);
					header.computeIfAbsent(t, k -> new int[1])[0] += Integer.parseInt(line.substring(b + 1, c < 0 ? line.length() : c));
				} else {
					lines.computeIfAbsent(t, k -> new ArrayList<>()).add(line.substring(b + 1));
				}
			}
		}
		Map<String, DumpAt> out = new TreeMap<>();
		for (String t : moments) {
			out.put(t, new DumpAt(header.getOrDefault(t, new int[1])[0], lines.getOrDefault(t, List.of())));
		}
		return out;
	}

	/** The runs of an edit as the dump writes them: {@code x z y0 y1 A block only}. */
	private static void lines(Blocks b, List<String> out) {
		for (Blocks.Run r : b.runs) {
			out.add(r.x() + " " + r.z() + " " + r.y() + " " + (r.y() + r.height() - 1) + " " + (r.surface() ? "S" : "A") + " " + b.palette.get(r.block()) + " "
					+ (r.only() < 0 ? "-" : b.filters.get(r.only())));
		}
	}

	/** Plays a plan's stages in time order (a job gives the events it makes) and gives back the edits, by the moment. */
	private static Map<String, List<Blocks>> edits(Plan p) {
		record Item(float t, long n, Plan.Ev ev) {}
		PriorityQueue<Item> queue = new PriorityQueue<>((a, b) -> a.t != b.t ? Float.compare(a.t, b.t) : Long.compare(a.n, b.n));
		long[] n = {0};
		for (Plan.Ev e : p.ev) {
			queue.add(new Item(e.t(), n[0]++, e));
		}
		Map<String, List<Blocks>> out = new TreeMap<>();
		while (!queue.isEmpty()) {
			Item it = queue.poll();
			Plan.Ev e = it.ev;
			if (e.job() != null) {
				Supplier<List<Plan.Ev>> job = e.job();
				for (Plan.Ev more : job.get()) {
					queue.add(new Item(more.t(), n[0]++, more));
				}
			} else if (e.act() instanceof Plan.Edit edit) {
				out.computeIfAbsent(ts(e.t()), k -> new ArrayList<>()).add(edit.blocks());
			}
		}
		return out;
	}

	private static final String[][] SCENARIOS = {{"near", "300"}, {"rider", "60"}, {"core", "0"}};

	@Test
	void theMachinesWreckIsTheRusts() throws Exception {
		OrGolden gold = OrGolden.load(37);
		for (String[] s : SCENARIOS) {
			if (s[0].equals("rider")) {
				// (the rider's island, and the arm that holds it, go round the machine in the port, where Horizon hangs them (the owner's decision,
				// 2026-12-12; PARITY.md): the wreck of that arm is the port's own)
				continue;
			}
			OrGeo g = OrMachineGoldenTest.played(gold.cases.get(s[0]));
			Set<String> moments = new HashSet<>();
			Map<String, List<String>> mine = new TreeMap<>();
			int runs = 0;
			for (int part = 0; part < 12; part++) {
				Blocks b = OrMachine.wreck(g, part, 12);
				assertTrue(b.clearOfPlayer && !b.clearToAir, "the clockwork's wreck is laid clear of the player, as the Rust's");
				String t = ts(T0 + 1.0f + 0.03f * part);
				moments.add(t);
				lines(b, mine.computeIfAbsent(t, k -> new ArrayList<>()));
				runs += b.runs.size();
			}
			Map<String, DumpAt> want = dump(s[0], moments);
			int worstExtra = 0;
			for (String t : moments) {
				DumpAt d = want.get(t);
				assertEquals(d.header(), mine.get(t).size(), s[0] + " " + t + ": how many runs the edit has");
				List<String> a = new ArrayList<>(d.lines()), b = new ArrayList<>(mine.get(t));
				java.util.Collections.sort(a);
				java.util.Collections.sort(b);
				if (!a.equals(b)) {
					List<String> extra = new ArrayList<>(b);
					for (String l : a) {
						extra.remove(l);
					}
					worstExtra = Math.max(worstExtra, extra.size());
					assertTrue(a.size() + extra.size() == b.size() && extra.size() <= ADDED && extra.stream().allMatch(l -> l.split(" ")[2].equals(l.split(" ")[3])),
							s[0] + " " + t + ": the dump's " + a.size() + " lines against Java's " + b.size() + "; first extra " + (extra.isEmpty() ? "-" : extra.get(0)));
				}
			}
			System.out.println("plan dump " + s[0] + ": the clockwork's wreck, 12 parts, " + runs + " runs, equal to the dump's lines moment by moment (the most Java has beyond them in one: " + worstExtra
					+ ")");
		}
	}

	@Test
	void theStarsEditsAreTheRusts() throws Exception {
		OrGolden gold = OrGolden.load(37);
		for (String[] s : SCENARIOS) {
			OrGolden.Case c = gold.cases.get(s[0]);
			OrGeo g = OrMachineGoldenTest.played(c);
			double[] me = {10.5, 66.0, Double.parseDouble(s[1])};
			Plan p = new Plan(Laser.ORRERY, new Rng(7), g.origin[0], g.origin[1] - 1, g.origin[2]);
			OrWreck.stages(p, T0 + 1.45f, g, me, "minecraft:overworld", (x, z) -> false, null);
			Map<String, List<Blocks>> made = edits(p);
			float t0 = T0 + 1.45f;
			String parts = ts(t0 + 0.25f), way = ts(t0 + 0.28f);
			assertEquals(new java.util.TreeSet<>(List.of(parts, way)), made.keySet(), "the moments the star's edits go in");
			assertEquals(4, made.get(parts).size());
			assertEquals(1, made.get(way).size());
			Map<String, DumpAt> want = dump(s[0], Set.of(parts, way));
			for (String t : List.of(parts, way)) {
				List<String> mine = new ArrayList<>();
				for (Blocks b : made.get(t)) {
					assertTrue(b.clearOfPlayer && b.clearToAir, "the star's edits are laid clear of the player, air where they stand");
					lines(b, mine);
				}
				DumpAt d = want.get(t);
				assertEquals(d.header(), mine.size(), s[0] + " " + t + ": how many runs the edits have (the dump's header)");
				List<String> a = new ArrayList<>(d.lines()), b = new ArrayList<>(mine);
				java.util.Collections.sort(a);
				java.util.Collections.sort(b);
				List<String> extra = new ArrayList<>(b);
				for (String l : a) {
					assertTrue(extra.remove(l), s[0] + " " + t + ": the dump has a run Java does not: " + l);
				}
				int left = d.header() - a.size();
				assertTrue(extra.size() <= left, s[0] + " " + t + ": Java has " + extra.size() + " runs the dump does not, and the dump left out " + left);
				assertTrue(extra.stream().allMatch(l -> l.split(" ")[2].equals(l.split(" ")[3])), s[0] + " " + t + ": an extra run that is not a single block: " + extra);
				System.out.println("plan dump " + s[0] + " " + t + ": " + mine.size() + " runs, the dump's " + a.size() + " lines all there, " + extra.size() + " single blocks beyond them (the dump left out "
						+ left + ")");
			}
		}
	}

	// ---- properties -----------------------------------------------------------------------------------------------------------

	private static OrWreck.Star star(OrGolden.Case c, List<OrWreck.Patch> patches, Map<List<Integer>, String> world) {
		OrGeo g = OrMachineGoldenTest.played(c);
		OrWreck.Star star = new OrWreck.Star(g, OrMachine.lodged(g, OrWreck.choose(g, new double[] {10.5, 66.0, 300.0}, (x, z) -> false)).az);
		for (int part = 0; part < OrWreck.PARTS; part++) {
			lay(world, star.part(part, patches));
		}
		lay(world, star.causeway());
		return star;
	}

	private static void lay(Map<List<Integer>, String> world, Blocks b) {
		for (Blocks.Run r : b.runs) {
			for (int y = r.y(); y < r.y() + r.height(); y++) {
				world.put(List.of(r.x(), y, r.z()), b.palette.get(r.block()));
			}
		}
	}

	@Test
	void theStarCoolsToACrustWithSeams() throws IOException {
		for (int seed : new int[] {37, 911}) {
			OrGolden.Case c = OrGolden.load(seed).cases.get("near");
			List<OrWreck.Patch> patches = new ArrayList<>();
			star(c, patches, new HashMap<>());
			assertTrue(patches.size() > 800 && patches.size() < 6000, patches.size() + " patches");
			int[] hot = {OrWreck.FROG, OrWreck.PALE, OrWreck.GLOW};
			int[] lit = {OrWreck.FROG, OrWreck.PALE, OrWreck.GLOW, OrWreck.SHROOM, OrWreck.MAGMA};
			StringBuilder line = new StringBuilder("seed " + seed + ": " + patches.size() + " patches; white and yellow, orange and red, alight at");
			for (float s : new float[] {0.0f, 8.0f, 16.0f, 24.0f, 32.0f, 45.0f, 60.0f, 75.0f}) {
				line.append(String.format(" %.0fs: %.2f %.2f %.2f;", s, share(patches, s, hot), share(patches, s, new int[] {OrWreck.SHROOM, OrWreck.MAGMA, OrWreck.WART, OrWreck.REDBRICK}),
						share(patches, s, lit)));
			}
			System.out.println(line);
			assertTrue(share(patches, 0.0f, hot) > 0.9f, "not white-hot at first");
			assertTrue(share(patches, 30.0f, new int[] {OrWreck.SHROOM, OrWreck.MAGMA, OrWreck.WART, OrWreck.REDBRICK}) > 0.4f, "no orange and red half way");
			assertEquals(0.0f, share(patches, 75.0f, hot), "no heat left at the end");
			float alight = share(patches, 75.0f, lit);
			assertTrue(alight >= 0.02f && alight < 0.3f, "the crust and its seams: " + alight);
		}
	}

	private static float share(List<OrWreck.Patch> patches, float s, int[] of) {
		int n = 0;
		for (OrWreck.Patch p : patches) {
			int b = OrWreck.blockOf(OrWreck.heat(s - p.late, p.seam), p.seam, p.pick);
			for (int w : of) {
				if (b == w) {
					n++;
				}
			}
		}
		return (float) n / patches.size();
	}

	/** The heats and what each is made of (the Rust's tables). */
	@Test
	void theHeatsAndTheirBlocks() {
		assertEquals(0, OrWreck.heat(0.0f, false));
		assertEquals(1, OrWreck.heat(7.0f, false));
		assertEquals(4, OrWreck.heat(46.0f, false));
		assertEquals(2, OrWreck.heat(46.0f, true), "a seam stays orange till 56 s");
		assertEquals(0, OrWreck.heat(17.9f, true));
		assertEquals(3, OrWreck.heat(56.0f, true));
		assertEquals(OrWreck.FROG, OrWreck.blockOf(0, false, 77));
		assertEquals(OrWreck.PALE, OrWreck.blockOf(0, false, 78));
		assertEquals(OrWreck.SHROOM, OrWreck.blockOf(3, true, 13));
		assertEquals(OrWreck.MAGMA, OrWreck.blockOf(3, true, 14));
		assertEquals(OrWreck.REDBRICK, OrWreck.blockOf(3, false, 99));
		assertEquals(OrWreck.BLACKSTONE, OrWreck.blockOf(4, false, 0));
		assertEquals(OrWreck.GILDED, OrWreck.blockOf(4, false, 96));
		assertEquals(OrWreck.MAGMA, OrWreck.blockOf(4, false, 97));
	}

	/** The chamber is open air above its floor, and a way on foot leads from the causeway's far end to it: floor, two blocks of air, a step up at most. */
	@Test
	void theChamberIsReachedOnFoot() throws IOException {
		for (int seed : new int[] {37, 911}) {
			for (String name : new String[] {"near", "rider", "core"}) {
				OrGolden.Case c = OrGolden.load(seed).cases.get(name);
				Map<List<Integer>, String> world = new HashMap<>();
				OrWreck.Star star = star(c, new ArrayList<>(), world);
				java.util.function.Predicate<int[]> open = p -> {
					String b = world.get(List.of(p[0], p[1], p[2]));
					return b == null || b.equals("minecraft:air");
				};
				java.util.function.Predicate<int[]> solid = p -> {
					String b = world.get(List.of(p[0], p[1], p[2]));
					return b != null && !b.equals("minecraft:air") && !b.equals("minecraft:magma_block");
				};
				java.util.function.Predicate<int[]> stand = p -> solid.test(new int[] {p[0], p[1] - 1, p[2]}) && open.test(p) && open.test(new int[] {p[0], p[1] + 1, p[2]});
				int[] far = null;
				for (int u = 46; u >= 30 && far == null; u--) {
					int[] p = {star.c[0] + Math.round(u * star.door[0]), star.walk((float) u), star.c[2] + Math.round(u * star.door[1])};
					if (stand.test(p)) {
						far = p;
					}
				}
				assertTrue(far != null, "a start on the causeway");
				Set<List<Integer>> seen = new HashSet<>();
				seen.add(List.of(far[0], far[1], far[2]));
				java.util.ArrayDeque<int[]> todo = new java.util.ArrayDeque<>(List.of(far));
				float best = Float.MAX_VALUE;
				int[] heart = {star.c[0], star.fl, star.c[2]};
				while (!todo.isEmpty()) {
					int[] p = todo.pop();
					float d = (float) Math.sqrt((p[0] - heart[0]) * (p[0] - heart[0]) + (p[2] - heart[2]) * (p[2] - heart[2])) + Math.abs(p[1] - heart[1]);
					best = Math.min(best, d);
					for (int[] dxz : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
						for (int dy : new int[] {0, 1, -1}) {
							int[] q = {p[0] + dxz[0], p[1] + dy, p[2] + dxz[1]};
							if (Math.abs(q[0] - star.c[0]) < 60 && Math.abs(q[2] - star.c[2]) < 60 && stand.test(q) && seen.add(List.of(q[0], q[1], q[2]))) {
								todo.push(q);
							}
						}
					}
				}
				assertTrue(best <= 1.0f, "seed " + seed + " " + name + ": no way nearer the chamber's middle than " + best);
				// (the chamber's middle is open air up to its roof)
				for (int up = 0; up < 5; up++) {
					assertTrue(open.test(new int[] {heart[0], star.fl + up, heart[2]}), "the chamber's air at " + up);
				}
			}
		}
	}

	@Test
	void aTickOfTheWreck() throws IOException {
		OrGolden.Case c = OrGolden.load(37).cases.get("near");
		OrGeo g = OrMachineGoldenTest.played(c);
		List<OrWreck.Patch> patches = new ArrayList<>();
		OrWreck.Star star = new OrWreck.Star(g, OrMachine.lodged(g, 1).az);
		for (int part = 0; part < OrWreck.PARTS; part++) {
			star.part(part, patches);
		}
		OrWreck.Wreck w = new OrWreck.Wreck(star, "minecraft:overworld", patches);
		// (another dimension: nothing, and no time passes for it)
		OrWreck.Out none = w.tick("minecraft:the_nether");
		assertTrue(none.edits.isEmpty() && none.cmds.isEmpty() && none.sounds.isEmpty());
		assertEquals(0, w.ticks);
		int edits = 0, smoke = 0, steam = 0, chuffs = 0, painted = 0;
		for (int k = 1; k <= 80 * 20; k++) {
			OrWreck.Out out = w.tick("minecraft:overworld");
			assertEquals(k, w.ticks);
			edits += out.edits.size();
			for (Blocks b : out.edits) {
				assertTrue(b.clearOfPlayer && b.clearToAir);
				painted += b.runs.size();
				for (Blocks.Run r : b.runs) {
					assertTrue(r.only() >= 0, "a patch is painted only where its own block still is");
					assertTrue(r.height() >= 1);
				}
				assertTrue(k % 10 == 0, "repainted every half second");
			}
			for (String cmd : out.cmds) {
				if (cmd.startsWith("particle minecraft:campfire_signal_smoke ")) {
					smoke++;
					assertEquals(0, k % 8);
					assertTrue(w.coolSeconds() <= 75.0f);
				} else if (cmd.startsWith("particle minecraft:lava ")) {
					steam++;
					assertTrue(w.coolSeconds() < 30.0f);
				} else {
					throw new AssertionError(cmd);
				}
			}
			chuffs += out.sounds.size();
			for (OrWreck.Snd s : out.sounds) {
				assertEquals("orbitallaser:orrery.chuff1", s.event());
				assertEquals(0, k % 176);
			}
		}
		System.out.println("the wreck over 80 s: " + edits + " repaints of " + painted + " blocks, " + smoke + " smoke, " + steam + " glowing embers, " + chuffs + " chuffs");
		assertTrue(edits > 5 && painted > patches.size() / 2, edits + " repaints, " + painted + " blocks");
		assertTrue(smoke > 100 && steam > 60 && chuffs >= 3);
		// (every patch is the block its heat says it is at the end)
		for (OrWreck.Patch p : patches) {
			assertEquals(OrWreck.blockOf(OrWreck.heat(w.coolSeconds() - p.late, p.seam), p.seam, p.pick), p.now);
		}
		// (the cooling is held while the star is not loaded)
		OrWreck.Wreck held = new OrWreck.Wreck(star, "minecraft:overworld", new ArrayList<>(patches));
		held.loaded = false;
		for (int k = 0; k < 400; k++) {
			OrWreck.Out out = held.tick("minecraft:overworld");
			assertTrue(out.edits.isEmpty() && out.cmds.isEmpty());
		}
		assertEquals(0, held.cooled);
		held.loaded = true;
		held.tick("minecraft:overworld");
		assertEquals(1, held.cooled);
		assertFalse(w.heart()[1] < star.fl);
	}

	/** Which gear the split faces: the nearest the way the player came, dry before wet. */
	@Test
	void theSplitFacesADryGearTheWayThePlayerCame() throws IOException {
		OrGolden.Case c = OrGolden.load(37).cases.get("near");
		OrGeo g = OrMachineGoldenTest.played(c);
		double[] me = {10.5, 66.0, 300.0};
		int dry = OrWreck.choose(g, me, (x, z) -> false);
		assertTrue(dry >= 0 && dry < 4);
		// (water under it: another gear)
		OrMachine.Lodged l = OrMachine.lodged(g, dry);
		int wx = g.origin[0] + (int) dev.orbital.util.RustMath.roundF(l.contact[0]), wz = g.origin[2] + (int) dev.orbital.util.RustMath.roundF(l.contact[2]);
		int other = OrWreck.choose(g, me, (x, z) -> x == wx && z == wz);
		assertTrue(other != dry, "the gear in water is not chosen");
		// (a player on the other side of the disc: the split faces another way, or the same if that gear is the best on both)
		int far = OrWreck.choose(g, new double[] {10.5, 66.0, -300.0}, (x, z) -> false);
		System.out.println("the split faces gear " + dry + " for a player to the south, gear " + far + " to the north, gear " + other + " with the first in water");
	}
}
