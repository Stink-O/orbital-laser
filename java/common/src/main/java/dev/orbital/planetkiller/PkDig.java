package dev.orbital.planetkiller;

import static dev.orbital.planetkiller.PkGeo.*;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;
import dev.orbital.Tidy;

/**
 * The crater and the land blown flat round it (strike.rs's `pk_dig_cell`, `pk_clear`, `pk_tidy_edge`, `pk_crater`): worked out
 * a few chunk columns a stage, nearest first, each stage just before it falls due.
 */
final class PkDig {
	private PkDig() {}

	private static final String SCULK = "#minecraft:sculk_replaceable";
	private static final String[] BOULDER = {"minecraft:blackstone", "minecraft:tuff", "minecraft:cobbled_deepslate", "minecraft:basalt", "minecraft:deepslate"};
	private static final String[] RUBBLE = {"minecraft:blackstone", "minecraft:basalt", "minecraft:cobbled_deepslate", "minecraft:magma_block", "minecraft:blackstone"};

	/**
	 * Dig the crater under chunk column (x0, z0) at `t` (with the land over it, from ABOVE up, `land`), straight into the
	 * chunks, a run of blocks up each column: the bowl dug to its floor, its floor laid, boulders strewn, the faces round it
	 * lined with strata; and down the middle the shaft, ragged, ledged and overhung, to the bedrock.
	 */
	static void digCell(Plan p, double[] point, int x0, int z0, float t, boolean land, int floorY, int sky, int seed) {
		int by = p.by;
		int top = land ? Math.min(by + ABOVE, sky) : by;
		Blocks b = new Blocks();
		int[][] dep = new int[18][18];
		double[][] low = new double[18][18];
		int[] one = new int[1];
		for (int j = 0; j < 18; j++) {
			for (int i = 0; i < 18; i++) {
				double dx = (double) (x0 + i - 1) + 0.5 - point[0], dz = (double) (z0 + j - 1) + 0.5 - point[2];
				low[j][i] = PkStone.bowl(dx, dz, seed, one);
				dep[j][i] = Math.min(one[0], by - floorY);
			}
		}
		double[][] cracks = new double[9][];
		for (int k = 0; k < 9; k++) {
			double a = ((double) k + 0.6 * mh(k, seed, 61)) * 2.0 * Math.PI / 9.0;
			cracks[k] = new double[] {a, 4.0 + 7.0 * mh(k, seed, 62), 8.0 + 60.0 * mh(k, seed, 63), 10.0 + 30.0 * mh(k, seed, 64)};
		}
		double[] sr = new double[64];
		for (int j = 1; j < 17; j++) {
			for (int i = 1; i < 17; i++) {
				int x = x0 + i - 1, z = z0 + j - 1;
				double fx = (double) x + 0.5, fz = (double) z + 0.5;
				double dx = fx - point[0], dz = fz - point[2];
				double r = Math.hypot(dx, dz);
				int dd = dep[j][i];
				double heat = PkStone.heat(fx, fz, r, seed);
				if (dd > 0 || land) {
					int y0 = dd > 0 ? by - dd + 1 : by + 1;
					b.run(x, z, y0, top, "minecraft:air");
				}
				int dmax = Math.max(Math.max(dep[j - 1][i], dep[j + 1][i]), Math.max(dep[j][i - 1], dep[j][i + 1]));
				if (dd == 0) {
					for (int y = Math.max(by - dmax + 1, floorY); y <= by; y++) {
						String blk = PkStone.stone(fx, (double) y, fz, (double) (by - y), heat, seed);
						b.put(x, z, y, y, blk, y > by - 6 ? SCULK : null, false);
					}
					continue;
				}
				int fy = by - dd;
				b.run(x, z, fy, fy, PkStone.floorTop(fx, fz, dx, dz, (double) dd, r, low[j][i], seed));
				for (int y = Math.max(Math.min(fy - 2, by - dmax + 1), floorY); y < fy; y++) {
					b.run(x, z, y, y, PkStone.stone(fx, (double) y, fz, (double) (by - y), heat, seed));
				}
				double n = vnoise(fx, fz, 3.5, seed ^ 0x421);
				int scarp = Math.min(Math.min(dep[j - 1][i], dep[j + 1][i]), Math.min(dep[j][i - 1], dep[j][i + 1]));
				int heap = n > 0.8 ? 1 + (int) ((n - 0.8) * 12.0) : dd - scarp >= 4 && n > 0.35 ? 1 + (n > 0.6 ? 1 : 0) : 0;
				for (int k = 1; k <= Math.min(heap, 3); k++) {
					String blk = BOULDER[Math.min((int) (vnoise(fx, fz, 9.0, seed ^ 0x422) * 5.0 + (double) k * 0.3), 4)];
					b.run(x, z, fy + k, fy + k, blk);
				}
				if (r >= SHAFT_MAX + 2.0) {
					continue;
				}
				double ca = dx / Math.max(r, 1e-6), sa = dz / Math.max(r, 1e-6);
				double a = StrictMath.atan2(dz, dx);
				java.util.Arrays.fill(sr, 0.0);
				int span = fy - floorY;
				int cnt = Math.min(64, span / 4 + 2);
				for (int k = 0; k < cnt; k++) {
					sr[k] = PkStone.shaftR(ca, sa, (double) (k * 4), seed);
				}
				boolean crack = false;
				for (double[] c : cracks) {
					double da = a - c[0];
					da -= 2.0 * Math.PI * RustMath.round(da / (2.0 * Math.PI));
					if (Math.abs(da) * r < 0.9 + c[1] * 0.08 && r < SHAFT * 1.2 + c[3] * 0.4 && r > SHAFT * 0.7 && (double) fy - c[2] > (double) floorY) {
						crack = true;
						break;
					}
				}
				for (int y = floorY; y <= fy; y++) {
					double rr = rad(sr, fy, x, z, y, seed);
					double deep = (double) (by - y);
					if (r < rr || (crack && r < rr + 8.0 && ((double) (fy - y) % 37.0) > 9.0)) {
						b.run(x, z, y, y, "minecraft:air");
					} else if (r < rr + 2.5) {
						boolean openAbove = r < rad(sr, fy, x, z, y + 1, seed);
						String blk;
						if (openAbove && vnoise(fx, fz + (double) y, 3.0, seed ^ 0x441) > 0.55) {
							blk = heat > 0.7 && mh(x ^ y, seed, 66) > 0.8 ? "minecraft:magma_block" : "minecraft:cobbled_deepslate";
						} else {
							blk = PkStone.stone(fx, (double) y, fz, deep, heat, seed);
						}
						b.run(x, z, y, y, blk);
					} else if (crack && r < rr + 9.0 && ((double) (fy - y) % 37.0) > 9.0) {
						b.run(x, z, y, y, "minecraft:magma_block");
					}
				}
				if (r < rad(sr, fy, x, z, floorY, seed)) {
					double n2 = vnoise(fx, fz, 7.0, seed ^ 0x451);
					double pool = vnoise(fx, fz, 13.0, seed ^ 0x452);
					String under = pool > 0.62 ? "minecraft:magma_block" : pool < 0.3 ? "minecraft:obsidian" : "minecraft:air";
					b.put(x, z, floorY - 1, floorY - 1, under, SCULK, false);
					if (pool < 0.22) {
						b.run(x, z, floorY, floorY, n2 > 0.8 ? "minecraft:crying_obsidian" : "minecraft:obsidian");
					} else if (n2 > 0.5) {
						int h = (int) ((n2 - 0.5) * 9.0);
						for (int k = 0; k <= Math.min(h, 4); k++) {
							double m = mh((x * 7 ^ z * 13) + k, seed, 67);
							b.run(x, z, floorY + k, floorY + k, RUBBLE[((int) (m * 5.0)) % 5]);
						}
					}
				}
			}
		}
		p.act(t, new Plan.Edit(b));
	}

	/** The shaft's radius at height y of column (x, z), from the radii worked out every four blocks down (`rad` in the Rust). */
	private static double rad(double[] sr, int fy, int x, int z, int y, int seed) {
		double d = Math.max((double) (fy - y), 0.0);
		int k = Math.min((int) (d / 4.0), 62);
		double f = Math.min(Math.max(d / 4.0 - (double) k, 0.0), 1.0);
		double jag = 1.6 * (mh((x * 31 ^ z * 17) ^ ((y >> 1) * 7919), seed, 65) - 0.5);
		return sr[k] + (sr[k + 1] - sr[k]) * f + jag;
	}

	/** How far out the land over chunk column (x0, z0) is blown flat (clear wanders it a little further column by column). */
	static double blastR(int x0, int z0, int seed) {
		return BLAST * (0.94 + 0.12 * vnoise((double) x0, (double) z0, 60.0, seed ^ 0x81));
	}

	/** Whether chunk column (x0, z0) is one of those the land is blown flat over (cells to BLAST + 4). */
	static boolean flatIn(double[] point, int x0, int z0) {
		double nx = Math.min(Math.max(point[0] - x0, 0.0), 16.0) + x0 - point[0];
		double nz = Math.min(Math.max(point[2] - z0, 0.0), 16.0) + z0 - point[2];
		return Math.hypot(nx, nz) <= BLAST + 4.0;
	}

	/** The trees cut off at the edge of the land blown flat, their leaves left hanging over the land beyond it, cleared in chunk column (x0, z0) at `t`. */
	static void tidyEdge(Plan p, double[] point, int x0, int z0, float t, int seed) {
		double bb = (double) Tidy.BORDER + 1.0;
		double ex0 = (double) x0 - bb, ez0 = (double) z0 - bb, ex1 = (double) (x0 + 16) + bb, ez1 = (double) (z0 + 16) + bb;
		double nx = Math.min(Math.max(point[0] - ex0, 0.0), ex1 - ex0) + ex0 - point[0];
		double nz = Math.min(Math.max(point[2] - ez0, 0.0), ez1 - ez0) + ez0 - point[2];
		double rmin = Math.hypot(nx, nz);
		double rmax = 0.0;
		for (double[] c : new double[][] {{ex0, ez0}, {ex1, ez0}, {ex0, ez1}, {ex1, ez1}}) {
			rmax = Math.max(rmax, Math.hypot(c[0] - point[0], c[1] - point[2]));
		}
		if (rmax < BLAST * 0.94 - 3.0 || rmin > BLAST * 1.06 + 3.0) {
			return;
		}
		// (each chunk column's blast radius, worked out once)
		java.util.Map<Long, Double> blasts = new java.util.HashMap<>();
		Blocks b = Tidy.tidy(x0, z0, x0 + 15, z0 + 15, 16, -1, (x, z) -> {
			double dx = (double) x + 0.5 - point[0], dz = (double) z + 0.5 - point[2];
			double r = Math.hypot(dx, dz);
			int cx = x & ~15, cz = z & ~15;
			double blast = blasts.computeIfAbsent(RustMath.key(cx, cz), k -> blastR(cx, cz, seed));
			boolean cleared = flatIn(point, cx, cz) && (r < blast - 3.0 || (r < blast + 3.0 && r < blast + 6.0 * (vnoise(dx, dz, 9.0, seed ^ 0x81) - 0.5)));
			return cleared ? Tidy.Col.CLEARED : Tidy.Col.KEPT;
		});
		if (!b.isEmpty()) {
			p.act(t, new Plan.Edit(b));
		}
	}

	/** The land over chunk column (x0, z0), `r0` to `r1` out from `point` (`r1` wandering a little column by column), cleared from y0 up to y1, at `t`. */
	static void clear(Plan p, double[] point, int x0, int z0, double r0, double r1, int y0, int y1, int sky, float t, int seed) {
		if (y1 < y0) {
			return;
		}
		Blocks b = new Blocks();
		for (int z = z0; z < z0 + 16; z++) {
			for (int x = x0; x < x0 + 16; x++) {
				double dx = (double) x + 0.5 - point[0], dz = (double) z + 0.5 - point[2];
				double r = Math.hypot(dx, dz);
				double edge = r1 + 6.0 * (vnoise(dx, dz, 9.0, seed ^ 0x81) - 0.5);
				if (r >= r0 && r < edge) {
					b.run(x, z, y0, y1, "minecraft:air");
					if (y1 < y0 + SKY) {
						for (String only : new String[] {"#minecraft:replaceable_by_mushrooms", "#minecraft:logs"}) {
							b.put(x, z, y0 - 14, y0 - 1, "minecraft:air", only, false);
							b.put(x, z, y1 + 1, Math.min(y1 + 14, sky), "minecraft:air", only, false);
						}
					}
				}
			}
		}
		if (!b.isEmpty()) {
			p.act(t, new Plan.Edit(b));
		}
	}

	private static List<double[]> sub(List<double[]> l, int from, int n) {
		return new ArrayList<>(l.subList(from, Math.min(from + n, l.size())));
	}

	/**
	 * The crater, the land blown flat round it, the rim thrown up round it and the land charred and strewn with rubble far
	 * out past it: worked out a few chunk columns a stage, nearest first, each stage just before it falls due.
	 */
	static void crater(Plan p, double[] point, int floorY, int sky, int seed) {
		int by = p.by;
		List<double[]> cells = cells(point, LAND);
		List<double[]> core = new ArrayList<>(), rest = new ArrayList<>();
		for (double[] c : cells) {
			(c[2] <= CORE ? core : rest).add(c);
		}
		for (int k = 0; k < core.size(); k++) {
			List<double[]> group = sub(core, k, 1);
			float t0 = digT(group.get(0)[2]);
			p.later(t0 - 0.3f, q -> {
				for (double[] c : group) {
					int cx = (int) c[0], cz = (int) c[1];
					float t = digT(c[2]);
					clear(q, point, cx, cz, 0.0, CORE + 8.0, by + ABOVE + 1, sky, sky, t, seed);
					digCell(q, point, cx, cz, t, true, floorY, sky, seed);
					double pitch = q.rng.uniform(0.5, 0.8);
					q.groundSound(t, "block.deepslate.break", 10.0f, pitch);
				}
			});
		}
		for (int k = 0; k < rest.size(); k += 16) {
			List<double[]> group = sub(rest, k, 16);
			float t0 = queueT(landT(group.get(0)[2]));
			p.later(t0 - 0.3f, q -> {
				for (double[] c : group) {
					clear(q, point, (int) c[0], (int) c[1], 0.0, EDGE, by + 1, Math.min(by + SKY, sky), sky, queueT(landT(c[2])), seed);
				}
			});
		}
		for (int k = 0; k < rest.size(); k += 2) {
			List<double[]> group = new ArrayList<>();
			for (double[] c : sub(rest, k, 2)) {
				if (c[2] <= EDGE + 12.0) {
					group.add(c);
				}
			}
			if (group.isEmpty()) {
				continue;
			}
			float t0 = queueT(digT(group.get(0)[2]));
			p.later(t0 - 0.3f, q -> {
				int n = 0;
				for (double[] c : group) {
					digCell(q, point, (int) c[0], (int) c[1], queueT(digT(c[2])), false, floorY, sky, seed);
					if (n % 3 == 0 && digT(c[2]) < LATE) {
						double pitch = q.rng.uniform(0.5, 0.8);
						q.groundSound(digT(c[2]), "block.stone.break", 10.0f, pitch);
					}
					n++;
				}
			});
		}
		// the land out to the edge of the blast, while the crater's walls are dug (and what hangs over the land round its
		// edge, the chunk columns round it too)
		List<double[]> flat = new ArrayList<>();
		for (double[] c : cells(point, BLAST + 4.0 + 23.0 + (double) Tidy.BORDER)) {
			if (c[2] > LAND - 12.0) {
				flat.add(c);
			}
		}
		for (int k = 0; k < flat.size(); k += 12) {
			List<double[]> group = sub(flat, k, 12);
			float t0 = queueT(flatT(group.get(0)[2]));
			p.later(t0 - 0.3f, q -> {
				for (double[] c : group) {
					int cx = (int) c[0], cz = (int) c[1];
					if (flatIn(point, cx, cz)) {
						double blast = blastR(cx, cz, seed);
						clear(q, point, cx, cz, LAND, blast, by + 1, Math.min(by + ABOVE, sky), sky, queueT(flatT(c[2])), seed);
					}
					tidyEdge(q, point, cx, cz, queueT(flatT(c[2])) + 0.05f, seed);
				}
			});
		}
		// the rim, the charred land, the rubble
		float tRim = queueT(landT(BLAST) + 0.5f);
		for (int part = 0; part < PARTS; part++) {
			int pt = part;
			p.later(tRim - 0.3f + (float) part * 0.0075f, q -> PkRim.rim(q, point, seed, pt, tRim + (float) pt * 0.0075f));
		}
		float tChar = queueT(landT(BLAST) + 1.5f);
		for (int part = 0; part < PARTS; part++) {
			int pt = part;
			p.later(tChar - 0.3f + (float) part * 0.0075f, q -> PkRim.charLand(q, point, seed, pt, tChar + (float) pt * 0.0075f));
		}
	}
}
