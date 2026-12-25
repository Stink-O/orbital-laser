package dev.orbital.naughtylist;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The things the strike throws and leaves, as blocks: presents, candy canes, small Christmas trees, baubles. One model is both what is
 * drawn flying (its blocks merged into boxes that never share a face's plane inside one another, so nothing flickers) and what is laid
 * in the world where it lands. Blocks are at whole x, y, z; the model stands on y = 0 and its middle is over x = z = 0.
 */
public final class NlModel {
	public record Vox(int x, int y, int z, String block) {}

	/** A merged run of one block: its low corner and its size. */
	public record Box(int x, int y, int z, int w, int h, int d, String block) {}

	public final List<Vox> voxels;
	public final List<Box> boxes;
	/** Its middle's height, which it turns about in the air. */
	public final double middle;
	public final int tall;

	private NlModel(Map<Long, String> at) {
		List<Vox> v = new ArrayList<>();
		int top = 0;
		for (Map.Entry<Long, String> e : at.entrySet()) {
			long k = e.getKey();
			v.add(new Vox(x(k), y(k), z(k), e.getValue()));
			top = Math.max(top, y(k) + 1);
		}
		v.sort((a, b) -> a.y != b.y ? a.y - b.y : a.z != b.z ? a.z - b.z : a.x - b.x);
		voxels = List.copyOf(v);
		tall = top;
		middle = top / 2.0;
		boxes = List.copyOf(merge(at, v));
	}

	static long key(int x, int y, int z) {
		return (long) (x + 512) << 20 | (long) (y + 512) << 10 | (z + 512);
	}

	private static int x(long k) {
		return (int) (k >> 20 & 1023) - 512;
	}

	private static int y(long k) {
		return (int) (k >> 10 & 1023) - 512;
	}

	private static int z(long k) {
		return (int) (k & 1023) - 512;
	}

	static List<Box> merge(Map<Long, String> from, List<Vox> order) {
		Map<Long, String> left = new HashMap<>(from);
		List<Box> out = new ArrayList<>();
		for (Vox v : order) {
			if (!v.block.equals(left.get(key(v.x, v.y, v.z)))) {
				continue;
			}
			int w = 1, h = 1, d = 1;
			while (all(left, v, w, 0, 0, 1, h, d)) {
				w++;
			}
			while (all(left, v, 0, 0, d, w, h, 1)) {
				d++;
			}
			while (all(left, v, 0, h, 0, w, 1, d)) {
				h++;
			}
			for (int i = 0; i < w; i++) {
				for (int j = 0; j < h; j++) {
					for (int k = 0; k < d; k++) {
						left.remove(key(v.x + i, v.y + j, v.z + k));
					}
				}
			}
			out.add(new Box(v.x, v.y, v.z, w, h, d, v.block));
		}
		return out;
	}

	private static boolean all(Map<Long, String> m, Vox v, int dx, int dy, int dz, int w, int h, int d) {
		for (int i = 0; i < w; i++) {
			for (int j = 0; j < h; j++) {
				for (int k = 0; k < d; k++) {
					if (!v.block.equals(m.get(key(v.x + dx + i, v.y + dy + j, v.z + dz + k)))) {
						return false;
					}
				}
			}
		}
		return true;
	}

	private static final String M = "minecraft:";
	private static final String[][] WRAP = {{"red_concrete", "gold_block"}, {"green_concrete", "red_concrete"}, {"white_concrete", "red_concrete"},
			{"blue_concrete", "white_concrete"}, {"gold_block", "red_concrete"}, {"purple_concrete", "gold_block"}, {"black_concrete", "red_concrete"},
			{"light_blue_concrete", "white_concrete"}, {"red_concrete", "white_concrete"}, {"green_concrete", "gold_block"}};
	private static final String[] LIGHTS = {"shroomlight", "sea_lantern", "ochre_froglight", "verdant_froglight", "pearlescent_froglight"};

	public static int wraps() {
		return WRAP.length;
	}

	/** A present `n` across (odd) and `h` tall: wrapped, a ribbon round both ways standing in the paper, a lid a step wider, a bow. */
	public static NlModel present(int n, int h, int wrap) {
		String paper = M + WRAP[wrap % WRAP.length][0], ribbon = M + WRAP[wrap % WRAP.length][1];
		Map<Long, String> m = new HashMap<>();
		int r = n / 2;
		boolean lid = n >= 5;
		for (int x = -r; x <= r; x++) {
			for (int z = -r; z <= r; z++) {
				for (int y = 0; y < h; y++) {
					// (the lid's edge hangs over: the box under it is a block in)
					if (lid && y < h - 2 && (Math.abs(x) == r || Math.abs(z) == r) || lid && y >= h - 2 && Math.abs(x) == r && Math.abs(z) == r) {
						continue;
					}
					m.put(key(x, y, z), x == 0 || z == 0 ? ribbon : paper);
				}
			}
		}
		// (the bow: a knot and two loops standing up from it, open in the middle)
		m.put(key(0, h, 0), ribbon);
		if (lid) {
			for (int s = -1; s <= 1; s += 2) {
				m.put(key(s, h, 0), ribbon);
				m.put(key(2 * s, h + 1, 0), ribbon);
				m.put(key(s, h + 2, 0), ribbon);
				if (n >= 7) {
					m.put(key(0, h, s), ribbon);
					m.put(key(0, h + 1, 2 * s), ribbon);
					m.put(key(0, h + 2, s), ribbon);
				}
			}
		} else {
			m.put(key(1, h, 0), ribbon);
			m.put(key(-1, h, 0), ribbon);
		}
		return new NlModel(m);
	}

	/** A candy cane: a straight stem and a round hook over the top that comes down again, `radius` its half thickness, striped on a slant. */
	public static NlModel cane(int stem, double hook, double radius, int colour) {
		String white = M + "white_concrete", red = M + (colour == 1 ? "green_concrete" : "red_concrete");
		Map<Long, String> m = new HashMap<>();
		int e = (int) Math.ceil(hook + radius) + 1;
		double tail = hook * 0.55;
		for (int x = -e; x <= e; x++) {
			for (int y = 0; y <= stem + e; y++) {
				for (int z = -3; z <= 3; z++) {
					double best = 1e9, s = 0, side = 0;
					double px = x + hook, py = y + 0.5;
					// the stem, at x = -hook; then the half ring round (0, stem); then the short end hanging at x = +hook
					double sy = Math.max(0, Math.min(stem, py)), d = Math.sqrt(px * px + (py - sy) * (py - sy) + z * z);
					if (d < best) {
						best = d;
						s = sy;
						side = px;
					}
					double a = Math.atan2(py - stem, x), r = Math.hypot(x, py - stem);
					if (a >= 0) {
						d = Math.hypot(r - hook, z);
						if (d < best) {
							best = d;
							s = stem + (Math.PI - a) * hook;
							side = hook - r;
						}
					}
					double qx = x - hook, ty = Math.max(stem - tail, Math.min(stem, py));
					d = Math.sqrt(qx * qx + (py - ty) * (py - ty) + z * z);
					if (d < best) {
						best = d;
						s = stem + Math.PI * hook + (stem - ty);
						side = -qx;
					}
					if (best <= radius) {
						// (the stripes wind: they lie on a slant across the stick, and run on round the hook)
						double band = (s + side * 0.8 + z * 0.8) / (radius * 2.6);
						m.put(key(x, y, z), band - Math.floor(band) < 0.5 ? red : white);
					}
				}
			}
		}
		return new NlModel(m);
	}

	/** A small Christmas tree `h` tall: tiers of spruce each wider than the one over it, lights and baubles on the tips, a star. */
	public static NlModel tree(int h, int seed) {
		Map<Long, String> m = new HashMap<>();
		String leaf = M + "spruce_leaves[persistent=true]", log = M + "spruce_log";
		int trunk = 2;
		for (int y = 0; y < h - 1; y++) {
			m.put(key(0, y, 0), log);
			if (y < trunk) {
				continue;
			}
			double up = (double) (y - trunk) / (h - trunk);
			int tier = (y - trunk) % 3;
			double r = (1 - up) * h * 0.36 + 0.6 - tier * 0.75;
			int e = (int) Math.ceil(r);
			for (int x = -e; x <= e; x++) {
				for (int z = -e; z <= e; z++) {
					double d = Math.hypot(x, z);
					if (d > r + 0.15 || x == 0 && z == 0) {
						continue;
					}
					double k = dev.orbital.util.RustMath.mh(x * 31 + z * 17 + y * 101, seed, 0x5e);
					boolean tip = d > r - 0.85 && tier == 0;
					m.put(key(x, y, z), tip && k < 0.34 ? M + LIGHTS[(int) (k * 97) % LIGHTS.length] : tip && k < 0.46 ? M + (k < 0.4 ? "red_concrete" : "gold_block") : leaf);
				}
			}
		}
		m.put(key(0, h - 1, 0), leaf);
		m.put(key(0, h, 0), M + "glowstone");
		m.put(key(0, h + 1, 0), M + "gold_block");
		m.put(key(1, h, 0), M + "gold_block");
		m.put(key(-1, h, 0), M + "gold_block");
		return new NlModel(m);
	}

	/** A bauble: a ball `r` round with a band and an iron cap, some of them cracked open and lit inside. */
	public static NlModel bauble(double r, int colour) {
		String[] c = {"red_concrete", "gold_block", "green_concrete", "blue_concrete", "white_concrete"};
		String skin = M + c[colour % c.length], band = M + c[(colour + 1) % c.length];
		Map<Long, String> m = new HashMap<>();
		int e = (int) Math.ceil(r);
		for (int x = -e; x <= e; x++) {
			for (int y = 0; y <= 2 * e; y++) {
				for (int z = -e; z <= e; z++) {
					double d = Math.sqrt(x * x + (y - e) * (y - e) + z * z);
					if (d <= r + 0.2) {
						boolean crack = x + (y - e) > r * 1.05 && z > -1;
						if (!crack) {
							m.put(key(x, y, z), d < r - 1 ? M + "shroomlight" : y == e ? band : skin);
						}
					}
				}
			}
		}
		// (its cap from the ball's own top up: between whole sizes that is a block under 2e)
		for (int y = 2 * e + 2; y > e && !m.containsKey(key(0, y, 0)); y--) {
			m.put(key(0, y, 0), M + "gold_block");
		}
		return new NlModel(m);
	}
}
