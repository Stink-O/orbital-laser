package dev.orbital;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * A strike waits for its effects. Each laser's passes (and its world warp's terrain shaders) are built on the client only once the
 * wheel picks it, to keep a first start's memory low (client/ShaderWarmup), and the driver takes from a second to a minute on one.
 * A strike fired straight after the pick ran ahead of that build: its land and sounds played with nothing drawn (the Convergence's
 * first frame came at its 6th second, the Sky Breaks' join pass 17 s in).
 *
 * So the firer's client says whether everything a strike of its loaded laser draws with is built ({@link Built}, sent whenever
 * that changes: client/ShaderWarmup), and a fire asked for before it is (the designator's hold, `/orbital fire`) is kept here: the
 * target picked stays, a line over the hotbar says PREPARING, and the strike starts on the tick the client says it is built.
 * `/orbital stop`, another laser loaded, the player leaving or another dimension drop a fire that waits; a new fire replaces it.
 *
 * Only the firer is waited for. Another player's client is told a laser was loaded ({@link SettingsNet.Apply} "prepare"), so it
 * builds that laser's passes ahead as well, behind its own; if it is not done when the strike starts it draws the strike from
 * when it is, as before. A client that says nothing for {@link #QUIET} ticks (none of this mod's client side answers) is not
 * waited for, and no wait is longer than {@link #MOST}.
 *
 * <p>[land first] A laser that asks for its land first (LaserSpec.landFirst: the Orrery) has its shot wait for that too: the chunks its
 * early stages touch loaded to FULL on the server ({@link StrikeLand.Early}: the tickets are made when the shot is asked for, or when the
 * Designator's charge begins at a target ({@link #prime}), nearest first, and handed to the strike as it starts). Where everything is
 * loaded already the strike starts on the same tick as before. The firer's client is told ({@code landwait}) so its LOADING shows, and
 * the wheel's STOP, another laser, leaving or another dimension drop the shot and give the tickets back. No wait for land is longer than
 * {@link #LAND_MOST}; then the strike starts as it always did (its late cuts: world/LateEdits). `-Dorbital.fire.land=off`: no wait for land.
 */
public final class FireHold {
	private FireHold() {}

	/** Client to server: whether everything a strike of `laser` (the one loaded) draws with is built on this client. */
	public record Built(String laser, boolean built) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Built> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("built"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Built> CODEC =
				StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Built::laser, ByteBufCodecs.BOOL, Built::built, Built::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** A fire that waits: where, with which laser, and for how long now. */
	private static final class Wait {
		final FarTarget.Hit hit;
		final String laser;
		final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim;
		int ticks;
		/** [land first] the land it waits for (null: none), and whether the firer's client was told it is waiting for it. */
		StrikeLand.Early early;
		boolean told;

		Wait(FarTarget.Hit hit, String laser, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim) {
			this.hit = hit;
			this.laser = laser;
			this.dim = dim;
		}
	}

	/** Ticks a client that has said nothing about the laser is waited for (3 s: its report comes within a tick or two of the pick). */
	static final int QUIET = 60;
	/** The longest any fire waits (5 minutes: the slowest pass measured takes the driver about one, cold). */
	static final int MOST = 6000;
	/** `-Dorbital.fire.wait=off`: fire at once, as before (for comparing). */
	static final boolean OFF = "off".equals(System.getProperty("orbital.fire.wait"));

	/** [land first] The longest a shot waits for its land: 20 s (measured on ungenerated land, round 16: java/docs/orrery-port/W1-land-first.md). */
	static final int LAND_MOST = 400;
	/** [land first] A primed shot (the Designator's charge) not fired within this many ticks gives its tickets back. */
	static final int PRIME_MOST = 60;
	/** `-Dorbital.fire.land=off`: no shot waits for its land, as before. */
	static final boolean LAND_OFF = "off".equals(System.getProperty("orbital.fire.land"));

	/** Whether a fire that waits says PREPARING on the action bar (off since 2026-11-29: the client's overlay says LOADING). */
	private static final boolean LINE = false;
	private static final Map<UUID, Built> SAID = new ConcurrentHashMap<>();
	private static final Map<UUID, Wait> WAITING = new ConcurrentHashMap<>();

	/** [land first] A shot's land held from the Designator's charge, before the shot: the land, and the server tick it was last aimed at. */
	private record Primed(StrikeLand.Early early, int tick) {}

	private static final Map<UUID, Primed> PRIMED = new ConcurrentHashMap<>();

	static void register() {
		dev.orbital.platform.Services.PLATFORM.serverbound(Built.TYPE, Built.CODEC, (payload, player) -> SAID.put(player.getUUID(), payload));
		dev.orbital.platform.Events.PLAYER_LEFT.register(player -> {
			SAID.remove(player.getUUID());
			end(WAITING.remove(player.getUUID()), null);
			drop(PRIMED.remove(player.getUUID()));
			STOPPED_AT.remove(player.getUUID());
		});
		dev.orbital.platform.Events.SERVER_TICK_END.register(FireHold::tick);
		// ([land first] what shots hold go with the world: nothing of them outlives a server)
		dev.orbital.platform.Events.SERVER_STOPPING.register(server -> {
			WAITING.values().forEach(w -> end(w, null));
			WAITING.clear();
			PRIMED.values().forEach(FireHold::drop);
			PRIMED.clear();
		});
	}

	/** Whether the player's client has said that `laser`'s effects are built: true, false, or null when it has not said. */
	private static Boolean said(ServerPlayer player, String laser) {
		Built b = SAID.get(player.getUUID());
		return b == null || !b.laser().equals(laser) ? null : b.built();
	}

	/**
	 * Fires the player's loaded laser at `hit`, now if their client has its effects built, else as soon as it has. True if the
	 * strike started or waits.
	 */
	public static boolean fire(ServerPlayer player, FarTarget.Hit hit) {
		if (stoppedHold(player)) {
			return true;
		}
		String laser = Settings.of(player.getUUID()).laser;
		boolean built = OFF || !Strike.isPorted(laser) || Boolean.TRUE.equals(said(player, laser));
		StrikeLand.Early early = early(player, laser, hit);
		if (built && (early == null || early.loadedAll())) {
			// (nothing to wait for: the strike starts this tick, as it always did)
			end(WAITING.remove(player.getUUID()), player, early);
			return go(player, hit, early, "");
		}
		Wait w = new Wait(hit, laser, player.level().dimension());
		w.early = early;
		// (a shot asked for again replaces the one waiting; its land goes on to this one if it is the same)
		end(WAITING.put(player.getUUID(), w), player, early);
		if (early != null) {
			// (the land is what it waits for: the firer's client says LOADING, as it does for its effects)
			told(player, w, true);
		}
		if (!built && said(player, laser) != null) {
			// (not built, by the client's own word; one that has not said yet, a tick after the pick, is given a moment first)
			dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: {} waits for its effects to be built on {}'s client", laser, player.getName().getString());
			line(player, w);
		}
		return true;
	}

	/**
	 * [land first] The Designator's charge has begun at `hit`: the land its shot will wait for is asked for now, so it is loading through
	 * the charge's 0.7 s and not only after it (called a couple of times in the charge, the target as it is aimed then; the shot takes
	 * it over, moved if the aim moved). One not fired within PRIME_MOST ticks gives its tickets back.
	 */
	public static void prime(ServerPlayer player, FarTarget.Hit hit) {
		String laser = Settings.of(player.getUUID()).laser;
		int r = landRadius(player, laser);
		if (r <= 0 || WAITING.containsKey(player.getUUID()) || stoppedHold(player)) {
			return;
		}
		ServerLevel level = (ServerLevel) player.level();
		int now = level.getServer().getTickCount();
		Primed p = PRIMED.get(player.getUUID());
		if (p != null && p.early().level == level && p.early().radius == r) {
			p.early().retarget(hit.block().getX(), hit.block().getZ());
			PRIMED.put(player.getUUID(), new Primed(p.early(), now));
			return;
		}
		drop(p);
		PRIMED.put(player.getUUID(), new Primed(new StrikeLand.Early(level, hit.block().getX(), hit.block().getZ(), r), now));
	}

	/** The blocks round its target a shot of this player's laser waits to have loaded (0: it waits for none: LaserSpec.landFirst). */
	private static int landRadius(ServerPlayer player, String laser) {
		if (LAND_OFF || !Strike.isPorted(laser)) {
			return 0;
		}
		LaserSpec spec = LaserSpec.of(laser);
		if (spec == null || spec.landFirst() <= 0 || !StrikeLand.forcedLand(spec) || !DesignatorItem.terrainWanted(player)) {
			return 0;
		}
		return spec.landFirst();
	}

	/** The land this shot waits for: the charge's (moved to the shot's target) or an earlier shot's, else new; null when it waits for none. */
	private static StrikeLand.Early early(ServerPlayer player, String laser, FarTarget.Hit hit) {
		int r = landRadius(player, laser);
		Primed p = PRIMED.remove(player.getUUID());
		Wait old = WAITING.get(player.getUUID());
		StrikeLand.Early e = p != null ? p.early() : old != null ? old.early : null;
		ServerLevel level = (ServerLevel) player.level();
		if (e != null && (r <= 0 || e.level != level || e.radius != r)) {
			e.release();
			e = null;
		}
		if (r <= 0) {
			return null;
		}
		if (e == null) {
			return new StrikeLand.Early(level, hit.block().getX(), hit.block().getZ(), r);
		}
		e.retarget(hit.block().getX(), hit.block().getZ());
		return e;
	}

	/** The strike started at `hit`, from the land `early` held (the strike adopts what it holds; the shot lets its own go after). */
	private static boolean go(ServerPlayer player, FarTarget.Hit hit, StrikeLand.Early early, String why) {
		StrikeLand.Early.handOver = early != null && early.holding() ? early : null;
		try {
			return DesignatorItem.fireNow(player, hit);
		} finally {
			StrikeLand.Early.handOver = null;
			if (early != null) {
				if (early.notLoadedAtStart > 0 || early.age > 2) {
					dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: {}'s shot waited {} s for its land: {} of {} chunks were not loaded when it was asked for, {} still not{}",
							Settings.of(player.getUUID()).laser, String.format(java.util.Locale.ROOT, "%.2f", (System.nanoTime() - early.startNs) / 1e9), early.notLoadedAtStart,
							early.total(), early.missingNow(), why);
				}
				early.release();
			}
		}
	}

	/** The firer's client told the shot is waiting for land (its LOADING shows), or no longer. */
	private static void told(ServerPlayer player, Wait w, boolean on) {
		if (player != null && w.told != on) {
			w.told = on;
			SettingsNet.apply(player, "landwait", on ? "on" : "off");
		}
	}

	/** A shot that waited is over (dropped, or fired): its land given back and its client told. */
	private static void end(Wait w, ServerPlayer player) {
		end(w, player, null);
	}

	/** As above, but the land `keep` (the next shot's, the same object as this one's when it is reused) is not given back. */
	private static void end(Wait w, ServerPlayer player, StrikeLand.Early keep) {
		if (w == null) {
			return;
		}
		if (w.early != null && w.early != keep) {
			w.early.release();
		}
		told(player, w, false);
	}

	private static void drop(Primed p) {
		if (p != null) {
			p.early().release();
		}
	}

	/**
	 * `/orbital stop`: the player's fire that waits is dropped, and [forceload] so is the fire of a hold of the Designator under way
	 * (the server counts the hold in its own ticks: on a server far behind, the 0.7 s the client showed charging can be many seconds
	 * of the server's, and the player's STOP, which the wheel shows from the client's full charge, comes first). True if there was one.
	 */
	public static boolean cancel(ServerPlayer player) {
		boolean holding = player.isUsingItem() && player.getUseItem().is(OrbitalItems.DESIGNATOR);
		STOPPED_AT.put(player.getUUID(), player.level().getServer().getTickCount());
		Wait w = WAITING.remove(player.getUUID());
		end(w, player);
		drop(PRIMED.remove(player.getUUID()));
		return w != null || holding;
	}

	/** [forceload] The server tick each player last stopped on (a hold that began before it fires nothing). */
	private static final Map<UUID, Integer> STOPPED_AT = new ConcurrentHashMap<>();

	/** Whether this fire comes from a hold of the Designator that began before the player's last stop. */
	private static boolean stoppedHold(ServerPlayer player) {
		Integer at = STOPPED_AT.get(player.getUUID());
		if (at == null || !player.isUsingItem() || !player.getUseItem().is(OrbitalItems.DESIGNATOR)) {
			return false;
		}
		int began = player.level().getServer().getTickCount() - player.getTicksUsingItem();
		if (began < at) {
			dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: {}'s hold of the Designator was stopped before it fired", player.getName().getString());
			return true;
		}
		return false;
	}

	/** Whether a fire of this player's waits (the client test's and the control channel's). */
	public static boolean waiting(UUID id) {
		return WAITING.containsKey(id);
	}

	/**
	 * The player loaded `laser`: every other player's client is told, so it builds that laser's passes too (behind its own), and
	 * is nearer ready to draw a strike it did not fire.
	 */
	static void loaded(ServerPlayer player, String laser) {
		MinecraftServer server = player.level().getServer();
		if (server == null || !Strike.isPorted(laser)) {
			return;
		}
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (p != player && dev.orbital.platform.Services.PLATFORM.canSend(p, SettingsNet.Apply.TYPE)) {
				SettingsNet.apply(p, "prepare", laser);
			}
		}
	}

	private static void tick(MinecraftServer server) {
		if (WAITING.isEmpty() && PRIMED.isEmpty()) {
			return;
		}
		int now = server.getTickCount();
		for (Iterator<Map.Entry<UUID, Primed>> it = PRIMED.entrySet().iterator(); it.hasNext();) {
			Map.Entry<UUID, Primed> e = it.next();
			ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
			Primed p = e.getValue();
			if (player == null || player.isRemoved() || player.level() != p.early().level || now - p.tick() > PRIME_MOST) {
				it.remove();
				drop(p);
			} else {
				p.early().tick();
			}
		}
		for (Iterator<Map.Entry<UUID, Wait>> it = WAITING.entrySet().iterator(); it.hasNext();) {
			Map.Entry<UUID, Wait> e = it.next();
			Wait w = e.getValue();
			ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
			if (player == null || player.isRemoved() || player.level().dimension() != w.dim
					|| !w.laser.equals(Settings.of(e.getKey()).laser)) {
				it.remove();
				end(w, player);
				continue;
			}
			w.ticks++;
			Boolean built = said(player, w.laser);
			boolean go = Boolean.TRUE.equals(built);
			String why = "";
			if (!go && built == null && w.ticks >= QUIET) {
				dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: {}'s client has not said whether {}'s effects are built: fired without waiting", player.getName().getString(), w.laser);
				go = true;
			}
			if (!go && w.ticks >= MOST) {
				OrbitalMod.LOGGER.warn("orbital: {}'s effects were not built on {}'s client after {} s: fired without them", w.laser, player.getName().getString(), MOST / 20);
				go = true;
			}
			if (go && w.early != null && !w.early.tick()) {
				// [land first] the effects are built; the land is not all loaded: on, unless it has had its 20 s
				if (w.early.age >= LAND_MOST) {
					OrbitalMod.LOGGER.warn("orbital: {}'s land was not all loaded after {} s ({} of {} chunks still not): fired without it", w.laser, LAND_MOST / 20, w.early.missingNow(), w.early.total());
					why = " (gave up waiting)";
				} else {
					go = false;
				}
			} else if (w.early != null && !go) {
				w.early.tick(); // (its tickets are being made and its chunks looked at while the effects are built)
			}
			if (go) {
				it.remove();
				if (w.ticks > 4) {
					dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: {} fired after waiting {} s for its effects and land", w.laser, String.format(java.util.Locale.ROOT, "%.1f", w.ticks / 20.0));
				}
				// (told before the strike's own announcement: the client's LOADING is gone as its picture begins)
				told(player, w, false);
				go(player, w.hit, w.early, why);
			} else if (w.ticks % 10 == 0) {
				line(player, w);
			}
		}
	}

	/** The line over the hotbar while a fire waits, in the countdown's own style: PREPARING, a dot more every half second, the laser. */
	private static void line(ServerPlayer player, Wait w) {
		if (!LINE) {
			return; // (the firer's client says LOADING itself, with the laser's icon in a turning ring: client/StatusPanel)
		}
		Laser l = Laser.byKey(w.laser);
		if (l == null) {
			return;
		}
		String text = "PREPARING " + ".".repeat(1 + (w.ticks / 10) % 3) + "  [" + l.title() + "]";
		player.sendSystemMessage(Component.literal(text).withStyle(Style.EMPTY.withColor(l.rgb() & 0xFFFFFF).withBold(true)), true);
	}
}
