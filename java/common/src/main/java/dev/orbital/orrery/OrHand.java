package dev.orbital.orrery;

import dev.orbital.Log;
import dev.orbital.OrbitalMod;
import dev.orbital.Plan;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * The firer's hand on the server for as long as the strike runs (lib.rs's {@code orrery_tick}, the swap's handover from {@code frame}
 * and the effects it gives as it fires): the rider's carry (held where they are while the old land goes from under them and the new is
 * laid; put where they were seen and let fall when they go over an island's edge or into a crack; onto the island where it comes to
 * rest, up onto the fallen star where that would be round them), and the resistance and fire resistance it gives anyone standing in
 * the disc as it opens. They are put down only once the swap's land is all in ({@link OrLandGate#landIn}; the Rust's always is by the
 * swap): put down before it they fell through where it was about to be, and ended under the island. Until then they are held, and their client,
 * told the same, keeps the old land and the warp on as at the swap. A {@code Plan.HandTick}, set by {@code StrikeBeside.orrery} as the strike starts (it is not in the plan, as in
 * the Rust it is lib.rs's, so the parity dumps have none).
 *
 * <p><b>The firer is let go, never left held:</b> a hand that is stopped (the strike ended, {@code /orbital stop}, the server stopping)
 * puts the client's view back at once ({@link OrNet.Ride} -1), the strike ends the carry itself, and the effects given are taken off
 * if the strike did not run its course. A firer who is dead or in another world is let go at their next tick; one who has disconnected
 * is not ticked at all (the strike's own end lets go of them). The server's half of the ride is this; the client's (the view's offset,
 * from the {@link OrNet.Ride} packet and the islands) is package D's.
 *
 * <p>It holds nothing but its own strike's: {@link Link} is made by that strike's plan and taken by that strike's start.
 *
 * <p><b>Owner: package B.</b>
 */
public final class OrHand implements Plan.HandTick {
	/** How far from the middle of the disc a player is given the effects though they ride no island. */
	static final double SPARED_WITHIN = 100.0;
	/** The effects as the Rust gives them (lib.rs): resistance V for a minute, fire resistance for ninety seconds. */
	static final List<String> EFFECTS = List.of("effect give @s minecraft:resistance 60 4 true", "effect give @s minecraft:fire_resistance 90 0 true");
	static final List<String> UNDO = List.of("effect clear @s minecraft:resistance", "effect clear @s minecraft:fire_resistance");

	/**
	 * What a strike's plan and its hand share: the plan makes it ({@link #make}) and fills it with its islands and, as the swap goes in, the
	 * wreck ({@link OrWreck.Keeper}); the strike's start takes it ({@link #take}) and binds it to the world and the firer, which is where
	 * the wreck goes when it is armed. One object a strike: made and taken in the one call of the strike's start, on the server thread.
	 */
	public static final class Link implements OrWreck.Keeper {
		private static final ThreadLocal<Link> NEXT = new ThreadLocal<>();

		volatile OrGeo geo;
		private volatile OrWreck.Wreck wreck;
		private OrWrecks registry;
		private OrWrecks.Site site;
		private UUID owner;

		/** A new link, the next {@link #take} on this thread's. */
		public static Link make() {
			Link l = new Link();
			NEXT.set(l);
			return l;
		}

		/** The link the last {@link #make} on this thread made, once (null: none). */
		public static Link take() {
			Link l = NEXT.get();
			NEXT.remove();
			return l;
		}

		/** The strike's islands. */
		public void geo(OrGeo geo) {
			this.geo = geo;
		}

		/** Where an armed wreck goes: this world, kept for the firer {@code owner}. */
		public void bind(OrWrecks registry, OrWrecks.Site site, UUID owner) {
			this.registry = registry;
			this.site = site;
			this.owner = owner;
		}

		@Override
		public void pending(OrWreck.Wreck w) {
			wreck = w;
		}

		@Override
		public void arm(OrWreck.Wreck w) {
			wreck = w;
			if (registry != null && site != null) {
				registry.keep(site, owner, w);
			}
		}

		/** Feet at {@code at} lifted onto the wreck if it would be round them (the wreck, once it is worked out; else as they are). */
		double safeY(double[] at) {
			OrWreck.Wreck w = wreck;
			return w == null ? at[1] : w.safeY(at);
		}
	}

	private final Link link;
	private final double[] me;
	private final BooleanSupplier landIn;
	private boolean started;
	/** The island the firer rides; -1: none (or the ride is over). */
	private int riding = -1;
	private boolean given;
	private float last;

	/** {@code me}: where the firer stood as the strike began. */
	public OrHand(Link link, double[] me) {
		this(link, me, OrLandGate::landIn);
	}

	/** The same, told whether the swap's land is all in by {@code landIn} (asked from the swap on, each tick till it is). */
	OrHand(Link link, double[] me, BooleanSupplier landIn) {
		this.link = link;
		this.me = me.clone();
		this.landIn = landIn;
	}

	/** Only a ride holds the strike's land (the carry works on it): once it is over, or if there was none, the strike's land is let go as for any strike. */
	@Override
	public boolean keepsLand() {
		return !started || riding >= 0;
	}

	/** The island the firer rides, -1 if none or the ride is over. */
	public int riding() {
		return riding;
	}

	@Override
	public void tick(float t, double[] at, Plan.HandEnv env) {
		last = t;
		OrGeo g = link.geo;
		if (g == null) {
			return;
		}
		if (!started) {
			started = true;
			riding = g.rider;
			float[] r = g.rel(me);
			// (anyone standing in the disc as it opens, rider or not, is spared the fall and the fire under it)
			if (riding >= 0 || Math.hypot(r[0], r[2]) < SPARED_WITHIN) {
				env.cmds(EFFECTS);
				given = true;
			}
			if (riding >= 0) {
				// (the Rust's own line: what a log needs to say whether a ride was begun and when it ended)
				Log.detail(OrbitalMod.LOGGER, "orrery: riding island {}", riding);
				ride(env, riding);
			}
		}
		if (riding < 0) {
			return;
		}
		if (!env.here()) {
			// (dead, or in another world: nothing of the ride is theirs any more)
			riding = -1;
			env.endCarry();
			return;
		}
		float[] rel = g.rel(at);
		if (g.terrain && t >= OrGeo.OR_T_SWAP - 3.0f) {
			if (t < OrGeo.OR_T_SWAP || (t < OrGeo.OR_T_SWAP + OrFrame.LATE_MAX && !landIn.getAsBoolean())) {
				// (held where they are while the old land goes from under them and the new is laid: the client moves the picture over; and on past the
				// swap while the land is not all in, as long as the client's picture waits for it: OrFrame)
				env.carry(0.0f, 0.0f, 0.0f, 0.0f);
				return;
			}
			// (onto the island where it came to rest, a little over it: the picture doesn't jump; up onto the fallen star where that would be
			// round them)
			float[] to = g.apply(riding, Math.min(t, OrGeo.OR_T_SWAP), rel);
			double[] feet = {at[0] + (double) (to[0] - rel[0]), at[1] + (double) (to[1] - rel[1]) + 1.0, at[2] + (double) (to[2] - rel[2])};
			double y = link.safeY(feet);
			handOver(env, t, "the swap", (double) (to[0] - rel[0]), y - at[1], (double) (to[2] - rel[2]));
			return;
		}
		OrGeo.Cell c = g.cell(rel[0], rel[2]);
		if (t < g.lift[riding] + 0.6f || (c != null && c.island() == riding && c.edge() > OrGeo.OR_EDGE)) {
			return;
		}
		// (off their island, over its edge or into a crack: put where they were seen and let fall from there for real)
		float[] to = g.apply(riding, t, rel);
		handOver(env, t, c == null ? "out of the disc" : c.island() == riding ? "at the edge of their island" : "on another island, " + c.island(),
				(double) (to[0] - rel[0]), (double) (to[1] - rel[1]), (double) (to[2] - rel[2]));
	}

	/** The ride's packet, once the client handles them. */
	private static void ride(Plan.HandEnv env, int island) {
		if (OrNet.CLIENT_HANDLES) {
			env.send(new OrNet.Ride(island));
		}
	}

	/** The view's offset gone and the player put where they were seen, together (the packet first, the move after). */
	private void handOver(Plan.HandEnv env, float t, String why, double dx, double dy, double dz) {
		// (the Rust's "off island N at T s", with why: a rider who walked off, or flew off, ends the ride here; the island they stood on goes on without them)
		Log.detail(OrbitalMod.LOGGER, "orrery: off island {} at {} s: {}, put {} {} {} from where they stand", riding, Plan.f2(t), why, Plan.f2((float) dx), Plan.f2((float) dy), Plan.f2((float) dz));
		riding = -1;
		ride(env, -1);
		env.shift(dx, dy, dz);
		env.endCarry();
	}

	@Override
	public void stop(Plan.HandEnv env) {
		boolean here = env.here();
		if (riding >= 0 && here) {
			// (the strike ended or was stopped while they rode: the view back where they are)
			ride(env, -1);
		}
		riding = -1;
		// (a strike that did not run its course leaves no one proof against everything: what it gave is taken off)
		if (given && here && last < OrGeo.OR_LEN - 0.5f) {
			env.cmds(UNDO);
		}
		given = false;
	}
}
