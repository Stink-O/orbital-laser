package dev.orbital.client.warp;

/**
 * The Fold's chain of rings (fold_warp.wgsl's `cp_rings`) and its crease pattern's nodes as the chain carries them (`cp_sheet`'s
 * sums and lifts), worked out once a frame here instead of once a vertex on the card.
 *
 * Both depend only on the strike's clock, the pattern and where the player stood from the target: the same for every vertex of a
 * frame. Yet each vertex worked them out again (`cp_rings`: the warp's own comment says "this is most of the vertices' work, every
 * one of them"; and, for each vertex's panel, its four nodes summed out along two creases and lifted), and with Distant Horizons'
 * far land under the warp that is tens of millions of vertices a frame. So the port works them out on the CPU, the same arithmetic
 * in floats, and FoldWarp hands them to the warp in its `warp_data` on every frame (the Fold has no other use for it:
 * render.set-warp-data is the Earthquake's). tools/build_warp.py has the generated vertex warp read them (`cp_rings_now`,
 * `cp_node_now`, `cp_sheet_now`) in place of working them out, with no fallback (kept in the shader, behind a branch never taken,
 * the rings' own code cost a third of what this saves). Checked against the shader's own (tools/warpbench, `WB_DUMP`): every
 * vertex lands within 0.003 blocks of where it did, 8 to 54 s, with each of the three patterns. The warp's vertex work is a third
 * less where it is heaviest (warpbench, ns a vertex: 2.36 to 1.47 at 22 s, 2.41 to 1.51 at 30 s, 3.09 to 1.88 at 46 s, 1.31 to
 * 1.14 at 52 s).
 *
 * Layout of warp_data: vec4 [i] (D[i].x, D[i].y, kk[i], 0) for the five rings, [5 + i] (sn[i], cs[i], ps[i], 0), [10] (foot.x,
 * foot.y, 1, 0); then the 60 nodes, node (k, n) of crease k and ring n the vec2 at word 44 + 2 (5 k + n) (vec4 11 + (5 k + n) / 2,
 * its xy for an even 5 k + n, zw for an odd); vec4 [41] (the ripple and the shock where the camera is, 1, 0: {@link #atCamera}, written
 * as the terrain is drawn, WorldWarp.dataAt). Keep it in step with build_warp.py's FOLD_RINGS and fold_sheet_now.
 */
public final class FoldRings {
	private FoldRings() {}

	/** 11 vec4s of the rings, then 30 of the pattern's nodes, then one of the land's motion where the camera is ({@link #atCamera}). */
	public static final int FLOATS = 168;
	private static final int CAMERA = 164;
	private static final int NODES = 44;

	private static final float FW_FOLD = 19.0f, FW_BEAT = 40.0f, FW_REL = 40.5f, FW_FLAT = 44.1f, FW_SLAM4 = 48.7f, FW_FALL = 0.8f;
	private static final float FW_LAY0 = 27.6f, FW_LAY1 = 32.6f, FW_BACK = 20.0f;
	private static final float CP_K = 0.75f, CP_DIA = 0.05f, CP_PRE = 0.62f, CP_REST = 0.5f;
	private static final int CP_N = 12;
	// (fold_warp.wgsl's tables: tools/foldview/pattern.py makes them)
	static final float[] CP_Q = {44.00f, 96.72f, 188.32f, 234.08f, 532.80f, 44.00f, 111.28f, 163.68f, 297.92f, 427.20f, 44.00f, 96.72f, 188.32f, 234.08f, 532.80f, 44.00f, 111.28f, 163.68f, 297.92f, 427.20f, 44.00f, 96.72f, 188.32f, 234.08f, 532.80f, 44.00f, 111.28f, 163.68f, 297.92f, 427.20f, 44.00f, 96.72f, 188.32f, 234.08f, 532.80f, 44.00f, 111.28f, 163.68f, 297.92f, 427.20f, 44.00f, 96.72f, 188.32f, 234.08f, 532.80f, 44.00f, 111.28f, 163.68f, 297.92f, 427.20f, 44.00f, 96.72f, 188.32f, 234.08f, 532.80f, 44.00f, 111.28f, 163.68f, 297.92f, 427.20f};
	static final float[] CP_Z = {-0.0850f, 0.0850f, -0.0850f, 0.0850f, -0.0850f, -0.0850f, 0.0850f, -0.0850f, 0.0850f, -0.0850f, -0.0850f, 0.0850f, -0.0850f, 0.0850f, -0.0850f, -0.0850f, 0.0850f, -0.0850f, 0.0850f, -0.0850f, -0.0850f, 0.0850f, -0.0850f, 0.0850f, -0.0850f, -0.0850f, 0.0850f, -0.0850f, 0.0850f, -0.0850f, -0.0850f, 0.0850f, -0.0850f, 0.0850f, -0.0850f, -0.0850f, 0.0850f, -0.0850f, 0.0850f, -0.0850f, -0.0850f, 0.0850f, -0.0850f, 0.0850f, -0.0850f, -0.0850f, 0.0850f, -0.0850f, 0.0850f, -0.0850f, -0.0850f, 0.0850f, -0.0850f, 0.0850f, -0.0850f, -0.0850f, 0.0850f, -0.0850f, 0.0850f, -0.0850f};
	static final float[] CP_AT = {12.83f, 13.35f, 13.99f, 14.24f, 15.43f, 13.45f, 14.09f, 14.46f, 15.17f, 15.69f, 13.07f, 13.59f, 14.23f, 14.48f, 15.67f, 13.78f, 14.42f, 14.79f, 15.50f, 16.02f, 13.21f, 13.73f, 14.37f, 14.62f, 15.81f, 13.61f, 14.25f, 14.62f, 15.33f, 15.85f, 12.93f, 13.45f, 14.09f, 14.34f, 15.53f, 13.91f, 14.55f, 14.92f, 15.63f, 16.15f, 13.33f, 13.85f, 14.49f, 14.74f, 15.93f, 13.68f, 14.32f, 14.69f, 15.40f, 15.92f, 13.01f, 13.53f, 14.17f, 14.42f, 15.61f, 13.51f, 14.15f, 14.52f, 15.23f, 15.75f};
	static final float[] CP_CORD = {13.80f, 14.27f, 14.70f, 15.02f, 16.41f, 13.97f, 14.02f, 14.55f, 14.89f, 16.59f, 13.94f, 13.99f, 15.04f, 15.14f, 16.60f, 13.62f, 14.21f, 15.13f, 15.28f, 16.30f, 13.85f, 14.45f, 15.14f, 15.50f, 16.38f, 13.75f, 14.50f, 15.21f, 15.24f, 16.37f, 13.32f, 14.13f, 15.05f, 14.73f, 16.38f, 13.51f, 14.24f, 15.26f, 15.03f, 16.72f, 14.01f, 14.45f, 15.30f, 15.38f, 16.57f, 14.14f, 14.04f, 14.82f, 15.13f, 16.30f, 13.79f, 13.90f, 14.91f, 15.15f, 16.47f, 13.71f, 14.19f, 15.18f, 15.34f, 16.54f};
	private static final float FW_TIP_UP = 115.0f, FW_TIP_ROOM = 1.22f, FW_TIP_RUN = 110.0f, FW_TIP_STAND = 110.0f, FW_TIP_BACK = 170.0f;

	/** The rings for the Fold's sixteen mod params (as the warp gets them: [0..2] the target, [3] the clock, [12..14] the player). */
	public static float[] of(float[] p) {
		float[] out = new float[FLOATS];
		float t = p[3];
		float tau = fwTau(t);
		float dx = p[12] - p[0], dz = p[14] - p[2];
		float dist = (float) Math.sqrt(dx * dx + dz * dz);
		float rb = clamp(dist * 0.56f, 60.0f, 150.0f);
		float kappa = mix(rb / 153.0f, 1.0f, t >= FW_REL ? 1.0f : fwLay(tau));
		float[] ph = new float[6];
		float[] ps = new float[6];
		float[] dX = new float[5], dY = new float[5], kk = new float[5], sn = new float[5], cs = new float[5];
		float soft = t >= FW_REL ? ss(25.5f, 27.5f, tau) : 1.0f;
		for (int i = 0; i < 5; i++) {
			ps[i] = fwP(i, 0.35f, tau, t);
			ph[i] = fwPhi(i, t) * ps[i] * fwLie(i, tau);
		}
		float last = 0f, prev = 0f, footX = 0f, footY = 0f;
		for (int i = 0; i < 5; i++) {
			float a0 = mix(ph[i], 0.5f * (last + ph[i]), soft);
			float a1 = mix(ph[i], 0.5f * (ph[i] + ph[i + 1]), soft);
			float[] d = fwArc(a0, a1);
			dX[i] = d[0];
			dY[i] = d[1];
			kk[i] = mix(1.0f, kappa, ps[i]);
			sn[i] = (float) Math.sin(a1);
			cs[i] = (float) Math.cos(a1);
			float rho = fwRing(i);
			footX += dX[i] * (rho - prev) * kk[i];
			footY += dY[i] * (rho - prev) * kk[i];
			prev = rho;
			last = ph[i];
		}
		float kn = 20.0f + FW_TIP_UP * kappa;
		float ceil = kn * FW_TIP_ROOM;
		if (t >= FW_REL) {
			kn = mix(FW_TIP_RUN, FW_TIP_STAND, ss(43.7f, FW_FLAT, t));
			ceil = FW_TIP_BACK;
		}
		float top = cpTip(footY, kn, ceil);
		float sc = top / Math.max(footY, 0.001f);
		for (int i = 0; i < 5; i++) {
			dY[i] *= sc;
		}
		footY = top;
		for (int i = 0; i < 5; i++) {
			out[4 * i] = dX[i];
			out[4 * i + 1] = dY[i];
			out[4 * i + 2] = kk[i];
			out[4 * (5 + i)] = sn[i];
			out[4 * (5 + i) + 1] = cs[i];
			out[4 * (5 + i) + 2] = ps[i];
		}
		out[40] = footX;
		out[41] = footY;
		out[42] = 1f;
		// ---- the pattern's nodes as the sheet has them (cp_sheet with the chain: `lifts`): out along crease k, one sum, up from the foot,
		// then lifted off the sheet; node (k, n) at word NODES + 2 (k * 5 + n) ----
		float amount = (t >= FW_REL ? 1.0f : mix(CP_PRE, 1.0f, ss(FW_FOLD, FW_FOLD + 5.0f, tau))) * mix(1.0f, CP_REST, fwLay(tau));
		int code = (int) Math.rint(((float) Math.ceil(p[10]) - p[10]) * 1024.0f) - 1;
		int mode = Math.max(0, Math.min(2, code / 100));
		int pinX = (code % 100) / 6, pinY = (code % 100) % 6;
		for (int k = 0; k < CP_N; k++) {
			float cx = 0f, cy = 0f, prevQ = 0f;
			float[] rawX = new float[5], rawY = new float[5];
			for (int j = 0; j < 5; j++) {
				float q = CP_Q[k * 5 + j];
				cx += dX[j] * (q - prevQ) * kk[j];
				cy += dY[j] * (q - prevQ) * kk[j];
				prevQ = q;
				rawX[j] = cx;
				rawY[j] = cy;
			}
			for (int n = 0; n < 5; n++) {
				float ox = rawX[n], oy = cy - rawY[n];
				float fall = t >= FW_REL ? ps[Math.min(n + 1, 5)] : 1.0f;
				float z = ox * cpLift(k, n, t, pinX, pinY, mode) * amount * fall;
				out[NODES + 2 * (k * 5 + n)] = ox + sn[n] * z;
				out[NODES + 2 * (k * 5 + n) + 1] = oy + cs[n] * z;
			}
		}
		return out;
	}

	/**
	 * What the warp takes off all the land so that the land under the camera stays where it is: the ripple and the bangs' shock at the
	 * target's distance from the camera (`fw_ripple(length(c.tgt.xz), t)`, `fw_shock(...)`), the same for every vertex of a draw but
	 * worked out by each, twice the ripple's and the shock's work. Into words CAMERA.. of `data` (a copy of {@link #of}'s), for the
	 * camera the terrain is drawn from, the target from it as the warp has it: (params - camera) - what the f32 leaves of the camera.
	 */
	public static void atCamera(float[] data, float[] p, double camX, double camZ) {
		if (data.length < FLOATS) {
			return;
		}
		float cx = (float) camX, cz = (float) camZ;
		float fx = (float) (camX - cx), fz = (float) (camZ - cz);
		float tx = (p[0] - cx) - fx, tz = (p[2] - cz) - fz;
		float r = (float) Math.sqrt(tx * tx + tz * tz);
		float t = p[3];
		data[CAMERA] = fwRipple(r, t);
		data[CAMERA + 1] = fwShock(r, t);
		data[CAMERA + 2] = 1f;
	}

	private static float fwGroup(float r2, float s) {
		if (s <= 0.0f) {
			return 0.0f;
		}
		float q2 = r2 + 20.0f * 20.0f;
		float q = (float) Math.sqrt(q2);
		float u = 400.0f * s * s * 0.25f;
		float x = u / q2 * 17.0f * 0.5f;
		if (x > 3.0f) {
			return 0.0f;
		}
		float b = 1.0f + q / 42.0f;
		return 0.706f * 17.0f * 17.0f * u / (q2 * q) * (float) Math.exp(-x * x) * b * (float) Math.sqrt(b) * (float) Math.cos(u / q);
	}

	/** fold_warp.wgsl's `fw_ripple`. */
	static float fwRipple(float r, float t) {
		if (t < 6.0f || t > 16.0f) {
			return 0.0f;
		}
		float r2 = r * r;
		float y = -2.8f * fwGroup(r2, t - 7.5f) + 4.6f * fwGroup(r2, t - 8.6f) - 6.6f * fwGroup(r2, t - 9.6f)
				+ 9.4f * fwGroup(r2, t - 10.6f) - 11.5f * fwGroup(r2, t - 11.5f);
		return y * (1.0f - ss(12.0f - 0.4f, 16.0f, t));
	}

	private static float fwWaveA(int i) {
		return switch (i) {
			case 4 -> 14.0f;
			case 3 -> 15.0f;
			case 2 -> 17.0f;
			case 1 -> 18.0f;
			default -> 22.0f;
		};
	}

	/** fold_warp.wgsl's `fw_shock`. */
	static float fwShock(float r, float t) {
		final float life = 3.2f, landR = 480.0f, erupt = 49.9f;
		float y = 0.0f;
		for (int i = 0; i < 5; i++) {
			float age = t - fwHit(i);
			if (age > 0.0f && age < life) {
				float from = i == 0 ? landR : fwRing(i);
				float at = from + 380.0f * age * (1.0f - 0.1f * age);
				float x = (r - at) / (24.0f + 26.0f * age);
				float body = (float) Math.exp(-x * x * (x > 0.0f ? 1.0f : 0.28f)) * (float) Math.cos(x * 2.3f);
				y += fwWaveA(i) * body * (float) Math.exp(-0.55f * age) * (float) Math.sqrt((from + 120.0f) / (at + 120.0f)) * ss(0.0f, 0.05f, age)
						* (1.0f - ss(2.4f, life, age)) * ss(from - 30.0f, from, r);
			}
		}
		float e = t - erupt;
		if (e > 0.0f && e < life + 1.0f) {
			float at = landR + 420.0f * e * (1.0f - 0.09f * e);
			float x = (r - at) / (26.0f + 30.0f * e);
			y += 17.0f * (float) Math.exp(-x * x * (x > 0.0f ? 1.0f : 0.28f)) * (float) Math.cos(x * 2.3f) * (float) Math.exp(-0.5f * e)
					* (float) Math.sqrt((landR + 120.0f) / (at + 120.0f)) * ss(0.0f, 0.05f, e) * (1.0f - ss(3.0f, life + 1.0f, e));
		}
		return y * (t >= FW_SLAM4 ? ss(landR - 10.0f, landR + 30.0f, r) : 1.0f);
	}

	/** fold_warp.wgsl's `cp_lift`: how far node (k, i) stands off the sheet, of how far out it is. */
	private static float cpLift(int k, int i, float t, int pinX, int pinY, int mode) {
		boolean pinned = (k == pinX || k == (pinX + 1) % CP_N) && (i == pinY || i == pinY - 1);
		if (i >= 4 || pinned) {
			return 0f;
		}
		float ring = CP_Z[k * 5 + i];
		if (mode == 2) {
			ring += ((k + i) & 1) == 1 ? CP_DIA : -CP_DIA;
		}
		float big = CP_K * ((k & 1) == 0 ? 0.261799f : -0.261799f);
		if (t < 19.0f) {
			big *= ss(0.0f, 1.5f, t - CP_AT[k * 5 + i]);
			ring *= ss(0.0f, 1.4f, t - CP_CORD[k * 5 + i]);
		}
		return big + ring;
	}

	static float ss(float a, float b, float x) {
		float u = clamp((x - a) / (b - a), 0f, 1f);
		return u * u * (3.0f - 2.0f * u);
	}

	private static float clamp(float x, float a, float b) {
		return Math.max(a, Math.min(b, x));
	}

	private static float mix(float a, float b, float t) {
		return a + (b - a) * t;
	}

	private static float fwRing(int i) {
		return switch (i) {
			case 0 -> 44.0f;
			case 1 -> 104.0f;
			case 2 -> 176.0f;
			case 3 -> 290.0f;
			default -> 480.0f;
		};
	}

	private static float fwPhi(int i, float rt) {
		if (rt >= FW_REL) {
			return switch (i) {
				case 0 -> 0.14f;
				case 1 -> 0.48f;
				case 2 -> 0.92f;
				case 3 -> 1.3f;
				default -> 1.5f;
			};
		}
		return switch (i) {
			case 0 -> 0.1f;
			case 1 -> 0.38f;
			case 2 -> 0.78f;
			case 3 -> 1.12f;
			default -> 0.7f;
		};
	}

	private static float fwLie(int i, float tau) {
		float t0 = FW_LAY0 + 0.9f * (4 - i);
		return 1.0f - ss(t0, t0 + 2.6f, tau);
	}

	private static float fwLay(float tau) {
		return ss(28.8f, FW_LAY1, tau);
	}

	private static float fwHit(int i) {
		return switch (i) {
			case 4 -> 44.1f;
			case 3 -> 45.2f;
			case 2 -> 46.3f;
			case 1 -> 47.4f;
			default -> FW_SLAM4;
		};
	}

	private static float fwP(int i, float lead, float tau, float t) {
		if (t >= FW_REL) {
			float u = clamp((t - fwHit(i) + FW_FALL) / FW_FALL, 0f, 1f);
			return 1.0f - u * u * u;
		}
		return ss(0.0f, 3.6f, tau - FW_FOLD - 2.1f * i - lead);
	}

	private static float[] fwArc(float a0, float a1) {
		float c = a1 - a0; // (L = 1, x = 1)
		if (Math.abs(a1 - a0) < 0.002f) {
			return new float[] {(float) Math.cos(a0), (float) Math.sin(a0)};
		}
		float e = a0 + c;
		return new float[] {((float) Math.sin(e) - (float) Math.sin(a0)) / c, ((float) Math.cos(a0) - (float) Math.cos(e)) / c};
	}

	private static float cpTip(float x, float knee, float ceil) {
		float room = ceil - knee;
		return x > knee ? knee + room * (1.0f - (float) Math.exp((knee - x) / room)) : x;
	}

	private static float fwH(float ax, float ay, float az, float bx, float by, float bz, float t) {
		float w = bx - ax;
		float u = clamp((t - ax) / w, 0f, 1f);
		float u2 = u * u;
		float u3 = u2 * u;
		return ay * (2.0f * u3 - 3.0f * u2 + 1.0f) + by * (3.0f * u2 - 2.0f * u3) + w * (az * (u3 - 2.0f * u2 + u) + bz * (u3 - u2));
	}

	/** fold_warp.wgsl's `fw_tau`: the fold's clock. */
	static float fwTau(float t) {
		if (t < FW_BEAT) {
			return t;
		}
		if (t < FW_REL) {
			return FW_BEAT;
		}
		if (t < 42.2f) {
			return fwH(FW_REL, FW_BEAT, 0.0f, 42.2f, 34.6f, -3.0f, t);
		}
		if (t < 42.55f) {
			return fwH(42.2f, 34.6f, -3.0f, 42.55f, 32.0f, -8.5f, t);
		}
		if (t < 42.88f) {
			return fwH(42.55f, 32.0f, -8.5f, 42.88f, 31.1f, -1.0f, t);
		}
		if (t < 43.3f) {
			return fwH(42.88f, 31.1f, -1.0f, 43.3f, 28.37f, -6.7f, t);
		}
		float u = clamp((t - FW_REL) / (FW_FLAT - FW_REL), 0f, 1f);
		return FW_BEAT - (FW_BEAT - FW_BACK) * u * u * (3.11f + u * (-5.05f + u * 2.94f));
	}
}
