package dev.orbital.farland;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The far land's field: its layout (every place covered once, the levels lined up), its packing, its colours. */
class FarFieldTest {
	@Test
	void theLayoutCoversEveryPlaceOnceAtItsFinestLevel() {
		assertEquals(119_808, FarField.samples());
		assertEquals(3072, FarField.reach());
		int[][] o = FarField.order();
		assertEquals(FarField.samples(), o.length);
		// (every 4-block square out to the reach is under exactly one sent cell, of the finest level that reaches it)
		Set<String> seen = new HashSet<>();
		long area = 0;
		for (int[] s : o) {
			int c = FarField.cell(s[0]);
			area += (long) c * c;
			double x = FarField.centre(0, s[0], s[1]), z = FarField.centre(0, s[0], s[2]);
			assertTrue(seen.add(s[0] + " " + x + " " + z));
			// (a coarser level's cell lies wholly outside the finer level's square)
			if (s[0] > 0) {
				int fh = FarField.half(s[0] - 1);
				assertTrue(Math.abs(x) - c / 2.0 >= fh || Math.abs(z) - c / 2.0 >= fh, "cell " + s[0] + "," + s[1] + "," + s[2] + " overlaps the finer level");
			}
		}
		assertEquals(4L * FarField.reach() * FarField.reach(), area);
	}

	@Test
	void theLevelsLineUpWithTheBlocks() {
		for (int k = 0; k < FarField.LEVELS; k++) {
			// (a cell's edges on whole blocks from a middle on the 64-block grid, and level k's edges among level k+1's halves)
			double edge = FarField.centre(64, k, 0) - FarField.cell(k) / 2.0;
			assertEquals(Math.floor(edge), edge);
			assertEquals(64 - FarField.half(k), edge);
		}
		assertEquals(-64, FarField.middle(-0.5));
		assertEquals(128, FarField.middle(190.0));
	}

	@Test
	void samplesPackAndComeBack() {
		byte[] raw = new byte[FarField.samples() * FarField.BYTES];
		for (int n = 0; n < FarField.samples(); n++) {
			if (n % 7 == 0) {
				FarField.none(raw, n);
			} else {
				FarField.put(raw, n, (n % 700) - 64, n * 2654435761L > 0 ? (n * 97) & 0xFFFFFF : 0x123456, n & 15);
			}
		}
		byte[] back = FarField.inflate(FarField.deflate(raw));
		assertArrayEquals(raw, back);
		assertEquals(FarField.NONE, FarField.height(raw, 0));
		assertEquals(1 - 64, FarField.height(raw, 1));
		assertEquals((97) & 0xFFFFFF, FarField.rgb(raw, 1));
		assertEquals(1, FarField.flags(raw, 1));
		assertNull(FarField.inflate(new byte[] {1, 2, 3}));
		assertNull(FarField.inflate(FarField.deflate(new byte[10])));
	}

	@Test
	void coloursAndTreesByBiome() {
		assertEquals(FarPalette.Top.SAND, FarPalette.topOf("desert"));
		assertEquals(FarPalette.Top.TERRACOTTA, FarPalette.topOf("wooded_badlands"));
		assertEquals(FarPalette.Top.SNOW, FarPalette.topOf("snowy_plains"));
		assertEquals(FarPalette.Top.STONE, FarPalette.topOf("stony_peaks"));
		assertEquals(FarPalette.Top.GRASS, FarPalette.topOf("plains"));
		assertTrue(FarPalette.cover("dark_forest") > 0.9f);
		assertEquals(0f, FarPalette.cover("desert"));
		assertEquals(0x619961, FarPalette.leavesOf("taiga"));
		// (a grey tinted by white is the grey; deeper water darker)
		assertEquals(0x939393, FarPalette.tint(0x939393, 0xFFFFFF, 1f));
		int shallow = FarPalette.water(0x3F76E4, 2), deep = FarPalette.water(0x3F76E4, 40);
		assertTrue((deep & 0xFF) < (shallow & 0xFF));
		float h = FarPalette.hash(10, 20);
		assertTrue(h >= 0f && h < 1f);
		assertEquals(h, FarPalette.hash(10, 20));
	}

	@Test
	void aFieldRoundAnotherMiddleHasTheSamePlacesAndMapsOnto() {
		int[][] o = FarField.order();
		// (the same middle: every sample is its own)
		int[] same = FarField.map(640, -320, 640, -320);
		for (int n = 0; n < o.length; n++) {
			assertEquals(n, same[n]);
		}
		// (a field made 192 and 128 blocks off: where the old has a sample for a new one, it is the very same cell, the same width, in the world)
		int ox = 640, oz = -320, nx = 832, nz = -192;
		int[] from = FarField.map(ox, oz, nx, nz);
		int found = 0;
		for (int n = 0; n < o.length; n++) {
			if (from[n] < 0) {
				continue;
			}
			found++;
			int[] a = o[n], b = o[from[n]];
			assertEquals(a[0], b[0], "the same level");
			assertEquals(FarField.centre(nx, a[0], a[1]), FarField.centre(ox, b[0], b[1]), "x of " + n);
			assertEquals(FarField.centre(nz, a[0], a[2]), FarField.centre(oz, b[0], b[2]), "z of " + n);
		}
		// (a good half of a field that moved 192 by 128 blocks is the old one's, and most of one that moved the threshold's 96: what a walking
		// player's server need not make again)
		assertTrue(found > 0.5 * o.length && found < o.length, "reused " + found + " of " + o.length);
		int step = 0;
		for (int v : FarField.map(ox, oz, ox + 128, oz)) {
			step += v >= 0 ? 1 : 0;
		}
		assertTrue(step > 0.7 * o.length, "reused " + step + " of " + o.length + " after 128 blocks");
		// (a field with a middle off the grid has none in common)
		for (int v : FarField.map(0, 0, 32, 0)) {
			assertEquals(-1, v);
		}
		// (and one beyond the old reach has none)
		for (int v : FarField.map(0, 0, 8192, 0)) {
			assertEquals(-1, v);
		}
	}

	@Test
	void theOldLandIsLaidOnTheNewFieldsCellsWhereBothHaveLand() {
		int[][] o = FarField.order();
		byte[] old = new byte[FarField.samples() * FarField.BYTES], now = new byte[old.length];
		for (int n = 0; n < o.length; n++) {
			FarField.put(old, n, 100 + n % 50, 0x112233, 0);
			FarField.put(now, n, 10, 0x445566, 0);
		}
		int[] from = FarField.map(0, 0, 64, 0);
		assertTrue(from[7] >= 0);
		FarField.none(now, 5); // (new has none here: stays none)
		FarField.none(old, from[7]); // (old has none where new's 7 comes from: the new one's own)
		byte[] out = FarField.carry(old, 0, 0, now, 64, 0);
		int laid = 0;
		for (int n = 0; n < o.length; n++) {
			if (n == 5) {
				assertEquals(FarField.NONE, FarField.height(out, n));
			} else if (from[n] >= 0 && FarField.height(old, from[n]) != FarField.NONE) {
				assertEquals(FarField.height(old, from[n]), FarField.height(out, n), "n " + n);
				assertEquals(0x112233, FarField.rgb(out, n));
				laid++;
			} else {
				assertEquals(10, FarField.height(out, n), "n " + n + " is the new field's own");
				assertEquals(0x445566, FarField.rgb(out, n));
			}
		}
		assertTrue(laid > 0.8 * o.length, "a field one cell of the grid over is nearly all the old one's: " + laid);
		assertEquals(10, FarField.height(now, 12), "neither field changed");
		// (middles off the grid: the new field as it is)
		assertArrayEquals(now, FarField.carry(old, 0, 0, now, 5, 0));
	}

	@Test
	void aCellsHeightIsItsThirdHighestColumn() {
		// (16 columns read: a statue on 3 of them keeps its height, a spire on 2 does not)
		int[] land = new int[16];
		java.util.Arrays.fill(land, 64);
		land[13] = land[14] = land[15] = 140;
		assertEquals(140, land[FarField.standsFor(16)]);
		land[13] = 64;
		java.util.Arrays.sort(land);
		assertEquals(64, land[FarField.standsFor(16)]);
		// (few read, a neighbouring chunk not loaded: the median)
		assertEquals(2, FarField.standsFor(5));
		assertEquals(0, FarField.standsFor(1));
		assertEquals(5, FarField.standsFor(8));
	}
}
