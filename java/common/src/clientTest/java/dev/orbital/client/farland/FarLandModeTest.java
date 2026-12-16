package dev.orbital.client.farland;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * FAR LAND's modes (FarLand.Mode): OFF, ON, AUTO (the default: under strikes, only without Distant Horizons or Voxy) and ALWAYS (all
 * the time, following the player, again only without them: beside them it acts as AUTO): the words that name them, what is kept
 * between sessions (`farland=`), and what each wants with and without a far-terrain mod.
 */
class FarLandModeTest {
	@Test
	void theWordsParse() {
		assertEquals(FarLand.Mode.ALWAYS, FarLand.parse("always"));
		assertEquals(FarLand.Mode.ALWAYS, FarLand.parse("ALWAYS"));
		assertEquals(FarLand.Mode.AUTO, FarLand.parse("auto"));
		assertEquals(FarLand.Mode.ON, FarLand.parse("on"));
		assertEquals(FarLand.Mode.ON, FarLand.parse("true"));
		assertEquals(FarLand.Mode.OFF, FarLand.parse("off"));
		// (anything else, a line from a newer or older file, a missing one: off, as it always was)
		assertEquals(FarLand.Mode.OFF, FarLand.parse("sometimes"));
		assertEquals(FarLand.Mode.OFF, FarLand.parse(""));
		assertEquals(FarLand.Mode.OFF, FarLand.parse(null));
	}

	@Test
	void everyModeIsKeptAsItsWordAndReadBack() {
		for (FarLand.Mode m : FarLand.Mode.values()) {
			assertEquals(m, FarLand.parse(FarLand.key(m)), m.name());
		}
		assertEquals("always", FarLand.key(FarLand.Mode.ALWAYS));
		assertEquals("auto", FarLand.key(FarLand.Mode.AUTO));
	}

	@Test
	void autoIsStillTheDefault() {
		// (the property unset: what a player who never touched the setting has)
		assertEquals(FarLand.Mode.AUTO, FarLand.parse(System.getProperty("orbital.farland", "auto")));
		assertEquals(FarLand.Mode.AUTO, FarLand.mode);
	}

	@Test
	void whatEachModeWants() {
		// (no far-terrain mod: AUTO under strikes, ALWAYS all the time)
		assertFalse(FarLand.wants(FarLand.Mode.OFF, false));
		assertTrue(FarLand.wants(FarLand.Mode.AUTO, false));
		assertTrue(FarLand.wants(FarLand.Mode.ALWAYS, false));
		assertTrue(FarLand.always(FarLand.Mode.ALWAYS, false));
		assertFalse(FarLand.always(FarLand.Mode.AUTO, false));
		assertFalse(FarLand.always(FarLand.Mode.ON, false));
		assertFalse(FarLand.always(FarLand.Mode.OFF, false));
		// (Distant Horizons or Voxy: ALWAYS is AUTO, which draws none; ON still does, for measuring, and only under strikes)
		assertFalse(FarLand.wants(FarLand.Mode.AUTO, true));
		assertFalse(FarLand.wants(FarLand.Mode.ALWAYS, true));
		assertFalse(FarLand.always(FarLand.Mode.ALWAYS, true));
		assertTrue(FarLand.wants(FarLand.Mode.ON, true));
		assertFalse(FarLand.always(FarLand.Mode.ON, true));
	}
}
