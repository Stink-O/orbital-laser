package dev.orbital.colossi;

import java.util.Arrays;

/**
 * The Colossi's burst, worked out once a frame on the client instead of at every pixel (as earthquake/EqFallPlates does the
 * Earthquake's plates): shaders/colossi.wgsl's `cl_debris` called `cl_pc` (where each of the 5 giants' 40 pieces is: three hashes, a
 * ballistic solve, the land it comes down on, `cl_dbland`) for every piece at every pixel, and with it `cl_bsrc` (where each giant's
 * hammer and arms are as they burst: the crouch and two-bone arms), which `cl_bsmoke` and `cl_flash` call too; none of it depends on
 * the pixel, only on the strike's table and its clock. The port's pass reads the answers from the table instead (tools/build_shader.py's
 * [cl pieces] step): from word CL_PCS, BS_STRIDE words a giant (`cl_bsrc`'s hammer and shoulders), then PC_STRIDE words a piece
 * (`cl_pc`, with `cl_pc_r`'s turn).
 *
 * The arithmetic is the WGSL's, operation for operation in f32, from the same words: its sin, cos, pow and sqrt are the card's (within a
 * few units in the last place of Java's), and the card may fuse a multiply and an add. ClPiecesTest holds it to the card's own output of
 * the original functions.
 */
public final class ClPieces {
	private ClPieces() {}

	/** Where the rows start: past every word the strike's own table holds (colossi_view.bin, 256,808 words), at a row of its own. */
	public static final int CL_PCS = 258048;
	/**
	 * A giant's words: its hammer and arms as they burst (hp xyz, hs; hr's middle column xyz, 0; the shoulders s[0] xyz, 0; s[1] xyz, 0),
	 * then the ball its burst's pieces lie in now (middle xyz, radius; 0 none: see ball), then 0s.
	 */
	public static final int BS_STRIDE = 32;
	/** A piece: p xyz, age, tl, L, rad (length(e) + v), 0; vel xyz, v; e xyz, mesh (u32); its turn's columns (cl_pc_r) xyz, 0 each. */
	public static final int PC_STRIDE = 32;
	public static final int CL_NG = 5;
	public static final int CL_DBN = 40;
	public static final int PC_AT = CL_PCS + CL_NG * BS_STRIDE;
	public static final int CL_PCS_END = PC_AT + CL_NG * CL_DBN * PC_STRIDE;

	static final int MAGIC = 0xC0105510;
	static final int CL_MESH = 16;
	static final int CL_RIG = 448;
	static final int CL_RIGS = 96;
	static final int CL_INST = 640;
	static final int CL_REC = 64;
	static final int CL_NB = 13;
	static final float CL_K = 4.4f;
	static final float CL_CRATER = 36.0f * CL_K;
	static final float CL_BURST = 22.4f;
	static final float CL_BURY = 9.0f;
	static final float CL_HL = 25.0f;
	static final float CL_DBG = 28.0f;

	/** The burst's pieces are read by the pass between the first burst and the moment they are gone (cl_debris: 33.95 s). */
	static final float WRITE_FROM = CL_BURST;
	static final float WRITE_TO = 34.0f;

	/**
	 * The rows for clock `t` written into the strike's table (grown to hold them if it must; the words between its end and CL_PCS read
	 * 0, as words past its end did). Returns the table, the same array or a longer copy; unchanged while its head is not in.
	 * `changed` (two ints, may be null) gets the words written, [lo, hi), or lo >= hi when none changed.
	 */
	public static int[] write(int[] words, float t, int[] changed) {
		if (changed != null) {
			changed[0] = Integer.MAX_VALUE;
			changed[1] = 0;
		}
		if (words == null || words.length < CL_INST + CL_REC * CL_NG || words[0] != MAGIC) {
			return words;
		}
		int[] out = words.length < CL_PCS_END ? Arrays.copyOf(words, CL_PCS_END) : words;
		int lo = Integer.MAX_VALUE, hi = 0;
		Bs[] bs = new Bs[CL_NG];
		for (int g = 0; g < CL_NG; g++) {
			bs[g] = bsrc(out, g);
			float[] r = {bs[g].hp[0], bs[g].hp[1], bs[g].hp[2], bs[g].hs, bs[g].hr[3], bs[g].hr[4], bs[g].hr[5], 0.0f,
					bs[g].s[0][0], bs[g].s[0][1], bs[g].s[0][2], 0.0f, bs[g].s[1][0], bs[g].s[1][1], bs[g].s[1][2], 0.0f};
			int at = CL_PCS + BS_STRIDE * g;
			if (put(out, at, r)) {
				lo = Math.min(lo, at);
				hi = Math.max(hi, at + BS_STRIDE);
			}
		}
		if (t > WRITE_FROM && t < WRITE_TO) {
			float[] r = new float[PC_STRIDE];
			Pc[] pcs = new Pc[CL_DBN];
			for (int g = 0; g < CL_NG; g++) {
				float tg = t - tb(g);
				if (tg <= 0.0f) {
					continue; // (the pass skips the giant: none of its pieces is read)
				}
				float gy = f(out, CL_INST + CL_REC * g + 5) + CL_BURY;
				for (int i = 0; i < CL_DBN; i++) {
					pcs[i] = pc(out, g, i, tg, bs[g], gy);
					record(pcs[i], r);
					int at = PC_AT + (CL_DBN * g + i) * PC_STRIDE;
					if (put(out, at, r)) {
						lo = Math.min(lo, at);
						hi = Math.max(hi, at + PC_STRIDE);
					}
				}
				int at = CL_PCS + BS_STRIDE * g + 16;
				if (put(out, at, ball(pcs))) {
					lo = Math.min(lo, at);
					hi = Math.max(hi, at + 4);
				}
			}
		}
		if (changed != null) {
			changed[0] = lo;
			changed[1] = hi;
		}
		return out;
	}

	/**
	 * The ball (middle xyz, radius) that holds everything of a giant's pieces cl_debris can draw this frame: each piece's own ball (its
	 * walk's test), the band round its trail where a flying one's dust can be (2.5 times its width at the widest, from where it was
	 * 0.45 s ago, or since it broke off, to where it is), and a big or mid one's puff where it came down (its ellipsoid, R across); with
	 * a margin for the card's rounding. Out of it a ray meets none of them: the pass skips the giant there ([cl pieces]). Radius 0: none.
	 */
	static float[] ball(Pc[] pcs) {
		double[] lo = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE}, hi = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
		java.util.List<double[]> sph = new java.util.ArrayList<>();
		for (int i = 0; i < pcs.length; i++) {
			Pc pc = pcs[i];
			if (pc.age <= 0.0f) {
				continue;
			}
			sph.add(new double[] {pc.p[0], pc.p[1], pc.p[2], length(pc.e) + pc.v});
			if (pc.age < pc.tl) {
				double back = Math.min(pc.age, 0.45);
				double rb = 2.5 * (0.3 * pc.L + 0.8 + 2.5);
				sph.add(new double[] {pc.p[0], pc.p[1], pc.p[2], rb});
				sph.add(new double[] {pc.p[0] - pc.vel[0] * back, pc.p[1] - pc.vel[1] * back - 0.5 * CL_DBG * back * back, pc.p[2] - pc.vel[2] * back, rb});
			} else if (i < 16 && pc.age - pc.tl < 4.0f) {
				double la = pc.age - pc.tl;
				double R = pc.L * (0.7 + 1.3 * (1.0 - Math.exp(-la * 2.2)));
				sph.add(new double[] {pc.p[0], pc.p[1] + 0.25 * R, pc.p[2], R});
			}
		}
		if (sph.isEmpty()) {
			return new float[4];
		}
		for (double[] q : sph) {
			for (int c = 0; c < 3; c++) {
				lo[c] = Math.min(lo[c], q[c] - q[3]);
				hi[c] = Math.max(hi[c], q[c] + q[3]);
			}
		}
		double[] m = {0.5 * (lo[0] + hi[0]), 0.5 * (lo[1] + hi[1]), 0.5 * (lo[2] + hi[2])};
		double rad = 0.0;
		for (double[] q : sph) {
			double dx = q[0] - m[0], dy = q[1] - m[1], dz = q[2] - m[2];
			rad = Math.max(rad, Math.sqrt(dx * dx + dy * dy + dz * dz) + q[3]);
		}
		return new float[] {(float) m[0], (float) m[1], (float) m[2], (float) (rad * 1.001 + 1.0)};
	}

	private static boolean put(int[] out, int at, float[] r) {
		boolean ch = false;
		for (int k = 0; k < r.length; k++) {
			int v = Float.floatToRawIntBits(r[k]);
			if (out[at + k] != v) {
				out[at + k] = v;
				ch = true;
			}
		}
		return ch;
	}

	/** A piece's words (PC_STRIDE), as the pass reads them. */
	static void record(Pc pc, float[] r) {
		float[] rot = pcR(pc);
		Arrays.fill(r, 0.0f);
		r[0] = pc.p[0];
		r[1] = pc.p[1];
		r[2] = pc.p[2];
		r[3] = pc.age;
		r[4] = pc.tl;
		r[5] = pc.L;
		r[6] = length(pc.e) + pc.v;
		r[8] = pc.vel[0];
		r[9] = pc.vel[1];
		r[10] = pc.vel[2];
		r[11] = pc.v;
		r[12] = pc.e[0];
		r[13] = pc.e[1];
		r[14] = pc.e[2];
		r[15] = Float.intBitsToFloat(pc.mesh);
		for (int c = 0; c < 3; c++) {
			r[16 + 4 * c] = rot[3 * c];
			r[17 + 4 * c] = rot[3 * c + 1];
			r[18 + 4 * c] = rot[3 * c + 2];
		}
	}

	// ---- the WGSL's helpers, in f32 (a mat3 is nine floats, column after column, as WGSL's mat3x3 constructor takes them) ----

	static float f(int[] w, int i) {
		return i < w.length ? Float.intBitsToFloat(w[i]) : 0.0f;
	}

	static int u(int[] w, int i) {
		return i < w.length ? w[i] : 0;
	}

	static float[] v3(int[] w, int i) {
		return new float[] {f(w, i), f(w, i + 1), f(w, i + 2)};
	}

	static float tb(int g) {
		return CL_BURST + 0.15f * (float) g;
	}

	static int mask(int[] w, int g) {
		return u(w, CL_INST + CL_REC * g + 47) | 0x2000;
	}

	/** cl_flags: the table's word 3 (3 with no table). */
	static int flags(int[] w) {
		return w.length > 3 ? w[3] : 3;
	}

	static float[] ry(float a) {
		float c = (float) Math.cos(a), s = (float) Math.sin(a);
		return new float[] {c, 0.0f, -s, 0.0f, 1.0f, 0.0f, s, 0.0f, c};
	}

	static float[] rx(float a) {
		float c = (float) Math.cos(a), s = (float) Math.sin(a);
		return new float[] {1.0f, 0.0f, 0.0f, 0.0f, c, s, 0.0f, -s, c};
	}

	static float[] mm(float[] a, float[] b) {
		float[] o = new float[9];
		for (int c = 0; c < 3; c++) {
			for (int r = 0; r < 3; r++) {
				o[3 * c + r] = a[r] * b[3 * c] + a[3 + r] * b[3 * c + 1] + a[6 + r] * b[3 * c + 2];
			}
		}
		return o;
	}

	/** m * v */
	static float[] mv(float[] m, float[] v) {
		return new float[] {m[0] * v[0] + m[3] * v[1] + m[6] * v[2], m[1] * v[0] + m[4] * v[1] + m[7] * v[2], m[2] * v[0] + m[5] * v[1] + m[8] * v[2]};
	}

	/** v * m (each column dotted with v) */
	static float[] vm(float[] v, float[] m) {
		return new float[] {v[0] * m[0] + v[1] * m[1] + v[2] * m[2], v[0] * m[3] + v[1] * m[4] + v[2] * m[5], v[0] * m[6] + v[1] * m[7] + v[2] * m[8]};
	}

	static float[] add(float[] a, float[] b) {
		return new float[] {a[0] + b[0], a[1] + b[1], a[2] + b[2]};
	}

	static float[] sub(float[] a, float[] b) {
		return new float[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]};
	}

	static float[] mul(float[] a, float k) {
		return new float[] {a[0] * k, a[1] * k, a[2] * k};
	}

	static float[] mul(float k, float[] a) {
		return new float[] {k * a[0], k * a[1], k * a[2]};
	}

	static float dot(float[] a, float[] b) {
		return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
	}

	static float[] cross(float[] a, float[] b) {
		return new float[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
	}

	static float length(float[] a) {
		return (float) Math.sqrt(dot(a, a));
	}

	static float[] normalize(float[] a) {
		float l = length(a);
		return new float[] {a[0] / l, a[1] / l, a[2] / l};
	}

	static float mix(float a, float b, float t) {
		return a * (1.0f - t) + b * t;
	}

	static float[] mix(float[] a, float[] b, float t) {
		return new float[] {mix(a[0], b[0], t), mix(a[1], b[1], t), mix(a[2], b[2], t)};
	}

	static float clamp(float x, float lo, float hi) {
		return Math.min(Math.max(x, lo), hi);
	}

	static float smoothstep(float a, float b, float x) {
		float t = clamp((x - a) / (b - a), 0.0f, 1.0f);
		return t * t * (3.0f - 2.0f * t);
	}

	static float[] cl_a(int[] w, int g) {
		int b = CL_INST + CL_REC * g;
		return mm(new float[] {f(w, b + 1), 0.0f, 0.0f, 0.0f, 1.0f, 0.0f, 0.0f, 0.0f, 1.0f}, ry(f(w, b + 3)));
	}

	static float[] cl_j(int[] w, int d, int n) {
		return v3(w, CL_RIG + CL_RIGS * d + 3 * n);
	}

	/** cl_arc: the rotation that carries unit vector a onto unit vector b by the shortest way. */
	static float[] arc(float[] a, float[] b) {
		float c = dot(a, b);
		float[] v = cross(a, b);
		float k = 1.0f / Math.max(1.0f + c, 1.0e-3f);
		float[] vx = {0.0f, v[2], -v[1], -v[2], 0.0f, v[0], v[1], -v[0], 0.0f};
		float[] vv = mm(vx, vx);
		float[] o = new float[9];
		for (int j = 0; j < 9; j++) {
			float id = (j == 0 || j == 4 || j == 8) ? 1.0f : 0.0f;
			o[j] = id + vx[j] + vv[j] * k;
		}
		return o;
	}

	/** pcg3d (strike.wgsl), on u32s. */
	static int[] pcg3d(int x, int y, int z) {
		x = x * 1664525 + 1013904223;
		y = y * 1664525 + 1013904223;
		z = z * 1664525 + 1013904223;
		x += y * z;
		y += z * x;
		z += x * y;
		x ^= x >>> 16;
		y ^= y >>> 16;
		z ^= z >>> 16;
		x += y * z;
		y += z * x;
		z += x * y;
		return new int[] {x, y, z};
	}

	static float u2f(int v) {
		return (float) (v & 0xFFFFFFFFL);
	}

	static final float INV_U32 = (float) (1.0 / 4294967295.0);

	/** cl_dbh */
	static float[] dbh(int i, int g, int k) {
		int[] h = pcg3d(i, g + 17, k);
		return new float[] {u2f(h[0]) * INV_U32, u2f(h[1]) * INV_U32, u2f(h[2]) * INV_U32};
	}

	/** rot_axis (strike.wgsl) */
	static float[] rotAxis(float[] v, float[] a, float ang) {
		float c = (float) Math.cos(ang);
		float s = (float) Math.sin(ang);
		return add(add(mul(v, c), mul(cross(a, v), s)), mul(mul(a, dot(a, v)), 1.0f - c));
	}

	// ---- cl_bsrc ----

	/** Where giant g's hammer and arms are as they burst (ClBs): hr (nine), hp, hs, the wrists, elbows and shoulders (right, left). */
	static final class Bs {
		float[] hr;
		float[] hp;
		float hs;
		float[][] w = new float[2][];
		float[][] e = new float[2][];
		float[][] s = new float[2][];
	}

	/** cl_hground(gr, kick, ...): b, th (ps and sl are not read here). */
	static float[] hground(float gr, float kick, float[] jp, float[] sm, float gy0, float hsr) {
		float th = mix(-0.70f, -0.12f, gr) + kick;
		float hz = mix(jp[2] + 26.5f, sm[2], gr);
		float hx = mix(jp[0], sm[0], gr);
		float gy = mix(gy0, sm[1], clamp((hz - jp[2]) / Math.max(sm[2] - jp[2], 1.0f), 0.0f, 1.0f));
		float hy = gy + hsr * (9.25f * Math.abs((float) Math.cos(th)) + 6.0f * Math.abs((float) Math.sin(th))) - mix(1.2f, 3.0f, gr);
		float k = CL_HL * hsr;
		float[] b = sub(new float[] {hx, hy, hz}, mul(k, new float[] {0.0f, (float) Math.sin(th), (float) Math.cos(th)}));
		return new float[] {b[0], b[1], b[2], th};
	}

	static Bs bsrc(int[] w, int g) {
		Bs o = new Bs();
		int b = CL_INST + CL_REC * g;
		int d = u(w, b);
		float sc = f(w, b + 2);
		float[] p0 = v3(w, b + 4);
		float[] am = cl_a(w, g);
		float hsr = f(w, b + 36);
		float[] jp = cl_j(w, d, 0);
		float[] smv = vm(sub(v3(w, b + 44), p0), am);
		float[] sm = {smv[0] / sc, smv[1] / sc, smv[2] / sc};
		float[] h = hground(1.0f, 0.0f, jp, sm, CL_BURY / sc, hsr);
		float th = h[3];
		float[] hb = {h[0], h[1], h[2]};
		float[] hu = {0.0f, (float) Math.sin(th), (float) Math.cos(th)};
		float[] he = {0.0f, (float) Math.cos(th), -(float) Math.sin(th)};
		float[] hc = cross(he, hu);
		o.hr = mm(am, new float[] {he[0], he[1], he[2], hu[0], hu[1], hu[2], hc[0], hc[1], hc[2]});
		o.hs = sc * hsr;
		o.hp = add(p0, mv(am, mul(sc, hb)));
		float c = Math.min((0.9f - (0.1f + 0.35f * (f(w, b + 34) - 0.6f)) - 0.18f * (f(w, b + 33) - 1.0f)) * f(w, b + 28), 1.12f);
		float post = f(w, b + 31);
		// cl_about(cl_xf_id(), jp, rl): r = I * rl, t = I * (jp - rl * jp) + 0
		float[] rl = rx(0.36f * c + 0.04f * post);
		float[] xpr = mm(new float[] {1, 0, 0, 0, 1, 0, 0, 0, 1}, rl);
		float[] xpt = add(mv(new float[] {1, 0, 0, 0, 1, 0, 0, 0, 1}, sub(jp, mv(rl, jp))), new float[] {0.0f, 0.0f, 0.0f});
		xpt = add(xpt, new float[] {0.0f, -(0.25f + 8.3f * c), 0.5f - 3.2f * c});
		float[] j1 = cl_j(w, d, 1);
		float[] rl2 = rx(0.72f * c - 0.07f + 0.12f * post);
		float[] xtr = mm(xpr, rl2);
		float[] xtt = add(mv(xpr, sub(j1, mv(rl2, j1))), xpt);
		float[] sr = add(mv(xtr, cl_j(w, d, 3)), xtt);
		float[] sl = add(mv(xtr, cl_j(w, d, 6)), xtt);
		float[] gl = hb;
		float[] gr = add(hb, mul(hu, 4.0f));
		float l1r = length(sub(cl_j(w, d, 4), cl_j(w, d, 3)));
		float l2r = length(sub(cl_j(w, d, 5), cl_j(w, d, 4)));
		float l1l = length(sub(cl_j(w, d, 7), cl_j(w, d, 6)));
		float l2l = length(sub(cl_j(w, d, 8), cl_j(w, d, 7))) + 2.5f;
		for (int it = 0; it < 2; it++) {
			float[] dl = sub(gl, sl);
			float[] s1 = mul(dl, Math.max(1.0f - 0.97f * (l1l + l2l) / Math.max(length(dl), 0.01f), 0.0f));
			sl = add(sl, s1);
			sr = add(sr, s1);
			float[] dr = sub(gr, sr);
			float[] s2 = mul(dr, Math.max(1.0f - 0.97f * (l1r + l2r) / Math.max(length(dr), 0.01f), 0.0f));
			sl = add(sl, s2);
			sr = add(sr, s2);
		}
		for (int k = 0; k < 2; k++) {
			float[] s0 = k == 0 ? sr : sl;
			float[] w0 = k == 0 ? gr : gl;
			float l1 = k == 0 ? l1r : l1l;
			float l2 = k == 0 ? l2r : l2l;
			float[] ev = sub(w0, s0);
			float dd = clamp(length(ev), 0.3f * (l1 + l2), 0.999f * (l1 + l2));
			float[] dir = normalize(ev);
			float a = (l1 * l1 - l2 * l2 + dd * dd) / (2.0f * dd);
			float[] pole = mv(xtr, normalize(new float[] {k == 0 ? -0.8f : 0.8f, -0.5f, -0.2f}));
			float[] pv = normalize(add(sub(pole, mul(dir, dot(pole, dir))), new float[] {0.0f, -1.0e-3f, 0.0f}));
			float[] el = add(add(s0, mul(dir, a)), mul(pv, (float) Math.sqrt(Math.max(l1 * l1 - a * a, 0.0f))));
			o.s[k] = add(p0, mv(am, mul(sc, s0)));
			o.e[k] = add(p0, mv(am, mul(sc, el)));
			o.w[k] = add(p0, mv(am, mul(sc, w0)));
		}
		return o;
	}

	// ---- cl_pc ----

	/** Piece i of giant g (ClPc): p, r0, sax, an, e, v, age, tl, vel, L, mesh. */
	static final class Pc {
		float[] p;
		float[] r0;
		float[] sax;
		float an;
		float[] e;
		float v;
		float age;
		float tl;
		float[] vel;
		float L;
		int mesh;
	}

	/** cl_dbland: the land a piece comes down on. */
	static float dbland(int[] w, float x, float z, float gy) {
		if ((flags(w) & 8) == 0) {
			return gy;
		}
		float uu = (float) Math.sqrt(x * x + z * z) / CL_CRATER;
		float fl = f(w, 4) - 14.0f * CL_K * (float) Math.pow(Math.max(1.0f - uu * uu, 0.0f), 0.8f);
		return mix(fl, gy, smoothstep(0.92f, 1.05f, uu));
	}

	static float sel(float f, float t, boolean c) {
		return c ? t : f;
	}

	static Pc pc(int[] w, int g, int i, float tg, Bs bs, float gy) {
		Pc o = new Pc();
		float[] h1 = dbh(i, g, 81);
		float[] h2 = dbh(i, g, 82);
		float[] h3 = dbh(i, g, 83);
		int cls = i < 4 ? 0 : (i < 16 ? 1 : 2);
		int part;
		if (cls == 0) {
			part = i == 3 ? 1 : 0;
		} else if (cls == 1) {
			part = i < 10 ? 0 : (i < 13 ? 1 : 2);
		} else {
			part = h1[0] < 0.35f ? 0 : (h1[0] < 0.55f ? 1 : 2);
		}
		int d = u(w, CL_INST + CL_REC * g);
		float[] p0;
		float x;
		if (part == 2) {
			int k = h1[1] < 0.5f ? 0 : 1;
			boolean upper = h1[2] < 0.45f && ((mask(w, g) >>> (3 + 2 * k)) & 1) == 1;
			float s = 0.12f + 0.8f * h2[0];
			float[] a = upper ? bs.s[k] : bs.e[k];
			float[] bb = upper ? bs.e[k] : bs.w[k];
			p0 = add(mix(a, bb, s), mul(sub(h3, new float[] {0.5f, 0.5f, 0.5f}), 8.0f));
			x = sel(1.0f, 1.5f, upper) + 0.5f * (1.0f - s);
			o.r0 = arc(new float[] {0.0f, 1.0f, 0.0f}, normalize(sub(bb, a)));
			o.mesh = CL_NB * d + 3 + 2 * k + (upper ? 0 : 1);
		} else {
			int hb = CL_MESH + 16 * 2 * CL_NB;
			float[] bmin = v3(w, hb + 4);
			float[] ext = v3(w, hb + 7);
			float hh = Math.max(bmin[1] + ext[1] - 32.0f, 3.0f);
			float[] uu = {9.25f + (h3[0] - 0.5f) * 1.2f, mix(bmin[1] + 1.0f, 32.0f - 1.1f * hh, h2[1]), 4.0f + (h3[2] - 0.5f) * 1.2f};
			if (part == 0) {
				uu = new float[] {bmin[0] + ext[0] * (0.15f + 0.7f * h2[0]), 32.0f + hh * (1.4f * h2[1] - 0.7f), bmin[2] + ext[2] * (0.15f + 0.7f * h2[2])};
			}
			p0 = add(bs.hp, mv(bs.hr, mul(sub(uu, new float[] {9.25f, 7.0f, 4.0f}), bs.hs)));
			x = 1.0f - (uu[1] - 7.0f) / CL_HL;
			o.r0 = bs.hr;
			o.mesh = 2 * CL_NB;
		}
		o.age = tg - Math.max((x + 0.4f) / 7.5f + 0.04f * h3[1], 0.0f);
		o.L = sel(sel(2.0f + 4.0f * h2[2] * h2[2], 8.0f + 8.0f * h1[2], cls == 1), 22.0f + 14.0f * h1[2], cls == 0);
		float[] shp = {0.85f, 1.0f, 0.7f};
		if (part == 0) {
			shp = new float[] {1.0f, 0.5f + 0.35f * h3[0], 0.7f + 0.3f * h3[2]};
		} else if (part == 1) {
			shp = new float[] {0.4f + 0.15f * h3[0], 1.0f, 0.4f + 0.15f * h3[2]};
		}
		o.e = mul(0.5f * o.L, shp);
		o.v = Math.max(1.0f, (float) Math.ceil(Math.max(o.e[0], Math.max(o.e[1], o.e[2])) / 5.0f - 0.01f));
		if (cls == 2) {
			for (int c = 0; c < 3; c++) {
				o.e[c] = Math.max((float) Math.floor(o.e[c] + 0.5f), 0.5f);
			}
		}
		float[] rnd = normalize(add(sub(mul(h3, 2.0f), new float[] {1.0f, 1.0f, 1.0f}), new float[] {0.0f, 0.35f, 0.0f}));
		float[] axw = {o.r0[3], o.r0[4], o.r0[5]};
		float[] side = normalize(add(sub(rnd, mul(axw, 0.85f * dot(rnd, axw))), new float[] {0.0f, 1.0e-3f, 0.0f}));
		float spd = sel(sel(20.0f + 34.0f * h1[1], 10.0f + 15.0f * h1[1], cls == 1), 3.5f + 5.0f * h1[1], cls == 0);
		float vy = sel(sel(12.0f + 26.0f * h2[0], 8.0f + 14.0f * h2[0], cls == 1), 4.0f + 6.0f * h2[0], cls == 0) + 0.4f * Math.abs(side[1]) * spd;
		float vhx = side[0] * spd, vhz = side[2] * spd;
		float me = Math.min(o.e[0], Math.min(o.e[1], o.e[2]));
		float g2 = 2.0f * CL_DBG;
		float tl0 = (vy + (float) Math.sqrt(vy * vy + g2 * Math.max(p0[1] - gy, 0.0f))) / CL_DBG;
		float yc = dbland(w, p0[0] + vhx * tl0, p0[2] + vhz * tl0, gy) + 0.1f * me;
		o.tl = (vy + (float) Math.sqrt(vy * vy + g2 * Math.max(p0[1] - yc, 0.0f))) / CL_DBG;
		float hg = 0.5f * CL_DBG;
		float corr = (yc - (p0[1] + vy * o.tl - hg * o.tl * o.tl)) / o.tl;
		float a = clamp(o.age, 0.0f, o.tl);
		o.p = add(p0, new float[] {vhx * a, vy * a - hg * a * a + corr * a, vhz * a});
		o.vel = o.age < o.tl ? new float[] {vhx, vy + corr - CL_DBG * a, vhz} : new float[] {0.0f, 0.0f, 0.0f};
		if (o.age > o.tl) {
			float s = 1.0f - (float) Math.exp(-(o.age - o.tl) * 5.0f);
			float lv = (float) Math.sqrt(vhx * vhx + vhz * vhz);
			float k = Math.min(lv * 0.12f, 0.35f * o.L) / Math.max(lv, 1.0e-3f) * s;
			o.p = sub(add(o.p, new float[] {vhx * k, 0.0f * k, vhz * k}), new float[] {0.0f, 0.15f * me * s, 0.0f});
		}
		o.sax = normalize(add(sub(h2, new float[] {0.5f, 0.5f, 0.5f}), new float[] {0.0f, 1.0e-3f, 0.0f}));
		o.an = sel(sel(3.0f + 5.0f * h3[1], 1.2f + 2.0f * h3[1], cls == 1), 0.45f + 0.6f * h3[1], cls == 0) * sel(-1.0f, 1.0f, h1[0] > 0.3f) * a;
		return o;
	}

	/** cl_pc_r: its grid to the world, as it has turned (nine floats, column after column). */
	static float[] pcR(Pc pc) {
		float[] c0 = rotAxis(new float[] {1.0f, 0.0f, 0.0f}, pc.sax, pc.an);
		float[] c1 = rotAxis(new float[] {0.0f, 1.0f, 0.0f}, pc.sax, pc.an);
		float[] c2 = rotAxis(new float[] {0.0f, 0.0f, 1.0f}, pc.sax, pc.an);
		return mm(pc.r0, new float[] {c0[0], c0[1], c0[2], c1[0], c1[1], c1[2], c2[0], c2[1], c2[2]});
	}
}
