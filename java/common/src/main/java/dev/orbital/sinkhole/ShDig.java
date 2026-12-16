package dev.orbital.sinkhole;

import static dev.orbital.sinkhole.ShGeo.SH_IN;
import static dev.orbital.sinkhole.ShGeo.SH_OUT;
import static dev.orbital.sinkhole.ShGeo.SH_TOP_BAND;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.sinkhole.ShLand.Land;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.Tidy;

/**
 * The land's edits (sinkhole.rs's `sh_give`, `sh_top`, `sh_deep`): the middle moved down whole, each slab's land dug as it lets go,
 * and the rest of the pit dug on down to bedrock with the walls dressed. Real blocks, through `Plan.Edit`.
 */
final class ShDig {
	private ShDig() {}

	/** As each slab goes, the land under it is dug SH_TOP_D deep (and cleared SH_ABOVE up, and from its own ground SH_SURF_LO..SH_SURF_HI). */
	static final int SH_TOP_D = 25;
	static final int SH_ABOVE = 36;
	static final int SH_SURF_LO = -20;
	static final int SH_SURF_HI = 28;
	/** A slab's land is dug this long before it lets go, under it. */
	static final float SH_DIG_AHEAD = 0.1f;

	/**
	 * The middle moved down `drop` blocks whole (`clone`, a row at a time: the ground and what stands on it, trees and all), from y0 to
	 * y1, and what was over it left as air: the first give, and the sag after it.
	 */
	static List<String> give(ShGeo g, int bx, int bz, int y0, int y1, int drop) {
		double cx = (double) bx + 0.5, cz = (double) bz + 0.5;
		List<String> out = new ArrayList<>();
		List<String> tops = new ArrayList<>();
		int reach = (int) Math.ceil((g.rings.size() > 1 ? g.rings.get(1).b() : 18.0) * 1.2 + 3.0);
		for (int z = bz - reach; z <= bz + reach; z++) {
			int x0 = 0, x1 = 0;
			boolean any = false;
			for (int x = bx - reach; x <= bx + reach; x++) {
				double dx = (double) x + 0.5 - cx, dz = (double) z + 0.5 - cz;
				int k = g.slabAt(dx, dz);
				if (k >= 0 && g.slabs.get(k).ring() == 0) {
					if (!any) {
						x0 = x;
					}
					x1 = x;
					any = true;
				}
			}
			if (!any) {
				continue;
			}
			out.add("clone " + x0 + " " + y0 + " " + z + " " + x1 + " " + y1 + " " + z + " " + x0 + " " + (y0 - drop) + " " + z + " strict replace force");
			tops.add("fill " + x0 + " " + (y1 - drop + 1) + " " + z + " " + x1 + " " + y1 + " " + z + " minecraft:air strict");
		}
		out.addAll(tops);
		return out;
	}

	/**
	 * Slab k's land dug out, SH_DIG_AHEAD before it lets go (the pass draws it in its place over the hole from then): its columns cut
	 * through from SH_TOP_D under the target's ground up to their real tops (the land's read: a mountain, the trees on it, the snow on
	 * them, all of it, so nothing is left hanging over the pit), the walls' bands as they are cut; a column not read cleared to SH_ABOVE
	 * over the target's ground and from its own ground SH_SURF_LO..SH_SURF_HI; the water and lava round the rim next to it sealed in;
	 * and the plants and leaves left hanging over the edge, and what is left of trees cut through there, cleared the tick after.
	 */
	static void top(Plan p, ShGeo g, Land l, int k, int sky) {
		ShGeo.Slab s = g.slabs.get(k);
		int by = p.by, bx = p.bx, bz = p.bz;
		double cx = (double) bx + 0.5, cz = (double) bz + 0.5;
		double[][] c = s.corners();
		double x0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
		// (its corners and its edges along the rings, which wander out past the corners)
		List<double[]> pts = new ArrayList<>();
		for (double[] q : c) {
			pts.add(q);
		}
		for (int i = 0; i <= 16; i++) {
			double th = s.th0() + (s.th1() - s.th0()) * (double) i / 16.0;
			for (int j : new int[] {s.ring(), s.ring() + 1}) {
				double r = g.ringR(j, th);
				pts.add(new double[] {r * Math.cos(th), r * Math.sin(th)});
			}
		}
		// (Rust's order: the corners first, then the edge points; min and max do not care)
		for (double[] q : pts) {
			x0 = Math.min(x0, q[0]);
			z0 = Math.min(z0, q[1]);
			x1 = Math.max(x1, q[0]);
			z1 = Math.max(z1, q[1]);
		}
		boolean rimSlab = s.ring() + 1 >= g.rings.size();
		double m = rimSlab ? SH_OUT + 2.0 : 3.0;
		int xa = (int) Math.floor(cx + x0 - m), xb = (int) Math.ceil(cx + x1 + m);
		int za = (int) Math.floor(cz + z0 - m), zb = (int) Math.ceil(cz + z1 + m);
		int top = Math.min(by + SH_ABOVE, sky);
		Blocks b = new Blocks();
		Blocks seal = new Blocks();
		boolean any = false;
		for (int z = za; z <= zb; z++) {
			for (int x = xa; x <= xb; x++) {
				double dx = (double) x + 0.5 - cx, dz = (double) z + 0.5 - cz;
				double r = Math.hypot(dx, dz), a = Math.atan2(dz, dx);
				double rim = g.rim(a);
				int j = g.slabOn(r, a, rim);
				if (j == k) {
					any = true;
					int real = l.topAt(bx, bz, x, z);
					int hi = real != Integer.MIN_VALUE ? Math.max(Math.min(real - 1, sky), by - SH_TOP_BAND) : top;
					for (ShGeo.Band bd : g.bands(r, a, rim, by, by - SH_TOP_D - 1, hi)) {
						if (bd.air()) {
							b.run(x, z, bd.lo(), bd.hi(), "minecraft:air");
						}
					}
					if (real == Integer.MIN_VALUE) {
						b.put(x, z, SH_SURF_LO, SH_SURF_HI, "minecraft:air", null, true);
					}
				} else if (j < 0 && rimSlab) {
					// (round the rim: what would run out over the edge, held in)
					if (r < rim + SH_OUT + 1.0) {
						seal.put(x, z, by - SH_TOP_D, by + 12, "minecraft:barrier", "minecraft:water", false);
						seal.put(x, z, by - SH_TOP_D, by + 12, "minecraft:magma_block", "minecraft:lava", false);
					}
				}
			}
		}
		if (!any) {
			return;
		}
		float t = s.t() - SH_DIG_AHEAD;
		// (the seal first: in the same tick, before the land next to it goes)
		if (!seal.runs.isEmpty()) {
			p.act(t - 0.05f, new Plan.Edit(seal));
		}
		p.act(t, new Plan.Edit(b));
		if (rimSlab) {
			Blocks td = Tidy.tidy(xa, za, xb, zb, 18, -1, (x, z) -> {
				double dx = (double) x + 0.5 - cx, dz = (double) z + 0.5 - cz;
				return Math.hypot(dx, dz) < g.rim(Math.atan2(dz, dx)) ? Tidy.Col.CLEARED : Tidy.Col.KEPT;
			});
			if (!td.runs.isEmpty()) {
				p.act(t + 0.05f, new Plan.Edit(td));
			}
		}
	}

	/** The rubble at the pit's foot, by where it lies: what fell in, in drifts of one kind or another. */
	static String rubble(double zone) {
		if (zone < 0.22) {
			return "minecraft:cobbled_deepslate";
		} else if (zone < 0.42) {
			return "minecraft:cobblestone";
		} else if (zone < 0.56) {
			return "minecraft:stone";
		} else if (zone < 0.7) {
			return "minecraft:coarse_dirt";
		} else if (zone < 0.84) {
			return "minecraft:dirt";
		}
		return "minecraft:tuff";
	}

	/**
	 * Chunk column (x0, z0) of the pit dug on down to bedrock at `t` (and, past the rim, the walls cut back under it), with the walls as
	 * they are cut: rubble on the ledges, moss on a few, roots hanging under the overhangs near the top; the water and lava the walls cut
	 * through sealed in (lava cooled to magma, water to barrier near the top, where it shows as water held at the edge, and to tuff deeper);
	 * and a heap of rubble at its foot, from what fell in.
	 */
	static void deep(Plan p, ShGeo g, Land l, int x0, int z0, float t, int floorY) {
		int by = p.by, bx = p.bx, bz = p.bz;
		double cx = (double) bx + 0.5, cz = (double) bz + 0.5;
		int s = g.seed;
		Blocks b = new Blocks();
		Blocks seal = new Blocks();
		for (int z = z0; z < z0 + 16; z++) {
			for (int x = x0; x < x0 + 16; x++) {
				double dx = (double) x + 0.5 - cx, dz = (double) z + 0.5 - cz;
				double r = Math.hypot(dx, dz);
				double a = Math.atan2(dz, dx);
				double rim = g.rim(a);
				if (r > rim + SH_OUT + 2.0) {
					continue;
				}
				// (the column's real top and ground, where the land was read)
				int top = l.topAt(bx, bz, x, z);
				int ground = l.groundAt(bx, bz, x, z, by + 1);
				if (r > rim - SH_IN) {
					// (the walls' water and lava held in, out past where they are cut: lava cooled to magma, water to barrier near the
					// top, where it shows as the water held at the edge, and to tuff deeper, well under any water open to the sky: a
					// river or a lake by the rim keeps its surface)
					int topW = Math.max(by + 12, top);
					int split = Math.min(by - 13, top != Integer.MIN_VALUE ? top - 9 : Integer.MAX_VALUE);
					seal.put(x, z, floorY + 1, topW, "minecraft:magma_block", "minecraft:lava", false);
					seal.put(x, z, split + 1, topW, "minecraft:barrier", "minecraft:water", false);
					seal.put(x, z, floorY + 1, split, "minecraft:tuff", "minecraft:water", false);
				}
				double fx = (double) x, fz = (double) z;
				// (a column the collapse took the top of keeps it as it was dug; one past the rim is cut back under it)
				boolean topped = r < rim;
				int hiTop = topped ? by - SH_TOP_D - 1 : by - SH_TOP_BAND - 1;
				List<ShGeo.Band> bands = g.bands(r, a, rim, by, floorY, hiTop);
				boolean anyAir = false;
				for (ShGeo.Band bd : bands) {
					if (bd.air()) {
						b.run(x, z, bd.lo(), bd.hi(), "minecraft:air");
						anyAir = true;
					}
				}
				// the walls' rock darker the deeper (the stone of them only: their ores, dirt and seals kept): tuff from a quarter of the
				// way down, deepslate from half, blackstone at the foot, the bounds between wandering
				if (r > rim - SH_IN - 1.0) {
					double d = (double) (by - floorY);
					double wob = 7.0 * (vnoise(fx, fz, 9.0, s ^ 0x7d0) - 0.5) + 2.0 * (vnoise(fx, fz, 2.5, s ^ 0x7d1) - 0.5);
					int z1 = by - (int) (0.27 * d + wob);
					int z2 = by - (int) (0.5 * d + wob);
					int z3 = by - (int) (0.74 * d + wob);
					for (ShGeo.Band bd : bands) {
						if (bd.air()) {
							continue;
						}
						int[][] spans = {{z2 + 1, z1}, {z3 + 1, z2}, {floorY + 1, z3}};
						String[] blks = {"minecraft:tuff", "minecraft:deepslate", "minecraft:blackstone"};
						for (int q = 0; q < 3; q++) {
							int y0 = Math.max(bd.lo(), spans[q][0]), y1 = Math.min(bd.hi(), spans[q][1]);
							if (y1 >= y0) {
								b.put(x, z, y0, y1, blks[q], "#minecraft:base_stone_overworld", false);
							}
						}
					}
				}
				if (!anyAir) {
					continue;
				}
				// the ledges: rubble on top of a band standing out under one cut back, moss on some; only where the band under it is solid
				// ground there and was buried under more (the land read: where the land round the pit lies at or under the bands, a valley,
				// a river, a slope, there is no ledge, only air, water or open land)
				for (int w = 0; w + 1 < bands.size(); w++) {
					ShGeo.Band bb = bands.get(w), ba = bands.get(w + 1);
					boolean airB = bb.air(), airA = ba.air();
					int loA = ba.lo();
					if (!airB && airA && solid(ground, loA + 2)) {
						double n = vnoise(fx, fz, 4.0, s ^ 0x790 ^ loA);
						if (n > 0.35) {
							int h = n > 0.72 ? 1 : 0;
							double zone = vnoise(fx, fz, 9.0, s ^ 0x791);
							String blk = zone > 0.78 ? "minecraft:moss_block" : zone > 0.55 ? "minecraft:mossy_cobblestone" : rubble(zone * 0.9);
							b.run(x, z, loA, loA + h, blk);
						}
					}
					// the overhangs: roots hanging from under one standing out over one cut back, near the top
					if (airB && !airA && solid(ground, loA) && loA > by - 32 && vnoise(fx, fz, 3.0, s ^ 0x792 ^ loA) > 0.45) {
						b.run(x, z, loA - 1, loA - 1, "minecraft:hanging_roots");
					}
				}
				// the rubble at its foot, where it is cut to the bottom: heaped higher towards the middle
				if (!bands.isEmpty() && bands.get(0).air()) {
					int h = (int) (2.0 + 7.0 * vnoise(fx, fz, 16.0, s ^ 0x793) + 3.0 * vnoise(fx, fz, 5.0, s ^ 0x794)
							+ 9.0 * Math.max(1.0 - r / rim, 0.0));
					double zone = vnoise(fx, fz, 13.0, s ^ 0x795);
					b.run(x, z, floorY + 1, floorY + h, rubble(zone));
					double crown = vnoise(fx, fz, 6.0, s ^ 0x796);
					double lump = mh((x * 73) ^ (z * 179), s, 0x797);
					if (lump > 0.994) {
						// (a trunk that came down with its land)
						b.run(x, z, floorY + h + 1, floorY + h + 2, "minecraft:oak_log");
					} else if (crown > 0.7) {
						b.run(x, z, floorY + h + 1, floorY + h + 1, crown > 0.85 ? "minecraft:grass_block" : "minecraft:coarse_dirt");
					} else if (lump > 0.9) {
						b.run(x, z, floorY + h + 1, floorY + h + 1, "minecraft:mossy_cobblestone");
					}
				}
			}
		}
		if (!seal.runs.isEmpty()) {
			p.act(t - 0.05f, new Plan.Edit(seal));
		}
		if (!b.runs.isEmpty()) {
			p.act(t, new Plan.Edit(b));
		}
	}

	private static boolean solid(int ground, int y) {
		return ground != Integer.MIN_VALUE && y < ground;
	}
}
