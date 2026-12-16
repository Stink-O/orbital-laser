package dev.orbital.rod;

import dev.orbital.util.RustMath;
import static dev.orbital.util.RustMath.mh;

/**
 * Where the Rod is and how it moves: the Java side of rod.rs's `RdGeo`, its constants and the hash it shares with the shaders
 * (`pcg` / `mh`, in util/RustMath). It comes plumb out of the sky onto the target (a bright star high overhead at first, faster and faster, the
 * last second very fast), and strikes at RD_HIT on the target's ground. Everything is worked out from the strike's seed.
 *
 * The fields are the Rust struct's, camelCased: `seed`, `dir`, `wind`. Numbers that are `f32` in the Rust (RD_SEEN, RD_HIT) are
 * floats here and widened where the Rust widens them.
 */
public final class RdGeo {
	static final double TAU = 2.0 * Math.PI;
	/** The rod shows high in the sky at RD_SEEN and strikes at RD_HIT, on the target's ground (RD_BURST over it: none). */
	public static final float RD_SEEN = 1.0f;
	public static final float RD_HIT = 7.0f;
	/** The descent's sound (`rod.hiss`) starts this long before the impact, cut on it. */
	public static final float RD_HISS = 5.8f;
	public static final double RD_BURST = 0.0;
	/** How fast the ground carries the strike's shock (blocks a second): five times the air's. */
	public static final double RD_GROUND_V = 5.0 * 343.0;
	private static final double RD_V0 = 250.0;
	private static final double RD_V1 = 1300.0;
	private static final double RD_VP = 3.0;
	private static final double RD_VB = 1000.0;
	private static final double RD_VBP = 10.0;

	/** The shader seed as a u32 hash seed (Rust's saturating `f32 as u32`). */
	public int seed;
	/** The way it comes down (straight down). */
	final double[] dir = {0.0, -1.0, 0.0};
	/** The wind (blocks a second, x then z): the dust drifts with it. */
	public double[] wind;

	static double[] add(double[] a, double[] b, double k) {
		return new double[] {a[0] + b[0] * k, a[1] + b[1] * k, a[2] + b[2] * k};
	}

	/** `me`: the player from the target's ground point (not used: it falls plumb). */
	public RdGeo(float shaderSeed, double[] me) {
		final int sd = RustMath.u32(shaderSeed);
		this.seed = sd;
		double wa = TAU * mh(9, sd, 0xb71);
		double ws = 1.5 + 2.0 * mh(10, sd, 0xb71);
		this.wind = new double[] {StrictMath.cos(wa) * ws, StrictMath.sin(wa) * ws};
	}

	/** How far it still has to go at strike time `t` (none from RD_HIT on). */
	static double left(double t) {
		double seen = (double) RD_SEEN, hit = (double) RD_HIT;
		double tl = hit - seen;
		double w = Math.min((t - seen) / tl, 1.0);
		// (its speed RD_V0 + (RD_V1 - RD_V0) w^RD_VP + RD_VB w^RD_VBP, w the share of the fall gone)
		double wp = Math.max(w, 0.0);
		return tl * (RD_V0 * (1.0 - w) + (RD_V1 - RD_V0) * (1.0 - StrictMath.pow(wp, RD_VP + 1.0)) / (RD_VP + 1.0)
				+ RD_VB * (1.0 - StrictMath.pow(wp, RD_VBP + 1.0)) / (RD_VBP + 1.0));
	}

	/** Where it is at strike time `t` (from the target's ground): at RD_HIT the target's ground. */
	public double[] pos(double t) {
		return add(new double[] {0.0, RD_BURST, 0.0}, dir, -left(t));
	}
}
