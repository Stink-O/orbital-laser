package dev.orbital.uplink;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The strike passes' list, assets/orbitallaser/data/passes.txt (in the main resources), read: one row a pass, the lasers that draw
 * with it, whether it reads its strike's table, whether it has a QUALITY FAST half-size stage and which world warp its lasers drive.
 * The one source of those facts: tools/build_shader.py reads the same file (its PASSES, TABLE, HALF), the client's look descriptor
 * (client/fx/Looks) its rows, and the wheel ({@link LaserUi}'s halfStage and bendsLand, so the plate's notes and this PC's fit) a
 * laser's row. Plain Java, no game classes, so the wheel's unit tests read it as the game does.
 *
 * <p>The file's header says what each column holds. Tests: PassListTest (src/test: the wheel's facts against the file),
 * LooksTest and PassListsTest (src/clientTest: every laser has a row, the build script and the jar agree).
 *
 * <p>(It lives beside the wheel because the wheel is its only reader in the main sources; the client's look descriptor,
 * client/fx/Looks, is in the client's sources, which the main ones can't see, so the two can't share a package.)
 */
public final class PassList {
	private PassList() {}

	/** The file, in the main resources (common/src/main/resources/assets/orbitallaser/data/passes.txt). */
	public static final String PATH = "/assets/orbitallaser/data/passes.txt";
	/** The world warps a row may name (its fifth column), `-` for none. */
	public static final List<String> WARPS = List.of("fold", "earthquake", "worldeater", "orrery", "-");

	/**
	 * One row: a pass, the lasers (Laser.key) that draw with it, whether it reads its table (binding 5), whether it has a half-size
	 * stage (NAME_half, NAME_join), and the world warp its lasers drive ("fold", "earthquake", "worldeater", "orrery"; null for none).
	 */
	public record Row(String name, List<String> lasers, boolean table, boolean half, String warp) {}

	private static final Map<String, Row> ROWS = read();
	private static final Map<String, Row> BY_LASER = byLaser(ROWS);

	/** Every row, in the file's order (build_shader.py builds `all` in it). */
	public static List<Row> rows() {
		return List.copyOf(ROWS.values());
	}

	/** Pass `name`'s row, or null. */
	public static Row pass(String name) {
		return ROWS.get(name);
	}

	/** The row of the pass laser `key` draws with, or null for a key no row names. */
	public static Row ofLaser(String key) {
		return key == null ? null : BY_LASER.get(key);
	}

	/** Whether laser `key`'s pass has a QUALITY FAST half-size stage (false for a key no row names). */
	public static boolean half(String key) {
		Row r = ofLaser(key);
		return r != null && r.half();
	}

	/** The world warp laser `key` drives, or null for none (and for a key no row names). */
	public static String warp(String key) {
		Row r = ofLaser(key);
		return r == null ? null : r.warp();
	}

	private static Map<String, Row> read() {
		try (InputStream in = PassList.class.getResourceAsStream(PATH)) {
			if (in == null) {
				throw new IllegalStateException(PATH + " is not in the jar");
			}
			return parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
		} catch (IOException e) {
			throw new IllegalStateException(PATH + " could not be read", e);
		}
	}

	/** passes.txt's text as rows by pass, in its order (as tools/build_shader.py's read_passes reads it). */
	public static Map<String, Row> parse(String text) {
		Map<String, Row> out = new LinkedHashMap<>();
		for (String line : text.split("\n")) {
			String l = line.strip();
			if (l.isEmpty() || l.startsWith("#")) {
				continue;
			}
			String[] f = l.split("\\s+");
			if (f.length != 5 || !(f[2].equals("table") || f[2].equals("-")) || !(f[3].equals("half") || f[3].equals("-")) || !WARPS.contains(f[4])) {
				throw new IllegalStateException("passes.txt: a row is not `pass lasers table|- half|- " + String.join("|", WARPS) + "`: " + l);
			}
			List<String> lasers = f[1].equals("-") ? List.of() : List.of(f[1].split(","));
			Row r = new Row(f[0], lasers, f[2].equals("table"), f[3].equals("half"), f[4].equals("-") ? null : f[4]);
			if (out.put(f[0], r) != null) {
				throw new IllegalStateException("passes.txt names pass " + f[0] + " twice");
			}
		}
		return Collections.unmodifiableMap(out);
	}

	private static Map<String, Row> byLaser(Map<String, Row> rows) {
		Map<String, Row> out = new HashMap<>();
		for (Row r : rows.values()) {
			for (String k : r.lasers()) {
				if (out.put(k, r) != null) {
					throw new IllegalStateException("passes.txt names laser " + k + " in two rows");
				}
			}
		}
		return Collections.unmodifiableMap(out);
	}
}
