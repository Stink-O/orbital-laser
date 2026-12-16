package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

/** SteadyEye: the bob's shift of the eye taken out of the level's projection, its tilt kept, nothing else changed. */
class SteadyEyeTest {
	/** The game's projection as 26.3 builds it (fov 70, 16:9, near 0.05, far 512), in either depth range. */
	private static Matrix4f game(boolean zeroToOne) {
		return new Matrix4f().setPerspective((float) Math.toRadians(70), 16f / 9f, 0.05f, 512f, zeroToOne);
	}

	/** A walking bob as GameRenderer.bobView makes it: a shift then a roll and a pitch of a few degrees. */
	private static Matrix4f bob(float x, float y, float rollDeg, float pitchDeg) {
		return new Matrix4f().translate(x, y, 0f).rotateZ((float) Math.toRadians(rollDeg)).rotateX((float) Math.toRadians(pitchDeg));
	}

	private static void assertMatrix(Matrix4f want, Matrix4f got, float eps) {
		for (int c = 0; c < 4; c++) {
			for (int r = 0; r < 4; r++) {
				assertEquals(want.get(c, r), got.get(c, r), eps, "m" + c + r);
			}
		}
	}

	@Test
	void noBobLeavesItAsItIs() {
		for (boolean z01 : new boolean[] {true, false}) {
			Matrix4f p = game(z01);
			assertMatrix(p, SteadyEye.of(p), 0f);
		}
	}

	@Test
	void theShiftGoesTheTiltStays() {
		for (boolean z01 : new boolean[] {true, false}) {
			Matrix4f p = game(z01);
			Matrix4f b = bob(0.04f, -0.09f, 1.7f, 2.9f);
			Matrix4f level = new Matrix4f(p).mul(b);
			// (the tilt alone: the bob's turn without its shift)
			Matrix4f tiltOnly = new Matrix4f(p).mul(new Matrix4f(b).setTranslation(0f, 0f, 0f));
			assertMatrix(tiltOnly, SteadyEye.of(level), 2e-4f);
		}
	}

	/** The point of it: a point near the eye and one far out on a pixel's ray lie in one direction from the eye the passes assume. */
	@Test
	void nearAndFarPointsAgreeOnDirection() {
		// (reversed depth, as the game draws and the passes read it: near 1, far 0; depth 0.5 a tenth of a block out, 2e-5 far off)
		Matrix4f reversed = new Matrix4f().m22(-1f).m32(1f).mul(game(true));
		Matrix4f level = reversed.mul(bob(0.06f, -0.1f, 2f, 3f));
		Matrix4f inv = SteadyEye.of(level).invert();
		Matrix4f bobbedInv = new Matrix4f(level).invert();
		for (float[] ndc : new float[][] {{0f, 0f}, {0.7f, 0.4f}, {-0.9f, -0.6f}}) {
			Vector3f near = point(inv, ndc, 0.5f), far = point(inv, ndc, 2e-5f);
			float off = (float) Math.toDegrees(near.normalize().angle(far.normalize()));
			assertTrue(off < 0.01f, "steady: near and far rays " + off + " degrees apart");
			// (and with the shift in, as before: a swing of degrees, which is what rocked with the hand)
			Vector3f nb = point(bobbedInv, ndc, 0.5f), fb = point(bobbedInv, ndc, 2e-5f);
			assertTrue(Math.toDegrees(nb.normalize().angle(fb.normalize())) > 10.0, "the bobbed projection's swing");
		}
	}

	/**
	 * What the passes rebuild from the depth through the steady matrix is the point the game drew, less the eye's shift, the same for
	 * every pixel and every depth (`eye`: what StrikeFrame hands the Tsunami's pass in camera_rest, so its wet ground reads the world's
	 * own heights: a block's top at a whole number, which the bob had a tenth of a block off in step with every step).
	 */
	@Test
	void whatTheyRebuildIsOffByTheEyeAndNothingElse() {
		Matrix4f reversed = new Matrix4f().m22(-1f).m32(1f).mul(game(true));
		Matrix4f level = reversed.mul(bob(0.05f, -0.1f, 2f, 3f));
		Vector3f eye = SteadyEye.eye(level);
		assertTrue(eye != null && eye.length() > 0.05f, "the bob's eye is found");
		Matrix4f steady = SteadyEye.of(level).invert();
		Matrix4f bobbed = new Matrix4f(level).invert();
		for (float[] ndc : new float[][] {{0f, 0f}, {0.7f, 0.4f}, {-0.9f, -0.6f}, {0.2f, -0.95f}}) {
			for (float depth : new float[] {0.05f, 0.01f, 0.001f}) {
				Vector3f want = point(bobbed, ndc, depth).sub(eye);
				Vector3f got = point(steady, ndc, depth);
				assertEquals(0f, want.distance(got) / Math.max(1f, want.length()), 2e-4f, "ndc " + ndc[0] + "," + ndc[1] + " depth " + depth);
			}
		}
		// (and the eye is where the bob put it: the shift's opposite, up a tenth of a block as the geometry goes down)
		assertEquals(-0.05f, eye.x, 0.01f);
		assertEquals(0.1f, eye.y, 0.01f);
	}

	@Test
	void aMatrixThatIsNotThePerspectiveIsKept() {
		Matrix4f ortho = new Matrix4f().setOrtho(-10, 10, -10, 10, 0.1f, 100f);
		assertMatrix(ortho, SteadyEye.of(ortho), 0f);
		Matrix4f farShift = new Matrix4f(game(true)).translate(5f, 0f, 0f);
		assertMatrix(farShift, SteadyEye.of(farShift), 0f);
	}

	private static Vector3f point(Matrix4f inv, float[] ndc, float depth) {
		Vector4f v = inv.transform(new Vector4f(ndc[0], ndc[1], depth, 1f));
		return new Vector3f(v.x / v.w, v.y / v.w, v.z / v.w);
	}
}
