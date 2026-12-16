package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Rng draws what strike.rs's Rng draws: the same xorshift64* sequence for the same seed (the expected numbers are worked out apart,
 * with Python's unbounded integers: the 53 bits of each draw), and the derived draws (integer, pick, weighted) as the Rust's.
 */
class RngTest {
	private static final double UNIT = 0x1.0p-53;

	@Test
	void theSequenceIsTheRusts() {
		Rng r = new Rng(12345);
		for (long v : new long[] {682172495542148L, 6954464684966101L, 3140688199830353L, 4158923055266006L, 8021128458913933L}) {
			assertEquals(v * UNIT, r.next());
		}
		// (a negative seed is the Rust's `seed as u64` of it; zero is made odd, so it is not xorshift's fixed point)
		Rng n = new Rng(-7);
		for (long v : new long[] {2292450270760858L, 5632086377058904L, 4208272296451861L}) {
			assertEquals(v * UNIT, n.next());
		}
		Rng z = new Rng(0);
		for (long v : new long[] {2529537253518747L, 6045066965290796L, 6537840858852963L}) {
			assertEquals(v * UNIT, z.next());
		}
	}

	@Test
	void derivedDrawsTakeOneDrawEach() {
		Rng a = new Rng(99), b = new Rng(99);
		for (int i = 0; i < 1000; i++) {
			double u = b.next();
			switch (i % 5) {
				case 0 -> assertEquals(3 + (int) Math.floor(u * 7), a.integer(3, 9));
				case 1 -> assertEquals(-1.5 + 4.0 * u, a.uniform(-1.5, 2.5));
				case 2 -> assertEquals(List.of("a", "b", "c").get(Math.min((int) (u * 3), 2)), a.pick(List.of("a", "b", "c")));
				case 3 -> assertEquals(new String[] {"x", "y"}[Math.min((int) (u * 2), 1)], a.pick("x", "y"));
				default -> assertEquals(u, a.next());
			}
		}
	}

	@Test
	void integerCoversBothEnds() {
		Rng r = new Rng(5);
		boolean lo = false, hi = false;
		for (int i = 0; i < 2000; i++) {
			int v = r.integer(-2, 2);
			assertTrue(v >= -2 && v <= 2, "in range: " + v);
			lo |= v == -2;
			hi |= v == 2;
		}
		assertTrue(lo && hi, "both ends drawn");
	}

	@Test
	void weightedSkipsTheBaseAndFollowsTheShares() {
		// (the plans give it a laser's lining from 1 on: the base block is never drawn)
		Laser.Lining[] l = Laser.PLASMA.lining();
		Rng r = new Rng(17);
		int[] n = new int[l.length];
		for (int i = 0; i < 40_000; i++) {
			String b = r.weighted(l, 1);
			for (int k = 0; k < l.length; k++) {
				if (l[k].block().equals(b)) {
					n[k]++;
					break;
				}
			}
		}
		assertEquals(0, n[0], "the base block");
		float total = 0f;
		for (int k = 1; k < l.length; k++) {
			total += l[k].share();
		}
		for (int k = 1; k < l.length; k++) {
			double want = l[k].share() / total;
			assertEquals(want, n[k] / 40_000.0, 0.015, l[k].block());
		}
		// (the walk is the Rust's f32 one: a draw that lands past every share by rounding takes the last)
		Laser.Lining[] one = {new Laser.Lining("minecraft:a", 1f), new Laser.Lining("minecraft:b", 0.1f)};
		assertEquals("minecraft:b", new Rng(1).weighted(one, 1));
	}
}
