package dev.orbital.fabric.client;

import dev.orbital.client.platform.ClientPlatform;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The common client code's ClientPlatform on Fabric: Fabric API's client networking and key bindings. */
public final class FabricClientPlatform implements ClientPlatform {
	@Override
	public <T extends CustomPacketPayload> void receive(CustomPacketPayload.Type<T> type, Consumer<T> handler) {
		ClientPlayNetworking.registerGlobalReceiver(type, (payload, context) -> handler.accept(payload));
	}

	@Override
	public void send(CustomPacketPayload payload) {
		// (a server without the mod is sent nothing, as on NeoForge)
		if (ClientPlayNetworking.canSend(payload.type())) {
			ClientPlayNetworking.send(payload);
		}
	}

	@Override
	public boolean canSend(CustomPacketPayload.Type<?> type) {
		return ClientPlayNetworking.canSend(type);
	}

	@Override
	public KeyMapping registerKey(KeyMapping key) {
		return KeyMappingHelper.registerKeyMapping(key);
	}
}
