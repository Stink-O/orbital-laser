package dev.orbital.skybreak;

import dev.orbital.world.Columns;
import java.util.List;
import dev.orbital.land.Land.Kind;
import dev.orbital.land.Land.KindOf;
import static dev.orbital.land.Land.kind;

/**
 * The woods, what a palette's blocks are to the strike (nuke.rs's `kind`: the land engine's `dev.orbital.land.Land.kind`), and
 * a column as read (sb_lodge.rs's `Col`, `column_of`): its ground's Y, the highest block over it, whether water stands on it,
 * its trunk.
 */
final class SbCol {
	private SbCol() {}

	static final String[] WOODS = {"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak"};
	static final String[] LOG_X = new String[9], LOG_Z = new String[9], LEAVES = new String[9];

	static {
		for (int i = 0; i < 9; i++) {
			LOG_X[i] = "minecraft:" + WOODS[i] + "_log[axis=x]";
			LOG_Z[i] = "minecraft:" + WOODS[i] + "_log[axis=z]";
			LEAVES[i] = "minecraft:" + WOODS[i] + "_leaves[persistent=true]";
		}
	}

	static KindOf[] kinds(List<String> palette) {
		KindOf[] k = new KindOf[palette.size()];
		for (int i = 0; i < k.length; i++) {
			k[i] = kind(palette.get(i));
		}
		return k;
	}

	/** A column as read: its ground's Y, the highest block over it, whether water stands on it, its trunk (logs) and wood. */
	record Col(int g, int top, boolean fluid, int trunk, int wood) {}

	/** Column i of an answer: its ground and what stands on it (null: not loaded, or nothing to go by). */
	static Col columnOf(Columns.Answer a, int i, KindOf[] kinds) {
		if (!a.known(i)) {
			return null;
		}
		int per = a.per();
		int base = a.surface(i) - a.below();
		SbUtil.Meter.spend(200 + 12L * per);
		boolean fluid = false;
		Integer top = null;
		for (int j = per - 1; j >= 0; j--) {
			int bi = a.block(i, j);
			KindOf k = bi < kinds.length ? kinds[bi] : new KindOf(Kind.LOOSE, 0);
			switch (k.kind()) {
				case AIR -> {
				}
				case GROUND -> {
					if (top == null) {
						top = base + j;
					}
					int g = base + j;
					int t = top;
					int trunk = 0, wood = 0;
					for (int kk = j + 1; kk < per; kk++) {
						int bj = a.block(i, kk);
						KindOf ko = bj < kinds.length ? kinds[bj] : null;
						if (ko != null && ko.kind() == Kind.LOG) {
							if (trunk == 0) {
								wood = ko.w();
							}
							trunk = Math.min(trunk + 1, 255);
						} else {
							break;
						}
					}
					return new Col(g, t, fluid, trunk, wood);
				}
				case FLUID -> {
					fluid = true;
					if (top == null) {
						top = base + j;
					}
				}
				default -> {
					if (top == null) {
						top = base + j;
					}
				}
			}
		}
		return fluid ? new Col(base, top == null ? base : top, true, 0, 0) : null;
	}
}
