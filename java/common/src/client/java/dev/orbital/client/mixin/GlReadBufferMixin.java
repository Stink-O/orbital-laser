package dev.orbital.client.mixin;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import org.lwjgl.opengl.GL30C;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game reads a depth texture back with its one framebuffer for reading set to no colour buffer, and leaves it so: every colour copy
 * after it (a strike's copy of the picture, a screenshot) then reads nothing and comes out black. The game itself hardly does it;
 * Distant Horizons from 3.4 does each frame (the depth under the crosshair, for its zoom), so every strike made the world black. Put back
 * here while that framebuffer is still bound, as the read ends.
 */
@Mixin(targets = "com.mojang.renderpearl.backend.opengl.GlCommandEncoder")
public abstract class GlReadBufferMixin {
	@Inject(method = "copyTextureToBuffer(Lcom/mojang/renderpearl/api/textures/GpuTexture;Lcom/mojang/renderpearl/api/buffers/GpuBuffer;JLjava/lang/Runnable;IIIII)V",
			at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/backend/opengl/GlStateManager;_glBindFramebuffer(II)V"))
	private void orbital$colourReadAgain(GpuTexture source, GpuBuffer destination, long offset, Runnable callback, int mipLevel, int x, int y, int width, int height,
			CallbackInfo ci) {
		if (source.getFormat().hasDepthAspect()) {
			GlStateManager._glReadBuffer(GL30C.GL_COLOR_ATTACHMENT0);
		}
	}
}
