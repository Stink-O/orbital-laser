package dev.orbital.client.mixin;

import dev.orbital.client.item.OverrideAnim;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The Orbital Override's own arm pose, as others see the holder (and the holder in third person): the arm comes up in front
 * and holds the rails upright to the sky, eased by the same spring as the item (OverrideAnim.raise), follows the look a
 * little, punches up at the fire and settles, and comes down smoothly when the button is let go. Blended over whatever the
 * arm was doing, so walking and sneaking still show through as it rises and falls.
 */
@Mixin(HumanoidModel.class)
public abstract class OverrideArmMixin {
	@Shadow @Final public ModelPart rightArm;
	@Shadow @Final public ModelPart leftArm;

	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
	private void orbital$overrideArm(HumanoidRenderState state, CallbackInfo ci) {
		if (!(state instanceof AvatarRenderState av)) {
			return;
		}
		float pt = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		OverrideAnim.Pose a = OverrideAnim.sample(av.id, pt);
		float r = a.raise;
		if (Math.abs(r) < 0.002f && Math.abs(a.recoil) < 0.002f) {
			return;
		}
		ModelPart arm = a.left ? leftArm : rightArm;
		float side = a.left ? -1f : 1f;
		float look = state.xRot * (float) (Math.PI / 180.0);
		// (0 hangs down, -PI/2 points ahead; the item stands at right angles to the arm, so a little under level holds it upright)
		float x = -1.18f + 0.45f * look - 0.42f * a.recoil - 0.05f * a.charge;
		float y = -0.1f * side;
		float z = 0.06f * side;
		float w = Math.max(0f, Math.min(1.15f, r));
		arm.xRot += (x - arm.xRot) * w;
		arm.yRot += (y - arm.yRot) * w;
		arm.zRot += (z - arm.zRot) * w;
	}
}
