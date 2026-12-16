package dev.orbital.orrery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.orbital.Blocks;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.junit.jupiter.api.Test;

/**
 * The registry that keeps a wreck running after its strike (OrWrecks): its life, on a world that is only a record of what was asked of it.
 * A wreck is ticked, replaced by a new strike of the laser in its world and by none in another, ended and tidied by a stop, by the server
 * stopping and by itself, dropped with a server that is gone, and each player of its world is told the gears' state on their own.
 */
class OrWrecksTest {
	static final Object SERVER = new Object();

	/** A world that records. */
	static final class FakeSite implements OrWrecks.Site {
		final Object server;
		boolean loaded = true;
		OrWreck.Sense sense = OrWreck.Sense.OFF;
		final List<UUID> players = new ArrayList<>();
		final List<Object[]> edits = new ArrayList<>();
		int flushes, reads, commands, sounds, shakes;
		final List<Object[]> sent = new ArrayList<>();
		boolean failEdits;

		FakeSite(Object server) {
			this.server = server;
		}

		@Override
		public Object server() {
			return server;
		}

		@Override
		public String dimension() {
			return OrWreckRunTest.DIM;
		}

		@Override
		public boolean loaded(int x, int z) {
			return loaded;
		}

		@Override
		public OrWreck.Sense sense(int x, int y, int z, String block) {
			reads++;
			assertEquals(OrWreck.MARK_BLOCK, block);
			return sense;
		}

		@Override
		public void edit(Blocks blocks, Object owner) {
			if (failEdits) {
				throw new IllegalStateException("a world that fails");
			}
			edits.add(new Object[] {blocks, owner});
		}

		@Override
		public void flush(Object owner) {
			flushes++;
		}

		@Override
		public void commands(List<String> c) {
			commands += c.size();
		}

		@Override
		public void sound(OrWreck.Snd s) {
			sounds++;
		}

		@Override
		public void shake(OrWreck.Shake s) {
			shakes++;
		}

		@Override
		public List<UUID> players() {
			return new ArrayList<>(players);
		}

		@Override
		public void send(UUID player, CustomPacketPayload p) {
			sent.add(new Object[] {player, p});
		}

		long count(UUID p, Class<?> type) {
			return sent.stream().filter(s -> s[0].equals(p) && type.isInstance(s[1])).count();
		}

		long cleanupEdits() {
			return edits.stream().filter(e -> ((Blocks) e[0]).cleanup).count();
		}
	}

	private static OrWreck.Wreck wreck() throws IOException {
		return OrWreckRunTest.built(37, "near").wreck();
	}

	private static void ticks(OrWrecks r, int n) {
		for (int k = 0; k < n; k++) {
			r.tick(SERVER);
		}
	}

	@Test
	void anIdleRegistryHasNothingToDo() {
		OrWrecks r = new OrWrecks();
		assertEquals(0, r.count());
		ticks(r, 100);
		r.stopAll();
		r.stoppedBy(UUID.randomUUID());
		r.clearAll();
		assertEquals(0, r.count());
	}

	@Test
	void aWreckIsTickedPaintedAndEndsByItself() throws IOException {
		OrWrecks r = new OrWrecks();
		FakeSite site = new FakeSite(SERVER);
		site.sense = OrWreck.Sense.ABSENT;
		r.keep(site, UUID.randomUUID(), wreck());
		assertEquals(1, r.count());
		assertTrue(r.has(site));
		// (the marked block is read every fifth tick until it has been looked for in vain eight times, once the land's last runs have had LAY_GRACE ticks to lay it)
		ticks(r, OrWreck.LAY_GRACE + 400);
		assertEquals((OrWreck.LAY_GRACE - 1) / 5 + 8, site.reads);
		assertTrue(site.edits.size() > 5, "the star is repainted as it cools: " + site.edits.size());
		assertTrue(site.commands > 20 && site.sounds >= 1, "smoke, steam and a chuff");
		assertTrue(site.edits.stream().allMatch(e -> !((Blocks) e[0]).cleanup), "a repaint is dropped when the wreck is, never forced in");
		// (cooled right through: it lets itself go, with nothing to lay)
		ticks(r, 200 * 20);
		assertEquals(0, r.count(), "the wreck ended by itself");
		assertEquals(0, site.cleanupEdits());
		int edits = site.edits.size();
		ticks(r, 100);
		assertEquals(edits, site.edits.size(), "nothing left ticking");
	}

	@Test
	void anUnloadedStarIsNotReadOrCooled() throws IOException {
		OrWrecks r = new OrWrecks();
		FakeSite site = new FakeSite(SERVER);
		site.loaded = false;
		OrWreck.Wreck w = wreck();
		r.keep(site, UUID.randomUUID(), w);
		ticks(r, 300);
		assertEquals(0, site.reads, "a fitting in an unloaded chunk is never asked of the world");
		assertEquals(0, w.cooled);
		assertEquals(0, site.edits.size());
		site.loaded = true;
		ticks(r, 10);
		assertEquals(10, w.cooled);
	}

	@Test
	void aRunMidwayIsLaidDownWhenAnotherStrikeBeginsInThatWorldOnly() throws IOException {
		OrWrecks r = new OrWrecks();
		FakeSite a = new FakeSite(SERVER), b = new FakeSite(SERVER);
		UUID p = UUID.randomUUID();
		a.players.add(p);
		a.sense = OrWreck.Sense.ON;
		b.sense = OrWreck.Sense.OFF;
		OrWreck.Wreck wa = wreck(), wb = wreck();
		r.keep(a, UUID.randomUUID(), wa);
		r.keep(b, UUID.randomUUID(), wb);
		assertEquals(2, r.count());
		ticks(r, 200);
		assertTrue(wa.boxed(), "the gears are out");
		assertTrue(a.count(p, OrNet.Gears.class) >= 1, "the player was given the boxes");
		long turns = a.count(p, OrNet.Turn.class);
		assertTrue(turns > 100, "the clock each tick the gears are out: " + turns);
		int before = a.edits.size();
		// (another strike in a's world: its wreck ends, the four gears laid again where they stop, made at once; the player told they are gone)
		r.begin(a);
		assertEquals(1, r.count());
		assertFalse(r.has(a));
		assertTrue(r.has(b), "the other world's wreck is not touched");
		assertEquals(4, a.edits.size() - before, "four gears laid");
		assertEquals(4, a.cleanupEdits());
		assertTrue(a.flushes >= 1, "and made at once");
		OrNet.Gears last = (OrNet.Gears) a.sent.get(a.sent.size() - 1)[1];
		assertTrue(last.taken(), "the player told the boxes are gone");
		int after = a.sent.size();
		ticks(r, 40);
		assertEquals(after, a.sent.size(), "nothing more for a world with no wreck");
		assertEquals(0, b.cleanupEdits());
	}

	@Test
	void aStopEndsEveryWreckAnOpsOrOnlyThePlayersOwn() throws IOException {
		OrWrecks r = new OrWrecks();
		UUID u1 = UUID.randomUUID(), u2 = UUID.randomUUID();
		FakeSite a = new FakeSite(SERVER), b = new FakeSite(SERVER), c = new FakeSite(SERVER);
		r.keep(a, u1, wreck());
		r.keep(b, u2, wreck());
		r.keep(c, u1, wreck());
		r.stoppedBy(u1);
		assertEquals(1, r.count());
		assertTrue(r.has(b) && !r.has(a) && !r.has(c));
		assertTrue(a.flushes >= 1 && c.flushes >= 1 && b.flushes == 0);
		r.stoppedBy(UUID.randomUUID());
		assertEquals(1, r.count(), "another player's stop leaves it be");
		r.stopAll();
		assertEquals(0, r.count());
		assertTrue(b.flushes >= 1);
		// (twice over harms nothing)
		r.stopAll();
		r.clearAll();
	}

	@Test
	void theServerStoppingEndsAndForgetsAndAWorldOfAnotherServerIsDropped() throws IOException {
		OrWrecks r = new OrWrecks();
		FakeSite mine = new FakeSite(SERVER), gone = new FakeSite(new Object());
		r.keep(mine, UUID.randomUUID(), wreck());
		r.keep(gone, UUID.randomUUID(), wreck());
		ticks(r, 3);
		assertEquals(1, r.count(), "a world of a server that is gone is dropped, not ticked");
		assertEquals(0, gone.edits.size() + gone.commands + gone.flushes, "and nothing asked of it");
		r.clearAll();
		assertEquals(0, r.count());
		assertTrue(mine.flushes >= 1);
	}

	@Test
	void eachPlayerIsToldTheGearsOnTheirOwn() throws IOException {
		OrWrecks r = new OrWrecks();
		FakeSite site = new FakeSite(SERVER);
		site.sense = OrWreck.Sense.ON;
		UUID p1 = UUID.randomUUID(), p2 = UUID.randomUUID();
		site.players.add(p1);
		OrWreck.Wreck w = wreck();
		r.keep(site, UUID.randomUUID(), w);
		ticks(r, 60);
		assertTrue(w.boxed());
		assertEquals(1, site.count(p1, OrNet.Gears.class));
		assertEquals(0, site.count(p2, OrNet.Gears.class), "not in the world: told nothing");
		// (one comes into the world: given the gears as they are, the very next tick)
		site.players.add(p2);
		ticks(r, 1);
		assertEquals(1, site.count(p2, OrNet.Gears.class));
		OrNet.Gears given = (OrNet.Gears) site.sent.stream().filter(s -> s[0].equals(p2) && s[1] instanceof OrNet.Gears).findFirst().orElseThrow()[1];
		assertEquals(4, given.runs().size());
		assertEquals(w.gears().boxes().length, given.boxes().length);
		assertTrue(given.since() > 0.0f);
		assertEquals(1, site.count(p1, OrNet.Gears.class), "the other one is not told again");
		// (one leaves: told no more; and given the gears again when they come back)
		long turns = site.count(p1, OrNet.Turn.class);
		site.players.remove(p1);
		ticks(r, 5);
		assertEquals(turns, site.count(p1, OrNet.Turn.class));
		site.players.add(p1);
		ticks(r, 1);
		assertEquals(2, site.count(p1, OrNet.Gears.class));
		assertNotNull(given);
	}

	@Test
	void aWorldThatFailsDropsItsWreckAndTheOthersGoOn() throws IOException {
		OrWrecks r = new OrWrecks();
		FakeSite bad = new FakeSite(SERVER), good = new FakeSite(SERVER);
		bad.failEdits = true;
		r.keep(bad, UUID.randomUUID(), wreck());
		r.keep(good, UUID.randomUUID(), wreck());
		ticks(r, 30);
		assertFalse(r.has(bad));
		assertTrue(r.has(good));
	}

	@Test
	void aSecondWreckInAWorldReplacesTheFirst() throws IOException {
		OrWrecks r = new OrWrecks();
		FakeSite site = new FakeSite(SERVER);
		UUID u1 = UUID.randomUUID(), u2 = UUID.randomUUID();
		r.keep(site, u1, wreck());
		r.keep(site, u2, wreck());
		assertEquals(1, r.count());
		r.stoppedBy(u1);
		assertEquals(1, r.count(), "the first's firer no longer owns what is there");
		r.stoppedBy(u2);
		assertEquals(0, r.count());
	}
}
