package dev.orbital.client.mixin;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A carry's move in place of the player's own (`client/CarryClient`), as Horizon's `carry_step` replaces the player's movement in
 * their own tick: their walking, gravity, drag, water's push and glide left out, the move made before the tick's position goes
 * to the server, and drawn between ticks as any movement is.
 */
@Mixin(Player.class)
public abstract class PlayerTravelMixin {
	@Inject(method = "travel", at = @At("HEAD"), cancellable = true, require = 1)
	private void orbital$carry(Vec3 input, CallbackInfo ci) {
		if ((Object) this instanceof LocalPlayer p && dev.orbital.client.CarryClient.travel(p)) {
			ci.cancel();
		}
	}
}
