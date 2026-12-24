package dev.orbital.world.edit;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.slf4j.Logger;

/**
 * Sends a changed chunk whole, after its light, to the players who see it.
 *
 * A chunk goes through three steps. It is asked for (`request`, from the edit's `finish`) and counts as in flight. When its
 * light is right it is lit (`lit`): the vanilla engine tells us through `waitForPendingTasks`, queued behind the edit's
 * `checkBlock`s, which finishes after the batch holding them has been worked out; Moonrise's engine (which throws on that
 * call) relights whole chunks through `starlight$serverRelightChunks` and tells us as each is done (see
 * `StarlightRelight`); an engine that does neither gets its chunks sent after a fixed wait. A lit chunk is then sent from
 * `tick`, at most a few a tick, in clusters of neighbours that go out together (the client dirties the sections round each
 * chunk it receives, and a ring sent a tick behind the last would remesh the seam twice), the chunks near a player apart and
 * last (the client remeshes sections within about two chunks synchronously). A chunk changed again before its send goes out
 * is sent once, by the later ask. The chunks in flight are counted so the edit can hold back (`canAdmit`).
 *
 * The light engine also sends the players a `ClientboundLightUpdatePacket` for every section whose light it changed, which the
 * client remeshes 27 sections for; the whole chunk carries that light, so the changed-light marks of a chunk we send are
 * cleared before the game's next broadcast (`dropLightPackets`).
 *
 * Callers: `ActiveEdit` (`request` as a chunk is finished, `canAdmit`), `BlockEdits` (`tick`, `inFlight`, `stats`, `clear`).
 */
public final class Resend {
	private Resend() {}

	private static final Logger LOG = LogUtils.getLogger();

	private static final class State {
		/** Chunk -> the sequence number of its last ask: in flight until it is sent. */
		final Long2IntOpenHashMap latest = new Long2IntOpenHashMap();
		/** Asked for, not yet handed to a Moonrise relight. */
		final LongLinkedOpenHashSet toRelight = new LongLinkedOpenHashSet();
		/** Lit, waiting to go out (in the order they were lit). */
		final LongLinkedOpenHashSet ready = new LongLinkedOpenHashSet();
		final Long2IntOpenHashMap readyTick = new Long2IntOpenHashMap();
		/** Engines that cannot be waited on: chunk -> tick it goes out, and the ask's sequence number. */
		final Long2IntOpenHashMap fallbackDue = new Long2IntOpenHashMap();
		final Long2IntOpenHashMap fallbackSeq = new Long2IntOpenHashMap();

		boolean idle() {
			return latest.isEmpty();
		}
	}

	private static final Map<ServerLevel, State> STATES = new IdentityHashMap<>();
	private static int counter;
	private static int now;
	private static int inFlight;
	/** Moonrise's relight call failed once: not tried again. */
	private static boolean relightBroken;
	private static boolean waitBroken;

	// ---- numbers for the tests and the log ----
	private static long holderSeen, holderTicking, sent, lightMarksDropped, lightMarksSeen, packetNanos, maxPacketNanos, requests, superseded;
	private static int maxInFlight, maxSends, ticksWithSends, clusters;

	/** Server thread only. */
	public static void request(ServerLevel level, int cx, int cz) {
		long key = ChunkPos.pack(cx, cz);
		int seq = ++counter;
		State st = STATES.computeIfAbsent(level, l -> new State());
		requests++;
		if (st.latest.put(key, seq) != 0) {
			superseded++;
		} else {
			inFlight++;
			maxInFlight = Math.max(maxInFlight, inFlight);
		}
		st.ready.remove(key);
		st.fallbackDue.remove(key);
		ThreadedLevelLightEngine engine = level.getChunkSource().getLightEngine();
		if (!relightBroken && StarlightRelight.of(engine) != null) {
			st.toRelight.add(key);
			return;
		}
		if (!waitBroken) {
			try {
				MinecraftServer server = level.getServer();
				engine.waitForPendingTasks(cx, cz).thenRun(() -> server.execute(() -> lit(level, key, seq)));
				return;
			} catch (RuntimeException e) {
				waitBroken = true;
				LOG.warn("the light engine cannot be waited on ({}): chunks go out {} ticks after their edit", e.getClass().getSimpleName(), Tuning.FALLBACK_TICKS);
			}
		}
		st.fallbackDue.put(key, now + Tuning.FALLBACK_TICKS);
		st.fallbackSeq.put(key, seq);
	}

	static {
		// (before the game's own tick broadcasts what changed: the light packets of a chunk in flight go out with the chunk, whole)
		dev.orbital.platform.Events.SERVER_TICK_START.register(server -> beforeTick());
	}

	private static void beforeTick() {
		for (Map.Entry<ServerLevel, State> e : STATES.entrySet()) {
			for (long key : e.getValue().latest.keySet()) {
				dropLightMarks(e.getKey(), key);
			}
		}
	}

	/** Chunks in flight, over every level. */
	public static int inFlight() {
		return inFlight;
	}

	/** Whether chunk `key` of `level` is in flight already (asked for, not yet sent): a new ask for it does not add to the count. */
	static boolean inFlight(ServerLevel level, long key) {
		State st = STATES.get(level);
		return st != null && st.latest.containsKey(key);
	}

	/** Whether another chunk may be let into the light engine (the edit holds its finishing work back while this is false). */
	public static boolean canAdmit() {
		return inFlight < inFlightCap();
	}

	/** The most chunks in flight now: `Tuning.maxInFlight`, more while the edits are hidden with a wide budget (the Orrery's hold). */
	static int inFlightCap() {
		return dev.orbital.world.BlockEdits.hiddenWide() ? Tuning.hiddenInFlight : Tuning.maxInFlight;
	}

	/** The chunk's light is right (server thread): it goes out from `tick`. */
	private static void lit(ServerLevel level, long key, int seq) {
		State st = STATES.get(level);
		if (st == null || st.latest.get(key) != seq) {
			return;
		}
		dropLightMarks(level, key);
		st.ready.add(key);
		st.readyTick.put(key, now);
	}

	/** Every tick, after the edits: relights, waits that ran out, and the sends. */
	public static void tick(MinecraftServer server, boolean slow) {
		now++;
		if (STATES.isEmpty()) {
			return;
		}
		for (Map.Entry<ServerLevel, State> e : new ArrayList<>(STATES.entrySet())) {
			ServerLevel level = e.getKey();
			State st = e.getValue();
			if (!st.toRelight.isEmpty()) {
				relight(server, level, st);
			}
			if (!st.fallbackDue.isEmpty()) {
				LongArrayList due = new LongArrayList();
				for (Long2IntOpenHashMap.Entry f : st.fallbackDue.long2IntEntrySet()) {
					if (f.getIntValue() <= now) {
						due.add(f.getLongKey());
					}
				}
				for (int i = 0; i < due.size(); i++) {
					long key = due.getLong(i);
					st.fallbackDue.remove(key);
					lit(level, key, st.fallbackSeq.get(key));
				}
			}
			if (!st.ready.isEmpty()) {
				send(level, st, slow ? Tuning.sendsPerTickSlow : dev.orbital.world.BlockEdits.hiddenWide() ? Tuning.hiddenSends : Tuning.sendsPerTick);
			}
			if (st.idle()) {
				STATES.remove(level);
			}
		}
	}

	/** Hand the asked-for chunks to Moonrise's relight, a batch at a time. */
	private static void relight(MinecraftServer server, ServerLevel level, State st) {
		ThreadedLevelLightEngine engine = level.getChunkSource().getLightEngine();
		StarlightRelight sl = StarlightRelight.of(engine);
		if (sl == null || relightBroken) {
			// (a call that failed: what waits goes out after a wait, like an engine that cannot be waited on)
			for (long key : st.toRelight) {
				st.fallbackDue.put(key, now + Tuning.FALLBACK_TICKS);
				st.fallbackSeq.put(key, st.latest.get(key));
			}
			st.toRelight.clear();
			return;
		}
		int room = Math.max(8, inFlightCap() / 2);
		Set<ChunkPos> batch = new HashSet<>();
		Long2IntOpenHashMap snap = new Long2IntOpenHashMap();
		LongArrayList keys = new LongArrayList();
		for (long key : st.toRelight) {
			if (batch.size() >= room) {
				break;
			}
			batch.add(ChunkPos.unpack(key));
			snap.put(key, st.latest.get(key));
			keys.add(key);
		}
		Consumer<ChunkPos> each = pos -> {
			long key = pos.pack();
			server.execute(() -> lit(level, key, snap.get(key)));
		};
		if (sl.relight(engine, batch, each, n -> {})) {
			for (int i = 0; i < keys.size(); i++) {
				st.toRelight.remove(keys.getLong(i));
			}
		} else {
			relightBroken = true;
			LOG.warn("Moonrise's relight could not be called: chunks go out {} ticks after their edit", Tuning.FALLBACK_TICKS);
		}
	}

	private static boolean near(List<int[]> players, int cx, int cz) {
		for (int[] p : players) {
			if (Math.abs(p[0] - cx) <= Tuning.nearChunks && Math.abs(p[1] - cz) <= Tuning.nearChunks) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Send up to `budget` of the lit chunks: clusters of chunks away from every player first (each cluster whole, round the
	 * oldest lit chunk left); the chunks near a player only when nothing else is waiting, or after they have waited
	 * `nearWait` ticks, and then alone.
	 */
	private static void send(ServerLevel level, State st, int budget) {
		List<int[]> players = new ArrayList<>();
		for (ServerPlayer p : level.players()) {
			players.add(new int[] {p.chunkPosition().x(), p.chunkPosition().z()});
		}
		LongArrayList far = new LongArrayList();
		LongArrayList nearList = new LongArrayList();
		boolean nearOverdue = false;
		// (while the edits are hidden with a wide budget, a chunk goes out only once it has been lit `hiddenSettle` ticks without being asked for
		// again: the swap lays its land in a dozen edits that each touch most of the disc's chunks, and a chunk sent between two of them is
		// built, lit and meshed by the client for nothing, behind the old land it is shown over)
		int settle = dev.orbital.world.BlockEdits.hiddenWide() ? Tuning.hiddenSettle : 0;
		for (long key : st.ready) {
			if (settle > 0 && now - st.readyTick.get(key) < settle) {
				continue;
			}
			if (near(players, ChunkPos.getX(key), ChunkPos.getZ(key))) {
				nearList.add(key);
				nearOverdue |= now - st.readyTick.get(key) > Tuning.nearWait;
			} else {
				far.add(key);
			}
		}
		int sentNow = 0;
		if (far.isEmpty() || nearOverdue) {
			// (the near ones, alone)
			for (int i = 0; i < nearList.size() && sentNow < Math.max(1, budget / 4); i++) {
				sentNow += out(level, st, nearList.getLong(i));
			}
		} else {
			boolean[] gone = new boolean[far.size()];
			for (int s = 0; s < far.size() && sentNow < budget; s++) {
				if (gone[s]) {
					continue;
				}
				int sx = ChunkPos.getX(far.getLong(s)), sz = ChunkPos.getZ(far.getLong(s));
				clusters++;
				for (int i = s; i < far.size() && sentNow < budget; i++) {
					long key = far.getLong(i);
					if (!gone[i] && Math.abs(ChunkPos.getX(key) - sx) <= Tuning.cluster && Math.abs(ChunkPos.getZ(key) - sz) <= Tuning.cluster) {
						gone[i] = true;
						sentNow += out(level, st, key);
					}
				}
			}
		}
		if (sentNow > 0) {
			ticksWithSends++;
			maxSends = Math.max(maxSends, sentNow);
		}
	}

	/** Build and send one chunk's packet; the chunk leaves the flight. Returns 1 (a packet was built) or 0. */
	private static int out(ServerLevel level, State st, long key) {
		st.ready.remove(key);
		st.readyTick.remove(key);
		st.latest.remove(key);
		inFlight--;
		int cx = ChunkPos.getX(key), cz = ChunkPos.getZ(key);
		LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
		if (chunk == null) {
			return 0;
		}
		// (its far land too, whoever sees it: DhLod)
		dev.orbital.world.DhLod.changed(level, key);
		dev.orbital.world.VoxyLod.changed(level, key);
		// (and the Orrery's saved copy of the land, for the viewers who lack it: OrCopyServer)
		dev.orbital.orrery.OrCopyServer.changed(level, key);
		var players = level.getChunkSource().chunkMap.getPlayers(chunk.getPos(), false);
		if (players.isEmpty() && !Tuning.buildAll) {
			return 0;
		}
		// (built once for every player: the chunk's data and the light as the engine has them now)
		long t0 = System.nanoTime();
		var packet = new ClientboundLevelChunkWithLightPacket(chunk, level.getLightEngine(), null, null);
		for (ServerPlayer p : players) {
			p.connection.send(packet);
		}
		long dt = System.nanoTime() - t0;
		packetNanos += dt;
		maxPacketNanos = Math.max(maxPacketNanos, dt);
		sent++;
		return 1;
	}

	// ---- the light engine's own light packets ----

	private static boolean accessTried;
	private static Method visibleHolder;
	private static Field skyMarks, blockMarks;

	private static void access() {
		accessTried = true;
		try {
			visibleHolder = ChunkMap.class.getDeclaredMethod("getVisibleChunkIfPresent", long.class);
			visibleHolder.setAccessible(true);
			skyMarks = ChunkHolder.class.getDeclaredField("skyChangedLightSectionFilter");
			skyMarks.setAccessible(true);
			blockMarks = ChunkHolder.class.getDeclaredField("blockChangedLightSectionFilter");
			blockMarks.setAccessible(true);
		} catch (ReflectiveOperationException | RuntimeException e) {
			visibleHolder = null;
			LOG.warn("a chunk's changed-light marks cannot be reached ({}): its light-update packets go out as well as the chunk", e.toString());
		}
	}

	/** Forget the sections of `key` the light engine marked changed (it would send each as its own light packet), counting them. */
	private static void dropLightMarks(ServerLevel level, long key) {
		if (!accessTried) {
			access();
		}
		if (visibleHolder == null) {
			return;
		}
		try {
			Object holder = visibleHolder.invoke(level.getChunkSource().chunkMap, key);
			if (holder == null) {
				return;
			}
			holderSeen++;
			if (((ChunkHolder) holder).getTickingChunk() != null) {
				holderTicking++;
			}
			BitSet sky = (BitSet) skyMarks.get(holder);
			BitSet block = (BitSet) blockMarks.get(holder);
			int n = sky.cardinality() + block.cardinality();
			lightMarksSeen += n;
			if (n > 0 && Tuning.dropLightPackets) {
				sky.clear();
				block.clear();
				lightMarksDropped += n;
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			visibleHolder = null;
			LOG.warn("a chunk's changed-light marks could not be read ({}): its light-update packets go out as well as the chunk", e.toString());
		}
	}

	/** One line of numbers about the sends so far, for the log and the tests. */
	public static String stats() {
		return "chunks asked " + requests + " (" + superseded + " asked again before they went), packets sent " + sent + " in " + ticksWithSends + " ticks (most in a tick "
			+ maxSends + ", " + clusters + " clusters), most in flight " + maxInFlight + ", light-update marks " + lightMarksSeen + " (" + lightMarksDropped
			+ " dropped as the chunk went whole; " + holderTicking + " of " + holderSeen + " chunks ticking), packets built in " + String.format("%.1f", packetNanos / 1e6) + " ms (worst " + String.format("%.2f", maxPacketNanos / 1e6) + " ms)";
	}

	/** Forget everything waiting (the server has stopped). */
	public static void clear() {
		STATES.clear();
		inFlight = 0;
	}
}
