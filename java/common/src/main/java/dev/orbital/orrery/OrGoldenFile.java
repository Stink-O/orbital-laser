package dev.orbital.orrery;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

/**
 * TEST SUPPORT (in the main sources like {@link FakeOrRender}, so the unit tests and the game tests share one reader): Horizon's
 * golden dump of the Orrery's client data, {@code tools/parity/orrery-golden/rust-orrery-golden-seedN.txt.gz}, whose format is the
 * module doc of {@code mod/src/strike/parity.rs} on Horizon's branch {@code orrery-dump}. Every number is its f32's bits in hex
 * (then the value, which this reader ignores), so what it gives back is exactly what the Rust had, bit for bit.
 *
 * <p>Read here: the file's {@code cells} (a grid of {@code OrGeo::cell2} and {@code bottom}), and one {@code case} at a time with
 * its islands' numbers ({@code geo base}), its {@code boxes} and, for each strike second it has a frame at, the pass's words
 * ({@code pass}, with the shadows' map put in where {@code passmap same} says), the warp's 216 floats, the machine's poses and
 * solids. Words and floats a line does not list are 0, as in the dump. Package D's {@code OrTableTest} and the real-driver client
 * test use it; nothing in the mod does.
 */
public final class OrGoldenFile {
	private OrGoldenFile() {}

	/** One {@code cells} line: where it was asked (from the origin), the island it is of (-1: outside the disc) and the one beside it, how far from its edge, how low it hangs, and the warped coordinates. */
	public record Cell(float x, float z, int island, int other, float edge, float bottom, float wx, float wz) {}

	/** One strike second of a case: {@code OrGeo.pass_data}, {@code warp_data}, {@code or_machine::poses} and {@code solid_words} then. */
	public record Frame(float t, int[] pass, float[] warp, float[] poses, int[] solids) {}

	/** One case ({@code pure}, {@code near}, {@code rider}, {@code core}): the geo's numbers a client builds, and its frames. */
	public static final class Case {
		public String name;
		public int seed;
		public boolean terrain;
		public int[] origin = new int[3];
		public int rider = -1;
		/** From {@code geo base I}: the depth, when it lifts and falls, its seed point. */
		public final float[] base = new float[OrGeo.OR_N], lift = new float[OrGeo.OR_N], fall = new float[OrGeo.OR_N];
		public final float[][] seedPoints = new float[OrGeo.OR_N][2];
		/** {@code geo land/landq/rest I}: where each lands, how it lies, where it rests (x y z; x y z w; x y z). */
		public final float[][] land = new float[OrGeo.OR_N][], landQ = new float[OrGeo.OR_N][], rest = new float[OrGeo.OR_N][];
		/** {@code geo gear K}: {ground, hidden}, or null. */
		public final float[][] gear = new float[4][];
		/** {@code geo knock N}: island, t, up, axis x y z, tilt. {@code geo puff N}: island, t, x, z, size. */
		public final List<float[]> knocks = new ArrayList<>(), puffs = new ArrayList<>();
		/** The day's time and the sky's three floats as the case fired ({@code case ... day_time D sky A P W}), or null. */
		public long dayTime;
		public float[] sky;
		public double[] player = new double[3];
		/** {@code or_machine::boxes()}: the floats. */
		public float[] boxes = new float[0];
		/** {@code shademap}: the packed words. */
		public int[] shadeMap = new int[0];
		public final List<Frame> frames = new ArrayList<>();

		/**
		 * The facts a server would have sent for this case, as the golden has them: LAND, GEARS (if any gear is known), KNOCKS, and, from
		 * the first frame that has the cracks' words (the golden holds the pass's, not the walk's), CRACKS with the case's puffs. No SHADE
		 * (the golden has the map but not each island's reach) and no CONTACTS (it dumps none).
		 */
		public List<OrFacts.Part> facts() {
			List<OrFacts.Part> out = new ArrayList<>();
			float[] land3 = new float[OrGeo.OR_N * 3], q4 = new float[OrGeo.OR_N * 4], rest3 = new float[OrGeo.OR_N * 3];
			for (int i = 0; i < OrGeo.OR_N; i++) {
				System.arraycopy(land[i], 0, land3, 3 * i, 3);
				System.arraycopy(landQ[i], 0, q4, 4 * i, 4);
				System.arraycopy(rest[i], 0, rest3, 3 * i, 3);
			}
			out.add(new OrFacts.Land(base.clone(), land3, q4, rest3));
			float[] g = new float[12];
			boolean any = false;
			for (int k = 0; k < 4; k++) {
				if (gear[k] != null) {
					any = true;
					g[3 * k] = 1.0f;
					g[3 * k + 1] = gear[k][0];
					g[3 * k + 2] = gear[k][1];
				}
			}
			if (any) {
				out.add(new OrFacts.Gears(g));
			}
			int[] counts = new int[OrGeo.OR_N];
			float[] data = new float[knocks.size() * OrWords.KNOCK];
			// (the dump lists them island by island, in order: island, t, up, axis x y z, tilt)
			int at = 0;
			for (int i = 0; i < OrGeo.OR_N; i++) {
				for (float[] k : knocks) {
					if ((int) k[0] == i) {
						counts[i]++;
						System.arraycopy(k, 1, data, at, OrWords.KNOCK);
						at += OrWords.KNOCK;
					}
				}
			}
			out.add(new OrFacts.Knocks(counts, data));
			for (Frame f : frames) {
				if (f.pass().length > OrWords.MAP_END && f.t() < OrGeo.OR_T_CRACKS_GONE) {
					int ns = (int) Float.intBitsToFloat(f.pass()[OrWords.SEG_AT]);
					float[] segs = new float[ns * OrWords.SEG];
					for (int i = 0; i < segs.length; i++) {
						segs[i] = Float.intBitsToFloat(f.pass()[OrWords.SEG_AT + 1 + i]);
					}
					int[] map = java.util.Arrays.copyOfRange(f.pass(), OrWords.MAP_AT, OrWords.MAP_AT + OrWords.MAP_WORDS);
					float[] pf = new float[puffs.size() * OrWords.PUFF];
					for (int i = 0; i < puffs.size(); i++) {
						System.arraycopy(puffs.get(i), 0, pf, i * OrWords.PUFF, OrWords.PUFF);
					}
					out.add(new OrFacts.Cracks(segs, map, pf));
					break;
				}
			}
			return out;
		}

		public Frame at(float t) {
			for (Frame f : frames) {
				if (f.t() == t) {
					return f;
				}
			}
			throw new IllegalArgumentException("no frame at " + t + " in the case " + name);
		}
	}

	private static BufferedReader open(Path file) throws IOException {
		var in = Files.newInputStream(file);
		return new BufferedReader(new InputStreamReader(file.toString().endsWith(".gz") ? new GZIPInputStream(in, 1 << 16) : in, StandardCharsets.UTF_8), 1 << 16);
	}

	private static float f(String hex) {
		return Float.intBitsToFloat((int) Long.parseLong(hex, 16));
	}

	private static float[] floats(String[] p, int from) {
		float[] out = new float[p.length - from];
		for (int i = from; i < p.length; i++) {
			out[i - from] = f(p[i]);
		}
		return out;
	}

	private static int w(String hex) {
		return (int) Long.parseLong(hex, 16);
	}

	/** The file's {@code cells}. */
	public static List<Cell> cells(Path file) throws IOException {
		List<Cell> out = new ArrayList<>();
		try (BufferedReader r = open(file)) {
			boolean in = false;
			for (String line; (line = r.readLine()) != null;) {
				if (line.startsWith("cells ")) {
					in = true;
				} else if (in && line.startsWith("c ")) {
					String[] p = line.split("#")[0].trim().split(" ");
					int island = Integer.parseInt(p[3]);
					out.add(island < 0 ? new Cell(f(p[1]), f(p[2]), -1, -1, 0f, 0f, f(p[7]), f(p[8]))
							: new Cell(f(p[1]), f(p[2]), island, Integer.parseInt(p[4]), f(p[5]), f(p[6]), f(p[7]), f(p[8])));
				} else if (in && !line.startsWith("hash") && !line.startsWith("vn")) {
					break;
				}
			}
		}
		return out;
	}

	/** The case called {@code name} (null when the file has none). */
	public static Case read(Path file, String name) throws IOException {
		try (BufferedReader r = open(file)) {
			Case c = null;
			float t = 0;
			int[] pass = null;
			float[] warp = null, poses = null;
			int[] solids = null;
			int[] map = null;
			int mapAt = 0;
			String section = "";
			for (String line; (line = r.readLine()) != null;) {
				if (line.startsWith("case ")) {
					if (c != null) {
						break;
					}
					String[] p = line.split(" ");
					if (!p[1].equals(name)) {
						continue;
					}
					c = new Case();
					c.name = name;
					c.seed = Integer.parseInt(p[3]);
					c.terrain = p[5].equals("1");
					// ("case NAME seed S terrain T player X Y Z day_time D sky A P W rider R origin X Y Z")
					// (from the third word: the case's own name, `rider`, is the second, and is not the key that follows it)
					for (int k = 2; k + 1 < p.length; k++) {
						if (p[k].equals("player")) {
							c.player = new double[] {Double.parseDouble(p[k + 1]), Double.parseDouble(p[k + 2]), Double.parseDouble(p[k + 3])};
						} else if (p[k].equals("day_time")) {
							c.dayTime = Long.parseLong(p[k + 1]);
						} else if (p[k].equals("sky") && !p[k + 1].equals("-")) {
							c.sky = new float[] {f(p[k + 1]), f(p[k + 2]), f(p[k + 3])};
						} else if (p[k].equals("rider")) {
							c.rider = Integer.parseInt(p[k + 1]);
						} else if (p[k].equals("origin")) {
							c.origin = new int[] {Integer.parseInt(p[k + 1]), Integer.parseInt(p[k + 2]), Integer.parseInt(p[k + 3])};
						}
					}
					continue;
				}
				if (c == null) {
					continue;
				}
				String[] p = line.split("#")[0].trim().split(" ");
				switch (p[0]) {
					case "geo" -> {
						switch (p[1]) {
							case "base" -> {
								int i = Integer.parseInt(p[2]);
								c.base[i] = f(p[3]);
								c.lift[i] = f(p[4]);
								c.fall[i] = f(p[5]);
								c.seedPoints[i] = new float[] {f(p[6]), f(p[7])};
							}
							case "land" -> c.land[Integer.parseInt(p[2])] = floats(p, 3);
							case "landq" -> c.landQ[Integer.parseInt(p[2])] = floats(p, 3);
							case "rest" -> c.rest[Integer.parseInt(p[2])] = floats(p, 3);
							case "gear" -> c.gear[Integer.parseInt(p[2])] = p[3].equals("-") ? null : floats(p, 3);
							case "knock" -> c.knocks.add(floats(p, 3));
							case "puff" -> c.puffs.add(floats(p, 3));
							default -> {
							}
						}
					}
					case "boxes" -> {
						c.boxes = new float[Integer.parseInt(p[1])];
						section = "b";
					}
					case "events" -> section = "";
					case "shademap" -> {
						map = new int[Integer.parseInt(p[1])];
						c.shadeMap = map;
						mapAt = Integer.parseInt(p[2]);
						section = "m";
					}
					case "at" -> {
						if (pass != null) {
							c.frames.add(new Frame(t, pass, warp, poses, solids));
						}
						t = f(p[2]);
						pass = null;
						warp = null;
						poses = null;
						solids = null;
						section = "";
					}
					case "pass" -> {
						pass = new int[Integer.parseInt(p[1])];
						section = "w";
					}
					case "passmap" -> {
						if (p[1].equals("same") && map != null && pass.length > mapAt) {
							System.arraycopy(map, 0, pass, mapAt, Math.min(map.length, pass.length - mapAt));
						}
					}
					case "warp" -> {
						warp = new float[Integer.parseInt(p[1])];
						section = "f";
					}
					case "poses" -> {
						poses = new float[Integer.parseInt(p[1])];
						section = "p";
					}
					case "solids" -> {
						solids = new int[Integer.parseInt(p[1])];
						section = "s";
					}
					case "sparks", "apply" -> section = "";
					case "debris", "d" -> section = "";
					case "b" -> {
						if (section.equals("b")) {
							c.boxes[Integer.parseInt(p[1])] = f(p[2]);
						}
					}
					case "m" -> {
						if (section.equals("m")) {
							map[Integer.parseInt(p[1])] = w(p[2]);
						}
					}
					case "w" -> {
						if (section.equals("w")) {
							pass[Integer.parseInt(p[1])] = w(p[2]);
						}
					}
					case "f" -> {
						if (section.equals("f")) {
							warp[Integer.parseInt(p[1])] = f(p[2]);
						}
					}
					case "p" -> {
						if (section.equals("p")) {
							poses[Integer.parseInt(p[1])] = f(p[2]);
						}
					}
					case "s" -> {
						if (section.equals("s")) {
							solids[Integer.parseInt(p[1])] = w(p[2]);
						}
					}
					default -> {
					}
				}
			}
			if (c != null && pass != null) {
				c.frames.add(new Frame(t, pass, warp, poses, solids));
			}
			return c;
		}
	}
}
