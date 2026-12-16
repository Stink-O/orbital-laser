package dev.orbital.orrery;

import dev.orbital.Plan;
import dev.orbital.util.RustMath;

/**
 * The islands' shadows (or_shadow.rs): what each island's real outline, hills and trees and underside cast in the star's light. One
 * map for the whole disc, on the crack walk's own grid (every second column), one word a grid point, baked once from what is known
 * of the land: whose cell it is ({@code OrGeo.cell}), how far from the bound, how low the island hangs there ({@code OrGeo.bottom}) and
 * how high what stands on it reaches (the land as it stood, trees included, read before the cracks are cut).
 *
 * <p>A word: bits 0..5 the island (31: none), 5..12 the distance from its bound in eighths (to 15.9), 12..20 its underside from the
 * island's base in quarters (from -16), 20..32 its top from the base in quarters (to 1023); {@link #unpack}. The pass reads it at
 * {@code OrWords.SH_AT}, and each island's pose at {@code SH_POSE_AT}, {@code SH_POSE} floats an island: its turn (x, y, z, w), where
 * its pivot lay (x, y, z), how far out its cells reach, and its lowest and highest points, then padding.
 *
 * <p><b>Owner: package B.</b> Frozen shape (stage 0). The baked map is a fact
 * (SHADE), sent whole; {@link Shade#poses} is the client's, once a frame.
 */
public final class OrShadow {
	private OrShadow() {}

	/** How many stages the map is baked in. */
	public static final int PARTS = 3;
	/** Where the poses and the map begin in the pass's words, and their sizes (the shader's {@code OP_SH_*}). */
	public static final int POSE_AT = OrWords.SH_POSE_AT, POSE = OrWords.SH_POSE, AT = OrWords.SH_AT, CELLS = OrWords.SH_CELLS;
	/** The island bits of a word that name none. */
	public static final int NONE = 31;

	/** The height of the highest block of column (x, z) from the origin, where it was read; NaN where it was not (the island's flat default then). */
	@FunctionalInterface
	public interface Top {
		float at(int x, int z);
	}

	/** The baked map and the bounds of each island's cells. */
	public static final class Shade {
		/** The map, one packed word a grid point ({@code CELLS}); the facts' SHADE part. */
		public final int[] words;
		/** Per island: how far its cells reach from its pivot (across), its lowest and highest point (flat: 3 floats an island); the facts' SHADE part. */
		public final float[] reach;
		/** How many grid points had their top read, and how many fell back to the flat one (server only, for the log). */
		public int read, flat;

		/** A map with nothing baked (the Rust's {@code Shade::new}): every word names no island, 127 eighths out; each island's reach (0, max, min). */
		public Shade() {
			this(new int[CELLS], new float[OrGeo.OR_N * 3]);
			java.util.Arrays.fill(words, NONE | (127 << 5));
			for (int i = 0; i < OrGeo.OR_N; i++) {
				reach[3 * i + 1] = Float.MAX_VALUE;
				reach[3 * i + 2] = -Float.MAX_VALUE;
			}
		}

		/** What a client has: the SHADE fact. */
		public Shade(int[] words, float[] reach) {
			this.words = words;
			this.reach = reach;
		}

		/** Part {@code part} of {@link #PARTS} of the grid baked. Server only. */
		public void part(OrGeo g, OrCracks.Cracks c, Top top, int part) {
			for (int k = part; k < CELLS; k += PARTS) {
				int[] xz = OrCracks.column(k);
				int x = xz[0], z = xz[1];
				int owner = c.owner[k] & 0xFF;
				if (owner >= OrGeo.OR_N) {
					// (none: beyond the rim, how far beyond it)
					float w = warpRadius(g, x, z);
					float out = Math.max(w - OrGeo.OR_R, 0.0f);
					words[k] = NONE | (RustMath.u32(RustMath.clampF(RustMath.roundF(out * 8.0f), 0.0f, 127.0f)) << 5);
					continue;
				}
				float edge = c.edge[k];
				float fx = x, fz = z;
				float base = g.base[owner];
				float bottom = g.bottom(owner, fx, fz, edge);
				float got = top.at(x, z);
				boolean seen = !Float.isNaN(got);
				if (edge >= OrGeo.OR_CRACK) {
					if (seen) {
						read++;
					} else {
						flat++;
					}
				}
				float high = Math.max(seen ? got : base + OrGeo.OR_THICK + 2.0f, bottom + 1.0f);
				int e = RustMath.u32(RustMath.clampF(RustMath.roundF(edge * 8.0f), 0.0f, 127.0f));
				int b = RustMath.u32(RustMath.clampF(RustMath.roundF((bottom - base + 16.0f) * 4.0f), 0.0f, 255.0f));
				int t = RustMath.u32(RustMath.clampF(RustMath.roundF((high - base) * 4.0f), 0.0f, 4095.0f));
				words[k] = owner | e << 5 | b << 12 | t << 20;
				// (only the columns that stay island: not a crack's, which are cut away)
				if (edge >= OrGeo.OR_CRACK) {
					float[] s = g.seeds[owner];
					float dx = fx - s[0], dz = fz - s[1];
					float r = (float) Math.sqrt(dx * dx + dz * dz);
					reach[3 * owner] = Math.max(reach[3 * owner], r);
					reach[3 * owner + 1] = Math.min(reach[3 * owner + 1], bottom);
					reach[3 * owner + 2] = Math.max(reach[3 * owner + 2], high);
				}
			}
		}

		/** What was baked, for the log: tops read and not, and per island its base, cells, mean thickness and highest point. Server only. */
		public String summary(OrGeo g) {
			int[] cells = new int[OrGeo.OR_N];
			float[] thick = new float[OrGeo.OR_N];
			for (int w : words) {
				float[] u = unpack(w);
				if (u[0] >= 0 && u[1] >= OrGeo.OR_CRACK) {
					cells[(int) u[0]]++;
					thick[(int) u[0]] += u[3] - u[2];
				}
			}
			StringBuilder per = new StringBuilder();
			for (int i = 0; i < OrGeo.OR_N; i++) {
				if (i > 0) {
					per.append("; ");
				}
				per.append(i).append(':').append(cells[i]).append("c base ").append(Math.round(g.base[i])).append(" thick ")
						.append(Plan.f1(thick[i] / Math.max(cells[i], 1))).append(" top ").append(Plan.f1(reach[3 * i + 2]));
			}
			return read + " tops read, " + flat + " flat; " + per;
		}

		/**
		 * The pass's pose block at t, and the map after it: appended to {@code out} as the Rust's {@code poses} does (it is first cut or
		 * filled to {@link #POSE_AT}); {@code qs[i]} island i's turn now.
		 */
		public void poses(OrGeo g, float[][] qs, OrBuf out) {
			out.resize(POSE_AT);
			for (int i = 0; i < OrGeo.OR_N; i++) {
				float[] p = g.pivot(i);
				float r = reach[3 * i], lo = reach[3 * i + 1], hi = reach[3 * i + 2];
				if (lo > hi) {
					lo = p[1] - 8.0f;
					hi = p[1] + 8.0f;
				}
				out.pushF(qs[i][0], qs[i][1], qs[i][2], qs[i][3], p[0], p[1], p[2], r + 1.5f, lo - 0.5f, hi + 0.5f, 0.0f, 0.0f);
			}
			out.resize(AT);
			out.extend(words);
		}
	}

	/** How far out from the middle the warped point of column (x, z) is (as {@code OrGeo.cell} measures it). */
	private static float warpRadius(OrGeo g, int x, int z) {
		float[] w = OrGeo.warped(g.seed, (float) x, (float) z);
		return (float) Math.sqrt(w[0] * w[0] + w[1] * w[1]);
	}

	/** What a word says: {island (-1: none), distance from its bound, its underside from the base, its top from the base}. */
	public static float[] unpack(int w) {
		int own = w & 31;
		return new float[] {own < OrGeo.OR_N ? own : -1, ((w >>> 5) & 127) * 0.125f, ((w >>> 12) & 255) * 0.25f - 16.0f, (w >>> 20) * 0.25f};
	}
}
