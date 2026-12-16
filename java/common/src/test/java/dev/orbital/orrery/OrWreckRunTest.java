package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Blocks;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The wreck's fittings and the ending's run (or_wreck.rs's tests of the same names, on the golden's islands): the fittings' blocks and a way
 * on foot to them, a rider lifted out of the star, the run happening once and every gear coming back whole, the lamps, the wreck handed
 * back when it is dropped mid-run, and the wreck that never runs ending by itself.
 *
 * <p><b>Not covered</b>: how it looks and sounds in the game, and the timing of the run against a real server (the headless game test).
 */
class OrWreckRunTest {
	static final String DIM = "minecraft:overworld";

	/** A wreck as the plan makes it at the swap, with the blocks it lays, for a golden case. */
	static final class Built {
		OrGeo g;
		OrWreck.Star star;
		final List<OrWreck.Patch> patches = new ArrayList<>();
		final Map<List<Integer>, String> world = new HashMap<>();
		final List<OrWreck.Spin> spins = new ArrayList<>();

		OrWreck.Wreck wreck() {
			return new OrWreck.Wreck(star, DIM, patches, spins);
		}
	}

	static Built built(int seed, String name) throws IOException {
		OrGolden.Case c = OrGolden.load(seed).cases.get(name);
		Built b = new Built();
		b.g = OrMachineGoldenTest.played(c);
		double[] me = {10.5, 66.0, 300.0};
		b.star = new OrWreck.Star(b.g, OrMachine.lodged(b.g, OrWreck.choose(b.g, me, (x, z) -> false)).az);
		for (int part = 0; part < OrWreck.PARTS; part++) {
			lay(b.world, b.star.part(part, b.patches));
		}
		lay(b.world, b.star.causeway());
		for (OrWreck.Place p : b.star.furniture()) {
			b.world.put(List.of(p.at()[0], p.at()[1], p.at()[2]), p.what());
		}
		for (int k = 0; k < OrMachine.GEAR_COUNT; k++) {
			b.spins.add(new OrWreck.Spin(b.g, OrMachine.lodged(b.g, k)));
		}
		return b;
	}

	static void lay(Map<List<Integer>, String> world, Blocks b) {
		for (Blocks.Run r : b.runs) {
			for (int y = r.y(); y < r.y() + r.height(); y++) {
				if (r.only() >= 0) {
					String was = world.getOrDefault(List.of(r.x(), y, r.z()), "minecraft:air");
					if (!was.split("\\[")[0].equals(b.filters.get(r.only()).split("\\[")[0])) {
						continue;
					}
				}
				world.put(List.of(r.x(), y, r.z()), b.palette.get(r.block()));
			}
		}
	}

	private static boolean open(Map<List<Integer>, String> world, int[] at) {
		String b = world.get(List.of(at[0], at[1], at[2]));
		return b == null || b.equals("minecraft:air") || b.startsWith(OrWreck.MARK_BLOCK) || b.contains("button");
	}

	@Test
	void theFittingsAreFourteenBlocksAndTheMarkedOneIsLast() throws IOException {
		Built b = built(37, "near");
		List<OrWreck.Place> f = b.star.furniture();
		assertEquals(14, f.size());
		OrWreck.Place mark = f.get(f.size() - 1);
		assertTrue(mark.what().startsWith(OrWreck.MARK_BLOCK + "[face=floor,facing="), mark.what());
		assertTrue(mark.what().endsWith("powered=false]"));
		assertTrue(b.star.marked(true).endsWith("powered=true]"));
		assertEquals(mark.what(), b.star.marked(false));
		assertTrue(java.util.Arrays.equals(mark.at(), b.star.markAt()));
		assertTrue(b.world.get(List.of(mark.at()[0], mark.at()[1] - 1, mark.at()[2])).contains("copper_bulb"), "the marked one stands on a lamp");
		assertEquals(mark.what(), b.world.get(List.of(mark.at()[0], mark.at()[1], mark.at()[2])));
		// (every one of the lit set stands where a block of its own kind is laid)
		for (OrWreck.Alive a : b.star.alive(false)) {
			String laid = b.world.get(List.of(a.at()[0], a.at()[1], a.at()[2]));
			assertNotNull(laid, "a fitting with nothing laid at " + java.util.Arrays.toString(a.at()));
			assertEquals(a.only(), laid.split("\\[")[0], "the lamp's filter is the block laid there");
		}
	}

	/** From the causeway's far end a player walks to within reach of the marked block: floor, two blocks of air, a step up at most. */
	@Test
	void theMarkedBlockIsReachedOnFoot() throws IOException {
		for (int seed : new int[] {37, 911}) {
			for (String name : new String[] {"near", "rider", "core"}) {
				Built b = built(seed, name);
				OrWreck.Star star = b.star;
				int[] mark = star.markAt();
				java.util.function.Predicate<int[]> solid = p -> {
					String w = b.world.get(List.of(p[0], p[1], p[2]));
					return w != null && !w.equals("minecraft:air") && !w.equals("minecraft:magma_block");
				};
				java.util.function.Predicate<int[]> stand = p -> solid.test(new int[] {p[0], p[1] - 1, p[2]}) && open(b.world, p) && open(b.world, new int[] {p[0], p[1] + 1, p[2]});
				int[] far = null;
				for (int u = 46; u >= 30 && far == null; u--) {
					int[] p = {star.c[0] + Math.round(u * star.door[0]), star.walk((float) u), star.c[2] + Math.round(u * star.door[1])};
					if (stand.test(p)) {
						far = p;
					}
				}
				assertNotNull(far, "a start on the causeway");
				Set<List<Integer>> seen = new HashSet<>();
				seen.add(List.of(far[0], far[1], far[2]));
				java.util.ArrayDeque<int[]> todo = new java.util.ArrayDeque<>(List.of(far));
				float best = Float.MAX_VALUE;
				while (!todo.isEmpty()) {
					int[] p = todo.pop();
					float d = (float) Math.sqrt((p[0] - mark[0]) * (p[0] - mark[0]) + (p[2] - mark[2]) * (p[2] - mark[2])) + Math.abs(p[1] + 1 - mark[1]);
					best = Math.min(best, d);
					for (int[] dxz : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
						for (int dy : new int[] {0, 1, -1}) {
							int[] q = {p[0] + dxz[0], p[1] + dy, p[2] + dxz[1]};
							if (Math.abs(q[0] - star.c[0]) < 60 && Math.abs(q[2] - star.c[2]) < 60 && stand.test(q) && seen.add(List.of(q[0], q[1], q[2]))) {
								todo.push(q);
							}
						}
					}
				}
				assertTrue(best <= 2.0f, "seed " + seed + " " + name + ": no way nearer the marked block than " + best);
			}
		}
	}

	@Test
	void theRiderIsLiftedOutOfTheStar() throws IOException {
		for (String name : new String[] {"near", "rider", "core"}) {
			Built b = built(37, name);
			for (int[] d : new int[][] {{0, 0}, {5, 5}, {-9, 2}, {-3, 0}, {12, -3}}) {
				int x = b.star.c[0] + d[0], z = b.star.c[2] + d[1];
				Integer c = b.star.clearOver(x, z);
				int y = c == null ? b.star.fl : c;
				for (int up = 0; up < 3; up++) {
					assertTrue(open(b.world, new int[] {x, y + up, z}), name + " " + d[0] + " " + d[1] + ": " + b.world.get(List.of(x, y + up, z)) + " at " + (y + up));
				}
			}
			assertNull(b.star.clearOver(b.star.c[0] + 40, b.star.c[2]), "far from the star nothing of it is there");
			// (feet inside the star come out on top of it; feet well clear stay)
			OrWreck.Wreck w = b.wreck();
			double[] inside = {b.star.c[0] + 0.5, b.star.c[1], b.star.c[2] + 0.5};
			assertTrue(w.safeY(inside) >= inside[1], "never lowered");
			double[] clear = {b.star.c[0] + 90.5, 200.0, b.star.c[2] + 0.5};
			assertEquals(200.0, w.safeY(clear));
		}
	}

	private static final class Run {
		int topples, edits, given, taken, blinked, cmds, shakes, sounds, cleanups;
		final List<OrWreck.Gears> gears = new ArrayList<>();
	}

	private static Run play(OrWreck.Wreck w, int ticks, OrWreck.Sense sense) {
		Run r = new Run();
		for (int k = 0; k < ticks; k++) {
			if (w.wantsRead()) {
				w.see(sense);
			}
			OrWreck.Out o = w.tick(DIM);
			for (OrWreck.Snd s : o.sounds) {
				r.sounds++;
				if (s.event().endsWith("geartopple")) {
					r.topples++;
				}
			}
			r.edits += o.edits.size();
			for (Blocks b : o.edits) {
				r.cleanups += b.cleanup ? 1 : 0;
			}
			r.cmds += o.cmds.size();
			r.shakes += o.shake == null ? 0 : 1;
			for (Blocks b : o.edits) {
				if (b.palette.stream().anyMatch(p -> p.contains("copper_bulb") || p.contains("button") || p.contains("lightning_rod"))) {
					r.blinked++;
				}
			}
			if (o.gears != null) {
				r.gears.add(o.gears);
				if (o.gears.taken()) {
					r.taken++;
				} else {
					r.given++;
				}
			}
		}
		return r;
	}

	/**
	 * Every gear runs once the marked block is on, the boxes go in and come out once, each gear is laid again on a whole tooth, the star
	 * and the lamps are brought back, nothing is left over, and it never happens twice.
	 */
	@Test
	void theRunHappensOnceAndEveryGearComesBackWhole() throws IOException {
		Built b = built(911, "near");
		for (OrWreck.Spin s : b.spins) {
			assertTrue(s.cut.runs.size() > 100 && s.laid.runs.size() > 100, "no gear " + s.k + " to turn");
			assertEquals(s.teeth, Math.round(s.teeth), "gear " + s.k + " does not stop on a tooth");
			assertTrue(Math.abs(s.teeth) > 20.0f, "gear " + s.k + " goes round " + s.teeth + " teeth");
			assertEquals(s.teeth, s.run().at(s.end() + 1.0f)[0], 1e-3f, "gear " + s.k + " ends where it should");
			// (spinning up, fast, spinning down)
			assertTrue(s.run().at(s.start + 0.2f)[1] < 0.1f && Math.abs(s.run().at(s.start + OrWreck.T_UP + 3.0f)[1] - 1.0f) < 1e-3f && s.run().at(s.start + OrWreck.RUN - 0.2f)[1] < 0.1f,
					"gear " + s.k + "'s run");
			assertTrue(s.ticks.size() >= 4, "gear " + s.k + " ticks " + s.ticks.size());
		}
		for (int i = 1; i < b.spins.size(); i++) {
			assertTrue(b.spins.get(i - 1).start < b.spins.get(i).start, "staggered");
		}
		OrWreck.Wreck w = b.wreck();
		// (not on: nothing turns, and it is read every fifth tick only)
		int reads = 0;
		for (int k = 0; k < 100; k++) {
			boolean ask = w.wantsRead();
			assertEquals((k + 1) % 5 == 0, ask, "tick " + k);
			if (ask) {
				reads++;
				w.see(OrWreck.Sense.OFF);
			}
			OrWreck.Out o = w.tick(DIM);
			assertNull(o.gears);
			assertTrue(o.sounds.stream().noneMatch(s -> s.event().endsWith("geartopple")));
		}
		assertEquals(20, reads);
		assertTrue(Float.isNaN(w.since()) && !w.boxed());
		// (on, and the whole run and its after: 30 s)
		Run ran = play(w, 30 * 20, OrWreck.Sense.ON);
		assertEquals(4, ran.topples, "every gear comes down once");
		assertEquals(4, ran.cleanups, "each gear's laying down is made even if the wreck is ended before it goes in");
		assertTrue(ran.given == 4 && ran.taken == 1, "the boxes given (again as each gear is put away) and taken once: " + ran.given + " " + ran.taken);
		assertTrue(ran.blinked >= 10, "the lamps blinked only " + ran.blinked + " times");
		assertTrue(ran.cmds > 300 && ran.shakes > 20, "dust, steam and shake: " + ran.cmds + " commands, " + ran.shakes + " shakes");
		assertTrue(w.since() > 28.0f);
		assertTrue(w.spins.stream().allMatch(s -> s.state == 2) && !w.boxed(), "everything put away");
		// (the star cooled back down: no patch hotter than natural)
		float s = w.coolSeconds();
		assertTrue(w.patches.stream().allMatch(p -> p.now == OrWreck.blockOf(OrWreck.heat(s - p.late, p.seam), p.seam, p.pick)), "the star is not back to where it cools to");
		for (boolean blink : w.blinking) {
			assertFalse(blink, "a lamp left blinking");
		}
		// (the first boxes given hold every gear's boxes; the last said they are gone)
		assertEquals(4, ran.gears.get(0).runs().size());
		assertEquals(b.spins.stream().mapToInt(sp -> sp.gear.boxes.length).sum(), ran.gears.get(0).boxes().length);
		assertTrue(ran.gears.get(ran.gears.size() - 1).taken());
		// (it never happens twice)
		Run again = play(w, 400, OrWreck.Sense.ON);
		assertEquals(0, again.topples);
		assertEquals(0, again.given);
		assertTrue(w.relays().isEmpty());
		// (and it ends by itself once it has cooled right through)
		int more = 0;
		while (!w.done() && more < 200 * 20) {
			play(w, 20, OrWreck.Sense.ON);
			more += 20;
		}
		assertTrue(w.done(), "the wreck never settled");
		assertTrue(w.coolSeconds() >= w.maxLate + 58.0f);
		assertTrue(w.tick(DIM).edits.isEmpty(), "settled: nothing repainted");
	}

	@Test
	void theGearsAreAskedForOnlyInTheRunAndPosedTheSameOnEitherSide() throws IOException {
		Built b = built(911, "near");
		OrWreck.Wreck w = b.wreck();
		assertNull(w.poses(0.0f), "no poses before the run");
		assertNull(w.gears());
		play(w, 40, OrWreck.Sense.ON);
		assertTrue(w.boxed());
		OrWreck.Gears now = w.gears();
		assertNotNull(now);
		assertEquals(4, now.runs().size());
		float s = w.since();
		for (float partial : new float[] {0.0f, 0.02f, 0.049f}) {
			float[] mine = w.poses(partial), theirs = OrWreck.poses(now.runs(), s + partial);
			assertEquals(OrMachine.GROUPS * 8, mine.length);
			assertTrue(java.util.Arrays.equals(mine, theirs), "the server's poses and the client's, from the packet, differ at " + partial);
		}
		boolean any = false;
		for (float f : OrWreck.poses(now.runs(), s)) {
			any |= f != 0.0f;
		}
		assertTrue(any, "something is posed");
	}

	/** Dropped mid-run: the gears that are out are handed back to be laid. */
	@Test
	void droppedMidRunGivesTheGearsBack() throws IOException {
		Built b = built(37, "near");
		OrWreck.Wreck w = b.wreck();
		play(w, 200, OrWreck.Sense.ON);
		assertTrue(w.boxed());
		List<Blocks> relays = w.relays();
		assertEquals(4, relays.size());
		for (Blocks r : relays) {
			assertTrue(r.runs.size() > 100 && r.clearOfPlayer && !r.clearToAir, "the gear's blocks, laid clear of the player");
			assertTrue(r.runs.stream().allMatch(run -> run.only() >= 0), "laid only into air");
		}
		// (a gear already laid is not laid twice)
		play(w, 20 * 18, OrWreck.Sense.ON);
		int left = w.relays().size();
		assertTrue(left < 4, "gears are laid by their own time: " + left);
	}

	@Test
	void aWreckWhoseFittingIsGoneIsLetBeAfterAWhileAndEnds() throws IOException {
		Built b = built(37, "near");
		OrWreck.Wreck w = b.wreck();
		int reads = 0;
		for (int k = 0; k < OrWreck.LAY_GRACE + 400; k++) {
			if (w.wantsRead()) {
				reads++;
				w.see(OrWreck.Sense.ABSENT);
			}
			w.tick(DIM);
		}
		assertEquals((OrWreck.LAY_GRACE - 1) / 5 + 8, reads, "given up on after eight reads that found nothing once the land's last runs have had their time (LAY_GRACE)");
		assertFalse(w.wantsRead());
		assertTrue(Float.isNaN(w.since()));
		assertFalse(w.done(), "not yet cooled through");
		for (int k = 0; k < 90 * 20 && !w.done(); k++) {
			w.tick(DIM);
		}
		assertTrue(w.done());
	}

	@Test
	void theStarIsNotCooledWhileItIsNotLoaded() throws IOException {
		Built b = built(37, "near");
		OrWreck.Wreck w = b.wreck();
		w.loaded = false;
		for (int k = 0; k < 400; k++) {
			OrWreck.Out o = w.tick(DIM);
			assertTrue(o.edits.isEmpty() && o.cmds.isEmpty());
		}
		assertEquals(0, w.cooled);
		assertEquals(400, w.ticks);
	}
}
