package dev.orbital.meteor;

import static dev.orbital.util.RustMath.pcg;

/**
 * The Meteor Storm's meteors, worked out once a strike on the client instead of at every pixel: shaders/strike.wgsl's `meteor_storm`
 * called `met_where` (where and when a meteor lands: up to a dozen hashes, sines and a square root), `met_class` and `met_dir` (its way in)
 * three or four times for each of its 72 meteors at every pixel, in two loops over them, and the big one's way in once; none of it depends
 * on the pixel or the clock, only on the strike's seed; nor does each meteor's flicker (a value noise of the clock: four hashes), only on
 * the clock. The port's Meteor Storm pass (tools/build_shader.py's [st tables]: `meteor.fsh`) reads them from a table of the client's own
 * (the storm has none of the server's): from word MT_ROCKS, eight words a meteor, the big one (meteor -1, its way in only) first: x and z
 * off the target, when, its kind (as a float), its way in xyz, and its flicker at this frame's clock (frame).
 *
 * The arithmetic is the WGSL's in f32 (the hashes are integer ones, the same on any machine; its sin, cos and sqrt are the card's, within
 * a few units in the last place of Java's). MtRocksTest holds it to the card's own output of met_where, met_class and met_dir.
 */
public final class MtRocks {
	private MtRocks() {}

	public static final int MET_N = 72;
	public static final int MT_ROCKS = 16;
	public static final int WORDS = MT_ROCKS + 8 * (MET_N + 1);

	static final float TAU = 6.2831853f;
	static final float MET_SPAN = 120.0f;

	/** The table for the strike whose seed (the pass's params[2].x) is `seed`. */
	public static int[] write(float seed) {
		int[] w = new int[WORDS];
		put(w, -1, seed);
		for (int i = 0; i < MET_N; i++) {
			put(w, i, seed);
		}
		return w;
	}

	/** Each meteor's flicker at clock `t` (the pass's now()) into the table `write` made: 0.7 + 0.6 fvnoise(t 13, i 7). */
	public static void frame(int[] w, float t) {
		for (int i = 0; i < MET_N; i++) {
			w[MT_ROCKS + 8 * (i + 1) + 7] = Float.floatToRawIntBits(0.7f + 0.6f * fvnoise(t * 13.0f, (float) i * 7.0f));
		}
	}

	static float fvnoise(float px, float py) {
		float ix = (float) Math.floor(px), iy = (float) Math.floor(py);
		float fx = px - ix, fy = py - iy;
		float ux = fx * fx * (3.0f - 2.0f * fx), uy = fy * fy * (3.0f - 2.0f * fy);
		return mix(mix(fh21(ix, iy), fh21(ix + 1.0f, iy), ux), mix(fh21(ix, iy + 1.0f), fh21(ix + 1.0f, iy + 1.0f), ux), uy);
	}

	static float mix(float a, float b, float t) {
		return a * (1.0f - t) + b * t;
	}

	static void put(int[] w, int i, float seed) {
		int b = MT_ROCKS + 8 * (i + 1);
		float[] u = i < 0 ? dir(-1.0f, seed, 0.42f, 0.0f) : dir(i, seed, 0.62f, 1.0f);
		if (i >= 0) {
			float[] p = where(i, seed);
			w[b] = Float.floatToRawIntBits(p[0]);
			w[b + 1] = Float.floatToRawIntBits(p[1]);
			w[b + 2] = Float.floatToRawIntBits(p[2]);
			w[b + 3] = Float.floatToRawIntBits((float) metClass(i, seed));
		}
		w[b + 4] = Float.floatToRawIntBits(u[0]);
		w[b + 5] = Float.floatToRawIntBits(u[1]);
		w[b + 6] = Float.floatToRawIntBits(u[2]);
	}

	/** met_where: x, z off the target and when (seconds after the fire). */
	static float[] where(int i, float seed) {
		int s = (int) seed;
		if (mh(i, s, 5) < 0.33f) {
			int c = 100 + Math.min((int) (mh(i, s, 6) * 6.0f), 5);
			float ca = mh(c, s, 1) * TAU;
			float cr = 24.0f + (MET_SPAN - 30.0f) * (float) Math.sqrt(mh(c, s, 2));
			float oa = mh(i, s, 7) * TAU;
			float orr = 3.0f + 11.0f * mh(i, s, 8);
			return new float[] {cos(ca) * cr + cos(oa) * orr, sin(ca) * cr + sin(oa) * orr, 3.0f + 8.5f * mh(c, s, 3) + 1.4f * mh(i, s, 9)};
		}
		float a = mh(i, s, 1) * TAU;
		float r = 14.0f + (MET_SPAN - 14.0f) * (float) Math.sqrt(mh(i, s, 2));
		return new float[] {cos(a) * r, sin(a) * r, 2.5f + 9.5f * mh(i, s, 3)};
	}

	static int metClass(int i, float seed) {
		float h = mh(i, (int) seed, 4);
		return h < 0.6f ? 0 : h < 0.87f ? 1 : 2;
	}

	/** met_dir: where a meteor comes from (pointing back up its path). */
	static float[] dir(float fi, float seed, float elev, float spread) {
		float phi = fract(seed * 0.0911f) * TAU + (fh21(fi, 31.0f) - 0.5f) * 0.45f * spread;
		float e = elev + (fh21(fi, 37.0f) - 0.5f) * 0.3f * spread;
		return new float[] {cos(e) * cos(phi), sin(e), cos(e) * sin(phi)};
	}

	static float mh(int i, int seed, int k) {
		return (float) (pcg(i ^ pcg(seed ^ pcg(k))) & 0xFFFFFFFFL) * (float) (1.0 / 4294967296.0);
	}

	static float fh21(float x, float y) {
		int qx = (int) Math.floor(x), qy = (int) Math.floor(y);
		return (float) (pcg(qx ^ pcg(qy)) & 0xFFFFFFFFL) * (float) (1.0 / 4294967295.0);
	}

	static float fract(float x) {
		return x - (float) Math.floor(x);
	}

	static float sin(float x) {
		return (float) Math.sin(x);
	}

	static float cos(float x) {
		return (float) Math.cos(x);
	}
}
