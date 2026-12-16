package dev.orbital.skybreak;

/**
 * Each fragment of the Sky Breaks' shattered middle's reach from its middle, worked out on the client from the table's own words and
 * written into a part of the table the pass never reads otherwise (SB_FBND: the land's heights end at 5416, the island's words start
 * at 12288), for the pass's test that skips a fragment whose ball the view ray does not cross (tools/build_shader.py's [sb bound]).
 * Before it, every pixel tested every falling fragment's prism (sb_poly: nine table reads and up to four edges each, forty fragments):
 * ~20 of the join's ~30 ms at 10 s in the playtest set-up. The ball holds the whole prism (its corners at their farthest, half its thickness
 * up and down) with a margin, so no fragment a ray meets is skipped: the same picture (java/docs/round-2026-12-01-port/lite.md).
 * A word of 0 (not yet written) skips nothing.
 */
public final class SbFragBounds {
	private SbFragBounds() {}

	/** Where the bounds are: one word a fragment, its reach in its own units (the pass scales it by the fragment's size). */
	public static final int SB_FBND = 5504;
	public static final int SB_FBND_END = SB_FBND + SbMesh.SB_NF;
	/** The fragments' thickness (skybreak.wgsl's SB_FTH). */
	static final float SB_FTH = 4.0f;

	/**
	 * Writes each fragment's reach at SB_FBND into the table, once it is long enough to hold them (its length, which the pass reads,
	 * is never changed); true if a word changed.
	 */
	public static boolean write(int[] words) {
		if (words == null || words.length < SB_FBND_END) {
			return false;
		}
		boolean changed = false;
		int nf = (int) Float.intBitsToFloat(words[1]);
		int[] out = words;
		for (int f = 0; f < SbMesh.SB_NF; f++) {
			int v = 0;
			if (f < nf) {
				int b = SbMesh.SB_FR + f * SbMesh.SB_FW;
				int n = Math.min((int) Float.intBitsToFloat(words[b + 8]), 4);
				double r2 = 0.0;
				for (int k = 0; k < n; k++) {
					double x = Float.intBitsToFloat(words[b + 2 * k]), z = Float.intBitsToFloat(words[b + 2 * k + 1]);
					r2 = Math.max(r2, x * x + z * z);
				}
				// (the farthest corner and half the thickness, with a margin for the card's rounding)
				v = Float.floatToRawIntBits((float) (Math.sqrt(r2 + 0.25 * SB_FTH * SB_FTH) * 1.01 + 0.1));
			}
			if (out[SB_FBND + f] != v) {
				out[SB_FBND + f] = v;
				changed = true;
			}
		}
		return changed;
	}
}
