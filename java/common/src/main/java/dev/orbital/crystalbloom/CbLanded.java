package dev.orbital.crystalbloom;

import static dev.orbital.crystalbloom.CbGeo.DET;
import static dev.orbital.crystalbloom.CbGeo.LAND_SCALE;
import static dev.orbital.crystalbloom.CbLandPlan.SURVEY;
import static dev.orbital.util.RustMath.fmt;

import dev.orbital.Blocks;
import dev.orbital.Plan;
import dev.orbital.world.Columns;

/** A piece where it comes down, once the world has said what the ground under it is (crystal.rs's `cb_land_piece`, `cb_landed`). */
final class CbLanded {
	private CbLanded() {}

	/** A piece's landing as the one word the pass reads (the Rust's `Act::Data`: word `id` set to `dy`'s bits). */
	private static void data(Plan q, float at, int id, double dy) {
		q.act(at, new Plan.Words(id, new int[] {Float.floatToRawIntBits((float) dy)}));
	}

	/**
	 * Piece `c` (number n, asked about as query `tag`) where it comes down, once the world has said what the ground under it is (a
	 * tick or two after it was asked; waited for a tick at a time, `tries` more at most and never so late that the pass could not
	 * fly it there). If the world could not say (its land not loaded yet: it is kept loaded from the strike's start, but takes a
	 * while to come in), asked again two seconds later, `again` more times at most, while the pieces are worked out in turn with
	 * the rest (before SURVEY); then as though the land lay at the target's height.
	 */
	static void landPiece(Plan q, float at, double[] point, CbChunk c, int n, float seed, int tag, CbRest.Land land, int tries, int again,
			CbGround ground) {
		ground.refresh();
		float late = DET - 1.0f;
		if (!ground.ready(tag) && tries > 0 && at < late) {
			q.later(at + 0.05f, qq -> landPiece(qq, at + 0.05f, point, c, n, seed, tag, land, tries - 1, again, ground));
			return;
		}
		CbRest.Rest rest = CbRest.restOn(point, c, land);
		if (rest == null && again > 0 && at + 2.0f < SURVEY && ground.ready(tag)) {
			int fresh = Columns.newTag();
			ground.survey(q, at, fresh, CbRest.footprint(point, c));
			q.later(at + 2.0f, qq -> landPiece(qq, at + 2.0f, point, c, n, seed, fresh, land, 10, again - 1, ground));
			return;
		}
		// (a big piece's blocks worked out on a stage of its own, the tick after: resting it and building it both in one would be
		// more than a stage should do; where it lies goes to the pass now)
		double reach = (0.62 * c.len + 1.1 * c.wid + 2.0) * LAND_SCALE + 1.0;
		if (rest != null && reach > CbRest.BIG) {
			data(q, at, c.id, rest.dy());
			q.later(at + 0.05f, qq -> landed(qq, at + 0.05f, point, c, seed, n, rest));
			return;
		}
		landed(q, at, point, c, seed, n, rest);
	}

	/**
	 * The piece `c` where it came down, as blocks the size of it, rested on the ground as it lies there, and where it lies given to
	 * the pass at `at`, long before it is thrown.
	 */
	private static void landed(Plan p, float at, double[] point, CbChunk c, float seed, int n, CbRest.Rest rest) {
		Blocks b = CbRest.landedBlocks(point, c, seed, n, rest);
		if (rest != null) {
			data(p, at, c.id, rest.dy());
		}
		float t = DET + (float) c.tp;
		b.landing = t;
		p.act(t, new Plan.Edit(b));
		// its impact: dust puffed up and the ground cracking where it hits (on the ground as it lies there)
		double[] lp = c.land();
		int x = (int) Math.floor(point[0] + lp[0]), z = (int) Math.floor(point[2] + lp[1]);
		double s = Math.min(0.6 + 0.04 * (c.len + c.wid), 2.5);
		float tl = DET + (float) c.tl;
		String f = fmt(s, 1);
		p.at(tl, Plan.surf(x, z, "particle minecraft:block{block_state:\"minecraft:dirt\"} ~ ~0.3 ~ " + f + " 0.3 " + f + " 0.15 40 force"));
		p.at(tl, Plan.surf(x, z, "particle minecraft:poof ~ ~0.5 ~ " + f + " 0.4 " + f + " 0.04 16 force"));
		p.at(tl, Plan.surf(x, z, "particle minecraft:block_crumble{block_state:\"minecraft:stone\"} ~ ~0.1 ~ " + f + " 0.1 " + f + " 0 24 force"));
	}
}
