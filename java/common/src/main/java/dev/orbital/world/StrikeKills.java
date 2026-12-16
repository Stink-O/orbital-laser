package dev.orbital.world;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.orbital.OrbitalMod;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.ChunkPos;

/**
 * The strikes' kills ({@code execute positioned ... run kill @e[...]}, as ServerRules leaves them), run without the command and
 * without one death holding the server's tick (the port's own; 2026-12-12, Kyle's log: "a strike command took 154 ms" for the
 * Orrery's kill at its land swap).
 *
 * <p>The victims are exactly the command's: its selector is read by the game's own parser and its entities found by the game's own
 * {@code EntitySelector.findEntities} at the command's position (its distance already makes the search a box round it, as vanilla's
 * does), and each is killed as {@code KillCommand} kills it ({@code entity.kill(level)}: the same deaths, drops and messages). What
 * changes is when:
 * <ul>
 * <li>The deaths go in under a time budget a tick ({@code -Dorbital.kill.ms}, 4; what is not alive, an item, an orb, a falling block,
 * goes at once, first): what is left dies in the next ticks, the list fixed
 * as the command ran (a mob walking in afterwards is not taken, as before). A few hundred mobs take a few ms; it is the odd death
 * that costs far more which held the tick.</li>
 * <li>A villager's death releases its home, job site and meeting point ({@code Villager.releasePoi}), which reads the point of interest
 * map of that place's chunk; a chunk whose map is not in memory yet is read from disk there and then, waiting on the IO thread and
 * then on the game's worker pool to parse it ({@code SectionStorage.getOrLoad}: a {@code join}), and while a strike's land is made
 * that pool is busy and held to fewer threads ({@code WorkerCap}): tens to hundreds of ms for one villager. Here such a villager
 * waits (alive) for those maps to be read in the background ({@code PoiManager.prefetch}) and dies once they are in, or after
 * {@code POI_WAIT} ticks whatever happens.</li>
 * </ul>
 * A command in any other form (another subcommand, a selector the game will not read here) is left to the game as before.
 * {@code -Dorbital.kill.direct=off}: every kill run as the command, as before; {@code -Dorbital.kill.log=true}: a line for every kill.
 */
public final class StrikeKills {
	private StrikeKills() {
	}

	/** Whether the strikes' kills are run here (else as commands). */
	public static final boolean ON = !"off".equals(System.getProperty("orbital.kill.direct"));
	/** The deaths' time a tick (ms), across every strike; at least one death a call whatever it costs. */
	static final long BUDGET_NS = Long.getLong("orbital.kill.ms", 4L) * 1_000_000L;
	/** A line for every kill (else only for one whose deaths took over 20 ms in its tick). */
	static final boolean LOG = Boolean.getBoolean("orbital.kill.log");
	/** The longest a villager waits for its points of interest to be read (ticks). */
	static final int POI_WAIT = 100;

	private static final List<MemoryModuleType<GlobalPos>> POI_MEMORIES = List.of(MemoryModuleType.HOME, MemoryModuleType.JOB_SITE,
			MemoryModuleType.POTENTIAL_JOB_SITE, MemoryModuleType.MEETING_POINT);

	private record Victim(Entity e, ServerLevel level, int since, List<CompletableFuture<?>> poi) {
	}

	private static final ArrayDeque<Victim> QUEUE = new ArrayDeque<>();
	private static final List<Victim> WAITING = new ArrayList<>();
	private static int tick;
	private static long spentNs;
	/** For the log and the tests: kills run here, entities killed, villagers that waited, deaths' worst tick (ns). */
	private static long kills, killed, waited, worstTickNs, tickNs;

	/**
	 * Runs {@code cmd} (a strike's command as ServerRules made it) if it is a kill this can run: true if it did (the command is not to
	 * be run), false to run it as a command.
	 */
	public static boolean run(CommandSourceStack src, String cmd) {
		if (!ON) {
			return false;
		}
		int r = cmd.lastIndexOf(" run ");
		String last = r >= 0 ? cmd.substring(r + 5) : cmd;
		if (!last.startsWith("kill @e")) {
			return false;
		}
		long t0 = System.nanoTime();
		dev.orbital.debris.Debris.Exec e = dev.orbital.debris.Debris.Exec.resolveKill(src, cmd);
		if (e == null) {
			return false;
		}
		List<? extends Entity> found;
		try {
			StringReader reader = new StringReader(e.rest.trim());
			EntitySelector sel = EntityArgument.entities().parse(reader, e.src);
			reader.skipWhitespace();
			if (reader.canRead()) {
				return false;
			}
			found = sel.findEntities(e.src);
		} catch (CommandSyntaxException | RuntimeException ex) {
			return false;
		}
		ServerLevel level = e.src.getLevel();
		// (what is not alive first: an item, an orb, a falling block go at once (a removal), so a thrown block the kill takes never
		// lands a tick later; the mobs' deaths, the costly part, after them)
		for (Entity v : found) {
			if (!(v instanceof net.minecraft.world.entity.LivingEntity)) {
				QUEUE.add(new Victim(v, level, tick, null));
			}
		}
		for (Entity v : found) {
			if (v instanceof net.minecraft.world.entity.LivingEntity) {
				QUEUE.add(new Victim(v, level, tick, null));
			}
		}
		kills++;
		long f = System.nanoTime() - t0;
		long k0 = killed, w0 = waited;
		long d0 = System.nanoTime();
		drain();
		long d = System.nanoTime() - d0;
		if (LOG || d > 20_000_000L) {
			dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: a strike's kill found {} in {} ms; {} died in {} ms, {} left for the next ticks, {} villagers waiting for their places to be read: {}",
					found.size(), f / 1_000_000.0, killed - k0, d / 1_000_000.0, QUEUE.size(), waited - w0,
					cmd.length() > 160 ? cmd.substring(0, 160) + "..." : cmd);
		}
		return true;
	}

	/** Every server tick, before the strikes play (Strike.tickAll): the villagers whose places are read, then the deaths left. */
	public static void tick() {
		if (tickNs > worstTickNs) {
			worstTickNs = tickNs;
		}
		tick++;
		spentNs = 0;
		tickNs = 0;
		if (QUEUE.isEmpty() && WAITING.isEmpty()) {
			return;
		}
		for (Iterator<Victim> it = WAITING.iterator(); it.hasNext();) {
			Victim v = it.next();
			if (tick - v.since >= POI_WAIT || v.poi.stream().allMatch(CompletableFuture::isDone)) {
				it.remove();
				QUEUE.addFirst(new Victim(v.e, v.level, v.since, List.of()));
			}
		}
		drain();
	}

	/** Deaths under this tick's budget (at least one a call). */
	private static void drain() {
		long t0 = System.nanoTime();
		int n = 0;
		while (!QUEUE.isEmpty()) {
			// (a removal, not a death, is never held back: its entity would go on as it was, a thrown block landing)
			if (n > 0 && QUEUE.peek().e instanceof net.minecraft.world.entity.LivingEntity && spentNs + (System.nanoTime() - t0) > BUDGET_NS) {
				break;
			}
			Victim v = QUEUE.poll();
			Entity e = v.e;
			if (e.isRemoved() || e.level() != v.level) {
				continue;
			}
			if (v.poi == null && e instanceof Villager villager) {
				List<CompletableFuture<?>> poi = unread(villager);
				if (!poi.isEmpty()) {
					WAITING.add(new Victim(e, v.level, tick, poi));
					waited++;
					continue;
				}
			}
			try {
				e.kill(v.level);
				killed++;
			} catch (RuntimeException ex) {
				OrbitalMod.LOGGER.warn("orbital: a strike's kill of {} failed", e, ex);
			}
			n++;
		}
		long took = System.nanoTime() - t0;
		spentNs += took;
		tickNs += took;
	}

	/** The reads of the villager's places' chunks not in memory yet (asked now; none if every one is in). */
	private static List<CompletableFuture<?>> unread(Villager v) {
		MinecraftServer server = v.level().getServer();
		List<CompletableFuture<?>> out = List.of();
		if (server == null) {
			return out;
		}
		for (MemoryModuleType<GlobalPos> m : POI_MEMORIES) {
			GlobalPos g = v.getBrain().getMemory(m).orElse(null);
			if (g == null) {
				continue;
			}
			ServerLevel l = server.getLevel(g.dimension());
			if (l == null) {
				continue;
			}
			CompletableFuture<?> f = l.getPoiManager().prefetch(ChunkPos.containing(g.pos()));
			if (!f.isDone()) {
				if (out.isEmpty()) {
					out = new ArrayList<>();
				}
				out.add(f);
			}
		}
		return out;
	}

	/** Whether deaths are still to come (the tests). */
	public static int pending() {
		return QUEUE.size() + WAITING.size();
	}

	/** One line of what the kills did this run, or null if none ran here. */
	public static String summary() {
		return kills == 0 ? null
				: String.format(java.util.Locale.ROOT, "strike kills: %d run here, %d entities killed, %d villagers waited for their places to be read, the deaths' longest tick %.1f ms",
						kills, killed, waited, Math.max(worstTickNs, tickNs) / 1e6);
	}

	/** The server is stopping: nothing carried into the next world. */
	public static void clear() {
		QUEUE.clear();
		WAITING.clear();
	}
}
