package dev.orbital.nuke;

import static dev.orbital.util.RustMath.mh;

import dev.orbital.Laser;
import dev.orbital.Plan;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The Nuke's land: the Java side of everything inside `if terrain { ... }` in nuke.rs's `nuke_plan`, and the land code it
 * calls (the reads, the wave of edits ring by ring, the flash's scorch out to 480, the felled trees, the rubble, the thrown
 * blocks). The work is split over NkLand (the land read), NkLandShape (the crater's shape), NkWave (the wave and its rings),
 * NkBlast and NkBlastFlash (the stages' edits), NkWaveWork (the chain of stages), dev.orbital.Tidy and RustMath.
 *
 * INTERFACE (fixed): NukePlan calls it at the Rust's point.
 */
public final class NukeLand {
	private NukeLand() {}

	/**
	 * Add the land's events to `p` (whose bx, by, bz are the target block and whose rng is the plan's): the forceloads, and
	 * the one chain of stages that reads the land, works out the blast and puts it in with the wave. `geo.seed` is NkGeo's seed.
	 */
	public static void schedule(Plan p, Laser laser, NkGeo geo) {
		double cx = p.bx + 0.5, cz = p.bz + 0.5;
		List<int[]> load = RustMath.pkLoadRows(cx, cz, 0.0, (double) NkLand.READ + 4.0);
		for (int[] r : load) {
			p.at(0.0f, "forceload add " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]);
		}
		for (int[] r : load) {
			p.act(laser.length() - 1.0f, new Plan.Spare("forceload remove " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]));
		}
		// the land's work, one chain of stages from as it starts: its changes going in from the middle out with the wave
		int seed = geo.seed;
		NkLandShape shape = new NkLandShape(cx, cz, new double[] {NkLandShape.TAU * mh(1, seed, 0xc1),
				NkLandShape.TAU * mh(2, seed, 0xc1), NkLandShape.TAU * mh(3, seed, 0xc1)}, seed);
		int by1 = p.by + 1;
		// (its state made on a stage of its own, not as it fires: the land's square of columns is some megabytes)
		p.later(0.15f, q -> {
			NkWaveWork work = new NkWaveWork(shape, by1);
			q.later(0.2f, q2 -> NkWaveWork.work(q2, work, 0.2f));
		});
	}
}
