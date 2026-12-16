package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.world.Columns;
import java.util.HashMap;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** The pieces of {@link OrStand} that the golden test (the plan's whole stand) leaves to chance: the packed spot, the table of ploughed columns, a read taken in. */
class OrStandTest {
	@Test
	void aPackedSpotKeepsEveryFieldIncludingNegativeHeights() {
		for (int ground : new int[] {-400, -1, 0, 1, 63, 400}) {
			for (int top : new int[] {-400, -2, 0, 9, 400}) {
				long s = OrStand.Spot.pack(ground, top, OrDebris.ROCK, OrStand.WATER, 2, true);
				assertEquals(ground, OrStand.Spot.ground(s));
				assertEquals(top, OrStand.Spot.top(s));
				assertEquals(OrDebris.ROCK, OrStand.Spot.mat(s));
				assertEquals(OrStand.WATER, OrStand.Spot.over(s));
				assertEquals(2, OrStand.Spot.wood(s));
				assertTrue(OrStand.Spot.pit(s));
				assertTrue(OrStand.Spot.has(s));
				assertFalse(OrStand.Spot.pit(OrStand.Spot.pack(ground, top, 0, 0, 0, false)));
			}
		}
		assertFalse(OrStand.Spot.has(OrStand.Spot.NONE));
	}

	@Test
	void aPloughedColumnLosesItsTreeOnceNothingIsLeftOverTheGround() {
		long tree = OrStand.Spot.pack(10, 18, OrDebris.SOIL, OrStand.TREE, 1, false);
		long cut = OrStand.Spot.cutTo(tree, 14);
		assertEquals(10, OrStand.Spot.ground(cut));
		assertEquals(14, OrStand.Spot.top(cut));
		assertEquals(OrStand.TREE, OrStand.Spot.over(cut));
		cut = OrStand.Spot.cutTo(tree, 8);
		assertEquals(8, OrStand.Spot.ground(cut));
		assertEquals(8, OrStand.Spot.top(cut));
		assertEquals(OrStand.BARE, OrStand.Spot.over(cut), "top <= ground: nothing stands");
		assertEquals(1, OrStand.Spot.wood(cut), "(the wood is left, as in the Rust)");
	}

	@Test
	void theTableOfPloughedColumnsAnswersAsAMapDoes() {
		OrStand.Cut cut = new OrStand.Cut();
		HashMap<Long, Integer> map = new HashMap<>();
		Random rnd = new Random(7);
		for (int i = 0; i < 20_000; i++) {
			int x = rnd.nextInt(400) - 200, z = rnd.nextInt(400) - 200, to = rnd.nextInt(200) - 100;
			cut.put(x, z, to);
			map.put(((long) x << 32) | (z & 0xFFFFFFFFL), to);
		}
		assertEquals(map.size(), cut.size());
		for (int x = -210; x < 210; x++) {
			for (int z = -210; z < 210; z += 3) {
				Integer want = map.get(((long) x << 32) | (z & 0xFFFFFFFFL));
				assertEquals(want == null ? OrStand.Cut.ABSENT : want, cut.get(x, z));
			}
		}
	}

	/** A one-column answer: `blocks` from the bottom, palette 0 air, 1 oak_log, 2 oak_leaves, 3 water, 4 grass_block, 5 stone, 6 short_grass. */
	private static Columns.Answer answer(int top, short... blocks) {
		return new Columns.Answer(new int[] {0, 0}, List.of("minecraft:air", "minecraft:oak_log", "minecraft:oak_leaves", "minecraft:water", "minecraft:grass_block",
				"minecraft:stone", "minecraft:short_grass"), new int[] {top}, blocks, blocks.length, blocks.length);
	}

	private static int[] kinds() {
		List<String> p = List.of("minecraft:air", "minecraft:oak_log", "minecraft:oak_leaves", "minecraft:water", "minecraft:grass_block", "minecraft:stone", "minecraft:short_grass");
		int[] out = new int[p.size()];
		for (int i = 0; i < out.length; i++) {
			OrDebris.Kind k = OrDebris.kindOf(p.get(i));
			out[i] = k.kind() | k.what() << 8;
		}
		return out;
	}

	@Test
	void aReadTakenInFindsTheGroundTheTreeAndTheWater() {
		OrGeo g = OrGeo.of(new int[] {10, 64, -3}, new double[] {10.5, 66.0, 300.0}, 37.0f, true);
		OrStand stand = new OrStand(141);
		// (the world top 6 over the origin's y: the first block read is 10 under it, at -4)
		int top = g.origin[1] + 6;
		// a tree: stone, stone, grass, a trunk of 3, leaves of 2, air above
		stand.take(g, 0, 0, top, answer(top, (short) 5, (short) 5, (short) 4, (short) 1, (short) 1, (short) 1, (short) 2, (short) 2, (short) 0, (short) 0), 0, kinds());
		long s = stand.near(0, 0);
		// (the grass is block 2: ground = -4 + 2 + 1 = -1)
		assertEquals(-1, OrStand.Spot.ground(s));
		assertEquals(OrStand.TREE, OrStand.Spot.over(s));
		assertEquals(0, OrStand.Spot.wood(s));
		assertEquals(-4 + 7 + 1, OrStand.Spot.top(s), "the highest leaf block +1");
		assertEquals(OrDebris.SOIL, OrStand.Spot.mat(s));
		// water over sand (stone here): the water's top is the top
		stand.take(g, 3, 0, top, answer(top, (short) 5, (short) 5, (short) 5, (short) 5, (short) 5, (short) 5, (short) 5, (short) 3, (short) 3, (short) 3), 0, kinds());
		s = stand.near(3, 0);
		assertEquals(OrDebris.ROCKY, OrStand.Spot.mat(s));
		assertEquals(OrStand.WATER, OrStand.Spot.over(s));
		assertEquals(-4 + 6 + 1, OrStand.Spot.ground(s), "the stone is block 6");
		assertEquals(-4 + 10, OrStand.Spot.top(s), "the water's top block + 1");
		// a crown with no ground in the read: the ground is the first block read
		stand.take(g, 6, 0, top, answer(top, (short) 2, (short) 2, (short) 2, (short) 2, (short) 0, (short) 0, (short) 0, (short) 0, (short) 0, (short) 0), 0, kinds());
		s = stand.near(6, 0);
		assertEquals(-4, OrStand.Spot.ground(s));
		assertEquals(OrStand.TREE, OrStand.Spot.over(s));
		assertEquals(0, OrStand.Spot.top(s), "four leaves up from -4: the top is first + 4");
		// the stand's high squares follow what was taken
		assertTrue(stand.highest(0.0f, 0.0f, 0.0f) >= OrStand.Spot.top(stand.near(0, 0)));
		// and the grid's nearest: (1, 1) is of the column read at (0, 0) as the Rust's `div_euclid` finds it
		assertEquals(stand.near(0, 0), stand.near(1, 1));
	}

	@Test
	void noWorldReadMeansNoStand() {
		OrStand stand = new OrStand(141);
		assertFalse(OrStand.Spot.has(stand.near(0, 0)));
		assertFalse(OrStand.Spot.has(stand.spot(200, 200)));
		assertEquals(OrStand.NOWHERE + 9, stand.reachUp(0, 0), "(the Rust's saturating add on NOWHERE)");
		assertEquals((float) OrStand.NOWHERE, stand.highest(0.0f, 0.0f, 50.0f));
	}
}
