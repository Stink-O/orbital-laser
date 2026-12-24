package dev.orbital.plasma;

import static dev.orbital.plasma.PsGeo.*;

import dev.orbital.Blocks;
import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.payload.PlLand;
import dev.orbital.world.Columns;
import dev.orbital.world.Heights;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * The Plasma's strike. A thin red line marks the target; the beam lands (HIT), and from STEER goes after what the firer looks at (PsPath;
 * a way of its own until they move their crosshair), cutting its trench each tick (PsLand). It stops at LOCK, carves its crater out
 * from the middle and bores to bedrock while the crown builds in it, and at
 * UP the molten land comes up out of the hole and freezes: the crown (PsCrown), drawn rising by the pass, then laid for real under it.
 */
public final class PsPlan implements Plan.HandTick {
	private static final int SURVEY_AT = GROUND;
	private final int bx, by, bz;
	private final float seed;
	private final boolean terrain;
	private final String dim;
	/** In the plan's option, over the version: the beam stays where it was fired (FOLLOW CURSOR off). */
	public static final int STAYS = 4;
	/** The firer's choice of start: 0 the default, 1 the alternate (everyone sees and hears the firer's). */
	private final int version;
	private final boolean stays;
	private final PsPath path;
	private final double[] me;
	private final double[][] samples = new double[SAMPLES][];
	private int count, burnt;
	private float[] ground;
	private double yaw0 = Double.NaN, pitch0;
	private boolean steered, markSent;
	/** The strike time the red line has been stepped to. */
	private float marked;
	private final PsLand land;
	/** The crater's middle, offsets from the target block, its ground's height; set as the beam stops. */
	private int cx, cz, gc;
	private boolean locked;
	private CompletableFuture<PsCrown> crown;

	private PsPlan(int bx, int by, int bz, boolean terrain, String dim, float seed, double[] me, int option) {
		version = option & 3;
		stays = (option & STAYS) != 0;
		this.bx = bx;
		this.by = by;
		this.bz = bz;
		this.terrain = terrain;
		this.dim = dim;
		this.seed = seed;
		this.me = new double[] {me[0] - bx - .5, me[1] - by - 1, me[2] - bz - .5};
		path = new PsPath(this.me[0], this.me[2], seed);
		land = new PsLand(bx, bz, (int) seed);
	}

	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, boolean terrain, String dim, float seed, double[] me, int option) {
		Plan p = new Plan(laser, new Rng(Plan.seedAt(bx, by, bz)), bx, by, bz);
		new PsPlan(bx, by, bz, terrain, dim, seed, me, option).fill(p);
		p.ev.sort(Plan.BY_TIME);
		return p.ev;
	}

	private static int f(double v) {
		return Float.floatToRawIntBits((float) v);
	}

	private void fill(Plan p) {
		p.act(0f, new Plan.Hand(this));
		int[] head = new int[8];
		head[TERRAIN] = f(terrain ? 1 : 0);
		head[SEED] = f(seed);
		p.act(0f, new Plan.Words(0, head));
		p.act(0f, new Plan.Words(STYLE, new int[] {f(1 + version)}));
		int tag = Columns.newTag();
		int[] xz = new int[GRID * GRID * 2];
		for (int i = 0; i < GRID * GRID; i++) {
			xz[2 * i] = bx + (i % GRID - GRID / 2) * CELL;
			xz[2 * i + 1] = bz + (i / GRID - GRID / 2) * CELL;
		}
		for (float t : new float[] {.05f, 1.2f, 2.2f}) {
			// (again as its chunks come in, for a target far off)
			p.act(t, new Plan.Survey(tag, xz));
			p.later(t + .15f, q -> survey(q, tag, t + .15f, 8));
		}
		double far = Plan.dist(bx + .5, by + 1, bz + .5, new double[] {me[0] + bx + .5, me[1] + by + 1, me[2] + bz + .5});
		float air = (float) (far / 343), fo = Plan.falloff(far);
		p.shake(HIT + air, .85f * fo, 1.4f);
		for (float t = HIT + .9f; t < LOCK; t += .7f) {
			p.shake(t + air, .2f * fo, 1.0f);
		}
		for (float t = LOCK; t < UP - .2f; t += .4f) {
			p.shake(t, (.22f + .2f * (t - LOCK)) * fo, .7f);
		}
		p.shake(UP + .05f, fo, 1.6f);
		p.shake(UP + air, fo, 2.6f);
		p.shake(LAID + .6f, .3f * fo, 2.5f);
		// (from where the line brought the beam down)
		p.later(HIT, q -> q.act(HIT + air * .6f, new Plan.Shove(bx + .5 + path.x, by + 1, bz + .5 + path.z, .5f, .34f, 190f)));
		p.later(UP, q -> q.act(UP + air * .6f, new Plan.Shove(bx + .5 + cx, by + 1, bz + .5 + cz, .9f, .6f, 320f)));
		if (terrain) {
			lands(p);
		}
	}

	private void survey(Plan q, int tag, float t, int tries) {
		int[] y = Columns.ground(tag);
		if (y == null) {
			if (tries > 0) {
				q.later(t + .1f, r -> survey(r, tag, t + .1f, tries - 1));
			}
			return;
		}
		int[] w = Columns.water(tag), words = new int[y.length];
		float[] g = new float[y.length];
		for (int i = 0; i < g.length; i++) {
			g[i] = y[i] == Integer.MIN_VALUE ? 0 : y[i] + (w == null ? 0 : w[i]) - by - 1;
			words[i] = f(g[i]);
		}
		ground = g;
		q.act(t, new Plan.Words(SURVEY_AT, words));
	}

	// ---- the beam's way, a tick at a time -----------------------------------------------------------------------------------------

	@Override
	public void tick(float t, double[] at, Plan.HandEnv env) {
		double mx = at[0] - bx - .5, my = at[1] - by - 1, mz = at[2] - bz - .5;
		if (Double.isNaN(yaw0)) {
			yaw0 = env.yaw();
			pitch0 = env.pitch();
		}
		if (t < HIT) {
			mark(t, mx, my, mz, env);
		}
		int due = Math.min(SAMPLES, (int) Math.floor((t - HIT) / STEP + 1.01));
		if (count < due) {
			int from = count;
			double turned = Math.hypot(Math.IEEEremainder(env.yaw() - yaw0, 360), env.pitch() - pitch0);
			steered |= !stays && turned > 3 && due - count < 10;
			double[] aim = steered ? PsPath.aim(mx, my + 1.62, mz, env.yaw(), env.pitch(), ground) : null;
			for (; count < due; count++) {
				float s = HIT + count * STEP;
				if (s >= STEER && !stays) {
					// (off the land it may reach, it makes for the last place it was sent)
					path.step(s, steered && aim == null ? new double[] {path.x + path.vx, path.z + path.vz} : aim, mx, mz);
				}
				samples[count] = new double[] {path.x, PsGeo.ground(ground, path.x, path.z), path.z};
			}
			int[] w = new int[3 * (count - from)];
			for (int i = from; i < count; i++) {
				for (int c = 0; c < 3; c++) {
					w[3 * (i - from) + c] = f(samples[i][c]);
				}
			}
			env.words(PATH + 3 * from, w);
			env.words(COUNT, new int[] {f(count)});
			if (count == SAMPLES) {
				lock(mx, mz, env);
			}
		}
		// The ground shaking under them while the beam is on, hard within ~150 of its foot, gone by ~260 (by where it is now, not where it began).
		if (t > HIT + .15f && t < UP && count > 0 && ((int) Math.floor(t * 20)) % 3 == 0) {
			double[] s = samples[count - 1];
			double d = Math.hypot(s[0] - mx, s[2] - mz), near = 1 - PsGeo.smooth(110, 260, d);
			if (near > 0) {
				// (climbing all the while, with the beam;
				// jolts long enough to run into each other, so it is one shaking and not a rattle, and under the hit's and the shut-off's own)
				float k = (float) ((.30 + .23 * Math.pow(PsGeo.clamp01((t - HIT) / (LOCK - HIT)), 1.2) + .31 * PsGeo.clamp01((t - LOCK) / (UP - LOCK))) * near);
				env.shake(k * (.85f + .3f * (float) PsGeo.hash((int) (t * 20), 5, (int) seed)), .45f);
			}
		}
		// The air drawn in as it bores.
		if (locked && t > LOCK && t < UP - .25f && !env.flying()) {
			double dx = cx - mx, dz = cz - mz, d = Math.hypot(dx, dz);
			if (d > 40 && d < 170) {
				double k = .035 * (t - LOCK) * (1 - d / 200);
				env.push((float) (dx / d * k), 0, (float) (dz / d * k));
			}
		}
	}

	/**
	 * The red line before the beam lands: after the firer's crosshair once they move it (held where it is while they look off the land),
	 * a step a tick, sent as the path's first sample (COUNT still 0: PsTable draws the line there, eased between ticks). At HIT the beam
	 * comes down where it has come to rest, its first sample.
	 */
	private void mark(float t, double mx, double my, double mz, Plan.HandEnv env) {
		double turned = Math.hypot(Math.IEEEremainder(env.yaw() - yaw0, 360), env.pitch() - pitch0);
		steered |= !stays && turned > 3;
		if (!steered) {
			marked = Math.max(marked, Math.min(t, HIT - STEP)); // (it takes up the aim from now, not all the ticks before at once)
			return;
		}
		double[] aim = PsPath.aim(mx, my + 1.62, mz, env.yaw(), env.pitch(), ground);
		double x0 = path.x, z0 = path.z;
		for (; marked + STEP <= Math.min(t, HIT - STEP) + 1e-4; marked += STEP) {
			path.mark(marked + STEP, aim, mx, mz);
		}
		if (path.x != x0 || path.z != z0 || !markSent) {
			markSent = true;
			env.words(PATH, new int[] {f(path.x), f(PsGeo.ground(ground, path.x, path.z)), f(path.z)});
		}
	}

	private void lock(double mx, double mz, Plan.HandEnv env) {
		cx = (int) Math.floor(path.x + .5);
		cz = (int) Math.floor(path.z + .5);
		gc = land.groundAt(cx, cz, (int) Math.round(PsGeo.ground(ground, cx, cz)) + by);
		float gap = (float) Math.atan2(mz - cz, mx - cx);
		locked = true;
		float s = seed;
		crown = CompletableFuture.supplyAsync(() -> new PsCrown(s, gap));
		env.words(CENTRE, new int[] {f(cx), f(gc - by), f(cz), f(1), f(gap)});
	}

	@Override
	public void stop(Plan.HandEnv env) {}

	// ---- the land ----------------------------------------------------------------------------------------------------------------

	private void lands(Plan p) {
		for (int x = -240; x < 240; x += 160) {
			for (int z = -240; z < 240; z += 160) {
				String box = (bx + x) + " " + (bz + z) + " " + (bx + x + 159) + " " + (bz + z + 159);
				p.at(0f, "forceload add " + box);
				p.act(p.laser.length() - 1f, new Plan.Spare("forceload remove " + box));
			}
		}
		for (int i = 0; i < PsLand.PARTS; i++) {
			int part = i;
			p.later(.1f + .09f * i, q -> read(q, land.band(part), .1f + .09f * part, 0));
		}
		for (int i = 1; i <= SAMPLES + 4; i++) {
			float t = HIT + i * STEP;
			p.later(t, q -> burn(q, t));
		}
		int floor = Heights.floor(dim);
		for (int i = 0; i < 8; i++) {
			int k = i;
			float t = LOCK + .35f + .18f * i;
			p.later(t, q -> {
				if (!locked) {
					return;
				}
				int top = gc + 2, lo = top - (top - floor) * (k + 1) / 8, hi = top - (top - floor) * k / 8;
				Blocks b = new Blocks();
				b.urgent = b.yields = b.clearOfPlayer = true;
				land.shaft(b, cx, cz, Math.max(lo, floor), hi, k == 0);
				q.blocks(t, b);
			});
		}
		int bands = 8, R = (int) SWEEP + 1;
		for (int i = 0; i < bands; i++) {
			int k = i;
			float t = LOCK + .02f + .02f * i;
			p.later(t, q -> crater(q, k, bands, R, t));
		}
		List<double[]> struck = new java.util.ArrayList<>();
		List<int[]> bolts = PsBolts.landers(seed, struck);
		for (int i = 0; i < bolts.size(); i++) {
			int[] sk = bolts.get(i);
			float t = (float) struck.get(i)[0];
			if (t > HIT + .2f) {
				p.later(t, q -> scar(q, sk[0], sk[1], t));
			}
		}
		p.later(UP, this::up);
		p.later(UP + 1.0f, q -> crown(q, UP + 1.0f, 20));
	}

	/** Strip k of the crater and the land swept round it; while its place is not fixed yet (the tick that fixes it may come after), it waits. */
	private void crater(Plan q, int k, int bands, int R, float t) {
		if (!locked) {
			if (t < UP) {
				q.later(t + .05f, r -> crater(r, k, bands, R, t + .05f));
			}
			return;
		}
		Blocks b = new Blocks(), logs = new Blocks();
		land.crater(b, logs, cx, cz, gc, cz - R + 2 * R * k / bands, cz - R + 2 * R * (k + 1) / bands);
		b.urgent = b.yields = true;
		logs.clearOfPlayer = true;
		for (Blocks.Timed e : b.splitBy((x, z) -> LOCK + .15f + reach(x, z) / 200f)) {
			q.blocks(e.t(), e.blocks());
		}
		for (Blocks.Timed e : logs.splitBy((x, z) -> LOCK + .3f + reach(x, z) / 200f)) {
			q.blocks(e.t(), e.blocks());
		}
	}

	/** Where a bolt from the beam (slot, turn) strikes, the land scarred, as the pass draws it there. */
	private void scar(Plan q, int slot, int turn, float t) {
		double[] e = PsBolts.landing(slot, turn, (int) seed, footAt(PsBolts.birthOf(slot, turn, seed)));
		Blocks b = new Blocks();
		b.urgent = b.yields = b.clearOfPlayer = true;
		land.scar(b, e[0], e[1], slot == 3);
		if (Boolean.getBoolean("orbital.ctest.soundlog")) {
			dev.orbital.OrbitalMod.LOGGER.info("plasma scar t={} at {} {} empty={}", t, (int) e[0], (int) e[1], b.isEmpty());
		}
		q.blocks(t, b);
	}

	/** The beam's foot at strike time t as the pass has it (PsBolts.foot): x, y, z, speed x, z. */
	private double[] footAt(double t) {
		double[] o = new double[5];
		if (count == 0) {
			return o;
		}
		double u = Math.max(0, Math.min((t - PsTable.LAG - HIT) / STEP, count - 1));
		int i = (int) u, j = Math.min(i + 1, count - 1);
		for (int c = 0; c < 3; c++) {
			// (through floats, as the table holds them)
			double a = (float) samples[i][c], b = (float) samples[j][c];
			o[c] = a + (b - a) * (u - i);
			if (c != 1) {
				o[3 + c / 2] = (b - a) / STEP;
			}
		}
		return o;
	}

	/** How far column (x, z)'s chunk is from the crater's middle: a chunk goes in whole, so it is sent once. */
	private float reach(int x, int z) {
		return (float) Math.hypot((x >> 4) * 16 + 8 - bx - cx, (z >> 4) * 16 + 8 - bz - cz);
	}

	private void read(Plan q, int[] xz, float t, int tries) {
		int tag = Columns.newTag();
		q.act(t, new Plan.Read(tag, xz, PlLand.BELOW, PlLand.ABOVE));
		q.later(t + .1f, r -> take(r, tag, t + .1f, tries));
	}

	private void take(Plan q, int tag, float t, int tries) {
		Columns.Answer a = Columns.take(tag);
		if (a == null) {
			if (t < UP) {
				q.later(t + .1f, r -> take(r, tag, t + .1f, tries));
			}
			return;
		}
		int[] miss = land.take(a);
		if (miss.length > 0 && tries < 12 && t < LOCK) {
			q.later(t + .7f, r -> read(r, miss, t + .7f, tries + 1));
		}
	}

	private void burn(Plan q, float t) {
		Blocks b = new Blocks();
		b.urgent = b.yields = b.clearOfPlayer = true;
		double[] s = null;
		for (; burnt < count; burnt++) {
			s = samples[burnt];
			land.burn(b, s[0], s[2]);
		}
		if (s == null) {
			return;
		}
		q.blocks(t, b);
		steam(q, t, s);
		if (burnt % 4 == 0) {
			q.at(t, "execute positioned " + Plan.f1(bx + .5 + s[0]) + " " + Plan.f1(by + 1 + s[1]) + " " + Plan.f1(bz + .5 + s[2])
					+ " run kill @e[type=!minecraft:player,type=!minecraft:falling_block,distance=..13]");
		}
	}

	/**
	 * The water it boiled this tick, as particles: where it cuts into water a dense patch at its foot (a burst of steam, spray and
	 * bubbles bursting, some smoke), and over the water it boils down round it a few sparse ones (bubbles coming up, popping, a wisp of
	 * steam), each boiling on a little after. At most ~16 commands a tick.
	 */
	private void steam(Plan q, float t, double[] s) {
		int tick = Math.round(t / STEP);
		if (land.hissed > 0) {
			String at = Plan.f1(bx + .5 + s[0]) + " ", z = " " + Plan.f1(bz + .5 + s[2]);
			int y = land.hissY;
			q.at(t, "particle minecraft:cloud " + at + Plan.num(y + 1.5) + z + " 3.5 1.2 3.5 0.1 26 force");
			q.at(t, "particle minecraft:bubble_pop " + at + Plan.num(y + 1.1) + z + " 5 0.2 5 0.05 40 force");
			q.at(t, "particle minecraft:splash " + at + Plan.num(y + 1.2) + z + " 4.5 0.4 4.5 0.3 50 force");
			if (tick % 2 == 0) {
				q.at(t, "particle minecraft:campfire_cosy_smoke " + at + Plan.num(y + 1.5) + z + " 2.5 1 2.5 0.03 3 force");
			}
		}
		for (int n = 0; n < Math.min(land.steamN, 4); n++) {
			int j = land.steam[3 * n], k = land.steam[3 * n + 1], y = land.steam[3 * n + 2];
			String x = Plan.num(bx + j + .5) + " ", z = " " + Plan.num(bz + k + .5);
			q.at(t, "particle minecraft:bubble_column_up " + x + Plan.num(y + .4) + z + " 1.5 0.3 1.5 0.05 8 force");
			q.at(t, "particle minecraft:bubble_pop " + x + Plan.num(y + 1.05) + z + " 1.8 0.05 1.8 0.02 10 force");
			q.at(t, "particle minecraft:cloud " + x + Plan.num(y + 1.6) + z + " 1.6 0.5 1.6 0.03 3 force");
			if ((tick + n) % 5 == 0) {
				q.at(t, "particle minecraft:campfire_cosy_smoke " + x + Plan.num(y + 1.4) + z + " 1.2 0.3 1.2 0.02 1 force");
			}
			if (n == 0) {
				// (and boiling on a moment after the beam has gone by)
				q.at(t + .6f, "particle minecraft:bubble_pop " + x + Plan.num(y + 1.05) + z + " 2.2 0.05 2.2 0.02 8 force");
				q.at(t + 1.3f, "particle minecraft:bubble_pop " + x + Plan.num(y + 1.05) + z + " 2.2 0.05 2.2 0.02 5 force");
			}
		}
		land.hissed = land.boiled = land.steamN = 0;
		land.hissY = Integer.MIN_VALUE;
	}

	/** The land comes up: what is alive round it dies, and what the crown does not hold is thrown out as glowing rubble. */
	private void up(Plan q) {
		if (!locked) {
			return;
		}
		double x = bx + .5 + cx, y = gc + 1, z = bz + .5 + cz;
		q.at(UP, "execute positioned " + Plan.f1(x) + " " + Plan.num(y) + " " + Plan.f1(z) + " run kill @e[type=!minecraft:player,type=!minecraft:falling_block,distance=..78]");
		String[] of = {"obsidian", "blackstone", "magma_block", "magma_block", "black_stained_glass", "smooth_basalt"};
		for (int i = 0; i < 90; i++) {
			double a = q.rng.uniform(0, 2 * Math.PI), r = q.rng.uniform(8, 34), out = q.rng.uniform(.15, 1.15), high = q.rng.uniform(1.0, 2.1);
			String pos = Plan.f1(x + Math.cos(a) * r) + " " + Plan.num(y + 3) + " " + Plan.f1(z + Math.sin(a) * r);
			q.at(UP + .1f + .3f * (i / 90f), Plan.summonFalling(pos, "minecraft:" + of[i % of.length], Math.cos(a) * out, high, Math.sin(a) * out));
		}
	}

	private void crown(Plan q, float t, int tries) {
		if (crown == null) {
			return;
		}
		if (!crown.isDone()) {
			if (tries > 0) {
				q.later(t + .05f, r -> crown(r, t + .05f, tries - 1));
			}
			return;
		}
		Blocks b = land.crown(crown.join(), cx, cz, gc);
		b.urgent = b.yields = b.clearOfPlayer = true;
		float t0 = Math.max(t, UP + 2.3f);
		for (Blocks.Timed e : b.splitBy((x, z) -> t0 + .4f * (float) hash(x >> 4, z >> 4, 1))) {
			q.blocks(e.t(), e.blocks());
		}
	}
}
