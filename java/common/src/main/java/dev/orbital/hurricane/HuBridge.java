package dev.orbital.hurricane;

/** The Hurricane's block words for other lasers that pack blocks the same way (the World Eater's body and fx tables). */
public final class HuBridge {
	private HuBridge() {}

	/** The words per block type (hurricane.rs's HU_BKW). */
	public static final int BKW = HuBlocks.BKW;

	/** `bk_words(hu_block(name), grass, foliage)` (colours only, no textures: as the Hurricane's port), or null for an unknown block. */
	public static int[] words(String name, int grass, int foliage) {
		int b = HuBlocks.hu(name);
		return b == HuBlocks.NONE ? null : HuBlocks.words(b, grass, foliage);
	}
}
