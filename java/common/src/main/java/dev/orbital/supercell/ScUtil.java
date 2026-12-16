package dev.orbital.supercell;

import static dev.orbital.util.RustMath.mh;

/**
 * The Supercell's own helpers from storm.rs: weighted block lists (`Items`, `Rng::weighted`, `pick_at`, `chance`).
 * strike.rs's hashes, noise and Rust's number handling are {@code dev.orbital.util.RustMath}'s, `sound_from` {@code SoundMath}'s.
 */
final class ScUtil {
	private ScUtil() {}

	/** A weighted block list: names and f32 shares. */
	record Items(String[] names, float[] shares) {
		static Items of(Object... pairs) {
			String[] n = new String[pairs.length / 2];
			float[] w = new float[pairs.length / 2];
			for (int i = 0; i < n.length; i++) {
				n[i] = (String) pairs[2 * i];
				w[i] = (Float) pairs[2 * i + 1];
			}
			return new Items(n, w);
		}

		float total() {
			float t = 0f;
			for (float w : shares) {
				t += w;
			}
			return t;
		}
	}

	/** strike.rs's `Rng::weighted`. */
	static String weighted(dev.orbital.Rng rng, Items items) {
		float r = (float) rng.next() * items.total();
		for (int i = 0; i < items.names.length; i++) {
			if (r < items.shares[i]) {
				return items.names[i];
			}
			r -= items.shares[i];
		}
		return items.names[items.names.length - 1];
	}

	/** storm.rs's `pick_at`: a column's own pick of `items`, from its own hash. */
	static String pickAt(Items items, int x, int z, int seed, int k) {
		float r = (float) mh(x * 73_856_093 ^ z * 19_349_663, seed, k) * items.total();
		for (int i = 0; i < items.names.length; i++) {
			if (r < items.shares[i]) {
				return items.names[i];
			}
			r -= items.shares[i];
		}
		return items.names[items.names.length - 1];
	}

	/** storm.rs's `chance`. */
	static double chance(int x, int z, int seed, int k) {
		return mh(x * 73_856_093 ^ z * 19_349_663, seed, k);
	}
}
