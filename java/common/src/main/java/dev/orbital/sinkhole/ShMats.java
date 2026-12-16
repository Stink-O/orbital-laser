package dev.orbital.sinkhole;

/**
 * What a block is to a slab, and the materials the pass colours it with (sh_land.rs's `Class`, `MATS`, `material`,
 * `mat_words`). The colours are plain numbers: the average of each block's own texture (top and side, sRGB), worked out
 * once by the Rust mod's authors from the game's textures and kept here as the numbers only; no game texture is in the repo.
 */
public final class ShMats {
	private ShMats() {}

	/**
	 * What a block is to a slab: nothing (air, and what is too thin to show: grass, flowers, torches, fences), the snow lying on the
	 * ground, leaves, a trunk, or the ground; or water over the ground (a slab carries the bed under it, the water is not drawn
	 * falling, and no crack runs over it).
	 */
	public enum Class {
		AIR, SNOW, LEAVES, LOG, GROUND, WATER
	}

	/** A block's material (an index into MATS) and class. */
	public record Mat(int m, Class c) {}

	/** The first colour's tint: the biome's grass colour, or its foliage colour (spruce and birch leaves have theirs fixed in). */
	public static final int TINT_GRASS = 1 << 3;
	public static final int TINT_FOLIAGE = 2 << 3;

	/**
	 * Top colour r g b, side colour r g b, how much each block varies, its kind (0 plain, 1 leaves, 2 a log, 3 water, 4 grassy:
	 * its sides the second colour with a fringe of the first along the top) with its tint.
	 */
	public static final float[][] MATS = {
		{122, 112, 100, 122, 112, 100, 0.18f, 0}, // 0 anything else
		{147, 147, 147, 134, 96, 67, 0.14f, 4 | TINT_GRASS}, // 1 grass block
		{134, 96, 67, 134, 96, 67, 0.18f, 0}, // 2 dirt
		{119, 85, 59, 119, 85, 59, 0.22f, 0}, // 3 coarse dirt
		{91, 63, 24, 134, 96, 67, 0.16f, 4}, // 4 podzol
		{144, 103, 76, 144, 103, 76, 0.18f, 0}, // 5 rooted dirt
		{60, 57, 60, 60, 57, 60, 0.12f, 0}, // 6 mud
		{148, 121, 65, 134, 96, 67, 0.07f, 4}, // 7 dirt path
		{90, 50, 22, 134, 96, 67, 0.16f, 4}, // 8 farmland
		{111, 98, 101, 134, 96, 67, 0.07f, 4}, // 9 mycelium
		{249, 254, 254, 240, 247, 249, 0.02f, 0}, // 10 snow
		{145, 183, 253, 145, 183, 253, 0.05f, 0}, // 11 ice
		{125, 125, 125, 125, 125, 125, 0.09f, 0}, // 12 stone
		{127, 127, 127, 127, 127, 127, 0.23f, 0}, // 13 cobblestone
		{136, 136, 136, 136, 136, 136, 0.12f, 0}, // 14 andesite
		{188, 188, 188, 188, 188, 188, 0.18f, 0}, // 15 diorite
		{149, 103, 85, 149, 103, 85, 0.18f, 0}, // 16 granite
		{108, 109, 102, 108, 109, 102, 0.19f, 0}, // 17 tuff
		{80, 80, 82, 80, 80, 82, 0.26f, 0}, // 18 deepslate
		{223, 224, 220, 223, 224, 220, 0.09f, 0}, // 19 calcite
		{131, 127, 126, 131, 127, 126, 0.13f, 0}, // 20 gravel
		{219, 207, 163, 219, 207, 163, 0.05f, 0}, // 21 sand
		{190, 102, 33, 190, 102, 33, 0.06f, 0}, // 22 red sand
		{160, 166, 179, 160, 166, 179, 0.04f, 0}, // 23 clay
		{152, 94, 67, 152, 94, 67, 0.05f, 0}, // 24 terracotta
		{46, 84, 182, 46, 84, 182, 0.1f, 3}, // 25 water
		{216, 104, 26, 216, 104, 26, 0.19f, 0}, // 26 lava
		{89, 109, 45, 89, 109, 45, 0.15f, 0}, // 27 moss
		{151, 121, 73, 109, 85, 50, 0.24f, 2}, // 28 oak log
		{108, 80, 46, 58, 37, 16, 0.2f, 2}, // 29 spruce log
		{193, 179, 135, 216, 215, 210, 0.25f, 2}, // 30 birch log
		{67, 45, 22, 60, 46, 26, 0.18f, 2}, // 31 dark oak log
		{149, 109, 70, 85, 67, 25, 0.19f, 2}, // 32 other logs (jungle's)
		{144, 144, 144, 144, 144, 144, 0.22f, 1 | TINT_FOLIAGE}, // 33 oak leaves
		{48, 76, 48, 48, 76, 48, 0.27f, 1}, // 34 spruce leaves (#619961)
		{65, 85, 43, 65, 85, 43, 0.16f, 1}, // 35 birch leaves (#80a755)
		{150, 150, 148, 150, 150, 148, 0.18f, 1 | TINT_FOLIAGE}, // 36 other tinted leaves
		{229, 172, 194, 229, 172, 194, 0.17f, 1}, // 37 cherry leaves
		{162, 130, 78, 162, 130, 78, 0.19f, 0}, // 38 oak planks
		{114, 84, 48, 114, 84, 48, 0.16f, 0}, // 39 dark planks
		{122, 121, 122, 122, 121, 122, 0.15f, 0}, // 40 stone bricks
		{150, 97, 83, 150, 97, 83, 0.19f, 0}, // 41 bricks
		{175, 213, 219, 175, 213, 219, 0.12f, 0}, // 42 glass
		{166, 136, 38, 166, 136, 38, 0.18f, 0}, // 43 hay
		{85, 85, 85, 85, 85, 85, 0.4f, 0}, // 44 bedrock
		{42, 35, 40, 42, 35, 40, 0.3f, 0}, // 45 blackstone
		{73, 72, 77, 73, 72, 77, 0.22f, 0}, // 46 basalt
		{97, 38, 38, 97, 38, 38, 0.24f, 0}, // 47 netherrack
		{15, 10, 24, 15, 10, 24, 0.3f, 0}, // 48 obsidian
		{216, 203, 155, 216, 203, 155, 0.08f, 0}, // 49 sandstone
		{186, 99, 29, 186, 99, 29, 0.12f, 0}, // 50 red sandstone
		{142, 106, 79, 142, 106, 79, 0.09f, 0}, // 51 packed mud
		{158, 158, 158, 158, 158, 158, 0.11f, 0}, // 52 smooth stone
		{110, 118, 94, 110, 118, 94, 0.21f, 0}, // 53 mossy cobblestone
		{233, 236, 236, 233, 236, 236, 0.05f, 0}, // 54 wool, concrete and the like
		{90, 114, 44, 90, 114, 44, 0.21f, 1}, // 55 azalea leaves
		{188, 86, 23, 188, 86, 23, 0.24f, 1}, // 56 orange poplar leaves
		{153, 44, 39, 153, 44, 39, 0.26f, 1}, // 57 red poplar leaves
		{214, 133, 40, 214, 133, 40, 0.23f, 1}, // 58 yellow poplar leaves
		{116, 121, 114, 116, 121, 114, 0.26f, 1}, // 59 pale oak leaves
		{136, 122, 110, 79, 60, 42, 0.2f, 2}, // 60 poplar log
		{198, 189, 187, 87, 77, 75, 0.25f, 2}, // 61 pale oak log
		{185, 141, 137, 54, 33, 44, 0.24f, 2}, // 62 cherry log
	};

	private static final String[] THIN = {
		"grass", "fern", "flower", "tulip", "orchid", "allium", "bluet", "daisy", "poppy", "dandelion", "cornflower",
		"lily", "rose", "peony", "lilac", "bush", "sapling", "mushroom", "petals", "litter", "vine", "lichen", "carpet",
		"torch", "lantern", "fence", "door", "sign", "rail", "button", "plate", "pane", "bars", "ladder", "wheat",
		"carrots", "potatoes", "beetroots", "sugar_cane", "kelp"};

	private static Mat g(int m) {
		return new Mat(m, Class.GROUND);
	}

	/** A block's material and class, by its name (`minecraft:snow`). */
	public static Mat material(String name) {
		String n = name.startsWith("minecraft:") ? name.substring("minecraft:".length()) : name;
		switch (n) {
			case "air", "cave_air", "void_air" -> {
				return new Mat(0, Class.AIR);
			}
			case "snow" -> {
				return new Mat(10, Class.SNOW);
			}
			case "grass_block" -> {
				return g(1);
			}
			case "dirt" -> {
				return g(2);
			}
			case "coarse_dirt" -> {
				return g(3);
			}
			case "podzol" -> {
				return g(4);
			}
			case "rooted_dirt" -> {
				return g(5);
			}
			case "mud" -> {
				return g(6);
			}
			case "dirt_path" -> {
				return g(7);
			}
			case "farmland" -> {
				return g(8);
			}
			case "mycelium" -> {
				return g(9);
			}
			case "snow_block", "powder_snow" -> {
				return g(10);
			}
			case "stone", "infested_stone" -> {
				return g(12);
			}
			case "andesite", "polished_andesite" -> {
				return g(14);
			}
			case "diorite", "polished_diorite" -> {
				return g(15);
			}
			case "granite", "polished_granite" -> {
				return g(16);
			}
			case "tuff" -> {
				return g(17);
			}
			case "calcite", "dripstone_block" -> {
				return g(19);
			}
			case "gravel" -> {
				return g(20);
			}
			case "sand", "suspicious_sand" -> {
				return g(21);
			}
			case "red_sand" -> {
				return g(22);
			}
			case "clay" -> {
				return g(23);
			}
			case "water", "bubble_column" -> {
				return new Mat(25, Class.WATER);
			}
			case "lava", "magma_block" -> {
				return g(26);
			}
			case "moss_block" -> {
				return g(27);
			}
			case "oak_log", "oak_wood" -> {
				return new Mat(28, Class.LOG);
			}
			case "spruce_log", "spruce_wood" -> {
				return new Mat(29, Class.LOG);
			}
			case "birch_log", "birch_wood" -> {
				return new Mat(30, Class.LOG);
			}
			case "dark_oak_log", "dark_oak_wood" -> {
				return new Mat(31, Class.LOG);
			}
			case "oak_leaves" -> {
				return new Mat(33, Class.LEAVES);
			}
			case "spruce_leaves" -> {
				return new Mat(34, Class.LEAVES);
			}
			case "birch_leaves" -> {
				return new Mat(35, Class.LEAVES);
			}
			case "cherry_leaves" -> {
				return new Mat(37, Class.LEAVES);
			}
			case "orange_poplar_leaves" -> {
				return new Mat(56, Class.LEAVES);
			}
			case "red_poplar_leaves" -> {
				return new Mat(57, Class.LEAVES);
			}
			case "yellow_poplar_leaves" -> {
				return new Mat(58, Class.LEAVES);
			}
			case "pale_oak_leaves" -> {
				return new Mat(59, Class.LEAVES);
			}
			case "poplar_log", "poplar_wood" -> {
				return new Mat(60, Class.LOG);
			}
			case "pale_oak_log", "pale_oak_wood" -> {
				return new Mat(61, Class.LOG);
			}
			case "cherry_log", "cherry_wood" -> {
				return new Mat(62, Class.LOG);
			}
			case "azalea_leaves", "flowering_azalea_leaves" -> {
				return new Mat(55, Class.LEAVES);
			}
			case "hay_block" -> {
				return g(43);
			}
			case "bedrock" -> {
				return g(44);
			}
			case "obsidian", "crying_obsidian" -> {
				return g(48);
			}
			case "smooth_stone" -> {
				return g(52);
			}
			case "mossy_cobblestone" -> {
				return g(53);
			}
			case "packed_mud", "mud_bricks" -> {
				return g(51);
			}
			default -> {
			}
		}
		if (n.contains("leaves")) {
			return new Mat(36, Class.LEAVES);
		}
		if (n.endsWith("_log") || n.endsWith("_wood") || n.endsWith("_stem") || n.endsWith("_hyphae")) {
			return new Mat(32, Class.LOG);
		}
		// (what is too thin or small to show on a slab: plants, crops, carpets, torches, fences, doors, signs and the like)
		if (!n.endsWith("_block")) {
			boolean thin = n.equals("seagrass") || n.equals("tall_seagrass") || n.endsWith("_bed") || n.equals("bell");
			for (String t : THIN) {
				thin |= n.contains(t);
			}
			if (thin) {
				return new Mat(0, Class.AIR);
			}
		}
		int m;
		if (n.contains("ice")) {
			m = 11;
		} else if (n.contains("deepslate")) {
			m = 18;
		} else if (n.contains("blackstone")) {
			m = 45;
		} else if (n.contains("basalt")) {
			m = 46;
		} else if (n.contains("netherrack") || n.contains("nylium")) {
			m = 47;
		} else if (n.contains("red_sandstone")) {
			m = 50;
		} else if (n.contains("sandstone")) {
			m = 49;
		} else if (n.contains("terracotta")) {
			m = 24;
		} else if (n.contains("cobblestone")) {
			m = 13;
		} else if (n.contains("stone_brick") || n.contains("stone_stairs") || n.contains("stone_slab")) {
			m = 40;
		} else if (n.contains("brick")) {
			m = 41;
		} else if (n.contains("glass")) {
			m = 42;
		} else if (n.contains("spruce") || n.contains("dark_oak") || n.contains("mangrove")) {
			m = 39;
		} else if (n.contains("planks") || n.contains("oak") || n.contains("birch") || n.contains("jungle") || n.contains("acacia")
				|| n.contains("bamboo") || n.contains("cherry")) {
			m = 38;
		} else if (n.contains("ore") || n.contains("stone")) {
			m = 12;
		} else if (n.contains("wool") || n.contains("concrete") || n.contains("quartz")) {
			m = 54;
		} else if (n.contains("dirt") || n.contains("mud")) {
			m = 2;
		} else if (n.contains("moss")) {
			m = 27;
		} else if (n.contains("snow")) {
			m = 10;
		} else {
			m = 0;
		}
		return g(m);
	}

	/** The materials as the pass reads them: two words each, the top colour and kind, the side colour and how much each block varies. */
	public static int[] matWords() {
		int[] w = new int[MATS.length * 2];
		for (int i = 0; i < MATS.length; i++) {
			float[] m = MATS[i];
			int kind = (int) m[7];
			w[2 * i] = (int) m[0] | (int) m[1] << 8 | (int) m[2] << 16 | kind << 24;
			w[2 * i + 1] = (int) m[3] | (int) m[4] << 8 | (int) m[5] << 16 | ((int) (m[6] * 255.0f)) << 24;
		}
		return w;
	}
}
