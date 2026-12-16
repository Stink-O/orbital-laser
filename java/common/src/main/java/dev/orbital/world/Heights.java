package dev.orbital.world;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * How high a dimension's world goes, for the plans: its lowest and highest block, the top of its bedrock floor (where a shaft
 * stops) and the top of its sky (where a strike's column of air starts). The Rust has these fixed for the three vanilla dimensions
 * (strike.rs's `bedrock_top`, `sky_top`), and every other dimension was taken as the End. Now each strike's level says what it
 * is as it fires (`note`): a modded dimension, or a world a datapack made taller or shorter, gets its own; the vanilla
 * overworld, Nether and End come out exactly as before (-59/319, 5/122, 1/255).
 *
 * <p>The plans ask by the dimension's id (`floor(dim)`, `sky(dim)`): one never noted (the unit tests, the parity dumps) gets the
 * vanilla numbers, the End's for any id but the overworld's and the Nether's, as the Rust.
 *
 * @param minY the lowest block (the level's getMinY)
 * @param maxY the highest block (getMaxY)
 * @param floor the top of the bedrock floor: 5 over the bottom (vanilla's bedrock is 5 deep), 1 in the End (no floor)
 * @param sky the top of the sky: the highest block, or under a ceiling (the Nether's roof) 6 under the top of its logical height
 *
 * Callers: `Strike` (`note` as a strike fires), the plans (`floor`, `sky`); `HeightsTest`.
 */
public record Heights(int minY, int maxY, int floor, int sky) {
	public static final Heights OVERWORLD = new Heights(-64, 319, -59, 319);
	public static final Heights NETHER = new Heights(0, 255, 5, 122);
	public static final Heights END = new Heights(0, 255, 1, 255);

	private static final Map<String, Heights> NOTED = new ConcurrentHashMap<>();

	/**
	 * The heights of a dimension from what its level says: `minY` and `height` (getMinY, getHeight), its logical height (the
	 * Nether's 128: what portals and chorus reach) and whether it has a ceiling, and whether it is the End (no bedrock floor).
	 */
	public static Heights of(int minY, int height, int logicalHeight, boolean ceiling, boolean end) {
		int maxY = minY + height - 1;
		int floor = Math.min(maxY, minY + (end ? 1 : 5));
		int sky = ceiling ? Math.max(floor, Math.min(maxY, minY + logicalHeight - 6)) : maxY;
		return new Heights(minY, maxY, floor, sky);
	}

	/** The vanilla heights for a dimension id (the Rust's: the End's for every id but the overworld's and the Nether's). */
	public static Heights vanilla(String dim) {
		return switch (dim) {
			case "minecraft:overworld" -> OVERWORLD;
			case "minecraft:the_nether" -> NETHER;
			default -> END;
		};
	}

	/** The heights the plans use for dimension `dim`: what its level said at the last strike there, else vanilla's. */
	public static Heights get(String dim) {
		Heights h = NOTED.get(dim);
		return h != null ? h : vanilla(dim);
	}

	/** The top of the bedrock floor of `dim` (strike.rs's `bedrock_top`). */
	public static int floor(String dim) {
		return get(dim).floor;
	}

	/** The top of the sky of `dim` (strike.rs's `sky_top`). */
	public static int sky(String dim) {
		return get(dim).sky;
	}

	/** Called as a strike is planned in `level`: its heights noted for the plans. Returns the dimension's id. */
	public static String note(net.minecraft.server.level.ServerLevel level) {
		String dim = level.dimension().identifier().toString();
		var type = level.dimensionType();
		NOTED.put(dim, of(level.getMinY(), level.getHeight(), type.logicalHeight(), type.hasCeiling(),
				level.dimension() == net.minecraft.world.level.Level.END));
		return dim;
	}

	/** TEST HOOK: notes heights for an id, as a level would (null forgets it). */
	static void noteForTest(String dim, Heights h) {
		if (h == null) {
			NOTED.remove(dim);
		} else {
			NOTED.put(dim, h);
		}
	}
}
