package dev.orbital.worldeater;

import dev.orbital.hurricane.HuBridge;

/**
 * The World Eater's fx table (we_fx.rs's first part): the blocks worldeater.wgsl draws, from word WE_FX_T + WEF_BK, packed as WeBody's
 * (their sprite layers filled in on the client: client/BlockAtlas, WE_FX).
 */
public final class WeFx {
	private WeFx() {}

	public static final int WEF_BK = 1024;
	private static final int WEF_BK0 = 4;
	public static final String[] WEF_BLOCKS = {
		"minecraft:dirt", "minecraft:coarse_dirt", "minecraft:grass_block", "minecraft:stone", "minecraft:cobblestone",
		"minecraft:deepslate", "minecraft:gravel", "minecraft:sand", "minecraft:oak_log", "minecraft:birch_log", "minecraft:spruce_log",
		"minecraft:acacia_log", "minecraft:oak_leaves", "minecraft:birch_leaves", "minecraft:spruce_leaves", "minecraft:acacia_leaves",
		"minecraft:iron_ore", "minecraft:diamond_ore", "minecraft:sculk"};

	/** The fx's words, to go at WE_FX_T + WEF_BK, its grass and leaves in the biome's colours (0 the plains'). */
	public static int[] weFxWords(int grass, int foliage) {
		int[] w = new int[WEF_BK0 + HuBridge.BKW * WEF_BLOCKS.length];
		w[0] = WEF_BLOCKS.length;
		w[1] = Float.floatToRawIntBits(1.0f);
		for (int i = 0; i < WEF_BLOCKS.length; i++) {
			int[] b = HuBridge.words(WEF_BLOCKS[i], grass, foliage);
			if (b != null) {
				System.arraycopy(b, 0, w, WEF_BK0 + HuBridge.BKW * i, HuBridge.BKW);
			}
		}
		return w;
	}
}
