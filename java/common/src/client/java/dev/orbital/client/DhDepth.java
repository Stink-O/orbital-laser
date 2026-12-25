package dev.orbital.client;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.opengl.FrameBufferCache;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiBlazeTextureWrapper;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderProxy;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeGenericObjectRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiCancelableEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.DhApiResult;
import com.seibel.distanthorizons.api.objects.math.DhApiMat4f;
import dev.orbital.OrbitalMod;
import dev.orbital.client.mixin.GlTextureInvoker;
import dev.orbital.client.mixin.GlTextureViewInvoker;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.ARBDirectStateAccess;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL30C;

/**
 * Distant Horizons' far terrain, for the strike passes: its depth picture and how to read it. The passes see only the game's own
 * depth, where Distant Horizons' land is sky, so they drew stars, haze and far wrecks over it; StrikeShader folds this depth into
 * theirs. Only touched when Distant Horizons is loaded (its API is compile-only).
 */
final class DhDepth {
	/** Its projection's depth terms: a view distance `d` along the view axis is at depth (A*(-d) + B)/d, so d = B/(depth + A). */
	static volatile float a;
	static volatile float b;
	/** The depth its far land clears to (1, or 0 with a reversed depth). */
	static volatile float farDepth = 1f;
	/** Whether its depth picture holds its projection's -1..1 range (mapped to 0..1) rather than 0..1 as it is. */
	static volatile boolean negOneRange;
	private static volatile long lastNs;
	private static boolean logged;

	private DhDepth() {}

	static void register() {
		try {
			DhApi.events.bind(DhApiBeforeRenderEvent.class, new DhApiBeforeRenderEvent() {
				@Override
				public void beforeRender(DhApiCancelableEventParam<DhApiRenderParam> e) {
					capture(e.value);
				}
			});
			// (its own clouds not drawn once a strike has thinned them all away: StrikeClouds)
			DhApi.events.bind(DhApiBeforeGenericObjectRenderEvent.class, new DhApiBeforeGenericObjectRenderEvent() {
				@Override
				public void beforeRender(DhApiCancelableEventParam<DhApiBeforeGenericObjectRenderEvent.EventParam> e) {
					if (StrikeClouds.clear() && "Clouds".equalsIgnoreCase(e.value.resourceLocationPath)) {
						e.cancelEvent();
					}
				}
			});
			OrbitalMod.LOGGER.info("orbital: Distant Horizons found: the strike passes will see its far terrain");
		} catch (Throwable t) {
			OrbitalMod.LOGGER.warn("orbital: Distant Horizons found but its API could not be bound; the strike passes will not see its far terrain", t);
		}
	}

	private static void capture(DhApiRenderParam p) {
		if (p == null || p.dhProjectionMatrix == null) {
			return;
		}
		DhApiMat4f m = p.dhProjectionMatrix;
		// (a perspective matrix's -1 sits beside its depth translation; which side it is on says how the fields are laid out)
		float bb;
		if (Math.abs(m.m32 + 1f) < 1e-3f) {
			bb = m.m23;
		} else if (Math.abs(m.m23 + 1f) < 1e-3f) {
			bb = m.m32;
		} else {
			return;
		}
		a = m.m22;
		b = bb;
		lastNs = System.nanoTime();
	}

	/** Its depth picture as drawn this frame, or null when it has not drawn lately (switched off, no world, not set up). */
	static GpuTextureView view() {
		if (System.nanoTime() - lastNs > 250_000_000L) {
			return null;
		}
		try {
			IDhApiRenderProxy proxy = DhApi.Delayed.renderProxy;
			if (proxy == null) {
				return null;
			}
			farDepth = proxy.getDepthDirection().farDepth;
			negOneRange = proxy.getDepthRange() == com.seibel.distanthorizons.api.enums.config.EDhApiDepthRange.NEG_ONE_TO_POS_ONE;
			GpuTextureView found = null;
			String how = "none";
			// (its Blaze renderer hands out the game's own kind of texture)
			DhApiResult<IDhApiBlazeTextureWrapper> r = proxy.getDhDepthTextureBlazeWrapper();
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
			// (its OpenGL renderer, the one it uses with Iris installed, pack or no pack, has only an OpenGL texture's number)
			if (found == null) {
				DhApiResult<Integer> g = proxy.getDhDepthTextureGlId();
				if (g != null && g.success && g.payload != null && g.payload > 0) {
					found = glView(g.payload);
					how = "its OpenGL texture " + g.payload;
				}
			}
			if (found != null ? !logged : ++misses == 200) {
				logged = found != null;
				OrbitalMod.LOGGER.info("orbital: Distant Horizons' depth: {} ({}, {}x{}), range {}, direction {}, terms A {} B {}",
						found != null ? "found" : "NOT found (the strike passes draw without its far terrain)", how,
						found != null ? found.getWidth(0) : 0, found != null ? found.getHeight(0) : 0, proxy.getDepthRange(),
						proxy.getDepthDirection(), a, b);
			}
			if (found != null) {
				sizeNote(found, how);
			}
			return found;
		} catch (Throwable t) {
			if (!failed) {
				failed = true;
				OrbitalMod.LOGGER.warn("orbital: reading Distant Horizons' depth failed; the strike passes draw without its far terrain", t);
			}
			return null;
		}
	}

	private static int seenW, seenH, mainSeenW, mainSeenH;

	/** A line each time its depth picture or the game's picture changes size (a window resized), saying whether the two agree. */
	private static void sizeNote(GpuTextureView v, String how) {
		int w = v.getWidth(0), h = v.getHeight(0);
		GpuTextureView main = Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTextureView();
		int mw = main.getWidth(0), mh = main.getHeight(0);
		if (w == seenW && h == seenH && mw == mainSeenW && mh == mainSeenH) {
			return;
		}
		boolean first = seenW == 0;
		seenW = w;
		seenH = h;
		mainSeenW = mw;
		mainSeenH = mh;
		if (!first || w != mw || h != mh) {
			OrbitalMod.LOGGER.info("orbital: Distant Horizons' depth ({}) is {}x{}, the game's picture {}x{}{}", how, w, h, mw, mh,
					w == mw && h == mh ? "" : ": NOT the same size");
		}
	}

	private static int misses;
	private static boolean failed;
	private static int glId;
	private static int glW;
	private static int glH;
	private static GpuTextureView glView;

	/**
	 * A view the passes can sample of a texture Distant Horizons made with plain OpenGL: the game's texture class around its number.
	 * Never closed (closing would delete Distant Horizons' texture); a new one when it makes a new texture or resizes it.
	 */
	private static GpuTextureView glView(int id) {
		if (!(Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTextureView().texture() instanceof GlTexture ours)) {
			return null; // (not the OpenGL backend)
		}
		int w = ours.getWidth(0), h = ours.getHeight(0), format = 0;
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
				case GL30C.GL_DEPTH24_STENCIL8 -> GpuFormat.D24_UNORM_S8_UINT;
				case GL30C.GL_DEPTH32F_STENCIL8 -> GpuFormat.D32_FLOAT_S8_UINT;
				case GL14C.GL_DEPTH_COMPONENT16 -> GpuFormat.D16_UNORM;
				default -> GpuFormat.D32_FLOAT;
			};
			FrameBufferCache cache = ((GlTextureInvoker) (Object) ours).orbital$frameBufferCache();
			GlTexture tex = GlTextureInvoker.orbital$create(GpuTexture.USAGE_TEXTURE_BINDING, "Distant Horizons' depth (OpenGL)", f, w, h, 1, 1, id, cache);
			glView = GlTextureViewInvoker.orbital$create(tex, 0, 1, cache);
			glId = id;
			glW = w;
			glH = h;
		}
		return glView;
	}
}
