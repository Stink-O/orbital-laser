package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

/**
 * The passes' depth to place on a Mac (no ARB_clip_control: the game's projection is OpenGL's -1 to 1) and elsewhere (0 to 1),
 * worked as the passes do it (strike.fsh's view_position, linear_depth) from the depth OpenGL stores.
 */
class DepthRangeTest {
	static final float FOV = (float) Math.toRadians(70.0), ASPECT = 16f / 9f, NEAR = 0.05f, FAR = 512f;

	/** The game's projection (Projection.getMatrix: near and far swapped, reversed depth) in its device's range. */
	static Matrix4f game(boolean zeroToOne) {
		return new Matrix4f().setPerspective(FOV, ASPECT, FAR, NEAR, zeroToOne);
	}

	/** The depth OpenGL stores for view-space point `v` drawn with `proj` (window depth: the 0..1 clip z, or half the -1..1 one plus a half). */
	static float stored(Matrix4f proj, Vector4f v, boolean zeroToOne) {
		Vector4f c = proj.transform(new Vector4f(v));
		float ndc = c.z / c.w;
		return zeroToOne ? ndc : ndc * 0.5f + 0.5f;
	}

	/** strike.fsh's view_position: the depth as the clip z, through the inverse projection the pass is handed. */
	static Vector4f place(Matrix4f handed, Matrix4f drawnWith, Vector4f v, float depth) {
		Vector4f c = drawnWith.transform(new Vector4f(v));
		Vector4f p = new Matrix4f(handed).invert().transform(new Vector4f(c.x / c.w, c.y / c.w, depth, 1f));
		return p.div(p.w);
	}

	@Test
	void macDepthComesBackWherePointWas() {
		Matrix4f mac = game(false);
		for (float z : new float[] {-1f, -10f, -50f, -200f, -500f}) {
			Vector4f v = new Vector4f(3f, -2f, z, 1f);
			float d = stored(mac, v, false);
			// (before: the game's matrix as it is, which puts the point far off)
			Vector4f before = place(mac, mac, v, d);
			// (now: the same matrix in the 0..1 range)
			Vector4f now = place(DepthRange.toZeroToOne(mac, false), mac, v, d);
			assertEquals(z, now.z, Math.abs(z) * 1e-3f, "z " + z);
			assertEquals(3f, now.x, 0.01f + Math.abs(z) * 1e-4f);
			assertTrue(Math.abs(before.z - z) > Math.abs(z) * 0.4f, "the old way was off at z " + z + ": " + before.z);
		}
	}

	@Test
	void macDepthIsTheZeroToOneDepth() {
		// (the numbers in the depth buffer are the same either way: linear_depth, n f / (d (f - n) + n), holds on a Mac as it is)
		Matrix4f mac = game(false), pc = game(true);
		for (float z : new float[] {-1f, -10f, -50f, -200f, -500f}) {
			Vector4f v = new Vector4f(0f, 0f, z, 1f);
			float dm = stored(mac, v, false), dp = stored(pc, v, true);
			assertEquals(dp, dm, 1e-6f);
			assertEquals(-z, NEAR * FAR / (dm * (FAR - NEAR) + NEAR), Math.abs(z) * 1e-3f);
		}
	}

	@Test
	void macMatrixBecomesThePcsAndThePcsIsUntouched() {
		Matrix4f mac = DepthRange.toZeroToOne(game(false), false), pc = game(true);
		for (int i = 0; i < 16; i++) {
			assertEquals(pc.get(i / 4, i % 4), mac.get(i / 4, i % 4), 1e-6f * Math.max(1f, Math.abs(pc.get(i / 4, i % 4))), "m" + i / 4 + i % 4);
		}
		assertTrue(DepthRange.toZeroToOne(pc, true).equals(pc));
	}
}
