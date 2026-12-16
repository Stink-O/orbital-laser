package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

/**
 * Plan's shared pieces against the Rust's: numbers written as `{}`, `{:.1}`, `{:.2}` and `{:.3}` write them, the rough discs and
 * their fills, the sounds' and shakes' commands, and the stages (`later`) seeded and sorted as strike.rs's are.
 */
class PlanTextTest {
	/** The Rust's `{:.N}`, the slow way: the exact value, ties to even, a minus kept on a rounded-off zero (ParityDump.dec). */
	private static String rust(double v, int places) {
		String r = new BigDecimal(v).setScale(places, RoundingMode.HALF_EVEN).toPlainString();
		return Math.copySign(1.0, v) < 0 && !r.startsWith("-") ? "-" + r : r;
	}

	@Test
	void fixedPlacesAreTheRusts() {
		// ties of the exact value go to even (String.format would take 0.125 to 0.13 and 2.675, just under a half, to 2.68)
		assertEquals("0.12", Plan.f2(0.125));
		assertEquals("0.38", Plan.f2(0.375));
		assertEquals("2.67", Plan.f2(2.675));
		assertEquals("1.00", Plan.f2(1.005));
		assertEquals("1.2", Plan.f1(1.25));
		assertEquals("-0.00", Plan.f2(-0.001));
		assertEquals("-0.00", Plan.f2(-0.0));
		assertEquals("0.00", Plan.f2(0.0));
		assertEquals("-12.35", Plan.f2(-12.345678));
		assertEquals("100000000000000000000.0", Plan.f1(1e20));
		SplittableRandom r = new SplittableRandom(3);
		for (int i = 0; i < 200_000; i++) {
			double v = switch (i % 4) {
				case 0 -> r.nextDouble(-2000.0, 2000.0);
				case 1 -> Math.round(r.nextDouble(-50000.0, 50000.0)) / 1000.0 + 0.0005 * (i % 3 - 1);
				case 2 -> (r.nextInt(-400_000, 400_000)) / 8.0;
				default -> r.nextDouble(-1.0, 1.0) * Math.pow(10, r.nextInt(-6, 14));
			};
			assertEquals(rust(v, 1), Plan.f1(v), "f1 of " + v);
			assertEquals(rust(v, 2), Plan.f2(v), "f2 of " + v);
			assertEquals(rust(v, 3), Plan.fixed(v, 3), "{:.3} of " + v);
		}
	}

	@Test
	void plainNumbersHaveNoExponent() {
		assertEquals("0", Plan.num(0.0));
		assertEquals("0", Plan.num(-0.0));
		assertEquals("65", Plan.num(65.0));
		assertEquals("-2.5", Plan.num(-2.5));
		assertEquals("0.699999988079071", Plan.num(0.7f));
		assertEquals("0.0000001", Plan.num(1e-7));
		assertEquals("10000000", Plan.num(1e7));
		assertEquals("5323610.5", Plan.num(5323610.5));
		assertEquals("123456789.25", Plan.num(123456789.25));
		SplittableRandom r = new SplittableRandom(8);
		for (int i = 0; i < 100_000; i++) {
			double v = r.nextDouble(-1.0, 1.0) * Math.pow(10, r.nextInt(-9, 12));
			String s = Plan.num(v);
			assertFalse(s.contains("E"), s);
			assertEquals(v, Double.parseDouble(s), s);
		}
	}

	@Test
	void roundTakesHalvesAwayFromZero() {
		assertEquals(3, Plan.round(2.5));
		assertEquals(-3, Plan.round(-2.5));
		assertEquals(-2, Plan.round(-2.4999));
		assertEquals(0, Plan.round(-0.4));
		assertEquals(12.35, Plan.r2(12.345));
		assertEquals(-12.35, Plan.r2(-12.345));
	}

	private static Plan plan(long seed) {
		return new Plan(Laser.PLASMA, new Rng(seed), 10, 64, -3);
	}

	@Test
	void aRoughDiscCoversTheCircle() {
		for (int r : new int[] {0, 1, 3, 9, 34, 100}) {
			Plan p = plan(r);
			List<int[]> rs = p.rects(r, 0.0);
			int z = -3 - r;
			for (int[] q : rs) {
				assertEquals(z, q[1], "rows follow on");
				assertTrue(q[3] >= q[1] && q[0] <= q[2], "a rectangle");
				assertEquals(10 - q[0], q[2] - 10, "centred on the target");
				z = q[3] + 1;
			}
			assertEquals(-3 + r + 1, z, "every row");
			assertTrue(rs.size() <= 3 + Math.round(r * 0.6), "a fill a group of rows");
		}
		// (a draw a group, even with no roughness: the Rust's numbers stay in step)
		Plan a = plan(4), b = plan(4);
		int groups = a.rects(20, 0.0).size();
		for (int i = 0; i < groups; i++) {
			b.rng.next();
		}
		assertEquals(a.rng.next(), b.rng.next());
	}

	@Test
	void fillsAndTheirWalls() {
		List<int[]> rs = List.of(new int[] {8, -6, 12, -5}, new int[] {4, -4, 16, 0}, new int[] {8, 1, 12, 2});
		assertEquals(List.of("fill 6 1 -8 14 3 -3 minecraft:stone replace #minecraft:dirt", "fill 2 1 -6 18 3 2 minecraft:stone replace #minecraft:dirt",
				"fill 6 1 -1 14 3 4 minecraft:stone replace #minecraft:dirt"), Plan.fills(rs, 1, 3, "minecraft:stone", "#minecraft:dirt", 2));
		assertEquals(List.of("fill 8 1 -6 12 3 -5 minecraft:air"), Plan.fills(rs.subList(0, 1), 1, 3, "minecraft:air", null, 0));
		// the first and last rows whole, the ones between only at their ends (narrow ones whole)
		assertEquals(List.of("fill 6 1 -8 14 3 -5 minecraft:obsidian replace minecraft:dirt", "fill 2 1 -4 6 3 0 minecraft:obsidian replace minecraft:dirt",
				"fill 14 1 -4 18 3 0 minecraft:obsidian replace minecraft:dirt", "fill 6 1 1 14 3 4 minecraft:obsidian replace minecraft:dirt"),
				Plan.edgeFills(rs, 1, 3, "minecraft:obsidian", "minecraft:dirt", 2));
	}

	@Test
	void soundsAndShakes() {
		Plan p = plan(1);
		p.sound(1f, "entity.generic.explode", 13f, 0.4249);
		p.groundSound(1f, "block.stone.break", 9f, 0.6123);
		p.csound(1f, "accent", 7f, 0.97f);
		p.shake(1f, 1.5f, 0.01f);
		p.shake(1f, 0.125f, 3f);
		List<String> c = new ArrayList<>();
		p.ev.forEach(e -> c.add(e.cmd()));
		assertEquals(List.of("playsound minecraft:entity.generic.explode master @s ~ ~ ~ 1 0.42",
				"playsound minecraft:block.stone.break block @a 10.5 64.5 -2.5 3.5999999046325684 0.61",
				"playsound orbitallaser:crackle master @s ~ ~ ~ 0.699999988079071 0.97", "@shake 1.00 0.05", "@shake 0.12 3.00"), c);
	}

	@Test
	void aStageIsSeededFromItsPlanAndSorted() {
		Plan p = plan(42);
		Rng mirror = new Rng(42);
		p.later(2f, q -> {
			q.at(3f, "c");
			q.at(1f, "a");
			q.at(1f, "b");
			q.at(2f, "x" + q.rng.next());
		});
		assertEquals(1, p.ev.size());
		Plan.Ev e = p.ev.get(0);
		assertEquals(2f, e.t());
		assertNull(e.cmd());
		List<Plan.Ev> got = e.job().get();
		double first = new Rng((long) (mirror.next() * 9.0e15)).next();
		List<String> c = new ArrayList<>();
		got.forEach(g -> c.add(g.t() + " " + g.cmd()));
		assertEquals(List.of("1.0 a", "1.0 b", "2.0 x" + first, "3.0 c"), c);
	}

	@Test
	void theFallingBlockIsMinecraft263s() {
		assertEquals("summon minecraft:falling_block ~ ~1 ~ {BlockState:\"minecraft:dirt\",Time:1,DropItem:0b,Motion:[0.125d,-0.000d,1.234d]}",
				Plan.summonFalling("~ ~1 ~", "minecraft:dirt", 0.12451, -0.0001, 1.2344));
		assertEquals("summon minecraft:falling_block 1.00 2.00 3.00 {BlockState:{id:\"minecraft:oak_log\",properties:{axis:\"x\"}},Time:1,DropItem:0b,Motion:[0.000d,0.000d,0.000d]}",
				Plan.summonFalling("1.00 2.00 3.00", "minecraft:oak_log[axis=x]", 0, 0, 0));
	}
}
