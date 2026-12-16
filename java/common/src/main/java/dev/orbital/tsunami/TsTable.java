package dev.orbital.tsunami;

/** What the pass reads (tsunami.rs's `table_words`, the map's cells): the block types' words, the map of what the land has on it. */
public final class TsTable {
	private TsTable() {}

	/** The block types the wave's debris is made of, each its TSBW words at TSB + TSBW * its place. */
	public static final String[] KINDS = {
		"minecraft:oak_log", "minecraft:spruce_log", "minecraft:birch_log", "minecraft:dark_oak_log", "minecraft:oak_planks",
		"minecraft:spruce_planks", "minecraft:cobblestone", "minecraft:stone_bricks", "minecraft:bricks", "minecraft:glass",
		"minecraft:hay_block", "minecraft:white_wool", "minecraft:oak_leaves", "minecraft:spruce_leaves", "minecraft:dirt",
		"minecraft:grass_block", "minecraft:mud", "minecraft:gravel", "minecraft:mossy_cobblestone", "minecraft:bookshelf",
		"minecraft:barrel", "minecraft:crafting_table", "minecraft:acacia_planks", "minecraft:sand"};
	public static final int TSB = 64;
	public static final int TSBW = 12;
	static final int TSM = 384;
	static final int TSM_S = 64;
	static final int TSM_U = 44;
	static final double TSM_S0 = -320.0;
	static final double TSM_U0 = -352.0;
	static final int TS_WORDS = TSM + TSM_S * TSM_U;

	/** The pass's table before the land is read: the block types' words, the map empty (the pass then takes a wood's share). */
	static int[] words(boolean terrain) {
		int[] w = new int[TS_WORDS];
		w[2] = Float.floatToRawIntBits(terrain ? 1.0f : 0.0f);
		w[3] = KINDS.length;
		for (int i = 0; i < KINDS.length; i++) {
			int b = TsBlocks.block(KINDS[i]);
			if (b >= 0) {
				System.arraycopy(TsBlocks.words(b), 0, w, TSB + TSBW * i, TSBW);
			}
		}
		return w;
	}

	/** A cell of the map for the column at (s, u), if it is on it (else -1). */
	static int mapCell(double s, double u) {
		double i = Math.floor((s - TSM_S0) / 16.0), j = Math.floor((u - TSM_U0) / 16.0);
		return i >= 0.0 && j >= 0.0 && (int) i < TSM_S && (int) j < TSM_U ? (int) j * TSM_S + (int) i : -1;
	}
}
