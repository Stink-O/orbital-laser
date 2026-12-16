package dev.orbital.client.warp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Distant Horizons' fade left out while an Orrery is up (ORRERY job Q1): with no strike on, the mod leaves its fade alone (the hooks of
 * {@code mixin/warp/DhFadeMixin} cancel nothing), {@code keep} always leaves it, {@code off} always cancels it. The mixin's hooks in a real client, and
 * that the machine is whole with it, by tools/ctest.sh ordh (check=1).
 */
class DhFadeTest {
	private final String was = DhFade.mode;

	@AfterEach
	void restore() {
		DhFade.mode = was;
	}

	@Test
	void withNoStrikeItsFadeIsLeftAlone() {
		DhFade.mode = "auto";
		long before = DhFade.left();
		assertFalse(DhFade.suppress(), "no Orrery up: the fade is Distant Horizons' own");
		assertEquals(before, DhFade.left());
	}

	@Test
	void keepAlwaysLeavesItAndOffAlwaysCancelsIt() {
		DhFade.mode = "keep";
		assertFalse(DhFade.suppress());
		DhFade.mode = "off";
		long before = DhFade.left();
		assertTrue(DhFade.suppress());
		assertEquals(before + 1, DhFade.left());
	}
}
