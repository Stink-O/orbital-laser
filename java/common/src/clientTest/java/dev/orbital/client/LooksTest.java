package dev.orbital.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Laser;
import dev.orbital.client.fx.Look;
import dev.orbital.client.fx.Looks;
import dev.orbital.uplink.PassList;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * Every laser has one look (client/fx/Looks) and one row in passes.txt, and the facts a look holds agree with each other and with the
 * pass it names. A new laser with no entry, or an entry that says something its pass can't do (wait for a path in a table it does not
 * read, write words into no table), fails here rather than drawing wrong in the game.
 */
class LooksTest {
	@Test
	void everyLaserHasOneLookAndOneRow() {
		Set<String> keys = new TreeSet<>();
		for (Laser l : Laser.ALL) {
			Look look = Looks.of(l.index());
			assertNotNull(look, l.key() + " has no entry in client/fx/Looks.entries()");
			assertEquals(l, look.laser(), "Looks.of(" + l.index() + ") is another laser's look");
			assertEquals(look, Looks.byKey(l.key()));
			keys.add(l.key());
		}
		assertEquals(Laser.ALL.size(), Looks.all().size(), "Looks has an entry for something that is no laser of Laser.ALL");
		Set<String> rowed = new TreeSet<>();
		for (PassList.Row r : Looks.passes()) {
			for (String k : r.lasers()) {
				assertTrue(Laser.byKey(k) != null, "passes.txt row " + r.name() + " names " + k + ", which is no laser");
				assertTrue(rowed.add(k), "passes.txt names " + k + " in two rows");
			}
		}
		assertEquals(keys, rowed, "the lasers passes.txt names against Laser.ALL");
		assertNull(Looks.of(-1));
		assertEquals("strike", Looks.passOf(-1));
	}

	@Test
	void passNamesHaveNoUnderscore() {
		// (safe/Marker.passOf and ShaderWarmup's stage names cut a program's name at the first underscore to find its pass)
		for (PassList.Row r : Looks.passes()) {
			assertFalse(r.name().contains("_"), "pass " + r.name() + " has an underscore");
		}
	}

	@Test
	void eachLookAgreesWithItsPass() {
		for (Look l : Looks.all()) {
			String k = l.key();
			// (a pass that waits for its path's first sample reads that from word 0 of its table, and is a smoke pass with a half stage)
			if (l.waitsForPath()) {
				assertTrue(Looks.readsTable(l.pass()) && Looks.hasHalf(l.pass()), k + " waits for its path but its pass reads no table or has no half stage");
				assertNull(l.oldSwitch(), k + " waits for its path but may be drawn with strike.fsh");
				assertEquals(Look.Params.STOOD, l.params(), k + " waits for its path but its params are not where the player stood");
			}
			// (every smoke pass's params[3] is where the player stood: the dust follows the land to them)
			if (Looks.hasHalf(l.pass())) {
				assertEquals(Look.Params.STOOD, l.params(), k + " has a half-size stage but its params[3] is not where the player stood");
			}
			// (the flags go in params[15], which only STOOD params carry)
			if (l.impactFlags() || l.terrainFlag()) {
				assertEquals(Look.Params.STOOD, l.params(), k + "'s flags go in params[3].w, which only STOOD carries");
			}
			// (the ship lasers' choices are the Mothership's and the Downfall's)
			boolean ship = l.params() == Look.Params.SHIP || l.params() == Look.Params.SHIP_REACH;
			assertEquals(l.laser().isShip(), ship, k + ": a ship laser's params are its approach, arrival and colour");
			// (words the client writes go into the table its pass reads)
			if (l.writer() != null) {
				assertTrue(Looks.readsTable(l.pass()), k + " writes table words but its pass reads no table");
			}
			if (l.oldSwitch() != null) {
				assertTrue(Set.of("stown", "sttables").contains(l.oldSwitch()), k + " names no measuring switch: " + l.oldSwitch());
			}
			if (l.lite() != null) {
				assertEquals(3, l.lite().length, k + "'s lite files are the half stage, its other side or null, and the join");
				assertEquals(l.lite(), Looks.LITE_FILES.get(l.pass()));
			}
		}
		assertEquals(Look.Warp.FOLD, Looks.byKey("fold").warp());
		assertEquals(Look.Params.FOLD, Looks.byKey("fold").params());
		assertEquals(Look.Warp.EARTHQUAKE, Looks.byKey("earthquake").warp());
		assertEquals(Look.Warp.WORLD_EATER, Looks.byKey("worldeater").warp());
		assertEquals("volcano", Looks.byKey("supervolcano").pass());
	}

	@Test
	void passListParses() {
		Map<String, PassList.Row> rows = Looks.passes().stream().collect(java.util.stream.Collectors.toMap(PassList.Row::name, r -> r));
		assertTrue(rows.get("payload").table() && rows.get("payload").half());
		assertFalse(rows.get("fold").table() || rows.get("fold").half());
		assertTrue(rows.get("strike").lasers().isEmpty());
		assertEquals(java.util.List.of("plasma", "godly"), rows.get("beams").lasers());
		assertEquals("strike", Looks.passes().get(0).name(), "passes.txt's first pass (build_shader.py builds `all` in its order)");
	}

	@Test
	void aBadRowFails() {
		assertThrows(IllegalStateException.class, () -> PassList.parse("fold fold tables - -\n"));
		assertThrows(IllegalStateException.class, () -> PassList.parse("fold fold - -\n"), "a row without its warp column");
		assertThrows(IllegalStateException.class, () -> PassList.parse("fold fold - - fold\nfold x - - -\n"));
		assertThrows(IllegalStateException.class, () -> PassList.parse("fold fold - - bend\n"), "a warp that is none of PassList.WARPS");
		assertEquals("fold", PassList.parse("fold fold - - fold\n").get("fold").warp());
		assertNull(PassList.parse("nuke nuke table half -\n").get("nuke").warp());
	}

	@Test
	void eachWarpIsItsRowsAndEveryWarpHasALaser() {
		// (passes.txt's warp column is the one place a laser's world warp is said: the look's Warp and the wheel's bendsLand read it)
		java.util.Set<Look.Warp> seen = java.util.EnumSet.noneOf(Look.Warp.class);
		for (Look l : Looks.all()) {
			assertEquals(Look.Warp.of(PassList.ofLaser(l.key()).warp()), l.warp(), l.key());
			seen.add(l.warp());
		}
		assertEquals(java.util.EnumSet.allOf(Look.Warp.class), seen, "a Look.Warp no laser drives");
		for (Look.Warp w : Look.Warp.values()) {
			assertTrue(PassList.WARPS.contains(w.column), w + "'s column " + w.column + " is not one PassList reads");
		}
	}
}
