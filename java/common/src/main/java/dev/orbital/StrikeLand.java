package dev.orbital;

import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;

/**
 * A strike's land on the server: the chunks it holds loaded, and how. The plan's `forceload add|remove` boxes become chunk tickets of
 * the mod's own, never saved with the world (FORCED_TICKET where vanilla's forced chunk would be; for a laser with a LaserSpec
 * simRadius, LAND_TICKET, loaded but not simulated, with SIM_TICKET over a circle round the target and PATH_TICKET along each thrown
 * block's flight). Tickets are counted per strike (two strikes over the same land share one), go in over a few ticks nearest the
 * target first and only as fast as the world loads them (`addPending`, `loadTick`), and are let go as soon as the strike is done with
 * its land (`releaseLand`, before its clock's end) or at its end or the server stopping (`releaseAll`); a stopped strike's go
 * FORCE_A_TICK chunks a tick after it, as `releaseLand`'s do (`releaseAll(true)`, `releaseTick`, PacedRelease). A command
 * runs only once the chunks it needs are loaded (`readyToRun`, `ready`; StrikeCommands.readyBox says which).
 *
 * <p>The Rust's force-loading is the fork's `world.forceload` (lib.rs's `Act::Spare` releases); everything else here is the port's own
 * (Minecraft's chunk system is not Horizon's). One a strike (`Strike.land`). Covered by the server game tests (ForceloadTests,
 * MultiStrikeTests, the laser suite's "force-loads released" and leftovers checks) and StrikeWeightTest.
 */
final class StrikeLand {
	private final Strike strike;

	StrikeLand(Strike strike, LaserSpec spec) {
		this.strike = strike;
		this.simR = LAND_SIM || spec.simAlways() ? spec.simRadius() : -1;
		this.landRadius = spec.landRadius();
		// [leftovers] what it changes kept from its start, for its last sweep (none: its laser leaves pieces in the air by design)
		dev.orbital.world.Leftovers.track(strike.level, strike, strike.laser.key());
	}

	// ---- the strikes' chunk tickets: never saved, each held by the strikes that asked for it ----

	/**
	 * The ticket a strike holds its land with where vanilla's `forceload` would have made a forced chunk (the lasers not in
	 * SIM_RADIUS: the Downfall, the Mothership, the Supercell, the Earthquake, the Six Stars, the Colossi, the Orrery, and the near three's far
	 * targets): what FORCED does (loaded, simulated, its dimension kept going, at the forced ticket's level) but not saved. Until
	 * 2026-12-04 these were vanilla's forced chunks, which the world saves: a game closed mid-strike came back with every one of them
	 * force-loaded for good (a tester's Downfall: "Loading 1717 persistent chunks...", the frame rate bad ever after).
	 */
	static net.minecraft.server.level.TicketType FORCED_TICKET;
	/** What a strike holds: its forced-like chunks, its load-only land at radius 2 or 0, its simulated land. */
	private static final byte HOLD_FORCED = 0, HOLD_LAND2 = 1, HOLD_LAND0 = 2, HOLD_SIM = 3;
	/**
	 * How many strikes hold each chunk's ticket, by kind: the game keeps one ticket of a type and level a chunk, so two strikes over
	 * the same land share it, and it goes only when the last lets go (a strike that ended let go of the land of one still on).
	 */
	private static final Map<ServerLevel, it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap[]> HOLDS = new java.util.IdentityHashMap<>();

	private it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap holds(byte kind) {
		return holdsOf(strike.level, kind);
	}

	private static it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap holdsOf(ServerLevel level, byte kind) {
		return HOLDS.computeIfAbsent(level, l -> new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap[] {
			new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap(), new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap(),
			new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap(), new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap()})[kind];
	}
	/** The chunks this strike holds a forced-like ticket on (FORCED_TICKET) and a load-only one on (LAND_TICKET at landRadius). */
	private final it.unimi.dsi.fastutil.longs.LongOpenHashSet heldForced = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
	private final it.unimi.dsi.fastutil.longs.LongOpenHashSet heldLand = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();

	private static net.minecraft.server.level.TicketType holdType(byte kind) {
		return switch (kind) {
			case HOLD_FORCED -> FORCED_TICKET;
			case HOLD_SIM -> SIM_TICKET;
			default -> LAND_TICKET;
		};
	}

	private static int holdRadius(byte kind) {
		return kind == HOLD_LAND0 ? 0 : SIM_TICKET_RADIUS;
	}

	/** This strike takes hold of chunk `k` (kind HOLD_*): the ticket made if no strike held it. */
	private void hold(byte kind, long k, it.unimi.dsi.fastutil.longs.LongOpenHashSet mine) {
		if (!mine.add(k)) {
			return;
		}
		// [leftovers] (the box of every chunk it ever held: where its throws can have come down, `landStuckThrows`)
		int hx = net.minecraft.world.level.ChunkPos.getX(k), hz = net.minecraft.world.level.ChunkPos.getZ(k);
		everX0 = Math.min(everX0, hx);
		everX1 = Math.max(everX1, hx);
		everZ0 = Math.min(everZ0, hz);
		everZ1 = Math.max(everZ1, hz);
		peakHeld = Math.max(peakHeld, heldForced.size() + heldLand.size()); // [server at scale]
		if (holds(kind).addTo(k, 1) == 0) {
			strike.level.getChunkSource().addTicketWithRadius(holdType(kind), net.minecraft.world.level.ChunkPos.unpack(k), holdRadius(kind));
		}
	}

	/** This strike lets go of chunk `k`, if it held it: the ticket goes once no strike holds it. */
	private void letGo(byte kind, long k, it.unimi.dsi.fastutil.longs.LongOpenHashSet mine) {
		if (!mine.remove(k)) {
			return;
		}
		letGoHeld(strike.level, kind, k);
	}

	/** One hold of kind `kind` on chunk `k` given back: the ticket goes once no strike (and no stopped strike's paced release) holds it. */
	private static void letGoHeld(ServerLevel level, byte kind, long k) {
		var h = holdsOf(level, kind);
		int was = h.addTo(k, -1);
		if (was <= 1) {
			h.remove(k);
			level.getChunkSource().removeTicketWithRadius(holdType(kind), net.minecraft.world.level.ChunkPos.unpack(k), holdRadius(kind));
		}
	}

	// ---- [stop pacing] a stopped strike's land let go FORCE_A_TICK chunks a tick, as one that ends by itself ----

	/** `-Dorbital.stop.paced=off`: a stopped strike lets go of all its land in one tick, as before 2026-12-12 (to compare). */
	private static final boolean STOP_PACED = !"off".equals(System.getProperty("orbital.stop.paced"));
	/** The stopped strikes' holds still to give back, by world (PacedRelease); `releaseTick` gives back FORCE_A_TICK chunks a tick of each. */
	private static final Map<ServerLevel, PacedRelease> RELEASING = new java.util.IdentityHashMap<>();

	/** Each world's stopped strikes' land, FORCE_A_TICK chunks of it this tick (Strike.tickAll). */
	static void releaseTick() {
		if (RELEASING.isEmpty()) {
			return;
		}
		var it = RELEASING.entrySet().iterator();
		while (it.hasNext()) {
			var e = it.next();
			ServerLevel level = e.getKey();
			e.getValue().drain(FORCE_A_TICK, (kind, k) -> letGoHeld(level, kind, k));
			if (e.getValue().isEmpty()) {
				it.remove();
			}
		}
	}

	/** How many chunks stopped strikes have still to let go (TEST HOOK, src/gametest: held, but by no strike on). */
	static int releasingChunks() {
		int n = 0;
		for (PacedRelease r : RELEASING.values()) {
			n += r.size();
		}
		return n;
	}

	/**
	 * The holds counted (every kind, a chunk two strikes hold counted twice) less those stopped strikes have still to give back: what
	 * strikes on and shots waiting hold (TEST HOOK, src/gametest: 0 once every strike is stopped, whatever is still being let go).
	 */
	static int holdsNotReleasing() {
		int n = 0;
		for (var hs : HOLDS.values()) {
			for (var h : hs) {
				for (int v : h.values()) {
					n += v;
				}
			}
		}
		for (PacedRelease r : RELEASING.values()) {
			n -= r.holds();
		}
		return n;
	}

	/** Every stopped strike's land let go now (the server stopping). */
	private static void releaseAllNow() {
		for (var e : RELEASING.entrySet()) {
			ServerLevel level = e.getKey();
			try {
				e.getValue().drainAll((kind, k) -> letGoHeld(level, kind, k));
			} catch (RuntimeException ex) {
				OrbitalMod.LOGGER.warn("orbital: letting go of a stopped strike's land as the server stopped", ex);
			}
		}
		RELEASING.clear();
	}

	/**
	 * This strike's holds handed to its world's paced release (`releaseTick`), row by row across the land as `releaseLand` sweeps: the
	 * counts stay as they are until each chunk's turn, and its own sets are emptied. Returns how many chunks were handed over.
	 */
	private int handToPacedRelease() {
		it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap kinds = new it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap();
		byte land = landKind();
		for (long k : heldForced) {
			kinds.put(k, (byte) (kinds.get(k) | (1 << HOLD_FORCED)));
		}
		for (long k : heldLand) {
			kinds.put(k, (byte) (kinds.get(k) | (1 << land)));
		}
		for (long k : simChunks) {
			kinds.put(k, (byte) (kinds.get(k) | (1 << HOLD_SIM)));
		}
		heldForced.clear();
		heldLand.clear();
		simChunks.clear();
		if (kinds.isEmpty()) {
			return 0;
		}
		long[] keys = kinds.keySet().toLongArray();
		keys = java.util.Arrays.stream(keys).boxed()
				.sorted(java.util.Comparator.comparingInt((Long k) -> net.minecraft.world.level.ChunkPos.getX(k)).thenComparingInt(k -> net.minecraft.world.level.ChunkPos.getZ(k)))
				.mapToLong(Long::longValue).toArray();
		byte[] masks = new byte[keys.length];
		for (int i = 0; i < keys.length; i++) {
			masks[i] = kinds.get(keys[i]);
		}
		RELEASING.computeIfAbsent(strike.level, l -> new PacedRelease()).add(keys, masks);
		return keys.length;
	}

	private byte landKind() {
		return landRadius == 0 ? HOLD_LAND0 : HOLD_LAND2;
	}

	/**
	 * Every chunk ticket this strike holds let go now, and those still waiting to be made dropped: its end, `/orbital stop`, the
	 * server stopping. (The PATH_TICKETs time out by themselves, but go now too: nothing of a stopped strike keeps land simulated.)
	 */
	void releaseAll() {
		releaseAll(false);
	}

	/**
	 * `releaseAll`; {@code paced} (a stop: `/orbital stop`, the wheel's STOP STRIKE, a player's own stop): the tickets it holds are
	 * not let go at once but FORCE_A_TICK chunks a tick from the next tick on (`releaseTick`, PacedRelease), as a strike that ends by
	 * itself lets its land go; everything else (what waits to be made, the leftovers, the path tickets) goes now as before.
	 */
	void releaseAll(boolean paced) {
		if (loadTicks > 0) {
			dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: the {}'s land loading looked at over {} ticks: {} ms in all, the longest {} us, {} chunks still loading a tick on average; {} commands looked up against its land let go early",
					strike.laser.key(), loadTicks, String.format(java.util.Locale.ROOT, "%.2f", loadNanos / 1e6), loadMaxNanos / 1000, loadWalked / loadTicks, releasedLookups);
			loadTicks = 0;
		}
		dev.orbital.world.Leftovers.forget(strike); // [leftovers]
		deferred.clear();
		toRelease = null; // [server at scale]
		pending.clear();
		pendingOrder.clear();
		pendingNext = 0;
		if (paced && STOP_PACED) {
			int n = handToPacedRelease();
			if (n > 0) {
				dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: the {} stopped at {} s: its {} chunks let go from now ({} a tick)",
						strike.laser.key(), String.format(java.util.Locale.ROOT, "%.1f", strike.tick / 20f), n, FORCE_A_TICK);
			}
		}
		for (long k : heldForced.toLongArray()) {
			letGo(HOLD_FORCED, k, heldForced);
		}
		for (long k : heldLand.toLongArray()) {
			letGo(landKind(), k, heldLand);
		}
		for (long k : simChunks.toLongArray()) {
			letGo(HOLD_SIM, k, simChunks);
		}
		if (PATH_TICKET != null) {
			for (long k : pathTick.keySet().toLongArray()) {
				strike.level.getChunkSource().removeTicketWithRadius(PATH_TICKET, net.minecraft.world.level.ChunkPos.unpack(k), SIM_TICKET_RADIUS);
			}
		}
		pathTick.clear();
		landChunks.clear();
	}

	// ---- [server at scale] the land let go once the strike is done with it ----

	/**
	 * `-Dorbital.release.early=off`: a strike's land is held until its plan's own `forceload remove`s (at its clock's end, once its
	 * edits are in) or its end, as before (to compare).
	 */
	private static final boolean RELEASE_EARLY = !"off".equals(System.getProperty("orbital.release.early"));
	/** How often (ticks) a strike looks whether its land can go. */
	private static final int LAND_CHECK_TICKS = 20;
	private boolean landReleased;
	private int nextLandCheck;
	/** TEST HOOK (src/gametest): commands left out for want of their chunks after a strike let its land go early (none expected). */
	private static volatile int lostAfterRelease;

	static int lostAfterRelease() {
		return lostAfterRelease;
	}

	/** The chunks `releaseLand` let go (for `touchesReleased`). */
	private it.unimi.dsi.fastutil.longs.LongOpenHashSet releasedEarly;

	/** Whether a command's box (`readyBox`) reaches a chunk this strike let go early. */
	private boolean touchesReleased(int[] b) {
		if (releasedEarly == null) {
			return false;
		}
		// (each chunk of its box looked up as it comes: no set made a call)
		return switch (b[0]) {
			case 1 -> {
				for (int cx = b[1]; cx <= b[2]; cx++) {
					for (int cz = b[3]; cz <= b[4]; cz++) {
						if (releasedEarly.contains(net.minecraft.world.level.ChunkPos.pack(cx, cz))) {
							yield true;
						}
					}
				}
				yield false;
			}
			case 2 -> releasedEarly.contains(net.minecraft.world.level.ChunkPos.pack(b[1], b[2]));
			case 3 -> releasedEarly.contains(net.minecraft.world.level.ChunkPos.pack(b[1], b[2])) || releasedEarly.contains(net.minecraft.world.level.ChunkPos.pack(b[3], b[4]));
			default -> false;
		};
	}

	/** The most chunks it held at once (for the log: the weights of the lasers whose land is made as they go). */
	int peakHeld;

	/**
	 * A strike's land let go as soon as nothing of the strike can touch it again, rather than at its clock's end: every stage has run
	 * (a stage not yet run could make edits or reads anywhere), every edit of its own is in, no read, survey, edit or block command
	 * waits, no falling block is in the air over its land and no instanced throw anywhere. The chunks of what is still due and has a
	 * place (a command at a point or over a box, `ready`) stay held for it; anything still due that touches the world with no place
	 * (a `kill @e[...]`, a summon, a fire) keeps it all. The strikes with a per-tick hook (a carry, a hand, the Fold) keep theirs to
	 * the end. The world is the same: the strike's own work is done before its land goes, in the same order, and the plan's own
	 * removes then let go of nothing more than is left. `-Dorbital.release.early=off` keeps it as before.
	 */
	void releaseLand() {
		if (toRelease != null) {
			releaseSome();
			return;
		}
		if (!RELEASE_EARLY || landReleased || strike.tick < nextLandCheck) {
			return;
		}
		nextLandCheck = strike.tick + LAND_CHECK_TICKS;
		if ((heldForced.isEmpty() && heldLand.isEmpty()) || !pending.isEmpty()) {
			return;
		}
		// (the strike's own playback says whether anything of it can still touch the land, and which chunks what is due needs)
		it.unimi.dsi.fastutil.longs.LongOpenHashSet pinned = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
		if (!strike.doneWithLand(pinned) || landStuckThrows() || fallingOver()) {
			return;
		}
		// (and not while the light engine still has work: a chunk unloaded under a light task still queued for it threw in the light
		// thread (LayerLightSectionStorage: a section with no light storage), and with the light thread gone no edit ever finished;
		// seen once, the Convergence's land let go the tick its last edit went in, server game test 2026-12-05)
		if (LIGHT_WAIT && (strike.level.getLightEngine().hasLightWork() || dev.orbital.world.edit.Resend.inFlight() > 0)) {
			return;
		}
		// [leftovers] what it left hanging found and taken away first, while its land is still loaded (world/Leftovers)
		if (dev.orbital.world.Leftovers.settle(strike)) {
			return;
		}
		// [farland] (the far land as it leaves the land read first, while all of it is still loaded: FarLandServer.holdLand; asked again
		// next tick)
		if (strike.farLandHolds()) {
			nextLandCheck = strike.tick + 1;
			return;
		}
		deferred.clear();
		int before = heldForced.size() + heldLand.size();
		releasedEarly = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
		for (var set : java.util.List.of(heldForced, heldLand)) {
			var it = set.iterator();
			while (it.hasNext()) {
				long k = it.nextLong();
				if (!pinned.contains(k)) {
					releasedEarly.add(k);
				}
			}
		}
		// (row by row across the land, as the plans' own removes go: a chunk let go stays loaded at a lower status while its
		// neighbours within ~11 chunks are held, so in no order the whole land came out in one tick at the end, ~10,000 chunks:
		// a 1 s tick and three full collections on a 2 GB heap; swept so, they unload as the sweep passes)
		toRelease = java.util.Arrays.stream(releasedEarly.toLongArray()).boxed()
				.sorted(java.util.Comparator.comparingInt((Long k) -> net.minecraft.world.level.ChunkPos.getX(k)).thenComparingInt(k -> net.minecraft.world.level.ChunkPos.getZ(k)))
				.mapToLong(Long::longValue).toArray();
		releaseAt = 0;
		landReleased = true;
		lettingGo = true;
		dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: the {}'s land is done at {} s of its {} s: {} of its {} chunks let go from now ({} a tick), {} kept for what is still due",
				strike.laser.key(), String.format(java.util.Locale.ROOT, "%.1f", strike.tick / 20f), String.format(java.util.Locale.ROOT, "%.1f", strike.length),
				toRelease.length, before, FORCE_A_TICK, before - toRelease.length);
		releaseSome();
	}

	/** What `releaseLand` decided to let go, and how far through it it is. */
	private long[] toRelease;
	private int releaseAt;

	/**
	 * FORCE_A_TICK of the chunks `releaseLand` let go, each tick until all are (as the plans' own removes go: some 2,000 chunks' tickets
	 * in one tick made it a second long).
	 */
	private void releaseSome() {
		int n = 0;
		while (releaseAt < toRelease.length && n++ < FORCE_A_TICK) {
			long k = toRelease[releaseAt++];
			letGo(HOLD_FORCED, k, heldForced);
			letGo(HOLD_SIM, k, simChunks);
			letGo(landKind(), k, heldLand);
			landChunks.remove(k);
		}
		if (releaseAt >= toRelease.length) {
			toRelease = null;
		}
	}

	/**
	 * Whether a falling block is in the air over the land this strike holds (it must fall and land while its chunks tick): one of its
	 * own throws anywhere there, or any falling block where entities tick (it is falling now). [rcfix] Another's frozen in a chunk
	 * that does not tick (the world's own, or another strike's) never lands while the strike waits, and is not the strike's to put
	 * down (`landStuckThrows`): until 2026-12-08 one held the land to the strike's end.
	 */
	private boolean fallingOver() {
		net.minecraft.world.phys.AABB box = landBox();
		ServerLevel level = strike.level;
		return box != null && !level.getEntities(net.minecraft.world.entity.EntityTypes.FALLING_BLOCK, box,
				e -> own(e) || level.isPositionEntityTicking(e.blockPosition())).isEmpty();
	}

	/** [rcfix] A falling block this strike threw (it carries the strike's `throwTag`). */
	private boolean own(net.minecraft.world.entity.Entity e) {
		return e.entityTags().contains(strike.throwTag);
	}

	/**
	 * [leftovers] Every throw given an end: a falling block over the land this strike ever held in a chunk that does not tick entities
	 * hangs there, frozen, until a player comes near enough (the server game tests found them 50-120 blocks up, thrown past the land
	 * into its ring of chunks loaded but not ticking: the World Eater's 8, the Meteor Storm's, the Carpet Bomb's, the Downfall's). Each
	 * is put down where it would come to rest straight below it (the first block it could not fall through, as FallingBlock.isFree
	 * says), as one edit under the strike, and the entity goes. Asked before the land is let go early (`releaseLand`) and at the
	 * strike's end (`landBusy`). True if it put any down (their edit is then waiting).
	 *
	 * <p>[rcfix] Only this strike's own throws (`own`: they carry its `throwTag`), and none with terrain off (it throws none then).
	 * Until 2026-12-08 it put down every falling block frozen in that box, the world's own and other strikes' too: a Sky Breaks with
	 * terrain off set ~22 blocks into a player's world, falling blocks already frozen there (rc-check 2026-12-07, problem 5).
	 */
	private boolean landStuckThrows() {
		if (!THROWS_END || everX0 > everX1 || !strike.terrain) {
			return false;
		}
		// (over all the land it ever held, not what it holds now: by its end most of it is let go, and its throws came down there)
		net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(everX0 * 16.0 - 32, strike.level.getMinY(), everZ0 * 16.0 - 32, everX1 * 16.0 + 48,
				strike.level.getMaxY() + 1, everZ1 * 16.0 + 48);
		if (box == null) {
			return false;
		}
		ServerLevel level = strike.level;
		List<net.minecraft.world.entity.item.FallingBlockEntity> stuck = level.getEntities(net.minecraft.world.entity.EntityTypes.FALLING_BLOCK, box,
				e -> !e.isRemoved() && own(e) && !level.isPositionEntityTicking(e.blockPosition()));
		if (stuck.isEmpty()) {
			return false;
		}
		Blocks put = new Blocks();
		int placed = 0;
		StringBuilder where = new StringBuilder();
		for (net.minecraft.world.entity.item.FallingBlockEntity e : stuck) {
			net.minecraft.core.BlockPos.MutableBlockPos p = e.blockPosition().mutable();
			if (where.length() < 200) {
				where.append(where.length() == 0 ? "" : ", ").append(p.toShortString());
			}
			net.minecraft.world.level.block.state.BlockState state = e.getBlockState();
			e.discard();
			if (!loadedAround(p.getX() >> 4, p.getZ() >> 4) || state.isAir()) {
				// (at the loaded land's edge: no block, as debris/Debris lands none there, whose light reached a chunk with no light storage)
				continue;
			}
			p.setY(Math.min(p.getY(), level.getMaxY()));
			while (p.getY() > level.getMinY() && net.minecraft.world.level.block.FallingBlock.isFree(level.getBlockState(p.below()))) {
				p.move(net.minecraft.core.Direction.DOWN);
			}
			if (net.minecraft.world.level.block.FallingBlock.isFree(level.getBlockState(p))) {
				put.run(p.getX(), p.getZ(), p.getY(), p.getY(), net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(state));
				placed++;
			}
		}
		dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: the {}'s {} falling blocks hanging in chunks that do not tick put down where they would land ({} placed; at {})",
				strike.laser.key(), stuck.size(), placed, where);
		if (!put.isEmpty()) {
			dev.orbital.world.BlockEdits.submit(level, put, strike);
			return true;
		}
		return false;
	}

	/** The chunks' box of all the land this strike has held (`hold`). */
	private int everX0 = Integer.MAX_VALUE, everX1 = Integer.MIN_VALUE, everZ0 = Integer.MAX_VALUE, everZ1 = Integer.MIN_VALUE;

	/** `-Dorbital.throws.end=off`: falling blocks frozen in chunks that do not tick are left there, as before 2026-12-05. */
	private static final boolean THROWS_END = !"off".equals(System.getProperty("orbital.throws.end"));

	/** Whether chunk (cx, cz) and the eight round it are loaded now (what a block put down there needs for its light). */
	private boolean loadedAround(int cx, int cz) {
		for (int x = cx - 1; x <= cx + 1; x++) {
			for (int z = cz - 1; z <= cz + 1; z++) {
				if (strike.level.getChunkSource().getChunkNow(x, z) == null) {
					return false;
				}
			}
		}
		return true;
	}

	/** The box over the land this strike holds, 32 blocks wider each way (null: it holds none). */
	private net.minecraft.world.phys.AABB landBox() {
		int x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z0 = Integer.MAX_VALUE, z1 = Integer.MIN_VALUE;
		for (var set : java.util.List.of(heldForced, heldLand)) {
			var it = set.iterator();
			while (it.hasNext()) {
				long k = it.nextLong();
				int cx = net.minecraft.world.level.ChunkPos.getX(k), cz = net.minecraft.world.level.ChunkPos.getZ(k);
				x0 = Math.min(x0, cx);
				x1 = Math.max(x1, cx);
				z0 = Math.min(z0, cz);
				z1 = Math.max(z1, cz);
			}
		}
		if (x0 > x1) {
			return null;
		}
		return new net.minecraft.world.phys.AABB(x0 * 16.0 - 32, strike.level.getMinY(), z0 * 16.0 - 32, x1 * 16.0 + 48, strike.level.getMaxY() + 1, z1 * 16.0 + 48);
	}

	/** How many chunks the strikes hold now, every kind (TEST HOOK, src/gametest). */
	static int heldChunks() {
		int n = 0;
		for (var hs : HOLDS.values()) {
			for (var h : hs) {
				n += h.size();
			}
		}
		return n;
	}

	/**
	 * The ticket that keeps a strike's land loaded without simulating it: loaded to FULL (its blocks can be edited and lit, its
	 * entities are there for `kill`), but no random ticks, fluid or block ticks, or entity ticking, which on the Supervolcano's
	 * ~4,000 force-loaded chunks were some 40% of the server's tick (the client test's profile). Not saved: a game closed mid-strike
	 * leaves nothing loaded behind.
	 */
	static net.minecraft.server.level.TicketType LAND_TICKET;
	/**
	 * The ticket that simulates part of a strike's land as a forced chunk is (entity ticking: the forced ticket's level, radius 2),
	 * but not saved: the craters round its blasts (water it cuts into flows in, fires burn out) and the chunks each falling block it
	 * throws flies over and lands in (it has to fall, and land, while the strike is on).
	 */
	static net.minecraft.server.level.TicketType SIM_TICKET;
	/**
	 * SIM_TICKET for a while only: the chunks a thrown falling block flies through and lands in, simulated for PATH_TICKS from its
	 * throw (it is down in under 8 s: a hard throw of 3.7 up takes ~5 s; 30 s leaves room for one that lands on another, or on
	 * land still moving), then back to load-only on their own (the ticket times out; another throw over the same chunk starts its
	 * time again). Not saved.
	 */
	static net.minecraft.server.level.TicketType PATH_TICKET;
	private static final long PATH_TICKS = 600;

	/*
	 * SIM_RADIUS (LaserSpec.simRadius): the lasers whose force-loaded land is loaded but not simulated (LAND_TICKET), but for a circle
	 * that many blocks round the target and the chunks each falling block they throw flies through (SIM_TICKET; `simulatePath`).
	 * Vanilla simulating every chunk of a big strike's land (random ticks, fluids, block and entity ticks over 1,000-4,000 chunks) was
	 * the largest part of their server tick (the client test's profile). The circle is where their craters cut into water and where
	 * blocks still move once the land is in; out past it nothing moves while the strike is on, and what would (leaves to decay, a fire
	 * to burn out) moves later, once a player comes close enough to simulate it. Lasers with none (-1) keep vanilla-forced-like,
	 * simulated chunks. (The Supervolcano throws nothing and floods nothing: all of its land is load-only, as before. The Supercell is
	 * left out: its lightning sets fires all over its land through block edits, which would stay lit where nothing ticks, and its tick
	 * was already short, a mean of 2 ms. The Downfall too: half of its falling blocks are thrown outside its own forceload boxes, and
	 * on load-only land round them (the server game test's, ORBITAL_TEST_LAND=loadonly) 2,700 hung where 190 do on simulated 
	 * The Meteor Storm (135 round the target), the World Eater and the Carpet Bomb (0) joined once a quiet before/after pair of client
	 * tests said they were no worse: docs/round-2026-11-23-cleanup/perf.md. The Unloading's 841 chunks: nothing of it moves on its
	 * land (a chunk is taken out whole, nothing round it told), and what lives in a chunk is killed with it; the firer's own
	 * surroundings are simulated by their being there.)
	 */

	/**
	 * `-Dorbital.landsim=off`: every laser's forceloads vanilla's forced, simulated chunks but the Supervolcano's (as before
	 * SIM_RADIUS), to measure the difference (`tools/ctest.sh LASER orbital.landsim=off`).
	 */
	private static final boolean LAND_SIM = !"off".equals(System.getProperty("orbital.landsim"));

	/** Registers LAND_TICKET, SIM_TICKET, PATH_TICKET and FORCED_TICKET (OrbitalMod.registerContent: before the registries are frozen). */
	static void registerTickets() {
		// [forceload] none of them has FLAG_PERSIST: the world never saves a strike's tickets
		FORCED_TICKET = net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.TICKET_TYPE,
				net.minecraft.resources.Identifier.fromNamespaceAndPath(OrbitalMod.MOD_ID, "strike_forced"),
				new net.minecraft.server.level.TicketType(0L, net.minecraft.server.level.TicketType.FLAG_LOADING
						| net.minecraft.server.level.TicketType.FLAG_SIMULATION | net.minecraft.server.level.TicketType.FLAG_KEEP_DIMENSION_ACTIVE));
		LAND_TICKET = net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.TICKET_TYPE,
				net.minecraft.resources.Identifier.fromNamespaceAndPath(OrbitalMod.MOD_ID, "strike_land"),
				new net.minecraft.server.level.TicketType(0L, net.minecraft.server.level.TicketType.FLAG_LOADING));
		SIM_TICKET = net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.TICKET_TYPE,
				net.minecraft.resources.Identifier.fromNamespaceAndPath(OrbitalMod.MOD_ID, "strike_sim"),
				new net.minecraft.server.level.TicketType(0L, net.minecraft.server.level.TicketType.FLAG_LOADING
						| net.minecraft.server.level.TicketType.FLAG_SIMULATION));
		PATH_TICKET = net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.TICKET_TYPE,
				net.minecraft.resources.Identifier.fromNamespaceAndPath(OrbitalMod.MOD_ID, "strike_path"),
				new net.minecraft.server.level.TicketType(PATH_TICKS, net.minecraft.server.level.TicketType.FLAG_LOADING
						| net.minecraft.server.level.TicketType.FLAG_SIMULATION));
	}

	/**
	 * The forced ticket's radius (ChunkMap.FORCED_TICKET_LEVEL), which LAND_TICKET and SIM_TICKET are given too: the same chunks
	 * loaded as a forced chunk loads (itself and two rings round it to FULL), so a command at the edge of a strike's land finds its
	 * neighbours loaded. (At radius 0 the neighbours never loaded: a far Meteor Storm left out 17 block commands at its edge, held
	 * 30 s for them first.) What ticks is the simulation tickets' business only: LAND_TICKET has none.
	 */
	private static final int SIM_TICKET_RADIUS = 2;

	/**
	 * A plan's `forceload add|remove X0 Z0 [X1 Z1]` made through the chunks' forced tickets (or, for a strike `land` in SIM_RADIUS,
	 * LAND_TICKET, and SIM_TICKET inside its circle): what the command does, but without loading every chunk on the spot
	 * (vanilla's `setChunkForced` loads each one there and then, which stalled the Nuke's first tick for over a second on its
	 * ~1,150 chunks). They load in the background as the fork's force-loading does, and stay loaded until removed.
	 * [forceload] Never vanilla's forced chunks (FORCED_TICKET instead: none of a strike's tickets is saved with the world), and a
	 * remove lets go only of what this strike holds (a player's own `/forceload` there, or another strike's, stays). Returns false
	 * for anything that is not a forceload; a forceload it cannot read is left out, never run as the command (which would save it).
	 */
	boolean forceload(String cmd) {
		if (!cmd.startsWith("forceload ")) {
			return false;
		}
		String[] t = cmd.split(" ");
		if ((t.length != 4 && t.length != 6) || !(t[1].equals("add") || t[1].equals("remove"))) {
			OrbitalMod.LOGGER.warn("orbital: a strike's forceload left out: {}", cmd);
			return true;
		}
		long n0 = System.nanoTime();
		try {
			boolean add = t[1].equals("add");
			int x0 = Integer.parseInt(t[2]), z0 = Integer.parseInt(t[3]);
			int x1 = t.length == 6 ? Integer.parseInt(t[4]) : x0, z1 = t.length == 6 ? Integer.parseInt(t[5]) : z0;
			int cx0 = Math.min(x0, x1) >> 4, cx1 = Math.max(x0, x1) >> 4, cz0 = Math.min(z0, z1) >> 4, cz1 = Math.max(z0, z1) >> 4;
			boolean loadOnly = add && simR >= 0 && LAND_TICKET != null && SIM_TICKET != null;
			boolean later = add && SPREAD_TICKETS;
			for (int cx = cx0; cx <= cx1; cx++) {
				for (int cz = cz0; cz <= cz1; cz++) {
					net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(cx, cz);
					if (add && !deferred.isEmpty()) {
						// [leftovers] (added again: a remove held for the sweep no longer stands)
						deferred.rem(cp.pack());
					}
					if (loadOnly) {
						landChunks.add(cp.pack());
						// (the chunk's middle within the circle and a half chunk: simulated from the start)
						double dx = cx * 16 + 8 - strike.target.x, dz = cz * 16 + 8 - strike.target.z;
						boolean sim = simR > 0 && dx * dx + dz * dz <= (simR + 8.0) * (simR + 8.0);
						if (later) {
							pend(cp.pack(), sim ? PEND_SIM : PEND_LAND);
						} else {
							makeTicket(cp.pack(), sim ? PEND_SIM : PEND_LAND);
						}
					} else if (later) {
						pend(cp.pack(), PEND_FORCED);
					} else if (add) {
						makeTicket(cp.pack(), PEND_FORCED);
					} else {
						// (a remove takes off every kind this strike holds there: it cannot disagree with how the chunk was added)
						long k = cp.pack();
						lettingGo = true; // [server at scale] (it counts what it holds from now on)
						if ((heldForced.contains(k) || heldLand.contains(k)) && dev.orbital.world.Leftovers.holdsChunk(strike, cx, cz)) {
							// [leftovers] (its changes there not looked at yet: let go once its last sweep has, `landBusy`)
							deferred.add(k);
							continue;
						}
						letGo(HOLD_FORCED, k, heldForced);
						letGo(landKind(), k, heldLand);
						letGo(HOLD_SIM, k, simChunks);
						landChunks.remove(k);
						pending.remove(k);
					}
				}
			}
			TICKET_CHUNKS += (cx1 - cx0 + 1) * (cz1 - cz0 + 1);
			return true;
		} catch (NumberFormatException ex) {
			OrbitalMod.LOGGER.warn("orbital: a strike's forceload left out: {}", cmd);
			return true;
		} finally {
			TICKET_NS += System.nanoTime() - n0;
		}
	}

	/** This tick's forceload work (time, chunks), for the log. */
	private static long TICKET_NS;
	private static int TICKET_CHUNKS;

	/** The end of the strikes' tick: a slow tick's forceload work logged, and the count started again. */
	static void endTick() {
		if (TICKET_NS > 5_000_000L) {
			Log.detail(OrbitalMod.LOGGER, "orbital: {} chunks' tickets added or removed in {} ms this tick", TICKET_CHUNKS, TICKET_NS / 1_000_000);
		}
		TICKET_NS = 0;
		TICKET_CHUNKS = 0;
	}

	// ---- the strike's land: what of it is simulated ----

	/** Blocks round the target simulated from the start (SIM_RADIUS), or -1: the strike's forceloads are vanilla's forced ones. */
	private final int simR;
	/**
	 * LAND_TICKET's radius: the forced ticket's (2, the same chunks loaded as before), but 0 for the Supervolcano as it has had it
	 * since its land went load-only (its ~4,000 chunks and two rings more did not fit the client test's 6 GB).
	 */
	private final int landRadius;
	/** The chunks this strike holds load-only (LAND_TICKET), and those of them it simulates too (SIM_TICKET). */
	private final it.unimi.dsi.fastutil.longs.LongOpenHashSet landChunks = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
	private final it.unimi.dsi.fastutil.longs.LongOpenHashSet simChunks = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();

	/** A chunk of this strike's load-only land simulated from now on, till its forceload is removed. */
	private void simulate(net.minecraft.world.level.ChunkPos cp) {
		hold(HOLD_SIM, cp.pack(), simChunks);
	}

	// ---- the strike's land: its tickets added over a few ticks

	/**
	 * A strike's forceloads are not all made in the tick they come in: a big strike's land is 1,000-4,000 chunks, and adding all
	 * their tickets at once made its first tick 20-120 ms (the ticket levels worked out again over all of them). They wait here and
	 * go in nearest the target first, TICKETS_A_TICK a tick (and at least so many that all are in within TICKET_TICKS ticks), long
	 * before the plan's land work is due (the earliest, the Sinkhole's clone, is 6 s in; a chunk takes longer than that to load
	 * anyway). A command that waits for a chunk still waiting here has it made at once (`missing`). `-Dorbital.tickets=atonce`: as before.
	 */
	private static final boolean SPREAD_TICKETS = !"atonce".equals(System.getProperty("orbital.tickets"));
	private static final int TICKETS_A_TICK = 192;
	private static final int TICKET_TICKS = 12;
	private static final byte PEND_LAND = 1, PEND_SIM = 2, PEND_FORCED = 3;
	/** The chunks whose tickets wait (kind PEND_*), in the order they came; `pendingOrder` sorted nearest first when `pendingSorted`. */
	private final it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap pending = new it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap();
	private final it.unimi.dsi.fastutil.longs.LongArrayList pendingOrder = new it.unimi.dsi.fastutil.longs.LongArrayList();
	private int pendingNext;
	private boolean pendingSorted = true;
	private int pendingRate;

	private void pend(long chunk, byte kind) {
		byte was = pending.get(chunk);
		if (was == 0) {
			pendingOrder.add(chunk);
			pendingSorted = false;
		}
		// (two boxes over one chunk: simulated if either says so)
		pending.put(chunk, (byte) Math.max(was, kind));
	}

	/** This tick's share of the waiting tickets. */
	void addPending() {
		if (pending.isEmpty()) {
			if (!pendingOrder.isEmpty()) {
				pendingOrder.clear();
				pendingNext = 0;
			}
			return;
		}
		if (!pendingSorted) {
			// (what is left, nearest the target first)
			long[] rest = java.util.Arrays.copyOfRange(pendingOrder.elements(), pendingNext, pendingOrder.size());
			int tx = ((int) Math.floor(strike.target.x)) >> 4, tz = ((int) Math.floor(strike.target.z)) >> 4;
			rest = java.util.Arrays.stream(rest).boxed().sorted(java.util.Comparator.comparingLong(k -> {
				long dx = net.minecraft.world.level.ChunkPos.getX(k) - tx, dz = net.minecraft.world.level.ChunkPos.getZ(k) - tz;
				return dx * dx + dz * dz;
			})).mapToLong(Long::longValue).toArray();
			pendingOrder.clear();
			pendingOrder.addElements(0, rest);
			pendingNext = 0;
			pendingSorted = true;
			pendingRate = Math.max(TICKETS_A_TICK, (pending.size() + TICKET_TICKS - 1) / TICKET_TICKS);
		}
		int n = 0;
		while (pendingNext < pendingOrder.size() && n < pendingRate && (!LOAD_PACED || inFlight < loadCap)) {
			long k = pendingOrder.getLong(pendingNext++);
			byte kind = pending.remove(k);
			if (kind != 0) {
				makeTicket(k, kind);
				n++;
			}
		}
	}

	// ---- [server at scale] the land's tickets made only as fast as the world loads them ----

	/**
	 * `-Dorbital.load.paced=off`: every waiting ticket made within TICKET_TICKS ticks, whatever is still loading (as before).
	 *
	 * A strike's land went to the world's chunk loading all at once (1,000-6,000 chunks in 12 ticks; four heavy strikes 11,000), at the
	 * forced ticket's level, ahead of what the game itself asks for on the server thread. The game's own spawners (CatSpawner,
	 * PatrolSpawner...) look for a chunk near a player with `hasChunk`, which is true as soon as a ticket wants it, and then read it
	 * there and then: behind the strike's whole  MultiStrikeTests saw a 43 s tick so (and a Meteor Storm's fill 6.7 s), package 4's
	 * Downfall test 28.7 s: the server thread, waiting, finished the whole land's chunks on itself first, ~1,000 a second). Now at most
	 * LOAD_IN_FLIGHT of the strikes' chunks are loading at once, the rest made as those come in, nearest the target first as before;
	 * whatever the server thread waits for waits behind at most that many. A chunk a command needs now (`missing`) is still made at
	 * once. (A cap following the measured pace of loading fed back on itself: fewer in flight, fewer loaded a second, fewer allowed;
	 * the Supervolcano then left 4,076 chunks of its land out as never loaded. The cap is fixed.) `-Dorbital.load.inflight=N`.
	 */
	private static final boolean LOAD_PACED = !"off".equals(System.getProperty("orbital.load.paced"));
	private static final int LOAD_IN_FLIGHT = Integer.getInteger("orbital.load.inflight", 1024);
	/** A chunk loading longer than this (ticks) no longer counts as loading (something else holds it up). */
	private static final int LOAD_GIVE_UP_TICKS = 600;
	/** The strikes' chunks loading now, and how many may be. */
	private static int inFlight;
	private static final int loadCap = LOAD_IN_FLIGHT;
	/** This strike's chunks whose tickets are made but which have not loaded yet, and the tick each was made. */
	private final it.unimi.dsi.fastutil.longs.LongArrayList loading = new it.unimi.dsi.fastutil.longs.LongArrayList();
	private final it.unimi.dsi.fastutil.ints.IntArrayList loadingSince = new it.unimi.dsi.fastutil.ints.IntArrayList();

	/** Each tick before the strikes' turns: what has loaded is taken off `loading`, and how many may be loading worked out. */
	static void loadTick(List<Strike> strikes) {
		int n = 0;
		for (Strike st : strikes) {
			StrikeLand s = st.land;
			long l0 = System.nanoTime();
			int w = 0;
			for (int i = 0; i < s.loading.size(); i++) {
				long k = s.loading.getLong(i);
				int since = s.loadingSince.getInt(i);
				boolean held = s.heldForced.contains(k) || s.heldLand.contains(k);
				if (!held || st.tick - since > LOAD_GIVE_UP_TICKS) {
					continue;
				}
				if (st.level.getChunkSource().getChunkNow(net.minecraft.world.level.ChunkPos.getX(k), net.minecraft.world.level.ChunkPos.getZ(k)) != null) {
					continue;
				}
				s.loading.set(w, k);
				s.loadingSince.set(w, since);
				w++;
			}
			s.loading.size(w);
			s.loadingSince.size(w);
			n += w;
			// (what this walk costs, for the log at the strike's end: wave 2's question whether it shows)
			long ln = System.nanoTime() - l0;
			s.loadNanos += ln;
			s.loadMaxNanos = Math.max(s.loadMaxNanos, ln);
			s.loadTicks++;
			s.loadWalked += s.loading.size() + 0L;
		}
		inFlight = n;
		dev.orbital.world.ChunkLoading.strikes(strikes.size()); // (the game's throttle on the players' land widened while a strike is on)
		dev.orbital.world.WorkerCap.landLoading(n); // (the worker pool held while it loads, with a client drawing)
	}

	/** loadTick's walk over this strike's loading chunks: its time in all, its longest, the ticks walked and the entries left after each. */
	private long loadNanos, loadMaxNanos, loadTicks, loadWalked;
	/** How often a command not ready was looked up against the land let go early (`touchesReleased`). */
	private int releasedLookups;

	private void makeTicket(long k, byte kind) {
		net.minecraft.world.level.ChunkPos cp = net.minecraft.world.level.ChunkPos.unpack(k);
		if (strike.level.getChunkSource().getChunkNow(cp.x(), cp.z()) == null) {
			// [server at scale] (counted as loading until it has: `loadTick`)
			loading.add(k);
			loadingSince.add(strike.tick);
			inFlight++;
		}
		long n0 = System.nanoTime();
		if (kind == PEND_FORCED) {
			hold(HOLD_FORCED, k, heldForced);
		} else {
			hold(landKind(), k, heldLand);
			if (kind == PEND_SIM) {
				simulate(cp);
			}
		}
		TICKET_NS += System.nanoTime() - n0;
		TICKET_CHUNKS++;
	}

	/** Whether chunk (cx, cz) is not loaded now; one whose ticket is still waiting has it made at once (it will load soon). */
	private boolean missing(int cx, int cz) {
		if (strike.level.getChunkSource().getChunkNow(cx, cz) != null) {
			return false;
		}
		if (!pending.isEmpty()) {
			long k = net.minecraft.world.level.ChunkPos.pack(cx, cz);
			byte kind = pending.remove(k);
			if (kind != 0) {
				makeTicket(k, kind);
			}
		}
		return true;
	}

	/**
	 * A falling block about to be thrown by `c` (a summon of one): every chunk of this strike's load-only land it flies through and
	 * lands in simulated, so it falls and lands while the strike is on rather than hanging where its chunk is not ticking. Its
	 * flight is the falling block's own (FallingBlockEntity.tick: gravity 0.04 a tick, then 0.98 drag) from where it is summoned,
	 * to 8 blocks under that height (and a chunk round where it comes down for the land being lower). A fire set (`setblock ...
	 * minecraft:fire`): its chunk simulated, so it burns out as it would on forced 
	 */
	private void simulatePath(String c) {
		int r = c.lastIndexOf(" run ");
		String run = r >= 0 ? c.substring(r + 5) : c;
		boolean thrown = run.startsWith("summon minecraft:falling_block ");
		if (!thrown && !(run.startsWith("setblock ") && run.contains("minecraft:fire"))) {
			return;
		}
		double x, y, z;
		java.util.regex.Matcher at = StrikeCommands.AT.matcher(c);
		if (at.find()) {
			x = Double.parseDouble(at.group(1));
			z = Double.parseDouble(at.group(3));
			try {
				y = Double.parseDouble(at.group(2));
			} catch (NumberFormatException ex) {
				y = strike.by;
			}
		} else {
			String[] w = run.split(" ");
			int i = thrown ? 2 : 1;
			if (w.length < i + 3 || w[i].startsWith("~")) {
				return;
			}
			try {
				x = Double.parseDouble(w[i]);
				y = Double.parseDouble(w[i + 1]);
				z = Double.parseDouble(w[i + 2]);
			} catch (NumberFormatException ex) {
				return;
			}
		}
		if (!thrown) {
			simulateIfLand(((int) Math.floor(x)) >> 4, ((int) Math.floor(z)) >> 4, false);
			return;
		}
		double vx = 0, vy = 0, vz = 0;
		java.util.regex.Matcher m = StrikeCommands.MOTION.matcher(run);
		if (m.find()) {
			try {
				vx = Double.parseDouble(m.group(1));
				vy = Double.parseDouble(m.group(2));
				vz = Double.parseDouble(m.group(3));
			} catch (NumberFormatException ex) {
				// (no motion: it drops where it is)
			}
		}
		double y0 = y;
		long last = Long.MIN_VALUE;
		for (int k = 0; k < 600; k++) {
			long key = net.minecraft.world.level.ChunkPos.pack(((int) Math.floor(x)) >> 4, ((int) Math.floor(z)) >> 4);
			if (key != last) {
				last = key;
				simulateIfLand(((int) Math.floor(x)) >> 4, ((int) Math.floor(z)) >> 4, true);
			}
			if (y < y0 - 8 && vy < 0) {
				break;
			}
			vy -= 0.04;
			x += vx;
			y += vy;
			z += vz;
			vx *= 0.98;
			vy *= 0.98;
			vz *= 0.98;
		}
		// (where it comes down, and the chunks round it: the land there may be lower than where it was thrown from)
		int lx = ((int) Math.floor(x)) >> 4, lz = ((int) Math.floor(z)) >> 4;
		for (int ox = -1; ox <= 1; ox++) {
			for (int oz = -1; oz <= 1; oz++) {
				simulateIfLand(lx + ox, lz + oz, true);
			}
		}
	}

	/** A chunk of this strike's load-only land simulated: till its forceload goes, or (`forAWhile`) PATH_TICKS from now. */
	private void simulateIfLand(int cx, int cz, boolean forAWhile) {
		net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(cx, cz);
		long key = cp.pack();
		if (!landChunks.contains(key) || simChunks.contains(key)) {
			return;
		}
		if (forAWhile) {
			// (a throw over the same chunk this tick: once is enough)
			if (pathTick.get(key) != strike.tick) {
				pathTick.put(key, strike.tick);
				strike.level.getChunkSource().addTicketWithRadius(PATH_TICKET, cp, SIM_TICKET_RADIUS);
			}
		} else {
			simulate(cp);
		}
	}

	/** The tick each chunk was last given PATH_TICKET (so a tick's many throws over it add it once). */
	private final it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap pathTick = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();

	{
		pathTick.defaultReturnValue(Integer.MIN_VALUE);
	}

	/** A command about to run: a thrown block's flight, or a fire, simulated out where the land is only loaded. */
	void simulateFor(String c) {
		if (simR >= 0 && (c.contains("summon minecraft:falling_block") || c.contains("minecraft:fire"))) {
			simulatePath(c);
		}
	}

	// ---- [server at scale] its weight (strikes.max_weight)

	/** What this strike will hold, as planned (chunks); counted until it begins to let land go. */
	int reserve;
	/** Whether it has let any of its land go (its plan's removes, or early: `releaseLand`): from then on it counts what it holds. */
	private boolean lettingGo;

	/** This strike's weight now: what it holds and is about to, or what it was planned to hold while it has let nothing go. */
	int charge() {
		int now = heldForced.size() + heldLand.size() + pending.size();
		return lettingGo ? now : Math.max(now, reserve);
	}

	/** Chunks let go a tick at most (the plan's spare `forceload remove`s, an early release): some 2,000 in one tick made it a second long. */
	static final int FORCE_A_TICK = 64;

	/**
	 * Whether every chunk command `c` stands on or changes is loaded and ready now (getChunkNow: hasChunk is true as soon as a
	 * ticket wants a chunk, while it may still be generating, and vanilla would then wait for it there and then: a far Meteor
	 * Storm stalled 30 s so). A command with no absolute coordinates counts as ready.
	 */
	private boolean ready(String c) {
		// (the same string as the last asked of, e.g. a carve's command run right after its check: its box is known)
		int[] box = c == boxOf ? boxVal : StrikeCommands.readyBox(c);
		boxOf = c;
		boxVal = box;
		return ready(box);
	}

	/** The last command whose chunks were looked for, and its box (`readyBox`). */
	private String boxOf;
	private int[] boxVal;

	/**
	 * Whether every chunk a command needs (`readyBox`) is loaded and ready now (getChunkNow: hasChunk is true as soon as a
	 * ticket wants a chunk, while it may still be generating, and vanilla would then wait for it there and then: a far Meteor
	 * Storm stalled 30 s so). A command with no absolute coordinates counts as ready.
	 */
	private boolean ready(int[] b) {
		switch (b[0]) {
			case 1 -> {
				for (int cx = b[1]; cx <= b[2]; cx++) {
					for (int cz = b[3]; cz <= b[4]; cz++) {
						if (missing(cx, cz)) {
							return false;
						}
					}
				}
				return b.length < 9 || edgeReady(b, 5);
			}
			case 2 -> {
				return !missing(b[1], b[2]) && (b.length < 7 || edgeReady(b, 3));
			}
			case 3 -> {
				return !missing(b[1], b[2]) && !missing(b[3], b[4]);
			}
			default -> {
				return true;
			}
		}
	}

	/** `-Dorbital.edge.wait=off`: an absolute fill or setblock waits only for its own chunks, as before (to compare). */
	private static final boolean EDGE_WAIT = !"off".equals(System.getProperty("orbital.edge.wait"));

	/**
	 * [server at scale] The chunks a block past an absolute `fill` or `setblock` (from `b[i]`: cx0, cx1, cz0, cz1) that this strike holds
	 * (or is about to): loaded. Its blocks' shape updates read the blocks round them, and one in a chunk still generating made vanilla
	 * wait for it there and then (MultiStrikeTests: a Meteor Storm's `fill` at its chunk's edge, 6.7 s, behind four strikes' land being
	 * generated). A chunk it does not hold (past the edge of its land) is not waited for, as before: nothing would load it.
	 */
	private boolean edgeReady(int[] b, int i) {
		if (!EDGE_WAIT) {
			return true;
		}
		for (int cx = b[i]; cx <= b[i + 1]; cx++) {
			for (int cz = b[i + 2]; cz <= b[i + 3]; cz++) {
				long k = net.minecraft.world.level.ChunkPos.pack(cx, cz);
				if ((heldForced.contains(k) || heldLand.contains(k) || pending.containsKey(k)) && missing(cx, cz)) {
					return false;
				}
			}
		}
		return true;
	}

	/**
	 * Whether command `c` may run now: its chunks loaded (`ready`). One that may not is left out (vanilla would load, or generate,
	 * the chunk there and then to read its height, hundreds of milliseconds each, which stalled a far Meteor Storm for 30 s; on
	 * Horizon only what is loaded changes), and counted if it reaches land this strike let go early (never expected).
	 */
	boolean readyToRun(String c) {
		if (ready(c)) {
			// [leftovers] (the blocks it changes are this strike's: world/Leftovers, told by edit/CmdLight as it runs)
			dev.orbital.world.Leftovers.commandsBy(strike);
			return true;
		}
		if (landReleased) {
			releasedLookups++;
		}
		if (landReleased && touchesReleased(boxVal)) {
			lostAfterRelease++; // [server at scale] (never expected: what is still due keeps its chunks)
		}
		return false;
	}

	/** A block command's chunks (its `box`, worked out once) loaded now; remembered, so its run's own look does not work it out again. */
	boolean ready(String c, int[] box) {
		boxOf = c;
		boxVal = box;
		return ready(box);
	}

	/**
	 * Whether the strike's land still has work of its own, which its end waits for (Strike.tickAll asks only once everything else of
	 * the strike is done: its clock over, nothing due, no command waiting): chunks waiting for their tickets (they go in over a few
	 * ticks); [leftovers] its last sweep for what it left hanging (world/Leftovers.settle: started here once its edits are in); and the
	 * plan's own `forceload remove`s held for that sweep, let go FORCE_A_TICK a tick once it and its edit are done. Wave 2b: a better
	 * name is `landBusy`.
	 */
	boolean landBusy() {
		if (!pending.isEmpty()) {
			return true;
		}
		if (dev.orbital.world.Leftovers.settle(strike)) {
			return true;
		}
		if (!dev.orbital.world.BlockEdits.pending(strike) && landStuckThrows()) {
			return true;
		}
		if (!deferred.isEmpty() && !dev.orbital.world.BlockEdits.pending(strike)) {
			int n = 0;
			while (!deferred.isEmpty() && n++ < FORCE_A_TICK) {
				long k = deferred.removeLong(deferred.size() - 1);
				letGo(HOLD_FORCED, k, heldForced);
				letGo(landKind(), k, heldLand);
				letGo(HOLD_SIM, k, simChunks);
				landChunks.remove(k);
			}
			return true;
		}
		// (its land goes all at once when it ends: not while the light engine still has work for it, as `releaseLand`, 10 s at most)
		if (LIGHT_WAIT && !(heldForced.isEmpty() && heldLand.isEmpty()) && lightWaits < 200
				&& (strike.level.getLightEngine().hasLightWork() || dev.orbital.world.edit.Resend.inFlight() > 0)) {
			lightWaits++;
			return true;
		}
		return false;
	}

	/** `-Dorbital.release.lightwait=off`: the land let go whatever the light engine has queued, as before 2026-12-05. */
	private static final boolean LIGHT_WAIT = !"off".equals(System.getProperty("orbital.release.lightwait"));
	/** Ticks the strike's end has waited for the light engine (`landBusy`). */
	private int lightWaits;

	/** [leftovers] The plan's `forceload remove`s held until the strike's last sweep has looked at their changes (`landBusy`). */
	private final it.unimi.dsi.fastutil.longs.LongArrayList deferred = new it.unimi.dsi.fastutil.longs.LongArrayList();

	/** Forget the strikes' holds (the server is stopping: every strike has let go already). */
	static void clearAll() {
		releaseAllNow(); // [stop pacing] (what stopped strikes still held goes at once: the world is closing)
		HOLDS.clear();
	}

	/** A strike of another server (a world closed and another opened in this game): its holds forgotten, never played on. */
	static void forgetOtherServers(net.minecraft.server.MinecraftServer s) {
		HOLDS.keySet().removeIf(l -> l.getServer() != s);
		RELEASING.keySet().removeIf(l -> l.getServer() != s); // [stop pacing]
	}

	// ---- [land first] a shot's land, held and waited for before its strike begins ----

	/**
	 * Whether a laser's land is held with the forced-like ticket (what `Early` makes: the lasers not in SIM_RADIUS, the Orrery among them);
	 * one whose land is load-only keeps its own way and is not waited for.
	 */
	static boolean forcedLand(LaserSpec spec) {
		return (LAND_SIM || spec.simAlways() ? spec.simRadius() : -1) < 0;
	}

	/** This strike takes over the chunks a shot held (`Early`): counted with its own, so no ticket lets go in between. */
	void adopt(Early e) {
		if (e == null) {
			return;
		}
		for (long k : e.held.toLongArray()) {
			hold(HOLD_FORCED, k, heldForced);
		}
	}

	/**
	 * The chunks within `radius` blocks of block (bx, bz) (every chunk whose square comes that near), the target's own first and then
	 * outward: what a shot of a laser that asks for its land first (LaserSpec.landFirst) waits for.
	 */
	static long[] chunksWithin(int bx, int bz, int radius) {
		int x0 = (bx - radius) >> 4, x1 = (bx + radius) >> 4, z0 = (bz - radius) >> 4, z1 = (bz + radius) >> 4;
		it.unimi.dsi.fastutil.longs.LongArrayList out = new it.unimi.dsi.fastutil.longs.LongArrayList();
		long r2 = (long) radius * radius;
		for (int cx = x0; cx <= x1; cx++) {
			for (int cz = z0; cz <= z1; cz++) {
				long dx = Math.max(Math.max(cx * 16 - bx, bx - (cx * 16 + 15)), 0), dz = Math.max(Math.max(cz * 16 - bz, bz - (cz * 16 + 15)), 0);
				if (dx * dx + dz * dz <= r2) {
					out.add(net.minecraft.world.level.ChunkPos.pack(cx, cz));
				}
			}
		}
		int tx = bx >> 4, tz = bz >> 4;
		long[] a = out.toLongArray();
		// (nearest the target's chunk first, as the strike's own tickets are made)
		return java.util.Arrays.stream(a).boxed().sorted(java.util.Comparator.comparingLong((Long k) -> {
			long dx = net.minecraft.world.level.ChunkPos.getX(k) - tx, dz = net.minecraft.world.level.ChunkPos.getZ(k) - tz;
			return dx * dx + dz * dz;
		}).thenComparingLong(k -> k)).mapToLong(Long::longValue).toArray();
	}

	/**
	 * A shot's land, held before its strike exists (FireHold): the Orrery's islands' undersides and walls are real blocks made visible
	 * by cuts, and a cut into a chunk not loaded when it came due was left out for good, so an island flew with its grass skin alone
	 * where the land was still being generated (the owner's strikes, 2026-12-11). So the shot waits until every chunk its early stages
	 * touch is loaded to FULL. The tickets are the strike's own kind (FORCED_TICKET, counted with its other holds), made when the shot is
	 * asked for (or the Designator's charge begins: `FireHold.prime`), 192 a tick nearest first; the strike `adopt`s them as it starts and
	 * the shot lets its own go after, so a chunk never loses its ticket between; a shot dropped gives them all back.
	 */
	static final class Early {
		/** The shot a strike is being started from (set by FireHold round the one Strike.start it makes; the strike adopts it). */
		static Early handOver;
		private static final int A_TICK = TICKETS_A_TICK;

		final ServerLevel level;
		final int radius;
		/** The chunks it holds tickets on. */
		final it.unimi.dsi.fastutil.longs.LongOpenHashSet held = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
		private long[] set;
		private final it.unimi.dsi.fastutil.longs.LongArrayList toMake = new it.unimi.dsi.fastutil.longs.LongArrayList();
		private int next;
		private final it.unimi.dsi.fastutil.longs.LongArrayList waiting = new it.unimi.dsi.fastutil.longs.LongArrayList();
		private int bx, bz;
		private boolean released;
		/** Ticks since it was asked for, the chunks not loaded then, and when (System.nanoTime), for the log. */
		int age;
		int notLoadedAtStart;
		final long startNs = System.nanoTime();

		Early(ServerLevel level, int bx, int bz, int radius) {
			this.level = level;
			this.radius = radius;
			this.bx = Integer.MIN_VALUE;
			retarget(bx, bz);
			notLoadedAtStart = waiting.size();
		}

		/** The land round block (bx, bz): the chunks it no longer needs given back, the new ones to be made (a charge that moved on). */
		void retarget(int x, int z) {
			if (released || (x == bx && z == bz)) {
				return;
			}
			boolean first = bx == Integer.MIN_VALUE;
			bx = x;
			bz = z;
			long[] now = chunksWithin(x, z, radius);
			it.unimi.dsi.fastutil.longs.LongOpenHashSet keep = new it.unimi.dsi.fastutil.longs.LongOpenHashSet(now);
			for (long k : held.toLongArray()) {
				if (!keep.contains(k)) {
					give(k);
				}
			}
			set = now;
			toMake.clear();
			next = 0;
			waiting.clear();
			for (long k : now) {
				if (!held.contains(k)) {
					toMake.add(k);
				}
				if (level.getChunkSource().getChunkNow(net.minecraft.world.level.ChunkPos.getX(k), net.minecraft.world.level.ChunkPos.getZ(k)) == null) {
					waiting.add(k);
				}
			}
			if (!first) {
				notLoadedAtStart = Math.max(notLoadedAtStart, waiting.size());
			}
		}

		private void give(long k) {
			if (!held.remove(k)) {
				return;
			}
			var h = holdsOf(level, HOLD_FORCED);
			if (h.addTo(k, -1) <= 1) {
				h.remove(k);
				level.getChunkSource().removeTicketWithRadius(FORCED_TICKET, net.minecraft.world.level.ChunkPos.unpack(k), SIM_TICKET_RADIUS);
			}
		}

		private void make(long k) {
			if (!held.add(k)) {
				return;
			}
			if (holdsOf(level, HOLD_FORCED).addTo(k, 1) == 0) {
				level.getChunkSource().addTicketWithRadius(FORCED_TICKET, net.minecraft.world.level.ChunkPos.unpack(k), SIM_TICKET_RADIUS);
			}
		}

		/** Whether every chunk it waits for is loaded now (nothing held, nothing made: the answer for a shot that can start at once). */
		boolean loadedAll() {
			for (long k : set) {
				if (level.getChunkSource().getChunkNow(net.minecraft.world.level.ChunkPos.getX(k), net.minecraft.world.level.ChunkPos.getZ(k)) == null) {
					return false;
				}
			}
			return true;
		}

		/** Whether it holds any ticket (a charge that began it, or a shot that waited). */
		boolean holding() {
			return !held.isEmpty();
		}

		/** One tick's work: tickets made nearest first, and what has loaded taken off the list; true once all are made and loaded. */
		boolean tick() {
			age++;
			int n = 0;
			while (next < toMake.size() && n < A_TICK) {
				make(toMake.getLong(next++));
				n++;
			}
			int w = 0;
			for (int i = 0; i < waiting.size(); i++) {
				long k = waiting.getLong(i);
				if (level.getChunkSource().getChunkNow(net.minecraft.world.level.ChunkPos.getX(k), net.minecraft.world.level.ChunkPos.getZ(k)) == null) {
					waiting.set(w++, k);
				}
			}
			waiting.size(w);
			return next >= toMake.size() && waiting.isEmpty();
		}

		/** How many of its chunks are not loaded yet, and how many it waits for in all. */
		int missingNow() {
			return waiting.size();
		}

		int total() {
			return set.length;
		}

		/** Every ticket it holds given back (a strike that adopted them holds its own count). Once. */
		void release() {
			if (released) {
				return;
			}
			released = true;
			for (long k : held.toLongArray()) {
				give(k);
			}
		}
	}
}
