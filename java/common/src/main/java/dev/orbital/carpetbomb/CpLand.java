package dev.orbital.carpetbomb;

import dev.orbital.payload.PlLand;
import dev.orbital.Plan;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.List;

/**
 * The land along the line: every column within a blast's reach, as read, and what the blasts have made of it so far (its
 * ground's top, its highest block, what happened to it, the last bomb to change it): carpet.rs's `Land`. Each blast works
 * on the land as the ones before it left it, so a crater is never filled by the next one's rim, and a log laid by one is
 * not swept off by the next.
 */
final class CpLand {
	/** What has happened to a column so far. */
	static final int DUG = 1;
	static final int HEAPED = 2;
	/** A tree standing there was felled (its stump left), or is to be by the blast under way. */
	static final int FELLED = 4;
	static final int FELL_NOW = 8;
	/** A felled log, a crown or a piece of rubble lies there: the next blast leaves it. */
	static final int LAID = 16;

	final int x0, z0, w, h;
	/** The columns as read (null: not read, or not loaded). */
	final PlLand.Column[] cols;
	final int[] g, top;
	final int[] flag;
	final int[] last;
	List<int[]> missing = new ArrayList<>();

	CpLand(CpBlast[] blasts) {
		int ax = Integer.MAX_VALUE, az = Integer.MAX_VALUE, bx = Integer.MIN_VALUE, bz = Integer.MIN_VALUE;
		for (CpBlast b : blasts) {
			int r = (int) Math.ceil(b.reach()) + 2;
			ax = Math.min(ax, (int) Math.floor(b.cx) - r);
			az = Math.min(az, (int) Math.floor(b.cz) - r);
			bx = Math.max(bx, (int) Math.floor(b.cx) + r);
			bz = Math.max(bz, (int) Math.floor(b.cz) + r);
		}
		x0 = ax;
		z0 = az;
		w = bx - ax + 1;
		h = bz - az + 1;
		int n = w * h;
		cols = new PlLand.Column[n];
		g = new int[n];
		top = new int[n];
		flag = new int[n];
		last = new int[n];
	}

	/** The index of column (x, z), or -1 outside the land's square. */
	int idx(int x, int z) {
		int i = x - x0, k = z - z0;
		return i >= 0 && k >= 0 && i < w && k < h ? k * w + i : -1;
	}

	/** The index of column (x, z) if it has been read, else -1. */
	int known(int x, int z) {
		int i = idx(x, z);
		return i >= 0 && cols[i] != null ? i : -1;
	}

	void put(int x, int z, PlLand.Column c) {
		int i = idx(x, z);
		if (i >= 0) {
			cols[i] = c;
			g[i] = c.g;
			top[i] = Math.max(c.top, c.g);
		}
	}

	/** Water or lava in it or next to it: dig nothing there. */
	boolean wetNear(int x, int z) {
		int[][] ds = {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}};
		for (int[] d : ds) {
			int i = known(x + d[0], z + d[1]);
			if (i >= 0 && cols[i].fluid) {
				return true;
			}
		}
		return false;
	}

	/** Nothing over its ground and nothing laid on it: a log or rubble may lie there. */
	boolean open(int i) {
		return top[i] == g[i] && (flag[i] & (LAID | DUG | HEAPED)) == 0 && !cols[i].fluid;
	}

	/**
	 * The columns to read in part `part` (rows of the land's square, each within a blast's reach): each row's stretches within a
	 * blast's reach worked out from the blasts, not a look at every column of the square. x, z, x, z, ...
	 */
	static int[] readColumns(CpBlast[] blasts, int x0, int z0, int w, int h, int part) {
		int rows = (h + CpPlan.CP_READS - 1) / CpPlan.CP_READS;
		List<Integer> out = new ArrayList<>();
		List<int[]> spans = new ArrayList<>();
		for (int k = part * rows; k < Math.min((part + 1) * rows, h); k++) {
			int z = z0 + k;
			double fz = z + 0.5;
			spans.clear();
			for (CpBlast b : blasts) {
				double r = b.reach() + 1.0;
				double dz = fz - b.cz;
				if (Math.abs(dz) > r) {
					continue;
				}
				double half = StrictMath.sqrt(r * r - dz * dz);
				int a = (int) Math.ceil((b.cx - half) - 0.5), e = (int) Math.floor((b.cx + half) - 0.5);
				spans.add(new int[] {Math.max(a, x0), Math.min(e, x0 + w - 1)});
			}
			spans.sort((p, q) -> p[0] != q[0] ? Integer.compare(p[0], q[0]) : Integer.compare(p[1], q[1]));
			int next = Integer.MIN_VALUE;
			for (int[] s : spans) {
				for (int x = Math.max(s[0], next); x <= s[1]; x++) {
					out.add(x);
					out.add(z);
				}
				next = Math.max(next, s[1] + 1);
			}
		}
		int[] a = new int[out.size()];
		for (int i = 0; i < a.length; i++) {
			a[i] = out.get(i);
		}
		return a;
	}

	/** One answer taken in. */
	void takeIn(Columns.Answer a) {
		List<int[]> miss = new ArrayList<>();
		List<Object[]> got = new ArrayList<>();
		PlLand.takeInEach(a, new PlLand.Sink() {
			public void put(int x, int z, PlLand.Column c) {
				got.add(new Object[] {x, z, c});
			}

			public void missing(int x, int z) {
				miss.add(new int[] {x, z});
			}
		});
		for (Object[] o : got) {
			put((Integer) o[0], (Integer) o[1], (PlLand.Column) o[2]);
		}
		missing.addAll(miss);
	}

	/** The land's parts taken in a stage each, as they are answered (the columns not loaded yet asked again, twice). */
	static void step(Plan q, CpLand land, int[] tags, int part, float atT, float until, int retry) {
		if (part >= tags.length) {
			List<int[]> miss = land.missing;
			land.missing = new ArrayList<>();
			if (!miss.isEmpty() && retry < 2 && atT < until) {
				int tag = Columns.newTag();
				float t = atT + 0.8f;
				int[] xz = new int[2 * miss.size()];
				for (int i = 0; i < miss.size(); i++) {
					xz[2 * i] = miss.get(i)[0];
					xz[2 * i + 1] = miss.get(i)[1];
				}
				q.later(t, q2 -> {
					q2.act(t, new Plan.Read(tag, xz, PlLand.BELOW, PlLand.ABOVE));
					q2.later(t + 0.15f, q3 -> step(q3, land, new int[] {tag}, 0, t + 0.15f, until, retry + 1));
				});
			}
			return;
		}
		Columns.Answer a = Columns.get(tags[part]);
		if (a == null) {
			if (atT < until) {
				q.later(atT + 0.1f, q2 -> step(q2, land, tags, part, atT + 0.1f, until, retry));
			}
			return;
		}
		land.takeIn(a);
		q.later(atT + 0.05f, q2 -> step(q2, land, tags, part + 1, atT + 0.05f, until, retry));
	}
}
