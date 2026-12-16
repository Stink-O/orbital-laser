package dev.orbital.land;

import com.mojang.logging.LogUtils;
import dev.orbital.Log;
import dev.orbital.Plan;
import dev.orbital.world.Columns;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.slf4j.Logger;

/**
 * The land's read as a work chain does it, a stage at a time (the read half of rod.rs's `Work` and `rd_work`, the same in
 * nuke.rs, convergence.rs, sixstars.rs and fold_land.rs): its rings asked from the middle out (`ask`), their answers taken in as
 * they come (`takeNext`), then the columns the world had not loaded asked again a ring at a time, the rings in turn, until it has
 * or the laser gives up on them (`retry`); and how far out the land is in (`ready`) for the jobs that wait on it.
 *
 * <p>Each laser's chain (`RdWaveWork`, `NkWaveWork`, `CvWaveWork`, `SsWork`, `FdWork`) makes one where it made its read tags
 * (the tags are counted out in order with every other read of the strike) and calls these from its stage, adding what each
 * costs to the stage's spend as before; what is its own (the Nuke's flash read, the Fold's meter) stays there.
 */
public final class LandRead {
	private static final Logger LOG = LogUtils.getLogger();

	/** The ring of unloaded columns asked again (one at a time, the rings in turn): its tag, ring, columns and when. */
	private record Retry(int tag, int part, List<int[]> cols, float since) {}

	public final Land land;
	private final int[] tags;
	/** How long, once the crater's land is in, it waits for more of the rest to come. */
	private final float patience;
	/** The laser's name, for the log line about columns never loaded. */
	private final String name;
	private int asked, taken;
	private Retry retry;
	/** The ring to ask again next, and when. */
	private int rnext;
	private float rat;
	/** Columns not loaded at the last stage (-1: none counted yet), and when last some came. */
	private int left = -1;
	private float came;
	/** What the Rust's meter counted the last answer taken in at (`Land.takeIn`). */
	private long lastMeter;

	/** A read of `land` in its rings: a tag each, counted out now. */
	public LandRead(Land land, float patience, String name) {
		this.land = land;
		this.patience = patience;
		this.name = name;
		this.tags = new int[land.parts];
		for (int i = 0; i < tags.length; i++) {
			tags[i] = Columns.newTag();
		}
	}

	/** Every ring asked. */
	public boolean allAsked() {
		return asked == tags.length;
	}

	/** Every ring's first answer taken in. */
	public boolean allTaken() {
		return taken == tags.length;
	}

	/**
	 * The next rings asked, up to `n` of them, and no more than `inFlight` asked and not taken in yet (Integer.MAX_VALUE: no such
	 * limit). Returns how many were asked.
	 */
	public int ask(Plan q, float now, int bx, int bz, int n, int inFlight) {
		int k = 0;
		if (asked < tags.length && asked - taken < inFlight) {
			int m = Math.min(n, tags.length - asked);
			for (; k < m; k++) {
				int part = asked;
				q.act(now, new Plan.Read(tags[part], land.readColumns(bx, bz, part), land.below, land.above));
				asked++;
			}
		}
		return k;
	}

	/** The next ring's answer taken in if it has come: its part, or -1 (none asked and not taken, or not answered yet). */
	public int takeNext(int bx, int bz) {
		Columns.Answer a;
		if (taken < asked && (a = Columns.take(tags[taken])) != null) {
			int part = taken;
			lastMeter = land.takeIn(a, bx, bz, part);
			taken++;
			return part;
		}
		return -1;
	}

	/** What the Rust's meter counted the last answer taken in at. */
	public long lastMeter() {
		return lastMeter;
	}

	/**
	 * Once every ring is in and the land is not done: the ring asked again taken in if answered (or put back if lost), and the next
	 * ring with columns still not loaded asked again, until none is left or the land is given up on (past `landBy`, or stalled:
	 * nothing more for `patience` and `stallOk` says enough is in); then the land is done. Returns what it cost the stage.
	 */
	public double retry(Plan q, float now, int bx, int bz, float landBy, BooleanSupplier stallOk) {
		if (taken != tags.length || land.done) {
			return 0.0;
		}
		double spent = 0.0;
		// (the columns the world had not loaded yet, as at a target far off in the far terrain, its chunks only forceloaded as the
		// strike began: asked again a ring at a time, the rings in turn, until it has, and the land's work waits for them, its
		// changes going in late as they come; given up on long after the burst)
		if (retry != null) {
			Columns.Answer a = Columns.take(retry.tag);
			if (a != null) {
				land.takeIn(a, bx, bz, retry.part);
				retry = null;
				spent += 300.0;
			} else if (now > retry.since + 3.0f) {
				// (the answer lost: its columns asked again later)
				land.missing.set(retry.part, retry.cols);
				retry = null;
			}
		}
		int nleft = unloaded();
		if (left >= 0 && nleft < left) {
			came = now;
		}
		left = nleft;
		// (the crater's land in and nothing more coming for a while, as land that will not load past the edge of what the world
		// has: the rest left out, not the whole of the land held back for it)
		boolean stalled = now - came > patience && stallOk.getAsBoolean();
		if (nleft == 0) {
			land.done = true;
		} else if (now > landBy || stalled) {
			Log.detail(LOG, name + ": {} columns of the land never loaded; the terrain left out there", nleft);
			land.done = true;
		} else if (retry == null && now >= rat) {
			int n = land.missing.size();
			int part = -1;
			for (int j = 0; j < n; j++) {
				int p = (rnext + j) % n;
				if (!land.missing.get(p).isEmpty()) {
					part = p;
					break;
				}
			}
			if (part >= 0) {
				List<int[]> cols = land.missing.get(part);
				land.missing.set(part, new ArrayList<>());
				int tag = Columns.newTag();
				int[] xz = new int[2 * cols.size()];
				for (int i = 0; i < cols.size(); i++) {
					xz[2 * i] = cols.get(i)[0];
					xz[2 * i + 1] = cols.get(i)[1];
				}
				q.act(now, new Plan.Read(tag, xz, land.below, land.above));
				retry = new Retry(tag, part, cols, now);
				rnext = part + 1;
				// (the next a little later: the world given time to load them)
				rat = now + 0.1f;
				spent += 150.0;
			}
		}
		return spent;
	}

	/**
	 * How far out the land is in (every column within it read): out to the rings taken in, short of the first ring with columns the
	 * world had not loaded (those asked again, and the ring being asked).
	 */
	public double ready() {
		if (land.done) {
			return Double.POSITIVE_INFINITY;
		}
		double r = taken == 0 ? 0.0 : land.readReach(taken - 1);
		int first = Integer.MAX_VALUE;
		for (int i = 0; i < land.missing.size(); i++) {
			if (!land.missing.get(i).isEmpty()) {
				first = i;
				break;
			}
		}
		if (retry != null) {
			first = Math.min(first, retry.part);
		}
		if (first == Integer.MAX_VALUE) {
			return r;
		}
		double inner = first == 0 ? 0.0 : land.readReach(first - 1);
		return Math.min(r, inner - 1.0);
	}

	/** Columns still not loaded. */
	public int unloaded() {
		int n = 0;
		for (List<int[]> m : land.missing) {
			n += m.size();
		}
		return n + (retry != null ? retry.cols.size() : 0);
	}
}
