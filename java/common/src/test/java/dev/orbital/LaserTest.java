package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The lasers as lasers.rs has them: one each, found by key, their sounds named as the mod's sounds.json names them. */
class LaserTest {
	@Test
	void oneOfEach() {
		Set<String> keys = new HashSet<>();
		Set<Integer> index = new HashSet<>();
		for (Laser l : Laser.ALL) {
			assertTrue(keys.add(l.key()), "one " + l.key());
			assertTrue(index.add(l.index()), "one pass number " + l.index());
			assertSame(l, Laser.byKey(l.key()));
			assertTrue(l.lining().length > 0 && l.length() > 0f && l.range() > 0f, l.key());
		}
		assertNull(Laser.byKey("PLASMA"));
		assertNull(Laser.byKey(null));
		assertNull(Laser.byKey(""));
		// (the first five in the Rust's order, the wheel's first page)
		assertEquals(java.util.List.of(Laser.PLASMA, Laser.GODLY, Laser.BLACK_HOLE, Laser.METEOR, Laser.MOTHERSHIP), Laser.ALL.subList(0, 5));
	}

	@Test
	void soundsAreNamedAsTheRusts() {
		assertEquals("orbitallaser:charge", Laser.PLASMA.sound("charge"));
		assertEquals("orbitallaser:crackle", Laser.PLASMA.sound("accent"));
		assertEquals("orbitallaser:collapse", Laser.GODLY.sound("collapse"));
		assertEquals("orbitallaser:godly.accent", Laser.GODLY.sound("accent"));
		assertEquals("orbitallaser:mothership.beam1", Laser.MOTHERSHIP.sound("beam1"));
		assertTrue(Laser.MOTHERSHIP.isShip() && Laser.DOWNFALL.isShip() && !Laser.NUKE.isShip());
	}

	@Test
	void theCraterNumbersAreLasersRs() {
		// (spot checks of the numbers the first plans dig with: lasers.rs's PLASMA and METEOR)
		assertEquals(32, Laser.PLASMA.bowlR());
		assertEquals(16, Laser.PLASMA.bowlD());
		assertEquals(0.35f, Laser.PLASMA.lining()[0].share());
		assertEquals("minecraft:obsidian", Laser.PLASMA.lining()[0].block());
		assertEquals(5, Laser.METEOR.scorch().length);
		assertEquals(new Laser.Bottom(5, 1, 4, "minecraft:lava"), Laser.METEOR.bottom()[1]);
		assertEquals(new Laser.Floor("minecraft:magma_block", 0.25, "minecraft:blackstone"), Laser.METEOR.bowlFloor());
	}
}
