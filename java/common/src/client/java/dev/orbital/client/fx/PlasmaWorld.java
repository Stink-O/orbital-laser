package dev.orbital.client.fx;

import dev.orbital.plasma.PsBolts;
import dev.orbital.plasma.PsGeo;
import dev.orbital.plasma.PsTable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * The Plasma's sound, in the world: the strike's mix taken apart into mono sounds, each played on the frame its moment comes, from where it
 * happens, and moved with it: the red line and the beam from the length of them nearest the ear, the shut-off and the crater from the crater,
 * each of the crown's arcs from where it leaps, the discharge from up in the smoke, the thunder from overhead, and the land's answer from
 * either side, which falls off less with distance, so far off there is more of it. (PlasmaSizzle and PlasmaCracks are the beam's foot and its lightning.)
 *
 * <p>From far off it is another sound, not the same one turned down: every main part plays three ways at once, `near` as it is, `mid` with its
 * edge gone and `deep`, the land's own rolling rumble (far28.py), one passing into the next with the distance. All of it is heard as it is
 * seen, however far off (InStep; no wait for the sound to travel, which reads as a fault).
 */
final class PlasmaWorld {
	private PlasmaWorld() {}

	private enum At { LINE, BEAM, CRATER, SMOKE, SKY, ARC, LEFT, RIGHT }

	/** A sound: its key after `plasma.w_`, when it starts (strike seconds: stems28.py's), where it is, and which of the crown's arcs it is. */
	private record Part(String key, float at, At where, int arc, Tier tier) {}

	/** How far off a part is made to be heard from (ANY: at every distance). */
	enum Tier { NEAR, MID, DEEP, ANY }

	private static final float[] ARCS = {13.429f, 13.974f, 14.498f, 14.941f, 15.179f, 15.355f, 15.680f, 15.858f, 16.013f, 16.195f, 16.430f, 16.568f, 16.706f,
		16.836f, 17.813f, 18.381f, 19.294f};
	private static final List<Part> PARTS = new ArrayList<>();

	static {
		PARTS.add(new Part("start", 0f, At.LINE, 0, Tier.NEAR));
		PARTS.add(new Part("beam", 2.495f, At.BEAM, 0, Tier.NEAR));
		PARTS.add(new Part("echo_l", 2.5f, At.LEFT, 0, Tier.ANY));
		PARTS.add(new Part("echo_r", 2.5f, At.RIGHT, 0, Tier.ANY));
		PARTS.add(new Part("off", 12.3f, At.CRATER, 0, Tier.NEAR));
		PARTS.add(new Part("crater", 13.05f, At.CRATER, 0, Tier.NEAR));
		for (int i = 0; i < ARCS.length; i++) {
			PARTS.add(new Part(String.format(Locale.ROOT, "arc%02d", i + 1), ARCS[i], At.ARC, i, Tier.NEAR));
		}
		PARTS.add(new Part("reveal", 16.95f, At.SMOKE, 0, Tier.NEAR));
		PARTS.add(new Part("sky", 19.5f, At.SKY, 0, Tier.ANY));
		for (Tier r : new Tier[] {Tier.MID, Tier.DEEP}) {
			String k = r == Tier.MID ? "mid_" : "deep_";
			PARTS.add(new Part(k + "start", 0f, At.LINE, 0, r));
			PARTS.add(new Part(k + "beam", 2.47f, At.BEAM, 0, r));
			PARTS.add(new Part(k + "crater", 12.97f, At.CRATER, 0, r));
			PARTS.add(new Part(k + "reveal", 16.92f, At.SMOKE, 0, r));
		}
		PARTS.sort((a, b) -> Float.compare(a.at, b.at));
	}

	/**
	 * Full within NEAR blocks, then falling slowly as the distance grows: further than it truly would.
	 */
	private static final double NEAR = 150, FALL = .45;

	/** How loud something this loud is `d` blocks off, 0 to 1. */
	static double reach(double d) {
		return Math.min(1, Math.pow(NEAR / Math.max(d, 1), FALL));
	}

	/**
	 * How much of what is heard `d` blocks off is this tier's (their squares come to 1: one passes into the next at the same loudness). The near
	 * one never goes altogether: a fifth of it stays at any distance, so that far off it is bigger and deeper, not muffled.
	 */
	static double share(Tier tier, double d) {
		double far = .8 * PsGeo.smooth(200, 700, d), deep = PsGeo.smooth(450, 1000, d);
		return switch (tier) {
			case NEAR -> Math.sqrt(1 - far);
			case MID -> Math.sqrt(far * (1 - deep));
			case DEEP -> Math.sqrt(far * deep);
			case ANY -> 1;
		};
	}

	/** How long to wait for the server to say which start the strike has, seconds. */
	private static final float STYLE_WAIT = .6f;
	/** A part come to later than this (the client came to the strike late) is left out; sooner, it is joined where the picture is (InStep). */
	private static float missed(Part p) {
		return p.where == At.ARC ? .6f : p.key.endsWith("start") || p.key.equals("off") ? 2f : p.where == At.CRATER ? 3.5f : 6f;
	}

	/** How far to either side of the ear the land answers from, and how far on. */
	private static final double SIDE = 110, ON = 30;

	/** One strike's sound: the next part to come, and this frame's time and places for its voices. (Strikes may overlap.) */
	private static final class Heard {
		int next;
		float now;
		/** Its sounds playing. */
		final List<Voice> voices = new ArrayList<>();
		/** Which of the two discharges this strike has, and which of the two shut-offs (a torch turned off, with a thump behind it or not): the same near and far. */
		boolean other, otherCut;
		/** The firer chose the alternate start. */
		boolean alternate;
		long seen;
		double[] beam, crater, left, right;
	}

	private static final java.util.LinkedHashMap<Integer, Heard> STRIKES = new java.util.LinkedHashMap<>();

	/** Each frame of a Plasma strike (not the legacy one) at strike time t, from its table's words. */
	static void update(int strikeId, int bx, int by, int bz, int[] w, float t, PsTable table) {
		if (w[PsGeo.STYLE] == 0 && t < STYLE_WAIT) {
			return; // (which start it has is still on its way from the server)
		}
		Vec3 ear = ear();
		Heard h = STRIKES.get(strikeId);
		if (h != null && t + 1 < h.now) {
			// (its clock gone back: another server's strike of the same number, heard from its start)
			STRIKES.remove(strikeId);
			PlasmaCracks.forget(strikeId);
			PlasmaSizzle.forget(strikeId);
			h = null;
		}
		if (h == null) {
			STRIKES.put(strikeId, h = new Heard());
			while (STRIKES.size() > 4) {
				STRIKES.remove(STRIKES.keySet().iterator().next());
			}
			var pick = RandomSource.create();
			h.other = pick.nextBoolean();
			h.alternate = f(w, PsGeo.STYLE) > 1.5f;
			int cut = Integer.getInteger("orbital.ctest.plasmacut", -1); // (a test's: 0 or 1)
			h.otherCut = cut < 0 ? pick.nextBoolean() : cut == 1;
			h.crater = new double[] {bx + .5, by + 1, bz + .5};
			double dx = h.crater[0] - ear.x, dz = h.crater[2] - ear.z, d = Math.max(1, Math.hypot(dx, dz));
			dx /= d;
			dz /= d;
			h.left = new double[] {ear.x + dz * SIDE + dx * ON, ear.y + 12, ear.z - dx * SIDE + dz * ON};
			h.right = new double[] {ear.x - dz * SIDE + dx * ON, ear.y + 12, ear.z + dx * SIDE + dz * ON};
		}
		h.now = t;
		h.seen = System.nanoTime();
		h.beam = new double[] {bx + .5 + f(w, PsGeo.BEAM), by + 1 + f(w, PsGeo.BEAM + 1), bz + .5 + f(w, PsGeo.BEAM + 2)};
		if (t < PsGeo.HIT) {
			h.beam = h.crater;
		} else if (t <= PsGeo.UP) {
			h.crater = h.beam;
		}
		while (h.next < PARTS.size() && PARTS.get(h.next).at <= t) {
			Part p = PARTS.get(h.next++);
			if (t - p.at > missed(p)) {
				continue;
			}
			double[] arc = p.where == At.ARC ? table.arcAt(p.arc) : null;
			Voice v = new Voice(h, p, arc == null ? null : new double[] {bx + .5 + arc[0], by + 1 + arc[1], bz + .5 + arc[2]});
			Minecraft.getInstance().getSoundManager().play(v);
			h.voices.add(v);
			if (Boolean.getBoolean("orbital.ctest.soundlog")) {
				dev.orbital.OrbitalMod.LOGGER.info(String.format(Locale.ROOT, "plasma world start %s t=%.3f (its time %.3f)", Voice.key(h, p), t, p.at));
			}
		}
		h.voices.removeIf(Voice::isStopped);
		for (Voice v : h.voices) {
			InStep.keep(v, v.step, t - v.part.at, "plasma " + v.part.key);
		}
	}

	private static float f(int[] w, int i) {
		return Float.intBitsToFloat(w[i]);
	}

	/** For the films' sound (tools that mix it): where a sound is, and the ear. */
	static void log(String key, double t, double x, double y, double z, float volume, float pitch) {
		var cam = Minecraft.getInstance().gameRenderer.mainCamera();
		Vec3 e = cam.position();
		dev.orbital.OrbitalMod.LOGGER.info(String.format(Locale.ROOT, "plasma world %s t=%.3f at %.1f %.1f %.1f v=%.3f p=%.3f ear %.1f %.1f %.1f yaw %.1f", key, t, x, y, z, volume, pitch, e.x, e.y, e.z, cam.yRot()));
	}

	private static Vec3 ear() {
		return Minecraft.getInstance().gameRenderer.mainCamera().position();
	}

	/** One of the parts, playing: where it is and how loud, each tick. */
	private static final class Voice extends AbstractTickableSoundInstance {
		private final Part part;
		private final double[] arc;
		private final Heard h;
		private final InStep.State step = new InStep.State();

		Voice(Heard h, Part part, double[] arc) {
			super(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("orbitallaser",
					"plasma.w_" + key(h, part))), SoundSource.MASTER, RandomSource.create());
			this.h = h;
			this.part = part;
			this.arc = arc;
			this.looping = false;
			this.delay = 0;
			this.relative = false;
			this.attenuation = Attenuation.NONE; // (by its own law, `place`: the game's straight line to a fixed reach is not how a thing this loud fades)
			place();
		}

		/** A part's sound for this strike: of those there are two of, the one it has. */
		static String key(Heard h, Part part) {
			String k = part.key;
			return k.endsWith("start") && h.alternate ? k + "alt" : k.endsWith("reveal") ? k + (h.other ? "_b" : "_a")
					: k.equals("off") || k.endsWith("_crater") ? k + (h.otherCut ? "_b" : "_a") : k;
		}

		@Override
		public void tick() {
			// (no frame of its strike for half a second: stopped, or ended early)
			if (System.nanoTime() - h.seen > 500_000_000L) {
				stop();
				return;
			}
			place();
			if (Boolean.getBoolean("orbital.ctest.soundlog")) {
				log(key(h, part), h.now, x, y, z, volume, 1f);
			}
		}

		private void place() {
			Vec3 e = ear();
			double[] p = switch (part.where) {
				// (a line from the ground to the sky is heard from its nearest stretch, a little up it)
				case LINE, BEAM -> new double[] {h.beam[0], Math.max(h.beam[1], Math.min(h.beam[1] + 200, e.y + 10)), h.beam[2]};
				case CRATER -> new double[] {h.crater[0], h.crater[1] + 4, h.crater[2]};
				// (the discharge up in the smoke, what it leaves coming down to the crater's fires)
				case SMOKE -> new double[] {h.crater[0], h.crater[1] + 6 + 34 * Math.max(0, Math.min(1, 1 - (h.now - PsGeo.REVEAL - .6) / 4)), h.crater[2]};
				case SKY -> new double[] {h.crater[0] + (e.x - h.crater[0]) * .45, Math.max(h.crater[1], e.y) + 90, h.crater[2] + (e.z - h.crater[2]) * .45};
				case ARC -> arc != null ? arc : new double[] {h.crater[0], h.crater[1] + 25, h.crater[2]};
				case LEFT -> h.left;
				case RIGHT -> h.right;
			};
			x = p[0];
			y = p[1];
			z = p[2];
			boolean echo = part.where == At.LEFT || part.where == At.RIGHT;
			// (the echoes by how far off the strike is, not the hill they come from)
			double d = echo ? Math.sqrt(e.distanceToSqr(h.crater[0], h.crater[1], h.crater[2])) : Math.sqrt(e.distanceToSqr(x, y, z));
			// (the echoes and the thunder have the most edge: far off they sink back a little)
			double v = reach(d) * (part.tier == Tier.ANY ? 1 - .5 * PsGeo.smooth(400, 1000, d) : share(part.tier, d));
			volume = (float) Math.max(.0002, v);
		}
	}
}
