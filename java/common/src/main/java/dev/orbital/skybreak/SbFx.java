package dev.orbital.skybreak;

import java.util.ArrayList;
import java.util.List;

/**
 * A set of (i32, i32) keys that lists them in the order Rust's `HashMap<(i32, i32), (), BuildHasherDefault<Fx>>` does (ground.rs's
 * `FxMap`: hashbrown's tables on a 64-bit machine, 16-wide groups). The Rust plan sorts a chunk list by distance with a stable
 * sort, so chunks that tie on their distance keep the order the map listed them in; the port keeps the same.
 */
final class SbFx {
	private static final int W = 16;
	private static final byte EMPTY = (byte) 0xFF;
	private static final long K = 0x517cc1b727220a95L;

	private byte[] ctrl = emptyGroup();
	private int mask;
	private int growthLeft;
	private int items;
	private int[] ka = new int[1], kb = new int[1];

	private static byte[] emptyGroup() {
		byte[] c = new byte[W];
		java.util.Arrays.fill(c, EMPTY);
		return c;
	}

	private static long hash(int a, int b) {
		long h = Long.rotateLeft(0L, 5) ^ (a & 0xFFFFFFFFL);
		h *= K;
		h = Long.rotateLeft(h, 5) ^ (b & 0xFFFFFFFFL);
		return h * K;
	}

	private static int h2(long hash) {
		return (int) (hash >>> 57) & 0x7f;
	}

	private static int capacityToBuckets(int cap) {
		if (cap < 8) {
			return cap < 4 ? 4 : 8;
		}
		int adj = (int) ((long) cap * 8 / 7);
		return Integer.highestOneBit(adj - 1) << 1;
	}

	private static int maskToCapacity(int mask) {
		return mask < 8 ? mask : (mask + 1) / 8 * 7;
	}

	private static boolean special(byte c) {
		return c < 0;
	}

	/** The first empty (or deleted) slot of the group at `pos`, or -1. */
	private int firstSpecial(byte[] c, int pos) {
		for (int i = 0; i < W; i++) {
			if (special(c[pos + i])) {
				return i;
			}
		}
		return -1;
	}

	private boolean anyEmpty(byte[] c, int pos) {
		for (int i = 0; i < W; i++) {
			if (c[pos + i] == EMPTY) {
				return true;
			}
		}
		return false;
	}

	private int fixInsertSlot(byte[] c, int m, int index) {
		if (!special(c[index])) {
			return firstSpecial(c, 0);
		}
		return index;
	}

	private int findInsertSlot(byte[] c, int m, long hash) {
		int pos = (int) (hash & m), stride = 0;
		while (true) {
			int bit = firstSpecial(c, pos);
			if (bit >= 0) {
				return fixInsertSlot(c, m, (pos + bit) & m);
			}
			stride += W;
			pos = (pos + stride) & m;
		}
	}

	private static void setCtrl(byte[] c, int m, int index, byte v) {
		int index2 = ((index - W) & m) + W;
		c[index] = v;
		c[index2] = v;
	}

	private void reserveRehash() {
		int newItems = items + 1;
		int full = maskToCapacity(mask);
		int cap = Math.max(newItems, full + 1);
		int buckets = capacityToBuckets(cap);
		int m = buckets - 1;
		byte[] nc = new byte[buckets + W];
		java.util.Arrays.fill(nc, EMPTY);
		int[] na = new int[buckets], nb = new int[buckets];
		for (int i = 0; i <= mask && ctrl.length > mask + 1 - 1 && i < ka.length; i++) {
			if (!special(ctrl[i])) {
				long h = hash(ka[i], kb[i]);
				int idx = findInsertSlot(nc, m, h);
				setCtrl(nc, m, idx, (byte) h2(h));
				na[idx] = ka[i];
				nb[idx] = kb[i];
			}
		}
		ctrl = nc;
		mask = m;
		ka = na;
		kb = nb;
		growthLeft = maskToCapacity(m) - items;
	}

	/** Insert a key (already there: nothing changes but, as hashbrown does, the table may grow first). */
	void insert(int a, int b) {
		long h = hash(a, b);
		if (growthLeft < 1) {
			reserveRehash();
		}
		int h2 = h2(h);
		int pos = (int) (h & mask), stride = 0;
		int slot = -1;
		while (true) {
			for (int i = 0; i < W; i++) {
				if (ctrl[pos + i] == (byte) h2) {
					int index = (pos + i) & mask;
					if (ka[index] == a && kb[index] == b) {
						return;
					}
				}
			}
			if (slot < 0) {
				int bit = firstSpecial(ctrl, pos);
				if (bit >= 0) {
					slot = (pos + bit) & mask;
				}
			}
			if (anyEmpty(ctrl, pos)) {
				slot = fixInsertSlot(ctrl, mask, slot);
				break;
			}
			stride += W;
			pos = (pos + stride) & mask;
		}
		boolean wasEmpty = ctrl[slot] == EMPTY;
		if (wasEmpty) {
			growthLeft--;
		}
		setCtrl(ctrl, mask, slot, (byte) h2);
		ka[slot] = a;
		kb[slot] = b;
		items++;
	}

	/** The keys in the order the map lists them. */
	List<int[]> keys() {
		List<int[]> out = new ArrayList<>(items);
		if (items == 0) {
			return out;
		}
		for (int i = 0; i <= mask; i++) {
			if (!special(ctrl[i])) {
				out.add(new int[] {ka[i], kb[i]});
			}
		}
		return out;
	}
}
