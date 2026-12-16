package dev.orbital.worldeater;

import static dev.orbital.util.RustMath.key;
import dev.orbital.Blocks;
import dev.orbital.world.Columns;
import java.util.HashMap;
import java.util.Map;
import dev.orbital.util.RustMath;
import dev.orbital.land.Land.Kind;
import dev.orbital.land.Land.KindOf;
import static dev.orbital.land.Land.kind;

/**
 * What the World Eater's land files take from payload.rs and strike.rs: a read column (`Column`, `takeInEach`; a block's kind is
 * the land engine's `dev.orbital.land.Land.kind`), `vnoise`, `ejecta`, the Rust's number formatting, and `by_chunk` (we_land.rs).
 * strike.rs's `tidy_bare` is `dev.orbital.Tidy.tidy` with the snow left out and this laser's meter (`WeLand.tidyRows`).
 */
public final class WeLandBase {
	private WeLandBase() {}

	// ---- payload.rs's land ----
	public static final int PL_BELOW = 44, PL_ABOVE = 1;
	public static final String[] WOODS = {"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak"};
	public static final String[] LOG_X = new String[9], LOG_Z = new String[9], LOG_Y = new String[9], LEAF_NAMES = new String[9], LEAVES = new String[9];

	static {
		for (int i = 0; i < 9; i++) {
			LOG_X[i] = "minecraft:" + WOODS[i] + "_log[axis=x]";
			LOG_Z[i] = "minecraft:" + WOODS[i] + "_log[axis=z]";
			LOG_Y[i] = "minecraft:" + WOODS[i] + "_log";
			LEAF_NAMES[i] = "minecraft:" + WOODS[i] + "_leaves";
			LEAVES[i] = "minecraft:" + WOODS[i] + "_leaves[persistent=true]";
		}
	}

	/** A column as read (payload.rs's `Column`): treated as a value, never changed once made. */
	public static final class Column {
		public boolean known, fluid, lava;
		public int wtop, g, top, trunk, wood, leaves, ground;
	}

	/** Where one answer's columns go (payload.rs's `take_in_each` closures). */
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
			c.known = true;
			c.leaves = 255;
			boolean haveTop = false;
			int top = 0;
			int gj = -1;
			for (int j = per - 1; j >= 0; j--) {
				int pi = a.block(i, j) & 0xFFFF;
				KindOf k = pi < pn ? kinds[pi] : loose;
				boolean done = false;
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
						done = true;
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
						if (c.leaves == 255) {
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
				if (done) {
					break;
				}
			}
			if (gj < 0) {
				// (port: water or lava deeper than the read kept, the read's bottom its ground: Land.FLUID_COLS)
				if (!(c.fluid && dev.orbital.land.Land.FLUID_COLS)) {
					continue;
				}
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
			c.trunk = Math.min(n, 40);
			sink.put(x, z, c);
		}
	}

	/** payload.rs's `ejecta`: the earth a blast throws up. */
	public static String ejecta(int x, int y, int z, int seed) {
		double n = vnoise(x * 1.3 + y * 0.71, z * 1.3, 3.0, seed ^ 0x61);
		if (n > 0.74) {
			return "minecraft:cobblestone";
		} else if (n > 0.62) {
			return "minecraft:stone";
		} else if (n < 0.2) {
			return "minecraft:rooted_dirt";
		} else if (n < 0.45) {
			return "minecraft:coarse_dirt";
		}
		return "minecraft:dirt";
	}

	// ---- strike.rs's helpers ----

	/** strike.rs's `vnoise` (250 of the meter). */
	public static double vnoise(double x, double z, double scale, int seed) {
		WeUtil.Meter.spend(250);
		return RustMath.vnoise(x, z, scale, seed);
	}

	public static double hyp(double a, double b) {
		return Math.sqrt(a * a + b * b);
	}

	// ---- by_chunk ----

	/** A time for a column (strike seconds). */
	public interface When {
		float at(int x, int z);
	}

	/** `out`'s runs sorted into the ticks they go in at, each chunk's on one tick (the earliest `when` of its columns). */
	static java.util.List<Blocks.Timed> byChunk(Blocks out, When when) {
		Map<Long, Float> m = new HashMap<>();
		WeUtil.Meter.spend(150L * out.runs.size());
		for (Blocks.Run r : out.runs) {
			float t = when.at(r.x(), r.z());
			m.merge(key(r.x() >> 4, r.z() >> 4), t, Math::min);
		}
		return WeUtil.splitBy(out, (x, z) -> m.getOrDefault(key(x >> 4, z >> 4), 0.0f));
	}

	/** As `byChunk`, `when` asked once a chunk, at its middle. */
	static java.util.List<Blocks.Timed> byChunkAt(Blocks out, When when) {
		Map<Long, Float> m = new HashMap<>();
		WeUtil.Meter.spend(60L * out.runs.size());
		for (Blocks.Run r : out.runs) {
			long k = key(r.x() >> 4, r.z() >> 4);
			if (!m.containsKey(k)) {
				WeUtil.Meter.spend(1_500);
				m.put(k, when.at((r.x() >> 4) * 16 + 8, (r.z() >> 4) * 16 + 8));
			}
		}
		return WeUtil.splitBy(out, (x, z) -> m.getOrDefault(key(x >> 4, z >> 4), 0.0f));
	}

}
