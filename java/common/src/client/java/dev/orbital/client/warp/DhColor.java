package dev.orbital.client.warp;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.opengl.FrameBufferCache;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiBlazeTextureWrapper;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderProxy;
import com.seibel.distanthorizons.api.objects.DhApiResult;
import dev.orbital.OrbitalMod;
import dev.orbital.client.mixin.GlTextureInvoker;
import dev.orbital.client.mixin.GlTextureViewInvoker;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.ARBDirectStateAccess;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;

/**
 * Distant Horizons' colour picture, for FoldBlend (Fold round 2, `blend`): handed over after it has drawn each frame while the Fold's band
 * is on (DhWarp.counted). Its Blaze renderer hands out the game's own texture; its OpenGL renderer only a texture's number, wrapped here in
 * the game's texture class (never closed: that would delete its texture), as DhDepth wraps its depth. Only touched with Distant Horizons
 * loaded (its API is compile-only).
 */
final class DhColor {
	private DhColor() {}

	private static int glId, glW, glH;
	private static GpuTextureView glView;
	private static boolean failed, said;

	/** After Distant Horizons has drawn (render thread): its picture to FoldBlend while the Fold's band is on, else none. */
	static void afterFrame() {
		if (!FoldBlend.on || failed || FoldNative.seamOutNow() <= 0f) {
			FoldBlend.picture(null, "none");
			return;
		}
		try {
			IDhApiRenderProxy proxy = DhApi.Delayed.renderProxy;
			if (proxy == null) {
				FoldBlend.picture(null, "no proxy");
				return;
			}
			GpuTextureView found = null;
			String how = "none";
			DhApiResult<IDhApiBlazeTextureWrapper> r = proxy.getDhColorTextureBlazeWrapper();
			if (r != null && r.success && r.payload != null) {
				Object o = r.payload.getWrappedMcObject();
				if (o instanceof Object[] arr) {
					for (Object x : arr) {
						if (x instanceof GpuTextureView v) {
							found = v;
						}
					}
				} else if (o instanceof GpuTextureView v) {
					found = v;
				}
				how = "its Blaze texture";
			}
			if (found == null) {
				DhApiResult<Integer> g = proxy.getDhColorTextureGlId();
				if (g != null && g.success && g.payload != null && g.payload > 0) {
					found = glView(g.payload);
					how = "its OpenGL texture " + g.payload;
				}
			}
			if (!said) {
				said = true;
				OrbitalMod.LOGGER.info("orbital: the Fold's band is blended into Distant Horizons' picture: {} ({})", found != null ? "found" : "NOT found (the band drops columns as before)", how);
			}
			FoldBlend.picture(found, how);
		} catch (Throwable t) {
			failed = true;
			FoldBlend.picture(null, "failed");
			OrbitalMod.LOGGER.warn("orbital: reading Distant Horizons' picture for the Fold's band failed ({}): the band drops columns as before", t.toString());
		}
	}

	private static GpuTextureView glView(int id) {
		if (!(Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTextureView().texture() instanceof GlTexture ours)) {
			return null; // (not the OpenGL backend)
		}
		int w = 0, h = 0, format = 0;
		if (GL.getCapabilities().GL_ARB_direct_state_access) {
			w = ARBDirectStateAccess.glGetTextureLevelParameteri(id, 0, GL11C.GL_TEXTURE_WIDTH);
			h = ARBDirectStateAccess.glGetTextureLevelParameteri(id, 0, GL11C.GL_TEXTURE_HEIGHT);
			format = ARBDirectStateAccess.glGetTextureLevelParameteri(id, 0, GL11C.GL_TEXTURE_INTERNAL_FORMAT);
		}
		if (w <= 0 || h <= 0) {
			return null;
		}
		if (glView == null || id != glId || w != glW || h != glH) {
			GpuFormat f = switch (format) {
				case GL30C.GL_RGBA16F -> GpuFormat.RGBA16_FLOAT;
				case GL30C.GL_RGBA32F -> GpuFormat.RGBA32_FLOAT;
				case GL11C.GL_RGB10_A2 -> GpuFormat.RGB10A2_UNORM;
				case GL11C.GL_RGBA16 -> GpuFormat.RGBA16_UNORM;
				default -> GpuFormat.RGBA8_UNORM;
			};
			FrameBufferCache cache = ((GlTextureInvoker) (Object) ours).orbital$frameBufferCache();
			GlTexture tex = GlTextureInvoker.orbital$create(GpuTexture.USAGE_TEXTURE_BINDING, "Distant Horizons' colour (OpenGL)", f, w, h, 1, 1, id, cache);
			glView = GlTextureViewInvoker.orbital$create(tex, 0, 1, cache);
			glId = id;
			glW = w;
			glH = h;
		}
		return glView;
	}
}
