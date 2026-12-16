package dev.orbital.test.mixin.client;

import dev.orbital.client.StrikeShader;
import dev.orbital.test.client.FrameClock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** TEST ONLY. Times the strike passes alone, inside the frame (FrameClock). */
@Mixin(value = StrikeShader.class, remap = false)
public abstract class StrikePassClockMixin {
	@Inject(method = "run", at = @At("HEAD"))
	private static void orbitalTest$start(CallbackInfo ci) {
		FrameClock.passStart();
	}

	@Inject(method = "run", at = @At("RETURN"))
	private static void orbitalTest$end(CallbackInfo ci) {
		FrameClock.passEnd();
	}
}
