package dev.orbital.rod;

import dev.orbital.land.Land;

/**
 * The land the Rod's blast works on, read from the world: rod.rs's RD_READ, RD_BELOW, RD_ABOVE and RD_PARTS. Its `Kind`,
 * `Column`, `Land` and their readers are the shared `dev.orbital.land.Land` (rod.rs's own, which the Six Stars and the Fold share).
 */
final class RdLand extends Land {
	/** The land read: every column out to READ, BELOW under its top (a tall tree's top down to its ground), in PARTS rings. */
	static final int READ = 256;
	static final int GW = 2 * READ + 1;
	static final int BELOW = 36;
	static final int ABOVE = 1;
	static final int PARTS = 48;

	RdLand() {
		super(READ, PARTS, BELOW, ABOVE, false);
	}
}
