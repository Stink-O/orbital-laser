package dev.orbital.world;

import dev.orbital.Blocks;
import com.mojang.logging.LogUtils;
import dev.orbital.world.edit.ActiveEdit;
import dev.orbital.world.edit.FinishBatch;
import dev.orbital.world.edit.Oracle;
import dev.orbital.world.edit.Resend;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.slf4j.Logger;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Block edits made straight into the world's chunk sections, far faster than `fill`: the Java side of the fork's
 * `world.edit-blocks` and of the Rust mod's edit queue and pacing (lib.rs's `edit`, pace.rs). See `Blocks` for what an
 * edit means. Edits wait in order and go in as fast as they are due while the game keeps up; while it falls behind (the
 * frames or the ticks running long) fewer go in a tick, down to a floor. Each changed chunk's light is worked out again
 * once and the chunk is sent whole to the players who see it.
 *
 * Callers: `Strike` (submit from a plan's `Plan.Edit` act, `cancel` and `pending` per strike, `tick` once a server tick after the
 * strikes' turn), the lasers' hands that land pieces, `client/FramePace` (`frame`), `EqClient` and `FoldWarp` (`hidden`). Each tick
 * also runs the strikes' sweeps for what they left hanging (`Leftovers.tick`), whose finds come back here as an edit.
 */
public final class BlockEdits {
	private BlockEdits() {}

	private static final Logger LOG = LogUtils.getLogger();
	/** The most pace units (`Pace.cost`) of urgent edits a tick, whatever the frame time; how far behind (ticks) dressing is dropped. */
	private static final int URGENT_UNITS = 64;
	private static final long SHED_LATE = 30;
	private static final int SHED_PER_TICK = 48;
	private static final int EDIT_RUNS_TICK = 16_000;
	/** Time a tick may spend making edits (past it, no further edit starts, and a big one stops where it is until next tick). */
	private static final long TICK_NANOS = 12_000_000L;
	private static final long URGENT_TICK_NANOS = 20_000_000L;
	/** An urgent edit that yields (`Blocks.yields`) stops once the mod's tick has run this long, after this much of its own at least. */
	public static final long YIELD_TICK_NANOS = 16_000_000L;
	private static final long URGENT_MIN_NANOS = 4_000_000L;
	/** A tick of the engine's own work longer than this is logged (what in it took the time). */
	private static final long SLOW_TICK_NANOS = 25_000_000L;
	/** Frames reported this recently mean a client is drawing in this process (single player): pace by them, not by ticks. */
	private static final long FRAMES_FRESH_NANOS = 2_000_000_000L;

	/** Frame pacing (single player) and tick pacing (a dedicated server, or no frames seen lately). */
	private static final Pace FRAMES = new Pace(0.025f, 0.018f);
	private static final Pace TICKS = new Pace(0.040f, 0.030f);
	private static volatile long lastFrameNanos = Long.MIN_VALUE;
	/** Until when (System.nanoTime) the land being edited is hidden from the player (`hidden`). */
	private static volatile long hiddenUntil = Long.MIN_VALUE;
	/**
	 * Whether the edits are hidden with a wider budget than `Pace.HIDDEN` now (the Orrery's hold: `hidden(on, units)`): the chunk packets
	 * may then go out faster too (`Resend`), since the player is shown the old land over them.
	 */
	public static boolean hiddenWide() {
		return hiddenUnits > Pace.HIDDEN && System.nanoTime() < hiddenUntil;
	}

	/** The cost units a tick lets through while the edits are hidden (`hidden`). */
	private static volatile int hiddenUnits = Pace.HIDDEN;

	/** TEST HOOK (src/gametest, LandFirstTests): told of every edit that asks to be kept for chunks not loaded (`Blocks.keepLate`) as it is submitted. */
	public static volatile java.util.function.Consumer<Blocks> WATCH;

	private static final class Item {
		final Object owner;
		final ActiveEdit edit;
		final Blocks blocks;
		final int cost;
		final long due;
		final long dueNanos = System.nanoTime();

		Item(Object owner, ServerLevel level, Blocks blocks, long due) {
			this.owner = owner;
			this.blocks = blocks;
			this.edit = new ActiveEdit(level, blocks);
			// (what it changes, told to its strike's last sweep for what is left hanging: Leftovers)
			this.edit.track = Leftovers.trackFor(owner, blocks);
			this.cost = Pace.cost(blocks);
			this.due = due;
		}
	}

	private static final ArrayList<Item> LANDING = new ArrayList<>();
	/** Urgent edits (ahead of everything in QUEUE, in the order they came) and the rest (in the order they came). */
	private static final ArrayDeque<Item> URGENT = new ArrayDeque<>();
	private static final ArrayDeque<Item> QUEUE = new ArrayDeque<>();
	private static MinecraftServer server;
	private static boolean edited;
	private static long editTicks;
	private static long late;
	private static long lateNanos;
	private static long editNanos, capRuns, capTime, capCarry, ticksEdited;
	/** The urgent edits that yield to the tick (`Blocks.yields`): how many, and how long after they were due they went in (wall time). */
	private static long yielded, yieldLate, yieldLateSum;
	private static long firstNanos = Long.MAX_VALUE;
	private static int shed;
	private static boolean statsDue;
	/** The last tick (`editTicks`) an edit went in; the summary waits this many ticks with none (and no strike on). */
	private static long lastEditedTick;
	/** Ticks the edits were paced because the heap was short (HeapPressure), for the log. */
	private static long heapShortTicks;
	private static long cmdTasksSeen;
	private static final long SUMMARY_QUIET_TICKS = 40;

	/** A frame of `seconds` was drawn (the client's frame hook, on the render thread). */
	public static void frame(float seconds) {
		lastFrameNanos = System.nanoTime();
		FRAMES.frame(seconds);
		if (PaceTrace.ON) {
			PaceTrace.frame((long) (seconds * 1e9));
		}
	}

	/**
	 * Whether the client in this process shows the player the old land over what the edits change (the Earthquake's hold: `EqClient`,
	 * each frame; the Fold's over FD_HIDDEN: `FoldWarp`): while it does, the edits are paced as `Pace.tick`'s `hidden`, the frames not judged, as lib.rs sets pace.rs's
	 * `hidden` to the hold. Lapses by itself half a second after the last frame that said so (the strike over, the game left).
	 * Single player only: a dedicated server paces by its ticks, which the hold does nothing for.
	 */
	public static void hidden(boolean on) {
		hidden(on, Pace.HIDDEN);
	}

	/**
	 * As `hidden(on)`, with the budget a tick lets through while it lasts: `units` (never less than `Pace.HIDDEN`). The Orrery's swap
	 * lays down far more land than the Earthquake's hidden span does, in the 2.5 s it is hidden for (its old land out of the whole disc, the craters, the
	 * burnt ring, the islands, the star), which `Pace.HIDDEN` a tick let in 4 s late (measured 2026-12-11),
	 * so the hold waited past the flash it is hidden under.
	 */
	public static void hidden(boolean on, int units) {
		hiddenUnits = Math.max(units, Pace.HIDDEN);
		hiddenUntil = on ? System.nanoTime() + 500_000_000L : Long.MIN_VALUE;
	}

	/**
	 * Queue `blocks` for `level`, due now, for the strike `owner` (any object identifying it: `pending` and `cancel` take
	 * the same). Made in the order queued.
	 */
	public static void submit(ServerLevel level, Blocks blocks, Object owner) {
		if (blocks.keepLate && WATCH != null) {
			WATCH.accept(blocks);
		}
		if (blocks.later != null && blocks.urgent && Float.isNaN(blocks.landing)) {
			splitLater(level, blocks, owner);
			return;
		}
		if (blocks.runs.isEmpty()) {
			if (blocks.made != null) {
				blocks.made.run();
			}
			return;
		}
		Item it = new Item(owner, level, blocks, editTicks);
		if (!Float.isNaN(blocks.landing)) {
			// (a landed piece's blocks in on the tick it lands, whatever waits)
			LANDING.add(it);
		} else if (blocks.urgent) {
			// (ahead of all that aren't urgent, behind the urgent already waiting)
			URGENT.addLast(it);
		} else {
			QUEUE.addLast(it);
		}
	}

	/**
	 * An urgent edit with columns that may wait (`Blocks.later`): those columns' runs (in their order) queued as an edit that is not
	 * urgent, behind the rest, so the tick they are due in is not made longer by them; its `made` runs once both have gone in.
	 */
	private static void splitLater(ServerLevel level, Blocks blocks, Object owner) {
		Blocks now = blocks.like(), after = blocks.like();
		after.urgent = false;
		// (both keep the whole palette and filters, so a run's indices stand as they are; a column's test asked once for its runs)
		now.palette.addAll(blocks.palette);
		now.filters.addAll(blocks.filters);
		after.palette.addAll(blocks.palette);
		after.filters.addAll(blocks.filters);
		int lx = Integer.MIN_VALUE, lz = Integer.MIN_VALUE;
		Blocks to = now;
		for (Blocks.Run r : blocks.runs) {
			if (r.x() != lx || r.z() != lz) {
				lx = r.x();
				lz = r.z();
				to = blocks.later.later(lx, lz) ? after : now;
			}
			to.runs.add(r);
		}
		Runnable made = blocks.made;
		if (made != null) {
			int[] left = {(now.runs.isEmpty() ? 0 : 1) + (after.runs.isEmpty() ? 0 : 1)};
			Runnable one = () -> {
				if (--left[0] == 0) {
					made.run();
				}
			};
			now.made = one;
			after.made = one;
			if (left[0] == 0) {
				made.run();
				return;
			}
		}
		if (!now.runs.isEmpty()) {
			submit(level, now, owner);
		}
		if (!after.runs.isEmpty()) {
			submit(level, after, owner);
		}
	}

	/** TEST HOOK (src/gametest): how many edits are waiting, whoever's (the landing ones and the queue). */
	public static int waiting() {
		return LANDING.size() + URGENT.size() + QUEUE.size() + Resend.inFlight() + Oracle.pending() + FinishBatch.due();
	}

	/** Whether no edit waits to go in this tick (none landing, urgent or queued): the leftover sweep may take longer then. */
	static boolean editsIdle() {
		return LANDING.isEmpty() && URGENT.isEmpty() && QUEUE.isEmpty();
	}

	/** Whether any of `owner`'s edits are still waiting (or any chunk an edit changed still waits for its finish: FinishBatch). */
	public static boolean pending(Object owner) {
		if (!FinishBatch.idle()) {
			return true;
		}
		for (ArrayDeque<Item> q : List.of(URGENT, QUEUE)) {
			for (Item i : q) {
				if (mine(i, owner)) {
					return true;
				}
			}
		}
		for (Item i : LANDING) {
			if (mine(i, owner)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Drop `owner`'s waiting edits (except those marked `cleanup`, which go in now, and one already part made, which is finished: a
	 * chunk left with some of its runs in and never finished keeps heightmaps, sky light and the client's copy that the blocks do not
	 * say).
	 */
	public static void cancel(Object owner) {
		ArrayList<Item> keep = new ArrayList<>();
		for (Item i : LANDING) {
			if (mine(i, owner) && (i.blocks.cleanup || i.edit.started())) {
				keep.add(i);
			}
		}
		LANDING.removeIf(i -> mine(i, owner));
		for (ArrayDeque<Item> q : List.of(URGENT, QUEUE)) {
			for (Iterator<Item> it = q.iterator(); it.hasNext();) {
				Item i = it.next();
				if (mine(i, owner)) {
					it.remove();
					if (i.blocks.cleanup || i.edit.started()) {
						keep.add(i);
					}
				}
			}
		}
		for (Item i : keep) {
			// (what must still be done goes in at once, whole)
			i.edit.runAll();
			made(i);
		}
		LateEdits.drop(owner); // [land first] (what it kept for chunks not loaded goes with it, the kept edits' too)
		// (and its chunks finished now, not at the next tick's edits)
		FinishBatch.flush();
	}

	/** The edit has gone into the world (what its owner counts: `Blocks.made`). */
	private static void made(Item i) {
		if (i.blocks.keepLate) {
			// [land first] (the runs whose chunks were not loaded are kept for them: LateEdits)
			LateEdits.keep(i.edit.level(), i.owner, i.blocks, i.edit.lateRuns(), editTicks);
		}
		if (i.blocks.made != null) {
			i.blocks.made.run();
		}
	}

	private static boolean mine(Item i, Object owner) {
		return i.owner == owner || (owner != null && owner.equals(i.owner));
	}

	/** Called every server tick, after the strikes have queued theirs: makes what is due, within the pace. */
	public static void tick(MinecraftServer s) {
		if (server != s) {
			// (a different game: nothing of the last one's goes on)
			server = s;
			LANDING.clear();
			URGENT.clear();
			QUEUE.clear();
			Resend.clear();
			DhLod.clear();
			VoxyLod.clear();
			Oracle.clear();
			FinishBatch.clear();
			dev.orbital.world.edit.LightGuard.clear();
			LateEdits.clear();
			edited = false;
			late = 0;
			shed = 0;
		}
		// (chunks the light thread skipped light in: their light sources queued again; LightGuard)
		dev.orbital.world.edit.LightGuard.repair(s);
		// (the strikes' sweeps for what they left hanging, a few ms of them; what one finds is queued as an edit below)
		Leftovers.tick(s);
		// [land first] (cuts kept for chunks that were not loaded: queued as edits the tick their chunk is)
		LateEdits.tick(s, editTicks);
		if (!LANDING.isEmpty()) {
			for (Item i : LANDING) {
				i.edit.runAll();
				made(i);
			}
			LANDING.clear();
			// (the landed pieces' chunks finished here, outside the tick's time caps, as they were when each finished its own)
			FinishBatch.flush();
		}
		long tickStart = System.nanoTime();
		// [forceload] the time caps cut while the server's own ticks run long (TickLoad: 1 while it keeps up)
		long tickNanos = TickLoad.scale(TICK_NANOS, 2_000_000L), urgentNanos = TickLoad.scale(URGENT_TICK_NANOS, 3_000_000L);
		long yieldNanos = TickLoad.scale(YIELD_TICK_NANOS, 3_000_000L), urgentMin = TickLoad.scale(URGENT_MIN_NANOS, 1_000_000L);
		boolean fresh = System.nanoTime() - lastFrameNanos < FRAMES_FRESH_NANOS;
		Pace pace = fresh ? FRAMES : TICKS;
		if (!fresh) {
			TICKS.frame(s.getCurrentSmoothedTickTime() / 1000f);
		}
		boolean hidden = fresh && System.nanoTime() < hiddenUntil;
		// (a short heap paces the edits as long frames do: the same edits, spread over more ticks; HeapPressure)
		boolean heapShort = HeapPressure.PACE && HeapPressure.isShort();
		if (heapShort && (!QUEUE.isEmpty() || !URGENT.isEmpty())) {
			heapShortTicks++;
		}
		int budget = pace.tick(edited || !QUEUE.isEmpty() || !URGENT.isEmpty(), hidden, heapShort);
		if (hidden && budget == Pace.HIDDEN) {
			budget = hiddenUnits;
		}
		long start = System.nanoTime();
		int urgent = 0;
		int dropped = 0;
		// the urgent edits first, whatever the budget (up to URGENT_UNITS a tick)
		while (!URGENT.isEmpty()) {
			Item i = URGENT.peekFirst();
			long until = start + urgentNanos;
			if (i.blocks.yields) {
				// (the mod's whole tick, the stages and commands before these edits with it, YIELD_TICK_NANOS at the most. Lifting
				// it for an edit already a quarter second behind was tried: the ticks went back to 60 ms, and in a heavy game the cut
				// was as late with it as without)
				until = Math.min(until, Math.max(start + urgentMin, dev.orbital.Strike.tickStartNanos() + yieldNanos));
			}
			// (FinishBatch.clock: the time with the chunk finishes owed, which go in after the edits, counted)
			if ((urgent + i.cost > URGENT_UNITS && urgent > 0) || FinishBatch.clock() > until) {
				break;
			}
			late = Math.max(late, editTicks - i.due);
			// (the log's wall times count the urgent edits too: with none of the others the line said the run took -9.2e9 s)
			lateNanos = Math.max(lateNanos, System.nanoTime() - i.dueNanos);
			firstNanos = Math.min(firstNanos, i.dueNanos);
			i.edit.run(until);
			if (!i.edit.done()) {
				break;
			}
			urgent += i.cost;
			URGENT.pollFirst();
			if (i.blocks.yields) {
				long lt = System.nanoTime() - i.dueNanos;
				yieldLate = Math.max(yieldLate, lt);
				yieldLateSum += lt;
				yielded++;
			}
			made(i);
		}
		// dressing that has fallen SHED_LATE behind is left out, not counted against the budget
		while (URGENT.isEmpty() && !QUEUE.isEmpty()) {
			Item i = QUEUE.peekFirst();
			if (!(i.blocks.shed && editTicks - i.due > SHED_LATE) || dropped >= SHED_PER_TICK) {
				break;
			}
			QUEUE.pollFirst();
			// (one carried over part made: what it changed is finished all the same)
			i.edit.abandon();
			dropped++;
		}
		shed += dropped;
		if (budget != Pace.NONE) {
			budget = Math.max(budget - urgent, Pace.FLOOR / 2);
		}
		int n = Pace.release(budget, QUEUE.stream().takeWhile(i -> !(i.blocks.shed && editTicks - i.due > SHED_LATE)).mapToInt(i -> i.cost).iterator());
		int made = 0;
		int runs = 0;
		while (made < n && !QUEUE.isEmpty()) {
			Item i = QUEUE.peekFirst();
			if (i.blocks.shed && editTicks - i.due > SHED_LATE) {
				break;
			}
			if ((made > 0 || urgent > 0) && (FinishBatch.clock() - start > tickNanos || runs + i.edit.runsLeft() > EDIT_RUNS_TICK)) {
				if (FinishBatch.clock() - start > tickNanos) {
					capTime++;
				} else {
					capRuns++;
				}
				break;
			}
			runs += i.edit.runsLeft();
			late = Math.max(late, editTicks - i.due);
			lateNanos = Math.max(lateNanos, System.nanoTime() - i.dueNanos);
			firstNanos = Math.min(firstNanos, i.dueNanos);
			i.edit.run(start + tickNanos);
			if (!i.edit.done()) {
				// (carried on next tick, first)
				made++;
				capCarry++;
				break;
			}
			QUEUE.pollFirst();
			made(i);
			made++;
		}
		// (every chunk the tick's edits changed finished once, with all their changes, as far as the tick's edit time goes: FinishBatch;
		// nothing reads the land between)
		FinishBatch.flush(start + (urgent > 0 ? Math.max(urgentNanos, tickNanos) : tickNanos));
		edited = made > 0 || urgent > 0;
		if (edited) {
			ticksEdited++;
			editNanos += System.nanoTime() - start;
		}
		// (a strike's commands whose light checks went as a task a chunk count too: the summary says how many, CmdLight)
		boolean cmdLight = dev.orbital.world.edit.CmdLight.tasks != cmdTasksSeen;
		cmdTasksSeen = dev.orbital.world.edit.CmdLight.tasks;
		statsDue |= edited || cmdLight;
		if (edited || cmdLight) {
			lastEditedTick = editTicks;
		}
		editTicks++;
		// (what the edits changed goes out, a few chunks a tick; the long frames cut it, but not while the land is hidden: the chunks
		// go to the client behind the hold as the edits do)
		long afterEdits = System.nanoTime();
		if (PaceTrace.ON) {
			PaceTrace.tick(dev.orbital.Plan.clock, fresh, pace.state(), pace.slow(), hidden, budget, urgent, n, made, QUEUE.size(), URGENT.size(), Resend.inFlight(),
					afterEdits - start);
		}
		Resend.tick(s, (pace.slow() || heapShort) && !hidden);
		// (Distant Horizons told of the chunks that went out, once they have settled: DhLod)
		DhLod.tick();
		// (and Voxy, in a game on this machine: VoxyLod)
		VoxyLod.tick();
		long afterSends = System.nanoTime();
		Oracle.tick(s, QUEUE.isEmpty() && URGENT.isEmpty() && LANDING.isEmpty() && FinishBatch.idle());
		long end = System.nanoTime();
		if (end - tickStart > SLOW_TICK_NANOS) {
			dev.orbital.Log.detail(LOG, "block edits: a slow tick, {} ms (edits {} ms, of it chunk finishes {} ms for {} chunks; sends {} ms, oracle {} ms; {} in flight)", (end - tickStart) / 1_000_000,
				(afterEdits - tickStart) / 1_000_000, FinishBatch.lastFlushNanos / 1_000_000, FinishBatch.lastFlushChunks, (afterSends - afterEdits) / 1_000_000, (end - afterSends) / 1_000_000,
				Resend.inFlight());
		}
		// (the engine's summary once a run: the strikes over, nothing waiting or in flight and no edit for a while; not each time the
		// queue runs dry, which a strike's trickle of edits does nearly every tick)
		if (statsDue && QUEUE.isEmpty() && URGENT.isEmpty() && LANDING.isEmpty() && Resend.inFlight() == 0 && Oracle.pending() == 0 && FinishBatch.idle()
				&& editTicks - lastEditedTick > SUMMARY_QUIET_TICKS && dev.orbital.Strike.count() == 0) {
			statsDue = false;
			dev.orbital.Log.detail(LOG, "block edit engine: edit ticks {} ({} ms in them; stopped by time {}, by runs {}, carried over {}); {}; {} finishes took {} ms ({}), {} checkBlocks and {} propagateLightSources queued ({} chunks unloaded before their finish, left out); {}; {}; {}; {}; paced for a short heap {} ticks ({})", ticksEdited, editNanos / 1_000_000, capTime, capRuns, capCarry, Resend.stats(), ActiveEdit.finishes,
				ActiveEdit.finishNanos / 1_000_000, FinishBatch.stats(), ActiveEdit.checkBlocksQueued(), ActiveEdit.propagateQueued, ActiveEdit.unloadedFinishes, Oracle.stats(), dev.orbital.world.edit.ColumnFix.ways(), dev.orbital.world.edit.CmdLight.stats(), dev.orbital.world.edit.LightGuard.stats(), heapShortTicks, HeapPressure.describe());
			if (yielded > 0) {
				dev.orbital.Log.detail(LOG, "block edit engine: {} urgent edits that yield to the tick went in {} ms after they were due on average, {} ms at the most", yielded,
					yieldLateSum / yielded / 1_000_000, yieldLate / 1_000_000);
			}
		}
		if (QUEUE.isEmpty() && URGENT.isEmpty() && late > 0) {
			dev.orbital.Log.detail(LOG, "block edits paced: the last went in {} s late ({} s of wall time; the whole run took {} s of wall time)", String.format("%.2f", late * 0.05f),
				String.format("%.2f", lateNanos / 1e9), String.format("%.2f", (System.nanoTime() - firstNanos) / 1e9));
			late = 0;
			lateNanos = 0;
			firstNanos = Long.MAX_VALUE;
		}
		if (PaceTrace.ON && QUEUE.isEmpty() && URGENT.isEmpty()) {
			// (the trace's last lines written out while nothing waits: it is flushed only every 20 lines otherwise)
			PaceTrace.flush();
		}
		if (QUEUE.isEmpty() && URGENT.isEmpty() && shed > 0) {
			dev.orbital.Log.detail(LOG, "block edits paced: {} edits of dressing left out, too far behind", shed);
			shed = 0;
		}
	}
}
