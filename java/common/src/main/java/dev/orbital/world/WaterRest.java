package dev.orbital.world;

import dev.orbital.Blocks;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

/**
 * The Earthquake's water once its land is at rest (the port's own, 2026-12-13; Horizon leaves it as it is). The plates' land goes in
 * as block edits, which never set water moving (`Blocks`: "water and lava keep still"), so water a moved plate carried to a new edge
 * stood there as it was put: a still wall of water over the canyon, or a sheet of it over air where the plate's bed did not come with
 * it (one strike across a sea: ~370 columns of still water beside air, 174 of them over 5 tall, after EqLand.settleWater). Run as part
 * of the strike's last leftovers sweep (`Leftovers.Job`, on the same changed columns, a slice a tick), it looks at every block of water
 * in the columns the strike changed:
 * <ul>
 * <li>a still source beside air that falls away (the air's column open under it: a cliff), or with air right under it (a sheet): the
 *   block turned to rock, as the cut's seals are (EqLand.settleWater), so the lake ends at a bank of rock and lies on a bed;</li>
 * <li>a still source beside air on a step (ground right under the air): set flowing (its tick scheduled), so it spills onto the step as
 *   water does;</li>
 * <li>flowing water beside or over air: set flowing too, so water copied mid-fall flows on or drains away, as the game would have it;</li>
 * <li>a piece the sweep takes away that stood in the water (a trunk resting on a lake a plate carried): water where it was, up to the
 *   water's top (`closeOver`), not a shaft of air with the lake standing round it.</li>
 * </ul>
 * Water that is fine (the sea and rivers held by their banks) has nothing beside it but water and ground, and is not touched. The
 * rock goes in with the sweep's own edit (paced as any other, `only` where water still is); the ticks are at most MAX_TICKS. Only the
 * Earthquake (`wants`); `-Dorbital.earthquake.water=off` (or `-Dorbital.earthquake.settle=off`, Horizon's water) leaves it as it was.
 */
public final class WaterRest {
	private WaterRest() {}

	/** `-Dorbital.earthquake.water=off`, or the settle switch off: the water left as it is. */
	static final boolean ON = !"off".equals(System.getProperty("orbital.earthquake.water"))
			&& !"off".equals(System.getProperty("orbital.earthquake.settle"));
	/** The most water blocks set flowing in one sweep (their spreading is the game's own, a few blocks each). */
	static final int MAX_TICKS = 6_000;
	/** The most blocks of water turned to rock in one sweep. */
	static final int MAX_ROCK = 40_000;
	/** TEST HOOK: what the last scans did (blocks turned to rock, set flowing). */
	public static volatile long rocked, flowed;

	/** Whether a strike of `laserKey` has its water looked at as its land comes to rest. */
	static boolean wants(String laserKey) {
		return ON && "earthquake".equals(laserKey);
	}

	/** What a cliff or sheet of water turns to: the cut's rocks, by place. */
	static String rockAt(int x, int z) {
		int h = (x * 0x9e3779b9) ^ (z * 0x85ebca6b);
		h ^= h >>> 15;
		return switch (h & 3) {
			case 1 -> "minecraft:tuff";
			case 2 -> "minecraft:andesite";
			default -> "minecraft:stone";
		};
	}

	/** Whether `b` is plain air (not a cave's air either: any air). */
	private static boolean air(BlockState b) {
		return b.isAir();
	}

	/** One scan of a sweep's changed columns. */
	static final class Scan {
		final ServerLevel level;
		final int minY, maxY;
		final Long2ObjectOpenHashMap<LevelChunk> cache = new Long2ObjectOpenHashMap<>();
		/** Blocks to turn to rock (Leftovers.pack), and water to set flowing. */
		final LongArrayList rock = new LongArrayList();
		final LongArrayList ticks = new LongArrayList();
		int waterSeen, cliffs, sheets, steps, flowing, closed;

		Scan(ServerLevel level) {
			this.level = level;
			this.minY = level.getMinY();
			this.maxY = level.getMaxY();
		}

		private LevelChunk chunk(int cx, int cz) {
			long k = net.minecraft.world.level.ChunkPos.pack(cx, cz);
			LevelChunk c = cache.get(k);
			if (c == null && !cache.containsKey(k)) {
				c = level.getChunkSource().getChunkNow(cx, cz);
				cache.put(k, c);
			}
			return c;
		}

		/** The block at (x, y, z), or null where its chunk is not loaded (not known). */
		private BlockState at(int x, int y, int z) {
			if (y < minY || y > maxY) {
				return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
			}
			LevelChunk c = chunk(x >> 4, z >> 4);
			if (c == null) {
				return null;
			}
			LevelChunkSection s = c.getSection(c.getSectionIndex(y));
			return s.hasOnlyAir() ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : s.getBlockState(x & 15, y & 15, z & 15);
		}

		/** Column (x, z) looked over from `from` to its top. */
		void column(int x, int z, int from) {
			LevelChunk c = chunk(x >> 4, z >> 4);
			if (c == null) {
				return;
			}
			int top = Math.min(c.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15), maxY);
			int si = Integer.MIN_VALUE;
			LevelChunkSection s = null;
			for (int y = Math.max(from, minY); y <= top; y++) {
				int idx = c.getSectionIndex(y);
				if (idx != si) {
					si = idx;
					s = c.getSection(idx);
					if (s.hasOnlyAir() || !s.maybeHas(WaterRest::isWater)) {
						y |= 15;
						continue;
					}
				}
				BlockState b = s.getBlockState(x & 15, y & 15, z & 15);
				if (!isWater(b)) {
					continue;
				}
				waterSeen++;
				look(x, y, z, b.getFluidState());
			}
		}

		/** One block of water: what it does, if anything. */
		private void look(int x, int y, int z, FluidState f) {
			BlockState under = at(x, y - 1, z);
			if (under == null) {
				return;
			}
			int[] side = null;
			boolean step = false;
			for (int[] d : FOUR) {
				BlockState n = at(x + d[0], y, z + d[1]);
				if (n != null && air(n)) {
					BlockState nu = at(x + d[0], y - 1, z + d[1]);
					if (nu == null) {
						continue;
					}
					if (!air(nu)) {
						// (ground right under the air beside it: a step it spills onto)
						step = true;
					} else {
						side = d;
					}
				}
			}
			int what = decide(f.isSource(), air(under), side != null, step);
			if (what == ROCK) {
				if (air(under)) {
					sheets++;
				} else {
					cliffs++;
				}
				rock(x, y, z);
			} else if (what == FLOW) {
				if (f.isSource()) {
					steps++;
				} else {
					flowing++;
				}
				tick(x, y, z);
			}
		}

		private void rock(int x, int y, int z) {
			if (rock.size() < MAX_ROCK) {
				rock.add(Leftovers.pack(x, y, z));
			}
		}

		private void tick(int x, int y, int z) {
			if (ticks.size() < MAX_TICKS) {
				ticks.add(Leftovers.pack(x, y, z));
			}
		}

		/**
		 * Of the blocks a sweep takes away (`gone`, Leftovers.pack), those water closes over: beside a still source (one not taken), or
		 * beside one of these at the same height. A piece that stood in a lake (a trunk a plate carried, resting on water) left a shaft
		 * of air through it, the water standing round it as walls. Above the water's top nothing is beside them but air: they go to air.
		 */
		it.unimi.dsi.fastutil.longs.LongOpenHashSet closeOver(it.unimi.dsi.fastutil.longs.LongOpenHashSet gone) {
			it.unimi.dsi.fastutil.longs.LongOpenHashSet wet = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
			LongArrayList todo = new LongArrayList();
			for (it.unimi.dsi.fastutil.longs.LongIterator it = gone.iterator(); it.hasNext();) {
				long p = it.nextLong();
				int x = Leftovers.unX(p), y = Leftovers.unY(p), z = Leftovers.unZ(p);
				for (int[] d : FOUR) {
					if (gone.contains(Leftovers.pack(x + d[0], y, z + d[1]))) {
						continue;
					}
					BlockState n = at(x + d[0], y, z + d[1]);
					if (n != null && isWater(n) && n.getFluidState().isSource()) {
						wet.add(p);
						todo.add(p);
						break;
					}
				}
			}
			while (!todo.isEmpty()) {
				long p = todo.removeLong(todo.size() - 1);
				int x = Leftovers.unX(p), y = Leftovers.unY(p), z = Leftovers.unZ(p);
				for (int[] d : FOUR) {
					long q = Leftovers.pack(x + d[0], y, z + d[1]);
					if (gone.contains(q) && wet.add(q)) {
						todo.add(q);
					}
				}
			}
			closed = wet.size();
			return wet;
		}

		/**
		 * The scan is done: its rock into `out` (the sweep's edit: `only` where water still is), the water to flow set flowing now
		 * (the game's own fluid ticks, a block's usual delay). Returns a line for the log.
		 */
		String apply(Blocks out) {
			long[] r = rock.toLongArray();
			java.util.Arrays.sort(r);
			for (long p : r) {
				int x = Leftovers.unX(p), y = Leftovers.unY(p), z = Leftovers.unZ(p);
				out.put(x, z, y, y, rockAt(x, z), "minecraft:water", false);
			}
			BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
			int delay = Fluids.WATER.getTickDelay(level);
			for (int i = 0; i < ticks.size(); i++) {
				long p = ticks.getLong(i);
				level.scheduleTick(pos.set(Leftovers.unX(p), Leftovers.unY(p), Leftovers.unZ(p)).immutable(), Fluids.WATER, delay);
			}
			rocked += r.length;
			flowed += ticks.size();
			return String.format(java.util.Locale.ROOT,
					"water at rest: %d blocks of water looked at; %d beside a drop and %d over air turned to rock, %d on a step and %d flowing set flowing, %d blocks of pieces taken out of it closed over%s",
					waterSeen, cliffs, sheets, steps, flowing, closed, rock.size() >= MAX_ROCK || ticks.size() >= MAX_TICKS ? " (capped)" : "");
		}
	}

	/** What `decide` says to do with a block of water. */
	static final int LEAVE = 0, ROCK = 1, FLOW = 2;

	/**
	 * What a block of water does once the land is at rest: a still source over air, or beside air that falls away, turns to rock; a
	 * source beside air on a step, and flowing water beside or over air, is set flowing; anything else (water among water and ground)
	 * is left.
	 */
	static int decide(boolean source, boolean airUnder, boolean sideDrop, boolean sideStep) {
		if (!source) {
			return sideDrop || sideStep || airUnder ? FLOW : LEAVE;
		}
		if (airUnder || sideDrop) {
			return ROCK;
		}
		return sideStep ? FLOW : LEAVE;
	}

	private static final int[][] FOUR = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

	/** Whether `b` is a block of water itself (not a waterlogged block, not lava). */
	static boolean isWater(BlockState b) {
		return b.getBlock() instanceof LiquidBlock && b.getFluidState().is(FluidTags.WATER);
	}
}
