package dev.orbital.hurricane;

import static dev.orbital.util.RustMath.mh;
import dev.orbital.util.RustMath;

/**
 * The Hurricane's own helpers: strike.rs's `hash01`, `vnoise` counted on the Hurricane's fuel meter, a float as text, and the
 * meter itself (meter.rs). strike.rs's other helpers and Rust's number handling are {@code dev.orbital.util.RustMath}'s (sound_from
 * {@code SoundMath}'s).
 */
final class HuUtil {
	private HuUtil() {}

	/** strike.rs's `hash01` (the carry's gust numbers). */
	static double hash01(int k) {
		return mh(k, 0x51ed, 0x77);
	}

	/** strike.rs's `vnoise` ({@link RustMath#vnoise}), counted on this laser's meter as the Rust counts it. */
	static double vnoise(double x, double z, double scale, int seed) {
		Meter.spend(250);
		return RustMath.vnoise(x, z, scale, seed);
	}

	/** A float as the exact decimal of its value (so it reads back as the same float, and the same double). */
	static String num(float v) {
		return dev.orbital.Plan.num((double) v);
	}

	/**
	 * The Rust mod's fuel meter (meter.rs): the work a stage does, counted so a stage stops after about as much as a tick may
	 * spend. The Rust resets it as each call into the mod begins (in its tests, as each stage does); the port resets it as each
	 * stage begins and counts what the Rust counts, so the stages take the same share of the land each.
	 */
	static final class Meter {
		/** Instructions a call may spend before what can wait waits (meter.rs's SOFT). */
		static final long SOFT = 16_000_000L;
		private static long spent;

		static void reset() {
			spent = 0;
		}

		static void spend(long n) {
			spent += n;
		}

		static long spent() {
			return spent;
		}

		static boolean full() {
			return spent >= SOFT;
		}
	}
}
