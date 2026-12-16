package dev.orbital.fold;

import dev.orbital.land.Land;

/**
 * The land the Fold's land work works on, read from the world: fold_land.rs's FD_READ, FD_BELOW, FD_ABOVE and FD_PARTS, taken in
 * with `tall` (a column with no ground within the read but something solid on it is kept, the read's bottom its ground).
 * fold_land.rs shares rod.rs's `Kind`, `Column`, `Land`, `ring_columns` and `take_in_grid`: here the shared
 * `dev.orbital.land.Land`, whose `takeIn` returns what the Rust's meter counts it at (FdWork paces its answers by it).
 */
final class FdLand extends Land {
	/** The land read: every column out to READ, BELOW under its top (a tall tree's top down to its ground), in PARTS rings. */
	static final int READ = 410;
	static final int GW = 2 * READ + 1;
	static final int BELOW = 36;
	static final int ABOVE = 1;
	static final int PARTS = 96;

	FdLand() {
		super(READ, PARTS, BELOW, ABOVE, true);
	}
}
