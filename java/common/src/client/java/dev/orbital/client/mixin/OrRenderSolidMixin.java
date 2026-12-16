package dev.orbital.client.mixin;

import com.mojang.renderpearl.api.commands.RenderPass;
import dev.orbital.client.render.OrGpuRender;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The Orrery's boxes and rubble's two places in the level's drawing (client/render/OrGpuRender, package E of the Orrery port; the same
 * two as {@code DebrisSolidMixin}'s): their buffers and poses written as the level's render starts (no pass is open), and their draws
 * at the end of the solid pass, after the entities' solid features, in that pass (its colour and depth, its uniforms).
 */
@Mixin(LevelRenderer.class)
public abstract class OrRenderSolidMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void orbital$orreryPrepare(CallbackInfo ci) {
		OrGpuRender.prepare();
	}

	@Inject(method = "executeSolid", at = @At("TAIL"))
	private void orbital$orreryDraw(ChunkSectionsToRender chunks, FeatureRenderDispatcher.PreparedFrame frame, RenderPass pass, CallbackInfo ci) {
		OrGpuRender.drawInSolid(pass);
	}
}
