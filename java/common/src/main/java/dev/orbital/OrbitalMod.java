package dev.orbital;

import dev.orbital.platform.Events;
import dev.orbital.platform.Services;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The mod's start, the same on every loader: each loader's layer (fabric's OrbitalFabric, neoforge's OrbitalNeoForge) calls
 * `registerContent` (Fabric: as it starts; NeoForge: from its registration events, one registry at a time) and then `init`, and fires
 * `platform.Events`. `init` hooks the strikes to the server's tick and stop, registers the packets (Net, SettingsNet, PackNet, FireHold,
 * DebrisNet) and hands `/orbital` to OrbitalCommands. The Rust's counterpart is lib.rs's `init` and its hooks.
 */
public final class OrbitalMod {
	public static final String MOD_ID = "orbitallaser";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private OrbitalMod() {}

	/**
	 * The sounds, the Designator, its creative tab and the strikes' chunk tickets, in that order (Fabric calls all as it starts); the
	 * sounds and the Designator each with their names from before the mod id was `orbitallaser` (OldIds).
	 */
	public static void registerContent() {
		OrbitalSounds.register();
		OldIds.registerSounds();
		OrbitalItems.register();
		OldIds.registerItems();
		OrbitalItems.registerTab();
		StrikeLand.registerTickets();
	}

	/** One registry's part of registerContent, for a loader that registers one registry at a time (NeoForge's RegisterEvent). */
	public static void registerContent(net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<?>> registry) {
		if (registry.equals(net.minecraft.core.registries.Registries.SOUND_EVENT)) {
			OrbitalSounds.register();
			OldIds.registerSounds();
		} else if (registry.equals(net.minecraft.core.registries.Registries.ITEM)) {
			OrbitalItems.register();
			OldIds.registerItems();
		} else if (registry.equals(net.minecraft.core.registries.Registries.CREATIVE_MODE_TAB)) {
			OrbitalItems.registerTab();
		} else if (registry.equals(net.minecraft.core.registries.Registries.TICKET_TYPE)) {
			StrikeLand.registerTickets();
		}
	}

	/** Everything else: the tick, the packets, the commands. */
	public static void init() {
		Events.SERVER_TICK_END.register(Strike::tickAll);
		// [forceload] the strikes ended before the world is saved (nothing of them saved, nothing left running for the next world);
		// a level's chunks force-loaded by an earlier build's strike let go as it loads; the wheel's STOP played at the tick's start
		Events.SERVER_STOPPING.register(Strike::serverStopping);
		Events.LEVEL_LOAD.register(dev.orbital.world.LegacyForceloads::levelLoaded);
		StopLatch.register();
		// (the collectors' notifications: whether the heap is short, which paces the block edits; world/HeapPressure)
		dev.orbital.world.HeapPressure.start();
		dev.orbital.world.TickClock.register(); // [stalls] the whole tick, the strikes' own work included (measuring only)
		dev.orbital.world.Collidable.register(); // [downfall-tick] the entities in a move's way, found from the few that can be bumped into
		// [spikes] the worker pool given back as the server stops, if a strike's start still held it (world/WorkerCap)
		Events.SERVER_STOPPED.register(server -> dev.orbital.world.WorkerCap.release());
		MixinAudit.registerServer(); // [compat] a server's mixin audit at its first tick

		Services.PLATFORM.serverbound(Net.SelectLaser.TYPE, Net.SelectLaser.CODEC, (payload, player) -> {
			if (Laser.byKey(payload.key()) != null) {
				if (ServerRules.laserDisabled(payload.key())) {
					// [pack] a laser the pack rules switch off is not loaded: the client is told what is
					DesignatorItem.refuse(player, Laser.byKey(payload.key()).title() + " is switched off here");
					SettingsNet.apply(player, "laser", Settings.of(player.getUUID()).laser);
					return;
				}
				if (!Season.open(payload.key(), Settings.of(player.getUUID()))) {
					DesignatorItem.refuse(player, Season.closed(Laser.byKey(payload.key())));
					SettingsNet.apply(player, "laser", Settings.of(player.getUUID()).laser);
					return;
				}
				Settings.of(player.getUUID()).laser = payload.key();
				FireHold.loaded(player, payload.key());
			}
		});
		Services.PLATFORM.serverbound(Net.SetTerrain.TYPE, Net.SetTerrain.CODEC, (payload, player) ->
			Settings.of(player.getUUID()).terrain = payload.on());
		Services.PLATFORM.clientbound(Net.OpenWheel.TYPE, Net.OpenWheel.CODEC);
		Services.PLATFORM.clientbound(Net.Shake.TYPE, Net.Shake.CODEC);
		Services.PLATFORM.clientbound(Net.StrikeFx.TYPE, Net.StrikeFx.CODEC);
		Services.PLATFORM.clientbound(Net.StrikeData.TYPE, Net.StrikeData.CODEC);
		Services.PLATFORM.clientbound(Net.StopFx.TYPE, Net.StopFx.CODEC);
		Services.PLATFORM.clientbound(Net.Flash.TYPE, Net.Flash.CODEC);
		Net.registerMore(); // (the playback agent's packets)
		SettingsNet.register();
		PackNet.register(); // [pack] the pack rules a client needs, sent as it joins and when they change
		FireHold.register(); // (a strike waits for its effects to be built on the firer's client)
		dev.orbital.debris.DebrisNet.register(); // [debris] the instanced debris' batches

		Events.COMMANDS.register(OrbitalCommands::register);
		LOGGER.info("Orbital Laser (" + loaderName() + " port) loaded: {} lasers ({})", Laser.ALL.size(),
				Laser.ALL.stream().map(Laser::title).collect(java.util.stream.Collectors.joining(", ")));
	}

	/** "Fabric" or "NeoForge": the loader this jar is for, as the log and the chat name it. */
	public static String loaderName() {
		return switch (Services.PLATFORM.name()) {
			case "neoforge" -> "NeoForge";
			case "fabric" -> "Fabric";
			default -> Services.PLATFORM.name();
		};
	}

	/** An id in the mod's namespace. */
	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
