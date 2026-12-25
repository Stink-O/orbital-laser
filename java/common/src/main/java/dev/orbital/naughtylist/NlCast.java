package dev.orbital.naughtylist;

import static dev.orbital.naughtylist.NlMotion.*;

import java.util.List;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The cast: a black sleigh, the one who drives it, nine starved reindeer in iron harness, the traces between them, and the last present
 * slung underneath; as boxes of real blocks in groups, and every group's pose at any time from NlMotion. A body's axes: x to its left,
 * y up, z ahead; blocks.
 */
public final class NlCast {
	private static final String HIDE = "brown_wool", DARK = "black_wool", PALE = "gray_wool", BONE = "bone_block", IRON = "polished_blackstone", BLADE = "iron_block",
			HULL = "dark_oak_planks", EDGE = "netherite_block", GILD = "raw_gold_block", COAT = "red_wool", COAT2 = "crimson_planks", FUR = "light_gray_wool", SKIN = "white_terracotta",
			LEATHER = "black_terracotta", BRASS = "gold_block", EMBER = "shroomlight";
	/** A deer's groups, from its first. */
	private static final int CHEST = 0, RUMP = 1, NECK = 2, NECK2 = 3, HEAD = 4, ANTLER = 5, EYES = 6, JAW = 7, EAR = 8, TAIL = 10, LEGS = 11, DEER_GROUPS = 24, NOSE = 23;
	/** Gait tables, degrees at six even steps of a stride, by joint: fore shoulder, knee, fetlock; hind hip, stifle, hock. The foot lands at 0. */
	private static final double[][] GAIT = {{34, 10, -30, -34, 6, 42}, {-3, -7, -14, -88, -96, -30}, {12, 32, -8, -46, -40, -6}, {40, 12, -26, -34, 4, 46}, {0, -6, -4, -52, -66, -22},
			{4, 14, 0, 56, 62, 18}};
	/** When each leg lands in the stride: left fore, right fore, left hind, right hind (a gallop, the hind pair first). */
	private static final double[] LANDS = {0.52, 0.40, 0.0, 0.11};

	public final NlMotion motion;
	private final NlRig rig = new NlRig();
	private final int[] deer = new int[DEER];
	private final int sleigh, engine, sack, legs, pelvis, chest, head, jaw, beard, hat, tip, tails, eyes, last, links, linkCount, held;
	private final int[] arm = new int[6], thrown = new int[NlClock.THROWS.length];
	private final NlModel[] gifts = new NlModel[NlClock.THROWS.length];
	private final float[] poses;

	// ---- what the last pose left, for the pass's words
	/** Where each deer's beam leaves (between the antlers; the lead's from its nose), and how hot it is. */
	public final double[][] from = new double[DEER][3];
	public final double[] charge = new double[DEER];
	/** The slung present's middle, the hand, the sleigh's furnace. */
	public final double[] lastAt = new double[3], furnace = new double[3];
	public final double[] hand = new double[3];

	public NlCast(NlMotion m) {
		motion = m;
		for (int i = 0; i < DEER; i++) {
			deer[i] = rig.groups();
			reindeer(i == 0);
		}
		sleigh = rig.group();
		engine = rig.group();
		sack = rig.group();
		sleighBoxes();
		legs = rig.group();
		pelvis = rig.group();
		chest = rig.group();
		head = rig.group();
		eyes = rig.group();
		jaw = rig.group();
		beard = rig.group();
		hat = rig.group();
		tip = rig.group();
		tails = rig.group();
		for (int i = 0; i < 6; i++) {
			arm[i] = rig.group();
		}
		santaBoxes();
		last = rig.group();
		lastBoxes();
		held = rig.group();
		for (int i = 0; i < thrown.length; i++) {
			thrown[i] = rig.group();
			int w = NlClock.THROWS[i][4] > 1.05f || i == NlClock.DUD ? 5 : 3;
			gifts[i] = NlModel.present(w, w, new int[] {0, 1, 4, 2, 9, 3, 8, 5, 6, 0}[i]);
			rig.model(thrown[i], gifts[i]);
		}
		links = rig.groups();
		linkCount = traces(0, null);
		for (int i = 0; i < linkCount; i++) {
			int g = rig.group();
			// (two links, one turned a quarter to the other, threaded: strands of them end to end make the chain)
			String iron = i % 5 == 4 ? IRON : EDGE;
			rig.pair(g, 0.17, -0.09, -1.15, 0.33, 0.09, 0.05, iron);
			rig.box(g, -0.17, -0.08, -1.15, 0.17, 0.08, -0.98, iron);
			rig.box(g, -0.17, -0.08, -0.12, 0.17, 0.08, 0.05, iron);
			rig.box(g, -0.09, 0.17, -0.2, 0.09, 0.33, 1.0, iron);
			rig.box(g, -0.09, -0.33, -0.2, 0.09, -0.17, 1.0, iron);
			rig.box(g, -0.08, -0.17, 0.83, 0.08, 0.17, 1.0, iron);
			rig.box(g, -0.08, -0.17, -0.2, 0.08, 0.17, -0.03, iron);
		}
		poses = new float[rig.groups() * 8];
	}

	public NlRig rig() {
		return rig;
	}

	/** The dud, as the land lays it (the same model that is thrown). */
	public static NlModel dud() {
		return NlModel.present(5, 5, 0);
	}

	// ==== the boxes ====

	private void reindeer(boolean lead) {
		int[] g = new int[DEER_GROUPS];
		for (int i = 0; i < DEER_GROUPS; i++) {
			g[i] = rig.group();
		}
		String hide = lead ? "gray_wool" : HIDE;
		// the ribcage: deep in front, wasted behind it, the ribs standing out of the hide; its withers, its brisket, a collar and girth of iron
		int c = g[CHEST];
		rig.box(c, -1.45, -1.9, 0.0, 1.45, 1.35, 4.2, hide);
		rig.box(c, -1.2, -2.35, 1.0, 1.2, -1.7, 3.9, PALE);
		rig.box(c, -1.15, 1.2, 1.4, 1.15, 1.85, 4.3, DARK);
		rig.box(c, -0.75, 1.7, 2.2, 0.75, 2.2, 3.9, DARK);
		rig.box(c, -1.25, -1.5, 4.0, 1.25, 1.1, 4.9, hide);
		rig.box(c, -0.8, -2.2, 3.7, 0.8, -0.4, 5.2, PALE);
		for (int i = 0; i < 5; i++) {
			double z = 0.25 + i * 0.68;
			rig.pair(c, 1.3, -1.35 + 0.06 * i, z, 1.6, 0.75, z + 0.26, BONE);
			rig.pair(c, 1.05, -1.75, z + 0.1, 1.52, -1.25, z + 0.34, BONE);
		}
		rig.pair(c, 1.3, -1.3, 3.55, 1.95, 0.9, 4.35, DARK);
		rig.box(c, -1.7, -1.75, 3.72, 1.7, 1.65, 4.12, IRON);
		rig.box(c, -1.62, -2.5, 1.5, 1.62, 1.95, 1.88, LEATHER);
		rig.pair(c, 1.6, -0.35, 0.0, 1.86, 0.02, 4.0, LEATHER);
		rig.pair(c, 1.7, -0.55, 3.5, 2.12, 0.2, 4.0, BLADE);
		for (int i = -2; i <= 2; i++) {
			rig.box(c, i * 0.58 - 0.2, -2.15 + 0.18 * i * i, 4.95, i * 0.58 + 0.2, -1.72 + 0.18 * i * i, 5.4, BRASS);
		}
		// the hindquarters: a narrow waist, a sharp spine, the hip bones showing
		int r = g[RUMP];
		rig.box(r, -1.1, -1.25, -2.2, 1.1, 1.15, 0.4, hide);
		rig.box(r, -1.38, -1.6, -4.5, 1.38, 1.3, -1.6, hide);
		rig.box(r, -0.3, 1.0, -4.3, 0.3, 1.6, 0.3, DARK);
		for (int i = 0; i < 5; i++) {
			rig.box(r, -0.22, 1.4, -4.0 + i * 0.85, 0.22, 1.86, -3.65 + i * 0.85, BONE);
		}
		rig.pair(r, 1.1, -1.9, -4.2, 1.72, 0.9, -2.2, hide);
		rig.pair(r, 0.7, 0.7, -3.4, 1.5, 1.5, -2.7, BONE);
		rig.pair(r, 1.5, -0.3, -4.0, 1.78, -0.04, 0.2, LEATHER);
		rig.box(r, -1.55, -0.34, -4.86, 1.55, -0.02, -4.4, LEATHER);
		// the neck: two lengths and a ragged mane under it
		int n = g[NECK];
		rig.box(n, -0.95, -1.35, -0.6, 0.95, 0.95, 2.6, hide);
		rig.box(n, -0.72, -2.3, 0.0, 0.72, -1.1, 2.3, PALE);
		rig.box(n, -0.4, -3.0, 0.6, 0.4, -2.1, 1.7, FUR);
		rig.box(n, -0.42, 0.75, -0.4, 0.42, 1.3, 2.5, DARK);
		int k = g[NECK2];
		rig.box(k, -0.78, -1.0, -0.5, 0.78, 0.8, 2.4, hide);
		rig.box(k, -0.55, -1.8, -0.2, 0.55, -0.8, 1.7, PALE);
		rig.box(k, -0.34, 0.6, -0.4, 0.34, 1.05, 2.2, DARK);
		rig.box(k, -0.95, -1.15, 0.7, 0.95, 0.95, 1.05, IRON);
		// the head: hide drawn over a skull that shows; a long muzzle, a blunt nose
		int h = g[HEAD];
		rig.box(h, -0.82, -0.75, -0.6, 0.82, 0.85, 1.3, hide);
		rig.box(h, -0.62, -0.6, 1.1, 0.62, 0.55, 2.5, BONE);
		rig.box(h, -0.5, -0.5, 2.3, 0.5, 0.36, 3.4, BONE);
		rig.box(h, -0.56, -0.42, 3.2, 0.56, 0.28, 3.72, lead ? PALE : DARK);
		rig.box(h, -0.3, 0.45, 0.9, 0.3, 0.72, 3.0, hide);
		rig.pair(h, 0.6, 0.1, 0.35, 0.98, 0.78, 1.3, hide);
		rig.pair(h, 0.55, 0.62, 0.9, 1.06, 0.95, 1.5, DARK);
		rig.pair(h, 0.45, -0.72, 0.4, 0.88, -0.2, 1.7, BONE);
		rig.box(h, -0.72, -0.66, 1.92, 0.72, 0.62, 2.16, LEATHER);
		rig.pair(h, 0.7, -0.16, 1.86, 0.9, 0.12, 2.22, BLADE);
		rig.box(h, -0.9, 0.35, -0.42, 0.9, 1.0, -0.1, LEATHER);
		for (int i = -1; i <= 1; i++) {
			rig.box(h, i * 0.36 - 0.09, -0.62, 2.55 + (i == 0 ? 0.2 : 0), i * 0.36 + 0.09, -0.36, 2.75 + (i == 0 ? 0.2 : 0), "quartz_block");
		}
		rig.pair(g[EYES], 0.92, 0.22, 0.72, 1.06, 0.56, 1.14, lead ? "redstone_block" : EMBER);
		int j = g[JAW];
		rig.box(j, -0.42, -0.36, 0.0, 0.42, 0.0, 2.5, BONE);
		rig.pair(j, 0.2, -0.05, 1.7, 0.36, 0.2, 2.3, "quartz_block");
		// the antlers: iron, grown wrong: back, out and up, the tines all to the front
		int a = g[ANTLER];
		double s = lead ? 1.18 : 1;
		String horn = "raw_iron_block";
		rig.pair(a, 0.32, 0.8, -0.35, 0.72, 1.9 * s, 0.05, horn);
		rig.pair(a, 0.6 * s, 1.7 * s, -0.75, 1.5 * s, 2.1 * s, -0.3, horn);
		rig.pair(a, 1.3 * s, 1.85 * s, -0.95, 1.72 * s, 3.7 * s, -0.5, horn);
		rig.pair(a, 1.55 * s, 3.5 * s, -1.15, 2.45 * s, 3.88 * s, -0.7, horn);
		rig.pair(a, 2.25 * s, 3.6 * s, -1.2, 2.62 * s, 5.5 * s, -0.8, horn);
		rig.pair(a, 1.85 * s, 5.2 * s, -1.1, 2.4 * s, 5.52 * s, -0.75, horn);
		rig.pair(a, 1.72 * s, 5.3 * s, -1.05, 2.0 * s, 6.5 * s, -0.8, horn);
		rig.pair(a, 1.38 * s, 2.5 * s, -0.7, 1.66 * s, 2.8 * s, 1.1, horn);
		rig.pair(a, 1.4 * s, 2.6 * s, 0.85, 1.64 * s, 3.5 * s, 1.1, horn);
		rig.pair(a, 2.3 * s, 4.3 * s, -0.95, 2.56 * s, 4.56 * s, 0.55, horn);
		rig.pair(a, 2.32 * s, 4.4 * s, 0.32, 2.54 * s, 5.1 * s, 0.55, horn);
		rig.pair(a, 0.4, 1.0, -0.1, 0.64, 1.24, 1.5, horn);
		rig.pair(a, 0.42, 1.1, 1.26, 0.62, 1.75, 1.5, horn);
		for (int e = 0; e < 2; e++) {
			double x = e == 0 ? 1 : -1;
			rig.box(g[EAR + e], x * 0.0, -0.18, -0.3, x * 1.35, 0.24, 0.3, hide);
			rig.box(g[EAR + e], x * 0.2, -0.1, 0.12, x * 1.1, 0.16, 0.36, PALE);
		}
		rig.box(g[TAIL], -0.36, -0.3, -1.3, 0.36, 0.2, 0.2, hide);
		rig.box(g[TAIL], -0.26, -0.42, -1.55, 0.26, 0.02, -0.4, FUR);
		// the legs: three lengths each, thin, all bone and sinew under the knee, iron-shod
		for (int l = 0; l < 4; l++) {
			int f = g[LEGS + l * 3], m = g[LEGS + l * 3 + 1], b = g[LEGS + l * 3 + 2];
			boolean fore = l < 2;
			double w = fore ? 0.52 : 0.62;
			rig.box(f, -w, -3.0, -w - (fore ? 0 : 0.35), w, 0.6, w + 0.1, hide);
			rig.box(f, -w * 0.72, -3.45, -0.42, w * 0.72, -2.7, 0.46, BONE);
			rig.box(m, -0.33, -2.9, -0.36, 0.33, 0.2, 0.36, DARK);
			rig.box(m, -0.2, -2.7, -0.5, 0.2, -0.3, 0.1, BONE);
			rig.box(m, -0.4, -3.15, -0.4, 0.4, -2.7, 0.4, DARK);
			rig.box(b, -0.27, -0.95, -0.28, 0.27, 0.15, 0.28, DARK);
			rig.pair(b, 0.03, -1.6, -0.36, 0.42, -0.85, 0.62, IRON);
			rig.pair(b, 0.06, -1.76, -0.3, 0.46, -1.5, 0.72, BLADE);
		}
		if (lead) {
			// (the nose: red, and too bright)
			rig.box(g[NOSE], -0.52, -0.36, -0.36, 0.52, 0.52, 0.5, "redstone_block");
			rig.box(g[NOSE], -0.34, -0.2, 0.42, 0.34, 0.36, 0.72, "redstone_block");
			rig.pair(g[NOSE], 0.44, -0.18, -0.2, 0.7, 0.34, 0.32, "redstone_block");
			rig.box(g[NOSE], -0.32, 0.44, -0.2, 0.32, 0.7, 0.32, "redstone_block");
		}
	}

	private static double side(double z) {
		// (the side's top: high round the back, a deep sweep down to the step, and up to the prow)
		double u = (z + 12) / 24;
		return 5.6 + 7.6 * Math.pow(Math.max(0, 1 - u * 1.7), 1.7) + 4.4 * Math.pow(Math.max(0, (u - 0.55) / 0.45), 1.9);
	}

	private void sleighBoxes() {
		int g = sleigh;
		// the runners: blades, curling up and over in front
		rig.pair(g, 4.35, 0.0, -12.5, 4.95, 0.7, 10.6, BLADE);
		rig.pair(g, 4.2, 0.6, -12.0, 5.1, 1.0, 10.9, EDGE);
		double px = 10.6, py = 0.35;
		for (int i = 1; i <= 12; i++) {
			double a = -Math.PI / 2 + i * 0.36, rr = 3.3 - i * 0.12, qx = 10.6 + Math.cos(a) * rr, qy = 3.6 + Math.sin(a) * rr;
			rig.pair(g, 4.3 + 0.02 * (i % 2), Math.min(py, qy) - 0.3, Math.min(px, qx) - 0.3, 5.0 - 0.02 * (i % 2), Math.max(py, qy) + 0.3, Math.max(px, qx) + 0.3, i > 10 ? BRASS : BLADE);
			px = qx;
			py = qy;
		}
		for (int i = 0; i < 4; i++) {
			double z = -9.5 + i * 5.6;
			rig.pair(g, 4.4, 0.9, z, 4.9, 3.4, z + 0.6, IRON);
			rig.pair(g, 3.4, 2.7, z - 0.1, 4.8, 3.3, z + 0.7, IRON);
			rig.pair(g, 4.5, 1.6, z + 0.5, 4.8, 2.0, z + 2.4, EDGE);
		}
		// the hull: its floor, its keel, its sides a plank's width at a time with a gilt rail riding along the top
		rig.box(g, -4.4, 3.0, -11.6, 4.4, 3.7, 10.2, HULL);
		rig.box(g, -1.2, 2.3, -11.0, 1.2, 3.1, 11.0, EDGE);
		for (int i = 0; i < 24; i++) {
			double z = -12 + i, t = side(z + 0.5), flare = 0.25 * Math.sin((z + 12) / 24 * Math.PI), x = 4.5 + flare;
			rig.pair(g, x, 3.0, z, x + 0.7, t, z + 1, i % 6 == 0 ? IRON : HULL);
			rig.pair(g, x - 0.16, t - 0.06, z - 0.03, x + 0.9, t + 0.42, z + 1.03, i % 6 == 0 ? GILD : EDGE);
			if (i % 6 == 3) {
				rig.pair(g, x + 0.6, t - 1.6, z + 0.2, x + 0.98, t - 0.9, z + 0.8, BRASS);
			}
			if (i % 4 == 2 && i < 20) {
				// (iron thorns out of the side)
				rig.pair(g, x + 0.6, 4.1, z + 0.25, x + 1.5, 4.6, z + 0.75, BLADE);
				rig.pair(g, x + 1.4, 4.2, z + 0.36, x + 2.1, 4.5, z + 0.64, BLADE);
			}
		}
		// the prow, and the lamps on it
		for (int i = 0; i < 5; i++) {
			double y = 3.2 + i * 1.35;
			rig.box(g, -4.6 + i * 0.12, y, 10.0 + i * 0.42, 4.6 - i * 0.12, y + 1.4, 11.2 + i * 0.42, i % 2 == 0 ? HULL : IRON);
		}
		rig.box(g, -4.5, 9.8, 11.7, 4.5, 10.35, 13.3, GILD);
		rig.box(g, -0.5, 7.0, 12.5, 0.5, 12.4, 13.5, EDGE);
		rig.box(g, -0.3, 12.2, 12.8, 0.3, 13.6, 13.6, BLADE);
		rig.pair(g, 3.4, 10.3, 12.1, 4.4, 10.6, 13.1, EDGE);
		rig.pair(g, 3.45, 12.0, 12.15, 4.35, 12.4, 13.05, EDGE);
		// the back: a tall carved board
		rig.box(g, -4.7, 3.4, -12.5, 4.7, 13.0, -11.7, HULL);
		rig.box(g, -3.4, 12.8, -12.55, 3.4, 14.4, -11.65, HULL);
		rig.box(g, -3.8, 14.2, -12.75, 3.8, 14.8, -11.45, GILD);
		rig.box(g, -1.4, 14.6, -12.5, 1.4, 15.8, -11.7, EDGE);
		rig.pair(g, 4.1, 12.8, -12.7, 5.0, 14.2, -11.5, EDGE);
		// the box he drives from
		rig.box(g, -3.7, 3.6, 2.6, 3.7, 4.4, 4.0, IRON);
		rig.box(g, -3.9, 3.5, -4.4, 3.9, 6.6, -2.4, COAT2);
		// the engine: a furnace hung on the back, two stacks
		int e = engine;
		rig.box(e, -2.6, -2.2, -1.2, 2.6, 2.2, 1.6, "polished_blackstone_bricks");
		rig.box(e, -1.7, -1.5, -1.5, 1.7, 1.3, -1.0, "magma_block");
		rig.pair(e, 0.35, -1.7, -1.75, 0.6, 1.5, -1.4, EDGE);
		rig.pair(e, 1.15, -1.7, -1.75, 1.4, 1.5, -1.4, EDGE);
		rig.pair(e, 2.4, -0.4, -1.0, 3.6, 0.8, 0.2, "cut_copper");
		rig.pair(e, 2.9, 0.6, -0.9, 3.9, 5.2, 0.1, "cut_copper");
		rig.pair(e, 2.7, 5.0, -1.1, 4.1, 5.7, 0.3, EDGE);
		// the sack: slumped, roped, its mouth open on what is in it
		int s = sack;
		rig.box(s, -3.6, 0.0, -3.2, 3.6, 5.6, 3.0, "brown_terracotta");
		rig.box(s, -3.95, 0.6, -2.6, 3.95, 4.4, 2.4, "brown_terracotta");
		rig.box(s, -3.0, 5.2, -2.8, 3.0, 7.6, 2.4, "brown_terracotta");
		rig.box(s, -3.3, 7.2, -3.0, 3.3, 8.1, 2.7, COAT);
		rig.box(s, -3.15, 4.9, -3.35, 3.15, 5.4, 3.12, "raw_gold_block");
		rig.box(s, -2.5, 7.6, -2.3, -0.2, 9.6, -0.1, "green_concrete");
		rig.box(s, -1.6, 7.6, -2.36, -1.1, 9.68, -0.04, "red_concrete");
		rig.box(s, 0.2, 7.6, -1.6, 2.6, 10.4, 0.8, "red_concrete");
		rig.box(s, 1.15, 7.6, -1.66, 1.65, 10.48, 0.86, BRASS);
		rig.box(s, -1.9, 7.6, 0.2, 0.0, 9.0, 2.0, "white_concrete");
		rig.box(s, -1.2, 7.6, 0.14, -0.8, 9.08, 2.06, "red_concrete");
	}

	private void santaBoxes() {
		int g = legs;
		rig.pair(g, 0.5, 0.0, -1.0, 2.6, 3.4, 1.1, "black_concrete");
		rig.pair(g, 0.4, 0.0, -1.1, 2.7, 1.3, 2.0, LEATHER);
		rig.pair(g, 0.35, 3.0, -1.2, 2.8, 3.8, 1.3, FUR);
		rig.pair(g, 0.6, 3.6, -0.95, 2.6, 5.8, 1.05, COAT);
		// the coat: hips and belly, a belt as wide as a hand is long
		g = pelvis;
		rig.box(g, -3.1, -1.4, -2.0, 3.1, 1.2, 2.3, COAT);
		rig.box(g, -3.3, -2.0, -2.2, 3.3, -1.1, 2.6, "gray_wool");
		rig.box(g, -3.2, 0.9, -2.1, 3.2, 2.1, 2.75, LEATHER);
		rig.box(g, -0.95, 0.75, 2.5, 0.95, 2.25, 3.05, BRASS);
		rig.box(g, -0.55, 1.1, 2.9, 0.55, 1.9, 3.12, LEATHER);
		g = tails;
		rig.pair(g, 0.2, -4.6, -0.5, 3.0, 0.2, 0.2, COAT);
		rig.pair(g, 0.15, -5.3, -0.7, 3.1, -4.4, 0.35, "gray_wool");
		g = chest;
		rig.box(g, -2.95, 0.0, -1.9, 2.95, 2.8, 2.6, COAT);
		rig.box(g, -3.5, 2.4, -2.1, 3.5, 6.3, 2.2, COAT);
		rig.box(g, -2.6, 6.0, -1.7, 2.6, 6.9, 1.7, COAT);
		rig.box(g, -0.7, 0.0, 2.3, 0.7, 6.0, 2.85, "gray_wool");
		rig.box(g, -2.3, 6.1, -2.0, 2.3, 7.4, 2.3, FUR);
		rig.box(g, -2.9, 5.7, -2.35, 2.9, 6.6, -1.2, FUR);
		rig.pair(g, 2.6, 5.0, -1.9, 4.7, 6.9, 1.9, IRON);
		rig.pair(g, 2.9, 6.6, -1.4, 4.4, 7.3, 1.4, EDGE);
		rig.pair(g, 3.4, 7.1, -0.4, 3.9, 8.5, 0.1, BLADE);
		rig.pair(g, 4.3, 6.3, -0.4, 5.6, 6.8, 0.1, BLADE);
		for (int i = 0; i < 4; i++) {
			// (a chain slung over the shoulder)
			rig.box(g, -2.8 + i * 1.4, 0.7 + i * 1.45, 2.3, -1.9 + i * 1.4, 2.0 + i * 1.45, 3.0, EDGE);
		}
		g = head;
		rig.box(g, -1.7, 0.0, -1.6, 1.7, 3.3, 1.6, SKIN);
		rig.box(g, -1.8, 2.1, 1.2, 1.8, 2.75, 2.1, FUR);
		rig.pair(g, 0.25, 1.2, 1.4, 1.4, 1.75, 1.85, SKIN);
		rig.box(g, -0.42, 0.75, 1.5, 0.42, 1.9, 2.45, "terracotta");
		rig.box(g, -1.95, 0.1, -1.0, 1.95, 1.8, 1.1, FUR);
		rig.box(g, -1.75, 0.0, -1.85, 1.75, 2.6, -1.3, FUR);
		rig.pair(g, 0.1, 0.35, 1.6, 1.6, 0.95, 2.35, FUR);
		rig.pair(g, 1.3, 0.05, 1.5, 2.2, 0.6, 2.15, FUR);
		rig.pair(eyes, 0.55, 1.72, 1.5, 1.15, 2.06, 1.92, EMBER);
		rig.box(jaw, -1.3, -0.9, 0.2, 1.3, 0.3, 1.9, FUR);
		g = beard;
		rig.box(g, -1.9, -1.8, -0.2, 1.9, 0.4, 1.5, FUR);
		rig.box(g, -1.55, -3.3, 0.0, 1.55, -1.5, 1.35, FUR);
		rig.box(g, -1.05, -4.7, 0.15, 1.05, -3.0, 1.15, FUR);
		rig.box(g, -0.55, -5.8, 0.25, 0.55, -4.4, 0.95, "gray_wool");
		rig.pair(g, 1.5, -2.6, 0.1, 2.05, -0.4, 1.2, "gray_wool");
		g = hat;
		rig.box(g, -2.15, -0.5, -2.1, 2.15, 0.75, 2.1, FUR);
		rig.box(g, -1.85, 0.5, -1.8, 1.85, 2.0, 1.8, COAT);
		rig.box(g, -1.5, 1.8, -1.6, 1.5, 3.2, 1.35, COAT);
		g = tip;
		rig.box(g, -1.15, -0.2, -1.1, 1.15, 1.6, 1.0, COAT);
		rig.box(g, -0.8, 1.4, -0.9, 0.8, 3.0, 0.6, COAT);
		rig.box(g, -0.5, 2.8, -0.7, 0.5, 4.2, 0.3, COAT);
		rig.box(g, -0.85, 4.0, -1.1, 0.85, 5.7, 0.6, BLADE);
		rig.box(g, -1.3, 4.65, -0.4, 1.3, 5.05, 0.0, BLADE);
		rig.box(g, -0.2, 3.7, -0.45, 0.2, 6.2, -0.05, BLADE);
		rig.box(g, -0.2, 4.65, -1.6, 0.2, 5.05, 1.1, BLADE);
		for (int a = 0; a < 2; a++) {
			int u = arm[a * 3], f = arm[a * 3 + 1], h = arm[a * 3 + 2];
			double x = a == 0 ? -1 : 1;
			rig.box(u, -1.15, -4.2, -1.15, 1.15, 0.8, 1.15, COAT);
			rig.box(u, -0.95, -4.7, -0.95, 0.95, -3.9, 0.95, COAT);
			rig.box(f, -1.05, -3.4, -1.05, 1.05, 0.4, 1.05, COAT);
			rig.box(f, -1.35, -4.2, -1.35, 1.35, -3.1, 1.35, FUR);
			rig.box(h, -0.85, -1.5, -0.95, 0.85, 0.2, 0.95, IRON);
			rig.box(h, -0.95, -0.5, -1.05, 0.95, 0.05, 1.05, EDGE);
			for (int i = 0; i < 4; i++) {
				rig.box(h, -0.75, -2.5, -0.92 + i * 0.48, 0.1, -1.3, -0.54 + i * 0.48, IRON);
				rig.box(h, -0.5, -2.9, -0.88 + i * 0.48, 0.42, -2.35, -0.58 + i * 0.48, BLADE);
			}
			rig.box(h, -0.3 * x - 0.35, -1.9, 0.8, -0.3 * x + 0.35, -0.7, 1.45, IRON);
		}
	}

	private void lastBoxes() {
		// a bauble the size of a house, riveted: a red shell, a gold band round it, ribs of iron, a cap, and a bomb's fins on top
		int g = last;
		java.util.Map<Integer, double[]> rows = new java.util.TreeMap<>();
		for (int y = -7; y <= 7; y++) {
			for (int z = -7; z <= 7; z++) {
				double w = 7.35 * 7.35 - y * y - z * z;
				if (w < 0) {
					continue;
				}
				int x = (int) Math.floor(Math.sqrt(w));
				// (only the shell: what shows)
				double in = 6.0 * 6.0 - y * y - z * z;
				int xi = in < 0 ? -1 : (int) Math.floor(Math.sqrt(in));
				String c = Math.abs(y) == 0 ? GILD : z == 0 ? "gold_block" : (y == 3 || y == -3) ? IRON : "red_glazed_terracotta".isEmpty() ? "" : "red_concrete";
				if (xi < 0) {
					rig.box(g, -x - 0.5, y - 0.5, z - 0.5, x + 0.5, y + 0.5, z + 0.5, c);
				} else {
					rig.pair(g, xi + 0.5, y - 0.5, z - 0.5, x + 0.5, y + 0.5, z + 0.5, c);
				}
			}
		}
		rig.box(g, -2.6, 7.2, -2.6, 2.6, 8.7, 2.6, EDGE);
		rig.box(g, -1.7, 8.5, -1.7, 1.7, 9.7, 1.7, BRASS);
		for (int i = 0; i < 4; i++) {
			// (the fins stand out from the cap, a bomb's, and a ring joins them)
			double x = i == 0 ? 1 : i == 1 ? -1 : 0, z = i == 2 ? 1 : i == 3 ? -1 : 0;
			rig.box(g, Math.min(x * 1.6, x * 5.2) - (x == 0 ? 0.3 : 0), 7.9, Math.min(z * 1.6, z * 5.2) - (z == 0 ? 0.3 : 0), Math.max(x * 1.6, x * 5.2) + (x == 0 ? 0.3 : 0), 12.6,
					Math.max(z * 1.6, z * 5.2) + (z == 0 ? 0.3 : 0), IRON);
		}
		rig.pair(g, 4.7, 11.0, -5.2, 5.3, 12.4, 5.2, BLADE);
		rig.box(g, -4.7, 11.0, 4.7, 4.7, 12.4, 5.3, BLADE);
		rig.box(g, -4.7, 11.0, -5.3, 4.7, 12.4, -4.7, BLADE);
		// (the bow)
		rig.pair(g, 0.4, 9.6, -0.5, 1.6, 10.6, 0.5, "gold_block");
		rig.pair(g, 1.4, 10.3, -0.5, 3.0, 11.3, 0.5, "gold_block");
		rig.pair(g, 0.6, 11.0, -0.5, 1.9, 12.0, 0.5, "gold_block");
	}

	// ==== the poses ====

	private static final class At {
		final Vector3f p = new Vector3f();
		final Quaternionf q = new Quaternionf();

		At() {}

		At(At o) {
			p.set(o.p);
			q.set(o.q);
		}

		/** A joint of this one: at (x, y, z) in its axes, turned by pitch (nose down +), yaw (to its left +) and roll, in degrees. */
		At joint(double x, double y, double z, double pitch, double yaw, double roll) {
			At a = new At(this);
			a.p.add(q.transform(new Vector3f((float) x, (float) y, (float) z)));
			a.q.rotateY((float) Math.toRadians(yaw)).rotateX((float) Math.toRadians(pitch)).rotateZ((float) Math.toRadians(roll));
			return a;
		}

		double[] point(double x, double y, double z) {
			Vector3f v = q.transform(new Vector3f((float) x, (float) y, (float) z)).add(p);
			return new double[] {v.x, v.y, v.z};
		}
	}

	private void set(int g, At a, double glow) {
		int o = g * 8;
		poses[o] = a.p.x;
		poses[o + 1] = a.p.y;
		poses[o + 2] = a.p.z;
		poses[o + 3] = a.q.x;
		poses[o + 4] = a.q.y;
		poses[o + 5] = a.q.z;
		poses[o + 6] = a.q.w;
		poses[o + 7] = (float) glow;
	}

	private void hide(int g) {
		java.util.Arrays.fill(poses, g * 8, g * 8 + 8, 0f);
	}

	/** A closed smooth curve through six even marks. */
	static double cycle(double[] k, double u) {
		u = (u - Math.floor(u)) * 6;
		int i = (int) u;
		double f = u - i, a = k[(i + 5) % 6], b = k[i % 6], c = k[(i + 1) % 6], d = k[(i + 2) % 6];
		// (a uniform cubic B-spline, sharpened back towards its marks: no corner in the speed either)
		double w0 = (1 - f) * (1 - f) * (1 - f) / 6, w3 = f * f * f / 6, w1 = (3 * f * f * f - 6 * f * f + 4) / 6, w2 = 1 - w0 - w1 - w3, s = w0 * a + w1 * b + w2 * c + w3 * d;
		double m = (k[0] + k[1] + k[2] + k[3] + k[4] + k[5]) / 6;
		return m + (s - m) * 1.3;
	}

	/** Every group's pose at `t` (OrRender.GroupPose, places from the target's middle at its ground). `groundOf`: the height each thrown present lands at. */
	public float[] pose(double t, float[] throwY) {
		double thrownNow = NlClock.DROP;
		// ---- the team
		double[][] trace = new double[DEER * 2][];
		for (int i = 0; i < DEER; i++) {
			deerPose(i, t, trace);
		}
		// ---- the sleigh
		float[] sv = motion.sleigh(t);
		At s = new At();
		s.p.set(sv[0], sv[1], sv[2]);
		s.q.set(sv[3], sv[4], sv[5], sv[6]);
		set(sleigh, s, 0.03);
		double burn = 0.5 + 0.2 * NlMotion.wander(t * 5, 3, 4) + 0.35 * NlMotion.effort(t);
		At e = s.joint(0, 7.2, -14.0, 0, 0, 0);
		set(engine, e, burn);
		copy(e.point(0, 0, -1.6), furnace);
		float[] j = motion.santa(t);
		set(sack, s.joint(0, 3.7, -8.0, 0.35 * j[J_HAT_FORE] * 0.2, 0, -0.3 * j[J_HAT_SIDE]), 0);
		// ---- the slung present, or it falling
		At hang = s.joint(0, 5.0, -1.0, 0, 0, 0);
		At bomb = new At();
		if (t < thrownNow) {
			bomb = slung(sv, hang);
			set(last, bomb, 0.04);
		} else if (t < NlClock.HIT) {
			bomb = falling(t);
			double heat = NlMotion.step(NlClock.DROP + 1.2, NlClock.HIT, t);
			set(last, bomb, 0.04 + 0.5 * heat);
		} else {
			hide(last);
		}
		copy(new double[] {bomb.p.x, bomb.p.y, bomb.p.z}, lastAt);
		// ---- Santa
		At seat = s.joint(0, 3.7 + j[J_LIFT], -0.6, 0, 0, 0);
		set(legs, seat, 0);
		At pel = seat.joint(0, 6.6, j[J_SHIFT], 0.35 * j[J_BEND], -0.25 * j[J_TWIST], 0.4 * j[J_SIDE]);
		set(pelvis, pel, 0);
		set(tails, pel.joint(0, 0, -2.1, j[J_TAILS], 0, 0), 0);
		double breath = 0.07 * Math.sin(t * 2.3);
		At ch = pel.joint(0, 2.05 + breath, 0, 0.65 * j[J_BEND], -0.75 * j[J_TWIST], 0.6 * j[J_SIDE]);
		set(chest, ch, 0);
		// (his head holds its line as his chest turns under it)
		At hd = ch.joint(0, 7.0, 0.3, j[J_HEAD_PITCH] - 0.6 * j[J_BEND], j[J_HEAD_YAW] + 0.8 * j[J_TWIST], -0.6 * j[J_SIDE]);
		set(head, hd, 0);
		set(eyes, hd, 1.3 + 0.3 * NlMotion.wander(t * 3, 5, 6));
		At jw = hd.joint(0, 0.5, 0.0, Math.max(0, j[J_JAW]), 0, 0);
		set(jaw, jw, 0);
		set(beard, jw.joint(0, -0.5, 1.1, -j[J_BEARD] * 0.8, 0, 0), 0);
		At ht = hd.joint(0, 3.1, 0, 0.35 * j[J_HAT_FORE], 0, 0.4 * j[J_HAT_SIDE]);
		set(hat, ht, 0);
		set(tip, ht.joint(0, 3.0, -0.1, 1.5 * j[J_TIP_FORE] - 8, 0, 1.2 * j[J_TIP_SIDE]), 0);
		At[] hands = new At[2];
		for (int a = 0; a < 2; a++) {
			// (0 the right arm, at -x: it throws; 1 the left)
			double x = a == 0 ? -1 : 1;
			int k = a == 0 ? J_R_SWING : J_L_SWING;
			At u = ch.joint(x * 4.55, 5.4, 0, -j[k], 0, x * j[k + 1]);
			set(arm[a * 3], u, 0);
			At f = u.joint(0, -4.3, 0, -Math.max(2, j[k + 2]), 0, 0);
			set(arm[a * 3 + 1], f, 0);
			At h = f.joint(0, -4.0, 0, -0.18 * j[k + 2] - 4, x * 12, 0);
			set(arm[a * 3 + 2], h, 0);
			hands[a] = h;
		}
		copy(hands[0].point(0, -3.6, 0), hand);
		hide(held);
		for (int i = 0; i < thrown.length; i++) {
			gift(i, t, hands[0], throwY);
		}
		At reins = hands[1];
		traces(t, new Links(trace, s, bomb, hang, sv, reins));
		return poses;
	}

	private static void copy(double[] a, double[] b) {
		System.arraycopy(a, 0, b, 0, 3);
	}

	/** How far through its firing deer `i` is: 0 cold, up to 1 as it fires, cooling after. */
	private double heat(int i, double t) {
		double h = 0;
		for (int r = 0; r < 3; r++) {
			NlBeams.Cut c = NlBeams.cut(motion.geo, r, i);
			double on = c.t0() - (i == 0 ? 0 : 0.55), off = c.t1() + 0.12;
			h = Math.max(h, t < on ? NlMotion.step(on - 1.15 - 0.2 * mhOf(i, r), on, t) : t < off ? 1 : Math.exp(-(t - off) * 1.15));
		}
		return h < 0.004 ? 0 : h;
	}

	private static double mhOf(int i, int r) {
		return dev.orbital.util.RustMath.mh(i, r + 5, 0xb1);
	}

	private void deerPose(int i, double t, double[][] trace) {
		float[] d = motion.deer(i, t);
		int g = deer[i];
		double ph = d[7], e = d[8], w = 2 * Math.PI * ph, gl = Math.max(0, Math.min(1, d[14])), go = 1 - gl;
		At b = new At();
		b.p.set(d[0], d[1], d[2]);
		b.q.set(d[3], d[4], d[5], d[6]);
		double hot = heat(i, t);
		charge[i] = hot;
		double[] mark = NlBeams.at(motion.geo, i, t);
		// (the whole body rocks: up off the hind legs, down onto the fore, the back bending and stretching under it)
		double run = 1 - 0.72 * gl, bob = run * (0.62 * Math.sin(w - 2.2) + 0.16 * Math.sin(2 * w - 0.6)), rock = run * (-5.5 * Math.sin(w - 0.7) - 1.2 * Math.sin(2 * w + 0.4)), flex = run * (9 + 4 * e) * Math.sin(w + 0.3) - 5 * gl;
		// (the recoil of its own beam)
		double kick = mark == null ? 0 : mark[2] * (0.6 * Math.sin(t * 71 + i) + 0.4 * Math.sin(t * 113 + 2 * i));
		At mid = b.joint(0, 7.6 + bob - 9.3, 0, rock + 5.5 * e + kick, 0, 0.8 * Math.sin(w + 1.2));
		At ch = mid.joint(0, 0, -0.3, 0.55 * flex, 0, 0), ru = mid.joint(0, 0, -0.2, -0.75 * flex, 0, 0);
		double grow = i == 0 ? 1.0 : 1.0;
		set(g + CHEST, ch, 0);
		set(g + RUMP, ru, 0);
		// ---- the neck and head: it reaches with the stride, sinks under the load, and comes round and down onto its mark as it charges
		double nod = d[9], turn = d[10], low = 15 * e - 4;
		double np = -42 + low + 0.55 * nod - 0.4 * (rock + 0.55 * flex), hp = 50 - 0.4 * low + 0.35 * nod;
		double[] look = aim(i, t);
		double down = look[0], round = look[1], q = look[2];
		At n1 = ch.joint(0, 0.75, 4.0, np * (1 - q) + q * (-34 + 0.45 * down), 0.35 * turn * (1 - q) + 0.3 * round * q, 0);
		set(g + NECK, n1, 0);
		At n2 = n1.joint(0, 0.05, 2.3, -9 + 0.3 * nod + 6 * q, 0.35 * turn * (1 - q) + 0.35 * round * q, 0);
		set(g + NECK2, n2, 0);
		At hd = n2.joint(0, 0.15, 2.1, hp * (1 - q) + q * (30 + 0.45 * down) + kick * 0.7, 0.3 * turn * (1 - q) + 0.35 * round * q, 0);
		set(g + HEAD, hd, 0);
		double flick = 0.9 + 0.1 * Math.sin(t * 47 + i * 2.1);
		set(g + ANTLER, hd, 0.02 + (i == 0 ? 0.4 : 1.25) * hot * hot * flick);
		set(g + EYES, hd, 1.1 + 1.4 * hot);
		set(g + JAW, hd.joint(0, -0.45, 0.8, 5 + 9 * e + 4 * Math.max(0, Math.sin(w + 0.8)) + 15 * q, 0, 0), 0);
		for (int k = 0; k < 2; k++) {
			double x = k == 0 ? 1 : -1;
			set(g + EAR + k, hd.joint(x * 0.72, 0.62, -0.2, 0, x * (24 + 22 * q + 0.5 * d[11]), x * (20 - 0.9 * d[11] - 24 * q)), 0);
		}
		set(g + TAIL, ru.joint(0, 0.9, -4.45, 24 - d[12], 0.4 * d[12], 0), 0);
		if (i == 0) {
			set(g + NOSE, hd.joint(0, 0.02, 3.9, 0, 0, 0), 0.9 + 0.2 * Math.sin(t * 4.1) + 1.1 * hot);
			copy(hd.point(0, 0.05, 4.7), from[0]);
		} else {
			hide(g + NOSE);
			copy(hd.point(0, 3.1, 1.3), from[i]);
		}
		// ---- the legs
		double far = 1 + 0.16 * e + 0.2 * Math.max(0, b.q.transform(new Vector3f(0, 0, 1)).y);
		for (int l = 0; l < 4; l++) {
			boolean fore = l < 2;
			double x = (l & 1) == 0 ? 1 : -1, p = ph - LANDS[l] - 0.012 * NlMotion.wander(t * 0.9, 7, i * 4 + l);
			int k = fore ? 0 : 3;
			double a = cycle(GAIT[k], p) * far, m = cycle(GAIT[k + 1], p), f = cycle(GAIT[k + 2], p);
			// (gliding: the forelegs folded up under the chest, the hind ones trailed out behind, all of them giving with the air)
			double give = 5 * NlMotion.wander(t * 1.3, 9, i * 4 + l);
			a = a * go + gl * (fore ? 27 + give : -31 + give);
			m = m * go + gl * (fore ? -84 - 1.6 * give : -7 + give);
			f = f * go + gl * (fore ? -36 : 8);
			At up = fore ? ch.joint(x * 0.95, -0.9, 3.5, -a - 0.3 * rock, 0, x * 3) : ru.joint(x * 0.92, -0.75, -3.1, -a - 0.3 * rock - 8, 0, x * 4);
			set(g + LEGS + l * 3, up, 0);
			// (the knee folds the foot back, so does the stifle; the hock opens it forward again)
			At lo = up.joint(0, -3.1, 0, fore ? -m : 26 - m * 0.95, 0, 0);
			set(g + LEGS + l * 3 + 1, lo, 0);
			set(g + LEGS + l * 3 + 2, lo.joint(0, -3.0, 0, fore ? -f : -18 - f * 0.9, 0, 0), 0);
		}
		trace[i * 2] = ch.point(1.95, -0.2, 3.7);
		trace[i * 2 + 1] = ch.point(-1.95, -0.2, 3.7);
	}

	private static final int AIM = 120;
	private final float[][] aims = new float[DEER][];

	/** How far down and round deer `i` holds its head to its mark, and how much it does (0 its own gait, 1 the mark): sprung, so it comes round onto it and lets it go. */
	private double[] aim(int i, double t) {
		if (aims[i] == null) {
			int n = (int) (NlClock.LEN * AIM) + 2;
			float[] a = new float[n * 3];
			double[] x = {25, 0, 0}, v = new double[3], w = {13, 13, 9}, z = {0.8, 0.8, 1};
			for (int k = 0; k < n; k++) {
				double s = (double) k / AIM, want = 0, down = x[0], round = x[1];
				// (from a second before its first shot: where that will be, then where it is)
				for (int r = 0; r < 3; r++) {
					NlBeams.Cut c = NlBeams.cut(motion.geo, r, i);
					double on = c.t0() - (i == 0 ? 0 : 0.54);
					if (s > on - 0.95 && s < c.t1() + 0.1) {
						double[] to = NlBeams.at(motion.geo, i, Math.max(on + 0.01, s));
						float[] d = motion.deer(i, s);
						if (to != null) {
							Vector3f u = new Quaternionf(d[3], d[4], d[5], d[6]).conjugate().transform(new Vector3f((float) (to[0] - d[0]), -d[1], (float) (to[1] - d[2])));
							down = Math.max(5, Math.min(68, Math.toDegrees(Math.atan2(-u.y, Math.hypot(u.x, u.z)))));
							round = Math.max(-40, Math.min(40, Math.toDegrees(Math.atan2(u.x, Math.max(12, u.z)))));
							want = 1;
						}
					}
				}
				double[] mark = {down, round, want};
				for (int h = 0; h < 4; h++) {
					for (int m = 0; m < 3; m++) {
						v[m] += (w[m] * w[m] * (mark[m] - x[m]) - 2 * z[m] * w[m] * v[m]) / (4.0 * AIM);
						x[m] += v[m] / (4.0 * AIM);
					}
				}
				for (int m = 0; m < 3; m++) {
					a[k * 3 + m] = (float) x[m];
				}
			}
			aims[i] = a;
		}
		double f = Math.max(0, Math.min(NlClock.LEN, t)) * AIM;
		int k = Math.min((int) f, aims[i].length / 3 - 2);
		double u = f - k;
		double[] out = new double[3];
		for (int m = 0; m < 3; m++) {
			out[m] = aims[i][k * 3 + m] * (1 - u) + aims[i][k * 3 + 3 + m] * u;
		}
		return out;
	}

	private static At slung(float[] sv, At hang) {
		return hang.joint(0, 0, 0, -Math.toDegrees(sv[8]), 0, Math.toDegrees(sv[7])).joint(0, -19.0, 0, 0, 0, 0);
	}

	/** Where the last present is as it falls: let go with the speed it had, that speed blown out of it, down onto the burst at NlClock.HIT. */
	private At falling(double t) {
		double t0 = NlClock.DROP, T = NlClock.HIT - t0, u = t - t0, h = 0.02;
		float[] a = motion.sleigh(t0), b = motion.sleigh(t0 - h);
		At p0 = slung(a, seat(a)), p1 = slung(b, seat(b));
		double[] v = {(p0.p.x - p1.p.x) / h, (p0.p.y - p1.p.y) / h, (p0.p.z - p1.p.z) / h};
		double k = NlGeo.lastDrag(p0.p.x, p0.p.z, v[0], v[2], T), e = (1 - Math.exp(-k * u)) / k, eT = (1 - Math.exp(-k * T)) / k, s = NlTable.eased(u) / NlTable.eased(T);
		At o = new At();
		// (what little it would still miss by is in the push it leaves with: nothing turns it once it falls)
		double rx = -(p0.p.x + v[0] * eT), rz = -(p0.p.z + v[2] * eT), fall = 2 * (p0.p.y + v[1] * T - NlClock.BURST) / (T * T);
		o.p.set((float) (p0.p.x + v[0] * e + rx * s), (float) (p0.p.y + v[1] * u - fall * u * u / 2), (float) (p0.p.z + v[2] * e + rz * s));
		// (it tips off its chains, swings past upright, and steadies nose down on its fins, turning slowly)
		double settle = Math.exp(-u * 1.15) * Math.cos(u * 3.4);
		o.q.set(new Quaternionf().slerp(new Quaternionf(p0.q), (float) Math.max(-0.4, Math.min(1, settle)))).premul(new Quaternionf().rotateY((float) (0.3 * u * u)));
		o.q.normalize();
		return o;
	}

	private static At seat(float[] sv) {
		At s = new At();
		s.p.set(sv[0], sv[1], sv[2]);
		s.q.set(sv[3], sv[4], sv[5], sv[6]);
		return s.joint(0, 5.0, -1.0, 0, 0, 0);
	}

	private final double[][] off = new double[NlClock.THROWS.length][];
	private final double[][] flung = new double[NlClock.THROWS.length][];
	private final Quaternionf[] offQ = new Quaternionf[NlClock.THROWS.length];

	/** The way each leaves his hand: upwards (blocks a second) and what pulls it down; and its spin, about an axis (radians a second). */
	private final double[] up = new double[NlClock.THROWS.length], pull = new double[NlClock.THROWS.length];
	private final Vector3f[] spin = new Vector3f[NlClock.THROWS.length];

	/**
	 * Where thrown present `i` falls, `u` seconds from his hand: nothing carries or steers it once it is let go but the speed it leaves with, the air's
	 * hold on it, and its weight. It leaves at his hand's own speed, and NlClock.THROWS has what his arm gives each, so it comes down about where it
	 * should; what is left (more for a player far off) leans on it steadily all the way down, as a wind would, and never as it leaves.
	 */
	private double[] way(int i, double u) {
		float[] th = NlClock.THROWS[i];
		double[] l = motion.geo.lands(i), a = off[i];
		double T = th[1] - th[0], c = NlGeo.carried(u), e = NlGeo.carried(T), w = (u / T) * (u / T);
		return new double[] {a[0] + flung[i][0] * c + (l[0] - a[0] - flung[i][0] * e) * w, a[1] + up[i] * u - pull[i] * u * u / 2,
				a[2] + flung[i][2] * c + (l[1] - a[2] - flung[i][2] * e) * w};
	}

	/** How far from its place present `i` would come down with nothing leaning on it, for the tests. */
	public double missed(int i) {
		double[] l = motion.geo.lands(i);
		double e = NlGeo.carried(NlClock.THROWS[i][1] - NlClock.THROWS[i][0]);
		return Math.hypot(l[0] - off[i][0] - flung[i][0] * e, l[1] - off[i][2] - flung[i][2] * e);
	}

	/** What pulls present `i` down (blocks a second, a second). */
	public double pull(int i) {
		return pull[i];
	}

	/** Thrown present `i`: in his hand from the sack, then thrown, turning, down onto its place. */
	private void gift(int i, double t, At h, float[] throwY) {
		float[] th = NlClock.THROWS[i];
		if (t < th[0] - 0.8 || t > th[1]) {
			hide(thrown[i]);
			return;
		}
		if (t < th[0]) {
			At a = h.joint(0, -3.9, 0.3, 0, 0, 0);
			set(thrown[i], a, 0.05);
			return;
		}
		if (off[i] == null) {
			// (from where his hand is as it opens, worked out once)
			off[i] = new double[3];
			flung[i] = new double[3];
			offQ[i] = new Quaternionf();
			int o = thrown[i] * 8;
			double h1 = 0.012;
			pose(th[0] - 1e-4 - h1, throwY);
			double[] was = {poses[o], poses[o + 1], poses[o + 2]};
			Quaternionf wasQ = new Quaternionf(poses[o + 3], poses[o + 4], poses[o + 5], poses[o + 6]);
			pose(th[0] - 1e-4, throwY);
			for (int k = 0; k < 3; k++) {
				off[i][k] = poses[o + k];
				flung[i][k] = (poses[o + k] - was[k]) / h1;
			}
			double T = th[1] - th[0], y1 = (Float.isNaN(throwY[i]) ? 0 : throwY[i]) + gifts[i].middle, fall = off[i][1] - y1;
			pull[i] = Math.max(30, Math.min(125, 2 * (flung[i][1] * T + fall) / (T * T)));
			up[i] = pull[i] * T / 2 - fall / T;
			// (it goes on turning as his hand turned it, no faster than a thing that heavy would)
			Quaternionf d = new Quaternionf(poses[o + 3], poses[o + 4], poses[o + 5], poses[o + 6]).mul(wasQ.conjugate());
			if (d.w < 0) {
				d.set(-d.x, -d.y, -d.z, -d.w);
			}
			double l = Math.sqrt(d.x * d.x + d.y * d.y + d.z * d.z), rate = 2 * Math.atan2(l, d.w) / h1;
			spin[i] = l < 1e-6 ? new Vector3f(1, 0, 0) : new Vector3f(d.x, d.y, d.z).normalize();
			spin[i].mul((float) Math.max(2.5, Math.min(6.5, rate)));
			offQ[i].set(poses[o + 3], poses[o + 4], poses[o + 5], poses[o + 6]);
			pose(t, throwY);
			return;
		}
		double T = th[1] - th[0], u = t - th[0];
		At o = new At();
		double[] at = way(i, u);
		o.p.set((float) at[0], (float) at[1], (float) at[2]);
		double s = spin[i].length();
		Vector3f axis = new Vector3f(spin[i]).normalize();
		if (i == NlClock.DUD) {
			// (it comes down square on its base, as its blocks are laid: the turn it left the hand with is given up on the way, its own runs out as it lands)
			Quaternionf left = new Quaternionf().rotateAxis((float) (s * T), axis).mul(offQ[i]);
			o.q.rotateAxis((float) (-s * (T - u)), axis).mul(new Quaternionf().slerp(left, (float) (1 - NlMotion.step(0, 0.7, u / T))));
		} else {
			o.q.rotateAxis((float) (s * u), axis).mul(offQ[i]);
		}
		set(thrown[i], o, 0.12);
	}

	private record Links(double[][] trace, At sleigh, At bomb, At hang, float[] sv, At reins) {}

	private int link;
	private final Vector3f chainLeft = new Vector3f(1, 0, 0), chainUp = new Vector3f(0, 1, 0);

	/** Poses every link of every trace, rein and sling; with no `l`, only counts them. */
	private int traces(double t, Links l) {
		link = 0;
		if (l != null) {
			l.sleigh.q.transform(chainLeft.set(1, 0, 0));
			l.sleigh.q.transform(chainUp.set(0, 1, 0));
		}
		for (int s = 0; s < 2; s++) {
			double x = s == 0 ? 1 : -1;
			// (the traces, down each side, pair to pair, and the two that run on in to the lead)
			run(l == null ? null : l.sleigh.point(x * 4.6, 5.2, 12.0), l == null ? null : l.trace[(7 + s0(s)) * 2 + s], 27, 12);
			for (int r = 3; r > 0; r--) {
				run(l == null ? null : l.trace[(2 * r - 1 + s0(s) + 2) * 2 + s - (r == 3 ? 0 : 0)], l == null ? null : l.trace[(2 * r - 1 + s0(s)) * 2 + s], 19.5, 9);
			}
			run(l == null ? null : l.trace[(1 + s0(s)) * 2 + s], l == null ? null : l.trace[s], 20.2, 9);
			// (the reins, from his fist)
			run(l == null ? null : l.reins.point(0, -2.2, 0.6), l == null ? null : l.sleigh.point(x * 1.2, 11.2, 13.4), 15.5, 8);
			run(l == null ? null : l.sleigh.point(x * 1.2, 11.2, 13.4), l == null ? null : neckOf(7 + s0(s)), 25.5, 11);
		}
		// the sling: four chains to the present's cap; let go, they lash loose and hang
		for (int c = 0; c < 4; c++) {
			double x = (c & 1) == 0 ? 1 : -1, z = c < 2 ? 1 : -1;
			if (l == null) {
				run(null, null, 10, 5);
				continue;
			}
			double[] a = l.sleigh.point(x * 3.9, 2.6, -1 + z * 6.5);
			At b = t < NlClock.DROP ? l.bomb : slung(l.sv, l.hang);
			double[] e = b.point(x * 1.7, 9.4, z * 1.7);
			double gone = t - NlClock.DROP;
			if (gone > 0) {
				double lash = Math.exp(-gone * 1.5), k = NlMotion.step(0, 0.45, gone);
				Vector3f sv = new Vector3f(l.sv[9], l.sv[10], l.sv[11]).mul(-0.022f);
				double[] free = {a[0] + sv.x + 3.4 * lash * Math.sin(gone * 9 + c), a[1] - 6.6 + 5.5 * lash * Math.cos(gone * 7.4 + c * 0.7), a[2] + sv.z + 3.4 * lash * Math.cos(gone * 8 + c * 1.9)};
				for (int m = 0; m < 3; m++) {
					e[m] += (free[m] - e[m]) * k;
				}
			}
			run(a, e, 10, 5);
		}
		return link;
	}

	private static int s0(int s) {
		// (of a pair, the deer on this side: ASIDE's odd ones are at -x)
		return s == 0 ? 1 : 0;
	}

	private double[] neckOf(int i) {
		int o = (deer[i] + NECK2) * 8;
		At a = new At();
		a.p.set(poses[o], poses[o + 1], poses[o + 2]);
		a.q.set(poses[o + 3], poses[o + 4], poses[o + 5], poses[o + 6]);
		return a.point(0, 1.0, 0.9);
	}

	/** `n` links from `a` to `b` along a hanging line `length` long: taut it is straight, slack it sags. */
	private void run(double[] a, double[] b, double length, int n) {
		if (a == null) {
			link += n;
			return;
		}
		double dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2], d = Math.sqrt(dx * dx + dy * dy + dz * dz), slack = length - d;
		double sag = 0.18 + Math.sqrt(0.375 * d * 0.5 * (slack + Math.sqrt(slack * slack + 0.6)));
		sag = Math.min(sag, 5.5);
		for (int i = 0; i < n; i++) {
			double u = (i + 0.5) / n;
			At o = new At();
			o.p.set((float) (a[0] + dx * u), (float) (a[1] + dy * u - 4 * sag * u * (1 - u)), (float) (a[2] + dz * u));
			Vector3f way = new Vector3f((float) dx, (float) (dy - 4 * sag * (1 - 2 * u)), (float) dz).normalize();
			if (n >= 8) {
				// (the traces and the reins run ahead, however slack or hard round: turned from straight ahead onto their way by the shortest turn)
				Vector3f ahead = new Vector3f(chainLeft).cross(chainUp);
				o.q.setFromNormalized(new org.joml.Matrix3f(chainLeft, chainUp, ahead)).premul(new Quaternionf().rotationTo(ahead, way));
			} else {
				// (the sling hangs: kept square to the sleigh's side, which it never runs along)
				Vector3f lf = new Vector3f(chainLeft).fma(-chainLeft.dot(way), way).normalize(), up = new Vector3f(way).cross(lf);
				o.q.setFromNormalized(new org.joml.Matrix3f(lf, up, way));
			}
			o.q.rotateZ(0.4f + 0.11f * i);
			set(links + link++, o, 0);
		}
	}

	/** Where thrown present `i` was last posed, or null where it was not drawn. */
	public double[] thrownAt(int i) {
		int o = thrown[i] * 8;
		return poses[o + 3] == 0 && poses[o + 4] == 0 && poses[o + 5] == 0 && poses[o + 6] == 0 ? null : new double[] {poses[o], poses[o + 1], poses[o + 2]};
	}

	/** How many groups there are, boxes and the like, for the log. */
	public String describe() {
		return rig.groups() + " groups, " + rig.boxes().length / 8 + " boxes, " + rig.palette().size() + " blocks";
	}
}
