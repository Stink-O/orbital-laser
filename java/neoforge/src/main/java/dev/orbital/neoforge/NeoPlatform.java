package dev.orbital.neoforge;

import dev.orbital.OrbitalMod;
import dev.orbital.platform.Platform;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The common code's Platform on NeoForge: FML's mod list and paths, and NeoForge's payloads. A packet is declared as the mod is
 * built (OrbitalMod.init, in the mod's constructor) and registered with NeoForge when it asks (`register`, its
 * RegisterPayloadHandlersEvent); the client's handlers go in through NeoForge's client event (`client.NeoClientPlatform`).
 */
public final class NeoPlatform implements Platform {
	/** The packets declared, registered with NeoForge in its registration event. */
	private static final List<Consumer<PayloadRegistrar>> PAYLOADS = new ArrayList<>();
	private static boolean registered;

	@Override
	public String name() {
		return "neoforge";
	}

	@Override
	public boolean isModLoaded(String id) {
		ModList list = ModList.get();
		return list != null && list.isLoaded(id);
	}

	@Override
	public boolean isDevelopment() {
		return !net.neoforged.fml.loading.FMLEnvironment.isProduction();
	}

	@Override
	public Path configDir() {
		return FMLPaths.CONFIGDIR.get();
	}

	@Override
	public Path gameDir() {
		return FMLPaths.GAMEDIR.get();
	}

	@Override
	public List<Path> modPaths() {
		return List.copyOf(ModList.get().getModFileById(OrbitalMod.MOD_ID).getFile().getContents().getContentRoots());
	}

	@Override
	public <T extends CustomPacketPayload> void clientbound(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
		declare(r -> r.playToClient(type, codec));
	}

	@Override
	public <T extends CustomPacketPayload> void serverbound(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
			BiConsumer<T, ServerPlayer> handler) {
		declare(r -> r.playToServer(type, codec, (payload, context) -> {
			if (context.player() instanceof ServerPlayer p) {
				handler.accept(payload, p);
			}
		}));
	}

	private static synchronized void declare(Consumer<PayloadRegistrar> r) {
		if (registered) {
			OrbitalMod.LOGGER.error("orbital: a packet was declared after NeoForge's payload registration: it is left out", new IllegalStateException());
			return;
		}
		PAYLOADS.add(r);
	}

	/** NeoForge's RegisterPayloadHandlersEvent: every packet declared. Optional, so a client without the mod can still join (as on Fabric). */
	static synchronized void register(RegisterPayloadHandlersEvent event) {
		PayloadRegistrar r = event.registrar("1").optional();
		for (Consumer<PayloadRegistrar> p : PAYLOADS) {
			p.accept(r);
		}
		registered = true;
	}

	@Override
	public void send(ServerPlayer player, CustomPacketPayload payload) {
		// (a client without the mod is sent nothing: NeoForge refuses a payload the other side has no channel for)
		if (player.connection != null && player.connection.hasChannel(payload)) {
			PacketDistributor.sendToPlayer(player, payload);
		}
	}

	@Override
	public boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
		return player.connection != null && player.connection.hasChannel(type);
	}

	@Override
	public net.minecraft.world.item.CreativeModeTab creativeTab(net.minecraft.network.chat.Component title,
			java.util.function.Supplier<net.minecraft.world.item.ItemStack> icon, java.util.function.Supplier<java.util.List<net.minecraft.world.item.ItemStack>> items) {
		return net.minecraft.world.item.CreativeModeTab.builder().title(title).icon(icon).displayItems((params, out) -> out.acceptAll(items.get())).build();
	}

	/** What goes into existing creative tabs (addToCreativeTab), put in by `buildTab` as NeoForge builds each tab. */
	private static final List<java.util.Map.Entry<net.minecraft.resources.ResourceKey<net.minecraft.world.item.CreativeModeTab>,
			java.util.function.Supplier<List<net.minecraft.world.item.ItemStack>>>> TAB_ITEMS = new java.util.concurrent.CopyOnWriteArrayList<>();

	@Override
	public void addToCreativeTab(net.minecraft.resources.ResourceKey<net.minecraft.world.item.CreativeModeTab> tab,
			java.util.function.Supplier<List<net.minecraft.world.item.ItemStack>> items) {
		TAB_ITEMS.add(java.util.Map.entry(tab, items));
	}

	/** NeoForge's BuildCreativeModeTabContentsEvent (OrbitalNeoForge). */
	static void buildTab(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent e) {
		for (var entry : TAB_ITEMS) {
			if (entry.getKey().equals(e.getTabKey())) {
				for (net.minecraft.world.item.ItemStack stack : entry.getValue().get()) {
					e.accept(stack, net.minecraft.world.item.CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
				}
			}
		}
	}

	@Override
	public void alias(net.minecraft.core.Registry<?> registry, net.minecraft.resources.Identifier from, net.minecraft.resources.Identifier to) {
		registry.addAlias(from, to); // (NeoForge's IRegistryExtension: lookups of `from` resolve to `to` when `from` is not there)
	}
}
