package dev.orbital.orrery;

import dev.orbital.Blocks;
import dev.orbital.util.RustMath;
import java.util.Map;

/**
 * What the swap lays down (orrery.rs's {@code stamp}, {@code scorch}, {@code crater}): an island's blocks put where it comes to rest, the
 * ring of burnt land round the pit, and the craters. Pure functions of the geo and the land read; the f32 arithmetic and the casts are
 * the Rust's, so the runs are the Rust's to the block ({@code tools/parity/compare.py orrery --java}).
 *
 * <p><b>Owner: package A</b> (A2).
 */
final class OrLandSwap {
	private OrLandSwap() {}

	/** Half the width of the grid an island's columns are held in, and its width. */
	private static final int HALF = 36;
	private static final int WIDE = 2 * HALF + 1;

	/**
	 * Part {@code part} of {@code parts} of island i laid down where it comes to rest: each block of the world there asks which of the island's
	 * it holds (so the turned island has no holes).
	 */
	static Blocks stamp(OrGeo g, OrLand.Land land, int i, int part, int parts) {
		Blocks b = new Blocks();
		// (the island's box as it lay, its columns in a grid)
		int[] lo = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
		int[] hi = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
		int cx = (int) RustMath.roundF(g.seeds[i][0]), cz = (int) RustMath.roundF(g.seeds[i][1]);
		OrLand.LCol[] grid = new OrLand.LCol[WIDE * WIDE];
		for (int z = cz - HALF; z <= cz + HALF; z++) {
			for (int x = cx - HALF; x <= cx + HALF; x++) {
				OrLand.LCol col = land.col(x, z);
				if (col == null || col.island != i) {
					continue;
				}
				int y0 = col.start;
				grid[(z - cz + HALF) * WIDE + (x - cx + HALF)] = col;
				lo = new int[] {Math.min(lo[0], x), Math.min(lo[1], y0), Math.min(lo[2], z)};
				hi = new int[] {Math.max(hi[0], x), Math.max(hi[1], y0 + col.blocks.length - 1), Math.max(hi[2], z)};
			}
		}
		if (lo[0] > hi[0]) {
			return b;
		}
		OrGeo.Pose pose = g.pose(i, OrGeo.OR_T_SWAP);
		float[] p = g.pivot(i);
		float[] a = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
		float[] zz = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
		for (int k = 0; k < 8; k++) {
			float[] corner = {(k & 1) == 0 ? (float) lo[0] - 0.5f : (float) hi[0] + 0.5f, (k & 2) == 0 ? (float) lo[1] : (float) hi[1] + 1.0f,
					(k & 4) == 0 ? (float) lo[2] - 0.5f : (float) hi[2] + 0.5f};
			float[] r = OrQuat.rot(pose.q(), new float[] {corner[0] - p[0], corner[1] - p[1], corner[2] - p[2]});
			for (int n = 0; n < 3; n++) {
				float w = pose.c()[n] + r[n];
				a[n] = Math.min(a[n], w);
				zz[n] = Math.max(zz[n], w);
			}
		}
		float[] inv = OrQuat.conj(pose.q());
		// (up a column of the world there is a straight line through the island as it lay: walked by steps, and only where it passes through the island's box)
		float[] up = OrQuat.rot(inv, new float[] {0.0f, 1.0f, 0.0f});
		int x0 = (int) Math.floor(a[0]), x1 = (int) Math.ceil(zz[0]);
		int y0 = (int) Math.floor(a[1]), y1 = (int) Math.ceil(zz[1]);
		int z0 = (int) Math.floor(a[2]), z1 = (int) Math.ceil(zz[2]);
		float[] boxLo = {(float) lo[0] - 0.5f, (float) lo[1], (float) lo[2] - 0.5f};
		float[] boxHi = {(float) hi[0] + 0.5f, (float) hi[1] + 1.0f, (float) hi[2] + 0.5f};
		for (int x = x0; x <= x1; x++) {
			if ((x - x0) % parts != part) {
				continue;
			}
			for (int z = z0; z <= z1; z++) {
				// (the column's bottom block's middle, taken back to where the island lay)
				float[] r = OrQuat.rot(inv, new float[] {(float) x - pose.c()[0], (float) y0 + 0.5f - pose.c()[1], (float) z - pose.c()[2]});
				float[] s0 = {r[0] + p[0], r[1] + p[1], r[2] + p[2]};
				float k0 = 0.0f, k1 = (float) (y1 - y0);
				for (int n = 0; n < 3; n++) {
					if (Math.abs(up[n]) < 1e-5f) {
						if (s0[n] < boxLo[n] || s0[n] > boxHi[n]) {
							k1 = -1.0f;
						}
						continue;
					}
					float t0 = (boxLo[n] - s0[n]) / up[n], t1 = (boxHi[n] - s0[n]) / up[n];
					k0 = Math.max(k0, Math.min(t0, t1));
					k1 = Math.min(k1, Math.max(t0, t1));
				}
				if (k1 < k0) {
					continue;
				}
				int ka = (int) Math.floor(k0), kb = (int) Math.ceil(k1);
				boolean running = false;
				int runFrom = 0, runBlock = 0;
				for (int k = ka; k <= kb + 1; k++) {
					int y = y0 + k;
					int v = 0;
					if (k <= kb && y <= y1) {
						float f = (float) k;
						int sx = (int) Math.floor(s0[0] + up[0] * f + 0.5f), sy = (int) Math.floor(s0[1] + up[1] * f), sz = (int) Math.floor(s0[2] + up[2] * f + 0.5f);
						int gx = sx - cx + HALF, gz = sz - cz + HALF;
						if (gx >= 0 && gz >= 0 && gx < WIDE && gz < WIDE) {
							OrLand.LCol col = grid[gz * WIDE + gx];
							if (col != null) {
								int at = sy - col.start;
								if (at >= 0 && at < col.blocks.length) {
									v = col.blocks[at];
								}
							}
						}
					}
					// (v 0: air, or nothing there)
					if (running && v != 0 && v == runBlock) {
						continue;
					}
					if (running) {
						b.run(g.origin[0] + x, g.origin[2] + z, g.origin[1] + runFrom, g.origin[1] + y - 1, land.names.nameOf(runBlock));
					}
					running = v != 0;
					runFrom = y;
					runBlock = v;
				}
			}
		}
		return b;
	}

	/**
	 * Part {@code part} of {@code parts} of the ring of burnt land round the pit, out to 124: the top block of each column charred, thickest
	 * near the pit, with what stood on it gone.
	 */
	static Blocks scorch(OrGeo g, int part, int parts) {
		Blocks b = new Blocks();
		int r = 124;
		for (int z = -r; z <= r; z++) {
			if ((z + r) % parts != part) {
				continue;
			}
			for (int x = -r; x <= r; x++) {
				float d = (float) Math.sqrt((float) (x * x + z * z));
				if (!(d >= 80.0f && d <= 124.0f)) {
					continue;
				}
				// (the lip of the pit broken down in slopes and gullies, not cut square)
				float lip = (101.0f - d) * 1.05f + (OrGeo.vn(g.seed, (float) x / 8.0f, (float) z / 8.0f, 52) - 0.5f) * 13.0f
						+ (OrGeo.vn(g.seed, (float) x / 3.0f, (float) z / 3.0f, 54) - 0.5f) * 4.0f;
				if (d < 101.0f && lip >= 1.0f && g.cell((float) x, (float) z) == null) {
					int wx = g.origin[0] + x, wz = g.origin[2] + z;
					int deep = (int) lip;
					b.put(wx, wz, -deep, 6, "minecraft:air", null, true);
					String skin = OrGeo.h(g.seed, x, z, 53) < 0.5f ? "minecraft:coarse_dirt" : "minecraft:gravel";
					b.put(wx, wz, -deep - 1, -deep - 1, skin, null, true);
					continue;
				}
				float n = OrGeo.vn(g.seed, (float) x / 5.0f, (float) z / 5.0f, 50);
				float thin = OrGeo.h(g.seed, x, z, 51);
				float reach = 1.0f - (d - 82.0f) / 42.0f;
				if (n + thin * 0.35f > reach + 0.22f) {
					continue;
				}
				int wx = g.origin[0] + x, wz = g.origin[2] + z;
				String block = thin < 0.1f ? "minecraft:blackstone" : n < 0.35f ? "minecraft:coarse_dirt" : n < 0.5f ? "minecraft:gravel"
						: n < 0.62f ? "minecraft:tuff" : "minecraft:coarse_dirt";
				b.put(wx, wz, -1, -1, block, null, true);
				b.put(wx, wz, 0, 1, "minecraft:air", null, true);
			}
		}
		return b;
	}

	/** A crater at {@code at} (from the origin), {@code r} across and {@code deep} under {@code floor}, lined with what the strike leaves. */
	static void crater(Blocks b, OrGeo g, float[] at, float r, float deep, float floor, boolean lava, Map<Long, Short> ploughed) {
		int ri = (int) r + 3;
		int cx = (int) RustMath.roundF(at[0]), cz = (int) RustMath.roundF(at[1]);
		for (int dz = -ri; dz <= ri; dz++) {
			for (int dx = -ri; dx <= ri; dx++) {
				float d = (float) Math.sqrt((float) (dx * dx + dz * dz));
				int x = cx + dx, z = cz + dz;
				float rr = r * (0.88f + 0.24f * OrGeo.vn(g.seed, (float) x / 6.0f, (float) z / 6.0f, 40));
				if (d > rr + 3.0f) {
					continue;
				}
				int wx = g.origin[0] + x, wz = g.origin[2] + z;
				float q = d / rr;
				float k = Math.max(1.0f - q * q, 0.0f);
				int y = g.origin[1] + (int) RustMath.roundF(floor - deep * k);
				// (lined at the bottom of a furrow, where one runs under it)
				Short to = ploughed.get(RustMath.key(x, z));
				if (to != null) {
					y = Math.min(y, g.origin[1] + to - 1);
				}
				int top = g.origin[1] + (int) (floor + 14.0f);
				float n = OrGeo.vn(g.seed, (float) x / 3.5f, (float) z / 3.5f, 41);
				float m = OrGeo.vn(g.seed, (float) x / 1.9f, (float) z / 1.9f, 42);
				String skin = n > 0.7f && m > 0.62f && lava ? "minecraft:magma_block" : n > 0.74f ? "minecraft:blackstone" : n > 0.56f ? "minecraft:tuff"
						: n > 0.4f ? "minecraft:coarse_dirt" : n > 0.24f ? "minecraft:gravel" : "minecraft:cobbled_deepslate";
				if (d <= rr) {
					if (lava && d < rr * 0.42f) {
						b.run(wx, wz, y, y + 1, "minecraft:lava");
						b.run(wx, wz, y - 2, y - 1, "minecraft:obsidian");
						b.run(wx, wz, y + 2, top, "minecraft:air");
					} else {
						b.run(wx, wz, y - 2, y, skin);
						b.run(wx, wz, y + 1, top, "minecraft:air");
					}
				} else {
					b.run(wx, wz, y - 1, y, skin);
				}
			}
		}
	}
}
