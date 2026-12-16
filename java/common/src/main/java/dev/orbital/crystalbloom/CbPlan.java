package dev.orbital.crystalbloom;

import static dev.orbital.crystalbloom.CbGeo.BLOOM0;
import static dev.orbital.crystalbloom.CbGeo.BULGE;
import static dev.orbital.crystalbloom.CbGeo.DET;
import static dev.orbital.crystalbloom.CbGeo.LEADS;
import static dev.orbital.crystalbloom.CbGeo.RES;
import static dev.orbital.crystalbloom.CbGeo.STRUGGLE;
import static dev.orbital.util.RustMath.fmt;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The Crystal Bloom's plan: the Java side of crystal.rs's `crystalbloom_plan` (0.5.16). The land wakes, five shards punch up out
 * of it one after another, each heard from where it breaks the ground, then the heart; the bloom runs out over the land; they
 * resonate, and detonate. With terrain: the land is blown clear out to 130 blocks, the geode crater dug from the middle out and
 * the stumps built as it reaches them, the fissures opened as the shock reaches them, the pieces the spires broke into come down
 * where they were thrown (rested on the ground the world gave) and the land is frosted with crystal and strewn with shards
 * (`CbLandPlan`, `CbDig`, `CbRest`).
 *
 * The pass reads the table (`CbTable`), sent as `Plan.Table` at 0 s (the Rust gives it with the strike, not from its plan), and
 * each piece's landing as one `Plan.Words` word (the Rust's `Act::Data`).
 *
 * The sounds are plain `csound`s with no listener set (`Plan.setListener`), as the Payload's: the Rust plays them in the player's
 * ears (`Act::Sound` with no position) at the time the plan gives, already late by how far the strike is. The towers' punches at
 * their points are `playsound EVENT block @s X Y Z VOLUME PITCH`, sent to the firer there to fade as Horizon's (`StrikeViewers.followingSound`).
 */
public final class CbPlan {
	private CbPlan() {}

	private static String d(double v) {
		return Plan.num(v);
	}

	private static double sq(double v) {
		return v * v;
	}

	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, double px, double py, double pz, boolean terrain,
			String dim, float shaderSeed, double[] me, int variant) {
		double tx = RustMath.round(px * 100.0) / 100.0, ty = RustMath.round(py * 100.0) / 100.0, tz = RustMath.round(pz * 100.0) / 100.0;
		long rs = (long) bx * 73_856_093L ^ (long) bz * 19_349_663L ^ (long) by;
		Plan p = new Plan(laser, new Rng(rs), bx, by, bz);
		double dist = Math.sqrt(sq(px - me[0]) + sq(py - me[1]) + sq(pz - me[2]));
		float lt = (float) (dist / 343.0);
		float fo = Math.max(Plan.falloff(dist), 0.4f);

		// the pass's table, in with the strike
		p.act(0.0f, new Plan.Table(CbTable.table(shaderSeed)));

		// the land waking: its hum and groan from the start, heard from the middle, the ground trembling more and more
		p.csound(lt, "wake", 10.0f, 1.0f);
		for (int k = 0; k < 6; k++) {
			p.shake(0.4f + k * 0.5f + lt, (0.04f + 0.02f * k) * fo, 0.8f);
		}
		// the first shards: each heard breaking the ground and surging up from where it stands, three takes in turn; the ground
		// jolting as it breaks, catches, gives and surges
		for (int i = 0; i < LEADS; i++) {
			double[] pl = CbGeo.place(i, shaderSeed);
			double x = tx + pl[0], z = tz + pl[1];
			float t = (float) pl[2];
			float lag = (float) (Math.sqrt(sq(x - me[0]) + sq(ty - me[1]) + sq(z - me[2])) / 343.0);
			double dd = Math.sqrt(sq(x - me[0]) + sq(ty - me[1]) + sq(z - me[2]));
			float w = Math.max(Plan.falloff(dd), 0.3f);
			int take = 1 + i % 3;
			double pitch = i == 5 ? 0.82 : p.rng.uniform(0.94, 1.08);
			p.at(t - BULGE + lag, "playsound orbitallaser:crystalbloom.punch" + take + " block @s " + fmt(x, 1) + " " + d(ty) + " " + fmt(z, 1) + " 4 "
					+ fmt(pitch, 2));
			p.shake(t - BULGE + lag, 0.06f * w, BULGE + 0.2f);
			p.shake(t + lag, 0.35f * w, 0.5f);
			p.shake(t + 0.34f + lag, 0.18f * w, 0.35f);
			p.shake(t + 0.66f + lag, 0.2f * w, 0.35f);
			p.shake(t + STRUGGLE + lag, (i == 5 ? 0.8f : 0.55f) * w, 1.6f);
			// earth and rock bursting up round it
			p.at(t, "particle minecraft:block{block_state:\"minecraft:dirt\"} " + fmt(x, 1) + " " + d(ty + 1.0) + " " + fmt(z, 1) + " 6 1 6 1.2 300 force");
			p.at(t + STRUGGLE, "particle minecraft:block{block_state:\"minecraft:stone\"} " + fmt(x, 1) + " " + d(ty + 1.0) + " " + fmt(z, 1) + " 8 2 8 1.6 300 force");
			p.at(t + STRUGGLE, "particle minecraft:end_rod " + fmt(x, 1) + " " + d(ty + 6.0) + " " + fmt(z, 1) + " 6 10 6 0.08 40 force");
		}
		// the bloom: its chimes and grinding, heard from the middle as it runs out; the land shuddering under it
		p.csound(BLOOM0 - 0.3f + lt, "bloom", 10.0f, 1.0f);
		for (int k = 0; k < 10; k++) {
			p.shake(BLOOM0 + k * 0.55f + lt, 0.12f * fo, 0.6f);
		}
		// the resonance, building to the detonation; a breath; the burst, and the shards tinkling down after it
		p.csound(RES + lt, "resonance", 10.0f, 1.0f);
		float tk = RES + 0.5f;
		while (tk < DET - 0.4f) {
			float u = (tk - RES) / (DET - RES);
			p.shake(tk + lt, (0.05f + 0.2f * u * u) * fo, 0.6f);
			tk += 0.6f - 0.35f * u;
		}
		// (the burst is 1.0 s into its sound: the breath in before it)
		p.csound(DET - 1.0f + lt, "shatter", 10.0f, 1.0f);
		p.shake(DET + lt, fo, 4.0f);
		p.csound(DET + 1.4f + lt, "tinkle", 10.0f, 1.0f);
		p.csound(DET + 5.0f + lt, "after", 9.0f, 1.0f);
		for (int k = 0; k < 5; k++) {
			p.shake(DET + 1.5f + k * 0.9f + lt, 0.12f * fo, 1.0f);
		}

		// ---- particles in the world ----
		for (int i = 0; i < 12; i++) {
			// the light seeping up out of the land as it wakes
			float tt = 0.5f + i * 0.3f;
			double s = 20.0 + 9.0 * i;
			p.at(tt, "particle minecraft:end_rod " + d(tx) + " " + d(ty + 0.5) + " " + d(tz) + " " + fmt(s, 1) + " 0.5 " + fmt(s, 1) + " 0.01 30 force");
		}
		for (int i = 0; i < 14; i++) {
			// the air shimmering round them as they resonate
			float tt = RES + 0.5f * i;
			p.at(tt, "particle minecraft:glow " + d(tx) + " " + d(ty + 60.0) + " " + d(tz) + " 60 60 60 0.05 60 force");
		}
		double hy = ty + 150.0;
		p.at(DET, "particle minecraft:flash " + d(tx) + " " + d(hy) + " " + d(tz) + " 0 0 0 0 1 force");
		p.at(DET, "particle minecraft:end_rod " + d(tx) + " " + d(hy) + " " + d(tz) + " 20 40 20 1.5 900 force");
		p.at(DET + 0.05f, "particle minecraft:block{block_state:\"minecraft:amethyst_block\"} " + d(tx) + " " + d(ty + 40.0) + " " + d(tz) + " 60 30 60 2.0 600 force");
		p.at(DET + 0.05f, "particle minecraft:block{block_state:\"minecraft:purple_stained_glass\"} " + d(tx) + " " + d(ty + 40.0) + " " + d(tz) + " 60 30 60 2.0 400 force");
		for (int i = 0; i < 20; i++) {
			// glitter coming down over everything
			float tt = DET + 0.6f + i * 0.4f;
			p.at(tt, "particle minecraft:end_rod " + d(tx) + " " + d(ty + 50.0) + " " + d(tz) + " 140 40 140 0.02 80 force");
			p.at(tt, "particle minecraft:wax_off " + d(tx) + " " + d(ty + 30.0) + " " + d(tz) + " 120 30 120 0 60 force");
		}
		for (float k : new float[] {0.1f, 0.8f, 2.0f, 4.0f, 7.0f}) {
			p.at(DET + k, "execute positioned " + d(tx) + " " + d(ty) + " " + d(tz) + " run kill @e[type=!minecraft:player,type=!minecraft:falling_block,distance=..160]");
		}

		if (terrain) {
			CbLandPlan.schedule(p, laser, new double[] {px, py, pz}, dim, shaderSeed);
		}
		p.ev.sort((a, b) -> Float.compare(a.t(), b.t()));
		return p.ev;
	}
}
