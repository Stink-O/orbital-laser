package dev.orbital.downfall;

import static dev.orbital.Plan.surf;
import static dev.orbital.downfall.DfGeo.BERM_END;
import static dev.orbital.downfall.DfGeo.CRATER_D;
import static dev.orbital.downfall.DfGeo.CRATER_R;
import static dev.orbital.downfall.DfGeo.DFD_N;
import static dev.orbital.downfall.DfGeo.FALL1;
import static dev.orbital.downfall.DfGeo.HOLE_H;
import static dev.orbital.downfall.DfGeo.LIFE;
import static dev.orbital.downfall.DfGeo.OPEN;
import static dev.orbital.downfall.DfGeo.REAL_A;
import static dev.orbital.downfall.DfGeo.REST;
import static dev.orbital.downfall.DfGeo.SETTLE;
import static dev.orbital.downfall.DfGeo.SKID_W;
import static dev.orbital.downfall.DfGeo.SLIDE;
import static dev.orbital.downfall.DfGeo.SLOPE;
import static dev.orbital.downfall.DfGeo.XP;
import static dev.orbital.util.RustMath.fmt;
import static dev.orbital.downfall.DfUtil.halfW;
import static dev.orbital.util.RustMath.vnoise;

import dev.orbital.Plan;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The Downfall's land (the `if terrain` part of strike.rs's `downfall_plan` and the `df_*` stages it schedules): the meteor
 * chunks' craters, the stern's crater, the land levelled, the gouge, the heaps along the hull, the crushing under it, the
 * wreck, the black hole's crater, arms, scar and shaft. Every stage is worked out when it is due and kept small (a stretch of
 * the hull, a few thousand commands): the old Java version stalled for seven seconds at about 32 s in one stage.
 *
 * The random numbers are drawn in the Rust's order (the plan's `later` calls each draw one for their stage's own, and a
 * stage draws as its Rust twin does), so the same target gives the same land. Where a Rust stage sets `p.bx, p.bz` to
 * somewhere else, the Java stage works on a plan at that column that shares the random numbers, and its events are
 * appended to the stage's own.
 */
final class DfLand {
	private DfLand() {}

	private static final String AIR = "minecraft:air";

	/** A plan at column (bx, bz), sharing the stage's random numbers (`p.bx, p.bz = ...` in the Rust). */
	private static Plan at(Plan p, int bx, int bz) {
		return new Plan(p.laser, p.rng, bx, p.by, bz);
	}

	private static void spare(Plan p, float t, String cmd) {
		p.act(t, new Plan.Spare(cmd));
	}

	/** Everything left standing over a blast of radius `r`, from `y0` up to the sky, on the spare budget, in bands (a fill's cap). */
	private static void clearAbove(Plan p, float t, int r, int y0, int sky, double rough) {
		int y = y0;
		while (y <= sky) {
			int top = Math.min(y + 19, sky);
			for (String c : p.disc(r, y, top, AIR, rough, null)) {
				spare(p, t, c);
			}
			y = top + 1;
		}
	}

	/** Like `Plan.dig`, but lining only the disc's wall and in the commonest ground: for big craters. */
	private static void digRim(Plan p, int r, int yLo, int yHi, float t, double rough) {
		String prim = p.laser.lining()[0].block();
		List<int[]> rs = p.rects(r, rough);
		for (String tag : new String[] {"#minecraft:base_stone_overworld", "#minecraft:dirt", "#minecraft:sand"}) {
			for (String c : Plan.edgeFills(rs, yLo - 1, yHi, prim, tag, 2)) {
				p.at(t - 0.05f, c);
			}
		}
		for (String c : Plan.fills(rs, yLo, yHi, AIR, null, 0)) {
			p.at(t, c);
		}
	}

	private static String falling(String blk, String x, String y, String z, double vx, double vy, double vz) {
		return "summon minecraft:falling_block " + x + " " + y + " " + z + " {BlockState:" + Plan.fallingState(blk)
				+ ",Time:1,DropItem:0b,Motion:[" + fmt(vx, 3) + "d," + fmt(vy, 3) + "d," + fmt(vz, 3) + "d]}";
	}

	// ---- a meteor's crater, and a heap of the wreck ----

	private static String rowFill(int rr, int dz, int yLo, int yHi, String block, String replace) {
		int hw = (int) (Math.sqrt(Math.max((double) (rr * rr - dz * dz), 0.0)) + 0.35);
		return "fill ~-" + hw + " ~" + yLo + " ~" + dz + " ~" + hw + " ~" + yHi + " ~" + dz + " " + block + replace;
	}

	private static void rows(Plan p, float t, int x, int z, int rr, int yLo, int yHi, String block, String replace) {
		for (int dz = -rr; dz <= rr; dz++) {
			p.at(t, surf(x, z, rowFill(rr, dz, yLo, yHi, block, replace)));
		}
	}

	/**
	 * One meteor's crater (cls: 0 tiny, 1 medium, 2 big) at column (x, z), dug at `tl` (strike.rs's `meteor_crater`): a round bowl,
	 * its walls fused, a meteorite at the bottom, a lip of thrown-up rubble, scorch marks and fires round it.
	 */
	static void meteorCrater(Plan p, int x, int z, int cls, float tl) {
		int r = new int[] {3, 6, 11}[cls], d = new int[] {2, 4, 7}[cls];
		int a = r + 2;
		for (String tag : new String[] {"#minecraft:logs", "#minecraft:leaves"}) {
			p.at(tl - 0.05f, surf(x, z, "fill ~-" + a + " ~-14 ~-" + a + " ~" + a + " ~14 ~" + a + " minecraft:air replace " + tag));
		}
		rows(p, tl, x, z, r + 1, 0, 6, AIR, "");
		for (String tag : new String[] {"#minecraft:base_stone_overworld", "#minecraft:dirt", "#minecraft:sand"}) {
			rows(p, tl, x, z, r + 1, -(d + 2), -1, "minecraft:blackstone", " replace " + tag);
		}
		for (int n = 0; n < 1 + 3 * cls; n++) {
			int dx = p.rng.integer(-r, r), dz = p.rng.integer(-r, r);
			p.at(tl, surf(x, z, "fill ~" + (dx - 1) + " ~-" + (d + 2) + " ~" + (dz - 1) + " ~" + (dx + 1) + " ~-1 ~" + (dz + 1)
					+ " minecraft:magma_block replace minecraft:blackstone"));
		}
		for (int k = d - 1; k >= 1; k--) {
			int rk = Math.max((int) RustMath.round(r * Math.sqrt(1.0 - (double) k / ((double) d + 0.5))), 1);
			rows(p, tl, x, z, rk, -(k + 1), -(k + 1), AIR, "");
		}
		String core = new String[] {"minecraft:magma_block", "minecraft:raw_iron_block", "minecraft:ancient_debris"}[cls];
		p.at(tl, surf(x, z, "setblock ~ ~-" + (d + 1) + " ~ " + core));
		if (cls == 2) {
			p.at(tl, surf(x, z, "fill ~-1 ~-" + (d + 1) + " ~-1 ~1 ~-" + (d + 1) + " ~1 minecraft:magma_block replace minecraft:blackstone"));
		}
		rows(p, tl, x, z, r, -1, -1, AIR, "");
		String[] lip = {"minecraft:cobblestone", "minecraft:blackstone", "minecraft:coarse_dirt", "minecraft:gravel", "minecraft:tuff"};
		for (int n = 0; n < new int[] {8, 18, 36}[cls]; n++) {
			double ang = p.rng.uniform(0.0, 2.0 * Math.PI);
			double rr = (double) r + p.rng.uniform(0.6, 2.2);
			int lx = x + (int) RustMath.round(StrictMath.cos(ang) * rr), lz = z + (int) RustMath.round(StrictMath.sin(ang) * rr);
			String blk = p.rng.pick(lip);
			p.at(tl + 0.1f, surf(lx, lz, "setblock ~ ~ ~ " + blk + " keep"));
		}
		for (int n = 0; n < new int[] {3, 6, 10}[cls]; n++) {
			double ang = p.rng.uniform(0.0, 2.0 * Math.PI);
			double rr = (double) r + p.rng.uniform(1.0, (double) r * 1.4 + 2.0);
			int sx = x + (int) RustMath.round(StrictMath.cos(ang) * rr), sz = z + (int) RustMath.round(StrictMath.sin(ang) * rr);
			int s = p.rng.integer(1, 1 + cls);
			String blk = p.rng.pick("minecraft:coarse_dirt", "minecraft:blackstone", "minecraft:coarse_dirt");
			p.at(tl + 0.1f, surf(sx, sz, "fill ~-" + s + " ~-1 ~-" + s + " ~" + s + " ~-1 ~" + s + " " + blk + " replace #minecraft:dirt"));
		}
		for (int n = 0; n < 3 + 4 * cls; n++) {
			double ang = p.rng.uniform(0.0, 2.0 * Math.PI);
			double rr = (double) r + p.rng.uniform(1.0, 5.0);
			int fx = x + (int) RustMath.round(StrictMath.cos(ang) * rr), fz = z + (int) RustMath.round(StrictMath.sin(ang) * rr);
			float dt = (float) p.rng.uniform(0.1, 0.6);
			p.at(tl + dt, surf(fx, fz, "setblock ~ ~ ~ minecraft:fire keep"));
		}
		for (int n = 0; n < new int[] {1, 4, 10}[cls]; n++) {
			double ang = p.rng.uniform(0.0, 2.0 * Math.PI);
			double sp = p.rng.uniform(0.3, 0.9);
			double vx = StrictMath.cos(ang) * sp, vy = p.rng.uniform(0.4, 1.0), vz = StrictMath.sin(ang) * sp;
			String blk = p.rng.pick("minecraft:cobblestone", "minecraft:blackstone", "minecraft:dirt", "minecraft:magma_block");
			p.at(tl + 0.05f, surf(x, z, falling(blk, "~", "~1", "~", vx, vy, vz)));
		}
	}

	private static final String[] WRECK5 = {"minecraft:polished_blackstone", "minecraft:blackstone", "minecraft:polished_deepslate",
			"minecraft:deepslate_tiles", "minecraft:obsidian"};

	/** A heap of the wreck lying on the ground at column (x, z): dark metal, a few of its green lights still glowing in it. */
	static void pile(Plan p, int x, int z, float t, int s) {
		String a = p.rng.pick(WRECK5);
		String b = p.rng.pick(WRECK5);
		p.at(t, surf(x, z, "fill ~-" + s + " ~ ~-" + s + " ~" + s + " ~" + Math.max(s, 1) + " ~" + s + " " + a + " keep"));
		p.at(t, surf(x, z, "fill ~-" + s + " ~ ~ ~" + s + " ~ ~ " + b));
		if (p.rng.next() < 0.6) {
			String lit = p.rng.pick("minecraft:verdant_froglight", "minecraft:green_stained_glass", "minecraft:tinted_glass");
			p.at(t + 0.05f, surf(x, z, "setblock ~ ~ ~ " + lit));
		}
		if (p.rng.next() < 0.5) {
			p.at(t + 0.4f, surf(x + s + 1, z, "setblock ~ ~ ~ minecraft:fire keep"));
		}
	}

	// ---- the crash ----

	/** Where the stern strikes: everything over the ground round it blasted away, a crater, its walls fused. */
	static void impact(Plan p0, DfGeo g, int sky) {
		float t = FALL1;
		Plan p = at(p0, (int) Math.floor(g.c0[0]), (int) Math.floor(g.c0[1]));
		int by = p.by;
		for (String c : p.disc(48, by + 1, by + 20, AIR, 0.12, null)) {
			p.at(t + 0.1f, c);
		}
		clearAbove(p, t + 0.2f, 48, by + 21, sky, 0.12);
		for (int d = 0; d < 12; d += 2) {
			int r = Math.max((int) (36.0 * Math.sqrt(1.0 - (double) d / 12.5)), 4);
			float tl = t + 0.15f + (float) d * 0.05f;
			digRim(p, r, by - d - 1, by - d, tl, 0.1);
			p.mottle(r, by - d - 1, by - d, tl, 10);
		}
		for (int n = 0; n < 30; n++) {
			double a = p.rng.uniform(0.0, 2.0 * Math.PI);
			double rr = p.rng.uniform(38.0, 70.0);
			float dt = (float) p.rng.uniform(0.5, 3.0);
			p.at(t + dt, surf(p.bx + (int) (StrictMath.cos(a) * rr), p.bz + (int) (StrictMath.sin(a) * rr), "setblock ~ ~ ~ minecraft:fire keep"));
		}
		p0.ev.addAll(p.ev);
	}

	/** Round where the stern comes to rest the land is flattened to the target's level (the ground the black hole later tears its blocks from), and charred. */
	static void level(Plan p0, DfGeo g, int sky) {
		float t = FALL1 + SLIDE * 0.6f;
		Plan p = at(p0, (int) Math.floor(g.ps[0]), (int) Math.floor(g.ps[1]));
		int by = p.by;
		for (String c : p.disc(88, by + 1, by + 15, AIR, 0.1, null)) {
			p.at(t, c);
		}
		clearAbove(p, t + 0.5f, 88, by + 16, sky, 0.1);
		Object[][] layers = {{96, "minecraft:coarse_dirt", "minecraft:grass_block"}, {92, "minecraft:blackstone", "minecraft:dirt"},
				{90, "minecraft:smooth_basalt", "minecraft:sand"}};
		for (Object[] l : layers) {
			for (String c : p.disc((Integer) l[0], by - 2, by, (String) l[1], 0.12, (String) l[2])) {
				float dt = (float) p.rng.next() * 1.5f;
				p.at(t + 0.6f + dt, c);
			}
		}
		p0.ev.addAll(p.ev);
	}

	/** What a gouge's profile says of the stretch at `d` along it: its half-width, its depth and when it is cut. */
	record Prof(double hw, int depth, float t) {}

	interface Profile {
		Prof at(double d);
	}

	/** The profile of the stern's skid along the ground. */
	static Profile skid(double skid) {
		return d -> new Prof(SKID_W, DfGeo.skidDepth(d / skid), DfGeo.skidT(d / skid));
	}

	/** The profile of the slot under the buried keel (carved on the spare budget once the crash's own work is done). */
	static Prof keel(double a) {
		double[] sl = DfGeo.slot(a);
		return new Prof(sl[0], (int) sl[1], FALL1);
	}

	private static String cutFill(boolean alongX, int c, int n0, int n1, int y0, int y1, String what) {
		return alongX ? "fill " + c + " " + y0 + " " + n0 + " " + c + " " + y1 + " " + n1 + " " + what
				: "fill " + n0 + " " + y0 + " " + c + " " + n1 + " " + y1 + " " + c + " " + what;
	}

	/**
	 * The stretch `d0..d1` blocks of a gouge from `from` along `dir` (unit, xz), each column cut when `prof(d)` says, as wide
	 * and as deep as it says: its walls and floor fused into the lining, a little molten rock and fire, whatever stood over it
	 * cleared to the sky (down from its own top, on the spare budget). `spare` (a time): only the cut itself, queued at that time
	 * on the spare budget, in order.
	 */
	static void cut(Plan p, double[] from, double[] dir, double d0, double d1, Float spare, Profile prof) {
		int by = p.by;
		boolean alongX = Math.abs(dir[0]) >= Math.abs(dir[1]);
		double m = alongX ? dir[0] : dir[1], n = alongX ? dir[1] : dir[0];
		double pm = alongX ? from[0] : from[1], pn = alongX ? from[1] : from[0];
		double ma = pm + m * d0, mb = pm + m * d1;
		int cLo = (int) Math.floor(Math.min(ma, mb) - 0.5) - 1, cHi = (int) Math.ceil(Math.max(ma, mb) - 0.5) + 1;
		for (int c = cLo; c <= cHi; c++) {
			double d = ((double) c + 0.5 - pm) / m;
			if (d < d0 || d >= d1) {
				continue;
			}
			Prof pr = prof.at(d);
			if (pr == null) {
				continue;
			}
			double hw = pr.hw();
			int depth = pr.depth();
			float t = pr.t();
			double nc = pn + n * d;
			int k0 = 0;
			while (k0 <= depth) {
				int j1 = Math.min(k0 + 2, depth);
				double w = hw - (double) j1 * SLOPE;
				if (w < 0.5) {
					break;
				}
				double e = w / Math.abs(m);
				int n0 = (int) Math.ceil(nc - e - 0.5), n1 = (int) Math.floor(nc + e - 0.5);
				String cmd = cutFill(alongX, c, n0, n1, by - j1, by - k0, AIR);
				if (spare != null) {
					spare(p, spare, cmd);
				} else {
					p.at(t, cmd);
				}
				k0 += 3;
			}
			double e = hw / Math.abs(m);
			int n0 = (int) Math.ceil(nc - e - 0.5), n1 = (int) Math.floor(nc + e - 0.5);
			int y0 = by - depth;
			if (spare != null) {
				continue;
			}
			// whatever stands over it, down from its own top, in pieces (a fill's cap), on the spare budget
			int a = n0;
			while (a <= n1) {
				int b = Math.min(a + 31, n1);
				int mid = (a + b) / 2;
				int x = alongX ? c : mid, z = alongX ? mid : c;
				String rel = alongX ? "fill ~ ~30 ~" + (a - mid) + " ~ " + (by + 1) + " ~" + (b - mid) + " minecraft:air"
						: "fill ~" + (a - mid) + " ~30 ~ ~" + (b - mid) + " " + (by + 1) + " ~ minecraft:air";
				spare(p, t + 0.1f, surf(x, z, rel));
				a = b + 1;
			}
			// its lips charred, molten rock left along its floor, fires catching
			String[][] lips = {{"minecraft:coarse_dirt", "minecraft:grass_block"}, {"minecraft:blackstone", "minecraft:dirt"}};
			for (String[] l : lips) {
				String what = l[0] + " replace " + l[1];
				p.at(t + 0.4f, cutFill(alongX, c, n0 - 10, n0 - 3, by - 3, by + 1, what));
				p.at(t + 0.4f, cutFill(alongX, c, n1 + 3, n1 + 10, by - 3, by + 1, what));
			}
			int mid = (int) Math.floor(nc);
			if (Math.floorMod(c, 7) == 0) {
				int w = p.rng.integer(-(int) (hw * 0.6), (int) (hw * 0.6));
				p.at(t + 0.5f, cutFill(alongX, c, mid + w - 1, mid + w + 1, y0, y0, "minecraft:magma_block"));
			}
			if (Math.floorMod(c, 11) == 0) {
				p.at(t + 0.6f, cutFill(alongX, c, mid, mid, y0, y0, "minecraft:lava"));
			}
			if (Math.floorMod(c, 4) == 0) {
				int lip = p.rng.next() < 0.5 ? n0 - p.rng.integer(2, 8) : n1 + p.rng.integer(2, 8);
				int x = alongX ? c : lip, z = alongX ? lip : c;
				float dt = (float) p.rng.uniform(0.3, 2.0);
				p.at(t + dt, surf(x, z, "setblock ~ ~ ~ minecraft:fire keep"));
			}
			if (Math.floorMod(c, 9) == 0) {
				int x = alongX ? c : mid, z = alongX ? mid : c;
				double pitch = p.rng.uniform(0.5, 0.75);
				p.at(t, "playsound minecraft:block.stone.break block @a " + x + " " + by + " " + z + " 4 " + fmt(pitch, 2));
			}
		}
	}

	// ---- it buries itself ----

	private static final String[] BERM_BODY = {"minecraft:dirt", "minecraft:coarse_dirt", "minecraft:stone", "minecraft:gravel", "minecraft:dirt"};

	/**
	 * The ground the hull shoves aside, heaped along both its sides for the stretch `a0..a1` along it (a stage each): each heap
	 * a stack of earth and stone on the ground, some capped with rubble, built once the hull beside it has sunk most of the way in.
	 */
	static void berms(Plan p, DfGeo g, double a0, double a1) {
		String[] cap = {"minecraft:gravel", "minecraft:cobblestone", "minecraft:coarse_dirt"};
		DfGeo.Pose rest = g.pose(REST);
		double a = a0;
		while (a < a1) {
			for (double side : new double[] {-1.0, 1.0}) {
				double e = 4.0;
				while (e < 64.0) {
					double ja = a + p.rng.uniform(-2.5, 2.5), je = e + p.rng.uniform(-2.5, 2.5);
					double x = ja + XP;
					double hw = Math.max(Math.max(halfW(x - 7.0), halfW(x)), halfW(x + 7.0));
					double[] q = rest.world(x, 0.0, side * (hw + je));
					int cx = (int) Math.floor(q[0]), cz = (int) Math.floor(q[2]);
					double lump = 0.75 + 0.5 * vnoise(q[0], q[2], 18.0, g.seed ^ 0x77);
					double ends = Math.min(Math.max(0.0, Math.min(1.0, (ja + 80.0) / 40.0)), Math.max(0.0, Math.min(1.0, (BERM_END - ja) / 40.0)));
					boolean reach = je < 40.0 + 24.0 * vnoise(q[0], q[2], 30.0, g.seed ^ 0x99);
					int h = (int) RustMath.round(DfGeo.bermH(x, je) * lump * ends * (reach ? 1.0 : 0.0));
					float ts = g.sunkBy(x, 0.6);
					if (h >= 1) {
						String blk = p.rng.pick(BERM_BODY);
						int r = p.rng.integer(3, 5);
						p.at(ts, surf(cx, cz, "fill ~-" + r + " ~-4 ~-" + r + " ~" + (r - 1) + " ~" + (h - 1) + " ~" + (r - 1) + " " + blk + " replace minecraft:water"));
						p.at(ts, surf(cx, cz, "fill ~-" + r + " ~ ~-" + r + " ~" + (r - 1) + " ~" + (h - 1) + " ~" + (r - 1) + " " + blk + " keep"));
						if (h >= 3 && p.rng.next() < 0.45) {
							String cp = p.rng.pick(cap);
							int c = p.rng.integer(1, 2);
							int top = p.rng.integer(0, 1);
							p.at(ts, surf(cx, cz, "fill ~-" + c + " ~ ~-" + c + " ~" + c + " ~" + top + " ~" + c + " " + cp + " keep"));
						}
					}
					e += 6.0;
				}
			}
			a += 6.0;
		}
	}

	/** Earth spilling back off the heaps against the hull as it settles: `n` falling blocks. */
	static void spills(Plan p, DfGeo g, int n) {
		DfGeo.Pose rest = g.pose(REST);
		float t0 = FALL1 + SLIDE;
		for (int i = 0; i < n; i++) {
			double x = p.rng.uniform(-80.0, BERM_END) + XP;
			double side = p.rng.next() < 0.5 ? -1.0 : 1.0;
			double e = 14.0 + p.rng.uniform(-4.0, 6.0);
			double[] q = rest.world(x, 0.0, side * (halfW(x) + e));
			double ix = -rest.d[0] * side, iz = -rest.d[2] * side;
			double sp = p.rng.uniform(0.15, 0.45);
			String blk = p.rng.pick(BERM_BODY);
			float tl = Math.max(t0 + (float) p.rng.uniform(0.6, (double) SETTLE + 1.5), g.sunkBy(x, 0.6) + 0.3f);
			double y = g.by + DfGeo.bermH(x, e) + 1.0;
			p.at(tl, "summon minecraft:falling_block " + fmt(q[0], 1) + " " + fmt(y, 1) + " " + fmt(q[2], 1) + " {BlockState:"
					+ Plan.fallingState(blk) + ",Time:1,DropItem:0b,Motion:[" + fmt(ix * sp, 3) + "d,0.15d," + fmt(iz * sp, 3) + "d]}");
		}
	}

	/**
	 * Whatever stood on the land under the hull, from `a0` to `a1` along from the stern's pivot, crushed by it as it came down
	 * there (on the spare budget, after the slot): in 8 by 8 cells, each cleared from 16 over its middle column's top down into
	 * the ground, along the stern's slot to the land's own level, further on scraped a few blocks down, here and there a crater,
	 * its edges ragged; what is left is scorched and broken.
	 */
	static void swallowed(Plan p, DfGeo g, double a0, double a1) {
		DfGeo.Pose rest = g.pose(REST);
		int by = p.by;
		String[] ground = {"coarse_dirt", "gravel", "coarse_dirt", "rooted_dirt", "cobblestone", "tuff"};
		String[] rubble = {"cobblestone", "blackstone", "basalt", "cobbled_deepslate", "gravel"};
		double a = a0;
		while (a < Math.min(a1, 1040.0)) {
			double x = a + XP;
			double hw = halfW(x) - 4.0;
			float ts = Math.max(g.sunkBy(x - 4.0, 0.0), g.sunkBy(x + 4.0, 0.0)) + 0.1f;
			double inner = DfGeo.slot(a)[0] + 16.0;
			double z = -hw;
			while (z <= hw) {
				double[] q = rest.world(x, 0.0, z);
				int cx = (int) Math.floor(q[0] + p.rng.uniform(-2.0, 2.0)), cz = (int) Math.floor(q[2] + p.rng.uniform(-2.0, 2.0));
				int r = p.rng.integer(4, 5);
				if (Math.abs(z) > hw - 14.0 * vnoise(q[0], q[2], 20.0, g.seed ^ 0x5d)) {
					z += 8.0;
					continue;
				}
				int s1 = r - 1;
				spare(p, ts, surf(cx, cz, "fill ~-" + r + " ~16 ~-" + r + " ~" + s1 + " ~1 ~" + s1 + " minecraft:air"));
				int k;
				if (a < REAL_A) {
					int lv = by + 1 + (int) Math.min(Math.max((Math.abs(z) - inner), 0.0) * 0.28 + Math.max(a - 110.0, 0.0) * 0.3
							+ 3.0 * vnoise(q[0], q[2], 24.0, g.seed ^ 0x31), 24.0);
					spare(p, ts, surf(cx, cz, "fill ~-" + r + " ~ ~-" + r + " ~" + s1 + " " + lv + " ~" + s1 + " minecraft:air"));
					k = 0;
				} else {
					boolean crater = p.rng.next() < 0.12;
					k = 1 + (int) RustMath.round(5.0 * vnoise(q[0], q[2], 40.0, g.seed ^ 0x6b));
					if (crater) {
						k += 3 + (int) (4.0 * p.rng.next());
					}
					spare(p, ts, surf(cx, cz, "fill ~-" + r + " ~ ~-" + r + " ~" + s1 + " ~-" + k + " ~" + s1 + " minecraft:air"));
				}
				String gr = ground[(int) (p.rng.next() * ground.length) % ground.length];
				float tl = ts + 0.5f;
				spare(p, tl, surf(cx, cz, "fill ~-" + r + " ~-" + (k + 4) + " ~-" + r + " ~" + s1 + " ~-" + Math.max(k, 1) + " ~" + s1
						+ " minecraft:" + gr + " replace #minecraft:dirt"));
				if (p.rng.next() < 0.35) {
					String rb = rubble[(int) (p.rng.next() * rubble.length) % rubble.length];
					int dx = (int) (p.rng.next() * 6.0) - 3, dz = (int) (p.rng.next() * 6.0) - 3;
					int hgt = (int) (p.rng.next() * 2.0);
					int dz2 = dz + (int) (p.rng.next() * 2.0);
					spare(p, tl, surf(cx, cz, "fill ~" + dx + " ~ ~" + dz + " ~" + (dx + 1) + " ~" + hgt + " ~" + dz2 + " minecraft:" + rb));
				}
				z += 8.0;
			}
			a += 8.0;
		}
	}

	/** The wreck strewn round it: pieces lying where the black hole will tear them up (`DfGeo.torn`), and heaps along the gouge's lips. */
	static void wreck(Plan p, DfGeo g) {
		float t = FALL1 + SLIDE + 0.3f;
		String[] wr = {"minecraft:polished_blackstone", "minecraft:polished_deepslate", "minecraft:obsidian", "minecraft:deepslate_tiles"};
		for (int i = 0; i < DFD_N; i++) {
			DfGeo.Torn tn = g.torn(i);
			if (tn.wreck()) {
				String blk = p.rng.pick(wr);
				int y = g.ground(tn.x(), tn.z()) + 1;
				if (tn.big()) {
					p.at(t + 0.2f, "fill " + (tn.x() - 1) + " " + y + " " + (tn.z() - 1) + " " + tn.x() + " " + (y + 1) + " " + tn.z() + " " + blk);
				} else {
					p.at(t + 0.2f, "setblock " + tn.x() + " " + y + " " + tn.z() + " " + blk);
				}
			}
		}
		DfGeo.Pose rest = g.pose(FALL1 + SLIDE);
		for (int k = 0; k < 28; k++) {
			double x = p.rng.uniform(-560.0, -100.0);
			double z = p.rng.uniform(78.0, 115.0) * (k % 2 == 0 ? 1.0 : -1.0);
			double[] q = rest.world(x, 0.0, z);
			if (Math.hypot(q[0] - g.ps[0], q[2] - g.ps[1]) < 100.0) {
				continue;
			}
			int s = p.rng.pick(1, 1, 2);
			float dt = (float) p.rng.uniform(0.0, 0.8);
			pile(p, (int) Math.floor(q[0]), (int) Math.floor(q[2]), t + dt, s);
		}
	}

	// ---- the black hole ----

	/**
	 * The black hole, in stages each worked out just before it starts: 0 the torn blocks and the heart of the crater, 1 the
	 * spiral arms, 2 the crater opened out, 3 to 5 the collapse's shaft (top, middle, bottom), 6 the rubble, 7 and 8 the scar.
	 */
	static void hole(Plan p0, DfGeo g, int floorY, int stage) {
		float t = OPEN;
		Plan p = at(p0, (int) Math.floor(g.ps[0]), (int) Math.floor(g.ps[1]));
		int bx = p.bx, bz = p.bz;
		if (stage == 0) {
			holeTear(p, g);
		}
		if (stage == 1) {
			holeArms(p, bx, bz);
		}
		if (stage == 2) {
			crater(p, Double.POSITIVE_INFINITY, t + 8.3f, 2.4f);
		}
		if (stage == 6) {
			rubble(p, g, t + 10.7f);
		}
		if (stage == 7 || stage == 8) {
			scar(p, g, t + 10.9f, stage - 7);
		}
		if (stage >= 3 && stage < 6) {
			collapse(p, g, floorY, CRATER_D, stage - 3);
		}
		p0.ev.addAll(p.ev);
	}

	/** The black hole's crater: a bowl CRATER_R across and CRATER_D deep, dug in layers of three, each a ragged disc, out to `rCap`, from `t0` over `dt`. */
	static void crater(Plan p, double rCap, float t0, float dt) {
		int by = p.by;
		int d = 0;
		while (d < CRATER_D) {
			double r = Math.min(CRATER_R * StrictMath.pow(1.0 - (double) d / (double) CRATER_D, 1.0 / 1.6), rCap);
			if (r >= 3.0) {
				float tl = t0 + dt * (float) d / (float) CRATER_D;
				List<int[]> rs = p.rects((int) r, 0.14);
				for (String c : Plan.fills(rs, by - d - 2, by - d, AIR, null, 0)) {
					p.at(tl, c);
				}
			}
			d += 3;
		}
	}

	private static void holeTear(Plan p, DfGeo g) {
		float t = OPEN;
		int by = p.by;
		for (int i = 0; i < DFD_N; i++) {
			DfGeo.Torn tn = g.torn(i);
			float tl = t + tn.t();
			int gy = g.ground(tn.x(), tn.z());
			int y = tn.wreck() ? gy + 1 : gy - (tn.big() ? 1 : 0);
			if (tn.big()) {
				p.at(tl, "fill " + (tn.x() - 1) + " " + y + " " + (tn.z() - 1) + " " + tn.x() + " " + (y + 1) + " " + tn.z() + " minecraft:air");
			} else {
				p.at(tl, "setblock " + tn.x() + " " + y + " " + tn.z() + " minecraft:air");
			}
			if (i % 6 == 0) {
				p.at(tl, "particle minecraft:block{block_state:\"minecraft:blackstone\"} " + tn.x() + " " + (by + 1) + " " + tn.z() + " 0.8 0.3 0.8 0.3 20 force");
			}
		}
		crater(p, 44.0, t + 0.4f, 2.0f);
	}

	/** The land dragged round into spiral arms, from the outside in. */
	private static void holeArms(Plan p, int bx, int bz) {
		float t = OPEN;
		String[] arms = {"minecraft:blackstone", "minecraft:basalt", "minecraft:sculk", "minecraft:smooth_basalt", "minecraft:crying_obsidian"};
		String[] lips = {"minecraft:gravel", "minecraft:coarse_dirt", "minecraft:cobblestone", "minecraft:blackstone"};
		double a0 = p.rng.uniform(0.0, 2.0 * Math.PI);
		for (int arm = 0; arm < 4; arm++) {
			int lastX = Integer.MIN_VALUE, lastZ = Integer.MIN_VALUE;
			for (int i = 0; i < 150; i++) {
				double u = (double) i / 149.0;
				double rr = 86.0 + 64.0 * u;
				double a = a0 + (double) arm * Math.PI / 2.0 + StrictMath.log(rr / 86.0) * 2.6 + p.rng.uniform(-0.03, 0.03);
				int x = bx + (int) RustMath.round(StrictMath.cos(a) * rr), z = bz + (int) RustMath.round(StrictMath.sin(a) * rr);
				if (x == lastX && z == lastZ) {
					continue;
				}
				lastX = x;
				lastZ = z;
				String blk = p.rng.pick(arms);
				float tl = t + 0.6f + (float) (1.0 - u) * 5.0f;
				int deep = u < 0.7 ? 3 : 2;
				p.at(tl, surf(x, z, "fill ~-1 ~-" + deep + " ~-1 ~1 ~-1 ~1 minecraft:air"));
				for (String tag : new String[] {"#minecraft:dirt", "#minecraft:base_stone_overworld"}) {
					p.at(tl + 0.05f, surf(x, z, "fill ~-1 ~-1 ~-1 ~1 ~-1 ~1 " + blk + " replace " + tag));
				}
				if (i % 2 == 0) {
					int ox = bx + (int) RustMath.round(StrictMath.cos(a) * (rr + 3.0)), oz = bz + (int) RustMath.round(StrictMath.sin(a) * (rr + 3.0));
					String lip = p.rng.pick(lips);
					p.at(tl + 0.1f, surf(ox, oz, "fill ~-1 ~ ~-1 ~1 ~" + (u < 0.5 ? 1 : 0) + " ~1 " + lip + " keep"));
				}
			}
		}
	}

	/** Rubble: the ground and the wreck the hole threw back as it collapsed, in heaps on the crater's floor, the slot and its rim. */
	private static void rubble(Plan p, DfGeo g, float t) {
		String[] rub = {"minecraft:gravel", "minecraft:cobblestone", "minecraft:coarse_dirt", "minecraft:blackstone", "minecraft:cobbled_deepslate", "minecraft:tuff"};
		String[] wr = {"minecraft:polished_blackstone", "minecraft:deepslate_tiles", "minecraft:obsidian"};
		// in the crater
		for (int n = 0; n < 70; n++) {
			double a = p.rng.uniform(0.0, 2.0 * Math.PI);
			double r = CRATER_R * Math.sqrt(p.rng.next()) * 0.9;
			int s = p.rng.integer(1, 4);
			int h = p.rng.integer(0, 2);
			float dt = (float) p.rng.next();
			heap(p, rub, wr, t, g.ps[0] + StrictMath.cos(a) * r, g.ps[1] + StrictMath.sin(a) * r, s, h, dt);
		}
		// along the slot: its floor, and slumped against the foot of its walls
		for (int n = 0; n < 90; n++) {
			double a = p.rng.uniform(40.0, REAL_A - 10.0);
			double[] sl = DfGeo.slot(a);
			double foot = Math.max(sl[0] - sl[1] * SLOPE, 4.0);
			double side = p.rng.next() < 0.5 ? -1.0 : 1.0;
			double b = p.rng.next() < 0.6 ? side * (foot - p.rng.uniform(0.0, 5.0)) : p.rng.uniform(-foot, foot);
			double x = g.ps[0] + g.hf[0] * a - g.hf[1] * b, z = g.ps[1] + g.hf[1] * a + g.hf[0] * b;
			int s = p.rng.integer(1, 3);
			int h = p.rng.integer(0, 3);
			float dt = (float) p.rng.next();
			heap(p, rub, wr, t, x, z, s, h, dt);
		}
		// the rim's lip
		for (int k = 0; k < 64; k++) {
			double a = (double) k / 64.0 * 2.0 * Math.PI + p.rng.uniform(-0.04, 0.04);
			double r = CRATER_R + p.rng.uniform(2.0, 9.0);
			int s = p.rng.integer(2, 4);
			float dt = (float) p.rng.next() * 0.5f;
			heap(p, rub, wr, t, g.ps[0] + StrictMath.cos(a) * r, g.ps[1] + StrictMath.sin(a) * r, s, 1, dt);
		}
	}

	private static void heap(Plan p, String[] rub, String[] wr, float t, double x, double z, int s, int h, float dt) {
		int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
		String a = p.rng.pick(rub);
		String b = p.rng.next() < 0.25 ? p.rng.pick(wr) : p.rng.pick(rub);
		p.at(t + dt, surf(ix, iz, "fill ~-" + s + " ~ ~-" + s + " ~" + s + " ~" + h + " ~" + s + " " + a + " keep"));
		if (s > 1) {
			int s2 = s / 2, h2 = h + 1;
			p.at(t + dt + 0.05f, surf(ix, iz, "fill ~-" + s2 + " ~ ~-" + s2 + " ~" + s2 + " ~" + h2 + " ~" + s2 + " " + b + " keep"));
		}
	}

	/**
	 * The site's ground, scarred: patches over the crater, the slot and the gouge, each a few blocks of scorched stone,
	 * blackstone, basalt, tuff, coarse dirt or gravel, in broad stretches of one or another, glassy obsidian and the odd seam
	 * of magma nearer the hole. Only the top layers, on the spare budget. `side`: the half to one side of the slot, 0, or the other, 1.
	 */
	private static void scar(Plan p, DfGeo g, float t, int side) {
		int seed = g.seed;
		double skid = Math.hypot(g.ps[0] - g.c0[0], g.ps[1] - g.c0[1]);
		double back = Math.min((g.c0[0] - g.ps[0]) * g.hf[0] + (g.c0[1] - g.ps[1]) * g.hf[1], 0.0) - 60.0;
		double a = Math.min(-CRATER_R - 30.0, back);
		while (a < REAL_A + 10.0) {
			double b = side == 0 ? -190.0 : 0.0, b1 = side == 0 ? 0.0 : 190.0;
			while (b < b1) {
				double ja = a + p.rng.uniform(-2.5, 2.5);
				double jb = b + p.rng.uniform(-2.5, 2.5);
				double x = g.ps[0] + g.hf[0] * ja - g.hf[1] * jb, z = g.ps[1] + g.hf[1] * ja + g.hf[0] * jb;
				double r = Math.hypot(ja, jb);
				boolean inSlot = ja >= -80.0 && ja < REAL_A && DfGeo.stepDepth(DfGeo.slot(ja)[0] + 4.0, 0, jb) >= 0;
				double dx = (g.ps[0] - g.c0[0]) / Math.max(skid, 1.0), dz = (g.ps[1] - g.c0[1]) / Math.max(skid, 1.0);
				double ra = (x - g.c0[0]) * dx + (z - g.c0[1]) * dz;
				double rb = Math.abs((z - g.c0[1]) * dx - (x - g.c0[0]) * dz);
				boolean inSkid = skid > 2.0 && ra >= -10.0 && ra < skid + 10.0 && rb < SKID_W + 6.0;
				boolean atStrike = Math.hypot(x - g.c0[0], z - g.c0[1]) < 58.0;
				if (r < CRATER_R + 26.0 || inSlot || inSkid || atStrike) {
					double v = vnoise(x, z, 26.0, seed);
					double w = vnoise(x, z, 9.0, seed ^ 0x5bd1);
					double hot = Math.max(1.0 - r / 70.0, 0.0);
					String blk;
					if (hot > 0.2 && w > 0.62) {
						blk = "minecraft:obsidian";
					} else if (hot > 0.1 && w < 0.08) {
						blk = "minecraft:magma_block";
					} else if (v < 0.16) {
						blk = "minecraft:coarse_dirt";
					} else if (v < 0.3) {
						blk = "minecraft:gravel";
					} else if (v < 0.46) {
						blk = "minecraft:tuff";
					} else if (v < 0.6) {
						blk = "minecraft:blackstone";
					} else if (v < 0.72) {
						blk = "minecraft:basalt";
					} else if (v < 0.84) {
						blk = "minecraft:deepslate";
					} else if (w > 0.5) {
						blk = "minecraft:smooth_basalt";
					} else {
						blk = "minecraft:cobbled_deepslate";
					}
					int s = 3;
					for (String tag : new String[] {"#minecraft:base_stone_overworld", "#minecraft:dirt", "minecraft:blackstone"}) {
						spare(p, t, surf((int) Math.floor(x), (int) Math.floor(z), "fill ~-" + s + " ~-3 ~-" + s + " ~" + s + " ~-1 ~" + s + " " + blk + " replace " + tag));
					}
				}
				b += 7.0;
			}
			a += 7.0;
		}
	}

	private static final String[] FLUNG = {"minecraft:blackstone", "minecraft:polished_deepslate", "minecraft:obsidian", "minecraft:crying_obsidian",
			"minecraft:cobbled_deepslate"};

	/** It collapses: the shaft bored to bedrock, lined, and what it was still holding thrown out over the land (`part` 0, 1, 2: its top, middle and bottom). */
	private static void collapse(Plan p, DfGeo g, int floorY, int bowlD, int part) {
		int by = p.by;
		float tc = OPEN + LIFE;
		int yHi = by - bowlD;
		int i = 0;
		int steps = Math.max((yHi - floorY) / 4 + 1, 1);
		// (the float the Rust's `shaft_rough: f32` holds, widened)
		double rough = (double) (float) p.laser.shaftRough();
		while (yHi >= floorY) {
			if (i * 3 / steps == part) {
				int r = Math.max((int) RustMath.round((double) p.laser.shaftR() - (double) i * 0.2), p.laser.shaftMin());
				float ts = tc + 0.1f + (float) i * 0.06f;
				p.dig(r, Math.max(yHi - 3, floorY), yHi, ts, rough, 1);
				p.mottle(r, Math.max(yHi - 3, floorY), yHi, ts, 3);
			}
			yHi -= 4;
			i++;
		}
		if (part < 2) {
			return;
		}
		int k = 0;
		for (var b : p.laser.bottom()) {
			for (String c : p.disc(b.radius(), floorY + b.from(), floorY + b.to(), b.block(), 0.0, null)) {
				p.at(tc + 0.2f + (float) i * 0.06f + 0.1f * (float) k, c);
			}
			k++;
		}
		double hy = (double) by + HOLE_H;
		for (int n = 0; n < 50; n++) {
			double a = p.rng.uniform(0.0, 2.0 * Math.PI);
			double rr = p.rng.uniform(8.0, 20.0);
			double x = g.ps[0] + StrictMath.cos(a) * rr, z = g.ps[1] + StrictMath.sin(a) * rr;
			double sp = p.rng.uniform(1.2, 2.4);
			double vx = StrictMath.cos(a) * sp, vz = StrictMath.sin(a) * sp;
			double vy = p.rng.uniform(0.3, 1.0);
			String blk = p.rng.pick(FLUNG);
			p.at(tc + 0.05f, falling(blk, fmt(x, 2), fmt(hy, 2), fmt(z, 2), vx, vy, vz));
		}
	}
}
