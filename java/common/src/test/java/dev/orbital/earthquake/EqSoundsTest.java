package dev.orbital.earthquake;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * The Earthquake's synthesized take against its resources: every event `EqSounds.events()` names is in sounds.json with its file,
 * and the sounds folder holds no file that no event plays.
 */
class EqSoundsTest {
	private static final Path ROOT = Path.of("common/src/main/resources/assets/orbitallaser");

	@Test
	void everyEventHasItsFileAndNoFileIsLeftOver() throws Exception {
		String json = Files.readString(ROOT.resolve("sounds.json"), StandardCharsets.UTF_8);
		List<String> events = EqSounds.events();
		TreeSet<String> files = new TreeSet<>();
		for (String e : events) {
			String file = "earthquake/" + e.substring("earthquake.".length());
			assertTrue(json.contains("\"" + e + "\""), e + " not in sounds.json");
			assertTrue(json.contains("\"orbitallaser:" + file + "\""), e + ": its file is not named in sounds.json");
			assertTrue(Files.isRegularFile(ROOT.resolve("sounds/" + file + ".ogg")), e + ": no " + file + ".ogg");
			files.add(file.substring("earthquake/".length()) + ".ogg");
		}
		TreeSet<String> there = new TreeSet<>();
		try (var list = Files.list(ROOT.resolve("sounds/earthquake"))) {
			list.forEach(p -> there.add(p.getFileName().toString()));
		}
		assertEquals(there, files, "the sounds folder and the events differ");
	}
}
