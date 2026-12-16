package dev.orbital.neoforge.mixin;

import dev.orbital.client.platform.ClientEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The end of the level's main pass, where Fabric API's LevelRenderEvents.END_MAIN is (the tail of the main pass's lambda in
 * LevelRenderer.addMainPass): fires ClientEvents.LEVEL_END_MAIN, which draws the strike passes. NeoForge's own nearest event,
 * RenderLevelStageEvent.AfterLevel, comes later (in GameRenderer.renderLevel, after the weather, the clouds and the post passes),
 * so the passes would sit over the rain and clouds there, not under them as on Fabric.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererEndMainMixin {
	@Shadow
	@Final
	private LevelRenderState levelRenderState;

	@Inject(method = "lambda$addMainPass$0", at = @At("TAIL"))
	private void orbital$endMain(CallbackInfo ci) {
		ClientEvents.LEVEL_END_MAIN.fire(l -> l.accept(Minecraft.getInstance().gameRenderer, levelRenderState));
	}
}
