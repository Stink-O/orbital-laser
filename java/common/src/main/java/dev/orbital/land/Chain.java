package dev.orbital.land;

import dev.orbital.Plan;
import java.util.ArrayList;
import java.util.List;

/**
 * A land's jobs done a stage at a time (the job half of rod.rs's `Work` and `rd_work`, the same in nuke.rs, convergence.rs and
 * sixstars.rs): all of them one chain, so none ever waits behind the rest or queues out of order. Each stage does the first jobs
 * that can be done, within the stage's budget, never passing one that holds the rest back (the wave's parts go in order).
 *
 * <p>A laser's chain (`RdWaveWork`, `NkWaveWork`, `CvWaveWork`, `SsWork`) extends this with its jobs: whether one can be done
 * (`can`), what it is reckoned to cost (`cost`), and doing it (`run`). The Fold's chain (`FdWork`) keeps fold_land.rs's own loop,
 * which counts the Rust's fuel meter as it goes.
 */
public abstract class Chain<J> {
	/** `can`'s answers: not yet; now; not yet, and the jobs after it wait for it. */
	protected static final int LATER = 0, NOW = 1, HOLD = 2;

	/** The jobs left, in order. */
	public final List<J> jobs = new ArrayList<>();

	/** Whether job `j` can be done now: NOW, LATER, or HOLD (not yet, and none after it either). */
	protected abstract int can(J j);

	/** What job `j` is reckoned to cost (columns' worth of work). */
	protected abstract double cost(J j);

	/** Does job `j`; returns how many times its reckoning it really cost (1: as reckoned). */
	protected abstract double run(Plan q, J j);

	/**
	 * The jobs that can be done, in order, while they fit in `budget` past `spent` (the first always does, on a stage that has
	 * spent nothing yet). Returns whether any are left.
	 */
	protected final boolean runJobs(Plan q, double spent, double budget) {
		while (true) {
			int pick = -1;
			for (int i = 0; i < jobs.size(); i++) {
				int c = can(jobs.get(i));
				if (c == NOW) {
					pick = i;
					break;
				}
				if (c == HOLD) {
					break;
				}
			}
			if (pick < 0) {
				break;
			}
			double c = cost(jobs.get(pick));
			if (spent > 0.0 && spent + c > budget) {
				break;
			}
			spent += c;
			J job = jobs.remove(pick);
			double k = run(q, job);
			spent += c * (k - 1.0);
		}
		return !jobs.isEmpty();
	}
}
