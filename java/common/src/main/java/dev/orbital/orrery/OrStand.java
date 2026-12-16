package dev.orbital.orrery;

import dev.orbital.util.RustMath;
import dev.orbital.world.Columns;
import java.util.List;

/**
 * <b>The land that stays, as the islands find it (and as they leave it)</b>: orrery.rs's {@code Stand} ("what the islands strike", job A3a).
 * A grid of the standing land read round the disc every {@link #LAT} blocks ({@link #asks}, the read's answer taken in with {@link #take},
 * the gaps along the disc's edge given their neighbours' with {@link #fill}), the pit's floor under the disc ({@link #setPit}), the columns
 * the islands have ploughed ({@link #cut}), and the highest of anything over each square of 16 ({@link #high}), so an island far over
 * the land is passed over at a glance ({@link #highest}).
 *
 * <p>All flat arrays, as in the Rust: a column of the land is a <b>spot</b>, which this class holds packed in a {@code long} (so nothing is
 * allocated asking for one: the walk asks for tens of thousands a stage). {@link Spot} has the packing and the readers; {@link #spot},
 * {@link #near} return one, or {@link Spot#NONE} (the Rust's {@code None}). Heights are the Rust's i16 and are from the strike's origin.
 * What the Rust iterates here: nothing ({@code cut} is only asked and set), so no order matters.
 *
 * <p><b>Owner: package A (A3).</b>
 */
final class OrStand {
	/** A column is read every this many blocks, this deep under its top. */
	static final int LAT = 3, STAND_BELOW = 24;
	/** Half the width of the grid of the pit's floor. */
	static final int PIT_HALF = 96;
	/** The Rust's {@code NOWHERE} (i16::MIN): a column with no ground read, or no floor. */
	static final short NOWHERE = Short.MIN_VALUE;
	/** What stands on the ground: nothing, a tree (and its wood), water ({@code BARE}, {@code TREE}, {@code WATER}). */
	static final int BARE = 0, TREE = 1, WATER = 2;

	/**
	 * A column of the standing land (heights from the origin): the first air over its ground, and over what stands on it, packed into a long:
	 * ground bits 0-15, top 16-31 (both i16), what the ground is ({@code OrDebris.SOIL}...) 32-39, what stands on it 40-47, which wood 48-55,
	 * whether it is the pit's floor bit 56.
	 */
	static final class Spot {
		private Spot() {}

		/** No spot: the Rust's {@code None} (ground {@link #NOWHERE}; no real spot has none). */
		static final long NONE = pack(NOWHERE, NOWHERE, 0, BARE, 0, false);

		static long pack(int ground, int top, int mat, int over, int wood, boolean pit) {
			return (ground & 0xFFFFL) | (top & 0xFFFFL) << 16 | (mat & 0xFFL) << 32 | (over & 0xFFL) << 40 | (wood & 0xFFL) << 48 | (pit ? 1L << 56 : 0L);
		}

		static boolean has(long s) {
			return (short) s != NOWHERE;
		}

		/** The first air over the ground. */
		static short ground(long s) {
			return (short) s;
		}

		/** The first air over what stands on the ground. */
		static short top(long s) {
			return (short) (s >>> 16);
		}

		/** What the ground is ({@code OrDebris.SOIL}...). */
		static int mat(long s) {
			return (int) (s >>> 32) & 0xFF;
		}

		/** What stands on it: {@link #BARE}, {@link #TREE}, {@link #WATER}. */
		static int over(long s) {
			return (int) (s >>> 40) & 0xFF;
		}

		/** Which wood a tree is of (0 oak and the rest, 1 spruce, 2 birch). */
		static int wood(long s) {
			return (int) (s >>> 48) & 0xFF;
		}

		/** Whether it is the pit's floor. */
		static boolean pit(long s) {
			return (s >>> 56 & 1L) != 0L;
		}

		/** {@code s} with ground and top lowered to {@code to} at most (what a ploughed column is), the tree gone if nothing is left over the ground. */
		static long cutTo(long s, int to) {
			int g = Math.min(ground(s), to), t = Math.min(top(s), to);
			return pack(g, t, mat(s), t <= g ? BARE : over(s), wood(s), pit(s));
		}
	}

	/** The columns ploughed: (x, z) to the height each is cleared down to. An open-addressing table of flat arrays (the Rust's {@code FxMap}); never iterated. */
	static final class Cut {
		/** What {@link #get} says for a column not ploughed. */
		static final int ABSENT = Integer.MIN_VALUE;
		private static final long EMPTY = Long.MIN_VALUE;
		private long[] keys = new long[256];
		private short[] vals = new short[256];
		private int size;

		Cut() {
			java.util.Arrays.fill(keys, EMPTY);
		}

		private static int slot(long key, int mask) {
			long h = key * 0x9E3779B97F4A7C15L;
			return (int) (h >>> 32) & mask;
		}

		/** Where column (x, z) was ploughed down to, or {@link #ABSENT}. */
		int get(int x, int z) {
			long key = RustMath.key(x, z);
			int mask = keys.length - 1;
			for (int i = slot(key, mask);; i = (i + 1) & mask) {
				long k = keys[i];
				if (k == key) {
					return vals[i];
				}
				if (k == EMPTY) {
					return ABSENT;
				}
			}
		}

		/** Column (x, z) ploughed down to {@code to} (an i16's value). */
		void put(int x, int z, int to) {
			if (2 * (size + 1) > keys.length) {
				grow();
			}
			long key = RustMath.key(x, z);
			int mask = keys.length - 1;
			for (int i = slot(key, mask);; i = (i + 1) & mask) {
				if (keys[i] == key) {
					vals[i] = (short) to;
					return;
				}
				if (keys[i] == EMPTY) {
					keys[i] = key;
					vals[i] = (short) to;
					size++;
					return;
				}
			}
		}

		int size() {
			return size;
		}

		private void grow() {
			long[] ok = keys;
			short[] ov = vals;
			keys = new long[ok.length * 2];
			vals = new short[ok.length * 2];
			java.util.Arrays.fill(keys, EMPTY);
			size = 0;
			for (int i = 0; i < ok.length; i++) {
				if (ok[i] != EMPTY) {
					put((int) (ok[i] >> 32), (int) ok[i], ov[i]);
				}
			}
		}
	}

	/** Half the width of the read, the grid's width in columns, and the squares of 16 a side of {@link #high}. */
	final int half, n, wide;
	/** The land read, a spot a column of the grid (row {@code b}, column {@code a} at {@code b * n + a}); {@link Spot#NONE} where none was read. */
	final long[] lat;
	/** The floor under the disc: the first air over it, {@link #NOWHERE} for a column that is no island's. */
	final short[] pit;
	/** The columns ploughed. */
	final Cut cut = new Cut();
	/** The highest of anything over each square of 16, for passing over what is far under. */
	final short[] high;

	OrStand(int half) {
		this.half = half;
		this.n = 2 * half / LAT + 1;
		this.wide = 2 * half / 16 + 1;
		this.lat = new long[n * n];
		java.util.Arrays.fill(lat, Spot.NONE);
		this.pit = new short[(2 * PIT_HALF + 1) * (2 * PIT_HALF + 1)];
		java.util.Arrays.fill(pit, NOWHERE);
		this.high = new short[wide * wide];
		java.util.Arrays.fill(high, NOWHERE);
	}

	/** The columns to read: every LATth of the ring round the disc, from the origin, row by row: x0, z0, x1, z1, .... */
	int[] asks(OrGeo g) {
		int[] out = new int[2 * n * n];
		int at = 0;
		for (int b = 0; b < n; b++) {
			for (int a = 0; a < n; a++) {
				int x = a * LAT - half, z = b * LAT - half;
				int r2 = x * x + z * z;
				if (r2 < 72 * 72 || r2 > half * half || (r2 < 96 * 96 && g.cell((float) x, (float) z) != null)) {
					continue;
				}
				out[at++] = x;
				out[at++] = z;
			}
		}
		return java.util.Arrays.copyOf(out, at);
	}

	/** The points not read along the disc's edge given their neighbours', so no rind of the pit's lip is passed over. */
	void fill() {
		for (int pass = 0; pass < 2; pass++) {
			long[] was = lat.clone();
			for (int b = 0; b < n; b++) {
				for (int a = 0; a < n; a++) {
					int x = a * LAT - half, z = b * LAT - half;
					if (Spot.has(was[b * n + a]) || x * x + z * z > 100 * 100) {
						continue;
					}
					// (from the one further out first)
					int sx = Integer.signum(x), sz = Integer.signum(z);
					for (int k = 0; k < 3; k++) {
						int da = k == 1 ? 0 : sx, db = k == 0 ? 0 : sz;
						int a2 = a + da, b2 = b + db;
						if (a2 >= 0 && b2 >= 0 && a2 < n && b2 < n && Spot.has(was[b2 * n + a2])) {
							lat[b * n + a] = was[b2 * n + a2];
							break;
						}
					}
				}
			}
		}
	}

	/** Something of height {@code top} stands over (x, z): the highest of its square of 16 is at least that. */
	void raise(int x, int z, int top) {
		int a = (x + half) / 16, b = (z + half) / 16;
		if (a >= 0 && b >= 0 && a < wide && b < wide) {
			int i = b * wide + a;
			high[i] = (short) Math.max(high[i], top);
		}
	}

	/** The pit's floor under the disc, from the columns cut. */
	void setPit(List<OrLand.Col> cuts) {
		for (OrLand.Col c : cuts) {
			int x = c.x, z = c.z;
			if (Math.abs(x) <= PIT_HALF && Math.abs(z) <= PIT_HALF) {
				short floor = (short) c.floor();
				pit[(z + PIT_HALF) * (2 * PIT_HALF + 1) + x + PIT_HALF] = floor;
				raise(x, z, floor);
			}
		}
	}

	/**
	 * Column (x, z) of the read taken in: column {@code k} of {@code a} (whose top is {@code top}, from the world's y 0), its blocks from
	 * {@code top - per} up; {@code kinds} what each palette entry is ({@code OrDebris.kindOf}: its kind in the low 8 bits, what it is of over
	 * them; an entry past its end is air).
	 */
	void take(OrGeo g, int x, int z, int top, Columns.Answer a, int k, int[] kinds) {
		top -= g.origin[1];
		int per = a.per();
		int first = top - per;
		int ground = Integer.MIN_VALUE, mat = OrDebris.SOIL, over = BARE, wood = 0;
		boolean found = false;
		int real = first;
		for (int j = per - 1; j >= 0; j--) {
			int pal = a.block(k, j) & 0xFFFF;
			int kw = pal < kinds.length ? kinds[pal] : OrDebris.K_AIR;
			int kind = kw & 0xFF, what = kw >>> 8;
			if (kind == OrDebris.K_GROUND) {
				ground = first + j + 1;
				found = true;
				mat = what;
				break;
			} else if (kind == OrDebris.K_LEAF || kind == OrDebris.K_LOG) {
				over = TREE;
				wood = what;
				real = Math.max(real, first + j + 1);
			} else if (kind == OrDebris.K_WATER) {
				over = over == TREE ? TREE : WATER;
				real = Math.max(real, first + j + 1);
			}
		}
		// (a crown too deep to see under: the ground a good way down it)
		if (!found) {
			ground = first;
		}
		long s = Spot.pack(Math.max(-400, Math.min(400, ground)), Math.max(-400, Math.min(400, Math.max(real, ground))), mat, over, wood, false);
		int aa = (x + half) / LAT, bb = (z + half) / LAT;
		if (aa >= 0 && bb >= 0 && aa < n && bb < n) {
			lat[bb * n + aa] = s;
			raise(x, z, Spot.top(s));
		}
	}

	/** The nearest of the read to (x, z), or {@link Spot#NONE}. */
	long near(int x, int z) {
		int a = Math.floorDiv(x + half + 1, LAT), b = Math.floorDiv(z + half + 1, LAT);
		if (a < 0 || b < 0 || a >= n || b >= n) {
			return Spot.NONE;
		}
		long s = lat[b * n + a];
		return Spot.has(s) ? s : Spot.NONE;
	}

	/** Column (x, z) as it stands now (the pit's floor where it is the pit's; ploughed down where it has been), or {@link Spot#NONE}. */
	long spot(int x, int z) {
		int floor = Math.abs(x) <= PIT_HALF && Math.abs(z) <= PIT_HALF ? pit[(z + PIT_HALF) * (2 * PIT_HALF + 1) + x + PIT_HALF] : NOWHERE;
		long s;
		if (floor != NOWHERE) {
			s = Spot.pack(floor, floor, OrDebris.ROCK, BARE, 0, true);
		} else {
			s = near(x, z);
			if (!Spot.has(s)) {
				return Spot.NONE;
			}
		}
		int to = cut.get(x, z);
		return to == Cut.ABSENT ? s : Spot.cutTo(s, to);
	}

	/**
	 * The most that may stand in column (x, z) (an i16's value): the highest of the read round it, with room to spare, or where it was last
	 * cleared to (and what was heaped there since).
	 */
	int reachUp(int x, int z) {
		int to = cut.get(x, z);
		if (to != Cut.ABSENT) {
			return (short) (to + 9);
		}
		int top = NOWHERE;
		for (int dz = -LAT; dz <= LAT; dz += LAT) {
			for (int dx = -LAT; dx <= LAT; dx += LAT) {
				long s = near(x + dx, z + dz);
				if (Spot.has(s)) {
					top = Math.max(top, Spot.top(s));
				}
			}
		}
		// (saturating, as the Rust's i16 add)
		return Math.min(top + 9, Short.MAX_VALUE);
	}

	private int square(float v) {
		return Math.max(0, Math.min(wide - 1, ((int) v + half) / 16));
	}

	/** The highest of anything within {@code r} of (x, z). */
	float highest(float x, float z, float r) {
		int top = NOWHERE;
		int b1 = square(z + r), a1 = square(x + r);
		for (int b = square(z - r); b <= b1; b++) {
			for (int a = square(x - r); a <= a1; a++) {
				top = Math.max(top, high[b * wide + a]);
			}
		}
		return (float) top;
	}
}
