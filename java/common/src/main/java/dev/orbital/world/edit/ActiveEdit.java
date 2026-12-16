package dev.orbital.world.edit;

import com.mojang.datafixers.util.Either;
import dev.orbital.Blocks;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.EnumSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

/**
 * One `Blocks` edit being made into a level's chunk sections, in slices: it stops when its time is up and carries on where
 * it left off on a later tick (runs stay in order, and the `surface` heights are all read when it starts, before any change).
 * The Java side of what the Horizon fork's `world.edit-blocks` does in the game (the Rust mod only builds the runs: `strike.rs`'s
 * edits, `lib.rs`'s `edit`). Made and run by `BlockEdits` (`Item`), never by a laser.
 *
 * What a run does is what `fill ... strict` does to each block, without the rest: the block is set straight into its chunk
 * section (no neighbour or shape updates, no drops, no fluid ticks, no onPlace), the four heightmaps are kept right, a block
 * entity goes with its block, and the chunk is marked unsaved. What `fill` makes the world do next is done once a chunk, in
 * `finish`: light and the resend. With `FinishBatch` on (the default) that waits for the end of the tick's edits, so a chunk that
 * several edits change on one tick is finished once; off, each edit finishes its own chunks as its last run in each goes in.
 */
public final class ActiveEdit {
	private static final Logger LOG = LogUtils.getLogger();
	private static final Heightmap.Types[] MAPS = ChunkWork.MAPS;
	private static final Predicate<BlockState> ANY = s -> true;

	/** Numbers for the log: `propagateLightSources` tasks queued, `finish` calls and the time they took. */
	public static long propagateQueued, finishes, finishNanos;
	/** Chunks unloaded before their finish (its light and resend left out: `finish0`), for the log. */
	public static long unloadedFinishes;

	/** For the log: the light checks queued, over every edit (`LightChecks`). */
	public static long checkBlocksQueued() {
		return LightChecks.queued;
	}

	private final ServerLevel level;
	private final Blocks blocks;
	private final boolean clearOfPlayer;
	/** With clearOfPlayer: air where a run would fill a player, the run's own block round it (Blocks.clearToAir). */
	private final boolean clearToAir;
	private BlockState[] palette;
	private Predicate<BlockState>[] filters;
	private int[] base;
	private int next;
	private boolean prepared;
	/** The edit could not be made (a block that did not parse, an index past the end): left out whole. */
	public boolean failed;
	/** Told the lowest block each run changes (world/Leftovers: what the strike's last sweep looks at), or null. */
	public dev.orbital.world.Leftovers.Track track;
	private double[] players;
	/** The runs that are the last of their chunk. */
	private BitSet isLast;
	/** Chunks whose runs are all in, waiting to be finished (light, resend): held back while too many chunks are in flight. */
	private final ArrayDeque<ChunkWork> ready = new ArrayDeque<>();

	public ActiveEdit(ServerLevel level, Blocks blocks) {
		this.level = level;
		this.blocks = blocks;
		this.clearOfPlayer = blocks.clearOfPlayer;
		this.clearToAir = blocks.clearOfPlayer && blocks.clearToAir;
		this.lightChecks = new LightChecks(level, work);
	}

	/** [land first] The runs of a `keepLate` edit whose chunks were not loaded when they came due (null: none), in their order. */
	private ArrayList<Blocks.Run> lateRuns;

	public List<Blocks.Run> lateRuns() {
		return lateRuns == null ? List.of() : lateRuns;
	}

	public ServerLevel level() {
		return level;
	}

	public boolean done() {
		return failed || (next >= blocks.runs.size() && ready.isEmpty());
	}

	/** Whether some of it has gone into the world (a run made, or a chunk waiting to be finished). */
	public boolean started() {
		return !failed && prepared && (next > 0 || !ready.isEmpty());
	}

	public int runsLeft() {
		return failed ? 0 : blocks.runs.size() - next + ready.size();
	}

	/** Make the whole edit now, however long it takes and whatever is in flight (landing pieces, a cancelled strike's cleanup). */
	public void runAll() {
		while (!done()) {
			run(Long.MAX_VALUE, true);
		}
	}

	@SuppressWarnings("unchecked")
	private void prepare() {
		prepared = true;
		HolderLookup<Block> lookup = level.registryAccess().lookupOrThrow(Registries.BLOCK);
		try {
			palette = new BlockState[blocks.palette.size()];
			for (int i = 0; i < palette.length; i++) {
				palette[i] = BlockStateParser.parseForBlock(lookup, blocks.palette.get(i), false).blockState();
			}
			filters = new Predicate[blocks.filters.size()];
			for (int i = 0; i < filters.length; i++) {
				filters[i] = filter(BlockStateParser.parseForTesting(lookup, blocks.filters.get(i), false));
			}
		} catch (Exception e) {
			LOG.warn("block edit left out: {}", e.getMessage());
			failed = true;
			return;
		}
		int n = blocks.runs.size();
		for (Blocks.Run r : blocks.runs) {
			if (r.block() < 0 || r.block() >= palette.length || r.only() >= filters.length || r.height() < 0) {
				LOG.warn("block edit left out: an index past the end");
				failed = true;
				return;
			}
		}
		// (the last run of each chunk: its finishing work waits for that one)
		isLast = new BitSet(n);
		LongOpenHashSet seen = new LongOpenHashSet();
		for (int i = n - 1; i >= 0; i--) {
			Blocks.Run r = blocks.runs.get(i);
			if (seen.add(ChunkPos.pack(r.x() >> 4, r.z() >> 4))) {
				isLast.set(i);
			}
		}
		// (every `surface` height read now, before any change of this edit: first free block over MOTION_BLOCKING_NO_LEAVES)
		base = new int[n];
		LevelChunk cache = null;
		int cx = Integer.MIN_VALUE, cz = Integer.MIN_VALUE;
		for (int i = 0; i < n; i++) {
			Blocks.Run r = blocks.runs.get(i);
			if (!r.surface()) {
				continue;
			}
			if (cache == null || cx != r.x() >> 4 || cz != r.z() >> 4) {
				cx = r.x() >> 4;
				cz = r.z() >> 4;
				cache = level.getChunkSource().getChunkNow(cx, cz);
				if (FinishBatch.ON && cache != null) {
					// (an earlier edit of this tick may have left this chunk's heightmaps to be rebuilt at its finish: right first)
					FinishBatch.fresh(level, ChunkPos.pack(cx, cz));
				}
			}
			base[i] = cache == null ? Integer.MIN_VALUE : cache.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, r.x(), r.z()) + 1;
			if (FinishBatch.CHECK && cache != null) {
				FinishBatch.checkSurface(cache, r.x() & 15, r.z() & 15, base[i]);
			}
		}
		if (clearOfPlayer) {
			List<ServerPlayer> list = level.players();
			players = new double[list.size() * 3];
			int k = 0;
			for (ServerPlayer p : list) {
				// (a spectator is no obstacle)
				boolean ghost = p.isSpectator();
				players[k++] = ghost ? Double.NaN : p.getX();
				players[k++] = p.getY();
				players[k++] = p.getZ();
			}
		}
	}

	private static Predicate<BlockState> filter(Either<BlockStateParser.BlockResult, BlockStateParser.TagResult> parsed) {
		return parsed.map(block -> {
			BlockState want = block.blockState();
			List<Property<?>> props = new ArrayList<>(block.properties().keySet());
			return (Predicate<BlockState>) s -> {
				if (!s.is(want.getBlock())) {
					return false;
				}
				for (Property<?> p : props) {
					if (s.getValue(p) != want.getValue(p)) {
						return false;
					}
				}
				return true;
			};
		}, tag -> {
			HolderSet<Block> set = tag.tag();
			Map<String, String> vague = tag.vagueProperties();
			return (Predicate<BlockState>) s -> {
				if (!s.is(set)) {
					return false;
				}
				for (Map.Entry<String, String> e : vague.entrySet()) {
					Property<?> p = s.getBlock().getStateDefinition().getProperty(e.getKey());
					if (p == null) {
						return false;
					}
					Comparable<?> v = p.getValue(e.getValue()).orElse(null);
					if (v == null || s.getValue(p) != v) {
						return false;
					}
				}
				return true;
			};
		});
	}


	/** The edit's own chunks' work (FinishBatch off); with it on, the chunks it found not loaded (null) and those it changed. */
	private final Long2ObjectOpenHashMap<ChunkWork> work = new Long2ObjectOpenHashMap<>();
	private final LightChecks lightChecks;
	private ChunkWork lastWork;
	private long lastKey = Long.MIN_VALUE;

	private ChunkWork work(int cx, int cz) {
		long key = ChunkPos.pack(cx, cz);
		if (key == lastKey) {
			return lastWork;
		}
		ChunkWork w = work.get(key);
		if (FinishBatch.ON) {
			// (shared with the tick's other edits until the chunk is finished; a chunk once found not loaded stays left out, as below)
			if (w != null || !work.containsKey(key)) {
				w = FinishBatch.peek(level, key);
				if (w == null) {
					LevelChunk c = level.getChunkSource().getChunkNow(cx, cz);
					w = c == null ? null : FinishBatch.work(level, key, c);
				}
				work.put(key, w);
			}
		} else if (w == null && !work.containsKey(key)) {
			LevelChunk c = level.getChunkSource().getChunkNow(cx, cz);
			w = c == null ? null : new ChunkWork(c);
			work.put(key, w);
		}
		lastKey = key;
		lastWork = w;
		return w;
	}

	/**
	 * Make runs until the edit is done or `deadlineNanos` (System.nanoTime) has passed (at least one run goes in). A chunk is
	 * finished (light, resend) once its last run is in, while the chunks in flight are under the cap. Returns the blocks changed.
	 * Server thread.
	 */
	public long run(long deadlineNanos) {
		return run(deadlineNanos, false);
	}

	/** As `run`; `force` finishes chunks whatever is in flight. */
	public long run(long deadlineNanos, boolean force) {
		if (!prepared) {
			prepare();
		}
		if (failed) {
			return 0;
		}
		long changed = 0;
		// (what the world round a chunk holds may have changed since the last slice)
		lightChecks.newSlice();
		// (the chunks a slice before left waiting to be finished go first, as far as the time allows: one at least)
		int finished = 0;
		while (!ready.isEmpty() && (force || canAdmit()) && (finished == 0 || FinishBatch.clock() <= deadlineNanos)) {
			handOff(ready.pollFirst());
			finished++;
		}
		if (finished > 0 && FinishBatch.clock() > deadlineNanos) {
			return 0;
		}
		int n = blocks.runs.size();
		// [rcfix] (the world's lowest layer, its bedrock floor, is never changed: a run reaching it stops a block over it. A crater
		// cut down from the ground of a column at the bottom of a shaft went under the world, and its run of air took the floor with
		// it: a Nuke fired down a Plasma's shaft opened the world to the void, rc-check 2026-12-07 problem 1)
		int minY = FloorKept.ON ? Spans.floorKept(level.getMinY(), level.getMaxY()) : level.getMinY();
		int maxY = level.getMaxY();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int count = 0;
		while (next < n) {
			if (count > 0 && (count & 63) == 0 && FinishBatch.clock() > deadlineNanos) {
				break;
			}
			int i = next++;
			count++;
			Blocks.Run r = blocks.runs.get(i);
			ChunkWork w = null;
			int start = r.surface() ? (base[i] == Integer.MIN_VALUE ? Integer.MIN_VALUE : base[i] + r.y()) : r.y();
			if (start != Integer.MIN_VALUE) {
				int y1 = start + r.height() - 1;
				int y0 = Spans.clampLow(start, y1, minY, maxY);
				if (y0 != Integer.MAX_VALUE) {
					y1 = Spans.clampHigh(start, y1, minY, maxY);
					boolean inside = clearOfPlayer && inPlayer(r.x(), r.z(), y0, y1);
					// (clearToAir: a run of air is always made; any other that fills a player is split, air where they are)
					if (!inside || (clearToAir && palette[r.block()].isAir())) {
						w = work(r.x() >> 4, r.z() >> 4);
						if (w != null) {
							Predicate<BlockState> only = r.only() < 0 ? ANY : filters[r.only()];
							changed += setRun(w, r.x(), r.z(), y0, y1, palette[r.block()], only, pos);
						} else if (blocks.keepLate) {
							// [land first] its chunk is not loaded: kept for it (world/LateEdits), not left out for good
							if (lateRuns == null) {
								lateRuns = new ArrayList<>();
							}
							lateRuns.add(r);
						}
					} else if (clearToAir) {
						w = work(r.x() >> 4, r.z() >> 4);
						if (w != null) {
							Predicate<BlockState> only = r.only() < 0 ? ANY : filters[r.only()];
							int[] air = Spans.airSpans(r.x(), r.z(), y0, y1, players);
							int from = y0;
							for (int k = 0; k < air.length; k += 2) {
								if (from < air[k]) {
									changed += setRun(w, r.x(), r.z(), from, air[k] - 1, palette[r.block()], only, pos);
								}
								changed += setRun(w, r.x(), r.z(), air[k], air[k + 1], net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), only, pos);
								from = air[k + 1] + 1;
							}
							if (from <= y1) {
								changed += setRun(w, r.x(), r.z(), from, y1, palette[r.block()], only, pos);
							}
						}
					}
				}
			}
			if (isLast.get(i)) {
				long key = ChunkPos.pack(r.x() >> 4, r.z() >> 4);
				// (batched: whatever work the chunk has now, maybe made by another edit since this one last changed it; or none)
				ChunkWork done = FinishBatch.ON ? FinishBatch.peek(level, key) : work.get(key);
				if (done != null) {
					ready.add(done);
				}
			}
		}
		// (finish the chunks whose runs are all in, as far as the cap and the time allow: past the time, the next slice finishes them
		// first, unless this one has done nothing else)
		while (!ready.isEmpty() && (force || canAdmit()) && (FinishBatch.clock() <= deadlineNanos || (finished == 0 && count == 0))) {
			handOff(ready.pollFirst());
			finished++;
		}
		lastWork = null;
		lastKey = Long.MIN_VALUE;
		return changed;
	}

	private static boolean canAdmit() {
		return FinishBatch.ON ? FinishBatch.canAdmit() : Resend.canAdmit();
	}

	/** A chunk whose runs are all in: finished now (FinishBatch off), or marked due, finished once after the tick's edits. */
	private void handOff(ChunkWork w) {
		if (FinishBatch.ON) {
			FinishBatch.due(level, FinishBatch.key(w));
		} else {
			finish(level, w, lightChecks);
		}
	}

	/**
	 * The edit is dropped part made (dressing too far behind: BlockEdits sheds it): the chunks it changed are finished all the same
	 * (batched only; unbatched they were left as they were, as before).
	 */
	public void abandon() {
		if (!FinishBatch.ON || !prepared || failed) {
			return;
		}
		for (Long2ObjectOpenHashMap.Entry<ChunkWork> e : work.long2ObjectEntrySet()) {
			if (e.getValue() != null) {
				FinishBatch.due(level, e.getLongKey());
			}
		}
		ready.clear();
	}

	private boolean inPlayer(int x, int z, int y0, int y1) {
		for (int k = 0; k < players.length; k += 3) {
			if (!Double.isNaN(players[k]) && Spans.inPlayer(x, z, y0, y1, players[k], players[k + 1], players[k + 2])) {
				return true;
			}
		}
		return false;
	}

	private long setRun(ChunkWork w, int x, int z, int y0, int y1, BlockState state, Predicate<BlockState> only, BlockPos.MutableBlockPos pos) {
		LevelChunk chunk = w.chunk;
		int lx = x & 15, lz = z & 15;
		long changed = 0;
		boolean newAir = state.isAir();
		int newDamp = state.getLightDampening();
		int newEmit = state.getLightEmission();
		boolean newShape = state.useShapeForLightOcclusion();
		int top = ColumnFix.NONE, low = 0;
		for (int y = y0; y <= y1;) {
			int idx = chunk.getSectionIndex(y);
			int end = Spans.sectionEnd(y, y1);
			LevelChunkSection section = chunk.getSection(idx);
			boolean wasEmpty = section.hasOnlyAir();
			if (wasEmpty && newAir) {
				y = end + 1;
				continue;
			}
			if (w.touched[idx] == 0) {
				w.touched[idx] = (byte) (wasEmpty ? 1 : 2);
			}
			for (; y <= end; y++) {
				int ly = y & 15;
				BlockState old = section.getBlockState(lx, ly, lz);
				if (old == state || !only.test(old)) {
					continue;
				}
				section.setBlockState(lx, ly, lz, state, false);
				changed++;
				if (top == ColumnFix.NONE) {
					low = y;
				}
				top = y;
				if (!w.reprime) {
					if (Tuning.primeHeightmaps && ++w.changed > Tuning.primeOver) {
						// (so many that the heightmaps are rebuilt once, at the end, instead of kept block by block)
						w.reprime = true;
						w.stale = true;
					} else {
						for (Heightmap h : w.maps) {
							h.update(lx, y, lz, state);
						}
					}
				} else {
					w.stale = true;
				}
				if (LightEngine.hasDifferentLightProperties(old, state)) {
					w.lit = true;
					if (newEmit > 0) {
						// (a new light: the emitters round this chunk are looked for again)
						lightChecks.newLight(ChunkPos.pack(x >> 4, z >> 4));
					}
					int bit = (idx << 12) | (ly << 8) | (lz << 4) | lx;
					int oldEmit = old.getLightEmission();
					boolean shape = newShape || old.useShapeForLightOcclusion();
					int dd = newDamp - old.getLightDampening();
					if (shape || oldEmit != 0 || newEmit != 0 || dd == 0) {
						w.always.add(BlockPos.asLong(x, y, z));
					} else {
						w.mark(dd > 0, bit);
					}
				}
				if (old.hasBlockEntity() && !state.shouldChangedStateKeepBlockEntity(old)) {
					chunk.removeBlockEntity(pos.set(x, y, z));
				}
				if (state.hasBlockEntity()) {
					pos.set(x, y, z);
					BlockEntity be = chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK);
					if (be != null && !be.isValidBlockState(state)) {
						chunk.removeBlockEntity(pos);
						be = null;
					}
					if (be == null) {
						be = ((EntityBlock) state.getBlock()).newBlockEntity(pos.immutable(), state);
						if (be != null) {
							chunk.addAndRegisterBlockEntity(be);
						}
					} else {
						be.setBlockState(state);
						chunk.addAndRegisterBlockEntity(be);
					}
				}
				// (a village's beds and workstations: as `setBlock` keeps them)
				if (PoiTypes.forState(old).isPresent() || PoiTypes.forState(state).isPresent()) {
					level.updatePOIOnBlockStateChange(pos.set(x, y, z), old, state);
				}
			}
		}
		if (top != ColumnFix.NONE) {
			int c = lx + (lz << 4);
			w.top[c] = Math.max(w.top[c], top);
			if (track != null) {
				track.note(x, low, z);
			}
		}
		return changed;
	}

	/**
	 * A chunk's share of what the world does after a change: sections' emptiness, heightmaps and sky-light sources (`ColumnFix`), the
	 * light checks (`LightChecks`, `checks`: which knows the neighbours' changes), saving, the light oracle's note (`Oracle`) and the
	 * resend (`Resend`). Called by the edit itself (FinishBatch off) or by `FinishBatch.flush`.
	 */
	static void finish(ServerLevel level, ChunkWork w, LightChecks checks) {
		long t0 = System.nanoTime();
		finish0(level, w, checks);
		finishes++;
		finishNanos += System.nanoTime() - t0;
	}

	private static void finish0(ServerLevel level, ChunkWork w, LightChecks lightChecks) {
		LevelChunk chunk = w.chunk;
		ThreadedLevelLightEngine light = level.getChunkSource().getLightEngine();
		boolean moonrise = StarlightRelight.of(light) != null;
		int cx = chunk.getPos().x(), cz = chunk.getPos().z();
		if (level.getChunkSource().getChunkNow(cx, cz) != chunk) {
			// (the chunk was unloaded between its blocks and its finish (a FinishBatch flush carried to a later tick): the light
			// engine has let go of its sections, and a `propagateLightSources` for it enqueues its emitters into sections with no
			// light storage, which throws on the light thread (LayerLightSectionStorage.getStoredLevel: "layer" is null) and stops
			// every later edit's light. Its light and resend are left out; the next load lights it from its blocks)
			unloadedFinishes++;
			return;
		}
		boolean any = false;
		for (int i = 0; i < w.sections; i++) {
			if (w.touched[i] == 0) {
				continue;
			}
			any = true;
			boolean wasEmpty = w.touched[i] == 1;
			boolean isEmpty = chunk.getSection(i).hasOnlyAir();
			if (wasEmpty != isEmpty) {
				int sy = chunk.getSectionYFromSectionIndex(i);
				if (!moonrise) {
					light.updateSectionStatus(SectionPos.of(cx, sy, cz), isEmpty);
				}
				level.getChunkSource().onSectionEmptinessChanged(cx, sy, cz, isEmpty);
			}
		}
		if (!any) {
			return;
		}
		boolean sky = w.lit && !moonrise;
		// (the changed columns only, heightmaps and sky-light sources in one pass down each; else the whole chunk, each apart)
		// (`stale`: the heightmaps not kept since `reprime` was set; right already if a later edit's surface read put them right and
		// nothing changed after: FinishBatch.fresh. Unbatched, `stale` is `reprime`)
		boolean fixed = Tuning.columns && (w.stale || sky) && ColumnFix.fix(chunk, w.stale ? w.maps : null, MAPS, sky, w.top);
		if (w.stale && !fixed) {
			primeHeights(chunk, w);
		}
		if (fixed && Tuning.columnsCheck) {
			ColumnFix.compare(chunk, MAPS, w.reprime, sky);
		}
		// (Moonrise relights the whole chunk itself, from the blocks, when it is sent: nothing to queue for it)
		if (sky) {
			if (!fixed) {
				chunk.initializeLightSources();
			}
			lightChecks.queue(w, light, cx, cz);
			if (!Tuning.legacyLight) {
				// (sky light straight down every open column, and the block light of the chunk's emitters, in one task)
				ColumnFix.propagate(level, light, chunk);
				propagateQueued++;
			}
		}
		chunk.markUnsaved();
		Oracle.record(level, cx, cz, w.changed);
		Resend.request(level, cx, cz);
	}

	/** Rebuild the four heightmaps from the blocks: reset first (a column with nothing in it is not touched by the rebuild). */
	static void primeHeights(LevelChunk chunk, ChunkWork w) {
		for (int i = 0; i < 4; i++) {
			Heightmap h = w.maps[i];
			h.setRawData(chunk, MAPS[i], new long[h.getRawData().length]);
		}
		Heightmap.primeHeightmaps(chunk, EnumSet.copyOf(java.util.Arrays.asList(MAPS)));
	}

}
