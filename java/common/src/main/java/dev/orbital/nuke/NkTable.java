package dev.orbital.nuke;

import static dev.orbital.util.RustMath.bits;
import static dev.orbital.nuke.NkGeo.NK_COOL;
import static dev.orbital.nuke.NkGeo.NK_HIT;
import static dev.orbital.nuke.NkGeo.NK_SEEN;
import static dev.orbital.nuke.NkGeo.TAU;
import static dev.orbital.nuke.NkGeo.add;
import static dev.orbital.nuke.NkGeo.len;
import static dev.orbital.util.RustMath.mh;

/**
 * What the Nuke's pass reads (the original's `mod_data`), the Java side of nuke.rs's `nk_table`, `nk_puffs`,
 * `nk_fragments`, `nk_debris_words` and the heightfield's reach. The heightfield's own steps are the Payload's
 * (`PlTable.hfColumns/hfGround/hfShelter/hfPack`: the same code in nuke.rs, with NK_HN 96 as PL_HN). Keep the offsets in
 * step with nuke.wgsl.
 *
 * Words 0..16 the header, from NK_P the path (three words a sample), from NK_PF the billows (NK_PW words each), from NK_FR
 * the shed pieces (NK_FW each), from NK_HF the heightfield, from NK_DB the debris.
 */
public final class NkTable {
	private NkTable() {}

	/** The path's samples (the trail is drawn through them), from NK_SEEN to NK_HIT. */
	public static final int NK_N = 128;
	/** The cloud's billows. */
	public static final int NK_PUFFS = 18;
	/** The mushroom cap's height over the ground as its rise slows. */
	public static final double NK_HC = 430.0;
	public static final int NK_P = 16;
	public static final int NK_PF = NK_P + 3 * NK_N;
	public static final int NK_PW = 8;
	public static final int NK_FR = 560;
	public static final int NK_FW = 12;
	public static final int NK_CHUNKS = 8;
	public static final int NK_SPARKS = 24;
	public static final int NK_DB = 10496;
	public static final int NK_DW = 10;
	public static final int NK_DEBRIS = 160;
	public static final int NK_HF = 1024;
	public static final int NK_HN = 96;

	/** The column's billows: (launch after the strike, rise time, share of the column's height, radius, x and z off its axis). */
	public static double[][] puffs(int seed) {
		double[][] out = new double[NK_PUFFS][];
		for (int i = 0; i < NK_PUFFS; i++) {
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

	/** The pieces shed as it comes in through the air: its heat shield breaking up, a few glowing chunks and a spray of sparks. */
	public static double[][] fragments(NkGeo g) {
		double[][] out = new double[NK_CHUNKS + NK_SPARKS][];
		java.util.function.DoubleFunction<double[]> vel = t -> {
			double[] a = g.pos(t - 0.02), b = g.pos(t + 0.02);
			return new double[] {(b[0] - a[0]) / 0.04, (b[1] - a[1]) / 0.04, (b[2] - a[2]) / 0.04};
		};
		for (int i = 0; i < NK_CHUNKS + NK_SPARKS; i++) {
			final int ii = i;
			java.util.function.IntToDoubleFunction h = k -> mh(ii, g.seed, 0x7a0 + k);
			boolean spark = i >= NK_CHUNKS;
			double seen = (double) NK_SEEN, cool = (double) NK_COOL;
			// (from half a second after it shows until it cools, more of them as it slows hardest)
			double t0 = spark ? seen + 0.6 + (cool - seen - 0.4) * StrictMath.pow(h.applyAsDouble(0), 0.8)
					: seen + 1.0 + (cool - seen - 1.4) * StrictMath.pow(h.applyAsDouble(0), 0.7);
			double[] p0 = g.pos(t0);
			double[] v = vel.apply(t0);
			double sp = Math.max(len(v), 1.0);
			double[] dir = {v[0] / sp, v[1] / sp, v[2] / sp};
			// (flung out across its path, a random way round it)
			double a = TAU * h.applyAsDouble(1);
			double[] up = Math.abs(dir[1]) > 0.95 ? new double[] {1.0, 0.0, 0.0} : new double[] {0.0, 1.0, 0.0};
			double[] s1 = {dir[1] * up[2] - dir[2] * up[1], dir[2] * up[0] - dir[0] * up[2], dir[0] * up[1] - dir[1] * up[0]};
			double l1 = Math.max(len(s1), 1e-9);
			s1 = new double[] {s1[0] / l1, s1[1] / l1, s1[2] / l1};
			double[] s2 = {dir[1] * s1[2] - dir[2] * s1[1], dir[2] * s1[0] - dir[0] * s1[2], dir[0] * s1[1] - dir[1] * s1[0]};
			double[] side = add(add(new double[3], s1, StrictMath.cos(a)), s2, StrictMath.sin(a));
			double kick = spark ? 25.0 + 70.0 * h.applyAsDouble(2) : 15.0 + 45.0 * h.applyAsDouble(2);
			double keep = spark ? 0.7 + 0.2 * h.applyAsDouble(3) : 0.8 + 0.15 * h.applyAsDouble(3);
			double[] v0 = add(add(new double[3], v, keep), side, kick);
			double life = spark ? 0.4 + 0.6 * h.applyAsDouble(5) : 1.2 + 1.2 * h.applyAsDouble(5);
			double size = spark ? 1.0 + 1.2 * h.applyAsDouble(6) : 1.3 + 1.0 * h.applyAsDouble(6);
			double drag = spark ? 1.6 + 1.2 * h.applyAsDouble(7) : 0.8 + 0.6 * h.applyAsDouble(7);
			out[i] = new double[] {t0, life, size, spark ? 1.0 : 0.0, drag, p0[0], p0[1], p0[2], v0[0], v0[1], v0[2]};
		}
		return out;
	}

	/** What the pass reads (see NK_P): the header, the path, the billows and the shed pieces. */
	public static int[] table(float seed, double[] me) {
		NkGeo g = new NkGeo(seed, me);
		float[] w = new float[NK_FR + (NK_CHUNKS + NK_SPARKS) * NK_FW];
		double dt = (double) (NK_HIT - NK_SEEN) / (double) (NK_N - 1);
		w[0] = NK_N;
		w[1] = NK_SEEN;
		w[2] = (float) dt;
		w[3] = (float) g.wind[0];
		w[4] = (float) g.wind[1];
		w[5] = (float) NK_HC;
		w[6] = NK_PUFFS;
		for (int i = 0; i < NK_N; i++) {
			double[] p = g.pos((double) NK_SEEN + dt * i);
			for (int k = 0; k < 3; k++) {
				w[NK_P + 3 * i + k] = (float) p[k];
			}
		}
		double[][] pf = puffs(g.seed);
		for (int i = 0; i < pf.length; i++) {
			for (int k = 0; k < 6; k++) {
				w[NK_PF + NK_PW * i + k] = (float) pf[i][k];
			}
		}
		w[7] = NK_CHUNKS + NK_SPARKS;
		w[8] = NK_DEBRIS;
		double[][] fr = fragments(g);
		for (int i = 0; i < fr.length; i++) {
			for (int k = 0; k < 11; k++) {
				w[NK_FR + NK_FW * i + k] = (float) fr[i][k];
			}
		}
		return bits(w);
	}

	/** The debris the pass draws, worked out once (see NK_DB): `seed` is the shader seed as a u32. */
	public static int[] debrisWords(int seed) {
		float[] w = new float[NK_DEBRIS * NK_DW];
		double v = 343.0;
		for (int i = 0; i < NK_DEBRIS; i++) {
			final int ii = i;
			java.util.function.IntToDoubleFunction h = k -> mh(ii, seed, k);
			double ang = h.applyAsDouble(0x301) * TAU;
			double big = h.applyAsDouble(0x303);
			// (the nuke's: torn up over a far wider middle, thrown far harder)
			double r0 = 10.0 + 110.0 * Math.sqrt(h.applyAsDouble(0x306));
			boolean far = h.applyAsDouble(0x307) < 0.4;
			double el = far ? 0.4 + 0.45 * h.applyAsDouble(0x302) : 0.3 + 0.9 * h.applyAsDouble(0x302);
			double sp = (far ? 140.0 + 80.0 * h.applyAsDouble(0x304) : 50.0 + 80.0 * StrictMath.pow(h.applyAsDouble(0x304), 0.7)) * (1.0 - 0.25 * big);
			double t0 = r0 / v + 0.12 * h.applyAsDouble(0x305);
			double[] row = {StrictMath.cos(ang), StrictMath.sin(ang), r0, StrictMath.cos(el) * sp, StrictMath.sin(el) * sp, t0,
				0.2 + 1.6 * big * big * big, StrictMath.exp(0.06 * t0), 3.0 + 6.0 * h.applyAsDouble(0x308), 0.0};
			for (int k = 0; k < row.length; k++) {
				w[NK_DW * i + k] = (float) row[k];
			}
		}
		return bits(w);
	}

	/** How far the heightfield reaches round the target, for a player `dme` off. */
	public static double hfReach(double dme) {
		return Math.max(450.0, Math.min(1600.0, dme * 1.25 + 250.0));
	}
}
