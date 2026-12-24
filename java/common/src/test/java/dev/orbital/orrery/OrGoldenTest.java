package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * Package A's geometry against Horizon's per-frame golden dumps of the same code ({@code tools/parity/orrery-golden}, seeds 37 and 911,
 * the Rust at 86835718 + the dump's tests), every float given as its f32 bits. Every comparison below came out <b>to the bit</b> (the largest
 * difference is printed, and {@link #MAX_ULPS} is the most a test would take). What is compared:
 * <ul>
 * <li><b>the cells' grid</b> (both seeds, 2,178 points each, 1,200+ inside the disc): {@code warped}, {@code cell2}, {@code bottom}, and
 *   {@code or_h}, {@code or_vn};</li>
 * <li><b>the sky</b>: {@code or_phi} at 38 moments, {@code or_sky_turn} at 494 (for 13 hours of the day), {@code or_sky_at} at the 13 hours;</li>
 * <li><b>a fresh geo's facts</b> ({@code pure}): every island's base, lift, fall, seed point, landing, rest and heaves, the rider;</li>
 * <li><b>every frame</b> (16 strike seconds from 1 to 51) of the four cases of each seed ({@code pure}: nothing but the announcement; {@code near}, {@code rider},
 *   {@code core}: the geo as the plan left it, rebuilt here as a client does, from the facts the golden gives: the lands, the knocks, the gears' ground, the dust
 *   and the fracture, the blows) of {@code warp_data} (islands 1 to 17: 17 x 12 floats a frame), {@code apply} (the same islands) and the pass's words from word 0
 *   to the shadows' poses at {@code OrWords.SH_POSE_AT} (the header, the islands, the landings, the seed points, the live blows, the sky's words, the dust, the
 *   cracks' splits, depths and map, and that they are not given from 6.2 s), and for a fresh geo the whole length of the pass.</li>
 * </ul>
 * <b>Not compared here</b>: that the plan works the facts out (they are the golden's own here: the plan's is A2/A3's). With package B's machine
 * and shadows (the {@code real} runs) island 0's turn, the sparks, the machine's solids and the shadows' poses and map are compared too, to the bit. Until package B's machine is in the tree the geo
 * is given a stand-in ({@code OrGeo.machine}) that turns island 0 not at all and grinds nothing, and those words are skipped (counted in the output);
 * {@link #everyFrameWithPackageBsMachineIsTheRusts} compares them all once it is, and is skipped, not passed, until then.
 *
 * <p><b>The rider's island departs from Horizon</b> (the owner's decision, 2026-12-12; PARITY.md): Horizon hangs it still 150 out and 76 up, the
 * port takes it round the machine with its ring there ({@link OrRideOrbitTest} pins how). So in the {@code rider} case the rider's own island
 * (its warp floats, {@code apply}, its pass words and its shadow pose) and the machine's words (its arm follows that island) are not held to
 * the dump: they are counted as {@code departed}. Every other island of that case, and every word of the other cases, is still the Rust's to
 * the bit.
 */
class OrGoldenTest {
	/** The widest a float of the geo's own arithmetic may differ from the Rust's, in ulps (the largest seen is printed). */
	static final long MAX_ULPS = 12;

	/** Whether package B's machine is in the tree (island 0's turn, the pass's machine words). */
	static boolean machine() {
		try {
			OrMachine.driveTurn(30.0f);
			return true;
		} catch (UnsupportedOperationException e) {
			return false;
		}
	}

	private static void same(String what, int bits, float mine) {
		assertEquals(Integer.toHexString(bits), Integer.toHexString(Float.floatToRawIntBits(mine)), what + ": " + Float.intBitsToFloat(bits) + " against " + mine);
	}

	private static long near(String what, int bits, float mine) {
		float want = Float.intBitsToFloat(bits);
		long u = OrGolden.ulps(want, mine);
		assertTrue(u <= MAX_ULPS, what + ": the Rust has " + want + " (" + Integer.toHexString(bits) + "), Java " + mine + ", " + u + " ulps");
		return u;
	}

	@Test
	void theCellsGridAndTheNoiseAreTheRustsToTheBit() throws IOException {
		for (int seed : new int[] {37, 911}) {
			OrGolden gold = OrGolden.load(seed);
			OrGeo g = OrGeo.of(new int[] {10, 64, -3}, new double[] {10.5, 66.0, 300.0}, seed, true);
			assertTrue(gold.cells.size() > 1000, "cells read: " + gold.cells.size());
			int inside = 0;
			for (OrGolden.CellLine c : gold.cells) {
				String at = "seed " + seed + " (" + c.x() + ", " + c.z() + ")";
				float[] w = OrGeo.warped(seed, c.x(), c.z());
				same(at + " warped x", c.wx(), w[0]);
				same(at + " warped z", c.wz(), w[1]);
				OrGeo.Cell2 cell = g.cell2(c.x(), c.z());
				if (c.island() < 0) {
					assertEquals(null, cell, at);
					continue;
				}
				inside++;
				assertEquals(c.island(), cell.island(), at + " island");
				assertEquals(c.other(), cell.other(), at + " other");
				same(at + " edge", c.edge(), cell.edge());
				same(at + " bottom", c.bottom(), g.bottom(cell.island(), c.x(), c.z(), cell.edge()));
			}
			assertTrue(inside > 500, "points inside the disc: " + inside);
			for (int[] h : gold.hashes) {
				same("or_h " + h[0] + " " + h[1] + " " + h[2], h[3], OrGeo.h(seed, h[0], h[1], h[2]));
			}
			for (int[] n : gold.noises) {
				same("or_vn " + n[2], n[3], OrGeo.vn(seed, Float.intBitsToFloat(n[0]), Float.intBitsToFloat(n[1]), n[2]));
			}
			assertTrue(gold.hashes.size() >= 24 && gold.noises.size() >= 24);
			System.out.println("golden seed " + seed + ": " + gold.cells.size() + " cells (" + inside + " inside the disc), " + gold.hashes.size() + " hashes, "
					+ gold.noises.size() + " noise values: all to the bit");
		}
	}

	@Test
	void theSkyIsTheRusts() throws IOException {
		OrGolden gold = OrGolden.load(37);
		for (int[] p : gold.phis) {
			same("or_phi " + Float.intBitsToFloat(p[0]), p[1], OrGeo.phi(Float.intBitsToFloat(p[0])));
		}
		long worst = 0;
		for (Map.Entry<Long, int[]> e : gold.skyAt.entrySet()) {
			float[] sky = OrGeo.skyAt(e.getKey(), "minecraft:overworld");
			worst = Math.max(worst, near("or_sky_at " + e.getKey() + " angle", e.getValue()[0], sky[0]));
			same("or_sky_at " + e.getKey() + " phase", e.getValue()[1], sky[1]);
			same("or_sky_at " + e.getKey() + " wind", e.getValue()[2], sky[2]);
			// (the turn from the golden's own sun angle: the same bits in, so the same out)
			float a0 = Float.intBitsToFloat(e.getValue()[0]);
			float[] stop = OrGeo.skyTurn(0.0f, a0);
			int[] want = gold.skyStop.get(e.getKey());
			same("or_sky_turn " + e.getKey() + " stop", want[0], stop[1]);
			same("or_sky_turn " + e.getKey() + " keep", want[1], stop[2]);
			for (int[] t : gold.turns.get(e.getKey())) {
				same("or_sky_turn " + e.getKey() + " at " + Float.intBitsToFloat(t[0]), t[1], OrGeo.skyTurn(Float.intBitsToFloat(t[0]), a0)[0]);
			}
		}
		float[] nether = OrGeo.skyAt(0, "minecraft:the_nether");
		assertEquals(-1.0f, nether[2]);
		System.out.println("golden sky: phi and or_sky_turn to the bit at " + gold.phis.size() + " + " + gold.turns.values().stream().mapToInt(List::size).sum()
				+ " moments, or_sky_at within " + worst + " ulps (" + gold.skyAt.size() + " hours)");
	}

	/** The geo of a case as the golden has it (a fresh one: no land, no cracks, no events; the sky as set). */
	private static OrGeo fresh(OrGolden.Case c) {
		OrGeo g = OrGeo.of(new int[] {c.origin[0], c.origin[1] - 1, c.origin[2]}, c.player, c.seed, c.terrain);
		if (c.sky != null) {
			g.sky = new float[] {Float.intBitsToFloat(c.sky[0]), Float.intBitsToFloat(c.sky[1]), Float.intBitsToFloat(c.sky[2])};
		}
		return g;
	}

	@Test
	void aFreshGeosFactsAreTheRusts() throws IOException {
		for (int seed : new int[] {37, 911}) {
			OrGolden.Case c = OrGolden.load(seed).cases.get("pure");
			OrGeo g = fresh(c);
			assertEquals(c.rider, g.rider, "the rider of seed " + seed);
			long worst = 0;
			for (int i = 0; i < OrGeo.OR_N; i++) {
				String at = "seed " + seed + " island " + i;
				float[] b = c.base[i];
				worst = Math.max(worst, near(at + " base", Float.floatToRawIntBits(b[0]), g.base[i]));
				same(at + " lift", Float.floatToRawIntBits(b[1]), g.lift[i]);
				same(at + " fall", Float.floatToRawIntBits(b[2]), g.fall[i]);
				worst = Math.max(worst, near(at + " seed x", Float.floatToRawIntBits(b[3]), g.seeds[i][0]));
				worst = Math.max(worst, near(at + " seed z", Float.floatToRawIntBits(b[4]), g.seeds[i][1]));
				for (int k = 0; k < 3; k++) {
					worst = Math.max(worst, near(at + " land " + k, Float.floatToRawIntBits(c.land[i][k]), g.land[i][k]));
					worst = Math.max(worst, near(at + " rest " + k, Float.floatToRawIntBits(c.rest[i][k]), g.rest[i][k]));
				}
				for (int k = 0; k < 4; k++) {
					worst = Math.max(worst, near(at + " landq " + k, Float.floatToRawIntBits(c.landq[i][k]), g.landQ[i][k]));
				}
				worst = Math.max(worst, near(at + " hit", Float.floatToRawIntBits(c.hit[i][0]), g.hit(i)));
			}
			int heaves = 0;
			for (int i = 0; i < OrGeo.OR_N; i++) {
				for (int k = 0; k < g.heaves[i].length; k++) {
					float[] w = c.heave.get(i * 8 + k);
					assertTrue(w != null, "a heave of island " + i + " the Rust does not have");
					OrGeo.Heave h = g.heaves[i][k];
					float[] mine = {h.t(), h.up(), h.keep(), h.tilt(), h.axis(), h.slide()[0], h.slide()[1]};
					for (int n = 0; n < 7; n++) {
						worst = Math.max(worst, near("seed " + seed + " heave " + i + "/" + k + " [" + n + "]", Float.floatToRawIntBits(w[n]), mine[n]));
					}
					heaves++;
				}
			}
			assertEquals(c.heave.size(), heaves, "the number of heaves");
			System.out.println("golden seed " + seed + " pure facts: 18 islands, " + heaves + " heaves, rider " + g.rider + ", the largest difference " + worst + " ulps");
		}
	}

	/** What the geo asks of the machine, answered with nothing where package B's is not in the tree: island 0 is not turned by it, nothing grinds, the solids are all 0. */
	private static final OrGeo.Machine NO_MACHINE = new OrGeo.Machine() {
		public float driveTurn(float t) {
			return 0.0f;
		}

		public List<float[]> sparks(OrGeo g, float t) {
			return List.of();
		}

		public int[] solidWords(OrGeo g, float t) {
			return new int[OrWords.MC_LEN];
		}

		public List<OrMachine.Event> events(OrGeo g) {
			return List.of();
		}
	};

	private static boolean floatWord(int k) {
		return k < OrWords.MAP_AT || (k >= OrWords.SH_POSE_AT && k < OrWords.SH_AT) || (k >= OrWords.MC_AT && k < OrWords.MC_END);
	}

	/** A case's geo as a client has it: the islands from the announcement, then the facts the server sent (here the golden's own). */
	private static OrGeo played(OrGolden.Case c, boolean real) {
		OrGeo g = fresh(c);
		if (!real) {
			g.machine = NO_MACHINE;
		}
		if (real && !c.name.equals("pure")) {
			// (the shadows' map and each island's reach, as the server sends them: package B's OrShadow holds them to the dump in OrShadowGoldenTest)
			g.shade = OrShadowGoldenTest.shadeOf(c);
		}
		if (!c.name.equals("pure")) {
			float[] base = new float[OrGeo.OR_N], land = new float[3 * OrGeo.OR_N], landq = new float[4 * OrGeo.OR_N], rest = new float[3 * OrGeo.OR_N];
			for (int i = 0; i < OrGeo.OR_N; i++) {
				base[i] = c.base[i][0];
				System.arraycopy(c.land[i], 0, land, 3 * i, 3);
				System.arraycopy(c.landq[i], 0, landq, 4 * i, 4);
				System.arraycopy(c.rest[i], 0, rest, 3 * i, 3);
			}
			g.apply(new OrFacts.Land(base, land, landq, rest));
			float[] gears = new float[12];
			for (int k = 0; k < 4; k++) {
				if (c.gear[k] != null) {
					gears[3 * k] = 1.0f;
					gears[3 * k + 1] = c.gear[k][0];
					gears[3 * k + 2] = c.gear[k][1];
				}
			}
			g.apply(new OrFacts.Gears(gears));
			for (float[] k : c.knocks) {
				g.addKnock((int) k[0], new OrGeo.Knock(k[1], k[2], new float[] {k[3], k[4], k[5]}, k[6]));
			}
			float[] puffs = new float[5 * c.puffs.size()];
			for (int n = 0; n < c.puffs.size(); n++) {
				System.arraycopy(c.puffs.get(n), 0, puffs, 5 * n, 5);
			}
			// (the fracture the pass reads: its splits and map as the first frame has them, the facts' CRACKS part)
			Map<Integer, Integer> w = c.frames.get(0).pass;
			int segs = (int) Float.intBitsToFloat(w.getOrDefault(OrWords.SEG_AT, 0));
			float[] sf = new float[segs * OrWords.SEG];
			for (int k = 0; k < sf.length; k++) {
				sf[k] = Float.intBitsToFloat(w.getOrDefault(OrWords.SEG_AT + 1 + k, 0));
			}
			int[] map = new int[OrWords.MAP_WORDS];
			for (int k = 0; k < map.length; k++) {
				map[k] = w.getOrDefault(OrWords.MAP_AT + k, 0);
			}
			g.apply(new OrFacts.Cracks(sf, map, puffs));
			// (the clockwork's blows (kind 0 to 6, the case's own list) and the islands' on the land (kind 7, read from the frames' live ones))
			for (int[] e : c.events) {
				g.blows.add(new float[] {Float.intBitsToFloat(e[0]), Float.intBitsToFloat(e[1]), Float.intBitsToFloat(e[2]), Float.intBitsToFloat(e[3]), (float) e[4]});
			}
			java.util.Set<List<Integer>> seen = new java.util.LinkedHashSet<>();
			for (OrGolden.Frame f : c.frames) {
				int n = (int) Float.intBitsToFloat(f.pass.getOrDefault(OrWords.EVENT_AT, 0));
				for (int j = 0; j < n; j++) {
					int at = OrWords.EVENT_AT + 1 + OrWords.EVENT * j;
					if (Float.intBitsToFloat(f.pass.getOrDefault(at + 4, 0)) == OrGeo.OR_CONTACT) {
						seen.add(List.of(f.pass.getOrDefault(at, 0), f.pass.getOrDefault(at + 1, 0), f.pass.getOrDefault(at + 2, 0), f.pass.getOrDefault(at + 3, 0)));
					}
				}
			}
			float[] contacts = new float[OrWords.CONTACT * seen.size()];
			int n = 0;
			for (List<Integer> e : seen) {
				for (int k = 0; k < 4; k++) {
					contacts[n++] = Float.intBitsToFloat(e.get(k));
				}
				contacts[n++] = OrGeo.OR_CONTACT;
			}
			g.addContacts(contacts);
		}
		return g;
	}

	/** How much one run of {@link #frames} compared, and how far off. */
	private static final class Stats {
		long worstWarp, worstApply, worstPass;
		int warp, apply, pass, skipped, departed;

		@Override
		public String toString() {
			return "warp " + warp + " floats within " + worstWarp + " ulps, apply " + apply + " within " + worstApply + ", pass " + pass + " words within " + worstPass
					+ "; skipped " + skipped + (departed > 0 ? ", the rider's island's own (the port's orbit, not Horizon's hang) " + departed : "");
		}
	}

	/**
	 * Every frame of a case against the Rust's: the warp's floats, {@code apply}, and the pass's words. {@code real}: package B's machine is in the
	 * tree (island 0, the machine's words, and for a fresh geo the whole length); else island 0's turn and the machine's words are not compared
	 * (counted as skipped). A played case's words from the shadows' poses on ({@code SH_POSE_AT}) are compared only with {@code real} (the case's shade is then the golden's: {@code OrShadowGoldenTest}).
	 */
	private static Stats frames(OrGolden.Case c, boolean real) {
		OrGeo g = played(c, real);
		boolean pure = c.name.equals("pure");
		// (the rider's island and what follows it: the port's own, not Horizon's)
		int apart = c.name.equals("rider") ? c.rider : -1;
		Stats st = new Stats();
		for (OrGolden.Frame f : c.frames) {
			String at = c.name + " seed " + c.seed + " t " + f.t;
			assertEquals(OrGeo.OR_N * 12, f.warp.length);
			float[] one = new float[12];
			for (int i = 0; i < OrGeo.OR_N; i++) {
				if (i == 0 && !real) {
					st.skipped += 12 + 3;
					continue;
				}
				if (i == apart) {
					st.departed += 12 + 3;
					continue;
				}
				g.warpOf(i, f.t, one, 0);
				for (int k = 0; k < 12; k++) {
					st.worstWarp = Math.max(st.worstWarp, near(at + " warp[" + (12 * i + k) + "]", f.warp[12 * i + k], one[k]));
					st.warp++;
				}
				float[] a = g.apply(i, f.t, new float[] {g.seeds[i][0] + 3.0f, 5.0f, g.seeds[i][1] - 2.0f});
				for (int k = 0; k < 3; k++) {
					st.worstApply = Math.max(st.worstApply, near(at + " apply " + i + "[" + k + "]", f.apply[3 * i + k], a[k]));
					st.apply++;
				}
			}
			if (real) {
				float[] all = g.warpData(f.t);
				float[] by = new float[OrGeo.OR_N * 12];
				for (int i = 0; i < OrGeo.OR_N; i++) {
					g.warpOf(i, f.t, by, 12 * i);
				}
				assertEquals(java.util.Arrays.toString(by), java.util.Arrays.toString(all), "warpData is its islands' twelve each");
			}
			int[] pass = g.passWords(f.t);
			if (pure || real) {
				assertEquals(f.passLen, pass.length, at + " the pass's length");
			}
			// (the words the golden has in full: the shadows' map where the frame says it is the case's own)
			int[] full = OrShadowGoldenTest.expected(c, f);
			java.util.Set<Integer> idx = new java.util.TreeSet<>(f.pass.keySet());
			for (int k = OrWords.SH_AT; k < OrWords.SH_AT + OrWords.SH_CELLS && k < full.length; k++) {
				if (full[k] != 0) {
					idx.add(k);
				}
			}
			for (int k = 0; k < pass.length; k++) {
				if (pass[k] != 0) {
					idx.add(k);
				}
			}
			for (int k : idx) {
				boolean island0 = k >= OrWords.ISLAND_AT && k < OrWords.ISLAND_AT + OrWords.ISLAND;
				boolean machine = k >= OrWords.SPARK_AT && k < OrWords.PUFF_AT || k >= OrWords.MC_AT && k < OrWords.MC_END;
				if ((!real && (island0 || machine)) || (!pure && !real && k >= OrWords.SH_POSE_AT)) {
					st.skipped++;
					continue;
				}
				if (apart >= 0 && (machine || k >= OrWords.ISLAND_AT + OrWords.ISLAND * apart && k < OrWords.ISLAND_AT + OrWords.ISLAND * (apart + 1)
						|| k >= OrWords.SH_POSE_AT + OrWords.SH_POSE * apart && k < OrWords.SH_POSE_AT + OrWords.SH_POSE * (apart + 1))) {
					st.departed++;
					continue;
				}
				int want = k < full.length ? full[k] : 0;
				int mine = k < pass.length ? pass[k] : 0;
				if (floatWord(k)) {
					st.worstPass = Math.max(st.worstPass, near(at + " pass[" + k + "]", want, Float.intBitsToFloat(mine)));
				} else {
					assertEquals(want, mine, at + " pass[" + k + "]");
				}
				st.pass++;
			}
		}
		return st;
	}

	@Test
	void everyFrameOfEveryCaseIsTheRusts() throws IOException {
		for (int seed : new int[] {37, 911}) {
			OrGolden gold = OrGolden.load(seed);
			assertEquals(java.util.List.of("pure", "near", "rider", "core"), new java.util.ArrayList<>(gold.cases.keySet()));
			for (OrGolden.Case c : gold.cases.values()) {
				assertEquals(16, c.frames.size());
				Stats st = frames(c, false);
				System.out.println("golden seed " + seed + " " + c.name + " (rider " + c.rider + ", 16 frames): " + st);
				assertTrue(st.warp > 0 && st.pass > 0);
			}
		}
	}

	/** The same with package B's machine: island 0's turn, the sparks, and (a fresh geo) the machine's solids and the whole length. Skipped until it is in the tree. */
	@Test
	void everyFrameWithPackageBsMachineIsTheRusts() throws IOException {
		Assumptions.assumeTrue(machine(), "package B's machine is not in this tree: island 0 and the machine's words were not compared");
		for (int seed : new int[] {37, 911}) {
			for (OrGolden.Case c : OrGolden.load(seed).cases.values()) {
				System.out.println("golden seed " + seed + " " + c.name + " with the machine: " + frames(c, true));
			}
		}
	}
}
