package dev.orbital.test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The test land: natural-looking terrain made by the world generator (see FlatLevelSourceMixin) inside the rectangles tests
 * register. Rolling hills and one mountain, grass over dirt over stone (deepslate below y 0, bedrock at the bottom), a pond with
 * a sand shore, a lava pool, oak and spruce trees, tall grass and flowers. Everything is a pure function of (x, z), so a chunk
 * is built from its own coordinates and trees reaching over a chunk edge come out whole on both sides.
 */
public final class TestLand {
	private TestLand() {}

	public static final int BASE = 64;
	/** The pond's and the lava pool's surface. */
	public static final int WATER = 62;
	private static final int CELL = 9;

	/** A land over the block rectangle [x0, x1) x [z0, z1), the strike aimed at (cx, cz). */
	public record Region(int cx, int cz, int x0, int z0, int x1, int z1, int salt) {
		boolean hasChunk(int chx, int chz) {
			return chx * 16 < x1 && chx * 16 + 15 >= x0 && chz * 16 < z1 && chz * 16 + 15 >= z0;
		}

		boolean has(int x, int z) {
			return x >= x0 && x < x1 && z >= z0 && z < z1;
		}
	}

	public static final List<Region> REGIONS = new CopyOnWriteArrayList<>();

	private static long mix(long a) {
		a ^= a >>> 33;
		a *= 0xff51afd7ed558ccdL;
		a ^= a >>> 33;
		a *= 0xc4ceb9fe1a85ec53L;
		a ^= a >>> 33;
		return a;
	}

	private static double rnd(int x, int z, int salt) {
		return (mix(x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ salt * 0x165667B19E3779F9L) >>> 11) / (double) (1L << 53);
	}

	private static double vnoise(double x, double z, int salt) {
		int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
		double fx = x - ix, fz = z - iz;
		fx = fx * fx * (3 - 2 * fx);
		fz = fz * fz * (3 - 2 * fz);
		double a = rnd(ix, iz, salt), b = rnd(ix + 1, iz, salt), c = rnd(ix, iz + 1, salt), d = rnd(ix + 1, iz + 1, salt);
		return (a + (b - a) * fx) * (1 - fz) + (c + (d - c) * fx) * fz;
	}

	// (measuring footprints, -Pfootprint=1: no pond or lava pool, whose sealing and draining would read as the strike's own marks)
	private static double pondD(Region r, int x, int z) {
		return Footprint.ON ? 1e9 : Math.hypot(x - (r.cx + 30), z - (r.cz + 25));
	}

	private static double lavaD(Region r, int x, int z) {
		return Footprint.ON ? 1e9 : Math.hypot(x - (r.cx - 35), z - (r.cz + 20));
	}

	private static final double POND_R = 10, LAVA_R = 6;

	/** The first free y over the land at (x, z) (the grass is at this - 1), before trees and plants. */
	public static int groundTop(Region r, int x, int z) {
		double n = (vnoise(x / 48.0, z / 48.0, r.salt) - 0.5) * 14 + (vnoise(x / 20.0, z / 20.0, r.salt + 1) - 0.5) * 6
				+ (vnoise(x / 8.0, z / 8.0, r.salt + 2) - 0.5) * 3;
		// one mountain, out where it does not sit on the target
		double md = Math.hypot(x - (r.cx + 85), z - (r.cz - 60));
		double mountain = 24 * Math.exp(-(md * md) / (2 * 28.0 * 28.0));
		double h = BASE + n + mountain;
		// the target's own surroundings are gentle
		double cd = Math.hypot(x - r.cx, z - r.cz);
		if (cd < 40) {
			double k = Math.max(0, cd - 12) / 28.0;
			h = BASE + (h - BASE) * k + 0;
		}
		double pd = pondD(r, x, z);
		if (pd < POND_R + 4) {
			double floor = 57 + 4 * Math.min(1, pd / POND_R) * Math.min(1, pd / POND_R);
			h = pd < POND_R ? floor : Math.max(63, floor + (h - floor) * ((pd - POND_R) / 4.0));
		}
		double ld = lavaD(r, x, z);
		if (ld < LAVA_R + 3) {
			double floor = 56 + 4 * Math.min(1, ld / LAVA_R) * Math.min(1, ld / LAVA_R);
			h = ld < LAVA_R ? floor : Math.max(63, floor + (h - floor) * ((ld - LAVA_R) / 3.0));
		}
		return (int) Math.round(h);
	}

	private static final BlockState GRASS = Blocks.GRASS_BLOCK.defaultBlockState();
	private static final BlockState DIRT = Blocks.DIRT.defaultBlockState();
	private static final BlockState STONE = Blocks.STONE.defaultBlockState();
	private static final BlockState DEEPSLATE = Blocks.DEEPSLATE.defaultBlockState();
	private static final BlockState SAND = Blocks.SAND.defaultBlockState();
	private static final BlockState GRAVEL = Blocks.GRAVEL.defaultBlockState();
	private static final BlockState WATER_B = Blocks.WATER.defaultBlockState();
	private static final BlockState LAVA = Blocks.LAVA.defaultBlockState();
	private static final BlockState BEDROCK = Blocks.BEDROCK.defaultBlockState();

	private static Region regionOf(int chx, int chz) {
		for (Region r : REGIONS) {
			if (r.hasChunk(chx, chz)) {
				return r;
			}
		}
		return null;
	}

	/**
	 * What the world generator says the ground's height is at (x, z) (`ChunkGenerator.getBaseHeight`, which `FarTarget` asks for land not
	 * loaded), or null outside every test land (the flat world's own answer). As a noise generator's, it leaves out what stands on the
	 * ground (trees, plants): the first free y over the land, the pond's and the lava pool's floor.
	 */
	public static Integer baseHeight(int x, int z) {
		for (Region r : REGIONS) {
			if (r.has(x, z)) {
				return groundTop(r, x, z);
			}
		}
		return null;
	}

	/**
	 * `-Porbital.test.genms=N`: each chunk of test land takes N ms more to build (the worker waits that long), as real world generation
	 * does, so a strike fired at land not generated meets it late as it would in a real world (LandFirstTests). 0: as fast as it builds.
	 */
	private static final long GEN_MS = Long.getLong("orbital.test.genms", 0L);

	/** Build this chunk as the test land if a test has asked for land here; false if not (then it is an ordinary flat chunk). */
	public static boolean fill(ChunkAccess chunk) {
		int chx = chunk.getPos().x(), chz = chunk.getPos().z();
		Region r = regionOf(chx, chz);
		if (r == null) {
			return false;
		}
		if (GEN_MS > 0) {
			try {
				Thread.sleep(GEN_MS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}
		Heightmap oceanFloor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
		Heightmap worldSurface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		int minY = chunk.getMinY();
		for (int lx = 0; lx < 16; lx++) {
			for (int lz = 0; lz < 16; lz++) {
				int x = chx * 16 + lx, z = chz * 16 + lz;
				int top = groundTop(r, x, z);
				double pd = pondD(r, x, z), ld = lavaD(r, x, z);
				boolean shore = pd < POND_R + 2.5;
				for (int y = minY; y < top; y++) {
					BlockState s;
					if (y == minY) {
						s = BEDROCK;
					} else if (y >= top - 1) {
						s = shore && top <= WATER + 2 ? (pd < POND_R ? GRAVEL : SAND) : GRASS;
						if (ld < LAVA_R + 3 && top <= WATER + 1) {
							s = STONE;
						}
					} else if (y >= top - 4) {
						s = DIRT;
					} else if (y < 0) {
						s = DEEPSLATE;
					} else {
						s = STONE;
					}
					chunk.setBlockState(p.set(lx, y, lz), s);
					oceanFloor.update(lx, y, lz, s);
					worldSurface.update(lx, y, lz, s);
				}
				BlockState fluid = (pd < POND_R + 4 && top <= WATER) ? WATER_B : (ld < LAVA_R + 3 && top <= WATER) ? LAVA : null;
				if (fluid != null) {
					for (int y = top; y <= WATER; y++) {
						chunk.setBlockState(p.set(lx, y, lz), fluid);
						worldSurface.update(lx, y, lz, fluid);
					}
				} else if (top >= BASE - 3 && chunk.getBlockState(p.set(lx, top - 1, lz)).is(Blocks.GRASS_BLOCK) && Math.hypot(x - r.cx, z - r.cz) > 4) {
					double q = rnd(x, z, r.salt + 7);
					BlockState plant = null;
					if (q < 0.10) {
						plant = Blocks.SHORT_GRASS.defaultBlockState();
					} else if (q < 0.125) {
						plant = Blocks.POPPY.defaultBlockState();
					} else if (q < 0.15) {
						plant = Blocks.DANDELION.defaultBlockState();
					} else if (q < 0.18) {
						chunk.setBlockState(p.set(lx, top, lz), Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER));
						chunk.setBlockState(p.set(lx, top + 1, lz), Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
					}
					if (plant != null) {
						chunk.setBlockState(p.set(lx, top, lz), plant);
					}
				}
			}
		}
		// trees: every cell may hold one; the ones reaching into this chunk are built (only their blocks inside it)
		int cx0 = Math.floorDiv(chx * 16 - 4, CELL), cx1 = Math.floorDiv(chx * 16 + 19, CELL);
		int cz0 = Math.floorDiv(chz * 16 - 4, CELL), cz1 = Math.floorDiv(chz * 16 + 19, CELL);
		for (int ci = cx0; ci <= cx1; ci++) {
			for (int cj = cz0; cj <= cz1; cj++) {
				tree(r, chunk, ci, cj, oceanFloor, worldSurface);
			}
		}
		return true;
	}

	/** Where the tree of a cell stands, or null if it has none: {x, z, type (0 oak, 1 spruce), height}. */
	private static int[] treeOf(Region r, int ci, int cj) {
		if (rnd(ci, cj, r.salt + 11) > 0.5) {
			return null;
		}
		int x = ci * CELL + 1 + (int) (rnd(ci, cj, r.salt + 12) * (CELL - 2));
		int z = cj * CELL + 1 + (int) (rnd(ci, cj, r.salt + 13) * (CELL - 2));
		if (!r.has(x, z) || Math.hypot(x - r.cx, z - r.cz) < 5 || pondD(r, x, z) < POND_R + 6 || lavaD(r, x, z) < LAVA_R + 6) {
			return null;
		}
		int type = rnd(ci, cj, r.salt + 14) < 0.5 ? 0 : 1;
		int h = type == 0 ? 4 + (int) (rnd(ci, cj, r.salt + 15) * 3) : 6 + (int) (rnd(ci, cj, r.salt + 15) * 4);
		return new int[] {x, z, type, h};
	}

	private static void tree(Region r, ChunkAccess chunk, int ci, int cj, Heightmap oceanFloor, Heightmap worldSurface) {
		int[] t = treeOf(r, ci, cj);
		if (t == null) {
			return;
		}
		int x = t[0], z = t[1], type = t[2], h = t[3];
		int g = groundTop(r, x, z);
		if (g < WATER + 2) {
			return;
		}
		BlockState log = (type == 0 ? Blocks.OAK_LOG : Blocks.SPRUCE_LOG).defaultBlockState();
		BlockState leafBase = (type == 0 ? Blocks.OAK_LEAVES : Blocks.SPRUCE_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT, false);
		for (int y = g; y < g + h; y++) {
			put(chunk, x, y, z, log, false, oceanFloor, worldSurface);
		}
		int top = g + h - 1;
		if (type == 0) {
			for (int y = top - 2; y <= top + 1; y++) {
				int rad = y <= top - 1 ? 2 : 1;
				for (int dx = -rad; dx <= rad; dx++) {
					for (int dz = -rad; dz <= rad; dz++) {
						boolean corner = Math.abs(dx) == rad && Math.abs(dz) == rad;
						if (y == top + 1 && Math.abs(dx) + Math.abs(dz) > 1 || corner && (rad == 2 && rnd(x + dx, z + dz, y) < 0.5 || rad == 1 && y == top)) {
							continue;
						}
						put(chunk, x + dx, y, z + dz, leaf(leafBase, dx, dz, y, g, top), true, oceanFloor, worldSurface);
					}
				}
			}
		} else {
			for (int y = g + 2; y <= top + 1; y++) {
				int rad = y >= top ? 0 : Math.min(3, 1 + (top - y) / 2);
				for (int dx = -rad; dx <= rad; dx++) {
					for (int dz = -rad; dz <= rad; dz++) {
						if (rad > 1 && Math.abs(dx) + Math.abs(dz) > rad + 1) {
							continue;
						}
						put(chunk, x + dx, y, z + dz, leaf(leafBase, dx, dz, y, g, top), true, oceanFloor, worldSurface);
					}
				}
			}
		}
	}

	/** A leaf as natural leaves are: not persistent, its distance to the trunk (a log is 0) counted as the game does, about. */
	private static BlockState leaf(BlockState base, int dx, int dz, int y, int g, int top) {
		int dv = y >= g && y <= top ? 0 : Math.min(Math.abs(y - g), Math.abs(y - top));
		int d = Math.max(1, Math.min(7, Math.abs(dx) + Math.abs(dz) + dv));
		return base.setValue(LeavesBlock.DISTANCE, d);
	}

	/** One block of a tree, if it lies in this chunk (a leaf only into air or a plant, never over a log). */
	private static void put(ChunkAccess chunk, int x, int y, int z, BlockState s, boolean leaf, Heightmap oceanFloor, Heightmap worldSurface) {
		int lx = x - chunk.getPos().x() * 16, lz = z - chunk.getPos().z() * 16;
		if (lx < 0 || lx > 15 || lz < 0 || lz > 15) {
			return;
		}
		BlockPos pos = new BlockPos(lx, y, lz);
		BlockState old = chunk.getBlockState(pos);
		if (leaf ? !(old.isAir() || old.is(Blocks.SHORT_GRASS) || old.is(Blocks.TALL_GRASS) || old.is(Blocks.POPPY) || old.is(Blocks.DANDELION))
				: old.is(Blocks.WATER)) {
			return;
		}
		chunk.setBlockState(pos, s);
		oceanFloor.update(lx, y, lz, s);
		worldSurface.update(lx, y, lz, s);
	}
}
