package dev.orbital.client;

import dev.orbital.uplink.Ctx;
import dev.orbital.uplink.Uplink;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;

/**
 * The clouds note (the port's own; Kyle 2026-12-10: "a recommendation to the user to turn off any clouds"): the strikes look wrong
 * through clouds, the game's and Distant Horizons' own. While either is on, the wheel's first opening in a session shows a card
 * saying so (uplink/Uplink's cloudNote: under TERRAIN DAMAGE, with OK and DON'T SHOW AGAIN), and a strike of the player's fired
 * before the wheel has shown it says it once in a toast. DON'T SHOW AGAIN is kept (ClientState.cloudNote, `cloudnote=off`).
 * Nothing waits on it, and the player's settings are never changed for them.
 */
public final class CloudNote {
	private CloudNote() {}

	/** The card shown on the wheel open now; it or the toast already said it this session. */
	private static boolean onWheel, shownWheel, shownToast;

	private static final SystemToast.SystemToastId TOAST = new SystemToast.SystemToastId(10000L);

	/** Which clouds are on now that can cover the strikes (Ctx.CLOUDS_GAME, Ctx.CLOUDS_DH). */
	public static int clouds() {
		Minecraft mc = Minecraft.getInstance();
		int bits = 0;
		if (mc.options.cloudStatus().get() != CloudStatus.OFF) {
			bits |= Ctx.CLOUDS_GAME;
		}
		if (LodTip.dhInstalled()) {
			try {
				if (Dh.clouds()) {
					bits |= Ctx.CLOUDS_DH;
				}
			} catch (Throwable t) {
				// (its API not ready, or not this version's: as none)
			}
		}
		return bits;
	}

	/** The wheel opened: the card on it if clouds are on and it has not been said on a wheel this session nor turned off for good. */
	public static void wheelOpened() {
		onWheel = !shownWheel && ClientState.cloudNote && clouds() != 0;
		shownWheel |= onWheel;
	}

	/** The wheel closed: the card goes with it (once a session). */
	public static void wheelClosed() {
		onWheel = false;
	}

	/** What the wheel's Ctx says of it: the clouds on while the card is on this wheel, else 0. */
	public static int forWheel() {
		return onWheel && ClientState.cloudNote ? clouds() : 0;
	}

	/** OK (for this session) or DON'T SHOW AGAIN (kept). */
	public static void dismiss(boolean forGood) {
		onWheel = false;
		if (forGood) {
			ClientState.cloudNote = false;
			ClientState.save();
		}
	}

	/** A strike of the player's fired: said once in a toast while clouds are on, if the wheel has not said it this session. */
	static void strikeFired() {
		if (shownToast || shownWheel || !ClientState.cloudNote) {
			return;
		}
		int bits = clouds();
		if (bits == 0) {
			return;
		}
		shownToast = true;
		Minecraft mc = Minecraft.getInstance();
		SystemToast.addOrUpdate(mc.gui.toastManager(), TOAST, Component.literal("Clouds can cover the lasers' effects"),
				Component.literal(toastWords(bits)));
	}

	/** The toast's line: where to turn them off, and where the note is put away for good. */
	static String toastWords(int bits) {
		boolean game = (bits & Ctx.CLOUDS_GAME) != 0, dh = (bits & Ctx.CLOUDS_DH) != 0;
		String where = game && dh ? "Video Settings > Clouds, and Distant Horizons' clouds" : dh ? "Distant Horizons' cloud setting" : "Video Settings > Clouds";
		return "They look best off: " + where + ". The laser wheel's note can hide this for good.";
	}

	/** The wheel's words for the same (for scripts and the log). */
	public static String wheelWords() {
		return Uplink.CLOUDS_ON + ": " + Uplink.cloudWords(Math.max(clouds(), Ctx.CLOUDS_GAME));
	}

	/** Distant Horizons' own clouds (its classes touched only when it is installed): its cloud setting on and its rendering on. */
	private static final class Dh {
		static boolean clouds() {
			var configs = com.seibel.distanthorizons.api.DhApi.Delayed.configs;
			if (configs == null) {
				return false;
			}
			var g = configs.graphics();
			Boolean on = g.renderingEnabled().getValue();
			Boolean cl = g.genericRendering().cloudRenderingEnabled().getValue();
			return !Boolean.FALSE.equals(on) && Boolean.TRUE.equals(cl);
		}
	}
}
