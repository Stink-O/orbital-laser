package dev.orbital.orrery;

/**
 * The Orrery's quaternions (orrery.rs's {@code Q}, {@code q_axis}, {@code q_mul}, {@code q_rot}, {@code q_conj}, {@code q_slerp}):
 * a rotation as {@code float[4]} (x, y, z, w), w the cosine of half the angle. Pure and allocation-light, shared by every package
 * ({@code OrGeo}'s poses, the machine's groups, the renderer's pose buffer, the shadows). <b>Frozen</b> signatures; the bodies are
 * written (they are short); their sines and cosines are {@link OrMath}'s, glibc's {@code sinf} and {@code cosf} (what Rust's {@code f32::sin_cos}
 * calls), so a pose is the Rust's to the bit.
 */
public final class OrQuat {
	private OrQuat() {}

	/** No turn. */
	public static float[] id() {
		return new float[] {0f, 0f, 0f, 1f};
	}

	/** A turn of {@code a} radians about {@code ax} (any length but 0). */
	public static float[] axis(float[] ax, float a) {
		float n = (float) Math.max(Math.sqrt(ax[0] * ax[0] + ax[1] * ax[1] + ax[2] * ax[2]), 1e-6f);
		float s = OrMath.sin(a * 0.5f), c = OrMath.cos(a * 0.5f);
		return new float[] {ax[0] / n * s, ax[1] / n * s, ax[2] / n * s, c};
	}

	/** The product {@code a * b}: a point is turned by b first, then by a (the Rust's order). */
	public static float[] mul(float[] a, float[] b) {
		return new float[] {
			a[3] * b[0] + a[0] * b[3] + a[1] * b[2] - a[2] * b[1],
			a[3] * b[1] - a[0] * b[2] + a[1] * b[3] + a[2] * b[0],
			a[3] * b[2] + a[0] * b[1] - a[1] * b[0] + a[2] * b[3],
			a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2]};
	}

	/** The vector {@code v} turned by {@code q}. */
	public static float[] rot(float[] q, float[] v) {
		float ux = q[0], uy = q[1], uz = q[2];
		float c0 = uy * v[2] - uz * v[1] + q[3] * v[0];
		float c1 = uz * v[0] - ux * v[2] + q[3] * v[1];
		float c2 = ux * v[1] - uy * v[0] + q[3] * v[2];
		return new float[] {v[0] + 2.0f * (uy * c2 - uz * c1), v[1] + 2.0f * (uz * c0 - ux * c2), v[2] + 2.0f * (ux * c1 - uy * c0)};
	}

	/** The opposite turn. */
	public static float[] conj(float[] q) {
		return new float[] {-q[0], -q[1], -q[2], q[3]};
	}

	/** The way from {@code a} to {@code b}, {@code t} of it (the short way round). */
	public static float[] slerp(float[] a, float[] b, float t) {
		float[] bb = b;
		float d = a[0] * b[0] + a[1] * b[1] + a[2] * b[2] + a[3] * b[3];
		if (d < 0.0f) {
			bb = new float[] {-b[0], -b[1], -b[2], -b[3]};
			d = -d;
		}
		float wa, wb;
		if (d > 0.9995f) {
			wa = 1.0f - t;
			wb = t;
		} else {
			float th = (float) StrictMath.acos(Math.max(-1.0f, Math.min(1.0f, d)));
			float s = OrMath.sin(th);
			wa = OrMath.sin((1.0f - t) * th) / s;
			wb = OrMath.sin(t * th) / s;
		}
		float[] q = {a[0] * wa + bb[0] * wb, a[1] * wa + bb[1] * wb, a[2] * wa + bb[2] * wb, a[3] * wa + bb[3] * wb};
		float n = (float) Math.max(Math.sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3]), 1e-6f);
		return new float[] {q[0] / n, q[1] / n, q[2] / n, q[3] / n};
	}
}
