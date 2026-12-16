package dev.orbital.colossi;

import static dev.orbital.colossi.ClUtil.hash;

import dev.orbital.colossi.ClData.Rig;
import dev.orbital.colossi.ClData.Statue;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The Colossi's timeline and the giants' places (strike/colossi.rs's constants, `corner`, `middle`, `slam1`, `slam2`,
 * `character`, `leads`, `slam_point`, `slam_column`, `table_words`, `pose_words`, `load_rows`). Keep the CL_* times here and
 * the pass's (shaders/post/colossi.fsh, from the Rust's colossi.wgsl) in step.
 */
final class ClGeo {
	private ClGeo() {}

	static final float CL_LEN = 34.0f;
	/** `mod_data`'s layout (colossi.wgsl's): the five giants' records and the rigs. */
	static final int REC0 = 640;
	static final int REC = 64;
	static final int RIG0 = 448;
	static final int RIGS = 96;
	static final int MESH0 = 16;
	static final double CL_K = 4.4;
	static final double RING_R = 68.0 * CL_K;
	static final double[] RING_DEG = {-90.0, -18.0, 54.0, 126.0, 198.0};
	static final float T_RISE0 = 0.2f;
	static final float T_RISE_STEP = 0.2f;
	static final float SLAM0 = 11.0f;
	static final float SLAM_STEP = 0.6f;
	static final float SLAM2 = 18.0f;
	static final float T_BEAM0 = 18.0f;
	static final float CL_HIT = 20.0f;
	static final float CHARGE = 20.9f;
	static final float BURST = 22.4f;
	static final float BURST_STEP = 0.15f;
	static final float T_SWEEP0 = 25.0f;
	static final float T_SWEEP_STEP = 0.3f;
	static final int LOAD_R = 400;
	static final int KILL_R = 470;
	static final double CRATER_R = 36.0 * CL_K;
	static final double CRATER_D = 14.0 * CL_K;
	static final double TREE_R = 70.0 * CL_K;
	static final float CL_RISE_S = 6.5f;
	static final double SLAM_AHEAD = 40.0;
	static final double HAMMER_TALL = 40.0;
	static final int BURY = 9;
	/** Which pieces of each giant burst with its hammer (bit k piece k). */
	static final int[] BURST_MASK = {0x50, 0x58, 0x78, 0x70, 0x50};

	/** Each giant's way of moving (colossi.rs's `CHARACTER`: eager, stiff, showy, brute, wary). */
	static final float[][] CHARACTER = {
		{1.25f, 1.18f, 1.1f, 1.4f, 0.45f, 0.0f, 1.8f, 1.35f},
		{0.78f, 0.82f, 0.6f, 0.55f, -0.7f, 0.05f, 0.45f, 0.7f},
		{1.05f, 1.0f, 1.5f, 1.15f, -0.25f, -0.16f, 1.0f, 1.05f},
		{1.12f, 1.25f, 0.85f, 0.8f, 0.95f, 0.0f, 0.75f, 0.75f},
		{0.9f, 0.95f, 1.0f, 1.0f, 0.15f, 0.2f, 1.4f, 1.2f},
	};
	/** The combined blow's roll: when each slot's hammer lands before SLAM2. */
	static final float[] ROLL = {-1.2f, -0.9f, -0.6f, -0.3f, 0.0f};

	/** Where giant g's grid has its corner (its lowest x and z), in the world. */
	static int[] corner(int bx, int bz, int g, Statue st) {
		double th = Math.toRadians(RING_DEG[g]);
		double cx = bx + 0.5 + RING_R * Math.cos(th);
		double cz = bz + 0.5 + RING_R * Math.sin(th);
		return new int[] {(int) RustMath.round(cx - st.grid[0] / 2.0), (int) RustMath.round(cz - st.grid[2] / 2.0)};
	}

	/** The column of its middle, whose ground it stands on. */
	static int[] middle(int bx, int bz, int g, Statue st) {
		int[] o = corner(bx, bz, g, st);
		return new int[] {o[0] + st.grid[0] / 2, o[1] + st.grid[2] / 2};
	}

	static float swingSeconds(int g) {
		return 1.6f + 0.15f * hash(g, 5, 3);
	}

	static float slam1(int g) {
		return SLAM0 + SLAM_STEP * g + 0.12f * (hash(g, 7, 3) - 0.5f);
	}

	static int[] slam2Order(int bx, int bz) {
		int k = (int) (hash(bx, bz, 43) * 120.0f);
		List<Integer> left = new ArrayList<>(List.of(0, 1, 2, 3, 4));
		int[] order = new int[5];
		int[] f = {24, 6, 2, 1, 1};
		for (int i = 0; i < 5; i++) {
			order[i] = left.remove((k / f[i]) % left.size());
			k %= f[i];
		}
		return order;
	}

	static float slam2(int bx, int bz, int g) {
		int[] order = slam2Order(bx, bz);
		int slot = 4;
		for (int i = 0; i < 5; i++) {
			if (order[i] == g) {
				slot = i;
				break;
			}
		}
		float jit = slot == 4 ? 0.0f : 0.04f * (hash(g, 17, bx) - 0.5f);
		return SLAM2 + ROLL[slot] + jit;
	}

	static float[] character(int bx, int bz, int g) {
		int deal = (int) (hash(bx, bz, 41) * 5.0f);
		return CHARACTER[(g + deal) % 5];
	}

	static float[] leads(int bx, int bz, int g) {
		float l = character(bx, bz, g)[0];
		float up = T_RISE0 + T_RISE_STEP * g + CL_RISE_S;
		return new float[] {Math.max(Math.min(l, (slam1(g) - up + 0.4f) / 3.75f), 0.7f), Math.max(Math.min(l, (slam2(bx, bz, g) - slam1(g) - 0.7f) / 3.75f), 0.7f)};
	}

	/** Where giant g's hammer comes down, x and z from the target block's middle. */
	static double[] slamPoint(int bx, int bz, int g, Statue st) {
		Rig rig = Rig.read(st.design);
		double ax = bx + 0.5, az = bz + 0.5;
		int[] o = corner(bx, bz, g, st);
		double yaw = st.yaw, mirror = st.mirror ? -1.0 : 1.0, sc = st.height / 50.0;
		double s = Math.sin(yaw), c = Math.cos(yaw);
		double jx = rig.j()[0][0], jz = rig.j()[0][2] + SLAM_AHEAD;
		return new double[] {o[0] - ax + st.b[0] + mirror * sc * (c * jx + s * jz), o[1] - az + st.b[2] + sc * (-s * jx + c * jz)};
	}

	static int[] slamColumn(int bx, int bz, int g, Statue st) {
		double[] p = slamPoint(bx, bz, g, st);
		return new int[] {bx + (int) Math.floor(p[0] + 0.5), bz + (int) Math.floor(p[1] + 0.5)};
	}

	private static int f(float v) {
		return Float.floatToRawIntBits(v);
	}

	/** What the pass reads from its table: the packed meshes, then this strike's five giants standing on `ground`. */
	static int[] tableWords(int bx, int by, int bz, int[] ground) {
		int[] w = ClData.view().clone();
		ClUtil.Meter.spend(w.length * 4L);
		double ax = bx + 0.5, az = bz + 0.5;
		w[3] = 3;
		w[4] = f((float) (by + 1));
		w[5] = w[4];
		List<Statue> sts = ClData.statues();
		for (int g = 0; g < sts.size(); g++) {
			Statue st = sts.get(g);
			int base = REC0 + REC * g;
			int[] o = corner(bx, bz, g, st);
			float gf = g;
			float ts = slam1(g);
			int[] rec = {
				st.design,
				f(st.mirror ? -1.0f : 1.0f),
				f(st.height / 50.0f),
				f(st.yaw),
				f((float) (o[0] - ax) + st.b[0]),
				f((float) (ground[g] - BURY)),
				f((float) (o[1] - az) + st.b[2]),
				st.seed,
				f(0.85f + 0.3f * hash(g, 3, 9)),
				f(T_RISE0 + T_RISE_STEP * gf),
				f(ts),
				f(T_SWEEP0 + T_SWEEP_STEP * gf),
				f((float) st.grid[0]),
				f((float) st.grid[1]),
				f((float) st.grid[2]),
				st.cuts,
				f(st.spec[0]),
				f(st.spec[1]),
				f(st.spec[2]),
				f(st.spec[3]),
				f(st.b[0]),
				f(st.b[1]),
				f(st.b[2]),
			};
			System.arraycopy(rec, 0, w, base, rec.length);
			int[] pw = poseWords(bx, bz, g, st, ground[g]);
			System.arraycopy(pw, 0, w, base + 23, pw.length);
			for (int i = 0; i < st.pose.length; i++) {
				w[base + 48 + i] = f(st.pose[i]);
			}
		}
		return w;
	}

	/** The words 23 on of giant g's record. */
	static int[] poseWords(int bx, int bz, int g, Statue st, int ground) {
		Rig rig = Rig.read(st.design);
		double[] sp = slamPoint(bx, bz, g, st);
		int[] w = new int[25];
		w[0] = f(slam2(bx, bz, g));
		w[1] = f(swingSeconds(g));
		w[2] = f(hash(g, 11, 3));
		float[] ch = character(bx, bz, g);
		float[] ld = leads(bx, bz, g);
		w[3] = f(ld[0]);
		w[4] = f(ld[1]);
		for (int k = 1; k < 8; k++) {
			w[4 + k] = f(ch[k]);
		}
		w[13] = f((float) (HAMMER_TALL / rig.hammerExt()[1]));
		w[21] = f((float) sp[0]);
		w[22] = f((float) ground);
		w[23] = f((float) sp[1]);
		w[24] = BURST_MASK[g];
		return w;
	}

	/** Forceloads for the chunks within LOAD_R of the target: a row of chunks each. */
	static List<int[]> loadRows(int bx, int bz) {
		int x0 = (bx - LOAD_R) >> 4, x1 = (bx + LOAD_R) >> 4;
		int z0 = (bz - LOAD_R) >> 4, z1 = (bz + LOAD_R) >> 4;
		List<int[]> out = new ArrayList<>();
		for (int cz = z0; cz <= z1; cz++) {
			out.add(new int[] {x0 * 16, cz * 16, x1 * 16 + 15, cz * 16 + 15});
		}
		return out;
	}
}
