package dev.orbital.safe;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.zip.CRC32;

/**
 * A program binary's file in `.orbital/programs` (client/ShaderProc writes it, client/GlPrograms loads it). Checked before the
 * driver is handed it: a driver given a cut-off or foreign binary is meant to refuse it, but one that does not would end the game
 * inside its own code, where Java sees nothing.
 *
 * <p>Version 2 ("ORBQ"), little-endian: magic, the binary's format, its length, its CRC-32, the first 8 bytes of SHA-256 of the
 * driver string (ShaderProc.driver: vendor, renderer, version) it came from, then the binary. Version 1 ("ORBP": magic, format,
 * binary, nothing else) is still read, with only what can be checked of it (its folder is already the driver's).
 */
public final class ProgramFile {
	private ProgramFile() {}

	public static final int MAGIC1 = 0x4F524250, MAGIC2 = 0x4F524251;
	public static final int HEAD1 = 8, HEAD2 = 24;
	/** No binary of ours comes near this (the largest is 1.35 MB): a length past it is a broken file. */
	public static final int MOST = 64 << 20;

	/** Where the binary is in a file that passed: its format, its first byte and its length; `checked`: a version 2 file (length, CRC and driver checked). */
	public record Parsed(int format, int offset, int length, boolean checked) {}

	/** A version 2 file's bytes for `binary`'s first `length` bytes. */
	public static byte[] write(int format, byte[] binary, int length, String driver) {
		byte[] b = new byte[HEAD2 + length];
		CRC32 crc = new CRC32();
		crc.update(binary, 0, length);
		ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).putInt(MAGIC2).putInt(format).putInt(length).putInt((int) crc.getValue())
				.putLong(driverKey(driver));
		System.arraycopy(binary, 0, b, HEAD2, length);
		return b;
	}

	/** The file `b` read for driver `driver`, or null if it must not be handed to the driver ({@link #why} says why). */
	public static Parsed parse(byte[] b, String driver) {
		return why(b, driver) == null ? parsed(b) : null;
	}

	/** Why file `b` must not be handed to driver `driver`, or null if it may. */
	public static String why(byte[] b, String driver) {
		if (b == null || b.length < HEAD1 + 1) {
			return "empty or cut off (" + (b == null ? 0 : b.length) + " bytes)";
		}
		ByteBuffer h = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
		int magic = h.getInt(0), format = h.getInt(4);
		if (magic == MAGIC1) {
			return format == 0 ? "no binary format" : b.length - HEAD1 > MOST ? "too long" : null;
		}
		if (magic != MAGIC2) {
			return "not a program file";
		}
		if (b.length < HEAD2 + 1) {
			return "cut off in its head";
		}
		int length = h.getInt(8);
		if (format == 0) {
			return "no binary format";
		}
		if (length <= 0 || length > MOST || length != b.length - HEAD2) {
			return "its length is wrong (" + length + " said, " + (b.length - HEAD2) + " there)";
		}
		if (driver != null && h.getLong(16) != driverKey(driver)) {
			return "another driver's";
		}
		CRC32 crc = new CRC32();
		crc.update(b, HEAD2, length);
		if ((int) crc.getValue() != h.getInt(12)) {
			return "damaged (its CRC does not match)";
		}
		return null;
	}

	private static Parsed parsed(byte[] b) {
		ByteBuffer h = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
		if (h.getInt(0) == MAGIC1) {
			return new Parsed(h.getInt(4), HEAD1, b.length - HEAD1, false);
		}
		return new Parsed(h.getInt(4), HEAD2, h.getInt(8), true);
	}

	/** The first 8 bytes of SHA-256 of the driver string. */
	public static long driverKey(String driver) {
		try {
			byte[] d = MessageDigest.getInstance("SHA-256").digest((driver == null ? "" : driver).getBytes(StandardCharsets.UTF_8));
			return ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN).getLong(0);
		} catch (Exception e) {
			return 0L;
		}
	}
}
