package dev.orbital.fold;

import static dev.orbital.fold.FdShape.FD_R;
import static dev.orbital.fold.FdShape.TAU;
import static dev.orbital.util.RustMath.mh;

import dev.orbital.Plan;
import dev.orbital.fold.FdBlast.Cuts;
import dev.orbital.land.Due;
import dev.orbital.land.LandRead;
import dev.orbital.land.Wave;
import dev.orbital.land.Wave.Sector;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import dev.orbital.land.Land;

/**
 * The land's work (fold_land.rs's `Work`, `Job`, `fd_work`): all of it one chain of stages, a tick each: the land read (its rings asked
 * from the middle out and taken in as they are answered), the crater's level from it, then the parts of the wave ring by ring, each
 * worked out FD_AHEAD before it is due. Each stage does about BUDGET columns' worth.
 *
 * The Rust meters the fuel a stage spends and lets one answer in per stage (each is some 10 of the 16 million a stage may spend);
 * the stage here counts what that count comes to for the answers (`Land.takeIn`'s return) so the reads go out at the same times,
 * and the jobs by their own estimates.
 */
final class FdWork {
	/** Each stage does about FD_BUDGET columns' worth of work. */
	static final double BUDGET = 870.0;
	/** What an answer of the land's read is reckoned to cost past what `takeIn` counts. */
	static final long ANSWER = 7_000_000L;
	/** About what a unit of that work costs in instructions. */
	static final double UNIT = 8_000.0;
	/** Instructions a stage may spend (meter.rs's SOFT), and the wave's soft share (FD_WAVE_SOFT). */
	static final long SOFT = 16_000_000L;
	static final long WAVE_SOFT = 12_500_000L;
	/** Reads of the land asked and not taken in yet, at most. */
	static final int IN_FLIGHT = 8;
	/** The most runs of edits worked out and not due yet. */
	static final int HELD = 925_000;
	/** Strike seconds past which a column still not loaded is left out: the forceload is given back at FD_LEN - 1. */
	static final float LAND_BY = FdGeo.FD_LEN - 4.0f;
	/** How long, once the crater's land is in, it waits for more of the rest to come. */
	static final float PATIENCE = 4.0f;
	/** How long before its edits are due a part of the wave is worked out. */
	static final float AHEAD = 30.0f;
	/** The land's square filled in, a piece a stage (the Rust's `grown`): the stages before the first read. */
	static final int GROW_STAGES = 15;

	sealed interface Job permits Level, Thrown, Peel, Rubble, Heaps, Embers, Part, Late {}

	record Level() implements Job {}

	record Thrown(int k) implements Job {}

	record Peel(int k) implements Job {}

	record Rubble(int k) implements Job {}

	record Heaps(int k) implements Job {}

	record Embers(int k) implements Job {}

	record Part(Sector sec) implements Job {}

	/** What was gathered for the chunks' ticks past their cuts, handed to the plan after all of them. */
	record Late() implements Job {}

	final FdLand land = new FdLand();
	final FdShape s;
	final FdWave wave = new FdWave();
	final Set<Long> used = new HashSet<>();
	/** The felled trees, the rubble, the heaps and the fires, by tick: on a chunk's tick they must follow its cut, so they wait here for the last of its parts. */
	final Due late = new Due();
	final Cuts cuts = new Cuts();
	/** What was made of each column, for the tidying (0 not yet known, 1 cleared through, 2 left). */
	final byte[] made = new byte[FdLand.GW * FdLand.GW];
	final LandRead read;
	private boolean level;
	private int grow = GROW_STAGES;
	/** The parts worked out and not due yet: when, how many runs. */
	private final ArrayDeque<float[]> held = new ArrayDeque<>();
	private long heldRuns;
	final List<Job> jobs = new ArrayList<>();

	FdWork(FdShape s) {
		this.s = s;
		jobs.add(new Level());
		// (these wait for their time beside the wave, not behind it)
		for (int k = 0; k < 4; k++) {
			if (FdBlast.FD_THROWN[k] > 0) {
				jobs.add(new Thrown(k));
			}
		}
		for (int k = 0; k < 4; k++) {
			if (FdBlast.FD_PEEL[k] > 0) {
				jobs.add(new Peel(k));
			}
		}
		// (the rubble, the heaps and the fires once the crater's cuts are worked out; all gathered in `late`, and handed over behind the wave's parts)
		boolean gathered = false;
		for (Sector sec : Wave.sectors(0.0, (double) FdLand.READ + 1.0, FdWave.RING, FdWave.ITEM, 150.0, FD_R)) {
			if (!gathered && sec.r0() >= FD_R * 0.86) {
				for (int k = 0; k < FdBlast.FD_RUBBLE_JOBS; k++) {
					jobs.add(new Rubble(k));
				}
				for (int k = 0; k < FdBlast.FD_HEAP_JOBS; k++) {
					jobs.add(new Heaps(k));
				}
				for (int k = 0; k < FdBlast.FD_EMBER_JOBS; k++) {
					jobs.add(new Embers(k));
				}
				gathered = true;
			}
			jobs.add(new Part(sec));
		}
		jobs.add(new Late());
		read = new LandRead(land, PATIENCE, "fold");
	}

	/** Whether job `j` can be done now; and whether the jobs after it must wait for it (the wave's parts go in order). */
	boolean[] can(Job j, float now) {
		if (j instanceof Level) {
			return new boolean[] {read.ready() >= FD_R * 1.2 || now >= FdWave.FD_LAND0 - 1.0f, true};
		} else if (j instanceof Thrown) {
			return new boolean[] {level && land.done && now + AHEAD >= FdGeo.FD_REVEAL, false};
		} else if (j instanceof Peel p) {
			return new boolean[] {land.done && now + 2.0f >= FdBlast.PEEL_AT[p.k()], false};
		} else if (j instanceof Rubble || j instanceof Heaps || j instanceof Embers) {
			return new boolean[] {level && land.done, false};
		} else if (j instanceof Late) {
			return new boolean[] {level && land.done, true};
		}
		Sector sec = ((Part) j).sec();
		return new boolean[] {level && now + AHEAD >= sec.when(wave) && read.ready() >= sec.r1() + 12.0 && heldRuns < HELD, true};
	}

	static double cost(Job j) {
		if (j instanceof Level) {
			return 150.0;
		} else if (j instanceof Thrown || j instanceof Peel) {
			return 500.0;
		} else if (j instanceof Rubble || j instanceof Heaps || j instanceof Embers) {
			return BUDGET * 0.5;
		} else if (j instanceof Late) {
			return 100.0;
		}
		Sector s = ((Part) j).sec();
		double a = Math.min(s.da(), TAU) / 2.0 * (s.r1() * s.r1() - s.r0() * s.r0());
		double k;
		if (s.r0() < FD_R * FdShape.FD_RIM) {
			k = 0.75;
		} else if (s.r1() + 4.0 < 0.86 * FdShape.FD_FLAT) {
			k = 0.45;
		} else if (s.r0() > FdShape.FD_BLOWN) {
			k = 0.3;
		} else {
			k = 0.55;
		}
		return a * k;
	}

	/** The crater's level: the median ground under it, so a hill at the target does not leave it perched, nor a dell sink it. */
	private void findLevel(int bx, int bz) {
		List<Integer> hs = new ArrayList<>(400);
		for (int i = 0; i < 400; i++) {
			double a = mh(i, s.seed, 0xd1) * TAU, r = FD_R * Math.sqrt(mh(i, s.seed, 0xd2));
			int x = (int) Math.floor(s.cx + Math.cos(a) * r), z = (int) Math.floor(s.cz + Math.sin(a) * r);
			Land.Column c = FdBlast.at(land, bx, bz, x, z);
			if (c != null) {
				hs.add(c.fluid ? c.wtop : c.g);
			}
		}
		hs.sort(null);
		if (!hs.isEmpty()) {
			s.level = hs.get(hs.size() / 2);
		}
		level = true;
	}

	/** One stage of the land's work (`now`: the strike second it runs at). */
	static void work(Plan q, FdWork wk, float now) {
		boolean more = wk.stage(q, now);
		if (more && now < FdGeo.FD_LEN - 1.0f) {
			float next = now + 0.05f;
			q.later(next, q2 -> work(q2, wk, next));
		}
	}

	private boolean stage(Plan q, float now) {
		if (grow > 0) {
			grow--;
			return true;
		}
		int bx = q.bx, bz = q.bz;
		double spent = 0.0;
		long meter = 0;
		// the reads: the land's rings two a stage from the middle out, no more than IN_FLIGHT not taken in yet
		spent += 75.0 * read.ask(q, now, bx, bz, 2, IN_FLIGHT);
		// their answers taken in as they come (up to four a stage, while the meter has room for one)
		for (int k = 0; k < 4; k++) {
			if (meter + ANSWER <= SOFT && read.takeNext(bx, bz) >= 0) {
				meter += read.lastMeter();
				meter += ANSWER;
				spent += 300.0;
			}
		}
		// (the columns the world had not loaded yet, asked again a ring at a time, and the land's work waits for them, given up on
		// late: once the crater's land is in and nothing more comes for a while past the seal)
		spent += read.retry(q, now, bx, bz, LAND_BY, () -> now > FdGeo.FD_SEAL);
		// (no job on a stage that took answers in)
		if (!read.allTaken() && spent >= 300.0) {
			return true;
		}
		while (!held.isEmpty() && held.peekFirst()[0] <= now) {
			heldRuns -= (long) held.pollFirst()[1];
		}
		// the jobs: the first that can be done (never past one of the wave's parts that cannot yet: they go in order)
		while (true) {
			if (now >= FdGeo.FD_HIDDEN_FROM && meter >= WAVE_SOFT) {
				break;
			}
			int pick = -1;
			for (int i = 0; i < jobs.size(); i++) {
				meter += 300;
				boolean[] cb = can(jobs.get(i), now);
				if (cb[0]) {
					pick = i;
					break;
				}
				if (cb[1]) {
					break;
				}
			}
			if (pick < 0) {
				break;
			}
			double c = cost(jobs.get(pick));
			// (a job waits for the next tick unless it fits in this one)
			if ((spent > 0.0 && spent + c > BUDGET) || meter + Math.min((long) (c * UNIT), 10_000_000L) > SOFT) {
				break;
			}
			spent += c;
			meter += (long) (c * UNIT);
			Job job = jobs.remove(pick);
			if (job instanceof Level) {
				findLevel(bx, bz);
			} else if (job instanceof Thrown t) {
				FdBlast.thrown(q, land, s, cuts, t.k());
			} else if (job instanceof Peel p) {
				FdBlast.peel(q, land, s, p.k());
			} else if (job instanceof Rubble r) {
				FdBlast.rubble(late, bx, bz, land, s, wave, cuts, used, r.k());
			} else if (job instanceof Heaps h) {
				FdBlast.heaps(late, bx, bz, land, s, wave, cuts, h.k());
			} else if (job instanceof Embers e) {
				FdBlast.embers(late, bx, bz, land, s, wave, cuts, used, e.k());
			} else if (job instanceof Late) {
				late.flush(q, Integer.MAX_VALUE);
			} else if (job instanceof Part p) {
				Sector sec = p.sec();
				double[] kr = FdBlast.part(q, land, s, used, cuts, made, late, wave, sec);
				spent += c * (kr[0] - 1.0);
				held.addLast(new float[] {wave.at(sec.r1()), (float) kr[1]});
				heldRuns += (long) kr[1];
				// (a chunk's tick is when the wave has passed all of it: every part of those due by here is done)
				late.flush(q, (int) Math.floor(wave.at(sec.r0()) / 0.05f));
			}
		}
		return !jobs.isEmpty();
	}
}
