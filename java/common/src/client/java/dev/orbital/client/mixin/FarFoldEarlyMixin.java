package dev.orbital.client.mixin;

import dev.orbital.client.StrikeShader;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The Fold's grid over the far land drawn before the game's terrain (polish-far, 2026-12-13): at the end of `prepareTranslucents`, in
 * the level's main pass but before its solid render pass opens (where Distant Horizons draws its land), so the terrain's warp can
 * crossfade the seam's band into it (client/farland/FarLand.beforeTerrain, client/warp/FoldBlend). Without it the band drops columns as before.
 */
@Mixin(LevelRenderer.class)
public abstract class FarFoldEarlyMixin {
	@Shadow
	@Final
	private LevelRenderState levelRenderState;

	@Inject(method = "prepareTranslucents", at = @At("TAIL"))
	private void orbital$farFoldEarly(CallbackInfo ci) {
		StrikeShader.beforeTerrain(levelRenderState.cameraRenderState);
	}
}
