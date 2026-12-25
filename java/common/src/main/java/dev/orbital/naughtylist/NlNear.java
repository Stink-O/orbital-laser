package dev.orbital.naughtylist;

/**
 * What the pass would else work out at every pixel for things that are the same for all of them: where the sleigh's trail runs now, and
 * a ball round each of the burst's small pieces, each few of them, and each smoking piece's trail, so a ray looks only at what it passes
 * near. Words past the server's own (NlWords.SIZE), written by the client once a frame (client/NlClient.table) at the frame's clock;
 * all places from the target's middle at its ground. shaders/naughtylist.wgsl reads them by the same numbers (NlTableTest) and keeps
 * its own exact tests for what is near, so a ball need only be big enough (NlNearTest), and the picture is the same.
 */
public final class NlNear {
	private NlNear() {}

	/** The land's height under the burst, as the cloud's foot has it (pl_g0). */
	public static final int AT = NlWords.SIZE, G0 = AT;
	/** The sleigh's trail: the step its newest piece is on; a ball round it all; one round every GROUP pieces; its pieces' ends. */
	public static final int STEP = AT + 1, TRAIL_ALL = AT + 2, TRAIL_BALL = AT + 6, GROUP = 6, NODE = AT + 30, NODES = 34;
	/** A ball round each smoking piece (NlWords.TRAIL) and what its smoke still shows. */
	public static final int SMOKING = NODE + 3 * NODES;
	/** Balls round every four clumps of the small pieces, each clump, and each piece (.w how far it is drawn round its middle; 0 gone). */
	public static final int BITS = SMOKING + 4 * NlWords.TRAILS, FOURS = (NlTable.CLUMPS + 3) / 4, CLUMP = BITS + 4 * FOURS, BIT = CLUMP + 4 * NlTable.CLUMPS;
	public static final int END = BIT + 4 * NlTable.DEBRIS;

	private static final float DT = 0.16f;

	/** The table with these words written for clock `t`; a longer copy the first time. */
	public static int[] write(int[] w, float t) {
		if (w.length < NlWords.SIZE) {
			return w;
		}
		if (w.length < END) {
			w = java.util.Arrays.copyOf(w, END);
		}
		put(w, G0, g0(w));
		if (f(w, NlTable.H_WAY) > 1) {
			sleigh(w, t);
			smoking(w, t);
			bits(w, t - NlClock.HIT);
		}
		return w;
	}

	private static float f(int[] w, int i) {
		return Float.intBitsToFloat(w[i]);
	}

	private static void put(int[] w, int i, float v) {
		w[i] = Float.floatToRawIntBits(v);
	}

	/** pl_land(q, 0).x. */
	private static float land(int[] w, float x, float z) {
		float nf = f(w, NlTable.HF);
		if (nf < 2) {
			return 0;
		}
		int n = (int) (nf + 0.5f);
		float r = f(w, NlTable.HF + 1), step = 2 * r / (nf - 1);
		float fx = Math.clamp((x + r) / step, 0, nf - 1.001f), fz = Math.clamp((z + r) / step, 0, nf - 1.001f);
		int ix = (int) fx, iz = (int) fz, b = NlTable.HF + 8 + iz * n + ix;
		float tx = fx - ix, tz = fz - iz;
		return mix(mix(high(w, b), high(w, b + 1), tx), mix(high(w, b + n), high(w, b + n + 1), tx), tz);
	}

	private static float high(int[] w, int i) {
		return (w[i] & 0xffff) / 8f - 512;
	}

	private static float mix(float a, float b, float t) {
		return a * (1 - t) + b * t;
	}

	private static float g0(int[] w) {
		float g = land(w, 0, 0);
		for (int i = 0; i < 4; i++) {
			float an = 1.5708f * i + 0.785f;
			g += land(w, (float) Math.cos(an) * 14, (float) Math.sin(an) * 14);
		}
		return Math.clamp(g / 5, -40, 0);
	}

	/** nl_way: the sleigh's way at `t`. */
	private static float[] way(int[] w, float t) {
		int n = (int) (f(w, NlTable.H_WAY) + 0.5f);
		float u = (t - f(w, NlTable.H_WAY + 1)) / Math.max(f(w, NlTable.H_WAY + 2), 1e-3f);
		int i = (int) Math.floor(u);
		float x = u - (float) Math.floor(u), x2 = x * x, x3 = x2 * x;
		float[] o = new float[3];
		for (int k = 0; k < 3; k++) {
			float p0 = way(w, n, i - 1, k), p1 = way(w, n, i, k), p2 = way(w, n, i + 1, k), p3 = way(w, n, i + 2, k);
			o[k] = 0.5f * (2 * p1 + (p2 - p0) * x + (2 * p0 - 5 * p1 + 4 * p2 - p3) * x2 + (3 * p1 - p0 - 3 * p2 + p3) * x3);
		}
		return o;
	}

	private static float way(int[] w, int n, int i, int k) {
		return f(w, NlTable.WAY + 3 * Math.clamp(i, 0, n - 1) + k);
	}

	/** A box grown round points, and the ball round it written: 0 for none. */
	private static final class Ball {
		final float[] lo = {1e9f, 1e9f, 1e9f}, hi = {-1e9f, -1e9f, -1e9f};

		void add(float x, float y, float z, float r) {
			lo[0] = Math.min(lo[0], x - r);
			lo[1] = Math.min(lo[1], y - r);
			lo[2] = Math.min(lo[2], z - r);
			hi[0] = Math.max(hi[0], x + r);
			hi[1] = Math.max(hi[1], y + r);
			hi[2] = Math.max(hi[2], z + r);
		}

		void write(int[] w, int at) {
			boolean any = hi[0] >= lo[0];
			float s = 0;
			for (int k = 0; k < 3; k++) {
				put(w, at + k, any ? (lo[k] + hi[k]) / 2 : 0);
				s += (hi[k] - lo[k]) * (hi[k] - lo[k]) / 4;
			}
			put(w, at + 3, any ? (float) Math.sqrt(s) : 0);
		}
	}

	private static void sleigh(int[] w, float t) {
		float since = Math.max(t - NlClock.GLINT, 0);
		int at = since > 0 ? NlWords.STARW : NlWords.SLEIGH;
		float wx = f(w, NlTable.H_WIND), wz = f(w, NlTable.H_WIND + 1), k0 = (float) Math.ceil((t - since) / DT) - 1;
		float[] head = way(w, t - since), sl = {f(w, at), f(w, at + 1), f(w, at + 2)};
		put(w, STEP, k0);
		Ball all = new Ball();
		float ax = sl[0] + wx * since, ay = sl[1] - 2 + 0.5f * since, az = sl[2] + wz * since;
		for (int g = 0; g * GROUP < NODES; g++) {
			Ball ball = new Ball();
			for (int i = g * GROUP; i < Math.min((g + 1) * GROUP, NODES); i++) {
				float te = (k0 - i) * DT, age = t - te;
				if (te < -1) {
					break;
				}
				float[] p = way(w, te);
				float e = (float) Math.exp(-age * 2.5f);
				float x = p[0] + (sl[0] - head[0]) * e + (float) Math.sin(te * 5.1f) * (0.5f * age) + wx * age;
				float y = p[1] + (sl[1] - head[1]) * e - 2 + 0.5f * age + 0.6f * (float) Math.sin(te * 7.3f + 1) * (0.5f * age);
				float z = p[2] + (sl[2] - head[2]) * e + (float) Math.cos(te * 4.3f) * (0.5f * age) + wz * age;
				put(w, NODE + 3 * i, x);
				put(w, NODE + 3 * i + 1, y);
				put(w, NODE + 3 * i + 2, z);
				// (each piece as thick as its smoke has spread: nl_piece; gone at 5.3 s)
				if (age - DT < 5.4f) {
					float r = 2.25f * (1.1f + 1.7f * (float) Math.sqrt(age)) + 0.5f;
					ball.add(ax, ay, az, r);
					ball.add(x, y, z, r);
					all.add(ax, ay, az, r);
					all.add(x, y, z, r);
				}
				ax = x;
				ay = y;
				az = z;
			}
			ball.write(w, TRAIL_BALL + 4 * g);
		}
		all.write(w, TRAIL_ALL);
	}

	private static void smoking(int[] w, float t) {
		float wx = f(w, NlTable.H_WIND), wz = f(w, NlTable.H_WIND + 1), g = (float) NlDebris.G;
		for (int i = 0; i < NlWords.TRAILS; i++) {
			int b = NlWords.TRAIL + NlWords.TRAIL_W * i;
			float t0 = f(w, b + 3), t1 = f(w, b + 7);
			Ball ball = new Ball();
			if (t0 > 0 && t > t0 && t <= t1 + 3) {
				float s1 = Math.min(t, t1) - t0, s0 = Math.max(t - t0 - 3, 0);
				for (int s = 0; s <= 9; s++) {
					float se = mix(s1, s0, s / 9f), age = t - t0 - se;
					float x = f(w, b) + f(w, b + 4) * se, y = f(w, b + 1) + f(w, b + 5) * se - 0.5f * g * se * se, z = f(w, b + 2) + f(w, b + 6) * se;
					ball.add(x + wx * age, y + 0.6f * age, z + wz * age, 8.5f);
					if (s == 0) {
						ball.add(x, y, z, 14.5f);       // (the ember it is itself)
					}
				}
			}
			ball.write(w, SMOKING + 4 * i);
		}
	}

	private static void bits(int[] w, float a) {
		float wx = f(w, NlTable.H_WIND), wz = f(w, NlTable.H_WIND + 1);
		for (int q = 0; q < FOURS; q++) {
			Ball four = new Ball();
			for (int c = 4 * q; c < Math.min(4 * q + 4, NlTable.CLUMPS); c++) {
				Ball clump = new Ball();
				for (int i = c * NlTable.CLUMP; i < (c + 1) * NlTable.CLUMP; i++) {
					bit(w, i, a, wx, wz);
					float r = f(w, BIT + 4 * i + 3);
					if (r > 0) {
						float x = f(w, BIT + 4 * i), y = f(w, BIT + 4 * i + 1), z = f(w, BIT + 4 * i + 2);
						clump.add(x, y, z, r);
						four.add(x, y, z, r);
					}
				}
				clump.write(w, CLUMP + 4 * c);
			}
			four.write(w, BITS + 4 * q);
		}
	}

	/** nl_bit's place, and how far round it nl_bit_reach goes in blocks (its few pixels more are the pass's to add). */
	private static void bit(int[] w, int i, float a, float wx, float wz) {
		int b = NlTable.DB + NlTable.DB_W * i, o = BIT + 4 * i;
		float tau = a - f(w, b + 5), ks = f(w, b + 6);
		int kind = (int) (ks * 0.25f);
		float s = ks - 4 * kind;
		boolean paper = kind == 1 || kind == 2;
		if (tau <= 0 || kind == 3 && tau * (0.7f + 0.6f * s) > 3.61f || a > 17.1f) {
			put(w, o + 3, 0);
			return;
		}
		float k = paper ? 1.05f : kind == 3 ? 0.4f : 0.08f, g = paper ? 6.5f : 14, vh = f(w, b + 3), vy = f(w, b + 4);
		float ek = (float) Math.exp(-k * tau), e = (1 - ek) / k, out = f(w, b + 2) + vh * e;
		float x = f(w, b) * out, y = 6 + vy * e - g * (tau - e) / k, z = f(w, b + 1) * out, r = 1.9f * s;
		if (paper) {
			float v = 1 - ek, m = 2.1f + i % 7 * 0.23f;
			x += wx * tau * v * 2 + (float) Math.sin(m * tau + i) * 2.6f * v;
			y += 0.35f * (float) Math.sin(2 * m * tau + 2f * i) * 2.6f * v;
			z += wz * tau * v * 2 + (float) Math.cos(0.83f * m * tau + 1.7f * i) * 2.6f * v;
		} else {
			float up = (vy + g / k) * ek - g / k;
			r += (kind == 0 ? 0.34f : 0.05f) * (float) Math.sqrt(vh * ek * vh * ek + up * up);
		}
		put(w, o, x);
		put(w, o + 1, y);
		put(w, o + 2, z);
		put(w, o + 3, 1.02f * r + 0.1f);
	}
}
