package dev.orbital.naughtylist;

import static dev.orbital.util.RustMath.mh;

import java.util.ArrayList;
import java.util.List;

/**
 * The Naughty List's sounds, when and how loud for where the player stood: everything from the sky or the land late by how far it is
 * (343 blocks a second). What each file holds, and where its moment is in it, is tools/sounds_naughtylist.py's.
 */
public final class NlSounds {
	private NlSounds() {}

	/** `vol` out of 10. */
	public record Cue(float t, String role, float vol, float pitch) {}

	/** The team's gallop runs on in overlapping lengths, each as loud as the sleigh is near as it starts. */
	static final float TEAM_STEP = 2.7f, TEAM_IN = 1.3f, CUT_PRE = 0.95f, FALL = 3.4f, OVER_AT = 2.1f, INCOMING = 1.45f;

	/** What each present he throws bursts with: no two alike. */
	private static final int[] BOOMS = {1, 4, 6, 2, 5, 7, 8, 9, 3};

	private static double dist(double[] p, double[] me) {
		return Math.sqrt((p[0] - me[0]) * (p[0] - me[0]) + (p[1] - me[1]) * (p[1] - me[1]) + (p[2] - me[2]) * (p[2] - me[2]));
	}

	private static float late(double d) {
		return (float) Math.min(d / NlClock.SOUND, 2.5);
	}

	/** How loud something in the sky is, `d` off: whole within 60 blocks, about a half at 200. */
	static float near(double d, double half) {
		return (float) Math.min(1, 1.25 / (1 + Math.pow(d / half, 1.5)));
	}

	public static List<Cue> cues(NlGeo g) {
		List<Cue> c = new ArrayList<>();
		int s = g.seed;
		double[] me = g.me;
		// ---- a quiet music box behind it, from the moment night starts to fall: gone by the drop, back over the ruin
		c.add(new Cue(0.4f - NlClock.LEAD, "music1", 10, 1));
		c.add(new Cue(33.2f, "music2", 10, 1));
		c.add(new Cue(0.1f - NlClock.LEAD, "night", 9, 1));
		// ---- the team, from out of the dark until it has gone; quiet for the breath before the burst, and gone in the blast
		int n = 0;
		for (float t = 0.9f - TEAM_STEP; t < 25.5f; t += TEAM_STEP, n++) {
			double d = dist(g.at(t + 1.5), me);
			float v = Math.max(near(d, 190), n == 0 ? 0.13f : 0) * (t > NlClock.DROP - 0.5f ? 1.0f : 0.92f);
			c.add(new Cue(t, "team" + (1 + n % 4), 10 * v, (float) (t > NlClock.DROP - 0.5f ? 1.1 : 0.94 + 0.05 * mh(n, s, 0x11))));
		}
		c.add(new Cue(NlClock.OVER - OVER_AT, "over", 10, 1));
		// ---- the deer: one or two between the beats, never over a hit
		Object[][] voice = {{5.75f, "bellow1", 9f}, {10.95f, "bellow2", 8.5f}, {16.0f, "bellow3", 8.5f}, {22.3f, "bellow4", 8f}};
		for (Object[] v : voice) {
			float t = (Float) v[0];
			double d = dist(g.at(t), me);
			c.add(new Cue(t + late(d), (String) v[1], (Float) v[2] * (0.45f + 0.55f * near(d, 260)), (float) (0.95 + 0.1 * mh((int) (t * 10), s, 0x12))));
		}
		// ---- the three cuts, from the middle of each line
		for (int r = 0; r < 3; r++) {
			double d = Math.hypot(Math.hypot(me[0], me[2]) * 0.9, me[1]);
			c.add(new Cue(NlClock.RUNS[r][0] - CUT_PRE + late(d), "cut" + (r + 1), 10 * near(d, 520), 1));
		}
		// ---- what he throws
		for (int i = 0; i < NlClock.THROWS.length; i++) {
			float[] th = NlClock.THROWS[i];
			double[] l = g.lands(i);
			double d = dist(new double[] {l[0], 0, l[1]}, me), up = dist(g.at(th[0]), me);
			if (i % 2 == 0 || i >= NlClock.AT_PLAYER) {
				c.add(new Cue(th[0] - 0.05f + late(up), i % 4 == 0 ? "throw1" : "throw2", 8.5f * (0.35f + 0.65f * near(up, 160)), (float) (0.96 + 0.08 * mh(i, s, 0x13))));
			}
			if (i >= NlClock.AT_PLAYER || d < 90) {
				c.add(new Cue(th[1] - INCOMING, "incoming", 9 * near(d, 120), i == NlClock.DUD ? 0.92f : 1));
			}
			if (i == NlClock.DUD) {
				c.add(new Cue(th[1] + late(d), "dud", 8.5f, 1));
			} else {
				c.add(new Cue(th[1] + late(d), "boom" + BOOMS[i], 8 * near(d, 420), (float) (0.94 + 0.12 * mh(i, s, 0x14))));
			}
		}
		// ---- the last one
		double up = dist(g.at(NlClock.STRAIN), me), drop = dist(g.at(NlClock.DROP), me);
		c.add(new Cue(NlClock.STRAIN - 1.2f + 0.5f * late(up), "strain", 9, 1));
		c.add(new Cue(NlClock.STRAIN + 0.05f, "laugh1", 8f, 1));
		c.add(new Cue(NlClock.DROP + 0.5f * late(drop) - 0.08f, "release", 8.5f, 1));
		c.add(new Cue(NlClock.HIT - FALL, "fall", 7, 1));
		double d = dist(new double[] {0, NlClock.BURST, 0}, me);
		float arrive = arrive(g), far = dev.orbital.nuke.NukePlan.far(d);
		if (arrive - NlClock.HIT > 0.35f) {
			c.add(new Cue(NlClock.HIT + (float) (d / 1715), "ground", 7 * (float) Math.max(0.35, 1 / (1 + d / 1200)), 1));
		}
		if (far < 1) {
			c.add(new Cue(arrive - 0.02f, "blast", 10 * (1 - far), 1));
			c.add(new Cue(arrive - 0.02f, "blast_low", 10 * (1 - far), 1));
		}
		c.add(new Cue(arrive + 0.15f, "blast_roar", 10 * (1 - 0.55f * far), 1 - 0.15f * far));
		if (far > 0) {
			c.add(new Cue(arrive - 0.02f, "blast_far", 10 * far * (float) Math.min(1.25 / (1 + d / 2000), 1), 1));
		}
		c.add(new Cue(arrive - 0.55f, "front", 8 * dev.orbital.nuke.NukePlan.shockVol(d), 1));
		c.add(new Cue(arrive + 1.2f, "snow", 9 * (float) Math.min(1, 1.2 / (1 + d / 900)), 1));
		c.add(new Cue(arrive + 2.6f, "cloud", 10, 1));
		// ---- what comes down near them
		if (d < 700) {
			c.add(new Cue(arrive + 3.2f, "sleet", 10 * (float) (0.4 + 0.6 * (1 - d / 700)), 1));
		}
		List<NlDebris.Piece> close = new ArrayList<>(NlDebris.pieces(g));
		close.removeIf(p -> Math.hypot(p.x1() - me[0], p.z1() - me[2]) > 150);
		close.sort((a, b) -> Double.compare(Math.hypot(a.x1() - me[0], a.z1() - me[2]), Math.hypot(b.x1() - me[0], b.z1() - me[2])));
		List<Float> taken = new ArrayList<>();
		for (NlDebris.Piece p : close) {
			double off = Math.hypot(p.x1() - me[0], p.z1() - me[2]);
			float t = (float) (p.t1() - NlLitter.hop(p)) + late(off);
			if (taken.size() >= 11 || taken.stream().anyMatch(o -> Math.abs(o - t) < 0.28f)) {
				continue;
			}
			taken.add(t);
			int k = 1 + p.index() % 2;
			String role = switch (p.kind()) {
				case PRESENT -> "crate" + k;
				case CANE -> "cane" + k;
				case TREE -> "fir" + k;
				case BAUBLE -> "bauble";
			};
			float size = (float) Math.min(1, 0.55 + p.model().voxels.size() / 500.0);
			c.add(new Cue(t, role, 9.5f * near(off, 70) * size, (float) (1.12 - 0.22 * size + 0.08 * mh(p.index(), s, 0x15))));
		}
		// ---- and after
		c.add(new Cue(30.8f, "after", 9, 1));
		c.add(new Cue(NlClock.HOME - 3.0f, "home", 9.5f, 1));
		c.add(new Cue(NlClock.HOME - 0.6f, "laugh2", 8.5f, 1));
		// (the smoke coming off the black tree; and he shoots away into the star, heard as he starts)
		c.add(new Cue(39.4f, "boughs", 8, 1));
		c.add(new Cue(NlClock.GLINT - 2.0f, "away", 9 * (0.45f + 0.55f * near(dist(g.at(NlClock.GLINT - 1.6), me), 400)), 1));
		c.add(new Cue(NlClock.GLINT - 0.02f, "twinkle", 9, 1)); // (heard only by who is looking at him: NlClient.hears)
		c.add(new Cue(NlClock.STAR, "star", 9, 1));
		c.add(new Cue(arrive + 0.05f, "frost", 8, 1)); // (as the front brings it: the pass's frost starts with it)
		c.removeIf(q -> q.vol() < 0.4f);
		c.sort((a, b) -> Float.compare(a.t(), b.t()));
		return c;
	}

	/** When the last present's front reaches the player. */
	static float arrive(NlGeo g) {
		return NlClock.HIT + (float) (dist(new double[] {0, NlClock.BURST, 0}, g.me) / NlClock.SOUND);
	}
}
