package dev.orbital.orrery;

import dev.orbital.OrbitalMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;

/**
 * The saved copy of the land (job W2): one chunk of it, server to client. The chunk's sections as the game writes them for a chunk packet
 * ({@code LevelChunkSection.write}: the blocks' and biomes' palettes) and its light as the game's light packet carries it
 * ({@code ClientboundLightUpdatePacketData}), no block entities (a copy is the land, not what stands in it). One a payload, well under the
 * 1 MiB the game allows a packet of this kind. Registered with the Orrery's other packets ({@link OrNet#register}), sent only to a client that
 * takes them, and only for a strike of the Orrery that cuts the land ({@code OrCopyServer}).
 *
 * <p>{@code strike} is the strike's id (the client takes only the chunks of the strike it is told of), {@code version} counts a chunk's
 * sends so that a late one never replaces a newer, {@code flags} are {@link OrCopyPlan#F_DRAW} and {@link OrCopyPlan#F_EXT}.
 */
public final class OrCopyNet {
	private OrCopyNet() {}

	/** The most a chunk's sections may be on the wire (a chunk of 24 sections of 15-bit blocks is about 200 KB). */
	public static final int MAX_SECTIONS_BYTES = 900_000;

	public static void register() {
		dev.orbital.platform.Services.PLATFORM.clientbound(Chunk.TYPE, Chunk.CODEC);
	}

	public record Chunk(int strike, int cx, int cz, int flags, int version, byte[] sections, ClientboundLightUpdatePacketData light) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Chunk> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("or_copy"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Chunk> CODEC = StreamCodec.of((buf, c) -> {
			buf.writeVarInt(c.strike);
			buf.writeInt(c.cx);
			buf.writeInt(c.cz);
			buf.writeByte(c.flags);
			buf.writeVarInt(c.version);
			buf.writeByteArray(c.sections);
			ClientboundLightUpdatePacketData.STREAM_CODEC.encode(buf, c.light);
		}, buf -> {
			int strike = buf.readVarInt();
			int cx = buf.readInt();
			int cz = buf.readInt();
			int flags = buf.readUnsignedByte();
			int version = buf.readVarInt();
			byte[] sections = buf.readByteArray(MAX_SECTIONS_BYTES);
			ClientboundLightUpdatePacketData light = ClientboundLightUpdatePacketData.STREAM_CODEC.decode(buf);
			return new Chunk(strike, cx, cz, flags, version, sections, light);
		});

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}

		/** A rough size on the wire, bytes (the sections and the light's layers, before the connection compresses them). */
		public int approxBytes() {
			return sections.length + 2048 * (light.skyUpdates().size() + light.blockUpdates().size()) + 40;
		}
	}
}
