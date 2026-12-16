package dev.orbital;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * [pack] The pack rules a client needs (ServerRules; config/orbital-server.properties), sent to each player as they join and
 * again whenever the rules change (`/reload`), so the wheel can grey out what is off. The client keeps them in
 * client/PackRules. What a client is told decides nothing: the server refuses on its own.
 */
public final class PackNet {
	private PackNet() {}

	/**
	 * Server to client: the lasers switched off (lasers.disabled); the lasers that may change the land (terrain.lasers; `terrainAll`
	 * when every one may, the list then empty); the strike caps (0: none) and whether strikes kill mobs.
	 */
	public record Rules(List<String> disabled, boolean terrainAll, List<String> terrain, int maxPerPlayer, int maxTotal, boolean killMobs)
			implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Rules> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("pack_rules"));
		private static final StreamCodec<io.netty.buffer.ByteBuf, List<String>> KEYS = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(64));
		public static final StreamCodec<RegistryFriendlyByteBuf, Rules> CODEC = StreamCodec.composite(
				KEYS, Rules::disabled, ByteBufCodecs.BOOL, Rules::terrainAll, KEYS, Rules::terrain,
				ByteBufCodecs.VAR_INT, Rules::maxPerPlayer, ByteBufCodecs.VAR_INT, Rules::maxTotal, ByteBufCodecs.BOOL, Rules::killMobs,
				Rules::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** The rules as they are now. */
	static Rules now() {
		var t = ServerRules.terrainLasers();
		return new Rules(List.copyOf(ServerRules.disabledLasers()), t == null, t == null ? List.of() : List.copyOf(t),
				ServerRules.maxPerPlayer(), ServerRules.maxTotal(), ServerRules.killMobs());
	}

	/** Which version of the rules (ServerRules.version) each player's client was last sent. */
	private static final Map<UUID, Integer> TOLD = new ConcurrentHashMap<>();

	/** Called from OrbitalMod.init. */
	static void register() {
		dev.orbital.platform.Services.PLATFORM.clientbound(Rules.TYPE, Rules.CODEC);
		dev.orbital.platform.Events.SERVER_TICK_END.register(PackNet::tell);
		dev.orbital.platform.Events.PLAYER_LEFT.register(p -> TOLD.remove(p.getUUID()));
		dev.orbital.platform.Events.SERVER_STOPPED.register(server -> TOLD.clear());
	}

	/**
	 * Twice a second: each player whose client takes the packet (it has the mod; on joining it may take a tick or two to say so) and
	 * was not sent these rules yet is sent them: a player who just joined, or everyone after a `/reload` changed them.
	 */
	private static void tell(MinecraftServer server) {
		if (server.getTickCount() % 10 != 0) {
			return;
		}
		int v = ServerRules.version();
		Rules rules = null;
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			Integer was = TOLD.get(p.getUUID());
			if (was != null && was == v) {
				continue;
			}
			if (!dev.orbital.platform.Services.PLATFORM.canSend(p, Rules.TYPE)) {
				continue;
			}
			if (rules == null) {
				rules = now();
			}
			dev.orbital.platform.Services.PLATFORM.send(p, rules);
			TOLD.put(p.getUUID(), v);
		}
	}
}
