package dev.orbital.naughtylist;

import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.vnoise;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The black tree the last present leaves on its crater's floor: a burnt fir, tier on tier of drooping boughs round a gnarled trunk,
 * strings of coloured lights wound round it, baubles under the bough ends, a heap of presents at its foot, and at last its star.
 */
public final class NlTree {
	private NlTree() {}

	/** The floor it stands on, the tree's top, and the star's middle: blocks over the target's ground (the words' y). */
	public static final int FLOOR = -(int) NlClock.CRATER_D, TOP = FLOOR + (int) NlClock.TREE_H, STAR_Y = TOP + 4;
	/** The star from its middle to a point, and half its thickness. */
	public static final double STAR_R = 5.2;
	public static final int STAR_THICK = 1;
	/** The level floor's radius round it. */
	static final double LEVEL = 30;

	/** A block of it: from the target block's column, and over the crater's floor. */
	public record Vox(int x, int y, int z, String block) {}

	private static final String[] LIGHTS = {"shroomlight", "verdant_froglight", "sea_lantern", "red", "ochre_froglight", "pearlescent_froglight", "blue", "green"};
	private static final String[] BALLS = {"red_concrete", "gold_block", "green_concrete", "white_concrete", "purple_concrete", "light_blue_concrete"};

	private static long key(int x, int y, int z) {
		return (long) (x + 512) << 20 | (long) (y + 128) << 10 | (z + 512);
	}

	private static int kx(long k) {
		return (int) (k >> 20) - 512;
	}

	private static int ky(long k) {
		return (int) (k >> 10 & 1023) - 128;
	}

	private static int kz(long k) {
		return (int) (k & 1023) - 512;
	}

	/** The star's middle {x, y, z} from the target's middle at its ground, world axes. */
	public static double[] star(NlGeo geo) {
		return new double[] {0, STAR_Y + 0.5, 0};
	}

	/** Whether the star's face looks along x (else along z): the axis nearer the player's way. */
	public static boolean starAlongX(NlGeo geo) {
		return Math.abs(geo.me[0]) > Math.abs(geo.me[2]);
	}

	/** The star's blocks: {@code y} over the crater's floor, as the tree's. A five-pointed one, thick in its middle, gold with a white-hot heart. */
	public static List<Vox> starBlocks(NlGeo geo) {
		boolean ax = starAlongX(geo);
		List<Vox> out = new ArrayList<>();
		int e = (int) Math.ceil(STAR_R), cy = STAR_Y - FLOOR;
		for (int v = -e; v <= e; v++) {
			for (int u = -e; u <= e; u++) {
				double k = inStar(u, v);
				if (k <= 0) {
					continue;
				}
				int t = (int) Math.round(STAR_THICK * Math.min(1, k * 1.25));
				for (int d = -t; d <= t; d++) {
					// (a five-pointed core of light showing on both faces, a golden rim round it)
					String b = k > 0.62 ? "minecraft:sea_lantern" : k > 0.3 ? "minecraft:ochre_froglight" : "minecraft:gold_block";
					out.add(new Vox(ax ? d : u, cy + v, ax ? u : d, b));
				}
			}
		}
		// (its stem down onto the tree's tip)
		for (int y = TOP - FLOOR; y < cy; y++) {
			int yy = y;
			if (out.stream().noneMatch(o -> o.x() == 0 && o.z() == 0 && o.y() == yy)) {
				out.add(new Vox(0, y, 0, "minecraft:gold_block"));
			}
		}
		return out;
	}

	/** How far inside the star (u, v) is: 0 at its edge, 1 in its middle (negative: outside). */
	private static double inStar(double u, double v) {
		double a = Math.atan2(u, v), step = Math.PI / 5;
		double w = Math.abs((((a % (2 * step)) + 3 * step) % (2 * step)) - step), r = Math.hypot(u, v);
		// (the edge from a tip to the inner corner beside it)
		double ri = STAR_R * 0.44, px = r * Math.cos(w), py = r * Math.sin(w), ix = ri * Math.cos(step), iy = ri * Math.sin(step);
		double ex = ix - STAR_R, ey = iy, l = Math.hypot(ex, ey), side = -((px - STAR_R) * ey - py * ex) / l;
		double most = STAR_R * iy / l;
		return (side + 0.35) / most;
	}

	/** The tree and what lies at its foot, from the floor up. */
	static List<Vox> blocks(NlGeo geo) {
		Growth g = new Growth(geo);
		g.steps.forEach(Runnable::run);
		return g.out;
	}

	/** The tree made a step at a time (a stage each): `out` is whole once every one of `steps` has run. */
	static final class Growth {
		final List<Runnable> steps = new ArrayList<>();
		final List<Vox> out = new ArrayList<>();
		private final Map<Long, String> m = new HashMap<>();
		private final List<double[]> tips = new ArrayList<>();
		private final int s, h = TOP - FLOOR;
		private final double w1, w2;

		Growth(NlGeo geo) {
			s = geo.seed;
			w1 = 6.28 * mh(1, s, 0x301);
			w2 = 6.28 * mh(2, s, 0x301);
			steps.add(this::trunk);
			double y = 13;
			for (int tier = 0; y < h - 4; tier++) {
				double at = y;
				int id = tier;
				steps.add(() -> tier(id, at));
				y += 4.6 + 4.6 * (1 - y / h);
			}
			steps.add(this::tip);
			steps.add(() -> joined(m));
			steps.add(() -> lights(m, s, h));
			steps.add(this::baubles);
			steps.add(this::presents);
			steps.add(() -> {
				m.forEach((k, b) -> out.add(new Vox(kx(k), ky(k), kz(k), b)));
				m.clear();
			});
			steps.add(() -> out.sort((p, q) -> p.x != q.x ? p.x - q.x : p.z != q.z ? p.z - q.z : p.y - q.y));
		}

		private void trunk() {
			// ---- the trunk, leaning and coming back, on spread roots ----
			for (int y = -2; y < h; y++) {
				double f = (double) Math.max(y, 0) / h, r = 3.9 * Math.pow(1 - f, 0.8) + 0.5 + 2.2 * Math.exp(-Math.max(y, 0) / 3.0);
				double[] c = lean(f, w1, w2);
				int e = (int) Math.ceil(r) + 1;
				for (int x = -e; x <= e; x++) {
					for (int z = -e; z <= e; z++) {
						double a = Math.atan2(z, x), rr = r * (1 + 0.16 * Math.sin(5 * a + y * 0.17) * (1 - f));
						if (Math.hypot(x - c[0], z - c[1]) <= rr) {
							m.put(key(x, y, z), bark(x, y, z, s));
						}
					}
				}
			}
			for (int i = 0; i < 9; i++) {
				double a = i * 0.698 + 0.4 * mh(i, s, 0x302), l = 8 + 6 * mh(i, s, 0x303), bend = 0.7 * (mh(i, s, 0x304) - 0.5);
				for (double t = 0; t <= 1; t += 0.03) {
					double aa = a + bend * t, d = 2.5 + l * t, y = 3.6 * (1 - t) * (1 - t) - 1.1 * t, r = 1.5 * (1 - t) + 0.45;
					ball(m, Math.cos(aa) * d, y, Math.sin(aa) * d, r, s, -2);
				}
			}
		}

		private void tier(int tier, double y) {
			// (each tier's wider than the one's over it, drooping, their ends lifting)
			double f = y / h, reach = 36 * Math.pow(1 - f, 0.9) + 2.4;
			int n = (int) Math.round(6 + 4 * (1 - f));
			double turn = tier * 2.39996;
			for (int i = 0; i < n; i++) {
				int id = tier * 32 + i;
				double a = turn + 2 * Math.PI * (i + 0.5 * (mh(id, s, 0x311) - 0.5)) / n, l = reach * (0.78 + 0.32 * mh(id, s, 0x312));
				if (mh(id, s, 0x313) < 0.07 && tier > 0) {
					// (one burnt down to a stub)
					l *= 0.35;
				}
				bough(m, tips, a, y + 1.6 * (mh(id, s, 0x314) - 0.5), l, lean(f, w1, w2), id, s);
			}
		}

		private void tip() {
			// (the tip: a spire of needles)
			for (int k = 0; k < 9; k++) {
				double r = 0.4 + (8 - k) * 0.24 + (k % 3 == 0 ? 0.7 : 0);
				int e = 3;
				for (int x = -e; x <= e; x++) {
					for (int z = -e; z <= e; z++) {
						if (Math.hypot(x, z) <= r) {
							m.putIfAbsent(key(x, h - 9 + k, z), needle(x, h - 9 + k, z, s));
						}
					}
				}
			}
			m.put(key(0, h - 1, 0), "minecraft:coal_block");
		}

		private void baubles() {
			// ---- baubles hung under the bough ends ----
			Collections.sort(tips, (p, q) -> Double.compare(mh((int) p[3], s, 0x321), mh((int) q[3], s, 0x321)));
			int hung = 0;
			for (double[] t : tips) {
				if (hung >= 30 || t[1] < 6) {
					continue;
				}
				int bx = (int) Math.round(t[0]), bz = (int) Math.round(t[2]), by = (int) Math.round(t[1]);
				int top = Integer.MIN_VALUE;
				for (int k = by + 3; k >= by - 5; k--) {
					if (m.containsKey(key(bx, k, bz))) {
						top = k;
					}
				}
				if (top == Integer.MIN_VALUE) {
					continue;
				}
				double r = t[1] < 50 ? 1.5 + 0.8 * mh((int) t[3], s, 0x322) : 1.1;
				int cy = top - 2 - (int) Math.floor(r + 0.2), e = (int) Math.ceil(r);
				m.put(key(bx, top - 1, bz), "minecraft:gold_block");
				String skin = "minecraft:" + BALLS[hung % BALLS.length];
				for (int x = -e; x <= e; x++) {
					for (int yy = -e; yy <= e; yy++) {
						for (int z = -e; z <= e; z++) {
							if (Math.sqrt(x * x + yy * yy + z * z) <= r + 0.2) {
								m.putIfAbsent(key(bx + x, cy + yy, bz + z), skin);
							}
						}
					}
				}
				m.putIfAbsent(key(bx, top - 2, bz), skin);
				hung++;
			}
		}

		private void presents() {
			// ---- the presents heaped at its foot ----
			int[][] at = new int[9][];
			for (int i = 0; i < at.length; i++) {
				int size = new int[] {13, 11, 9, 11, 7, 9, 7, 5, 5}[i], hh = Math.max(4, size - (i % 3 == 1 ? 3 : 1));
				for (int tries = 0; tries < 200; tries++) {
					double a = 6.2832 * mh(i * 256 + tries, s, 0x331), d = 9 + size / 2.0 + (12 - size / 2.0) * mh(i * 256 + tries, s, 0x332);
					int px = (int) Math.round(Math.cos(a) * d), pz = (int) Math.round(Math.sin(a) * d);
					boolean clear = Math.hypot(px, pz) + size * 0.5 < LEVEL - 1;
					for (int j = 0; j < i && clear; j++) {
						clear = at[j] == null || Math.max(Math.abs(px - at[j][0]), Math.abs(pz - at[j][1])) > (size + at[j][2]) / 2 + 1;
					}
					if (!clear) {
						continue;
					}
					at[i] = new int[] {px, pz, size};
					for (NlModel.Vox v : NlModel.present(size, hh, (i * 7 + (int) (10 * mh(3, s, 0x333))) % NlModel.wraps()).voxels) {
						m.put(key(px + v.x(), v.y(), pz + v.z()), v.block());
					}
					break;
				}
			}
		}
	}

	private static double[] lean(double f, double w1, double w2) {
		double k = Math.sin(Math.PI * Math.min(1, f)) * 1.7;
		return new double[] {k * Math.sin(f * 7 + w1), k * Math.sin(f * 6 + w2)};
	}

	private static String bark(int x, int y, int z, int s) {
		double n = vnoise(x + y * 0.12, z - y * 0.12, 1.7, s ^ 0x341), k = mh(x * 7_919 + z * 104_729 + y * 31, s, 0x342);
		return n < 0.34 ? "minecraft:coal_block" : n > 0.7 ? "minecraft:dark_oak_wood" : k < 0.5 ? "minecraft:blackstone" : "minecraft:basalt[axis=y]";
	}

	private static String needle(int x, int y, int z, int s) {
		double n = vnoise(x, z + y * 0.8, 2.6, s ^ 0x343), k = mh(x * 7_919 + z * 104_729 + y * 31, s, 0x344);
		return n < 0.28 ? (k < 0.75 ? "minecraft:spruce_leaves[persistent=true]" : "minecraft:black_wool") : k < 0.62 ? "minecraft:black_wool" : k < 0.86 ? "minecraft:coal_block" : "minecraft:gray_wool";
	}

	private static void ball(Map<Long, String> m, double x, double y, double z, double r, int s, int low) {
		for (int i = (int) Math.floor(x - r); i <= Math.ceil(x + r); i++) {
			for (int j = Math.max(low, (int) Math.floor(y - r)); j <= Math.ceil(y + r); j++) {
				for (int k = (int) Math.floor(z - r); k <= Math.ceil(z + r); k++) {
					if ((i - x) * (i - x) + (j - y) * (j - y) + (k - z) * (k - z) <= r * r + 0.2) {
						m.put(key(i, j, k), bark(i, j, k, s));
					}
				}
			}
		}
	}

	/** One bough: a dark limb out from the trunk, sagging, its needles a flat fan either side of it and hanging off its edges. */
	private static void bough(Map<Long, String> m, List<double[]> tips, double a, double y0, double l, double[] c, int id, int s) {
		double bend = 0.35 * (mh(id, s, 0x351) - 0.5), sag = l * (0.40 + 0.18 * mh(id, s, 0x352));
		double px = c[0], pz = c[1];
		int steps = (int) (l * 2.2) + 2;
		for (int i = 0; i <= steps; i++) {
			double t = (double) i / steps, aa = a + bend * t;
			double y = y0 + 0.16 * l * Math.sin(t * 1.9) - sag * Math.pow(t, 1.5) + 0.17 * l * Math.pow(t, 7);
			double x = c[0] + Math.cos(aa) * l * t, z = c[1] + Math.sin(aa) * l * t, nx = -Math.sin(aa), nz = Math.cos(aa);
			double wide = l * 0.24 * Math.pow(Math.sin(Math.PI * Math.min(1, 0.1 + 0.9 * t)), 0.8) * (0.72 + 0.5 * mh(id * 64 + i / 3, s, 0x353));
			if (t < 0.7) {
				ball(m, x, y, z, 0.35 + 0.9 * (1 - t) * Math.min(1, l / 18), s, -2);
			}
			for (double q = -wide; q <= wide; q += 0.5) {
				double f = Math.abs(q) / Math.max(wide, 0.5);
				int bx = (int) Math.round(x + nx * q - Math.cos(aa) * Math.abs(q) * 0.45), bz = (int) Math.round(z + nz * q - Math.sin(aa) * Math.abs(q) * 0.45);
				int by = (int) Math.round(y - 0.22 * Math.abs(q) + 0.4);
				double k = mh(bx * 7_919 + bz * 104_729 + by * 31, s, 0x354);
				if (f > 0.55 && k < 0.16) {
					continue;
				}
				m.putIfAbsent(key(bx, by, bz), needle(bx, by, bz, s));
				// (what hangs off it, longer towards its edges and its end)
				int hang = (int) (k * 1.15 + 2.2 * f * t * mh(bx * 31 + bz * 17, s, 0x355));
				for (int j = 1; j <= hang; j++) {
					m.putIfAbsent(key(bx, by - j, bz), needle(bx, by - j, bz, s));
				}
			}
			px = x;
			pz = z;
			if (i == steps) {
				tips.add(new double[] {x - Math.cos(aa) * 1.2, y, z - Math.sin(aa) * 1.2, id});
			}
		}
	}

	static final int[][] FACES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

	/** Whatever hangs on by nothing but an edge, let go: only what the trunk holds through faces stays. */
	private static void joined(Map<Long, String> m) {
		ArrayDeque<Long> next = new ArrayDeque<>();
		Map<Long, String> kept = new HashMap<>(m.size() * 2);
		long root = key(0, 0, 0);
		next.add(root);
		kept.put(root, m.get(root));
		while (!next.isEmpty()) {
			long k = next.poll();
			for (int[] d : FACES) {
				long o = key(kx(k) + d[0], ky(k) + d[1], kz(k) + d[2]);
				String b = m.get(o);
				if (b != null && kept.putIfAbsent(o, b) == null) {
					next.add(o);
				}
			}
		}
		m.clear();
		m.putAll(kept);
	}

	/** Strings of lights wound down round it, lying on the outermost needles: two of them, each its own way round, every light its own colour. */
	private static void lights(Map<Long, String> m, int s, int h) {
		// the outermost block at every height and bearing
		int per = 96;
		double[][] out = new double[h + 1][per];
		long[][] who = new long[h + 1][per];
		m.forEach((k, b) -> {
			int y = ky(k);
			if (y < 0 || y > h || b.contains("dark_oak") || b.contains("basalt")) {
				return;
			}
			double r = Math.hypot(kx(k), kz(k));
			int a = (int) Math.floor((Math.atan2(kz(k), kx(k)) / (2 * Math.PI) + 1) % 1 * per);
			if (r > out[y][a]) {
				out[y][a] = r;
				who[y][a] = k;
			}
		});
		int n = 0;
		for (int string = 0; string < 2; string++) {
			double a = 6.28 * mh(string, s, 0x361), y = h - 6 - 4 * string, way = string == 0 ? 1 : -1, walked = 0;
			while (y > 7) {
				double f = y / h, r = 33 * Math.pow(1 - f, 0.9) + 2;
				double step = 0.8 / r;
				a += way * step;
				y -= (string == 0 ? 13 : 19) * step / (2 * Math.PI);
				walked += 0.8;
				// (a garland sags between the boughs it hangs on)
				double yy = y + 1.1 * Math.sin(a * 6 + string);
				if (walked < 1.9) {
					continue;
				}
				int ai = (int) Math.floor(((a / (2 * Math.PI)) % 1 + 1) % 1 * per);
				long best = 0;
				double most = 0;
				for (int dy = -3; dy <= 3; dy++) {
					int q = (int) Math.round(yy) + dy;
					if (q < 0 || q > h) {
						continue;
					}
					double v = out[q][ai] - 1.1 * Math.abs(dy);
					if (v > most) {
						most = v;
						best = who[q][ai];
					}
				}
				if (most < r * 0.45) {
					continue;
				}
				String b = m.get(best);
				if (b == null || b.contains("glass") || b.contains("light") || b.contains("lantern")) {
					continue;
				}
				String c = LIGHTS[Math.floorMod(n * 3 + string, LIGHTS.length)];
				if (c.length() <= 5) {
					// (coloured glass, a lamp behind it where there is a needle behind it)
					m.put(best, "minecraft:" + c + "_stained_glass");
					int bx = kx(best), bz = kz(best);
					long in = Math.abs(bx) > Math.abs(bz) ? key(bx - Integer.signum(bx), ky(best), bz) : key(bx, ky(best), bz - Integer.signum(bz));
					m.put(in, "minecraft:shroomlight");
				} else {
					m.put(best, "minecraft:" + c);
				}
				n++;
				walked = 0;
			}
		}
	}
}
