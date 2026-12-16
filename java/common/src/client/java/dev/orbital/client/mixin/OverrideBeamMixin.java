package dev.orbital.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.orbital.OrbitalMod;
import dev.orbital.client.item.OverrideAnim;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The line the Orbital Override sends into the sky as it fires, in the world: straight up from the rails' tips over the
 * holder, in the loaded laser's colour, drawn as the beacon's beam is (a bright core in a soft sheath): a bolt whose head
 * runs up fast and whose tail lets go a moment later and follows (OverrideAnim.bolt). Everyone who sees the holder sees it; the holder in first person sees the item's own line leave
 * the tips (OverrideModel).
 */
@Mixin(LivingEntityRenderer.class)
public abstract class OverrideBeamMixin {
	private static final Identifier ORBITAL$BEAM = OrbitalMod.id("textures/entity/override_beam.png");

	@Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
			at = @At("HEAD"))
	private void orbital$overrideBeam(LivingEntityRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
		if (!(state instanceof AvatarRenderState av) || !OverrideAnim.beamActive(av.id)) {
			return;
		}
		float pt = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		OverrideAnim.Pose a = OverrideAnim.sample(av.id, pt);
		float age = a.fireAge;
		if (age < 0f || age >= OverrideAnim.BEAM_TICKS) {
			return;
		}
		// about where the raised rails' tips are: ahead of the holder, to the hand's side, a little over the head
		double yaw = Math.toRadians(av.bodyRot);
		double fx = -Math.sin(yaw), fz = Math.cos(yaw);
		double side = a.left ? -1 : 1;
		double rx = -fz * side, rz = fx * side;
		float sc = av.scale;
		double x = (fx * 0.55 + rx * 0.4) * sc, z = (fz * 0.55 + rz * 0.4) * sc, y = 1.95 * sc;
		float white = 0.75f * (1f - OverrideAnim.smooth(age / 7f)) + 0.2f;
		int rgb = a.rgb;
		int r = (int) (((rgb >> 16) & 255) + (255 - ((rgb >> 16) & 255)) * white);
		int g = (int) (((rgb >> 8) & 255) + (255 - ((rgb >> 8) & 255)) * white);
		int b = (int) ((rgb & 255) + (255 - (rgb & 255)) * white);
		for (int n = 0; n < OverrideAnim.bolts(); n++) {
			float[] bolt = OverrideAnim.bolt(age, n);
			if (bolt == null) {
				continue;
			}
			// (the head's whole way up is 900 blocks; the tail lifts off slower than that, so that from near by and from far
			// off there is time to see it go; the bolt's width in the world)
			float from = bolt[0] * 220f, to = bolt[1] * 900f;
			float core = 0.085f * bolt[2] * sc;
			pose.pushPose();
			pose.translate(x - 0.5, y + from, z - 0.5);
			BeaconRenderer.submitBeaconBeam(pose, collector, ORBITAL$BEAM, 1f, av.ageInTicks, 0, Math.max(1, (int) Math.ceil(to - from)),
					0xFF000000 | (r << 16) | (g << 8) | b, core, core * 2.6f);
			pose.popPose();
		}
	}
}
