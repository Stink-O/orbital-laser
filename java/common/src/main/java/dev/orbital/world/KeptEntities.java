package dev.orbital.world;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * What the block entities a column read comes by hold (a chest's contents, a sign's text), kept so a laser that moves the land can
 * set it down again where it puts the block (the port's own: the fork's `world.read-columns` keeps none, and Horizon 0.5.19's
 * Earthquake loses them). A query asks with `KeptEntities.keepEntities(tag)` before it is asked; `Columns`' read calls `keep` for each
 * such block; the laser calls `restoreKept` once the edit that moved the block has gone in (`Blocks.made`), and `/orbital stop`
 * (`Columns.clear`) settles what a stopped strike left half moved (`settleKept`). Only the Earthquake uses it (`EqLandCut`,
 * `EqLandWork`, `EqLand`). Split out of Columns on 2026-12-04; Columns' methods of the same names hand on to these.
 * The server game test's built things (`EqBuilt`) check it: every chest's diamonds and every sign's word where its plate came to rest.
 */
public final class KeptEntities {
	private KeptEntities() {}

	/** A block entity as a read found it: its level, its block's state, what it held (without its id and place). */
	private record Kept(ServerLevel level, net.minecraft.world.level.block.state.BlockState state, net.minecraft.nbt.CompoundTag data) {}

	private static final Set<Integer> KEEP_ENTITIES = java.util.concurrent.ConcurrentHashMap.newKeySet();
	private static final Map<Long, Kept> KEPT = new HashMap<>();
	/** The heights of the block entities kept in each column (by `colKey`). */
	private static final Map<Long, int[]> KEPT_COLS = new HashMap<>();

	private static long colKey(int x, int z) {
		return ((long) x << 32) ^ (z & 0xFFFF_FFFFL);
	}

	/**
	 * Query `tag` (asked after this) keeps what every block entity it reads holds (a chest's contents, a sign's text), for
	 * `restoreKept`: a laser that moves the land sets each down again where it puts the block.
	 */
	public static void keepEntities(int tag) {
		KEEP_ENTITIES.add(tag);
	}

	/** The heights of the block entities a read kept in column (x, z): null for none. */
	public static int[] keptAt(int x, int z) {
		return KEPT.isEmpty() ? null : KEPT_COLS.get(colKey(x, z));
	}

	/** Everything kept forgotten (a new strike of a laser that keeps them; `/orbital stop`). */
	public static void forgetKept() {
		KEPT.clear();
		KEPT_COLS.clear();
		RESTORED_FROM.clear();
		RESTORED_TO.clear();
	}

	/** The places a kept block entity was set down again from, and to (`restoreKept`), for `/orbital stop` (`settleKept`). */
	private static final java.util.Set<Long> RESTORED_FROM = new java.util.HashSet<>();
	private static final java.util.Set<Long> RESTORED_TO = new java.util.HashSet<>();

	/**
	 * A strike stopped halfway through its edits (`/orbital stop`, before `clear`): a container whose contents were set down at
	 * the place its block was moved to while the edit of the place it came from never went in (dropped by the stop) would hold
	 * them at both places. Each such old place still holding the kept block, and not itself a place something was set down at, is
	 * emptied: the contents are where the land put them. And a container never set down again whose old place the land wrote over
	 * (that edit went in, the one that moves it did not) has its contents dropped on the ground there. On the server thread; never
	 * throws.
	 */
	public static void settleKept() {
		// (a container never set down again, whose old place the land has written over: what it held is dropped there, not lost)
		for (Map.Entry<Long, Kept> e : KEPT.entrySet()) {
			long from = e.getKey();
			if (RESTORED_FROM.contains(from)) {
				continue;
			}
			Kept k = e.getValue();
			try {
				net.minecraft.core.BlockPos pos = net.minecraft.core.BlockPos.of(from);
				LevelChunk chunk = chunkAt(k.level, pos.getX(), pos.getZ());
				if (chunk == null || chunk.getBlockState(pos).getBlock() == k.state.getBlock()
						|| !(k.state.getBlock() instanceof net.minecraft.world.level.block.EntityBlock eb)) {
					continue;
				}
				if (eb.newBlockEntity(pos, k.state) instanceof net.minecraft.world.Container c) {
					((net.minecraft.world.level.block.entity.BlockEntity) c).loadWithComponents(
							net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, k.level.registryAccess(), k.data));
					int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX() & 15, pos.getZ() & 15) + 1;
					net.minecraft.world.Containers.dropContents(k.level, new net.minecraft.core.BlockPos(pos.getX(), top, pos.getZ()), c);
				}
			} catch (RuntimeException ex) {
				org.slf4j.LoggerFactory.getLogger("orbital").warn("a moved block entity's contents could not be dropped: {}", ex.toString());
			}
		}
		for (long from : RESTORED_FROM) {
			if (RESTORED_TO.contains(from)) {
				continue;
			}
			Kept k = KEPT.get(from);
			if (k == null) {
				continue;
			}
			try {
				net.minecraft.core.BlockPos pos = net.minecraft.core.BlockPos.of(from);
				LevelChunk chunk = chunkAt(k.level, pos.getX(), pos.getZ());
				if (chunk == null || chunk.getBlockState(pos).getBlock() != k.state.getBlock()) {
					continue;
				}
				if (chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK) instanceof net.minecraft.world.Container c) {
					c.clearContent();
					((net.minecraft.world.level.block.entity.BlockEntity) c).setChanged();
				}
			} catch (RuntimeException e) {
				org.slf4j.LoggerFactory.getLogger("orbital").warn("a moved block entity's old place could not be emptied: {}", e.toString());
			}
		}
		RESTORED_FROM.clear();
		RESTORED_TO.clear();
	}

	/**
	 * What the block entity read at (sx, sy, sz) held, given to the block entity now at (dx, dy, dz), if the same block stands
	 * there (the edit that moved it has gone in). On the server thread. Never throws: a block entity that will not take it is left
	 * as the edit made it, empty.
	 */
	public static void restoreKept(int sx, int sy, int sz, int dx, int dy, int dz) {
		Kept k = KEPT.get(net.minecraft.core.BlockPos.asLong(sx, sy, sz));
		if (k == null) {
			return;
		}
		try {
			net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(dx, dy, dz);
			LevelChunk chunk = chunkAt(k.level, dx, dz);
			if (chunk == null || chunk.getBlockState(pos).getBlock() != k.state.getBlock()) {
				return;
			}
			net.minecraft.world.level.block.entity.BlockEntity be = chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK);
			if (be == null) {
				return;
			}
			be.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, k.level.registryAccess(), k.data));
			be.setChanged();
			k.level.getChunkSource().blockChanged(pos);
			RESTORED_FROM.add(net.minecraft.core.BlockPos.asLong(sx, sy, sz));
			RESTORED_TO.add(pos.asLong());
		} catch (RuntimeException e) {
			org.slf4j.LoggerFactory.getLogger("orbital").warn("a block entity's contents could not be set down at {} {} {}: {}", dx, dy, dz, e.toString());
		}
	}

	/** Whether query `tag` keeps its block entities (asked once, as its read starts). */
	static boolean wanted(int tag) {
		return KEEP_ENTITIES.remove(tag);
	}

	/** Everything asked and kept forgotten, what a stopped strike left half moved settled first (`Columns.clear`). */
	static void clear() {
		settleKept();
		KEEP_ENTITIES.clear();
		forgetKept();
	}

	private static LevelChunk chunkAt(ServerLevel level, int x, int z) {
		return level.getChunkSource().getChunkNow(x >> 4, z >> 4);
	}

	/** The block entity at (x, y, z) kept as it is now (`keepEntities`). */
	static void keep(ServerLevel level, LevelChunk chunk, int x, int y, int z, net.minecraft.world.level.block.state.BlockState state) {
		try {
			net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(x, y, z);
			net.minecraft.world.level.block.entity.BlockEntity be = chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK);
			if (be == null) {
				return;
			}
			KEPT.put(pos.asLong(), new Kept(level, state, be.saveWithoutMetadata(level.registryAccess())));
			long c = colKey(x, z);
			int[] ys = KEPT_COLS.get(c);
			if (ys == null) {
				KEPT_COLS.put(c, new int[] {y});
			} else {
				int[] more = java.util.Arrays.copyOf(ys, ys.length + 1);
				more[ys.length] = y;
				KEPT_COLS.put(c, more);
			}
		} catch (RuntimeException e) {
			// (one that will not be saved: left behind, as the fork leaves them all)
		}
	}
}
