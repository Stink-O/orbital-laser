package dev.orbital.land;

import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The land a strike's blast works on, read from the world: rod.rs's `Kind`, `Column`, `Land`, `at`, `read_reach`,
 * `read_columns`, `ring_columns`, `take_in_grid` and `wet_near`, which nuke.rs, convergence.rs, sixstars.rs and fold_land.rs
 * share or copy. A square of columns `read` round the target, read in `parts` rings from the middle out (`readColumns`, asked by
 * `LandRead`), each answer taken in a column at a time (`takeIn`): its ground, the highest block over it, the trunk standing
 * on it, the leaves over it, whether water or lava is there.
 *
 * <p>Each laser's own land is a subclass with its Rust constants and nothing else (`rod/RdLand`, `nuke/NkLand`,
 * `convergence/CvLand`, `sixstars/SsLand`, `fold/FdLand`), and every caller names this class's types (`Land.Column`, `Land.Kind`, `Land.IntList`) straight.
 * Callers: those lasers' blast, shape and work classes. Checked by `compare.py LASER --java` and `GoldenPlanTest` for the five.
 */
public class Land {
	/** What a block is to the blast: nothing, water or lava (left alone), leaves, a log, something loose, or the ground. */
	public enum Kind {
		AIR, FLUID, LEAVES, LOG, LOOSE, GROUND
	}

	/** A kind and the wood or ground sort that goes with it. */
	public record KindOf(Kind kind, int w) {}

	public static final String[] WOODS = {"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak"};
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

	/** A column's `leaves` when none hangs over it. */
	public static final int NO_LEAVES = 255;

	/**
	 * A column as read: its ground block's height, the highest block over it (its ground if nothing stands on it), the trunk
	 * standing on it (its height and wood), the leaves over it, what its ground is (1 grass, 2 dirt), and whether water or lava
	 * is there (left alone). A column not read, or not loaded, is null in the land's array (the Rust's `known: false`).
	 */
	public static final class Column {
		public boolean fluid;
		/** The fluid is lava (kept apart, sealed as ever). */
		public boolean lava;
		/** The water's own surface here (not what hangs over it). */
		public int wtop;
		public int g, top;
		public int trunk, wood, leaves, ground;
		/** Where its leaves hang: bit n, a block n over the one on its ground (what is higher isn't told). */
		public long crown;
	}

	/** The square's reach round the target (columns), its width, how far under and over each column's top it is read, its rings. */
	public final int read, gw, below, above, parts;
	/**
	 * Port only (`-Dorbital.land.fluidcols=off`: as the Rust): a column whose water or lava goes deeper than the read (no ground within
	 * BELOW of its surface: a deep pool, a lake over a flooded cave) is kept, the read's bottom its ground, as the Supervolcano's own
	 * read keeps "the sea, or a lake deeper than it reads" (`VcLand`); and a lava pool a crater cuts into is dug with it, its lava
	 * under the floor sealed (`RdBlast`, `NkBlast`, `SsBlast`, `PlBlast`, `CpStages`). The Rust left both alone, and in a deep crater
	 * each stood as a pillar of the old land, water or lava on its top, as far up as the land stood (the owner, 2026-12-05).
	 */
	public static final boolean FLUID_COLS = !"off".equals(System.getProperty("orbital.land.fluidcols"));

	/** take_in_grid's `tall`: a column with no ground within the read but something solid on it is kept, the read's bottom its ground. */
	public final boolean tall;
	public final Column[] cols;
	/** The columns of each ring (part) of the read the world had not loaded when it answered, asked again till it has. */
	public final List<List<int[]>> missing = new ArrayList<>();
	/** How many trunks of each wood stand on it (the commonest is the one strewn and thrown). */
	public final int[] woods = new int[9];
	/** Every part taken in (the stages that use it wait for it). */
	public boolean done;

	protected Land(int read, int parts, int below, int above, boolean tall) {
		this.read = read;
		this.gw = 2 * read + 1;
		this.parts = parts;
		this.below = below;
		this.above = above;
		this.tall = tall;
		this.cols = new Column[gw * gw];
		for (int i = 0; i < parts; i++) {
			missing.add(new ArrayList<>());
		}
	}

	/** Column (x, z) of the land round (bx, bz) (null: outside the square, not read, or not loaded). */
	public final Column at(int bx, int bz, int x, int z) {
		int i = x - bx + read, k = z - bz + read;
		if (i < 0 || k < 0 || i >= gw || k >= gw) {
			return null;
		}
		return cols[k * gw + i];
	}

	/** The wood that grows most here (the last of equals, as Rust's `max_by_key`). */
	public final int commonWood() {
		int best = 0;
		for (int i = 0; i < 9; i++) {
			if (woods[i] >= woods[best]) {
				best = i;
			}
		}
		return best;
	}

	/** The wood a block named `name` ending in `suffix` is of (0, oak, if none). */
	public static int woodOf(String name, String suffix) {
		String n = name.startsWith("minecraft:") ? name.substring(10) : name;
		if (!n.endsWith(suffix)) {
			return 0;
		}
		String w = n.substring(0, n.length() - suffix.length());
		for (int i = 0; i < 9; i++) {
			if (WOODS[i].equals(w)) {
				return i;
			}
		}
		return 0;
	}

	private static final String[] GROUND = {
		"grass_block", "dirt", "podzol", "mycelium", "stone", "deepslate", "sand", "gravel", "clay", "terracotta", "ice",
		"snow_block", "mud", "moss_block", "granite", "diorite", "andesite", "tuff", "calcite", "basalt", "blackstone",
		"netherrack", "_ore", "bedrock", "sandstone", "rooted_dirt", "farmland", "dirt_path", "obsidian", "magma_block",
		"pale_moss_block", "soul_sand", "soul_soil", "cobblestone"};

	/** What block `name` is to the blast (rod.rs's `kind`). */
	public static KindOf kind(String name) {
		String n = name.startsWith("minecraft:") ? name.substring(10) : name;
		if (n.endsWith("air")) {
			return new KindOf(Kind.AIR, 0);
		}
		switch (n) {
			case "water", "lava", "bubble_column", "seagrass", "tall_seagrass", "kelp", "kelp_plant" -> {
				return new KindOf(Kind.FLUID, 0);
			}
			default -> {
			}
		}
		if (n.endsWith("_leaves")) {
			return new KindOf(Kind.LEAVES, woodOf(name, "_leaves"));
		}
		if (n.endsWith("_log") || n.endsWith("_wood") || n.endsWith("_stem")) {
			return new KindOf(Kind.LOG, woodOf(name, "_log"));
		}
		boolean ground = false;
		for (String g : GROUND) {
			if (n.contains(g)) {
				ground = true;
				break;
			}
		}
		if (ground && !n.contains("_slab") && !n.contains("_stairs") && !n.contains("_wall")) {
			int w = (n.equals("grass_block") ? 1 : 0)
					+ 2 * (n.equals("dirt") || n.equals("podzol") || n.equals("mycelium") || n.equals("rooted_dirt") ? 1 : 0);
			return new KindOf(Kind.GROUND, w);
		}
		return new KindOf(Kind.LOOSE, 0);
	}

	/** How far out part `part` of the land's read reaches: the parts are rings from the middle out, as many columns in each. */
	public final double readReach(int part) {
		return (double) read * Math.sqrt((double) (part + 1) / (double) parts);
	}

	/** The columns read in part `part`: those of its ring, x, z, x, z, ... */
	public final int[] readColumns(int bx, int bz, int part) {
		double r1 = Math.min(readReach(part), (double) read);
		double q0 = part == 0 ? -1.0 : readReach(part - 1) * readReach(part - 1);
		return ringColumns(bx, bz, q0, r1);
	}

	/** The columns of the ring from squared radius `q0` (exclusive) out to radius `r1` round (bx, bz), x, z, x, z, ... */
	public static int[] ringColumns(int bx, int bz, double q0, double r1) {
		double q1 = r1 * r1;
		int n = (int) Math.ceil(r1);
		IntList out = new IntList();
		for (int dz = -n; dz <= n; dz++) {
			double d = (double) (dz * dz);
			if (d > q1) {
				continue;
			}
			// (the row's run within r1 less its run within r0: only the ring's own columns gone over; the one at r0 itself asked too,
			// as the root rounds: eight columns on the Nuke's rings were read by neither)
			int wo = (int) Math.floor(Math.sqrt(q1 - d));
			int wi = q0 >= d ? (int) Math.floor(Math.sqrt(q0 - d)) : -1;
			if (wi < 0) {
				for (int dx = -wo; dx <= wo; dx++) {
					keep(out, bx, bz, dx, dz, d, q0, q1);
				}
			} else {
				for (int dx = -wo; dx <= -wi; dx++) {
					keep(out, bx, bz, dx, dz, d, q0, q1);
				}
				for (int dx = wi; dx <= wo; dx++) {
					keep(out, bx, bz, dx, dz, d, q0, q1);
				}
			}
		}
		return out.toArray();
	}

	private static void keep(IntList out, int bx, int bz, int dx, int dz, double d, double q0, double q1) {
		double e = d + (double) (dx * dx);
		if (e > q0 && e <= q1) {
			out.add(bx + dx);
			out.add(bz + dz);
		}
	}

	/** A growing list of ints. */
	public static final class IntList {
		private int[] a = new int[64];
		private int n;

		public void add(int v) {
			if (n == a.length) {
				a = Arrays.copyOf(a, n * 2);
			}
			a[n++] = v;
		}

		public int size() {
			return n;
		}

		public int[] toArray() {
			return Arrays.copyOf(a, n);
		}
	}

	/**
	 * One answer for ring `part` taken in (rod.rs's `take_in_grid` over this land's square, with its `tall`): each column's
	 * ground, what stands on it and over it (those not loaded kept to be asked again). Returns what the Rust's fuel meter counts
	 * the take at (`meter::spend` in `take_in_grid`): the Fold paces its answers by it.
	 */
	public final long takeIn(Columns.Answer a, int bx, int bz, int part) {
		int pn = a.palette().size();
		long meter = 2_000L + 4_000L * pn;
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
				meter += 60;
				missing.get(part).add(new int[] {x, z});
				continue;
			}
			meter += 200 + 12L * per;
			int base = a.surface(i) - a.below();
			Column c = new Column();
			c.leaves = NO_LEAVES;
			boolean haveTop = false;
			int top = 0;
			int gj = -1;
			for (int j = per - 1; j >= 0; j--) {
				int pi = a.block(i, j) & 0xFFFF;
				KindOf k = pi < pn ? kinds[pi] : loose;
				boolean stop = false;
				switch (k.kind()) {
					case AIR -> {
					}
					case GROUND -> {
						if (!haveTop) {
							haveTop = true;
							top = base + j;
						}
						gj = j;
						c.ground = k.w();
						stop = true;
					}
					case FLUID -> {
						if (!c.fluid) {
							c.wtop = base + j;
						}
						c.fluid = true;
						c.lava |= pi < pn && lavas[pi];
						if (!haveTop) {
							haveTop = true;
							top = base + j;
						}
					}
					case LEAVES -> {
						if (c.leaves == NO_LEAVES) {
							c.leaves = k.w();
						}
						if (!haveTop) {
							haveTop = true;
							top = base + j;
						}
					}
					default -> {
						if (!haveTop) {
							haveTop = true;
							top = base + j;
						}
					}
				}
				if (stop) {
					break;
				}
			}
			if (gj < 0 && !(tall && haveTop && !c.fluid) && !(FLUID_COLS && c.fluid)) {
				// (no ground within reach: a very tall tree, or over the void; left alone unless asked for)
				continue;
			}
			if (gj < 0) {
				gj = 0;
			}
			c.g = base + gj;
			c.top = haveTop ? top : c.g;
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
			if (c.leaves != NO_LEAVES) {
				for (int j = gj + 1; j < per && j - gj - 1 < 64; j++) {
					int pi = a.block(i, j) & 0xFFFF;
					if (pi < pn && kinds[pi].kind() == Kind.LEAVES) {
						c.crown |= 1L << j - gj - 1;
					}
				}
			}
			c.trunk = Math.min(n, 40);
			if (c.trunk > 0) {
				woods[c.wood]++;
			}
			int ii = x - bx + read, kk = z - bz + read;
			if (ii >= 0 && ii < gw && kk >= 0 && kk < gw) {
				cols[kk * gw + ii] = c;
			}
		}
		return meter;
	}

	/** The column and the twelve round it out to two blocks, which `wetNear` looks at. */
	private static final int[] NEAR_X = {0, 1, -1, 0, 0, 2, -2, 0, 0, 1, 1, -1, -1};
	private static final int[] NEAR_Z = {0, 0, 0, 1, -1, 0, 0, 2, -2, 1, -1, 1, -1};

	/** Water or lava within a column's reach (rod.rs's `wet_near`): a deep crater digs nothing there or next to it. */
	public final boolean wetNear(int bx, int bz, int x, int z) {
		for (int k = 0; k < NEAR_X.length; k++) {
			Column c = at(bx, bz, x + NEAR_X[k], z + NEAR_Z[k]);
			if (c != null && c.fluid) {
				return true;
			}
		}
		return false;
	}
}
