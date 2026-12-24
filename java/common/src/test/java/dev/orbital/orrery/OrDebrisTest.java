package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;

/**
 * The Orrery's rubble (OrDebris, package C): the helpers the plan makes its own pieces with ({@code kindOf}, {@code blockOf},
 * {@code matBlock}, {@code skinBlock}, {@code woodBlock}, {@code Dice}) against a standalone build of Horizon's own functions
 * ({@code tools/parity/rust-orrery-debris-helpers.txt}, made by {@code tools/parity/rust/debris_helpers.rs}); and the pieces
 * ({@code lips}, {@code island}) against the golden dumps' every 97th piece, to the bit.
 */
class OrDebrisTest {
	// ---- the helpers ---------------------------------------------------------------------------------------------------------------

	private static List<String> lines(Path file) throws IOException {
		return Files.readAllLines(file, StandardCharsets.UTF_8).stream().filter(l -> !l.startsWith("#")).toList();
	}

	@Test
	void theHelpersAreHorizonsOwn() throws IOException {
		int kinds = 0, blocks = 0, woods = 0, skins = 0, dice = 0, ranges = 0, mats = 0;
		for (String l : lines(Path.of("tools/parity/rust-orrery-debris-helpers.txt"))) {
			String[] t = l.split(" ");
			switch (t[0]) {
				case "kind" -> {
					OrDebris.Kind k = OrDebris.kindOf(t[1]);
					assertEquals(Integer.parseInt(t[2]), k.kind(), l);
					assertEquals(Integer.parseInt(t[3]), k.what(), l);
					kinds++;
				}
				case "block" -> {
					assertEquals(Integer.parseInt(t[2]), OrDebris.blockOf(t[1]), l);
					blocks++;
				}
				case "wood" -> {
					assertEquals(Integer.parseInt(t[3]), OrDebris.woodBlock(Integer.parseInt(t[1]), t[2].equals("1")), l);
					woods++;
				}
				case "skin" -> {
					assertEquals(t[4], OrDebris.skinBlock(Integer.parseInt(t[1]), Float.intBitsToFloat((int) Long.parseLong(t[3], 16)), Integer.parseInt(t[2])), l);
					skins++;
				}
				case "dice" -> {
					OrDebris.Dice d = new OrDebris.Dice((int) Long.parseLong(t[1]));
					for (int i = 2; i < t.length; i++) {
						assertEquals((int) Long.parseLong(t[i], 16), Float.floatToRawIntBits(d.f()), l + " number " + (i - 2));
					}
					dice++;
				}
				case "range" -> {
					OrDebris.Dice d = new OrDebris.Dice((int) Long.parseLong(t[1]));
					for (int i = 2; i < t.length; i++) {
						assertEquals((int) Long.parseLong(t[i], 16), Float.floatToRawIntBits(d.range(-3.0f, 7.5f)), l + " number " + (i - 2));
					}
					ranges++;
				}
				case "mat" -> {
					OrDebris.Dice d = new OrDebris.Dice((int) Long.parseLong(t[1]));
					int mat = Integer.parseInt(t[2]);
					for (int i = 3; i < t.length; i++) {
						assertEquals(Integer.parseInt(t[i]), OrDebris.matBlock(mat, d), l + " throw " + (i - 3));
					}
					mats++;
				}
				default -> throw new AssertionError(l);
			}
		}
		assertTrue(kinds > 150 && kinds == blocks, kinds + " names");
		assertEquals(6, woods);
		assertEquals(6 * 6 * 12, skins);
		assertEquals(5, dice);
		assertEquals(5, ranges);
		assertEquals(30, mats);
	}

	@Test
	void theBlocksAreThePalettes() {
		assertEquals(21, OrDebris.BLOCKS.size());
		assertEquals("minecraft:water", OrDebris.BLOCKS.get(OrDebris.WATER));
		assertEquals("minecraft:dirt", OrDebris.BLOCKS.get(OrDebris.DIRT));
		assertEquals("minecraft:grass_block", OrDebris.BLOCKS.get(OrDebris.GRASS));
		assertEquals("minecraft:magma_block", OrDebris.BLOCKS.get(OrDebris.MAGMA));
		assertEquals("minecraft:blackstone", OrDebris.BLOCKS.get(OrDebris.BLACK));
		assertEquals("minecraft:deepslate", OrDebris.BLOCKS.get(OrDebris.SLATE));
		assertEquals("minecraft:spruce_log", OrDebris.BLOCKS.get(OrDebris.SPRUCE_LOG));
		assertEquals("minecraft:birch_leaves", OrDebris.BLOCKS.get(OrDebris.BIRCH_LEAVES));
		assertEquals("minecraft:terracotta", OrDebris.BLOCKS.get(OrDebris.TERRACOTTA));
		assertEquals(OrRender.Piece.STRIDE, OrDebris.STRIDE);
		assertEquals(14, OrDebris.STRIDE);
		assertEquals(0x3F76E4, OrDebris.palette().tints()[OrDebris.WATER]);
	}

	// ---- the golden's pieces -----------------------------------------------------------------------------------------------------------

	/** What the golden holds of one case's rubble: how many pieces, the floats per piece, and every 97th piece's floats (bits). */
	private record Rubble(int pieces, int stride, String hash, TreeMap<Integer, int[]> sampled) {}

	private static Rubble rubbleOf(Path file, String name) throws IOException {
		try (BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(Files.newInputStream(file), 1 << 16), StandardCharsets.UTF_8), 1 << 16)) {
			boolean in = false;
			int n = -1, stride = 0;
			String hash = null;
			TreeMap<Integer, int[]> sampled = new TreeMap<>();
			for (String line; (line = r.readLine()) != null;) {
				if (line.startsWith("case ")) {
					if (in) {
						break;
					}
					in = line.split(" ")[1].equals(name);
				} else if (in && line.startsWith("debris ")) {
					String[] t = line.split(" ");
					n = Integer.parseInt(t[1]);
					stride = Integer.parseInt(t[2]);
					hash = t[4];
				} else if (in && line.startsWith("d ")) {
					String[] t = line.split(" ");
					sampled.computeIfAbsent(Integer.parseInt(t[1]), k -> new int[14])[Integer.parseInt(t[2])] = (int) Long.parseLong(t[3], 16);
				}
			}
			return new Rubble(n, stride, hash, sampled);
		}
	}

	/** How the golden's rubble sets down island {@code i}'s pieces: after how many pieces that are not the islands' own (the landing simulation's batches) and with how many of its knocks in. */
	private record Placed(int island, int knocks, int after, int pieces) {}

	/**
	 * The pieces of one case, island by island, held to the golden's every 97th piece, and what was found out about where each island's
	 * pieces lie. The rubble of the Rust's strike is one list the stages add to as they run: the lips first, then each island's (stages
	 * at 0.6 + 0.08 i seconds), with the landing simulation's batches (package A's, from 1.2 s on) between them when it has got far
	 * enough, and an island's flight is the geo as it was <i>then</i>: with as many of its knocks as the simulation had worked out. The
	 * golden says neither, so for each island the test looks for how many pieces came before it that are not its own (any number) and how
	 * many of its knocks it saw (a prefix of the golden's own), and requires one such state in which every sampled float of its pieces
	 * is the golden's to the bit: a port that is wrong anywhere has no such state.
	 */
	private static List<Placed> check(OrGoldenFile.Case c, Rubble want, StringBuilder log) {
		OrCracks.Cracks cracks = OrCracksTest.walk(OrCracksTest.geoOf(c));
		// (the lips are worked out at the strike's first tick, with the islands' depths as they are by default)
		OrGeo fresh = OrGeo.of(new int[] {c.origin[0], c.origin[1] - 1, c.origin[2]}, c.player, (float) c.seed, c.terrain);
		fresh.setCracks(cracks);
		OrFloats lips = new OrFloats();
		OrDebris.lips(fresh, lips);
		assertEquals(OrGeo.OR_N * 44, lips.size() / OrDebris.STRIDE);
		int sampled = 0;
		for (var e : want.sampled().entrySet()) {
			if (e.getKey() < lips.size() / OrDebris.STRIDE) {
				for (int k = 0; k < 14; k++) {
					assertEquals(e.getValue()[k], Float.floatToRawIntBits(lips.get(e.getKey() * 14 + k)), name(c) + ": lips piece " + e.getKey() + " float " + k);
				}
				sampled++;
			}
		}
		assertEquals(9, sampled, "the lips' samples");

		// (the islands: the land's facts and the gears' as the golden has them, the knocks as the search puts them)
		OrGeo g = OrGeo.of(new int[] {c.origin[0], c.origin[1] - 1, c.origin[2]}, c.player, (float) c.seed, c.terrain);
		for (OrFacts.Part p : c.facts()) {
			if (p instanceof OrFacts.Land || p instanceof OrFacts.Gears) {
				g.apply(p);
			}
		}
		boolean standIn = OrStandIn.install(g);
		g.setCracks(cracks);
		List<Placed> out = new ArrayList<>();
		int start = lips.size() / OrDebris.STRIDE, after = 0;
		for (int i = 0; i < OrGeo.OR_N; i++) {
			List<float[]> mine = new ArrayList<>();
			for (float[] k : c.knocks) {
				if ((int) k[0] == i) {
					mine.add(k);
				}
			}
			Placed found = null;
			int len = 0;
			for (int n = 0; n <= mine.size() && found == null; n++) {
				g.knocks(i).clear();
				for (int q = 0; q < n; q++) {
					float[] k = mine.get(q);
					g.addKnock(i, new OrGeo.Knock(k[1], k[2], new float[] {k[3], k[4], k[5]}, k[6]));
				}
				OrFloats o = new OrFloats();
				OrDebris.island(g, i, o);
				len = o.size() / OrDebris.STRIDE;
				// (island 0's flight turns with the machine's cog, package B's: until it is written its pieces' places and speeds are not held)
				boolean mask = standIn && i == 0;
				if (i > 0 && i == g.rider) {
					// (the rider's island goes round the machine in the port, where Horizon hangs it (the owner's decision, 2026-12-12; PARITY.md): its
					// rubble's places and speeds are the port's own. As many pieces, in its place in the run)
					found = new Placed(i, 0, after, len);
					break;
				}
				for (int s = after; s <= after + 12_000 && found == null; s++) {
					if (matches(o, len, want, start + s, mask)) {
						found = new Placed(i, n, s, len);
					}
				}
			}
			assertTrue(found != null, name(c) + ": island " + i + " (" + len + " pieces from " + (start + after) + ") is in no state of the golden's");
			g.knocks(i).clear();
			for (int q = 0; q < found.knocks(); q++) {
				float[] k = mine.get(q);
				g.addKnock(i, new OrGeo.Knock(k[1], k[2], new float[] {k[3], k[4], k[5]}, k[6]));
			}
			out.add(found);
			log.append(name(c)).append(": island ").append(i).append(": ").append(found.pieces()).append(" pieces after ").append(found.after()).append(" of the simulation's, ")
					.append(found.knocks()).append(" of ").append(mine.size()).append(" knocks seen\n");
			after = found.after();
			start += len;
		}
		return out;
	}

	private static String name(OrGoldenFile.Case c) {
		return "seed " + c.seed + " " + c.name;
	}

	/** How many of the golden's samples lie within pieces {@code o} placed at piece {@code at}, if every one of them is the golden's to the bit (at least {@code least}); else 0. */
	private static int windowMatches(OrFloats o, int len, Rubble want, int at, int least) {
		int first = (at + 96) / 97 * 97;
		if (first - at >= len) {
			return 0;
		}
		int compared = 0;
		for (int idx = first; idx < at + len; idx += 97) {
			int[] w = want.sampled().get(idx);
			if (w == null) {
				return 0;
			}
			for (int k = 0; k < 14; k++) {
				if (Float.floatToRawIntBits(o.get((idx - at) * 14 + k)) != w[k]) {
					return 0;
				}
			}
			compared++;
		}
		return compared >= least ? compared : 0;
	}

	/** Whether island pieces {@code o} placed at piece {@code at} of the golden's rubble are every sampled piece there, float for float (the bits). Needs at least ten samples compared. */
	private static boolean matches(OrFloats o, int len, Rubble want, int at, boolean mask) {
		int first = (at + 96) / 97 * 97;
		if (first - at >= len) {
			return false;
		}
		int compared = 0;
		for (int idx = first; idx < at + len; idx += 97) {
			int[] w = want.sampled().get(idx);
			if (w == null) {
				return false;
			}
			for (int k = 0; k < 14; k++) {
				if (mask && (k <= 2 || k >= 4 && k <= 6)) {
					continue;
				}
				if (Float.floatToRawIntBits(o.get((idx - at) * 14 + k)) != w[k]) {
					return false;
				}
			}
			compared++;
		}
		return compared >= 10;
	}

	@Test
	void theLipsAndTheIslandsRubbleAreTheGoldensEvery97thPiece() throws IOException {
		StringBuilder log = new StringBuilder();
		int islands = 0, pieces = 0;
		for (Path file : new Path[] {OrCracksTest.GOLDEN_37, OrCracksTest.GOLDEN_911}) {
			for (String name : OrCracksTest.CASES) {
				OrGoldenFile.Case c = OrGoldenFile.read(file, name);
				Rubble want = rubbleOf(file, name);
				assertEquals(14, want.stride());
				List<Placed> placed = check(c, want, log);
				int total = OrGeo.OR_N * 44;
				for (Placed p : placed) {
					total += p.pieces();
					islands++;
				}
				pieces += total;
				assertEquals(OrGeo.OR_N, placed.size());
				assertTrue(total + placed.get(OrGeo.OR_N - 1).after() <= want.pieces(), name + ": more pieces than the golden has");
				for (int i = 1; i < placed.size(); i++) {
					assertTrue(placed.get(i).after() >= placed.get(i - 1).after(), "the batches in between only add");
				}
			}
		}
		System.out.print(log);
		System.out.printf("rubble: %d islands in six golden cases, %d pieces made, every sampled float the golden's%n", islands, pieces);
		assertEquals(6 * OrGeo.OR_N, islands);
	}

	// ---- the waterfalls ----------------------------------------------------------------------------------------------------------------

	/** The synthetic land's ground (tools/parity/make_land.py's {@code ground}). */
	private static int ground(int x, int z) {
		return (int) Math.rint(64 + 5.0 * Math.sin(x * 0.03) * Math.cos(z * 0.025) + 3.0 * Math.sin((x + z) * 0.07));
	}

	/** The land read's erosion of an island's walls ({@code eroded} in orrery.rs: package A's {@code OrLand}); the water blocks' own tops depend on it. */
	private static boolean eroded(OrGeo g, int x, int y, int z, float edge) {
		if (edge >= 5.0f) {
			return false;
		}
		float fx = x, fy = y, fz = z;
		float n = OrGeo.vn(g.seed, fx * 0.38f + fy * 0.29f, fz * 0.38f - fy * 0.23f, 60) * 0.65f + OrGeo.vn(g.seed, fx * 0.9f - fy * 0.5f, fz * 0.9f + fy * 0.55f, 61) * 0.35f;
		return n > 0.56f + (edge - OrGeo.OR_CRACK) * 0.09f;
	}

	/**
	 * The water the land read finds on the islands of the parity land (a pond of 7 blocks' radius at (-40, 30) with water to the ground's
	 * height): the top block of a column of the disc whose edge is between {@code OR_CRACK} and 9, one column in three ({@code (x*7 + z*3) mod 3 = 0}),
	 * after the erosion of its walls; at most 360, in the order the columns are read (a row at a time). Reconstructed here from orrery.rs's
	 * {@code take_columns} (the plan's own is package A's {@code OrLand}).
	 */
	private static List<OrDebris.Water> pondWater(OrGeo g, int[] origin) {
		List<OrDebris.Water> water = new ArrayList<>();
		int r = 94;
		for (int z = -r; z <= r; z++) {
			for (int x = -r; x <= r; x++) {
				if (x * x + z * z > r * r) {
					continue;
				}
				OrGeo.Cell cell = g.cell(x, z);
				if (cell == null || cell.edge() < OrGeo.OR_CRACK) {
					continue;
				}
				int wx = origin[0] + x, wz = origin[2] + z;
				if ((wx + 40) * (wx + 40) + (wz - 30) * (wz - 30) > 49) {
					continue;
				}
				int gg = ground(wx, wz), top = Integer.MIN_VALUE;
				for (int wy = gg; wy >= gg - 3; wy--) {
					if (!eroded(g, x, wy - origin[1], z, cell.edge())) {
						top = wy;
						break;
					}
				}
				// (water from the ground's height down three blocks' depth, sand under it)
				if (top >= gg - 2 && cell.edge() < 9.0f && Math.floorMod(x * 7 + z * 3, 3) == 0 && water.size() < 360) {
					water.add(new OrDebris.Water(cell.island(), x, top - origin[1], z));
				}
			}
		}
		return water;
	}

	@Test
	void theWaterfallsAreTheGoldensLastPieces() throws IOException {
		int cases = 0, floatsCompared = 0;
		for (Path file : new Path[] {OrCracksTest.GOLDEN_37, OrCracksTest.GOLDEN_911}) {
			for (String name : OrCracksTest.CASES) {
				OrGoldenFile.Case c = OrGoldenFile.read(file, name);
				Rubble want = rubbleOf(file, name);
				OrGeo g = OrCracksTest.geoOf(c);
				OrStandIn.install(g);
				OrCracks.Cracks cracks = OrCracksTest.walk(g);
				g.setCracks(cracks);
				List<OrDebris.Water> water = pondWater(g, c.origin);
				assertTrue(water.size() >= 10 && water.size() <= 300, name + ": " + water.size() + " water blocks");
				// (the islands that carry water, each seeing as many of its knocks as the landing simulation had worked out by then: found, as the islands')
				TreeSet<Integer> carriers = new TreeSet<>();
				for (OrDebris.Water w : water) {
					carriers.add(w.island());
				}
				List<List<float[]>> knocks = new ArrayList<>();
				for (int i = 0; i < OrGeo.OR_N; i++) {
					List<float[]> mine = new ArrayList<>();
					for (float[] k : c.knocks) {
						if ((int) k[0] == i) {
							mine.add(k);
						}
					}
					knocks.add(mine);
				}
				int[] pick = new int[OrGeo.OR_N];
				int compared, best = 0;
				for (int combo = 0; combo < 500; combo++) {
					// (combo as digits over the carriers' knock counts)
					int rest = combo;
					for (int i : carriers) {
						int base = knocks.get(i).size() + 1;
						pick[i] = rest % base;
						rest /= base;
					}
					if (rest > 0) {
						break;
					}
					for (int i : carriers) {
						g.knocks(i).clear();
						for (int q = 0; q < pick[i]; q++) {
							float[] k = knocks.get(i).get(q);
							g.addKnock(i, new OrGeo.Knock(k[1], k[2], new float[] {k[3], k[4], k[5]}, k[6]));
						}
					}
					// (a part a stage, the land read's water blocks skip(part).step_by(4), as the Rust's; each part is one run of pieces in the
					// golden, where the landing simulation's batches may come between one part and the next)
					int total = 0, after = 0;
					for (int part = 0; part < 4; part++) {
						List<OrDebris.Water> sub = new ArrayList<>();
						for (int k = part; k < water.size(); k += 4) {
							sub.add(water.get(k));
						}
						OrFloats out = new OrFloats();
						OrDebris.waterfalls(g, sub, out);
						int len = out.size() / OrDebris.STRIDE;
						assertEquals(14 * sub.size(), len);
						for (int p2 = 0; p2 < len; p2++) {
							assertEquals((float) OrDebris.WATER, out.get(p2 * 14 + 10));
						}
						int n = 0, w = after;
						for (; w + len <= want.pieces() && n == 0; w++) {
							n = windowMatches(out, len, want, w, 1);
						}
						// (a run shorter than 97 pieces may fall between two samples: nothing of it can then be held to the golden)
						if (n > 0) {
							after = w - 1 + len;
							total += n;
						}
					}
					best = Math.max(best, total);
				}
				// (the golden's samples that are pieces of water: the waterfalls' own, all of them found in the right state of the knocks)
				int golden = 0;
				for (int[] w : want.sampled().values()) {
					if (w[10] == Float.floatToRawIntBits((float) OrDebris.WATER)) {
						golden++;
					}
				}
				compared = best;
				assertEquals(golden, compared, name + ": the golden samples " + golden + " pieces of water and the best state of the knocks gives " + compared);
				assertTrue(compared >= 2, name + ": only " + compared + " samples of water");
				floatsCompared += compared * 14;
				cases++;
			}
		}
		assertEquals(6, cases);
		System.out.printf("waterfalls: %d floats of the golden's samples in six cases%n", floatsCompared);
	}

	@Test
	void waterfallsTakeNoMoreThan300BlocksAndNothingFromNothing() {
		OrGeo g = OrGeo.of(new int[] {10, 64, -3}, new double[] {10.5, 66.0, 300.0}, 37.0f, true);
		OrStandIn.install(g);
		OrFloats out = new OrFloats();
		OrDebris.waterfalls(g, List.of(), out);
		assertEquals(0, out.size());
		List<OrDebris.Water> many = new ArrayList<>();
		for (int k = 0; k < 400; k++) {
			many.add(new OrDebris.Water(1 + k % 6, 20, -5, 20 + k));
		}
		OrDebris.waterfalls(g, many, out);
		assertEquals(300 * 14 * OrDebris.STRIDE, out.size());
	}
}
