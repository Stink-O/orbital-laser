package dev.orbital;

import dev.orbital.util.SoundMath;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * A strike's plan as it is made: strike.rs's `Plan` (the laser, the events so far, the random numbers, the target block) and the
 * helpers every laser's plan shares, writing the same commands, sounds and shakes the Rust's do. The numbers in a command are
 * written as the Rust writes them (`num`, `f1`, `f2`). A sound is a `playsound` command and a shake an `@shake` one, which
 * Strike sends on as the Rust's Act::Sound and Act::Shake.
 */
public final class Plan {
	/**
	 * One event at time t: a command (`cmd`), a stage worked out when it is due (`job`), or one of the actions below
	 * (`act`). Exactly one of the three is set.
	 */
	public record Ev(float t, String cmd, Supplier<List<Ev>> job, Act act) {
		public Ev(float t, String cmd, Supplier<List<Ev>> job) {
			this(t, cmd, job, null);
		}
	}

	/** What an event does other than run a command or a stage (the Rust mod's `Act` variants the port carries). */
	public sealed interface Act permits Edit, Read, Survey, Words, Table, Spare, Shove, Hand, SoundFrom {}

	/**
	 * A sound played where it is made (the Rust's Act::SoundFrom, the Earthquake's): along the line from `from` to `to` (a fault; one
	 * point when they are the same), at the point strike.rs's `sound_from_line` gives for where the firer is as it starts, as loud as
	 * `band_weight` says of `band` (the distances over which this file of an event's near, mid and far ones fades in and out).
	 */
	public record SoundFrom(String event, double[] from, double[] to, float volume, float pitch, float[] band) implements Act {}

	/** Blocks changed at once, straight into the world's chunks (`world.BlockEdits`), on time. */
	public record Edit(Blocks blocks) implements Act {}

	/**
	 * The blocks of these columns round their tops, asked of the world (`world.Columns`) as query `tag`: `below` under the
	 * top of each (its WORLD_SURFACE height) and `above` from it up. `xz` holds x0, z0, x1, z1, ... The stages after it read
	 * the answer with `Columns.get(tag)` once it is in.
	 */
	public record Read(int tag, int[] xz, int below, int above) implements Act {}

	/**
	 * The ground under these columns (MOTION_BLOCKING_NO_LEAVES heights), asked of the world as query `tag` (`xz` as in
	 * Read): the stages after it read it with `Columns.ground(tag)` once it is answered.
	 */
	public record Survey(int tag, int[] xz) implements Act {}

	/** Words of the table the strike's screen pass reads, from word `index` on, sent to the players drawing it. */
	public record Words(int index, int[] words) implements Act {}

	/** All of the table the pass reads, from word 0 (the words past it kept), sent to the players drawing it. */
	public record Table(int[] words) implements Act {}

	/**
	 * A command for when the budget is to spare, after everything else queued and after the strike's block edits are in
	 * (the forceload removes wait on it).
	 */
	public record Spare(String cmd) implements Act {}

	/**
	 * The player thrown by a blast's front (the Rust's Act::Shove): straight out from `from` (its middle) at `out` blocks a
	 * tick and up at `up`, as hard as `knockShare` says for where they are then (all of it within a third of `reach`, none
	 * past it); then they fall back under gravity.
	 */
	public record Shove(double fx, double fy, double fz, float out, float up, float reach) implements Act {}

	/**
	 * A per-tick hook for the rest of the strike (the Rust's Act::Hand, whose `HandLight::tick` the World Eater uses to sample the
	 * player, knock them back, carry them): `tick` runs every server tick of the strike with the strike's seconds and where the
	 * firer's feet are; `stop` once when the strike ends or is stopped. The hand's light (`frame`) is off in the Rust and not ported.
	 */
	public record Hand(HandTick hook) implements Act {}

	/** What a Hand hook can do to the firer: the fork's carry-player, push-player and commands run as them. */
	public interface HandEnv {
		/** Carry them (x, y, z) blocks this tick, turning their view `turn` degrees; true if the carry held them. */
		boolean carry(float x, float y, float z, float turn);

		void push(float x, float y, float z);

		/** Commands run as the firer. */
		void cmds(List<String> commands);

		boolean flying();

		/** An end to a carry, back into flight for a player who may fly. */
		void endCarry();

		/** The carry ends with a throw (what the game lets them go with, blocks a tick): out of flight. */
		void release(float x, float y, float z);

		/** Words of the table the strike's pass reads, from word `index` on (the Earthquake's ground grid, once answered). */
		default void words(int index, int[] words) {}

		/** The fork's `world.shift-player`: the firer moved (x, y, z) blocks at once, keeping their motion; false if it could not be. */
		default boolean shift(double x, double y, double z) {
			return false;
		}

		/** The firer's view's yaw, degrees (the Unloading's void brings it round as it puts them down). */
		default double yaw() {
			return 0.0;
		}

		/** The firer's view's pitch, degrees, down positive (the Plasma's beam goes after what they look at). */
		default double pitch() {
			return 0.0;
		}

		/** A packet of the laser's own to the firer's client (the Earthquake's walk). */
		default void send(net.minecraft.network.protocol.common.custom.CustomPacketPayload payload) {}

		/** A jolt of the firer's camera now, as a plan's @shake (gathered with the tick's others). */
		default void shake(float strength, float seconds) {}

		/** Whether the firer is still here: alive, and in the world the strike is in (a hand lets go of one who is not). */
		default boolean here() {
			return true;
		}
	}

	public interface HandTick {
		void tick(float t, double[] at, HandEnv env);

		void stop(HandEnv env);

		/** Whether the strike's land stays held while this hand is set (Strike's early release waits for it): true unless the hand says it is done with the land. */
		default boolean keepsLand() {
			return true;
		}
	}

	/** The strike's clock (seconds) as the tick that is working the stages began; 0 outside a game (strike.rs's `clock()`). */
	public static volatile float clock;

	/** As `later`, ahead of the stages already waiting (the Rust's Act::Soon): here a stage like any other. */
	public void soon(float at, Consumer<Plan> f) {
		later(at, f);
	}

	/** How much of a shove reaches a player `d` blocks out from its middle (strike.rs's `knock_share`). */
	public static float knockShare(double d, float reach) {
		double r = Math.max(reach, 1.0f);
		double u = Math.max(0.0, Math.min(1.0, (d - r / 3.0) / (r * 2.0 / 3.0)));
		double close = 1.0 + 0.125 * Math.max(0.0, 1.0 - d / (r / 3.0));
		return (float) (close * (1.0 - u * u * (3.0 - 2.0 * u)));
	}

	public void act(float t, Act a) {
		ev.add(new Ev(t, null, null, a));
	}

	public void blocks(float t, Blocks b) {
		if (!b.isEmpty()) {
			act(t, new Edit(b));
		}
	}

	public final Laser laser;
	/** The events made so far, in the order made (a plan sorts them by time as it ends, as the Rust's does). */
	public final List<Ev> ev = new ArrayList<>(256);
	public final Rng rng;
	public final int bx, by, bz;

	public Plan(Laser laser, Rng rng, int bx, int by, int bz) {
		this.laser = laser;
		this.rng = rng;
		this.bx = bx;
		this.by = by;
		this.bz = bz;
	}

	/**
	 * Work out part of the plan only when it is due (at `at`, a little before its first event): its own Plan, its random
	 * numbers seeded from this one's next draw, its events sorted by time (strike.rs's `later`).
	 */
	public void later(float at, Consumer<Plan> f) {
		Laser l = laser;
		int x = bx, y = by, z = bz;
		long seed = (long) (rng.next() * 9.0e15);
		ev.add(new Ev(at, null, () -> {
			Plan p = new Plan(l, new Rng(seed), x, y, z);
			f.accept(p);
			p.ev.sort(BY_TIME);
			return p.ev;
		}));
	}

	/** Events in time order; a sort keeps the order made among those at the same time (the Rust's `sort_by(total_cmp)`). */
	public static final java.util.Comparator<Ev> BY_TIME = (a, b) -> Float.compare(a.t(), b.t());

	// ---- numbers as the Rust writes them ----

	/**
	 * The Rust's `{}` of an f64: the shortest decimal that reads back as the number, no exponent, a whole number without its
	 * `.0` (Java's own would write 1.0E-7 or 1.0E7, which a command cannot read). A negative zero is written 0.
	 */
	public static String num(double v) {
		if (v == 0.0) {
			return "0";
		}
		String s = Double.toString(v);
		if (s.indexOf('E') >= 0) {
			if (!Double.isFinite(v)) {
				return s;
			}
			return new BigDecimal(s).stripTrailingZeros().toPlainString();
		}
		return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
	}

	/** The Rust's `{:.1}`: the number's exact value to one place, a tie to the even digit (String.format would round it up). */
	public static String f1(double v) {
		return fixed(v, 1);
	}

	/** The Rust's `{:.2}`, as `f1`. */
	public static String f2(double v) {
		return fixed(v, 2);
	}

	/** 10 to the places (one to three: the plans write no more). */
	private static final double[] SCALE = {1.0, 10.0, 100.0, 1000.0};
	private static final long[] UNIT = {1, 10, 100, 1000};

	/**
	 * `v` to `places` places as the Rust writes it: the exact binary value rounded half to even, a minus sign kept on a value that
	 * rounds to zero. Done in whole numbers where the scaled value is clearly off a tie (nearly always); else exactly.
	 */
	static String fixed(double v, int places) {
		double s = v * SCALE[places];
		double a = Math.abs(s);
		if (a < 1.0e15) {
			double fl = Math.floor(a), frac = a - fl;
			// (the product is off by at most half an ulp of it: well clear of a half, the rounding is certain)
			if (Math.abs(frac - 0.5) > 4.0 * Math.ulp(a)) {
				long k = (long) fl + (frac > 0.5 ? 1 : 0);
				return digits(k, places, Math.copySign(1.0, v) < 0);
			}
		} else if (Double.isNaN(v) || Double.isInfinite(v)) {
			return v > 0 ? "inf" : v < 0 ? "-inf" : "NaN";
		}
		String r = new BigDecimal(v).setScale(places, RoundingMode.HALF_EVEN).toPlainString();
		return Math.copySign(1.0, v) < 0 && !r.startsWith("-") ? "-" + r : r;
	}

	private static String digits(long k, int places, boolean negative) {
		StringBuilder b = new StringBuilder(24);
		if (negative) {
			b.append('-');
		}
		long unit = UNIT[places];
		b.append(k / unit).append('.');
		long f = k % unit;
		for (long u = unit / 10; u > 1 && f < u; u /= 10) {
			b.append('0');
		}
		return b.append(f).toString();
	}

	/** The Rust's `f64::round`: a half away from zero (Java's Math.round takes a negative half up, towards zero). */
	public static long round(double v) {
		return v < 0 ? -Math.round(-v) : Math.round(v);
	}

	/** The Rust's `r2`: a point's coordinate to two places, as the plans write the target in their commands. */
	public static double r2(double v) {
		return round(v * 100.0) / 100.0;
	}

	/** The seed of the random numbers of a plan at block (x, y, z), the same as the Rust's for the same spot. */
	public static long seedAt(int x, int y, int z) {
		return (long) x * 73_856_093L ^ (long) z * 19_349_663L ^ (long) y;
	}

	/** How far (x, y, z) is from the player at `me`. */
	public static double dist(double x, double y, double z, double[] me) {
		double dx = x - me[0], dy = y - me[1], dz = z - me[2];
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	/** Seconds a sound takes to reach the player at `me` from (x, y, z): about 343 blocks a second (strike.rs's `sound_from`). */
	public static float late(double x, double y, double z, double[] me) {
		return (float) (dist(x, y, z, me) / 343.0);
	}

	/**
	 * A block thrown from `pos` (its coordinates as written) at (vx, vy, vz) blocks a tick, falling where it lands: the Rust's
	 * `summon minecraft:falling_block` with its motion to three places, the block state as Minecraft 26.3 reads it (`fallingState`).
	 */
	public static String summonFalling(String pos, String block, double vx, double vy, double vz) {
		return "summon minecraft:falling_block " + pos + " {BlockState:" + fallingState(block) + ",Time:1,DropItem:0b,Motion:[" + fixed(vx, 3) + "d,"
				+ fixed(vy, 3) + "d," + fixed(vz, 3) + "d]}";
	}

	/** `then`, run on the ground at column (x, z): `~ ~ ~` is the first air block over the surface. */
	public static String surf(int x, int z, String then) {
		return "execute positioned " + x + " 0 " + z + " positioned over motion_blocking_no_leaves run " + then;
	}

	/**
	 * A block state as a falling block's `BlockState` NBT takes it on Minecraft 26.3: the block's name for its default state
	 * (`"minecraft:dirt"`), or `{id:"minecraft:oak_log",properties:{axis:"x"}}` (the old `{Name:...}` form no longer loads).
	 */
	public static String fallingState(String block) {
		int b = block.indexOf('[');
		if (b < 0) {
			return "\"" + block + "\"";
		}
		StringBuilder props = new StringBuilder();
		for (String kv : block.substring(b + 1, block.length() - 1).split(",")) {
			String[] p = kv.split("=", 2);
			if (props.length() > 0) {
				props.append(',');
			}
			props.append(p[0].trim()).append(":\"").append(p[1].trim()).append('"');
		}
		return "{id:\"" + block.substring(0, b) + "\",properties:{" + props + "}}";
	}


	public void at(float t, String cmd) {
		ev.add(new Ev(t, cmd, null));
	}

	/** A sound's volume out of 10 as the game takes it (at most 1, as the Rust's), written as an f32 widened. */
	private static String vol(float v) {
		return num(Math.min(v / 10.0f, 1.0f));
	}

	/** A vanilla sound in the player's ears, `vol` out of 10 (the Rust's Act::Sound with no point). */
	public void sound(float t, String name, float vol, double pitch) {
		at(t, "playsound minecraft:" + name + " master @s ~ ~ ~ " + vol(vol) + " " + f2(pitch));
	}

	/**
	 * A vanilla sound out of the impact, `vol` out of 10: heard there (out to about 64 blocks at 10) and fading with distance,
	 * like the ground breaking (the Rust's `ground_sound`: four times the volume, at the middle of the target block).
	 */
	public void groundSound(float t, String name, float vol, double pitch) {
		at(t, "playsound minecraft:" + name + " block @a " + num(bx + 0.5) + " " + num(by + 0.5) + " " + num(bz + 0.5) + " "
				+ num(Math.min(vol / 10.0f, 1.0f) * 4.0f) + " " + f2(pitch));
	}

	/** One of the laser's own sounds, in the player's ears (`Laser.sound`). */
	public void csound(float t, String role, float vol, float pitch) {
		at(t, "playsound " + laser.sound(role) + " master @s ~ ~ ~ " + vol(vol) + " " + f2(pitch));
	}

	/**
	 * How much of a blast's jolt reaches the player `d` blocks off: all of it close by, a third at 300 blocks (strike.rs's
	 * `falloff`; the game squares a jolt's strength, so a third is a faint tremor).
	 */
	public static float falloff(double d) {
		return SoundMath.falloff(d);
	}

	/** A jolt of the camera, `strength` 0 to 1 fading over `seconds` (the Rust's Act::Shake; Strike gathers a tick's). */
	public void shake(float t, float strength, float seconds) {
		// (to two places, a tie to the even digit, as the Rust's `{:.2}`: String.format took a strength of exactly 0.125, the
		// Supervolcano's far shake, to 0.13 where the Rust's is 0.12)
		at(t, "@shake " + f2(Math.max(0f, Math.min(1f, strength))) + " " + f2(Math.max(0.05f, Math.min(30f, seconds))));
	}

	/** A flash over the player's screen: colour, how strong, and its fade in, hold and fade out (seconds); dimmer far off (Strike). */
	public void flash(float t, int rgb, float alpha, float fadeIn, float hold, float fadeOut) {
		at(t, "@flash " + rgb + " " + f2(alpha) + " " + f2(fadeIn) + " " + f2(hold) + " " + f2(fadeOut));
	}

	// ---- the shared crater: discs as fills ----

	/**
	 * A rough circle of radius `r` round the target as a few rectangles (x0, z0, x1, z1): neighbouring rows share one fill, each
	 * group as wide as its rows' mean half-width, made rough by one draw each (drawn even when `rough` is 0, as the Rust's).
	 */
	public List<int[]> rects(int r, double rough) {
		int n = 2 * r + 1;
		int groups = (int) Math.min(n, 3 + Math.round(r * 0.6));
		List<int[]> out = new ArrayList<>(groups);
		for (int g = 0; g < groups; g++) {
			int lo = g * n / groups, hi = (g + 1) * n / groups;
			if (lo == hi) {
				continue;
			}
			double sum = 0.0;
			for (int i = lo; i < hi; i++) {
				int dz = i - r;
				sum += Math.sqrt(Math.max(r * r - dz * dz, 0));
			}
			int hw = (int) (sum / (hi - lo) * (1.0 + rng.uniform(-rough, rough)) + 0.5);
			out.add(new int[] {bx - hw, bz + lo - r, bx + hw, bz + hi - 1 - r});
		}
		return out;
	}

	/** Each rectangle as one fill from `yLo` to `yHi`, grown by `grow` all round; only over `replace` if given. */
	public static List<String> fills(List<int[]> rs, int yLo, int yHi, String block, String replace, int grow) {
		String tail = replace == null ? " " + block : " " + block + " replace " + replace;
		List<String> out = new ArrayList<>(rs.size());
		for (int[] q : rs) {
			out.add(fill(q[0] - grow, yLo, q[1] - grow, q[2] + grow, yHi, q[3] + grow, tail));
		}
		return out;
	}

	/**
	 * As `fills`, but only the ends of each row (and the first and last rows whole): the wall of a dug disc, to line it without
	 * visiting the inside, which is about to be air anyway.
	 */
	public static List<String> edgeFills(List<int[]> rs, int yLo, int yHi, String block, String replace, int grow) {
		String tail = " " + block + " replace " + replace;
		List<String> out = new ArrayList<>(rs.size() * 2);
		int last = rs.size() - 1;
		for (int i = 0; i <= last; i++) {
			int[] q = rs.get(i);
			int za = q[1] - (i == 0 ? grow : 0), zb = q[3] + (i == last ? grow : 0);
			if (i == 0 || i == last || q[2] - q[0] <= 4 * grow + 2) {
				out.add(fill(q[0] - grow, yLo, za, q[2] + grow, yHi, zb, tail));
			} else {
				out.add(fill(q[0] - grow, yLo, za, q[0] + grow, yHi, zb, tail));
				out.add(fill(q[2] - grow, yLo, za, q[2] + grow, yHi, zb, tail));
			}
		}
		return out;
	}

	private static String fill(int x0, int y0, int z0, int x1, int y1, int z1, String tail) {
		return "fill " + x0 + " " + y0 + " " + z0 + " " + x1 + " " + y1 + " " + z1 + tail;
	}

	/** A rough disc of radius `r` round the target from `yLo` to `yHi` as fills. */
	public List<String> disc(int r, int yLo, int yHi, String block, double rough, String replace) {
		return fills(rects(r, rough), yLo, yHi, block, replace, 0);
	}

	/**
	 * Everything left standing over a blast of radius `r`, from `y0` up to the sky: a laser comes down from orbit, so no mountain
	 * is left hanging over its crater. On the spare block budget (Spare), in bands of 20 (a fill's cap).
	 */
	public void clearAbove(float t, int r, int y0, int sky, double rough) {
		for (int y = y0; y <= sky; y += 20) {
			for (String c : disc(r, y, Math.min(y + 19, sky), "minecraft:air", rough, null)) {
				act(t, new Spare(c));
			}
		}
	}

	private static final int[] PATCH = {1, 1, 2};

	/** Patches of the laser's other lining blocks over the fused wall at radius `r`. */
	public void mottle(int r, int yLo, int yHi, float t, int n) {
		String prim = laser.lining()[0].block();
		for (int i = 0; i < n; i++) {
			double a = rng.uniform(0.0, 2.0 * Math.PI);
			int x = bx + (int) round(Math.cos(a) * (r + 1));
			int z = bz + (int) round(Math.sin(a) * (r + 1));
			int s = PATCH[Math.min((int) (rng.next() * 3), 2)];
			String blk = rng.weighted(laser.lining(), 1);
			at(t + 0.05f, fill(x - s, yLo - 1, z - s, x + s, yHi, z + s, " " + blk + " replace " + prim));
		}
	}

	/** What the ground round a dug disc may be, to be fused into the lining (anything else, a player's build, is left). */
	private static final String[] NATURAL = {"#minecraft:base_stone_overworld", "#minecraft:dirt", "#minecraft:sand", "minecraft:gravel",
			"minecraft:clay", "#minecraft:terracotta", "minecraft:blackstone", "minecraft:smooth_basalt", "minecraft:smooth_quartz",
			"minecraft:calcite", "#minecraft:coal_ores", "#minecraft:iron_ores", "#minecraft:copper_ores"};

	/** Fuse the ground round a disc into the laser's lining (walls and the ledge under them), then dig the disc out. */
	public void dig(int r, int yLo, int yHi, float t, double rough, int grow) {
		String prim = laser.lining()[0].block();
		List<int[]> rs = rects(r, rough);
		for (String tag : NATURAL) {
			for (String c : fills(rs, yLo - 1, yHi, prim, tag, grow)) {
				at(t - 0.05f, c);
			}
		}
		for (String c : fills(rs, yLo, yHi, "minecraft:air", null, 0)) {
			at(t, c);
		}
	}
}
