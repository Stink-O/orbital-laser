package dev.orbital.client;

import dev.orbital.client.platform.ClientEvents;
import dev.orbital.DesignatorItem;
import dev.orbital.Laser;
import dev.orbital.OrbitalItems;
import dev.orbital.OrbitalMod;
import dev.orbital.client.wheel.Fired;
import dev.orbital.client.wheel.UplinkPaint;
import dev.orbital.uplink.Catalog;
import dev.orbital.uplink.Overlay;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import dev.orbital.client.wheel.WheelScreen;

/**
 * Over the game while playing, as Horizon 0.5.19's (uplink/Overlay, lib.rs's `frame` and designator): the loaded laser's mark
 * over the hotbar while the Designator is in hand (the wheel's HUD PANEL switch, Horizon's SHOW LOADED LASER, `/orbital hud on|off`), the charge
 * ring round the crosshair and the countdown's words while it designates, `NO TARGET IN RANGE`, and LOADING while the loaded
 * laser's effects are still being built. It replaced the old status panel's lines in the corner on 2026-11-29 (the file keeps
 * its name: OrbitalClient registers it by it).
 *
 * LOADING: the port builds a laser's passes once it is picked (ShaderWarmup), and a strike fired before they are built would
 * run unseen. While they are not built the Designator fires nothing, as Horizon's: a press only clicks, and one held until
 * LOADING has gone fires nothing either (the next press does). The press never reaches the server; a fire asked for another
 * way (`/orbital fire`) still waits there for the build (dev.orbital.FireHold).
 *
 * <p>[land first] LOADING also shows while the server holds a shot for its land (the Orrery waits until the chunks round its target
 * are loaded: FireHold's `landwait`), with the same plate; a press is not held back for it (the shot is already on its way, and the
 * wheel's STOP STRIKE, shown from the charge, drops it).
 */
public final class StatusPanel {
	private StatusPanel() {}

	/** How long LOADING answers a press of the Designator at once (seconds): lib.rs's LOAD_NAG. */
	private static final float LOAD_NAG = 1.6f;

	private static Overlay overlay;
	private static long lastNs;
	/** The loaded laser's effects not built: since when (0: they are), for which laser, and whether the player asked for this load (picked the laser). */
	private static long loadSince;
	private static String loadLaser;
	private static boolean loadPicked;
	/** [land first] The server holds this player's shot for its land: since when (System.nanoTime; 0: it does not). */
	private static long landSince;
	/** How long a `landwait` that is never taken back (a packet lost) is believed (seconds): more than the server's longest wait. */
	private static final float LAND_BELIEVED = 40f;
	private static String seenLaser;
	/** The Designator pressed while its laser was loading: until the button is let go; and LOADING said at once for a moment after. */
	private static boolean loadPress;
	private static float loadNag;
	/** The charge ran full and the server has not yet said whether the strike fired: for how many ticks (-1: not waiting). */
	private static int awaiting = -1;
	private static boolean chargeDone;

	static void register() {
		ClientEvents.HUD_LAST.register(new ClientEvents.HudLayer(OrbitalMod.id("status_panel"), StatusPanel::render));
		ClientEvents.TICK_END.register(StatusPanel::tick);
		// (a press of the Designator while its laser's effects are still being built: only a click)
		ClientEvents.USE_ITEM.register((player, level, hand) -> {
			if (level.isClientSide() && player == Minecraft.getInstance().player && player.getItemInHand(hand).is(OrbitalItems.DESIGNATOR) && heldBack()) {
				return InteractionResult.FAIL;
			}
			return InteractionResult.PASS;
		});
	}

	private static Overlay overlay() {
		if (overlay == null) {
			overlay = new Overlay(UplinkPaint.WIDTHS);
		}
		return overlay;
	}

	/** For how many seconds the loaded laser's effects have been being built, or the server has held the shot for its land (negative: neither). */
	public static float loadingSeconds() {
		long now = System.nanoTime();
		return Math.max(loadSince == 0L ? -1f : (now - loadSince) / 1e9f, landSince == 0L ? -1f : (now - landSince) / 1e9f);
	}

	/** The server says it holds this player's shot for its land (`landwait` on), or no longer (off): FireHold. */
	static void landWait(boolean on) {
		landSince = on ? (landSince != 0L ? landSince : System.nanoTime()) : 0L;
		if (on) {
			// (a shot on its way: the wheel's STOP STRIKE shows, as it does from the charge)
			ClientState.strikePendingUntil = Math.max(ClientState.strikePendingUntil, System.currentTimeMillis() + (long) (LAND_BELIEVED * 1000f));
		}
	}

	/** Whether a press of the Designator now is held back (its laser loading, or a press from while it was, not yet let go). */
	private static boolean heldBack() {
		if (loadPress) {
			return true;
		}
		if (loadSince == 0L) {
			return false;
		}
		// (nothing charges: LOADING says why at once, and a dull click)
		loadPress = true;
		loadNag = LOAD_NAG;
		dev.orbital.client.wheel.UiSounds.play(dev.orbital.client.wheel.UiSounds.Kind.DENY,
				() -> Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.DISPENSER_FAIL, 1.2f, 0.5f)));
		return true;
	}

	private static void tick(Minecraft mc) {
		if (mc.player == null) {
			loadSince = 0L;
			landSince = 0L;
			loadPress = false;
			awaiting = -1;
			seenLaser = null;
			return;
		}
		// the loaded laser's effects: built or not, as the warm-up last found (a tick)
		String laser = ClientState.laser;
		boolean changed = seenLaser != null && !seenLaser.equals(laser);
		seenLaser = laser;
		if (ShaderWarmup.builtNow()) {
			loadSince = 0L;
		} else if (loadSince == 0L || !laser.equals(loadLaser)) {
			loadSince = System.nanoTime();
			loadLaser = laser;
			loadPicked = changed;
		}
		if (changed && loadSince != 0L) {
			loadPicked = true;
		}
		if (!mc.options.keyUse.isDown()) {
			loadPress = false;
		}
		if (landSince != 0L && (System.nanoTime() - landSince) / 1e9f > LAND_BELIEVED) {
			landSince = 0L;
		}
		// [forceload] a fire on its way while the Designator is still held after its charge ran full (the server counts the hold in
		// its own ticks, which on a server behind are long): the wheel's STOP STRIKE stays up
		if (chargeDone && mc.player.isUsingItem() && mc.player.getUseItem().is(OrbitalItems.DESIGNATOR) && ClientState.strikePendingUntil != 0L) {
			ClientState.strikePendingUntil = Math.max(ClientState.strikePendingUntil, System.currentTimeMillis() + ClientState.PENDING_MS);
		}
		if (awaiting >= 0 && ++awaiting > 10) {
			// (the server said nothing of the charge: let go)
			awaiting = -1;
			overlay().aimOff();
		}
	}

	/** The server says this player's strike fired (ClientState.apply's `lastseed`): the charge ring flies out, and the laser's count goes up. */
	static void strikeFired() {
		Fired.add(ClientState.laser);
		CloudNote.strikeFired(); // (the clouds note, once, while clouds are on and the wheel has not said it this session)
		if (awaiting >= 0) {
			awaiting = -1;
			overlay().fired();
		}
	}

	/** The key the wheel is bound to as the plate's hint says it ("R", "LEFT ALT", "MOUSE BUTTON 4"), or null if it is unbound. */
	private static String wheelKeyName() {
		net.minecraft.client.KeyMapping k = OrbitalClient.wheelKey;
		if (k == null || k.isUnbound()) {
			return null;
		}
		return k.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT);
	}

	/** A line said over the mark (`NO TARGET IN RANGE`: ClientState.apply's `say`). */
	static void say(String text) {
		awaiting = -1;
		ClientState.strikePendingUntil = 0L; // [forceload] (no target: nothing on its way)
		overlay().aimOff();
		overlay().say(text, 0xC9CED8);
	}

	private static void render(GuiGraphicsExtractor g, DeltaTracker tracker) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		if (mc.gui.hud.isHidden()) { // F1: hidden with the rest of the game's HUD (the owner 2026-12-14)
			lastNs = 0L;
			return;
		}
		long now = System.nanoTime();
		float dt = lastNs == 0L ? 0f : Math.min((now - lastNs) / 1e9f, 0.25f);
		lastNs = now;
		Overlay o = overlay();
		int loaded = Catalog.indexOf(ClientState.laser);
		if (loaded >= 0) {
			boolean holding = mc.player.getMainHandItem().is(OrbitalItems.DESIGNATOR);
			// the Designator's charge: its countdown over the hotbar while it is held (what it is doing, a dot more every fifth of
			// a second), then the ring flying out as the strike fires
			boolean using = mc.player.isUsingItem() && mc.player.getUseItem().is(OrbitalItems.DESIGNATOR);
			int n = using ? mc.player.getTicksUsingItem() : 0;
			Laser l = Catalog.lasers().get(loaded);
			if (!using) {
				chargeDone = false;
				if (awaiting < 0 && o.aiming()) {
					o.aimOff();
				}
			} else if (!chargeDone) {
				int shown = Math.min(n, DesignatorItem.HOLD_TICKS - 1);
				o.aim(Math.min((n + 1f) / DesignatorItem.HOLD_TICKS, 1f), DesignatorItem.countdown(l.key()) + " " + ".".repeat(Math.min(1 + shown / 4, Overlay.DOTS)), l.rgb());
				if (n >= DesignatorItem.HOLD_TICKS) {
					// (full: the server fires, or says there is no target; the ring waits a moment for its word)
					chargeDone = true;
					awaiting = 0;
					// [forceload] (and until it does, the wheel's STOP STRIKE shows: the fire is on its way)
					ClientState.strikePendingUntil = System.currentTimeMillis() + ClientState.PENDING_MS;
				}
			}
			loadNag = Math.max(loadNag - dt, 0f);
			// over the game: the loaded laser's mark while the designator is in hand
			int mark = ClientState.hud && holding && !WheelScreen.showing() ? loaded : -1;
			// (its effects being built: LOADING in the mark's place, the mark switched on or not; for a load the player asked
			// for whatever they hold, else with the designator in hand, and at once when it is pressed. An open wheel says it
			// itself, on the blade and the plate)
			boolean pressed = loadPress || loadNag > 0f;
			float t = loadingSeconds();
			Overlay.Load load = t >= 0f && !WheelScreen.onScreen() && (loadPicked || holding || pressed || landSince != 0L) ? new Overlay.Load(loaded, t, pressed) : null;
			o.far(LodTip.loadedFar());
			o.keyHint(wheelKeyName());
			UplinkPaint.draw(g, o.frame(dt, mark, ClientState.terrain, load, UplinkPaint.map()));
		}
		// (the wheel's leaving, over the game its screen has handed back)
		WheelScreen.overGame(g);
	}
}
