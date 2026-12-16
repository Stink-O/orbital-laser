package dev.orbital.carpetbomb;

import dev.orbital.payload.PlLand;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.vnoise;

/** A blast on the land: where (in the world), how big, its crater's wandering edge, and the shapes of what it does (carpet.rs's `Blast`). */
final class CpBlast {
	static final double TAU = 2.0 * Math.PI;
	/** A crater's rim heap reaches this far (in its radii). */
	static final double CP_RIM = 1.6;

	final double cx, cz;
	final float t;
	final double s;
	final double[] ph;
	final int seed;
	/** The last, biggest: its crater wider and deeper, the land flattened, the trees felled and the grass charred further. */
	final boolean big;

	CpBlast(double cx, double cz, float t, double s, double[] ph, int seed, boolean big) {
		this.cx = cx;
		this.cz = cz;
		this.t = t;
		this.s = s;
		this.ph = ph;
		this.seed = seed;
		this.big = big;
	}

	// (a bomb's crater about 25 across and 8 deep, the next ones' overlapping it into a ragged trench; the land flattened to 35,
	// the trees felled to 50, charred to 55. The last's about 65 across and 16 deep, terraced, flattened to 110, felled to 150,
	// charred to 170; all with a size of about 1, the last's 1.55)
	double craterR() {
		return s * (big ? 21.0 : 12.5);
	}

	double craterD() {
		return s * (big ? 10.6 : 8.0);
	}

	double flatR() {
		return s * (big ? 71.0 : 35.0);
	}

	double charR() {
		return s * (big ? 110.0 : 55.0);
	}

	double bandW() {
		return s * (big ? 26.0 : 15.0);
	}

	/** How far round it its land work reaches. */
	double reach() {
		return Math.max(flatR() * 1.13 + bandW(), charR()) + 2.0;
	}

	double killR() {
		return s * (big ? 80.0 : 40.0);
	}

	double wob(double a) {
		return 1.0 + 0.1 * StrictMath.sin(3.0 * a + ph[0]) + 0.06 * StrictMath.sin(5.0 * a + ph[1]) + 0.035 * StrictMath.sin(9.0 * a + ph[2]);
	}

	/** Column (x, z): how far from its middle, which way, how far out in its crater's radii (r, angle, u). */
	double[] at(int x, int z) {
		double dx = x + 0.5 - cx, dz = z + 0.5 - cz;
		double r = StrictMath.hypot(dx, dz);
		double a = StrictMath.atan2(dz, dx);
		double rc = craterR() * wob(a) * (0.94 + 0.12 * vnoise(x, z, 5.0, seed ^ 0x31));
		return new double[] {r, a, r / rc};
	}

	double flat(double a) {
		return flatR() * (1.0 + 0.1 * StrictMath.sin(2.0 * a + ph[2]) + 0.06 * StrictMath.sin(7.0 * a + ph[0]));
	}

	double bowl(double u) {
		if (u >= 1.0) {
			return 0.0;
		}
		double d = craterD() * StrictMath.pow(1.0 - u * u, 0.75);
		if (!big) {
			return d;
		}
		// (the last's walls stepped down in terraces three deep, each lip rounded)
		double k = d / 3.0;
		double fr = k - Math.floor(k);
		double v = Math.max(0.0, Math.min(1.0, (fr - 0.7) / 0.3));
		return (Math.floor(k) + v * v) * 3.0;
	}

	double heap(double u) {
		if (!(u >= 1.0 && u <= CP_RIM)) {
			return 0.0;
		}
		double d = u - 1.12;
		return s * (big ? 2.2 : 1.3) * (2.8 * StrictMath.exp(-(d * d) / 0.05) + 0.5 * (1.0 - (u - 1.0) / (CP_RIM - 1.0)));
	}

	/** How hard it still hits the column at distance r and bearing a in the band past its flattened land: 1 at its inner edge to 0 at its outer (-1: outside it). */
	double bandRa(double r, double a) {
		double e = r - flat(a);
		return e >= 0.0 && e < bandW() ? 1.0 - e / bandW() : -1.0;
	}

	boolean knockedRa(PlLand.Column c, int x, int z, double r, double a) {
		if (!(c.trunk >= 3 && !c.fluid)) {
			return false;
		}
		double p = bandRa(r, a);
		return p >= 0.0 && mh(x * 92_821 ^ z * 68_917, seed, 0x91) < 0.55 * StrictMath.pow(p, 1.3);
	}

	/** When its front reaches column (x, z): its edits go in from the middle out. */
	float waveAt(int x, int z) {
		return t + 0.05f + (float) (StrictMath.hypot(x + 0.5 - cx, z + 0.5 - cz) / 343.0);
	}

	/** The charred grass round it, patchier further out (payload.rs's `charred`): null where it is left. */
	String charred(int x, int z, double r) {
		double n = vnoise(x, z, 6.0, seed ^ 0x71);
		double m = vnoise(x, z, 2.0, seed ^ 0x72);
		double inner = 0.35 * charR();
		double reach = 0.12 + 0.68 * StrictMath.pow(1.0 - Math.max(0.0, Math.min(1.0, (r - inner) / (charR() - inner))), 1.5);
		if (0.55 * n + 0.45 * m > 1.0 - reach) {
			return m > 0.66 ? "minecraft:podzol" : n > 0.7 ? "minecraft:dirt" : "minecraft:coarse_dirt";
		}
		return null;
	}
}
