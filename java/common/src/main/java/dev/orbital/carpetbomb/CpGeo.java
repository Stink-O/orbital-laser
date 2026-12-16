package dev.orbital.carpetbomb;

import static dev.orbital.util.RustMath.bits;
import static dev.orbital.util.RustMath.u32;
import static dev.orbital.util.RustMath.mh;

/**
 * The stick: where each bomb of the Carpet Bomb strikes and when, the bomber's flight, the wind, and the words the pass
 * reads (carpet.rs's `CpGeo`, `cp_bomb_words`, `cp_debris_words` and the CP_* constants; carpetbomb.wgsl keeps them in step).
 * Everything is worked out from the strike's seed and where the player stands.
 *
 * Numbers that are `f32` in the Rust (the times) are floats here, and are widened where the Rust widens them.
 */
public final class CpGeo {
	static final double TAU = 2.0 * Math.PI;

	/** The bombs in the stick, the first one's blast (strike time), the time between them (the last one's a breath longer), the ground between them (blocks), how big the last is. */
	public static final int CP_N = 13;
	static final float CP_T0 = 7.0f;
	/** The bomber: out of the haze this soon, the speed it flies the line's way, the stick let go over CP_RIPPLE seconds from CP_RELEASE. */
	static final float CP_APPEAR = 0.3f;
	static final double CP_PLANE_V = 170.0;
	static final float CP_RELEASE = 4.4f;
	static final float CP_RIPPLE = 1.8f;
	static final float CP_GAP = 0.6f;
	static final float CP_LAST_GAP = 1.0f;
	static final double CP_SPACING = 22.0;
	static final double CP_BIG = 1.55;
	/** The last bomb comes down at least this far (level) from where the player stood. */
	static final double CP_MIN_ME = 100.0;

	/** The table: words 0..16 the header, from CP_B the bombs, CP_BW words each, from CP_DB the debris, CP_DW words a piece, CP_DPB a bomb. */
	static final int CP_B = 16;
	static final int CP_BW = 8;
	public static final int CP_DB = 10496;
	static final int CP_DW = 10;
	static final int CP_DPB = 24;

	/** One bomb: when it strikes, where (from the target's ground point), how big, how far along the line, a hash of its own. */
	static final class Bomb {
		final float t;
		final double x, z, s, along;
		final int h;

		Bomb(float t, double x, double z, double s, double along, int h) {
			this.t = t;
			this.x = x;
			this.z = z;
			this.s = s;
			this.along = along;
			this.h = h;
		}
	}

	/** The shader seed as a u32 hash seed (Rust's saturating `f32 as u32`). */
	final int seed;
	/** The line's way (level, towards the player). */
	final double[] dir;
	final Bomb[] bombs;
	final double windX, windZ;
	/** The bomber's speed along the line. */
	final double vb;

	/** `me`: the player from the target's ground point. */
	CpGeo(float shaderSeed, double[] me) {
		this.seed = u32(shaderSeed);
		int sd = this.seed;
		java.util.function.BiFunction<Integer, Integer, Double> r = (i, k) -> mh(i, sd, 0xcb0 + k);
		double d = Math.hypot(me[0], me[2]);
		double[] u = d > 1.0 ? new double[] {me[0] / d, me[2] / d} : new double[] {0.0, 1.0};
		// (the stick comes in a little off the way they look, from ahead and to one side)
		double phi = (32.0 + 8.0 * r.apply(0, 6)) * (Math.PI / 180.0) * (r.apply(0, 7) < 0.5 ? -1.0 : 1.0);
		double c = StrictMath.cos(phi), s = StrictMath.sin(phi);
		this.dir = new double[] {u[0] * c - u[1] * s, u[0] * s + u[1] * c};
		double[] side = {-dir[1], dir[0]};
		// (the last on the target, or drawn back from them along the way they look if they aimed too close)
		double back = Math.max(CP_MIN_ME - d, 0.0);
		double[] base = {-u[0] * back, -u[1] * back};
		double[] along = new double[CP_N];
		for (int b = CP_N - 2; b >= 0; b--) {
			along[b] = along[b + 1] - (CP_SPACING + 5.0 * (r.apply(b, 0) - 0.5));
		}
		float t = CP_T0;
		double ph = TAU * r.apply(0, 9);
		this.bombs = new Bomb[CP_N];
		for (int b = 0; b < CP_N; b++) {
			boolean last = b == CP_N - 1;
			if (b > 0) {
				t += last ? CP_LAST_GAP : CP_GAP + 0.16f * ((float) (double) r.apply(b, 1) - 0.5f);
			}
			// (a stick falls nearly in a line: it wanders a few blocks across it)
			double lat = last ? 0.0 : 3.0 * StrictMath.sin(0.8 * (double) b + ph) + 2.0 * (r.apply(b, 2) - 0.5);
			double size = last ? CP_BIG : 0.9 + 0.2 * r.apply(b, 3);
			double x = base[0] + dir[0] * along[b] + side[0] * lat, z = base[1] + dir[1] * along[b] + side[1] * lat;
			int h = (int) (long) (mh(b, sd, 0xcb7) * 16_777_216.0);
			bombs[b] = new Bomb(t, x, z, size, x * dir[0] + z * dir[1], h);
		}
		this.vb = (along[CP_N - 2] - along[0]) / (double) (bombs[CP_N - 2].t - bombs[0].t);
		double wa = TAU * r.apply(0, 4);
		double ws = 1.5 + 2.0 * r.apply(0, 5);
		this.windX = StrictMath.cos(wa) * ws;
		this.windZ = StrictMath.sin(wa) * ws;
	}

	/** The table's header and its bombs (see CP_B), `ys` each bomb's ground from the target's (0 until the world answers). */
	int[] bombWords(double[] ys) {
		float[] w = new float[CP_B + CP_N * CP_BW];
		w[0] = CP_N;
		w[1] = (float) dir[0];
		w[2] = (float) dir[1];
		w[3] = (float) windX;
		w[4] = (float) windZ;
		w[5] = (float) vb;
		w[6] = (float) bombs[0].along;
		w[7] = (float) bombs[CP_N - 1].along;
		// (where the line passes the target, across its way: off it only when the stick was drawn back)
		Bomb last = bombs[CP_N - 1];
		double across = last.x * -dir[1] + last.z * dir[0];
		w[8] = (float) (-dir[1] * across);
		w[9] = (float) (dir[0] * across);
		// (the bomber: its speed, the middle of its release and where it is along the line then, when it comes out of the haze)
		w[10] = (float) CP_PLANE_V;
		w[11] = CP_RELEASE + 0.5f * CP_RIPPLE;
		w[12] = CP_RIPPLE;
		w[13] = (float) (bombs[0].along - 40.0);
		w[14] = CP_APPEAR;
		for (int i = 0; i < CP_N; i++) {
			Bomb b = bombs[i];
			int o = CP_B + CP_BW * i;
			w[o] = b.t;
			w[o + 1] = (float) b.x;
			w[o + 2] = (float) b.z;
			w[o + 3] = (float) (ys != null && i < ys.length ? ys[i] : 0.0);
			w[o + 4] = (float) b.s;
			w[o + 5] = (float) b.along;
			w[o + 6] = (float) Integer.remainderUnsigned(b.h, 1000);
		}
		return bits(w);
	}

	/**
	 * The debris each blast throws (as the Payload's, smaller): its bearing, how far out it is torn up, its speed out and up,
	 * when (after its blast), its size, e^(k t0), its spin. Keep in step with carpetbomb.wgsl's cp_chunk.
	 */
	int[] debrisWords() {
		int n = (CP_N + 2) * CP_DPB;
		float[] w = new float[n * CP_DW];
		for (int bi = 0; bi < CP_N; bi++) {
			Bomb bomb = bombs[bi];
			boolean last = bi == CP_N - 1;
			int count = last ? 3 * CP_DPB : CP_DPB;
			for (int j = 0; j < count; j++) {
				int i = bi * CP_DPB + j;
				final int ii = i;
				java.util.function.IntToDoubleFunction h = k -> mh(ii, seed, 0xd00 + k);
				double ang = h.applyAsDouble(1) * TAU;
				double big = h.applyAsDouble(3);
				// (the last's pieces thrown harder and further, bigger)
				double s = bomb.s * (last ? 1.6 : 1.0);
				double r0 = (4.0 + 19.0 * StrictMath.sqrt(h.applyAsDouble(6))) * s;
				boolean far = h.applyAsDouble(7) < 0.2;
				double el = far ? 0.5 + 0.35 * h.applyAsDouble(2) : 0.45 + 0.75 * h.applyAsDouble(2);
				double sp = (far ? 45.0 + 25.0 * h.applyAsDouble(4) : 20.0 + 30.0 * StrictMath.pow(h.applyAsDouble(4), 0.7)) * (1.0 - 0.25 * big)
						* StrictMath.sqrt(s);
				double t0 = r0 / 343.0 + 0.1 * h.applyAsDouble(5);
				double[] row = {StrictMath.cos(ang), StrictMath.sin(ang), r0, StrictMath.cos(el) * sp, StrictMath.sin(el) * sp, t0,
						(0.1 + 0.75 * big * big * big) * StrictMath.sqrt(s), StrictMath.exp(0.06 * t0), 3.0 + 6.0 * h.applyAsDouble(8), 0.0};
				for (int k = 0; k < row.length; k++) {
					w[CP_DW * i + k] = (float) row[k];
				}
			}
		}
		return bits(w);
	}
}
