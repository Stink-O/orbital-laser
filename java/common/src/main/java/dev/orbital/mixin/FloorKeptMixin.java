package dev.orbital.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * [rcfix] The world's lowest layer (its bedrock floor) left as it is by a strike's own commands (`fill`, `setblock`, `clone`...):
 * a block they would set there is not set (world/edit/FloorKept). The block edits keep it themselves (`ActiveEdit`).
 */
@Mixin(Level.class)
abstract class FloorKeptMixin {
	@Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("HEAD"), cancellable = true,
			require = 0)
	private void orbital$keepFloor(BlockPos pos, BlockState state, int flags, int recursionLeft, CallbackInfoReturnable<Boolean> cir) {
		if (dev.orbital.world.edit.FloorKept.refuse((Level) (Object) this, pos)) {
			cir.setReturnValue(false);
		}
	}
}
