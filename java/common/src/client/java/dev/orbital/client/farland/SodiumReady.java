package dev.orbital.client.farland;

import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;

/** Sodium's side of FarMaskProbe: whether Sodium has built a section's mesh. Loaded only with Sodium (it names Sodium's classes). */
final class SodiumReady {
	private SodiumReady() {}

	private static SodiumWorldRenderer r;
	private static boolean failed;

	/** Whether Sodium's world renderer is there to ask this frame. */
	static boolean ok() {
		if (failed) {
			return false;
		}
		try {
			r = SodiumWorldRenderer.instanceNullable();
			return r != null;
		} catch (Throwable t) {
			failed = true;
			dev.orbital.OrbitalMod.LOGGER.warn("orbital: Sodium's sections could not be asked for the far land ({}): it is cut at the render distance as before", t.toString());
			return false;
		}
	}

	static boolean ready(int cx, int sy, int cz) {
		try {
			return r.isSectionReady(cx, sy, cz);
		} catch (Throwable t) {
			failed = true;
			return false;
		}
	}
}
