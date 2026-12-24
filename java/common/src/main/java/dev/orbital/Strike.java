package dev.orbital;

import dev.orbital.world.BlockEdits;
import dev.orbital.world.Columns;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.phys.Vec3;

/**
 * A strike under way on the server, and the list of all of them: its plan's events played on the server's tick in time order (the
 * Rust mod's playback in lib.rs: `step`), the block-changing commands within the tick's budgets (lib.rs's `carve`, shared by every
 * strike on, each taking its turn first: `tickAll`), the plan's actions (`play`), the commands run as the firer (`run`), its hand on
 * the firer, and `/orbital stop` (`stopAll`, `stopOf`).
 *
 * <p>Its parts, one each a strike, in classes of their own: `LaserSpec` (how this laser is planned and played: the plan's call, its
 * land's numbers, its work beside the plan, `StrikeBeside`), `StrikeLand` (the land held loaded: tickets, their pacing, the early
 * release), `StrikeViewers` (who sees and hears it: its pass, table, sounds, shoves, flashes, shakes) and `StrikeCommands` (what a
 * plan's command needs and costs, read off its text).
 *
 * <p>Entry points: `start` (DesignatorItem.fire, FireHold, the game tests), `tickAll` (the server's tick, OrbitalMod), `stopAll` /
 * `stopOf` (OrbitalCommands.stop), `serverStopping`. The tick's work is named for tools/sweep/TickJfr.java by `Strike.tickAll` and
 * `Strike.run`: keep those names. Covered by the server game tests (fabric/src/gametest: every laser, ForceloadTests,
 * MultiStrikeTests); the plans themselves by the parity dumps and GoldenPlanTest.
 */
public final class Strike {
	/** A tick's budgets, shared by every strike on (lib.rs's BLOCK_BUDGET and CARVE_CMDS): blocks changed, and commands run. */
	private static final int BLOCK_BUDGET = 20_000, CMD_BUDGET = 400;
	/** The strikes on, in the order they were fired. */
	private static final List<Strike> ACTIVE = new ArrayList<>();
	/** [api] The strikes that ended this tick, told to other mods once the list is settled. */
	private static final List<Strike> ENDED = new ArrayList<>();
	/** Which strike goes first at this tick's budgets: one more each tick, so none always gets what the others leave. */
	private static int turn;
	/** The server the strikes run on (for the block edits' tick, which goes on after the last strike). */
	private static MinecraftServer server;

	/** What is left of this tick's budgets as the strikes take their turns. */

	private static final class Budget {
		int blocks = BLOCK_BUDGET;
		int cmds = CMD_BUDGET;
	}

	private static int nextId;
	/** Who sees and hears it, and what they are sent (its pass, table, sounds, shoves, flashes, shakes). */
	final StrikeViewers view = new StrikeViewers(this);
	/** The land it holds loaded, and how (tickets, their pacing, the early release; StrikeLand). */
	final StrikeLand land;
	/** This strike's name for the client (Net.StrikeFx.id). */
	public final int id = ++nextId;
	/**
	 * [rcfix] The entity tag every falling block this strike throws carries (`StrikeCommands.tagThrow`), so its end-of-strike tidy
	 * (StrikeLand.landStuckThrows) puts down its own throws only. Random, not the id: a frozen throw saved with an old strike's tag
	 * must not be taken for a new strike's after the server starts again.
	 */
	final String throwTag = "orbitallaser.throw." + Long.toHexString(java.util.concurrent.ThreadLocalRandom.current().nextLong());
	/** The player who fired it. */
	final ServerPlayer player;
	final ServerLevel level;
	/** The point it was fired at. */
	final Vec3 target;
	final Laser laser;
	/** How the server plays this laser (LaserSpec: its plan, its land, its work beside the plan). */
	final LaserSpec spec;
	final int bx, by, bz;
	final float shaderSeed;
	final Settings.Player opts;
	/** The commands that wait for spare budget (Plan.Spare). */
	private final ArrayDeque<String> spare = new ArrayDeque<>();
	/** The strike time already played when it began (/orbital skip): events due before it are left out. */
	private float skipped;
	float startOffset;
	int startTick;
	/** The plan's events not yet played, soonest first; events due at the same time in the order the plan made them. */
	private final PriorityQueue<Node> queue = new PriorityQueue<>((a, b) -> {
		int byTime = Float.compare(a.ev().t(), b.ev().t());
		return byTime != 0 ? byTime : Long.compare(a.seq(), b.seq());
	});
	private long seq;

	/** An event in the queue, with its place in the plan's order. */
	private static final class Node {
		final long seq;
		final Plan.Ev ev;
		/** doneWithLand's answer for this event, worked out once: 0 not yet, 1 leaves the land (its chunks in `pins`), 2 does not. */
		byte land;
		long[] pins;

		Node(long seq, Plan.Ev ev) {
			this.seq = seq;
			this.ev = ev;
		}

		long seq() {
			return seq;
		}

		Plan.Ev ev() {
			return ev;
		}
	}

	/** The event the last doneWithLand stopped at (it holds the land while it waits: it is still queued while not yet due). */
	private Node landBlocker;
	/** doneWithLand's answers for the spare commands, by the command (the same string object while it waits). */
	private final java.util.IdentityHashMap<String, long[]> spareLand = new java.util.IdentityHashMap<>();
	/** The clock of this strike's last step (what it played up to). */
	private float stepNow = Float.NEGATIVE_INFINITY;

	/** How many ticks the strike has played (its clock: `tick` / 20 s, the Fold's starting under 0). */
	int tick;

	/** The strike's clock now, in seconds (world/LateEdits asks it of an owner). */
	public float clock() {
		return tick / 20f;
	}
	/** The tick its own clock ends at (its land may still be going in after it). */
	private final int endTick;
	final float length; // [features hook]
	/** [farland] Its land has been offered to the far land as it leaves it (farLandHolds): a later ask is made at once. */
	private boolean farSettled;

	/**
	 * [farland] Whether strike `id` is on and its land not yet let go: an ask for the far land as it leaves the land is held till then
	 * (FarLandServer.holdLand).
	 */
	public static boolean farLandOpen(int id) {
		for (Strike s : ACTIVE) {
			if (s.id == id) {
				return !s.farSettled;
			}
		}
		return false;
	}

	/**
	 * [farland] Its land is done and about to be let go (the early release, its plan's last removes, its end): the far land asked for as
	 * it leaves the land is read first, while it is still loaded. True while that holds the land (a few ticks).
	 */
	boolean farLandHolds() {
		farSettled = true;
		return dev.orbital.farland.FarLandServer.holdLand(id);
	}

	private Strike(ServerPlayer player, Vec3 target, Laser laser, int bx, int by, int bz, float shaderSeed, Settings.Player opts,
			List<Plan.Ev> events, float length) {
		this.player = player;
		this.level = (ServerLevel) player.level();
		this.target = target;
		this.laser = laser;
		this.spec = LaserSpec.require(laser);
		this.bx = bx;
		this.by = by;
		this.bz = bz;
		this.shaderSeed = shaderSeed;
		this.opts = opts;
		this.endTick = Math.round(length * 20f);
		this.length = length; // [features hook] (the World Eater's take's length, for the client)
		this.land = new StrikeLand(this, spec);
		this.me = new double[] {player.getX(), player.getY(), player.getZ()};
		this.fireX = (float) player.getX();
		this.fireY = (float) player.getY();
		this.fireZ = (float) player.getZ();
		add(events);
	}

	/** Where the firer stood as it fired: the pass's "player" (the Rust's `me`), the same for every viewer. */
	final float fireX, fireY, fireZ;
	/** The same, as the plan was given it. */
	final double[] me;
	/** Whether this strike changes the land (the Convergence's pass reads it: its cracks are drawn in only where the land is not cut). */
	boolean terrain;
	/** The laser's own work beside its plan (StrikeBeside: a carry, the Fold's level, the World Eater's cap), or null. */
	private StrikeBeside beside;

	/** A per-tick hook on the firer (a plan's Plan.Hand, the World Eater's; or the Unloading's, set as it starts): samples them, knocks them back, carries them. */
	private Plan.HandTick hand;
	private int handSneak;
	private boolean handCarrying;

	/** The strike is over (ended or stopped): its work beside the plan stops and the hook lets go of the firer. */
	private void endHand() {
		StrikeBeside b = beside;
		beside = null;
		if (b != null) {
			b.stop();
		}
		if (hand != null) {
			Plan.HandTick h = hand;
			hand = null;
			h.stop(handEnv);
			handEnv.endCarry();
		}
	}

	// ---- what a laser's starter and its work beside the plan (LaserSpec, StrikeBeside) set; they read the fields above ----

	void beside(StrikeBeside b) {
		beside = b;
	}

	/** The time of the next event of the plan not yet played (+inf: none): what a laser's own work beside the plan asks to know the plan has got somewhere. */
	float nextDue() {
		Node n = queue.peek();
		return n == null ? Float.POSITIVE_INFINITY : n.ev.t();
	}

	void hand(Plan.HandTick h) {
		hand = h;
	}

	/** Its clock started `seconds` early (the Fold's lead), unless it was started part way in. */
	void leadClock(float seconds) {
		if (tick == 0) {
			tick = -(int) (seconds * 20.0f);
			skipped = -seconds;
			startOffset = -seconds;
		}
	}

	/** A command run as the firer, with a source of its own (the Earthquake's sounds at a point that could not go as a packet). */
	void runAsFirer(String c) {
		var src = player.createCommandSourceStack().withPermission(LevelBasedPermissionSet.OWNER).withSuppressedOutput();
		run(level.getServer().getCommands(), src, c);
	}

	/** A command run as the firer in this tick's playback (as the plan's own are). */
	void runCommand(String c) {
		run(stepCommands, stepSrc, c);
	}

	/** The command dispatcher and the firer's source this tick's playback runs commands with. */
	private net.minecraft.commands.Commands stepCommands;
	private net.minecraft.commands.CommandSourceStack stepSrc;

	/** What a Plan.Hand hook can do to the firer. */
	private final Plan.HandEnv handEnv = new Plan.HandEnv() {
		@Override
		public boolean carry(float x, float y, float z, float turn) {
			if (player.isSpectator() || player.isRemoved()) {
				return false;
			}
			// (through the carry's link: worked out from where the moves sent will leave them, made one a tick on their client)
			boolean held = CarryLink.of(player).move(x, y, z, turn);
			handCarrying = true;
			// (held unless a deliberate break free: sneak held half a second, which the server knows and their client says)
			return held && handSneak < 10;
		}

		@Override
		public void shake(float strength, float seconds) {
			view.clientEffect(String.format(java.util.Locale.ROOT, "@shake %.2f %.2f", Math.max(0f, Math.min(1f, strength)), seconds));
		}

		@Override
		public void push(float x, float y, float z) {
			if (!player.isSpectator()) {
				dev.orbital.platform.Services.PLATFORM.send(player, new Net.Push(StrikeViewers.clamp4(x), StrikeViewers.clamp4(y), StrikeViewers.clamp4(z)));
			}
		}

		@Override
		public void cmds(List<String> commands) {
			var src = player.createCommandSourceStack().withPermission(LevelBasedPermissionSet.OWNER).withSuppressedOutput();
			var cs = level.getServer().getCommands();
			for (String c : commands) {
				// (a `tp` of the firer: where their client said the carry's moves left them is not where they are now)
				if (c.startsWith("tp ") || c.contains(" run tp ")) {
					CarryLink.of(player).shifted();
				}
				// (a sound at a point as the plans' own go, faded over its own reach: the playsound command reaches only players
				// within 16 blocks x its volume, so the Earthquake's falling trees, slabs and calves were heard by nobody further off)
				if (!view.followingSound(c, false)) {
					run(cs, src, c);
				}
			}
		}

		@Override
		public boolean flying() {
			return player.getAbilities().flying;
		}

		@Override
		public double yaw() {
			return player.getYRot();
		}

		@Override
		public double pitch() {
			return player.getXRot();
		}

		@Override
		public void release(float x, float y, float z) {
			if (player.isSpectator()) {
				return;
			}
			// (the throw goes with the end, after the moves before it)
			CarryLink.of(player).end(new float[] {StrikeViewers.clamp4(x), StrikeViewers.clamp4(y), StrikeViewers.clamp4(z)});
			handCarrying = false;
		}

		@Override
		public void words(int index, int[] words) {
			view.putWords(index, words);
		}

		@Override
		public boolean shift(double x, double y, double z) {
			if (player.isSpectator() || player.isRemoved()) {
				return false;
			}
			player.teleportTo(level, player.getX() + x, player.getY() + y, player.getZ() + z, java.util.Set.of(), player.getYRot(), player.getXRot(), false);
			CarryLink.of(player).shifted();
			return true;
		}

		@Override
		public void send(net.minecraft.network.protocol.common.custom.CustomPacketPayload payload) {
			dev.orbital.platform.Services.PLATFORM.send(player, payload);
		}

		@Override
		public boolean here() {
			return !player.isRemoved() && player.isAlive() && player.level() == level;
		}

		@Override
		public void endCarry() {
			if (handCarrying) {
				CarryLink.of(player).end(null);
				handCarrying = false;
			}
		}
	};

	private void add(List<Plan.Ev> events) {
		for (Plan.Ev e : events) {
			queue.add(new Node(seq++, e));
		}
	}

	/** Whether a laser's strike is played by the port: it has a LaserSpec entry (every laser of Horizon 0.5.19 and the Unloading). */
	public static boolean isPorted(String key) {
		return LaserSpec.of(key) != null;
	}

	/** TEST HOOK (src/gametest): how many strike commands threw, since the game started. */
	private static volatile int failedCommands;

	/** TEST HOOK (src/gametest): the count of strike commands that failed (the same ones logged "strike command failed"). */
	public static int failedCommands() {
		return failedCommands;
	}

	/** How many strikes are on. */
	public static int count() {
		return ACTIVE.size();
	}

	/**
	 * `/orbital stop` (an op's, or the console's, or the last strikes' own firer's): every strike ends where it is, its waiting
	 * work dropped (but the edits that must be made), its land let go, and every player's pictures, shakes, flashes and
	 * strike sounds cut.
	 */
	public static void stopAll(MinecraftServer server) {
		stopAll(server, true);
	}

	/** `stopAll`; {@code wrecks}: the Orrery's wrecks end too (an op's stop; a player's own stop ends only theirs, `stopOf`). */
	private static void stopAll(MinecraftServer server, boolean wrecks) {
		for (Strike s : ACTIVE) {
			s.endHand();
			// [forceload] every chunk ticket it holds let go, whatever its plan still had waiting ([stop pacing] FORCE_A_TICK chunks a
			// tick from the next: all at once was a 1.1 s tick on the Supervolcano, vanilla saving every chunk past 2,000 in one tick)
			s.land.releaseAll(true);
			s.queue.clear();
			s.carving.clear();
			s.spare.clear();
			// (the edits that must be made whatever happens stay, and go in)
			BlockEdits.cancel(s);
		}
		List<Strike> stopped = new ArrayList<>(ACTIVE); // [api]
		ACTIVE.clear();
		Columns.clear();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			dev.orbital.platform.Services.PLATFORM.send(p, new Net.StopFx());
			// (every sound a strike may still be playing cut for them: the mod's own and the game's that the plans play)
			for (String sound : OrbitalSounds.cutOnStop()) {
				try {
					p.connection.send(new ClientboundStopSoundPacket(Identifier.parse(sound), null));
				} catch (RuntimeException ignored) {
					// (an id the game would not take: nothing to cut)
				}
			}
		}
		for (Strike s : stopped) {
			s.finished(true); // [api]
		}
		if (wrecks) {
			// (what a strike of the Orrery left running ends too, its gears laid down: dev.orbital.orrery.OrWrecks)
			dev.orbital.orrery.OrWrecks.SERVER.stopAll();
		}
	}

	/** [multiplayer] How many of the strikes on were fired by `p`. */
	public static int countOf(ServerPlayer p) {
		int n = 0;
		for (Strike s : ACTIVE) {
			if (s.player.getUUID().equals(p.getUUID())) {
				n++;
			}
		}
		return n;
	}

	/** [pack] How many strikes are playing: from their fire to the end of their own clock (the land they leave may still be going in). */
	public static int playing() {
		int n = 0;
		for (Strike s : ACTIVE) {
			if (s.tick <= s.endTick) {
				n++;
			}
		}
		return n;
	}

	/** [pack] How many of the strikes playing were fired by the player `id`. */
	public static int playingOf(java.util.UUID id) {
		int n = 0;
		for (Strike s : ACTIVE) {
			if (s.tick <= s.endTick && s.player.getUUID().equals(id)) {
				n++;
			}
		}
		return n;
	}

	/**
	 * [multiplayer] `/orbital stop` from a player who is not an op: only the strikes they fired end, as stopAll ends each; the
	 * pictures and the sounds that every strike shares (`StopFx`, the `stopsound`s) are cut for everyone only when none is left.
	 */
	public static void stopOf(MinecraftServer server, ServerPlayer p) {
		// (the wreck their Orrery left ends with it)
		dev.orbital.orrery.OrWrecks.SERVER.stoppedBy(p.getUUID());
		List<Strike> mine = new ArrayList<>();
		for (Strike s : ACTIVE) {
			if (s.player.getUUID().equals(p.getUUID())) {
				mine.add(s);
			}
		}
		if (mine.size() == ACTIVE.size()) {
			stopAll(server, false);
			return;
		}
		for (Strike s : mine) {
			s.endHand();
			s.land.releaseAll(true); // [forceload] [stop pacing]
			s.queue.clear();
			s.carving.clear();
			s.spare.clear();
			BlockEdits.cancel(s);
			// (its picture ends for whoever was shown it, as a strike that has run its course does)
			Net.StrikeClock c = new Net.StrikeClock(s.id, Net.StrikeClock.ENDED);
			s.view.forViewers(v -> dev.orbital.platform.Services.PLATFORM.send(v, c));
		}
		ACTIVE.removeAll(mine);
		for (Strike s : mine) {
			s.finished(true); // [api]
		}
	}

	/** How many chunks the strikes hold now, every kind (TEST HOOK, src/gametest). */
	public static int heldChunks() {
		return StrikeLand.heldChunks();
	}

	/** TEST HOOK (src/gametest): how many of those chunks stopped strikes have still to let go (held by no strike on). */
	public static int releasingChunks() {
		return StrikeLand.releasingChunks();
	}

	/** TEST HOOK (src/gametest): the holds of strikes on and shots waiting, not counting what stopped strikes have still to let go. */
	public static int holdsNotReleasing() {
		return StrikeLand.holdsNotReleasing();
	}

	/** TEST HOOK (src/gametest): commands left out for want of their chunks after a strike let its land go early (none expected). */
	public static int lostAfterRelease() {
		return StrikeLand.lostAfterRelease();
	}

	/**
	 * Whether nothing of this strike's playback can touch its land again (StrikeLand.releaseLand): every stage has run (a stage not
	 * yet run could make edits or reads anywhere), every edit of its own is in, no block command waits, no instanced throw is in the
	 * air, no hand or work beside the plan holds it (a carry, the Fold); and what is still due either leaves the land alone or has a
	 * place, whose chunks are added to `pinned` (StrikeCommands.leavesLand).
	 */
	boolean doneWithLand(it.unimi.dsi.fastutil.longs.LongOpenHashSet pinned) {
		if ((hand != null && hand.keepsLand()) || (beside != null && beside.keepsLand())) {
			return false;
		}
		if (!carving.isEmpty() || BlockEdits.pending(this) || dev.orbital.debris.Debris.alive() > 0) {
			return false;
		}
		// (the event that held it last time, if still queued (not yet due: nothing takes an event out of the queue before it is due but
		// a stop, which clears it), holds it still: no walk. Each event's answer is worked out once, not every second: the Downfall's
		// queue of thousands of commands parsed each time made 40-50 ms ticks)
		if (landBlocker != null && landBlocker.ev.t() > stepNow && !queue.isEmpty()) {
			return false;
		}
		landBlocker = null;
		for (Node n : queue) {
			if (n.land == 0) {
				Plan.Ev e = n.ev;
				long[] p;
				if (e.job() != null) {
					p = null;
				} else {
					p = switch (e.act()) {
						case null -> e.cmd() == null ? StrikeCommands.NO_PINS : StrikeCommands.landPins(e.cmd());
						case Plan.Spare sp -> StrikeCommands.landPins(sp.cmd());
						case Plan.Words w -> StrikeCommands.NO_PINS;
						case Plan.Table t -> StrikeCommands.NO_PINS;
						case Plan.Shove sh -> StrikeCommands.NO_PINS;
						case Plan.SoundFrom f -> StrikeCommands.NO_PINS;
						default -> null;
					};
				}
				n.land = p == null ? (byte) 2 : (byte) 1;
				n.pins = p;
			}
			if (n.land == 2) {
				landBlocker = n;
				return false;
			}
			for (long k : n.pins) {
				pinned.add(k);
			}
		}
		for (String c : spare) {
			long[] p = spareLand.computeIfAbsent(c, StrikeCommands::landPins);
			if (p == null) {
				return false;
			}
			for (long k : p) {
				pinned.add(k);
			}
		}
		return true;
	}

	/**
	 * [forceload] The server is stopping (before it saves): every strike ends as `/orbital stop` ends it, its tickets let go and its
	 * edits dropped (but those part made, which are finished), so nothing of it is saved, runs on or loads in the next world opened
	 * in this game. The land it changed stays as far as it got.
	 */
	public static void serverStopping(MinecraftServer s) {
		if (!ACTIVE.isEmpty()) {
			dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: the server is stopping: {} strike(s) ended where they were", ACTIVE.size());
			try {
				stopAll(s);
			} catch (RuntimeException ex) {
				OrbitalMod.LOGGER.warn("orbital: ending the strikes as the server stopped", ex);
			}
		}
		// (the Orrery's wreck is forgotten with its world: nothing of it carried into the next one)
		try {
			dev.orbital.orrery.OrWrecks.SERVER.clearAll();
		} catch (RuntimeException ex) {
			OrbitalMod.LOGGER.warn("orbital: ending the wrecks as the server stopped", ex);
		}
		ACTIVE.clear();
		ENDED.clear();
		Columns.clear();
		String kills = dev.orbital.world.StrikeKills.summary();
		if (kills != null) {
			dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: {}", kills);
		}
		dev.orbital.world.StrikeKills.clear();
		StrikeLand.clearAll();
		server = null;
	}

	/** Starts `player`'s loaded laser at `point` (block bx, by, bz): false if it can't be (a laser not played here). Timed for the log. */
	public static boolean start(ServerPlayer player, Vec3 point, int bx, int by, int bz, boolean terrain) {
		long startNs = System.nanoTime();
		try {
			boolean on = startTimed(player, point, bx, by, bz, terrain);
			if (on) {
				dev.orbital.world.WorkerCap.strike(player.level().getServer()); // (the worker pool may be held while its force-loaded land is generated)
			}
			return on;
		} finally {
			long ms = (System.nanoTime() - startNs) / 1_000_000;
			if (ms > 50) {
				dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: planning the strike took {} ms", ms);
			}
		}
	}

	private static boolean startTimed(ServerPlayer player, Vec3 point, int bx, int by, int bz, boolean terrain) {
		ServerLevel level = (ServerLevel) player.level();
		Settings.Player opts = Settings.of(player.getUUID());
		// [pack] the dimension's own id and heights (world/Heights): a modded dimension or a taller or shorter world digs to its own
		// bedrock and clears to its own sky; the vanilla three come out as before
		String dim = dev.orbital.world.Heights.note(level);
		// (the port's own seed, 0 to 999: it follows the target block, so a strike at the same block looks the same; the client test
		// reports it so for its target at (0, y, 0))
		float shaderSeed = Math.abs(bx * 31L + by + bz * 17L) % (Settings.SEED_MAX + 1);
		shaderSeed = Settings.seed(player.getUUID(), shaderSeed); // [features hook] LOCK SEED: the seed held, else this one unchanged
		Laser laser = Laser.now(opts.laser, opts.plasmaVersion);
		LaserSpec spec = LaserSpec.of(laser);
		if (spec == null) {
			return false;
		}
		double[] me = {player.getX(), player.getY(), player.getZ()};
		// (where it really strikes: the Supervolcano's vent, moved in front of the player)
		double[] aimed = spec.aim(new double[] {point.x, point.y, point.z}, me);
		if (aimed != null) {
			point = new Vec3(aimed[0], aimed[1], aimed[2]);
			bx = (int) Math.floor(point.x);
			bz = (int) Math.floor(point.z);
		}
		List<Plan.Ev> events = spec.plan(new LaserSpec.Shot(laser, bx, by, bz, point.x, point.y, point.z, terrain, dim, shaderSeed, me,
				spec.variant(opts), true, () -> new double[] {player.getX(), player.getY(), player.getZ()}, opts.skySound,
				level.getOverworldClockTime()));
		// (a target far from the firer, on land a distance mod draws past what the server holds: the near lasers keep the land they
		// work on loaded themselves, ownLand; the bigger ones' plans already force-load theirs)
		double dist = Math.hypot(me[0] - point.x, me[2] - point.z);
		List<Plan.Ev> all = new ArrayList<>(events.size() + 16); // (a plan's list may be fixed: the strike's own copy, added to below)
		all.addAll(events);
		events = all;
		events.addAll(ownLand(laser, point.x, point.z, dist, terrain));
		server = level.getServer();
		Strike s = new Strike(player, point, laser, bx, by, bz, shaderSeed, opts, events, spec.length(opts)); // [features hook] the World Eater's take's length
		s.terrain = terrain;
		// [land first] the land the shot held while it waited (FireHold) is this strike's now, counted with its own before the shot lets go
		s.land.adopt(StrikeLand.Early.handOver);
		// [server at scale] what it will hold (its plan's force-loads), counted against strikes.max_weight until it lets land go
		s.land.reserve = Math.max(planWeight(events), weightOf(laser.key(), terrain));
		if (spec.landedClock()) {
			// (the Crystal Bloom's: with terrain off no piece waits for its blocks)
			s.view.startLanded(terrain);
		}
		if (opts.skip > 0f) {
			// look at one moment without sitting through the rest: start that far in, dropping what came before (the stages, the
			// table and the surveys stay, as in the Rust mod; what a stage makes that is due before is left out as it plays)
			s.tick = (int) (opts.skip * 20f);
			s.startOffset = opts.skip;
			s.skipped = opts.skip;
			s.queue.removeIf(n -> n.ev.t() < opts.skip && n.ev.job() == null
					&& !(n.ev.act() instanceof Plan.Table || n.ev.act() instanceof Plan.Words || n.ev.act() instanceof Plan.Survey));
			opts.skip = 0f; // (the next strike only, as `/orbital skip` says)
		}
		// the laser's own work beside its plan (a carry, the Fold's level and early clock, the Unloading's void: StrikeBeside)
		spec.start(s);
		s.startTick = s.tick;
		// the firer, and everyone else in range, are told (its pass, its table so far, its clock)
		s.view.announce(player);
		ACTIVE.add(s);
		// [api] other mods told (dev.orbital.api)
		dev.orbital.api.OrbitalLaserApi.fired(new dev.orbital.api.OrbitalLaserApi.Fired(player, level, laser.key(),
				new net.minecraft.core.BlockPos(bx, by, bz), terrain, s.id));
		return true;
	}

	/**
	 * The force-loads the near lasers (the Plasma, the Godly, the Black Hole, the Meteor Storm) add for a far target: the land the
	 * strike works on kept loaded while it works (the big lasers' plans do this for themselves). Let go as spare commands,
	 * FORCE_A_TICK chunks a tick, once the strike's block commands are in: all ~1,100 of a far Meteor Storm's at once made its last
	 * tick 80 ms.
	 */
	static List<Plan.Ev> ownLand(Laser laser, double px, double pz, double dist, boolean terrain) {
		int ownRadius = LaserSpec.require(laser).ownLand();
		List<Plan.Ev> out = new ArrayList<>();
		if (ownRadius > 0 && terrain && dist > 80) {
			int tile = 192;
			for (int x = (int) Math.floor(px - ownRadius); x < px + ownRadius; x += tile) {
				for (int z = (int) Math.floor(pz - ownRadius); z < pz + ownRadius; z += tile) {
					int x1 = (int) Math.min(x + tile - 1, Math.floor(px + ownRadius));
					int z1 = (int) Math.min(z + tile - 1, Math.floor(pz + ownRadius));
					out.add(new Plan.Ev(0.0f, "forceload add " + x + " " + z + " " + x1 + " " + z1, null));
					out.add(new Plan.Ev(laser.length() - 0.2f, null, null, new Plan.Spare("forceload remove " + x + " " + z + " " + x1 + " " + z1)));
				}
			}
		}
		return out;
	}

	// ---- [server at scale] a strike's weight: the chunks it holds its land with (strikes.max_weight) ----

	/**
	 * A strike of `laser`'s weight (chunks held) before it is planned: its LaserSpec.weight (the chunks its plan force-loads for a far
	 * target), 0 with terrain off: a strike with terrain off holds no land.
	 */
	public static int weightOf(String laser, boolean terrain) {
		LaserSpec spec = LaserSpec.of(laser);
		return terrain && spec != null ? spec.weight() : 0;
	}

	/** The chunks a plan's `forceload add` boxes cover, every chunk once. */
	static int planWeight(List<Plan.Ev> events) {
		it.unimi.dsi.fastutil.longs.LongOpenHashSet chunks = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
		for (Plan.Ev e : events) {
			String c = e.cmd();
			if (c == null || !c.startsWith("forceload add ")) {
				continue;
			}
			String[] t = c.split(" ");
			try {
				int x0 = Integer.parseInt(t[2]), z0 = Integer.parseInt(t[3]);
				int x1 = t.length >= 6 ? Integer.parseInt(t[4]) : x0, z1 = t.length >= 6 ? Integer.parseInt(t[5]) : z0;
				for (int cx = Math.min(x0, x1) >> 4; cx <= Math.max(x0, x1) >> 4; cx++) {
					for (int cz = Math.min(z0, z1) >> 4; cz <= Math.max(z0, z1) >> 4; cz++) {
						chunks.add(net.minecraft.world.level.ChunkPos.pack(cx, cz));
					}
				}
			} catch (RuntimeException ex) {
				// (one it cannot read is left out of the land, as `forceload` leaves it out)
			}
		}
		return chunks.size();
	}

	/** The weight of every strike on (chunks held or planned): strikes.max_weight's measure. */
	public static int weightInUse() {
		int n = 0;
		for (Strike s : ACTIVE) {
			n += s.land.charge();
		}
		return n;
	}

	/** [api] Other mods told the strike is over (dev.orbital.api): run its course, or `stopped`. */
	private void finished(boolean stopped) {
		dev.orbital.api.OrbitalLaserApi.finished(new dev.orbital.api.OrbitalLaserApi.Finished(player.getUUID(), level, laser.key(),
				new net.minecraft.core.BlockPos(bx, by, bz), id, stopped));
	}

	/** A tick of the mod's own longer than this is logged with where it went (`-Dorbital.slowtick.ms`, default 100). */
	private static final long SLOW_TICK_LOG_NS = Long.getLong("orbital.slowtick.ms", 100L) * 1_000_000L;

	/**
	 * [forceload] The server's tick of the strikes (Events.SERVER_TICK_END): a strike of another server (a world closed and another
	 * opened in this game without the stop being seen) is dropped, never played on; and the time the mod may take this tick is
	 * worked out from how long the server's own ticks are running (world/TickLoad).
	 */
	public static void tickAll(MinecraftServer s) {
		if (!ACTIVE.isEmpty() && ACTIVE.get(0).level.getServer() != s) {
			ACTIVE.removeIf(st -> st.level.getServer() != s);
			StrikeLand.forgetOtherServers(s);
		}
		dev.orbital.world.TickLoad.begin(s);
		long t0 = System.nanoTime();
		try {
			tickAll();
		} finally {
			dev.orbital.world.TickLoad.end(System.nanoTime() - t0);
		}
	}

	/** The strikes' own tick (tickAll(server) times it): each strike on plays what is due, in turn at the tick's budgets. */
	public static void tickAll() {
		dev.orbital.world.WorkerCap.tick();
		long t0 = System.nanoTime();
		tickStartNs = t0;
		STAGE_SOFT_NS = dev.orbital.world.TickLoad.scale(STAGE_SOFT_NS_FULL, 3_000_000L);
		// (what was asked of the world is answered first, so the answer is in a tick after the ask at the soonest)
		Columns.tick();
		StrikeLand.loadTick(ACTIVE); // [server at scale]
		StrikeLand.releaseTick(); // [stop pacing] (the land of strikes stopped, FORCE_A_TICK chunks a tick)
		long t1 = System.nanoTime();
		// (the deaths the strikes' kills left for this tick: world/StrikeKills)
		dev.orbital.world.StrikeKills.tick();
		long tk = System.nanoTime() - t1;
		if (tk > 1_000_000L) {
			long[] k = TICK_CMDS.computeIfAbsent("kill (deaths left)", x -> new long[2]);
			k[0] += tk;
			k[1]++;
		}
		if (!ACTIVE.isEmpty()) {
			Budget budget = new Budget();
			int n = ACTIVE.size(), first = Math.floorMod(turn, n);
			for (int k = 0; k < n; k++) {
				Strike s = ACTIVE.get((first + k) % n);
				s.view.updateViewers();
				s.step(budget);
				s.tick++;
				s.land.releaseLand(); // [server at scale]
				// (the picture's clock: where the strike is after this tick)
				Net.StrikeClock c = new Net.StrikeClock(s.id, s.tick);
				s.view.forViewers(p -> dev.orbital.platform.Services.PLATFORM.send(p, c));
			}
			turn++;
			// (a strike stays while its edits are waiting or its spare commands, the forceload removes, have not run; when it
			// goes, its picture goes with it)
			ACTIVE.removeIf(s -> {
				boolean done = s.tick > s.endTick && s.queue.isEmpty() && s.carving.isEmpty() && s.spare.isEmpty() && !s.land.landBusy() && !BlockEdits.pending(s)
						&& !s.farLandHolds();
				if (done) {
					s.endHand();
					// [forceload] (what its plan's removes let go is gone already; anything they did not cover goes with it)
					s.land.releaseAll();
					ENDED.add(s); // [api]
				}
				if (done && s.view.tableWords() > 0) {
					// (what its table holds on each viewer's card: StrikeShader's R32_UINT texture, 4096 words a row and a row for its length)
					dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: the {}'s table ended at {} words ({} MiB of texture on each viewer's card)", s.laser.key(), s.view.tableWords(),
							String.format(java.util.Locale.ROOT, "%.2f", ((s.view.tableWords() + 4095) / 4096 + 1) * 4096 * 4 / 1048576.0));
				}
				if (done && s.land.peakHeld > 0) {
					// [server at scale] (its weight as it played: LaserSpec.weight's figure for a laser whose land is made as it goes)
					dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: the {} held at most {} chunks (weighed {})", s.laser.key(), s.land.peakHeld, s.land.reserve);
				}
				if (done && s.droppedUnloaded > 0) {
					dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: {} of the {}'s block commands left out: their chunks never loaded", s.droppedUnloaded, s.laser.key());
				}
				if (done) {
					Net.StrikeClock c = new Net.StrikeClock(s.id, Net.StrikeClock.ENDED);
					s.view.forViewers(p -> dev.orbital.platform.Services.PLATFORM.send(p, c));
				}
				return done;
			});
			// [api] (told after the list is settled: a listener may fire again)
			if (!ENDED.isEmpty()) {
				List<Strike> ended = new ArrayList<>(ENDED);
				ENDED.clear();
				for (Strike e : ended) {
					e.finished(false);
				}
			}
		}
		// (the strike commands' light checks, held while they ran, go to the light thread now, a task a chunk)
		dev.orbital.world.edit.CmdLight.flush();
		long t2 = System.nanoTime();
		// (after the strikes have queued theirs; goes on after the last strike for the edits that must be made)
		if (server != null) {
			// (the Orrery's wreck, which runs on after its strike: its repaints, sounds and gears, whose blocks go in with this tick's edits)
			dev.orbital.orrery.OrWrecks.SERVER.tick(server);
			// [debris] the throws flown and landed (their blocks go in with this tick's edits)
			dev.orbital.debris.Debris.tick(server);
			BlockEdits.tick(server);
		}
		long t3 = System.nanoTime();
		// (a slow tick of the mod's own says where it went: the column reads, the plans' stages and commands, or the edits)
		if (t3 - t0 > SLOW_TICK_LOG_NS) {
			StringBuilder most = new StringBuilder();
			TICK_CMDS.entrySet().stream().sorted((a, b) -> Long.compare(b.getValue()[0], a.getValue()[0])).limit(4)
					.forEach(e -> most.append(", ").append(e.getValue()[1]).append(" ").append(e.getKey()).append(" ")
							.append(e.getValue()[0] / 1_000_000).append(" ms"));
			dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: slow tick {} ms (reads {} ms, strikes {} ms, edits {} ms; {} stages {} ms{})", (t3 - t0) / 1_000_000,
					(t1 - t0) / 1_000_000, (t2 - t1) / 1_000_000, (t3 - t2) / 1_000_000, TICK_STAGES[1], TICK_STAGES[0] / 1_000_000, most);
		}
		StrikeLand.endTick();
		TICK_CMDS.clear();
		TICK_STAGES[0] = 0;
		TICK_STAGES[1] = 0;
	}

	/** One tick of this strike: everything due by its clock's next step played (lib.rs's playback), within the tick's budgets. */
	private void step(Budget budget) {
		float now = (tick + 1) / 20f; // (lib.rs counts the tick first: the first plays what is due by 0.05 s)
		Plan.clock = now;
		stepNow = now;
		var src = player.createCommandSourceStack().withPermission(LevelBasedPermissionSet.OWNER).withSuppressedOutput();
		var commands = level.getServer().getCommands();
		stepSrc = src;
		stepCommands = commands;
		// (the laser's own work before the events: the World Eater's QUALITY tier, StrikeBeside)
		if (beside != null) {
			beside.before(this);
		}
		view.beginTick();
		while (!queue.isEmpty() && queue.peek().ev.t() <= now) {
			Plan.Ev e = queue.peek().ev;
			// (as lib.rs: everything due is played on time but the stages, which wait for the next tick once this one's work runs
			// long (the Rust's fuel meter reading SOFT), and the commands that change blocks, which queue for the block budget)
			if (e.job() != null) {
				if (System.nanoTime() - tickStartNs > STAGE_SOFT_NS) {
					break;
				}
				queue.poll();
				long j0 = System.nanoTime();
				List<Plan.Ev> made = e.job().get();
				long jms = (System.nanoTime() - j0) / 1_000_000;
				TICK_STAGES[0] += System.nanoTime() - j0;
				TICK_STAGES[1]++;
				if (jms > 100) {
					// (a stage over a tick's worth on its own: which one, so it can be split as the Rust's are)
					dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: a {} stage took {} ms at {} s ({}, {} events made)", laser.key(), jms,
							String.format("%.2f", e.t()), e.job().getClass().getName(), made == null ? 0 : made.size());
				}
				add(made);
				continue;
			}
			queue.poll();
			if (e.t() < skipped && (e.cmd() != null || e.act() instanceof Plan.Edit || e.act() instanceof Plan.Spare || e.act() instanceof Plan.SoundFrom)) {
				continue;
			}
			if (e.act() != null) {
				play(e.act());
				continue;
			}
			// (MESSAGES off, /orbital messages: a plan's words over the hotbar left out)
			if (e.cmd() == null || (!Settings.of(player.getUUID()).messages && e.cmd().startsWith("title "))) {
				continue;
			}
			// (an effect on the players' own screens, not a command: @shake, @flash)
			if (e.cmd().startsWith("@")) {
				view.clientEffect(e.cmd());
				continue;
			}
			if (view.followingSound(e.cmd(), true)) {
				continue;
			}
			if (land.forceload(e.cmd())) {
				continue;
			}
			Long cost = StrikeCommands.blockCost(e.cmd());
			if (cost == null) {
				run(commands, src, e.cmd());
				if (e.cmd().startsWith("playsound ") && e.cmd().contains(" @s ")) {
					// [multiplayer] a sound the plan plays for the firer (the Meteor Storm's whooshes, the Mothership's sweeps: `playsound` at
					// a point with a least volume) is the strike's: every other player shown it hears it too, from where they stand
					for (ServerPlayer v : view.others()) {
						run(commands, v.createCommandSourceStack().withPermission(LevelBasedPermissionSet.OWNER).withSuppressedOutput(), e.cmd());
					}
				}
			} else {
				carving.add(new Carve(cost, e.cmd(), tick));
			}
		}
		// this tick's share of the land's tickets (after the events: a forceload due now has its first share in this tick)
		land.addPending();
		// the block-changing commands, oldest first, as many as the tick's block and command budgets take (lib.rs's `carve`)
		// (those whose chunks are not ready yet wait for them, up to HOLD_TICKS, then are left out as on Horizon, where only what is
		// loaded changes)
		int n = carving.size();
		// (and no longer than the stage's soft time: thousands may be waiting, and checking them all every tick is a stall of its own)
		while (!carving.isEmpty() && budget.cmds > 0 && budget.blocks > 0 && n-- > 0 && System.nanoTime() - tickStartNs < STAGE_SOFT_NS) {
			Carve c = carving.poll();
			if (c.box == null) {
				c.box = StrikeCommands.readyBox(c.cmd());
			}
			// (and run's own look below finds the same string: its box is not worked out again)
			if (!land.ready(c.cmd(), c.box)) {
				if (tick - c.since() < HOLD_TICKS) {
					carving.add(c);
				} else {
					droppedUnloaded++;
				}
				continue;
			}
			budget.blocks -= (int) Math.min(c.cost(), Integer.MAX_VALUE);
			// (a falling block over the World Eater's cap is left out, never delayed, its cost spent: lib.rs's `carve`)
			if (beside != null && beside.drops(c.cmd(), tick)) {
				continue;
			}
			budget.cmds--;
			run(commands, src, c.cmd());
		}
		// the laser's own work beside its plan: the Fold's level and tether, the Tsunami's surge and the Hurricane's wind carrying the
		// firer (StrikeBeside)
		if (beside != null) {
			beside.after(this);
		}
		// the plan's hand on the firer (the World Eater's, the Unloading's): where they are, its knockback and its carry (once a tick, the strike's clock this tick's)
		if (hand != null) {
			handSneak = player.isShiftKeyDown() ? handSneak + 1 : 0;
			if (!player.isRemoved()) {
				// (where the carry's moves already sent will leave them, while one holds them: CarryLink)
				hand.tick(tick * 0.05f, CarryLink.feet(player), handEnv);
			}
		}
		// the jolts due this tick as one (lib.rs)
		view.sendJolts();
		// the commands that wait for spare budget: after everything else that is due, and once this strike's block edits are in
		// (the forceload removes: the chunks must not go from under an edit)
		// (a forceload's chunks count against the tick too: the Supervolcano's 283 releases, some 2,000 chunks, all in its last
		// tick made it a second long; FORCE_A_TICK chunks a tick and the rest the ticks after)
		long s0 = System.nanoTime();
		int released = 0;
		// (and, as the carving above, no longer than the stage's soft time, though at least one a tick: 20,000 blocks of vanilla
		// `fill` with their neighbour updates take 40-100 ms here, where Horizon's block budget was made for its own; the Downfall's
		// ~2,000 crushing fills at its end made 7 s of such ticks. The same commands in the same order, over more ticks)
		int ran = 0;
		while (!spare.isEmpty() && carving.isEmpty() && budget.cmds > 0 && budget.blocks > 0 && !BlockEdits.pending(this)
				&& (queue.isEmpty() || queue.peek().ev.t() > now) && released < StrikeLand.FORCE_A_TICK
				&& (ran == 0 || !SPARE_SOFT || System.nanoTime() - tickStartNs < STAGE_SOFT_NS)) {
			ran++;
			String c = spare.peek();
			int fc = StrikeCommands.forceloadChunks(c);
			if (fc > 0 && released > 0 && released + fc > StrikeLand.FORCE_A_TICK) {
				break;
			}
			// [farland] (its plan's last removes let go of its land: the far land as it leaves it read first)
			if (fc > 0 && (queue.isEmpty() || now >= length - 1f) && farLandHolds()) {
				break;
			}
			spare.poll();
			if (land.forceload(c)) {
				released += fc;
				budget.cmds--;
				continue;
			}
			Long cost = StrikeCommands.blockCost(c);
			budget.blocks -= cost == null ? 1 : (int) Math.min(cost, Integer.MAX_VALUE);
			budget.cmds--;
			run(commands, src, c);
		}
		long sms = (System.nanoTime() - s0) / 1_000_000;
		if (sms > 50) {
			dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: the {}'s spare commands took {} ms this tick ({} chunks released)", laser.key(), sms, released);
		}
	}

	/** `-Dorbital.spare.soft=off`: the spare commands as before, up to the block and command budgets whatever the time (to measure). */
	private static final boolean SPARE_SOFT = !"off".equals(System.getProperty("orbital.spare.soft"));
	/** This tick's commands by word (time, count) and stages (time, count), for the slow-tick line. */
	private static final java.util.Map<String, long[]> TICK_CMDS = new java.util.HashMap<>();
	private static final long[] TICK_STAGES = new long[2];

	private void run(net.minecraft.commands.Commands commands, net.minecraft.commands.CommandSourceStack src, String c) {
		// [forceload] (a forceload from a hand or a carry as well: never the game's own command, whose forced chunks are saved)
		if (land.forceload(c)) {
			return;
		}
		// (a command on the ground of a column whose chunk is not loaded is left out: vanilla would load, or generate, the chunk
		// there and then to read its height, hundreds of milliseconds each, which stalled a far Meteor Storm for 30 s; on Horizon
		// only what is loaded changes)
		if (!land.readyToRun(c)) {
			return;
		}
		// [debris] `/orbital debris instanced` (the firer's): a thrown falling block kept as a throw (debris/Debris), flown and drawn
		// without an entity; its chunks need no simulating (it is flown wherever its chunk is loaded)
		boolean instanced = opts.debrisInstanced && dev.orbital.debris.Debris.isThrow(c);
		if (instanced) {
			long d0 = System.nanoTime();
			if (dev.orbital.debris.Debris.take(src, c)) {
				long[] k = TICK_CMDS.computeIfAbsent("throw", x -> new long[2]);
				k[0] += System.nanoTime() - d0;
				k[1]++;
				return;
			}
		}
		// (a thrown block's flight, or a fire, simulated out where the land is only loaded)
		land.simulateFor(c);
		long t0 = System.nanoTime();
		try {
			// [debris] a kill that would have taken falling blocks takes the throws it reaches too
			if (dev.orbital.debris.Debris.isKill(c)) {
				dev.orbital.debris.Debris.kill(src, c);
			}
			// [pack] the kills spare the entity types tagged orbitallaser:spared, and with kill_mobs=false take only the strike's debris
			// (its light checks held, to go to the light thread a task a chunk after the strikes' turn: world/edit/CmdLight)
			dev.orbital.world.edit.CmdLight.begin(level);
			try {
				String cmd = StrikeCommands.tagThrow(ServerRules.strikeCommand(c), throwTag);
				// (a kill's victims found as the command finds them and killed under a time budget a tick: world/StrikeKills)
				if (!dev.orbital.world.StrikeKills.run(src, cmd)) {
					commands.performPrefixedCommand(src, cmd);
				}
			} finally {
				dev.orbital.world.edit.CmdLight.end();
			}
			long took = System.nanoTime() - t0;
			// (counted by the command's word, run's last word after `execute ... run`: a slow tick says what it was made of)
			int r = c.lastIndexOf(" run ");
			String w = (r < 0 ? c : c.substring(r + 5)).split(" ", 2)[0];
			long[] k = TICK_CMDS.computeIfAbsent(w, x -> new long[2]);
			k[0] += took;
			k[1]++;
			long ms = took / 1_000_000;
			if (ms > 100) {
				dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: a strike command took {} ms: {}", ms, c.length() > 200 ? c.substring(0, 200) + "..." : c);
			}
		} catch (RuntimeException ex) {
			failedCommands++;
			OrbitalMod.LOGGER.warn("strike command failed: {}", c, ex);
		}
	}

	/** A block-changing command waiting for the block budget, and what it costs; the chunks it needs, once looked at (`readyBox`). */
	private static final class Carve {
		final long cost;
		final String cmd;
		final int since;
		int[] box;

		Carve(long cost, String cmd, int since) {
			this.cost = cost;
			this.cmd = cmd;
			this.since = since;
		}

		long cost() {
			return cost;
		}

		String cmd() {
			return cmd;
		}

		int since() {
			return since;
		}
	}

	/** How long a block-changing command waits for its chunks to load (ticks), and how many were left out for want of them. */
	private static final int HOLD_TICKS = 600;
	private int droppedUnloaded;

	/** This strike's block-changing commands waiting their turn (lib.rs's `carving`). */
	private final java.util.ArrayDeque<Carve> carving = new java.util.ArrayDeque<>();

	/** When the server's tick of the strikes began, and how much of it the plans' stages may take before they wait. */
	private static long tickStartNs;

	/** When the server's tick of the strikes began (System.nanoTime): `BlockEdits` stops an edit that yields to it there (`Blocks.yields`). */
	public static long tickStartNanos() {
		return tickStartNs;
	}
	private static final long STAGE_SOFT_NS_FULL = 20_000_000L;
	/**
	 * [forceload] How long the plans' stages, the block commands and the spare commands may run into the mod's tick: 20 ms, less while
	 * the server's own ticks run long (world/TickLoad), so a server already behind is not put further behind by the strike.
	 */
	private static long STAGE_SOFT_NS = STAGE_SOFT_NS_FULL;

	/** One of the plan's actions (Plan.Act). */
	private void play(Plan.Act act) {
		switch (act) {
			case Plan.Edit e -> {
				BlockEdits.submit(level, e.blocks(), this);
				// (a landed piece's blocks go in on this tick, whatever waits: its pass may let it go, lib.rs's params[14])
				if (spec.landedClock()) {
					view.landedAt(e.blocks().landing);
				}
			}
			case Plan.Read r -> Columns.ask(level, r.tag(), r.xz(), r.below(), r.above());
			case Plan.Survey v -> Columns.survey(level, v.tag(), v.xz());
			case Plan.Words w -> view.putWords(w.index(), w.words());
			case Plan.Table t -> view.putWords(0, t.words());
			case Plan.Spare sp -> spare.add(sp.cmd());
			case Plan.Shove sh -> view.shove(sh);
			case Plan.Hand h -> hand = h.hook();
			case Plan.SoundFrom f -> view.soundFrom(f);
		}
	}

}
