package dev.orbital.worldeater;

import dev.orbital.util.RustMath;

/**
 * The World Eater's own helpers: Rust's `as i32`, `clamp` as this port wrote it ({@code RustMath.maxMin}) and `hypot`,
 * strike.rs's `bedrock_top` and `clock`, `Plan.later`/`soon` with the meter reset, the fuel meter (meter.rs) and Blocks' calls
 * with what they cost on it, and Rust's `select_nth_unstable_by`. strike.rs's hashes and Rust's rounding are
 * {@code dev.orbital.util.RustMath}'s, `falloff` {@code SoundMath}'s.
 */
public final class WeUtil {
	private WeUtil() {}

	/** Rust's `f64 as i32` (saturating, NaN 0). */
	public static int i32(double v) {
		if (Double.isNaN(v)) {
			return 0;
		}
		return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, v));
	}

	/** Rust's `f64::hypot`. */
	public static double hyp(double a, double b) {
		return Math.hypot(a, b);
	}

	/** strike.rs's `bedrock_top`. */
	public static int bedrockTop(String dimension) {
		return dev.orbital.world.Heights.floor(dimension); // (the level's own, noted as it fired; vanilla's as before)
	}

	/** The strike's clock as the tick that is working a stage began (strike.rs's `clock()`): 0 outside a game (the parity dump). */
	public static float clock() {
		return dev.orbital.Plan.clock;
	}

	/** `Plan.later` as the Rust's tests have it: the meter reset as each stage begins (each as if on a tick of its own). */
	public static void later(dev.orbital.Plan p, float at, java.util.function.Consumer<dev.orbital.Plan> f) {
		p.later(at, q -> {
			Meter.reset();
			f.accept(q);
		});
	}

	/** `Plan.soon`, the same way (a stage like any other here). */
	public static void soon(dev.orbital.Plan p, float at, java.util.function.Consumer<dev.orbital.Plan> f) {
		later(p, at, f);
	}

	/** The Rust's fuel meter (meter.rs) as the other ports have it: the work a stage does, reset as each stage begins. */
	public static final class Meter {
		private static long spent;

		private Meter() {}

		public static void reset() {
			spent = 0;
		}

		public static void spend(long n) {
			spent += n;
		}

		public static long spent() {
			return spent;
		}
	}

	// ---- strike.rs's Blocks with what it costs on the meter (the shared Blocks has no meter of its own) ----

	/** Blocks::put: `60 + 8` a palette entry, counted even when the run is empty. */
	static void put(dev.orbital.Blocks b, int x, int z, int y0, int y1, String block, String only, boolean surface) {
		Meter.spend(60L + 8L * b.palette.size());
		b.put(x, z, y0, y1, block, only, surface);
	}

	/** Blocks::run (a put with no filter). */
	static void run(dev.orbital.Blocks b, int x, int z, int y0, int y1, String block) {
		Meter.spend(60L + 8L * b.palette.size());
		b.run(x, z, y0, y1, block);
	}

	/** Blocks::split_by: 200 a run. */
	static java.util.List<dev.orbital.Blocks.Timed> splitBy(dev.orbital.Blocks b, dev.orbital.Blocks.When when) {
		Meter.spend(200L * b.runs.size());
		return b.splitBy(when);
	}

	// ---- core's `select_nth_unstable_by` (Rust 1.99, slice/sort/select.rs), step for step ----

	/**
	 * Rust's `v.select_nth_unstable_by(index, cmp)`, with the same moves: the elements left in the same places as the Rust's, so
	 * what is kept past `index` and the order of equal elements before it (which the stable sort after it keeps) are the Rust's.
	 * `partition_at_index` with its introselect loop, glidesort's `choose_pivot`, the branchless cyclic Lomuto partition (an
	 * element of at most 96 bytes, unrolled once: over 16 bytes), insertion sort under 17 and median of medians after 16 rounds.
	 */
	static <T> void selectNth(java.util.List<T> list, int index, java.util.Comparator<? super T> cmp) {
		@SuppressWarnings("unchecked")
		T[] v = (T[]) list.toArray();
		Sel<T> s = new Sel<>(v, cmp);
		int len = v.length;
		if (index >= len) {
			throw new IndexOutOfBoundsException("partition_at_index index " + index + " greater than length of slice " + len);
		}
		if (index == len - 1) {
			s.swap(s.maxIndex(0, len), index);
		} else if (index == 0) {
			s.swap(s.minIndex(0, len), index);
		} else {
			s.loop(0, len, index);
		}
		for (int i = 0; i < len; i++) {
			list.set(i, v[i]);
		}
	}

	private static final class Sel<T> {
		private static final int INSERTION = 16, PSEUDO_MEDIAN_REC = 64;
		private final T[] v;
		private final java.util.Comparator<? super T> cmp;

		Sel(T[] v, java.util.Comparator<? super T> cmp) {
			this.v = v;
			this.cmp = cmp;
		}

		boolean less(T a, T b) {
			return cmp.compare(a, b) < 0;
		}

		void swap(int a, int b) {
			T t = v[a];
			v[a] = v[b];
			v[b] = t;
		}

		/** partition_at_index_loop over v[lo..hi), index relative to lo; the ancestor pivot by value. */
		void loop(int lo, int hi, int index) {
			int limit = 16;
			T ancestor = null;
			boolean hasAncestor = false;
			while (true) {
				int len = hi - lo;
				if (len <= INSERTION) {
					if (len >= 2) {
						insertionSort(lo, hi);
					}
					return;
				}
				if (limit == 0) {
					medianOfMedians(lo, hi, index);
					return;
				}
				limit--;
				int pivotPos = choosePivot(lo, hi);
				if (hasAncestor && !less(ancestor, v[lo + pivotPos])) {
					int numLt = partition(lo, hi, pivotPos, true);
					int mid = numLt + 1;
					if (mid > index) {
						return;
					}
					lo += mid;
					index -= mid;
					hasAncestor = false;
					ancestor = null;
					continue;
				}
				int mid = partition(lo, hi, pivotPos, false);
				if (mid < index) {
					ancestor = v[lo + mid];
					hasAncestor = true;
					lo = lo + mid + 1;
					index = index - mid - 1;
				} else if (mid > index) {
					hi = lo + mid;
				} else {
					return;
				}
			}
		}

		int minIndex(int lo, int hi) {
			int acc = lo;
			for (int i = lo + 1; i < hi; i++) {
				if (less(v[i], v[acc])) {
					acc = i;
				}
			}
			return acc;
		}

		int maxIndex(int lo, int hi) {
			int acc = lo;
			for (int i = lo + 1; i < hi; i++) {
				if (less(v[acc], v[i])) {
					acc = i;
				}
			}
			return acc;
		}

		void medianOfMedians(int lo, int hi, int k) {
			while (true) {
				int len = hi - lo;
				if (len <= INSERTION) {
					if (len >= 2) {
						insertionSort(lo, hi);
					}
					return;
				}
				if (k == len - 1) {
					swap(maxIndex(lo, hi), lo + k);
					return;
				} else if (k == 0) {
					swap(minIndex(lo, hi), lo + k);
					return;
				}
				int p = medianOfNinthers(lo, hi);
				if (p == k) {
					return;
				} else if (p > k) {
					hi = lo + p;
				} else {
					lo = lo + p + 1;
					k -= p + 1;
				}
			}
		}

		int medianOfNinthers(int lo0, int hi0) {
			int len = hi0 - lo0;
			int frac = len <= 1024 ? len / 12 : len <= 128 * 1024 ? len / 64 : len / 1024;
			int pivot = frac / 2;
			int lo = len / 2 - pivot;
			int hi = frac + lo;
			int gap = (len - 9 * frac) / 4;
			int a = lo - 4 * frac - gap;
			int b = hi + gap;
			for (int i = lo; i < hi; i++) {
				ninther(lo0, a, i - frac, b, a + 1, i, b + 1, a + 2, i + frac, b + 2);
				a += 3;
				b += 3;
			}
			medianOfMedians(lo0 + lo, lo0 + lo + frac, pivot);
			return partition(lo0, hi0, lo + pivot, false);
		}

		void ninther(int o, int a, int b, int c, int d, int e, int f, int g, int h, int i) {
			b = medianIdx(o, a, b, c);
			h = medianIdx(o, g, h, i);
			if (less(v[o + h], v[o + b])) {
				int t = b;
				b = h;
				h = t;
			}
			if (less(v[o + f], v[o + d])) {
				int t = d;
				d = f;
				f = t;
			}
			if (less(v[o + e], v[o + d])) {
				// do nothing
			} else if (less(v[o + f], v[o + e])) {
				d = f;
			} else {
				if (less(v[o + e], v[o + b])) {
					swap(o + e, o + b);
				} else if (less(v[o + h], v[o + e])) {
					swap(o + e, o + h);
				}
				return;
			}
			if (less(v[o + d], v[o + b])) {
				d = b;
			} else if (less(v[o + h], v[o + d])) {
				d = h;
			}
			swap(o + d, o + e);
		}

		int medianIdx(int o, int a, int b, int c) {
			if (less(v[o + c], v[o + a])) {
				int t = a;
				a = c;
				c = t;
			}
			if (less(v[o + c], v[o + b])) {
				return c;
			}
			if (less(v[o + b], v[o + a])) {
				return a;
			}
			return b;
		}

		/** choose_pivot (relative to lo). */
		int choosePivot(int lo, int hi) {
			int len = hi - lo;
			int d8 = len / 8;
			int a = lo, b = lo + d8 * 4, c = lo + d8 * 7;
			int idx = len < PSEUDO_MEDIAN_REC ? median3(a, b, c) : median3Rec(a, b, c, d8);
			return idx - lo;
		}

		int median3Rec(int a, int b, int c, int n) {
			if (n * 8 >= PSEUDO_MEDIAN_REC) {
				int n8 = n / 8;
				a = median3Rec(a, a + n8 * 4, a + n8 * 7, n8);
				b = median3Rec(b, b + n8 * 4, b + n8 * 7, n8);
				c = median3Rec(c, c + n8 * 4, c + n8 * 7, n8);
			}
			return median3(a, b, c);
		}

		int median3(int a, int b, int c) {
			boolean x = less(v[a], v[b]);
			boolean y = less(v[a], v[c]);
			if (x == y) {
				boolean z = less(v[b], v[c]);
				return z ^ x ? c : b;
			}
			return a;
		}

		/** quicksort.rs's `partition` of v[lo..hi) round v[lo + pivot] (`flipped`: by !is_less(b, a)): how many go before it. */
		int partition(int lo, int hi, int pivot, boolean flipped) {
			int len = hi - lo;
			if (len == 0) {
				return 0;
			}
			swap(lo, lo + pivot);
			T p = v[lo];
			// partition_lomuto_branchless_cyclic over v[lo + 1 .. hi) (unrolled once)
			int w = lo + 1, n = len - 1;
			int numLt = 0;
			if (n > 0) {
				T gapValue = v[w];
				int gapPos = w;
				int right = w + 1;
				while (right < w + n) {
					T r = v[right];
					boolean lt = flipped ? !less(p, r) : less(r, p);
					v[gapPos] = v[w + numLt];
					v[w + numLt] = r;
					gapPos = right;
					numLt += lt ? 1 : 0;
					right++;
				}
				boolean lt = flipped ? !less(p, gapValue) : less(gapValue, p);
				v[gapPos] = v[w + numLt];
				v[w + numLt] = gapValue;
				numLt += lt ? 1 : 0;
			}
			swap(lo, lo + numLt);
			return numLt;
		}

		void insertionSort(int lo, int hi) {
			for (int tail = lo + 1; tail < hi; tail++) {
				int sift = tail - 1;
				if (!less(v[tail], v[sift])) {
					continue;
				}
				T tmp = v[tail];
				int dst = tail;
				while (true) {
					v[dst] = v[sift];
					dst = sift;
					if (sift == lo) {
						break;
					}
					sift--;
					if (!less(tmp, v[sift])) {
						break;
					}
				}
				v[dst] = tmp;
			}
		}
	}
}
