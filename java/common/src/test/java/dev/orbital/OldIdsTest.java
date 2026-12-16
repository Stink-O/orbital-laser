package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/**
 * The names worlds were saved with before the mod id became `orbitallaser` (OldIds) all lead to today's: the old Designator's two
 * item ids to the Orbital Override, every sound to its own, and none from today's namespace (an alias there would shadow nothing and
 * could loop).
 */
class OldIdsTest {
	@Test
	void theOldDesignatorIsTheOverride() {
		List<OldIds.Alias> items = OldIds.items();
		Set<Identifier> from = new HashSet<>();
		for (OldIds.Alias a : items) {
			assertEquals("item", a.registry());
			assertEquals(Identifier.fromNamespaceAndPath(OrbitalMod.MOD_ID, "orbital_override"), a.to());
			from.add(a.from());
		}
		// (the dhwarm test world's saved content lists exactly this one: data/fabric/registry_entries.dat)
		assertTrue(from.contains(Identifier.fromNamespaceAndPath("orbital", "laser_designator")));
		assertTrue(from.contains(Identifier.fromNamespaceAndPath("orbital", "orbital_override")));
	}

	@Test
	void everySoundHasItsOldName() throws IOException {
		Path json = Path.of("common/src/main/resources/assets", OrbitalMod.MOD_ID, "sounds.json");
		Set<String> keys = JsonParser.parseString(Files.readString(json, StandardCharsets.UTF_8)).getAsJsonObject().keySet();
		List<OldIds.Alias> sounds = OldIds.sounds(keys);
		assertEquals(keys.size(), sounds.size());
		for (OldIds.Alias a : sounds) {
			assertEquals("sound_event", a.registry());
			assertEquals(OldIds.OLD, a.from().getNamespace());
			assertEquals(OrbitalMod.MOD_ID, a.to().getNamespace());
			assertEquals(a.from().getPath(), a.to().getPath());
			assertTrue(keys.contains(a.to().getPath()));
		}
	}

	@Test
	void noAliasFromTodaysNamespace() {
		assertTrue(!OldIds.OLD.equals(OrbitalMod.MOD_ID));
		for (OldIds.Alias a : OldIds.items()) {
			assertTrue(!a.from().getNamespace().equals(OrbitalMod.MOD_ID), a.from().toString());
		}
	}
}
