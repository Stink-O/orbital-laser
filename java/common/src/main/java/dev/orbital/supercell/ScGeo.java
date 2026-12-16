package dev.orbital.supercell;

import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.smooth;

import dev.orbital.supercell.ScVortex.Funnel;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The storm's timeline and its bolts, flickers and funnels, and the table the pass reads (storm.rs). Keep the SC_* here and
 * in supercell.wgsl in step.
 */
final class ScGeo {
	private ScGeo() {}

	// (the cloud formed by SC_FORMED; bolts from SC_STORM0 to SC_STORM1, waves from SC_WAVES, drawn in from SC_CONV, the finale)
	static final float SC_STORM0 = 4.0f;
	static final float SC_WAVES = 15.0f;
	static final float SC_CONV = 24.0f;
	static final float SC_STORM1 = 27.85f;
	static final float SC_FINALE = 29.0f;
	/** The most bolts over the storm (the table's room), the most striking at once, and how far out they strike before they draw in. */
	static final int SC_NB = 140;
	static final int SC_CAP = 5;
	static final double SC_REACH = 120.0;
	/** The flickers in the cloud (no bolt to the ground). */
	static final int SC_NK = 56;
	/** The table's layout: a header, the bolts, the funnels, the flickers, and per whole second the first bolt still to be seen. */
	static final int SC_B = 16;
	static final int SC_BW = 4;
	static final int SC_F = SC_B + SC_BW * SC_NB;
	static final int SC_NF = 3;
	static final int SC_K = 1024;
	static final int SC_I = SC_K + 3 * SC_NK;
	static final int SC_NI = 64;

	/** A bolt: when, and where off the middle. */
	record Bolt(float t, double x, double z) {}

	/** The finale's run-in, off SC_FINALE: when each crack of its sound's run-in is, and how many bolts strike on it. */
	static final float[] FIN_RUN_AT = {-1.072f, -0.854f, -0.698f, -0.561f, -0.463f, -0.38f, -0.316f, -0.255f, -0.215f, -0.19f};
	static final int[] FIN_RUN_N = {1, 1, 2, 1, 2, 2, 2, 3, 3, 3};
	static final int FIN_RUN_TOTAL = 20;

	/** How many bolts strike at once at `t`: one through the flurry, then more and more up to SC_CAP by SC_CONV. */
	static int atOnce(double t, double h) {
		double u = RustMath.clamp((t - SC_WAVES) / (double) (SC_CONV - SC_WAVES), 0.0, 1.0);
		double v = RustMath.round(1.0 + (SC_CAP - 1.0) * StrictMath.pow(u, 1.3) + 0.7 * (h - 0.5));
		return (int) RustMath.clamp(v, 1.0, (double) SC_CAP);
	}

	/** The gap after a wave struck at `t` to the next. */
	static double gap(double t, double h) {
		double s0 = SC_STORM0, sw = SC_WAVES, sc = SC_CONV, s1 = SC_STORM1;
		double g;
		if (t < sw) {
			g = 1.7 * StrictMath.pow(0.6 / 1.7, RustMath.clamp((t - s0) / (sw - s0), 0.0, 1.0));
		} else if (t < sc) {
			g = 0.6 + (0.45 - 0.6) * (t - sw) / (sc - sw);
		} else {
			g = 0.45 + (0.36 - 0.45) * RustMath.clamp((t - sc) / (s1 - sc), 0.0, 1.0);
		}
		return g * (0.75 + 0.5 * h);
	}

	/** How far out the bolts strike at `t`. */
	static double reach(double t) {
		double c = smooth(SC_CONV, SC_STORM1, t);
		return 12.0 + (SC_REACH - 12.0) * StrictMath.pow(1.0 - c, 1.4);
	}

	/** The bolts of strike `seed` (the player at `me`, off the middle), in the order they strike. Never within 10 blocks of the player. */
	static List<Bolt> bolts(int seed, double[] me) {
		List<Bolt> out = new ArrayList<>(SC_NB);
		double t = (double) SC_STORM0 + 0.4 * mh(0, seed, 0xb0);
		int w = 0;
		double end = (double) SC_STORM1 - 0.15;
		while (t <= end && out.size() < SC_NB - FIN_RUN_TOTAL) {
			int k = atOnce(t, mh(w, seed, 0xb4));
			double a0 = 2.0 * Math.PI * mh(w, seed, 0xb5);
			for (int j = 0; j < k; j++) {
				if (out.size() == SC_NB - FIN_RUN_TOTAL) {
					break;
				}
				int i = out.size();
				double tj = t + (j == 0 ? 0.0 : 0.02 + (0.12 - 0.08 * smooth(SC_CONV, SC_STORM1, t)) * mh(i, seed, 0xb3));
				double a = a0 + 2.0 * Math.PI * (j + 0.7 * mh(i, seed, 0xb1)) / k;
				double reach = reach(tj);
				double r = Math.min(14.0, 0.4 * reach) + (reach - Math.min(14.0, 0.4 * reach)) * StrictMath.pow(mh(i, seed, 0xb2), 0.75);
				double[] xz = away(StrictMath.cos(a) * r, StrictMath.sin(a) * r, me);
				out.add(new Bolt((float) tj, xz[0], xz[1]));
			}
			double next = t + gap(t, mh(w, seed, 0xb6));
			t = next > end && t < end - 0.24 ? end : next;
			w++;
		}
		// (the run-in: on each crack its bolts within a frame of each other, spread round the target, the feet drawn in)
		for (int k = 0; k < FIN_RUN_AT.length; k++) {
			double u = (double) k / (double) (FIN_RUN_AT.length - 1);
			double reach = 24.0 - 22.0 * StrictMath.pow(u, 0.8);
			double a0 = 2.0 * Math.PI * mh(k, seed, 0xe0);
			int n = FIN_RUN_N[k];
			for (int j = 0; j < n; j++) {
				int i = k * 3 + j;
				double a = a0 + 2.0 * Math.PI * (j + 0.6 * mh(i, seed, 0xe1)) / n;
				double r = reach * (0.55 + 0.45 * mh(i, seed, 0xe2));
				double[] xz = away(StrictMath.cos(a) * r, StrictMath.sin(a) * r, me);
				out.add(new Bolt(SC_FINALE + FIN_RUN_AT[k] + 0.006f * (float) j, xz[0], xz[1]));
			}
		}
		out.sort(Comparator.comparing(Bolt::t, Float::compare));
		return out;
	}

	private static double[] away(double x, double z, double[] me) {
		double d = StrictMath.hypot(x - me[0], z - me[1]);
		if (d < 10.0) {
			double k = 10.0 / Math.max(d, 0.1);
			return new double[] {me[0] + (x - me[0]) * k, me[1] + (z - me[1]) * k};
		}
		return new double[] {x, z};
	}

	/** The flickers in the cloud: (t, x, z) each, high in the cloud anywhere over the land. */
	static float[][] flickers(int seed) {
		float[][] out = new float[SC_NK][];
		for (int i = 0; i < SC_NK; i++) {
			double u = (i + mh(i, seed, 0xc0)) / SC_NK;
			double t = 2.5 + (double) (SC_FINALE - 3.0f) * StrictMath.pow(u, 0.7);
			double a = 2.0 * Math.PI * mh(i, seed, 0xc1);
			double r = 200.0 * Math.sqrt(mh(i, seed, 0xc2));
			out[i] = new float[] {(float) t, (float) (StrictMath.cos(a) * r), (float) (StrictMath.sin(a) * r)};
		}
		return out;
	}

	/** The funnels: SC_NF thin landspouts let down out of the wall cloud through the storm. */
	static List<Funnel> funnels(int seed) {
		double[] starts = {6.5, 10.5, 14.5};
		List<Funnel> out = new ArrayList<>();
		for (int k = 0; k < SC_NF; k++) {
			final int kk = k;
			java.util.function.IntToDoubleFunction r = j -> mh(kk * 7 + j, seed, 0xf0);
			double t0 = starts[k] + 1.2 * r.applyAsDouble(0);
			double len = 10.0 + 2.5 * r.applyAsDouble(1);
			double a = 2.0 * Math.PI * r.applyAsDouble(2);
			double d = 25.0 + 35.0 * r.applyAsDouble(3);
			double h0 = a + Math.PI / 2.0 - 0.35 + 0.3 * r.applyAsDouble(4);
			out.add(ScVortex.wander(seed, k, new double[] {StrictMath.cos(a) * d, StrictMath.sin(a) * d}, h0, 4.0 + 2.5 * r.applyAsDouble(5),
					t0, t0 + len, 100.0, 3.5 + 1.5 * r.applyAsDouble(6)));
		}
		return out;
	}

	private static int f(double v) {
		return Float.floatToRawIntBits((float) v);
	}

	/** The pass's table for strike `seed` (the player at `me`, off the middle), the ground under each bolt and funnel's track as `dy` says. */
	static int[] table(int seed, double[] me, ScVortex.Dy dy) {
		List<Bolt> bolts = bolts(seed, me);
		List<Funnel> funnels = funnels(seed);
		float[][] flick = flickers(seed);
		int[] w = new int[SC_I + SC_NI];
		w[0] = f(bolts.size());
		w[1] = Float.floatToRawIntBits(SC_FINALE);
		w[2] = f(funnels.size());
		w[3] = f(flick.length);
		Double d0 = dy.at(0.0, 0.0);
		w[4] = f(d0 == null ? 0.0 : d0);
		for (int i = 0; i < bolts.size(); i++) {
			Bolt b = bolts.get(i);
			int o = SC_B + SC_BW * i;
			w[o] = Float.floatToRawIntBits(b.t());
			w[o + 1] = f(b.x());
			w[o + 2] = f(b.z());
			Double d = dy.at(b.x(), b.z());
			w[o + 3] = f(d == null ? 0.0 : d);
		}
		for (int k = 0; k < funnels.size(); k++) {
			Funnel fu = funnels.get(k);
			double[] track = ScVortex.groundTrack(fu.path, dy);
			int[] words = ScVortex.vxWords(fu, track);
			System.arraycopy(words, 0, w, SC_F + ScVortex.VX_W * k, ScVortex.VX_W);
		}
		for (int i = 0; i < flick.length; i++) {
			w[SC_K + 3 * i] = Float.floatToRawIntBits(flick[i][0]);
			w[SC_K + 3 * i + 1] = Float.floatToRawIntBits(flick[i][1]);
			w[SC_K + 3 * i + 2] = Float.floatToRawIntBits(flick[i][2]);
		}
		// (for each whole second s, the first bolt struck after s - 1.1)
		for (int s = 0; s < SC_NI; s++) {
			int pos = bolts.size();
			for (int i = 0; i < bolts.size(); i++) {
				if (bolts.get(i).t() > (float) s - 1.1f) {
					pos = i;
					break;
				}
			}
			w[SC_I + s] = pos;
		}
		return w;
	}
}
