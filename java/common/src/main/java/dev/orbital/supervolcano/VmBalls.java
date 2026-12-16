package dev.orbital.supervolcano;

import java.util.Arrays;

/**
 * Balls round the Supervolcano's mount's shards, fountains and boulders, worked out once a frame on the client so a pixel whose ray
 * misses them need not look at them: shaders/volcano_mount.wgsl's `vm_shards`, `vm_founts` and `vm_rocks` went through every one of their
 * 56, 44 and 40 objects at every pixel of the join, reading eight to sixteen table words each and working out where it is before the test
 * that finds the ray nowhere near it, though where each is depends only on the clock and the table. The port's passes
 * (tools/build_shader.py's [vm balls]) read, from word VMB past the strike's table: the mark MARK, then for each kind KW words: the ball
 * round all its live objects (from the vent; a radius under 0: look at every one), then NG groups (by bearing from the vent) of six
 * words: the group's ball and which objects it holds (a bit an object, two words). A pixel looks at the objects of the groups whose ball
 * its ray meets, in their own order, so the original's tests pass or fail as before.
 *
 * What each ball holds, as the original's own tests see it: a shard's sphere (its middle and `rb`, while it still stands: once it is
 * thrown, at VM_ERUPT + 0.06 s, its flight is not bounded here and every shard is looked at); a fountain's sheet (the rectangle its pixel
 * must fall in, |px| up to 0.9 h + 6, py from -6 to 1.15 h, wherever the sheet faces: a ball through its foot); a boulder (1.21 times
 * its size round where it is, its hop at most 0.9 of its size) and its dust's trail (the two segments, out to four of the trail's widest:
 * what is left past that adds under 1e-7 to the dust). The arithmetic is the WGSL's in f32; every ball has a margin of a block and a
 * fifth of a percent for the card's rounding. VmBallsTest holds it to the card's own output of the original code.
 */
public final class VmBalls {
	private VmBalls() {}

	public static final int VMB = 249856;
	public static final int NG = 12;
	public static final int KW = 4 + 6 * NG;
	public static final int SH = VMB + 4;
	public static final int FO = SH + KW;
	public static final int BO = FO + KW;
	public static final int END = BO + KW;
	public static final int MARK = 0x564d4231;

	static final int VM_BASE = 65536;
	static final int VM_SHARD = 66048;
	static final int VM_SHARDS = 56;
	static final int VM_SW = 26;
	static final int VM_FOUNT = 67736;
	static final int VM_FOUNTS = 44;
	static final int VM_BOULD = 68336;
	static final int VM_BOULDS = 40;
	static final int VM_BW = 16;
	static final float VM_H = 285.0f;
	/** The mount's beats (volcano_mount.wgsl's VM_SWELL, VM_HUSH, VM_ERUPT): the plan's own. */
	static final float VM_SWELL = VolcanoPlan.VC_SWELL;
	static final float VM_HUSH = VolcanoPlan.VC_HUSH;
	static final float VM_ERUPT = VolcanoPlan.VC_ERUPT;
	static final float VM_GF = 20.0f;
	static final float TAU = 6.2831853f;
	/** The shards are bounded while they stand: the pass throws them past VM_ERUPT + 0.06 (a hundredth of a second spare). */
	public static final float SHARDS_UNTIL = VM_ERUPT + 0.05f;
	/** How far past a boulder's dust trail, in its widest widths, a ray still looks (exp(-16) * 0.6 left past it). */
	static final float DUST_K = 4.0f;

	/**
	 * The balls for clock `t` (the pass's now()) into the table: the table, or a longer copy of it; unchanged while the mount's words are
	 * not all in (the pass then looks at every object, as without this).
	 */
	public static int[] write(int[] words, float t) {
		if (words == null || words.length < VM_BOULD + VM_BOULDS * VM_BW || words[VM_BASE] == 0) {
			return words;
		}
		int[] w = words.length < END ? Arrays.copyOf(words, END) : words;
		float H = hgt(t, 0.0f);
		Balls b = new Balls();
		// ---- the shards: while they stand, each its sphere round its middle; the loop stops at the first not risen yet ----
		if (t <= SHARDS_UNTIL) {
			for (int i = 0; i < VM_SHARDS; i++) {
				int o = VM_SHARD + i * VM_SW;
				float t0 = f(w, o + 4);
				if (t0 >= t) {
					break;
				}
				float e = sat((t - t0) / 2.2f);
				float rise = 1.0f - (1.0f - e) * (1.0f - e) * (1.0f - e);
				float h = f(w, o + 5);
				float y0 = f(w, o + 2) + f(w, o + 3) * H - 30.0f + (h + 30.0f) * rise - h;
				float mx = f(w, o) + f(w, o + 7) * h * 0.5f;
				float my = y0 + 0.5f * h * 0.5f;
				float mz = f(w, o + 1) + f(w, o + 8) * h * 0.5f;
				b.add(i, mx, my, mz, f(w, o + 25), mx, mz);
			}
			b.put(w, SH);
		} else {
			Balls.all(w, SH, VM_SHARDS);
		}
		// ---- the fountains: each its sheet, a ball through its foot; the loop stops at the first not fired yet ----
		b.clear();
		for (int i = 0; i < VM_FOUNTS; i++) {
			int o = VM_FOUNT + i * 8;
			float t0 = f(w, o + 4);
			if (t0 >= t) {
				break;
			}
			float a = t - t0;
			float dur = f(w, o + 5);
			float h = f(w, o + 6);
			float vy = (float) Math.sqrt(2.0f * VM_GF * h);
			float life = 2.0f * vy / VM_GF;
			if (a > dur + life) {
				continue;
			}
			float bx = f(w, o);
			float by = f(w, o + 2) + f(w, o + 3) * H;
			float bz = f(w, o + 1);
			float hw = 0.9f * h + 6.0f;
			float hh = 0.5f * (1.15f * h + 6.0f);
			b.add(i, bx, by + 0.5f * (1.15f * h - 6.0f), bz, (float) Math.sqrt(hw * hw + hh * hh), bx, bz);
		}
		b.put(w, FO);
		// ---- the boulders: each the rock where it is and its dust's trail ----
		b.clear();
		for (int i = 0; i < VM_BOULDS; i++) {
			int o = VM_BOULD + i * VM_BW;
			float a = t - f(w, o + 4);
			if (a <= 0.0f) {
				continue;
			}
			float r0 = f(w, o + 2);
			float r1 = f(w, o + 3);
			float r = r0 + 0.5f * f(w, o + 5) * a * a;
			if (r > r1) {
				continue;
			}
			float size = f(w, o + 6);
			float run = r - r0;
			float tl = Math.min(run, 40.0f + 2.4f * (float) Math.sqrt(2.0f * f(w, o + 5) * run));
			float[] pa = rockAt(w, o, r - tl, r0, r1, H);
			float[] pm = rockAt(w, o, r - 0.5f * tl, r0, r1, H);
			float[] pb = rockAt(w, o, r, r0, r1, H);
			float dust = DUST_K * (2.2f * size + 6.0f);
			b.add(i, pa[0], pa[1] + 0.8f * size, pa[2], dust, pb[0], pb[2]);
			b.add(i, pm[0], pm[1] + 0.7f * size, pm[2], dust, pb[0], pb[2]);
			b.add(i, pb[0], pb[1] + 0.6f * size, pb[2], dust, pb[0], pb[2]);
			// (the rock: its middle size to 1.9 size up as it hops, its outline at most 1.21 size out)
			b.add(i, pb[0], pb[1] + 1.45f * size, pb[2], 1.66f * size, pb[0], pb[2]);
		}
		b.put(w, BO);
		w[VMB] = MARK;
		return w;
	}

	/** The pass's vm_hgt: the dome's height at time t, its plates `ph` out of step. */
	static float hgt(float t, float ph) {
		float s = clamp(t - VM_SWELL, 0.0f, VM_HUSH - VM_SWELL);
		float a = TAU * (0.42f * s + 0.03f * s * s) + ph;
		float da = TAU * (0.42f + 0.06f * s);
		float st = s - 0.8f * (float) Math.sin(a) / da + 0.8f * (float) Math.sin(ph) / (TAU * 0.42f);
		float u = sat(st / 10.0f);
		float u2 = u * u;
		float settle = 1.0f - 0.012f * smooth(VM_HUSH, VM_HUSH + 0.6f, t);
		float heave = 1.0f + 0.09f * smooth(VM_ERUPT - 0.03f, VM_ERUPT + 0.07f, t);
		return VM_H * (0.62f * u + 0.08f * u2 + 0.3f * u2 * u2) * smooth(0.0f, 0.8f, s) * settle * heave;
	}

	/** The pass's vm_rock_at: boulder o's line, r out. */
	static float[] rockAt(int[] w, int o, float r, float r0, float r1, float H) {
		float u = 3.0f * sat((r - r0) / (r1 - r0));
		int i0 = Math.min((int) u, 2);
		float fr = u - i0;
		float s0 = f(w, o + 8 + 2 * i0) + f(w, o + 9 + 2 * i0) * H;
		float s1 = f(w, o + 10 + 2 * i0) + f(w, o + 11 + 2 * i0) * H;
		return new float[] {f(w, o) * r, s0 + (s1 - s0) * fr, f(w, o + 1) * r};
	}

	/** A kind's objects' balls, gathered by bearing from the vent into NG groups. */
	static final class Balls {
		final int[] item = new int[256];
		final float[] x = new float[256], y = new float[256], z = new float[256], r = new float[256];
		final int[] grp = new int[256];
		int n;

		void clear() {
			n = 0;
		}

		/** Object i's ball (its middle and radius), in the group its bearing (bx, bz from the vent) falls in. */
		void add(int i, float cx, float cy, float cz, float cr, float bx, float bz) {
			item[n] = i;
			x[n] = cx;
			y[n] = cy;
			z[n] = cz;
			r[n] = cr;
			double ang = Math.atan2(bz, bx) + Math.PI;
			grp[n] = Math.min((int) (ang / (2.0 * Math.PI) * NG), NG - 1);
			n++;
		}

		/** The kind's ball and its groups' balls and objects, from word k. */
		void put(int[] w, int k) {
			Arrays.fill(w, k, k + KW, 0);
			ball(w, k, -1);
			for (int g = 0; g < NG; g++) {
				int at = k + 4 + 6 * g;
				long mask = 0;
				for (int j = 0; j < n; j++) {
					if (grp[j] == g) {
						mask |= 1L << item[j];
					}
				}
				if (mask == 0) {
					continue;
				}
				ball(w, at, g);
				w[at + 4] = (int) mask;
				w[at + 5] = (int) (mask >>> 32);
			}
		}

		/** The ball round the balls of group g (all of them for g under 0) into words at..at+3; none: a radius of 0 far over the vent. */
		void ball(int[] w, int at, int g) {
			double lx = Double.MAX_VALUE, ly = lx, lz = lx, hx = -lx, hy = -lx, hz = -lx;
			boolean any = false;
			for (int j = 0; j < n; j++) {
				if (g >= 0 && grp[j] != g) {
					continue;
				}
				any = true;
				lx = Math.min(lx, x[j] - r[j]);
				ly = Math.min(ly, y[j] - r[j]);
				lz = Math.min(lz, z[j] - r[j]);
				hx = Math.max(hx, x[j] + r[j]);
				hy = Math.max(hy, y[j] + r[j]);
				hz = Math.max(hz, z[j] + r[j]);
			}
			if (!any) {
				w[at] = Float.floatToRawIntBits(0.0f);
				w[at + 1] = Float.floatToRawIntBits(1.0e7f);
				w[at + 2] = Float.floatToRawIntBits(0.0f);
				w[at + 3] = Float.floatToRawIntBits(0.0f);
				return;
			}
			double cx = 0.5 * (lx + hx), cy = 0.5 * (ly + hy), cz = 0.5 * (lz + hz);
			double rad = 0.0;
			for (int j = 0; j < n; j++) {
				if (g >= 0 && grp[j] != g) {
					continue;
				}
				double dx = x[j] - cx, dy = y[j] - cy, dz = z[j] - cz;
				rad = Math.max(rad, Math.sqrt(dx * dx + dy * dy + dz * dz) + r[j]);
			}
			rad = rad * 1.002 + 1.0;
			w[at] = Float.floatToRawIntBits((float) cx);
			w[at + 1] = Float.floatToRawIntBits((float) cy);
			w[at + 2] = Float.floatToRawIntBits((float) cz);
			w[at + 3] = Float.floatToRawIntBits((float) rad);
		}

		/** Every one of the kind's `count` objects looked at, as without the balls. */
		static void all(int[] w, int k, int count) {
			Arrays.fill(w, k, k + KW, 0);
			w[k + 3] = Float.floatToRawIntBits(-1.0f);
			long mask = count >= 64 ? -1L : (1L << count) - 1;
			w[k + 4 + 4] = (int) mask;
			w[k + 4 + 5] = (int) (mask >>> 32);
		}
	}

	static float f(int[] w, int i) {
		return Float.intBitsToFloat(w[i]);
	}

	static float sat(float v) {
		return Math.max(0.0f, Math.min(1.0f, v));
	}

	static float clamp(float v, float lo, float hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	static float smooth(float e0, float e1, float x) {
		float k = sat((x - e0) / (e1 - e0));
		return k * k * (3.0f - 2.0f * k);
	}
}
