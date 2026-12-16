package dev.orbital;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

/** The mod's one item, the Orbital Override (`orbitallaser:orbital_override`), and its place in the creative inventory. */
public final class OrbitalItems {
	/** The Orbital Override: set by `register`, the class keeps its old name (`DesignatorItem`). */
	public static Item DESIGNATOR;
	/** The mod's own creative inventory tab ("Orbital Laser"), made only when CREATIVE_HOME is it. */
	public static final ResourceKey<CreativeModeTab> TAB = ResourceKey.create(Registries.CREATIVE_MODE_TAB, OrbitalMod.id("orbital"));
	/** Vanilla's Tools & Utilities tab (its key is private in the game's code; the loaders open it, common code names it by id). */
	static final ResourceKey<CreativeModeTab> TOOLS_AND_UTILITIES =
			ResourceKey.create(Registries.CREATIVE_MODE_TAB, net.minecraft.resources.Identifier.withDefaultNamespace("tools_and_utilities"));
	/**
	 * Where the mod's items show in the creative inventory: the end of vanilla's Tools & Utilities (one item needs no tab of its
	 * own), or TAB, a tab of the mod's own ("Orbital Laser", as Create's and AE2's, worth it with many items). The one line to change.
	 */
	public static final ResourceKey<CreativeModeTab> CREATIVE_HOME = TOOLS_AND_UTILITIES;

	private OrbitalItems() {}

	/** Puts the items in the item registry (OrbitalMod.registerContent: on NeoForge from its item RegisterEvent). */
	public static void register() {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, OrbitalMod.id("orbital_override"));
		// (an item's properties carry its own key since 1.21.2: its default name and model are found from it)
		Item.Properties overrideProps = new Item.Properties().setId(key).stacksTo(1).rarity(Rarity.EPIC);
		DESIGNATOR = Registry.register(BuiltInRegistries.ITEM, key, new DesignatorItem(overrideProps));
	}

	/** The mod's items in the creative inventory, in order. */
	private static java.util.List<ItemStack> creativeItems() {
		return java.util.List.of(new ItemStack(DESIGNATOR));
	}

	/**
	 * The items' place in the creative inventory (after the items: OrbitalMod.registerContent), through the loader's layer: the
	 * mod's own tab (Platform.creativeTab, placed among the tabs as each loader places other mods'; its icon the Orbital Override), or
	 * the end of a vanilla tab (Platform.addToCreativeTab), as CREATIVE_HOME says.
	 */
	public static void registerTab() {
		var platform = dev.orbital.platform.Services.PLATFORM;
		if (CREATIVE_HOME.equals(TAB)) {
			CreativeModeTab tab = platform.creativeTab(Component.translatable("itemGroup.orbitallaser.orbital"), () -> new ItemStack(DESIGNATOR),
					OrbitalItems::creativeItems);
			Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, TAB, tab);
		} else {
			platform.addToCreativeTab(CREATIVE_HOME, OrbitalItems::creativeItems);
		}
	}
}
