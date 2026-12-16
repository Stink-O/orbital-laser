package dev.orbital;

import dev.orbital.world.edit.Spans;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * [rcfix] The release-candidate check's server fixes (2026-12-08): the world's floor kept by the block edit engine (`Spans.floorKept`,
 * rc-check problem 1: a Nuke fired down a shaft dug through bedrock), and a strike's thrown blocks tagged as its own as they are run
 * (`StrikeCommands.tagThrow`, problem 5: the end-of-strike tidy put down falling blocks that were not the strike's). The in-world
 * checks are the server game tests (`-Porbital.test.pit=1`: every laser fired down a Plasma's shaft, the floor checked).
 */
class FloorAndThrowsTest {
	@Test
	void theFloorIsKept() {
		// (the overworld: a run of air from under the world up stops a block over its floor)
		Assertions.assertEquals(-63, Spans.floorKept(-64, 319));
		Assertions.assertEquals(-63, Spans.clampLow(-96, 70, Spans.floorKept(-64, 319), 319));
		Assertions.assertEquals(Integer.MAX_VALUE, Spans.clampLow(-70, -64, Spans.floorKept(-64, 319), 319));
		Assertions.assertEquals(-60, Spans.clampLow(-60, 70, Spans.floorKept(-64, 319), 319));
		// (the Nether and the End: their lowest layer kept the same way; a world one block high keeps nothing back)
		Assertions.assertEquals(1, Spans.floorKept(0, 255));
		Assertions.assertEquals(5, Spans.floorKept(5, 5));
	}

	@Test
	void aThrowIsTaggedAsItIsRun() {
		String tag = "orbitallaser.throw.abc";
		String c = "summon minecraft:falling_block 10.25 70.00 -3.50 {BlockState:{Name:\"minecraft:dirt\"},Time:1,DropItem:0b,Motion:[0.100d,0.500d,0.000d]}";
		Assertions.assertEquals("summon minecraft:falling_block 10.25 70.00 -3.50 {Tags:[\"orbitallaser.throw.abc\"],BlockState:{Name:\"minecraft:dirt\"},Time:1,"
				+ "DropItem:0b,Motion:[0.100d,0.500d,0.000d]}", StrikeCommands.tagThrow(c, tag));
		// (through `execute ... run`, as Plan.surf and the Supercell's are)
		String e = "execute positioned 4 0 9 positioned over motion_blocking_no_leaves run summon minecraft:falling_block ~ ~0.5 ~ {BlockState:{Name:\"minecraft:sand\"}}";
		Assertions.assertTrue(StrikeCommands.tagThrow(e, tag).endsWith("run summon minecraft:falling_block ~ ~0.5 ~ {Tags:[\"orbitallaser.throw.abc\"],"
				+ "BlockState:{Name:\"minecraft:sand\"}}"));
		// (an empty compound, and a summon with none: the first tagged, the second left as it is)
		Assertions.assertEquals("summon minecraft:falling_block 1 2 3 {Tags:[\"t\"]}", StrikeCommands.tagThrow("summon minecraft:falling_block 1 2 3 {}", "t"));
		Assertions.assertEquals("summon minecraft:falling_block 1 2 3", StrikeCommands.tagThrow("summon minecraft:falling_block 1 2 3", "t"));
		// (other summons and commands are not touched)
		String boat = "summon minecraft:oak_boat 1 2 3 {Rotation:[0f,0f]}";
		Assertions.assertEquals(boat, StrikeCommands.tagThrow(boat, tag));
		String fill = "fill 0 -64 0 4 70 4 minecraft:air";
		Assertions.assertEquals(fill, StrikeCommands.tagThrow(fill, tag));
	}
}
