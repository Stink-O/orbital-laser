package dev.orbital.client;

import dev.orbital.PackNet;
import dev.orbital.client.platform.ClientEvents;
import dev.orbital.client.platform.ClientPlatform;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * [pack] The pack rules of the world or server the client is in (`config/orbital-server.properties` on its side: ServerRules), as
 * the server sent them (PackNet.Rules: as the client joins and whenever they change). For the wheel: a laser switched off can't
 * be loaded or fired there (the server refuses it whatever the client does). Cleared on leaving; nothing is switched off before a
 * server has said so, or on a server without the mod.
 */
public final class PackRules {
	private PackRules() {}

	private static volatile Set<String> disabled = Set.of();
	/** The lasers that may change the land, or null for every one. */
	private static volatile Set<String> terrain;
	private static volatile int maxPerPlayer, maxTotal;
	private static volatile boolean killMobs = true;

	/** Whether the laser `laserKey` (Laser.key) is switched off here: it can't be loaded or fired. */
	public static boolean disabled(String laserKey) {
		return disabled.contains(laserKey);
	}

	/** The keys of the lasers switched off here (none: empty). */
	public static Set<String> disabled() {
		return disabled;
	}

	/** Whether strikes of `laserKey` may change the land here (terrain.lasers); any other's are light and sound only. */
	public static boolean terrain(String laserKey) {
		Set<String> t = terrain;
		return t == null || t.contains(laserKey);
	}

	/** How many strikes a player may have playing at once here (0: no cap). */
	public static int maxPerPlayer() {
		return maxPerPlayer;
	}

	/** How many strikes may play at once here in all (0: no cap). */
	public static int maxTotal() {
		return maxTotal;
	}

	/** Whether strikes kill mobs here (kill_mobs). */
	public static boolean killMobs() {
		return killMobs;
	}

	static void register() {
		ClientPlatform.CLIENT.receive(PackNet.Rules.TYPE, PackRules::take);
		ClientEvents.DISCONNECT.register(mc -> clear());
	}

	private static void take(PackNet.Rules r) {
		disabled = Collections.unmodifiableSet(new LinkedHashSet<>(r.disabled()));
		terrain = r.terrainAll() ? null : Collections.unmodifiableSet(new LinkedHashSet<>(r.terrain()));
		maxPerPlayer = r.maxPerPlayer();
		maxTotal = r.maxTotal();
		killMobs = r.killMobs();
	}

	private static void clear() {
		disabled = Set.of();
		terrain = null;
		maxPerPlayer = 0;
		maxTotal = 0;
		killMobs = true;
	}
}
