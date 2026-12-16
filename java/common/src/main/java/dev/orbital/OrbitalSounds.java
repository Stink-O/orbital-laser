package dev.orbital;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/**
 * The mod's sound events: one for every key of `assets/orbitallaser/sounds.json` (the Horizon version's own list of sounds), so
 * that `orbitallaser:charge` and the rest can be played by commands, packets and the client alike. Each is a variable-range
 * event: how far it carries follows the volume it is played at, as Horizon's sounds do.
 */
public final class OrbitalSounds {
	private static final String LIST = "/assets/orbitallaser/sounds.json";

	/** The game's own sounds that the plans play through `playsound`, which `/orbital stop` cuts along with the mod's. */
	private static final List<String> VANILLA_USED = List.of("minecraft:entity.generic.explode", "minecraft:entity.lightning_bolt.thunder",
			"minecraft:block.portal.trigger", "minecraft:entity.warden.sonic_boom", "minecraft:block.end_portal.spawn",
			"minecraft:block.beacon.deactivate");

	private static final Map<String, SoundEvent> BY_KEY = new HashMap<>();

	private OrbitalSounds() {}

	/** Puts every sound of the list in the sound event registry (OrbitalMod.registerContent: on NeoForge from its RegisterEvent). */
	public static void register() {
		for (String key : listedKeys()) {
			Identifier id = OrbitalMod.id(key);
			BY_KEY.put(key, Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id)));
		}
	}

	/** The keys of sounds.json, in the file's order. The mod can't start without it, so a missing or broken list stops it. */
	private static Set<String> listedKeys() {
		try (InputStream in = OrbitalSounds.class.getResourceAsStream(LIST)) {
			if (in == null) {
				throw new IllegalStateException(LIST + " is missing from the mod's jar");
			}
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().keySet();
		} catch (IOException | RuntimeException e) {
			throw new IllegalStateException("could not read the mod's " + LIST, e);
		}
	}

	/** Every sound `/orbital stop` stops for each player (Strike.stopAll): all of the mod's, and the game's own the plans use. */
	public static List<String> cutOnStop() {
		List<String> ids = new ArrayList<>(BY_KEY.size() + VANILLA_USED.size());
		for (String key : BY_KEY.keySet()) {
			ids.add(OrbitalMod.id(key).toString());
		}
		ids.addAll(VANILLA_USED);
		return ids;
	}

	/** The keys of sounds.json, each a sound event (after register). */
	public static Set<String> keys() {
		return Collections.unmodifiableSet(BY_KEY.keySet());
	}

	/** The sound event for a key of sounds.json (`charge`, `nuke.blast`, ...), or null for none. */
	public static SoundEvent get(String key) {
		return BY_KEY.get(key);
	}
}
