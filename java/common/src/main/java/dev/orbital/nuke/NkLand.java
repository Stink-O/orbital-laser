package dev.orbital.nuke;

import dev.orbital.land.Land;

/**
 * The land the Nuke's blast works on, read from the world: nuke.rs's NK_READ, NK_BELOW, NK_ABOVE and NK_PARTS. nuke.rs's `Kind`,
 * `Column`, `Land` and their readers are rod.rs's copied, so here they are the shared `dev.orbital.land.Land`.
 */
public final class NkLand extends Land {
	/** The land read: every column out to READ, BELOW under its top (a tall tree's top down to its ground), in PARTS rings. */
	public static final int READ = 300;
	public static final int GW = 2 * READ + 1;
	public static final int BELOW = 36;
	public static final int ABOVE = 1;
	public static final int PARTS = 64;

	public NkLand() {
		super(READ, PARTS, BELOW, ABOVE, false);
	}
}
