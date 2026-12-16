package dev.orbital;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The mod's own packets between the server and its players' clients (registered by OrbitalMod.init and registerMore). */
public final class Net {
	private Net() {}

	/** Registers the packets added for the Payload's port (called from OrbitalMod.init). Owned by the playback agent. */
	public static void registerMore() {
		dev.orbital.platform.Services.PLATFORM.clientbound(StrikeWords.TYPE, StrikeWords.CODEC);
		dev.orbital.platform.Services.PLATFORM.clientbound(StrikeClock.TYPE, StrikeClock.CODEC);
		dev.orbital.platform.Services.PLATFORM.clientbound(StrikeSound.TYPE, StrikeSound.CODEC);
		dev.orbital.platform.Services.PLATFORM.clientbound(Push.TYPE, Push.CODEC);
		CarryNet.register(); // (every carry's packets)
		dev.orbital.earthquake.EqNet.register(); // (the Earthquake's walk)
		dev.orbital.orrery.OrNet.register(); // (the Orrery's ride, and its wreck's gears)
		dev.orbital.farland.FarLandNet.register(); // [farland] (the far land for viewers without Distant Horizons: its ask and field)
	}

	/**
	 * The most words one StrikeWords carries (just under 512 KiB), so a packet stays well under the game's 1 MiB limit, and its
	 * array stays under half a G1 region at a small heap (1 MiB regions up to a 2-4 GB heap; an int[131072] was just over, so each
	 * was a humongous object of a whole region: docs/round-2026-12-03-lowspec/lowspec.md).
	 */
	public static final int MAX_WORDS = 131_000;

	/**
	 * Server to client: words of strike `id`'s table (the plan's Words and Table actions), from word `index` on, the words
	 * past them kept; the table grows to hold them. Several packets for a big list (see MAX_WORDS).
	 */
	public record StrikeWords(int id, int index, int[] words) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<StrikeWords> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("strike_words"));
		public static final StreamCodec<RegistryFriendlyByteBuf, StrikeWords> CODEC = StreamCodec.of(
				(buf, v) -> {
					buf.writeInt(v.id);
					buf.writeVarInt(v.index);
					buf.writeVarInt(v.words.length);
					for (int w : v.words) {
						buf.writeInt(w);
					}
				},
				buf -> {
					int id = buf.readInt();
					int index = buf.readVarInt();
					int n = buf.readVarInt();
					int[] w = new int[n];
					for (int i = 0; i < n; i++) {
						w[i] = buf.readInt();
					}
					return new StrikeWords(id, index, w);
				});

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}


	/** Client to server: the laser the player loaded on the wheel (its key, Laser.key). */
	public record SelectLaser(String key) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<SelectLaser> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("select_laser"));
		public static final StreamCodec<RegistryFriendlyByteBuf, SelectLaser> CODEC =
				StreamCodec.composite(ByteBufCodecs.STRING_UTF8, SelectLaser::key, SelectLaser::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * Server to client: a strike begins, to be drawn by its pass (client/StrikeShader): which laser, its target point and block, its
	 * look (the shader seed, the ship lasers' approach, arrival and colour), how far into it the server already is (`offset`, s), how
	 * long it lasts, and where the firer stood. Sent to each player that should see it as it fires, and to one who comes in range of a
	 * strike it already is. `id` names the strike (unique while the server runs): later Words for its table carry it.
	 */
	public record StrikeFx(int id, int laser, double tx, double ty, double tz, int bx, int by, int bz, float wing, float seed,
			int approach, int arrival, int colour, float offset, float length, float meX, float meY, float meZ)
			implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<StrikeFx> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("strike_fx"));
		public static final StreamCodec<RegistryFriendlyByteBuf, StrikeFx> CODEC = StreamCodec.of(
				(buf, v) -> {
					buf.writeInt(v.id);
					buf.writeInt(v.laser);
					buf.writeDouble(v.tx);
					buf.writeDouble(v.ty);
					buf.writeDouble(v.tz);
					buf.writeInt(v.bx);
					buf.writeInt(v.by);
					buf.writeInt(v.bz);
					buf.writeFloat(v.wing);
					buf.writeFloat(v.seed);
					buf.writeInt(v.approach);
					buf.writeInt(v.arrival);
					buf.writeInt(v.colour);
					buf.writeFloat(v.offset);
					buf.writeFloat(v.length);
					buf.writeFloat(v.meX);
					buf.writeFloat(v.meY);
					buf.writeFloat(v.meZ);
				},
				buf -> new StrikeFx(buf.readInt(), buf.readInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readInt(), buf.readInt(),
						buf.readInt(), buf.readFloat(), buf.readFloat(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readFloat(), buf.readFloat(),
						buf.readFloat(), buf.readFloat(), buf.readFloat()));

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Server to client: the coming strike's table (its words, as its pass reads them), sent just before its StrikeFx; empty for none. */
	public record StrikeData(int[] words) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<StrikeData> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("strike_data"));
		public static final StreamCodec<RegistryFriendlyByteBuf, StrikeData> CODEC = StreamCodec.of(
				(buf, v) -> {
					buf.writeVarInt(v.words.length);
					for (int w : v.words) {
						buf.writeInt(w);
					}
				},
				buf -> {
					int n = buf.readVarInt();
					int[] w = new int[n];
					for (int i = 0; i < n; i++) {
						w[i] = buf.readInt();
					}
					return new StrikeData(w);
				});

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Client to server: the player's TERRAIN DAMAGE switch. */
	public record SetTerrain(boolean on) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<SetTerrain> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("set_terrain"));
		public static final StreamCodec<RegistryFriendlyByteBuf, SetTerrain> CODEC =
				StreamCodec.composite(ByteBufCodecs.BOOL, SetTerrain::on, SetTerrain::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Server to client: a flash of colour `rgb` over the screen, at most `alpha` opaque, its fade in, hold and fade out in seconds. */
	public record Flash(int rgb, float alpha, float fadeIn, float hold, float fadeOut) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Flash> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("flash"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Flash> CODEC = StreamCodec.composite(ByteBufCodecs.INT, Flash::rgb,
				ByteBufCodecs.FLOAT, Flash::alpha, ByteBufCodecs.FLOAT, Flash::fadeIn, ByteBufCodecs.FLOAT, Flash::hold,
				ByteBufCodecs.FLOAT, Flash::fadeOut, Flash::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Server to client: the camera shakes this hard (0 to 1) for this long (seconds). */
	public record Shake(float strength, float seconds) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Shake> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("shake"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Shake> CODEC =
				StreamCodec.composite(ByteBufCodecs.FLOAT, Shake::strength, ByteBufCodecs.FLOAT, Shake::seconds, Shake::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Server to client: open the laser wheel (`/orbital wheel`). */
	public record OpenWheel() implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<OpenWheel> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("open_wheel"));
		public static final StreamCodec<RegistryFriendlyByteBuf, OpenWheel> CODEC = StreamCodec.unit(new OpenWheel());

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Server to client: `/orbital stop`: every strike's picture, shake and flash ends now. */
	public record StopFx() implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<StopFx> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("stop_fx"));
		public static final StreamCodec<RegistryFriendlyByteBuf, StopFx> CODEC = StreamCodec.unit(new StopFx());

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * Server to client, every tick of strike `id`: how many ticks into it the server is (`tick`; ENDED: it has ended; the Fold's clock starts under 0). The
	 * strike's picture keeps to this clock, as Horizon's pass keeps to the mod's ticks (params[0].w), so it stops with the
	 * server (a paused game, a lagging tick) and stays in step with the sounds and the world, which the server plays.
	 */
	public record StrikeClock(int id, int tick) implements CustomPacketPayload {
		/** `tick` when the strike has ended (the Fold's clock starts under 0, so -1 is a time). */
		public static final int ENDED = Integer.MIN_VALUE;

		public static final CustomPacketPayload.Type<StrikeClock> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("strike_clock"));
		public static final StreamCodec<RegistryFriendlyByteBuf, StrikeClock> CODEC =
				StreamCodec.composite(ByteBufCodecs.VAR_INT, StrikeClock::id, ByteBufCodecs.VAR_INT, StrikeClock::tick, StrikeClock::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * Server to client: one of a strike's sounds, following the listener without attenuation, as Horizon's `play-sound`
	 * with no point plays it (a SimpleSoundInstance, relative, Attenuation.NONE). `volume` 0 to 1.
	 */
	public record StrikeSound(String event, float volume, float pitch) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<StrikeSound> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("strike_sound"));
		public static final StreamCodec<RegistryFriendlyByteBuf, StrikeSound> CODEC =
				StreamCodec.composite(ByteBufCodecs.STRING_UTF8, StrikeSound::event, ByteBufCodecs.FLOAT, StrikeSound::volume,
						ByteBufCodecs.FLOAT, StrikeSound::pitch, StrikeSound::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * Server to client: add this to the player's velocity, in blocks a tick, as an explosion's knockback does (the fork's
	 * `world.push-player`): thrown, they fall back under gravity, colliding as they move.
	 */
	public record Push(float x, float y, float z) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Push> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("push"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Push> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, Push::x,
				ByteBufCodecs.FLOAT, Push::y, ByteBufCodecs.FLOAT, Push::z, Push::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}
}
