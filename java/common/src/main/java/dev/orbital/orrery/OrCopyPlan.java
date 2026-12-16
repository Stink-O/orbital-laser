package dev.orbital.orrery;

import java.util.Arrays;

/**
 * Which chunks the Orrery's saved copy of the land is made of (job W2, 2026-12-11): the plain arithmetic the server and the client share,
 * so that the client knows exactly what the server will send a viewer without asking.
 *
 * <p>The islands are torn from the land within {@link OrReach#DISC_R} of the target's column. A client that has not got those chunks (the
 * target is far off, or the render distance is small) is sent them as a copy ({@code OrCopyNet}), meshes them and draws them where they
 * lie, with the warp, so an island is the game's own land with its underside and its textures. Three kinds of chunk:
 * <ul>
 * <li><b>draw</b>: a chunk that touches the disc (any block of it within {@link #DRAW_R} of the target's column): meshed and drawn;</li>
 * <li><b>pad</b>: the ring of chunks round the draw chunks, sent only so that the faces, the ambient occlusion, the light and the
 * biome blend at a draw chunk's edge are the game's (never meshed);</li>
 * <li><b>ext</b>: a chunk further out, up to {@link #EXT_R}, where the swap burns the land and the islands stamp it: sent only as it
 * changes after the cuts, so the new land shows in the copy as it does in the real chunks.</li>
 * </ul>
 * <b>Owner: job W2.</b> Plain Java (no game classes), tested by {@code OrCopyPlanTest}.
 */
public final class OrCopyPlan {
	private OrCopyPlan() {}

	/** A chunk touching the disc by this much is drawn: the disc's radius and a block of room. */
	public static final double DRAW_R = OrReach.DISC_R + 2.0;
	/** The farthest a chunk's nearest block lies from the target's column for the copy to follow its changes (the swap's burnt ring is 124 out, the stamps further). */
	public static final double EXT_R = Double.parseDouble(System.getProperty("orbital.orrery.copy.ext", "150"));

	public static final int F_DRAW = 1, F_EXT = 2;

	/** A chunk's key: x in the low half, z in the high half (as {@code ChunkPos.pack}). */
	public static long key(int cx, int cz) {
		return (cx & 0xFFFFFFFFL) | ((long) cz << 32);
	}

	public static int keyX(long key) {
		return (int) key;
	}

	public static int keyZ(long key) {
		return (int) (key >> 32);
	}

	/** How far the nearest block of chunk (cx, cz) lies from the point (px, pz), blocks (0 inside it). */
	public static double nearest(int cx, int cz, double px, double pz) {
		double x0 = cx * 16.0, z0 = cz * 16.0;
		double dx = px < x0 ? x0 - px : px > x0 + 16.0 ? px - (x0 + 16.0) : 0.0;
		double dz = pz < z0 ? z0 - pz : pz > z0 + 16.0 ? pz - (z0 + 16.0) : 0.0;
		return Math.hypot(dx, dz);
	}

	/** Whether chunk (cx, cz) touches the disc round (px, pz): drawn from its copy. */
	public static boolean draws(int cx, int cz, double px, double pz) {
		return nearest(cx, cz, px, pz) <= DRAW_R;
	}

	/** Whether chunk (cx, cz) is where the copy follows the land's changes (draw chunks and the ring of {@link #EXT_R}). */
	public static boolean ext(int cx, int cz, double px, double pz) {
		return nearest(cx, cz, px, pz) <= EXT_R;
	}

	/**
	 * What the copy is made of at first: every draw chunk and the pad ring round them, nearest the middle first (so a chunk's neighbours come
	 * together), as keys; {@link #isDraw} tells which are drawn.
	 */
	public static long[] initial(double px, double pz) {
		int cx0 = (int) Math.floor((px - DRAW_R) / 16.0) - 1, cx1 = (int) Math.floor((px + DRAW_R) / 16.0) + 1;
		int cz0 = (int) Math.floor((pz - DRAW_R) / 16.0) - 1, cz1 = (int) Math.floor((pz + DRAW_R) / 16.0) + 1;
		long[] out = new long[(cx1 - cx0 + 1) * (cz1 - cz0 + 1)];
		int n = 0;
		for (int x = cx0; x <= cx1; x++) {
			for (int z = cz0; z <= cz1; z++) {
				if (isInitial(x, z, px, pz)) {
					out[n++] = key(x, z);
				}
			}
		}
		long[] sorted = Arrays.copyOf(out, n);
		final double fx = px, fz = pz;
		return Arrays.stream(sorted).boxed()
				.sorted((a, b) -> Double.compare(centreDist(a, fx, fz), centreDist(b, fx, fz)))
				.mapToLong(Long::longValue).toArray();
	}

	private static double centreDist(long k, double px, double pz) {
		return Math.hypot(keyX(k) * 16.0 + 8.0 - px, keyZ(k) * 16.0 + 8.0 - pz);
	}

	/** Whether chunk (cx, cz) is in {@link #initial}: a draw chunk or one of the ring round them. */
	public static boolean isInitial(int cx, int cz, double px, double pz) {
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (draws(cx + dx, cz + dz, px, pz)) {
					return true;
				}
			}
		}
		return false;
	}

	/** The flags a chunk is sent with: {@link #F_DRAW} when it touches the disc, {@link #F_EXT} when it lies further out (changes only). */
	public static int flags(int cx, int cz, double px, double pz) {
		return draws(cx, cz, px, pz) ? F_DRAW : ext(cx, cz, px, pz) && !isInitial(cx, cz, px, pz) ? F_DRAW | F_EXT : 0;
	}

	/** Whether a chunk sent with these flags is meshed and drawn. */
	public static boolean isDraw(int flags) {
		return (flags & F_DRAW) != 0;
	}

	/** Whether chunk (cx, cz) is part of the copy at all: sent at first, or later as it changes. */
	public static boolean covers(int cx, int cz, double px, double pz) {
		return isInitial(cx, cz, px, pz) || ext(cx, cz, px, pz);
	}
}
