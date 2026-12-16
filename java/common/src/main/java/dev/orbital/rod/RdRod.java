package dev.orbital.rod;

import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.remEuclid;
import static dev.orbital.util.RustMath.round;

import dev.orbital.Blocks;
import dev.orbital.land.Land;

/** The rod left standing in the crater's middle and the floor heaved up round its foot (rod.rs's `rd_rod_col`, `rd_rod_base`, `rd_heave`). */
final class RdRod {
	private RdRod() {}

	private static final double TAU = RdLandShape.TAU;
	/**
	 * The rod left standing in the crater's middle: ROD_UP blocks over its floor (the floor's top at the target's ground less the crater's
	 * depth), ROD_DOWN under it, on the columns within ROD_R2 (squared, in blocks) of the target's: a round rod thirteen wide. Keep in
	 * step with rod.wgsl's RD_TOP_END, RD_L and RD_R.
	 */
	static final int ROD_UP = 130, ROD_DOWN = 40, ROD_R2 = 37;
	/** The highest block the world takes (the overworld's build height, less one). */
	static final int ROD_MAX = 318;
	/** The ring of light round its foot: the columns past the rod out to this (squared). */
	static final int ROD_RING2 = 60;
	/** The heave: out to HEAVE_R from the rod's axis, HEAVE_N slabs round it. */
	static final double HEAVE_R = 22.0;
	static final long HEAVE_N = 11;

	/** The block the rod stands from (its floor's: ROD_UP under its top) on ground `g`: the crater's floor, or as much lower as keeps its top within ROD_MAX. */
	static int rodBase(int g) {
		int floor = g - (int) RdLandShape.CRATER_D;
		return floor - Math.max(floor + ROD_UP - ROD_MAX, 0);
	}

	/**
	 * The rod, where column (x, z) is one of its own: standing upright from ROD_DOWN under its floor to ROD_UP over it: a forged rod of
	 * polished blackstone, its outside banded every so often in gold and in chiseled blackstone, a collar of gold low on it and two bands
	 * of gold round its top, capped with light; round its foot a ring of glowstone and shroomlight set in the floor.
	 */
	static void rodCol(Blocks b, RdLand land, int bx, int bz, int x, int z, int top) {
		int dx = x - bx, dz = z - bz;
		int d2 = dx * dx + dz * dz;
		if (d2 > ROD_RING2) {
			return;
		}
		Land.Column cc = land.at(bx, bz, bx, bz);
		if (cc == null) {
			return;
		}
		int g = cc.g;
		if (d2 > ROD_R2) {
			// (a ring of light round its foot, set in the floor: its own column's, `top`, where the land under it was not quite level)
			b.run(x, z, top, top, Math.floorMod(dx + dz, 2) == 0 ? "minecraft:glowstone" : "minecraft:shroomlight");
			return;
		}
		// (where it stands from: the floor, or lower on land so high its top would pass the world's)
		int base = rodBase(g);
		int lo = Math.max(base - ROD_DOWN, -63);
		int tp = base + ROD_UP;
		b.run(x, z, lo, tp - 1, "minecraft:polished_blackstone");
		// (its bands only on its outside, where they show)
		if (d2 >= 26) {
			int y = base + 4;
			while (y < tp - 8) {
				int k = (y - base) / 9;
				b.run(x, z, y, y, k % 3 == 1 ? "minecraft:gold_block" : "minecraft:chiseled_polished_blackstone");
				y += 9;
			}
			b.run(x, z, base + 1, base + 2, "minecraft:gold_block");
			for (int y2 : new int[] {tp - 2, tp - 5}) {
				b.run(x, z, y2, y2, "minecraft:gold_block");
			}
		}
		b.run(x, z, tp, tp, d2 <= 14 ? "minecraft:ochre_froglight" : "minecraft:gold_block");
	}

	private static double h(long k, int seed, int salt) {
		return mh((int) Math.floorMod(k, HEAVE_N), seed, salt);
	}

	private static double cell(int x, int z, int seed, int salt) {
		return mh(x * 73_856_093 ^ z * 19_349_663, seed, salt);
	}

	private static double seam(long j, int seed) {
		return (double) j + 0.75 * (h(j, seed, 0xe2) - 0.5);
	}

	/**
	 * What the heave makes of the column `dx`, `dz` from the rod's axis: how high the top of its slab stands over the floor, and how
	 * high its underside (0: resting on the floor); null in a crack, by the rod's foot or past it.
	 */
	static int[] heave(int dx, int dz, int seed) {
		int d2 = dx * dx + dz * dz;
		if (d2 <= ROD_RING2 + 4) {
			return null;
		}
		double r = Math.sqrt((double) d2);
		if (r >= HEAVE_R) {
			return null;
		}
		// (which slab: HEAVE_N round it, uneven, their seams wandering a little)
		double n = (double) HEAVE_N;
		double a = remEuclid(Math.atan2((double) dz, (double) dx) - TAU * mh(1, seed, 0xe1), TAU);
		double v = a / TAU * n;
		long k0 = (long) Math.floor(v);
		long k = v < seam(k0, seed) ? k0 - 1 : v >= seam(k0 + 1, seed) ? k0 + 1 : k0;
		double s0 = seam(k, seed), s1 = seam(k + 1, seed);
		double f = (v - s0) / (s1 - s0);
		// (the cracks between them, opening a little outward; none where it is a hair's width)
		double arc = Math.min(f, 1.0 - f) * (s1 - s0) * TAU / n * r;
		if (arc < 0.25 + 0.4 * h(k, seed, 0xe3) + 0.02 * r) {
			return null;
		}
		// (its reach: from just past the ring of light to some eight to fifteen blocks past the rod's side, ragged)
		boolean against = h(k, seed, 0xe6) < 0.55;
		double ri = (against ? 8.9 : 8.2) + 1.1 * h(k, seed, 0xe4);
		double ro = 14.0 + 7.0 * h(k, seed, 0xe5) + 1.4 * (cell(dx, dz, seed, 0xea) - 0.5);
		if (r < ri || r > ro) {
			return null;
		}
		// (split across, now and then, its two pieces tilted their own ways)
		double lift = against ? 3.0 + 2.5 * h(k, seed, 0xe7) : 3.0 + 4.0 * h(k, seed, 0xe7);
		double lo = ri, hi = ro;
		boolean upIn = against;
		if (ro - ri > 8.0 && h(k, seed, 0xe8) < 0.65) {
			double rm = ri + (ro - ri) * (0.4 + 0.2 * h(k, seed, 0xe9));
			if (Math.abs(r - rm) < 0.6) {
				return null;
			}
			if (r > rm) {
				lo = rm;
				upIn = !against;
				lift *= 0.7;
			} else {
				hi = rm;
			}
		}
		double t = Math.min(Math.max((r - lo) / (hi - lo), 0.0), 1.0);
		double tilt = upIn ? 1.0 - t : t;
		// (tipped to one side as well, and broken on top: its edges crumbled lower)
		double side = 2.4 * (h(k, seed, 0xeb) - 0.5) * (2.0 * f - 1.0);
		boolean edge = Math.min(t, 1.0 - t) * (hi - lo) < 1.2 || arc < 1.6;
		double jag = Math.floor(cell(dx, dz, seed, 0xec) * 1.6) - (edge ? Math.floor(cell(dx, dz, seed, 0xed) * 2.2) : 0.0);
		int top = (int) Math.max(round(1.0 + lift * tilt + side + jag), 1.0);
		int thick = 2 + (h(k, seed, 0xee) < 0.5 ? 1 : 0);
		return new int[] {top, Math.max(top - thick, 0)};
	}
}
