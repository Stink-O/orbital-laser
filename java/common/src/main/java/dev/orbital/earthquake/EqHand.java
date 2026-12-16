package dev.orbital.earthquake;

import dev.orbital.OrbitalMod;
import dev.orbital.Plan;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import dev.orbital.util.SoundMath;

/**
 * The Earthquake's per-tick hand on the server: what lib.rs does each tick for it in the Rust (it is not in the Rust's plan, so the
 * parity dump has none). The walk (EqRide: the plate under the firer, the hand-over before the land at rest goes in under them, the
 * carry, its state sent to their client), the land's walker (where they really stand: the chunks round them go in last), the dust's
 * ground grid given to the pass once the world has answered (EqGround), and the falling trees' and slabs' sounds once the land has
 * found them (`eq_tree_cues`, `eq_slab_cues`).
 */
final class EqHand implements Plan.HandTick {
	private final EqPlates pl;
	private EqRide ride;
	private boolean held = true;
	private int treesHeard = -1;
	private boolean slabsHeard;
	private final List<EqSounds.Cue> cues = new ArrayList<>();
	private boolean ended;
	private boolean endedIn;

	private final double[] me;

	EqHand(EqPlates pl, boolean terrain, double[] me) {
		this.pl = pl;
		this.me = me.clone();
		this.ride = new EqRide(pl);
	}

	@Override
	public void tick(float t, double[] at, Plan.HandEnv env) {
		EqLand.walker(new double[] {at[0], at[2]});
		EqLand.note(t);
		int[] words = EqGround.take(t);
		if (words != null) {
			env.words(EqGround.EQ_H, words);
		}
		cue(t, at, env);
		if (ride == null) {
			// (the walk over: the client is still told when the land is all in, which it holds the old land for: EqClient)
			boolean in = EqLand.landIn();
			if (!ended || in != endedIn) {
				ended = true;
				endedIn = in;
				env.send(new EqNet.Ride(t, EqRide.View.NONE, true, in, me));
			}
			return;
		}
		if (ride.over(t)) {
			let(env);
			return;
		}
		boolean swapped = t >= EqPlates.EQ_REST && EqLand.landIn();
		EqRide.Tick o = ride.tick(t, at, held, env.flying(), swapped, EqLand::chunkDue);
		if (o.shift != null) {
			// (handed over: the view's offset gone and the player put where they were seen, together)
			env.send(new EqNet.Ride(t, ride.view(), false, EqLand.landIn(), me));
			boolean ok = env.shift(o.shift[0], o.shift[1], o.shift[2]);
			dev.orbital.Log.detail(OrbitalMod.LOGGER, String.format(Locale.ROOT, "earthquake: the player handed over at %.2f s, put %.2f %.2f %.2f where they were seen%s", t,
					o.shift[0], o.shift[1], o.shift[2], ok ? "" : " (could not be)"));
		}
		if (o.throwWith != null) {
			env.release(o.throwWith[0], o.throwWith[1], o.throwWith[2]);
		}
		if (!o.cmds.isEmpty()) {
			env.cmds(o.cmds);
		}
		held = o.carry == null || env.carry(o.carry[0], o.carry[1], o.carry[2], 0.0f);
		env.send(new EqNet.Ride(t, ride.view(), false, EqLand.landIn(), me));
	}

	/** The walk over (or the strike stopped): let go, the view back where they are. */
	private void let(Plan.HandEnv env) {
		if (ride == null) {
			return;
		}
		float[] d = ride.setDown();
		if (d != null) {
			env.release(d[0], d[1], d[2]);
		}
		ride = null;
		EqLand.walker(null);
		env.send(new EqNet.Ride(0.0f, EqRide.View.NONE, true, EqLand.landIn(), me));
	}

	/** The trees' and slabs' sounds, once the land has found them, for where the firer is then; played as they come due. */
	private void cue(float t, double[] at, Plan.HandEnv env) {
		double[] ear = {at[0], at[1] + 1.6, at[2]};
		EqTrees.Published p = EqTrees.now();
		if (p != null && p.count() != treesHeard) {
			treesHeard = p.count();
			cues.addAll(EqSounds.treeCues(p.trees(), ear));
			List<EqTrees.EqSlab> slabs = EqTrees.slabsNow();
			if (!slabsHeard && slabs != null && !slabs.isEmpty()) {
				slabsHeard = true;
				cues.addAll(EqSounds.slabCues(slabs, ear));
			}
			cues.sort((a, b) -> EqUtil.cmp(a.t(), b.t()));
		}
		List<String> play = new ArrayList<>();
		while (!cues.isEmpty() && cues.get(0).t() <= t) {
			Plan.SoundFrom f = cues.remove(0).sound();
			double[] s = SoundMath.soundFromLine(ear, f.from(), f.to());
			float v = f.volume() * SoundMath.bandWeight(f.band(), s[3]);
			if (v > 0.002f) {
				play.add("playsound " + f.event() + " block @s " + Plan.num(s[0]) + " " + Plan.num(s[1]) + " " + Plan.num(s[2]) + " " + Plan.num(v) + " "
						+ Plan.num(f.pitch()));
			}
		}
		if (!play.isEmpty()) {
			env.cmds(play);
		}
	}

	@Override
	public void stop(Plan.HandEnv env) {
		let(env);
		EqLand.walker(null);
		EqGround.clear();
	}
}
