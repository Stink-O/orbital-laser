package dev.orbital.neoforge.client;

import dev.orbital.OrbitalMod;
import dev.orbital.client.platform.ClientPlatform;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/**
 * The common client code's ClientPlatform on NeoForge. The packets' handlers and the key are given as the client is built
 * (OrbitalClient.init, in `NeoClient`'s constructor) and handed to NeoForge in its registration events.
 */
public final class NeoClientPlatform implements ClientPlatform {
	private static final List<Consumer<RegisterClientPayloadHandlersEvent>> RECEIVERS = new ArrayList<>();
	private static final List<KeyMapping> KEYS = new ArrayList<>();
	private static boolean receiversDone, keysDone;

	@Override
	public synchronized <T extends CustomPacketPayload> void receive(CustomPacketPayload.Type<T> type, Consumer<T> handler) {
		if (receiversDone) {
			OrbitalMod.LOGGER.error("orbital: a packet handler was given after NeoForge's client payload registration: it is left out", new IllegalStateException());
			return;
		}
		RECEIVERS.add(e -> e.register(type, (payload, context) -> handler.accept(payload)));
	}

	@Override
	public void send(CustomPacketPayload payload) {
		if (canSend(payload.type())) {
			ClientPacketDistributor.sendToServer(payload);
		}
	}

	@Override
	public boolean canSend(CustomPacketPayload.Type<?> type) {
		ClientPacketListener c = Minecraft.getInstance().getConnection();
		return c != null && c.hasChannel(type);
	}

	@Override
	public synchronized KeyMapping registerKey(KeyMapping key) {
		if (keysDone) {
			OrbitalMod.LOGGER.error("orbital: a key was given after NeoForge's key registration: it is left out", new IllegalStateException());
		} else {
			KEYS.add(key);
		}
		return key;
	}

	static synchronized void registerReceivers(RegisterClientPayloadHandlersEvent event) {
		for (Consumer<RegisterClientPayloadHandlersEvent> r : RECEIVERS) {
			r.accept(event);
		}
		receiversDone = true;
	}

	static synchronized void registerKeys(RegisterKeyMappingsEvent event) {
		for (KeyMapping k : KEYS) {
			event.register(k);
		}
		keysDone = true;
	}
}
