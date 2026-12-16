package dev.orbital.client.fx;

import dev.orbital.Laser;
import dev.orbital.Net;

/**
 * How one laser's strike is drawn on the client: its look descriptor, one per laser, all of them in {@link Looks}. What used to be
 * `laser == 14` and `name.equals("payload") || ...` lists across client/StrikeShader is read from here. The Rust's counterpart is
 * lib.rs's `pass_of` and the per-laser branches of its `frame` (what each laser's sixteen mod params hold).
 *
 * @param laser        the laser
 * @param pass         its pass (passes.txt): shaders/post/PASS.fsh, its half-size stage PASS_half/PASS_join
 * @param oldSwitch    a measuring switch (`-Dorbital.SWITCH=off`) that draws it with strike.fsh, as before its own pass; or null
 * @param params       what params[3] of the Frame block holds for it (and params[2].z for the Fold)
 * @param impactFlags  whether params[15] carries the IMPACT FRAMES / FLASHES flags (ClientState.impactFlags)
 * @param terrainFlag  whether params[15] has 0.25 added when the strike changes the land (the server's `arrival` 1)
 * @param waitsForPath whether its pass draws nothing until its table's word 0 (its path's samples) is not 0
 * @param warp         the world warp (the land itself bent) its strike drives from its clock, if any (passes.txt's warp column)
 * @param atlas        where its table names the game's block sprites, which client/BlockAtlas fills in as the words arrive; NONE
 * @param gameSky      whether the pass is handed the game's own sky colour (every other pass a plains noon's)
 * @param lite         its look-similar QUALITY FAST files (`/orbital lite KEY on`): the half stage, its other side or null, the
 *                     join; null for none
 * @param writer       words of its table the client works out itself each frame (instead of each pixel), or null
 */
public record Look(Laser laser, String pass, String oldSwitch, Params params, boolean impactFlags, boolean terrainFlag,
		boolean waitsForPath, Warp warp, Atlas atlas, boolean gameSky, String[] lite, TableWriter writer) {

	/** What params[3] of the Frame block holds (lib.rs's `frame`; the World Eater's and the Earthquake's warps write all sixteen). */
	public enum Params {
		/** Nothing: (0, 0, 0, 0). */
		NONE,
		/** A ship's choices: (approach, arrival, 0, colour). The Mothership. */
		SHIP,
		/** A ship's choices with its reach in z (strike.rs's df_reach). The Downfall. */
		SHIP_REACH,
		/** (0, 0, the landed pieces' time from the table's word CB_LANDED_WORD, 0). The Crystal Bloom. */
		LANDED,
		/** Where the player stood as it fired, and in w the shadow switch (and the flags above): the smoke lasers and the Tsunami. */
		STOOD,
		/** The Fold's: where the player stood and its droplet flags; params[2].z its land's level (FoldWarp). */
		FOLD
	}

	/** The world warp a strike drives each frame from its clock, whether or not its pass draws (passes.txt's warp column). */
	public enum Warp {
		NONE("-"),
		/** client/FoldWarp: begun, framed and ended with the strike; the far ground left out while it is on. */
		FOLD("fold"),
		/** client/EqClient: its plates, hold and walk; its sixteen params are the pass's. */
		EARTHQUAKE("earthquake"),
		/** warp/WorldWarp "worldeater": the mound and the dome, from WeWarp.params; on while a dome can be seen. */
		WORLD_EATER("worldeater"),
		/** client/OrClient (package D of the Orrery port: dev.orbital.orrery's package-info): its islands, boxes, debris and hold; its params are the pass's. */
		ORRERY("orrery");

		/** Its name in passes.txt's warp column (uplink/PassList.WARPS). */
		public final String column;

		Warp(String column) {
			this.column = column;
		}

		/** The warp passes.txt's column names (null or `-`: NONE). */
		public static Warp of(String column) {
			for (Warp w : values()) {
				if (w.column.equals(column == null ? "-" : column)) {
					return w;
				}
			}
			throw new IllegalArgumentException("no world warp " + column);
		}
	}

	/**
	 * Where a laser's table names the game's block sprites (client/BlockAtlas fills those words in on the client as they arrive;
	 * the server leaves them 0): each value is one table layout, kept in step with the plan's own table by BlockAtlasTest. Only
	 * passes that sample the block atlas (tools/build_shader.py's ATLAS) have one.
	 */
	public enum Atlas {
		NONE,
		/** Block types of BKW words from HuGeo.HU_BK, HU_NBK of them (hurricane.rs's bk_words). */
		HURRICANE,
		/** Block types from TsTable.TSB, one a TsTable.KINDS. */
		TSUNAMI,
		/** The island's block types from SbLift.LF_PAL, LF_NK kinds. */
		SKYBREAK,
		/** Its body's types (WePath.WE_BODY_T) and its fx's (WE_FX_T + WEF_BK), how many in the four words before each. */
		WORLD_EATER,
		/** The islands' five sprites from CvGeo.SPR (convergence.rs's cv_sprites). */
		CONVERGENCE,
		/** Its materials' top and side textures (UlLand.ULF_MAT, UlLand.TEX). */
		UNLOADING
	}

	/**
	 * Words of a strike's table the client writes itself, once a frame (or a tick), so the pass reads them instead of working them out
	 * at every pixel: tools/build_shader.py's [st tables], [eq plates], [cl pieces], [vm balls], [sb bound], and the World Eater's
	 * pieces (we_pieces_tick, which the Rust works out on the server).
	 */
	@FunctionalInterface
	public interface TableWriter {
		/** Called each draw before the table goes up; `prime` is the pass drawn once ahead of its strike (StrikeShader's prime). */
		void frame(Table table, Net.StrikeFx strike, float clock, boolean prime);
	}

	/** A strike's table as a TableWriter sees it (client/StrikeShader's live strike). */
	public interface Table {
		/** The words so far, or null before any came. */
		int[] words();

		/** The table replaced (grown or made) by the writer. */
		void words(int[] words);

		/** Words [lo, hi) changed: their rows go up before the draw. */
		void changed(int lo, int hi);

		/** The server's last tick of the strike. */
		int tick();

		/** The tick a writer that works once a tick last ran at (-1 before), and setting it. */
		int writtenTick();

		void writtenTick(int tick);

		/**
		 * The length the pass reads as the table's (its {@code arrayLength(&mod_data)}), when that is not the words' own: the Orrery's
		 * table holds the server's facts past the pass's words, and its pass guards its parts by the length {@code OrGeo.passWords}
		 * has (OrTable). {@code n} under 0 is the words' own again. The default does nothing (every other table's length is its words').
		 */
		default void length(int n) {
		}
	}

	public String key() {
		return laser.key();
	}

	/** The pass drawn now: its own, or strike.fsh while its measuring switch is off. */
	public String passNow() {
		return oldSwitch != null && Looks.off(oldSwitch) ? "strike" : pass;
	}
}
