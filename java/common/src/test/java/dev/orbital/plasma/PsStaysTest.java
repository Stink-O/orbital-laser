package dev.orbital.plasma;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Laser;
import dev.orbital.Plan;
import java.util.List;
import org.junit.jupiter.api.Test;

/** FOLLOW CURSOR: on, the beam leaves the target as the firer looks about; off, it stays on it, whatever they look at. */
class PsStaysTest {
	/** The farthest the beam's foot (and the red line before it) goes from the target, the firer's view swung about if `turning`. */
	private static double farthest(int option, boolean turning) {
		Plan.HandTick hand = null;
		for (Plan.Ev e : PsPlan.plan(Laser.PLASMA, 0, 64, 0, false, "overworld", 5, new double[] {-90, 75, 0}, option)) {
			if (e.act() instanceof Plan.Hand h) {
				hand = h.hook();
			}
		}
		double[] most = {0};
		int[] steps = {0};
		float[] now = {0};
		Plan.HandEnv env = new Plan.HandEnv() {
			@Override
			public boolean carry(float x, float y, float z, float turn) {
				return false;
			}

			@Override
			public void push(float x, float y, float z) {}

			@Override
			public void cmds(List<String> commands) {}

			@Override
			public boolean flying() {
				return true;
			}

			@Override
			public void endCarry() {}

			@Override
			public void release(float x, float y, float z) {}

			@Override
			public double yaw() {
				return -90 + (turning ? 30 * Math.sin(now[0]) : 0);
			}

			@Override
			public double pitch() {
				return 8;
			}

			@Override
			public void words(int index, int[] w) {
				if (index >= PsGeo.PATH && index < PsGeo.PATH + 3 * PsGeo.SAMPLES) {
					for (int i = 0; i + 2 < w.length; i += 3) {
						most[0] = Math.max(most[0], Math.hypot(Float.intBitsToFloat(w[i]), Float.intBitsToFloat(w[i + 2])));
						steps[0]++;
					}
				}
			}
		};
		for (float t = 0; t < PsGeo.UP; t += .05f) {
			now[0] = t;
			hand.tick(t, new double[] {-90, 75, 0}, env);
		}
		assertTrue(steps[0] >= PsGeo.SAMPLES, "the whole way was sent");
		return most[0];
	}

	@Test
	void staysWhereItWasFired() {
		for (int version = 0; version < 2; version++) {
			assertEquals(0, farthest(version | PsPlan.STAYS, true), 1e-6);
			assertEquals(0, farthest(version | PsPlan.STAYS, false), 1e-6);
			assertTrue(farthest(version, true) > 10, "it follows the crosshair");
			assertTrue(farthest(version, false) > 10, "it goes its own way with nothing to follow");
		}
	}
}
