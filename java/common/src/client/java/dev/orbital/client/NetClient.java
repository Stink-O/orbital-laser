package dev.orbital.client;

import dev.orbital.client.platform.ClientEvents;
import dev.orbital.client.platform.ClientPlatform;
import dev.orbital.Net;

/**
 * Every packet the client takes from the server (dev.orbital.Net, SettingsNet, and through CarryClient and EqClient their own):
 * a strike begun (StrikeFx: the passes, the follow camera), its table (StrikeData, StrikeWords) and clock (StrikeClock), its end
 * (StopFx), its sounds in the player's ears (StrikeSound), its shoves (Push), camera shakes and screen tints (Shake, Flash), the
 * wheel opened (OpenWheel), a setting the server changed (SettingsNet.Apply). Registered once by OrbitalClient.init; each handler
 * runs on the client's thread. Rust: what lib.rs's own client-side capabilities do when the mod calls them (render.set-data,
 * play-sound, world.push-player, camera shake and flash).
 */
public final class NetClient {
	private NetClient() {}

	public static void register() {
		ClientPlatform.CLIENT.receive(Net.OpenWheel.TYPE, payload -> OrbitalClient.openWheel());
		ClientPlatform.CLIENT.receive(Net.Shake.TYPE, payload -> ClientFx.shake(payload.strength(), payload.seconds()));
		ClientPlatform.CLIENT.receive(Net.Flash.TYPE, payload ->
				ClientFx.flash(payload.rgb(), payload.alpha(), payload.fadeIn(), payload.hold(), payload.fadeOut()));
		ClientPlatform.CLIENT.receive(Net.StrikeFx.TYPE, payload -> {
			ClientState.strikeUntil = System.currentTimeMillis() + 120_000L; // (no strike lasts longer; /orbital stop answers truly)
			ClientState.strikePendingUntil = 0L; // [forceload] (on its way no longer: on)
			StatusPanel.landWait(false); // [land first] (what it waited for is in)
			FollowCam.told(payload); // (the follow camera's, if it is this player's own: ClientState.apply's lastseed)
			dev.orbital.client.farland.FarLand.strikeBegun(payload); // [farland] (asks for far land, if this client wants it)
			Object sp = Prof.begin("strike.begin");
			StrikeShader.begin(payload);
			Prof.end(sp);
		});
		ClientPlatform.CLIENT.receive(Net.StrikeData.TYPE, payload -> StrikeShader.setData(payload.words()));
		ClientPlatform.CLIENT.receive(Net.StopFx.TYPE, payload -> {
			FollowCam.stop();
			StatusPanel.landWait(false);
			endAll(); // (/orbital stop: every pass ends now)
		});
		// (leaving a world: every strike this client draws ends with it. The server ends its strikes as it stops or as the player goes, but
		// says nothing more to this client, whose pictures then stood frozen in the next world joined: the rc check's problem 2. And on
		// joining, anything still on from before goes too, in case a loader left a world without saying so)
		ClientEvents.DISCONNECT.register(mc -> leftWorld("left the world"));
		ClientEvents.JOIN.register(mc -> {
			if (StrikeShader.anyOn()) {
				leftWorld("joined a world with another world's strikes still drawn");
			}
		});
		ClientPlatform.CLIENT.receive(dev.orbital.SettingsNet.Apply.TYPE, payload ->
			ClientState.apply(payload.key(), payload.value()));
		CarryClient.register(); // (the carries: the Tsunami's, the Hurricane's, the World Eater's, the Unloading's, the Earthquake's)
		EqClient.register(); // (the Earthquake's walk)
		OrClient.register(); // (the Orrery's packets)
		dev.orbital.client.farland.FarLand.register(); // [farland] (the far land's field)
		ClientPlatform.CLIENT.receive(Net.StrikeWords.TYPE, payload -> {
			Object sp = Prof.begin("words");
			StrikeShader.putWords(payload.id(), payload.index(), payload.words());
			Prof.end(sp);
		});
		ClientPlatform.CLIENT.receive(Net.StrikeClock.TYPE, payload -> {
			StrikeShader.clock(payload.id(), payload.tick());
			FollowCam.clock(payload.id(), payload.tick()); // [features hook] the follow camera's clock
		});
		ClientPlatform.CLIENT.receive(Net.Push.TYPE, payload -> {
			// (the fork's push-player: added to the player's velocity; off the ground when it throws them up)
			var p = net.minecraft.client.Minecraft.getInstance().player;
			if (p != null && !p.isSpectator() && !FollowCam.active() // [features hook] (none while the follow camera moves them)
					&& !CarryClient.absorb(payload.x(), payload.y(), payload.z())) { // (a push while carried is the throw it lets go with)
				p.setDeltaMovement(p.getDeltaMovement().add(payload.x(), payload.y(), payload.z()));
				if (payload.y() > 0f) {
					p.setOnGround(false);
				}
				dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, "orbital: pushed by a blast front: {} {} {} blocks a tick", payload.x(), payload.y(), payload.z());
			}
		});
		ClientPlatform.CLIENT.receive(Net.StrikeSound.TYPE, payload -> {
			// (following the listener, not attenuated: Horizon's play-sound with no point)
			var mc = net.minecraft.client.Minecraft.getInstance();
			var id = net.minecraft.resources.Identifier.tryParse(payload.event());
			Object sp = Prof.begin("sound " + payload.event());
			if (id != null && NlClient.hears(payload.event())) {
				var sound = new net.minecraft.client.resources.sounds.SimpleSoundInstance(id,
						net.minecraft.sounds.SoundSource.MASTER, payload.volume(), payload.pitch(), net.minecraft.util.RandomSource.create(),
						false, 0, net.minecraft.client.resources.sounds.SoundInstance.Attenuation.NONE, 0.0, 0.0, 0.0, true);
				var result = mc.getSoundManager().play(sound);
				boolean fromMemory = false;
				if (result == net.minecraft.client.sounds.SoundEngine.PlayResult.NOT_STARTED && audible(payload.volume())
						&& sound.getSound() != null && sound.getSound().shouldStream()) {
					// (the game has 8 channels for streamed sounds, music's among them, and drops a ninth without a word: the Fold's 22
					// sounds are all streamed, up to six at once in one Fold, so a second Fold's fell silent. Played from memory instead,
					// as every other strike sound is: one of the game's 247 other channels)
					result = mc.getSoundManager().play(new FromMemory(id, payload.volume(), payload.pitch()));
					fromMemory = true;
				}
				heard(payload.event(), payload.volume(), payload.pitch(), result, fromMemory);
			}
			Prof.end(sp);
		});
	}

	/**
	 * Every strike's picture, warp, hold, far land, shake and tint ends now, and the client no longer takes a strike of its own to be
	 * on or on its way (Net.StopFx, and leaving a world). The follow camera, the carries and the instanced debris forget theirs on
	 * leaving a world themselves (FollowCam, CarryClient, DebrisClient); the game stops every sound as it leaves.
	 */
	static void endAll() {
		ClientState.clearStrike(); // [forceload]
		StrikeShader.clearAll(); // (the passes, and the Fold's, the Earthquake's and the World Eater's warps and holds with them)
		dev.orbital.client.farland.FarLand.stop(); // [farland]
		ClientFx.clear(); // (and the shakes and tints with them)
	}

	/**
	 * The client left a world (or joined one with another's strikes still drawn): everything a strike left on this client goes, the far
	 * land's field too (it is that world's land). On the render thread, where the strikes' textures are let go; from another thread it
	 * is handed there.
	 */
	static void leftWorld(String why) {
		var mc = net.minecraft.client.Minecraft.getInstance();
		if (!mc.isSameThread()) {
			mc.execute(() -> leftWorld(why));
			return;
		}
		boolean any = StrikeShader.anyOn();
		endAll();
		dev.orbital.client.farland.FarLand.forget(); // [farland]
		if (any) {
			dev.orbital.Log.detail(dev.orbital.OrbitalMod.LOGGER, "orbital: {}: every strike's picture and warp ended", why);
		}
	}

	/** A strike sound in the player's ears whose file is decoded whole and played from memory, though its sound is marked `stream`. */
	private static final class FromMemory extends net.minecraft.client.resources.sounds.AbstractSoundInstance {
		FromMemory(net.minecraft.resources.Identifier id, float volume, float pitch) {
			super(id, net.minecraft.sounds.SoundSource.MASTER, net.minecraft.util.RandomSource.create());
			this.volume = volume;
			this.pitch = pitch;
			this.attenuation = net.minecraft.client.resources.sounds.SoundInstance.Attenuation.NONE;
			this.relative = true;
		}

		@Override
		public net.minecraft.client.sounds.WeighedSoundEvents getOrResolve(net.minecraft.client.sounds.SoundManager manager) {
			net.minecraft.client.sounds.WeighedSoundEvents event = super.getOrResolve(manager);
			net.minecraft.client.resources.sounds.Sound s = this.sound;
			if (event != null && s != null && s != net.minecraft.client.sounds.SoundManager.EMPTY_SOUND && s.shouldStream()) {
				this.sound = new net.minecraft.client.resources.sounds.Sound(s.getLocation(), s.getVolume(), s.getPitch(), s.getWeight(),
						net.minecraft.client.resources.sounds.Sound.Type.FILE, false, false, s.getAttenuationDistance());
			}
			return event;
		}
	}

	/** Whether a sound at `volume` would be heard at all (the game does not start one at volume 0, which is no fault). */
	private static boolean audible(float volume) {
		return volume > 0f && net.minecraft.client.Minecraft.getInstance().options.getFinalSoundSourceVolume(net.minecraft.sounds.SoundSource.MASTER) > 0f;
	}

	/** `-Dorbital.sounds.log=true`: every strike sound played in the player's ears, with the newest strike's clock, in the log. */
	private static final boolean LOG = Boolean.getBoolean("orbital.sounds.log");
	private static final java.util.Set<String> SILENT = new java.util.HashSet<>();

	/**
	 * A strike's sound was handed to the game's sound engine: one it did not start, with the volume up, is said in the log (once a
	 * sound: the game itself says nothing when it has no channel left for one, and its own "Skipped playing" is debug only).
	 */
	private static void heard(String event, float volume, float pitch, net.minecraft.client.sounds.SoundEngine.PlayResult result, boolean fromMemory) {
		boolean started = result != net.minecraft.client.sounds.SoundEngine.PlayResult.NOT_STARTED;
		if (LOG) {
			int tick = StrikeShader.lastTick();
			// (and the monotonic clock's reading, as `mcctl clock trace` and tools/sounds/sync.py read it, to put the sound beside the picture)
			dev.orbital.OrbitalMod.LOGGER.info("[sound] {} volume {} pitch {} at strike clock {} s: {} ns {}", event, volume, pitch,
					tick == Integer.MIN_VALUE ? "-" : String.format(java.util.Locale.ROOT, "%.2f", tick * 0.05f),
					!started ? "NOT STARTED" : fromMemory ? "started (from memory: no channel free for a streamed sound)" : "started", System.nanoTime());
		}
		if (!started && audible(volume) && SILENT.add(event)) {
			dev.orbital.OrbitalMod.LOGGER.warn("orbital: the game's sound engine did not start {} (no channel free for it, or the sound is not known)", event);
		}
	}
}
