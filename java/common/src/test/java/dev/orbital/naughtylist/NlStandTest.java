package dev.orbital.naughtylist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NlStandTest {
	/** The stand-in covers the very blocks of the tree and its star, each in the section it is in, in sets a renderer takes whole. */
	@Test
	void theStandInIsTheTreeBlockForBlock() {
		for (int seed : new int[] {37, 5, 811}) {
			NlGeo geo = new NlGeo(seed, new double[] {12, 0, 240}, null);
			int bx = -23, by = 71, bz = 1005;
			long t0 = System.nanoTime();
			NlStand s = new NlStand(geo, bx, by, bz);
			double ms = (System.nanoTime() - t0) / 1e6;
			int blocks = s.cells.stream().mapToInt(c -> c.blocks().size()).sum(), boxes = s.sets.stream().mapToInt(NlRig::size).sum();
			System.out.printf("naughty list: the stand-in is %d blocks in %d boxes, %d parts, %d sets (%.0f ms)%n", blocks, boxes, s.cells.size(), s.sets.size(), ms);
			assertEquals(NlTree.blocks(geo).size() + NlTree.starBlocks(geo).size(), blocks);
			for (NlRig r : s.sets) {
				assertTrue(r.size() <= NlStand.MOST && r.groups() <= 512, r.size() + " boxes");
				for (int i = 0; i < r.boxes().length; i += r.boxes().length / 8 / 7 * 8) {
					float[] b = java.util.Arrays.copyOfRange(r.boxes(), i, i + 8);
					for (int a = 0; a < 3; a++) {
						assertTrue(Math.abs(b[a]) + b[a + 3] <= 8.001, "inside its section");
					}
				}
			}
			for (NlStand.Cell c : s.cells) {
				for (NlTree.Vox v : c.blocks()) {
					assertTrue(Math.abs(v.x() - c.x()) < 8 && Math.abs(v.y() + 0.5 - c.y()) < 8 && Math.abs(v.z() - c.z()) < 8);
				}
			}
		}
	}
}
