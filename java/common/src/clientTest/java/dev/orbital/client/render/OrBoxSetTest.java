package dev.orbital.client.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * A set of boxes as the card reads it ({@link OrBoxSet}, {@link OrFaces}'s pure part): which boxes are left out, how a group's pose is
 * made (the fork's own tests of {@code gfx/boxes.rs}, ported), where each word of an instance, a pose and a face lies in its texel buffer
 * (what {@code core/orblocks.vsh} and {@code .fsh} read), and how a block's faces are made from what its model draws (the fork's test of
 * {@code gfx/debris.rs}'s {@code faces}, ported).
 */
class OrBoxSetTest {
	static OrFaces.Block block(boolean holes, int light) {
		return new OrFaces.Block(new OrFaces.Face[12], holes, light);
	}

	static float[] sound(float x, float block, float group) {
		return new float[] {x, 0f, 0f, 0.5f, 1f, 2f, block, group};
	}

	static float[] concat(float[]... a) {
		int n = 0;
		for (float[] f : a) {
			n += f.length;
		}
		float[] out = new float[n];
		int at = 0;
		for (float[] f : a) {
			System.arraycopy(f, 0, out, at, f.length);
			at += f.length;
		}
		return out;
	}

	@Test
	void boxesThatCannotBeDrawnAreLeftOut() {
		List<OrFaces.Block> blocks = new ArrayList<>();
		blocks.add(block(false, 0));
		blocks.add(null);
		blocks.add(block(true, 0));
		List<float[]> list = new ArrayList<>();
		list.add(sound(0f, 0f, 0f));
		// (index, value): a value that is not a number or infinite, a half size that is not over 0, a block that is not there or past the palette's end, a group out of range
		int[][] at = {{1, 0}, {4, 1}, {3, 2}, {5, 3}, {6, 4}, {6, 5}, {6, 6}, {7, 7}, {7, 8}};
		float[] value = {Float.NaN, Float.POSITIVE_INFINITY, 0f, -1f, 1f, 3f, -1f, -1f, 512f};
		for (int i = 0; i < at.length; i++) {
			float[] bad = sound(1f, 0f, 0f);
			bad[at[i][0]] = value[i];
			list.add(bad);
		}
		list.add(sound(2f, 2f, 511f));
		list.add(new float[] {1f, 1f, 1f, 1f, 1f});
		float[] all = concat(list.toArray(new float[0][]));
		OrBoxSet set = OrBoxSet.build(blocks, all);
		assertEquals(2, set.count);
		assertArrayEquals(new int[] {0, 10}, set.source);
		assertEquals(512, set.groups);
		assertEquals(9, set.dropped);
		// the second box: the group 511 and the block 2 with its holes' bit
		ByteBuffer inst = set.instances;
		assertEquals(2f, inst.getFloat(4 * 16));
		assertEquals(511, inst.getInt(4 * 16 + 12));
		assertEquals(2 | OrBoxSet.HOLES, inst.getInt(5 * 16 + 12));
		// at most 4096 of them
		float[] many = new float[5000 * 8];
		for (int i = 0; i < 5000; i++) {
			System.arraycopy(sound(i, 0f, 3f), 0, many, i * 8, 8);
		}
		OrBoxSet big = OrBoxSet.build(blocks, many);
		assertEquals(4096, big.count);
		assertEquals(4, big.groups);
		assertEquals(4095f, big.instances.getFloat(4095 * 4 * 16));
		assertEquals(904, big.dropped);
		assertEquals(0, OrBoxSet.build(blocks, new float[0]).groups);
	}

	@Test
	void anInstanceIsFourTexelsAndItsSidesWordsAreTheShadingsOwn() {
		List<OrFaces.Block> blocks = List.of(block(false, 0), block(false, 15));
		// a floor, and a lamp over it, the same group
		float[] boxes = concat(new float[] {0f, -0.5f, 0f, 4f, 0.5f, 4f, 0f, 7f}, new float[] {1f, 0.5f, 2f, 0.5f, 0.5f, 0.5f, 1f, 7f});
		OrBoxSet set = OrBoxSet.build(blocks, boxes);
		assertEquals(2, set.count);
		assertEquals(8, set.groups);
		ByteBuffer b = set.instances;
		assertEquals(2 * OrBoxSet.INSTANCE_TEXELS * 16, b.limit());
		// the lamp: the middle and the group, the half sizes and the block, the six words, two spare
		int o = OrBoxSet.INSTANCE_TEXELS * 16;
		assertArrayEquals(new float[] {1f, 0.5f, 2f}, new float[] {b.getFloat(o), b.getFloat(o + 4), b.getFloat(o + 8)});
		assertEquals(7, b.getInt(o + 12));
		assertArrayEquals(new float[] {0.5f, 0.5f, 0.5f}, new float[] {b.getFloat(o + 16), b.getFloat(o + 20), b.getFloat(o + 24)});
		assertEquals(1, b.getInt(o + 28));
		for (int d = 0; d < 6; d++) {
			assertEquals(set.shaded.words()[1][d], b.getInt(o + 32 + d * 4), "side " + d);
		}
		assertEquals(0, b.getInt(o + 56));
		assertEquals(0, b.getInt(o + 60));
		// the floor's top is lit by the lamp (the lamp's block gives light 15): its word is not 0, and points inside the data
		int word = set.shaded.words()[0][1];
		assertTrue((word >> OrShading.LIGHTS_AT & 15) >= 1);
		assertTrue((word & ((1 << OrShading.FIRST_BITS) - 1)) < set.shaded.vec4s());
		// the data is the shading's, as floats
		assertEquals(set.shaded.vec4s() * 16, set.shading.limit());
		assertEquals(set.shaded.data()[0], set.shading.getFloat(0));
		// each block's faces: OrFaces.BLOCK_TEXELS texels of 16 bytes
		assertEquals(2 * OrFaces.BLOCK_TEXELS * 16, set.faces.limit());
	}

	@Test
	void aGroupIsDrawnWhereItIsPosed() {
		float[] p = new float[8];
		OrBoxSet.pose(new float[] {1f, 2f, 3f, 0f, 0f, 0f, 2f, 0.75f}, 0, p, 0);
		assertArrayEquals(new float[] {1f, 2f, 3f, 0.75f, 0f, 0f, 0f, 1f}, p);
		// a glow under 0 is none
		OrBoxSet.pose(new float[] {0f, 0f, 0f, 1f, 0f, 0f, 0f, -4f}, 0, p, 0);
		assertEquals(0f, p[3]);
		// (asked to, it keeps the size a turn 2 to 3 long carries)
		OrBoxSet.pose(new float[] {0f, 0f, 0f, 0f, 0f, 0f, 2.25f, 0f}, 0, p, 0, true);
		assertEquals(2.25f, p[7]);
		// a quaternion however long or short is its turn
		for (float scale : new float[] {1.0e-30f, 3.0e38f}) {
			OrBoxSet.pose(new float[] {0f, 0f, 0f, 0f, scale, 0f, 0f, 0f}, 0, p, 0);
			assertArrayEquals(new float[] {0f, 1f, 0f, 0f}, new float[] {p[4], p[5], p[6], p[7]});
		}
		// not drawn: no turn, a value that is not a number, past the end
		OrBoxSet.pose(new float[] {1f, 2f, 3f, 0f, 0f, 0f, 0f, 1f}, 0, p, 0);
		assertArrayEquals(new float[8], p);
		for (int at = 0; at < 8; at++) {
			float[] g = {0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f};
			g[at] = Float.NaN;
			OrBoxSet.pose(g, 0, p, 0);
			assertArrayEquals(new float[8], p, "NaN at " + at);
		}
		float[] list = new float[15];
		list[6] = 1f;
		OrBoxSet.pose(list, 0, p, 0);
		assertEquals(1f, p[7]);
		OrBoxSet.pose(list, 1, p, 0);
		assertArrayEquals(new float[8], p);
		OrBoxSet.pose(list, 2, p, 0);
		assertArrayEquals(new float[8], p);
	}

	@Test
	void theGroupsPosesAreTwoTexelsEachAndSayWhetherAnyIsDrawn() {
		float[] poses = concat(new float[] {0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f}, new float[] {5f, 6f, 7f, 0f, 1f, 0f, 0f, 2f});
		ByteBuffer out = ByteBuffer.allocate(3 * OrBoxSet.POSE_TEXELS * 16).order(ByteOrder.nativeOrder());
		assertTrue(OrBoxSet.poses(poses, 3, out));
		assertEquals(3 * OrBoxSet.POSE_TEXELS * 16, out.position());
		// group 1: position and glow, then the turn
		assertArrayEquals(new float[] {5f, 6f, 7f, 2f}, new float[] {out.getFloat(32), out.getFloat(36), out.getFloat(40), out.getFloat(44)});
		assertArrayEquals(new float[] {0f, 1f, 0f, 0f}, new float[] {out.getFloat(48), out.getFloat(52), out.getFloat(56), out.getFloat(60)});
		// group 0 and group 2 (past the end of the poses): all zeros, not drawn
		for (int i = 0; i < 8; i++) {
			assertEquals(0f, out.getFloat(i * 4));
			assertEquals(0f, out.getFloat(64 + i * 4));
		}
		// nothing posed: nothing drawn
		out.clear();
		assertFalse(OrBoxSet.poses(new float[0], 3, out));
	}

	// ---- a block's faces from what its model draws (gfx/debris.rs's tests, ported) ----

	static OrFaces.Sprite sprite(float layer) {
		return new OrFaces.Sprite(layer * 0.1f, 0f, 0.1f, 0.1f, false);
	}

	static OrFaces.Drawn drawn(float layer, int tintKind) {
		return new OrFaces.Drawn(sprite(layer), new float[] {0f, 0f, 1f, 1f}, 0f, new float[] {0f, 1f, 1f, 0f, 0f, -1f}, tintKind, 0, false);
	}

	static List<List<OrFaces.Drawn>> sides() {
		List<List<OrFaces.Drawn>> s = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			s.add(new ArrayList<>());
		}
		return s;
	}

	@Test
	void aBlockTakesItsFacesAndTints() {
		List<List<OrFaces.Drawn>> s = sides();
		// the top tinted by the grass, the north side a plain face with the grass's overlay laid over it
		s.get(1).add(drawn(1, OrFaces.T_GRASS));
		s.get(2).add(drawn(2, OrFaces.T_NONE));
		s.get(2).add(drawn(3, OrFaces.T_GRASS));
		OrFaces.Sprites grass = new OrFaces.Sprites(s, sprite(9), OrFaces.T_NONE, 0);
		OrFaces.Face[] out = OrFaces.faces(grass, 0);
		assertEquals(OrFaces.PLAINS_GRASS, out[2].tint());
		assertEquals(0f, out[2].originU());
		assertEquals(1f, out[2].originV());
		assertArrayEquals(new float[] {1f, 0f, 0f, -1f}, out[2].map());
		assertEquals(sprite(1).u0(), out[2].rect()[0]);
		assertEquals(0xFFFFFF, out[4].tint());
		assertEquals(OrFaces.PLAINS_GRASS, out[5].tint());
		assertEquals(sprite(3).u0(), out[5].rect()[0]);
		assertNull(out[3]);
		// a side with nothing: the particle's picture, the way up it is
		assertEquals(sprite(9).u0(), out[0].rect()[0]);
		assertEquals(sprite(9).u0(), out[6].rect()[0]);
		assertArrayEquals(new float[] {1f, 0f, 0f, 1f}, out[0].map());
		assertArrayEquals(new float[] {1f, 0f, 0f, -1f}, out[6].map());
		assertEquals(1f, out[6].originV());
		// the mod's own tint goes where the block has a tint source, and nowhere else
		OrFaces.Face[] given = OrFaces.faces(grass, 0x123456);
		assertEquals(0x123456, given[2].tint());
		assertEquals(0xFFFFFF, given[4].tint());
		assertEquals(0x123456, given[5].tint());
		// a block with neither faces nor a particle draws nothing
		assertNull(OrFaces.faces(new OrFaces.Sprites(sides(), null, OrFaces.T_NONE, 0), 0));
		// a fern: only its particle picture, in the colour the block has
		OrFaces.Face[] fern = OrFaces.faces(new OrFaces.Sprites(sides(), sprite(9), OrFaces.T_GRASS, 0), 0);
		assertEquals(OrFaces.PLAINS_GRASS, fern[0].tint());
		assertEquals(OrFaces.PLAINS_GRASS, fern[10].tint());
		// an overlay on another rectangle is not laid over the first
		List<List<OrFaces.Drawn>> s2 = sides();
		s2.get(3).add(drawn(1, OrFaces.T_NONE));
		s2.get(3).add(new OrFaces.Drawn(sprite(2), new float[] {0f, 0f, 0.5f, 1f}, 0f, new float[] {0f, 0f, 1f, 0f, 0f, 1f}, OrFaces.T_NONE, 0, false));
		for (int i : new int[] {0, 1, 2, 4, 5}) {
			s2.get(i).add(drawn(1, OrFaces.T_NONE));
		}
		assertNull(OrFaces.faces(new OrFaces.Sprites(s2, null, OrFaces.T_NONE, 0), 0)[7]);
		assertTrue(OrFaces.air("air") && OrFaces.air("minecraft:cave_air") && OrFaces.air("void_air[]") && !OrFaces.air("minecraft:oak_stairs"));
	}

	@Test
	void aBlockHasHolesWhereItsFirstFacesCutOutAndIsSolidWhenNothingIsSeenThrough() {
		OrFaces.Sprite cut = new OrFaces.Sprite(0f, 0f, 0.1f, 0.1f, true);
		List<List<OrFaces.Drawn>> s = sides();
		for (List<OrFaces.Drawn> side : s) {
			side.add(new OrFaces.Drawn(cut, new float[] {0f, 0f, 1f, 1f}, 0f, new float[] {0f, 0f, 1f, 0f, 0f, 1f}, OrFaces.T_NONE, 0, false));
		}
		OrFaces.Sprites grate = new OrFaces.Sprites(s, cut, OrFaces.T_NONE, 0);
		assertTrue(OrFaces.holes(grate));
		// a translucent face is drawn solid and does not count as a hole, but is seen through
		List<List<OrFaces.Drawn>> w = sides();
		for (List<OrFaces.Drawn> side : w) {
			side.add(new OrFaces.Drawn(cut, new float[] {0f, 0f, 1f, 1f}, 0f, new float[] {0f, 0f, 1f, 0f, 0f, 1f}, OrFaces.T_WATER, 0, true));
		}
		OrFaces.Sprites water = new OrFaces.Sprites(w, cut, OrFaces.T_WATER, 0);
		assertFalse(OrFaces.holes(water));
		assertFalse(new OrFaces.Block(OrFaces.faces(water, 0), false, 0).solid());
		assertFalse(new OrFaces.Block(OrFaces.faces(grate, 0), true, 0).solid());
		List<List<OrFaces.Drawn>> st = sides();
		for (List<OrFaces.Drawn> side : st) {
			side.add(drawn(1, OrFaces.T_NONE));
		}
		assertTrue(new OrFaces.Block(OrFaces.faces(new OrFaces.Sprites(st, sprite(1), OrFaces.T_NONE, 0), 0), false, 0).solid());
	}

	@Test
	void aFaceIsThreeTexelsAndANoneIsFlagged() {
		OrFaces.Face f = new OrFaces.Face(new float[] {1f, 2f, 3f, 4f}, 0.25f, 0.5f, new float[] {0.1f, 0.2f, 0.3f, 0.4f}, 0xABCDEF, true);
		OrFaces.Face[] faces = new OrFaces.Face[12];
		faces[0] = f;
		ByteBuffer b = ByteBuffer.allocate(OrFaces.BLOCK_TEXELS * 16).order(ByteOrder.nativeOrder());
		OrFaces.put(new OrFaces.Block(faces, false, 0), b);
		assertEquals(OrFaces.BLOCK_TEXELS * 16, b.position());
		assertArrayEquals(new float[] {1f, 2f, 3f, 4f}, new float[] {b.getFloat(0), b.getFloat(4), b.getFloat(8), b.getFloat(12)});
		assertEquals(0.25f, b.getFloat(16));
		assertEquals(0.5f, b.getFloat(20));
		assertEquals(0xABCDEF, b.getInt(24));
		assertEquals(OrFaces.FLAG_TRANSLUCENT, b.getInt(28));
		assertEquals(0.3f, b.getFloat(32 + 8));
		// the second face is none: its flags word says so (texel 4's w)
		assertEquals(OrFaces.FLAG_NONE, b.getInt(4 * 16 + 12));
		assertEquals(OrFaces.FLAG_NONE, b.getInt((OrFaces.BLOCK_TEXELS - 2) * 16 + 12));
		// a block that is not there is twelve of them
		ByteBuffer n = ByteBuffer.allocate(OrFaces.BLOCK_TEXELS * 16).order(ByteOrder.nativeOrder());
		OrFaces.put(null, n);
		for (int i = 0; i < 12; i++) {
			assertEquals(OrFaces.FLAG_NONE, n.getInt((i * OrFaces.TEXELS + 1) * 16 + 12));
		}
	}
}
