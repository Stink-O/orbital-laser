package dev.orbital.colossi;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import java.util.function.Consumer;
import static dev.orbital.util.RustMath.clampF;

/**
 * The helpers the Colossi's plan uses (strike/colossi.rs's `hash`, `unit`, `ss`, `n2`, `vs`, `boxd`, `wrap`, `ex`; the fuel meter),
 * with Rust's f32 functions as its libm gives them: f32 work stays in float, f64 in double. Rust's rounding and clamping are
 * {@code dev.orbital.util.RustMath}'s, strike.rs's `sound_from` and `falloff` {@code SoundMath}'s.
 */
final class ClUtil {
	private ClUtil() {}

	/** colossi.rs's `hash`: column (x, z) and a seed to 0..1 (f32). */
	static float hash(int x, int z, int s) {
		int h = (x * 0x8DA6_B343) ^ (z * 0xD816_3841) ^ (s * 0xCB1A_B31F);
		return mix(h);
	}

	/** The pass's `cl_unit`: a number in 0..1 of a seed and three whole numbers. */
	static float unit(int seed, int a, int b, int c) {
		int h = seed ^ (a * 0x8DA6_B343) ^ (b * 0xD816_3841) ^ (c * 0xCB1A_B31F);
		return mix(h);
	}

	private static float mix(int h) {
		h ^= h >>> 16;
		h *= 0x7FEB_352D;
		h ^= h >>> 15;
		h *= 0x846C_A68B;
		h ^= h >>> 16;
		return (float) (h & 0xFFFFFFFFL) * (1.0f / 4_294_967_296.0f);
	}

	static float ss(float a, float b, float x) {
		float u = clampF((x - a) / (b - a), 0f, 1f);
		return u * u * (3.0f - 2.0f * u);
	}

	static int clampI(int v, int lo, int hi) {
		return v < lo ? lo : v > hi ? hi : v;
	}

	private static float lerp(float a, float b, float u) {
		return a + (b - a) * u;
	}

	/** The pass's `cl_n2`: value noise on `unit`'s lattice (layer 5), straight lines between. */
	static float n2(int seed, float x, float z) {
		float fx = (float) Math.floor(x), fz = (float) Math.floor(z);
		float ux = x - fx, uz = z - fz;
		int ix = (int) fx, iz = (int) fz;
		return lerp(lerp(unit(seed, ix, 5, iz), unit(seed, ix + 1, 5, iz), ux), lerp(unit(seed, ix, 5, iz + 1), unit(seed, ix + 1, 5, iz + 1), ux), uz);
	}

	/** The pass's `cl_vs`: value noise on `unit`'s lattice (layer 6), eased between. */
	static float vs(int seed, float x, float z) {
		float fx = (float) Math.floor(x), fz = (float) Math.floor(z);
		float ux = x - fx, uz = z - fz;
		int ix = (int) fx, iz = (int) fz;
		ux = ux * ux * (3.0f - 2.0f * ux);
		uz = uz * uz * (3.0f - 2.0f * uz);
		return lerp(lerp(unit(seed, ix, 6, iz), unit(seed, ix + 1, 6, iz), ux), lerp(unit(seed, ix, 6, iz + 1), unit(seed, ix + 1, 6, iz + 1), ux), uz);
	}

	static float boxd(float px, float pz, float bx, float bz) {
		float dx = Math.abs(px) - bx, dz = Math.abs(pz) - bz;
		return hypotF(Math.max(dx, 0f), Math.max(dz, 0f)) + Math.min(Math.max(dx, dz), 0f);
	}

	// ---- f32 functions as Rust's (through double, rounded once) ----

	static float hypotF(float a, float b) {
		return (float) Math.hypot(a, b);
	}

	static float expF(float x) {
		return (float) Math.exp(x);
	}

	static float atan2F(float y, float x) {
		return (float) Math.atan2(y, x);
	}

	static float powF(float a, float b) {
		return (float) Math.pow(a, b);
	}

	/** Rust's `fract`: x less its whole part (towards zero). */
	static float fractF(float x) {
		return x - (x < 0f ? (float) Math.ceil(x) : (float) Math.floor(x));
	}

	static double fract(double x) {
		return x - (x < 0.0 ? Math.ceil(x) : Math.floor(x));
	}

	/** Rust's `as usize` of a float (saturating at 0), as an int. */
	static int usize(double v) {
		return v > 0.0 ? (int) Math.min(v, Integer.MAX_VALUE) : 0;
	}

	/** Rust's `f64::signum` (as `as i32`: 1 or -1, 0 never for these). */
	static int signum(double v) {
		return v >= 0.0 || Double.isNaN(v) ? 1 : -1;
	}

	/** An angle brought into -PI..PI (colossi.rs's `wrap`). */
	static double wrap(double a) {
		while (a > Math.PI) {
			a -= 2.0 * Math.PI;
		}
		while (a < -Math.PI) {
			a += 2.0 * Math.PI;
		}
		return a;
	}

	/** About e^-x for x from 0 up, of multiplications (colossi.rs's `ex`). */
	static double ex(double x) {
		double t = 1.0 + Math.max(x, 0.0) / 8.0;
		double t2 = t * t;
		double t4 = t2 * t2;
		return 1.0 / (t4 * t4);
	}

	/** Rust's Blocks::put, with what it costs on the meter (`60 + 8` a palette entry). */
	static void put(Blocks b, int x, int z, int y0, int y1, String block, String only, boolean surface) {
		Meter.spend(60L + 8L * b.palette.size());
		b.put(x, z, y0, y1, block, only, surface);
	}

	static void run(Blocks b, int x, int z, int y0, int y1, String block) {
		put(b, x, z, y0, y1, block, null, false);
	}

	static Blocks clearBlocks() {
		Blocks b = new Blocks();
		b.clearOfPlayer = true;
		return b;
	}

	/** `Plan.later` as the Rust's tests have it: the meter reset as each stage begins (each as if on a tick of its own). */
	static void later(Plan p, float at, Consumer<Plan> f) {
		p.later(at, q -> {
			Meter.reset();
			f.accept(q);
		});
	}

	/** `Plan.soon`, the same way (a stage like any other here). */
	static void soon(Plan p, float at, Consumer<Plan> f) {
		later(p, at, f);
	}

	/** The strike's clock as the tick working a stage began (0 outside a game). */
	static float clock() {
		return Plan.clock;
	}

	/** The Rust's fuel meter (meter.rs): the work a stage does, reset as each stage begins. */
	static final class Meter {
		private static long spent;

		private Meter() {}

		static void reset() {
			spent = 0;
		}

		static void spend(long n) {
			spent += n;
		}

		static long spent() {
			return spent;
		}
	}
}
