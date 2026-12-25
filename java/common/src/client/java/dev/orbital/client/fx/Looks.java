package dev.orbital.client.fx;

import dev.orbital.Laser;
import dev.orbital.client.fx.Look.Params;
import dev.orbital.client.fx.Look.Warp;
import dev.orbital.uplink.PassList;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every laser's look descriptor ({@link Look}), one entry a laser, joined to its row of the strike passes' list
 * (assets/orbitallaser/data/passes.txt in the main resources, read by uplink/PassList; tools/build_shader.py and the wheel read it
 * too). The one place the client says which pass a laser draws with, whether the pass reads a table or has a QUALITY FAST half-size
 * stage, which world warp it drives (those three from its passes.txt row), what its params hold, where its table names block
 * sprites and which of its words the client writes (those in its entry here).
 *
 * <p>Callers: client/StrikeShader (drawing, building, priming), client/BakeAhead (what to bake), client/SafeMode (a laser's pass),
 * client/ClientState (`/orbital lite`), client/BlockAtlas (which tables name block sprites, and where). Rust: lib.rs's `pass_of`
 * and its `frame`. Tests: LooksTest and PassListsTest (src/clientTest) fail on a laser with no entry or no row, and on a pass
 * build_shader.py and the jar disagree on; BlockAtlasTest on a table that names sprites the look does not say, or the other way.
 *
 * <p>A new laser: a row in passes.txt naming it (its warp there too), and an entry in {@link #entries} (both checked by LooksTest).
 */
public final class Looks {
	private Looks() {}

	// ---- the measuring switches (each off draws as before the change it names; default on) ------------------------------------

	/** `-Dorbital.sttables=off`: the Black Hole and the Meteor Storm drawn with strike.fsh, without their client tables ([st tables]). */
	public static final boolean ST_TABLES = !"off".equals(System.getProperty("orbital.sttables"));
	/** `-Dorbital.stown=off`: the Plasma, the Godly and the Mothership drawn with strike.fsh (their own passes: beams, mothership). */
	public static final boolean ST_OWN = !"off".equals(System.getProperty("orbital.stown"));
	/** `-Dorbital.sbbound=off`: the Sky Breaks' fragments' reach not written, so its pass tests every fragment ([sb bound]). */
	public static final boolean SB_BOUND = !"off".equals(System.getProperty("orbital.sbbound"));
	/** `-Dorbital.vmballs=off`: the Supervolcano's mount's balls not written: its pass looks at every object ([vm balls]). */
	public static final boolean VM_BALLS = !"off".equals(System.getProperty("orbital.vmballs"));

	/** Whether measuring switch `name` (a Look's oldSwitch) is off. */
	static boolean off(String name) {
		return switch (name) {
			case "stown" -> !ST_OWN;
			case "sttables" -> !ST_TABLES;
			default -> throw new IllegalArgumentException("no measuring switch " + name);
		};
	}

	/** The Crystal Bloom's table word that carries the original's params[14] (its landed pieces' time; 1e6 with terrain off), float bits. */
	public static final int CB_LANDED_WORD = 1023;

	// ---- the passes (passes.txt, read by uplink/PassList) ----------------------------------------------------------------------

	/** Every pass in passes.txt's order (tools/build_shader.py's PASSES). */
	public static List<PassList.Row> passes() {
		return PassList.rows();
	}

	/** Whether pass `name` reads its strike's table (binding 5). False for a name that is no pass (a stage's, say). */
	public static boolean readsTable(String name) {
		PassList.Row r = PassList.pass(name);
		return r != null && r.table();
	}

	/** Whether pass `name` has a QUALITY FAST half-size stage (NAME_half, NAME_join). */
	public static boolean hasHalf(String name) {
		PassList.Row r = PassList.pass(name);
		return r != null && r.half();
	}

	// ---- each laser's look ------------------------------------------------------------------------------------------------------

	private static final Map<String, Look> BY_KEY = new LinkedHashMap<>();
	private static final Map<Integer, Look> BY_INDEX = new HashMap<>();
	/** [lite] each pass's look-similar QUALITY FAST files, from the entries' `lite` (`/orbital lite KEY on`; ClientState.lite). */
	public static final Map<String, String[]> LITE_FILES;

	static {
		Map<String, String[]> lite = new LinkedHashMap<>();
		for (Entry e : entries()) {
			PassList.Row row = PassList.ofLaser(e.laser.key());
			if (row == null) {
				throw new IllegalStateException("passes.txt has no row for laser " + e.laser.key());
			}
			String pass = row.name();
			Look look = new Look(e.laser, pass, e.oldSwitch, e.params, e.impactFlags, e.terrainFlag, e.waitsForPath, Warp.of(row.warp()),
					e.atlas, e.gameSky, e.lite, e.writer);
			if (BY_KEY.put(look.key(), look) != null || BY_INDEX.put(e.laser.index(), look) != null) {
				throw new IllegalStateException("Looks has two entries for laser " + look.key());
			}
			if (e.lite != null) {
				lite.put(pass, e.lite);
			}
		}
		// (the original Plasma, test builds: the Godly's pass, as it was; in no list)
		BY_INDEX.put(Laser.LEGACY, new Look(Laser.PLASMA_LEGACY, "beams", "stown", Params.NONE, false, false, false, Look.Warp.of(null), Look.Atlas.NONE, false, null, null));
		LITE_FILES = Collections.unmodifiableMap(lite);
	}

	/** The look of the laser with this index (Net.StrikeFx.laser), or null for none. */
	public static Look of(int index) {
		return BY_INDEX.get(index);
	}

	/** The look of the laser with this key, or null. */
	public static Look byKey(String key) {
		return key == null ? null : BY_KEY.get(key);
	}

	/** Every laser's look, in the entries' order (Laser.ALL's). */
	public static List<Look> all() {
		return List.copyOf(BY_KEY.values());
	}

	/** The pass laser `index` draws with now (its own, or strike.fsh under its measuring switch); "strike" for no such laser. */
	public static String passOf(int index) {
		Look l = of(index);
		return l == null ? "strike" : l.passNow();
	}

	/** One entry, as written in {@link #entries}. */
	private static final class Entry {
		final Laser laser;
		String oldSwitch;
		Params params = Params.NONE;
		boolean impactFlags, terrainFlag, waitsForPath, gameSky;
		Look.Atlas atlas = Look.Atlas.NONE;
		String[] lite;
		Look.TableWriter writer;

		Entry(Laser laser) {
			this.laser = laser;
		}

		Entry old(String sw) {
			oldSwitch = sw;
			return this;
		}

		Entry params(Params p) {
			params = p;
			return this;
		}

		/** STOOD params and a pass that draws nothing until its path's first sample: the smoke lasers'. */
		Entry smoke() {
			params = Params.STOOD;
			waitsForPath = true;
			return this;
		}

		Entry impact() {
			impactFlags = true;
			return this;
		}

		Entry terrain() {
			terrainFlag = true;
			return this;
		}

		Entry atlas(Look.Atlas a) {
			atlas = a;
			return this;
		}

		Entry sky() {
			gameSky = true;
			return this;
		}

		Entry lite(String half, String halfIn, String join) {
			lite = new String[] {half, halfIn, join};
			return this;
		}

		Entry writes(Look.TableWriter w) {
			writer = w;
			return this;
		}
	}

	private static Entry e(Laser l) {
		return new Entry(l);
	}

	/** Every laser's look: one entry a laser, in Laser.ALL's order. (Its pass, half stage and world warp are its passes.txt row's.) */
	private static List<Entry> entries() {
		List<Entry> out = new ArrayList<>();
		// (the Plasma: hand-written GLSL, plasma.fsh; the words it reads are the client's own from the server's few (PsTable))
		out.add(e(Laser.PLASMA).params(Params.STOOD).sky().writes(TableWriters::plasma));
		out.add(e(Laser.GODLY).old("stown"));
		out.add(e(Laser.BLACK_HOLE).old("sttables").writes(TableWriters::blackHole));
		out.add(e(Laser.METEOR).old("sttables").writes(TableWriters::meteor));
		out.add(e(Laser.MOTHERSHIP).old("stown").params(Params.SHIP));
		out.add(e(Laser.DOWNFALL).params(Params.SHIP_REACH));
		out.add(e(Laser.PLANET_KILLER));
		out.add(e(Laser.CRYSTAL_BLOOM).params(Params.LANDED).lite("crystalbloom_half", null, "crystalbloom_join"));
		out.add(e(Laser.SINKHOLE));
		out.add(e(Laser.PAYLOAD).smoke());
		out.add(e(Laser.NUKE).smoke());
		out.add(e(Laser.ROD).smoke().impact());
		out.add(e(Laser.SUPERCELL).smoke());
		// (the Hurricane's word 0 is its trees' count, and it draws before any: it does not wait for a path)
		out.add(e(Laser.HURRICANE).params(Params.STOOD).atlas(Look.Atlas.HURRICANE));
		out.add(e(Laser.TSUNAMI).params(Params.STOOD).atlas(Look.Atlas.TSUNAMI));
		out.add(e(Laser.FOLD).params(Params.FOLD));
		out.add(e(Laser.SKYBREAK).smoke().atlas(Look.Atlas.SKYBREAK).writes(TableWriters::skyBreak));
		out.add(e(Laser.CARPET_BOMB).smoke());
		out.add(e(Laser.CONVERGENCE).smoke().impact().terrain().atlas(Look.Atlas.CONVERGENCE));
		out.add(e(Laser.SUPERVOLCANO).smoke().writes(TableWriters::supervolcano));
		// (the World Eater's word 0 is not its path's count either; its warp writes all sixteen params)
		out.add(e(Laser.WORLD_EATER).params(Params.STOOD).atlas(Look.Atlas.WORLD_EATER).writes(TableWriters::worldEater));
		out.add(e(Laser.EARTHQUAKE).smoke().writes(TableWriters::earthquake));
		out.add(e(Laser.SIX_STARS).smoke().impact());
		out.add(e(Laser.COLOSSI).smoke().impact().writes(TableWriters::colossi));
		out.add(e(Laser.UNLOADING).sky().atlas(Look.Atlas.UNLOADING));
		// (the Orrery: the firer's place and the flags in params[3] as the smoke lasers; its pass paints the sky from the game's own colours (os_air);
		// its table is the client's own each frame (OrClient.table, package D): the pass's words from OrGeo.passWords)
		out.add(e(Laser.ORRERY).params(Params.STOOD).sky().writes(TableWriters::orrery));
		// (the sleigh, the team and the big debris are boxes the client poses each frame: NlClient; what they fire and drop it writes in the table)
		out.add(e(Laser.NAUGHTY_LIST).params(Params.STOOD).smoke().impact().writes(TableWriters::naughtyList));
		return out;
	}
}
