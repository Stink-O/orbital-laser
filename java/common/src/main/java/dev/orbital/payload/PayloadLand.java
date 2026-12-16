package dev.orbital.payload;

import static dev.orbital.util.RustMath.mh;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.world.Columns;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import dev.orbital.util.RustMath;

/**
 * The Payload's land: the Java side of everything inside `if terrain { ... }` in payload.rs's `payload_plan`, and the
 * land code it calls (the land read, the crater, the flattened land, the felled trees, the rubble, the thrown blocks).
 * The work is split over PlLand (the land read), PlShape (the crater's shape), PlBlast (the stages' edits) and dev.orbital.Tidy; strike.rs's helpers are util/RustMath's.
 *
 * INTERFACE (fixed): the land agent implements it; PayloadPlan calls it.
 */
public final class PayloadLand {
	private PayloadLand() {}

	/** The strike's moment (payload.rs's PL_HIT). */
	static final float PL_HIT = 13.6f;
	/** The blast's edits worked out in this many bands of rows, a stage each. */
	private static final int BANDS = 40;

	/**
	 * Add the land's events to `p` (whose bx, by, bz are the target block and whose rng is the plan's): the forceloads, the
	 * land read, and the stages that work out and make the blast's edits, as payload.rs does. `geoSeed` is `PlGeo::new`'s
	 * `seed` (the shader seed as a u32 hash, as payload.rs works it out), `length` the laser's length (seconds).
	 */
	public static void schedule(Plan p, Laser laser, int geoSeed) {
		double cx = p.bx + 0.5, cz = p.bz + 0.5;
		double gy = p.by + 1.0;
		PlLand land = new PlLand();
		List<int[]> load = RustMath.pkLoadRows(cx, cz, 0.0, PlLand.READ + 4.0);
		for (int[] r : load) {
			p.at(0.0f, "forceload add " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]);
		}
		for (int[] r : load) {
			p.act(laser.length() - 1.0f, new Plan.Spare("forceload remove " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]));
		}
		// the land read as it starts (a few queries, each a stage of its own), taken in a stage a part
		int[] tags = new int[PlLand.PARTS];
		for (int i = 0; i < tags.length; i++) {
			tags[i] = Columns.newTag();
		}
		for (int part = 0; part < PlLand.PARTS; part++) {
			int pt = part;
			float t = 0.1f + 0.05f * (float) part;
			p.later(t, q -> q.act(t, new Plan.Read(tags[pt], PlLand.readColumns(q.bx, q.bz, pt), PlLand.BELOW, PlLand.ABOVE)));
		}
		p.later(0.5f, q -> PlLand.step(q, land, tags, 0, 0.5f, 0));
		// the blast's edits worked out well ahead, a band of rows a stage (kept well short of a tick's work), and what it leaves
		// hanging round them, each on a stage of its own
		PlShape shape = new PlShape(cx, cz, new double[] {PlShape.TAU * mh(1, geoSeed, 0xc1), PlShape.TAU * mh(2, geoSeed, 0xc1),
				PlShape.TAU * mh(3, geoSeed, 0xc1)}, geoSeed);
		int rows = (PlLand.GW + BANDS - 1) / BANDS;
		for (int j = 0; j < BANDS; j++) {
			int k0 = j * rows, k1 = Math.min((j + 1) * rows, PlLand.GW);
			float t = PL_HIT - 7.0f + 0.1f * (float) j;
			p.later(t, q -> PlBlast.blastRows(q, land, shape, k0, k1));
			p.later(t + 0.05f, q -> PlBlast.tidyRows(q, land, shape, k0, k1));
		}
		// the trees felled, a band of rows a stage, then the rubble
		Set<Long> used = new HashSet<>();
		int fb = 11;
		int frows = (PlLand.GW + fb - 1) / fb;
		for (int j = 0; j < fb; j++) {
			int k0 = j * frows, k1 = Math.min((j + 1) * frows, PlLand.GW);
			p.later(PL_HIT - 3.0f + 0.1f * (float) j, q -> PlBlast.felled(q, land, shape, used, k0, k1));
		}
		p.later(PL_HIT - 0.7f, q -> PlBlast.thrown(q, land, shape));
		p.later(PL_HIT - 0.9f, q -> PlBlast.rubble(q, land, shape, used));
	}
}
