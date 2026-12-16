package dev.orbital.world;

import com.mojang.logging.LogUtils;
import dev.orbital.Blocks;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;

/**
 * [land first] The runs of a block edit that asked to be kept ({@code Blocks.keepLate}) whose chunks were not loaded when they came due
 * (the engine leaves a chunk not loaded out for good: {@code ActiveEdit}), kept here for that chunk and made as an edit of their own, as
 * the owner's edits go, the tick the chunk is loaded; dropped once the owner's clock is past the edit's {@code lateUntil} (the Orrery's
 * cuts: the swap writes the land again from 35 s), when the owner has ended or been stopped ({@code drop}), or the server has changed.
 *
 * <p>The Orrery's cuts into the land under its islands are their undersides and walls: a chunk generated a second after the cut came due
 * had none, and the island flew with its grass skin alone (the owner's strikes, 2026-12-11). {@code FireHold} now waits for the land to be
 * loaded before the strike starts; this is for what still comes late (a wait that ran out, a strike started without one: the API, the
 * tests). The Nuke's land that "goes in late as it comes" is the model (Horizon's design); here it is any edit that asks. Every other
 * laser's edits are as they were: nothing here is touched for an edit without {@code keepLate}.
 *
 * <p>The port's own. Callers: {@code BlockEdits} (`keep` as an edit is made, `tick` first thing each tick, `cancel` through `drop`).
 */
public final class LateEdits {
	private LateEdits() {}

	private static final Logger LOG = LogUtils.getLogger();
	/** `-Dorbital.edit.late=off`: a run whose chunk is not loaded is left out for good, as before 2026-12-11 (to compare). */
	static final boolean ON = !"off".equals(System.getProperty("orbital.edit.late"));
	/** A kept run is dropped after this many edit ticks if its owner has no clock to say (a minute). */
	private static final long LAST_TICKS = 1200;

	/** One edit's kept runs: its palette and filters (the runs index into them), by chunk. */
	private static final class Group {
		final ServerLevel level;
		final Object owner;
		final Blocks proto;
		final Long2ObjectOpenHashMap<ArrayList<Blocks.Run>> byChunk = new Long2ObjectOpenHashMap<>();
		final long madeTick;
		int kept, made;
		float lastLate;

		Group(ServerLevel level, Object owner, Blocks proto, long madeTick) {
			this.level = level;
			this.owner = owner;
			this.proto = proto;
			this.madeTick = madeTick;
		}
	}

	private static final ArrayList<Group> GROUPS = new ArrayList<>();
	/** For the log: the runs kept, and those that went in late, and those dropped, over the server's life. */
	private static long keptRuns, madeRuns, droppedRuns;

	/** `edit`'s runs (in order) whose chunks were not loaded, kept for them; `blocks` is the edit they came from. */
	static void keep(ServerLevel level, Object owner, Blocks blocks, List<Blocks.Run> runs, long tick) {
		if (runs.isEmpty() || !ON) {
			return;
		}
		Group g = new Group(level, owner, blocks, tick);
		for (Blocks.Run r : runs) {
			g.byChunk.computeIfAbsent(ChunkPos.pack(r.x() >> 4, r.z() >> 4), k -> new ArrayList<>()).add(r);
		}
		g.kept = runs.size();
		keptRuns += runs.size();
		GROUPS.add(g);
	}

	/** Each tick, before the edits are made: what is kept for a chunk now loaded is queued as an edit of its owner's; what is past its time dropped. */
	static void tick(MinecraftServer server, long editTick) {
		if (GROUPS.isEmpty()) {
			return;
		}
		for (Iterator<Group> it = GROUPS.iterator(); it.hasNext();) {
			Group g = it.next();
			if (g.level.getServer() != server || over(g, editTick)) {
				droppedRuns += left(g);
				log(g, "dropped " + left(g) + " runs for chunks never loaded in time");
				it.remove();
				continue;
			}
			Blocks b = null;
			for (Iterator<Long2ObjectOpenHashMap.Entry<ArrayList<Blocks.Run>>> c = g.byChunk.long2ObjectEntrySet().fastIterator(); c.hasNext();) {
				Long2ObjectOpenHashMap.Entry<ArrayList<Blocks.Run>> e = c.next();
				long k = e.getLongKey();
				if (g.level.getChunkSource().getChunkNow(ChunkPos.getX(k), ChunkPos.getZ(k)) == null) {
					continue;
				}
				if (b == null) {
					// (the edit's own flags and its whole palette and filters, so a run's indices stand as they are; kept once only)
					b = g.proto.like();
					b.keepLate = false;
					b.made = null;
					b.palette.addAll(g.proto.palette);
					b.filters.addAll(g.proto.filters);
				}
				b.runs.addAll(e.getValue());
				g.made += e.getValue().size();
				madeRuns += e.getValue().size();
				c.remove();
			}
			if (b != null) {
				g.lastLate = Math.max(g.lastLate, (editTick - g.madeTick) * 0.05f);
				BlockEdits.submit(g.level, b, g.owner);
			}
			if (g.byChunk.isEmpty()) {
				log(g, "all in");
				it.remove();
			}
		}
	}

	private static boolean over(Group g, long editTick) {
		if (g.owner instanceof dev.orbital.Strike s) {
			return s.clock() >= g.proto.lateUntil;
		}
		return editTick - g.madeTick > LAST_TICKS;
	}

	private static int left(Group g) {
		int n = 0;
		for (ArrayList<Blocks.Run> l : g.byChunk.values()) {
			n += l.size();
		}
		return n;
	}

	private static void log(Group g, String how) {
		dev.orbital.Log.detail(LOG, "orbital: late edits: {} runs of an edit were kept for chunks not loaded when it came due, {} went in as they loaded (the last {} s after), {}",
				g.kept, g.made, String.format(java.util.Locale.ROOT, "%.2f", g.lastLate), how);
	}

	/** The owner's kept runs are dropped (it ended or was stopped). */
	static void drop(Object owner) {
		for (Iterator<Group> it = GROUPS.iterator(); it.hasNext();) {
			Group g = it.next();
			if (g.owner == owner || (owner != null && owner.equals(g.owner))) {
				droppedRuns += left(g);
				it.remove();
			}
		}
	}

	/** The server changed: nothing kept for the last one. */
	static void clear() {
		GROUPS.clear();
	}

	/** TEST HOOK: the runs kept and waiting, over every owner. */
	public static int waiting() {
		int n = 0;
		for (Group g : GROUPS) {
			n += left(g);
		}
		return n;
	}

	/** TEST HOOK: runs kept, runs made late, runs dropped, over the server's life. */
	public static long[] counts() {
		return new long[] {keptRuns, madeRuns, droppedRuns};
	}
}
