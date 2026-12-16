package dev.orbital.skybreak;

import static dev.orbital.skybreak.SbMesh.SB_SH;
import static dev.orbital.skybreak.SbMesh.SB_SW;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.skybreak.SbCol.Col;
import dev.orbital.land.Land.KindOf;
import dev.orbital.world.Columns;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import dev.orbital.util.RustMath;

/**
 * The panes as the strike goes on (sb_lodge.rs's `Lodge`, `sb_tick`): each pane's ground asked as it fires, its pose settled
 * long before it breaks free, its blocks read and laid from when it hits, a chunk at a time (`SbShard.chunk`), the pass told
 * when all of them are in so it can stop drawing the pane.
 */
final class SbLodge {
	/** The blocks read under each column's top. */
	private static final int SB_BELOW = 30;
	/** A stage's work on the blocks, counted; how many chunks a read asks at a time, how many reads may be out at once, and how many chunks may wait to go in. */
	private static final long SB_TICK = 9_500_000;
	private static final int SB_LOT = 12;
	private static final int SB_FLIGHT = 3;
	private static final int SB_QUEUE = 48;
	/** What share of the ground under a pane must have answered for it to settle; how long it is held back each time it hasn't; how late it may land at most. */
	private static final double SB_LOADED = 0.6;
	private static final float SB_HOLD = 1.6f;
	private static final float SB_LATEST = SbMesh.SB_HEAL - 5.0f;
	/** A chunk not loaded yet as its blocks are wanted is asked again later, until this (then left out). */
	private static final float SB_GIVE_UP = SbMesh.SB_LEN - 8.0f;

	private enum Step {
		IDLE, ASKED, SETTLED, BUILDING, DONE, FAILED
	}

	/** Chunks of it asked of the world together. */
	private static final class Lot {
		int shard;
		int tag;
		float asked;
		List<int[]> chunks;
		int next;
		Columns.Answer read;
		KindOf[] kinds;
		boolean answered;
	}

	final List<SbShard> shards;
	final int seed;
	final boolean terrain;
	final double[] me;
	/** The target's ground point in the world. */
	final double[] at;
	private final Supplier<double[]> player;
	private final Step[] stage;
	private final int[] askTag;
	private final float[] askAt;
	private final int[] askedCols[];
	private final List<List<int[]>> todo = new ArrayList<>();
	private final int[] next;
	private final int[] made;
	private final int[] sent;
	private final int[] lost;
	private final ArrayDeque<Lot> lots = new ArrayDeque<>();
	int landed;

	SbLodge(List<SbShard> shards, int seed, boolean terrain, double[] me, double[] at, Supplier<double[]> player) {
		this.shards = shards;
		this.seed = seed;
		this.terrain = terrain;
		this.me = me;
		this.at = at;
		this.player = player;
		int n = shards.size();
		stage = new Step[n];
		java.util.Arrays.fill(stage, Step.IDLE);
		askTag = new int[n];
		askAt = new float[n];
		askedCols = new int[n][];
		for (int i = 0; i < n; i++) {
			todo.add(new ArrayList<>());
		}
		next = new int[n];
		made = new int[n];
		sent = new int[n];
		lost = new int[n];
	}

	/** The stages that settle the panes and bring them in, from as it fires. */
	static void plan(Plan p, SbLodge l) {
		SbUtil.later(p, 0.15f, q -> tick(q, l, 0.15f));
	}

	/** A stage a tick while there is anything to do. */
	private static void tick(Plan q, SbLodge w, float now) {
		boolean more;
		int bx = q.bx, bz = q.bz, gy = q.by + 1;
		for (int i = 0; i < w.shards.size(); i++) {
			if (SbUtil.Meter.spent() > 2_000_000) {
				break;
			}
			SbShard s = w.shards.get(i);
			float tr = s.tr, hit = s.hit;
			switch (w.stage[i]) {
				case IDLE -> {
					int tag = Columns.newTag();
					int[] cols = s.askedCols(bx, bz);
					q.act(now, new Plan.Survey(tag, cols));
					w.askTag[i] = tag;
					w.askAt[i] = now;
					w.askedCols[i] = cols;
					w.stage[i] = Step.ASKED;
				}
				case ASKED -> {
					int tag = w.askTag[i];
					float at = w.askAt[i];
					boolean late = now + 0.3f > tr - SbMesh.SB_SAG - 1.4f;
					SbShard.Ground gr;
					int[] gnd = Columns.ground(tag);
					if (gnd != null) {
						gr = s.groundOf(w.askedCols[i], gnd, Columns.water(tag), bx, bz, gy);
					} else {
						gr = new SbShard.Ground(null, 0.0);
					}
					if (gr.share() < SB_LOADED) {
						if (late && s.hit + SB_HOLD <= SB_LATEST) {
							s.tr += SB_HOLD;
							s.hit += SB_HOLD;
							q.act(now, new Plan.Words(SB_SH + i * SB_SW, s.words(0.0)));
							w.stage[i] = Step.IDLE;
						} else if (late) {
							w.fail(q, i, now, "its land never loaded");
							SbPlan.paneEvents(q, i, s.tr, s.hit, s.foot, s.size(), w.me, w.at, w.seed, false);
						} else if (now > at + 1.5f) {
							w.stage[i] = Step.IDLE;
						}
						continue;
					}
					if (gr.bed() == null) {
						w.fail(q, i, now, "its land never loaded");
						continue;
					}
					double gs = gr.bed()[0];
					s.setPose(gs, gr.bed()[1], gr.bed()[2]);
					s.litter(w.seed);
					w.todo.set(i, s.chunks(bx, bz));
					q.act(now, new Plan.Words(SB_SH + i * SB_SW, s.words(0.0)));
					SbPlan.log("skybreak: pane " + i + " comes down at " + RustMath.fmt(w.at[0] + s.foot[0], 0) + " " + RustMath.fmt(w.at[1] + gs, 0) + " "
							+ RustMath.fmt(w.at[2] + s.foot[2], 0) + " at " + RustMath.fmt(hit, 1) + " s");
					SbPlan.paneEvents(q, i, s.tr, s.hit, s.foot, s.size(), w.me, w.at, w.seed, w.terrain);
					w.stage[i] = w.terrain ? Step.SETTLED : Step.FAILED;
				}
				case SETTLED -> {
					if (now >= hit + SbMesh.SB_SETTLE) {
						double[] pl = w.player.get();
						double[] p = pl != null ? new double[] {pl[0] - w.at[0], pl[1] - w.at[1], pl[2] - w.at[2]} : w.me;
						if (s.nearPlayer(p)) {
							w.fail(q, i, now, "the player is there");
							w.todo.get(i).clear();
						} else {
							w.stage[i] = Step.BUILDING;
						}
					}
				}
				case BUILDING -> {
					boolean lotted = false;
					for (Lot lt : w.lots) {
						lotted |= lt.shard == i;
					}
					if (w.next[i] >= w.todo.get(i).size() && w.sent[i] >= w.made[i] && !lotted) {
						int lost = w.lost[i];
						q.act(now, new Plan.Words(SB_SH + i * SB_SW + 14, new int[] {Float.floatToRawIntBits(lost > 0 ? -1.0f : Math.max(now, 1.0f))}));
						w.stage[i] = Step.DONE;
						w.landed++;
						SbPlan.log("skybreak: pane " + i + " in the world " + RustMath.fmt(now - hit, 1) + " s after it hit, " + w.made[i] + " chunks"
								+ (lost > 0 ? ", " + lost + " never loaded (it stays drawn)" : ""));
					}
				}
				default -> {
				}
			}
		}
		int waiting = 0;
		for (int i = 0; i < w.shards.size(); i++) {
			waiting += w.made[i] - w.sent[i];
		}
		int held = 0;
		for (Lot l : w.lots) {
			held += l.chunks.size() - l.next;
		}
		if (w.lots.size() < SB_FLIGHT && waiting + held < SB_QUEUE) {
			for (int i = 0; i < w.shards.size(); i++) {
				if (w.stage[i] == Step.BUILDING && w.next[i] < w.todo.get(i).size()) {
					int end = Math.min(w.next[i] + SB_LOT, w.todo.get(i).size());
					List<int[]> chunks = new ArrayList<>(w.todo.get(i).subList(w.next[i], end));
					w.next[i] = end;
					int[] columns = new int[chunks.size() * 256 * 2];
					int k = 0;
					for (int[] c : chunks) {
						for (int j = 0; j < 256; j++) {
							columns[k++] = c[0] + (j & 15);
							columns[k++] = c[1] + (j >> 4);
						}
					}
					int tag = Columns.newTag();
					SbUtil.Meter.spend(40L * (columns.length / 2));
					q.act(now, new Plan.Read(tag, columns, SB_BELOW, 1));
					Lot lot = new Lot();
					lot.shard = i;
					lot.tag = tag;
					lot.asked = now;
					lot.chunks = chunks;
					w.lots.addLast(lot);
					break;
				}
			}
		}
		int seed = w.seed;
		while (SbUtil.Meter.spent() < SB_TICK) {
			Lot lot = w.lots.peekFirst();
			if (lot == null) {
				break;
			}
			if (!lot.answered) {
				Columns.Answer a = Columns.take(lot.tag);
				if (a != null) {
					lot.kinds = SbCol.kinds(a.palette());
					SbUtil.Meter.spend(2_000 + 4_000L * a.palette().size());
					lot.read = a;
					lot.answered = true;
				} else if (now > lot.asked + 3.5f) {
					lot.answered = true;
				} else {
					break;
				}
			}
			int[] ch = lot.chunks.get(lot.next);
			int x0 = ch[0], z0 = ch[1];
			int i = lot.shard;
			Col[] read = null;
			int base = lot.next * 256;
			if (lot.read != null) {
				SbUtil.Meter.spend(4_000);
				read = new Col[256];
				for (int j = 0; j < 256; j++) {
					read[j] = SbCol.columnOf(lot.read, base + j, lot.kinds);
				}
			}
			boolean unloaded = true;
			if (lot.read != null) {
				int unknown = 0;
				for (int j = 0; j < 256; j++) {
					if (!lot.read.known(base + j)) {
						unknown++;
					}
				}
				unloaded = unknown > 128;
			}
			lot.next++;
			if (lot.next >= lot.chunks.size()) {
				w.lots.pollFirst();
			}
			if (unloaded) {
				SbUtil.Meter.spend(30_000);
				if (now < SB_GIVE_UP) {
					w.todo.get(i).add(new int[] {x0, z0});
				} else if (w.shards.get(i).inChunk(x0, z0, bx, bz)) {
					w.lost[i]++;
				}
				continue;
			}
			Blocks b = w.shards.get(i).chunk(x0, z0, bx, bz, gy, seed, read);
			b.cleanup = true;
			b.clearOfPlayer = true;
			final int pi = i;
			b.made = () -> w.sent[pi]++;
			w.made[i]++;
			q.act(now, new Plan.Edit(b));
		}
		more = false;
		for (Step s : w.stage) {
			more |= s != Step.DONE && s != Step.FAILED;
		}
		more |= !w.lots.isEmpty();
		// (a pane that cannot finish (the strike is long over) is left drawn rather than holding the strike open: the Rust's strike ends by its own length)
		if (more && now > SbMesh.SB_LEN + 30.0f) {
			SbPlan.log("skybreak: the panes' stage gave up at " + RustMath.fmt(now, 1) + " s");
			more = false;
		}
		if (more) {
			float t = now + 0.05f;
			SbUtil.later(q, t, qq -> tick(qq, w, t));
		}
	}

	/** No blocks for pane i: it stays drawn. */
	private void fail(Plan q, int i, float now, String why) {
		stage[i] = Step.FAILED;
		if (terrain) {
			q.act(now, new Plan.Words(SB_SH + i * SB_SW + 14, new int[] {Float.floatToRawIntBits(-1.0f)}));
		}
		SbPlan.log("skybreak: pane " + i + " stays drawn: " + why);
	}
}
