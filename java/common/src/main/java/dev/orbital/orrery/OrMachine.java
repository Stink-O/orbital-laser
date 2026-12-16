package dev.orbital.orrery;

import static dev.orbital.orrery.OrMachineMath.asin;
import static dev.orbital.orrery.OrMachineMath.atan2;
import static dev.orbital.orrery.OrMachineMath.cos;
import static dev.orbital.orrery.OrMachineMath.exp;
import static dev.orbital.orrery.OrMachineMath.sin;
import static dev.orbital.orrery.OrMachineMath.sqrt;

import dev.orbital.Blocks;
import dev.orbital.util.RustMath;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The Orrery's machine (or_machine.rs): the copper clockwork the beam wakes under the land. A telescopic spindle with a caged
 * section for the small sun, four great gears that unfold like fans once the middle island has ridden up past them, pinions meshing
 * with them, a flyball governor, and seventeen two-bone arms whose claws seize the islands and carry them exactly as
 * {@code OrGeo.pose} says. It all comes apart in the fall and is left lying in the land as real blocks.
 *
 * <p>The renderer draws boxes in groups: {@link #boxes} (once a strike) and {@link #poses} (each frame): both go to
 * {@link OrRender} as they are. Everything here is worked out from {@code t} and an {@code OrGeo} alone, so any frame can be asked
 * for in any order, on the server or on a client. The Rust's thread-locals are gone: the one cache (each island's grip) is kept per
 * geo, weakly, and rebuilt when the island's base changes, as the Rust's was.
 *
 * <p><b>Owner: package B</b> (the machine, its boxes, poses, arms, gears, shadows' solids, the wreck's blocks). <b>Frozen</b> in stage
 * 0: the constants and every signature (the two flagged "guess", {@link #events} and {@link #gearSeats}, are kept as they were).
 * Called by: {@code OrGeo} (A: {@code passWords} takes {@link #sparks}, {@link #solidWords}; {@code noteEvents} {@link #events};
 * {@code flight} {@link #driveTurn}), {@code OrPlan} (A: {@link #gearLooks}, {@link #gearSeats}, {@link #wreck}), {@code OrClient}
 * (D: {@link #boxes} once, {@link #poses} each frame), {@code OrSounds} (C: {@link #events}).
 *
 * <p>All the numbers are the Rust's, in single precision, in the Rust's order of operations, so the golden dumps hold to the last
 * place (the sines and cosines are libm's: {@link OrMachineMath}).
 */
public final class OrMachine {
	private OrMachine() {}

	/** What the boxes are made of ({@code render.set-boxes}'s palette, with no tints). */
	public static final List<String> PALETTE = List.of("minecraft:copper_block", "minecraft:cut_copper", "minecraft:exposed_copper",
			"minecraft:weathered_cut_copper", "minecraft:oxidized_copper", "minecraft:chiseled_copper", "minecraft:copper_grate",
			"minecraft:waxed_copper_bulb[lit=true]", "minecraft:polished_deepslate", "minecraft:gold_block", "minecraft:exposed_cut_copper");
	/** The same, as the wreck is laid down in the world: waxed, so it keeps its colours. */
	public static final List<String> WRECK_AS = List.of("minecraft:waxed_copper_block", "minecraft:waxed_cut_copper", "minecraft:waxed_exposed_copper",
			"minecraft:waxed_weathered_cut_copper", "minecraft:waxed_oxidized_copper", "minecraft:waxed_chiseled_copper", "minecraft:waxed_copper_grate",
			"minecraft:waxed_copper_bulb[lit=true]", "minecraft:polished_deepslate", "minecraft:gold_block", "minecraft:waxed_exposed_cut_copper");

	/** The boxes' palette as {@code OrRender.setBoxes} takes it (no tints). */
	public static OrRender.Palette palette() {
		return OrRender.Palette.plain(PALETTE);
	}

	private static final int COPPER = 0, CUT = 1, EXPOSED = 2, WEATHERED = 3, OXIDIZED = 4, CHISELED = 5, GRATE = 6, BULB = 7, SLATE = 8, GOLD = 9,
			EXCUT = 10;

	// ---- the groups -----------------------------------------------------------------------------------------------------------
	/** The spindle's five sections, from the bottom; the six posts of the sun's cage; the turning shoulder collars; the cradle under the middle island. */
	static final int G_SEC = 0, G_POST = 5, G_COLLAR = 11, G_CROWN = 13;
	/** Each great gear's hub; the gears' leaves (8, 6, 6, 6); the five pinions' brackets and the pinions; the governor's four flyballs. */
	static final int G_HUB = 14, G_SECT = 18, G_BRACKET = 44, G_PINION = 49, G_GOV = 54;
	/** The arms, {@code ARM_PARTS} groups each, island 1 first: upper sleeve, upper rod and elbow, fore sleeve, fore rod, palm, three prongs. */
	static final int G_ARM = 58, ARM_PARTS = 8;
	/** The groups: how many {@link #poses} places (the spindle's five sections, six posts, two collars, the cradle, four hubs, their leaves, pinions, governor, 17 arms of 8). */
	public static final int GROUPS = G_ARM + (OrGeo.OR_N - 1) * ARM_PARTS;

	private static final float PI = (float) Math.PI, TAU = (float) (2.0 * Math.PI), FRAC_PI_2 = (float) (Math.PI / 2.0);

	// ---- the spindle ----------------------------------------------------------------------------------------------------------
	/** Each section's bottom and top with the machine standing. */
	private static final float[] SEC_LO = {-52.0f, 2.0f, 26.0f, 44.0f, 80.0f};
	private static final float[] SEC_HI = {2.0f, 26.0f, 44.0f, 61.0f, 89.0f};

	private static float secMid(int k) {
		return (SEC_LO[k] + SEC_HI[k]) * 0.5f;
	}

	/** The cage's posts: how far out, and their middle's height. */
	private static final float CAGE_R = 10.0f, CAGE_Y = 70.5f;
	/** The shoulder collars' heights (outer arms', inner arms') and the section each rides. */
	private static final float[] COLLAR_Y = {28.0f, 56.0f};
	private static final int[] COLLAR_SEC = {2, 3};
	/** How far from the axis the shoulders are. */
	private static final float SH_R = 12.5f;
	/** How far over its palm a claw's points reach. */
	static final float GRIP_UP = 7.0f;
	/** The crown's height under the middle island's pivot (its prongs reach up into the rock). */
	private static final float CROWN_UNDER = 18.0f;
	/**
	 * The top great gear: the small fast one, made fast right under the crown (its middle this far under the crown's), and the crown
	 * and the middle island turn with it as one piece ({@link #driveTurn}).
	 */
	static final int DRIVE = 3;
	static final float COG_UNDER = 3.4f;
	/** The drive turns from here (the island risen clear of its socket), and once the cog has torn off runs down in this. */
	static final float DRIVE_FROM = OrGeo.OR_T_BREACH + 1.6f;
	private static final float DRIVE_DOWN = 2.6f;
	/** When the middle island's fall has broken the cage: the posts, the cap and the upper column go over. */
	private static final float T_BREAK = OrGeo.OR_T_CORE + 1.55f;
	/** Everything lies still by now: the wreck is laid as the machine lies then. */
	static final float REST = OrGeo.OR_T_CORE + 6.0f;
	/** The governor's balls burst off just before the first gear shears. */
	private static final float T_GOV = OrGeo.OR_GEAR_SHEAR[0] - 0.45f;

	// ---- small maths ----------------------------------------------------------------------------------------------------------
	private static float smooth(float u) {
		return OrGeo.smooth(u);
	}

	private static float[] add(float[] a, float[] b) {
		return new float[] {a[0] + b[0], a[1] + b[1], a[2] + b[2]};
	}

	private static float[] sub(float[] a, float[] b) {
		return new float[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]};
	}

	private static float[] mul(float[] a, float s) {
		return new float[] {a[0] * s, a[1] * s, a[2] * s};
	}

	private static float lerp(float a, float b, float u) {
		return a + (b - a) * u;
	}

	private static float[] mix(float[] a, float[] b, float u) {
		return new float[] {lerp(a[0], b[0], u), lerp(a[1], b[1], u), lerp(a[2], b[2], u)};
	}

	private static float[] v3(float x, float y, float z) {
		return new float[] {x, y, z};
	}

	/** A turn about the upright: +x goes to (cos a, 0, -sin a). */
	private static float[] yaw(float a) {
		float h = a * 0.5f;
		return new float[] {0.0f, sin(h), 0.0f, cos(h)};
	}

	/** A turn about z: +x goes up to (cos a, sin a, 0). */
	private static float[] pitch(float a) {
		float h = a * 0.5f;
		return new float[] {0.0f, 0.0f, sin(h), cos(h)};
	}

	private static float[] qMul(float[] a, float[] b) {
		return OrQuat.mul(a, b);
	}

	private static float[] qRot(float[] q, float[] v) {
		return OrQuat.rot(q, v);
	}

	private static float[] qAxis(float[] ax, float a) {
		return OrQuat.axis(ax, a);
	}

	private static float[] qConj(float[] q) {
		return OrQuat.conj(q);
	}

	/** The machine's own slerp (not {@code OrQuat.slerp}: the cut-off and the clamp differ). */
	private static float[] slerp(float[] a, float[] b, float t) {
		float[] bb = b;
		float d = a[0] * bb[0] + a[1] * bb[1] + a[2] * bb[2] + a[3] * bb[3];
		if (d < 0.0f) {
			bb = new float[] {-bb[0], -bb[1], -bb[2], -bb[3]};
			d = -d;
		}
		float wa, wb;
		if (d > 0.999f) {
			wa = 1.0f - t;
			wb = t;
		} else {
			float th = OrMachineMath.acos(Math.min(d, 1.0f));
			float s = sin(th);
			wa = sin((1.0f - t) * th) / s;
			wb = sin(t * th) / s;
		}
		float[] q = {a[0] * wa + bb[0] * wb, a[1] * wa + bb[1] * wb, a[2] * wa + bb[2] * wb, a[3] * wa + bb[3] * wb};
		float n = Math.max(sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3]), 1e-6f);
		return new float[] {q[0] / n, q[1] / n, q[2] / n, q[3] / n};
	}

	/** How far p is from the line between a and b. */
	private static float segDist(float[] p, float[] a, float[] b) {
		float[] ab = sub(b, a), ap = sub(p, a);
		float l2 = ab[0] * ab[0] + ab[1] * ab[1] + ab[2] * ab[2];
		float k = l2 > 1e-6f ? RustMath.clampF((ap[0] * ab[0] + ap[1] * ab[1] + ap[2] * ab[2]) / l2, 0.0f, 1.0f) : 0.0f;
		float[] d = sub(ap, new float[] {ab[0] * k, ab[1] * k, ab[2] * k});
		return sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
	}

	private static float sq(float v) {
		return v * v;
	}

	/** Where a group's origin is and how it is turned. */
	static final class Xf {
		final float[] p, q;

		Xf(float[] p, float[] q) {
			this.p = p;
			this.q = q;
		}

		float[] at(float[] local) {
			return add(p, qRot(q, local));
		}
	}

	private static Xf xf(float[] p, float[] q) {
		return new Xf(p, q);
	}

	private static float[] qid() {
		return OrQuat.id();
	}

	// ---- each island's grip ---------------------------------------------------------------------------------------------------
	/** Each island's grip, as last worked out (the strike's seed and the island's base, then the point): the Rust's thread-local, here a field of a map keyed by the geo. */
	private static final class Grips {
		final long[] key = new long[OrGeo.OR_N];
		final float[][] point = new float[OrGeo.OR_N][];

		Grips() {
			java.util.Arrays.fill(key, -1L);
		}
	}

	private static final Map<OrGeo, Grips> GRIPS = Collections.synchronizedMap(new WeakHashMap<>());

	/**
	 * Where island i's claw takes hold, as it lay (from the origin): round the deepest part of the island, the palm a little under the
	 * highest of the rock about it, so its prongs go up into stone on every side and the island is never seen floating clear of its claw.
	 */
	static float[] gripHome(OrGeo g, int i) {
		long key = ((g.seed & 0xFFFF_FFFFL) << 32) | (Float.floatToRawIntBits(g.base[i]) & 0xFFFF_FFFFL);
		Grips gr = GRIPS.computeIfAbsent(g, x -> new Grips());
		if (gr.key[i] == key) {
			return gr.point[i];
		}
		float[] s = g.seeds[i];
		float bestEdge = -Float.MAX_VALUE, bestX = s[0], bestZ = s[1];
		for (int k = 0; k < 17; k++) {
			float r, a;
			if (k == 0) {
				r = 0.0f;
				a = 0.0f;
			} else if (k <= 8) {
				r = 4.0f;
				a = k * TAU / 8.0f;
			} else {
				r = 8.0f;
				a = (k - 8.5f) * TAU / 8.0f;
			}
			float x = s[0] + r * cos(a), z = s[1] + r * sin(a);
			OrGeo.Cell c = g.cell(x, z);
			if (c != null && c.island() == i && c.edge() > bestEdge) {
				bestEdge = c.edge();
				bestX = x;
				bestZ = z;
			}
		}
		float gx = bestX, gz = bestZ;
		// (the rock about it, on average: the palm hard against it, the prongs up into it)
		float sum = 0.0f, n = 0.0f;
		for (int k = 0; k < 13; k++) {
			float r = k == 0 ? 0.0f : 6.0f, a = k == 0 ? 0.0f : k * TAU / 12.0f;
			float x = gx + r * cos(a), z = gz + r * sin(a);
			OrGeo.Cell c = g.cell(x, z);
			if (c != null && c.island() == i && c.edge() >= 3.0f) {
				sum += g.bottom(i, x, z, c.edge());
				n += 1.0f;
			}
		}
		float rock = n > 0.0f ? sum / n : g.base[i] - 4.0f;
		float[] p = {gx, rock - 0.5f, gz};
		gr.key[i] = key;
		gr.point[i] = p;
		return p;
	}

	// ---- the great gears ------------------------------------------------------------------------------------------------------
	/** A great gear. */
	private static final class Gear {
		/** Its radius to the teeth's middles less half a block, and its height with the machine standing. */
		final float r, y;
		/** Its leaves, the teeth on each, and how far out their hinges are. */
		final int leaves, teeth;
		final float hinge;
		/** The section it turns on; which way its leaves hang folded (+1 up, -1 down) and when they swing out (after the middle island has ridden up past). */
		final int sec;
		final float fold, open;
		/** Radians a second at the orbit's full speed. */
		final float rate;
		/** How far out it strikes the ground, how far out it ends, and its bearing. */
		final float strike, rest;

		Gear(float r, float y, int leaves, int teeth, float hinge, int sec, float fold, float open, float rate, float strike, float rest) {
			this.r = r;
			this.y = y;
			this.leaves = leaves;
			this.teeth = teeth;
			this.hinge = hinge;
			this.sec = sec;
			this.fold = fold;
			this.open = open;
			this.rate = rate;
			this.strike = strike;
			this.rest = rest;
		}
	}

	private static final Gear[] GEARS = {
		new Gear(30.0f, 10.5f, 8, 4, 10.0f, 1, -1.0f, 8.1f, 0.34f, 44.0f, 96.0f),
		new Gear(22.0f, 21.5f, 6, 4, 10.0f, 1, 1.0f, 8.6f, -0.52f, 38.0f, 104.0f),
		new Gear(26.0f, 49.0f, 6, 5, 9.0f, 3, -1.0f, 9.35f, 0.43f, 42.0f, 100.0f),
		new Gear(16.0f, 83.5f, 6, 3, 10.0f, 4, -1.0f, 10.8f, -0.74f, 34.0f, 110.0f)};

	static int leafFirst(int k) {
		int n = 0;
		for (int j = 0; j < k; j++) {
			n += GEARS[j].leaves;
		}
		return n;
	}

	private static float toothPitch(int k) {
		return TAU / (float) (GEARS[k].leaves * GEARS[k].teeth);
	}

	/** The pinions: their gear and their bearing (a quarter turn each, so the brackets lie square). */
	private static final int[] PINION_GEAR = {0, 0, 1, 2, 2};
	private static final float[] PINION_BEARING = {0.0f, PI, FRAC_PI_2, -FRAC_PI_2, FRAC_PI_2};
	private static final float PINION_R = 4.6f;
	private static final int PINION_TEETH = 5;

	// ---- what a frame starts from ---------------------------------------------------------------------------------------------

	/** The overload: 0 before the spin-up, 1 as the first island falls. */
	private static float over(float t) {
		return smooth((t - OrGeo.OR_T_SPIN) / 4.5f);
	}

	/** The judder of part k at t, {@code a} blocks at the height of the overload. */
	private static float[] judder(float t, float k, float a0) {
		float a = a0 * over(t) * (1.0f - smooth((t - 36.0f) / 1.0f));
		if (a <= 0.0f) {
			return new float[3];
		}
		return new float[] {sin(47.0f * t + k) * a, sin(59.0f * t + 2.1f * k) * a * 0.5f, sin(53.0f * t + 3.3f * k) * a};
	}

	/** Lamp k's flashing in the overload, 0 or the overload's strength. */
	private static float flicker(float t, int k) {
		float o = over(t);
		return o > 0.0f && sin(t * (13.0f + (k % 5) * 2.0f) + k * 2.7f) > 0.35f ? o : 0.0f;
	}

	/** How far under its working place the standing machine still is. */
	private static float rise(float t) {
		if (t < OrGeo.OR_T_BREACH) {
			float u = smooth((t - OrGeo.OR_T_WAKE) / (OrGeo.OR_T_BREACH - OrGeo.OR_T_WAKE));
			return -112.0f + 23.0f * u + sin(t * 31.0f) * 0.5f * u * (1.0f - u) * 4.0f;
		} else if (t < OrGeo.OR_T_RAISED) {
			float u = (t - OrGeo.OR_T_BREACH) / (OrGeo.OR_T_RAISED - OrGeo.OR_T_BREACH);
			// (a burst, then labouring up in three great heaves)
			return -89.0f * OrMachineMath.pow(1.0f - u, 2.1f) + 1.8f * sin(u * TAU * 3.0f) * u * (1.0f - u);
		}
		float s = t - OrGeo.OR_T_RAISED;
		return -1.5f * exp(-5.0f * s) * sin(15.0f * s);
	}

	/**
	 * Whether bearing {@code az} passes within {@code by} radians of where the rider's island is: as it lay ({@code landed} false) or
	 * where it comes down. (The rider of the middle island has nothing to keep clear of this way.)
	 */
	private static boolean byRider(OrGeo g, float az, boolean landed, float by) {
		int j = g.rider;
		if (j <= 0) {
			return false;
		}
		float at = landed ? atan2(g.land[j][2], g.land[j][0]) : atan2(g.seeds[j][1], g.seeds[j][0]);
		return Math.abs(atan2(sin(az - at), cos(az - at))) < by;
	}

	/** The ground under things that fall, {@code r} from the middle (the pit, its broken lip, the land). */
	static float floorR(OrGeo g, float pit, float r) {
		if (!g.terrain) {
			return 0.0f;
		}
		if (r < OrGeo.OR_R - 3.0f) {
			return pit;
		} else if (r < 101.0f) {
			return pit * (101.0f - r) / (101.0f - (OrGeo.OR_R - 3.0f));
		}
		return 0.0f;
	}

	/** The same at a place: inside the disc, under the island that was cut there. */
	private static float floorAt(OrGeo g, float pit, float x, float z) {
		float r = sqrt(x * x + z * z);
		if (g.terrain && r < OrGeo.OR_R - 3.0f) {
			OrGeo.Cell c = g.cell(x, z);
			if (c != null) {
				return g.base[c.island()] - 10.0f;
			}
		}
		return floorR(g, pit, r);
	}

	private static float pitOf(OrGeo g) {
		float sum = -0.0f;
		for (float b : g.base) {
			sum += b;
		}
		return sum / (float) OrGeo.OR_N - 9.0f;
	}

	/**
	 * A thing broken off: thrown from {@code from} (turned as it was) at {@code v}, falling at {@code grav}, turning over {@code turns}
	 * times about its own {@code axis}, to lie at {@code to}.
	 */
	private static final class Throw {
		final Xf from;
		final float[] v;
		final Xf to;
		final float grav;
		final float[] axis;
		final float turns;

		Throw(Xf from, float[] v, Xf to, float grav, float[] axis, float turns) {
			this.from = from;
			this.v = v;
			this.to = to;
			this.grav = grav;
			this.axis = axis;
			this.turns = turns;
		}

		/** How long it is in the air. */
		float air() {
			float h = from.p[1] - to.p[1];
			float d = v[1] * v[1] + 2.0f * grav * h;
			return d <= 0.0f ? 0.5f : Math.max((v[1] + sqrt(d)) / grav, 0.35f);
		}

		Xf at(float tau) {
			if (tau <= 0.0f) {
				return from;
			}
			float air = air();
			float u = Math.min(tau / air, 1.0f);
			float su = smooth(u);
			float[] q = slerp(from.q, to.q, su);
			if (turns != 0.0f && u < 1.0f) {
				q = qMul(q, qAxis(axis, TAU * turns * su));
			}
			float[] p = mix(from.p, to.p, u);
			if (tau < air) {
				p[1] = from.p[1] + v[1] * tau - 0.5f * grav * tau * tau;
				// (a short drop is not left under the ground it falls to)
				if (from.p[1] <= to.p[1]) {
					p[1] = lerp(from.p[1], to.p[1], su) + 4.0f * u * (1.0f - u) * 3.0f;
				}
			} else {
				float s = tau - air;
				p = to.p.clone();
				if (s < 0.45f) {
					p[1] += 2.2f * sin(PI * s / 0.45f);
				} else if (s < 0.7f) {
					p[1] += 0.6f * sin(PI * (s - 0.45f) / 0.25f);
				}
			}
			return new Xf(p, q);
		}
	}

	static final class Frame {
		final OrGeo g;
		final float t;
		final float pit;
		/** The middle island's cradle. */
		final Xf crown;
		/** The spindle's five sections. */
		final Xf[] sec = new Xf[5];
		/** Each ring's turning, radians of bearing a second of {@code or_phi} (outer arms', inner arms'). */
		final float[] turn;

		Frame(OrGeo g, float t) {
			this.g = g;
			this.t = t;
			this.pit = pitOf(g);
			this.crown = crownAt(g, t);
			for (int k = 0; k < 5; k++) {
				sec[k] = k >= 3 && t > breaks(g) ? secThrow(g, pit, k).at(t - T_BREAK) : secStanding(g, t, k, crown.p[1]);
			}
			this.turn = new float[] {ringTurn(g, 2), ringTurn(g, 1)};
		}
	}

	private static Xf crownAt(OrGeo g, float t) {
		OrGeo.Pose pose = g.pose(0, t);
		float[] under = add(pose.c(), qRot(pose.q(), v3(0.0f, -CROWN_UNDER, 0.0f)));
		// (on the spindle's line: only its height follows the island's lean)
		float[] p = {pose.c()[0], under[1], pose.c()[2]};
		// (turned a little off, and wrenched home as it takes hold: a bayonet's lock)
		float lock = g.lift[0] - OrGeo.OR_CLAMP_LEAD;
		float twist = 0.55f * (1.0f - smooth((t - (lock - 0.22f)) / 0.22f));
		return xf(p, qMul(pose.q(), yaw(twist)));
	}

	/**
	 * How far down section k is: standing, or driven down by what is over it (the middle island as it falls; or, with the player riding
	 * it, all the way up, so nothing is ever put through them).
	 */
	private static float secOff(float t, int k, float crownY) {
		// (the spindle is as tall as the cradle under the middle island: it bursts up pushing that island on its head, and is crushed
		// down under it again; the topmost piece never lets go of it)
		float over = crownY + 2.5f - SEC_HI[k];
		float hidden = rise(t);
		return Math.max(k == SEC_HI.length - 1 && t > OrGeo.OR_T_RAISED ? over : Math.min(over, hidden), -130.0f);
	}

	private static Xf secStanding(OrGeo g, float t, int k, float crownY) {
		float off = secOff(t, k, crownY);
		float[] p = add(v3(0.0f, secMid(k) + off, 0.0f), judder(t, k * 1.9f, 0.22f));
		float[] q = qid();
		if (t >= OrGeo.OR_T_CORE) {
			// (buckling as it is crushed)
			float c = RustMath.clampF((rise(t) - off) / 24.0f, 0.0f, 1.0f);
			float a = OrGeo.h(g.seed, k, 91, 1) * TAU;
			q = qAxis(v3(cos(a), 0.0f, sin(a)), c * (0.1f + 0.05f * k));
			p[0] += sin(a) * c * 3.0f;
			p[2] -= cos(a) * c * 3.0f;
		}
		return xf(p, q);
	}

	/**
	 * When the cage breaks: never with the player riding the middle island, which must have nothing thrown up past it (there the whole
	 * spindle is only driven down).
	 */
	private static float breaks(OrGeo g) {
		return g.rider == 0 ? Float.MAX_VALUE : T_BREAK;
	}

	/** The upper column (3) and the cap (4) going over as the cage breaks. */
	private static Throw secThrow(OrGeo g, float pit, int k) {
		float cy = crownAt(g, T_BREAK).p[1];
		Xf from = secStanding(g, T_BREAK, k, cy);
		float a = OrGeo.h(g.seed, 3, 91, 2) * TAU + (k == 4 ? PI : 0.0f);
		float r = k == 3 ? 33.0f : 29.0f;
		float x = r * cos(a), z = r * sin(a);
		float y = floorAt(g, pit, x, z) + (k == 3 ? 4.5f : 3.5f);
		float[] lie = qMul(yaw(-a + 0.25f), pitch(-FRAC_PI_2 - 0.12f));
		return new Throw(from, v3(cos(a) * 10.0f, 6.0f, sin(a) * 10.0f), xf(v3(x, y, z), lie), 34.0f, v3(0.0f, 0.0f, 1.0f), 0.0f);
	}

	/** Ring k's turning, read off one of its islands (not the rider's, which is out on its own path). */
	private static float ringTurn(OrGeo g, int k) {
		int i = 1;
		for (int j = 1; j < OrGeo.OR_N; j++) {
			if (OrGeo.ring(j) == k && g.rider != j) {
				i = j;
				break;
			}
		}
		float[] c = g.pose(i, 12.0f).c();
		float[] s = g.seeds[i];
		float d = atan2(c[2], c[0]) - atan2(s[1], s[0]);
		return atan2(sin(d), cos(d)) / OrGeo.phi(12.0f);
	}

	// ---- the arms -------------------------------------------------------------------------------------------------------------
	static final class ArmDef {
		/** 0 an outer arm, 1 an inner (its collar). */
		final int c;
		/** A bone's length unstretched, and how long its sleeve and its sliding rod are. */
		final float len, sleeve, rod;
		/** Elbow under the line from shoulder to claw, not over it (the rider's arm, or every arm with the player on the middle island: nothing swings up past them). */
		final boolean low;
		/** When it starts to unfold, and when its claw shuts. */
		final float unfold, seize;

		ArmDef(int c, float len, float sleeve, float rod, boolean low, float unfold, float seize) {
			this.c = c;
			this.len = len;
			this.sleeve = sleeve;
			this.rod = rod;
			this.low = low;
			this.unfold = unfold;
			this.seize = seize;
		}
	}

	static ArmDef armDef(OrGeo g, int i) {
		int c = OrGeo.ring(i) == 2 ? 0 : 1;
		boolean seat = g.rider == i;
		float len = seat ? 41.0f : c == 0 ? 49.0f : 29.0f;
		// (the inner arms' collar is high: their rods run far out to reach their islands on the ground)
		float sleeve = seat ? 43.0f : c == 0 ? 33.0f : 28.0f;
		float rod = seat ? 40.0f : c == 0 ? 32.0f : 27.0f;
		float unfold = c == 0 ? OrGeo.OR_T_BREACH + 0.05f + ((i * 4) % 11) * 0.03f : OrGeo.OR_T_BREACH + 0.3f + ((i * 5) % 6) * 0.08f;
		boolean low = seat || g.rider == 0 || (c == 0 && byRider(g, atan2(g.seeds[i][1], g.seeds[i][0]), false, 0.95f));
		return new ArmDef(c, len, sleeve, rod, low, unfold, g.lift[i] - OrGeo.OR_CLAMP_LEAD);
	}

	/** The elbow, in the arm's own upright plane (out from the axis, up): over the line from shoulder to wrist, or under. */
	private static float[] elbow(float[] s, float[] w, float len, boolean low) {
		float dr = w[0] - s[0], dy = w[1] - s[1];
		float d = Math.max(sqrt(dr * dr + dy * dy), 1e-3f);
		float h = sqrt(Math.max(len * len - d * d * 0.25f, 0.0f));
		float side = low ? -1.0f : 1.0f;
		return new float[] {s[0] + dr * 0.5f - side * dy / d * h, s[1] + dy * 0.5f + side * dr / d * h};
	}

	/** An arm at a moment: where its joints and ends are, how its bones and claw are turned. */
	static final class Arm {
		float[] shoulder;
		float[] qUp;
		/** The upper bone's far end (the elbow it still has). */
		float[] elbow;
		/** The forearm from its elbow end (its own once it is off). */
		Xf fore;
		float[] wrist;
		float[] claw;
		/** The prongs' splay, radians. */
		float open;
		float len;
		/** The upper bone's bearing and elevation, and the forearm's elevation. */
		float az, eUp;
		float glowUp, glowElbow, glowClaw;
	}

	/** An arm still holding (t before its island's fall): {@code pose} is its island's. */
	private static Arm armHeld(Frame f, int i, ArmDef d, float t, OrGeo.Pose pose, Xf sec) {
		OrGeo g = f.g;
		float[] grip = add(pose.c(), qRot(pose.q(), sub(gripHome(g, i), g.pivot(i))));
		float az = atan2(grip[2], grip[0]);
		float cs = cos(az), sn = sin(az);
		// (the shoulder rides the spindle, never above the grip: the arm holds its island from underneath from the first, and comes up
		// out of the ground with it, never down through it)
		float shY = Math.min(sec.p[1] + COLLAR_Y[d.c] - secMid(COLLAR_SEC[d.c]), grip[1] - 6.0f);
		float[] s = {SH_R, shY};
		float[] goal = {sqrt(grip[0] * grip[0] + grip[2] * grip[2]), grip[1]};
		boolean seized = t >= d.seize;
		float[] w = goal;
		float reach = sqrt(sq(w[0] - s[0]) + sq(w[1] - s[1]));
		// (the rods slide out when the island is further than the bones are long)
		float len = Math.max(d.len, reach / 1.93f);
		float[] el = elbow(s, w, len, true);
		float strain = over(t);
		float[] jS = judder(t, i, 0.15f);
		float[] jE = judder(t, i * 2.7f, 0.55f);
		float[] shoulder = add(v3(s[0] * cs, s[1], s[0] * sn), jS);
		float[] elbow3 = add(v3(el[0] * cs, el[1], el[0] * sn), jE);
		float[] wrist = add(grip, judder(t, i * 4.1f, 0.14f));
		float eUp = atan2(el[1] - s[1], el[0] - s[0]);
		float eFore = atan2(w[1] - el[1], w[0] - el[0]);
		float[] turn = yaw(-az);
		float[] qUp = qMul(turn, pitch(eUp));
		float[] qFore = qMul(turn, pitch(eFore));
		// (the claw's own heading on its island: its arm's bearing as the island lay, so it never has to spin round)
		float[] claw = qMul(pose.q(), yaw(-atan2(g.seeds[i][1], g.seeds[i][0])));
		// (shut in the rock from the start; it bites down harder as its island is about to go)
		float open = seized ? -0.14f * exp(-9.0f * (t - d.seize)) * cos(22.0f * (t - d.seize)) : 0.0f;
		float slam = seized ? exp(-3.5f * (t - d.seize)) : 0.0f;
		float flash = flicker(t, i);
		Arm a = new Arm();
		a.shoulder = shoulder;
		a.qUp = qUp;
		a.elbow = elbow3;
		a.fore = xf(elbow3, qFore);
		a.wrist = wrist;
		a.claw = claw;
		a.open = open;
		a.len = len;
		a.az = az;
		a.eUp = eUp;
		a.glowUp = flicker(t, i + 7) * 0.18f;
		a.glowElbow = 0.2f + slam * 0.7f + flash * 1.1f;
		a.glowClaw = slam * 1.5f + flicker(t, i + 3) * 0.7f + strain * 0.15f;
		return a;
	}

	/** When an upper bone let go of its forearm has swung down. */
	static final float SWING = 0.95f;

	/** Everything about arm i's coming apart: as it was when it let go, and where its pieces go. */
	private static final class Loose {
		final Arm was;
		final Throw fore;
		/** The elevation its upper bone swings down to. */
		final float rest;

		Loose(Arm was, Throw fore, float rest) {
			this.was = was;
			this.fore = fore;
			this.rest = rest;
		}
	}

	private static Loose armLoose(Frame f, int i, ArmDef d) {
		OrGeo g = f.g;
		float at = g.fall[i];
		Xf sec = secStanding(g, at, COLLAR_SEC[d.c], crownAt(g, at).p[1]);
		Arm was = armHeld(f, i, d, at - 0.001f, g.pose(i, at - 0.001f), sec);
		float[] before = g.pose(i, at - 0.06f).c();
		float[] now = g.pose(i, at - 0.001f).c();
		float[] v = mul(sub(now, before), 1.0f / 0.059f * 0.6f);
		float[] out = {cos(was.az), 0.0f, sin(was.az)};
		v = add(v, mul(out, 4.0f));
		v[1] = RustMath.clampF(v[1], -8.0f, 8.0f) + 5.0f;
		float half = was.len * 0.5f;
		float[] dir = qRot(was.fore.q, v3(1.0f, 0.0f, 0.0f));
		float[] c0 = add(was.fore.p, mul(dir, half));
		// (where it lands: carried on a little, clear of the middle)
		float airGuess = 1.9f;
		float x = c0[0] + v[0] * airGuess * 0.6f, z = c0[2] + v[2] * airGuess * 0.6f;
		float r = Math.max(sqrt(x * x + z * z), 1.0f);
		float rr = RustMath.clampF(r, 30.0f, Math.max(121.0f - half, 30.0f));
		x *= rr / r;
		z *= rr / r;
		float y = floorAt(g, f.pit, x, z) + 1.0f;
		float bearing = was.az + (OrGeo.h(g.seed, i, 91, 3) - 0.5f) * 2.6f;
		float tip = (OrGeo.h(g.seed, i, 91, 4) - 0.35f) * 0.35f;
		float[] roll = qAxis(v3(1.0f, 0.0f, 0.0f), (float) Math.floor(OrGeo.h(g.seed, i, 91, 5) * 4.0f) * FRAC_PI_2);
		float[] lie = qMul(qMul(yaw(-bearing), pitch(tip)), roll);
		float turns = i % 2 == 0 ? 1.0f : -1.0f;
		Throw fore = new Throw(xf(c0, was.fore.q), v, xf(v3(x, y, z), lie), 26.0f, v3(0.0f, 0.0f, 1.0f), turns);
		// (the upper bone hangs till its far end meets the ground)
		float shY = was.shoulder[1];
		float reach = SH_R + was.len * 0.7f;
		float ground = floorR(g, f.pit, reach) + 2.0f;
		float rest = Math.min(asin(RustMath.clampF((ground - shY) / was.len, -0.985f, 0.9f)), was.eUp - 0.25f);
		return new Loose(was, fore, rest);
	}

	static Arm armState(Frame f, int i) {
		OrGeo g = f.g;
		float t = f.t;
		ArmDef d = armDef(g, i);
		if (t < g.fall[i]) {
			return armHeld(f, i, d, t, g.pose(i, t), f.sec[COLLAR_SEC[d.c]]);
		}
		Loose l = armLoose(f, i, d);
		Arm was = l.was;
		float len = was.len;
		float tau = t - g.fall[i];
		// (the collar still turning, dragging it round, till the middle island comes down)
		// (the rider's too: its island goes round with its ring, out on its own path, as the rest do)
		float drag = f.turn[d.c] * (OrGeo.phi(Math.min(t, OrGeo.OR_T_CORE)) - OrGeo.phi(g.fall[i]));
		float az = was.az + drag;
		float e;
		if (tau < SWING) {
			float u = tau / SWING;
			e = lerp(was.eUp, l.rest, u * u);
		} else {
			float s = tau - SWING;
			float amp = Math.min((was.eUp - l.rest) * 0.2f, 0.3f);
			e = l.rest + amp * Math.abs(sin(PI * s / 0.55f)) * exp(-2.3f * s);
		}
		Xf sec = f.sec[COLLAR_SEC[d.c]];
		float sR = SH_R;
		// (from where it was holding, never up from there: it held from underneath)
		float sY = t < OrGeo.OR_T_CORE ? Math.min(sec.p[1] + COLLAR_Y[d.c] - secMid(COLLAR_SEC[d.c]), was.shoulder[1]) : was.shoulder[1];
		// (torn from the collar as the spindle is crushed, to lie where it falls)
		float torn = OrGeo.OR_T_CORE + 0.15f + (i % 7) * 0.09f;
		if (t > torn) {
			float u = Math.min((t - torn) / 1.35f, 1.0f);
			float k = u * u;
			float out = 19.0f + OrGeo.h(g.seed, i, 91, 6) * 9.0f + (d.c == 0 ? 12.0f : 0.0f);
			float end = floorR(g, f.pit, out + len * 0.3f) + 1.0f;
			sR = lerp(SH_R, out, u);
			sY = lerp(sY, end, k);
			// (one end dug in, the other in the air: broken ribs)
			float prop = OrGeo.h(g.seed, i, 91, 7);
			boolean stand = prop > 0.62f && !byRider(g, az, true, 0.9f);
			e = lerp(e, stand ? (prop - 0.55f) * 1.1f : (Math.min(prop, 0.62f) - 0.3f) * 0.18f, k);
		}
		float cs = cos(az), sn = sin(az);
		float[] shoulder = {sR * cs, sY, sR * sn};
		// (skewing as it falls free, so they lie strewn)
		float skew = t > torn ? (OrGeo.h(g.seed, i, 91, 15) - 0.5f) * 1.9f * smooth((t - torn) / 1.35f) : 0.0f;
		float[] qUp = qMul(yaw(-az - skew), pitch(e));
		float[] elbow = add(shoulder, mul(qRot(qUp, v3(1.0f, 0.0f, 0.0f)), len));
		// (the forearm, claw and all, over and over to the ground)
		Xf c = l.fore.at(tau);
		float[] dir = qRot(c.q, v3(1.0f, 0.0f, 0.0f));
		Xf fore = xf(sub(c.p, mul(dir, len * 0.5f)), c.q);
		float[] wrist = add(c.p, mul(dir, len * 0.5f));
		// (the claw goes with its forearm, dropping into line with it)
		float[] rel = qMul(qConj(was.fore.q), was.claw);
		float[] claw = qMul(c.q, slerp(rel, pitch(-FRAC_PI_2), smooth(tau / 0.55f)));
		float dying = exp(-1.6f * tau);
		float spit = sin(t * 23.0f + i) > 0.8f ? dying : 0.0f;
		Arm a = new Arm();
		a.shoulder = shoulder;
		a.qUp = qUp;
		a.elbow = elbow;
		a.fore = fore;
		a.wrist = wrist;
		a.claw = claw;
		a.open = 0.95f * smooth(tau / 0.14f) - 0.35f * smooth((tau - l.fore.air()) / 0.3f);
		a.len = len;
		a.az = az;
		a.eUp = e;
		a.glowUp = spit * 0.4f;
		a.glowElbow = dying * 1.4f + spit;
		a.glowClaw = dying * 0.9f;
		return a;
	}

	// ---- the great gears ------------------------------------------------------------------------------------------------------
	/** Seconds of turning a gear has done: a creak as it wakes, then the orbit's. */
	private static float gearTime(float t) {
		return OrGeo.phi(t) + 0.9f * smooth((t - OrGeo.OR_T_WAKE) / (OrGeo.OR_T_ORBIT - OrGeo.OR_T_WAKE)) * 1.6f;
	}

	/** Gear k's turn while it is on the spindle: ticking round a tooth's half at a time, like a clock, until it spins up. */
	private static float gearAngle(int k, float t) {
		float a = GEARS[k].rate * gearTime(t);
		float step = toothPitch(k) * 0.5f;
		float n = a / step;
		float fl = (float) Math.floor(n);
		float tick = step * (fl + smooth((n - fl - 0.45f) / 0.55f));
		return lerp(tick, a, smooth((t - OrGeo.OR_T_SPIN + 1.0f) / 2.0f));
	}

	/**
	 * The top cog's turn, and with it the crown's and the middle island's. Still until the island is clear of its socket; then ticking
	 * round (far less sharply than the others, with a mountain on it) and spinning up; once the cog has torn off, run down smoothly, to
	 * end square with how the island lay (it comes down as it was cut).
	 */
	public static float driveTurn(float t) {
		if (t <= DRIVE_FROM) {
			return 0.0f;
		}
		float sheared = OrGeo.OR_GEAR_SHEAR[DRIVE];
		float from = driveRaw(DRIVE_FROM);
		float atShear = driveRaw(sheared) - from;
		// (where the run-down would leave it; the whole of its turning is nudged by the little that makes that a whole number of turns)
		float rest = atShear + driveSpeed() * DRIVE_DOWN * 0.5f;
		float square = RustMath.roundF(rest / TAU) * TAU / rest;
		float turn;
		if (t < sheared) {
			turn = (driveRaw(t) - from) * smooth((t - DRIVE_FROM) / 1.2f);
		} else {
			float u = Math.min((t - sheared) / DRIVE_DOWN, 1.0f);
			turn = atShear + driveSpeed() * DRIVE_DOWN * (u - u * u * u + 0.5f * u * u * u * u);
		}
		return turn * square;
	}

	private static float driveRaw(float t) {
		return lerp(GEARS[DRIVE].rate * gearTime(t), gearAngle(DRIVE, t), 0.35f);
	}

	/** How fast the drive turns as the cog tears off, radians a second. */
	private static float driveSpeed() {
		float sheared = OrGeo.OR_GEAR_SHEAR[DRIVE];
		return GEARS[DRIVE].rate * (gearTime(sheared) - gearTime(sheared - 0.1f)) * 10.0f;
	}

	/** How far its leaves have swung out: 0 folded along the spindle, 1 flat (with a clang at the end). */
	private static float leafOpen(int k, float t) {
		float u = (t - GEARS[k].open) / 0.75f;
		if (u <= 0.0f) {
			return 0.0f;
		} else if (u < 1.0f) {
			return u * u;
		}
		float s = (u - 1.0f) * 0.75f;
		return 1.0f - 0.09f * exp(-6.0f * s) * Math.abs(sin(14.0f * s));
	}

	private static float gearBearing(OrGeo g, int k) {
		// (with a rider out on an island, they roll off either side of where it comes down)
		int j = g.rider;
		if (j > 0) {
			return atan2(g.land[j][2], g.land[j][0]) + FRAC_PI_2 * (0.5f + k);
		}
		return FRAC_PI_2 * 0.5f + k * FRAC_PI_2 + OrGeo.h(g.seed, 17, 91, 8) * 0.3f - 0.15f + (OrGeo.h(g.seed, k, 91, 9) - 0.5f) * 0.28f;
	}

	/**
	 * The ground gear k rolls over, {@code d} out: the shape of the pit and its lip, eased up or down on the way to the land as it really
	 * lies where the gear comes to rest ({@code gear_ground}).
	 */
	private static float gearFloor(OrGeo g, float pit, int k, float d) {
		Gear gr = GEARS[k];
		float at = floorR(g, pit, d);
		float[] seat = g.gearGround[k];
		if (seat != null) {
			return at + (seat[0] - floorR(g, pit, gr.rest)) * smooth((d - gr.strike) / (gr.rest - gr.strike));
		}
		return at;
	}

	/** The height of a wheel's middle resting on the land with it {@code d} out: on the highest thing under it. */
	private static float wheelY(OrGeo g, float pit, int k, float d) {
		float r = GEARS[k].r;
		float y = -Float.MAX_VALUE;
		for (float f : new float[] {-0.86f, -0.6f, -0.3f, 0.0f, 0.3f, 0.6f, 0.86f}) {
			y = Math.max(y, gearFloor(g, pit, k, d + f * r) + r * sqrt(1.0f - f * f));
		}
		return y;
	}

	/** How far out along gear k's way its resting place is looked at, in radii from where it stops. */
	private static final float[] LOOKS = {-0.6f, -0.3f, 0.0f, 0.3f, 0.6f};

	/** The columns (from the origin) the gears' resting places are read at: {x, z} each, 5 a gear. */
	public static List<int[]> gearLooks(OrGeo g) {
		List<int[]> out = new ArrayList<>(20);
		for (int k = 0; k < GEARS.length; k++) {
			Gear gr = GEARS[k];
			float az = gearBearing(g, k);
			for (float f : LOOKS) {
				float d = gr.rest + f * gr.r;
				out.add(new int[] {(int) RustMath.roundF(d * cos(az)), (int) RustMath.roundF(d * sin(az))});
			}
		}
		return out;
	}

	/** The height of the land at column (x, z) from the origin, or NaN where it was not read. */
	@FunctionalInterface
	public interface Height {
		float at(int x, int z);
	}

	/**
	 * The gears seated on the land as read ({@code OrGeo.gearGround} set): on the lower side of what stands under each (the lip of the
	 * pit cut down as the swap will leave it), so that on a slope a wheel stands clear rather than inside the hill; and how much of it the
	 * hill still hides, in radii. {@code height} of a column of {@link #gearLooks}, from the origin. Server only.
	 */
	public static void gearSeats(OrGeo g, Height height) {
		List<int[]> looks = gearLooks(g);
		float pit = pitOf(g);
		for (int k = 0; k < GEARS.length; k++) {
			Gear gr = GEARS[k];
			float[] seen = new float[LOOKS.length];
			int n = 0;
			for (int j = 0; j < LOOKS.length; j++) {
				int[] xz = looks.get(k * LOOKS.length + j);
				float d = gr.rest + LOOKS[j] * gr.r;
				float h = height.at(xz[0], xz[1]);
				if (!Float.isNaN(h)) {
					seen[n++] = d < OrGeo.OR_R - 3.0f ? floorR(g, pit, d) : d < 101.0f ? h - (101.0f - d) * 1.05f : h;
				}
			}
			if (n > 0) {
				float[] sorted = java.util.Arrays.copyOf(seen, n);
				java.util.Arrays.sort(sorted);
				float seat = sorted[n > 2 ? 1 : 0];
				float high = sorted[n - 1];
				g.gearGround[k] = new float[] {RustMath.clampF(seat, -60.0f, 90.0f), RustMath.clampF((high - seat) / gr.r, 0.0f, 3.0f)};
			}
		}
	}

	/** The slope a lodged gear is left at, degrees from the ground. */
	private static final float GEAR_LIE = 65.0f;
	/** How deep it bites in: its middle this much of its radius over the ground. */
	private static final float GEAR_BED = 0.08f;

	/** Gear k's lean once it is down, radians from upright. */
	private static float gearLean(OrGeo g, int k) {
		float side = k % 2 == 0 ? 1.0f : -1.0f;
		return side * ((90.0f - GEAR_LIE) * (PI / 180.0f) + (OrGeo.h(g.seed, k, 91, 10) - 0.5f) * 0.16f);
	}

	private static final class Wheel {
		final Xf xf;
		final float open;
		/** Its speed along the ground, blocks a second (rolling), and where it touches. */
		final float speed;
		final float[] contact;

		Wheel(Xf xf, float open, float speed, float[] contact) {
			this.xf = xf;
			this.open = open;
			this.speed = speed;
			this.contact = contact;
		}
	}

	private static Wheel gearState(Frame f, int k) {
		Gear gr = GEARS[k];
		float t = f.t;
		float sheared = OrGeo.OR_GEAR_SHEAR[k];
		Xf sec = f.sec[gr.sec];
		if (t < sheared && k == DRIVE) {
			// (the cradle's own drive: going where it goes, turned as it is turned; wrenched crooked as it starts to tear off)
			float strain = smooth((t - (sheared - 0.9f)) / 0.9f);
			float[] wob = qAxis(v3(cos(t * 9.0f), 0.0f, sin(t * 9.0f)), strain * 0.09f);
			float[] p = f.crown.at(v3(0.0f, -COG_UNDER, 0.0f));
			return new Wheel(xf(p, qMul(wob, f.crown.q)), leafOpen(k, t), 0.0f, p);
		}
		if (t < sheared) {
			// (strained crooked on its bearing just before it goes)
			float strain = smooth((t - (sheared - 0.9f)) / 0.9f);
			float[] wob = qAxis(v3(cos(t * 9.0f), 0.0f, sin(t * 9.0f)), strain * 0.09f + over(t) * 0.012f);
			float[] p = add(sec.at(v3(0.0f, gr.y - secMid(gr.sec), 0.0f)), judder(t, 5.0f + k, 0.3f));
			float[] q = qMul(wob, qMul(sec.q, yaw(gearAngle(k, t))));
			return new Wheel(xf(p, q), leafOpen(k, t), 0.0f, p);
		}
		OrGeo g = f.g;
		float[] p0 = k == DRIVE ? crownAt(g, sheared).at(v3(0.0f, -COG_UNDER, 0.0f)) : secStanding(g, sheared, gr.sec, 90.0f).at(v3(0.0f, gr.y - secMid(gr.sec), 0.0f));
		float az = gearBearing(g, k);
		float[] ahead = {cos(az), 0.0f, sin(az)};
		float[] axle = {sin(az), 0.0f, -cos(az)};
		float landY = wheelY(g, f.pit, k, gr.strike);
		float tau = t - sheared;
		// (its turn as it left the spindle; the drive, torn off spinning, spins on and dies away as it falls. With the player riding the
		// middle island neither has turned at all)
		float spun;
		if (k != DRIVE) {
			spun = gearAngle(k, sheared);
		} else if (g.rider == 0) {
			spun = 0.0f;
		} else {
			float x = RustMath.clampF(tau / OrGeo.OR_GEAR_FALL, 0.0f, 1.0f);
			spun = driveTurn(sheared) + driveSpeed() * OrGeo.OR_GEAR_FALL * (x - 0.5f * x * x);
		}
		if (tau < OrGeo.OR_GEAR_FALL) {
			float u = tau / OrGeo.OR_GEAR_FALL;
			float d = gr.strike * (0.55f * u + 0.45f * u * u);
			float grav = 30.0f;
			float vy = (landY - p0[1] + 0.5f * grav * OrGeo.OR_GEAR_FALL * OrGeo.OR_GEAR_FALL) / OrGeo.OR_GEAR_FALL;
			float y = p0[1] + vy * tau - 0.5f * grav * tau * tau;
			float[] p = {ahead[0] * d, y, ahead[2] * d};
			float[] q = upright(ahead, spun, u * u * (2.0f - u * u));
			return new Wheel(xf(p, q), 1.0f, 0.0f, v3(p[0], p[1] - gr.r, p[2]));
		}
		float run = tau - OrGeo.OR_GEAR_FALL;
		float u = Math.min(run / OrGeo.OR_GEAR_ROLL, 1.0f);
		float far = gr.rest - gr.strike;
		float s = far * (1.0f - (1.0f - u) * (1.0f - u));
		float d = gr.strike + s;
		float y = wheelY(g, f.pit, k, d);
		if (run < 1.1f) {
			y += 4.5f * Math.abs(sin(PI * run / 0.55f)) * exp(-3.2f * run);
		}
		float[] roll = qAxis(axle, s / gr.r);
		float[] qRoll = qMul(roll, upright(ahead, spun, 1.0f));
		// (wobbling as it slows, then over)
		float fallU = RustMath.clampF((u - 0.6f) / 0.4f, 0.0f, 1.0f);
		float topple = fallU * fallU * fallU;
		float wobble = 0.09f * sin(run * 6.3f) * u * (1.0f - fallU);
		float after = Math.max(run - OrGeo.OR_GEAR_ROLL, 0.0f);
		float clang = after > 0.0f ? -0.05f * exp(-6.0f * after) * Math.abs(sin(17.0f * after)) : 0.0f;
		float lean = gearLean(g, k);
		float a = lean * topple + wobble + clang * Math.copySign(1.0f, lean);
		float[] qLean = qAxis(ahead, a);
		float[] low = {ahead[0] * d, y - gr.r, ahead[2] * d};
		float[] p = add(low, qRot(qLean, v3(0.0f, gr.r, 0.0f)));
		// (and bites into the earth: half buried)
		float bed = gearFloor(g, f.pit, k, d) + GEAR_BED * gr.r;
		float free = low[1] + gr.r * cos(a);
		p[1] -= Math.max(free - bed, 0.0f) * topple;
		float speed = u < 1.0f ? 2.0f * far * (1.0f - u) / OrGeo.OR_GEAR_ROLL : 0.0f;
		return new Wheel(xf(p, qMul(qLean, qRoll)), 1.0f, speed, v3(low[0], gearFloor(g, f.pit, k, d), low[2]));
	}

	/** {@code q_mul(q_axis(ahead, FRAC_PI_2 * u), yaw(spun))}. */
	private static float[] upright(float[] ahead, float spun, float u) {
		return qMul(qAxis(ahead, FRAC_PI_2 * u), yaw(spun));
	}

	// ---- the pinions ----------------------------------------------------------------------------------------------------------
	/** The bracket and the pinion of PINIONS[n], with its gear still on the spindle at time {@code t} (the sections' places then). */
	private static Xf[] pinionHeld(int n, float t, Xf[] sec) {
		int k = PINION_GEAR[n];
		float bearing = PINION_BEARING[n];
		Gear gr = GEARS[k];
		Xf s = sec[gr.sec];
		float[] centre = add(s.at(v3(0.0f, gr.y - secMid(gr.sec), 0.0f)), judder(t, 11.0f + n, 0.25f));
		float fold = gr.fold * FRAC_PI_2 * (1.0f - leafOpen(k, t));
		float[] arm = qMul(yaw(bearing), pitch(fold));
		float[] hinge = add(centre, qRot(yaw(bearing), v3(gr.hinge, 0.0f, 0.0f)));
		float reach = gr.r + 0.5f + PINION_R - gr.hinge;
		float[] tip = add(hinge, qRot(arm, v3(reach, 0.0f, 0.0f)));
		// (its teeth in the great wheel's gaps)
		float pg = toothPitch(k), pp = TAU / (float) PINION_TEETH;
		float eff = gearAngle(k, t) + pg * 0.5f - PI / (float) gr.leaves;
		float spin = bearing + PI - pp * (0.5f - (bearing - eff) / pg);
		float[] q = qMul(arm, yaw(spin - bearing));
		return new Xf[] {xf(hinge, arm), xf(tip, q)};
	}

	private static Xf[] pinionState(Frame f, int n) {
		int k = PINION_GEAR[n];
		float bearing = PINION_BEARING[n];
		float sheared = OrGeo.OR_GEAR_SHEAR[k] + 0.12f * (n % 2);
		float t = f.t;
		if (t < sheared) {
			return pinionHeld(n, t, f.sec);
		}
		OrGeo g = f.g;
		Xf[] sec = new Xf[5];
		for (int j = 0; j < 5; j++) {
			sec[j] = secStanding(g, sheared, j, 90.0f);
		}
		Xf[] held = pinionHeld(n, sheared, sec);
		Xf bracket = held[0], wheel = held[1];
		float[] out = qRot(yaw(bearing), v3(1.0f, 0.0f, 0.0f));
		float[] side = {out[2], 0.0f, -out[0]};
		float r = GEARS[k].r;
		return new Xf[] {pinionLie(g, f.pit, n, bearing, out, side, t, sheared, bracket, r * 0.7f + 6.0f, 7.0f, 0.4f, 5.0f, 1.0f),
				pinionLie(g, f.pit, n, bearing, out, side, t, sheared, wheel, r + 16.0f, -6.0f - n, 1.0f, 11.0f, -2.0f)};
	}

	private static Xf pinionLie(OrGeo g, float pit, int n, float bearing, float[] out, float[] side, float t, float sheared, Xf from, float r, float off, float up,
			float speed, float turns) {
		float[] p = add(mul(out, r), mul(side, off));
		float y = floorAt(g, pit, p[0], p[2]) + up;
		float[] q = qMul(yaw(bearing + off * 0.2f), pitch((OrGeo.h(g.seed, n, 91, 11) - 0.5f) * 0.5f));
		return new Throw(from, add(mul(out, speed), v3(0.0f, 4.0f, 0.0f)), xf(v3(p[0], y, p[2]), q), 28.0f, v3(1.0f, 0.0f, 0.3f), turns).at(t - sheared);
	}

	// ---- the governor ---------------------------------------------------------------------------------------------------------
	private static final float GOV_Y = 3.0f, GOV_R = 8.8f;

	private static Xf govHeld(float t, int n, Xf sec) {
		float spin = 2.3f * gearTime(t) + n * FRAC_PI_2;
		float rate = (gearTime(t) - gearTime(t - 0.1f)) * 10.0f;
		// (the balls fly wider the faster it runs)
		float swing = 0.16f + 1.34f * smooth(rate / 3.2f) + over(t) * 0.07f * sin(t * 31.0f + n);
		float[] p = sec.at(add(v3(0.0f, GOV_Y - secMid(1), 0.0f), qRot(yaw(spin), v3(GOV_R, 0.0f, 0.0f))));
		return xf(p, qMul(yaw(spin), pitch(swing)));
	}

	private static Xf govState(Frame f, int n) {
		float t = f.t;
		if (t < T_GOV) {
			return govHeld(t, n, f.sec[1]);
		}
		OrGeo g = f.g;
		Xf from = govHeld(T_GOV, n, secStanding(g, T_GOV, 1, 90.0f));
		float a = atan2(from.p[2], from.p[0]);
		float r = 30.0f + 7.0f * n;
		float x = r * cos(a + 0.5f), z = r * sin(a + 0.5f);
		float y = floorAt(g, f.pit, x, z) + 1.2f;
		float[] q = qMul(yaw(-a - 1.1f), pitch(FRAC_PI_2));
		return new Throw(from, v3(-sin(a) * 14.0f + cos(a) * 9.0f, 9.0f, cos(a) * 14.0f + sin(a) * 9.0f), xf(v3(x, y, z), q), 30.0f, v3(1.0f, 0.0f, 0.0f), 2.0f)
				.at(t - T_GOV);
	}

	// ---- the cage's posts -----------------------------------------------------------------------------------------------------
	private static Xf postHeld(OrGeo g, float t, int n, float crownY) {
		// (the cage creeps round the sun)
		float az = n * TAU / 6.0f + 0.17f * gearTime(Math.min(t, OrGeo.OR_T_CORE));
		float off = secOff(t, 3, crownY + (SEC_HI[3] - 80.0f));
		float[] p = add(v3(CAGE_R * cos(az), CAGE_Y + off, CAGE_R * sin(az)), judder(t, 21.0f + n, 0.2f));
		return xf(p, yaw(-az));
	}

	private static Throw postThrow(OrGeo g, float pit, int n) {
		Xf from = postHeld(g, T_BREAK, n, crownAt(g, T_BREAK).p[1]);
		float a = atan2(from.p[2], from.p[0]);
		float r = 31.0f + 8.0f * OrGeo.h(g.seed, n, 91, 12);
		float b = a + (OrGeo.h(g.seed, n, 91, 13) - 0.5f) * 0.5f;
		float x = r * cos(b), z = r * sin(b);
		float y = floorAt(g, pit, x, z) + 1.0f;
		float[] lie = qMul(yaw(-b + (OrGeo.h(g.seed, n, 91, 16) - 0.5f) * 2.2f), pitch(-FRAC_PI_2 + (OrGeo.h(g.seed, n, 91, 14) - 0.5f) * 0.55f));
		return new Throw(from, v3(cos(a) * 13.0f, 5.0f, sin(a) * 13.0f), xf(v3(x, y, z), lie), 34.0f, v3(0.0f, 0.0f, 1.0f), 0.0f);
	}

	// ---- the boxes ------------------------------------------------------------------------------------------------------------
	private static final class Boxes {
		final OrFloats out = new OrFloats(2600 * 8);

		void put(int group, float cx, float cy, float cz, float hx, float hy, float hz, int m) {
			out.add(cx, cy, cz, hx, hy, hz, (float) m, (float) group);
		}

		/** From (x0, y0, z0) to (x1, y1, z1). */
		void span(int group, float ax, float ay, float az, float bx, float by, float bz, int m) {
			put(group, (ax + bx) * 0.5f, (ay + by) * 0.5f, (az + bz) * 0.5f, (bx - ax) * 0.5f, (by - ay) * 0.5f, (bz - az) * 0.5f, m);
		}

		/** An upright round drum from y0 to y1, as three crossed boxes. */
		void drum(int group, float y0, float y1, float r, int m) {
			float y = (y0 + y1) * 0.5f, h = (y1 - y0) * 0.5f;
			float n = RustMath.roundF(r * 0.45f);
			float d = RustMath.roundF(r * 0.78f);
			put(group, 0.0f, y, 0.0f, r, h, n, m);
			put(group, 0.0f, y, 0.0f, n, h - 0.02f, r, m);
			put(group, 0.0f, y, 0.0f, d, h - 0.04f, d, m);
		}

		/** A flat ring of {@code n} blocks, their middles {@code r} out, {@code w} across and from y0 to y1. */
		void hoop(int group, float y0, float y1, float r, float w, int n, int m) {
			for (int k = 0; k < n; k++) {
				float a = (k + 0.5f) * TAU / (float) n;
				put(group, r * cos(a), (y0 + y1) * 0.5f, r * sin(a), w * 0.5f, (y1 - y0) * 0.5f, w * 0.5f, m);
			}
		}

		/** A small toothed wheel in the x-y plane at depth z (the joints' cogs). */
		void cog(int group, float ax, float ay, float az, float r, int m, int tooth) {
			put(group, ax, ay, az, r * 0.8f, r * 0.8f, 0.45f, m);
			for (int k = 0; k < 6; k++) {
				float a = k * TAU / 6.0f;
				put(group, ax + (r + 0.3f) * cos(a), ay + (r + 0.3f) * sin(a), az, 0.55f, 0.55f, 0.4f, tooth);
			}
		}
	}

	private static float rel(int k, float y) {
		return y - secMid(k);
	}

	private static void spindleBoxes(Boxes b) {
		// (each section's boxes about its own middle)
		// 0: the foot, down in the pit: oxidized drum, buttresses, a flange
		int g = G_SEC;
		b.drum(g, rel(0, -52.0f), rel(0, 0.0f), 10.0f, OXIDIZED);
		for (float y : new float[] {-44.0f, -30.0f, -17.0f}) {
			b.drum(g, rel(0, y), rel(0, y + 2.0f), 11.0f, EXPOSED);
		}
		b.hoop(g, rel(0, 0.0f), rel(0, 2.0f), 10.0f, 4.0f, 18, WEATHERED);
		for (float s : new float[] {-1.0f, 1.0f}) {
			b.put(g, s * 12.0f, rel(0, -14.0f), 0.0f, 2.0f, 12.0f, 1.0f, SLATE);
			b.put(g, 0.0f, rel(0, -14.0f), s * 12.0f, 1.0f, 12.0f, 2.0f, SLATE);
			b.put(g, s * 13.5f, rel(0, -24.0f), 0.0f, 1.5f, 6.0f, 1.5f, SLATE);
			b.put(g, 0.0f, rel(0, -24.0f), s * 13.5f, 1.5f, 6.0f, 1.5f, SLATE);
		}
		// 1: the lower column: ribs, bands, grates, the governor's yoke
		g = G_SEC + 1;
		b.drum(g, rel(1, 2.0f), rel(1, 26.0f), 6.5f, EXPOSED);
		for (float s : new float[] {-1.0f, 1.0f}) {
			b.put(g, s * 7.2f, rel(1, 14.0f), 0.0f, 0.8f, 12.0f, 1.2f, CUT);
			b.put(g, 0.0f, rel(1, 14.0f), s * 7.2f, 1.2f, 12.0f, 0.8f, CUT);
			for (float t : new float[] {-1.0f, 1.0f}) {
				b.put(g, s * 5.6f, rel(1, 6.5f), t * 5.6f, 0.8f, 3.5f, 0.8f, GRATE);
				b.put(g, s * 5.6f, rel(1, 22.0f), t * 5.6f, 0.8f, 3.0f, 0.8f, GRATE);
			}
			b.put(g, s * 7.9f, rel(1, GOV_Y), 0.0f, 1.3f, 0.8f, 0.8f, SLATE);
			b.put(g, 0.0f, rel(1, GOV_Y), s * 7.9f, 0.8f, 0.8f, 1.3f, SLATE);
		}
		float[] bandY = {2.0f, 9.5f, 17.0f, 24.0f};
		int[] bandM = {CHISELED, COPPER, CHISELED, COPPER};
		for (int n = 0; n < 4; n++) {
			b.drum(g, rel(1, bandY[n]), rel(1, bandY[n] + 1.5f), 7.6f, bandM[n]);
		}
		// 2: the middle: where the outer arms' collar rides
		g = G_SEC + 2;
		b.drum(g, rel(2, 26.0f), rel(2, 44.0f), 6.0f, COPPER);
		for (float y : new float[] {31.5f, 36.0f, 40.5f}) {
			b.drum(g, rel(2, y), rel(2, y + 1.0f), 6.8f, WEATHERED);
		}
		for (float s : new float[] {-1.0f, 1.0f}) {
			for (float t : new float[] {-1.0f, 1.0f}) {
				b.put(g, s * 5.3f, rel(2, 37.0f), t * 5.3f, 0.7f, 6.0f, 0.7f, SLATE);
				b.put(g, s * 5.3f, rel(2, 37.0f), t * 5.3f, 1.0f, 1.0f, 1.0f, BULB);
			}
		}
		// 3: the upper column, up to the cage's floor
		g = G_SEC + 3;
		b.drum(g, rel(3, 44.0f), rel(3, 59.0f), 6.0f, WEATHERED);
		for (float s : new float[] {-1.0f, 1.0f}) {
			b.put(g, s * 6.4f, rel(3, 51.5f), 0.0f, 0.6f, 7.5f, 1.0f, COPPER);
			b.put(g, 0.0f, rel(3, 51.5f), s * 6.4f, 1.0f, 7.5f, 0.6f, COPPER);
			b.put(g, s * 7.5f, rel(3, 59.5f), 0.0f, 2.0f, 0.6f, 0.8f, SLATE);
			b.put(g, 0.0f, rel(3, 59.5f), s * 7.5f, 0.8f, 0.6f, 2.0f, SLATE);
		}
		for (float y : new float[] {45.5f, 51.0f}) {
			b.drum(g, rel(3, y), rel(3, y + 1.0f), 7.0f, CHISELED);
		}
		b.drum(g, rel(3, 58.0f), rel(3, 60.0f), 7.0f, GOLD);
		b.hoop(g, rel(3, 59.0f), rel(3, 61.0f), CAGE_R, 3.0f, 24, CUT);
		// 4: the cage's roof and the cap
		g = G_SEC + 4;
		b.hoop(g, rel(4, 80.0f), rel(4, 81.5f), CAGE_R, 3.0f, 24, CUT);
		for (float s : new float[] {-1.0f, 1.0f}) {
			b.put(g, s * 7.0f, rel(4, 81.0f), 0.0f, 2.2f, 0.6f, 0.8f, SLATE);
			b.put(g, 0.0f, rel(4, 81.0f), s * 7.0f, 0.8f, 0.6f, 2.2f, SLATE);
		}
		b.drum(g, rel(4, 80.5f), rel(4, 87.0f), 5.0f, CHISELED);
		b.drum(g, rel(4, 85.5f), rel(4, 86.5f), 6.0f, GOLD);
		b.drum(g, rel(4, 87.0f), rel(4, 89.0f), 3.0f, GOLD);
		// the posts: ribbed, with a lamp high and low on the outside
		for (int n = 0; n < 6; n++) {
			g = G_POST + n;
			b.put(g, 0.0f, 0.0f, 0.0f, 1.0f, 10.0f, 1.0f, COPPER);
			for (float y : new float[] {-8.0f, 0.0f, 8.0f}) {
				b.put(g, 0.0f, y, 0.0f, 1.3f, 0.6f, 1.3f, EXCUT);
			}
			for (float y : new float[] {-4.5f, 4.5f}) {
				b.put(g, 1.4f, y, 0.0f, 0.6f, 0.8f, 0.8f, BULB);
			}
			b.put(g, 1.2f, 0.0f, 0.0f, 0.4f, 6.0f, 0.4f, GOLD);
		}
	}

	private static void collarBoxes(Boxes b, OrGeo geo) {
		for (int c = 0; c < 2; c++) {
			int g = G_COLLAR + c;
			b.hoop(g, -1.5f, 1.5f, 9.0f, 3.4f, 20, c == 0 ? CUT : COPPER);
			b.hoop(g, 1.5f, 2.4f, 9.2f, 1.6f, 16, SLATE);
			b.hoop(g, -2.4f, -1.5f, 9.2f, 1.6f, 16, SLATE);
			// (a lug for each of its arms' shoulders, at the arm's own bearing, and a lamp between)
			for (int i = 1; i < OrGeo.OR_N; i++) {
				if ((c == 0) != (OrGeo.ring(i) == 2)) {
					continue;
				}
				float[] s = geo.seeds[i];
				float a = atan2(s[1], s[0]);
				b.put(g, 11.2f * cos(a), 0.0f, 11.2f * sin(a), 1.3f, 1.6f, 1.3f, EXPOSED);
				float m = a + PI / (c == 0 ? 11.0f : 6.0f);
				b.put(g, 11.0f * cos(m), 0.0f, 11.0f * sin(m), 0.6f, 0.6f, 0.6f, BULB);
			}
		}
	}

	/** How far out from the spindle the middle island's rock reaches at bearing {@code a}, {@code under} its pivot (0: none there). */
	private static float keelR(OrGeo geo, float a, float under) {
		float[] s = geo.seeds[0];
		float low = geo.pivot(0)[1] - under;
		float r = 13.0f;
		while (r > 1.0f) {
			float x = s[0] + r * cos(a), z = s[1] + r * sin(a);
			OrGeo.Cell c = geo.cell(x, z);
			if (c != null && c.island() == 0 && c.edge() >= OrGeo.OR_CRACK && geo.bottom(0, x, z, c.edge()) <= low) {
				return r;
			}
			r -= 0.5f;
		}
		return 0.0f;
	}

	private static void crownBoxes(Boxes b, OrGeo geo) {
		int g = G_CROWN;
		// (eight straps down from the fingers to the cog's rim, bolted through under it; and from each finger a jaw reaching in to bite the
		// island's rock, a step higher where the keel falls short on that side, none where it is nowhere near: cradle, cog and island one
		// piece)
		for (int k = 0; k < 8; k++) {
			float a = k * TAU / 8.0f;
			float c = cos(a), s = sin(a);
			b.span(g, 14.0f * c - 0.8f, -COG_UNDER, 14.0f * s - 0.8f, 14.0f * c + 0.8f, 0.0f, 14.0f * s + 0.8f, SLATE);
			b.put(g, 14.0f * c, -COG_UNDER - 1.9f, 14.0f * s, 1.1f, 0.45f, 1.1f, GOLD);
			float tip = 9.2f, rock = 0.0f;
			for (float y : new float[] {9.2f, 11.4f}) {
				float r = keelR(geo, a, CROWN_UNDER - y);
				if (r > rock) {
					tip = y;
					rock = r;
				}
				if (rock >= 3.5f) {
					break;
				}
			}
			if (rock >= 3.5f) {
				if (tip > 9.2f) {
					b.span(g, 11.1f * c - 0.65f, 9.2f, 11.1f * s - 0.65f, 11.1f * c + 0.65f, tip + 0.7f, 11.1f * s + 0.65f, COPPER);
				}
				float from = Math.max(rock - 1.5f, 2.0f), to = Math.max(11.1f, rock);
				if (k % 2 == 0) {
					// (square to the axes: one beam)
					float x0 = from * c, x1 = to * c, z0 = from * s, z1 = to * s;
					float wx = 0.8f * Math.abs(s), wz = 0.8f * Math.abs(c);
					b.span(g, Math.min(x0, x1) - wx, tip - 0.7f, Math.min(z0, z1) - wz, Math.max(x0, x1) + wx, tip + 0.7f, Math.max(z0, z1) + wz, CUT);
				} else {
					// (on the slant: a run of blocks)
					float n = Math.max((float) Math.ceil((to - from) / 2.4f), 1.0f);
					for (int j = 0; j < (int) n; j++) {
						float r = from + (to - from) * j / n;
						b.put(g, r * c, tip, r * s, 0.95f, 0.7f, 0.95f, j == 0 ? GOLD : CUT);
					}
				}
			}
		}
		b.drum(g, -4.0f, 1.0f, 4.0f, CHISELED);
		b.drum(g, 1.0f, 7.0f, 2.0f, GOLD);
		b.hoop(g, -1.6f, 1.0f, 12.4f, 3.4f, 28, COPPER);
		b.hoop(g, -2.6f, -1.6f, 12.4f, 1.6f, 20, GOLD);
		for (float s : new float[] {-1.0f, 1.0f}) {
			b.put(g, s * 8.0f, -1.0f, 0.0f, 4.0f, 0.8f, 1.2f, CUT);
			b.put(g, 0.0f, -1.0f, s * 8.0f, 1.2f, 0.8f, 4.0f, CUT);
		}
		// (eight fingers, curving up and in round the island's keel)
		float[][] fingers = {{14.0f, 1.5f, 1.1f, 2.0f, EXPOSED}, {13.6f, 5.0f, 0.95f, 1.7f, COPPER}, {12.4f, 7.6f, 0.85f, 1.2f, CUT},
				{11.1f, 9.2f, 0.7f, 0.8f, GOLD}};
		for (int k = 0; k < 8; k++) {
			float a = k * TAU / 8.0f;
			float c = cos(a), s = sin(a);
			for (float[] f : fingers) {
				b.put(g, f[0] * c, f[1], f[0] * s, f[2], f[3], f[2], (int) f[4]);
			}
			float m = a + TAU / 16.0f;
			b.put(g, 12.6f * cos(m), 1.5f, 12.6f * sin(m), 0.7f, 0.6f, 0.7f, BULB);
		}
	}

	private static void gearBoxes(Boxes b) {
		for (int k = 0; k < GEARS.length; k++) {
			Gear gr = GEARS[k];
			// the hub: a split ring round the spindle, with gold pins
			int g = G_HUB + k;
			b.hoop(g, -2.0f, 2.0f, gr.hinge - 1.3f, 2.4f, 20, CHISELED);
			b.hoop(g, 2.0f, 2.8f, gr.hinge - 1.3f, 1.3f, 12, GOLD);
			b.hoop(g, -2.8f, -2.0f, gr.hinge - 1.3f, 1.3f, 12, GOLD);
			int rim, tooth, spoke;
			switch (k) {
				case 0 -> {
					rim = EXPOSED;
					tooth = CUT;
					spoke = WEATHERED;
				}
				case 1 -> {
					rim = COPPER;
					tooth = EXCUT;
					spoke = SLATE;
				}
				case 2 -> {
					rim = WEATHERED;
					tooth = COPPER;
					spoke = EXCUT;
				}
				default -> {
					rim = CUT;
					tooth = GOLD;
					spoke = COPPER;
				}
			}
			float half = PI / (float) gr.leaves;
			for (int n = 0; n < gr.leaves; n++) {
				g = G_SECT + leafFirst(k) + n;
				// the rim, stepped round the arc
				float ro = gr.r - 0.3f, ri = gr.r - 3.6f;
				float wide = ro * sin(half);
				int slices = (int) Math.ceil(wide * 2.0f / 2.1f);
				float dz = wide * 2.0f / (float) slices;
				for (int s = 0; s < slices; s++) {
					float z = -wide + (s + 0.5f) * dz;
					float x0 = sqrt(ri * ri - z * z), x1 = sqrt(ro * ro - z * z);
					b.span(g, x0 - gr.hinge, -1.5f, z - dz * 0.5f, x1 - gr.hinge, 1.5f, z + dz * 0.5f, rim);
				}
				// the teeth
				for (int j = 0; j < gr.teeth; j++) {
					float a = -half + (j + 0.5f) * toothPitch(k);
					float r = gr.r + 0.5f;
					b.put(g, r * cos(a) - gr.hinge, 0.0f, -r * sin(a), 1.45f, 1.45f, 1.45f, tooth);
				}
				// the spoke, with a rib, a lamp and a shoe under the rim
				float end = gr.r - 3.0f - gr.hinge;
				b.span(g, -0.5f, -1.0f, -1.1f, end, 1.0f, 1.1f, spoke);
				b.span(g, 1.0f, 1.0f, -0.4f, end - 0.5f, 1.7f, 0.4f, SLATE);
				b.put(g, end * 0.62f, 1.9f, 0.0f, 0.8f, 0.6f, 0.8f, BULB);
				b.put(g, gr.r - 2.0f - gr.hinge, 0.0f, 0.0f, 1.0f, 1.9f, 1.6f, CHISELED);
				// an inner ring bracing the spokes
				float rm = gr.hinge + (gr.r - gr.hinge) * 0.45f;
				wide = rm * sin(half);
				slices = (int) Math.max((float) Math.ceil(wide * 2.0f / 2.6f), 1.0f);
				dz = wide * 2.0f / (float) slices;
				for (int s = 0; s < slices; s++) {
					float z = -wide + (s + 0.5f) * dz;
					float x = sqrt(rm * rm - z * z) - gr.hinge;
					b.span(g, x - 0.7f, -0.7f, z - dz * 0.5f, x + 0.7f, 0.7f, z + dz * 0.5f, k % 2 == 0 ? COPPER : WEATHERED);
				}
			}
		}
		for (int n = 0; n < PINION_GEAR.length; n++) {
			Gear gr = GEARS[PINION_GEAR[n]];
			float reach = gr.r + 0.5f + PINION_R - gr.hinge;
			int g = G_BRACKET + n;
			b.span(g, 0.0f, -3.4f, -0.8f, reach + 1.0f, -2.0f, 0.8f, SLATE);
			b.span(g, reach - 0.6f, -3.4f, -0.6f, reach + 0.6f, 2.8f, 0.6f, GOLD);
			b.put(g, reach, -3.4f, 0.0f, 1.4f, 0.9f, 1.4f, CHISELED);
			g = G_PINION + n;
			b.put(g, 0.0f, 0.0f, 0.0f, 4.0f, 1.2f, 1.8f, EXCUT);
			b.put(g, 0.0f, 0.0f, 0.0f, 1.8f, 1.18f, 4.0f, EXCUT);
			b.put(g, 0.0f, 0.0f, 0.0f, 3.0f, 1.16f, 3.0f, COPPER);
			b.put(g, 0.0f, 1.6f, 0.0f, 1.2f, 0.7f, 1.2f, GOLD);
			for (int j = 0; j < PINION_TEETH; j++) {
				float a = j * TAU / (float) PINION_TEETH;
				b.put(g, PINION_R * cos(a), 0.0f, -PINION_R * sin(a), 1.15f, 1.35f, 1.15f, CUT);
			}
		}
		for (int n = 0; n < 4; n++) {
			int g = G_GOV + n;
			b.put(g, 0.0f, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f, SLATE);
			b.span(g, -0.45f, -9.0f, -0.45f, 0.45f, 0.0f, 0.45f, SLATE);
			b.put(g, 0.0f, -10.2f, 0.0f, 1.8f, 1.8f, 1.8f, GOLD);
			b.put(g, 0.0f, -10.2f, 0.0f, 2.2f, 0.5f, 2.2f, COPPER);
			b.put(g, 0.0f, -12.4f, 0.0f, 0.6f, 0.6f, 0.6f, BULB);
		}
	}

	private static void armBoxes(Boxes b, OrGeo geo, int i) {
		ArmDef d = armDef(geo, i);
		int first = G_ARM + (i - 1) * ARM_PARTS;
		float l = d.sleeve, r = d.rod;
		// the upper sleeve, from the shoulder: its joint and cog, a counterweight behind, a banded beam with pipes
		int g = first;
		b.put(g, 0.0f, 0.0f, 0.0f, 2.1f, 2.2f, 2.2f, CHISELED);
		b.put(g, 0.0f, 0.0f, 0.0f, 0.9f, 0.9f, 3.4f, GOLD);
		b.cog(g, 0.0f, 0.0f, -2.9f, 2.1f, CUT, COPPER);
		b.span(g, -4.0f, -0.5f, -0.5f, -1.5f, 0.5f, 0.5f, SLATE);
		b.put(g, -5.2f, 0.0f, 0.0f, 1.4f, 1.8f, 1.8f, SLATE);
		b.put(g, -5.2f, 0.0f, 0.0f, 0.45f, 2.05f, 2.05f, GOLD);
		b.span(g, 1.5f, -1.45f, -1.45f, l, 1.45f, 1.45f, i % 3 == 0 ? WEATHERED : EXPOSED);
		for (float s : new float[] {-1.0f, 1.0f}) {
			b.span(g, 3.0f, -0.45f, s * 2.0f - 0.45f, l - 2.0f, 0.45f, s * 2.0f + 0.45f, CUT);
		}
		b.span(g, 4.0f, 1.45f, -0.7f, l - 3.0f, 2.25f, 0.7f, SLATE);
		for (float f : new float[] {0.32f, 0.64f}) {
			b.put(g, l * f, 0.0f, 0.0f, 0.75f, 2.0f, 2.45f, COPPER);
		}
		b.put(g, l - 0.6f, 0.0f, 0.0f, 1.1f, 2.15f, 2.15f, CHISELED);
		// the upper rod and the elbow it ends in
		g = first + 1;
		b.span(g, -r, -0.8f, -0.8f, -1.0f, 0.8f, 0.8f, SLATE);
		b.put(g, -3.2f, 0.0f, 0.0f, 0.7f, 1.25f, 1.25f, GOLD);
		b.put(g, 0.0f, 0.0f, 0.0f, 2.2f, 2.2f, 2.0f, COPPER);
		b.put(g, 0.0f, 0.0f, 0.0f, 0.9f, 0.9f, 3.7f, GOLD);
		b.cog(g, 0.0f, 0.0f, 2.9f, 2.2f, CUT, EXCUT);
		b.put(g, 0.0f, 0.0f, -2.6f, 1.3f, 1.3f, 0.6f, EXCUT);
		b.put(g, 0.0f, 2.7f, 0.0f, 0.8f, 0.6f, 0.8f, BULB);
		b.put(g, 0.0f, 0.0f, 4.0f, 0.8f, 0.8f, 0.55f, BULB);
		// the fore sleeve, from the elbow
		float fl = d.sleeve - 1.0f, fr = d.rod;
		g = first + 2;
		b.span(g, 1.5f, -1.1f, -1.1f, fl, 1.1f, 1.1f, COPPER);
		b.span(g, fl * 0.34f, -1.55f, -1.55f, fl * 0.66f, 1.55f, 1.55f, GRATE);
		for (float s : new float[] {-1.0f, 1.0f}) {
			b.span(g, 2.5f, s * 1.7f - 0.4f, -0.4f, fl - 1.5f, s * 1.7f + 0.4f, 0.4f, EXCUT);
		}
		for (float f : new float[] {0.22f, 0.78f}) {
			b.put(g, fl * f, 0.0f, 0.0f, 0.65f, 2.15f, 1.5f, WEATHERED);
		}
		b.put(g, fl - 0.5f, 0.0f, 0.0f, 1.0f, 1.65f, 1.65f, CHISELED);
		// the fore rod and the wrist
		g = first + 3;
		b.span(g, -fr, -0.6f, -0.6f, -1.0f, 0.6f, 0.6f, SLATE);
		b.put(g, -1.9f, 0.0f, 0.0f, 1.3f, 1.45f, 1.45f, EXPOSED);
		b.put(g, -4.0f, 0.0f, 0.0f, 0.5f, 1.15f, 1.15f, GOLD);
		// the palm
		g = first + 4;
		b.put(g, 0.0f, 0.0f, 0.0f, 3.0f, 0.95f, 3.0f, CUT);
		b.put(g, 0.0f, 1.25f, 0.0f, 2.1f, 0.4f, 2.1f, CHISELED);
		b.put(g, 0.0f, -1.5f, 0.0f, 1.5f, 0.65f, 1.5f, COPPER);
		b.put(g, 0.0f, 2.05f, 0.0f, 1.0f, 0.5f, 1.0f, BULB);
		for (int m = 0; m < 3; m++) {
			float a = m * TAU / 3.0f;
			b.put(g, 3.0f * cos(a), 0.0f, -3.0f * sin(a), 1.0f, 1.15f, 1.0f, SLATE);
		}
		// three prongs, each a hook: out, up, and in to a gold point
		for (int m = 0; m < 3; m++) {
			g = first + 5 + m;
			b.span(g, 0.0f, -0.7f, -1.05f, 4.8f, 0.9f, 1.05f, EXPOSED);
			b.put(g, 5.2f, 0.3f, 0.0f, 1.05f, 1.1f, 1.2f, SLATE);
			b.span(g, 4.4f, 0.9f, -0.9f, 6.1f, 4.9f, 0.9f, COPPER);
			b.span(g, 3.7f, 4.4f, -0.75f, 5.2f, 7.1f, 0.75f, CUT);
			b.put(g, 3.4f, 7.7f, 0.0f, 0.85f, 0.85f, 0.65f, GOLD);
		}
	}

	/** The machine's boxes: {@code OrRender.Box.STRIDE} floats each (centre, half sizes, palette index, group); about 2,600, at most {@code OrRender.MAX_BOXES}. Once a strike. */
	public static float[] boxes(OrGeo g) {
		Boxes b = new Boxes();
		spindleBoxes(b);
		collarBoxes(b, g);
		crownBoxes(b, g);
		gearBoxes(b);
		for (int i = 1; i < OrGeo.OR_N; i++) {
			armBoxes(b, g, i);
		}
		return b.out.toArray();
	}

	/** Where every group is at strike second t: {@code OrRender.GroupPose.STRIDE} floats each ({@link #GROUPS} of them: where its origin is, its turn, its glow); an all-zero turn hides it (everything before the machine wakes). */
	public static float[] poses(OrGeo g, float t) {
		float[] out = new float[GROUPS * 8];
		if (t < OrGeo.OR_T_WAKE) {
			return out;
		}
		Frame f = new Frame(g, t);
		// the spindle: its lamps lit by the sun, flashing as it strains
		float lit = smooth((t - 3.6f) / 3.9f) * (1.0f - smooth((t - T_BREAK) / 1.5f));
		for (int k = 0; k < 5; k++) {
			set(out, G_SEC + k, f.sec[k], flicker(t, k + 40) * (k == 2 ? 0.5f : 0.12f));
		}
		for (int n = 0; n < 6; n++) {
			Xf x = t > breaks(g) ? postThrow(g, f.pit, n).at(t - T_BREAK) : postHeld(g, t, n, f.crown.p[1]);
			set(out, G_POST + n, x, 0.14f * lit + flicker(t, n + 50) * 0.55f);
		}
		for (int c = 0; c < 2; c++) {
			int s = COLLAR_SEC[c];
			Xf sec = f.sec[s];
			float a = f.turn[c] * OrGeo.phi(Math.min(t, OrGeo.OR_T_CORE));
			Xf x = xf(add(sec.at(v3(0.0f, COLLAR_Y[c] - secMid(s), 0.0f)), judder(t, 31.0f + c, 0.2f)), qMul(sec.q, yaw(-a)));
			set(out, G_COLLAR + c, x, flicker(t, c + 60) * 0.35f);
		}
		float lock = g.lift[0] - OrGeo.OR_CLAMP_LEAD;
		float slam = t >= lock ? exp(-3.0f * (t - lock)) : 0.0f;
		set(out, G_CROWN, f.crown, slam * 1.4f + flicker(t, 9) * 0.5f * (1.0f - smooth((t - OrGeo.OR_T_CORE) / 0.5f)));
		// the gears and their leaves
		for (int k = 0; k < GEARS.length; k++) {
			Gear gr = GEARS[k];
			Wheel w = gearState(f, k);
			float clang = t >= gr.open + 0.75f ? exp(-4.0f * (t - gr.open - 0.75f)) * 0.5f : 0.0f;
			float hot = t < OrGeo.OR_GEAR_SHEAR[k] ? flicker(t, k + 70) * 0.3f : w.speed / 90.0f;
			set(out, G_HUB + k, w.xf, 0.18f * lit + clang + flicker(t, k + 80) * 0.7f);
			float fold = gr.fold * FRAC_PI_2 * (1.0f - w.open);
			for (int n = 0; n < gr.leaves; n++) {
				float[] turnN = yaw(n * TAU / (float) gr.leaves);
				float[] round = qMul(w.xf.q, turnN);
				Xf x = xf(w.xf.at(qRot(turnN, v3(gr.hinge, 0.0f, 0.0f))), qMul(round, pitch(fold)));
				set(out, G_SECT + leafFirst(k) + n, x, clang * 0.5f + hot);
			}
		}
		for (int n = 0; n < PINION_GEAR.length; n++) {
			int k = PINION_GEAR[n];
			Xf[] bp = pinionState(f, n);
			set(out, G_BRACKET + n, bp[0], 0.0f);
			set(out, G_PINION + n, bp[1], t < OrGeo.OR_GEAR_SHEAR[k] ? flicker(t, n + 90) * 0.5f : 0.0f);
		}
		for (int n = 0; n < 4; n++) {
			set(out, G_GOV + n, govState(f, n), t < T_GOV ? flicker(t, n + 100) * 0.8f : 0.0f);
		}
		// the arms
		// (a rider's eye, about: no arm but their own is drawn through it)
		float[] eye = eyeOf(g, t);
		for (int i = 1; i < OrGeo.OR_N; i++) {
			Arm a = armState(f, i);
			int first = G_ARM + (i - 1) * ARM_PARTS;
			if (hiddenFrom(g, eye, i, a)) {
				continue;
			}
			set(out, first, xf(a.shoulder, a.qUp), a.glowUp);
			set(out, first + 1, xf(a.elbow, a.qUp), a.glowElbow);
			set(out, first + 2, a.fore, a.glowUp);
			set(out, first + 3, xf(a.wrist, a.fore.q), a.glowUp);
			set(out, first + 4, xf(a.wrist, a.claw), a.glowClaw);
			for (int m = 0; m < 3; m++) {
				float[] around = qMul(a.claw, yaw(m * TAU / 3.0f));
				Xf x = xf(add(a.wrist, qRot(around, v3(3.0f, 0.0f, 0.0f))), qMul(around, pitch(-a.open)));
				set(out, first + 5 + m, x, a.glowClaw * 0.55f);
			}
		}
		return out;
	}

	private static void set(float[] out, int group, Xf x, float glow) {
		int at = group * 8;
		out[at] = x.p[0];
		out[at + 1] = x.p[1];
		out[at + 2] = x.p[2];
		out[at + 3] = x.q[0];
		out[at + 4] = x.q[1];
		out[at + 5] = x.q[2];
		out[at + 6] = x.q[3];
		out[at + 7] = Math.max(glow, 0.0f);
	}

	/** A rider's eye, about (null: none). */
	private static float[] eyeOf(OrGeo g, float t) {
		int r = g.rider;
		return r < 0 ? null : g.apply(r, t, v3(g.seeds[r][0], 2.6f, g.seeds[r][1]));
	}

	private static boolean hiddenFrom(OrGeo g, float[] eye, int i, Arm a) {
		return eye != null && g.rider != i && (segDist(eye, a.shoulder, a.elbow) < 12.0f || segDist(eye, a.elbow, a.wrist) < 14.0f);
	}

	// ---- the machine's shadows ------------------------------------------------------------------------------------------------
	// Simple solids for the pass to cast the machine's shadow with (shaders/orrery.wgsl's `op_machine`), worked out from the very
	// states `poses` draws the boxes from: rods (the spindle's sections, each arm's two bones) and wheels (the four great gears, as
	// their rims, spokes and teeth). Words in the pass's table from OrWords.MC_AT: a header (rods, wheels, 0, 0), MC_RODS rods of
	// MC_ROD floats (two ends, radius, weight), then MC_WHEELS wheels of MC_WHEEL floats (middle, outer radius of the rim, axis, half
	// thickness, the way its turn-zero points, hub radius, rim's inner radius, spokes, teeth in all, where the teeth begin). From the
	// origin, as the boxes' poses are.
	/** The spindle's sections' radii (the foot, the lower and middle column, the upper column, the cap), and the arms' bones'. */
	private static final float[] SOLID_COLUMN_R = {10.0f, 7.0f, 6.2f, 6.5f, 5.0f};
	private static final float SOLID_COLUMN_W = 0.7f;
	private static final float[] SOLID_BONE_R = {3.6f, 3.0f};

	/** A rod of the machine: its two ends, its radius, how much of a shadow it casts (of 1). */
	record Rod(float[] a, float[] b, float r, float w) {}

	/** A great gear as its shadow sees it. */
	record Disc(float[] c, float[] axis, float[] x, float rim, float half, float hub, float inner, float spokes, float teeth, float phase) {}

	/** The machine's solids at t, from the same states as {@code poses}, into {@code rods} and {@code discs}. */
	static void solids(OrGeo g, float t, List<Rod> rods, List<Disc> discs) {
		if (t < OrGeo.OR_T_WAKE || !g.terrain) {
			return;
		}
		Frame f = new Frame(g, t);
		for (int k = 0; k < SOLID_COLUMN_R.length; k++) {
			float half = (SEC_HI[k] - SEC_LO[k]) * 0.5f;
			float[] up = qRot(f.sec[k].q, v3(0.0f, half, 0.0f));
			rods.add(new Rod(sub(f.sec[k].p, up), add(f.sec[k].p, up), SOLID_COLUMN_R[k], SOLID_COLUMN_W));
		}
		for (int k = 0; k < GEARS.length; k++) {
			Gear gr = GEARS[k];
			Wheel w = gearState(f, k);
			// (its leaves fold up along the spindle until they swing out: the wheel is as wide as they are flat)
			float c = sin(FRAC_PI_2 * RustMath.clampF(w.open, 0.0f, 1.0f));
			float half = PI / (float) gr.leaves;
			float pitch = TAU / (float) (gr.leaves * gr.teeth);
			discs.add(new Disc(w.xf.p, qRot(w.xf.q, v3(0.0f, 1.0f, 0.0f)), qRot(w.xf.q, v3(1.0f, 0.0f, 0.0f)), gr.hinge + ((gr.r - 0.3f) - gr.hinge) * c,
					1.6f + (gr.r - gr.hinge) * (1.0f - c), gr.hinge, gr.hinge + ((gr.r - 3.6f) - gr.hinge) * c, (float) gr.leaves, (float) (gr.leaves * gr.teeth),
					remEuclid(pitch * 0.5f - half, pitch)));
		}
		// (an arm hidden from a rider's eye is not drawn, and casts nothing)
		float[] eye = eyeOf(g, t);
		for (int i = 1; i < OrGeo.OR_N; i++) {
			Arm a = armState(f, i);
			if (hiddenFrom(g, eye, i, a)) {
				continue;
			}
			rods.add(new Rod(a.shoulder, a.elbow, SOLID_BONE_R[0], 1.0f));
			rods.add(new Rod(a.fore.p, a.wrist, SOLID_BONE_R[1], 1.0f));
		}
	}

	/** Rust's f32 {@code rem_euclid}. */
	private static float remEuclid(float a, float b) {
		float r = a % b;
		return r < 0.0f ? r + Math.abs(b) : r;
	}

	/** The solids the pass casts the machine's shadow with (rods and wheels), as its words: {@code OrWords.MC_LEN} of them, from {@code OrWords.MC_AT}. */
	public static int[] solidWords(OrGeo g, float t) {
		List<Rod> rods = new ArrayList<>();
		List<Disc> discs = new ArrayList<>();
		solids(g, t, rods, discs);
		int[] out = new int[OrWords.MC_LEN];
		out[0] = Float.floatToRawIntBits((float) Math.min(rods.size(), OrWords.MC_RODS));
		out[1] = Float.floatToRawIntBits((float) Math.min(discs.size(), OrWords.MC_WHEELS));
		for (int n = 0; n < Math.min(rods.size(), OrWords.MC_RODS); n++) {
			Rod r = rods.get(n);
			int at = 4 + n * OrWords.MC_ROD;
			float[] v = {r.a[0], r.a[1], r.a[2], r.b[0], r.b[1], r.b[2], r.r, r.w};
			for (int k = 0; k < v.length; k++) {
				out[at + k] = Float.floatToRawIntBits(v[k]);
			}
		}
		for (int n = 0; n < Math.min(discs.size(), OrWords.MC_WHEELS); n++) {
			Disc d = discs.get(n);
			int at = 4 + OrWords.MC_RODS * OrWords.MC_ROD + n * OrWords.MC_WHEEL;
			float[] v = {d.c[0], d.c[1], d.c[2], d.rim, d.axis[0], d.axis[1], d.axis[2], d.half, d.x[0], d.x[1], d.x[2], d.hub, d.inner, d.spokes, d.teeth,
					d.phase};
			for (int k = 0; k < v.length; k++) {
				out[at + k] = Float.floatToRawIntBits(v[k]);
			}
		}
		return out;
	}

	// ---- what happens when ----------------------------------------------------------------------------------------------------
	/** A moment of the machine's: 0 the spindle breaches, 1 a claw seizes, 2 an arm snaps, 3 a gear shears, 4 a gear hits the ground, 5 a gear topples, 6 something heavy lands. */
	public record Event(float t, float[] at, int kind) {}

	/** Every one of them, in order (with the land's depths as {@code g} has them now). */
	public static List<Event> events(OrGeo g) {
		List<Event> out = new ArrayList<>(100);
		out.add(new Event(OrGeo.OR_T_BREACH, new float[3], 0));
		float pit = pitOf(g);
		// (claws: the cradle's is the middle island's)
		for (int i = 0; i < OrGeo.OR_N; i++) {
			float seize = g.lift[i] - OrGeo.OR_CLAMP_LEAD;
			float[] home = add(gripHome(g, i), v3(0.0f, GRIP_UP * 0.6f, 0.0f));
			out.add(new Event(seize, g.apply(i, seize, home), 1));
			out.add(new Event(g.fall[i], g.apply(i, g.fall[i], home), 2));
		}
		for (int i = 1; i < OrGeo.OR_N; i++) {
			ArmDef d = armDef(g, i);
			Frame f = new Frame(g, g.fall[i]);
			Loose l = armLoose(f, i, d);
			out.add(new Event(g.fall[i] + l.fore.air(), l.fore.to.p, 6));
			Frame end = new Frame(g, g.fall[i] + SWING);
			out.add(new Event(g.fall[i] + SWING, armState(end, i).elbow, 6));
		}
		for (int k = 0; k < 4; k++) {
			float shear = OrGeo.OR_GEAR_SHEAR[k];
			out.add(new Event(shear, gearState(new Frame(g, shear), k).xf.p, 3));
			float hit = shear + OrGeo.OR_GEAR_FALL;
			out.add(new Event(hit, gearState(new Frame(g, hit), k).contact, 4));
			float down = hit + OrGeo.OR_GEAR_ROLL;
			out.add(new Event(down, gearState(new Frame(g, down), k).contact, 5));
		}
		if (breaks(g) < OrGeo.OR_T_SWAP) {
			for (int n = 0; n < 6; n++) {
				Throw p = postThrow(g, pit, n);
				out.add(new Event(T_BREAK + p.air(), p.to.p, 6));
			}
			for (int k = 3; k < 5; k++) {
				Throw p = secThrow(g, pit, k);
				out.add(new Event(T_BREAK + p.air(), p.to.p, 6));
			}
		}
		out.sort((a, b) -> Float.compare(a.t, b.t));
		return out;
	}

	/** Up to twelve places metal is grinding at t: x, y, z, and how hard, 0 to 1 (the hardest first); {@code OrWords.SPARK} floats each. */
	public static List<float[]> sparks(OrGeo g, float t) {
		List<float[]> out = new ArrayList<>(64);
		if (!(t >= OrGeo.OR_T_WAKE && t < OrGeo.OR_T_SWAP)) {
			return out;
		}
		Frame f = new Frame(g, t);
		// the spindle forcing its way up through the ground
		if (t >= OrGeo.OR_T_BREACH && t < OrGeo.OR_T_RAISED && g.rider != 0) {
			float s = 1.0f - (t - OrGeo.OR_T_BREACH) / (OrGeo.OR_T_RAISED - OrGeo.OR_T_BREACH);
			for (int k = 0; k < 4; k++) {
				float a = k * FRAC_PI_2 + sin(t * 7.0f) * 0.6f;
				addSpark(out, v3(11.0f * cos(a), 0.5f, 11.0f * sin(a)), 0.35f + 0.65f * s);
			}
		}
		// pinions in their gears
		float rate = (gearTime(t) - gearTime(t - 0.1f)) * 10.0f;
		for (int n = 0; n < PINION_GEAR.length; n++) {
			int k = PINION_GEAR[n];
			float bearing = PINION_BEARING[n];
			Gear gr = GEARS[k];
			if (t > gr.open + 0.75f && t < OrGeo.OR_GEAR_SHEAR[k]) {
				Wheel w = gearState(f, k);
				float[] p = add(w.xf.p, qRot(yaw(bearing), v3(gr.r + 1.0f, 0.0f, 0.0f)));
				addSpark(out, p, 0.12f + 0.13f * rate + 0.4f * over(t) * (0.6f + 0.4f * sin(t * 17.0f + n * 2.0f)));
			}
		}
		// gears on the ground
		for (int k = 0; k < 4; k++) {
			float hit = OrGeo.OR_GEAR_SHEAR[k] + OrGeo.OR_GEAR_FALL;
			float down = hit + OrGeo.OR_GEAR_ROLL;
			if (t >= hit && t < down + 0.5f) {
				Wheel w = gearState(f, k);
				float s = t < down ? 0.4f + w.speed / 50.0f : 1.0f - (t - down) * 2.0f;
				addSpark(out, w.contact, s);
			}
			if (t >= OrGeo.OR_GEAR_SHEAR[k] - 0.9f && t < OrGeo.OR_GEAR_SHEAR[k] + 0.35f) {
				Gear gr = GEARS[k];
				float a = t * 9.0f;
				float[] c = k == DRIVE ? f.crown.at(v3(0.0f, -COG_UNDER, 0.0f)) : f.sec[gr.sec].at(v3(0.0f, gr.y - secMid(gr.sec), 0.0f));
				addSpark(out, v3(c[0] + gr.hinge * cos(a), c[1], c[2] + gr.hinge * sin(a)), 0.95f);
			}
		}
		// claws biting; elbows straining; bones dragged on the ground
		float strain = over(t);
		for (int i = 1; i < OrGeo.OR_N; i++) {
			ArmDef d = armDef(g, i);
			float bite = t - d.seize;
			if (bite >= 0.0f && bite < 0.45f) {
				Arm a = armState(f, i);
				addSpark(out, add(a.wrist, qRot(a.claw, v3(0.0f, GRIP_UP, 0.0f))), 1.0f - bite * 1.8f);
			} else if (t < g.fall[i]) {
				if (strain > 0.2f && sin(t * 2.3f + i * 1.618f) > 0.55f) {
					Arm a = armState(f, i);
					addSpark(out, a.elbow, strain * (0.45f + 0.45f * Math.abs(sin(t * 29.0f + i))));
				}
			} else if (t - g.fall[i] < 0.35f) {
				Arm a = armState(f, i);
				addSpark(out, a.elbow, 1.0f - (t - g.fall[i]) * 2.0f);
			} else if (t - g.fall[i] > SWING && t < OrGeo.OR_T_CORE && i % 2 == 0 && g.rider != i) {
				Arm a = armState(f, i);
				if (a.elbow[1] < floorR(g, f.pit, sqrt(a.elbow[0] * a.elbow[0] + a.elbow[2] * a.elbow[2])) + 4.0f) {
					addSpark(out, a.elbow, 0.3f);
				}
			}
		}
		// the middle island driving the spindle into the ground
		if (t > OrGeo.OR_T_CORE + 1.2f && t < g.hit(0) + 0.4f) {
			for (int k = 0; k < 4; k++) {
				float a = k * FRAC_PI_2 + t * 5.0f;
				addSpark(out, add(f.crown.p, v3(11.0f * cos(a), -1.0f, 11.0f * sin(a))), 1.0f);
			}
		}
		out.sort((a, b) -> Float.compare(b[3], a[3]));
		while (out.size() > OrWords.SPARKS_MAX) {
			out.remove(out.size() - 1);
		}
		return out;
	}

	private static void addSpark(List<float[]> out, float[] p, float s) {
		if (s > 0.05f) {
			out.add(new float[] {p[0], p[1], p[2], Math.min(s, 1.0f)});
		}
	}

	// ---- the wreck ------------------------------------------------------------------------------------------------------------
	/** The deepest the wreck is laid, from the origin: what was driven further is gone. */
	private static final int WRECK_FLOOR = -44;

	/**
	 * Part {@code part} of {@code parts} of the machine as it comes to rest, as real blocks: every block whose middle is inside one of its
	 * boxes (up a column of the world a box holds one unbroken run). Call with 8 parts or more. Server only.
	 */
	public static Blocks wreck(OrGeo g, int part, int parts) {
		Blocks b = new Blocks();
		b.clearOfPlayer = true;
		float[] boxes = boxes(g);
		float[] poses = poses(g, REST);
		lay(g.origin, boxes, poses, group -> group % parts == part, (x, z, y0, y1, name) -> b.run(x, z, y0, y1, name));
		return b;
	}

	/** Where a run of blocks goes. */
	@FunctionalInterface
	interface Put {
		void put(int x, int z, int y0, int y1, String name);
	}

	@FunctionalInterface
	interface Keep {
		boolean keep(int group);
	}

	/** The blocks of the boxes whose group {@code keep} takes, posed by {@code poses}: each run up a column of the world to {@code put}. */
	static void lay(int[] origin, float[] boxes, float[] poses, Keep keep, Put put) {
		int ox = origin[0], oy = origin[1], oz = origin[2];
		for (int n = 0; n + 8 <= boxes.length; n += 8) {
			int group = (int) boxes[n + 7];
			if (!keep.keep(group)) {
				continue;
			}
			int pa = group * 8;
			float[] q = {poses[pa + 3], poses[pa + 4], poses[pa + 5], poses[pa + 6]};
			if (q[0] == 0.0f && q[1] == 0.0f && q[2] == 0.0f && q[3] == 0.0f) {
				continue;
			}
			float[] c = add(v3(poses[pa], poses[pa + 1], poses[pa + 2]), qRot(q, v3(boxes[n], boxes[n + 1], boxes[n + 2])));
			// (nothing thinner than a block, or it would fall between the middles)
			float[] h = {Math.max(boxes[n + 3], 0.52f), Math.max(boxes[n + 4], 0.52f), Math.max(boxes[n + 5], 0.52f)};
			float[] ax = qRot(q, v3(h[0], 0.0f, 0.0f)), ay = qRot(q, v3(0.0f, h[1], 0.0f)), az = qRot(q, v3(0.0f, 0.0f, h[2]));
			float[] ext = {Math.abs(ax[0]) + Math.abs(ay[0]) + Math.abs(az[0]), Math.abs(ax[1]) + Math.abs(ay[1]) + Math.abs(az[1]),
					Math.abs(ax[2]) + Math.abs(ay[2]) + Math.abs(az[2])};
			int loY = Math.max((int) Math.floor(c[1] - ext[1] - 0.5f), WRECK_FLOOR);
			int hiY = (int) Math.ceil(c[1] + ext[1] - 0.5f);
			if (hiY < loY) {
				continue;
			}
			float[] inv = qConj(q);
			float[] up = qRot(inv, v3(0.0f, 1.0f, 0.0f));
			String name = WRECK_AS.get((int) boxes[n + 6]);
			int x0 = (int) RustMath.roundF(c[0] - ext[0]), x1 = (int) RustMath.roundF(c[0] + ext[0]);
			int z0 = (int) RustMath.roundF(c[2] - ext[2]), z1 = (int) RustMath.roundF(c[2] + ext[2]);
			for (int x = x0; x <= x1; x++) {
				for (int z = z0; z <= z1; z++) {
					// (up this column the middles run along a line through the box)
					float[] s = qRot(inv, v3(x - c[0], 0.5f - c[1], z - c[2]));
					float k0 = loY, k1 = hiY;
					for (int m = 0; m < 3; m++) {
						if (Math.abs(up[m]) < 1e-4f) {
							if (Math.abs(s[m]) > h[m]) {
								k1 = k0 - 1.0f;
							}
							continue;
						}
						float t0 = (-h[m] - s[m]) / up[m], t1 = (h[m] - s[m]) / up[m];
						k0 = Math.max(k0, Math.min(t0, t1));
						k1 = Math.min(k1, Math.max(t0, t1));
					}
					int y0 = (int) Math.ceil(k0), y1 = (int) Math.floor(k1);
					if (y1 >= y0) {
						put.put(ox + x, oz + z, oy + y0, oy + y1, name);
					}
				}
			}
		}
	}

	// ---- a great gear lodged in the wreck (for OrWreck) ---------------------------------------------------------------------
	/** Gear k as it lies in the wreck. Places are from the origin. */
	static final class Lodged {
		final int k;
		final float az, r;
		final float[] hub;
		/** Where its rim stands in the ground. */
		final float[] contact;
		final float[] q;
		/** Its boxes ({@code render.set-boxes}, with PALETTE). */
		final float[] boxes;
		/** The boxes' anchor in the world. */
		final double[] anchor;

		Lodged(int k, float az, float r, float[] hub, float[] contact, float[] q, float[] boxes, double[] anchor) {
			this.k = k;
			this.az = az;
			this.r = r;
			this.hub = hub;
			this.contact = contact;
			this.q = q;
			this.boxes = boxes;
			this.anchor = anchor;
		}

		double[] world(float[] p) {
			return new double[] {anchor[0] + p[0], anchor[1] + p[1], anchor[2] + p[2]};
		}

		/** How far round one tooth is, radians. */
		float pitch() {
			return toothPitch(k);
		}

		/** Its groups posed {@code teeth} teeth further round, shaken by {@code jar} blocks, glowing by {@code glow}, into {@code out} (the groups of every pose array: {@link #GROUPS} of eight floats). */
		void poseInto(float[] out, float teeth, float jar, float glow) {
			Gear gr = GEARS[k];
			Xf hubX = xf(add(hub, v3(0.0f, jar, 0.0f)), qMul(q, yaw(teeth * toothPitch(k))));
			rawSet(out, G_HUB + k, hubX, glow);
			for (int n = 0; n < gr.leaves; n++) {
				float[] a = yaw(n * TAU / (float) gr.leaves);
				Xf x = xf(hubX.at(qRot(a, v3(gr.hinge, 0.0f, 0.0f))), qMul(qMul(hubX.q, a), OrMachine.pitch(0.0f)));
				rawSet(out, G_SECT + leafFirst(k) + n, x, glow * 0.5f);
			}
		}

		/** The poses of this gear alone. */
		float[] poses(float teeth, float jar, float glow) {
			float[] out = new float[GROUPS * 8];
			poseInto(out, teeth, jar, glow);
			return out;
		}

		/**
		 * Its blocks {@code teeth} teeth round, from just under its bed up: cut ({@code cut}: air where its own blocks still are), or laid
		 * (only into air).
		 */
		Blocks blocks(int[] origin, float teeth, boolean cut) {
			Blocks b = new Blocks();
			b.clearOfPlayer = true;
			float[] poses = poses(teeth, 0.0f, 0.0f);
			int bed = origin[1] + (int) Math.floor(contact[1]) - 3;
			lay(origin, boxes, poses, group -> true, (x, z, y0, y1, name) -> {
				int ya = Math.max(y0, bed);
				if (cut) {
					b.put(x, z, ya, y1, "minecraft:air", name, false);
				} else {
					b.put(x, z, ya, y1, name, "minecraft:air", false);
				}
			});
			return b;
		}
	}

	/** {@code set} as the lodged gear writes it (the glow as given, not cut at 0). */
	private static void rawSet(float[] out, int group, Xf x, float glow) {
		set(out, group, x, glow);
		out[group * 8 + 7] = glow;
	}

	/** Gear k as it comes to rest. */
	static Lodged lodged(OrGeo g, int k) {
		Wheel w = gearState(new Frame(g, REST), k);
		Boxes all = new Boxes();
		gearBoxes(all);
		int first = G_SECT + leafFirst(k), leaves = GEARS[k].leaves;
		float[] a = all.out.toArray();
		OrFloats mine = new OrFloats(900 * 8);
		for (int n = 0; n + 8 <= a.length; n += 8) {
			int grp = (int) a[n + 7];
			if (grp == G_HUB + k || (grp >= first && grp < first + leaves)) {
				for (int m = 0; m < 8; m++) {
					mine.add(a[n + m]);
				}
			}
		}
		double[] anchor = {(double) g.origin[0] + 0.5, (double) g.origin[1], (double) g.origin[2] + 0.5};
		return new Lodged(k, gearBearing(g, k), GEARS[k].r, w.xf.p, w.contact, w.xf.q, mine.toArray(), anchor);
	}

	/** How many great gears there are. */
	static final int GEAR_COUNT = 4;
}
