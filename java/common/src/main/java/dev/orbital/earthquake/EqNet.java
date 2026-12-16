package dev.orbital.earthquake;

import dev.orbital.OrbitalMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The Earthquake's one packet, server to the firer's client each tick: the walk's state (EqRide.View: the client draws the camera from
 * the plate under them and keeps that plate from rocking), whether the land at rest is all in (the hold lets go once it is), and the
 * strike it is of. `cur` -2: the walk is over (the view back where they are).
 */
public final class EqNet {
	private EqNet() {}

	public static void register() {
		dev.orbital.platform.Services.PLATFORM.clientbound(Ride.TYPE, Ride.CODEC);
	}

	public record Ride(float t, EqRide.View view, boolean over, boolean landIn, double[] me) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Ride> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("eq_ride"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Ride> CODEC = StreamCodec.of((buf, r) -> {
			EqRide.View v = r.view;
			buf.writeFloat(r.t);
			buf.writeBoolean(r.over);
			buf.writeBoolean(r.landIn);
			buf.writeInt(v.cur());
			buf.writeInt(v.prev());
			buf.writeDouble(v.since());
			for (double g : v.gap()) {
				buf.writeDouble(g);
			}
			buf.writeDouble(v.gapSince());
			buf.writeDouble(v.gapDur());
			buf.writeBoolean(v.fly());
			for (double g : v.held0()) {
				buf.writeDouble(g);
			}
			for (double g : v.held1()) {
				buf.writeDouble(g);
			}
			buf.writeDouble(v.heldT());
			buf.writeBoolean(v.walking());
			buf.writeDouble(r.me[0]);
			buf.writeDouble(r.me[1]);
			buf.writeDouble(r.me[2]);
		}, buf -> {
			float t = buf.readFloat();
			boolean over = buf.readBoolean(), landIn = buf.readBoolean();
			int cur = buf.readInt(), prev = buf.readInt();
			double since = buf.readDouble();
			double[] gap = {buf.readDouble(), buf.readDouble(), buf.readDouble()};
			double gapSince = buf.readDouble(), gapDur = buf.readDouble();
			boolean fly = buf.readBoolean();
			double[] h0 = {buf.readDouble(), buf.readDouble(), buf.readDouble()};
			double[] h1 = {buf.readDouble(), buf.readDouble(), buf.readDouble()};
			double heldT = buf.readDouble();
			boolean walking = buf.readBoolean();
			double[] me = {buf.readDouble(), buf.readDouble(), buf.readDouble()};
			return new Ride(t, new EqRide.View(cur, prev, since, gap, gapSince, gapDur, fly, h0, h1, heldT, walking), over, landIn, me);
		});

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}
}
