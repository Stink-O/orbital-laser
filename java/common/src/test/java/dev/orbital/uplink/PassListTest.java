package dev.orbital.uplink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.orbital.Laser;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * The wheel's two pass facts (LaserUi.halfStage, LaserUi.bendsLand: the plate's QUALITY note, this PC's fit, the shader-pack note)
 * are read from passes.txt, the one list the client draws by and tools/build_shader.py builds by (PassList). Until 2026-12-04 they
 * were written by hand in LaserUi and PcFit ("keep in step"), with no test tying them to the passes.
 */
class PassListTest {
	@Test
	void everyLaserOnTheWheelHasARow() {
		for (Laser l : Laser.ALL) {
			assertNotNull(PassList.ofLaser(l.key()), l.key() + " has no row in passes.txt");
		}
		assertNull(PassList.ofLaser("no-such-laser"));
		assertNull(PassList.ofLaser(null));
		assertFalse(PassList.half("no-such-laser"));
		assertNull(PassList.warp("no-such-laser"));
	}

	@Test
	void theWheelsFactsAreTheRows() {
		for (LaserUi u : LaserUi.ALL) {
			PassList.Row r = PassList.ofLaser(u.key());
			assertEquals(r.half(), u.halfStage(), u.key() + ": LaserUi.halfStage against passes.txt's half");
			assertEquals(r.warp() != null, u.bendsLand(), u.key() + ": LaserUi.bendsLand against passes.txt's warp");
			assertEquals(r.half(), PcFit.hasHalfStage(u.key()));
			assertEquals(r.warp() != null, PcFit.bendsLand(u.key()));
		}
	}

	@Test
	void theSameLasersAsTheListsWrittenByHand() {
		// (LaserUi's .half() and .bends() as they were at 5c4b08f6)
		Set<String> half = new TreeSet<>(), bends = new TreeSet<>();
		for (LaserUi u : LaserUi.ALL) {
			if (u.halfStage()) {
				half.add(u.key());
			}
			if (u.bendsLand()) {
				bends.add(u.key());
			}
		}
		assertEquals(new TreeSet<>(Set.of("plasma", "payload", "nuke", "rod", "supercell", "hurricane", "skybreak", "carpetbomb", "convergence",
				"supervolcano", "worldeater", "earthquake", "sixstars", "colossi", "orrery", "naughtylist")), half);
		assertEquals(new TreeSet<>(Set.of("fold", "worldeater", "earthquake", "orrery")), bends);
	}

	@Test
	void theFileParses() {
		assertEquals("strike", PassList.rows().get(0).name(), "passes.txt's first pass (build_shader.py builds `all` in its order)");
		assertEquals("volcano", PassList.ofLaser("supervolcano").name());
		assertEquals("fold", PassList.warp("fold"));
		assertThrows(IllegalStateException.class, () -> PassList.parse("fold fold - -\n"));
	}
}
