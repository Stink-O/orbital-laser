package dev.orbital.supervolcano;

/**
 * The Supervolcano's own helpers: a float as text and the fuel meter (meter.rs), public so the whole package uses one.
 * strike.rs's hashes and Rust's number handling are {@code dev.orbital.util.RustMath}'s, `sound_from` {@code SoundMath}'s.
 */
public final class VcUtil {
	private VcUtil() {}

	/** A float as the exact decimal of its value (so it reads back as the same float, and the same double). */
	public static String num(float v) {
		return dev.orbital.Plan.num((double) v);
	}

	/**
	 * The Rust mod's fuel meter (meter.rs): the work a stage does, counted so a stage stops after about as much as a tick may
	 * spend. The Rust resets it as each call into the mod begins (in its tests, as each stage does); the port resets it as each
	 * stage begins and counts what the Rust counts, so the stages take the same share of the land each.
	 */
	public static final class Meter {
		/** Instructions a call may spend before what can wait waits (meter.rs's SOFT). */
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

		public static boolean full() {
			return spent >= SOFT;
		}
	}
}
