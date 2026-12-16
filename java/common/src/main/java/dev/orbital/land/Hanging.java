package dev.orbital.land;

import dev.orbital.Blocks;
import java.util.ArrayList;
import java.util.List;

/**
 * What a part of the wave may leave hanging, round the tidy each part runs (rod.rs's `rd_blast_part`, the same in nuke.rs,
 * convergence.rs, sixstars.rs and fold_land.rs): whether the part needs tidying at all (`anyUncleared`, `anyOpen`), what each of
 * its columns was made (`note`: the tidy asks of its neighbours, and nothing is tidied twice), and the tidy's runs cut to what the
 * land read saw (`cutToRead`). The tidy itself and what a column not reached yet will become are each laser's (`*Tidy`, and the
 * classifying function each blast hands it).
 *
 * <p>The `made` cache is the laser's land square (its `Land.gw` squared): 0 not known yet, 1 cleared through, 2 left as it was, 3
 * and 4 the same for a column the wave has not reached yet (worked out by the tidy's question).
 */
public final class Hanging {
	private Hanging() {}

	/** Whether any column of sector `sec` (its box from x0, z0, `gw` wide) was left as it was: `grid` false. */
	public static boolean anyUncleared(boolean[] grid, int gw, int x0, int z0, double cx, double cz, Wave.Sector sec) {
		for (int i = 0; i < grid.length; i++) {
			if (!grid[i] && sec.holds((double) (x0 + i % gw) + 0.5 - cx, (double) (z0 + i / gw) + 0.5 - cz)) {
				return true;
			}
		}
		return false;
	}

	/** Whether any column of the box x0..x1, z0..z1 or `border` round it is water, lava or not read. */
	public static boolean anyOpen(Land land, int bx, int bz, int x0, int z0, int x1, int z1, int border) {
		for (int z = z0 - border; z <= z1 + border; z++) {
			for (int x = x0 - border; x <= x1 + border; x++) {
				Land.Column c = land.at(bx, bz, x, z);
				if (c == null || c.fluid) {
					return true;
				}
			}
		}
		return false;
	}

	/** The index of column (x, z) in the land's square round (bx, bz) (-1: outside it). */
	public static int index(Land land, int bx, int bz, int x, int z) {
		int i = x - bx + land.read, k = z - bz + land.read;
		return i >= 0 && i < land.gw && k >= 0 && k < land.gw ? k * land.gw + i : -1;
	}

	/** What each of a part's columns (`xz`) was made noted in `made`: 1 cleared through (`grid`, from x0, z0, `gw` wide), 2 left. */
	public static void note(byte[] made, Land land, int bx, int bz, int[] xz, boolean[] grid, int gw, int x0, int z0) {
		for (int i = 0; i < xz.length / 2; i++) {
			int x = xz[2 * i], z = xz[2 * i + 1];
			int ix = index(land, bx, bz, x, z);
			if (ix >= 0) {
				made[ix] = (byte) (grid[(z - z0) * gw + (x - x0)] ? 1 : 2);
			}
		}
	}

	/**
	 * The tidy's runs `tb` cut: none over a column the wave has not reached yet (its own part tidies round it); and what hangs over
	 * a column left as it was reaches no higher than what the read saw on it (none where nothing stood over its ground).
	 */
	public static void cutToRead(Blocks tb, Land land, int bx, int bz, byte[] made) {
		List<Blocks.Run> kept = new ArrayList<>(tb.runs.size());
		for (Blocks.Run r : tb.runs) {
			int ix = index(land, bx, bz, r.x(), r.z());
			if (ix < 0 || made[ix] > 2) {
				continue;
			}
			if (!r.surface() || r.y() != 2) {
				kept.add(r);
				continue;
			}
			Land.Column c = land.cols[ix];
			if (c != null && c.trunk == 0 && !c.fluid) {
				int h = c.top - c.g - 2;
				if (h > 0) {
					kept.add(new Blocks.Run(r.x(), r.z(), r.y(), Math.min(r.height(), Math.max(h, 0)), r.surface(), r.block(), r.only()));
				}
			} else {
				kept.add(r);
			}
		}
		tb.runs.clear();
		tb.runs.addAll(kept);
	}
}
