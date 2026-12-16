package dev.orbital.crystalbloom;

import static dev.orbital.crystalbloom.CbGeo.BLAST;
import static dev.orbital.crystalbloom.CbGeo.BLOOM0;
import static dev.orbital.crystalbloom.CbGeo.BOWL;
import static dev.orbital.crystalbloom.CbGeo.CRACKS;
import static dev.orbital.crystalbloom.CbGeo.DET;
import static dev.orbital.crystalbloom.CbGeo.LAND_SCALE;
import static dev.orbital.crystalbloom.CbGeo.LOAD;
import static dev.orbital.crystalbloom.CbGeo.N;
import static dev.orbital.crystalbloom.CbGeo.PUNCH0;
import static dev.orbital.crystalbloom.CbGeo.SLACK;
import static dev.orbital.crystalbloom.CbGeo.digT;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * Everything inside `if terrain { ... }` of crystal.rs's `crystalbloom_plan`: the forceloads, the spires breaking the ground, the
 * crater and the land blown clear round it with the stumps, the fissures, the pieces the spires broke into (their ground asked of
 * the world a few stages before each is rested on it and built) and the frost and the shards.
 */
final class CbLandPlan {
	private CbLandPlan() {}

	/** When the ground under the landed pieces starts to be asked about (once every spire has broken the ground), and how many stages before each pair is rested. */
	static final float SURVEY = 13.2f;
	static final int LAG = 6;
	/** When the ground under the pieces clear of the spires' holes starts to be asked about. */
	static final float SURVEY0 = 0.6f;
	/** The most columns one stage asks about. */
	static final int ASK_MAX = 6000;

	/** What a stage asks the ground under: a piece pair (their numbers and the query's tag), or a stump and the crystals round it. */
	private record Ask(List<Integer> pieces, int tag, List<int[]> boxes, int za, int zb) {}

	private record Build(List<Integer> pieces, int tag) {}

	/** A stage a tick apart until the first spires break the ground, then two, none while most of them break it. */
	private static float next(float t) {
		if (t < PUNCH0 - 0.6f) {
			return t + 0.05f;
		}
		float u = t + 0.1f;
		if (u >= BLOOM0 - 0.4f && u < SURVEY) {
			return SURVEY;
		}
		return t + 0.1f;
	}

	static void schedule(Plan p, Laser laser, double[] point, String dim, float shaderSeed) {
		int floorY = bedrockTop(dim), sky = skyTop(dim);
		int s = RustMath.u32(shaderSeed);
		CbGround ground = new CbGround();
		// the chunks it works in kept loaded from the start until every change is made (a row of chunks a forceload)
		List<int[]> load = RustMath.pkLoadRows(point[0], point[2], 0.0, LOAD);
		for (int[] r : load) {
			p.at(0.0f, "forceload add " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]);
		}
		for (int[] r : load) {
			p.act(laser.length() - 1.0f, new Plan.Spare("forceload remove " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]));
		}
		// each spire breaking the ground: a hole round it and the earth heaped up round that
		for (int i = 0; i < N; i++) {
			double[] pl = CbGeo.place(i, shaderSeed);
			double[] f = CbGeo.form(i, shaderSeed, pl);
			p.later((float) pl[2] - 0.3f, q -> CbDig.punch(q, point, pl, f, s));
		}
		// the crater, the land blown clear round it and the stumps, a few chunk columns a stage, nearest first
		List<double[]> cells = RustMath.pkCells(point[0], point[2], BLAST * 1.1 + 4.0);
		float last = 0.0f;
		for (double[] c : cells) {
			float t = Math.min(Math.max(digT(c[2]), last + 0.01f), digT(c[2] + SLACK));
			last = t;
			c[2] = (double) t;
		}
		// (worked out well ahead, while they resonate)
		List<CbSolid> stumps = new ArrayList<>();
		List<List<CbSolid>> groups = new ArrayList<>();
		for (int i = 0; i < N; i++) {
			CbSolid st = CbSolid.stump(i, shaderSeed, point);
			if (st != null) {
				List<CbSolid> g = CbSolid.cluster(i, shaderSeed, point, st);
				g.add(st);
				stumps.addAll(g);
				groups.add(g);
			}
		}
		for (int k = 0; k < cells.size(); k += 3) {
			List<double[]> group = new ArrayList<>(cells.subList(k, Math.min(k + 3, cells.size())));
			float t0 = (float) group.get(0)[2];
			p.later(t0 - 2.6f, q -> {
				for (double[] c : group) {
					CbDig.digCell(q, point, (int) c[0], (int) c[1], (float) c[2], floorY, sky, shaderSeed, stumps, ground);
				}
			});
		}
		// the fissures, each worked out well before it opens (while they resonate, with the crater's stages)
		for (int i = 0; i < CRACKS; i++) {
			int ii = i;
			double len = CbGeo.crack(i, shaderSeed)[1];
			p.later(DET - 2.6f + i * 0.05f, q -> CbDig.fissure(q, point, ii, shaderSeed, BOWL * 0.85, len));
		}
		// the pieces the spires broke into, built where they came down, on the ground as it lies there
		List<CbChunk> chunks = CbChunk.chunks(shaderSeed);
		List<Integer> order = new ArrayList<>();
		for (int i = 0; i < chunks.size(); i++) {
			order.add(i);
		}
		order.sort((a, b) -> Double.compare(chunks.get(a).tl, chunks.get(b).tl));
		double[][] holes = new double[N][];
		for (int i = 0; i < N; i++) {
			double[] pl = CbGeo.place(i, shaderSeed);
			holes[i] = new double[] {pl[0], pl[1], CbGeo.form(i, shaderSeed, pl)[0] * 1.15 + 1.0 + 6.0};
		}
		List<Integer> early = new ArrayList<>(), late = new ArrayList<>();
		for (int n : order) {
			CbChunk c = chunks.get(n);
			double[] xz = c.land();
			double reach = (0.62 * c.len + 1.1 * c.wid + 2.0) * LAND_SCALE + 6.0;
			boolean clear = true;
			for (double[] h : holes) {
				double dx = xz[0] - h[0], dz = xz[1] - h[1], rr = reach + h[2];
				if (!(dx * dx + dz * dz > rr * rr)) {
					clear = false;
					break;
				}
			}
			(clear ? early : late).add(n);
		}
		CbRest.Land land = new CbRest.Land(p.by, floorY, s, ground);
		List<Float> times = new ArrayList<>();
		List<Ask> items = new ArrayList<>();
		float t = SURVEY0;
		// (two pieces a stage)
		for (int k = 0; k < early.size(); k += 2) {
			items.add(new Ask(new ArrayList<>(early.subList(k, Math.min(k + 2, early.size()))), Columns.newTag(), null, 0, 0));
			times.add(t);
			t = next(t);
		}
		t = Math.max(t, SURVEY);
		for (int k = 0; k < late.size(); k += 2) {
			items.add(new Ask(new ArrayList<>(late.subList(k, Math.min(k + 2, late.size()))), Columns.newTag(), null, 0, 0));
			times.add(t);
			t = next(t);
		}
		for (List<CbSolid> g : groups) {
			// (a stump's ground a few rows of its boxes at a time, a few thousand columns a stage, worked out then)
			List<int[]> boxes = CbRest.stumpBoxes(g);
			int z0 = Integer.MAX_VALUE, z1 = Integer.MIN_VALUE, x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE;
			for (int[] b : boxes) {
				z0 = Math.min(z0, b[1]);
				z1 = Math.max(z1, b[3]);
				x0 = Math.min(x0, b[0]);
				x1 = Math.max(x1, b[2]);
			}
			if (boxes.isEmpty()) {
				z0 = 0;
				z1 = -1;
				x0 = 0;
				x1 = -1;
			}
			int rows = Math.max(ASK_MAX / Math.max(x1 - x0 + 1, 1), 1);
			int z = z0;
			while (z <= z1) {
				items.add(new Ask(null, 0, boxes, z, Math.min(z + rows - 1, z1)));
				times.add(t);
				t = next(t);
				z += rows;
			}
		}
		// (stage k asks about item k and rests the piece of item k - LAG, on item k's tick)
		int nItems = items.size();
		List<Build> builds = new ArrayList<>();
		for (Ask a : items) {
			builds.add(a.pieces() != null ? new Build(a.pieces(), a.tag()) : null);
		}
		for (int k = 0; k < nItems + LAG; k++) {
			float at = k < nItems ? times.get(k) : times.get(nItems - 1) + (k - nItems + 1) * 0.05f;
			Ask ask = k < nItems ? items.get(k) : null;
			Build build = k >= LAG ? builds.get(k - LAG) : null;
			if (k >= LAG) {
				builds.set(k - LAG, null);
			}
			if (ask == null && build == null) {
				continue;
			}
			// (before SURVEY in turn with the rest: there is time; after it ahead of them, so the last are in long before they are thrown)
			Build bd = build;
			Ask as = ask;
			java.util.function.Consumer<Plan> job = q -> {
				ground.refresh();
				if (as != null && as.pieces() != null) {
					int[] xz = footprints(point, chunks, as.pieces());
					ground.survey(q, at, as.tag(), xz);
				} else if (as != null) {
					ground.survey(q, at, Columns.newTag(), CbRest.boxColumns(as.boxes(), as.za(), as.zb()));
				}
				if (bd != null) {
					for (int n : bd.pieces()) {
						CbLanded.landPiece(q, at, point, chunks.get(n), n, shaderSeed, bd.tag(), land, 10, 1, ground);
					}
				}
			};
			if (at < SURVEY) {
				p.later(at, job);
			} else {
				p.later(Math.min(at, DET - 0.5f), job);
			}
		}
		// the land frosted with crystal and strewn with shards, a ring at a time from the middle out
		for (int part = 0; part < 12; part++) {
			float tt = DET + 2.8f + part * 0.25f;
			int pt = part;
			p.later(tt - 1.2f, q -> CbDig.strew(q, point, s, pt, tt));
		}
	}

	/** The columns the pieces `ns` may come to rest over (each piece's footprint, one after another). */
	private static int[] footprints(double[] point, List<CbChunk> chunks, List<Integer> ns) {
		int[][] each = new int[ns.size()][];
		int len = 0;
		for (int i = 0; i < each.length; i++) {
			each[i] = CbRest.footprint(point, chunks.get(ns.get(i)));
			len += each[i].length;
		}
		int[] out = new int[len];
		int at = 0;
		for (int[] e : each) {
			System.arraycopy(e, 0, out, at, e.length);
			at += e.length;
		}
		return out;
	}

	/** The top of the bedrock floor in a dimension. */
	static int bedrockTop(String dim) {
		return dev.orbital.world.Heights.floor(dim); // (the level's own, noted as it fired; vanilla's as before)
	}

	/** The highest block a strike clears up to: the build limit, under the Nether's bedrock roof. */
	static int skyTop(String dim) {
		return dev.orbital.world.Heights.sky(dim); // (the level's own, noted as it fired; vanilla's as before)
	}
}
