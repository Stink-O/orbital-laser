package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The Orbital Override's own sounds (client/item/OverrideSounds): every event it plays, the spark gap's, is in sounds.json with
 * its file, quiet enough to sit beside the game's item sounds (volume under 1), all mono (positional); and no event is left over
 * from round 1's synthesised set or the removed REMOTE's.
 */
class OverrideSoundsTest {
	private static final Path ASSETS = Path.of("common/src/main/resources/assets", OrbitalMod.MOD_ID);
	/** What OverrideSounds asks for ("override.spark.WHAT"). */
	private static final List<String> SPARK = List.of("charge", "fire", "release", "switch");

	@Test
	void everyEventHasItsFile() throws IOException {
		JsonObject sounds = JsonParser.parseString(Files.readString(ASSETS.resolve("sounds.json"), StandardCharsets.UTF_8)).getAsJsonObject();
		List<String> wrong = new ArrayList<>();
		for (String model : List.of("spark")) {
			for (String what : SPARK) {
				String key = "override." + model + "." + what;
				if (!sounds.has(key)) {
					wrong.add(key + ": no event");
					continue;
				}
				var list = sounds.getAsJsonObject(key).getAsJsonArray("sounds");
				assertEquals(1, list.size(), key);
				JsonObject s = list.get(0).getAsJsonObject();
				String name = s.get("name").getAsString();
				Path file = ASSETS.resolve("sounds/" + name.substring(name.indexOf(':') + 1) + ".ogg");
				if (!Files.isRegularFile(file)) {
					wrong.add(key + ": no file " + file);
				} else if (Files.readAllBytes(file)[39] != 1) {
					// (the Vorbis id header's channel count: positional sounds must be mono)
					wrong.add(key + ": not mono");
				}
				float v = s.get("volume").getAsFloat();
				if (!(v > 0f && v < 1f)) {
					wrong.add(key + ": volume " + v);
				}
			}
		}
		for (String key : sounds.keySet()) {
			if (key.startsWith("override.") && !(key.startsWith("override.spark.") && SPARK.contains(key.substring(key.lastIndexOf('.') + 1)))) {
				wrong.add(key + ": not played");
			}
		}
		assertTrue(wrong.isEmpty(), String.valueOf(wrong));
	}
}
