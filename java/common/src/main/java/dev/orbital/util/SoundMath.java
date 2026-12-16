package dev.orbital.util;

/**
 * strike.rs's sound and jolt helpers every laser shares: how late a sound reaches the player and from how far (`sound_from`),
 * where along a line a long sound is played for an ear (`sound_from_line`, `SOUND_LEAN`), how much of a file is heard at a
 * distance (`band_weight`), and how much of a blast's jolt reaches the player (`falloff`). Until 2026-12-04 these lived in the
 * Earthquake's `EqUtil` (used by `StrikeViewers` for every laser's sound along a line) and in six lasers' `XxUtil`s.
 *
 * <p>Rust: {@code mod/src/strike.rs} (`sound_from`, `sound_from_line`, `band_weight`, `falloff`, `SOUND_LEAN`). Callers:
 * `StrikeViewers.soundFrom` (every `Plan.SoundFrom` event), `earthquake/EqHand`, `Plan.falloff`, and the lasers' plans.
 * Checked by `RustMathTest` (the old copies against these, and their outputs held to digests).
 */
public final class SoundMath {
	private SoundMath() {}

	/** How fast sound goes through the air, blocks a second (strike.rs's 343.0). */
	public static final double V_AIR = 343.0;

	/** strike.rs's SOUND_LEAN: how far toward a line's middle a sound along it is leant, blocks. */
	public static final double SOUND_LEAN = 60.0;

	/**
	 * strike.rs's `sound_from`: {seconds a sound takes to reach `me` from p (343 blocks a second, rounded to f32 as the Rust's
	 * is), how far it is}.
	 */
	public static double[] soundFrom(double[] p, double[] me) {
		double d = Math.sqrt((p[0] - me[0]) * (p[0] - me[0]) + (p[1] - me[1]) * (p[1] - me[1]) + (p[2] - me[2]) * (p[2] - me[2]));
		return new double[] {(float) (d / V_AIR), d};
	}

	/**
	 * strike.rs's `sound_from_line`: where on the line a..b a sound is played for an ear at `ear` (the nearest point, leant a little
	 * toward the line's middle), and how far the nearest point is: {x, y, z, d}.
	 */
	public static double[] soundFromLine(double[] ear, double[] a, double[] b) {
		double[] ab = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
		double l2 = ab[0] * ab[0] + ab[1] * ab[1] + ab[2] * ab[2];
		double k = l2 > 1e-9
				? RustMath.clamp(((ear[0] - a[0]) * ab[0] + (ear[1] - a[1]) * ab[1] + (ear[2] - a[2]) * ab[2]) / l2, 0.0, 1.0)
				: 0.0;
		double[] n = {a[0] + ab[0] * k, a[1] + ab[1] * k, a[2] + ab[2] * k};
		double d = Math.sqrt(Math.pow(n[0] - ear[0], 2) + Math.pow(n[1] - ear[1], 2) + Math.pow(n[2] - ear[2], 2));
		if (l2 > 1e-9) {
			k = k + Math.min(SOUND_LEAN / Math.sqrt(l2), Math.abs(0.5 - k)) * Math.signum(0.5 - k);
		}
		return new double[] {a[0] + ab[0] * k, a[1] + ab[1] * k, a[2] + ab[2] * k, d};
	}

	/**
	 * strike.rs's `band_weight`: how much of a file is heard `d` blocks from where it is made. `band` is {fade in from, full at,
	 * fade out from, gone at}; an empty fade (to not over from) is no fade.
	 */
	public static float bandWeight(float[] band, double d) {
		double fadeIn = band[1] > band[0] ? Math.sin(bandS(band[0], band[1], d)) : 1.0;
		double fadeOut = band[3] > band[2] ? Math.cos(bandS(band[2], band[3], d)) : 1.0;
		return (float) (fadeIn * fadeOut);
	}

	private static double bandS(float a, float b, double d) {
		double t = RustMath.clamp((d - a) / (double) (b - a), 0.0, 1.0);
		return t * t * (3.0 - 2.0 * t) * (Math.PI / 2.0);
	}

	/** strike.rs's `falloff`: how much of a blast's jolt (a shake, a shove) reaches the player d blocks off. */
	public static float falloff(double d) {
		return (float) Math.min(1.4 / (1.0 + d / 100.0), 1.0);
	}
}
