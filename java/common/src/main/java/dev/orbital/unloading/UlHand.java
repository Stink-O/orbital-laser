package dev.orbital.unloading;

import dev.orbital.Net;
import dev.orbital.OrbitalMod;
import dev.orbital.Plan;
import dev.orbital.world.Columns;
import java.util.Arrays;
import java.util.Locale;
import net.minecraft.server.level.ServerLevel;

/**
 * What the Unloading does to the firer each tick, beside its plan (lib.rs's `void_tick` and the anchor's part of `tick`): the anchor
 * the sky's plates keep clear of (`UlAnchor`: its thirteen words in the pass's table, sent on each tick they change), and, with the
 * terrain and KNOCKBACK both on, the void's carry (`UlVoid`: caught, slowed, drawn up, carried to the last chunk and put down).
 * `Strike` starts it with the strike (a `Plan.HandTick`, as the World Eater's hook is, though not from the plan: the Rust's plan has
 * neither).
 */
public final class UlHand implements Plan.HandTick {
	private final UlAnchor anchor;
	private final UlVoid carry;
	private final boolean turn;
	private int[] sent;
	private boolean held = true;
	private boolean carrying;
	private boolean over;

	private UlHand(UlAnchor anchor, UlVoid carry, boolean turn) {
		this.anchor = anchor;
		this.carry = carry;
		this.turn = turn;
	}

	/**
	 * The hook of a strike at block (bx, by, bz) fired from `me`: `carried`, whether the void may take the firer (the terrain and
	 * KNOCKBACK both on); `turn`, whether their view may be brought round (`/orbital carryview`). The last chunk's columns' ground is
	 * asked of the world here, for where the void puts them down (lib.rs's `ground::ask` as it fires).
	 */
	public static UlHand start(ServerLevel level, int bx, int by, int bz, float shaderSeed, double[] me, boolean carried, boolean turn) {
		UlVoid v = null;
		if (carried) {
			int tag = Columns.newTag();
			UlGeo geo = new UlGeo(bx, by, bz, shaderSeed, tag);
			Columns.survey(level, tag, geo.topColumns());
			v = new UlVoid(geo, me);
		}
		return new UlHand(new UlAnchor(bx, bz), v, turn);
	}

	@Override
	public void tick(float t, double[] at, Plan.HandEnv env) {
		int ticks = Math.round(t * 20.0f);
		// the anchor, a tick on: its words in the pass's table, sent when they change (and over the first ticks, whatever: the
		// plan's table goes in over them a tick after it fires)
		int[] w = anchor.tick(ticks, new double[] {at[0], at[1] + 1.62, at[2]});
		if (sent == null || ticks <= 3 || !Arrays.equals(sent, w)) {
			env.words(UlAnchor.ULA_WORD, w);
			sent = w;
		}
		if (carry == null || over) {
			return;
		}
		double ts = (double) ticks * 0.05;
		if (carry.over(ts)) {
			over = true;
			return;
		}
		UlVoid.Tick o = carry.tick(ts, at, held, env.flying(), env.yaw(), turn);
		// (put down: a throw while carried is what the game lets them go with, out of flight)
		if (o.throwV != null) {
			env.release(o.throwV[0], o.throwV[1], o.throwV[2]);
			carrying = false;
			dev.orbital.Log.detail(OrbitalMod.LOGGER, String.format(Locale.ROOT, "unloading: the void put the player down at %.1f %.1f %.1f, %.2f s in", at[0], at[1], at[2], ts));
		}
		if (!o.cmds.isEmpty()) {
			env.cmds(o.cmds);
			dev.orbital.Log.detail(OrbitalMod.LOGGER, String.format(Locale.ROOT, "unloading: the void caught the player at %.1f %.1f %.1f, %.2f s in", at[0], at[1], at[2], ts));
		}
		// (the game's answer: whether the carry held them; sneak held half a second breaks free)
		if (o.carry != null) {
			held = env.carry(o.carry[0], o.carry[1], o.carry[2], o.turn);
			carrying = true;
		} else {
			held = true;
			if (carrying && o.throwV == null) {
				// (broken free: a player who may fly goes back into flight)
				env.endCarry();
			}
			carrying = false;
		}
		for (Object[] s : o.sounds) {
			env.send(new Net.StrikeSound((String) s[0], (Float) s[1], (Float) s[2]));
		}
	}

	/** The strike is over, or stopped with them in its hands: let go out of flight (Resistance V spares the fall). */
	@Override
	public void stop(Plan.HandEnv env) {
		if (carry != null && carry.lifted() && carrying) {
			float[] v = carry.setDown();
			env.release(v[0], v[1], v[2]);
			carrying = false;
		}
	}
}
