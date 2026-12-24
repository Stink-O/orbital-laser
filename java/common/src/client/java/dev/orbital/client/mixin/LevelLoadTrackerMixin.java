package dev.orbital.client.mixin;

import dev.orbital.client.LoadScreen;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A world's loading screen a moment longer while the chosen laser, all of it on disk, is loaded behind it (LoadScreen.hold). Here
 * rather than in the screen: the game asks this both to close the screen and to tell the server the player is in, who until then
 * can't be hurt.
 */
@Mixin(LevelLoadTracker.class)
public abstract class LevelLoadTrackerMixin {
	@Inject(method = "isLevelReady", at = @At("RETURN"), cancellable = true)
	private void orbital$laserToo(CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ() && LoadScreen.hold(this)) {
			cir.setReturnValue(false);
		}
	}
}
