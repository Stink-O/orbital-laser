package dev.orbital.client;

import dev.orbital.client.platform.ClientPlatform;
import dev.orbital.client.platform.ClientEvents;
import com.mojang.blaze3d.platform.InputConstants;
import dev.orbital.Net;
import dev.orbital.OrbitalItems;
import dev.orbital.OrbitalMod;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import dev.orbital.client.wheel.WheelScreen;

/**
 * The client's start, the same on every loader: each loader's client layer (fabric's OrbitalFabricClient, neoforge's NeoClient)
 * calls `init` and fires `platform.ClientEvents`. `init` loads the kept settings, registers the wheel's key, the packet receivers
 * (NetClient) and every per-tick, per-frame and HUD hook of the client, in an order that matters for the tick and frame hooks (each
 * runs in the order added). Rust: the parts of lib.rs's `init` and its hooks that run on the client.
 */
public final class OrbitalClient {
	public static KeyMapping wheelKey;

	private OrbitalClient() {}

	public static void init() {
		ClientState.load(); // (the kept settings first: the key, the wheel and the packets below read them)
		Seasonal.register(); // (the seasonal lasers on the wheel by the date, with the kept setting)
		wheelKey = ClientPlatform.CLIENT.registerKey(new KeyMapping("key.orbitallaser.wheel", InputConstants.KEY_R,
				KeyMapping.Category.register(OrbitalMod.id("orbital")))); // (Options > Controls: "Orbital Laser", key.category.orbitallaser.orbital)
		ClientEvents.TICK_END.register(mc -> {
			while (wheelKey.consumeClick()) {
				// (only with the designator in hand, as in Horizon since 0.5.9; /orbital wheel opens it anywhere)
				if (mc.player != null && mc.gui.screen() == null && mc.player.getMainHandItem().is(OrbitalItems.DESIGNATOR)) {
					openWheel();
				}
			}
		});
		dev.orbital.client.compat.EntityCullingCompat.register();
		MixinReport.register(); // [compat] the mixin audit's WARN at the first world joined
		NetClient.register(); // (every packet the client takes: the strikes' pictures, sounds, shoves, shakes, carries, settings)
		PackRules.register(); // [pack] the server's pack rules (lasers switched off), for the wheel
		dev.orbital.uplink.UplinkState.UNAVAILABLE = k -> PackRules.disabled(k) ? "SWITCHED OFF ON THIS SERVER" : null;
		FollowCam.register(); // (the follow camera round the Nuke's and the Payload's bomb)
		StatusPanel.register(); // (the status panel while the designator is held)
		dev.orbital.client.item.OverrideFx.register(); // [item] the Orbital Override's glow colour, charge motion, dust and hum
		FramePace.register(); // (the frame time the block edits are paced by)
		OrbitalCtl.start(); // (off unless -Dorbital.ctl=PORT: tools/mcctl.py drives the game)
		ClientEvents.LEVEL_END_MAIN.register(StrikeShader::render);
		Burst.register(); // (for measuring: `mcctl burst DIR N`, consecutive frames' pictures; after the strike's pass)
		ClientEvents.LEVEL_END_MAIN.register((gameRenderer, levelState) -> PcCheck.frame()); // [pc test] one offscreen draw a frame while this PC is tested
		// [debris] the instanced debris: its throws flown here and drawn in one instanced draw (client/debris)
		dev.orbital.client.debris.DebrisClient.init();
		ClientEvents.LEVEL_END_MAIN.register((gameRenderer, levelState) -> {
			Object sp = Prof.begin("debris");
			dev.orbital.client.debris.DebrisRender.endMain();
			Prof.end(sp);
		});
		dev.orbital.client.render.OrGpuRender.init(); // [orrery render] the Orrery's boxes and rubble: the end-of-level fallback, and let go on leaving a world
		if (StrikeShader.DH_LOADED) {
			DhDepth.register(); // (the strike passes see Distant Horizons' far terrain)
			FarCover.register(); // (and so do the boxes that stand on it)
			dev.orbital.client.warp.DhWarp.register(); // (and its far land moves with a world warp)
		}
		// (for measuring: the client's tick as a span of a flight recording, Prof)
		ClientEvents.TICK_START.register(mc -> tickSpan = Prof.begin("client.tick"));
		ClientEvents.TICK_END.register(ClientFx::tick);
		ClientEvents.TICK_END.register(LodTip::tick);
		ClientEvents.TICK_END.register(mc -> {
			Object sp = Prof.begin("warmup.tick");
			ShaderWarmup.tick(); // (every pass built in the background, from the start)
			LaserResidency.tick(); // (and only the chosen laser's, and the one before it while memory allows, kept built)
			Prof.end(sp);
			Prof.end(tickSpan);
			tickSpan = null;
		});
		ClientEvents.HUD_FIRST.register(new ClientEvents.HudLayer(OrbitalMod.id("fx"), ClientFx::render));
		// (as a world is joined: the server told what this client keeps, the laser, TERRAIN DAMAGE and the QUALITY and blast choices)
		ClientEvents.JOIN.register(mc -> {
			ClientPlatform.CLIENT.send(new Net.SelectLaser(ClientState.laser));
			ClientPlatform.CLIENT.send(new Net.SetTerrain(ClientState.terrain));
			ClientPlatform.CLIENT.send(new dev.orbital.SettingsNet.Sync(ClientState.qualityFull, ClientState.payloadAlt, ClientState.nukeAlt, ClientState.qualityLite));
			LodTip.joined(); // (a far-terrain mod recommended, when none is installed)
		});
	}

	private static Object tickSpan;

	/** The laser wheel, over the game (R with the designator in hand, or the server's /orbital wheel: Net.OpenWheel). */
	public static void openWheel() {
		Minecraft.getInstance().gui.setScreen(new WheelScreen());
	}
}
