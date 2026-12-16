package dev.orbital.client.mixin.warp;

import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.orbital.client.warp.WarpRender;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game's terrain drawing, for the world warp: before a group of layers is drawn the pass is given the warp's numbers
 * (WarpRender.bind) and after it they are let go (WarpRender.done). Off, each hook is one test of one flag. The opaque group is
 * drawn once more as render.warp-on's copy when one is asked for (WarpRender.wantsCopy: the Earthquake's falling trees). With the warp
 * off, a warp pipeline of a group's layers built and never drawn is drawn once, into one pixel (WarpRender.primeAfterLayers), as
 * Sodium's drawing does (SodiumDefaultChunkRendererMixin).
 */
@Mixin(ChunkSectionsToRender.class)
public abstract class ChunkSectionsToRenderMixin {
	@Shadow
	private void renderLayers(ChunkSectionLayer[] layers, GpuSampler sampler, RenderPass pass, GpuTextureView atlas, GpuTextureView lightmap,
			RenderPipeline override, RenderPipeline overrideMultidraw) {}

	@Inject(method = "renderLayers", at = @At("HEAD"))
	private void orbital$bind(ChunkSectionLayer[] layers, GpuSampler sampler, RenderPass pass, GpuTextureView atlas, GpuTextureView lightmap,
			RenderPipeline override, RenderPipeline overrideMultidraw, CallbackInfo ci) {
		WarpRender.bind(pass);
	}

	@Inject(method = "renderGroup", at = @At("RETURN"))
	private void orbital$copy(ChunkSectionLayerGroup group, RenderPass pass, GpuSampler sampler, GpuTextureView atlas, boolean wireframe, CallbackInfo ci) {
		if (!wireframe && WarpRender.wantsCopy(group == ChunkSectionLayerGroup.TRANSLUCENT)) {
			ChunkSectionsToRender self = (ChunkSectionsToRender) (Object) this;
			WarpRender.copyPass(() -> self.renderGroup(group, pass, sampler, atlas, false));
		}
	}

	@Inject(method = "renderLayers", at = @At("RETURN"))
	private void orbital$done(ChunkSectionLayer[] layers, GpuSampler sampler, RenderPass pass, GpuTextureView atlas, GpuTextureView lightmap,
			RenderPipeline override, RenderPipeline overrideMultidraw, CallbackInfo ci) {
		if (override == null && dev.orbital.client.copy.CopyClient.active()) {
			// (the Orrery's saved copy of the land (job W2): its chunks of these layers drawn after the game's own, with the warp's numbers still bound)
			dev.orbital.client.copy.CopyClient.draw(layers, pass);
		}
		WarpRender.done();
		// (a warp's pipeline for one of these layers, built and never drawn: the layers drawn once more now, that one with it, into one
		// pixel, so its first real draw does not stall and the firer's LOADING ends: WarpRender.warpPrimed)
		WarpRender.primeAfterLayers(pass, () -> renderLayers(layers, sampler, pass, atlas, lightmap, override, overrideMultidraw));
	}
}
