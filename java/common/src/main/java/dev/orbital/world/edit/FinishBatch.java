package dev.orbital.world.edit;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * A chunk finished once a tick, however many edits change it that tick. Finishing a chunk (its heightmaps and sky-light sources,
 * its light checks, the resend: `ActiveEdit.finish`) is the dearest part of an edit after its blocks, and a wave's parts, their tidies
 * and the trees they fell are separate edits that often change the same chunk on the same tick: the Fold finished 98% of its
 * chunk-ticks more than once (22,750 finishes, ~630 ms of server time a strike), the Rod, Nuke, Convergence and Six Stars 40-46%
 * (docs/round-2026-12-04-refactor/w2-land.md section 6, w2-finish.md).
 *
 * So while this is on, the edits share one `ChunkWork` per chunk (`work`): each edit still sets its blocks at once, in its order, and
 * reads its surface heights when it starts, exactly as before; only the finish waits. When an edit's last run in a chunk is in, the
 * chunk is marked due (`due`) instead of finished, and `BlockEdits.tick` finishes every due chunk once, after the tick's edits
 * (`flush`), with all their changes together. A chunk another edit still has runs to make in is finished then too (that edit carries
 * on into a new `ChunkWork`). The flush stops at the tick's edit deadline (one chunk at least) and the rest stay due, first next
 * tick, as an edit finishing its own chunks stopped between them; while any is due, `BlockEdits.pending` is true for every owner.
 *
 * What it must keep right between two edits of a tick:
 * <ul>
 * <li>the heightmaps, which a later edit's `surface` runs read when it starts (a tidy after its blast): kept block by block as
 * before, except in a chunk so changed that they are rebuilt at its finish (`ChunkWork.reprime`); such a chunk is put right at the
 * read (`fresh`) before the later edit reads it, so it reads what it read before;</li>
 * <li>the in-flight cap (`Resend.canAdmit`): a due chunk not yet in flight counts as in flight (`reserved`), so an edit holds back as
 * it did;</li>
 * <li>the tick's time: the finishes owed are counted against the edits' time caps (`clock`), at what a finish has cost lately.</li>
 * </ul>
 * Nothing else reads the land between two edits of a tick: the strikes' stages and commands, the debris and the leftover sweep all
 * run before `BlockEdits.tick`'s edits, and `Blocks.made` callbacks only count.
 *
 * `-Dorbital.finish.batch=off`: every edit finishes its own chunks as before (for comparing). Callers: `ActiveEdit` (`work`, `peek`,
 * `due`, `fresh`, `canAdmit`, `clock`), `BlockEdits` (`flush`, `clock`, `idle`, `due`, `clear`, `stats`).
 */
public final class FinishBatch {
	private FinishBatch() {}

	/** On unless `-Dorbital.finish.batch=off`. */
	public static final boolean ON = !"off".equals(System.getProperty("orbital.finish.batch"));

	private static final class Lv {
		final ServerLevel level;
		/** Every chunk an edit has changed and that has not been finished since, shared by the edits. */
		final Long2ObjectOpenHashMap<ChunkWork> work = new Long2ObjectOpenHashMap<>();
		/** The chunks to finish at the flush, in the order they became due. */
		final LongLinkedOpenHashSet due = new LongLinkedOpenHashSet();
		final LightChecks checks;

		Lv(ServerLevel level) {
			this.level = level;
			this.checks = new LightChecks(level, work);
		}
	}

	private static final Map<ServerLevel, Lv> LEVELS = new IdentityHashMap<>();
	/** Due chunks not in flight yet (they will be once finished), over every level. */
	private static int reserved;
	/** Due chunks over every level, waiting for the flush. */
	private static int dueCount;
	/**
	 * What a finish has cost lately (ns): the time owed for the due chunks. Up at once (half way to a dearer flush's cost a chunk),
	 * down slowly: an estimate too low lets a tick's edits run past their caps (the Planet Killer's ~90 us finishes against the first
	 * 25 us guess made 35 ms edit ticks).
	 */
	private static double finishNanos = 60_000;
	/** The last flush: how long it took and how many chunks, for the engine's slow-tick line. */
	public static long lastFlushNanos;
	public static int lastFlushChunks;

	/** For the log: chunk finishes asked for (one an edit a chunk, as there were before), made, and heightmaps put right early. */
	private static long asked, made, refreshed, flushes, carried, stale;

	private static Lv lv(ServerLevel level) {
		Lv l = LEVELS.get(level);
		if (l == null) {
			l = new Lv(level);
			LEVELS.put(level, l);
		}
		return l;
	}

	/** The shared work of chunk `key` (`chunk`), made if no edit has changed it since its last finish. */
	static ChunkWork work(ServerLevel level, long key, LevelChunk chunk) {
		Lv l = lv(level);
		ChunkWork w = l.work.get(key);
		if (w == null) {
			w = new ChunkWork(chunk);
			l.work.put(key, w);
		}
		return w;
	}

	/** The shared work of chunk `key` if an edit has changed it since its last finish, else null. */
	static ChunkWork peek(ServerLevel level, long key) {
		Lv l = LEVELS.get(level);
		ChunkWork w = l == null ? null : l.work.get(key);
		if (w != null) {
			LevelChunk now = level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key));
			if (now != null && now != w.chunk) {
				// (the chunk was unloaded and loaded again since an edit changed it: the work holds the old one, whose blocks nothing
				// will see. An edit's blocks went into a chunk no longer in the world, and its finish is nothing to do for the new one)
				l.work.remove(key);
				if (l.due.remove(key)) {
					dueCount--;
					if (!Resend.inFlight(level, key)) {
						reserved = Math.max(0, reserved - 1);
					}
				}
				stale++;
				return null;
			}
		}
		return w;
	}

	/** An edit's last run in chunk `key` is in: the chunk is finished at the flush (once, whoever else marks it). */
	static void due(ServerLevel level, long key) {
		asked++;
		Lv l = LEVELS.get(level);
		if (l == null || !l.work.containsKey(key) || !l.due.add(key)) {
			return;
		}
		dueCount++;
		if (!Resend.inFlight(level, key)) {
			reserved++;
		}
	}

	/** Whether another chunk may be let in: the in-flight cap with the due chunks counted as in flight. */
	static boolean canAdmit() {
		return Resend.inFlight() + reserved < Resend.inFlightCap();
	}

	/** System.nanoTime with the finishes owed added (what the time caps compare: the finishes were made inside them before). */
	public static long clock() {
		return System.nanoTime() + (ON ? (long) (dueCount * finishNanos) : 0L);
	}

	/**
	 * Before a `surface` run of chunk `key` is read: if its heightmaps wait for its finish to be rebuilt (`ChunkWork.stale`), they are
	 * rebuilt now, for its changed columns, so the read sees the blocks as they are, as it did when each edit finished its own chunks.
	 */
	static void fresh(ServerLevel level, long key) {
		Lv l = LEVELS.get(level);
		ChunkWork w = l == null ? null : l.work.get(key);
		if (w == null || !w.stale) {
			return;
		}
		if (!(Tuning.columns && ColumnFix.fix(w.chunk, w.maps, ChunkWork.MAPS, false, w.top))) {
			ActiveEdit.primeHeights(w.chunk, w);
		}
		w.stale = false;
		refreshed++;
	}

	/** Finish every due chunk once, however long it takes (`cancel` and the landed pieces: they were made whole before). */
	public static void flush() {
		flush(Long.MAX_VALUE);
	}

	/**
	 * Finish the due chunks once each, in the order they became due, until `deadlineNanos` (System.nanoTime) has passed (one at
	 * least): BlockEdits.tick, after the tick's edits, with the tick's edit deadline. What is left stays due, first in line next tick,
	 * and the tick's next edits add to it (one chunk's finish can take 5-9 ms: the Planet Killer's shaft chunks, ~6,000 light checks
	 * each; edits finishing their own chunks stopped between chunks at the deadline the same way). While any is due every owner's edits
	 * count as waiting (`idle`), so no strike lets its land go with a chunk unfinished. Server thread.
	 */
	public static void flush(long deadlineNanos) {
		if (dueCount == 0) {
			lastFlushNanos = 0;
			lastFlushChunks = 0;
			return;
		}
		long t0 = System.nanoTime();
		int n = 0;
		boolean late = false;
		for (Lv l : LEVELS.values()) {
			if (l.due.isEmpty() || late) {
				continue;
			}
			// (every block of the tick is in: the emitters round a chunk are looked for afresh, once a flush)
			l.checks.newSlice();
			LongArrayList finished = new LongArrayList();
			while (!l.due.isEmpty()) {
				if (n > 0 && System.nanoTime() > deadlineNanos) {
					late = true;
					break;
				}
				long key = l.due.removeFirstLong();
				ActiveEdit.finish(l.level, l.work.get(key), l.checks);
				finished.add(key);
				dueCount--;
				n++;
			}
			// (forgotten only once this flush's are all finished: a chunk's light checks look at its neighbours' changes)
			for (int i = 0; i < finished.size(); i++) {
				l.work.remove(finished.getLong(i));
			}
		}
		made += n;
		flushes++;
		reserved = 0;
		if (dueCount > 0) {
			carried += dueCount;
			for (Lv l : LEVELS.values()) {
				for (long key : l.due) {
					if (!Resend.inFlight(l.level, key)) {
						reserved++;
					}
				}
			}
		}
		long took = System.nanoTime() - t0;
		lastFlushNanos = took;
		lastFlushChunks = n;
		if (n > 0) {
			double each = took / (double) n;
			finishNanos += (each > finishNanos ? 0.5 : 0.05) * (each - finishNanos);
		}
	}

	/** Whether no chunk waits for its finish (BlockEdits.pending and waiting count one that does). */
	public static boolean idle() {
		return dueCount == 0;
	}

	/** Chunks waiting for their finish. */
	public static int due() {
		return dueCount;
	}

	/** The key of `w`'s chunk. */
	static long key(ChunkWork w) {
		return ChunkPos.pack(w.chunk.getPos().x(), w.chunk.getPos().z());
	}

	/** A different game: nothing of the last one's is kept. */
	public static void clear() {
		LEVELS.clear();
		reserved = 0;
		dueCount = 0;
	}

	// ---- TEST HOOK (-Dorbital.finish.check=true): every `surface` read checked against the blocks

	/** Check every surface read of `prepare` against a scan of the column's blocks (both ways, batched or not). */
	public static final boolean CHECK = Boolean.getBoolean("orbital.finish.check");
	static long surfaceReads, surfaceWrong;

	/** The first free block over MOTION_BLOCKING_NO_LEAVES at (x, z) as the blocks say, against `read` (what the heightmap said). */
	static void checkSurface(LevelChunk chunk, int x, int z, int read) {
		surfaceReads++;
		net.minecraft.core.BlockPos.MutableBlockPos pos = new net.minecraft.core.BlockPos.MutableBlockPos();
		int top = chunk.getHighestFilledSectionIndex() < 0 ? chunk.getMinY() : (chunk.getSectionYFromSectionIndex(chunk.getHighestFilledSectionIndex()) << 4) + 16;
		int want = chunk.getMinY();
		java.util.function.Predicate<net.minecraft.world.level.block.state.BlockState> opaque = net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES.isOpaque();
		for (int y = top - 1; y >= chunk.getMinY(); y--) {
			net.minecraft.world.level.block.state.BlockState st = chunk.getBlockState(pos.set(x, y, z));
			if (!st.isAir() && opaque.test(st)) {
				want = y + 1;
				break;
			}
		}
		if (want != read) {
			surfaceWrong++;
		}
	}

	/** One line for the engine's log. */
	public static String stats() {
		String check = CHECK ? "; surface reads checked " + surfaceReads + ", wrong " + surfaceWrong : "";
		if (!ON) {
			return "finishes not batched (orbital.finish.batch=off)" + check;
		}
		return "finishes batched: " + asked + " asked, " + made + " made in " + flushes + " flushes (" + carried + " carried to the next tick), " + refreshed + " heightmaps put right early" + (stale > 0 ? ", " + stale + " chunks' work dropped as the chunk had been loaded again" : "") + check;
	}
}
