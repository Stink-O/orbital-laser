package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Plan;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.junit.jupiter.api.Test;

/**
 * The firer's hand (OrHand) against a record of what it asks of the firer: the effects and the ride's packet as it begins, nothing while
 * they ride on, the hold from three seconds before the swap, the handover at it (the packet first, the move, the end of the carry), the
 * handover where they go over an edge, and the letting go when the firer is gone or the strike stopped, with nothing left held.
 */
class OrHandTest {
	static final double[] ME = {10.5, 66.0, -2.5};
	static final int[] BLOCK = {10, 64, -3};

	/** A firer that records what is done to them, in order. */
	static final class Env implements Plan.HandEnv {
		final List<String> log = new ArrayList<>();
		final List<double[]> shifts = new ArrayList<>();
		final List<CustomPacketPayload> sent = new ArrayList<>();
		final List<String> cmds = new ArrayList<>();
		boolean here = true;

		@Override
		public boolean carry(float x, float y, float z, float turn) {
			log.add("carry " + x + " " + y + " " + z + " " + turn);
			return true;
		}

		@Override
		public void push(float x, float y, float z) {
			log.add("push");
		}

		@Override
		public void cmds(List<String> commands) {
			cmds.addAll(commands);
			log.add("cmds");
		}

		@Override
		public boolean flying() {
			return false;
		}

		@Override
		public void endCarry() {
			log.add("endCarry");
		}

		@Override
		public void release(float x, float y, float z) {
			log.add("release");
		}

		@Override
		public boolean shift(double x, double y, double z) {
			shifts.add(new double[] {x, y, z});
			log.add("shift");
			return true;
		}

		@Override
		public void send(CustomPacketPayload payload) {
			sent.add(payload);
			log.add(payload instanceof OrNet.Ride r ? "ride " + r.island() : "send");
		}

		@Override
		public boolean here() {
			return here;
		}

		long count(String what) {
			return log.stream().filter(l -> l.startsWith(what)).count();
		}
	}

	private static OrHand hand(boolean terrain, double[] me, OrHand.Link link) {
		OrGeo g = OrGeo.of(BLOCK, me, 37.0f, terrain);
		link.geo(g);
		return new OrHand(link, me);
	}

	/** The strike's ticks from {@code from} to {@code to} seconds, the firer at {@code at}. */
	private static void run(OrHand h, Env env, double[] at, float from, float to) {
		for (int k = Math.round(from * 20.0f); k <= Math.round(to * 20.0f); k++) {
			h.tick(k * 0.05f, at, env);
		}
	}

	@Test
	void aRiderIsSparedGivenTheRideAndHeldFromThreeSecondsBeforeTheSwap() {
		OrHand h = hand(true, ME, new OrHand.Link());
		Env env = new Env();
		run(h, env, ME, 0.0f, 34.7f);
		assertEquals(OrHand.EFFECTS, env.cmds, "resistance and fire resistance, once");
		assertEquals(List.of("cmds", "ride 0"), env.log, "the effects, the ride, and then nothing while they ride on");
		assertEquals(0, h.riding());
		assertTrue(h.keepsLand(), "the land is held while a ride is");
		// (held where they are while the old land goes and the new is laid)
		env.log.clear();
		run(h, env, ME, 34.8f, 37.7f);
		assertTrue(env.log.stream().allMatch(l -> l.equals("carry 0.0 0.0 0.0 0.0")), env.log.toString());
		assertEquals(Math.round(37.7f * 20) - Math.round(34.8f * 20) + 1, env.log.size(), "a carry each tick");
		assertTrue(env.shifts.isEmpty());
	}

	@Test
	void theSwapPutsThemWhereTheIslandCameToRestWithThePacketFirst() throws IOException {
		OrHand.Link link = new OrHand.Link();
		OrHand h = hand(true, ME, link);
		OrGeo g = link.geo;
		Env env = new Env();
		run(h, env, ME, 0.0f, 37.7f);
		env.log.clear();
		h.tick(37.8f, ME, env);
		assertEquals(List.of("ride -1", "shift", "endCarry"), env.log, "the picture's offset gone, the move, the carry over");
		float[] rel = g.rel(ME);
		float[] to = g.apply(0, 37.8f, rel);
		double[] s = env.shifts.get(0);
		assertEquals(to[0] - rel[0], s[0], 1e-4);
		assertEquals(to[2] - rel[2], s[2], 1e-4);
		assertEquals(-1, h.riding());
		assertFalse(h.keepsLand(), "the land is let go once the ride is over");
		// (nothing more: they are not carried again, nor told again)
		env.log.clear();
		run(h, env, ME, 37.85f, 51.9f);
		assertTrue(env.log.isEmpty(), env.log.toString());
		h.stop(env);
		assertTrue(env.log.isEmpty(), "a strike that ran its course gives nothing back and takes nothing off");
	}

	@Test
	void aLateLandIsWaitedForBeforeTheyArePutDown() {
		OrHand.Link link = new OrHand.Link();
		OrGeo g = OrGeo.of(BLOCK, ME, 37.0f, true);
		link.geo(g);
		boolean[] in = {false};
		OrHand h = new OrHand(link, ME, () -> in[0]);
		Env env = new Env();
		run(h, env, ME, 0.0f, 37.75f);
		env.log.clear();
		// (the swap is past and the land is not in: held on, the ride and the land with them)
		run(h, env, ME, 37.8f, 41.0f);
		assertTrue(env.log.stream().allMatch(l -> l.equals("carry 0.0 0.0 0.0 0.0")), env.log.toString());
		assertEquals(0, h.riding());
		assertTrue(h.keepsLand());
		// (in: put down on the next tick, where the island rests)
		env.log.clear();
		in[0] = true;
		h.tick(41.05f, ME, env);
		assertEquals(List.of("ride -1", "shift", "endCarry"), env.log);
		float[] rel = g.rel(ME);
		float[] to = g.apply(0, OrGeo.OR_T_SWAP, rel);
		assertEquals(to[0] - rel[0], env.shifts.get(0)[0], 1e-4);
		assertEquals(to[1] - rel[1] + 1.0, env.shifts.get(0)[1], 1e-4);
		assertEquals(to[2] - rel[2], env.shifts.get(0)[2], 1e-4);
	}

	@Test
	void aLandThatNeverComesLetsThemGoWhenTheClientsPictureDoes() {
		OrHand.Link link = new OrHand.Link();
		link.geo(OrGeo.of(BLOCK, ME, 37.0f, true));
		OrHand h = new OrHand(link, ME, () -> false);
		Env env = new Env();
		run(h, env, ME, 0.0f, 47.7f);
		assertEquals(0, h.riding());
		assertTrue(env.shifts.isEmpty());
		env.log.clear();
		run(h, env, ME, 47.75f, 48.0f);
		assertEquals(1, env.shifts.size(), "put down once, ten seconds past the swap: " + env.log);
		assertEquals(-1, h.riding());
		assertFalse(h.keepsLand());
	}

	@Test
	void theWreckLiftsThemOutOfTheStarAtTheSwap() throws IOException {
		OrWreckRunTest.Built b = OrWreckRunTest.built(37, "near");
		OrHand.Link link = new OrHand.Link();
		OrWreck.Wreck w = b.wreck();
		link.pending(w);
		// (the player standing where the star's rock is: put up on top of it, never lowered)
		double[] inside = {b.star.c[0] + 0.5, b.star.fl - 3.0, b.star.c[2] + 0.5};
		double y = link.safeY(inside);
		assertTrue(y >= inside[1]);
		Integer top = b.star.clearOver(b.star.c[0], b.star.c[2]);
		assertNotNull(top);
		assertEquals((double) top, y, "feet inside the star come up to its top");
		assertEquals(77.0, new OrHand.Link().safeY(new double[] {1, 77.0, 1}), "no wreck: where they are");
	}

	@Test
	void overAnEdgeTheyArePutWhereTheyWereSeenAndLetFall() {
		OrHand h = hand(true, ME, new OrHand.Link());
		Env env = new Env();
		h.tick(0.0f, ME, env);
		env.log.clear();
		// (their island is far under them: out over the disc's rim, after it has begun to lift)
		double[] away = {ME[0] + 300.0, ME[1], ME[2]};
		h.tick(1.0f, away, env);
		assertTrue(env.log.isEmpty(), "while it has not lifted they are on it still: " + env.log);
		h.tick(12.0f, away, env);
		assertEquals(List.of("ride -1", "shift", "endCarry"), env.log);
		assertEquals(-1, h.riding());
		assertFalse(h.keepsLand());
		env.log.clear();
		h.tick(12.05f, away, env);
		assertTrue(env.log.isEmpty());
	}

	/**
	 * A rider who does not stand still (the Rust's {@code orrery_tick}, as it is): walking off the island's footprint ends the ride, and the
	 * player is put where the island is drawn then. Before the island has lifted ({@code lift + 0.6}) nothing is judged, so a rider who is off
	 * their island by then is handed over at that moment, with the island still on the ground: they are left where they stand, the island
	 * goes up without them and round the machine ({@link OrRideOrbitTest}). Later, put where it is drawn then: out past the outer ring, high,
	 * and as far round as it has gone.
	 */
	@Test
	void aRiderWhoWalksOffIsLetGoWhenTheIslandLiftsOrPutWhereItIsAndLetFall() {
		double[] me = OrRideTest.placeOn(2);
		OrHand.Link link = new OrHand.Link();
		OrHand h = hand(true, me, link);
		OrGeo g = link.geo;
		float lift = g.lift[2];
		float[] rel0 = g.rel(me);
		double len = Math.hypot(rel0[0], rel0[2]);
		double ux = rel0[0] / len, uz = rel0[2] / len;
		// (A: walking from the start, 6 blocks a second out along their bearing: off their island long before it lifts)
		Env early = new Env();
		float leftAt = -1.0f;
		for (int k = 0; k <= Math.round(12.0f * 20.0f) && leftAt < 0.0f; k++) {
			float t = k * 0.05f;
			double[] at = {me[0] + ux * 6.0 * t, me[1], me[2] + uz * 6.0 * t};
			h.tick(t, at, early);
			if (early.log.contains("ride -1")) {
				leftAt = t;
			}
		}
		assertTrue(leftAt >= lift + 0.55f && leftAt <= lift + 0.7f, "handed over as the island lifts: " + leftAt + " (lift " + lift + ")");
		double[] s = early.shifts.get(0);
		assertTrue(Math.abs(s[0]) < 3.0 && Math.abs(s[1]) < 3.0 && Math.abs(s[2]) < 3.0, "the island has hardly moved: " + java.util.Arrays.toString(s));
		assertEquals(-1, h.riding());
		// (B: standing till 14 s, then walking out: put where the island is drawn, 150 out and about 76 up, as far round as it has gone, and let fall)
		OrHand.Link link2 = new OrHand.Link();
		OrHand h2 = hand(true, me, link2);
		Env late = new Env();
		float gone = -1.0f;
		double[] where = me;
		for (int k = 0; k <= Math.round(40.0f * 20.0f) && gone < 0.0f; k++) {
			float t = k * 0.05f;
			double w = Math.max(t - 14.0f, 0.0f) * 6.0;
			where = new double[] {me[0] + ux * w, me[1], me[2] + uz * w};
			h2.tick(t, where, late);
			if (late.log.contains("ride -1")) {
				gone = t;
			}
		}
		assertTrue(gone > 14.0f && gone < 34.0f, "walked off their island: " + gone);
		assertEquals(List.of("cmds", "ride 2", "ride -1", "shift", "endCarry"), late.log);
		double[] t2 = late.shifts.get(0);
		// (they stood a little way from where the island is drawn: the island centre is out at 150; the put-down is the picture's, wherever on the island they stood)
		assertTrue(Math.hypot(t2[0], t2[2]) > 60.0 && t2[1] > 50.0, "put where the island is: " + java.util.Arrays.toString(t2));
		// (exactly where the island has carried the point they stood on at that tick, its turn round the machine included)
		float[] relW = g.rel(where), to = g.apply(2, gone, relW);
		assertEquals(to[0] - relW[0], t2[0], 1e-3);
		assertEquals(to[1] - relW[1], t2[1], 1e-3);
		assertEquals(to[2] - relW[2], t2[2], 1e-3);
		System.out.printf("OrHandTest: a rider on island 2 who walks off from the start is let go at %.2f s (lift %.2f) and moved %.2f blocks; one who walks off after 14 s is let go at %.2f s and put %.1f out and %.1f up%n",
				leftAt, lift, Math.sqrt(s[0] * s[0] + s[1] * s[1] + s[2] * s[2]), gone, Math.hypot(t2[0], t2[2]), t2[1]);
	}

	@Test
	void aFirerWhoIsDeadOrElsewhereIsLetGoAtOnce() {
		OrHand h = hand(true, ME, new OrHand.Link());
		Env env = new Env();
		run(h, env, ME, 0.0f, 34.9f);
		env.log.clear();
		env.here = false;
		h.tick(35.0f, ME, env);
		assertEquals(List.of("endCarry"), env.log, "the carry ended, nothing sent to a client that is not theirs");
		assertEquals(-1, h.riding());
		env.log.clear();
		run(h, env, ME, 35.05f, 37.9f);
		assertTrue(env.log.isEmpty(), "and never carried or moved again");
		h.stop(env);
		assertTrue(env.log.isEmpty(), "not in this world: nothing said to them");
	}

	@Test
	void aStopMidRideGivesTheViewBackAndTakesTheEffectsOff() {
		OrHand h = hand(true, ME, new OrHand.Link());
		Env env = new Env();
		run(h, env, ME, 0.0f, 20.0f);
		env.log.clear();
		env.cmds.clear();
		h.stop(env);
		assertEquals(List.of("ride -1", "cmds"), env.log);
		assertEquals(OrHand.UNDO, env.cmds);
		assertEquals(-1, h.riding());
		// (a second stop is quiet)
		env.log.clear();
		h.stop(env);
		assertTrue(env.log.isEmpty());
	}

	@Test
	void aStopInTheHeldSecondsLeavesNoOneHeld() {
		// (the strike's own end of the carry follows `stop`: Strike.endHand; here, that the hand asks for none of its own and says so to the client)
		OrHand h = hand(true, ME, new OrHand.Link());
		Env env = new Env();
		run(h, env, ME, 0.0f, 36.0f);
		env.log.clear();
		h.stop(env);
		assertTrue(env.log.contains("ride -1"));
		assertFalse(h.keepsLand());
	}

	@Test
	void aPlayerNearButNotOnAnIslandIsSparedAndNotCarried() {
		// (off the disc's rim: nothing to ride, 90 blocks from its middle: spared)
		double[] near = {ME[0] + 90.0, ME[1], ME[2]};
		OrHand h = hand(true, near, new OrHand.Link());
		Env env = new Env();
		run(h, env, near, 0.0f, 40.0f);
		assertEquals(List.of("cmds"), env.log, "the effects once, and no ride");
		assertEquals(-1, h.riding());
		assertFalse(h.keepsLand());
		// (far off: not even the effects)
		double[] far = {ME[0] + 400.0, ME[1], ME[2]};
		OrHand f = hand(true, far, new OrHand.Link());
		Env e2 = new Env();
		run(f, e2, far, 0.0f, 40.0f);
		assertTrue(e2.log.isEmpty(), e2.log.toString());
	}

	@Test
	void withTheTerrainLeftAloneNoOneRidesAndTheEffectsAreGivenAllTheSame() {
		OrHand h = hand(false, ME, new OrHand.Link());
		Env env = new Env();
		run(h, env, ME, 0.0f, 40.0f);
		assertEquals(List.of("cmds"), env.log);
		assertEquals(-1, h.riding());
	}

	@Test
	void aStrikeThatRanItsCourseKeepsTheEffectsAndAStopBeforeItsEndTakesThemOff() {
		OrHand h = hand(true, ME, new OrHand.Link());
		Env env = new Env();
		run(h, env, ME, 0.0f, 52.0f);
		env.cmds.clear();
		h.stop(env);
		assertTrue(env.cmds.isEmpty());
	}

	@Test
	void aLinkIsMadeAndTakenOnceOnThisThread() {
		// (another test's plan may have made one, not taken)
		OrHand.Link.take();
		assertNull(OrHand.Link.take());
		OrHand.Link l = OrHand.Link.make();
		assertSame(l, OrHand.Link.take());
		assertNull(OrHand.Link.take(), "taken once");
	}

	@Test
	void anArmedWreckGoesToTheRegistryOfTheWorldItWasBoundTo() throws IOException {
		OrWrecks registry = new OrWrecks();
		OrWrecksTest.FakeSite site = new OrWrecksTest.FakeSite(OrWrecksTest.SERVER);
		OrHand.Link link = new OrHand.Link();
		OrWreck.Wreck w = OrWreckRunTest.built(37, "near").wreck();
		// (told before it is bound, as a strike that is not kept: nothing happens)
		link.arm(w);
		assertEquals(0, registry.count());
		link.bind(registry, site, UUID.randomUUID());
		link.arm(w);
		assertEquals(1, registry.count());
		assertTrue(registry.has(site));
	}
}
