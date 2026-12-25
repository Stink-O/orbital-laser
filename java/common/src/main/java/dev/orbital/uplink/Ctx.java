package dev.orbital.uplink;

import java.util.List;

/** The settings the wheel shows, as the client holds them (uplink/mod.rs's `Ctx`). */
public final class Ctx {
	public int loaded;
	public boolean terrain;
	/** The Java heap's maximum, MiB (the launcher's memory setting; 0: not known): under PcFit.LOW_HEAP_MIB the heavier plates say so. */
	public int heapMiB;
	/** The Java heap has run short lately (world/HeapPressure: the strikes' land paced for it): the heavier plates say so whatever its size. */
	public boolean heapShort;
	/** The card's free memory, MiB, where the driver says (NVX/ATI meminfo; -1: not told): under PcFit.LOW_CARD_MIB the heavier plates say so. */
	public int cardFreeMiB = -1;
	/** The in-play mark of the loaded laser (the old status panel's switch). */
	public boolean panel;
	public boolean fast;
	/** QUALITY PERFORMANCE (with `fast`): the World Eater at its lightest. */
	public boolean lite;
	public float fly = 1f;
	/** Whether the player may set their flying speed here (on a server, ops only): the FLY SPEED row is greyed out and dead when not. */
	public boolean flyOk = true;
	/**
	 * The port's own (2026-12-08): FLY SPEED on the wheel's main
	 * view, under SETTINGS at the top right, its bar dragged while the button is held, and not on the settings page. Off: Horizon's
	 * place for it, a row of the settings page (the golden frames).
	 */
	public boolean flyOnWheel;
	/** The seed held or the last strike's (-1: none). */
	public int seed = -1;
	public boolean locked;
	public boolean striking;
	public boolean knock;
	public boolean follow;
	public boolean[] blastAlt = new boolean[2];
	/** The impact frames: 0 off, then KANADA, BLACK FLASH, CINEMATIC. */
	public int impact;
	public int pattern;
	public boolean wormScripted;
	/** The Plasma's VERSION: 0 the default, 1 the alternate start, 2 the original (test builds only). */
	public int plasmaVersion;
	/** The Plasma's FOLLOW CURSOR: its beam goes where the firer looks (off: it stays where it was fired). */
	public boolean plasmaSteer = true;
	public int approach;
	public int arrival;
	/** The ship's colour (one for both ship lasers here; Horizon keeps one a laser). */
	public int colour;
	/** Each laser's strikes fired, by its place in the list (one missing: none). */
	public int[] fired = new int[0];
	/** The laser remade last (Catalog.UPDATED) has been fired since it was. */
	public boolean updatedFired;
	/**
	 * The loaded laser's effects are being built: for how many seconds (negative: they are not). Its blade and the plate say
	 * LOADING; the wheel stays usable, and loading another laser takes its place.
	 */
	public float loading = -1f;
	/** How far the player's settings draw the world (null: not known, and nothing is said). */
	public Catalog.View view;
	/**
	 * The port's own: how this PC plays the lasers (PcFit; null: not known, and the wheel shows none of it, as Horizon's: the
	 * plate's notes of it, the blades' HEAVY, the warning card, the settings page's THIS PC and SLOW-PC WARNINGS rows).
	 */
	public PcFit.Pc pc;
	/** [warn] The lasers whose slow-PC warning card the player turned off (DON'T ASK AGAIN FOR THIS LASER, kept): loaded at once. */
	public java.util.Set<String> noWarn = java.util.Set.of();
	/**
	 * [warn] The hook for a crash-risk block (package 1's safe mode or memory guard): a laser's own card by its key (Warn.danger;
	 * null, or null for a key: none). It shows before any slow-PC card, and DON'T ASK AGAIN never skips it.
	 */
	public java.util.function.Function<String, Warn> danger;
	/** The port's own plate notes (a shader pack's, stark flashes', terrain damage's: PcFit.notes); off, Horizon's plate. */
	public boolean notes;
	/** An Iris shader pack is drawing the world and its terrain could not take the world warp: the land the warp's lasers bend stays still. */
	public boolean shaderPack;
	/** The game draws with Vulkan (or anything but OpenGL), which the port's effects are not made for: the plate says so first. */
	public boolean noOpenGl;
	/**
	 * The port's own: a laser's safe-mode note (client/SafeMode.note: the last session ended while the game loaded or drew it, or
	 * its programs wait for memory), by its key; null: none. The plate says it after the OpenGL note.
	 */
	public java.util.function.Function<String, String> safeNote;
	/**
	 * The port's own: FAR LAND, 0 STRIKES (only under strikes: the default), 1 ALWAYS (all the time, following the player), 2 OFF; -1 not shown (Distant Horizons or Voxy draws the far land, or Horizon's settings page,
	 * as the golden frames have it). The settings page's FAR LAND row.
	 */
	public int farLand = -1;
	/**
	 * [auto] The port's own: FOLD SMOOTHING (the Fold's early grid, client/warp/FoldAuto), 0 AUTO, 1 ON, 2 OFF; -1 not shown (Horizon's
	 * settings page, as the golden frames have it). The settings page's FOLD SMOOTHING row.
	 */
	public int foldEarly = -1;
	/** The port's own: SEASONAL EVENTS (dev.orbital.Season), 0 OFF, 1 ON; -1 not shown. The settings page's row under SEED. */
	public int seasonal = -1;

	public boolean isLoading() {
		return loading >= 0f;
	}

	/** How laser `i` plays on this PC (OK while the PC is not known). */
	public PcFit.Fit fit(int i) {
		if (pc == null || i < 0 || i >= Catalog.lasers().size()) {
			return PcFit.Fit.OK;
		}
		return pc.fit(Catalog.lasers().get(i).key());
	}

	/** How many strikes laser `i` has fired. */
	public int fired(int i) {
		return i >= 0 && i < fired.length ? fired[i] : 0;
	}

	/** Laser `i` has never been fired: its blade says UNFIRED. */
	public boolean unfired(int i) {
		return fired(i) == 0;
	}

	/** Laser `i` is the newest one (Catalog.NEWEST) and has never been fired: its blade says NEW. */
	public boolean isNew(int i) {
		// (the port's own: Horizon's wheel, which the goldens hold this one to, has no such mark)
		return !Uplink.HORIZON_BLADES && i >= 0 && unfired(i) && i == Catalog.indexOf(Catalog.NEWEST);
	}

	/** Laser `i` is the one remade last (Catalog.UPDATED) and has not been fired since: its blade says UPDATED. */
	public boolean isUpdated(int i) {
		return !Uplink.HORIZON_BLADES && !updatedFired && i >= 0 && i == Catalog.indexOf(Catalog.UPDATED);
	}

	/** Class `g` holds the laser remade last, not fired since. */
	public boolean updatedIn(int g) {
		for (int i : Catalog.members(g)) {
			if (isUpdated(i)) {
				return true;
			}
		}
		return false;
	}

	/** Class `g` holds the newest laser, not fired yet. */
	public boolean newIn(int g) {
		for (int i : Catalog.members(g)) {
			if (isNew(i)) {
				return true;
			}
		}
		return false;
	}

	/** Class `g`'s lasers that have never been fired. */
	public int unfiredIn(int g) {
		int n = 0;
		List<Integer> m = Catalog.members(g);
		for (int i : m) {
			if (unfired(i)) {
				n++;
			}
		}
		return n;
	}
}
