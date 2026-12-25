package dev.orbital.naughtylist;

import static dev.orbital.util.RustMath.mh;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.land.Due;
import dev.orbital.land.Land;
import dev.orbital.util.RustMath;
import java.util.ArrayList;
import java.util.List;

/**
 * The snowflake: each of the twenty-seven cuts opened as its beam passes, a molten trench that glows wide in its own colour, then
 * crusts over black until only thin veins of it are left in the bed. The land beside it is burnt, the trees on it fall away from it.
 */
final class NlFlake {
	private NlFlake() {}

	/** How far past a cut's edge the land is worked on (blocks): burnt, swept, its trees felled. */
	static final double BESIDE = 13;

	/** What glows in a cut: the glass over the light (null: the light stands bare), and the light, for each run's nine deer. */
	private static final String[][][] GLOW = {
			{{"red", "shroomlight"}, {"green", "sea_lantern"}, {"yellow", "shroomlight"}, {"white", "sea_lantern"}, {"light_blue", "sea_lantern"},
					{"red", "pearlescent_froglight"}, {"lime", "ochre_froglight"}, {"orange", "shroomlight"}, {"pink", "shroomlight"}},
			{{"red", "glowstone"}, {null, "ochre_froglight"}, {"green", "verdant_froglight"}, {null, "sea_lantern"}, {"red", "sea_lantern"},
					{"light_gray", "sea_lantern"}, {"lime", "verdant_froglight"}, {"orange", "ochre_froglight"}, {"purple", "pearlescent_froglight"}},
			{{"red", "ochre_froglight"}, {"blue", "sea_lantern"}, {"white", "glowstone"}, {"green", "glowstone"}, {null, "shroomlight"},
					{"cyan", "verdant_froglight"}, {"red", "magma_block"}, {"yellow", "glowstone"}, {"magenta", "pearlescent_froglight"}}};

	/** The block in the bed's top of a vein of run `r`'s cut by deer `i`, and the one under it. */
	static String[] glow(int r, int i) {
		String[] k = GLOW[r][i];
		String light = "minecraft:" + k[1];
		return new String[] {k[0] == null ? light : "minecraft:" + k[0] + "_stained_glass", light};
	}

	/** A stretch of a cut: from `q0` to `q1` along it, opened from `due` on. */
	record Part(NlBeams.Cut cut, double q0, double q1, float due) {}

	/** Every cut in stretches, in the order they open. */
	static List<Part> parts(NlGeo geo) {
		List<Part> out = new ArrayList<>();
		for (NlBeams.Cut c : NlBeams.cuts(geo)) {
			double l = length(c), step = c.deer() == 0 ? 14 : 10;
			int n = (int) Math.max(1, Math.round(l / step));
			for (int k = 0; k < n; k++) {
				out.add(new Part(c, l * k / n, l * (k + 1) / n, when(c, l * k / n)));
			}
		}
		out.sort((a, b) -> Float.compare(a.due, b.due));
		return out;
	}

	static double length(NlBeams.Cut c) {
		return Math.hypot(c.bx() - c.ax(), c.bz() - c.az());
	}

	/** When the beam is `q` blocks along its cut. */
	static float when(NlBeams.Cut c, double q) {
		double f = Math.max(0, Math.min(1, q / length(c)));
		if (c.deer() == 0) {
			return c.t0() + (c.t1() - c.t0()) * (float) f;
		}
		double a = 0, b = 1;
		for (int k = 0; k < 16; k++) {
			double m = (a + b) / 2;
			if (NlBeams.ease(m) < f) {
				a = m;
			} else {
				b = m;
			}
		}
		return c.t0() + (c.t1() - c.t0()) * (float) b;
	}

	/** Where column (x, z) lies on a cut: how far along it, across it, its half width there, in half widths, how far past its edge (negative: in it), how deep it is there. */
	private record On(double q, double l, double w, double v, double edge, double deep) {}

	private static On on(NlBeams.Cut c, int id, int seed, double dx, double dz) {
		double len = length(c), ux = (c.bx() - c.ax()) / len, uz = (c.bz() - c.az()) / len;
		double px = dx - c.ax(), pz = dz - c.az(), q = px * ux + pz * uz, l = pz * ux - px * uz;
		double qc = Math.max(0, Math.min(len, q));
		boolean main = c.deer() == 0;
		// (its ends narrow and shallow: a branch's only at its tip, its root opens into the main cut)
		double end = main ? Math.min(qc, len - qc) : len - qc, tip = RustMath.smooth(0, main ? 30 : 18, end);
		double side = l < 0 ? 0 : 500;
		double w = c.width() * (0.42 + 0.58 * tip) * (0.74 + 0.5 * vnoise(q, side + id * 37, 7, seed ^ 0x101)) + 1.6 * (vnoise(dx, dz, 2.3, seed ^ 0x102) - 0.5);
		w = Math.max(0.8, w);
		double off = q < 0 ? Math.hypot(l, q) : q > len ? Math.hypot(l, q - len) : Math.abs(l);
		double deep = (main ? 11.5 : 7.8) * (0.35 + 0.65 * tip) * (0.76 + 0.42 * vnoise(q, id * 53, 11, seed ^ 0x103));
		return new On(q, l, w, off / w, off - w, deep);
	}

	/** A burnt face or bed, `f` of the way down a dig: browns at its lip, black at its foot. */
	static String burnt(int x, int y, int z, double f, int seed) {
		double n = vnoise(x + y * 0.6, z - y * 0.4, 2.6, seed ^ 0x111), m = mh(x * 7_919 + z * 104_729 + y * 31, seed, 0x112);
		f += 0.34 * (n - 0.5) + 0.12 * (m - 0.5);
		if (f < 0.14) {
			return m < 0.5 ? "minecraft:coarse_dirt" : "minecraft:rooted_dirt";
		} else if (f < 0.3) {
			return m < 0.3 ? "minecraft:tuff" : m < 0.7 ? "minecraft:cobbled_deepslate" : "minecraft:brown_terracotta";
		} else if (f < 0.55) {
			return m < 0.45 ? "minecraft:deepslate" : m < 0.75 ? "minecraft:blackstone" : "minecraft:basalt";
		}
		return bed(x, z, seed);
	}

	/** The black bed: coal, blackstone and glassy melt in broad patches. */
	static String bed(int x, int z, int seed) {
		double n = vnoise(x, z, 3.4, seed ^ 0x113), m = mh(x * 7_919 + z * 104_729, seed, 0x114);
		if (n < 0.3) {
			return m < 0.8 ? "minecraft:coal_block" : "minecraft:blackstone";
		} else if (n > 0.72) {
			return m < 0.7 ? "minecraft:smooth_basalt" : "minecraft:basalt";
		} else if (n > 0.55 && m < 0.3) {
			return "minecraft:obsidian";
		}
		return m < 0.78 ? "minecraft:blackstone" : "minecraft:coal_block";
	}

	/** The land burnt beside a cut or a crater, `e` blocks from its edge (null: left). */
	static String scorch(int x, int z, double e, double reach, int seed) {
		double n = 0.6 * vnoise(x, z, 4.5, seed ^ 0x121) + 0.4 * mh(x * 7_919 + z * 104_729, seed, 0x122), f = e / reach + 0.9 * (n - 0.5);
		if (f < 0.16) {
			return n < 0.5 ? "minecraft:blackstone" : n < 0.64 ? "minecraft:coal_block" : "minecraft:basalt";
		} else if (f < 0.42) {
			return n < 0.42 ? "minecraft:gravel" : n < 0.6 ? "minecraft:coarse_dirt" : "minecraft:tuff";
		} else if (f < 0.85) {
			return n < 0.5 ? "minecraft:coarse_dirt" : "minecraft:podzol";
		}
		return null;
	}

	/** One stretch of a cut worked out: opened a tick at a time with its beam, its glow dying back over the next seconds. */
	static void part(Plan q, NlGround g, NlDig dig, Part p, int seed) {
		NlBeams.Cut c = p.cut;
		int id = c.run() * NlBeams.DEER + c.deer();
		double len = length(c), ux = (c.bx() - c.ax()) / len, uz = (c.bz() - c.az()) / len, reach = c.width() * 1.25 + 1.5 + BESIDE;
		boolean first = p.q0 <= 0, last = p.q1 >= len - 1e-6;
		double qa = p.q0 - (first ? reach : 0), qb = p.q1 + (last ? reach : 0);
		// the stretch's columns, and where each lies on the cut
		double mx = c.ax() + ux * (qa + qb) / 2, mz = c.az() + uz * (qa + qb) / 2, half = (qb - qa) / 2;
		int hx = (int) Math.ceil(Math.abs(ux) * half + Math.abs(uz) * reach) + 1, hz = (int) Math.ceil(Math.abs(uz) * half + Math.abs(ux) * reach) + 1;
		int ox = g.bx + (int) Math.round(mx) - hx, oz = g.bz + (int) Math.round(mz) - hz, wide = 2 * hx + 1;
		On[] on = new On[wide * (2 * hz + 1)];
		Land.IntList xz = new Land.IntList();
		for (int k = 0; k < 2 * hz + 1; k++) {
			for (int i = 0; i < wide; i++) {
				int x = ox + i, z = oz + k;
				double px = x - g.bx - c.ax(), pz = z - g.bz - c.az(), along = px * ux + pz * uz, across = Math.abs(pz * ux - px * uz);
				if (along < qa || along >= qb || across > reach || g.at(x, z) == null) {
					continue;
				}
				on[k * wide + i] = on(c, id, seed, x - g.bx, z - g.bz);
				xz.add(x);
				xz.add(z);
			}
		}
		int[] cols = xz.toArray();
		int n = cols.length / 2;
		if (n == 0) {
			return;
		}
		NlDig.Top top = (x, z) -> {
			On o = at(on, wide, ox, oz, x, z);
			if (o == null) {
				o = on(c, id, seed, x - g.bx, z - g.bz);
			}
			Land.Column k = g.at(x, z);
			int now = NlGround.surface(k);
			if (o.v < 1) {
				int d = (int) Math.round(o.deep * Math.pow(1 - Math.pow(o.v, 2.6), 0.85));
				return d < 1 ? NlGround.KEPT : Math.min(now, g.before(x, z) - d);
			}
			// (a broken lip of slag thrown up along it)
			if (o.edge < 2.4 && !k.fluid && !g.has(x, z, NlGround.CUT) && now == g.before(x, z) && vnoise(x, z, 2.6, seed ^ 0x131) > 0.6 && !g.wetNear(x, z)) {
				return now + 1;
			}
			return NlGround.KEPT;
		};
		Blocks b = new Blocks();
		b.urgent = true;
		// (the trees that stand by it, before anything is swept)
		List<int[]> trees = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			int x = cols[2 * i], z = cols[2 * i + 1];
			On o = at(on, wide, ox, oz, x, z);
			Land.Column k = g.at(x, z);
			if (k.trunk >= 3 && !k.fluid && o.v >= 1 && o.edge < 7 + 5 * vnoise(x, z, 9, seed ^ 0x132)) {
				trees.add(new int[] {x, z, k.trunk, k.wood, k.leaves, o.l < 0 ? -1 : 1});
			}
		}
		dig.dig(b, cols, top, (x, y, z, depth) -> {
			if (depth < 0) {
				return bed(x, z, seed);
			}
			On o = at(on, wide, ox, oz, x, z);
			return burnt(x, y, z, depth / (o == null ? 9.0 : Math.max(o.deep, 5)), seed);
		});
		String[] glow = glow(c.run(), c.deer());
		Blocks[] cool = {new Blocks(), new Blocks(), new Blocks()};
		for (int i = 0; i < n; i++) {
			int x = cols[2 * i], z = cols[2 * i + 1];
			On o = at(on, wide, ox, oz, x, z);
			Land.Column k = g.at(x, z);
			g.nearCut(x, z, o.edge);
			if (o.v < 1) {
				g.mark(x, z, NlGround.CUT);
				if ((g.before(x, z) - k.g) / Math.max(o.deep, 1) < 0.42) {
					continue;
				}
				// (the melt runs down the middle, wandering, with cracks off it: wide and bright as the beam passes, then a crust closes over it)
				double mid = Math.abs(o.l - 0.8 * o.w * (vnoise(o.q, id * 71, 8, seed ^ 0x141) - 0.5)), ridge = Math.abs(vnoise(x, z, 5.2, seed ^ 0x142) - 0.5);
				boolean stays = mid < 0.35 + 0.75 * vnoise(o.q, id * 91, 5, seed ^ 0x143) && vnoise(o.q, id * 17, 6, seed ^ 0x144) < 0.82
						|| ridge < 0.028 && vnoise(x, z, 11, seed ^ 0x145) > 0.42;
				if (stays || mid < 0.5 * o.w || ridge < 0.09) {
					b.run(x, z, k.g - 1, k.g - 1, glow[1]);
					b.run(x, z, k.g, k.g, glow[0]);
					if (stays) {
						g.mark(x, z, NlGround.VEIN);
					} else {
						int late = Math.max(0, Math.min(2, (int) (3 * (0.7 * vnoise(x, z, 4, seed ^ 0x146) + 0.45 * (1 - mid / Math.max(1, 0.6 * o.w))))));
						cool[late].put(x, z, k.g - 1, k.g - 1, "minecraft:blackstone", glow[1], false);
						cool[late].put(x, z, k.g, k.g, bed(x, z, seed), glow[0], false);
						g.clear(x, z, NlGround.VEIN);
					}
				}
				continue;
			}
			if (k.fluid || g.has(x, z, NlGround.CUT)) {
				continue;
			}
			// beside it: swept close by, burnt further, thinning out
			if (o.edge < 2.5 + 3 * vnoise(x, z, 6, seed ^ 0x133) && k.top > k.g) {
				dig.sweep(b, x, z, k, 0);
			}
			if (k.g == g.before(x, z) && k.ground > 0) {
				String m = scorch(x, z, o.edge, 9, seed);
				if (m != null) {
					b.put(x, z, k.g, k.g, m, k.ground == 1 ? "minecraft:grass_block" : "minecraft:dirt", false);
					if (k.top == k.g + 1 && !g.has(x, z, NlGround.USED)) {
						b.run(x, z, k.g + 1, k.g + 1, "minecraft:air");
						k.top = k.g;
					}
					k.ground = 0;
				}
			}
		}
		for (int[] t : trees) {
			Land.Column k = g.at(t[0], t[1]);
			if (k.trunk > 0) {
				dig.sweep(b, t[0], t[1], k, 1 + (int) (mh(t[0] * 31 + t[1] * 17, seed, 0x81) * 2));
			}
		}
		dig.strip(b);
		Blocks.When when = (x, z) -> {
			double along = (x - g.bx - c.ax()) * ux + (z - g.bz - c.az()) * uz;
			return when(c, along) + 0.03f;
		};
		for (Blocks.Timed e : b.splitBy((x, z) -> g.due(x, z, when.at(x, z)))) {
			q.act(e.t(), new Plan.Edit(e.blocks()));
		}
		for (int k = 0; k < 3; k++) {
			q.blocks(p.due + 0.9f + 1.5f * k + 0.3f * (float) mh(id * 64 + (int) p.q0, seed, 0x147), cool[k]);
		}
		// (the trees come down after the beam has passed, away from it)
		Due due = new Due();
		for (int[] t : trees) {
			double s = t[5];
			float wait = 0.35f + 0.4f * (float) mh(t[0] * 31 + t[1], seed, 0x148);
			dig.fell(due, c.t1(), t[0], t[1], t[2], t[3], t[4], -uz * s, ux * s, true, (x, z, k) -> k.g == g.before(x, z), (x, z) -> when.at(x, z) + wait);
		}
		due.push(q);
	}

	private static On at(On[] on, int wide, int ox, int oz, int x, int z) {
		int i = x - ox, k = z - oz;
		return i < 0 || k < 0 || i >= wide || k * wide + i >= on.length ? null : on[k * wide + i];
	}
}
