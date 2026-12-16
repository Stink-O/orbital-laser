package dev.orbital.world.edit;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.function.Predicate;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.util.BitStorage;
import net.minecraft.util.Mth;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * What a finished chunk's edit leaves to work out again, done for the columns it changed only, in one pass down each, rather than
 * for the whole chunk twice over (Heightmap.primeHeightmaps and ChunkAccess.initializeLightSources each go over all 256 columns
 * from the top of the chunk down, every time a chunk is finished, and the Nuke's wave and the Fold finish the same chunks many
 * times). And a chunk's light checks handed to the light thread as one task instead of one task each (the Fold queued 8.4 million).
 *
 * The results are the game's own: each changed column is worked out whole, the way the game works it out, and a column no edit
 * changed was kept right by the game. The server game test checks every column of the land against a fresh computation
 * afterwards (Analysis.derived). Where something it needs is not there (another mod's light engine, a field renamed), the caller
 * falls back to the whole-chunk way. `-Dorbital.edit.columns=off` turns it all off.
 *
 * Callers: `ActiveEdit.finish` (`fix`), `LightChecks` and `CmdLight` (`checkAll`, `canBatch`), `ChunkWork` (`columns`).
 */
public final class ColumnFix {
	private ColumnFix() {}

	/** No column changed (a ColumnFix array entry). */
	public static final int NONE = Integer.MIN_VALUE;

	public static int[] columns() {
		int[] a = new int[256];
		Arrays.fill(a, NONE);
		return a;
	}

	// ---- heightmaps and sky-light sources

	private static final Field SOURCES, SOURCES_MIN;

	static {
		Field f = null, m = null;
		try {
			f = ChunkSkyLightSources.class.getDeclaredField("heightmap");
			m = ChunkSkyLightSources.class.getDeclaredField("minY");
			f.setAccessible(true);
			m.setAccessible(true);
			if (!BitStorage.class.isAssignableFrom(f.getType()) || m.getType() != int.class) {
				f = null;
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			f = null;
		}
		SOURCES = f;
		SOURCES_MIN = m;
	}

	/**
	 * The columns `cols` (x + z * 16, not ColumnFix.NONE) of `chunk` worked out again: with `maps` (of `types`; null for none) the
	 * heightmaps as Heightmap.primeHeightmaps works them out, and with `sky` the sky-light source height as
	 * ChunkSkyLightSources.fillFrom does, in one pass down each column from the top of the chunk's highest section with blocks in it.
	 * Every column is worked out whole, from the blocks only, so what it was before does not matter (a `fill` the game made on a
	 * chunk whose edit was not finished yet kept these from blocks that were already gone); the columns not changed were kept right
	 * by the game. False, with nothing changed, when what it writes into is not the game's own; the caller then does the whole chunk.
	 */
	public static boolean fix(LevelChunk chunk, Heightmap[] maps, Heightmap.Types[] types, boolean sky, int[] cols) {
		int minY = chunk.getMinY();
		int n = maps == null ? 0 : maps.length;
		SimpleBitStorage[] data = new SimpleBitStorage[n];
		@SuppressWarnings("unchecked")
		Predicate<BlockState>[] opaque = new Predicate[n];
		BitStorage hm = null;
		int lowest = 0;
		try {
			int bits = Mth.ceillog2(chunk.getHeight() + 1);
			for (int i = 0; i < n; i++) {
				// (a view on the heightmap's own words: what it sets, the heightmap reads)
				data[i] = new SimpleBitStorage(bits, 256, maps[i].getRawData());
				opaque[i] = types[i].isOpaque();
			}
			if (sky) {
				ChunkSkyLightSources src = chunk.getSkyLightSources();
				if (SOURCES == null || src == null || src.getClass() != ChunkSkyLightSources.class) {
					return false;
				}
				hm = (BitStorage) SOURCES.get(src);
				lowest = SOURCES_MIN.getInt(src);
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			return false;
		}
		int topSection = chunk.getHighestFilledSectionIndex();
		LevelChunkSection[] secs = chunk.getSections();
		BlockState air = Blocks.AIR.defaultBlockState();
		int all = (1 << n) - 1;
		for (int idx = 0; idx < 256; idx++) {
			if (cols[idx] == NONE) {
				continue;
			}
			int lx = idx & 15, lz = idx >> 4;
			int need = all;
			boolean wantSky = sky;
			BlockState above = air;
			for (int si = topSection; si >= 0 && (need != 0 || wantSky); si--) {
				LevelChunkSection sec = secs[si];
				if (sec.hasOnlyAir()) {
					above = air;
					continue;
				}
				int base = chunk.getSectionYFromSectionIndex(si) << 4;
				for (int ly = 15; ly >= 0 && (need != 0 || wantSky); ly--) {
					BlockState st = sec.getBlockState(lx, ly, lz);
					if (st != air) {
						for (int i = 0; i < n; i++) {
							if ((need & (1 << i)) != 0 && opaque[i].test(st)) {
								data[i].set(idx, base + ly + 1 - minY);
								need &= ~(1 << i);
							}
						}
					}
					if (wantSky && !(st.isAir() && above.isAir()) && occluded(above, st)) {
						hm.set(idx, base + ly + 1 - lowest);
						wantSky = false;
					}
					above = st;
				}
			}
			for (int i = 0; i < n; i++) {
				if ((need & (1 << i)) != 0) {
					data[i].set(idx, 0);
				}
			}
			if (wantSky) {
				hm.set(idx, 0);
			}
		}
		// (the words were written under the heightmaps: handed back through `setRawData`, the one way a chunk system that keeps its
		// own copy of the heights hears of new words. Moonrise reads a char[] it fills there and in `setHeight`; written only into
		// the words, its heightmaps kept the old heights: 173,411 columns wrong after a Nuke until 2026-12-04. In the game's own
		// Heightmap the words are copied onto themselves)
		for (int i = 0; i < n; i++) {
			maps[i].setRawData(chunk, types[i], maps[i].getRawData());
		}
		return true;
	}

	/** Tuning.columnsCheck's numbers: chunks compared, heightmap values and sky-source values not as the whole-chunk way has them. */
	static long checkedChunks, badHeights, badSky;

	/**
	 * Tuning.columnsCheck: every column of `chunk` worked out the whole-chunk way (the heightmaps `types` as primeHeightmaps scans
	 * them, and the sky-light sources as fillFrom fills a fresh one) against what is kept now.
	 */
	static void compare(LevelChunk chunk, Heightmap.Types[] types, boolean heights, boolean sky) {
		checkedChunks++;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int top = chunk.getHighestFilledSectionIndex() < 0 ? chunk.getMinY()
			: (chunk.getSectionYFromSectionIndex(chunk.getHighestFilledSectionIndex()) << 4) + 16;
		ChunkSkyLightSources fresh = null;
		if (sky) {
			fresh = new ChunkSkyLightSources(chunk);
			fresh.fillFrom(chunk);
		}
		for (int lx = 0; lx < 16; lx++) {
			for (int lz = 0; lz < 16; lz++) {
				if (heights) {
					for (Heightmap.Types t : types) {
						int want = chunk.getMinY();
						for (int y = top - 1; y >= chunk.getMinY(); y--) {
							BlockState st = chunk.getBlockState(pos.set(lx, y, lz));
							if (!st.is(Blocks.AIR) && t.isOpaque().test(st)) {
								want = y + 1;
								break;
							}
						}
						if (chunk.getHeight(t, lx, lz) + 1 != want) {
							badHeights++;
						}
					}
				}
				if (fresh != null && fresh.getLowestSourceY(lx, lz) != chunk.getSkyLightSources().getLowestSourceY(lx, lz)) {
					badSky++;
				}
			}
		}
	}

	/** ChunkSkyLightSources.isEdgeOccluded. */
	private static boolean occluded(BlockState top, BlockState bottom) {
		if (bottom.getLightDampening() != 0) {
			return true;
		}
		return Shapes.faceShapeOccludes(shape(top, Direction.DOWN), shape(bottom, Direction.UP));
	}

	/** LightEngine.getOcclusionShape. */
	private static VoxelShape shape(BlockState s, Direction d) {
		return !s.canOcclude() || !s.useShapeForLightOcclusion() ? Shapes.empty() : s.getFaceOcclusionShape(d);
	}

	// ---- light checks as one task

	private static final MethodHandle ADD_TASK, SUPER_CHECK;
	private static final Object PRE_UPDATE;

	static {
		MethodHandle add = null, check = null;
		Object pre = null;
		try {
			Class<?> type = Class.forName("net.minecraft.server.level.ThreadedLevelLightEngine$TaskType");
			for (Object c : type.getEnumConstants()) {
				if (((Enum<?>) c).name().equals("PRE_UPDATE")) {
					pre = c;
				}
			}
			MethodHandles.Lookup in = MethodHandles.privateLookupIn(ThreadedLevelLightEngine.class, MethodHandles.lookup());
			add = in.findVirtual(ThreadedLevelLightEngine.class, "addTask", MethodType.methodType(void.class, int.class, int.class, type, Runnable.class));
			// (LevelLightEngine.checkBlock itself, as ThreadedLevelLightEngine's own task calls it: `super.checkBlock`)
			check = in.findSpecial(LevelLightEngine.class, "checkBlock", MethodType.methodType(void.class, BlockPos.class), ThreadedLevelLightEngine.class);
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			add = null;
		}
		ADD_TASK = pre == null ? null : add;
		SUPER_CHECK = check;
		PRE_UPDATE = pre;
	}

	/** `LevelLightEngine.updateSectionStatus` and `propagateLightSources` as the light thread's own tasks call them (`super.`), for `propagate`. */
	private static final MethodHandle SUPER_STATUS, SUPER_PROPAGATE;

	static {
		MethodHandle status = null, propagate = null;
		try {
			MethodHandles.Lookup in = MethodHandles.privateLookupIn(ThreadedLevelLightEngine.class, MethodHandles.lookup());
			status = in.findSpecial(LevelLightEngine.class, "updateSectionStatus", MethodType.methodType(void.class, SectionPos.class, boolean.class), ThreadedLevelLightEngine.class);
			propagate = in.findSpecial(LevelLightEngine.class, "propagateLightSources", MethodType.methodType(void.class, ChunkPos.class), ThreadedLevelLightEngine.class);
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			status = null;
			propagate = null;
		}
		SUPER_STATUS = status;
		SUPER_PROPAGATE = propagate;
	}

	/** For the engine's log: light-source tasks queued synced, and those that found their chunk no longer the engine's when they ran. */
	static long syncedQueued, syncedStale;

	/**
	 * `light.propagateLightSources(chunk)` made safe against the light thread's view of the chunk. The game's task reads the chunk's blocks
	 * when the light thread reaches it, and enqueues every emitter in them; the engine has light layers only for the sections it was told hold
	 * blocks (and their neighbours), and the block edits tell it at a chunk's finish, which can be ticks after the blocks went in: an
	 * emitter put into a section the engine thought empty, a task of an earlier finish still waiting, and the engine read a layer it did not
	 * have (`LayerLightSectionStorage.getStoredLevel`: "layer" is null; docs/light-crash.md). This is one task of the same place in the
	 * queue that first tells the engine every section's emptiness as it is as the task runs (what the scan will find), then does what the
	 * game's task does. A chunk no longer the engine's by then (unloaded, or loaded again as another) is left out: the game's task would find
	 * none, or the new one, which lights itself as it loads. What can still happen between the two steps (a block put in by the server
	 * thread at that moment) is skipped by `mixin/LightStorageGuardMixin` and repaired by `LightGuard`. Engines of other mods get the game's
	 * call, as `-Dorbital.edit.propagate=vanilla` gives every engine.
	 */
	static void propagate(ServerLevel level, ThreadedLevelLightEngine light, LevelChunk chunk) {
		ChunkPos pos = chunk.getPos();
		if (ADD_TASK == null || SUPER_STATUS == null || SUPER_PROPAGATE == null || OTHER_LIGHT || !Tuning.propagateSynced || StarlightRelight.of(light) != null) {
			light.propagateLightSources(pos);
			return;
		}
		LevelChunkSection[] sections = chunk.getSections();
		int minSectionY = chunk.getMinSectionY();
		Runnable task = () -> {
			try {
				if (!(level.getChunkSource().getChunkForLighting(pos.x(), pos.z()) instanceof ChunkAccess now) || now.getSections() != sections) {
					syncedStale++;
					return;
				}
				for (int i = 0; i < sections.length; i++) {
					SUPER_STATUS.invoke(light, SectionPos.of(pos.x(), minSectionY + i, pos.z()), sections[i].hasOnlyAir());
				}
				SUPER_PROPAGATE.invoke(light, pos);
			} catch (Throwable t) {
				throw new IllegalStateException("orbital: a chunk's light sources could not be propagated", t);
			}
		};
		try {
			ADD_TASK.invoke(light, pos.x(), pos.z(), PRE_UPDATE, task);
			syncedQueued++;
		} catch (Throwable t) {
			light.propagateLightSources(pos);
		}
	}

	/** Light-engine mods whose engine is not the game's (Moonrise is handled apart: it is asked for whole-chunk relights). */
	private static final boolean OTHER_LIGHT = dev.orbital.platform.Services.PLATFORM.isModLoaded("scalablelux")
		|| dev.orbital.platform.Services.PLATFORM.isModLoaded("starlight")
		|| dev.orbital.platform.Services.PLATFORM.isModLoaded("phosphor");

	/** Whether `light` takes a chunk's checks as one task (the game's own engine, reachable: not Moonrise's or another mod's). */
	public static boolean canBatch(ThreadedLevelLightEngine light) {
		return ADD_TASK != null && SUPER_CHECK != null && !OTHER_LIGHT && Tuning.columns && StarlightRelight.of(light) == null;
	}

	/**
	 * `positions` (BlockPos longs of chunk cx, cz) checked by the light engine as ThreadedLevelLightEngine.checkBlock checks each
	 * (a PRE_UPDATE task of that chunk calling LevelLightEngine.checkBlock), but in one task. False (nothing queued) when it cannot
	 * be: the caller then queues them one by one.
	 */
	public static boolean checkAll(ThreadedLevelLightEngine light, int cx, int cz, LongArrayList positions) {
		if (ADD_TASK == null || SUPER_CHECK == null || OTHER_LIGHT || positions.isEmpty()) {
			return positions.isEmpty();
		}
		long[] list = positions.toLongArray();
		Runnable task = () -> {
			BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
			try {
				for (long p : list) {
					SUPER_CHECK.invoke(light, (BlockPos) pos.set(p));
				}
			} catch (Throwable t) {
				throw new IllegalStateException("orbital: a batch of light checks failed", t);
			}
		};
		try {
			ADD_TASK.invoke(light, cx, cz, PRE_UPDATE, task);
			return true;
		} catch (Throwable t) {
			return false;
		}
	}

	/** Whether checkAll can be used (for the log). */
	public static String ways() {
		return (Tuning.columnsCheck ? "checked against the whole-chunk way: " + checkedChunks + " chunks, " + badHeights + " heightmap and " + badSky
			+ " sky-source values differ; " : "") + "changed columns only " + Tuning.columns + " (sky sources reachable " + (SOURCES != null) + "), light checks in one task a chunk " + (ADD_TASK != null && SUPER_CHECK != null && !OTHER_LIGHT)
			+ ", light sources in one task a chunk " + syncedQueued + " (" + syncedStale + " found their chunk gone when they ran)";
	}
}
