package dev.orbital.planetkiller;

import static dev.orbital.planetkiller.PkGeo.BOWL;
import static dev.orbital.planetkiller.PkGeo.CRACKS;
import static dev.orbital.planetkiller.PkGeo.RIM;
import static dev.orbital.planetkiller.PkGeo.SAG;
import static dev.orbital.planetkiller.PkGeo.SHAFT;
import static dev.orbital.planetkiller.PkGeo.WALL_D;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.vnoise;
import dev.orbital.util.RustMath;

/** The rock and the shapes of the crater's walls, floor and shaft (strike.rs's `pk_stone`, `pk_heat`, `pk_floor_top`, `pk_bowl`, `pk_shaft_r`, `pk_ray`, `pk_on_crack`). */
final class PkStone {
	private PkStone() {}

	private static final String[] HOT = {"minecraft:blackstone", "minecraft:basalt", "minecraft:smooth_basalt", "minecraft:blackstone", "minecraft:deepslate"};
	private static final String[] DEEP = {"minecraft:deepslate", "minecraft:tuff", "minecraft:cobbled_deepslate", "minecraft:deepslate", "minecraft:blackstone"};
	private static final String[] MID = {"minecraft:stone", "minecraft:tuff", "minecraft:deepslate", "minecraft:andesite", "minecraft:cobbled_deepslate"};
	private static final String[] TOP = {"minecraft:stone", "minecraft:andesite", "minecraft:cobblestone", "minecraft:tuff", "minecraft:stone"};

	/** The rock of the crater's walls and floor at (x, y, z), `d` blocks under the target's ground, `heat` how blast-darkened it is. */
	static String stone(double x, double y, double z, double d, double heat, int seed) {
		double zone = vnoise(x, z, 55.0, seed ^ 0x401);
		double warp = 6.0 * (vnoise(x, z, 38.0, seed ^ 0x402) - 0.5) + 10.0 * (vnoise(x, z, 150.0, seed ^ 0x403) - 0.5);
		double band = Math.floor((y + warp) / 3.0);
		double pick = mh((int) band, seed, 51) * 0.7 + zone * 0.3;
		String[] set;
		if (heat > 0.62 + 0.2 * (zone - 0.5)) {
			set = HOT;
		} else if (d > 34.0 + 12.0 * (zone - 0.5)) {
			set = DEEP;
		} else if (d > 9.0 + 4.0 * (zone - 0.5)) {
			set = MID;
		} else {
			set = TOP;
		}
		String b = set[Math.min((int) (pick * 5.0), 4)];
		double v = vnoise(x * 0.8 + y * 2.1, z - y * 1.3, 11.0, seed ^ 0x404);
		if (d > 6.0 && Math.abs(v - 0.5) < 0.012 + 0.025 * heat) {
			return heat > 0.45 ? "minecraft:magma_block" : "minecraft:obsidian";
		}
		if (vnoise(x + y * 1.7, z - y * 1.1, 4.0, seed ^ 0x405) > 0.7) {
			return switch (b) {
				case "minecraft:deepslate" -> "minecraft:cobbled_deepslate";
				case "minecraft:cobbled_deepslate" -> "minecraft:deepslate";
				case "minecraft:blackstone" -> "minecraft:basalt";
				case "minecraft:basalt" -> "minecraft:blackstone";
				case "minecraft:smooth_basalt" -> "minecraft:basalt";
				case "minecraft:stone" -> "minecraft:andesite";
				case "minecraft:andesite" -> "minecraft:stone";
				case "minecraft:tuff" -> "minecraft:deepslate";
				default -> "minecraft:stone";
			};
		}
		return b;
	}

	/** How blast-darkened the crater is `r` out at (x, z): all of it in towards the middle, fading out, its edge wandering. */
	static double heat(double x, double z, double r, int seed) {
		return Math.min(Math.max(1.15 - (r + 50.0 * (vnoise(x, z, 60.0, seed ^ 0x406) - 0.5)) / BOWL, 0.0), 1.0);
	}

	/** The top of the crater's floor at (dx, dz) from its middle (x, z in the world); `low` the floor's own heaping. */
	static String floorTop(double x, double z, double dx, double dz, double d, double r, double low, int seed) {
		double heat = heat(x, z, r, seed);
		double m = vnoise(x, z, 5.0, seed ^ 0x411);
		if (low < 0.3 + 0.12 * heat) {
			return m > 0.72 ? "minecraft:magma_block" : m < 0.16 ? "minecraft:crying_obsidian" : "minecraft:obsidian";
		}
		double a = StrictMath.atan2(dz, dx);
		double tongue = vnoise(a * BOWL / 6.0, r / 45.0, 1.0, seed ^ 0x412);
		if (tongue > 0.8 - 0.1 * heat && heat > 0.15) {
			return m > 0.55 ? "minecraft:magma_block" : "minecraft:obsidian";
		}
		if (ray(dx, dz, seed) > 0.5 && m > 0.25) {
			return m > 0.8 ? "minecraft:calcite" : m > 0.5 ? "minecraft:tuff" : "minecraft:andesite";
		}
		if (Math.abs(vnoise(x, z, 9.0, seed ^ 0x413) - 0.5) < 0.03) {
			return heat > 0.55 ? "minecraft:magma_block" : "minecraft:blackstone";
		}
		return stone(x, -d, z, d, heat, seed);
	}

	/** How deep the crater's bowl is under column (dx, dz), without the shaft: `out[0]`; returns how low the floor lies there (0 to 1). */
	static double bowl(double dx, double dz, int seed, int[] out) {
		int d = PkGeo.depth(dx, dz, seed, 10_000);
		if (d < 10_000) {
			out[0] = d;
			return 0.5;
		}
		double r = Math.hypot(dx, dz);
		double low = vnoise(dx, dz, 26.0, seed ^ 0x14);
		out[0] = (int) RustMath.round(WALL_D + SAG + 3.0 * (1.0 - r / SHAFT) + 8.0 * (low - 0.5));
		return low;
	}

	private static double circ(double ca, double sa, double rad, double scale, int k, double dy) {
		return vnoise(ca * rad + 1000.0 + dy, sa * rad + 1000.0, scale, k) * 2.0 - 1.0;
	}

	/** The shaft's radius `depth` blocks under the floor round it, at heading (ca, sa). */
	static double shaftR(double ca, double sa, double depth, int seed) {
		double lip = SHAFT * (1.0 + 0.18 * circ(ca, sa, 120.0, 16.0, seed ^ 0x13, 0.0));
		double q = depth / (14.0 + 4.0 * circ(ca, sa, 90.0, 30.0, seed ^ 0x431, 0.0)) + 0.5 * circ(ca, sa, 200.0, 40.0, seed ^ 0x432, 0.0);
		double step = 6.0 * (q - (q < 0.0 ? Math.ceil(q) : Math.floor(q))) - 3.0;
		double bulge = 5.0 * circ(ca, sa, 150.0, 20.0, seed ^ 0x433, depth * 0.4);
		double flare = 9.0 * StrictMath.exp(-depth / 9.0);
		double bite = 7.0 * Math.max(circ(ca, sa, 60.0, 14.0, seed ^ 0x434, 0.0) - 0.4, 0.0) * Math.max(1.0 - depth / 70.0, 0.0);
		return lip + step + bulge + flare + bite;
	}

	/** Rays of ejecta thrown out over the land: how much of one runs over (dx, dz), 0 to 1. */
	static double ray(double dx, double dz, int seed) {
		double r = Math.hypot(dx, dz);
		double a = StrictMath.atan2(dz, dx);
		double best = 0.0;
		for (int k = 0; k < 16; k++) {
			double ak = ((double) k + 0.7 * mh(k, seed, 41)) * 2.0 * Math.PI / 16.0 + mh(99, seed, 42) * 2.0 * Math.PI;
			double da = a - ak;
			da -= 2.0 * Math.PI * RustMath.round(da / (2.0 * Math.PI));
			double lat = Math.abs(da) * r;
			double w = 5.0 + 9.0 * mh(k, seed, 43) + 0.05 * Math.max(r - BOWL, 0.0);
			double len = BOWL + 90.0 + 90.0 * mh(k, seed, 44);
			double along = 1.0 - Math.min(Math.max((r - len + 40.0) / 40.0, 0.0), 1.0);
			double e = lat / w;
			best = Math.max(best, StrictMath.exp(-(e * e)) * along);
		}
		return best;
	}

	/** Whether (dx, dz) lies on a fissure's line, or within `pad` of it. */
	static boolean onCrack(double dx, double dz, int seed, double pad) {
		double r = Math.hypot(dx, dz);
		double u = r - RIM;
		if (u < -6.0) {
			return false;
		}
		double a = StrictMath.atan2(dz, dx);
		for (int i = 0; i < CRACKS; i++) {
			double len = PkGeo.crack(i, seed)[1];
			if (u > len + 4.0) {
				continue;
			}
			double da = a - PkGeo.crackAt(i, Math.min(Math.max(u, 0.0), len), seed);
			da -= 2.0 * Math.PI * RustMath.round(da / (2.0 * Math.PI));
			if (Math.abs(da) * r < 1.0 + 4.5 * (1.0 - Math.max(u, 0.0) / len) + pad) {
				return true;
			}
		}
		return false;
	}
}
