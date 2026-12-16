package dev.orbital.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

/**
 * Leftovers' table and arithmetic (the sweep itself needs a world: the server game tests run it for every laser). The policy each laser's LaserSpec gives: the lasers whose plans leave pieces in the air by design are kept, and a block packed and
 * sorted comes back whole with each column's blocks together, lowest first (what its edit of air is built from).
 */
class LeftoversTest {
	@Test
	void eachLaserHasItsPolicy() {
		assertEquals(Leftovers.Policy.SWEEP, Leftovers.policyOf("no such laser"));
		for (String key : new String[] {"godly", "blackhole", "convergence"}) {
			assertEquals(Leftovers.Policy.KEEP, Leftovers.policyOf(key), key + " leaves pieces in the air by design");
		}
		assertEquals(Leftovers.Policy.SWEEP, Leftovers.policyOf("nuke"));
		assertEquals(Leftovers.Policy.DIAGONAL, Leftovers.policyOf("colossi"));
		assertEquals(Leftovers.Policy.DIAGONAL, Leftovers.policyOf("skybreak"));
		assertEquals(Leftovers.Policy.DIAGONAL, Leftovers.policyOf("supervolcano"));
		assertEquals(Leftovers.Policy.SWEEP, Leftovers.policyOf("crystalbloom"));
	}

	@Test
	void packedBlocksSortByColumnThenHeight() {
		SplittableRandom rng = new SplittableRandom(3);
		int n = 5000;
		long[] p = new long[n];
		int[][] xyz = new int[n][];
		for (int i = 0; i < n; i++) {
			int x = rng.nextInt(-30_000_000, 30_000_000), y = rng.nextInt(-2048, 2048), z = rng.nextInt(-30_000_000, 30_000_000);
			if (i % 3 == 1) {
				x = xyz[i - 1][0];
				z = xyz[i - 1][2];
			}
			xyz[i] = new int[] {x, y, z};
			p[i] = Leftovers.pack(x, y, z);
			assertEquals(x, Leftovers.unX(p[i]));
			assertEquals(y, Leftovers.unY(p[i]));
			assertEquals(z, Leftovers.unZ(p[i]));
		}
		Arrays.sort(p);
		// (a column's blocks next to each other, lowest first: the edit's runs merge up each column)
		java.util.Set<Long> done = new java.util.HashSet<>();
		long lastCol = Long.MIN_VALUE;
		int lastY = Integer.MIN_VALUE;
		for (long q : p) {
			long c = ((long) Leftovers.unX(q) << 32) | (Leftovers.unZ(q) & 0xffffffffL);
			if (c != lastCol) {
				assertTrue(done.add(c), "a column's blocks all together");
				lastCol = c;
				lastY = Integer.MIN_VALUE;
			}
			assertTrue(Leftovers.unY(q) >= lastY, "lowest first");
			lastY = Leftovers.unY(q);
		}
	}
}
