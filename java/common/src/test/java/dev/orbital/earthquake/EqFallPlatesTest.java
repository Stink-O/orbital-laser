package dev.orbital.earthquake;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;

/**
 * EqFallPlates against the card: eqfallplates-gpu.bin.gz holds what the pass's original eq_fall_plate (naga's GLSL of earthquake.wgsl,
 * drawn on the RTX 4070 SUPER by tools/eqfall_ref.py) gave for every plate at 160 clocks (dense through the lurches and the climax,
 * 5.45-20.9 s) in three strikes' tables (terrain on and off, a plate ridden or none, other seeds, paces and knobs). The CPU's values
 * must be the card's to within float rounding: the card fuses some multiply-adds and its sine and cosine are its own, so a few units
 * in the last place, never a different lurch or hash.
 */
class EqFallPlatesTest {
	@Test
	void theCpusPlatesAreTheCards() throws Exception {
		byte[] all;
		try (InputStream in = EqFallPlatesTest.class.getResourceAsStream("eqfallplates-gpu.bin.gz")) {
			all = new GZIPInputStream(in).readAllBytes();
		}
		ByteBuffer b = ByteBuffer.wrap(all).order(ByteOrder.LITTLE_ENDIAN);
		assertEquals(0x50465145, b.getInt(), "magic EQFP");
		int configs = b.getInt();
		double worstMo = 0.0, worstTl = 0.0;
		int checked = 0;
		for (int k = 0; k < configs; k++) {
			float seed = b.getFloat();
			int[] words = new int[9];
			words[0] = Float.floatToRawIntBits(EqFallPlates.EQ_MAGIC);
			for (int i = 1; i <= 8; i++) {
				words[i] = Float.floatToRawIntBits(b.getFloat());
			}
			int rows = b.getInt();
			EqFallPlates.Cfg c = EqFallPlates.cfg(words, seed);
			float[] r = new float[8];
			boolean moved = false;
			for (int y = 0; y < rows; y++) {
				for (int i = 0; i < EqPlates.EQ_PLATES; i++) {
					float t = b.getFloat();
					float[] gpu = {b.getFloat(), b.getFloat(), b.getFloat(), 0.0f, b.getFloat(), b.getFloat(), b.getFloat(), b.getFloat()};
					EqFallPlates.plate(c, i, t, r);
					for (int j = 0; j < 8; j++) {
						double tol = 1.0e-5 * Math.max(1.0, Math.abs(gpu[j]));
						double d = Math.abs(r[j] - gpu[j]);
						assertTrue(d <= tol, "config " + k + " plate " + i + " t " + t + " value " + j + ": cpu " + r[j] + " card " + gpu[j]);
						if (j < 3) {
							worstMo = Math.max(worstMo, d);
						} else {
							worstTl = Math.max(worstTl, d);
						}
					}
					moved |= gpu[4] != 0.0f;
					checked++;
				}
			}
			assertTrue(moved, "config " + k + ": some plate rocks (the lurches were reached)");
		}
		assertEquals(3 * 160 * EqPlates.EQ_PLATES, checked);
		System.out.printf("EqFallPlates against the card: %d plates and clocks, largest difference %.3g blocks (mo), %.3g (tl)%n", checked, worstMo,
				worstTl);
	}

	/** The rows go where the pass reads them, past the strike's own words, which are left as they were. */
	@Test
	void theRowsGoPastTheTable() {
		int[] words = new int[9120];
		words[0] = Float.floatToRawIntBits(EqFallPlates.EQ_MAGIC);
		words[3] = Float.floatToRawIntBits(250.0f);
		words[4] = Float.floatToRawIntBits(1.0f);
		words[1] = Float.floatToRawIntBits(256.0f);
		words[5] = Float.floatToRawIntBits(100.0f);
		words[6] = Float.floatToRawIntBits(100.0f);
		words[7] = Float.floatToRawIntBits(1.0f);
		words[8] = Float.floatToRawIntBits(-1.0f);
		words[9119] = 77;
		int[] out = EqFallPlates.write(words, 294.0f, 12.0f);
		assertEquals(EqFallPlates.EQ_FP_END, out.length);
		assertEquals(77, out[9119]);
		for (int i = 9120; i < EqFallPlates.EQ_FP; i++) {
			assertEquals(0, out[i]);
		}
		float[] r = new float[8];
		EqFallPlates.plate(EqFallPlates.cfg(words, 294.0f), 4, 12.0f, r);
		for (int j = 0; j < 8; j++) {
			assertEquals(Float.floatToRawIntBits(r[j]), out[EqFallPlates.EQ_FP + 4 * EqFallPlates.EQ_FP_STRIDE + j]);
		}
		// (no table yet: nothing written)
		int[] none = new int[100];
		assertTrue(EqFallPlates.write(none, 294.0f, 12.0f) == none);
	}
}
