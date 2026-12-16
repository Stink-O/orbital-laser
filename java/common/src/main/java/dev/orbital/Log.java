package dev.orbital;

import org.slf4j.Logger;

/**
 * The mod's detailed log: the engines' summaries and timings a strike prints as it runs (the block edit engine's summary, slow
 * ticks and stages, columns that never loaded, the land's progress, the shaders built). In a released jar they go out at DEBUG,
 * so a player's or a server's log holds only the mod's start, its warnings and its errors; `-Dorbital.debuglog=true` puts them
 * back at INFO. A development run (Loom's, ModDevGradle's: the client test, playtest.sh and the sweep drivers, which read some of
 * these lines) has them at INFO unless `-Dorbital.debuglog=false`.
 */
public final class Log {
	private Log() {}

	/** Whether the detailed lines go out at INFO (otherwise DEBUG). */
	public static final boolean DEBUG_LOG = on();

	private static boolean on() {
		String v = System.getProperty("orbital.debuglog");
		if (v != null) {
			return Boolean.parseBoolean(v) || v.equals("1") || v.equalsIgnoreCase("on");
		}
		try {
			return dev.orbital.platform.Services.PLATFORM.isDevelopment();
		} catch (Throwable t) {
			return false;
		}
	}

	/** A detailed line: at INFO with the switch on, else at DEBUG (nothing lost: the same message, a lower level). */
	public static void detail(Logger log, String message, Object... args) {
		if (DEBUG_LOG) {
			log.info(message, args);
		} else {
			log.debug(message, args);
		}
	}
}
