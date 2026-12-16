package dev.orbital.unloading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The void's carry (src/void.rs's tests). */
class UlVoidTest {
	private static UlGeo geo() {
		return new UlGeo(8, 64, 8, 37.0f, -1);
	}

	private interface Bar {
		double[] move(double[] from, double[] to);
	}

	private interface Held {
		boolean held(UlVoid v, double t);
	}

	/** What a strike played for a player did: where they ended, the longest step and the most a step changed, the ticks carried, the lowest they got. */
	private record Played(double[] feet, double maxStep, int carried, double lowest, double jerk) {}

	/** A strike played for a player who starts at `feet`: the game's own fall where nothing carries them (near enough), the carry's moves applied through `bar` (what the land lets through of a move from one place to another). */
	private static Played play(UlVoid v, UlGeo g, double[] feet0, Bar bar, Held held) {
		double[] feet = feet0.clone();
		double vy = 0, maxStep = 0, lowest = feet[1], jerk = 0, yaw = 180.0;
		int carried = 0;
		float[] last = null;
		for (int i = 0; i < (int) (34.0 / 0.05); i++) {
			double t = i * 0.05;
			if (v.over(t)) {
				break;
			}
			boolean h = held.held(v, t);
			UlVoid.Tick o = v.tick(t, feet, h, false, yaw, true);
			yaw += o.turn;
			if (o.carry != null) {
				carried++;
				vy = 0;
				double[] to = feet.clone();
				for (int k = 0; k < 3; k++) {
					maxStep = Math.max(maxStep, Math.abs(o.carry[k]));
					to[k] += o.carry[k];
				}
				if (last != null) {
					for (int k = 0; k < 3; k++) {
						jerk = Math.max(jerk, Math.abs(o.carry[k] - last[k]));
					}
				}
				last = o.carry;
				feet = bar.move(feet, to);
			} else {
				last = null;
				if (g.gone(feet[0], feet[2], t) && feet[1] > -63.0) {
					vy = (vy - 0.08) * 0.98;
					feet[1] = Math.max(feet[1] + vy, -63.0);
				} else {
					vy = 0;
				}
			}
			lowest = Math.min(lowest, feet[1]);
		}
		return new Played(feet, maxStep, carried, lowest, jerk);
	}

	private static final Bar OPEN = (from, to) -> to;
	private static final Held ALWAYS = (v, t) -> true;

	/** A player standing 80 blocks from the last chunk falls when their chunk goes, is caught, carried over and put down on the last chunk, never moved faster than the game takes, and never jerked. */
	@Test
	void theVoidCatchesAFallenPlayerAndPutsThemOnTheLastChunk() {
		UlGeo g = geo();
		double[] from = {88.5, 65.0, 8.5};
		UlVoid v = new UlVoid(g, from);
		Played p = play(v, g, from, OPEN, ALWAYS);
		double[] l = g.putDown(88.5, 8.5);
		assertTrue(Math.abs(l[0] - g.last()[0] - 5.5) < 2.6 && Math.abs(l[2] - g.last()[1]) < 2.6, "put down at the brink on their side");
		assertEquals(1, v.taken, "taken once");
		assertFalse(Double.isNaN(v.putDown), "put down");
		assertTrue(Math.hypot(p.feet[0] - l[0], p.feet[2] - l[2]) < 1.5, "over the last chunk");
		assertTrue(Math.abs(p.feet[1] - (g.top() + UlVoid.DROP)) < 2.0, "just over its top: " + p.feet[1]);
		assertTrue(p.maxStep <= UlVoid.ACROSS + 1e-6, "never faster than a tick takes: " + p.maxStep);
		assertTrue(p.jerk <= Math.max(UlVoid.SLEW, 0.3) + 1e-6, "no jerk: " + p.jerk);
		assertTrue(p.lowest > 65.0 - 30.0, "caught within a few blocks of the fall's start: " + p.lowest);
		assertTrue(p.carried > 40, "carried for a while: " + p.carried);
	}

	/** Land standing in the way (a wall up to y 145 across it): the height they cross at is raised until they clear it, and they still end on the last chunk. */
	@Test
	void aWallInTheWayIsClimbed() {
		UlGeo g = geo();
		double[] from = {88.5, 65.0, 8.5};
		UlVoid v = new UlVoid(g, from);
		Bar wall = (a, to) -> {
			if (to[1] < 145.0 && to[0] < 54.0 && a[0] >= 54.0) {
				to[0] = 54.0;
			}
			return to;
		};
		Played p = play(v, g, from, wall, ALWAYS);
		double[] l = g.putDown(88.5, 8.5);
		assertTrue(!Double.isNaN(v.putDown) && Math.hypot(p.feet[0] - l[0], p.feet[2] - l[2]) < 1.5, "over the last chunk");
		assertTrue(Math.abs(p.feet[1] - (g.top() + UlVoid.DROP)) < 2.0, "just over its top: " + p.feet[1]);
	}

	/** One standing on far land, 600 blocks from the last chunk: the void takes them where they stand once it has gone from the picture, and carries them all the way. */
	@Test
	void oneStandingOnFarLandIsFetched() {
		UlGeo g = geo();
		double[] from = {608.5, 70.0, 8.5};
		UlVoid v = new UlVoid(g, from);
		Played p = play(v, g, from, OPEN, ALWAYS);
		double[] l = g.putDown(from[0], from[2]);
		assertEquals(1, v.taken, "taken once");
		assertTrue(v.putDown < g.until() && Math.hypot(p.feet[0] - l[0], p.feet[2] - l[2]) < 1.5, "over the last chunk");
		assertTrue(p.maxStep <= UlVoid.ACROSS + 1e-6 && p.jerk <= Math.max(UlVoid.SLEW, 0.3) + 1e-6);
		assertTrue(p.lowest > g.top(), "never dropped into anything: the land is still under them: " + p.lowest);
	}

	/** One already down in the hole, standing on its floor, is taken too. */
	@Test
	void oneOnTheHolesFloorIsTaken() {
		UlGeo g = geo();
		double[] from = {88.5, -63.0, 8.5};
		UlVoid v = new UlVoid(g, from);
		Played p = play(v, g, from, OPEN, ALWAYS);
		double[] l = g.putDown(88.5, 8.5);
		assertTrue(v.taken == 1 && Math.hypot(p.feet[0] - l[0], p.feet[2] - l[2]) < 1.5, "taken up to the last chunk");
	}

	/** A flying player is left alone, and so is one standing on land that is still there. */
	@Test
	void theVoidLeavesTheFlyingAndTheStandingAlone() {
		UlGeo g = geo();
		double[] feet = {88.5, 65.0, 8.5};
		UlVoid v = new UlVoid(g, feet);
		for (int i = 0; i < 600; i++) {
			assertNull(v.tick(i * 0.05, new double[] {feet[0], feet[1] - 0.4 * (i % 3), feet[2]}, true, true, 0.0, true).carry);
		}
		UlVoid w = new UlVoid(g, feet);
		// (their chunk goes at some second: they stand in the air over it, never moving: not falling, not sunk)
		for (int i = 0; i < 600; i++) {
			assertNull(w.tick(i * 0.05, feet, true, false, 0.0, true).carry);
		}
		assertEquals(0, v.taken + w.taken);
	}

	/** Sneak held (the game answers that the carry did not hold) lets them go, and it does not take them again as they fall on or lie at the bottom. */
	@Test
	void breakingFreeLetsGo() {
		UlGeo g = geo();
		double[] from = {88.5, 65.0, 8.5};
		UlVoid v = new UlVoid(g, from);
		int[] said = {0};
		Played p = play(v, g, from, OPEN, (vv, t) -> {
			boolean held = !(vv.lifted() && said[0] < 4);
			if (!held) {
				said[0]++;
			}
			return held;
		});
		assertTrue(said[0] > 0);
		assertEquals(1, v.taken, "not taken again as they fall on");
		assertTrue(p.feet[1] < 0.0, "they fell: " + p.feet[1]);
	}
}
