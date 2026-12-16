package dev.orbital.worldeater;

import dev.orbital.hurricane.HuBridge;

/**
 * The World Eater's body table (we_body.rs): the words worldeater_body.wgsl reads from mod_data, from word WE_BODY_T (512) up to
 * WE_FX_T. 0: how many block types follow; 1: 1.0 once given; 2: the spit's time; 4 + 12 i: block type i's words as the Hurricane
 * packs them (HuBridge). The server's words name each face's colours with its sprite layer left 0; the client fills the layers in
 * from the game's block atlas as the words arrive (client/BlockAtlas: WE_BODY), so the pass draws the game's own textures.
 */
public final class WeBody {
	private WeBody() {}

	public static final String[] WB_BLOCKS = {
		"minecraft:deepslate_tiles", "minecraft:cobbled_deepslate", "minecraft:polished_blackstone", "minecraft:deepslate_bricks",
		"minecraft:polished_blackstone_bricks", "minecraft:cracked_deepslate_tiles", "minecraft:tuff", "minecraft:sculk",
		"minecraft:deepslate", "minecraft:bone_block", "minecraft:calcite", "minecraft:dripstone_block", "minecraft:terracotta",
		"minecraft:grass_block", "minecraft:dirt", "minecraft:oak_leaves", "minecraft:oak_log", "minecraft:blackstone",
		"minecraft:basalt", "minecraft:chiseled_deepslate", "minecraft:polished_deepslate", "minecraft:mud_bricks"};
	public static final int WB_BK0 = 4;

	/** The body's words (to go at WE_BODY_T), in the plains' colours. */
	public static int[] weBodyWords() {
		return weBodyWordsTinted(0, 0);
	}

	/** The same with the biome's grass and leaf colours (0xRRGGBB; 0 the plains'). */
	public static int[] weBodyWordsTinted(int grass, int foliage) {
		int[] w = new int[WB_BK0 + HuBridge.BKW * WB_BLOCKS.length];
		w[0] = WB_BLOCKS.length;
		w[1] = Float.floatToRawIntBits(1.0f);
		for (int i = 0; i < WB_BLOCKS.length; i++) {
			int[] b = HuBridge.words(WB_BLOCKS[i], grass, foliage);
			if (b != null) {
				System.arraycopy(b, 0, w, WB_BK0 + HuBridge.BKW * i, HuBridge.BKW);
			}
		}
		return w;
	}
}
