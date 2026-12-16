package dev.orbital.client.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.client.render.OrShading.Part;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The fork's own tests of {@code gfx/boxes/shading.rs} (the world's smooth ambient occlusion and block light of the boxes of one group),
 * ported to {@link OrShading}: the same boxes, the same hand-worked numbers. {@code OrShadingGoldenTest} compares it with the fork's code
 * itself on the machine's real boxes.
 */
class OrShadingTest {
	static final int UP = 1, EAST = 5;

	static Part part(float cx, float cy, float cz, float hx, float hy, float hz) {
		return new Part(cx, cy, cz, hx, hy, hz, 0, true, 0);
	}

	static Part cube(int x, int y, int z) {
		return part(x + 0.5f, y + 0.5f, z + 0.5f, 0.5f, 0.5f, 0.5f);
	}

	/** The occlusion on box 0's top at (u, v), with these boxes beside it (a floor block at the origin first). */
	static float top(List<Part> others, float u, float v) {
		List<Part> parts = new ArrayList<>();
		parts.add(cube(0, 0, 0));
		parts.addAll(others);
		OrShading.Result r = OrShading.shade(parts.toArray(new Part[0]));
		return OrShading.read(r, 0, UP, u, v)[0];
	}

	static void close(float got, float want) {
		assertEquals(want, got, 1.0e-5f);
	}

	@Test
	void wholeBlocksAreDarkenedAsTheWorldsAre() {
		close(top(List.of(), 0f, 0f), 1.0f);
		// the floor round it is flush: nothing
		close(top(List.of(cube(1, 0, 0), cube(-1, 0, -1)), 0f, 0f), 1.0f);
		// a block over one side: its two corners (1 + 1 + 0.2 + 0.2) / 4 with the wall going on past it, 0.8 alone
		List<Part> wall = List.of(cube(1, 1, -1), cube(1, 1, 0), cube(1, 1, 1));
		for (float z : new float[] {0f, 0.5f, 1f}) {
			close(top(wall, 1f, z), 0.6f);
			close(top(wall, 0f, z), 1.0f);
		}
		// blended across the face, as between its corners
		close(top(wall, 0.5f, 0.5f), 0.8f);
		close(top(List.of(cube(1, 1, 0)), 1f, 0f), 0.8f);
		close(top(List.of(cube(1, 1, 1)), 1f, 1f), 0.8f);
		// the inner corner of two walls: three of the four
		close(top(List.of(cube(1, 1, 0), cube(1, 1, 1), cube(0, 1, 1)), 1f, 1f), 0.4f);
		// never darker than that, however much is there
		close(top(List.of(cube(0, 1, 0), cube(1, 1, 0), cube(1, 1, 1), cube(0, 1, 1)), 1f, 1f), 0.4f);
	}

	@Test
	void boxesOverOneAnotherDarkenOnce() {
		// two boxes in the same place, and one long one against the same wall in two halves
		Part floor = part(0f, -0.5f, 0f, 4f, 0.5f, 4f);
		Part wall = part(2.5f, 0.5f, 0f, 0.5f, 0.5f, 4f);
		Part[] halves = {part(2.5f, 0.5f, -2f, 0.5f, 0.5f, 2f), part(2.5f, 0.5f, 2f, 0.5f, 0.5f, 2f)};
		List<List<Part>> sets = List.of(List.of(wall), List.of(wall, wall), List.of(halves), List.of(wall, halves[0], halves[1]));
		for (List<Part> others : sets) {
			List<Part> parts = new ArrayList<>();
			parts.add(floor);
			parts.addAll(others);
			OrShading.Result r = OrShading.shade(parts.toArray(new Part[0]));
			close(OrShading.read(r, 0, UP, 6f, 4f)[0], 0.6f);
			// a block off it, none
			assertEquals(1.0f, OrShading.read(r, 0, UP, 5f, 4f)[0]);
		}
		// what stands out only a little darkens only a little, and a flush box not at all
		OrShading.Result r = OrShading.shade(new Part[] {floor, part(2.5f, -0.35f, 0f, 0.5f, 0.5f, 4f)});
		close(OrShading.read(r, 0, UP, 6f, 4f)[0], 0.94f);
		r = OrShading.shade(new Part[] {floor, part(2.5f, -0.48f, 0f, 0.5f, 0.5f, 4f)});
		assertEquals(0, r.words()[0][UP]);
	}

	@Test
	void onlyASolidBoxOfTheSameGroupDarkens() {
		OrShading.Result r = OrShading.shade(new Part[] {cube(0, 0, 0), new Part(1.5f, 1.5f, 0.5f, 0.5f, 0.5f, 0.5f, 1, true, 0)});
		assertArrayEquals(new int[] {0, 0, 0, 0, 0, 0}, r.words()[0]);
		assertArrayEquals(new int[] {0, 0, 0, 0, 0, 0}, r.words()[1]);
		assertEquals(1, r.vec4s());
		// one with holes darkens nothing, but is darkened itself, as a grate is in the world
		r = OrShading.shade(new Part[] {cube(0, 0, 0), new Part(1.5f, 1.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0, false, 0)});
		assertArrayEquals(new int[] {0, 0, 0, 0, 0, 0}, r.words()[0]);
		assertTrue(java.util.Arrays.stream(r.words()[1]).anyMatch(w -> w != 0));
		r = OrShading.shade(new Part[0]);
		assertEquals(0, r.words().length);
		assertEquals(1, r.vec4s());
	}

	@Test
	void aBoxThatGivesLightLightsItsGroup() {
		Part lamp = new Part(0.5f, 1.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0, true, 15);
		Part floor = part(0f, 0.5f, 0f, 20f, 0.5f, 1f);
		OrShading.Result r = OrShading.shade(new Part[] {lamp, floor, new Part(0f, 0.5f, 0f, 20f, 0.5f, 1f, 1, true, 0)});
		// its own sides are at its level and not darkened by what is round it
		for (int d = 0; d < 6; d++) {
			assertArrayEquals(new float[] {1.0f, 15.0f}, OrShading.read(r, 0, d, 0.5f, 0.5f));
		}
		// the floor under it (from x = -20, z = -1: the lamp over u 20 to 21, v 1 to 2), a level less each block away
		assertEquals(15.0f, OrShading.read(r, 1, UP, 20.5f, 1.5f)[1]);
		assertEquals(12.0f, OrShading.read(r, 1, UP, 24.0f, 1.5f)[1]);
		assertEquals(11.0f, OrShading.read(r, 1, UP, 24.0f, 0.0f)[1]);
		assertEquals(0.0f, OrShading.read(r, 1, UP, 40.0f, 1.5f)[1]);
		// the floor's far end is out of reach, and another group has none of it
		assertArrayEquals(new int[] {0, 0, 0, 0, 0, 0}, r.words()[2]);
		assertEquals(0, r.words()[1][EAST]);
	}

	@Test
	void howeverManyBoxesASideKeepsToItsRoom() {
		List<Part> parts = new ArrayList<>();
		parts.add(part(0f, -0.5f, 0f, 40f, 0.5f, 40f));
		for (int x = 0; x < 20; x++) {
			for (int z = 0; z < 20; z++) {
				parts.add(new Part(x * 3f - 30f, 0.5f, z * 3f - 30f, 0.5f, 0.5f, 0.5f, 0, true, z == 0 ? 15 : 0));
			}
		}
		OrShading.Result r = OrShading.shade(parts.toArray(new Part[0]));
		int word = r.words()[0][UP];
		assertEquals(OrShading.MOST_OCCLUDERS, (word >> OrShading.OCCLUDERS_AT) & 31);
		assertEquals(OrShading.MOST_LIGHTS, (word >> OrShading.LIGHTS_AT) & 15);
		assertTrue(r.vec4s() < 400 * 6 * 2 * (OrShading.MOST_OCCLUDERS + OrShading.MOST_LIGHTS));
	}
}
