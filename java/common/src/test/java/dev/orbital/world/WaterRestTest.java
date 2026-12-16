package dev.orbital.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * WaterRest's rules (the scan itself needs a world: the playtest driver tools/sweep/eqwater-driver.sh and eqwater-count.py measure
 * it in a real one): which water turns to rock, which is set flowing, which is left; only the Earthquake; the rock by place.
 */
class WaterRestTest {
	@Test
	void stillWaterOverADropOrAirBecomesRock() {
		// (a wall of still water over the canyon, a sheet of it over air)
		assertEquals(WaterRest.ROCK, WaterRest.decide(true, false, true, false));
		assertEquals(WaterRest.ROCK, WaterRest.decide(true, true, false, false));
		assertEquals(WaterRest.ROCK, WaterRest.decide(true, false, true, true));
	}

	@Test
	void stillWaterOnAStepSpillsAndFlowingWaterFlowsOn() {
		assertEquals(WaterRest.FLOW, WaterRest.decide(true, false, false, true));
		assertEquals(WaterRest.FLOW, WaterRest.decide(false, false, true, false));
		assertEquals(WaterRest.FLOW, WaterRest.decide(false, true, false, false));
		assertEquals(WaterRest.FLOW, WaterRest.decide(false, false, false, true));
	}

	@Test
	void waterAmongWaterAndGroundIsLeft() {
		// (the sea and the rivers held by their banks: never touched)
		assertEquals(WaterRest.LEAVE, WaterRest.decide(true, false, false, false));
		assertEquals(WaterRest.LEAVE, WaterRest.decide(false, false, false, false));
	}

	@Test
	void onlyTheEarthquake() {
		assertTrue(WaterRest.wants("earthquake") == WaterRest.ON);
		for (String k : new String[] {"unloading", "tsunami", "nuke", "fold", "sinkhole"}) {
			assertFalse(WaterRest.wants(k), k);
		}
	}

	@Test
	void rockIsTheCutsRocksByPlace() {
		Set<String> seen = new HashSet<>();
		for (int x = -50; x < 50; x++) {
			for (int z = -50; z < 50; z++) {
				String r = WaterRest.rockAt(x, z);
				assertEquals(r, WaterRest.rockAt(x, z));
				seen.add(r);
			}
		}
		assertEquals(Set.of("minecraft:stone", "minecraft:tuff", "minecraft:andesite"), seen);
	}
}
