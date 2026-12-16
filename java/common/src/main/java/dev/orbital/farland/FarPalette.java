package dev.orbital.farland;

/**
 * The far land's colours and trees: what a cell of land looks like from afar by its biome (from the world generator, which knows
 * no blocks without making them) or by its top block (from a chunk the server has loaded). Colours are the blocks' textures'
 * averages, tinted as the game tints them (grass and leaves by the biome's colours, water by its water colour), not lit: the client
 * lights them. Plain Java, no game classes (FarFieldTest).
 */
public final class FarPalette {
	private FarPalette() {}

	/** What covers a biome's land, from its name (the key's path): the top block's kind. */
	public enum Top { GRASS, SAND, RED_SAND, SNOW, STONE, TERRACOTTA, MYCELIUM, PODZOL, GRAVEL, MUD, ICE }

	/** Untinted texture averages (0..255) of the tops that are not tinted, and the grey of the tinted ones. */
	public static int top(Top t) {
		return switch (t) {
			case GRASS -> 0x939393; // (grass_block_top's grey, before the biome's tint)
			case SAND -> 0xDBCFA3;
			case RED_SAND -> 0xBE6621;
			case SNOW -> 0xF0F6F8;
			case STONE -> 0x7D7D7D;
			case TERRACOTTA -> 0xA4623E;
			case MYCELIUM -> 0x6F6369;
			case PODZOL -> 0x5B3F18;
			case GRAVEL -> 0x837F7E;
			case MUD -> 0x3C393C;
			case ICE -> 0x9EBEF0;
		};
	}

	/** The top of a biome by its name, from the generator's guess (no blocks made). */
	public static Top topOf(String b) {
		if (b.contains("badlands")) {
			return Top.TERRACOTTA;
		}
		if (b.contains("desert") || b.contains("beach") && !b.contains("snowy")) {
			return Top.SAND;
		}
		if (b.contains("snowy") || b.contains("frozen_peaks") || b.contains("jagged_peaks") || b.equals("ice_spikes") || b.equals("grove")) {
			return Top.SNOW;
		}
		if (b.contains("stony") || b.equals("windswept_gravelly_hills")) {
			return b.equals("windswept_gravelly_hills") ? Top.GRAVEL : Top.STONE;
		}
		if (b.contains("mushroom")) {
			return Top.MYCELIUM;
		}
		if (b.contains("old_growth") && b.contains("taiga")) {
			return Top.PODZOL;
		}
		if (b.equals("mangrove_swamp")) {
			return Top.MUD;
		}
		return Top.GRASS;
	}

	/** How much of a biome's land trees cover (0..1), and how far their crowns stand over the ground (blocks). */
	public static float cover(String b) {
		if (b.contains("jungle")) {
			return b.contains("sparse") ? 0.4f : 0.95f;
		}
		if (b.equals("dark_forest") || b.equals("pale_garden")) {
			return 0.95f;
		}
		if (b.contains("forest") || b.contains("taiga") || b.equals("grove") || b.equals("cherry_grove") || b.equals("mangrove_swamp")) {
			return b.contains("flower") ? 0.6f : b.equals("windswept_forest") ? 0.6f : 0.8f;
		}
		if (b.equals("swamp") || b.contains("savanna") || b.equals("wooded_badlands")) {
			return 0.25f;
		}
		if (b.equals("plains") || b.equals("meadow") || b.equals("sunflower_plains") || b.contains("windswept_hills")) {
			return 0.04f;
		}
		return 0f;
	}

	public static int canopy(String b) {
		if (b.contains("old_growth") || b.equals("jungle") || b.equals("bamboo_jungle")) {
			return 14;
		}
		if (b.equals("dark_forest") || b.equals("pale_garden")) {
			return 8;
		}
		if (b.contains("taiga") || b.equals("grove")) {
			return 8;
		}
		if (b.contains("savanna")) {
			return 6;
		}
		if (b.equals("mangrove_swamp") || b.equals("swamp")) {
			return 5;
		}
		return 6;
	}

	/** A leaf colour for biomes whose trees the game does not tint by its foliage colour (spruce, birch, cherry, pale oak), or -1. */
	public static int leavesOf(String b) {
		if (b.contains("taiga") || b.equals("grove") || b.contains("snowy")) {
			return 0x619961; // (spruce leaves' fixed colour)
		}
		if (b.contains("birch")) {
			return 0x80A755;
		}
		if (b.equals("cherry_grove")) {
			return 0xE9B4CB;
		}
		if (b.equals("pale_garden")) {
			return 0x8A8F86;
		}
		return -1;
	}

	/** Multiplies a colour by a tint (both 0xRRGGBB), as the game tints a grey texture, and by `k`. */
	public static int tint(int grey, int tint, float k) {
		int r = Math.round(((grey >> 16) & 255) * ((tint >> 16) & 255) / 255f * k);
		int g = Math.round(((grey >> 8) & 255) * ((tint >> 8) & 255) / 255f * k);
		int b = Math.round((grey & 255) * (tint & 255) / 255f * k);
		return clamp(r) << 16 | clamp(g) << 8 | clamp(b);
	}

	/** Mixes two colours, `t` of the way from a to b. */
	public static int mix(int a, int b, float t) {
		int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
		int g = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
		int c = Math.round((a & 255) * (1 - t) + (b & 255) * t);
		return clamp(r) << 16 | clamp(g) << 8 | clamp(c);
	}

	private static int clamp(int v) {
		return Math.max(0, Math.min(255, v));
	}

	/** Leaves: their textures' grey (with the gaps between them the shade below) times the leaf colour. */
	public static int leaves(int leafColour) {
		return tint(0x8A8A8A, leafColour, 0.9f);
	}

	/**
	 * Water as it looks from above: its water colour on its texture's grey, darker the deeper it is (`depth` blocks), down to the game's own
	 * deep sea ((24, 45, 90) for the ocean's colour, from above in daylight) at 38 blocks and more: from 2 to 24 blocks the tint fell to 0.45 of
	 * shallow's, cell by cell, which showed as dark bars across the sea wherever the far land stood in for the game's (far-gaps, 2026-12-13).
	 */
	public static int water(int waterColour, int depth) {
		float k = 0.85f * (float) Math.max(0.62, 1.0 - Math.max(0, depth - 2) / 60.0);
		return tint(0xB0B0B0, waterColour, k);
	}

	/** A little hash of a cell, 0..1: which cells of a wood hold a crown (stable for the same cell). */
	public static float hash(int x, int z) {
		int h = x * 0x27d4eb2d ^ z * 0x165667b1;
		h ^= h >>> 15;
		h *= 0x85ebca6b;
		h ^= h >>> 13;
		return (h >>> 8) / (float) (1 << 24);
	}
}
