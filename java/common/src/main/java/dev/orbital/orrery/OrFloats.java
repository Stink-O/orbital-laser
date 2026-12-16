package dev.orbital.orrery;

import java.util.Arrays;

/**
 * A growing buffer of floats, for the lists the Rust builds as {@code Vec<f32>}: the rubble's pieces ({@code OrRender.Piece.STRIDE}
 * a piece), the machine's boxes and poses. <b>Frozen</b> (stage 0 interface); written in full, it is short.
 */
public final class OrFloats {
	private float[] a;
	private int n;

	public OrFloats() {
		this(1024);
	}

	public OrFloats(int capacity) {
		a = new float[Math.max(16, capacity)];
	}

	public int size() {
		return n;
	}

	public OrFloats add(float v) {
		if (n == a.length) {
			a = Arrays.copyOf(a, n * 2);
		}
		a[n++] = v;
		return this;
	}

	public OrFloats add(float... v) {
		for (float f : v) {
			add(f);
		}
		return this;
	}

	public OrFloats addAll(float[] v) {
		return add(v);
	}

	public float get(int i) {
		if (i < 0 || i >= n) {
			throw new IndexOutOfBoundsException(i + " of " + n);
		}
		return a[i];
	}

	public float[] toArray() {
		return Arrays.copyOf(a, n);
	}
}
