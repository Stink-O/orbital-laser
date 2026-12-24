package dev.orbital.land;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.world.Columns;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * A column whose water or lava goes deeper than the read (no ground within BELOW of its surface) is kept, the read's bottom its
 * ground (`Land.FLUID_COLS`, the port's own): the Rust left it out, and the craters left it standing as a pillar of the old land
 * with water or lava on its top (the owner, 2026-12-05). A column with nothing at all in its read (the void) is still left out.
 */
class LandFluidColsTest {
	private static final int BELOW = 36, ABOVE = 1, PER = BELOW + ABOVE;

	private static final class TestLand extends Land {
		TestLand() {
			super(8, 1, BELOW, ABOVE, false);
		}
	}

	/** Four columns at x 0..3, z 0, surface 63: deep water, deep lava, a shallow pond on stone, nothing. */
	private static Columns.Answer answer() {
		List<String> palette = List.of("minecraft:air", "minecraft:water", "minecraft:lava", "minecraft:stone");
		int[] xz = {0, 0, 1, 0, 2, 0, 3, 0};
		int[] bases = {63, 63, 63, 63};
		short[] blocks = new short[4 * PER];
		for (int j = 0; j < PER; j++) {
			int y = 63 - BELOW + j;
			boolean under = y < 63;
			blocks[j] = (short) (under ? 1 : 0);
			blocks[PER + j] = (short) (under ? 2 : 0);
			blocks[2 * PER + j] = (short) (!under ? 0 : y < 60 ? 3 : 1);
			blocks[3 * PER + j] = 0;
		}
		return new Columns.Answer(xz, palette, bases, blocks, PER, BELOW);
	}

	@Test
	void deepWaterAndLavaAreKeptWithTheReadsBottomAsTheirGround() {
		assertTrue(Land.FLUID_COLS, "the switch is on by default");
		TestLand land = new TestLand();
		land.takeIn(answer(), 0, 0, 0);
		Land.Column water = land.at(0, 0, 0, 0);
		assertNotNull(water, "deep water kept");
		assertTrue(water.fluid && !water.lava);
		assertEquals(63 - BELOW, water.g, "its ground the read's bottom");
		assertEquals(62, water.wtop);
		assertEquals(62, water.top);
		Land.Column lava = land.at(0, 0, 1, 0);
		assertNotNull(lava, "deep lava kept");
		assertTrue(lava.fluid && lava.lava);
		Land.Column pond = land.at(0, 0, 2, 0);
		assertNotNull(pond);
		assertEquals(59, pond.g, "a pond's own ground as before");
		assertNull(land.at(0, 0, 3, 0), "a column with nothing in its read is left out, as ever");
	}
}
