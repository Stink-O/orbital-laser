package dev.orbital.safe;

import java.util.Locale;

/**
 * Whether the machine has the memory for one more of our programs to be compiled now. NVIDIA's compiler takes gigabytes for the
 * biggest passes (java/docs/round-2026-11-29-catchup/speed-handover.md: the builder at 4.3 GB for the Downfall, 4.4 the Sky
 * Breaks, 5.4 the World Eater; the Colossi once 7.1). On Windows what runs out is the commit limit (the memory and the page file
 * together, which every allocation is charged against whether or not it is touched): a compile that takes the charge to the limit
 * makes the next allocation fail in whichever process asks, the game's included, and the game ends with no word from Java. So a
 * program waits (the laser shows LOADING) while the headroom is short.
 *
 * <p>Headroom: on Windows the commit limit less the charge (OSHI's VirtualMemory, as the game's own system report reads it; else
 * the JDK's, whose "swap" on Windows is the page file's commit); on Linux MemAvailable (no commit limit is kept there by default:
 * the kernel's out-of-memory killer ends the biggest process, the game); none on macOS (headroomNow). -1 when it can't be told
 * (then nothing waits). `-Dorbital.memguard=off` turns the wait off; `-Dorbital.memguard.reserveMiB=N` sets what is kept spare.
 */
public final class Room {
	private Room() {}

	public static final boolean OFF = "off".equals(System.getProperty("orbital.memguard"));
	/** Kept spare besides a program's own need: the game, the driver and the rest of the machine go on meanwhile. */
	public static final long RESERVE = Long.getLong("orbital.memguard.reserveMiB", 1024L) << 20;
	/** The least and most one program is taken to need. */
	public static final long LEAST = 512L << 20, MOST = 6L << 30;
	/** Bytes of compiler memory a byte of fragment shader is taken to need: the World Eater's 488 KB half stage to ~5.6 GB, the Downfall's 318 KB to ~3.6. */
	public static final long PER_BYTE = 12_000L;

	static final String OS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
	public static final boolean WINDOWS = OS.contains("win"), MAC = OS.contains("mac"), LINUX = OS.contains("linux");

	/** What compiling a program whose shaders are `sourceBytes` long is taken to need. */
	public static long need(long sourceBytes) {
		return Math.max(LEAST, Math.min(MOST, sourceBytes * PER_BYTE));
	}

	/** The machine's memory: available physical, total physical, the commit charge and its limit (bytes; -1: not told). */
	public record Mem(long avail, long total, long commitUsed, long commitLimit) {
		public static final Mem UNKNOWN = new Mem(-1L, -1L, -1L, -1L);

		/** What can still be taken for a compile (bytes), as the class comment says; -1 when not told. */
		public long headroom(boolean windows) {
			if (windows) {
				if (commitLimit > 0 && commitUsed >= 0) {
					return Math.max(0L, commitLimit - commitUsed);
				}
				return avail;
			}
			return avail;
		}

		public String say() {
			StringBuilder b = new StringBuilder();
			b.append(avail >= 0 ? gib(avail) : "?").append(" GiB of ").append(total >= 0 ? gib(total) : "?").append(" GiB free");
			if (commitLimit > 0) {
				b.append("; commit ").append(gib(commitUsed)).append(" of ").append(gib(commitLimit)).append(" GiB");
			}
			return b.toString();
		}
	}

	public static String gib(long b) {
		return String.format(Locale.ROOT, "%.1f", b / (double) (1L << 30));
	}

	/** Whether a program needing `need` fits into `headroom` with `inFlight` already claimed by compiles under way. Unknown headroom fits. */
	public static boolean fits(long headroom, long inFlight, long need) {
		return OFF || headroom < 0 || headroom - inFlight >= need + RESERVE;
	}

	private static long inFlight;

	/** Claims `need` for a compile if it fits now (true), to be given back with {@link #release}; false: wait and ask again. */
	public static synchronized boolean claim(long need) {
		if (!fits(headroomNow(), inFlight, need)) {
			return false;
		}
		inFlight += need;
		return true;
	}

	/** Claims `need` whether or not it fits (a program that has waited long enough goes ahead). */
	public static synchronized void force(long need) {
		inFlight += need;
	}

	public static synchronized void release(long need) {
		inFlight = Math.max(0L, inFlight - need);
	}

	/** Whether a program needing `need` fits now, claiming nothing (a compile in the game's own context: one at a time there). */
	public static synchronized boolean fitsNow(long need) {
		return fits(headroomNow(), inFlight, need);
	}

	/** The headroom now; -1 (never waits) on macOS, whose memory free for use says little (it compresses and swaps instead) and whose compiler's needs are not measured. */
	public static long headroomNow() {
		return MAC ? -1L : now().headroom(WINDOWS);
	}

	private static volatile boolean oshiBroken;
	private static volatile Mem last = Mem.UNKNOWN;
	private static volatile long lastNs;

	/** The machine's memory now (asked at most twice a second). Never throws. */
	public static Mem now() {
		long t = System.nanoTime();
		if (lastNs != 0L && t - lastNs < 500_000_000L) {
			return last;
		}
		lastNs = t;
		Mem m = Mem.UNKNOWN;
		try {
			m = probe();
		} catch (Throwable ignored) {
			// (not told)
		}
		last = m;
		return m;
	}

	private static Mem probe() {
		long avail = -1L, total = -1L, used = -1L, limit = -1L;
		if (LINUX) {
			long[] mi = meminfo();
			avail = mi[0];
			total = mi[1];
		}
		if (!oshiBroken) try {
			Oshi o = Oshi.get();
			if (avail < 0) {
				avail = o.mem.getAvailable();
			}
			if (total < 0) {
				total = o.mem.getTotal();
			}
			if (WINDOWS) {
				oshi.hardware.VirtualMemory v = o.mem.getVirtualMemory();
				limit = v.getVirtualMax();
				used = v.getVirtualInUse();
			}
		} catch (Throwable t) {
			oshiBroken = true; // (no OSHI, or it failed: the JDK's below, from now on)
		}
		if (java.lang.management.ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os) {
			if (avail < 0) {
				avail = os.getFreeMemorySize();
			}
			if (total < 0) {
				total = os.getTotalMemorySize();
			}
			if (WINDOWS && limit <= 0) {
				// (on Windows the JDK's "swap" is GlobalMemoryStatusEx's page file: the commit limit and what can still be committed)
				long t = os.getTotalSwapSpaceSize(), f = os.getFreeSwapSpaceSize();
				if (t > 0 && f >= 0) {
					limit = t;
					used = t - f;
				}
			}
		}
		return new Mem(avail, total, used, limit);
	}

	/** Linux: MemAvailable and MemTotal from /proc/meminfo (-1 each when not there). */
	private static long[] meminfo() {
		long[] out = {-1L, -1L};
		try {
			for (String line : java.nio.file.Files.readAllLines(java.nio.file.Path.of("/proc/meminfo"))) {
				if (line.startsWith("MemAvailable:")) {
					out[0] = Long.parseLong(line.replaceAll("[^0-9]", "")) << 10;
				} else if (line.startsWith("MemTotal:")) {
					out[1] = Long.parseLong(line.replaceAll("[^0-9]", "")) << 10;
				}
			}
		} catch (Throwable ignored) {
			// (not told)
		}
		return out;
	}

	/** OSHI (on the game's own path: its system report uses it), made once; its class only loaded when asked. */
	private static final class Oshi {
		private static Oshi one;
		final oshi.hardware.GlobalMemory mem;

		private Oshi() {
			mem = new oshi.SystemInfo().getHardware().getMemory();
		}

		static synchronized Oshi get() {
			if (one == null) {
				one = new Oshi();
			}
			return one;
		}
	}
}
