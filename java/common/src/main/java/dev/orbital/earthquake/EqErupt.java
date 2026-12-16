package dev.orbital.earthquake;

import dev.orbital.Plan;
import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The Earthquake's fissure eruption (strike/eq_erupt.rs): a curtain of lava fountains along the main fault's lake from `EQE_ON`, lit
 * out from the target both ways at `EQE_V` blocks a second, down to spatter by `EQE_SPATTER`, a surge at the aftershock (`EQ_AFTER`),
 * dead and gone by `EQE_END`. The pass draws all of it (shaders/earthquake.wgsl's `[eq erupt]`); this gives it its words and sets the
 * bombs' blocks down.
 *
 * Its words, from word `EQE` of the table (`extend`), in the fault's own level frame at rest (u along the fault from the target, v
 * across it): a head of `EQE_HEAD` words (1 once in, the vents' count, the bombs' count, the lowest and the highest v of any vent, the
 * lowest and the highest base, the tallest fountain, the lowest and highest u, the widest half), then `EQE_VENT_W` words a vent (u, v,
 * its base over the target's land, its fountain's height, the lake's middle there (v), the fault's own coordinate along it: when it
 * lights), then `EQE_BOMB_W` words a bomb (when it is thrown, where from (u, v, y), how fast (u, v, y a second), how long it flies),
 * then from `EQE_CALVE` `EQE_CALVE_W` words for each of the `EQE_CALVES` blocks of the low side that go into the lake (EqTrees's
 * `EqBay`; `calveWords`, written once the land's work knows them: its middle along the lake (u), half its length, when it begins to
 * go, when its last piece gives way; none: zeros).
 *
 * The bombs fly in the pass, never as entities. Each bomb's block (magma, blackstone, basalt) is set down on the land where it came
 * down as the real land is swapped in (`EQ_REST`), on the surface as it is then, never by a player. With the terrain left alone
 * there is no lake and no eruption.
 */
public final class EqErupt {
	private EqErupt() {}

	/** Where the eruption's words start: past the waterfalls' (EQ_WF + 8 + 64 x 16 = 5640). */
	public static final int EQE = 8192;
	static final int EQE_HEAD = 16;
	static final int EQE_VENTS = 64;
	static final int EQE_VENT_W = 6;
	static final int EQE_BOMBS = 64;
	static final int EQE_BOMB_W = 8;
	/** Where the blocks' words start, how many blocks, how many words each. */
	public static final int EQE_CALVE = EQE + EQE_HEAD + EQE_VENTS * EQE_VENT_W + EQE_BOMBS * EQE_BOMB_W;
	static final int EQE_CALVES = 4;
	static final int EQE_CALVE_W = 4;
	/** The curtain lights at the target, and runs out along the lake this fast. */
	public static final float EQE_ON = 18.9f;
	static final float EQE_V = 60.0f;
	static final float EQE_SPATTER = 24.0f;
	public static final float EQE_END = 30.5f;
	/** A bomb's fall, blocks a second a second. */
	static final float EQE_BOMB_G = 26.0f;
	/** The fountains' heights over the lake, blocks: the tallest near the target. */
	static final float H_MIN = 55.0f;
	static final float H_MAX = 90.0f;
	/** How far apart the vents stand along the lake, about. */
	static final float SPACING = 5.3f;
	/** Bombs thrown in the curtain and in the surge, at most. */
	static final int BOMBS_CURTAIN = 22;
	static final int BOMBS_SURGE = 8;
	/** No bomb comes down this near where the player stood as it fired; none of their blocks is set down within CLEAR of a player. */
	static final double KEEP_OFF = 9.0;
	static final int CLEAR = 6;
	/** How long a bomb's glow on the land takes to die where it came down (the pass's EQE_SPLAT), and a little. */
	static final float GLOW = 1.3f;
	/** Blocks set down a tick. */
	static final int PER_TICK = 10;
	private static final String[] BLOCKS = {"minecraft:magma_block", "minecraft:blackstone", "minecraft:basalt", "minecraft:magma_block", "minecraft:blackstone"};

	/** A vent, in the fault's level frame at rest. */
	record Vent(float u, float v, float y, float h, float mid, float half, float ub) {}

	/** A bomb: thrown at `t0` from `from` (u, v, y) at `vel` (u, v, y a second), `fly` seconds to where it comes down (`to`: u, v). */
	record Bomb(float t0, float[] from, float[] vel, float fly, float[] to, String block) {}

	/** The level point (from the target block's corner) of fault frame point (u, v), the bending left out. */
	static float[] level(EqPlates pl, float u, float v) {
		float a = u + (float) pl.shift[0], b = v + (float) pl.shift[1];
		return new float[] {a * pl.fdir[0] - b * pl.fdir[1], a * pl.fdir[1] + b * pl.fdir[0]};
	}

	/** A level offset (x, z) in the fault's frame (along, across). */
	static float[] framed(EqPlates pl, int[] o) {
		float x = (float) o[0], z = (float) o[2];
		return new float[] {x * pl.fdir[0] + z * pl.fdir[1], -x * pl.fdir[1] + z * pl.fdir[0]};
	}

	private static int[] side(EqPlates pl, float us, float vs, float hw, float sign) {
		float[] p = level(pl, us, vs + sign * (hw + 4.0f));
		int k = pl.plateOf(p[0], p[1]);
		return k < 0 ? new int[3] : pl.offset(k);
	}

	/** The vents along the lake, in order along the fault: none where there is no lake. */
	static List<Vent> vents(EqPlates pl) {
		List<Vent> out = new ArrayList<>();
		int l = pl.lake();
		if (l == Integer.MIN_VALUE) {
			return out;
		}
		float lake = (float) l + 0.9f - (float) (pl.block[1] + 1);
		float end = pl.faultLakeEnd();
		int n = Math.max(8, Math.min(RustMath.u32(RustMath.roundF(2.0f * end / SPACING)), EQE_VENTS));
		float step = 2.0f * end * 0.96f / (float) (n - 1);
		for (int i = 0; i < n; i++) {
			float us = -0.96f * end + step * (float) i;
			// (the fault's own line here: where the bent point's v is none; the bending's slope is under a half)
			float vs = 0.0f;
			float[] w = {us, 0.0f};
			for (int k = 0; k < 8; k++) {
				w = pl.faultUv(level(pl, us, vs));
				vs -= w[1];
			}
			float ub = w[0];
			float hw = pl.mainHalf(ub);
			// (the plates either side of it, and how far each has gone at rest)
			int[] up = side(pl, us, vs, hw, 1.0f), dn = side(pl, us, vs, hw, -1.0f);
			float[] fu = framed(pl, up), fd = framed(pl, dn);
			float h1 = EqUtil.u(EqUtil.h(pl.seed, 0xe7a0 + i, 1));
			float h2 = EqUtil.u(EqUtil.h(pl.seed, 0xe7a0 + i, 2));
			float h3 = EqUtil.u(EqUtil.h(pl.seed, 0xe7a0 + i, 3));
			// (how far across the lake it stands, from its low edge (0) to its high edge (1))
			float lam = 0.14f + 0.72f * h1;
			float lo = vs - hw + fd[1], hi = vs + hw + fu[1];
			float taper = 1.0f - 0.55f * (float) Math.pow(Math.min(Math.abs(ub) / end, 1.0f), 1.3f);
			float r = h2;
			out.add(new Vent(us + fd[0] + (fu[0] - fd[0]) * lam + (h3 - 0.5f) * 0.5f * step, lo + (hi - lo) * lam, lake,
					RustMath.clampF(H_MIN + (H_MAX - H_MIN) * taper * (0.4f + 0.6f * r), H_MIN, H_MAX), 0.5f * (lo + hi), 0.5f * (hi - lo), ub));
		}
		// (the two sides slip opposite ways along the fault, so a vent near one edge may pass its neighbour near the other)
		out.sort((a, b) -> EqUtil.cmp(a.u(), b.u()));
		return out;
	}

	/**
	 * The bombs: thrown from the stronger vents onto the land either side while the curtain stands and in the surge, none to come
	 * down near where the player stood as it fired.
	 */
	static List<Bomb> bombs(EqPlates pl, List<Vent> vents, double[] me) {
		List<Bomb> out = new ArrayList<>();
		if (vents.isEmpty()) {
			return out;
		}
		float end = pl.faultLakeEnd();
		for (int k = 0; k < BOMBS_CURTAIN + BOMBS_SURGE; k++) {
			float[] h = new float[10];
			for (int s = 1; s <= 8; s++) {
				h[s] = EqUtil.u(EqUtil.h(pl.seed, 0xb0b0 + k, s));
			}
			boolean surge = k >= BOMBS_CURTAIN;
			// (from the inner three quarters of the lake, the nearer the target the likelier)
			int pick = RustMath.u32((0.5f + (h[1] - 0.5f) * (0.35f + 0.4f * h[2])) * (float) vents.size());
			Vent ve = vents.get(Math.min(pick, vents.size() - 1));
			if (Math.abs(ve.ub()) > 0.85f * end) {
				continue;
			}
			// (the surge's all onto the low side: the cliff is too high for them to be down in time)
			boolean high = !surge && h[3] < 0.32f;
			float outBy = high ? 6.0f + 34.0f * h[4] : 8.0f + 52.0f * h[4] * EqUtil.sqrt(h[4]);
			float[] to = {ve.u() + (h[5] - 0.5f) * 50.0f, ve.mid() + (high ? ve.half() + outBy : -ve.half() - outBy)};
			// (the land's level where it comes down: its plate's, at rest; the land's own relief is not known here)
			float[] rest = level(pl, to[0], to[1]);
			int side = pl.plateOf(rest[0], rest[1]);
			int[] off = side < 0 ? new int[3] : pl.offset(side);
			int home = pl.plateOf(rest[0] - (float) off[0], rest[1] - (float) off[2]);
			if (home < 0 || home != side) {
				continue;
			}
			float land = (float) pl.offset(home)[1];
			float[] from = {ve.u(), ve.v(), ve.y() + 1.0f};
			float top = Math.max(land, from[2]) + (surge ? 5.0f + 7.0f * h[6] : high ? 6.0f + 9.0f * h[6] : 9.0f + 22.0f * h[6]);
			float vy = EqUtil.sqrt(2.0f * EQE_BOMB_G * (top - from[2]));
			float fly = vy / EQE_BOMB_G + EqUtil.sqrt(2.0f * (top - land) / EQE_BOMB_G);
			float lit = EQE_ON + Math.abs(ve.ub()) / EQE_V;
			float t0 = surge ? EqPlates.EQ_AFTER + 0.1f + 0.6f * h[7] : lit + 0.45f + Math.max(EQE_SPATTER - 1.25f - lit, 0.5f) * h[7] * (0.4f + 0.6f * h[8]);
			// (down, and its glow on the land gone, before the eruption's end)
			if (t0 + fly > EQE_END - GLOW) {
				continue;
			}
			double[] w = pl.worldOf(to[0], to[1]);
			if (EqUtil.hypot64(w[0] - me[0], w[1] - me[2]) < KEEP_OFF) {
				continue;
			}
			String block = BLOCKS[Integer.remainderUnsigned(EqUtil.h(pl.seed, 0xb0b0 + k, 9), 5)];
			out.add(new Bomb(t0, from, new float[] {(to[0] - from[0]) / fly, (to[1] - from[1]) / fly, vy}, fly, to, block));
		}
		while (out.size() > EQE_BOMBS) {
			out.remove(out.size() - 1);
		}
		// (in the order they are thrown: the pass stops at the first not yet in the air)
		out.sort((a, b) -> EqUtil.cmp(a.t0(), b.t0()));
		return out;
	}

	/** The table's words (floats) padded out to `EQE`, then the eruption's: the whole table. */
	static float[] extend(float[] w, EqPlates pl, double[] me) {
		List<Vent> vents = vents(pl);
		List<Bomb> bombs = bombs(pl, vents, me);
		float[] out = new float[EQE_CALVE + EQE_CALVES * EQE_CALVE_W];
		System.arraycopy(w, 0, out, 0, Math.min(w.length, EQE));
		if (!vents.isEmpty()) {
			float vLo = Float.MAX_VALUE, vHi = -Float.MAX_VALUE, yLo = Float.MAX_VALUE, yHi = -Float.MAX_VALUE, hHi = 0.0f;
			float uLo = Float.MAX_VALUE, uHi = -Float.MAX_VALUE, halfHi = 0.0f;
			for (Vent v : vents) {
				vLo = Math.min(vLo, v.v());
				vHi = Math.max(vHi, v.v());
				yLo = Math.min(yLo, v.y());
				yHi = Math.max(yHi, v.y());
				hHi = Math.max(hHi, v.h());
				uLo = Math.min(uLo, v.u());
				uHi = Math.max(uHi, v.u());
				halfHi = Math.max(halfHi, v.half());
			}
			out[EQE] = vents.size() >= 2 ? 1.0f : 0.0f;
			out[EQE + 1] = (float) vents.size();
			out[EQE + 2] = (float) bombs.size();
			out[EQE + 3] = vLo;
			out[EQE + 4] = vHi;
			out[EQE + 5] = yLo;
			out[EQE + 6] = yHi;
			out[EQE + 7] = hHi;
			out[EQE + 8] = uLo;
			out[EQE + 9] = uHi;
			out[EQE + 10] = halfHi;
		}
		for (int i = 0; i < Math.min(vents.size(), EQE_VENTS); i++) {
			Vent v = vents.get(i);
			int b = EQE + EQE_HEAD + i * EQE_VENT_W;
			out[b] = v.u();
			out[b + 1] = v.v();
			out[b + 2] = v.y();
			out[b + 3] = v.h();
			out[b + 4] = v.mid();
			out[b + 5] = v.ub();
		}
		for (int i = 0; i < bombs.size(); i++) {
			Bomb bm = bombs.get(i);
			int b = EQE + EQE_HEAD + EQE_VENTS * EQE_VENT_W + i * EQE_BOMB_W;
			out[b] = bm.t0();
			out[b + 1] = bm.from()[0];
			out[b + 2] = bm.from()[1];
			out[b + 3] = bm.from()[2];
			out[b + 4] = bm.vel()[0];
			out[b + 5] = bm.vel()[1];
			out[b + 6] = bm.vel()[2];
			out[b + 7] = bm.fly();
		}
		// (the blocks of the low side: none until the land's work knows them, `calveWords`)
		return out;
	}

	/**
	 * The blocks' words for the pass (`EQE_CALVE` on): each block of the low side's middle along the lake and half its length in the
	 * fault's level frame at rest (as the vents': where its plate has carried it), when it begins to go and when its last piece
	 * gives way.
	 */
	static int[] calveWords(EqPlates pl, List<EqTrees.EqSlab> slabs) {
		float[] out = new float[EQE_CALVES * EQE_CALVE_W];
		int k = 0;
		for (EqTrees.EqSlab s : slabs) {
			if (!s.isBay()) {
				continue;
			}
			if (k >= EQE_CALVES) {
				break;
			}
			EqUtil.Meter.spend(2_000);
			float[] o = framed(pl, pl.offset(s.plate()));
			int[][] at = {{s.lo()[0], s.lo()[1]}, {s.hi()[0] + 1, s.lo()[1]}, {s.lo()[0], s.hi()[1] + 1}, {s.hi()[0] + 1, s.hi()[1] + 1}};
			float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
			for (int[] c : at) {
				float u = (float) (c[0] - pl.block[0]) * pl.fdir[0] + (float) (c[1] - pl.block[2]) * pl.fdir[1] - (float) pl.shift[0] + o[0];
				lo = Math.min(lo, u);
				hi = Math.max(hi, u);
			}
			out[k * EQE_CALVE_W] = 0.5f * (lo + hi);
			out[k * EQE_CALVE_W + 1] = 0.5f * (hi - lo);
			out[k * EQE_CALVE_W + 2] = s.t0();
			out[k * EQE_CALVE_W + 3] = s.last()[0];
			k++;
		}
		int[] bits = new int[out.length];
		for (int i = 0; i < out.length; i++) {
			bits[i] = Float.floatToRawIntBits(out[i]);
		}
		return bits;
	}

	/**
	 * The bombs' blocks, set down on the land as it is swapped in at rest: a few a tick, each on the surface where its bomb came
	 * down, never within `CLEAR` blocks of a player.
	 */
	static void land(Plan p, EqPlates pl, double[] me) {
		List<Bomb> bombs = bombs(pl, vents(pl), me);
		for (int k = 0; k < bombs.size(); k++) {
			Bomb b = bombs.get(k);
			double[] w = pl.worldOf(b.to()[0], b.to()[1]);
			int x = (int) Math.floor(w[0]), z = (int) Math.floor(w[1]);
			float at = EqPlates.EQ_REST + 0.05f + 0.05f * (float) (k / PER_TICK);
			p.at(at, "execute positioned " + x + " 0 " + z + " positioned over motion_blocking_no_leaves unless entity @a[distance=.." + CLEAR
					+ "] run setblock ~ ~ ~ " + b.block() + " keep");
		}
	}
}
