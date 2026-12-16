package dev.orbital.world.edit;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.SectionPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import org.slf4j.Logger;

/**
 * What the game's light thread does when its engine is handed light to spread from a section it keeps no light for (`mixin/LightStorageGuardMixin`),
 * and the repair that follows. Without this the light thread throws (`NullPointerException ... "layer" is null` at
 * `LayerLightSectionStorage.getStoredLevel`), the game stops with "Exception on worker thread" and, headless, no later block edit's light is ever
 * finished (docs/light-crash.md has the cause).
 *
 * <p><b>The skip.</b> The engine reads the stored level of each increase's origin block as it takes the increase off its queue
 * (`LightEngine.propagateIncreases`), and trusts that the origin's section has a light layer; the only places that put an increase in the queue
 * without asking are the two `propagateLightSources`, and only the block layer's does not ask (it enqueues every emitter its chunk holds). The mixin
 * hands back {@link #MISSING} in place of a layer that is not there: a layer of the level 16, which no light has, so the increase's origin reads
 * as brighter than the light it carries, and the engine drops the entry as it drops any it finds stale (`fromLevel == fromTargetLevel` is false and
 * nothing is written). Nothing else reads a stored level of a section it has not asked for first, so a layer that is there is read as before and the
 * hook costs a comparison against null.
 *
 * <p><b>The repair.</b> What was skipped was an emitter (or a sky source) whose section the engine had not been told was not empty. The skip says
 * which chunk it was in; {@link #repair} (the server thread, once a tick, from `BlockEdits.tick`) queues that chunk's light sources again the way a
 * finished edit does (`ColumnFix.propagate`: the engine told each section's emptiness first, then the light sources), after whatever report was
 * waiting. A chunk that keeps being skipped is repaired {@link #MAX_REPAIRS} times and then left, with a warning once. Chunks no longer loaded are
 * not repaired (their light is made when they load).
 *
 * <p>Counted ({@link #skipped}) and logged once a session at INFO with the section; the engine's end-of-run summary says how many. `-Dorbital.lightguard=off`
 * hands the engine no layer, as the game does (a test hook: to see the crash).
 */
public final class LightGuard {
	private LightGuard() {}

	private static final Logger LOG = LogUtils.getLogger();

	/** On unless `-Dorbital.lightguard=off`. */
	public static final boolean ON = !"off".equals(System.getProperty("orbital.lightguard"));

	/** The layer the engine reads where it has none: every block of it at level 16, which makes the increase that read it stale. Never written. */
	public static final DataLayer MISSING = new DataLayer(16);

	/** Times of a layer missing, since the game started. */
	private static final AtomicLong skipped = new AtomicLong();
	private static final AtomicLong repaired = new AtomicLong();
	private static final AtomicLong giveUps = new AtomicLong();
	private static final AtomicLong dropped = new AtomicLong();
	private static final AtomicInteger loggedOnce = new AtomicInteger();

	/** How many times a chunk is queued again after a skip before it is left alone. */
	static final int MAX_REPAIRS = 6;
	/** Skips waiting for the server thread, at most (past it they are counted and not kept). */
	private static final int MAX_WAITING = 2048;

	private record Waiting(ServerLevel level, long chunk) {}

	private static final ConcurrentLinkedQueue<Waiting> WAITING = new ConcurrentLinkedQueue<>();
	private static final AtomicInteger waitingSize = new AtomicInteger();
	/** How often each chunk was queued again, and at which tick last, by level (server thread). */
	private static final Map<ServerLevel, Long2IntOpenHashMap> TRIES = new IdentityHashMap<>();
	private static final Map<ServerLevel, Long2IntOpenHashMap> LAST = new IdentityHashMap<>();
	/** Ticks without a skip after which a chunk's repairs are counted from none again. */
	private static final int FORGET_TICKS = 200;

	/**
	 * The light thread asked for the layer of `sectionNode` and the engine has none: {@link #MISSING} in its place (null with the guard off). Any
	 * thread, in practice the light thread.
	 *
	 * @param source the engine's chunk source (the level's chunk cache), who the chunk is repaired in
	 * @param sky whether it is the sky layer's storage
	 */
	public static DataLayer missing(LightChunkGetter source, long sectionNode, boolean sky) {
		if (!ON) {
			return null;
		}
		long n = skipped.incrementAndGet();
		if (loggedOnce.compareAndSet(0, 1)) {
			LOG.info("light engine: a {} light increase was handed to section ({}, {}, {}), which holds no light; it was skipped and its chunk's light will be queued again (counted; this line once a session)",
				sky ? "sky" : "block", SectionPos.x(sectionNode), SectionPos.y(sectionNode), SectionPos.z(sectionNode));
		}
		if (source != null && source.getLevel() instanceof ServerLevel level) {
			if (waitingSize.get() < MAX_WAITING) {
				waitingSize.incrementAndGet();
				WAITING.add(new Waiting(level, ChunkPos.pack(SectionPos.x(sectionNode), SectionPos.z(sectionNode))));
			} else {
				dropped.incrementAndGet();
			}
		}
		return MISSING;
	}

	/** Increases skipped since the game started. */
	public static long skipped() {
		return skipped.get();
	}

	/**
	 * Server thread, each tick: the chunks a skip was in are queued for their light sources again (the engine told each section's emptiness first),
	 * a chunk at most once a tick and {@link #MAX_REPAIRS} times in all.
	 */
	public static void repair(MinecraftServer server) {
		if (waitingSize.get() == 0) {
			return;
		}
		LongOpenHashSet doneNow = new LongOpenHashSet();
		Waiting w;
		int budget = 256;
		while (budget-- > 0 && (w = WAITING.poll()) != null) {
			waitingSize.decrementAndGet();
			if (w.level().getServer() != server) {
				continue;
			}
			int cx = ChunkPos.getX(w.chunk()), cz = ChunkPos.getZ(w.chunk());
			LevelChunk chunk = w.level().getChunkSource().getChunkNow(cx, cz);
			if (chunk == null) {
				continue;
			}
			if (!doneNow.add(w.chunk() * 31 + System.identityHashCode(w.level()))) {
				continue;
			}
			Long2IntOpenHashMap tried = TRIES.computeIfAbsent(w.level(), l -> new Long2IntOpenHashMap());
			Long2IntOpenHashMap last = LAST.computeIfAbsent(w.level(), l -> new Long2IntOpenHashMap());
			int now = server.getTickCount();
			if (last.containsKey(w.chunk()) && now - last.get(w.chunk()) > FORGET_TICKS) {
				tried.remove(w.chunk());
			}
			last.put(w.chunk(), now);
			int tries = tried.addTo(w.chunk(), 1);
			if (tries >= MAX_REPAIRS) {
				if (tries == MAX_REPAIRS) {
					giveUps.incrementAndGet();
					LOG.warn("light engine: chunk {}, {} was skipped again after {} repairs; its light sources are left as they are", cx, cz, MAX_REPAIRS);
				}
				continue;
			}
			repaired.incrementAndGet();
			ColumnFix.propagate(w.level(), w.level().getChunkSource().getLightEngine(), chunk);
		}
		if (TRIES.values().stream().mapToInt(Long2IntOpenHashMap::size).sum() > 4096) {
			TRIES.clear();
			LAST.clear();
		}
	}

	/** The server stopped, or another game began: nothing of the last one's is kept. */
	public static void clear() {
		WAITING.clear();
		waitingSize.set(0);
		TRIES.clear();
		LAST.clear();
	}

	/** One line for the engine's summary. */
	public static String stats() {
		long s = skipped.get();
		return s == 0 ? "light guard: nothing skipped" : "light guard: " + s + " light increases skipped in sections with no light, " + repaired.get() + " chunk repairs"
			+ (giveUps.get() > 0 ? ", " + giveUps.get() + " chunks left after " + MAX_REPAIRS + " repairs" : "") + (dropped.get() > 0 ? ", " + dropped.get() + " not kept for repair" : "");
	}
}
