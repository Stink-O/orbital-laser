package dev.orbital.payload;

import static dev.orbital.util.RustMath.bits;
import static dev.orbital.payload.PlGeo.PL_HIT;
import static dev.orbital.payload.PlGeo.PL_SEEN;
import static dev.orbital.payload.PlGeo.TAU;
import static dev.orbital.payload.PlGeo.add;
import static dev.orbital.payload.PlGeo.len;
import static dev.orbital.util.RustMath.mh;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * What the Payload's pass reads (the original's `mod_data`), the Java side of payload.rs's `pl_table`, `pl_puffs`,
 * `pl_fragments`, `pl_debris_words` and the land heightfield (`pl_hf_*`). Keep the offsets in step with payload.wgsl.
 *
 * Words 0..16 the header, from PL_P the path (three words a sample), from PL_PF the billows (PL_PW words each), from PL_FR
 * the shed pieces (PL_FW each), from PL_HF the heightfield (8 header words, then a word a cell), from PL_DB the debris.
 */
public final class PlTable {
	private PlTable() {}

	/** The path's samples (the trail is drawn through them), from PL_SEEN to PL_HIT. */
	public static final int PL_N = 128;
	/** The column's billows. */
	public static final int PL_PUFFS = 18;
	/** The column's height (over the ground) as its rise slows, about 20 s after the strike. */
	public static final double PL_HC = 235.0;
	public static final int PL_P = 16;
	public static final int PL_PF = PL_P + 3 * PL_N;
	public static final int PL_PW = 8;
	public static final int PL_FR = 560;
	public static final int PL_FW = 12;
	public static final int PL_CHUNKS = 8;
	public static final int PL_SPARKS = 16;
	public static final int PL_DB = 10496;
	public static final int PL_DW = 10;
	public static final int PL_DEBRIS = 120;
	public static final int PL_HF = 1024;
	public static final int PL_HN = 96;

	/** The column's billows: (launch after the strike, rise time, share of the column's height, radius, x and z off its axis). */
	public static double[][] puffs(int seed) {
		double[][] out = new double[PL_PUFFS][];
		for (int i = 0; i < PL_PUFFS; i++) {
			final int ii = i;
			java.util.function.IntToDoubleFunction h = k -> mh(ii, seed, 0x5f0 + k);
			double t0, hf, rad;
			if (i < 5) {
				t0 = 0.1 + 0.35 * h.applyAsDouble(0);
				hf = 0.06 + 0.3 * (i / 5.0) + 0.06 * h.applyAsDouble(1);
				rad = 22.0 + 10.0 * h.applyAsDouble(2);
			} else if (i < 11) {
				t0 = 0.05 + 0.25 * h.applyAsDouble(0);
				hf = 0.4 + 0.34 * ((i - 5) / 6.0) + 0.06 * h.applyAsDouble(1);
				rad = 32.0 + 14.0 * h.applyAsDouble(2);
			} else {
				t0 = 0.0 + 0.12 * h.applyAsDouble(0);
				hf = 0.74 + 0.28 * ((i - 11) / 7.0) + 0.05 * h.applyAsDouble(1);
				rad = 50.0 + 18.0 * h.applyAsDouble(2);
			}
			double tau = 0.5 + 0.35 * h.applyAsDouble(3);
			double a = TAU * h.applyAsDouble(4);
			double off = rad * (0.2 + 0.55 * h.applyAsDouble(5)) * (i < 2 ? 1.1 : i < 5 ? 0.5 : 1.0);
			out[i] = new double[] {t0, tau, hf, rad, StrictMath.cos(a) * off, StrictMath.sin(a) * off};
		}
		return out;
	}

	/** The pieces shed as it comes in through the air (a few glowing chunks, a spray of sparks). */
	public static double[][] fragments(PlGeo g) {
		double[][] out = new double[PL_CHUNKS + PL_SPARKS][];
		java.util.function.DoubleFunction<double[]> vel = t -> {
			double[] a = g.pos(t - 0.02), b = g.pos(t + 0.02);
			return new double[] {(b[0] - a[0]) / 0.04, (b[1] - a[1]) / 0.04, (b[2] - a[2]) / 0.04};
		};
		for (int i = 0; i < PL_CHUNKS + PL_SPARKS; i++) {
			final int ii = i;
			java.util.function.IntToDoubleFunction h = k -> mh(ii, g.seed, 0x7a0 + k);
			boolean spark = i >= PL_CHUNKS;
			double hit = (double) PL_HIT;
			double t0 = spark ? hit - 3.5 + 3.3 * Math.sqrt(h.applyAsDouble(0))
					: hit - 6.5 + 5.8 * StrictMath.pow(h.applyAsDouble(0), 0.7);
			double[] p0 = g.pos(t0);
			double[] v = vel.apply(t0);
			double sp = Math.max(len(v), 1.0);
			double[] dir = {v[0] / sp, v[1] / sp, v[2] / sp};
			// (flung out across its path, a random way round it, a little up more often than down)
			double a = TAU * h.applyAsDouble(1);
			double[] up = Math.abs(dir[1]) > 0.95 ? new double[] {1, 0, 0} : new double[] {0, 1, 0};
			double[] s1 = {dir[1] * up[2] - dir[2] * up[1], dir[2] * up[0] - dir[0] * up[2], dir[0] * up[1] - dir[1] * up[0]};
			double l1 = Math.max(len(s1), 1e-9);
			s1 = new double[] {s1[0] / l1, s1[1] / l1, s1[2] / l1};
			double[] s2 = {dir[1] * s1[2] - dir[2] * s1[1], dir[2] * s1[0] - dir[0] * s1[2], dir[0] * s1[1] - dir[1] * s1[0]};
			double[] side = add(add(new double[3], s1, StrictMath.cos(a)), s2, StrictMath.sin(a));
			double kick = spark ? 40.0 + 110.0 * h.applyAsDouble(2) : 70.0 + 110.0 * h.applyAsDouble(2);
			double keep = spark ? 0.55 + 0.3 * h.applyAsDouble(3) : 0.35 + 0.35 * h.applyAsDouble(3);
			double[] v0 = add(add(new double[3], v, keep), side, kick);
			v0 = add(v0, new double[] {0.0, 1.0, 0.0}, spark ? 0.0 : 15.0 * h.applyAsDouble(4));
			double life = spark ? 0.35 + 0.6 * h.applyAsDouble(5) : 1.5 + 2.2 * h.applyAsDouble(5);
			double size = spark ? 0.25 + 0.35 * h.applyAsDouble(6) : 0.9 + 1.4 * h.applyAsDouble(6);
			double drag = spark ? 1.8 + 1.5 * h.applyAsDouble(7) : 0.35 + 0.5 * h.applyAsDouble(7);
			out[i] = new double[] {t0, life, size, spark ? 1.0 : 0.0, drag, p0[0], p0[1], p0[2], v0[0], v0[1], v0[2]};
		}
		return out;
	}

	/** What the pass reads (see PL_P): the header, the path, the billows and the shed pieces, 848 words. */
	public static int[] table(float seed, double[] me) {
		PlGeo g = new PlGeo(seed, me);
		float[] w = new float[PL_FR + (PL_CHUNKS + PL_SPARKS) * PL_FW];
		double dt = (double) (PL_HIT - PL_SEEN) / (double) (PL_N - 1);
		w[0] = PL_N;
		w[1] = PL_SEEN;
		w[2] = (float) dt;
		w[3] = (float) g.windX;
		w[4] = (float) g.windZ;
		w[5] = (float) PL_HC;
		w[6] = PL_PUFFS;
		for (int i = 0; i < PL_N; i++) {
			double[] p = g.pos((double) PL_SEEN + dt * i);
			for (int k = 0; k < 3; k++) {
				w[PL_P + 3 * i + k] = (float) p[k];
			}
		}
		double[][] pf = puffs(g.seed);
		for (int i = 0; i < pf.length; i++) {
			for (int k = 0; k < 6; k++) {
				w[PL_PF + PL_PW * i + k] = (float) pf[i][k];
			}
		}
		w[7] = PL_CHUNKS + PL_SPARKS;
		w[8] = PL_DEBRIS;
		double[][] fr = fragments(g);
		for (int i = 0; i < fr.length; i++) {
			for (int k = 0; k < 11; k++) {
				w[PL_FR + PL_FW * i + k] = (float) fr[i][k];
			}
		}
		return bits(w);
	}

	/** The debris the pass draws, worked out once (see PL_DB): `seed` is the shader seed as a u32. */
	public static int[] debrisWords(int seed) {
		float[] w = new float[PL_DEBRIS * PL_DW];
		double v = 343.0;
		for (int i = 0; i < PL_DEBRIS; i++) {
			final int ii = i;
			java.util.function.IntToDoubleFunction h = k -> mh(ii, seed, k);
			double ang = h.applyAsDouble(0x301) * TAU;
			double big = h.applyAsDouble(0x303);
			// (torn up all over the blast's middle, each as the blast reaches it: most thrown a few hundred blocks, a third far)
			double r0 = 6.0 + 40.0 * Math.sqrt(h.applyAsDouble(0x306));
			boolean far = h.applyAsDouble(0x307) < 0.35;
			double el = far ? 0.45 + 0.4 * h.applyAsDouble(0x302) : 0.35 + 0.85 * h.applyAsDouble(0x302);
			double sp = (far ? 90.0 + 45.0 * h.applyAsDouble(0x304) : 30.0 + 50.0 * StrictMath.pow(h.applyAsDouble(0x304), 0.7)) * (1.0 - 0.25 * big);
			double t0 = r0 / v + 0.12 * h.applyAsDouble(0x305);
			double[] row = {StrictMath.cos(ang), StrictMath.sin(ang), r0, StrictMath.cos(el) * sp, StrictMath.sin(el) * sp, t0,
				0.12 + 0.98 * big * big * big, StrictMath.exp(0.06 * t0), 3.0 + 6.0 * h.applyAsDouble(0x308), 0.0};
			for (int k = 0; k < row.length; k++) {
				w[PL_DW * i + k] = (float) row[k];
			}
		}
		return bits(w);
	}

	// ---- the land's shape round it, for the pass: the dust follows it ----

	/** How far the heightfield reaches round the target, for a player `dme` off. */
	public static double hfReach(double dme) {
		return Math.max(260.0, Math.min(1150.0, dme * 1.25 + 150.0));
	}

	/** Rust's `f64::round`: half away from zero. */
	private static double rustRound(double x) {
		double a = Math.abs(x);
		double r = Math.floor(a);
		if (a - r >= 0.5) {
			r += 1.0;
		}
		return x < 0 ? -r : r;
	}

	static int round(double x) {
		return (int) rustRound(x);
	}

	/** The columns the heightfield is read from, row by row (z then x), as x0, z0, x1, z1, ... */
	public static int[] hfColumns(int bx, int bz, double reach) {
		int n = PL_HN;
		double step = 2.0 * reach / (double) (n - 1);
		int[] xz = new int[2 * n * n];
		int j = 0;
		for (int k = 0; k < n; k++) {
			for (int i = 0; i < n; i++) {
				xz[j++] = bx + round(-reach + step * i);
				xz[j++] = bz + round(-reach + step * k);
			}
		}
		return xz;
	}

	/**
	 * The heightfield's ground (from the target's), from what the world gave (null where the land was not loaded: the mean of
	 * what was there), a trunk or a pillar caught in a cell put down to the ground round it.
	 */
	public static double[] hfGround(Double[] heights) {
		int n = PL_HN;
		double sum = 0.0, cnt = 0.0;
		for (Double h : heights) {
			if (h != null) {
				sum += h;
				cnt += 1.0;
			}
		}
		double guess = cnt > 0.0 ? sum / cnt : 0.0;
		double[] raw = new double[heights.length];
		for (int i = 0; i < raw.length; i++) {
			raw[i] = heights[i] == null ? guess : heights[i];
		}
		double[] h = raw.clone();
		for (int k = 1; k < n - 1; k++) {
			for (int i = 1; i < n - 1; i++) {
				int c = k * n + i;
				double[] v = {raw[c - 1], raw[c + 1], raw[c - n], raw[c + n]};
				Arrays.sort(v);
				double med = 0.5 * (v[1] + v[2]);
				if (raw[c] > med + 4.0) {
					h[c] = med;
				}
			}
		}
		return h;
	}

	/** How sheltered the cells of rows k0..k1 are from the blast by the land between (0 to 1). */
	public static double[] hfShelter(double[] h, double reach, int k0, int k1) {
		int n = PL_HN;
		double step = 2.0 * reach / (double) (n - 1);
		double[] out = new double[(k1 - k0) * n];
		for (int c = k0 * n; c < k1 * n; c++) {
			double x = -reach + step * (c % n), z = -reach + step * (c / n);
			double r = Math.hypot(x, z);
			if (r < 30.0) {
				out[c - k0 * n] = 0.0;
				continue;
			}
			double src = 8.0, dst = h[c] + 3.0;
			int steps = Math.max(2, Math.min(10, (int) (r / step)));
			double over = 0.0;
			for (int j = 1; j < steps; j++) {
				double f = (double) j / (double) steps;
				double px = x * f, pz = z * f;
				double fi = Math.max(0.0, Math.min((double) (n - 1), (px + reach) / step));
				double fk = Math.max(0.0, Math.min((double) (n - 1), (pz + reach) / step));
				int i = Math.min((int) fi, n - 2), k = Math.min((int) fk, n - 2);
				double u = fi - i, v = fk - k;
				int cc = k * n + i;
				double hh = (h[cc] * (1.0 - u) + h[cc + 1] * u) * (1.0 - v) + (h[cc + n] * (1.0 - u) + h[cc + n + 1] * u) * v;
				over = Math.max(over, hh - (src + (dst - src) * f));
			}
			double s = Math.max(0.0, Math.min(1.0, over / 14.0));
			out[c - k0 * n] = s * s * (3.0 - 2.0 * s);
		}
		return out;
	}

	/** The heightfield's words (from PL_HF): the header, then a word a cell, its height in the low 16 bits, its shelter in the next 8. */
	public static int[] hfPack(double[] h, List<Double> shelter, double reach) {
		double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
		for (double x : h) {
			lo = Math.min(lo, x);
			hi = Math.max(hi, x);
		}
		int[] w = new int[8 + Math.min(h.length, shelter.size())];
		w[0] = Float.floatToRawIntBits((float) PL_HN);
		w[1] = Float.floatToRawIntBits((float) reach);
		w[2] = Float.floatToRawIntBits((float) lo);
		w[3] = Float.floatToRawIntBits((float) hi);
		for (int c = 0; c < w.length - 8; c++) {
			int q = (int) Math.max(0.0, Math.min(65535.0, rustRound((h[c] + 512.0) * 8.0)));
			int b = (int) Math.max(0.0, Math.min(255.0, rustRound(shelter.get(c) * 255.0)));
			w[8 + c] = q | (b << 16);
		}
		return w;
	}

	/** All of the heightfield at once (tests): `heights` null where the land was not loaded. */
	public static int[] hfWords(Double[] heights, double reach) {
		double[] h = hfGround(heights);
		double[] s = hfShelter(h, reach, 0, PL_HN);
		List<Double> sl = new ArrayList<>();
		for (double x : s) {
			sl.add(x);
		}
		return hfPack(h, sl, reach);
	}
}
