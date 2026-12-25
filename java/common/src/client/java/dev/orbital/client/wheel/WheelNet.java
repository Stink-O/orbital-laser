package dev.orbital.client.wheel;

import dev.orbital.client.platform.ClientPlatform;
import dev.orbital.client.platform.ClientEvents;
import dev.orbital.SettingsNet;
import dev.orbital.client.ClientState;

/** What the wheel tells the server: its choices, and (as the Rust mod does as it starts) the flying speed in every world. */
public final class WheelNet {
	private WheelNet() {}

	/** Called once from ClientState.load. */
	public static void register() {
		ClientEvents.JOIN.register(mc -> {
			ClientState.flyOk = true; // (until this world's server says the player may not: SettingsNet.tellFly)
			ClientPlatform.CLIENT.send(new SettingsNet.SetFly(ClientState.fly));
			options();
		});
	}

	/** Every choice the server plans or answers with, as this client keeps it (sent as a world is joined). */
	public static void options() {
		option("approach", ClientState.approach);
		option("arrival", ClientState.arrival);
		option("colour", ClientState.colour);
		option("hud", ClientState.hud ? 1 : 0);
		option("messages", ClientState.messages ? 1 : 0);
		option("knockback", ClientState.knock ? 1 : 0);
		option("debris", ClientState.debrisInstanced ? 1 : 0); // [debris]
		option("follow", ClientState.follow ? 1 : 0);
		option("followdistance", (int) Math.round(ClientState.followDistance * 10.0));
		option("seed", ClientState.seedLock);
		option("foldpattern", ClientState.foldPattern);
		option("plasmaversion", dev.orbital.plasma.PsTable.version);
		option("plasmafollow", dev.orbital.plasma.PsTable.steer ? 1 : 0);
		option("carryview", ClientState.carryTurn ? 1 : 0);
		option("worldeater", ClientState.weScripted ? 1 : 0);
		option("skysound", ClientState.skySound ? 1 : 0);
		option("seasonal", dev.orbital.client.Seasonal.option());
		option("impactframes", ClientState.impact ? 1 + ClientState.impactStyle : 0);
	}

	public static void option(String key, int value) {
		if (ClientPlatform.CLIENT.canSend(SettingsNet.SetOption.TYPE)) {
			ClientPlatform.CLIENT.send(new SettingsNet.SetOption(key, value));
		}
	}

	public static void fly(float times) {
		if (ClientPlatform.CLIENT.canSend(SettingsNet.SetFly.TYPE)) {
			ClientPlatform.CLIENT.send(new SettingsNet.SetFly(times));
		}
	}

	/** The qualities and blast choices go to the server as the join does. */
	public static void sync() {
		if (ClientPlatform.CLIENT.canSend(SettingsNet.Sync.TYPE)) {
			ClientPlatform.CLIENT.send(new SettingsNet.Sync(ClientState.qualityFull, ClientState.payloadAlt, ClientState.nukeAlt, ClientState.qualityLite));
		}
	}
}
