package dev.orbital;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.TreeMap;

/**
 * Block changes made at once, straight into the world's chunk sections: the Java side of the Rust mod's `Blocks`
 * (strike.rs) and the fork's `world.edit-blocks` (`block-edit`, `block-run`). A run sets `height` blocks of column (x, z)
 * from `y` up to palette entry `block`, only where the block there matches filter `only` (-1: every block). With
 * `surface`, `y` counts from the column's height on MOTION_BLOCKING_NO_LEAVES (one above its highest motion-blocking block,
 * leaves left out), read before any of the edit's changes. Runs are made in order, each seeing the ones before it, as
 * `fill ... strict` makes them: no neighbour or shape updates, no drops, sand and gravel stay up, water and lava keep still.
 * Light is worked out again once a chunk, and the players who see a chunk are sent it whole. Only loaded chunks change.
 *
 * Palette entries are block states as commands write them (`minecraft:oak_log[axis=x]`); filters are what
 * `fill ... replace` takes (`minecraft:air`, `#minecraft:logs`). `world.BlockEdits` makes them.
 */
public final class Blocks {
	/** One run (see the class comment). */
	public record Run(int x, int z, int y, int height, boolean surface, int block, int only) {}

	public final List<String> palette = new Names();
	public final List<String> filters = new Names();
	public final List<Run> runs = new ArrayList<>();
	/** A landed piece's blocks, due at this strike time (NaN: none). */
	public float landing = Float.NaN;
	/** Made even when the strike is stopped before it is due. */
	public boolean cleanup;
	/** Blocks laid down: no run goes in where a player's body or the block over their head is as it is made. */
	public boolean clearOfPlayer;
	/**
	 * With {@code clearOfPlayer} (the Rust's {@code clear_to_air}): where a run would fill a player, air is put there instead (their body's
	 * two blocks and the one over their head), the run's own block under and over them; and a run of air is always made. Land swapped in
	 * whole round a player put into it: what stood there before has to go, or it is left standing in them (the Orrery's star).
	 */
	public boolean clearToAir;
	/** Goes in on time whatever the frame time (ahead of every edit that isn't). */
	public boolean urgent;
	/**
	 * The port's own, for an urgent edit: it yields to the rest of the tick, stopping where it is (to carry on next tick, first) once
	 * the mod's whole tick, the plans' stages and commands with it, has run `world.BlockEdits.YIELD_TICK_NANOS` (always going on for
	 * URGENT_MIN_NANOS at least): the Earthquake's cut, whose stages are dear while its edits are many. The plan's edit is unchanged.
	 */
	public boolean yields;
	/** Dressing: left out when it is well behind (the frames running long), rather than holding up what comes after. */
	public boolean shed;
	/**
	 * The port's own: a run whose chunk is not loaded when it comes due is kept for that chunk and goes in once it loads (world/LateEdits),
	 * instead of being left out for good, until the owner's clock passes `lateUntil` (strike seconds). The Orrery's cuts: an island's
	 * underside is a cut, and one left out leaves the island flying with its grass skin alone. Off for every other laser's edit.
	 */
	public boolean keepLate;
	/** With {@code keepLate}: the strike second after which a kept run is dropped (the edit it belongs to is moot by then). */
	public float lateUntil = Float.POSITIVE_INFINITY;
	/** Run when the edit has gone into the world (the Rust's `Blocks::sent`: a pane waits for all of its chunks before the pass lets it go). */
	public Runnable made;
	/**
	 * The port's own, for an urgent edit: the columns whose runs may go in after the rest, paced as an edit that is not urgent
	 * (`world.BlockEdits.submit` splits them off; `made` runs once both parts are in). Null: none. The plan's edit is unchanged.
	 */
	public Later later;

	/** Columns of an edit that may go in after the rest of it (`later`). */
	public interface Later {
		boolean later(int x, int z);
	}

	/**
	 * A palette or filter list whose `indexOf` looks a name up in a map once the list is longer than a few entries (every `put` asks
	 * it; the land lasers' edits hold dozens of block states, and the linear walk was a few percent of their stages). The same
	 * answers as ArrayList's: the first index holding an equal name, or -1. The map follows the list through `add` and is built
	 * again after any other change the list counts (`modCount`: addAll, clear, remove...) or a `set`; a write through `subList`
	 * would go unseen, and nothing writes one.
	 */
	private static final class Names extends ArrayList<String> {
		private static final int LINEAR = 8;
		private HashMap<Object, Integer> at;
		private int atMod;

		@Override
		public boolean add(String s) {
			boolean kept = at != null && atMod == modCount;
			super.add(s);
			if (kept) {
				at.putIfAbsent(s, size() - 1);
				atMod = modCount;
			}
			return true;
		}

		@Override
		public String set(int i, String s) {
			at = null;
			return super.set(i, s);
		}

		@Override
		public int indexOf(Object o) {
			int n = size();
			if (n <= LINEAR) {
				return super.indexOf(o);
			}
			if (at == null || atMod != modCount) {
				at = new HashMap<>(n * 2);
				for (int i = 0; i < n; i++) {
					at.putIfAbsent(get(i), i);
				}
				atMod = modCount;
			}
			Integer i = at.get(o);
			return i == null ? -1 : i;
		}
	}

	private static int index(List<String> list, String name) {
		int i = list.indexOf(name);
		if (i >= 0) {
			return i;
		}
		list.add(name);
		return list.size() - 1;
	}

	/**
	 * Blocks y0..=y1 of column (x, z) set to `block` (where they are `only`, if not null); `surface`: y0 and y1 count from the
	 * column's ground, read before the edit. Merged with the run before it when it carries it on up the column.
	 */
	public void put(int x, int z, int y0, int y1, String block, String only, boolean surface) {
		if (y1 < y0) {
			return;
		}
		int b = index(palette, block);
		int o = only == null ? -1 : index(filters, only);
		if (!runs.isEmpty()) {
			Run last = runs.get(runs.size() - 1);
			if (last.x == x && last.z == z && last.block == b && last.only == o && last.surface == surface && last.y + last.height == y0) {
				runs.set(runs.size() - 1, new Run(x, z, last.y, last.height + (y1 - y0 + 1), surface, b, o));
				return;
			}
		}
		runs.add(new Run(x, z, y0, y1 - y0 + 1, surface, b, o));
	}

	/** Blocks y0..=y1 of column (x, z) set to `block`. */
	public void run(int x, int z, int y0, int y1, String block) {
		put(x, z, y0, y1, block, null, false);
	}

	public boolean isEmpty() {
		return runs.isEmpty();
	}

	/** A copy with the same flags and no runs. */
	public Blocks like() {
		Blocks b = new Blocks();
		b.landing = landing;
		b.cleanup = cleanup;
		b.clearOfPlayer = clearOfPlayer;
		b.clearToAir = clearToAir;
		b.urgent = urgent;
		b.yields = yields;
		b.shed = shed;
		b.keepLate = keepLate;
		b.lateUntil = lateUntil;
		return b;
	}

	/** When a column's runs go in (strike seconds), for `splitBy`. */
	@FunctionalInterface
	public interface When {
		float at(int x, int z);
	}

	/**
	 * The runs sorted into the ticks they go in at (`when` of each run's column, strike seconds): a wave's edits, in order. (A run's
	 * column is asked once for its runs in a row, and each tick's palette is built through an index map: the same edits as asking
	 * each run and looking each block up by name, without boxing every coordinate and time.)
	 */
	public List<Timed> splitBy(When when) {
		TreeMap<Integer, Blocks> out = new TreeMap<>();
		java.util.HashMap<Blocks, int[][]> maps = new java.util.HashMap<>();
		int lx = 0, lz = 0, k = 0;
		boolean first = true;
		Blocks b = null;
		int[][] map = null;
		for (Run r : runs) {
			if (first || r.x != lx || r.z != lz) {
				first = false;
				lx = r.x;
				lz = r.z;
				int kk = (int) Math.ceil(when.at(r.x, r.z) / 0.05f);
				if (b == null || kk != k) {
					k = kk;
					b = out.computeIfAbsent(k, t -> like());
					map = maps.computeIfAbsent(b, t -> new int[][] {filled(palette.size()), filled(filters.size())});
				}
			}
			int block = map[0][r.block];
			if (block < 0) {
				block = map[0][r.block] = index(b.palette, palette.get(r.block));
			}
			int only = -1;
			if (r.only >= 0) {
				only = map[1][r.only];
				if (only < 0) {
					only = map[1][r.only] = index(b.filters, filters.get(r.only));
				}
			}
			b.runs.add(new Run(r.x, r.z, r.y, r.height, r.surface, block, only));
		}
		List<Timed> list = new ArrayList<>();
		out.forEach((kk, bb) -> list.add(new Timed(kk * 0.05f, bb)));
		return list;
	}

	private static int[] filled(int n) {
		int[] a = new int[n];
		java.util.Arrays.fill(a, -1);
		return a;
	}

	/** Some blocks and the strike time they are due at. */
	public record Timed(float t, Blocks blocks) {}

	/** The runs as the fills they stand for (for tests and profiling). */
	public List<String> asFills() {
		List<String> out = new ArrayList<>();
		for (Run r : runs) {
			String only = r.only < 0 ? "" : " replace " + filters.get(r.only);
			String s = r.surface ? "~" : "";
			out.add("fill " + r.x + " " + s + r.y + " " + r.z + " " + r.x + " " + s + (r.y + r.height - 1) + " " + r.z + " " + palette.get(r.block) + only);
		}
		return out;
	}
}
