package dev.orbital.client.mixin;

import com.mojang.renderpearl.backend.opengl.FrameBufferCache;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import com.mojang.renderpearl.backend.opengl.GlTextureView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** GlTextureView's protected constructor: a view of a texture made with GlTextureInvoker. */
@Mixin(GlTextureView.class)
public interface GlTextureViewInvoker {
	@Invoker("<init>")
	static GlTextureView orbital$create(GlTexture texture, int baseMipLevel, int mipLevels, FrameBufferCache frameBufferCache) {
		throw new AssertionError();
	}
}
