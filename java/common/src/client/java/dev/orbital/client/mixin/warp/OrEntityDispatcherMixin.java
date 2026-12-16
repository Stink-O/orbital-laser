package dev.orbital.client.mixin.warp;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.orbital.client.warp.OrEntityWarp;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The entities the Orrery's islands carry (OrEntityWarp): whether one is drawn is asked where it is drawn ({@code shouldRender}, which Sodium's own entity culling
 * sits under), its render state is told its island as it is extracted, and the island's turn and move are put on its pose before its renderer runs. With the
 * warp off, each hook is the one test {@code OrEntityWarp.live}.
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class OrEntityDispatcherMixin {
	@Shadow
	public abstract <T extends Entity> EntityRenderer<? super T, ?> getRenderer(T entity);

	@Shadow
	public abstract <S extends EntityRenderState> EntityRenderer<?, ? super S> getRenderer(S state);

	@Shadow
	public Camera camera;

	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private <E extends Entity> void orbital$orreryCull(E entity, Frustum culler, double camX, double camY, double camZ, float partialTicks, CallbackInfoReturnable<Boolean> cir) {
		if (OrEntityWarp.live) {
			int v = OrEntityWarp.cull(entity, this.getRenderer(entity), culler, camX, camY, camZ, partialTicks);
			if (v >= 0) {
				cir.setReturnValue(v == 1);
			}
		}
	}

	/** The distance an entity is from the camera, which its name tag's and its shadow's range go by: asked where the entity is drawn. */
	@Inject(method = "distanceToSqr", at = @At("HEAD"), cancellable = true)
	private void orbital$orreryDistance(Entity entity, CallbackInfoReturnable<Double> cir) {
		if (OrEntityWarp.live && this.camera != null) {
			double d = OrEntityWarp.distanceToSqr(entity, this.camera.position());
			if (d >= 0.0) {
				cir.setReturnValue(d);
			}
		}
	}

	@Inject(method = "extractEntity", at = @At("RETURN"))
	private <E extends Entity> void orbital$orreryTag(E entity, float partialTicks, CallbackInfoReturnable<EntityRenderState> cir) {
		if (OrEntityWarp.live) {
			OrEntityWarp.tag(cir.getReturnValue(), entity);
		}
	}

	@Inject(method = "submit", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"))
	@SuppressWarnings({"unchecked", "rawtypes"})
	private <S extends EntityRenderState> void orbital$orreryCarry(S renderState, CameraRenderState camera, double x, double y, double z, PoseStack poseStack,
			SubmitNodeCollector submitNodeCollector, CallbackInfo ci) {
		if (OrEntityWarp.live && renderState instanceof dev.orbital.client.warp.OrCarried c && c.orbital$island() >= 0) {
			EntityRenderer r = this.getRenderer(renderState);
			OrEntityWarp.carry(poseStack, renderState, r.getRenderOffset(renderState));
		}
	}

	@Inject(method = "submit", at = @At("RETURN"))
	private <S extends EntityRenderState> void orbital$orreryDone(S renderState, CameraRenderState camera, double x, double y, double z, PoseStack poseStack,
			SubmitNodeCollector submitNodeCollector, CallbackInfo ci) {
		if (OrEntityWarp.live) {
			OrEntityWarp.carried();
		}
	}
}
