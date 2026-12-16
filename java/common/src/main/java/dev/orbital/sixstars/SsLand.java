package dev.orbital.sixstars;

import dev.orbital.land.Land;

/**
 * The land the Six Stars' blast works on, read from the world: sixstars.rs's SS_READ (272 round the target), SS_BELOW, SS_ABOVE and
 * SS_PARTS (52 rings). sixstars.rs shares rod.rs's `Kind`, `Column`, `Land`, `ring_columns` and `take_in_grid` (with `tall` false):
 * here the shared `dev.orbital.land.Land`.
 */
final class SsLand extends Land {
	/** The land read (SS_READ, SS_BELOW, SS_ABOVE, SS_PARTS): every column out to READ, BELOW under its top, in PARTS rings. */
	static final int READ = 272;
	static final int GW = 2 * READ + 1;
	static final int BELOW = 36;
	static final int ABOVE = 1;
	static final int PARTS = 52;

	SsLand() {
		super(READ, PARTS, BELOW, ABOVE, false);
	}
}
