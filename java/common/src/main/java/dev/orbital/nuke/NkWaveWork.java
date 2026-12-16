package dev.orbital.nuke;

import dev.orbital.Plan;
import dev.orbital.land.Chain;
import dev.orbital.land.LandRead;
import dev.orbital.land.Wave;
import dev.orbital.land.Wave.Sector;
import dev.orbital.world.Columns;
import java.util.HashSet;
import java.util.Set;
import dev.orbital.land.Land;

/**
 * The land's work (nuke.rs's `Work`, `Job`, `nk_work`): all of it one chain of stages, a tick each, so none of it ever waits behind
 * the rest or queues out of order: the land read (its rings asked from the middle out and taken in as they are answered), the flash's
 * ring read, the blast's parts ring by ring from the middle out, the flash's line of sight and its parts. Each stage does about BUDGET
 * columns' worth (well under a tick's fuel). The land read and the chain's loop are the shared `dev.orbital.land.LandRead` and
 * `Chain`; the flash's read, the jobs, their costs and when they can go are the Nuke's.
 */
final class NkWaveWork extends Chain<NkWaveWork.Job> {
	private static final double TAU = NkLandShape.TAU;
	private static final int READ = NkLand.READ, GW = NkLand.GW;
	private static final double CRATER_R = NkLandShape.CRATER_R;
	private static final double FLAT = NkLandShape.FLAT;
	/** Each stage does about this much (columns' worth of work). */
	static final double BUDGET = 1200.0;
	/** How long the land's work waits for columns the world has not loaded (a target far off) before it leaves them out: some 35 s after the burst. */
	static final float LAND_BY = NkLandShape.HIT + 35.0f;
	/** How long, once the crater's land is in, it waits for more of the rest to come. */
	static final float PATIENCE = 4.0f;

	/** One job of the chain. */
	sealed interface Job permits Thrown, Rubble, Sweep, Blast, Flash {}

	record Thrown(long part) implements Job {}

	record Rubble() implements Job {}

	record Sweep(int j0, int j1) implements Job {}

	record Blast(Sector sec) implements Job {}

	record Flash(Sector sec) implements Job {}

	final NkLand land = new NkLand();
	final NkBlastFlash fl = new NkBlastFlash();
	final NkLandShape s;
	final NkWave wave = new NkWave();
	final Set<Long> used = new HashSet<>();
	/** What the blast made of each column of the land's square (0 not yet known, 1 cleared through, 2 left), for the tidying. */
	final byte[] made = new byte[GW * GW];
	int gy;
	final LandRead read;
	final int[] ftags = new int[NkBlastFlash.PARTS];
	int fasked, ftaken;
	int sweeps = NkBlastFlash.SWEEPS;

	NkWaveWork(NkLandShape s, int gy) {
		this.s = s;
		this.gy = gy;
		jobs.add(new Thrown(0));
		jobs.add(new Thrown(1));
		int per = (NkBlastFlash.RAYS + NkBlastFlash.SWEEPS - 1) / NkBlastFlash.SWEEPS;
		for (int j = 0; j < NkBlastFlash.SWEEPS; j++) {
			jobs.add(new Sweep(j * per, Math.min((j + 1) * per, NkBlastFlash.RAYS)));
		}
		boolean rubble = false;
		for (Sector sec : Wave.sectors(0.0, (double) READ + 1.0, NkWave.RING, NkWave.ITEM, 150.0, CRATER_R)) {
			if (!rubble && sec.r0() >= CRATER_R * NkLandShape.RIM) {
				jobs.add(new Rubble());
				rubble = true;
			}
			jobs.add(new Blast(sec));
		}
		for (Sector sec : Wave.sectors((double) READ + 1.0, (double) NkBlastFlash.FLASH + 1.0, NkWave.FL_RING, NkWave.FL_ITEM, 1000.0, CRATER_R)) {
			jobs.add(new Flash(sec));
		}
		read = new LandRead(land, PATIENCE, "nuke");
		for (int i = 0; i < ftags.length; i++) {
			ftags[i] = Columns.newTag();
		}
	}

	@Override
	protected int can(Job j) {
		if (j instanceof Thrown) {
			return read.ready() >= CRATER_R * 1.3 ? NOW : LATER;
		} else if (j instanceof Rubble) {
			return land.done ? NOW : LATER;
		} else if (j instanceof Sweep) {
			return land.done && ftaken >= NkBlastFlash.PARTS ? NOW : LATER;
		} else if (j instanceof Blast b) {
			return read.ready() >= b.sec().r1() + 12.0 ? NOW : HOLD;
		}
		return sweeps == 0 ? NOW : HOLD;
	}

	@Override
	protected double cost(Job j) {
		if (j instanceof Thrown) {
			return 900.0;
		} else if (j instanceof Rubble) {
			return BUDGET;
		} else if (j instanceof Sweep sw) {
			return 12.0 * (double) (sw.j1() - sw.j0());
		}
		Sector s = j instanceof Blast b ? b.sec() : ((Flash) j).sec();
		double a = Math.min(s.da(), TAU) / 2.0 * (s.r1() * s.r1() - s.r0() * s.r0());
		// (a column's work: the crater's, its rim's, the flattened land's, the band's past it (tidied), the flash's, measured)
		double u = s.r0() / CRATER_R;
		double k;
		if (j instanceof Flash) {
			k = 1.0 / 19.0;
		} else if (u < 1.0) {
			k = 0.9;
		} else if (u < NkLandShape.RIM) {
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
			NkBlast.thrown(q, land, s, wave, t.part());
		} else if (job instanceof Rubble) {
			NkBlast.rubble(q, land, s, used, wave);
		} else if (job instanceof Sweep sw) {
			fl.sweep(land, s, q.bx, q.bz, gy, sw.j0(), sw.j1());
			sweeps--;
		} else if (job instanceof Blast b) {
			return NkBlast.blastPart(q, land, s, used, made, wave, b.sec());
		} else if (job instanceof Flash f) {
			fl.part(q, s, wave, f.sec());
		}
		return 1.0;
	}

	/** One stage of the land's work (`now`: the strike second it runs at). */
	static void work(Plan q, NkWaveWork wk, float now) {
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
		// the reads: the land's rings two a stage from the middle out, then the flash's ring two at a time
		if (!read.allAsked()) {
			spent += 75.0 * read.ask(q, now, bx, bz, 2, Integer.MAX_VALUE);
		} else {
			for (int k = 0; k < 2; k++) {
				if (fasked < ftags.length && fasked < ftaken + 6) {
					int part = fasked;
					q.act(now, new Plan.Read(ftags[part], NkBlastFlash.columns(bx, bz, part), NkBlastFlash.BELOW, 1));
					fasked++;
					spent += 50.0;
				}
			}
		}
		// their answers taken in as they come (up to four of the land's, three of the flash's)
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
		// (the flash's square made a part a stage as its first answer comes: some megabytes)
		int n = W2;
		if (fasked > 0 && fl.seen.length == 0) {
			if (fl.top.length == 0) {
				fl.top = new short[n];
				java.util.Arrays.fill(fl.top, Short.MIN_VALUE);
			} else if (fl.g.length == 0) {
				fl.g = new short[n];
			} else if (fl.mats.length == 0) {
				fl.mats = new int[n];
			} else {
				fl.seen = new short[n];
				java.util.Arrays.fill(fl.seen, Short.MAX_VALUE);
			}
			spent += 500.0;
		} else {
			for (int k = 0; k < 3; k++) {
				Columns.Answer a;
				if (ftaken < fasked && (a = Columns.take(ftags[ftaken])) != null) {
					fl.takeIn(a, bx, bz);
					fl.parts++;
					ftaken++;
					spent += 130.0;
				}
			}
		}
		// the jobs: the first that can be done (never past one of the wave's parts that cannot yet: they go in order)
		return runJobs(q, spent, BUDGET);
	}

	private static final int W2 = NkBlastFlash.W * NkBlastFlash.W;
}
