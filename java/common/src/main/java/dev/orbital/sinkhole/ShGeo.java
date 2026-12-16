package dev.orbital.sinkhole;

import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.vnoise;

import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The sinkhole's layout for a seed: the rim, the rings and the slabs they are cut into (sinkhole.rs's `ShGeo`, `ShRing`,
 * `ShSlab`), and the strata bands of the pit's walls. The pass draws the same slabs, cut the same way (`ShTable`).
 */
final class ShGeo {
	static final double TAU = 2.0 * Math.PI;
	/** The pit's mean radius at the top (its edge wanders about 15% either way, `rim`). */
	static final double SH_R = 112.0;
	/** The first give (the middle drops 4 blocks), the sag after it (3 more), and the collapse setting out from the middle. */
	static final float SH_GIVE = 6.0f;
	static final float SH_SAG = 7.3f;
	static final float SH_C0 = 8.6f;
	static final int SH_MAXR = 11;
	/** The walls: strata bands SH_BAND tall under the top one (which is the rim itself, SH_TOP_BAND deep). */
	static final int SH_BAND = 7;
	static final int SH_TOP_BAND = 5;
	/** How far in from and out past the rim a column can be cut at some depth (the bands' reach), for the walls' columns. */
	static final double SH_IN = 13.0;
	static final double SH_OUT = 6.5;
	/** How far the bands just under the rim's are cut back past it at most. */
	static final double SH_OVERHANG = 2.5;

	/** Ring j: its inner radius (as the rim's mean is SH_R), its wobble's phase, its sectors, the first sector's angle, its first slab. */
	record Ring(double b, double q, int n, double th0, int off) {}

	/** A slab of the land: sector [th0, th1] of its ring, its corners' radii, when it lets go, and how it falls. */
	record Slab(int ring, double th0, double th1, double rin0, double rin1, double rout0, double rout1, float t, double thick,
			double g, double alpha, double twist, double drift) {
		/** Its corners (x, z from the middle): inner at th0, inner at th1, outer at th1, outer at th0. */
		double[][] corners() {
			double rin0 = Math.max(this.rin0, 0.6);
			double rin1 = Math.max(this.rin1, 0.6);
			return new double[][] {
				{rin0 * Math.cos(th0), rin0 * Math.sin(th0)},
				{rin1 * Math.cos(th1), rin1 * Math.sin(th1)},
				{rout1 * Math.cos(th1), rout1 * Math.sin(th1)},
				{rout0 * Math.cos(th0), rout0 * Math.sin(th0)}};
		}

		double[] centroid() {
			double[][] c = corners();
			double sx = 0.0, sz = 0.0;
			for (double[] p : c) {
				sx += p[0];
			}
			for (double[] p : c) {
				sz += p[1];
			}
			return new double[] {sx / 4.0, sz / 4.0};
		}
	}

	/** One piece of a column of the pit: (band, lowest y, highest y, whether it is cut away there). */
	record Band(int k, int lo, int hi, boolean air) {}

	final int seed;
	final double[] ph = new double[4];
	final List<Ring> rings = new ArrayList<>();
	final List<Slab> slabs = new ArrayList<>();

	private static volatile ShGeo last;
	private static volatile int lastKey;

	/** The layout for `seed`, worked out once (the plan and the pass's table both want it as the strike starts). */
	static ShGeo shared(float seed) {
		int key = Float.floatToRawIntBits(seed);
		ShGeo g = last;
		if (g != null && lastKey == key) {
			return g;
		}
		g = new ShGeo(seed);
		synchronized (ShGeo.class) {
			last = g;
			lastKey = key;
		}
		return g;
	}

	/** When the collapse reaches `r` out: the middle first, slowly, a stall while the ring round it holds, then the rest in a rush. */
	static float front(double r) {
		if (r < 30.0) {
			return SH_C0 + (float) (0.9 * r / 30.0);
		}
		double u = Math.min(Math.max((r - 30.0) / (SH_R - 30.0), 0.0), 1.4);
		return SH_C0 + 2.0f + (float) (4.4 * StrictMath.pow(u, 0.75));
	}

	ShGeo(float shaderSeed) {
		int s = RustMath.u32(shaderSeed);
		this.seed = s;
		for (int i = 0; i < 4; i++) {
			ph[i] = mh(i, s, 0x700) * TAU;
		}
		List<Double> b = new ArrayList<>();
		b.add(0.0);
		b.add(15.0 + 3.0 * mh(0, s, 0x701));
		while (true) {
			double last = b.get(b.size() - 1);
			double next = last + 11.0 + 0.055 * last + 4.0 * mh(b.size(), s, 0x701);
			if (next > SH_R - 8.0 || b.size() >= SH_MAXR) {
				break;
			}
			b.add(next);
		}
		int off = 0;
		for (int j = 0; j < b.size(); j++) {
			double bj = b.get(j);
			double outer = j + 1 < b.size() ? b.get(j + 1) : SH_R;
			double mid = 0.5 * (bj + outer);
			int n = j == 0 ? 5 : (int) Math.max(RustMath.round((TAU * mid) / (15.0 + 4.0 * mh(j, s, 0x702))), 4.0);
			rings.add(new Ring(bj, mh(j, s, 0x704) * TAU, n, mh(j, s, 0x703) * TAU, off));
			off += n;
		}
		for (int j = 0; j < rings.size(); j++) {
			int n = rings.get(j).n();
			for (int m = 0; m < n; m++) {
				double th0 = edge(j, m), th1 = edge(j, m + 1);
				double am = 0.5 * (th0 + th1);
				double rm = 0.5 * (ringR(j, am) + ringR(j + 1, am));
				int k = rings.get(j).off() + m;
				float t;
				if (j == 0) {
					t = SH_C0 + 0.13f * (float) m;
				} else {
					// (jittered, the front running ahead and lagging round the ring, and now and then one holding on)
					double stall = mh(k, s, 0x711) > 0.9 ? 0.5 : 0.0;
					t = front(rm) + (float) (0.32 * (2.0 * mh(k, s, 0x712) - 1.0) + 0.4 * Math.sin(2.0 * am + ph[0]) * (rm / SH_R) + stall);
				}
				t = Math.max(t, SH_C0 + 0.05f);
				slabs.add(new Slab(j, th0, th1, ringR(j, th0), ringR(j, th1), ringR(j + 1, th0), ringR(j + 1, th1), t,
						10.0 + 9.0 * mh(k, s, 0x713), 26.0 + 8.0 * mh(k, s, 0x714), 0.6 + 1.2 * mh(k, s, 0x715),
						(mh(k, s, 0x716) - 0.5) * 0.5, 1.5 + 2.0 * mh(k, s, 0x717)));
			}
		}
	}

	/** How far slab k's inner and outer edges bulge past the chords between its corners (the pass grows its shape by that). */
	double[] grows(int k) {
		Slab sl = slabs.get(k);
		int j = sl.ring();
		double[][] c = sl.corners();
		double[] mid = sl.centroid();
		return new double[] {past(sl, c[0], c[1], j, mid), past(sl, c[2], c[3], j + 1, mid)};
	}

	private double past(Slab sl, double[] a, double[] b, int j, double[] mid) {
		double ex = b[0] - a[0], ez = b[1] - a[1];
		double l = Math.max(Math.hypot(ex, ez), 1e-9);
		double nx = ez / l, nz = -ex / l;
		if (nx * (mid[0] - a[0]) + nz * (mid[1] - a[1]) > 0.0) {
			nx = -nx;
			nz = -nz;
		}
		int ns = j <= 1 ? 16 : 6;
		double best = 0.0;
		for (int i = 1; i < ns; i++) {
			double th = sl.th0() + (sl.th1() - sl.th0()) * (double) i / (double) ns;
			double r = Math.max(ringR(j, th), 0.6);
			best = Math.max(best, nx * (r * Math.cos(th) - a[0]) + nz * (r * Math.sin(th) - a[1]));
		}
		return best;
	}

	/** The rim: how far out the pit's top edge is at angle `a`. */
	double rim(double a) {
		double[] p = ph;
		return SH_R * (1.0 + 0.07 * Math.sin(3.0 * a + p[0]) + 0.04 * Math.sin(5.0 * a + p[1]) + 0.025 * Math.sin(11.0 * a + p[2])
				+ 0.012 * Math.sin(23.0 * a + p[3]));
	}

	/** Ring j's inner edge at angle `a` (the last ring's outer edge is the rim). */
	double ringR(int j, double a) {
		return ringROn(j, a, rim(a));
	}

	/** As `ringR`, the rim there given. */
	double ringROn(int j, double a, double rim) {
		if (j == 0) {
			return 0.0;
		} else if (j >= rings.size()) {
			return rim;
		}
		Ring r = rings.get(j);
		return r.b() * rim / SH_R + 2.0 * Math.sin(7.0 * a + r.q());
	}

	private double jit(int j, int m) {
		return 0.35 * (mh(m % rings.get(j).n(), seed, 0x710 + j) - 0.5);
	}

	/** The angle of edge m of ring j's sectors (edge n is edge 0 a turn on). */
	double edge(int j, int m) {
		Ring r = rings.get(j);
		return r.th0() + TAU * ((double) m + jit(j, m)) / (double) r.n();
	}

	/** The slab the land at (dx, dz) from the middle is part of (-1: outside the rim). */
	int slabAt(double dx, double dz) {
		double r = Math.hypot(dx, dz);
		double a = Math.atan2(dz, dx);
		return slabOn(r, a, rim(a));
	}

	/** As `slabAt`, at radius r and angle a, the rim there given. */
	int slabOn(double r, double a, double rim) {
		if (r >= rim) {
			return -1;
		}
		// (the ring: from a guess by the mean radii, the wobbles only a few blocks)
		int j = 0;
		while (j + 1 < rings.size() && r * SH_R / rim >= rings.get(j + 1).b() + 3.0) {
			j++;
		}
		while (j > 0 && r < ringROn(j, a, rim)) {
			j--;
		}
		while (j + 1 < rings.size() && r >= ringROn(j + 1, a, rim)) {
			j++;
		}
		Ring ring = rings.get(j);
		int n = ring.n();
		double u = RustMath.remEuclid(a - ring.th0(), TAU) / TAU * (double) n;
		int m0 = Math.min((int) Math.floor(u), n - 1);
		int m;
		if (u < (double) m0 + jit(j, m0)) {
			m = (m0 + n - 1) % n;
		} else if (u >= (double) (m0 + 1) + jit(j, m0 + 1)) {
			m = (m0 + 1) % n;
		} else {
			m = m0;
		}
		return ring.off() + m;
	}

	// ---- the walls' strata bands ----

	/** The strata band a depth `y` (under the target's ground `by`) is in, at a column with band shift `s`: 0 the rim's own, then SH_BAND tall each. */
	static int bandOf(int by, int s, int y) {
		return y > by - SH_TOP_BAND - 1 ? 0 : ((by - SH_TOP_BAND - 1 - y + s) / SH_BAND) + 1;
	}

	/** Band k's lowest and highest y. */
	static int[] bandSpan(int by, int s, int k) {
		if (k == 0) {
			return new int[] {by - SH_TOP_BAND, Integer.MAX_VALUE};
		}
		int hi = by - SH_TOP_BAND - 1 - (k - 1) * SH_BAND + (k == 1 ? 0 : -s);
		int lo = by - SH_TOP_BAND - k * SH_BAND - s;
		return new int[] {lo, hi};
	}

	/** A column's band shift (the strata dip a little round the pit). */
	int shift(double ca, double sa) {
		return (int) RustMath.round(3.0 * vnoise(ca * SH_R + 1000.0, sa * SH_R + 1000.0, 25.0, seed ^ 0x730));
	}

	/** How far out band k's wall is at the angle (ca, sa), y `mid` the band's middle: the rim, cut back or standing out. */
	double bandR(double rim, double ca, double sa, int k, int by, int mid) {
		if (k == 0) {
			return rim;
		}
		double x = ca * SH_R + 1000.0, z = sa * SH_R + 1000.0;
		int kk = k;
		double j = 7.0 * (vnoise(x, z, 10.0, seed ^ (0x720 + kk)) - 0.45) + 3.0 * (vnoise(x, z, 3.5, seed ^ (0x760 + kk)) - 0.5);
		// (the bands under the rim's own cut back no more than SH_OVERHANG past it: the land over them is left standing on what is
		// under it, never out over the pit)
		if (k <= 2) {
			j = Math.min(j, SH_OVERHANG);
		}
		return rim + j - 0.04 * (double) Math.max(by - mid, 0);
	}

	/** What a column of the pit is, band by band, bottom first, from `floorY` up to `top`. */
	List<Band> bands(double r, double a, double rim, int by, int floorY, int top) {
		List<Band> out = new ArrayList<>();
		if (r < rim - SH_IN) {
			// (inside the walls' reach: cut through)
			if (top >= floorY + 1) {
				out.add(new Band(1, floorY + 1, top, true));
			}
			return out;
		}
		double ca = Math.cos(a), sa = Math.sin(a);
		int s = shift(ca, sa);
		int kmax = bandOf(by, s, floorY + 1);
		for (int k = kmax; k >= 0; k--) {
			int[] span = bandSpan(by, s, k);
			int lo = Math.max(span[0], floorY + 1), hi = Math.min(span[1], top);
			if (hi < lo) {
				continue;
			}
			boolean air = r > rim + SH_OUT ? false : r < bandR(rim, ca, sa, k, by, (lo + hi) / 2);
			out.add(new Band(k, lo, hi, air));
		}
		return out;
	}
}
