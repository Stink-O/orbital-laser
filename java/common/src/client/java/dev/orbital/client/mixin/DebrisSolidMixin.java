package dev.orbital.client.mixin;

import com.mojang.renderpearl.api.commands.RenderPass;
import dev.orbital.client.debris.DebrisRender;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The instanced debris' two places in the level's drawing (client/debris/DebrisRender): its buffers written as the level's render
 * starts (no pass is open), and its one draw at the end of the solid pass, after the entities' solid features, in that pass (its
 * colour and depth, its uniforms).
 */
@Mixin(LevelRenderer.class)
public abstract class DebrisSolidMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void orbital$debrisPrepare(CallbackInfo ci) {
		DebrisRender.prepare();
	}

	@Inject(method = "executeSolid", at = @At("TAIL"))
	private void orbital$debrisDraw(ChunkSectionsToRender chunks, FeatureRenderDispatcher.PreparedFrame frame, RenderPass pass, CallbackInfo ci) {
		DebrisRender.drawInSolid(pass);
	}
}
