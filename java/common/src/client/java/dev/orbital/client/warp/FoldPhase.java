package dev.orbital.client.warp;

/**
 * The Fold's warp programs for its later phases (perf loop, `jc11-foldphases`, 2026-12-01), as `foldripple` is for its ripples
 * (WarpRender.leanNow): for each window of the warp's clock, the Fold's warp with every test the clock decides throughout it written as its
 * answer (tools/build_warp.py's FOLD_PHASES), so the driver leaves out what can't run then: the swell has no slams, freed land, fire or
 * lying sheet; the shut sphere no chain; after the last slam no chain, roll or sphere at all. The same land and pixels (each program's
 * vertices checked against the whole warp's on the card, tools/sweep/foldvert-same.sh), a much smaller program for the card to keep room
 * for on every vertex and pixel. Between the windows (18.45 to 19 s, as the land starts to swell, and 34.5 to 34.55 s, as the sheet lies down)
 * the whole warp draws.
 * Drawn by Sodium's layers (WarpRender's variants from {@link #VARIANT0}) and by Distant Horizons' far land (DhWarp).
 * `-Dorbital.fold.phases=off` (or `mcctl foldcull phases off`): the whole warp throughout, as before.
 */
public final class FoldPhase {
	private FoldPhase() {}

	/** Each program's name and its window of the warp's clock (from, inclusive, to, exclusive): build_warp.py's FOLD_PHASES, kept in step. */
	static final String[] NAMES = {"foldswell", "foldshut", "foldback", "foldslam", "foldafter"};
	static final float[] FROM = {19.0f, 34.55f, 40.5f, 44.0f, 48.7f};
	static final float[] TO = {34.5f, 40.5f, 44.0f, 48.7f, 56.7f};
	/** WarpRender's variant for phase i is VARIANT0 + i. */
	static final int VARIANT0 = 10;
	/**
	 * And `foldafter` for Sodium's solid layer without the warp's discard (as WarpRender's variant 1 in the ripples): after the last slam
	 * the warp drops no pixel of the land itself (its drops are the copies', none since 42.1 s; the sheet's, none from FW_SLAM4; and the
	 * far land's end, 0.97 of the far land's reach from the player, at least 465 blocks, past every Sodium section while the render
	 * distance is at most {@link #NO_DISCARD_RD}), and the layer has no discard of its own: the card can test depth before it shades.
	 */
	static final int AFTER_SOLID = VARIANT0 + 5;
	/** The render distance (chunks) up to which Sodium's land lies within 465 blocks of the player: 20 chunks' corner is 453 off. */
	static final int NO_DISCARD_RD = 20;
	static final int AFTER = 4;

	public static volatile boolean on = !"off".equals(System.getProperty("orbital.fold.phases"));

	/** The phase the Fold's warp is in now (its index in NAMES), or -1: the whole warp (another warp, between windows, or off). Render thread. */
	static int now() {
		if (!on || !"fold".equals(WorldWarp.source())) {
			return -1;
		}
		return at(WorldWarp.params()[3]);
	}

	/** The phase at the warp's clock t, or -1. */
	static int at(float t) {
		for (int i = 0; i < NAMES.length; i++) {
			if (t >= FROM[i] && t < TO[i]) {
				return i;
			}
		}
		return -1;
	}

	/** The program's name for WarpRender's `variant`, or null if it is none of the phases'. */
	static String name(int variant) {
		if (variant == AFTER_SOLID) {
			return NAMES[AFTER];
		}
		int i = variant - VARIANT0;
		return i >= 0 && i < NAMES.length ? NAMES[i] : null;
	}
}
