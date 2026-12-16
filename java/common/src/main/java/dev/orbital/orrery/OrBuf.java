package dev.orbital.orrery;

import java.util.Arrays;

/**
 * A growing buffer of words with the operations the Rust's {@code Vec<u32>} gives {@code pass_data} and the shadow's poses
 * ({@code resize} to a length, zero filled or cut; {@code push}; {@code extend}), so the Java is written line for line. <b>Frozen</b>
 * (stage 0 interface); written in full, it is short. {@link #pushF} stores a float's bits, as {@code f32::to_bits} does.
 */
public final class OrBuf {
	private int[] w;
	private int n;

	public OrBuf() {
		this(1024);
	}

	public OrBuf(int capacity) {
		w = new int[Math.max(16, capacity)];
	}

	public int size() {
		return n;
	}

	/** To {@code len} words: cut, or filled with zeros. */
	public OrBuf resize(int len) {
		if (len > w.length) {
			w = Arrays.copyOf(w, Math.max(len, w.length * 2));
		}
		if (len > n) {
			Arrays.fill(w, n, len, 0);
		}
		n = len;
		return this;
	}

	public OrBuf push(int word) {
		resize(n + 1);
		w[n - 1] = word;
		return this;
	}

	public OrBuf pushF(float v) {
		return push(Float.floatToRawIntBits(v));
	}

	public OrBuf pushF(float... v) {
		for (float f : v) {
			pushF(f);
		}
		return this;
	}

	public OrBuf extend(int[] words) {
		int at = n;
		resize(n + words.length);
		System.arraycopy(words, 0, w, at, words.length);
		return this;
	}

	public int get(int i) {
		if (i < 0 || i >= n) {
			throw new IndexOutOfBoundsException(i + " of " + n);
		}
		return w[i];
	}

	public void set(int i, int word) {
		if (i < 0 || i >= n) {
			throw new IndexOutOfBoundsException(i + " of " + n);
		}
		w[i] = word;
	}

	public void setF(int i, float v) {
		set(i, Float.floatToRawIntBits(v));
	}

	public int[] toArray() {
		return Arrays.copyOf(w, n);
	}
}
