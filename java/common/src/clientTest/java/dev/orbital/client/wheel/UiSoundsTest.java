package dev.orbital.client.wheel;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.orbital.OrbitalMod;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * The wheel's own sounds (UiSounds): every sound it plays is in sounds.json with its files, and the blade clicks' harmony stays a
 * click (within its window, every note in the harmony picked, never three in a row climbing or falling).
 */
class UiSoundsTest {
	private static final Path ASSETS = Path.of("common/src/main/resources/assets", OrbitalMod.MOD_ID);

	@Test
	void everySoundIsThere() throws IOException {
		JsonObject sounds = JsonParser.parseString(Files.readString(ASSETS.resolve("sounds.json"), StandardCharsets.UTF_8)).getAsJsonObject();
		List<String> keys = new ArrayList<>();
		for (UiSounds.Kind k : UiSounds.Kind.values()) {
			keys.add(k.key);
		}
		keys.add("ui.blade");
		for (String key : keys) {
			assertTrue(sounds.has(key), key + " is not in sounds.json");
			var list = sounds.getAsJsonObject(key).getAsJsonArray("sounds");
			assertTrue(list.size() >= 2, key + ": one take only (each frequent sound has several)");
			for (var s : list) {
				String name = s.getAsJsonObject().get("name").getAsString();
				assertTrue(name.startsWith(OrbitalMod.MOD_ID + ":ui/"), name);
				Path file = ASSETS.resolve("sounds/" + name.substring(name.indexOf(':') + 1) + ".ogg");
				assertTrue(Files.isRegularFile(file), "no " + file);
			}
		}
	}

	@Test
	void theHarmonyStaysAClick() {
		Random rng = new Random(16016);
		for (int trial = 0; trial < 3000; trial++) {
			int n = 3 + trial % 5; // (a class has 3 to 7 blades)
			int[] v = UiSounds.harmony(n, rng);
			assertTrue(v.length == n);
			for (int s : v) {
				assertTrue(s >= -UiSounds.DOWN && s <= UiSounds.UP, "a click retuned by " + s + " semitones");
			}
			assertTrue(UiSounds.noRun(v), "three in a row climb or fall: " + java.util.Arrays.toString(v));
		}
	}

	@Test
	void noRunMeansNoThreeStepsOneWay() {
		assertTrue(UiSounds.noRun(new int[] {0, 2, 1, 3, 2}));
		assertTrue(!UiSounds.noRun(new int[] {0, 2, 4}));
		assertTrue(!UiSounds.noRun(new int[] {5, 3, 1, 4}));
		assertTrue(UiSounds.noRun(new int[] {0, 0, 0}));
	}
}
