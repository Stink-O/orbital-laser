package dev.orbital.client.render;

/**
 * The rubble's flight, worked out once a set (package E; gfx/debris.rs's {@code piece}, {@code stop}, {@code fallen} and
 * {@code hashes} on the fork's {@code orrery-engine} branch): the fourteen floats a piece is given become the twenty words the vertex
 * shader ({@code core/orblocks.vsh}, its {@code ORPIECE} half) flies it from on the graphics card, given only the clock. What is worked
 * out here is what the card should not do for every vertex of every frame: the piece's own random numbers (an axis to turn about, an
 * angle to start from, the window of its texture) from its place in the list, and the age at which its underside comes down to its
 * rest height (a root of its flight, found by bracketing and halving).
 *
 * <p>Plain Java, no game classes: the tests (client unit tests, {@code OrFlightTest}) run it without a game, and {@link #state} is the
 * vertex shader's arithmetic written out again for them to read the shader's pictures against.
 */
public final class OrFlight {
	private OrFlight() {}

	/** The floats of a piece as {@code render.set-debris} gives it ({@code OrRender.Piece.STRIDE}). */
	public static final int FLOATS = 14;
	/** The words a piece takes on the card: five texels of four. */
	public static final int WORDS = 20;
	/** A rest height at or under this is never come to (the API's -1e9). */
	public static final float NEVER = -1.0e8f;

	/**
	 * Piece {@code p[at..at+14)} (number {@code index} of the set) as the card's twenty words ({@code out[outAt..]}, floats): start
	 * (x, y, z, born), velocity (x, y, z, gravity), spin axis (x, y, z) and the angle it is born at, size, spin, the age it comes to
	 * rest at ({@link Float#MAX_VALUE}: never) and life, drag, the window of the texture it shows (along each of a side's axes) and its
	 * palette index. False, with {@code out} untouched, for a piece that is never seen: a value that is not a number, no size or life, or
	 * a palette block that is not there.
	 */
	public static boolean pack(int index, float[] p, int at, boolean[] there, float[] out, int outAt) {
		for (int i = 0; i < FLOATS; i++) {
			if (!Float.isFinite(p[at + i])) {
				return false;
			}
		}
		float x = p[at], y = p[at + 1], z = p[at + 2], born = p[at + 3];
		float vx = p[at + 4], vy = p[at + 5], vz = p[at + 6], gravity = p[at + 7];
		float size = p[at + 8], spin = p[at + 9], rest = p[at + 11], life = p[at + 12], drag = p[at + 13];
		// (rounded half away from zero, as the engine's f32::round: in doubles, where the sum with a half is exact)
		float b0 = p[at + 10];
		float block = (float) Math.copySign(Math.floor(Math.abs((double) b0) + 0.5), (double) b0);
		if (size <= 0f || life <= 0f || block < 0f || block >= there.length || !there[(int) block]) {
			return false;
		}
		drag = Math.max(drag, 0f);
		double stopAt = -1.0;
		if (rest > NEVER) {
			// how far from where it started its middle is when its underside is at the rest height
			double floor = (double) rest + 0.5 * (double) size - (double) y;
			stopAt = stop(vy, gravity, drag, floor, life);
		}
		float[] h = hashes(index);
		// an axis anywhere on the sphere
		float up = 2f * h[0] - 1f;
		float turn = (float) (2.0 * Math.PI) * h[1];
		float s = (float) Math.sin(turn), c = (float) Math.cos(turn);
		float outward = (float) Math.sqrt(Math.max(1f - up * up, 0f));
		// a piece smaller than a block shows a window of the texture its size, on the texels of a 16x texture
		float texels = (float) Math.ceil(Math.min(size, 1f) * 16f);
		out[outAt] = x;
		out[outAt + 1] = y;
		out[outAt + 2] = z;
		out[outAt + 3] = born;
		out[outAt + 4] = vx;
		out[outAt + 5] = vy;
		out[outAt + 6] = vz;
		out[outAt + 7] = gravity;
		out[outAt + 8] = outward * c;
		out[outAt + 9] = up;
		out[outAt + 10] = outward * s;
		out[outAt + 11] = (float) (2.0 * Math.PI) * h[2];
		out[outAt + 12] = size;
		out[outAt + 13] = spin;
		out[outAt + 14] = stopAt < 0.0 ? Float.MAX_VALUE : (float) stopAt;
		out[outAt + 15] = life;
		out[outAt + 16] = drag;
		out[outAt + 17] = window(h[3], texels);
		out[outAt + 18] = window(h[4], texels);
		out[outAt + 19] = block;
		return true;
	}

	private static float window(float h, float texels) {
		return Math.min((float) Math.floor(h * (17f - texels)), 16f - texels) / 16f;
	}

	/** Five numbers from 0 to 1 of a piece's own, from its place in the mod's list (splitmix64, the top 24 bits). */
	public static float[] hashes(int index) {
		long state = index & 0xFFFF_FFFFL;
		float[] out = new float[5];
		for (int i = 0; i < 5; i++) {
			state += 0x9E37_79B9_7F4A_7C15L;
			long z = state;
			z = (z ^ (z >>> 30)) * 0xBF58_476D_1CE4_E5B9L;
			z = (z ^ (z >>> 27)) * 0x94D0_49BB_1331_11EBL;
			z ^= z >>> 31;
			out[i] = (float) (z >>> 40) / (float) (1 << 24);
		}
		return out;
	}

	/** How far up a piece thrown at {@code vy} has gone after {@code t} seconds (the shader's {@code travelled}, its height). */
	public static double fallen(double vy, double gravity, double drag, double t) {
		double x = drag * t;
		double e, f;
		if (x < 0.1) {
			e = t * (1.0 - x * (0.5 - x * (1.0 / 6.0 - x / 24.0)));
			f = t * t * (0.5 - x * (1.0 / 6.0 - x * (1.0 / 24.0 - x / 120.0)));
		} else {
			e = -Math.expm1(-x) / drag;
			f = (t - e) / drag;
		}
		return vy * e - gravity * f;
	}

	/**
	 * The age at which a piece comes to rest: the first moment on its way down that it is no higher than {@code floor} over where it
	 * started. One that starts under {@code floor} and rises over it lands as it comes back; one that never gets over it stops as it turns
	 * to fall. -1 if it does not within {@code life} (or a day).
	 */
	public static double stop(double vy, double gravity, double drag, double floor, double life) {
		life = Math.min(life, 86_400.0);
		// when its vertical speed passes zero: the top of a throw (or, under a gravity that lifts, the bottom of a fall)
		double ratio = gravity == 0.0 ? 0.0 : vy / gravity;
		double turn = -1.0;
		if (ratio > 0.0) {
			turn = drag > 0.0 ? Math.log1p(drag * ratio) / drag : ratio;
		}
		// the stretch of its flight it is going down in
		double from, to;
		if (gravity > 0.0) {
			from = turn >= 0.0 ? turn : 0.0;
			to = life;
		} else if (vy < 0.0) {
			from = 0.0;
			to = turn >= 0.0 ? Math.min(turn, life) : life;
		} else {
			return -1.0;
		}
		if (from >= life) {
			return -1.0;
		}
		// how far over the floor it is
		double high = fallen(vy, gravity, drag, from) - floor;
		if (high <= 0.0) {
			return from;
		}
		// a first stretch with the floor in it: a flight is seconds long, a life may be anything
		double above = from, below = Math.min(from + 1.0, to);
		double low = fallen(vy, gravity, drag, below) - floor;
		while (low > 0.0) {
			if (below >= to) {
				return -1.0;
			}
			above = below;
			high = low;
			below = Math.min(from + 2.0 * (below - from), to);
			low = fallen(vy, gravity, drag, below) - floor;
		}
		// halved to within a hundredth of a second, then straight between the two ends (a few dozen microseconds out at most)
		while (below - above > 0.01) {
			double mid = 0.5 * (above + below);
			double h = fallen(vy, gravity, drag, mid) - floor;
			if (h > 0.0) {
				above = mid;
				high = h;
			} else {
				below = mid;
				low = h;
			}
		}
		return above + (below - above) * high / (high - low);
	}

	/**
	 * Where a packed piece is at {@code clock}, as the vertex shader works it out: {@code out} gets the middle (x, y, z, from the
	 * anchor) and the half edge now; false when it is not there (before it is born, or at the end of its life). {@code turned} (nullable, nine
	 * floats) gets the piece's rotation, column by column.
	 */
	public static boolean state(float[] w, int at, float clock, float[] out, float[] turned) {
		float born = w[at + 3];
		float size = w[at + 12], life = w[at + 15], stop = w[at + 14];
		float age = clock - born;
		if (!(age >= 0f && age < life)) {
			return false;
		}
		float moving = Math.min(age, stop);
		float half = 0.5f * size * Math.min(Math.max((life - age) / 0.6f, 0f), 1f);
		double e, f;
		{
			double k = w[at + 16], t = moving, x = k * t;
			if (x < 0.1) {
				e = t * (1.0 - x * (0.5 - x * (1.0 / 6.0 - x / 24.0)));
				f = t * t * (0.5 - x * (1.0 / 6.0 - x * (1.0 / 24.0 - x / 120.0)));
			} else {
				e = (1.0 - Math.exp(-x)) / k;
				f = (t - e) / k;
			}
		}
		out[0] = (float) (w[at] + w[at + 4] * e);
		out[1] = (float) (w[at + 1] + w[at + 5] * e - w[at + 7] * f);
		out[2] = (float) (w[at + 2] + w[at + 6] * e);
		// (one lying still shrinks onto what it lies on)
		if (age >= stop) {
			out[1] -= 0.5f * size - half;
		}
		out[3] = half;
		if (turned != null) {
			rotation(w[at + 8], w[at + 9], w[at + 10], w[at + 11] + w[at + 13] * moving, turned);
		}
		return true;
	}

	/** The shader's {@code rotation(axis, angle)}: a matrix as nine floats, column by column. */
	public static void rotation(float ax, float ay, float az, float angle, float[] m) {
		float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
		float tx = ax * (1f - c), ty = ay * (1f - c), tz = az * (1f - c);
		m[0] = tx * ax + c;
		m[1] = tx * ay + s * az;
		m[2] = tx * az - s * ay;
		m[3] = ty * ax - s * az;
		m[4] = ty * ay + c;
		m[5] = ty * az + s * ax;
		m[6] = tz * ax + s * ay;
		m[7] = tz * ay - s * ax;
		m[8] = tz * az + c;
	}
}
