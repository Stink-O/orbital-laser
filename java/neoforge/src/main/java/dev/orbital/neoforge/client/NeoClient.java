package dev.orbital.neoforge.client;

import dev.orbital.OrbitalMod;
import dev.orbital.client.OrbitalClient;
import dev.orbital.client.wheel.WheelScreen;
import dev.orbital.client.platform.ClientEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.InteractionResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * The mod's NeoForge client entrypoint: NeoForge's client events fire the common `ClientEvents`, its registration events take the
 * key, the packets' handlers and the layers over the game, and the Mods list's Config button opens the wheel (its settings).
 */
@Mod(value = OrbitalMod.MOD_ID, dist = Dist.CLIENT)
public final class NeoClient {
	public NeoClient(IEventBus modBus, ModContainer container) {
		modBus.addListener(RegisterClientPayloadHandlersEvent.class, NeoClientPlatform::registerReceivers);
		modBus.addListener(RegisterKeyMappingsEvent.class, NeoClientPlatform::registerKeys);
		modBus.addListener(RegisterGuiLayersEvent.class, e -> {
			ClientEvents.HUD_FIRST.fire(l -> e.registerBelowAll(l.id(), l.draw()::draw));
			ClientEvents.HUD_LAST.fire(l -> e.registerAboveAll(l.id(), l.draw()::draw));
		});

		IEventBus game = NeoForge.EVENT_BUS;
		game.addListener(ClientTickEvent.Pre.class, e -> ClientEvents.TICK_START.fire(l -> l.accept(Minecraft.getInstance())));
		game.addListener(ClientTickEvent.Post.class, e -> ClientEvents.TICK_END.fire(l -> l.accept(Minecraft.getInstance())));
		game.addListener(ClientPlayerNetworkEvent.LoggingIn.class, e -> ClientEvents.JOIN.fire(l -> l.accept(Minecraft.getInstance())));
		game.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> ClientEvents.DISCONNECT.fire(l -> l.accept(Minecraft.getInstance())));
		// (ClientEvents.LEVEL_END_MAIN, the end of the level's main pass, is fired by mixin.LevelRendererEndMainMixin)
		game.addListener(PlayerInteractEvent.RightClickItem.class, e -> {
			InteractionResult r = ClientEvents.useItem(e.getEntity(), e.getLevel(), e.getHand());
			if (r != InteractionResult.PASS) {
				e.setCancellationResult(r);
				e.setCanceled(true);
			}
		});

		// the Mods list's Config button: the wheel, where every setting is, in a world; a note outside one
		container.registerExtensionPoint(IConfigScreenFactory.class, (IConfigScreenFactory) (mod, parent) -> settings(parent));

		OrbitalClient.init();
	}

	private static Screen settings(Screen parent) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null && mc.player != null) {
			return new WheelScreen();
		}
		return new NotInWorld(parent);
	}
}
