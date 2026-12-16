package dev.orbital.world;

import com.mojang.logging.LogUtils;
import dev.orbital.Blocks;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.Logger;

/**
 * What a strike left hanging, found and taken away once its last change is in (the port's own, 2026-12-04; Horizon has none). A
 * plan's edits and commands go in over many ticks and each sees the land as it is then, so some of what they leave stands on
 * nothing by the end: rubble set on a tree that a later edit felled, a canopy whose trunk went, a rim heap a later dig cut under,
 * a meteorite whose floor the next crater took, a shard that came down on leaves the tidy then cleared. The plans are the Rust's
 * (parity); this runs after them, on the world.
 *
 * <p><b>What it looks at:</b> only the columns the strike changed (O(changed), never its whole land): each block edit's columns and
 * the lowest block it changed in each (`ActiveEdit` tells `Track.note`), and the strike's own commands' changes (each block whose
 * light the game is told of while a strike command runs: `edit/CmdLight.hold`, which sees nearly every block a `fill` or `setblock`
 * puts in or takes out; not a block swapped for one that lets light through the same way, e.g. air for glass). Then the columns
 * beside those, where something can have lost what held it.
 *
 * <p><b>What hangs:</b> a piece of blocks (anything but air, water, lava and bubble columns, through their six faces, or the 26 round
 * them for a laser whose pieces stand on their edges: `Policy.DIAGONAL`) that reaches no ground. Ground is, in a column the strike
 * changed, anything under the lowest block it changed there (the land as it was); in a column it never changed, any solid block
 * that is not a log or leaves (the land as it was: the trees and plants on it reach it); anything resting on lava (a crust: the
 * Earthquake's rafts) and what floats on water (ice, a lily pad; a stone on water is taken); and a chunk not loaded or the world's
 * floor (not known: kept). A piece under water (water right over a block of it: the sea floor over a flooded hollow, not seen hanging
 * and not counted by the game test) is kept. A piece the strike never touched (none
 * of it, and nothing next to it, where the strike changed its column) was in the air before: not its to take. The test the server game test makes
 * (`Analysis.floating`) is the same in its terms, so its leftover count is what this takes away, leaves alone included.
 *
 * <p><b>When:</b> once the strike's own work is done (`settle`: StrikeLand asks before it lets the land go early, and at the strike's
 * end, before its last tickets go; the plan's own `forceload remove`s of a chunk with changes not looked at yet are held till then).
 * The search runs a few milliseconds a tick (`tick`, from BlockEdits), and what it finds goes in as one block edit of air under the
 * strike, paced as any other. A piece bigger than PIECE_CAP is left (not known to be a leftover). A later change (a plan's command at
 * a place after the land was let go) is looked at once more at the strike's end.
 *
 * <p><b>What is kept on purpose:</b> lasers whose plans leave things in the air by design are not swept (`Policy.KEEP`, `policyOf`):
 * the Godly's chunks of ground hanging over its crater, the Black Hole's ring of matter and its streams of rock, the Convergence's
 * Aether islands. `-Dorbital.leftovers=off` sweeps nothing (to compare).
 *
 * <p>Callers: `StrikeLand` (`track`, `commandsBy`, `settle`, `holdsChunk`, `forget`), `BlockEdits` (`trackFor`, `tick`),
 * `edit/ActiveEdit` (`Track.note`), `edit/CmdLight` (`noteCommand`). Checked by the server game tests (every laser's leftovers,
 * `tools/tests/leftovers.tsv`) and `LeftoversTest` (the policy table).
 */
public final class Leftovers {
	private Leftovers() {}

	private static final Logger LOG = LogUtils.getLogger();

	/** `-Dorbital.leftovers=off`: nothing swept, as before 2026-12-04. */
	public static final boolean ON = !"off".equals(System.getProperty("orbital.leftovers"));

	/** How a laser's leftovers are swept. */
	public enum Policy {
		/** Pieces through their faces, as the game test counts them. */
		SWEEP,
		/** Pieces through faces, and through edges and corners between solid blocks: a laser whose pieces are built in steps or lie on their edges. */
		DIAGONAL,
		/** Not swept: the laser leaves pieces in the air by design. */
		KEEP
	}

	/**
	 * A laser's policy: its `LaserSpec.pieces()` (each laser says there why it is not SWEEP; the Crystal Bloom is swept through faces:
	 * with edges and corners 381 of its 414 pieces stayed, its rested pieces and shards a block or two over the grass touching a
	 * neighbour by an edge).
	 */
	public static Policy policyOf(String laserKey) {
		dev.orbital.LaserSpec s = dev.orbital.LaserSpec.of(laserKey);
		return s == null ? Policy.SWEEP : s.pieces();
	}

	/**
	 * The biggest piece taken away; a bigger one is left (not known to be a leftover: kept, counted in the log). The leftovers the
	 * game tests found were at most a few hundred blocks (the Downfall's 544, a Meteor Storm's rim 351); pieces of thousands are land
	 * on the move (the Earthquake's plates, 2,800-4,700 blocks in one run) or built in the air on purpose (the Convergence's islands).
	 */
	static final int PIECE_CAP = 2_000;
	/** The search's time a tick (all strikes' together), cut while the server's ticks run long (TickLoad). */
	private static final long TICK_NANOS = 5_000_000L;
	/** The search's time a tick while no block edit waits (`tick`), and the mod's whole tick it keeps under then. */
	private static final long IDLE_TICK_NANOS = 15_000_000L;
	private static final long IDLE_TICK_TOTAL = 20_000_000L;
	/** A search still going after this many ticks puts in what it has found and stops (never expected). */
	private static final int JOB_TICKS = 2_400;

	private static final Map<Object, Track> TRACKS = new IdentityHashMap<>();
	/** The strike whose command runs now (`commandsBy`): its changes go to its track. */
	private static Track current;

	/** TEST HOOK (src/gametest): what the sweeps took away since the last `resetStats` (pieces, blocks, of leaves only, kept as too big). */
	public static volatile long sweptPieces, sweptBlocks, sweptLeafPieces, keptTooBig, sweeps;
	/** TEST HOOK: the biggest pieces taken away since `resetStats`, one line each. */
	public static final List<String> SAMPLES = new ArrayList<>();

	public static synchronized void resetStats() {
		sweptPieces = 0;
		sweptBlocks = 0;
		sweptLeafPieces = 0;
		keptTooBig = 0;
		sweeps = 0;
		SAMPLES.clear();
	}

	/** A strike's changes, kept from its start: the columns it changed and the lowest block it changed in each. */
	public static final class Track {
		final ServerLevel level;
		final Object owner;
		final String key;
		final boolean diagonal;
		/** Per chunk: the lowest block changed in each column (Short.MAX_VALUE: never), and which changed since the last sweep began. */
		final Long2ObjectOpenHashMap<Cols> chunks = new Long2ObjectOpenHashMap<>();
		/** The chunks with columns changed since the last sweep began, in the order first changed. */
		final LongLinkedOpenHashSet dirty = new LongLinkedOpenHashSet();
		Job job;
		/** The edit the last sweep put in (its own changes are not looked at again: a whole piece taken away leaves nothing hanging). */
		Blocks removing;
		private long lastKey = Long.MIN_VALUE;
		private Cols last;

		Track(ServerLevel level, Object owner, String key, boolean diagonal) {
			this.level = level;
			this.owner = owner;
			this.key = key;
			this.diagonal = diagonal;
		}

		/** Block (x, y, z) changed. Server thread. */
		public void note(int x, int y, int z) {
			long k = net.minecraft.world.level.ChunkPos.pack(x >> 4, z >> 4);
			Cols c = k == lastKey ? last : chunks.get(k);
			if (c == null) {
				c = new Cols();
				chunks.put(k, c);
			}
			lastKey = k;
			last = c;
			int i = (x & 15) | ((z & 15) << 4);
			if (y < c.floor[i]) {
				c.floor[i] = (short) Math.max(Math.min(y, Short.MAX_VALUE - 1), Short.MIN_VALUE);
			}
			if ((c.dirty[i >> 6] & (1L << (i & 63))) == 0) {
				c.dirty[i >> 6] |= 1L << (i & 63);
				dirty.add(k);
			}
		}

		/** The lowest block changed in column (x, z), Short.MAX_VALUE if never. */
		int floor(int x, int z) {
			long k = net.minecraft.world.level.ChunkPos.pack(x >> 4, z >> 4);
			Cols c = k == lastKey ? last : chunks.get(k);
			return c == null ? Short.MAX_VALUE : c.floor[(x & 15) | ((z & 15) << 4)];
		}
	}

	/** One chunk of a track. */
	static final class Cols {
		final short[] floor = new short[256];
		final long[] dirty = new long[4];

		Cols() {
			Arrays.fill(floor, Short.MAX_VALUE);
		}
	}

	// ---- the strike's side (StrikeLand) ----

	/** A strike starts: its changes kept from now (null if its laser is not swept, or the sweep is off). */
	public static Track track(ServerLevel level, Object owner, String laserKey) {
		Policy p = policyOf(laserKey);
		if (!ON || p == Policy.KEEP) {
			return null;
		}
		Track t = new Track(level, owner, laserKey, p == Policy.DIAGONAL);
		TRACKS.put(owner, t);
		return t;
	}

	/** The strike is over (ended, stopped, the server stopping): its changes forgotten, a search under way dropped. */
	public static void forget(Object owner) {
		Track t = TRACKS.remove(owner);
		if (current == t) {
			current = null;
		}
	}

	/** `owner`'s command is about to run: the blocks it changes are its. */
	public static void commandsBy(Object owner) {
		current = TRACKS.get(owner);
	}

	/**
	 * Whether the strike must wait for its last sweep: one is under way, or one starts now (its changes not looked at yet, none of
	 * its edits waiting). False once nothing is left to look at (its sweep's own edit may still be waiting: `BlockEdits.pending`).
	 */
	public static boolean settle(Object owner) {
		Track t = TRACKS.get(owner);
		if (t == null) {
			return false;
		}
		if (t.job != null) {
			return true;
		}
		if (t.dirty.isEmpty() || BlockEdits.pending(owner)) {
			return false;
		}
		t.job = new Job(t);
		return true;
	}

	/** Whether chunk (cx, cz) has changes the strike's sweep has still to look at (or one is under way): its land is held for it. */
	public static boolean holdsChunk(Object owner, int cx, int cz) {
		Track t = TRACKS.get(owner);
		if (t == null) {
			return false;
		}
		if (t.job != null) {
			return true;
		}
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (t.dirty.contains(net.minecraft.world.level.ChunkPos.pack(cx + dx, cz + dz))) {
					return true;
				}
			}
		}
		return false;
	}

	// ---- what tells it of changes ----

	/** The track an edit of `owner`'s tells its changes to (null: none; the sweep's own edit is not looked at again). */
	public static Track trackFor(Object owner, Blocks blocks) {
		Track t = TRACKS.get(owner);
		return t == null || t.removing == blocks ? null : t;
	}

	/** A block of `level` changed while a strike's command ran (edit/CmdLight). */
	public static void noteCommand(ServerLevel level, int x, int y, int z) {
		Track t = current;
		if (t != null && t.level == level) {
			t.note(x, y, z);
		}
	}

	// ---- the search ----

	/** Each server tick (BlockEdits.tick, before the edits): the searches under way, a few milliseconds of them. */
	public static void tick(MinecraftServer server) {
		if (TRACKS.isEmpty()) {
			return;
		}
		// (more while no edit waits: a strike holds its whole land, simulated, until its last sweep is done, so a sweep of 5 ms a tick
		// kept the Supervolcano's ~1,100 chunks ticking 67 ticks longer; the mod's own tick still kept under IDLE_TICK_TOTAL)
		long now = System.nanoTime();
		long budget = TICK_NANOS;
		if (BlockEdits.editsIdle()) {
			budget = Math.max(TICK_NANOS, Math.min(IDLE_TICK_NANOS, dev.orbital.Strike.tickStartNanos() + IDLE_TICK_TOTAL - now));
		}
		long until = now + TickLoad.scale(budget, 1_000_000L);
		for (Iterator<Track> it = TRACKS.values().iterator(); it.hasNext();) {
			Track t = it.next();
			if (t.level.getServer() != server) {
				// (a strike of a game closed without its stop being seen)
				it.remove();
				continue;
			}
			Job j = t.job;
			if (j == null) {
				continue;
			}
			j.ticks++;
			if (System.nanoTime() < until) {
				j.run(until);
			}
			if (j.finished || j.ticks > JOB_TICKS) {
				j.end();
				t.job = null;
			}
		}
	}

	/** One sweep of a track's changed columns: a slice a tick until done, then its edit. */
	static final class Job {
		final Track t;
		final ServerLevel level;
		final int minY, maxY;
		/** The changed chunks this sweep looks at, and each one's changed columns as they were when it began. */
		final long[] keys;
		final Long2ObjectOpenHashMap<long[]> bits = new Long2ObjectOpenHashMap<>();
		/** The columns beside the changed ones (packed column), and the lowest block to look from in each. */
		final Long2IntOpenHashMap border = new Long2IntOpenHashMap();
		LongIterator borderIt;
		int ki, ci;
		boolean finished;
		int ticks;
		long nanos;
		/** Blocks known to reach ground (from a search that found it), and blocks of pieces found hanging. */
		final LongOpenHashSet known = new LongOpenHashSet();
		final LongOpenHashSet gone = new LongOpenHashSet();
		final LongOpenHashSet visited = new LongOpenHashSet();
		final LongArrayList stack = new LongArrayList();
		final Long2ObjectOpenHashMap<LevelChunk> chunkCache = new Long2ObjectOpenHashMap<>();
		int columns, borderColumns, pieces, leafPieces, tooBig, untouched, underWater, biggest;
		long biggestAt;
		String biggestBlock = "";
		final List<String> found = new ArrayList<>();
		/** [eqwater] The water at rest (WaterRest: the Earthquake's only), looked at once the pieces are; its cursor over keys and border. */
		final WaterRest.Scan water;
		int wki, wci;
		LongIterator waterBorderIt;

		Job(Track t) {
			this.t = t;
			this.level = t.level;
			this.minY = level.getMinY();
			this.maxY = level.getMaxY();
			keys = t.dirty.toLongArray();
			for (long k : keys) {
				Cols c = t.chunks.get(k);
				bits.put(k, c.dirty.clone());
				Arrays.fill(c.dirty, 0L);
			}
			t.dirty.clear();
			border.defaultReturnValue(Integer.MAX_VALUE);
			water = WaterRest.wants(t.key) ? new WaterRest.Scan(level) : null;
		}

		private LevelChunk chunk(int cx, int cz) {
			long k = net.minecraft.world.level.ChunkPos.pack(cx, cz);
			LevelChunk c = chunkCache.get(k);
			if (c == null && !chunkCache.containsKey(k)) {
				c = level.getChunkSource().getChunkNow(cx, cz);
				chunkCache.put(k, c);
			}
			return c;
		}

		private static BlockState get(LevelChunk c, int x, int y, int z) {
			LevelChunkSection s = c.getSection(c.getSectionIndex(y));
			return s.hasOnlyAir() ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : s.getBlockState(x & 15, y & 15, z & 15);
		}

		private long bitsKey = Long.MIN_VALUE;
		private long[] bitsAt;

		private boolean dirtyNow(int x, int z) {
			long k = net.minecraft.world.level.ChunkPos.pack(x >> 4, z >> 4);
			if (k != bitsKey) {
				bitsKey = k;
				bitsAt = bits.get(k);
			}
			int i = (x & 15) | ((z & 15) << 4);
			return bitsAt != null && (bitsAt[i >> 6] & (1L << (i & 63))) != 0;
		}

		void run(long until) {
			long t0 = System.nanoTime();
			try {
				while (!finished && System.nanoTime() < until) {
					if (ki < keys.length) {
						long k = keys[ki];
						long[] b = bits.get(k);
						while (ci < 256 && (b[ci >> 6] & (1L << (ci & 63))) == 0) {
							ci++;
						}
						if (ci >= 256) {
							ki++;
							ci = 0;
							continue;
						}
						int x = (net.minecraft.world.level.ChunkPos.getX(k) << 4) | (ci & 15), z = (net.minecraft.world.level.ChunkPos.getZ(k) << 4) | (ci >> 4);
						ci++;
						int f = t.floor(x, z);
						columns++;
						column(x, z, f - 1);
						// (the columns beside it that did not change: what hung from a block it took can be there)
						side(x + 1, z, f - 1);
						side(x - 1, z, f - 1);
						side(x, z + 1, f - 1);
						side(x, z - 1, f - 1);
						continue;
					}
					if (borderIt == null) {
						borderIt = border.keySet().iterator();
					}
					if (borderIt.hasNext()) {
						long p = borderIt.nextLong();
						borderColumns++;
						column(colX(p), colZ(p), border.get(p));
						continue;
					}
					if (water != null && waterStep()) {
						continue;
					}
					finished = true;
				}
			} finally {
				nanos += System.nanoTime() - t0;
			}
		}

		/** [eqwater] One column of the water's scan (the changed columns, then those beside them); false once all are looked at. */
		private boolean waterStep() {
			if (wki < keys.length) {
				long k = keys[wki];
				long[] b = bits.get(k);
				while (wci < 256 && (b[wci >> 6] & (1L << (wci & 63))) == 0) {
					wci++;
				}
				if (wci >= 256) {
					wki++;
					wci = 0;
					return true;
				}
				int x = (net.minecraft.world.level.ChunkPos.getX(k) << 4) | (wci & 15), z = (net.minecraft.world.level.ChunkPos.getZ(k) << 4) | (wci >> 4);
				wci++;
				water.column(x, z, t.floor(x, z) - 1);
				return true;
			}
			if (waterBorderIt == null) {
				waterBorderIt = border.keySet().iterator();
			}
			if (waterBorderIt.hasNext()) {
				long p = waterBorderIt.nextLong();
				water.column(colX(p), colZ(p), border.get(p));
				return true;
			}
			return false;
		}

		private void side(int x, int z, int from) {
			if (dirtyNow(x, z)) {
				return;
			}
			long p = col(x, z);
			if (from < border.get(p)) {
				border.put(p, from);
			}
		}

		/**
		 * Column (x, z) looked up from `from` to its top: every block in it that is not known to reach ground and rests on nothing
		 * that does starts a search for its piece.
		 */
		private void column(int x, int z, int from) {
			LevelChunk c = chunk(x >> 4, z >> 4);
			if (c == null) {
				return;
			}
			int top = Math.min(c.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15), maxY);
			int floor = t.floor(x, z);
			boolean below = false;
			LevelChunkSection s = null;
			int si = Integer.MIN_VALUE;
			for (int y = Math.max(from, minY); y <= top; y++) {
				int idx = c.getSectionIndex(y);
				if (idx != si) {
					si = idx;
					s = c.getSection(idx);
					if (s.hasOnlyAir()) {
						below = false;
						y |= 15;
						continue;
					}
					// (on ground, and every block the section can hold links: the rest of it reaches ground too, as it would block by
					// block below; most of a changed column is the solid land under its floor)
					if (below && !s.maybeHas(NOT_LINK)) {
						y |= 15;
						continue;
					}
				}
				BlockState b = s.getBlockState(x & 15, y & 15, z & 15);
				if (!links(b)) {
					below = false;
					continue;
				}
				if (below) {
					// (on a block of this column that reaches ground: it does too)
					continue;
				}
				if (y < floor) {
					// (under the lowest block the strike changed here: the land as it was, ground, `ground`'s first test; never in `gone`,
					// whose blocks reach no ground)
					below = true;
					continue;
				}
				long p = pack(x, y, z);
				if (gone.contains(p)) {
					continue;
				}
				below = known.contains(p) || ground(c, x, y, z, b) || search(x, y, z);
			}
		}

		/**
		 * Whether the piece block (x, y, z) is in reaches ground (searched through its blocks, down first, as far as PIECE_CAP): if
		 * not, the piece is noted to be taken away.
		 */
		private boolean search(int x0, int y0, int z0) {
			visited.clear();
			stack.clear();
			long start = pack(x0, y0, z0);
			visited.add(start);
			stack.add(start);
			boolean reaches = false;
			// (whether the strike touched it: a block of it where the strike changed its column, or one next to a place it changed. A
			// piece in the air the strike never came near, a player's build on nothing beside the crater, is not its to take)
			boolean touched = changed(x0, y0, z0);
			// (and whether it lies under water: a piece of the sea floor is not seen hanging, and the game test does not count it)
			boolean submerged = false;
			outer:
			while (!stack.isEmpty()) {
				long p = stack.popLong();
				int x = unX(p), y = unY(p), z = unZ(p);
				// (edges and corners link only solid to solid: a tilted slab on the land's edge, not a crystal over a flower)
				boolean solidHere = t.diagonal && get(chunk(x >> 4, z >> 4), x, y, z).isSolid();
				// (the block under last, so it is the next looked from: a piece is followed down to its ground first)
				for (int dy = 1; dy >= -1; dy--) {
					for (int dx = -1; dx <= 1; dx++) {
						for (int dz = -1; dz <= 1; dz++) {
							int m = Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
							if (m == 0 || (m > 1 && !t.diagonal)) {
								continue;
							}
							int nx = x + dx, ny = y + dy, nz = z + dz;
							if (ny < minY) {
								reaches = true;
								break outer;
							}
							if (ny > maxY) {
								continue;
							}
							touched = touched || changed(nx, ny, nz);
							LevelChunk c = chunk(nx >> 4, nz >> 4);
							if (c == null) {
								// (a chunk not loaded: what is there is not known)
								reaches = true;
								break outer;
							}
							BlockState b = get(c, nx, ny, nz);
							if (dy == 1 && m == 1 && !links(b) && b.getFluidState().is(net.minecraft.tags.FluidTags.WATER)) {
								submerged = true;
							}
							if (!links(b) || (m > 1 && !(solidHere && b.isSolid()))) {
								continue;
							}
							long q = pack(nx, ny, nz);
							if (visited.contains(q) || gone.contains(q)) {
								continue;
							}
							if (known.contains(q) || ground(c, nx, ny, nz, b)) {
								reaches = true;
								break outer;
							}
							visited.add(q);
							if (visited.size() > PIECE_CAP) {
								tooBig++;
								reaches = true;
								break outer;
							}
							stack.add(q);
						}
					}
				}
			}
			if (reaches || !touched || submerged) {
				if (visited.size() > 1) {
					known.addAll(visited);
				}
				if (!reaches) {
					if (submerged) {
						underWater++;
					} else {
						untouched++;
					}
				}
				return true;
			}
			// (a piece hanging: every block of it goes)
			pieces++;
			boolean leaves = true;
			int solid = 0;
			for (LongIterator it = visited.iterator(); it.hasNext();) {
				long q = it.nextLong();
				gone.add(q);
				BlockState b = get(chunk(unX(q) >> 4, unZ(q) >> 4), unX(q), unY(q), unZ(q));
				if (b.isSolid()) {
					solid++;
					leaves &= b.getBlock() instanceof LeavesBlock;
				}
			}
			if (leaves && solid > 0) {
				leafPieces++;
			}
			if (visited.size() > biggest) {
				biggest = visited.size();
				biggestAt = start;
				biggestBlock = name(get(chunk(x0 >> 4, z0 >> 4), x0, y0, z0));
			}
			if (found.size() < 400) {
				found.add(visited.size() + " blocks at (" + x0 + ", " + y0 + ", " + z0 + ") e.g. " + name(get(chunk(x0 >> 4, z0 >> 4), x0, y0, z0))
						+ (solid == 0 ? " (nothing solid)" : leaves ? " (leaves only)" : ""));
			}
			return false;
		}

		/** Whether the strike changed (x, y, z)'s column there or below it (Track.floor). */
		private boolean changed(int x, int y, int z) {
			int f = t.floor(x, z);
			return f != Short.MAX_VALUE && y >= f;
		}

		/**
		 * Whether block `b` at (x, y, z) is ground: under the lowest block the strike changed in its column, or (a column it never
		 * changed) solid and not a log or leaves; or resting on lava (a crust: the Earthquake's rafts), or on water if it floats there
		 * (ice, a lily pad, frogspawn). A stone resting on water hangs: it is taken.
		 */
		private boolean ground(LevelChunk c, int x, int y, int z, BlockState b) {
			int f = t.floor(x, z);
			if (f != Short.MAX_VALUE) {
				if (y < f) {
					return true;
				}
			} else if (b.isSolid() && !b.is(BlockTags.LOGS) && !(b.getBlock() instanceof LeavesBlock)) {
				return true;
			}
			if (y - 1 < minY) {
				return true;
			}
			BlockState under = get(c, x, y - 1, z);
			if (links(under) || under.getFluidState().isEmpty()) {
				return false;
			}
			return under.getFluidState().is(net.minecraft.tags.FluidTags.LAVA) || b.is(BlockTags.ICE) || b.is(net.minecraft.world.level.block.Blocks.LILY_PAD)
					|| b.is(net.minecraft.world.level.block.Blocks.FROGSPAWN);
		}

		/** The sweep is done (or out of time): what it found goes in as one edit of air under the strike, and the log says what. */
		void end() {
			long[] all = gone.toLongArray();
			Arrays.sort(all);
			Blocks out = new Blocks();
			// [eqwater] (a piece that stood in water, a trunk in a lake a plate carried: the water closes over where it was, not a shaft
			// of air through the lake)
			LongOpenHashSet wet = water != null ? water.closeOver(gone) : null;
			for (long p : all) {
				out.put(unX(p), unZ(p), unY(p), unY(p), wet != null && wet.contains(p) ? "minecraft:water" : "minecraft:air", null, false);
			}
			// [eqwater] (the water at rest: its rock in the same edit, after the pieces' air; its flowing set going now)
			if (water != null && finished) {
				dev.orbital.Log.detail(LOG, "leftovers: the {}'s {}", t.key, water.apply(out));
			}
			synchronized (Leftovers.class) {
				sweeps++;
				sweptPieces += pieces;
				sweptBlocks += all.length;
				sweptLeafPieces += leafPieces;
				keptTooBig += tooBig;
				found.sort((a, b) -> Integer.compare(Integer.parseInt(b.substring(0, b.indexOf(' '))), Integer.parseInt(a.substring(0, a.indexOf(' ')))));
				for (int i = 0; i < Math.min(found.size(), 12) && SAMPLES.size() < 40; i++) {
					SAMPLES.add(t.key + ": " + found.get(i));
				}
			}
			String most = pieces == 0 ? "" : ", the biggest " + biggest + " at (" + unX(biggestAt) + ", " + unY(biggestAt) + ", " + unZ(biggestAt) + ") e.g. " + biggestBlock;
			dev.orbital.Log.detail(LOG, "leftovers: the {}'s land swept, {} columns it changed and {} beside them: {} pieces hanging taken away ({} blocks, {} of leaves only){}; {} left as bigger than {}, {} as hanging before it came, {} under water; {} ms over {} ticks{}",
					t.key, columns, borderColumns, pieces, all.length, leafPieces, most, tooBig, PIECE_CAP, untouched, underWater, nanos / 1_000_000, ticks,
					finished ? "" : " (out of time: what it found so far)");
			if (!out.isEmpty()) {
				t.removing = out;
				BlockEdits.submit(level, out, t.owner);
			}
		}
	}

	private static final java.util.function.Predicate<BlockState> NOT_LINK = b -> !links(b);

	/** Whether a block links a piece: anything but air, water, lava and bubble columns (`Analysis.floating`'s rule). */
	static boolean links(BlockState b) {
		return !b.isAir() && !(b.getBlock() instanceof LiquidBlock) && !(b.getBlock() instanceof BubbleColumnBlock);
	}

	private static String name(BlockState b) {
		return b.getBlock().builtInRegistryHolder().key().identifier().getPath();
	}

	// (a block packed: x and z 26 bits each, y 12; sorted, a column's blocks come together, lowest first)
	private static final int OFF = 1 << 25;

	static long pack(int x, int y, int z) {
		return ((long) (x + OFF) << 38) | ((long) (z + OFF) << 12) | (y + 2048);
	}

	static int unX(long p) {
		return (int) (p >>> 38) - OFF;
	}

	static int unZ(long p) {
		return (int) ((p >>> 12) & ((1L << 26) - 1)) - OFF;
	}

	static int unY(long p) {
		return (int) (p & 0xfff) - 2048;
	}

	private static long col(int x, int z) {
		return ((long) x << 32) | (z & 0xffffffffL);
	}

	private static int colX(long p) {
		return (int) (p >> 32);
	}

	private static int colZ(long p) {
		return (int) p;
	}
}
