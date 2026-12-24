package dev.orbital.early.neoforge;

import dev.orbital.early.DriverCache;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforgespi.earlywindow.GraphicsBootstrapper;

/** NeoForge's call before it opens its early loading window, and so before any OpenGL context. A dedicated server never makes it. */
public final class EarlyGraphics implements GraphicsBootstrapper {
	@Override
	public String name() {
		return "orbitallaser";
	}

	@Override
	public void bootstrap(String[] arguments) {
		DriverCache.open(FMLPaths.GAMEDIR.get());
	}
}
