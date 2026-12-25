package dev.orbital;

import java.util.Set;
import net.minecraft.util.SpecialDates;

/**
 * The lasers that come out for a few days a year: the Naughty List, on the days the game's own chests turn into presents. The day is
 * asked of the game itself ({@code SpecialDates.isExtendedChristmas}, what ChestRenderer asks: 24, 25 and 26 December by the computer's
 * own clock), so the two always agree. Any other day the wheel does not list it (Catalog.hide) and the server neither loads nor fires
 * it, unless the player has SEASONAL EVENTS ON (the wheel's settings page, `/orbital seasonal on`; Settings.Player.seasonal).
 *
 * <p>The player's own day counts as well as the server's (they may be a time zone apart): the client tells the server
 * (SettingsNet's option `seasonal`: 1 for ON, 2 for its day). `-Dorbital.season=on|off` stands in for the date, for testing.
 */
public final class Season {
	private Season() {}

	/** The seasonal lasers' keys. */
	public static final Set<String> KEYS = Set.of("naughtylist");

	/** The option's bits: SEASONAL EVENTS ON, and in season by the player's own clock. */
	public static final int ON = 1, TODAY = 2;

	/** When the laser is out, in words. */
	private static final String WHEN = "24 to 26 December";

	/** Whether it is the season today, by this computer's clock. */
	public static boolean today() {
		String set = System.getProperty("orbital.season");
		return set == null ? SpecialDates.isExtendedChristmas() : set.equals("on");
	}

	/** Whether `laser` may be loaded and fired by a player with these choices: any laser that is not seasonal, always. */
	public static boolean open(String laser, Settings.Player s) {
		return !KEYS.contains(laser) || s.seasonal || s.season || today();
	}

	/** Why it may not. */
	public static String closed(Laser l) {
		return l.title() + " comes out " + WHEN + ". Any other day: /orbital seasonal on";
	}
}
