package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * OrPow (glibc's powf, which Rust's {@code f32::powf} is) against Horizon's own: 200,000 results over the bases and exponents the
 * rubble uses ({@code tools/parity/rust/powf_hash.rs}, built standalone and run: its FNV hash of the results' bits, and its first six),
 * and the double function rounded to a float is not the same function (it differs on some of them), which is why the port has it.
 */
class OrPowTest {
	@Test
	void powfIsGlibcsBitForBit() {
		int[] state = {12345};
		java.util.function.DoubleSupplier next = () -> {
			state[0] = state[0] * 1664525 + 1013904223;
			return (double) (state[0] >>> 8) / 16_777_216.0;
		};
		float[] ys = {1.3f, 1.5f, 2.2f, 1.4f};
		long h = 0xcbf29ce484222325L;
		int differs = 0;
		int[][] first = new int[6][];
		for (int n = 0; n < 200_000; n++) {
			float x = (float) next.getAsDouble() * 4.0f, y = ys[n % 4];
			float r = OrPow.powf(x, y);
			if (r != (float) Math.pow((double) x, (double) y)) {
				differs++;
			}
			int bits = Float.floatToRawIntBits(r);
			for (int k = 0; k < 4; k++) {
				h = (h ^ ((bits >>> (8 * k)) & 0xFF)) * 0x100000001b3L;
			}
			if (n < 6) {
				first[n] = new int[] {Float.floatToRawIntBits(x), Float.floatToRawIntBits(y), bits};
			}
		}
		assertEquals("20d6d6f280ddf1b7", String.format("%016x", h), "the hash of Horizon's 200,000 powf results");
		assertEquals(0x3d1da08f, first[0][2]);
		assertEquals(0x3da72380, first[0][0]);
		assertEquals(0x40aba1f9, first[4][2]);
		assertTrue(differs > 20, "the double function rounded differs from glibc's on " + differs + " of 200,000: the port is what keeps the Rust's bits");
	}
}
