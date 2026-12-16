package dev.orbital.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.orbital.client.ClientFx;
import dev.orbital.client.StrikeShader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.OptionsRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The strike passes' hooks in the game's frame:
 * <ul>
 * <li>the projection the level is really drawn with, handed to StrikeShader (`levelProjection`);</li>
 * <li>the camera shake put on the view (`shake`);</li>
 * <li>the passes drawn after an Iris shader pack's picture (`drawAfterShaderPack`);</li>
 * <li>the frame's timings, for measuring only.</li>
 * </ul>
 * The mixin config is not required: if a hook can't apply (another mod changed the method), the game still runs without it.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	/**
	 * `renderLevel` makes the level's projection in a local (the camera's projection with the view bob, the hurt tilt and the
	 * nausea wobble on it) and only hands it to the projection buffer; the passes need that same matrix, or their effects would
	 * slide over the land each step the view bobs. So it is copied to StrikeShader on its way into the buffer, unchanged.
	 */
	@ModifyArg(method = "renderLevel", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"),
			index = 0)
	private Matrix4f orbital$levelProjection(Matrix4f levelProjection) {
		StrikeShader.captureProjection(levelProjection);
		return levelProjection;
	}

	/**
	 * The strike's camera shake (ClientFx.pose: Horizon's own), put on the view under the hurt tilt and the walking bob, as
	 * Horizon does (`shake * bob`): only the level's matrix, not the hand's.
	 */
	@ModifyArg(method = "renderLevel", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/GameRenderer;bobHurt(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V"),
			index = 1)
	private PoseStack orbital$shake(PoseStack bob) {
		Minecraft mc = Minecraft.getInstance();
		Matrix4f shake = ClientFx.pose(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false), mc.options.screenEffectScale().get().floatValue());
		if (shake != null) {
			bob.mulPose(shake);
		}
		return bob;
	}

	// (for measuring only, off unless `tools/mcctl.py gpu on` / `spans on`: the card's time over the whole frame, GpuFrames, and the
	// render thread's beside it, GpuSpans "frame")
	@Inject(method = "render", at = @At("HEAD"))
	private void orbital$gpuFrameStart(CallbackInfo ci) {
		dev.orbital.client.GpuFrames.frameStart();
		dev.orbital.client.GpuSpans.begin("frame");
		orbital$prof = dev.orbital.client.Prof.begin("render");
		// (before the level draws anything: the Orrery's frame is taken at this frame's own clock, StrikeShader.frameStart)
		StrikeShader.frameStart();
	}

	@org.spongepowered.asm.mixin.Unique
	private static Object orbital$prof;

	@Inject(method = "render", at = @At("RETURN"))
	private void orbital$gpuFrameEnd(CallbackInfo ci) {
		dev.orbital.client.Prof.end(orbital$prof);
		orbital$prof = null;
		dev.orbital.client.GpuSpans.end("frame");
		dev.orbital.client.GpuFrames.frameEnd();
	}

	/**
	 * With an Iris shader pack on, the pack lays its finished picture over the screen at the end of the level's drawing, over the
	 * passes drawn there (StrikeShader.render). `render3dHud` comes straight after it, with the level's depth not yet cleared for
	 * the hand, so the passes are drawn here instead under a pack (StrikeShader.renderLate does nothing without one).
	 */
	@Inject(method = "render3dHud", at = @At("HEAD"))
	private void orbital$drawAfterShaderPack(CameraRenderState cameraState, PlayerRenderState playerState, OptionsRenderState optionsState,
			boolean consistentDepthRequired, CallbackInfo ci) {
		StrikeShader.renderLate((GameRenderer) (Object) this, cameraState);
	}
}
