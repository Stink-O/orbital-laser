package dev.orbital.worldeater;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** QUALITY PERFORMANCE's server side: the tiers and the falling blocks' cap (fallgov.rs). */
class WeQualityTest {
	/** fallgov.rs's own test: a tick's cap, the living cap, room made as blocks land. */
	@Test
	void capsATickAndTheLiving() {
		WeQuality.FallGov g = new WeQuality.FallGov();
		int[] l = WeQuality.limits(1, false);
		int made = 0;
		for (int i = 0; i < 20; i++) {
			made += g.allow(1, l) ? 1 : 0;
		}
		assertEquals(6, made);
		for (long t = 2; t < 40; t++) {
			for (int i = 0; i < 20; i++) {
				g.allow(t, l);
			}
		}
		assertEquals(140, g.made);
		long before = g.made;
		for (int i = 0; i < 20; i++) {
			g.allow(1 + WeQuality.LIFE, l);
		}
		assertEquals(6, g.made - before);
		assertTrue(WeQuality.limits(0, true)[0] >= 1 && WeQuality.limits(2, false)[1] > WeQuality.limits(1, false)[1]);
		assertArrayEquals(new int[] {3, 60}, WeQuality.limits(0, false));
		assertArrayEquals(new int[] {2, 30}, WeQuality.limits(0, true));
	}

	@Test
	void tiers() {
		assertEquals(2, WeQuality.tierOf(true, false));
		assertEquals(2, WeQuality.tierOf(true, true));
		assertEquals(1, WeQuality.tierOf(false, false));
		assertEquals(0, WeQuality.tierOf(false, true));
		assertTrue(WeQuality.isFalling("execute at @s run summon minecraft:falling_block ~ ~ ~ {}"));
		assertFalse(WeQuality.isFalling("summon minecraft:item ~ ~ ~"));
	}
}
