package dev.orbital.uplink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Laser;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The wheel's laser table (LaserUi): a line for every laser on the wheel, in its order, and every other thing a new laser needs
 * on the wheel (its plate's line, its picture, its icon), so a laser added without them fails here rather than showing a "?"
 * crater or a plain blade. And the rows, notes and costs it gives are the ones the five separate lists gave before it.
 */
class LaserUiTest {
	@Test
	void everyLaserOnTheWheelHasALine() {
		List<String> keys = new ArrayList<>();
		for (Laser l : Laser.ALL) {
			keys.add(l.key());
			assertTrue(LaserUi.known(l.key()), l.key() + " has no line in LaserUi.ALL");
			assertNotEquals("?", Catalog.entry(l.key()).crater(), l.key() + " has no line in Catalog.entry (its plate says ?)");
			assertNotNull(LaserUi.class.getResource("/assets/orbitallaser/textures/gui/uplink/" + l.key() + ".png"), l.key() + " has no plate picture");
			assertNotNull(LaserUi.class.getResource("/assets/orbitallaser/textures/item/" + l.key() + "_icon.png"), l.key() + " has no blade icon");
		}
		List<String> table = new ArrayList<>();
		for (LaserUi u : LaserUi.ALL) {
			table.add(u.key());
		}
		assertEquals(keys, table, "LaserUi.ALL lists the wheel's lasers, in Laser.ALL's order, and nothing else");
	}

	/** Each laser's rows, blast sound, cost, half stage and bent land, as the five lists before LaserUi gave them (c75ab834). */
	@Test
	void theTableGivesWhatTheListsGave() {
		String want = """
				plasma [VERSION, STEER] knocks=false sound=-1 ms=8.4 half=true bends=false
				godly [] knocks=false sound=-1 ms=8.3 half=false bends=false
				blackhole [] knocks=false sound=-1 ms=14.0 half=false bends=false
				meteor [] knocks=false sound=-1 ms=16.4 half=false bends=false
				mothership [APPROACH, ARRIVAL, COLOUR] knocks=false sound=-1 ms=8.9 half=false bends=false
				downfall [APPROACH, ARRIVAL, COLOUR] knocks=false sound=-1 ms=16.2 half=false bends=false
				planetkiller [] knocks=false sound=-1 ms=12.7 half=false bends=false
				crystalbloom [] knocks=false sound=-1 ms=21.8 half=false bends=false
				sinkhole [] knocks=false sound=-1 ms=16.2 half=false bends=false
				payload [SOUND, FOLLOW] knocks=false sound=0 ms=15.4 half=true bends=false
				nuke [SOUND, KNOCK, FOLLOW] knocks=true sound=1 ms=10.4 half=true bends=false
				rod [IMPACT, KNOCK] knocks=true sound=-1 ms=9.2 half=true bends=false
				supercell [KNOCK] knocks=true sound=-1 ms=10.6 half=true bends=false
				hurricane [KNOCK] knocks=true sound=-1 ms=9.9 half=true bends=false
				tsunami [KNOCK] knocks=true sound=-1 ms=11.8 half=false bends=false
				fold [CREASE, KNOCK] knocks=true sound=-1 ms=150.1 half=false bends=true
				skybreak [] knocks=false sound=-1 ms=36.1 half=true bends=false
				carpetbomb [KNOCK] knocks=true sound=-1 ms=9.7 half=true bends=false
				convergence [IMPACT, KNOCK] knocks=true sound=-1 ms=9.7 half=true bends=false
				supervolcano [KNOCK] knocks=true sound=-1 ms=29.3 half=true bends=false
				worldeater [WORM, KNOCK] knocks=true sound=-1 ms=30.8 half=true bends=true
				earthquake [KNOCK] knocks=true sound=-1 ms=10.9 half=true bends=true
				sixstars [FLASH, KNOCK] knocks=true sound=-1 ms=18.9 half=true bends=false
				colossi [FLASH] knocks=false sound=-1 ms=35.4 half=true bends=false
				unloading [KNOCK] knocks=true sound=-1 ms=16.8 half=false bends=false
				orrery [] knocks=false sound=-1 ms=12.9 half=true bends=true
				naughtylist [KNOCK] knocks=true sound=-1 ms=14.0 half=true bends=false
				""";
		StringBuilder got = new StringBuilder();
		for (int i = 0; i < Catalog.lasers().size(); i++) {
			String k = Catalog.lasers().get(i).key();
			got.append(k).append(' ').append(UplinkState.rows(i)).append(" knocks=").append(UplinkState.knocks(k)).append(" sound=").append(Wheel.soundOf(k))
					.append(" ms=").append(PcFit.refMs(k)).append(" half=").append(PcFit.hasHalfStage(k)).append(" bends=").append(PcFit.bendsLand(k)).append('\n');
		}
		assertEquals(want, got.toString());
		// (only the World Eater has a PERFORMANCE tier of its own; the stark ones are the IMPACT FRAMES and FLASHES rows')
		for (LaserUi u : LaserUi.ALL) {
			assertEquals(u.key().equals("worldeater"), u.lite(), u.key());
			assertEquals(List.of("rod", "convergence", "sixstars", "colossi").contains(u.key()), u.stark(), u.key());
		}
	}

	@Test
	void aLaserTheTableDoesNotKnowGetsThePlainDefault() {
		LaserUi d = LaserUi.of("no-such-laser");
		assertFalse(LaserUi.known("no-such-laser"));
		assertEquals(-1, d.sound());
		assertNull(d.own());
		assertFalse(d.knocks() || d.follows() || d.halfStage() || d.lite() || d.bendsLand() || d.stark());
		assertEquals(LaserUi.DEFAULT_MS, d.refMs());
		assertEquals(PcFit.Cost.MEDIUM, PcFit.cost("no-such-laser"));
	}
}
