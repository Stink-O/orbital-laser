package dev.orbital.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * {@link BlockTable} is the table the Tsunami, the Hurricane and the Sky Breaks each read for themselves until 2026-12-04: the same
 * blocks in the same places, the same words for every block with and without tints, the same `stays`. The old readers are looked
 * up by name and compared where they are still there (they were all there when this was first run); the table's words for every
 * block are held to a digest either way.
 */
class BlockTableTest {
	private static final int[][] TINTS = {{0, 0}, {0x91BD59, 0x77AB2F}, {0x5A7F2E, 0x3B6B1C}, {0x000000, 0x010101}, {0xFFFFFF, 0}};

	private static final String[] NAMES = {"minecraft:grass_block", "minecraft:oak_log[axis=x]", "minecraft:water", "minecraft:air",
		"minecraft:stone", "minecraft:chest[facing=north]", "minecraft:white_shulker_box", "minecraft:campfire", "minecraft:beacon",
		"minecraft:oak_shelf", "minecraft:bedrock", "minecraft:no_such_block", "othermod:thing", "stone", "minecraft:oak_leaves",
		"minecraft:test_instance_block", "minecraft:short_grass", "minecraft:sand"};

	private static Method old(String cls, String name, Class<?>... params) {
		try {
			Method m = Class.forName("dev.orbital." + cls).getDeclaredMethod(name, params);
			m.setAccessible(true);
			return m;
		} catch (ReflectiveOperationException e) {
			return null;
		}
	}

	@Test
	void theOldReadersAgree() throws Exception {
		int n = BlockTable.BLOCKS.size();
		assertTrue(n > 1000, "the table has " + n + " blocks");
		Method sbWords = old("skybreak.SbBlocks", "words", int.class, int.class, int.class);
		Method huWords = old("hurricane.HuBlocks", "words", int.class, int.class, int.class);
		Method tsWords = old("tsunami.TsBlocks", "words", int.class);
		for (int b = 0; b < n; b++) {
			for (int[] t : TINTS) {
				int[] want = BlockTable.words(b, t[0], t[1]);
				if (sbWords != null) {
					assertArrayEquals(want, (int[]) sbWords.invoke(null, b, t[0], t[1]), "SbBlocks.words " + b);
				}
				if (huWords != null) {
					assertArrayEquals(want, (int[]) huWords.invoke(null, b, t[0], t[1]), "HuBlocks.words " + b);
				}
			}
			if (tsWords != null) {
				assertArrayEquals(BlockTable.words(b, 0, 0), (int[]) tsWords.invoke(null, b), "TsBlocks.words " + b);
			}
		}
		Method sbBlock = old("skybreak.SbBlocks", "block", String.class);
		Method tsBlock = old("tsunami.TsBlocks", "block", String.class);
		Method hu = old("hurricane.HuBlocks", "hu", String.class);
		Method tsStays = old("tsunami.TsBlocks", "stays", String.class);
		Method huStays = old("hurricane.HuBlocks", "stays", String.class);
		List<String> names = new ArrayList<>(List.of(NAMES));
		for (BlockTable.Block k : BlockTable.BLOCKS) {
			names.add(k.name());
		}
		for (String name : names) {
			int i = BlockTable.index(name);
			if (sbBlock != null) {
				assertEquals(i, (int) sbBlock.invoke(null, name), "SbBlocks.block " + name);
			}
			if (tsBlock != null) {
				assertEquals(i, (int) tsBlock.invoke(null, name), "TsBlocks.block " + name);
			}
			if (hu != null) {
				assertEquals(i < 0 ? 0xFFFF : i, (int) hu.invoke(null, name), "HuBlocks.hu " + name);
			}
			if (tsStays != null) {
				assertEquals(BlockTable.stays(name), (boolean) tsStays.invoke(null, name), "TsBlocks.stays " + name);
			}
			if (huStays != null) {
				assertEquals(BlockTable.stays(name), (boolean) huStays.invoke(null, name), "HuBlocks.stays " + name);
			}
		}
	}

	/** Every block's words with every tint above, digested: what the readers gave when they became this one. */
	@Test
	void wordsDigest() throws Exception {
		MessageDigest md = MessageDigest.getInstance("SHA-256");
		for (int b = 0; b < BlockTable.BLOCKS.size(); b++) {
			for (int[] t : TINTS) {
				for (int w : BlockTable.words(b, t[0], t[1])) {
					md.update(Integer.toString(w).getBytes(StandardCharsets.UTF_8));
					md.update((byte) ',');
				}
			}
			md.update((BlockTable.BLOCKS.get(b).name() + BlockTable.BLOCKS.get(b).cls()).getBytes(StandardCharsets.UTF_8));
		}
		String hex = HexFormat.of().formatHex(md.digest()).substring(0, 32);
		System.out.println("BlockTableTest digest: " + hex);
		assertEquals(WORDS_DIGEST, hex);
	}

	private static final String WORDS_DIGEST = "d0d8d4d7646094f5bf6b1695f53a0534";
}
