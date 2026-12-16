package dev.orbital.convergence;

import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.round;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.land.Land;
import dev.orbital.land.Wave;
import dev.orbital.land.Due;

/**
 * The land's own changes before the blast, column by column (convergence.rs's `cv_pre_part`, `cv_islands_part`, `cv_crack_step`): the
 * cracks opened into fissures, the veins of netherrack, the basalt shouldering up, the land taking sides, and the islands grown in the sky.
 */
final class CvPre {
	private CvPre() {}

	/** The pre-blast edits go in on steps this long (each chunk resent at most so often while the land creeps). */
	static final float PRE_STEP = CvBlast.PRE_STEP;
	static final int RISE_STEPS = CvBlast.RISE_STEPS;

	static float preT(float t) {
		return (float) Math.ceil(t / PRE_STEP) * PRE_STEP;
	}

	/**
	 * What happens to the land of sector `sec` before the blast: the cracks glowing then opening, the veins of netherrack, the basalt
	 * shouldering up, then the land taking sides (Nether, Aether, the seam between). Each column's tallest new block kept in the land
	 * (`top`), so the blast clears it.
	 */
	static void prePart(Plan q, CvLand land, CvLandShape s, List<CvGeo.Pillar> pillars, Wave.Sector sec) {
		int bx = q.bx, bz = q.bz;
		int seed = s.seed;
		Wave.Cells cs = sec.cells(s.cx, s.cz);
		int[] xz = cs.xz();
		Due due = new Due();
		for (int i = 0; i < cs.count(); i++) {
			int x = xz[2 * i], z = xz[2 * i + 1];
			Land.Column c = land.at(bx, bz, x, z);
			if (c == null || c.fluid) {
				continue;
			}
			int ctop = c.top;
			double dx = (double) x + 0.5 - s.cx, dz = (double) z + 0.5 - s.cz;
			double r = Math.hypot(dx, dz);
			double n = vnoise((double) x, (double) z, 7.0, seed ^ 0xc8);
			// (how far from the nearest crack: read only by the cracks and the veins, so worked out only within their reach)
			double dc = r < Math.max(CvGeo.CRACK_R, CvGeo.VEIN_R) ? CvGeo.crack(seed, dx, dz) : Double.MAX_VALUE;
			int top = ctop;
			// the cracks: drawn by the pass over the omen (no block changes before the break); opened into fissures from the break, out
			// from the middle as the fire stands in them, magma at their foot
			if (dc < 0.75 && r < CvGeo.CRACK_R) {
				// (not by lava: it would pour into the fissure)
				if (!CvLandShape.lavaNear(land, bx, bz, x, z)) {
					float t1 = CvGeo.BREAK + 0.3f + 4.0f * (float) (r / CvGeo.CRACK_R);
					int deep = 2 + (int) (4.0 * (1.0 - r / CvGeo.CRACK_R));
					Blocks b = due.get(preT(t1));
					b.run(x, z, c.g - deep - 1, c.g - deep - 1, "minecraft:magma_block");
					b.run(x, z, c.g - deep, Math.max(ctop, c.g), "minecraft:air");
				}
				continue;
			}
			// the veins: netherrack creeping out round the cracks, magma along their middles
			double w = 0.8 + 3.2 * n;
			if (r < CvGeo.VEIN_R && dc < w) {
				float t = CvGeo.BREAK + 0.8f + 7.0f * (float) (r / CvGeo.VEIN_R) + 0.35f * (float) dc;
				due.get(preT(t)).run(x, z, c.g, c.g, dc < 1.4 ? "minecraft:magma_block" : "minecraft:netherrack");
			}
			// the basalt: shouldering up in steps (no cluster reaches past PILLAR_R1 and its widest radius)
			if (r < CvGeo.PILLAR_R1 + 4.0) {
				for (CvGeo.Pillar p : pillars) {
					double d = Math.hypot(dx - p.px(), dz - p.pz());
					if (d < p.pr()) {
						double jag = mh(x * 92_821 ^ z * 68_917, seed, 0xd6);
						int h = (int) Math.max(round((double) p.ph() * (1.0 - 0.45 * d / p.pr()) * (0.8 + 0.4 * jag)), 2.0);
						// (rising out of the ground over RISE_STEPS steps, a block or two each)
						int last = 0;
						for (int k = 1; k <= RISE_STEPS; k++) {
							int y = h * k / RISE_STEPS;
							if (y > last) {
								due.get(preT(p.pt() + PRE_STEP * (float) (k - 1))).run(x, z, c.g + 1 + last, c.g + y, "minecraft:basalt");
								last = y;
							}
						}
						top = Math.max(top, c.g + h);
						break;
					}
				}
			}
			// the land taking sides, out from the middle
			if (r < CvGeo.SIDE_R) {
				float t = CvGeo.MEET + 0.3f + 9.2f * (float) Math.min((r / CvGeo.SIDE_R) * (0.85 + 0.3 * n), 1.0);
				double[] sd = CvLandShape.side(s.seam, dx, dz);
				String blk, grow;
				if (sd[1] < CvLandShape.SEAM_W) {
					blk = CvLandShape.seamBlock(x, z, seed);
					grow = null;
				} else {
					String[] bg = sd[0] == 0.0 ? CvLandShape.netherTop(x, z, seed) : CvLandShape.paleTop(x, z, seed);
					blk = bg[0];
					grow = bg[1];
				}
				Blocks b = due.get(preT(t));
				b.run(x, z, c.g, c.g, blk);
				if (grow != null && c.trunk == 0 && ctop <= c.g + 1 && top == ctop) {
					b.run(x, z, c.g + 1, c.g + 1, grow);
					top = Math.max(top, c.g + 1);
				}
			}
			if (top > ctop) {
				c.top = top;
			}
		}
		due.push(q);
	}

	/** Each island hangs at least this far over the highest ground under it. */
	static final int ISLAND_CLEAR = 24;

	/**
	 * The island `only` left hanging in the sky over the crater (`CvGeo.islands`), a small piece of the Aether: a top of pale grass (pale
	 * moss, a flower or two), pale stone under it (calcite, diorite) with glowing yellow (glowstone) and gold in it, tapering underneath to
	 * a pale yellow point (smooth sandstone); a tree on it (an oak) and a cloud or two beside it (white and pale blue glass). It grows out
	 * of the clash's light from its start: its top spreading from the middle out, then down a layer a step, then its tree up and its crown.
	 */
	static void islandsPart(Plan q, CvLand land, CvLandShape s, List<CvGeo.Island> islands, int gy, int only) {
		int bx = q.bx, bz = q.bz;
		Due due = new Due();
		for (int k = 0; k < islands.size(); k++) {
			if (k != only) {
				continue;
			}
			CvGeo.Island isl = islands.get(k);
			double rr = isl.r();
			int ks = k;
			int ix = (int) Math.floor(s.cx + isl.dx()), iz = (int) Math.floor(s.cz + isl.dz());
			int n = (int) Math.ceil(rr) + 1;
			// (its columns: how far each reaches down, from the top's height)
			List<double[]> cols = new ArrayList<>();
			int under = gy;
			for (int oz = -n; oz <= n; oz++) {
				for (int ox = -n; ox <= n; ox++) {
					int x = ix + ox, z = iz + oz;
					double wob = 1.0 + 0.36 * (vnoise((double) x, (double) z, 3.0, s.seed ^ (0xf0 + ks)) - 0.5);
					double d = Math.hypot((double) ox, (double) oz) / (rr * wob);
					if (d >= 1.0) {
						continue;
					}
					double rough = vnoise((double) x, (double) z, 2.0, s.seed ^ (0xf8 + ks));
					int depth = (int) Math.max(round((rr * 1.25) * Math.pow(1.0 - d * d, 0.9) * (0.75 + 0.5 * rough)), 1.0);
					Land.Column c = land.at(bx, bz, x, z);
					if (c != null) {
						under = Math.max(under, c.top);
					}
					cols.add(new double[] {x, z, d, depth});
				}
			}
			int deepest = 1;
			for (double[] c : cols) {
				deepest = Math.max(deepest, (int) c[3]);
			}
			int y0 = Math.min(Math.max(gy + (int) round(isl.h()), under + ISLAND_CLEAR + deepest), 300);
			float t0 = isl.t0();
			// the top, spreading from its middle out (GROW_STEP a ring of a third of its radius)
			for (double[] c : cols) {
				int x = (int) c[0], z = (int) c[1];
				double d = c[2];
				double f = mh(x * 73_856_093 ^ z * 19_349_663, s.seed, 0xf1);
				float t = t0 + CvGeo.GROW_STEP * (float) (int) Math.floor(d * 3.0);
				Blocks b = due.get(t);
				b.run(x, z, y0, y0, "minecraft:pale_moss_block");
				// (flowers on it, never where the tree stands)
				if (d > 0.3 && d < 0.85) {
					if (f < 0.05) {
						b.run(x, z, y0 + 1, y0 + 1, "minecraft:lily_of_the_valley");
					} else if (f < 0.07) {
						b.run(x, z, y0 + 1, y0 + 1, "minecraft:allium");
					} else if (f < 0.14) {
						b.run(x, z, y0 + 1, y0 + 1, "minecraft:pale_moss_carpet");
					}
				}
			}
			// the body, down a layer a step once the top is whole: pale stone, its last block or two pale yellow
			float body = t0 + CvGeo.GROW_STEP * 3.0f;
			for (double[] c : cols) {
				int x = (int) c[0], z = (int) c[1], depth = (int) c[3];
				for (int l = 1; l <= depth; l++) {
					int y = y0 - l;
					double f = mh(x * 19_349_663 ^ y * 83_492_791 ^ z * 73_856_093, s.seed, 0xf2);
					double m = vnoise((double) x + (double) y * 0.4, (double) z, 3.0, s.seed ^ 0xf3);
					String blk;
					if (l >= depth - 1 && depth > 2) {
						blk = "minecraft:smooth_sandstone";
					} else if (f < 0.05) {
						blk = "minecraft:glowstone";
					} else if (f < 0.08) {
						blk = "minecraft:raw_gold_block";
					} else if (m > 0.6) {
						blk = "minecraft:andesite";
					} else if (m < 0.3) {
						blk = "minecraft:calcite";
					} else {
						blk = "minecraft:diorite";
					}
					due.get(body + CvGeo.GROW_STEP * (float) (l - 1)).run(x, z, y, y, blk);
				}
			}
			// its tree (an oak on the middle), up a block a step once the body is down, then its crown
			float tt = body + CvGeo.GROW_STEP * (float) deepest;
			int trunk = 5 + (int) (mh(ks, s.seed, 0xf4) * 3.0) + (rr > 11.0 ? 1 : 0);
			int crown = rr > 11.0 ? 3 : 2;
			for (int l = 1; l <= trunk; l++) {
				due.get(tt + CvGeo.GROW_STEP * 0.5f * (float) (l - 1)).run(ix, iz, y0 + l, y0 + l, "minecraft:oak_log");
			}
			float tc = tt + CvGeo.GROW_STEP * 0.5f * (float) trunk;
			for (int oy = -1; oy <= 2; oy++) {
				int w = oy >= 2 ? crown - 1 : crown;
				for (int oz = -w; oz <= w; oz++) {
					for (int ox = -w; ox <= w; ox++) {
						if ((ox == 0 && oz == 0 && oy < 1) || (Math.abs(ox) == w && Math.abs(oz) == w
								&& (oy == 2 || mh(ox * 7 + oz * 13 + oy * 29, s.seed ^ ks, 0xf5) < 0.5))) {
							continue;
						}
						due.get(tc + CvGeo.GROW_STEP * (float) (oy + 1)).run(ix + ox, iz + oz, y0 + trunk + oy, y0 + trunk + oy,
								"minecraft:oak_leaves[persistent=true]");
					}
				}
			}
			// a cloud or two drifting by it, flat, a little under its top, filling in over two steps
			int nc = 1 + (int) (mh(ks, s.seed, 0xf6) * 2.0);
			for (int c = 0; c < nc; c++) {
				double a = CvGeo.TAU * mh(ks * 3 + c, s.seed, 0xf7);
				double dist = rr + 4.0 + 4.0 * mh(ks * 3 + c, s.seed, 0xf8);
				int ccx = ix + (int) round(Math.cos(a) * dist), ccz = iz + (int) round(Math.sin(a) * dist);
				int cy = y0 - 2 - (int) (mh(ks * 3 + c, s.seed, 0xf9) * 4.0);
				String blk = c == 1 ? "minecraft:light_blue_stained_glass" : "minecraft:white_stained_glass";
				int lx = 3 + (c % 2), lz = 2;
				for (int oz = -lz; oz <= lz; oz++) {
					for (int ox = -lx; ox <= lx; ox++) {
						double e1 = (double) ox / (double) lx + 0.1, e2 = (double) oz / (double) lz + 0.1;
						double e = e1 * e1 + e2 * e2;
						if (e > 1.15) {
							continue;
						}
						float t = tt + CvGeo.GROW_STEP * (e < 0.5 ? 0.0f : 1.0f);
						due.get(t).run(ccx + ox, ccz + oz, cy, cy + (e < 0.3 ? 1 : 0), blk);
					}
				}
			}
		}
		due.push(q);
	}
}
