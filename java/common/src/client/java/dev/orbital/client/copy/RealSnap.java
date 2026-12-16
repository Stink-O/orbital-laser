package dev.orbital.client.copy;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;

/**
 * A loaded chunk of the client's own, frozen for a meshing thread (job W2): the blocks of a chunk next to the copy, copied on the render
 * thread as the game's section copies are, so that the meshing of the copy's edge sees the real land beside it (no face where the real
 * chunk stands, the same ambient occlusion across the seam) and no thread reads a palette the game may be changing.
 */
final class RealSnap {
	private final PalettedContainer<BlockState>[] states;
	private final int minSection;

	@SuppressWarnings("unchecked")
	private RealSnap(int n, int minSection) {
		this.states = new PalettedContainer[n];
		this.minSection = minSection;
	}

	static RealSnap of(LevelChunk chunk, int minSection) {
		LevelChunkSection[] s = chunk.getSections();
		RealSnap r = new RealSnap(s.length, minSection);
		for (int i = 0; i < s.length; i++) {
			r.states[i] = s[i].hasOnlyAir() ? null : s[i].getStates().copy();
		}
		return r;
	}

	BlockState state(int x, int y, int z) {
		int i = (y >> 4) - minSection;
		if (i < 0 || i >= states.length || states[i] == null) {
			return Blocks.AIR.defaultBlockState();
		}
		return states[i].get(x & 15, y & 15, z & 15);
	}
}
