package dev.orbital.client.warp;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;

/**
 * The terrain hold's side of Sodium: the finished section meshes it keeps from being uploaded while the hold is on. Loaded only
 * with Sodium (the mixin that calls it is `@Pseudo`, {@link WorldHold} checks the mod before it does).
 *
 * What waits is ONE mesh a section, the newest: Sodium builds a section again every time one of its blocks (or a neighbour's)
 * changes, and a strike's land goes in over many ticks, so one section is built many times while it is held. Until 2026-11-28
 * every one of those meshes was kept (in the game's own memory: they are native buffers, not yet on the card), and the Fold at
 * render distance 16 passed the hold's limit of 512 MiB about 2.6 s before its reveal: the hold ended by itself and the real,
 * already cratered land showed through the fold while it was still shut. Sodium itself takes only the newest of several meshes for
 * a section handed to it together (RenderSection.addBuildOutput: the highest submit time of the builds, and of the sorts), so
 * keeping only those is the same picture when the hold lets go, for a fraction of the memory: what waits can now never be more
 * than one mesh of every section in view.
 *
 * `-Dorbital.hold.newest=off` keeps every mesh, as before (for comparing).
 */
public final class SodiumHold {
	private SodiumHold() {}

	/** A section's meshes that wait: its newest whole build, and its newest translucent sort that came on its own. */
	private static final class Slot {
		BuilderTaskOutput build;
		BuilderTaskOutput sort;
	}

	private static final boolean NEWEST = !"off".equals(System.getProperty("orbital.hold.newest"));
	private static final Map<RenderSection, Slot> STASH = new IdentityHashMap<>();
	/** `-Dorbital.hold.newest=off`: every mesh, in the order they came. */
	private static final ArrayList<BuilderTaskOutput> ALL = new ArrayList<>();
	private static long bytes;
	/** For the tests' record: the finished meshes Sodium was handed to upload (every frame, held or not), and its builder as the frame last looked. */
	private static final java.util.concurrent.atomic.AtomicLong UPLOADS = new java.util.concurrent.atomic.AtomicLong();
	private static volatile int jobs, busy;
	/** For the log as the hold ends: the meshes that came for held sections, their bytes, and the most sections that waited at once. */
	private static long cameCount, cameBytes;
	private static int mostSections;

	/**
	 * The finished meshes Sodium is about to upload this frame, with what the hold keeps back taken out, and what it no longer
	 * keeps put in. Render thread.
	 */
	public static ArrayList<BuilderTaskOutput> filter(ArrayList<BuilderTaskOutput> results) {
		ArrayList<BuilderTaskOutput> out = filtered(results);
		UPLOADS.addAndGet(out.size());
		return out;
	}

	private static ArrayList<BuilderTaskOutput> filtered(ArrayList<BuilderTaskOutput> results) {
		if (!WorldHold.on() && STASH.isEmpty() && ALL.isEmpty()) {
			return results;
		}
		try {
			if (WorldHold.on()) {
				for (Iterator<BuilderTaskOutput> it = results.iterator(); it.hasNext();) {
					BuilderTaskOutput o = it.next();
					if (held(o.section)) {
						it.remove();
						keep(o);
					}
				}
				mostSections = Math.max(mostSections, NEWEST ? STASH.size() : ALL.size());
				WorldHold.waiting(bytes);
				if (bytes > WorldHold.sodiumLimit()) {
					WorldHold.overflowed();
				}
			}
			if (NEWEST) {
				boolean had = !STASH.isEmpty();
				for (Iterator<Map.Entry<RenderSection, Slot>> it = STASH.entrySet().iterator(); it.hasNext();) {
					Map.Entry<RenderSection, Slot> e = it.next();
					Slot s = e.getValue();
					if (e.getKey().isDisposed()) {
						// (the section is gone, out of view: Sodium would pass its meshes over and free them)
						it.remove();
						free(s.build);
						free(s.sort);
					} else if (!held(e.getKey())) {
						it.remove();
						give(results, s.build);
						give(results, s.sort);
					}
				}
				if (had && STASH.isEmpty() && releasedNs != 0L && !WorldHold.on()) {
					dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, String.format(java.util.Locale.ROOT, "[warp] Sodium was handed back what waited %.1f ms after the hold let go",
							(System.nanoTime() - releasedNs) / 1e6));
					releasedNs = 0L;
				}
			} else {
				for (Iterator<BuilderTaskOutput> it = ALL.iterator(); it.hasNext();) {
					BuilderTaskOutput o = it.next();
					if (!held(o.section)) {
						it.remove();
						give(results, o);
					}
				}
			}
		} catch (Throwable t) {
			WorldWarp.failed("sodiumhold", "Sodium's held meshes could not be sorted", t);
		}
		return results;
	}

	/** Sodium's builder as this frame looks at it (SodiumRenderSectionManagerMixin): the jobs queued and the threads busy. */
	public static void builder(int queued, int working) {
		jobs = queued;
		busy = working;
	}

	/** How many sections' meshes wait for the hold now (render thread). */
	static int stashed() {
		return NEWEST ? STASH.size() : ALL.size();
	}

	/** The numbers {@link WorldWarp#holdProbe} says (render thread). */
	static long[] probe() {
		return new long[] {UPLOADS.getAndSet(0), jobs, busy, NEWEST ? STASH.size() : ALL.size(), bytes};
	}

	/** Keeps `o` waiting: in place of an older mesh of its kind for its section (which is freed), or freed itself if it is the older. */
	private static void keep(BuilderTaskOutput o) {
		long size = o.getResultSize();
		cameCount++;
		cameBytes += size;
		if (!NEWEST) {
			ALL.add(o);
			bytes += size;
			return;
		}
		if (o.section.isDisposed()) {
			o.destroy();
			return;
		}
		Slot s = STASH.computeIfAbsent(o.section, k -> new Slot());
		boolean build = o instanceof ChunkBuildOutput;
		BuilderTaskOutput old = build ? s.build : s.sort;
		if (old != null && old.submitTime > o.submitTime) {
			o.destroy(); // (built before the one that waits: Sodium would pass it over)
			return;
		}
		free(old);
		if (build) {
			s.build = o;
		} else {
			s.sort = o;
		}
		bytes += size;
	}

	private static void free(BuilderTaskOutput o) {
		if (o != null) {
			bytes -= o.getResultSize();
			o.destroy();
		}
	}

	/** Hands `o` back to Sodium (which frees it once it has taken it). */
	private static void give(ArrayList<BuilderTaskOutput> results, BuilderTaskOutput o) {
		if (o != null) {
			bytes -= o.getResultSize();
			results.add(o);
		}
	}

	private static boolean held(RenderSection s) {
		return WorldHold.holds(s.getChunkX() << 4, s.getChunkZ() << 4);
	}

	/** Shows what waited and is not held now: {@link #filter} puts it back on Sodium's list at its next frame. */
	static void release() {
		// (nothing to do now: filter looks at the hold each frame and returns what is not held)
		releasedNs = System.nanoTime();
	}

	/** When the hold last let go (for the log: how long Sodium took to be handed back what waited). */
	private static long releasedNs;

	/** What came and what waited in this hold, for the log. */
	static String told() {
		return String.format(java.util.Locale.ROOT, "Sodium built %d meshes (%.1f MiB) for held sections, and at most %d %s waited",
				cameCount, cameBytes / 1048576.0, mostSections, NEWEST ? "sections' newest" : "meshes");
	}

	/** A hold starts: its counts from nothing. */
	static void began() {
		cameCount = 0;
		cameBytes = 0;
		mostSections = 0;
	}

	/** The sections are gone: what waited goes with them. */
	static void drop() {
		for (Slot s : STASH.values()) {
			if (s.build != null) {
				s.build.destroy();
			}
			if (s.sort != null) {
				s.sort.destroy();
			}
		}
		STASH.clear();
		for (BuilderTaskOutput o : ALL) {
			o.destroy();
		}
		ALL.clear();
		bytes = 0;
	}
}
