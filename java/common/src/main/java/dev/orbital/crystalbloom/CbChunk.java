package dev.orbital.crystalbloom;

import static dev.orbital.crystalbloom.CbGeo.DET;
import static dev.orbital.crystalbloom.CbGeo.G;
import static dev.orbital.crystalbloom.CbGeo.IMPACT;
import static dev.orbital.crystalbloom.CbGeo.LAND_SCALE;
import static dev.orbital.crystalbloom.CbGeo.N;
import static dev.orbital.crystalbloom.CbGeo.SINK;
import static dev.orbital.crystalbloom.CbGeo.WEDGE;
import static dev.orbital.crystalbloom.CbGeo.WEDGE_K;
import static dev.orbital.crystalbloom.CbGeo.WEDGE_MAX;
import static dev.orbital.crystalbloom.CbGeo.bowlDep;
import static dev.orbital.crystalbloom.CbGeo.cutH;
import static dev.orbital.crystalbloom.CbGeo.digT;
import static dev.orbital.crystalbloom.CbGeo.form;
import static dev.orbital.crystalbloom.CbGeo.frame;
import static dev.orbital.crystalbloom.CbGeo.place;
import static dev.orbital.crystalbloom.CbUtil.TAU;
import static dev.orbital.crystalbloom.CbUtil.cross;
import static dev.orbital.crystalbloom.CbUtil.dot;
import static dev.orbital.crystalbloom.CbUtil.h3;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.crystalbloom.CbUtil.norm;

import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/** A piece of a spire as it breaks off (strike.wgsl's cb_chunk), and what crystal.rs works out of it (`CbChunk`). */
final class CbChunk {
	/** A plane: inside where n . x <= w. */
	record Plane(double[] n, double w) {}

	/** Its middle as it breaks off, off the target. */
	double[] c0;
	/** How fast it is thrown. */
	double[] v;
	/** When it comes down (after the burst), and when it is built there. */
	double tl, tp;
	/** How long and wide it is. */
	double len, wid;
	int family;
	/** The spire it broke off (its foot off the target, its frame) and the spire's faces as it stood when they burst. */
	double[] foot, e1, a, e2;
	Plane[] faces;
	/** Its own cuts: below, above and down its length. */
	Plane[] cuts;
	/** The axis it tumbles about and how fast. */
	double[] spinAxis;
	double spinRate;
	/** Which it is: spire i's piece k (the half of it, if split), as i * 16 + k * 2 + half. */
	int id;

	/** strike.wgsl's rot_axis: v turned `ang` about the axis `a`. */
	static double[] rotAxis(double[] v, double[] a, double ang) {
		double c = StrictMath.cos(ang), s = StrictMath.sin(ang);
		double[] x = cross(a, v);
		double d = dot(a, v) * (1.0 - c);
		return new double[] {v[0] * c + x[0] * s + a[0] * d, v[1] * c + x[1] * s + a[1] * d, v[2] * c + x[2] * s + a[2] * d};
	}

	/** Where it comes down (x, z off the target). */
	double[] land() {
		return new double[] {c0[0] + v[0] * tl, c0[2] + v[2] * tl};
	}

	/** Where it lies when it is built (its middle, off the target), come down on the land at the target's height. */
	double[] rest() {
		return restAt(0.0)[0];
	}

	/**
	 * Where it lies come down `dy` higher: [middle, [how far it has turned]]. It is thrown that much higher over its flight,
	 * so it still comes down at tl, and is driven in along that path.
	 */
	double[][] restAt(double dy) {
		double tl = this.tl;
		double[] p = {c0[0] + v[0] * tl, c0[1] + v[1] * tl - 0.5 * G * tl * tl + dy, c0[2] + v[2] * tl};
		double[] vl = norm(new double[] {v[0], v[1] + dy / tl - G * tl, v[2]});
		double ay = rotAxis(a, spinAxis, spinRate * tl)[1];
		double hv = 0.5 * LAND_SCALE * (len * Math.abs(ay) + 2.0 * wid * Math.sqrt(Math.max(1.0 - ay * ay, 0.0)));
		double lw = len + wid;
		double wd = Math.min(WEDGE + WEDGE_K * (lw * lw), WEDGE_MAX * hv / Math.max(Math.abs(vl[1]), 0.3));
		double u = RustMath.clamp((tp - tl) / IMPACT, 0.0, 1.0);
		double om = 1.0 - u;
		double w = wd * (1.0 - om * (om * om));
		for (int j = 0; j < 3; j++) {
			p[j] += vl[j] * w;
		}
		return new double[][] {p, {spinRate * tl}};
	}

	/** Its faces as it lies there (come down `dy` higher), in the world (off the target): inside where n . x <= w. */
	List<Plane> restPlanesAt(double dy) {
		double[][] r = restAt(dy);
		double[] pe = r[0];
		double ang = r[1][0];
		double[] rel = {c0[0] - foot[0], c0[1] - foot[1], c0[2] - foot[2]};
		List<Plane> out = new ArrayList<>();
		for (int k = 0; k < faces.length + cuts.length; k++) {
			Plane pl = k < faces.length ? faces[k] : cuts[k - faces.length];
			if (!(pl.w < 1.0e6)) {
				continue;
			}
			double[] n = pl.n;
			double[] m = {
				e1[0] * n[0] + a[0] * n[1] + e2[0] * n[2],
				e1[1] * n[0] + a[1] * n[1] + e2[1] * n[2],
				e1[2] * n[0] + a[2] * n[1] + e2[2] * n[2]};
			double[] nn = rotAxis(m, spinAxis, ang);
			out.add(new Plane(nn, LAND_SCALE * (pl.w - dot(m, rel)) + dot(nn, pe)));
		}
		return out;
	}

	/** Its planes as it lies, normalised (`cb_rest_world_at`). */
	List<Plane> restWorldAt(double dy) {
		List<Plane> out = new ArrayList<>();
		for (Plane p : restPlanesAt(dy)) {
			double l = Math.max(Math.sqrt(dot(p.n, p.n)), 1e-12);
			out.add(new Plane(new double[] {p.n[0] / l, p.n[1] / l, p.n[2] / l}, p.w / l));
		}
		return out;
	}

	/** Spire i's faces as it stands when they burst (strike.wgsl's cb_crystal then, and cb_plane): in its frame. */
	static Plane[] facesOf(int i, float seed, double[] p, double[] f) {
		int s = RustMath.u32(seed);
		double hue = CbGeo.hue(i, seed, p);
		double r = f[0], h = p[3];
		double rt = r * 0.8;
		double tip = Math.min(rt * (1.3 + 1.5 * mh(i, s, 24)), h + SINK * 0.5);
		double hb = h - tip;
		double tp = (r - rt) / Math.max(hb + SINK, 1.0);
		double[] apex = {(mh(i, s, 21) - 0.5) * 0.7, (mh(i, s, 22) - 0.5) * 0.7};
		Plane[] out = new Plane[13];
		for (int k = 0; k < 6; k++) {
			double th = k * 1.047_197_6;
			double sk = 1.0 + 0.35 * (RustMath.remEuclid(hue * 91.7 + k * 0.618, 1.0) - 0.5);
			out[k] = new Plane(new double[] {StrictMath.cos(th), tp, StrictMath.sin(th)}, (r - tp * SINK) * sk);
			double m = (rt - (StrictMath.cos(th) * apex[0] + StrictMath.sin(th) * apex[1]) * rt) / Math.max(tip, 0.5);
			out[k + 6] = new Plane(new double[] {StrictMath.cos(th), m, StrictMath.sin(th)}, rt + m * hb);
		}
		out[12] = new Plane(new double[] {0.0, -1.0, 0.0}, SINK);
		return out;
	}

	/** strike.wgsl's cb_cut_at: cut k of spire i, at height h, as a plane in its frame. */
	static Plane cutAt(int i, int k, int nseg, double h, double span, double r, float seed) {
		double[] hc = h3(i * 16 + k, 502, RustMath.u32(seed));
		double m = Math.min(0.4 * span / nseg / r, 1.1);
		return new Plane(new double[] {(hc[0] - 0.5) * m, 1.0, (hc[1] - 0.5) * m}, h);
	}

	/** Every piece the spires break into, as strike.wgsl throws them. */
	static List<CbChunk> chunks(float seed) {
		List<CbChunk> out = new ArrayList<>();
		int sd = RustMath.u32(seed);
		for (int i = 0; i < N; i++) {
			double[] p = place(i, seed);
			double[] f = form(i, seed, p);
			double[] br = CbGeo.brk(i, seed, p[3]);
			double[] a = {StrictMath.sin(f[1]) * StrictMath.cos(f[2]), StrictMath.cos(f[1]), StrictMath.sin(f[1]) * StrictMath.sin(f[2])};
			double[][] fr = frame(a, f[3]);
			double[] e1 = fr[0], e2 = fr[1];
			double r = f[0];
			double h = p[3];
			double h0 = br[0] > 0.5 ? br[0] : 0.0;
			double span = h - h0;
			int nseg = CbGeo.nseg(r, span);
			double hue = CbGeo.hue(i, seed, p);
			Plane[] faces = facesOf(i, seed, p, f);
			for (int k = 0; k < nseg; k++) {
				boolean split = r > 11.0 && k < nseg - 1;
				for (int half = 0; half < (split ? 2 : 1); half++) {
					double ylo = cutH(i, k, nseg, h0, span, seed);
					double yhi = cutH(i, k + 1, nseg, h0, span, seed);
					double ym = k == nseg - 1 ? ylo + (yhi - ylo) * 0.4 : (ylo + yhi) * 0.5;
					double[] cx = {0.0, 0.0};
					double wid = r;
					Plane sp = new Plane(new double[] {0.0, 0.0, 0.0}, 1.0e7);
					if (split) {
						double[] hs = h3(i * 16 + k, 503, sd);
						double ph = hs[0] * TAU;
						double w = (hs[1] - 0.5) * r * 0.5;
						double side = half == 1 ? 1.0 : -1.0;
						cx = new double[] {StrictMath.cos(ph) * (w + side * r * 0.45), StrictMath.sin(ph) * (w + side * r * 0.45)};
						wid = r * 0.6;
						sp = half == 1 ? new Plane(new double[] {-StrictMath.cos(ph), 0.0, -StrictMath.sin(ph)}, -w)
								: new Plane(new double[] {StrictMath.cos(ph), 0.0, StrictMath.sin(ph)}, w);
					}
					// (its cuts: below at the spire's break or the cut under it, above at the next, if it is not the top)
					Plane lo;
					if (k == 0 && br[0] > 0.5) {
						lo = new Plane(new double[] {-br[1], -1.0, -br[2]}, -br[0]);
					} else {
						Plane c = cutAt(i, k, nseg, cutH(i, k, nseg, h0, span, seed), span, r, seed);
						lo = new Plane(new double[] {-c.n[0], -c.n[1], -c.n[2]}, -c.w);
					}
					Plane hi = k == nseg - 1 ? new Plane(new double[] {0.0, 1.0, 0.0}, 1.0e7)
							: cutAt(i, k + 1, nseg, cutH(i, k + 1, nseg, h0, span, seed), span, r, seed);
					double[] hsn = h3(i * 16 + k * 2 + half, 505, sd);
					double len = yhi - ylo;
					double[] c0 = {
						p[0] + e1[0] * cx[0] + a[0] * ym + e2[0] * cx[1],
						e1[1] * cx[0] + a[1] * ym + e2[1] * cx[1],
						p[1] + e1[2] * cx[0] + a[2] * ym + e2[2] * cx[1]};
					int fi = i * 16 + k * 2 + half;
					double[] hm = h3(fi, 504, sd);
					double ol = Math.hypot(c0[0] + 0.01, c0[2]);
					double ox = (c0[0] + 0.01) / ol, oz = c0[2] / ol;
					double az = (hm[1] - 0.5) * 0.9;
					double o2x = ox * StrictMath.cos(az) - oz * StrictMath.sin(az);
					double o2z = ox * StrictMath.sin(az) + oz * StrictMath.cos(az);
					double vy = 6.0 + 17.0 * hm[2];
					double mass = 1.4 - 0.5 * RustMath.clamp(wid * len / 600.0, 0.0, 1.0);
					double y0 = Math.max(c0[1], 0.0);
					double tl0 = (vy + Math.sqrt(vy * vy + 2.0 * G * y0)) / G;
					double vh = Math.min((11.0 + 26.0 * hm[0] + y0 * 0.08) * mass, Math.max(225.0 - Math.hypot(c0[0], c0[2]), 10.0) / tl0);
					double r1 = Math.hypot(c0[0] + o2x * vh * tl0, c0[2] + o2z * vh * tl0);
					double tl = (vy + Math.sqrt(vy * vy + 2.0 * G * (y0 + bowlDep(r1)))) / G;
					double rl = Math.hypot(c0[0] + o2x * vh * tl, c0[2] + o2z * vh * tl);
					// (built once it has been driven in, and not before the land under it is dug)
					double tp = Math.max(rl < 150.0 ? Math.max(tl, (double) digT(rl + 20.0) + 0.15 - (double) DET) : tl, tl + 0.16);
					double rate = (0.8 + 2.6 * hsn[0]) * 14.0 / (14.0 + len * 0.35 + wid * 0.25) * (hsn[1] > 0.5 ? 1.0 : -1.0);
					CbChunk c = new CbChunk();
					c.c0 = c0;
					c.v = new double[] {o2x * vh, vy, o2z * vh};
					c.tl = tl;
					c.tp = tp;
					c.len = len;
					c.wid = wid;
					c.family = CbGeo.family(hue);
					c.foot = new double[] {p[0], 0.0, p[1]};
					c.e1 = e1;
					c.a = a;
					c.e2 = e2;
					c.faces = faces;
					c.cuts = new Plane[] {lo, hi, sp};
					c.spinAxis = norm(new double[] {hsn[0] - 0.5, hsn[1] - 0.5 + 0.01, hsn[2] - 0.5});
					c.spinRate = rate;
					c.id = fi;
					out.add(c);
				}
			}
		}
		return out;
	}
}
