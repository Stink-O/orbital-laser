package dev.orbital.client.item;

import dev.orbital.OrbitalSounds;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;

/**
 * The Orbital Override's own sounds, small and in the hand, under the strikes' (assets/orbitallaser/sounds/override/, shaped
 * from real CC0 recordings by java/tools/sounds/override_samples.py, credited in docs/SOUND-CREDITS.md; levels beside the
 * game's spyglass, crossbow loading and iron armour). Four of them, the spark gap's: steel rails with an arc between them.
 *
 * <ul>
 *   <li>charge: a low swell under the hold (the bed, a loop whose level and pitch follow the charge every tick);</li>
 *   <li>fire: one weighty hit on the kick;</li>
 *   <li>release: a soft settle when the button is let go before the fire;</li>
 *   <li>switch: one quiet sound when the loaded laser changes.</li>
 * </ul>
 * The parts otherwise move silently: the press itself, the charge's steps and a part seating make no sound of their own
 * (chargeStep and partClick are kept as hook points, silent).
 *
 * <p>Every call is made where the animation (OverrideAnim.step) has the thing happen, from the same
 * state it moves the parts with, so the sounds stay on the picture whatever its timings become: one sound an action. All
 * positional at the holder (others hear them within 16 blocks, the fire 24), in the Players volume.
 */
public final class OverrideSounds {
	private OverrideSounds() {}

	/**
	 * The model, with its own set (the sounds.json events "override.spark.*"). The REMOTE and its "override.remote.*" set were
	 * removed on 2026-12-06: the Override is always the spark gap.
	 */
	public enum Model {
		SPARK("spark");

		final String key;

		Model(String key) {
			this.key = key;
		}
	}

	/** A part the animation reports moving on its own (partClick: silent since round 2, the hook kept). */
	public enum Part {
		/** A part coming home and seating: the spark gap's pommel after a let-go, its clamps back down after a fire. */
		SEAT
	}

	/** Which model a holder's Override is: the spark gap (a hook point, kept should another look come). */
	public static Function<Player, Model> model = p -> Model.SPARK;

	private static final Map<Integer, Bed> BEDS = new HashMap<>();
	private static final RandomSource RANDOM = RandomSource.create();

	/** The hold starts (the button goes down): no sound of its own, it starts the charge's swell (the bed). */
	public static void raise(Player p) {
		Model m = model.apply(p);
		Bed bed = BEDS.get(p.getId());
		if (bed != null && !stopped(bed)) {
			return; // (still sinking from the last hold: it follows the state, so it simply comes back up)
		}
		SoundEvent e = event(m, "charge");
		if (e == null) {
			return;
		}
		bed = new Bed(p, e, Layer.SPARK);
		BEDS.put(p.getId(), bed);
		Minecraft.getInstance().getSoundManager().play(bed);
	}

	/** A step of the charge (`step` 0..3: the spark gap's lights): silent, the swell carries the charge. */
	public static void chargeStep(Player p, int step) {}

	/** A part moving on its own (see Part): silent. */
	public static void partClick(Player p, Part part) {}

	/** The fire (the tick the hold reaches DesignatorItem.HOLD_TICKS): the bed goes at once, this is the release of it. */
	public static void fire(Player p) {
		play(p, model.apply(p), "fire", 1f, 0.015f);
	}

	/** Let go before it fired: the parts going back (the bed sinks by itself with the animation's charge). */
	public static void release(Player p) {
		play(p, model.apply(p), "release", 1f, 0.025f);
	}

	/** The loaded laser changed while the Override is held (the rails' pinch). */
	public static void switchLaser(Player p) {
		play(p, model.apply(p), "switch", 1f, 0.02f);
	}

	/** Forget every holder (leaving the world). The game stops the sounds themselves. */
	static void clear() {
		BEDS.clear();
	}

	/** Once a tick: drop the beds that have finished. */
	static void tick() {
		BEDS.values().removeIf(OverrideSounds::stopped);
	}

	private static boolean stopped(Bed b) {
		// (one the engine never started, its Players volume at nothing say, counts as stopped: the next hold makes a new one)
		return b.isStopped() || !Minecraft.getInstance().getSoundManager().isActive(b);
	}

	private static SoundEvent event(Model m, String what) {
		return OrbitalSounds.get("override." + m.key + "." + what);
	}

	private static void play(Player p, Model m, String what, float volume, float pitchSpread) {
		SoundEvent e = event(m, what);
		if (e == null) {
			return;
		}
		float pitch = 1f + (RANDOM.nextFloat() * 2f - 1f) * pitchSpread; // (never quite the same twice: the hundredth use too)
		Minecraft.getInstance().getSoundManager().play(new EntityBoundSoundInstance(e, SoundSource.PLAYERS, volume, pitch, p, RANDOM.nextLong()));
	}

	/**
	 * How the bed follows the charge c (0..1): its level (from nothing at the press, so the loop starts silent and swells) and its
	 * pitch (a small rise only: a swell, not a sweep). Keep in step with the listening page's make_page.py LAW.
	 */
	enum Layer {
		/** The spark gap's arc: bowed steel over a low roar, swelling with the hold and lifting two semitones. */
		SPARK {
			float level(float c) {
				return (float) Math.pow(c, 1.5);
			}

			float pitch(float c) {
				return 0.88f + 0.12f * c;
			}
		};

		abstract float level(float c);

		abstract float pitch(float c);
	}

	/**
	 * The hold's bed: a loop at the holder that reads their OverrideAnim state each tick (the charge as the parts have it: exact
	 * while held, sinking eased when let go), gone within four ticks after the fire and six once the charge has sunk to nothing.
	 */
	static final class Bed extends AbstractTickableSoundInstance {
		private final Player player;
		private final Layer layer;
		private float fade = 1f;

		Bed(Player player, SoundEvent event, Layer layer) {
			super(event, SoundSource.PLAYERS, RandomSource.create());
			this.player = player;
			this.layer = layer;
			this.looping = true;
			this.delay = 0;
			this.volume = layer.level(0f);
			this.pitch = layer.pitch(0f);
			follow();
		}

		@Override
		public boolean canStartSilent() {
			return true; // (it starts at nothing and comes up with the hold)
		}

		@Override
		public void tick() {
			if (player.isRemoved()) {
				stop();
				return;
			}
			OverrideAnim.Pose a = OverrideAnim.sample(player.getId(), 1f);
			boolean charging = a.charging, using = a.using;
			float charge = a.charge;
			if (charging) {
				fade = Math.min(1f, fade + 0.34f); // (held again while it was still sinking)
			} else if (using) {
				fade *= 0.35f; // held past the fire: the fire has taken over
			} else if (charge < 0.01f) {
				fade *= 0.5f; // let go, and sunk back
			}
			if (fade < 0.03f) { // (stopped only once it is ~30 dB down: no click as the source stops)
				stop();
				return;
			}
			float c = Math.max(0f, Math.min(1f, charge));
			this.volume = layer.level(c) * fade;
			this.pitch = layer.pitch(c);
			follow();
		}

		private void follow() {
			this.x = player.getX();
			this.y = player.getEyeY();
			this.z = player.getZ();
		}
	}
}
