package dev.orbital.farland;

import java.io.ByteArrayOutputStream;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * The far land's field: its layout, shared by the server that makes it (FarLandServer) and the client that draws it
 * (client/farland). Plain Java, no game classes (FarFieldTest).
 *
 * <p>Four nested square levels round a middle on a 64-block grid, each 192 by 192 cells: level k's cells are `4 << k` blocks wide
 * (4, 8, 16, 32), so it reaches `96 * (4 << k)` blocks each way (384, 768, 1,536, 3,072). A cell's sample is taken at its middle.
 * Level 0 is sent whole; each coarser level only outside the finer one's square (its 96 by 96 middle cells are the finer level's
 * 2 by 2 cells, which the client averages into it): 36,864 + 3 x 27,648 = 119,808 samples. (Before 2026-12-13, 128 by 128: 4-block
 * cells only to 256 blocks, all of it inside a render distance of 16, so the far land began with 8-block cells; now a cell is about a
 * 96th of its distance wide everywhere, and the field reaches half as far again.) A sample is 6 bytes: its top's height
 * (a short, world y; {@link #NONE} for "not made": inside the render distance of the viewer it was made for, which the client never
 * draws), its colour (three bytes, not lit) and its flags ({@link #WATER}, {@link #SNOW}, {@link #TREES}, {@link #REAL}). The bytes go
 * over the wire deflated.
 */
public final class FarField {
	private FarField() {}

	public static final int LEVELS = 4, N = 192, CELL0 = 4, GRID = 64;
	/** A level's cells a side inside the finer level's square: N / 2, the middle (N / 4 .. 3N / 4). */
	public static final int INNER_LO = N / 4, INNER_HI = 3 * N / 4;
	public static final int BYTES = 6;
	public static final short NONE = Short.MIN_VALUE;
	public static final int WATER = 1, SNOW = 2, TREES = 4, REAL = 8;

	/** A loaded chunk's cell is read as READ_GRID by READ_GRID columns (FarLandServer.real); the READ_RANK-th highest stands for it. */
	public static final int READ_GRID = 4, READ_RANK = 3;

	/**
	 * Of `n` heights read for a cell (ascending), the index of the one that stands for it: the {@link #READ_RANK}-th highest when at least
	 * half the grid was read (what covers a fifth of the cell keeps its height: a statue, a build, a wood's crowns, a peak; a thinner wall or
	 * spire does not), else the median (the lower middle).
	 */
	public static int standsFor(int n) {
		return n >= READ_GRID * READ_GRID / 2 ? n - READ_RANK : (n - 1) / 2;
	}

	/** Level k's cell, blocks. */
	public static int cell(int k) {
		return CELL0 << k;
	}

	/** How far level k reaches from the middle, blocks. */
	public static int half(int k) {
		return N / 2 * cell(k);
	}

	/** The field's reach, blocks. */
	public static int reach() {
		return half(LEVELS - 1);
	}

	/** Whether level k's cell (i, j) is sent: all of level 0, and a coarser level's outside the finer's square. */
	public static boolean sent(int k, int i, int j) {
		return k == 0 || i < INNER_LO || i >= INNER_HI || j < INNER_LO || j >= INNER_HI;
	}

	/** How many samples a field has (119,808). */
	public static int samples() {
		int n = 0;
		for (int k = 0; k < LEVELS; k++) {
			n += k == 0 ? N * N : N * N - (N / 2) * (N / 2);
		}
		return n;
	}

	/** World x (or z) of the middle of level k's cell i, from the field's middle `c`. */
	public static double centre(int c, int k, int i) {
		return c + (i - N / 2 + 0.5) * cell(k);
	}

	/** The middle the field is made round for a viewer at (x, z): on the 64-block grid, so every level's cells line up with the blocks. */
	public static int middle(double v) {
		return (int) Math.floor(v / GRID) * GRID;
	}

	/**
	 * For each sample of a field round (`newX`, `newZ`): the index of the very same place (the same level's same cell) in a field round
	 * (`oldX`, `oldZ`), or -1 where the old field has none (past its reach, or not sent: a coarser level's middle). The middles are on the
	 * 64-block grid, which every cell width divides, so a cell's world place is the same whichever field it is in: a sample made for one
	 * is the other's, which the server reuses to make a moved field cheaply and the client morphs between (FarLand: a field that follows
	 * the player). Both middles must be on the grid ({@link #middle}).
	 */
	public static int[] map(int oldX, int oldZ, int newX, int newZ) {
		return map(oldX, oldZ, newX, newZ, 0, samples());
	}

	/** {@link #map} for the samples `from` to `to` (exclusive) only: the array has `to - from` entries, the first for sample `from`. */
	public static int[] map(int oldX, int oldZ, int newX, int newZ, int from, int to) {
		int[][] idx = index();
		int[] flat = flatOrder();
		int[] out = new int[to - from];
		if ((newX - oldX) % GRID != 0 || (newZ - oldZ) % GRID != 0) {
			java.util.Arrays.fill(out, -1);
			return out;
		}
		// (how many cells each level's grid has moved: a whole number, every cell width dividing the 64-block grid)
		int[] di = new int[LEVELS], dj = new int[LEVELS];
		for (int k = 0; k < LEVELS; k++) {
			di[k] = (newX - oldX) / cell(k);
			dj[k] = (newZ - oldZ) / cell(k);
		}
		for (int n = from; n < to; n++) {
			int k = flat[n * 3], oi = flat[n * 3 + 1] + di[k], oj = flat[n * 3 + 2] + dj[k];
			out[n - from] = oi < 0 || oj < 0 || oi >= N || oj >= N ? -1 : idx[k][oj * N + oi];
		}
		return out;
	}

	/**
	 * `base` (a field round (`newX`, `newZ`)) with the samples of `old` (a field round (`oldX`, `oldZ`)) laid over it wherever both have
	 * land at the same place: the old land on the new field's cells, which the client morphs from when a field that follows the player
	 * comes (what is only in one of them is the new field's, as it is, and so does not morph). A new array; both fields are left as they were.
	 * The middles must be on the 64-block grid ({@link #middle}), else `base` is returned as a copy.
	 */
	public static byte[] carry(byte[] old, int oldX, int oldZ, byte[] base, int newX, int newZ) {
		byte[] out = base.clone();
		if ((newX - oldX) % GRID != 0 || (newZ - oldZ) % GRID != 0) {
			return out;
		}
		int[] from = map(oldX, oldZ, newX, newZ);
		for (int n = 0; n < from.length; n++) {
			int o = from[n];
			if (o >= 0 && height(base, n) != NONE && height(old, o) != NONE) {
				int a = n * BYTES, b = o * BYTES;
				out[a] = old[b];
				out[a + 1] = old[b + 1];
				out[a + 2] = old[b + 2];
				out[a + 3] = old[b + 3];
				out[a + 4] = old[b + 4];
				out[a + 5] = old[b + 5];
			}
		}
		return out;
	}

	private static int[] FLAT;

	/** The order as one array, {k, i, j} a sample (what the loops over all of it read, with no table of tables to follow). */
	private static synchronized int[] flatOrder() {
		if (FLAT == null) {
			int[][] o = order();
			int[] f = new int[o.length * 3];
			for (int n = 0; n < o.length; n++) {
				f[n * 3] = o[n][0];
				f[n * 3 + 1] = o[n][1];
				f[n * 3 + 2] = o[n][2];
			}
			FLAT = f;
		}
		return FLAT;
	}

	private static int[][] INDEX;

	/** index()[k][j * N + i]: the order's index of level k's cell (i, j), or -1 where it is not sent. */
	private static synchronized int[][] index() {
		if (INDEX == null) {
			int[][] idx = new int[LEVELS][N * N];
			for (int[] row : idx) {
				java.util.Arrays.fill(row, -1);
			}
			int[][] o = order();
			for (int n = 0; n < o.length; n++) {
				idx[o[n][0]][o[n][2] * N + o[n][1]] = n;
			}
			INDEX = idx;
		}
		return INDEX;
	}

	/** The samples, in the order they are sent: level, then row j, then column i; each {k, i, j}. */
	public static synchronized int[][] order() {
		if (ORDER == null) {
			int[][] o = new int[samples()][];
			int n = 0;
			for (int k = 0; k < LEVELS; k++) {
				for (int j = 0; j < N; j++) {
					for (int i = 0; i < N; i++) {
						if (sent(k, i, j)) {
							o[n++] = new int[] {k, i, j};
						}
					}
				}
			}
			ORDER = o;
		}
		return ORDER;
	}

	/** The order, made once (one table for everyone: nobody changes it). */
	private static int[][] ORDER;

	/** Puts sample n: its height, colour (0xRRGGBB) and flags. */
	public static void put(byte[] raw, int n, int height, int rgb, int flags) {
		int o = n * BYTES;
		short h = (short) Math.max(-32767, Math.min(32767, height));
		raw[o] = (byte) (h >> 8);
		raw[o + 1] = (byte) h;
		raw[o + 2] = (byte) (rgb >> 16);
		raw[o + 3] = (byte) (rgb >> 8);
		raw[o + 4] = (byte) rgb;
		raw[o + 5] = (byte) flags;
	}

	public static void none(byte[] raw, int n) {
		int o = n * BYTES;
		raw[o] = (byte) (NONE >> 8);
		raw[o + 1] = (byte) NONE;
		raw[o + 2] = raw[o + 3] = raw[o + 4] = raw[o + 5] = 0;
	}

	public static short height(byte[] raw, int n) {
		int o = n * BYTES;
		return (short) ((raw[o] << 8) | (raw[o + 1] & 0xFF));
	}

	public static int rgb(byte[] raw, int n) {
		int o = n * BYTES;
		return (raw[o + 2] & 0xFF) << 16 | (raw[o + 3] & 0xFF) << 8 | (raw[o + 4] & 0xFF);
	}

	public static int flags(byte[] raw, int n) {
		return raw[n * BYTES + 5] & 0xFF;
	}

	public static byte[] deflate(byte[] raw) {
		Deflater d = new Deflater(6);
		try {
			d.setInput(raw);
			d.finish();
			ByteArrayOutputStream out = new ByteArrayOutputStream(raw.length / 3);
			byte[] buf = new byte[65536];
			while (!d.finished()) {
				out.write(buf, 0, d.deflate(buf));
			}
			return out.toByteArray();
		} finally {
			d.end();
		}
	}

	/** The raw samples back from the wire's bytes; null if they are not a whole field. */
	public static byte[] inflate(byte[] packed) {
		Inflater f = new Inflater();
		try {
			f.setInput(packed);
			byte[] raw = new byte[samples() * BYTES];
			int n = 0;
			while (n < raw.length && !f.finished()) {
				int got = f.inflate(raw, n, raw.length - n);
				if (got == 0 && (f.needsInput() || f.needsDictionary())) {
					break;
				}
				n += got;
			}
			return n == raw.length ? raw : null;
		} catch (DataFormatException e) {
			return null;
		} finally {
			f.end();
		}
	}
}
