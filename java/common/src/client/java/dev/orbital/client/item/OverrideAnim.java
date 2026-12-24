package dev.orbital.client.item;

import dev.orbital.DesignatorItem;
import java.util.Map;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;

/**
 * The Orbital Override's motion, one state a holder: stepped once a tick (springs, so things overshoot a little and settle,
 * and nothing snaps when the button is let go), read every frame between the last two ticks (partial ticks). The item's
 * parts (OverrideModel), the first-person hand (OverrideFx.firstPerson), the holder's arm (OverrideArmMixin) and the line into
 * the sky (OverrideBeamMixin) all read the same state, so they move together, for the holder and for everyone who sees them.
 */
public final class OverrideAnim {
	private OverrideAnim() {}

	/** How long after the fire the line into the sky lasts, and the parts stay hot (ticks). */
	public static final float BEAM_TICKS = 24f, HOT_TICKS = 44f;
	/** How many ticks the first-person lift takes going up (-Dorbital.override.liftTicks, to try others). */
	static final float LIFT_TICKS = Float.parseFloat(System.getProperty("orbital.override.liftTicks", "7"));

	static final class State {
		// now, and a tick ago (p*)
		float raise, charge, open, recoil, plunger, spin, heat, slider, cap, press;
		float pRaise, pCharge, pOpen, pRecoil, pPlunger, pSpin, pHeat, pSlider, pCap, pPress;
		float raiseV, openV, recoilV, plungerV, spinV, capV;
		/** The first-person lift: up on its own eased curve (liftT ticks in, from liftFrom), back down on the raise's spring. */
		float lift, pLift, liftV, liftT = -1f, liftFrom;
		/** Ticks since the fire, or -1; ticks since the laser changed, or -1. */
		float fireAge = -1f, swAge = -1f;
		int rgb = -1, rgbFrom = -1;
		boolean left, using, charging;
		/** Was an Override in the hand at the last step? */
		boolean held;
		long seen;
	}

	/** What a frame reads. */
	public static final class Pose {
		/** 0 down, 1 raised (overshoots a little); 0..1 the hold; the rails' spread; the kick at the fire. */
		public float raise, charge, open, recoil;
		/** The first-person lift, 0 down, 1 up: eased in and out going up (no overshoot), the raise's spring coming down. */
		public float lift;
		/** The pommel drawn out, the collar's turn (degrees), the heat after a fire (1 falling to 0), the clamps' height 0..1. */
		public float plunger, spin, heat, slider;
		/** The tip caps' jump, the trigger pressed, ticks since the fire or -1, the pinch as the laser changes (0..1..0). */
		public float cap, press, fireAge, pinch;
		/** Ticks since the laser changed in the hand, or -1 (OverrideSwap); the colour it changed from. */
		public float swap = -1f;
		public int rgbFrom;
		public boolean left, using, charging;
		public int rgb;
	}

	private static final Map<Integer, State> STATES = new java.util.concurrent.ConcurrentHashMap<>(); // (EntityCulling's thread asks beamActive)
	private static final Pose REST = new Pose();
	static {
		REST.fireAge = -1f;
		REST.rgb = OverrideFx.DEFAULT_RGB;
	}
	private static long tickNo;

	static void clear() {
		STATES.clear();
		OverrideSounds.clear(); // [sound]
	}

	/** Once a client tick, before the players are stepped. */
	static void beginTick() {
		tickNo++;
		STATES.values().removeIf(s -> tickNo - s.seen > 100);
		OverrideSounds.tick(); // [sound]
	}

	/** One holder's step: are they holding the button on an Override, for how many ticks, and the loaded laser's colour. */
	static void step(Player p, boolean holding, boolean using, int t, int rgb) {
		State s = STATES.get(p.getId());
		if (s == null) {
			if (!holding) {
				return;
			}
			s = new State();
			s.rgb = rgb;
			STATES.put(p.getId(), s);
		}
		s.seen = tickNo;
		s.pRaise = s.raise;
		s.pLift = s.lift;
		s.pCharge = s.charge;
		s.pOpen = s.open;
		s.pRecoil = s.recoil;
		s.pPlunger = s.plunger;
		s.pSpin = s.spin;
		s.pHeat = s.heat;
		s.pSlider = s.slider;
		s.pCap = s.cap;
		s.pPress = s.press;
		boolean fired = using && t >= DesignatorItem.HOLD_TICKS;
		boolean charging = using && !fired;
		if (using) {
			s.left = (p.getUsedItemHand() == InteractionHand.OFF_HAND) ^ (p.getMainArm() == HumanoidArm.LEFT);
		}
		if (using && !s.using) {
			OverrideSounds.raise(p); // [sound] the button goes down: the charge's swell starts
		} else if (!using && s.charging) {
			OverrideSounds.release(p); // [sound] let go before it fired
		}
		if (using && t == DesignatorItem.HOLD_TICKS) {
			// the fire: everything gets its kick at once
			OverrideSounds.fire(p); // [sound]
			s.fireAge = 0f;
			s.heat = 1f;
			s.recoilV += 0.62f;
			s.openV += 0.34f;
			s.capV += 0.55f;
			s.spinV += 42f;
		} else if (s.fireAge >= 0f) {
			s.fireAge += 1f;
			if (s.fireAge > HOT_TICKS) {
				s.fireAge = -1f;
			}
		}
		// the hold itself: exact while it charges, sinking back eased when let go early, gone at the fire
		if (charging) {
			s.charge = Math.min(1f, t / (float) DesignatorItem.HOLD_TICKS);
			// [sound] lights 1..3 stepping on (a hook: silent, the charge's swell carries the hold)
			for (int i = 1; i < 4; i++) {
				if (s.pCharge < OverrideModel.lightAt(i) && s.charge >= OverrideModel.lightAt(i)) {
					OverrideSounds.chargeStep(p, i);
				}
			}
		} else if (fired) {
			s.charge = 0f;
		} else {
			s.charge = Math.max(0f, s.charge - 0.045f - s.charge * 0.16f);
		}
		// the clamps ride the arc up; after the fire they hang at the top a moment, then run back down
		float sliderTo = charging ? s.charge : (s.fireAge >= 0f && s.fireAge < 5f) ? 1f : fired ? 0f : s.charge;
		s.slider = charging ? s.charge : s.slider + (sliderTo - s.slider) * 0.3f;
		// springs (a step a tick): the raise, the rails' spread, the kick, the pommel, the tip caps
		float raiseTo = using ? 1f : 0f;
		s.raiseV = (s.raiseV + (raiseTo - s.raise) * 0.27f) * 0.52f;
		s.raise += s.raiseV;
		// the first-person lift (the owner, 2026-12-03): going up, a smootherstep over LIFT_TICKS from wherever it was, so it starts
		// gently and settles without overshoot; let go, the same spring as the raise brings it back down
		if (using) {
			if (s.liftT < 0f) {
				s.liftT = 0f;
				s.liftFrom = s.lift;
			}
			s.liftT += 1f;
			float u = Math.min(1f, s.liftT / LIFT_TICKS);
			s.lift = s.liftFrom + (1f - s.liftFrom) * u * u * u * (u * (u * 6f - 15f) + 10f);
			s.liftV = 0f;
		} else {
			s.liftT = -1f;
			s.liftV = (s.liftV + (0f - s.lift) * 0.27f) * 0.52f;
			s.lift += s.liftV;
		}
		float openTo = charging ? 0.12f + 0.5f * s.charge : fired ? 0.2f : 0f;
		s.openV = (s.openV + (openTo - s.open) * 0.3f) * 0.6f;
		s.open += s.openV;
		s.recoilV = (s.recoilV - s.recoil * 0.3f) * 0.56f;
		s.recoil += s.recoilV;
		float plungerTo = charging ? s.charge : 0f;
		s.plungerV = (s.plungerV + (plungerTo - s.plunger) * (charging ? 0.4f : 0.55f)) * 0.55f;
		s.plunger += s.plungerV;
		if (!using && s.fireAge < 0f && s.pPlunger > 0.06f && s.plunger <= 0.06f) {
			OverrideSounds.partClick(p, OverrideSounds.Part.SEAT); // [sound] the pommel home after a let-go (silent: a hook)
		} else if (s.fireAge >= 5f && s.pSlider > 0.05f && s.slider <= 0.05f) {
			OverrideSounds.partClick(p, OverrideSounds.Part.SEAT); // [sound] the clamps back down after a fire (silent: a hook)
		}
		s.capV = (s.capV - s.cap * 0.28f) * 0.66f;
		s.cap += s.capV;
		// the collar winds up with the hold and runs down after
		float spinTo = charging ? 5f + 30f * s.charge : 0f;
		s.spinV += (spinTo - s.spinV) * (charging ? 0.22f : 0.07f);
		s.spin += s.spinV;
		if (s.spin > 3600f) {
			s.spin -= 3600f;
			s.pSpin -= 3600f;
		}
		s.heat *= 0.935f;
		s.press += ((using ? 1f : 0f) - s.press) * 0.6f;
		// the laser changed in the hand: the swap's small motion. Only while it is held and was held a tick ago: with the item
		// put away the colour read here is no laser's (so every time it was taken out again the swap played, half hidden under
		// the game's own equip, and the item drifted up a second time after it had arrived), and a laser picked while it was
		// away is simply there when it comes back.
		boolean swapped = holding && s.held && s.rgb != rgb;
		if (swapped) {
			// (the swap's own motion is the parts', OverrideSwap: nothing is kicked here, the hand keeps still)
			s.rgbFrom = s.rgb;
			s.swAge = 0f;
		} else if (s.swAge >= 0f) {
			s.swAge += 1f;
			if (s.swAge > OverrideSwap.TICKS) {
				s.swAge = -1f;
			}
		}
		if (holding) {
			s.rgb = rgb;
		}
		if (s.swAge == OverrideSwap.BEAT) {
			OverrideSounds.switchLaser(p); // [sound] on the swap's beat: the clamps slam home, the new colour lands
		}
		s.using = using;
		s.charging = charging;
		s.held = holding;
	}

	/** Is this holder charging, or is their line into the sky showing? (Any thread.) */
	public static boolean beamSoon(int id) {
		State s = STATES.get(id);
		return s != null && (s.using || s.fireAge >= 0f && s.fireAge < BEAM_TICKS);
	}

	/** Is the line into the sky showing for this holder? */
	public static boolean beamActive(int id) {
		State s = STATES.get(id);
		return s != null && s.fireAge >= 0f && s.fireAge < BEAM_TICKS;
	}

	/** The state of the holder with this entity id at this frame (rest when they have none). `pt`: the partial tick. */
	public static Pose sample(int id, float pt) {
		State s = STATES.get(id);
		if (s == null) {
			return REST;
		}
		Pose v = new Pose();
		v.raise = s.pRaise + (s.raise - s.pRaise) * pt;
		v.lift = s.pLift + (s.lift - s.pLift) * pt;
		v.charge = s.pCharge + (s.charge - s.pCharge) * pt;
		v.open = s.pOpen + (s.open - s.pOpen) * pt;
		v.recoil = s.pRecoil + (s.recoil - s.pRecoil) * pt;
		v.plunger = s.pPlunger + (s.plunger - s.pPlunger) * pt;
		v.spin = s.pSpin + (s.spin - s.pSpin) * pt;
		v.heat = s.pHeat + (s.heat - s.pHeat) * pt;
		v.slider = s.pSlider + (s.slider - s.pSlider) * pt;
		v.cap = s.pCap + (s.cap - s.pCap) * pt;
		v.press = s.pPress + (s.press - s.pPress) * pt;
		v.fireAge = s.fireAge < 0f ? -1f : s.fireAge + pt;
		v.pinch = 0f;   // (the old swap, a dip and a twist of the whole item, is gone: OverrideSwap moves the parts instead)
		v.swap = s.swAge < 0f ? -1f : s.swAge + pt;
		v.rgbFrom = s.rgbFrom;
		v.left = s.left;
		v.using = s.using;
		v.charging = s.charging;
		v.rgb = s.rgb;
		return v;
	}

	/** Which way the fire's light leaves, to try them side by side: -Dorbital.override.beam=bolt (the default), echo or snap. */
	private static final String BEAM = System.getProperty("orbital.override.beam", "bolt");

	/** How many bolts a fire has. */
	public static int bolts() {
		return BEAM.equals("echo") || BEAM.equals("snap") ? 2 : 1;
	}

	/**
	 * Bolt `n` of a fire at `age` ticks after it: {its tail, its head, its width}, tail and head as shares of the whole way up
	 * (0 the lens, 1 far out of sight), or null when it isn't showing. The head runs up fast; a moment later the tail lets go of
	 * the lens and follows, so the bolt is a length of light going away, not a line held on the item.
	 * echo: a second, thinner bolt just after. snap: the line holds a moment, then parts: most of it goes up, a stub drops
	 * back into the lens.
	 */
	public static float[] bolt(float age, int n) {
		if (BEAM.equals("snap")) {
			float hold = 2.6f;
			if (n == 0) {
				float head = easeOut(age / 3f), tail = age < hold ? 0.004f * smooth((age - hold + 1f)) : 0.004f + (float) Math.pow((age - hold) / 6f, 2.0);
				return tail >= head ? null : new float[] {tail, head, 1.15f - 0.45f * smooth(age / 6f)};
			}
			// (the stub: from the lens up a little way, dropping back)
			float top = 0.004f * (1f - smooth((age - hold) / 2.5f));
			return age < hold || top <= 0.0001f ? null : new float[] {0f, top, 0.8f};
		}
		float t = age - (n == 0 ? 0f : 3.2f);
		if (t < 0f) {
			return null;
		}
		float head = easeOut(t / 3.2f);
		float tail = t < 1.2f ? 0f : (float) Math.pow((t - 1.2f) / 14f, 2.0);
		if (tail >= head) {
			return null;
		}
		float w = (n == 0 ? 1.25f - 0.5f * smooth(t / 5f) : 0.5f) * (1f - smooth((t - 8f) / (BEAM_TICKS - 8f)));
		return new float[] {tail, head, w};
	}

	/** x eased in and out, 0..1. */
	public static float smooth(float x) {
		x = Math.max(0f, Math.min(1f, x));
		return x * x * (3 - 2 * x);
	}

	/** Fast out, slow to rest. */
	public static float easeOut(float x) {
		x = 1f - Math.max(0f, Math.min(1f, x));
		return 1f - x * x * x;
	}
}
