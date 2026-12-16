package dev.orbital.worldeater;

/** The World Eater's world warp params and the quiet test, from the path's table (worldeater.rs's we_warp_params, we_quiet). */
public final class WeWarp {
	private WeWarp() {}

	private static final int WL_CAUGHT = 4;

	/**
	 * The warp's params now: while the head is under the land on a run or the land domes over its next breach, [x, h, z, dome, angle]
	 * (x and z from the origin; the angle is the way the head goes under the land, `last` kept while it goes straight up or down).
	 * Null: the warp off.
	 */
	public static float[] params(int[] data, float t, float last) {
		WePath path = WePath.fromWords(data);
		WePath.WeMound m = path.mound(t);
		if (m.arch() < 0 && m.dome() <= 0.0) {
			return null;
		}
		double[] at = m.dome() > 0.0 ? m.domeAt() : m.at();
		double[] p = path.point(path.head(t)[0]);
		double tx = p[3], tz = p[5];
		float ang = Math.hypot(tx, tz) > 0.2 ? (float) Math.atan2(tz, tx) : last;
		return new float[] {(float) at[0], (float) m.h(), (float) at[2], (float) m.dome(), ang};
	}

	/** Whether `t` is within a second of the jaws shutting over the player or of the spit (CAUGHT's t_close and t_spit). */
	public static boolean quiet(int[] data, float t) {
		for (int i = 0; i < 2; i++) {
			int k = WePath.WE_LAND_T + WL_CAUGHT + i;
			if (k < data.length) {
				float c = Float.intBitsToFloat(data[k]);
				if (c >= 0.0f && Math.abs(t - c) < 1.0f) {
					return true;
				}
			}
		}
		return false;
	}
}
