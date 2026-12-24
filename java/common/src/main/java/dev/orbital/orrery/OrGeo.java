package dev.orbital.orrery;

import dev.orbital.util.RustMath;
import java.util.ArrayList;
import java.util.List;

/**
 * One strike's islands: where they are cut, how deep, where they land, where they are at any second (orrery.rs's {@code OrGeo},
 * its constants and its free functions). <b>Frozen</b> (the stage 0 interface of the port; the map is {@code package-info}): the
 * constants, the fields and every signature here are final; package A writes the bodies that say {@code package A} (every one
 * throws until then), and may add private ones.
 *
 * <h2>One object a strike, never a global</h2>
 * The Rust keeps the strike's islands, its blows ({@code EVENTS}), its rubble ({@code DEBRIS}) and the wreck in thread-locals that
 * lib.rs reads each frame, because the mod, the plan and the picture are one process there. Here the server's plan makes an
 * {@code OrGeo} (package A: {@code OrPlan}) and works it out stage by stage, and every client makes its own
 * ({@code OrGeo.of}: the announcement's target, the firer's place, the seed, whether the land is cut) and fills in what only the
 * server knew from {@link OrFacts} ({@link #apply}). Nothing here is static state; two strikes, or a server and a client in one
 * JVM, never meet. Not thread safe: the thread that owns it (the server's, or the render thread) is the only one that touches it.
 *
 * <h2>What is closed form and what is a fact</h2>
 * Built by {@link #of}, from the strike's own numbers: {@code seeds}, {@code lift}, {@code fall}, {@code heaves}, {@code rider}, and
 * the defaults of the rest (every {@code base} -OR_THICK, the landings as if the land were flat at the origin's height). Facts, which
 * the server works out from the real land and sends ({@link OrFacts}): {@code base}, {@code land}, {@code landQ}, {@code rest}
 * (LAND), {@code gearGround} (GEARS), the knocks (KNOCKS), the contact blows ({@link #blows}, CONTACTS), {@code cracks} and its dust
 * (CRACKS), {@code shade} (SHADE). The client never reruns the landings, the walk or the simulation.
 *
 * <h2>Coordinates</h2>
 * From the origin: the middle of the target's column, one over its block ({@link #origin}, {@link #rel}); the world's x and z of
 * the origin are {@code origin + 0.5}. Times are the strike's seconds.
 *
 * <p>Rust: {@code mod/src/strike/orrery.rs} (Horizon branch {@code orrery}, 86835718). Used by: every other class of the package,
 * {@code OrClient} (the pass's words, the warp's data, the machine's poses), {@code OrPlan}.
 */
public final class OrGeo {
	// ---- the numbers ----------------------------------------------------------------------------------------------------------

	/** Islands: 0 the middle one, 1 to 6 the inner ring, 7 to 17 the outer. */
	public static final int OR_N = 18;
	/** The disc of land torn up, blocks (in the warped coordinates the cells are cut in). */
	public static final float OR_R = 84.0f;
	/** How far a column's middle must be from a boundary to stay (the cracks are about twice this wide). */
	public static final float OR_CRACK = 2.2f;
	/** A point at least this far from a boundary is an island's (a corner of the land that stays lies nearer). */
	public static final float OR_EDGE = 1.05f;
	/** How much deeper an island hangs in its middle than at its edges. */
	public static final float OR_BULGE = 12.0f;
	/** How far under the lowest ground of an island its base lies. */
	public static final float OR_THICK = 10.0f;

	// ---- the beats, strike seconds --------------------------------------------------------------------------------------------
	public static final float OR_T_CRACK = 0.6f;
	public static final float OR_T_CRACKED = 2.9f;
	/** The first island moves (the middle one, struck by the spindle): the warp is on from here. */
	public static final float OR_T_SHUDDER = 1.85f;
	/** The ring islands begin to strain at what holds them: the first heave of each no sooner than this. */
	public static final float HEAVE_FROM = 2.55f;
	public static final float OR_T_LIFT = 3.4f;
	public static final float OR_T_ORBIT = 5.0f;
	public static final float OR_T_SPIN = 23.0f;
	public static final float OR_T_FALL = 27.5f;
	public static final float OR_T_CORE = 35.2f;
	/** The land swapped in for what the warp draws, and the warp off. */
	public static final float OR_T_SWAP = 37.78f;
	/** The land swapped in goes into the world this long before it shows, behind the picture held. */
	public static final float SWAP_LEAD = 2.5f;
	/** (Unused by the picture: with the terrain left alone the land never moves; kept for the sound's schedule.) */
	public static final float OR_T_HOME = 40.0f;
	public static final float OR_LEN = 52.0f;
	/** When the cracks are no longer given to the pass. */
	public static final float OR_T_CRACKS_GONE = 6.2f;

	// ---- the clockwork under the land (OrMachine) ------------------------------------------------------------------------------
	/** The buried machine stirs, its spindle breaks the surface, and it stands at its working height. */
	public static final float OR_T_WAKE = 1.0f, OR_T_BREACH = 1.9f, OR_T_RAISED = 5.0f;
	/** Island i's claw seizes it this long before it tears free. */
	public static final float OR_CLAMP_LEAD = 0.12f;
	/** Each great gear shears off the spindle, falls for OR_GEAR_FALL, rolls for OR_GEAR_ROLL, and lodges. */
	public static final float[] OR_GEAR_SHEAR = {28.6f, 29.8f, 31.0f, 32.2f};
	public static final float OR_GEAR_FALL = 1.2f, OR_GEAR_ROLL = 3.6f;

	/** Where each ring's islands sit over their ground when they land (by ring: the middle, inner, outer), and how long each skids. */
	public static final float[] SIT = {-5.0f, 7.0f, 8.0f};
	public static final float[] SKID_T = {0.0f, 1.0f, 1.3f};
	/** The blow an island strikes the land with in the blows' list ({@code kind}); the machine's are 0 to 6. */
	public static final float OR_CONTACT = 7.0f;
	/** A heave's way up, dropping back and stopping: {@link #heave} strikes this long after it starts. */
	public static final float HEAVE_THUD = 0.42f;
	/** How far from the origin the strike keeps chunks loaded (a box of 288 round it: 19 x 19 chunks). */
	public static final int LOAD_R = 144;

	// ---- the wound sky's turn at run time (os_plan and os_turn in shaders/orrery.wgsl, line for line; the sky sound's whooshes ask it
	// when the sun and moon pass over; OrWordsTest/OrSkyTest hold the numbers) ----------------------------------------------------
	public static final float OS_GO = 5.0f, OS_SPIN = 22.6f, OS_FAST = 26.4f, OS_JAM = 27.5f, OS_PEAK = (float) (2.0 * Math.PI), OS_BURST = 37.6f,
			OS_DOWN = 10.0f, OS_KEEP = 0.70f, OS_STUCK = 1.30f;

	/** Rings: the middle (0), the inner (1), the outer (2). */
	public static int ring(int i) {
		return i == 0 ? 0 : i <= 6 ? 1 : 2;
	}

	// ---- numbers shared with the warp (orrery_warp.wgsl says the same, line for line) -----------------------------------------

	/** 0 to 1 at lattice point (x, z), stream k (the pass's and the warp's {@code orr_h}). */
	public static float h(int seed, int x, int z, int k) {
		return (RustMath.pcg(x ^ RustMath.pcg(z ^ RustMath.pcg(seed ^ (k * 0x9E3779B9)))) >>> 8) * (1.0f / 16_777_216.0f);
	}

	/** Value noise, 0 to 1. */
	public static float vn(int seed, float x, float z, int k) {
		float ix = (float) Math.floor(x), iz = (float) Math.floor(z);
		float fx = x - ix, fz = z - iz;
		float ux = fx * fx * (3.0f - 2.0f * fx), uz = fz * fz * (3.0f - 2.0f * fz);
		int i = (int) ix, j = (int) iz;
		float a = h(seed, i, j, k);
		float b = h(seed, i + 1, j, k);
		float c = h(seed, i, j + 1, k);
		float d = h(seed, i + 1, j + 1, k);
		float top = a + (b - a) * ux;
		float bot = c + (d - c) * ux;
		return top + (bot - top) * uz;
	}

	/** The coordinates the cells are cut in: the ground's, pushed about so the cracks run ragged. */
	public static float[] warped(int seed, float x, float z) {
		float wx = x + (vn(seed, x / 19.0f, z / 19.0f, 1) - 0.5f) * 11.0f + (vn(seed, x / 7.0f, z / 7.0f, 2) - 0.5f) * 1.6f;
		float wz = z + (vn(seed, x / 19.0f, z / 19.0f, 3) - 0.5f) * 11.0f + (vn(seed, x / 7.0f, z / 7.0f, 4) - 0.5f) * 1.6f;
		return new float[] {wx, wz};
	}

	/** Smoothstep of u clamped to 0 to 1. */
	public static float smooth(float u) {
		u = Math.min(1.0f, Math.max(0.0f, u));
		return u * u * (3.0f - 2.0f * u);
	}

	/** Smootherstep of u clamped to 0 to 1. */
	public static float smoother(float u) {
		u = Math.min(1.0f, Math.max(0.0f, u));
		return u * u * u * (u * (u * 6.0f - 15.0f) + 10.0f);
	}

	/** The integral of a smooth rise from a to b, up to t (so a speed that eases in gives a distance). */
	private static float riseIntegral(float t, float a, float b) {
		float d = b - a;
		float u = Math.min(1.0f, Math.max(0.0f, (t - a) / d));
		return d * (u * u * u - 0.5f * u * u * u * u) + Math.max(t - b, 0.0f);
	}

	/** Seconds of turning at full speed done by t (the spin-up counts for more). */
	public static float phi(float t) {
		return riseIntegral(t, OR_T_ORBIT, OR_T_ORBIT + 5.0f) + 2.0f * riseIntegral(t, OR_T_SPIN, OR_T_SPIN + 4.5f);
	}

	/**
	 * A heave's height, {@code s} seconds on, as a share: thrown up at once and slowing, dropping back ever faster, stopped dead (the
	 * thud) with one short give past it, and left {@code keep} of the way up. Nothing swings to and fro.
	 */
	public static float heave(float s, float keep) {
		final float up = 0.17f, give = 0.2f;
		if (s <= 0.0f) {
			return 0.0f;
		} else if (s < up) {
			float u = 1.0f - s / up;
			return 1.0f - u * u * u;
		} else if (s < HEAVE_THUD) {
			float u = (s - up) / (HEAVE_THUD - up);
			return 1.0f - (1.0f - keep) * u * u;
		} else if (s < HEAVE_THUD + give) {
			float u = (s - HEAVE_THUD) / give;
			return keep - 0.55f * (1.0f - keep) * u * (1.0f - u) * (1.0f - u);
		}
		return keep;
	}

	/**
	 * The game's sun angle (radians: 0 noon, a quarter turn sunset), the moon phase (0 full, of eight) at {@code dayTime} ticks, as
	 * Minecraft eases the sun round, and 1.0 to wind the sky or -1.0 to leave it (no overworld, no sky to wind): {@code or_sky_at}.
	 */
	public static float[] skyAt(long dayTime, String dimension) {
		float f = remEuclid((float) (dayTime % 24_000L) / 24_000.0f - 0.25f, 1.0f);
		float eased = 0.5f - cos(f * PI) * 0.5f;
		float wind = "minecraft:overworld".equals(dimension) ? 1.0f : -1.0f;
		return new float[] {(f * 2.0f + eased) / 3.0f * TAU, (float) ((dayTime / 24_000L) % 8L), wind};
	}

	/**
	 * The wound sky's turn (shaders/orrery.wgsl's {@code os_turn}; {@code or_sky_turn}): how far it has turned by {@code t} from a
	 * real sun at {@code a0}, the second it comes to rest, and its speed at the burst as a share of its peak. The sky sound's whooshes
	 * (package C) are timed from it. Returns {turn, rest second, share}.
	 */
	public static float[] skyTurn(float t, float a0) {
		float tau = TAU;
		float go = OS_GO, spin = OS_SPIN, fast = OS_FAST, jamAt = OS_JAM, peak = OS_PEAK, burst = OS_BURST, down = OS_DOWN, keep = OS_KEEP, stuck = OS_STUCK;
		float d = stuck - a0 - 2.4f;
		float slow = 2.4f + d - tau * (float) Math.floor(d / tau);
		float jam = slow + 3.0f * tau;
		float ta = burst - jamAt;
		float first = 0.5f * peak * ta;
		float both = 0.5f * peak * (ta + down);
		float rest = tau - (jam + first - tau * (float) Math.floor((jam + first) / tau));
		float width = tau / both;
		float k = rest / both + width * (float) Math.ceil((keep - 0.5f * width - rest / both) / width);
		float turn;
		if (t < jamAt) {
			float w1 = slow / 16.0f;
			turn = w1 * osRise(t, go, 12.0f) + (peak - w1) * osRise(t, spin, fast);
		} else {
			float ua = clamp((t - jamAt) / ta, 0.0f, 1.0f);
			float ub = clamp((t - burst) / down, 0.0f, 1.0f);
			float u2 = ub * ub;
			float step = ub - u2 * u2 * (u2 - 3.0f * ub + 2.5f);
			turn = jam + peak * ta * (ua - (1.0f - k) * (ua * ua * ua * ua * (ua * ua - 3.0f * ua + 2.5f))) + k * peak * down * step;
		}
		return new float[] {turn, burst + down, k};
	}

	private static float osRise(float t, float a, float b) {
		float d = b - a;
		float u = clamp((t - a) / d, 0.0f, 1.0f);
		return d * u * u * u * (1.0f - 0.5f * u) + Math.max(t - b, 0.0f);
	}

	// ---- the islands ----------------------------------------------------------------------------------------------------------

	/** Where an island is: its turn (a quaternion x, y, z, w) and where its pivot is now (from the origin). */
	public record Pose(float[] q, float[] c) {}

	/** The island whose column holds a point and how far from its edge. */
	public record Cell(int island, float edge) {}

	/** {@link Cell}, and the island on the other side of the nearest bound. */
	public record Cell2(int island, int other, float edge) {}

	/**
	 * One heave of an island breaking free: when, how far up it is thrown, how much of that it keeps, how it tips (about a level axis
	 * at the bearing {@code axis}) and how far it grinds aside ({@code slide} x, z).
	 */
	public record Heave(float t, float up, float keep, float tilt, float axis, float[] slide) {}

	/** An island flying into something: it bucks up and rocks, and settles (the landing simulation's; sent as KNOCKS). */
	public record Knock(float t, float up, float[] axis, float tilt) {}

	/** The shader seed as the plan has it ({@code shader_seed as u32}); the warp and the pass take it as a float, whole. */
	public final int seed;
	/** The middle of the target's column's block, one over it: (bx, by + 1, bz). */
	public final int[] origin;
	/** Each cell's seed point (warped coordinates, within a few blocks of the ground's); island 0's is (0, 0). */
	public final float[][] seeds = new float[OR_N][2];
	/** Each island's base, over the ground at the origin (negative: under it). FACT (LAND). */
	public final float[] base = new float[OR_N];
	/** When each lifts and falls. */
	public final float[] lift = new float[OR_N], fall = new float[OR_N];
	/** Where each strikes the land (its pivot) and how it lies there; where each comes to rest, at the end of its slide. FACT (LAND). */
	public final float[][] land = new float[OR_N][3], rest = new float[OR_N][3];
	public final float[][] landQ = new float[OR_N][4];
	/** The island under the player as it fired (-1: none): it turns and tilts less, so they can walk it. */
	public final int rider;
	/** The land really cut and laid down (terrain damage on). */
	public final boolean terrain;
	/** How each strains and tears free (a closed form of the seed): island i's heaves in order, the last the tear. */
	public final Heave[][] heaves = new Heave[OR_N][];
	/** The fracture running through the land, once worked out (OrCracks; on a client, only what the pass reads of it). FACT (CRACKS). */
	public OrCracks.Cracks cracks;
	/** The dust the heaves knock out of the cracks: island, when, x, z, size ({@code OrWords.PUFF} floats each). FACT (CRACKS). */
	public float[] puffs = new float[0];
	/** The land where each great gear comes to rest, over the origin's, and how much of the gear it hides (radii): {ground, hidden}, or null until read. FACT (GEARS). */
	public final float[][] gearGround = new float[4][];
	/** The sky as it fired, for the pass to wind ({@link #skyAt}): null until set; the client sets it as the strike begins, from its own world's clock. */
	public float[] sky;
	/** The islands' shadows' map, once baked from the land read (OrShadow). FACT (SHADE). */
	public OrShadow.Shade shade;
	/**
	 * The clockwork's blows and the islands' on the land, sorted by when: (when, x, y, z, kind) each, kind 0 to 6 the machine's
	 * ({@code OrMachine.events}), {@link #OR_CONTACT} the landing simulation's. The pass takes the live ones (the Rust's {@code EVENTS},
	 * made a field).
	 */
	public final List<float[]> blows = new ArrayList<>();

	private final List<List<Knock>> knocks = new ArrayList<>();

	/**
	 * What the geometry asks of package B's machine: the middle island's turn, the places it grinds, the solids it casts shadows with and its
	 * blows. A seam so that the geometry can be tested without the machine in the tree ({@code OrGoldenTest}); a strike always has {@link #REAL}.
	 */
	interface Machine {
		float driveTurn(float t);

		List<float[]> sparks(OrGeo g, float t);

		int[] solidWords(OrGeo g, float t);

		List<OrMachine.Event> events(OrGeo g);
	}

	/** {@link OrMachine} itself. */
	static final Machine REAL = new Machine() {
		public float driveTurn(float t) {
			return OrMachine.driveTurn(t);
		}

		public List<float[]> sparks(OrGeo g, float t) {
			return OrMachine.sparks(g, t);
		}

		public int[] solidWords(OrGeo g, float t) {
			return OrMachine.solidWords(g, t);
		}

		public List<OrMachine.Event> events(OrGeo g) {
			return OrMachine.events(g);
		}
	};

	/** The machine this geo asks (tests replace it; nothing else does). */
	Machine machine = REAL;

	// ---- each ring's orbit, fall and landing (orrery.rs's tables) -----------------------------------------------------------------
	/** Each ring's orbit: radius, height of the islands' pivots over the ground, speed (radians a second) and tilt. */
	private static final float[] R_ORB = {0.0f, 60.0f, 112.0f};
	private static final float[] H_ORB = {108.0f, 84.0f, 59.0f};
	private static final float[] OMEGA = {0.0f, -0.19f, 0.125f};
	private static final float[] TILT = {0.0f, 0.20f, -0.17f};
	/** Each ring's fall, seconds, and how far each landing lies from the middle, leans, and sits over its ground. */
	private static final float[] FALL_T = {2.4f, 2.1f, 1.9f};
	/**
	 * The rider's island's own path: out past the outer ring, a little above it, going round with its ring (Horizon hangs it there still;
	 * the port turns it round the machine, by the owner's decision of 2026-12-12: PARITY.md).
	 */
	static final float RIDE_R = 150.0f, RIDE_H = 76.0f;
	private static final float[] LAND_R = {0.0f, 55.0f, 101.0f};
	private static final float[] LEAN = {0.13f, 0.55f, 0.88f};
	/** After it strikes, each ring's islands drive on this far (round the way they were going), for this long (SKID_T is the time). */
	private static final float[] SKID_L = {0.0f, 6.0f, 16.0f};
	/** How far on round from where it is let go each ring's islands strike, how far that may be nudged, and the least angle between two at rest. */
	private static final float[] LEAD = {0.0f, 0.50f, 0.42f};
	private static final float[] NUDGE = {0.0f, 0.11f, 0.11f};
	private static final float[] APART = {0.0f, 0.70f, 0.48f};
	/** Where two would still lie on one another they are set this far apart, by no more than OUT_IN each. */
	private static final float[] ROOM = {0.0f, 30.0f, 32.0f};
	private static final float OUT_IN = 15.0f;
	/** The dust the pass has room for. */
	private static final int PUFFS_MAX = OrWords.PUFFS_MAX;

	private static final float TAU = (float) (2.0 * Math.PI);
	private static final float PI = (float) Math.PI;
	private static final float HALF_PI = (float) (Math.PI / 2.0);

	// ---- f32 maths as Rust's libm gives it (sine and cosine: OrMath's glibc port; the others worked in double with StrictMath, rounded once) ----------------------------------------------------
	private static float sin(float a) {
		return OrMath.sin(a);
	}

	private static float cos(float a) {
		return OrMath.cos(a);
	}

	private static float atan2(float y, float x) {
		return (float) StrictMath.atan2(y, x);
	}

	private static float hypot(float a, float b) {
		return (float) StrictMath.hypot(a, b);
	}

	private static float sqrt(float a) {
		return (float) Math.sqrt(a);
	}

	private static float clamp(float v, float lo, float hi) {
		return v < lo ? lo : v > hi ? hi : v;
	}

	/** Rust's f32::rem_euclid. */
	private static float remEuclid(float a, float b) {
		float r = a % b;
		return r < 0.0f ? r + Math.abs(b) : r;
	}

	/** Rust's f32::total_cmp. */
	static int cmp(float a, float b) {
		int x = Float.floatToRawIntBits(a), y = Float.floatToRawIntBits(b);
		x ^= (x >> 31) >>> 1;
		y ^= (y >> 31) >>> 1;
		return Integer.compare(x, y);
	}

	/** An angle taken to within half a turn of nothing. */
	private static float wrap(float a) {
		return atan2(sin(a), cos(a));
	}

	private static float[] v3(float a, float b, float c) {
		return new float[] {a, b, c};
	}

	// ---- the strike's islands ------------------------------------------------------------------------------------------------------

	private OrGeo(int[] block, double[] me, int seed, boolean terrain) {
		this.seed = seed;
		this.origin = new int[] {block[0], block[1] + 1, block[2]};
		this.terrain = terrain;
		for (int i = 0; i < OR_N; i++) {
			knocks.add(new ArrayList<>());
			base[i] = -OR_THICK;
			landQ[i][3] = 1.0f;
		}
		// (the middle island's pivot on the spindle's own line, so the cradle under it sits square)
		float a1 = hh(1, 12) * TAU;
		float a2 = hh(2, 12) * TAU;
		for (int k = 0; k < 6; k++) {
			int i = 1 + k;
			float a = a1 + (float) k * TAU / 6.0f + (hh(i, 13) - 0.5f) * 0.3f;
			float r = 36.0f + (hh(i, 14) - 0.5f) * 7.0f;
			seeds[i][0] = r * cos(a);
			seeds[i][1] = r * sin(a);
		}
		for (int k = 0; k < 11; k++) {
			int i = 7 + k;
			float a = a2 + (float) k * TAU / 11.0f + (hh(i, 13) - 0.5f) * 0.18f;
			float r = 69.0f + (hh(i, 14) - 0.5f) * 6.0f;
			seeds[i][0] = r * cos(a);
			seeds[i][1] = r * sin(a);
		}
		lift[0] = OR_T_BREACH;
		fall[0] = OR_T_CORE;
		for (int k = 0; k < 6; k++) {
			lift[1 + k] = 4.5f + (float) ((k * 5) % 6) * 0.14f;
			fall[1 + k] = 31.5f + (float) ((k * 5) % 6) * 0.46f;
		}
		for (int k = 0; k < 11; k++) {
			lift[7 + k] = OR_T_LIFT + (float) ((k * 4) % 11) * 0.11f;
			fall[7 + k] = OR_T_FALL + (float) ((k * 4) % 11) * 0.38f;
		}
		for (int i = 0; i < OR_N; i++) {
			heaves[i] = heavesOf(i);
		}
		// (the player on an island rides it)
		int riding = -1;
		float[] rel = rel(me);
		Cell c = terrain ? cell(rel[0], rel[2]) : null;
		if (c != null && c.edge() > OR_EDGE && rel[1] > base[c.island()] - 2.0f) {
			riding = c.island();
		}
		this.rider = riding;
		landings(new float[OR_N]);
	}

	/** {@code or_h(seed, k, 7, s)}: the seed points' own stream. */
	private float hh(int k, int s) {
		return h(seed, k, 7, s);
	}

	/**
	 * The strike's islands as its announcement gives them (orrery.rs's {@code OrGeo::new}): {@code block} the target block (x, y, z),
	 * {@code me} where the firer stood (the rider is the island they stood on), {@code terrain} whether the land is cut. The
	 * server's plan and every client call it with the same numbers (Net.StrikeFx carries them: bx, by, bz, meX..meZ, seed, and in
	 * {@code arrival} the terrain flag, as the Earthquake's {@code EqPlates.of}), and get the same islands. The shader seed is taken as
	 * Rust's {@code shader_seed as u32} (a whole number: the warp and the pass take it as a float, whole).
	 */
	public static OrGeo of(int[] block, double[] me, float shaderSeed, boolean terrain) {
		return new OrGeo(block, me, RustMath.u32(shaderSeed), terrain);
	}

	/** Island i's heaves: irregular, each a little harder than the last, then the tear. */
	private Heave[] heavesOf(int i) {
		float lift = this.lift[i];
		if (i == 0) {
			// (thrown up by the spindle's blow and dropping back onto it, once and hard, before the climb)
			return new Heave[] {new Heave(lift, 3.1f, 0.25f, 0.0f, 0.0f, new float[2])};
		}
		float from = HEAVE_FROM + 0.22f * ih(i, 0, 40);
		float room = lift - from;
		int pre = room < 0.45f ? 0 : Math.min(1 + (int) (room / 0.8f), 3);
		float bearing = ih(i, 0, 41) * TAU;
		Heave[] out = new Heave[pre + 1];
		for (int k = 0; k <= pre; k++) {
			boolean tear = k == pre;
			float t = tear ? lift : from + (room - 0.1f) * ((float) k + 0.45f * Math.max(ih(i, k, 42) - 0.3f, 0.0f)) / (float) pre;
			float grown = (float) (k + 1) / (float) (pre + 1);
			// (a side at a time lets go: never the same way twice running)
			float axis = bearing + (float) k * 2.3f + (ih(i, k, 43) - 0.5f) * 1.2f;
			float up, keep, tilt;
			if (tear) {
				up = 2.3f + 0.7f * ih(i, k, 44);
				keep = 0.55f;
				tilt = 0.045f + 0.015f * ih(i, k, 45);
			} else {
				up = 0.4f + 0.7f * grown + 0.35f * ih(i, k, 44);
				keep = 0.2f + 0.3f * ih(i, k, 46);
				tilt = 0.012f + 0.022f * grown * Math.max(ih(i, k, 45), 0.4f);
			}
			float a = ih(i, k, 47) * TAU;
			float go = 0.12f + 0.22f * ih(i, k, 48);
			out[k] = new Heave(t, up, keep, tilt, axis, new float[] {go * cos(a), go * sin(a)});
		}
		return out;
	}

	/** {@code or_h(seed, i, k, s)}: island i's heaves' stream. */
	private float ih(int i, int k, int s) {
		return h(seed, i, k, s);
	}

	/** A point of the world, from the origin: x and z from the middle of the origin's column, y from its block. */
	public float[] rel(double[] p) {
		return new float[] {(float) (p[0] - origin[0] - 0.5), (float) (p[1] - origin[1]), (float) (p[2] - origin[2] - 0.5)};
	}

	/** The island whose column holds (x, z), and how far from its edge: null outside the disc. */
	public Cell cell(float x, float z) {
		Cell2 c = cell2(x, z);
		return c == null ? null : new Cell(c.island(), c.edge());
	}

	/** {@link #cell}, and the island on the other side of the nearest bound. */
	public Cell2 cell2(float x, float z) {
		float[] w = warped(seed, x, z);
		float rr = sqrt(w[0] * w[0] + w[1] * w[1]);
		if (rr >= OR_R) {
			return null;
		}
		float d1 = Float.MAX_VALUE, d2 = Float.MAX_VALUE;
		int i1 = 0, i2 = 0;
		for (int i = 0; i < OR_N; i++) {
			float dx = w[0] - seeds[i][0], dz = w[1] - seeds[i][1];
			float d = dx * dx + dz * dz;
			if (d < d1) {
				d2 = d1;
				i2 = i1;
				d1 = d;
				i1 = i;
			} else if (d < d2) {
				d2 = d;
				i2 = i;
			}
		}
		float[] a = seeds[i1], b = seeds[i2];
		float ex = a[0] - b[0], ez = a[1] - b[1];
		float l = Math.max(sqrt(ex * ex + ez * ez), 1.0f);
		float bis = (d2 - d1) / (2.0f * l);
		return new Cell2(i1, i2, Math.min(bis, OR_R - rr));
	}

	/** How low island i hangs under column (x, z), {@code edge} from its boundary. */
	public float bottom(int i, float x, float z, float edge) {
		float deep = base[i] - OR_BULGE * smooth(edge / 14.0f) - 3.0f * vn(seed, x / 9.0f, z / 9.0f, 5);
		// (drawn in toward the middle as it goes down: a rocky cone under it, not a cut cylinder)
		float rim = base[i] + OR_THICK - 1.4f * (edge - 2.0f) + (vn(seed, x / 3.5f, z / 3.5f, 6) - 0.5f) * 3.0f;
		return Math.max(deep, rim);
	}

	/** The point island i turns about, as it lies in the ground: (seed x, base + 6, seed z). */
	public float[] pivot(int i) {
		return v3(seeds[i][0], base[i] + 6.0f, seeds[i][1]);
	}

	/** The bearing island i has as it is let go (the rider's too: it goes round with its ring, out on its own path). */
	public float released(int i) {
		float[] s = seeds[i];
		return atan2(s[1], s[0]) + OMEGA[ring(i)] * phi(fall[i]);
	}

	/**
	 * Where each ring's islands land: each a short way on round from where it is let go, carried by its own speed, and only nudged
	 * apart where two would lie on one another; {@code grounds[i]} the land under place i, over the origin's. Fills {@link #land},
	 * {@link #landQ} and {@link #rest}. Server only (a client is sent the results: LAND).
	 */
	public void landings(float[] grounds) {
		for (int k = 1; k <= 2; k++) {
			final int ring = k;
			int first = k == 1 ? 1 : 7;
			int n = k == 1 ? 6 : 11;
			float sign = OMEGA[k] < 0.0f ? -1.0f : 1.0f;
			// (the bearings they come to rest at: the slide carries each this much further than where it strikes)
			float slidAll = sign * (float) StrictMath.atan(SKID_L[k] / LAND_R[k]);
			boolean[] fixed = new boolean[n];
			float[] want = new float[n];
			for (int j = 0; j < n; j++) {
				fixed[j] = rider == first + j;
			}
			for (int j = 0; j < n; j++) {
				// (the rider's as far on as the rest come to rest, carried there through the air: it does not slide, so they are not dragged)
				want[j] = released(first + j) + (sign * LEAD[k] + slidAll);
			}
			float[] at = want.clone();
			Integer[] order = new Integer[n];
			for (int j = 0; j < n; j++) {
				order[j] = j;
			}
			for (int round = 0; round < 24; round++) {
				final float[] cur = at;
				java.util.Arrays.sort(order, (a, b) -> cmp(remEuclid(cur[a], TAU), remEuclid(cur[b], TAU)));
				for (int j = 0; j < n; j++) {
					int a = order[j], b = order[(j + 1) % n];
					float shortBy = APART[k] - remEuclid(at[b] - at[a], TAU);
					if (shortBy <= 0.001f) {
						continue;
					}
					if (!fixed[a]) {
						at[a] = want[a] + clamp(wrap(at[a] - shortBy * (fixed[b] ? 0.8f : 0.4f) - want[a]), -NUDGE[k], NUDGE[k]);
					}
					if (!fixed[b]) {
						at[b] = want[b] + clamp(wrap(at[b] + shortBy * (fixed[a] ? 0.8f : 0.4f) - want[b]), -NUDGE[k], NUDGE[k]);
					}
				}
			}
			float[] home = new float[n];
			for (int j = 0; j < n; j++) {
				home[j] = LAND_R[k] + (h(seed, first + j, 3, 21) - 0.5f) * 10.0f;
			}
			float[] out = home.clone();
			for (int round = 0; round < 8; round++) {
				for (int a = 0; a < n; a++) {
					for (int b = 0; b < a; b++) {
						float between = hypot(out[a] * cos(at[a]) - out[b] * cos(at[b]), out[a] * sin(at[a]) - out[b] * sin(at[b]));
						float shortBy = ROOM[k] - between;
						if (shortBy <= 0.1f) {
							continue;
						}
						float way = out[a] >= out[b] ? 1.0f : -1.0f;
						// (further, to get out of the way of the rider's, which stays)
						float most = fixed[a] || fixed[b] ? OUT_IN * 1.5f : OUT_IN;
						if (!fixed[a]) {
							out[a] = clamp(out[a] + way * shortBy * (fixed[b] ? 1.0f : 0.6f), home[a] - most, home[a] + most);
						}
						if (!fixed[b]) {
							out[b] = clamp(out[b] - way * shortBy * (fixed[a] ? 1.0f : 0.6f), home[b] - most, home[b] + most);
						}
					}
				}
			}
			for (int j = 0; j < n; j++) {
				int i = first + j;
				boolean isRider = fixed[j];
				float restAt = at[j];
				float slid = isRider ? 0.0f : slidAll;
				// (where it strikes, short of there by its slide)
				float a = restAt - slid;
				float r = out[j];
				land[i][0] = r * cos(a);
				land[i][1] = grounds[i] + SIT[ring];
				land[i][2] = r * sin(a);
				float lean = isRider ? 0.24f : LEAN[k] + (h(seed, i, 3, 22) - 0.5f) * 0.22f;
				// (the outer edge up: about the way round the ring; turned much as it was turning when let go)
				float on = phi(fall[i] + 1.0f);
				float spinOwn = (h(seed, i, 3, 26) - 0.5f) * 0.16f;
				// (the rider's still facing the machine, turned as far as it has gone round)
				float yaw = isRider ? -(restAt - atan2(seeds[i][1], seeds[i][0])) : (spinOwn - OMEGA[k]) * on;
				float[] q = OrQuat.mul(OrQuat.axis(v3(-sin(restAt), 0.0f, cos(restAt)), lean), OrQuat.axis(v3(0.0f, 1.0f, 0.0f), yaw));
				System.arraycopy(q, 0, landQ[i], 0, 4);
				// (in proportion to how far out it is: round the same angle whichever)
				float slide = isRider ? 0.0f : SKID_L[k] * sign * r / LAND_R[k];
				rest[i][0] = land[i][0] - sin(a) * slide;
				rest[i][1] = land[i][1];
				rest[i][2] = land[i][2] + cos(a) * slide;
			}
		}
		land[0][0] = seeds[0][0] * 0.3f;
		land[0][1] = grounds[0] + SIT[0];
		land[0][2] = seeds[0][1] * 0.3f;
		float a = h(seed, 0, 3, 24) * TAU;
		float[] q0 = OrQuat.axis(v3(cos(a), 0.0f, sin(a)), rider == 0 ? 0.05f : LEAN[0]);
		System.arraycopy(q0, 0, landQ[0], 0, 4);
		System.arraycopy(land[0], 0, rest[0], 0, 3);
	}

	/** The land under each island's resting place, over the origin's (after {@link #landings}). Server only. */
	public void restGrounds(float[] grounds) {
		for (int i = 0; i < OR_N; i++) {
			rest[i][1] = grounds[i] + SIT[ring(i)];
		}
	}

	/** Where island i is in flight (before its fall), at strike second t. */
	private Pose flight(int i, float t) {
		int k = ring(i);
		float[] p = pivot(i);
		float[] s = seeds[i];
		boolean isRider = rider == i;
		float since = t - lift[i];
		// (breaking free in heaves, each with its thud, taken up into the climb after the last; the middle one's is the
		// spindle's blow from below)
		float fade = 1.0f - smooth(since / 2.5f);
		float hoist = 0.0f;
		float asideX = 0.0f, asideZ = 0.0f;
		float[] tip = OrQuat.id();
		if (fade > 0.0f) {
			for (Heave hv : heaves[i]) {
				float sec = t - hv.t();
				if (sec <= 0.0f) {
					continue;
				}
				float e = heave(sec, hv.keep());
				hoist += hv.up() * e * fade * (isRider ? 0.35f : 1.0f);
				float kk = fade * (isRider ? 0.25f : 1.0f);
				float slid = smooth(sec / 0.3f) * kk;
				asideX = asideX + hv.slide()[0] * slid;
				asideZ = asideZ + hv.slide()[1] * slid;
				if (hv.tilt() > 0.0f) {
					tip = OrQuat.mul(OrQuat.axis(v3(cos(hv.axis()), 0.0f, sin(hv.axis())), hv.tilt() * e * kk), tip);
				}
			}
		}
		// (the middle one rides the spindle up in one heavy push; the others lift in their own time)
		float u = i == 0 ? 0.5f * smooth(since / 3.3f) + 0.5f * smoother(since / 3.3f) : smoother(since / 5.8f);
		// (the middle one carried a little past its height before it settles on the spindle)
		float pop = 0.0f;
		if (i == 0) {
			float sn = sin(clamp((t - 4.5f) / 1.5f, 0.0f, 1.0f) * PI);
			pop = 1.6f * (sn * sn);
		}
		float spin = smooth((t - OR_T_SPIN) / 4.5f);
		float r0 = sqrt(s[0] * s[0] + s[1] * s[1]);
		float th0 = atan2(s[1], s[0]);
		// (the rider's island goes round with its ring, at its speed, but on a path of its own out past the rings (RIDE_R, RIDE_H), turning to
		// face the machine as it goes: the rider's view is carried with its turn (OrRide). Horizon hangs it there still: the port departs from
		// it here by the owner's decision, 2026-12-12)
		boolean apart = isRider && k != 0;
		float delta = OMEGA[k] * phi(t);
		float th = th0 + delta;
		float orbit = apart ? RIDE_R : R_ORB[k];
		float high = apart ? RIDE_H : H_ORB[k];
		// (most of the outer ones swing out as they tear free, before they have the height, and grind the pit's lip)
		float wild = h(seed, i, 3, 28);
		float lurch = 0.0f;
		if (k == 2 && !isRider && wild > 0.3f) {
			float w = clamp((t - lift[i] - 0.1f) / 2.4f, 0.0f, 1.0f);
			float sn = sin(w * PI);
			lurch = (5.0f + 6.0f * (wild - 0.3f)) * (sn * sn);
		}
		// (and they go out ahead of their climb, low over whatever stands round about)
		float out = k == 2 && !apart ? smoother((t - lift[i]) / 4.5f) : u;
		float r = (r0 + (orbit - r0) * out) * (1.0f - (k == 2 && !apart ? 0.12f * spin : 0.0f)) + lurch;
		float y = p[1] + pop + hoist + (high - p[1]) * u + u * 2.4f * sin(0.8f * t + (float) i * 1.7f) * (isRider ? 0.4f : 1.0f);
		y -= 0.35f * lurch;
		float axis = h(seed, k, 3, 25) * TAU;
		float tilt = apart ? 0.0f : TILT[k] * (1.0f + 0.7f * spin);
		y += u * r * sin(tilt) * sin(th - axis);
		float[] c = k == 0 ? v3(p[0], y, p[2]) : v3(r * cos(th) + asideX, y, r * sin(th) + asideZ);
		float spinOwn = (h(seed, i, 3, 26) - 0.5f) * 0.16f;
		// (the middle one is one piece with the cradle and the top cog under it, and turns just as that cog does)
		// (the rider's turned exactly as far as it has gone round, so it faces the machine all the way)
		float yaw = isRider ? (apart ? -delta : 0.0f) : k == 0 ? machine.driveTurn(t) : u * (-delta + spinOwn * phi(t));
		float bank = u * (0.06f * sin(0.55f * t + (float) i) + 0.16f * spin * (1.0f + (float) (i % 3) * 0.3f)) * (k == 0 ? 0.0f : isRider ? 0.2f : 1.0f);
		// (leant out, so their green tops are seen from the land round about)
		float leanOut = k == 0 ? 0.0f : u * (isRider ? 0.08f : 0.40f + 0.12f * h(seed, i, 3, 27));
		float ringTilt = u * (isRider ? tilt * 0.25f : tilt);
		float[] q = OrQuat.axis(v3(0.0f, 1.0f, 0.0f), yaw);
		q = OrQuat.mul(OrQuat.axis(v3(-sin(th), 0.0f, cos(th)), bank - leanOut), q);
		q = OrQuat.mul(OrQuat.axis(v3(cos(axis), 0.0f, sin(axis)), -ringTilt), q);
		q = OrQuat.mul(tip, q);
		return new Pose(q, c);
	}

	/** Where island i is at strike second t: its flight, its fall, the knocks it takes, its slide. */
	public Pose pose(int i, float t) {
		Pose p = path(i, t);
		List<Knock> ks = knocks.get(i);
		if (ks.isEmpty()) {
			return p;
		}
		float[] c = p.c();
		float[] q = p.q();
		// (shaken out of it by the time it strikes, so it lands where it is laid down)
		float fade = 1.0f - smooth((t - (hit(i) - 0.7f)) / 0.6f);
		for (Knock k : ks) {
			float tau = t - k.t();
			if (tau <= 0.0f || tau >= 3.5f || fade <= 0.0f) {
				continue;
			}
			float end = fade * (1.0f - smooth((tau - 2.5f) / 1.0f));
			c[1] += k.up() * end * 1.35f * (1.0f - exp(-14.0f * tau)) * exp(-1.5f * tau);
			q = OrQuat.mul(OrQuat.axis(k.axis(), 1.2f * k.tilt() * end * sin(5.0f * tau) * exp(-2.4f * tau)), q);
		}
		return new Pose(q, c);
	}

	private static float exp(float a) {
		return (float) StrictMath.exp(a);
	}

	/** Its way, with nothing knocking it about. */
	private Pose path(int i, float t) {
		float f = fall[i];
		if (t < f) {
			return flight(i, t);
		}
		int k = ring(i);
		float d = FALL_T[k];
		float u = clamp((t - f) / d, 0.0f, 1.0f);
		Pose a = flight(i, f);
		Pose b = flight(i, f - 0.05f);
		float[] v0 = {(a.c()[0] - b.c()[0]) * 20.0f, (a.c()[1] - b.c()[1]) * 20.0f, (a.c()[2] - b.c()[2]) * 20.0f};
		float[] p1 = land[i];
		// (how it will drive on once it strikes)
		float slide0 = rest[i][0] - p1[0], slide1 = rest[i][2] - p1[2];
		float len = hypot(slide0, slide1);
		float[] c;
		float[] q;
		if (k == 0) {
			// (the middle one straight down, ending steep)
			float e = (float) StrictMath.pow(u, 1.35f);
			float e2 = e * e, e3 = e * e * e;
			float[] hm = {2.0f * e3 - 3.0f * e2 + 1.0f, e3 - 2.0f * e2 + e, -2.0f * e3 + 3.0f * e2, e3 - e2};
			float[] m0 = {v0[0] * d * 0.8f, v0[1] * d * 0.8f + 8.0f, v0[2] * d * 0.8f};
			float[] m1 = {(p1[0] - a.c()[0]) * 0.25f, -(a.c()[1] - p1[1]) * 2.1f, (p1[2] - a.c()[2]) * 0.25f};
			c = new float[3];
			for (int n = 0; n < 3; n++) {
				c[n] = hm[0] * a.c()[n] + hm[1] * m0[n] + hm[2] * p1[n] + hm[3] * m1[n];
			}
			q = OrQuat.slerp(a.q(), landQ[i], smooth(u * 1.05f));
		} else {
			// (carried on round the way it was going, losing a little of it, and arcing down ever more steeply: its
			// bearing a curve from its own speed into the speed it strikes at, never turning back)
			float r0 = hypot(a.c()[0], a.c()[2]), th0 = atan2(a.c()[2], a.c()[0]);
			float r1 = hypot(p1[0], p1[2]), th1 = atan2(p1[2], p1[0]);
			float turn = wrap(th1 - th0);
			float w0 = wrap(th0 - atan2(b.c()[2], b.c()[0])) * 20.0f;
			float w1 = (OMEGA[k] < 0.0f ? -1.0f : 1.0f) * 2.0f * len / SKID_T[k] / r1;
			// (what it must lose it loses over the whole way down, not at a stroke as it is let go)
			float m0 = fit(turn, w0, d, 2.6f), m1 = fit(turn, w1, d, 0.9f);
			float u2 = u * u, u3 = u * u * u;
			float th = th0 + m0 * (u3 - 2.0f * u2 + u) + turn * (-2.0f * u3 + 3.0f * u2) + m1 * (u3 - u2);
			// (the rider's comes in from its own path out past the rings without a lurch inward as it is let go: eased in and out to the second
			// derivative, as its camera rides it)
			float r = r0 + (r1 - r0) * (i == rider ? smoother(u) : smooth(u));
			float drop = p1[1] - a.c()[1] - v0[1] * d;
			float y = a.c()[1] + v0[1] * d * u + drop * (0.45f * u2 + 0.55f * u3);
			// (still turning as it was as it leaves, coming round to how it will lie)
			c = v3(r * cos(th), y, r * sin(th));
			q = OrQuat.slerp(flight(i, Math.min(t, f + d)).q(), landQ[i], smooth(u));
		}
		// (it drives on into the land as it strikes, nose down, bucking twice over what it meets, and comes to rest)
		float after = Math.max(t - f - d, 0.0f);
		if (after > 0.0f) {
			c = p1.clone();
			q = landQ[i].clone();
			if (len > 0.1f) {
				float s = Math.min(after / SKID_T[k], 1.0f);
				float go = 1.0f - (1.0f - s) * (1.0f - s);
				for (int n = 0; n < 3; n++) {
					c[n] += (rest[i][n] - p1[n]) * go;
				}
				float first = heave(after - 0.04f * SKID_T[k], 0.0f), second = heave(after - 0.36f * SKID_T[k], 0.0f);
				c[1] += 0.7f * first + 0.4f * second;
				q = OrQuat.mul(OrQuat.axis(v3(slide1, 0.0f, -slide0), 0.68f * s * (1.0f - s) + 0.035f * first - 0.02f * second), q);
			}
			c[1] -= 1.7f * (1.0f - exp(-7.0f * after));
		}
		return new Pose(q, c);
	}

	private static float fit(float turn, float w, float d, float most) {
		return Math.abs(turn) < 1e-3f || w * turn <= 0.0f ? 0.0f : turn * Math.min(w * d / turn, most);
	}

	/** When island i strikes the land. */
	public float hit(int i) {
		return fall[i] + FALL_T[ring(i)];
	}

	/** Where a point of island i (from the origin, as it lay) is at t. */
	public float[] apply(int i, float t, float[] x) {
		float[] p = pivot(i);
		Pose pose = pose(i, t);
		float[] r = OrQuat.rot(pose.q(), v3(x[0] - p[0], x[1] - p[1], x[2] - p[2]));
		return v3(pose.c()[0] + r[0], pose.c()[1] + r[1], pose.c()[2] + r[2]);
	}

	/**
	 * The warp's data at t ({@code globals.warp_data}, {@code WorldWarp.data}): <b>216 floats</b>, twelve an island (3 vec4s):
	 * its turn (x, y, z, w); where its pivot is now and its base (x, y, z, base); its seed point x, z, its pivot's y as it lay, and 1
	 * (0: nothing to move). The warp's own shader reads it (shaders/warp/orrery_*.glsl: {@code orbWarpData[3i .. 3i + 2]}).
	 */
	public float[] warpData(float t) {
		float[] out = new float[OR_N * 12];
		for (int i = 0; i < OR_N; i++) {
			warpOf(i, t, out, 12 * i);
		}
		return out;
	}

	/** Island i's twelve floats of {@link #warpData} at t (for the tests: a client's islands against the server's). */
	float[] warpDataOf(int i, float t) {
		float[] out = new float[12];
		warpOf(i, t, out, 0);
		return out;
	}

	/** Island i's twelve floats of {@link #warpData} at t, written to {@code out} from {@code at}. */
	void warpOf(int i, float t, float[] out, int at) {
		Pose pose = pose(i, t);
		float[] p = pivot(i);
		out[at] = pose.q()[0];
		out[at + 1] = pose.q()[1];
		out[at + 2] = pose.q()[2];
		out[at + 3] = pose.q()[3];
		out[at + 4] = pose.c()[0];
		out[at + 5] = pose.c()[1];
		out[at + 6] = pose.c()[2];
		out[at + 7] = base[i];
		out[at + 8] = p[0];
		out[at + 9] = p[2];
		out[at + 10] = p[1];
		out[at + 11] = 1.0f;
	}

	/**
	 * The pass's words at t ({@code pass_data}): the layout of {@link OrWords} (up to {@code PASS_LEN}; shorter while the shade is
	 * not baked and from 6.2 s on without the cracks' words: the length is part of what the pass reads). Calls
	 * {@code OrMachine.sparks}, {@code solidWords} and {@code OrShadow.Shade.poses}, so it needs those.
	 */
	public int[] passWords(float t) {
		OrBuf out = new OrBuf(PASS_CAP);
		out.pushF((float) OR_N).pushF(0.0f).pushF(terrain ? 1.0f : 0.0f).pushF(rider < 0 ? -1.0f : (float) rider);
		float[][] qs = new float[OR_N][];
		for (int i = 0; i < OR_N; i++) {
			Pose pose = pose(i, t);
			qs[i] = pose.q();
			float[] up = OrQuat.rot(pose.q(), v3(0.0f, 1.0f, 0.0f));
			float rad = ring(i) == 0 ? 19.0f : ring(i) == 1 ? 18.0f : 17.0f;
			out.pushF(pose.c()[0], pose.c()[1], pose.c()[2], rad, up[0], up[1], up[2], hit(i));
		}
		for (int i = 0; i < OR_N; i++) {
			out.pushF(land[i][0], land[i][1] - SIT[ring(i)], land[i][2], hit(i));
		}
		for (int i = 0; i < OR_N; i++) {
			out.pushF(seeds[i][0], seeds[i][1]);
		}
		// (the clockwork's blows of the last few seconds, then where it grinds now)
		out.resize(OrWords.EVENT_AT);
		// (the pass takes forty: the newest, when more are live)
		int live = 0;
		for (float[] e : blows) {
			if (t >= e[0] && t - e[0] < 2.6f) {
				live++;
			}
		}
		int skip = Math.max(live - OrWords.EVENTS_MAX, 0);
		out.push(0);
		int n = 0, seen = 0;
		for (float[] e : blows) {
			if (t >= e[0] && t - e[0] < 2.6f) {
				if (seen++ < skip) {
					continue;
				}
				n++;
				out.pushF(e);
			}
		}
		out.setF(OrWords.EVENT_AT, (float) n);
		out.resize(460);
		// (the pass's wound sky: the real sun's angle as it fired, the moon's phase, and whether to wind it)
		if (sky != null) {
			out.setF(OrWords.SKY_ANGLE_AT, sky[0]);
			out.setF(OrWords.MOON_AT, sky[1]);
			out.setF(OrWords.WIND_AT, sky[2]);
		}
		int sparked = 0;
		for (float[] s : machine.sparks(this, t)) {
			if (sparked++ == OrWords.SPARKS_MAX) {
				break;
			}
			out.pushF(s);
		}
		out.resize(OrWords.PUFF_AT);
		// (past the clockwork's: the dust each heave knocks out of the cracks, then, while they show, the cracks)
		if (cracks != null) {
			int np = puffs.length / OrWords.PUFF;
			out.pushF((float) np);
			for (int k = 0; k < np; k++) {
				int at = k * OrWords.PUFF;
				int island = (int) puffs[at];
				out.pushF(puffs[at + 1], puffs[at + 2], base[island] + OR_THICK + 0.5f, puffs[at + 3], puffs[at + 4]);
			}
			out.resize(OrWords.SEG_AT);
			if (t < OR_T_CRACKS_GONE) {
				out.pushF((float) (cracks.segs.length / OrCracks.SEG));
				out.pushF(cracks.segs);
				// (each island's depth: from it the pass knows the cut's floor from the land as it stood)
				out.resize(OrWords.BASE_AT);
				out.pushF(base);
				out.resize(OrWords.MAP_AT);
				out.extend(cracks.words);
			}
		}
		// (the islands' own shadows: each one's turn, and the map of what they are)
		if (shade != null) {
			shade.poses(this, qs, out);
		}
		// (and the machine's: the rods and wheels it casts its own with)
		if (terrain && t > OR_T_WAKE) {
			out.resize(OrWords.MC_AT);
			out.extend(machine.solidWords(this, t));
		}
		return out.toArray();
	}

	/** Room for a whole pass's words, the machine's included. */
	private static final int PASS_CAP = OrWords.PASS_LEN + 16;

	/** The fracture worked out: kept, with where each heave knocks dust out of it ({@link #puffs}). Server only (a client is sent both: CRACKS). */
	public void setCracks(OrCracks.Cracks cracks) {
		List<float[]> list = new ArrayList<>();
		for (int i = 0; i < OR_N; i++) {
			Heave[] hs = heaves[i];
			float[] s = seeds[i];
			for (int n = 0; n < hs.length; n++) {
				Heave hv = hs[n];
				// (the middle one's blow; of a ring one's, the last strain and the tear)
				if (n + 2 < hs.length) {
					continue;
				}
				boolean tear = i != 0 && n + 1 == hs.length;
				float upSide = i == 0 ? h(seed, n, 4, 49) * TAU : hv.axis() - HALF_PI;
				float when = tear ? hv.t() + 0.1f : hv.t() + HEAVE_THUD;
				float size = tear ? 1.0f : 0.45f + 0.2f * hv.up();
				int kk = tear || i == 0 ? 2 : 1;
				for (int k = 0; k < kk; k++) {
					float a = upSide + (float) k * 2.8f;
					float[] q = cracks.lip(s, a);
					list.add(new float[] {(float) i, when, q[0], q[1], size * (k > 0 ? 0.8f : 1.0f)});
				}
			}
		}
		// (the pass reads them newest first, and no more than it has room for)
		list.sort((a, b) -> cmp(a[1], b[1]));
		int n = Math.min(list.size(), PUFFS_MAX);
		float[] flat = new float[n * OrWords.PUFF];
		for (int k = 0; k < n; k++) {
			System.arraycopy(list.get(k), 0, flat, k * OrWords.PUFF, OrWords.PUFF);
		}
		this.puffs = flat;
		this.cracks = cracks;
	}

	/** The clockwork's blows worked out again from the islands as they stand ({@code note_events}): the machine's replace the machine's, the contacts stay; sorted by when. */
	public void noteEvents() {
		if (!terrain) {
			return;
		}
		List<float[]> contacts = new ArrayList<>();
		for (float[] b : blows) {
			if (b[4] == OR_CONTACT) {
				contacts.add(b);
			}
		}
		blows.clear();
		for (OrMachine.Event e : machine.events(this)) {
			blows.add(new float[] {e.t(), e.at()[0], e.at()[1], e.at()[2], (float) e.kind()});
		}
		if (!contacts.isEmpty()) {
			blows.addAll(contacts);
			blows.sort((a, b) -> cmp(a[0], b[0]));
		}
	}

	/** The landing simulation's blows on the land added, sorted in ({@code OrWords.CONTACT} floats each). Server only. */
	public void addContacts(float[] flat) {
		for (int k = 0; k + OrWords.CONTACT <= flat.length; k += OrWords.CONTACT) {
			blows.add(java.util.Arrays.copyOfRange(flat, k, k + OrWords.CONTACT));
		}
		blows.sort((a, b) -> cmp(a[0], b[0]));
	}

	/** The blows on the land so far, as {@code OrWords.CONTACT} floats each. */
	public float[] contacts() {
		OrFloats out = new OrFloats();
		for (float[] b : blows) {
			if (b[4] == OR_CONTACT) {
				out.add(b);
			}
		}
		return out.toArray();
	}

	/** Island i's knocks so far, in order. */
	public List<Knock> knocks(int i) {
		return knocks.get(i);
	}

	/** The landing simulation says island i flew into something. Server only; the KNOCKS part carries them. */
	public void addKnock(int i, Knock k) {
		knocks.get(i).add(k);
	}

	/**
	 * What the server has worked out of one kind of fact, ready to send (null if it has not yet): the producer's side of
	 * {@link OrFacts}. {@code RUBBLE} is not the geo's (the plan holds the rubble: {@link OrFacts#split}), so it is always null here;
	 * GEARS is null until a gear's ground is known, CRACKS until the fracture is worked out, SHADE until it is baked.
	 */
	public OrFacts.Part part(OrFacts.Kind kind) {
		switch (kind) {
			case LAND:
				return new OrFacts.Land(base.clone(), flat(land), flat(landQ), flat(rest));
			case GEARS: {
				float[] g = new float[12];
				boolean any = false;
				for (int k = 0; k < 4; k++) {
					if (gearGround[k] != null) {
						any = true;
						g[3 * k] = 1.0f;
						g[3 * k + 1] = gearGround[k][0];
						g[3 * k + 2] = gearGround[k][1];
					}
				}
				return any ? new OrFacts.Gears(g) : null;
			}
			case KNOCKS: {
				int[] counts = new int[OR_N];
				OrFloats data = new OrFloats();
				for (int i = 0; i < OR_N; i++) {
					counts[i] = knocks.get(i).size();
					for (Knock k : knocks.get(i)) {
						data.add(k.t(), k.up(), k.axis()[0], k.axis()[1], k.axis()[2], k.tilt());
					}
				}
				return new OrFacts.Knocks(counts, data.toArray());
			}
			case CONTACTS:
				return new OrFacts.Contacts(contacts());
			case CRACKS:
				return cracks == null ? null : new OrFacts.Cracks(cracks.segs.clone(), cracks.words.clone(), puffs.clone());
			case SHADE:
				return shade == null ? null : new OrFacts.Shade(shade.reach.clone(), shade.words.clone());
			default:
				return null;
		}
	}

	/** A fact come from the server, taken in: the consumer's side of {@link OrFacts} (the client's {@code OrClient}). {@code Rubble} is not the geo's. */
	public void apply(OrFacts.Part part) {
		switch (part) {
			case OrFacts.Land p -> {
				System.arraycopy(p.base(), 0, base, 0, OR_N);
				for (int i = 0; i < OR_N; i++) {
					System.arraycopy(p.land(), 3 * i, land[i], 0, 3);
					System.arraycopy(p.landQ(), 4 * i, landQ[i], 0, 4);
					System.arraycopy(p.rest(), 3 * i, rest[i], 0, 3);
				}
			}
			case OrFacts.Gears p -> {
				for (int k = 0; k < 4; k++) {
					gearGround[k] = p.gears()[3 * k] != 0.0f ? new float[] {p.gears()[3 * k + 1], p.gears()[3 * k + 2]} : null;
				}
			}
			case OrFacts.Knocks p -> {
				int at = 0;
				for (int i = 0; i < OR_N; i++) {
					List<Knock> ks = knocks.get(i);
					ks.clear();
					for (int n = 0; n < p.counts()[i]; n++, at += OrWords.KNOCK) {
						float[] d = p.data();
						ks.add(new Knock(d[at], d[at + 1], new float[] {d[at + 2], d[at + 3], d[at + 4]}, d[at + 5]));
					}
				}
			}
			case OrFacts.Contacts p -> {
				blows.removeIf(b -> b[4] == OR_CONTACT);
				addContacts(p.blows());
			}
			case OrFacts.Cracks p -> {
				this.cracks = OrCracks.Cracks.ofFacts(p.segs(), p.map());
				this.puffs = p.puffs().clone();
			}
			case OrFacts.Shade p -> this.shade = new OrShadow.Shade(p.map().clone(), p.reach().clone());
			case OrFacts.Rubble p -> {
				// (not the geo's: the client's renderer takes the rubble)
			}
		}
	}

	private static float[] flat(float[][] rows) {
		int w = rows[0].length;
		float[] out = new float[rows.length * w];
		for (int i = 0; i < rows.length; i++) {
			System.arraycopy(rows[i], 0, out, i * w, w);
		}
		return out;
	}
}
