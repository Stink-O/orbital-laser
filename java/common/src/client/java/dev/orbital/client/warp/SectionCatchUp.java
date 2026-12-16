package dev.orbital.client.warp;

import dev.orbital.client.StrikeShader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.SectionUpdateTracker;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;

/**
 * The land a strike has changed, meshed again where the game would not (the game's own terrain renderer; Sodium meshes what it
 * has changed itself).
 *
 * <p>The game builds a changed section's mesh again only once the section is <em>drawn</em>: in the view frustum and reached by
 * the occlusion graph (LevelExtractor.extract takes the dirty ones of `visibleSections` only). A strike that changes thousands
 * of sections round the player (the World Eater's holes: a pass over the box round one measured 650 to 1,100 meshes of the land as it
 * was, 160 blocks round the player, 25 s after it, 2026-12-14) leaves every one that is out of view holding the old land until it
 * comes into view: it is drawn as it was for the frames its new mesh takes (old rock where the hole is, nothing where the wall is)
 * and, held as it was, it decides what the graph reaches through it (a section the land has opened but whose mesh is still the
 * rock's shuts the way). Flying through such a hole the player meets that at the edge of the view all the time, a few frames at
 * a section: terrain that flickers in and out, a wall that is not there until it is looked at.
 *
 * <p>So, for a while after a strike (from {@link StrikeShader#lastActiveNs}), a few of the sections that are in the graph, hold a mesh
 * and wait to be built again are built each frame whether in view or not: the game's own compile (`compileAsync` of a region taken
 * as its extractor does), nearest the camera first as the game's queue orders it, and they are not dirty after. Nothing else is
 * touched: before a strike, long after one, with no world, or with Sodium (no game view area) it does nothing, and a section the
 * graph does not reach is left to the game (it is built when the graph gets there).
 */
public final class SectionCatchUp {
	private SectionCatchUp() {}

	/** How long after the last strike it works (ns): the strike's land is still coming and the player has not been through it. */
	private static final long WINDOW_NS = 600_000_000_000L;
	/** The sections it looks over round the camera, in sections each way, and how many it asks the game to build in a frame. */
	private static final int RADIUS = 12;
	private static final int PER_FRAME = 24;
	/** It asks for no more while this many builds wait in the game's queue. */
	private static final int MAX_QUEUE = 96;
	/** The tracker's private field (cached; null when the game has no such field and it keeps off). */
	private static java.lang.reflect.Field trackerField;
	private static boolean noTracker;
	/** Sodium builds and draws its own sections (the game's view area stays unused): the catch-up is the game's renderer's. */
	private static Boolean sodium;
	/** The row of the sweep (a column of sections a frame, so a whole look over the square takes 2 * RADIUS + 1 frames). */
	private static int row;
	private static long built;
	/** `mcctl terrain catchup on|off` (test only): for measuring with and without. */
	private static volatile boolean enabled = true;

	public static void setEnabled(boolean on) {
		enabled = on;
	}

	/** What it has asked the game to build since the game began, for `mcctl graph`. */
	public static long built() {
		return built;
	}

	/** Once a frame, on the render thread before the level is drawn (StrikeShader.frameStart). */
	public static void frame() {
		long last = StrikeShader.lastActiveNs();
		if (!enabled || last == 0L || System.nanoTime() - last > WINDOW_NS || noTracker) {
			return;
		}
		if (sodium == null) {
			sodium = dev.orbital.platform.Services.PLATFORM.isModLoaded("sodium");
		}
		if (sodium || StrikeShader.anyActive()) {
			return; // (a strike under way is still changing the land: what it dirties now is dirtied again; the catch-up starts as it ends)
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null || mc.levelRenderer == null) {
			return;
		}
		var lr = mc.levelRenderer;
		var va = lr.viewArea();
		var dispatcher = lr.sectionRenderDispatcher();
		if (va == null || dispatcher == null || dispatcher.getCompileQueueSize() > MAX_QUEUE) {
			return; // (the game's own builds first: it is not given more while its queue is long)
		}
		SectionUpdateTracker tracker = tracker(mc);
		if (tracker == null) {
			return;
		}
		var graph = lr.sectionOcclusionGraph();
		SectionPos cam = va.getCameraSectionPos();
		int side = 2 * RADIUS + 1;
		row = (row + 1) % side;
		int sx = cam.x() - RADIUS + row;
		RenderRegionCache regions = null;
		int budget = PER_FRAME;
		BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
		for (int sz = cam.z() - RADIUS; sz <= cam.z() + RADIUS && budget > 0; sz++) {
			for (int sy = va.minSectionY(); sy <= va.maxSectionY() && budget > 0; sy++) {
				q.set(sx * 16, sy * 16, sz * 16);
				var section = va.getRenderSectionAt(q);
				if (section == null || section.getSectionMesh() == CompiledSectionMesh.UNCOMPILED) {
					continue;
				}
				var state = tracker.getDirtyState(section.getSectionNode());
				if (state == null || !state.isDirty() || graph.getNode(section) == null) {
					continue;
				}
				// (taken as the game's extractor takes it: all of what it needs round it there, a region copied now, then not dirty)
				if (!tracker.hasAllNeighbors(mc.level, section.getSectionNode())) {
					continue;
				}
				if (regions == null) {
					regions = new RenderRegionCache();
				}
				section.compileAsync(regions.createRegion(mc.level, section.getSectionNode()));
				state.setNotDirty();
				budget--;
				built++;
			}
		}
	}

	private static SectionUpdateTracker tracker(Minecraft mc) {
		try {
			if (trackerField == null) {
				trackerField = mc.levelExtractor.getClass().getDeclaredField("sectionUpdateTracker");
				trackerField.setAccessible(true);
			}
			return (SectionUpdateTracker) trackerField.get(mc.levelExtractor);
		} catch (Throwable t) {
			noTracker = true;
			dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, "section catch-up: the game's dirty tracker is not there ({}): off", t.toString());
			return null;
		}
	}
}
