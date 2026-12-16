package dev.orbital.orrery;

import dev.orbital.Plan;
import dev.orbital.world.Columns;

/**
 * <b>The landing simulation, job A3</b> (orrery.rs's "what the islands strike" section). Each flying island's underside and walls are
 * walked ahead of the strike's clock against the land that stays and the pit's floor; where one is inside the land the land is ploughed
 * out ({@link OrLand.Land#ploughed}), rubble is thrown ({@code k.rubble}, sent with {@code k.out.rubble}), pieces are broken off the island
 * ({@code k.land.cols}), the island is knocked ({@code OrGeo.addKnock}) and the blow told to the picture, the sound and the camera
 * ({@code OrGeo.addContacts}, shakes, the facts KNOCKS and CONTACTS through {@code k.out}).
 *
 * <p>{@link OrPlan} calls {@link #start} once, at plan time, at the place the Rust calls {@code contacts(&mut p, Contacts {...})} (after the
 * cracks' wall-pocking stages, before the stamps). The walk finishes with {@code k.done.on = true}, which the stamps wait for (they hold their
 * stage back until it is set, to 27 s).
 *
 * <p><b>Done</b>, in two halves. A3a: {@code contacts} ({@link #start}: at 0.9 s the read of the land round the disc, {@link OrStand#asks}) and
 * {@code take_stand} ({@link #takeStand}: the answer taken in 1,200 columns a stage from 1.2 s, then {@link OrStand#fill}, {@link OrStand#setPit}
 * and {@link OrHull#all}), with {@link OrStand} (the land that stays, the pit's floor, what is ploughed), {@link OrHull} and {@link OrHull.Turn}.
 * A3b: {@link #walk} and its stages ({@link #step}), over {@link OrLanding} (the Rust's {@code Sim}: {@code island}, {@code bite}, {@code shove},
 * {@code fling}, {@code flush}, {@code send}) and {@link OrPlough} (its {@code plough} map, walked in the Rust's tuple order). The work is metered as
 * the Rust meters it, so the stages end where the Rust's do ({@code job} lines) and every edit, shake and run is made at the Rust's time; the
 * only difference left in the plan's lines is the ending's single blocks (job B3's). Java's own addition: each stage ends by telling the
 * clients what knocks and blows it made ({@link OrLanding#tell}: the facts KNOCKS and CONTACTS), where the Rust's one process shares the geo.
 *
 * <p><b>Owner: package A (A3).</b>
 */
final class OrSim {
	private OrSim() {}

	/** What a stage of the stand's reading takes in at most: columns of the answer ({@code take_stand}'s 1,200). */
	static final int TAKE_AT_A_STAGE = 1_200;

	/** A look at what the stand's last stage built, before the walk (tests only): the geo, what was asked, the stand, the hulls. */
	interface Probe {
		void built(OrGeo geo, int[] asked, OrStand stand, OrHull[] hulls);
	}

	/** Set by a test to see what {@link #takeStand} built; null in the game. */
	static volatile Probe probe;

	/**
	 * The landing simulation for a strike ({@code contacts}): at 0.9 s (a moment for the chunks held loaded to come) the land round the disc is
	 * asked for, every {@link OrStand#LAT}th column of the ring ({@code stand_below} deep, none above), and its answer taken in from 1.2 s.
	 */
	static void start(Plan p, OrLand.Contacts k) {
		p.later(0.9f, q -> {
			OrGeo g = k.geo;
			OrStand stand = new OrStand(g.rider >= 0 ? 171 : 141);
			int[] asked = stand.asks(g);
			int tag = Columns.newTag();
			int[] world = new int[asked.length];
			for (int i = 0; i < asked.length; i += 2) {
				world[i] = g.origin[0] + asked[i];
				world[i + 1] = g.origin[2] + asked[i + 1];
			}
			q.act(0.9f, new Plan.Read(tag, world, OrStand.STAND_BELOW, 0));
			takeStand(q, 1.2f, tag, asked, stand, 0, k);
		});
	}

	/**
	 * The read's answer taken into {@code stand}, a part a stage ({@code from}: the column of {@code asked} the part starts at); then the walk
	 * begun, once the islands' blocks are in too (asked again every 0.1 s till they are; land that has not come in by 5 s is done without:
	 * nothing is struck there).
	 */
	private static void takeStand(Plan p, float t, int tag, int[] asked, OrStand stand, int from, OrLand.Contacts k) {
		p.later(t, q -> {
			Columns.Answer answer = Columns.get(tag);
			boolean late = t > 5.0f;
			boolean ready = k.land.pending == 0 && k.land.cut;
			if ((answer == null || !ready) && !late) {
				takeStand(q, t + 0.1f, tag, asked, stand, from, k);
				return;
			}
			int count = asked.length / 2;
			int to = count;
			if (answer != null) {
				java.util.List<String> palette = answer.palette();
				int[] kinds = new int[palette.size()];
				for (int j = 0; j < kinds.length; j++) {
					OrDebris.Kind kind = OrDebris.kindOf(palette.get(j));
					kinds[j] = kind.kind() | kind.what() << 8;
				}
				to = Math.min(from + TAKE_AT_A_STAGE, count);
				for (int n = from; n < to; n++) {
					if (n < answer.count() && answer.known(n)) {
						stand.take(k.geo, asked[2 * n], asked[2 * n + 1], answer.surface(n), answer, n, kinds);
					}
				}
			}
			if (to < count) {
				takeStand(q, t + 0.05f, tag, asked, stand, to, k);
				return;
			}
			Columns.forget(tag);
			if (!k.land.cut) {
				k.done.on = true;
				return;
			}
			stand.fill();
			stand.setPit(k.cuts);
			OrHull[] hulls = OrHull.all(k.geo, k.land);
			Probe look = probe;
			if (look != null) {
				look.built(k.geo, asked, stand, hulls);
			}
			walk(q, t + 0.05f, stand, hulls, k);
		});
	}

	/**
	 * The walk ({@code walk}, begun {@code at}, a stage's time a little on, from the stand and hulls built): {@code Sim::new} and then a few steps a
	 * stage, well ahead of the strike's clock ({@link #step}), ending by setting {@code k.done}.
	 */
	static void walk(Plan q, float at, OrStand stand, OrHull[] hulls, OrLand.Contacts k) {
		step(q, at, new OrLanding(k.geo, k, stand, hulls), k);
	}

	/**
	 * The walk, a few steps a stage ({@link OrLanding#SIM_BUDGET} of work, then the next stage 0.05 s on): each step each island from the first
	 * after the middle one, the edits of two steps flushed together, the rubble given to the game when the walk passes 6, 12, 20, the fall and 32 s.
	 * Each stage ends by telling the clients the knocks and blows it made (Java only: the Rust shares the geo).
	 */
	private static void step(Plan p, float at, OrLanding sim, OrLand.Contacts k) {
		p.later(at, q -> {
			long started = sim.spent();
			while (true) {
				float t = OrGeo.OR_T_LIFT + (float) sim.k * OrLanding.STEP;
				if (t > OrLanding.SIM_TO) {
					sim.send(q, at, k);
					sim.tell(q, at, k.geo, k.out);
					k.done.on = true;
					return;
				}
				while (sim.i < OrGeo.OR_N) {
					sim.island(k.geo, k.land, sim.i, t);
					sim.i++;
					if (sim.i < OrGeo.OR_N && sim.spent() - started > OrLanding.SIM_BUDGET) {
						sim.tell(q, at, k.geo, k.out);
						step(q, at + 0.05f, sim, k);
						return;
					}
				}
				// (two steps' edits at once: half as many chunks sent the player again)
				if (sim.k % 2 == 1 || t + OrLanding.STEP > OrLanding.SIM_TO) {
					sim.flush(k.geo, q, t - OrLanding.STEP * 0.5f);
				}
				sim.k++;
				sim.i = 1;
				// (the rubble given in good time before it is born, not at every step)
				if (sim.k % 2 == 0 && sim.sent < OrLanding.MARKS.length && t >= OrLanding.MARKS[sim.sent]) {
					sim.sent++;
					sim.send(q, at, k);
					sim.tell(q, at, k.geo, k.out);
					step(q, at + 0.05f, sim, k);
					return;
				}
				if (sim.spent() - started > OrLanding.SIM_BUDGET) {
					sim.tell(q, at, k.geo, k.out);
					step(q, at + 0.05f, sim, k);
					return;
				}
			}
		});
	}
}
