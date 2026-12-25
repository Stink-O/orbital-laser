package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * LaserSpec, the server's one table of how each laser is played: every laser in `Laser.ALL` has exactly one entry, and the
 * entries say what the per-laser checks they replaced said (Strike's `laser.index() == 7`, its `switch (laser.key())` lists, its
 * WEIGHT and SIM_RADIUS tables, Settings.length's World Eater). A laser added to `Laser` without an entry fails here first.
 */
class LaserSpecTest {
	@Test
	void everyLaserHasOneEntry() {
		assertEquals(Laser.ALL.size(), LaserSpec.ALL.size(), "one LaserSpec entry a laser (LaserSpec's static block)");
		for (int i = 0; i < Laser.ALL.size(); i++) {
			Laser l = Laser.ALL.get(i);
			LaserSpec s = LaserSpec.of(l);
			assertNotNull(s, l.key() + " has no LaserSpec entry: add one");
			assertSame(l, s.laser());
			assertSame(s, LaserSpec.ALL.get(i), "LaserSpec.ALL in Laser.ALL's order");
			assertSame(s, LaserSpec.of(l.key()));
			assertTrue(Strike.isPorted(l.key()), l.key());
			assertTrue(s.weight() > 0, l.key() + " weighs nothing");
			assertTrue(s.simRadius() >= -1, l.key());
			assertTrue(s.landRadius() == 0 || s.landRadius() == 2, l.key());
			assertEquals(l.length(), s.length(new Settings.Player()), l.key() + "'s length by default is the laser's own");
		}
		assertNull(LaserSpec.of("nonesuch"));
		assertNull(LaserSpec.of((String) null));
		assertFalse(Strike.isPorted("nonesuch"));
		assertThrows(IllegalStateException.class, () -> LaserSpec.require(null));
	}

	@Test
	void theEntriesSayWhatTheOldChecksSaid() {
		for (Laser l : Laser.ALL) {
			LaserSpec s = LaserSpec.of(l);
			// (Strike.announce: `laser.index() >= 7` sent an empty table first; the Convergence, the Fold, the Earthquake and the Orrery (20, 14, 21, 25)
			// had terrain damage in Net.StrikeFx's arrival; the Crystal Bloom (7) kept its landed clock)
			assertEquals(l.index() >= 7 || l == Laser.PLASMA, s.clearsTable(), l.key());
			assertEquals(l.index() == 20 || l.index() == 14 || l.index() == 21 || l.index() == 25, s.terrainInArrival(), l.key());
			assertEquals(l.index() == 7, s.landedClock(), l.key());
			// (Strike.ownLand's switch)
			int own = switch (l.key()) {
				case "godly", "blackhole" -> 70;
				case "meteor" -> 260;
				default -> 0;
			};
			assertEquals(own, s.ownLand(), l.key());
			// (the Supervolcano's land: load-only at radius 0 whatever -Dorbital.landsim says)
			assertEquals(l == Laser.SUPERVOLCANO, s.simAlways(), l.key());
			assertEquals(l == Laser.SUPERVOLCANO ? 0 : 2, s.landRadius(), l.key());
		}
		// (Strike.SIM_RADIUS as it was)
		assertEquals(List.of(0, -1, -1, 135, -1, -1, 250, 92, 0, 40, 108, 66, -1, 0, 0, 0, 0, 0, 0, 0, 0, -1, -1, -1, 0, -1, 108),
				LaserSpec.ALL.stream().map(LaserSpec::simRadius).toList());
		// (Strike.WEIGHT as it was)
		assertEquals(List.of(961, 100, 100, 1130, 100, 900, 1930, 780, 330, 230, 1220, 900, 340, 470, 2970, 2210, 1370, 510, 900, 6280,
				1500, 1110, 1010, 2610, 841, 361, 1360), LaserSpec.ALL.stream().map(LaserSpec::weight).toList());
	}

	@Test
	void theVariantIsThePlayersChoiceForIt() {
		Settings.Player o = new Settings.Player();
		o.approach = 3;
		o.payloadAlt = true;
		o.foldPattern = 2;
		o.knock = false;
		assertEquals(3, LaserSpec.of(Laser.MOTHERSHIP).variant(o));
		assertEquals(3, LaserSpec.of(Laser.DOWNFALL).variant(o));
		assertEquals(1, LaserSpec.of(Laser.PAYLOAD).variant(o));
		assertEquals(0, LaserSpec.of(Laser.NUKE).variant(o));
		assertEquals(2, LaserSpec.of(Laser.FOLD).variant(o));
		assertEquals(Settings.weOption(o), LaserSpec.of(Laser.WORLD_EATER).variant(o));
		assertEquals(0, LaserSpec.of(Laser.PLASMA).variant(o));
		// (the World Eater's scripted take lasts its own length: Settings.length)
		o.weScripted = true;
		assertEquals(dev.orbital.worldeater.WePlan.weLength(Settings.weOption(o)), Settings.length(Laser.WORLD_EATER, o));
		assertEquals(Laser.NUKE.length(), Settings.length(Laser.NUKE, o));
	}
}
