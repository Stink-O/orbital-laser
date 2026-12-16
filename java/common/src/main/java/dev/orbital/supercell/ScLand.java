package dev.orbital.supercell;

import static dev.orbital.supercell.ScUtil.chance;
import static dev.orbital.supercell.ScUtil.pickAt;
import static dev.orbital.util.RustMath.vnoise;
import static dev.orbital.supercell.ScUtil.weighted;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.supercell.ScUtil.Items;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import dev.orbital.util.RustMath;
import dev.orbital.Tidy;

/**
 * What the storm leaves in the land (storm.rs): a small scorched pit where each bolt struck, and the finale's: a crater about
 * 70 across and 24 deep, fulgurite veins of glass branching out from it, an overturned rim, the trees round it blasted and set
 * alight, the land scorched far out, blocks thrown out.
 */
final class ScLand {
	private ScLand() {}

	static final Items LINING = Items.of("minecraft:blackstone", 0.35f, "minecraft:smooth_basalt", 0.2f, "minecraft:tinted_glass", 0.2f,
			"minecraft:obsidian", 0.1f, "minecraft:basalt", 0.15f);
	static final Items CHAR = Items.of("minecraft:coarse_dirt", 0.6f, "minecraft:podzol", 0.25f, "minecraft:blackstone", 0.15f);

	/**
	 * A bolt's pit at (x, z): a few blocks dug a block or two into the ground, lined with fused stone and glass, a block of magma
	 * glowing at the middle, the sand round it fused to glass, the grass round it charred in a ragged ring and its plants burnt off.
	 */
	static void pit(Blocks b, Rng rng, int x, int z, double rPit, double rChar, int seed) {
		int ri = (int) Math.ceil(rChar) + 1;
		for (int dz = -ri; dz <= ri; dz++) {
			for (int dx = -ri; dx <= ri; dx++) {
				double d = StrictMath.hypot((double) dx, (double) dz);
				int cx = x + dx, cz = z + dz;
				if (d <= rPit) {
					int dig = d < 0.45 * rPit ? 2 : 1;
					b.put(cx, cz, -dig, -1, "minecraft:air", null, true);
					String floor = d < 0.7 ? "minecraft:magma_block" : weighted(rng, LINING);
					b.put(cx, cz, -dig - 1, -dig - 1, floor, null, true);
				} else if (d <= rChar * (0.75 + 0.4 * vnoise(cx, cz, 2.5, seed ^ 0x3c))) {
					if (d <= rPit + 1.5) {
						b.put(cx, cz, -1, -1, "minecraft:glass", "#minecraft:sand", true);
					}
					b.put(cx, cz, -1, -1, weighted(rng, CHAR), "minecraft:grass_block", true);
					b.put(cx, cz, 0, 1, "minecraft:air", Tidy.LOOSE, true);
				}
			}
		}
	}

	// ---- the finale's land ----
	static final double FC_R = 35.0;
	static final double FC_D = 24.0;
	static final double FC_RIM = 13.0;
	static final double FC_SCORCH = 112.0;
	static final int FC_BANDS = 40;
	static final int FC_VEINS = 9;
	static final int FC_KILL = 80;
	static final int FC_THROWN = 60;
	/** The shockwave's front over the land, blocks a second (the pass's ring goes as fast). */
	static final double FC_V = 140.0;
	static final Items FC_GLASS = Items.of("minecraft:tinted_glass", 0.45f, "minecraft:glass", 0.25f, "minecraft:obsidian", 0.3f);
	static final Items FC_RIM_TOP = Items.of("minecraft:coarse_dirt", 0.3f, "minecraft:dirt", 0.2f, "minecraft:stone", 0.2f,
			"minecraft:gravel", 0.15f, "minecraft:rooted_dirt", 0.15f);
	static final Items FC_RIM_BODY = Items.of("minecraft:dirt", 0.5f, "minecraft:stone", 0.3f, "minecraft:cobblestone", 0.2f);
	static final Items THROWN = Items.of("minecraft:dirt", 0.3f, "minecraft:stone", 0.25f, "minecraft:blackstone", 0.2f,
			"minecraft:coarse_dirt", 0.15f, "minecraft:magma_block", 0.1f);

	/** When the finale's front reaches r out. */
	static float fcWave(float t, double r) {
		return t + 0.05f + (float) (r / FC_V);
	}

	/**
	 * The fulgurites: FC_VEINS veins of fused glass from the crater's middle out through the ground to 55-85 blocks, each
	 * wandering and forking twice. (x, z) off the middle to 0 glass, 1 magma.
	 */
	static Map<Long, Integer> fcVeins(int seed) {
		Map<Long, Integer> out = new HashMap<>();
		for (int k = 0; k < FC_VEINS; k++) {
			double a0 = 2.0 * Math.PI * (k + 0.6 * RustMath.mh(k, seed, 0xe3)) / FC_VEINS;
			double r1 = 55.0 + 30.0 * RustMath.mh(k, seed, 0xe4);
			trace(a0, 4.0, r1, k, seed, out);
			for (int f = 0; f < 2; f++) {
				double rf = 20.0 + (r1 - 30.0) * RustMath.mh(k * 3 + f, seed, 0xe5);
				double side = f == 0 ? 1.0 : -1.0;
				trace(a0 + side * (0.25 + 0.2 * RustMath.mh(k * 3 + f, seed, 0xe6)), rf, rf + 12.0 + 18.0 * RustMath.mh(k * 3 + f, seed, 0xe7),
						50 + k * 3 + f, seed, out);
			}
		}
		return out;
	}

	private static void trace(double a0, double r0, double r1, int k, int seed, Map<Long, Integer> out) {
		double ph = 2.0 * Math.PI * RustMath.mh(k, seed, 0xe1);
		double r = r0;
		while (r < r1) {
			double a = a0 + 0.18 * StrictMath.sin(r * 0.09 + ph) + 0.08 * StrictMath.sin(r * 0.31 + 2.0 * ph);
			int x = (int) RustMath.round(StrictMath.cos(a) * r), z = (int) RustMath.round(StrictMath.sin(a) * r);
			int hot = r < FC_R * 0.9 || (r < FC_R + 15.0 && chance(x, z, seed, 0xe2) < 0.3) ? 1 : 0;
			int w = r < r0 + 0.7 * (r1 - r0) ? 1 : 0;
			int[][] cells = {{0, 0}, {w, 0}, {0, w}};
			for (int[] c : cells) {
				out.merge(RustMath.key(x + c[0], z + c[1]), hot, Math::max);
			}
			r += 0.7;
		}
	}

	/** Band `k` of FC_BANDS (equal areas out to FC_SCORCH) of the finale's land, struck at `t`, going in with its front. */
	static void fcBand(Plan q, int k, float t, int seed, Map<Long, Integer> veins) {
		int bx = q.bx, bz = q.bz;
		double r0 = FC_SCORCH * StrictMath.sqrt((double) k / FC_BANDS);
		double r1 = FC_SCORCH * StrictMath.sqrt((double) (k + 1) / FC_BANDS);
		Blocks b = new Blocks();
		int ri = (int) Math.ceil(r1);
		List<int[]> cols = new ArrayList<>();
		for (int dz = -ri; dz <= ri; dz++) {
			double z2 = (double) dz * dz;
			int xo = (int) Math.ceil(StrictMath.sqrt(Math.max(r1 * r1 - z2, 0.0)));
			int xi = r0 * r0 > z2 ? Math.max((int) Math.floor(StrictMath.sqrt(r0 * r0 - z2)) - 1, 0) : -1;
			if (xi < 0) {
				for (int dx = -xo; dx <= xo; dx++) {
					cols.add(new int[] {dx, dz});
				}
			} else {
				for (int dx = -xo; dx <= -xi; dx++) {
					cols.add(new int[] {dx, dz});
				}
				for (int dx = xi; dx <= xo; dx++) {
					cols.add(new int[] {dx, dz});
				}
			}
		}
		for (int[] c : cols) {
			int dx = c[0], dz = c[1];
			double r = StrictMath.hypot((double) dx, (double) dz);
			if (r < r0 || r >= r1) {
				continue;
			}
			int x = bx + dx, z = bz + dz;
			double wob = 0.9 + 0.2 * vnoise(x, z, 7.0, seed ^ 0x71);
			double rr = r / wob;
			Integer vein = veins.get(RustMath.key(dx, dz));
			if (rr < FC_R) {
				// the crater: dug, everything over it gone, its face fused (two deep), the veins in it glass and magma
				double u = rr / FC_R;
				int dig = Math.max((int) RustMath.round(FC_D * StrictMath.pow(1.0 - u * u, 0.8)), 1);
				b.put(x, z, -dig, 45, "minecraft:air", null, true);
				String face = vein != null && vein == 1 ? "minecraft:magma_block"
						: vein != null ? pickAt(FC_GLASS, x, z, seed, 0x81) : pickAt(LINING, x, z, seed, 0x82);
				b.put(x, z, -dig - 1, -dig - 1, face, null, true);
				b.put(x, z, -dig - 2, -dig - 2, pickAt(LINING, x, z, seed, 0x83), null, true);
				continue;
			}
			// round it: the trees blasted, the plants burnt off, the grass scorched in patches thinning out
			if (rr < FC_R + FC_RIM) {
				b.put(x, z, -30, -1, "minecraft:air", Tidy.LOGS, true);
			} else if (r < 70.0 && chance(x, z, seed, 0x84) < 0.8) {
				b.put(x, z, -30, -1, "minecraft:basalt", Tidy.LOGS, true);
			}
			if (r < 62.0) {
				b.put(x, z, 0, 30, "minecraft:air", "#minecraft:leaves", true);
			}
			if (r < 95.0) {
				b.put(x, z, 0, 2, "minecraft:air", Tidy.LOOSE, true);
			}
			double p = StrictMath.pow(RustMath.clamp(1.0 - (rr - FC_R) / (FC_SCORCH - FC_R), 0.0, 1.0), 0.7);
			if (chance(x, z, seed, 0x85) < 0.25 + 0.75 * p) {
				b.put(x, z, -1, -1, pickAt(CHAR, x, z, seed, 0x86), "minecraft:grass_block", true);
			}
			// the fulgurites through the ground, glass showing at the top
			if (vein != null) {
				String core = vein == 1 ? "minecraft:magma_block" : pickAt(FC_GLASS, x, z, seed, 0x87);
				b.put(x, z, -3, -1, core, null, true);
			}
			// the rim: the ground thrown up and turned over, stone and raw earth on top
			double sq = (rr - FC_R - 3.0) / 4.5;
			double hh = 5.0 * StrictMath.exp(-(sq * sq)) * (0.7 + 0.6 * vnoise(x, z, 4.0, seed ^ 0x72));
			int h = (int) RustMath.round(hh);
			if (h > 0) {
				if (h > 1) {
					b.put(x, z, 0, h - 2, pickAt(FC_RIM_BODY, x, z, seed, 0x88), null, true);
				}
				b.put(x, z, h - 1, h - 1, pickAt(FC_RIM_TOP, x, z, seed, 0x89), null, true);
			}
			// set alight: fires on the treetops and the land round it, put out by the sweeps as the storm ends
			if (r >= 45.0 && r < 95.0 && chance(x, z, seed, 0x8a) < 0.07 * (1.0 - (r - 45.0) / 60.0)) {
				b.put(x, z, 0, 0, "minecraft:fire", "minecraft:air", true);
			}
		}
		double cxf = bx, czf = bz;
		for (Blocks.Timed e : b.splitBy((x, z) -> fcWave(t, StrictMath.hypot(x - cxf, z - czf)))) {
			q.act(e.t(), new Plan.Edit(e.blocks()));
		}
	}

	/** Blocks of the ground thrown out of the crater as it is struck, up and out, half breaking up where they land. */
	static void fcThrown(Plan q, float t, int seed) {
		int bx = q.bx, bz = q.bz;
		for (int i = 0; i < FC_THROWN; i++) {
			double a = 2.0 * Math.PI * RustMath.mh(i, seed, 0x91);
			double r = FC_R * 0.8 * StrictMath.sqrt(RustMath.mh(i, seed, 0x92));
			int x = bx + (int) RustMath.round(StrictMath.cos(a) * r), z = bz + (int) RustMath.round(StrictMath.sin(a) * r);
			double out = 0.6 + 0.9 * RustMath.mh(i, seed, 0x93);
			double vx = StrictMath.cos(a) * out, vz = StrictMath.sin(a) * out, vy = 0.9 + 0.8 * RustMath.mh(i, seed, 0x94);
			String blk = pickAt(THROWN, x, z, seed, 0x95);
			String keep = RustMath.mh(i, seed, 0x96) < 0.5 ? ",CancelDrop:1b" : "";
			float tk = fcWave(t, r) + 0.02f * (float) (i % 10);
			q.at(tk, "execute positioned " + x + " 0 " + z + " positioned over motion_blocking_no_leaves run summon minecraft:falling_block ~0.5 ~1 ~0.5 {BlockState:"
					+ Plan.fallingState(blk) + ",Time:1,DropItem:0b" + keep + ",Motion:[" + RustMath.fmt(vx, 3) + "d," + RustMath.fmt(vy, 3) + "d," + RustMath.fmt(vz, 3) + "d]}");
		}
	}
}
