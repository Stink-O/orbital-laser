package dev.orbital;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-player choices (the loaded laser, terrain damage, the wheel's rows and switches), as the server uses them. Terrain damage
 * starts OFF: strikes are permanent.
 *
 * <p>They are kept between sessions by the player's own client (client/ClientState, `config/orbital.txt`), as Horizon keeps them
 * in the mod's own storage: the client sends them as it joins a world (SettingsNet), and every command that changes one tells
 * the client (SettingsNet.apply), which saves it. So the same choices follow the player into every world and server, and a server
 * restart loses nothing.
 */
public final class Settings {
	/** The seeds a strike's look can have: the port's own run 0 to 999 (the Horizon version's 1 to 997). */
	public static final int SEED_MIN = 0, SEED_MAX = 999;
	/** The follow camera's orbit distance (follow.rs's DISTANCE, DISTANCE_MIN, DISTANCE_MAX). */
	public static final double FOLLOW_DISTANCE = 70.0, FOLLOW_MIN = 10.0, FOLLOW_MAX = 400.0;

	/** One player's choices. A player the server has not heard from yet has the defaults below. */
	public static final class Player {
		/** The loaded laser's key (`Laser.key`). */
		public String laser = "plasma";
		/** TERRAIN DAMAGE: whether this player's strikes change the land. */
		public boolean terrain = true;
		/** The ship lasers' APPROACH, as an index: ahead, behind, left, right, overhead (`/orbital approach`). */
		public int approach = 0;
		/** The ship lasers' ARRIVAL, as an index: snap, unfold, warp (`/orbital arrival`). */
		public int arrival = 0;
		/** The ship lasers' COLOUR, as an index: green, red, amber, blue, violet, white (`/orbital colour`). */
		public int colour = 0;
		/** Whether a strike's words show over the hotbar (`/orbital messages`). */
		public boolean messages = true;
		/** HUD PANEL (the wheel's settings page): the loaded laser's panel over the hotbar (`/orbital hud`). */
		public boolean hud = true;
		/** QUALITY: true FULL, false FAST (or PERFORMANCE, with `lite`). */
		public boolean quality = false;
		/** QUALITY PERFORMANCE (only with `quality` false): FAST's passes, and the World Eater at its lightest (`worldeater/WeQuality`). */
		public boolean lite = false;
		/** BLAST SOUND: the Payload's and the Nuke's alternative blast (`/orbital payloadsound alt`, `nukesound alt`). */
		public boolean payloadAlt = false;
		public boolean nukeAlt = false;
		/** `/orbital skip SECONDS`: the next strike, with terrain off, starts this far in (0: from the start). Used up by that strike. */
		public float skip = 0f;
		/** KNOCKBACK: the Nuke's and the Rod's push, the Hurricane's and the Tsunami's carry, the World Eater's knock, carry and swallow. */
		public boolean knock = true;
		/**
		 * DEBRIS (`/orbital debris instanced|entities`, the port's own): the blocks this player's strikes throw flown and drawn as
		 * instances (dev.orbital.debris.Debris) rather than falling block entities. Off by default (`-Dorbital.debris=instanced` turns it
		 * on for a run, the server game test's switch).
		 */
		public boolean debrisInstanced = "instanced".equals(System.getProperty("orbital.debris"));
		/** The Fold's crease pattern: 0 umbrella, 1 waterbomb, 2 diagonal (`/orbital foldpattern a|b|c`). */
		public int foldPattern = 0;
		/** This player's Plasma (the wheel's VERSION row, `/orbital plasmaversion`): 0 default, 1 the alternate start, 2 the original. */
		public int plasmaVersion = 0;
		/** Whether this player's Plasma goes where they look (the wheel's FOLLOW CURSOR row, `/orbital plasmafollow on|off`). */
		public boolean plasmaSteer = true;
		/** The Hurricane's and the Tsunami's carry turn and sway the view (`/orbital carryview turn|still`). */
		public boolean carryTurn = true;
		/** The World Eater's take: false the hunt (the default), true the scripted one-arch show. */
		public boolean weScripted = false;
		/**
		 * The Orrery's sky sound (`/orbital skysound on|off`): the sky's own sound under its strike, four far voices and the sun's and the
		 * moon's whooshes (orrery/OrSounds.skySound). On unless set; the plan adds it for strikes of players who have it on.
		 */
		public boolean skySound = true;
		/** SEASONAL EVENTS (`/orbital seasonal on|off`): the seasonal lasers any day; off, only on their days (Season). */
		public boolean seasonal = false;
		/** Whether it is the season by this player's own clock, as their client says (Season.TODAY). */
		public boolean season = false;
		/** LOCK SEED: the seed every strike uses (-1: none, a fresh one each strike), and the last strike's (-1: none yet). */
		public int seedLock = -1;
		public int lastSeed = -1;
		/** The follow camera (the client runs it; kept here for `/orbital follow` to answer with), and its orbit's distance. */
		public boolean follow = false;
		public double followDistance = FOLLOW_DISTANCE;
		/** The Rod's impact frames (the client draws them; kept here to answer with): off, blackflash, kanada or cinematic. */
		public String impact = "kanada";
	}

	/** The impact frames' settings as SettingsNet.SetOption sends them (their index). */
	public static final String[] IMPACT = {"off", "blackflash", "kanada", "cinematic"};

	/** Every player's choices by their id, for as long as the server runs (read from the server and the network threads). */
	private static final Map<UUID, Player> BY_PLAYER = new ConcurrentHashMap<>();

	private Settings() {}

	/** The choices of the player with this id, made with the defaults the first time they are asked for. */
	public static Player of(UUID id) {
		return BY_PLAYER.computeIfAbsent(id, unused -> new Player());
	}

	/**
	 * The seed a strike of this player's uses: the one held (LOCK SEED), or `fresh` (the strike's own). Remembered as the last
	 * strike's, for `/orbital seed lock` and the wheel's SEED field. With no seed held it is `fresh` unchanged, so every plan is
	 * what it was.
	 */
	public static float seed(UUID id, float fresh) {
		Player s = of(id);
		float seed = s.seedLock >= 0 ? s.seedLock : fresh;
		s.lastSeed = (int) seed;
		return seed;
	}

	/** QUALITY's World Eater tier for this player (lib.rs's `we_tier`): 2 FULL, 1 FAST, 0 PERFORMANCE. */
	public static int weTier(Player s) {
		return dev.orbital.worldeater.WeQuality.tierOf(s.quality, s.lite);
	}

	/** The World Eater's plan option (WePlan.WE_OPT_*): its take, and whether it may knock, carry and swallow the player. 0 by default. */
	public static int weOption(Player s) {
		return (s.weScripted ? dev.orbital.worldeater.WePlan.WE_OPT_SCRIPTED : 0) | (s.knock ? 0 : dev.orbital.worldeater.WePlan.WE_OPT_NO_KNOCK);
	}

	/** How long a strike of `laser` lasts for this player (LaserSpec.length): the laser's own length, but the World Eater's scripted take's is its own. */
	public static float length(Laser laser, Player s) {
		LaserSpec spec = LaserSpec.of(laser);
		return spec == null ? laser.length() : spec.length(s);
	}
}
