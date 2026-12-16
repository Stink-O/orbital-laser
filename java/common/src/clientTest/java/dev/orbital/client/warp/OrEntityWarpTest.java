package dev.orbital.client.warp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.core.BlockPos;
import org.joml.Quaternionf;
import org.junit.jupiter.api.Test;

/**
 * The Orrery's entities' carry (ORRERY job D3) with no strike on: every hook the game's classes call is one test and nothing else, so with the warp off,
 * under another laser, or with the switch off, the game draws as it did. (The rule itself is tested without the game in dev.orbital.orrery.OrCarryTest; the
 * hooks in a real client by tools/ctest.sh orentities.)
 */
class OrEntityWarpTest {
	@Test
	void withNoStrikeEveryHookDoesNothing() {
		assertFalse(OrEntityWarp.live, "not live before an Orrery's warp has handed it a frame");
		// (a null entity, renderer and frustum would fail if anything but the one test were done)
		assertEquals(-1, OrEntityWarp.cull(null, null, null, 0.0, 0.0, 0.0, 0.0f), "the game's own culling decides");
		assertEquals(-1, OrEntityWarp.islandOfBlock(new BlockPos(1, 2, 3)));
		assertEquals(-1.0, OrEntityWarp.distanceToSqr(null, null), "the game's own distance");
		Quaternionf q = new Quaternionf(0.1f, 0.2f, 0.3f, 0.9f);
		assertSame(q, OrEntityWarp.billboard(q), "a name tag keeps the camera's own turn");
		OrEntityWarp.tag(null, null);
		OrEntityWarp.carried();
		OrEntityWarp.stop();
		OrEntityWarp.end();
		assertFalse(OrEntityWarp.live);
	}
}
