package dev.orbital.mixin;

import net.minecraft.server.level.ThrottlingChunkTaskDispatcher;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * The game's throttle on a level's players' chunk loading (4 chunks in execution at once, `ThrottlingChunkTaskDispatcher`) widened
 * while a strike is on (world/ChunkLoading): a flying player's land kept loading through an Earthquake.
 */
@Mixin(ThrottlingChunkTaskDispatcher.class)
abstract class PlayerLoadingWidthMixin {
	@Shadow
	@Final
	private int maxChunksInExecution;

	@Redirect(method = "popTasks", at = @At(value = "FIELD", target = "Lnet/minecraft/server/level/ThrottlingChunkTaskDispatcher;maxChunksInExecution:I"), require = 0)
	private int orbital$width(ThrottlingChunkTaskDispatcher self) {
		return dev.orbital.world.ChunkLoading.width(this.maxChunksInExecution);
	}
}
