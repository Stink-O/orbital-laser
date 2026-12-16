package dev.orbital.earthquake;

import static dev.orbital.earthquake.EqUtil.h;
import static dev.orbital.earthquake.EqUtil.rdiv;
import static dev.orbital.earthquake.EqUtil.u;

import java.util.Arrays;
import dev.orbital.util.RustMath;

/**
 * Each plate's motion for the Earthquake pass's waterfalls, worked out once a frame on the client (as client/warp/FoldRings does the
 * Fold's rings) instead of at every pixel: shaders/earthquake.wgsl's `eq_falls` called `eq_fall_plate` (up to seven lurches of
 * `eq_motion`, each two hashes, then `eq_offset`, `eq_rock_dir` and `eq_mid`) for each plate its ray's falls go with, and kept them
 * in a cache of eight a pixel (`pid`, `pls`: local memory on NVIDIA's OpenGL); all of it depends only on the plate, the strike's
 * table and its clock. The port's pass reads the answer from the table instead (tools/build_shader.py's [eq plates] step:
 * `eq_fall_now`), at word EQ_FP, EQ_FP_STRIDE words a plate: its motion `mo` (x, y, z, 0) and its rock `tl` (the rock's slope a block
 * across the fault's coordinates, x and y; the plate's middle, z and w).
 *
 * The arithmetic is the WGSL's, operation for operation in f32, from the same words the pass's `eq_cfg` reads (the table and the seed
 * param): WGSL's `round` rounds halves to even (Math.rint), its sin and cos are the card's (within a few units in the last place of
 * Java's). EqFallPlatesTest holds it to the card's own output of the original functions.
 */
public final class EqFallPlates {
	private EqFallPlates() {}

	/** Where the plates' rows start in the table: past every word the strike's own table holds (its last, EQE_CALVE's, end at 9120). */
	public static final int EQ_FP = 9216;
	public static final int EQ_FP_STRIDE = 8;
	public static final int EQ_FP_END = EQ_FP + EqPlates.EQ_PLATES * EQ_FP_STRIDE;
	static final float EQ_MAGIC = 5151.0f;
	static final float EQ_ROCK = 0.026f;
	static final float EQ_PI = 3.14159265f;

	/** The plates as the pass's `eq_cfg` makes them from its table and its seed param. */
	record Cfg(int seed, float reach, float pace, int[] fi, int slipQ, int heaveQ, boolean rest, int rider) {}

	static float w(int[] words, int i) {
		return i < words.length ? Float.intBitsToFloat(words[i]) : 0.0f;
	}

	static Cfg cfg(int[] words, float seedParam) {
		int[] fi = {(int) Math.rint(w(words, 1)), (int) Math.rint(w(words, 2))};
		return new Cfg(RustMath.u32(Math.max(seedParam, 0.0f) + 0.5f), w(words, 3), w(words, 4), fi, (int) Math.rint(w(words, 5)),
				(int) Math.rint(w(words, 6)), w(words, 7) > 0.5f, (int) Math.rint(w(words, 8)));
	}

	/**
	 * The plates' rows for clock `t` written into the strike's table (grown to hold them if it must; the words between its end and
	 * EQ_FP read 0, as words past its end did). Returns the table, the same array or a longer copy; unchanged while the table is not
	 * in (no EQ_MAGIC: the pass draws nothing then).
	 */
	public static int[] write(int[] words, float seedParam, float t) {
		if (words == null || words.length == 0 || Math.abs(w(words, 0) - EQ_MAGIC) >= 0.5f) {
			return words;
		}
		int[] out = words.length < EQ_FP_END ? Arrays.copyOf(words, EQ_FP_END) : words;
		Cfg c = cfg(words, seedParam);
		float[] r = new float[8];
		for (int i = 0; i < EqPlates.EQ_PLATES; i++) {
			plate(c, i, t, r);
			for (int k = 0; k < EQ_FP_STRIDE; k++) {
				out[EQ_FP + i * EQ_FP_STRIDE + k] = Float.floatToRawIntBits(r[k]);
			}
		}
		return out;
	}

	/** `eq_fall_plate(c, i, t)` into r: mo.x, mo.y, mo.z, 0, tl.x, tl.y, tl.z, tl.w. */
	static void plate(Cfg c, int i, float t, float[] r) {
		float[] m = motion(c, i, t);
		int[] o = offset(c, i);
		float k = (c.rest() ? 1.0f : EqPlates.EQ_OFF_SCALE) * m[0];
		r[0] = (float) o[0] * k;
		r[1] = (float) o[1] * k;
		r[2] = (float) o[2] * k;
		r[3] = 0.0f;
		float a = 6.2831853f * u(h(c.seed(), 90 + i, 0));
		r[4] = m[2] * (float) Math.cos(a);
		r[5] = m[2] * (float) Math.sin(a);
		float[] mid = mid(c, i);
		r[6] = mid[0];
		r[7] = mid[1];
	}

	/** `eq_mid`. */
	static float[] mid(Cfg c, int i) {
		float[] vm = {0.5f * EqPlates.EQ_UP_E1, 0.5f * (EqPlates.EQ_UP_E1 + EqPlates.EQ_UP_E2), 0.5f * (EqPlates.EQ_UP_E2 + EqPlates.EQ_UP_E3),
			0.5f * (EqPlates.EQ_UP_E3 + 1.0f), -0.5f * EqPlates.EQ_DN_E1, -0.5f * (EqPlates.EQ_DN_E1 + EqPlates.EQ_DN_E2), -0.5f * (EqPlates.EQ_DN_E2 + 1.0f)};
		int s = i % 3;
		float um = s != 1 ? (s == 2 ? 1.0f : -1.0f) * 0.5f * (EqPlates.EQ_SEG + EqPlates.EQ_CAP + 1.0f) : 0.0f;
		return new float[] {um * c.reach(), vm[i / 3] * c.reach()};
	}

	/** `eq_offset`. */
	static int[] offset(Cfg c, int i) {
		if (i < 0 || i >= EqPlates.EQ_PLATES) {
			return new int[3];
		}
		int b = i / 3;
		boolean up = b < 4;
		int rise = EqPlates.EQ_RISE[b];
		int away = EqPlates.EQ_AWAY[b];
		int along = up ? EqPlates.EQ_ALONG : -EqPlates.EQ_ALONG;
		if (i % 3 != 1) {
			rise = rdiv(rise, 2);
			away = rdiv(away, 2);
			along = along / 2;
		}
		int hh = h(c.seed(), 100 + i, 7);
		rise += Math.abs(rise) >= 20 ? Integer.remainderUnsigned(hh, 5) - 2 : Integer.remainderUnsigned(hh, 3) - 1;
		int aw = (up ? away : -away) * c.slipQ();
		int al = along * c.slipQ();
		int x = rdiv(al * c.fi()[0] - aw * c.fi()[1], 25600);
		int z = rdiv(al * c.fi()[1] + aw * c.fi()[0], 25600);
		return new int[] {x, rdiv(rise * c.heaveQ(), 100), z};
	}

	static int lurches(Cfg c) {
		return c.rest() ? EqPlates.EQ_K_HOME : 7;
	}

	/** `eq_lurch`: start, share, length, rock's way. */
	static float[] lurch(Cfg c, int i, int k) {
		int hk = h(c.seed(), 20, k);
		int a = EqPlates.EQ_UNITS[Integer.remainderUnsigned(hk, 12)];
		float rank = (float) Integer.remainderUnsigned(i * a + Integer.remainderUnsigned(hk >>> 8, 21), 21) - 10.0f;
		int hp = h(c.seed(), 22 + i, k);
		float t = EqPlates.EQ_BASE[k];
		float d = EqPlates.EQ_LONG[k];
		if (k == 0 || k == EqPlates.EQ_K_CLIMAX) {
			t = t + rank * 0.012f;
		} else {
			t = t + rank * 0.037f + (u(hp) - 0.5f) * 0.04f;
			d = d * (0.9f + 0.2f * (float) (hp & 255) / 255.0f);
		}
		float end = k >= EqPlates.EQ_K_HOME ? EqPlates.EQ_BACK_END : EqPlates.EQ_STILL;
		d = Math.min(d * c.pace(), end - 0.05f - t);
		return new float[] {t, EqPlates.EQ_SHARE[k], d, (hp & 256) == 0 ? 1.0f : -1.0f};
	}

	/** `eq_share`. */
	static float share(Cfg c, int i, float t) {
		if (!c.rest() && t >= EqPlates.EQ_BACK_END) {
			return 0.0f;
		}
		float s = 0.0f;
		int k0 = 0, k1 = EqPlates.EQ_K_HOME;
		if (t >= EqPlates.EQ_STILL) {
			s = 1.0f;
			k0 = EqPlates.EQ_K_HOME;
			k1 = lurches(c);
		}
		for (int k = k0; k < k1; k++) {
			float[] l = lurch(c, i, k);
			s = s + l[1] * EqPlates.easeK(k, (t - l[0]) / l[2]);
		}
		return s;
	}

	/** `eq_motion`: share, slip, rock. */
	static float[] motion(Cfg c, int i, float t) {
		if ((c.rest() && t >= EqPlates.EQ_STILL) || t >= EqPlates.EQ_BACK_END || t < EqPlates.EQ_HEAVE - 0.5f) {
			return new float[] {share(c, i, t), 0.0f, 0.0f};
		}
		float s = 0.0f, slip = 0.0f, a = 0.0f;
		int k0 = 0, k1 = EqPlates.EQ_K_HOME;
		if (t >= EqPlates.EQ_STILL) {
			s = 1.0f;
			k0 = EqPlates.EQ_K_HOME;
			k1 = lurches(c);
		}
		for (int k = k0; k < k1; k++) {
			float[] l = lurch(c, i, k);
			float uu = (t - l[0]) / l[2];
			s = s + l[1] * EqPlates.easeK(k, uu);
			if (uu > 0.0f && uu < 1.0f) {
				float b = (float) Math.sin(EQ_PI * uu);
				float m = b * b * Math.min(Math.abs(l[1]) / 0.15f, 1.0f);
				slip = slip + m;
				a = a + l[3] * m;
			}
		}
		// (the pass's eq_cfg: rider_k 1, no plate before)
		float rigid = Math.min(i == c.rider() ? 1.0f : 0.0f, 1.0f);
		float rock = EQ_ROCK * RustMath.clampF(a, -1.0f, 1.0f) * (1.0f - rigid);
		return new float[] {s, Math.min(slip, 1.0f), rock};
	}
}
