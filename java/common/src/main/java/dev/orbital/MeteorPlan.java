package dev.orbital;

import static dev.orbital.util.RustMath.u32;
import static dev.orbital.util.RustMath.mh;
import static dev.orbital.Plan.f1;
import static dev.orbital.Plan.f2;
import static dev.orbital.Plan.num;
import static dev.orbital.Plan.surf;

import java.util.List;

/**
 * The Meteor Storm: strike.rs's `meteor_plan`, `meteor_crater` and `extinction`, event for event. Seventy-two meteors over the land
 * round the target, each with its whoosh, its hit heard late, its jolt and a crater, then the extinction impact on the target: the
 * land flattened out to 100, charred out to 135, a crater 125 across with a raised rim, a shaft to bedrock, ejecta out to 250.
 * Where, when and how big each meteor is comes from `met*`, the same as strike.wgsl's (and the client's meteor.MtRocks).
 */
public final class MeteorPlan {
	private MeteorPlan() {}

	private static final float FIRE = StandardPlan.FIRE;
	/** How many meteors, how far out from the target they land, and when the big one lands (after FIRE). */
	static final int MET_N = 72;
	static final double MET_SPAN = 120.0;
	private static final float BIG_T = 13.5f;

	// ---- the meteors: strike.wgsl's met_* (PCG hashes of the meteor's number and the shader's seed: util/RustMath's `mh`) ----

	/**
	 * Where a meteor lands (x, z off the target) and when (seconds after FIRE): a third of them come down together, the fragments
	 * of one that broke up, the rest anywhere, at any time.
	 */
	static double[] where(int i, float seed) {
		int s = u32(seed);
		if (mh(i, s, 5) < 0.33) {
			int c = 100 + Math.min((int) (mh(i, s, 6) * 6.0), 5);
			double ca = mh(c, s, 1) * 2.0 * Math.PI;
			double cr = 24.0 + (MET_SPAN - 30.0) * Math.sqrt(mh(c, s, 2));
			double oa = mh(i, s, 7) * 2.0 * Math.PI;
			double or = 3.0 + 11.0 * mh(i, s, 8);
			double t = 3.0 + 8.5 * mh(c, s, 3) + 1.4 * mh(i, s, 9);
			return new double[] {Math.cos(ca) * cr + Math.cos(oa) * or, Math.sin(ca) * cr + Math.sin(oa) * or, (float) t};
		}
		double a = mh(i, s, 1) * 2.0 * Math.PI;
		double r = 14.0 + (MET_SPAN - 14.0) * Math.sqrt(mh(i, s, 2));
		return new double[] {Math.cos(a) * r, Math.sin(a) * r, (float) (2.5 + 9.5 * mh(i, s, 3))};
	}

	/** The horizontal direction the meteors come in from (strike.wgsl's met_dir); they head the other way, downrange. */
	static double from(float seed) {
		double v = seed * 0.0911;
		return (v - (v < 0 ? Math.ceil(v) : Math.floor(v))) * 2.0 * Math.PI;
	}

	/** 0 tiny, 1 medium, 2 big. */
	static int cls(int i, float seed) {
		double h = mh(i, u32(seed), 4);
		return h < 0.6 ? 0 : h < 0.87 ? 1 : 2;
	}

	private static final float[] JOLT = {0.3f, 0.5f, 0.75f}, JOLT_S = {0.8f, 1.4f, 2.2f};
	private static final double[] LOUD = {0.6, 0.8, 1.0};
	private static final int[] KILL = {4, 8, 14};

	/** A Meteor Storm at block (bx, by, bz) (its point px, py, pz), the shader's `seed`, the player at `me`. */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, double px, double py, double pz, boolean terrain, String dimension,
			float seed, double[] me) {
		Plan p = new Plan(laser, new Rng(Plan.seedAt(bx, by, bz)), bx, by, bz);
		double txd = Plan.r2(px), tyd = Plan.r2(py), tzd = Plan.r2(pz);
		String tx = num(txd), ty = num(tyd), tz = num(tzd);
		float t = FIRE;
		float tb = t + BIG_T;

		// the warning, then the sky starts falling
		p.csound(0.0f, "charge", 10.0f, 1.0f);
		p.csound(3.4f, "lockon", 8.0f, 1.0f);
		p.csound(t, "fire", 10.0f, 1.0f);
		p.csound(t + 0.3f, "storm", 8.0f, 1.0f);
		p.csound(t + 3.0f, "rumble", 6.0f, 1.0f);
		p.csound(t + 8.0f, "rumble", 6.0f, 0.9f);
		// the big one coming in, and its blast reaching the player after its flash (sound: about 343 blocks a second)
		float heard = tb + Plan.late(txd, tyd, tzd, me);
		p.csound(tb - 6.5f, "approach", 10.0f, 1.0f);
		p.csound(heard, "impact", 10.0f, 1.0f);
		// the camera: the air shaking more and more as it comes in, then the hardest jolt of all, and the land shaking on
		float[] build = {0.25f, 0.35f, 0.45f};
		for (int k = 0; k < build.length; k++) {
			p.shake(tb - 3.0f + k, build[k], 1.6f);
		}
		p.shake(heard, 1.0f, 6.0f);
		p.shake(heard + 2.5f, 0.55f, 4.0f);
		p.shake(heard + 6.0f, 0.35f, 4.0f);
		for (int i = 0; i < 5; i++) {
			p.shake(t + 1.0f + i * 2.0f, 0.15f, 2.0f);
		}
		p.csound(heard + 6.0f, "rumble", 9.0f, 0.75f);
		p.csound(heard + 12.0f, "shutdown", 9.0f, 1.0f);

		for (int i = 0; i < MET_N; i++) {
			// each meteor: its whoosh coming down, the blast, a crater where it lands
			double[] w = where(i, seed);
			int x = (int) Math.floor(px + w[0]), z = (int) Math.floor(pz + w[1]);
			int cls = cls(i, seed);
			float tl = t + (float) w[2];
			// its whoosh coming in (where it lands), then its hit once the sound has had time to reach the player: a player further
			// than `playsound` reaches (16 blocks a unit of volume) still hears it from its direction, at `min`, quieter the
			// further off, louder the bigger; sized by the take, not by pitch (only a little variation)
			double pitch = p.rng.uniform(0.97, 1.03);
			double dist = Math.sqrt(Math.pow(x - me[0], 2) + Math.pow(z - me[2], 2));
			double min = Math.max(Math.max(0.3, Math.min(1.0, 1.25 - dist / 320.0)) * LOUD[cls], 0.2);
			String hit = (dist > 90.0 ? "hit_far" : "hit") + (cls + 1);
			String whoosh = "whoosh" + p.rng.integer(1, 2);
			p.at(tl - 1.3f, surf(x, z, "playsound orbitallaser:meteor." + whoosh + " block @a ~ ~ ~ 4 " + f2(pitch) + " " + f2(min * 0.8)));
			float tlHeard = tl + Plan.late(x, tyd, z, me);
			p.at(tlHeard, surf(x, z, "playsound orbitallaser:meteor." + hit + " block @a ~ ~ ~ 4 " + f2(pitch) + " " + f2(min)));
			p.shake(tlHeard, JOLT[cls] * Plan.falloff(dist), JOLT_S[cls]);
			switch (cls) {
				case 0 -> p.at(tl, surf(x, z, "particle minecraft:explosion ~ ~1 ~ 1 1 1 0 4 force"));
				case 1 -> {
					p.at(tl, surf(x, z, "particle minecraft:explosion_emitter ~ ~1 ~ 0 0 0 0 1 force"));
					p.at(tl, surf(x, z, "particle minecraft:campfire_signal_smoke ~ ~1 ~ 2 1 2 0.02 20 force"));
				}
				default -> {
					p.at(tl, surf(x, z, "particle minecraft:explosion_emitter ~ ~2 ~ 3 2 3 0 4 force"));
					p.at(tl, surf(x, z, "particle minecraft:lava ~ ~1 ~ 3 1 3 0 60 force"));
					p.at(tl, surf(x, z, "particle minecraft:campfire_signal_smoke ~ ~1 ~ 4 1 4 0.03 50 force"));
				}
			}
			p.at(tl + 0.05f, surf(x, z, "kill @e[type=!minecraft:player,distance=.." + KILL[cls] + "]"));
			if (terrain) {
				p.later(tl - 0.4f, q -> crater(q, x, z, cls, tl));
			}
		}

		// the big one hits
		p.at(tb, "particle minecraft:explosion_emitter " + tx + " " + num(tyd + 4.0) + " " + tz + " 14 6 14 0 10 force");
		p.at(tb + 0.05f, "particle minecraft:flash " + tx + " " + num(tyd + 20.0) + " " + tz + " 0 0 0 0 1 force");
		p.at(tb + 0.1f, "particle minecraft:block{block_state:\"minecraft:blackstone\"} " + tx + " " + num(tyd + 2.0) + " " + tz + " 20 4 20 3 400 force");
		String lava = "particle minecraft:lava " + tx + " " + num(tyd + 4.0) + " " + tz + " 30 6 30 0 40 force";
		String smoke = "particle minecraft:campfire_signal_smoke " + tx + " " + num(tyd + 2.0) + " " + tz + " 30 4 30 0.05 40 force";
		for (int i = 0; i < 10; i++) {
			p.at(tb + 0.5f + i * 0.6f, lava);
			p.at(tb + 0.7f + i * 0.6f, smoke);
		}
		String up = num(tyd + 25.0);
		String ash = "particle minecraft:ash " + tx + " " + up + " " + tz + " 70 20 70 0 300 force";
		String whiteAsh = "particle minecraft:white_ash " + tx + " " + up + " " + tz + " 70 20 70 0 150 force";
		for (int i = 0; i < 26; i++) {
			// ash coming down over everything
			float tk = tb + 2.0f + i * 0.6f;
			p.at(tk, ash);
			p.at(tk, whiteAsh);
		}
		String kill = "execute positioned " + tx + " " + ty + " " + tz + " run kill @e[type=!minecraft:player,distance=..130]";
		for (float tk : new float[] {0.1f, 0.8f, 2.0f, 4.0f, 7.0f}) {
			p.at(tb + tk, kill);
		}
		if (terrain) {
			int floorY = dev.orbital.world.Heights.floor(dimension);
			int sky = dev.orbital.world.Heights.sky(dimension);
			p.later(tb - 0.3f, q -> extinction(q, tb, floorY, sky, px, pz, seed));
		}
		p.ev.sort(Plan.BY_TIME);
		return p.ev;
	}

	/** A disc of rows at depth `yLo`..`yHi` (from the ground at the crater's column) of radius `rr`, a fill a row. */
	private static void rows(Plan p, float t, int x, int z, int rr, int yLo, int yHi, String what) {
		for (int dz = -rr; dz <= rr; dz++) {
			int hw = (int) (Math.sqrt(Math.max(rr * rr - dz * dz, 0)) + 0.35);
			p.at(t, surf(x, z, "fill ~-" + hw + " ~" + yLo + " ~" + dz + " ~" + hw + " ~" + yHi + " ~" + dz + " " + what));
		}
	}

	private static final int[][] SIZE = {{3, 2}, {6, 4}, {11, 7}};
	private static final String[] CORE = {"minecraft:magma_block", "minecraft:raw_iron_block", "minecraft:ancient_debris"};
	private static final String[] LIP = {"minecraft:cobblestone", "minecraft:blackstone", "minecraft:coarse_dirt", "minecraft:gravel", "minecraft:tuff"};
	private static final String[] SCORCH = {"minecraft:coarse_dirt", "minecraft:blackstone", "minecraft:coarse_dirt"};
	private static final String[] ROCKS = {"minecraft:cobblestone", "minecraft:blackstone", "minecraft:dirt", "minecraft:magma_block"};
	private static final int[] LIPS = {8, 18, 36}, MARKS = {3, 6, 10}, THROWN = {1, 4, 10};

	/**
	 * One meteor's crater (cls: 0 tiny, 1 medium, 2 big) at column (x, z), dug at `tl`: a round bowl, its walls fused, a meteorite
	 * at the bottom, a lip of thrown-up rubble, scorch marks and fires round it. Every command measures from the ground at (x, z),
	 * so the order matters: trees first (a tick earlier), then what is above the ground, the lining, the layers from the deepest
	 * up, the meteorite, and the top layer last (which moves the ground).
	 */
	private static void crater(Plan p, int x, int z, int cls, float tl) {
		int r = SIZE[cls][0], d = SIZE[cls][1];
		int a = r + 2;
		for (String tag : new String[] {"#minecraft:logs", "#minecraft:leaves"}) {
			p.at(tl - 0.05f, surf(x, z, "fill ~-" + a + " ~-14 ~-" + a + " ~" + a + " ~14 ~" + a + " minecraft:air replace " + tag));
		}
		rows(p, tl, x, z, r + 1, 0, 6, "minecraft:air");
		for (String tag : new String[] {"#minecraft:base_stone_overworld", "#minecraft:dirt", "#minecraft:sand"}) {
			rows(p, tl, x, z, r + 1, -(d + 2), -1, "minecraft:blackstone replace " + tag);
		}
		for (int k = 0; k < 1 + 3 * cls; k++) {
			int dx = p.rng.integer(-r, r), dz = p.rng.integer(-r, r);
			p.at(tl, surf(x, z, "fill ~" + (dx - 1) + " ~-" + (d + 2) + " ~" + (dz - 1) + " ~" + (dx + 1) + " ~-1 ~" + (dz + 1)
					+ " minecraft:magma_block replace minecraft:blackstone"));
		}
		for (int k = d - 1; k >= 1; k--) {
			int rk = Math.max((int) Plan.round(r * Math.sqrt(1.0 - k / (d + 0.5))), 1);
			rows(p, tl, x, z, rk, -(k + 1), -(k + 1), "minecraft:air");
		}
		p.at(tl, surf(x, z, "setblock ~ ~-" + (d + 1) + " ~ " + CORE[cls]));
		if (cls == 2) {
			p.at(tl, surf(x, z, "fill ~-1 ~-" + (d + 1) + " ~-1 ~1 ~-" + (d + 1) + " ~1 minecraft:magma_block replace minecraft:blackstone"));
		}
		rows(p, tl, x, z, r, -1, -1, "minecraft:air");
		// the lip: rubble thrown up round the edge, and scorch marks splashed out past it
		for (int k = 0; k < LIPS[cls]; k++) {
			double ang = p.rng.uniform(0.0, 2.0 * Math.PI);
			double rr = r + p.rng.uniform(0.6, 2.2);
			int lx = x + (int) Plan.round(Math.cos(ang) * rr), lz = z + (int) Plan.round(Math.sin(ang) * rr);
			String blk = p.rng.pick(LIP);
			p.at(tl + 0.1f, surf(lx, lz, "setblock ~ ~ ~ " + blk + " keep"));
		}
		for (int k = 0; k < MARKS[cls]; k++) {
			double ang = p.rng.uniform(0.0, 2.0 * Math.PI);
			double rr = r + p.rng.uniform(1.0, r * 1.4 + 2.0);
			int sx = x + (int) Plan.round(Math.cos(ang) * rr), sz = z + (int) Plan.round(Math.sin(ang) * rr);
			int s = p.rng.integer(1, 1 + cls);
			String blk = p.rng.pick(SCORCH);
			p.at(tl + 0.1f, surf(sx, sz, "fill ~-" + s + " ~-1 ~-" + s + " ~" + s + " ~-1 ~" + s + " " + blk + " replace #minecraft:dirt"));
		}
		// fires round it, and rocks thrown out
		for (int k = 0; k < 3 + 4 * cls; k++) {
			double ang = p.rng.uniform(0.0, 2.0 * Math.PI);
			double rr = r + p.rng.uniform(1.0, 5.0);
			int fx = x + (int) Plan.round(Math.cos(ang) * rr), fz = z + (int) Plan.round(Math.sin(ang) * rr);
			float dt = (float) p.rng.uniform(0.1, 0.6);
			p.at(tl + dt, surf(fx, fz, "setblock ~ ~ ~ minecraft:fire keep"));
		}
		for (int k = 0; k < THROWN[cls]; k++) {
			double ang = p.rng.uniform(0.0, 2.0 * Math.PI);
			double sp = p.rng.uniform(0.3, 0.9);
			double vx = Math.cos(ang) * sp, vy = p.rng.uniform(0.4, 1.0), vz = Math.sin(ang) * sp;
			String blk = p.rng.pick(ROCKS);
			p.at(tl + 0.05f, surf(x, z, Plan.summonFalling("~ ~1 ~", blk, vx, vy, vz)));
		}
	}

	private static final String[] NATURAL = {"#minecraft:base_stone_overworld", "#minecraft:dirt", "#minecraft:sand", "minecraft:gravel",
			"minecraft:coarse_dirt"};
	private static final String[] RIM = {"minecraft:cobblestone", "minecraft:blackstone", "minecraft:tuff", "minecraft:cobbled_deepslate",
			"minecraft:basalt", "minecraft:magma_block"};
	private static final String[] EJECTA = {"minecraft:cobblestone", "minecraft:blackstone", "minecraft:magma_block", "minecraft:cobbled_deepslate",
			"minecraft:basalt", "minecraft:obsidian", "minecraft:tuff", "minecraft:dirt"};

	/**
	 * The extinction impact at the target: everything above the ground flattened out to 100 blocks, the land charred out to 135, a
	 * crater 125 blocks across with a raised rim, a shaft to bedrock with lava at the bottom, a melt sheet on its floor, and ejecta
	 * thrown far across the land. Each stage is worked out just before it starts.
	 */
	private static void extinction(Plan p, float tb, int floorY, int sky, double px, double pz, float seed) {
		// 1. the blast (in bands of height: a fill is capped at 32768 blocks)
		p.later(tb + 0.0f - 0.15f, q -> {
			int by = q.by;
			for (int band = 0; band < 4; band++) {
				int y0 = by + 1 + band * 20;
				if (y0 > sky) {
					break;
				}
				for (String c : q.disc(100, y0, Math.min(y0 + 19, sky), "minecraft:air", 0.1, null)) {
					q.at(tb + 0.1f + band * 0.1f, c);
				}
			}
			q.clearAbove(tb + 0.5f, 100, by + 81, sky, 0.1);
		});
		// 2. charred land
		p.later(tb + 0.5f - 0.15f, q -> {
			int by = q.by;
			for (Laser.Scorch s : q.laser.scorch()) {
				for (String c : q.disc(s.radius(), by - 4, by + 1, s.block(), s.rough(), s.replace())) {
					float dt = (float) q.rng.next() * 1.5f;
					q.at(tb + 0.6f + dt, c);
				}
			}
		});
		// 3. the crater, blown out in under two seconds, its walls fused as it goes
		p.later(tb + 0.2f - 0.15f, q -> {
			Laser l = q.laser;
			int bx = q.bx, by = q.by, bz = q.bz;
			String prim = l.lining()[0].block();
			int bowlR = l.bowlR(), bowlD = l.bowlD();
			for (int d = 0; d < bowlD; d += 3) {
				int r = Math.max((int) (bowlR * Math.sqrt(1.0 - d / (bowlD + 0.5))), 4);
				float tl = tb + 0.3f + d * 0.045f;
				int yLo = by - d - 2, yHi = by - d;
				List<int[]> rs = q.rects(r, l.bowlRough());
				for (String tag : NATURAL) {
					for (String c : Plan.edgeFills(rs, yLo - 1, yHi, prim, tag, 2)) {
						q.at(tl - 0.05f, c);
					}
				}
				for (String c : Plan.fills(rs, yLo, yHi, "minecraft:air", null, 0)) {
					q.at(tl, c);
				}
				q.mottle(r, yLo, yHi, tl, 24);
			}
			Laser.Floor f = l.bowlFloor();
			for (String c : q.disc(bowlR - 6, by - bowlD - 1, by - bowlD + 2, f.block(), f.rough(), f.replace())) {
				q.at(tb + 2.2f, c);
			}
			for (int k = 0; k < 14; k++) {
				// pools of melt on the floor, still molten
				double a = q.rng.uniform(0.0, 2.0 * Math.PI);
				double rr = q.rng.uniform(16.0, bowlR * 0.6);
				int x = bx + (int) Plan.round(Math.cos(a) * rr), z = bz + (int) Plan.round(Math.sin(a) * rr);
				int s = q.rng.integer(1, 3);
				q.at(tb + 2.6f, surf(x, z, "fill ~-" + s + " ~-1 ~-" + s + " ~" + s + " ~-1 ~" + s + " minecraft:lava"));
			}
		});
		// 4. the shaft to bedrock, and a lava lake at the bottom
		p.later(tb + 0.9f - 0.15f, q -> {
			Laser l = q.laser;
			int i = 0;
			for (int yHi = q.by - l.bowlD(); yHi >= floorY; yHi -= 4, i++) {
				int r = Math.max((int) Plan.round(l.shaftR() - i * 0.3), l.shaftMin());
				float ts = tb + 1.0f + i * 0.12f;
				int yLo = Math.max(yHi - 3, floorY);
				q.dig(r, yLo, yHi, ts, l.shaftRough(), 1);
				q.mottle(r, yLo, yHi, ts, 4);
			}
			Laser.Bottom[] bottom = l.bottom();
			for (int k = 0; k < bottom.length; k++) {
				Laser.Bottom b = bottom[k];
				for (String c : q.disc(b.radius(), floorY + b.from(), floorY + b.to(), b.block(), 0.0, null)) {
					q.at(tb + 4.0f + 0.1f * k, c);
				}
			}
		});
		// 5. the rim: rock thrown up round the edge, piled highest nearest the crater
		p.later(tb + 0.7f - 0.15f, q -> {
			int bx = q.bx, by = q.by, bz = q.bz;
			int bowlR = q.laser.bowlR();
			for (int k = 0; k < 280; k++) {
				double a = q.rng.uniform(0.0, 2.0 * Math.PI);
				double rr = bowlR + 1.0 + 14.0 * Math.pow(q.rng.next(), 1.5);
				int x = bx + (int) Plan.round(Math.cos(a) * rr), z = bz + (int) Plan.round(Math.sin(a) * rr);
				int h = (int) Math.max(Plan.round(6.0 * (1.0 - (rr - bowlR) / 16.0)), 1.0) + q.rng.integer(-1, 1);
				String blk = q.rng.pick(RIM);
				float tl = tb + 0.8f + (float) q.rng.uniform(0.0, 1.6);
				q.at(tl, "fill " + (x - 1) + " " + (by + 1) + " " + (z - 1) + " " + (x + 1) + " " + (by + Math.max(h, 1)) + " " + (z + 1) + " " + blk + " keep");
			}
		});
		// 6. ejecta: real blocks thrown out over the land, landing as far as 250 blocks away, and rubble raining down
		p.later(tb + 0.0f - 0.15f, q -> {
			int bx = q.bx, by = q.by, bz = q.bz;
			// thrown every way at once: most along seven rays (the ones strike.wgsl's glowing ejecta follow) and downrange of where
			// it came in, some skimming low and far, some lobbed high, a few big chunks
			double from = from(seed);
			double dx0 = -Math.cos(from), dz0 = -Math.sin(from);
			double ray0 = seed * 0.3;
			String y = Integer.toString(by + 3);
			for (int k = 0; k < 260; k++) {
				double a = q.rng.next() < 0.6 ? ray0 + q.rng.integer(0, 6) * 2.0 * Math.PI / 7.0 + q.rng.uniform(-0.09, 0.09)
						: q.rng.uniform(0.0, 2.0 * Math.PI);
				double bias = 0.35 * q.rng.next();
				double hx = Math.cos(a) * (1.0 - bias) + dx0 * bias, hz = Math.sin(a) * (1.0 - bias) + dz0 * bias;
				double hl = Math.max(Math.sqrt(hx * hx + hz * hz), 1e-6);
				hx /= hl;
				hz /= hl;
				double rr = q.rng.uniform(16.0, 40.0);
				double x = px + hx * rr, z = pz + hz * rr;
				double elev = 0.15 + 1.2 * Math.pow(q.rng.next(), 0.7);
				double n = q.rng.next();
				double speed = (1.6 + 2.8 * (n * n)) * q.rng.uniform(0.7, 1.3);
				double vx = hx * Math.cos(elev) * speed, vy = Math.sin(elev) * speed, vz = hz * Math.cos(elev) * speed;
				String blk = q.rng.pick(EJECTA);
				double m = q.rng.next();
				float tl = tb + (float) (0.1 + 1.4 * (m * m));
				q.at(tl, Plan.summonFalling(f1(x) + " " + y + " " + f1(z), blk, vx, vy, vz));
			}
			for (int k = 0; k < 320; k++) {
				// rubble coming down across the land, in rays reaching out furthest
				boolean onRay = q.rng.next() < 0.5;
				double a = onRay ? ray0 + q.rng.integer(0, 6) * 2.0 * Math.PI / 7.0 + q.rng.uniform(-0.06, 0.06) : q.rng.uniform(0.0, 2.0 * Math.PI);
				double rr = 80.0 + (onRay ? 170.0 : 110.0) * Math.pow(q.rng.next(), 1.4);
				int x = bx + (int) Plan.round(Math.cos(a) * rr), z = bz + (int) Plan.round(Math.sin(a) * rr);
				float tl = tb + 1.5f + (float) (rr / 210.0 * 6.0) + (float) q.rng.uniform(0.0, 1.5);
				String blk = q.rng.pick(EJECTA);
				q.at(tl, surf(x, z, "setblock ~ ~ ~ " + blk + " keep"));
				if (k % 4 == 0) {
					q.at(tl, surf(x, z, "particle minecraft:block{block_state:\"" + blk + "\"} ~ ~0.5 ~ 0.6 0.4 0.6 0.2 16 force"));
				}
			}
		});
		// 7. the charred land burning
		p.later(tb + 0.9f - 0.15f, q -> {
			int bowlR = q.laser.bowlR();
			for (int k = 0; k < 170; k++) {
				double a = q.rng.uniform(0.0, 2.0 * Math.PI);
				double rr = q.rng.uniform(bowlR + 4.0, 130.0);
				float dt = (float) q.rng.uniform(1.0, 5.0);
				q.at(tb + dt, surf(q.bx + (int) Plan.round(Math.cos(a) * rr), q.bz + (int) Plan.round(Math.sin(a) * rr), "setblock ~ ~ ~ minecraft:fire keep"));
			}
		});
	}
}
