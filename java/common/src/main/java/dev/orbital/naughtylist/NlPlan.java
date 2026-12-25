package dev.orbital.naughtylist;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.nuke.NukePlan;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;

/**
 * The Naughty List's plan: its table and the land's heights for the pass and the drawn things, sounds ({@link NlSounds}), shakes, the
 * blast's shove, kills and falling snow; its land is {@link NlLand}.
 */
public final class NlPlan {
	private NlPlan() {}

	/** The clock's start. */
	static final float IN = -NlClock.LEAD;
	private static final float KNOCK_OUT = 0.8f, KNOCK_UP = 0.55f, KNOCK_REACH = 600;

	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, boolean terrain, String dim, float seed, double[] me) {
		return plan(laser, bx, by, bz, terrain, seed, me, Columns::newTag, Columns::ground);
	}

	/** As `plan`, with where query tags come from and where the surveys' answers are read (the tests give their own). */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, boolean terrain, float seed, double[] me, IntSupplier newTag, IntFunction<int[]> groundOf) {
		Plan p = new Plan(laser, new Rng(Plan.seedAt(bx, by, bz)), bx, by, bz);
		double[] rel = {me[0] - bx - 0.5, me[1] - by - 1.0, me[2] - bz - 0.5};
		NlGeo g = new NlGeo(seed, rel, null);
		p.later(IN + 0.05f, q -> q.act(IN + 0.05f, new Plan.Table(NlTable.table(g, seed))));
		survey(p, g, terrain, newTag, groundOf);
		NlHeights.schedule(p, g, newTag, groundOf);
		for (NlSounds.Cue c : NlSounds.cues(g)) {
			p.csound(c.t(), c.role(), c.vol(), c.pitch());
		}
		shakes(p, g);
		world(p, g);
		if (terrain) {
			NlLand.schedule(p, laser, g);
			words(p, 1, NlWords.REAL, new float[] {1}, 0, 1);
		}
		p.ev.sort(Plan.BY_TIME);
		return p.ev;
	}

	// ---- the land's heights ----

	/** The columns asked, in order: under the sleigh's way (NlGeo.lifts' own), where each thrown present lands, where each piece of the debris does. */
	private static void survey(Plan p, NlGeo g, boolean terrain, IntSupplier newTag, IntFunction<int[]> groundOf) {
		List<int[]> at = new ArrayList<>();
		NlGeo.lifts(g, (x, z) -> {
			at.add(new int[] {(int) Math.floor(x), (int) Math.floor(z)});
			return 0;
		});
		int way = at.size();
		for (int i = 0; i < NlClock.THROWS.length; i++) {
			double[] l = g.lands(i);
			at.add(new int[] {(int) Math.floor(l[0] + 0.5), (int) Math.floor(l[1] + 0.5)});
		}
		List<NlDebris.Piece> pieces = terrain ? List.of() : NlDebris.pieces(g);
		for (NlDebris.Piece q : pieces) {
			at.add(new int[] {(int) q.x1(), (int) q.z1()});
		}
		int[] xz = new int[at.size() * 2];
		for (int i = 0; i < at.size(); i++) {
			xz[i * 2] = p.bx + at.get(i)[0];
			xz[i * 2 + 1] = p.bz + at.get(i)[1];
		}
		int tag = newTag.getAsInt();
		p.act(IN + 0.05f, new Plan.Survey(tag, xz));
		p.later(IN + 0.15f, q -> told(q, g, pieces, way, tag, IN + 0.15f, groundOf));
	}

	private static void told(Plan p, NlGeo g, List<NlDebris.Piece> pieces, int way, int tag, float t, IntFunction<int[]> groundOf) {
		int[] h = groundOf.apply(tag);
		if (h == null) {
			// (the client waits for it until 0.85 s in, then flies over level land)
			if (t < IN + 0.8f) {
				p.later(t + 0.05f, q -> told(q, g, pieces, way, tag, t + 0.05f, groundOf));
			}
			return;
		}
		float[] y = new float[h.length];
		for (int i = 0; i < h.length; i++) {
			y[i] = h[i] == Integer.MIN_VALUE ? 0 : h[i] - (p.by + 1);
		}
		int[] n = {0};
		float[] lifts = NlGeo.lifts(g, (x, z) -> y[n[0]++]);
		words(p, t, NlWords.LIFT, lifts, 0, lifts.length);
		words(p, t, NlWords.THROW_Y, y, way, NlClock.THROWS.length);
		// (the pass's smoke follows the way as it is flown)
		p.later(t + 0.05f, q -> {
			NlGeo up = new NlGeo(g.shaderSeed, g.me, lifts);
			q.act(t + 0.05f, new Plan.Words(NlTable.WAY, NlTable.way(up)));
			q.act(t + 0.05f, new Plan.Words(NlTable.FALL, NlTable.fall(up)));
		});
		if (!pieces.isEmpty()) {
			words(p, t, NlWords.REST, y, way + NlClock.THROWS.length, pieces.size());
			words(p, t, NlWords.RESTED, new float[] {1}, 0, 1);
		}
		// (last: the client reads the others once this is in)
		words(p, t + 0.01f, NlWords.TOLD, new float[] {1}, 0, 1);
	}

	private static void words(Plan p, float t, int at, float[] v, int from, int n) {
		int[] w = new int[n];
		for (int i = 0; i < n; i++) {
			w[i] = Float.floatToRawIntBits(v[from + i]);
		}
		p.act(t, new Plan.Words(at, w));
	}

	// ---- what the player feels ----

	private static void shakes(Plan p, NlGeo g) {
		double[] me = g.me;
		double flat = Math.hypot(me[0], me[2]);
		// (it goes over their head: a shudder, swelling as it nears)
		for (int i = 0; i < 9; i++) {
			float u = Math.abs(i - 4) / 4f;
			p.shake(NlClock.OVER - 0.44f + 0.11f * i, 0.34f * (1 - 0.75f * u), 0.3f);
		}
		for (float[] r : NlClock.RUNS) {
			float late = (float) (flat / NlClock.SOUND), far = Plan.falloff(flat * 0.7);
			p.shake(r[0] + late, 0.5f * far, 0.5f);
			for (float t = r[0] + 0.15f; t < r[1] + 0.3f; t += 0.16f) {
				p.shake(t + late, (float) (0.2 + 0.16 * p.rng.next()) * far, 0.26f);
			}
		}
		for (int i = 0; i < NlClock.THROWS.length; i++) {
			double[] l = g.lands(i);
			double d = Math.hypot(l[0] - me[0], l[1] - me[2]);
			float t = NlClock.THROWS[i][1] + (float) (d / NlClock.SOUND), k = i == NlClock.DUD ? 0.4f : 0.75f;
			p.shake(t, k * Plan.falloff(d), i == NlClock.DUD ? 0.35f : 0.8f);
			if (i != NlClock.DUD) {
				p.shake(t + 0.12f, 0.5f * k * Plan.falloff(d), 0.9f);
			}
		}
		double d = Plan.dist(0, NlClock.BURST, 0, me);
		float arrive = NlSounds.arrive(g), fo = (float) Math.max(0.35, Math.min(1, 2.4 / (1 + d / 500)));
		if (arrive - NlClock.HIT > 0.2f) {
			p.shake(NlClock.HIT + (float) (d / 1715), 0.5f * fo, 0.6f);
		}
		NukePlan.jolt(p, arrive, fo);
		for (float t = arrive + 9; t < arrive + 14; t += (float) p.rng.uniform(0.5, 1.2)) {
			p.shake(t, (float) p.rng.uniform(0.05, 0.12) * fo, (float) p.rng.uniform(0.4, 0.9));
		}
		// (the bigger pieces as they come down close by)
		for (NlDebris.Piece q : NlDebris.pieces(g)) {
			double off = Math.hypot(q.x1() - me[0], q.z1() - me[2]);
			if (off < 70 && q.model().voxels.size() > 90) {
				p.shake((float) (q.t1() - NlLitter.hop(q)), (float) (0.42 * (1 - off / 80)), 0.35f);
			}
		}
		p.act(arrive, new Plan.Shove(p.bx + 0.5, p.by + 1 + NlClock.BURST, p.bz + 0.5, KNOCK_OUT, KNOCK_UP, KNOCK_REACH));
	}

	// ---- what the world does ----

	private static String at(Plan p, double x, double y, double z) {
		return Plan.f1(p.bx + 0.5 + x) + " " + Plan.f1(p.by + 1 + y) + " " + Plan.f1(p.bz + 0.5 + z);
	}

	private static void world(Plan p, NlGeo g) {
		String mobs = " run kill @e[type=!minecraft:player,type=!minecraft:falling_block,distance=..";
		for (int i = 0; i < NlClock.THROWS.length; i++) {
			if (i == NlClock.DUD) {
				continue;
			}
			double[] l = g.lands(i);
			float t = NlClock.THROWS[i][1];
			p.at(t + 0.05f, "execute positioned " + at(p, l[0], 0, l[1]) + mobs + "16]");
			p.at(t + 0.05f, "particle minecraft:explosion_emitter " + at(p, l[0], 3, l[1]) + " 3 2 3 0 4 force");
			p.at(t + 0.3f, "particle minecraft:campfire_signal_smoke " + at(p, l[0], 1, l[1]) + " 5 1 5 0.02 16 force");
		}
		for (float t : new float[] {0.1f, 1.5f, 4, 8}) {
			p.at(NlClock.HIT + t, "execute positioned " + at(p, 0, 0, 0) + mobs + (int) NlClock.KILL + "]");
		}
		p.at(NlClock.HIT + 0.1f, "particle minecraft:explosion_emitter " + at(p, 0, 3, 0) + " 20 6 20 0 20 force");
		for (int i = 0; i < 10; i++) {
			p.at(NlClock.HIT + 1 + i * 1.6f, "particle minecraft:campfire_signal_smoke " + at(p, 0, 1, 0) + " 30 3 30 0.03 50 force");
		}
		// (it snows where they stand: lightly from the start, thick with ash as the cloud comes over, thinning at the end)
		for (float t = 1; t < NlClock.LEN - 2; t += 0.5f) {
			float a = NlClock.HIT + 3;
			int n = (int) (t < a ? 10 + 14 * Math.min(1, t / 6) : 60 * Math.min(1, (t - a) / 3) * Math.min(1, (NlClock.LEN - t) / 9) + 14);
			p.at(t, "execute at @s run particle minecraft:snowflake ~ ~9 ~ 13 5 13 0.02 " + n + " force @s");
			if (t > a && t < NlClock.LEN - 10) {
				p.at(t, "execute at @s run particle minecraft:white_ash ~ ~6 ~ 12 5 12 0 " + n + " force @s");
			}
		}
	}
}
