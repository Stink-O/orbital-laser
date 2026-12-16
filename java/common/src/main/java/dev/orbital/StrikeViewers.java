package dev.orbital;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;
import dev.orbital.util.SoundMath;

/**
 * Who sees and hears a strike, and everything sent to them: the players of its level within VIEW_RANGE are told of it (its pass,
 * Net.StrikeFx, then its table so far) as they come into range; the table the pass reads (the plan's Words and Table, kept for those
 * who come later, and the Crystal Bloom's landed clock in it); the strike's sounds (in the ears, or at a point and faded by distance:
 * `followingSound`), shoves, flashes and the firer's camera shakes. The firer gets everything; since 2026-12-02 every other player told
 * of the strike gets its sounds, shoves and flashes too (`others`), not its shakes, carries or holds.
 *
 * <p>The Rust's counterparts are lib.rs's: its `Act::Sound`, `Act::SoundFrom`, `Act::Shove` (`knockback`), `Act::Data`, the shake and
 * flash effects. One a strike (`Strike.view`); called from Strike's playback and its hand's environment, and StrikeBeside.
 */
final class StrikeViewers {
	/** Who sees a strike: the players of its level this close to the target (blocks, across the ground). */
	private static final double VIEW_RANGE = 1500.0;
	/** Table word of the Crystal Bloom's landed-pieces clock. */
	static final int CB_LANDED = 1023;

	private final Strike strike;
	/** The table the pass reads, as the plan's Words and Table made it (what a player who comes into range later is given). */
	private int[] data = new int[0];
	/** The players who have been told of the strike (by id), and the connection each was told on. */
	private final Map<UUID, Object> viewers = new HashMap<>();
	/**
	 * The Crystal Bloom's landed-pieces clock (the Rust's params[14]): the latest strike time whose landing blocks are in, so its pass
	 * lets a piece go only once its blocks are; 1e6 (all of them) with terrain off. Kept at table word CB_LANDED (LaserSpec.landedClock).
	 */
	private float landed;

	StrikeViewers(Strike strike) {
		this.strike = strike;
	}

	/** Tell every player of the strike's level within range, who has not been told, of the strike. */
	void updateViewers() {
		for (ServerPlayer p : strike.level.players()) {
			if (viewers.get(p.getUUID()) == p.connection) {
				continue;
			}
			double dx = p.getX() - strike.target.x, dz = p.getZ() - strike.target.z;
			if (dx * dx + dz * dz <= VIEW_RANGE * VIEW_RANGE) {
				announce(p);
			}
		}
	}

	/**
	 * Tell `p` of the strike: its table first (the Payload's grows by the plan's Words, so it starts empty and then gets what
	 * has come so far; the Nuke's is worked out for where `p` stands), then the announcement, as the strike is now.
	 * Since 2026-12-02 its sounds, shoves and flashes reach every player told of it (`others`); its shakes, the carries and a hand's
	 * hold (the Tsunami's, the Hurricane's, the World Eater's, the Unloading's void, the Earthquake's walk) stay with the firer.
	 */
	void announce(ServerPlayer p) {
		viewers.put(p.getUUID(), p.connection);
		if (strike.spec.clearsTable()) {
			// (the passes that read a table their plans send as it is worked out (Plan.Table and Plan.Words), the Crystal Bloom's on,
			// are told of it empty first)
			dev.orbital.platform.Services.PLATFORM.send(p, new Net.StrikeData(new int[0]));
		}
		double wing = Math.atan2(p.getZ() - strike.target.z, p.getX() - strike.target.x);
		float offset = strike.startOffset + (strike.tick - strike.startTick) / 20f;
		dev.orbital.platform.Services.PLATFORM.send(p, new Net.StrikeFx(strike.id, strike.laser.index(), strike.target.x, strike.target.y, strike.target.z, strike.bx, strike.by, strike.bz, (float) wing,
				strike.shaderSeed, strike.opts.approach, strike.spec.terrainInArrival() ? (strike.terrain ? 1 : 0) : strike.opts.arrival, strike.opts.colour, offset, strike.length, strike.fireX, strike.fireY, strike.fireZ)); // [features hook] length
		if (data.length > 0) {
			sendWords(p, 0, data);
		}
	}

	/** Words of the table to one player, in packets of at most Net.MAX_WORDS. */
	private void sendWords(ServerPlayer p, int index, int[] words) {
		for (int from = 0; from < words.length; from += Net.MAX_WORDS) {
			int to = Math.min(words.length, from + Net.MAX_WORDS);
			dev.orbital.platform.Services.PLATFORM.send(p, new Net.StrikeWords(strike.id, index + from, java.util.Arrays.copyOfRange(words, from, to)));
		}
	}

	/** The plan's Words and Table: kept (for those who come into range later) and sent to everyone who has been told. */
	void putWords(int index, int[] words) {
		if (words.length == 0) {
			return;
		}
		if (data.length < index + words.length) {
			data = java.util.Arrays.copyOf(data, index + words.length);
		}
		System.arraycopy(words, 0, data, index, words.length);
		forViewers(p -> sendWords(p, index, words));
		// (a table that covers the Crystal Bloom's landed clock leaves it as it was)
		if (strike.spec.landedClock() && index <= CB_LANDED && index + words.length > CB_LANDED && words[CB_LANDED - index] != Float.floatToRawIntBits(landed)) {
			putWords(CB_LANDED, new int[] {Float.floatToRawIntBits(landed)});
		}
	}

	/**
	 * [multiplayer] The players shown the strike but the firer (every other player of its level in VIEW_RANGE, as updateViewers
	 * tells them): its sounds, shoves and flashes reach them too. Empty in single player.
	 */
	List<ServerPlayer> others() {
		List<ServerPlayer> out = null;
		for (ServerPlayer p : strike.level.players()) {
			if (p != strike.player && !p.isRemoved() && viewers.get(p.getUUID()) == p.connection) {
				if (out == null) {
					out = new ArrayList<>(2);
				}
				out.add(p);
			}
		}
		return out == null ? List.of() : out;
	}

	void forViewers(Consumer<ServerPlayer> f) {
		for (ServerPlayer p : strike.level.players()) {
			if (viewers.get(p.getUUID()) == p.connection) {
				f.accept(p);
			}
		}
	}

	/** This tick's jolts, sent to the firer as one once the tick's events are played (`sendJolts`). */
	private float joltSq, joltSeconds;
	private boolean jolted;

	/** A new tick: no jolts yet. */
	void beginTick() {
		jolted = false;
		joltSq = 0f;
		joltSeconds = 0f;
	}

	/**
	 * The jolts due this tick as one: their strengths added as the game's shake adds them (root of the sum of squares, at most 1),
	 * lasting as long as the longest (lib.rs).
	 */
	void sendJolts() {
		if (jolted) {
			dev.orbital.platform.Services.PLATFORM.send(strike.player, new Net.Shake((float) Math.min(Math.sqrt(joltSq), 1.0), joltSeconds));
		}
	}

	/** Words of the table kept so far (for the log at the strike's end). */
	int tableWords() {
		return data.length;
	}

	// ---- [Crystal Bloom] its pass's landed-pieces clock ----

	/** As the strike starts: with terrain off no piece waits for its blocks. */
	void startLanded(boolean terrain) {
		landed = terrain ? 0f : 1.0e6f;
		putWords(CB_LANDED, new int[] {Float.floatToRawIntBits(landed)});
	}

	/** A landed piece's blocks are in (an edit with its `landing` time): its pass may let it go (lib.rs's params[14]). */
	void landedAt(float landing) {
		if (!Float.isNaN(landing) && landing > landed) {
			landed = landing;
			putWords(CB_LANDED, new int[] {Float.floatToRawIntBits(landed)});
		}
	}

	/** The Earthquake's sounds where they are made (lib.rs's Act::SoundFrom): at the fault's point for where the firer is now. */
	void soundFrom(Plan.SoundFrom f) {
		// [multiplayer] every other player shown the strike hears it from the fault's point nearest them, as the firer does from theirs
		for (ServerPlayer o : others()) {
			double[] at = SoundMath.soundFromLine(new double[] {o.getX(), o.getY() + 1.6, o.getZ()}, f.from(), f.to());
			float v = f.volume() * SoundMath.bandWeight(f.band(), at[3]);
			if (v > 0.002f) {
				pointSound(o, f.event(), at[0], at[1], at[2], Math.min(v, 16f), f.pitch());
			}
		}
		double[] at = SoundMath.soundFromLine(new double[] {strike.player.getX(), strike.player.getY() + 1.6, strike.player.getZ()}, f.from(), f.to());
		float v = f.volume() * SoundMath.bandWeight(f.band(), at[3]);
		if (v > 0.002f) {
			String cmd = "playsound " + f.event() + " block @s " + Plan.num(at[0]) + " " + Plan.num(at[1]) + " " + Plan.num(at[2])
					+ " " + Plan.num(v) + " " + Plan.num(f.pitch());
			// (as a sound packet at that point (followingSound, the Colossi's): through the `playsound` command a sound more than 16 blocks
			// off at volume 1 or less never reaches the player, and the fault's point is usually further than that)
			if (!followingSound(cmd, false)) {
				strike.runAsFirer(cmd);
			}
		}
	}

	/**
	 * A shove (lib.rs's `knockback`): the firer's velocity added to, on their own client as the fork's `push-player` does,
	 * straight out from under the middle (right under it, any way), each part at most 4 blocks a tick. None for a spectator.
	 */
	void shove(Plan.Shove s) {
		shove(s, strike.player, strike.opts.knock); // [features hook] KNOCKBACK
		// [multiplayer] and every other player shown the strike, by their own distance and their own KNOCKBACK
		for (ServerPlayer o : others()) {
			shove(s, o, Settings.of(o.getUUID()).knock);
		}
	}

	private static void shove(Plan.Shove s, ServerPlayer player, boolean knock) {
		if (player.isSpectator() || !knock) {
			return;
		}
		double dx = player.getX() - s.fx(), dz = player.getZ() - s.fz();
		double d = Math.hypot(dx, dz);
		float k = Plan.knockShare(d, s.reach());
		if (k < 0.03f) {
			return;
		}
		float ux = d > 0.5 ? (float) (dx / d) : 0f, uz = d > 0.5 ? (float) (dz / d) : 1f;
		float x = ux * s.out() * k, y = s.up() * (0.35f + 0.65f * Math.min(k, 1f)), z = uz * s.out() * k;
		dev.orbital.platform.Services.PLATFORM.send(player, new Net.Push(clamp4(x), clamp4(y), clamp4(z)));
	}

	static float clamp4(float v) {
		return Math.max(-4f, Math.min(4f, v));
	}

	/**
	 * A sound of the strike's own that the plan plays at the player (`playsound EVENT master @s ~ ~ ~ VOLUME PITCH`: the
	 * Rust's Act::Sound with no point), sent to them to play following them without attenuation, as Horizon does, rather
	 * than left at the point they stood on (where it would fade as they move off, and be cut short by its range).
	 */
	private static final boolean SOUND_LOG = Boolean.getBoolean("orbital.sounds.log");

	boolean followingSound(String cmd, boolean shared) {
		if (!cmd.startsWith("playsound ")) {
			return false;
		}
		String[] t = cmd.split(" ");
		if (t.length == 9 && t[2].equals("block") && t[3].equals("@s") && !t[4].startsWith("~") && t[1].startsWith("orbitallaser:")) {
			// (a sound of the strike's own at a point, the Rust's Act::Sound with one: played there for the player with the sound's own
			// attenuation (sounds.json), as Horizon plays it; `playsound` would leave out a player more than 16 blocks off at volume 1)
			try {
				var ev = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.get(net.minecraft.resources.Identifier.parse(t[1]));
				if (ev.isPresent()) {
					double sx = Double.parseDouble(t[4]), sy = Double.parseDouble(t[5]), sz = Double.parseDouble(t[6]);
					// (the volume as the plan gives it, up to the fork's 16 (runtime.rs's play_sound): over 1 it is no louder but carries
					// further, to the volume x the sound's own distance, in the game's own sound engine as in Horizon's (the Sinkhole's
					// cracks at 4-6 reach 1,024-1,536 blocks, the Downfall's at 8-10 2,048-2,560))
					float vol = Math.max(0f, Math.min(Float.parseFloat(t[7]), 16f)), pitch = Float.parseFloat(t[8]);
					strike.player.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(ev.get(), net.minecraft.sounds.SoundSource.BLOCKS,
							sx, sy, sz, vol, pitch, strike.player.getRandom().nextLong()));
					// [multiplayer] a sound at a point is the strike's, wherever it came from (a plan, a hand): every other player shown the
					// strike hears it there too, faded by their own distance
					for (ServerPlayer o : others()) {
						o.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(ev.get(), net.minecraft.sounds.SoundSource.BLOCKS,
								sx, sy, sz, vol, pitch, o.getRandom().nextLong()));
					}
					if (SOUND_LOG) {
						// (`-Dorbital.sounds.log=true`: what tools/sounds/heard.py looks for in a recording of the game's sound)
						OrbitalMod.LOGGER.info(String.format(java.util.Locale.ROOT, "[sound] %s volume %s pitch %s at strike clock %.2f s: sent from %.1f %.1f %.1f, %.1f blocks off ns %d",
								t[1], vol, pitch, strike.tick * 0.05f, sx, sy, sz, Math.sqrt(strike.player.distanceToSqr(sx, sy, sz)), System.nanoTime()));
					}
					return true;
				}
			} catch (RuntimeException ex) {
				return false;
			}
		}
		if (t.length != 9 || !t[2].equals("master") || !t[3].equals("@s") || !t[4].equals("~") || !t[5].equals("~") || !t[6].equals("~")) {
			return false;
		}
		try {
			float vol = Math.min(Float.parseFloat(t[7]), 1f);
			float pitch = Float.parseFloat(t[8]);
			Net.StrikeSound snd = new Net.StrikeSound(t[1], vol, pitch);
			dev.orbital.platform.Services.PLATFORM.send(strike.player, snd);
			if (shared) {
				// [multiplayer] the plan's own sound in the ears (the Rust's Act::Sound with no point, heard at any distance) is the
				// strike's: every other player shown it hears it too (as the firer does: the plans time it for the firer). A hand's or a
				// carry's (the wind round the carried firer) stays theirs
				for (ServerPlayer o : others()) {
					dev.orbital.platform.Services.PLATFORM.send(o, snd);
				}
			}
			return true;
		} catch (RuntimeException ex) {
			return false;
		}
	}

	private void flash(ServerPlayer p, String[] t) {
		double dist = p.position().distanceTo(strike.target);
		float vis = (float) Math.max(0.04, Math.min(1.0, 1.6 / (1.0 + dist / 120.0)));
		dev.orbital.platform.Services.PLATFORM.send(p, new Net.Flash(Integer.parseInt(t[1]), Float.parseFloat(t[2]) * vis,
				Float.parseFloat(t[3]), Float.parseFloat(t[4]), Float.parseFloat(t[5])));
	}

	/** [multiplayer] A sound of the strike's at a point, to one player (as followingSound sends the firer's). */
	private static void pointSound(ServerPlayer p, String event, double x, double y, double z, float vol, float pitch) {
		try {
			var ev = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.get(net.minecraft.resources.Identifier.parse(event));
			ev.ifPresent(e -> p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(e,
					net.minecraft.sounds.SoundSource.BLOCKS, x, y, z, vol, pitch, p.getRandom().nextLong())));
		} catch (RuntimeException ignored) {
			// (a sound that is not there)
		}
	}

	/** Effects on the player's own screen: @shake strength seconds / @flash rgb alpha in hold out (the shake the firer's only). */
	void clientEffect(String cmd) {
		String[] t = cmd.split(" ");
		try {
			if (t[0].equals("@shake") && t.length >= 3) {
				// (gathered: the tick's jolts go to the client as one, as lib.rs sends them to the game's shake)
				float st = Float.parseFloat(t[1]);
				joltSq += st * st;
				joltSeconds = Math.max(joltSeconds, Float.parseFloat(t[2]));
				jolted = true;
			} else if (t[0].equals("@flash") && t.length >= 6) {
				// (the firer's own, as bright as their distance from it makes it)
				flash(strike.player, t);
				// [multiplayer] every other player shown the strike sees it too, as dim as their own distance makes it
				for (ServerPlayer o : others()) {
					flash(o, t);
				}
			}
		} catch (NumberFormatException e) {
			OrbitalMod.LOGGER.warn("orbital: a screen effect the plan wrote wrong was left out: {}", cmd);
		}
	}
}
