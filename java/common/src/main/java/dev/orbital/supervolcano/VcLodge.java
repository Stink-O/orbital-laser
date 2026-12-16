package dev.orbital.supervolcano;

import static dev.orbital.supervolcano.VcSlab.VL_EASE;

import com.mojang.logging.LogUtils;
import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.supervolcano.VcLand.Col;
import dev.orbital.supervolcano.VcSlab.Site;
import dev.orbital.supervolcano.VcSlab.Slab;
import dev.orbital.world.Columns;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.slf4j.Logger;
import dev.orbital.util.RustMath;

/**
 * The plates, shared by the mount's tables, the stages that land them and the land's work (which leaves them alone): vc_lodge.rs's
 * `Lodge`, `vl_plan`, `vl_tick`. Each plate's ground is asked from 19.5 s (a small survey), its pose settled before its last seconds,
 * its blocks laid from when it hits, a chunk at a time with what a read says stands there.
 *
 * Deviation: the Rust's `Act::Cleanup` (a stopped strike finishing a half-built plate: `vl_finish`) has no Java counterpart and is
 * left out; the stage's clock is the time it was due (the Rust takes the later of that and the strike's clock).
 */
public final class VcLodge {
	private static final Logger LOG = LogUtils.getLogger();

	/** Where the pass reads them: a word a thrown plate (its place in the list and one), then VL_W words each. */
	public static final int VL_MAP = VcMount.VM_BASE + 7000;
	public static final int VL_BASE = VcMount.VM_BASE + 7100;
	public static final int VL_W = 16;
	public static final int VL_N = VcSlab.VL_N;
	public static final double VL_PATCH = VcSlab.VL_PATCH;
	/** A stage's work on the blocks, counted, and how many chunks a read asks at a time, in flight at a time, and may wait to go in. */
	private static final long VL_TICK = 9_500_000L;
	private static final int VL_LOT = 12;
	private static final int VL_FLIGHT = 3;
	private static final int VL_QUEUE = 48;
	private static final float VL_ASK = 19.5f;
	/** What share of a plate's ground must have answered for it to come down as blocks. */
	private static final double VL_LOADED = 0.96;

	public static List<Site> vlSites(int seed, double[] me) {
		return VcSlab.vlSites(seed, me);
	}

	public static List<int[]> vlPatch(double[] point, Site s) {
		return VcSlab.vlPatch(point, s);
	}

	private enum Step {
		IDLE, ASKED, SETTLED, BUILDING, DONE, FAILED
	}

	/** Chunks of it asked of the world together. */
	private static final class Lot {
		int slab;
		int tag;
		float asked;
		List<int[]> chunks;
		int next;
		Columns.Answer read;
		VcLand.Kinds kinds;
		boolean answered;
	}

	public final List<Site> sites;
	public List<Slab> slabs = new ArrayList<>();
	final int seed;
	final boolean terrain;
	final double[] me;
	final double[] vent;
	private final Supplier<double[]> live;
	private Step[] stage = new Step[0];
	private int[] askTag = new int[0];
	private float[] askAt = new float[0];
	private List<List<int[]>> todo = new ArrayList<>();
	private int[] next = new int[0];
	private int[] made = new int[0];
	private int[] sent = new int[0];
	private final ArrayDeque<Lot> lots = new ArrayDeque<>();
	public int landed;

	public VcLodge(List<Site> sites, int seed, boolean terrain, double[] me, double[] vent, Supplier<double[]> live) {
		this.sites = sites;
		this.seed = seed;
		this.terrain = terrain;
		this.me = me;
		this.vent = vent;
		this.live = live;
	}

	public void setSlabs(List<Slab> slabs) {
		int n = slabs.size();
		this.slabs = slabs;
		stage = new Step[n];
		java.util.Arrays.fill(stage, Step.IDLE);
		askTag = new int[n];
		askAt = new float[n];
		todo = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			todo.add(new ArrayList<>());
		}
		next = new int[n];
		made = new int[n];
		sent = new int[n];
	}

	/** Whether the land's work should leave column (wx, wz) from the vent alone. */
	public boolean covers(double wx, double wz) {
		for (int i = 0; i < slabs.size(); i++) {
			if (stage[i] != Step.FAILED && slabs.get(i).covers(wx, wz)) {
				return true;
			}
		}
		return false;
	}

	/** Whether any plate comes down near the chunk at (wx, wz) from the vent (its middle). */
	public boolean near(double wx, double wz) {
		for (Slab s : slabs) {
			if (StrictMath.hypot(s.foot[0] - wx, s.foot[2] - wz) < 260.0) {
				return true;
			}
		}
		return false;
	}

	/** The pass's words: {the map (which plates), the plates' words, each where it stands as far as is known}. */
	public int[][] words() {
		int[] map = new int[VcMount.VM_FLY];
		int[] w = new int[slabs.size() * VL_W];
		int at = 0;
		for (int i = 0; i < slabs.size(); i++) {
			Slab s = slabs.get(i);
			map[s.rockId] = i + 1;
			int[] sw = s.words(terrain ? 0.0 : -1.0);
			System.arraycopy(sw, 0, w, at, sw.length);
			at += sw.length;
		}
		return new int[][] {map, w};
	}

	/** The stages that bring them in, from a little before the first can be asked about. */
	public static void vlPlan(Plan p, VcLodge l) {
		p.later(VL_ASK, q -> vlTick(q, l, VL_ASK));
	}

	private static void info(String s) {
		dev.orbital.Log.detail(LOG, s);
	}

	/** A stage a tick while there is anything to do. */
	private static void vlTick(Plan q, VcLodge w, float now) {
		VcUtil.Meter.reset();
		int bx = q.bx, bz = q.bz, gy = q.by + 1;
		for (int i = 0; i < w.slabs.size(); i++) {
			// (what's asked and answered shared out over the ticks)
			if (VcUtil.Meter.spent() > 2_000_000L) {
				break;
			}
			Slab sl = w.slabs.get(i);
			float hit = (float) sl.hit;
			switch (w.stage[i]) {
				case IDLE -> {
					if (now >= VL_ASK) {
						int tag = Columns.newTag();
						q.act(now, new Plan.Survey(tag, sl.askedCols(bx, bz)));
						w.stage[i] = Step.ASKED;
						w.askTag[i] = tag;
						w.askAt[i] = now;
					}
				}
				case ASKED -> {
					int tag = w.askTag[i];
					float at = w.askAt[i];
					boolean late = now + 0.4f > hit - (float) VL_EASE;
					int[] gnd = Columns.ground(tag);
					if (gnd == null) {
						if (late) {
							w.fail(q, i, now, "not answered");
						}
						continue;
					}
					// (the ground it comes down on, from the query, and how much of what was asked answered)
					int[] cols = sl.askedCols(bx, bz);
					int[] wat = Columns.water(tag);
					double got = 0.0;
					List<double[]> pts = new ArrayList<>(cols.length / 2);
					for (int k = 0; k < cols.length / 2; k++) {
						if (k >= gnd.length || gnd[k] == Integer.MIN_VALUE) {
							continue;
						}
						got += 1.0;
						int water = wat != null && k < wat.length ? wat[k] : 0;
						pts.add(new double[] {cols[2 * k], cols[2 * k + 1], (double) (gnd[k] + water - gy)});
					}
					VcUtil.Meter.spend(160L * (cols.length / 2));
					double[] bed = sl.bed(pts, bx, bz);
					double share = got / (double) Math.max(cols.length / 2, 1);
					if (share < VL_LOADED && !late) {
						// (its chunks may still come: asked again a little later)
						if (now > at + 1.5f) {
							w.stage[i] = Step.IDLE;
						}
						continue;
					}
					if (bed == null || !(share >= VL_LOADED && w.terrain)) {
						if (w.terrain) {
							w.fail(q, i, now, "its land never loaded");
						} else {
							w.stage[i] = Step.FAILED;
						}
						continue;
					}
					double gs = bed[0];
					sl.setPose(gs, bed[1], bed[2]);
					sl.litter(w.seed);
					w.todo.set(i, sl.chunks(bx, bz));
					q.act(now, new Plan.Words(VL_BASE + i * VL_W, sl.words(0.0)));
					double size = (sl.s1 - sl.s0) * sl.wide;
					info("supervolcano: plate " + sl.rockId + " comes down at " + RustMath.fmt(w.vent[0] + sl.foot[0], 0) + " "
							+ RustMath.fmt(w.vent[1] + gs, 0) + " " + RustMath.fmt(w.vent[2] + sl.foot[2], 0) + " at " + RustMath.fmt(hit, 1) + " s");
					double[] where = {w.vent[0] + sl.foot[0], w.vent[1] + gs, w.vent[2] + sl.foot[2]};
					VcSound.plateDown(q, hit, where, w.me, size, w.live);
					w.stage[i] = Step.SETTLED;
				}
				case SETTLED -> {
					if (now >= hit) {
						if (w.nearPlayer(sl)) {
							w.fail(q, i, now, "the player is there");
							w.todo.get(i).clear();
						} else {
							w.stage[i] = Step.BUILDING;
						}
					}
				}
				case BUILDING -> {
					if (w.next[i] >= w.todo.get(i).size() && w.sent[i] >= w.made[i]) {
						q.act(now, new Plan.Words(VL_BASE + i * VL_W + 7, new int[] {Float.floatToRawIntBits(Math.max(now, 1.0f))}));
						w.stage[i] = Step.DONE;
						w.landed++;
						info("supervolcano: plate " + sl.rockId + " in the world " + RustMath.fmt(now - hit, 1) + " s after it hit, " + w.made[i] + " chunks");
					}
				}
				default -> {
				}
			}
		}
		// (the reads: each lot of chunks asked when there's room for what it will make)
		int waiting = 0;
		for (int i = 0; i < w.slabs.size(); i++) {
			waiting += w.made[i] - w.sent[i];
		}
		int held = 0;
		for (Lot l : w.lots) {
			held += l.chunks.size() - l.next;
		}
		if (w.lots.size() < VL_FLIGHT && waiting + held < VL_QUEUE) {
			// (those the player can see first: the others stay drawn as long as they have to)
			List<Integer> first = new ArrayList<>();
			for (int i = 0; i < w.slabs.size(); i++) {
				if (w.slabs.get(i).site.near()) {
					first.add(i);
				}
			}
			for (int i = 0; i < w.slabs.size(); i++) {
				if (!w.slabs.get(i).site.near()) {
					first.add(i);
				}
			}
			for (int i : first) {
				if (w.stage[i] == Step.BUILDING && w.next[i] < w.todo.get(i).size()) {
					int end = Math.min(w.next[i] + VL_LOT, w.todo.get(i).size());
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
					VcUtil.Meter.spend(40L * (columns.length / 2));
					q.act(now, new Plan.Read(tag, columns, VcLand.VC_BELOW, 1));
					Lot lot = new Lot();
					lot.slab = i;
					lot.tag = tag;
					lot.asked = now;
					lot.chunks = chunks;
					w.lots.addLast(lot);
					break;
				}
			}
		}
		// (what's been read made into blocks, as much as a tick should)
		int seed = w.seed;
		while (VcUtil.Meter.spent() < VL_TICK) {
			Lot lot = w.lots.peekFirst();
			if (lot == null) {
				break;
			}
			if (!lot.answered) {
				Columns.Answer a = Columns.take(lot.tag);
				if (a != null) {
					lot.kinds = VcLand.Kinds.of(a);
					VcUtil.Meter.spend(2_000 + 4_000L * a.palette().size());
					lot.read = a;
					lot.answered = true;
				} else if (now > lot.asked + 3.5f) {
					// (given up on: its answer, should it come, isn't kept)
					Columns.take(lot.tag);
					lot.answered = true;
				} else {
					break;
				}
			}
			int[] ch = lot.chunks.get(lot.next);
			int x0 = ch[0], z0 = ch[1];
			int i = lot.slab;
			Col[] read = null;
			if (lot.read != null) {
				int base = lot.next * 256;
				VcUtil.Meter.spend(4_000);
				read = new Col[256];
				for (int j = 0; j < 256; j++) {
					read[j] = VcLand.columnOf(lot.read, base + j, lot.kinds);
				}
			}
			lot.next++;
			if (lot.next >= lot.chunks.size()) {
				w.lots.pollFirst();
			}
			Blocks b = w.slabs.get(i).chunk(x0, z0, bx, bz, gy, seed, read);
			b.cleanup = true;
			b.clearOfPlayer = true;
			final int pi = i;
			b.made = () -> w.sent[pi]++;
			w.made[i]++;
			q.act(now, new Plan.Edit(b));
		}
		boolean more = !w.lots.isEmpty();
		for (Step s : w.stage) {
			more |= s != Step.DONE && s != Step.FAILED;
		}
		if (more) {
			float t = now + 0.05f;
			q.later(t, qq -> vlTick(qq, w, t));
		}
	}

	/** No blocks for plate i: the pass takes it on into the ground. */
	private void fail(Plan q, int i, float now, String why) {
		stage[i] = Step.FAILED;
		q.act(now, new Plan.Words(VL_BASE + i * VL_W + 7, new int[] {Float.floatToRawIntBits(-1.0f)}));
		info("supervolcano: plate " + slabs.get(i).rockId + " stays drawn: " + why);
	}

	/** Whether the player is in or right by the plate as it comes down. */
	private boolean nearPlayer(Slab s) {
		double[] pl = live == null ? null : live.get();
		double[] p = pl != null ? new double[] {pl[0] - vent[0], pl[1] - vent[1], pl[2] - vent[2]} : me;
		return s.nearPlayer(p);
	}
}
