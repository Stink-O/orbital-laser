package dev.orbital.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuDevice;

/**
 * Which graphics API the game draws with. Minecraft 26.3 has a Vulkan backend beside OpenGL (Video Settings > Graphics API; on a
 * Mac through MoltenVK), but the port's effects are built for its OpenGL one: the background shader builder (ShaderWarmup,
 * GlPrograms), the depth merges and the timings talk to OpenGL. Under Vulkan the builder stands aside and the wheel's plate says
 * the effects need OpenGL (PcFit.notes); nothing goes to chat.
 */
public final class GraphicsApi {
	private GraphicsApi() {}

	private static String backend;

	/** The game's backend's name ("OpenGL", "Vulkan"), or null before the game has a device. */
	public static String backend() {
		String b = backend;
		if (b == null) {
			GpuDevice d = RenderSystem.tryGetDevice();
			if (d == null) {
				return null;
			}
			try {
				b = backend = d.getDeviceInfo().backendName();
			} catch (Throwable t) {
				return null;
			}
		}
		return b;
	}

	/** Whether the game draws with something other than OpenGL (false while it can't be told). */
	public static boolean notOpenGl() {
		String b = backend();
		return b != null && !"OpenGL".equalsIgnoreCase(b);
	}
}
