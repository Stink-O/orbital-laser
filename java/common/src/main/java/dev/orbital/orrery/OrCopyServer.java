package dev.orbital.orrery;

import com.mojang.logging.LogUtils;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Collection;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.slf4j.Logger;

/**
 * The saved copy of the land, the server's half (job W2): every viewer of an Orrery that cuts the land is sent the chunks of its disc
 * ({@link OrCopyPlan}) that they do not have for real, as {@link OrCopyNet.Chunk}s, so that their client draws the islands as the game's own
 * land (underside, textures, light) where it has not loaded it: the target is far off, or the render distance is small.
 *
 * <p><b>When.</b> From {@link #ARM_AT} on, once the cuts are in (none of the strike's edits waits, no chunk is on its way to the players) or
 * {@link #ARM_LATEST} at the latest: the cuts are made from 0.55 to 2.5 s into the strike and the islands lift at 3.4 s. Then every chunk of
 * the initial set the viewer lacks (at most {@link #PER_TICK} a tick for each viewer, nearest them first). After that a chunk that changes
 * ({@code Resend.out} calls {@link #changed} as it sends the real chunk to those who see it, once its light has settled) is sent again to the
 * viewers who hold a copy of it, or lack it (a chunk beyond the disc where the swap burns the land comes in this way, as it changes); a
 * viewer who walks is looked at every {@link #REVIEW_EVERY} ticks, and a chunk that comes into their view is dropped from what they are owed
 * (the real one comes) and owed again when it leaves, a viewer who comes in late is owed all of it. {@code -Dorbital.orrery.copy=off}: nothing is sent.
 *
 * <p>{@link #pending} says whether any viewer is still owed a chunk (the land gate waits for it: the swap shows only once the copy holds the
 * new land too). The chunks are built once for every viewer (a cache for the version), a few a tick. Server thread only.
 */
public final class OrCopyServer {
	private static final Logger LOG = LogUtils.getLogger();

	/** {@code -Dorbital.orrery.copy=off}: no copy is sent (the client draws only what it has, as before job W2). */
	public static final boolean ON = !"off".equals(System.getProperty("orbital.orrery.copy"));
	/**
	 * Sent on a dedicated server too (the default since job W3, which ran a dedicated server with two clients, one far off and one near, and one that joined mid strike:
	 * {@code docs/orrery-port/W3-copy-faults.md}); {@code -Dorbital.orrery.copy=off} is the switch there, as everywhere. (Until then {@code =on} was needed.)
	 */
	public static final boolean ON_SERVERS = ON;
	/** The first moment the copy is sent (the strike's clock): the cuts' last edit is at 2.5 s. */
	public static final float ARM_AT = Float.parseFloat(System.getProperty("orbital.orrery.copy.armAt", "2.6"));
	/** The moment it is sent whatever the edits are doing (the islands lift at 3.4 s). */
	public static final float ARM_LATEST = Float.parseFloat(System.getProperty("orbital.orrery.copy.armLatest", "3.4"));
	/** Chunks sent a tick to one viewer, and chunks built a tick (all viewers). */
	public static final int PER_TICK = Integer.getInteger("orbital.orrery.copy.perTick", 8);
	public static final int BUILD_PER_TICK = Integer.getInteger("orbital.orrery.copy.buildPerTick", 10);
	/** How often a viewer's view is looked at, ticks. */
	public static final int REVIEW_EVERY = 10;
	/** A chunk a viewer holds a copy of is sent again, changed, no sooner than this many ticks after (3 s), until the swap's hold begins and after the strike (0). */
	public static final int REGAP_TICKS = Integer.getInteger("orbital.orrery.copy.gap", 60);

	private static volatile OrCopyServer current;

	private final ServerLevel level;
	private final int strike;
	private final double px, pz;
	private final OrCopySched<UUID> sched;
	/** What each viewer was last told on: a new connection starts them again. */
	private final Map<UUID, Object> connections = new HashMap<>();
	/** The viewers whose first look is still to be made (they are owed what they lack at once, not at the next review). */
	private final java.util.Set<UUID> fresh = new java.util.HashSet<>();
	private final Long2ObjectOpenHashMap<OrCopyNet.Chunk> built = new Long2ObjectOpenHashMap<>();
	/** How many times each chunk was asked for and was not loaded on the server, and how many tries it gets (a tick each). */
	private final it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap missTries = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
	private static final int MISS_TRIES = 100;
	/** Chunks too big for a packet: never built again. */
	private final it.unimi.dsi.fastutil.longs.LongOpenHashSet tooBig = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
	private boolean armed;
	/** The strike's clock at the last tick. */
	private float lastT;
	/** A chunk changed since the viewers were last looked at: they are looked at on the next tick, not the next review. */
	private boolean dirty;
	private int ticks;
	private long chunksSent, bytesSent, builds, missing, changes;
	/** What each viewer was sent (job W3, for the log): name, chunks, bytes before compression, the strike's clock of the first and the last. */
	private final Map<UUID, Object[]> perViewer = new java.util.LinkedHashMap<>();
	private int maxOwed;

	private OrCopyServer(ServerLevel level, int strike, double px, double pz) {
		this.level = level;
		this.strike = strike;
		this.px = px;
		this.pz = pz;
		this.sched = new OrCopySched<>(OrCopyPlan.initial(px, pz));
	}

	/** An Orrery that cuts the land begins at the middle of the column (px, pz). Replaces the last. */
	public static OrCopyServer begin(ServerLevel level, int strike, double px, double pz) {
		OrCopyServer s = new OrCopyServer(level, strike, px, pz);
		current = s;
		return s;
	}

	/** A chunk of {@code level} went out changed to the players who see it ({@code Resend.out}). Server thread. */
	public static void changed(ServerLevel level, long key) {
		OrCopyServer s = current;
		if (s != null && s.level == level) {
			s.sched.changed(key, s.px, s.pz);
			s.changes++;
			s.dirty = true;
		}
	}

	/**
	 * One server tick of the strike at clock {@code t}: {@code viewers} the players shown it, {@code editsWait} whether any of its edits or
	 * chunks still waits to go out.
	 */
	public void tick(float t, Collection<ServerPlayer> viewers, boolean editsWait) {
		ticks++;
		lastT = t;
		if (!ON) {
			return;
		}
		if (!armed) {
			if (t < ARM_AT || (editsWait && t < ARM_LATEST)) {
				return;
			}
			armed = true;
			say(String.format(Locale.ROOT, "the copy is armed at %.2f s (%d chunks, %d viewers)", t, OrCopyPlan.initial(px, pz).length, viewers.size()));
		}
		serve(viewers);
	}

	/** One tick of sending to {@code viewers}: looked at when due, what they are owed sent within the budgets. */
	private void serve(Collection<ServerPlayer> viewers) {
		int builtNow = 0;
		// (from just before the swap's hold the changed chunks go out at once: the new land must be in the copy by the swap)
		int gap = lastT >= OrGeo.OR_T_SWAP - OrFrame.HOLD_LEAD - 0.5f ? 0 : REGAP_TICKS;
		for (ServerPlayer p : viewers) {
			UUID id = p.getUUID();
			if (connections.get(id) != p.connection) {
				// (a new connection, or the first: its client holds nothing of ours)
				sched.forget(id);
				connections.put(id, p.connection);
				fresh.add(id);
			}
			if (!dev.orbital.platform.Services.PLATFORM.canSend(p, OrCopyNet.Chunk.TYPE)) {
				continue;
			}
			if (ticks % REVIEW_EVERY == 0 || dirty || fresh.remove(id)) {
				sched.review(id, key -> tracked(p, key), p.getX(), p.getZ(), ticks, gap);
				maxOwed = Math.max(maxOwed, sched.owed(id));
			}
			for (long key : sched.take(id, PER_TICK)) {
				int cx = OrCopyPlan.keyX(key), cz = OrCopyPlan.keyZ(key);
				if (tracked(p, key)) {
					continue; // (they have the real one now)
				}
				OrCopyNet.Chunk c = built.get(key);
				int ver = sched.version(key);
				if (c == null || c.version() != ver) {
					if (builtNow >= BUILD_PER_TICK) {
						sched.retry(id, key);
						continue;
					}
					c = build(cx, cz, ver);
					if (c == null) {
						if (!tooBig.contains(key)) {
							missing++;
							if (missTries.addTo(key, 1) < MISS_TRIES) {
								sched.retry(id, key);
							} else {
								// (not loaded in all this time, a chunk nobody edits and the world has not got in memory: it is left out until it changes)
								sched.sent(id, key, ver);
							}
						}
						continue;
					}
					built.put(key, c);
					builtNow++;
				}
				dev.orbital.platform.Services.PLATFORM.send(p, c);
				sched.sent(id, key, c.version(), ticks);
				chunksSent++;
				bytesSent += c.approxBytes();
				Object[] pv = perViewer.computeIfAbsent(id, k -> new Object[] {p.getName().getString(), 0L, 0L, lastT, lastT});
				pv[1] = (Long) pv[1] + 1;
				pv[2] = (Long) pv[2] + c.approxBytes();
				pv[4] = lastT;
			}
		}
		dirty = false;
		// (viewers who left)
		if (connections.size() > viewers.size() + 4) {
			connections.keySet().removeIf(id -> viewers.stream().noneMatch(p -> p.getUUID().equals(id)));
		}
	}

	private boolean tracked(ServerPlayer p, long key) {
		return level.getChunkSource().chunkMap.isChunkTracked(p, OrCopyPlan.keyX(key), OrCopyPlan.keyZ(key));
	}

	/** The chunk as the world has it now, at {@code ver}; null when the chunk is not loaded. */
	private OrCopyNet.Chunk build(int cx, int cz, int ver) {
		LevelChunk ch = level.getChunkSource().getChunkNow(cx, cz);
		if (ch == null) {
			return null;
		}
		LevelChunkSection[] sections = ch.getSections();
		int total = 0;
		for (LevelChunkSection s : sections) {
			total += s.getSerializedSize();
		}
		FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer(total, total));
		for (LevelChunkSection s : sections) {
			s.write(buf);
		}
		if (total > OrCopyNet.MAX_SECTIONS_BYTES) {
			// (a chunk whose sections would not go in a packet: left out, never sent, so that no client is sent one it cannot read)
			if (tooBig.add(OrCopyPlan.key(cx, cz))) {
				say("chunk " + cx + "," + cz + " is " + total + " bytes: too big for a packet, left out of the copy");
			}
			return null;
		}
		byte[] bytes = new byte[buf.readableBytes()];
		buf.readBytes(bytes);
		builds++;
		return new OrCopyNet.Chunk(strike, cx, cz, OrCopyPlan.flags(cx, cz, px, pz), ver, bytes,
				new ClientboundLightUpdatePacketData(new ChunkPos(cx, cz), level.getLightEngine(), null, null));
	}

	/** Whether any viewer is still owed a chunk (or the copy has not begun to be sent): the land is not all in until it is. */
	public boolean pending() {
		return ON && (!armed || dirty || sched.owedAll() > 0);
	}

	/** Whether the copy of the strike playing now still owes a viewer a chunk (the land gate waits for it). */
	public static boolean owed() {
		OrCopyServer s = current;
		return s != null && s.pending();
	}

	/**
	 * The strike is over. Stopped: nothing more is sent and everything is let go. Ended (it ran its course): the copy goes on for {@link #TAIL_TICKS}
	 * more ticks, to the viewers it served, so that what the server does to the land after the strike (the leftovers swept, the land's last edits) reaches
	 * the copy the clients keep for a while, as it reaches the real chunks.
	 */
	public void stop(boolean natural) {
		if (natural && ON && armed && tailLeft == 0) {
			tailLeft = TAIL_TICKS;
			return;
		}
		finish();
	}

	/** Ticks the copy goes on after a strike that ran its course (20 s: the leftovers' sweep). */
	public static final int TAIL_TICKS = 400;
	private int tailLeft;

	static {
		dev.orbital.platform.Events.SERVER_TICK_START.register(server -> {
			OrCopyServer s = current;
			if (s != null && s.tailLeft > 0) {
				s.tailTick();
			}
		});
	}

	private void tailTick() {
		ticks++;
		var viewers = new java.util.ArrayList<ServerPlayer>();
		for (ServerPlayer p : level.players()) {
			if (connections.get(p.getUUID()) == p.connection) {
				viewers.add(p);
			}
		}
		serve(viewers);
		if (--tailLeft <= 0) {
			finish();
		}
	}

	private void finish() {
		tailLeft = 0;
		if (current == this) {
			current = null;
		}
		if (ON && (armed || builds > 0)) {
			say(String.format(Locale.ROOT, "the copy: %d chunks sent (%.1f MB before compression), %d built, %d changes of the land seen, %d not loaded when asked, most owed to one viewer %d",
					chunksSent, bytesSent / 1048576.0, builds, changes, missing, maxOwed));
			for (Object[] pv : perViewer.values()) {
				say(String.format(Locale.ROOT, "the copy to %s: %d chunks (%.1f MB before compression), from %.1f s to %.1f s", pv[0], pv[1], (Long) pv[2] / 1048576.0, pv[3], pv[4]));
			}
		}
		perViewer.clear();
		built.clear();
		connections.clear();
		fresh.clear();
	}

	private static void say(String s) {
		dev.orbital.Log.detail(LOG, "orrery copy: {}", s);
	}
}
