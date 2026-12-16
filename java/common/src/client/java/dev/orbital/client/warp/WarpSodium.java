package dev.orbital.client.warp;

import java.util.ArrayList;
import java.util.Iterator;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;

/**
 * What the warp does to Sodium's terrain besides its shaders: the culling it leaves out (mixin/warp/Sodium*) and the finished
 * section meshes the hold keeps waiting. Loaded only with Sodium (the mixins that use it are `@Pseudo`, the callers check the mod).
 */
public final class WarpSodium {
	private WarpSodium() {}

	/** Counts the warp's turnings on and off, so Sodium's cached draw lists (which fix which faces of a section are drawn) are made again. */
	private static volatile int epoch;
	private static int seen;

	static void cullingChanged() {
		epoch++;
		SodiumWorldRenderer renderer = SodiumWorldRenderer.instanceNullable();
		if (renderer != null) {
			renderer.scheduleTerrainUpdate();
		}
	}

	/** Sodium culls again at its next frame (its draw lists' faces unchanged): FoldCull's bound changed. */
	static void recull() {
		SodiumWorldRenderer renderer = SodiumWorldRenderer.instanceNullable();
		if (renderer != null) {
			renderer.scheduleTerrainUpdate();
		}
	}

	/** True once for each change of the warp since the last time asked: the cached draw lists are then stale. */
	public static boolean drawListsStale() {
		int now = epoch;
		if (now != seen) {
			seen = now;
			return true;
		}
		return false;
	}

	// ---- the hold ------------------------------------------------------------------------------------------------------------------

	private static final ArrayList<BuilderTaskOutput> STASH = new ArrayList<>();
	private static long stashBytes;

	/**
	 * The finished meshes Sodium is about to upload this frame, with what the hold keeps back taken out, and what it no longer
	 * keeps put in. Render thread.
	 */
	public static ArrayList<BuilderTaskOutput> filter(ArrayList<BuilderTaskOutput> results) {
		if (!WorldHold.on() && STASH.isEmpty()) {
			return results;
		}
		try {
			if (WorldHold.on()) {
				for (Iterator<BuilderTaskOutput> it = results.iterator(); it.hasNext();) {
					BuilderTaskOutput o = it.next();
					if (held(o.section)) {
						it.remove();
						STASH.add(o);
						stashBytes += o.getResultSize();
					}
				}
				WorldHold.waiting(stashBytes);
				if (stashBytes > WorldHold.SODIUM_MEMORY) {
					WorldHold.overflowed();
				}
			}
			for (Iterator<BuilderTaskOutput> it = STASH.iterator(); it.hasNext();) {
				BuilderTaskOutput o = it.next();
				if (!held(o.section)) {
					it.remove();
					stashBytes -= o.getResultSize();
					results.add(o);
				}
			}
		} catch (Throwable t) {
			WorldWarp.failed("sodiumhold", "Sodium's held meshes could not be sorted", t);
		}
		return results;
	}

	private static boolean held(RenderSection s) {
		return WorldHold.holds(s.getChunkX() << 4, s.getChunkZ() << 4);
	}

	/** Shows what waited and is not held now: {@link #filter} puts it back on Sodium's list at its next frame. */
	static void release() {
		// (nothing to do now: filter looks at the hold each frame and returns what is not held)
	}

	/** The sections are gone: what waited goes with them. */
	static void drop() {
		ArrayList<BuilderTaskOutput> all = new ArrayList<>(STASH);
		STASH.clear();
		stashBytes = 0;
		for (BuilderTaskOutput o : all) {
			o.destroy();
		}
	}
}
