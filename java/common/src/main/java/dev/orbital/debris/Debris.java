package dev.orbital.debris;

import com.mojang.brigadier.StringReader;
import dev.orbital.Blocks;
import dev.orbital.OrbitalMod;
import dev.orbital.world.BlockEdits;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ConcretePowderBlock;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Instanced debris (the port's own, `/orbital debris instanced`, off by default): the blocks a strike throws flown without
 * `falling_block` entities. A plan's `summon minecraft:falling_block ...` (through any `execute positioned ... run`) is caught where
 * the strike runs it (`Strike.run`) and kept here as a throw: where it starts, its motion, its block state and the NBT the plans
 * set (Time, DropItem, CancelDrop, NoGravity). The plans are not changed: their events are the same.
 *
 * <p>Each throw is flown here on the server tick as FallingBlockEntity.tick flies one (gravity 0.04 a tick before the move, the
 * move against the blocks' collision shapes as the entity's own, 0.98 drag after; a horizontal hit stops that way, a vertical one
 * stops the fall unless the block bounces), and lands by its rules (what it may replace, whether the block under it is free, whether
 * it survives there, water filling a waterloggable block; broken otherwise, dropped as an item when DropItem says so). A block it
 * places goes in through the block edit engine (`world/BlockEdits`) on the tick it lands, as a landed piece's. The players who would
 * have tracked the entity (a falling block's 10 chunks, at most their view distance) are sent the throws in a batch a tick
 * (`DebrisNet.Batch`): the client flies and draws them all in one instanced draw (client/debris).
 *
 * <p>What differs from the entity is listed in java/docs/round-2026-12-01-port/debris.md.
 */
public final class Debris {
	private Debris() {}

	/** End kinds sent to the client: placed as a block, broken (no block), out of time or out of the world, killed by a strike's `kill`. */
	public static final byte END_PLACED = 0, END_BROKEN = 1, END_EXPIRED = 2, END_KILLED = 3;
	/** Flags sent with a throw. */
	public static final byte F_NO_GRAVITY = 1;

	/** A falling block's tracking range (EntityTypes.FALLING_BLOCK: 10 chunks) and how often its motion is sent again (its update interval). */
	private static final int TRACK_BLOCKS = 10 * 16;
	private static final int SYNC_TICKS = 20;
	/** How long a throw waits in a chunk that is not loaded before it is given up (ticks). */
	private static final int UNLOADED_GIVE_UP = 600;
	/** The most throws kept at once (beyond them a summon is played as the entity, as before). */
	private static final int MAX_THROWS = 16_384;

	/** One throw: a falling block flown without an entity. */
	static final class Throw {
		final int id;
		BlockState state;
		double x, y, z;
		double vx, vy, vz;
		int time;
		final boolean dropItem, cancelDrop, noGravity;
		boolean onGround;
		int waited;
		/** The server tick it was thrown in: it first moves on the next, as an entity summoned at the tick's end first ticks then. */
		long born = serverTick;
		/** The players told of it (sent its add). */
		final ArrayList<ServerPlayer> told = new ArrayList<>(1);
		int toldAt;
		byte ended = -1;

		Throw(int id, BlockState state, double x, double y, double z, double vx, double vy, double vz, int time, boolean dropItem,
				boolean cancelDrop, boolean noGravity) {
			this.id = id;
			this.state = state;
			this.x = x;
			this.y = y;
			this.z = z;
			this.vx = vx;
			this.vy = vy;
			this.vz = vz;
			this.time = time;
			this.dropItem = dropItem;
			this.cancelDrop = cancelDrop;
			this.noGravity = noGravity;
		}
	}

	/** A level's throws, its stand-in entity (the collision context and clip source the entity would be), and this tick's placements. */
	private static final class Field {
		final ServerLevel level;
		final ArrayList<Throw> live = new ArrayList<>();
		final FallingBlockEntity ghost;
		/** Blocks placed this tick, not in the world yet (BlockEdits makes them at the tick's end): a second throw sees them. */
		final Long2ObjectOpenHashMap<BlockState> placed = new Long2ObjectOpenHashMap<>();
		Blocks edit;

		Field(ServerLevel level) {
			this.level = level;
			this.ghost = new FallingBlockEntity(EntityTypes.FALLING_BLOCK, level);
		}

		BlockState at(BlockPos p) {
			BlockState s = placed.isEmpty() ? null : placed.get(p.asLong());
			return s != null ? s : level.getBlockState(p);
		}

		/** Whether the chunk holding block column (x, z) is loaded now (getChunkNow: never loading or generating it). */
		boolean loaded(int x, int z) {
			return level.getChunkSource().getChunkNow(x >> 4, z >> 4) != null;
		}

		/**
		 * Whether `p`'s chunk and the eight round it are loaded now: what an entity's chunk has whenever it ticks (entity ticking, its
		 * neighbours at least loaded), so nothing the flight and the landing read loads a chunk, and the light a landed block changes
		 * (up to 15 blocks off) finds every chunk it reaches loaded (a landing in a chunk at the loaded land's edge threw in the light
		 * engine: a section with no light storage).
		 */
		boolean loadedAround(BlockPos p) {
			int cx = p.getX() >> 4, cz = p.getZ() >> 4;
			for (int x = cx - 1; x <= cx + 1; x++) {
				for (int z = cz - 1; z <= cz + 1; z++) {
					if (level.getChunkSource().getChunkNow(x, z) == null) {
						return false;
					}
				}
			}
			return true;
		}
	}

	private static final Map<ServerLevel, Field> FIELDS = new IdentityHashMap<>();
	private static MinecraftServer server;
	private static int nextId;
	/** Numbers for the log. */
	private static long made, nPlaced, broken, expired, killed, gaveUp, fellBack, peak;

	/** The owner every landing edit is queued under (never a strike's: a strike ends while its throws still fly). */
	private static final Object OWNER = new Object();

	// ---- catching the summons ----

	/** Whether `cmd` (a strike's command) summons a falling block, through any `execute ... run`. */
	public static boolean isThrow(String cmd) {
		int r = cmd.lastIndexOf(" run ");
		String run = r >= 0 ? cmd.substring(r + 5) : cmd;
		return run.startsWith("summon minecraft:falling_block");
	}

	/**
	 * A strike's `summon minecraft:falling_block ...` taken as a throw instead of an entity: true if it was (or if vanilla would have
	 * failed it too: nothing is made either way); false when the command has a form this does not read, and the caller then runs it as
	 * the entity it always was (logged once).
	 */
	public static boolean take(CommandSourceStack src, String cmd) {
		try {
			ServerLevel level = src.getLevel();
			Field f = field(level);
			if (f.live.size() >= MAX_THROWS) {
				fellBack++;
				return false;
			}
			Exec e = Exec.resolve(src, cmd);
			if (e == null) {
				fellBack++;
				warnOnce("form", "a falling block's summon this does not read was played as the entity: " + clip(cmd));
				return false;
			}
			String rest = e.rest; // (after "summon minecraft:falling_block")
			StringReader rd = new StringReader(rest.trim());
			Vec3 pos = e.pos;
			if (rd.canRead() && rd.peek() != '{') {
				pos = Vec3Argument.vec3().parse(rd).getPosition(e.src);
				rd.skipWhitespace();
			}
			CompoundTag nbt = rd.canRead() ? TagParser.parseCompoundFully(rd.getRemaining()) : new CompoundTag();
			if (!Level.isInSpawnableBounds(BlockPos.containing(pos))) {
				return true; // (vanilla: "Invalid position for summon")
			}
			BlockState state = nbt.get("BlockState") == null ? net.minecraft.world.level.block.Blocks.SAND.defaultBlockState()
					: BlockState.CODEC.parse(NbtOps.INSTANCE, nbt.get("BlockState")).result()
							.orElse(net.minecraft.world.level.block.Blocks.SAND.defaultBlockState());
			Vec3 m = nbt.get("Motion") == null ? Vec3.ZERO : Vec3.CODEC.parse(NbtOps.INSTANCE, nbt.get("Motion")).result().orElse(Vec3.ZERO);
			// (as Entity.load: a component over 10 is taken as none)
			double vx = Math.abs(m.x) > 10.0 ? 0.0 : m.x, vy = Math.abs(m.y) > 10.0 ? 0.0 : m.y, vz = Math.abs(m.z) > 10.0 ? 0.0 : m.z;
			Throw t = new Throw(++nextId, state, pos.x, pos.y, pos.z, vx, vy, vz, nbt.getIntOr("Time", 0), nbt.getBooleanOr("DropItem", true),
					nbt.getBooleanOr("CancelDrop", false), nbt.getBooleanOr("NoGravity", false));
			f.live.add(t);
			made++;
			peak = Math.max(peak, f.live.size());
			return true;
		} catch (com.mojang.brigadier.exceptions.CommandSyntaxException ex) {
			warnOnce("syntax", "a falling block's summon did not parse (" + ex.getMessage() + "): " + clip(cmd));
			return true; // (vanilla fails it the same way)
		} catch (RuntimeException ex) {
			fellBack++;
			warnOnce("error", "a falling block's summon could not be taken as a throw (" + ex + "): played as the entity: " + clip(cmd));
			return false;
		}
	}

	/**
	 * A strike's `kill @e[...]`, which would have killed the falling blocks it reaches: the throws it reaches end too (the Meteor
	 * Storm's, the Downfall's and the first lasers' kills reach their own thrown blocks). The forms the plans use: `execute positioned
	 * ... run kill @e[...]` with `distance=` or a box (`x= y= z= dx= dy= dz=`), types and tags; one with `limit`, `sort` or another
	 * selector is left alone (logged once).
	 */
	public static void kill(CommandSourceStack src, String cmd) {
		Field f = FIELDS.get(src.getLevel());
		if (f == null || f.live.isEmpty()) {
			return;
		}
		try {
			Exec e = Exec.resolveKill(src, cmd);
			if (e == null) {
				return;
			}
			Sel s = Sel.parse(e.rest.trim(), e.pos);
			if (s == null) {
				warnOnce("kill", "a strike's kill the instanced debris does not read (the throws it reaches fly on): " + clip(cmd));
				return;
			}
			if (!s.fallingBlocks) {
				return;
			}
			for (Throw t : f.live) {
				if (t.ended < 0 && s.matches(t.x, t.y, t.z)) {
					t.ended = END_KILLED;
					killed++;
				}
			}
		} catch (RuntimeException ex) {
			warnOnce("killerr", "a strike's kill could not be applied to the instanced debris (" + ex + "): " + clip(cmd));
		}
	}

	/** Whether `cmd` is a `kill @e[...]` (through any `execute ... run`). */
	public static boolean isKill(String cmd) {
		int r = cmd.lastIndexOf(" run ");
		String run = r >= 0 ? cmd.substring(r + 5) : cmd;
		return run.startsWith("kill @e");
	}

	// ---- the tick ----

	/** Every server tick (Strike.tickAll, before the block edits): every level's throws flown, landed, and sent. */
	public static void tick(MinecraftServer s) {
		if (server != s) {
			server = s;
			FIELDS.clear();
		}
		if (COUNT_LOG) {
			countTick(s);
		}
		if (FIELDS.isEmpty()) {
			serverTick++;
			if (made > 0 && dev.orbital.Strike.count() == 0) {
				summary();
			}
			return;
		}
		long t0 = System.nanoTime();
		var it = FIELDS.values().iterator();
		while (it.hasNext()) {
			Field f = it.next();
			if (f.live.isEmpty()) {
				it.remove();
				continue;
			}
			tick(f);
		}
		serverTick++;
		long ns = System.nanoTime() - t0;
		tickNanos += ns;
		ticks++;
		worstNanos = Math.max(worstNanos, ns);
		if (dev.orbital.Strike.count() == 0 && FIELDS.values().stream().allMatch(f -> f.live.isEmpty())) {
			summary();
		}
	}

	/**
	 * The count lines (`-Dorbital.debris.count=true`, for measuring both ways), every 2 s while a strike is on or anything flies: the
	 * throws in flight and the falling block entities alive (the most in the window, entities counted every 10 ticks), and every
	 * server tick's length in the window (ms, from the server's own tick times: the tick before this one), for exact percentiles.
	 */
	private static void countTick(MinecraftServer s) {
		long[] times = s.getTickTimesNanos();
		WINDOW_TICKS.add(times[(s.getTickCount() + times.length - 1) % times.length] / 1e6);
		winThrows = Math.max(winThrows, alive());
		if (countTick % 10 == 0) {
			int e = 0;
			for (ServerLevel l : s.getAllLevels()) {
				e += entities(l);
			}
			winEntities = Math.max(winEntities, e);
		}
		if (++countTick % 40 == 0) {
			if (winThrows > 0 || winEntities > 0 || dev.orbital.Strike.count() > 0) {
				StringBuilder b = new StringBuilder();
				for (double t : WINDOW_TICKS) {
					b.append(b.length() == 0 ? "" : ",").append(String.format(java.util.Locale.ROOT, "%.1f", t));
				}
				OrbitalMod.LOGGER.info("orbital debris count: throws {} entities {} strikes {} ticks {}", winThrows, winEntities, dev.orbital.Strike.count(), b);
			}
			WINDOW_TICKS.clear();
			winThrows = 0;
			winEntities = 0;
		}
	}

	private static final ArrayList<Double> WINDOW_TICKS = new ArrayList<>();
	private static int winThrows, winEntities;
	private static long serverTick;
	private static long tickNanos, ticks, worstNanos, countTick;
	/** `-Dorbital.debris.count=true`: the throws alive every 2 s in the log (and the falling block entities: Strike logs them). */
	public static final boolean COUNT_LOG = Boolean.getBoolean("orbital.debris.count");

	private static void tick(Field f) {
		f.placed.clear();
		f.edit = null;
		ArrayList<Throw> ended = new ArrayList<>();
		for (Throw t : f.live) {
			if (t.ended < 0 && t.born != serverTick) {
				step(f, t);
			}
			if (t.ended >= 0) {
				ended.add(t);
			}
		}
		if (f.edit != null) {
			BlockEdits.submit(f.level, f.edit, OWNER);
		}
		send(f);
		if (!ended.isEmpty()) {
			f.live.removeIf(t -> t.ended >= 0);
		}
	}

	/** FallingBlockEntity.tick for one throw (its client half left out: there is no entity). */
	private static void step(Field f, Throw t) {
		ServerLevel level = f.level;
		if (t.state.isAir()) {
			t.ended = END_BROKEN;
			return;
		}
		// (a throw where the land is not loaded waits there, as an entity in a chunk that does not tick does, given up after a while: an
		// entity ticks only in entity-ticking chunks, whose neighbours are always loaded, so nothing it reads ever loads a chunk; a throw
		// flies in any loaded chunk, so it moves on only where the chunks round where it is and where it goes are loaded)
		if (!f.loadedAround(BlockPos.containing(t.x, t.y, t.z))) {
			waitUnloaded(t);
			return;
		}
		Block block = t.state.getBlock();
		double sx = t.x, sy = t.y, sz = t.z, svx = t.vx, svy = t.vy, svz = t.vz;
		boolean sg = t.onGround;
		if (!t.noGravity) {
			t.vy -= 0.04;
		}
		move(f, t);
		BlockPos pos = BlockPos.containing(t.x, t.y, t.z);
		if (!moved || !f.loadedAround(pos)) {
			t.x = sx;
			t.y = sy;
			t.z = sz;
			t.vx = svx;
			t.vy = svy;
			t.vz = svz;
			t.onGround = sg;
			waitUnloaded(t);
			return;
		}
		t.time++;
		boolean concrete = block instanceof ConcretePowderBlock;
		boolean stuckInWater = concrete && f.at(pos).getFluidState().is(FluidTags.WATER);
		double moveSq = t.vx * t.vx + t.vy * t.vy + t.vz * t.vz;
		if (concrete && moveSq > 1.0) {
			BlockHitResult clip = level.clip(new ClipContext(new Vec3(lastX, lastY, lastZ), new Vec3(t.x, t.y, t.z), ClipContext.Block.COLLIDER,
					ClipContext.Fluid.SOURCE_ONLY, f.ghost));
			if (clip.getType() != HitResult.Type.MISS && level.getFluidState(clip.getBlockPos()).is(FluidTags.WATER)) {
				pos = clip.getBlockPos();
				stuckInWater = true;
			}
		}
		if (!t.onGround && !stuckInWater) {
			if (t.time > 100 && (pos.getY() <= level.getMinY() || pos.getY() > level.getMaxY()) || t.time > 600) {
				if (t.dropItem && level.getGameRules().get(GameRules.ENTITY_DROPS)) {
					drop(f, t, block);
				}
				t.ended = END_EXPIRED;
				expired++;
			}
		} else {
			BlockState current = f.at(pos);
			t.vx *= 0.7;
			t.vy *= -0.5;
			t.vz *= 0.7;
			if (!current.is(net.minecraft.world.level.block.Blocks.MOVING_PISTON)) {
				if (!t.cancelDrop) {
					boolean mayReplace = current.canBeReplaced(new DirectionalPlaceContext(level, pos, Direction.DOWN, ItemStack.EMPTY, Direction.UP));
					boolean wouldContinueFalling = FallingBlock.isFree(f.at(pos.below())) && (!concrete || !stuckInWater);
					boolean wouldSurvive = t.state.canSurvive(level, pos) && !wouldContinueFalling;
					if (mayReplace && wouldSurvive) {
						BlockState put = t.state;
						if (put.hasProperty(BlockStateProperties.WATERLOGGED) && f.at(pos).getFluidState().is(Fluids.WATER)) {
							put = put.setValue(BlockStateProperties.WATERLOGGED, true);
						}
						place(f, pos, put);
						t.state = put;
						t.x = pos.getX() + 0.5;
						t.y = pos.getY();
						t.z = pos.getZ() + 0.5;
						t.ended = END_PLACED;
						nPlaced++;
					} else {
						t.ended = END_BROKEN;
						broken++;
						if (t.dropItem && level.getGameRules().get(GameRules.ENTITY_DROPS)) {
							brokenAfterFall(f, t, block, pos);
							drop(f, t, block);
						}
					}
				} else {
					t.ended = END_BROKEN;
					broken++;
					brokenAfterFall(f, t, block, pos);
				}
			}
		}
		t.vx *= 0.98;
		t.vy *= 0.98;
		t.vz *= 0.98;
	}

	private static double lastX, lastY, lastZ;

	private static void waitUnloaded(Throw t) {
		if (++t.waited > UNLOADED_GIVE_UP) {
			t.ended = END_EXPIRED;
			gaveUp++;
		}
	}

	/**
	 * Entity.move for a falling block (no step up, no other entities to hit, as the entity's own `collide`; its CollisionContext the
	 * falling block's, through a stand-in that is never in the world: powder snow holds it, scaffolding does as for a falling block),
	 * then restituteMovementAfterCollisions (a falling block's own bounciness is 0: only a bouncy block under it throws it back up).
	 */
	/** Whether the last `move` moved (false: a chunk the move sweeps is not loaded now, and it waits). */
	private static boolean moved;

	private static void move(Field f, Throw t) {
		moved = false;
		// (every chunk the move sweeps loaded now, and the block round it BlockCollisions reads: the level's collision lookup does not load a chunk, but it waits for one that is
		// being loaded, which the strike's tickets make many of: 6 s ticks until this was checked)
		{
			double x0 = Math.min(t.x, t.x + t.vx) - 2.0, x1 = Math.max(t.x, t.x + t.vx) + 2.0;
			double z0 = Math.min(t.z, t.z + t.vz) - 2.0, z1 = Math.max(t.z, t.z + t.vz) + 2.0;
			for (int cx = Mth.floor(x0) >> 4; cx <= Mth.floor(x1) >> 4; cx++) {
				for (int cz = Mth.floor(z0) >> 4; cz <= Mth.floor(z1) >> 4; cz++) {
					if (f.level.getChunkSource().getChunkNow(cx, cz) == null) {
						return;
					}
				}
			}
		}
		lastX = t.x;
		lastY = t.y;
		lastZ = t.z;
		FallingBlockEntity g = f.ghost;
		g.setPos(t.x, t.y, t.z);
		Vec3 delta = new Vec3(t.vx, t.vy, t.vz);
		AABB box = g.getBoundingBox();
		Vec3 mv = delta.lengthSqr() == 0.0 ? delta : Entity.collideBoundingBox(g, delta, box, f.level, List.of());
		moved = true;
		if (mv.lengthSqr() > 1.0E-7 || delta.lengthSqr() - mv.lengthSqr() < 1.0E-7) {
			t.x += mv.x;
			t.y += mv.y;
			t.z += mv.z;
		}
		boolean xc = !Mth.equal(delta.x, mv.x), zc = !Mth.equal(delta.z, mv.z);
		boolean moved = Math.abs(delta.y) > 0.0;
		boolean vc = delta.y != mv.y;
		if (moved) {
			t.onGround = vc && delta.y < 0.0;
		}
		if (moved && vc || xc || zc) {
			if (xc) {
				t.vx = -t.vx * 0.0;
			}
			if (zc) {
				t.vz = -t.vz * 0.0;
			}
			if (vc) {
				double restitution = 0.0;
				if (delta.y < 0.0) {
					// (the block under it: Entity.getOnPosLegacy, 0.2 below its feet)
					BlockPos on = BlockPos.containing(t.x, t.y - 0.2, t.z);
					BlockState under = f.loaded(on.getX(), on.getZ()) ? f.at(on) : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
					float b = under.getBlock().getBounceRestitution();
					if (b > 0.0f && !(-t.vy <= 0.04) && !under.is(BlockTags.SUPPRESSES_BOUNCE)) {
						restitution = b * 0.8f;
					}
				}
				if (restitution > 0.0) {
					double portion = mv.y / t.vy;
					double comp = portion * (t.noGravity ? 0.0 : 0.04);
					double drag = Mth.lerp(portion, 1.0, 0.98);
					t.vy = (comp - t.vy) * drag * restitution;
				} else {
					t.vy = 0.0;
				}
			}
		}
	}

	/** A block set down where a throw landed: this tick's landing edit, in through BlockEdits at the tick's end. */
	private static void place(Field f, BlockPos pos, BlockState state) {
		if (f.edit == null) {
			f.edit = new Blocks();
			f.edit.landing = 0f; // (in on the tick it lands, whatever waits)
		}
		f.edit.run(pos.getX(), pos.getZ(), pos.getY(), pos.getY(), BlockStateParser.serialize(state));
		f.placed.put(pos.asLong(), state);
	}

	private static void drop(Field f, Throw t, Block block) {
		f.ghost.setPos(t.x, t.y, t.z);
		f.ghost.spawnAtLocation(f.level, block);
	}

	private static void brokenAfterFall(Field f, Throw t, Block block, BlockPos pos) {
		if (block instanceof Fallable fallable) {
			f.ghost.setPos(t.x, t.y, t.z);
			fallable.onBrokenAfterFall(f.level, pos, f.ghost);
		}
	}

	// ---- who is told ----

	/** The players `t` reaches now: those the entity would have been tracked by (horizontally within its range and their view distance). */
	private static boolean inRange(ServerPlayer p, Throw t, int viewBlocks) {
		double dx = p.getX() - t.x, dz = p.getZ() - t.z;
		double r = Math.min(server.getScaledTrackingDistance(TRACK_BLOCKS), Math.min(viewBlocks, Mth.clamp(p.requestedViewDistance(), 2, 32) * 16));
		return dx * dx + dz * dz <= r * r;
	}

	private static void send(Field f) {
		List<ServerPlayer> players = f.level.players();
		if (players.isEmpty()) {
			return;
		}
		int view = server.getPlayerList().getViewDistance() * 16;
		for (ServerPlayer p : players) {
			if (p.hasDisconnected()) {
				continue;
			}
			DebrisNet.Builder b = null;
			for (Throw t : f.live) {
				boolean told = t.told.contains(p);
				if (!told) {
					if (t.ended >= 0 || !inRange(p, t, view)) {
						continue;
					}
					t.told.add(p);
					t.toldAt = t.time;
					if (b == null) {
						b = new DebrisNet.Builder();
					}
					b.add(t.id, t.x, t.y, t.z, t.vx, t.vy, t.vz, Block.getId(t.state), t.time, t.noGravity ? F_NO_GRAVITY : 0);
					continue;
				}
				if (t.ended >= 0) {
					if (b == null) {
						b = new DebrisNet.Builder();
					}
					b.end(t.id, t.x, t.y, t.z, t.ended, t.ended == END_PLACED ? Block.getId(t.state) : 0);
				} else if ((t.time - t.toldAt) % SYNC_TICKS == 0 && t.time != t.toldAt) {
					if (b == null) {
						b = new DebrisNet.Builder();
					}
					b.sync(t.id, t.x, t.y, t.z, t.vx, t.vy, t.vz, t.time);
				}
			}
			if (b != null) {
				for (DebrisNet.Batch batch : b.build()) {
					dev.orbital.platform.Services.PLATFORM.send(p, batch);
				}
			}
		}
	}

	// ---- counts ----

	/** The throws in flight now, every level's (the server game test checks none are left; the perf runs log it). */
	public static int alive() {
		int n = 0;
		for (Field f : FIELDS.values()) {
			n += f.live.size();
		}
		return n;
	}

	/** The falling block entities in a level (what the entities way has alive): for the count log. */
	public static int entities(ServerLevel level) {
		int n = 0;
		for (Entity e : level.getAllEntities()) {
			if (e instanceof FallingBlockEntity) {
				n++;
			}
		}
		return n;
	}

	private static void summary() {
		if (made == 0) {
			return;
		}
		dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital debris: {} throws ({} at once at most): {} placed, {} broken, {} out of time, {} killed, {} given up in unloaded chunks; "
				+ "{} summons left as entities; the flights {} ms in all over {} ticks, {} ms at the most in one", made, peak, nPlaced, broken, expired, killed,
				gaveUp, fellBack, tickNanos / 1_000_000, ticks, String.format("%.2f", worstNanos / 1e6));
		made = nPlaced = broken = expired = killed = gaveUp = fellBack = peak = 0;
		tickNanos = ticks = worstNanos = 0;
	}

	private static final java.util.Set<String> WARNED = new java.util.HashSet<>();

	private static void warnOnce(String key, String msg) {
		if (WARNED.add(key)) {
			OrbitalMod.LOGGER.warn("orbital debris: {}", msg);
		}
	}

	private static String clip(String c) {
		return c.length() > 200 ? c.substring(0, 200) + "..." : c;
	}

	private static Field field(ServerLevel level) {
		return FIELDS.computeIfAbsent(level, Field::new);
	}

	// ---- reading the commands ----

	/**
	 * Where an `execute positioned ... run X` puts the source, and X: the plans' own forms only (`positioned X Y Z`, `positioned over
	 * HEIGHTMAP`), each read by the game's own argument parser (so `positioned 10 0 20` is the middle of its block, as the command
	 * makes it). Null for any other subcommand. (Public for world/StrikeKills, which runs the strikes' kills itself.)
	 */
	public static final class Exec {
		public final CommandSourceStack src;
		public final Vec3 pos;
		public final String rest;

		private Exec(CommandSourceStack src, String rest) {
			this.src = src;
			this.pos = src.getPosition();
			this.rest = rest;
		}

		static Exec resolve(CommandSourceStack src, String cmd) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
			return chain(src, cmd, "summon minecraft:falling_block");
		}

		public static Exec resolveKill(CommandSourceStack src, String cmd) {
			try {
				return chain(src, cmd, "kill ");
			} catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
				return null;
			}
		}

		private static Exec chain(CommandSourceStack src, String cmd, String head) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
			String c = cmd.trim();
			if (c.startsWith("/")) {
				c = c.substring(1);
			}
			if (c.startsWith(head)) {
				return new Exec(src, c.substring(head.length()));
			}
			if (!c.startsWith("execute ")) {
				return null;
			}
			StringReader r = new StringReader(c);
			r.setCursor("execute ".length());
			CommandSourceStack s = src;
			while (r.canRead()) {
				r.skipWhitespace();
				String word = r.readUnquotedString();
				r.skipWhitespace();
				switch (word) {
					case "positioned" -> {
						if (r.getRemaining().startsWith("over ")) {
							r.setCursor(r.getCursor() + 5);
							String name = r.readUnquotedString();
							Heightmap.Types type = null;
							for (Heightmap.Types h : Heightmap.Types.values()) {
								if (h.name().equalsIgnoreCase(name)) {
									type = h;
								}
							}
							if (type == null) {
								return null;
							}
							Vec3 p = s.getPosition();
							int h = s.getLevel().getHeight(type, Mth.floor(p.x), Mth.floor(p.z));
							s = s.withPosition(new Vec3(p.x, h, p.z));
						} else {
							Vec3 p = Vec3Argument.vec3().parse(r).getPosition(s);
							s = s.withPosition(p);
						}
					}
					case "run" -> {
						String rest = r.getRemaining();
						return rest.startsWith(head) ? new Exec(s, rest.substring(head.length())) : null;
					}
					default -> {
						return null;
					}
				}
			}
			return null;
		}
	}

	/** A `kill` selector as far as falling blocks go: whether it takes them, and where. */
	static final class Sel {
		boolean fallingBlocks = true;
		double cx, cy, cz;
		double dMin = Double.NEGATIVE_INFINITY, dMax = Double.POSITIVE_INFINITY;
		boolean hasDistance;
		double[] box;

		static Sel parse(String s, Vec3 at) {
			if (!s.startsWith("@e")) {
				return null;
			}
			Sel sel = new Sel();
			sel.cx = at.x;
			sel.cy = at.y;
			sel.cz = at.z;
			String body = s.substring(2).trim();
			if (body.isEmpty()) {
				return sel;
			}
			if (!body.startsWith("[") || !body.endsWith("]")) {
				return null;
			}
			double[] d = new double[3];
			boolean anyD = false;
			for (String kv : body.substring(1, body.length() - 1).split(",")) {
				String[] p = kv.split("=", 2);
				if (p.length != 2) {
					return null;
				}
				String k = p[0].trim(), v = p[1].trim();
				switch (k) {
					case "type" -> {
						boolean not = v.startsWith("!");
						String id = not ? v.substring(1) : v;
						boolean fb = id.equals("minecraft:falling_block") || id.equals("falling_block");
						if (not == fb) {
							sel.fallingBlocks = false;
						}
					}
					case "tag" -> {
						if (!v.startsWith("!") && !v.isEmpty()) {
							sel.fallingBlocks = false; // (a throw has no tags)
						}
					}
					case "distance" -> {
						sel.hasDistance = true;
						int dots = v.indexOf("..");
						if (dots < 0) {
							sel.dMin = sel.dMax = Double.parseDouble(v);
						} else {
							String lo = v.substring(0, dots), hi = v.substring(dots + 2);
							if (!lo.isEmpty()) {
								sel.dMin = Double.parseDouble(lo);
							}
							if (!hi.isEmpty()) {
								sel.dMax = Double.parseDouble(hi);
							}
						}
					}
					case "x" -> sel.cx = Double.parseDouble(v);
					case "y" -> sel.cy = Double.parseDouble(v);
					case "z" -> sel.cz = Double.parseDouble(v);
					case "dx" -> {
						d[0] = Double.parseDouble(v);
						anyD = true;
					}
					case "dy" -> {
						d[1] = Double.parseDouble(v);
						anyD = true;
					}
					case "dz" -> {
						d[2] = Double.parseDouble(v);
						anyD = true;
					}
					default -> {
						return null;
					}
				}
			}
			if (anyD) {
				// (EntitySelectorParser's box: from the corner to the corner plus d, one more block each way it reaches)
				sel.box = new double[] {sel.cx + Math.min(0, d[0]), sel.cy + Math.min(0, d[1]), sel.cz + Math.min(0, d[2]),
					sel.cx + Math.max(0, d[0]) + 1, sel.cy + Math.max(0, d[1]) + 1, sel.cz + Math.max(0, d[2]) + 1};
			}
			return sel;
		}

		/** Whether a falling block standing at (x, y, z) is taken (its 0.98 box against the box; its feet against the distance). */
		boolean matches(double x, double y, double z) {
			if (box != null && !(x + 0.49 > box[0] && x - 0.49 < box[3] && y + 0.98 > box[1] && y < box[4] && z + 0.49 > box[2] && z - 0.49 < box[5])) {
				return false;
			}
			if (hasDistance) {
				// (MinMaxBounds.Doubles.matchesSqr)
				double dx = x - cx, dy = y - cy, dz = z - cz;
				double sq = dx * dx + dy * dy + dz * dz;
				if (dMin != Double.NEGATIVE_INFINITY && dMin * dMin > sq || dMax != Double.POSITIVE_INFINITY && sq > dMax * dMax) {
					return false;
				}
			}
			return true;
		}
	}
}
