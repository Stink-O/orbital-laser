package dev.orbital.client.wheel;

import dev.orbital.Net;
import dev.orbital.Settings;
import dev.orbital.client.ClientState;
import dev.orbital.client.FollowCam;
import dev.orbital.client.GraphicsApi;
import dev.orbital.client.LaserResidency;
import dev.orbital.client.LodTip;
import dev.orbital.client.PcCheck;
import dev.orbital.client.SafeMode;
import dev.orbital.client.StatusPanel;
import dev.orbital.client.StrikeShader;
import dev.orbital.client.platform.ClientPlatform;
import dev.orbital.uplink.Catalog;
import dev.orbital.uplink.Ctx;
import dev.orbital.uplink.Geo;
import dev.orbital.uplink.Uplink;
import dev.orbital.uplink.UplinkState.Act;
import dev.orbital.uplink.Wheel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/**
 * The player's settings to and from the wheel (lib.rs's part of the Uplink that reads and writes the game's state): {@link #ctx}
 * makes the wheel's Ctx from what the client keeps (ClientState, this PC's test, the fired counts, LOADING, the view settings), and
 * {@link #act} carries out what a click, a key or a script asked of the wheel (an UplinkState.Act): ClientState changed and saved,
 * the server told (WheelNet, or the mod's packets), the wheel's sounds (UiSounds) and the beacon played. {@link #setTyped} sets what was typed
 * into a field (the seed, the flying speed).
 *
 * <p>Callers: client/wheel/WheelScreen (the screen: a frame's Ctx, its input's Acts) and {@link WheelCtl} (tools/mcctl.py's
 * {@code wheel click} and {@code wheel settings}). Split out of WheelScreen in the refactor's wave 2 (2026-12-04), code unchanged.
 *
 * <p>A new setting on the wheel: its field in Ctx and here in {@link #ctx}, its Hit and Act in UplinkState, its case in
 * {@link #act} (a laser's own row is a case of {@code Act.Opt}), and ClientState's load, save and apply (AGENTS.md, "Settings").
 */
public final class WheelChoices {
	private WheelChoices() {}

	// ---- the settings as the wheel shows them ----

	/** The loaded laser's place on the wheel (Catalog's order), 0 for none known. */
	public static int loaded() {
		return Math.max(0, Catalog.indexOf(ClientState.laser));
	}

	private static int indexOf(int[] a, int v) {
		for (int i = 0; i < a.length; i++) {
			if (a[i] == v) {
				return i;
			}
		}
		return 0;
	}

	/** The wheel's Ctx: the player's settings and everything else it shows, as the client holds them now. */
	public static Ctx ctx() {
		Ctx c = new Ctx();
		c.loaded = loaded();
		c.terrain = ClientState.terrain;
		c.heapMiB = (int) Math.min(Integer.MAX_VALUE, Runtime.getRuntime().maxMemory() >> 20);
		// (the heap run short in the last five minutes, and the card's free memory where the driver says: the plates' LOW MEMORY notes)
		c.heapShort = dev.orbital.world.HeapPressure.shortWithin(300);
		c.cardFreeMiB = LaserResidency.cardFreeMiB();
		c.panel = ClientState.hud;
		c.fast = !ClientState.qualityFull;
		c.lite = !ClientState.qualityFull && ClientState.qualityLite;
		c.fly = ClientState.fly;
		c.flyOk = ClientState.flyOk;
		c.flyOnWheel = true; // (the port's own: FLY SPEED on the wheel's main view, not the settings page; the owner 2026-12-08)
		c.seed = ClientState.seedLock >= 0 ? ClientState.seedLock : ClientState.lastSeed;
		c.locked = ClientState.seedLock >= 0;
		c.striking = ClientState.strikeOn();
		c.knock = ClientState.knock;
		c.follow = ClientState.follow;
		c.blastAlt = new boolean[] {ClientState.payloadAlt, ClientState.nukeAlt};
		c.impact = ClientState.impact ? 1 + indexOf(Wheel.IMPACT_ORDER, ClientState.impactStyle) : 0;
		c.pattern = ClientState.foldPattern;
		c.wormScripted = ClientState.weScripted;
		c.plasmaVersion = dev.orbital.plasma.PsTable.version;
		c.plasmaSteer = dev.orbital.plasma.PsTable.steer;
		c.approach = ClientState.approach;
		c.arrival = ClientState.arrival;
		c.colour = ClientState.colour;
		c.fired = Fired.byLaser();
		c.updatedFired = Fired.updated();
		c.loading = StatusPanel.loadingSeconds();
		c.view = LodTip.view();
		// (the port's own: how this PC plays each laser, the plate's notes, and whether a shader pack leaves the land still)
		c.pc = PcCheck.pc();
		c.noWarn = ClientState.noWarn; // [warn] the lasers whose warning card the player turned off
		c.notes = true;
		c.shaderPack = StrikeShader.shaderPackActive() && dev.orbital.client.warp.IrisWarp.landStill();
		c.noOpenGl = GraphicsApi.notOpenGl();
		c.safeNote = SafeMode::note; // [crash] the plate's safe-mode note (java/docs/round-2026-12-04-audit/crash.md)
		c.danger = SafeMode::card; // [crash][warn] a laser played safe, or waiting for memory: its red card at the pick
		// the FAR LAND row, only while no far-terrain mod draws the far land
		// (STRIKES: under strikes only, the default; ALWAYS: all the time, following the player; OFF)
		c.farLand = dev.orbital.client.farland.FarLand.farMod() ? -1 : dev.orbital.client.farland.FarLand.always() ? 1 : dev.orbital.client.farland.FarLand.wants() ? 0 : 2;
		c.foldEarly = dev.orbital.client.warp.FoldAuto.mode.ordinal(); // [auto] the FOLD SMOOTHING row (AUTO, ON, OFF), always shown
		c.seasonal = ClientState.seasonal ? 1 : 0; // SEASONAL EVENTS (OFF, ON)
		return c;
	}

	// ---- the wheel's sounds ----

	// (the wheel's other sounds: client/wheel/UiSounds, the mod's own since 2026-12-06; -Dorbital.uisounds=old for the game's click)

	/**
	 * A laser loaded: the mod's own pick (UiSounds' PICK, round 18's S2 Breath, made at the level the beacon was heard at). With
	 * -Dorbital.uisounds=old, or a resource pack without it, the game's beacon as before (forUI's pitch 1.6, volume 0.5).
	 */
	static void beacon() {
		UiSounds.play(UiSounds.Kind.PICK,
				() -> Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BEACON_ACTIVATE, 1.6f, 0.5f)));
	}

	private static float on(boolean b) {
		return b ? 1.6f : 1.0f;
	}

	/** Runs `command` (no slash) as this player, for a server without the mod's packets for it. */
	private static void run(String command) {
		var player = Minecraft.getInstance().player;
		if (player != null) {
			player.connection.sendCommand(command);
		}
	}

	// ---- what a click changes ----

	private static void setFly(float m) {
		if (!ClientState.flyOk) {
			return; // (the server keeps the flying speed for ops: the row is greyed out, and nothing is said)
		}
		ClientState.fly = Math.max(0.01f, Math.min(Wheel.FLY_MAX, m));
		ClientState.save();
		WheelNet.fly(ClientState.fly);
	}

	/** When the bar's drag last ticked (System.nanoTime). */
	private static long dragTick;

	/**
	 * The flying speed's bar dragged to `v` (the button held on it): set as the pointer moves, the server told only when the speed
	 * changes (the bar's steps), with a soft tick at most every 40 ms.
	 */
	public static void dragFly(float v) {
		if (!ClientState.flyOk || v == ClientState.fly) {
			return;
		}
		setFly(v);
		long now = System.nanoTime();
		if (now - dragTick > 40_000_000L) {
			dragTick = now;
			UiSounds.play(UiSounds.Kind.HOVER, 0.3f, 1.2f + 0.4f * Geo.clamp((float) (Math.log(ClientState.fly) / Math.log(Wheel.BAR_MAX)), 0f, 1f));
		}
	}

	private static void setLaser(Uplink wheel, int i) {
		ClientState.laser = Catalog.lasers().get(i).key();
		ClientPlatform.CLIENT.send(new Net.SelectLaser(ClientState.laser));
		ClientState.page = wheel == null ? ClientState.page : wheel.group;
		ClientState.save();
	}

	/**
	 * A laser loaded from the wheel (a click on its blade, or Enter). The game is handed back at once (`close`: the screen closes,
	 * the mouse is the player's again) and the pick's motion finishes over the game, as Escape's leaving does. If its effects
	 * aren't built yet LOADING says so over the hotbar until they are.
	 */
	private static void loads(Uplink wheel, int i, Runnable close) {
		setLaser(wheel, i);
		beacon();
		close.run();
	}

	private static void impactChanged() {
		ClientState.save();
		WheelNet.option("impactframes", ClientState.impact ? 1 + ClientState.impactStyle : 0);
	}

	/**
	 * What was typed into a field, set (Enter, or a click away from the field): a seed is held from then on, as `/orbital seed
	 * N` holds it; a speed is the flying speed. Nothing typed leaves things as they were; a bad number says so with a low click.
	 */
	public static void setTyped(String typed, boolean seed, boolean sound) {
		if (seed) {
			int n = -1;
			try {
				n = typed.isEmpty() ? -1 : Integer.parseInt(typed);
			} catch (NumberFormatException e) {
				n = -1;
			}
			if (!typed.isEmpty() && n >= Settings.SEED_MIN && n <= Settings.SEED_MAX) {
				ClientState.lastSeed = n;
				ClientState.seedLock = n;
				ClientState.save();
				WheelNet.option("lastseed", n);
				WheelNet.option("seed", n);
				if (sound) {
					UiSounds.play(UiSounds.Kind.CONFIRM, 0.6f, 1.6f);
				}
			} else if (!typed.isEmpty() && sound) {
				UiSounds.play(UiSounds.Kind.DENY, 0.6f, 0.6f);
			}
			return;
		}
		Float m = Wheel.parseSpeed(typed);
		if (m != null) {
			setFly(m);
			if (sound) {
				UiSounds.play(UiSounds.Kind.CONFIRM, 0.6f, 1.6f);
			}
		} else if (!typed.isEmpty() && sound) {
			UiSounds.play(UiSounds.Kind.DENY, 0.6f, 0.6f);
		}
	}

	/** What `act` asks of the open `wheel`, carried out; `close` hands the game back (the wheel's screen closed) after a pick. */
	public static void act(Uplink wheel, Act act, Runnable close) {
		int group = wheel.group;
		switch (act) {
			case Act.Nothing n -> {
			}
			case Act.Turned t -> {
				if (wheel.sheet) {
					PcCheck.seen(); // (the settings page open: its news of this PC seen)
				}
				if (group != ClientState.page) {
					ClientState.page = group;
					ClientState.save();
				}
				UiSounds.play(UiSounds.Kind.TURN, 0.5f, 1.2f);
			}
			case Act.Refused r -> UiSounds.play(UiSounds.Kind.DENY, 0.6f, 0.6f);
			case Act.Load l -> loads(wheel, l.i(), close);
			// [warn] the warning card: opened (a low click, nothing loaded), DON'T ASK AGAIN, LOAD ANYWAY, and ASK AGAIN on the settings page
			case Act.Warned w -> UiSounds.play(UiSounds.Kind.WARN, 0.6f, 0.8f);
			case Act.NoAsk a -> UiSounds.toggle(a.on(), 0.6f, on(a.on()));
			case Act.LoadAnyway l -> {
				if (l.noAsk()) {
					ClientState.noWarn(Catalog.lasers().get(l.i()).key(), true);
				}
				loads(wheel, l.i(), close);
			}
			case Act.AskAgain a -> {
				ClientState.noWarnClear();
				UiSounds.play(UiSounds.Kind.CONFIRM, 0.6f, 1.6f);
			}
			case Act.Terrain t -> {
				ClientState.terrain = t.on();
				ClientState.save();
				ClientPlatform.CLIENT.send(new Net.SetTerrain(ClientState.terrain));
				UiSounds.toggle(t.on(), 0.6f, on(t.on()));
			}
			case Act.Quality q -> {
				// (0 FULL, 1 FAST, 2 PERFORMANCE: FAST's passes and the World Eater at its lightest, at once for a strike under way)
				ClientState.qualityFull = q.q() == 0;
				ClientState.qualityLite = q.q() == 2;
				ClientState.qualityTouched = true;
				PcCheck.qualityChosen();
				ClientState.save();
				WheelNet.sync();
				UiSounds.play(UiSounds.Kind.SELECT, 0.6f, ClientState.qualityLite ? 2.0f : ClientState.qualityFull ? 1.0f : 1.6f);
			}
			case Act.Panel p -> {
				ClientState.hud = p.on();
				ClientState.save();
				WheelNet.option("hud", ClientState.hud ? 1 : 0);
				UiSounds.toggle(p.on(), 0.6f, on(p.on()));
			}
			case Act.Fly f -> {
				setFly(f.v());
				UiSounds.play(UiSounds.Kind.SELECT, 0.5f, 1.2f + 0.4f * Geo.clamp((float) (Math.log(ClientState.fly) / Math.log(Wheel.BAR_MAX)), 0f, 1f));
			}
			case Act.Field f -> UiSounds.play(UiSounds.Kind.SELECT, 0.5f, 1.4f);
			case Act.SeedLock l -> {
				if (!l.on()) {
					ClientState.seedLock = -1;
				} else if (ClientState.seedLock < 0) {
					if (ClientState.lastSeed < 0) {
						UiSounds.play(UiSounds.Kind.DENY, 0.6f, 0.6f); // (no seed yet to hold: fire one, or type one)
						return;
					}
					ClientState.seedLock = ClientState.lastSeed;
				}
				ClientState.save();
				WheelNet.option("seed", ClientState.seedLock);
				UiSounds.toggle(l.on(), 0.6f, on(l.on()));
			}
			case Act.Apply a -> {
				// (THIS PC's APPLY: QUALITY set to what the test recommends; the player's own choice from then on)
				ClientState.qualityFull = a.q() == 0;
				ClientState.qualityLite = a.q() == 2;
				ClientState.qualityTouched = true;
				PcCheck.qualityChosen();
				ClientState.save();
				WheelNet.sync();
				UiSounds.play(UiSounds.Kind.CONFIRM, 0.6f, 1.6f);
			}
			case Act.TestPc t -> {
				PcCheck.test();
				UiSounds.play(UiSounds.Kind.SELECT, 0.5f, 1.4f);
			}
			case Act.FoldEarly f -> {
				// [auto] FOLD SMOOTHING: AUTO (the mod decides each Fold), ON, OFF; kept
				dev.orbital.client.warp.FoldAuto.mode = dev.orbital.client.warp.FoldAuto.Mode.values()[Math.max(0, Math.min(2, f.k()))];
				ClientState.save();
				UiSounds.play(UiSounds.Kind.SELECT, 0.6f, f.k() == 2 ? 1.6f : 1.2f);
			}
			case Act.Seasonal f -> {
				// SEASONAL EVENTS: ON or OFF; kept. The server is told before a laser that goes is put down (Seasonal.refresh)
				ClientState.seasonal = f.k() == 1;
				ClientState.save();
				dev.orbital.client.Seasonal.refresh();
				UiSounds.toggle(ClientState.seasonal, 0.6f, on(ClientState.seasonal));
			}
			case Act.FarLand f -> {
				// FAR LAND: STRIKES (auto: only under strikes, as no far-terrain mod is here), ALWAYS or OFF; kept
				boolean on = f.k() != 2;
				dev.orbital.client.farland.FarLand.mode = f.k() == 1 ? dev.orbital.client.farland.FarLand.Mode.ALWAYS
						: on ? dev.orbital.client.farland.FarLand.Mode.AUTO : dev.orbital.client.farland.FarLand.Mode.OFF;
				ClientState.save();
				UiSounds.toggle(on, 0.6f, on ? 1.2f : 1.6f);
			}
			case Act.Stop s -> {
				if (ClientState.strikeOn()) {
					UiSounds.play(UiSounds.Kind.STOP, 0.6f, 0.8f);
					// [multiplayer] over the mod's own packet, as the wheel's other choices (no command needed; the same rule as /orbital stop)
					if (ClientPlatform.CLIENT.canSend(dev.orbital.SettingsNet.StopStrike.TYPE)) {
						ClientPlatform.CLIENT.send(new dev.orbital.SettingsNet.StopStrike());
					} else {
						run("orbital stop");
					}
					ClientState.clearStrike(); // [forceload] (the one on its way too)
				}
			}
			case Act.Opt o -> {
				int k = o.k(), i = o.i();
				String key = Catalog.lasers().get(i).key();
				switch (o.row()) {
					case SOUND -> {
						if (Wheel.soundOf(key) == 0) {
							ClientState.payloadAlt = k == 1;
						} else {
							ClientState.nukeAlt = k == 1;
						}
						ClientState.save();
						WheelNet.sync();
					}
					case KNOCK -> {
						ClientState.knock = k == 0;
						ClientState.save();
						WheelNet.option("knockback", ClientState.knock ? 1 : 0);
					}
					case FOLLOW -> {
						ClientState.follow = k == 0;
						ClientState.save();
						WheelNet.option("follow", ClientState.follow ? 1 : 0);
						if (!ClientState.follow) {
							FollowCam.stop();
						}
					}
					case IMPACT -> {
						// the Rod's and the Convergence's impact frames: OFF, or a look (which turns them on)
						if (k > 0) {
							ClientState.impactStyle = Wheel.IMPACT_ORDER[Math.min(k - 1, 2)];
						}
						ClientState.impact = k > 0;
						impactChanged();
					}
					case FLASH -> {
						// the Six Stars' and the Colossi's flashes: FULL (the impact frames on) or SOFT (off)
						ClientState.impact = k == 0;
						impactChanged();
					}
					case CREASE -> {
						ClientState.foldPattern = Math.min(k, Wheel.FD_PATTERNS.length - 1);
						ClientState.save();
						WheelNet.option("foldpattern", ClientState.foldPattern);
					}
					case WORM -> {
						ClientState.weScripted = k == 1;
						ClientState.save();
						WheelNet.option("worldeater", k);
					}
					case VERSION -> {
						dev.orbital.plasma.PsTable.version = Math.min(k, 2);
						ClientState.save();
						WheelNet.option("plasmaversion", dev.orbital.plasma.PsTable.version);
					}
					case STEER -> {
						dev.orbital.plasma.PsTable.steer = k == 0;
						ClientState.save();
						WheelNet.option("plasmafollow", dev.orbital.plasma.PsTable.steer ? 1 : 0);
					}
					case APPROACH -> {
						ClientState.approach = Math.min(k, Wheel.APPROACHES.length - 1);
						ClientState.save();
						WheelNet.option("approach", ClientState.approach);
					}
					case ARRIVAL -> {
						ClientState.arrival = Math.min(k, Wheel.ARRIVALS.length - 1);
						ClientState.save();
						WheelNet.option("arrival", ClientState.arrival);
					}
					case COLOUR -> {
						ClientState.colour = Math.min(k, Wheel.COLOURS.length - 1);
						ClientState.save();
						WheelNet.option("colour", ClientState.colour);
					}
				}
				UiSounds.play(UiSounds.Kind.SELECT, 0.6f, 1.3f);
				// (a setting changed under a laser pointed at loads that laser, the wheel staying open; shared settings too,
				// knockback and the follow camera: from the player's side they set that laser up)
				int was = loaded();
				if (i != was) {
					setLaser(wheel, i);
					wheel.loadedHere(was, i);
					beacon();
				}
			}
		}
	}
}
