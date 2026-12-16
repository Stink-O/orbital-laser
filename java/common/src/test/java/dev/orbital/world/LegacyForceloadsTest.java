package dev.orbital.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Laser;
import dev.orbital.Plan;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * [forceload] What LegacyForceloads takes for an old strike's force-loads: the land the plans themselves force-loaded (as an old
 * build made vanilla forced chunks of their `forceload add` boxes), and never the shapes a player's `/forceload` makes.
 */
class LegacyForceloadsTest {
	private static final String DIM = "minecraft:overworld";

	/** The chunks a plan's `forceload add` boxes cover (what an old build left forced if the game closed mid-strike). */
	private static LongOpenHashSet forced(List<Plan.Ev> plan) {
		LongOpenHashSet out = new LongOpenHashSet();
		for (Plan.Ev e : plan) {
			if (e.cmd() != null && e.cmd().startsWith("forceload add ")) {
				String[] t = e.cmd().split(" ");
				int x0 = Integer.parseInt(t[2]), z0 = Integer.parseInt(t[3]);
				int x1 = t.length == 6 ? Integer.parseInt(t[4]) : x0, z1 = t.length == 6 ? Integer.parseInt(t[5]) : z0;
				for (int cx = Math.min(x0, x1) >> 4; cx <= Math.max(x0, x1) >> 4; cx++) {
					for (int cz = Math.min(z0, z1) >> 4; cz <= Math.max(z0, z1) >> 4; cz++) {
						out.add(LegacyForceloads.pack(cx, cz));
					}
				}
			}
		}
		return out;
	}

	private static int taken(LongOpenHashSet forced) {
		int n = 0;
		for (LongOpenHashSet g : LegacyForceloads.strikeGroups(forced)) {
			n += g.size();
		}
		return n;
	}

	private static void rect(LongOpenHashSet into, int cx0, int cz0, int cx1, int cz1) {
		for (int x = cx0; x <= cx1; x++) {
			for (int z = cz0; z <= cz1; z++) {
				into.add(LegacyForceloads.pack(x, z));
			}
		}
	}

	@Test
	void anOldStrikesLandIsTaken() {
		double[] me = {-150.5, 70.0, 0.5};
		record Case(String key, List<Plan.Ev> plan, double least) {}
		List<Case> cases = List.of(
				new Case("downfall", dev.orbital.downfall.DfPlan.plan(Laser.byKey("downfall"), 0, 64, 0, 0.5, 65, 0.5, true, DIM, 37f, me, 0), 0.9),
				new Case("supercell", dev.orbital.supercell.ScPlan.plan(Laser.byKey("supercell"), 0, 64, 0, 0.5, 65, 0.5, true, DIM, 37f, me), 0.9),
				new Case("sixstars", dev.orbital.sixstars.SixStarsPlan.plan(Laser.byKey("sixstars"), 0, 64, 0, 0.5, 65, 0.5, true, DIM, 37f, me), 0.9),
				new Case("colossi", dev.orbital.colossi.ClPlan.plan(Laser.byKey("colossi"), 0, 64, 0, 0.5, 65, 0.5, true, DIM, 37f, me), 0.9),
				new Case("earthquake", dev.orbital.earthquake.EqPlan.plan(Laser.byKey("earthquake"), 0, 64, 0, true, DIM, 37f, me, true), 0.9),
				// (before 2026-11-23 every laser's land was forced chunks)
				new Case("nuke", dev.orbital.nuke.NukePlan.plan(Laser.byKey("nuke"), 0, 64, 0, 0.5, 65, 0.5, true, DIM, 37f, me, false), 0.9),
				new Case("planetkiller", dev.orbital.planetkiller.PkPlan.plan(Laser.byKey("planetkiller"), 0, 64, 0, 0.5, 65, 0.5, true, DIM, 37f, me, 0), 0.9),
				new Case("crystalbloom", dev.orbital.crystalbloom.CbPlan.plan(Laser.byKey("crystalbloom"), 0, 64, 0, 0.5, 65, 0.5, true, DIM, 37f, me, 0), 0.9),
				// (the Payload's, before 2026-11-23, was a square of tiles a player could make with two commands: not told apart, left)
				new Case("payload", dev.orbital.payload.PayloadPlan.plan(Laser.byKey("payload"), 0, 64, 0, 0.5, 65, 0.5, true, DIM, 37f, me, false), 0.0));
		for (Case c : cases) {
			LongOpenHashSet f = forced(c.plan());
			int t = taken(f);
			System.out.printf("legacy forceloads: %s forced %d chunks, %d taken for a strike's (%d groups)%n", c.key(), f.size(), t,
					LegacyForceloads.strikeGroups(f).size());
			if (f.isEmpty()) {
				continue;
			}
			assertTrue(t >= c.least() * f.size(), c.key() + ": " + t + " of " + f.size() + " taken");
		}
	}

	@Test
	void aPlayersForceloadsAreKept() {
		LongOpenHashSet f = new LongOpenHashSet();
		// (the largest one /forceload add makes, a 16 x 16 square)
		rect(f, 1000, 1000, 1015, 1015);
		// (two more beside it, a step)
		rect(f, 1016, 1004, 1031, 1011);
		rect(f, 1000, 1016, 1007, 1031);
		// (a long strip, and a few chunks on their own)
		rect(f, -500, -500, -500, -244);
		rect(f, 300, 300, 302, 302);
		f.add(LegacyForceloads.pack(-3, 7));
		assertEquals(0, taken(f));
		// (and beside an old strike's disc, they stay and the disc goes)
		LongOpenHashSet disc = new LongOpenHashSet();
		for (int x = -12; x <= 12; x++) {
			for (int z = -12; z <= 12; z++) {
				if ((x + 0.5) * (x + 0.5) + (z + 0.5) * (z + 0.5) <= 144) {
					disc.add(LegacyForceloads.pack(x, z));
				}
			}
		}
		f.addAll(disc);
		assertEquals(disc.size(), taken(f));
	}
}
