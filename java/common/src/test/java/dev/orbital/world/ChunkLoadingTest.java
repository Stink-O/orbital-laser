package dev.orbital.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The width the game's players' chunk loading is let through at while a strike is on (ChunkLoading). */
class ChunkLoadingTest {
	@Test
	void theGamesOwnWidthStandsWhileNoStrikeIsOn() {
		ChunkLoading.strikes(0);
		assertEquals(4, ChunkLoading.width(4));
	}

	@Test
	void aStrikeWidensItAndOnlyWidensIt() {
		try {
			ChunkLoading.tune(0);
			ChunkLoading.strikes(1);
			assertEquals(ChunkLoading.WIDTH, ChunkLoading.width(4));
			// (a game that already lets more through keeps its own)
			assertEquals(64, ChunkLoading.width(64));
			// (the test hook: a width of the game's own, or a wider one)
			ChunkLoading.tune(4);
			assertEquals(4, ChunkLoading.width(4));
			ChunkLoading.tune(32);
			assertEquals(32, ChunkLoading.width(4));
			// (the strike over: the game's own again)
			ChunkLoading.strikes(0);
			assertEquals(4, ChunkLoading.width(4));
		} finally {
			ChunkLoading.tune(0);
			ChunkLoading.strikes(0);
		}
	}
}
