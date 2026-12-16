package dev.orbital.platform;

import java.nio.file.Path;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** The stand-in Platform where no loader is (the unit tests): no other mods, the working folder, packets go nowhere. */
final class NoLoader implements Platform {
	@Override
	public String name() {
		return "none";
	}

	@Override
	public boolean isModLoaded(String id) {
		return false;
	}

	@Override
	public Path configDir() {
		return Path.of("config");
	}

	@Override
	public Path gameDir() {
		return Path.of("");
	}

	@Override
	public List<Path> modPaths() {
		return List.of();
	}

	@Override
	public <T extends CustomPacketPayload> void clientbound(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {}

	@Override
	public <T extends CustomPacketPayload> void serverbound(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
			BiConsumer<T, ServerPlayer> handler) {}

	@Override
	public void send(ServerPlayer player, CustomPacketPayload payload) {}

	@Override
	public boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
		return false;
	}

	@Override
	public net.minecraft.world.item.CreativeModeTab creativeTab(net.minecraft.network.chat.Component title,
			java.util.function.Supplier<net.minecraft.world.item.ItemStack> icon, java.util.function.Supplier<java.util.List<net.minecraft.world.item.ItemStack>> items) {
		throw new UnsupportedOperationException("no creative tabs without a loader");
	}

	@Override
	public void addToCreativeTab(net.minecraft.resources.ResourceKey<net.minecraft.world.item.CreativeModeTab> tab,
			java.util.function.Supplier<java.util.List<net.minecraft.world.item.ItemStack>> items) {}
}
