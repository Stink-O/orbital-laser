package dev.orbital.client.debris;

import dev.orbital.client.platform.ClientPlatform;
import dev.orbital.client.platform.ClientEvents;
import dev.orbital.debris.Debris;
import dev.orbital.debris.DebrisNet;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The client half of the instanced debris (dev.orbital.debris.Debris): the throws the server tells this player of, flown here each
 * client tick as a falling block entity's client half flies (gravity, the move against the client's blocks, drag), the server's
 * motion taken every second and its end taken as it comes. A throw that landed stays where it was set down until the block is there
 * in the client's world (the chunk the landing edit changed arrives a little later), as the entity's renderer hides it once the block
 * under it is its own. Each tick hands DebrisRender every throw: two positions (last tick, this one), its model, tint and light.
 */
public final class DebrisClient {
	private DebrisClient() {}

	/** How long a landed throw waits for its block before it goes anyway (ticks), and how long one with no word from the server lives. */
	private static final int HOLD_TICKS = 200;
	private static final int LIFE_TICKS = 600 + 100;

	static final class Inst {
		final int id;
		BlockState state;
		double x, y, z, px, py, pz;
		double vx, vy, vz;
		int time;
		boolean noGravity;
		/** The server's end (Debris.END_*), or -1 while it flies. */
		int ended = -1;
		int hold;
		boolean hidden;
		final BlockPos seed;
		int model;
		int tint = 0xFFFFFF;
		int light0, light1;
		int age;

		Inst(int id, BlockState state, double x, double y, double z) {
			this.id = id;
			this.state = state;
			this.x = this.px = x;
			this.y = this.py = y;
			this.z = this.pz = z;
			this.seed = BlockPos.containing(x, y, z);
		}
	}

	static final ArrayList<Inst> LIVE = new ArrayList<>();
	private static final Int2ObjectOpenHashMap<Inst> BY_ID = new Int2ObjectOpenHashMap<>();
	private static FallingBlockEntity ghost;
	private static ClientLevel ghostLevel;
	/** Moves on each client tick that changed what is drawn (DebrisRender uploads again). */
	static int version;

	public static void init() {
		ClientPlatform.CLIENT.receive(DebrisNet.Batch.TYPE, payload -> receive(payload));
		ClientEvents.TICK_END.register(DebrisClient::tick);
		ClientEvents.DISCONNECT.register(mc -> clear());
	}

	static void clear() {
		LIVE.clear();
		BY_ID.clear();
		ghost = null;
		ghostLevel = null;
		version++;
	}

	/** How many throws this client is flying now. */
	public static int count() {
		return LIVE.size();
	}

	private static void receive(DebrisNet.Batch b) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			return;
		}
		if (DebrisModels.stale()) {
			for (Inst i : LIVE) {
				i.model = DebrisModels.of(i.state, i.seed);
			}
		}
		for (int k = 0; k < b.addId().length; k++) {
			BlockState state = Block.stateById(b.addState()[k]);
			Inst i = new Inst(b.addId()[k], state, b.addPos()[3 * k], b.addPos()[3 * k + 1], b.addPos()[3 * k + 2]);
			i.vx = b.addVel()[3 * k];
			i.vy = b.addVel()[3 * k + 1];
			i.vz = b.addVel()[3 * k + 2];
			i.time = b.addTime()[k];
			i.noGravity = (b.addFlags()[k] & Debris.F_NO_GRAVITY) != 0;
			i.model = DebrisModels.of(state, i.seed);
			i.tint = tint(mc.level, state, i.seed);
			light(mc.level, i);
			Inst old = BY_ID.put(i.id, i);
			if (old != null) {
				LIVE.remove(old);
			}
			LIVE.add(i);
		}
		for (int k = 0; k < b.syncId().length; k++) {
			Inst i = BY_ID.get(b.syncId()[k]);
			if (i == null || i.ended >= 0) {
				continue;
			}
			// (the server's position and motion, as an entity's update every second; the drawn path runs on from where it was)
			i.x = b.syncPos()[3 * k];
			i.y = b.syncPos()[3 * k + 1];
			i.z = b.syncPos()[3 * k + 2];
			i.vx = b.syncVel()[3 * k];
			i.vy = b.syncVel()[3 * k + 1];
			i.vz = b.syncVel()[3 * k + 2];
			i.time = b.syncTime()[k];
		}
		for (int k = 0; k < b.endId().length; k++) {
			Inst i = BY_ID.get(b.endId()[k]);
			if (i == null) {
				continue;
			}
			i.ended = b.endKind()[k];
			if (i.ended == Debris.END_PLACED) {
				// (set down where the server put it, until the block shows)
				i.px = i.x;
				i.py = i.y;
				i.pz = i.z;
				i.x = b.endPos()[3 * k];
				i.y = b.endPos()[3 * k + 1];
				i.z = b.endPos()[3 * k + 2];
				i.vx = i.vy = i.vz = 0;
				i.state = Block.stateById(b.endState()[k]);
			} else {
				BY_ID.remove(i.id);
				LIVE.remove(i);
			}
		}
		version++;
	}

	private static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		if (LIVE.isEmpty()) {
			return;
		}
		if (level == null) {
			clear();
			return;
		}
		if (mc.isPaused() || !level.tickRateManager().runsNormally()) {
			return;
		}
		if (ghostLevel != level) {
			ghost = new FallingBlockEntity(EntityTypes.FALLING_BLOCK, level);
			ghostLevel = level;
		}
		for (int k = LIVE.size() - 1; k >= 0; k--) {
			Inst i = LIVE.get(k);
			i.px = i.x;
			i.py = i.y;
			i.pz = i.z;
			i.age++;
			if (i.ended == Debris.END_PLACED) {
				BlockPos at = BlockPos.containing(i.x, i.y, i.z);
				if (level.getBlockState(at).getBlock() == i.state.getBlock() || ++i.hold > HOLD_TICKS) {
					LIVE.remove(k);
					BY_ID.remove(i.id);
					continue;
				}
			} else {
				fly(level, i);
				if (i.age > LIFE_TICKS) {
					LIVE.remove(k);
					BY_ID.remove(i.id);
					continue;
				}
			}
			// (as FallingBlockRenderer: not drawn while the block where it is is its own, the moment it has landed)
			i.hidden = i.ended != Debris.END_PLACED && level.getBlockState(BlockPos.containing(i.x, i.y, i.z)) == i.state;
			light(level, i);
			if (i.age % 20 == 0) {
				i.tint = tint(level, i.state, BlockPos.containing(i.x, i.y, i.z));
			}
		}
		version++;
	}

	/** FallingBlockEntity.tick's client half: gravity, the move, drag (the landing is the server's). */
	private static void fly(ClientLevel level, Inst i) {
		if (level.getChunkSource().getChunkNow(Mth.floor(i.x) >> 4, Mth.floor(i.z) >> 4) == null) {
			return; // (not loaded here: it waits, as an entity there would not tick)
		}
		i.time++;
		if (!i.noGravity) {
			i.vy -= 0.04;
		}
		ghost.setPos(i.x, i.y, i.z);
		Vec3 d = new Vec3(i.vx, i.vy, i.vz);
		Vec3 mv = d.lengthSqr() == 0.0 ? d : Entity.collideBoundingBox(ghost, d, ghost.getBoundingBox(), level, List.of());
		i.x += mv.x;
		i.y += mv.y;
		i.z += mv.z;
		if (!Mth.equal(d.x, mv.x)) {
			i.vx = 0;
		}
		if (!Mth.equal(d.z, mv.z)) {
			i.vz = 0;
		}
		if (d.y != mv.y) {
			i.vy = 0;
		}
		i.vx *= 0.98;
		i.vy *= 0.98;
		i.vz *= 0.98;
	}

	/** Its light on each side and in its own place (LightCoordsUtil, the moving block's flat light), 8 bits a slot: block | sky << 4. */
	private static void light(ClientLevel level, Inst i) {
		BlockPos at = BlockPos.containing(i.x, i.y + 0.98, i.z);
		int a = 0, b = 0;
		for (int s = 0; s <= DebrisModels.SLOT_SELF; s++) {
			BlockPos p = s < 6 ? at.relative(Direction.from3DDataValue(s)) : at;
			int c = LightCoordsUtil.getLightCoords(LightCoordsUtil.BrightnessGetter.DEFAULT, level, i.state, p);
			int v = LightCoordsUtil.block(c) | LightCoordsUtil.sky(c) << 4;
			if (s < 4) {
				a |= v << (s * 8);
			} else {
				b |= v << ((s - 4) * 8);
			}
		}
		i.light0 = a;
		i.light1 = b;
	}

	/** Tint index 0's colour where it is (the moving block's: its biome's grass or foliage), white for a block with none. */
	private static int tint(ClientLevel level, BlockState state, BlockPos pos) {
		BlockTintSource src = Minecraft.getInstance().getBlockColors().getTintSource(state, 0);
		return src == null ? 0xFFFFFF : src.colorInWorld(state, level, pos) & 0xFFFFFF;
	}
}
