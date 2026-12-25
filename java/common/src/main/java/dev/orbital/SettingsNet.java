package dev.orbital;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * The packets for the wheel's settings that the client draws with or keeps: QUALITY, the cloud shadows and the two blast
 * choices. The commands run on the server, so they tell the player's client what changed (`Apply`); a client that joins
 * tells the server what it kept (`Sync`), so the server's Settings agree.
 */
public final class SettingsNet {
	private SettingsNet() {}

	/**
	 * Server to client: a setting changed by a command, for the client to keep (ClientState.apply). key is quality (full|fast|performance),
	 * shadow, dhdepth, hud, messages, knockback, follow (on|off), dhwarp (on|off|all), payloadsound or nukesound (main|alt), impactframes, laser (a
	 * key), terrain (on|off), approach, arrival, colour, foldpattern (an index), carryview (turn|still), worldeater
	 * (hunt|scripted), skysound (on|off), farfog (on|off|auto), farland (on|off|auto|always) and foldearly (on|off|auto), followdistance (blocks), seed (the seed held, or random), lastseed (the strike just fired's), prepare (a laser
	 * another player loaded: its passes are built on this client too, kept nowhere: FireHold.loaded), landwait (on|off: the server holds this player's shot for the land round its target to load, so the client says LOADING; kept nowhere: FireHold).
	 */
	public record Apply(String key, String value) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Apply> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("apply_setting"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Apply> CODEC =
				StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Apply::key, ByteBufCodecs.STRING_UTF8, Apply::value, Apply::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Client to server: on joining, what the client kept between sessions (`qualityLite`: QUALITY PERFORMANCE, with qualityFull false). */
	public record Sync(boolean qualityFull, boolean payloadAlt, boolean nukeAlt, boolean qualityLite) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Sync> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("sync_settings"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC = StreamCodec.composite(
				ByteBufCodecs.BOOL, Sync::qualityFull, ByteBufCodecs.BOOL, Sync::payloadAlt, ByteBufCodecs.BOOL, Sync::nukeAlt, ByteBufCodecs.BOOL, Sync::qualityLite,
				Sync::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * Client to server: the wheel set one of its choices, or the client tells a joined world what it kept: approach, arrival,
	 * colour, foldpattern, impactframes (Settings.IMPACT) as an index; hud, messages, knockback, follow, carryview (1 turn),
	 * worldeater (1 scripted), skysound (1 on) as 0 or 1; seasonal (Season.ON and Season.TODAY, added); followdistance in tenths of a block; seed (the seed held, -1 for none).
	 */
	public record SetOption(String key, int value) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<SetOption> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("set_option"));
		public static final StreamCodec<RegistryFriendlyByteBuf, SetOption> CODEC =
				StreamCodec.composite(ByteBufCodecs.STRING_UTF8, SetOption::key, ByteBufCodecs.VAR_INT, SetOption::value, SetOption::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Client to server: the wheel's flying speed, in times vanilla's (also sent on joining, so every world has it). */
	public record SetFly(float times) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<SetFly> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("set_fly"));
		public static final StreamCodec<RegistryFriendlyByteBuf, SetFly> CODEC =
				StreamCodec.composite(ByteBufCodecs.FLOAT, SetFly::times, SetFly::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * Client to server: the follow camera is over (client/FollowCam): the player put back where they stood, their view as it is
	 * (follow.rs's `tp @s X Y Z ~ ~`). Taken only within FOLLOW_BACK_MAX blocks of where they are.
	 */
	public record FollowBack(double x, double y, double z) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<FollowBack> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("follow_back"));
		public static final StreamCodec<RegistryFriendlyByteBuf, FollowBack> CODEC = StreamCodec.composite(ByteBufCodecs.DOUBLE, FollowBack::x,
				ByteBufCodecs.DOUBLE, FollowBack::y, ByteBufCodecs.DOUBLE, FollowBack::z, FollowBack::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * [multiplayer] Client to server: the wheel's STOP STRIKE, as `/orbital stop` without going through the command (the wheel needs
	 * no command, whatever a server does with /orbital): an op stops every strike, anyone else their own (OrbitalMod.stop).
	 */
	public record StopStrike() implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<StopStrike> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("stop_strike"));
		public static final StreamCodec<RegistryFriendlyByteBuf, StopStrike> CODEC = StreamCodec.unit(new StopStrike());

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** [multiplayer] Where a player stood as they fired with the follow camera on, until when a FollowBack may take them there. */
	private record Home(double x, double y, double z, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> level, long until) {}

	private static final java.util.Map<java.util.UUID, Home> HOME = new java.util.concurrent.ConcurrentHashMap<>();
	/** How far the place the client sends may be from where the server had the player as they fired (blocks: a tick or two of walking). */
	static final double HOME_SLACK = 16.0;

	/**
	 * [multiplayer] The player fired a strike `seconds` long with the follow camera on (DesignatorItem.fireNow): their FollowBack, at
	 * the strike's end or when they turn the camera off, may put them back here (within HOME_SLACK) until a minute past its end.
	 */
	static void followHome(ServerPlayer p, float seconds) {
		HOME.put(p.getUUID(), new Home(p.getX(), p.getY(), p.getZ(), p.level().dimension(),
				System.nanoTime() + (long) ((seconds + 60.0) * 1e9)));
	}

	/** How far the follow camera may take a player (its orbit out to 400 from a bomb 440 off, then backed off from the blast). */
	static final double FOLLOW_BACK_MAX = 2000.0;

	/** Vanilla's creative flying speed, which the wheel's speeds multiply. */
	public static final float VANILLA_FLY = 0.05f;
	/** The highest speed a typed one may be, and the lowest the server takes (the Rust's FLY_MAX and its 0.01 floor). */
	public static final float FLY_MAX = 1000f, FLY_MIN = 0.01f;

	/** Gives the player the flying speed `times` x vanilla's. */
	public static void setFly(ServerPlayer p, float times) {
		float m = Float.isFinite(times) ? Math.max(FLY_MIN, Math.min(FLY_MAX, times)) : 1f;
		p.getAbilities().setFlyingSpeed(VANILLA_FLY * m);
		p.onUpdateAbilities();
	}

	/** Called from OrbitalMod.init. */
	public static void register() {
		dev.orbital.platform.Services.PLATFORM.clientbound(Apply.TYPE, Apply.CODEC);
		dev.orbital.platform.Services.PLATFORM.serverbound(FollowBack.TYPE, FollowBack.CODEC, (payload, p) -> {
			double x = payload.x(), y = payload.y(), z = payload.z();
			if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || p.isSpectator()
					|| p.distanceToSqr(x, y, z) > FOLLOW_BACK_MAX * FOLLOW_BACK_MAX) {
				return;
			}
			// [multiplayer] only back to where the player stood as they fired a strike with the follow camera on, once: any other
			// FollowBack is a teleport the client asked for (on a server, a cheat), and is refused
			Home h = HOME.remove(p.getUUID());
			if (h == null || System.nanoTime() > h.until() || h.level() != p.level().dimension()
					|| (x - h.x()) * (x - h.x()) + (y - h.y()) * (y - h.y()) + (z - h.z()) * (z - h.z()) > HOME_SLACK * HOME_SLACK) {
				return;
			}
			// (the view kept: rotation relative by nothing; the motion the camera gave them taken away)
			p.connection.teleport(new net.minecraft.world.entity.PositionMoveRotation(new net.minecraft.world.phys.Vec3(x, y, z),
					net.minecraft.world.phys.Vec3.ZERO, 0f, 0f), java.util.Set.of(net.minecraft.world.entity.Relative.Y_ROT,
					net.minecraft.world.entity.Relative.X_ROT));
			p.resetFallDistance();
		});
		dev.orbital.platform.Events.PLAYER_LEFT.register(p -> HOME.remove(p.getUUID()));
		// (said over the hotbar, never in chat: the wheel's button is no command typed) [forceload] played at the start of the next tick
		// as it arrives (StopLatch), this only if that has not
		dev.orbital.platform.Services.PLATFORM.serverbound(StopStrike.TYPE, StopStrike.CODEC, (payload, p) -> StopLatch.handled(p));
		dev.orbital.platform.Services.PLATFORM.serverbound(SetOption.TYPE, SetOption.CODEC, (payload, player) -> {
			Settings.Player s = Settings.of(player.getUUID());
			int v = payload.value();
			switch (payload.key()) {
				case "approach" -> s.approach = Math.max(0, Math.min(4, v));
				case "arrival" -> s.arrival = Math.max(0, Math.min(2, v));
				case "colour" -> s.colour = Math.max(0, Math.min(5, v));
				case "hud" -> s.hud = v != 0;
				case "messages" -> s.messages = v != 0;
				case "knockback" -> s.knock = v != 0;
				case "debris" -> s.debrisInstanced = v != 0; // [debris]
				case "foldpattern" -> s.foldPattern = Math.max(0, Math.min(2, v));
				case "plasmaversion" -> s.plasmaVersion = Math.max(0, Math.min(2, v));
				case "plasmafollow" -> s.plasmaSteer = v != 0;
				case "carryview" -> s.carryTurn = v != 0;
				case "worldeater" -> s.weScripted = v != 0;
				case "skysound" -> s.skySound = v != 0;
				case "seasonal" -> {
					s.seasonal = (v & Season.ON) != 0;
					s.season = (v & Season.TODAY) != 0;
				}
				case "follow" -> s.follow = v != 0;
				case "followdistance" -> s.followDistance = Math.max(Settings.FOLLOW_MIN, Math.min(Settings.FOLLOW_MAX, v / 10.0));
				case "impactframes" -> s.impact = Settings.IMPACT[Math.max(0, Math.min(3, v))];
				case "lastseed" -> s.lastSeed = v >= Settings.SEED_MIN && v <= Settings.SEED_MAX ? v : s.lastSeed;
				case "seed" -> s.seedLock = v >= Settings.SEED_MIN && v <= Settings.SEED_MAX ? v : -1;
				default -> {
				}
			}
		});
		dev.orbital.platform.Services.PLATFORM.serverbound(SetFly.TYPE, SetFly.CODEC, (payload, player) -> {
			// (the wheel's FLY SPEED row: ops only on a server, as /orbital flyspeed; refused without a word, the row is greyed out)
			if (ServerRules.mayFlySpeed(player)) {
				setFly(player, payload.times());
			}
		});
		dev.orbital.platform.Events.SERVER_TICK_END.register(SettingsNet::tellFly);
		dev.orbital.platform.Events.PLAYER_LEFT.register(p -> FLY_TOLD.remove(p.getUUID()));
		dev.orbital.platform.Events.SERVER_STOPPED.register(server -> FLY_TOLD.clear());
		dev.orbital.platform.Services.PLATFORM.serverbound(Sync.TYPE, Sync.CODEC, (payload, player) -> {
			Settings.Player s = Settings.of(player.getUUID());
			s.quality = payload.qualityFull();
			s.lite = !s.quality && payload.qualityLite();
			s.payloadAlt = payload.payloadAlt();
			s.nukeAlt = payload.nukeAlt();
		});
	}

	/** What each player's client was last told of their FLY SPEED row (`flyspeedok`): whether they may use it. */
	private static final java.util.Map<java.util.UUID, Boolean> FLY_TOLD = new java.util.concurrent.ConcurrentHashMap<>();

	/**
	 * Once a second: tells each player's client whether the wheel's FLY SPEED row is theirs to use (ServerRules.mayFlySpeed), when
	 * it is first known and whenever it changes (an /op or /deop), so the wheel greys it out for those who may not.
	 */
	private static void tellFly(net.minecraft.server.MinecraftServer server) {
		if (server.getTickCount() % 20 != 0) {
			return;
		}
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			boolean may = ServerRules.mayFlySpeed(p);
			Boolean was = FLY_TOLD.put(p.getUUID(), may);
			if (was == null || was != may) {
				apply(p, "flyspeedok", may ? "on" : "off");
			}
		}
	}

	/** Tells the player's client a setting changed. */
	public static void apply(ServerPlayer p, String key, String value) {
		dev.orbital.platform.Services.PLATFORM.send(p, new Apply(key, value));
	}
}
