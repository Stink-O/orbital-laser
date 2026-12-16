package dev.orbital.sinkhole;

import dev.orbital.util.RustMath;
import java.util.ArrayList;
import java.util.List;

/**
 * The Sinkhole's own helpers: Rust's `{}` of a double, a sound's distance and delay as sinkhole.rs works them, and
 * `pk_cells` as (x0, z0) pairs. strike.rs's hashes, noise, `pk_load_rows` and Rust's number handling are
 * {@code dev.orbital.util.RustMath}'s.
 */
final class ShUtil {
	private ShUtil() {}

	/** Rust's `{}` of a double that is a whole number or not (12 for 12.0, else the shortest text that reads back). */
	static String num(double v) {
		if (v == Math.rint(v) && Math.abs(v) < 1e15) {
			return Long.toString((long) v);
		}
		return Double.toString(v);
	}

	/** strike.rs's `sound_from`'s second half: how far `p` is from `me`. */
	static double dist(double[] p, double[] me) {
		return Math.sqrt(Math.pow(p[0] - me[0], 2) + Math.pow(p[1] - me[1], 2) + Math.pow(p[2] - me[2], 2));
	}

	/** Seconds a sound takes to reach the player at `me` from `p` (about 343 blocks a second). */
	static float soundDelay(double[] p, double[] me) {
		return (float) (dist(p, me) / 343.0);
	}

	/** strike.rs's `pk_cells`: the chunks (x0, z0 of each) within r of the point's x and z, nearest first. */
	static List<int[]> cells(double px, double pz, double r) {
		List<int[]> out = new ArrayList<>();
		for (double[] c : RustMath.pkCells(px, pz, r)) {
			out.add(new int[] {(int) c[0], (int) c[1]});
		}
		return out;
	}
}
