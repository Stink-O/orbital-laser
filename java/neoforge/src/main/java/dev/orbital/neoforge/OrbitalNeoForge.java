package dev.orbital.neoforge;

import dev.orbital.OrbitalMod;
import dev.orbital.platform.Events;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * The mod's NeoForge entrypoint (both sides; the client's is `client.NeoClient`). The common code's content goes in through
 * NeoForge's RegisterEvent, one registry at a time; its packets through RegisterPayloadHandlersEvent; and NeoForge's game events
 * fire the common `Events`.
 */
@Mod(OrbitalMod.MOD_ID)
public final class OrbitalNeoForge {
	public OrbitalNeoForge(IEventBus modBus, ModContainer container) {
		modBus.addListener(RegisterEvent.class, e -> OrbitalMod.registerContent(e.getRegistryKey()));
		modBus.addListener(RegisterPayloadHandlersEvent.class, NeoPlatform::register);
		modBus.addListener(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent.class, NeoPlatform::buildTab);

		IEventBus game = NeoForge.EVENT_BUS;
		game.addListener(ServerTickEvent.Pre.class, e -> Events.SERVER_TICK_START.fire(l -> l.accept(e.getServer())));
		game.addListener(ServerTickEvent.Post.class, e -> Events.SERVER_TICK_END.fire(l -> l.accept(e.getServer())));
		game.addListener(ServerStoppedEvent.class, e -> Events.SERVER_STOPPED.fire(l -> l.accept(e.getServer())));
		// [forceload] the strikes ended before the world is saved; a level's chunk tickets from earlier builds looked at as it loads
		game.addListener(net.neoforged.neoforge.event.server.ServerStoppingEvent.class, e -> Events.SERVER_STOPPING.fire(l -> l.accept(e.getServer())));
		game.addListener(net.neoforged.neoforge.event.level.LevelEvent.Load.class, e -> {
			if (e.getLevel() instanceof ServerLevel level) {
				Events.LEVEL_LOAD.fire(l -> l.accept(level));
			}
		});
		// (last, and only if nobody cancelled it: the entity is then added to the level, as Fabric's ENTITY_LOAD says)
		game.addListener(EventPriority.LOWEST, EntityJoinLevelEvent.class, e -> {
			if (e.getLevel() instanceof ServerLevel level) {
				Events.ENTITY_LOAD.fire(l -> l.accept(e.getEntity(), level));
			}
		});
		game.addListener(EntityLeaveLevelEvent.class, e -> {
			if (e.getLevel() instanceof ServerLevel level) {
				Events.ENTITY_UNLOAD.fire(l -> l.accept(e.getEntity(), level));
			}
		});
		game.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> {
			if (e.getEntity() instanceof ServerPlayer p) {
				Events.PLAYER_LEFT.fire(l -> l.accept(p));
			}
		});
		game.addListener(RegisterCommandsEvent.class, e ->
			Events.COMMANDS.fire(l -> l.register(e.getDispatcher(), e.getBuildContext(), e.getCommandSelection())));

		OrbitalMod.init();
	}
}
