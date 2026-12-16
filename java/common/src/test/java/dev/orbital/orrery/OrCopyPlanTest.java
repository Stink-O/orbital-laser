package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** OrCopyPlan (job W2): which chunks the Orrery's saved copy of the land is made of. */
class OrCopyPlanTest {
	private static final double PX = 1000.5, PZ = -2000.5;

	@Test
	void keysRoundTripWhateverTheSign() {
		for (int x : new int[] {0, 1, -1, 1234567, -1234567}) {
			for (int z : new int[] {0, 7, -7, 1234567, -1234567}) {
				long k = OrCopyPlan.key(x, z);
				assertEquals(x, OrCopyPlan.keyX(k));
				assertEquals(z, OrCopyPlan.keyZ(k));
			}
		}
		assertEquals(net.minecraft.world.level.ChunkPos.pack(-3, 9), OrCopyPlan.key(-3, 9), "the game's own packing, so a key is a ChunkPos.pack");
	}

	@Test
	void theNearestBlockOfAChunkIsMeasuredFromThePoint() {
		assertEquals(0.0, OrCopyPlan.nearest(0, 0, 8.0, 8.0), 1e-9);
		assertEquals(10.0, OrCopyPlan.nearest(0, 0, 26.0, 8.0), 1e-9);
		assertEquals(Math.hypot(4, 3), OrCopyPlan.nearest(0, 0, -4.0, -3.0), 1e-9);
	}

	@Test
	void theInitialSetIsTheDiscsChunksAndTheRingRoundThemNearestFirst() {
		long[] set = OrCopyPlan.initial(PX, PZ);
		Set<Long> seen = new HashSet<>();
		double last = -1;
		int draw = 0;
		for (long k : set) {
			assertTrue(seen.add(k), "no chunk twice");
			int cx = OrCopyPlan.keyX(k), cz = OrCopyPlan.keyZ(k);
			assertTrue(OrCopyPlan.isInitial(cx, cz, PX, PZ));
			double d = Math.hypot(cx * 16.0 + 8.0 - PX, cz * 16.0 + 8.0 - PZ);
			assertTrue(d >= last - 1e-9, "nearest the middle first");
			last = d;
			draw += OrCopyPlan.draws(cx, cz, PX, PZ) ? 1 : 0;
		}
		// the disc of 98 blocks is about 118 chunks; with its room, a bit more, and the ring is a third again
		assertTrue(draw >= 118 && draw <= 175, "draw chunks: " + draw);
		assertTrue(set.length > draw && set.length < draw * 1.6, "chunks in all: " + set.length);
		// every neighbour of a drawn chunk is in the set (what its edge faces, light and tint read)
		for (long k : set) {
			int cx = OrCopyPlan.keyX(k), cz = OrCopyPlan.keyZ(k);
			if (OrCopyPlan.draws(cx, cz, PX, PZ)) {
				for (int dx = -1; dx <= 1; dx++) {
					for (int dz = -1; dz <= 1; dz++) {
						assertTrue(seen.contains(OrCopyPlan.key(cx + dx, cz + dz)), "the ring round " + cx + "," + cz);
					}
				}
			}
		}
	}

	@Test
	void theChunkOfTheTargetAndTheDiscsEdgeAreDrawnAndTheRingIsNot() {
		int tx = (int) Math.floor(PX / 16.0), tz = (int) Math.floor(PZ / 16.0);
		assertEquals(OrCopyPlan.F_DRAW, OrCopyPlan.flags(tx, tz, PX, PZ));
		// a chunk 100 blocks east: its nearest block is within 98 + 2 of the middle
		assertTrue(OrCopyPlan.draws(tx + 6, tz, PX, PZ));
		// a chunk 9 over: its nearest block is more than 120 off: not drawn, in the ring of nobody, and past the ext only when far
		assertFalse(OrCopyPlan.draws(tx + 9, tz, PX, PZ));
		assertFalse(OrCopyPlan.isInitial(tx + 9, tz, PX, PZ));
		assertTrue(OrCopyPlan.ext(tx + 9, tz, PX, PZ));
		assertEquals(OrCopyPlan.F_DRAW | OrCopyPlan.F_EXT, OrCopyPlan.flags(tx + 9, tz, PX, PZ), "a chunk beyond the disc is drawn once it has changed");
		assertFalse(OrCopyPlan.covers(tx + 30, tz, PX, PZ));
		// the ring: in the set, not drawn
		int ring = 0;
		for (int dx = -12; dx <= 12; dx++) {
			for (int dz = -12; dz <= 12; dz++) {
				if (OrCopyPlan.isInitial(tx + dx, tz + dz, PX, PZ) && !OrCopyPlan.draws(tx + dx, tz + dz, PX, PZ)) {
					assertEquals(0, OrCopyPlan.flags(tx + dx, tz + dz, PX, PZ), "pad chunks are sent as pad");
					ring++;
				}
			}
		}
		assertTrue(ring > 20, "a ring of pad chunks: " + ring);
	}
}
