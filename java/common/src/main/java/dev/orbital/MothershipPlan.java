package dev.orbital;

import static dev.orbital.Plan.f1;
import static dev.orbital.Plan.f2;
import static dev.orbital.Plan.num;
import static dev.orbital.Plan.surf;

import java.util.List;

/**
 * The Mothership: strike.rs's `mothership_plan`, `mothership_crater` and `trench`, event for event. It drops in out of hyperspace
 * (from the approach the pass is given), charges, drills a shaft at the target, sweeps its beam away from the player cutting a
 * trench, and leaves. Where the beam is on the ground comes from `sweep`, the same as strike.wgsl's (MS_*, ms_sweep, ms_axis).
 */
public final class MothershipPlan {
	private MothershipPlan() {}

	/** How high its belly hangs over the target. */
	private static final double MS_H = 420.0;
	/** When it drops out of hyperspace, its beam lands, sweeps, cuts off, it leaves and the strike ends (strike clock). */
	private static final float MS_ARRIVE = 3.0f, MS_HIT = 8.2f, MS_SWEEP0 = 10.0f, MS_SWEEP1 = 19.0f, MS_CUT = 20.0f, MS_LEAVE = 23.0f,
			MS_END = 32.0f;
	/** How long a trench the beam cuts. */
	static final double TRENCH_L = 100.0;
	private static final int KILL_RADIUS = StandardPlan.KILL_RADIUS;
	private static final float FIRE = StandardPlan.FIRE;

	/** How far along the trench the beam is at `t`, 0 to 1: it eases away from the crater and eases to a stop. */
	static double sweep(float t) {
		double s = Math.max(0.0f, Math.min(1.0f, (t - MS_SWEEP0) / (MS_SWEEP1 - MS_SWEEP0)));
		return s * s * (3.0 - 2.0 * s);
	}

	/** When the beam is `u` of the way along (`sweep` turned round). */
	static float when(double u) {
		double s = 0.5 - Math.sin(Math.asin(1.0 - 2.0 * Math.max(0.0, Math.min(1.0, u))) / 3.0);
		return MS_SWEEP0 + (MS_SWEEP1 - MS_SWEEP0) * (float) s;
	}

	/**
	 * A Mothership strike at block (bx, by, bz) (its point px, py, pz), the player at `me`. The beam sweeps from the target away
	 * from the player (the wings' angle turned round), whichever way the ship came in (`approach`, the pass's alone), so the
	 * player is never in its path.
	 */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, double px, double py, double pz, boolean terrain, String dimension,
			double[] me, int approach) {
		Plan p = new Plan(laser, new Rng(Plan.seedAt(bx, by, bz)), bx, by, bz);
		double txd = Plan.r2(px), tyd = Plan.r2(py), tzd = Plan.r2(pz);
		String tx = num(txd), ty = num(tyd), tz = num(tzd);
		// (the Rust's wing is an f32, and the axis from its f32 cos and sin: the trench's cells depend on it)
		float wing = (float) Math.atan2(me[2] - pz, me[0] - px);
		double[] axis = {-(double) (float) Math.cos(wing), -(double) (float) Math.sin(wing)};
		float ship = Plan.late(txd, tyd + MS_H, tzd, me);

		// it drops in: a deep shove of displaced air the instant it stops; its boom comes down after the light
		p.csound(MS_ARRIVE - 0.02f, "arrival", 10.0f, 1.0f);
		p.csound(MS_ARRIVE + ship, "boom", 10.0f, 1.0f);
		// the camera: the shove of air as it stops, then its boom coming down from overhead
		p.shake(MS_ARRIVE + 0.2f, 0.35f, 1.0f);
		p.shake(MS_ARRIVE + ship, 0.85f, 3.5f);
		p.csound(MS_ARRIVE + ship + 0.3f, "hum", 8.0f, 1.0f);
		// it charges, and fires: the blast reaches the player after the flash
		p.csound(FIRE, "charge", 10.0f, 1.0f);
		float heard = MS_HIT + Plan.late(txd, tyd, tzd, me);
		p.csound(heard, "fire", 10.0f, 1.0f);
		// the camera: the charge building, the beam landing (the hardest jolt of the strike), the ground shaking while it burns
		float fo = Math.max(Plan.falloff(Plan.dist(px, py, pz, me)), 0.5f);
		p.shake(FIRE + 2.0f, 0.15f, 1.5f);
		p.shake(FIRE + 3.0f, 0.22f, 1.5f);
		p.shake(heard, fo, 4.0f);
		for (float tk = MS_HIT + 1.0f; tk < MS_CUT; tk += 1.0f) {
			p.shake(tk + (heard - MS_HIT), 0.22f * Math.max(fo, 0.6f), 1.3f);
		}
		// the beam's roar, two takes end to end (6.2 s each, crossfading)
		p.csound(MS_HIT + 0.15f, "beam1", 10.0f, 1.0f);
		p.csound(MS_HIT + 5.9f, "beam2", 10.0f, 1.0f);
		p.csound(heard + 1.2f, "rumble", 9.0f, 1.0f);
		p.csound(heard + 7.4f, "rumble", 8.0f, 1.0f);
		for (int k = 0; k < 7; k++) {
			// the beam searing across the land, heard from where it is: in full within 96 blocks, and from further off (out to the
			// 1000 the mothership reaches) still clearly, at the volume floor, quieter the further
			float tk = MS_SWEEP0 - 0.6f + k * 1.35f;
			double u = sweep(tk) * TRENCH_L;
			double gx = px + axis[0] * u, gz = pz + axis[1] * u;
			double dist = Math.sqrt(Math.pow(gx - me[0], 2) + Math.pow(gz - me[2], 2));
			double min = Math.max(0.5, Math.min(0.95, 1.2 - dist / 350.0));
			int take = 1 + k % 2;
			p.at(tk + Plan.late(gx, tyd, gz, me), surf((int) Math.floor(gx), (int) Math.floor(gz),
					"playsound orbitallaser:mothership.sweep" + take + " block @a ~ ~ ~ 6 1 " + f2(min)));
		}
		double ue = sweep(MS_CUT) * TRENCH_L;
		float cut = MS_CUT + Plan.late(px + axis[0] * ue, tyd, pz + axis[1] * ue, me);
		p.csound(cut, "cutoff", 9.0f, 1.0f);
		p.shake(cut, 0.45f, 2.0f);
		// a still moment, then it is gone the way it points, and its boom follows it out (all of it quieter than the beam landing)
		p.csound(MS_LEAVE - 0.8f, "depart", 10.0f, 1.0f);
		p.csound(MS_LEAVE + ship, "boom", 8.0f, 1.0f);
		p.shake(MS_LEAVE, 0.55f, 2.0f);
		p.shake(MS_LEAVE + ship, 0.6f, 3.0f);

		// ---- particles in the world ----
		String up1 = num(tyd + 1.0), up05 = num(tyd + 0.5);
		for (int i = 0; i < 8; i++) {
			// the ground under it stirring while it charges: dust lifting, a shimmer of energy coming up off it
			float tk = FIRE + 0.3f + i * 0.45f;
			String s = f1(10.0 - i);
			p.at(tk, "particle minecraft:white_ash " + tx + " " + up1 + " " + tz + " " + s + " 1 " + s + " 0 90 force");
			p.at(tk, "particle minecraft:poof " + tx + " " + up05 + " " + tz + " " + s + " 0.3 " + s + " 0.04 30 force");
			p.at(tk, "particle minecraft:end_rod " + tx + " " + up1 + " " + tz + " 2 0.5 2 0.08 " + (6 + i * 3) + " force");
		}
		p.at(MS_HIT, "particle minecraft:explosion_emitter " + tx + " " + up1 + " " + tz + " 2 1 2 0 4 force");
		p.at(MS_HIT + 0.05f, "particle minecraft:block{block_state:\"minecraft:obsidian\"} " + tx + " " + up1 + " " + tz + " 3 1 3 2.0 500 force");
		p.at(MS_HIT + 0.1f, "particle minecraft:block{block_state:\"minecraft:stone\"} " + tx + " " + up1 + " " + tz + " 5 1 5 1.6 400 force");
		int k = 0;
		for (float tk = MS_HIT + 0.2f; tk < MS_CUT; tk += 0.25f, k++) {
			// where the beam is cutting: molten rock thrown up, fire, smoke boiling off; anything there dies
			double u = sweep(tk) * TRENCH_L;
			double gx = px + axis[0] * u, gz = pz + axis[1] * u;
			int x = (int) Math.floor(gx), z = (int) Math.floor(gz);
			p.at(tk, surf(x, z, "particle minecraft:lava ~ ~1 ~ 2 1 2 0 14 force"));
			p.at(tk, surf(x, z, "particle minecraft:flame ~ ~0.5 ~ 2.5 0.6 2.5 0.12 30 force"));
			if (k % 2 == 0) {
				p.at(tk, surf(x, z, "particle minecraft:explosion ~ ~1 ~ 2 1 2 0 3 force"));
				p.at(tk, surf(x, z, "particle minecraft:large_smoke ~ ~2 ~ 2.5 2 2.5 0.06 24 force"));
				p.at(tk, "execute positioned " + f1(gx) + " " + ty + " " + f1(gz) + " run kill @e[type=!minecraft:player,distance=..16]");
			}
		}
		for (float tk = MS_SWEEP0 + 1.0f; tk < MS_END;) {
			// steam and smoke off the trench as it cools
			tk += 0.7f;
			double u = p.rng.next() * sweep(tk - 0.8f) * TRENCH_L;
			int x = (int) Math.floor(px + axis[0] * u), z = (int) Math.floor(pz + axis[1] * u);
			p.at(tk, surf(x, z, "particle minecraft:campfire_cosy_smoke ~ ~0.5 ~ 3 0.5 3 0.03 14 force"));
			p.at(tk, surf(x, z, "particle minecraft:cloud ~ ~1 ~ 3 1 3 0.04 18 force"));
		}
		String kill = "execute positioned " + tx + " " + ty + " " + tz + " run kill @e[type=!minecraft:player,distance=.." + KILL_RADIUS + "]";
		for (float kt : new float[] {0.1f, 0.8f, 1.6f, 3.0f}) {
			p.at(MS_HIT + kt, kill);
		}

		if (terrain) {
			// a far target's trench runs out past what the game keeps loaded round the player: keep it loaded until the trench has
			// been cut (a forceload takes 256 chunks at most; this is 200 at most)
			double ex = px + axis[0] * TRENCH_L, ez = pz + axis[1] * TRENCH_L;
			int x0 = (int) Math.floor(Math.min(px, ex) - 48.0), x1 = (int) Math.floor(Math.max(px, ex) + 48.0);
			int z0 = (int) Math.floor(Math.min(pz, ez) - 48.0), z1 = (int) Math.floor(Math.max(pz, ez) + 48.0);
			String area = x0 + " " + z0 + " " + x1 + " " + z1;
			p.at(0.0f, "forceload add " + area);
			p.at(MS_END + 1.0f, "forceload remove " + area);
			int floorY = dev.orbital.world.Heights.floor(dimension);
			int sky = dev.orbital.world.Heights.sky(dimension);
			crater(p, floorY, sky);
			// the trench, a stretch at a time, each worked out just before the beam gets there
			for (double d0 = 0.0; d0 < TRENCH_L;) {
				double from = d0, to = Math.min(d0 + 8.0, TRENCH_L);
				p.later(when(from / TRENCH_L) - 0.3f, q -> trench(q, px, pz, axis, from, to, sky));
				d0 = to;
			}
		}
		p.ev.sort(Plan.BY_TIME);
		return p.ev;
	}

	/**
	 * The crater where the beam first comes down: the land above it vaporised, the ground round it charred, a bowl, and a shaft
	 * drilled to bedrock in the two seconds before it starts to sweep.
	 */
	private static void crater(Plan p, int floorY, int sky) {
		float t = MS_HIT;
		// 1. the blast, in two bands of height (a fill is capped at 32768 blocks), then the scorched ring
		p.later(t - 0.1f, q -> {
			int by = q.by;
			for (int band = 0; band < 2; band++) {
				int y0 = by + 1 + band * 20;
				if (y0 > sky) {
					break;
				}
				for (String c : q.disc(34, y0, Math.min(y0 + 19, sky), "minecraft:air", 0.12, null)) {
					q.at(t + 0.1f + band * 0.1f, c);
				}
			}
			q.clearAbove(t + 0.3f, 34, by + 41, sky, 0.12);
			for (Laser.Scorch s : q.laser.scorch()) {
				for (String c : q.disc(s.radius(), by - 3, by + 1, s.block(), s.rough(), s.replace())) {
					float dt = (float) q.rng.next() * 1.6f;
					q.at(t + 0.4f + dt, c);
				}
			}
		});
		// 2. the bowl, its walls fused as it goes
		p.later(t + 0.1f, q -> {
			Laser l = q.laser;
			int by = q.by;
			int bowlR = l.bowlR(), bowlD = l.bowlD();
			for (int d = 0; d < bowlD; d += 2) {
				int r = Math.max((int) (bowlR * Math.sqrt(1.0 - d / (bowlD + 0.5))), 3);
				float tl = t + 0.3f + d * 0.09f;
				q.dig(r, by - d - 1, by - d, tl, l.bowlRough(), 2);
				q.mottle(r, by - d - 1, by - d, tl, 12);
				q.groundSound(tl, "block.stone.break", 8.0f, q.rng.uniform(0.55, 0.85));
			}
			Laser.Floor f = l.bowlFloor();
			for (String c : q.disc(bowlR - 4, by - bowlD, by - bowlD + 1, f.block(), f.rough(), f.replace())) {
				q.at(t + 1.8f, c);
			}
		});
		// 3. the shaft, drilled to bedrock, and lava at the bottom
		p.later(t + 0.4f, q -> {
			Laser l = q.laser;
			String x = num(q.bx + 0.5), z = num(q.bz + 0.5);
			int i = 0;
			for (int yHi = q.by - l.bowlD(); yHi >= floorY; yHi -= 4, i++) {
				int r = Math.max((int) Plan.round(l.shaftR() - i * 0.25), l.shaftMin());
				float ts = t + 0.5f + i * 0.05f;
				int yLo = Math.max(yHi - 3, floorY);
				q.dig(r, yLo, yHi, ts, l.shaftRough(), 1);
				q.mottle(r, yLo, yHi, ts, 3);
				if (i % 3 == 0) {
					q.groundSound(ts, yHi < 0 ? "block.deepslate.break" : "block.stone.break", 7.0f, q.rng.uniform(0.5, 0.8));
					q.at(ts, "particle minecraft:lava " + x + " " + yHi + " " + z + " 2 1 2 0 12 force");
				}
			}
			Laser.Bottom[] bottom = l.bottom();
			for (int k = 0; k < bottom.length; k++) {
				Laser.Bottom b = bottom[k];
				for (String c : q.disc(b.radius(), floorY + b.from(), floorY + b.to(), b.block(), 0.0, null)) {
					q.at(t + 0.6f + i * 0.05f + 0.1f * k, c);
				}
			}
		});
	}

	private static final String[] NATURAL = {"#minecraft:base_stone_overworld", "#minecraft:dirt", "#minecraft:sand", "minecraft:gravel",
			"#minecraft:terracotta"};
	/** (half-width, top, bottom) of each step of the cut, from the target's block down; the end shallows out. */
	private static final double[] STEP_HW = {7.0, 5.0, 3.0};
	private static final int[] STEP_TOP = {0, -6, -12}, STEP_BOTTOM = {-5, -11, -16};

	/**
	 * The stretch `d0..d1` blocks along the trench (from the target, along `axis`): each column of it cut the moment the beam reaches
	 * it (`when`). The land over it vaporised, a stepped cut 14 blocks wide and 17 deep fused into the laser's lining, lava running
	 * along its floor, scorched ground and fires along its lips. Laid out in columns across whichever of x and z it runs along most,
	 * each column one fill per step of its cut.
	 */
	private static void trench(Plan p, double px, double pz, double[] axis, double d0, double d1, int sky) {
		Laser laser = p.laser;
		int by = p.by;
		String prim = laser.lining()[0].block();
		boolean alongX = Math.abs(axis[0]) >= Math.abs(axis[1]);
		// m: along the major axis, n: along the minor one
		double m = alongX ? axis[0] : axis[1], n = alongX ? axis[1] : axis[0];
		double pm = alongX ? px : pz, pn = alongX ? pz : px;
		double ma = pm + m * d0, mb = pm + m * d1;
		// the columns whose middles are in [d0, d1)
		int cLo = (int) Math.floor(Math.min(ma, mb) - 0.5) - 1, cHi = (int) Math.ceil(Math.max(ma, mb) - 0.5) + 1;
		Cut f = new Cut(alongX);
		for (int c = cLo; c <= cHi; c++) {
			double d = (c + 0.5 - pm) / m;
			if (d < d0 || d >= d1) {
				continue;
			}
			float t = when(d / TRENCH_L);
			double nc = pn + n * d;
			double am = Math.abs(m);
			int steps = d > 95.0 ? 1 : d > 89.0 ? 2 : 3;
			int deepest = by;
			for (int s = 0; s < steps; s++) {
				int n0 = spanLo(nc, STEP_HW[s], am), n1 = spanHi(nc, STEP_HW[s], am);
				int y0 = by + STEP_BOTTOM[s], y1 = by + STEP_TOP[s];
				for (String tag : NATURAL) {
					String what = prim + " replace " + tag;
					p.at(t - 0.05f, f.fill(c, n0 - 2, n0 - 1, y0 - 1, y1, what));
					p.at(t - 0.05f, f.fill(c, n1 + 1, n1 + 2, y0 - 1, y1, what));
					p.at(t - 0.05f, f.fill(c, n0 - 1, n1 + 1, y0 - 1, y0 - 1, what));
				}
				p.at(t, f.fill(c, n0, n1, y0, y1, "minecraft:air"));
				deepest = y0;
			}
			// everything standing over it up to the sky, trees, hills and all: the beam comes down through a mountain in its way,
			// so it cuts a slot through it, not a tunnel under it
			p.at(t, f.fill(c, spanLo(nc, 9.0, am), spanHi(nc, 9.0, am), by + 1, sky, "minecraft:air"));
			for (int j = 0; j < 2; j++) {
				// patches of the other linings over the fused walls
				int s = Math.min((int) (p.rng.next() * steps), steps - 1);
				int w0 = spanLo(nc, STEP_HW[s], am), w1 = spanHi(nc, STEP_HW[s], am);
				int side = p.rng.next() < 0.5 ? w0 - 1 : w1 + 1;
				int y = p.rng.integer(by + STEP_BOTTOM[s] - 1, by + STEP_TOP[s]);
				String blk = p.rng.weighted(laser.lining(), 1);
				p.at(t + 0.05f, f.fill(c, side, side, y - 1, y + 1, blk + " replace " + prim));
			}
			int s0 = spanLo(nc, 7.0, am), s1 = spanHi(nc, 7.0, am);
			for (Laser.Scorch sc : laser.scorch()) {
				// the ground along its lips charred
				String what = sc.block() + " replace " + sc.replace();
				p.at(t + 0.3f, f.fill(c, s0 - 12, s0 - 3, by - 3, by + 1, what));
				p.at(t + 0.3f, f.fill(c, s1 + 3, s1 + 12, by - 3, by + 1, what));
			}
			if (Math.floorMod(c, 5) == 0) {
				// molten rock pooling along the floor
				int mid = (int) Math.floor(nc);
				p.at(t + 0.6f, f.fill(c, mid, mid, deepest, deepest, "minecraft:lava"));
			}
			if (Math.floorMod(c, 3) == 0) {
				// fires catching along the lips
				int lip = p.rng.next() < 0.5 ? s0 - p.rng.integer(2, 6) : s1 + p.rng.integer(2, 6);
				float dt = (float) p.rng.uniform(0.2, 1.6);
				p.at(t + dt, alongX ? surf(c, lip, "setblock ~ ~ ~ minecraft:fire keep") : surf(lip, c, "setblock ~ ~ ~ minecraft:fire keep"));
			}
			if (Math.floorMod(c, 4) == 0) {
				int mid = (int) Math.floor(nc);
				int x = alongX ? c : mid, z = alongX ? mid : c;
				p.at(t, "playsound minecraft:block.stone.break block @a " + x + " " + by + " " + z + " 3 " + f2(p.rng.uniform(0.5, 0.8)));
			}
		}
	}

	/** The first and last cells across a column within `hw` of the trench's middle line at `nc` (`am`: the axis's major part). */
	private static int spanLo(double nc, double hw, double am) {
		return (int) Math.ceil(nc - hw / am - 0.5);
	}

	private static int spanHi(double nc, double hw, double am) {
		return (int) Math.floor(nc + hw / am - 0.5);
	}

	/** A fill of column `c` from cell n0 to n1 across it, y0 to y1, along x or z. */
	private record Cut(boolean alongX) {
		String fill(int c, int n0, int n1, int y0, int y1, String what) {
			return alongX ? "fill " + c + " " + y0 + " " + n0 + " " + c + " " + y1 + " " + n1 + " " + what
					: "fill " + n0 + " " + y0 + " " + c + " " + n1 + " " + y1 + " " + c + " " + what;
		}
	}
}
