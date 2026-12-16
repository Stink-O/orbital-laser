package dev.orbital;

import dev.orbital.OrbitalMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The carry's packets (the fork's `world.carry-player`): the Tsunami's surge, the Hurricane's wind, the World Eater's swallow, the
 * Unloading's void and the Earthquake's walk all carry the player through them (`CarryLink` on the server, `client/CarryClient`
 * on the player's own client, `CarryFollow` the order the moves are made in). Was `tsunami/TsNet` until 2026-12-05.
 */
public final class CarryNet {
	private CarryNet() {}

	public static void register() {
		dev.orbital.platform.Services.PLATFORM.clientbound(Carry.TYPE, Carry.CODEC);
		dev.orbital.platform.Services.PLATFORM.serverbound(Ack.TYPE, Ack.CODEC, dev.orbital.CarryLink::ack);
	}

	/** Mode of a Carry: the move of a tick, or the end of the carry (and whether the player goes back into creative flight). */
	public static final byte MOVE = 0, END_FLY = 1, END = 2;

	/**
	 * Server to client, `seq` its place in the carry's run (one a server tick, made one a client tick in that order): MOVE, carry
	 * the player by (x, y, z) blocks this tick in place of their own movement (no gravity, no drag, their fall distance kept at
	 * nothing, out of creative flight) and turn their view `turn` degrees of yaw; END, let them go thrown with (x, y, z) blocks a
	 * tick, out of flight; END_FLY, let them go with a little of the carry's motion, back into flight if they may fly.
	 */
	public record Carry(int seq, float x, float y, float z, float turn, byte mode) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Carry> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("carry"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Carry> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Carry::seq,
				ByteBufCodecs.FLOAT, Carry::x, ByteBufCodecs.FLOAT, Carry::y, ByteBufCodecs.FLOAT, Carry::z, ByteBufCodecs.FLOAT, Carry::turn,
				ByteBufCodecs.BYTE, Carry::mode, Carry::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * Client to server, each tick a carry holds the player: their feet as the moves up to `seq` left them (none after it counted),
	 * and whether they broke free (sneak held half a second) or may not be carried (a spectator). The server works the next move
	 * out from there (`CarryLink.feet`), so the move lands them on the carry's path whatever moves are still on their way.
	 */
	public record Ack(int seq, double x, double y, double z, boolean free) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Ack> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("carry_ack"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Ack> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Ack::seq,
				ByteBufCodecs.DOUBLE, Ack::x, ByteBufCodecs.DOUBLE, Ack::y, ByteBufCodecs.DOUBLE, Ack::z, ByteBufCodecs.BOOL, Ack::free, Ack::new);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}
}
