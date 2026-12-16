package dev.orbital.client.platform;

import dev.orbital.platform.Services;
import java.util.function.Consumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * What the client needs from its loader: the server's packets received, packets sent, the wheel's key. Each loader's layer has
 * one (`dev.orbital.fabric.client.FabricClientPlatform`, `dev.orbital.neoforge.client.NeoClientPlatform`), found by `Services`.
 */
public interface ClientPlatform {
	ClientPlatform CLIENT = Services.load(ClientPlatform.class, null);

	/** What the client does with a packet of this type from the server (on the client's main thread). */
	<T extends CustomPacketPayload> void receive(CustomPacketPayload.Type<T> type, Consumer<T> handler);

	void send(CustomPacketPayload payload);

	/** Whether the server takes packets of this type (it has the mod). */
	boolean canSend(CustomPacketPayload.Type<?> type);

	/** A key binding, shown in Options > Controls. Returns it. */
	KeyMapping registerKey(KeyMapping key);
}
