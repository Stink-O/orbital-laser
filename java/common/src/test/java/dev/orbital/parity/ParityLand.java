package dev.orbital.parity;

import dev.orbital.world.Columns;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * The synthetic land of tools/parity/land.txt.gz (written by make_land.py), which the Rust side reads too. One column a
 * line: `x z top y:block y:block ...`. `top` is the column's WORLD_SURFACE height; each `y:block` starts a run going up to
 * the next one's start (and, for the last, to top - 1); under the first run it is stone, from `top` up air. Columns not in
 * the file are not loaded.
 */
public final class ParityLand {
	private record Col(int top, int[] starts, String[] names) {}

	private final Map<Long, Col> cols = new HashMap<>();
	/** How far the scenario is moved from the file's place: the land's column (x, z) is the file's (x - ox, z - oz). */
	private int ox, oz;

	void offset(int ox, int oz) {
		this.ox = ox;
		this.oz = oz;
	}

	/**
	 * Whether surveys are answered with the water over the ground too (`water`; the Rust harness's `set_test_wet`), and whether a
	 * made-up lake lies over the land as well: WET_DEEP deep over every column within WET_R of the target with (x + z) from the
	 * target over WET_EDGE, its blocks still the land's. The Earthquake's only (its cut seals the water beside it, draws falls).
	 */
	boolean water, lake;
	int tx, tz;
	static final int WET_DEEP = 4, WET_R = 110, WET_EDGE = 15;

	/** How deep the water over column (x, z)'s ground stands (ground.rs's `water`: the height without leaves over the bed): 0 dry. */
	int water(int x, int z) {
		Col c = cols.get(key(x - ox, z - oz));
		if (c == null) {
			return 0;
		}
		int g = ground(x, z), top = c.starts[0];
		for (int y = c.top - 1; y >= c.starts[0]; y--) {
			String n = block(c, y);
			if (n.endsWith("air") || n.endsWith("_leaves") || plant(n)) {
				continue;
			}
			top = y + 1;
			break;
		}
		int d = Math.max(0, top - g);
		int dx = x - tx, dz = z - tz;
		if (lake && dx + dz > WET_EDGE && (long) dx * dx + (long) dz * dz <= (long) WET_R * WET_R) {
			d = Math.max(d, WET_DEEP);
		}
		return d;
	}

	private static long key(int x, int z) {
		return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
	}

	public static ParityLand load(Path gz) throws Exception {
		ParityLand l = new ParityLand();
		Map<String, String> names = new HashMap<>();
		try (BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(Files.newInputStream(gz)), StandardCharsets.UTF_8))) {
			String line;
			while ((line = r.readLine()) != null) {
				if (line.isEmpty()) {
					continue;
				}
				String[] t = line.split(" ");
				int x = Integer.parseInt(t[0]), z = Integer.parseInt(t[1]), top = Integer.parseInt(t[2]);
				int[] starts = new int[t.length - 3];
				String[] ns = new String[t.length - 3];
				for (int i = 3; i < t.length; i++) {
					int c = t[i].indexOf(':');
					starts[i - 3] = Integer.parseInt(t[i].substring(0, c));
					ns[i - 3] = names.computeIfAbsent(t[i].substring(c + 1), s -> s);
				}
				l.cols.put(key(x, z), new Col(top, starts, ns));
			}
		}
		return l;
	}

	int size() {
		return cols.size();
	}

	private static String block(Col c, int y) {
		if (y >= c.top) {
			return "minecraft:air";
		}
		for (int i = c.starts.length - 1; i >= 0; i--) {
			if (c.starts[i] <= y) {
				return c.names[i];
			}
		}
		return "minecraft:stone";
	}

	private static boolean plant(String n) {
		return n.endsWith("short_grass") || n.endsWith("poppy") || n.endsWith("fern") || n.endsWith("tall_grass") || n.endsWith("dead_bush");
	}

	/** One above the highest block that is not air, a plant, leaves or a fluid (logs count); MIN_VALUE where not loaded. */
	public int ground(int x, int z) {
		Col c = cols.get(key(x - ox, z - oz));
		if (c == null) {
			return Integer.MIN_VALUE;
		}
		for (int y = c.top - 1; y >= c.starts[0]; y--) {
			String n = block(c, y);
			if (n.endsWith("air") || n.endsWith("_leaves") || n.endsWith("water") || n.endsWith("lava") || plant(n)) {
				continue;
			}
			return y + 1;
		}
		return c.starts[0];
	}

	/** What a land read of `xz` (x0, z0, x1, z1, ...) answers with: `below` under each top and `above` from it up. */
	public Columns.Answer answer(int[] xz, int below, int above) {
		int n = xz.length / 2, per = below + above;
		List<String> palette = new ArrayList<>(List.of("minecraft:air"));
		int[] bases = new int[n];
		short[] blocks = new short[n * per];
		// (the biome tints the Rust's test answers carry: a dappled forest east of x 40, the plains' elsewhere: grass, foliage, water)
		int[] tints = new int[3 * n];
		for (int i = 0; i < n; i++) {
			int[] t = xz[2 * i] > 40 ? new int[] {0xDF6827, 0xE68E30, 0x375154} : new int[] {0x91BD59, 0x77AB2F, 0x3F76E4};
			System.arraycopy(t, 0, tints, 3 * i, 3);
		}
		for (int i = 0; i < n; i++) {
			Col c = cols.get(key(xz[2 * i] - ox, xz[2 * i + 1] - oz));
			if (c == null) {
				bases[i] = Integer.MIN_VALUE;
				continue;
			}
			bases[i] = c.top;
			for (int j = 0; j < per; j++) {
				String name = block(c, c.top - below + j);
				int p = palette.indexOf(name);
				if (p < 0) {
					palette.add(name);
					p = palette.size() - 1;
				}
				blocks[i * per + j] = (short) p;
			}
		}
		return new Columns.Answer(xz, palette, bases, blocks, per, below, tints);
	}
}
