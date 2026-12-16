package dev.orbital.supercell;

import static dev.orbital.supercell.ScGeo.SC_CONV;
import static dev.orbital.supercell.ScGeo.SC_FINALE;
import static dev.orbital.supercell.ScGeo.SC_STORM1;
import static dev.orbital.util.RustMath.fmt;
import static dev.orbital.util.RustMath.mh;

import dev.orbital.Blocks;
import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.supercell.ScGeo.Bolt;
import dev.orbital.supercell.ScThunder.Heard;
import dev.orbital.supercell.ScThunder.Takes;
import dev.orbital.supercell.ScVortex.Funnel;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import dev.orbital.util.RustMath;
import dev.orbital.util.SoundMath;

/**
 * The Supercell's plan: the Java side of storm.rs's `supercell_plan`. A storm called down on the target: the sky darkens, a
 * wall cloud and an anvil-topped storm cloud boil up and spread, lightning strikes all over the land under it (with the terrain
 * on each bolt hurts what it hits, digs a small pit and sets its foot alight), funnels wander over the land, then the finale: a
 * rapid run of bolts onto the target, a hush and one colossal strike with a shockwave and a jolt. The pass draws the cloud, the
 * rain, the bolts, the funnels and the flashes from the table `ScGeo.table` hands it.
 *
 * The sounds are plain `csound`s with no listener set (`Plan.setListener`): the Rust plays them in the player's ears at the time
 * the plan gives, already late by how far each is; the funnels' roar is played where it is.
 */
public final class ScPlan {
	private ScPlan() {}

	/** How far the finale's crack is into its sound, and the hush before it. */
	static final float FIN_PRE = 1.2f;
	static final float FIN_SUCK = 0.16f;
	static final float FIN_CUT = FIN_SUCK + 0.1f;
	/** How far out it works in the land (the chunks forceloaded for it). */
	static final double SC_SWEEP = 150.0;

	/** What the finale cuts (`stopsound`): the storm's beds and every bolt's and flicker's thunder still rolling. */
	static List<String> beds() {
		List<String> v = new ArrayList<>();
		for (String k : new String[] {"buildup", "gusts", "rain", "roar"}) {
			v.add("orbitallaser:supercell." + k);
		}
		Object[][] kinds = {{"crack", 6}, {"crack_mid", 5}, {"crack_far", 5}, {"rumble", 5}};
		for (Object[] kn : kinds) {
			for (int k = 1; k <= (Integer) kn[1]; k++) {
				v.add("orbitallaser:supercell." + kn[0] + k);
			}
		}
		return v;
	}

	/** How much of the finale is heard as the far one, `dist` blocks off: none within 250, all of it past 800. */
	static float far(double dist) {
		double u = RustMath.clamp((dist - 250.0) / 550.0, 0.0, 1.0);
		return (float) (u * u * (3.0 - 2.0 * u));
	}

	/** The finale's crack reaching the player at `t`, `fo` as hard: a violent hit, kicked again and again, then a heavy shudder. */
	static void jolt(Plan p, float t, float fo) {
		p.shake(t, fo, 2.2f);
		for (int n = 0; n < 16; n++) {
			float u = n / 16.0f;
			p.shake(t + 0.05f + 0.085f * n, (1.0f - 0.35f * u) * fo, 0.22f);
		}
		p.shake(t + 0.35f, 0.75f * fo, 7.5f);
		float ts = t + 1.5f;
		while (ts < t + 7.5f) {
			float u = (ts - t - 1.5f) / 6.0f;
			p.shake(ts, (0.7f * (float) StrictMath.pow(1.0f - u, 1.3f) + 0.1f) * fo, 0.3f);
			ts += 0.12f + 0.1f * u;
		}
	}

	/** The ground the world has answered, by column (the Rust keeps one map of every answer: ground.rs). */
	private static final class Ground {
		private final Map<Long, Integer> at = new HashMap<>();
		private final List<Integer> tags = new ArrayList<>();
		private final List<int[]> columns = new ArrayList<>();

		void ask(int tag, int[] xz) {
			tags.add(tag);
			columns.add(xz);
		}

		/** Take in the answers that have come, oldest first. */
		void refresh(IntFunction<int[]> groundOf) {
			for (int i = 0; i < tags.size();) {
				int[] g = groundOf.apply(tags.get(i));
				if (g == null) {
					i++;
					continue;
				}
				int[] xz = columns.get(i);
				for (int k = 0; k < g.length && 2 * k + 1 < xz.length; k++) {
					at.put(RustMath.key(xz[2 * k], xz[2 * k + 1]), g[k]);
				}
				tags.remove(i);
				columns.remove(i);
			}
		}
	}

	/** The columns whose ground the pass needs: under each bolt and along each funnel's track (and the middle). */
	static int[] columnsOf(int seed, double[] me, int bx, int bz) {
		List<int[]> out = new ArrayList<>();
		out.add(new int[] {bx, bz});
		for (Bolt b : ScGeo.bolts(seed, me)) {
			out.add(col(bx, bz, b.x(), b.z()));
		}
		for (Funnel f : ScGeo.funnels(seed)) {
			for (double[] p : f.path) {
				for (int[] d : ScVortex.VX_PROBE) {
					out.add(col(bx, bz, p[0] + d[0], p[1] + d[1]));
				}
			}
		}
		int[] xz = new int[2 * out.size()];
		for (int i = 0; i < out.size(); i++) {
			xz[2 * i] = out.get(i)[0];
			xz[2 * i + 1] = out.get(i)[1];
		}
		return xz;
	}

	private static int[] col(int bx, int bz, double x, double z) {
		return new int[] {(int) Math.floor(bx + 0.5 + x), (int) Math.floor(bz + 0.5 + z)};
	}

	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, double px, double py, double pz, boolean terrain,
			String dim, float seed, double[] me) {
		return plan(laser, bx, by, bz, terrain, seed, me, Columns::newTag, Columns::ground);
	}

	/** As `plan`, with where the query tags come from and where the surveys' answers are read (the tests give their own). */
	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, boolean terrain, float shaderSeed, double[] me,
			IntSupplier newTag, IntFunction<int[]> groundOf) {
		long rseed = (long) bx * 73_856_093L ^ (long) bz * 19_349_663L ^ (long) by;
		Plan p = new Plan(laser, new Rng(rseed), bx, by, bz);
		final int s = RustMath.u32(shaderSeed);
		double cx = bx + 0.5, cz = bz + 0.5;
		double gy = by + 1.0;
		final double[] mer = {me[0] - cx, me[2] - cz};
		float len = laser.length();
		final Ground ground = new Ground();
		ScVortex.Dy groundDy = (x, z) -> {
			int ix = (int) Math.floor(bx + 0.5 + x), iz = (int) Math.floor(bz + 0.5 + z);
			Integer g = ground.at.get(RustMath.key(ix, iz));
			return g == null || g == Integer.MIN_VALUE ? null : Double.valueOf((double) (g - by - 1));
		};

		// ---- the pass's table, and the ground under the bolts and the funnels asked of the world, put in when answered
		// (and again a little later, for land that loads as it goes) ----
		p.later(0.05f, q -> q.act(0.05f, new Plan.Table(ScGeo.table(s, mer, (x, z) -> null))));
		float[][] asks = {{0.1f, 1.0f}, {5.0f, 6.5f}, {12.0f, 13.5f}};
		for (float[] ap : asks) {
			final float ask = ap[0], put = ap[1];
			int tag = newTag.getAsInt();
			p.later(ask, q -> {
				int[] xz = columnsOf(s, mer, q.bx, q.bz);
				ground.ask(tag, xz);
				q.act(ask, new Plan.Survey(tag, xz));
			});
			p.later(put, q -> {
				ground.refresh(groundOf);
				q.act(put, new Plan.Words(0, ScGeo.table(s, mer, groundDy)));
			});
		}

		// ---- the build-up: the sky darkening, the wind, thunder far off ----
		p.csound(0.0f, "buildup", 10.0f, 1.0f);
		float[] gustAt = {4.5f, 15.0f, 25.0f}, gustVol = {5.0f, 5.5f, 5.0f};
		for (int i = 0; i < 3; i++) {
			p.csound(gustAt[i], "gusts", gustVol[i], 1.0f);
		}
		float[] rainAt = {4.0f, 13.0f, 22.0f}, rainVol = {4.5f, 6.0f, 6.0f};
		for (int i = 0; i < 3; i++) {
			p.csound(rainAt[i], "rain", rainVol[i], 1.0f);
		}

		// ---- the bolts ----
		List<Bolt> bolts = ScGeo.bolts(s, mer);
		for (Bolt b : bolts) {
			int x = (int) Math.floor(cx + b.x()), z = (int) Math.floor(cz + b.z());
			if (terrain) {
				p.at(b.t(), "execute positioned " + x + " 0 " + z + " positioned over motion_blocking as @e[type=!minecraft:player,distance=..3.5] run damage @s 5 minecraft:lightning_bolt");
			}
			p.at(b.t() + 0.6f, "execute positioned " + x + " 0 " + z + " positioned over motion_blocking_no_leaves run particle minecraft:large_smoke ~0.5 ~0.5 ~0.5 1 0.6 1 0.02 14 force");
			if (terrain) {
				float t = b.t();
				p.later(t - 0.4f, q -> {
					Blocks e = new Blocks();
					double rp = 1.4 + 1.2 * q.rng.next();
					double rc = 3.5 + 2.0 * q.rng.next();
					Rng rng = new Rng(((long) x << 32) ^ (z & 0xFFFFFFFFL) ^ (s & 0xFFFFFFFFL));
					ScLand.pit(e, rng, x, z, rp, rc, s);
					// (its foot and a few blocks round it set alight, as a vanilla bolt's, and left burning)
					for (int k = 0; k < 4; k++) {
						int dx, dz;
						if (k == 0) {
							dx = 0;
							dz = 0;
						} else {
							dx = (int) (rng.next() * 3.0) - 1;
							dz = (int) (rng.next() * 3.0) - 1;
						}
						e.put(x + dx, z + dz, 0, 0, "minecraft:fire", "minecraft:air", true);
					}
					q.act(t + 0.1f, new Plan.Edit(e));
				});
			}
		}
		// (their thunder, in the order it reaches the player; the run-in's in the finale's own sound, its cracks in time with
		// them (`FIN_RUN`), none of the waves' heard over them)
		double[] ctr = {cx, gy, cz};
		double[] ld = SoundMath.soundFrom(ctr, me);
		float late = (float) ld[0];
		double dist = ld[1];
		float arrive = SC_FINALE + 0.05f + late;
		int waves = 0;
		while (waves < bolts.size() && bolts.get(waves).t() < SC_STORM1) {
			waves++;
		}
		List<Heard> heard = ScThunder.thunder(s, bolts.subList(0, waves), me, ctr, arrive - FIN_PRE + 0.1f, arrive + 3.0f);
		for (Heard h : heard) {
			p.csound(h.at(), h.event(), 10.0f * h.volume(), h.pitch());
			if (h.d() < 120.0) {
				p.shake(h.at(), (float) (0.25 * (1.0 - h.d() / 120.0)) + 0.05f, 0.5f);
			}
		}

		// ---- the flickers in the cloud: thunder far off for about half of them, under the bolts' ----
		Takes takes = new Takes();
		float[][] flick = ScGeo.flickers(s);
		for (int i = 0; i < flick.length; i++) {
			float[] k = flick[i];
			if (i % 2 == 0) {
				double[] fl = SoundMath.soundFrom(new double[] {cx + k[1], gy + 100.0, cz + k[2]}, me);
				float at = k[0] + (float) fl[0];
				double d = fl[1];
				boolean near = false;
				for (Heard h : heard) {
					if (Math.abs(h.at() - at) < 0.4f) {
						near = true;
						break;
					}
				}
				if ((at > arrive - FIN_PRE - 4.0f && at < arrive + 3.0f) || near) {
					continue;
				}
				float v = (float) Math.min(StrictMath.pow(10.0, (ScThunder.thunderDb(d) - 6.0 - ScThunder.RUMBLE_DB) / 20.0), 0.9);
				int take = takes.pick("rumble", 5, mh(i, s, 0xd3));
				p.csound(at, "rumble" + take, 10.0f * v, 0.9f + 0.2f * (float) mh(i, s, 0xd0));
			}
		}

		// ---- the funnels: their roar where they are, and with the terrain on, their tracks scoured ----
		List<Funnel> funnels = ScGeo.funnels(s);
		for (int k = 0; k < funnels.size(); k++) {
			final Funnel f = funnels.get(k);
			final int kk = k;
			p.later((float) f.t0 - 0.5f, q -> {
				ground.refresh(groundOf);
				double[] track = ScVortex.groundTrack(f.path, groundDy);
				ScVortex.roar(q, f, "orbitallaser:supercell.roar", ctr, track);
			});
			if (terrain) {
				Set<Long> seen = new HashSet<>();
				int per = 8;
				for (int k0 = 0; k0 < f.path.length; k0 += per) {
					final int k00 = k0;
					float t = (float) (f.t0 + k0 * ScVortex.VX_DT) - 0.6f;
					p.later(t, q -> ScVortex.scour(q, f, k00, k00 + per, q.bx, q.bz, s ^ (kk * 977), seen));
				}
			}
		}

		// ---- the finale: the bolts collapsing into one colossal strike on the target, a shockwave and a jolt ----
		final float tf = SC_FINALE;
		float far = far(dist);
		if (far < 1.0f) {
			p.csound(arrive - FIN_PRE, "finale", 10.0f * (float) Math.sqrt(1.0f - far), 1.0f);
		}
		if (far > 0.0f) {
			p.csound(arrive - FIN_PRE, "finale_far", 10.0f * (float) Math.sqrt(far) * (float) Math.min(1.25 / (1.0 + dist / 2000.0), 1.0), 1.0f);
		}
		for (String e : beds()) {
			p.at(arrive - FIN_CUT, "stopsound @s * " + e);
		}
		p.csound(arrive + 0.9f, "after", 5.5f, 1.0f);
		float fo = (float) RustMath.clamp(2.0 / (1.0 + dist / 400.0), 0.3, 1.0);
		float tq = SC_CONV + late;
		while (tq < arrive - FIN_SUCK) {
			float u = (tq - SC_CONV - late) / (arrive - SC_CONV - late);
			p.shake(tq, (0.05f + 0.25f * u * u) * fo, Math.min(0.3f, arrive - FIN_SUCK + 0.05f - tq));
			tq += 0.25f;
		}
		jolt(p, arrive, fo);
		p.act(arrive, new Plan.Shove(cx, gy, cz, 0.7f, 0.5f, 450.0f));
		String sx = fmt(cx, 1), sz = fmt(cz, 1);
		p.at(tf + 0.1f, "particle minecraft:explosion_emitter " + sx + " " + fmt(gy + 1.0, 1) + " " + sz + " 12 3 12 0 14 force");
		p.at(tf + 0.15f, "particle minecraft:large_smoke " + sx + " " + fmt(gy + 2.0, 1) + " " + sz + " 20 4 20 0.08 500 force");
		p.at(tf + 0.2f, "particle minecraft:block{block_state:\"minecraft:blackstone\"} " + sx + " " + fmt(gy + 2.0, 1) + " " + sz + " 18 3 18 1.4 900 force");
		p.at(tf + 0.3f, "particle minecraft:electric_spark " + sx + " " + fmt(gy + 2.0, 1) + " " + sz + " 25 4 25 0.6 600 force");
		for (float k : new float[] {0.15f, 1.5f, 4.0f}) {
			p.at(tf + k, "execute positioned " + sx + " " + Plan.num(gy) + " " + sz + " run kill @e[type=!minecraft:player,type=!minecraft:falling_block,distance=.."
					+ ScLand.FC_KILL + "]");
		}
		if (terrain) {
			// (its land worked out well ahead, a band a stage, going in with the front from the middle out)
			@SuppressWarnings("unchecked")
			Map<Long, Integer>[] veins = new Map[1];
			p.later(tf - 8.0f, q -> veins[0] = ScLand.fcVeins(s));
			for (int k = 0; k < ScLand.FC_BANDS; k++) {
				final int kb = k;
				p.later(tf - 7.8f + 0.1f * (float) k, q -> ScLand.fcBand(q, kb, tf, s, veins[0] == null ? new HashMap<>() : veins[0]));
			}
			p.later(tf - 0.5f, q -> ScLand.fcThrown(q, tf, s));
		}

		// ---- the storm dies away ----
		if (terrain) {
			List<int[]> load = RustMath.pkLoadRows(cx, cz, 0.0, SC_SWEEP + 4.0);
			for (int[] r : load) {
				p.at(0.0f, "forceload add " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]);
			}
			for (int[] r : load) {
				p.act(len - 0.5f, new Plan.Spare("forceload remove " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]));
			}
		}
		p.ev.sort((a, b) -> Float.compare(a.t(), b.t()));
		return p.ev;
	}
}
