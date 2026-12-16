package dev.orbital.fabric;

import dev.orbital.OrbitalMod;
import dev.orbital.platform.Platform;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** The common code's Platform on Fabric: Fabric Loader and Fabric API's networking. */
public final class FabricPlatform implements Platform {
	@Override
	public String name() {
		return "fabric";
	}

	@Override
	public boolean isModLoaded(String id) {
		return FabricLoader.getInstance().isModLoaded(id);
	}

	@Override
	public boolean isDevelopment() {
		return FabricLoader.getInstance().isDevelopmentEnvironment();
	}

	@Override
	public Path configDir() {
		return FabricLoader.getInstance().getConfigDir();
	}

	@Override
	public Path gameDir() {
		return FabricLoader.getInstance().getGameDir();
	}

	@Override
	public List<Path> modPaths() {
		return FabricLoader.getInstance().getModContainer(OrbitalMod.MOD_ID).orElseThrow().getOrigin().getPaths();
	}

	@Override
	public <T extends CustomPacketPayload> void clientbound(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
		PayloadTypeRegistry.clientboundPlay().register(type, codec);
	}

	@Override
	public <T extends CustomPacketPayload> void serverbound(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
			BiConsumer<T, ServerPlayer> handler) {
		PayloadTypeRegistry.serverboundPlay().register(type, codec);
		ServerPlayNetworking.registerGlobalReceiver(type, (payload, context) -> handler.accept(payload, context.player()));
	}

	@Override
	public void send(ServerPlayer player, CustomPacketPayload payload) {
		// (a client without the mod is sent nothing, as on NeoForge: Fabric API would send it anyway, the strike's tables up to
		// half a megabyte a packet, for the client to throw away)
		if (ServerPlayNetworking.canSend(player, payload.type())) {
			ServerPlayNetworking.send(player, payload);
		}
	}

	@Override
	public boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
		return ServerPlayNetworking.canSend(player, type);
	}

	@Override
	public net.minecraft.world.item.CreativeModeTab creativeTab(net.minecraft.network.chat.Component title,
			java.util.function.Supplier<net.minecraft.world.item.ItemStack> icon, java.util.function.Supplier<java.util.List<net.minecraft.world.item.ItemStack>> items) {
		return net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab.builder().title(title).icon(icon).displayItems((params, out) -> out.acceptAll(items.get())).build();
	}

	@Override
	public void addToCreativeTab(net.minecraft.resources.ResourceKey<net.minecraft.world.item.CreativeModeTab> tab,
			java.util.function.Supplier<java.util.List<net.minecraft.world.item.ItemStack>> items) {
		net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(tab).register(out -> {
			for (net.minecraft.world.item.ItemStack stack : items.get()) {
				out.accept(stack, net.minecraft.world.item.CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
			}
		});
	}

	@Override
	public void alias(net.minecraft.core.Registry<?> registry, net.minecraft.resources.Identifier from, net.minecraft.resources.Identifier to) {
		// (Fabric API's registry sync gives every MappedRegistry this interface; its check of a world's saved content, the "Missing
		// content detected" screen, asks containsKey, which takes the alias)
		((net.fabricmc.fabric.api.event.registry.FabricRegistry) registry).addAlias(from, to);
	}
}
