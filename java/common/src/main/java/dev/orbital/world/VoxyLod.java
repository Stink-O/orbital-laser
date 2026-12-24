package dev.orbital.world;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.slf4j.Logger;

/**
 * Voxy told of every chunk the block edits changed, once its edits have settled (the port's own, as `DhLod` for Distant
 * Horizons).
 *
 * <p>Voxy builds its far land from the chunks the client holds: as one unloads (its `MixinClientChunkCache`) and as a block in
 * one changes. A strike's land past the render distance is in chunks the client never gets, so Voxy kept the land from before
 * the strike there for good (a crater 500 blocks off stood as untouched land until the player flew to it). In a game on this
 * machine (singleplayer, or the host of a LAN game) Voxy's instance is in the same process: each chunk `Resend.out` sends is
 * handed to it once no edit has changed it for QUIET ticks, at most PER_TICK a tick, oldest first, as copies of its sections and
 * their light (Voxy voxelizes them on its own threads later; the server's own sections go on changing). Voxy's world for a level
 * is found by the level's key, dimension and hashed seed (`WorldIdentifier.of`), the same for the server's level as for the
 * client's.
 *
 * <p>Through Voxy's public static calls by reflection only (no Voxy class is linked: nothing of it loads unless it is
 * installed); a call that fails turns this off for the run, logged once. `-Dorbital.voxy.push=off` leaves it out;
 * `orbital.voxy.push.quiet=TICKS` (default 10), `.perTick=N` (32 chunks: each is ~24 section copies). Server thread only.
 * Callers: `edit/Resend.out` (`changed`), `BlockEdits` (`tick`, `clear`).
 */
public final class VoxyLod {
	private VoxyLod() {}

	private static final Logger LOG = LogUtils.getLogger();

	public static final boolean ON = !"off".equals(System.getProperty("orbital.voxy.push"));
	static final int QUIET = Integer.getInteger("orbital.voxy.push.quiet", 10);
	static final int PER_TICK = Integer.getInteger("orbital.voxy.push.perTick", 32);

	private static final boolean VOXY = ON && dev.orbital.platform.Services.PLATFORM.isModLoaded("voxy");
	private static boolean broken;

	private static final Map<ServerLevel, Long2IntLinkedOpenHashMap> WAITING = new IdentityHashMap<>();
	private static int now;
	private static long pushed, sections, refused, firstNanos, lastNanos, spentNanos, worstTickNanos;
	private static boolean statsDue;

	/** Chunk `key` of `level` has gone out changed (server thread). */
	public static void changed(ServerLevel level, long key) {
		if (!VOXY || broken) {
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
				dev.orbital.Log.detail(LOG, "voxy told of {} changed chunks ({} sections) over {} s ({} refused; {} ms on the server thread, the most in a tick {} ms)", pushed, sections,
						String.format("%.1f", (lastNanos - firstNanos) / 1e9), refused, String.format("%.1f", spentNanos / 1e6), String.format("%.2f", worstTickNanos / 1e6));
				pushed = 0;
				sections = 0;
				refused = 0;
				spentNanos = 0;
				worstTickNanos = 0;
			}
			return;
		}
		int budget = PER_TICK;
		long t0 = System.nanoTime();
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
		long dt = System.nanoTime() - t0;
		spentNanos += dt;
		worstTickNanos = Math.max(worstTickNanos, dt);
	}

	private static void push(ServerLevel level, LevelChunk chunk) {
		try {
			int n = Api.push(level, chunk);
			if (n > 0) {
				if (pushed == 0) {
					firstNanos = System.nanoTime();
				}
				pushed++;
				sections += n;
				lastNanos = System.nanoTime();
				statsDue = true;
			} else {
				refused++;
			}
		} catch (Throwable t) {
			broken = true;
			LOG.warn("voxy could not be told of the changed chunks ({}): its far land keeps the land from before the strike until you go there", t.toString());
		}
	}

	/** Forget everything waiting (the server stopping). */
	public static void clear() {
		WAITING.clear();
	}

	/** Voxy's calls, found once by name (VoxyCommon.getInstance, WorldIdentifier.of, VoxelIngestService.rawIngest). */
	private static final class Api {
		private static final MethodHandle INSTANCE, ID_OF, RAW_INGEST;

		static {
			try {
				MethodHandles.Lookup l = MethodHandles.publicLookup();
				ClassLoader cl = VoxyLod.class.getClassLoader();
				Class<?> common = Class.forName("me.cortex.voxy.commonImpl.VoxyCommon", true, cl);
				Class<?> instance = Class.forName("me.cortex.voxy.commonImpl.VoxyInstance", true, cl);
				Class<?> id = Class.forName("me.cortex.voxy.commonImpl.WorldIdentifier", true, cl);
				Class<?> ingest = Class.forName("me.cortex.voxy.common.world.service.VoxelIngestService", true, cl);
				INSTANCE = l.findStatic(common, "getInstance", MethodType.methodType(instance));
				ID_OF = l.findStatic(id, "of", MethodType.methodType(id, Level.class));
				RAW_INGEST = l.findStatic(ingest, "rawIngest", MethodType.methodType(boolean.class, id, LevelChunkSection.class, int.class, int.class,
						int.class, DataLayer.class, DataLayer.class));
			} catch (ReflectiveOperationException e) {
				throw new ExceptionInInitializerError(e);
			}
		}

		/** The sections handed over (0: Voxy has no world up, a dedicated server, or the level is not one of its). */
		static int push(ServerLevel level, LevelChunk chunk) throws Throwable {
			if (INSTANCE.invoke() == null) {
				return 0;
			}
			Object id = ID_OF.invoke((Level) level);
			if (id == null) {
				return 0;
			}
			LevelLightEngine light = level.getLightEngine();
			LevelChunkSection[] secs = chunk.getSections();
			int cx = chunk.getPos().x(), cz = chunk.getPos().z(), minY = chunk.getMinSectionY(), n = 0;
			for (int i = 0; i < secs.length; i++) {
				LevelChunkSection s = secs[i];
				if (s == null) {
					continue;
				}
				SectionPos sp = SectionPos.of(cx, minY + i, cz);
				DataLayer block = light.getLayerListener(LightLayer.BLOCK).getDataLayerData(sp);
				DataLayer sky = light.getLayerListener(LightLayer.SKY).getDataLayerData(sp);
				boolean ok = (boolean) RAW_INGEST.invoke(id, s.copy(), cx, minY + i, cz, block == null ? null : block.copy(), sky == null ? null : sky.copy());
				if (!ok) {
					return n;
				}
				n++;
			}
			return n;
		}
	}
}
