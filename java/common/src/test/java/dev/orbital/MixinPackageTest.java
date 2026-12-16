package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Every class in a mixin package must be a mixin: Mixin refuses to load any other class from a package a mixin config owns
 * ("is in a defined mixin package"), and it only shows when that class is first used (a helper there crashed the game 45
 * minutes into play, the first time the terrain was rebuilt).
 */
class MixinPackageTest {
	@Test
	void onlyMixinsInMixinPackages() throws IOException {
		for (String root : List.of("common/src/client/java/dev/orbital/client/mixin", "common/src/main/java/dev/orbital/mixin", "fabric/src/gametest/java/dev/orbital/test/mixin",
				"neoforge/src/main/java/dev/orbital/neoforge/mixin")) {
			Path dir = Path.of(root);
			if (!Files.isDirectory(dir)) {
				continue;
			}
			try (Stream<Path> files = Files.walk(dir)) {
				for (Path f : files.filter(p -> p.toString().endsWith(".java")).toList()) {
					String text = Files.readString(f);
					assertTrue(text.contains("@Mixin(") || text.contains("@Mixin "),
							f + " is in a mixin package but is not a mixin: move it out (Mixin will not load it)");
				}
			}
		}
	}
}
