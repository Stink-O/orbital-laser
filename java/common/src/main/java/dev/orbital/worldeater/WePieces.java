package dev.orbital.worldeater;

import static dev.orbital.worldeater.WePath.*;

import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The World Eater's pieces (we_fx.rs from "the pieces" on): every piece of the land the pass throws is a deterministic function of
 * the path's words and the time; `tick` works the live ones out once a strike tick, from the strike's table, and writes them (with
 * coarse bounds) at WE_PCS_T. In the port it runs on the client, on its own copy of the table. The layout is in we_fx.rs's comment
 * (keep worldeater.wgsl's WEP_* in step).
 */
public final class WePieces {
	private WePieces() {}

	public static final int WE_PCS_T = 20480;
	public static final int PCS_SRC = 16;
	public static final int PCS_NSRC = 32;
	public static final int PCS_SUP = PCS_SRC + 8 * PCS_NSRC;
	public static final int PCS_NSUP = 96;
	public static final int PCS_GRP = PCS_SUP + 8 * PCS_NSUP;
	public static final int PCS_NGRP = 512;
	public static final int PCS_PC = PCS_GRP + 8 * PCS_NGRP;
	public static final int PCS_W = 12;
	public static final int PCS_NPC = 4096;
	public static final int PCS_EV = PCS_PC + PCS_W * PCS_NPC;
	public static final int PCS_NEV = 32;
	public static final int PCS_HK = PCS_EV + 8 * PCS_NEV;
	public static final int PCS_HKS = 232;
	public static final int PCS_HKW = 2 * PCS_HKS;
	public static final int PCS_NHK = 12;
	public static final int PCS_LEN = PCS_HK + PCS_HKW * PCS_NHK;
	private static final int WEF_NP = 10;
	private static final int WEF_NC = 14;
	private static final int PCS_GRPN = 16;
	private static final int PCS_SUPN = 8;
	public static final float PCS_DT = 0.05f;
	private static final float PCS_EPS = 1.0f / 128.0f;

	private static final float R = (float) WE_R;
	private static final float LEN = (float) WE_LEN;
	private static final float APEX = (float) WE_APEX;
	private static final float RUN_TURN = (float) WE_RUN_TURN;
	private static final float TAU = (float) (2.0 * Math.PI);

	// ---- the vector ----

	static final class V3 {
		final float x, y, z;

		V3(float x, float y, float z) {
			this.x = x;
			this.y = y;
			this.z = z;
		}

		V3 add(V3 o) {
			return new V3(x + o.x, y + o.y, z + o.z);
		}

		V3 sub(V3 o) {
			return new V3(x - o.x, y - o.y, z - o.z);
		}

		V3 mul(float s) {
			return new V3(x * s, y * s, z * s);
		}

		V3 mulv(V3 o) {
			return new V3(x * o.x, y * o.y, z * o.z);
		}

		float len() {
			return (float) Math.sqrt(x * x + y * y + z * z);
		}

		float lenXz() {
			return (float) Math.sqrt(x * x + z * z);
		}

		V3 norm() {
			return mul(1.0f / len());
		}

		V3 min(V3 o) {
			return new V3(Math.min(x, o.x), Math.min(y, o.y), Math.min(z, o.z));
		}

		V3 max(V3 o) {
			return new V3(Math.max(x, o.x), Math.max(y, o.y), Math.max(z, o.z));
		}
	}

	private static final V3 ZERO = new V3(0, 0, 0);

	private static V3 v3(float x, float y, float z) {
		return new V3(x, y, z);
	}

	// ---- WGSL's own ----

	private static float clamp(float x, float lo, float hi) {
		return Math.min(Math.max(x, lo), hi);
	}

	private static float smoothstep(float a, float b, float x) {
		float t = clamp((x - a) / (b - a), 0.0f, 1.0f);
		return t * t * (3.0f - 2.0f * t);
	}

	private static float mix(float a, float b, float t) {
		return a * (1.0f - t) + b * t;
	}

	private static float fract(float x) {
		return x - (float) Math.floor(x);
	}

	private static float u2f(int x) {
		return (float) (x & 0xFFFFFFFFL);
	}

	private static float fh21(float x, float y) {
		int qx = (int) Math.floor(x);
		int qy = (int) Math.floor(y);
		return u2f(RustMath.pcg(qx ^ RustMath.pcg(qy))) * (1.0f / 4294967295.0f);
	}

	private static float wefPh(int i, int k, int s) {
		return u2f(RustMath.pcg(i * 747796405 + k * (int) 2891336453L + s * 0x9e3779b9)) * (1.0f / 4294967296.0f);
	}

	private static float powf(float a, float b) {
		return (float) Math.pow(a, b);
	}

	private static float cosf(float a) {
		return (float) Math.cos(a);
	}

	private static float sinf(float a) {
		return (float) Math.sin(a);
	}

	private static float expf(float a) {
		return (float) Math.exp(a);
	}

	private static float sqrtf(float a) {
		return (float) Math.sqrt(a);
	}

	/** wef_u's stream. */
	private static final class Rng {
		int s;

		Rng(int s) {
			this.s = s;
		}

		float u() {
			s = s * 747796405 + (int) 2891336453L;
			int q = s;
			int w = ((q >>> ((q >>> 28) + 4)) ^ q) * 277803737;
			return u2f((w >>> 22) ^ w) * (1.0f / 4294967296.0f);
		}
	}

	private static V3 wefFly(V3 p0, V3 v0, float tau, float kd, float g) {
		float e = (1.0f - expf(-kd * tau)) / kd;
		return p0.add(v3(v0.x * e, v0.y * e - g * (tau - e) / kd, v0.z * e));
	}

	private static int wefKind(float m) {
		if (m > 0.94f) {
			return m > 0.97f ? 5 : 4;
		} else if (m > 0.86f) {
			return 0;
		} else if (m > 0.7f) {
			return 3;
		} else if (m > 0.38f) {
			return 2;
		}
		return 1;
	}

	// ---- the pass's reads of the path's words ----

	private static final class Wd {
		final int[] d;

		Wd(int[] d) {
			this.d = d;
		}

		float w(int i) {
			return i >= 0 && i < d.length ? Float.intBitsToFloat(d[i]) : 0.0f;
		}

		int n() {
			return Math.min(RustMath.u32(Math.max(w(WE_T_COUNT), 0.0f) + 0.5f), WE_ARCS_MAX);
		}

		float aw(int i, int k) {
			return w(WE_A0 + i * WE_AW + k);
		}

		V3 a3(int i, int k) {
			return v3(aw(i, k), aw(i, k + 1), aw(i, k + 2));
		}

		V3 archFrom(int i) {
			return a3(i, WE_R_FROM);
		}

		V3 archTo(int i) {
			return a3(i, WE_R_TO);
		}

		float s0(int i) {
			return aw(i, WE_R_S);
		}

		float alen(int i) {
			return aw(i, WE_R_LEN);
		}

		float tOut(int i) {
			return aw(i, WE_R_TOUT);
		}

		float tIn(int i) {
			return aw(i, WE_R_TIN);
		}

		V3 runFrom(int i) {
			return v3(aw(i, WE_R_RUN), aw(i, WE_R_RUN_LAND), aw(i, WE_R_RUN + 1));
		}

		float runLen(int i) {
			return aw(i, WE_R_RUN_LEN);
		}

		float runS(int i) {
			return s0(i) - runLen(i);
		}

		V3 runAt(int i, float u0) {
			float rt = RUN_TURN;
			float q = 1.5707963f * rt;
			V3 st = runFrom(i);
			V3 a = archFrom(i);
			float ddx = a.x - st.x, ddz = a.z - st.z;
			float hd = Math.max(sqrtf(ddx * ddx + ddz * ddz), 1.0e-4f);
			float ex = ddx / hd, ez = ddz / hd;
			float y = aw(i, WE_R_RUN_Y);
			float u = u0;
			float x0 = 0.0f;
			if (aw(i, WE_R_RUN_DIVE) > 0.5f) {
				float v1 = st.y - (y + rt);
				if (u < v1) {
					return v3(st.x, st.y - u, st.z);
				}
				u -= v1;
				if (u < q) {
					float s = sinf(u / rt), c = cosf(u / rt);
					float x = rt - rt * c;
					return v3(st.x + ex * x, y + rt - rt * s, st.z + ez * x);
				}
				u -= q;
				x0 = rt;
			}
			float lv = hd - rt - x0;
			if (u < lv) {
				float x = x0 + u;
				return v3(st.x + ex * x, y, st.z + ez * x);
			}
			u -= lv;
			if (u < q) {
				float s = sinf(u / rt), c = cosf(u / rt);
				float x = hd - rt + rt * s;
				return v3(st.x + ex * x, y + rt - rt * c, st.z + ez * x);
			}
			u -= q;
			return v3(a.x, y + rt + u, a.z);
		}

		float[] knot(int i, int j) {
			float s0 = s0(i);
			if (j == 0) {
				return new float[] {tOut(i), s0, aw(i, WE_R_VOUT)};
			}
			if (j == 3) {
				return new float[] {tIn(i), s0 + alen(i), aw(i, WE_R_VIN)};
			}
			float[] h = {aw(i, WE_R_H0), aw(i, WE_R_H0 + 1), aw(i, WE_R_H0 + 2), aw(i, WE_R_H0 + 3)};
			if (h[0] < 0.0f) {
				return new float[] {-1.0f, 0.0f, 0.0f};
			}
			float half = 0.5f * h[3] * (h[1] - h[0]);
			return j == 1 ? new float[] {h[0], s0 + h[2] - half, h[3]} : new float[] {h[1], s0 + h[2] + half, h[3]};
		}

		float head(float t) {
			int n = n();
			if (n == 0) {
				return -1.0e4f;
			}
			float[] a = {aw(0, WE_R_RUN_T), runS(0), aw(0, WE_R_RUN_V)};
			if (t <= a[0]) {
				return a[1] + a[2] * (t - a[0]);
			}
			for (int i = 0; i < n; i++) {
				for (int j = 0; j < 4; j++) {
					float[] b = knot(i, j);
					if (b[0] < 0.0f) {
						continue;
					}
					if (t <= b[0]) {
						float dt = b[0] - a[0];
						float u = clamp((t - a[0]) / dt, 0.0f, 1.0f);
						float u2 = u * u, u3 = u * u * u;
						return (2.0f * u3 - 3.0f * u2 + 1.0f) * a[1] + (u3 - 2.0f * u2 + u) * (a[2] * dt) + (-2.0f * u3 + 3.0f * u2) * b[1]
								+ (u3 - u2) * (b[2] * dt);
					}
					a = b;
				}
			}
			return a[1] + a[2] * (t - a[0]);
		}

		V3 hole(int h) {
			return (h & 1) == 0 ? archFrom(h / 2) : archTo(h / 2);
		}

		float tb(int h) {
			return (h & 1) == 0 ? tOut(h / 2) : -1.0e4f;
		}

		float ti(int h) {
			return (h & 1) == 1 ? tIn(h / 2) : -1.0e4f;
		}

		float lw(int i, int w) {
			if (w(WE_LAND_T) < 0.5f || i >= n()) {
				return -1.0f;
			}
			float v = w(WE_LAND_T + 224 + 16 * i + w);
			return v > 0.0f ? v : -1.0f;
		}

		float tailIn(int h) {
			int i = h / 2;
			float lw = lw(i + 1, 11);
			if (lw > 0.0f) {
				return lw;
			}
			return tIn(i) + LEN / Math.max(aw(i, WE_R_VIN), 60.0f);
		}

		float tailOut(int h) {
			int i = h / 2;
			float lw = lw(i, 12);
			if (lw > 0.0f) {
				return lw;
			}
			return tailIn(h + 1) - alen(i) / Math.max(aw(i, WE_R_VIN), 60.0f);
		}

		float sb(int h) {
			int i = h / 2;
			if (i == 0) {
				return 1.0f;
			}
			float ap = aw(i, WE_R_APEX);
			return clamp(0.45f + 0.4f * sqrtf(Math.max(ap, 1.0f) / APEX), 0.45f, 0.85f) * (0.9f + 0.2f * fh21((float) i, 3.7f));
		}

		float bs(int h) {
			int i = h / 2;
			float ap = aw(i, WE_R_APEX);
			boolean last = i + 1 == n() || aw(i, WE_R_H0) >= 0.0f;
			return clamp(0.4f + 0.6f * sqrtf(Math.max(ap, 1.0f) / APEX), 0.5f, 1.0f) * (last ? 1.0f : 0.85f);
		}

		float runSinkDur(int i) {
			float s0 = lw(i, 6), s1 = lw(i, 7);
			if (s0 > 0.0f && s1 > s0) {
				return s1 - s0;
			}
			return clamp(runLen(i) / Math.max(aw(i, WE_R_VIN), 60.0f), 3.0f, 9.0f);
		}

		float runSink(int i) {
			float s0 = lw(i, 6), s1 = lw(i, 7);
			if (s0 > 0.0f && s1 > s0) {
				return s0;
			}
			float end = tailOut(2 * i) + 0.3f;
			float dur = clamp(runLen(i) / Math.max(aw(i, WE_R_VIN), 60.0f), 3.0f, 9.0f);
			return end - dur;
		}

		V3 eye3(int i) {
			return v3(w(WE_EYE_T + i), w(WE_EYE_T + i + 1), w(WE_EYE_T + i + 2));
		}

		float tip() {
			float tp = w(WE_EYE_T + 8);
			return tp > 0.0f ? tp : w(WE_EYE_T + 1);
		}

		float headx(int i, float tau, V3 f, float d0, float d1) {
			V3 p = runAt(i, clamp(head(tau) - runS(i), 0.0f, runLen(i)));
			return (p.x - f.x) * d0 + (p.z - f.z) * d1;
		}
	}

	// ---- what the pieces of a hole need of it ----

	private record Hk(int k, float tb, float ab, float ai, float sb, float bs, float tout, float climb, float vout) {}

	private static Hk hk(Wd w, int k, float t) {
		float ab = t - w.tb(k);
		float ai = t - w.ti(k);
		boolean bite = (k & 1) == 1;
		float tout = bite ? -1.0e4f : w.tailOut(k);
		float climb = ab > 0.3f && t < tout + 1.0f ? Math.min(Math.max(w.head(t) - w.s0(k / 2), 0.0f), 90.0f) : 0.0f;
		return new Hk(k, w.tb(k), ab, ai, w.sb(k), bite ? w.bs(k) : 1.0f, tout, climb, w.aw(k / 2, WE_R_VOUT));
	}

	private record Pn(int cnt, float base) {}

	private static Pn pn(int cls, Hk h) {
		return switch (cls) {
			case 0 -> new Pn(RustMath.u32(80.0f * h.sb), 80.0f * h.sb);
			case 1 -> new Pn(RustMath.u32(13.0f * h.sb + 0.5f), 0.0f);
			case 2 -> new Pn(RustMath.u32(28.0f * h.sb), 28.0f * h.sb);
			case 3 -> new Pn(26, 0.0f);
			default -> new Pn(RustMath.u32(100.0f * h.bs), 100.0f * h.bs);
		};
	}

	/** One piece at one time. */
	private static final class Pc {
		V3 c = ZERO, e = ZERO, eb = ZERO, ax = ZERO;
		float an;
		int kind;
		float live;
	}

	private static V3 axisOf(float x, float y, float z) {
		return v3(x, y, z).sub(v3(0.5f, 0.5f, 0.5f)).add(v3(0.0f, 0.0f, 1.0e-3f)).norm();
	}

	private static Pc piece(int cls, int i, Hk h, float a, int seed) {
		Rng r = new Rng(RustMath.pcg(i * 9781 + h.k * 6271 + cls * 3343 + seed * 101));
		Pc o = new Pc();
		float tw = TAU;
		switch (cls) {
			case 0, 4 -> {
				float tau;
				V3 p0, v0;
				float floorR;
				if (cls == 0) {
					float td = 0.02f + 0.3f * r.u() * r.u();
					tau = a - td;
					float th = tw * r.u();
					V3 dir = v3(cosf(th), 0.0f, sinf(th));
					float r0 = R * (0.35f + 0.95f * r.u());
					float vup = h.sb * (42.0f + 78.0f * powf(r.u(), 0.65f)) * (1.15f - 0.4f * r0 / R);
					float vout = 8.0f + 36.0f * r.u();
					p0 = dir.mul(r0).add(v3(0.0f, 2.0f, 0.0f));
					v0 = dir.mul(vout).add(v3(0.0f, vup, 0.0f));
					floorR = R + 4.0f;
				} else {
					float td = 0.1f + 0.45f * r.u();
					tau = a - td;
					float th = tw * r.u();
					V3 dir = v3(cosf(th), 0.0f, sinf(th));
					float r0 = R + 2.0f + 16.0f * r.u();
					float vup = h.bs * (55.0f + 80.0f * powf(r.u(), 0.6f));
					float vout = 14.0f + 42.0f * r.u();
					p0 = dir.mul(r0);
					v0 = dir.mul(vout).add(v3(0.0f, vup, 0.0f));
					floorR = R + 10.0f;
				}
				V3 pc = wefFly(p0, v0, tau, 0.06f, 24.0f);
				o.c = pc;
				float floorY = pc.lenXz() < floorR ? -40.0f : -1.5f;
				o.live = tau <= 0.0f ? 0.0f : smoothstep(floorY - 1.0f, floorY + 0.8f, pc.y) * smoothstep(0.0f, 0.05f, tau);
				float s = 0.5f * (0.9f + 2.4f * powf(r.u(), 1.6f));
				o.eb = v3(s, s, s);
				float e1 = 0.75f + 0.5f * r.u();
				float e2 = 0.8f + 0.4f * r.u();
				o.e = o.eb.mulv(v3(1.0f, e1, e2));
				o.kind = wefKind(cls == 0 ? r.u() : r.u() * 0.94f);
				float x = r.u(), y = r.u(), z = r.u();
				o.ax = axisOf(x, y, z);
				o.an = (1.0f + 3.5f * r.u()) * tau;
			}
			case 1 -> {
				float n = (float) pn(1, h).cnt;
				float th = ((float) i + 0.8f * r.u()) / n * tw + 1.7f * (float) h.k;
				V3 dir = v3(cosf(th), 0.0f, sinf(th));
				V3 tg = v3(-dir.z, 0.0f, dir.x);
				float r0 = 4.0f + 30.0f * r.u();
				float tip = 0.1f + 0.4f * r.u() * (1.0f - r0 / 40.0f);
				float vb = Math.max(h.vout, 40.0f);
				float ew = 4.0f + 5.0f * powf(r.u(), 1.3f);
				float ed = 3.5f + 4.0f * r.u();
				float eh = Math.max(1.5f + 2.5f * r.u(), 0.4f * Math.min(ew, ed));
				float rr = Math.min(r0, R - 1.0f);
				float sag = R - sqrtf(Math.max(R * R - rr * rr, 0.0f));
				float tilt = -(float) Math.asin(Math.min(r0 / R, 0.95f));
				float vout = 10.0f + 24.0f * r.u();
				float spin = -(0.35f + 1.1f * r.u());
				boolean tree = r.u() < 0.4f;
				float ar = Math.min(a, tip);
				V3 pc = dir.mul(r0 * (1.0f + 0.35f * ar / tip)).add(v3(0.0f, vb * ar - sag + eh, 0.0f));
				float an = tilt * smoothstep(0.0f, tip, a);
				if (a > tip) {
					pc = wefFly(pc, dir.mul(vout).add(v3(0.0f, vb * 0.7f, 0.0f)), a - tip, 0.08f, 24.0f);
					an = tilt + spin * (a - tip);
				}
				o.c = pc;
				float floorY = pc.lenXz() < R + 6.0f ? -45.0f : -2.0f;
				o.live = smoothstep(floorY - 3.0f, floorY + 1.0f, pc.y + eh);
				o.eb = v3(ed, eh + (tree ? 8.0f : 0.0f), ew);
				o.e = v3(ed, eh, ew);
				o.kind = tree ? 11 : 10;
				o.ax = tg;
				o.an = an;
			}
			case 2 -> {
				float p = 1.7f;
				float ph = r.u();
				float lt = fract(a / p + ph) * p;
				float th = tw * r.u();
				V3 dir = v3(cosf(th), 0.0f, sinf(th));
				float y0 = (0.15f + 0.85f * r.u()) * h.climb;
				V3 pc = dir.mul(R + 1.0f + 3.0f * lt).add(v3(0.0f, y0 - 12.0f * lt * lt, 0.0f));
				float pour = (expf(-(a - 0.3f) / 4.0f) + 0.3f) * smoothstep(h.tout + 1.0f, h.tout - 1.0f, a + h.tb);
				o.c = pc;
				o.live = h.climb <= 0.0f ? 0.0f
						: smoothstep(0.0f, 0.12f, lt) * smoothstep(-2.0f, 1.0f, pc.y) * smoothstep(0.1f, 0.4f, pour) * smoothstep(0.3f, 0.6f, a);
				float s = 0.5f * (0.8f + 1.8f * r.u());
				o.eb = v3(s, s, s);
				o.e = o.eb;
				o.kind = wefKind(r.u());
				float x = r.u(), y = r.u(), z = r.u();
				o.ax = axisOf(x, y, z);
				o.an = (1.0f + 3.0f * r.u()) * lt;
			}
			default -> {
				boolean inner = i < 10;
				float th = (float) i * 2.39996f + 0.9f * (float) h.k;
				float r0 = 40.0f * sqrtf(((float) i + 0.5f) / 10.0f);
				float t0 = 0.02f + 0.18f * r.u();
				if (!inner) {
					th = ((float) (i - 10) + 0.7f * r.u()) / 16.0f * tw;
					r0 = R + 12.0f + 12.0f * r.u();
					t0 = 0.3f + 2.0f * r.u();
				}
				float tau = a - t0;
				V3 dir = v3(cosf(th), 0.0f, sinf(th));
				V3 tg = v3(-dir.z, 0.0f, dir.x);
				float ew = 5.0f + 3.0f * r.u();
				float ed = 4.5f + 2.5f * r.u();
				float eh = Math.max(1.6f + 1.6f * r.u(), 0.4f * Math.min(ew, ed));
				boolean tree = !inner && r.u() < 0.4f;
				V3 pc;
				float an;
				if (inner) {
					pc = dir.mul(r0 * (1.0f - 0.45f * smoothstep(0.0f, 1.2f, tau))).add(v3(0.0f, -eh - 15.0f * tau * tau, 0.0f));
					an = 0.9f * smoothstep(0.0f, 1.0f, tau);
				} else {
					ew = 6.0f + 3.0f * r.u();
					ed = 5.0f + 2.5f * r.u();
					pc = dir.mul(r0 - 16.0f * smoothstep(0.3f, 2.2f, tau)).add(v3(0.0f, -eh - 3.0f * tau - 12.0f * tau * tau, 0.0f));
					an = 1.15f * smoothstep(0.0f, 1.6f, tau);
				}
				o.c = pc;
				o.live = tau <= 0.0f ? 0.0f : smoothstep(-80.0f, -55.0f, pc.y);
				o.eb = v3(ed, eh + (tree ? 8.0f : 0.0f), ew);
				o.e = v3(ed, eh, ew);
				o.kind = tree ? 11 : 10;
				o.ax = tg;
				o.an = an;
			}
		}
		return o;
	}

	// ---- a run's clods ----

	private record RunT(boolean active, V3 f, V3 tt, float len, float d0, float d1, float lo, float hi, float xh, float th0, float tv) {}

	private static final float RUN_LIFE = 2.8f;
	private static final float RUN_SP = 1.3f;

	private static RunT runT(Wd w, int r, float t) {
		float rt0 = w.aw(r, WE_R_RUN_T);
		float rt1 = w.tOut(r);
		boolean active = !(t < rt0 || t > rt1 + 3.0f || t > w.runSink(r));
		V3 f = w.runFrom(r);
		V3 tt = w.archFrom(r);
		float dx = tt.x - f.x, dz = tt.z - f.z;
		float len = Math.max(sqrtf(dx * dx + dz * dz), 1.0f);
		float d0 = dx / len, d1 = dz / len;
		float tb0 = Math.max(t - RUN_LIFE, rt0);
		float th0 = Math.min(t, rt1);
		float xh = w.headx(r, th0, f, d0, d1);
		float xb = w.headx(r, tb0, f, d0, d1);
		float lo = Math.max(Math.min(xb, xh), 10.0f);
		float hi = Math.min(Math.max(xb, xh), len - 30.0f);
		float tv = (th0 - tb0) / Math.max(Math.abs(xh - xb), 1.0f);
		return new RunT(active && hi > lo, f, tt, len, d0, d1, lo, hi, xh, th0, tv);
	}

	private static float sign(float x) {
		return x > 0.0f ? 1.0f : x < 0.0f ? -1.0f : 0.0f;
	}

	/** A run's clod: the piece, how high it has flown, its size before the distance grows it, whether it is kept far off. */
	private record Clod(Pc p, float pwy, float es0, boolean keep) {}

	private static Clod runClod(RunT rt, int r, int kk, int q, float t) {
		float xk = (float) kk * RUN_SP;
		float tl = rt.th0 - Math.abs(rt.xh - xk) * rt.tv;
		float a = t - tl;
		boolean inwin = rt.active && kk >= (int) Math.floor(rt.lo / RUN_SP) && kk <= (int) Math.ceil(rt.hi / RUN_SP) && a > 0.0f && a <= RUN_LIFE;
		int id = kk * 3 + q;
		int sd = 131 + r;
		float big = wefPh(id, sd, 1);
		float es0 = mix(0.4f, 3.0f, big * big);
		float vl = (wefPh(id, sd, 2) - 0.5f) * 68.0f;
		float up = mix(50.0f, 8.0f, big) * (0.6f + 0.4f * wefPh(id, sd, 3));
		V3 e3 = v3(rt.d0, 0.0f, rt.d1);
		V3 side = v3(rt.d1, 0.0f, -rt.d0);
		V3 v0 = side.mul(sign(vl) * (2.0f + 8.0f * wefPh(id, sd, 4))).sub(e3.mul(1.0f + 6.0f * wefPh(id, sd, 5))).add(v3(0.0f, up, 0.0f));
		float a2 = a - 0.15f * wefPh(id, sd, 6);
		V3 pw = wefFly(ZERO, v0, a2, 0.05f, 26.0f);
		float gy = mix(rt.f.y, rt.tt.y, clamp(xk / rt.len, 0.0f, 1.0f));
		V3 c = rt.f.add(e3.mul(xk)).add(side.mul(vl)).add(v3(0.0f, gy - rt.f.y, 0.0f)).add(pw);
		Pc o = new Pc();
		o.c = c;
		o.live = inwin && a2 > 0.0f ? smoothstep(0.0f, 0.06f, a2) : 0.0f;
		o.ax = axisOf(wefPh(id, sd, 9), wefPh(id, sd, 10), wefPh(id, sd, 11));
		o.an = (1.0f + 4.0f * wefPh(id, sd, 12)) * a2;
		o.kind = wefKind(wefPh(id, sd, 13) * 0.93f);
		return new Clod(o, pw.y, es0, big >= 0.6f);
	}

	private static Pc spit(Wd w, int i, float t) {
		float tf = w.tip();
		float tau = t - tf + 0.05f;
		V3 p0 = w.eye3(9);
		V3 vv = w.eye3(12);
		V3 dl = vv.add(v3(1.0e-4f, 1.0e-4f, 1.0e-4f)).norm();
		float ve = vv.len();
		V3 h3 = v3(wefPh(i, 171, 1), wefPh(i, 171, 2), wefPh(i, 171, 3)).sub(v3(0.5f, 0.5f, 0.5f));
		V3 v = dl.mul(ve * (0.9f + 0.5f * wefPh(i, 171, 4))).add(h3.mul(18.0f)).add(v3(0.0f, 5.0f, 0.0f));
		V3 c = p0.add(h3.mul(6.0f)).add(wefFly(ZERO, v, tau, 0.08f, 24.0f));
		boolean on = w.w(WE_EYE_T + 8) > 0.0f && t > tf && t < tf + 2.2f;
		Pc o = new Pc();
		o.c = c;
		o.e = v3(0.5f, 0.5f, 0.5f);
		o.eb = o.e;
		o.ax = h3.add(v3(0.0f, 0.0f, 1.0e-3f)).norm();
		o.an = (2.0f + 4.0f * wefPh(i, 171, 5)) * tau;
		o.kind = wefKind(wefPh(i, 171, 6) * 0.97f);
		o.live = on ? smoothstep(2.2f, 1.6f, t - tf) : 0.0f;
		return o;
	}

	// ---- billows and clumps ----

	private static void put(int[] o, int at, float... v) {
		for (int i = 0; i < v.length; i++) {
			o[at + i] = Float.floatToRawIntBits(v[i]);
		}
	}

	/** wef_hk's billows and clumps of hole k at t (from the origin), into o (PCS_HKS words from `base`). */
	private static void hkWords(Wd w, int k, float t, int[] o, int base) {
		V3 hh = w.hole(k);
		float ab = t - w.tb(k);
		float ai = t - w.ti(k);
		boolean biteHole = (k & 1) == 1;
		float bs = biteHole ? w.bs(k) : 1.0f;
		float tw = TAU;
		float cmax0 = 0.0f, cmax1 = -1.0e9f;
		for (int m = 0; m < WEF_NC; m++) {
			float tau = ai - (0.1f + 0.35f * wefPh(m, k, 61));
			boolean on = biteHole && tau > 0.0f && ai <= 10.0f;
			float th = ((float) m + 0.6f * wefPh(m, k, 62)) / (float) WEF_NC * tw + 0.7f * (float) k;
			V3 dir = v3(cosf(th), 0.0f, sinf(th));
			V3 p0 = dir.mul(R + 3.0f).add(v3(0.0f, 2.0f, 0.0f));
			V3 v0 = dir.mul(18.0f + 26.0f * wefPh(m, k, 63)).add(v3(0.0f, bs * (60.0f + 60.0f * wefPh(m, k, 64)), 0.0f));
			V3 ph = wefFly(p0, v0, tau, 0.08f, 24.0f);
			V3 pt = wefFly(p0, v0, Math.max(tau - 0.45f, 0.0f), 0.08f, 24.0f);
			float rad = bs * (5.0f + 5.0f * wefPh(m, k, 65)) * (0.5f + 0.5f * smoothstep(0.0f, 0.3f, tau)) + 0.8f * tau;
			V3 hp = hh.add(ph), tp = hh.add(pt);
			float life = smoothstep(-8.0f, 2.0f, ph.y) * expf(-Math.max(tau - 3.0f, 0.0f) / 2.0f);
			float rr0 = on ? rad : 0.0f;
			put(o, base + 90 + 9 * m, hp.x, hp.y, hp.z, rr0, tp.x, tp.y, tp.z, on ? rad * 1.5f + 1.0f : 0.0f, on ? life : 0.0f);
			if (on) {
				float rr = Math.max(ph.lenXz(), pt.lenXz()) + rad * 2.0f;
				cmax0 = Math.max(cmax0, rr);
				cmax1 = Math.max(cmax1, Math.max(ph.y, pt.y) + rad * 2.0f);
			}
		}
		float pmax0 = 0.0f, pmax1 = -1.0e9f;
		boolean bite = ai > 0.0f && (ab <= 0.0f || ai < ab);
		float a0 = bite ? ai - 0.15f : ab;
		float sz = bite ? 1.1f * bs : w.sb(k);
		for (int m = 0; m < WEF_NP; m++) {
			float a = a0 - (0.04f + (bite ? 0.8f : 1.3f) * powf(wefPh(m, k, 51), 1.5f));
			boolean on = a > 0.0f && a0 <= 12.0f;
			float th = ((float) m + 0.6f * wefPh(m, k, 52)) / (float) WEF_NP * tw + (float) k;
			V3 dir = v3(cosf(th), 0.0f, sinf(th));
			float top = sz * (16.0f + 34.0f * wefPh(m, k, 53));
			float y = top * (1.0f - expf(-a / 1.3f)) - 1.4f * Math.max(a - 6.0f, 0.0f);
			float rr = R + 6.0f + 16.0f * wefPh(m, k, 54) + (bite ? 24.0f : 12.0f) * (1.0f - expf(-a / 2.0f)) + 2.5f * a;
			float rad = Math.min(sz * (5.0f + 10.0f * (1.0f - expf(-a / 1.2f))) + 0.6f * a, 16.0f);
			V3 c = hh.add(dir.mul(rr)).add(v3(0.0f, Math.max(y, rad * 0.4f), 0.0f));
			float life = smoothstep(0.0f, 0.25f, a) * expf(-Math.max(a - 2.0f, 0.0f) / 2.2f);
			put(o, base + 9 * m, c.x, c.y, c.z, on ? rad : 0.0f, -dir.z, 0.0f, dir.x, -1.6f * (1.0f - expf(-a / 2.2f)), on ? life : 0.0f);
			if (on) {
				pmax0 = Math.max(pmax0, rr + rad * 1.4f);
				pmax1 = Math.max(pmax1, Math.max(y, rad * 0.4f) + rad * 1.4f);
			}
		}
		put(o, base + 216, pmax0, pmax1, cmax0, cmax1);
		Hk h = hk(w, k, t);
		float[] rx = holeReach(w, k, t);
		float tin = biteHole ? w.tailIn(k) : -1.0e4f;
		put(o, base + 220, rx[0], rx[1], h.climb, h.tout, tin, h.sb, h.bs);
	}

	/** wef_hole_reach less the dome's part and its cap. */
	private static float[] holeReach(Wd w, int k, float t) {
		float r = 0.0f, top = 0.0f;
		final float life = 16.0f;
		final float fall = 32.0f;
		float ab = t - w.tb(k);
		if (ab > 0.0f && ab < life) {
			float s = w.sb(k);
			float rf = R + 10.0f + s * 75.0f * (1.0f - expf(-ab / 2.5f)) + 1.0f * ab;
			r = Math.max(rf + 30.0f, R + 34.0f + 3.5f * ab + 40.0f * s);
			top = s * 80.0f + 30.0f;
			if (ab < 6.0f) {
				top = Math.max(top, s * 125.0f);
			}
		}
		float ai = t - w.ti(k);
		if ((k & 1) == 1 && ai > -1.8f && ai < life) {
			float s = w.bs(k);
			float a = Math.max(ai, 0.0f);
			float rf = 45.0f + 310.0f * s * (1.0f - expf(-a / 1.8f));
			float rc = (R + 17.0f) - 8.0f * smoothstep(0.0f, 5.0f, a);
			float wid = 10.0f + 2.2f * Math.min(a, 6.0f) + 0.5f * Math.max(a - 6.0f, 0.0f);
			r = Math.max(r, Math.max(95.0f, rc + 2.6f * wid));
			top = Math.max(top, 1.1f * s * 80.0f + 30.0f);
			if (ai > 0.0f && ai < 12.0f) {
				r = Math.max(r, rf + 14.0f);
			}
			if (ai > 0.0f && ai < 10.0f) {
				top = Math.max(top, 250.0f);
				r = Math.max(r, 200.0f);
			}
		}
		float age = (k & 1) == 1 ? ai : ab;
		if (age > 2.0f && age < life) {
			r = Math.max(r, R + 12.0f + 3.0f * fall);
			top = Math.max(top, 14.0f);
		}
		return new float[] {r, top};
	}

	// ---- packing ----

	/** f32 to IEEE half (round to nearest even), as WGSL's unpack2x16float reads it. */
	static int f16Bits(float x) {
		int b = Float.floatToRawIntBits(x);
		int sign = (b >>> 16) & 0x8000;
		int e = (b >>> 23) & 0xff;
		int m = b & 0x7f_ffff;
		if (e == 0xff) {
			return sign | 0x7c00 | (m != 0 ? 0x200 : 0);
		}
		int e2 = e - 127 + 15;
		if (e2 >= 0x1f) {
			return sign | 0x7bff;
		}
		if (e2 <= 0) {
			if (e2 < -10) {
				return sign;
			}
			m |= 0x80_0000;
			int shift = 14 - e2;
			int half = 1 << (shift - 1);
			int r = m & ((1 << shift) - 1);
			int v = m >>> shift;
			if (r > half || (r == half && (v & 1) == 1)) {
				v += 1;
			}
			return (sign | v) & 0xFFFF;
		}
		int r = m & 0x1fff;
		int v = (e2 << 10) | (m >>> 13);
		if (r > 0x1000 || (r == 0x1000 && (v & 1) == 1)) {
			v += 1;
		}
		if (v >= 0x7c00) {
			return sign | 0x7bff;
		}
		return sign | v;
	}

	private static int pk16(float a, float b) {
		return f16Bits(a) | f16Bits(b) << 16;
	}

	private static int snorm16(float x) {
		return ((int) (short) (int) RustMath.round(clamp(x, -1.0f, 1.0f) * 32767.0f)) & 0xFFFF;
	}

	private static float sg(float v) {
		return v >= 0.0f ? 1.0f : -1.0f;
	}

	private static int oct(V3 a) {
		float s = Math.abs(a.x) + Math.abs(a.y) + Math.abs(a.z);
		float x = a.x / s, y = a.y / s;
		if (a.z < 0.0f) {
			float nx = (1.0f - Math.abs(y)) * sg(x);
			float ny = (1.0f - Math.abs(x)) * sg(y);
			x = nx;
			y = ny;
		}
		return snorm16(x) | snorm16(y) << 16;
	}

	private static final class Rec {
		final int[] w;
		final V3 c0, v;
		final float rmax;

		Rec(int[] w, V3 c0, V3 v, float rmax) {
			this.w = w;
			this.c0 = c0;
			this.v = v;
			this.rmax = rmax;
		}
	}

	private interface At {
		Pc at(float t);
	}

	/** How fast at(t) moves at t, taken over PCS_EPS: [vx, vy, vz, dan]. */
	private static float[] rates(At at, float t, Pc p) {
		Pc q = at.at(t + PCS_EPS);
		if (q.c.sub(p.c).len() < 8.0f) {
			V3 v = q.c.sub(p.c).mul(1.0f / PCS_EPS);
			return new float[] {v.x, v.y, v.z, (q.an - p.an) / PCS_EPS};
		}
		Pc m = at.at(t - PCS_EPS);
		V3 v = p.c.sub(m.c).mul(1.0f / PCS_EPS);
		return new float[] {v.x, v.y, v.z, (p.an - m.an) / PCS_EPS};
	}

	private static Rec rec(V3 base, Pc p, V3 v, float dan, float lb, int kind, int cls, int idx, int e0, int e1, float rb, float rmax, int extra) {
		V3 c0 = base.add(p.c);
		int block = p.kind == 11 ? 7 : p.kind == 10 ? 6 : p.kind;
		int meta = kind | cls << 2 | block << 5 | extra | idx << 16;
		float an = p.an % TAU;
		if (an < 0.0f) {
			an += TAU;
		}
		int[] w = {Float.floatToRawIntBits(c0.x), Float.floatToRawIntBits(c0.y), Float.floatToRawIntBits(c0.z), pk16(v.x, v.y), pk16(v.z, p.live),
				pk16((lb - p.live) / PCS_DT, dan), pk16(rb, 0.0f), e0, e1, oct(p.ax), meta, Float.floatToRawIntBits(an)};
		return new Rec(w, c0, v, rmax);
	}

	private static final class Src {
		final int[] words;
		final List<Rec> recs;
		final boolean sort;

		Src(int[] words, List<Rec> recs, boolean sort) {
			this.words = words;
			this.recs = recs;
			this.sort = sort;
		}
	}

	private static V3 rv(float[] r) {
		return v3(r[0], r[1], r[2]);
	}

	private static int bits(float f) {
		return Float.floatToRawIntBits(f);
	}

	/** The live pieces at strike time t (seed: the strike's, params[8]), by source; evals counted in evals[0]. */
	private static List<Src> piecesSrcs(int[] data, float t, float seed, long[] evals) {
		Wd w = new Wd(data);
		int seedI = RustMath.u32(seed);
		int n = w.n();
		List<Src> out = new ArrayList<>();
		float t1 = t + PCS_DT;
		for (int k = 0; k < 2 * n; k++) {
			final int kk = k;
			Hk h0 = hk(w, k, t), h1 = hk(w, k, t1);
			for (int cls0 = 0; cls0 < 5; cls0++) {
				final int cls = cls0;
				java.util.function.Predicate<Hk> open = h -> {
					if (cls < 3) {
						boolean breach = h.ab > 0.0f && h.ab < 9.0f;
						return breach && (cls != 2 || h.climb > 0.0f);
					}
					return h.ai > 0.0f && h.ai < 8.0f;
				};
				if (!open.test(h0) && !open.test(h1)) {
					continue;
				}
				Pn p0 = pn(cls, h0), p1 = pn(cls, h1);
				int cnt = Math.max(p0.cnt, p1.cnt);
				float base = Math.max(p0.base, p1.base);
				V3 hc = w.hole(k);
				List<Rec> recs = new ArrayList<>();
				float[] hts = {t, t1, t + PCS_EPS, t - PCS_EPS};
				Hk[] hs = new Hk[4];
				for (int j = 0; j < 4; j++) {
					hs[j] = hk(w, k, hts[j]);
				}
				for (int i0 = 0; i0 < cnt; i0++) {
					final int i = i0;
					At at = tt -> {
						Hk h = null;
						for (int j = 0; j < 4; j++) {
							if (hts[j] == tt) {
								h = hs[j];
								break;
							}
						}
						if (h == null) {
							h = hk(w, kk, tt);
						}
						Pc p = piece(cls, i, h, cls < 3 ? h.ab : h.ai, seedI);
						if (!open.test(h)) {
							p.live = 0.0f;
						}
						return p;
					};
					Pc p = at.at(t);
					float lb = at.at(t1).live;
					evals[0] += 2;
					if (Math.max(p.live, lb) <= 0.02f) {
						continue;
					}
					float[] vd = rates(at, t, p);
					evals[0] += 1;
					float rb = p.eb.len();
					recs.add(rec(hc, p, rv(vd), vd[3], lb, 0, cls, i, pk16(p.e.x, p.e.y), pk16(p.e.z, 0.0f), rb, rb * Math.max(p.live, lb), 0));
				}
				if (!recs.isEmpty()) {
					int[] sw = new int[8];
					sw[0] = cls << 4;
					sw[1] = bits(hc.x);
					sw[2] = bits(hc.y);
					sw[3] = bits(hc.z);
					sw[4] = bits(base);
					out.add(new Src(sw, recs, true));
				}
			}
		}
		for (int r = 0; r < n; r++) {
			RunT ra = runT(w, r, t), rb_ = runT(w, r, t1);
			if (!ra.active && !rb_.active) {
				continue;
			}
			int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
			for (RunT x : new RunT[] {ra, rb_}) {
				if (x.active) {
					lo = Math.min(lo, (int) Math.floor(x.lo / RUN_SP));
					hi = Math.max(hi, (int) Math.ceil(x.hi / RUN_SP));
				}
			}
			RunT re = runT(w, r, t + PCS_EPS);
			RunT rm = runT(w, r, t - PCS_EPS);
			List<Rec> recs = new ArrayList<>();
			for (int kk = lo; kk <= hi; kk++) {
				for (int q = 0; q < 3; q++) {
					Clod c = runClod(ra, r, kk, q, t);
					Clod cb = runClod(rb_, r, kk, q, t1);
					Pc p = c.p;
					float lb = cb.p.live;
					evals[0] += 2;
					if (Math.max(p.live, lb) <= 0.0f) {
						continue;
					}
					if (Math.max(c.pwy, cb.pwy) < -c.es0 * 2.2f) {
						continue;
					}
					Clod fwd = runClod(re, r, kk, q, t + PCS_EPS);
					Clod pe;
					float dtt;
					if (fwd.p.c.sub(p.c).len() < 8.0f) {
						pe = fwd;
						dtt = PCS_EPS;
					} else {
						pe = runClod(rm, r, kk, q, t - PCS_EPS);
						dtt = -PCS_EPS;
					}
					evals[0] += 2;
					V3 v = pe.p.c.sub(p.c).mul(1.0f / dtt);
					float dan = (pe.p.an - p.an) / dtt;
					float dpw = (pe.pwy - c.pwy) / dtt;
					float rmax = 1.7321f * (Math.min(c.es0 * 2.2f, 4.2f) * Math.max(p.live, lb) + 0.6f);
					recs.add(rec(ZERO, p, v, dan, lb, 1, q, kk, pk16(c.es0, c.pwy), pk16(dpw, 0.0f), 0.0f, rmax, c.keep ? 1 << 9 : 0));
				}
			}
			if (!recs.isEmpty()) {
				int[] sw = new int[8];
				sw[0] = 1;
				sw[1] = bits(ra.f.x);
				sw[2] = bits(ra.f.y);
				sw[3] = bits(ra.f.z);
				sw[4] = bits(ra.d0);
				sw[5] = bits(ra.d1);
				sw[6] = bits(ra.xh);
				sw[7] = bits((re.xh - ra.xh) / PCS_EPS);
				out.add(new Src(sw, recs, false));
			}
		}
		List<Rec> recs = new ArrayList<>();
		for (int i0 = 0; i0 < 36; i0++) {
			final int i = i0;
			At at = tt -> spit(w, i, tt);
			Pc p = at.at(t);
			float lb = at.at(t1).live;
			evals[0] += 2;
			if (Math.max(p.live, lb) <= 0.0f) {
				continue;
			}
			float[] vd = rates(at, t, p);
			recs.add(rec(ZERO, p, rv(vd), vd[3], lb, 2, 0, i, pk16(0.5f, 0.5f), pk16(0.5f, 0.0f), 0.9f, 0.9f, 0));
		}
		if (!recs.isEmpty()) {
			int[] sw = new int[8];
			sw[0] = 2;
			out.add(new Src(sw, recs, false));
		}
		return out;
	}

	private static int spread(int x0) {
		int x = x0, y = 0;
		for (int b = 0; b < 10; b++) {
			y |= (x & 1) << (3 * b);
			x >>>= 1;
		}
		return y;
	}

	private static int qz(float x, float l, float e) {
		return RustMath.u32(clamp((x - l) / Math.max(e, 1.0e-3f) * 1023.0f, 0.0f, 1023.0f));
	}

	/** The pieces' table at strike time t (PCS_LEN words, to go at WE_PCS_T). */
	public static int[] piecesWords(int[] data, float t, float seed) {
		long[] evals = {0};
		List<Src> srcs = piecesSrcs(data, t, seed, evals);
		int[] o = new int[PCS_LEN];
		int ns = 0, nsup = 0, ng = 0, np = 0;
		float pad = 0.05f;
		for (Src s : srcs) {
			if (ns >= PCS_NSRC || np >= PCS_NPC) {
				break;
			}
			if (s.sort && s.recs.size() > PCS_GRPN) {
				V3 lo = s.recs.get(0).c0, hi = lo;
				for (Rec r : s.recs) {
					lo = lo.min(r.c0);
					hi = hi.max(r.c0);
				}
				V3 ext = hi.sub(lo);
				final V3 flo = lo;
				s.recs.sort((a, b) -> Integer.compare(
						spread(qz(a.c0.x, flo.x, ext.x)) | spread(qz(a.c0.y, flo.y, ext.y)) << 1 | spread(qz(a.c0.z, flo.z, ext.z)) << 2,
						spread(qz(b.c0.x, flo.x, ext.x)) | spread(qz(b.c0.y, flo.y, ext.y)) << 1 | spread(qz(b.c0.z, flo.z, ext.z)) << 2));
			}
			System.arraycopy(s.words, 0, o, PCS_SRC + 8 * ns, 8);
			int g0 = ng;
			for (int c0 = 0; c0 < s.recs.size(); c0 += PCS_GRPN) {
				List<Rec> chunk = s.recs.subList(c0, Math.min(c0 + PCS_GRPN, s.recs.size()));
				if (ng >= PCS_NGRP || np + chunk.size() > PCS_NPC) {
					break;
				}
				V3 lo = v3(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE);
				V3 hi = v3(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE);
				for (Rec r : chunk) {
					V3 e = r.c0.add(r.v.mul(PCS_DT));
					float rr = r.rmax + pad;
					lo = lo.min(r.c0.min(e).sub(v3(rr, rr, rr)));
					hi = hi.max(r.c0.max(e).add(v3(rr, rr, rr)));
					System.arraycopy(r.w, 0, o, PCS_PC + PCS_W * np, PCS_W);
					np++;
				}
				int b = PCS_GRP + 8 * ng;
				put(o, b, lo.x, lo.y, lo.z, hi.x, hi.y, hi.z);
				o[b + 6] = (np - chunk.size()) | chunk.size() << 16;
				o[b + 7] = ns;
				ng++;
			}
			int g = g0;
			while (g < ng && nsup < PCS_NSUP) {
				int e = Math.min(g + PCS_SUPN, ng);
				float[] lo = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
				float[] hi = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
				for (int gg = g; gg < e; gg++) {
					int b = PCS_GRP + 8 * gg;
					for (int j = 0; j < 3; j++) {
						lo[j] = Math.min(lo[j], Float.intBitsToFloat(o[b + j]));
						hi[j] = Math.max(hi[j], Float.intBitsToFloat(o[b + 3 + j]));
					}
				}
				int b = PCS_SUP + 8 * nsup;
				for (int j = 0; j < 3; j++) {
					o[b + j] = bits(lo[j]);
					o[b + 3 + j] = bits(hi[j]);
				}
				o[b + 6] = g | (e - g) << 16;
				nsup++;
				g = e;
			}
			ns++;
		}
		o[0] = 1;
		o[1] = bits(t);
		o[2] = ns;
		o[3] = nsup;
		o[4] = ng;
		o[5] = np;
		o[6] = bits(PCS_DT);
		Wd w = new Wd(data);
		int ne = 0;
		for (int k = 0; k < 2 * w.n(); k++) {
			boolean bite = (k & 1) == 1;
			float te = bite ? w.ti(k) : w.tb(k);
			if (t - te > -PCS_DT && t - te < 25.0f + PCS_DT && ne < PCS_NEV) {
				V3 hp = w.hole(k);
				int b = PCS_EV + 8 * ne;
				o[b] = bite ? 1 : 0;
				o[b + 1] = bits(te);
				o[b + 2] = bits(bite ? 1.2f * w.bs(k) : w.sb(k));
				o[b + 3] = k;
				o[b + 4] = bits(hp.x);
				o[b + 5] = bits(hp.y);
				o[b + 6] = bits(hp.z);
				ne++;
			}
		}
		for (int i = 0; i < w.n(); i++) {
			float s0 = w.runSink(i), d = w.runSinkDur(i);
			if (t > s0 - PCS_DT && t < s0 + d + 1.5f + PCS_DT && ne < PCS_NEV) {
				V3 m = w.runFrom(i).add(w.archFrom(i)).mul(0.5f);
				int b = PCS_EV + 8 * ne;
				o[b] = 2;
				o[b + 1] = bits(s0);
				o[b + 2] = bits(d);
				o[b + 3] = i;
				o[b + 4] = bits(m.x);
				o[b + 5] = bits(m.y);
				o[b + 6] = bits(m.z);
				ne++;
			}
		}
		o[7] = ne;
		int hn = Math.min(2 * w.n(), PCS_NHK);
		for (int k = 0; k < hn; k++) {
			for (int j = 0; j < 2; j++) {
				float tt = j == 0 ? t : t + PCS_DT;
				hkWords(w, k, tt, o, PCS_HK + PCS_HKW * k + PCS_HKS * j);
			}
		}
		o[8] = 1;
		return o;
	}

	/**
	 * The tick's pieces into the strike's table at WE_PCS_T (the Rust's lib.rs tick, for the World Eater): `data` grown if shorter
	 * than WE_PCS_T + PCS_LEN; the array to use is returned.
	 */
	public static int[] tick(int[] data, float t, float seed) {
		int[] w = piecesWords(data, t, seed);
		int[] d = data.length < WE_PCS_T + PCS_LEN ? java.util.Arrays.copyOf(data, WE_PCS_T + PCS_LEN) : data;
		System.arraycopy(w, 0, d, WE_PCS_T, PCS_LEN);
		return d;
	}
}
