package dev.orbital.test.mixin.client;

import dev.orbital.test.client.FrameClock;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** TEST ONLY. Times each frame the client draws (FrameClock). */
@Mixin(GameRenderer.class)
public abstract class FrameClockMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void orbitalTest$start(CallbackInfo ci) {
		FrameClock.frameStart();
	}

	@Inject(method = "render", at = @At("RETURN"))
	private void orbitalTest$end(CallbackInfo ci) {
		FrameClock.frameEnd();
	}
}
