package dev.orbital.naughtylist;

import static dev.orbital.util.RustMath.mh;

/**
 * The frost the last present's burst leaves on the picture: big square pixels, as the game's own frost in powder snow, but grown
 * for each strike. Ferns of ice start at the picture's edges, the longest out of its corners, each putting out side branches as it
 * goes and stopping where it meets another; past them single snowflakes. Each cell is a byte: when it freezes (the top six bits, 0
 * to 63 of the way) and how white it is (the low two: 0 clear, 1 thin, 2 ice, 3 white).
 */
public final class NlFrost {
	/** Cells across and up a picture 16 by 9; the pass takes each half from its own side, so they stay square on any other. */
	public static final int W = 256, H = 144;
	/** Four cells a word, the lowest byte first. */
	public static final int WORDS = W * H / 4;

	private static final int[][] WAY = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};
	/** Snowflakes, a row a string: the brighter the higher. */
	private static final String[][] FLAKES = {
			{"2...2...2", ".2..3..2.", "..2.2.2..", "...232...", "232323232", "...232...", "..2.2.2..", ".2..3..2.", "2...2...2"},
			{"..2.2..", ".2.3.2.", "2.232.2", ".33.33.", "2.232.2", ".2.3.2.", "..2.2.."},
			{"2.3.2", ".232.", "33.33", ".232.", "2.3.2"},
			{".2.", "2.2", ".2."}};

	private final int[] cells = new int[W * H];
	private final int seed;
	private int n;

	private NlFrost(int seed) {
		this.seed = seed;
	}

	public static int[] words(int seed) {
		int[] c = new NlFrost(seed).grown(), w = new int[WORDS];
		for (int i = 0; i < c.length; i++) {
			w[i >> 2] |= c[i] << 8 * (i & 3);
		}
		return w;
	}

	private double next() {
		return mh(n++, seed, 0x9f1);
	}

	private boolean clear(int x, int y) {
		return x < 0 || y < 0 || x >= W || y >= H || (cells[y * W + x] & 3) == 0;
	}

	private void set(int x, int y, double t, int shade) {
		if (x >= 0 && y >= 0 && x < W && y < H && shade > (cells[y * W + x] & 3)) {
			boolean was = (cells[y * W + x] & 3) != 0;
			int at = (int) Math.max(0, Math.min(63, t * 63));
			cells[y * W + x] = (was ? Math.min(at, cells[y * W + x] >> 2) : at) << 2 | shade;
		}
	}

	private int[] grown() {
		// (the corners' great ferns first, then the edges' between them, shorter the further from a corner)
		for (int c = 0; c < 4; c++) {
			int x = (c & 1) == 0 ? 0 : W - 1, y = c < 2 ? 0 : H - 1, sx = x == 0 ? 1 : -1, sy = y == 0 ? 1 : -1;
			fern(x, y, way(sx, sy), 30 + (int) (12 * next()), 0.02, 0);
			fern(x + sx * (18 + (int) (5 * next())), y, way(sx, sy), 20 + (int) (9 * next()), 0.05, 0);
			fern(x, y + sy * (18 + (int) (5 * next())), way(sx, sy), 18 + (int) (8 * next()), 0.05, 0);
		}
		for (int side = 0; side < 4; side++) {
			boolean flat = side < 2;
			int len = flat ? W : H;
			for (double at = 5 + 5 * next(); at < len - 4; at += 7 + 6 * next()) {
				double off = Math.min(at, len - at) / (0.5 * H), near = Math.pow(1 - Math.min(1, off / 1.25), 1.2);
				int l = (int) ((7 + 26 * near) * (0.65 + 0.6 * next()));
				int x = flat ? (int) at : side == 2 ? 0 : W - 1, y = flat ? side == 0 ? 0 : H - 1 : (int) at;
				int in = flat ? side == 0 ? 2 : 6 : side == 2 ? 0 : 4;
				// (most straight in, some leaning)
				double k = next();
				fern(x, y, k < 0.6 ? in : k < 0.8 ? in + 1 & 7 : in + 7 & 7, l, 0.10 + 0.22 * next() + 0.16 * (1 - near), 0);
			}
		}
		thin();
		flakes();
		return cells;
	}

	private static int way(int sx, int sy) {
		for (int i = 0; i < 8; i++) {
			if (WAY[i][0] == sx && WAY[i][1] == sy) {
				return i;
			}
		}
		return 0;
	}

	/** One fern: its stem, and side branches off both sides of it, longest near its foot, each a small fern of its own. */
	private void fern(int x, int y, int way, int len, double t, int depth) {
		int dx = WAY[way][0], dy = WAY[way][1], gap = depth == 0 ? 4 : 3, first = depth == 0 ? 2 : 3;
		double step = (depth == 0 ? 0.0125 : 0.02) * (dx != 0 && dy != 0 ? 1.3 : 1);
		int turn = next() < 0.5 ? 1 : 7;
		for (int i = 0; i < len; i++, x += dx, y += dy, t += step) {
			// (it stops short of another's ice)
			if (i > 1 && (!clear(x, y) || !clear(x + dx, y + dy))) {
				return;
			}
			boolean tip = i > len - 3;
			set(x, y, t, depth == 0 ? tip ? 2 : 3 : depth == 1 && i < len / 2 ? 3 : 2);
			if (depth == 0 && i < len / 3) {
				set(x + (dy != 0 ? 1 : 0), y + (dy == 0 ? 1 : 0), t + 0.03, 2);
			}
			if (depth < 2 && i >= first && (i - first) % gap == 0 && len - i > 2) {
				double full = depth == 0 ? 0.62 : 0.5;
				for (int s = 0; s < 2; s++) {
					int l = (int) ((len - i) * full * (0.7 + 0.5 * next()));
					int w = way + (s == 0 ? turn : 8 - turn) & 7;
					if (l >= 1) {
						fern(x + WAY[w][0], y + WAY[w][1], w, Math.min(l, depth == 0 ? 15 : 5), t + 0.03 + 0.05 * next(), depth + 1);
					}
				}
			}
		}
	}

	/** Thin ice in the corners of the ferns, where three of a clear cell's neighbours are ice. */
	private void thin() {
		int[] was = cells.clone();
		for (int y = 0; y < H; y++) {
			for (int x = 0; x < W; x++) {
				if ((was[y * W + x] & 3) != 0) {
					continue;
				}
				int many = 0, last = 0;
				for (int[] w : WAY) {
					int u = x + w[0], v = y + w[1];
					if (u >= 0 && v >= 0 && u < W && v < H && (was[v * W + u] & 3) > 1) {
						many++;
						last = Math.max(last, was[v * W + u] >> 2);
					}
				}
				if (many >= 3 && next() < 0.3 + 0.14 * many) {
					set(x, y, last / 63.0 + 0.06, 1);
				}
			}
		}
	}

	/** Snowflakes in the clear just past the ferns, and specks past them. */
	private void flakes() {
		int left = 26;
		for (int i = 0; i < 1500 && left > 0; i++) {
			int x = (int) (next() * W), y = (int) (next() * H);
			double in = Math.min(Math.min(x, W - x), Math.min(y, H - y)), corner = Math.hypot(Math.max(0, 1 - Math.min(x, W - x) / 72.0), Math.max(0, 1 - Math.min(y, H - y) / 52.0));
			if (corner < 0.72 + 0.25 * next()) {
				continue;
			}
			String[] f = FLAKES[(int) (next() * next() * 4) == 0 && left > 18 ? 0 : 1 + (int) (next() * 3)];
			int r = f.length / 2, pad = r + 1;
			boolean free = in > 1;
			for (int v = -pad; free && v <= pad; v++) {
				for (int u = -pad; free && u <= pad; u++) {
					free = clear(x + u, y + v);
				}
			}
			if (!free) {
				continue;
			}
			double t = 0.45 + 0.4 * next();
			for (int v = 0; v < f.length; v++) {
				for (int u = 0; u < f.length; u++) {
					char c = f[v].charAt(u);
					if (c != '.') {
						set(x + u - r, y + v - r, t + 0.03 * Math.hypot(u - r, v - r), c - '0');
					}
				}
			}
			left--;
		}
		for (int i = 0; i < 150; i++) {
			int x = (int) (next() * W), y = (int) (next() * H);
			double corner = Math.hypot(Math.max(0, 1 - Math.min(x, W - x) / 80.0), Math.max(0, 1 - Math.min(y, H - y) / 58.0));
			if (corner > 0.6 + 0.4 * next() && clear(x - 1, y) && clear(x + 1, y) && clear(x, y - 1) && clear(x, y + 1)) {
				set(x, y, 0.4 + 0.5 * next(), 2);
			}
		}
	}
}
