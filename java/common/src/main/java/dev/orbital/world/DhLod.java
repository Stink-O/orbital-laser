package dev.orbital.world;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.slf4j.Logger;

/**
 * Distant Horizons told of every chunk the block edits changed, once its edits have settled (the port's own; Horizon's far terrain
 * reads the world as it is).
 *
 * <p>Distant Horizons rebuilds a chunk's far land when the server saves the chunk (its `MixinChunkMap` on `ChunkMap.save`, or the
 * client's copy as the chunk comes, for chunks in the render distance). The game saves a changed chunk at most once every 10 s
 * (`ChunkMap.saveChunksEagerly`, 20 a tick), and a save that comes while the chunk still waits in Distant Horizons' queue is
 * dropped, so a strike's carved land past the render distance came into its far land from a few to tens of seconds after the
 * edits, and a chunk whose last save came while its update was queued kept the land of the update before. So each chunk the
 * edits send (`Resend.out`, after its light) is handed to Distant Horizons through its public API
 * (`IDhApiTerrainDataRepo.overwriteChunkDataAsync`, the same queue its saves go into) once no edit has changed it for QUIET
 * ticks, at most PER_TICK a tick, oldest first. Its queue keeps one update a chunk and reads the chunk when it gets to it.
 *
 * <p>`-Dorbital.dh.push=off` leaves it to the saves, as before; `orbital.dh.push.quiet=TICKS` (default 10), `.perTick=N` (256).
 * Server thread only; does nothing without Distant Horizons. Nothing of Distant Horizons is loaded unless it is installed
 * (`Api`). Callers: `edit/Resend.out` (`changed`), `BlockEdits` (`tick`, `clear`).
 */
public final class DhLod {
	private DhLod() {}

	private static final Logger LOG = LogUtils.getLogger();

	public static final boolean ON = !"off".equals(System.getProperty("orbital.dh.push"));
	static final int QUIET = Integer.getInteger("orbital.dh.push.quiet", 10);
	static final int PER_TICK = Integer.getInteger("orbital.dh.push.perTick", 256);

	private static final boolean DH = ON && dev.orbital.platform.Services.PLATFORM.isModLoaded("distanthorizons");
	/** A call that failed: not tried again this run (logged once). */
	private static boolean broken;

	/** Per level: chunk -> the tick it last changed, oldest first. */
	private static final Map<ServerLevel, Long2IntLinkedOpenHashMap> WAITING = new IdentityHashMap<>();
	private static int now;
	private static long pushed, refused, firstNanos, lastNanos;
	private static boolean statsDue;

	/** Chunk `key` of `level` has gone out changed (server thread). */
	public static void changed(ServerLevel level, long key) {
		if (!DH || broken) {
			return;
		}
		WAITING.computeIfAbsent(level, l -> new Long2IntLinkedOpenHashMap()).putAndMoveToLast(key, now);
	}

	/** Every tick, after the sends: the settled chunks handed over. */
	public static void tick() {
		now++;
		if (WAITING.isEmpty()) {
			if (statsDue) {
				statsDue = false;
				dev.orbital.Log.detail(LOG, "distant horizons told of {} changed chunks over {} s ({} refused)", pushed, String.format("%.1f", (lastNanos - firstNanos) / 1e9), refused);
				pushed = 0;
				refused = 0;
			}
			return;
		}
		int budget = PER_TICK;
		for (Map.Entry<ServerLevel, Long2IntLinkedOpenHashMap> e : new ArrayList<>(WAITING.entrySet())) {
			ServerLevel level = e.getKey();
			Long2IntLinkedOpenHashMap m = e.getValue();
			while (budget > 0 && !m.isEmpty() && now - m.get(m.firstLongKey()) >= QUIET) {
				long key = m.firstLongKey();
				m.removeFirstInt();
				LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key));
				if (chunk == null) {
					continue;
				}
				budget--;
				push(level, chunk);
				if (broken) {
					WAITING.clear();
					return;
				}
			}
			if (m.isEmpty()) {
				WAITING.remove(level);
			}
		}
	}

	private static void push(ServerLevel level, LevelChunk chunk) {
		try {
			if (Api.push(level, chunk)) {
				if (pushed == 0) {
					firstNanos = System.nanoTime();
				}
				pushed++;
				lastNanos = System.nanoTime();
				statsDue = true;
			} else {
				refused++;
			}
		} catch (Throwable t) {
			broken = true;
			LOG.warn("distant horizons could not be told of the changed chunks ({}): its far land takes them as the game saves them", t.toString());
		}
	}

	/** Forget everything waiting (the server stopping). */
	public static void clear() {
		WAITING.clear();
	}

	/** Every call into Distant Horizons (loaded only when it is installed). */
	private static final class Api {
		private static ServerLevel lastLevel;
		private static com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper lastWrapper;

		static boolean push(ServerLevel level, LevelChunk chunk) {
			var api = com.seibel.distanthorizons.api.DhApi.Delayed.terrainRepo;
			var proxy = com.seibel.distanthorizons.api.DhApi.Delayed.worldProxy;
			if (api == null || proxy == null || !proxy.worldLoaded()) {
				return false;
			}
			if (lastLevel != level || lastWrapper == null) {
				lastWrapper = null;
				for (var w : proxy.getAllLoadedLevelWrappers()) {
					if (w.getWrappedMcObject() == level) {
						lastWrapper = w;
						break;
					}
				}
				lastLevel = level;
			}
			if (lastWrapper == null) {
				return false;
			}
			var r = api.overwriteChunkDataAsync(lastWrapper, new Object[] {chunk, level});
			if (!r.success) {
				// (the level unloaded or another world: looked up again next time)
				lastWrapper = null;
			}
			return r.success;
		}
	}
}
