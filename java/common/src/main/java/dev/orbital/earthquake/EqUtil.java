package dev.orbital.earthquake;

import dev.orbital.util.RustMath;

/**
 * The helpers the Earthquake uses: its hashes (strike/earthquake.rs's eq_hash, eq_h, eq_u, eq_vn: the shaders' own, bit for bit),
 * Rust's f32 functions as the Rust's libm gives them, and the fuel meter (meter.rs) the land's stages are cut by. Rust's rounding,
 * clamping and saturating casts are {@code dev.orbital.util.RustMath}'s, here under the names the Earthquake's files call them by
 * (a float and a double overload of `clamp` and `round`, which those calls pick by type); strike.rs's `sound_from`,
 * `sound_from_line` and `band_weight` (once here) are {@code dev.orbital.util.SoundMath}'s.
 */
public final class EqUtil {
	private EqUtil() {}

	// ---- the hashes (shaders/earthquake_plates.wgsl's, operation for operation) ------------------------------------------------

	public static int hash(int x) {
		int h = x;
		h ^= h >>> 16;
		h *= 0x7feb_352d;
		h ^= h >>> 15;
		h *= 0x846c_a68b;
		h ^= h >>> 16;
		return h;
	}

	/** eq_h(seed, a, b) (all u32). */
	public static int h(int seed, int a, int b) {
		return hash(hash(seed * 0x9e37_79b1 + a) ^ (b * 0x85eb_ca77 + 0x1656_67b1));
	}

	/** eq_u: a hash to 0..1. */
	public static float u(int h) {
		return (float) (h >>> 8) / 16_777_216.0f;
	}

	private static float lat(int seed, int ix, int iz, int k) {
		return u(hash(ix * 0x8da6_b343 ^ iz * 0xd816_3841 ^ (seed * 0x9e37_79b1 + k * 0x85eb_ca77)));
	}

	public static float mix(float a, float b, float t) {
		return a * (1.0f - t) + b * t;
	}

	/** eq_vn: value noise at (px, pz), `k` picking which. */
	public static float vn(int seed, float px, float pz, int k) {
		float fx = (float) Math.floor(px), fz = (float) Math.floor(pz);
		int ix = (int) fx, iz = (int) fz;
		float ux = px - fx, uz = pz - fz;
		float sx = ux * ux * (3.0f - 2.0f * ux), sz = uz * uz * (3.0f - 2.0f * uz);
		float a = lat(seed, ix, iz, k);
		float b = lat(seed, ix + 1, iz, k);
		float c = lat(seed, ix, iz + 1, k);
		float d = lat(seed, ix + 1, iz + 1, k);
		return mix(mix(a, b, sx), mix(c, d, sx), sz);
	}

	/** eq_rdiv: a / b rounded to the nearest, halves away from zero (b > 0). */
	public static int rdiv(int a, int b) {
		return a >= 0 ? (a + b / 2) / b : -((-a + b / 2) / b);
	}

	public static float smoothstep(float a, float b, float x) {
		float t = RustMath.clampF((x - a) / (b - a), 0.0f, 1.0f);
		return t * t * (3.0f - 2.0f * t);
	}

	/** Rust's f32::hypot (libm's hypotf: worked in double, rounded once). */
	public static float hypot(float a, float b) {
		return (float) Math.hypot(a, b);
	}

	/**
	 * Rust's f64::hypot on Linux: not always correctly rounded, so not Java's Math.hypot. hypot(-98, 91) is one ulp under
	 * hypot(14, -133), and the Earthquake's land sorts its chunks by such distances. Checked against the Rust's on 200,000
	 * pairs.
	 *
	 * Written from C. F. Borges, "An Improved Algorithm for hypot(a,b)" (arXiv 1904.09481): operands ordered a >= b, a alone
	 * when b <= a sqrt(eps/2), the paper's rescaling (by eps(sqrt(MIN_NORMAL)) when a > sqrt(MAX/2) or b < sqrt(MIN_NORMAL)),
	 * then its unfused corrected kernel (Algorithm 4: sqrt(a a + b b) and a first-order correction from x = h^2 - a^2 - b^2,
	 * worked out one of two ways as h <= 2b or not).
	 */
	public static double hypot64(double x, double y) {
		double a = Math.abs(x), b = Math.abs(y);
		if (a == Double.POSITIVE_INFINITY || b == Double.POSITIVE_INFINITY) {
			return Double.POSITIVE_INFINITY; // IEEE 754: an infinity wins over a NaN
		}
		if (a != a || b != b) {
			// a NaN, quieted and positive (of two, x's: set by bits, since the JIT may swap an add's operands)
			return Double.longBitsToDouble(Double.doubleToRawLongBits(a != a ? a : b) | 0x0008000000000000L);
		}
		if (b > a) {
			double t = a;
			a = b;
			b = t;
		}
		if (b <= a * HY_WIDE) {
			return a; // also b == 0
		}
		double back = 1.0;
		if (a > HY_BIG) {
			a *= HY_SCALE;
			b *= HY_SCALE;
			back = 1.0 / HY_SCALE;
		} else if (b < HY_SMALL) {
			a /= HY_SCALE;
			b /= HY_SCALE;
			back = HY_SCALE;
		}
		double h = Math.sqrt(a * a + b * b);
		double d, c;
		if (h <= 2.0 * b) {
			d = h - b;
			c = a * (2.0 * d - a) + (d - 2.0 * (a - b)) * d;
		} else {
			d = h - a;
			c = 2.0 * d * (a - 2.0 * b) + ((4.0 * d - b) * b + d * d);
		}
		return (h - c / (2.0 * h)) * back;
	}

	/** sqrt(eps / 2), sqrt(MAX / 2), sqrt(MIN_NORMAL) = 2^-511 and its ulp, 2^-563 (Borges' rescaling constant). */
	private static final double HY_WIDE = Math.sqrt(0x1p-53), HY_BIG = Math.sqrt(Double.MAX_VALUE / 2.0),
			HY_SMALL = Math.sqrt(Double.MIN_NORMAL), HY_SCALE = Math.ulp(HY_SMALL);

	private static double hypotKernel(double ax, double ay) {
		double t1, t2;
		double h = Math.sqrt(ax * ax + ay * ay);
		if (h <= 2.0 * ay) {
			double delta = h - ay;
			t1 = ax * (2.0 * delta - ax);
			t2 = (delta - 2.0 * (ax - ay)) * delta;
		} else {
			double delta = h - ax;
			t1 = 2.0 * delta * (ax - 2.0 * ay);
			t2 = (4.0 * delta - ay) * ay + delta * delta;
		}
		h -= (t1 + t2) / (2.0 * h);
		return h;
	}

	/** Rust's f32::sqrt. */
	public static float sqrt(float a) {
		return (float) Math.sqrt(a);
	}

	/** Rust's f32::sin and cos (libm's, worked in double and rounded once). */
	public static float sin(float a) {
		return (float) Math.sin(a);
	}

	public static float cos(float a) {
		return (float) Math.cos(a);
	}

	/** Rust's `u32 as f32` of an int holding a u32. */
	public static float f32u(int u) {
		return (float) (u & 0xFFFF_FFFFL);
	}

	/** Rust's f32::total_cmp for sorting. */
	public static int cmp(float a, float b) {
		int x = Float.floatToRawIntBits(a), y = Float.floatToRawIntBits(b);
		x ^= (x >> 31) >>> 1;
		y ^= (y >> 31) >>> 1;
		return Integer.compare(x, y);
	}

	// ---- the fuel meter (meter.rs) -----------------------------------------------------------------------------------------------

	/**
	 * The Rust mod's fuel meter: the work a stage does, counted so a stage stops after about as much as a tick may spend. The Rust
	 * parity dump resets it as each stage begins; the port does the same and counts what the Rust counts, so the stages take the
	 * same share of the land each.
	 */
	public static final class Meter {
		public static final long SOFT = 16_000_000L;
		private static long spent;

		public static void reset() {
			spent = 0;
		}

		public static void spend(long n) {
			spent += n;
		}

		public static long spent() {
			return spent;
		}

		public static boolean over() {
			return spent >= SOFT;
		}
	}
}
