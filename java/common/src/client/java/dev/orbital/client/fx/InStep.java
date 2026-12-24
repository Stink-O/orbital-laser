package dev.orbital.client.fx;

import com.mojang.blaze3d.audio.Channel;
import dev.orbital.OrbitalMod;
import dev.orbital.client.mixin.ChannelAccessor;
import dev.orbital.client.mixin.SoundEngineAccessor;
import dev.orbital.client.mixin.SoundManagerAccessor;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;

/**
 * Keeps a playing sound in step with its strike's picture. The game starts a sound from its beginning, whenever it gets to it: after a long
 * frame, or while the file was still being read, that is late, and so is all the rest of it (the beam's is ten seconds long). So each is
 * looked at as it starts and now and then after, and moved on to where the picture is.
 */
final class InStep {
	private InStep() {}

	/** Out by more than this it is moved: in its first second, and after (when a jump would be heard more than so little is). */
	static final double EARLY = .045, LATER = .14;
	/** Its first second, seconds; and how often it is looked at after that, and at the least how long between two moves then. */
	private static final double FIRST = 1, EVERY = .25, APART = 1.5;
	private static boolean failed;

	/** One sound's: when it was first looked at, last looked at and last moved (System.nanoTime). */
	static final class State {
		private long first, looked;
		private volatile long moved;
	}

	/** What to do with a sound `at` seconds in that should be `want` in, of `length`: where to move it to, -1 to leave it, or -2 to stop it (it is over). */
	static double fix(double at, double want, double length, boolean young) {
		if (want >= length - .02) {
			return at < length - .3 ? -2 : -1;
		}
		return want >= 0 && Math.abs(want - at) > (young ? EARLY : LATER) ? want : -1;
	}

	/** Each frame: the sound `v` should be `want` seconds in by now. */
	static void keep(SoundInstance v, State s, double want, String name) {
		long now = System.nanoTime();
		if (s.first == 0) {
			s.first = now;
		}
		boolean young = now - s.first < FIRST * 1e9;
		if (failed || !young && (now - s.looked < EVERY * 1e9 || now - s.moved < APART * 1e9)) {
			return;
		}
		s.looked = now;
		try {
			var engine = ((SoundManagerAccessor) Minecraft.getInstance().getSoundManager()).orbital$soundEngine();
			ChannelAccess.ChannelHandle h = ((SoundEngineAccessor) engine).orbital$instanceToChannel().get(v);
			if (h != null) {
				h.execute(c -> move(c, s, want + (System.nanoTime() - now) / 1e9, young, name));
			}
		} catch (ClassCastException e) {
			failed = true; // (the hooks did not take: the sounds play as the game starts them; MixinReport says so)
		}
	}

	/** On the sound thread, after the game's own start of it. */
	private static void move(Channel c, State s, double want, boolean young, String name) {
		int src = ((ChannelAccessor) c).orbital$source();
		if (AL10.alGetSourcei(src, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING) {
			return; // (its file still being read, the game paused, or over)
		}
		int buffer = AL10.alGetSourcei(src, AL10.AL_BUFFER);
		int frame = AL10.alGetBufferi(buffer, AL10.AL_FREQUENCY) * AL10.alGetBufferi(buffer, AL10.AL_CHANNELS) * AL10.alGetBufferi(buffer, AL10.AL_BITS) / 8;
		if (buffer == 0 || frame <= 0) {
			return;
		}
		double at = AL10.alGetSourcef(src, AL11.AL_SEC_OFFSET), to = fix(at, want, AL10.alGetBufferi(buffer, AL10.AL_SIZE) / (double) frame, young);
		if (to == -1) {
			return;
		}
		if (to == -2) {
			AL10.alSourceStop(src);
		} else {
			AL10.alSourcef(src, AL11.AL_SEC_OFFSET, (float) to);
		}
		AL10.alGetError();
		s.moved = System.nanoTime();
		if (Math.abs(want - at) > .1) {
			OrbitalMod.LOGGER.info(String.format(Locale.ROOT, "orbital: sound %s was %.2f s %s, put in step", name, Math.abs(want - at), want > at ? "late" : "early"));
		}
	}
}
