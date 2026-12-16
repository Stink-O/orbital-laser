package dev.orbital.world.edit;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.ChunkPos;

/**
 * The light checks of the strikes' own commands (`fill`, `setblock`, `clone`...), handed to the light thread as one task a chunk
 * at the end of the strikes' turn in the tick, instead of one task a block as the game queues them (2026-12-03, the low-spec round).
 *
 * Why: the game's light thread works its queue in batches, and every batch that changes any light copies the whole of its section
 * maps (`LayerLightSectionStorage.swapSectionMap`: a Long2ObjectOpenHashMap with an entry for every loaded section, sky and block).
 * With a big strike's land force-loaded that map is 0.5-1 MB, an object G1 makes humongous at a 2-3 GB heap, and a batch is cut
 * every 1,000 tasks: a tick of `fill`s that changes 20,000 blocks was 20 batches and 30-60 MB of these copies, a tick. The checks
 * themselves are the same ones in the same order for each chunk (`LevelLightEngine.checkBlock`, as the game's own task calls it);
 * only how many tasks carry them changes, as `ColumnFix.checkAll` already does for the block edits. Light converges to the same
 * values whichever batch a check lands in (the server game test compares light against a full relight: `orbital.edit.oracle`).
 *
 * Only on the server thread, only while `Strike.run` performs a strike's command (`begin`/`end`), and only with the game's own light
 * engine (not Moonrise, Starlight, ScalableLux or Phosphor: `ColumnFix.canBatch`). `-Dorbital.edit.cmdlight=off` turns it off.
 *
 * Callers: `mixin/LightCheckMixin` (`hold`), `Strike` (`begin`/`end` round each strike command, `flush` after the strikes' turn),
 * `BlockEdits` (`stats`). Every check seen is also told to `world/Leftovers` (`noteCommand`), on or off, whatever the light engine:
 * the blocks a strike's commands changed, for its last sweep.
 */
public final class CmdLight {
	private CmdLight() {}

	public static volatile boolean on = !"off".equals(System.getProperty("orbital.edit.cmdlight"));

	/** The thread collecting now (the server thread inside a strike's command), or null. */
	private static volatile Thread collector;
	/** Each light engine's checks waiting, by chunk in the order first seen, each chunk's in the order made. */
	private static final Map<ThreadedLevelLightEngine, Long2ObjectLinkedOpenHashMap<LongArrayList>> WAITING = new IdentityHashMap<>();
	/** Numbers for the log: checks held and the tasks they went in as. */
	public static long held, tasks, fellBack;

	/** The level of the strike whose command runs (for the light oracle's record, a test hook). */
	private static net.minecraft.server.level.ServerLevel level;
	private static final Map<ThreadedLevelLightEngine, net.minecraft.server.level.ServerLevel> LEVELS = new IdentityHashMap<>();

	/**
	 * A strike's command in `level` starts (server thread). Its light checks are seen whether or not they are held: each is a block
	 * the command changed, told to the strike's last sweep for what is left hanging (world/Leftovers).
	 */
	public static void begin(net.minecraft.server.level.ServerLevel in) {
		level = in;
		collector = Thread.currentThread();
	}

	/** [rcfix] Whether a strike's command is running on this thread now (FloorKept: what it would set in the world's floor is refused). */
	public static boolean collecting() {
		return collector == Thread.currentThread();
	}

	/** It has ended. The checks wait for `flush`. */
	public static void end() {
		collector = null;
		level = null;
	}

	/**
	 * From ThreadedLevelLightEngine.checkBlock (the mixin): whether this check is held to go in with the rest of its chunk's. False
	 * (the game queues it as ever) off the collecting thread, or when this engine cannot take a batch.
	 */
	public static boolean hold(ThreadedLevelLightEngine engine, BlockPos pos) {
		if (collector != Thread.currentThread()) {
			return false;
		}
		if (level != null) {
			dev.orbital.world.Leftovers.noteCommand(level, pos.getX(), pos.getY(), pos.getZ());
		}
		if (!ColumnFix.canBatch(engine)) {
			return false;
		}
		if (level != null && Tuning.oracle && level.getChunkSource().getLightEngine() == engine) {
			LEVELS.put(engine, level);
			if (!on) {
				// (TEST HOOK, off: the game queues the check as ever; its chunk is only told to the light oracle, to compare against)
				Oracle.record(level, pos.getX() >> 4, pos.getZ() >> 4, 1);
				return false;
			}
		}
		if (!on) {
			return false;
		}
		WAITING.computeIfAbsent(engine, e -> new Long2ObjectLinkedOpenHashMap<>())
			.computeIfAbsent(ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4), k -> new LongArrayList())
			.add(pos.asLong());
		held++;
		return true;
	}

	/** Hand what is held to the light engines, a task a chunk (server thread: after the strikes' turn, before the block edits). */
	public static void flush() {
		collector = null;
		if (WAITING.isEmpty()) {
			return;
		}
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (Map.Entry<ThreadedLevelLightEngine, Long2ObjectLinkedOpenHashMap<LongArrayList>> e : WAITING.entrySet()) {
			ThreadedLevelLightEngine light = e.getKey();
			for (Long2ObjectLinkedOpenHashMap.Entry<LongArrayList> c : e.getValue().long2ObjectEntrySet()) {
				long key = c.getLongKey();
				LongArrayList list = c.getValue();
				if (ColumnFix.checkAll(light, ChunkPos.getX(key), ChunkPos.getZ(key), list)) {
					tasks++;
					// (TEST HOOK: the light oracle checks a few of these chunks against a full relight too, as the edits')
					var lv = LEVELS.get(light);
					if (lv != null) {
						Oracle.record(lv, ChunkPos.getX(key), ChunkPos.getZ(key), list.size());
					}
				} else {
					// (one by one, as the game would have: the batch could not be queued)
					fellBack += list.size();
					for (int i = 0; i < list.size(); i++) {
						light.checkBlock(pos.set(list.getLong(i)));
					}
				}
			}
		}
		WAITING.clear();
		LEVELS.clear();
	}

	/** Forget what is held (the server has stopped). */
	public static void clear() {
		collector = null;
		level = null;
		WAITING.clear();
		LEVELS.clear();
	}

	/** One line for the engine's log. */
	public static String stats() {
		return "strike commands' light checks " + held + " in " + tasks + " tasks" + (fellBack > 0 ? " (" + fellBack + " one by one)" : "") + (on ? "" : " (off)");
	}
}
