package dev.orbital.util;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Every block of the game by name, as the Rust mod's HU_BLOCKS has it ({@code assets/orbitallaser/data/tsunami_blocks.txt}, sorted by
 * name: a block's place is its line): its class (`cls`: 1 left alone (water), 2 the natural ground, 3 logs, 4 leaves, 5 plants
 * and what lies on the ground, 6 light things people put up, 7 buildings), how the game tints it (`tint`: 1 grass, 2 foliage)
 * and the average colours its top, sides and bottom show. And what every laser reading it works out the same way from it: a
 * block's place (`hu_block`), whether nothing may move it (`stays`), its faces' colours tinted (`bk_rgb`) and its words for a
 * pass (`bk_words`).
 *
 * <p>Read once, here, for the Tsunami ({@code tsunami/TsBlocks}), the Hurricane ({@code hurricane/HuBlocks}, and through
 * {@code HuBridge} the World Eater) and the Sky Breaks ({@code skybreak/SbLift} directly), which each had a reader of their own
 * until 2026-12-04. Each keeps what is its own (the Tsunami's `kindOf`, `soilOf` and `wreckOk`; the Hurricane's `whole` and its fuel
 * meter's charge for asking the game for a block's sprites).
 *
 * <p>Rust: {@code mod/src/strike/hu_blocks.rs} (the table) and hurricane.rs's `hu_block`, `stays`, `bk_rgb`, `bk_words`.
 */
public final class BlockTable {
	private BlockTable() {}

	/** One line of the table (hu_blocks.rs's HuBlock): the name with its "minecraft:", class, tint and three faces' colours. */
	public record Block(String name, int cls, int tint, int[] top, int[] side, int[] bottom) {}

	/** How many words a block type has in a pass's table (HU_BKW). */
	public static final int BKW = 12;

	/** The table, in its order (a block's place is its index). */
	public static final List<Block> BLOCKS;
	private static final Map<String, Integer> INDEX = new HashMap<>();
	private static final int GRASS_BLOCK;

	static {
		List<Block> blocks = new ArrayList<>();
		try (BufferedReader r = new BufferedReader(new InputStreamReader(
				BlockTable.class.getResourceAsStream("/assets/orbitallaser/data/tsunami_blocks.txt"), StandardCharsets.UTF_8))) {
			String line;
			while ((line = r.readLine()) != null) {
				if (line.startsWith("#") || line.isBlank()) {
					continue;
				}
				String[] t = line.split(" ");
				int[] v = new int[t.length - 3];
				for (int i = 0; i < v.length; i++) {
					v[i] = Integer.parseInt(t[3 + i]);
				}
				INDEX.put("minecraft:" + t[0], blocks.size());
				blocks.add(new Block("minecraft:" + t[0], Integer.parseInt(t[1]), Integer.parseInt(t[2]),
						new int[] {v[0], v[1], v[2]}, new int[] {v[3], v[4], v[5]}, new int[] {v[6], v[7], v[8]}));
			}
		} catch (IOException e) {
			throw new IllegalStateException("could not read tsunami_blocks.txt", e);
		}
		BLOCKS = Collections.unmodifiableList(blocks);
		GRASS_BLOCK = INDEX.getOrDefault("minecraft:grass_block", -1);
	}

	/** Block `name`'s place in the table, its block state's properties ignored (-1 for a block it doesn't know: a mod's). */
	public static int index(String name) {
		int b = name.indexOf('[');
		Integer i = INDEX.get(b < 0 ? name : name.substring(0, b));
		return i == null ? -1 : i;
	}

	/** Line `b` of the table, or null past either end. */
	public static Block get(int b) {
		return b >= 0 && b < BLOCKS.size() ? BLOCKS.get(b) : null;
	}

	/** A name without its "minecraft:". */
	public static String bare(String name) {
		return name.startsWith("minecraft:") ? name.substring("minecraft:".length()) : name;
	}

	private static final Set<String> EXACT = Set.of(
			"bedrock", "barrier", "end_portal_frame", "end_portal", "end_gateway", "command_block", "chain_command_block",
			"repeating_command_block", "structure_block", "structure_void", "jigsaw", "light", "reinforced_deepslate",
			"spawner", "trial_spawner", "vault", "moving_piston", "nether_portal", "chest", "trapped_chest", "ender_chest",
			"barrel", "furnace", "blast_furnace", "smoker", "hopper", "dispenser", "dropper", "brewing_stand", "lectern",
			"chiseled_bookshelf", "decorated_pot", "crafter", "jukebox");

	/**
	 * Whether a wave or a wind leaves block `name` where it is, whatever it is (hurricane.rs's and tsunami.rs's `stays`): what
	 * can't be broken (bedrock, barriers, the end portal's frame, command and structure blocks and the like) and what holds
	 * things (chests, barrels, shulker boxes, furnaces, hoppers, shelves, pots and the like).
	 */
	public static boolean stays(String name) {
		String n = bare(name);
		return EXACT.contains(n) || n.endsWith("shulker_box") || n.endsWith("campfire") || n.endsWith("_shelf") || n.equals("beacon")
				|| n.equals("conduit") || n.equals("respawn_anchor") || n.equals("lodestone") || n.equals("test_block")
				|| n.equals("test_instance_block");
	}

	/** A colour (sRGB) as the passes read it: 5-6-5. */
	public static int c565(int r, int g, int b) {
		return (r >> 3) << 11 | (g >> 2) << 5 | (b >> 3);
	}

	/** {@link #c565(int, int, int)} of {r, g, b}. */
	public static int c565(int[] c) {
		return c565(c[0], c[1], c[2]);
	}

	/**
	 * Block `b`'s faces' colours {top, sides, bottom}, tinted as the game tints it with `grass` and `foliage` (0xRRGGBB; 0 the
	 * game's default, 0x91BD59 and 0x77AB2F). A grass block's sides and bottom are its dirt: only its top is tinted.
	 */
	public static int[][] rgb(int b, int grass, int foliage) {
		Block k = BLOCKS.get(b);
		int t = switch (k.tint()) {
			case 1 -> grass == 0 ? 0x91BD59 : grass;
			case 2 -> foliage == 0 ? 0x77AB2F : foliage;
			default -> 0xFFFFFF;
		};
		int[] tc = {(t >> 16) & 255, (t >> 8) & 255, t & 255};
		java.util.function.Function<int[], int[]> tint = c -> new int[] {c[0] * tc[0] / 255, c[1] * tc[1] / 255, c[2] * tc[2] / 255};
		if (b == GRASS_BLOCK) {
			return new int[][] {tint.apply(k.top()), k.side(), k.bottom()};
		}
		return new int[][] {tint.apply(k.top()), tint.apply(k.side()), tint.apply(k.bottom())};
	}

	/**
	 * Block type `b`'s words for a pass (hurricane.rs's `bk_words`, BKW of them): its top's and sides' colours, its bottom's and
	 * which block it is, and its tints in the last word (to pack it again from the table alone; 0 for the default tints). The
	 * faces' texture words (2 to 10) stay 0: the client fills them from the game's block atlas as the words arrive
	 * ({@code client/BlockAtlas}).
	 */
	public static int[] words(int b, int grass, int foliage) {
		int[][] c = rgb(b, grass, foliage);
		int[] w = new int[BKW];
		w[0] = c565(c[0]) | c565(c[1]) << 16;
		w[1] = c565(c[2]) | b << 16;
		w[BKW - 1] = tint565(grass) | tint565(foliage) << 16;
		return w;
	}

	/**
	 * A tint (0xRRGGBB) as the passes' words hold it: 5-6-5, 0 kept 0 (none known), at least 1 otherwise so a black tint is not
	 * taken for none. The block words' last word here, and the Sinkhole's and the Unloading's land words.
	 */
	public static int tint565(int c) {
		return c == 0 ? 0 : Math.max(c565((c >> 16) & 255, (c >> 8) & 255, c & 255), 1);
	}
}
