package dev.orbital.client.warp;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.orbital.OrbitalMod;
import dev.orbital.client.OrClient;
import dev.orbital.client.mixin.warp.OrRendererInvoker;
import dev.orbital.orrery.OrCarry;
import dev.orbital.orrery.OrGeo;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;

/**
 * The entities and block entities that stand on an island of the Orrery are drawn moving with it (job D3, 2026-12-11).
 *
 * <p>The islands are the game's own terrain moved per island in the vertex stage (the world warp, {@code shaders/warp/orrery_*.glsl}); entities
 * and block entities are not terrain, so left alone they would hang where the land was. Here each is put through its island's turn and move on the
 * pose it is drawn with ({@link OrCarry}: the very floats the warp's shader reads, the frame's one clock; {@code OrClient.frameOf} hands them in
 * next to the warp's own data), so a cow, a chest, an item frame or a dropped item is where its block is. Every hook (the mixins in {@code mixin/warp}:
 * {@code OrEntityDispatcherMixin}, {@code OrBlockEntityDispatcherMixin}, the two states', the name tag's) starts with the one test {@link #live}, so with the
 * warp off, under a shader pack, with another laser or {@code -Dorbital.orrery.entities=off} nothing here runs.
 *
 * <h2>What is carried, and how</h2>
 * <ul>
 * <li><b>Which island</b> ({@link OrCarry}'s rule): an entity is of the island of the block under its feet (a passenger of its vehicle's; a painting or
 * an item frame of the block it hangs on); a block entity of its own block. Steady: the island an entity was given is kept until its feet are
 * well inside another block's column. The local player while the rider's view is on ({@link OrClient#viewOffset}) is of the island they ride, so the
 * model is where the camera expects it (the camera is moved by the island's carry of their feet; the model is put through the same carry and the
 * camera-relative picture is as it would be on still land).</li>
 * <li><b>Pose</b>: the game submits an entity (and its shadow, flame, name tag, leash, held items: all with the same pose stack) and a block entity
 * through a pose stack that has only a translation; {@code translate(d); rotate(q)} is put on it before the renderer runs
 * ({@code EntityRenderDispatcher.submit}, {@code BlockEntityRenderDispatcher.submit}). So the shadow lies in the island's plane, the fire and held
 * things turn with it, passengers (each carried by the same island's rigid move) stay on their mounts. Name tags are put back facing the camera
 * ({@code OrNameTagMixin}: the island's turn taken off their billboard).</li>
 * <li><b>Culling</b> is where the thing is drawn: an entity's distance test is asked of the camera put back where the island's land lay (a rigid move
 * keeps distances), its frustum test of its box's ball carried to where it is drawn (a ball keeps its shape under any turn); the game's own tests, Sodium's
 * entity culling among them, are skipped for carried entities ({@code EntityRenderDispatcher.shouldRender}). A block entity's distance test likewise
 * ({@code BlockEntityRenderDispatcher.tryExtractRenderState}); which sections it is in is the terrain's own ({@link OrCull}'s rule keeps a section
 * of the disc while an island that takes land from it is in view).</li>
 * <li><b>Light</b> stays as sampled at the real place (the render state is extracted there); the shadow's pieces were found on the real land.</li>
 * </ul>
 *
 * <p><b>Not carried</b>: a leash to a holder on another island or on land that stays (it is drawn from the thing to where the holder lies in the thing's
 * own frame, so it ends where the holder was, not where it is drawn); the block breaking overlay of a block entity and the hitbox and outline debug
 * drawings (they are the game's own, at the real place); a passenger's or a vehicle's {@code getRenderOffset} is kept as the game draws it. The
 * first-person hand is untouched (it is not an entity submit). What stands in the crack between islands (the land that stays), under an island's
 * base, in the middle pit or outside the disc is of none and drawn where it is.
 *
 * <p>Render thread only. Nothing is allocated per entity but what the game's own tests did ({@code AABB}s) and one {@code Vec3} per block entity;
 * {@code -Dorbital.orrery.entities.log=FILE} writes a line per carried thing per frame (for the sweeps and the test). <b>Owner: package D.</b>
 */
public final class OrEntityWarp {
	private OrEntityWarp() {}

	/** {@code -Dorbital.orrery.entities=off}: the old behaviour, nothing carried. */
	public static final boolean SWITCH = !"off".equalsIgnoreCase(System.getProperty("orbital.orrery.entities", "on"));

	/** The one cheap test every hook starts with: an Orrery's warp is on this frame and carries things. */
	public static volatile boolean live;
	/** A hook failed (the game's classes were not as expected, or another mod's hook did something this did not foresee): nothing is carried from here on, so nothing of ours throws in the game's drawing. */
	private static volatile boolean broken;

	private static OrCarry carry;
	private static OrGeo geo;
	private static final Quaternionf Q = new Quaternionf(), QB = new Quaternionf();

	/** The entity {@link #cull} last had to do with, and its island: {@code extractEntity} follows its own {@code shouldRender} at once. */
	private static Entity culled;
	private static int culledIsland = -1;
	/** The entity being submitted is carried: its turn, conjugated, for the name tag. */
	private static boolean submitting;
	private static float nqx, nqy, nqz, nqw = 1.0f;

	// ---- what a frame did (for the report and the log) ---------------------------------------------------------------------------
	private static int carriedEntities, carriedBlocks, culledEntities, shownEntities;
	private static int lastEntities, lastBlocks, lastCulled, lastShown;
	private static long frames, entityFrames;
	/** {@code -Dorbital.orrery.entities.time=true} (measuring): the time the hooks take, nanoseconds, by hook. */
	private static final boolean TIMED = Boolean.getBoolean("orbital.orrery.entities.time");
	private static long cullNs, distNs, carryNs, blockNs, hookFrames;

	// ---- the frame ---------------------------------------------------------------------------------------------------------------

	/**
	 * Each frame the warp is on ({@code OrClient.frameOf}, beside {@code WorldWarp.data}): the data the terrain is drawn with this frame (its 216 floats,
	 * kept) and its clock.
	 */
	public static void frame(OrGeo g, float[] warpData, float at) {
		if (!SWITCH) {
			return;
		}
		try {
			if (carry == null || g != geo) {
				carry = new OrCarry(g.origin, g.seed);
				geo = g;
			}
			lastEntities = carriedEntities;
			lastBlocks = carriedBlocks;
			lastCulled = culledEntities;
			lastShown = shownEntities;
			if (lastEntities + lastBlocks > 0) {
				entityFrames++;
			}
			carriedEntities = carriedBlocks = culledEntities = shownEntities = 0;
			frames++;
			if (TIMED && lastEntities + lastBlocks > 0) {
				hookFrames++;
			}
			carry.frame(warpData, at);
			lastData = warpData;
			if (LOG != null && log == null) {
				openLog();
			}
			live = !broken && carry.ready();
		} catch (Throwable t) {
			fail("the frame's data could not be taken", t);
		}
	}

	/** A hook failed: logged once, and nothing is carried any more (the game draws as it would with the carry off). */
	private static void fail(String what, Throwable t) {
		broken = true;
		live = false;
		culled = null;
		submitting = false;
		WorldWarp.failed("orentity", "the Orrery's entities are not carried with the islands any more (" + what + ")", t);
	}

	/** The warp is off this frame (before the shudder, after the swap): nothing is carried. */
	public static void stop() {
		live = false;
		culled = null;
		submitting = false;
	}

	/** The strike is over: everything forgotten. */
	public static void end() {
		live = false;
		carry = null;
		geo = null;
		culled = null;
		submitting = false;
		closeLog();
	}

	/** Whether to carry now: this frame's warp, with the game's own terrain really warped (not under a shader pack, not after a failure). */
	private static boolean on() {
		return live && WorldWarp.active() && carry != null;
	}

	/** What the last full frame carried (the test's report): entities, block entities, entities culled by where they are drawn, entities shown. */
	public static String describe() {
		String timed = !TIMED || hookFrames == 0 ? "" : String.format(Locale.ROOT, "; hooks a frame (mean over %d frames): cull %.1f us, distance %.1f us, pose %.1f us, block island %.1f us",
				hookFrames, cullNs / 1e3 / hookFrames, distNs / 1e3 / hookFrames, carryNs / 1e3 / hookFrames, blockNs / 1e3 / hookFrames);
		return String.format(Locale.ROOT, "orrery entities: %s; last frame %d entities (%d shown, %d culled), %d block entities; %d frames, %d with something carried%s",
				SWITCH ? (live ? "live" : "idle") : "off", lastEntities, lastShown, lastCulled, lastBlocks, frames, entityFrames, timed);
	}

	// ---- entities ----------------------------------------------------------------------------------------------------------------

	/** The island of entity {@code e} as drawn at partial tick {@code pt}, or -1. */
	private static int islandOf(Entity e, float pt) {
		OrCarry c = carry;
		if (e == Minecraft.getInstance().player) {
			// (the rider: their island, so the model and the camera, which the island's carry of their feet moves, agree)
			int ride = OrClient.rideIsland();
			if (ride >= 0 && OrClient.viewOffset() != null) {
				return ride;
			}
		}
		if (e instanceof BlockAttachedEntity b) {
			BlockPos p = b.getPos();
			int bx = p.getX(), by = p.getY(), bz = p.getZ();
			if (e instanceof HangingEntity h) {
				// (a painting or an item frame hangs on the block behind it)
				bx -= h.getDirection().getStepX();
				by -= h.getDirection().getStepY();
				bz -= h.getDirection().getStepZ();
			}
			return c.ofFixed(e.getId(), e, bx, by, bz);
		}
		Entity root = e.getRootVehicle();
		double x = Mth.lerp((double) pt, root.xOld, root.getX());
		double y = Mth.lerp((double) pt, root.yOld, root.getY());
		double z = Mth.lerp((double) pt, root.zOld, root.getZ());
		return c.ofEntity(root.getId(), root, x, y, z);
	}

	/**
	 * {@code EntityRenderDispatcher.shouldRender}: whether a carried entity is drawn, tested where it is drawn: 1 yes, 0 no; -1 it is not carried and the game's
	 * own test decides. {@code renderer} is the entity's renderer (its culling box and whether culling applies to it are its own).
	 */
	public static int cull(Entity e, EntityRenderer<?, ?> renderer, Frustum culler, double camX, double camY, double camZ, float pt) {
		culled = null;
		if (!on()) {
			return -1;
		}
		long t0 = TIMED ? System.nanoTime() : 0L;
		try {
			return cullOf(e, renderer, culler, camX, camY, camZ, pt);
		} catch (Throwable t) {
			fail("an entity could not be culled", t);
			return -1;
		} finally {
			if (TIMED) {
				cullNs += System.nanoTime() - t0;
			}
		}
	}

	private static int cullOf(Entity e, EntityRenderer<?, ?> renderer, Frustum culler, double camX, double camY, double camZ, float pt) {
		int i = islandOf(e, pt);
		if (i < 0) {
			return -1;
		}
		OrCarry c = carry;
		culled = e;
		culledIsland = i;
		double px = Mth.lerp((double) pt, e.xOld, e.getX()), py = Mth.lerp((double) pt, e.yOld, e.getY()), pz = Mth.lerp((double) pt, e.zOld, e.getZ());
		int cx = (int) Math.floor(px), cy = (int) Math.floor(py - 0.001), cz = (int) Math.floor(pz);
		carriedEntities++;
		// (how far it is: the game asks the camera's distance to where the entity IS; carried, it is drawn a rigid move away, so the same distance is the one
		// from the camera put back where the island's land lay)
		c.unmoved(i, camX, camY, camZ);
		if (!e.shouldRender(c.wx, c.wy, c.wz)) {
			culledEntities++;
			return 0;
		}
		OrRendererInvoker r = (OrRendererInvoker) renderer;
		if (!r.orbital$affectedByCulling(e)) {
			shownEntities++;
			return 1;
		}
		AABB b = r.orbital$boxForCulling(e, pt);
		double half;
		double mx, my, mz;
		if (b.hasNaN() || b.getSize() == 0.0) {
			half = 2.0 * Math.sqrt(3.0);
			mx = e.getX();
			my = e.getY();
			mz = e.getZ();
		} else {
			double sx = b.maxX - b.minX, sy = b.maxY - b.minY, sz = b.maxZ - b.minZ;
			// (the game inflates the box by half a block each way: the ball that holds the box grown so, whichever way the island has turned it)
			half = 0.5 * Math.sqrt(sx * sx + sy * sy + sz * sz) + 0.5 * Math.sqrt(3.0);
			mx = 0.5 * (b.minX + b.maxX);
			my = 0.5 * (b.minY + b.maxY);
			mz = 0.5 * (b.minZ + b.maxZ);
		}
		c.moved(i, mx, my, mz, cx, cy, cz);
		if (culler.isVisible(new AABB(c.wx - half, c.wy - half, c.wz - half, c.wx + half, c.wy + half, c.wz + half))) {
			shownEntities++;
			return 1;
		}
		if (e instanceof Leashable l && l.getLeashHolder() != null) {
			// (a leash's far end is somewhere else: kept drawn while within range)
			shownEntities++;
			return 1;
		}
		culledEntities++;
		return 0;
	}

	/**
	 * {@code EntityRenderDispatcher.distanceToSqr}: how far a carried entity is from the camera as it is drawn (the entity being extracted, which {@link #cull} has
	 * just judged), by the camera put back where the island's land lay; -1 for any other.
	 */
	public static double distanceToSqr(Entity e, Vec3 camera) {
		if (e != culled || !on()) {
			return -1.0;
		}
		long t0 = TIMED ? System.nanoTime() : 0L;
		try {
			OrCarry c = carry;
			c.unmoved(culledIsland, camera.x, camera.y, camera.z);
			return e.distanceToSqr(c.wx, c.wy, c.wz);
		} catch (Throwable t) {
			fail("an entity's distance could not be told", t);
			return -1.0;
		} finally {
			if (TIMED) {
				distNs += System.nanoTime() - t0;
			}
		}
	}

	/** {@code EntityRenderDispatcher.extractEntity}: the render state made for {@code e}, which {@link #cull} has just judged, is told its island. */
	public static void tag(EntityRenderState state, Entity e) {
		try {
			if (state instanceof OrCarried s && e == culled) {
				s.orbital$island(culledIsland);
			}
		} catch (Throwable t) {
			fail("a render state could not be told its island", t);
		}
	}

	/**
	 * {@code EntityRenderDispatcher.submit}, just before the renderer runs (the pose stack has the entity's place on it): the island's move and turn put on it,
	 * about the entity's own origin, which {@code off} (the renderer's offset, a passenger's) leaves as the game has it. Returns whether the pose was changed.
	 */
	public static boolean carry(PoseStack ps, EntityRenderState state, Vec3 off) {
		submitting = false;
		if (!(state instanceof OrCarried s) || s.orbital$island() < 0 || !on()) {
			return false;
		}
		long t0 = TIMED ? System.nanoTime() : 0L;
		try {
			return carryOf(ps, state, off, s.orbital$island());
		} catch (Throwable t) {
			fail("an entity's pose could not be set", t);
			return false;
		} finally {
			if (TIMED) {
				carryNs += System.nanoTime() - t0;
			}
		}
	}

	private static boolean carryOf(PoseStack ps, EntityRenderState state, Vec3 off, int i) {
		OrCarry c = carry;
		double x = state.x, y = state.y, z = state.z;
		boolean moves = c.pose(i, x, y, z, (int) Math.floor(x), (int) Math.floor(y - 0.001), (int) Math.floor(z));
		if (log != null) {
			logLine(state, i, x, y, z);
		}
		if (!moves) {
			return false;
		}
		boolean o = off.x != 0.0 || off.y != 0.0 || off.z != 0.0;
		if (o) {
			ps.translate(-off.x, -off.y, -off.z);
		}
		ps.translate((double) c.tx, (double) c.ty, (double) c.tz);
		ps.rotate(Q.set(c.qx, c.qy, c.qz, c.qw));
		if (o) {
			ps.translate(off.x, off.y, off.z);
		}
		nqx = -c.qx;
		nqy = -c.qy;
		nqz = -c.qz;
		nqw = c.qw;
		submitting = true;
		return true;
	}

	/** {@code EntityRenderDispatcher.submit} done: the entity is no longer the one being carried. */
	public static void carried() {
		submitting = false;
	}

	/**
	 * A name tag's billboard turn ({@code SubmitNodeCollection.submitNameTag}'s {@code poseStack.rotate(camera.orientation)}), for an entity being carried: the
	 * island's turn taken off it, so the tag still faces the camera (its place, the entity's head, is carried as the rest of it).
	 */
	public static Quaternionfc billboard(Quaternionfc orientation) {
		try {
			return submitting ? QB.set(nqx, nqy, nqz, nqw).mul(orientation) : orientation;
		} catch (Throwable t) {
			fail("a name tag could not be turned", t);
			return orientation;
		}
	}

	// ---- block entities ----------------------------------------------------------------------------------------------------------

	/** The island of the block entity at {@code p} (the block's own), or -1. */
	public static int islandOfBlock(BlockPos p) {
		if (!on()) {
			return -1;
		}
		long t0 = TIMED ? System.nanoTime() : 0L;
		try {
			return carry.ofBlock(p.getX(), p.getY(), p.getZ());
		} catch (Throwable t) {
			fail("a block entity's island could not be told", t);
			return -1;
		} finally {
			if (TIMED) {
				blockNs += System.nanoTime() - t0;
			}
		}
	}

	/** The camera put back where island {@code i}'s land lay, for a block entity's distance test (a rigid move keeps distances). */
	public static Vec3 cameraFor(int i, Vec3 camera) {
		try {
			carry.unmoved(i, camera.x, camera.y, camera.z);
			carriedBlocks++;
			return new Vec3(carry.wx, carry.wy, carry.wz);
		} catch (Throwable t) {
			fail("a block entity's distance could not be told", t);
			return camera;
		}
	}

	/** {@code BlockEntityRenderDispatcher.submit}, the pose stack at the block's corner: the island's move and turn put on it. */
	public static void carryBlock(PoseStack ps, BlockPos p, int island) {
		if (island < 0 || !on()) {
			return;
		}
		try {
			OrCarry c = carry;
			boolean moves = c.pose(island, p.getX(), p.getY(), p.getZ(), p.getX(), p.getY(), p.getZ());
			if (log != null) {
				logBlock(p, island);
			}
			if (moves) {
				ps.translate((double) c.tx, (double) c.ty, (double) c.tz);
				ps.rotate(Q.set(c.qx, c.qy, c.qz, c.qw));
			}
		} catch (Throwable t) {
			fail("a block entity's pose could not be set", t);
		}
	}

	// ---- measuring ---------------------------------------------------------------------------------------------------------------

	private static final String LOG = System.getProperty("orbital.orrery.entities.log");
	private static PrintWriter log;
	private static boolean logTried;
	/** The data this frame was handed, to say whether the warp holds the very same floats (the log's {@code sameData}). */
	private static float[] lastData;

	private static void openLog() {
		if (LOG == null || logTried) {
			return;
		}
		logTried = true;
		try {
			PrintWriter w = new PrintWriter(Files.newBufferedWriter(Path.of(LOG)));
			w.println("kind,frame,clock,paramsClock,sameData,id,island,px,py,pz,tx,ty,tz,qx,qy,qz,qw,geoErr,geoErrUp,camx,camy,camz");
			log = w;
		} catch (IOException e) {
			OrbitalMod.LOGGER.warn("orbital: the Orrery's entity log {} could not be opened: {}", LOG, e.toString());
		}
	}

	private static void closeLog() {
		PrintWriter w = log;
		log = null;
		if (w != null) {
			w.close();
		}
		logTried = false;
	}

	/**
	 * One line for a carried thing: its pose, and how far it is from where OrGeo's own pose of the same island (an independent path to the same numbers: no
	 * packed data) puts it, for the thing's place and for a point a block over it turned by the carry's turn; and whether the clock and the data are the
	 * ones the terrain is drawn with this frame.
	 */
	private static void logCommon(String kind, int island, double x, double y, double z, String tag) {
		OrCarry c = carry;
		OrGeo g = geo;
		PrintWriter w = log;
		if (c == null || g == null || w == null) {
			return;
		}
		float t = c.clock();
		float[] rel = g.rel(new double[] {x, y, z});
		float[] a = g.apply(island, t, rel);
		float[] up = g.apply(island, t, new float[] {rel[0], rel[1] + 1.0f, rel[2]});
		float[] r = dev.orbital.orrery.OrCut.qrot(c.qx, c.qy, c.qz, c.qw, 0.0f, 1.0f, 0.0f);
		double dx = rel[0] + c.tx - a[0], dy = rel[1] + c.ty - a[1], dz = rel[2] + c.tz - a[2];
		double ux = rel[0] + c.tx + r[0] - up[0], uy = rel[1] + c.ty + r[1] - up[1], uz = rel[2] + c.tz + r[2] - up[2];
		boolean same = java.util.Arrays.equals(lastData, WorldWarp.data());
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		w.println(String.format(Locale.ROOT, "%s,%d,%.5f,%.5f,%b,%s,%d,%.4f,%.4f,%.4f,%.5f,%.5f,%.5f,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%.4f,%.4f,%.4f", kind, c.frameNo(), t,
				WorldWarp.paramsClock(), same, tag, island, x, y, z, c.tx, c.ty, c.tz, c.qx, c.qy, c.qz, c.qw, Math.sqrt(dx * dx + dy * dy + dz * dz),
				Math.sqrt(ux * ux + uy * uy + uz * uz), cam.x, cam.y, cam.z));
	}

	private static void logLine(EntityRenderState s, int island, double x, double y, double z) {
		logCommon("entity", island, x, y, z, String.valueOf(s.entityType).replace(',', '_'));
	}

	private static void logBlock(BlockPos p, int island) {
		logCommon("block", island, p.getX(), p.getY(), p.getZ(), p.getX() + "_" + p.getY() + "_" + p.getZ());
	}
}
