package dev.orbital.orrery;

import java.util.Arrays;

/**
 * <b>The columns to plough out this step</b>: orrery.rs's {@code Sim.plough}, a {@code BTreeMap<(i32, i32), Plough>} (the Rust's {@code Plough} is
 * {@code {to, top, spot}}: down to {@code to} from {@code top}, the column as it stood when first struck). The Rust walks it in <b>tuple order</b>,
 * x first and then z, both signed, when {@code flush} makes the runs, so the order of the runs it emits depends on it. Here: an
 * open-addressing table of flat arrays (nothing allocated for a column), and the keys in the order they came in, sorted at {@link #sort}.
 *
 * <p>The key packs x in the high 32 bits (signed) and z in the low 32 <b>biased by 2^31</b> (so unsigned there, in step with z's signed order):
 * sorted as signed longs the keys run in tuple order. A key packed the plain way ({@code RustMath.key}) would put every negative z after the
 * positive ones within an x.
 *
 * <p><b>Owner: package A (A3).</b>
 */
final class OrPlough {
	private static final long EMPTY = Long.MIN_VALUE;
	private long[] keys = new long[1024];
	private short[] to = new short[1024], top = new short[1024];
	private long[] spot = new long[1024];
	/** The keys in the order they came in; sorted by {@link #sort}. */
	private long[] order = new long[1024];
	private int size;

	OrPlough() {
		Arrays.fill(keys, EMPTY);
	}

	/** The key of column (x, z): sorts in tuple order. */
	static long key(int x, int z) {
		return ((long) x << 32) | ((z ^ Integer.MIN_VALUE) & 0xFFFFFFFFL);
	}

	static int keyX(long key) {
		return (int) (key >> 32);
	}

	static int keyZ(long key) {
		return (int) key ^ Integer.MIN_VALUE;
	}

	private static int slot(long key, int mask) {
		return (int) ((key * 0x9E3779B97F4A7C15L) >>> 40) & mask;
	}

	boolean isEmpty() {
		return size == 0;
	}

	int size() {
		return size;
	}

	/**
	 * The entry for column (x, z), made with ({@code to}, {@code top}, {@code spot}) if there is none ({@code entry().or_insert(Plough {..})}):
	 * its slot, which {@link #to}, {@link #top} and {@link #spot} read.
	 */
	int entry(int x, int z, int toNew, int topNew, long spotNew) {
		if (2 * (size + 1) > keys.length) {
			grow();
		}
		long key = key(x, z);
		int mask = keys.length - 1;
		for (int i = slot(key, mask);; i = (i + 1) & mask) {
			if (keys[i] == key) {
				return i;
			}
			if (keys[i] == EMPTY) {
				keys[i] = key;
				to[i] = (short) toNew;
				top[i] = (short) topNew;
				spot[i] = spotNew;
				if (size == order.length) {
					order = Arrays.copyOf(order, size * 2);
				}
				order[size++] = key;
				return i;
			}
		}
	}

	int find(long key) {
		int mask = keys.length - 1;
		for (int i = slot(key, mask);; i = (i + 1) & mask) {
			if (keys[i] == key) {
				return i;
			}
			if (keys[i] == EMPTY) {
				return -1;
			}
		}
	}

	short to(int slot) {
		return to[slot];
	}

	void setTo(int slot, int v) {
		to[slot] = (short) v;
	}

	short top(int slot) {
		return top[slot];
	}

	long spot(int slot) {
		return spot[slot];
	}

	/** The keys, sorted into tuple order (the first {@link #size} of the array returned; do not keep it). */
	long[] sort() {
		Arrays.sort(order, 0, size);
		return order;
	}

	void clear() {
		Arrays.fill(keys, EMPTY);
		size = 0;
	}

	private void grow() {
		long[] ok = keys;
		short[] ot = to, op = top;
		long[] os = spot;
		keys = new long[ok.length * 2];
		to = new short[ok.length * 2];
		top = new short[ok.length * 2];
		spot = new long[ok.length * 2];
		Arrays.fill(keys, EMPTY);
		int mask = keys.length - 1;
		for (int j = 0; j < ok.length; j++) {
			if (ok[j] != EMPTY) {
				int i = slot(ok[j], mask);
				while (keys[i] != EMPTY) {
					i = (i + 1) & mask;
				}
				keys[i] = ok[j];
				to[i] = ot[j];
				top[i] = op[j];
				spot[i] = os[j];
			}
		}
	}
}
