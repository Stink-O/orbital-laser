package dev.orbital.naughtylist;

import dev.orbital.Blocks;
import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.land.Chain;
import dev.orbital.land.Land;
import dev.orbital.land.LandRead;
import dev.orbital.land.Wave;
import dev.orbital.nuke.NkBlastFlash;
import dev.orbital.nuke.NkLand;
import dev.orbital.nuke.NkLandShape;
import dev.orbital.nuke.NkWave;
import dev.orbital.util.RustMath;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.List;

/**
 * Everything the strike does to the land, one chain of stages a tick each: the land read; the snowflake's cuts and the thrown
 * presents' craters worked out a couple of seconds ahead, in the order they strike, each on the land as the one before leaves it; where
 * the big debris will rest; the last present's blast from the middle out; the rubble, the black tree, the debris, the star; the snow and
 * the lights in the trees. Its parts are NlGround (the land so far), NlDig, NlFlake, NlCraters, NlBlast, NlRest, NlTree, NlSnow.
 */
public final class NlLand {
	private NlLand() {}

	/** How far ahead of its moment a cut or a crater is worked out, and how late it may wait for its land to load. */
	private static final float AHEAD = 2.5f, WAIT = 0.15f;
	/** The land's changes stop waiting for columns the world has not loaded this long after the blast. */
	private static final float LAND_BY = NlClock.HIT + 8;

	public static void schedule(Plan p, Laser laser, NlGeo geo) {
		List<int[]> load = new ArrayList<>(RustMath.pkLoadRows(p.bx + 0.5, p.bz + 0.5, 0.0, NkLand.READ + 4.0));
		if (Math.hypot(geo.me[0], geo.me[2]) + NlGround.Patch.READ > NlGround.READ) {
			load.addAll(RustMath.pkLoadRows(p.bx + geo.me[0], p.bz + geo.me[2], 0.0, NlGround.Patch.READ + 4.0));
		}
		for (int[] r : load) {
			p.at(0.0f, "forceload add " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]);
		}
		for (int[] r : load) {
			p.act(laser.length() - 1.0f, new Plan.Spare("forceload remove " + r[0] + " " + r[1] + " " + r[2] + " " + r[3]));
		}
		// (its state made on a stage of its own, not as it fires: some megabytes)
		p.later(0.15f, q -> {
			Work w = new Work(q, geo);
			q.later(0.2f, q2 -> work(q2, w, 0.2f));
		});
	}

	private static void work(Plan q, Work w, float now) {
		if (w.stage(q, now) && now < NlClock.LEN - 1.5f) {
			float next = now + 0.05f;
			q.later(next, q2 -> work(q2, w, next));
		}
	}

	/** Where the star's middle comes to rest {x, y, z}, from the target's middle at its ground, world axes. */
	public static double[] star(NlGeo geo) {
		return NlTree.star(geo);
	}

	/** One job: what it is, when it is due (NaN: once the ones before are done), how far out it needs the land, what it costs. */
	record Job(String what, float due, double reach, double cost, Run run) {}

	interface Run {
		/** Does it; how many times its reckoning it really cost. */
		double go(Plan q);
	}

	static final class Work extends Chain<Job> {
		/** Each stage does about this much (columns' worth of work). */
		static final double BUDGET = 3000;
		final NlGround g;
		final NlDig dig;
		final NlBlast blast;
		final NlRest rest;
		final LandRead read, patch;
		final int[] ftags = new int[NkBlastFlash.PARTS];
		int fasked, ftaken;
		private float now;
		private List<NlTree.Vox> tree;

		Work(Plan p, NlGeo geo) {
			g = new NlGround(p.bx, p.by, p.bz, geo.me);
			dig = new NlDig(g, geo.seed);
			blast = new NlBlast(g, dig, geo);
			rest = new NlRest(g, geo);
			read = new LandRead(g.land, 4.0f, "naughty list");
			patch = g.patch == null ? null : new LandRead(g.patch, 4.0f, "naughty list, round the player");
			for (int i = 0; i < ftags.length; i++) {
				ftags[i] = Columns.newTag();
			}
			plan(geo);
		}

		private void plan(NlGeo geo) {
			int seed = geo.seed;
			// ---- what strikes before the last present, in the order it strikes ----
			List<Job> pre = new ArrayList<>();
			for (NlBeams.Cut c : NlBeams.cuts(geo)) {
				g.strike(c.ax(), c.az(), c.bx(), c.bz(), c.width() * 1.25 + 9, c.t0(), c.t1());
			}
			for (int i = 0; i < NlClock.THROWS.length; i++) {
				double[] at = geo.lands(i);
				float t = NlClock.THROWS[i][1];
				g.strike(at[0], at[1], at[0], at[1], i == NlClock.DUD ? 5 : NlCraters.FLAT * NlClock.THROWS[i][4] * 1.2 + 2, t, t + 0.12f);
			}
			// (the black tree grown meanwhile, a step a stage)
			NlTree.Growth grown = new NlTree.Growth(geo);
			tree = grown.out;
			for (int i = 0; i < grown.steps.size(); i++) {
				Runnable step = grown.steps.get(i);
				pre.add(new Job("tree", 4.5f + 0.05f * i, 0, BUDGET, q -> {
					step.run();
					return 1;
				}));
			}
			for (NlFlake.Part f : NlFlake.parts(geo)) {
				double far = Math.max(Math.hypot(f.cut().ax(), f.cut().az()), Math.hypot(f.cut().bx(), f.cut().bz()));
				pre.add(new Job("cut", f.due(), far + 16, (f.q1() - f.q0()) * (f.cut().width() * 2.5 + 29) * 1.1, q -> {
					NlFlake.part(q, g, dig, f, seed);
					return 1;
				}));
			}
			for (int i = 0; i < NlClock.THROWS.length; i++) {
				if (i == NlClock.DUD) {
					pre.add(new Job("dud", NlClock.THROWS[i][1], 0, 400, q -> {
						NlRest.dud(q, g, dig, geo);
						return 1;
					}));
					continue;
				}
				for (NlCraters.Part c : NlCraters.parts(i)) {
					double[] at = geo.lands(i);
					pre.add(new Job("thrown", NlCraters.due(i), Math.hypot(at[0], at[1]) + 50, c.sec() == null ? 300 : 900, q -> {
						NlCraters.part(q, g, dig, geo, c, seed);
						return 1;
					}));
				}
			}
			pre.sort((a, b) -> Float.compare(a.due, b.due));
			jobs.addAll(pre);
			// ---- the last present ----
			for (int i = 0; i < rest.rest.length; i += 12) {
				int from = i;
				jobs.add(job("rest", 700, q -> {
					rest.settle(blast, from, from + 12);
					return 1;
				}));
			}
			jobs.add(job("send", 50, q -> {
				rest.send(q, now);
				blast.thrown(q);
				return 1;
			}));
			double cr = NlClock.CRATER_R;
			// (the black tree planned as soon as the ground it stands on is, ahead of the rest of the crater)
			boolean planted = false;
			for (Wave.Sector s : Wave.sectors(0, NkLand.READ + 1.0, NkWave.RING, NkWave.ITEM, 150, cr)) {
				double a = Math.min(s.da(), Math.PI * 2) / 2 * (s.r1() * s.r1() - s.r0() * s.r0());
				if (!planted && s.r0() > CLEAR) {
					planted = true;
					jobs.add(job("planted", BUDGET, q -> {
						plant(q, geo);
						return 1;
					}));
				}
				boolean under = !planted;
				jobs.add(job("blast", a * (s.r0() < cr * NkLandShape.RIM ? 1.0 : 0.7), q -> {
					int from = q.ev.size();
					double k = blast.part(q, s);
					for (int i = from; under && i < q.ev.size(); i++) {
						if (q.ev.get(i).act() instanceof Plan.Edit e) {
							digging++;
							e.blocks().made = () -> digging--;
						}
					}
					return k;
				}));
			}
			for (int i = 0; i < 12; i++) {
				jobs.add(job("girders", 900, q -> {
					blast.girders(q, 5);
					return 1;
				}));
			}
			jobs.add(job("rubble", 900, q -> {
				blast.rubble(q);
				return 1;
			}));
			for (int i = 0; i < rest.rest.length; i += 8) {
				int from = i;
				jobs.add(job("debris", 500, q -> {
					for (int k = from; k < Math.min(from + 8, rest.rest.length); k++) {
						rest.lay(q, dig, k);
					}
					return 1;
				}));
			}
			// ---- the snow and the lights. (Nothing past the blast's own reach is burnt, as the Nuke's flash does: some 1700 chunks more to send, all of
			// them ahead of the snow; its read of the far land stays, for the debris and the lights out there.) ----
			for (Wave.Sector s : Wave.sectors(0, NlSnow.REACH, 10, 1200, 400, 1000)) {
				jobs.add(job("snow", 450, q -> {
					NlSnow.part(q, g, s, g.bx + 0.5, g.bz + 0.5, seed);
					return 1;
				}));
			}
			if (g.patch != null) {
				for (int z = -NlGround.Patch.READ; z < NlGround.Patch.READ; z += 8) {
					int from = z;
					jobs.add(job("snow", 450, q -> {
						NlSnow.patch(q, g, from, from + 8, seed);
						return 1;
					}));
				}
			}
			for (int r = 6; r < NlSnow.LIT; r += 18) {
				int from = r;
				jobs.add(job("lights", 1000 + 6 * r, q -> {
					NlSnow.lights(q, g, from, from + 18, seed);
					return 1;
				}));
			}
		}

		private static Job job(String what, double cost, Run r) {
			return new Job(what, Float.NaN, -1, cost, r);
		}

		/** Past this from the middle nothing of the tree stands (its boughs' reach, and a sector's edge). */
		private static final double CLEAR = 46;
		/** How long the tree waits for its ground's edits before it joins the queue behind them. */
		private static final float WAITS = 8;
		/** Edits of the ground under the tree that are not in the world yet. */
		private int digging;

		/** The tree, a chunk at a time from its trunk out (each chunk is changed, and sent, once), all of it inside the smoke; and its star. */
		private void plant(Plan q, NlGeo geo) {
			int y0 = g.by + 1 + NlTree.FLOOR;
			java.util.TreeMap<Double, Blocks> by = new java.util.TreeMap<>();
			java.util.function.BiFunction<Integer, Integer, Blocks> of = (x, z) -> {
				int cx = x >> 4, cz = z >> 4;
				double off = Math.hypot(cx * 16 + 8 - g.bx, cz * 16 + 8 - g.bz) + 1e-4 * (cx & 15) + 1e-6 * (cz & 15);
				return by.computeIfAbsent(off, k -> new Blocks());
			};
			for (NlTree.Vox v : tree) {
				int x = g.bx + v.x(), z = g.bz + v.z();
				of.apply(x, z).run(x, z, y0 + v.y(), y0 + v.y(), v.block());
				g.mark(x, z, NlGround.STANDS);
				Land.Column c = g.at(x, z);
				if (c != null) {
					c.top = Math.max(c.top, y0 + v.y());
				}
			}
			NlSnow.onTree(g, tree, geo.seed, of);
			float t = Math.max(NlClock.TREE, now);
			q.later(t, p -> stand(p, new ArrayList<>(by.values()), t, t));
			Blocks star = new Blocks();
			star.urgent = true;
			star.landing = NlClock.STAR;
			for (NlTree.Vox v : NlTree.starBlocks(geo)) {
				star.run(g.bx + v.x(), g.bz + v.z(), y0 + v.y(), y0 + v.y(), v.block());
			}
			q.act(Math.max(NlClock.STAR, now), new Plan.Edit(star));
		}

		/** The tree's chunks handed over, ahead of whatever else waits, once the ground under it is dug (or it would be dug away again). */
		private void stand(Plan q, List<Blocks> chunks, float t, float from) {
			boolean dug = digging == 0;
			if (!dug && t < from + WAITS) {
				q.later(t + 0.1f, p -> stand(p, chunks, t + 0.1f, from));
				return;
			}
			for (int i = 0; i < chunks.size(); i++) {
				chunks.get(i).urgent = dug;
				q.act(t + 0.05f * i, new Plan.Edit(chunks.get(i)));
			}
		}

		@Override
		protected int can(Job j) {
			if (!Float.isNaN(j.due)) {
				if (now < j.due - AHEAD) {
					return HOLD;
				}
				boolean in = read.ready() >= Math.min(j.reach, NkLand.READ - 1) && (patch == null || patch.ready() >= NlGround.Patch.READ - 1);
				return in || now >= j.due - WAIT ? NOW : HOLD;
			}
			if (now < NlClock.THROWS[NlClock.DUD][1] - AHEAD) {
				return HOLD;
			}
			// (the debris' rests must be out before the blast, whatever has loaded; the blast itself waits for its land a while)
			if (j.what.equals("rest") || j.what.equals("send")) {
				return NOW;
			}
			boolean in = g.land.done && (patch == null || g.patch.done);
			return in || now > LAND_BY ? NOW : HOLD;
		}

		@Override
		protected double cost(Job j) {
			return j.cost;
		}

		@Override
		protected double run(Plan q, Job j) {
			return j.run.go(q);
		}

		boolean stage(Plan q, float at) {
			now = at;
			double spent = 0;
			// the reads: the land's rings from the middle out, the player's, then the flash's ring
			if (!read.allAsked()) {
				spent += 75.0 * read.ask(q, now, g.bx, g.bz, 2, 16);
			} else if (patch != null && !patch.allAsked()) {
				spent += 75.0 * patch.ask(q, now, g.px, g.pz, 2, 16);
			} else {
				for (int k = 0; k < 2 && fasked < ftags.length && fasked < ftaken + 6; k++) {
					q.act(now, new Plan.Read(ftags[fasked], NkBlastFlash.columns(g.bx, g.bz, fasked), NkBlastFlash.BELOW, 1));
					fasked++;
					spent += 50;
				}
			}
			for (int k = 0; k < 4; k++) {
				spent += read.takeNext(g.bx, g.bz) >= 0 ? 300 : 0;
			}
			spent += read.retry(q, now, g.bx, g.bz, LAND_BY, () -> now > NlClock.HIT);
			if (patch != null) {
				for (int k = 0; k < 2; k++) {
					spent += patch.takeNext(g.px, g.pz) >= 0 ? 300 : 0;
				}
				spent += patch.retry(q, now, g.px, g.pz, LAND_BY, () -> now > NlClock.HIT);
			}
			spent += flash();
			return runJobs(q, spent, BUDGET);
		}

		/** The flash's ring taken in, its square made a part a stage first. */
		private double flash() {
			NkBlastFlash f = g.flash;
			int n = NkBlastFlash.W * NkBlastFlash.W;
			if (fasked > 0 && f.seen.length == 0) {
				if (f.top.length == 0) {
					f.top = new short[n];
					java.util.Arrays.fill(f.top, Short.MIN_VALUE);
				} else if (f.g.length == 0) {
					f.g = new short[n];
				} else if (f.mats.length == 0) {
					f.mats = new int[n];
				} else {
					f.seen = new short[n];
					java.util.Arrays.fill(f.seen, Short.MAX_VALUE);
				}
				return 500;
			}
			double spent = 0;
			for (int k = 0; k < 3; k++) {
				Columns.Answer a;
				if (ftaken < fasked && (a = Columns.take(ftags[ftaken])) != null) {
					f.takeIn(a, g.bx, g.bz);
					f.parts++;
					ftaken++;
					spent += 130;
				}
			}
			return spent;
		}
	}
}
