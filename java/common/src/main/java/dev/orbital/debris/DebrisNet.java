package dev.orbital.debris;

import dev.orbital.OrbitalMod;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The instanced debris' one packet (server to client): a tick's throws for one player in one batch. `adds` are throws the player is
 * told of now (where they are, their motion, block state id, age, flags), `syncs` the motion of those already told, every second of
 * their flight (a falling block entity's update interval), `ends` those that ended (where, how, and the block placed).
 */
public final class DebrisNet {
	private DebrisNet() {}

	/** Registered from OrbitalMod.init. */
	public static void register() {
		dev.orbital.platform.Services.PLATFORM.clientbound(Batch.TYPE, Batch.CODEC);
	}

	/** Entries a packet carries at most (~45 bytes each: well under the game's 1 MiB). */
	private static final int MAX_ENTRIES = 8_000;

	public record Batch(int[] addId, double[] addPos, float[] addVel, int[] addState, int[] addTime, byte[] addFlags,
			int[] syncId, double[] syncPos, float[] syncVel, int[] syncTime, int[] endId, double[] endPos, byte[] endKind, int[] endState)
			implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<Batch> TYPE = new CustomPacketPayload.Type<>(OrbitalMod.id("debris"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Batch> CODEC = StreamCodec.of(DebrisNet::write, DebrisNet::read);

		@Override
		public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	private static void write(RegistryFriendlyByteBuf buf, Batch b) {
		buf.writeVarInt(b.addId.length);
		for (int i = 0; i < b.addId.length; i++) {
			buf.writeVarInt(b.addId[i]);
			buf.writeDouble(b.addPos[3 * i]);
			buf.writeDouble(b.addPos[3 * i + 1]);
			buf.writeDouble(b.addPos[3 * i + 2]);
			buf.writeFloat(b.addVel[3 * i]);
			buf.writeFloat(b.addVel[3 * i + 1]);
			buf.writeFloat(b.addVel[3 * i + 2]);
			buf.writeVarInt(b.addState[i]);
			buf.writeVarInt(b.addTime[i]);
			buf.writeByte(b.addFlags[i]);
		}
		buf.writeVarInt(b.syncId.length);
		for (int i = 0; i < b.syncId.length; i++) {
			buf.writeVarInt(b.syncId[i]);
			buf.writeDouble(b.syncPos[3 * i]);
			buf.writeDouble(b.syncPos[3 * i + 1]);
			buf.writeDouble(b.syncPos[3 * i + 2]);
			buf.writeFloat(b.syncVel[3 * i]);
			buf.writeFloat(b.syncVel[3 * i + 1]);
			buf.writeFloat(b.syncVel[3 * i + 2]);
			buf.writeVarInt(b.syncTime[i]);
		}
		buf.writeVarInt(b.endId.length);
		for (int i = 0; i < b.endId.length; i++) {
			buf.writeVarInt(b.endId[i]);
			buf.writeDouble(b.endPos[3 * i]);
			buf.writeDouble(b.endPos[3 * i + 1]);
			buf.writeDouble(b.endPos[3 * i + 2]);
			buf.writeByte(b.endKind[i]);
			buf.writeVarInt(b.endState[i]);
		}
	}

	private static Batch read(RegistryFriendlyByteBuf buf) {
		int n = buf.readVarInt();
		int[] addId = new int[n], addState = new int[n], addTime = new int[n];
		double[] addPos = new double[3 * n];
		float[] addVel = new float[3 * n];
		byte[] addFlags = new byte[n];
		for (int i = 0; i < n; i++) {
			addId[i] = buf.readVarInt();
			addPos[3 * i] = buf.readDouble();
			addPos[3 * i + 1] = buf.readDouble();
			addPos[3 * i + 2] = buf.readDouble();
			addVel[3 * i] = buf.readFloat();
			addVel[3 * i + 1] = buf.readFloat();
			addVel[3 * i + 2] = buf.readFloat();
			addState[i] = buf.readVarInt();
			addTime[i] = buf.readVarInt();
			addFlags[i] = buf.readByte();
		}
		int s = buf.readVarInt();
		int[] syncId = new int[s], syncTime = new int[s];
		double[] syncPos = new double[3 * s];
		float[] syncVel = new float[3 * s];
		for (int i = 0; i < s; i++) {
			syncId[i] = buf.readVarInt();
			syncPos[3 * i] = buf.readDouble();
			syncPos[3 * i + 1] = buf.readDouble();
			syncPos[3 * i + 2] = buf.readDouble();
			syncVel[3 * i] = buf.readFloat();
			syncVel[3 * i + 1] = buf.readFloat();
			syncVel[3 * i + 2] = buf.readFloat();
			syncTime[i] = buf.readVarInt();
		}
		int e = buf.readVarInt();
		int[] endId = new int[e], endState = new int[e];
		double[] endPos = new double[3 * e];
		byte[] endKind = new byte[e];
		for (int i = 0; i < e; i++) {
			endId[i] = buf.readVarInt();
			endPos[3 * i] = buf.readDouble();
			endPos[3 * i + 1] = buf.readDouble();
			endPos[3 * i + 2] = buf.readDouble();
			endKind[i] = buf.readByte();
			endState[i] = buf.readVarInt();
		}
		return new Batch(addId, addPos, addVel, addState, addTime, addFlags, syncId, syncPos, syncVel, syncTime, endId, endPos, endKind, endState);
	}

	/** A tick's entries for one player, made into one packet or a few. */
	static final class Builder {
		private final List<Object[]> adds = new ArrayList<>(), syncs = new ArrayList<>(), ends = new ArrayList<>();

		void add(int id, double x, double y, double z, double vx, double vy, double vz, int state, int time, int flags) {
			adds.add(new Object[] {id, x, y, z, (float) vx, (float) vy, (float) vz, state, time, (byte) flags});
		}

		void sync(int id, double x, double y, double z, double vx, double vy, double vz, int time) {
			syncs.add(new Object[] {id, x, y, z, (float) vx, (float) vy, (float) vz, time});
		}

		void end(int id, double x, double y, double z, byte kind, int state) {
			ends.add(new Object[] {id, x, y, z, kind, state});
		}

		List<Batch> build() {
			List<Batch> out = new ArrayList<>();
			int a = 0, s = 0, e = 0;
			while (a < adds.size() || s < syncs.size() || e < ends.size() || out.isEmpty()) {
				int na = Math.min(MAX_ENTRIES, adds.size() - a);
				int ns = Math.min(MAX_ENTRIES - na, syncs.size() - s);
				int ne = Math.min(MAX_ENTRIES - na - ns, ends.size() - e);
				int[] addId = new int[na], addState = new int[na], addTime = new int[na];
				double[] addPos = new double[3 * na];
				float[] addVel = new float[3 * na];
				byte[] addFlags = new byte[na];
				for (int i = 0; i < na; i++) {
					Object[] v = adds.get(a + i);
					addId[i] = (int) v[0];
					addPos[3 * i] = (double) v[1];
					addPos[3 * i + 1] = (double) v[2];
					addPos[3 * i + 2] = (double) v[3];
					addVel[3 * i] = (float) v[4];
					addVel[3 * i + 1] = (float) v[5];
					addVel[3 * i + 2] = (float) v[6];
					addState[i] = (int) v[7];
					addTime[i] = (int) v[8];
					addFlags[i] = (byte) v[9];
				}
				int[] syncId = new int[ns], syncTime = new int[ns];
				double[] syncPos = new double[3 * ns];
				float[] syncVel = new float[3 * ns];
				for (int i = 0; i < ns; i++) {
					Object[] v = syncs.get(s + i);
					syncId[i] = (int) v[0];
					syncPos[3 * i] = (double) v[1];
					syncPos[3 * i + 1] = (double) v[2];
					syncPos[3 * i + 2] = (double) v[3];
					syncVel[3 * i] = (float) v[4];
					syncVel[3 * i + 1] = (float) v[5];
					syncVel[3 * i + 2] = (float) v[6];
					syncTime[i] = (int) v[7];
				}
				int[] endId = new int[ne], endState = new int[ne];
				double[] endPos = new double[3 * ne];
				byte[] endKind = new byte[ne];
				for (int i = 0; i < ne; i++) {
					Object[] v = ends.get(e + i);
					endId[i] = (int) v[0];
					endPos[3 * i] = (double) v[1];
					endPos[3 * i + 1] = (double) v[2];
					endPos[3 * i + 2] = (double) v[3];
					endKind[i] = (byte) v[4];
					endState[i] = (int) v[5];
				}
				out.add(new Batch(addId, addPos, addVel, addState, addTime, addFlags, syncId, syncPos, syncVel, syncTime, endId, endPos, endKind, endState));
				a += na;
				s += ns;
				e += ne;
			}
			return out;
		}
	}
}
