package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.orrery.OrRender.Box;
import dev.orbital.orrery.OrRender.GroupPose;
import dev.orbital.orrery.OrRender.Palette;
import dev.orbital.orrery.OrRender.Piece;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The renderer's data as the fork takes it (the floats' order and strides), the fake that records the calls, and the palettes the machine and the rubble give. */
class OrRenderTest {
	@Test
	void theFloatsAreTheForksInTheForksOrder() {
		Box b = new Box(1f, 2f, 3f, 0.5f, 0.25f, 0.125f, 4, 7);
		float[] a = Box.pack(List.of(b, b));
		assertEquals(16, a.length);
		assertArrayEquals(new float[] {1f, 2f, 3f, 0.5f, 0.25f, 0.125f, 4f, 7f}, java.util.Arrays.copyOf(a, 8));
		assertEquals(b, Box.at(a, 1));
		assertEquals(2, Box.count(a));
		GroupPose p = new GroupPose(1f, 2f, 3f, 0f, 0f, 0f, 1f, 0.5f);
		float[] pa = GroupPose.pack(List.of(GroupPose.HIDDEN, p));
		assertEquals(p, GroupPose.at(pa, 1));
		assertEquals(GroupPose.HIDDEN, GroupPose.at(pa, 5), "a group past the end is not drawn");
		Piece c = new Piece(1f, 2f, 3f, 4f, 5f, 6f, 7f, 8f, 9f, 10f, 11, 12f, 13f, 14f);
		float[] ca = Piece.pack(List.of(c));
		assertEquals(14, ca.length);
		for (int i = 0; i < 14; i++) {
			assertEquals(i + 1f, ca[i], "float " + i + " of a piece");
		}
		assertEquals(c, Piece.at(ca, 0));
		assertEquals(OrDebris.STRIDE, Piece.STRIDE);
	}

	@Test
	void theFakeWritesDownTheCallsAndHoldsWhatTheEngineWould() {
		FakeOrRender r = new FakeOrRender();
		Palette pal = Palette.plain(List.of("minecraft:copper_block", "minecraft:gold_block"));
		float[] boxes = Box.pack(List.of(new Box(0, 0, 0, 1, 1, 1, 0, 0), new Box(0, 2, 0, 1, 1, 1, 1, 3)));
		r.setBoxes(pal, boxes);
		assertEquals(2, r.boxCount());
		assertEquals(List.of(0, 3), r.groupsNotPosed(), "nothing is drawn until its group is posed");
		r.setBoxPoses(10.5, 64.0, -3.5, GroupPose.pack(List.of(new GroupPose(0, 0, 0, 0, 0, 0, 1, 0f), GroupPose.HIDDEN, GroupPose.HIDDEN,
				new GroupPose(0, 5, 0, 0, 0, 0, 1, 1f))));
		assertEquals(2, r.posedGroups());
		assertEquals(List.of(), r.groupsNotPosed());
		assertNull(r.overLimits());
		r.setDebris(10.5, 64.0, -3.5, OrDebris.palette(), Piece.pack(List.of(new Piece(0, 0, 0, 0, 1, 1, 1, 10, 0.5f, 3, 2, -5, 5, 0))));
		r.setDebrisClock(1.25f);
		assertEquals(1.25f, r.debrisClock);
		assertEquals(List.of("setBoxes", "setBoxPoses", "setDebris", "setDebrisClock"), r.calls.stream().map(FakeOrRender.Call::what).toList());
		boxes[0] = 99f;
		assertEquals(0f, r.boxes[0], "the fake keeps its own copy");
		r.clear();
		assertEquals(0, r.boxCount());
		assertEquals(0f, r.debrisClock);
		assertEquals(1, r.clears);
	}

	@Test
	void whatIsOverTheEnginesLimitsIsSaid() {
		FakeOrRender r = new FakeOrRender();
		r.setBoxes(Palette.plain(List.of("minecraft:stone")), new float[(OrRender.MAX_BOXES + 1) * Box.STRIDE]);
		assertTrue(r.overLimits().contains("boxes"));
		r.clear();
		r.setBoxes(Palette.plain(List.of("minecraft:stone")), Box.pack(List.of(new Box(0, 0, 0, 1, 1, 1, 0, OrRender.MAX_GROUPS))));
		assertTrue(r.overLimits().contains("out of range"));
		assertThrows(IllegalArgumentException.class, () -> new Palette(List.of("a"), new int[0]));
	}

	@Test
	void thePalettesTheMachineAndTheRubbleGive() {
		assertEquals(11, OrMachine.palette().blocks().size());
		assertEquals(OrMachine.PALETTE.size(), OrMachine.WRECK_AS.size());
		assertEquals(21, OrDebris.palette().blocks().size());
		assertEquals("minecraft:water", OrDebris.palette().blocks().get(OrDebris.WATER));
		assertEquals(0x3F76E4, OrDebris.palette().tints()[OrDebris.WATER]);
		assertTrue(OrDebris.palette().blocks().size() <= OrRender.MAX_PALETTE && OrMachine.palette().blocks().size() <= OrRender.MAX_PALETTE);
		assertEquals(194, OrMachine.GROUPS);
		assertTrue(OrMachine.GROUPS <= OrRender.MAX_GROUPS);
	}
}
