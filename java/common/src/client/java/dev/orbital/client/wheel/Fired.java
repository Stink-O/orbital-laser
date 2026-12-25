package dev.orbital.client.wheel;

import dev.orbital.uplink.Catalog;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * How many strikes each laser has fired (lib.rs's `Fired`): kept in config/orbital-fired.txt as `key=N` lines, apart from the
 * settings. A key the list doesn't know is kept as it was (a laser of another version) and counts for nothing here. The wheel
 * says UNFIRED on a blade until its laser has been fired once, and the plate how often.
 */
public final class Fired {
	private Fired() {}

	private static Map<String, Integer> counts;

	private static Path file() {
		return dev.orbital.platform.Services.PLATFORM.configDir().resolve("orbital-fired.txt");
	}

	private static synchronized Map<String, Integer> counts() {
		if (counts == null) {
			counts = new LinkedHashMap<>();
			try {
				for (String line : Files.readAllLines(file())) {
					int eq = line.indexOf('=');
					if (eq > 0) {
						try {
							counts.put(line.substring(0, eq).trim(), Math.max(0, Integer.parseInt(line.substring(eq + 1).trim())));
						} catch (NumberFormatException ignored) {
							// (a broken line: left out)
						}
					}
				}
			} catch (IOException ignored) {
				// (none fired yet)
			}
		}
		return counts;
	}

	/** Each laser's strikes fired, by its place in the wheel's list. */
	public static synchronized int[] byLaser() {
		Map<String, Integer> c = counts();
		int[] out = new int[Catalog.lasers().size()];
		for (int i = 0; i < out.length; i++) {
			out[i] = c.getOrDefault(Catalog.lasers().get(i).key(), 0);
		}
		return out;
	}

	/** Whether the laser remade last (Catalog.UPDATED) has been fired since it was. */
	public static synchronized boolean updated() {
		return counts().getOrDefault(Catalog.UPDATED_KEY, 0) > 0;
	}

	/** A strike fired with laser `key`: counted and kept. */
	public static synchronized void add(String key) {
		if (key == null || Catalog.indexOf(key) < 0) {
			return;
		}
		Map<String, Integer> c = counts();
		c.merge(key, 1, (a, b) -> a == Integer.MAX_VALUE ? a : a + b);
		if (key.equals(Catalog.UPDATED)) {
			c.put(Catalog.UPDATED_KEY, 1);
		}
		List<String> lines = new ArrayList<>();
		for (Map.Entry<String, Integer> e : c.entrySet()) {
			if (e.getValue() > 0) {
				lines.add(e.getKey() + "=" + e.getValue());
			}
		}
		try {
			Files.write(file(), lines);
		} catch (IOException ignored) {
			// not worth failing for
		}
	}
}
