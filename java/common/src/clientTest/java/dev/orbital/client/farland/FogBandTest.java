package dev.orbital.client.farland;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The render distance's fog numbers with a mod's fog shape coded into them (Sodium Extra) are read as blocks, and plain ones left alone. */
class FogBandTest {
	@Test
	void onlyACodedShapeIsTakenOff() {
		float b = 1048576f;
		assertEquals(0f, FarLand.fogBand(172.8f, 192f));
		assertEquals(0f, FarLand.fogBand(1e6f, 1e6f));
		assertEquals(0f, FarLand.fogBand(Float.MAX_VALUE, Float.MAX_VALUE));
		for (int i = 1; i <= 3; i++) {
			assertEquals(i * b, FarLand.fogBand(i * b + 172.5f, i * b + 192f));
		}
		assertEquals(0f, FarLand.fogBand(172.8f, b + 5f));
		assertEquals(0f, FarLand.fogBand(4f * b, 4f * b));
	}
}
