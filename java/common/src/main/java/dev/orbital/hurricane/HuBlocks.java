package dev.orbital.hurricane;

import dev.orbital.util.BlockTable;
import java.util.BitSet;

/**
 * What hurricane.rs works out from the game's block table ({@link BlockTable}, hu_blocks.rs's HU_BLOCKS, the table the Tsunami,
 * the Hurricane and the Sky Breaks share: a block's class `cls`: 1 left alone (water), 2 the natural ground, 3 logs, 4 leaves, 5
 * plants and what lies on the ground, 6 light things people put up, 7 buildings): `hu_block` (with NONE for a block it doesn't
 * know), `kind`, `whole`, and `bk_words` with what asking the game for a block's sprites costs on the Hurricane's meter.
 */
final class HuBlocks {
	private HuBlocks() {}

	/** hurricane.rs's NONE: no block (one the table doesn't know). */
	static final int NONE = 0xFFFF;
	/** How many words a block type has in the pass's table (HU_BKW). */
	static final int BKW = BlockTable.BKW;

	/** Block `name`'s place in the table (NONE for a block it doesn't know: a mod's, left alone). */
	static int hu(String name) {
		int i = BlockTable.index(name);
		return i < 0 ? NONE : i;
	}

	static BlockTable.Block get(int b) {
		return BlockTable.get(b);
	}

	/**
	 * A palette name's block and class for the wind (take_in's `kinds`): known blocks by the table (`stays` ones class 8), the
	 * rest by what a name says (air, water, else left as it is: class 8). Returns {block, class}.
	 */
	static int[] kind(String name) {
		int b = hu(name);
		if (b != NONE) {
			return new int[] {b, BlockTable.stays(name) ? 8 : BlockTable.BLOCKS.get(b).cls()};
		}
		return switch (BlockTable.bare(name)) {
			case "air", "cave_air", "void_air" -> new int[] {NONE, 0};
			case "water", "bubble_column" -> new int[] {NONE, 1};
			default -> new int[] {NONE, 8};
		};
	}

	/** A block a piece of a building can be made of: a whole block (not a door, a pane, a bed or the like, which can't fall as one). */
	static boolean whole(int b) {
		BlockTable.Block k = get(b);
		if (k == null) {
			return false;
		}
		if (k.cls() != 7) {
			return false;
		}
		for (String s : new String[] {"door", "pane", "bars", "bed", "sign", "banner", "button", "lever", "torch", "lantern", "chain", "rail", "carpet",
				"pot", "ladder", "fence", "wall", "candle", "head", "skull", "plate", "rod", "glass"}) {
			if (k.name().contains(s)) {
				return false;
			}
		}
		return true;
	}

	/** The blocks whose sprites have been asked for (hurricane.rs's `sprites_of` asks the game once a block, which counts 40,000 of the meter). */
	private static final BitSet ASKED = new BitSet();

	/** A block type's words for the pass (hurricane.rs's `bk_words`: {@link BlockTable#words}), counted on the meter as the Rust counts it. */
	static int[] words(int b, int grass, int foliage) {
		int[] w = BlockTable.words(b, grass, foliage);
		// (the Rust asks the game for the block's sprites here, once for each block: the meter counts it, here as there)
		if (!ASKED.get(b)) {
			ASKED.set(b);
			HuUtil.Meter.spend(40_000);
		}
		return w;
	}
}
