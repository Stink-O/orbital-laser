package dev.orbital.tsunami;

import static dev.orbital.util.RustMath.smooth;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import java.util.TreeMap;
import dev.orbital.util.RustMath;

/**
 * The Tsunami's plan (tsunami.rs's `tsunami_plan`): a wave of dark, debris-laden water 320 blocks high and over five
 * kilometres wide rises on the horizon beyond the target, crosses the land at about 100 blocks a second, sweeps the target away,
 * washes over the player and drains off, leaving mud, gravel and wreckage. The pass (tsunami.fsh) draws the wave from a model
 * (`TsGeo`) and the table this plan sends; what this plan does itself is the sounds, the camera's shakes and the land's work
 * (`TsLand`: read in the order the front reaches it, then swept, scoured and strewn). What the wave does to the player (the
 * carry) is `TsSurge`'s, played on the firer by `TsCarrier`.
 */
public final class TsPlan {
	private TsPlan() {}

	/** How far across (half) the land's work reaches, how far upstream of the target and how far it is let fade. */
	static final double TS_HALF = 345.0;
	static final double TS_UP = 300.0;

	/** How strongly the wave's work reaches (s, u): the share of its columns changed, 1 in the middle, fading out at its flanks and at both ends. */
	static double mask(TsGeo geo, double s, double u) {
		double lat = 1.0 - smooth(255.0, TS_HALF, Math.abs(u));
		double along = smooth(-TS_UP, -TS_UP + 130.0, s) * (1.0 - smooth(geo.send - 50.0, geo.send + 20.0, s));
		return lat * along;
	}

	/** A chunk of the swath, and when the front reaches its middle. */
	record Chunk(int cx, int cz, double arr) {}

	/** The chunks the work covers (every chunk whose middle is within reach with a chunk's margin), in the order the front reaches them. */
	static List<Chunk> swathChunks(TsGeo geo) {
		double tx = geo.t[0], tz = geo.t[2];
		double reach = TS_UP + geo.send + TS_HALF + 40.0;
		int c0 = (int) Math.floor((tx - reach) / 16.0), c1 = (int) Math.ceil((tx + reach) / 16.0);
		int r0 = (int) Math.floor((tz - reach) / 16.0), r1 = (int) Math.ceil((tz + reach) / 16.0);
		List<Chunk> out = new ArrayList<>();
		for (int cz = r0; cz <= r1; cz++) {
			for (int cx = c0; cx <= c1; cx++) {
				double x = (double) (cx * 16) + 8.0, z = (double) (cz * 16) + 8.0;
				double s = geo.sOf(x, z), u = geo.uOf(x, z);
				if (Math.abs(u) > TS_HALF + 14.0 || s < -TS_UP - 14.0 || s > geo.send + 14.0) {
					continue;
				}
				out.add(new Chunk(cx, cz, geo.arr(s, u)));
			}
		}
		TsUtil.Meter.spend(200L * out.size());
		out.sort((a, b) -> Double.compare(a.arr(), b.arr()));
		return out;
	}

	/** The forceloads that keep those chunks loaded (a row of chunks a forceload, at most 256 chunks each). */
	static List<int[]> loadRows(List<Chunk> chunks) {
		TreeMap<Integer, List<Integer>> rows = new TreeMap<>();
		for (Chunk c : chunks) {
			rows.computeIfAbsent(c.cz(), k -> new ArrayList<>()).add(c.cx());
		}
		List<int[]> out = new ArrayList<>();
		for (var e : rows.entrySet()) {
			int cz = e.getKey();
			List<Integer> xs = e.getValue();
			xs.sort(null);
			int start = xs.get(0);
			for (int k = 1; k <= xs.size(); k++) {
				if (k == xs.size() || xs.get(k) != xs.get(k - 1) + 1 || xs.get(k) - start >= 15) {
					out.add(new int[] {start * 16, cz * 16, xs.get(k - 1) * 16 + 15, cz * 16 + 15});
					if (k < xs.size()) {
						start = xs.get(k);
					}
				}
			}
		}
		return out;
	}

	public static List<Plan.Ev> plan(Laser laser, int bx, int by, int bz, double px, double py, double pz, boolean terrain, String dim,
			float shaderSeed, double[] me) {
		long seed = (long) bx * 73_856_093L ^ (long) bz * 19_349_663L ^ (long) by;
		Plan p = new Plan(laser, new Rng(seed), bx, by, bz);
		int s = RustMath.u32(shaderSeed);
		TsGeo geo = new TsGeo(bx, by, bz, new double[] {px, py, pz}, me, shaderSeed);
		double dp = geo.dp;
		float len = laser.length();

		// ---- the pass's table (what it reads: none yet but the terrain flag) ----
		p.later(0.04f, q -> q.act(0.05f, new Plan.Table(TsTable.words(terrain))));

		// ---- when it reaches the target and the player, the water over their head ----
		double tT = geo.arr(0.0, 0.0);
		TsGeo.AtPlayer ap = geo.atPlayer(me[1]);
		double tp = ap.immersed().isPresent() ? ap.immersed().getAsDouble() : ap.arrives();

		// ---- the sounds (ts_sounds.rs) ----
		TsSounds.sounds(p, geo, me, s, tT, tp, ap.immersed().isPresent());

		// ---- the camera: the ground trembling as it comes, the blow at the target, the hard hit as it reaches the player,
		// then what is left of the surge shaking them until it drains ----
		float fo = Plan.falloff(Math.max(dp - 100.0, 0.0));
		double t = 1.1;
		while (t < tp - 0.2) {
			double k = smooth(1.0, tp, t);
			p.shake((float) t, (float) (0.025 + 0.11 * k) * Math.max(fo, 0.4f), 0.5f);
			t += 0.35;
		}
		p.shake((float) (tT + dp / 343.0), 0.55f * Math.max(fo, 0.3f), 3.0f);
		if (ap.immersed().isPresent()) {
			p.shake((float) tp, 0.95f, 2.4f);
			double t2 = tp + 0.8;
			while (t2 < tp + 17.0) {
				double k = 1.0 - smooth(tp + 2.0, tp + 17.0, t2);
				p.shake((float) t2, (float) (0.1 + 0.4 * k), 0.6f);
				t2 += 0.45;
			}
		}

		// ---- the land: forceloaded and read in the order the front reaches it, then swept, scoured and strewn ----
		if (terrain) {
			List<Chunk> chunks = swathChunks(geo);
			List<int[]> load = loadRows(chunks);
			for (int[] r : load) {
				p.at(0.0f, "forceload add " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]);
			}
			for (int[] r : load) {
				p.act(len - 0.5f, new Plan.Spare("forceload remove " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]));
			}
			int parts = (chunks.size() + TsLand.TS_PART - 1) / TsLand.TS_PART;
			int[] tags = new int[parts];
			for (int i = 0; i < parts; i++) {
				tags[i] = Columns.newTag();
			}
			TsLand work = new TsLand(geo, chunks, tags, s, by + 1);
			p.later(0.1f, q -> TsLand.work(q, work, 0.1));
		}
		p.ev.sort((a, b) -> Float.compare(a.t(), b.t()));
		return p.ev;
	}

	/** The wave over the player's place: when its front reaches them and when it closes over their head. */
	static OptionalDouble immersed(TsGeo geo, double feetY) {
		return geo.atPlayer(feetY).immersed();
	}
}
