package dev.orbital.convergence;

import dev.orbital.land.Land;

/**
 * The land the Convergence's blast works on, read from the world: convergence.rs's CV_READ, CV_BELOW, CV_ABOVE and CV_PARTS.
 * convergence.rs takes rod.rs's `Kind`, `Column`, `Land` and their readers, so here they are the shared `dev.orbital.land.Land`.
 */
final class CvLand extends Land {
	/** The land read: every column out to READ, BELOW under its top (a tall tree's top down to its ground), in PARTS rings. */
	static final int READ = 256;
	static final int GW = 2 * READ + 1;
	static final int BELOW = 36;
	static final int ABOVE = 1;
	static final int PARTS = 48;

	CvLand() {
		super(READ, PARTS, BELOW, ABOVE, false);
	}
}
