package dev.orbital.payload;

import dev.orbital.Plan;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.land.Land.Kind;
import dev.orbital.land.Land.KindOf;
import static dev.orbital.land.Land.kind;

/**
 * The land the Payload's blast works on, read from the world: payload.rs's `Column`, `Land` and their readers (its `Kind` and
 * `kind` are the land engine's, `dev.orbital.land.Land`: the same code). The Carpet Bomb reads its land with the same `Column`
 * and `takeInEach` (carpet.rs uses payload.rs's, as here: public for that).
 */
public final class PlLand {
	static final String[] WOODS = {"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak"};
	public static final String[] LOG_X = new String[9], LOG_Z = new String[9], LOG_Y = new String[9], LEAF_NAMES = new String[9],
			LEAVES = new String[9];

	static {
		for (int i = 0; i < 9; i++) {
			LOG_X[i] = "minecraft:" + WOODS[i] + "_log[axis=x]";
			LOG_Z[i] = "minecraft:" + WOODS[i] + "_log[axis=z]";
			LOG_Y[i] = "minecraft:" + WOODS[i] + "_log";
			LEAF_NAMES[i] = "minecraft:" + WOODS[i] + "_leaves";
			LEAVES[i] = "minecraft:" + WOODS[i] + "_leaves[persistent=true]";
		}
	}

	/** The land read: every column out to READ, BELOW under its top (a tall tree's top down to its ground). */
	static final int READ = 120;
	static final int GW = 2 * READ + 1;
	public static final int BELOW = 44;
	public static final int ABOVE = 1;
	static final int PARTS = 6;
	/** A column's `leaves` when none hangs over it. */
	public static final int NO_LEAVES = 255;

	/**
	 * A column as read: its ground block's height, the highest block over it (its ground if nothing stands on it), the trunk
	 * standing on it (its height and wood), the leaves over it, what its ground is (1 grass, 2 dirt), and whether water or lava
	 * is there (left alone).
	 */
	public static final class Column {
		public boolean fluid;
		/** The fluid is lava (kept apart, sealed as ever). */
		public boolean lava;
		/** The water's own surface here (not what hangs over it). */
		public int wtop;
		public int g, top;
		public int trunk, wood, leaves, ground;
	}

	/** The columns read, row by row (null: not read or not loaded), and the columns not loaded yet. */
	final Column[] cols = new Column[GW * GW];
	List<int[]> missing = new ArrayList<>();

	Column at(int bx, int bz, int x, int z) {
		int i = x - bx + READ, k = z - bz + READ;
		if (i < 0 || k < 0 || i >= GW || k >= GW) {
			return null;
		}
		return cols[k * GW + i];
	}

	/** The columns read in part `part` (rows of the square, within READ of the target), x, z, x, z, ... */
	static int[] readColumns(int bx, int bz, int part) {
		int rows = (GW + PARTS - 1) / PARTS;
		List<Integer> out = new ArrayList<>();
		for (int k = part * rows; k < Math.min((part + 1) * rows, GW); k++) {
			int dz = k - READ;
			for (int dx = -READ; dx <= READ; dx++) {
				if (dx * dx + dz * dz <= READ * READ) {
					out.add(bx + dx);
					out.add(bz + dz);
				}
			}
		}
		int[] a = new int[out.size()];
		for (int i = 0; i < a.length; i++) {
			a[i] = out.get(i);
		}
		return a;
	}

	/** Where one answer's columns go: `put` gets each column read, `missing` each not loaded. */
	public interface Sink {
		void put(int x, int z, Column c);

		void missing(int x, int z);
	}

	/** One answer taken in: each column's ground, what stands on it and over it, and the columns not loaded yet. */
	public static void takeInEach(Columns.Answer a, Sink sink) {
		int pn = a.palette().size();
		KindOf[] kinds = new KindOf[pn];
		boolean[] lavas = new boolean[pn];
		for (int i = 0; i < pn; i++) {
			kinds[i] = kind(a.palette().get(i));
			lavas[i] = a.palette().get(i).contains("lava");
		}
		int per = a.per();
		KindOf loose = new KindOf(Kind.LOOSE, 0);
		for (int i = 0; i < a.count(); i++) {
			int x = a.x(i), z = a.z(i);
			if (!a.known(i)) {
				sink.missing(x, z);
				continue;
			}
			int base = a.surface(i) - a.below();
			Column c = new Column();
			c.leaves = NO_LEAVES;
			Integer top = null;
			int gj = -1;
			for (int j = per - 1; j >= 0; j--) {
				int pi = a.block(i, j) & 0xFFFF;
				KindOf k = pi < pn ? kinds[pi] : loose;
				boolean done = false;
				switch (k.kind()) {
					case AIR -> {
					}
					case GROUND -> {
						if (top == null) {
							top = base + j;
						}
						gj = j;
						c.ground = k.w();
						done = true;
					}
					case FLUID -> {
						if (!c.fluid) {
							c.wtop = base + j;
						}
						c.fluid = true;
						c.lava |= pi < pn && lavas[pi];
						if (top == null) {
							top = base + j;
						}
					}
					case LEAVES -> {
						if (c.leaves == NO_LEAVES) {
							c.leaves = k.w();
						}
						if (top == null) {
							top = base + j;
						}
					}
					default -> {
						if (top == null) {
							top = base + j;
						}
					}
				}
				if (done) {
					break;
				}
			}
			if (gj < 0) {
				// (no ground within reach: a very tall tree, or over the void; left alone; port: water or lava deeper than the read
				// kept, the read's bottom its ground: Land.FLUID_COLS)
				if (!(c.fluid && dev.orbital.land.Land.FLUID_COLS)) {
					continue;
				}
				gj = 0;
			}
			c.g = base + gj;
			c.top = top == null ? c.g : top;
			int n = 0;
			while (gj + 1 + n < per) {
				int pi = a.block(i, gj + 1 + n) & 0xFFFF;
				if (pi < pn && kinds[pi].kind() == Kind.LOG) {
					c.wood = kinds[pi].w();
					n++;
				} else {
					break;
				}
			}
			c.trunk = Math.min(n, 40);
			sink.put(x, z, c);
		}
	}

	/** One answer taken into the land (payload.rs's `take_in`). */
	void takeIn(Columns.Answer a, int bx, int bz) {
		List<int[]> miss = new ArrayList<>();
		takeInEach(a, new Sink() {
			public void put(int x, int z, Column c) {
				int ii = x - bx + READ, kk = z - bz + READ;
				if (ii >= 0 && ii < GW && kk >= 0 && kk < GW) {
					cols[kk * GW + ii] = c;
				}
			}

			public void missing(int x, int z) {
				miss.add(new int[] {x, z});
			}
		});
		missing.addAll(miss);
	}

	/** The land's parts taken in a stage each, as they are answered (and the columns not loaded yet asked again, twice at most). */
	static void step(Plan q, PlLand land, int[] tags, int part, float atT, int retry) {
		if (part >= tags.length) {
			List<int[]> miss = land.missing;
			land.missing = new ArrayList<>();
			if (!miss.isEmpty() && retry < 2 && atT < PayloadLand.PL_HIT - 4.0f) {
				int tag = Columns.newTag();
				float t = atT + 0.8f;
				int[] xz = new int[2 * miss.size()];
				for (int i = 0; i < miss.size(); i++) {
					xz[2 * i] = miss.get(i)[0];
					xz[2 * i + 1] = miss.get(i)[1];
				}
				q.later(t, q2 -> {
					q2.act(t, new Plan.Read(tag, xz, BELOW, ABOVE));
					q2.later(t + 0.15f, q3 -> step(q3, land, new int[] {tag}, 0, t + 0.15f, retry + 1));
				});
			}
			return;
		}
		Columns.Answer a = Columns.get(tags[part]);
		if (a == null) {
			if (atT < PayloadLand.PL_HIT - 4.0f) {
				q.later(atT + 0.1f, q2 -> step(q2, land, tags, part, atT + 0.1f, retry));
			}
			return;
		}
		land.takeIn(a, q.bx, q.bz);
		q.later(atT + 0.05f, q2 -> step(q2, land, tags, part + 1, atT + 0.05f, retry));
	}
}
