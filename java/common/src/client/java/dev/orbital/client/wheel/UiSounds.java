package dev.orbital.client.wheel;

import dev.orbital.OrbitalSounds;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;

/**
 * The wheel's own interface sounds (2026-12-06, the owner's picks on java/docs/round-2026-12-06-uisound/): the ordinary sounds are the
 * "C Padded" set (small padded objects, physically modelled), each in several takes the game picks between at random
 * (sounds.json's {@code ui.*}), played with a little pitch and level jitter so the hundredth use is not the first; a blade's click as
 * it seats ("K1 Soft precise"), each opening's clicks tuned to a gentle harmony picked at random then (a different one every open),
 * every click centred; the laser pick ("S2 Breath", round 18, 2026-12-07: the beacon's gesture drawn in narrow bands of noise) in
 * place of the game's beacon. Made by java/tools/sounds/ui_export.py (the files) and ui_render*.py (the rounds).
 *
 * <p>{@code -Dorbital.uisounds=old} plays the old sounds instead (the game's button click at the pitches the wheel used, no hover,
 * no blade clicks, no close, the beacon for the pick), for comparing.
 */
public final class UiSounds {
	private UiSounds() {}

	/** {@code -Dorbital.uisounds=old}: the wheel's sounds as they were before (the game's own click). */
	public static final boolean OLD = "old".equalsIgnoreCase(System.getProperty("orbital.uisounds", ""));

	/** A sound and how much it varies from one play to the next (pitch as a share, level in dB). */
	public enum Kind {
		OPEN("ui.open", 0.015f, 0.8f),
		CLOSE("ui.close", 0.015f, 0.8f),
		HOVER("ui.hover", 0.025f, 1.0f),
		TURN("ui.turn", 0.02f, 1.0f),
		SELECT("ui.select", 0.02f, 1.0f),
		ON("ui.on", 0.02f, 0.8f),
		OFF("ui.off", 0.02f, 0.8f),
		CONFIRM("ui.confirm", 0.015f, 0.5f),
		DENY("ui.deny", 0.015f, 0.5f),
		WARN("ui.warn", 0.01f, 0.5f),
		STOP("ui.stop", 0.01f, 0.5f),
		/** A laser loaded (its three takes already differ: little jitter on top). */
		PICK("ui.pick", 0.005f, 0.3f);

		final String key;
		final float pitchJitter, levelJitter;

		Kind(String key, float pitchJitter, float levelJitter) {
			this.key = key;
			this.pitchJitter = pitchJitter;
			this.levelJitter = levelJitter;
		}
	}

	private static final Random RANDOM = new Random();

	/** `kind`; with {@link #OLD}, the game's click at the volume and pitch the wheel used for it before. */
	public static void play(Kind kind, float oldVolume, float oldPitch) {
		if (OLD) {
			vanillaClick(oldVolume, oldPitch);
			return;
		}
		SoundEvent e = OrbitalSounds.get(kind.key);
		if (e == null) {
			vanillaClick(oldVolume, oldPitch); // (a resource pack without them: the old click rather than nothing)
			return;
		}
		float pitch = 1f + (RANDOM.nextFloat() * 2f - 1f) * kind.pitchJitter;
		float volume = (float) Math.pow(10.0, (RANDOM.nextFloat() * 2f - 1f) * kind.levelJitter / 20.0);
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch, volume));
	}

	/** `kind`; with {@link #OLD}, `old` (a sound that was not the click, the Override's dull "not yet" say). */
	public static void play(Kind kind, Runnable old) {
		SoundEvent e = OrbitalSounds.get(kind.key);
		if (OLD || e == null) {
			old.run();
			return;
		}
		float pitch = 1f + (RANDOM.nextFloat() * 2f - 1f) * kind.pitchJitter;
		float volume = (float) Math.pow(10.0, (RANDOM.nextFloat() * 2f - 1f) * kind.levelJitter / 20.0);
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch, volume));
	}

	/** The wheel closed without a pick (it was silent before: nothing with {@link #OLD}). */
	public static void closed() {
		if (!OLD) {
			play(Kind.CLOSE, 0f, 1f);
		}
	}

	/** The wheel just opened: the pointer's first blade is not a hover for a moment (the open sound is playing). */
	public static void opened() {
		hovered = -1;
		hoverNs = System.nanoTime() + 200_000_000L;
	}

	/** `on` or `off` as a switch is turned; with {@link #OLD}, the click at the pitch it had. */
	public static void toggle(boolean on, float oldVolume, float oldPitch) {
		play(on ? Kind.ON : Kind.OFF, oldVolume, oldPitch);
	}

	/** The game's button click, as the wheel played it before. */
	static void vanillaClick(float volume, float pitch) {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, volume));
	}

	// ---- hover ----

	private static int hovered = -1;
	private static long hoverNs;
	/** Hovers closer together than this play once (the pointer sweeping across the blades). */
	private static final long HOVER_GAP_NS = 60_000_000L;

	/** Once a frame: the laser the wheel points at (-1: none). The pointer onto a new blade plays the hover. */
	public static void hover(int focus) {
		if (focus != hovered) {
			long now = System.nanoTime();
			if (focus >= 0 && !OLD && now - hoverNs >= HOVER_GAP_NS) {
				play(Kind.HOVER, 0.3f, 1.4f);
				hoverNs = now;
			}
			hovered = focus;
		}
	}

	// ---- the blades' clicks ----

	// (a blade's click is due as it is halfway out, UplinkState.CLICK_AFTER: the wheel hands it over the frame it is due)

	/**
	 * How far left and right a blade's click goes at most (as a share of hard left or right): none, every click centred (the owner
	 * 2026-12-07: placed by the blade's bearing, some were heard in one ear only). Raise it to pan them by bearing again.
	 */
	static final float PAN = 0f;

	/** The harmonies a run of clicks is tuned to: (semitones over a root), round 13's palette. */
	static final int[][] SETS = {
		{0, 2, 7}, {0, 5, 7}, {0, 4, 7, 14}, {0, 4, 7, 11}, {0, 3, 7, 10, 14}, {0, 7, 14, 21}, {0, 4, 7, 11, 14}, {0, 4, 7, 9, 14},
		{0, 3, 7, 10}, {0, 5, 10, 15}};
	/** A click is retuned by at most this many semitones down and up: a click still, not a melody. */
	static final int DOWN = 4, UP = 5;

	private record Due(long ns, float pitch, float pan) {}

	private static final List<Due> DUE = new ArrayList<>();
	private static int[] tuning = new int[0];

	/**
	 * Each blade's semitones for a run of `n`: a harmony from {@link #SETS} on a random root, its notes within -DOWN..+UP of the
	 * click's own pitch, one each at random, shuffled until no three in a row climb or fall (so it never runs up or down a scale).
	 * Round 16's k1_harmony (java/tools/sounds/ui_render16.py).
	 */
	static int[] harmony(int n, Random rng) {
		int[] set = SETS[rng.nextInt(SETS.length)];
		int root = rng.nextInt(12);
		List<Integer> window = new ArrayList<>();
		for (int s = -DOWN; s <= UP; s++) {
			for (int iv : set) {
				if (Math.floorMod(s - root - iv, 12) == 0) {
					window.add(s);
					break;
				}
			}
		}
		int[] out = new int[n];
		for (int j = 0; j < n; j++) {
			out[j] = window.get(rng.nextInt(window.size()));
		}
		for (int tries = 0; tries < 200 && !noRun(out); tries++) {
			for (int j = n - 1; j > 0; j--) {
				int k = rng.nextInt(j + 1);
				int t = out[j];
				out[j] = out[k];
				out[k] = t;
			}
		}
		return out;
	}

	/** Whether no three in a row climb, or fall, step by step. */
	static boolean noRun(int[] v) {
		for (int i = 0; i + 2 < v.length; i++) {
			int a = Integer.signum(v[i + 1] - v[i]), b = Integer.signum(v[i + 2] - v[i + 1]);
			if (a != 0 && a == b) {
				return false;
			}
		}
		return true;
	}

	/** Blades whose click is due ({j, n} each, UplinkState.takeArrivals, halfway out): each one's click, now. */
	public static void arrived(List<int[]> arrivals) {
		if (OLD || arrivals.isEmpty()) {
			return;
		}
		long now = System.nanoTime();
		for (int[] a : arrivals) {
			int j = a[0], n = a[1];
			if (j == 0 || tuning.length != n) {
				tuning = harmony(n, RANDOM); // (a new opening or class: a new harmony)
			}
			float pitch = (float) Math.pow(2.0, tuning[Math.min(j, tuning.length - 1)] / 12.0);
			double bearing = Math.toRadians(-90.0 + 360.0 * j / Math.max(n, 1)); // (UplinkState: the first at the top, then clockwise)
			DUE.add(new Due(now, pitch, (float) (PAN * Math.cos(bearing))));
		}
	}

	/** Once a frame (the wheel's screen, or its leaving over the game): the clicks that are due. */
	public static void pump() {
		if (DUE.isEmpty()) {
			return;
		}
		long now = System.nanoTime();
		SoundEvent e = OrbitalSounds.get("ui.blade");
		for (Iterator<Due> it = DUE.iterator(); it.hasNext();) {
			Due d = it.next();
			if (d.ns > now) {
				continue;
			}
			it.remove();
			if (e == null) {
				continue;
			}
			float volume = (float) Math.pow(10.0, (RANDOM.nextFloat() * 2f - 1f) / 20.0); // (+-1 dB)
			// (placed by a position relative to the listener, not attenuated: a mono file pans; x is right, the front is -z)
			double z = -Math.sqrt(Math.max(0.0, 1.0 - d.pan * d.pan));
			Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(e.location(), SoundSource.UI, volume, d.pitch,
					RandomSource.create(RANDOM.nextLong()), false, 0, SoundInstance.Attenuation.NONE, d.pan, 0.0, z, true));
		}
	}
}
