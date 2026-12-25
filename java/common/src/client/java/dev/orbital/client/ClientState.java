package dev.orbital.client;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/**
 * What the wheel and the commands last chose, remembered between sessions in config/orbital.txt (key=value lines, as the Horizon
 * version keeps its settings). Kept by the player's own client, as Horizon keeps them per game: the same choices in every world and
 * server. A joined world is told them (OrbitalClient's JOIN, wheel/WheelNet), and a command that changes one tells this client
 * (SettingsNet.Apply, `apply`), which saves it.
 */
public final class ClientState {
	/** The loaded laser's key (Plasma until the player picks another). Kept. */
	public static String laser = "plasma";
	/** TERRAIN DAMAGE, off until the player turns it on. Kept. */
	public static boolean terrain = true;
	/** BLAST SOUND: true where the player picked the ALT blast, the Payload's and the Nuke's each (`/orbital payloadsound`, `nukesound`). Kept. */
	public static boolean payloadAlt = false;
	public static boolean nukeAlt = false;
	/**
	 * QUALITY: false FAST (the Payload's, the Nuke's and the Rod's smoke drawn at half size, the default), true FULL (and
	 * `qualityLite`, PERFORMANCE: FAST's passes, the World Eater at its lightest). Kept
	 * between sessions. INTERFACE (fixed): the wheel agent persists and sets it; the renderer agent reads it.
	 */
	public static boolean qualityFull = false;
	/** QUALITY PERFORMANCE (never with qualityFull): FAST's passes, and the World Eater's drawn at its lightest (params[15] 0). Kept with QUALITY. */
	public static boolean qualityLite = false;
	/** `/orbital shadow off|on` (not kept): false hides the Payload's and the Nuke's cloud shadows. The renderer reads it. */
	public static boolean shadow = true;
	/**
	 * [lite] The passes whose look-similar lighter version is drawn at QUALITY FAST (`/orbital lite LASER on|off`, not kept; off by
	 * default; `-Dorbital.lite=crystalbloom,...` (laser keys, or `all`) turns them on at the start, for measuring):
	 * client/fx/Looks.LITE_FILES. Pass names (the Supervolcano's is `volcano`).
	 */
	public static final java.util.Set<String> lite = new java.util.HashSet<>(StrikePasses.liteDefaults());
	/**
	 * [farfog] FAR FOG (`/orbital farfog on|off|auto`, kept; auto by default): the strike passes' fog (view_params.z, how far
	 * Horizon's land is drawn, which the World Eater's and the Earthquake's passes fog by) taken from how far off the strike's own
	 * ground lies instead of from the render distance, so a strike past the render distance reads clearly rather than sitting in a
	 * wall of the game's fog. On by default, with or without Distant Horizons (the owner, 2026-12-03); `auto` (an older config's value) now means on. StrikeFrame's landReach.
	 */
	public static String farFog = "on";

	/** Whether FAR FOG is on now: anything but `off`. */
	public static boolean farFogOn() {
		return !farFog.equals("off");
	}

	/** `/orbital dhdepth on|off` (not kept): Distant Horizons' far terrain folded into the strike passes' depth (StrikeDepth.mergeDh). */
	public static boolean dhDepth = true;
	/**
	 * The Rod from God's impact frames (`/orbital impactframes`): on or off, and which look (rod.wgsl's RD_IF_STYLE: 0 Black Flash,
	 * 1 Kanada, 2 cinematic). Kept between sessions.
	 */
	public static boolean impact = true;
	public static int impactStyle = 1;
	private static final String[] IMPACT_STYLES = {"blackflash", "kanada", "cinematic"};

	/** What the Rod's pass reads in params[15] besides the shadow bit: 2 if its impact frames are off, else 4 times one more than the look picked (lib.rs's flags_of). */
	public static float impactFlags() {
		return impact ? 4.0f * (1 + impactStyle) : 2.0f;
	}

	/**
	 * The wheel's class last shown (0 BEAMS to 4 EARTH; the wheel opens on the loaded laser's class, as Horizon's), the flying
	 * speed (times vanilla's), the ship's choices and whether the loaded laser's mark shows over the hotbar (`hud`: the wheel's
	 * HUD PANEL, `/orbital hud`), kept between sessions.
	 */
	public static int page = 0;
	public static float fly = 1f;
	/**
	 * Whether this world's server lets the player set their flying speed with the wheel (SettingsNet's `flyspeedok`: on a server,
	 * ops only, as /orbital flyspeed). Not kept: true again as each world is joined, until the server says otherwise.
	 */
	public static boolean flyOk = true;
	public static int approach = 0, arrival = 0, colour = 0;
	public static boolean hud = true;
	/** The strikes' messages on the action bar (`/orbital messages`). */
	public static boolean messages = true;
	/** KNOCKBACK (`/orbital knockback`): the Nuke's and the Rod's push, the Hurricane's and the Tsunami's carry, the World Eater's swallow. */
	public static boolean knock = true;
	/** DEBRIS (`/orbital debris instanced|entities`, kept): the blocks strikes throw flown and drawn as instances (client/debris). Off by default. */
	public static boolean debrisInstanced = false;
	/** FOLLOW (`/orbital follow`): the camera chasing the Nuke's or the Payload's bomb down (FollowCam), and its orbit's distance. */
	public static boolean follow = false;
	public static double followDistance = dev.orbital.Settings.FOLLOW_DISTANCE;
	/** LOCK SEED: the seed held (-1: a fresh one each strike), and the last strike's (-1: none fired yet this session). */
	public static int seedLock = -1;
	public static int lastSeed = -1;
	/** The Fold's crease pattern (0 umbrella, 1 waterbomb, 2 diagonal), the carry's view (turn or still), the World Eater's take. */
	public static int foldPattern = 0;
	public static boolean carryTurn = true;
	public static boolean weScripted = false;
	/** The Orrery's sky sound (`/orbital skysound on|off`, kept): the sky's own sound under its strike. On unless set. */
	public static boolean skySound = true;
	/** SEASONAL EVENTS (`/orbital seasonal on|off`): the seasonal lasers on the wheel any day, not only on their days (Seasonal). Kept. */
	public static boolean seasonal = false;
	/**
	 * The port's own: this PC as last tested (client/PcCheck, uplink/PcFit): the card's name it was tested on (a new card is
	 * tested again), its time a pixel (ns; NaN: not measured) or, where the test could not run, its speed guessed from its
	 * name against the reference's (NaN: none). Kept.
	 */
	public static String pcGpu = "";
	public static double pcNsPerPixel = Double.NaN;
	public static float pcSpeedGuess = Float.NaN;
	/** Whether the player has ever chosen QUALITY themselves (the first test may set it only while they have not). Kept. */
	public static boolean qualityTouched = false;
	/**
	 * [warn] The lasers whose slow-PC warning card the player turned off (DON'T ASK AGAIN FOR THIS LASER on the card; the
	 * settings page's ASK AGAIN brings every one back). Kept, as `nowarn=key,key`. (SHOW ALL LASERS is gone: nothing is locked.)
	 */
	public static java.util.Set<String> noWarn = java.util.Set.of();

	/** [warn] Laser `key`'s warning card off (`off`) or back, kept at once. */
	public static void noWarn(String key, boolean off) {
		java.util.TreeSet<String> s = new java.util.TreeSet<>(noWarn);
		if (off ? s.add(key) : s.remove(key)) {
			noWarn = java.util.Collections.unmodifiableSet(s);
			save();
		}
	}

	/** [warn] Every laser's warning card back (ASK AGAIN), kept at once. */
	public static void noWarnClear() {
		noWarn = java.util.Set.of();
		save();
	}
	private ClientState() {}

	/** Where the kept settings live: `orbital.txt` in the game's config folder. */
	private static Path file() {
		return dev.orbital.platform.Services.PLATFORM.configDir().resolve("orbital.txt");
	}

	/** When the strike announced last is taken to be over (System.currentTimeMillis; 0 for none): the wheel's STOP STRIKE. */
	public static long strikeUntil = 0L;
	/**
	 * [forceload] Until when a fire of this player's is taken to be on its way (System.currentTimeMillis; 0 for none): from the
	 * Designator's charge running full on this client, until the server announces the strike (strikeUntil then), says why not, or
	 * this runs out. On a server that is behind the announcement comes seconds late (a tester's Mac: "there wasn't a stop button so
	 * he had to sit through it"); the wheel's STOP STRIKE shows from the charge.
	 */
	public static long strikePendingUntil = 0L;
	/** How long a fire is taken to be on its way after the charge, if the server says nothing (ms; held while the button is). */
	public static final long PENDING_MS = 30_000L;

	public static boolean strikeOn() {
		long now = System.currentTimeMillis();
		return now < strikeUntil || now < strikePendingUntil;
	}

	/** [forceload] No strike of this player's on or on its way (STOP pressed, the server's StopFx). */
	public static void clearStrike() {
		strikeUntil = 0L;
		strikePendingUntil = 0L;
	}

	/** Loads what is kept (every setting the Rust keeps, as key=value lines; and the wheel's page and the LOD tip's count). */
	public static void load() {
		dev.orbital.client.wheel.WheelNet.register(); // (a joined world gets the kept flying speed and choices)
		List<String> lines;
		try {
			lines = Files.readAllLines(file());
		} catch (NoSuchFileException firstStart) {
			return; // (nothing kept yet: the defaults above)
		} catch (IOException e) {
			dev.orbital.OrbitalMod.LOGGER.warn("Orbital Laser: could not read {}, using the default settings: {}", file(), e.toString());
			return;
		}
		String touchedLine = null; // (the file's qualitytouched= line, or null: a file from before the PC test)
		for (String line : lines) {
			int eq = line.indexOf('=');
			if (eq < 0) {
				if (line.startsWith("laser:")) {
					laser = line.substring(6).trim(); // (the older file's form)
				}
				continue;
			}
			String k = line.substring(0, eq), v = line.substring(eq + 1).trim();
			switch (k) {
				case "laser" -> laser = v;
				case "terrain" -> terrain = !v.equals("0");
				case "payloadsound" -> payloadAlt = v.equals("alt");
				case "nukesound" -> nukeAlt = v.equals("alt");
				case "quality" -> {
					qualityFull = v.equals("full");
					qualityLite = v.equals("performance");
				}
				case "qualitytouched" -> touchedLine = v;
				case "nowarn" -> noWarn = java.util.Collections.unmodifiableSet(new java.util.TreeSet<>(java.util.Arrays.stream(v.split(",")).map(String::trim).filter(t -> !t.isEmpty()).toList())); // [warn]
				case "override" -> {
					// (the old SPARK GAP / REMOTE choice, gone 2026-12-06: the Override is always the spark gap; read and dropped)
				}
				case "pcgpu" -> pcGpu = v;
				case "pcns" -> pcNsPerPixel = parseF(v, Double.NaN);
				case "pcguess" -> pcSpeedGuess = (float) parseF(v, Double.NaN);
				case "impactframes" -> setImpact(v);
				case "page" -> page = parse(v, 0, 0, 99);
				case "flyspeed" -> fly = (float) Math.max(0.01, Math.min(1000, parseF(v)));
				case "approach" -> approach = parse(v, 0, 0, 4);
				case "arrival" -> arrival = parse(v, 0, 0, 2);
				case "colour" -> colour = parse(v, 0, 0, 5);
				case "hud" -> hud = !v.equals("0");
				case "messages" -> messages = !v.equals("0");
				case "knockback" -> knock = !v.equals("off");
				case "debris" -> debrisInstanced = v.equals("instanced");
				case "follow" -> follow = v.equals("on");
				case "followdistance" -> followDistance = distance(v);
				case "seed" -> seedLock = seed(v);
				case "foldpattern" -> foldPattern = parse(v, 0, 0, 2);
				case "carryview" -> carryTurn = !v.equals("still");
				case "worldeater" -> weScripted = v.equals("scripted");
				case "plasmaversion" -> dev.orbital.plasma.PsTable.version = dev.orbital.plasma.PsTable.versionOf(v);
				case "plasmafollow" -> dev.orbital.plasma.PsTable.steer = !v.equals("off");
				// (Horizon's earlier takes of the sky's sound, skysound=v1 to v4, are the sound: on; only an explicit off turns it off)
				case "skysound" -> skySound = !v.equals("off");
				case "farfog" -> farFog = farFogMode(v);
				case "seasonal" -> seasonal = v.equals("on");
				case "foldearly" -> {
					// [auto] FOLD SMOOTHING (-Dorbital.fold.native.early wins, for testing)
					if (!dev.orbital.client.warp.FoldAuto.PROP) {
						dev.orbital.client.warp.FoldAuto.mode = dev.orbital.client.warp.FoldAuto.parse(v);
					}
				}
				case "farland" -> {
					if (!dev.orbital.client.farland.FarLand.PROP) {
						dev.orbital.client.farland.FarLand.mode = dev.orbital.client.farland.FarLand.parse(v);
					}
				}
				case "lodtip" -> {
					// (how often the old chat tip about a far-terrain mod had shown: the wheel's plate says it now)
				}
				default -> {
				}
			}
		}
		// (QUALITY is never changed by itself: a file without the line, from before the PC test, keeps what it says, FAST as much as any;
		// only a fresh install, no file or one saying qualitytouched=0 with no test kept, gets the first test's pick: PcCheck.done)
		qualityTouched = dev.orbital.uplink.PcFit.qualityChosen(touchedLine);
		boolean testKept = !pcGpu.isEmpty() || !Double.isNaN(pcNsPerPixel) || !Float.isNaN(pcSpeedGuess);
		if (dev.orbital.uplink.PcFit.oldFirstPickToFull(qualityFull, touchedLine, testKept)) {
			// (the first test of the 2026-12-07 build raised FAST to FULL by itself: back to the FAST it held)
			qualityFull = false;
			qualityLite = false;
			dev.orbital.OrbitalMod.LOGGER.info("Orbital Laser: QUALITY back to FAST: an earlier build's PC test had set it to FULL by itself");
			save(); // (kept at once: said once, not at every start)
		}
	}

	/** `on`, `off` or a look's name (which also turns them on), as /orbital impactframes and the kept file say it. */
	private static void setImpact(String v) {
		for (int i = 0; i < IMPACT_STYLES.length; i++) {
			if (IMPACT_STYLES[i].equals(v)) {
				impactStyle = i;
				impact = true;
				return;
			}
		}
		impact = !v.equals("off");
	}

	private static int parse(String v, int dflt, int lo, int hi) {
		try {
			return Math.max(lo, Math.min(hi, Integer.parseInt(v)));
		} catch (NumberFormatException e) {
			return dflt;
		}
	}

	/** A seed as kept or sent ("random", or a number in range): -1 for none. */
	private static int seed(String v) {
		int n = parse(v, -1, -1, dev.orbital.Settings.SEED_MAX);
		return n < dev.orbital.Settings.SEED_MIN ? -1 : n;
	}

	private static double distance(String v) {
		double d = parseF(v, dev.orbital.Settings.FOLLOW_DISTANCE);
		return Math.max(dev.orbital.Settings.FOLLOW_MIN, Math.min(dev.orbital.Settings.FOLLOW_MAX, d));
	}

	private static double parseF(String v, double dflt) {
		try {
			double d = Double.parseDouble(v);
			return Double.isFinite(d) ? d : dflt;
		} catch (NumberFormatException e) {
			return dflt;
		}
	}

	private static double parseF(String v) {
		try {
			double d = Double.parseDouble(v);
			return Double.isFinite(d) ? d : 1.0;
		} catch (NumberFormatException e) {
			return 1.0;
		}
	}

	/**
	 * Writes every kept setting to the file. It goes to a file beside it first and is then moved over it, so a game that stops
	 * mid-write (a crash, the power) leaves the old settings whole rather than a cut-off file. A failure is logged and the game
	 * goes on: the settings stay as they are for this session.
	 */
	public static synchronized void save() {
		Path file = file();
		Path next = file.resolveSibling("orbital.txt.new");
		try {
			Files.write(next, List.of("laser=" + laser, "terrain=" + (terrain ? 1 : 0), "payloadsound=" + (payloadAlt ? "alt" : "main"),
					"nukesound=" + (nukeAlt ? "alt" : "main"), "quality=" + (qualityFull ? "full" : qualityLite ? "performance" : "fast"), "impactframes=" + (impact ? IMPACT_STYLES[impactStyle] : "off"), "page=" + page, "flyspeed=" + fly, "approach=" + approach,
					"arrival=" + arrival, "colour=" + colour, "hud=" + (hud ? 1 : 0), "messages=" + (messages ? 1 : 0),
					"knockback=" + (knock ? "on" : "off"), "follow=" + (follow ? "on" : "off"), "followdistance=" + followDistance,
					"seed=" + (seedLock >= 0 ? String.valueOf(seedLock) : "random"), "foldpattern=" + foldPattern,
					"carryview=" + (carryTurn ? "turn" : "still"), "worldeater=" + (weScripted ? "scripted" : "hunt"), "plasmaversion=" + dev.orbital.plasma.PsTable.VERSIONS.get(dev.orbital.plasma.PsTable.version), "plasmafollow=" + (dev.orbital.plasma.PsTable.steer ? "on" : "off"), "skysound=" + (skySound ? "on" : "off"), "farfog=" + farFog, "seasonal=" + (seasonal ? "on" : "off"),
					"farland=" + dev.orbital.client.farland.FarLand.key(dev.orbital.client.farland.FarLand.mode),
					"foldearly=" + dev.orbital.client.warp.FoldAuto.mode.name().toLowerCase(java.util.Locale.ROOT), // [auto]
					"debris=" + (debrisInstanced ? "instanced" : "entities"), "qualitytouched=" + (qualityTouched ? 1 : 0), "nowarn=" + String.join(",", noWarn), // [warn]
					"pcgpu=" + pcGpu, "pcns=" + pcNsPerPixel, "pcguess=" + pcSpeedGuess));
			try {
				Files.move(next, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(next, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			dev.orbital.OrbitalMod.LOGGER.warn("Orbital Laser: could not save the settings to {}: {}", file, e.toString());
		}
	}

	/** A setting a command changed on the server (SettingsNet.Apply). */
	public static void apply(String key, String value) {
		switch (key) {
			case "quality" -> {
				qualityFull = value.equals("full");
				qualityLite = value.equals("performance");
				qualityTouched = true; // (`/orbital quality`: the player's own choice)
			}
			case "shadow" -> shadow = value.equals("on");
			case "lite" -> {
				// ("LASER on|off": the laser's key, as the wheel names it; `all` every laser that has one)
				String[] kv = value.split(" ");
				for (String n : StrikePasses.litePasses(kv[0])) {
					if (kv.length > 1 && kv[1].equals("on")) {
						lite.add(n);
					} else {
						lite.remove(n);
					}
				}
			}
			case "dhdepth" -> dhDepth = value.equals("on");
			case "dhwarp" -> {
				if (StrikeShader.DH_LOADED) {
					dev.orbital.client.warp.DhWarp.mode = value;
				}
			}
			case "impactframes" -> setImpact(value);
			case "payloadsound" -> payloadAlt = value.equals("alt");
			case "nukesound" -> nukeAlt = value.equals("alt");
			case "flyspeed" -> fly = (float) Math.max(0.01, Math.min(1000, parseF(value)));
			case "laser" -> laser = value;
			case "terrain" -> terrain = value.equals("on");
			case "approach" -> approach = parse(value, 0, 0, 4);
			case "arrival" -> arrival = parse(value, 0, 0, 2);
			case "colour" -> colour = parse(value, 0, 0, 5);
			case "hud" -> hud = value.equals("on");
			case "messages" -> messages = value.equals("on");
			case "knockback" -> knock = value.equals("on");
			case "debris" -> debrisInstanced = value.equals("instanced");
			case "follow" -> {
				follow = value.equals("on");
				if (!follow) {
					FollowCam.stop(); // (as the Rust's set_follow: off ends the one under way)
				}
			}
			case "followdistance" -> followDistance = distance(value);
			case "seed" -> seedLock = seed(value);
			case "lastseed" -> {
				lastSeed = seed(value);
				FollowCam.fired(); // (the strike just told of is this player's own)
				StatusPanel.strikeFired(); // (the charge ring flies out, and the laser's count of strikes goes up)
				return;
			}
			case "say" -> {
				StatusPanel.say(value); // (a line over the loaded laser's mark: NO TARGET IN RANGE)
				return;
			}
			case "landwait" -> {
				StatusPanel.landWait(value.equals("on")); // [land first] (the server holds the shot for its land: LOADING shows)
				return;
			}
			case "flyspeedok" -> {
				flyOk = value.equals("on"); // (the wheel's FLY SPEED row greyed out when off; not kept)
				return;
			}
			case "prepare" -> {
				StrikePasses.wantLaser(value); // (another player loaded this laser: its passes built here too, behind this player's own)
				return;
			}
			case "foldpattern" -> foldPattern = parse(value, 0, 0, 2);
			case "carryview" -> carryTurn = value.equals("turn");
			case "worldeater" -> weScripted = value.equals("scripted");
			case "plasmaversion" -> dev.orbital.plasma.PsTable.version = dev.orbital.plasma.PsTable.versionOf(value);
			case "plasmafollow" -> dev.orbital.plasma.PsTable.steer = value.equals("on");
			case "skysound" -> skySound = value.equals("on");
			case "farfog" -> farFog = farFogMode(value);
			case "seasonal" -> {
				seasonal = value.equals("on");
				Seasonal.refresh();
			}
			case "farland" -> dev.orbital.client.farland.FarLand.mode = dev.orbital.client.farland.FarLand.parse(value);
			case "foldearly" -> dev.orbital.client.warp.FoldAuto.mode = dev.orbital.client.warp.FoldAuto.parse(value); // [auto]
			default -> {
				return;
			}
		}
		if (!key.equals("shadow") && !key.equals("dhdepth") && !key.equals("dhwarp")) {
			save();
		}
	}

	/** A FAR FOG mode as given (on, off or auto; anything else auto). */
	static String farFogMode(String v) {
		return v.equals("on") || v.equals("off") ? v : "auto";
	}
}
