package dev.orbital.tsunami;

import dev.orbital.util.BlockTable;

/**
 * What the Tsunami makes of a block from the game's block table ({@link BlockTable}, the Rust mod's HU_BLOCKS: a block's class
 * `cls`: 1 left alone (water), 2 the natural ground, 3 logs, 4 leaves, 5 plants and what lies on the ground, 6 light things people
 * put up, 7 buildings) and its name: tsunami.rs's `stays` (the table's), `soilOf`, `wreckOk`, `kindOf`, and the block types'
 * words for its pass.
 */
final class TsBlocks {
	private TsBlocks() {}

	/** What a palette name is to the wave (tsunami.rs's `Kind`): its class, its ground's kind, whether it makes wreckage. */
	record Kind(int cls, int soil, boolean wreck) {
		static final Kind UNKNOWN = new Kind(8, 0, false);
	}

	/** Block `name`'s place in the table (-1 for a block it doesn't know: a mod's, left alone). */
	static int block(String name) {
		return BlockTable.index(name);
	}

	/** Block type `b`'s words for the pass (HU_BKW = 12): its colours with the game's default tints, which block it is. */
	static int[] words(int b) {
		return BlockTable.words(b, 0, 0);
	}

	private static String bare(String name) {
		return BlockTable.bare(name);
	}

	/** Whether the wave leaves block `name` where it is, whatever it is: what can't be broken and what holds things. */
	static boolean stays(String name) {
		return BlockTable.stays(name);
	}

	/** What the soil is, for the scouring: 1 soil, 2 sand, 3 gravel, 0 anything else (rock, clay, mud: left as it is). */
	static int soilOf(String name) {
		return switch (bare(name)) {
			case "grass_block", "dirt", "coarse_dirt", "podzol", "mycelium", "rooted_dirt", "farmland", "dirt_path", "moss_block", "snow_block",
					"powder_snow", "ice", "packed_ice", "blue_ice", "mud" -> 1;
			case "sand", "red_sand", "suspicious_sand" -> 2;
			case "gravel", "suspicious_gravel" -> 3;
			default -> 0;
		};
	}

	private static final String[] NOT_WRECK = {"slab", "stairs", "door", "pane", "fence", "wall", "sign", "carpet", "button", "plate", "torch",
			"lantern", "bed", "banner", "chain", "bars", "ladder", "glass", "leaves", "wire"};
	private static final String[] WRECK = {"planks", "_log", "_wood", "cobblestone", "stone_bricks", "bricks", "_wool", "hay_block", "terracotta",
			"sandstone", "andesite", "diorite", "granite", "_stem", "bamboo_block"};

	/** A block the wreckage is made of (a full block from a building or a tree: timber, stone, brick, wool, hay, clay). */
	static boolean wreckOk(String name) {
		String n = bare(name);
		for (String k : NOT_WRECK) {
			if (n.contains(k)) {
				return false;
			}
		}
		for (String k : WRECK) {
			if (n.contains(k)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * A palette name's class for the wave: 0 air, 1 water, 2 the land's own ground, 3 logs, 4 leaves, 5 plants, 6 light things, 7
	 * buildings, 8 stays (and whatever the table doesn't know: left as it is, with nothing under it touched).
	 */
	static Kind kindOf(String name) {
		TsUtil.Meter.spend(12_000);
		int b = block(name);
		if (b >= 0) {
			if (stays(name)) {
				return new Kind(8, 0, false);
			}
			BlockTable.Block k = BlockTable.BLOCKS.get(b);
			return new Kind(k.cls(), k.cls() == 2 ? soilOf(k.name()) : 0, k.cls() == 7 && wreckOk(name));
		}
		// (a block the table doesn't know: air and water by name, else left as it is)
		String n = bare(name);
		return switch (n) {
			case "air", "cave_air", "void_air" -> new Kind(0, 0, false);
			case "water", "bubble_column" -> new Kind(1, 0, false);
			default -> new Kind(8, 0, false);
		};
	}
}
