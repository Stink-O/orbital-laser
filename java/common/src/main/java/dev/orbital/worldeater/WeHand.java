package dev.orbital.worldeater;

import dev.orbital.OrbitalMod;
import dev.orbital.Plan;
import dev.orbital.worldeater.WeCatch.Catch;
import dev.orbital.worldeater.WeWorld.Live;
import dev.orbital.worldeater.WeWorld.Pending;
import dev.orbital.worldeater.WeWorld.Shove;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import dev.orbital.util.RustMath;

/**
 * The strike's per-tick hook (worldeater.rs's `WeHand`, the Rust's `Act::Hand`): samples where the player is, makes the knockback as each
 * front reaches them, and carries a swallowed player. (The Rust's hand light, which darkens the hand inside the worm, is off there
 * and not ported.)
 */
final class WeHand implements Plan.HandTick {
	private final Live live;
	/** When the way of a held-back carry may next be cut again; the world's bottom (bedrock's top) it never cuts into. */
	private double recut;
	private final int floor;
	/** How long after a catch lets go the guard watches. */
	private static final double GUARD_T = 8.0;

	WeHand(Live live, int floor) {
		this.live = live;
		this.floor = floor;
	}

	static void catchLog(String text) {
		dev.orbital.Log.detail(OrbitalMod.LOGGER, "worldeater catch: {}", text);
	}

	/** lib.rs's knockback, as the Nuke's: out from under `from` and up, as hard as `knock_share` says. */
	private static float[] knockback(Shove s, double[] at) {
		double dx = at[0] - s.from()[0], dz = at[2] - s.from()[2];
		double d = Math.hypot(dx, dz);
		float kf = Plan.knockShare(d, (float) s.reach());
		if (kf < 0.03f) {
			return null;
		}
		double ux = d > 0.5 ? dx / d : 0.0, uz = d > 0.5 ? dz / d : 1.0;
		double k = kf;
		return new float[] {(float) (ux * s.out() * k), (float) (s.up() * (0.35 + 0.65 * Math.min(k, 1.0))), (float) (uz * s.out() * k)};
	}

	@Override
	public void tick(float tf, double[] at, Plan.HandEnv env) {
		double t = tf;
		Live l = live;
		l.samples.addLast(new double[] {t, at[0], at[1], at[2]});
		while (l.samples.size() > 21) {
			l.samples.pollFirst();
		}
		// (a catch due: made if they are still there, else called off)
		if (l.pending != null && t >= l.pending.catchh.tClose) {
			Pending p = l.pending;
			l.pending = null;
			double[] a = p.at;
			if (Math.hypot(at[0] - a[0], at[2] - a[2]) <= p.within && at[1] > a[1] - 70.0 && at[1] < a[1] + 90.0) {
				catchLog(String.format("jaws shut at %.2f: the player at %.1f %.1f %.1f, %d track steps, spat at %.2f", t, at[0], at[1], at[2], p.catchh.track.size(), p.catchh.tSpit));
				l.catchh = p.catchh;
				l.held = true;
			} else {
				catchLog(String.format("called off at %.2f: the player at %.1f %.1f %.1f, %.1f from the hole", t, at[0], at[1], at[2], Math.hypot(at[0] - a[0], at[2] - a[2])));
				l.calledOff = true;
			}
		}
		boolean inside = l.catchh != null && !l.catchh.done;
		// (the fronts' knockback, none while they are inside it)
		List<float[]> pushes = new ArrayList<>();
		for (Iterator<Shove> it = l.shoves.iterator(); it.hasNext();) {
			Shove s = it.next();
			if (s.t() > t) {
				continue;
			}
			if (l.knock && !inside) {
				float[] v = knockback(s, at);
				if (v != null) {
					pushes.add(v);
				}
			}
			it.remove();
		}
		if (!pushes.isEmpty()) {
			float[] v = pushes.get(0);
			env.push(v[0], v[1], v[2]);
		}
		boolean held = l.held;
		if (l.catchh != null && l.catchh.done) {
			guard(t, at, env);
			return;
		}
		Catch c = l.catchh;
		if (c == null || c.done) {
			return;
		}
		// (held back inside (the land in the way): the way from where they are to where the track will be in half a second cut again, at most twice a second)
		if (t > c.tClose + WeCatch.SWALLOW && t < c.tFree() && WePlan.dist(c.target(t), at) > 8.0 && t >= recut) {
			recut = t + 0.5;
			double[] to = c.target(t + 0.5);
			int n = (int) RustMath.maxMin(Math.ceil(WePlan.dist(to, at) / 4.0), 1.0, 12.0);
			List<String> cmds = new ArrayList<>();
			for (int i = 0; i < n; i++) {
				double f0 = (double) i / n, f1 = (double) (i + 1) / n;
				double[] p0 = {at[0] + (to[0] - at[0]) * f0, at[1] + (to[1] - at[1]) * f0, at[2] + (to[2] - at[2]) * f0};
				double[] p1 = {at[0] + (to[0] - at[0]) * f1, at[1] + (to[1] - at[1]) * f1, at[2] + (to[2] - at[2]) * f1};
				int[] lo = {WeUtil.i32(Math.floor(Math.min(p0[0], p1[0]))) - 1, WeUtil.i32(Math.floor(Math.min(p0[1], p1[1]))) - 1, WeUtil.i32(Math.floor(Math.min(p0[2], p1[2]))) - 1};
				int[] hi = {WeUtil.i32(Math.floor(Math.max(p0[0], p1[0]))) + 1, WeUtil.i32(Math.floor(Math.max(p0[1], p1[1]))) + 2, WeUtil.i32(Math.floor(Math.max(p0[2], p1[2]))) + 1};
				int lo1 = Math.max(lo[1], floor + 1);
				cmds.add(i, "fill " + (lo[0] - 1) + " " + (lo1 - 1) + " " + (lo[2] - 1) + " " + (hi[0] + 1) + " " + (hi[1] + 1) + " " + (hi[2] + 1) + " minecraft:tuff replace minecraft:water");
				cmds.add("fill " + lo[0] + " " + lo1 + " " + lo[2] + " " + hi[0] + " " + hi[1] + " " + hi[2] + " minecraft:air");
			}
			catchLog(String.format("%.2f: held back %.1f off the track at %.1f %.1f %.1f: its way cut again", t, WePlan.dist(c.target(t), at), at[0], at[1], at[2]));
			env.cmds(cmds);
		}
		// (nothing picked up while carried: items lying where the carry passes would unlock recipes, the game's toast in the throat)
		if (c.inside(t) && Math.floorMod(Math.round((t - c.tClose) / 0.05), 5L) == 0) {
			env.cmds(List.of("execute at @s run kill @e[type=minecraft:item,distance=..6]"));
		}
		WeCatch.CarryTick o = c.tick(t, at, held);
		boolean done = c.done;
		if (Math.floorMod(Math.round((t - c.tClose) / 0.05), 10L) == 0) {
			double[] w = c.target(t);
			catchLog(String.format("%.2f: target %.1f %.1f %.1f, the player at %.1f %.1f %.1f (%.1f off)", t, w[0], w[1], w[2], at[0], at[1], at[2], WePlan.dist(w, at)));
		}
		if (c.freed) {
			catchLog(String.format("broken free at %.2f at %.1f %.1f %.1f", t, at[0], at[1], at[2]));
		} else if (o.throwV != null) {
			catchLog(String.format("spat out at %.2f from %.1f %.1f %.1f, thrown %.2f %.2f %.2f", t, at[0], at[1], at[2], o.throwV[0], o.throwV[1], o.throwV[2]));
			if (o.cmds.stream().anyMatch(x -> x.contains("run tp @s"))) {
				double[] e = c.spitEnd();
				catchLog(String.format("NOT where the arc ends (%.1f %.1f %.1f, %.1f off): put on the land there (a last resort: something held the carry back)", e[0], e[1], e[2], WePlan.dist(e, at)));
			}
		}
		if (o.throwV != null) {
			env.release(o.throwV[0], o.throwV[1], o.throwV[2]);
		}
		if (!o.cmds.isEmpty()) {
			env.cmds(o.cmds);
		}
		if (done) {
			l.released = new double[] {t, at[0], at[1], at[2]};
		}
		if (l.released != null && l.released[0] + 4.0 > t && l.released[0] + 3.95 <= t) {
			catchLog(String.format("4 s after the release the player is at %.1f %.1f %.1f", at[0], at[1], at[2]));
		}
		if (o.carry != null) {
			l.held = env.carry(o.carry[0], o.carry[1], o.carry[2], o.turn);
		} else {
			l.held = true;
			if (done) {
				env.endCarry();
			}
		}
	}

	/**
	 * For GUARD_T after a catch lets them go: if they are over one of this strike's holes and falling, or down in it, put them on the
	 * land past its reach, so a let-go never ends in a hole.
	 */
	private void guard(double t, double[] at, Plan.HandEnv env) {
		Live l = live;
		if (l.released == null) {
			return;
		}
		if (t > l.released[0] + GUARD_T) {
			return;
		}
		double[] prev = l.samples.size() >= 2 ? l.samples.stream().skip(l.samples.size() - 2).findFirst().get() : null;
		boolean falling = prev != null && prev[2] > at[1] + 0.05;
		double[] hit = null;
		for (double[] h : l.holes) {
			if (Math.hypot(at[0] - h[0], at[2] - h[2]) < h[3] && (falling || at[1] < h[1] - 1.0)) {
				hit = h;
				break;
			}
		}
		if (hit == null) {
			return;
		}
		double d = Math.hypot(at[0] - hit[0], at[2] - hit[2]);
		double[] way = d > 1.0 ? new double[] {(at[0] - hit[0]) / d, (at[2] - hit[2]) / d} : l.catchh != null ? l.catchh.dir : new double[] {1.0, 0.0};
		double[] p = {hit[0] + way[0] * (hit[3] + 6.0), hit[2] + way[1] * (hit[3] + 6.0)};
		catchLog(String.format("%.2f: the player over hole at %.0f %.0f (falling: %b, at %.1f %.1f %.1f): put on the land at %.1f %.1f", t, hit[0], hit[2], falling, at[0], at[1], at[2], p[0], p[1]));
		l.samples.clear();
		env.cmds(List.of(WeCatch.onLand(p[0], p[1]), "effect give @s[gamemode=!creative,gamemode=!spectator] minecraft:resistance 10 4 true"));
	}

	/** The strike over (stopped, or ended) while they are still inside: put on the land beside the hole, not left in it. */
	@Override
	public void stop(Plan.HandEnv env) {
		Catch c = live.catchh;
		if (c != null && !c.done) {
			double[] p = {c.axis[0] + c.dir[0] * (WeHunt.KNOT_GAP * 0.55), c.axis[1] + 2.0, c.axis[2] + c.dir[1] * (WeHunt.KNOT_GAP * 0.55)};
			env.cmds(List.of(String.format(java.util.Locale.ROOT, "tp @s %.2f %.2f %.2f", p[0], p[1], p[2]),
					"effect give @s[gamemode=!creative,gamemode=!spectator] minecraft:slow_falling 10 0 true",
					"effect give @s[gamemode=!creative,gamemode=!spectator] minecraft:resistance 15 4 true"));
		}
	}
}
