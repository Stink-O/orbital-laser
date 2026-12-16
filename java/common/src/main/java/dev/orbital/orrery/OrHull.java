package dev.orbital.orrery;

import dev.orbital.util.RustMath;

/**
 * <b>An island's points that can strike</b> (as it lay, from the origin), and how far from its pivot they reach: orrery.rs's {@code Hull}
 * and {@code hulls}, with {@link Turn} (its {@code Turn}) turning them to where the island is at a strike second (job A3a). The points are
 * flat: {@code pts[3 * i]}, {@code pts[3 * i + 1]}, {@code pts[3 * i + 2]} are the i-th's x, y, z.
 *
 * <p><b>Owner: package A (A3).</b>
 */
final class OrHull {
	/** The points, three floats each; {@link #count} of them are used. */
	float[] pts = new float[3 * 64];
	int count;
	/** How far from the island's pivot its furthest point is, and one more. */
	float r;

	void add(float x, float y, float z) {
		if (3 * count + 3 > pts.length) {
			pts = java.util.Arrays.copyOf(pts, pts.length * 2);
		}
		pts[3 * count] = x;
		pts[3 * count + 1] = y;
		pts[3 * count + 2] = z;
		count++;
	}

	/**
	 * Every island's, from the blocks read: its underside every third column, and up its walls where it has them ({@code hulls}). Row by row
	 * over the disc's columns, as the Rust walks them, so each hull's points are in the Rust's order.
	 */
	static OrHull[] all(OrGeo g, OrLand.Land land) {
		OrHull[] out = new OrHull[OrGeo.OR_N];
		for (int i = 0; i < out.length; i++) {
			out[i] = new OrHull();
		}
		// (which blocks are leaves, by the name's number: the walls' tops stop under the crowns)
		boolean[] leafy = new boolean[land.names.size() + 1];
		for (int id = 1; id < leafy.length; id++) {
			leafy[id] = land.names.nameOf(id).contains("leaves");
		}
		int r = (int) (OrGeo.OR_R + 10.0f);
		for (int z = -r; z <= r; z++) {
			if (z % 3 != 0) {
				continue;
			}
			for (int x = -r; x <= r; x++) {
				if (x % 3 != 0) {
					continue;
				}
				OrLand.LCol col = land.cols.get(RustMath.key(x, z));
				if (col == null) {
					continue;
				}
				short[] blocks = col.blocks;
				int low = -1;
				for (int j = 0; j < blocks.length; j++) {
					if (blocks[j] != 0) {
						low = j;
						break;
					}
				}
				if (low < 0) {
					continue;
				}
				int high = low;
				for (int j = blocks.length - 1; j >= 0; j--) {
					if (blocks[j] != 0 && !leafy[blocks[j]]) {
						high = j;
						break;
					}
				}
				OrGeo.Cell cell = g.cell((float) x, (float) z);
				float edge = cell == null ? 0.0f : cell.edge();
				float fx = (float) x, fz = (float) z;
				float y0 = (float) (col.start + low) + 0.3f, y1 = (float) (col.start + Math.max(high, low)) + 0.7f;
				OrHull hull = out[col.island];
				hull.add(fx, y0, fz);
				if (edge < 6.0f && y1 - y0 > 3.0f) {
					hull.add(fx, (y0 + y1) * 0.5f, fz);
					hull.add(fx, y1, fz);
				}
			}
		}
		for (int i = 0; i < out.length; i++) {
			float[] p = g.pivot(i);
			OrHull hull = out[i];
			float far = 0.0f;
			for (int k = 0; k < hull.count; k++) {
				float dx = hull.pts[3 * k] - p[0], dy = hull.pts[3 * k + 1] - p[1], dz = hull.pts[3 * k + 2] - p[2];
				far = Math.max(far, (float) Math.sqrt((double) (dx * dx + dy * dy + dz * dz)));
			}
			hull.r = far + 1.0f;
		}
		return out;
	}

	/**
	 * A pose as a matrix and a shift, for turning many points ({@code Turn}): island {@code i} at strike second {@code t}. {@code m} is the
	 * rotation's columns' x, y, z axes as {@code m[row][axis]}, {@code c} where the pivot is, {@code p} where it lay.
	 */
	static final class Turn {
		final float[][] m;
		final float[] c, p;

		Turn(OrGeo g, int i, float t) {
			OrGeo.Pose pose = g.pose(i, t);
			float[] x = OrQuat.rot(pose.q(), new float[] {1.0f, 0.0f, 0.0f});
			float[] y = OrQuat.rot(pose.q(), new float[] {0.0f, 1.0f, 0.0f});
			float[] z = OrQuat.rot(pose.q(), new float[] {0.0f, 0.0f, 1.0f});
			this.m = new float[][] {{x[0], y[0], z[0]}, {x[1], y[1], z[1]}, {x[2], y[2], z[2]}};
			this.c = pose.c().clone();
			this.p = g.pivot(i);
		}

		/** The point (x, y, z) of the island as it lay, where it is now, into {@code out[0..2]} (nothing allocated: the walk turns thousands). */
		void at(float x, float y, float z, float[] out) {
			float vx = x - p[0], vy = y - p[1], vz = z - p[2];
			out[0] = c[0] + m[0][0] * vx + m[0][1] * vy + m[0][2] * vz;
			out[1] = c[1] + m[1][0] * vx + m[1][1] * vy + m[1][2] * vz;
			out[2] = c[2] + m[2][0] * vx + m[2][1] * vy + m[2][2] * vz;
		}

		/** {@link #at(float, float, float, float[])} of {@code q} (three floats), a new array. */
		float[] at(float[] q) {
			float[] out = new float[3];
			at(q[0], q[1], q[2], out);
			return out;
		}
	}
}
