package dev.orbital.sinkhole;

import static dev.orbital.sinkhole.ShLand.SH_MAT;
import static dev.orbital.util.RustMath.mh;

/**
 * What the pass reads of the sinkhole (sinkhole.rs's `sh_table` and `sh_spurts`; the Table act, sent on the tick after it
 * starts): the rim, the rings and the slabs. The slabs' ground and the waterfalls come later, as the world says where the ground is
 * (`ShPlan.heights`), the land's columns from SH_GRID as it is read (`ShLand`).
 *
 * Words 0..8: the slabs' count, the rings' count, the rim's four phases; from SH_RG the rings (SH_RW words each: inner radius,
 * wobble phase, sectors, first sector's angle, first slab); from SH_WF the waterfalls (the count, then four words each from
 * SH_WF + 4: angle, half-width in radians, the water's top over the target's ground, when it pours); from SH_SB the slabs, SH_SW
 * words each: th0, th1, rin0, rin1, rout0, rout1, when it lets go, its ground's height over the target's and its slope along x and
 * z, thick, g, alpha, twist, drift, whether its land was read (1), grow_in, grow_out, and once its land is read the columns it
 * covers in the land's square (lowest x and z, highest x and z) and how low its underside and how high what stands on it reach.
 * From SH_MAT the materials, and from SH_GRID the land's columns.
 */
final class ShTable {
	private ShTable() {}

	static final int SH_RG = 8;
	static final int SH_RW = 5;
	static final int SH_WF = 64;
	static final int SH_NWF = 6;
	static final int SH_SB = 96;
	static final int SH_SW = 24;

	/** The table: SH_MAT words of the layout, then the materials. */
	static int[] table(float seed) {
		ShGeo g = ShGeo.shared(seed);
		float[] w = new float[SH_MAT];
		w[0] = (float) g.slabs.size();
		w[1] = (float) g.rings.size();
		for (int i = 0; i < 4; i++) {
			w[2 + i] = (float) g.ph[i];
		}
		for (int j = 0; j < g.rings.size(); j++) {
			ShGeo.Ring r = g.rings.get(j);
			int b = SH_RG + j * SH_RW;
			w[b] = (float) r.b();
			w[b + 1] = (float) r.q();
			w[b + 2] = (float) r.n();
			w[b + 3] = (float) r.th0();
			w[b + 4] = (float) r.off();
		}
		for (int k = 0; k < g.slabs.size(); k++) {
			ShGeo.Slab s = g.slabs.get(k);
			int b = SH_SB + k * SH_SW;
			double[] gr = g.grows(k);
			double[] v = {s.th0(), s.th1(), s.rin0(), s.rin1(), s.rout0(), s.rout1(), (double) s.t(), 0.0, 0.0, 0.0, s.thick(), s.g(),
				s.alpha(), s.twist(), s.drift(), 0.0, gr[0], gr[1]};
			for (int i = 0; i < v.length; i++) {
				w[b + i] = (float) v[i];
			}
		}
		int[] mats = ShMats.matWords();
		int[] out = new int[SH_MAT + mats.length];
		for (int i = 0; i < SH_MAT; i++) {
			out[i] = Float.floatToRawIntBits(w[i]);
		}
		System.arraycopy(mats, 0, out, SH_MAT, mats.length);
		return out;
	}

	/**
	 * The cracks' spurts (shaders/sinkhole.wgsl's sh_crack_at mirrors them): when each sets off, and how far out it has run when it
	 * stops, over SH_SPURT. They race out from the middle in fits and starts, stalling between.
	 */
	static final int SH_SPURTS = 10;
	static final float SH_SPURT = 0.2f;

	/** {when, how far} of each spurt. */
	static double[][] spurts(int seed) {
		double[][] out = new double[SH_SPURTS][];
		for (int i = 0; i < SH_SPURTS; i++) {
			double t = 1.0 + 6.4 * ((double) i + 0.15 + 0.7 * mh(i, seed, 0x7c0)) / (double) SH_SPURTS;
			double r = ShGeo.SH_R * 1.3 * StrictMath.pow((double) (i + 1) / (double) SH_SPURTS, 0.85);
			out[i] = new double[] {(double) (float) t, r};
		}
		return out;
	}
}
