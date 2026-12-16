package dev.orbital.platform;

import java.nio.file.Path;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * What the mod needs from its loader (Fabric or NeoForge) on both sides: whether another mod is loaded, the game's folders, and
 * the mod's packets. Each loader's layer has one (`dev.orbital.fabric.FabricPlatform`, `dev.orbital.neoforge.NeoPlatform`),
 * found by `Services`. The events the mod listens to are `Events` (and the client's `ClientEvents`): the loader's layer fires
 * them.
 */
public interface Platform {
	/** "fabric" or "neoforge" (or "none" in the unit tests). */
	String name();

	boolean isModLoaded(String id);

	/** A development run (Loom's or ModDevGradle's), not a released jar in a player's game: the mod's detailed log is on by default. */
	default boolean isDevelopment() {
		return false;
	}

	/** The game's config folder. */
	Path configDir();

	/** The game folder (the one the game started in). */
	Path gameDir();

	/** Where the mod's own classes and resources are: its jar, or (in a development run) its output folders. */
	List<Path> modPaths();

	/** A packet the server sends to clients. Registered as the mod starts (on NeoForge: kept until its registration event). */
	<T extends CustomPacketPayload> void clientbound(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec);

	/** A packet a client sends to the server, and what the server does with it (on the server thread). */
	<T extends CustomPacketPayload> void serverbound(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
			BiConsumer<T, ServerPlayer> handler);

	void send(ServerPlayer player, CustomPacketPayload payload);

	/** Whether the player's client takes packets of this type (it has the mod). */
	boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type);

	/**
	 * A creative inventory tab of the mod's own, made as the loader wants one made (Fabric: FabricCreativeModeTab.builder, which
	 * pages it among the other mods' tabs; NeoForge: CreativeModeTab.builder(), which NeoForge sorts after vanilla's). Built here
	 * rather than in common code: vanilla's tab contents (CreativeModeTab.Output) are protected, and each loader opens them.
	 */
	net.minecraft.world.item.CreativeModeTab creativeTab(net.minecraft.network.chat.Component title,
			java.util.function.Supplier<net.minecraft.world.item.ItemStack> icon, java.util.function.Supplier<java.util.List<net.minecraft.world.item.ItemStack>> items);

	/**
	 * Makes `from` a second name for `to` in `registry` (OldIds: the ids worlds saved before the mod id became `orbitallaser`), as
	 * the loader does it: Fabric API's FabricRegistry.addAlias, NeoForge's IRegistryExtension.addAlias. A lookup of `from` (an item
	 * in a saved inventory, Fabric's check of a world's saved content as it loads) finds `to`. Called while `registry` takes the
	 * mod's content (OrbitalMod.registerContent). None in the unit tests.
	 */
	default void alias(net.minecraft.core.Registry<?> registry, net.minecraft.resources.Identifier from, net.minecraft.resources.Identifier to) {}

	/** Adds `items` at the end of an existing creative tab (a vanilla one), as the loader does it (OrbitalItems.CREATIVE_HOME). */
	void addToCreativeTab(net.minecraft.resources.ResourceKey<net.minecraft.world.item.CreativeModeTab> tab,
			java.util.function.Supplier<java.util.List<net.minecraft.world.item.ItemStack>> items);
}
