package dev.orbital.client;

import dev.orbital.MixinAudit;
import dev.orbital.client.platform.ClientEvents;

/**
 * At the first world joined in a session, one WARN in the log naming each of the mod's features whose mixins did not take in this
 * game (dev.orbital.MixinAudit watches them as Mixin applies them): "the world warp on Sodium's terrain [SodiumViewportMixin:
 * isBoxVisible() hooked nothing in Viewport]". A newer Sodium, Iris or game than the build knows renames a method, the mixin's
 * config lets the game start without it (`required: false`), and before this nothing said a feature had gone. Only the log: never
 * the chat. Both configs, the client's and the server's (single player runs both); a dedicated server says its own at its first
 * tick (MixinAudit.registerServer). Mixins whose target class the game has not loaded by then are listed at the detail level,
 * not judged.
 */
public final class MixinReport {
	private MixinReport() {}

	private static boolean said;
	/** The last audit (the client test and mcctl may read it); null before the first join. */
	public static volatile MixinAudit.Result last;

	/** Call once from OrbitalClient.init. */
	public static void register() {
		ClientEvents.JOIN.register(mc -> {
			if (said) {
				return;
			}
			said = true;
			try {
				last = MixinAudit.report(true, dev.orbital.platform.Services.PLATFORM::isModLoaded);
			} catch (Throwable t) {
				// (a report: never in the way of joining)
				dev.orbital.OrbitalMod.LOGGER.debug("orbital: the mixin audit failed: {}", t.toString());
			}
		});
	}
}
