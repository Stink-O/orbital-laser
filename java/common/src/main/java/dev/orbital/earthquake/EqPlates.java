package dev.orbital.earthquake;

import static dev.orbital.util.RustMath.clampF;
import static dev.orbital.earthquake.EqUtil.h;
import static dev.orbital.earthquake.EqUtil.hypot;
import static dev.orbital.earthquake.EqUtil.rdiv;
import static dev.orbital.earthquake.EqUtil.smoothstep;
import static dev.orbital.earthquake.EqUtil.u;
import static dev.orbital.earthquake.EqUtil.vn;

import java.util.ArrayList;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The plates of one Earthquake strike: strike/earthquake.rs's `EqPlates` (the Rust mirror of shaders/earthquake_plates.wgsl's
 * `EqCfg` and its functions), with its beats and constants. Points are level, in blocks from the target block's corner (x, z); a
 * column (x, z) of the world is `column`'s. A plate is its number 0-20, or -1 for none (fixed land): the Rust's Option<usize>.
 */
public final class EqPlates {
	// ---- the beats (shaders/earthquake_plates.wgsl's EQ_*) ----------------------------------------------------------------------
	public static final float EQ_CRACK = 0.8f;
	public static final float EQ_CRACK_V = 110.0f;
	public static final float EQ_CRACK_BY = 5.5f;
	/** The world warp on: the land beside each crack heaves as the crack passes it (shaders/earthquake_warp.wgsl's `eq_lip`). */
	public static final float EQ_LIPS = 0.6f;
	public static final float EQ_WARP_START = 5.6f;
	public static final float EQ_HEAVE = 6.0f;
	public static final float EQ_CLIMAX = 18.5f;
	public static final float EQ_STILL = 21.0f;
	/** The aftershock: a jolt, the rift's surge, the lip's last blocks going (terrain on). */
	public static final float EQ_AFTER = 25.5f;
	public static final float EQ_REST = 31.0f;
	public static final float EQ_WARP_END = 31.0f;
	public static final float EQ_BACK_END = 43.0f;
	// ---- the plates ---------------------------------------------------------------------------------------------------------------
	public static final int EQ_PLATES = 21;
	public static final float EQ_CAP = 0.45f;
	static final float EQ_SEG = 0.75f;
	static final float EQ_SHUD = 0.14f;
	public static final float EQ_OFF_SCALE = 1.0f;
	static final float EQ_UP_E1 = 0.2125f;
	static final float EQ_UP_E2 = 0.4625f;
	static final float EQ_UP_E3 = 0.73125f;
	static final float EQ_DN_E1 = 0.225f;
	static final float EQ_DN_E2 = 0.6f;
	static final int[] EQ_RISE = {54, 38, 22, 8, -38, -14, -5};
	static final int[] EQ_AWAY = {10, 7, 4, 1, 9, 6, 3};
	static final int EQ_ALONG = 6;
	static final float[] EQ_BASE = {6.0f, 8.5f, 11.0f, 13.5f, 18.5f, 33.5f, 38.4f};
	static final float[] EQ_SHARE = {0.35f, 0.12f, 0.1f, 0.06f, 0.37f, -0.6f, -0.4f};
	static final float[] EQ_LONG = {1.2f, 1.2f, 1.1f, 0.9f, 1.4f, 3.6f, 3.6f};
	public static final int EQ_K_CLIMAX = 4;
	public static final int EQ_K_HOME = 5;
	static final int[] EQ_UNITS = {1, 2, 4, 5, 8, 10, 11, 13, 16, 17, 19, 20};
	static final float EQ_BUILD_T = 14.0f;
	static final float EQ_BUILD_SHUD = 0.06f;
	// ---- the player ---------------------------------------------------------------------------------------------------------------
	static final float EQ_RIDE_V = 0.10625f;
	static final float EQ_PASS = 30.0f;
	static final float EQ_PAST = 60.0f;
	/** Whether the real land is moved to where the plates come to rest (terrain on). */
	public static final boolean EQ_REAL_LAND = true;
	// ---- the cut ------------------------------------------------------------------------------------------------------------------
	public static final float EQ_CUT_HALF = 2.2f;
	public static final int EQ_CUT_MAIN_Y = -60;
	public static final float EQ_WIDE = 10.0f;
	static final int EQ_LAKE_UNDER = 30;
	public static final float EQ_CRUST = 0.6f;
	public static final float EQ_CRUST_RIM = 0.04f;
	public static final int EQ_CUT_Y = -20;

	static final int K_MAIN = 0;
	static final int K_BAND = 1;
	static final int K_SEG = 2;
	static final int K_RIM = 3;

	/** The knobs (`/orbital tune`: the port has none, so the Rust's defaults, tune.rs). */
	public record Tune(float reach, float slip, float heave, float pace, float knock, float jolt) {
		public static final Tune DEFAULT = new Tune(160.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f);
	}

	/** A column of a fault's cut: the main fault's, the height its cut goes down to, when the crack reaches it, past the zone. */
	public record Fault(boolean main, int floor, float at, boolean crack) {}

	/** One lurch of a plate: when it starts, its share of the offset, how long it takes, the way it rocks (+-1). */
	public record Lurch(float t, float w, float d, float s) {}

	/** A point's plate (-1: fixed land) and its distance to the nearest boundary (`where_at`). */
	public record Where(int plate, float edge) {}

	/** A cell: its plate (-1 none), the distance in fault coordinates to its nearest boundary, which boundary. */
	record Cell(int plate, float edge, int kind) {}

	/** What the world's column is to the main fault's trench (`trench_probe`): u, how far inside its edge, on the low side. */
	public record Probe(float u, float inside, boolean low) {}

	/** A chunk the crack past the zone may cut, and about when the crack nears it (`crack_chunks`). */
	public record CrackChunk(int cx, int cz, float at) {}

	/** A plate's lurch (`lurches`): when it starts, the plate, how many blocks it moves it. */
	public record PlateLurch(float t, int plate, float blocks) {}

	public final int seed;
	public final float reach;
	public final float pace;
	public final float[] fdir;
	public final int[] fi;
	public final int slipQ;
	public final int heaveQ;
	public final boolean rest;
	public final int pinned;
	public final int[] block;
	public final int[] shift;
	public final int ride;
	public final float crackEnd;
	public final float[] meUv;

	private EqPlates(int seed, float reach, float pace, float[] fdir, int[] fi, int slipQ, int heaveQ, boolean rest, int[] block,
			int[] shift, int ride, float crackEnd, float[] meUv) {
		this.seed = seed;
		this.reach = reach;
		this.pace = pace;
		this.fdir = fdir;
		this.fi = fi;
		this.slipQ = slipQ;
		this.heaveQ = heaveQ;
		this.rest = rest;
		this.pinned = -1;
		this.block = block;
		this.shift = shift;
		this.ride = ride;
		this.crackEnd = crackEnd;
		this.meUv = meUv;
	}

	private EqPlates with(float[] fdir, int[] fi, int[] shift, int ride, float crackEnd, float[] meUv) {
		return new EqPlates(seed, reach, pace, fdir, fi, slipQ, heaveQ, rest, block, shift, ride, crackEnd, meUv);
	}

	/** `eq_plates`: the plates of a strike at block `block` fired from `me`, the shader seed (as u32), the terrain on or not. */
	public static EqPlates of(int[] block, double[] me, float shaderSeed, boolean terrain) {
		return create(block, me, RustMath.u32(shaderSeed), terrain && EQ_REAL_LAND, Tune.DEFAULT);
	}

	/**
	 * `EqPlates::new`: the main fault runs through the target and heads for the player, passing them on their side (the side that
	 * rises); the zone is moved along it until they stand well inside a plate or well outside the zone.
	 */
	public static EqPlates create(int[] block, double[] me, int seed, boolean rest, Tune k) {
		int bx = block[0], bz = block[2];
		float mx = (float) (me[0] - bx), mz = (float) (me[2] - bz);
		double px = (double) mx - 0.5, pz = (double) mz - 0.5;
		double d = Math.hypot(px, pz);
		float reach = RustMath.roundF(k.reach());
		EqPlates base = new EqPlates(seed, reach, RustMath.roundF(k.pace() * 100.0f) / 100.0f, new float[] {1.0f, 0.0f}, new int[] {256, 0},
				(int) RustMath.roundF(k.slip() * 100.0f), (int) RustMath.roundF(k.heave() * 100.0f), rest, block.clone(), new int[] {0, 0}, -1, 0.0f,
				new float[] {0.0f, 0.0f});
		boolean insideFirst = d < (double) ((EQ_CAP + 0.93f) * reach) - 20.0;
		EqPlates fallback = null;
		boolean[] order = insideFirst ? new boolean[] {true, false} : new boolean[] {false, true};
		for (boolean ride : order) {
			float pass = ride ? EQ_RIDE_V * reach : EQ_PASS;
			double a;
			if (d >= 45.0) {
				a = Math.atan2(pz, px) - Math.asin(Math.min((double) pass / d, 0.95));
			} else {
				double look = d > 0.5 ? Math.atan2(-pz, -px) : 0.0;
				a = look + Math.PI / 2.0 + ((double) u(h(seed, 7, 0)) - 0.5) * 2.0 * Math.toRadians(25.0);
			}
			int[] fi = {(int) RustMath.round(256.0 * Math.cos(a)), (int) RustMath.round(256.0 * Math.sin(a))};
			if ((-(double) fi[1] * px + (double) fi[0] * pz) < 0.0) {
				fi = new int[] {-fi[0], -fi[1]};
			}
			float fl = Math.max(EqUtil.sqrt((float) (fi[0] * fi[0] + fi[1] * fi[1])), 1.0f);
			EqPlates cfg = base.with(new float[] {fi[0] / fl, fi[1] / fl}, fi, new int[] {0, 0}, -1, 0.0f, base.meUv);
			float[] w = cfg.uv(cfg.bent(mx, mz));
			int v0 = (int) RustMath.roundF(w[1] - pass);
			int[] shifts = {0, 8, -8, 16, -16, 24, -24, 32, -32, 40, -40, 48, -48};
			int picks = ride ? 2 : 1;
			for (int pick = 0; pick < picks; pick++) {
				for (int u0 : shifts) {
					EqPlates c = cfg.with(cfg.fdir, cfg.fi, new int[] {u0, v0}, -1, 0.0f, cfg.meUv);
					Cell cell = c.cellAt(mx, mz);
					float e = c.trueEdge(mx, mz, cell);
					boolean ok;
					if (cell.plate() >= 0) {
						int i = cell.plate();
						ok = ride && i / 3 == 0 && (pick == 1 || i % 3 == 1) && e >= 10.0f;
					} else {
						ok = !ride && e >= 12.0f;
					}
					if (ok) {
						if (ride) {
							c = c.with(c.fdir, c.fi, c.shift, cell.plate(), 0.0f, c.meUv);
						}
						return c.finish(mx, mz);
					}
					if (fallback == null && u0 == 0 && !ride) {
						fallback = c;
					}
				}
			}
		}
		return (fallback != null ? fallback : base).finish(mx, mz);
	}

	private EqPlates finish(float mx, float mz) {
		float[] me = uv(bent(mx, mz));
		float uz = (EQ_CAP + 1.07f) * reach;
		return with(fdir, fi, shift, ride, Math.max(me[0] + EQ_PAST, uz), me);
	}

	/** A point pushed about by smooth noise (the shaders' eq_bent). */
	float[] bent(float x, float z) {
		float ax = x * (1.0f / 90.0f), az = z * (1.0f / 90.0f);
		float bx = x * (1.0f / 22.0f), bz = z * (1.0f / 22.0f);
		float n1x = vn(seed, ax, az, 1) - 0.5f, n1z = vn(seed, ax, az, 2) - 0.5f;
		float n2x = vn(seed, bx, bz, 3) - 0.5f, n2z = vn(seed, bx, bz, 4) - 0.5f;
		return new float[] {x + n1x * 14.0f + n2x * 4.0f, z + n1z * 14.0f + n2z * 4.0f};
	}

	/** The world point (x, z) of fault coordinates (u, v), the land's bend left out. */
	public double[] worldOf(float u, float v) {
		float a = u + shift[0], b = v + shift[1];
		return new double[] {(double) block[0] + (double) (a * fdir[0] - b * fdir[1]), (double) block[2] + (double) (a * fdir[1] + b * fdir[0])};
	}

	/** A bent point in fault coordinates (the shaders' eq_uv). */
	/** The fault coordinates of the level point p from the target block's corner, the land's bending in them (`fault_uv`). */
	float[] faultUv(float[] p) {
		return uv(bent(p[0], p[1]));
	}

	float[] uv(float[] q) {
		return new float[] {q[0] * fdir[0] + q[1] * fdir[1] - shift[0], -q[0] * fdir[1] + q[1] * fdir[0] - shift[1]};
	}

	float rim(float[] q) {
		return reach * (0.93f + 0.14f * vn(seed, q[0] * (1.0f / 90.0f), q[1] * (1.0f / 90.0f), 5));
	}

	/** The cell of fault point w, the rim there `rim` (the shaders' eq_cell). */
	Cell cell(float[] w, float rim) {
		float r = reach;
		float cap = hypot(Math.max(Math.abs(w[0]) - EQ_CAP * r, 0.0f), w[1]);
		if (cap >= rim) {
			return new Cell(-1, cap - rim, K_RIM);
		}
		int band;
		float lo, hi;
		if (w[1] >= 0.0f) {
			float a = w[1];
			if (a < EQ_UP_E1 * r) {
				band = 0;
				lo = a;
				hi = EQ_UP_E1 * r - a;
			} else if (a < EQ_UP_E2 * r) {
				band = 1;
				lo = a - EQ_UP_E1 * r;
				hi = EQ_UP_E2 * r - a;
			} else if (a < EQ_UP_E3 * r) {
				band = 2;
				lo = a - EQ_UP_E2 * r;
				hi = EQ_UP_E3 * r - a;
			} else {
				band = 3;
				lo = a - EQ_UP_E3 * r;
				hi = 1.0e9f;
			}
		} else {
			float a = -w[1];
			if (a < EQ_DN_E1 * r) {
				band = 4;
				lo = a;
				hi = EQ_DN_E1 * r - a;
			} else if (a < EQ_DN_E2 * r) {
				band = 5;
				lo = a - EQ_DN_E1 * r;
				hi = EQ_DN_E2 * r - a;
			} else {
				band = 6;
				lo = a - EQ_DN_E2 * r;
				hi = 1.0e9f;
			}
		}
		float s = EQ_SEG * r;
		int seg;
		float ds;
		if (w[0] < -s) {
			seg = 0;
			ds = -s - w[0];
		} else if (w[0] > s) {
			seg = 2;
			ds = w[0] - s;
		} else {
			seg = 1;
			ds = Math.min(w[0] + s, s - w[0]);
		}
		float e = lo;
		int kind = band == 0 || band == 4 ? K_MAIN : K_BAND;
		if (hi < e) {
			e = hi;
			kind = K_BAND;
		}
		if (ds < e) {
			e = ds;
			kind = K_SEG;
		}
		if (rim - cap < e) {
			e = rim - cap;
			kind = K_RIM;
		}
		return new Cell(band * 3 + seg, e, kind);
	}

	Cell cellAt(float x, float z) {
		float[] q = bent(x, z);
		return cell(uv(q), rim(q));
	}

	/** The distances in fault coordinates from fault point w to each edge of plate `plate`'s cell, positive inside it. */
	float[] edges(float[] w, float rim, int plate) {
		float r = reach;
		float cap = hypot(Math.max(Math.abs(w[0]) - EQ_CAP * r, 0.0f), w[1]);
		if (plate < 0) {
			return new float[] {cap - rim, 1.0e9f, 1.0e9f, 1.0e9f};
		}
		int band = plate / 3, seg = plate % 3;
		float[] up = {0.0f, EQ_UP_E1, EQ_UP_E2, EQ_UP_E3, 1.0e6f};
		float[] dn = {0.0f, EQ_DN_E1, EQ_DN_E2, 1.0e6f};
		float a, lo, hi;
		if (band < 4) {
			a = w[1];
			lo = up[band];
			hi = up[band + 1];
		} else {
			a = -w[1];
			lo = dn[band - 4];
			hi = dn[band - 3];
		}
		float s = EQ_SEG * r;
		float ds = switch (seg) {
			case 0 -> -s - w[0];
			case 2 -> w[0] - s;
			default -> Math.min(w[0] + s, s - w[0]);
		};
		return new float[] {a - lo * r, hi * r - a, ds, rim - cap};
	}

	/** The true distance in blocks from p to the nearest boundary of its cell `c`. */
	float trueEdge(float x, float z, Cell c) {
		final float hh = 0.3f;
		float[] e0 = edgesAt(x, z, c.plate()), ex = edgesAt(x + hh, z, c.plate()), ez = edgesAt(x, z + hh, c.plate());
		float best = Float.MAX_VALUE;
		for (int k = 0; k < 4; k++) {
			if (e0[k] < 1.0e5f) {
				float g = clampF(hypot((ex[k] - e0[k]) / hh, (ez[k] - e0[k]) / hh), 0.25f, 4.0f);
				best = Math.min(best, e0[k] / g);
			}
		}
		return best;
	}

	private float[] edgesAt(float x, float z, int plate) {
		float[] q = bent(x, z);
		return edges(uv(q), rim(q), plate);
	}

	/** The true distance in blocks from p to the main fault's line (v = 0), and v there: {distance, v}. */
	float[] mainDist(float x, float z) {
		final float hh = 0.3f;
		float v0 = uv(bent(x, z))[1];
		float g = clampF(hypot((uv(bent(x + hh, z))[1] - v0) / hh, (uv(bent(x, z + hh))[1] - v0) / hh), 0.25f, 4.0f);
		return new float[] {Math.abs(v0) / g, v0};
	}

	/** Which plate the level point (x, z) lies on, and how far it is from the nearest boundary, blocks. */
	public Where whereAt(float x, float z) {
		Cell c = cellAt(x, z);
		float e = c.edge() < 24.0f ? trueEdge(x, z, c) : c.edge();
		return new Where(c.plate(), e);
	}

	/** How far the level point (x, z) lies outside every fault's cut, blocks (under 0: in one). */
	public float cutClear(float x, float z) {
		float e = whereAt(x, z).edge() - EQ_CUT_HALF;
		float[] w = uv(bent(x, z));
		if (!rest || Math.abs(w[0]) > lakeEnd()) {
			return e;
		}
		return Math.min(e, mainDist(x, z)[0] - mainHalf(w[0]));
	}

	/** Which plate the level point (x, z) lies on (-1: fixed land). */
	public int plateOf(float x, float z) {
		return cellAt(x, z).plate();
	}

	/** Which plate the world's column (x, z) lies on (by its middle). */
	public int column(int x, int z) {
		return plateOf((float) (x - block[0]) + 0.5f, (float) (z - block[2]) + 0.5f);
	}

	float crackV() {
		return Math.max(EQ_CRACK_V, sideV());
	}

	float sideV() {
		return 2.6f * reach / (EQ_CRACK_BY - 0.3f - EQ_CRACK);
	}

	/** When the crack reaches fault point w on a boundary of kind `kind`. */
	float arrive(float[] w, int kind) {
		float v = crackV();
		float s = EQ_SEG * reach;
		float uz = (EQ_CAP + 1.07f) * reach;
		float path;
		switch (kind) {
			case K_MAIN -> {
				float u = Math.abs(w[0]);
				if (u > uz) {
					float tz = EQ_CRACK + uz / v;
					float v2 = Math.max(v, (crackEnd - uz) / (EQ_CRACK_BY - 0.3f - tz));
					return Math.min(tz + (u - uz) / v2, EQ_CRACK_BY - 0.3f);
				}
				return EQ_CRACK + u / v;
			}
			case K_SEG -> path = s + Math.abs(w[1]);
			default -> path = s + Math.abs(w[1]) + Math.abs(Math.abs(w[0]) - s);
		}
		return EQ_CRACK + path / sideV();
	}

	/** How far each side of the main fault's line its cut reaches at fault coordinate u. */
	public float mainHalf(float u) {
		if (!rest) {
			return EQ_CUT_HALF;
		}
		float k = Math.min(Math.abs(u) / lakeEnd(), 1.0f);
		return EQ_CUT_HALF + (EQ_WIDE - EQ_CUT_HALF) * Math.max(1.0f - k * k, 0.0f);
	}

	float lakeEnd() {
		return (EQ_CAP + 0.6f) * reach;
	}

	/** The y of the lake's lava (its top block), or Integer.MIN_VALUE for none (the terrain left alone). */
	public int lake() {
		if (!rest) {
			return Integer.MIN_VALUE;
		}
		int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
		for (int i = 0; i < EQ_PLATES; i++) {
			int y = offset(i)[1];
			low = Math.min(low, y);
			high = Math.max(high, y);
		}
		return Math.max(block[1] + low - EQ_LAKE_UNDER, EQ_CUT_MAIN_Y + high + 5);
	}

	public boolean hasLake() {
		return rest;
	}

	/** How crusted the lake's lava is over the world's column (x, z). */
	public float crust(int x, int z) {
		float px = (float) (x - block[0]) + 0.5f, pz = (float) (z - block[2]) + 0.5f;
		return vn(seed, px * (1.0f / 11.0f), pz * (1.0f / 11.0f), 61) + 0.35f * (vn(seed, px * 0.25f, pz * 0.25f, 62) - 0.5f);
	}

	/** What a cut column (x, z) holds of the lake: 2 lava, 1 a sill of rock, 0 neither. */
	public int lakeAt(int x, int z, boolean main) {
		if (!rest) {
			return 0;
		}
		float px = (float) (x - block[0]) + 0.5f, pz = (float) (z - block[2]) + 0.5f;
		float[] w = uv(bent(px, pz));
		float u = Math.abs(w[0]), end = lakeEnd();
		if (main) {
			return u <= end ? 2 : u <= end + 8.0f ? 1 : 0;
		}
		return u <= end + 8.0f && mainDist(px, pz)[0] < mainHalf(w[0]) + 3.5f ? 1 : 0;
	}

	/** A column of a fault's cut, if (x, z) of the world is one (null: none). */
	public Fault faultAt(int x, int z) {
		float px = (float) (x - block[0]) + 0.5f, pz = (float) (z - block[2]) + 0.5f;
		float[] q = bent(px, pz);
		float[] w = uv(q);
		float rim = rim(q);
		Cell c = cell(w, rim);
		float near = EQ_CUT_HALF * 1.8f;
		if (rest && Math.abs(w[1]) < EQ_WIDE * 1.8f && Math.abs(w[0]) <= lakeEnd() && c.plate() >= 0) {
			float hw = mainHalf(w[0]);
			if (Math.abs(w[1]) < 0.55f * hw || mainDist(px, pz)[0] < hw) {
				return make(true, K_MAIN, w);
			}
		}
		if (c.plate() >= 0) {
			int i = c.plate();
			if (c.edge() > near || trueEdge(px, pz, c) >= EQ_CUT_HALF) {
				return null;
			}
			if (c.kind() == K_RIM && isZero(offset(i))) {
				return null;
			}
			return make(c.kind() == K_MAIN, c.kind(), w);
		}
		if (c.edge() < near && trueEdge(px, pz, c) < EQ_CUT_HALF) {
			int inside = cell(w, 1.0e9f).plate();
			if (inside >= 0 && !isZero(offset(inside))) {
				return make(false, K_RIM, w);
			}
		}
		if (w[0] > 0.0f && w[0] <= crackEnd && Math.abs(w[1]) < near && mainDist(px, pz)[0] < EQ_CUT_HALF) {
			Fault f = make(true, K_MAIN, w);
			return new Fault(f.main(), f.floor(), f.at(), true);
		}
		return null;
	}

	private Fault make(boolean main, int kind, float[] w) {
		return new Fault(main, main ? EQ_CUT_MAIN_Y : EQ_CUT_Y, arrive(w, kind), false);
	}

	static boolean isZero(int[] o) {
		return o[0] == 0 && o[1] == 0 && o[2] == 0;
	}

	/** The chunks the main crack past the zone may cut, each with about when the crack first nears it, in that order. */
	public List<CrackChunk> crackChunks() {
		List<CrackChunk> v = new ArrayList<>();
		float u = Math.max((EQ_CAP + 0.93f) * reach - 24.0f, 0.0f);
		while (u <= crackEnd + 18.0f) {
			float at = arrive(new float[] {u, 0.0f}, K_MAIN);
			float s = -18.0f;
			while (s <= 18.0f) {
				float a = u + shift[0], b = s + shift[1];
				float x = block[0] + a * fdir[0] - b * fdir[1];
				float z = block[2] + a * fdir[1] + b * fdir[0];
				v.add(new CrackChunk(((int) Math.floor(x)) >> 4, ((int) Math.floor(z)) >> 4, at));
				s += 3.0f;
			}
			u += 3.0f;
		}
		v.sort((p, q) -> p.cx() != q.cx() ? Integer.compare(p.cx(), q.cx()) : p.cz() != q.cz() ? Integer.compare(p.cz(), q.cz()) : EqUtil.cmp(p.at(), q.at()));
		List<CrackChunk> d = new ArrayList<>();
		for (CrackChunk c : v) {
			if (d.isEmpty() || d.get(d.size() - 1).cx() != c.cx() || d.get(d.size() - 1).cz() != c.cz()) {
				d.add(c);
			}
		}
		d.sort((p, q) -> EqUtil.cmp(p.at(), q.at()));
		return d;
	}

	/** The soonest the crack can reach a fault's column within `pad` of the level point (x, z). */
	public float crackSoonest(float x, float z, float pad) {
		float[] w = uv(bent(x, z));
		float u = Math.abs(w[0]), v = Math.abs(w[1]);
		float uz = (EQ_CAP + 1.07f) * reach;
		float side = EQ_CRACK + clampF(u + v - 2.0f * pad, 0.0f, uz) / sideV();
		if (v > pad + EQ_WIDE * 1.8f) {
			return side;
		}
		return Math.min(side, EQ_CRACK + clampF(u - pad, 0.0f, uz) / crackV());
	}

	/** What the world's column (x, z) is to the main fault's trench where the lake lies (null past the lake). */
	public Probe trenchProbe(int x, int z) {
		if (!rest) {
			return null;
		}
		float px = (float) (x - block[0]) + 0.5f, pz = (float) (z - block[2]) + 0.5f;
		float[] w = uv(bent(px, pz));
		if (Math.abs(w[0]) > lakeEnd()) {
			return null;
		}
		float[] dv = mainDist(px, pz);
		return new Probe(w[0], mainHalf(w[0]) - dv[0], dv[1] < 0.0f);
	}

	/** The world's column at fault point (u, v) were the land not bent: a first guess. */
	public int[] unbent(float u, float v) {
		float a = u + shift[0], b = v + shift[1];
		return new int[] {block[0] + (int) Math.floor(a * fdir[0] - b * fdir[1]), block[2] + (int) Math.floor(a * fdir[1] + b * fdir[0])};
	}

	/** How far along the main fault each way from the target the lake reaches (with `fdir`, the Rust's `fault()`). */
	public float faultLakeEnd() {
		return lakeEnd();
	}

	boolean offTrench(float x, float z, float pad) {
		float[] w = uv(new float[] {x, z});
		return Math.abs(w[1]) > EQ_WIDE * 1.8f + pad + 14.0f || Math.abs(w[0]) > lakeEnd() + pad + 14.0f;
	}

	/** When the crack reaches the level point (x, z), if everything within `half` of it is the main trench (NaN: may not be). */
	public float trenchInside(float x, float z, float half) {
		if (!rest || offTrench(x, z, half)) {
			return Float.NaN;
		}
		float[] w = uv(bent(x, z));
		if (Math.abs(w[0]) + 1.6f * half > lakeEnd() || Math.abs(w[1]) > EQ_WIDE * 1.8f) {
			return Float.NaN;
		}
		float hw = mainHalf(w[0]);
		return mainDist(x, z)[0] + half + 0.3f < hw - 0.1f * half - 0.15f * hw ? arrive(w, K_MAIN) : Float.NaN;
	}

	/** Whether the level point (x, z) may lie within `pad` (fault coordinates) or `half` blocks of a column of the main trench. */
	public boolean trenchNear(float x, float z, float pad, float half) {
		if (!rest || offTrench(x, z, pad + half)) {
			return false;
		}
		float[] w = uv(bent(x, z));
		if (Math.abs(w[0]) > lakeEnd() + pad || Math.abs(w[1]) >= EQ_WIDE * 1.8f + pad) {
			return false;
		}
		return mainDist(x, z)[0] - half - 0.5f < mainHalf(w[0]) + 0.1f * half;
	}

	/** Whether the level point (x, z) may lie within `pad` of a column of the main crack past the zone. */
	public boolean crackNear(float x, float z, float pad) {
		float[] w = uv(bent(x, z));
		return w[0] > -pad && w[0] <= crackEnd + pad && Math.abs(w[1]) < EQ_CUT_HALF * 1.8f + pad;
	}

	/** The plate the player rides up on, or -1. */
	public int rider() {
		return ride >= 0 ? ride : -1;
	}

	/** The middle (world x, z) and the radius of everything that moves or is cut: {x, z, r}. */
	public double[] zone() {
		float u0 = shift[0], v0 = shift[1];
		float[] mid = {u0 * fdir[0] - v0 * fdir[1], u0 * fdir[1] + v0 * fdir[0]};
		int aw = Math.max(EQ_AWAY[0], EQ_AWAY[4]);
		float off = (float) (aw * aw + EQ_ALONG * EQ_ALONG);
		float r = (EQ_CAP + 1.07f) * reach + 14.0f + EqUtil.sqrt(off) * (float) slipQ / 100.0f + 2.0f;
		return new double[] {(double) block[0] + 0.5 + (double) mid[0], (double) block[2] + 0.5 + (double) mid[1], (double) r};
	}

	/**
	 * The band the lips heave in, as the warp's `world_warp` keeps it (fault coordinates 0 to the crack's end + 10, any height): its
	 * line {x0, z0, x1, z1}, world. (EqClient: the land culled past it and the zone while the lips heave.)
	 */
	public double[] lipsLine() {
		double[] a = crackAt(0.0f), b = crackAt(crackEnd + 10.0f);
		return new double[] {a[0], a[1], b[0], b[1]};
	}

	private double[] crackAt(float uu) {
		float u = uu + shift[0], v = shift[1];
		return new double[] {(double) block[0] + (double) (u * fdir[0] - v * fdir[1]), (double) block[2] + (double) (u * fdir[1] + v * fdir[0])};
	}

	/** Plate i's offset at rest, whole blocks (x, y, z) (the shaders' eq_offset). */
	public int[] offset(int i) {
		if (i < 0 || i >= EQ_PLATES) {
			return new int[3];
		}
		int b = i / 3;
		boolean up = b < 4;
		int rise = EQ_RISE[b];
		int away = EQ_AWAY[b];
		int along = up ? EQ_ALONG : -EQ_ALONG;
		if (i % 3 != 1) {
			rise = rdiv(rise, 2);
			away = rdiv(away, 2);
			along /= 2;
		}
		int hh = h(seed, 100 + i, 7);
		rise += Math.abs(rise) >= 20 ? (int) Integer.remainderUnsigned(hh, 5) - 2 : (int) Integer.remainderUnsigned(hh, 3) - 1;
		int aw = (up ? away : -away) * slipQ;
		int al = along * slipQ;
		int x = rdiv(al * fi[0] - aw * fi[1], 25600);
		int z = rdiv(al * fi[1] + aw * fi[0], 25600);
		return new int[] {x, rdiv(rise * heaveQ, 100), z};
	}

	/** How many lurches each plate has. */
	public int lurchN() {
		return rest ? EQ_K_HOME : EQ_BASE.length;
	}

	/** Plate i's lurch k. */
	public Lurch lurch(int i, int k) {
		if (k >= EQ_BASE.length) {
			return new Lurch(EQ_REST, 0.0f, 1.0f, 1.0f);
		}
		int hk = h(seed, 20, k);
		int a = EQ_UNITS[Integer.remainderUnsigned(hk, 12)];
		float rank = (float) Integer.remainderUnsigned(i * a + Integer.remainderUnsigned(hk >>> 8, 21), 21) - 10.0f;
		int hp = h(seed, 22 + i, k);
		float t = EQ_BASE[k];
		float d = EQ_LONG[k];
		if (k == 0 || k == EQ_K_CLIMAX) {
			t = t + rank * 0.012f;
		} else {
			t = t + rank * 0.037f + (u(hp) - 0.5f) * 0.04f;
			d = d * (0.9f + 0.2f * (float) (hp & 255) / 255.0f);
		}
		float end = k >= EQ_K_HOME ? EQ_BACK_END : EQ_STILL;
		d = Math.min(d * pace, end - 0.05f - t);
		return new Lurch(t, EQ_SHARE[k], d, (hp & 256) == 0 ? 1.0f : -1.0f);
	}

	/** One lurch's share of its weight `u` of the way through it (the shaders' eq_ease). */
	public static float ease(float u) {
		if (u <= 0.0f) {
			return 0.0f;
		}
		if (u >= 1.0f) {
			return 1.0f;
		}
		float a = 1.0f - u;
		float a2 = a * a;
		return 1.0f + a2 * a2 * (-1.0f - 4.0f * u + 17.0f * u * u);
	}

	static float easeLast(float u) {
		float x = clampF(u, 0.0f, 1.0f);
		return x * x * x * (x * (6.0f * x - 15.0f) + 10.0f);
	}

	static float easeK(int k, float u) {
		return k == EQ_K_HOME + 1 ? easeLast(u) : ease(u);
	}

	/** The build before the climax, 0 to 1 (the shaders' eq_build). */
	public static float build(float t) {
		float g = smoothstep(EQ_BUILD_T, EQ_CLIMAX, t);
		return g * g * (1.0f - smoothstep(EQ_CLIMAX + 0.2f, EQ_STILL - 0.6f, t));
	}

	/** Plate i's share of its offset at t. */
	public float share(int i, float t) {
		if (t >= EQ_BACK_END && !rest) {
			return 0.0f;
		}
		if (t >= EQ_STILL) {
			float s = 0.0f;
			for (int k = EQ_K_HOME; k < lurchN(); k++) {
				Lurch l = lurch(i, k);
				s += l.w() * easeK(k, (t - l.t()) / l.d());
			}
			return 1.0f + s;
		}
		float s = 0.0f;
		for (int k = 0; k < EQ_K_HOME; k++) {
			Lurch l = lurch(i, k);
			s += l.w() * easeK(k, (t - l.t()) / l.d());
		}
		return s;
	}

	/** Where plate i's points are drawn at t, without its rock and shudder. */
	public float[] disp(int i, float t) {
		if (i < 0 || i >= EQ_PLATES) {
			return new float[3];
		}
		int[] o = offset(i);
		float k = (rest ? 1.0f : EQ_OFF_SCALE) * share(i, t);
		return new float[] {o[0] * k, o[1] * k, o[2] * k};
	}

	private float slipDrawn(int i, float t) {
		if ((rest && t >= EQ_STILL) || t >= EQ_BACK_END || t < EQ_HEAVE - 0.5f) {
			return 0.0f;
		}
		int k0 = t >= EQ_STILL ? EQ_K_HOME : 0, k1 = t >= EQ_STILL ? lurchN() : EQ_K_HOME;
		float slip = 0.0f;
		for (int k = k0; k < k1; k++) {
			Lurch l = lurch(i, k);
			float u = (t - l.t()) / l.d();
			if (u > 0.0f && u < 1.0f) {
				float b = EqUtil.sin((float) Math.PI * u);
				slip += b * b * Math.min(Math.abs(l.w()) / 0.15f, 1.0f);
			}
		}
		return Math.min(slip, 1.0f);
	}

	/** Where the world warp draws plate i's points at t while it is kept rigid: `disp` and its shudder (the shaders' eq_disp). */
	public float[] drawn(int i, float t) {
		float[] d = disp(i, t);
		if (i < 0 || i >= EQ_PLATES) {
			return d;
		}
		float sh = EQ_SHUD * slipDrawn(i, t) + EQ_BUILD_SHUD * build(t);
		if (sh > 0.0f) {
			float ph = (float) (Math.PI * 2.0) * u(h(seed, 95 + i, 0));
			d[0] += sh * EqUtil.sin(t * 45.0f + ph);
			d[1] += sh * 0.6f * EqUtil.sin(t * 57.0f + 2.0f * ph);
			d[2] += sh * EqUtil.sin(t * 51.0f + 3.0f * ph);
		}
		return d;
	}

	/** Every lurch of every plate, in time order. */
	public List<PlateLurch> lurches() {
		List<PlateLurch> out = new ArrayList<>();
		for (int i = 0; i < EQ_PLATES; i++) {
			int[] o = offset(i);
			float len = EqUtil.sqrt((float) (o[0] * o[0] + o[1] * o[1] + o[2] * o[2])) * (rest ? 1.0f : EQ_OFF_SCALE);
			for (int k = 0; k < lurchN(); k++) {
				Lurch l = lurch(i, k);
				out.add(new PlateLurch(l.t(), i, Math.abs(l.w()) * len));
			}
		}
		out.sort((a, b) -> EqUtil.cmp(a.t(), b.t()));
		return out;
	}

	/** The plate whose lurches the player feels as theirs: the one they ride, else the cliff's middle. */
	public int near() {
		return ride >= 0 ? ride : 1;
	}

	/** The warp's params 13 and 14 (`eq_rigid_param`): a plate kept from rocking, + 1, and how far in half the fraction. */
	public static float rigidParam(int plate, float k) {
		return plate < 0 ? 0.0f : (float) (plate + 1) + 0.5f * clampF(k, 0.0f, 1.0f);
	}

	/** The world warp's params: {index, value} pairs over the strike's own (shaders/earthquake_warp.wgsl's header). */
	public float[][] warpParams() {
		float fp = (float) ((fi[0] + 512) * 1024 + (fi[1] + 512));
		float sh = (float) ((shift[0] + 512) * 1024 + (shift[1] + 512));
		return new float[][] {
			{0, fp}, {2, reach}, {6, pace}, {10, (float) (slipQ * 1000 + heaveQ)}, {12, sh}, {13, rigidParam(rider(), 1.0f)}, {14, 0.0f},
			{7, rest ? (float) (lake() + 1024) : 0.0f},
			// (where the main crack ends toward the player: the lips heave along it to there)
			{1, crackEnd}};
	}

	/** `eq_hold_within`: the circle the hold on the terrain is kept to, from the strike's params: {x, z, r}. */
	public static double[] holdWithin(float[] params) {
		float reach = params[2];
		float slip = (float) (RustMath.u32(Math.max(params[10], 0.0f)) / 1000) / 100.0f;
		int fp = RustMath.u32(Math.max(params[0], 0.0f));
		int[] fi = {fp / 1024 - 512, fp % 1024 - 512};
		float fl = Math.max(EqUtil.sqrt((float) (fi[0] * fi[0] + fi[1] * fi[1])), 1.0f);
		int sh = RustMath.u32(Math.max(params[12], 0.0f));
		float u0 = (float) (sh / 1024 - 512), v0 = (float) (sh % 1024 - 512);
		float[] f = {fi[0] / fl, fi[1] / fl};
		float[] mid = {u0 * f[0] - v0 * f[1], u0 * f[1] + v0 * f[0]};
		int aw = Math.max(EQ_AWAY[0], EQ_AWAY[4]);
		float off = EqUtil.sqrt((float) (aw * aw + EQ_ALONG * EQ_ALONG));
		float r = (EQ_CAP + 1.07f) * reach + 14.0f + off * slip + 2.0f + 7.0f + 12.0f;
		return new double[] {(double) (params[4] + mid[0]), (double) (params[5] + mid[1]), (double) r};
	}
}
