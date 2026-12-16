package dev.orbital.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The real blocks of columns asked of the world: the Java side of the Rust mod's columns.rs (`world.read-columns`) and
 * ground.rs (`world.surface-height`). A stage asks (`Plan.Read` / `Plan.Survey`, played by `Strike`), a later stage reads
 * the answer with `get` / `ground` once it is in, and does without (or asks again) where it is not.
 *
 * As in the Rust mod, a column is read from its WORLD_SURFACE height (one above the highest block that is not air: the top
 * of a tree, the snow on a peak, the water of a lake), `below` under it and `above` from it up.
 *
 * Rust: columns.rs and ground.rs (the fork's `world.read-columns`, `world.surface-height`). Callers: `Strike` (`ask`, `survey`,
 * `forget`, `tick`, `clear`) for a plan's `Plan.Read` and `Plan.Survey`; every laser's land code reads the answers (`get`, `take`,
 * `ground`, `water`); the tests answer at once (`testAnswer`, `testGround`). Block entities kept by a read: `KeptEntities`.
 */
public final class Columns {
	private Columns() {}

	/**
	 * An answer, as the Rust mod's `columns::Answer`: the columns asked about (`xz`: x0, z0, x1, z1, ...), the names of the
	 * blocks seen (`palette`, block ids without properties, `minecraft:oak_log`), each column's WORLD_SURFACE height
	 * (`bases[i]`, Integer.MIN_VALUE where the chunk is not loaded) and its blocks (`blocks`, `per` a column, bottom first,
	 * from `below` under that height: palette indices).
	 */
	public record Answer(int[] xz, List<String> palette, int[] bases, short[] blocks, int per, int below, int[] tints) {
		/** An answer with no biome tints (the tests' lands). */
		public Answer(int[] xz, List<String> palette, int[] bases, short[] blocks, int per, int below) {
			this(xz, palette, bases, blocks, per, below, null);
		}

		/**
		 * Column i's grass, foliage and water tints (0xRRGGBB; 0 where not known), as the fork's `read-columns` answers them:
		 * the biome's own colours at the column's top.
		 */
		public int[] tintsAt(int i) {
			if (tints == null || 3 * i + 2 >= tints.length) {
				return new int[] {0, 0, 0};
			}
			return new int[] {tints[3 * i], tints[3 * i + 1], tints[3 * i + 2]};
		}

		public int count() {
			return xz.length / 2;
		}

		public int x(int i) {
			return xz[2 * i];
		}

		public int z(int i) {
			return xz[2 * i + 1];
		}

		/** Whether column i was loaded. */
		public boolean known(int i) {
			return bases[i] != Integer.MIN_VALUE;
		}

		/** Column i's WORLD_SURFACE height (only when known). */
		public int surface(int i) {
			return bases[i];
		}

		/** Column i's j-th block from the bottom (j in 0..per), as a palette index. */
		public int block(int i, int j) {
			return blocks[i * per + j];
		}
	}

	/** The most one query asks about (the game's own limit in the Rust mod's fork). */
	public static final int MAX_COLUMNS = 65_536;
	/** How long a tick may spend answering (nanoseconds): a big read goes over several ticks. */
	private static final long TICK_BUDGET_NS = 4_000_000L;

	/** A query waiting: read from column `i` on. */
	private static final class Query {
		final ServerLevel level;
		final int tag;
		final int[] xz;
		final int below, above;
		final boolean survey;
		int i;
		// a read's answer as it is made
		final List<String> palette = new ArrayList<>();
		/** Each state seen, as its place in the palette; and each block read by its name alone, as its. */
		final IdentityHashMap<net.minecraft.world.level.block.state.BlockState, Integer> index = new IdentityHashMap<>();
		final IdentityHashMap<Block, Integer> byName = new IdentityHashMap<>();
		/** Which palette entries are blocks with a block entity to keep (`keepEntities`). */
		final java.util.BitSet holds = new java.util.BitSet();
		/** The blocks named with their properties (`withStates`), null for none; and what each block seen is to them. */
		Stated[] stated;
		final IdentityHashMap<Block, Stated[]> statedOf = new IdentityHashMap<>();
		/** Whether the block entities it comes by are kept (`keepEntities`). */
		boolean keep;
		int[] bases;
		short[] blocks;
		int[] tints;
		// a survey's
		int[] ground;
		int[] water;

		Query(ServerLevel level, int tag, int[] xz, int below, int above, boolean survey) {
			this.level = level;
			this.tag = tag;
			this.xz = xz;
			this.below = below;
			this.above = above;
			this.survey = survey;
			int n = xz.length / 2;
			if (survey) {
				ground = new int[n];
				water = new int[n];
			} else {
				bases = new int[n];
				tints = new int[3 * n];
				blocks = new short[n * (below + above)];
				palette.add("minecraft:air");
			}
		}

		int count() {
			return xz.length / 2;
		}
	}

	private static int next;
	/** Queries waiting, in the order they were asked. */
	private static final Map<Integer, Query> ASKED = new LinkedHashMap<>();
	private static final Map<Integer, Answer> GOT = new HashMap<>();
	private static final Map<Integer, int[]> GROUND = new HashMap<>();
	private static final Map<Integer, int[]> WATER = new HashMap<>();

	/** A new query's tag (made as the plan is, so the stage that asks and the ones that read the answer all know it). */
	public static int newTag() {
		next = (next + 1) & 0x7fff_ffff;
		return next;
	}

	private static int[] cut(int[] xz) {
		int n = Math.min(xz.length / 2, MAX_COLUMNS);
		return n * 2 == xz.length ? xz : java.util.Arrays.copyOf(xz, n * 2);
	}

	/** Ask `level` for `xz`'s blocks round their tops, as query `tag` (Strike, for Plan.Read). Answered on a later tick. */
	public static void ask(ServerLevel level, int tag, int[] xz, int below, int above) {
		ASKED.put(tag, new Query(level, tag, cut(xz), below, above, false));
	}

	/** The queries read from their ground (MOTION_BLOCKING_NO_LEAVES) rather than their world surface (the Rust's `columns::by_ground`). */
	private static final java.util.Set<Integer> BY_GROUND = java.util.concurrent.ConcurrentHashMap.newKeySet();

	/** Query `tag` (asked after this) is read from each column's ground, leaves, plants and water above it left out of the base. */
	public static void byGround(int tag) {
		BY_GROUND.add(tag);
	}

	/** The queries that name some blocks with their properties, and which blocks (the Rust's `columns::with_states`). */
	private static final Map<Integer, String[]> WITH_STATES = new java.util.concurrent.ConcurrentHashMap<>();

	/**
	 * Query `tag` (asked after this) is to name the blocks that match any of `states` (each as `fill ... replace` takes a block:
	 * `minecraft:iron_bars`, `#minecraft:stairs`, `#minecraft:logs[axis=x]`) with their properties, as commands write them
	 * (`minecraft:oak_stairs[facing=east,half=bottom,shape=straight,waterlogged=false]`), so an edit can set them down elsewhere as
	 * they were; every other block by its name alone.
	 */
	public static void withStates(int tag, String[] states) {
		WITH_STATES.put(tag, states);
	}

	/** One of a query's `withStates` entries: a block or a tag of blocks, and the properties a state of it must have (name, value). */
	private record Stated(Block block, net.minecraft.tags.TagKey<Block> tag, String[] props) {
		static Stated of(String entry) {
			String name = entry, list = "";
			int b = entry.indexOf('[');
			if (b >= 0) {
				name = entry.substring(0, b);
				list = entry.substring(b + 1, entry.length() - 1);
			}
			String[] props = list.isEmpty() ? new String[0] : list.split("[=,]");
			if (name.startsWith("#")) {
				return new Stated(null, net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK, net.minecraft.resources.Identifier.parse(name.substring(1))),
						props);
			}
			return new Stated(BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.parse(name)), null, props);
		}

		boolean isBlock(net.minecraft.world.level.block.state.BlockState state) {
			return tag != null ? state.is(tag) : state.getBlock() == block;
		}

		boolean hasProps(net.minecraft.world.level.block.state.BlockState state) {
			for (int i = 0; i + 1 < props.length; i += 2) {
				var p = state.getBlock().getStateDefinition().getProperty(props[i]);
				if (p == null || !valueName(state, p).equals(props[i + 1])) {
					return false;
				}
			}
			return true;
		}

		private static <T extends Comparable<T>> String valueName(net.minecraft.world.level.block.state.BlockState state,
				net.minecraft.world.level.block.state.properties.Property<T> p) {
			return p.getName(state.getValue(p));
		}
	}

	private static final Stated[] NO_STATED = new Stated[0];

	/** Whether `state` is one of query `q`'s blocks named with their properties. */
	private static boolean stated(Query q, net.minecraft.world.level.block.state.BlockState state) {
		Stated[] of = q.statedOf.get(state.getBlock());
		if (of == null) {
			List<Stated> list = new ArrayList<>();
			for (Stated s : q.stated) {
				if (s.isBlock(state)) {
					list.add(s);
				}
			}
			of = list.isEmpty() ? NO_STATED : list.toArray(new Stated[0]);
			q.statedOf.put(state.getBlock(), of);
		}
		for (Stated s : of) {
			if (s.hasProps(state)) {
				return true;
			}
		}
		return false;
	}

	/** Ask `level` for `xz`'s ground heights (MOTION_BLOCKING_NO_LEAVES), as query `tag` (Strike, for Plan.Survey). */
	public static void survey(ServerLevel level, int tag, int[] xz) {
		if (xz.length == 0) {
			GROUND.put(tag, new int[0]);
			return;
		}
		ASKED.put(tag, new Query(level, tag, cut(xz), 0, 0, true));
	}

	/** Query `tag`'s answer once it is in (null until then). */
	public static Answer get(int tag) {
		return GOT.get(tag);
	}

	/** Query `tag`'s answer once it is in, forgotten here (null until then). */
	public static Answer take(int tag) {
		return GOT.remove(tag);
	}

	/** Query `tag` given up on (the Rust's `columns::forget`): not answered if it is still waiting, its answer dropped if it is in. */
	public static void forget(int tag) {
		ASKED.remove(tag);
		GOT.remove(tag);
		BY_GROUND.remove(tag);
	}

	/**
	 * A survey's ground heights once it is in (null until then): for each column of the query, in order, one above its highest
	 * motion-blocking block (leaves left out), or Integer.MIN_VALUE where it is not loaded. As the Rust mod's ground.rs, the
	 * lower of that and the ocean floor's, so a piece comes to rest on the bed of a lake and not on its water.
	 */
	public static int[] ground(int tag) {
		return GROUND.get(tag);
	}

	/**
	 * A survey's water depths once it is in (null until then): for each column of the query, in order, how deep the water standing
	 * over its ground is (0: dry or not loaded), as ground.rs's `water`.
	 */
	public static int[] water(int tag) {
		return WATER.get(tag);
	}

	/** In tests, where no world plays the plan: query `tag` answered at once with `a` (what `get`/`take` then return). */
	public static void testAnswer(int tag, Answer a) {
		ASKED.remove(tag);
		GOT.put(tag, a);
	}

	/** In tests: survey `tag`'s water depths (what `water` then returns), with testGround. [lasers hook] */
	public static void testWater(int tag, int[] depths) {
		WATER.put(tag, depths);
	}

	/** In tests: survey `tag` answered at once with `heights` (what `ground` then returns). */
	public static void testGround(int tag, int[] heights) {
		ASKED.remove(tag);
		GROUND.put(tag, heights);
	}

	/** Called every server tick: answers what was asked, a few milliseconds of it a tick, the oldest query first. */
	public static void tick() {
		if (ASKED.isEmpty()) {
			return;
		}
		long end = System.nanoTime() + TICK_BUDGET_NS;
		var it = ASKED.values().iterator();
		while (it.hasNext()) {
			Query q = it.next();
			if (q.survey ? surveyStep(q, end) : readStep(q, end)) {
				it.remove();
			}
			if (System.nanoTime() >= end) {
				break;
			}
		}
	}

	/** Forget everything asked and answered (`/orbital stop`). The tag counter goes on. */
	public static void clear() {
		KeptEntities.clear();
		BY_GROUND.clear();
		WITH_STATES.clear();
		ASKED.clear();
		GOT.clear();
		GROUND.clear();
		WATER.clear();
	}

	// ---- reading ----

	private static LevelChunk chunkAt(ServerLevel level, int x, int z) {
		return level.getChunkSource().getChunkNow(x >> 4, z >> 4);
	}

	/** Reads columns until the time is up; true when the query is done (and its answer kept). */
	private static boolean readStep(Query q, long end) {
		int n = q.count();
		int per = q.below + q.above;
		ServerLevel level = q.level;
		if (q.stated == null) {
			String[] st = WITH_STATES.remove(q.tag);
			q.stated = NO_STATED;
			if (st != null) {
				List<Stated> list = new ArrayList<>();
				for (String s : st) {
					try {
						list.add(Stated.of(s));
					} catch (RuntimeException e) {
						// (a name this game does not have: none of its blocks)
					}
				}
				q.stated = list.toArray(new Stated[0]);
			}
			q.keep = KeptEntities.wanted(q.tag);
		}
		int minY = level.getMinY();
		int maxY = level.getMaxY();
		LevelChunk chunk = null;
		int cx = Integer.MIN_VALUE, cz = Integer.MIN_VALUE;
		while (q.i < n) {
			// (the clock looked at every 64 columns)
			if ((q.i & 63) == 0 && q.i > 0 && System.nanoTime() >= end) {
				return false;
			}
			int i = q.i++;
			int x = q.xz[2 * i], z = q.xz[2 * i + 1];
			if (cx != x >> 4 || cz != z >> 4) {
				cx = x >> 4;
				cz = z >> 4;
				chunk = chunkAt(level, x, z);
			}
			if (chunk == null) {
				q.bases[i] = Integer.MIN_VALUE;
				continue;
			}
			int base = chunk.getHeight(BY_GROUND.contains(q.tag) ? Heightmap.Types.MOTION_BLOCKING_NO_LEAVES : Heightmap.Types.WORLD_SURFACE, x & 15, z & 15) + 1;
			q.bases[i] = base;
			// (the biome's colours at the top, as the fork's read answers them: grass, foliage, water)
			var biome = level.getBiome(new net.minecraft.core.BlockPos(x, base, z)).value();
			q.tints[3 * i] = biome.getGrassColor(x, z) & 0xFFFFFF;
			q.tints[3 * i + 1] = biome.getFoliageColor() & 0xFFFFFF;
			q.tints[3 * i + 2] = biome.getWaterColor() & 0xFFFFFF;
			int lx = x & 15, lz = z & 15;
			int y0 = base - q.below;
			int out = i * per;
			LevelChunkSection section = null;
			int sectionY = Integer.MIN_VALUE;
			boolean empty = true;
			for (int j = 0; j < per; j++) {
				int y = y0 + j;
				if (y < minY || y > maxY) {
					continue; // (outside the world: air, the palette's first; getMaxY is the highest block, inside)
				}
				int sy = y >> 4;
				if (sy != sectionY) {
					sectionY = sy;
					section = chunk.getSection(chunk.getSectionIndexFromSectionY(sy));
					empty = section.hasOnlyAir();
				}
				if (empty) {
					continue;
				}
				var state = section.getBlockState(lx, y & 15, lz);
				// (one lookup a block, by its state: what a state is to the palette is worked out the first time it is seen)
				Integer k = q.index.get(state);
				if (k == null) {
					Block b = state.getBlock();
					if (q.stated.length > 0 && !state.isAir() && stated(q, state)) {
						// (one of the blocks named with their properties: a palette entry a state, as commands write it)
						k = q.palette.size();
						q.palette.add(net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(state));
					} else {
						k = q.byName.get(b);
						if (k == null) {
							k = q.palette.size();
							q.palette.add(BuiltInRegistries.BLOCK.getKey(b).toString());
							q.byName.put(b, k);
						}
					}
					if (q.keep && state.hasBlockEntity()) {
						q.holds.set(k);
					}
					q.index.put(state, k);
				}
				if (q.keep && q.holds.get(k)) {
					KeptEntities.keep(level, chunk, x, y, z, state);
				}
				q.blocks[out + j] = (short) (int) k;
			}
		}
		GOT.put(q.tag, new Answer(q.xz, q.palette, q.bases, q.blocks, per, q.below, q.tints));
		return true;
	}

	/** As readStep, for a survey's two heights a column. */
	private static boolean surveyStep(Query q, long end) {
		int n = q.count();
		ServerLevel level = q.level;
		LevelChunk chunk = null;
		int cx = Integer.MIN_VALUE, cz = Integer.MIN_VALUE;
		while (q.i < n) {
			if ((q.i & 63) == 0 && q.i > 0 && System.nanoTime() >= end) {
				return false;
			}
			int i = q.i++;
			int x = q.xz[2 * i], z = q.xz[2 * i + 1];
			if (cx != x >> 4 || cz != z >> 4) {
				cx = x >> 4;
				cz = z >> 4;
				chunk = chunkAt(level, x, z);
			}
			if (chunk == null) {
				q.ground[i] = Integer.MIN_VALUE;
				continue;
			}
			int a = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1;
			int b = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x & 15, z & 15) + 1;
			q.ground[i] = Math.min(a, b);
			// (the water standing over the ground: the height without leaves over the ocean floor's, ground.rs's `water`)
			q.water[i] = Math.max(0, a - b);
		}
		GROUND.put(q.tag, q.ground);
		WATER.put(q.tag, q.water);
		return true;
	}
}
