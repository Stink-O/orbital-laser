package dev.orbital.client.warp;

/**
 * Where the warp on now can move the land, for culling the rest as ever (perf loop, 2026-12-01).
 *
 * While a warp is on, Sodium's frustum, occlusion and block-face culling are left out (mixin/warp/Sodium*), since the warp may bring
 * land into view from anywhere. The Earthquake's warp moves only the land of its zone (the stadium round its plates, and before the
 * heave the band of the crack's lips) and its copy only the trees and slabs it holds: every other vertex leaves its shader where it
 * was (earthquake_warp.wgsl's `world_warp`, `eq_tree_vertex`). A laser that knows this says so each frame ({@link #zone}), as
 * circles and capsules on the ground (x, z: any height); then a section none of them touches is culled by the frustum and its faces
 * turned away are left out, exactly as with no warp, and the copy (the opaque layers drawn again for the trees and slabs) is drawn
 * only for Sodium's regions its trees' circle touches. What is culled is what could not be seen: the picture is the same.
 * A laser that says nothing (the Fold, the World Eater) has nothing culled, as before.
 *
 * Occlusion (cave) culling stays off under any warp: a plate that drops can open a view into caves next to it, which the game's
 * graph of sections, built from the land where it was, does not know.
 *
 * `-Dorbital.warp.cull=all` (or `mcctl warpcull all`) leaves everything unculled, as before; `-Dorbital.warp.copy=all` draws the copy
 * whole, as before; `mcctl warpcull copyoff` leaves the copy out (measuring only: the falling trees and slabs then don't show).
 */
public final class WarpCull {
	private WarpCull() {}

	/** The zone in use: false, nothing culled under the warp whatever the laser says (the old way). */
	public static volatile boolean zoneOn = !"all".equals(System.getProperty("orbital.warp.cull"));
	/** The copy drawn only near its trees: false, drawn whole (the old way). */
	public static volatile boolean copyNear = !"all".equals(System.getProperty("orbital.warp.copy"));
	/** Measuring only: the copy left out. */
	public static volatile boolean copyOff;

	/** Room round every shape, blocks: a section's box is padded by Sodium already; this is for rounding and the half block. */
	private static final double PAD = 4.0;

	/** The shapes: kind 0 a circle (x, z, r), kind 1 a capsule (x0, z0, x1, z1, r). Immutable once set. */
	private record Zone(double[] circles, double[] capsules, double[] copy) {}

	private static volatile Zone zone;

	/**
	 * A laser's own rule, finer than its circles, for the frustum culling inside its zone (the Orrery's: the land of a box is drawn
	 * while an island that takes land from it is in view): whether the warp may show land of the world box (any height) in view. Called only
	 * for a box the zone touches; `view` answers for a ball in the world. Any thread. Null: a box the zone touches is never culled.
	 */
	@FunctionalInterface
	public interface Finer {
		boolean mayShow(double x0, double y0, double z0, double x1, double y1, double z1, dev.orbital.orrery.OrReach.View view);
	}

	private static volatile Finer finer;

	/** The laser's finer rule (null: none); set after {@link #zone}, which clears it. A change makes the culling run again. */
	public static void finer(Finer f) {
		if (finer != f) {
			finer = f;
			WorldWarp.zoneChanged();
		}
	}

	/** Whether the zone has a finer rule for the frustum culling now. */
	public static boolean hasFiner() {
		return finer != null && zoneOn && zone != null;
	}

	/**
	 * For a box the zone touches ({@link #mayMove}): whether to draw it whatever the frustum says. True without a finer rule; with one,
	 * as the rule says, and the frustum's own answer (by where the box is) decides when it does not.
	 */
	public static boolean mayShow(double x0, double y0, double z0, double x1, double y1, double z1, dev.orbital.orrery.OrReach.View view) {
		Finer f = finer;
		return f == null || !zoneOn || f.mayShow(x0, y0, z0, x1, y1, z1, view);
	}

	/**
	 * The laser's zone this frame: `circles` x, z, r each; `capsules` x0, z0, x1, z1, r each; `copy` the copy's circle (x, z, r) or
	 * null. Null circles: the laser does not know (nothing culled). Render thread; a change makes Sodium cull and list its draws again.
	 */
	public static void zone(double[] circles, double[] capsules, double[] copy) {
		Zone was = zone;
		if (circles == null) {
			finer = null;
		}
		Zone now = circles == null ? null : new Zone(circles.clone(), capsules == null ? new double[0] : capsules.clone(), copy == null ? null : copy.clone());
		if (same(was, now)) {
			return;
		}
		zone = now;
		WorldWarp.zoneChanged();
	}

	/** No zone: as before, nothing culled under a warp. */
	public static void clear() {
		zone(null, null, null);
	}

	private static boolean same(Zone a, Zone b) {
		if (a == null || b == null) {
			return a == b;
		}
		return java.util.Arrays.equals(a.circles, b.circles) && java.util.Arrays.equals(a.capsules, b.capsules) && java.util.Arrays.equals(a.copy, b.copy);
	}

	/**
	 * Whether the warp can move anything in the world box (x0..x1, z0..z1, any height): true unless a zone is known and the box lies
	 * outside all of it. Any thread (Sodium culls on its own threads).
	 */
	public static boolean mayMove(double x0, double z0, double x1, double z1) {
		Zone z = zone;
		if (z == null || !zoneOn) {
			return true;
		}
		double cx = 0.5 * (x0 + x1), cz = 0.5 * (z0 + z1);
		double h = 0.5 * Math.hypot(x1 - x0, z1 - z0) + PAD;
		double[] c = z.circles;
		for (int i = 0; i + 2 < c.length; i += 3) {
			double r = c[i + 2] + h;
			double dx = cx - c[i], dz = cz - c[i + 1];
			if (dx * dx + dz * dz <= r * r) {
				return true;
			}
		}
		double[] s = z.capsules;
		for (int i = 0; i + 4 < s.length; i += 5) {
			if (segDist2(cx, cz, s[i], s[i + 1], s[i + 2], s[i + 3]) <= sq(s[i + 4] + h)) {
				return true;
			}
		}
		double[] k = z.copy;
		if (k != null) {
			double r = k[2] + h;
			double dx = cx - k[0], dz = cz - k[1];
			return dx * dx + dz * dz <= r * r;
		}
		return false;
	}

	/** Whether the copy is to be drawn for the world box (x0..x1, z0..z1): near its circle, or everywhere when none is known. */
	public static boolean copyTouches(double x0, double z0, double x1, double z1) {
		Zone z = zone;
		if (!copyNear || z == null || z.copy == null) {
			return true;
		}
		double[] k = z.copy;
		// (the box's nearest point to the circle's middle)
		double dx = Math.max(Math.max(x0 - k[0], k[0] - x1), 0.0);
		double dz = Math.max(Math.max(z0 - k[1], k[1] - z1), 0.0);
		double r = k[2] + PAD;
		return dx * dx + dz * dz <= r * r;
	}

	/**
	 * Where the warp on now can move land, for the far land (client/farland: what the game drew under it is not hidden where the warp may
	 * have moved it): null while no warp is on, {@code {}} (empty) while one is on and says nothing (it may move land anywhere), else the
	 * circles (x, z, r each, the copy's among them) and capsules (x0, z0, x1, z1, r each), each grown by PAD. Any thread.
	 */
	public static double[][] moving() {
		if (!WorldWarp.active()) {
			return null;
		}
		Zone z = zone;
		if (z == null) {
			return new double[0][];
		}
		int nc = z.circles.length / 3, nk = z.capsules.length / 5;
		double[] c = new double[(nc + (z.copy == null ? 0 : 1)) * 3];
		for (int i = 0; i < nc * 3; i++) {
			c[i] = z.circles[i] + (i % 3 == 2 ? PAD : 0.0);
		}
		if (z.copy != null) {
			c[nc * 3] = z.copy[0];
			c[nc * 3 + 1] = z.copy[1];
			c[nc * 3 + 2] = z.copy[2] + PAD;
		}
		double[] k = new double[nk * 5];
		for (int i = 0; i < nk * 5; i++) {
			k[i] = z.capsules[i] + (i % 5 == 4 ? PAD : 0.0);
		}
		return new double[][] {c, k};
	}

	/** Whether the culling rides on a zone now (for the cached draw lists: they hold which faces are drawn). */
	public static boolean zoned() {
		return zone != null && zoneOn;
	}

	public static String describe() {
		Zone z = zone;
		return "zone " + (zoneOn ? "on" : "off") + " copy " + (copyOff ? "off" : copyNear ? "near" : "all") + " shapes "
				+ (z == null ? "none" : (z.circles.length / 3) + " circles " + (z.capsules.length / 5) + " capsules" + (z.copy == null ? "" : " copy r " + (int) z.copy[2]));
	}

	private static double sq(double v) {
		return v * v;
	}

	/** Squared distance from (px, pz) to the segment (ax, az)-(bx, bz). */
	private static double segDist2(double px, double pz, double ax, double az, double bx, double bz) {
		double vx = bx - ax, vz = bz - az;
		double l2 = vx * vx + vz * vz;
		double t = l2 > 0 ? Math.max(0.0, Math.min(1.0, ((px - ax) * vx + (pz - az) * vz) / l2)) : 0.0;
		double dx = px - (ax + t * vx), dz = pz - (az + t * vz);
		return dx * dx + dz * dz;
	}
}
