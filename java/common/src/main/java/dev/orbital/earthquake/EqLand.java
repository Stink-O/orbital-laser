package dev.orbital.earthquake;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import dev.orbital.util.RustMath;

/**
 * The Earthquake's real land (terrain on): strike/eq_land.rs. Three parts, one chain of stages a tick each (`work`), every stage
 * metered (EqUtil.Meter, as the Rust's meter.rs):
 *
 * - The cut (from EQ_CRACK, as the crack races out): every column the plates name as a fault's is opened from its floor to the top
 *   of the world, a chunk at a time as the crack reaches it, ahead of every other edit (`Blocks.urgent`); the solid columns beside it
 *   lined with the rock strata (EqLandStrata).
 * - The land at rest (behind the client's hold on the terrain): every column of a disc that holds the plates and wherever they land
 *   read once (`Plan.Read`) and each chunk written once where its plate comes to rest (EqLandWork).
 * - Afterwards (from rest): lake rims breached, water over a drop set flowing, rock let go off the cliffs' edges as falling blocks; the
 *   mobs and items on each moved plate moved with it.
 *
 * The statics are one strike's, as the Rust's thread-locals: `land` starts them afresh. What lib.rs asks of the land is here:
 * `walker`, `chunkDue`, `landIn`, `frame`, EQ_RIDER_FROM, EQ_HOLD_START.
 */
public final class EqLand {
	private EqLand() {}

	static final Logger LOG = LoggerFactory.getLogger("orbital");

	/** The hold on the terrain from here (just before the first edit at rest) until the land is swapped in at rest. */
	public static final float EQ_HOLD_START = 9.6f;
	/** The chunks' edits at rest are due from EQ_LAND to EQ_LAND_END, the middle first; the rider's from EQ_RIDER_FROM to EQ_RIDER_TO. */
	static final float EQ_LAND = 10.0f;
	static final float EQ_LAND_END = EqPlates.EQ_REST - 3.5f;
	public static final float EQ_RIDER_FROM = EqPlates.EQ_REST - 1.6f;
	static final float EQ_RIDER_TO = EqPlates.EQ_REST - 0.5f;
	/** The land round where the player really stands as the chunks are listed that goes in last. */
	static final double WALK_R = 60.0;
	/** Columns the world has not loaded by then are left alone. */
	static final float EQ_READ_BY = 9.0f;
	/** The longest the hold is kept, in the frames' own seconds. */
	public static final float EQ_HOLD_MAX = 28.0f;
	/** Frames the warp stays on after the hold lets go. */
	static final int EQ_SWAP_LAG = 1;
	/** The read: under each column's ground and from it up. */
	public static final int BELOW = 24;
	public static final int ABOVE = 40;
	static final int PER = BELOW + ABOVE;
	static final int PART = 8_000;
	static final int FLIGHT = 2;
	static final long STAGE = 9_000_000;
	/** What making the land's state costs the tick beyond what its loops count. */
	static final long WORK_NEW = 14_000_000;
	static final long CUT_STAGE = 19_000_000;
	/**
	 * What the cut's stage may reach with what is left after its shares (the second round of its edits and items) until CUT_EARLY
	 * seconds in, before the crack starts.
	 */
	static final long CUT_TOP = 17_000_000;
	static final float CUT_EARLY = 0.6f;
	static final long REST_STAGE = 12_000_000;
	static final long PASS_STAGE = 9_500_000;
	static final long CUT_CHUNK = 7_000_000;
	/**
	 * About what a lined column of the cut costs with its relief's runs (the main fault's are lined far deeper); the most a stage of
	 * the cut is let reach by beginning a chunk's edits, once it has spent CUT_FRESH (before that a chunk is always begun).
	 */
	static final long CUT_WALL_ABOUT = 44_000;
	static final long CUT_MAIN_ABOUT = 72_000;
	static final long CUT_MOST = 25_500_000;
	static final long CUT_FRESH = 6_000_000;
	static final long HARD = 21_000_000;
	static final int BIOME_SINK = 8;
	static final float BIOME_AT = EqPlates.EQ_STILL + 0.3f;
	static final int BIOME_CHUNKS = 2;
	/** The overworld's biomes of the land (the game's `#minecraft:is_overworld` less the caves'). */
	static final String[] BIOMES = {
		"mushroom_fields", "deep_frozen_ocean", "frozen_ocean", "deep_cold_ocean", "cold_ocean", "deep_ocean", "ocean", "deep_lukewarm_ocean",
		"lukewarm_ocean", "warm_ocean", "stony_shore", "swamp", "mangrove_swamp", "snowy_slopes", "snowy_plains", "snowy_beach",
		"windswept_gravelly_hills", "grove", "windswept_hills", "snowy_taiga", "windswept_forest", "taiga", "plains", "meadow", "beach", "forest",
		"old_growth_spruce_taiga", "flower_forest", "birch_forest", "dark_forest", "pale_garden", "savanna_plateau", "savanna", "jungle", "badlands",
		"desert", "wooded_badlands", "jagged_peaks", "stony_peaks", "frozen_river", "river", "ice_spikes", "dappled_forest", "old_growth_pine_taiga",
		"sunflower_plains", "old_growth_birch_forest", "sparse_jungle", "bamboo_jungle", "eroded_badlands", "windswept_savanna", "cherry_grove",
		"frozen_peaks",
	};
	static final float CUT_LOOK = 6.0f;
	static final float CUT_SPLIT = 0.6f;
	static final float SLACK = 1.4f;
	static final float SQRT_2 = 1.41421356237309504880f;
	static final float LEAD = 0.35f;
	static final int EQ_WAITING = 120_000;
	static final int CANYON_REACH = 26;
	static final int SCREE_MAX = 8;
	static final int HIDE = 9;
	static final int FALLS = 75;
	/**
	 * The water the main fault cuts into, for the pass (shaders/earthquake.wgsl's `eq_falls`): from word EQ_WF of the pass's table
	 * the count, a spare, two spares, then where they all lie (the middle x, z from the target block's corner and how far round it);
	 * from EQ_WF + 8, EQ_WF_STRIDE words a fall: its two ends along the edge (x, z from the corner), the water's surface and where it
	 * falls to (over the target's ground), its plate (-1 none), when it starts, which side of its line it falls to, its ends' fault
	 * coordinates, whether each end is the water's own (1 and 2; and from 4 up its water's tint once the world has said it, six bits
	 * each of red, green and blue: `fallTint`), the plate what it lands on goes with and one more (0 none: it lands on what stays
	 * where it is), how deep the water behind it stands.
	 */
	static final int EQ_WF = 4608;
	static final int EQ_WF_STRIDE = 16;
	static final int EQ_WF_MAX = 64;
	/** A fall's most length along the edge (a longer run of water is laid in pieces), and the least a run of water is drawn as one. */
	static final float EQ_WF_LEN = 20.0f;
	static final int EQ_WF_MIN = 4;
	/** The most pieces made of one edit's columns. */
	static final int EQ_WF_CALL = 4;
	/**
	 * A water's tint (0xRRGGBB, 0 not known) as a fall's word carries it: six bits a channel, never 0. 0: not known, or the default
	 * blue the pass draws without it.
	 */
	static int fallTint(int rgb) {
		if (rgb == 0 || rgb == 0x3F76E4) {
			return 0;
		}
		int r = ((rgb >>> 16 & 0xff) * 63 + 127) / 255, g = ((rgb >>> 8 & 0xff) * 63 + 127) / 255, b = ((rgb & 0xff) * 63 + 127) / 255;
		return Math.max(r << 12 | g << 6 | b, 1);
	}

	/**
	 * The blocks the land's read names with their properties (`Columns.withStates`), so they are written at rest as they stood: what
	 * is built in shapes and what faces a way. A plate moves by a whole block and never turns, so a state read is the state written.
	 * Everything else is read by its name alone and written plain, as the rest of the land's work expects (water and lava as sources,
	 * leaves kept, a two-block plant's halves and a lying log's axis worked out). Logs only where they lie (a standing one is plain,
	 * the trees' own). The Rust's list (eq_land.rs's EQ_STATES), each as `fill ... replace` takes a block.
	 */
	static final String[] EQ_STATES = {
		"#minecraft:stairs", "#minecraft:slabs", "#minecraft:fences", "#minecraft:fence_gates", "#minecraft:walls", "#minecraft:doors",
		"#minecraft:trapdoors", "#minecraft:beds", "#minecraft:buttons", "#minecraft:pressure_plates", "#minecraft:all_signs", "#minecraft:banners",
		"#minecraft:rails", "#minecraft:candles", "#minecraft:campfires", "#minecraft:shulker_boxes", "#minecraft:anvil", "#minecraft:crops",
		"#minecraft:logs[axis=x]", "#minecraft:logs[axis=z]", "minecraft:iron_bars", "minecraft:glass_pane", "minecraft:white_stained_glass_pane",
		"minecraft:orange_stained_glass_pane", "minecraft:magenta_stained_glass_pane", "minecraft:light_blue_stained_glass_pane",
		"minecraft:yellow_stained_glass_pane", "minecraft:lime_stained_glass_pane", "minecraft:pink_stained_glass_pane",
		"minecraft:gray_stained_glass_pane", "minecraft:light_gray_stained_glass_pane", "minecraft:cyan_stained_glass_pane",
		"minecraft:purple_stained_glass_pane", "minecraft:blue_stained_glass_pane", "minecraft:brown_stained_glass_pane",
		"minecraft:green_stained_glass_pane", "minecraft:red_stained_glass_pane", "minecraft:black_stained_glass_pane",
		"minecraft:white_glazed_terracotta", "minecraft:orange_glazed_terracotta", "minecraft:magenta_glazed_terracotta",
		"minecraft:light_blue_glazed_terracotta", "minecraft:yellow_glazed_terracotta", "minecraft:lime_glazed_terracotta",
		"minecraft:pink_glazed_terracotta", "minecraft:gray_glazed_terracotta", "minecraft:light_gray_glazed_terracotta",
		"minecraft:cyan_glazed_terracotta", "minecraft:purple_glazed_terracotta", "minecraft:blue_glazed_terracotta",
		"minecraft:brown_glazed_terracotta", "minecraft:green_glazed_terracotta", "minecraft:red_glazed_terracotta",
		"minecraft:black_glazed_terracotta", "minecraft:ladder", "minecraft:wall_torch", "minecraft:soul_wall_torch", "minecraft:redstone_wall_torch",
		"minecraft:lever", "minecraft:lantern", "minecraft:soul_lantern", "minecraft:bell", "minecraft:grindstone", "minecraft:stonecutter",
		"minecraft:loom", "minecraft:composter", "minecraft:carved_pumpkin", "minecraft:jack_o_lantern", "minecraft:hay_block", "minecraft:bone_block",
		"minecraft:quartz_pillar", "minecraft:purpur_pillar", "minecraft:end_rod", "minecraft:lightning_rod", "minecraft:farmland", "minecraft:chest",
		"minecraft:trapped_chest", "minecraft:ender_chest", "minecraft:barrel", "minecraft:furnace", "minecraft:blast_furnace", "minecraft:smoker",
		"minecraft:lectern", "minecraft:hopper", "minecraft:dispenser", "minecraft:dropper", "minecraft:observer", "minecraft:piston",
		"minecraft:sticky_piston", "minecraft:repeater", "minecraft:comparator", "minecraft:redstone_wire", "minecraft:tripwire_hook",
		"minecraft:brewing_stand", "minecraft:chiseled_bookshelf",
	};

	/** Whether slabs of the low lip come away into the lake: each cut into pieces that give way from its foot up, one by one. */
	static final boolean EQ_SLABS_ON = true;
	/** The slabs of the lip beside the blocks of the low side at most (a slab's every column is lined: the cut's work). */
	static final int SLABS_SMALL = 3;
	/**
	 * The blocks of the low side (EqTrees's `EqBay`): where along the fault each is looked for, from the target; when each of those
	 * found dry goes, after the plates have come to rest (EQ_STILL), one after another, the last of them into the aftershock's surge;
	 * how far from the fault's line (in fault coordinates) their furthest column may lie (the warp keeps the lake's surface level only
	 * within its EQ_LAKE_V of it); how near the lake's ends they may come; how far from where the player stood as it fired they stay;
	 * the least their land stands over their foot; how far round one its box the land is looked at for water; a column of land looked
	 * at for the trench's edge.
	 */
	static final float[] BAY_SLOTS = {-24.0f, 24.0f, -70.0f, 70.0f, -116.0f, 116.0f};
	static final float[] BAY_GO = {0.8f, 1.4f, 2.0f, 2.6f};
	static final float BAY_REACH = 36.0f;
	static final float BAY_ENDS = 24.0f;
	static final int BAY_ME = 14;
	static final int BAY_LEAST = 14;
	static final int BAY_DRY = 2;
	static final long BAY_LOOK = 4 * 1_800;
	/** Two blocks have this many columns between their boxes at least (more than the land the cut closes as thin). */
	static final int BAY_APART = 8;
	/** Land this wide or less between two cuts is cut with them (`closeThin`). */
	static final int THIN = 5;
	/**
	 * A block's two rows' depths, the deepest that fits taken (times how far the fault runs off the world's axes), and how far the
	 * column behind its cut lies from its plate's next boundary at least (blocks): the land left behind it is wider than what the cut
	 * closes as thin.
	 */
	static final int[][] BAY_ROWS = {{5, 6}, {4, 5}, {4, 4}, {3, 4}};
	static final float BAY_BEHIND = EqPlates.EQ_CUT_HALF + (float) THIN + 1.5f;
	/** A block's column facing a seam is lined with the strata this far down from its land only (plain rock under that). */
	static final int BAY_LINED = 24;
	/** The slabs are settled without the world's word on their land this long after it was asked (none come away). */
	static final float SLABS_WAIT = 0.4f;
	/** A wall this near a block's cut has the leaves over it cleared (a step's walls are lined RELIEF_SIDE deep: as far as that). */
	static final int BAY_LEAVES = EqLandStrata.RELIEF_SIDE;
	/** How far over a block people put up a block of the land still counts as held by it (`takeIn`). */
	static final int HELD = 12;
	/** What a stage that looks for the trees that fall may spend, the read after it on the same tick included. */
	static final long TREE_TICK = 8_000_000;
	/** The most blocks thrown up off the lips as the crack passes. */
	static final int DEBRIS = 150;
	static final int FLOWS = 150;
	static final int BREACHES = 40;
	/** How many places the lakes' rims are breached in, and the water over a drop set flowing in: each several columns wide. */
	static final int BREACH_GROUPS = 6;
	static final int FLOW_GROUPS = 14;
	static final int POUR_MIN = 6;
	static final long TAKE_COL = 4_600;
	static final long EVAL = 5_800;
	static final long DECIDE_COL = 500;
	static final long PASS_COL = 120;
	static final long GAP_COL = 900;
	static final long SCREE_COL = 300;
	static final long CHUNK_COL = 2_500;
	static final long STRATA_COL = 1_500;
	static final long WALL_COL = 20_000;
	static final long CUT_RUN = 2_100;
	static final long CUT_COL = 2_200;
	static final long CRACK_NEAR = 1_800;
	static final long TREE_COL = 900;
	static final long TREE_EVAL = 100_000;
	static final long TREE_EDIT = 400_000;
	static final long TREE_KIND = 250;
	static final long LAKE_COL = 3_000;
	static final long TRENCH_LOOK = 1_800;
	static final long LYING_LOG = 1_500;
	static final int EQ_TREE_CANDS = 96;
	static final int EQ_TREE_LOOKS = 300;
	static final long TREE_READ = 4_000_000;
	static final long TREE_READ_TOP = 17_000_000;
	static final float EQ_TREE_CLUSTER = 52.0f;
	static final float EQ_TREE_SEEN = 90.0f;
	static final long TREE_DECODE = 4_000;
	static final int TREE_ROOM = 24;
	/** What a column at rest is (`Work::win`): a plate's index, or: */
	static final int W_SELF = 200;
	static final int W_GAP = 201;
	static final int LINED = 0x80;
	static final int W_CANYON = 202;
	static final int W_RUBBLE = 203;
	static final int W_LEAVE = 204;
	static final int W_UNSET = 255;
	static final int P_FIXED = 250;
	static final int P_CUT = 251;
	static final int P_LATER = 252;
	static final int P_UNSET = 255;
	/** A column not read (not loaded), a height not known. */
	static final short NOT = Short.MIN_VALUE;

	// ---- the names of the blocks read, interned (bounded by the game's blocks) ------------------------------------------------
	static final class Names {
		final List<String> list = new ArrayList<>();
		final HashMap<String, Integer> ids = new HashMap<>();
		/** The upper half of a two-block plant or door, by its lower half's id. */
		final HashMap<Integer, Integer> upper = new HashMap<>();

		int leak(String n) {
			Integer i = ids.get(n);
			if (i != null) {
				return i;
			}
			int k = list.size();
			list.add(n);
			ids.put(n, k);
			return k;
		}

		/** A name read, as the id of what is written for it: air for every kind of air, leaves that never decay. */
		int id(String n) {
			if (list.isEmpty()) {
				leak("minecraft:air");
			}
			if (isAir(n)) {
				return 0;
			}
			Integer i = ids.get(n);
			if (i != null) {
				return i;
			}
			if (n.endsWith("_leaves") && n.indexOf('[') < 0) {
				int k = leak(n + "[persistent=true]");
				ids.put(n, k);
				return k;
			}
			return leak(n);
		}

		int upperOf(int lower) {
			Integer u = upper.get(lower);
			if (u != null) {
				return u;
			}
			int k = leak(list.get(lower) + "[half=upper]");
			upper.put(lower, k);
			return k;
		}
	}

	static Names names = new Names();

	static boolean isAir(String n) {
		return n.equals("minecraft:air") || n.equals("minecraft:cave_air") || n.equals("minecraft:void_air");
	}

	static boolean isFluid(String n) {
		return n.startsWith("minecraft:water") || n.startsWith("minecraft:lava");
	}

	/**
	 * Blocks two high whose upper half the read doesn't tell (a plant's: read by its name alone): written so where one stands on
	 * another. A door is read with its properties (EQ_STATES), each half its own, and is none of these then.
	 */
	static boolean twoHigh(String n) {
		return n.endsWith("_door") || switch (n) {
			case "minecraft:tall_grass", "minecraft:large_fern", "minecraft:sunflower", "minecraft:lilac", "minecraft:rose_bush", "minecraft:peony",
					"minecraft:tall_seagrass", "minecraft:pitcher_plant" -> true;
			default -> false;
		};
	}

	static String bare(String n) {
		String b = n;
		while (b.startsWith("minecraft:")) {
			b = b.substring("minecraft:".length());
		}
		int k = b.indexOf('[');
		return k < 0 ? b : b.substring(0, k);
	}

	/** The blocks people put up (the Hurricane's block table's classes 6 and 7: the light things and the buildings), by name. */
	private static final java.util.Set<String> PUT_UP = new java.util.HashSet<>();

	static {
		try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(
				EqLand.class.getResourceAsStream("/assets/orbitallaser/data/tsunami_blocks.txt"), java.nio.charset.StandardCharsets.UTF_8))) {
			String line;
			while ((line = r.readLine()) != null) {
				if (line.startsWith("#") || line.isBlank()) {
					continue;
				}
				String[] t = line.split(" ");
				if (t[1].equals("6") || t[1].equals("7")) {
					PUT_UP.add("minecraft:" + t[0]);
				}
			}
		} catch (java.io.IOException | RuntimeException e) {
			throw new IllegalStateException("could not read tsunami_blocks.txt", e);
		}
	}

	/**
	 * What people put up (hu_blocks.rs's classes 6 and 7): to a column's ground it stands on the land as a tree does, so a wall or a
	 * roof's edge is never taken for a cliff's face and lined with rock under what shows (`movedCol`). A block the table doesn't
	 * know is the land.
	 */
	static boolean putUp(String n) {
		int b = n.indexOf('[');
		return PUT_UP.contains(b < 0 ? n : n.substring(0, b));
	}

	/** What stands on the land rather than being it: the column's ground is the first block over the highest that is not. */
	static boolean stands(String n) {
		if (isAir(n) || isFluid(n)) {
			return true;
		}
		String b = bare(n);
		return b.endsWith("_log") || b.endsWith("_wood") || b.endsWith("leaves") || b.endsWith("_stem") || b.endsWith("hyphae") || b.endsWith("_sapling")
				|| b.endsWith("_flower") || b.endsWith("_tulip") || b.endsWith("_bush") || b.endsWith("_carpet") || b.endsWith("_petals")
				|| b.endsWith("mushroom") || b.endsWith("torch") || b.contains("vine") || b.contains("bamboo") || switch (b) {
					case "short_grass", "tall_grass", "fern", "large_fern", "dandelion", "poppy", "blue_orchid", "allium", "azure_bluet", "oxeye_daisy",
							"cornflower", "lily_of_the_valley", "sunflower", "lilac", "rose_bush", "peony", "dead_bush", "sugar_cane", "cactus", "snow",
							"seagrass", "tall_seagrass", "kelp", "kelp_plant", "lily_pad", "leaf_litter", "wildflowers", "short_dry_grass", "tall_dry_grass",
							"pitcher_plant", "torchflower", "mangrove_roots", "moss_carpet", "glow_lichen", "cocoa", "bee_nest" -> true;
					default -> false;
				};
	}

	/** What a block's name is to a tree. */
	static EqTrees.Kind treeKind(String n) {
		if (isAir(n)) {
			return EqTrees.Kind.AIR;
		}
		if (isFluid(n)) {
			return EqTrees.Kind.FLUID;
		}
		String b = bare(n);
		if (b.endsWith("_log") || b.endsWith("_wood")) {
			return EqTrees.Kind.LOG;
		}
		if (b.endsWith("leaves")) {
			return EqTrees.Kind.LEAVES;
		}
		if (b.equals("vine")) {
			return EqTrees.Kind.VINE;
		}
		if (stands(n) && !b.contains("vine") && !(b.equals("cocoa") || b.equals("bee_nest") || b.equals("mangrove_roots") || b.equals("glow_lichen"))
				&& !b.endsWith("_stem") && !b.endsWith("hyphae") && !b.contains("bamboo")) {
			return EqTrees.Kind.PLANT;
		}
		return EqTrees.Kind.OTHER;
	}

	// ---- edits as the Rust's Blocks makes them (its put counts 60 + 8 a palette entry on the meter) ----------------------------

	/** `Blocks::run`: the run, counted on the meter as the Rust's put counts it (before anything is checked). */
	static void run(Blocks e, int x, int z, int y0, int y1, String name) {
		EqUtil.Meter.spend(60 + 8L * e.palette.size());
		e.put(x, z, y0, y1, name, null, false);
	}

	/** `Blocks::put` with a filter. */
	static void putOnly(Blocks e, int x, int z, int y0, int y1, String name, String only) {
		EqUtil.Meter.spend(60 + 8L * e.palette.size());
		e.put(x, z, y0, y1, name, only, false);
	}

	/** A run of `name` up column (x, z), kept in the world's height (eq_land.rs's `put`). */
	static void put(Blocks e, int x, int z, int y0, int y1, String name) {
		y0 = Math.max(y0, -64);
		y1 = Math.min(y1, 319);
		if (y1 >= y0) {
			run(e, x, z, y0, y1, name);
		}
	}

	/** Rock from y0 to y1 up column (x, z) where nothing shows: stone (deepslate under 0). */
	static void rock(Blocks e, int x, int z, int y0, int y1) {
		if (y0 < 0) {
			put(e, x, z, y0, Math.min(y1, -1), "minecraft:deepslate");
		}
		put(e, x, z, Math.max(y0, 0), y1, "minecraft:stone");
	}

	/** `-Dorbital.eq.stages=true`: every stage of the land's work that takes over 4 ms logged, with what the meter counted. */
	private static final boolean STAGE_TIMES = Boolean.getBoolean("orbital.eq.stages");

	/** `Plan::later` as the Rust's tests have it: the meter reset as the stage begins. */
	static void later(Plan p, float at, Consumer<Plan> f) {
		p.later(at, q -> {
			EqUtil.Meter.reset();
			long t0 = STAGE_TIMES ? System.nanoTime() : 0L;
			f.accept(q);
			if (STAGE_TIMES) {
				long ns = System.nanoTime() - t0;
				if (ns > 4_000_000L) {
					System.out.println("eqstage " + at + " " + ns / 1e6 + " " + EqUtil.Meter.spent() / 1e6);
					dev.orbital.Log.detail(LOG, "earthquake stage at {} s: {} ms, {}M counted", String.format(Locale.ROOT, "%.2f", at), String.format(Locale.ROOT, "%.1f", ns / 1e6),
							String.format(Locale.ROOT, "%.1f", EqUtil.Meter.spent() / 1e6));
				}
			}
		});
	}

	/** `Plan::at`: a command, counted on the meter. */
	static void at(Plan p, float t, String cmd) {
		EqUtil.Meter.spend(2_500);
		p.at(t, cmd);
	}

	// ---- what lib.rs asks of the land's work ----------------------------------------------------------------------------------
	static final class Gate {
		boolean on, done;
		int made;
		int[] sent = new int[1];
		/** The runs of every edit made so far, summed up to each. */
		final List<Integer> runs = new ArrayList<>();
	}

	static Gate gate = new Gate();
	/** The most a stage of the land's work spent (the meter). */
	static long peak;
	/** Where the player's feet really are (x, z), as the server last said (`walker`): null, no player. */
	static volatile double[] walker;
	/** Each chunk's edit at rest and when it is due, once listed (`chunkDue`). */
	static volatile Map<Long, Float> due = Map.of();

	static long chunkKey(int a, int b) {
		return ((long) a << 32) ^ (b & 0xFFFF_FFFFL);
	}

	/** Where the player's feet really are (x, z), each tick of an Earthquake (null: no player). `eq_walker`. */
	public static void walker(double[] at) {
		walker = at == null ? null : new double[] {at[0], at[1]};
	}

	/** When chunk (a, b)'s edit at rest is due (it never goes in sooner), if it has one and the chunks are listed: NaN, none. */
	public static float chunkDue(int a, int b) {
		Float t = due.get(chunkKey(a, b));
		return t == null ? Float.NaN : t;
	}

	/** Whether the land is all in the world: every chunk's edit made and gone in (true when there is no land work). `eq_land_in`. */
	public static boolean landIn() {
		Gate g = gate;
		return !g.on || (g.done && g.sent[0] >= g.made);
	}

	static void gateReset(boolean on) {
		Gate g = new Gate();
		g.on = on;
		gate = g;
		due = Map.of();
		noted = 0;
	}

	/** What `note` has said so far of this strike's land. */
	private static int noted;

	/**
	 * The land's progress in the log, each line once (the port's own, called each tick of the strike): when its edits were all
	 * made, when they were all in the world, and at rest what was still out. The client swaps the land in at rest only once it is
	 * all in (`landIn`), and gives up 2 s after: "some of it not in" there is this falling behind.
	 */
	static void note(float t) {
		Gate g = gate;
		if (dev.orbital.world.PaceTrace.ON) {
			dev.orbital.world.PaceTrace.waiting = g.on ? gateWaiting() : -1;
		}
		if (!g.on) {
			return;
		}
		if ((noted & 1) == 0 && g.done) {
			noted |= 1;
			dev.orbital.Log.detail(LOG, "earthquake land: all {} edits made by {} s ({} of them in the world)", g.made, String.format(java.util.Locale.ROOT, "%.2f", t), g.sent[0]);
		}
		if ((noted & 2) == 0 && g.done && g.sent[0] >= g.made) {
			noted |= 2;
			dev.orbital.Log.detail(LOG, "earthquake land: all in the world at {} s", String.format(java.util.Locale.ROOT, "%.2f", t));
		}
		if ((noted & 4) == 0 && t >= EqPlates.EQ_REST && !(g.done && g.sent[0] >= g.made)) {
			noted |= 4;
			dev.orbital.Log.detail(LOG, "earthquake land: at rest ({} s) {} of {} edits are in the world, {} runs wait{}", String.format(java.util.Locale.ROOT, "%.2f", t), g.sent[0], g.made,
					gateWaiting(), g.done ? "" : ", and the work is not done");
		}
	}

	static void gateMade(Plan q, float at, Blocks e) {
		Gate g = gate;
		g.made += 1;
		int n = (g.runs.isEmpty() ? 0 : g.runs.get(g.runs.size() - 1)) + e.runs.size();
		g.runs.add(n);
		q.act(at, new Plan.Edit(e));
	}

	/** The runs of the edits made and not yet in the world. */
	static int gateWaiting() {
		Gate g = gate;
		int all = g.runs.isEmpty() ? 0 : g.runs.get(g.runs.size() - 1);
		int k = Math.min(g.sent[0], g.runs.size());
		return all - (k == 0 ? 0 : g.runs.get(k - 1));
	}

	/** What the frame does about the hold and the warp (`eq_frame`): hold, warp, frames since the hold let go (this one counted). */
	public record Frame(boolean hold, boolean warp, int lag) {}

	/**
	 * What the frame does about the hold and the warp at strike second `t` (lib.rs's `frame`): `real`, the plates come to rest on land
	 * really moved; `landIn`, all of it is in; `held` the frames' seconds the hold has been on; `prevHold`, `prevLag`, the last frame's
	 * hold and frames since the hold let go.
	 */
	public static Frame frame(float t, boolean real, boolean landIn, float held, boolean prevHold, int prevLag) {
		boolean moving = t >= EqPlates.EQ_WARP_START && t < EqPlates.EQ_WARP_END;
		if (!real) {
			return new Frame(false, moving, 0);
		}
		boolean outOfTime = held >= EQ_HOLD_MAX;
		boolean hold = t >= EQ_HOLD_START && !outOfTime && !(t >= EqPlates.EQ_REST && landIn);
		int lag = hold ? 0 : prevHold ? 1 : prevLag > 0 ? Math.min(prevLag + 1, 255) : 0;
		// (the hold run out before rest, as on a server far behind: the real land shows at rest, so the warp goes too)
		if (outOfTime && t < EqPlates.EQ_REST) {
			return new Frame(false, false, lag);
		}
		boolean warp = (moving || hold || (lag > 0 && lag <= EQ_SWAP_LAG)) && t >= EqPlates.EQ_WARP_START;
		return new Frame(hold, warp, lag);
	}

	// ---- the slabs of the lip ------------------------------------------------------------------------------------------------
	// (which lurch each goes with: the early ones; a slab stands free in the trench from the crack until it goes, and one left
	// standing to the climax is a thin tower for a quarter of a minute)
	private static final int[] KS = {0, 1, 2, 0, 1, 3, 2, 1, 0, 2};
	private static final float TO_DEG = 57.2957795130823208767981548141051703f;
	private static final float TO_RAD = (float) Math.PI / 180.0f;

	/**
	 * The slabs of the low side's lip that come away (`find_slabs`): up to EQ_SLABS boxes of columns inside the main fault's trench
	 * along the lake, on its low side.
	 */
	static List<EqTrees.EqSlab> findSlabs(EqPlates pl, List<EqTrees.EqSlab> bays) {
		int lake = pl.lake();
		List<EqTrees.EqSlab> out = new ArrayList<>();
		if (lake == Integer.MIN_VALUE) {
			return out;
		}
		float[] f = pl.fdir;
		float end = pl.faultLakeEnd();
		float[] n = {-f[1], f[0]};
		int dir;
		int[] e, a;
		if (Math.abs(n[0]) >= Math.abs(n[1])) {
			if (n[0] > 0.0f) {
				dir = 0;
				e = new int[] {1, 0};
			} else {
				dir = 1;
				e = new int[] {-1, 0};
			}
			a = new int[] {0, 1};
		} else if (n[1] > 0.0f) {
			dir = 2;
			e = new int[] {0, 1};
			a = new int[] {1, 0};
		} else {
			dir = 3;
			e = new int[] {0, -1};
			a = new int[] {1, 0};
		}
		for (int i = 0; i < EqTrees.EQ_SLABS; i++) {
			// (as many as may come away and two more, should some stand over water)
			if (!bays.isEmpty() && out.size() >= SLABS_SMALL + 2) {
				break;
			}
			EqUtil.Meter.spend(1_200_000);
			int h = EqUtil.h(pl.seed, 700 + i, 31);
			float u = ((float) i - 4.5f) * (0.95f * end / (float) EqTrees.EQ_SLABS) + (float) Integer.remainderUnsigned(h, 7) - 3.0f;
			int deep = 4 + (h >>> 4) % 3;
			int[] g = pl.unbent(u, -0.6f * EqPlates.EQ_WIDE);
			SlabProbe sp = new SlabProbe(pl, g, e, a, end);
			int k0 = Integer.MIN_VALUE, k1 = Integer.MIN_VALUE;
			for (int k = -18; k <= 18; k++) {
				int[] c = sp.at(k, 0);
				EqPlates.Probe p = pl.trenchProbe(c[0], c[1]);
				if (p != null && p.low() && p.inside() >= 2.0f && p.inside() < 2.0f + (float) deep) {
					if (k0 == Integer.MIN_VALUE) {
						k0 = k;
					}
					k1 = k;
				}
			}
			if (k0 == Integer.MIN_VALUE) {
				continue;
			}
			int kc = (k0 + k1) / 2;
			int ka = kc, kb = kc, ja = 0, jb = 0;
			if (!sp.all(ka, kb, ja, jb)) {
				continue;
			}
			int lng = 8 + (h >>> 8) % 5, wide = deep + 1;
			while (true) {
				boolean grew = false;
				if (jb - ja + 1 < lng && sp.all(ka, kb, ja, jb + 1)) {
					jb += 1;
					grew = true;
				}
				if (jb - ja + 1 < lng && sp.all(ka, kb, ja - 1, jb)) {
					ja -= 1;
					grew = true;
				}
				if (kb - ka + 1 < wide && sp.all(ka, kb + 1, ja, jb)) {
					kb += 1;
					grew = true;
				}
				if (kb - ka + 1 < wide && sp.all(ka - 1, kb, ja, jb)) {
					ka -= 1;
					grew = true;
				}
				if (!grew) {
					break;
				}
			}
			if (jb - ja + 1 < 4 || kb - ka + 1 < 3) {
				continue;
			}
			int[] c0 = sp.at(ka, ja), c1 = sp.at(kb, jb);
			int[] lo = {Math.min(c0[0], c1[0]), Math.min(c0[1], c1[1])}, hi = {Math.max(c0[0], c1[0]), Math.max(c0[1], c1[1])};
			// (clear of the one before by a few columns)
			boolean clash = false;
			for (EqTrees.EqSlab s : out) {
				if (lo[0] <= s.hi()[0] + 3 && s.lo()[0] <= hi[0] + 3 && lo[1] <= s.hi()[1] + 3 && s.lo()[1] <= hi[1] + 3) {
					clash = true;
					break;
				}
			}
			if (clash) {
				continue;
			}
			// (and of the blocks of the low side: two columns of open trench between it and any piece of one)
			for (EqTrees.EqSlab s : bays) {
				if (!(lo[0] <= s.hi()[0] + 2 && s.lo()[0] <= hi[0] + 2 && lo[1] <= s.hi()[1] + 2 && s.lo()[1] <= hi[1] + 2)) {
					continue;
				}
				EqUtil.Meter.spend(100L * ((hi[0] - lo[0] + 5) * (hi[1] - lo[1] + 5)));
				for (int x = lo[0] - 2; x <= hi[0] + 2 && !clash; x++) {
					for (int z = lo[1] - 2; z <= hi[1] + 2; z++) {
						if (s.piece(x, z) >= 0) {
							clash = true;
							break;
						}
					}
				}
				if (clash) {
					break;
				}
			}
			if (clash) {
				continue;
			}
			int[] mid = {(lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2};
			int plate = pl.column(mid[0], mid[1]);
			if (plate < 0) {
				continue;
			}
			float t0 = pl.lurch(plate, KS[i]).t() + 0.25f + 0.5f * (float) ((h >>> 12) & 255) / 255.0f;
			int yb = lake + 2;
			float sunk = pl.disp(plate, t0 + 0.5f * EqTrees.EQ_SLAB_T)[1];
			float tall = Math.max((float) (pl.block[1] + 8 - yb) + sunk, 6.0f);
			EqPlates.Probe mp = pl.trenchProbe(mid[0], mid[1]);
			float room = (mp == null ? 8.0f : 2.0f * pl.mainHalf(mp.u()) - mp.inside()) + 19.0f * pl.share(plate, t0);
			float amax = Math.min((float) Math.asin(RustMath.clampF((room - 3.0f) / tall, 0.1f, 0.96f)) * TO_DEG, 72.0f);
			float fall = tall * EqUtil.cos(amax * TO_RAD) + (float) (deep + 1) * EqUtil.sin(amax * TO_RAD) + 5.0f;
			out.add(new EqTrees.EqSlab(lo, hi, yb, dir, plate, t0, amax, fall));
		}
		return out;
	}

	/**
	 * The low side's last column of land before the main fault's trench in the line of columns `a` along (axis `al`; `ac` the axis
	 * across, `e` the way along it toward the trench), found from a guess `k`: Integer.MIN_VALUE if the trench's low edge is not found
	 * near it (`bay_edge`).
	 */
	private static int bayEdge(EqPlates pl, int al, int ac, int e, int a, int k) {
		// (toward the edge by how far off it the guess lies, a few times: the land's bending moves it by up to a dozen)
		for (int n = 0; n < 4; n++) {
			EqPlates.Probe p = bayLook(pl, al, ac, a, k);
			if (p == null) {
				return Integer.MIN_VALUE;
			}
			float d = p.low() ? -p.inside() : p.inside() - 2.0f * pl.mainHalf(p.u());
			int step = (int) d;
			if (step == 0) {
				break;
			}
			k += e * Math.max(-14, Math.min(14, step));
		}
		int n = 0;
		while (!bayLand(pl, al, ac, a, k)) {
			k -= e;
			n += 1;
			if (n > 8) {
				return Integer.MIN_VALUE;
			}
		}
		while (bayLand(pl, al, ac, a, k + e)) {
			k += e;
			n += 1;
			if (n > 16) {
				return Integer.MIN_VALUE;
			}
		}
		return k;
	}

	private static EqPlates.Probe bayLook(EqPlates pl, int al, int ac, int a, int k) {
		EqUtil.Meter.spend(BAY_LOOK);
		int[] c = new int[2];
		c[al] = a;
		c[ac] = k;
		return pl.trenchProbe(c[0], c[1]);
	}

	private static boolean bayLand(EqPlates pl, int al, int ac, int a, int k) {
		EqPlates.Probe p = bayLook(pl, al, ac, a, k);
		return p != null && p.low() && p.inside() <= 0.0f;
	}

	/**
	 * The blocks of the low side that may go into the lake (`find_bays`; EqTrees's `EqBay`): one looked for at each of BAY_SLOTS
	 * along the fault, 26 to 34 blocks long by it in two or three pieces, two rows deep (8 to 12 back from its front, across the
	 * fault: BAY_ROWS). Each piece's front is laid along the trench's low edge as the land's bending has it there: never more than
	 * EQ_BAY_FRONT columns of land before it, at most one of its columns out in the trench. All of one on the low side's own plate,
	 * short of the lake's ends, within BAY_REACH of the fault's line, BAY_BEHIND of its plate's land left behind it. When each goes
	 * is settled with which stand dry (`settleSlabs`).
	 */
	static List<EqTrees.EqSlab> findBays(EqPlates pl) {
		List<EqTrees.EqSlab> out = new ArrayList<>();
		int lake = pl.lake();
		if (lake == Integer.MIN_VALUE) {
			return out;
		}
		float[] f = pl.fdir;
		float end = pl.faultLakeEnd();
		float[] n = {-f[1], f[0]};
		int dir = Math.abs(n[0]) >= Math.abs(n[1]) ? (n[0] > 0.0f ? 0 : 1) : n[1] > 0.0f ? 2 : 3;
		EqTrees.EqSlab shape = new EqTrees.EqSlab(new int[2], new int[2], lake + 2, dir, 0, 0.0f, 0.0f, 0.0f);
		int[] ax = shape.axes();
		int al = ax[0], ac = ax[1], e = ax[2];
		// (how far across the fault's line moves a column along)
		float slope = f[ac] / f[al];
		float stretch = EqUtil.sqrt(1.0f + slope * slope);
		for (int i = 0; i < BAY_SLOTS.length; i++) {
			int h = EqUtil.h(pl.seed, 740 + i, 31);
			float u = BAY_SLOTS[i] + (float) Integer.remainderUnsigned(h, 5) - 2.0f;
			int cols0 = (int) RustMath.roundF((26.0f + (float) ((h >>> 4) % 9)) / stretch);
			int np = cols0 >= 31 ? 3 : 2;
			int w = Math.max(6, Math.min(15, (cols0 + 1) / np - 1));
			int cols = np * (w + 1) - 1;
			if (Math.abs(u) + 0.5f * (float) cols * stretch > end - BAY_ENDS) {
				continue;
			}
			int shear = (int) RustMath.roundF(32.0f * slope);
			EqTrees.EqBay bay = new EqTrees.EqBay(w, shear, new int[] {1, 0}, 0, new int[4]);
			// (the trench's low edge along it, a column each side too)
			int[] g = pl.unbent(u, -(pl.mainHalf(u) + 1.0f));
			int a0 = g[al] - cols / 2;
			int[] land = new int[cols + 2];
			int have = 0;
			for (int j = -1; j <= cols; j++) {
				int guess = have > 0 ? land[have - 1] : g[ac] + (int) RustMath.roundF(slope * (float) (j - cols / 2));
				int k = bayEdge(pl, al, ac, e, a0 + j, guess);
				if (k == Integer.MIN_VALUE) {
					break;
				}
				land[have++] = k;
			}
			if (have < cols + 2) {
				continue;
			}
			// (each piece's front at its first column: the furthest back of its columns' edges, or a column further out where more
			// than EQ_BAY_FRONT of land would be left before it)
			int[] base = new int[4];
			boolean fits = true;
			for (int p = 0; p < np; p++) {
				int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
				for (int jr = -1; jr <= w; jr++) {
					int at = (land[p * (w + 1) + jr + 1] - bay.sheared(Math.max(0, Math.min(w - 1, jr)))) * e;
					lo = Math.min(lo, at);
					hi = Math.max(hi, at);
				}
				fits &= hi - lo <= EqTrees.EQ_BAY_FRONT + 1;
				base[p] = e * Math.max(lo, hi - EqTrees.EQ_BAY_FRONT);
			}
			if (!fits) {
				continue;
			}
			int f0 = Integer.MAX_VALUE, f1 = Integer.MIN_VALUE;
			for (int p = 0; p < np; p++) {
				for (int v : new int[] {base[p] + bay.sheared(0), base[p] + bay.sheared(w - 1)}) {
					f0 = Math.min(f0, v);
					f1 = Math.max(f1, v);
				}
			}
			// (as deep as leaves BAY_BEHIND of its plate's land behind it: the low side's first step is some 26 wide)
			int plate = -1, k0 = 0, k1 = 0;
			for (int[] rows : BAY_ROWS) {
				bay = bay.with(new int[] {(int) RustMath.roundF((float) rows[0] * stretch), (int) RustMath.roundF((float) rows[1] * stretch)}, 0);
				// (the box round its pieces, the deepest of them)
				int deep = 0;
				for (int p = 0; p < np; p++) {
					deep = Math.max(deep, bay.deepOf(p));
				}
				int c0 = e > 0 ? f0 - deep + 1 : f0, c1 = e > 0 ? f1 : f1 + deep - 1;
				if (c1 - c0 > 60) {
					continue;
				}
				// (all of it and what is cut round it on one plate of the low side that sinks, within reach of the fault's line, its
				// plate's land behind it)
				EqUtil.Meter.spend(10 * EVAL);
				// (two columns behind its pieces at its ends and its middle, and its middle's front)
				int[][] corners = {bayAt(bay, al, ac, e, a0, base, w, 0, 0, -2, true), bayAt(bay, al, ac, e, a0, base, w, np - 1, w - 1, 2, true),
					bayAt(bay, al, ac, e, a0, base, w, np / 2, w / 2, 0, true), bayAt(bay, al, ac, e, a0, base, w, np / 2, w / 2, 0, false)};
				int pt = pl.column(corners[2][0], corners[2][1]);
				if (pt < 0) {
					continue;
				}
				boolean ok = pl.offset(pt)[1] < 0;
				for (int[] c : corners) {
					ok &= pl.column(c[0], c[1]) == pt;
				}
				if (!ok) {
					continue;
				}
				for (int q = 0; q < 3 && ok; q++) {
					float lx = (float) (corners[q][0] - pl.block[0]) + 0.5f, lz = (float) (corners[q][1] - pl.block[2]) + 0.5f;
					ok = !(Math.abs(pl.faultUv(new float[] {lx, lz})[1]) > BAY_REACH || pl.whereAt(lx, lz).edge() < BAY_BEHIND);
				}
				if (!ok) {
					continue;
				}
				plate = pt;
				k0 = c0;
				k1 = c1;
				break;
			}
			if (plate < 0) {
				continue;
			}
			int[] fronts = new int[4];
			for (int p = 0; p < np; p++) {
				fronts[p] = base[p] - k0;
			}
			bay = new EqTrees.EqBay(bay.w(), bay.shear(), bay.rows(), bay.lava(), fronts);
			int[] lo = new int[2], hi = new int[2];
			lo[al] = a0;
			hi[al] = a0 + cols - 1;
			lo[ac] = k0;
			hi[ac] = k1;
			// (clear of the ones before)
			boolean clash = false;
			for (EqTrees.EqSlab s : out) {
				if (lo[0] <= s.hi()[0] + BAY_APART && s.lo()[0] <= hi[0] + BAY_APART && lo[1] <= s.hi()[1] + BAY_APART && s.lo()[1] <= hi[1] + BAY_APART) {
					clash = true;
					break;
				}
			}
			if (clash) {
				continue;
			}
			out.add(new EqTrees.EqSlab(lo, hi, lake + 2, dir, plate, 0.0f, bay.packFronts(), bay.pack()));
		}
		return out;
	}

	private static int[] bayAt(EqTrees.EqBay bay, int al, int ac, int e, int a0, int[] base, int w, int p, int jr, int da, boolean back) {
		int[] c = new int[2];
		c[al] = a0 + p * (w + 1) + jr + da;
		c[ac] = base[p] + bay.sheared(jr) - (back ? e * (bay.deepOf(p) + 1) : 0);
		return c;
	}

	/**
	 * The columns asked of the world for a block before it is settled (`bay_asked`): every column of its pieces (its lining's top
	 * follows its land), and every other one of the line BAY_DRY round its box (water beside it): x0, z0, x1, z1, ...
	 */
	static int[] bayAsked(EqTrees.EqSlab s) {
		int m = BAY_DRY;
		int x0 = s.lo()[0] - m, z0 = s.lo()[1] - m, x1 = s.hi()[0] + m, z1 = s.hi()[1] + m;
		EqLandCut.IntList out = new EqLandCut.IntList();
		for (int z = s.lo()[1]; z <= s.hi()[1]; z++) {
			for (int x = s.lo()[0]; x <= s.hi()[0]; x++) {
				if (s.piece(x, z) >= 0) {
					out.add(x);
					out.add(z);
				}
			}
		}
		for (int x = x0; x <= x1; x++) {
			if (Math.floorMod(x, 2) == 0) {
				out.add(x);
				out.add(z0);
				out.add(x);
				out.add(z1);
			}
		}
		for (int z = z0 + 1; z < z1; z++) {
			if (Math.floorMod(z, 2) == 0) {
				out.add(x0);
				out.add(z);
				out.add(x1);
				out.add(z);
			}
		}
		EqUtil.Meter.spend(120L * ((x1 - x0 + 1) * (z1 - z0 + 1)));
		return java.util.Arrays.copyOf(out.a, out.n);
	}

	/** When the crack reaches a block: the main fault's column nearest before the middle of its front (`bay_time`). */
	static float bayTime(EqPlates pl, EqTrees.EqSlab s) {
		int[] ax = s.axes();
		int al = ax[0], ac = ax[1], e = ax[2];
		int[] c = new int[2];
		c[al] = (s.lo()[al] + s.hi()[al]) / 2;
		int from = e > 0 ? s.hi()[ac] : s.lo()[ac];
		for (int t = 0; t <= 14; t++) {
			c[ac] = from + e * t;
			EqUtil.Meter.spend(2 * EVAL);
			EqPlates.Fault ft = pl.faultAt(c[0], c[1]);
			if (ft != null && ft.main() && !ft.crack()) {
				return ft.at();
			}
		}
		return EqPlates.EQ_CRACK;
	}

	/**
	 * A block's columns that are cut (`bay_columns`): its pieces' (third 1) and the open ones round and between them (0), as
	 * `EqSlab.piece` and `EqSlab.cuts` name them, found by spreading from its pieces' columns: {x, z, piece} each.
	 */
	static List<int[]> bayColumns(EqTrees.EqSlab s) {
		int[] ax = s.axes();
		int al = ax[0], ac = ax[1], e = ax[2];
		int m = EqTrees.EQ_BAY_FRONT + 1;
		int x0 = s.lo()[0] - m, z0 = s.lo()[1] - m;
		int w = s.hi()[0] - s.lo()[0] + 1 + 2 * m, d = s.hi()[1] - s.lo()[1] + 1 + 2 * m;
		byte[] grid = new byte[w * d];
		EqUtil.Meter.spend(600L * (w * d));
		for (int z = s.lo()[1]; z <= s.hi()[1]; z++) {
			for (int x = s.lo()[0]; x <= s.hi()[0]; x++) {
				if (s.piece(x, z) < 0) {
					continue;
				}
				grid[(z - z0) * w + x - x0] = 2;
				// (a column round it, and EQ_BAY_FRONT before it and before the ones beside it along the fault)
				for (int da = -1; da <= 1; da++) {
					for (int dk = -1; dk <= EqTrees.EQ_BAY_FRONT; dk++) {
						int[] c = {x, z};
						c[al] += da;
						c[ac] += e * dk;
						int gi = (c[1] - z0) * w + c[0] - x0;
						grid[gi] = (byte) Math.max(grid[gi], 1);
					}
				}
			}
		}
		List<int[]> out = new ArrayList<>();
		for (int i = 0; i < w * d; i++) {
			if (grid[i] > 0) {
				out.add(new int[] {x0 + i % w, z0 + i / w, grid[i] == 2 ? 1 : 0});
			}
		}
		return out;
	}

	/** find_slabs's `at`, `good`, `ok` and `all`. */
	private static final class SlabProbe {
		final EqPlates pl;
		final int[] g, e, a;
		final float end;
		final HashMap<Long, Boolean> seen = new HashMap<>();

		SlabProbe(EqPlates pl, int[] g, int[] e, int[] a, float end) {
			this.pl = pl;
			this.g = g;
			this.e = e;
			this.a = a;
			this.end = end;
		}

		int[] at(int k, int j) {
			return new int[] {g[0] + k * e[0] + j * a[0], g[1] + k * e[1] + j * a[1]};
		}

		boolean good(int[] c, float least) {
			EqPlates.Probe p = pl.trenchProbe(c[0], c[1]);
			return p != null && p.low() && p.inside() >= least && Math.abs(p.u()) < end - 4.0f;
		}

		boolean ok(int k, int j) {
			return seen.computeIfAbsent(chunkKey(k, j), kk -> good(at(k, j), 0.8f));
		}

		boolean all(int ka, int kb, int ja, int jb) {
			for (int k = ka - 1; k <= kb + 1; k++) {
				for (int j = ja - 1; j <= jb + 1; j++) {
					if (!ok(k, j)) {
						return false;
					}
				}
			}
			return true;
		}
	}

	// ---- the stages ------------------------------------------------------------------------------------------------------------

	/** One stage of the land's work (`eq_work`). */
	static void work(Plan q, EqLandWork w, float now0) {
		float now = Math.max(now0, Plan.clock);
		boolean more = w.stage(q, now);
		w.giveFalls(q, now);
		long spent = EqUtil.Meter.spent();
		peak = Math.max(peak, spent);
		if (more && now < EqPlates.EQ_REST + 6.0f) {
			float next = now + 0.05f;
			later(q, next, qq -> work(qq, w, next));
		} else {
			// (all of it made: what it held let go here)
			gate.done = true;
		}
	}

	/** A falling block let go from a cliff's edge. */
	record Fall(int x, int y, int z, int dx, int dz, String name) {}

	/** A command and its time after the swap. */
	record Timed(float t, String cmd) {}

	/** An edit and its time. */
	record TimedEdit(float t, Blocks e) {}

	static final float POST_T0 = 0.45f;
	static final float POST_LEN = 8.5f;
	static final float POST_AHEAD = 0.25f;
	static final int POST_RUNS = 4_000;

	/**
	 * What is done once the land is at rest (`afterwards`), worked out with the last chunk and played from the swap (`postSwap`): lake
	 * rims breached and water over a drop set flowing, rock let go off the cliffs' edges, the rubble and scree coming down.
	 */
	static void afterwards(Plan q, EqLandWork wk) {
		int seed = wk.pl.seed;
		List<Timed> cmds = new ArrayList<>();
		// (water let through in a few places several columns wide, never a column alone here and there: one column of water down a
		// cliff is a thin strip, a run of them falls as a sheet. Round each place picked, the others of its kind within `reach`
		// columns of it, up to `cap` in all.)
		List<int[]> breachAt = new ArrayList<>();
		for (int[] b : wk.breaches) {
			breachAt.add(new int[] {b[0], b[1]});
		}
		List<int[]> breaches = new ArrayList<>();
		for (int k : groups(seed, breachAt, BREACH_GROUPS, 3, BREACHES, 1)) {
			breaches.add(wk.breaches.get(k));
		}
		for (int k = 0; k < breaches.size(); k++) {
			int[] b = breaches.get(k);
			cmds.add(new Timed(0.6f + 0.06f * (float) k, "fill " + b[0] + " " + b[2] + " " + b[1] + " " + b[0] + " " + b[3] + " " + b[1] + " minecraft:air"));
		}
		List<int[]> flowAt = new ArrayList<>();
		for (int[] f : wk.flows) {
			flowAt.add(new int[] {f[0], f[2]});
		}
		int[] flows = groups(seed, flowAt, FLOW_GROUPS, 3, Math.max(0, FLOWS - breaches.size()), 2);
		// (water runs in: it is heard, from POUR_MIN places up)
		if (breaches.size() + flows.length >= POUR_MIN) {
			EqSounds.pour(q, wk.pl);
		}
		dev.orbital.Log.detail(LOG, "earthquake: water set flowing at {} places", breaches.size() + flows.length);
		List<int[]> flowsPicked = new ArrayList<>(flows.length); // [port] (settleWater sets the rest flowing)
		for (int k = 0; k < flows.length; k++) {
			int[] f = wk.flows.get(flows[k]);
			flowsPicked.add(f);
			// (two a tick: the water's updates spread out)
			float t = 0.3f + 0.025f * (float) k;
			cmds.add(new Timed(t, "setblock " + f[0] + " " + f[1] + " " + f[2] + " minecraft:stone"));
			cmds.add(new Timed(t + 0.05f, "setblock " + f[0] + " " + f[1] + " " + f[2] + " minecraft:air"));
		}
		int want = Math.min(FALLS, wk.falls.size());
		int[] falls = pick(seed, wk.falls.size(), want, 3);
		for (int k = 0; k < falls.length; k++) {
			Fall fl = wk.falls.get(falls[k]);
			float u = (float) k / (float) Math.max(want, 1);
			float t = 0.25f + 9.0f * u * u * u;
			int h = EqUtil.h(seed, 0xfa11, k);
			float v = 0.18f + 0.12f * (float) Integer.remainderUnsigned(h, 100) / 100.0f;
			cmds.add(new Timed(t, "setblock " + fl.x() + " " + fl.y() + " " + fl.z() + " minecraft:air"));
			cmds.add(new Timed(t, "summon minecraft:falling_block " + f2((double) fl.x() + 0.5) + " " + fl.y() + " " + f2((double) fl.z() + 0.5)
					+ " {BlockState:" + Plan.fallingState(fl.name()) + ",Time:1,DropItem:0b,Motion:[" + f2((float) fl.dx() * v) + ",0.12,"
					+ f2((float) fl.dz() * v) + "]}"));
		}
		EqUtil.Meter.spend(2_500L * cmds.size());
		wk.falls = new ArrayList<>();
		wk.flows = new ArrayList<>();
		wk.breaches = new ArrayList<>();
		List<EqLandWork.Post> post = wk.post;
		wk.post = new ArrayList<>();
		post.sort((x, y) -> EqUtil.cmp(x.along(), y.along()));
		float n = (float) Math.max(post.size(), 1);
		List<TimedEdit> edits = new ArrayList<>(post.size());
		for (int k = 0; k < post.size(); k++) {
			float s = (float) k / n;
			edits.add(new TimedEdit(POST_T0 + POST_LEN * (s * s), post.get(k).e()));
		}
		settleWater(wk, flowsPicked, cmds, edits);
		later(q, EqPlates.EQ_REST, qq -> postSwap(qq, cmds, edits, EqPlates.EQ_REST));
	}

	/** [port] When the water is settled, after the swap: once the rubble is down (POST_T0 + POST_LEN), the falls' picture over. */
	static final float SETTLE_T = POST_T0 + POST_LEN + 0.5f;
	/** [port] The most places of water over a drop set flowing at SETTLE_T (two commands each). */
	static final int SETTLE_FLOWS = 2_000;
	/** [port] How far over and under a column's seals settleWater looks for them (blocks). */
	static final int SETTLE_MARGIN = 48;
	/**
	 * [port] Whether settleWater runs: `-Dorbital.earthquake.settle=off`, or the Rust's land for parity (`-Dorbital.land.fluidcols=off`,
	 * PARITY_FLUIDCOLS=off compare.py), leaves the water as Horizon does.
	 */
	static final boolean SETTLE = !"off".equals(System.getProperty("orbital.earthquake.settle")) && dev.orbital.land.Land.FLUID_COLS;

	/**
	 * [port] The water left standing as walls once the land is at rest (the port's own; Horizon leaves it as it is): the seals that
	 * draw nothing beside a cut (`seals`, the lining's rims and those its plates carried), which no breach opened, turned to rock as
	 * the cut's wall is, so the lake ends at a bank of rock and not at a sheet of water standing in the air (a barrier is no
	 * occluder: the water draws its face against it; 2,846 columns of such walls up to 37 tall in one strike across a sea); and the
	 * water over a drop that `flows` did not pick (`stillEdges`) set flowing as those it picked are (a block changed beside it), so it
	 * pours down rather than standing as a still face (367 columns up to 20 tall). The breaches stay open: their fills of air come
	 * first, and the rock goes only where a barrier still is.
	 */
	static void settleWater(EqLandWork wk, List<int[]> flowsPicked, List<Timed> cmds, List<TimedEdit> edits) {
		int seed = wk.pl.seed;
		if (!SETTLE) {
			wk.seals = new ArrayList<>();
			wk.stillEdges = new ArrayList<>();
			return;
		}
		if (!wk.seals.isEmpty()) {
			Blocks e = new Blocks();
			// (each column once, from under its lowest seal to over its highest and SETTLE_MARGIN past: a plate may have carried a
			// seal up or down from where it was put)
			java.util.Map<Long, int[]> cols = new java.util.LinkedHashMap<>();
			for (int[] s : wk.seals) {
				int[] r = cols.computeIfAbsent(((long) s[0] << 32) ^ (s[1] & 0xFFFF_FFFFL), k -> new int[] {s[0], s[1], s[2], s[3]});
				r[2] = Math.min(r[2], s[2]);
				r[3] = Math.max(r[3], s[3]);
			}
			for (int[] s : cols.values()) {
				int h = EqUtil.h(seed, s[0] * 0x9e37_79b9 ^ s[1], 97);
				String rock = new String[] {"minecraft:stone", "minecraft:tuff", "minecraft:andesite", "minecraft:stone"}[h & 3];
				putOnly(e, s[0], s[1], s[2] - SETTLE_MARGIN, s[3] + SETTLE_MARGIN, rock, "minecraft:barrier");
			}
			edits.add(new TimedEdit(SETTLE_T, e));
		}
		java.util.Set<Long> picked = new java.util.HashSet<>();
		for (int[] f : flowsPicked) {
			picked.add(((long) f[0] << 32) ^ (f[2] & 0xFFFF_FFFFL) ^ ((long) f[1] << 52));
		}
		int n = 0;
		for (int[] f : wk.stillEdges) {
			long key = ((long) f[0] << 32) ^ (f[2] & 0xFFFF_FFFFL) ^ ((long) f[1] << 52);
			if (n >= SETTLE_FLOWS || !picked.add(key)) {
				continue;
			}
			float t = SETTLE_T + 0.025f * (float) (n / 8);
			cmds.add(new Timed(t, "setblock " + f[0] + " " + f[1] + " " + f[2] + " minecraft:stone"));
			cmds.add(new Timed(t + 0.05f, "setblock " + f[0] + " " + f[1] + " " + f[2] + " minecraft:air"));
			n++;
		}
		dev.orbital.Log.detail(LOG, "earthquake: once at rest, {} seals turned to rock and {} more places of water over a drop set flowing", wk.seals.size(), n);
		wk.seals = new ArrayList<>();
		wk.stillEdges = new ArrayList<>();
	}

	/** `groups` in `afterwards`: round each of `want` places picked, the others within `reach` columns, up to `cap` in all. */
	static int[] groups(int seed, List<int[]> at, int want, int reach, int cap, int salt) {
		List<Integer> out = new ArrayList<>();
		for (int k : pick(seed, at.size(), want, salt)) {
			EqUtil.Meter.spend(40L * at.size());
			int x = at.get(k)[0], z = at.get(k)[1];
			for (int j = 0; j < at.size(); j++) {
				int[] o = at.get(j);
				if (out.size() < cap && Math.abs(o[0] - x) <= reach && Math.abs(o[1] - z) <= reach && !out.contains(j)) {
					out.add(j);
				}
			}
		}
		int[] r = new int[out.size()];
		for (int i = 0; i < r.length; i++) {
			r[i] = out.get(i);
		}
		return r;
	}

	/** A number as Rust's `{:.2}` writes it. */
	static String f2(double v) {
		return String.format(Locale.ROOT, "%.2f", v);
	}

	/** `pick` in `afterwards`: `want` of `n` spread evenly (seeded). */
	static int[] pick(int seed, int n, int want, int salt) {
		if (n <= want) {
			int[] all = new int[n];
			for (int i = 0; i < n; i++) {
				all[i] = i;
			}
			return all;
		}
		int[] out = new int[want];
		long step = Math.max(n / want, 1);
		for (int k = 0; k < want; k++) {
			long h = EqUtil.h(seed, salt, k) & 0xFFFF_FFFFL;
			out[k] = (int) Math.min((long) k * n / want + h % step, n - 1);
		}
		return out;
	}

	/**
	 * What is done once the land is at rest, from the tick the hold lets go (it waits at rest while an edit is still out: `landIn`),
	 * on the strike's clock from then.
	 */
	static void postSwap(Plan q, List<Timed> cmds, List<TimedEdit> edits, float now0) {
		float now = Math.max(now0, Plan.clock);
		if (!landIn() && now < EQ_HOLD_START + EQ_HOLD_MAX) {
			float next = now + 0.05f;
			later(q, next, qq -> postSwap(qq, cmds, edits, next));
			return;
		}
		for (Timed c : cmds) {
			at(q, tick(now, c.t()), c.cmd());
		}
		ArrayDeque<TimedEdit> list = new ArrayDeque<>();
		for (TimedEdit e : edits) {
			list.add(new TimedEdit(tick(now, e.t()), e.e()));
		}
		postEdits(q, list, now);
	}

	private static float tick(float now, float t) {
		return RustMath.roundF((now + t) / 0.05f) * 0.05f;
	}

	/** The edits after the swap, in time order, handed over a few ticks' worth a stage. */
	static void postEdits(Plan q, ArrayDeque<TimedEdit> edits, float now0) {
		float now = Math.max(now0, Plan.clock);
		int runs = 0;
		while (!edits.isEmpty()) {
			TimedEdit f = edits.peekFirst();
			if (runs > 0 && (f.t() > now + POST_AHEAD || runs + f.e().runs.size() > POST_RUNS)) {
				break;
			}
			runs += Math.max(f.e().runs.size(), 1);
			edits.pollFirst();
			q.act(Math.max(f.t(), now), new Plan.Edit(f.e()));
		}
		if (!edits.isEmpty()) {
			float t = edits.peekFirst().t();
			float next = Math.max(t - POST_AHEAD + 0.05f, now + 0.05f);
			later(q, next, qq -> postEdits(qq, edits, next));
		}
	}

	// ---- the riders ----------------------------------------------------------------------------------------------------------
	static final float EQ_RIDE_TAG = EqPlates.EQ_REST - 0.5f;
	static final int RIDE_BANDS = 6;

	/** The mobs and items on a moved plate, tagged by 16-block cells and moved with it at rest (`riders`). */
	static void riders(Plan q, EqPlates pl, double r, int band) {
		int bx = pl.block[0], bz = pl.block[2];
		int n = (int) Math.ceil(r / 16.0) + 1;
		int a0 = bx >> 4, b0 = bz >> 4;
		for (int b = b0 - n; b <= b0 + n; b++) {
			if ((b - (b0 - n)) % RIDE_BANDS != band) {
				continue;
			}
			for (int a = a0 - n; a <= a0 + n; a++) {
				int x = a * 16, z = b * 16;
				if (EqUtil.hypot64(x + 8 - bx, z + 8 - bz) > r) {
					continue;
				}
				EqUtil.Meter.spend(5 * EVAL);
				int i = pl.column(x + 8, z + 8);
				if (i < 0) {
					continue;
				}
				if (EqPlates.isZero(pl.offset(i)) || pl.column(x, z) != i || pl.column(x + 15, z) != i || pl.column(x, z + 15) != i
						|| pl.column(x + 15, z + 15) != i) {
					continue;
				}
				at(q, EQ_RIDE_TAG, "tag @e[type=!minecraft:player,x=" + x + ",y=-64,z=" + z + ",dx=15,dy=384,dz=15] add orbital_eq_ride" + i);
			}
		}
		peak = Math.max(peak, EqUtil.Meter.spent());
		// (each plate's tp once, from the last band, after every band's tags)
		if (band != RIDE_BANDS - 1) {
			return;
		}
		for (int i = 0; i < EqPlates.EQ_PLATES; i++) {
			int[] o = pl.offset(i);
			if (!EqPlates.isZero(o)) {
				at(q, EqPlates.EQ_REST, "execute as @e[tag=orbital_eq_ride" + i + "] at @s run tp @s ~" + o[0] + " ~" + o[1] + " ~" + o[2]);
				at(q, EqPlates.EQ_REST, "tag @e[tag=orbital_eq_ride" + i + "] remove orbital_eq_ride" + i);
			}
		}
	}

	/** The chunks of the work's disc, a row of chunks a rectangle (x0, z0, x1, z1). */
	static List<int[]> loadRows(double cx, double cz, double r) {
		int z0 = ((int) Math.floor(cz - r)) >> 4, z1 = ((int) Math.floor(cz + r)) >> 4;
		List<int[]> out = new ArrayList<>();
		for (int c = z0; c <= z1; c++) {
			double zl = c * 16, zh = c * 16 + 16;
			double d = cz < zl ? zl - cz : cz > zh ? cz - zh : 0.0;
			if (d <= r) {
				double w = Math.sqrt(r * r - d * d);
				out.add(new int[] {(((int) Math.floor(cx - w)) >> 4) * 16, c * 16, (((int) Math.floor(cx + w)) >> 4) * 16 + 15, c * 16 + 15});
			}
		}
		return out;
	}

	/** Everything of one strike's land forgotten (EqPlan may call it as a strike starts, before EqGround's survey). */
	public static void reset() {
		EqLandGround.reset();
		gateReset(false);
		EqTrees.reset();
		names = new Names();
		peak = 0;
	}

	/**
	 * The land's plan (terrain on, the plates resting displaced): the disc kept loaded from the fire to after the last edit, and the
	 * chain of stages that cuts the faults, reads the land and moves it (`eq_land`). `me`: where the player stood as it fired.
	 */
	public static void land(Plan p, EqPlates pl, double[] me) {
		// (the heights a strike before this one was told: ground.rs's store starts afresh in the Rust's tests)
		EqLandGround.forgetAnswers();
		dev.orbital.world.KeptEntities.forgetKept();
		gateReset(pl.rest);
		EqTrees.reset();
		peak = 0;
		names = new Names();
		if (!pl.rest) {
			return;
		}
		double maxh = 0.0;
		for (int i = 0; i < EqPlates.EQ_PLATES; i++) {
			int[] o = pl.offset(i);
			maxh = Math.max(maxh, Math.sqrt((double) (o[0] * o[0] + o[2] * o[2])));
		}
		double[] zone = pl.zone();
		double r = zone[2] + maxh + 7.0;
		List<int[]> rows = loadRows(zone[0], zone[1], r);
		for (int[] w : rows) {
			at(p, 0.0f, "forceload add " + w[0] + " " + w[1] + " " + w[2] + " " + w[3]);
		}
		// (on the spare budget, which waits for the edits: let go after the last is in)
		for (int[] w : rows) {
			p.act(EqPlates.EQ_REST + 14.0f, new Plan.Spare("forceload remove " + w[0] + " " + w[1] + " " + w[2] + " " + w[3]));
		}
		// (what lives on the moved plates rides with them: `riders`, a band of rows of cells a stage)
		double rr = r + EqUtil.hypot64(zone[0] - (double) pl.block[0] - 0.5, zone[1] - (double) pl.block[2] - 0.5);
		for (int k = 0; k < RIDE_BANDS; k++) {
			int band = k;
			later(p, EQ_RIDE_TAG - 1.0f + 0.05f * (float) k, q -> riders(q, pl, rr, band));
		}
		double[] at = me.clone();
		// (its state made on a stage of its own, on the tick after it fires: the disc's grids are some megabytes, and filling them is
		// most of a tick's share beside the plan's own work)
		later(p, 0.1f, q -> {
			EqUtil.Meter.spend(WORK_NEW);
			EqLandWork work = new EqLandWork(pl, at);
			gate.sent = work.sent;
			later(q, 0.15f, qq -> work(qq, work, 0.15f));
		});
	}
}
