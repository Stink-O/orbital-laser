package dev.orbital.fabric.client;

import dev.orbital.early.DriverCache;
import net.fabricmc.loader.api.FabricLoader;

/** On the client, before the game's main method: no window and no OpenGL context yet (`OrbitalPreLaunch`). */
public final class FabricEarly implements Runnable {
	@Override
	public void run() {
		DriverCache.open(FabricLoader.getInstance().getGameDir());
	}
}
