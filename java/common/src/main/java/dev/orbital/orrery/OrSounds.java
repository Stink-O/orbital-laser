package dev.orbital.orrery;

import static dev.orbital.orrery.OrGeo.OR_CLAMP_LEAD;
import static dev.orbital.orrery.OrGeo.OR_EDGE;
import static dev.orbital.orrery.OrGeo.OR_GEAR_FALL;
import static dev.orbital.orrery.OrGeo.OR_GEAR_ROLL;
import static dev.orbital.orrery.OrGeo.OR_GEAR_SHEAR;
import static dev.orbital.orrery.OrGeo.OR_N;
import static dev.orbital.orrery.OrGeo.OR_T_BREACH;
import static dev.orbital.orrery.OrGeo.OR_T_CORE;
import static dev.orbital.orrery.OrGeo.OR_T_CRACK;
import static dev.orbital.orrery.OrGeo.OR_T_FALL;
import static dev.orbital.orrery.OrGeo.OR_T_LIFT;
import static dev.orbital.orrery.OrGeo.OR_T_ORBIT;
import static dev.orbital.orrery.OrGeo.OR_T_RAISED;
import static dev.orbital.orrery.OrGeo.OR_T_SPIN;
import static dev.orbital.orrery.OrGeo.OR_T_WAKE;
import static dev.orbital.orrery.OrGeo.OS_GO;
import static dev.orbital.orrery.OrGeo.ring;

import dev.orbital.Laser;
import dev.orbital.Plan;
import dev.orbital.util.SoundMath;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The Orrery's sounds (strike/or_sounds.rs): the cues of the strike (the beam, the cracks, the rings tearing free, the orrery's note,
 * the islands going by and striking, the clockwork's claws, arms, gears and spindle, its escapement, the middle island's fall and
 * blow, the settling, and a rider's own) timed from the islands as the server has them, and the sky's own sound: one big whoosh as
 * the sun goes over, a softer one for the moon, timed from the same curve the picture uses ({@code OrGeo.skyTurn}), over a quiet
 * bed from four far points. 152 sound files ({@code assets/orbitallaser/sounds/orrery/}), their events
 * ({@code orbitallaser:orrery.NAME}), subtitles and a test ({@code OrSoundsTest}).
 *
 * <h2>Where a sound is placed</h2>
 * As the Rust's. What happens somewhere is played there ({@code Plan.SoundFrom} with the same point at both ends, the files'
 * attenuation distance 2,048 blocks in sounds.json, so from where it is watched almost all of it is heard and it comes from its own
 * side of the sky), late by its distance. What is everywhere (the opening blow, the last one) follows the player
 * ({@code playsound EVENT master @s ~ ~ ~ VOLUME PITCH}, which the strike sends to the firer's client to play dead centre, as Horizon
 * plays an {@code Act::Sound} with no point). A sound at a point of the sky's own ({@code Act::Sound} with a point) is
 * {@code playsound EVENT block @s X Y Z VOLUME PITCH}, which the strike plays there with the file's own attenuation
 * ({@code StrikeViewers.followingSound}: the sky's four far voices are 600 to 900 blocks off and a {@code playsound} command reaches
 * no one that far). A player riding an island hears everything dead centre (the game's ears stay at their real place, not where the
 * island is drawn), by the distance from where they are seen to be, with their island's own sounds on top.
 *
 * <p>The sky's pieces cannot seek into a sound (the game starts a sound whole), so each of the four voices is played as pieces
 * {@code SKY_PIECE} seconds apart, and a strike started part way in ({@code /orbital skip}) starts with the next piece; the strike's
 * stop cuts every sound of the mod ({@code OrbitalSounds.cutOnStop}). The sky's sound is the {@code /orbital skysound on|off}
 * setting's ({@code Settings.Player.skySound}, on unless set): the plan adds it after {@code OrPlan}'s own events, as Horizon's lib.rs
 * adds it after {@code strike::plan} (it has its own parity file, {@code tools/parity/rust-orrery-skysound.txt}).
 *
 * <p><b>Owner: package C</b>, with the wheel's, the item's, the plate's and the footprint's. The entry points are the frozen ones; the
 * four-argument {@link #cues(Laser, OrGeo, double[], Supplier)} is an addition (the Rust asks the game where the player is as two
 * of its stages run: here the plan hands it a supplier, as the Unloading's sounds are handed theirs). Called by {@code OrPlan} (A),
 * which adds the cues to the plan's events.
 */
public final class OrSounds {
	private OrSounds() {}

	/** The sky layer's event prefix ({@code orbitallaser:orrery.sky_}: the strike's end stops the voices by it). */
	public static final String SKY_EVENT = "orbitallaser:orrery.sky_";

	// ---- where each file's moment is in it (tools/sounds_orrery.py: keep in step) ----------------------------------------------
	private static final float BEAM_HIT = 0.12f;
	private static final float PASS_PEAK = 1.4f;
	private static final float COREFALL_HIT = 2.4f;
	private static final float DIVE_HIT = 2.4f;
	private static final float RUSH_LEN = 3.6f;
	private static final float RUSH_FADE = 0.9f;
	private static final float CLAMP_HIT = 0.09f;
	private static final float TOPPLE_HIT = 0.95f;
	private static final float TICK_HIT = 0.12f;
	private static final float SLIP_HIT = 0.34f;
	private static final float LAST_HIT = 0.14f;
	// ---- the levels, set on the game's mixer (tools/sounds_orrery.py --mix): everything before the last blow stays some 4 dB under
	// it, the strikes one after another included, and the limiter takes next to nothing ----------------------------------------
	private static final float HIT_OUTER = 0.66f;
	private static final float HIT_INNER = 0.72f;
	private static final float TEAR_RING = 0.68f;
	private static final float TEAR_CORE = 0.54f;
	private static final float COREFALL = 0.80f;
	/** A rider has their island's own sounds on top of everything: the rest that comes then is held back by this. */
	private static final float RIDER_TEAR = 0.52f;
	private static final float RIDER_BLOWS = 0.81f;
	private static final float RIDER_NOTE = 0.80f;
	private static final float RIDE_TEAR = 0.42f;
	private static final float RIDE_RUSH = 0.52f;
	private static final float RIDE_DIVE = 0.65f;
	private static final float RIDE_HIT = 0.60f;
	// (the clockwork)
	private static final float WAKE = 0.63f;
	private static final float BREACH = 0.55f;
	private static final float CLAMP = 0.42f;
	private static final float CLAMP_CORE = 0.48f;
	private static final float GEARS = 0.56f;
	private static final float GEARS_SPIN = 0.52f;
	/** An arm letting go: heard well before the islands begin to strike, under them after. */
	private static final float SNAP_EARLY = 0.45f;
	private static final float SNAP = 0.28f;
	private static final float SHEAR = 0.39f;
	private static final float GEARSLAM = 0.40f;
	private static final float GEARROLL = 0.28f;
	private static final float TOPPLE = 0.32f;
	private static final float SPINDLE = 0.32f;
	private static final float CHUFF = 0.45f;
	/** The escapement: under the other sounds, plain between the big ones; lower once the islands are striking. */
	private static final float TICK = 0.68f;
	private static final float TOCK = 0.86f;
	/** Held back while it wakes (the breach and the tearing), as the beats crowd in the spin-up, and under the islands. */
	private static final float TICK_WAKE = 0.82f;
	private static final float TICK_CROWD = 0.74f;
	private static final float TICK_UNDER = 0.64f;
	private static final float TOCK_LAST = 0.66f;
	private static final float RIDER_TICK = 0.92f;
	// ---- the schedule's own numbers ----------------------------------------------------------------------------------------------
	/** Claws and arms: never two within this. */
	private static final float CLAMP_GAP = 0.2f;
	private static final float SNAP_GAP = 0.45f;
	/** Where the machine's working parts are heard from, over the origin. */
	private static final float HUB_H = 22.0f;
	/** Seconds of the bottom great gear's clock to one of its steps: half of one of its 32 teeth, at 0.34 radians a second (OrMachine's gear 0). */
	private static final float TOOTH_STEP = (float) Math.PI / 32.0f / 0.34f;
	/** The escapement's beats: never two closer than this while it wakes, and while it carries the islands (four of the gear's steps at full speed); the spin-up draws the beat in from the one to {@code BEAT_FAST}. */
	private static final float BEAT_GAP_WAKE = 0.5f;
	private static final float BEAT_GAP = 1.0f;
	private static final float BEAT_SLOW = 4.0f * TOOTH_STEP;
	private static final float BEAT_FAST = 0.34f;
	/** The overload, seconds on from {@code OR_T_FALL}: (when, what, level, pitch). It runs two close, misses, is wrenched as a great gear comes off ({@code tick_slip}), and winds down. {@code T} tick, {@code K} tock, {@code S} slip. */
	private static final float[] STUMBLE_AT = {0.36f, 0.72f, 0.89f, 1.30f, OR_GEAR_SHEAR[0] + 0.45f - OR_T_FALL, 2.80f, 3.05f, 4.15f, 4.50f,
		OR_GEAR_SHEAR[3] + 0.42f - OR_T_FALL, 6.05f, 7.05f, 8.10f};
	private static final char[] STUMBLE_KIND = {'K', 'T', 'K', 'T', 'S', 'T', 'K', 'T', 'K', 'S', 'T', 'K', 'T'};
	private static final float[] STUMBLE_LEVEL = {1.0f, 1.0f, 0.8f, 1.0f, 1.0f, 1.0f, 0.85f, 0.95f, 1.0f, 1.0f, 0.95f, 0.95f, 0.80f};
	private static final float[] STUMBLE_PITCH = {1.02f, 1.04f, 1.05f, 0.98f, 1.0f, 1.03f, 0.97f, 0.95f, 1.0f, 0.93f, 0.96f, 0.92f, 0.88f};
	/** Steam let go: (when, which). */
	private static final float[] CHUFF_AT = {2.45f, 3.55f, 4.65f, 26.3f, 28.35f};
	private static final String[] CHUFF_NAME = {"chuff1", "chuff2", "chuff1", "chuff2", "chuff1"};
	/** The gears' places are worked out here, a little before the first shears. */
	private static final float GEARS_AT = 28.0f;
	/** The spindle breaks (OrMachine's T_BREAK). */
	static final float SPINDLE_BREAK = OR_T_CORE + 1.55f;
	/** How far under its island's pivot a claw grips it (OrMachine's WRIST_UNDER less GRIP_UP). */
	private static final float GRIP_UNDER = 15.0f;
	/** The beam strikes on the picture (the pass: its flash). */
	private static final float BEAM_AT = 0.12f;
	/** The sun is up and the islands are taking to their rounds. */
	private static final float ORBIT_AT = 4.4f;
	/** The land rolling after the last blow. */
	private static final float SETTLE_AT = 38.6f;
	/** The sun's height over the origin (the pass's OP_SUN_H). */
	private static final float SUN_H = 70.0f;
	/** How much of the difference between the islands' travel times is kept: all of it jumbles their one-after-another. */
	private static final float HIT_SPREAD = 0.3f;
	/** Sound's speed in blocks a second, through the air and through the land, and the most anything is late. */
	private static final float AIR = 343.0f;
	private static final float GROUND = 1700.0f;
	private static final float LATE = 1.5f;
	/** The opening blow is never later than this: the picture's first second is the hook. */
	private static final float BEAM_LATE = 0.35f;
	/** The files' attenuation distance (sounds.json): what follows the player fades with the same line. */
	private static final float REACH = 2048.0f;
	/** The far take of the last blow: none of it within {@code FAR0} blocks, all of it past {@code FAR1} (with it the long low boom, which carries: {@code FAR_SUB} of it). */
	private static final float FAR0 = 450.0f;
	private static final float FAR1 = 800.0f;
	private static final float FAR_SUB = 0.8f;
	/** Islands going by: looked for from {@code PASS_FROM} to the first fall, every {@code PASS_STEP}; never two within {@code PASS_GAP} (in the spin-up {@code PASS_GAP_SPIN}, and a little higher and quieter); none further than {@code PASS_MORE} past the nearest. */
	private static final float PASS_FROM = 9.0f;
	private static final float PASS_SPLIT = 16.0f;
	private static final float PASS_TO = 27.6f;
	private static final float PASS_STEP = 0.2f;
	private static final float PASS_GAP = 1.7f;
	private static final float PASS_GAP_SPIN = 0.9f;
	private static final float PASS_MORE = 120.0f;
	private static final float PASS_SPIN_PITCH = 1.12f;
	private static final float PASS_SPIN_VOL = 0.78f;

	private static float smooth(float x) {
		return OrGeo.smooth(x);
	}

	private static float dist(float[] a, float[] b) {
		float dx = a[0] - b[0], dy = a[1] - b[1], dz = a[2] - b[2];
		return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	private static float late(float d) {
		return Math.min(d / AIR, LATE);
	}

	private static float gain(float d) {
		return Math.max(0.35f, Math.min(1.0f - d / REACH, 1.0f));
	}

	/** An f32's exact value as the Rust writes it into the sound's command (so the dump prints the same). */
	private static String exact(float v) {
		return new BigDecimal(v).toPlainString();
	}

	private static Plan.Ev act(float t, Plan.Act act) {
		return new Plan.Ev(t, null, null, act);
	}

	private static Plan.Ev cmd(float t, String c) {
		return new Plan.Ev(t, c, null);
	}

	/** A sound that follows the player: {@code Act::Sound} with no point. */
	private static Plan.Ev followPlayer(float t, String event, float volume, float pitch) {
		return cmd(Math.max(t, 0.0f), "playsound " + event + " master @s ~ ~ ~ " + exact(Math.min(volume, 1.0f)) + " " + exact(pitch));
	}

	/** A sound at a point of the world, at full volume: {@code Act::Sound} with one. */
	private static Plan.Ev atPoint(float t, String event, double[] at, float pitch) {
		return cmd(t, "playsound " + event + " block @s " + Plan.num(at[0]) + " " + Plan.num(at[1]) + " " + Plan.num(at[2]) + " " + exact(1.0f) + " " + exact(pitch));
	}

	/** What every cue needs: whose sounds, where the player stood (from the origin), the island they ride, where they are now. */
	static final class Heard {
		final Laser laser;
		final int[] origin;
		final float[] me;
		final int rider;
		final Supplier<double[]> live;

		Heard(Laser laser, OrGeo g, double[] me, Supplier<double[]> live) {
			this.laser = laser;
			this.origin = g.origin;
			this.me = g.rel(me);
			this.rider = g.rider;
			this.live = live;
		}

		/** For the cues that need no island (the checks': a player who rides none, where {@code OrGeo.rel} puts them from the origin). */
		Heard(Laser laser, int[] origin, double[] me) {
			this.laser = laser;
			this.origin = origin;
			this.me = new float[] {(float) (me[0] - origin[0] - 0.5), (float) (me[1] - origin[1]), (float) (me[2] - origin[2] - 0.5)};
			this.rider = -1;
			this.live = null;
		}

		boolean riding() {
			return rider >= 0;
		}

		/** The player's head at strike second {@code t}, from the origin: a rider's where their island has carried it. */
		float[] ear(OrGeo g, float t) {
			float[] head = {me[0], me[1] + 1.6f, me[2]};
			return rider >= 0 ? g.apply(rider, t, head) : head;
		}

		double[] world(float[] p) {
			return new double[] {(double) origin[0] + 0.5 + (double) p[0], (double) origin[1] + (double) p[1], (double) origin[2] + 0.5 + (double) p[2]};
		}

		/** A sound that follows the player. */
		void here(List<Plan.Ev> out, float t, String name, float volume, float pitch) {
			if (volume >= 0.03f) {
				out.add(followPlayer(t, laser.sound(name), volume, pitch));
			}
		}

		/** A sound made at {@code p}: its moment ({@code lead} seconds into the file, at this pitch) on the picture's {@code t}, late by the distance. */
		void placed(OrGeo g, List<Plan.Ev> out, float t, String name, float[] p, float volume, float pitch, float lead) {
			float d = dist(ear(g, t), p);
			float at = t + late(d) - lead / pitch;
			if (riding()) {
				here(out, at, name, volume * gain(d), pitch);
			} else {
				double[] from = world(p);
				out.add(act(Math.max(at, 0.0f), new Plan.SoundFrom(laser.sound(name), from, from.clone(), Math.min(volume, 1.0f), pitch, new float[4])));
			}
		}

		/** A sound that runs along the ground from {@code a} to {@code b} (a rolling gear): heard from the nearest of the way. */
		void along(OrGeo g, List<Plan.Ev> out, float t, String name, float[] a, float[] b, float volume, float pitch) {
			double[] from = world(a), to = world(b);
			float d = (float) SoundMath.soundFromLine(world(ear(g, t)), from, to)[3];
			if (riding()) {
				here(out, t + late(d), name, volume * gain(d), pitch);
			} else {
				out.add(act(Math.max(t + late(d), 0.0f), new Plan.SoundFrom(laser.sound(name), from, to, Math.min(volume, 1.0f), pitch, new float[4])));
			}
		}
	}

	/** A stage: part of the schedule worked out when it is due (at {@code at}, a little before its first sound), on the islands as they are by then (the plan's own geo is the live one). */
	private static Plan.Ev stage(float at, Consumer<List<Plan.Ev>> f) {
		return new Plan.Ev(Math.max(at, 0.0f), null, () -> {
			List<Plan.Ev> out = new ArrayList<>();
			f.accept(out);
			out.sort((a, b) -> Float.compare(a.t(), b.t()));
			return out;
		});
	}

	/**
	 * The player still on island {@code r} (they walk it where it lay; off it, the game puts them where they were seen: the same test as
	 * the post-strike tick's, and not up in the air).
	 */
	private static boolean aboard(Heard h, OrGeo g, int r) {
		double[] p = h.live == null ? null : h.live.get();
		if (p == null) {
			return true;
		}
		float[] rel = g.rel(p);
		if (rel[1] >= g.base[r] + 50.0f) {
			return false;
		}
		OrGeo.Cell c = g.cell(rel[0], rel[2]);
		return c != null && c.island() == r && c.edge() > OR_EDGE;
	}

	/** An island's nearest moment to the player: how far, when, which island, where. */
	private record Near(float d, float t, int island, float[] at) {}

	/** An island that comes near the player between {@code from} and {@code to}: each one's nearest moment, the closest taken first and none crowding another. */
	private static void passes(Heard h, OrGeo g, List<Plan.Ev> out, float from, float to) {
		int steps = (int) ((to - from) / PASS_STEP) + 2;
		float[][] ears = new float[steps][];
		for (int k = 0; k < steps; k++) {
			ears[k] = h.ear(g, from + ((float) k - 1.0f) * PASS_STEP);
		}
		List<Near> near = new ArrayList<>();
		for (int i = 1; i < OR_N; i++) {
			if (h.rider == i) {
				continue;
			}
			float aD = Float.MAX_VALUE, bD = Float.MAX_VALUE;
			float[] bC = new float[3];
			for (int k = 0; k < steps; k++) {
				float t = from + ((float) k - 1.0f) * PASS_STEP;
				float[] c = g.pose(i, t).c().clone();
				float d = dist(ears[k], c);
				// (b nearer than the step before it and the one after: a nearest moment)
				if (k >= 2 && bD < aD && bD <= d) {
					near.add(new Near(bD, t - PASS_STEP, i, bC));
				}
				aD = bD;
				bD = d;
				bC = c;
			}
		}
		near.sort((a, b) -> Float.compare(a.d(), b.d()));
		float reach = (near.isEmpty() ? 0.0f : near.get(0).d()) + PASS_MORE;
		List<Near> taken = new ArrayList<>();
		for (Near n : near) {
			float gap = n.t() >= OR_T_SPIN ? PASS_GAP_SPIN : PASS_GAP;
			boolean clear = true;
			for (Near o : taken) {
				if (Math.abs(o.t() - n.t()) < gap) {
					clear = false;
					break;
				}
			}
			if (n.d() <= reach && clear) {
				taken.add(n);
			}
		}
		taken.sort((a, b) -> Float.compare(a.t(), b.t()));
		String[] names = {"pass1", "pass2", "pass3", "pass4"};
		for (Near n : taken) {
			// (which of the four: by when it is, so the two halves do not both start on the first)
			String name = names[(int) (n.t() / PASS_GAP) % 4];
			boolean spin = n.t() >= OR_T_SPIN;
			float volume = (0.66f + 0.34f * smooth((220.0f - n.d()) / 150.0f)) * (spin ? PASS_SPIN_VOL : 1.0f);
			h.placed(g, out, n.t(), name, n.at(), volume, spin ? PASS_SPIN_PITCH : 1.0f, PASS_PEAK);
		}
	}

	/** The four great gears, where the machine has them: torn off the spindle, striking the ground, rolling out, flat. */
	private static void greatGears(Heard h, OrGeo g, List<Plan.Ev> out) {
		// (through the geo's machine, as OrGeo's own noteEvents asks it: the real one, or the stand-in a test or a client without it puts there)
		List<OrMachine.Event> events = g.machine.events(g);
		String[] shear = {"shear1", "shear2"}, slam = {"gearslam1", "gearslam2"};
		float[] shearPitch = {1.0f, 1.0f, 0.92f, 0.9f}, slamPitch = {1.0f, 1.0f, 0.93f, 0.94f};
		float[] rollPitch = {1.0f, 0.92f, 1.08f, 0.96f}, topplePitch = {1.04f, 0.96f, 1.0f, 0.92f};
		for (int k = 0; k < OR_GEAR_SHEAR.length; k++) {
			float sh = OR_GEAR_SHEAR[k];
			float down = sh + OR_GEAR_FALL;
			float flat = down + OR_GEAR_ROLL;
			// (the machine's moment of this kind at this time: 3 a gear shears, 4 it hits the ground, 5 it topples)
			float[] hub = eventAt(events, 3, sh), struck = eventAt(events, 4, down), rest = eventAt(events, 5, flat);
			h.placed(g, out, sh, shear[k % 2], hub, SHEAR, shearPitch[k], 0.0f);
			h.placed(g, out, down, slam[(k + 1) % 2], struck, GEARSLAM, slamPitch[k], 0.0f);
			h.along(g, out, down, "gearroll", struck, rest, GEARROLL, rollPitch[k]);
			// (one that falls flat as the last blow lands stays under it)
			float vol = TOPPLE * (Math.abs(flat - g.hit(0)) < 1.6f ? 0.6f : 1.0f);
			h.placed(g, out, flat, "geartopple", rest, vol, topplePitch[k], TOPPLE_HIT);
		}
	}

	private static float[] eventAt(List<OrMachine.Event> events, int kind, float t) {
		for (OrMachine.Event e : events) {
			if (e.kind() == kind && Math.abs(e.t() - t) < 0.01f) {
				return e.at();
			}
		}
		return new float[] {0.0f, 20.0f, 0.0f};
	}

	/** The bottom great gear's own clock (OrMachine's gear time: keep in step). */
	static float gearClock(float t) {
		return OrGeo.phi(t) + 1.44f * smooth((t - OR_T_WAKE) / (OR_T_ORBIT - OR_T_WAKE));
	}

	/** One beat of the escapement: the picture's second, the file, its level and pitch, and where in the file the stroke is. */
	record Beat(float t, String name, float level, float pitch, float lead) {}

	@FunctionalInterface
	private interface BeatSink {
		void beat(float t, char kind, float level, float pitch);
	}

	/** The escapement's beats ({@code beats}): from the breach on the bottom great gear's own steps, a slow beat while it carries the islands, quickening from the spin-up, stumbling from the fall, and one last great tock. */
	static List<Beat> beats(int seed) {
		List<Beat> out = new ArrayList<>(48);
		// (no two quite alike and none quite on the dot: the tock hangs a little, as an old clock's does)
		int[] n = {0};
		String[] ticks = {"tick1", "tick2", "tick3"}, tocks = {"tock1", "tock2", "tock3"};
		BeatSink one = (t, kind, level, pitch) -> {
			int k = n[0];
			float r1 = OrGeo.h(seed, k, 31, 1) - 0.5f, r2 = OrGeo.h(seed, k, 31, 2) - 0.5f, r3 = OrGeo.h(seed, k, 31, 3) - 0.5f;
			float lv = level * (1.0f + 0.14f * r1), pi = pitch * (1.0f + 0.04f * r2);
			int which = (k / 2) % 3;
			out.add(switch (kind) {
				case 'T' -> new Beat(t + 0.024f * r3, ticks[which], TICK * lv, pi, TICK_HIT);
				case 'K' -> new Beat(t + 0.035f + 0.024f * r3, tocks[which], TOCK * lv, pi, TICK_HIT);
				default -> new Beat(t, "tick_slip", TOCK * lv, pi, SLIP_HIT);
			});
			n[0] = k + 1;
		};
		// from the breach, on the gear's steps as it wakes and as it carries the islands
		int i = 0;
		float last = OR_T_BREACH - BEAT_GAP;
		float step = (float) Math.floor(gearClock(OR_T_BREACH) / TOOTH_STEP);
		float t = OR_T_BREACH;
		while (t < OR_T_SPIN) {
			float s = (float) Math.floor(gearClock(t) / TOOTH_STEP);
			if (s > step) {
				step = s;
				if (t - last >= (t < OR_T_RAISED ? BEAT_GAP_WAKE : BEAT_GAP)) {
					one.beat(t, i % 2 == 0 ? 'T' : 'K', t < OR_T_RAISED ? TICK_WAKE : 1.0f, 1.0f);
					last = t;
					i++;
				}
			}
			t += 0.01f;
		}
		// faster and faster with the spin-up, a little higher
		t = last;
		while (true) {
			t += BEAT_SLOW + (BEAT_FAST - BEAT_SLOW) * smooth((t - OR_T_SPIN + 0.5f) / (OR_T_FALL - OR_T_SPIN));
			if (t >= OR_T_FALL - 0.1f) {
				break;
			}
			float k = smooth((t - OR_T_SPIN) / (OR_T_FALL - OR_T_SPIN));
			one.beat(t, i % 2 == 0 ? 'T' : 'K', 1.0f + (TICK_CROWD - 1.0f) * k, 1.0f + 0.06f * k);
			i++;
		}
		for (int s = 0; s < STUMBLE_AT.length; s++) {
			float at = OR_T_FALL + STUMBLE_AT[s];
			// (the first stumbles are plain, before the islands begin to strike)
			one.beat(at, STUMBLE_KIND[s], STUMBLE_LEVEL[s] * (at > OR_GEAR_SHEAR[0] ? TICK_UNDER : TICK_WAKE), STUMBLE_PITCH[s]);
		}
		// the last of it, as the machine comes apart
		out.add(new Beat(SPINDLE_BREAK, "tock_last", TOCK_LAST, 1.0f, LAST_HIT));
		return out;
	}

	/** The escapement, heard from the machine. */
	static void escapement(Heard h, OrGeo g, int seed, List<Plan.Ev> out) {
		float held = h.riding() ? RIDER_TICK : 1.0f;
		for (Beat b : beats(seed)) {
			h.placed(g, out, b.t(), b.name(), new float[] {0.0f, HUB_H, 0.0f}, b.level() * held, b.pitch(), b.lead());
		}
	}

	/** Where island i's claw takes hold of it, as it lies. */
	private static float[] grip(OrGeo g, int i) {
		float[] p = g.pivot(i);
		return new float[] {p[0], p[1] - GRIP_UNDER, p[2]};
	}

	/** The machine's waking, its breach, its gears turning and the steam it lets go: none of it depends on the islands. */
	static void waking(Heard h, OrGeo g, List<Plan.Ev> out) {
		float[] hub = {0.0f, HUB_H, 0.0f};
		h.placed(g, out, OR_T_WAKE, "wake", new float[3], WAKE, 1.0f, 0.0f);
		h.placed(g, out, OR_T_BREACH, "breach", new float[] {0.0f, 8.0f, 0.0f}, BREACH, 1.0f, 0.0f);
		h.placed(g, out, OR_T_RAISED, "gears", hub, GEARS, 1.0f, 0.0f);
		h.placed(g, out, OR_T_SPIN, "gears_spin", hub, GEARS_SPIN, 1.0f, 0.0f);
		for (int c = 0; c < CHUFF_AT.length; c++) {
			h.placed(g, out, CHUFF_AT[c], CHUFF_NAME[c], hub, CHUFF, 1.0f, 0.0f);
		}
	}

	/** The spindle giving way under the middle island. */
	static void spindle(Heard h, OrGeo g, List<Plan.Ev> out) {
		h.placed(g, out, SPINDLE_BREAK, "spindle", new float[] {0.0f, 36.0f, 0.0f}, SPINDLE, 1.0f, 0.0f);
	}

	/** The machine under the land: its waking, the claws, the gears, and its coming apart. */
	private static void clockwork(Heard h, OrGeo g, List<Plan.Ev> out) {
		waking(h, g, out);

		// the claws, then the arms: one island after another, never in a rattle
		List<Integer> order = new ArrayList<>();
		for (int i = 1; i < OR_N; i++) {
			order.add(i);
		}
		order.sort((a, b) -> Float.compare(g.lift[a], g.lift[b]));
		float last = -Float.MAX_VALUE;
		int n = 0;
		String[] clamps = {"clamp1", "clamp2", "clamp3", "clamp4"};
		for (int i : order) {
			float t = g.lift[i] - OR_CLAMP_LEAD;
			if (h.rider == i) {
				h.here(out, t - CLAMP_HIT, "clamp_core", CLAMP_CORE, 1.0f);
			} else if (t - last >= CLAMP_GAP) {
				h.placed(g, out, t, clamps[n % 4], grip(g, i), CLAMP, 1.0f, CLAMP_HIT);
				last = t;
				n++;
			}
		}
		float t0 = g.lift[0] - OR_CLAMP_LEAD;
		if (h.rider == 0) {
			h.here(out, t0 - CLAMP_HIT, "clamp_core", CLAMP_CORE, 1.0f);
		} else {
			h.placed(g, out, t0, "clamp_core", grip(g, 0), CLAMP_CORE, 1.0f, CLAMP_HIT);
		}
		order.sort((a, b) -> Float.compare(g.fall[a], g.fall[b]));
		int orderFirst = order.get(0);
		last = -Float.MAX_VALUE;
		n = 0;
		String[] snaps = {"snap1", "snap2", "snap3"};
		for (int i : order) {
			float t = g.fall[i];
			if (h.rider == i) {
				h.here(out, t, "snap1", CLAMP_CORE, 0.85f);
			} else if (t - last >= SNAP_GAP) {
				float vol = t < g.hit(orderFirst) ? SNAP_EARLY : SNAP;
				h.placed(g, out, t, snaps[n % 3], g.pose(i, t).c(), vol, 1.0f, 0.0f);
				last = t;
				n++;
			}
		}
		h.placed(g, out, g.fall[0], "snap3", g.pose(0, g.fall[0]).c(), CLAMP_CORE, 0.75f, 0.0f);

		// the four great gears, then the spindle
		out.add(stage(GEARS_AT, o -> greatGears(h, g, o)));
		spindle(h, g, out);
	}

	/** The beam, the cracks. */
	static void opening(Heard h, OrGeo g, List<Plan.Ev> out) {
		float d0 = dist(h.ear(g, 0.0f), new float[3]);
		h.here(out, BEAM_AT + Math.min(late(d0), BEAM_LATE) - BEAM_HIT, "strike", gain(d0), 1.0f);
		h.placed(g, out, OR_T_CRACK, "cracks", new float[3], 1.0f, 1.0f, 0.0f);
	}

	/** The orrery turning (its one great note, at the sun) and spinning up. */
	static void sunNotes(Heard h, OrGeo g, List<Plan.Ev> out) {
		float[] sun = {0.0f, SUN_H, 0.0f};
		float note = h.riding() ? RIDER_NOTE : 1.0f;
		h.placed(g, out, ORBIT_AT, "orbit", sun, note, 1.0f, 0.0f);
		h.placed(g, out, OR_T_SPIN, "spinup", sun, 1.0f, 1.0f, 0.0f);
	}

	/** Every cue of a strike on {@code g}'s islands, the player at {@code me} as it fired (the plan's events: sounds, sorted by time; stages for what is worked out when it is due). Package C. */
	public static List<Plan.Ev> cues(Laser laser, OrGeo g, double[] me) {
		return cues(laser, g, me, null);
	}

	/**
	 * As {@link #cues(Laser, OrGeo, double[])}, with {@code live} where the player is now (null, or answering null: where they stood), for
	 * the stages that ask: whether a rider is still aboard their island, and where the player is as the last blow is worked out.
	 */
	public static List<Plan.Ev> cues(Laser laser, OrGeo g, double[] me, Supplier<double[]> live) {
		Heard h = new Heard(laser, g, me, live);
		List<Plan.Ev> ev = new ArrayList<>();

		opening(h, g, ev);

		// ---- the rings tearing free: each from its island nearest the player --------------------------------------------------
		float ringVol = h.riding() ? RIDER_TEAR : TEAR_RING;
		String[] tearName = {"tear_outer", "tear_inner", "tear_core"};
		int[] tearRing = {2, 1, 0};
		float[] tearVol = {ringVol, ringVol, TEAR_CORE};
		for (int q = 0; q < 3; q++) {
			int k = tearRing[q];
			float first = Float.MAX_VALUE;
			for (int i = 0; i < OR_N; i++) {
				if (ring(i) == k) {
					first = Math.min(first, g.lift[i]);
				}
			}
			float when = Math.max(first, k == 0 ? OR_T_BREACH : OR_T_LIFT);
			float[] ear = h.ear(g, when);
			float[] nearest = null;
			float best = 0.0f;
			for (int i = 0; i < OR_N; i++) {
				if (ring(i) == k) {
					float[] p = g.pivot(i);
					float d = dist(p, ear);
					// (the first of equals, as Iterator::min_by)
					if (nearest == null || d < best) {
						nearest = p;
						best = d;
					}
				}
			}
			if (nearest != null) {
				h.placed(g, ev, when, tearName[q], nearest, tearVol[q], 1.0f, 0.0f);
			}
		}

		// ---- the orrery turning and spinning up ---------------------------------------------------------------------------------
		sunNotes(h, g, ev);
		ev.add(stage(PASS_FROM - 2.0f, o -> passes(h, g, o, PASS_FROM, PASS_SPLIT)));
		ev.add(stage(PASS_SPLIT - 2.0f, o -> passes(h, g, o, PASS_SPLIT, PASS_TO)));

		// ---- the islands striking: the outer ring's in the order they strike, then the inner's ------------------------------------
		List<Integer> order = new ArrayList<>();
		for (int i = 1; i < OR_N; i++) {
			order.add(i);
		}
		order.sort((a, b) -> {
			int c = Integer.compare(ring(b), ring(a));
			return c != 0 ? c : Float.compare(g.hit(a), g.hit(b));
		});
		float held = h.riding() ? RIDER_BLOWS : 1.0f;
		for (int n = 0; n < order.size(); n++) {
			int i = order.get(n);
			String name = "hit" + (n + 1);
			float when = g.hit(i);
			float[] p = g.land[i];
			float vol = held * (ring(i) == 2 ? HIT_OUTER : HIT_INNER);
			if (h.rider == i) {
				// (their own: underfoot, if they are still on it)
				ev.add(stage(when - 0.4f, o -> {
					if (aboard(h, g, i)) {
						h.here(o, when, "ride_hit", RIDE_HIT, 1.0f);
					} else {
						h.here(o, when, name, vol, 1.0f);
					}
				}));
			} else {
				// (late as the middle is, and only a little more or less for where it lands: HIT_SPREAD)
				float[] ear = h.ear(g, when);
				float mine = late(dist(ear, p)), mid = late(dist(ear, new float[3]));
				h.placed(g, ev, when, name, p, vol, 1.0f, (1.0f - HIT_SPREAD) * (mine - mid));
			}
		}

		clockwork(h, g, ev);
		escapement(h, g, g.seed, ev);

		// ---- the middle island: the fall into the blow, the biggest ---------------------------------------------------------------
		float[] core = g.land[0];
		float blow = g.hit(0);
		// (late as the blow will be, so the fall runs into it)
		h.placed(g, ev, blow, "corefall", core, held * COREFALL, 1.0f, COREFALL_HIT);
		double[] stood = h.world(h.me);
		ev.add(stage(blow - 1.0f, o -> {
			float[] ear;
			if (h.riding()) {
				ear = h.ear(g, blow);
			} else {
				double[] p = live == null ? null : live.get();
				float[] r = g.rel(p == null ? stood : p);
				ear = new float[] {r[0], r[1] + 1.6f, r[2]};
			}
			float d = dist(ear, g.land[0]);
			float w = smooth((d - FAR0) / (FAR1 - FAR0)) * ((float) Math.PI / 2.0f);
			float near = (float) Math.cos(w) * gain(d), far = (float) Math.sin(w) * gain(d);
			float at = blow + late(d);
			h.here(o, at, "core", near, 1.0f);
			h.here(o, at, "core_brass", near, 1.0f);
			h.here(o, at, "core_sub", (float) Math.hypot(near, far * FAR_SUB), 1.0f);
			h.here(o, at, "core_far", far, 1.0f);
			// (first through the land, where that is early enough to be heard apart)
			h.here(o, blow + d / GROUND, "core_ground", gain(d) * smooth((d - 50.0f) / 100.0f), 1.0f);
		}));

		// ---- after ------------------------------------------------------------------------------------------------------------------
		h.placed(g, ev, SETTLE_AT, "settle", core, 1.0f, 1.0f, 0.0f);

		// ---- the rider's own ----------------------------------------------------------------------------------------------------
		if (h.riding()) {
			int r = h.rider;
			float lift = g.lift[r], fall = g.fall[r], hit = g.hit(r);
			h.here(ev, lift, "ride_tear", RIDE_TEAR, 1.0f);
			// (the air going by, a length at a time, so it stops if they leave the island)
			float step = RUSH_LEN - RUSH_FADE;
			float at = lift + 1.0f;
			int k = 0;
			String[] rush = {"ride_rush1", "ride_rush2", "ride_rush3"};
			while (at < fall - 0.6f) {
				String name = rush[k % 3];
				// (faster and louder with the spin-up; the middle island hangs nearly still till it falls)
				float volume = RIDE_RUSH * (0.66f + 0.34f * smooth((at - OR_T_SPIN + 1.0f) / 4.0f)) * (r == 0 ? 0.7f : 1.0f)
						* Math.max(smooth((at - lift) / 3.0f), 0.5f);
				float t = at;
				ev.add(stage(t - 0.1f, o -> {
					if (aboard(h, g, r)) {
						h.here(o, t, name, volume, 1.0f);
					}
				}));
				at += step;
				k++;
			}
			float dive = hit - DIVE_HIT;
			ev.add(stage(dive - 0.1f, o -> {
				if (aboard(h, g, r)) {
					h.here(o, dive, "ride_dive", RIDE_DIVE, 1.0f);
				}
			}));
		}

		ev.sort((a, b) -> Float.compare(a.t(), b.t()));
		return ev;
	}

	// ---- the sky's own sound (/orbital skysound on|off; tools/sky_layers.py cuts the files: keep in step) --------------------------
	/**
	 * The sky is heard from far off, not beside the player: the layer is four voices, each a file of its own (the same pulses, the same
	 * body and the same settle in all four, their noise not the same), played from four points 600 to 800 blocks out and 400 up round
	 * the player as it fired, so it surrounds them and shifts as they turn; the engine pans each by where it is and fades it by its
	 * distance (the files' attenuation, 2048 blocks), and the files are made at the level that sums to. The game cannot seek into a
	 * sound, so each voice is played as pieces {@code SKY_PIECE} seconds apart, each running a fraction over into the next (equal gain:
	 * the same sound in both, so it adds back to itself), and a strike started part way in ({@code /orbital skip}) starts with the next
	 * piece. All four voices of a piece start on the same tick.
	 */
	static final float SKY_PIECE = 8.0f;
	/** The pieces of each voice (starting at 0, 8, ... 48 s). */
	static final int SKY_PIECES = 7;
	/** Where each voice is (bearing in degrees, blocks along the ground, blocks up) from the player's head as it fired. */
	static final float[][] SKY_AT = {{40.0f, 560.0f, 400.0f}, {130.0f, 640.0f, 440.0f}, {215.0f, 600.0f, 380.0f}, {320.0f, 680.0f, 420.0f}};

	/**
	 * The sky's sound for a sky that fired as {@code sky} ({@code OrGeo.skyAt}) and a player at {@code me}: nothing if it is off, or if
	 * the world has no sky to wind (the Nether, the End). The plan's events in order: the bed (the four far voices, steady, no pulses)
	 * and the sun's and moon's whooshes ({@link #skyPasses}). Package C.
	 */
	public static List<Plan.Ev> skySound(Laser laser, boolean on, float[] sky, double[] me) {
		return skySound(laser, on, sky, me, OrGeo::skyTurn);
	}

	/** {@link #skySound(Laser, boolean, float[], double[])} over any sky turn (the test's reference, until {@code OrGeo.skyTurn} is written, and its check). */
	static List<Plan.Ev> skySound(Laser laser, boolean on, float[] sky, double[] me, SkyTurn turn) {
		List<Plan.Ev> out = new ArrayList<>();
		if (!on || sky[2] <= 0.0f) {
			return out;
		}
		for (int k = 0; k < SKY_PIECES; k++) {
			for (int v = 0; v < SKY_AT.length; v++) {
				float a = SKY_AT[v][0] * ((float) Math.PI / 180.0f);
				float along = SKY_AT[v][1], up = SKY_AT[v][2];
				double[] at = {me[0] + (double) (along * (float) Math.sin(a)), me[1] + 1.6 + (double) up, me[2] + (double) (along * (float) Math.cos(a))};
				out.add(atPoint((float) k * SKY_PIECE, laser.sound("sky_far" + (v + 1) + "_" + k), at, 1.0f));
			}
		}
		out.addAll(skyPasses(laser, sky, me, turn));
		out.sort((a, b) -> Float.compare(a.t(), b.t()));
		return out;
	}

	/** The wound sky's turn ({@code OrGeo.skyTurn}'s shape): {turn, the second it rests, its speed at the burst}; the turn is how far it has gone by {@code t} from a real sun at {@code a0}. */
	@FunctionalInterface
	interface SkyTurn {
		float[] at(float t, float a0);
	}

	@FunctionalInterface
	private interface FloatFn {
		float at(float t);
	}

	// ---- the sun and the moon going over: one whoosh each (tools/sky_layers.py and tools/sky_passes work: keep in step) -------------
	/**
	 * Each time the real sun is overhead (the sky's angle a whole turn) one big whoosh goes, and half a turn on, when the moon is, a
	 * softer, lower, longer one (so what goes round sounds lopsided), the loudest moment of each ON the second the sky's own turn
	 * ({@code OrGeo.skyTurn}, the picture's) has that body overhead, at the pitch it is played at: the file starts earlier by its time
	 * to its peak. A whoosh is three pieces of one sound placed where the body is as it goes (east, over the player, west: the sky's
	 * real arc held to 60 degrees either way), so it travels. Each lasts with the sky's speed (three speeds, three files, and a little
	 * pitch).
	 */
	static final float[] SKP_REF = {0.065f, 0.30f, 0.85f};
	static final float[] SKP_TIER_AT = {0.15f, 0.55f};
	static final String[] SKP_TIERS = {"slow", "mid", "fast"};
	/** Seconds of each whoosh proper (the sun's, then the moon's, slow, middle and fast), and to its peak. The files run {@code SKP_TAIL} past. */
	static final float[][] SKP_D = {{3.0f, 1.2f, 0.5f}, {4.0f, 1.6f, 0.7f}};
	static final float[][] SKP_L = {{1.2f, 0.48f, 0.19f}, {1.7f, 0.7f, 0.28f}};
	static final float SKP_TAIL = 0.45f;
	/** How far each piece runs into the next one's (equal gain). */
	static final float SKP_OV = 0.08f;
	static final int SKP_VARIANTS = 3;
	/** Blocks out the pieces are, and the most the sky's arc is allowed to carry them from overhead. */
	static final float SKP_R = 600.0f;
	static final float SKP_ARC = (float) Math.PI / 3.0f;
	/**
	 * Seconds each whoosh is begun early: the game starts a sound on its next tick, and the ear takes the middle of the swell, a little
	 * past the file's loudest moment, for when it goes over (measured against the sky in a recording: 0.13 late). The owner approved the sound
	 * only after it matched the sky: keep this lead, or measure it again.
	 */
	static final float SKP_EARLY = 0.12f;
	/** No whoosh peaks before the takeover or after this (the settle is heard on its own from 47.4); none for a sky all but stopped. */
	static final float SKP_LAST = 46.9f;
	static final float SKP_SLOWEST = 0.012f;

	static int skpTier(float speed) {
		return speed < SKP_TIER_AT[0] ? 0 : speed < SKP_TIER_AT[1] ? 1 : 2;
	}

	/** Slightly higher with the speed within a file, and never two exactly alike. */
	static float skpPitch(float speed, int tier, int k) {
		float x = Math.max(speed / SKP_REF[tier], 1.0e-3f);
		float p = (float) Math.pow((double) x, 0.25);
		return Math.max(0.85f, Math.min(p, 1.2f)) * (1.0f + 0.03f * (float) Math.sin((double) ((float) k * 2.399f)));
	}

	/** Where each of the three pieces of a whoosh starts in its file, and how long it is (the last runs to the file's end): {start, length} each. */
	static float[][] skpPieces(int kind, int tier) {
		float d = SKP_D[kind][tier], l = SKP_L[kind][tier];
		float b1 = l - 0.18f * d, b2 = l + 0.18f * d;
		return new float[][] {{0.0f, b1 + SKP_OV}, {b1, b2 - b1 + SKP_OV}, {b2, d + SKP_TAIL - b2}};
	}

	/** The sun's and moon's passes of a sky that fired as {@code sky} for a player at {@code me}: three pieces to a pass. */
	static List<Plan.Ev> skyPasses(Laser laser, float[] sky, double[] me, SkyTurn turn) {
		List<Plan.Ev> out = new ArrayList<>();
		if (sky[2] <= 0.0f) {
			return out;
		}
		float a0 = sky[0];
		float pi = (float) Math.PI;
		float tau = (float) (2.0 * Math.PI);
		FloatFn angle = t -> a0 + turn.at(t, a0)[0];
		FloatFn speed = t -> (turn.at(t + 0.03f, a0)[0] - turn.at(t - 0.03f, a0)[0]) / 0.06f / tau;
		// (the first half turn the sun has not already made at the takeover, then each, scanned for and found to a millisecond)
		int k = (int) Math.floor(a0 / pi) + 1;
		float t = OS_GO;
		while (true) {
			float target = (float) k * pi;
			while (t < SKP_LAST && angle.at(t) < target) {
				t += 0.02f;
			}
			if (t >= SKP_LAST) {
				break;
			}
			float lo = t - 0.02f, hi = t;
			for (int s = 0; s < 22; s++) {
				float mid = 0.5f * (lo + hi);
				if (angle.at(mid) < target) {
					lo = mid;
				} else {
					hi = mid;
				}
			}
			float peak = 0.5f * (lo + hi);
			float sp = speed.at(peak);
			if (sp >= SKP_SLOWEST) {
				int kind = Math.floorMod(k, 2) == 1 ? 1 : 0;
				int tier = skpTier(sp);
				float pitch = skpPitch(sp, tier, k);
				int variant = Math.floorMod(Math.floorDiv(k, 2), SKP_VARIANTS);
				float lead = SKP_L[kind][tier];
				float[][] pieces = skpPieces(kind, tier);
				for (int seg = 0; seg < 3; seg++) {
					float off = pieces[seg][0], len = pieces[seg][1];
					// (where the body is as this piece plays: the sky's angle then, from overhead, held to the arc)
					float midT = peak + (off + 0.5f * len - lead) / pitch;
					// (the middle piece holds the loudest moment: straight over)
					float away = seg == 1 ? 0.0f : Math.max(-SKP_ARC, Math.min(angle.at(midT) - target, SKP_ARC));
					double[] at = {me[0] + (double) (-(float) Math.sin(away) * SKP_R), me[1] + 1.6 + (double) ((float) Math.cos(away) * SKP_R), me[2]};
					String name = "sky_pass_" + (kind == 0 ? "sun" : "moon") + "_" + SKP_TIERS[tier] + variant + "_" + seg;
					out.add(atPoint(Math.max(peak - SKP_EARLY - (lead - off) / pitch, 0.0f), laser.sound(name), at, pitch));
				}
			}
			k++;
			t = peak;
		}
		return out;
	}
}
