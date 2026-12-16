package dev.orbital.mixin;

import net.minecraft.network.protocol.common.ServerCommonPacketListener;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * [forceload] The wheel's STOP STRIKE noted as it arrives (the network thread), before the loader queues its handler behind the
 * server's other tasks: dev.orbital.StopLatch plays it at the start of the next tick. Nothing else is touched; the packet goes on
 * to the loader as before.
 */
@Mixin(ServerboundCustomPayloadPacket.class)
abstract class StopPayloadMixin {
	@Inject(method = "handle(Lnet/minecraft/network/protocol/common/ServerCommonPacketListener;)V", at = @At("HEAD"))
	private void orbital$stopEarly(ServerCommonPacketListener listener, CallbackInfo ci) {
		if (((ServerboundCustomPayloadPacket) (Object) this).payload() instanceof dev.orbital.SettingsNet.StopStrike
				&& listener instanceof ServerGamePacketListenerImpl game && game.player != null) {
			dev.orbital.StopLatch.arrived(game.player);
		}
	}
}
