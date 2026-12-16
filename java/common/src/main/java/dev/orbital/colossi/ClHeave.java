package dev.orbital.colossi;

import static dev.orbital.colossi.ClGeo.CL_K;
import static dev.orbital.colossi.ClGeo.CRATER_R;
import static dev.orbital.colossi.ClGeo.HAMMER_TALL;
import static dev.orbital.colossi.ClGeo.SLAM_AHEAD;
import static dev.orbital.colossi.ClUtil.boxd;
import static dev.orbital.colossi.ClUtil.hypotF;
import static dev.orbital.colossi.ClUtil.n2;
import static dev.orbital.colossi.ClUtil.ss;
import static dev.orbital.colossi.ClUtil.unit;
import static dev.orbital.colossi.ClUtil.vs;

import dev.orbital.colossi.ClData.Rig;
import dev.orbital.colossi.ClData.Statue;
import dev.orbital.util.RustMath;

/**
 * A giant's heave and the ground it breaks as it rises (strike/colossi.rs's `Frac`, `frac`, `Heave`, `Terms`): in blocks from
 * the target block's middle, the pass's `ClM` and `cl_frac` step for step.
 */
final class ClHeave {
	/** Main cracks round a giant's feet, and the width of the rings its broken plates lie in (CL_K units). */
	static final float FR_N = 9.0f;
	static final float FR_RING = 3.6f;

	/** The ground a giant breaks as it rises, at a point (colossi.rs's `Frac`). */
	static final class Frac {
		float c, nr, x = 99.0f, ring = 99.0f, p, p2, ramp, dj;
	}

	private static final float TAU = (float) (2.0 * Math.PI);

	private static int id(float kk) {
		return Math.floorMod((int) kk, (int) FR_N);
	}

	private static float jit(int s, int i) {
		return 0.56f * (unit(s, i, 7, 9) - 0.5f);
	}

	/** colossi.rs's `frac`: at q (CL_K units from the middle of its feet, world axes; seed 11 + its index). */
	static Frac frac(int s, float q0, float q1) {
		float d = Math.max(hypotF(q0, q1), 1.0e-3f);
		float arc = TAU * d / FR_N;
		float warp = (3.4f * (vs(s, q0 * 0.11f, q1 * 0.11f) - 0.5f) + 0.7f * (vs(s + 97, q0 * 0.5f, q1 * 0.5f) - 0.5f)) * Math.min(d / 7.0f, 1.0f);
		float u = ClUtil.atan2F(q1, q0) / TAU * FR_N + warp / arc;
		float k0 = (float) Math.floor(u);
		float f = u - k0;
		Frac out = new Frac();
		int sub = 0;
		float[][] tries = {{k0, 0.0f}, {k0 + 1.0f, 0.0f}, {k0, 1.0f}, {k0 + 1.0f, -1.0f}};
		for (float[] tr : tries) {
			float kk = tr[0], side = tr[1];
			int i = id(kk);
			float st, half, at, nr;
			if (side == 0.0f) {
				float d0 = 2.2f + unit(s, i, 7, 2);
				float l = 12.0f + 9.0f * unit(s, i, 7, 1);
				st = ss(d0, d0 + 1.2f, d) * (1.0f - ss(0.6f * l, l, d));
				nr = 1.0f - ss(d0, 13.0f, d);
				half = 0.5f + 1.1f * nr;
				at = kk + jit(s, i);
			} else {
				int b = side > 0.0f ? 3 : 4;
				if (unit(s, i, 7, b) < 0.3f) {
					continue;
				}
				float ds = 4.0f + 7.0f * unit(s, i, 7, b + 2);
				float l = ds + 4.0f + 7.0f * unit(s, i, 7, b + 4);
				float veer = 0.4f * ss(ds, ds + 5.0f, d);
				at = kk + jit(s, i) + side * veer;
				if (d > ds + 0.5f && d < l && (side > 0.0f ? u > at : u < at)) {
					sub |= side > 0.0f ? 1 : 2;
				}
				st = ss(ds, ds + 1.0f, d) * (1.0f - ss(0.5f * (ds + l), l, d));
				nr = 1.0f - ss(ds, 16.0f, d);
				half = 0.4f + 0.5f * nr;
			}
			if (st < 0.02f) {
				continue;
			}
			float x = Math.abs(u - at) * arc * (float) CL_K / half;
			float c = st * (1.0f - x);
			if (c > out.c) {
				out.c = c;
				out.nr = nr;
			}
			if (st > 0.3f) {
				out.x = Math.min(out.x, x);
			}
		}
		int pid = id(k0) * 4 + sub;
		float ph = unit(s, pid, 11, 0);
		float v = (d + 3.2f * (vs(s + 5, q0 * 0.14f, q1 * 0.14f) - 0.5f)) / FR_RING + ph;
		float j = (float) Math.floor(v);
		float fr = v - j;
		if (d > 3.0f && unit(s, pid, 8, (int) Math.floor(v + 0.5f)) > 0.45f) {
			out.ring = Math.min(fr, 1.0f - fr) * FR_RING * (float) CL_K;
		}
		out.p = unit(s, pid, 9, (int) j);
		out.p2 = unit(s, pid, 10, (int) j);
		out.ramp = out.p2 < 0.4f ? fr : out.p2 < 0.8f ? 1.0f - fr : f;
		out.dj = (j + 0.5f - ph) * FR_RING;
		return out;
	}

	/** A column's share of the heap, in the giant's units before its scale (colossi.rs's `Terms`). */
	static final class Terms {
		float rise;
		final float[] st = new float[2];
		float lip, n0, keep;
	}

	final int g;
	final int seed;
	final float sc;
	final float[] o = new float[2], ax = new float[2], az = new float[2];
	final float[][] feet = new float[4][];
	final float[] hc = new float[2], sq = new float[2];
	final float hw, hsr;
	final float[] o2 = new float[2];
	final float r2;
	final int bx, bz;
	final float tr;
	final float[] stomp = new float[2];
	final float slam;
	/** The land torn up as read so far: its surface's colour and what is under it, summed (sRGB), and how many columns. */
	float[] surf = new float[7];

	ClHeave(int tbx, int tbz, int g) {
		Statue st = ClData.statues().get(g);
		Rig rig = Rig.read(st.design);
		int[] oc = ClGeo.corner(tbx, tbz, g, st);
		float yaw = st.yaw, mirror = st.mirror ? -1.0f : 1.0f, scale = st.height / 50.0f;
		float s = (float) Math.sin(yaw), c = (float) Math.cos(yaw);
		float[] jr = {(float) rig.j()[11][0], (float) rig.j()[11][2]};
		float[] jl = {(float) rig.j()[14][0], (float) rig.j()[14][2]};
		float[] fm = {0.5f * (jr[0] + jl[0]), 0.5f * (jr[1] + jl[1])};
		o[0] = (float) (oc[0] - tbx) - 0.5f + st.b[0] + mirror * scale * (c * fm[0] + s * fm[1]);
		o[1] = (float) (oc[1] - tbz) - 0.5f + st.b[2] + scale * (-s * fm[0] + c * fm[1]);
		ax[0] = mirror * c / scale;
		ax[1] = -s / scale;
		az[0] = mirror * s / scale;
		az[1] = c / scale;
		float[] l = {jl[0] - fm[0], jl[1] - fm[1] + 1.6f};
		float[] r = {jr[0] - fm[0], jr[1] - fm[1] + 1.6f};
		feet[0] = new float[] {l[0] + 2.0f, l[1]};
		feet[1] = new float[] {r[0] - 2.0f, r[1]};
		feet[2] = new float[] {l[0] + 2.5f, l[1] + 3.4f};
		feet[3] = new float[] {r[0] - 2.9f, r[1] - 2.4f};
		float[] jp = {(float) rig.j()[0][0], (float) rig.j()[0][2]};
		hsr = (float) (HAMMER_TALL / rig.hammerExt()[1]);
		hw = 0.5f * (float) rig.hammerExt()[2] * hsr;
		hc[0] = jp[0] - fm[0];
		hc[1] = jp[1] + 26.5f - fm[1];
		sq[0] = jp[0] - fm[0];
		sq[1] = jp[1] + (float) SLAM_AHEAD - fm[1];
		float zhi = sq[1] + 6.0f * hsr + 3.5f;
		float[] qc = {hc[0], 0.5f * (16.0f + zhi)};
		o2[0] = o[0] + scale * scale * (ax[0] * qc[0] + az[0] * qc[1]);
		o2[1] = o[1] + scale * scale * (ax[1] * qc[0] + az[1] * qc[1]);
		r2 = scale * hypotF(hw + 3.5f, 0.5f * (zhi - 16.0f)) + 2.0f;
		this.g = g;
		this.seed = st.seed;
		this.sc = scale;
		this.bx = tbx;
		this.bz = tbz;
		this.tr = ClGeo.T_RISE0 + ClGeo.T_RISE_STEP * g;
		float[] ld = ClGeo.leads(tbx, tbz, g);
		stomp[0] = ClGeo.slam1(g) - 3.2f * ld[0];
		stomp[1] = ClGeo.slam2(tbx, tbz, g) - 3.2f * ld[1];
		slam = ClGeo.slam1(g);
	}

	/** Column (x, z) in the giant's own frame: its place qv (units from `o`), and rad, da, db (colossi.rs's `shape`). */
	float[] shape(int x, int z) {
		float w0 = (float) (x - bx) - o[0], w1 = (float) (z - bz) - o[1];
		float q0 = w0 * ax[0] + w1 * ax[1], q1 = w0 * az[0] + w1 * az[1];
		float rad = hypotF(q0, q1);
		float pa0 = q0 - hc[0], pa1 = q1 - hc[1], pb0 = q0 - sq[0], pb1 = q1 - sq[1];
		float pn = n2(seed ^ 0x51, q0 * 0.45f, q1 * 0.45f) - 0.5f;
		float boxa = boxd(pa0, pa1, hw, 7.5f * hsr) + 0.6f * hw * ss(-2.0f * hsr, 7.5f * hsr, pa1);
		float da = Math.min(boxa, hypotF(pa0, pa1 - RustMath.clampF(pa1, -24.0f * hsr, 0.0f)) - 1.6f * hsr) + 1.4f * pn;
		float db = boxd(pb0, pb1, hw, 6.0f * hsr) + 1.2f * pn;
		return new float[] {q0, q1, rad, da, db};
	}

	/** What the pass's `cl_mh` heaps on column (x, z) at the end, term by term (colossi.rs's `terms`). */
	Terms terms(int x, int z, float q0, float q1, float rad, float da, float db) {
		Terms t = new Terms();
		if (rad > 19.5f && Math.min(da, db) > 3.5f) {
			return t;
		}
		int cx = Math.floorDiv(x - bx, 2), cz = Math.floorDiv(z - bz, 2);
		float n = n2(seed, cx * 0.21f, cz * 0.21f);
		float n0 = 0.75f * vs(seed ^ 0x2F, cx * 0.4f, cz * 0.4f) + 0.25f * unit(seed, cx, 9, cz);
		t.n0 = n0;
		if (rad <= 19.5f) {
			float rr = (rad - 13.0f - 5.0f * (n - 0.5f)) / 2.7f;
			t.rise = (1.0f + 4.6f * n * n) * ClUtil.expF(-rr * rr) + (n0 >= 0.45f ? 0.32f * n0 * (1.0f - ss(8.0f, 13.0f, rad)) : 0.0f);
			for (int k = 0; k < 4; k++) {
				float[] f = feet[k];
				float e = hypotF((q0 - f[0]) / 3.3f, (q1 - f[1]) / 5.2f);
				float v = (2.1f + 2.2f * n + 0.6f * n0) * (1.0f - ss(0.7f, 1.45f, e));
				if (k < 2) {
					t.rise = Math.max(t.rise, v);
				} else {
					t.st[k - 2] = v;
				}
			}
		}
		if (da <= 3.5f) {
			float ra = (da - 1.2f - 1.6f * (n - 0.5f)) / 1.5f;
			t.rise = Math.max(t.rise, ((1.0f + 3.8f * n * n) * ClUtil.expF(-ra * ra) + (n0 >= 0.4f && da <= 0.0f ? 0.36f * n0 : 0.0f)) * (1.0f - ss(1.5f, 3.5f, da)));
		}
		if (t.rise > 0.05f) {
			float k = (float) CL_K;
			Frac fr = frac(11 + g, ((float) (2 * cx + 1) - o[0]) / k, ((float) (2 * cz + 1) - o[1]) / k);
			t.rise += (0.12f + 0.5f * fr.p) * fr.ramp * ss(0.45f, 1.6f, t.rise);
		}
		if (db <= 3.5f) {
			float rb = (db - 1.2f - 1.6f * (n - 0.5f)) / 1.5f;
			t.lip = (1.0f + 4.2f * n * n) * ClUtil.expF(-rb * rb) * (1.0f - ss(1.5f, 3.5f, db));
		}
		float rt = hypotF((float) (x - bx), (float) (z - bz));
		t.keep = ss((float) CRATER_R + 2.0f, (float) CRATER_R + 14.0f, rt);
		return t;
	}

	/** Blocks of heap for a sum of terms `v`. */
	int blocks(Terms t, float v) {
		return (int) Math.max((float) Math.floor(v * t.keep * sc + 0.6f * t.n0), 0.0f);
	}

	/** How far past the heap's edge column (x, z) is (blocks, ragged: below 0 inside it). */
	float edge(int x, int z, float rad, float da, float db) {
		float nb = vs(seed ^ 0x9E37, (float) (x - bx) * 0.045f, (float) (z - bz) * 0.045f);
		float nf = vs(seed ^ 0x3C1, (float) (x - bx) * 0.11f, (float) (z - bz) * 0.11f);
		return Math.min(Math.min(rad - 17.0f, da - 0.8f), db - 1.5f) * sc + 18.0f * (nb - 0.5f) + 9.0f * (nf - 0.5f);
	}

	Frac frac(int x, int z) {
		float k = (float) CL_K;
		return frac(11 + g, ((float) (x - bx) - o[0]) / k, ((float) (z - bz) - o[1]) / k);
	}

	/** How deep a crack through a column is dug (0: none): 2 to 7. */
	static int crack(Frac f) {
		return f.c <= 0.0f ? 0 : 2 + (int) (5.0f * f.c * (0.35f + 0.65f * f.nr));
	}

	/** Whether a point (blocks from the target's middle) may lie within `pad` of what is torn or stripped. */
	boolean near(float x, float z, float pad) {
		float[] s = shape(bx + (int) RustMath.roundF(x), bz + (int) RustMath.roundF(z));
		float reach = ClLand.HV_LEAVES + ClLand.HV_RAGGED + pad;
		return (s[2] - 17.0f) * sc < reach || (Math.min(s[3], s[4]) - 1.5f) * sc < reach;
	}
}
