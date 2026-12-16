package dev.orbital.tsunami;

import static dev.orbital.util.RustMath.pcg;
import dev.orbital.util.RustMath;

/**
 * The Tsunami's own helpers: the pass's `fvnoise` (tsunami.rs, f32), Rust's `clamp` as this port wrote it
 * ({@code RustMath.maxMin}), and the fuel meter (meter.rs). strike.rs's `pcg`, `mh`, `smooth` and Rust's number handling are
 * {@code dev.orbital.util.RustMath}'s.
 */
final class TsUtil {
	private TsUtil() {}

	private static float fh21(int i, int j) {
		return (float) (pcg(i ^ pcg(j)) & 0xFFFFFFFFL) * (1.0f / 4_294_967_295.0f);
	}

	/** The pass's fvnoise (value noise on the PCG hash), 0 to 1, in f32 as the Rust does it. */
	static float fvnoise(float x, float z) {
		Meter.spend(160);
		float i = (float) Math.floor(x), j = (float) Math.floor(z);
		float fx = x - i, fz = z - j;
		float ux = fx * fx * (3.0f - 2.0f * fx), uz = fz * fz * (3.0f - 2.0f * fz);
		int ii = (int) i, jj = (int) j;
		float a = fh21(ii, jj) + (fh21(ii + 1, jj) - fh21(ii, jj)) * ux;
		float b = fh21(ii, jj + 1) + (fh21(ii + 1, jj + 1) - fh21(ii, jj + 1)) * ux;
		return a + (b - a) * uz;
	}

	/**
	 * The Rust mod's fuel meter (meter.rs): the work a stage does, counted so the land's stage stops after about as much as a tick
	 * may spend. It is reset as each stage begins (the Rust resets it as each call into the mod does; the land's stage is one
	 * a tick), and the port counts what the Rust counts so the stages take the same share of the land each.
	 */
	static final class Meter {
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
	}
}
