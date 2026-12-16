package dev.orbital.client;

import dev.orbital.client.platform.ClientPlatform;
import dev.orbital.client.platform.ClientEvents;
import dev.orbital.Net;
import dev.orbital.SettingsNet;
import dev.orbital.nuke.NkGeo;
import dev.orbital.payload.PlGeo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * The follow camera (`/orbital follow on`, the wheel's FOLLOW switch): an orbit round the Nuke's or the Payload's bomb, the Horizon
 * version's follow.rs. The player's own mouse sets the angle: the camera sits `distance` blocks from the bomb straight back along the
 * way the player looks, so turning the view orbits it, the bomb staying in the middle of the picture. It never turns the view and
 * never teleports during the shot; it only moves the player, as the game moves a player itself: a kick to their velocity at the
 * start of each client tick (as the Horizon fork's `world.push-player` adds one on the client), so the game's own movement carries
 * them and its frame interpolation draws it smoothly. The kick is worked out from where they are and how they moved on the tick
 * before, to land them on the orbit's next point, the game's drag and gravity (or flight's) taken off; at most VMAX blocks a tick
 * on any axis.
 *
 * <p>The camera keeps to the land already loaded round where the player stood: until the bomb comes within REACH (440 blocks,
 * level) of them the view is their own; then it flies out to the orbit (JOIN seconds), rides it down, backs off as the burst nears
 * (never inside the blast), orbits the fireball and the cloud, and at the end the player is put back where they stood, their view
 * kept (the server teleports them: `SettingsNet.FollowBack`). The strike's own shoves are left out while it moves them (NetClient).
 *
 * <p>Runs on the client because the player's movement is the client's: the server only hears where they went. Only the player who
 * fired follows (the server tells them the seed of the strike just fired, `lastseed`, right after it tells them of the strike).
 */
public final class FollowCam {
	private FollowCam() {}

	/** How near the bomb comes (level, from where the player stood) before the camera leaves them for it. */
	static final double REACH = 440.0;
	/** How long the flight out to the orbit takes. */
	static final double JOIN = 1.6;
	/** The player's eyes over their feet. */
	static final double EYE = 1.62;
	/** The most one kick may give, and the most kicks a tick. */
	static final double KICK = 3.9;
	static final int KICKS = 30;
	/** The fastest the camera moves the player, blocks a tick on any axis. */
	static final double VMAX = 24.0;

	/** How the orbit backs off for each bomb (follow.rs's Shot): see the Rust for each number. */
	record Shot(double safeFrom, double safeBy, double safe, double grow, double settle, double low, double high, double floor, double end) {}

	static final Shot NUKE = new Shot(2.6, 0.3, 380.0, 1.3, 22.0, 12.0, 200.0, 10.0, 40.0);
	static final Shot PAYLOAD = new Shot(1.6, 0.2, 170.0, 1.25, 18.0, 4.0, 90.0, 8.0, 32.0);

	/**
	 * A bomb the camera can follow: its laser, when it shows and when it bursts (its plan's own clock: NkGeo, PlGeo), where it is at
	 * a time for a strike's seed and the player's place (its plan's own path), and how the orbit backs off for it. The one place the
	 * client reads those lasers' bomb paths; a laser with a FOLLOW CAMERA row on the wheel (uplink/LaserUi.follows) has one
	 * (FollowCamTest).
	 */
	record Bomb(dev.orbital.Laser laser, double seen, double hit, PathOf path, Shot shot) {}

	/** A bomb's path for a strike with this seed, the player firing at `rel` from the target's ground: its place at a time, from there. */
	@FunctionalInterface
	interface PathOf {
		java.util.function.DoubleFunction<double[]> of(float seed, double[] rel);
	}

	/** Every bomb the camera follows (follow.rs's Shot::nuke and Shot::payload, with the plans' NK_SEEN/NK_HIT, PL_SEEN/PL_HIT). */
	static final List<Bomb> BOMBS = List.of(
			new Bomb(dev.orbital.Laser.NUKE, NkGeo.NK_SEEN, NkGeo.NK_HIT, (seed, rel) -> new NkGeo(seed, rel)::pos, NUKE),
			new Bomb(dev.orbital.Laser.PAYLOAD, PlGeo.PL_SEEN, PlGeo.PL_HIT, (seed, rel) -> new PlGeo(seed, rel)::pos, PAYLOAD));

	/** Laser `index`'s bomb (Net.StrikeFx.laser), or null for a laser with none to follow. */
	static Bomb bombOf(int index) {
		for (Bomb b : BOMBS) {
			if (b.laser().index() == index) {
				return b;
			}
		}
		return null;
	}

	/** The bomb's path (strike.rs's BombPath): its points every `dt` from `seen` to `hit`, the target's ground, how the orbit backs off. */
	record Path(double[][] pts, double dt, double seen, double hit, double[] ground, Shot shot) {
		/** Laser `index`'s bomb for a strike at block (bx, by, bz) with this seed, the player firing at `me`; null for any other laser. */
		static Path of(int index, int bx, int by, int bz, float seed, double[] me) {
			Bomb b = bombOf(index);
			if (b == null) {
				return null;
			}
			double[] ground = {bx + 0.5, by + 1.0, bz + 0.5};
			double[] rel = {me[0] - ground[0], me[1] - ground[1], me[2] - ground[2]};
			double dt = 0.01, seen = b.seen(), hit = b.hit();
			java.util.function.DoubleFunction<double[]> pos = b.path().of(seed, rel);
			int n = (int) Math.round((hit - seen) / dt);
			double[][] pts = new double[n + 1][];
			for (int i = 0; i <= n; i++) {
				double[] p = pos.apply(seen + dt * i);
				pts[i] = new double[] {p[0] + ground[0], p[1] + ground[1], p[2] + ground[2]};
			}
			return new Path(pts, dt, seen, hit, ground, b.shot());
		}

		double[] bomb(double t) {
			double u = Math.max(0.0, Math.min(pts.length - 1, (t - seen) / dt));
			int i = Math.min((int) Math.floor(u), Math.max(0, pts.length - 2));
			return lerp(pts[i], pts[Math.min(i + 1, pts.length - 1)], u - i);
		}
	}

	static double[] add(double[] a, double[] b, double k) {
		return new double[] {a[0] + b[0] * k, a[1] + b[1] * k, a[2] + b[2] * k};
	}

	static double[] sub(double[] a, double[] b) {
		return add(a, b, -1.0);
	}

	static double[] lerp(double[] a, double[] b, double k) {
		return add(a, sub(b, a), k);
	}

	static double len(double[] a) {
		return Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
	}

	/** 0 to 1 from `a` to `b`, eased in and out with no jerk at either end. */
	static double ease(double a, double b, double t) {
		double x = Math.max(0.0, Math.min(1.0, (t - a) / (b - a)));
		return x * x * x * (x * (6.0 * x - 15.0) + 10.0);
	}

	/** The way yaw and pitch look (the game's: yaw 0 looks along +z, 90 along -x; pitch 90 straight down). */
	static double[] look(float yaw, float pitch) {
		double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
		return new double[] {-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p)};
	}

	/** The player's motion as the game works it out after it moves them: the air's drag, and gravity, or in flight 0.6 of it kept. */
	static double[] drag(double[] v, boolean flying) {
		return new double[] {v[0] * 0.91, flying ? v[1] * 0.6 : (v[1] - 0.08) * 0.98, v[2] * 0.91};
	}

	/**
	 * The controller that moves the player (follow.rs's Drive): a kick to their velocity each tick, worked out from where they are
	 * and how they moved on the tick before so they are where they should be a tick later.
	 */
	static final class Drive {
		double[] last, moved;
		double[] kick = new double[3], velocity = new double[3];
		boolean flying;

		/** The kicks (blocks a tick, each within KICK) that take a player standing at `feet` by `want` over the next tick. */
		List<double[]> kicks(double[] feet, double[] want) {
			if (last != null) {
				double[] m = sub(feet, last);
				double[] had = add(velocity, kick, 1.0);
				if (m[0] == 0.0 && m[1] == 0.0 && m[2] == 0.0 && len(had) > 1e-3) {
					// (held still while their chunk wasn't ready: what they had kept, the kick on top)
					velocity = had;
					moved = null;
				} else {
					if (moved != null) {
						double fly = drag(moved, true)[1] + kick[1];
						double fall = drag(moved, false)[1] + kick[1];
						if (Math.abs(fly - fall) > 0.03) {
							flying = Math.abs(m[1] - fly) < Math.abs(m[1] - fall);
						}
					}
					velocity = drag(m, flying);
					moved = m;
				}
			}
			last = feet;
			double[] total = want.clone();
			double fast = Math.max(Math.abs(total[0]), Math.max(Math.abs(total[1]), Math.abs(total[2])));
			if (fast > VMAX) {
				for (int i = 0; i < 3; i++) {
					total[i] *= VMAX / fast;
				}
			}
			double[] k = sub(total, velocity);
			double most = KICK * KICKS;
			double big = Math.max(Math.abs(k[0]), Math.max(Math.abs(k[1]), Math.abs(k[2])));
			if (big > most) {
				for (int i = 0; i < 3; i++) {
					k[i] *= most / big;
				}
			}
			kick = k;
			int n = Math.max(1, (int) Math.ceil(Math.min(big, most) / KICK));
			List<double[]> out = new ArrayList<>(n);
			for (int i = 0; i < n; i++) {
				out.add(new double[] {k[0] / n, k[1] / n, k[2] / n});
			}
			return out;
		}
	}

	/** One follow (follow.rs's Follow). */
	static final class Follow {
		final Path path;
		final Shot shot;
		final double distance;
		final double[] feet0;
		final double join;
		double[] from;
		final Drive drive = new Drive();

		Follow(Path path, double[] feet, double distance) {
			this.path = path;
			this.shot = path.shot();
			this.distance = Math.max(dev.orbital.Settings.FOLLOW_MIN, Math.min(dev.orbital.Settings.FOLLOW_MAX, distance));
			this.feet0 = feet;
			// (the camera leaves the player once the bomb is within REACH of them, level; at the latest well before it bursts)
			double latest = path.hit() - shot.safeFrom() - JOIN;
			double j = latest;
			for (double t = path.seen(); t < latest; t += 0.05) {
				double[] b = path.bomb(t);
				if (Math.hypot(b[0] - feet[0], b[2] - feet[2]) <= REACH) {
					j = t;
					break;
				}
			}
			this.join = j;
		}

		/** What the camera orbits at strike time `t`: the bomb, then the fireball rising into the cloud. */
		double[] centre(double t) {
			if (t < path.hit()) {
				return path.bomb(t);
			}
			double[] burst = path.bomb(path.hit());
			double k = ease(path.hit(), path.hit() + shot.settle(), t);
			return new double[] {burst[0], path.ground()[1] + shot.low() + (shot.high() - shot.low()) * k, burst[2]};
		}

		/** The orbit's distance at `t`: backing off as the burst nears, further as the cloud climbs. */
		double reach(double t) {
			double h = path.hit();
			double safe = Math.max(shot.safe(), distance);
			double d = distance + (safe - distance) * ease(h - shot.safeFrom(), h - shot.safeBy(), t);
			return d * (1.0 + (shot.grow() - 1.0) * ease(h, h + shot.settle(), t));
		}

		/** Where the eye goes at `t`, the player looking along `dir`: back from what it orbits, over the ground. */
		double[] orbit(double t, double[] dir) {
			double[] e = add(centre(t), dir, -reach(t));
			e[1] = Math.max(e[1], path.ground()[1] + shot.floor());
			return e;
		}

		boolean over(double t) {
			return t >= shot.end();
		}

		/** One tick: the kicks so the player standing at `feet`, looking along `dir`, is where the orbit is a tick later. */
		List<double[]> tick(double t, double[] feet, double[] dir) {
			if (t < join) {
				return List.of();
			}
			if (from == null) {
				from = add(feet, new double[] {0.0, EYE, 0.0}, 1.0);
			}
			double next = t + 0.05;
			double[] eye = lerp(from, orbit(next, dir), ease(join, join + JOIN, next));
			double[] want = sub(sub(eye, new double[] {0.0, EYE, 0.0}), feet);
			return drive.kicks(feet, want);
		}
	}

	/** The strike last told of (Net.StrikeFx), and when (System.currentTimeMillis). */
	private static Net.StrikeFx told;
	private static long toldAt;
	/** The follow under way, the strike it is for, and that strike's clock (seconds) as this client keeps it. */
	private static Follow following;
	private static int strikeId;
	private static double clock;
	private static boolean clockHeard;

	/** Whether the camera is moving the player now (the strike's shoves are left out then). */
	public static boolean active() {
		return following != null && clock >= following.join;
	}

	static void register() {
		ClientEvents.TICK_START.register(mc -> tick());
		ClientEvents.DISCONNECT.register(mc -> {
			following = null;
			told = null;
		});
	}

	/** A strike was told of (OrbitalClient): kept, in case it is this player's own (`fired`). */
	static void told(Net.StrikeFx fx) {
		told = fx;
		toldAt = System.currentTimeMillis();
	}

	/** The strike's clock (NetClient: Net.StrikeClock). */
	static void clock(int id, int tick) {
		if (following == null || id != strikeId) {
			return;
		}
		if (tick == Net.StrikeClock.ENDED) {
			stop();
			return;
		}
		clock = tick * 0.05;
		clockHeard = true;
	}

	/** This player fired the strike just told of: followed, if FOLLOW is on and it has a bomb. */
	static void fired() {
		Net.StrikeFx fx = told;
		LocalPlayer p = Minecraft.getInstance().player;
		if (!ClientState.follow || fx == null || p == null || System.currentTimeMillis() - toldAt > 2000) {
			return;
		}
		stop(); // (a follow under way ends first: back where they stood)
		Path path = Path.of(fx.laser(), fx.bx(), fx.by(), fx.bz(), fx.seed(), new double[] {fx.meX(), fx.meY(), fx.meZ()});
		if (path == null) {
			return;
		}
		following = new Follow(path, new double[] {p.getX(), p.getY(), p.getZ()}, ClientState.followDistance);
		strikeId = fx.id();
		clock = fx.offset();
		clockHeard = false;
		dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, "orbital: follow camera on strike {}: joins at {} s, {} blocks out", strikeId,
				String.format(java.util.Locale.ROOT, "%.2f", following.join), following.distance);
	}

	/** The follow under way ended (its strike over or stopped, FOLLOW turned off): the player back where they stood, their view kept. */
	public static void stop() {
		Follow f = following;
		following = null;
		if (f != null && f.from != null && ClientPlatform.CLIENT.canSend(SettingsNet.FollowBack.TYPE)) {
			ClientPlatform.CLIENT.send(new SettingsNet.FollowBack(f.feet0[0], f.feet0[1], f.feet0[2]));
		}
	}

	private static void tick() {
		Follow f = following;
		if (f == null) {
			return;
		}
		// (the clock as the server last said it; a tick on if it said nothing since)
		if (!clockHeard) {
			clock += 0.05;
		}
		clockHeard = false;
		if (f.over(clock)) {
			stop();
			return;
		}
		LocalPlayer p = Minecraft.getInstance().player;
		if (p == null || p.isSpectator()) {
			return;
		}
		List<double[]> kicks = f.tick(clock, new double[] {p.getX(), p.getY(), p.getZ()}, look(p.getYRot(), p.getXRot()));
		if (kicks.isEmpty()) {
			return;
		}
		Vec3 v = p.getDeltaMovement();
		for (double[] k : kicks) {
			v = v.add(k[0], k[1], k[2]);
		}
		p.setDeltaMovement(v);
		if (v.y > 0.0) {
			p.setOnGround(false); // (off the ground, as a push that throws them up)
		}
		p.fallDistance = 0.0;
	}
}
