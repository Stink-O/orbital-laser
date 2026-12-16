package dev.orbital;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * [forceload] The wheel's STOP STRIKE handled at the start of the next server tick, before the strikes' work, however far behind
 * the server is.
 *
 * The mod's packets reach their handlers through the server's task queue (Fabric's and NeoForge's play payloads: `server.execute`),
 * and a server that is behind runs a task only once it is three ticks old (MinecraftServer.shouldRun). On a tester's Mac 20 to 50 s
 * behind, a tick took seconds, so a stop waited several of them while the strike went on (and with no button at all until the
 * strike's announcement came: client/ClientState). So the stop is also seen as it arrives, on the network thread
 * (mixin.StopPayloadMixin: only noted there), and played at the start of the next tick (Events.SERVER_TICK_START, after the
 * game's own packets, before Strike.tickAll). The handler that comes later through the queue then only says nothing more.
 */
public final class StopLatch {
	private StopLatch() {}

	/** The players whose stop has arrived and not been played yet (from the network thread). */
	private static final ArrayDeque<ServerPlayer> ASKED = new ArrayDeque<>();
	/** Stops played early whose queued handler has yet to come (server thread). */
	private static final Map<UUID, Integer> EARLY = new HashMap<>();
	/** `-Dorbital.stop.early=off`: stops only through the queue, as before (to compare). */
	static final boolean OFF = "off".equals(System.getProperty("orbital.stop.early"));
	/** When the last early stop was played (System.nanoTime) and the server tick it was played on: for the slow-server test. */
	public static volatile long lastNanos;
	public static volatile int lastTick = -1;

	/** A stop arrived from `p` (the network thread; and the slow-server game test). */
	public static void arrived(ServerPlayer p) {
		if (OFF) {
			return;
		}
		synchronized (ASKED) {
			ASKED.add(p);
		}
	}

	static void register() {
		dev.orbital.platform.Events.SERVER_TICK_START.register(StopLatch::tick);
		dev.orbital.platform.Events.SERVER_STOPPED.register(s -> {
			synchronized (ASKED) {
				ASKED.clear();
			}
			EARLY.clear();
		});
	}

	private static void tick(MinecraftServer server) {
		ServerPlayer asked;
		while ((asked = next()) != null) {
			// (the player as the server has them now: one who respawned since is another object)
			ServerPlayer p = server.getPlayerList().getPlayer(asked.getUUID());
			if (p == null) {
				p = asked;
			}
			if (p.isRemoved() && p == asked) {
				continue;
			}
			EARLY.merge(p.getUUID(), 1, Integer::sum);
			lastNanos = System.nanoTime();
			lastTick = server.getTickCount();
			say(p, OrbitalCommands.stop(server, p));
		}
	}

	private static ServerPlayer next() {
		synchronized (ASKED) {
			return ASKED.poll();
		}
	}

	/**
	 * The stop's handler through the queue (SettingsNet.StopStrike): plays it now unless the tick's start already did. A stop that
	 * arrived but has not been played early yet is taken out of the waiting ones and played here instead.
	 */
	public static void handled(ServerPlayer p) {
		UUID id = p.getUUID();
		synchronized (ASKED) {
			for (java.util.Iterator<ServerPlayer> it = ASKED.iterator(); it.hasNext();) {
				if (it.next().getUUID().equals(id)) {
					it.remove();
					say(p, OrbitalCommands.stop(p.level().getServer(), p));
					return;
				}
			}
		}
		Integer n = EARLY.get(id);
		if (n != null) {
			if (n <= 1) {
				EARLY.remove(id);
			} else {
				EARLY.put(id, n - 1);
			}
			return;
		}
		say(p, OrbitalCommands.stop(p.level().getServer(), p));
	}

	/** Said over the hotbar, never in chat: the wheel's button is no command typed. */
	private static void say(ServerPlayer p, String failed) {
		p.sendSystemMessage(Component.literal(failed != null ? failed : "Strike stopped").withStyle(net.minecraft.ChatFormatting.GRAY), true);
	}
}
