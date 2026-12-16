package dev.orbital.crystalbloom;

import dev.orbital.Plan;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The real ground under the Crystal Bloom's pieces and stumps (ground.rs): column heights asked of the world
 * (`Plan.Survey`) and kept for the stages that need them. The Rust keeps one map of every answer taken in; this keeps one
 * for the plan, taking in each answer (`Columns.ground(tag)`) when a stage calls `refresh`, oldest first, so a stage sees
 * what the world had said by then. A column the world did not have loaded is remembered as such (none), overwriting what an
 * earlier answer said, as ground.rs does.
 */
final class CbGround {
	private static final int NONE = Integer.MIN_VALUE;

	// (an open-addressed map of column to height: a stage looks up thousands, and the pieces' footprints add up to a million)
	private long[] keys = new long[1 << 16];
	private int[] vals = new int[1 << 16];
	private boolean[] used = new boolean[1 << 16];
	private int size;

	/** The queries asked and not yet taken in: their tags and columns. */
	private final List<Integer> tags = new ArrayList<>();
	private final List<int[]> columns = new ArrayList<>();

	/** Ask the world for `xz`'s ground (x0, z0, x1, z1, ...) as query `tag`, at `at` (cb_survey). */
	void survey(Plan q, float at, int tag, int[] xz) {
		tags.add(tag);
		columns.add(xz);
		q.act(at, new Plan.Survey(tag, xz));
	}

	private static int slot(long k, int mask) {
		long h = k * 0x9E3779B97F4A7C15L;
		return (int) (h >>> 40) & mask;
	}

	private void put(long k, int v) {
		if (size * 2 >= keys.length) {
			grow();
		}
		int mask = keys.length - 1;
		int i = slot(k, mask);
		while (used[i] && keys[i] != k) {
			i = (i + 1) & mask;
		}
		if (!used[i]) {
			used[i] = true;
			keys[i] = k;
			size++;
		}
		vals[i] = v;
	}

	private void grow() {
		long[] ok = keys;
		int[] ov = vals;
		boolean[] ou = used;
		keys = new long[ok.length * 2];
		vals = new int[ok.length * 2];
		used = new boolean[ok.length * 2];
		size = 0;
		for (int i = 0; i < ok.length; i++) {
			if (ou[i]) {
				put(ok[i], ov[i]);
			}
		}
	}

	/** Take in the answers that have come (a stage's first thing: the Rust takes them in every tick). */
	void refresh() {
		for (int i = 0; i < tags.size();) {
			int[] g = Columns.ground(tags.get(i));
			if (g == null) {
				i++;
				continue;
			}
			int[] xz = columns.get(i);
			for (int k = 0; k < g.length && 2 * k + 1 < xz.length; k++) {
				put(RustMath.key(xz[2 * k], xz[2 * k + 1]), g[k]);
			}
			tags.remove(i);
			columns.remove(i);
		}
	}

	/** Whether query `tag` has been answered. */
	boolean ready(int tag) {
		return Columns.ground(tag) != null;
	}

	/** Column (x, z)'s ground, the first air over it (null: not asked, not answered yet, or not loaded). */
	Integer at(int x, int z) {
		long k = RustMath.key(x, z);
		int mask = keys.length - 1;
		int i = slot(k, mask);
		while (used[i]) {
			if (keys[i] == k) {
				return vals[i] == NONE ? null : vals[i];
			}
			i = (i + 1) & mask;
		}
		return null;
	}
}
