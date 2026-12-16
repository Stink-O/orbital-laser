package dev.orbital.earthquake;

import static dev.orbital.util.RustMath.key;
import dev.orbital.Plan;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.List;

/**
 * The Earthquake's view of ground.rs: one store of every column height the strike's surveys have had answered, as the Rust's
 * `ground::at`, `ground::water` and `ground::ready` see them (the Rust keeps one store for the whole mod; a column surveyed by any
 * part of the strike is known to every other part). A survey is watched as it is asked (`survey`, or `watch` for one asked
 * elsewhere, such as EqGround's); its answer is taken in the first time anything is looked up after it is in, in the order the
 * surveys were asked. A column the world did not have loaded is known as none, over what an earlier answer said; water is only
 * ever added (ground.rs keeps a column's water once it has been seen).
 */
public final class EqLandGround {
	private EqLandGround() {}

	private static final int NONE = Integer.MIN_VALUE;
	// (fastutil's maps, which mix the key's bits: `key` packs x over z, and java.util's hash of it is x ^ z, the same along
	// every diagonal, so the land's columns all but shared a few hundred buckets)
	private static final it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap GROUND = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
	private static final it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap WET = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();

	static {
		GROUND.defaultReturnValue(NONE);
		WET.defaultReturnValue(NONE);
	}
	private static final List<Integer> TAGS = new ArrayList<>();
	private static final List<int[]> COLS = new ArrayList<>();

	/** Everything forgotten (a new strike). */
	public static synchronized void reset() {
		GROUND.clear();
		WET.clear();
		TAGS.clear();
		COLS.clear();
	}

	/** The heights answered so far forgotten (the surveys asked and not yet answered kept: this strike's, asked as it is planned). */
	public static synchronized void forgetAnswers() {
		GROUND.clear();
		WET.clear();
	}

	/** Survey `xz` (x0, z0, x1, z1, ...) at `t` as a new query, watched here: its tag (`ground::new_tag` and `Act::Survey`). */
	public static synchronized int survey(Plan q, float t, int[] xz) {
		int tag = Columns.newTag();
		watch(tag, xz);
		q.act(t, new Plan.Survey(tag, xz));
		return tag;
	}

	/** A survey asked elsewhere (query `tag` of columns `xz`), taken into the store once it is answered. */
	public static synchronized void watch(int tag, int[] xz) {
		TAGS.add(tag);
		COLS.add(xz);
	}

	private static void refresh() {
		for (int i = 0; i < TAGS.size();) {
			int tag = TAGS.get(i);
			int[] g = Columns.ground(tag);
			if (g == null) {
				i++;
				continue;
			}
			int[] w = Columns.water(tag);
			int[] xz = COLS.get(i);
			for (int k = 0; k < g.length && 2 * k + 1 < xz.length; k++) {
				long c = key(xz[2 * k], xz[2 * k + 1]);
				GROUND.put(c, g[k]);
				if (w != null && k < w.length && w[k] > 0 && g[k] != Integer.MIN_VALUE) {
					WET.put(c, w[k]);
				}
			}
			TAGS.remove(i);
			COLS.remove(i);
		}
	}

	/** Whether survey `tag` is answered (`ground::ready`). */
	public static synchronized boolean ready(int tag) {
		refresh();
		return Columns.ground(tag) != null;
	}

	/** Column (x, z)'s ground (`ground::at`): Integer.MIN_VALUE for none (not surveyed, not answered, or not loaded). */
	public static synchronized int at(int x, int z) {
		refresh();
		return GROUND.get(key(x, z));
	}

	/** How deep the water standing over column (x, z)'s ground is (`ground::water`): Integer.MIN_VALUE for none. */
	public static synchronized int water(int x, int z) {
		refresh();
		return WET.get(key(x, z));
	}
}
