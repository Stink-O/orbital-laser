package dev.orbital.nuke;

import dev.orbital.util.RustMath;
import static dev.orbital.util.RustMath.mh;

/**
 * Where the Nuke's bomb is and how it moves: the Java side of nuke.rs's `NkGeo`, its constants and the hash it shares with
 * the shaders (`pcg` / `mh`, in util/RustMath). Everything is worked out from the strike's seed and where the player stands. It comes in
 * from orbit: a white-hot streak across the sky on a long shallow slant, shedding its heat (NK_COOL), then arcing over into
 * a steep dive onto the burst point, NK_BURST over the target's ground. The path is laid out from its speed and slope
 * against time, then moved so that it ends on the burst point at NK_HIT.
 *
 * The fields are the Rust struct's, camelCased: `seed`, `path`, `wind`. Numbers that are `f32` in the Rust (NK_SEEN, NK_COOL,
 * NK_HIT) are floats here and widened where the Rust widens them, so the path comes out the same bits.
 */
public final class NkGeo {
	static final double TAU = 2.0 * Math.PI;
	/** The bomb shows high in the sky, falls faster from NK_TURN, and bursts at NK_HIT, NK_BURST blocks over the target's ground. */
	public static final float NK_SEEN = 0.8f;
	public static final float NK_TURN = 8.0f;
	public static final float NK_HIT = 11.0f;
	public static final double NK_BURST = 12.0;
	/** The re-entry's heat is shed between NK_COOL - 0.6 and NK_COOL + 1.0. */
	public static final float NK_COOL = 6.0f;
	/** How fast the ground carries the strike's shock (blocks a second): five times the air's. */
	public static final double NK_GROUND_V = 5.0 * 343.0;
	private static final double NK_GEO_DT = 0.005;

	/** The shader seed as a u32 hash seed (Rust's saturating `f32 as u32`). */
	public int seed;
	/** Where it is every NK_GEO_DT seconds from NK_SEEN (from the target's ground), the last at NK_HIT. */
	public double[][] path;
	/** The wind (blocks a second, x then z): the trail and the cloud drift with it. */
	public double[] wind;

	static double[] add(double[] a, double[] b, double k) {
		return new double[] {a[0] + b[0] * k, a[1] + b[1] * k, a[2] + b[2] * k};
	}

	static double len(double[] a) {
		return Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
	}

	private static double sstep(double a, double b, double x) {
		double t = Math.max(0.0, Math.min(1.0, (x - a) / (b - a)));
		return t * t * (3.0 - 2.0 * t);
	}

	public NkGeo() {}

	/** `me`: the player from the target's ground point. */
	public NkGeo(float shaderSeed, double[] me) {
		final int sd = RustMath.u32(shaderSeed);
		this.seed = sd;
		java.util.function.IntToDoubleFunction r = k -> mh(k, sd, 0x9b1);
		double d = Math.hypot(me[0], me[2]);
		double[] u = d > 1.0 ? new double[] {me[0] / d, 0.0, me[2] / d} : new double[] {0.0, 0.0, 1.0};
		// (it comes from beyond the target and off to one side, 50 to 65 degrees round from straight beyond it, so it
		// crosses the sky as the player looks, coming towards them)
		double side = r.applyAsDouble(1) < 0.5 ? -1.0 : 1.0;
		double phi = (50.0 + 15.0 * r.applyAsDouble(2)) * (Math.PI / 180.0) * side;
		double c = StrictMath.cos(phi), s = StrictMath.sin(phi);
		double[] from = {-u[0] * c + u[2] * s, 0.0, -u[2] * c - u[0] * s};
		double wa = TAU * r.applyAsDouble(9);
		double ws = 2.0 + 2.0 * r.applyAsDouble(10);
		// (its speed and its slope below the level against time: hypersonic and shallow, slowing harder as the air
		// thickens; then arcing over into a steep dive, gathering speed all the way down)
		double v0 = 410.0 + 60.0 * r.applyAsDouble(3);
		double g0 = (6.0 + 4.0 * r.applyAsDouble(4)) * (Math.PI / 180.0);
		final double seen = (double) NK_SEEN, cool = (double) NK_COOL, hit = (double) NK_HIT;
		final double a18 = 18.0 * (Math.PI / 180.0), a75 = 75.0 * (Math.PI / 180.0);
		int n = (int) Math.floor((hit - seen) / NK_GEO_DT + 0.5);
		double[][] pts = new double[n + 1][];
		double[] p = {0.0, 0.0, 0.0};
		pts[0] = p;
		for (int i = 0; i < n; i++) {
			double t = seen + NK_GEO_DT * (i + 0.5);
			double w = Math.max(0.0, Math.min(1.0, (t - seen) / (cool - seen)));
			double hyper = v0 - (v0 - 140.0) * StrictMath.pow(w, 1.5);
			double dive = 140.0 + 195.0 * StrictMath.pow(Math.max(0.0, Math.min(1.0, (t - cool) / (hit - cool))), 1.7);
			double v = t < cool ? hyper : dive;
			double a0 = g0 + (a18 - g0) * w * w;
			double a = a0 + (a75 - a18) * sstep(cool + 1.2, cool + 3.4, t);
			double ca = StrictMath.cos(a), sa = StrictMath.sin(a);
			p = add(p, new double[] {-from[0] * ca, -sa, -from[2] * ca}, v * NK_GEO_DT);
			pts[i + 1] = p;
		}
		double[] shift = add(new double[] {0.0, NK_BURST, 0.0}, p, -1.0);
		for (int i = 0; i < pts.length; i++) {
			pts[i] = add(pts[i], shift, 1.0);
		}
		this.path = pts;
		this.wind = new double[] {StrictMath.cos(wa) * ws, StrictMath.sin(wa) * ws};
	}

	/** Where it is at strike time `t` (from the target's ground), from NK_SEEN to NK_HIT: at NK_HIT the burst point. */
	public double[] pos(double t) {
		if (t >= (double) NK_HIT) {
			return path[path.length - 1];
		}
		double u = Math.max(0.0, Math.min((double) (path.length - 1), (t - (double) NK_SEEN) / NK_GEO_DT));
		int i = Math.min((int) Math.floor(u), path.length - 2);
		double f = u - i;
		return add(path[i], add(path[i + 1], path[i], -1.0), f);
	}
}
