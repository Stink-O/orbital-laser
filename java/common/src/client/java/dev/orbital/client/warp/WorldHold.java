package dev.orbital.client.warp;

import dev.orbital.client.platform.ClientEvents;
import dev.orbital.OrbitalMod;
import net.minecraft.client.Minecraft;

/**
 * The terrain hold (the fork's render.hold-world and hold-world-within): while on, a section whose mesh changes keeps showing the
 * mesh it had, and all the new ones take their place on the frame the hold is turned off. The world itself changes at once (blocks,
 * collisions, light); only its picture waits.
 *
 * The game's sections ({@link WarpGame}) and Sodium's ({@link SodiumHold}) each keep what waits; this holds the state both ask:
 * is a section at (x, z) held now. The fork's limits: it ends by itself after 30 s (counted here in game ticks, not while the
 * game is paused), past a memory limit, and when the sections go (another world or dimension: what waited goes with them, with
 * no swap); the mod clearing its warp ends it with a swap ({@link WorldWarp#set}). Ended any of those ways it stays off until the
 * mod has turned it off and on again.
 *
 * The memory limit: the game's held meshes are already uploaded, in its vertex heaps on the card (UberGpuBuffer: 128 MiB heaps a
 * layer, another made when one is full and let go when empty), so what waits costs video memory, kept to the fork's 1 GiB of
 * vertices ({@link #MEMORY}, estimated from the quads). Sodium's finished meshes wait in the game's memory (native buffers), not on
 * the card, and are held to {@link #SODIUM_MEMORY}, half of that: it is the game's own memory they take. Running past either
 * costs only that memory; ending the hold costs the picture (the real, changed land shows through the strike's warp). Both
 * sides keep one mesh a section, the newest, so what waits grows with the sections in view and not with how often they are
 * built again: measured in a played world with Sodium (2026-11-28), the Fold 76 MiB at render distance 16 and 152 MiB at 32, the
 * Earthquake 21 and 98 MiB. (Until then Sodium's side kept every mesh, 567 and 1,121 MiB for the Fold, and the hold ended by
 * itself 2.6 s before the Fold's reveal at render distance 16; until 2026-11-23 both limits were 64 MiB.) The most that waited
 * is logged as the hold ends: "let go" is the strike's own ending, "ended" one of the limits.
 */
final class WorldHold {
	private WorldHold() {}

	static final long SECONDS = 30;
	static final long MEMORY = 1024L << 20;
	static final long SODIUM_MEMORY = Long.getLong("orbital.hold.sodiumMiB", 512L) << 20;

	/** The most of Sodium's meshes that may wait, in bytes ({@link SodiumHold}). */
	static long sodiumLimit() {
		return SODIUM_MEMORY;
	}
	/** The most bytes that waited in this hold (WarpGame's and WarpSodium's), for the log. */
	private static final java.util.concurrent.atomic.AtomicLong PEAK = new java.util.concurrent.atomic.AtomicLong();

	private static final Object LOCK = new Object();
	private static volatile boolean held;
	private static boolean requested;
	/** Client ticks the hold has been on, the game not paused (20 a second). */
	private static int heldTicks;
	private static volatile double[] areas = new double[0];
	private static Object level;
	private static volatile boolean overflow;
	private static boolean registered;

	/** render.hold-world. */
	static void hold(boolean on) {
		boolean was;
		synchronized (LOCK) {
			was = requested || held;
			if (on) {
				register();
				if (!requested) {
					requested = true;
					held = true;
					overflow = false;
					PEAK.set(0);
					if (dev.orbital.platform.Services.PLATFORM.isModLoaded("sodium")) {
						SodiumHold.began();
					}
					heldTicks = 0;
					level = Minecraft.getInstance().level;
				}
			} else {
				requested = false;
				held = false;
			}
		}
		if (!on && was) {
			release();
			dev.orbital.Log.detail(OrbitalMod.LOGGER, "[warp] the terrain hold let go: at most {} MiB waited{}", String.format(java.util.Locale.ROOT, "%.1f", PEAK.get() / 1048576.0), sodiumTold());
		}
	}

	/** render.hold-world-within: the circles (x, z, radius each); the sections outside them take their place now. */
	static void within(double[] xzr) {
		double[] a = xzr == null ? new double[0] : xzr.clone();
		if (a.length % 3 != 0) {
			a = java.util.Arrays.copyOf(a, a.length - a.length % 3);
		}
		areas = a;
		if (held) {
			release();
		}
	}

	/** Whether a section with its low corner at (x, z) is held now: the hold is on and its middle is in the circles, if there are any. */
	static boolean holds(int x, int z) {
		if (!held) {
			return false;
		}
		double[] a = areas;
		if (a.length == 0) {
			return true;
		}
		double mx = x + 8.0, mz = z + 8.0;
		for (int i = 0; i < a.length; i += 3) {
			double dx = mx - a[i], dz = mz - a[i + 1];
			if (dx * dx + dz * dz <= a[i + 2] * a[i + 2]) {
				return true;
			}
		}
		return false;
	}

	static boolean on() {
		return held;
	}

	/**
	 * Whether meshes that waited for the hold have not yet been taken back by the terrain renderer (render thread). Sodium takes them back
	 * when it next goes through its finished builds, which is early in a frame, before the mod's frame head ({@code OrHold}): the frame the hold
	 * lets go in still draws the old meshes. The game's own sections are handed their meshes at once, so for them never.
	 */
	public static boolean stashPending() {
		try {
			return dev.orbital.platform.Services.PLATFORM.isModLoaded("sodium") && SodiumHold.stashed() > 0;
		} catch (Throwable t) {
			return false;
		}
	}

	/** The numbers {@link WorldWarp#holdProbe} says. */
	static long[] probe() {
		if (dev.orbital.platform.Services.PLATFORM.isModLoaded("sodium")) {
			return SodiumHold.probe();
		}
		return new long[] {WarpGame.meshesTaken(), 0, 0, WarpGame.waitingSections(), WarpGame.waitingBytes()};
	}

	/** What waits has gone past the memory limit (seen from any thread; the tick ends the hold). */
	static void overflowed() {
		overflow = true;
	}

	/** How much waits now (any thread), for the most of it the log gives. */
	static void waiting(long bytes) {
		PEAK.accumulateAndGet(bytes, Math::max);
	}

	/** With Sodium: what it built for held sections against what waited (SodiumHold.told), for the log; else nothing. */
	private static String sodiumTold() {
		try {
			return dev.orbital.platform.Services.PLATFORM.isModLoaded("sodium") ? " (" + SodiumHold.told() + ")" : "";
		} catch (Throwable t) {
			return "";
		}
	}

	/** Shows every held change that is not held now (all of them once the hold is off), on the calling thread. */
	static void release() {
		try {
			WarpGame.release();
			if (dev.orbital.platform.Services.PLATFORM.isModLoaded("sodium")) {
				SodiumHold.release();
			}
		} catch (Throwable t) {
			WorldWarp.failed("release", "held sections could not be shown", t);
		}
	}

	/** Ends the hold the fork's way: shown, and off till the mod turns it off and on. */
	private static void end(String why, boolean swap) {
		synchronized (LOCK) {
			if (!held) {
				return;
			}
			held = false;
		}
		dev.orbital.Log.detail(OrbitalMod.LOGGER, "[warp] the terrain hold ended: {} (at most {} MiB waited{})", why, String.format(java.util.Locale.ROOT, "%.1f", PEAK.get() / 1048576.0), sodiumTold());
		if (swap) {
			release();
		} else {
			drop();
		}
	}

	/** The sections are gone (another world): what waited goes with them. */
	private static void drop() {
		WarpGame.drop();
		if (dev.orbital.platform.Services.PLATFORM.isModLoaded("sodium")) {
			SodiumHold.drop();
		}
	}

	private static void register() {
		if (!registered) {
			registered = true;
			ClientEvents.TICK_END.register(WorldHold::tick);
		}
	}

	private static void tick(Minecraft mc) {
		try {
			if (!held) {
				return;
			}
			// (its time counted in the game's own ticks, not while paused: a strike's clock stands still in a paused game, and a hold
			// that ran out behind the pause menu showed the changed land through the Fold when the game went on)
			if (!mc.isPaused()) {
				heldTicks++;
			}
			if (mc.level != level) {
				end("the world changed", false);
			} else if (heldTicks > SECONDS * 20) {
				end(SECONDS + " seconds", true);
			} else if (overflow) {
				end("what waited passed its limit (" + (MEMORY >> 20) + " MiB of the game's, " + (SODIUM_MEMORY >> 20) + " MiB of Sodium's)", true);
			}
		} catch (Throwable t) {
			WorldWarp.failed("holdtick", "the terrain hold's tick failed", t);
		}
	}
}
