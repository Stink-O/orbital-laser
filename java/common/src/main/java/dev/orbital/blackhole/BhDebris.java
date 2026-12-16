package dev.orbital.blackhole;

import static dev.orbital.util.RustMath.pcg;

/**
 * The Black Hole's debris, worked out once a frame on the client instead of at every pixel: shaders/strike.wgsl's `singularity` called
 * `debris_piece` (two hashes, the fall in, the tides, the slingshot round the hole, the throw outwards as it evaporates) for each of its
 * 160 pieces at every pixel, and none of it depends on the pixel, only on the strike's clock and its numbers (target, block, facing,
 * seed). The port's Black Hole pass (tools/build_shader.py's [st tables]: `blackhole.fsh`) reads the answers from a table of the
 * client's own (the Black Hole has none of the server's): from word BH_PC, PC_STRIDE words a piece; and from word BH_G, in ten groups of
 * sixteen pieces, each group's live pieces and the ball their own balls (the pass's quick reject: `mid`, `reach`) lie in, so a ray that
 * misses a group's ball skips its pieces.
 *
 * The arithmetic is the WGSL's, operation for operation in f32: its sin, cos, pow and sqrt are the card's (within a few units in the last
 * place of Java's), and the card may fuse a multiply and an add. Places are from the target, not the camera (the pass adds the target's
 * offset from the camera): the same to the card's rounding. BhDebrisTest holds it to the card's own output of debris_piece.
 */
public final class BhDebris {
	private BhDebris() {}

	public static final int DEBRIS = 160;
	public static final int NG = 10;
	public static final int G_AT = 16;
	public static final int GW = 24;
	public static final int PC_AT = 256;
	public static final int PC_STRIDE = 16;
	public static final int WORDS = PC_AT + DEBRIS * PC_STRIDE;

	static final float TAU = 6.2831853f;
	static final float T_FIRE = 4.0f;
	static final float HOLE_H = 28.0f;
	static final float BH_END = 10.0f;
	static final float BH_RS = 3.6f;

	/**
	 * The table for clock `t` (the pass's now()) and the strike's numbers as the pass has them in its params: the target (tx, ty, tz),
	 * the facing (wing), the seed and the hit block's y (by). `words` is the table to write into (WORDS long, or null for a new one).
	 */
	public static int[] write(int[] words, float t, float tx, float ty, float tz, float wing, float seed, float by) {
		int[] w = words != null && words.length >= WORDS ? words : new int[WORDS];
		float fireT = t - T_FIRE;
		boolean fired = fireT > 0.0f;
		float ft = Math.max(fireT, 0.0f);
		if (!fired) {
			for (int g = 0; g < NG; g++) {
				w[G_AT + GW * g] = 0;
			}
			return w;
		}
		// (the frame's horizon and disk, as singularity has them)
		float left = sat((BH_END - ft) / 1.6f);
		float life = smoothstep(0.0f, 0.07f, ft) * pow(left, 0.4f);
		float ringIn = 0.12f * exp(-ft * 6.0f);
		float rs = BH_RS * life * (1.0f + ringIn + 0.03f * sin(t * 5.0f));
		float c = cos(wing), s = sin(wing);
		float[] n = normalize(0.32f * c, 1.0f, 0.32f * s);
		float[] r = new float[PC_STRIDE];
		float[] mids = new float[DEBRIS * 4];
		boolean[] live = new boolean[DEBRIS];
		for (int i = 0; i < DEBRIS; i++) {
			piece(i, ft, seed, tx, ty, tz, by, n, rs, r);
			for (int k = 0; k < PC_STRIDE; k++) {
				w[PC_AT + PC_STRIDE * i + k] = Float.floatToRawIntBits(r[k]);
			}
			live[i] = r[8] >= 0.01f;
			if (live[i]) {
				float hs = debrisBig(i, seed) ? 1.0f : 0.5f;
				float far = Math.abs(r[6]) * hs;
				mids[4 * i] = r[0] + r[3] * far;
				mids[4 * i + 1] = r[1] + r[4] * far;
				mids[4 * i + 2] = r[2] + r[5] * far;
				mids[4 * i + 3] = hs * 1.8f + far;
			}
		}
		for (int g = 0; g < NG; g++) {
			int gb = G_AT + GW * g;
			int cnt = 0;
			float lx = Float.MAX_VALUE, ly = Float.MAX_VALUE, lz = Float.MAX_VALUE, hx = -Float.MAX_VALUE, hy = -Float.MAX_VALUE, hz = -Float.MAX_VALUE;
			for (int i = g * 16; i < g * 16 + 16; i++) {
				if (!live[i]) {
					continue;
				}
				w[gb + 5 + cnt++] = i;
				float m = mids[4 * i + 3];
				lx = Math.min(lx, mids[4 * i] - m);
				hx = Math.max(hx, mids[4 * i] + m);
				ly = Math.min(ly, mids[4 * i + 1] - m);
				hy = Math.max(hy, mids[4 * i + 1] + m);
				lz = Math.min(lz, mids[4 * i + 2] - m);
				hz = Math.max(hz, mids[4 * i + 2] + m);
			}
			w[gb] = cnt;
			if (cnt == 0) {
				continue;
			}
			// (the ball round the group's own balls: its middle the middle of their box, its radius the farthest of them from it, and a
			// margin for the card's rounding of the ray's distance from it)
			double cx = 0.5 * ((double) lx + hx), cy = 0.5 * ((double) ly + hy), cz = 0.5 * ((double) lz + hz);
			double rad = 0.0;
			for (int i = g * 16; i < g * 16 + 16; i++) {
				if (live[i]) {
					double dx = mids[4 * i] - cx, dy = mids[4 * i + 1] - cy, dz = mids[4 * i + 2] - cz;
					rad = Math.max(rad, Math.sqrt(dx * dx + dy * dy + dz * dz) + mids[4 * i + 3]);
				}
			}
			w[gb + 1] = Float.floatToRawIntBits((float) cx);
			w[gb + 2] = Float.floatToRawIntBits((float) cy);
			w[gb + 3] = Float.floatToRawIntBits((float) cz);
			w[gb + 4] = Float.floatToRawIntBits((float) (rad * 1.001 + 0.05));
		}
		return w;
	}

	/**
	 * debris_piece for piece i at `ft` seconds after the fire, into `out`: c (from the target) xyz, u xyz, k, glow, alive, tide (r0, l0,
	 * u, lag), r, then 0s; alive 0 before it is torn out.
	 */
	static void piece(int i, float ft, float seed, float tx, float ty, float tz, float by, float[] n, float rs, float[] out) {
		java.util.Arrays.fill(out, 0.0f);
		out[4] = 1.0f;
		out[6] = 1.0f;
		float fi = i;
		float tRip = debrisT(fi);
		float s = Math.min(ft, BH_END) - tRip;
		if (s <= 0.0f) {
			return;
		}
		float a0 = fract(fi * 0.381966f + seed * 0.1137f) * TAU;
		float r0 = 35.0f + 15.0f * fract(fi * 0.618034f + seed * 0.1234f);
		boolean big = debrisBig(i, seed);
		float h1 = fh21(fi, seed + 5.0f);
		float h2 = fh21(fi, seed + 9.0f);
		float tIn = 2.6f + 1.4f * h2;
		boolean flung = h1 < 0.28f;
		float uF = 0.5f + 0.2f * h2;
		float ub = s / tIn;
		float l0 = big ? 2.0f : 1.0f;
		float q = (r0 + l0) / r0;
		float lag = q * sqrt(q);
		float u = Math.min(ub, flung ? uF : lag);
		// (the disk's plane)
		float[] e1 = normalize(1.0f - n[0] * n[0], -n[1] * n[0], -n[2] * n[0]);
		float e1z = e1[2];
		float[] e2 = normalize(-n[0] * n[2] - e1[0] * e1z, -n[1] * n[2] - e1[1] * e1z, 1.0f - n[2] * n[2] - e1[2] * e1z);
		float rsn = Math.max(rs, 0.6f);
		float r = r0 * pow(Math.max(1.0f - u * u, 0.0f), 0.6667f);
		float th = a0 - (3.0f + 3.0f * h1) * u * u;
		float lift = smoothstep(0.0f, 0.45f, u);
		float ca0 = cos(a0), sa0 = sin(a0);
		float off = big ? 0.0f : 0.5f;
		float srcx = (float) Math.floor(tx + ca0 * r0) + off;
		float srcz = (float) Math.floor(tz + sa0 * r0) + off;
		float gy = by + off;
		// (from the target: ground = src - cam, ground_r = tgt - cam + ..., dp = H + ..., the target's offset from the camera left out)
		float gx = srcx - tx, gyy = gy - ty, gz = srcz - tz;
		float cth = cos(th), sth = sin(th);
		float grx = cth * r, gry = gy - ty, grz = sth * r;
		float m = smoothstep(0.0f, 0.15f, u);
		float gpx = mix(gx, grx, m), gpy = mix(gyy, gry, m), gpz = mix(gz, grz, m);
		float dpx = (e1[0] * cth + e2[0] * sth) * r;
		float dpy = HOLE_H + (e1[1] * cth + e2[1] * sth) * r;
		float dpz = (e1[2] * cth + e2[2] * sth) * r;
		float cx = mix(gpx, dpx, lift);
		float cy = mix(gpy, dpy, lift) + sin(lift * 3.14159f) * 7.0f;
		float cz = mix(gpz, dpz, lift);
		float alive = smoothstep(0.0f, 0.05f, s);
		float stretch = (!flung || ub < uF) ? -tideMax(r0, l0, r, u, lag) : 1.0f;
		if (flung && ub > uF) {
			float dt = (ub - uF) * tIn;
			float tdx = e1[0] * sth - e2[0] * cth, tdy = e1[1] * sth - e2[1] * cth, tdz = e1[2] * sth - e2[2] * cth;
			cx = cx + (tdx * 65.0f + n[0] * 16.0f) * dt;
			cy = cy + (tdy * 65.0f + n[1] * 16.0f) * dt;
			cz = cz + (tdz * 65.0f + n[2] * 16.0f) * dt;
			alive = alive * (1.0f - smoothstep(2.5f, 4.0f, dt));
			stretch = 1.0f;
		} else if (!flung) {
			alive = alive * (1.0f - (ub >= lag ? 1.0f : 0.0f));
		}
		if (ft > BH_END) {
			float ef = ft - BH_END;
			float[] d = normalize(cx, cy - HOLE_H, cz);
			cx = cx + d[0] * ef * 70.0f;
			cy = cy + d[1] * ef * 70.0f;
			cz = cz + d[2] * ef * 70.0f;
			alive = alive * (1.0f - smoothstep(1.0f, 2.5f, ef));
			stretch = 1.0f;
		}
		float[] uu = normalize(cx + 1.0e-4f, cy - HOLE_H + 1.0e-4f, cz + 1.0e-4f);
		out[0] = cx;
		out[1] = cy;
		out[2] = cz;
		out[3] = uu[0];
		out[4] = uu[1];
		out[5] = uu[2];
		out[6] = stretch;
		out[7] = ((flung && ub > uF) ? 0.0f : smoothstep(rsn * 4.0f, rsn * 1.2f, r)) * (ft <= BH_END ? 1.0f : 0.0f);
		out[8] = alive;
		out[9] = r0;
		out[10] = l0;
		out[11] = u;
		out[12] = lag;
		out[13] = r;
	}

	static float debrisT(float fi) {
		return 0.4f + 6.0f * fi / (float) DEBRIS + 0.3f * fract(fi * 0.7548777f);
	}

	static boolean debrisBig(int i, float seed) {
		return fract((float) i * 0.2763932f + seed * 0.0517f) > 0.78f;
	}

	static float tideMax(float r0, float l0, float r, float u, float lag) {
		float rt = (r0 + l0) / r0 * r * (1.0f + 1.3333f * u * u * (1.0f - 1.0f / lag) / Math.max(1.0f - u * u, 1.0e-4f));
		return u > 0.97f ? 6.0f : clamp((rt - r) / l0, 1.0f, 6.0f);
	}

	// ---- the WGSL's helpers, in f32 (its `pcg`: util/RustMath's) ----

	/** fh21: the hash of the floors of (x, y), as the WGSL's (an integer hash, the same on any machine). */
	static float fh21(float x, float y) {
		int qx = (int) Math.floor(x), qy = (int) Math.floor(y);
		return (float) (pcg(qx ^ pcg(qy)) & 0xFFFFFFFFL) * (float) (1.0 / 4294967295.0);
	}

	static float fract(float x) {
		return x - (float) Math.floor(x);
	}

	static float sat(float x) {
		return Math.min(Math.max(x, 0.0f), 1.0f);
	}

	static float clamp(float x, float a, float b) {
		return Math.min(Math.max(x, a), b);
	}

	static float mix(float a, float b, float t) {
		return a + (b - a) * t;
	}

	static float smoothstep(float e0, float e1, float x) {
		float t = clamp((x - e0) / (e1 - e0), 0.0f, 1.0f);
		return t * t * (3.0f - 2.0f * t);
	}

	static float sin(float x) {
		return (float) Math.sin(x);
	}

	static float cos(float x) {
		return (float) Math.cos(x);
	}

	static float sqrt(float x) {
		return (float) Math.sqrt(x);
	}

	static float exp(float x) {
		return (float) Math.exp(x);
	}

	static float pow(float x, float y) {
		return (float) Math.pow(x, y);
	}

	static float[] normalize(float x, float y, float z) {
		float l = (float) (1.0 / Math.sqrt(x * x + y * y + z * z));
		return new float[] {x * l, y * l, z * l};
	}
}
