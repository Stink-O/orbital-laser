package dev.orbital.client.warp;

import java.io.DataInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Checks FoldCull's bound against the Fold's real warp, vertex by vertex (perf loop, jc9-foldripple). Needs no game: FoldRings and
 * FoldCull only.
 *
 *   javac -d build/fc common/src/client/java/dev/orbital/client/warp/FoldRings.java common/src/client/java/dev/orbital/client/warp/FoldCull.java tools/FoldCullCheck.java
 *   java -cp build/fc dev.orbital.client.warp.FoldCullCheck params T MODE LEVEL > p.txt      # warpbench's 24 numbers for clock T
 *   java -cp build/fc dev.orbital.client.warp.FoldCullCheck data p.txt > d.txt               # warp_data (FoldRings, the camera's ripple)
 *   WB_Y="-240 140" WB_POINTS=pts.bin WB_DUMP=out.bin WB_DATA=d.txt build/warpbench fold_vertex.glsl p.txt N RADIUS
 *   java -cp build/fc dev.orbital.client.warp.FoldCullCheck check p.txt pts.bin out.bin
 *
 * `check` prints, for the moment, how many vertices moved, the most any moved, and how many moved further than the bound FoldCull gives
 * for a box holding only that vertex (the bound only grows with a box: a vertex within its own bound is within any box's that holds it),
 * with the worst ratio of motion to bound. Near the drop (no bound claimed) vertices are counted apart.
 */
public final class FoldCullCheck {
	private FoldCullCheck() {}

	public static void main(String[] a) throws IOException {
		switch (a[0]) {
			case "params" -> params(Float.parseFloat(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]), a.length < 5 || !a[4].equals("off"));
			case "data" -> data(read(a[1]));
			case "check" -> check(read(a[1]), floats(a[2]), floats(a[3]));
			case "table" -> table(Integer.parseInt(a[1]));
			default -> throw new IllegalArgumentException(a[0]);
		}
	}

	/** The target 476 blocks west of the camera, the player on a platform 110 over it (fold-perf.md's warpbench set-up). */
	private static void params(float t, int mode, int level, boolean real) {
		int code = 100 * mode + 22;
		float p10 = level - (code + 1) / 1024.0f;
		float[] p = {-1376f, 70f, -1276f, t, 0f, 0f, 0f, 0f, 0.37f, 1f, p10, 0f, -900f, 180.2f, -1276f, real ? 0.5f : 0f,
				-900f, 181.8f, -1276f, 0f, 0f, 0f, 0f, 1f};
		StringBuilder b = new StringBuilder();
		for (float v : p) {
			b.append(v).append(' ');
		}
		System.out.println(b.toString().trim());
	}

	private static void data(float[] p) {
		float[] d = FoldRings.of(java.util.Arrays.copyOf(p, 16));
		FoldRings.atCamera(d, p, p[16] + p[20], p[18] + p[22]);
		StringBuilder b = new StringBuilder();
		for (float v : d) {
			b.append(v).append(' ');
		}
		System.out.println(b.toString().trim());
	}

	private static void check(float[] p, float[] pts, float[] out) {
		double cx = p[16] + p[20], cy = p[17] + p[21], cz = p[18] + p[22];
		double t = p[3];
		double dc = Math.hypot(p[0] - cx, p[2] - cz);
		FoldCull.Bound b = FoldCull.make(java.util.Arrays.copyOf(p, 16), 0, t, t, dc);
		FoldCull.bound = b;
		FoldCull.on = true;
		int n = pts.length / 3, moved = 0, over = 0, near = 0;
		double most = 0, worst = 0, mostH = 0, mostV = 0, padHMin = 1e9, padVMax = 0;
		String worstAt = "";
		for (int i = 0; i < n; i++) {
			double x = cx + pts[3 * i], y = cy + pts[3 * i + 1], z = cz + pts[3 * i + 2];
			double wx = cx + out[6 * i], wy = cy + out[6 * i + 1], wz = cz + out[6 * i + 2];
			double dh = Math.hypot(wx - x, wz - z), dv = Math.abs(wy - y);
			if (dh + dv > 0.01) {
				moved++;
			}
			double ph = FoldCull.padH(x, z, x, z), pv = FoldCull.padV(x, z, x, z, y);
			if (!(ph < 1e6)) {
				near++;
				continue;
			}
			most = Math.max(most, Math.hypot(dh, dv));
			mostH = Math.max(mostH, dh);
			mostV = Math.max(mostV, dv);
			padVMax = Math.max(padVMax, pv);
			double ratio = Math.max(dh / ph, dv / pv);
			if (ratio > worst) {
				worst = ratio;
				worstAt = String.format("at r %.0f y %.0f: moved %.2f across %.2f up, bound %.2f %.2f", Math.hypot(x - p[0], z - p[2]), y - p[1], dh, dv, ph, pv);
			}
			if (dh > ph || dv > pv) {
				over++;
			}
		}
		System.out.printf("t %.2f: %d vertices, %d moved, %d near the drop (no bound), most moved %.2f (across %.2f, up/down %.2f), bound up to %.1f; "
				+ "OVER THE BOUND %d, worst %.3f of it %s%n", t, n, moved, near, most, mostH, mostV, padVMax, over, worst, worstAt);
	}

	/** The bound's windows through the ripples at a few distances from the target (land 40 over it): across, up/down. */
	private static void table(int mode) {
		int code = 100 * mode + 22;
		float[] p = {-1376f, 70f, -1276f, 0f, 0f, 0f, 0f, 0f, 0.37f, 1f, -5f - (code + 1) / 1024.0f, 0f, -900f, 180.2f, -1276f, 0.5f};
		double[] rs = {100, 250, 400, 600, 1000, 2000, 4000};
		StringBuilder h = new StringBuilder("window      ");
		for (double r : rs) {
			h.append(String.format("%10.0f", r));
		}
		System.out.println(h);
		for (int w = 11; w <= 36; w++) {
			FoldCull.bound = FoldCull.make(p, w, 476.0);
			FoldCull.on = true;
			StringBuilder b = new StringBuilder(String.format("%5.1f-%5.1f ", FoldCull.bound.tlo(), FoldCull.bound.thi()));
			for (double r : rs) {
				double x = p[0] + r;
				double hh = FoldCull.padH(x, p[2], x, p[2]), vv = FoldCull.padV(x, p[2], x, p[2], p[1] + 40);
				b.append(hh < 1e6 ? String.format("%4.1f/%5.1f", hh, vv) : "      near");
			}
			System.out.println(b);
		}
	}

	private static float[] read(String path) throws IOException {
		String[] w = Files.readString(Path.of(path)).trim().split("\\s+");
		float[] f = new float[w.length];
		for (int i = 0; i < w.length; i++) {
			f[i] = Float.parseFloat(w[i]);
		}
		return f;
	}

	private static float[] floats(String path) throws IOException {
		byte[] bytes = Files.readAllBytes(Path.of(path));
		float[] f = new float[bytes.length / 4];
		ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(f);
		return f;
	}
}
