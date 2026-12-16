package dev.orbital;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

/**
 * The level's projection without the walking bob's shift of the eye, for everything the mod draws from the game's depth (the strike
 * passes, the depth merges, the far land). Its tilt is kept.
 *
 * The game draws the level with its projection times the bob (GameRenderer: bobView and bobHurt, a turn and a shift of a tenth of a
 * block or so, in step with the hand). The passes came from Horizon, which has no bob: they take a pixel's direction from a point a
 * tenth of a block in front of the eye (depth 0.5 in their range), and some work out the sky's, the sun's and the far ground's
 * directions so. With the eye shifted, those directions swung by many degrees with every step, so beams, suns, painted skies, dust
 * on the far ground and the far land itself rocked with the hand (2026-12-11 and 12-12). Handing them the projection with the eye
 * put back where the camera is, each pixel's ray goes out from the eye they assume, through every point on it, near or far: every
 * direction is right at once, whatever a pass does with it, and no pass needs changing. The cost: what the passes rebuild from the
 * depth lies off by the shift itself (a tenth of a block at most), the same for every pixel: a point the game drew at {@code W} comes
 * back as {@code W} less the shift (the passes' rays all leave the eye the matrix puts back, which is where they are right). A pass that
 * needs the world's own coordinates, not only its directions, puts the shift back: the Tsunami's wet ground reads a block's top at a
 * whole number of blocks high, and with every point a tenth of a block low in step with each step, it flashed on and off as the player
 * walked (2026-12-14: StrikeFrame hands that pass the eye's real place in camera_rest).
 */
public final class SteadyEye {
	private SteadyEye() {}

	/** The most the eye is taken to be shifted (blocks): past it the matrix is not the game's perspective with a bob, and is kept. */
	static final float MAX_SHIFT = 2f;

	/**
	 * `level` (a perspective projection times a turn and a shift of the eye) with the shift taken out: `level` times a move by the eye's
	 * place `e`, the point it takes to x = y = w = 0 (rows 0, 1 and 3 of level * (e, 1) are 0). Without a shift it is `level` as it is.
	 * A new matrix either way. Whether the depth range is -1..1 or 0..1 makes no odds (only row 2 differs).
	 */
	public static Matrix4f of(Matrix4fc level) {
		return of(level, eye(level));
	}

	/** The same, with the eye `e` as `eye(level)` told it (null: none), for a caller that keeps it. */
	public static Matrix4f of(Matrix4fc level, Vector3f e) {
		Matrix4f out = new Matrix4f(level);
		if (e == null) {
			return out;
		}
		return out.translate(e);
	}

	/** Where `level`'s eye is (in the space it projects from), or null if it can't be told (not a perspective, or shifted past MAX_SHIFT). */
	public static Vector3f eye(Matrix4fc l) {
		// (JOML's mCR: column C, row R; the equations' rows are the matrix's rows 0, 1 and 3)
		Matrix3f a = new Matrix3f(
				l.m00(), l.m01(), l.m03(),
				l.m10(), l.m11(), l.m13(),
				l.m20(), l.m21(), l.m23());
		float det = a.determinant();
		if (!Float.isFinite(det) || Math.abs(det) < 1e-9f) {
			return null;
		}
		Vector3f e = new Vector3f(-l.m30(), -l.m31(), -l.m33());
		a.invert().transform(e);
		if (!e.isFinite() || e.length() > MAX_SHIFT) {
			return null;
		}
		return e;
	}
}
