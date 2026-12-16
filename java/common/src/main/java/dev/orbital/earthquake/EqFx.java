package dev.orbital.earthquake;

/**
 * The Earthquake's dust in the air (strike/eq_fx.rs): the words its pass (shaders/earthquake_dust.wgsl) reads besides the table's head
 * and jolts. From word `EQ_FX`: for each plate `EQ_FX_STRIDE` words, its whole-block offset (x, y, z), how many lurches it has, then
 * each lurch's start and length.
 */
final class EqFx {
	private EqFx() {}

	static final int EQ_FX = 64;
	static final int EQ_FX_STRIDE = 20;
	private static final int EQ_FX_LURCHES = 8;

	/** The table's words (floats, `n` of them so far) padded out to EQ_FX, then the plates' blocks: the whole table. */
	static float[] extend(float[] w, EqPlates pl) {
		float[] out = new float[EQ_FX + EqPlates.EQ_PLATES * EQ_FX_STRIDE];
		System.arraycopy(w, 0, out, 0, Math.min(w.length, EQ_FX));
		int n = pl.lurchN();
		for (int i = 0; i < EqPlates.EQ_PLATES; i++) {
			int[] o = pl.offset(i);
			int b = EQ_FX + i * EQ_FX_STRIDE;
			out[b] = o[0];
			out[b + 1] = o[1];
			out[b + 2] = o[2];
			out[b + 3] = n;
			for (int k = 0; k < Math.min(n, EQ_FX_LURCHES); k++) {
				EqPlates.Lurch l = pl.lurch(i, k);
				out[b + 4 + 2 * k] = l.t();
				out[b + 5 + 2 * k] = l.d();
			}
		}
		return out;
	}
}
