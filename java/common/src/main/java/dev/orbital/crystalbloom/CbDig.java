package dev.orbital.crystalbloom;

import static dev.orbital.crystalbloom.CbGeo.ABOVE;
import static dev.orbital.crystalbloom.CbGeo.BLAST;
import static dev.orbital.crystalbloom.CbGeo.BOWL;
import static dev.orbital.crystalbloom.CbGeo.CORE;
import static dev.orbital.crystalbloom.CbGeo.CROWN;
import static dev.orbital.crystalbloom.CbGeo.FROST;
import static dev.orbital.crystalbloom.CbGeo.RIM_D;
import static dev.orbital.crystalbloom.CbGeo.STREW;
import static dev.orbital.crystalbloom.CbGeo.crackA;
import static dev.orbital.crystalbloom.CbGeo.crackT;
import static dev.orbital.crystalbloom.CbGeo.depth;
import static dev.orbital.crystalbloom.CbGeo.wellR;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.smooth;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import java.util.List;
import dev.orbital.util.RustMath;
import dev.orbital.Tidy;

/**
 * The Crystal Bloom's land, a stage at a time (crystal.rs's `cb_punch`, `cb_dig_cell`, `cb_fissure`, `cb_strew`): the holes the
 * spires break the ground with, the geode crater and the land cleared round it with the stumps built in it, the fissures, the
 * frost and the shards.
 */
final class CbDig {
	private CbDig() {}

	/** How far round a spire its hole reaches past which it is made in two halves. */
	private static final int PUNCH_HALF = 22;

	private static void edit(Plan p, float t, Blocks b) {
		p.act(t, new Plan.Edit(b));
	}

	/** Spire `pl` breaking the ground as it sets off: a hole round it, the earth heaped round the hole, and its sound. */
	static void punch(Plan p, double[] point, double[] pl, double[] f, int seed) {
		double cx = point[0] + pl[0], cz = point[2] + pl[1];
		double rh = f[0] * 1.15 + 1.0;
		int deep = (int) RustMath.round(2.0 + f[0] * 0.25);
		int ext = (int) Math.ceil(rh + 4.0);
		int zc = (int) Math.floor(cz);
		// (a big spire's in two halves, a stage each, the second the tick after: more would be more than a stage should do)
		if (ext > PUNCH_HALF) {
			punchRows(p, cx, cz, rh, deep, ext, seed, (float) pl[2], zc - ext, zc);
			p.later((float) pl[2] - 0.25f, q -> punchRows(q, cx, cz, rh, deep, ext, seed, (float) pl[2], zc + 1, zc + ext));
		} else {
			punchRows(p, cx, cz, rh, deep, ext, seed, (float) pl[2], zc - ext, zc + ext);
		}
	}

	/** Rows za..=zb of spire hole round (cx, cz), at `t0`, and the plants and trees left over them cleared the tick after. */
	private static void punchRows(Plan p, double cx, double cz, double rh, int deep, int ext, int seed, float t0, int za, int zb) {
		Blocks b = new Blocks();
		int xc = (int) Math.floor(cx);
		for (int z = za; z <= zb; z++) {
			for (int x = xc - ext; x <= xc + ext; x++) {
				double d = Math.hypot(x + 0.5 - cx, z + 0.5 - cz);
				double n = vnoise(x, z, 3.0, seed ^ 0x511);
				if (d < rh) {
					b.put(x, z, -deep, -1, "minecraft:air", null, true);
				} else if (d < rh + 1.5 + 2.0 * n) {
					String blk = n > 0.7 ? "minecraft:cobblestone" : n > 0.4 ? "minecraft:coarse_dirt" : "minecraft:rooted_dirt";
					int h = d < rh + 1.0 ? 1 : 0;
					b.put(x, z, 0, h, blk, null, true);
				}
			}
		}
		edit(p, t0, b);
		p.later(t0 - 0.2f, q -> punchTidy(q, cx, cz, rh, ext, deep, seed, t0, za, zb));
	}

	/** What `punchRows` leaves to tidy round a spire's hole in rows ra..=rb (and the border past them), at `t0`. */
	private static void punchTidy(Plan p, double cx, double cz, double rh, int ext, int deep, int seed, float t0, int ra, int rb) {
		int xc = (int) Math.floor(cx), zc = (int) Math.floor(cz);
		int g = ext + Tidy.BORDER;
		int za = ra <= zc - ext ? zc - g : ra, zb = rb >= zc + ext ? zc + g : rb;
		Blocks t = Tidy.tidy(xc - g, za, xc + g, zb, deep + 12, deep + 2, (x, z) -> {
			double d = Math.hypot(x + 0.5 - cx, z + 0.5 - cz);
			return d < rh + 1.5 || (d < rh + 3.5 && d < rh + 1.5 + 2.0 * vnoise(x, z, 3.0, seed ^ 0x511)) ? Tidy.Col.DUG : Tidy.Col.KEPT;
		});
		edit(p, t0 + 0.05f, t);
	}

	/**
	 * Dig the crater under chunk column (x0, z0) at `t`, straight into the chunks, and clear the land over it: the bowl dug to its
	 * floor and lined as a geode is (amethyst over calcite over smooth basalt; here and there quartz instead, or rose glass),
	 * seams of light through its floor near the middle, crystals jutting up off it; the faces of the ground round it lined; the
	 * well down the middle to the bedrock, its walls in the same shells, a glowing pool at its foot; and the stumps of the spires
	 * standing in it built where they stood.
	 */
	static void digCell(Plan p, double[] point, int x0, int z0, float t, int floorY, int sky, float seed, List<CbSolid> stumps, CbGround ground) {
		ground.refresh();
		int by = p.by;
		int s = RustMath.u32(seed);
		Blocks b = new Blocks();
		// (what stands high over the middle, cleared on a tick of its own a little later: it is a lot of blocks)
		Blocks high = new Blocks();
		// (what is built on the ground as it is once dug, the tick after: the shallow floor near its edge where the land lies lower
		// than the target, and the stumps)
		Blocks post = new Blocks();
		// (which of its columns are cleared through, and which a stump stands on outside that)
		boolean[][] cleared = new boolean[16][16];
		boolean[][] stood = new boolean[16][16];
		int[][] dep = new int[18][18];
		for (int j = 0; j < 18; j++) {
			for (int i = 0; i < 18; i++) {
				double dx = (double) (x0 + i - 1) + 0.5 - point[0], dz = (double) (z0 + j - 1) + 0.5 - point[2];
				dep[j][i] = depth(dx, dz, s, by - floorY);
			}
		}
		for (int j = 1; j < 17; j++) {
			for (int i = 1; i < 17; i++) {
				int x = x0 + i - 1, z = z0 + j - 1;
				double fx = x + 0.5, fz = z + 0.5;
				double dx = fx - point[0], dz = fz - point[2];
				double r = Math.hypot(dx, dz);
				double blast = BLAST * (0.93 + 0.14 * vnoise(dx, dz, 50.0, s ^ 0x505));
				double core = CORE * (0.9 + 0.2 * vnoise(dx, dz, 20.0, s ^ 0x506));
				int dd = dep[j][i];
				int top = Math.min(by + ABOVE, sky);
				cleared[j - 1][i - 1] = r < blast || dd > 0;
				if (r < blast || dd > 0) {
					int y0 = dd > 0 ? by - dd + 1 : by + 1;
					b.run(x, z, y0, top, "minecraft:air");
				}
				if (r < core) {
					high.run(x, z, top + 1, sky, "minecraft:air");
				} else if (r < blast || dd > 0) {
					// (the trees cut through, gone whole: their crowns left over what was cleared, and where the land lies lower than
					// the target, what of them stood under it)
					int lo = dd > 0 ? top + 1 : by - CROWN + 1;
					for (String only : new String[] {Tidy.LOOSE, Tidy.LOGS}) {
						if (dd == 0) {
							b.put(x, z, lo, by, "minecraft:air", only, false);
						}
						b.put(x, z, top + 1, Math.min(top + CROWN, sky), "minecraft:air", only, false);
					}
				}
				int dmax = Math.max(Math.max(dep[j - 1][i], dep[j + 1][i]), Math.max(dep[j][i - 1], dep[j][i + 1]));
				double zone = vnoise(fx, fz, 40.0, s ^ 0x507);
				String inner = zone > 0.72 ? "minecraft:smooth_quartz" : zone < 0.2 ? "minecraft:pink_stained_glass" : "minecraft:amethyst_block";
				if (dd == 0) {
					// (the face of the ground round it, lined (only where it is ground))
					for (int y = Math.max(by - dmax + 1, floorY); y <= by; y++) {
						b.put(x, z, y, y, inner, "#minecraft:sculk_replaceable", false);
					}
					continue;
				}
				int fy = by - dd;
				if (dd >= by - floorY) {
					// (the well: open to its foot, a glowing pool there)
					b.run(x, z, floorY + 1, Math.max(fy, floorY + 1), "minecraft:air");
					double n = vnoise(fx, fz, 4.0, s ^ 0x508);
					b.put(x, z, floorY - 1, floorY - 1, "minecraft:amethyst_block", "#minecraft:sculk_replaceable", false);
					b.run(x, z, floorY, floorY, n > 0.45 ? "minecraft:pearlescent_froglight" : n > 0.25 ? "minecraft:sea_lantern" : "minecraft:amethyst_block");
					continue;
				}
				// the floor: its inner shell, calcite, then smooth basalt; seams of light through it near the middle. Near its edge
				// (RIM_D deep or less) only into the ground (the land may lie lower than the target there: no wall of it left standing
				// over the land), and the ground there lined again once it is dug, as it lies
				boolean seam = Math.abs(vnoise(fx, fz, 11.0, s ^ 0x509) - 0.5) < 0.04 && r < 80.0;
				double gl = mh((x * 97) ^ (z * 61), s, 0x50f);
				String lamp = gl > 0.993 ? "minecraft:verdant_froglight" : gl > 0.986 ? "minecraft:ochre_froglight" : null;
				String topBlk = seam ? "minecraft:pearlescent_froglight" : lamp != null ? lamp : inner;
				boolean rim = dd < RIM_D;
				String only = rim ? "#minecraft:sculk_replaceable" : null;
				b.put(x, z, Math.max(fy - 5, floorY), fy - 3, "minecraft:smooth_basalt", only, false);
				b.put(x, z, Math.max(fy - 2, floorY), fy - 1, "minecraft:calcite", only, false);
				b.put(x, z, Math.max(fy, floorY), fy, topBlk, only, false);
				// the faces down to deeper ground beside it
				if (dmax > dd) {
					b.put(x, z, Math.max(by - dmax + 1, floorY), fy - 1, inner, only, false);
				}
				if (rim) {
					post.put(x, z, -3, -2, "minecraft:calcite", "#minecraft:substrate_overworld", true);
					post.put(x, z, -1, -1, topBlk, "#minecraft:substrate_overworld", true);
				}
				// the well's walls round it, in the same shells, out from it
				double ca = dx / Math.max(r, 1e-6);
				double sa = dz / Math.max(r, 1e-6);
				double wr = wellR(ca, sa, s);
				if (r < wr + 3.5) {
					String blk = r < wr + 1.2 ? inner : r < wr + 2.4 ? "minecraft:calcite" : "minecraft:smooth_basalt";
					b.run(x, z, floorY, fy - 1, blk);
				}
				// crystals jutting up off the floor
				double h = mh((x * 73) ^ (z * 179), s, 0x50a);
				if (h > 0.985 - 0.02 * (1.0 - r / BOWL)) {
					int tall = 1 + (int) ((h - 0.96) * 160.0) % 4;
					String blk = zone > 0.5 ? "minecraft:purple_stained_glass" : "minecraft:amethyst_block";
					if (rim) {
						// (on the ground as it lies)
						post.put(x, z, 0, tall - 1, blk, "minecraft:air", true);
						post.put(x, z, tall, tall, "minecraft:amethyst_cluster", "minecraft:air", true);
					} else {
						b.run(x, z, fy + 1, fy + tall, blk);
						b.run(x, z, fy + tall + 1, fy + tall + 1, "minecraft:amethyst_cluster");
					}
				}
			}
		}
		// the stumps standing here, built on the dug ground the tick after (any tree standing where one stands felled first, so it
		// stands on the ground and not on the trunk)
		CbRest.Land dug = new CbRest.Land(by, floorY, s, ground);
		for (CbSolid c0 : stumps) {
			double cx = c0.b[0], cz = c0.b[2];
			if (cx + c0.reach < x0 || cx - c0.reach > x0 + 16 || cz + c0.reach < z0 || cz - c0.reach > z0 + 16) {
				continue;
			}
			// (a crystal round a stump's foot rests where its own foot is on the ground as it lies, whole: put up or down to it, when
			// the world said where that is)
			CbSolid c = c0;
			if (c0.rests) {
				Integer g = dug.at(point, (int) Math.floor(c0.b[0]), (int) Math.floor(c0.b[2]), Float.MAX_VALUE);
				if (g != null) {
					c = c0.at((double) g);
				}
			}
			// (only over the columns it can reach)
			int xa = Math.max((int) Math.floor(cx - c.reach), x0), xb = Math.min((int) Math.ceil(cx + c.reach), x0 + 15);
			int za = Math.max((int) Math.floor(cz - c.reach), z0), zb = Math.min((int) Math.ceil(cz + c.reach), z0 + 15);
			for (int z = za; z <= zb; z++) {
				for (int x = xa; x <= xb; x++) {
					// (on the ground as it is once dug: the crater's floor, or the land round it, lower or higher than the target's; a
					// little of it under the ground)
					int d = dep[z - z0 + 1][x - x0 + 1];
					int n = post.runs.size();
					// (where the world said what the ground is: put where it stands in the world, so it is whole and as the pass drew
					// it, a little of it under the ground as it lies, down to it wherever it lies lower; where not, its columns counted
					// from the ground)
					int top = d >= by - floorY ? floorY + 1 : by - d + 1;
					Integer g = ground.at(x, z);
					Integer here = g == null ? null : cleared[z - z0][x - x0] ? Integer.valueOf(Math.min(g, top)) : g;
					if (here != null) {
						c.column(post, x, z, Math.max(here - 3, floorY + 1), sky, null);
					} else {
						c.column(post, x, z, Math.max(by - d - 3, floorY + 1), sky, by - d + 1);
					}
					if (post.runs.size() > n && !cleared[z - z0][x - x0]) {
						b.put(x, z, -12, -1, "minecraft:air", Tidy.LOGS, true);
						stood[z - z0][x - x0] = true;
					}
				}
			}
		}
		edit(p, t, b);
		if (!post.runs.isEmpty()) {
			edit(p, t + 0.05f, post);
		}
		// the trees cut off at the edge of the blast, their leaves left hanging over the land beyond it, and what stood over the
		// stumps, cleared the tick after (only where the blast's edge or a stump is near: inside it everything is cleared through, and
		// the land beyond it is left as it was)
		double bb = (double) Tidy.BORDER + 1.0;
		double ex0 = x0 - bb, ez0 = z0 - bb, ex1 = (double) (x0 + 16) + bb, ez1 = (double) (z0 + 16) + bb;
		double nx = RustMath.clamp(point[0] - ex0, 0.0, ex1 - ex0) + ex0 - point[0];
		double nz = RustMath.clamp(point[2] - ez0, 0.0, ez1 - ez0) + ez0 - point[2];
		double rmin = Math.hypot(nx, nz);
		double rmax = 0.0;
		for (double[] c : new double[][] {{ex0, ez0}, {ex1, ez0}, {ex0, ez1}, {ex1, ez1}}) {
			rmax = Math.max(rmax, Math.hypot(c[0] - point[0], c[1] - point[2]));
		}
		boolean stumpsHere = false;
		for (boolean[] row : stood) {
			for (boolean v : row) {
				stumpsHere |= v;
			}
		}
		if (stumpsHere || (rmax >= BLAST * 0.93 && rmin <= BLAST * 1.07)) {
			Blocks tb = Tidy.tidy(x0, z0, x0 + 15, z0 + 15, 16, -1, (x, z) -> {
				// (its own columns as they were dug; those round it as the blast's edge has them)
				int i = x - x0, j = z - z0;
				if (i >= 0 && i < 16 && j >= 0 && j < 16) {
					return stood[j][i] ? Tidy.Col.DUG : cleared[j][i] ? Tidy.Col.CLEARED : Tidy.Col.KEPT;
				}
				double dx = x + 0.5 - point[0], dz = z + 0.5 - point[2];
				double r = Math.hypot(dx, dz);
				boolean cl = r < BLAST * 0.93 || (r < BLAST * 1.07 && r < BLAST * (0.93 + 0.14 * vnoise(dx, dz, 50.0, s ^ 0x505)));
				return cl ? Tidy.Col.CLEARED : Tidy.Col.KEPT;
			});
			if (!tb.runs.isEmpty()) {
				edit(p, t + 0.1f, tb);
			}
		}
		if (!high.runs.isEmpty()) {
			int slot = Math.floorMod((x0 >> 4) ^ (z0 >> 4), 8);
			edit(p, t + 0.6f + slot * 0.05f, high);
		}
	}

	/**
	 * Fissure i from `r0` to `r1` out: cut a few blocks wide and deep along the line strike.wgsl draws it, as it opens, its floor
	 * crystal with glowing seams, its walls lined with calcite and amethyst.
	 */
	static void fissure(Plan p, double[] point, int i, float seed, double r0, double r1) {
		double len = CbGeo.crack(i, seed)[1];
		int s = RustMath.u32(seed);
		double r = r0;
		while (r < r1) {
			double a = crackA(i, r, seed);
			double share = RustMath.clamp(1.0 - (r - BOWL) / (len - BOWL), 0.0, 1.0);
			double hw = 1.0 + 2.2 * share;
			int dep = (int) RustMath.round(5.0 + 13.0 * share);
			double cx = point[0] + StrictMath.cos(a) * r, cz = point[2] + StrictMath.sin(a) * r;
			Blocks b = new Blocks();
			int e = (int) Math.ceil(hw) + 2;
			int xc = (int) Math.floor(cx), zc = (int) Math.floor(cz);
			// (the columns it cuts, for clearing what is left over them)
			int side = 2 * e + 1;
			boolean[] cut = new boolean[side * side];
			for (int z = zc - e; z <= zc + e; z++) {
				for (int x = xc - e; x <= xc + e; x++) {
					double dx = x + 0.5 - point[0], dz = z + 0.5 - point[2];
					double rr = Math.hypot(dx, dz);
					if (rr < BOWL * 0.85 || rr > len) {
						continue;
					}
					double aa = crackA(i, rr, seed);
					double lat = Math.abs(dx * StrictMath.sin(aa) - dz * StrictMath.cos(aa));
					double along = Math.abs(dx * StrictMath.cos(aa) + dz * StrictMath.sin(aa) - r);
					if (along > 2.0) {
						continue;
					}
					double n = vnoise(x, z, 5.0, s ^ 0x50b);
					if (lat < hw) {
						cut[(z - zc + e) * side + (x - xc + e)] = true;
						b.put(x, z, -dep - 1, -dep - 1, n > 0.72 ? "minecraft:pearlescent_froglight" : "minecraft:amethyst_block", null, true);
						b.put(x, z, -dep, -1, "minecraft:air", null, true);
					} else if (lat < hw + 1.5) {
						b.put(x, z, -dep, -1, n > 0.5 ? "minecraft:amethyst_block" : "minecraft:calcite", "#minecraft:sculk_replaceable", true);
					}
				}
			}
			edit(p, crackT(r), b);
			// the plants and the trees left over the cut, cleared the tick after
			int g = e + Tidy.BORDER;
			Blocks tb = Tidy.tidy(xc - g, zc - g, xc + g, zc + g, dep + 12, dep + 2, (x, z) -> {
				int ii = x - xc + e, jj = z - zc + e;
				boolean inside = ii >= 0 && ii < side && jj >= 0 && jj < side;
				return inside && cut[jj * side + ii] ? Tidy.Col.DUG : Tidy.Col.KEPT;
			});
			edit(p, crackT(r) + 0.05f, tb);
			r += 3.0;
		}
	}

	/**
	 * Part `part` of twelve of the land round it, in rings from the middle out: frosted over with calcite in drifts, amethyst
	 * glinting in them, out to FROST; small shards strewn over it, thinning out to STREW.
	 */
	static void strew(Plan p, double[] point, int seed, int part, float t) {
		double ra = BOWL * 0.9 + (STREW - BOWL * 0.9) * part / 12.0;
		double rb = BOWL * 0.9 + (STREW - BOWL * 0.9) * (part + 1) / 12.0;
		Blocks b = new Blocks();
		int ext = (int) Math.ceil(rb);
		int pz = (int) Math.floor(point[2]);
		for (int z = pz - ext; z <= pz + ext; z++) {
			// (only the ring: from its outer edge in to its inner one, either side)
			double dz = z + 0.5 - point[2];
			double wo = Math.sqrt(Math.max(rb * rb - dz * dz, 0.0));
			double wi = Math.sqrt(Math.max(ra * ra - dz * dz, 0.0));
			int xo0 = (int) Math.floor(point[0] - wo), xo1 = (int) Math.ceil(point[0] + wo);
			int xi0 = (int) Math.ceil(point[0] - wi), xi1 = (int) Math.floor(point[0] + wi) - 1;
			for (int x = xo0; x <= xo1; x++) {
				if (!(wi <= 0.0 || x < xi0 || x > xi1)) {
					continue;
				}
				double fx = x + 0.5, fz = z + 0.5;
				double r = Math.hypot(fx - point[0], fz - point[2]);
				if (r < ra || r >= rb) {
					continue;
				}
				double thin = 1.0 - smooth(BOWL, FROST, r);
				double n = vnoise(fx, fz, 16.0, seed ^ 0x50c);
				if (r < FROST && n > 0.6 - 0.25 * thin) {
					String blk = vnoise(fx, fz, 4.0, seed ^ 0x50d) > 0.82 ? "minecraft:amethyst_block" : "minecraft:calcite";
					b.put(x, z, -1, -1, blk, "#minecraft:dirt", true);
				}
				double h = mh((x * 31) ^ (z * 97), seed, 0x50e);
				double strew = 0.02 * (1.0 - smooth(BOWL, STREW, r));
				if (h < strew) {
					double k = h / strew;
					if (k < 0.35) {
						b.put(x, z, 0, 0, "minecraft:amethyst_cluster", null, true);
					} else if (k < 0.6) {
						b.put(x, z, 0, 0, "minecraft:large_amethyst_bud", null, true);
					} else if (k < 0.85) {
						b.put(x, z, 0, 0, "minecraft:purple_stained_glass", null, true);
						b.put(x, z, 1, 1, "minecraft:amethyst_cluster", null, true);
					} else {
						b.put(x, z, 0, 1, "minecraft:amethyst_block", null, true);
						b.put(x, z, 2, 2, "minecraft:medium_amethyst_bud", null, true);
					}
				}
			}
		}
		edit(p, t, b);
	}
}
