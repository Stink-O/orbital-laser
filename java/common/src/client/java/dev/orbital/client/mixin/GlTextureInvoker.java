package dev.orbital.client.mixin;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.backend.opengl.FrameBufferCache;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * GlTexture's protected constructor, to hand the strike passes a texture another mod made with plain OpenGL (Distant Horizons'
 * depth under its OpenGL renderer: DhDepth), and the framebuffer cache every texture of the device shares.
 */
@Mixin(GlTexture.class)
public interface GlTextureInvoker {
	@Invoker("<init>")
	static GlTexture orbital$create(int usage, String label, GpuFormat format, int width, int height, int depthOrLayers, int mipLevels, int id,
			FrameBufferCache frameBufferCache) {
		throw new AssertionError();
	}

	@Accessor("frameBufferCache")
	FrameBufferCache orbital$frameBufferCache();
}
