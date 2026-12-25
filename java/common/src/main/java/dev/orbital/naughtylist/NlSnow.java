package dev.orbital.naughtylist;

import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.land.Due;
import dev.orbital.land.Land;
import dev.orbital.land.Wave;
import dev.orbital.util.RustMath;
import java.util.List;

/**
 * Out of the blast's powder as it rolls over the land: snow lying from the crater outwards, drifts of it, ice on the crater's floor,
 * none on what glows; and lights coming on, a few at a time, in the crowns of the trees still standing round the player.
 */
public final class NlSnow {
	private NlSnow() {}

	static final float FROM = NlClock.HIT + 2.2f;
	/** How fast it goes out, blocks a second (under the powder the pass rolls out over the land). */
	static final double SPEED = 46;
	/** How far out it settles, and how far round the player when they stand further. */
	static final double REACH = 310;

	/** When a chunk's snow is due, the soonest, `d` (Wave.chunkD) from the target: the client draws it from the front's passing until then (the pass's nl_lay, NlSnowIn). */
	public static double due(double d) {
		return FROM + Math.min(d, 1.2 * REACH) / SPEED;
	}

	/** The snow over a part of the land, a chunk at a time. */
	static void part(Plan q, NlGround g, Wave.Sector sec, double cx, double cz, int seed) {
		int[] xz = sec.cells(cx, cz).xz();
		Due due = new Due();
		for (int i = 0; i < xz.length / 2; i++) {
			column(due, g, xz[2 * i], xz[2 * i + 1], seed);
		}
		due.push(q);
	}

	/** The player's own land's snow, the rows z0 to z1 of it, where it is past the target's. */
	static void patch(Plan q, NlGround g, int z0, int z1, int seed) {
		Due due = new Due();
		for (int z = z0; z < z1; z++) {
			for (int x = -NlGround.Patch.READ; x <= NlGround.Patch.READ; x++) {
				double d = Math.hypot(x, z);
				if (d < NlGround.Patch.READ && Math.hypot(g.px + x - g.bx, g.pz + z - g.bz) >= REACH && mh(x * 31 + z * 17, seed, 0x501) < 1.3 * (1 - d / NlGround.Patch.READ) + 0.2) {
					column(due, g, g.px + x, g.pz + z, seed);
				}
			}
		}
		due.push(q);
	}

	private static void column(Due due, NlGround g, int x, int z, int seed) {
		Land.Column c = g.at(x, z);
		if (c == null || c.fluid || g.has(x, z, NlGround.VEIN)) {
			return;
		}
		double r = Math.hypot(x - g.bx, z - g.bz), n = 0.62 * vnoise(x, z, 15, seed ^ 0x511) + 0.38 * vnoise(x, z, 4.5, seed ^ 0x512), k = mh(x * 7_919 + z * 104_729, seed, 0x513);
		boolean cut = g.has(x, z, NlGround.CUT);
		int deep = g.before(x, z) - c.g;
		// (how much of the land it covers: most of it, less of the crater's floor and the cuts, thinning out at the last)
		double cover = r < 100 && deep > 3 ? 0.74 - 0.18 * Math.min(1, deep / 40.0) : cut ? 0.34 : (0.80 + 0.12 * RustMath.smooth(118, 150, r)) * (1 - RustMath.smooth(215, REACH, r) * 0.80);
		if (!cut) {
			cover *= 0.6 + 0.4 * RustMath.smooth(1, 10, g.fromCut(x, z));
		}
		double v = n + 0.16 * (k - 0.5);
		double edge = cover - (0.5 + (v - 0.5) * 1.75);
		if (edge < 0) {
			return;
		}
		int layers = Math.min(7, 1 + (int) (edge * 6.5 + 0.8 * mh(x * 31 + z * 17, seed, 0x514)));
		// (each chunk once, or its edits run far behind; the wave of them running outward raggedly)
		double d = Wave.chunkD(g.bx + 0.5, g.bz + 0.5, x, z), late = mh(x >> 4, z >> 4, seed ^ 0x516);
		float t = (float) (due(d) + 1.5 * late);
		Blocks b = due.get(t);
		b.clearOfPlayer = true;
		String snow = "minecraft:snow[layers=" + layers + "]";
		if (c.top == c.g) {
			// (drifts where it lies deepest; the crater's floor and its rim frozen through in places)
			double ice = vnoise(x, z, 7, seed ^ 0x517);
			if (!g.has(x, z, NlGround.STANDS) && (deep > 3 || r < 150 && c.ground == 0)) {
				if (edge > 0.10 && ice > 0.40) {
					b.run(x, z, c.g, c.g, ice > 0.70 ? "minecraft:packed_ice" : ice > 0.66 ? "minecraft:blue_ice" : "minecraft:snow_block");
				}
			}
			if (edge > 0.52 && ice < 0.62 && g.fromPlayer(x, z) > 6) {
				b.put(x, z, c.g + 1, c.g + 1, "minecraft:snow_block", "minecraft:air", false);
				b.put(x, z, c.g + 2, c.g + 2, "minecraft:snow[layers=" + Math.max(1, Math.min(6, (int) ((edge - 0.52) * 22))) + "]", "minecraft:air", false);
				return;
			}
			b.put(x, z, c.g + 1, c.g + 1, snow, "minecraft:air", false);
			if (c.ground == 1) {
				b.put(x, z, c.g, c.g, "minecraft:grass_block[snowy=true]", "minecraft:grass_block", false);
			}
		} else if (c.leaves != Land.NO_LEAVES && r < REACH) {
			b.put(x, z, c.top + 1, c.top + 1, "minecraft:snow[layers=" + Math.min(2, layers) + "]", "minecraft:air", false);
		}
	}

	/** Snow caught on the black tree's boughs, in the edits that lay it (`of`, by its place). */
	static void onTree(NlGround g, List<NlTree.Vox> tree, int seed, java.util.function.BiFunction<Integer, Integer, Blocks> of) {
		java.util.Set<Long> at = new java.util.HashSet<>();
		for (NlTree.Vox v : tree) {
			at.add((long) (v.x() + 512) << 20 | (long) (v.y() + 128) << 10 | (v.z() + 512));
		}
		int y0 = g.by + 1 + NlTree.FLOOR;
		for (NlTree.Vox v : tree) {
			if (v.y() < 3 || at.contains((long) (v.x() + 512) << 20 | (long) (v.y() + 129) << 10 | (v.z() + 512)) || v.block().contains("glass") || v.block().contains("light") || v.block().contains("lantern")) {
				continue;
			}
			if (0.6 * vnoise(v.x(), v.z() + v.y() * 0.5, 3.5, seed ^ 0x521) + 0.4 * mh(v.x() * 31 + v.z() * 17 + v.y() * 101, seed, 0x522) < 0.44) {
				of.apply(g.bx + v.x(), g.bz + v.z()).put(g.bx + v.x(), g.bz + v.z(), y0 + v.y() + 1, y0 + v.y() + 1, "minecraft:snow[layers=1]", "minecraft:air", false);
			}
		}
	}

	private static final String[] LIGHTS = {"minecraft:shroomlight", "minecraft:verdant_froglight", "minecraft:sea_lantern", "minecraft:ochre_froglight", "minecraft:pearlescent_froglight", "minecraft:redstone_lamp[lit=true]"};

	/** How far round the player trees are lit. */
	static final int LIT = 420;

	/** Lights in the crowns of the trees still standing within 420 of the player, over 36 to 47 s. */
	static void lights(Plan q, NlGround g, int from, int to, int seed) {
		Due due = new Due();
		for (int ring = from; ring < to; ring += 3) {
			int n = (int) (2 * Math.PI * ring / 3);
			for (int i = 0; i < n; i++) {
				double a = 2 * Math.PI * (i + mh(i, ring, seed ^ 0x531)) / n;
				int x0 = g.px + (int) Math.round(Math.cos(a) * ring), z0 = g.pz + (int) Math.round(Math.sin(a) * ring);
				for (int j = 0; j < 9; j++) {
					int x = x0 + j % 3 - 1, z = z0 + j / 3 - 1;
					Land.Column c = g.at(x, z);
					if (c == null || c.trunk < 2 || c.leaves == Land.NO_LEAVES || g.has(x, z, NlGround.USED)) {
						continue;
					}
					g.mark(x, z, NlGround.USED);
					if (mh(x * 31 + z * 17, seed, 0x532) > 0.6 - 0.45 * ring / LIT) {
						continue;
					}
					light(due, g, x, z, seed);
				}
			}
		}
		due.push(q);
	}

	private static void light(Due due, NlGround g, int x, int z, int seed) {
		int id = x * 73_856_093 ^ z * 19_349_663, many = 3 + (int) (mh(id, seed, 0x541) * 5);
		float from = 36.5f + 6.5f * (float) mh(id, seed, 0x542);
		for (int k = 0; k < many; k++) {
			double a = 2.4 * k + 6.28 * mh(id, seed, 0x543), r = 1 + 2 * mh(id + k, seed, 0x544);
			int lx = x + (int) Math.round(Math.cos(a) * r), lz = z + (int) Math.round(Math.sin(a) * r);
			Land.Column c = g.at(lx, lz);
			if (c == null || c.leaves == Land.NO_LEAVES) {
				continue;
			}
			due.get(from + 0.55f * k + 0.4f * (float) mh(id + k, seed, 0x545)).put(lx, lz, c.top, c.top, LIGHTS[(int) (mh(id + k, seed, 0x546) * LIGHTS.length)], Land.LEAF_NAMES[c.leaves], false);
		}
	}
}
