package dev.orbital.client;

import dev.orbital.OrbitalMod;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which lasers' effects stay built (2026-12-03). A laser's built passes (its programs in the driver, its world warp's terrain
 * pipelines, Distant Horizons' version of them) were kept for the whole session, so every laser picked stayed in the game's memory
 * and the driver's: a long session of heavy lasers only climbed. Now only the chosen laser's are kept, and the one picked before
 * it while both are small and memory is plentiful; the rest are let go (ShaderWarmup.release) and built again, from the programs
 * kept on disk (GlPrograms), when picked again. A laser with a strike on screen is never let go, nor a world warp that is on.
 *
 * `-Dorbital.resident=N`: keep at most N lasers' (1 or 2; 0 keeps every one, as before). `-Dorbital.resident.bigMiB=M`: a laser
 * whose programs hold M MiB or more counts as big (default 16): with a big one, only the chosen is kept.
 */
public final class LaserResidency {
	private LaserResidency() {}

	static final int MAX = Integer.getInteger("orbital.resident", 2);
	static final long BIG = Long.getLong("orbital.resident.bigMiB", 16L) << 20;
	/** Room for two: the Java heap at least this free (of its maximum), and the machine at least this much memory free. */
	private static final double HEAP_FREE = 0.35;
	private static final long SYSTEM_FREE = 3L << 30;
	private static final long CARD_FREE = 1536L << 20;

	/** The passes picked, the latest first. */
	private static final List<String> RECENT = new ArrayList<>();
	/** The most each pass has held built (bytes): its size, also while it is not built. */
	private static final Map<String, Long> SIZE = new HashMap<>();
	private static int ticks;
	private static long freedBytes;
	private static int freedLasers;
	private static String lastSaid = "";

	/** Each client tick (render thread, after ShaderWarmup.tick). */
	static void tick() {
		if (MAX <= 0) {
			return;
		}
		try {
			String chosen = StrikePasses.chosenPass();
			boolean changed = false;
			if (chosen != null && (RECENT.isEmpty() || !RECENT.get(0).equals(chosen))) {
				RECENT.remove(chosen);
				RECENT.add(0, chosen);
				changed = true;
			}
			if (!changed && ++ticks % 20 != 0) {
				return;
			}
			for (String n : StrikePasses.passNames()) {
				long b = StrikePasses.residentBytes(n);
				if (b > 0) {
					SIZE.merge(n, b, Math::max);
				}
			}
			Set<String> keep = new HashSet<>(StrikeShader.passesOnScreen());
			if (chosen != null) {
				keep.add(chosen);
			}
			if (MAX >= 2 && RECENT.size() >= 2 && !big(chosen) && !big(RECENT.get(1)) && roomy()) {
				keep.add(RECENT.get(1));
			}
			for (String n : StrikePasses.passNames()) {
				if (keep.contains(n)) {
					continue;
				}
				long b = StrikePasses.residentBytes(n);
				int k = StrikePasses.release(n);
				if (k > 0) {
					freedBytes += b;
					freedLasers++;
					dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: let go of {}'s built effects ({} programs, {} MiB of driver binaries; kept: {}): built again from disk if picked again",
							n, k, String.format(java.util.Locale.ROOT, "%.1f", b / 1048576.0), keep);
				}
			}
		} catch (Throwable t) {
			String s = t.toString();
			if (!s.equals(lastSaid)) {
				lastSaid = s;
				OrbitalMod.LOGGER.warn("orbital: deciding which lasers' effects stay built failed ({}): they are kept", s);
			}
		}
	}

	private static boolean big(String n) {
		return n != null && SIZE.getOrDefault(n, 0L) >= BIG;
	}

	/** Whether memory is plentiful enough to keep a second laser's effects: the Java heap, the machine, the card where it says. */
	static boolean roomy() {
		Runtime r = Runtime.getRuntime();
		long max = r.maxMemory(), used = r.totalMemory() - r.freeMemory();
		if (max <= (4L << 30) || (max - used) < HEAP_FREE * max || dev.orbital.world.HeapPressure.isShort()) {
			return false;
		}
		long sys = ShaderWarmup.available();
		if (sys > 0 && sys < SYSTEM_FREE) {
			return false;
		}
		long card = cardFree();
		return card < 0 || card >= CARD_FREE;
	}

	/** The card's free memory in bytes (NVIDIA's GL_NVX_gpu_memory_info, AMD's GL_ATI_meminfo), or -1 if it doesn't say. Render thread. */
	static long cardFree() {
		try {
			var caps = org.lwjgl.opengl.GL.getCapabilities();
			if (caps.GL_NVX_gpu_memory_info) {
				return (long) org.lwjgl.opengl.GL11C.glGetInteger(0x9049) << 10; // GPU_MEMORY_INFO_CURRENT_AVAILABLE_VIDMEM_NVX, KiB
			}
			if (caps.GL_ATI_meminfo) {
				int[] v = new int[4];
				org.lwjgl.opengl.GL11C.glGetIntegerv(0x87FC, v); // TEXTURE_FREE_MEMORY_ATI, KiB
				return (long) v[0] << 10;
			}
		} catch (Throwable ignored) {
			// (not told)
		}
		return -1L;
	}

	/** The card's free memory, MiB (-1: not told), asked at most once a second (it is a driver query). Render thread. */
	public static int cardFreeMiB() {
		long now = System.nanoTime();
		if (now - cardAskedNs > 1_000_000_000L) {
			cardAskedNs = now;
			long b = cardFree();
			cardMiB = b < 0 ? -1 : (int) Math.min(Integer.MAX_VALUE, b >> 20);
		}
		return cardMiB;
	}

	private static long cardAskedNs = Long.MIN_VALUE / 2;
	private static int cardMiB = -1;

	/** For `mcctl memory`: the passes built now (MiB each), what was let go, and the heap and card. */
	static String describe() {
		StringBuilder sb = new StringBuilder("resident");
		long total = 0L;
		for (String n : StrikePasses.passNames()) {
			long b = StrikePasses.residentBytes(n);
			if (b > 0) {
				sb.append(' ').append(n).append('=').append(String.format(java.util.Locale.ROOT, "%.1f", b / 1048576.0));
				total += b;
			}
		}
		Runtime r = Runtime.getRuntime();
		return sb.append(String.format(java.util.Locale.ROOT, " total %.1f MiB freed %d lasers %.1f MiB released %d heap %d/%d MiB card free %d MiB roomy %b targets %.1f MiB tables %.1f MiB targetsFreed %d; %s",
				total / 1048576.0, freedLasers, freedBytes / 1048576.0, ShaderWarmup.released, (r.totalMemory() - r.freeMemory()) >> 20, r.maxMemory() >> 20,
				cardFree() >> 20, roomy(), StrikeDraw.targetBytes() / 1048576.0, StrikeShader.tableBytes() / 1048576.0, StrikeDraw.targetsFreed,
				dev.orbital.world.HeapPressure.describe())).toString();
	}
}
