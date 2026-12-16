package dev.orbital.client.mixin;

import dev.orbital.client.render.OrGpuRender;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.OptionsRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * With an Iris shader pack on, the Orrery's boxes and rubble are drawn here, in a pass of their own, at the start of
 * {@code render3dHud} (where the strike passes are drawn under a pack: the pack has laid its finished picture over the screen by now, the
 * level's depth is not yet cleared for the hand), because the solid pass is the pack's. Nothing without one (OrGpuRender.drawLate).
 */
@Mixin(GameRenderer.class)
public abstract class OrRenderLateMixin {
	@Inject(method = "render3dHud", at = @At("HEAD"))
	private void orbital$orreryAfterShaderPack(CameraRenderState cameraState, PlayerRenderState playerState, OptionsRenderState optionsState,
			boolean consistentDepthRequired, CallbackInfo ci) {
		OrGpuRender.drawLate();
	}
}
