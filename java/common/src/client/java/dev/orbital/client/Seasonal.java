package dev.orbital.client;

import dev.orbital.Net;
import dev.orbital.Season;
import dev.orbital.client.platform.ClientEvents;
import dev.orbital.client.platform.ClientPlatform;
import dev.orbital.client.wheel.WheelNet;
import dev.orbital.client.wheel.WheelScreen;
import dev.orbital.uplink.Catalog;
import dev.orbital.uplink.Uplink;
import net.minecraft.client.Minecraft;

/**
 * The seasonal lasers (dev.orbital.Season) on this player's wheel: shown while it is their season by this computer's clock, or any
 * day with SEASONAL EVENTS on. The date is looked at once a second, so they come and go at midnight with the game running. One that
 * goes while it is loaded is put down for the Plasma.
 */
public final class Seasonal {
	private Seasonal() {}

	private static int ticks;
	private static boolean known, open, today;

	static void register() {
		refresh(); // (before anything is built for the loaded laser)
		ClientEvents.TICK_END.register(mc -> {
			if (ticks++ % 20 == 0) {
				refresh();
			}
		});
	}

	/** What the server is told (SettingsNet's option `seasonal`). */
	public static int option() {
		return (ClientState.seasonal ? Season.ON : 0) | (Season.today() ? Season.TODAY : 0);
	}

	/** The wheel's list, the loaded laser and the server brought in line with the date and the setting. */
	public static void refresh() {
		boolean nowToday = Season.today();
		boolean nowOpen = nowToday || ClientState.seasonal;
		Minecraft mc = Minecraft.getInstance(); // (null while a loader is still starting the game)
		boolean inWorld = mc != null && mc.player != null;
		if (known && nowOpen == open && nowToday == today) {
			if (inWorld && told != option()) {
				tell();
			}
			return;
		}
		boolean changed = !known || nowOpen != open;
		known = true;
		open = nowOpen;
		today = nowToday;
		if (inWorld) {
			tell();
		}
		if (!changed) {
			return;
		}
		Catalog.hide(open ? java.util.Set.of() : Season.KEYS);
		if (!open && Season.KEYS.contains(ClientState.laser)) {
			ClientState.laser = "plasma";
			ClientState.save();
			if (inWorld) {
				ClientPlatform.CLIENT.send(new Net.SelectLaser(ClientState.laser));
			}
		}
		Uplink wheel = WheelScreen.current();
		if (wheel != null) {
			wheel.relist();
		}
	}

	private static int told = -1;

	private static void tell() {
		told = option();
		WheelNet.option("seasonal", told);
	}
}
