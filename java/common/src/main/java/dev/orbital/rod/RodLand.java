package dev.orbital.rod;

import static dev.orbital.util.RustMath.mh;

import dev.orbital.Laser;
import dev.orbital.Plan;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The Rod's land: the Java side of everything inside `if terrain { ... }` in rod.rs's `rod_plan`, and the land code it
 * calls (the reads, the two waves of edits ring by ring, the felled trees, the rubble, the thrown blocks). The work is split over RdLand (the land read), RdLandShape (the crater's shape), RdWave (the waves and their rings),
 * RdBlast and RdRod (the stages' edits, the rod and its heave), RdWaveWork (the chain of stages), dev.orbital.Tidy and RustMath.
 *
 * INTERFACE (fixed): RodPlan calls it at the Rust's point.
 */
public final class RodLand {
	private RodLand() {}

	/**
	 * Add the land's events to `p` (whose bx, by, bz are the target block and whose rng is the plan's): the forceloads, and
	 * the one chain of stages that reads the land, works out the blast and puts it in with the wave. `geo.seed` is RdGeo's seed.
	 */
	public static void schedule(Plan p, Laser laser, RdGeo geo) {
		double cx = p.bx + 0.5, cz = p.bz + 0.5;
		List<int[]> load = RustMath.pkLoadRows(cx, cz, 0.0, (double) RdLand.READ + 4.0);
		for (int[] r : load) {
			p.at(0.0f, "forceload add " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]);
		}
		for (int[] r : load) {
			p.act(laser.length() - 1.0f, new Plan.Spare("forceload remove " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]));
		}
		// the land's work, one chain of stages from as it starts: its changes going in from the middle out with the wave
		int seed = geo.seed;
		RdLandShape shape = new RdLandShape(cx, cz, new double[] {RdLandShape.TAU * mh(1, seed, 0xc1),
				RdLandShape.TAU * mh(2, seed, 0xc1), RdLandShape.TAU * mh(3, seed, 0xc1)}, seed);
		int by1 = p.by + 1;
		// (its state made on a stage of its own, not as it fires: the land's square of columns is some megabytes)
		p.later(0.15f, q -> {
			RdWaveWork work = new RdWaveWork(shape, by1);
			q.later(0.2f, q2 -> RdWaveWork.work(q2, work, 0.2f));
		});
	}
}
