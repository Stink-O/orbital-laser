package dev.orbital.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** A dimension's heights for the plans (Heights): the vanilla three exactly as the Rust's, others from what their level says. */
class HeightsTest {
	@Test
	void theVanillaDimensionsAsTheRust() {
		// (the levels' own: the overworld -64 + 384, the Nether 0 + 256 with its roof at 128, the End 0 + 256)
		assertEquals(Heights.OVERWORLD, Heights.of(-64, 384, 384, false, false));
		assertEquals(Heights.NETHER, Heights.of(0, 256, 128, true, false));
		assertEquals(Heights.END, Heights.of(0, 256, 256, false, true));
		// (strike.rs's bedrock_top and sky_top)
		assertEquals(-59, Heights.OVERWORLD.floor());
		assertEquals(319, Heights.OVERWORLD.sky());
		assertEquals(5, Heights.NETHER.floor());
		assertEquals(122, Heights.NETHER.sky());
		assertEquals(1, Heights.END.floor());
		assertEquals(255, Heights.END.sky());
	}

	@Test
	void anIdNeverNotedIsVanilla() {
		assertEquals(Heights.OVERWORLD, Heights.get("minecraft:overworld"));
		assertEquals(Heights.NETHER, Heights.get("minecraft:the_nether"));
		assertEquals(Heights.END, Heights.get("minecraft:the_end"));
		// (the Rust's way with a dimension it does not know: the End's)
		assertEquals(Heights.END, Heights.get("somemod:never_seen"));
	}

	@Test
	void aModdedOrResizedDimensionGetsItsOwn() {
		try {
			// (a taller overworld, from a datapack: -128 to 447)
			Heights tall = Heights.of(-128, 576, 576, false, false);
			assertEquals(-123, tall.floor());
			assertEquals(447, tall.sky());
			Heights.noteForTest("minecraft:overworld", tall);
			assertEquals(-123, Heights.floor("minecraft:overworld"));
			assertEquals(447, Heights.sky("minecraft:overworld"));
			// (a modded mining dimension 0 to 191, and a cave dimension with a roof at 96)
			Heights.noteForTest("somemod:mining", Heights.of(0, 192, 192, false, false));
			assertEquals(5, Heights.floor("somemod:mining"));
			assertEquals(191, Heights.sky("somemod:mining"));
			Heights cave = Heights.of(-32, 160, 128, true, false);
			assertEquals(-27, cave.floor());
			assertEquals(90, cave.sky());
			// (a world too low for the usual floor and sky keeps them in it)
			Heights low = Heights.of(0, 4, 4, true, false);
			assertEquals(3, low.floor());
			assertEquals(3, low.sky());
		} finally {
			Heights.noteForTest("minecraft:overworld", null);
			Heights.noteForTest("somemod:mining", null);
		}
	}
}
