package dev.orbital.client.mixin;

import dev.orbital.OrbitalItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * In creative the game drops the hand out of the picture and brings it back whenever an item is used (as after placing a
 * block). For the Orbital Override that was a snap at the start of every hold; its own motion takes over from where it is.
 */
@Mixin(FirstPersonHandsAndItems.class)
public abstract class OverrideUseDipMixin {
	@Inject(method = "itemUsed", at = @At("HEAD"), cancellable = true)
	private void orbital$noDip(InteractionHand hand, CallbackInfo ci) {
		var p = Minecraft.getInstance().player;
		if (p != null && p.getItemInHand(hand).is(OrbitalItems.DESIGNATOR)) {
			ci.cancel();
		}
	}

	/**
	 * The loaded laser's colour is a component of the stack (custom_model_data), so picking another laser made the game treat
	 * the Override as a new item and drop the hand away and bring it back. Between two Overrides the visible item is replaced
	 * at once instead: the colour sweeps and the model's own small pinch plays (OverrideAnim), nothing else. Changing to or
	 * from any other item still plays the game's own swap.
	 */
	@Inject(method = "shouldInstantlyReplaceVisibleItem", at = @At("HEAD"), cancellable = true)
	private void orbital$noDipOnLaserChange(net.minecraft.world.item.ItemStack shown, net.minecraft.world.item.ItemStack next,
			net.minecraft.client.player.LocalPlayer player, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
		if (shown.is(OrbitalItems.DESIGNATOR) && next.is(OrbitalItems.DESIGNATOR)) {
			cir.setReturnValue(true);
		}
	}
}
