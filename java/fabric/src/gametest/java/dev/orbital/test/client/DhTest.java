package dev.orbital.test.client;

import com.seibel.distanthorizons.api.DhApi;

/**
 * TEST ONLY. Distant Horizons kept small in the client test (the test world needs no range): its far land to `chunks` chunks and
 * its work on `threads` threads. Only called when Distant Horizons is loaded (its API is compile-only here). Returns what it did.
 */
public final class DhTest {
	private DhTest() {}

	public static String limit(int chunks, int threads) {
		if (DhApi.Delayed.configs == null) {
			return "Distant Horizons not ready: its range and threads left as they are";
		}
		DhApi.Delayed.configs.graphics().chunkRenderDistance().setValue(chunks);
		DhApi.Delayed.configs.multiThreading().threadCount().setValue(threads);
		return "Distant Horizons: far land to " + chunks + " chunks, " + threads + " threads";
	}

	/**
	 * TEST ONLY. Distant Horizons' own vanilla fade (its config {@code vanillaFadeMode}, default DOUBLE_PASS) put in memory for the run (ConfigEntry's
	 * setWithoutSaving: nothing is written to its config file; its API value, which looks the natural place, is reset every frame by something inside it):
	 * {@code none}, {@code single}, {@code double}, or {@code own} to leave it alone. Returns what it did. Used to tell what Distant Horizons' fade does to a
	 * picture from what the mod does.
	 */
	public static String fade(String mode) {
		if (mode == null || mode.isEmpty() || mode.equals("own")) {
			return "Distant Horizons' vanilla fade left as the mod and its config have it";
		}
		return "Distant Horizons' vanilla fade put to " + mode + " by the test: " + fadeValue(mode.equalsIgnoreCase("none") ? "NONE" : mode.equalsIgnoreCase("single") ? "SINGLE_PASS" : "DOUBLE_PASS");
	}

	/** TEST ONLY. Distant Horizons' clouds on or off through its API ({@code on}, {@code off}; {@code own}: left alone). Returns what it did. */
	public static String clouds(String mode) {
		if (mode == null || mode.isEmpty() || mode.equals("own")) {
			return "Distant Horizons' clouds left as they are";
		}
		boolean on = mode.equals("on");
		DhApi.Delayed.configs.graphics().genericRendering().cloudRenderingEnabled().setValue(on);
		return "Distant Horizons' clouds " + (on ? "on" : "off");
	}

	/** TEST ONLY. Distant Horizons' own rendering on or off through its API (the far land not drawn: as with no Distant Horizons, the mod still loaded). */
	public static void rendering(boolean on) {
		DhApi.Delayed.configs.graphics().renderingEnabled().setValue(on);
	}

	/** TEST ONLY. What Distant Horizons reads as its vanilla fade now (the entry's get(): the API value if there is one), and what the API value is; or why not. */
	public static String fadeNow() {
		try {
			Object entry = Class.forName("com.seibel.distanthorizons.core.config.Config$Client$Advanced$Graphics$Quality").getField("vanillaFadeMode").get(null);
			Object now = entry.getClass().getMethod("get").invoke(entry);
			java.lang.reflect.Field api = entry.getClass().getDeclaredField("apiValue");
			api.setAccessible(true);
			return now + " (api value " + api.get(entry) + ")";
		} catch (Throwable t) {
			return "unknown (" + t + ")";
		}
	}

	/**
	 * TEST ONLY. Distant Horizons' "reduce overdraw with fast movement" (Graphics > Culling: its overdraw radius, which its clip and its vanilla fade
	 * both go by, shrinks to a fifth while the camera is fast) forced on or off for the run through the quiet API value; {@code null}: left as it is.
	 */
	public static String reduceOverdraw(Boolean on) {
		try {
			Object entry = Class.forName("com.seibel.distanthorizons.core.config.Config$Client$Advanced$Graphics$Culling").getField("reduceOverdrawWithFastMovement").get(null);
			java.lang.reflect.Field api = entry.getClass().getDeclaredField("apiValue");
			api.setAccessible(true);
			api.set(entry, on);
			return "Distant Horizons' reduce-overdraw-with-fast-movement " + (on == null ? "left to its config" : "forced " + on) + " (reads " + entry.getClass().getMethod("get").invoke(entry) + ")";
		} catch (Throwable t) {
			return "reduce-overdraw could not be set (" + t + ")";
		}
	}

	/** TEST ONLY. The fade's value itself put in memory (not saved: ConfigEntry.setWithoutSaving) to {@code mode}, or back to {@code DOUBLE_PASS}. Returns what it reads after. */
	public static String fadeValue(String mode) {
		try {
			Object entry = Class.forName("com.seibel.distanthorizons.core.config.Config$Client$Advanced$Graphics$Quality").getField("vanillaFadeMode").get(null);
			Object v = com.seibel.distanthorizons.api.enums.config.EDhApiMcRenderingFadeMode.valueOf(mode);
			entry.getClass().getMethod("setWithoutSaving", Object.class).invoke(entry, v);
			return "reads " + entry.getClass().getMethod("get").invoke(entry);
		} catch (Throwable t) {
			return "could not be set (" + t + ")";
		}
	}

	/**
	 * TEST ONLY (job W2): what Distant Horizons' data holds for the world's column (x, z), its datapoints from the top down as {@code [bottom, top) block detail}, with
	 * the gaps between them (air the data keeps), to say whether its far land could make an island's underside after the cut: the cut leaves 4 blocks of air under
	 * each island. {@code (no column)} when its data has none yet.
	 */
	public static String column(int x, int z) {
		try {
			var proxy = DhApi.Delayed.worldProxy;
			if (proxy == null || !proxy.worldLoaded()) {
				return "(no Distant Horizons world)";
			}
			com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper level = null;
			for (var w : proxy.getAllLoadedLevelWrappers()) {
				level = w;
				break;
			}
			if (level == null) {
				return "(no level)";
			}
			var r = DhApi.Delayed.terrainRepo.getColumnDataAtBlockPos(level, x, z, DhApi.Delayed.terrainRepo.createSoftCache());
			if (!r.success || r.payload == null) {
				return "(no column: " + r.message + ")";
			}
			StringBuilder b = new StringBuilder();
			var pts = r.payload;
			int above = Integer.MIN_VALUE;
			for (var p : pts) {
				if (above != Integer.MIN_VALUE && above > p.topYBlockPos) {
					b.append(" gap ").append(above - p.topYBlockPos);
				}
				b.append(" [").append(p.bottomYBlockPos).append(',').append(p.topYBlockPos).append(')').append(p.blockStateWrapper.isAir() ? "air" : p.blockStateWrapper.getSerialString().replaceAll("^.*:", "")).append(" d").append(p.detailLevel);
				above = p.bottomYBlockPos;
			}
			return pts.length + " datapoints:" + b;
		} catch (Throwable t) {
			return "(failed: " + t + ")";
		}
	}
}
