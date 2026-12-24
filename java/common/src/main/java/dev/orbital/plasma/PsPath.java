package dev.orbital.plasma;

/**
 * Where the beam's foot goes, a step a tick: after the point aimed at, as a heavy thing is dragged: its speed eased towards what would
 * bring it there, capped, never sprung back past it. With nothing aimed at (the firer looks at the sky or far past the land it may
 * reach) it wanders a path of its own, which is also the filming take. All from the target, blocks.
 */
final class PsPath {
	double x, z, vx, vz;
	private final double ux, uz, side;

	/** The firer at (mx, mz) from the target: its own path sweeps across their view. */
	PsPath(double mx, double mz, float seed) {
		double l = Math.hypot(mx, mz);
		ux = l < 1 ? 0 : mx / l;
		uz = l < 1 ? -1 : mz / l;
		side = ((int) seed & 1) == 0 ? 1 : -1;
	}

	/** Its own path's point at strike time t: out to one side, a wide turn behind the target, and back across the middle. */
	double[] own(float t) {
		double u = PsGeo.clamp01((t - PsGeo.STEER) / (PsGeo.LOCK - PsGeo.STEER));
		double a = side * 56 * Math.sin(u * Math.PI * 1.55), b = -34 * Math.sin(u * Math.PI * .95);
		return new double[] {-uz * a + ux * b, ux * a + uz * b};
	}

	/** One tick on, towards `aim` (null: its own path), keeping off the firer at (mx, mz). */
	void step(float t, double[] aim, double mx, double mz) {
		double keep = PsGeo.KEEP_OFF + (PsGeo.KEEP_LAST - PsGeo.KEEP_OFF) * PsGeo.smooth(PsGeo.LOCK - 5, PsGeo.LOCK - 1, t);
		// (it takes hold over the first second and is brought to rest over the last)
		double cap = PsGeo.SPEED * PsGeo.smooth(PsGeo.STEER, PsGeo.STEER + 1.0, t) * (1 - PsGeo.smooth(PsGeo.LOCK - .9, PsGeo.LOCK, t));
		move(aim == null ? own(t) : aim, cap, keep, mx, mz, 2.2, 4.5);
	}

	/**
	 * One tick on for the red line before the beam lands (t before HIT), after `aim` (null: it holds where it is): lighter than the
	 * beam, so it keeps up with the crosshair, and eased to rest by HIT, where the beam comes down on it.
	 */
	void mark(float t, double[] aim, double mx, double mz) {
		double cap = PsGeo.MARK_SPEED * PsGeo.smooth(.15, .6, t) * (1 - PsGeo.smooth(PsGeo.HIT - .35, PsGeo.HIT - .02, t));
		move(aim == null ? new double[] {x, z} : aim, cap, PsGeo.KEEP_OFF, mx, mz, 3.6, 8);
	}

	/** Eased towards `to`: the speed wanted `gain` times how far off it is, capped, taken up at `ease` a second. */
	private void move(double[] to, double cap, double keep, double mx, double mz, double gain, double ease) {
		double tx = to[0], tz = to[1], r = Math.hypot(tx, tz);
		if (r > PsGeo.REACH) {
			tx *= PsGeo.REACH / r;
			tz *= PsGeo.REACH / r;
		}
		double dx = tx - mx, dz = tz - mz, d = Math.hypot(dx, dz);
		if (d < keep) {
			if (d < 1e-3) {
				dx = x - mx;
				dz = z - mz;
				d = Math.max(1e-3, Math.hypot(dx, dz));
			}
			tx = mx + dx / d * keep;
			tz = mz + dz / d * keep;
		}
		double wx = (tx - x) * gain, wz = (tz - z) * gain, w = Math.hypot(wx, wz);
		if (w > cap) {
			wx *= cap / Math.max(w, 1e-9);
			wz *= cap / Math.max(w, 1e-9);
		}
		double k = 1 - Math.exp(-PsGeo.STEP * ease);
		vx += (wx - vx) * k;
		vz += (wz - vz) * k;
		if (cap < 1e-6) {
			vx = vz = 0;
		}
		x += vx * PsGeo.STEP;
		z += vz * PsGeo.STEP;
		// (past the firer, not through them)
		double ex = x - mx, ez = z - mz, e = Math.hypot(ex, ez);
		if (e < keep && e > 1e-3 && cap > 0) {
			double give = Math.min(keep - e, .6);
			x += ex / e * give;
			z += ez / e * give;
		}
	}

	/** Where a look from (ex, ey, ez) at `yaw`, `pitch` (degrees) meets the land, {x, z} from the target; null if it meets none in reach. */
	static double[] aim(double ex, double ey, double ez, double yaw, double pitch, float[] ground) {
		double a = Math.toRadians(yaw), b = Math.toRadians(pitch), c = Math.cos(b);
		double dx = -Math.sin(a) * c, dy = -Math.sin(b), dz = Math.cos(a) * c;
		for (double s = 2; s < 700; s += s < 200 ? 1 : 2) {
			double x = ex + dx * s, y = ey + dy * s, z = ez + dz * s;
			if (y <= PsGeo.ground(ground, x, z)) {
				return Math.hypot(x, z) < PsGeo.REACH + 100 ? new double[] {x, z} : null;
			}
		}
		return null;
	}
}
