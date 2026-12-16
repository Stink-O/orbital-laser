package dev.orbital.client;

import java.util.Locale;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * `mcctl chunks [R]` (a measuring aid for tools/mcctl.py, off unless -Dorbital.ctl): how much of the land round the player is loaded
 * right now, as the game itself counts it. R defaults to the render distance.
 *
 * <ul>
 * <li>{@code server N/M}: the chunks of the (2R+1) square round the player that the integrated server holds loaded (FULL, visible),
 *   of M;</li>
 * <li>{@code client N/M}: the same on the client (sent, received and put in its chunk cache);</li>
 * <li>{@code total}: every chunk the server has loaded in the player's level (the strike's own land included), and the
 *   chunks the strikes hold tickets on ({@code Strike.heldChunks});</li>
 * <li>{@code strikeLoading}: the strikes' chunks whose tickets are made and which have not loaded yet ({@code WorkerCap.landLoading});</li>
 * <li>{@code pool par A/B act C run D queued E sub F}: the game's worker pool (Worker-Main: chunk generation, the game's own
 *   section meshing): its parallelism now and as the machine has it, the threads active and running, the tasks queued on workers
 *   and submitted from outside; {@code held} whether the mod's WorkerCap holds it now;</li>
 * <li>{@code mainq}: the integrated server thread's pending tasks.</li>
 * </ul>
 * Never changes anything. The server's side runs on the server's own thread.
 */
final class ChunkCount {
	private ChunkCount() {}

	static String answer(String arg) throws Exception {
		Minecraft mc = Minecraft.getInstance();
		var server = mc.getSingleplayerServer();
		if (server == null || mc.player == null || mc.level == null) {
			return "error no integrated server or no world";
		}
		int r = arg.isBlank() ? mc.options.renderDistance().get() : Integer.parseInt(arg.trim());
		int px = ((int) Math.floor(mc.player.getX())) >> 4, pz = ((int) Math.floor(mc.player.getZ())) >> 4;
		java.util.UUID id = mc.player.getUUID();
		int side = 2 * r + 1, all = side * side;
		var level = mc.level;
		// (the client's cache is read on the render thread: this runs on the control thread)
		java.util.concurrent.CompletableFuture<Integer> client = new java.util.concurrent.CompletableFuture<>();
		mc.execute(() -> {
			int n = 0;
			for (int dx = -r; dx <= r; dx++) {
				for (int dz = -r; dz <= r; dz++) {
					if (level.getChunkSource().getChunk(px + dx, pz + dz, ChunkStatus.FULL, false) != null) {
						n++;
					}
				}
			}
			client.complete(n);
		});
		String s = server.submit(() -> {
			var sp = server.getPlayerList().getPlayer(id);
			if (sp == null) {
				return "error no server player";
			}
			var src = sp.level().getChunkSource();
			// (round the player the server knows, whose tickets the game loads for: the client's own position may differ, a plate ridden)
			int sx = ((int) Math.floor(sp.getX())) >> 4, sz = ((int) Math.floor(sp.getZ())) >> 4;
			int n = 0, atClient = 0, noHolder = 0, beyond = 0;
			int[] near = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}; // (the nearest missing chunk: distance, dx, dz)
			int nearLevel = 0;
			java.util.TreeMap<String, Integer> byStatus = new java.util.TreeMap<>();
			for (int dx = -r; dx <= r; dx++) {
				for (int dz = -r; dz <= r; dz++) {
					if (src.getChunkNow(sx + dx, sz + dz) != null) {
						n++;
					} else {
						// (what the game holds of a chunk it has not loaded: no holder at all (no ticket wants it), or how far it has got)
						var holder = src.chunkMap.getUpdatingChunkIfPresent(net.minecraft.world.level.ChunkPos.pack(sx + dx, sz + dz));
						if (holder == null) {
							noHolder++;
						} else {
							var st = holder.getLatestStatus();
							byStatus.merge((st == null ? "none" : st.toString().replace("minecraft:", "")) + (holder.getTicketLevel() > 33 ? "+L" + holder.getTicketLevel() : ""), 1, Integer::sum);
							if (holder.getTicketLevel() > 33) {
								beyond++;
							}
							int d = Math.max(Math.abs(dx), Math.abs(dz));
							if (d < near[0]) {
								near[0] = d;
								near[1] = dx;
								near[2] = dz;
								nearLevel = holder.getTicketLevel();
							}
						}
					}
					if (src.getChunkNow(px + dx, pz + dz) != null) {
						atClient++;
					}
				}
			}
			return String.format(Locale.ROOT, "server %d/%d total %d held %d mainq %d light %s", n, all, src.getLoadedChunksCount(), dev.orbital.Strike.heldChunks(),
					src.getPendingTasksCount(), light(sp.level())) + String.format(Locale.ROOT, " ATCLIENT %d OFFSET %d,%d MISS pipe=%s pw=%d vd=%d sim=%d nearest=%d@%d,%d/L%d noholder=%d %s", atClient, sx - px, sz - pz,
					pipe(src), dev.orbital.world.ChunkLoading.width(4), server.getPlayerList().getViewDistance(), server.getPlayerList().getSimulationDistance(), near[0] == Integer.MAX_VALUE ? -1 : near[0], near[1] == Integer.MAX_VALUE ? 0 : near[1],
					near[2] == Integer.MAX_VALUE ? 0 : near[2], nearLevel, noHolder, byStatus.toString().replace(" ", ""));
		}).get(10, TimeUnit.SECONDS);
		if (s.startsWith("error")) {
			return s;
		}
		int c = client.get(5, TimeUnit.SECONDS);
		return String.format(Locale.ROOT, "ok chunks r %d %s client %d/%d strikeLoading %d %s", r, s, c, all, dev.orbital.world.WorkerCap.landLoadingNow(),
				dev.orbital.world.WorkerCap.describePool());
	}

	private static java.lang.reflect.Field lightTasks, ticketDispatcher;

	/**
	 * How many chunks the game's throttle on the players' loading has in execution now (`ThrottlingChunkTaskDispatcher`: 4, or the
	 * width ChunkLoading gives it while a strike is on), from its own debug status ("name=[key:[x, z],...], s=sleeping").
	 */
	private static String pipe(net.minecraft.server.level.ServerChunkCache src) {
		try {
			var dm = src.chunkMap.getDistanceManager();
			if (ticketDispatcher == null) {
				ticketDispatcher = net.minecraft.server.level.DistanceManager.class.getDeclaredField("ticketDispatcher");
				ticketDispatcher.setAccessible(true);
			}
			var d = (net.minecraft.server.level.ThrottlingChunkTaskDispatcher) ticketDispatcher.get(dm);
			String status = d.getDebugStatus();
			int n = 0;
			var m = java.util.regex.Pattern.compile("-?\\d+:\\[").matcher(status);
			while (m.find()) {
				n++;
			}
			return n + (status.endsWith("s=true") ? "s" : "");
		} catch (Throwable t) {
			return "?";
		}
	}

	/** The light engine's state: whether it has work and how many tasks wait in its queue (the server's single light lane), `work/tasks`. */
	private static String light(net.minecraft.server.level.ServerLevel level) {
		try {
			var engine = level.getLightEngine();
			if (lightTasks == null) {
				lightTasks = net.minecraft.server.level.ThreadedLevelLightEngine.class.getDeclaredField("lightTasks");
				lightTasks.setAccessible(true);
			}
			int tasks = ((java.util.List<?>) lightTasks.get(engine)).size();
			return (engine.hasLightWork() ? "1" : "0") + "/" + tasks;
		} catch (Throwable t) {
			return "?";
		}
	}
}
