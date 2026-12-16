package dev.orbital.downfall;

/**
 * The Downfall's own helper: strike.rs's `ms_half_w`. strike.rs's hashes, noise and Rust's number handling are
 * {@code dev.orbital.util.RustMath}'s.
 */
final class DfUtil {
	private DfUtil() {}

	/** strike.rs's `ms_half_w`: the hull's half-width at `x` along it. */
	static double halfW(double x) {
		double sponson = 32.0 * ((Math.abs(x + 150.0) <= 70.0 ? 1.0 : 0.0) + (Math.abs(x - 130.0) <= 70.0 ? 1.0 : 0.0));
		return Math.min(250.0 + sponson, 250.0 - 180.0 * (x - 340.0) / 220.0);
	}
}
