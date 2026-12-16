package dev.orbital.orrery;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;

/**
 * Package A's reader of Horizon's per-frame golden dumps ({@code tools/parity/orrery-golden/rust-orrery-golden-seed*.txt.gz}, written by
 * {@code orrery_golden_dump}; the format is the module doc of {@code strike/parity.rs} on Horizon's branch {@code orrery-dump}): every number
 * as its f32 bits, so a comparison is to the bit or to a few ulps. Test helper of {@code OrGoldenTest} and the plan's golden test.
 */
final class OrGolden {
	/** One frame of a case: the strike second and what the Rust's client had at it, words that are 0 left out. */
	static final class Frame {
		float t;
		int passLen, passNonzero;
		boolean passMapSame;
		final Map<Integer, Integer> pass = new TreeMap<>();
		int[] warp = new int[0];
		int posesN;
		final Map<Integer, Integer> poses = new TreeMap<>();
		int solidsN;
		final Map<Integer, Integer> solids = new TreeMap<>();
		int sparksN;
		final Map<Integer, Integer> sparks = new TreeMap<>();
		int[] apply = new int[0];
	}

	/** One case: a fresh geo ({@code pure}), or the plan played ({@code near}, {@code rider}, {@code core}). */
	static final class Case {
		String name;
		int seed;
		boolean terrain;
		double[] player = new double[3];
		long dayTime;
		/** The sky's three floats' bits, or null. */
		int[] sky;
		int rider;
		int[] origin = new int[3];
		/** {@code geo base I}: base, lift, fall, seed x, seed z. */
		final float[][] base = new float[OrGeo.OR_N][];
		final float[][] land = new float[OrGeo.OR_N][], landq = new float[OrGeo.OR_N][], rest = new float[OrGeo.OR_N][], hit = new float[OrGeo.OR_N][];
		/** {@code geo heave I*8+K}. */
		final Map<Integer, float[]> heave = new TreeMap<>();
		/** {@code geo gear K}: ground and hidden, or null. */
		final float[][] gear = new float[4][];
		final List<float[]> knocks = new ArrayList<>(), puffs = new ArrayList<>();
		int boxesN, eventsN;
		final List<int[]> events = new ArrayList<>();
		int debrisN = -1, debrisStride;
		String debrisHash;
		int shadeN;
		final Map<Integer, Integer> shade = new TreeMap<>();
		final List<Frame> frames = new ArrayList<>();
	}

	/** A line of the cells grid: the point, its cell (island -1: none) and the bits of the edge, the bottom and the warped point. */
	record CellLine(float x, float z, int island, int other, int edge, int bottom, int wx, int wz) {}

	int seed;
	final List<CellLine> cells = new ArrayList<>();
	/** {@code hash x z k bits}, {@code vn xbits zbits k bits}. */
	final List<int[]> hashes = new ArrayList<>(), noises = new ArrayList<>();
	/** {@code phi}: t bits, phi bits. */
	final List<int[]> phis = new ArrayList<>();
	/** {@code skyat DAY a p w}. */
	final Map<Long, int[]> skyAt = new TreeMap<>();
	/** {@code skyturn DAY stop keep}. */
	final Map<Long, int[]> skyStop = new HashMap<>();
	/** {@code turn DAY t turn}, per day. */
	final Map<Long, List<int[]>> turns = new TreeMap<>();
	final Map<String, Case> cases = new java.util.LinkedHashMap<>();

	static Path file(int seed) {
		return Path.of("tools/parity/orrery-golden/rust-orrery-golden-seed" + seed + ".txt.gz");
	}

	static OrGolden load(int seed) throws IOException {
		OrGolden g = new OrGolden();
		try (BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(Files.newInputStream(file(seed))), StandardCharsets.UTF_8))) {
			g.parse(r);
		}
		return g;
	}

	static float f(String hex) {
		return Float.intBitsToFloat(Integer.parseUnsignedInt(hex, 16));
	}

	static int bits(String hex) {
		return Integer.parseUnsignedInt(hex, 16);
	}

	private void parse(BufferedReader r) throws IOException {
		String line;
		Case c = null;
		Frame fr = null;
		String section = "";
		while ((line = r.readLine()) != null) {
			if (line.isEmpty() || line.startsWith("#")) {
				continue;
			}
			int hash = line.indexOf(" # ");
			String body = hash < 0 ? line : line.substring(0, hash);
			String[] t = body.split(" ");
			switch (t[0]) {
				case "golden" -> seed = Integer.parseInt(t[3]);
				case "cells" -> section = "cells";
				case "sky" -> section = "sky";
				case "case" -> {
					section = "case";
					c = new Case();
					fr = null;
					c.name = t[1];
					c.seed = Integer.parseInt(t[3]);
					c.terrain = t[5].equals("1");
					c.player = new double[] {Double.parseDouble(t[7]), Double.parseDouble(t[8]), Double.parseDouble(t[9])};
					c.dayTime = Long.parseLong(t[11]);
					c.sky = t[13].equals("-") ? null : new int[] {bits(t[13]), bits(t[14]), bits(t[15])};
					c.rider = Integer.parseInt(t[17]);
					c.origin = new int[] {Integer.parseInt(t[19]), Integer.parseInt(t[20]), Integer.parseInt(t[21])};
					cases.put(c.name, c);
				}
				default -> {
					if (section.equals("cells")) {
						cellLine(t);
					} else if (section.equals("sky")) {
						skyLine(t);
					} else {
						fr = caseLine(c, fr, t);
					}
				}
			}
		}
	}

	private void cellLine(String[] t) {
		switch (t[0]) {
			case "c" -> {
				int i = Integer.parseInt(t[3]);
				cells.add(new CellLine(f(t[1]), f(t[2]), i, Integer.parseInt(t[4]), i < 0 ? 0 : bits(t[5]), i < 0 ? 0 : bits(t[6]), bits(t[7]), bits(t[8])));
			}
			case "hash" -> hashes.add(new int[] {Integer.parseInt(t[1]), Integer.parseInt(t[2]), Integer.parseInt(t[3]), bits(t[4])});
			case "vn" -> noises.add(new int[] {bits(t[1]), bits(t[2]), Integer.parseInt(t[3]), bits(t[4])});
			default -> throw new IllegalStateException("cells section: " + String.join(" ", t));
		}
	}

	private void skyLine(String[] t) {
		switch (t[0]) {
			case "phi" -> phis.add(new int[] {bits(t[2]), bits(t[3])});
			case "skyat" -> {
				if (!t[1].equals("nether")) {
					skyAt.put(Long.parseLong(t[1]), new int[] {bits(t[2]), bits(t[3]), bits(t[4])});
				}
			}
			case "skyturn" -> skyStop.put(Long.parseLong(t[1]), new int[] {bits(t[3]), bits(t[5])});
			case "turn" -> turns.computeIfAbsent(Long.parseLong(t[1]), k -> new ArrayList<>()).add(new int[] {bits(t[2]), bits(t[3])});
			default -> throw new IllegalStateException("sky section: " + String.join(" ", t));
		}
	}

	private static float[] hexes(String[] t, int from) {
		float[] out = new float[t.length - from];
		for (int k = 0; k < out.length; k++) {
			out[k] = f(t[from + k]);
		}
		return out;
	}

	private Frame caseLine(Case c, Frame fr, String[] t) {
		switch (t[0]) {
			case "geo" -> {
				int i = Integer.parseInt(t[2]);
				switch (t[1]) {
					case "base" -> c.base[i] = hexes(t, 3);
					case "land" -> c.land[i] = hexes(t, 3);
					case "landq" -> c.landq[i] = hexes(t, 3);
					case "rest" -> c.rest[i] = hexes(t, 3);
					case "hit" -> c.hit[i] = hexes(t, 3);
					case "heave" -> c.heave.put(i, hexes(t, 3));
					case "gear" -> c.gear[i] = t[3].equals("-") ? null : hexes(t, 3);
					case "knock" -> c.knocks.add(hexes(t, 3));
					case "puff" -> c.puffs.add(hexes(t, 3));
					default -> throw new IllegalStateException("geo " + t[1]);
				}
			}
			case "boxes" -> c.boxesN = Integer.parseInt(t[1]);
			case "b" -> {
			}
			case "events" -> c.eventsN = Integer.parseInt(t[1]);
			case "ev" -> c.events.add(new int[] {bits(t[2]), bits(t[3]), bits(t[4]), bits(t[5]), Integer.parseInt(t[6])});
			case "debris" -> {
				c.debrisN = Integer.parseInt(t[1]);
				c.debrisStride = Integer.parseInt(t[2]);
				c.debrisHash = t[4];
			}
			case "d" -> {
			}
			case "shademap" -> c.shadeN = Integer.parseInt(t[1]);
			case "m" -> c.shade.put(Integer.parseInt(t[1]), bits(t[2]));
			case "at" -> {
				fr = new Frame();
				fr.t = f(t[2]);
				c.frames.add(fr);
			}
			case "pass" -> {
				fr.passLen = Integer.parseInt(t[1]);
				fr.passNonzero = Integer.parseInt(t[2]);
			}
			case "passmap" -> fr.passMapSame = t[1].equals("same");
			case "w" -> fr.pass.put(Integer.parseInt(t[1]), bits(t[2]));
			case "warp" -> fr.warp = new int[Integer.parseInt(t[1])];
			case "f" -> fr.warp[Integer.parseInt(t[1])] = bits(t[2]);
			case "poses" -> fr.posesN = Integer.parseInt(t[1]);
			case "p" -> fr.poses.put(Integer.parseInt(t[1]), bits(t[2]));
			case "solids" -> fr.solidsN = Integer.parseInt(t[1]);
			case "s" -> fr.solids.put(Integer.parseInt(t[1]), bits(t[2]));
			case "sparks" -> fr.sparksN = Integer.parseInt(t[1]);
			case "k" -> fr.sparks.put(Integer.parseInt(t[1]), bits(t[2]));
			case "apply" -> fr.apply = new int[Integer.parseInt(t[1])];
			case "a" -> fr.apply[Integer.parseInt(t[1])] = bits(t[2]);
			default -> throw new IllegalStateException("case line: " + String.join(" ", t));
		}
		return fr;
	}

	// ---- comparing floats ------------------------------------------------------------------------------------------------------

	/** How many floats lie between {@code a} and {@code b} (0: the same bits; a sign change counts through zero). */
	static long ulps(float a, float b) {
		if (Float.isNaN(a) || Float.isNaN(b)) {
			return Float.isNaN(a) && Float.isNaN(b) ? 0 : Long.MAX_VALUE;
		}
		return Math.abs(order(a) - order(b));
	}

	private static long order(float f) {
		int x = Float.floatToRawIntBits(f);
		return x < 0 ? -(long) (x & 0x7FFF_FFFF) : x;
	}
}
