package dev.orbital.rod;

import static dev.orbital.util.RustMath.bits;
import static dev.orbital.rod.RdGeo.RD_HIT;
import static dev.orbital.rod.RdGeo.RD_SEEN;
import static dev.orbital.rod.RdGeo.TAU;
import static dev.orbital.util.RustMath.mh;

/**
 * What the Rod's pass reads (the original's `mod_data`), the Java side of rod.rs's `rd_table`, `rd_debris_words` and the
 * heightfield's reach. The heightfield's own steps are the Payload's (`PlTable.hfColumns/hfGround/hfShelter/hfPack`: the same code
 * in rod.rs, with RD_HN 96 as PL_HN). Keep the offsets in step with rod.wgsl.
 *
 * Words 0..16 the header (samples, first sample's time, their spacing, the wind's x and z, the column's height, 0, 0, the debris'
 * count), from RD_P the path (three words a sample), from RD_HF the heightfield, from RD_DB the debris.
 */
public final class RdTable {
	private RdTable() {}

	/** The path's samples (the trail is drawn through them), from RD_SEEN to RD_HIT. */
	public static final int RD_N = 128;
	/** The column of dust's height (the pass's own rise curve tops out about here). */
	public static final double RD_HC = 300.0;
	public static final int RD_P = 16;
	public static final int RD_FR = 560;
	public static final int RD_DB = 10496;
	public static final int RD_DW = 10;
	public static final int RD_DEBRIS = 256;
	public static final int RD_HF = 1024;
	public static final int RD_HN = 96;

	/** What the pass reads (see RD_P): the header and the path. */
	public static int[] table(float seed, double[] me) {
		RdGeo g = new RdGeo(seed, me);
		float[] w = new float[RD_FR];
		double dt = (double) (RD_HIT - RD_SEEN) / (double) (RD_N - 1);
		w[0] = RD_N;
		w[1] = RD_SEEN;
		w[2] = (float) dt;
		w[3] = (float) g.wind[0];
		w[4] = (float) g.wind[1];
		w[5] = (float) RD_HC;
		for (int i = 0; i < RD_N; i++) {
			double[] p = g.pos((double) RD_SEEN + dt * i);
			for (int k = 0; k < 3; k++) {
				w[RD_P + 3 * i + k] = (float) p[k];
			}
		}
		w[8] = RD_DEBRIS;
		return bits(w);
	}

	/** The debris the pass draws, worked out once (see RD_DB): `seed` is the shader seed as a u32. */
	public static int[] debrisWords(int seed) {
		float[] w = new float[RD_DEBRIS * RD_DW];
		for (int i = 0; i < RD_DEBRIS; i++) {
			final int ii = i;
			java.util.function.IntToDoubleFunction h = k -> mh(ii, seed, k);
			double ang = h.applyAsDouble(0x301) * TAU;
			double big = h.applyAsDouble(0x303);
			// (thrown up out of the crater in a steep cone, most of it high, a few low and far; the big ones slower)
			double r0 = 3.0 + 50.0 * Math.sqrt(h.applyAsDouble(0x306));
			boolean low = h.applyAsDouble(0x307) < 0.22;
			double el = low ? 0.45 + 0.35 * h.applyAsDouble(0x302) : 1.0 + 0.42 * h.applyAsDouble(0x302);
			double sp = (low ? 70.0 + 60.0 * h.applyAsDouble(0x304) : 45.0 + 70.0 * StrictMath.pow(h.applyAsDouble(0x304), 0.8))
					* (1.0 - 0.3 * big);
			double t0 = r0 / 1500.0 + 0.3 * h.applyAsDouble(0x305) * h.applyAsDouble(0x305);
			double[] row = {StrictMath.cos(ang), StrictMath.sin(ang), r0, StrictMath.cos(el) * sp, StrictMath.sin(el) * sp, t0,
				0.2 + 1.4 * big * big * big, StrictMath.exp(0.06 * t0), 3.0 + 6.0 * h.applyAsDouble(0x308), 0.0};
			for (int k = 0; k < row.length; k++) {
				w[RD_DW * i + k] = (float) row[k];
			}
		}
		return bits(w);
	}

	/** How far the heightfield reaches round the target, for a player `dme` off. */
	public static double hfReach(double dme) {
		return Math.max(450.0, Math.min(1600.0, dme * 1.25 + 250.0));
	}
}
