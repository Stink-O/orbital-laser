package dev.orbital.orrery;

import java.util.Arrays;

/**
 * Which island an entity or a block entity stands on, and how the island carries it (job D3, 2026-12-11): the plain-Java half of
 * {@code client/warp/OrEntityWarp}, so the rule is tested without a game.
 *
 * <p>The world warp moves the land only, per island, in the terrain's vertex stage. Mobs, items, armour stands, item frames, minecarts, chests, signs,
 * beds and banners are not the terrain's: the game draws them where they are, so this carries them with the island the block they stand on is drawn
 * as part of, by putting that island's turn and move on the pose they are drawn with. The island's move is a rigid one (a turn about its pivot and
 * a shift), so what is drawn from a pose of {@code translate(d)} then {@code rotate(q)}, with {@code d} how far the thing's own origin goes and
 * {@code q} the island's turn, lies exactly where the land under it does ({@link #pose}); {@link OrCut} says which island and where, from the very
 * floats the warp's shader reads (the 216 of {@code OrGeo.warpData(t)} the frame was drawn with).
 *
 * <h2>The rule</h2>
 * <ul>
 * <li><b>An entity</b> is of the island of the block under its feet, taken at the block's middle ({@link #ofEntity}). A passenger is of its
 * vehicle's ({@code OrEntityWarp} hands the root vehicle's place). A hanging entity (a painting, an item frame) is of the block it hangs on
 * ({@link #ofFixed}); a block entity of its own block ({@link #ofBlock}). What stands in the crack between islands (the land that stays), under an
 * island's base, or outside the disc is of none (-1): drawn where it is.</li>
 * <li><b>Steady.</b> A mob at an island's edge or walking must not jump between two islands from frame to frame, so an entity keeps the island it
 * was given until its feet are more than {@link #HOLD} blocks inside another block's column (or {@link #HOLD_Y} blocks higher or lower than where it
 * was classified): the island changes at most once as it crosses a border, and back only after crossing it the other way by the same margin. The
 * memory is per entity (its id and object) and is dropped once it has not been asked of for {@link #KEEP} frames; it is started again when the
 * island's depths arrive ({@link #generation}).</li>
 * <li><b>At the swap</b> the warp crunches the turned land into the block grid ({@code k = smoothstep(37.3, 37.7, t)}: each vertex moves toward the
 * nearest whole coordinate). A carried thing takes the block's corner's share of that, so it goes with its block ({@link #pose}'s {@code corner}).</li>
 * </ul>
 *
 * <p>Nothing here allocates per call (results are fields of this object: read them straight after the call); one thread, the render thread's.
 * <b>Owner: package D.</b>
 */
public final class OrCarry {
	/** How far inside another block's column the feet must be before an entity takes that block's island, blocks. */
	public static final double HOLD = 0.3;
	/** How far up or down from where it was classified an entity must be before it is classified again, blocks. */
	public static final double HOLD_Y = 1.5;
	/** Frames an entity's island is remembered after it was last asked of. */
	public static final int KEEP = 300;
	/** The turned land crunches into the block grid between these two seconds ({@code smoothstep(37.3, 37.7, t)} in the warp). */
	public static final float CRUNCH_FROM = 37.3f, CRUNCH_TO = 37.7f;
	/** The least a carry may move a thing for it to be worth a pose: below it (the islands not yet moved) the thing is drawn as it is. */
	static final float STILL = 1.0e-4f;

	private final int seed;
	/** The origin's place in the world (the target column's middle; the target's block y plus one): {@code OrGeo.rel}'s. */
	private final double ox, oy, oz;
	private OrCut cut;
	private float at;
	private float crunch;
	private int frame;
	private int generation;
	private final float[] lastBase = new float[OrGeo.OR_N];
	private boolean haveBase;
	private final float[] tmp = new float[3], tmp2 = new float[3], q = new float[4];

	// what the last call gave (read it straight after)
	/** {@link #pose}: how far the thing's origin goes, blocks. */
	public float tx, ty, tz;
	/** {@link #pose}: the island's turn (x, y, z, w). */
	public float qx, qy, qz, qw = 1.0f;
	/** {@link #moved}: the world place a point goes to. */
	public double wx, wy, wz;

	/**
	 * @param origin {@code OrGeo.origin}: the target's block with its y one over ({@code OrGeo.rel} measures from {@code origin + (0.5, 0, 0.5)})
	 * @param seed the warp's seed as a whole number ({@link OrCut#seedOf})
	 */
	public OrCarry(int[] origin, int seed) {
		this.seed = seed;
		this.ox = origin[0] + 0.5;
		this.oy = origin[1];
		this.oz = origin[2] + 0.5;
	}

	/**
	 * A new frame: the warp's data as the terrain is drawn with this frame (216 floats, kept: not copied) and its clock. The island's depths are
	 * watched: when they change (the land fact arrives) what was remembered is asked again.
	 */
	public void frame(float[] warpData, float at) {
		this.cut = new OrCut(seed, warpData);
		this.at = at;
		this.crunch = OrGeo.smooth((at - CRUNCH_FROM) / (CRUNCH_TO - CRUNCH_FROM));
		frame++;
		boolean same = haveBase;
		for (int i = 0; i < OrGeo.OR_N; i++) {
			float b = cut.baseOf(i);
			if (b != lastBase[i]) {
				same = false;
				lastBase[i] = b;
			}
		}
		haveBase = true;
		if (!same) {
			generation++;
		}
		if (frame % 128 == 0) {
			purge();
		}
	}

	/** The frame number (counting {@link #frame}). */
	public int frameNo() {
		return frame;
	}

	/** The memory's generation: it changes when the islands' depths do. */
	public int generation() {
		return generation;
	}

	/** Whether the data has islands to carry things with ({@code warp_data[2].w}). */
	public boolean ready() {
		return cut != null && cut.ready();
	}

	/** The clock the frame's data was for. */
	public float clock() {
		return at;
	}

	/** How much of the crunch into the block grid there is now, 0 to 1. */
	public float crunch() {
		return crunch;
	}

	// ---- which island ------------------------------------------------------------------------------------------------------------

	/** The island block (bx, by, bz) is of, taken at its middle, or -1 (the land that stays, under an island's base, outside the disc). */
	public int ofBlock(int bx, int by, int bz) {
		return cut.islandAt((float) (bx + 0.5 - ox), (float) (by + 0.5 - oy), (float) (bz + 0.5 - oz));
	}

	/**
	 * The island of an entity whose feet are at (x, y, z) (world; as it is drawn this frame): of the block under them, steady as above. {@code who}
	 * is the entity itself (an id alone may be another's after one is removed).
	 */
	public int ofEntity(int id, Object who, double x, double y, double z) {
		int s = find(id);
		if (s >= 0 && refs[s] == who && gens[s] == generation) {
			stamps[s] = frame;
			double mx = bxs[s], mz = bzs[s];
			if (x > mx - HOLD && x < mx + 1.0 + HOLD && z > mz - HOLD && z < mz + 1.0 + HOLD && Math.abs(y - ys[s]) < HOLD_Y) {
				return isl[s];
			}
		}
		int bx = (int) Math.floor(x), bz = (int) Math.floor(z), by = (int) Math.floor(y - 0.001);
		int i = ofBlock(bx, by, bz);
		put(id, who, bx, bz, y, i);
		return i;
	}

	/** The island of the block a hanging entity hangs on, or of the block it is on: no hysteresis (it does not move). */
	public int ofFixed(int id, Object who, int bx, int by, int bz) {
		int i = ofBlock(bx, by, bz);
		put(id, who, bx, bz, by, i);
		return i;
	}

	/** What this frame's {@link #ofEntity} or {@link #ofFixed} gave for the entity, or -1 if it was not asked of this frame. */
	public int seen(int id, Object who) {
		int s = find(id);
		return s >= 0 && refs[s] == who && stamps[s] == frame && gens[s] == generation ? isl[s] : -1;
	}

	// ---- how it goes -------------------------------------------------------------------------------------------------------------

	/**
	 * How island {@code i} carries a thing whose own origin is at the world place (px, py, pz) (an entity's feet; a block entity's block corner) and
	 * which stands on the block with the corner (cx, cy, cz): sets {@link #tx} and the rest, the pose {@code translate(t); rotate(q)} to put on the
	 * thing's own pose (its origin at the place the game draws it). Returns false when that moves nothing (the islands not yet moved).
	 */
	public boolean pose(int i, double px, double py, double pz, int cx, int cy, int cz) {
		float rx = (float) (px - ox), ry = (float) (py - oy), rz = (float) (pz - oz);
		cut.applyTo(i, rx, ry, rz, tmp);
		float dx = tmp[0] - rx, dy = tmp[1] - ry, dz = tmp[2] - rz;
		if (crunch > 0.0f) {
			// (the warp snaps each vertex toward the nearest whole coordinate by that share; the block's corner goes where its vertex does, and the thing with it)
			float ax = (float) (cx - ox), ay = (float) (cy - oy), az = (float) (cz - oz);
			cut.applyTo(i, ax, ay, az, tmp2);
			dx += ((float) Math.floor(tmp2[0] + 1.0f) - 0.5f - tmp2[0]) * crunch;
			dy += ((float) Math.floor(tmp2[1] + 0.5f) - tmp2[1]) * crunch;
			dz += ((float) Math.floor(tmp2[2] + 1.0f) - 0.5f - tmp2[2]) * crunch;
		}
		cut.turnTo(i, q, 0);
		tx = dx;
		ty = dy;
		tz = dz;
		qx = q[0];
		qy = q[1];
		qz = q[2];
		qw = q[3];
		return Math.abs(dx) + Math.abs(dy) + Math.abs(dz) > STILL || Math.abs(qx) + Math.abs(qy) + Math.abs(qz) > STILL;
	}

	/**
	 * Where the world point (x, y, z) of island {@code i} is drawn now (a point of a thing standing on the block with corner (cx, cy, cz), for the
	 * culling): sets {@link #wx}, {@link #wy}, {@link #wz} (and the pose's fields, as {@link #pose}).
	 */
	public void moved(int i, double x, double y, double z, int cx, int cy, int cz) {
		pose(i, x, y, z, cx, cy, cz);
		wx = x + tx;
		wy = y + ty;
		wz = z + tz;
	}

	/**
	 * Where a camera at the world place (x, y, z) would be if island {@code i}'s land lay as it did: sets {@link #wx}, {@link #wy}, {@link #wz}.
	 * The island's move is rigid, so how far a thing it carries is from the camera is how far its unmoved place is from this one (the
	 * entities' own distance tests, which keep to the unmoved place, are asked with it).
	 */
	public void unmoved(int i, double x, double y, double z) {
		cut.unapplyTo(i, (float) (x - ox), (float) (y - oy), (float) (z - oz), tmp);
		wx = ox + tmp[0];
		wy = oy + tmp[1];
		wz = oz + tmp[2];
	}

	// ---- the memory --------------------------------------------------------------------------------------------------------------

	private static final int EMPTY = Integer.MIN_VALUE;
	private int[] keys = newKeys(256);
	private int[] bxs = new int[256], bzs = new int[256], isl = new int[256], gens = new int[256], stamps = new int[256];
	private double[] ys = new double[256];
	private Object[] refs = new Object[256];
	private int used;

	private static int[] newKeys(int n) {
		int[] k = new int[n];
		Arrays.fill(k, EMPTY);
		return k;
	}

	private static int mix(int id) {
		int h = id * 0x9E3779B1;
		return h ^ (h >>> 15);
	}

	private int find(int id) {
		int mask = keys.length - 1;
		for (int s = mix(id) & mask; keys[s] != EMPTY; s = (s + 1) & mask) {
			if (keys[s] == id) {
				return s;
			}
		}
		return -1;
	}

	private void put(int id, Object who, int bx, int bz, double y, int island) {
		int s = find(id);
		if (s < 0) {
			if ((used + 1) * 2 > keys.length) {
				grow();
			}
			int mask = keys.length - 1;
			s = mix(id) & mask;
			while (keys[s] != EMPTY) {
				s = (s + 1) & mask;
			}
			keys[s] = id;
			used++;
		}
		refs[s] = who;
		bxs[s] = bx;
		bzs[s] = bz;
		ys[s] = y;
		isl[s] = island;
		gens[s] = generation;
		stamps[s] = frame;
	}

	private void grow() {
		rebuild(keys.length * 2, Integer.MIN_VALUE);
	}

	/** Entities not asked of for {@link #KEEP} frames are forgotten. */
	private void purge() {
		rebuild(keys.length, frame - KEEP);
	}

	private void rebuild(int size, int keepFrom) {
		int[] ok = keys, obx = bxs, obz = bzs, oi = isl, og = gens, os = stamps;
		double[] oy = ys;
		Object[] orf = refs;
		keys = newKeys(size);
		bxs = new int[size];
		bzs = new int[size];
		isl = new int[size];
		gens = new int[size];
		stamps = new int[size];
		ys = new double[size];
		refs = new Object[size];
		used = 0;
		int mask = size - 1;
		for (int n = 0; n < ok.length; n++) {
			if (ok[n] == EMPTY || os[n] < keepFrom) {
				continue;
			}
			int s = mix(ok[n]) & mask;
			while (keys[s] != EMPTY) {
				s = (s + 1) & mask;
			}
			keys[s] = ok[n];
			bxs[s] = obx[n];
			bzs[s] = obz[n];
			isl[s] = oi[n];
			gens[s] = og[n];
			stamps[s] = os[n];
			ys[s] = oy[n];
			refs[s] = orf[n];
			used++;
		}
	}

	/** How many entities the memory holds (the tests). */
	public int remembered() {
		return used;
	}
}
