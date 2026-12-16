package dev.orbital.test;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** Fast block reads over a rectangle of loaded chunks (straight from the sections), and the column measures the checks use. */
final class Vol {
	final ServerLevel level;
	final int x0, z0, x1, z1; // block rectangle [x0, x1) x [z0, z1)
	final int cx0, cz0, cw, cd;
	final LevelChunk[] chunks;
	final int minY, maxY;
	int unloaded;

	Vol(ServerLevel level, int x0, int z0, int x1, int z1) {
		this.level = level;
		this.x0 = x0;
		this.z0 = z0;
		this.x1 = x1;
		this.z1 = z1;
		cx0 = Math.floorDiv(x0, 16);
		cz0 = Math.floorDiv(z0, 16);
		cw = Math.floorDiv(x1 - 1, 16) - cx0 + 1;
		cd = Math.floorDiv(z1 - 1, 16) - cz0 + 1;
		chunks = new LevelChunk[cw * cd];
		for (int i = 0; i < cw; i++) {
			for (int j = 0; j < cd; j++) {
				LevelChunk c = level.getChunkSource().getChunkNow(cx0 + i, cz0 + j);
				chunks[i + j * cw] = c;
				if (c == null) {
					unloaded++;
				}
			}
		}
		minY = level.getMinY();
		maxY = level.getMaxY();
	}

	LevelChunk chunk(int x, int z) {
		int i = (x >> 4) - cx0, j = (z >> 4) - cz0;
		if (i < 0 || j < 0 || i >= cw || j >= cd) {
			return null;
		}
		return chunks[i + j * cw];
	}

	BlockState get(int x, int y, int z) {
		LevelChunk c = chunk(x, z);
		if (c == null || y < minY || y > maxY) {
			return Blocks.AIR.defaultBlockState();
		}
		return c.getSection(c.getSectionIndex(y)).getBlockState(x & 15, y & 15, z & 15);
	}

	boolean loaded(int x, int z) {
		return chunk(x, z) != null;
	}

	/** One above the highest block that is not air (fluids count), minY if the column is empty. */
	int surface(int x, int z) {
		LevelChunk c = chunk(x, z);
		if (c == null) {
			return minY;
		}
		LevelChunkSection[] secs = c.getSections();
		for (int s = secs.length - 1; s >= 0; s--) {
			LevelChunkSection sec = secs[s];
			if (sec.hasOnlyAir()) {
				continue;
			}
			int base = c.getMinY() + s * 16;
			for (int ly = 15; ly >= 0; ly--) {
				if (!sec.getBlockState(x & 15, ly, z & 15).isAir()) {
					return base + ly + 1;
				}
			}
		}
		return minY;
	}

	/** One above the top of the solid mass standing on the bottom of the world (what blocks motion, unbroken from minY up). */
	int ground(int x, int z) {
		LevelChunk c = chunk(x, z);
		if (c == null) {
			return minY;
		}
		LevelChunkSection[] secs = c.getSections();
		for (int s = 0; s < secs.length; s++) {
			LevelChunkSection sec = secs[s];
			int base = c.getMinY() + s * 16;
			for (int ly = 0; ly < 16; ly++) {
				if (!sec.getBlockState(x & 15, ly, z & 15).isSolid()) {
					return base + ly;
				}
			}
		}
		return maxY + 1;
	}

	int sky(int x, int y, int z) {
		return level.getBrightness(LightLayer.SKY, new BlockPos(x, y, z));
	}
}
