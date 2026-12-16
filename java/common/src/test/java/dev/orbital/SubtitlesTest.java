package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Every sound event in sounds.json has a subtitle (NeoForge logs an ERROR for each one without; the wheel's own ui.* sounds
 * included), every subtitle has its line in en_us.json (a missing one shows the bare key on screen with subtitles on), and every
 * subtitle key and sound file is in the mod's own namespace.
 */
class SubtitlesTest {
	private static final Path ASSETS = Path.of("common/src/main/resources/assets", OrbitalMod.MOD_ID);

	private static JsonObject read(String file) throws IOException {
		return JsonParser.parseString(Files.readString(ASSETS.resolve(file), StandardCharsets.UTF_8)).getAsJsonObject();
	}

	@Test
	void everySubtitleHasItsLine() throws IOException {
		JsonObject sounds = read("sounds.json");
		JsonObject lang = read("lang/en_us.json");
		List<String> missing = new ArrayList<>();
		List<String> elsewhere = new ArrayList<>();
		List<String> none = new ArrayList<>();
		for (Map.Entry<String, com.google.gson.JsonElement> e : sounds.entrySet()) {
			JsonObject ev = e.getValue().getAsJsonObject();
			if (!ev.has("subtitle")) {
				none.add(e.getKey());
			} else {
				String key = ev.get("subtitle").getAsString();
				if (!lang.has(key) || lang.get(key).getAsString().isBlank()) {
					missing.add(e.getKey() + " -> " + key);
				}
				if (!key.startsWith("subtitles." + OrbitalMod.MOD_ID + ".")) {
					elsewhere.add(key);
				}
			}
			for (var s : ev.getAsJsonArray("sounds")) {
				String name = s.isJsonObject() ? s.getAsJsonObject().get("name").getAsString() : s.getAsString();
				if (!name.startsWith(OrbitalMod.MOD_ID + ":")) {
					elsewhere.add(name);
				}
			}
		}
		assertTrue(none.isEmpty(), none.size() + " sound events without a subtitle: " + none.subList(0, Math.min(10, none.size())));
		assertTrue(missing.isEmpty(), missing.size() + " subtitles without a line in en_us.json: " + missing.subList(0, Math.min(10, missing.size())));
		assertTrue(elsewhere.isEmpty(), "not in the mod's namespace: " + elsewhere.subList(0, Math.min(10, elsewhere.size())));
	}
}
