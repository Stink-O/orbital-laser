package dev.orbital.orrery;

import dev.orbital.util.RustMath;
import java.util.List;

/**
 * The Orrery's rubble (or_debris.rs): the chunks that jump from the cracks' lips, each island's underside coming away, the water
 * that pours off the islands that carry it, and the helpers the plan's own rubble (the landing simulation's pieces: what the islands
 * knock out of the land as they fly into it) is made with; each piece {@code OrRender.Piece.STRIDE} floats ({@code render.set-debris}).
 * Worked out by the server, an island a stage, from {@code OrGeo} (closed forms, and the facts it has so far), and sent whole to every
 * client as RUBBLE batches ({@code OrFacts.split}); the client hands them to {@code OrRender.setDebris} and runs the clock.
 *
 * <p><b>Owner: package C</b> (the geometry: what flies, from where, how). Written from {@code or_debris.rs} line for line: every random
 * number is {@link Dice}'s, taken in the order the Rust takes it (the arguments of a piece are evaluated in their order), the sines,
 * cosines and the rest as {@code OrGeo} has them and {@code powf} as glibc's ({@code OrPow}), so the pieces are the Rust's to the bit
 * ({@code OrDebrisTest} holds them to the golden dumps' every 97th piece).
 *
 * <h2>What the plan (package A) calls</h2>
 * <b>The rubble's order is the Rust's</b> (the golden's hash and its every 97th piece depend on it): {@link #lips} first (at the strike's
 * first tick, once {@code OrGeo.setCracks} has run, with the islands' depths as they are then: the defaults, as the Rust's), then
 * {@link #island} for each island in order 0 to 17 (a stage each, at 0.6 + 0.08 i), then {@link #waterfalls} in four parts
 * (the land read's water blocks {@code skip(part).step_by(4)}, at 3.0 + 0.06 part), and whatever the landing simulation throws, each
 * batch appended as it is made. All appended to one {@link OrFloats} the plan keeps.
 * <pre>
 *   the pieces:   piece(out, p, born, v, g, size, spin, block, rest, life, drag)      one piece, the fork's layout
 *   from the geo: lips(g, out)  island(g, i, out)  waterfalls(g, water, out)  all(g)
 *   what the land is, for the landing simulation (what a block of the standing land is, what it throws):
 *     kindOf(name)             -> Kind(kind, what): kind K_AIR, K_GROUND, K_LEAF, K_LOG, K_WATER or K_PLANT; for ground what it is
 *                                made of (SOIL, SANDY, ROCKY, SNOWY, CLAY; ROCK is the pit's floor), for a tree which wood (0 oak, 1 spruce, 2 birch)
 *     matBlock(mat, dice)      -> the block (a palette index) a piece of ground of that kind throws (one Dice draw)
 *     woodBlock(wood, leaf)    -> a tree's log or leaves
 *     blockOf(name)            -> a block broken off an island, as itself or the nearest the palette has
 *     skinBlock(mat, n, deep)  -> the broken ground left where something ploughed (a block's name; n 0 to 1 picks, deep under the old ground)
 *     new Dice(seed)           -> dice.f() 0 to 1, dice.range(a, b): {@code OrGeo.h(seed, n, 11, 77)}, n counting up from 1
 * </pre>
 * A block of the palette is its index in {@link #BLOCKS} ({@link #DIRT} ... {@link #BIRCH_LEAVES}); a piece stores it as a float.
 */
public final class OrDebris {
	private OrDebris() {}

	/** What the pieces are made of ({@code or_debris::PALETTE}): 21 blocks, and the tint of each one's tinted faces below (grass: the plains'); index 10 is water. */
	public static final List<String> BLOCKS = List.of("minecraft:dirt", "minecraft:stone", "minecraft:grass_block", "minecraft:cobblestone",
			"minecraft:coarse_dirt", "minecraft:deepslate", "minecraft:magma_block", "minecraft:blackstone", "minecraft:oak_leaves", "minecraft:oak_log",
			"minecraft:water", "minecraft:sand", "minecraft:sandstone", "minecraft:snow_block", "minecraft:gravel", "minecraft:andesite",
			"minecraft:terracotta", "minecraft:spruce_log", "minecraft:spruce_leaves", "minecraft:birch_log", "minecraft:birch_leaves");
	private static final int[] TINTS = {0, 0, 0x91BD59, 0, 0, 0, 0, 0, 0x77AB2F, 0, 0x3F76E4, 0, 0, 0, 0, 0, 0, 0, 0x619961, 0, 0x80A755};
	/** The palette's blocks by index. */
	public static final int DIRT = 0, STONE = 1, GRASS = 2, COBBLE = 3, COARSE = 4, SLATE = 5, MAGMA = 6, BLACK = 7, LEAVES = 8, LOG = 9, SAND = 11,
			SANDSTONE = 12, SNOW = 13, GRAVEL = 14, ANDESITE = 15, TERRACOTTA = 16, SPRUCE_LOG = 17, SPRUCE_LEAVES = 18, BIRCH_LOG = 19, BIRCH_LEAVES = 20;
	/** The palette's index of water (the piece's block). */
	public static final int WATER = 10;

	/** What a block of the standing land is: nothing, ground, a tree's leaves or wood, water, something growing. */
	public static final int K_AIR = 0, K_GROUND = 1, K_LEAF = 2, K_LOG = 3, K_WATER = 4, K_PLANT = 5;
	/** What the ground is made of; {@code ROCK} is the pit's floor. */
	public static final int SOIL = 0, SANDY = 1, ROCKY = 2, SNOWY = 3, ROCK = 4, CLAY = 5;

	/** The floats a piece takes. */
	public static final int STRIDE = OrRender.Piece.STRIDE;

	private static final float TAU = (float) (2.0 * Math.PI);
	private static final float FRAC_PI_2 = (float) (Math.PI / 2.0);

	/** Water standing on an island near its edge: the island and the top block of it (from the origin), for what pours off. */
	public record Water(int island, int x, int y, int z) {}

	/** A block's kind and what it is of: for ground what it is made of ({@code SOIL}...), for a tree which wood (0 oak and the rest, 1 spruce, 2 birch). */
	public record Kind(int kind, int what) {}

	/** One piece appended: the fork's layout (start, born, velocity, gravity, size, spin, block, rest height, life, drag). */
	public static void piece(OrFloats out, float[] p, float born, float[] v, float g, float size, float spin, int block, float rest, float life, float drag) {
		out.add(p[0], p[1], p[2], born, v[0], v[1], v[2], g, size, spin, (float) block, rest, life, drag);
	}

	// ---- the dice ----------------------------------------------------------------------------------------------------------------

	/** The rubble's random numbers: the Rust's {@code Dice}, one stream (a seed, a counter): {@code OrGeo.h(seed, n, 11, 77)}. */
	public static final class Dice {
		private final int seed;
		private int n;

		public Dice(int seed) {
			this.seed = seed;
		}

		/** The next number, 0 to 1. */
		public float f() {
			n++;
			return OrGeo.h(seed, n, 11, 77);
		}

		/** The next number, from {@code a} to {@code b}. */
		public float range(float a, float b) {
			return a + (b - a) * f();
		}
	}

	// ---- what the land is, and what it throws ---------------------------------------------------------------------------------------

	/** A block name's kind: see {@link Kind}. {@code minecraft:} and a state's {@code [...]} are taken off. */
	public static Kind kindOf(String name) {
		String n = name.startsWith("minecraft:") ? name.substring("minecraft:".length()) : name;
		int b = n.indexOf('[');
		if (b >= 0) {
			n = n.substring(0, b);
		}
		int wood = n.startsWith("spruce") ? 1 : n.startsWith("birch") ? 2 : 0;
		if (n.equals("air") || n.equals("cave_air") || n.equals("void_air")) {
			return new Kind(K_AIR, 0);
		} else if (n.endsWith("_leaves")) {
			return new Kind(K_LEAF, wood);
		} else if (n.endsWith("_log") || n.endsWith("_wood") || n.endsWith("_stem") || n.endsWith("_hyphae")) {
			return new Kind(K_LOG, wood);
		} else if (in(n, "water", "seagrass", "tall_seagrass", "kelp", "kelp_plant", "bubble_column")) {
			return new Kind(K_WATER, 0);
		} else if (in(n, "short_grass", "tall_grass", "short_dry_grass", "tall_dry_grass", "fern", "large_fern", "bush", "firefly_bush", "dead_bush", "snow",
				"vine", "bamboo", "sugar_cane", "cactus", "lily_pad", "leaf_litter", "pink_petals", "wildflowers", "sweet_berry_bush", "dandelion", "poppy",
				"blue_orchid", "allium", "azure_bluet", "oxeye_daisy", "cornflower", "lily_of_the_valley", "sunflower", "lilac", "rose_bush", "peony",
				"red_mushroom", "brown_mushroom") || n.endsWith("_tulip") || n.endsWith("_sapling")) {
			return new Kind(K_PLANT, 0);
		} else if (n.contains("terracotta") || n.startsWith("red_sand")) {
			return new Kind(K_GROUND, CLAY);
		} else if (n.contains("sand")) {
			return new Kind(K_GROUND, SANDY);
		} else if (n.contains("snow") || n.contains("ice")) {
			return new Kind(K_GROUND, SNOWY);
		} else if (in(n, "grass_block", "dirt", "coarse_dirt", "rooted_dirt", "podzol", "mud", "farmland", "dirt_path", "moss_block", "pale_moss_block",
				"mycelium", "clay")) {
			return new Kind(K_GROUND, SOIL);
		}
		return new Kind(K_GROUND, ROCKY);
	}

	private static boolean in(String n, String... names) {
		for (String s : names) {
			if (n.equals(s)) {
				return true;
			}
		}
		return false;
	}

	/** A piece of ground of this kind, thrown (a block of the palette; one draw of {@code d}). */
	public static int matBlock(int mat, Dice d) {
		int n = (int) (d.f() * 10.0f);
		switch (mat) {
			case SANDY:
				return n < 7 ? SAND : SANDSTONE;
			case ROCKY:
				return new int[] {STONE, STONE, STONE, STONE, COBBLE, COBBLE, ANDESITE, ANDESITE, GRAVEL, GRAVEL}[Math.min(n, 9)];
			case SNOWY:
				return n < 6 ? SNOW : n < 8 ? STONE : DIRT;
			case ROCK:
				return new int[] {SLATE, SLATE, SLATE, STONE, STONE, COBBLE, GRAVEL, GRAVEL, BLACK, DIRT}[Math.min(n, 9)];
			case CLAY:
				return n < 7 ? TERRACOTTA : SAND;
			default:
				return new int[] {DIRT, DIRT, DIRT, DIRT, GRASS, GRASS, GRASS, COARSE, STONE, COBBLE}[Math.min(n, 9)];
		}
	}

	/** A tree's wood or leaves, thrown. */
	public static int woodBlock(int wood, boolean leaf) {
		if (wood == 1) {
			return leaf ? SPRUCE_LEAVES : SPRUCE_LOG;
		} else if (wood == 2) {
			return leaf ? BIRCH_LEAVES : BIRCH_LOG;
		}
		return leaf ? LEAVES : LOG;
	}

	/** A block broken off an island, thrown as itself or the nearest the palette has. */
	public static int blockOf(String name) {
		Kind k = kindOf(name);
		String n = name.startsWith("minecraft:") ? name.substring("minecraft:".length()) : name;
		boolean ground = k.kind() == K_GROUND;
		if (k.kind() == K_LEAF) {
			return woodBlock(k.what(), true);
		} else if (k.kind() == K_LOG) {
			return woodBlock(k.what(), false);
		} else if (k.kind() == K_WATER) {
			return WATER;
		} else if (n.startsWith("grass_block")) {
			return GRASS;
		} else if (n.equals("coarse_dirt")) {
			return COARSE;
		} else if (n.contains("deepslate") || n.startsWith("tuff")) {
			return SLATE;
		} else if (n.startsWith("cobblestone")) {
			return COBBLE;
		} else if (n.equals("gravel")) {
			return GRAVEL;
		} else if (n.equals("andesite")) {
			return ANDESITE;
		} else if (n.startsWith("sandstone")) {
			return SANDSTONE;
		} else if (k.what() == SANDY && ground) {
			return SAND;
		} else if (k.what() == SNOWY && ground) {
			return SNOW;
		} else if (k.what() == CLAY && ground) {
			return TERRACOTTA;
		} else if (k.what() == SOIL && ground) {
			return DIRT;
		} else if (k.kind() == K_PLANT) {
			return LEAVES;
		}
		return STONE;
	}

	/** The broken ground left where something ploughed: {@code n} 0 to 1 picks among them, {@code deep} how far under the old ground. */
	public static String skinBlock(int mat, float n, int deep) {
		int k = (int) RustMath.clampF(n * 8.0f, 0.0f, 7.0f);
		String[] pick;
		if (mat == SANDY) {
			pick = new String[] {"minecraft:sand", "minecraft:sand", "minecraft:sand", "minecraft:sandstone", "minecraft:sandstone", "minecraft:smooth_sandstone", "minecraft:sand", "minecraft:sandstone"};
		} else if (mat == ROCKY) {
			pick = new String[] {"minecraft:cobblestone", "minecraft:stone", "minecraft:stone", "minecraft:gravel", "minecraft:andesite", "minecraft:cobblestone", "minecraft:tuff", "minecraft:andesite"};
		} else if (mat == SNOWY && deep < 3) {
			pick = new String[] {"minecraft:snow_block", "minecraft:snow_block", "minecraft:snow_block", "minecraft:coarse_dirt", "minecraft:snow_block", "minecraft:stone", "minecraft:gravel", "minecraft:snow_block"};
		} else if (mat == ROCK) {
			pick = new String[] {"minecraft:cobbled_deepslate", "minecraft:tuff", "minecraft:gravel", "minecraft:cobbled_deepslate", "minecraft:stone", "minecraft:blackstone", "minecraft:tuff", "minecraft:cobblestone"};
		} else if (mat == CLAY) {
			pick = new String[] {"minecraft:terracotta", "minecraft:terracotta", "minecraft:orange_terracotta", "minecraft:red_sand", "minecraft:terracotta", "minecraft:brown_terracotta", "minecraft:red_sand", "minecraft:terracotta"};
		} else if (deep < 4) {
			pick = new String[] {"minecraft:coarse_dirt", "minecraft:coarse_dirt", "minecraft:dirt", "minecraft:dirt", "minecraft:rooted_dirt", "minecraft:gravel", "minecraft:coarse_dirt", "minecraft:dirt"};
		} else {
			pick = new String[] {"minecraft:stone", "minecraft:coarse_dirt", "minecraft:gravel", "minecraft:cobblestone", "minecraft:stone", "minecraft:andesite", "minecraft:dirt", "minecraft:tuff"};
		}
		return pick[k];
	}

	// ---- the rubble ------------------------------------------------------------------------------------------------------------------

	/** What falls off an underside: mostly dirt near the top of it, stone deep. */
	private static int under(Dice d) {
		int n = (int) (d.f() * 10.0f);
		if (n <= 3) {
			return DIRT;
		} else if (n <= 5) {
			return STONE;
		}
		switch (n) {
			case 6:
				return COBBLE;
			case 7:
				return COARSE;
			case 8:
				return SLATE;
			default:
				return GRASS;
		}
	}

	private static float pow(float x, float y) {
		return OrPow.powf(x, y);
	}

	private static float cos(float a) {
		return OrMath.cos(a);
	}

	private static float sin(float a) {
		return OrMath.sin(a);
	}

	/** Rust's f32::hypot on Linux (glibc's hypotf: the squares summed in double, one square root, rounded once). */
	private static float hypot(float a, float b) {
		return (float) Math.sqrt((double) a * (double) a + (double) b * (double) b);
	}

	private static float sqrt(float a) {
		return (float) Math.sqrt(a);
	}

	/** As the cracks run past: chunks jumping from their lips (once the fracture has been worked out: {@code OrCracks}). Nothing before it is. */
	public static void lips(OrGeo g, OrFloats out) {
		OrCracks.Cracks cracks = g.cracks;
		if (cracks == null) {
			return;
		}
		for (int i = 0; i < OrGeo.OR_N; i++) {
			Dice d = new Dice(g.seed ^ ((i + 1) * 0x2c9f));
			float[] s = g.seeds[i];
			for (int n = 0; n < 44; n++) {
				float[] q = cracks.lip(s, d.f() * TAU);
				float born = cracks.arrive((int) RustMath.roundF(q[0]), (int) RustMath.roundF(q[1])) + d.range(0.0f, 0.35f);
				// (the survey may not be in yet: about the ground at the target)
				float top = g.base[i] + 12.0f;
				float[] v = {d.range(-3.0f, 3.0f), d.range(5.0f, 14.0f), d.range(-3.0f, 3.0f)};
				float size = d.range(0.2f, 0.7f);
				float[] p = {q[0], top + d.range(-1.0f, 1.0f), q[1]};
				float spin = d.range(2.0f, 9.0f);
				int block = d.f() < 0.4f ? GRASS : under(d);
				piece(out, p, born, v, 22.0f, size, spin, block, top - 1.0f, d.range(2.5f, 5.0f), 0.15f);
			}
		}
	}

	/** Island i's rubble (from the origin), appended to {@code out}. */
	public static void island(OrGeo g, int i, OrFloats out) {
		Dice d = new Dice(g.seed ^ ((i + 1) * 0x5bd1));
		float[] s = g.seeds[i];
		int k = OrGeo.ring(i);
		float rad = k == 0 ? 19.0f : 17.0f;
		// (about the island's lowest ground, a little over it)
		float top = g.base[i] + 12.0f;
		float floor = g.base[i] - 11.0f;
		// (each heave: clods jumping from the lips as it drops back with a thud, and earth shaken off its underside)
		OrGeo.Heave[] heaves = g.heaves[i];
		for (int n = 0; n < heaves.length; n++) {
			OrGeo.Heave h = heaves[n];
			boolean tear = i != 0 && n + 1 == heaves.length;
			int lips = tear ? 34 : 18, below = tear ? 30 : 16;
			// (most from the side that is thrown up)
			float upSide = h.axis() - FRAC_PI_2;
			for (int m = 0; m < lips; m++) {
				float a = h.tilt() > 0.0f && m % 3 > 0 ? upSide + d.range(-1.1f, 1.1f) : d.f() * TAU;
				float[] q = g.cracks != null ? g.cracks.lip(s, a) : new float[] {s[0] + rad * cos(a), s[1] + rad * sin(a)};
				float born = h.t() + (tear ? d.range(0.05f, 0.4f) : OrGeo.HEAVE_THUD + d.range(0.0f, 0.12f));
				float[] v = {d.range(-2.0f, 2.0f), d.range(3.0f, 6.0f) + 3.0f * h.up(), d.range(-2.0f, 2.0f)};
				float size = d.range(0.25f, 0.85f);
				float[] p = {q[0], top - 1.0f, q[1]};
				float spin = d.range(1.0f, 6.0f);
				int block = d.f() < 0.35f ? GRASS : under(d);
				piece(out, p, born, v, 24.0f, size, spin, block, top - 1.0f, d.range(2.0f, 4.5f), 0.12f);
			}
			for (int m = 0; m < below; m++) {
				float a = d.f() * TAU;
				float r = rad * sqrt(d.f());
				float[] local = {s[0] + r * cos(a), g.base[i] - d.range(0.0f, 5.0f), s[1] + r * sin(a)};
				float born = h.t() + d.range(0.05f, OrGeo.HEAVE_THUD + 0.2f);
				float[] at = g.apply(i, born, local);
				float size = d.range(0.35f, 1.1f);
				float[] v = {d.range(-1.0f, 1.0f), d.range(-4.0f, 0.0f), d.range(-1.0f, 1.0f)};
				float spin = d.range(0.5f, 4.0f);
				int block = under(d);
				piece(out, at, born, v, 22.0f, size, spin, block, floor, d.range(3.0f, 5.5f), 0.1f);
			}
		}
		// (tearing free: a curtain of earth off the underside)
		float lift = g.lift[i];
		for (int m = 0; m < 330; m++) {
			float a = d.f() * TAU;
			float r = rad * sqrt(d.f());
			float[] local = {s[0] + r * cos(a), g.base[i] - d.range(0.0f, 7.0f), s[1] + r * sin(a)};
			float born = lift + pow(d.range(0.0f, 3.6f), 1.3f);
			float[] at = g.apply(i, born, local);
			float[] before = g.apply(i, born - 0.1f, local);
			float[] v = {(at[0] - before[0]) * 5.0f + d.range(-1.2f, 1.2f), (at[1] - before[1]) * 4.0f + d.range(-2.0f, 1.0f),
				(at[2] - before[2]) * 5.0f + d.range(-1.2f, 1.2f)};
			float size = d.f() < 0.12f ? d.range(1.3f, 2.4f) : d.range(0.35f, 1.15f);
			float spin = d.range(0.5f, 5.0f);
			int block = under(d);
			piece(out, at, born, v, 20.0f, size, spin, block, floor, d.range(4.0f, 7.0f), 0.12f);
		}
		// (in flight: crumbs falling away behind)
		float fall = g.fall[i];
		float span = Math.max(fall - lift - 3.0f, 1.0f);
		for (int m = 0; m < 240; m++) {
			float a = d.f() * TAU;
			float r = rad * d.range(0.4f, 1.0f);
			float[] local = {s[0] + r * cos(a), g.base[i] - d.range(-1.0f, 8.0f), s[1] + r * sin(a)};
			float born = lift + 3.0f + d.f() * span;
			float[] at = g.apply(i, born, local);
			float[] before = g.apply(i, born - 0.1f, local);
			float[] v = {(at[0] - before[0]) * 6.0f, (at[1] - before[1]) * 6.0f - d.range(0.0f, 2.0f), (at[2] - before[2]) * 6.0f};
			float size = d.f() < 0.07f ? d.range(1.1f, 2.0f) : d.range(0.3f, 0.9f);
			float spin = d.range(0.4f, 3.0f);
			int block = under(d);
			piece(out, at, born, v, 12.0f, size, spin, block, floor, d.range(4.0f, 8.0f), 0.35f);
		}
		// (leaves shaken off their trees, fluttering down)
		for (int m = 0; m < 90; m++) {
			float a = d.f() * TAU;
			float r = rad * sqrt(d.f());
			float[] local = {s[0] + r * cos(a), top + d.range(1.0f, 9.0f), s[1] + r * sin(a)};
			float born = lift + d.f() * (fall - lift);
			float[] at = g.apply(i, born, local);
			float[] before = g.apply(i, born - 0.1f, local);
			float[] v = {(at[0] - before[0]) * 4.0f + d.range(-2.5f, 2.5f), (at[1] - before[1]) * 2.0f + d.range(0.0f, 3.0f),
				(at[2] - before[2]) * 4.0f + d.range(-2.5f, 2.5f)};
			float size = d.range(0.25f, 0.55f);
			float spin = d.range(2.0f, 6.0f);
			int block = d.f() < 0.75f ? LEAVES : LOG;
			piece(out, at, born, v, 9.0f, size, spin, block, floor, d.range(5.0f, 9.0f), 1.1f);
		}
		// (diving: a trail of torn earth and fire)
		float hit = g.hit(i);
		int dive = k == 0 ? 260 : 90;
		for (int m = 0; m < dive; m++) {
			float a = d.f() * TAU;
			float r = rad * sqrt(d.f());
			float[] local = {s[0] + r * cos(a), g.base[i] + d.range(-6.0f, 5.0f), s[1] + r * sin(a)};
			float born = fall + d.f() * (hit - fall) * 0.92f;
			float[] at = g.apply(i, born, local);
			float[] before = g.apply(i, born - 0.1f, local);
			float[] v = {(at[0] - before[0]) * 3.5f + d.range(-3.0f, 3.0f), (at[1] - before[1]) * 2.5f, (at[2] - before[2]) * 3.5f + d.range(-3.0f, 3.0f)};
			int block = d.f() < 0.18f ? MAGMA : under(d);
			float size = d.range(0.3f, 1.0f);
			float spin = d.range(2.0f, 7.0f);
			piece(out, at, born, v, 16.0f, size, spin, block, floor, d.range(3.0f, 6.0f), 0.7f);
		}
		// (the landing: earth and rock hurled out)
		float[] l = g.land[i];
		float ground = l[1] - OrGeo.SIT[k];
		int landing = k == 0 ? 1800 : k == 1 ? 330 : 260;
		float power = k == 0 ? 1.75f : 1.0f;
		for (int m = 0; m < landing; m++) {
			float a = d.f() * TAU;
			float r = d.f() * rad * 0.9f;
			float[] p = {l[0] + r * cos(a), ground + d.range(0.0f, 3.0f), l[2] + r * sin(a)};
			float outA = a + d.range(-0.4f, 0.4f);
			float sp = d.range(5.0f, 30.0f) * power;
			float up = d.range(8.0f, 38.0f) * power;
			float[] v = {cos(outA) * sp, up, sin(outA) * sp};
			float size = d.f() < 0.05f ? d.range(1.2f, 2.6f) : d.range(0.25f, 0.9f);
			int block;
			if (k == 0) {
				switch ((int) (d.f() * 10.0f)) {
					case 0:
					case 1:
					case 2:
						block = MAGMA;
						break;
					case 3:
					case 4:
					case 5:
						block = BLACK;
						break;
					case 6:
						block = SLATE;
						break;
					case 7:
						block = STONE;
						break;
					default:
						block = DIRT;
				}
			} else {
				block = under(d);
			}
			float born = hit + d.range(0.0f, 0.18f);
			float spin = d.range(2.0f, 11.0f);
			piece(out, p, born, v, 24.0f, size, spin, block, ground - 1.0f, d.range(5.0f, 11.0f), 0.08f);
		}
		// (driving on: earth peeled off its leading edge, forward and out to the sides)
		float[] rest = g.rest[i];
		float dx = rest[0] - l[0], dz = rest[2] - l[2];
		float len = hypot(dx, dz);
		if (len > 1.0f) {
			float fx = dx / len, fz = dz / len;
			float floor2 = Math.min(ground, rest[1] - OrGeo.SIT[k]);
			for (int m = 0; m < 260; m++) {
				float sd = pow(d.f(), 1.5f);
				float along = 1.0f - pow(1.0f - sd, 2.2f);
				float across = d.range(-1.0f, 1.0f);
				float nose = rad * (0.95f - 0.45f * across * across);
				float[] p = {l[0] + dx * along + fx * nose - fz * across * rad, ground + (rest[1] - l[1]) * along + d.range(-1.0f, 2.0f),
					l[2] + dz * along + fz * nose + fx * across * rad};
				float on = d.range(6.0f, 30.0f) * (1.0f - 0.7f * sd);
				float side = across * d.range(4.0f, 16.0f);
				float[] v = {fx * on - fz * side, d.range(5.0f, 24.0f) * (1.0f - 0.5f * sd), fz * on + fx * side};
				float size = d.f() < 0.07f ? d.range(1.3f, 2.5f) : d.range(0.3f, 1.0f);
				float spin = d.range(2.0f, 10.0f);
				int block = under(d);
				piece(out, p, hit + sd * OrGeo.SKID_T[k], v, 24.0f, size, spin, block, floor2 - 2.0f, d.range(4.0f, 9.0f), 0.1f);
			}
		}
	}

	/** Water pouring off the islands that carry it: from each (island, water block) a stream while it flies (the first 300 blocks). */
	public static void waterfalls(OrGeo g, List<Water> water, OrFloats out) {
		Dice d = new Dice(g.seed ^ 0xA7E5);
		for (int w = 0; w < Math.min(water.size(), 300); w++) {
			Water b = water.get(w);
			int i = b.island();
			float from = g.lift[i] + 0.4f, to = g.fall[i] + 0.8f;
			float[] s = g.seeds[i];
			float ox = (float) b.x() - s[0], oz = (float) b.z() - s[1];
			float l = Math.max(hypot(ox, oz), 1.0f);
			int n = 14;
			for (int k = 0; k < n; k++) {
				float born = from + (to - from) * pow(((float) k + d.f()) / (float) n, 1.4f);
				float[] local = {(float) b.x(), (float) b.y() + 0.5f, (float) b.z()};
				float[] at = g.apply(i, born, local);
				float[] before = g.apply(i, born - 0.1f, local);
				float[] v = {(at[0] - before[0]) * 7.0f + ox / l * d.range(1.0f, 3.5f), (at[1] - before[1]) * 6.0f, (at[2] - before[2]) * 7.0f + oz / l * d.range(1.0f, 3.5f)};
				float size = d.range(0.35f, 0.9f);
				float spin = d.range(0.2f, 1.5f);
				piece(out, at, born, v, 16.0f, size, spin, WATER, g.base[i] - 11.0f, d.range(2.5f, 4.5f), 0.15f);
			}
		}
	}

	/** Every island's. */
	public static float[] all(OrGeo g) {
		OrFloats out = new OrFloats();
		for (int i = 0; i < OrGeo.OR_N; i++) {
			island(g, i, out);
		}
		return out.toArray();
	}

	/** The palette, with the tint each block takes (0xRRGGBB; 0: the block's own): {@code set-debris}'s. */
	public static OrRender.Palette palette() {
		return new OrRender.Palette(BLOCKS, TINTS.clone());
	}
}
