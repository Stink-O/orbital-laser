package dev.orbital.supervolcano;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;

/**
 * VmBalls against the card: vmballs-gpu.bin.gz holds where the pass's original code (naga's GLSL of volcano_mount.wgsl, the committed
 * volcano_join.fsh's vm_set, vm_hgt, vm_w and vm_rock_at, drawn on the RTX 4070 SUPER by tools/vm_ref.py) put the Supervolcano's shards,
 * fountains and boulders at 67 clocks (6 s to 19.2 s: the cracks, the rise, the eruption, the white-out), for the table the game dumped
 * in the played test world. Every object the original's loop reaches and does not pass over before its ray test must lie, with all the reach that
 * test gives it, in the ball of a group whose objects include it and in its kind's ball: then a ray that misses those balls would have
 * found nothing of it. (A boulder's dust is held out to DUST_K of its widest widths: what lies past adds under 1e-7.) The shards are
 * bounded only while they stand; once thrown every one is looked at (the kind's radius under 0).
 */
class VmBallsTest {
	static final int LO = 65536, HI = 69036, W = 56 + 44 + 4 * 40;
	double worst = Double.MAX_VALUE;
	String worstAt = "";

	/** Ball (x, y, z, r) of word k in w holds the ball (c, r). */
	void holds(int[] w, int k, float cx, float cy, float cz, double r, String what) {
		double dx = cx - VmBalls.f(w, k), dy = cy - VmBalls.f(w, k + 1), dz = cz - VmBalls.f(w, k + 2);
		double slack = VmBalls.f(w, k + 3) - (Math.sqrt(dx * dx + dy * dy + dz * dz) + r);
		if (slack < worst) {
			worst = slack;
			worstAt = what;
		}
		assertTrue(slack >= 0.0, what + " is not in its ball (by " + -slack + " blocks)");
	}

	/** Object i of kind k is in its kind's ball and in a group's that holds it, with its reach r round c. */
	void covered(int[] w, int k, int i, float cx, float cy, float cz, double r, String what) {
		holds(w, k, cx, cy, cz, r, what + " (its kind's ball)");
		for (int g = 0; g < VmBalls.NG; g++) {
			int at = k + 4 + 6 * g;
			long mask = ((long) w[at + 5] << 32) | (w[at + 4] & 0xffffffffL);
			if ((mask >>> i & 1L) != 0) {
				holds(w, at, cx, cy, cz, r, what + " (group " + g + ")");
				return;
			}
		}
		throw new AssertionError(what + " is in no group");
	}

	@Test
	void everyObjectTheLoopsReachIsInItsBalls() throws Exception {
		byte[] all;
		try (InputStream in = VmBallsTest.class.getResourceAsStream("vmballs-gpu.bin.gz")) {
			// (made on the card by tools/vm_ref.py; until it is, nothing to hold VmBalls to)
			assumeTrue(in != null, "vmballs-gpu.bin.gz not made yet (tools/vm_ref.py, on the card)");
			all = new GZIPInputStream(in).readAllBytes();
		}
		ByteBuffer b = ByteBuffer.wrap(all).order(ByteOrder.LITTLE_ENDIAN);
		assertEquals(0x4c424d56, b.getInt(), "magic VMBL");
		int[] table = new int[HI];
		for (int i = LO; i < HI; i++) {
			table[i] = b.getInt();
		}
		int rows = b.getInt();
		int shards = 0, founts = 0, boulds = 0, thrown = 0;
		for (int y = 0; y < rows; y++) {
			float t = b.getFloat();
			float[] c = new float[W * 4];
			for (int q = 0; q < c.length; q++) {
				c[q] = b.getFloat();
			}
			int[] w = VmBalls.write(table.clone(), t);
			assertEquals(VmBalls.MARK, w[VmBalls.VMB]);
			if (t > VmBalls.SHARDS_UNTIL) {
				assertTrue(VmBalls.f(w, VmBalls.SH + 3) < 0.0f, "the shards once thrown are all looked at");
				thrown++;
			}
			for (int i = 0; i < 56; i++) {
				int o = 4 * i;
				if (c[o + 3] < -1.5f) {
					break;
				}
				if (t <= VmBalls.SHARDS_UNTIL) {
					covered(w, VmBalls.SH, i, c[o], c[o + 1], c[o + 2], c[o + 3], "shard " + i + " at " + t);
					shards++;
				}
			}
			for (int i = 0; i < 44; i++) {
				int o = 4 * (56 + i);
				if (c[o + 3] < -1.5f) {
					break;
				}
				if (c[o + 3] < 0.0f) {
					continue;
				}
				float h = c[o + 3];
				float hw = 0.9f * h + 6.0f, hh = 0.5f * (1.15f * h + 6.0f);
				covered(w, VmBalls.FO, i, c[o], c[o + 1] + 0.5f * (1.15f * h - 6.0f), c[o + 2], Math.sqrt(hw * hw + hh * hh), "fountain " + i + " at " + t);
				founts++;
			}
			for (int i = 0; i < 40; i++) {
				int o = 4 * (100 + 4 * i);
				if (c[o + 3] < 0.0f) {
					continue;
				}
				float size = c[o + 3];
				double dust = VmBalls.DUST_K * (2.2 * size + 6.0);
				for (int p = 0; p < 3; p++) {
					covered(w, VmBalls.BO, i, c[o + 4 * p], c[o + 4 * p + 1], c[o + 4 * p + 2], dust, "boulder " + i + "'s dust point " + p + " at " + t);
				}
				covered(w, VmBalls.BO, i, c[o + 12], c[o + 13], c[o + 14], 1.21 * size, "boulder " + i + " at " + t);
				boulds++;
			}
		}
		System.out.println("VmBallsTest: " + rows + " clocks, " + shards + " shards, " + founts + " fountains, " + boulds + " boulders in their balls ("
				+ thrown + " clocks with the shards thrown); least room " + worst + " blocks (" + worstAt + ")");
		assertTrue(shards > 500 && founts > 300 && boulds > 300, "the clocks cover the mount's objects");
	}
}
