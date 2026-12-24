package dev.orbital.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ThrottlingChunkTaskDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The game's throttle on a level's players' chunk loading (4 chunks in execution at once, `ThrottlingChunkTaskDispatcher`) widened
 * while a strike is on (world/ChunkLoading): a flying player's land kept loading through an Earthquake. The field's value changed as it is
 * read, not the read replaced (@Redirect): another mod's hook on the same read stays, and this one works on what it gives.
 */
@Mixin(ThrottlingChunkTaskDispatcher.class)
abstract class PlayerLoadingWidthMixin {
	@ModifyExpressionValue(method = "popTasks", at = @At(value = "FIELD", target = "Lnet/minecraft/server/level/ThrottlingChunkTaskDispatcher;maxChunksInExecution:I"), require = 0)
	private int orbital$width(int chunks) {
		return dev.orbital.world.ChunkLoading.width(chunks);
	}
}
