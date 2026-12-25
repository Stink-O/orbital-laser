package dev.orbital.client.fx;

import dev.orbital.Net;
import dev.orbital.blackhole.BhDebris;
import dev.orbital.client.fx.Look.Table;
import dev.orbital.colossi.ClPieces;
import dev.orbital.earthquake.EqFallPlates;
import dev.orbital.meteor.MtRocks;
import dev.orbital.skybreak.SbFragBounds;
import dev.orbital.supervolcano.VmBalls;
import dev.orbital.worldeater.WePieces;

/**
 * The table words each laser's client works out itself (Look.TableWriter), called by client/StrikeShader before a strike's table
 * goes up: once a frame at the frame's clock, so the pass reads them where it worked them out at every pixel. Each one is the port's
 * own (Horizon draws on the card in one go) and draws the same picture; each laser package holds the arithmetic, this only says when.
 * tools/build_shader.py's step that reads the words is named beside each. Not while a pass is drawn once ahead (`prime`), but the
 * World Eater's, which the Rust works out on the server each tick.
 */
final class TableWriters {
	private TableWriters() {}

	/** The World Eater's pieces in the air, once a tick (lib.rs we_pieces_tick, on the server in the Rust: here on the client's copy). */
	static void worldEater(Table a, Net.StrikeFx s, float t, boolean prime) {
		if (a.words() != null && a.tick() != a.writtenTick()) {
			a.writtenTick(a.tick());
			a.words(WePieces.tick(a.words(), a.tick() * 0.05f, s.seed()));
			a.changed(WePieces.WE_PCS_T, WePieces.WE_PCS_T + WePieces.PCS_LEN);
		}
	}

	/** [eq plates] The Earthquake's plates' motion for its waterfalls (EqFallPlates; the pass's eq_fall_now). */
	static void earthquake(Table a, Net.StrikeFx s, float t, boolean prime) {
		if (prime || a.words() == null) {
			return;
		}
		int[] nw = EqFallPlates.write(a.words(), s.seed(), t);
		if (nw != null && nw.length >= EqFallPlates.EQ_FP_END) {
			a.words(nw);
			a.changed(EqFallPlates.EQ_FP, EqFallPlates.EQ_FP_END);
		}
	}

	/** [cl pieces] The Colossi's burst: each giant's hammer and arms and each piece's flight (ClPieces; cl_debris, cl_bsmoke, cl_flash). */
	static void colossi(Table a, Net.StrikeFx s, float t, boolean prime) {
		if (prime || a.words() == null) {
			return;
		}
		int[] ch = new int[2];
		int[] nw = ClPieces.write(a.words(), t, ch);
		if (nw != a.words()) {
			a.words(nw);
			a.changed(ClPieces.CL_PCS, ClPieces.CL_PCS_END);
		} else if (ch[0] < ch[1]) {
			a.changed(ch[0], ch[1]);
		}
	}

	/** The Naughty List's live words: where the sleigh, the beams, the presents in the air and the star are now. */
	static void naughtyList(Table a, Net.StrikeFx s, float t, boolean prime) {
		dev.orbital.client.NlClient.table(a, s, t, prime);
	}

	/** The Orrery's pass words, from the islands as the client rebuilt them (OrClient, package D; OrGeo.passWords), and what its loops may skip (OrActive; step 3o): once a frame. */
	static void orrery(Table a, Net.StrikeFx s, float t, boolean prime) {
		dev.orbital.client.OrClient.table(a, s, t, prime);
		if (!prime && a.words() != null) {
			// (and which of its blows and islands the pass may skip this frame, past its words: OrActive; step 3o)
			int[] r = new int[2];
			int[] nw = dev.orbital.orrery.OrActive.write(a.words(), t, r);
			if (nw != a.words()) {
				a.words(nw);
				a.changed(dev.orbital.orrery.OrActive.AT, dev.orbital.orrery.OrActive.END);
			} else if (r[0] < r[1]) {
				a.changed(r[0], r[1]);
			}
		}
	}

	/** [vm balls] The Supervolcano's mount: balls round its shards, fountains and boulders (VmBalls; the pass's vm_balls). */
	static void supervolcano(Table a, Net.StrikeFx s, float t, boolean prime) {
		if (prime || !Looks.VM_BALLS || a.words() == null) {
			return;
		}
		int[] nw = VmBalls.write(a.words(), t);
		if (nw != null && nw.length >= VmBalls.END) {
			a.words(nw);
			a.changed(VmBalls.VMB, VmBalls.END);
		}
	}

	/** [st tables] The Black Hole's debris (BhDebris; blackhole.fsh). Its table is the client's own: the server sends none. */
	static void blackHole(Table a, Net.StrikeFx s, float t, boolean prime) {
		if (prime || !Looks.ST_TABLES) {
			return;
		}
		a.words(BhDebris.write(a.words(), t, (float) s.tx(), (float) s.ty(), (float) s.tz(), s.wing(), s.seed(), (float) s.by()));
		a.changed(0, BhDebris.WORDS);
	}

	/** [st tables] The Meteor Storm's meteors, once a strike, and their flicker, once a frame (MtRocks; meteor.fsh). */
	static void meteor(Table a, Net.StrikeFx s, float t, boolean prime) {
		if (prime || !Looks.ST_TABLES) {
			return;
		}
		if (a.words() == null || a.words().length < MtRocks.WORDS) {
			a.words(MtRocks.write(s.seed()));
		}
		MtRocks.frame(a.words(), t);
		a.changed(0, MtRocks.WORDS);
	}

	/** [sb bound] The Sky Breaks' falling fragments' reach, from the table's own words once they are in (SbFragBounds). */
	static void skyBreak(Table a, Net.StrikeFx s, float t, boolean prime) {
		if (!prime && Looks.SB_BOUND && SbFragBounds.write(a.words())) {
			a.changed(SbFragBounds.SB_FBND, SbFragBounds.SB_FBND_END);
		}
	}

	private static final java.util.LinkedHashMap<Integer, dev.orbital.plasma.PsTable> PLASMAS = new java.util.LinkedHashMap<>();

	/** The Plasma's beam, heat, lightning and crown, from the server's words (PsTable), one table's state a strike. */
	static void plasma(Table a, Net.StrikeFx s, float t, boolean prime) {
		if (prime) {
			return;
		}
		dev.orbital.plasma.PsTable table = PLASMAS.computeIfAbsent(s.id(), k -> new dev.orbital.plasma.PsTable());
		while (PLASMAS.size() > 4) {
			PLASMAS.remove(PLASMAS.keySet().iterator().next());
		}
		if (a.words() == null || a.words().length < dev.orbital.plasma.PsGeo.WORDS) {
			a.words(dev.orbital.plasma.PsTable.whole(a.words()));
			a.changed(0, dev.orbital.plasma.PsGeo.WORDS);
			table.again();
		}
		table.frame(a.words(), t, s.seed());
		PlasmaSight.flare(table, a.words(), t, s.bx(), s.by(), s.bz());
		PlasmaWorld.update(s.id(), s.bx(), s.by(), s.bz(), a.words(), t, table);
		PlasmaSizzle.update(s.id(), s.bx(), s.by(), s.bz(), a.words(), t);
		PlasmaCracks.update(s.id(), s.seed(), s.bx(), s.by(), s.bz(), a.words(), t);
		for (int i = 0; i < table.changes; i++) {
			a.changed(table.changed[2 * i], table.changed[2 * i + 1]);
		}
	}
}
