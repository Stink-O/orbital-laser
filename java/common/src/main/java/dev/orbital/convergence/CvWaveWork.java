package dev.orbital.convergence;

import dev.orbital.Plan;
import dev.orbital.Rng;
import dev.orbital.land.Chain;
import dev.orbital.land.LandRead;
import dev.orbital.land.Wave;
import dev.orbital.land.Wave.Sector;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import dev.orbital.land.Land;

/**
 * The land's work (convergence.rs's `Work`, `Job`, `cv_work`): all of it one chain of stages, a tick each, so none of it ever waits behind
 * the rest or queues out of order: the land read (its rings asked from the middle out and taken in as they are answered), then the
 * blast's parts ring by ring from the middle out. Each stage does about BUDGET columns' worth (well under a tick's fuel). The read
 * and the chain's loop are the shared `dev.orbital.land.LandRead` and `Chain`; the jobs, their costs and when they can go are the
 * Convergence's.
 */
final class CvWaveWork extends Chain<CvWaveWork.Job> {
	private static final double TAU = CvLandShape.TAU;
	private static final int READ = CvLand.READ, GW = CvLand.GW;
	private static final double CRATER_R = CvLandShape.CRATER_R;
	private static final double FLAT = CvLandShape.FLAT;
	/** Each stage does about this much (columns' worth of work). */
	static final double BUDGET = 1200.0;
	/** How long the land's work waits for columns the world has not loaded (a target far off) before it leaves them out: some 45 s after the burst. */
	static final float LAND_BY = CvLandShape.HIT + 20.0f;
	/** How long, once the crater's land is in, it waits for more of the rest to come. */
	static final float PATIENCE = 4.0f;

	/** One job of the chain. */
	sealed interface Job permits Pre, Islands, Thrown, After, Rubble, Blast {}

	/** The land's changes before the blast (the cracks, the veins, the basalt, the land taking sides) in a sector. */
	record Pre(Sector sec) implements Job {}

	/** Island `k`, to hang in the sky over the crater. */
	record Islands(int k) implements Job {}

	record Thrown(long part) implements Job {}

	/** The basalt the Nether leaves round its half of the crater. */
	record After() implements Job {}

	record Rubble(int part) implements Job {}

	record Blast(Sector sec) implements Job {}

	final CvLand land = new CvLand();
	final CvLandShape s;
	final CvWave wave = new CvWave();
	final Set<Long> used = new HashSet<>();
	/** What the blast made of each column of the land's square (0 not yet known, 1 cleared through, 2 left), for the tidying. */
	final byte[] made = new byte[GW * GW];
	int gy;
	final LandRead read;
	final List<CvGeo.Pillar> pillars;
	final List<CvGeo.Island> islands;
	/** The rubble's one stream of chances, carried from each of its parts to the next. */
	final Rng rubble;

	CvWaveWork(CvLandShape s, int gy, CvGeo geo) {
		this.s = s;
		this.gy = gy;
		// (400 columns a part: one costs the game about a fifth of a tick's fuel)
		for (Sector sec : Wave.sectors(0.0, CvGeo.SIDE_R + 1.0, 8.0, 400.0, 200.0, CRATER_R)) {
			jobs.add(new Pre(sec));
		}
		islands = geo.islands(s.seed);
		pillars = geo.pillars(s.seed);
		// (the islands after the land's changes before the blast: they start to grow only in the clash)
		for (int k = 0; k < islands.size(); k++) {
			jobs.add(new Islands(k));
		}
		jobs.add(new Thrown(0));
		jobs.add(new Thrown(1));
		boolean rub = false;
		for (Sector sec : Wave.sectors(0.0, (double) READ + 1.0, CvWave.RING, CvWave.ITEM, 150.0, CRATER_R)) {
			if (!rub && sec.r0() >= CRATER_R * CvLandShape.RIM) {
				jobs.add(new After());
				for (int k = 0; k < CvBlast.RUBBLE_PARTS; k++) {
					jobs.add(new Rubble(k));
				}
				rub = true;
			}
			jobs.add(new Blast(sec));
		}
		rubble = new Rng((s.seed & 0xFFFFFFFFL) ^ 0x7e57L);
		read = new LandRead(land, PATIENCE, "convergence");
	}

	@Override
	protected int can(Job j) {
		if (j instanceof Pre p) {
			return read.ready() >= p.sec().r1() + 4.0 ? NOW : LATER;
		} else if (j instanceof Islands) {
			return read.ready() >= 112.0 ? NOW : LATER;
		} else if (j instanceof Thrown) {
			return read.ready() >= CRATER_R * 1.3 ? NOW : LATER;
		} else if (j instanceof Rubble || j instanceof After) {
			return land.done ? NOW : LATER;
		}
		return read.ready() >= ((Blast) j).sec().r1() + 12.0 ? NOW : HOLD;
	}

	@Override
	protected double cost(Job j) {
		if (j instanceof Pre p) {
			Sector s = p.sec();
			return Math.min(s.da(), TAU) / 2.0 * (s.r1() * s.r1() - s.r0() * s.r0()) * 2.5;
		} else if (j instanceof Islands) {
			return BUDGET;
		} else if (j instanceof Thrown) {
			return 900.0;
		} else if (j instanceof Rubble) {
			return BUDGET / 2.0;
		} else if (j instanceof After) {
			return 400.0;
		}
		Sector s = ((Blast) j).sec();
		double a = Math.min(s.da(), TAU) / 2.0 * (s.r1() * s.r1() - s.r0() * s.r0());
		// (a column's work: the crater's, its rim's, the flattened land's, the band's past it (tidied), the measured)
		double u = s.r0() / CRATER_R;
		double k;
		if (u < 1.0) {
			k = 0.9;
		} else if (u < CvLandShape.RIM) {
			k = 0.6;
		} else if (s.r1() + 4.0 < 0.86 * FLAT) {
			k = 0.6;
		} else {
			k = 0.75;
		}
		return a * k;
	}

	@Override
	protected double run(Plan q, Job job) {
		if (job instanceof Pre p) {
			CvPre.prePart(q, land, s, pillars, p.sec());
		} else if (job instanceof Islands i) {
			CvPre.islandsPart(q, land, s, islands, gy, i.k());
		} else if (job instanceof Thrown t) {
			CvBlast.thrown(q, land, s, t.part());
		} else if (job instanceof After) {
			CvBlast.afterPillars(q, land, s, used, wave);
		} else if (job instanceof Rubble r) {
			CvBlast.rubble(q, land, s, used, wave, rubble, r.part());
		} else if (job instanceof Blast b) {
			return CvBlast.blastPart(q, land, s, used, made, wave, b.sec());
		}
		return 1.0;
	}

	/** One stage of the land's work (`now`: the strike second it runs at). */
	static void work(Plan q, CvWaveWork wk, float now) {
		boolean more = wk.stage(q, now);
		// (and given up long after the burst if the world never answers: the land's changes may go in this late, a target far off
		// loading slowly)
		if (more && now < LAND_BY + 10.0f) {
			float next = now + 0.05f;
			q.later(next, q2 -> work(q2, wk, next));
		}
	}

	private boolean stage(Plan q, float now) {
		int bx = q.bx, bz = q.bz;
		double spent = 0.0;
		// the reads: the land's rings two a stage from the middle out (the parts are small, so none is much to take in on a tick)
		spent += 75.0 * read.ask(q, now, bx, bz, 2, Integer.MAX_VALUE);
		// their answers taken in as they come (up to four a stage)
		for (int k = 0; k < 4; k++) {
			int part = read.takeNext(bx, bz);
			if (part < 0) {
				continue;
			}
			if (part == 0) {
				// (the burst's ground from the land read, not from where the designator's ray met it: far off that is the far
				// terrain's rough copy of it)
				Land.Column c = land.cols[READ * GW + READ];
				if (c != null) {
					gy = (c.fluid ? c.wtop : c.g) + 1;
				}
			}
			spent += 300.0;
		}
		spent += read.retry(q, now, bx, bz, LAND_BY, () -> read.ready() >= CRATER_R * 1.3);
		// the jobs: the first that can be done (never past one of the wave's parts that cannot yet: they go in order)
		return runJobs(q, spent, BUDGET);
	}
}
