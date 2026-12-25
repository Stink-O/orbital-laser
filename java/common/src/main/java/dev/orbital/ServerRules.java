package dev.orbital;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Who may do what on a server (the port's own: Horizon is single player), and the pack rules. Every permission and rule check
 * of the mod is here, one method a check. The world's owner in single player (and the host of a world opened to LAN) may always
 * fire, dig and use every command, as before, cheats on or off; the pack rules (below) hold for them too.
 *
 * <p>The `/orbital` commands follow Create's and AE2's way: the root is open to every player, and each subcommand asks its own
 * level. A player's own choices (the laser loaded, QUALITY, the sounds, the colours, the camera, their own TERRAIN DAMAGE, the
 * wheel) are level 0, for anyone; what hands out items, fires, stops strikes, changes a player's abilities or is for developers
 * ({@code give}, {@code fire}, {@code stop}, {@code flyspeed}, {@code skip}, {@code ticks}) is level 2, ops (`mayOpCommand`). The
 * wheel needs no command: its choices and its STOP STRIKE go over the mod's own packets, so anyone may stop their own strike. Its
 * FLY SPEED row is the one exception: it changes the player's abilities as {@code /orbital flyspeed} does, so it is for ops too
 * (`mayFlySpeed`; the server tells each client whether it may, and the wheel greys the row out when not).
 *
 * <p>Set in `config/orbital-server.properties` (written with the defaults on the first start, a dedicated server's or a
 * single-player world's; read at every server start and on `/reload`). A file written by an older version keeps what it says; a
 * key it lacks takes the default.
 * <ul>
 * <li>{@code fire = everyone | ops}: who may fire, with the designator or {@code /orbital fire}. Default {@code everyone}: anyone
 * holding a designator may fire it. {@code ops}: permission level 2, the level vanilla's own world-changing commands need
 * ({@code /fill}, {@code /give}).</li>
 * <li>{@code terrain = everyone | ops | nobody}: who may fire with terrain damage on. A strike fired by someone who may not is light
 * and sound only (they are told so). Default {@code everyone}; {@code nobody}: no strike on this server changes the land.</li>
 * </ul>
 * Ops (and the console) stop everyone's strikes ({@code /orbital stop}, the wheel's STOP STRIKE); anyone else stops only their own
 * (the wheel's STOP STRIKE).
 *
 * <p><b>Pack rules</b> (the same file, for modpacks and servers): unlike {@code fire} and {@code terrain} they hold in single
 * player too, the world's owner included, so a pack can switch a laser off for everyone. The file is written in single player as
 * well (the game's own {@code config/}, as AE2 keeps its config: one file for every world, which a pack ships), and keys an older
 * file lacks are added to it with their defaults.
 * <ul>
 * <li>{@code lasers.disabled}: a comma list of laser keys (as {@code /orbital <key>} takes them) that can't be loaded or fired.
 * Default: none.</li>
 * <li>{@code terrain.lasers}: {@code all} (the default), {@code none}, or a comma list: only these lasers may change the land; any
 * other's strikes are light and sound only.</li>
 * <li>{@code strikes.max_per_player}, {@code strikes.max_total}: how many strikes may play at once (from the fire to the end of
 * the strike's own clock; the land it leaves still going in does not count), per player and on the whole server. 0: no cap.
 * Defaults 3 and 8.</li>
 * <li>{@code strikes.max_weight}: [server at scale] how much land the strikes on may hold loaded together, in chunks ({@code auto},
 * a number, or 0: no cap). Each laser's weight is the chunks its plan force-loads (LaserSpec.weight: the Plasma 100, the Nuke 1,220,
 * the Planet Killer 1,930, the Supervolcano 6,280; none with terrain damage off); a strike counts what it was planned to hold until
 * it lets land go, then what it still holds. A strike that would take the strikes on past it is refused (on the hotbar), but one
 * fired while no strike holds land always may. {@code auto} (the default) is worked out from the server's heap (`autoWeight`).</li>
 * <li>{@code farland.always}, {@code farland.max_fields}: [farland] whether a player's FAR LAND: ALWAYS is answered (a far land made
 * round them as they join and move, on the server's worker threads; false: only under strikes, as STRIKES) and how many such fields
 * may be made at once for the whole server (0: no cap). Defaults true and 2.</li>
 * <li>{@code kill_mobs}: {@code true} (the default) or {@code false}. Strikes kill the mobs and items in their reach; with false they
 * kill no mob, only the strike's own debris (dropped items, experience orbs, falling blocks: the entity type tag
 * {@code orbitallaser:strike_debris}). Whatever it says, the entity types in the tag {@code orbitallaser:spared} (data-driven, a
 * datapack adds to it) are never killed: by default the invisible technical entities other mods and datapacks keep (markers,
 * displays, interactions).</li>
 * </ul>
 * The client is told the pack rules (PackNet) as it joins and whenever they change, for the wheel.
 */
public final class ServerRules {
	private ServerRules() {}

	public enum Who {
		OPS, EVERYONE, NOBODY
	}

	static final String FILE = "orbital-server.properties";
	/** The entity type tags of the kills (data/orbitallaser/tags/entity_type/): never killed; what a strike still clears with kill_mobs=false. */
	public static final String SPARED_TAG = "#orbitallaser:spared", DEBRIS_TAG = "#orbitallaser:strike_debris";
	static final int MAX_PER_PLAYER_DEFAULT = 3, MAX_TOTAL_DEFAULT = 8;
	/** [server at scale] strikes.max_weight: -1 for auto (from the heap), 0 no cap, else chunks. */
	static final int MAX_WEIGHT_AUTO = -1;
	static final Who FIRE_DEFAULT = Who.EVERYONE, TERRAIN_DEFAULT = Who.EVERYONE;
	private static volatile Who fire = FIRE_DEFAULT;
	private static volatile Who terrain = TERRAIN_DEFAULT;

	private static volatile java.util.Set<String> disabled = java.util.Set.of();
	/** The lasers that may change the land (null: every one). */
	private static volatile java.util.Set<String> terrainLasers;
	private static volatile int maxPerPlayer = MAX_PER_PLAYER_DEFAULT, maxTotal = MAX_TOTAL_DEFAULT;
	private static volatile int maxWeight = MAX_WEIGHT_AUTO;
	private static volatile boolean killMobs = true;
	/** [farland] farland.always and farland.max_fields. */
	private static volatile boolean farLandAlways = true;
	private static volatile int farLandMaxFields = 2;
	/** Counts every apply, so the clients are told the pack rules again when they change (PackNet). */
	private static volatile int version;

	/** The pack rules' part of the file, each key with what it means (also added to an older file that lacks them). */
	static final String[][] PACK_KEYS = {
		{"lasers.disabled", """
			# lasers.disabled: lasers that can't be loaded or fired, a comma list of their keys (empty: none). The keys:
			#   plasma, godly, blackhole, meteor, mothership, downfall, planetkiller, crystalbloom, sinkhole, payload, nuke, rod,
			#   supercell, hurricane, tsunami, fold, skybreak, carpetbomb, convergence, supervolcano, worldeater, earthquake,
			#   sixstars, colossi, unloading, orrery, naughtylist
			lasers.disabled=
			"""},
		{"terrain.lasers", """
			# terrain.lasers: which lasers may change the land: all (the default), none, or a comma list of keys, e.g. plasma,godly
			#   (any other laser's strikes are light and sound only)
			terrain.lasers=all
			"""},
		{"strikes.max_per_player", """
			# strikes.max_per_player: how many strikes one player may have playing at once (0: no cap)
			strikes.max_per_player=3
			"""},
		{"strikes.max_total", """
			# strikes.max_total: how many strikes may play at once in the whole world or server (0: no cap)
			strikes.max_total=8
			"""},
		{"strikes.max_weight", """
			# strikes.max_weight: how much land the strikes on may hold loaded together, in chunks (a big server's memory goes on
			#   it): auto (the default: from the server's memory, about 2,000 chunks for each GB over the first), a number, or 0 for
			#   no cap. A laser's weight with terrain damage on: Plasma 100, Nuke 1220, Planet Killer 1930, Supervolcano 6280
			#   (none with it off). A strike past it is refused (said on the hotbar); one fired while no strike holds land always may.
			strikes.max_weight=auto
			"""},
		{"farland.always", """
			# farland.always: true (the default) or false. A player whose FAR LAND setting is ALWAYS has a coarse land made for them
			#   past their render distance, round where they stand and again as they move; each field takes seconds of the world
			#   generator's time on the server's worker threads. false: none of those asks is answered (their far land then shows
			#   only under strikes, as FAR LAND: STRIKES does). Strikes' own far land is not affected.
			farland.always=true
			"""},
		{"farland.max_fields", """
			# farland.max_fields: how many far land fields may be made at once for players who follow (ALWAYS); an ask past it is
			#   refused and the player's game tries again a minute on. A field two players share counts once. 0: no cap. Default 2.
			farland.max_fields=2
			"""},
		{"kill_mobs", """
			# kill_mobs: true (the default): strikes kill the mobs and dropped items in their reach. false: they kill no mob, only
			#   dropped items, experience orbs and falling blocks (entity type tag orbitallaser:strike_debris).
			#   Never killed either way: the entity type tag orbitallaser:spared (a datapack can add to it; by default markers,
			#   block/item/text displays and interactions).
			kill_mobs=true
			"""}};

	static final String PACK_HEAD = """

			# ---- Pack rules: these hold in single player too, for every player, the world's owner included ----
			""";

	/** The file written when there is none: the defaults, with what each key means. */
	static final String DEFAULT_FILE = """
			# Orbital Laser: server and modpack settings. Strikes are destructive and permanent. Read again on /reload.
			# fire and terrain are for servers: the owner of a single-player world, and the host of one opened to LAN, may always
			# fire and dig. The pack rules below hold for everyone.
			# /orbital give, fire, stop, flyspeed, skip and ticks are for ops (permission level 2) whatever this file says;
			# every other /orbital command (a player's own choices) and the laser wheel (R) are for everyone.
			#
			# fire: who may fire strikes with the Orbital Override (or /orbital fire):
			#   everyone (the default: anyone holding an Orbital Override) or ops (permission level 2)
			fire=everyone
			# terrain: whose strikes may change the land (anyone else's strikes are light and sound only):
			#   everyone (the default), ops, or nobody
			terrain=everyone
			""" + PACK_HEAD + packKeys(null);

	/** The pack keys' lines, those `props` lacks (every one when null). */
	static String packKeys(Properties props) {
		StringBuilder b = new StringBuilder();
		for (String[] k : PACK_KEYS) {
			if (props == null || props.getProperty(k[0]) == null) {
				b.append(k[1]);
			}
		}
		return b.toString();
	}

	/**
	 * Read the rules: called as the server starts (and on `/reload`), a dedicated server's or a single-player world's. The file is
	 * written with its defaults when there is none, and the pack keys an older file lacks are added to its end with theirs.
	 */
	public static void load() {
		Path p = dev.orbital.platform.Services.PLATFORM.configDir().resolve(FILE);
		Properties props = new Properties();
		if (Files.isRegularFile(p)) {
			boolean read = false;
			try (Reader r = Files.newBufferedReader(p)) {
				props.load(r);
				read = true;
			} catch (IOException | IllegalArgumentException ex) {
				OrbitalMod.LOGGER.warn("orbital: could not read {}: the defaults are used", p, ex);
			}
			String missing = read ? packKeys(props) : "";
			if (!missing.isEmpty()) {
				try {
					Files.writeString(p, PACK_HEAD + missing, java.nio.file.StandardOpenOption.APPEND);
				} catch (IOException ex) {
					OrbitalMod.LOGGER.warn("orbital: could not add the pack rules to {}", p, ex);
				}
			}
		} else {
			try {
				Files.createDirectories(p.getParent());
				try (Writer w = Files.newBufferedWriter(p)) {
					w.write(DEFAULT_FILE);
				}
			} catch (IOException ex) {
				OrbitalMod.LOGGER.warn("orbital: could not write {} with the defaults", p, ex);
			}
		}
		apply(props);
		dev.orbital.Log.detail(OrbitalMod.LOGGER, "orbital: rules from {}: firing for {}, terrain damage for {} (on a server); lasers off: {}; land from {}; "
				+ "strikes at once {} a player, {} in all, their land {} chunks; mobs killed {}", p, name(fire), name(terrain), disabled.isEmpty() ? "none" : String.join(",", disabled),
				terrainLasers == null ? "all" : terrainLasers.isEmpty() ? "none" : String.join(",", terrainLasers), cap(maxPerPlayer), cap(maxTotal),
				maxWeight == MAX_WEIGHT_AUTO ? "auto (" + maxWeight() + ")" : cap(maxWeight), killMobs);
	}

	private static String cap(int n) {
		return n <= 0 ? "any" : String.valueOf(n);
	}

	/** Takes the rules from `props` (a key it lacks: the default). */
	static void apply(Properties props) {
		fire = parse("fire", props.getProperty("fire"), FIRE_DEFAULT, false);
		terrain = parse("terrain", props.getProperty("terrain"), TERRAIN_DEFAULT, true);
		disabled = lasers("lasers.disabled", props.getProperty("lasers.disabled", ""));
		String tl = props.getProperty("terrain.lasers", "all").trim().toLowerCase(Locale.ROOT);
		terrainLasers = tl.equals("all") || tl.equals("*") ? null : tl.equals("none") ? java.util.Set.of() : lasers("terrain.lasers", tl);
		maxPerPlayer = count("strikes.max_per_player", props.getProperty("strikes.max_per_player"), MAX_PER_PLAYER_DEFAULT);
		maxTotal = count("strikes.max_total", props.getProperty("strikes.max_total"), MAX_TOTAL_DEFAULT);
		String mw = props.getProperty("strikes.max_weight", "auto").trim().toLowerCase(Locale.ROOT);
		maxWeight = mw.equals("auto") || mw.isEmpty() ? MAX_WEIGHT_AUTO : count("strikes.max_weight", mw, MAX_WEIGHT_AUTO);
		String km = props.getProperty("kill_mobs", "true").trim().toLowerCase(Locale.ROOT);
		killMobs = switch (km) {
			case "false", "off", "no" -> false;
			case "true", "on", "yes" -> true;
			default -> {
				OrbitalMod.LOGGER.warn("orbital: {}: kill_mobs='{}' is not true or false: true is used", FILE, km);
				yield true;
			}
		};
		String fa = props.getProperty("farland.always", "true").trim().toLowerCase(Locale.ROOT);
		farLandAlways = switch (fa) {
			case "false", "off", "no" -> false;
			case "true", "on", "yes" -> true;
			default -> {
				OrbitalMod.LOGGER.warn("orbital: {}: farland.always='{}' is not true or false: true is used", FILE, fa);
				yield true;
			}
		};
		farLandMaxFields = count("farland.max_fields", props.getProperty("farland.max_fields"), 2);
		version++;
	}

	/** A comma list of laser keys, in its order; one that is no laser's is left out (and said so). */
	private static java.util.Set<String> lasers(String key, String v) {
		java.util.Set<String> out = new java.util.LinkedHashSet<>();
		for (String k : v.split(",")) {
			String t = k.trim().toLowerCase(Locale.ROOT);
			if (t.isEmpty()) {
				continue;
			}
			if (Laser.byKey(t) == null) {
				OrbitalMod.LOGGER.warn("orbital: {}: {} names '{}', which is no laser's key: left out", FILE, key, t);
				continue;
			}
			out.add(t);
		}
		return java.util.Collections.unmodifiableSet(out);
	}

	private static int count(String key, String v, int def) {
		if (v == null || v.isBlank()) {
			return def;
		}
		try {
			return Math.max(0, Integer.parseInt(v.trim()));
		} catch (NumberFormatException ex) {
			OrbitalMod.LOGGER.warn("orbital: {}: {}='{}' is not a whole number: {} is used", FILE, key, v, def);
			return def;
		}
	}

	static Who fire() {
		return fire;
	}

	static Who terrain() {
		return terrain;
	}

	private static Who parse(String key, String v, Who def, boolean nobody) {
		if (v == null) {
			return def;
		}
		return switch (v.trim().toLowerCase(Locale.ROOT)) {
			case "ops", "op", "operators" -> Who.OPS;
			case "everyone", "all", "anyone" -> Who.EVERYONE;
			case "nobody", "none", "off" -> nobody ? Who.NOBODY : def;
			default -> {
				OrbitalMod.LOGGER.warn("orbital: {}: {}='{}' is not one of ops, everyone{}: {} is used", FILE, key, v, nobody ? ", nobody" : "", name(def));
				yield def;
			}
		};
	}

	private static String name(Who w) {
		return switch (w) {
			case OPS -> "ops";
			case EVERYONE -> "everyone";
			case NOBODY -> "nobody";
		};
	}

	/** The single-player world's owner (also the host of a world opened to LAN): every rule waived, as before. */
	static boolean owner(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		return server != null && !server.isDedicatedServer() && server.isSingleplayerOwner(p.nameAndId());
	}

	/** An operator: permission level 2 (gamemasters), what vanilla's /fill and /give need. */
	public static boolean op(ServerPlayer p) {
		return owner(p) || Commands.LEVEL_GAMEMASTERS.check(p.permissions());
	}

	private static boolean allowed(ServerPlayer p, Who who) {
		return switch (who) {
			case EVERYONE -> true;
			case OPS -> op(p);
			case NOBODY -> owner(p);
		};
	}

	/** Whether `p` may fire (the designator, `/orbital fire`). */
	public static boolean mayFire(ServerPlayer p) {
		return allowed(p, fire);
	}

	/** Whether a strike `p` fires may change the land (their own TERRAIN DAMAGE still decides whether it does). */
	public static boolean mayDamage(ServerPlayer p) {
		return allowed(p, terrain);
	}

	/**
	 * The `/orbital` subcommands for ops (permission level 2): `give`, `fire`, `stop`, `flyspeed`, `skip`, `ticks`. Also the console (a
	 * server's own, RCON, a command block: level 2 or more) and the single-player owner, cheats on or off. Every other subcommand is
	 * level 0, for anyone (Create's and AE2's way).
	 */
	public static boolean mayOpCommand(CommandSourceStack src) {
		if (Commands.LEVEL_GAMEMASTERS.check(src.permissions())) {
			return true;
		}
		ServerPlayer p = src.getPlayer();
		return p != null && owner(p);
	}

	/**
	 * Whether `p` may set their own flying speed with the wheel's FLY SPEED row (SettingsNet.SetFly): the same rule as
	 * `/orbital flyspeed` (mayOpCommand), as it changes a player's abilities. The single-player owner and the LAN host may.
	 */
	public static boolean mayFlySpeed(ServerPlayer p) {
		return op(p);
	}

	/**
	 * Whether a stop (`/orbital stop`, the wheel's STOP STRIKE) from `p` ends every strike on the server: an op's or the console's
	 * (`p` null). Anyone else's ends only their own strikes, which anyone may.
	 */
	public static boolean mayStopAll(ServerPlayer p) {
		return p == null || op(p);
	}

	// ---- the pack rules (they hold in single player too, the world's owner included) ----

	/** Whether the pack rules switch `laser` off (lasers.disabled): it can't be loaded or fired. */
	public static boolean laserDisabled(String laser) {
		return disabled.contains(laser);
	}

	/** The lasers switched off (lasers.disabled), in the file's order. */
	public static java.util.Set<String> disabledLasers() {
		return disabled;
	}

	/** Whether strikes of `laser` may change the land (terrain.lasers); any other laser's are light and sound only. */
	public static boolean terrainLaser(String laser) {
		java.util.Set<String> t = terrainLasers;
		return t == null || t.contains(laser);
	}

	/** The lasers that may change the land (terrain.lasers), or null for every one. */
	public static java.util.Set<String> terrainLasers() {
		return terrainLasers;
	}

	public static int maxPerPlayer() {
		return maxPerPlayer;
	}

	public static int maxTotal() {
		return maxTotal;
	}

	/** [farland] Whether a player's FAR LAND: ALWAYS is answered (farland.always). */
	public static boolean farLandAlways() {
		return farLandAlways;
	}

	/** [farland] The most fields made at once for followers (farland.max_fields; 0: no cap). */
	public static int farLandMaxFields() {
		return farLandMaxFields;
	}

	/** Whether strikes kill mobs (kill_mobs). */
	public static boolean killMobs() {
		return killMobs;
	}

	/** Counts the times the rules were read, so a change is sent to the clients (PackNet). */
	static int version() {
		return version;
	}

	/**
	 * Whether `p` may start another strike of their loaded laser now (strikes.max_per_player, strikes.max_total, [server at scale]
	 * strikes.max_weight): null, or what to tell them.
	 */
	public static String capRefusal(ServerPlayer p) {
		Settings.Player s = Settings.of(p.getUUID());
		// (the land it would hold: none if it will be light and sound only, as fireNow decides)
		boolean terrain = s.terrain && mayDamage(p) && terrainLaser(s.laser);
		return capRefusal(Strike.playingOf(p.getUUID()), Strike.playing(), Strike.weightInUse(), Strike.weightOf(s.laser, terrain));
	}

	/** capRefusal for `mine` of the player's own strikes playing and `all` in the world. */
	static String capRefusal(int mine, int all) {
		return capRefusal(mine, all, 0, 0);
	}

	/** capRefusal, and the land: `held` chunks the strikes on hold (or were planned to), `weight` the new strike's. */
	static String capRefusal(int mine, int all, int held, int weight) {
		if (maxPerPlayer > 0 && mine >= maxPerPlayer) {
			return "Strike limit reached: " + mine + " of yours still playing";
		}
		if (maxTotal > 0 && all >= maxTotal) {
			return "Strike limit reached: " + all + " strikes still playing";
		}
		int cap = maxWeight();
		if (cap > 0 && held > 0 && weight > 0 && held + weight > cap) {
			return "Strike limit reached: the strikes on hold " + held + " chunks of land, and this one needs " + weight + " (at most " + cap + ")";
		}
		return null;
	}

	/** strikes.max_weight as it holds now (chunks; 0: no cap), auto worked out from this JVM's heap. */
	public static int maxWeight() {
		int w = maxWeight;
		return w == MAX_WEIGHT_AUTO ? autoWeight(Runtime.getRuntime().maxMemory()) : w;
	}

	/**
	 * strikes.max_weight's auto: AUTO_PER_GB chunks for each GB of heap over the first (which the game itself takes), at least
	 * AUTO_LEAST. A 2 GB server: 2,000 (a Supervolcano, 6,280, still fires alone; nothing beside it); 4 GB: 6,000; 8 GB: 14,000.
	 */
	static int autoWeight(long heapBytes) {
		double gb = heapBytes / (double) (1L << 30);
		return (int) Math.max(AUTO_LEAST, Math.round((gb - 1.0) * AUTO_PER_GB / 100.0) * 100);
	}

	static final int AUTO_PER_GB = 2000, AUTO_LEAST = 1000;

	/**
	 * A strike's command as the kill rules want it run (Strike.run): a {@code kill} or {@code damage} whose selector takes every
	 * entity but players ({@code @e[type=!minecraft:player,...]}) spares the entity types tagged {@code orbitallaser:spared}, and
	 * with kill_mobs false takes only the strike's debris ({@code orbitallaser:strike_debris}: items, experience orbs, falling
	 * blocks; one that left falling blocks out still does). Every other command is returned as it is. The plans themselves are not
	 * changed (their parity with the Rust's is checked command by command).
	 */
	public static String strikeCommand(String cmd) {
		return strikeCommand(cmd, killMobs);
	}

	static final String EVERY_BUT_PLAYERS = "@e[type=!minecraft:player";

	/** strikeCommand with kill_mobs as given (the tests). */
	public static String strikeCommand(String cmd, boolean killMobs) {
		int at = cmd.indexOf(EVERY_BUT_PLAYERS);
		if (at < 0) {
			return cmd;
		}
		int r = cmd.lastIndexOf(" run ");
		String run = r >= 0 ? cmd.substring(r + 5) : cmd;
		if (!run.startsWith("kill ") && !run.startsWith("damage ")) {
			return cmd;
		}
		String with = killMobs ? EVERY_BUT_PLAYERS + ",type=!" + SPARED_TAG : "@e[type=" + DEBRIS_TAG + ",type=!" + SPARED_TAG;
		return cmd.replace(EVERY_BUT_PLAYERS, with);
	}
}
