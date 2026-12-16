package dev.orbital.client.farland;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * FarMask: the far land is left out only over the chunks the game has drawn, fades out over a chunk as it comes, and comes back at once
 * where the game's land goes; the square follows the camera and covers the render distance.
 */
class FarMaskTest {
	private static final Set<Long> DRAWN = new HashSet<>();

	private static FarMask.Probe probe() {
		return (cx, cz) -> DRAWN.contains(FarMask.key(cx, cz));
	}

	@Test
	void theSquareCoversTheRenderDistanceAndARingMore() {
		for (int rd = 2; rd <= 48; rd++) {
			int s = FarMask.sideFor(rd);
			assertTrue(s % 2 == 1 && s / 2 >= rd + 1, "rd " + rd);
		}
	}

	@Test
	void onlyDrawnChunksAreCutAndTheyFadeIn() {
		DRAWN.clear();
		DRAWN.add(FarMask.key(0, 0));
		DRAWN.add(FarMask.key(3, -2));
		FarMask m = new FarMask();
		m.update(probe(), 0, 0, 8, 1000);
		m.update(probe(), 0, 0, 8, 1000); // (one not drawn is asked every other update)
		assertTrue(m.changed);
		assertEquals(0f, m.at(0, 0), "just drawn: the far land still there");
		assertEquals(0f, m.at(1, 0), "not drawn: the far land");
		m.update(probe(), 0, 0, 8, 1000 + (long) (FarMask.FADE * 500));
		assertEquals(0.5f, m.at(0, 0), 0.01f, "half way");
		m.update(probe(), 0, 0, 8, 1000 + (long) (FarMask.FADE * 1000));
		assertEquals(1f, m.at(0, 0));
		assertEquals(1f, m.at(3, -2));
		assertEquals(2, m.full());
		m.changed = false;
		m.update(probe(), 0, 0, 8, 5000);
		assertFalse(m.changed, "nothing new: nothing to put on the card");
	}

	@Test
	void aChunkTheGameDropsIsFarLandAtOnceAndFadesAgainWhenBack() {
		DRAWN.clear();
		DRAWN.add(FarMask.key(2, 2));
		FarMask m = new FarMask();
		m.update(probe(), 0, 0, 8, 0);
		m.update(probe(), 0, 0, 8, 0);
		m.update(probe(), 0, 0, 8, 10_000);
		assertEquals(1f, m.at(2, 2));
		DRAWN.clear();
		m.update(probe(), 0, 0, 8, 10_016);
		assertEquals(0f, m.at(2, 2), "gone: no hole left for even a frame");
		DRAWN.add(FarMask.key(2, 2));
		m.update(probe(), 0, 0, 8, 10_032);
		m.update(probe(), 0, 0, 8, 10_032);
		assertEquals(0f, m.at(2, 2), "back: fades in again");
	}

	@Test
	void theSquareFollowsTheCameraAndKeepsTheFades() {
		DRAWN.clear();
		for (int x = -30; x <= 30; x++) {
			for (int z = -30; z <= 30; z++) {
				DRAWN.add(FarMask.key(x, z));
			}
		}
		FarMask m = new FarMask();
		m.update(probe(), 0, 0, 10, 0);
		m.update(probe(), 0, 0, 10, 0);
		m.update(probe(), 0, 0, 10, 5_000);
		assertEquals(1f, m.at(5, 0));
		m.update(probe(), 4, 0, 10, 5_016);
		assertEquals(4 - FarMask.sideFor(10) / 2, m.x0);
		assertEquals(1f, m.at(5, 0), "the same chunk, drawn all along: still cut");
		assertEquals(0f, m.at(16, 0), "newly in the square: fades in");
		// (past the render distance's circle, whatever the game holds there: the far land)
		assertEquals(0f, m.at(4 + 10, 10));
		assertEquals(0f, m.at(-100, 0), "outside the square");
	}

	@Test
	void aDrawnChunkIsAskedInFullOnceInFourUpdatesButAGoneOneAtOnce() {
		boolean[] meshed = {true}, held = {true};
		FarMask.Probe p = new FarMask.Probe() {
			@Override
			public boolean drawn(int cx, int cz) {
				return cx == 1 && cz == 1 && meshed[0] && held[0];
			}

			@Override
			public boolean stillDrawn(int cx, int cz) {
				return cx == 1 && cz == 1 && held[0];
			}
		};
		FarMask m = new FarMask();
		m.update(p, 0, 0, 8, 0);
		m.update(p, 0, 0, 8, 0);
		m.update(p, 0, 0, 8, 5_000);
		assertEquals(1f, m.at(1, 1));
		meshed[0] = false; // (its mesh gone, the chunk still held: found within RECHECK updates)
		int n = 0;
		while (m.at(1, 1) > 0f && n < 10) {
			m.update(p, 0, 0, 8, 5_000 + ++n);
		}
		assertTrue(n <= FarMask.RECHECK, "found in " + n);
		meshed[0] = true;
		m.update(p, 0, 0, 8, 6_000);
		m.update(p, 0, 0, 8, 6_000);
		m.update(p, 0, 0, 8, 9_000);
		assertEquals(1f, m.at(1, 1));
		held[0] = false; // (unloaded: the far land at once)
		m.update(p, 0, 0, 8, 9_001);
		assertEquals(0f, m.at(1, 1));
	}

	@Test
	void aDrawnChunksLowestTopIsKeptAsTheSquareMovesAndAskedRarely() {
		DRAWN.clear();
		DRAWN.add(FarMask.key(1, 1));
		int[] asked = {0};
		FarMask.Probe p = new FarMask.Probe() {
			@Override
			public boolean drawn(int cx, int cz) {
				return DRAWN.contains(FarMask.key(cx, cz));
			}

			@Override
			public float low(int cx, int cz) {
				asked[0]++;
				return 70f;
			}
		};
		FarMask m = new FarMask();
		m.update(p, 0, 0, 8, 0);
		m.update(p, 0, 0, 8, 0);
		m.update(p, 0, 0, 8, 1000);
		int n = (1 - m.z0) * m.side + (1 - m.x0);
		assertEquals(70f, m.low[n], "drawn: its lowest top");
		assertEquals(FarMask.NO_LOW, m.low[0], "not drawn: none");
		asked[0] = 0;
		for (int f = 0; f < 64; f++) {
			m.update(p, 0, 0, 8, 1000);
		}
		assertTrue(asked[0] <= 64 / FarMask.LOW_EVERY + 1, "asked " + asked[0] + " times in 64 updates");
		asked[0] = 0;
		m.update(p, 1, 0, 8, 1000); // (the camera a chunk on: the square moves)
		assertEquals(70f, m.low[(1 - m.z0) * m.side + (1 - m.x0)], "kept as the square moved");
		assertTrue(asked[0] <= 1, "not asked again for the move");
	}
}
