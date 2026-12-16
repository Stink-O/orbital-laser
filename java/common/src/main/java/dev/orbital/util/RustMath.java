package dev.orbital.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

/**
 * strike.rs's shared hashes and Rust's own number handling, one copy for every laser: `pcg`, `mh`, `vnoise`, `pk_cells`,
 * `pk_load_rows`, and Rust's `round`, `signum`, `rem_euclid`, `clamp`, `as u32`, `{:.N}`. Until 2026-12-04 each laser package
 * had its own copy of these in its `XxUtil` (about twenty of them, line for line the same); `RustMathTest` ran every old copy
 * against these over edge values and a million random inputs before they were taken out, and holds each function's output to a
 * digest so a change here shows.
 *
 * <p>Everything here is bit for bit what the Rust computes (the parity dumps compare the plans' every float). Where an earlier
 * port wrote one Rust expression two ways that differ at an edge (a -0.0, a NaN), both are here under their own names
 * ({@link #clamp} and {@link #maxMin}), so every plan stays as it was. f32 versions carry an `F` ({@link #roundF},
 * {@link #clampF}), never an overload of the same name: a float argument must not pick a float version by itself.
 *
 * <p>Rust: {@code mod/src/strike.rs} (`pcg`, `mh`, `vnoise`, `pk_cells`, `pk_load_rows`) and the standard library. Callers:
 * every laser package (statically imported); the land and tidy engines through their packages' `XxUtil` delegates until wave
 * 2b. The sounds' share of strike.rs is {@link SoundMath}; the block table every block-reading laser shares is
 * {@link BlockTable}.
 */
public final class RustMath {
	private RustMath() {}

	// ---- strike.rs's hashes and noise ------------------------------------------------------------------------------------------

	/** The integer hash the shaders use (PCG): the same bits as strike.rs's `pcg` (u32 in an int). */
	public static int pcg(int x) {
		int s = x * 747_796_405 + (int) 2_891_336_453L;
		int w = ((s >>> ((s >>> 28) + 4)) ^ s) * 277_803_737;
		return (w >>> 22) ^ w;
	}

	/** strike.rs's `mh`: a hash to 0..1 (`k` picks which number). */
	public static double mh(int i, int seed, int k) {
		return (pcg(i ^ pcg(seed ^ pcg(k))) & 0xFFFFFFFFL) / 4_294_967_296.0;
	}

	/**
	 * strike.rs's `vnoise`: a smooth noise over the land (0 to 1), `scale` blocks across. The Hurricane, the Sky Breaks and the
	 * World Eater count 250 on their fuel meters a call: their `vnoise` does that and calls this.
	 */
	public static double vnoise(double x, double z, double scale, int seed) {
		double fx = x / scale, fz = z / scale;
		double ix = Math.floor(fx), iz = Math.floor(fz);
		double tx = fx - ix, tz = fz - iz;
		double sx = tx * tx * (3.0 - 2.0 * tx), sz = tz * tz * (3.0 - 2.0 * tz);
		double a = lattice(ix, iz, seed), b = lattice(ix + 1.0, iz, seed), c = lattice(ix, iz + 1.0, seed),
				d = lattice(ix + 1.0, iz + 1.0, seed);
		return a + (b - a) * sx + (c - a) * sz + (a - b - c + d) * sx * sz;
	}

	/** vnoise's lattice value at (ix, iz) (strike.rs's closure `h`). */
	private static double lattice(double ix, double iz, int seed) {
		return mh(((int) ix) * 73_856_093 ^ ((int) iz) * 19_349_663, seed, 77);
	}

	// ---- Rust's numbers ----------------------------------------------------------------------------------------------------------

	/** Rust's `f64::round`: halves away from zero (Java's Math.round rounds them up). */
	public static double round(double v) {
		double a = Math.abs(v);
		double t = Math.floor(a);
		double r = a - t >= 0.5 ? t + 1.0 : t;
		return Math.copySign(r, v);
	}

	/** Rust's `f32::round`: halves away from zero, in float. */
	public static float roundF(float v) {
		float a = Math.abs(v);
		float t = (float) Math.floor(a);
		float r = a - t >= 0.5f ? t + 1.0f : t;
		return Math.copySign(r, v);
	}

	/** Rust's `f64::signum` for a value that is not NaN, as an int (-0.0 gives -1, as Rust's does). */
	public static int sign(double v) {
		return Math.copySign(1.0, v) > 0 ? 1 : -1;
	}

	/** Rust's `f64::rem_euclid`. */
	public static double remEuclid(double a, double b) {
		double r = a % b;
		return r < 0.0 ? r + Math.abs(b) : r;
	}

	/** Rust's `f64::clamp` (NaN stays NaN; -0.0 against a bound of 0.0 stays -0.0). */
	public static double clamp(double v, double lo, double hi) {
		return v < lo ? lo : v > hi ? hi : v;
	}

	/** Rust's `f32::clamp`, in float. */
	public static float clampF(float v, float lo, float hi) {
		return v < lo ? lo : v > hi ? hi : v;
	}

	/**
	 * Rust's `clamp` as the Tsunami's, the Sky Breaks', the World Eater's and the Unloading's ports wrote it: `Math.max(lo,
	 * Math.min(hi, v))`. The same as {@link #clamp} except that a -0.0 against a bound of 0.0 gives 0.0 (Rust's gives -0.0), a NaN
	 * bound wins, and lo over hi gives lo. Kept apart so those plans stay bit for bit as they were.
	 */
	public static double maxMin(double v, double lo, double hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	/** {@link #maxMin} in float. */
	public static float maxMinF(float v, float lo, float hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	/** Smoothstep from a to b (x clamped to 0..1 between them): `smooth` in storm.rs, tsunami.rs, hurricane.rs, volcano.rs. */
	public static double smooth(double a, double b, double x) {
		double u = clamp((x - a) / (b - a), 0.0, 1.0);
		return u * u * (3.0 - 2.0 * u);
	}

	/** Smoothstep over 0 to 1 (x clamped first). */
	public static double smooth01(double x) {
		double u = clamp(x, 0.0, 1.0);
		return u * u * (3.0 - 2.0 * u);
	}

	/** Rust's saturating `f32 as u32` (negative and NaN 0, too big u32::MAX), as an int holding the u32's bits. */
	public static int u32(float f) {
		if (!(f > 0f)) {
			return 0;
		}
		if (f >= 4294967296f) {
			return -1;
		}
		return (int) (long) f;
	}

	/** Rust's saturating `f64 as u32`, as an int holding the u32's bits (for a float argument the same as {@link #u32(float)}). */
	public static int u32(double f) {
		if (!(f > 0.0)) {
			return 0;
		}
		if (f >= 4294967296.0) {
			return -1;
		}
		return (int) (long) f;
	}

	/** An f32's bits (`f32::to_bits`) of a double rounded to float: a float word of a table the pass reads. */
	public static int bits(double v) {
		return Float.floatToRawIntBits((float) v);
	}

	/** Every float's bits, in order (a table's words as `f32::to_bits` gives them). */
	public static int[] bits(float[] w) {
		int[] out = new int[w.length];
		for (int i = 0; i < w.length; i++) {
			out[i] = Float.floatToRawIntBits(w[i]);
		}
		return out;
	}

	/** Rust's `{:.N}` of a double: the exact decimal value, ties to even, a minus sign kept on a rounded-off zero. */
	public static String fmt(double v, int digits) {
		if (Double.isNaN(v)) {
			return "NaN";
		}
		if (Double.isInfinite(v)) {
			return v > 0 ? "inf" : "-inf";
		}
		String s = new BigDecimal(v).setScale(digits, RoundingMode.HALF_EVEN).toPlainString();
		if (Double.doubleToRawLongBits(v) < 0 && !s.startsWith("-")) {
			s = "-" + s;
		}
		return s;
	}

	/** A column's (or chunk's) key in a map or set: x in the high half, z in the low. */
	public static long key(int x, int z) {
		return ((long) x << 32) | (z & 0xFFFFFFFFL);
	}

	// ---- strike.rs's chunks round a point ---------------------------------------------------------------------------------------

	/**
	 * strike.rs's `pk_cells`: the chunks over the land within r of the point's x and z, nearest first: {x0, z0, how far the
	 * chunk's middle is} each (x0, z0 the chunk's first block).
	 */
	public static List<double[]> pkCells(double px, double pz, double r) {
		int c0x = ((int) Math.floor(px - r)) >> 4, c1x = ((int) Math.floor(px + r)) >> 4;
		int c0z = ((int) Math.floor(pz - r)) >> 4, c1z = ((int) Math.floor(pz + r)) >> 4;
		List<double[]> out = new ArrayList<>();
		for (int cz = c0z; cz <= c1z; cz++) {
			for (int cx = c0x; cx <= c1x; cx++) {
				int x0 = cx * 16, z0 = cz * 16;
				double nx = Math.min(Math.max(px - x0, 0.0), 16.0) + x0 - px;
				double nz = Math.min(Math.max(pz - z0, 0.0), 16.0) + z0 - pz;
				if (Math.hypot(nx, nz) <= r) {
					out.add(new double[] {x0, z0, Math.hypot(x0 + 8.0 - px, z0 + 8.0 - pz)});
				}
			}
		}
		out.sort((a, b) -> Double.compare(a[2], b[2]));
		return out;
	}

	/** The chunks (their chunk x and z, as {@link #key}) within r of the point: `pk_cells` as a set, unsorted. */
	private static Set<Long> chunksWithin(double px, double pz, double r) {
		int c0x = ((int) Math.floor(px - r)) >> 4, c1x = ((int) Math.floor(px + r)) >> 4;
		int c0z = ((int) Math.floor(pz - r)) >> 4, c1z = ((int) Math.floor(pz + r)) >> 4;
		Set<Long> s = new HashSet<>();
		for (int cz = c0z; cz <= c1z; cz++) {
			for (int cx = c0x; cx <= c1x; cx++) {
				int x0 = cx * 16, z0 = cz * 16;
				double nx = Math.min(Math.max(px - x0, 0.0), 16.0) + x0 - px;
				double nz = Math.min(Math.max(pz - z0, 0.0), 16.0) + z0 - pz;
				if (Math.hypot(nx, nz) <= r) {
					s.add(key(cx, cz));
				}
			}
		}
		return s;
	}

	/**
	 * strike.rs's `pk_load_rows`: the forceloads (x0, z0, x1, z1) that keep the chunks within r1 of the point and not within
	 * r0 loaded (a row of chunks a forceload, or the two ends of it either side of r0), row by row, west to east.
	 */
	public static List<int[]> pkLoadRows(double px, double pz, double r0, double r1) {
		Set<Long> inner = r0 > 0.0 ? chunksWithin(px, pz, r0) : new HashSet<>();
		Set<Long> outer = chunksWithin(px, pz, r1);
		TreeMap<Integer, List<Integer>> rows = new TreeMap<>();
		for (long k : outer) {
			if (!inner.contains(k)) {
				rows.computeIfAbsent((int) k, kk -> new ArrayList<>()).add((int) (k >> 32));
			}
		}
		List<int[]> out = new ArrayList<>();
		for (var e : rows.entrySet()) {
			int cz = e.getKey();
			List<Integer> xs = e.getValue();
			xs.sort(null);
			int start = xs.get(0);
			for (int k = 1; k <= xs.size(); k++) {
				if (k == xs.size() || xs.get(k) != xs.get(k - 1) + 1) {
					out.add(new int[] {start * 16, cz * 16, xs.get(k - 1) * 16 + 15, cz * 16 + 15});
					if (k < xs.size()) {
						start = xs.get(k);
					}
				}
			}
		}
		return out;
	}
}
