package dev.orbital.client.mixin.warp;

import dev.orbital.client.warp.WorldWarp;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game's cave culling (SmartCull, the occlusion graph's faces that cannot see each other) is left out while the world warp is on:
 * the warp may bring what it hides into view. And the fork's render.set-view-offset (the Earthquake's walk, EqClient): the camera drawn
 * that far from where the player's eyes are, as it is placed each frame, so the culling, the terrain and the passes all see it there.
 * And the Orrery's rider's turn ({@code OrClient.viewTurn}): the camera's heading turned as far as the island under them has turned
 * round the machine (a third-person camera swung round the player with it).
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow
	private Vec3 position;

	@Shadow
	private float xRot;

	@Shadow
	private float yRot;

	@Shadow
	protected abstract void setPosition(Vec3 position);

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Shadow
	public abstract boolean isDetached();

	@Shadow
	public abstract net.minecraft.world.entity.Entity entity();

	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void orbital$noSmartCull(CameraRenderState cameraState, DeltaTracker deltaTracker, CallbackInfo ci) {
		if (WorldWarp.active()) {
			cameraState.smartCull = false;
		}
	}

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void orbital$viewOffset(float partialTicks, CallbackInfo ci) {
		double[] o = dev.orbital.client.EqClient.viewOffset();
		if (o == null) {
			o = dev.orbital.client.OrClient.viewOffset();
			float turn = o == null ? 0.0f : dev.orbital.client.OrClient.viewTurn();
			if (turn != 0.0f) {
				if (isDetached() && entity() != null) {
					// (a third-person camera stands back along the old heading: swung round the player's own vertical by the same turn)
					Vec3 at = entity().getPosition(partialTicks);
					double a = Math.toRadians(turn), c = Math.cos(a), s = Math.sin(a);
					double dx = position.x - at.x, dz = position.z - at.z;
					setPosition(new Vec3(at.x + dx * c - dz * s, position.y, at.z + dx * s + dz * c));
				}
				setRotation(yRot + turn, xRot);
			}
		}
		if (o != null && (o[0] != 0.0 || o[1] != 0.0 || o[2] != 0.0)) {
			setPosition(position.add(o[0], o[1], o[2]));
		}
	}
}
