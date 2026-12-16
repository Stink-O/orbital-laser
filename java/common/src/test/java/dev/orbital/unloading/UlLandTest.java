package dev.orbital.unloading;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.sinkhole.ShMats;
import org.junit.jupiter.api.Test;

/** The falling land's table (strike/ul_land.rs's tests that need no world). */
class UlLandTest {
	/** A column as the pass reads it back: its top, its ground's top, the two materials, the crown's thickness, the trunk. */
	private static int[] read(int w) {
		int top = (w & 511) - 64;
		return new int[] {top, top - ((w >>> 9) & 31), (w >>> 14) & 63, (w >>> 20) & 63, (w >>> 26) & 7, (w >>> 29) & 1};
	}

	private static int[] col(int base, String... names) {
		ShMats.Mat[] mats = new ShMats.Mat[names.length];
		int[] stack = new int[names.length];
		for (int i = 0; i < names.length; i++) {
			mats[i] = ShMats.material(names[i]);
			stack[i] = i;
		}
		return read(UlLand.col(stack, base, names.length, mats));
	}

	/** A column's blocks to its word: bare ground, snow on it, a pond, a crown over air, the trunk under it, a tree too tall for what was read. */
	@Test
	void columns() {
		String grass = "minecraft:grass_block", dirt = "minecraft:dirt", stone = "minecraft:stone", air = "minecraft:air";
		String leaves = "minecraft:oak_leaves", log = "minecraft:spruce_log";
		assertArrayEquals(new int[] {70, 70, 1, 1, 0, 0}, col(70, stone, dirt, grass));
		// (a flower on it is nothing; snow lying on it is a block of snow)
		assertArrayEquals(new int[] {70, 70, 1, 1, 0, 0}, col(71, stone, dirt, grass, "minecraft:poppy"));
		assertArrayEquals(new int[] {71, 70, 10, 1, 0, 0}, col(71, stone, dirt, grass, "minecraft:snow"));
		assertArrayEquals(new int[] {63, 61, 25, 21, 0, 0}, col(63, stone, "minecraft:sand", "minecraft:water", "minecraft:water"));
		assertArrayEquals(new int[] {79, 75, 33, 1, 2, 0}, col(80, dirt, grass, air, air, leaves, leaves, "minecraft:snow"));
		assertArrayEquals(new int[] {80, 76, 33, 1, 1, 1}, col(80, dirt, grass, log, log, log, leaves));
		String[] tall = new String[41];
		java.util.Arrays.fill(tall, log);
		tall[40] = leaves;
		assertArrayEquals(new int[] {120, 89, 33, 12, 1, 1}, col(120, tall));
		assertArrayEquals(new int[] {-62, -62, 0, 0, 0, 0}, col(-62, air, air));
	}

	/** The directories say what `ulWhen` says, for every chunk and tile; the last chunk never goes; a real chunk is never back with the terrain on. */
	@Test
	void theDirectoriesAreTheSchedule() {
		for (int seed : new int[] {37, 500}) {
			int[] d = UlLand.dirs(seed, true), off = UlLand.dirs(seed, false);
			for (UlGeo.Chunk c : UlGeo.ulReal(seed)) {
				int o = UlLand.slot(c.i(), c.j()) - 2 - UlLand.ULF_D0;
				assertEquals(c.t(), Float.intBitsToFloat(d[o]));
				assertEquals(1.0e9f, Float.intBitsToFloat(d[o + 1]));
				assertEquals(0, d[o + 2]);
			}
			assertEquals(-1, d[UlLand.slot(0, 0) - 2 - UlLand.ULF_D0], "the last chunk stays");
			int far0 = 0;
			int[] tiles = new int[4];
			for (int j = -140; j < 140; j++) {
				for (int i = -140; i < 140; i++) {
					UlGeo.Tile t = UlGeo.ulTile(i, j, 0);
					UlGeo.When w = UlGeo.ulWhen(i, j, seed);
					int o;
					if (t.l() == 0) {
						o = UlLand.slot(i, j) - 2;
						assertTrue(o >= 0, "every single chunk in the directory");
					} else if (Math.min(t.qi(), t.qj()) < -UlLand.ULF_QN || Math.max(t.qi(), t.qj()) >= UlLand.ULF_QN) {
						continue;
					} else {
						o = UlLand.ULF_DN + (t.l() - 1) * 2048 + ((t.qj() + UlLand.ULF_QN) * 2 * UlLand.ULF_QN + t.qi() + UlLand.ULF_QN) * 2;
					}
					if (i == 0 && j == 0) {
						continue;
					}
					assertEquals(w.out(), Float.intBitsToFloat(off[o - UlLand.ULF_D0]));
					assertEquals(w.back(), Float.intBitsToFloat(off[o + 1 - UlLand.ULF_D0]));
					if (t.l() == 0 && !w.real()) {
						assertEquals(1, d[o + 2 - UlLand.ULF_D0]);
						far0++;
					}
					tiles[t.l()]++;
				}
			}
			assertTrue(far0 > 50 && tiles[1] > 400 && tiles[2] > 1000 && tiles[3] > 10_000);
			assertEquals(-1, d[UlLand.ULF_DN + (UlLand.ULF_QN * 2 * UlLand.ULF_QN + UlLand.ULF_QN) * 2 - UlLand.ULF_D0], "the middle is no level-1 tile");
		}
	}

	/** The materials fit where they are put, each one's stand-in block is that material, and the layout fits the table. */
	@Test
	void theMaterialsAndTheLayout() {
		assertEquals(ShMats.MATS.length, UlLand.TEX.length);
		assertTrue(UlLand.ULF_MAT + 4 * ShMats.MATS.length <= UlLand.ULF_D0 && ShMats.MATS.length <= 64);
		assertEquals(4 * ShMats.MATS.length, UlLand.mats().length);
		for (int m = 0; m < UlLand.TEX.length; m++) {
			if (!UlLand.TEX[m].isEmpty()) {
				assertEquals(m, ShMats.material(UlLand.TEX[m]).m(), UlLand.TEX[m]);
			}
		}
		assertTrue(UlLand.ULF_D0 + 3 * (2 * UlLand.ULF_R0 + 1) * (2 * UlLand.ULF_R0 + 1) <= UlLand.ULF_DN);
		assertTrue(UlLand.ULF_DN + 3 * 8 * UlLand.ULF_QN * UlLand.ULF_QN <= UlLand.ULF_COLS && UlLand.ULF_COLS + 700 * UlLand.ULF_CHUNK < 262_144);
		java.util.List<UlGeo.Chunk> real = UlGeo.ulReal(37);
		int all = UlLand.read(37, real).size();
		assertTrue(all > real.size() + 150 && all < 700, all + " chunks read");
	}
}
