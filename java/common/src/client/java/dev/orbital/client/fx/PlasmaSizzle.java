package dev.orbital.client.fx;

import dev.orbital.plasma.PsGeo;

/**
 * The Plasma beam's sizzle where it burns into the land: one looping sound in the world at the beam's foot (the table's BEAM
 * words, worked out each frame), following it as the firer steers, from HIT until UP, when the beam goes. Positioned, so it is
 * heard from where the beam touches, louder near it (attenuation_distance in sounds.json).
 */
final class PlasmaSizzle extends net.minecraft.client.resources.sounds.AbstractTickableSoundInstance {
	private static final net.minecraft.sounds.SoundEvent EVENT = net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
			net.minecraft.resources.Identifier.fromNamespaceAndPath("orbitallaser", "plasma.sizzle"));
	private static final float VOLUME = 1.0f, FADE_IN = 0.3f, FADE_OUT = 0.08f;
	/** Each strike's sizzle, playing or over (it is never played twice). (Strikes may overlap.) */
	private static final java.util.LinkedHashMap<Integer, PlasmaSizzle> STRIKES = new java.util.LinkedHashMap<>();

	private float t;
	private long seen;

	private PlasmaSizzle() {
		super(EVENT, net.minecraft.sounds.SoundSource.MASTER, net.minecraft.util.RandomSource.create());
		this.looping = true;
		this.delay = 0;
		this.volume = 0.0001f;
		this.attenuation = Attenuation.NONE; // (by `tick`)
		this.relative = false;
	}

	static void forget(int strikeId) {
		PlasmaSizzle old = STRIKES.remove(strikeId);
		if (old != null) {
			old.end();
		}
	}

	/** Each frame of a Plasma strike: where the beam's foot is (table words) at strike time t. */
	static void update(int strikeId, int bx, int by, int bz, int[] w, float t) {
		PlasmaSizzle live = STRIKES.get(strikeId);
		if (t < PsGeo.HIT || t > PsGeo.UP + FADE_OUT + 0.8f) {
			if (live != null && t > PsGeo.UP + FADE_OUT + 0.8f) {
				live.end();
			}
			return;
		}
		if (live == null) {
			live = new PlasmaSizzle();
			STRIKES.put(strikeId, live);
			while (STRIKES.size() > 4) {
				STRIKES.remove(STRIKES.keySet().iterator().next()).end();
			}
			live.place(bx, by, bz, w, t);
			net.minecraft.client.Minecraft.getInstance().getSoundManager().play(live);
			if (Boolean.getBoolean("orbital.ctest.soundlog")) dev.orbital.OrbitalMod.LOGGER.info(String.format(java.util.Locale.ROOT, "plasma sizzle start t=%.2f at %.1f %.1f %.1f", t, live.x, live.y, live.z));
			return;
		}
		live.place(bx, by, bz, w, t);
	}

	private void place(int bx, int by, int bz, int[] w, float t) {
		this.x = bx + .5 + Float.intBitsToFloat(w[PsGeo.BEAM]);
		this.y = by + 1 + Float.intBitsToFloat(w[PsGeo.BEAM + 1]);
		this.z = bz + .5 + Float.intBitsToFloat(w[PsGeo.BEAM + 2]);
		this.t = t;
		this.seen = System.nanoTime();
	}

	private void end() {
		if (!isStopped()) {
			if (Boolean.getBoolean("orbital.ctest.soundlog")) dev.orbital.OrbitalMod.LOGGER.info(String.format(java.util.Locale.ROOT, "plasma sizzle end t=%.2f at %.1f %.1f %.1f", t, x, y, z));
		}
		stop();
	}

	@Override
	public void tick() {
		// (no frame of its strike for half a second: stopped, or the strike ended early)
		if (System.nanoTime() - seen > 500_000_000L) {
			end();
			return;
		}
		double d = Math.sqrt(net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera().position().distanceToSqr(x, y, z));
		float in = Math.max(0f, Math.min(1f, (t - PsGeo.HIT) / FADE_IN));
		float out = Math.max(0f, Math.min(1f, (PsGeo.UP + FADE_OUT - t) / FADE_OUT));
		// (all top, so it goes before the rest does, but well carried: PlasmaWorld.NEAR)
		volume = Math.max(0.0001f, VOLUME * in * out * (float) ((1 - PsGeo.smooth(350, 600, d)) / (1 + Math.pow(d / 150, 1.5))));
		if (Boolean.getBoolean("orbital.ctest.soundlog")) {
			PlasmaWorld.log("sizzle", t, x, y, z, volume, 1f);
		}
		if (t > PsGeo.UP + FADE_OUT) {
			end();
		}
	}
}
