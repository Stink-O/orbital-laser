package dev.orbital.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.orbital.OrbitalItems;
import dev.orbital.client.item.OverrideFx;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The Orbital Override in first person: the bow's own first-person charge motion is skipped for it (its use animation read as
 * none here only; the third person pose stays the bow's), and its own motion (OverrideFx.firstPerson) goes on just before it
 * is drawn in the hand. The animation's answer is changed, not the call replaced: mods that move the hand hook it too.
 */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class OverrideHandMixin {
	@ModifyExpressionValue(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getUseAnimation()Lnet/minecraft/world/item/ItemUseAnimation;"))
	private ItemUseAnimation orbital$noBowHere(ItemUseAnimation animation, @Local(argsOnly = true) ItemStack stack) {
		return stack.is(OrbitalItems.DESIGNATOR) ? ItemUseAnimation.NONE : animation;
	}

	@Inject(method = "submitArmWithItem", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V",
			ordinal = 1))
	private void orbital$override(PlayerRenderState player, FirstPersonHandsAndItemsRenderState state, float a, float b, InteractionHand hand,
			float swing, ItemStack stack, float equip, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
		if (stack.is(OrbitalItems.DESIGNATOR)) {
			OverrideFx.firstPerson(pose, hand);
		}
	}
}
