package dev.orbital.fabric;

import dev.orbital.OrbitalMod;
import dev.orbital.platform.Events;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

/**
 * The mod's Fabric entrypoint. Each common listener is handed to its Fabric API event as the common code adds it (`Hook.forward`),
 * so Fabric sees the same listeners, registered at the same moments, as when the common code called Fabric API itself.
 */
public final class OrbitalFabric implements ModInitializer {
	@Override
	public void onInitialize() {
		Events.SERVER_TICK_START.forward(l -> ServerTickEvents.START_SERVER_TICK.register(l::accept));
		Events.SERVER_TICK_END.forward(l -> ServerTickEvents.END_SERVER_TICK.register(l::accept));
		Events.SERVER_STOPPED.forward(l -> ServerLifecycleEvents.SERVER_STOPPED.register(l::accept));
		Events.SERVER_STOPPING.forward(l -> ServerLifecycleEvents.SERVER_STOPPING.register(l::accept)); // [forceload]
		Events.LEVEL_LOAD.forward(l -> net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents.LOAD.register((server, level) -> l.accept(level))); // [forceload]
		Events.ENTITY_LOAD.forward(l -> ServerEntityEvents.ENTITY_LOAD.register(l::accept));
		Events.ENTITY_UNLOAD.forward(l -> ServerEntityEvents.ENTITY_UNLOAD.register(l::accept));
		Events.PLAYER_LEFT.forward(l -> ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> l.accept(handler.player)));
		Events.COMMANDS.forward(l -> CommandRegistrationCallback.EVENT.register(l::register));
		OrbitalMod.registerContent();
		OrbitalMod.init();
	}
}
