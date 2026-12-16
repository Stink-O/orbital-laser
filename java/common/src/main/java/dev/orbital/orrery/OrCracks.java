package dev.orbital.orrery;

import dev.orbital.util.RustMath;
import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;

/**
 * The Orrery's cracks, running along themselves (or_cracks.rs): from the strike's middle a few jagged splits run out to the first
 * island's bounds, and from there the fracture runs along the bounds of the islands, forking where they meet, here racing and
 * there stalling, with small splits breaking off it into the land. Worked out once a strike by the server ({@link Walk}: a part a
 * stage, then {@code finish}); the pass draws it from {@link Cracks#words} and {@link Cracks#segs}, the real cracks are cut in the
 * order {@link Cracks#cutAt} gives, and the rubble jumps from the lips as it passes ({@code OrDebris.lips}).
 *
 * <p><b>Owner: package C.</b> The constants and the two classes' shape are <b>frozen</b> (stage 0). Written from {@code or_cracks.rs}, line
 * for line: the walk and its Dijkstra, the same hashes and noise ({@code OrGeo.h}, {@code OrGeo.vn}), the same f32 sine and cosine
 * ({@code OrMath}) as {@code OrGeo}, so a walk over a geo gives the Rust's words and splits to the bit (OrCracksTest holds it to the
 * golden dumps' pass words, for both seeds and the three played cases). On a client only what the pass reads is there: {@link Cracks#ofFacts} builds one from the CRACKS fact
 * ({@code segs}, {@code words}); {@code arrive}, {@code cutAt}, {@code lip}, {@code owner} and {@code edge} are the server's.
 * Coordinates are from the origin, a column at each whole x, z, walked on every other column.
 */
public final class OrCracks {
	private OrCracks() {}

	/** The walk's grid: every {@code GAP}th column from -HALF to HALF, {@code SIDE} a row. */
	public static final int HALF = (int) (OrGeo.OR_R + 10.0f), GAP = 2, SIDE = 2 * HALF / GAP + 1;
	/** When the first split opens, when the first island is cut round, and when the last of the cracks is open. */
	public static final float FROM = 0.42f, CORE_BY = 1.3f, TO = 2.3f;
	/** The real cracks go in no sooner than this and no later than this. */
	public static final float CUT_FROM = 0.75f, CUT_TO = 2.5f;
	/** The map's bytes: this many seconds in 254 steps (255: never). */
	public static final float SPAN = 3.2f;
	/** The splits given the pass besides the islands' bounds, and the floats each: x0, z0, x1, z1, when at each end, how wide at each end (0: a point). */
	public static final int SEGS = 128, SEG = 8;
	/** How many stages the grid is looked at in. */
	public static final int PARTS = 2;

	/** The grid point nearest column (x, z), or -1 outside it. */
	public static int index(int x, int z) {
		if (Math.abs(x) > HALF || Math.abs(z) > HALF) {
			return -1;
		}
		return ((z + HALF + GAP / 2) / GAP) * SIDE + ((x + HALF + GAP / 2) / GAP);
	}

	/** The column of grid point i: {x, z}. */
	public static int[] column(int i) {
		return new int[] {(i % SIDE) * GAP - HALF, (i / SIDE) * GAP - HALF};
	}

	/** The walk's grid cells' source: {@code OrGeo.cell2} (a seam for the test). */
	@FunctionalInterface
	interface Cells {
		OrGeo.Cell2 cell2(float x, float z);
	}

	private static final int SPOKES = 5, TWIGS = 31;
	private static final float TAU = (float) (2.0 * Math.PI);

	private static float atan2(float y, float x) {
		return (float) StrictMath.atan2(y, x);
	}

	/** The walk under way: each column's two nearest islands and how far it is from their bound, a part at a time. */
	public static final class Walk {
		/** The two islands nearest each grid point (255: none) and how far it is from their bound (MAX: not in the disc). */
		private final int[] idA = new int[SIDE * SIDE], idB = new int[SIDE * SIDE];
		private final float[] edge = new float[SIDE * SIDE];

		/** A new walk. */
		public Walk() {
			java.util.Arrays.fill(idA, 255);
			java.util.Arrays.fill(idB, 255);
			java.util.Arrays.fill(edge, Float.MAX_VALUE);
		}

		/** Part {@code part} of {@link #PARTS} of the grid looked at. */
		public void part(OrGeo g, int part) {
			part(g::cell2, part);
		}

		void part(Cells cells, int part) {
			for (int row = part; row < SIDE; row += PARTS) {
				for (int k = row * SIDE; k < (row + 1) * SIDE; k++) {
					int[] c = column(k);
					if (c[0] * c[0] + c[1] * c[1] > HALF * HALF) {
						continue;
					}
					OrGeo.Cell2 cell = cells.cell2((float) c[0], (float) c[1]);
					if (cell == null) {
						continue;
					}
					idA[k] = cell.island();
					idB[k] = cell.other();
					edge[k] = cell.edge();
				}
			}
		}

		/** The fracture run through them. */
		public Cracks finish(OrGeo g) {
			return finish(g.seed, g.seeds);
		}

		Cracks finish(int seed, float[][] seeds) {
			int n = SIDE * SIDE;
			boolean[] crack = new boolean[n], net = new boolean[n], spoke = new boolean[n];
			for (int k = 0; k < n; k++) {
				crack[k] = edge[k] < OrGeo.OR_CRACK;
				net[k] = crack[k];
			}

			// ---- the splits from the middle out to the first island's bounds, jagged
			List<List<float[]>> lines = new ArrayList<>();
			float first = OrGeo.h(seed, 0, 5, 80) * TAU;
			for (int s = 0; s < SPOKES; s++) {
				float a = first + ((float) s + 0.5f * (OrGeo.h(seed, s, 5, 81) - 0.5f)) * TAU / (float) SPOKES;
				float c = OrMath.cos(a), sn = OrMath.sin(a);
				List<float[]> line = new ArrayList<>();
				line.add(new float[] {0.0f, 0.0f});
				float r = 0.0f, last = 0.0f;
				while (r < 46.0f) {
					r += 1.0f;
					float off = (OrGeo.vn(seed, r / 4.2f, (float) s * 7.1f, 82) - 0.5f) * 7.5f * Math.min(r / 6.0f, 1.0f);
					float[] p = {c * r - sn * off, sn * r + c * off};
					int x = (int) RustMath.roundF(p[0]), z = (int) RustMath.roundF(p[1]);
					int k = index(x, z);
					if (k < 0) {
						break;
					}
					int[][] dd = {{0, 0}, {1, 0}, {0, 1}};
					for (int[] d : dd) {
						int m = index(x + d[0], z + d[1]);
						if (m >= 0) {
							if (!net[m]) {
								spoke[m] = true;
							}
							net[m] = true;
						}
					}
					boolean met = edge[k] < 1.2f;
					if (r - last >= 3.0f || met) {
						line.add(p);
						last = r;
					}
					if (met) {
						break;
					}
				}
				lines.add(line);
			}

			// ---- the fracture walked out from the middle: each bound its own speed, and patches that hold it up
			float[] dist = new float[n];
			java.util.Arrays.fill(dist, Float.MAX_VALUE);
			// (a min-heap on (key, column) as the Rust's BinaryHeap<Reverse<(u32, u32)>>: the key in the high half)
			PriorityQueue<Long> heap = new PriorityQueue<>();
			int mid = index(0, 0);
			if (mid >= 0) {
				net[mid] = true;
				dist[mid] = 0.0f;
				heap.add((long) mid);
			}
			final int[][] around = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
			final float[] len = {1.0f, 1.0f, 1.0f, 1.0f, 1.414f, 1.414f, 1.414f, 1.414f};
			while (!heap.isEmpty()) {
				long top = heap.poll();
				long key = top >>> 32;
				int k = (int) (top & 0xFFFFFFFFL);
				if (key > (long) (dist[k] * 256.0f)) {
					continue;
				}
				int[] c = column(k);
				for (int q = 0; q < 8; q++) {
					int m = index(c[0] + around[q][0] * GAP, c[1] + around[q][1] * GAP);
					if (m < 0 || !net[m]) {
						continue;
					}
					float d = dist[k] + len[q] * slowness(seed, spoke, m);
					if (d < dist[m]) {
						dist[m] = d;
						heap.add(((long) (int) (d * 256.0f) << 32) | (long) m);
					}
				}
			}

			// ---- the walk's distances into seconds: the first island cut round by CORE_BY, all of it by TO
			float core = 1.0f;
			List<Float> all = new ArrayList<>();
			for (int k = 0; k < n; k++) {
				if (dist[k] == Float.MAX_VALUE) {
					continue;
				}
				all.add(dist[k]);
				if (crack[k] && (idA[k] == 0 || idB[k] == 0)) {
					core = Math.max(core, dist[k]);
				}
			}
			all.sort(OrGeo::cmp);
			float most = Math.max(all.isEmpty() ? core * 2.0f : all.get(Math.max(all.size() - 1, 0) * 99 / 100), core + 1.0f);
			final float coreD = core, mostD = most;
			// ---- every other column given the nearest crack's time
			float[] arrive = new float[n];
			java.util.Arrays.fill(arrive, Float.MAX_VALUE);
			int[] far = new int[n];
			java.util.Arrays.fill(far, 255);
			int[] queue = new int[n];
			int head = 0, tail = 0;
			for (int k = 0; k < n; k++) {
				if (dist[k] < Float.MAX_VALUE) {
					arrive[k] = when(dist[k], coreD, mostD);
					far[k] = 0;
					queue[tail++] = k;
				}
			}
			final int[][] four = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
			while (head < tail) {
				int k = queue[head++];
				int[] c = column(k);
				for (int[] d : four) {
					int m = index(c[0] + d[0] * GAP, c[1] + d[1] * GAP);
					if (m < 0) {
						continue;
					}
					int[] mc = column(m);
					if (far[m] == 255 && mc[0] * mc[0] + mc[1] * mc[1] <= HALF * HALF) {
						far[m] = Math.min(far[k] + 1, 254);
						arrive[m] = arrive[k];
						queue[tail++] = m;
					}
				}
			}
			int[] words = new int[(n + 3) / 4];
			for (int w = 0; w < words.length; w++) {
				int out = 0;
				for (int b = 0; b < 4; b++) {
					int at = w * 4 + b;
					float a = at < n ? arrive[at] : Float.MAX_VALUE;
					int bits = a == Float.MAX_VALUE ? 255 : (int) RustMath.clampF(RustMath.roundF(a / SPAN * 254.0f), 0.0f, 254.0f);
					out |= bits << (8 * b);
				}
				words[w] = out;
			}

			// ---- the splits for the pass: the ones from the middle, then small ones breaking off the bounds into the land
			List<float[]> segs = new ArrayList<>(SEGS);
			for (List<float[]> line : lines) {
				float before = FROM;
				for (int m = 0; m + 1 < line.size(); m++) {
					float[] a = line.get(m), b = line.get(m + 1);
					float after = Math.max(arriveAt(arrive, b[0], b[1]), before);
					if (segs.size() < SEGS) {
						segs.add(new float[] {a[0], a[1], b[0], b[1], before, after, wide(m), wide(m + 1)});
					}
					before = after;
				}
			}
			List<int[]> roots = new ArrayList<>();
			for (int tries = 0; tries < 5000; tries++) {
				if (roots.size() >= TWIGS || segs.size() + 3 > SEGS) {
					break;
				}
				int k = Math.min((int) (OrGeo.h(seed, tries, 9, 85) * (float) n), n - 1);
				if (!crack[k] || edge[k] > 1.0f || arrive[k] == Float.MAX_VALUE) {
					continue;
				}
				int[] c = column(k);
				int x = c[0], z = c[1];
				int i = idA[k];
				boolean near = false;
				for (int[] r : roots) {
					if ((r[0] - x) * (r[0] - x) + (r[1] - z) * (r[1] - z) < 81) {
						near = true;
						break;
					}
				}
				if (i >= OrGeo.OR_N || near) {
					continue;
				}
				roots.add(new int[] {x, z});
				// (into its island's middle, more or less, bending as it goes and drawn out to a point)
				float[] s = seeds[i];
				float a = atan2(s[1] - (float) z, s[0] - (float) x) + (OrGeo.h(seed, tries, 9, 86) - 0.5f) * 2.2f;
				float px = (float) x, pz = (float) z;
				float t = arrive[k] + 0.03f;
				float size = 0.6f + 0.8f * OrGeo.h(seed, tries, 9, 93);
				float[][] taper = {{0.55f, 0.34f}, {0.34f, 0.18f}, {0.18f, 0.0f}};
				for (int m = 0; m < 3; m++) {
					float length = (1.6f + 2.6f * OrGeo.h(seed, tries, m, 87)) * size;
					float qx = px + OrMath.cos(a) * length, qz = pz + OrMath.sin(a) * length;
					segs.add(new float[] {px, pz, qx, qz, t, t + 0.08f, taper[m][0] * size, taper[m][1] * size});
					px = qx;
					pz = qz;
					t = t + 0.08f;
					a += (OrGeo.h(seed, tries, m, 88) - 0.5f) * 2.0f;
				}
			}
			float[] flat = new float[segs.size() * SEG];
			for (int k = 0; k < segs.size(); k++) {
				System.arraycopy(segs.get(k), 0, flat, k * SEG, SEG);
			}
			byte[] owner = new byte[n];
			for (int k = 0; k < n; k++) {
				owner[k] = (byte) idA[k];
			}
			return new Cracks(flat, words, owner, edge.clone(), crack, arrive, far);
		}

		/** How wide the m-th piece of a split is at its start: 0.95, narrowing to 0.53 by the sixth. */
		private static float wide(int m) {
			return 0.95f - 0.07f * (float) Math.min(m, 6);
		}

		/** The walk's distance in seconds: the first island cut round by {@code CORE_BY}, all of it by {@code TO}. */
		private static float when(float d, float core, float most) {
			if (d <= core) {
				return FROM + (CORE_BY - FROM) * d / core;
			}
			return CORE_BY + (TO - CORE_BY) * Math.min((d - core) / (most - core), 1.0f);
		}

		/** When the fracture reaches the column nearest (x, z): {@code TO} where there is none. */
		private static float arriveAt(float[] arrive, float x, float z) {
			int k = index((int) RustMath.roundF(x), (int) RustMath.roundF(z));
			return k < 0 ? TO : Math.min(arrive[k], TO);
		}

		/** How slowly the fracture crosses column k: each bound its own speed, patches that hold it up, and some ways out racing far ahead of others (a ragged front, nowhere a ring). */
		private float slowness(int seed, boolean[] spoke, int k) {
			int[] c = column(k);
			int x = c[0], z = c[1];
			if (spoke[k]) {
				return 0.8f;
			}
			int i = idA[k], j = idB[k];
			float pair = OrGeo.h(seed, Math.min(i, j), Math.max(i, j), 83);
			float patch = OrGeo.vn(seed, (float) x / 6.0f, (float) z / 6.0f, 84);
			float way = atan2((float) z, (float) x) * (5.0f / TAU);
			way = way + (OrGeo.vn(seed, (float) x / 23.0f, (float) z / 23.0f, 89) - 0.5f);
			int a = (int) Math.floor(way);
			float f = way - (float) Math.floor(way);
			float lobe = OrGeo.h(seed, Math.floorMod(a, 5), 6, 90) * (1.0f - f) + OrGeo.h(seed, Math.floorMod(a + 1, 5), 6, 90) * f;
			return (0.4f + 1.2f * pair) * (0.4f + 2.2f * patch * patch) * (0.3f + 2.6f * lobe * lobe);
		}
	}

	/** The cracks of a strike. */
	public static final class Cracks {
		/** The splits besides the islands' bounds ({@link #SEG} floats each, flat). */
		public final float[] segs;
		/** When the fracture reaches each column as the pass reads it, four columns a word ({@code OrWords.MAP_WORDS}). */
		public final int[] words;
		/** What the walk saw at each grid point: the island whose cell it is in (255: none) and how far from its bound. Server only (null on a client). */
		public final byte[] owner;
		public final float[] edge;
		/** The columns the cracks run in, when the fracture reaches each (or the nearest crack column to it, MAX where it does not), and how many columns off that is (255: not reached). Server only. */
		private final boolean[] crack;
		private final float[] arrive;
		private final int[] far;

		public Cracks(float[] segs, int[] words, byte[] owner, float[] edge) {
			this(segs, words, owner, edge, null, null, null);
		}

		/** The server's: with what {@link #arrive}, {@link #cutAt} and {@link #lip} read. */
		Cracks(float[] segs, int[] words, byte[] owner, float[] edge, boolean[] crack, float[] arrive, int[] far) {
			this.segs = segs;
			this.words = words;
			this.owner = owner;
			this.edge = edge;
			this.crack = crack;
			this.arrive = arrive;
			this.far = far;
		}

		/** What a client has of them: the pass's two arrays (the CRACKS fact). */
		public static Cracks ofFacts(float[] segs, int[] words) {
			return new Cracks(segs, words, null, null);
		}

		private void server(String what) {
			if (crack == null) {
				throw new IllegalStateException("Cracks." + what + " is the server's: a client has only what the pass reads (the CRACKS fact)");
			}
		}

		/** When the fracture reaches column (x, z), or the crack nearest it. Server only. */
		public float arrive(int x, int z) {
			server("arrive");
			int k = index(x, z);
			return k >= 0 && arrive[k] < Float.MAX_VALUE ? arrive[k] : TO;
		}

		/** When column (x, z) of the disc is cut in the world: just after the fracture is there, a crack's own first and the gap under an island creeping in from them. Server only. */
		public float cutAt(int x, int z) {
			server("cutAt");
			int k = index(x, z);
			int f = k >= 0 ? Math.min(far[k], 12) : 0;
			return RustMath.clampF(arrive(x, z) + 0.15f + 0.016f * (float) f, CUT_FROM, CUT_TO);
		}

		/** The lip of the crack out from {@code from} the way of angle {@code a}: {x, z}. Server only. */
		public float[] lip(float[] from, float a) {
			server("lip");
			float c = OrMath.cos(a), s = OrMath.sin(a);
			float r = 5.0f;
			while (r < 40.0f) {
				float px = from[0] + c * r, pz = from[1] + s * r;
				int k = index((int) RustMath.roundF(px), (int) RustMath.roundF(pz));
				if (k < 0 || crack[k]) {
					return new float[] {px, pz};
				}
				r += 1.0f;
			}
			return new float[] {from[0] + c * 18.0f, from[1] + s * 18.0f};
		}
	}
}
