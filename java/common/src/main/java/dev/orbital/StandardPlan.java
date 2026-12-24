package dev.orbital;

import static dev.orbital.Plan.f1;
import static dev.orbital.Plan.num;
import static dev.orbital.Plan.surf;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The first three lasers, the Plasma, the Godly and the Black Hole: strike.rs's `plan` for the lasers without a plan of their
 * own (a beam from orbit, a crater with fused walls, a shaft to bedrock) and its `plasma_aftermath`, `godly_aftermath` and
 * `blackhole_aftermath`, event for event. What sets the three apart is in `Kind`; the rest is shared.
 */
public final class StandardPlan {
	private StandardPlan() {}

	/** Strike clock of the impact (the shader's T_FIRE). */
	public static final float FIRE = 4.0f;
	/** Mobs and dropped items this close to the impact die (players are spared). */
	static final int KILL_RADIUS = 40;
	/** The Godly's six quartz pillars stand on this circle, the first at this angle (strike.wgsl's pillars of light). */
	private static final double PILLAR_R = 40.0, PILLAR_A0 = Math.PI / 6.0;
	/** The Black Hole's singularity hangs this high over the impact and evaporates this long after it (strike.wgsl's). */
	private static final double HOLE_H = 28.0;
	private static final float BH_END = 10.0f;
	/** The Black Hole's blocks torn out of the ground, which its pass flies round the hole (strike.wgsl's debris_*). */
	private static final int DEBRIS = 160;

	/** What sets the three apart: the impact's jolt, the accents' times, the shard thrown up, how far the blast clears. */
	private enum Kind {
		PLASMA(Laser.PLASMA_LEGACY, 0.95f, new float[] {1.1f, 2.4f, 3.9f, 5.3f, 6.8f}, "minecraft:blackstone", 44),
		GODLY(Laser.GODLY, 0.8f, new float[] {1.4f, 3.9f, 6.6f}, "minecraft:calcite", 44),
		BLACK_HOLE(Laser.BLACK_HOLE, 0.9f, new float[] {1.4f, 3.9f, 6.6f}, "minecraft:crying_obsidian", 52);

		final Laser laser;
		final float jolt;
		final float[] accents;
		final String shard;
		final int blastR;

		Kind(Laser laser, float jolt, float[] accents, String shard, int blastR) {
			this.laser = laser;
			this.jolt = jolt;
			this.accents = accents;
			this.shard = shard;
			this.blastR = blastR;
		}

		/** The kind of `laser`: one of the three, or an error (LaserSpec calls StandardPlan for these three only). */
		static Kind of(Laser laser) {
			for (Kind k : values()) {
				if (k.laser == laser) {
					return k;
				}
			}
			throw new IllegalArgumentException("StandardPlan plans the Plasma, the Godly and the Black Hole, not " + laser.key());
		}
	}

	/**
	 * Everything a strike of the Plasma, the Godly or the Black Hole does at block (bx, by, bz) (its point px, py, pz). `dim`
	 * picks the bedrock floor and the sky; `seed` is the shader's (the Black Hole's debris, which the two must agree on); `me`
	 * is where the player stands (the jolts reach them late).
	 */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, double px, double py, double pz, boolean terrain, String dim,
			float seed, double[] me) {
		Kind kind = Kind.of(laser);
		Plan p = new Plan(laser, new Rng(Plan.seedAt(bx, by, bz)), bx, by, bz);
		double txd = Plan.r2(px), tyd = Plan.r2(py), tzd = Plan.r2(pz);
		String tx = num(txd), ty = num(tyd), tz = num(tzd);
		float t = FIRE;

		// charge, lock-on, impact
		p.csound(0.0f, "charge", 10.0f, 1.0f);
		p.csound(3.4f, "lockon", 8.0f, 1.0f);
		p.csound(t, "fire", 10.0f, 1.0f);
		// the camera: a hard jolt when the blast reaches the player, then the beam (or the jet) shaking the ground while it burns
		double dist = Plan.dist(px, py, pz, me);
		float lt = (float) (dist / 343.0);
		float fo = Plan.falloff(dist);
		p.shake(t + lt, kind.jolt * fo, 3.0f);
		if (kind == Kind.PLASMA) {
			for (int i = 0; i < 9; i++) {
				p.shake(t + lt + 0.6f + i, 0.22f * fo, 1.3f);
			}
		}
		if (kind == Kind.GODLY) {
			for (int i = 0; i < 6; i++) {
				p.shake(t + lt + 0.8f + i * 1.4f, 0.12f * fo, 1.6f);
			}
		}
		// the impact: stacked explosions and thunder under the laser's own blast
		p.sound(t, "entity.generic.explode", 10.0f, 0.42);
		p.sound(t + 0.06f, "entity.generic.explode", 10.0f, 0.55);
		p.sound(t + 0.2f, "entity.generic.explode", 10.0f, 0.7);
		p.sound(t + 0.5f, "entity.generic.explode", 10.0f, 0.5);
		p.sound(t + 0.05f, "entity.lightning_bolt.thunder", 9.0f, 0.55);
		p.sound(t + 0.9f, "entity.lightning_bolt.thunder", 6.0f, 0.75);
		p.at(t, "particle minecraft:explosion_emitter " + tx + " " + num(tyd + 1.0) + " " + tz + " 0 0 0 0 1 force");
		// while it burns
		for (int i = 0; i < 3; i++) {
			p.csound(t + 0.2f + i * 3.4f, "beam", 9.0f, 1.0f);
		}
		p.csound(t + 0.6f, "rumble", 9.0f, 0.95f);
		p.csound(t + 4.2f, "rumble", 8.0f, 0.85f);
		float[] accents = kind.accents;
		for (int i = 0; i < accents.length; i++) {
			p.csound(t + accents[i], "accent", 7.0f + (i % 2), 0.85f + 0.12f * ((i * 3) % 4));
		}
		if (terrain) {
			for (int i = 0; i < 3; i++) {
				p.csound(t + 1.2f + i * 2.6f, "collapse", 8.0f, 0.92f + 0.08f * i);
			}
		}
		p.csound(t + 9.2f, "shutdown", 9.0f, 1.0f);

		if (terrain) {
			// everything round the impact shattering at once, then debris raining back down
			for (int k = 0; k < 14; k++) {
				String name = p.rng.pick("block.stone.break", "block.gravel.break", "block.grass.break", "block.wood.break");
				double pitch = p.rng.uniform(0.5, 0.9);
				p.groundSound(t + 0.05f + k * 0.07f, name, 10.0f, pitch);
			}
			for (int k = 0; k < 10; k++) {
				float dt = (float) p.rng.uniform(0.0, 2.5);
				String name = p.rng.pick("block.stone.break", "block.gravel.break");
				double pitch = p.rng.uniform(0.6, 1.1);
				p.groundSound(t + 1.0f + dt, name, 6.0f, pitch);
			}
		}

		// ---- particles in the world ----
		String up1 = num(tyd + 1.0);
		p.at(t + 0.05f, "particle minecraft:block{block_state:\"" + kind.shard + "\"} " + tx + " " + up1 + " " + tz + " 3 1 3 2.2 700 force");
		p.at(t + 0.1f, "particle minecraft:block{block_state:\"minecraft:stone\"} " + tx + " " + up1 + " " + tz + " 5 1 5 1.6 500 force");
		if (kind == Kind.PLASMA) {
			String spark = "particle minecraft:electric_spark " + tx + " " + num(tyd + 3.0) + " " + tz + " 5 6 5 0.8 70 force";
			for (int i = 0; i < 18; i++) {
				p.at(t + 0.3f + i * 0.5f, spark);
			}
		}
		if (kind == Kind.GODLY) {
			for (int i = 0; i < 8; i++) {
				String s = f1(6.0 - i * 0.6);
				p.at(0.3f + i * 0.45f, "particle minecraft:end_rod " + tx + " " + num(tyd + 0.5) + " " + tz + " " + s + " 0.1 " + s + " 0.01 14 force");
			}
			String rod = "particle minecraft:end_rod " + tx + " " + num(tyd + 2.0) + " " + tz + " 9 2 9 0.06 45 force";
			String ash = "particle minecraft:white_ash " + tx + " " + num(tyd + 30.0) + " " + tz + " 24 18 24 0 260 force";
			for (int i = 0; i < 22; i++) {
				p.at(t + 0.4f + i * 0.6f, rod);
				if (i % 2 == 0) {
					p.at(t + 0.6f + i * 0.6f, ash);
				}
			}
		}
		if (kind == Kind.BLACK_HOLE) {
			blackHole(p, tx, tyd, tz, txd, tzd, me, fo, lt);
		}

		if (terrain) {
			// (worked out over the first ticks, a part a tick, not as it fires: their thousands of commands are too much for one tick)
			terrain(p, kind, dim, px, pz, seed);
		}
		if (kind == Kind.GODLY) {
			String at = "execute positioned " + tx + " " + ty + " " + tz + " run effect give @a[distance=..60] ";
			p.at(t + 1.0f, at + "minecraft:regeneration 15 1 true");
			p.at(t + 1.0f, at + "minecraft:absorption 30 1 true");
		}
		// wipe out every living thing near the impact (players are spared); a few passes catch anything wandering in
		String kill = "execute positioned " + tx + " " + ty + " " + tz + " run kill @e[type=!minecraft:player,distance=.." + KILL_RADIUS + "]";
		for (float tk : new float[] {0.15f, 0.9f, 2.5f, 5.0f, 8.0f}) {
			p.at(t + tk, kill);
		}
		p.ev.sort(Plan.BY_TIME);
		return p.ev;
	}

	/** The Black Hole's own: matter spiralling in as it forms, its jet, the crack it opens with, its evaporation. */
	private static void blackHole(Plan p, String tx, double tyd, String tz, double txd, double tzd, double[] me, float fo, float lt) {
		float t = FIRE;
		double hyd = tyd + HOLE_H;
		String hy = num(hyd);
		p.sound(0.2f, "block.portal.trigger", 8.0f, 0.5);
		for (int i = 0; i < 12; i++) {
			p.at(0.4f + i * 0.3f, "particle minecraft:portal " + tx + " " + hy + " " + tz + " 0 0 0 " + f1(2.0 + i * 0.9) + " " + (40 + i * 12) + " force");
		}
		// the air pulled in towards it as it forms, the jet shaking the ground, and its evaporation's blast
		p.shake(t - 1.0f, 0.3f * fo, 1.2f);
		for (int i = 0; i < 9; i++) {
			p.shake(t + lt + 0.5f + i, 0.18f * fo, 1.2f);
		}
		double dh = Math.sqrt(Math.pow(txd - me[0], 2) + Math.pow(tyd + HOLE_H - me[1], 2) + Math.pow(tzd - me[2], 2));
		p.shake(t + BH_END + (float) (dh / 343.0), 0.95f * Plan.falloff(dh), 3.0f);
		// it opens with a crack of the air, and the end portal's toll
		p.sound(t, "entity.warden.sonic_boom", 10.0f, 0.5);
		p.sound(t + 0.1f, "block.end_portal.spawn", 10.0f, 0.6);
		p.at(t, "particle minecraft:sonic_boom " + tx + " " + hy + " " + tz + " 0 0 0 0 1 force");
		p.at(t + 0.05f, "particle minecraft:sonic_boom " + tx + " " + num(tyd + 2.0) + " " + tz + " 0 0 0 0 1 force");
		String in = "particle minecraft:portal " + tx + " " + hy + " " + tz + " 0 0 0 16 260 force";
		String under = "particle minecraft:portal " + tx + " " + num(hyd - 6.0) + " " + tz + " 0 0 0 7 120 force";
		String jet = "particle minecraft:reverse_portal " + tx + " " + num((tyd + hyd) / 2.0) + " " + tz + " 0.6 12 0.6 0.04 140 force";
		String ink = "particle minecraft:squid_ink " + tx + " " + num(tyd + 1.5) + " " + tz + " 14 1 14 0.05 60 force";
		for (int i = 0; i < 24; i++) {
			// the land streams up into it while the jet pours out underneath
			float tk = t + 0.3f + i * 0.4f;
			p.at(tk, in);
			p.at(tk, under);
			if (i % 2 == 0) {
				p.at(tk, jet);
				p.at(tk, ink);
			}
		}
		// it evaporates: a burst of light from where it was, and a ring of sound running out
		float te = t + BH_END;
		String here = " " + tx + " " + hy + " " + tz + " ";
		p.at(te, "particle minecraft:flash" + here + "0 0 0 0 1 force");
		p.at(te, "particle minecraft:explosion_emitter" + here + "2 2 2 0 3 force");
		p.at(te, "particle minecraft:end_rod" + here + "0 0 0 1.4 500 force");
		p.at(te + 0.05f, "particle minecraft:reverse_portal" + here + "1 1 1 2.5 700 force");
		p.sound(te, "entity.generic.explode", 10.0f, 0.45);
		p.sound(te + 0.02f, "entity.lightning_bolt.thunder", 10.0f, 0.5);
		p.sound(te + 0.1f, "block.beacon.deactivate", 10.0f, 0.5);
	}

	/** The land: the blast, the scorched ring, the bowl, the shaft and its bottom, and the laser's own aftermath, a stage each. */
	private static void terrain(Plan p, Kind kind, String dim, double px, double pz, float seed) {
		float t = FIRE;
		int by = p.by;
		int floorY = dev.orbital.world.Heights.floor(dim);
		int sky = dev.orbital.world.Heights.sky(dim);
		int blastR = kind.blastR;
		// 1. the blast: everything standing above the ground in a wide disc is vaporised (the black hole clears further, so the
		//    ground it tears its debris from is level with the target)
		p.later(0.1f, q -> {
			for (String c : q.disc(blastR, by + 1, Math.min(by + 60, sky), "minecraft:air", 0.12, null)) {
				q.at(t + 0.15f, c);
			}
			q.clearAbove(t + 0.15f, blastR, by + 61, sky, 0.12);
		});
		// 2. scorched earth: what the ground round the crater turns into (the black hole drains it once it has torn its debris up)
		p.later(0.15f, q -> {
			float tScorch = kind == Kind.BLACK_HOLE ? t + 7.6f : t + 0.4f;
			for (Laser.Scorch s : q.laser.scorch()) {
				for (String c : q.disc(s.radius(), by - 3, by + 1, s.block(), s.rough(), s.replace())) {
					float dt = (float) q.rng.next() * 2.2f;
					q.at(tScorch + dt, c);
				}
			}
		});
		// 3. the bowl: a rough paraboloid crater, outer layers first, its walls fused as it goes
		p.later(0.2f, q -> {
			Laser l = q.laser;
			int bowlR = l.bowlR(), bowlD = l.bowlD();
			for (int d = 0; d < bowlD; d += 2) {
				int r = Math.max((int) (bowlR * Math.sqrt(1.0 - d / (bowlD + 0.5))), 3);
				float tl = t + 0.5f + d * 0.28f;
				q.dig(r, by - d - 1, by - d, tl, l.bowlRough(), 2);
				q.mottle(r, by - d - 1, by - d, tl, 16);
				for (int k = 0; k < 3; k++) {
					float dt = (float) q.rng.uniform(0.0, 0.25);
					String name = q.rng.pick("block.stone.break", "block.gravel.break", "block.grass.break");
					double pitch = q.rng.uniform(0.55, 0.9);
					q.groundSound(tl + dt, name, 9.0f, pitch);
				}
			}
			Laser.Floor f = l.bowlFloor();
			for (String c : q.disc(bowlR - 4, by - bowlD, by - bowlD + 1, f.block(), f.rough(), f.replace())) {
				q.at(t + 4.2f, c);
			}
		});
		// 4. the shaft: drills on down through the bowl, funnelling in and then running straight to bedrock
		p.later(0.25f, q -> {
			Laser l = q.laser;
			int bowlD = l.bowlD(), mouth = l.shaftR();
			int steps = Math.max((by - bowlD - floorY) / 4 + 1, 1);
			String x = num(q.bx + 0.5), z = num(q.bz + 0.5);
			for (int i = 0; i < steps; i++) {
				int yHi = by - bowlD - 4 * i;
				if (yHi < floorY) {
					break;
				}
				int r = Math.max((int) Plan.round(mouth - i * (double) (mouth - l.shaftMin()) / 14.0), l.shaftMin());
				float ts = t + 1.2f + i * (8.2f / steps);
				int yLo = Math.max(yHi - 3, floorY);
				q.dig(r, yLo, yHi, ts, l.shaftRough(), 1);
				q.mottle(r, yLo, yHi, ts, 3);
				double pitch = q.rng.uniform(0.5, 0.8);
				q.groundSound(ts, yHi < 0 ? "block.deepslate.break" : "block.stone.break", 8.0f, pitch);
				if (i % 2 == 0) {
					q.groundSound(ts + 0.1f, "block.gravel.break", 6.0f, q.rng.uniform(0.6, 0.9));
				}
				q.at(ts, particle(l.particleA(), x, by + 1, z, r * 0.6));
				q.at(ts, particle(l.particleB(), x, yHi, z, r * 0.4));
			}
			// 5. the bottom of the shaft
			float tb = t + 9.6f;
			Laser.Bottom[] bottom = l.bottom();
			for (int k = 0; k < bottom.length; k++) {
				Laser.Bottom b = bottom[k];
				for (String c : q.disc(b.radius(), floorY + b.from(), floorY + b.to(), b.block(), 0.0, null)) {
					q.at(tb + 0.1f * k, c);
				}
			}
		});
		p.later(0.3f, q -> {
			switch (kind) {
				case PLASMA -> plasmaAftermath(q);
				case GODLY -> godlyAftermath(q);
				case BLACK_HOLE -> blackholeAftermath(q, px, pz, seed);
			}
		});
	}

	/** A laser's particle line with its {x} {y} {z} {r} filled in ({r} to one place). */
	private static String particle(String s, String x, int y, String z, double r) {
		return s.replace("{x}", x).replace("{y}", Integer.toString(y)).replace("{z}", z).replace("{r}", f1(r));
	}

	private static final String[] RUBBLE = {"minecraft:cobblestone", "minecraft:cobbled_deepslate", "minecraft:blackstone", "minecraft:gravel",
			"minecraft:magma_block", "minecraft:obsidian", "minecraft:basalt", "minecraft:cobblestone"};
	private static final Integer[] STEP = {-1, 0, 1};

	/** Molten pools on the crater floor that crust over to obsidian, fires round the rim, and rubble landing far and wide. */
	private static void plasmaAftermath(Plan p) {
		float t = FIRE;
		int bx = p.bx, by = p.by, bz = p.bz;
		int bowlR = p.laser.bowlR(), bowlD = p.laser.bowlD(), mouth = p.laser.shaftR();
		for (int k = 0; k < 8; k++) {
			double a = p.rng.uniform(0.0, 2.0 * Math.PI);
			double rr = p.rng.uniform(mouth + 3, bowlR - 6);
			int x = bx + (int) Plan.round(Math.cos(a) * rr), z = bz + (int) Plan.round(Math.sin(a) * rr);
			for (String blk : new String[] {"minecraft:obsidian", "minecraft:magma_block", "minecraft:black_stained_glass"}) {
				p.at(t + 4.6f + k * 0.2f, surf(x, z, "fill ~-1 ~-1 ~-1 ~1 ~-1 ~1 minecraft:lava replace " + blk));
			}
		}
		p.at(t + 5.0f, surf(bx, bz, "playsound minecraft:block.lava.ambient block @a ~ ~ ~ 3 0.6"));
		int span = bowlR + 3;
		for (int y0 = by - bowlD - 2; y0 < by + 2; y0 += 5) {
			// the pools crust over (a fill is capped at 32768 blocks)
			p.at(t + 19.0f, "fill " + (bx - span) + " " + y0 + " " + (bz - span) + " " + (bx + span) + " " + Math.min(y0 + 4, by + 1) + " "
					+ (bz + span) + " minecraft:obsidian replace minecraft:lava");
		}
		p.at(t + 19.0f, surf(bx, bz, "playsound minecraft:block.fire.extinguish block @a ~ ~ ~ 3 0.7"));
		for (int k = 0; k < 36; k++) {
			// fires catch on the scorched rim, well clear of anything that burns
			double a = p.rng.uniform(0.0, 2.0 * Math.PI);
			double rr = p.rng.uniform(bowlR + 1, 39.0);
			float dt = (float) p.rng.uniform(0.0, 3.0);
			p.at(t + 2.0f + dt, surf(bx + (int) Plan.round(Math.cos(a) * rr), bz + (int) Plan.round(Math.sin(a) * rr), "setblock ~ ~ ~ minecraft:fire keep"));
		}
		for (int k = 0; k < 80; k++) {
			// rock thrown out by the blast comes down across the land around
			double a = p.rng.uniform(0.0, 2.0 * Math.PI);
			double rr = 38.0 + 60.0 * Math.pow(p.rng.next(), 1.6);
			int x = bx + (int) Plan.round(Math.cos(a) * rr), z = bz + (int) Plan.round(Math.sin(a) * rr);
			float tl = t + 1.0f + (float) (rr / 95.0 * 4.5) + (float) p.rng.uniform(0.0, 1.0);
			String blk = p.rng.pick(RUBBLE);
			p.at(tl, surf(x, z, "setblock ~ ~ ~ " + blk + " keep"));
			if (p.rng.next() < 0.45) {
				int dx = p.rng.pick(STEP), dz = p.rng.pick(STEP);
				String blk2 = p.rng.pick(RUBBLE);
				p.at(tl + 0.05f, surf(x + dx, z + dz, "setblock ~ ~ ~ " + blk2 + " keep"));
			}
			p.at(tl, surf(x, z, "particle minecraft:block{block_state:\"" + blk + "\"} ~ ~0.5 ~ 0.5 0.4 0.5 0.2 18 force"));
			if (k % 3 == 0) {
				double pitch = p.rng.uniform(0.5, 0.8);
				p.at(tl, surf(x, z, "playsound minecraft:block.basalt.break block @a ~ ~ ~ 2.5 " + Plan.f2(pitch)));
			}
		}
	}

	private static final String[] FLOWERS = {"minecraft:oxeye_daisy", "minecraft:lily_of_the_valley", "minecraft:azure_bluet", "minecraft:white_tulip",
			"minecraft:dandelion", "minecraft:oxeye_daisy", "minecraft:short_grass"};
	private static final Integer[] SIDE = {-1, 1};
	private static final Integer[] SLAB = {2, 2, 3};

	/**
	 * A golden sigil etched into the ground, six quartz pillars where the light came down, a wave of flowers blooming outwards, and
	 * chunks of the ground left hanging in the air above the crater.
	 */
	private static void godlyAftermath(Plan p) {
		float t = FIRE;
		int bx = p.bx, by = p.by, bz = p.bz;
		int bowlR = p.laser.bowlR();
		double r1 = bowlR + 3, r2 = PILLAR_R;
		String gold = "setblock ~ ~-1 ~ minecraft:gold_block";
		double[][] verts = new double[6][];
		for (int k = 0; k < 6; k++) {
			double a = PILLAR_A0 + k * Math.PI / 3.0;
			verts[k] = new double[] {bx + 0.5 + Math.cos(a) * r2, bz + 0.5 + Math.sin(a) * r2};
		}
		// the pillars' own columns are left alone, and each column is etched once
		Set<Long> done = new HashSet<>();
		for (double[] v : verts) {
			done.add(col((int) Math.floor(v[0]), (int) Math.floor(v[1])));
		}
		for (double[] ring : new double[][] {{r1, 1.6}, {r2, 2.4}}) {
			// two rings, burned in as a sweep round the crater
			double rad = ring[0];
			float t0 = (float) ring[1];
			int n = (int) (2.0 * Math.PI * rad * 1.3);
			for (int i = 0; i < n; i++) {
				double a = (double) i / n * 2.0 * Math.PI;
				int x = bx + (int) Plan.round(Math.cos(a) * rad), z = bz + (int) Plan.round(Math.sin(a) * rad);
				if (done.add(col(x, z))) {
					p.at(t + t0 + 2.4f * i / n, surf(x, z, gold));
				}
			}
		}
		for (int k = 0; k < 6; k++) {
			// a hexagram: two triangles joining alternate pillars
			double x0 = verts[k][0], z0 = verts[k][1], x1 = verts[(k + 2) % 6][0], z1 = verts[(k + 2) % 6][1];
			int n = (int) (Math.sqrt(Math.pow(x1 - x0, 2) + Math.pow(z1 - z0, 2)) * 1.2);
			for (int i = 0; i <= n; i++) {
				double u = (double) i / n;
				int x = (int) Math.floor(x0 + (x1 - x0) * u), z = (int) Math.floor(z0 + (z1 - z0) * u);
				if (done.add(col(x, z))) {
					p.at(t + 4.6f + 2.6f * (float) u, surf(x, z, gold));
				}
			}
		}
		for (int k = 0; k < 6; k++) {
			// the pillars stand where the shader's pillars of light come down
			int x = (int) Math.floor(verts[k][0]), z = (int) Math.floor(verts[k][1]);
			float tl = t + 0.45f + 0.25f * k;
			p.at(tl, surf(x, z, "fill ~ ~ ~ ~ ~9 ~ minecraft:quartz_pillar"));
			p.at(tl + 0.1f, surf(x, z, "setblock ~ ~ ~ minecraft:sea_lantern"));
			p.at(tl + 0.15f, surf(x, z, "setblock ~ ~ ~ minecraft:end_rod"));
			p.at(tl, surf(x, z, "playsound minecraft:block.amethyst_block.resonate block @a ~ ~ ~ 3 0.6"));
		}
		for (int k = 0; k < 320; k++) {
			// a wave of flowers running out across the grass
			double a = p.rng.uniform(0.0, 2.0 * Math.PI);
			double rr = 45.0 + 55.0 * Math.sqrt(p.rng.next());
			int x = bx + (int) Plan.round(Math.cos(a) * rr), z = bz + (int) Plan.round(Math.sin(a) * rr);
			float tl = t + 2.5f + (float) ((rr - 45.0) / 55.0 * 8.0) + (float) p.rng.uniform(0.0, 0.4);
			String flower = p.rng.pick(FLOWERS);
			p.at(tl, surf(x, z, "execute if block ~ ~-1 ~ minecraft:grass_block run setblock ~ ~ ~ " + flower + " keep"));
			if (k % 5 == 0) {
				p.at(tl, surf(x, z, "particle minecraft:wax_on ~ ~0.6 ~ 0.4 0.3 0.4 0 4 force"));
			}
		}
		for (int k = 0; k < 6; k++) {
			// rock torn up by the light, left hanging above the crater
			double a = k * 2.0 * Math.PI / 6.0 + p.rng.uniform(-0.4, 0.4);
			double rr = p.rng.uniform(11.0, bowlR - 2);
			int x = bx + (int) Plan.round(Math.cos(a) * rr), z = bz + (int) Plan.round(Math.sin(a) * rr);
			int y = by + p.rng.integer(15, 30);
			int s = p.rng.pick(SLAB);
			float tl = t + 5.5f + k * 0.45f;
			p.at(tl, "fill " + (x - s) + " " + y + " " + (z - s) + " " + (x + s) + " " + y + " " + (z + s) + " minecraft:grass_block");
			for (int[] c : new int[][] {{x - s, z - s}, {x - s, z + s}, {x + s, z - s}, {x + s, z + s}}) {
				p.at(tl, "setblock " + c[0] + " " + y + " " + c[1] + " minecraft:air");
			}
			p.at(tl, "fill " + (x - s + 1) + " " + (y - 1) + " " + (z - s + 1) + " " + (x + s - 1) + " " + (y - 1) + " " + (z + s - 1) + " minecraft:dirt");
			int s2 = Math.max(s - 2, 0);
			p.at(tl, "fill " + (x - s2) + " " + (y - 2) + " " + (z - s2) + " " + (x + s2) + " " + (y - 2) + " " + (z + s2) + " minecraft:calcite");
			p.at(tl, "setblock " + x + " " + (y - 3) + " " + z + " minecraft:gold_block");
			int fx = x + p.rng.pick(SIDE);
			String flower = p.rng.pick(FLOWERS);
			p.at(tl, "setblock " + fx + " " + (y + 1) + " " + z + " " + flower);
			p.at(tl, "particle minecraft:end_rod " + x + " " + y + " " + z + " " + s + " 1 " + s + " 0.08 40 force");
			p.at(tl, "playsound minecraft:block.amethyst_block.chime block @a " + x + " " + y + " " + z + " 3 0.7");
		}
	}

	private static long col(int x, int z) {
		return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
	}

	private static final String[] FLUNG = {"minecraft:dirt", "minecraft:cobblestone", "minecraft:stone", "minecraft:grass_block",
			"minecraft:cobbled_deepslate", "minecraft:oak_log", "minecraft:gravel"};
	private static final String[] ARMS = {"minecraft:sculk", "minecraft:black_concrete", "minecraft:sculk", "minecraft:crying_obsidian"};
	private static final String[] TORN = {"minecraft:obsidian", "minecraft:crying_obsidian", "minecraft:cobbled_deepslate", "minecraft:blackstone",
			"minecraft:obsidian", "minecraft:amethyst_block"};

	/**
	 * The blocks torn out of the ground for the shader's debris, real ones spat out of the disk to land far away, the land dragged
	 * into spiral arms round the crater, streams of rock pulled up towards the singularity, and what it had not yet swallowed when
	 * it evaporated left hanging in a ring where the disk was.
	 */
	private static void blackholeAftermath(Plan p, double px, double pz, float seed) {
		float t = FIRE;
		int by = p.by;
		for (int i = 0; i < DEBRIS; i++) {
			// the blocks the shader tears up and flies round the hole leave the ground at the moment it does (the blast has levelled
			// the ground there to the target's block, which is where the shader starts them)
			double a = debrisAngle(i, seed), r0 = debrisR0(i, seed);
			int x = (int) Math.floor(px + Math.cos(a) * r0), z = (int) Math.floor(pz + Math.sin(a) * r0);
			float tl = t + debrisT(i);
			if (debrisBig(i, seed)) {
				p.at(tl, "fill " + (x - 1) + " " + (by - 1) + " " + (z - 1) + " " + x + " " + by + " " + z + " minecraft:air");
			} else {
				p.at(tl, "setblock " + x + " " + by + " " + z + " minecraft:air");
			}
			p.at(tl, "particle minecraft:block{block_state:\"minecraft:dirt\"} " + x + " " + (by + 1) + " " + z + " 0.8 0.3 0.8 0.3 24 force");
			if (i % 5 == 0) {
				double pitch = p.rng.uniform(0.5, 0.8);
				p.at(tl, "playsound minecraft:block.rooted_dirt.break block @a " + x + " " + by + " " + z + " 3 " + Plan.f2(pitch));
			}
		}
		for (int k = 0; k < 70; k++) {
			// real blocks spat out of the disk, thrown far across the land where they come down as rubble
			double a = p.rng.uniform(0.0, 2.0 * Math.PI);
			double rr = p.rng.uniform(10.0, 22.0);
			double x = px + Math.cos(a) * rr, z = pz + Math.sin(a) * rr;
			double y = by + HOLE_H + p.rng.uniform(-2.0, 2.0);
			// along the disk's turn (clockwise seen from above, as the shader spins it), a little outwards and up
			double sp = p.rng.uniform(1.0, 1.9);
			double vx = (Math.sin(a) * 0.9 + Math.cos(a) * 0.45) * sp, vz = (-Math.cos(a) * 0.9 + Math.sin(a) * 0.45) * sp;
			double vy = p.rng.uniform(0.1, 0.7);
			String blk = p.rng.pick(FLUNG);
			float tl = t + (float) p.rng.uniform(1.5, 9.8);
			p.at(tl, Plan.summonFalling(Plan.f2(x) + " " + Plan.f2(y) + " " + Plan.f2(z), blk, vx, vy, vz));
		}
		int bx = p.bx, bz = p.bz;
		double bowlR = p.laser.bowlR();
		double hy = by + HOLE_H;
		double a0 = p.rng.uniform(0.0, 2.0 * Math.PI);
		for (int arm = 0; arm < 4; arm++) {
			// logarithmic spiral arms out across the land, drawn in from the outside as the ground is dragged towards the hole
			int lastX = Integer.MIN_VALUE, lastZ = Integer.MIN_VALUE;
			for (int i = 0; i < 150; i++) {
				double u = i / 149.0;
				double rr = 44.0 + 56.0 * u;
				double a = a0 + arm * Math.PI / 2.0 + Math.log(rr / 44.0) * 2.6 + p.rng.uniform(-0.03, 0.03);
				int x = bx + (int) Plan.round(Math.cos(a) * rr), z = bz + (int) Plan.round(Math.sin(a) * rr);
				if (x == lastX && z == lastZ) {
					continue;
				}
				lastX = x;
				lastZ = z;
				int w = u < 0.5 ? 1 : 0;
				String blk = p.rng.pick(ARMS);
				float tl = t + 0.6f + (float) (1.0 - u) * 5.0f;
				for (String tag : new String[] {"#minecraft:dirt", "#minecraft:sand", "#minecraft:base_stone_overworld"}) {
					p.at(tl, surf(x, z, "fill ~-" + w + " ~-1 ~-" + w + " ~" + w + " ~-1 ~" + w + " " + blk + " replace " + tag));
				}
				if (i % 6 == 0) {
					p.at(tl, surf(x, z, "particle minecraft:portal ~ ~0.5 ~ 0 0 0 1.5 12 force"));
				}
			}
		}
		for (int k = 0; k < 8; k++) {
			// streams of rock torn up off the rim, reaching up and curving round towards the hole, left standing
			double a = k * Math.PI / 4.0 + p.rng.uniform(-0.25, 0.25);
			double r0 = bowlR + p.rng.uniform(2.0, 6.0);
			double x0 = bx + 0.5 + Math.cos(a) * r0, z0 = bz + 0.5 + Math.sin(a) * r0;
			double reach = p.rng.uniform(0.55, 0.8);
			float tk = t + 1.5f + k * 0.7f;
			for (int i = 0; i < 44; i++) {
				double u = i / 43.0 * reach;
				double rr = r0 + (7.0 - r0) * u;
				double aa = a + 0.9 * u * u;
				double x = bx + 0.5 + Math.cos(aa) * rr, z = bz + 0.5 + Math.sin(aa) * rr;
				double y = by + (hy - 4.0 - by) * Math.pow(u, 1.4);
				String blk = u > reach * 0.85 ? "minecraft:crying_obsidian" : p.rng.pick(TORN);
				float tl = tk + (float) (u / reach) * 1.6f;
				p.at(tl, "setblock " + (int) Math.floor(x) + " " + (int) Math.floor(y) + " " + (int) Math.floor(z) + " " + blk);
				if (i == 0) {
					p.at(tl, surf((int) Math.floor(x0), (int) Math.floor(z0), "fill ~ ~-1 ~ ~ ~ ~ " + blk));
					p.at(tl, "playsound minecraft:block.sculk_shrieker.shriek block @a " + f1(x) + " " + f1(y) + " " + f1(z) + " 2 0.5");
				}
				if (i % 8 == 0) {
					p.at(tl, "particle minecraft:block{block_state:\"" + blk + "\"} " + f1(x) + " " + f1(y) + " " + f1(z) + " 0.4 0.4 0.4 0.1 10 force");
				}
			}
		}
		// the moment it evaporates, the matter still circling it is left hanging where the disk was
		float te = t + BH_END;
		for (int k = 0; k < 120; k++) {
			double a = p.rng.uniform(0.0, 2.0 * Math.PI);
			double rr = 9.0 + 16.0 * Math.sqrt(p.rng.next());
			int x = bx + (int) Plan.round(Math.cos(a) * rr), z = bz + (int) Plan.round(Math.sin(a) * rr);
			int y = (int) Plan.round(hy + p.rng.uniform(-1.5, 1.5) + Math.sin(a * 2.0) * 2.0);
			String blk = p.rng.pick(TORN);
			float tl = te + (float) p.rng.uniform(0.0, 0.15);
			p.at(tl, "setblock " + x + " " + y + " " + z + " " + blk);
		}
		p.at(te + 0.2f, "playsound minecraft:block.amethyst_block.resonate block @a " + bx + " " + (int) hy + " " + bz + " 4 0.5");
	}

	// ---- the Black Hole's debris: where and when each piece leaves the ground (strike.wgsl's debris_*, BhDebris's) ----

	/** The Rust's `fract`: what is left past the whole part (towards zero). */
	private static double fract(double v) {
		return v - (v < 0 ? Math.ceil(v) : Math.floor(v));
	}

	static double debrisAngle(int i, float seed) {
		return fract(i * 0.381966 + seed * 0.1137) * 2.0 * Math.PI;
	}

	static double debrisR0(int i, float seed) {
		return 35.0 + 15.0 * fract(i * 0.618034 + seed * 0.1234);
	}

	static float debrisT(int i) {
		float v = i * 0.7548777f;
		return 0.4f + 6.0f * i / DEBRIS + 0.3f * (v - (float) Math.floor(v));
	}

	static boolean debrisBig(int i, float seed) {
		return fract(i * 0.2763932 + seed * 0.0517) > 0.78;
	}
}
