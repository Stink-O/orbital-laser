package dev.orbital.fabric;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/**
 * Before the game's main method. Fabric calls it on a dedicated server too, where the client's classes can't be loaded: so the
 * client's part is an entry of its own (`FabricEarly`), asked for on the client only.
 */
public final class OrbitalPreLaunch implements PreLaunchEntrypoint {
	@Override
	public void onPreLaunch() {
		FabricLoader loader = FabricLoader.getInstance();
		if (loader.getEnvironmentType() == EnvType.CLIENT) {
			loader.invokeEntrypoints("orbitallaser:client_early", Runnable.class, Runnable::run);
		}
	}
}
