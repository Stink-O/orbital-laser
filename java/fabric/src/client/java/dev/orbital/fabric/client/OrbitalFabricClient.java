package dev.orbital.fabric.client;

import dev.orbital.client.OrbitalClient;
import dev.orbital.client.platform.ClientEvents;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;

/** The mod's Fabric client entrypoint: each common client listener goes to its Fabric API event as it is added (`Hook.forward`). */
public final class OrbitalFabricClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientEvents.TICK_START.forward(l -> ClientTickEvents.START_CLIENT_TICK.register(l::accept));
		ClientEvents.TICK_END.forward(l -> ClientTickEvents.END_CLIENT_TICK.register(l::accept));
		ClientEvents.JOIN.forward(l -> ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> l.accept(mc)));
		ClientEvents.DISCONNECT.forward(l -> ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> l.accept(mc)));
		ClientEvents.LEVEL_END_MAIN.forward(l -> LevelRenderEvents.END_MAIN.register(ctx -> l.accept(ctx.gameRenderer(), ctx.levelState())));
		ClientEvents.USE_ITEM.forward(l -> UseItemCallback.EVENT.register(l::use));
		ClientEvents.HUD_FIRST.forward(l -> HudElementRegistry.addFirst(l.id(), l.draw()::draw));
		ClientEvents.HUD_LAST.forward(l -> HudElementRegistry.addLast(l.id(), l.draw()::draw));
		OrbitalClient.init();
	}
}
