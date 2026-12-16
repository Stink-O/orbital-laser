package dev.orbital.client.mixin.warp;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.orbital.client.warp.DhBlazeWarp;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Distant Horizons' Blaze renderer's render pass (its RenderPassWrapper, which every one of its Blaze passes draws through): its terrain
 * pipelines swapped for the world warp's while a warp is on (DhBlazeWarp.pipeline), and its land's buffers seen as they are drawn
 * (FoldNative's recorded frame, the warp pipelines' first draw ahead). Off, each hook is one test. Not with its OpenGL renderer (Iris
 * installed), which never makes one of these.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.common.render.blaze.wrappers.RenderPassWrapper", remap = false)
public abstract class DhBlazePassMixin {
	@Shadow
	@Final
	private RenderPass renderPass;

	@ModifyVariable(method = "setPipeline", at = @At("HEAD"), argsOnly = true)
	private RenderPipeline orbital$warpPipeline(RenderPipeline pipeline) {
		return DhBlazeWarp.pipeline(pipeline, renderPass);
	}

	@Inject(method = "setVertexBuffer", at = @At("HEAD"))
	private void orbital$vertexBuffer(GpuBuffer buffer, CallbackInfo ci) {
		DhBlazeWarp.vertexBuffer(buffer);
	}

	@Inject(method = "setIndexBuffer", at = @At("HEAD"))
	private void orbital$indexBuffer(GpuBuffer buffer, CallbackInfo ci) {
		DhBlazeWarp.indexBuffer(buffer);
	}

	@Inject(method = "drawIndexed", at = @At("HEAD"))
	private void orbital$drawIndexed(int indexCount, CallbackInfo ci) {
		DhBlazeWarp.drawIndexed(indexCount);
	}
}
