package dev.orbital.rod;

import dev.orbital.Plan;
import dev.orbital.land.Chain;
import dev.orbital.land.LandRead;
import dev.orbital.land.Wave;
import dev.orbital.land.Wave.Sector;
import java.util.HashSet;
import java.util.Set;
import dev.orbital.land.Land;

/**
 * The land's work (rod.rs's `Work`, `Job`, `rd_work`): all of it one chain of stages, a tick each, so none of it ever waits behind
 * the rest or queues out of order: the land read (its rings asked from the middle out and taken in as they are answered), then the
 * blast's parts ring by ring from the middle out. Each stage does about BUDGET columns' worth (well under a tick's fuel). The read
 * and the chain's loop are the shared `dev.orbital.land.LandRead` and `Chain`; the jobs, their costs and when they can go are the
 * Rod's.
 */
final class RdWaveWork extends Chain<RdWaveWork.Job> {
	private static final double TAU = RdLandShape.TAU;
	private static final int READ = RdLand.READ, GW = RdLand.GW;
	private static final double CRATER_R = RdLandShape.CRATER_R;
	private static final double FLAT = RdLandShape.FLAT;
	/** Each stage does about this much (columns' worth of work). */
	static final double BUDGET = 1200.0;
	/** How long the land's work waits for columns the world has not loaded (a target far off) before it leaves them out: some 35 s after the impact. */
	static final float LAND_BY = RdLandShape.HIT + 30.0f;
	/** How long, once the crater's land is in, it waits for more of the rest to come. */
	static final float PATIENCE = 4.0f;

	/** One job of the chain. */
	sealed interface Job permits Thrown, Rubble, Blast {}

	record Thrown(long part) implements Job {}

	record Rubble() implements Job {}

	record Blast(Sector sec) implements Job {}

	final RdLand land = new RdLand();
	final RdLandShape s;
	final RdWave wave = new RdWave();
	final Set<Long> used = new HashSet<>();
	/** What the blast made of each column of the land's square (0 not yet known, 1 cleared through, 2 left), for the tidying. */
	final byte[] made = new byte[GW * GW];
	int gy;
	final LandRead read;

	RdWaveWork(RdLandShape s, int gy) {
		this.s = s;
		this.gy = gy;
		jobs.add(new Thrown(0));
		jobs.add(new Thrown(1));
		boolean rubble = false;
		for (Sector sec : Wave.sectors(0.0, (double) READ + 1.0, RdWave.RING, RdWave.ITEM, 150.0, CRATER_R)) {
			if (!rubble && sec.r0() >= CRATER_R * RdLandShape.RIM) {
				jobs.add(new Rubble());
				rubble = true;
			}
			jobs.add(new Blast(sec));
		}
		read = new LandRead(land, PATIENCE, "rod");
	}

	@Override
	protected int can(Job j) {
		if (j instanceof Thrown) {
			return read.ready() >= CRATER_R * 1.3 ? NOW : LATER;
		} else if (j instanceof Rubble) {
			return land.done ? NOW : LATER;
		}
		return read.ready() >= ((Blast) j).sec().r1() + 12.0 ? NOW : HOLD;
	}

	@Override
	protected double cost(Job j) {
		if (j instanceof Thrown) {
			return 900.0;
		} else if (j instanceof Rubble) {
			return BUDGET;
		}
		Sector s = ((Blast) j).sec();
		double a = Math.min(s.da(), TAU) / 2.0 * (s.r1() * s.r1() - s.r0() * s.r0());
		// (a column's work: the crater's, its rim's, the flattened land's, the band's past it (tidied), the measured)
		double u = s.r0() / CRATER_R;
		double k;
		if (u < 1.0) {
			k = 0.9;
		} else if (u < RdLandShape.RIM) {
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
		if (job instanceof Thrown t) {
			RdBlast.thrown(q, land, s, t.part());
		} else if (job instanceof Rubble) {
			RdBlast.rubble(q, land, s, used, wave);
		} else if (job instanceof Blast b) {
			return RdBlast.blastPart(q, land, s, used, made, wave, b.sec());
		}
		return 1.0;
	}

	/** One stage of the land's work (`now`: the strike second it runs at). */
	static void work(Plan q, RdWaveWork wk, float now) {
		boolean more = wk.stage(q, now);
		// (and given up long after the burst if the world never answers: the land's changes may go in this late, a target far off
		// loading slowly)
		if (more && now < LAND_BY + 25.0f) {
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
