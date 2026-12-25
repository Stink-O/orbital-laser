package dev.orbital.naughtylist;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The boxes of a drawn thing, in groups that move as one, as OrRender takes them. No two boxes of a group may show faces in one plane
 * over the same place (they would flicker): a box that would is grown by a hair until it doesn't ({@link #box}).
 */
public final class NlRig {
	/** The hair: far more than the depth buffer's step at the furthest any of it is seen. */
	static final float HAIR = 0.045f;
	private final Map<String, Integer> blocks = new LinkedHashMap<>();
	private final List<float[]> out = new ArrayList<>();
	private final List<List<float[]>> byGroup = new ArrayList<>();

	public int group() {
		byGroup.add(new ArrayList<>());
		return byGroup.size() - 1;
	}

	public int groups() {
		return byGroup.size();
	}

	/** Adds a box from its low corner to its high one, in the group's own axes. */
	public void box(int group, double x0, double y0, double z0, double x1, double y1, double z1, String block) {
		float[] b = {(float) Math.min(x0, x1), (float) Math.min(y0, y1), (float) Math.min(z0, z1), (float) Math.max(x0, x1), (float) Math.max(y0, y1), (float) Math.max(z0, z1)};
		List<float[]> others = byGroup.get(group);
		for (int turn = 0; turn < 24; turn++) {
			int clash = clash(b, others);
			if (clash < 0) {
				break;
			}
			b[clash] += clash < 3 ? -HAIR : HAIR;
		}
		others.add(b);
		int k = blocks.computeIfAbsent(block.indexOf(':') < 0 ? "minecraft:" + block : block, n -> blocks.size());
		out.add(new float[] {(b[0] + b[3]) / 2, (b[1] + b[4]) / 2, (b[2] + b[5]) / 2, (b[3] - b[0]) / 2, (b[4] - b[1]) / 2, (b[5] - b[2]) / 2, k, group});
	}

	/** The same box on both sides of the middle plane. */
	public void pair(int group, double x0, double y0, double z0, double x1, double y1, double z1, String block) {
		box(group, x0, y0, z0, x1, y1, z1, block);
		box(group, -x1, y0, z0, -x0, y1, z1, block);
	}

	/** Which face of `b` lies in the plane of another's same face over a shared area (0-2 low x y z, 3-5 high), or -1. */
	static int clash(float[] b, List<float[]> others) {
		for (float[] o : others) {
			for (int f = 0; f < 6; f++) {
				if (Math.abs(b[f] - o[f]) > HAIR * 0.9f) {
					continue;
				}
				int a = f % 3, u = (a + 1) % 3, v = (a + 2) % 3;
				if (Math.min(b[u + 3], o[u + 3]) - Math.max(b[u], o[u]) > 0.001f && Math.min(b[v + 3], o[v + 3]) - Math.max(b[v], o[v]) > 0.001f) {
					return f;
				}
			}
		}
		return -1;
	}

	/** A block model's boxes, its middle at the group's. Blocks never overlap in one, so they are taken as they are. */
	public void model(int group, NlModel m) {
		for (NlModel.Box b : m.boxes) {
			int k = blocks.computeIfAbsent(b.block(), n -> blocks.size());
			out.add(new float[] {b.x() + b.w() / 2f - 0.5f, (float) (b.y() + b.h() / 2.0 - m.middle), b.z() + b.d() / 2f - 0.5f, b.w() / 2f, b.h() / 2f, b.d() / 2f, k, group});
		}
	}

	/** Blocks' merged boxes, whole blocks from the target's block, about (x, y, z). */
	void blocks(int group, List<NlModel.Box> boxes, double x, double y, double z) {
		for (NlModel.Box b : boxes) {
			int k = blocks.computeIfAbsent(b.block(), n -> blocks.size());
			out.add(new float[] {(float) (b.x() + b.w() / 2.0 - 0.5 - x), (float) (b.y() + b.h() / 2.0 - y), (float) (b.z() + b.d() / 2.0 - 0.5 - z), b.w() / 2f, b.h() / 2f, b.d() / 2f, k, group});
		}
	}

	/** How many boxes it has. */
	public int size() {
		return out.size();
	}

	public List<String> palette() {
		return List.copyOf(blocks.keySet());
	}

	/** Eight floats a box (OrRender.Box). */
	public float[] boxes() {
		float[] a = new float[out.size() * 8];
		for (int i = 0; i < out.size(); i++) {
			System.arraycopy(out.get(i), 0, a, i * 8, 8);
		}
		return a;
	}

	/** Every pair of boxes that show a face in one plane over one place (none: NlCastTest). */
	public int fights() {
		int n = 0;
		for (List<float[]> g : byGroup) {
			for (int i = 1; i < g.size(); i++) {
				n += clash(g.get(i), g.subList(0, i)) >= 0 ? 1 : 0;
			}
		}
		return n;
	}
}
