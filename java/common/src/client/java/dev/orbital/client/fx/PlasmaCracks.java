package dev.orbital.client.fx;

import dev.orbital.plasma.PsBolts;
import java.util.List;

/**
 * The crack of each bolt that splits off the Plasma's beam (and of the storm's that strike beside it): one sound in the world where the
 * bolt lands, on the frame the picture has it land, so the two can't part whatever the seed or the frame rate. Never the same crack
 * twice running, each at its own pitch and a little louder or softer; of bolts hard upon each other only the first. Loud enough to be heard over the beam, not over everything.
 */
final class PlasmaCracks {
	private PlasmaCracks() {}

	static final int SOUNDS = 6;
	/** How loud a crack is (the track is 1), and how much softer the softest is. */
	private static final float VOLUME = 1f, SPREAD = 0.3f;
	/** A bolt this soon after the last heard is not heard on its own, seconds. */
	private static final double APART = 0.3;

	/** One strike's bolts: the next to land, the last sound played and when. (Strikes may overlap.) */
	private static final class Heard {
		List<double[]> bolts;
		int next, lastSound = -1;
		double heard = -1;
	}

	private static final java.util.LinkedHashMap<Integer, Heard> STRIKES = new java.util.LinkedHashMap<>();

	static void forget(int strikeId) {
		STRIKES.remove(strikeId);
	}

	/** Each frame of a Plasma strike at strike time t: `w` its table, whose beam the bolts leave. */
	static void update(int strikeId, float seed, int bx, int by, int bz, int[] w, float t) {
		Heard h = STRIKES.get(strikeId);
		if (h == null) {
			STRIKES.put(strikeId, h = new Heard());
			h.bolts = PsBolts.cracks(seed);
			while (STRIKES.size() > 4) {
				STRIKES.remove(STRIKES.keySet().iterator().next());
			}
		}
		var ear = net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera().position();
		while (h.next < h.bolts.size() && h.bolts.get(h.next)[0] <= t) {
			double[] b = h.bolts.get(h.next++);
			// (one gone by before this client drew the strike, or in a long frame, is left out: late it would be out of step)
			if (t - b[0] > 0.2 || b[0] - h.heard < APART) {
				continue;
			}
			h.heard = b[0];
			int n = h.next * 7 + (int) seed;
			int k = (int) (PsBolts.unit(n, 3) * SOUNDS);
			if (k == h.lastSound) {
				k = (k + 1) % SOUNDS;
			}
			h.lastSound = k;
			double[] at = PsBolts.crackAt(b, (int) seed, w);
			double x = bx + .5 + at[0], y = by + 1 + at[1], z = bz + .5 + at[2], d = Math.sqrt(ear.distanceToSqr(x, y, z));
			float volume = VOLUME * (1f - SPREAD * (float) PsBolts.unit(n, 5)), pitch = 0.93f + 0.14f * (float) PsBolts.unit(n, 4);
			// (its snap near by, a soft thump from far off, both between)
			double snap = PlasmaWorld.share(PlasmaWorld.Tier.NEAR, d), reach = PlasmaWorld.reach(d) * (1 - .22 * Math.min(1, d / 70));
			play("crack" + (k + 1), b[0], x, y, z, (float) (volume * reach * snap), pitch);
			play("w_crackfar" + (k % 3 + 1), b[0], x, y, z, (float) (volume * reach * Math.sqrt(1 - snap * snap) * .6), pitch);
		}
	}

	private static void play(String key, double t, double x, double y, double z, float volume, float pitch) {
		if (volume < .01f) {
			return;
		}
		var event = net.minecraft.sounds.SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.fromNamespaceAndPath("orbitallaser", "plasma." + key));
		net.minecraft.client.Minecraft.getInstance().getSoundManager().play(new net.minecraft.client.resources.sounds.SimpleSoundInstance(event.location(),
				net.minecraft.sounds.SoundSource.MASTER, volume, pitch, net.minecraft.util.RandomSource.create(), false, 0,
				net.minecraft.client.resources.sounds.SoundInstance.Attenuation.NONE, x, y, z, false));
		if (Boolean.getBoolean("orbital.ctest.soundlog")) {
			PlasmaWorld.log(key.startsWith("w_") ? key.substring(2) : key, t, x, y, z, volume, pitch);
		}
	}
}
