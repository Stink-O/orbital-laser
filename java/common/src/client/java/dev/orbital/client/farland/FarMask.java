package dev.orbital.client.farland;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;

/**
 * Where the game has drawn its own terrain, chunk by chunk round the camera: what the far land leaves out (FarLandDraw's `uM`). Kyle,
 * testing 0.6.0 with FAR LAND: ALWAYS and no Distant Horizons (2026-12-12): "the far lands tends to unload earlier than the chunks are
 * loading": the far land was cut by a fixed cylinder at the render distance, which took the game to have drawn every chunk inside it,
 * and just after joining, flying fast or after a teleport it has not, so the sky showed in a band between the near chunks and the far
 * land and in a disc round the player. Now it is cut only over the chunks whose land the game really holds meshed, as the Orrery's saved
 * copy clips Distant Horizons' land by the chunks it draws (CopyClient.clipMask), and everywhere else the far land stands in.
 *
 * <p>Each chunk of a square `side` chunks across round the camera's chunk is 0 (the far land shows there) to 1 (the game's land is there:
 * none of the far land), one byte a chunk ({@link #bytes}, row z, column x, from the chunk {@link #x0}, {@link #z0}). A chunk the game has
 * just drawn goes from 0 to 1 over {@link #FADE} seconds (the far land fades out over it, no pop); one the game no longer draws (unloaded,
 * out of the render distance) goes to 0 at once, so no hole is ever left. Plain Java but for the {@link Probe} (FarMaskProbe asks the game
 * or Sodium), so FarMaskTest plays it.
 */
final class FarMask {
	/** How long the far land takes to give way to a chunk the game has just drawn (s). */
	static final float FADE = 0.6f;

	/** Whether the game draws its own land at chunk (cx, cz) now. */
	interface Probe {
		boolean drawn(int cx, int cz);

		/** For a chunk seen drawn before: whether it may still be (cheap: the client still holds it). Asked in full every {@link #RECHECK} frames. */
		default boolean stillDrawn(int cx, int cz) {
			return drawn(cx, cz);
		}

		/**
		 * For a chunk the game draws: the lowest top of its columns (a block's y), or {@link #NO_LOW} for none (a chunk with nothing in it:
		 * no far land under it). What the far land under a drawn chunk is sunk to ({@link #low}).
		 */
		default float low(int cx, int cz) {
			return NO_LOW;
		}
	}

	/** No lowest top known: nothing of the far land is drawn under that chunk. */
	static final float NO_LOW = -30000f;

	/** A chunk seen drawn is asked in full once in this many updates (each update a quarter of them), the rest only whether it is still held. */
	static final int RECHECK = 4;
	/** A drawn chunk's lowest top ({@link Probe#low}) is asked again once in this many updates. */
	static final int LOW_EVERY = 32;
	private int frame;

	int side, x0, z0;
	byte[] bytes = new byte[0];
	/**
	 * Each drawn chunk's lowest column top ({@link Probe#low}; {@link #NO_LOW} elsewhere), same layout as {@link #bytes}: the far land is
	 * drawn under a chunk the game has drawn, sunk to there, so it shows through wherever the game's own land there has a hole (a section
	 * not built yet, an empty one) and nowhere else (polish-far, 2026-12-13: the sky-coloured holes).
	 */
	float[] low = new float[0];
	/** Whether {@link #bytes} changed in the last {@link #update} (it then goes on the card again). */
	boolean changed;
	/** When each drawn chunk was first seen drawn (ms; key: {@link #key}), and the same being made this time (swapped after). */
	private Long2LongOpenHashMap since = new Long2LongOpenHashMap(), next = new Long2LongOpenHashMap();

	static long key(int cx, int cz) {
		return (long) cx << 32 | (cz & 0xFFFFFFFFL);
	}

	/** The square's size for a render distance of `rd` chunks: every chunk the game may draw, and one more round it. */
	static int sideFor(int rd) {
		return 2 * (Math.max(2, rd) + 2) + 1;
	}

	/**
	 * The mask made again round the camera's chunk (`camCX`, `camCZ`) for render distance `rd`, at time `nowMs`: each chunk within the
	 * render distance's circle (and one chunk past it) asked of `probe`, the rest 0.
	 */
	void update(Probe probe, int camCX, int camCZ, int rd, long nowMs) {
		int s = sideFor(rd), half = s / 2;
		boolean shifted = false;
		if (s != side) {
			shifted = true;
			side = s;
			bytes = new byte[s * s];
			low = new float[s * s];
			java.util.Arrays.fill(low, NO_LOW);
			changed = true;
		}
		int nx0 = camCX - half, nz0 = camCZ - half;
		if (nx0 != x0 || nz0 != z0) {
			// (the lowest tops kept for the chunks still in the square, moved with it: none asked again)
			if (!shifted) {
				float[] moved = new float[s * s];
				java.util.Arrays.fill(moved, NO_LOW);
				int ox = nx0 - x0, oz = nz0 - z0;
				for (int j = 0; j < s; j++) {
					int oj = j + oz;
					if (oj < 0 || oj >= s) {
						continue;
					}
					for (int i = 0; i < s; i++) {
						int oi = i + ox;
						if (oi >= 0 && oi < s) {
							moved[j * s + i] = low[oj * s + oi];
						}
					}
				}
				low = moved;
			}
			x0 = nx0;
			z0 = nz0;
			changed = true;
		}
		frame++;
		int r = Math.max(2, rd) + 1;
		long r2 = (long) r * r + r; // (a little round, as the game's circle of chunks is)
		for (int j = 0; j < s; j++) {
			int dz = j - half;
			for (int i = 0; i < s; i++) {
				int dx = i - half, cx = x0 + i, cz = z0 + j;
				int v = 0;
				long k = key(cx, cz);
				long t = since.getOrDefault(k, Long.MIN_VALUE);
				boolean in = (long) dx * dx + (long) dz * dz <= r2;
				// (a chunk drawn last time: asked in full a quarter of the time, else only whether the client still holds it, so a chunk
				// that goes is far land again at once and the mask costs a quarter as much)
				// (one not drawn is asked every other time: a chunk the game has just drawn starts fading a frame later at most)
				boolean seen = t != Long.MIN_VALUE, turn = ((cx + cz * 3 + frame) & (RECHECK - 1)) == 0;
				if (in && (seen ? turn ? probe.drawn(cx, cz) : probe.stillDrawn(cx, cz) : ((cx + cz * 3 + frame) & 1) == 0 && probe.drawn(cx, cz))) {
					if (t == Long.MIN_VALUE) {
						t = nowMs;
					}
					next.put(k, t);
					float f = FADE <= 0f ? 1f : Math.min(1f, (nowMs - t) / (FADE * 1000f));
					v = Math.round(f * 255f);
				}
				int n = j * s + i;
				if ((bytes[n] & 0xFF) != v) {
					bytes[n] = (byte) v;
					changed = true;
				}
				// (asked as the chunk is first drawn and one update in LOW_EVERY after (the probe keeps it a while too))
				float lo = v <= 0 ? NO_LOW : shifted || low[n] == NO_LOW || ((cx + cz * 3 + frame) & (LOW_EVERY - 1)) == 0 ? probe.low(cx, cz) : low[n];
				if (low[n] != lo) {
					low[n] = lo;
					changed = true;
				}
			}
		}
		// (a chunk not drawn this time is forgotten: drawn again later, it fades in again)
		Long2LongOpenHashMap was = since;
		since = next;
		next = was;
		next.clear();
	}

	/** The mask's value at chunk (cx, cz), 0..1 (0 outside the square). */
	float at(int cx, int cz) {
		int i = cx - x0, j = cz - z0;
		return i < 0 || j < 0 || i >= side || j >= side ? 0f : (bytes[j * side + i] & 0xFF) / 255f;
	}

	/** How many chunks are wholly the game's (for the log and mcctl). */
	int full() {
		int n = 0;
		for (byte b : bytes) {
			n += (b & 0xFF) == 255 ? 1 : 0;
		}
		return n;
	}

	void clear() {
		since.clear();
		java.util.Arrays.fill(bytes, (byte) 0);
		java.util.Arrays.fill(low, NO_LOW);
		changed = true;
	}
}
