package dev.orbital.naughtylist;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** The balls the pass looks into first (NlNear) hold all that is drawn in them, so what it leaves out is nothing. */
class NlNearTest {
	private static float at(int[] w, int i) {
		return Float.intBitsToFloat(w[i]);
	}

	private static boolean holds(int[] w, int ball, float x, float y, float z, float r) {
		return Math.hypot(Math.hypot(x - at(w, ball), y - at(w, ball + 1)), z - at(w, ball + 2)) + r <= at(w, ball + 3) + 0.01;
	}

	private static int[] table() {
		NlGeo g = new NlGeo(77, new double[] {0, 0, 260}, null);
		return NlTable.table(g, 77);
	}

	@Test
	void theServersWordsAreLeftAlone() {
		int[] w = table(), n = NlNear.write(w, 30);
		assertEquals(NlNear.END, n.length);
		assertArrayEquals(w, Arrays.copyOf(n, w.length));
		assertTrue(NlNear.write(n, 31) == n, "a new copy each frame");
		int[] some = new int[NlWords.THROW_Y];
		assertTrue(NlNear.write(some, 30) == some, "a table not all here yet was written past its end");
	}

	@Test
	void theBitsLieInTheirBalls() {
		int[] w = table();
		float wx = at(w, NlTable.H_WIND), wz = at(w, NlTable.H_WIND + 1);
		int drawn = 0;
		for (float a = 0.02f; a < 17; a += 0.13f) {
			w = NlNear.write(w, NlClock.HIT + a);
			for (int i = 0; i < NlTable.DEBRIS; i++) {
				int b = NlTable.DB + i * NlTable.DB_W, o = NlNear.BIT + 4 * i, c = i / NlTable.CLUMP;
				int kind = (int) (at(w, b + 6) / 4);
				double tau = NlClock.HIT + a - NlClock.HIT - at(w, b + 5), s = at(w, b + 6) - 4 * kind;
				if (tau <= 0 || kind == 3 && tau * (0.7 + 0.6 * s) >= 3.6) {
					continue;
				}
				// (nl_bit's own arithmetic)
				boolean paper = kind == 1 || kind == 2;
				double k = paper ? 1.05 : kind == 3 ? 0.4 : 0.08, g = paper ? 6.5 : 14, ek = Math.exp(-k * tau), e = (1 - ek) / k;
				double out = at(w, b + 2) + at(w, b + 3) * e, sw = paper ? 2.6 * (1 - ek) : 0, m = 2.1 + i % 7 * 0.23, blow = paper ? tau * (1 - ek) * 2 : 0;
				double x = at(w, b) * out + wx * blow + Math.sin(m * tau + i) * sw, y = 6 + at(w, b + 4) * e - g * (tau - e) / k + 0.35 * Math.sin(2 * m * tau + 2.0 * i) * sw;
				double z = at(w, b + 1) * out + wz * blow + Math.cos(0.83 * m * tau + 1.7 * i) * sw;
				assertTrue(at(w, o + 3) > 1.9 * s, "piece " + i + " left out at " + a);
				assertTrue(holds(w, o, (float) x, (float) y, (float) z, (float) (1.9 * s)), "piece " + i + " elsewhere at " + a);
				assertTrue(holds(w, NlNear.CLUMP + 4 * c, at(w, o), at(w, o + 1), at(w, o + 2), at(w, o + 3)), "piece " + i + " out of its clump's ball");
				assertTrue(holds(w, NlNear.BITS + 4 * (c / 4), at(w, o), at(w, o + 1), at(w, o + 2), at(w, o + 3)), "piece " + i + " out of its four clumps' ball");
				drawn++;
			}
		}
		assertTrue(drawn > 5000);
	}

	@Test
	void theTrailsLieInTheirBalls() {
		int[] w = table();
		int smoking = 0;
		for (float t = 0.5f; t < NlClock.GLINT + 5; t += 0.37f) {
			w = NlNear.write(w, t);
			float since = Math.max(t - NlClock.GLINT, 0);
			for (int i = 0; i < NlNear.NODES; i++) {
				float te = (at(w, NlNear.STEP) - i) * 0.16f, age = t - te;
				if (te < -1 || age > 5.3f) {
					break;
				}
				assertTrue(age >= since - 1e-3, "a piece newer than he is");
				float r = 2.2f * (1.1f + 1.7f * (float) Math.sqrt(age));
				int n = NlNear.NODE + 3 * i;
				assertTrue(holds(w, NlNear.TRAIL_BALL + 4 * (i / NlNear.GROUP), at(w, n), at(w, n + 1), at(w, n + 2), r), "his trail out of its ball at " + t);
				assertTrue(holds(w, NlNear.TRAIL_ALL, at(w, n), at(w, n + 1), at(w, n + 2), r), "his trail out of the whole's ball at " + t);
			}
			for (int i = 0; i < NlWords.TRAILS; i++) {
				int b = NlWords.TRAIL + NlWords.TRAIL_W * i;
				float s = t - at(w, b + 3);
				if (s > 0 && t <= at(w, b + 7)) {
					assertTrue(holds(w, NlNear.SMOKING + 4 * i, at(w, b) + at(w, b + 4) * s, at(w, b + 1) + at(w, b + 5) * s - (float) NlDebris.G * s * s / 2, at(w, b + 2) + at(w, b + 6) * s, 14),
							"an ember out of its ball at " + t);
					smoking++;
				}
			}
		}
		assertTrue(smoking > 50);
	}
}
