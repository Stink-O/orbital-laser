package dev.orbital.unloading;

import dev.orbital.Blocks;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The Unloading's clock and schedule (strike/unloading.rs): when every chunk goes and comes back (`ulWhen`, the same in the pass,
 * shaders/unloading.wgsl's ul_when), the real chunks (`ulReal`), the pass's header words (`ulTable`), a real chunk's edit
 * (`ulChunk`), the forceload (`loadRows`), and what the void's carry reads of the last chunk (the Rust's `UlGeo`: `gone`, `farGone`,
 * `putDown`, `until`).
 *
 * <p>Every number here is the Rust's, worked in single precision as it is there: keep the `UL_*` constants in step with the pass
 * (`UlPassInStepTest`).
 */
public final class UlGeo {
	/** The pass's table (`ulTable`): word 0 this once it is in. */
	public static final int UL_MAGIC = 0x554E_4C44;
	/** The clock: the sweep in from past the horizon, the far land (seen only), the real chunks, the last chunk alone, the world loading back. */
	public static final float UL_SCAN = 3.2f;
	public static final float UL_SWEEP0 = 3.5f;
	public static final float UL_FAR0 = 4.1f;
	public static final float UL_T0 = 9.2f;
	public static final float UL_T1 = 27.2f;
	public static final float UL_RELOAD = 32.2f;
	public static final float UL_RELOAD_LEN = 4.55f;
	public static final float UL_LEN = 46.3f;
	/**
	 * How the world comes back (the pass's UL_BACK0, UL_BACK_MID, UL_BACK_GAP, UL_BACK_D, UL_BACK_LAND and ul_back): a wave from the
	 * middle outward. The sky's tiles over the middle (within UL_BACK_MID chunks) are back in their place from UL_BACK0 after
	 * UL_RELOAD, nothing further out for UL_BACK_GAP more, then ring after ring outward, quickening, the furthest by the reload's
	 * end; the land under each UL_BACK_LAND after its sky.
	 */
	public static final float UL_BACK0 = 0.95f;
	public static final float UL_BACK_MID = 2.3f;
	public static final float UL_BACK_GAP = 0.45f;
	public static final float UL_BACK_D = 22.0f;
	public static final float UL_BACK_LAND = 0.12f;
	/** The finale (the pass's UL_FIN, UL_FIN_GO, UL_FIN_RUN). */
	public static final float UL_FIN = 36.75f;
	public static final float UL_FIN_GO = 37.05f;
	public static final float UL_FIN_RUN = 2.6f;
	/** Chunks: the real zone's radius, the horizon's, how ragged the real zone's rim is, the front's easing. */
	public static final float UL_RC = 11.0f;
	public static final float UL_DF = 70.0f;
	public static final float UL_RAG = 1.8f;
	public static final float UL_P = 1.3f;
	/** How a chunk falls once it has let go (the pass's UL_GIVE, UL_G, UL_FALL and ul_drop). */
	public static final float UL_GIVE = 0.15f;
	public static final float UL_G = 17.0f;
	public static final float UL_FALL = 5.6f;
	/** Where the falling land's own table begins in the pass's words (UlLand; the pass's UL_LAND). */
	public static final int UL_LAND = 16;

	static float ulBack(float d) {
		float run = UL_RELOAD_LEN - 0.1f - UL_BACK0 - UL_BACK_GAP;
		return UL_RELOAD + UL_BACK0 + (d > UL_BACK_MID ? UL_BACK_GAP : 0.0f) + run * d / (d + UL_BACK_D);
	}

	static int ulPcg(int x) {
		int s = x * 747_796_405 + (int) 2_891_336_453L;
		int w = ((s >>> ((s >>> 28) + 4)) ^ s) * 277_803_737;
		return (w >>> 22) ^ w;
	}

	/** A number in 0..1 for tile (i, j) of the strike's seed (the pass's ul_h). */
	static float ulH(int i, int j, int seed, int salt) {
		int x = ulPcg(i ^ ulPcg(j ^ ulPcg(seed ^ (salt * 0x9E37_79B9))));
		return (float) (x >>> 8) / 16_777_216.0f;
	}

	/** The tile a chunk goes in: its level (0 a chunk, then 2, 4 and 8 chunks a side), the tile's own index, how far its middle is from the target's chunk (chunks). */
	record Tile(int l, int qi, int qj, float d) {}

	private static final float[] FROM = {0.0f, 14.0f, 26.0f, 50.0f};

	static Tile ulTile(int i, int j, int least) {
		for (int l = 3; l >= 1; l--) {
			int qi = i >> l, qj = j >> l;
			float side = (float) (1 << l);
			float d = UlMath.hypot(((float) qi + 0.5f) * side - 0.5f, ((float) qj + 0.5f) * side - 0.5f);
			if (d >= FROM[l] || l == least) {
				return new Tile(l, qi, qj, d);
			}
		}
		return new Tile(0, i, j, UlMath.hypot((float) i, (float) j));
	}

	/** When a chunk goes and when it is back (strike seconds), and whether it is one of the real ones. */
	public record When(float out, float back, boolean real) {}

	private static When ulFar(float dd, float h) {
		float u = UlMath.ln(Math.max(dd, UL_RC) / UL_RC) / UlMath.ln(UL_DF / UL_RC);
		float back = ulBack(dd) + UL_BACK_LAND + 0.15f * (h - 0.5f);
		if (u <= 1.0f) {
			return new When(UL_T0 - (UL_T0 - UL_FAR0) * u + 0.5f * (h - 0.5f) * (1.0f - 0.5f * u), back, false);
		}
		float k = Math.max(0.0f, Math.min(1.0f, (dd - UL_DF) / 100.0f));
		return new When(UL_FAR0 - (UL_FAR0 - UL_SWEEP0) * k + 0.15f * (h - 0.5f), back, false);
	}

	/** Chunk (i, j) from the target's (the pass's ul_when). The target's own never goes. */
	public static When ulWhen(int i, int j, int seed) {
		if (i == 0 && j == 0) {
			return new When(1.0e9f, 0.0f, false);
		}
		Tile t = ulTile(i, j, 0);
		float h = ulH(t.qi, t.qj, seed, t.l * 16 + 2);
		float dd = t.l == 0 ? t.d + UL_RAG * (ulH(i, j, seed, 1) - 0.5f) : t.d;
		if (t.l > 0 || dd > UL_RC) {
			return ulFar(dd, h);
		}
		float out;
		if (Math.max(Math.abs(i), Math.abs(j)) == 1) {
			// (the eight round the last: one at a time, in an order of the seed's)
			float a = UlMath.atan2((float) j, (float) i);
			int k = ((int) RustMath.roundF(a / UlMath.FRAC_PI_4) + 8) % 8;
			int rank = (k * 3 + Integer.remainderUnsigned(seed, 8)) % 8;
			out = UL_T1 - 2.4f + 0.3f * (float) rank;
		} else {
			float u = 1.0f - UlMath.pow(Math.max(dd, 0.0f) / UL_RC, 1.0f / UL_P);
			float tt = UL_T0 + (UL_T1 - UL_T0) * u + 1.2f * (h - 0.5f);
			if (ulH(i, j, seed, 3) < 0.05f) {
				tt += 1.5f + 2.5f * ulH(i, j, seed, 4);
			}
			out = Math.max(UL_T0 - 0.6f, Math.min(UL_T1 - 2.8f, tt));
		}
		return new When(out, ulBack(Math.max(dd, 0.0f)) + UL_BACK_LAND, true);
	}

	/** A chunk ((i, j) from the target's) and the second it goes. */
	public record Chunk(int i, int j, float t) {}

	/** The real chunks of a strike of `seed`, in the order they go. */
	public static List<Chunk> ulReal(int seed) {
		int r = (int) Math.ceil(UL_RC + UL_RAG) + 1;
		List<Chunk> out = new ArrayList<>();
		for (int j = -r; j <= r; j++) {
			for (int i = -r; i <= r; i++) {
				When w = ulWhen(i, j, seed);
				if (w.real) {
					out.add(new Chunk(i, j, w.out));
				}
			}
		}
		out.sort((a, b) -> Float.compare(a.t, b.t));
		return out;
	}

	/**
	 * The pass's table: word 1 a slot for the dirt block's layer in the game's block sprites, which the plan leaves empty and no pass
	 * reads; word 2 is 1 when the terrain is on (the real chunks are really gone, and do not come back as the world reloads).
	 */
	static int[] ulTable(boolean terrain) {
		int[] w = new int[UL_LAND];
		w[0] = UL_MAGIC;
		w[1] = -1;
		w[2] = terrain ? 1 : 0;
		return w;
	}

	/** The chunks force-loaded while it runs, as boxes of whole rows (x0, z0, x1, z1 in blocks; a forceload takes 256 chunks at most). */
	static List<int[]> loadRows(int ccx, int ccz) {
		int r = (int) Math.ceil(UL_RC + UL_RAG) + 1;
		int rows = Math.max(256 / (2 * r + 1), 1);
		List<int[]> out = new ArrayList<>();
		int j = -r;
		while (j <= r) {
			int j1 = Math.min(j + rows - 1, r);
			out.add(new int[] {(ccx - r) * 16, (ccz + j) * 16, (ccx + r) * 16 + 15, (ccz + j1) * 16 + 15});
			j = j1 + 1;
		}
		return out;
	}

	/**
	 * One real chunk taken out of the world: every column of it air from just over the world's bottom layer to the build limit.
	 * Nothing round it is told (as `fill ... strict`): its neighbours stand with their sides bare, and water and lava at them stand
	 * as walls until something disturbs them.
	 */
	static Blocks ulChunk(int cx, int cz, int y0, int y1) {
		Blocks b = new Blocks();
		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) {
				b.run(cx * 16 + x, cz * 16 + z, y0, y1, "minecraft:air");
			}
		}
		return b;
	}

	// ---- what the carry of a player who fell with their chunk reads (UlVoid): the schedule and the last chunk ----

	/** The last chunk's index, and the strike's seed. */
	public final int ccx, ccz;
	public final int seed;
	/** The target's ground: where the last chunk's top is taken to be until the world says. */
	public final double gy;
	/** The survey of the last chunk's columns' ground (`topColumns`, asked of the world as it fires), or -1: none asked (the tests). */
	public final int groundTag;

	public UlGeo(int bx, int by, int bz, float seed, int groundTag) {
		this.ccx = bx >> 4;
		this.ccz = bz >> 4;
		this.seed = RustMath.u32(seed);
		this.gy = (double) by + 1.0;
		this.groundTag = groundTag;
	}

	private static int floorI(double v) {
		return (int) Math.floor(v);
	}

	/** Whether the chunk over (x, z) is one of the real ones and has gone by `t` (a moment after: its edit is in). */
	public boolean gone(double x, double z, double t) {
		When w = ulWhen((floorI(x) >> 4) - ccx, (floorI(z) >> 4) - ccz, seed);
		return w.real && t >= (double) w.out + 0.1;
	}

	/**
	 * Whether the land over (x, z) is far land, seen to go but never taken out, and gone from the picture at `t`: one standing on it
	 * stands on nothing they can see (the void takes them from it too).
	 */
	public boolean farGone(double x, double z, double t) {
		int i = (floorI(x) >> 4) - ccx, j = (floorI(z) >> 4) - ccz;
		When w = ulWhen(i, j, seed);
		return !w.real && !(i == 0 && j == 0) && t >= (double) w.out + (double) UL_FALL * 0.25 && t < (double) w.back;
	}

	/** The middle of the last chunk (x, z). */
	public double[] last() {
		return new double[] {(double) (ccx * 16 + 8), (double) (ccz * 16 + 8)};
	}

	/** Every column of the last chunk (asked of the world for its ground): x0, z0, x1, z1, ..., x then z. */
	public int[] topColumns() {
		int[] xz = new int[512];
		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) {
				xz[2 * (z * 16 + x)] = ccx * 16 + x;
				xz[2 * (z * 16 + x) + 1] = ccz * 16 + z;
			}
		}
		return xz;
	}

	/** Column (x, z) of the last chunk's ground, once the world has answered (Integer.MIN_VALUE: not yet, or not loaded). */
	private int groundAt(int x, int z) {
		int[] g = groundTag < 0 ? null : Columns.ground(groundTag);
		int k = (z - ccz * 16) * 16 + (x - ccx * 16);
		return g == null || k < 0 || k >= g.length ? Integer.MIN_VALUE : g[k];
	}

	/** How deep the water over column (x, z)'s ground stands (0: dry, or not known). */
	private int waterAt(int x, int z) {
		int[] w = groundTag < 0 ? null : Columns.water(groundTag);
		int k = (z - ccz * 16) * 16 + (x - ccx * 16);
		return w == null || k < 0 || k >= w.length ? 0 : w[k];
	}

	/** The last chunk's top at its middle: the highest of its four middle columns' ground, once the world has answered, the target's until then. */
	public double top() {
		int x = ccx * 16 + 7, z = ccz * 16 + 7;
		int best = Integer.MIN_VALUE;
		for (int[] c : new int[][] {{x, z}, {x + 1, z}, {x, z + 1}, {x + 1, z + 1}}) {
			best = Math.max(best, groundAt(c[0], c[1]));
		}
		return best == Integer.MIN_VALUE ? gy : (double) best;
	}

	/**
	 * Where on the last chunk someone coming from `from` (x, z) is put down, and the ground there: at its brink on their side (BRINK
	 * from its middle, so they look out over what is left and not up into its trees), or the nearest dry, level ground to that (a
	 * pond or a trunk there is stepped round).
	 */
	public double[] putDown(double fromX, double fromZ) {
		final double brink = 5.5;
		double[] l = last();
		double dx = fromX - l[0], dz = fromZ - l[1];
		double m = Math.max(Math.abs(dx), Math.abs(dz));
		double ix = m < 1e-6 ? l[0] + brink : l[0] + dx / m * brink;
		double iz = m < 1e-6 ? l[1] : l[1] + dz / m * brink;
		int bx = floorI(ix), bz = floorI(iz);
		int x0 = ccx * 16, z0 = ccz * 16;
		// every column of the chunk but its outermost: dry ground before water, level ground before a trunk or a pit (within two of
		// the dry ground's middle height), then the nearest to the brink on their side
		List<int[]> cols = new ArrayList<>();
		List<Integer> dry = new ArrayList<>();
		for (int z = z0 + 1; z <= z0 + 14; z++) {
			for (int x = x0 + 1; x <= x0 + 14; x++) {
				int y = groundAt(x, z);
				if (y != Integer.MIN_VALUE) {
					int wet = waterAt(x, z);
					cols.add(new int[] {x, z, y, wet});
					if (wet <= 0) {
						dry.add(y);
					}
				}
			}
		}
		dry.sort(null);
		boolean haveMid = !dry.isEmpty();
		int mid = haveMid ? dry.get(dry.size() / 2) : 0;
		int[] best = null;
		long bestKey = Long.MAX_VALUE;
		for (int[] c : cols) {
			long far = (long) (c[0] - bx) * (c[0] - bx) + (long) (c[1] - bz) * (c[1] - bz);
			long key = (c[3] > 0 ? 1L << 41 : 0L) | (haveMid && Math.abs(c[2] - mid) > 2 ? 1L << 40 : 0L) | far;
			if (key < bestKey) {
				bestKey = key;
				best = c;
			}
		}
		if (best == null) {
			return new double[] {ix, top(), iz};
		}
		// (in water: put down at its surface, not on its bed)
		return new double[] {(double) best[0] + 0.5, (double) (best[2] + Math.max(best[3], 0)), (double) best[1] + 0.5};
	}

	/** Until when the carry may still take them. */
	public double until() {
		return (double) (UL_RELOAD + UL_BACK0);
	}
}
