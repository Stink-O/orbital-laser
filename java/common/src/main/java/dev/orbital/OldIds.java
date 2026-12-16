package dev.orbital;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/**
 * The ids worlds were saved with before the mod id became `orbitallaser` (b15bbc2e, 2026-12-03; it was `orbital`), made second
 * names for today's through the loader's registry aliases (Platform.alias). Without them Fabric stops such a world at its "Missing
 * content detected" screen (its saved content lists `orbital:laser_designator`), and on either loader a Designator left in an
 * inventory or a chest would load as nothing. With them the world loads as it is and the old item comes back as the Orbital
 * Override.
 *
 * The item: `orbital:laser_designator` (its name until 730b6c4e) and `orbital:orbital_override` (from then until the rename). The
 * sounds: every `orbital:KEY` of sounds.json (no sound key was ever dropped, so today's keys are every old one). The strikes' chunk
 * tickets are never saved (no persist flag), the mod's own creative tab is not made (OrbitalItems.CREATIVE_HOME), and the packets
 * and the client's resources are not registry content, so none of them needs one.
 */
public final class OldIds {
	/** The mod id before the rename. */
	public static final String OLD = "orbital";
	/** The item's old paths, each now the Orbital Override. */
	static final List<String> ITEM_PATHS = List.of("laser_designator", "orbital_override");

	private OldIds() {}

	/** One alias: `from` in the registry named `registry` (its id's path: "item", "sound_event") now finds `to`. */
	public record Alias(String registry, Identifier from, Identifier to) {}

	/** The item's aliases (to OrbitalItems' "orbital_override"). */
	public static List<Alias> items() {
		List<Alias> out = new ArrayList<>();
		for (String path : ITEM_PATHS) {
			out.add(new Alias("item", Identifier.fromNamespaceAndPath(OLD, path), OrbitalMod.id("orbital_override")));
		}
		return out;
	}

	/** The sounds' aliases, one for each of sounds.json's keys. */
	public static List<Alias> sounds(Collection<String> keys) {
		List<Alias> out = new ArrayList<>();
		for (String key : keys) {
			out.add(new Alias("sound_event", Identifier.fromNamespaceAndPath(OLD, key), OrbitalMod.id(key)));
		}
		return out;
	}

	/** The item's aliases in the item registry (after OrbitalItems.register). */
	static void registerItems() {
		add(BuiltInRegistries.ITEM, items());
	}

	/** The sounds' aliases in the sound registry (after OrbitalSounds.register). */
	static void registerSounds() {
		add(BuiltInRegistries.SOUND_EVENT, sounds(OrbitalSounds.keys()));
	}

	private static void add(Registry<?> registry, List<Alias> aliases) {
		for (Alias a : aliases) {
			dev.orbital.platform.Services.PLATFORM.alias(registry, a.from(), a.to());
		}
	}
}
