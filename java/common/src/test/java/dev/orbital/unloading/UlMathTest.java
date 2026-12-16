package dev.orbital.unloading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import dev.orbital.util.RustMath;

/**
 * `UlMath.ln` and `UlMath.pow` against glibc's logf and powf (what the Rust's f32::ln and f32::powf are on Linux), bit for bit. The
 * vectors below are glibc 2.43's answers (x86-64): the first of each kind are inputs where the double function rounded once gives
 * another float. For more, a file of `L xbits bits` and `P xbits ybits bits` lines (hex) in UL_MATH_VECTORS is checked too: 1.2
 * million made so (a C loop over logf and powf) all agreed, and a C copy of the same two algorithms agreed with glibc on every
 * float from 0.25 to 4096 (logf, 117 million) and on 200 million (x, 1 / 1.3) and (10, y) pairs (powf).
 */
class UlMathTest {
	private static final String VECTORS = "L 3fda93f5 3f08fd22;L 400ad156 3f46371f;L 4018358e 3f5dca9c;L 40d362b4 3ff1a846;L 41ea52f1 40582515;"
			+ "L 4224c271 406df6de;P 3e9d8587 3f44ec4f 3ecec3ee;P 3ecb7a8d 3f44ec4f 3efbc487;P 3ed205b4 3f44ec4f 3f00fc89;"
			+ "P 408d767e 3f44ec4f 4048c6c2;P 414baec8 3f44ec4f 40e279e6;P 4190027d 3f44ec4f 4113d23c;P 41200000 bf737450 3de543a9;"
			+ "P 41200000 c06a9688 39628c8e;P 41200000 3cab0108 3f864d79;P 41200000 3cf6a2ad 3f893030;"
			+ "L 4103b3e2 4006e8c9;L 40444c79 3f8f74e2;L 3fc5f342 3edf3979;L 41ee0b87 40592736;L 4058d6e5 3f9c31f1;L 4166cf0f 402ad0ea;"
			+ "P 3a1a3010 3f44ec4f 3b56879e;P 39f20c54 3f44ec4f 3b3210ee;P 3af4ccc4 3f44ec4f 3c02716a;P 3b2993f7 3f44ec4f 3c279f9f;"
			+ "P 3a0b25be 3f44ec4f 3b463e61;P 3a36aa5c 3f44ec4f 3b746761;P 41200000 3fc46921 4208efab;P 41200000 bacc56d3 3f7f152b;"
			+ "P 41200000 3d29d983 3f8cd2fc;P 41200000 bfdd08cc 3c99a8cb;P 41200000 3d357d45 3f8dbfa7;P 41200000 bc3160e0 3f79b27b";

	private static int check(String line) {
		String[] t = line.trim().split(" ");
		float x = Float.intBitsToFloat(Integer.parseUnsignedInt(t[1], 16));
		if (t[0].equals("L")) {
			assertEquals(t[2], String.format("%08x", Float.floatToRawIntBits(UlMath.ln(x))), () -> "ln " + x);
			return (float) Math.log(x) == UlMath.ln(x) ? 0 : 1;
		}
		float y = Float.intBitsToFloat(Integer.parseUnsignedInt(t[2], 16));
		assertEquals(t[3], String.format("%08x", Float.floatToRawIntBits(UlMath.pow(x, y))), () -> "pow " + x + " " + y);
		return (float) Math.pow(x, y) == UlMath.pow(x, y) ? 0 : 1;
	}

	@Test
	void lnAndPowAreGlibcs() throws Exception {
		int hard = 0;
		for (String v : VECTORS.split(";")) {
			hard += check(v);
		}
		assertTrue(hard >= 16, "the vectors where the double function rounded once differs: " + hard);
		String file = System.getenv("UL_MATH_VECTORS");
		if (file != null) {
			int n = 0;
			for (String line : Files.readAllLines(Path.of(file))) {
				check(line);
				n++;
			}
			System.out.println("UlMathTest: " + n + " vectors of " + file + " agree");
		}
		// (the plain cases, and what lies outside the schedule's range)
		assertEquals(0.0f, UlMath.ln(1.0f));
		assertEquals(1.0f, UlMath.pow(1.0f, 0.7f));
		assertEquals(0.0f, UlMath.pow(0.0f, 0.7f));
		assertEquals(Float.NEGATIVE_INFINITY, UlMath.ln(0.0f));
		assertEquals(3.0f, RustMath.roundF(2.5f));
		assertEquals(-3.0f, RustMath.roundF(-2.5f));
		assertEquals(0.0f, RustMath.roundF(0.49999997f));
		assertEquals(5.0f, UlMath.hypot(3.0f, 4.0f));
	}
}
