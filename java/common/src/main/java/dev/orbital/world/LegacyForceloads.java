package dev.orbital.world;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.TicketStorage;

/**
 * [forceload] The chunks an earlier build's strike left force-loaded in a world, let go as the world loads.
 *
 * Until 2026-12-04 a strike held much of its land with vanilla's forced chunks (`forceload add`, as `ServerLevel.setChunkForced`
 * makes them: the Downfall, the Mothership, the Supercell, the Earthquake, the Six Stars, the Colossi, the near three's far targets;
 * before 2026-11-23 every laser), which the world saves with itself. A game closed while a strike was on (the strike lets them go
 * only as it ends) came back with all of them force-loaded for good: a tester's world, closed mid-Downfall, loaded 1,717 of them
 * every time it was opened ("Loading 1717 persistent chunks...") and ran slowly ever after. Today's strikes hold theirs with tickets
 * the world never saves (StrikeLand.FORCED_TICKET), so nothing new is left; this cleans what the old builds left.
 *
 * The world keeps nothing to say who force-loaded a chunk: a player's `/forceload`, another mod's and an old strike's are the same
 * saved ticket (`minecraft:forced`, level 31). So ours are told by their shape, which nobody makes by hand. A strike's force-loads
 * cover its land as rows of chunks (`pk_load_rows` and the like): a disc, or the Downfall's band and discs, hundreds to thousands of
 * chunks joined up, their rows of many different lengths. A player's are rectangles (one `/forceload add` is a rectangle of at most
 * 256 chunks), a few of them at most. So a group of force-loaded chunks joined edge or corner to each other is taken to be a strike's
 * only when it is at least {@link #MIN_CHUNKS} chunks AND its rows (or its columns) come in at least {@link #MIN_SPANS} different
 * shapes, which a union of fewer than about four rectangles cannot have. Everything else force-loaded stays as it is. What this can
 * not tell from a player's is left too: an old Mothership's (one rectangle) or a near laser's far target (one square tile), and
 * the Downfall's few small spots where its pieces land (one to four chunks each, apart from the rest). Each one let go is logged.
 *
 * It runs as each level loads, before the server puts the saved tickets back in force, so the world does not load them first; a
 * level whose tickets are already in force (one loaded later) is cleaned the same way. `-Dorbital.legacyForceloads=keep` leaves
 * every one as it is.
 *
 * The port's own. Caller: `OrbitalMod` (Events.LEVEL_LOAD); `LegacyForceloadsTest`, the server game test `ForceloadTests`.
 */
public final class LegacyForceloads {
	private LegacyForceloads() {}

	/** The fewest chunks a group must have to be taken for a strike's (a disc of ~90 blocks round). */
	static final int MIN_CHUNKS = 100;
	/** The fewest different row (or column) shapes it must have: a disc of ~6 chunks round has 6 or more. */
	static final int MIN_SPANS = 6;
	private static final boolean KEEP = "keep".equals(System.getProperty("orbital.legacyForceloads"));

	/** What each level let go and kept as it loaded, by dimension (TEST HOOK, src/gametest): {let go, kept}. */
	public static final java.util.Map<String, int[]> RESULTS = new java.util.concurrent.ConcurrentHashMap<>();

	/** A level has loaded (Events.LEVEL_LOAD): the old strikes' force-loads in its saved tickets let go. */
	public static void levelLoaded(ServerLevel level) {
		if (KEEP) {
			return;
		}
		try {
			clean(level);
		} catch (RuntimeException | LinkageError ex) {
			dev.orbital.OrbitalMod.LOGGER.warn("orbital: could not look for force-loads left by an earlier build in {}", level.dimension().identifier(), ex);
		}
	}

	/** The old strikes' force-loads in `level` let go; returns how many chunks. */
	public static int clean(ServerLevel level) {
		TicketStorage ts = level.getDataStorage().get(TicketStorage.TYPE);
		String dim = level.dimension().identifier().toString();
		if (ts == null) {
			RESULTS.put(dim, new int[2]);
			return 0;
		}
		LongOpenHashSet forced = new LongOpenHashSet();
		Long2ObjectOpenHashMap<List<Ticket>> saved = ts instanceof dev.orbital.mixin.TicketStorageAccess a ? a.orbital$deactivated() : null;
		if (saved != null) {
			for (var e : saved.long2ObjectEntrySet()) {
				for (Ticket t : e.getValue()) {
					if (t.getType() == TicketType.FORCED) {
						forced.add(e.getLongKey());
						break;
					}
				}
			}
		}
		forced.addAll(ts.getForceLoadedChunks());
		if (forced.isEmpty()) {
			RESULTS.put(dim, new int[2]);
			return 0;
		}
		List<LongOpenHashSet> groups = strikeGroups(forced);
		LongOpenHashSet ours = new LongOpenHashSet();
		for (LongOpenHashSet g : groups) {
			ours.addAll(g);
		}
		RESULTS.put(dim, new int[] {ours.size(), forced.size() - ours.size()});
		if (ours.isEmpty()) {
			return 0;
		}
		if (saved != null) {
			for (long k : ours) {
				List<Ticket> l = saved.get(k);
				if (l != null) {
					l.removeIf(t -> t.getType() == TicketType.FORCED);
					if (l.isEmpty()) {
						saved.remove(k);
					}
				}
			}
		}
		ts.removeTicketIf((t, pos) -> t.getType() == TicketType.FORCED && ours.contains(pos), null);
		ts.setDirty();
		StringBuilder where = new StringBuilder();
		for (LongOpenHashSet g : groups) {
			long sx = 0, sz = 0;
			for (long k : g) {
				sx += x(k);
				sz += z(k);
			}
			where.append(where.isEmpty() ? "" : ", ").append(g.size()).append(" round ").append(sx * 16 / g.size() + 8).append(" ").append(sz * 16 / g.size() + 8);
		}
		dev.orbital.OrbitalMod.LOGGER.info("orbital: let go of {} chunks an earlier Orbital Laser build's strike left force-loaded in {} ({}); {} other force-loaded chunks kept",
				ours.size(), level.dimension().identifier(), where, forced.size() - ours.size());
		return ours.size();
	}

	/** The groups of `forced` that are a strike's by their shape (see the class). */
	public static List<LongOpenHashSet> strikeGroups(LongSet forced) {
		List<LongOpenHashSet> out = new java.util.ArrayList<>();
		LongOpenHashSet seen = new LongOpenHashSet();
		LongArrayList stack = new LongArrayList();
		for (long start : forced) {
			if (!seen.add(start)) {
				continue;
			}
			LongOpenHashSet g = new LongOpenHashSet();
			stack.add(start);
			while (!stack.isEmpty()) {
				long k = stack.removeLong(stack.size() - 1);
				g.add(k);
				int cx = x(k), cz = z(k);
				for (int dx = -1; dx <= 1; dx++) {
					for (int dz = -1; dz <= 1; dz++) {
						long n = pack(cx + dx, cz + dz);
						if ((dx != 0 || dz != 0) && forced.contains(n) && seen.add(n)) {
							stack.add(n);
						}
					}
				}
			}
			if ((g.size() >= MIN_CHUNKS && spans(g) >= MIN_SPANS) || colossi(g)) {
				out.add(g);
			}
		}
		return out;
	}

	/**
	 * The Colossi's land, the one strike's that is a plain rectangle: the chunks within ClGeo.LOAD_R (400) of the target, a square of
	 * 50 or 51 chunks a side (2,500 to 2,601 chunks; one `/forceload add` makes at most 256, so a player would need ten of them laid
	 * edge to edge to the chunk).
	 */
	static boolean colossi(LongSet g) {
		int x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z0 = Integer.MAX_VALUE, z1 = Integer.MIN_VALUE;
		for (long k : g) {
			x0 = Math.min(x0, x(k));
			x1 = Math.max(x1, x(k));
			z0 = Math.min(z0, z(k));
			z1 = Math.max(z1, z(k));
		}
		int w = x1 - x0 + 1, d = z1 - z0 + 1;
		return (w == 50 || w == 51) && (d == 50 || d == 51) && g.size() == w * d;
	}

	/** The most different row shapes (each row's runs of chunks), rows or columns, in a group. */
	static int spans(LongSet g) {
		return Math.max(shapes(g, true), shapes(g, false));
	}

	private static int shapes(LongSet g, boolean rows) {
		java.util.Map<Integer, java.util.TreeSet<Integer>> lines = new java.util.HashMap<>();
		for (long k : g) {
			int line = rows ? z(k) : x(k), at = rows ? x(k) : z(k);
			lines.computeIfAbsent(line, l -> new java.util.TreeSet<>()).add(at);
		}
		Set<List<Integer>> distinct = new HashSet<>();
		for (java.util.TreeSet<Integer> l : lines.values()) {
			List<Integer> runs = new java.util.ArrayList<>();
			int from = Integer.MIN_VALUE, last = Integer.MIN_VALUE;
			for (int v : l) {
				if (v != last + 1) {
					if (from != Integer.MIN_VALUE) {
						runs.add(from);
						runs.add(last);
					}
					from = v;
				}
				last = v;
			}
			runs.add(from);
			runs.add(last);
			distinct.add(runs);
		}
		return distinct.size();
	}

	/** ChunkPos.pack's packing (x in the low half, z in the high). */
	public static long pack(int x, int z) {
		return (x & 0xFFFFFFFFL) | ((long) z << 32);
	}

	static int x(long k) {
		return (int) k;
	}

	static int z(long k) {
		return (int) (k >>> 32);
	}
}
