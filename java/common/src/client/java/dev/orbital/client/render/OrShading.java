package dev.orbital.client.render;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * What a box's sides take from the other boxes of its group, which stand still beside it (package E; the fork's
 * {@code gfx/boxes/shading.rs} on its {@code orrery-engine} branch, ported line for line): the world's smooth lighting (its ambient
 * occlusion) from what stands in front of each side, and the block light of those that give light. Worked out once, when the boxes are
 * given; {@code core/orblocks.fsh} reads it for each pixel.
 *
 * <p>The world darkens a block face's corner by the blocks among the four about it in front of the face, and blends the corners across
 * the face. For boxes of any size at any place, the same comes from how much of the two blocks by two about a point, in front of the
 * side, the other boxes fill: equal to the world's for whole blocks, at every point.
 *
 * <p>Plain Java, no game classes ({@code OrShadingTest} runs the fork's own tests, and compares with the fork's code run on the same
 * boxes). One difference from the fork's: where the fork keeps "the biggest 32" or "the brightest 8" of more candidates with an
 * unstable selection, whose pick among equals is not defined, this keeps the same ones in a fixed order (a stable sort).
 */
public final class OrShading {
	private OrShading() {}

	/** The most rectangles that darken one side. */
	public static final int MOST_OCCLUDERS = 16;
	/** The most boxes whose footprints on a side are joined into those, the biggest first. */
	public static final int MOST_JOINED = 32;
	/** The most boxes that light one side, the brightest first. */
	public static final int MOST_LIGHTS = 8;
	/** The bits of a side's word that say where its entries start in the data (vec4s), then how many rectangles (5 bits) and lights (4 bits). */
	public static final int FIRST_BITS = 21;
	public static final int OCCLUDERS_AT = FIRST_BITS;
	public static final int LIGHTS_AT = FIRST_BITS + 5;
	/** A box standing out less than this far before a side does not darken it. */
	public static final float FLUSH = 0.05f;

	/** A box, as its group has it: {@code solid}: its block is solid to look at (no holes, not seen through); {@code light}: the light its block gives, 0 to 15. */
	public record Part(float cx, float cy, float cz, float hx, float hy, float hz, int group, boolean solid, int light) {
		float centre(int a) {
			return a == 0 ? cx : a == 1 ? cy : cz;
		}

		float half(int a) {
			return a == 0 ? hx : a == 1 ? hy : hz;
		}
	}

	/** Each box's six words (down, up, north, south, west, east) and the data they point into: {@code data}, four floats a vec4. */
	public record Result(int[][] words, float[] data) {
		public int vec4s() {
			return data.length / 4;
		}
	}

	/** A side's own axes (core/orblocks.vsh: down, up, north, south, west, east). */
	private static final class Side {
		final int n, u, v;
		final float sign, plane, cornerU, cornerV, extentU, extentV;

		Side(Part p, int direction) {
			switch (direction / 2) {
				case 0 -> {
					n = 1;
					u = 0;
					v = 2;
				}
				case 1 -> {
					n = 2;
					u = 0;
					v = 1;
				}
				default -> {
					n = 0;
					u = 2;
					v = 1;
				}
			}
			sign = direction % 2 == 1 ? 1f : -1f;
			plane = p.centre(n) + sign * p.half(n);
			cornerU = p.centre(u) - p.half(u);
			cornerV = p.centre(v) - p.half(v);
			extentU = 2f * p.half(u);
			extentV = 2f * p.half(v);
		}

		/** Another box seen from this side: its footprint on it (u0, v0, u1, v1), and how near and far it is out from the plane ({@code nf[0]}, {@code nf[1]}). */
		void sees(Part o, float[] rect, float[] nf) {
			float uu = o.centre(u) - cornerU;
			float vv = o.centre(v) - cornerV;
			float out = sign * (o.centre(n) - plane);
			rect[0] = uu - o.half(u);
			rect[1] = vv - o.half(v);
			rect[2] = uu + o.half(u);
			rect[3] = vv + o.half(v);
			nf[0] = out - o.half(n);
			nf[1] = out + o.half(n);
		}
	}

	private static float area(float[] r) {
		return Math.max(r[2] - r[0], 0f) * Math.max(r[3] - r[1], 0f);
	}

	/** What of {@code a} is outside {@code b}, as up to four rectangles, onto {@code out}. */
	private static void outside(float[] a, float[] b, List<float[]> out) {
		if (b[0] >= a[2] || b[2] <= a[0] || b[1] >= a[3] || b[3] <= a[1]) {
			out.add(a);
			return;
		}
		float left = Math.max(a[0], b[0]), right = Math.min(a[2], b[2]);
		float[][] pieces = {
			{a[0], a[1], left, a[3]},
			{right, a[1], a[2], a[3]},
			{left, a[1], right, b[1]},
			{left, b[3], right, a[3]},
		};
		for (float[] r : pieces) {
			// (no slivers from numbers that nearly meet)
			if (r[2] - r[0] > 1.0e-3f && r[3] - r[1] > 1.0e-3f) {
				out.add(r);
			}
		}
	}

	private record Seen(float[] rect, float depth) {}

	/** The rectangles of a side that other boxes stand before, none over another, each with how much of the block before the side it fills (the most of those there). */
	private static List<Seen> occluders(Side side, int own, Part[] parts, int[] group) {
		float eu = side.extentU, ev = side.extentV;
		List<Seen> seen = new ArrayList<>();
		float[] nf = new float[2];
		for (int j : group) {
			if (j == own || !parts[j].solid()) {
				continue;
			}
			float[] rect = new float[4];
			side.sees(parts[j], rect, nf);
			float depth = Math.min(Math.max(nf[1], 0f), 1f) - Math.min(Math.max(nf[0], 0f), 1f);
			// only what is within a block of the side darkens it
			rect[0] = Math.max(rect[0], -1f);
			rect[1] = Math.max(rect[1], -1f);
			rect[2] = Math.min(rect[2], eu + 1f);
			rect[3] = Math.min(rect[3], ev + 1f);
			if (depth >= FLUSH && area(rect) > 0f) {
				seen.add(new Seen(rect, depth));
			}
		}
		if (seen.size() > MOST_JOINED) {
			seen.sort(Comparator.comparingDouble((Seen s) -> area(s.rect()) * s.depth()).reversed());
			seen = new ArrayList<>(seen.subList(0, MOST_JOINED));
		}
		seen.sort(Comparator.comparingDouble((Seen s) -> -s.depth()).thenComparingDouble(s -> -area(s.rect())));
		List<Seen> joined = new ArrayList<>();
		List<float[]> left = new ArrayList<>(), next = new ArrayList<>();
		for (Seen s : seen) {
			left.clear();
			left.add(s.rect());
			for (Seen over : joined) {
				next.clear();
				for (float[] r : left) {
					outside(r, over.rect(), next);
				}
				List<float[]> t = left;
				left = next;
				next = t;
			}
			int room = MOST_OCCLUDERS - joined.size();
			for (int i = 0; i < Math.min(room, left.size()); i++) {
				joined.add(new Seen(left.get(i), s.depth()));
			}
			if (joined.size() == MOST_OCCLUDERS) {
				break;
			}
		}
		return joined;
	}

	private record Lit(float[] rect, float near, float far, float level) {}

	/** The boxes that light a side: each one's footprint on it, how near and far out it is, and its level. */
	private static List<Lit> lights(Side side, int own, Part[] parts, int[] group) {
		float eu = side.extentU, ev = side.extentV;
		List<Lit> lit = new ArrayList<>();
		List<Float> reach = new ArrayList<>();
		float[] nf = new float[2];
		for (int j : group) {
			float level = parts[j].light();
			if (level == 0f) {
				continue;
			}
			float[] rect = new float[4];
			side.sees(parts[j], rect, nf);
			float near = nf[0], far = nf[1];
			// a side of the light's own box is at its full level
			if (j == own) {
				far = Math.max(far, 0.5f);
			}
			// the least it loses on the way to any of the side: a level a block, along the axes
			float gap = Math.max(Math.max(rect[0] - eu, -rect[2]), 0f) + Math.max(Math.max(rect[1] - ev, -rect[3]), 0f)
					+ Math.max(Math.max(near - 0.5f, 0.5f - far), 0f);
			if (level - gap > 0f) {
				lit.add(new Lit(rect, near, far, level));
				reach.add(level - gap);
			}
		}
		if (lit.size() > MOST_LIGHTS) {
			Integer[] order = new Integer[lit.size()];
			for (int i = 0; i < order.length; i++) {
				order[i] = i;
			}
			Arrays.sort(order, (a, b) -> Float.compare(reach.get(b), reach.get(a)));
			List<Lit> kept = new ArrayList<>(MOST_LIGHTS);
			for (int i = 0; i < MOST_LIGHTS; i++) {
				kept.add(lit.get(order[i]));
			}
			return kept;
		}
		return lit;
	}

	/**
	 * Each box's six words, and the data they point into: two vec4s a rectangle (the rectangle; how much it fills) and two a light (its
	 * footprint; near, far, level). A side with neither has the word 0. The data is never empty (the card takes no empty buffer).
	 */
	public static Result shade(Part[] parts) {
		List<List<Integer>> groups = new ArrayList<>();
		for (int i = 0; i < parts.length; i++) {
			int g = parts[i].group();
			while (g >= groups.size()) {
				groups.add(new ArrayList<>());
			}
			groups.get(g).add(i);
		}
		int[][] groupIndex = new int[groups.size()][];
		for (int g = 0; g < groups.size(); g++) {
			groupIndex[g] = groups.get(g).stream().mapToInt(Integer::intValue).toArray();
		}
		float[] data = new float[1024];
		int used = 0; // floats
		int[][] words = new int[parts.length][6];
		for (int i = 0; i < parts.length; i++) {
			Part part = parts[i];
			int[] group = groupIndex[part.group()];
			for (int direction = 0; direction < 6; direction++) {
				Side side = new Side(part, direction);
				// (as in the world, a block that gives light is not darkened)
				List<Seen> dark = part.light() == 0 ? occluders(side, i, parts, group) : List.of();
				List<Lit> lit = lights(side, i, parts, group);
				int first = used / 4;
				if ((dark.isEmpty() && lit.isEmpty()) || first >= 1 << FIRST_BITS) {
					words[i][direction] = 0;
					continue;
				}
				int need = used + 8 * (dark.size() + lit.size());
				if (need > data.length) {
					data = Arrays.copyOf(data, Math.max(need, data.length * 2));
				}
				for (Seen s : dark) {
					System.arraycopy(s.rect(), 0, data, used, 4);
					data[used + 4] = s.depth();
					used += 8;
				}
				for (Lit l : lit) {
					System.arraycopy(l.rect(), 0, data, used, 4);
					data[used + 4] = l.near();
					data[used + 5] = l.far();
					data[used + 6] = l.level();
					used += 8;
				}
				words[i][direction] = first | dark.size() << OCCLUDERS_AT | lit.size() << LIGHTS_AT;
			}
		}
		if (used == 0) {
			used = 4;
		}
		return new Result(words, Arrays.copyOf(data, used));
	}

	/**
	 * core/orblocks.fsh's {@code side_occlusion} and {@code side_light} for side {@code direction} of box {@code i} at (u, v) on it:
	 * {@code {occlusion, light}}. What the shader reads, written out for the tests to read the data against.
	 */
	public static float[] read(Result r, int i, int direction, float u, float v) {
		int word = r.words()[i][direction];
		int first = word & ((1 << FIRST_BITS) - 1);
		int dark = (word >> OCCLUDERS_AT) & 31;
		int lit = (word >> LIGHTS_AT) & 15;
		float[] d = r.data();
		float filled = 0f;
		for (int k = 0; k < dark; k++) {
			int a = (first + 2 * k) * 4;
			float ou = Math.max(Math.min(d[a + 2], u + 1f) - Math.max(d[a], u - 1f), 0f);
			float ov = Math.max(Math.min(d[a + 3], v + 1f) - Math.max(d[a + 1], v - 1f), 0f);
			filled += ou * ov * d[a + 4];
		}
		float level = 0f;
		for (int k = 0; k < lit; k++) {
			int a = (first + 2 * (dark + k)) * 4;
			int b = a + 4;
			float gapU = Math.max(Math.max(d[a] - u, u - d[a + 2]), 0f);
			float gapV = Math.max(Math.max(d[a + 1] - v, v - d[a + 3]), 0f);
			float outFrom = Math.max(Math.max(d[b] - 0.5f, 0.5f - d[b + 1]), 0f);
			level = Math.max(level, d[b + 2] - gapU - gapV - outFrom);
		}
		return new float[] {1f - 0.8f * Math.min(0.25f * filled, 0.75f), level};
	}
}
