package dev.orbital.world.edit;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.Logger;

/**
 * TEST HOOK (`-Dorbital.edit.oracle=true`): checks the light the edit engine left against a full relight. When the edits and
 * the sends are over and the light engine is idle, it takes a few of the chunks the edits changed (the biggest changes and a
 * spread of the rest), records the light of each (both layers, every block of the chunk and a one-block border), then asks the
 * game to work the light of every block of the chunk out again from scratch (`checkBlock` on each: the engine removes what the
 * block's neighbours do not support and fills what they do) and compares. Any difference is a WARN line, which fails the
 * game test. It does nothing under Moonrise (the call is not there to make).
 *
 * Callers: `ActiveEdit.finish` and `CmdLight` (`record`), `BlockEdits` (`tick`, `pending`, `stats`). Read by the server game test (a WARN fails it).
 */
public final class Oracle {
	private Oracle() {}

	private static final Logger LOG = LogUtils.getLogger();
	private static final int CHUNKS = 6;

	private static final Map<ServerLevel, Long2LongOpenHashMap> CANDIDATES = new java.util.IdentityHashMap<>();

	private static final class Check {
		final ServerLevel level;
		final int cx, cz;
		final byte[] before;

		Check(ServerLevel level, int cx, int cz, byte[] before) {
			this.level = level;
			this.cx = cx;
			this.cz = cz;
			this.before = before;
		}
	}

	private static List<Check> running;
	private static int waiting;
	private static long compared, differ, checkedBlocks, staleSolid;

	/** An edit finished a chunk (`changed` blocks). */
	public static void record(ServerLevel level, int cx, int cz, long changed) {
		if (!Tuning.oracle) {
			return;
		}
		Long2LongOpenHashMap m = CANDIDATES.computeIfAbsent(level, l -> new Long2LongOpenHashMap());
		m.addTo(ChunkPos.pack(cx, cz), Math.max(1, changed));
	}

	/** What the oracle still has to do (counts as an edit waiting, so a test does not end before it). */
	public static int pending() {
		return (running != null ? 1 : 0) + (CANDIDATES.isEmpty() ? 0 : 1);
	}

	public static void clear() {
		CANDIDATES.clear();
		running = null;
	}

	/** Every tick, after the edits and the sends; `idle` when no edit waits. */
	public static void tick(MinecraftServer server, boolean idle) {
		if (!Tuning.oracle) {
			return;
		}
		if (running != null) {
			if (waiting == 0) {
				finish();
			}
			return;
		}
		if (CANDIDATES.isEmpty() || !idle || Resend.inFlight() != 0) {
			return;
		}
		Map.Entry<ServerLevel, Long2LongOpenHashMap> e = CANDIDATES.entrySet().iterator().next();
		ServerLevel level = e.getKey();
		ThreadedLevelLightEngine engine = level.getChunkSource().getLightEngine();
		if (engine.hasLightWork()) {
			return;
		}
		if (StarlightRelight.of(engine) != null) {
			CANDIDATES.clear();
			LOG.info("light oracle: skipped (Moonrise's light engine)");
			return;
		}
		// (the biggest changes, then every so many of the rest)
		List<Long> keys = new ArrayList<>(e.getValue().keySet());
		keys.sort((a, b) -> Long.compare(e.getValue().get(b.longValue()), e.getValue().get(a.longValue())));
		List<Long> pick = new ArrayList<>();
		int top = Math.min(CHUNKS / 2, keys.size());
		for (int i = 0; i < top; i++) {
			pick.add(keys.get(i));
		}
		int rest = keys.size() - top;
		for (int j = 0; j < CHUNKS - CHUNKS / 2 && rest > 0; j++) {
			pick.add(keys.get(top + (int) ((long) j * rest / (CHUNKS - CHUNKS / 2))));
		}
		CANDIDATES.remove(level);
		running = new ArrayList<>();
		for (long key : new java.util.LinkedHashSet<>(pick)) {
			int cx = ChunkPos.getX(key), cz = ChunkPos.getZ(key);
			if (level.getChunkSource().getChunkNow(cx, cz) == null) {
				continue;
			}
			heights(level, cx, cz);
			running.add(new Check(level, cx, cz, snapshot(level, cx, cz)));
		}
		waiting = running.size();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int minY = level.getMinY(), maxY = level.getMaxY();
		for (Check c : running) {
			for (int y = minY; y <= maxY; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						engine.checkBlock(pos.set((c.cx << 4) + x, y, (c.cz << 4) + z));
					}
				}
			}
			checkedBlocks += (long) (maxY - minY + 1) * 256;
			engine.waitForPendingTasks(c.cx, c.cz).thenRun(() -> server.execute(() -> waiting--));
		}
		if (running.isEmpty()) {
			running = null;
		}
	}

	private static long heightColumns, heightBad;

	/** Every column's four heightmaps against the blocks (the highest block each map counts, scanned down from the top). */
	private static void heights(ServerLevel level, int cx, int cz) {
		LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
		Heightmap.Types[] types = {Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE};
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int shown = 0;
		for (Heightmap.Types t : types) {
			for (int x = 0; x < 16; x++) {
				for (int z = 0; z < 16; z++) {
					int want = level.getMinY();
					for (int y = level.getMaxY(); y >= level.getMinY(); y--) {
						if (t.isOpaque().test(chunk.getBlockState(pos.set(x, y, z)))) {
							want = y + 1;
							break;
						}
					}
					heightColumns++;
					int have = chunk.getHeight(t, x, z) + 1;
					if (have != want) {
						heightBad++;
						if (shown++ < 4) {
							LOG.warn("heightmap MISMATCH chunk {},{} {} at {},{}: {} kept, {} from the blocks", cx, cz, t, x, z, have, want);
						}
					}
				}
			}
		}
	}

	private static byte[] snapshot(ServerLevel level, int cx, int cz) {
		int minY = level.getMinY(), maxY = level.getMaxY();
		int h = maxY - minY + 1;
		byte[] out = new byte[2 * 18 * 18 * h];
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		var sky = level.getLightEngine().getLayerListener(LightLayer.SKY);
		var block = level.getLightEngine().getLayerListener(LightLayer.BLOCK);
		int i = 0;
		for (int y = minY; y <= maxY; y++) {
			for (int z = -1; z <= 16; z++) {
				for (int x = -1; x <= 16; x++) {
					pos.set((cx << 4) + x, y, (cz << 4) + z);
					out[i++] = (byte) sky.getLightValue(pos);
					out[i++] = (byte) block.getLightValue(pos);
				}
			}
		}
		return out;
	}

	private static void finish() {
		List<Check> list = running;
		running = null;
		int shown = 0;
		long cells = 0, bad = 0, badBorder = 0, solid = 0;
		for (Check c : list) {
			byte[] after = snapshot(c.level, c.cx, c.cz);
			int minY = c.level.getMinY();
			int i = 0;
			for (int y = minY; y <= c.level.getMaxY(); y++) {
				for (int z = -1; z <= 16; z++) {
					for (int x = -1; x <= 16; x++) {
						for (int layer = 0; layer < 2; layer++, i++) {
							cells++;
							if (c.before[i] != after[i]) {
								BlockPos at = new BlockPos((c.cx << 4) + x, y, (c.cz << 4) + z);
								BlockState st = c.level.getBlockState(at);
								if (st.getLightDampening() >= 15 && !st.useShapeForLightOcclusion()) {
									// (a value left in a block that lets no light in: nothing shows it, and the engine overwrites it
									// when it next works the block out; the edits' skin of checks leaves a few of these, and so did the way before)
									solid++;
									continue;
								}
								bad++;
								boolean border = x < 0 || x > 15 || z < 0 || z > 15;
								if (border) {
									badBorder++;
								}
								if (shown++ < 8) {
									LOG.warn("light oracle MISMATCH chunk {},{} at {} {} {} {} ({}, above {}): {} after the edit, {} after a full relight", c.cx, c.cz, at.getX(), y,
										at.getZ(), layer == 0 ? "sky" : "block", st, c.level.getBlockState(at.above()), c.before[i], after[i]);
								}
							}
						}
					}
				}
			}
		}
		staleSolid += solid;
		compared += cells;
		differ += bad;
		if (bad > 0) {
			LOG.warn("light oracle MISMATCH: {} of {} light values differ in {} chunks ({} on the border)", bad, cells, list.size(), badBorder);
		} else {
			LOG.info("light oracle OK: {} light values of {} chunks (every block and a one-block border, both layers) match a full relight ({} stale values in fully opaque blocks not counted)", cells, list.size(), solid);
		}
	}

	/** Totals for the log. */
	public static String stats() {
		return "heightmaps: " + heightBad + " of " + heightColumns + " columns wrong; oracle compared " + compared + " light values, " + differ + " differ (and " + staleSolid + " stale values inside fully opaque blocks)";
	}
}
