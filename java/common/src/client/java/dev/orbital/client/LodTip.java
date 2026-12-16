package dev.orbital.client;

import dev.orbital.uplink.Catalog;
import net.minecraft.client.Minecraft;

/**
 * How far the player's settings draw the world (lib.rs's `read_drawn`), for the wheel's line about them: the game's render
 * distance, and the far terrain's. Horizon's far terrain is its own LOD Distance setting; here it is a mod's, Distant Horizons
 * (the one the strike passes see: DhDepth, and the world warp moves: warp/DhWarp), its own render distance; with none
 * installed, or another far-terrain mod (which the passes can't see), none.
 *
 * The plate says of a laser the settings fall short of that it needs Distant Horizons (the Fold) or is better with it or a
 * higher render distance, the mark says it for a few seconds after such a laser is loaded, and the countdown while the
 * designator is held (uplink/Catalog.farNote). Until 2026-11-29 this was a tip in chat a few seconds into a world; Horizon
 * puts nothing in chat.
 */
public final class LodTip {
	private static final int EVERY = 40;
	private static int wait;
	private static Catalog.View view;

	private LodTip() {}

	static boolean dhInstalled() {
		return dev.orbital.platform.Services.PLATFORM.isModLoaded("distanthorizons");
	}

	/** The settings as last read (null before a world is drawn). */
	public static Catalog.View view() {
		return view;
	}

	/** Reads them now (as the wheel opens). */
	public static Catalog.View read() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			view = null;
			return null;
		}
		int render = mc.options.getEffectiveRenderDistance();
		int far = 0;
		if (dhInstalled()) {
			try {
				far = Dh.chunks();
			} catch (Throwable t) {
				far = 0; // (its API not ready, or not this version's: as none)
			}
		}
		view = render > 0 ? new Catalog.View(render, far) : null;
		wait = EVERY;
		return view;
	}

	/** On joining a world: read as soon as it is drawn. */
	static void joined() {
		wait = 0;
	}

	/** A tick's part in it: read again every 40 ticks (the player may have changed it in the game's options), and at once while it isn't known. */
	static void tick(Minecraft mc) {
		if (mc.player == null) {
			view = null;
			return;
		}
		if (view == null || --wait <= 0) {
			read();
		}
	}

	/** What the player's view settings won't show of the loaded laser's strike, if anything. */
	static Catalog.Far loadedFar() {
		int i = Catalog.indexOf(ClientState.laser);
		return i < 0 || view == null ? null : Catalog.farNote(i, view);
	}

	/** Distant Horizons' own render distance, chunks (its classes touched only when it is installed). */
	private static final class Dh {
		static int chunks() {
			var configs = com.seibel.distanthorizons.api.DhApi.Delayed.configs;
			if (configs == null) {
				return 0;
			}
			Integer chunks = configs.graphics().chunkRenderDistance().getValue();
			return chunks == null ? 0 : chunks;
		}
	}
}
