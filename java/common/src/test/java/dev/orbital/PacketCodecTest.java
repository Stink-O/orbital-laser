package dev.orbital;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import dev.orbital.debris.DebrisNet;
import dev.orbital.earthquake.EqNet;
import dev.orbital.earthquake.EqRide;
import io.netty.buffer.Unpooled;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.junit.jupiter.api.Test;

/**
 * Every packet of the mod's goes through its codec and comes back the same, reading exactly what was written: a field written and
 * read in a different order, or one left out of either side, breaks a strike for every player on a server (single player never
 * encodes a packet, so nothing else catches it before a server does). The packets are found by looking (every record implementing
 * CustomPacketPayload in the classes that declare the mod's packets): one without a sample here fails the test.
 */
class PacketCodecTest {
	/** The classes that declare the mod's packets. A new class of packets goes here; a new packet in one of them is found. */
	static final List<Class<?>> DECLARING = List.of(Net.class, SettingsNet.class, PackNet.class, FireHold.class, CarryNet.class, EqNet.class, DebrisNet.class, dev.orbital.farland.FarLandNet.class,
			dev.orbital.orrery.OrNet.class);

	static EqRide.View view(int cur, double since, boolean fly) {
		return new EqRide.View(cur, cur - 1, since, new double[] {1.5, -2.25, 1e9}, -since, 0.75, fly, new double[] {0, 64, -3}, new double[] {1e-7, -0.0, 3},
				12.5, !fly);
	}

	/** Two or more instances of each packet: ordinary values and edges (empty arrays, extremes, other alphabets). */
	static Map<Class<?>, List<Object>> samples() {
		Map<Class<?>, List<Object>> s = new LinkedHashMap<>();
		s.put(Net.StrikeWords.class, List.of(new Net.StrikeWords(7, 0, new int[] {1, -1, Integer.MAX_VALUE, Integer.MIN_VALUE}), new Net.StrikeWords(Integer.MAX_VALUE, 130_999, new int[0])));
		s.put(Net.SelectLaser.class, List.of(new Net.SelectLaser("nuke"), new Net.SelectLaser("")));
		s.put(Net.StrikeFx.class, List.of(new Net.StrikeFx(3, 24, 16000.5, 63.0, -29999984.0, 16000, 63, -29999984, 0.5f, 123.25f, 1, 2, 3, 4.5f, 38f, 100.5f, 80f, -7f),
				new Net.StrikeFx(-1, 0, -0.0, Double.MAX_VALUE, Double.MIN_VALUE, Integer.MIN_VALUE, -64, Integer.MAX_VALUE, Float.MAX_VALUE, -Float.MIN_VALUE, 0, 0, 0, 0f, 0f, 0f, 0f, 0f)));
		s.put(Net.StrikeData.class, List.of(new Net.StrikeData(new int[] {0, 42, -42}), new Net.StrikeData(new int[0])));
		s.put(Net.Shake.class, List.of(new Net.Shake(1f, 2.5f), new Net.Shake(0f, 0f)));
		s.put(Net.Flash.class, List.of(new Net.Flash(0xFFD55A, 0.8f, 0.1f, 0.2f, 1.5f), new Net.Flash(0, 0f, 0f, 0f, 0f)));
		s.put(Net.StopFx.class, List.of(new Net.StopFx()));
		s.put(Net.OpenWheel.class, List.of(new Net.OpenWheel()));
		s.put(Net.SetTerrain.class, List.of(new Net.SetTerrain(true), new Net.SetTerrain(false)));
		s.put(Net.StrikeClock.class, List.of(new Net.StrikeClock(5, 820), new Net.StrikeClock(Integer.MAX_VALUE, Net.StrikeClock.ENDED), new Net.StrikeClock(0, -60)));
		s.put(Net.StrikeSound.class, List.of(new Net.StrikeSound("orbitallaser:nuke.fire", 4f, 1f), new Net.StrikeSound("", 0f, 0.5f)));
		s.put(Net.Push.class, List.of(new Net.Push(0.8f, 0.55f, -0.8f), new Net.Push(0f, 0f, 0f)));
		s.put(SettingsNet.Apply.class, List.of(new SettingsNet.Apply("quality", "fast"), new SettingsNet.Apply("colour", "é中🚀")));
		s.put(SettingsNet.Sync.class, List.of(new SettingsNet.Sync(true, false, true, false), new SettingsNet.Sync(false, true, false, true)));
		s.put(SettingsNet.SetOption.class, List.of(new SettingsNet.SetOption("followdistance", 245), new SettingsNet.SetOption("seed", -1)));
		s.put(SettingsNet.SetFly.class, List.of(new SettingsNet.SetFly(40f), new SettingsNet.SetFly(1000f)));
		s.put(SettingsNet.FollowBack.class, List.of(new SettingsNet.FollowBack(1.5, 300.25, -16000.75)));
		s.put(SettingsNet.StopStrike.class, List.of(new SettingsNet.StopStrike()));
		s.put(PackNet.Rules.class, List.of(new PackNet.Rules(List.of("nuke", "worldeater"), false, List.of("plasma"), 3, 8, true),
				new PackNet.Rules(List.of(), true, List.of(), 0, 0, false)));
		s.put(FireHold.Built.class, List.of(new FireHold.Built("worldeater", true), new FireHold.Built("", false)));
		s.put(CarryNet.Carry.class, List.of(new CarryNet.Carry(1, 0.5f, 1.25f, -2f, 12.5f, (byte) 0), new CarryNet.Carry(Integer.MAX_VALUE, 0f, 0f, 0f, -180f, (byte) -1)));
		s.put(CarryNet.Ack.class, List.of(new CarryNet.Ack(9, 100.5, 64.0, -3.25, false), new CarryNet.Ack(0, 0, 0, 0, true)));
		s.put(EqNet.Ride.class, List.of(new EqNet.Ride(12.5f, view(3, 2.5, true), false, true, new double[] {1, 2, 3}),
				new EqNet.Ride(0f, view(-1, -1e300, false), true, false, new double[] {-0.5, 0, 1e-9})));
		s.put(dev.orbital.orrery.OrNet.Ride.class, List.of(new dev.orbital.orrery.OrNet.Ride(0), new dev.orbital.orrery.OrNet.Ride(17), new dev.orbital.orrery.OrNet.Ride(-1)));
		s.put(dev.orbital.orrery.OrNet.Gears.class, List.of(
				new dev.orbital.orrery.OrNet.Gears(new double[] {10.5, 65.0, -2.5}, new float[16], List.of(
						new dev.orbital.orrery.OrWreck.GearRun(0, new float[] {1f, 2f, 3f}, new float[] {0f, 0.7f, 0f, 0.7f}, 24f, 0.5f),
						new dev.orbital.orrery.OrWreck.GearRun(3, new float[] {-1f, 2.5f, 3f}, new float[] {0f, 0f, 0f, 1f}, -31f, 3.1f)), 4.25f),
				new dev.orbital.orrery.OrNet.Gears(new double[] {0, 0, 0}, new float[0], List.of(), 0f)));
		s.put(dev.orbital.orrery.OrNet.Turn.class, List.of(new dev.orbital.orrery.OrNet.Turn(0f), new dev.orbital.orrery.OrNet.Turn(17.55f)));
		s.put(dev.orbital.farland.FarLandNet.Ask.class, List.of(new dev.orbital.farland.FarLandNet.Ask(16, 7, 10), new dev.orbital.farland.FarLandNet.Ask(0, Integer.MIN_VALUE, 0),
				new dev.orbital.farland.FarLandNet.Ask(12, 0, dev.orbital.farland.FarFollow.FOLLOW, true)));
		s.put(dev.orbital.farland.FarLandNet.Field.class, List.of(new dev.orbital.farland.FarLandNet.Field(3, -1024, 2048, 63, 12, 144, new byte[] {1, -2, 3}),
				new dev.orbital.farland.FarLandNet.Field(0, Integer.MIN_VALUE, Integer.MAX_VALUE, -64, 2, 0, new byte[0])));
		s.put(DebrisNet.Batch.class, List.of(
				new DebrisNet.Batch(new int[] {1, 2}, new double[] {1, 2, 3, 4, 5, 6}, new float[] {.1f, .2f, .3f, .4f, .5f, .6f}, new int[] {10, 20}, new int[] {0, 5},
						new byte[] {1, -1}, new int[] {3}, new double[] {7, 8, 9}, new float[] {1f, 2f, 3f}, new int[] {40}, new int[] {4, 5},
						new double[] {1, 1, 1, 2, 2, 2}, new byte[] {0, 2}, new int[] {100, 200}),
				new DebrisNet.Batch(new int[0], new double[0], new float[0], new int[0], new int[0], new byte[0], new int[0], new double[0], new float[0], new int[0],
						new int[0], new double[0], new byte[0], new int[0])));
		return s;
	}

	/** Every packet record the declaring classes hold. */
	static List<Class<?>> packets() {
		List<Class<?>> out = new ArrayList<>();
		for (Class<?> c : DECLARING) {
			for (Class<?> inner : c.getDeclaredClasses()) {
				if (inner.isRecord() && CustomPacketPayload.class.isAssignableFrom(inner)) {
					out.add(inner);
				}
			}
		}
		return out;
	}

	@SuppressWarnings("unchecked")
	static StreamCodec<RegistryFriendlyByteBuf, Object> codec(Class<?> packet) throws ReflectiveOperationException {
		Field f = packet.getDeclaredField("CODEC");
		assertTrue(Modifier.isStatic(f.getModifiers()), packet.getSimpleName() + ".CODEC is not static");
		return (StreamCodec<RegistryFriendlyByteBuf, Object>) f.get(null);
	}

	@Test
	void everyPacketHasASample() {
		Map<Class<?>, List<Object>> s = samples();
		List<Class<?>> found = packets();
		assertTrue(found.size() >= 24, "only " + found.size() + " packets found: " + found);
		for (Class<?> p : found) {
			assertTrue(s.containsKey(p), p.getName() + " has no sample in PacketCodecTest.samples(): add one, so its codec is tried");
		}
	}

	@Test
	void everyPacketComesBackTheSame() throws ReflectiveOperationException {
		for (Map.Entry<Class<?>, List<Object>> e : samples().entrySet()) {
			StreamCodec<RegistryFriendlyByteBuf, Object> codec = codec(e.getKey());
			for (Object sample : e.getValue()) {
				RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
				codec.encode(buf, sample);
				int written = buf.writerIndex();
				Object back = codec.decode(buf);
				String what = e.getKey().getSimpleName() + " " + describe(sample);
				assertEquals(0, buf.readableBytes(), what + ": " + buf.readableBytes() + " of its " + written + " bytes left unread");
				String diff = diff(sample, back, "");
				if (diff != null) {
					fail(what + " came back different: " + diff);
				}
				// (twice through gives the same bytes)
				RegistryFriendlyByteBuf again = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
				codec.encode(again, back);
				assertEquals(written, again.writerIndex(), what + ": encoded again, a different length");
			}
		}
	}

	@Test
	void typesAreTheirOwnAndUnique() throws ReflectiveOperationException {
		Set<String> ids = new HashSet<>();
		Map<Class<?>, List<Object>> s = samples();
		for (Class<?> p : packets()) {
			Field t = p.getDeclaredField("TYPE");
			CustomPacketPayload.Type<?> type = (CustomPacketPayload.Type<?>) t.get(null);
			assertNotNull(type, p.getSimpleName() + ".TYPE");
			assertEquals(OrbitalMod.MOD_ID, type.id().getNamespace(), p.getSimpleName() + "'s id is not the mod's: " + type.id());
			assertTrue(ids.add(type.id().toString()), "two packets share the id " + type.id());
			for (Object o : s.getOrDefault(p, List.of())) {
				assertSame(type, ((CustomPacketPayload) o).type(), p.getSimpleName() + ".type() is not its TYPE");
			}
		}
	}

	@Test
	void theBiggestTableFitsAPacket() throws ReflectiveOperationException {
		RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
		codec(Net.StrikeWords.class).encode(buf, new Net.StrikeWords(Integer.MAX_VALUE, Integer.MAX_VALUE, new int[Net.MAX_WORDS]));
		// (the game refuses a custom payload over 1 MiB; Net.MAX_WORDS keeps one under half of that)
		assertTrue(buf.writerIndex() < 1 << 19, "a full StrikeWords is " + buf.writerIndex() + " bytes");
	}

	/** Null if `a` and `b` hold the same values (records by component, arrays by element, floats by their bits), else where they differ. */
	static String diff(Object a, Object b, String path) {
		if (a == null || b == null) {
			return a == b ? null : path + ": " + a + " against " + b;
		}
		if (a instanceof List && b instanceof List) {
			return a.equals(b) ? null : path + ": " + a + " against " + b;
		}
		if (a.getClass() != b.getClass()) {
			return path + ": a " + a.getClass().getSimpleName() + " came back a " + b.getClass().getSimpleName();
		}
		if (a.getClass().isRecord()) {
			for (RecordComponent c : a.getClass().getRecordComponents()) {
				try {
					String d = diff(c.getAccessor().invoke(a), c.getAccessor().invoke(b), path + "." + c.getName());
					if (d != null) {
						return d;
					}
				} catch (ReflectiveOperationException e) {
					return path + "." + c.getName() + ": " + e;
				}
			}
			return null;
		}
		if (a instanceof Float f) {
			return Float.floatToIntBits(f) == Float.floatToIntBits((Float) b) ? null : path + ": " + a + " against " + b;
		}
		if (a instanceof Double d) {
			return Double.doubleToLongBits(d) == Double.doubleToLongBits((Double) b) ? null : path + ": " + a + " against " + b;
		}
		if (a.getClass().isArray() || a instanceof List) {
			return Objects.deepEquals(a, b) ? null : path + ": " + describe(a) + " against " + describe(b);
		}
		return a.equals(b) ? null : path + ": " + a + " against " + b;
	}

	static String describe(Object o) {
		if (o instanceof int[] a) {
			return java.util.Arrays.toString(a);
		}
		if (o instanceof double[] a) {
			return java.util.Arrays.toString(a);
		}
		if (o instanceof float[] a) {
			return java.util.Arrays.toString(a);
		}
		if (o instanceof byte[] a) {
			return java.util.Arrays.toString(a);
		}
		return String.valueOf(o);
	}
}
