package dev.orbital;

import java.util.function.LongConsumer;

/**
 * strike.rs's `tidy` (and `tidy_bare`): what a strike's edit left hanging round the columns it changed, as an edit to make once
 * those changes are in (block edits tell nothing round what they change, so plants whose ground went never pop off and leaves whose
 * trunk went never decay). Over a dug column the loose plants and leaves from its new ground up to `reach`, the flowers and saplings
 * up to `plants` (none if negative) and what is left of a trunk on it; over a column left as it was within BORDER of one changed,
 * only what hangs two blocks or more over its ground; a column cleared through needs nothing. Only filtered runs.
 *
 * <p>One copy for every laser (2026-12-04, the refactor's wave 2: until then ten packages each had theirs, all the same code; since
 * wave 2b every caller calls this class and its `Col` straight: the blasts and digs of the Rod, Nuke, Convergence, Six Stars, Fold,
 * Payload, Carpet Bomb, Crystal Bloom, Planet Killer and Sinkhole, and the World Eater's `WeLand.tidyRows` for `tidy_bare`).
 * Its tag constants (`LOOSE`, `FLOWERS`, `LOGS`...) are strike.rs's TIDY_* for every laser (the Supercell's and the Colossi's too). What differs between lasers is a parameter: `snow` (tidy_bare leaves the snow's
 * runs out: the World Eater's bites) and `fuel` (a package whose stages split by the Rust's fuel meter charges the tidy's work to its
 * own: the World Eater's `WeUtil.Meter`; null charges nothing, as the ten copies did). The plans it makes are the copies' exactly
 * (`tools/parity/compare.py`, GoldenPlanTest).
 *
 * <p>This is the plan's own tidy, ported; what still hangs after a strike's last edit is found and taken away at run time by
 * `world.Leftovers` (the port's own).
 */
public final class Tidy {
	private Tidy() {}

	/** What a strike's edit made of a column: left as it was, cleared up through everything over it, or dug or built on. */
	public enum Col {
		KEPT, CLEARED, DUG
	}

	/** What a strike's edit made of column (x, z). */
	@FunctionalInterface
	public interface ColOf {
		Col at(int x, int z);
	}

	/** How far round the changed columns it looks (TIDY_BORDER), and how far down a dug column it looks for a trunk (TIDY_TRUNK). */
	public static final int BORDER = 3;
	private static final int TRUNK = 10;
	/** What it clears, as vanilla's tags have it (strike.rs's TIDY_*): loose plants and leaves, flowers, saplings, trunks, what hangs. */
	public static final String LOOSE = "#minecraft:replaceable_by_mushrooms";
	public static final String FLOWERS = "#minecraft:flowers";
	public static final String SAPLINGS = "#minecraft:saplings";
	public static final String LOGS = "#minecraft:logs";
	public static final String HANGING = "#minecraft:replaceable_by_trees";
	/** A layer of snow: cleared a block higher where it clears leaves or plants (it lay on them). */
	public static final String SNOW = "minecraft:snow";

	/** `tidy(x0, z0, x1, z1, reach, plants, col)`, snow included, charging nothing. */
	public static Blocks tidy(int x0, int z0, int x1, int z1, int reach, int plants, ColOf col) {
		return tidy(x0, z0, x1, z1, reach, plants, true, null, col);
	}

	/**
	 * The tidy of columns x0..=x1, z0..=z1 (`col` is asked BORDER further out too). `snow`: the snow's runs (strike.rs's `tidy`;
	 * false: `tidy_bare`). `fuel`: told the Rust meter's charges as they come (250 a grid cell up front, `60 + 8 * palette` a run
	 * put, as strike.rs's `spend` and `Blocks::put` charge them), or null.
	 */
	public static Blocks tidy(int x0, int z0, int x1, int z1, int reach, int plants, boolean snow, LongConsumer fuel, ColOf col) {
		int b = BORDER;
		Blocks out = new Blocks();
		if (x1 < x0 || z1 < z0) {
			return out;
		}
		int w = x1 - x0 + 1 + 2 * b, h = z1 - z0 + 1 + 2 * b;
		if (fuel != null) {
			fuel.accept(250L * w * h);
		}
		Col[] grid = new Col[w * h];
		boolean any = false;
		for (int j = 0; j < h; j++) {
			for (int i = 0; i < w; i++) {
				Col c = col.at(x0 - b + i, z0 - b + j);
				any |= c != Col.KEPT;
				grid[j * w + i] = c;
			}
		}
		if (!any) {
			return out;
		}
		// (whether a changed column lies within the border: along each row, then down each column)
		boolean[] rows = new boolean[w * h];
		for (int j = 0; j < h; j++) {
			for (int i = 0; i < w; i++) {
				boolean hit = false;
				for (int k = Math.max(i - b, 0); k <= Math.min(i + b, w - 1) && !hit; k++) {
					hit = grid[j * w + k] != Col.KEPT;
				}
				rows[j * w + i] = hit;
			}
		}
		for (int j = b; j < h - b; j++) {
			for (int i = b; i < w - b; i++) {
				int x = x0 + (i - b), z = z0 + (j - b);
				switch (grid[j * w + i]) {
					case CLEARED -> {
					}
					case DUG -> {
						put(out, fuel, x, z, 0, reach, LOOSE);
						if (snow) {
							put(out, fuel, x, z, 0, reach + 1, SNOW);
						}
						put(out, fuel, x, z, 0, plants, FLOWERS);
						put(out, fuel, x, z, 0, plants, SAPLINGS);
						put(out, fuel, x, z, -TRUNK, -1, LOGS);
					}
					case KEPT -> {
						boolean near = false;
						for (int k = j - b; k <= j + b && !near; k++) {
							near = rows[k * w + i];
						}
						if (near) {
							put(out, fuel, x, z, 2, reach, HANGING);
							if (snow) {
								put(out, fuel, x, z, 2, reach + 1, SNOW);
							}
						}
					}
				}
			}
		}
		return out;
	}

	/** Air over y0..=y1 of the column's ground where the block is `only`, the run's cost told to `fuel` first. */
	private static void put(Blocks out, LongConsumer fuel, int x, int z, int y0, int y1, String only) {
		if (fuel != null) {
			fuel.accept(60L + 8L * out.palette.size());
		}
		out.put(x, z, y0, y1, "minecraft:air", only, true);
	}
}
