package dev.orbital.naughtylist;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The black tree and its star as drawn boxes: a stand-in, block for block the same as the real ones, that is there the moment the tree
 * is due, however far behind the world's edits, its chunks or their meshes are. It is cut along the game's own sections, so each part
 * can go as its real blocks show (client/NlStandIn).
 */
public final class NlStand {
	/** The most boxes one renderer takes (OrBoxSet.MOST). */
	public static final int MOST = 4096;

	/** A section's worth of it: which set and group its boxes are, its middle from the target's middle at its ground, its blocks (whole, from the target's block and one over it). */
	public record Cell(int set, int group, double x, double y, double z, boolean star, List<NlTree.Vox> blocks) {}

	public final List<Cell> cells = new ArrayList<>();
	public final List<NlRig> sets = new ArrayList<>();

	public NlStand(NlGeo geo, int bx, int by, int bz) {
		cut(NlTree.blocks(geo), false, bx, by, bz);
		cut(NlTree.starBlocks(geo), true, bx, by, bz);
	}

	private void cut(List<NlTree.Vox> of, boolean star, int bx, int by, int bz) {
		Map<Long, String> at = new HashMap<>();
		TreeMap<Long, List<NlTree.Vox>> by16 = new TreeMap<>();
		for (NlTree.Vox v : of) {
			int y = v.y() + NlTree.FLOOR;
			at.put(NlModel.key(v.x(), y, v.z()), v.block());
			by16.computeIfAbsent(section(v.x() + bx, y + by + 1, v.z() + bz), k -> new ArrayList<>()).add(new NlTree.Vox(v.x(), y, v.z(), v.block()));
		}
		for (List<NlTree.Vox> in : by16.values()) {
			Map<Long, String> seen = new HashMap<>();
			List<NlModel.Vox> order = new ArrayList<>();
			for (NlTree.Vox v : in) {
				if (shows(at, v)) {
					seen.put(NlModel.key(v.x(), v.y(), v.z()), v.block());
					order.add(new NlModel.Vox(v.x(), v.y(), v.z(), v.block()));
				}
			}
			List<NlModel.Box> boxes = NlModel.merge(seen, order);
			if (sets.isEmpty() || sets.get(sets.size() - 1).size() + boxes.size() > MOST) {
				sets.add(new NlRig());
			}
			NlRig rig = sets.get(sets.size() - 1);
			NlTree.Vox v = in.get(0);
			double x = (v.x() + bx >> 4 << 4) - bx + 7.5, y = (v.y() + by + 1 >> 4 << 4) - by - 1 + 8, z = (v.z() + bz >> 4 << 4) - bz + 7.5;
			int g = rig.group();
			rig.blocks(g, boxes, x, y, z);
			cells.add(new Cell(sets.size() - 1, g, x, y, z, star, in));
		}
	}

	private static long section(int x, int y, int z) {
		return (long) ((x >> 4) + (1 << 20)) << 40 | (long) ((z >> 4) + (1 << 20)) << 10 | (y >> 4) + 64;
	}

	/** Whether any side of it can be seen: not when every block about it is solid. */
	private static boolean shows(Map<Long, String> at, NlTree.Vox v) {
		for (int[] d : NlTree.FACES) {
			String b = at.get(NlModel.key(v.x() + d[0], v.y() + d[1], v.z() + d[2]));
			if (b == null || b.contains("leaves") || b.contains("glass")) {
				return true;
			}
		}
		return false;
	}
}
