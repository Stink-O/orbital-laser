package dev.orbital.client;

import dev.orbital.OrbitalMod;
import java.util.HashSet;
import java.util.Set;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL41C;
import org.lwjgl.opengl.GLCapabilities;

/**
 * One-time OpenGL notes for the log on a Mac (the port's least tried driver; `-Dorbital.gldiag=true` elsewhere): the driver's
 * limits and the extensions the port leans on, each texture of the port's as it is first made, and the driver's errors after a
 * table's first upload and after each pass's first frame. Each line once a session; nothing at all elsewhere. Render thread.
 */
public final class GlDiag {
	private GlDiag() {}

	public static final boolean ON = org.lwjgl.system.Platform.get() == org.lwjgl.system.Platform.MACOSX || Boolean.getBoolean("orbital.gldiag");
	private static final Set<String> SAID = new HashSet<>();

	/** Whether `key` has not been said yet (and is now). */
	private static boolean first(String key) {
		return ON && !GraphicsApi.notOpenGl() && SAID.add(key);
	}

	/** The driver: its limits and extensions the port leans on, once. */
	public static void driver() {
		if (!first("driver")) {
			return;
		}
		try {
			GLCapabilities c = GL.getCapabilities();
			OrbitalMod.LOGGER.info("orbital: GL: {} / {} / GLSL {}; max texture {}, texture units {}, program binary formats {}; clip_control {}, parallel compile {}, texture_view {}, copy_image {}",
					GL11C.glGetString(GL11C.GL_RENDERER), GL11C.glGetString(GL11C.GL_VERSION), GL11C.glGetString(0x8B8C),
					GL11C.glGetInteger(GL11C.GL_MAX_TEXTURE_SIZE), GL11C.glGetInteger(0x8872), GL11C.glGetInteger(GL41C.GL_NUM_PROGRAM_BINARY_FORMATS),
					c.GL_ARB_clip_control, c.GL_KHR_parallel_shader_compile || c.GL_ARB_parallel_shader_compile, c.OpenGL43 || c.GL_ARB_texture_view,
					c.OpenGL43 || c.GL_ARB_copy_image);
			errors("the driver's notes");
		} catch (Throwable t) {
			OrbitalMod.LOGGER.info("orbital: GL notes failed: {}", t.toString());
		}
	}

	/** A texture of the port's (`what`), the first time one of that name is made. */
	public static void texture(String what, Object format, int w, int h) {
		if (first("tex:" + what)) {
			OrbitalMod.LOGGER.info("orbital: GL: made {} ({}, {}x{}){}", what, format, w, h, errors(null));
		}
	}

	/** The driver's errors after `what`, the first time it is done (a table's first upload, a pass's first frame). */
	public static void after(String what) {
		if (first("after:" + what)) {
			OrbitalMod.LOGGER.info("orbital: GL: {}{}", what, errors(null));
		}
	}

	/** The driver's waiting errors, taken off its list: ", GL errors 0x..." or ", no GL error"; logged on their own if `say`. */
	private static String errors(String say) {
		StringBuilder b = new StringBuilder();
		try {
			for (int i = 0; i < 8; i++) {
				int e = GL11C.glGetError();
				if (e == GL11C.GL_NO_ERROR) {
					break;
				}
				b.append(b.isEmpty() ? "" : " ").append(String.format("0x%04X", e));
			}
		} catch (Throwable t) {
			return ", GL errors unknown (" + t + ")";
		}
		String s = b.isEmpty() ? ", no GL error" : ", GL errors " + b;
		if (say != null && !b.isEmpty()) {
			OrbitalMod.LOGGER.info("orbital: GL: {}{}", say, s);
		}
		return s;
	}
}
