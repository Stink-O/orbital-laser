package dev.orbital.skybreak;

import static dev.orbital.skybreak.SbMesh.SB_HF;
import static dev.orbital.skybreak.SbMesh.SB_SAG;
import static dev.orbital.skybreak.SbMesh.SB_FALL_SND;
import static dev.orbital.skybreak.SbMesh.SB_SLAM;
import static dev.orbital.skybreak.SbUtil.TAU;
import static dev.orbital.util.RustMath.fmt;
import static dev.orbital.util.RustMath.mh;

import com.mojang.logging.LogUtils;
import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.slf4j.Logger;
import dev.orbital.util.RustMath;
import dev.orbital.util.SoundMath;

/**
 * The Sky Breaks' plan (skybreak.rs's `skybreak_plan`): no beam. A crack snaps across the sky from a point high over the target,
 * more race out after it and rings join them like a windscreen hit by a stone; the shattered middle falls out, something vast and
 * dark looks down; then, one after another, huge panes of sky break free, fall and smash into the land round the target, where
 * they stay as real blocks. Before the first crack, the land lifted into the sky (`SbLift`); at the end the hand comes back down
 * through the hole and slams a fist into the land (`SbHand`). The pass (skybreak.fsh) draws it from the table this plan sends;
 * what this plan does itself is the sounds, the camera's jolts and the land's work (`SbLodge`, `SbHand`, `SbLift`).
 *
 * Deviation: the Rust's `Act::Data` (one float word of the table) is a `Plan.Words` of one word; its `Act::Cleanup` (a stopped strike
 * finishing a half-built pane) has no Java counterpart.
 */
public final class SbPlan {
	private SbPlan() {}

	private static final Logger LOG = LogUtils.getLogger();

	/** Where the biome tints of a read's columns come from: {grass, foliage, water} of column `i` of the answer. */
	static volatile java.util.function.BiFunction<Columns.Answer, Integer, int[]> tints = (a, i) -> a.tintsAt(i);

	/** TEST HOOK: set where the tints come from (the parity test gives the Rust test's). */
	public static void setTints(java.util.function.BiFunction<Columns.Answer, Integer, int[]> t) {
		tints = t == null ? (a, i) -> a.tintsAt(i) : t;
	}

	static void log(String s) {
		dev.orbital.Log.detail(LOG, s);
	}

	/** How much of an impact is heard through a long stretch of air (`impact_far`), `dist` blocks off. */
	private static float far(double dist) {
		double u = RustMath.maxMin((dist - 350.0) / 650.0, 0.0, 1.0);
		return (float) (u * u * (3.0 - 2.0 * u));
	}

	/** A pane's impact reaching the player `fo` as hard at `t`: a hard hit, a few quick jolts, a rumble fading. */
	private static void jolt(Plan p, float t, float fo) {
		p.shake(t, fo, 0.7f);
		for (int n = 0; n < 5; n++) {
			p.shake(t + 0.1f * (n + 1), (0.8f - 0.1f * n) * fo, 0.14f);
		}
		for (int n = 0; n < 10; n++) {
			float u = n / 10.0f;
			p.shake(t + 0.6f + 0.12f * n, (0.4f * (1.0f - u) + 0.05f) * fo, 0.12f);
		}
	}

	/** The Sky Breaks. `player`: where the player stands now (in the world), or null (the Rust's `game::get_player`). */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, double px, double py, double pz, boolean terrain, String dim,
			float shaderSeed, double[] me, Supplier<double[]> player) {
		long seedI = (long) bx * 73_856_093L ^ (long) bz * 19_349_663L ^ (long) by;
		Plan p = new Plan(laser, new Rng(seedI), bx, by, bz);
		double cx = bx + 0.5, cz = bz + 0.5;
		double gy = by + 1.0;
		int seed = RustMath.u32(shaderSeed);
		double[] rel = {me[0] - cx, me[1] - gy, me[2] - cz};
		SbMesh.Mesh mesh = new SbMesh.Mesh(seed, rel);
		List<SbShard> shards = SbMesh.shards(mesh, seed, rel);
		List<SbMesh.Frag> frags = SbMesh.fragments(mesh, seed);
		int[] table = SbMesh.table(mesh, shards, frags, seed, terrain);
		List<double[]> sites = new ArrayList<>();
		for (SbShard s : shards) {
			sites.add(new double[] {s.site[0], s.site[1], SbShard.SB_PATCH});
		}
		SbHand.Print print = new SbHand.Print(rel, shards, seed);
		sites.add(new double[] {print.site[0], print.site[1], 145.0});
		sites.add(new double[] {0.0, 0.0, SbLift.LF_H + 2.0});
		SbHand.Hand hand = new SbHand.Hand(print, terrain, rel, player);
		List<SbSounds.Hit> hits = new ArrayList<>();
		for (SbShard s : shards) {
			hits.add(new SbSounds.Hit(s.hit, new double[] {s.site[0], 0.0, s.site[1]}, s.size()));
		}
		SbLodge lodge = new SbLodge(shards, seed, terrain, rel, new double[] {cx, gy, cz}, player);

		// the pass's table, on the tick after it fires; the land's heights round the target asked as it starts
		SbUtil.later(p, 0.05f, q -> q.act(0.05f, new Plan.Table(table)));
		{
			int tag = Columns.newTag();
			int[] cols = SbMesh.hfColumns(bx, bz);
			SbUtil.later(p, 0.1f, q -> q.act(0.1f, new Plan.Survey(tag, cols)));
			SbUtil.later(p, 0.4f, q -> hfStep(q, tag, cols, 0.4f));
		}

		// the opening, before the first crack: the island torn out and into the sky
		SbLift.plan(p, seed, terrain, rel);

		// ---- the sounds: the sky breaking over them, the panes coming down, each impact late by how far it is ----
		SbSounds.cues(p, new double[] {cx, gy, cz}, me, hits);
		p.shake(SbMesh.SB_CRACK, 0.5f, 0.18f);
		for (int n = 0; n < 6; n++) {
			p.shake(SbMesh.SB_CRACK + 0.12f + 0.11f * n, 0.28f * (1.0f - n / 6.0f) + 0.05f, 0.12f);
		}
		p.shake(SbMesh.SB_LOCK + 0.45f, 0.32f, 0.5f);

		// ---- the land: the panes' sites force-loaded from the start ----
		List<int[]> load = SbMesh.loadRows(new double[] {cx, cz}, sites);
		for (int[] r : load) {
			p.at(0.0f, "forceload add " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]);
		}
		for (int[] r : load) {
			p.act(laser.length() - 1.0f, new Plan.Spare("forceload remove " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]));
		}
		SbLodge.plan(p, lodge);
		SbHand.plan(p, hand, rel);
		p.ev.sort((a, b) -> Float.compare(a.t(), b.t()));
		return p.ev;
	}

	/** The land's heights round the target: asked, then (once answered, or after 6 s) as the table's words from SB_HF. */
	private static void hfStep(Plan q, int tag, int[] cols, float at) {
		int[] ground = Columns.ground(tag);
		if (ground != null || at > 6.0f) {
			int[] water = Columns.water(tag);
			int n = cols.length / 2;
			SbUtil.Meter.spend(120L * n);
			int[] w = new int[n];
			int gy = q.by + 1;
			for (int i = 0; i < n; i++) {
				float v = 0.0f;
				if (ground != null && ground[i] != Integer.MIN_VALUE) {
					v = (float) (ground[i] + (water != null ? water[i] : 0) - gy);
				}
				w[i] = Float.floatToRawIntBits(v);
			}
			q.act(at, new Plan.Words(SB_HF, w));
		} else {
			float t = at + 0.25f;
			SbUtil.later(q, t, qq -> hfStep(qq, tag, cols, t));
		}
	}

	/**
	 * Pane `i`'s own events, from when it breaks free (`tr`) to its impact (`hit`) and after: its sounds (late by how far it is from
	 * the player at `me`, from the target's ground point `at`), the jolt, the dust and grit for anyone close, the mobs killed, what it
	 * throws. Worked out once its pose is settled, so a pane held back for its land is heard when it falls.
	 */
	static void paneEvents(Plan p, int i, float tr, float hit, double[] foot, double size, double[] me0, double[] at, int seed, boolean terrain) {
		double cx = at[0], gy = at[1], cz = at[2];
		double[] me = {me0[0] + cx, me0[1] + gy, me0[2] + cz};
		float skyLate = Math.min((float) SoundMath.soundFrom(new double[] {cx, gy + SbMesh.SB_H, cz}, me)[0], 1.2f);
		double x = cx + foot[0], y = gy + foot[1], z = cz + foot[2];
		double[] sf = SoundMath.soundFrom(new double[] {x, y, z}, me);
		float late = (float) sf[0];
		double dist = sf[1];
		float pitch = 0.92f + 0.16f * (float) mh(i, seed, 0x70);
		p.csound(tr - SB_SAG - 0.2f + skyLate * 0.4f, i % 2 == 0 ? "release" : "release2", 10.0f, pitch);
		p.csound(hit - SB_FALL_SND, "fall", 10.0f * (0.55f + 0.45f * Math.min(1.0f / (1.0f + (float) dist / 500.0f), 1.0f)), 0.95f + 0.1f * (float) mh(i, seed, 0x71));
		float tg = hit + (float) (dist / 1715.0);
		float gap = hit + late - tg;
		float gv = (float) (RustMath.maxMin(1.0 / (1.0 + dist / 900.0), 0.3, 1.0) * Math.pow(RustMath.maxMin((double) (gap - 0.05f) / 0.9, 0.25, 1.0), 1.5));
		p.csound(tg - 0.02f, "ground", 10.0f * gv, 1.0f);
		float far = far(dist);
		float sizeK = (float) RustMath.maxMin(size / 100.0, 0.8, 1.15);
		String take = new String[] {"impact", "impact2", "impact3"}[i % 3];
		if (far < 1.0f) {
			p.csound(hit + late - 0.02f, take, 10.0f * (1.0f - far), (1.04f - 0.08f * sizeK) * pitch);
		}
		if (far > 0.0f) {
			p.csound(hit + late - 0.02f, "impact_far", 10.0f * far, pitch);
		}
		float fo = (float) RustMath.maxMin(1.5 / (1.0 + dist / 260.0), 0.2, 1.0);
		jolt(p, hit + late, fo);
		p.csound(hit + SB_SLAM + late - 0.01f, "slam", 6.0f * (1.0f - 0.6f * far), pitch);
		p.shake(hit + SB_SLAM + late, 0.85f * fo, 0.35f);
		SbUtil.at(p, hit + 0.1f, "particle minecraft:explosion_emitter " + fmt(x, 1) + " " + fmt(y + 3.0, 1) + " " + fmt(z, 1) + " 8 3 8 0 5 force");
		SbUtil.at(p, hit + 0.15f, "particle minecraft:block{block_state:\"minecraft:packed_ice\"} " + fmt(x, 1) + " " + fmt(y + 6.0, 1) + " " + fmt(z, 1) + " 16 6 16 0.8 300 force");
		SbUtil.at(p, hit + 0.2f, "particle minecraft:block{block_state:\"minecraft:dirt\"} " + fmt(x, 1) + " " + fmt(y + 4.0, 1) + " " + fmt(z, 1) + " 18 5 18 0.8 300 force");
		if (terrain) {
			for (float t : new float[] {hit + 0.1f, hit + 1.5f}) {
				SbUtil.at(p, t, "execute positioned " + fmt(x, 1) + " " + fmt(y, 1) + " " + fmt(z, 1)
						+ " run kill @e[type=!minecraft:player,type=!minecraft:falling_block,distance=.." + SbMesh.SB_KILL + "]");
			}
			thrown(p, i, hit, foot, size, seed);
		}
	}

	/** Falling blocks thrown out of where pane `i` lands (`foot`, from the target's ground point): its ground and its broken edge, outward and up. */
	private static void thrown(Plan q, int i, float hit, double[] foot, double size, int seed) {
		double cx = q.bx + 0.5, cz = q.bz + 0.5;
		double gy = q.by + 1.0;
		Rng rng = new Rng((seed & 0xFFFFFFFFL) ^ 0x51abL ^ ((long) i * 977L));
		for (int n = 0; n < SbMesh.SB_THROWN; n++) {
			double a = rng.uniform(0.0, TAU);
			double r = rng.uniform(0.0, 0.25 * size);
			double x = cx + foot[0] + Math.cos(a) * r, z = cz + foot[2] + Math.sin(a) * r;
			double d = rng.next();
			String blk = d < 0.3 ? "minecraft:packed_ice" : d < 0.4 ? "minecraft:blue_ice" : d < 0.65 ? "minecraft:dirt" : d < 0.8 ? "minecraft:coarse_dirt"
					: d < 0.9 ? "minecraft:cobblestone" : "minecraft:stone";
			double h = 0.3 + 1.6 * Math.pow(rng.next(), 1.4);
			double vy = 0.6 + 1.2 * rng.next();
			double vx = Math.cos(a) * h, vz = Math.sin(a) * h;
			double y = gy + foot[1] + 2.0 + 3.0 * rng.next();
			float t = hit + 0.05f + 1.2f * (float) Math.pow(rng.next(), 1.3);
			String keep = n % 2 == 0 ? "" : ",CancelDrop:1b";
			q.at(t, "summon minecraft:falling_block " + fmt(x, 2) + " " + fmt(y, 2) + " " + fmt(z, 2) + " {BlockState:" + Plan.fallingState(blk)
					+ ",Time:1,DropItem:0b" + keep + ",Motion:[" + fmt(vx, 3) + "d," + fmt(vy, 3) + "d," + fmt(vz, 3) + "d]}");
		}
	}
}
