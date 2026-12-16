package dev.orbital.blackhole;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;

/**
 * BhDebris and MtRocks against the card: strike-gpu.bin.gz holds what the pass's original debris_piece, met_where, met_class, met_dir and
 * the meteors' flicker (naga's GLSL of strike.wgsl, the committed strike.fsh, drawn on the RTX 4070 SUPER by tools/st_ref.py) gave for
 * the Black Hole's 160 pieces at 32 clocks (4.05 s to 17.1 s: before the fire, the fall, the slingshots, the evaporation's throw) and the
 * storm's 72 meteors and the big one's way in (their flicker at the same clocks), in four set-ups: the Black Hole and the Meteor Storm as
 * they were dumped in the played test world, one far from the world's origin with the highest seed, one with a low seed under the sea. The CPU's
 * values must be the card's within float rounding (the card fuses some multiply-adds and its sine, cosine, pow and square root are its
 * own): never a different hash, branch or block.
 * Measured (it prints them): places within 0.032 blocks (a piece thrown 195 blocks out as the hole evaporates; within a few thousandths
 * of a block near it), the way out from the hole within 0.0035 (a piece close to the hole, where a thousandth of a block turns it), the
 * stretch within 4e-5, the fall's radius within 2.3e-4, alive and glow within 1.2e-5; the meteors within 6.3e-5 blocks and 1e-6 s, their
 * kinds the same, their flicker within a few 1e-7.
 */
class BhDebrisTest {
	private static final java.util.Map<String, double[]> WORST = new java.util.TreeMap<>();
	private static final java.util.Map<String, String> WORST_AT = new java.util.HashMap<>();

	private static void near(float cpu, float gpu, double tol, String kind, String what) {
		double d = Math.abs((double) cpu - gpu);
		double[] w = WORST.computeIfAbsent(kind, k -> new double[1]);
		if (d > w[0]) {
			w[0] = d;
			WORST_AT.put(kind, what + ": cpu " + cpu + " card " + gpu);
		}
		if (System.getenv("ST_SURVEY") == null) {
			assertTrue(d <= tol, what + " " + kind + ": cpu " + cpu + " card " + gpu + " (tolerance " + tol + ")");
		}
	}

	@Test
	void theCpusDebrisAndMeteorsAreTheCards() throws Exception {
		byte[] all;
		try (InputStream in = BhDebrisTest.class.getResourceAsStream("strike-gpu.bin.gz")) {
			all = new GZIPInputStream(in).readAllBytes();
		}
		ByteBuffer b = ByteBuffer.wrap(all).order(ByteOrder.LITTLE_ENDIAN);
		assertEquals(0x46525453, b.getInt(), "magic STRF");
		int configs = b.getInt();
		int live = 0, flung = 0, evap = 0;
		String[] names = {"c", "c", "c", "u", "u", "u", "k", "glow", "alive", "r0", "l0", "u", "lag", "r"};
		double[] tol = {0.05, 0.05, 0.05, 5e-3, 5e-3, 5e-3, 2e-3, 1e-3, 1e-3, 1e-3, 1e-6, 1e-4, 1e-5, 1e-2};
		for (int k = 0; k < configs; k++) {
			float tx = b.getFloat(), ty = b.getFloat(), tz = b.getFloat(), wing = b.getFloat(), seed = b.getFloat(), by = b.getFloat();
			int rows = b.getInt();
			for (int y = 0; y < rows; y++) {
				float t = b.getFloat();
				int[] w = BhDebris.write(null, t, tx, ty, tz, wing, seed, by);
				for (int i = 0; i < BhDebris.DEBRIS; i++) {
					float[] card = new float[16];
					for (int q = 0; q < 16; q++) {
						card[q] = b.getFloat();
					}
					if (t <= 4.0f) {
						continue; // (before the fire the pass draws no debris: BhDebris writes none)
					}
					float[] cpu = new float[16];
					for (int q = 0; q < 16; q++) {
						cpu[q] = Float.intBitsToFloat(w[BhDebris.PC_AT + BhDebris.PC_STRIDE * i + q]);
					}
					if (card[8] <= 0.0f && cpu[8] <= 0.0f) {
						continue; // (not torn out yet, or gone: nothing the pass reads but alive)
					}
					String at = "config " + k + " t " + t + " piece " + i;
					live++;
					flung += card[6] == 1.0f && t - 4.0f < 10.0f ? 1 : 0;
					evap += t - 4.0f > 10.0f ? 1 : 0;
					for (int q = 0; q < 14; q++) {
						// (a place far off the hole, thrown out as it evaporates or slung away, is as far off as its speed takes it)
						double tq = q < 3 ? tol[q] * (1.0 + Math.abs(card[q]) / 50.0) : tol[q];
						near(cpu[q], card[q], tq, names[q], at);
					}
				}
				// (each group's ball holds the live pieces' own balls, as the pass's quick reject has them)
				for (int g = 0; g < BhDebris.NG; g++) {
					int gb = BhDebris.G_AT + BhDebris.GW * g;
					float cx = Float.intBitsToFloat(w[gb + 1]), cy = Float.intBitsToFloat(w[gb + 2]), cz = Float.intBitsToFloat(w[gb + 3]);
					float rad = Float.intBitsToFloat(w[gb + 4]);
					int seen = 0;
					for (int i = g * 16; i < g * 16 + 16; i++) {
						int p = BhDebris.PC_AT + BhDebris.PC_STRIDE * i;
						if (Float.intBitsToFloat(w[p + 8]) < 0.01f) {
							continue;
						}
						assertEquals(i, w[gb + 5 + seen], "group " + g + "'s list");
						seen++;
						float hs = BhDebris.debrisBig(i, seed) ? 1.0f : 0.5f;
						float far = Math.abs(Float.intBitsToFloat(w[p + 6])) * hs;
						double mx = Float.intBitsToFloat(w[p]) + Float.intBitsToFloat(w[p + 3]) * far - cx;
						double my = Float.intBitsToFloat(w[p + 1]) + Float.intBitsToFloat(w[p + 4]) * far - cy;
						double mz = Float.intBitsToFloat(w[p + 2]) + Float.intBitsToFloat(w[p + 5]) * far - cz;
						assertTrue(Math.sqrt(mx * mx + my * my + mz * mz) + hs * 1.8 + far < rad, "group " + g + " holds piece " + i);
					}
					assertEquals(t > 4.0f ? seen : 0, w[gb], "group " + g + "'s count");
				}
			}
			int[] m = dev.orbital.meteor.MtRocks.write(seed);
			float[][] flick = new float[dev.orbital.meteor.MtRocks.MET_N + 1][rows];
			float[] clocks = new float[rows];
			for (int i = -1; i < dev.orbital.meteor.MtRocks.MET_N; i++) {
				float[] card = new float[8];
				for (int q = 0; q < 8; q++) {
					card[q] = b.getFloat();
				}
				for (int y = 0; y < rows; y++) {
					flick[i + 1][y] = b.getFloat();
					clocks[y] = b.getFloat();
				}
				int at = dev.orbital.meteor.MtRocks.MT_ROCKS + 8 * (i + 1);
				for (int q = i < 0 ? 4 : 0; q < 7; q++) {
					String kind = q < 2 ? "met off" : q == 2 ? "met t" : q == 3 ? "met class" : "met dir";
					near(Float.intBitsToFloat(m[at + q]), card[q], q < 2 ? 2e-4 : q == 3 ? 0.0 : 2e-6, kind, "config " + k + " meteor " + i);
				}
			}
			// (and each meteor's flicker, frame by frame)
			for (int y = 0; y < rows; y++) {
				dev.orbital.meteor.MtRocks.frame(m, clocks[y]);
				for (int i = 0; i < dev.orbital.meteor.MtRocks.MET_N; i++) {
					near(Float.intBitsToFloat(m[dev.orbital.meteor.MtRocks.MT_ROCKS + 8 * (i + 1) + 7]), flick[i + 1][y], 2e-6, "met flicker",
							"config " + k + " t " + clocks[y] + " meteor " + i);
				}
			}
		}
		System.out.println("BhDebrisTest: " + live + " live pieces checked (" + flung + " slung or flung, " + evap + " thrown as it evaporates); worst:");
		for (var e : WORST.entrySet()) {
			System.out.println("  " + e.getKey() + " " + e.getValue()[0] + " (" + WORST_AT.get(e.getKey()) + ")");
		}
		assertTrue(live > 1000 && evap > 100, "the set-ups reach the fall and the evaporation");
	}
}
