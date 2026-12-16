package dev.orbital.payload;

import static dev.orbital.util.RustMath.u32;
import static dev.orbital.util.RustMath.mh;

/**
 * Where the Payload's object is and how it moves: the Java side of payload.rs's `PlGeo`, its constants and the hash it
 * shares with payload.wgsl (`pcg` / `mh`, in util/RustMath). Everything is worked out from the strike's seed and where the player stands.
 *
 * Numbers that are `f32` in the Rust (PL_SEEN, PL_HIT) are floats here, and are widened where the Rust widens them, so the
 * path comes out the same bits.
 */
public final class PlGeo {
	static final double TAU = 2.0 * Math.PI;
	/** The object shows (fading in) high in the sky, starts its fast final descent, and strikes. */
	public static final float PL_SEEN = 3.0f;
	public static final float PL_TURN = 10.6f;
	public static final float PL_HIT = 13.6f;
	/** How long the dive's sound runs before its cut-off. */
	public static final float PL_DIVE_SND = 3.0f;
	/** How fast the ground carries the strike's shock (blocks a second). */
	public static final double PL_GROUND_V = 5.0 * 343.0;

	/** The arc's shape: at its start it already falls this much of its slope at the end. */
	private static final double PL_GLIDE = 0.25;
	/** How much of the way it crawls over the sky, the rest coming faster and faster. */
	private static final double PL_CRAWL = 0.42;
	private static final double PL_RUSH = 3.5;

	/** The shader seed as a u32 hash seed (Rust's saturating `f32 as u32`). */
	public final int seed;
	private final double[] dir;
	private final double dh, y0;
	/** The wind (blocks a second, x and z): the trail and the column drift with it. */
	public final double windX, windZ;

	/** `me`: the player from the target's ground point. */
	public PlGeo(float shaderSeed, double[] me) {
		this.seed = u32(shaderSeed);
		int sd = this.seed;
		java.util.function.IntToDoubleFunction r = k -> mh(k, sd, 0x9a1);
		double d = Math.hypot(me[0], me[2]);
		// (from the target towards the player)
		double[] u = d > 1.0 ? new double[] {me[0] / d, 0.0, me[2] / d} : new double[] {0.0, 0.0, 1.0};
		// it comes from beyond the target and well off to one side (50 to 65 degrees round from straight beyond it)
		double side = r.applyAsDouble(1) < 0.5 ? -1.0 : 1.0;
		double phi = (50.0 + 15.0 * r.applyAsDouble(2)) * (Math.PI / 180.0) * side;
		double c = StrictMath.cos(phi), s = StrictMath.sin(phi);
		this.dir = new double[] {-u[0] * c + u[2] * s, 0.0, -u[2] * c - u[0] * s};
		double wa = TAU * r.applyAsDouble(9);
		double ws = 2.0 + 2.5 * r.applyAsDouble(10);
		this.dh = 1150.0 + 300.0 * r.applyAsDouble(3);
		this.y0 = 1100.0 + 200.0 * r.applyAsDouble(4);
		this.windX = StrictMath.cos(wa) * ws;
		this.windZ = StrictMath.sin(wa) * ws;
	}

	static double[] add(double[] a, double[] b, double k) {
		return new double[] {a[0] + b[0] * k, a[1] + b[1] * k, a[2] + b[2] * k};
	}

	static double len(double[] a) {
		return Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
	}

	/** How far along the arc it is at strike time `t`, 0 as it shows to 1 as it strikes. */
	private static double along(double t) {
		double w = Math.max(0.0, Math.min(1.0, (t - (double) PL_SEEN) / (double) (PL_HIT - PL_SEEN)));
		return PL_CRAWL * w + (1.0 - PL_CRAWL) * StrictMath.pow(w, PL_RUSH);
	}

	/** Where it is at strike time `t` (from the target's ground), from PL_SEEN to PL_HIT. */
	public double[] pos(double t) {
		double u = along(t);
		double y = y0 * (1.0 - (PL_GLIDE * u + (1.0 - PL_GLIDE) * u * u));
		return add(new double[] {0.0, y, 0.0}, dir, dh * (1.0 - u));
	}
}
