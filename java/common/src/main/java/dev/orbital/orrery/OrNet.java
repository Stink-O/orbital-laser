package dev.orbital.orrery;

import dev.orbital.OrbitalMod;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The packets the Orrery needs besides the strike's own (the table's words carry the facts: {@code OrFacts}), all server to client:
 * <ul>
 * <li>{@link Ride}: the firer rides an island (its index), or the ride is over (-1: the view's offset goes to nothing, as the server
 *   puts them where they were seen), as {@code EqNet.Ride}.</li>
 * <li>{@link Gears} and {@link Turn}: what the wreck's boxes are once the strike has ended (the wreck's run): given whole when
 *   they change or a player comes into the world, taken back (no boxes) when the last is put away or the wreck ends, and the run's clock
 *   each tick it lasts. The client poses the groups itself each frame with {@link OrWreck#poses}.</li>
 * </ul>
 * Registered through {@code dev.orbital.platform} ({@code Net.registerMore}), sent only to a client that takes them
 * ({@code Platform.canSend}; {@link #CLIENT_HANDLES} is true). The shake is the strike's own {@code Net.Shake}; the
 * sounds are the game's own sound packets; nothing goes the other way.
 *
 * <p><b>Owner: package B</b> defines them; job B3b registers their handlers on the client ({@code OrClient}, with {@link OrRide} and {@link OrGearsView}).
 */
public final class OrNet {
	private OrNet() {}

	/**
	 * A switch in the source, not a handshake: true since job B3b, which registers the client's handlers ({@code OrClient.register}). It was
	 * false while this jar's client handled none of these packets, so the server sent none (on NeoForge a client with no handler for a
	 * packet it was sent may drop the connection). Server and client are one jar, so every client with the mod has the handlers.
	 */
	public static volatile boolean CLIENT_HANDLES = true;

	public static void register() {
		dev.orbital.platform.Services.PLATFORM.clientbound(Ride.TYPE, Ride.CODEC);
		dev.orbital.platform.Services.PLATFORM.clientbound(Gears.TYPE, Gears.CODEC);
		dev.orbital.platform.Services.PLATFORM.clientbound(Turn.TYPE, Turn.CODEC);
		OrCopyNet.register(); // (job W2: the saved copy of the land, a chunk at a time)
	}

	/**
	 * The firer's ride, server to the firer's client: {@code island} the island they ride (0 to 17: sent as the strike begins), or -1
	 * when it is over. At -1 the client's view offset ({@code g.apply(i, t, rel) - rel}) goes to nothing in the same frame the server's
	 * move of the player (their put-down on the island's rest, or where they were seen as they went over an edge or into a crack)
	 * reaches it: the server sends this packet before the move.
	 */
	public record Ride(int island) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Ride> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("or_ride"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Ride> CODEC = StreamCodec.of((buf, r) -> buf.writeVarInt(r.island + 1), buf -> {
			int i = buf.readVarInt() - 1;
			if (i < -1 || i >= OrGeo.OR_N) {
				throw new IllegalArgumentException("an island that is not: " + i);
			}
			return new Ride(i);
		});

		public boolean over() {
			return island < 0;
		}

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * The wreck's boxes: every gear still out, as boxes ({@code OrRender.setBoxes} with {@code OrMachine.palette()}, eight
	 * floats each) anchored at {@code anchor} (what {@code OrRender.setBoxPoses} takes), and how each runs ({@link OrWreck.GearRun});
	 * {@code since} seconds into the run as the packet is sent. No boxes: they are put away ({@code setBoxes} empty, {@code setBoxPoses}
	 * empty). The client keeps the boxes until it is told they are gone or it leaves the world; it counts seconds on from {@code since}
	 * by its frames and is set right by each {@link Turn}.
	 */
	public record Gears(double[] anchor, float[] boxes, List<OrWreck.GearRun> runs, float since) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Gears> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("or_gears"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Gears> CODEC = StreamCodec.of((buf, g) -> {
			for (double a : g.anchor) {
				buf.writeDouble(a);
			}
			buf.writeFloat(g.since);
			buf.writeVarInt(g.boxes.length);
			for (float f : g.boxes) {
				buf.writeFloat(f);
			}
			buf.writeVarInt(g.runs.size());
			for (OrWreck.GearRun r : g.runs) {
				buf.writeVarInt(r.k());
				for (float f : r.hub()) {
					buf.writeFloat(f);
				}
				for (float f : r.q()) {
					buf.writeFloat(f);
				}
				buf.writeFloat(r.teeth());
				buf.writeFloat(r.start());
			}
		}, buf -> {
			double[] anchor = {buf.readDouble(), buf.readDouble(), buf.readDouble()};
			float since = buf.readFloat();
			int n = buf.readVarInt();
			if (n < 0 || n > OrRender.MAX_BOXES * OrRender.Box.STRIDE || n % OrRender.Box.STRIDE != 0) {
				throw new IllegalArgumentException("a number of box floats that is not: " + n);
			}
			float[] boxes = new float[n];
			for (int i = 0; i < n; i++) {
				boxes[i] = buf.readFloat();
			}
			int m = buf.readVarInt();
			if (m < 0 || m > OrMachine.GEAR_COUNT) {
				throw new IllegalArgumentException("a number of gears that is not: " + m);
			}
			List<OrWreck.GearRun> runs = new ArrayList<>(m);
			for (int i = 0; i < m; i++) {
				int k = buf.readVarInt();
				if (k < 0 || k >= OrMachine.GEAR_COUNT) {
					throw new IllegalArgumentException("a gear that is not: " + k);
				}
				float[] hub = {buf.readFloat(), buf.readFloat(), buf.readFloat()};
				float[] q = {buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat()};
				runs.add(new OrWreck.GearRun(k, hub, q, buf.readFloat(), buf.readFloat()));
			}
			return new Gears(anchor, boxes, runs, since);
		});

		/** The gears are put away. */
		public static Gears none(double[] anchor) {
			return new Gears(anchor, new float[0], List.of(), 0.0f);
		}

		public boolean taken() {
			return boxes.length == 0;
		}

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** The run's clock, each tick while gears are out: seconds since it began (what {@link OrWreck.GearRun#at} takes). */
	public record Turn(float since) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Turn> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("or_turn"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Turn> CODEC = StreamCodec.of((buf, t) -> buf.writeFloat(t.since), buf -> new Turn(buf.readFloat()));

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}
}
