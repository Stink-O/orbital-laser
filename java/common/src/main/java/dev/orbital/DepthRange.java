package dev.orbital;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/**
 * The strike passes' projection in the depth range they were written for. The passes come from Horizon (wgpu), whose clip space
 * runs 0 to 1 in depth: a pass turns a depth it reads into a place through `inverse_projection * vec4(ndc.xy, depth, 1)`, depth
 * standing for the clip space's z, and the depth merges read the game's near and far planes off its matrix in that range.
 *
 * Minecraft 26.3's OpenGL backend draws in that range only where the driver has ARB_clip_control (GL 4.5; DeviceInfo.isZZeroToOne):
 * every NVIDIA, AMD and Intel driver on Windows and Linux. A Mac's OpenGL is 4.1, without it, and there the game builds its
 * projection for OpenGL's -1 to 1 (Projection.getMatrix, Camera: JOML's setPerspective with zZeroToOne false). The depth buffer
 * holds the same numbers either way (OpenGL's window depth is half the -1 to 1 depth plus a half, which is exactly the 0 to 1 depth
 * of the same planes), but the matrix differs, so each pass put everything it drew from the depth in the wrong place, and the
 * merges read the wrong planes: every strike's effects on a Mac were broken. {@link #toZeroToOne} gives the passes the game's
 * matrix in the 0 to 1 range the depth is in; where the game draws in it already, the matrix is left as it is (the same output).
 */
public final class DepthRange {
	private DepthRange() {}

	/**
	 * `m` (a projection the game built) as it is in a 0 to 1 depth range: unchanged if `zeroToOne` (the game's device draws so),
	 * else `m` with its clip z taken from -1..1 to 0..1 (z' = (z + w) / 2). A new matrix either way.
	 */
	public static Matrix4f toZeroToOne(Matrix4fc m, boolean zeroToOne) {
		Matrix4f out = new Matrix4f(m);
		if (zeroToOne) {
			return out;
		}
		// (rows: z' = 0.5 z + 0.5 w)
		return new Matrix4f().m22(0.5f).m32(0.5f).mul(out);
	}
}
