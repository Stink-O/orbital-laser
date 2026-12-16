package dev.orbital.worldeater;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Plan;
import java.util.List;
import org.junit.jupiter.api.Test;

class WeSoundsTest {
	@Test
	void defaultPlanCues() {
		for (double z : new double[] {50, 300, 1500}) {
			WePath.WeGeo geo = WePath.weGeo(new double[] {10.5, 65, -2.5}, new double[] {10.5, 66, z}, 37);
			WePath path = WePath.defaultPlan(geo);
			List<Plan.Ev> ev = WeSounds.weCues(geo, path, new double[] {10.5, 66, z});
			assertFalse(ev.isEmpty());
			for (Plan.Ev e : ev) {
				assertTrue(e.t() >= 0f && e.t() <= 60f, "t " + e.t() + " " + e.cmd());
			}
			assertFalse(WeSounds.weCaughtCues(20, 30).isEmpty());
			assertFalse(WeSounds.weSinkCue(geo, 5, new double[] {0, 0, 0}, 3, new double[] {10, 66, z}).isEmpty());
		}
	}
}
