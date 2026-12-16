package dev.orbital;

import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What the designator aims at, out to `range`: the first block on the player's line of sight that stops a body (collision shapes,
 * through fluids; lib.rs's `world::raycast`, which on Horizon reaches the distant land drawn past the render distance). A distance mod
 * (Distant Horizons, Voxy) draws land the server holds no chunk of, so the line is followed into land that is not loaded too.
 * Callers: `DesignatorItem.fire` (the Orbital Override, `/orbital fire`), `OrbitalMod`'s commands, the client's `OrbitalCtl aim`.
 *
 * How (since 2026-12-04): vanilla's clip, block by block along the line, but asked through a view of the level (`Sight`) that
 * decides each chunk the line crosses once:
 * - a chunk loaded now: its blocks, exactly as `Level.clip` sees them;
 * - a chunk not loaded: the line's lowest point over it is compared with the generator's ground at the columns where the line
 *   enters, crosses the middle of and leaves the chunk (`ChunkGenerator.getBaseHeight`, OCEAN_FLOOR_WG: worked out from the noise,
 *   nothing generated or loaded). Only where the line comes within `MARGIN` of that ground is the chunk loaded (generated if need
 *   be) and clipped exactly, and the next `FOLLOW` chunks along the line with it; elsewhere the line goes through it as air.
 * Past the build height (a line rising over the top) the clip walks on through the void's air, which asks for no chunk. The line is
 * not shortened there: vanilla's clip tests whether the eye starts inside a block a thousandth of the line's length ahead, so a
 * shorter line picks differently from inside leaves.
 *
 * What it gives: a miss (aimed over the horizon) loads nothing. Before, vanilla's clip loaded or generated every chunk under the
 * line while it was under the build limit: up to ~3,000 chunks and 1-2 s of the server's tick for a 1,000-block line
 * (`FarTargetTests`, docs/round-2026-12-04-refactor/world.md). Picks on loaded land are vanilla's to the block.
 * What it gives up: past the loaded land, what stands over the generator's ground (a tree, a structure, a pillar a player built
 * in a chunk since unloaded, a carver's overhang) is not seen until the line comes down near the ground under it; a line that
 * passes over it high, and would have hit it, goes on. And the noise's ground is not the decorated land's to the block (surface
 * rules, carvers, lakes): `MARGIN` covers that. Not a cap: land drawn by a distance mod 1,000 blocks off is still picked.
 * `-Dorbital.fartarget=clip`: vanilla's clip over the whole line, as before (to compare).
 */
public final class FarTarget {
	private FarTarget() {}

	/** How near (blocks) the line may come to the generator's ground over a chunk not loaded before that chunk is loaded and looked at. */
	static final int MARGIN = 6;
	/** Chunks along the line loaded after one the line dips into (what stands near the ground just beyond is looked at too). */
	static final int FOLLOW = 2;
	private static final boolean CLIP = "clip".equals(System.getProperty("orbital.fartarget"));

	/** What was hit: the point on its face, and the block. */
	public record Hit(Vec3 point, BlockPos block) {}

	/** The first block on the player's line of sight within `range` (collision shapes, through fluids), or null for none. */
	public static Hit pick(ServerPlayer player, double range) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getViewVector(1.0f).scale(range));
		ServerLevel level = player.level();
		BlockHitResult hit;
		if (CLIP) {
			hit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		} else {
			hit = new Sight(level, eye, end).clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		}
		return hit.getType() == HitResult.Type.MISS ? null : new Hit(hit.getLocation(), hit.getBlockPos());
	}

	/**
	 * The level as the pick sees it: loaded chunks as they are, a chunk not loaded either loaded (the line comes near its ground) or
	 * air (the line passes over it). Each chunk is decided once, the first time the line asks for a block of it; the clip asks in
	 * order along the line, which `FOLLOW` counts on. Server thread.
	 */
	static final class Sight implements BlockGetter {
		private static final byte AIR = 1, REAL = 2;
		private final ServerLevel level;
		private final ServerChunkCache chunks;
		private final Vec3 from;
		private final double dx, dy, dz;
		private final Long2ByteOpenHashMap seen = new Long2ByteOpenHashMap();
		/** Chunks still to be loaded whatever the ground says, after the line dipped into one. */
		private int follow;
		private long lastKey = Long.MIN_VALUE;
		private byte last;

		Sight(ServerLevel level, Vec3 from, Vec3 to) {
			this.level = level;
			this.chunks = level.getChunkSource();
			this.from = from;
			this.dx = to.x - from.x;
			this.dy = to.y - from.y;
			this.dz = to.z - from.z;
		}

		private boolean real(BlockPos pos) {
			if (level.isOutsideBuildHeight(pos)) {
				return true;
			}
			long key = ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4);
			if (key != lastKey) {
				byte d = seen.get(key);
				if (d == 0) {
					d = decide(pos.getX() >> 4, pos.getZ() >> 4);
					seen.put(key, d);
				}
				lastKey = key;
				last = d;
			}
			return last == REAL;
		}

		private byte decide(int cx, int cz) {
			if (chunks.getChunkNow(cx, cz) != null) {
				return REAL;
			}
			if (follow > 0) {
				follow--;
				return REAL;
			}
			if (dipsInto(cx, cz)) {
				follow = FOLLOW;
				return REAL;
			}
			return AIR;
		}

		/** Whether the line comes within MARGIN of the generator's ground over chunk (cx, cz) (or the ground can't be told). */
		private boolean dipsInto(int cx, int cz) {
			// (the part of the line over the chunk's square: t from where it enters to where it leaves)
			double t0 = 0, t1 = 1;
			double x0 = cx << 4, z0 = cz << 4;
			if (Math.abs(dx) > 1e-12) {
				double ta = (x0 - from.x) / dx, tb = (x0 + 16 - from.x) / dx;
				t0 = Math.max(t0, Math.min(ta, tb));
				t1 = Math.min(t1, Math.max(ta, tb));
			}
			if (Math.abs(dz) > 1e-12) {
				double ta = (z0 - from.z) / dz, tb = (z0 + 16 - from.z) / dz;
				t0 = Math.max(t0, Math.min(ta, tb));
				t1 = Math.min(t1, Math.max(ta, tb));
			}
			if (t0 > t1) {
				// (a block the line only grazes at a corner: its nearest point)
				t0 = t1 = Math.max(0, Math.min(1, (t0 + t1) * 0.5));
			}
			double low = Math.min(from.y + dy * t0, from.y + dy * t1);
			int ground = Integer.MIN_VALUE;
			try {
				var gen = chunks.getGenerator();
				var random = chunks.randomState();
				for (double t : new double[] {t0, (t0 + t1) * 0.5, t1}) {
					int x = Math.clamp((long) Math.floor(from.x + dx * t), cx << 4, (cx << 4) + 15);
					int z = Math.clamp((long) Math.floor(from.z + dz * t), cz << 4, (cz << 4) + 15);
					ground = Math.max(ground, gen.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, random));
				}
			} catch (RuntimeException e) {
				// (a generator that can't say: the land itself, as vanilla's clip)
				return true;
			}
			return low <= ground + MARGIN;
		}

		@Override
		public BlockState getBlockState(BlockPos pos) {
			return real(pos) ? level.getBlockState(pos) : Blocks.AIR.defaultBlockState();
		}

		@Override
		public FluidState getFluidState(BlockPos pos) {
			return real(pos) ? level.getFluidState(pos) : Fluids.EMPTY.defaultFluidState();
		}

		@Override
		public BlockEntity getBlockEntity(BlockPos pos) {
			return real(pos) ? level.getBlockEntity(pos) : null;
		}

		@Override
		public int getHeight() {
			return level.getHeight();
		}

		@Override
		public int getMinY() {
			return level.getMinY();
		}
	}
}
