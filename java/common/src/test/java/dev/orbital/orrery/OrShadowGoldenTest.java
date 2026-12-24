package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;

/**
 * Package B's shadows ({@code OrShadow}) against Horizon's per-frame golden dumps ({@code tools/parity/orrery-golden}, both seeds, the
 * played cases {@code near}, {@code rider} and {@code core}), every word to the bit:
 * <ul>
 * <li><b>the pass's words from the shadows' poses on</b> ({@code OrWords.SH_POSE_AT} 4144: each island's turn, where its pivot lay, how far
 *   its cells reach, its lowest and highest point; and the map of their shapes at {@code SH_AT}), with the machine's solids after them, in
 *   every one of the 16 frames: the geo's {@code passWords} with the case's shade (what the server sends: the map, and each island's reach);</li>
 * <li><b>the bake itself</b> ({@code Shade.part}, three stages): the map of {@code shademap} and each island's reach (which the golden has only
 *   as the pose words: they must come out the same) worked out from the geo as the plan leaves it, the fracture's cells as the walk saw them
 *   ({@code OrGeo.cell2} of every second column) and the land the plan read before it cut the cracks, here the parity land
 *   ({@code tools/parity/land-big.txt.gz}) taken in as the plan's {@code take_columns} takes it (each column from its island's bottom up,
 *   the cliffs eroded, the top of what is left).</li>
 * </ul>
 * <b>Not covered</b>: a land that is not the parity land (the plan's own test, with its own land, is package A's); a shade that has not been
 * baked (a fresh geo's, {@code pure}: the golden has none, and {@code OrGoldenTest} holds its words).
 */
class OrShadowGoldenTest {
	/** A column of the land file: its top and the runs from the first block's y up. */
	private record Col(int top, int[] starts, String[] names) {
		String block(int y) {
			if (y >= top) {
				return "minecraft:air";
			}
			for (int i = starts.length - 1; i >= 0; i--) {
				if (starts[i] <= y) {
					return names[i];
				}
			}
			return "minecraft:stone";
		}
	}

	/** The columns of the land file for these world columns ({@code colKey}). */
	private static Map<Long, Col> columns(Path land, Set<Long> want) throws IOException {
		Map<Long, Col> out = new HashMap<>();
		try (BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(Files.newInputStream(land)), StandardCharsets.UTF_8))) {
			String line;
			while ((line = r.readLine()) != null) {
				String[] t = line.split(" ");
				int x = Integer.parseInt(t[0]), z = Integer.parseInt(t[1]);
				if (!want.contains(OrMachineGoldenTest.colKey(x, z))) {
					continue;
				}
				int[] starts = new int[t.length - 3];
				String[] names = new String[t.length - 3];
				for (int i = 3; i < t.length; i++) {
					int c = t[i].indexOf(':');
					starts[i - 3] = Integer.parseInt(t[i].substring(0, c));
					names[i - 3] = t[i].substring(c + 1);
				}
				out.put(OrMachineGoldenTest.colKey(x, z), new Col(Integer.parseInt(t[2]), starts, names));
			}
		}
		return out;
	}

	private static boolean air(String n) {
		return n.equals("minecraft:air") || n.equals("minecraft:cave_air") || n.equals("minecraft:void_air");
	}

	/** orrery.rs's {@code eroded}: whether the block at (x, y, z) is knocked out of an island's wall {@code edge} from its boundary. */
	private static boolean eroded(OrGeo g, int x, int y, int z, float edge) {
		if (edge >= 5.0f) {
			return false;
		}
		float fx = x, fy = y, fz = z;
		float n = OrGeo.vn(g.seed, fx * 0.38f + fy * 0.29f, fz * 0.38f - fy * 0.23f, 60) * 0.65f + OrGeo.vn(g.seed, fx * 0.9f - fy * 0.5f, fz * 0.9f + fy * 0.55f, 61) * 0.35f;
		return n > 0.56f + (edge - OrGeo.OR_CRACK) * 0.09f;
	}

	/** What the walk saw at each grid point ({@code Walk.part}): the island whose cell it is (255: none) and how far from its bound. */
	private static OrCracks.Cracks walked(OrGeo g) {
		int n = OrCracks.SIDE * OrCracks.SIDE;
		byte[] owner = new byte[n];
		float[] edge = new float[n];
		java.util.Arrays.fill(owner, (byte) 255);
		java.util.Arrays.fill(edge, Float.MAX_VALUE);
		for (int k = 0; k < n; k++) {
			int[] xz = OrCracks.column(k);
			if (xz[0] * xz[0] + xz[1] * xz[1] > OrCracks.HALF * OrCracks.HALF) {
				continue;
			}
			OrGeo.Cell2 c = g.cell2(xz[0], xz[1]);
			if (c != null) {
				owner[k] = (byte) c.island();
				edge[k] = c.edge();
			}
		}
		return new OrCracks.Cracks(new float[0], new int[0], owner, edge);
	}

	/**
	 * The top of each grid column of the land the plan read, from the origin ({@code Land.cols}: {@code take_columns}): the island's column
	 * from its bottom up, eroded where it is near an edge, its trailing air dropped; NaN where nothing was kept.
	 */
	private static Map<Long, Float> tops(OrGeo g, Map<Long, Col> land) {
		Map<Long, Float> out = new HashMap<>();
		for (int k = 0; k < OrCracks.SIDE * OrCracks.SIDE; k++) {
			int[] xz = OrCracks.column(k);
			int x = xz[0], z = xz[1];
			OrGeo.Cell c = g.cell(x, z);
			if (c == null || c.edge() < OrGeo.OR_CRACK) {
				continue;
			}
			Col col = land.get(OrMachineGoldenTest.colKey(g.origin[0] + x, g.origin[2] + z));
			if (col == null) {
				continue;
			}
			int below = 44;
			int bc = (int) Math.floor(g.bottom(c.island(), x, z, c.edge()) + 0.5f);
			int first = col.top() - below - g.origin[1];
			int start = Math.max(bc + 1, first);
			int skip = Math.max(start - first, 0);
			int len = below + 1 - skip;
			boolean[] solid = new boolean[Math.max(len, 0)];
			for (int j = 0; j < solid.length; j++) {
				solid[j] = !air(col.block(col.top() - below + skip + j));
				if (solid[j] && c.edge() < 5.0f && eroded(g, x, start + j, z, c.edge())) {
					solid[j] = false;
				}
			}
			int kept = solid.length;
			while (kept > 0 && !solid[kept - 1]) {
				kept--;
			}
			if (kept > 0) {
				out.put(OrMachineGoldenTest.colKey(x, z), (float) (start + kept));
			}
		}
		return out;
	}

	/** The pass's words of one frame as the golden has them in full: the listed ones, and the case's map where the frame says it has the same. */
	static int[] expected(OrGolden.Case c, OrGolden.Frame f) {
		int[] w = new int[f.passLen];
		for (Map.Entry<Integer, Integer> e : f.pass.entrySet()) {
			w[e.getKey()] = e.getValue();
		}
		if (f.passMapSame) {
			for (Map.Entry<Integer, Integer> e : c.shade.entrySet()) {
				w[OrWords.SH_AT + e.getKey()] = e.getValue();
			}
		}
		return w;
	}

	/**
	 * The shade a client is given for a case: the golden's map, and each island's reach read back from the pose words of the first frame (the
	 * golden has them as {@code reach + 1.5}, {@code lowest - 0.5}, {@code highest + 0.5}: the number that gives the same word).
	 */
	static OrShadow.Shade shadeOf(OrGolden.Case c) {
		int[] map = new int[OrShadow.CELLS];
		for (Map.Entry<Integer, Integer> e : c.shade.entrySet()) {
			map[e.getKey()] = e.getValue();
		}
		float[] reach = new float[OrGeo.OR_N * 3];
		Map<Integer, Integer> w = c.frames.get(c.frames.size() - 1).pass;
		for (int i = 0; i < OrGeo.OR_N; i++) {
			int at = OrShadow.POSE_AT + OrShadow.POSE * i;
			reach[3 * i] = giving(Float.intBitsToFloat(w.getOrDefault(at + 7, 0)), 1.5f);
			reach[3 * i + 1] = giving(Float.intBitsToFloat(w.getOrDefault(at + 8, 0)), -0.5f);
			reach[3 * i + 2] = giving(Float.intBitsToFloat(w.getOrDefault(at + 9, 0)), 0.5f);
		}
		return new OrShadow.Shade(map, reach);
	}

	/** A float v with {@code v + add} the word {@code word}, to the bit (the nearest of the few it could be). */
	private static float giving(float word, float add) {
		float v = word - add;
		for (float cand : new float[] {v, Math.nextUp(v), Math.nextDown(v), Math.nextUp(Math.nextUp(v)), Math.nextDown(Math.nextDown(v))}) {
			if (cand + add == word) {
				return cand;
			}
		}
		throw new AssertionError("no number gives the word " + word + " with " + add);
	}

	/**
	 * Whether word k of the {@code rider} case is the port's own, not the dump's: the rider's island goes round the machine in the port, where
	 * Horizon hangs it (the owner's decision, 2026-12-12; PARITY.md, {@code OrRideOrbitTest}), so its shadow's pose and the machine's solids (its arm
	 * follows it) are left out. Everything else of that case is still the Rust's to the bit.
	 */
	static boolean departs(OrGolden.Case c, int k) {
		if (!c.name.equals("rider") || c.rider < 0) {
			return false;
		}
		return k >= OrWords.SH_POSE_AT + OrWords.SH_POSE * c.rider && k < OrWords.SH_POSE_AT + OrWords.SH_POSE * (c.rider + 1)
				|| k >= OrWords.MC_AT && k < OrWords.MC_END;
	}

	private static long compare(String what, OrGolden.Case c, OrGeo g, int from) {
		long words = 0;
		for (OrGolden.Frame f : c.frames) {
			int[] want = expected(c, f);
			int[] mine = g.passWords(f.t);
			assertEquals(want.length, mine.length, what + " t " + f.t + ": the pass's length");
			for (int k = from; k < want.length; k++) {
				if (departs(c, k)) {
					continue;
				}
				assertEquals(Integer.toHexString(want[k]), Integer.toHexString(mine[k]), what + " t " + f.t + " pass[" + k + "]: the Rust has "
						+ Float.intBitsToFloat(want[k]) + " (as a float), Java " + Float.intBitsToFloat(mine[k]));
				words++;
			}
		}
		return words;
	}

	@Test
	void theShadowsWordsAreTheRusts() throws IOException {
		for (int seed : new int[] {37, 911}) {
			OrGolden gold = OrGolden.load(seed);
			long words = 0;
			for (String name : List.of("near", "rider", "core")) {
				OrGolden.Case c = gold.cases.get(name);
				assertEquals(OrShadow.CELLS, c.shadeN, "the map the dump has");
				OrGeo g = OrMachineGoldenTest.played(c);
				g.shade = shadeOf(c);
				words += compare("seed " + seed + " " + name, c, g, OrWords.SH_POSE_AT);
			}
			System.out.println("golden seed " + seed + " shadows: " + words + " pass words from SH_POSE_AT on (the poses, the map, the machine's solids), 3 cases of 16 frames, all to the bit");
			assertTrue(words > 3 * 16 * 9000);
		}
	}

	@Test
	void theShadowMapBakedFromTheLandIsTheRusts() throws Exception {
		Path land = OrMachineGoldenTest.landBig();
		for (int seed : new int[] {37, 911}) {
			OrGolden gold = OrGolden.load(seed);
			for (String name : List.of("near", "rider", "core")) {
				OrGolden.Case c = gold.cases.get(name);
				OrGeo g = OrMachineGoldenTest.played(c);
				Set<Long> need = new HashSet<>();
				for (int k = 0; k < OrCracks.SIDE * OrCracks.SIDE; k++) {
					int[] xz = OrCracks.column(k);
					need.add(OrMachineGoldenTest.colKey(g.origin[0] + xz[0], g.origin[2] + xz[1]));
				}
				Map<Long, Float> tops = tops(g, columns(land, need));
				OrShadow.Shade shade = new OrShadow.Shade();
				OrCracks.Cracks cracks = walked(g);
				for (int part = 0; part < OrShadow.PARTS; part++) {
					shade.part(g, cracks, (x, z) -> tops.getOrDefault(OrMachineGoldenTest.colKey(x, z), Float.NaN), part);
				}
				// (the map: every word)
				int differs = 0;
				for (int k = 0; k < OrShadow.CELLS; k++) {
					int want = c.shade.getOrDefault(k, 0);
					if (want != shade.words[k]) {
						differs++;
						assertEquals(Integer.toHexString(want), Integer.toHexString(shade.words[k]), "seed " + seed + " " + name + " map word " + k + " at " + java.util.Arrays.toString(OrCracks.column(k)));
					}
				}
				assertEquals(0, differs);
				// (and the reach the poses carry: every word of every frame from the shadows' poses on)
				g.shade = shade;
				long words = compare("seed " + seed + " " + name + " (baked)", c, g, OrWords.SH_POSE_AT);
				int inside = 0;
				for (int w : shade.words) {
					if ((w & 31) != OrShadow.NONE) {
						inside++;
					}
				}
				System.out.println("golden seed " + seed + " " + name + ": the map baked from the land (" + inside + " of " + OrShadow.CELLS + " grid points in an island, " + shade.read
						+ " tops read, " + shade.flat + " flat) and the poses' reach to the bit; " + words + " pass words compared");
				assertTrue(shade.read > 1000, "tops read: " + shade.read);
				assertTrue(shade.summary(g).startsWith(shade.read + " tops read, " + shade.flat + " flat; 0:"));
			}
		}
	}
}
