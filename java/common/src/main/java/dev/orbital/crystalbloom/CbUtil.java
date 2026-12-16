package dev.orbital.crystalbloom;

/**
 * The Crystal Bloom's own helpers from crystal.rs (`pcg3d`, the vector bits); strike.rs's `mh`, `vnoise`, `pk_cells`,
 * `pk_load_rows` and Rust's number handling are {@code dev.orbital.util.RustMath}'s. Sines, cosines, powers and the like go through StrictMath (fdlibm), as
 * the other ports do, to land on the Rust's bits as often as two libms can.
 */
final class CbUtil {
	private CbUtil() {}

	static final double TAU = 2.0 * Math.PI;

	/** crystal.rs's `pcg3d` (strike.wgsl's gradient noise hash), to 0..1 each: the shards' random numbers. */
	static double[] h3(int f, int k, int seed) {
		int[] v = {f, k, seed};
		for (int i = 0; i < 3; i++) {
			v[i] = v[i] * 1_664_525 + 1_013_904_223;
		}
		v[0] += v[1] * v[2];
		v[1] += v[2] * v[0];
		v[2] += v[0] * v[1];
		for (int i = 0; i < 3; i++) {
			v[i] ^= v[i] >>> 16;
		}
		v[0] += v[1] * v[2];
		v[1] += v[2] * v[0];
		v[2] += v[0] * v[1];
		return new double[] {(v[0] & 0xFFFFFFFFL) / 4_294_967_295.0, (v[1] & 0xFFFFFFFFL) / 4_294_967_295.0, (v[2] & 0xFFFFFFFFL) / 4_294_967_295.0};
	}

	// ---- vectors ----

	static double[] cross(double[] a, double[] b) {
		return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
	}

	static double dot(double[] a, double[] b) {
		return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
	}

	static double[] norm(double[] a) {
		double l = Math.max(Math.sqrt(dot(a, a)), 1e-12);
		return new double[] {a[0] / l, a[1] / l, a[2] / l};
	}
}
