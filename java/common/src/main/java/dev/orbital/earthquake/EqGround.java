package dev.orbital.earthquake;

import dev.orbital.Plan;
import java.util.Arrays;
import dev.orbital.util.RustMath;

/**
 * The land's own heights under the Earthquake's dust (strike/eq_ground.rs): a grid over the box the dust is marched in, in the
 * fault's own frame, asked of the world as the strike fires (a survey: the ground under leaves, the water's top where it stands) and
 * given to the pass once answered (`take`, from word `EQ_H`: 1, u's two ends, the lowest and the highest height, three spare, then
 * `EQ_HU` x `EQ_HV` heights over the target's level, a row a v). Kept for the walk too (`height`: how high over the land a flier is).
 * One strike's at a time, as the Rust's thread-locals.
 */
public final class EqGround {
	private EqGround() {}

	public static final int EQ_H = 512;
	public static final int EQ_HU = 64;
	public static final int EQ_HV = 56;
	public static final float EQ_HALF_V = 250.0f;
	private static final float SPAN = 120.0f;
	private static final float BY = 12.0f;

	private record Wait(int tag, int[] xz, EqPlates pl) {}

	private record Kept(EqPlates pl, float[] h) {}

	private static volatile Wait wait;
	private static volatile Kept kept;

	private static float[] ends(EqPlates pl) {
		float u0 = (EqPlates.EQ_CAP + 1.07f) * pl.reach + 24.0f;
		return new float[] {-u0, Math.max(u0, pl.crackEnd + 24.0f)};
	}

	/** The grid's columns, a row a v: x0, z0, x1, z1, ... */
	static int[] columns(EqPlates pl) {
		float[] e = ends(pl);
		int[] xz = new int[2 * EQ_HU * EQ_HV];
		int k = 0;
		for (int j = 0; j < EQ_HV; j++) {
			for (int i = 0; i < EQ_HU; i++) {
				float u = e[0] + (e[1] - e[0]) * (float) i / (float) (EQ_HU - 1);
				float v = -EQ_HALF_V + 2.0f * EQ_HALF_V * (float) j / (float) (EQ_HV - 1);
				double[] w = pl.worldOf(u, v);
				xz[k++] = (int) Math.floor(w[0]);
				xz[k++] = (int) Math.floor(w[1]);
			}
		}
		return xz;
	}

	/** The grid as the pass takes it: what was not answered the mean of what was, each point the median of it and its neighbours. */
	private static float[] smooth(float[] raw) {
		float sum = 0.0f;
		int n = 0;
		for (float h : raw) {
			if (!Float.isNaN(h)) {
				sum += h;
				n++;
			}
		}
		float mean = n > 0 ? sum / (float) n : 0.0f;
		float[] out = new float[raw.length];
		float[] near = new float[9];
		for (int j = 0; j < EQ_HV; j++) {
			for (int i = 0; i < EQ_HU; i++) {
				int k = 0;
				for (int b = Math.max(j - 1, 0); b <= Math.min(j + 1, EQ_HV - 1); b++) {
					for (int a = Math.max(i - 1, 0); a <= Math.min(i + 1, EQ_HU - 1); a++) {
						float h = raw[b * EQ_HU + a];
						near[k++] = RustMath.clampF(Float.isNaN(h) ? mean : h, -SPAN, SPAN);
					}
				}
				float[] s = Arrays.copyOf(near, k);
				Arrays.sort(s);
				out[j * EQ_HU + i] = s[k / 2];
			}
		}
		return out;
	}

	private static int[] wordsOf(EqPlates pl, float[] h) {
		float[] e = ends(pl);
		float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
		for (float v : h) {
			min = Math.min(min, v);
			max = Math.max(max, v);
		}
		float[] head = {1.0f, e[0], e[1], min, max, 0.0f, 0.0f, 0.0f};
		int[] w = new int[head.length + h.length];
		for (int i = 0; i < head.length; i++) {
			w[i] = Float.floatToRawIntBits(head[i]);
		}
		for (int i = 0; i < h.length; i++) {
			w[head.length + i] = Float.floatToRawIntBits(h[i]);
		}
		return w;
	}

	/** `eq_ground`: the grid asked of the world at 0.1 s (the land's store watches the answer too). */
	static void ground(Plan p, EqPlates pl) {
		int[] xz = columns(pl);
		int tag = EqLandGround.survey(p, 0.1f, xz);
		wait = new Wait(tag, xz, pl);
		kept = null;
	}

	/** `eq_ground_take`: once the world has answered, the pass's words from EQ_H (null: not yet, or never). Server tick. */
	public static int[] take(float now) {
		Wait w = wait;
		if (w == null) {
			return null;
		}
		if (!EqLandGround.ready(w.tag())) {
			if (now > BY) {
				wait = null;
			}
			return null;
		}
		wait = null;
		int gy = w.pl().block[1] + 1;
		float[] raw = new float[w.xz().length / 2];
		for (int i = 0; i < raw.length; i++) {
			int x = w.xz()[2 * i], z = w.xz()[2 * i + 1];
			int g = EqLandGround.at(x, z);
			int wet = EqLandGround.water(x, z);
			raw[i] = g == Integer.MIN_VALUE ? Float.NaN : (float) (g + (wet == Integer.MIN_VALUE ? 0 : wet) - gy);
		}
		float[] h = smooth(raw);
		kept = new Kept(w.pl(), h);
		return wordsOf(w.pl(), h);
	}

	/** Forgotten (the strike over). */
	public static void clear() {
		wait = null;
		kept = null;
	}

	/** `eq_ground_height`: the land's height at the world's (x, z) as the grid has it (NaN until the world has answered). */
	public static double height(double x, double z) {
		Kept k = kept;
		if (k == null) {
			return Double.NaN;
		}
		EqPlates pl = k.pl();
		float[] f = pl.fdir;
		float[] e = ends(pl);
		float px = (float) (x - pl.block[0]), pz = (float) (z - pl.block[2]);
		float u = px * f[0] + pz * f[1] - pl.shift[0];
		float v = -px * f[1] + pz * f[0] - pl.shift[1];
		float gi = RustMath.clampF((u - e[0]) / (e[1] - e[0]) * (float) (EQ_HU - 1), 0.0f, (float) (EQ_HU - 1));
		float gj = RustMath.clampF((v + EQ_HALF_V) / (2.0f * EQ_HALF_V) * (float) (EQ_HV - 1), 0.0f, (float) (EQ_HV - 1));
		int i = Math.min((int) gi, EQ_HU - 2), j = Math.min((int) gj, EQ_HV - 2);
		float a = gi - i, b = gj - j;
		float[] hh = k.h();
		float h = (hh[j * EQ_HU + i] * (1.0f - a) + hh[j * EQ_HU + i + 1] * a) * (1.0f - b) + (hh[(j + 1) * EQ_HU + i] * (1.0f - a) + hh[(j + 1) * EQ_HU + i + 1] * a) * b;
		return (double) h + (double) (pl.block[1] + 1);
	}
}
