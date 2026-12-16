package dev.orbital.client.mixin.warp;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.orbital.client.warp.WarpRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** The pipeline each terrain layer is drawn with, in both ways the game draws them (one draw a section, or one indirect draw a region): the warp's while it is on. */
@Mixin(targets = {
		"net.minecraft.client.renderer.chunk.ChunkSectionsToRender$DrawIndirect",
		"net.minecraft.client.renderer.chunk.ChunkSectionsToRender$DrawSeparate"})
public abstract class ChunkSectionsDrawMixin {
	@ModifyArg(method = "render", at = @At(value = "INVOKE",
			target = "Lcom/mojang/blaze3d/systems/RenderSystem;getCompiledPipeline(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;)Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline;"),
			index = 0)
	private RenderPipeline orbital$pipeline(RenderPipeline pipeline) {
		return WarpRender.swap(pipeline);
	}
}
