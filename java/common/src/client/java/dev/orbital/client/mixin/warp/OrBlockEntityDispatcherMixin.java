package dev.orbital.client.mixin.warp;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.orbital.client.warp.OrCarried;
import dev.orbital.client.warp.OrEntityWarp;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The block entities (chests, signs, beds, banners...) on the Orrery's islands (OrEntityWarp): the game's extraction is repeated for one an island carries,
 * with its distance test asked where it is drawn (the camera put back where the island's land lay), its render state is told its island, and the island's
 * turn and move are put on its pose before its renderer runs. Sodium extracts through this method too. With the warp off, each hook is the one test
 * {@code OrEntityWarp.live}. Its priority is below the usual, so its head hook runs first: EntityCulling's, at the same head, leaves out a block
 * entity whose real place is out of view, and a carried one is drawn elsewhere (client/compat/EntityCullingCompat has the rest).
 */
@Mixin(value = BlockEntityRenderDispatcher.class, priority = 900)
public abstract class OrBlockEntityDispatcherMixin {
	@Shadow
	private Vec3 cameraPos;

	@Shadow
	public abstract <E extends BlockEntity, S extends BlockEntityRenderState> BlockEntityRenderer<E, S> getRenderer(E blockEntity);

	@Inject(method = "tryExtractRenderState", at = @At("HEAD"), cancellable = true)
	private <E extends BlockEntity, S extends BlockEntityRenderState> void orbital$orreryExtract(E blockEntity, float partialTicks,
			ModelFeatureRenderer.CrumblingOverlay breakProgress, boolean isGloballyRendered, CallbackInfoReturnable<S> cir) {
		if (!OrEntityWarp.live) {
			return;
		}
		int island = OrEntityWarp.islandOfBlock(blockEntity.getBlockPos());
		if (island < 0) {
			return;
		}
		// (the game's own steps, as BlockEntityRenderDispatcher.tryExtractRenderState has them, the distance test asked of the camera put back where the land lay)
		BlockEntityRenderer<E, S> renderer = this.getRenderer(blockEntity);
		Vec3 camera = OrEntityWarp.cameraFor(island, this.cameraPos);
		if (renderer == null || !blockEntity.hasLevel() || !blockEntity.getType().isValid(blockEntity.getBlockState())
				|| isGloballyRendered != renderer.shouldRenderOffScreen() || !renderer.shouldRender(blockEntity, camera)) {
			cir.setReturnValue(null);
			return;
		}
		S state = renderer.createRenderState();
		// (the renderer's own distances, a sign's text range among them, are of the camera put back where the island's land lay too)
		renderer.extractRenderState(blockEntity, state, partialTicks, camera, breakProgress);
		if (state instanceof OrCarried c) {
			c.orbital$island(island);
		}
		cir.setReturnValue(state);
	}

	@Inject(method = "submit", at = @At("HEAD"))
	private <S extends BlockEntityRenderState> void orbital$orreryCarry(S state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, CameraRenderState camera,
			CallbackInfo ci) {
		if (OrEntityWarp.live && state instanceof OrCarried c && c.orbital$island() >= 0) {
			OrEntityWarp.carryBlock(poseStack, state.blockPos, c.orbital$island());
		}
	}
}
