package dev.orbital.client.warp;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.culling.Frustum;

/**
 * What the warp does to the game's own terrain besides its shaders: the culling it leaves out (mixin/warp/CameraMixin and
 * OcclusionGraphMixin) and the meshes the hold keeps waiting (mixin/warp/SectionHoldMixin).
 */
public final class WarpGame {
	private WarpGame() {}

	// ---- culling ---------------------------------------------------------------------------------------------------------------

	/** FoldCull's bound changed: the game's frustum culling is done again next frame (OcclusionGraphMixin). */
	private static volatile boolean recullAsked;

	/** Render thread: the game's sections are frustum-culled again at the next frame (the warp's bound changed). */
	static void recull() {
		recullAsked = true;
	}

	/** Whether a recull was asked since last called (OcclusionGraphMixin, render thread). */
	public static boolean takeRecull() {
		boolean r = recullAsked;
		recullAsked = false;
		return r;
	}

	/**
	 * Whether to frustum-cull the game's sections as Sodium's are under a warp (SodiumViewportMixin's rules), rather than not at all:
	 * `-Dorbital.warp.gamecull=off` (or `mcctl warpcull game off`) draws every section the graph reaches, as before 2026-12-03.
	 */
	public static volatile boolean gameCull = !"off".equals(System.getProperty("orbital.warp.gamecull"));

	/**
	 * The game's octree asks a branch's box (Octree$Branch, mixin/warp/OctreeBranchMixin): -2 inside, -1 partly (its children asked),
	 * 0 and up outside. While the warp is on, as Sodium's (SodiumViewportMixin): with FoldCull's bound the box grown by how far the warp
	 * can move its land (no bound there: partly); else a box the warp may move land in (WarpCull) is never outside, and with no zone known
	 * everything is inside. The picture is the same: what is culled lies off the screen wherever the warp puts it.
	 */
	public static int cubeInFrustum(Frustum f, net.minecraft.world.level.levelgen.structure.BoundingBox b) {
		if (!WorldWarp.active() || !gameCull) {
			return WorldWarp.active() ? -2 : f.cubeInFrustum(b);
		}
		double x0 = b.minX(), y0 = b.minY(), z0 = b.minZ(), x1 = b.maxX() + 1.0, y1 = b.maxY() + 1.0, z1 = b.maxZ() + 1.0;
		if (FoldCull.bounded()) {
			double h = FoldCull.padH(x0, z0, x1, z1), v = FoldCull.padV(x0, z0, x1, z1, y1);
			if (!(h < 1.0e6) || !(v < 1.0e6)) {
				return -1;
			}
			return f.cubeInFrustum(new net.minecraft.world.level.levelgen.structure.BoundingBox((int) Math.floor(x0 - h), (int) Math.floor(y0 - v),
					(int) Math.floor(z0 - h), (int) Math.ceil(x1 + h), (int) Math.ceil(y1 + v), (int) Math.ceil(z1 + h)));
		}
		if (!WarpCull.zoned()) {
			return -2;
		}
		int r = f.cubeInFrustum(b);
		return r != -2 && WarpCull.mayMove(x0, z0, x1, z1) && shows(f, x0, y0, z0, x1, y1, z1) ? -1 : r;
	}

	/**
	 * A box the zone touches (WarpCull.mayMove): drawn whatever the frustum says, unless the laser has a finer rule (the Orrery's: an
	 * island that takes its land is in view), which then decides; the frustum's own answer by where the box is decides when it leaves it out.
	 */
	private static boolean shows(Frustum f, double x0, double y0, double z0, double x1, double y1, double z1) {
		if (!WarpCull.hasFiner()) {
			return true;
		}
		return WarpCull.mayShow(x0, y0, z0, x1, y1, z1, (x, y, z, r) -> {
			double rr = r + OrCull.SLACK;
			return f.isVisible(new net.minecraft.world.phys.AABB(x - rr, y - rr, z - rr, x + rr, y + rr, z + rr));
		});
	}

	/** The game's octree asks a section's box (Octree$Leaf, mixin/warp/OctreeLeafMixin): visible or not, by the same rules. */
	public static boolean isVisible(Frustum f, net.minecraft.world.phys.AABB a) {
		if (!WorldWarp.active() || !gameCull) {
			return WorldWarp.active() || f.isVisible(a);
		}
		if (FoldCull.bounded()) {
			double h = FoldCull.padH(a.minX, a.minZ, a.maxX, a.maxZ), v = FoldCull.padV(a.minX, a.minZ, a.maxX, a.maxZ, a.maxY);
			return !(h < 1.0e6) || !(v < 1.0e6) || f.isVisible(a.inflate(h, v, h));
		}
		return !WarpCull.zoned() || (WarpCull.mayMove(a.minX, a.minZ, a.maxX, a.maxZ) && shows(f, a.minX, a.minY, a.minZ, a.maxX, a.maxY, a.maxZ)) || f.isVisible(a);
	}

	/** The warp turned on or off: the game works out again which sections it draws. */
	static void cullingChanged() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.levelRenderer != null) {
			mc.levelRenderer.sectionOcclusionGraph().invalidate();
		}
	}

	// ---- the hold ------------------------------------------------------------------------------------------------------------------

	private record Pending(HeldSection section, SectionMesh mesh, int x, int z, long bytes) {}

	private static final Map<HeldSection, Pending> PENDING = new IdentityHashMap<>();
	private static final AtomicLong BYTES = new AtomicLong();
	/** Meshes the game's own sections have taken (every `setSectionMesh`), for measuring the bare game's remeshing (`mcctl meshes`). */
	private static final AtomicLong MESHES = new AtomicLong();

	/** How many sections have a mesh waiting for the hold, and their bytes (for the tests' record). */
	static int waitingSections() {
		synchronized (PENDING) {
			return PENDING.size();
		}
	}

	static long waitingBytes() {
		return BYTES.get();
	}

	/** The meshes taken since the last call (and forgets them). */
	public static long meshesTaken() {
		return MESHES.getAndSet(0);
	}

	/** True while a held change is being shown (the section's own code then lets it through). */
	private static final ThreadLocal<Boolean> APPLYING = ThreadLocal.withInitial(() -> false);

	/**
	 * A section is about to take `mesh`: keeps it waiting instead if the hold is on there, and says so (true: the section keeps
	 * its old mesh). `x`, `z` are the section's low corner. Any thread.
	 */
	public static boolean defer(HeldSection section, int x, int z, SectionMesh mesh) {
		MESHES.incrementAndGet();
		if (APPLYING.get() || !WorldHold.holds(x, z)) {
			return false;
		}
		long bytes = estimate(mesh);
		Pending old;
		synchronized (PENDING) {
			// (checked again under the lock release() takes its list under: a hold that ends now leaves nothing behind)
			if (!WorldHold.holds(x, z)) {
				return false;
			}
			old = PENDING.put(section, new Pending(section, mesh, x, z, bytes));
		}
		long total = BYTES.addAndGet(bytes - (old == null ? 0 : old.bytes));
		if (old != null && old.mesh != mesh) {
			// (a newer mesh for the same section: the one that waited is never shown)
			section.orbital$free(old.mesh);
		}
		WorldHold.waiting(total);
		if (total > WorldHold.MEMORY) {
			WorldHold.overflowed();
		}
		return true;
	}

	/** The section is reset (its place is given to another): what waited for it is freed. */
	public static void forget(HeldSection section) {
		Pending p;
		synchronized (PENDING) {
			p = PENDING.remove(section);
		}
		if (p != null) {
			BYTES.addAndGet(-p.bytes);
			section.orbital$free(p.mesh);
		}
	}

	/** The vertices a mesh's layers hold: four a quad, six indices a quad. */
	private static long estimate(SectionMesh mesh) {
		long bytes = 0;
		for (ChunkSectionLayer layer : ChunkSectionLayer.values()) {
			SectionMesh.SectionDraw draw = mesh.getSectionDraw(layer);
			if (draw != null) {
				bytes += (long) draw.indexCount() / 6 * 4 * layer.vertexFormat().getVertexSize();
			}
		}
		return bytes;
	}

	// ---- sections the held land left empty ----------------------------------------------------------------------------------------

	/**
	 * Sections the world says are empty now while the hold is on them (by section node). The game's section graph leaves an empty
	 * section out of what it draws whatever mesh it holds (SectionOcclusionGraph's emptySections), so land the hold keeps showing
	 * over sections its new land has emptied (the Earthquake's blocks of the low side, whose places are canyon at rest) was not drawn,
	 * and the sky showed through: the graph is told of them only once the hold lets go of them (mixin/warp/OcclusionGraphMixin).
	 */
	private static final it.unimi.dsi.fastutil.longs.LongOpenHashSet EMPTY_WAITING = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();

	/** The sections of `added` (newly empty) the hold is on, kept back: what is left goes to the graph. Render thread. */
	public static it.unimi.dsi.fastutil.longs.LongOpenHashSet emptied(it.unimi.dsi.fastutil.longs.LongOpenHashSet added) {
		if (added.isEmpty() || APPLYING.get()) {
			return added;
		}
		it.unimi.dsi.fastutil.longs.LongOpenHashSet pass = null;
		synchronized (EMPTY_WAITING) {
			for (it.unimi.dsi.fastutil.longs.LongIterator it = added.iterator(); it.hasNext();) {
				long n = it.nextLong();
				if (WorldHold.holds(net.minecraft.core.SectionPos.x(n) << 4, net.minecraft.core.SectionPos.z(n) << 4)) {
					if (pass == null) {
						pass = new it.unimi.dsi.fastutil.longs.LongOpenHashSet(added);
					}
					pass.remove(n);
					EMPTY_WAITING.add(n);
				}
			}
		}
		return pass == null ? added : pass;
	}

	/** Sections that are not empty any more (`removed`): none of them waits to be told empty. Render thread. */
	public static void filled(it.unimi.dsi.fastutil.longs.LongOpenHashSet removed) {
		if (removed.isEmpty()) {
			return;
		}
		synchronized (EMPTY_WAITING) {
			if (!EMPTY_WAITING.isEmpty()) {
				EMPTY_WAITING.removeAll(removed);
			}
		}
	}

	/** The hold's state, for `mcctl graph`: on or not, the meshes and emptied sections that wait. */
	public static String describeHold() {
		int pending, empty;
		synchronized (PENDING) {
			pending = PENDING.size();
		}
		synchronized (EMPTY_WAITING) {
			empty = EMPTY_WAITING.size();
		}
		return "hold " + (WorldHold.on() ? "on" : "off") + " pending " + pending + " emptyWaiting " + empty;
	}

	/** The graph told of the emptied sections the hold has let go of. */
	private static void releaseEmpty() {
		it.unimi.dsi.fastutil.longs.LongOpenHashSet go = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
		synchronized (EMPTY_WAITING) {
			for (it.unimi.dsi.fastutil.longs.LongIterator it = EMPTY_WAITING.iterator(); it.hasNext();) {
				long n = it.nextLong();
				if (!WorldHold.holds(net.minecraft.core.SectionPos.x(n) << 4, net.minecraft.core.SectionPos.z(n) << 4)) {
					go.add(n);
					it.remove();
				}
			}
		}
		Minecraft mc = Minecraft.getInstance();
		if (!go.isEmpty() && mc.levelRenderer != null) {
			APPLYING.set(true);
			try {
				mc.levelRenderer.sectionOcclusionGraph().updateEmptySections(go, new it.unimi.dsi.fastutil.longs.LongOpenHashSet());
			} finally {
				APPLYING.set(false);
			}
		}
	}

	/** Shows what waited and is not held now, all at once (on the calling thread, the render thread). */
	static void release() {
		releaseEmpty();
		List<Pending> show = new ArrayList<>();
		synchronized (PENDING) {
			for (Pending p : PENDING.values()) {
				if (!WorldHold.holds(p.x, p.z)) {
					show.add(p);
				}
			}
			for (Pending p : show) {
				PENDING.remove(p.section);
			}
		}
		APPLYING.set(true);
		try {
			for (Pending p : show) {
				BYTES.addAndGet(-p.bytes);
				p.section.orbital$apply(p.mesh);
			}
		} finally {
			APPLYING.set(false);
		}
	}

	/** The sections are gone: what waited goes with them. */
	static void drop() {
		synchronized (PENDING) {
			PENDING.clear();
		}
		synchronized (EMPTY_WAITING) {
			EMPTY_WAITING.clear();
		}
		BYTES.set(0);
	}
}
