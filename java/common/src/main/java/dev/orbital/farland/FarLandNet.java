package dev.orbital.farland;

import dev.orbital.OrbitalMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The far land's packets (the port's own): a client that wants a far land under a strike asks for one ({@link Ask}), and the server
 * answers with the field made round that player ({@link Field}). Only a client whose far land setting (FarLand.mode) says so asks (`auto`: one
 * without Distant Horizons), so a viewer with far land of its own is never sent one. Registered by Net.registerMore, with the server's
 * tick for its work (FarLandServer).
 */
public final class FarLandNet {
	private FarLandNet() {}

	public static void register() {
		dev.orbital.platform.Services.PLATFORM.clientbound(Field.TYPE, Field.CODEC);
		dev.orbital.platform.Services.PLATFORM.serverbound(Ask.TYPE, Ask.CODEC, FarLandServer::ask);
		dev.orbital.platform.Events.SERVER_TICK_END.register(FarLandServer::tick);
		dev.orbital.platform.Events.PLAYER_LEFT.register(FarLandServer::left);
		dev.orbital.platform.Events.SERVER_STOPPED.register(FarLandServer::stopped);
	}

	/** The most bytes a Field may carry (the game's limit for a packet to a client is 1 MiB). */
	public static final int MAX_BYTES = 1_000_000;

	/**
	 * An ask's laser this much over its own: the land as strike `strike` leaves it. Asked as the strike begins, the server holds it
	 * until the strike's land is done (its edits, statues and sweep in) and makes the field then, while that land is still loaded
	 * (FarLandServer.holdLand). {@link #REFRESH_NOW} over it: the land again at once (the Fold's grid after its reveal).
	 */
	public static final int REFRESH = 1000, REFRESH_NOW = 2000;

	/**
	 * Client to server: make me a far land. `rd` the viewer's render distance (chunks: nothing is made inside it, which the client
	 * draws itself), `strike` the strike it is for (its id, echoed back), `laser` its laser (Laser.index; -1 ahead of a strike,
	 * {@link FarFollow#FOLLOW} because the player joined, moved or changed dimension; {@link #REFRESH} + a laser: the land as the strike
	 * leaves it, made once its land is done; {@link #REFRESH_NOW} + a laser: the land again now, mid-strike), for the log and, for FOLLOW,
	 * the server's limits (FarLimit). `follow`: a field to be followed (FAR LAND: ALWAYS): a smaller hole (FarFollow.hole), so it holds
	 * while the player walks.
	 */
	public record Ask(int rd, int strike, int laser, boolean follow) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Ask> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("farland_ask"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Ask> CODEC = StreamCodec.of(
				(buf, v) -> {
					buf.writeVarInt(v.rd);
					buf.writeInt(v.strike);
					buf.writeVarInt(v.laser);
					buf.writeBoolean(v.follow);
				},
				buf -> new Ask(buf.readVarInt(), buf.readInt(), buf.readVarInt(), buf.readBoolean()));

		public Ask(int rd, int strike, int laser) {
			this(rd, strike, laser, false);
		}

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * Server to client: a far land field (FarField's layout) round (`x`, `z`), for strike `strike`. `sea` the sea level, `rd` the render
	 * distance it was made for, `hole` the radius round the middle nothing was made in (blocks), `data` the samples deflated. No data:
	 * the server made none for this ask, and `hole` says why: {@link #REFUSED_NO} (FAR LAND: ALWAYS is off on this server, or the
	 * dimension has no sky: the client draws none but under strikes) or {@link #REFUSED_BUSY} (the server is at its cap of fields at
	 * once: the client keeps what it has and asks again a minute on).
	 */
	public record Field(int strike, int x, int z, int sea, int rd, int hole, byte[] data) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Field> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("farland_field"));
		/** A refusal's `hole`. */
		public static final int REFUSED_NO = -1, REFUSED_BUSY = -2;
		public static final StreamCodec<RegistryFriendlyByteBuf, Field> CODEC = StreamCodec.of(
				(buf, v) -> {
					buf.writeInt(v.strike);
					buf.writeInt(v.x);
					buf.writeInt(v.z);
					buf.writeVarInt(v.sea + 4096);
					buf.writeVarInt(v.rd);
					buf.writeVarInt(v.hole);
					buf.writeVarInt(v.data.length);
					buf.writeBytes(v.data);
				},
				buf -> {
					int strike = buf.readInt();
					int x = buf.readInt();
					int z = buf.readInt();
					int sea = buf.readVarInt() - 4096;
					int rd = buf.readVarInt();
					int hole = buf.readVarInt();
					int n = buf.readVarInt();
					if (n < 0 || n > MAX_BYTES) {
						throw new IllegalArgumentException("a far land field of " + n + " bytes");
					}
					byte[] d = new byte[n];
					buf.readBytes(d);
					return new Field(strike, x, z, sea, rd, hole, d);
				});

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}
}
