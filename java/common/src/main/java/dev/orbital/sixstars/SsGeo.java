package dev.orbital.sixstars;

import dev.orbital.util.RustMath;
import static dev.orbital.util.RustMath.smooth01;
import static dev.orbital.util.RustMath.bits;
import static dev.orbital.util.RustMath.mh;

import dev.orbital.payload.PlTable;
import java.util.List;

/**
 * Where the star is, and the table its pass reads: the Java side of sixstars.rs's clock (`SS_*`), `SsGeo`, `ss_puffs`,
 * `ss_fragments`, `ss_table`, `ss_debris_words` and the heightfield (`ss_hf_*`: the Payload's columns, ground and packing, its own
 * shelter). Keep the offsets in step with sixstars.wgsl (its PL_* and SS_*).
 */
public final class SsGeo {
	static final double TAU = 2.0 * Math.PI;

	// ---- the clock (sixstars.wgsl's SS_* mirror every one) ----
	public static final float SS_HUD = 0.3f;
	public static final float[] SS_STARS = {1.2f, 2.35f, 3.5f, 4.65f, 5.8f, 6.95f};
	public static final float SS_PEEL = 8.2f;
	public static final float SS_STATION = 11.2f;
	public static final float SS_DROP = 11.8f;
	public static final float SS_HIT = SsShape.HIT;
	public static final float SS_PLOUGH = SsShape.PLOUGH;

	/** The falling star: its points' radius and its thickness at the middle; where it hangs (SS_H over the ground, SS_BACK beyond). */
	static final double SS_R = SsShape.R, SS_THICK = 22.0, SS_H = 520.0, SS_BACK = 140.0;

	// ---- the table ----
	public static final int SS_N = 128;
	public static final int SS_P = 24;
	public static final int SS_PF = 416;
	public static final int SS_PW = 8;
	public static final int SS_PUFFS = 18;
	public static final int SS_FR = 560;
	public static final int SS_FW = 12;
	public static final int SS_CHUNKS = 20;
	public static final int SS_SPARKS = 12;
	public static final double SS_HC = 340.0;
	public static final float SS_MAGIC = 6006.0f;
	public static final int SS_DB = 12288;
	public static final int SS_DW = 10;
	public static final int SS_DEBRIS = 120;
	public static final int SS_HF = 2048;
	public static final int SS_HN = 96;

	/** The shader seed as a u32 hash seed (Rust's saturating `f32 as u32`). */
	public final int seed;
	/** Away from the player, level (unit, x and z). */
	final double[] away;
	public final double yaw;
	/** The wind (blocks a second, x and z). */
	public final double[] wind;
	/** The sunset's sun's bearing (radians), off to one side of the target as the player looks. */
	public final double sun;

	/** `me`: the player from the target's ground point. */
	public SsGeo(float shaderSeed, double[] me) {
		int sd = RustMath.u32(shaderSeed);
		this.seed = sd;
		double d = Math.hypot(me[0], me[2]);
		if (d > 8.0) {
			away = new double[] {-me[0] / d, -me[2] / d};
		} else {
			double a = TAU * mh(1, sd, 0x5a5);
			away = new double[] {Math.cos(a), Math.sin(a)};
		}
		yaw = Math.atan2(away[1], away[0]);
		double wa = TAU * mh(9, sd, 0x5a5);
		double ws = 2.0 + 2.5 * mh(10, sd, 0x5a5);
		wind = new double[] {Math.cos(wa) * ws, Math.sin(wa) * ws};
		// (the sun low beyond the target, 30 to 50 degrees to one side of it)
		double side = mh(2, sd, 0x5a5) < 0.5 ? -1.0 : 1.0;
		sun = yaw + side * Math.toRadians(30.0 + 20.0 * mh(3, sd, 0x5a5));
	}

	/** Where its middle is at strike time `t` (from the target's ground), SS_STATION to SS_HIT: hanging, then falling flat onto the target. */
	public double[] pos(double t) {
		double st = (double) SS_STATION, drop = (double) SS_DROP, hit = (double) SS_HIT;
		double h0 = SS_H + 6.0;
		if (t < drop) {
			double y = SS_H + 6.0 * smooth01((t - st) / (drop - st));
			return new double[] {away[0] * SS_BACK, y, away[1] * SS_BACK};
		}
		double u = Math.min(Math.max((t - drop) / (hit - drop), 0.0), 1.0);
		double y = SS_THICK * 0.5 + (h0 - SS_THICK * 0.5) * (1.0 - Math.pow(u, 2.3));
		double k = 1.0 - Math.pow(u, 1.6);
		return new double[] {away[0] * SS_BACK * k, y, away[1] * SS_BACK * k};
	}

	/** The column's billows: (launch, rise time, share of the column's height, radius, x and z off its axis). */
	static double[][] puffs(int seed) {
		double[][] out = new double[SS_PUFFS][];
		for (int i = 0; i < SS_PUFFS; i++) {
			final int ii = i;
			java.util.function.IntToDoubleFunction h = k -> mh(ii, seed, 0x5f0 + k);
			double t0, hf, rad;
			if (i < 5) {
				t0 = 0.05 + 0.3 * h.applyAsDouble(0);
				hf = 0.05 + 0.28 * ((double) i / 5.0) + 0.06 * h.applyAsDouble(1);
				rad = 31.0 + 12.0 * h.applyAsDouble(2);
			} else if (i < 11) {
				t0 = 0.05 + 0.25 * h.applyAsDouble(0);
				hf = 0.38 + 0.34 * ((double) (i - 5) / 6.0) + 0.06 * h.applyAsDouble(1);
				rad = 40.0 + 16.0 * h.applyAsDouble(2);
			} else {
				t0 = 0.0 + 0.12 * h.applyAsDouble(0);
				hf = 0.72 + 0.28 * ((double) (i - 11) / 7.0) + 0.05 * h.applyAsDouble(1);
				rad = 60.0 + 20.0 * h.applyAsDouble(2);
			}
			double tau = 0.7 + 0.45 * h.applyAsDouble(3);
			double a = TAU * h.applyAsDouble(4);
			double off = rad * (0.2 + 0.55 * h.applyAsDouble(5)) * (i < 2 ? 1.1 : i < 5 ? 0.5 : 1.0);
			out[i] = new double[] {t0, tau, hf, rad, Math.cos(a) * off, Math.sin(a) * off};
		}
		return out;
	}

	/** The burning blocks it sheds as it falls, and in its last seconds a spray of sparks (each 11 numbers: see sixstars.rs). */
	double[][] fragments() {
		double[][] out = new double[SS_CHUNKS + SS_SPARKS][];
		for (int i = 0; i < SS_CHUNKS + SS_SPARKS; i++) {
			final int ii = i;
			java.util.function.IntToDoubleFunction h = k -> mh(ii, seed, 0x7a0 + k);
			boolean spark = i >= SS_CHUNKS;
			double drop = (double) SS_DROP, hit = (double) SS_HIT;
			double t0 = spark ? hit - 3.0 + 2.85 * Math.sqrt(h.applyAsDouble(0)) : drop + 0.3 + (hit - drop - 0.6) * Math.pow(h.applyAsDouble(0), 0.8);
			double[] c = pos(t0);
			double[] pa = pos(t0 - 0.02), pb = pos(t0 + 0.02);
			double[] v = {(pb[0] - pa[0]) / 0.04, (pb[1] - pa[1]) / 0.04, (pb[2] - pa[2]) / 0.04};
			double a = TAU * h.applyAsDouble(1);
			double ca = Math.cos(a), sa = Math.sin(a);
			double rr = SS_R * (0.55 + 0.4 * h.applyAsDouble(8));
			double[] off = {ca * rr, (h.applyAsDouble(9) - 0.5) * SS_THICK, sa * rr};
			double[] p0 = {c[0] + off[0], c[1] + off[1], c[2] + off[2]};
			double kick = spark ? 30.0 + 80.0 * h.applyAsDouble(2) : 25.0 + 60.0 * h.applyAsDouble(2);
			double keep = spark ? 0.55 + 0.3 * h.applyAsDouble(3) : 0.25 + 0.35 * h.applyAsDouble(3);
			double[] v0 = {v[0] * keep + ca * kick, v[1] * keep + (spark ? 0.0 : 18.0 * h.applyAsDouble(4)), v[2] * keep + sa * kick};
			double life = spark ? 0.4 + 0.6 * h.applyAsDouble(5) : 1.8 + 2.4 * h.applyAsDouble(5);
			double size = spark ? 0.5 + 0.6 * h.applyAsDouble(6) : 2.2 + 3.0 * h.applyAsDouble(6);
			double drag = spark ? 1.6 + 1.5 * h.applyAsDouble(7) : 0.3 + 0.4 * h.applyAsDouble(7);
			out[i] = new double[] {t0, life, size, spark ? 1.0 : 0.0, drag, p0[0], p0[1], p0[2], v0[0], v0[1], v0[2]};
		}
		return out;
	}

	/** What the pass reads (see SS_P), worked out on the tick after it fires. */
	public static int[] table(float seed, double[] me) {
		SsGeo g = new SsGeo(seed, me);
		float[] w = new float[SS_FR + (SS_CHUNKS + SS_SPARKS) * SS_FW];
		double dt = (double) (SS_HIT - SS_STATION) / (double) (SS_N - 1);
		w[0] = SS_N;
		w[1] = SS_STATION;
		w[2] = (float) dt;
		w[3] = (float) g.wind[0];
		w[4] = (float) g.wind[1];
		w[5] = (float) SS_HC;
		w[6] = SS_PUFFS;
		w[7] = SS_CHUNKS + SS_SPARKS;
		w[8] = SS_DEBRIS;
		w[9] = (float) g.yaw;
		w[10] = (float) SS_R;
		w[11] = (float) SS_THICK;
		w[12] = (float) SsShape.TIP;
		w[13] = (float) SsShape.IN;
		w[14] = (float) g.sun;
		w[15] = SS_MAGIC;
		for (int i = 0; i < SS_N; i++) {
			double[] p = g.pos((double) SS_STATION + dt * (double) i);
			for (int k = 0; k < 3; k++) {
				w[SS_P + 3 * i + k] = (float) p[k];
			}
		}
		double[][] pf = puffs(g.seed);
		for (int i = 0; i < pf.length; i++) {
			for (int k = 0; k < 6; k++) {
				w[SS_PF + SS_PW * i + k] = (float) pf[i][k];
			}
		}
		double[][] fr = g.fragments();
		for (int i = 0; i < fr.length; i++) {
			for (int k = 0; k < 11; k++) {
				w[SS_FR + SS_FW * i + k] = (float) fr[i][k];
			}
		}
		return bits(w);
	}

	/** The debris the pass draws (see SS_DB): `seed` is the shader seed as a u32. Keep in step with sixstars.wgsl's pl_chunk. */
	public static int[] debrisWords(int seed) {
		float[] w = new float[SS_DEBRIS * SS_DW];
		for (int i = 0; i < SS_DEBRIS; i++) {
			final int ii = i;
			java.util.function.IntToDoubleFunction h = k -> mh(ii, seed, k);
			double ang = h.applyAsDouble(0x301) * TAU;
			double big = h.applyAsDouble(0x303);
			double r0 = 6.0 + 60.0 * Math.sqrt(h.applyAsDouble(0x306));
			boolean far = h.applyAsDouble(0x307) < 0.35;
			double el = far ? 0.45 + 0.4 * h.applyAsDouble(0x302) : 0.4 + 0.8 * h.applyAsDouble(0x302);
			double sp = (far ? 100.0 + 50.0 * h.applyAsDouble(0x304) : 40.0 + 60.0 * Math.pow(h.applyAsDouble(0x304), 0.7)) * (1.0 - 0.25 * big);
			double t0 = r0 / 343.0 + 0.15 * h.applyAsDouble(0x305);
			double[] row = {Math.cos(ang), Math.sin(ang), r0, Math.cos(el) * sp, Math.sin(el) * sp, t0, 0.2 + 1.4 * big * big * big,
				Math.exp(0.06 * t0), 3.0 + 6.0 * h.applyAsDouble(0x308), 0.0};
			for (int k = 0; k < row.length; k++) {
				w[SS_DW * i + k] = (float) row[k];
			}
		}
		return bits(w);
	}

	// ---- the land's shape round it, for the pass: the dust follows it ----

	/** How far the heightfield reaches round the target, for a player `dme` off. */
	public static double hfReach(double dme) {
		return Math.max(500.0, Math.min(1600.0, dme * 1.25 + 300.0));
	}

	/** The heightfield's columns (the Payload's, SS_HN = PL_HN). */
	static int[] hfColumns(int bx, int bz, double reach) {
		return PlTable.hfColumns(bx, bz, reach);
	}

	/** How sheltered the cells of rows k0..k1 are from the blast by the land between (0 to 1): the Payload's, from 40 out and 10 up. */
	static double[] hfShelter(double[] h, double reach, int k0, int k1) {
		int n = SS_HN;
		double step = 2.0 * reach / (double) (n - 1);
		double[] out = new double[(k1 - k0) * n];
		for (int c = k0 * n; c < k1 * n; c++) {
			double x = -reach + step * (c % n), z = -reach + step * (c / n);
			double r = Math.hypot(x, z);
			if (r < 40.0) {
				out[c - k0 * n] = 0.0;
				continue;
			}
			double src = 10.0, dst = h[c] + 3.0;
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

	static int[] hfPack(double[] h, List<Double> shelter, double reach) {
		return PlTable.hfPack(h, shelter, reach);
	}
}
