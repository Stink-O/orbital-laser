package dev.orbital.crystalbloom;

import static dev.orbital.crystalbloom.CbGeo.BOWL_D;
import static dev.orbital.crystalbloom.CbGeo.FAMILY;
import static dev.orbital.crystalbloom.CbGeo.SINK;
import static dev.orbital.crystalbloom.CbGeo.STUMP;
import static dev.orbital.crystalbloom.CbUtil.TAU;
import static dev.orbital.crystalbloom.CbUtil.dot;
import static dev.orbital.crystalbloom.CbUtil.h3;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.Blocks;
import dev.orbital.crystalbloom.CbChunk.Plane;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/** A crystal as blocks (`CbSolid`): a convex solid given by its planes (in its own frame round `b`), and its colour. */
final class CbSolid {
	double[] b;
	final double[] e1, a, e2;
	final List<Plane> planes;
	/** How far out round `b` it reaches across the land. */
	final double reach;
	/** Its radius, how far its sides are from its axis. */
	final double r;
	final int family;
	/** How jagged its broken top is (blocks; 0: cut clean, or no break), and the seed for it. */
	final double jag;
	final int seed;
	/** Whether it rests where its foot is on the ground (a crystal round a stump's foot), rather than standing where its spire stood. */
	final boolean rests;

	CbSolid(double[] b, double[] e1, double[] a, double[] e2, List<Plane> planes, double reach, double r, int family, double jag, int seed,
			boolean rests) {
		this.b = b;
		this.e1 = e1;
		this.a = a;
		this.e2 = e2;
		this.planes = planes;
		this.reach = reach;
		this.r = r;
		this.family = family;
		this.jag = jag;
		this.seed = seed;
		this.rests = rests;
	}

	/** A copy standing at height `by` (its foot). */
	CbSolid at(double by) {
		return new CbSolid(new double[] {b[0], by, b[2]}, e1, a, e2, planes, reach, r, family, jag, seed, rests);
	}

	private double[] local(double[] q) {
		return new double[] {dot(q, e1), dot(q, a), dot(q, e2)};
	}

	/** Where the column at (x, z) runs through it: from y0 to y1 up from b (null: it misses). */
	double[] span(double x, double z) {
		double[] o = local(new double[] {x - b[0], 0.0, z - b[2]});
		double[] d = {e1[1], a[1], e2[1]};
		double t0 = -1e9, t1 = 1e9;
		// (its broken top raised in shards and splinters: up to `jag` over the cut, highest towards its middle)
		double lift;
		if (jag > 0.0) {
			double ax = Math.hypot(o[0], o[2]) / Math.max(r, 1.0);
			double n1 = vnoise(x, z, 2.3, seed ^ 0x530);
			double n2 = vnoise(x, z, 5.5, seed ^ 0x531);
			lift = jag * (0.35 * n2 + 0.65 * n1 * n1) * (1.0 - 0.6 * Math.min(ax, 1.0));
		} else {
			lift = 0.0;
		}
		int last = planes.size() - 1;
		for (int pi = 0; pi <= last; pi++) {
			Plane pl = planes.get(pi);
			double w = pi == last ? pl.w() + lift : pl.w();
			double dn = dot(pl.n(), d);
			double num = w - dot(pl.n(), o);
			if (Math.abs(dn) < 1e-9) {
				if (num < 0.0) {
					return null;
				}
				continue;
			}
			double t = num / dn;
			if (dn < 0.0) {
				t0 = Math.max(t0, t);
			} else {
				t1 = Math.min(t1, t);
			}
		}
		return t0 < t1 ? new double[] {t0, t1} : null;
	}

	/** How far (x, y, z) up from b is inside its sides (the nearest of the first six planes), and from its axis. */
	double[] depth(double x, double y, double z) {
		double[] q = local(new double[] {x - b[0], y, z - b[2]});
		double side = Double.MAX_VALUE;
		for (int k = 0; k < 6; k++) {
			Plane pl = planes.get(k);
			side = Math.min(side, (pl.w() - dot(pl.n(), q)) / Math.sqrt(dot(pl.n(), pl.n())));
		}
		return new double[] {side, Math.hypot(q[0], q[2])};
	}

	/**
	 * Its blocks in column (x, z), from no lower than `floor` (in the world): a glassy skin a block or two thick, bands across
	 * it, its body, a glowing heart down its middle. `rel` (null: none): put them counted from the column's ground (the ground
	 * taken to be `rel`, the first air over it), for a piece lying on the land.
	 */
	void column(Blocks bl, int x, int z, int floor, int sky, Integer rel) {
		double fx = x + 0.5, fz = z + 0.5;
		double[] sp = span(fx, fz);
		if (sp == null) {
			return;
		}
		double y0 = sp[0], y1 = sp[1];
		double by = b[1];
		int lo = Math.max((int) Math.ceil(by + y0 - 0.5), floor);
		int hi = Math.min((int) Math.floor(by + y1 - 0.5), sky);
		if (hi < lo) {
			return;
		}
		double[] sa = depth(fx, (y0 + y1) * 0.5, fz);
		double side = sa[0], ax = sa[1];
		String[] fam = FAMILY[family];
		String body = fam[0], skin = fam[1], band = fam[2], heart = fam[3];
		int off = rel == null ? 0 : rel;
		boolean surface = rel != null;
		// (in coherent zones, not bands: the glassy skin a block or so thick with patches of the band's colour through it, the
		// body with veins of it, the heart glowing all the way up)
		double z0 = vnoise(fx, fz, 6.0, seed ^ 0x532 ^ family);
		int y = lo;
		while (y <= hi) {
			// (a zone at a time, three blocks up)
			double fy = y;
			double zone = 0.6 * z0 + 0.4 * tri(fy * 0.12 + fx * 0.07 - fz * 0.06) * tri(fy * 0.04 - fx * 0.035 + fz * 0.09 + 0.5) * 1.6;
			String blk;
			if (side < 1.3) {
				blk = zone > 0.68 ? band : skin;
			} else if (ax < r * 0.22) {
				blk = heart;
			} else if (zone > 0.78) {
				blk = band;
			} else {
				blk = body;
			}
			int top = Math.min(y + 2 - Math.floorMod(y, 3), hi);
			bl.put(x, z, y - off, top - off, blk, null, surface);
			y = top + 1;
		}
	}

	private static double tri(double v) {
		return Math.abs(RustMath.remEuclid(v, 2.0) - 1.0);
	}

	/** The stump spire i leaves (cut at its break), or null (the heart shatters whole). `point`: the target. */
	static CbSolid stump(int i, float seed, double[] point) {
		double[] p = CbGeo.place(i, seed);
		double[] f = CbGeo.form(i, seed, p);
		double[] br = CbGeo.brk(i, seed, p[3]);
		if (br[0] < 0.5) {
			return null;
		}
		int s = RustMath.u32(seed);
		double hue = CbGeo.hue(i, seed, p);
		double[] a = {StrictMath.sin(f[1]) * StrictMath.cos(f[2]), StrictMath.cos(f[1]), StrictMath.sin(f[1]) * StrictMath.sin(f[2])};
		double[][] fr = CbGeo.frame(a, f[3]);
		// (only its heart: the rest of it shatters; strike.wgsl's CB_STUMP)
		double r = f[0] * STUMP, h = p[3];
		double rt = r * 0.8;
		double tip = Math.min(f[0] * 0.8 * (1.3 + 1.5 * mh(i, s, 24)), h + SINK * 0.5);
		double hb = h - tip;
		double tp = (r - rt) / Math.max(hb + SINK, 1.0);
		double[] apex = {(mh(i, s, 21) - 0.5) * 0.7, (mh(i, s, 22) - 0.5) * 0.7};
		List<Plane> planes = new ArrayList<>();
		for (int k = 0; k < 6; k++) {
			double th = k * Math.PI / 3.0;
			double sk = 1.0 + 0.35 * (RustMath.remEuclid(hue * 91.7 + k * 0.618, 1.0) - 0.5);
			planes.add(new Plane(new double[] {StrictMath.cos(th), tp, StrictMath.sin(th)}, (r - tp * SINK) * sk));
		}
		for (int k = 0; k < 6; k++) {
			double th = k * Math.PI / 3.0;
			double m = (rt - (StrictMath.cos(th) * apex[0] + StrictMath.sin(th) * apex[1]) * rt) / Math.max(tip, 0.5);
			planes.add(new Plane(new double[] {StrictMath.cos(th), m, StrictMath.sin(th)}, rt + m * hb));
		}
		planes.add(new Plane(new double[] {0.0, -1.0, 0.0}, SINK));
		planes.add(new Plane(new double[] {br[1], 1.0, br[2]}, br[0]));
		double reach = r * 1.3 + (br[0] + SINK) * StrictMath.sin(f[1]) + 2.0;
		return new CbSolid(new double[] {point[0] + p[0], point[1], point[2] + p[1]}, fr[0], a, fr[1], planes, reach + r * 0.9, r, CbGeo.family(hue),
				RustMath.clamp(r * 0.9, 3.0, 12.0), s ^ i, false);
	}

	/** A small crystal: a hexagonal prism `r` round and `h` tall from its foot `b`, pointed, run `sink` into the ground. */
	static CbSolid hex(double[] b, double[] a, double rot, double r, double h, double sink, int family, int seed) {
		double[][] fr = CbGeo.frame(a, rot);
		double tip = r * 1.7;
		double hb = h - tip;
		List<Plane> planes = new ArrayList<>();
		for (int k = 0; k < 6; k++) {
			double th = k * Math.PI / 3.0;
			planes.add(new Plane(new double[] {StrictMath.cos(th), 0.0, StrictMath.sin(th)}, r));
		}
		for (int k = 0; k < 6; k++) {
			double th = k * Math.PI / 3.0;
			double m = r / tip;
			planes.add(new Plane(new double[] {StrictMath.cos(th), m, StrictMath.sin(th)}, r + m * hb));
		}
		planes.add(new Plane(new double[] {0.0, -1.0, 0.0}, sink));
		double lean = StrictMath.acos(RustMath.clamp(a[1], -1.0, 1.0));
		return new CbSolid(b, fr[0], a, fr[1], planes, r * 1.3 + (h + sink) * StrictMath.sin(lean) + 2.0, r, family, 0.0, seed, true);
	}

	/** The crystals clustered round the foot of spire i's stump, leaning out from it, standing on the crater's floor. */
	static List<CbSolid> cluster(int i, float seed, double[] point, CbSolid st) {
		int s = RustMath.u32(seed);
		double[] p = CbGeo.place(i, seed);
		int n = 4 + (int) (mh(i, s, 40) * 5.0);
		List<CbSolid> out = new ArrayList<>();
		for (int k = 0; k < n; k++) {
			double[] h = h3(i * 16 + k, 540, s);
			double ang = h[0] * TAU;
			double d = st.r * (1.05 + 0.5 * h[1]) + 1.0;
			double x = p[0] + StrictMath.cos(ang) * d, z = p[1] + StrictMath.sin(ang) * d;
			double dep = Math.min((double) CbGeo.depth(x, z, s, 200), BOWL_D + 2.0);
			double lean = 0.3 + 0.6 * h[2];
			double la = ang + (h[1] - 0.5) * 0.8;
			double[] a = {StrictMath.sin(lean) * StrictMath.cos(la), StrictMath.cos(lean), StrictMath.sin(lean) * StrictMath.sin(la)};
			double r = 1.0 + 2.2 * h[1] * h[1];
			int fam = h[2] > 0.8 ? (st.family + 1) % 6 : st.family;
			out.add(hex(new double[] {point[0] + x, point[1] - dep, point[2] + z}, a, h[0] * 9.0, r, 4.0 + r * 3.0 + 6.0 * h[0], 3.0, fam, s ^ k));
		}
		return out;
	}
}
