package dev.orbital.client.mixin.warp;

import dev.orbital.client.warp.DhFade;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Distant Horizons' own fade of the game's picture into its far land (its "Vanilla Fade", both passes, either renderer: {@code ClientApi.renderFadeOpaque}
 * after the game's solid pass and {@code renderFadeTransparent} after its translucent one) left out while an Orrery is up ({@link DhFade}). Off, each hook is
 * one test of a static. Only when the game has Distant Horizons: the audit leaves a mixin into its classes out when they are not there.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.api.internal.ClientApi", remap = false)
public abstract class DhFadeMixin {
	@Inject(method = "renderFadeOpaque", at = @At("HEAD"), cancellable = true, require = 0)
	private void orbital$noOpaqueFade(CallbackInfo ci) {
		if (DhFade.suppress()) {
			ci.cancel();
		}
	}

	@Inject(method = "renderFadeTransparent", at = @At("HEAD"), cancellable = true, require = 0)
	private void orbital$noTransparentFade(CallbackInfo ci) {
		if (DhFade.suppress()) {
			ci.cancel();
		}
	}
}
