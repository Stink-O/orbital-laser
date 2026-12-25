package dev.orbital.orrery;

import java.util.List;

/**
 * What the Orrery asks of the renderer: the boxes of the clockwork, where their groups are each frame, and the rubble that flies
 * on a clock: the four calls of Horizon's fork ({@code render.set-boxes}, {@code set-box-poses}, {@code set-debris},
 * {@code set-debris-clock}; its {@code orrery-engine} branch, docs/mods.md "Boxes" and "Thrown blocks"), as a Java interface.
 * <b>Frozen</b> (the stage 0 interface; the map is {@code package-info}): package D calls it ({@code OrClient}), package E
 * implements it ({@code client/render/OrGpuRender}: the box pipeline, the pose buffer, the lighting, the GPU debris), tests use
 * {@link FakeOrRender}. Plain Java, no game classes, so the data a laser works out and the calls the client makes are tested
 * without a game. Everything is called on the render thread.
 *
 * <h2>The data, as the fork takes it</h2>
 * Flat float arrays, because the numbers are large (about 2,600 boxes and 50,000 pieces) and cross the call whole:
 * <ul>
 * <li><b>palette</b> ({@link Palette}): up to {@link #MAX_PALETTE} block names as commands write them ({@code minecraft:copper_block},
 *   {@code oak_log[axis=x]}) and a tint each ({@code 0xRRGGBB} multiplied onto the block's tinted faces; 0: the block's own colour).
 *   A block that draws nothing is logged and its boxes or pieces are left out.</li>
 * <li><b>boxes</b> ({@link Box}): {@link Box#STRIDE} (8) floats each: the middle in its group's own space (x, y, z), the half sizes
 *   (x, y, z, blocks, over 0), the palette index, the group index (0 to {@link #MAX_GROUPS} - 1). At most {@link #MAX_BOXES}. Every
 *   side shows the block's texture once a block from the box's corner, so the texture moves with the box.</li>
 * <li><b>poses</b> ({@link GroupPose}): {@link GroupPose#STRIDE} (8) floats a group, group g from float 8g: its position from the
 *   anchor (x, y, z), its rotation (a quaternion x, y, z, w) and its glow (0 or more). A point p of group g is drawn at
 *   {@code anchor + position + rotate(q, p)}. A group whose quaternion is all zeros, past the end of the array, or with a NaN is
 *   not drawn: nothing shows until its group is posed.</li>
 * <li><b>pieces</b> ({@link Piece}): {@link Piece#STRIDE} (14) floats each, see there. At most {@link #MAX_PIECES}.</li>
 * </ul>
 *
 * <h2>What the engine does with them (and E must)</h2>
 * <ul>
 * <li>Boxes: drawn with the opaque geometry, depth tested and written, before the translucent terrain and the passes, which see
 *   them in their depth. Lit as the world's blocks under the open sky (night darkens them), fogged as the terrain is, shaded by
 *   the way a side faces, with smooth ambient occlusion where other boxes of the same group stand before them (a block with holes
 *   or one seen through darkens nothing), and a box of a block that gives light (a lit copper bulb, glowstone) is not darkened
 *   itself and lights the sides about it in its group (the 8 brightest at most). Nothing passes between groups. {@code glow} adds
 *   the side's own colour times it over the lit colour, and takes less fog (down to half at 1). Sides facing away are not drawn
 *   except for a block with holes (a grate, leaves, glass), whose clear pixels show the inside; a translucent block draws solid.
 *   They are only a picture: nothing collides with them. A world warp does not move them.</li>
 * <li>Debris: a piece is there while {@code born <= clock < born + life}. With drag k it is at {@code p0 + v0 e + a (t - e) / k},
 *   {@code e = (1 - exp(-k t)) / k}, {@code a = (0, -gravity, 0)}, t seconds after born ({@code p0 + v0 t + a t^2 / 2} with no
 *   drag); when its underside comes down to {@code rest} it stops there, turned as it was, and lies until its life ends; over the
 *   last 0.6 s it shrinks to nothing. A piece smaller than a block shows a window of the texture its size. Faces shaded as the
 *   world's at full sky light and fogged as the terrain is; drawn with the opaque geometry. Stop the clock, slow it or run it
 *   backwards and the pieces follow.</li>
 * </ul>
 *
 * <h2>Lifetimes (the Java port's, not the fork's)</h2>
 * The fork keeps both sets until {@code clear-post}, another dimension, leaving the world, or the mod stops. Here the owner is
 * {@code OrClient}, not the strike's picture: <b>the boxes and poses outlive the strike</b> (the wreck's gear is drawn turning
 * after the strike has ended: package B's {@code OrWreck}, package D's per-frame call), so an implementation keeps its state until
 * {@link #clear()}, which {@code OrClient} calls when another Orrery begins, the world or the dimension changes, the wreck's last
 * turn is done, or {@code /orbital stop} ends the strike. Calling {@link #setBoxes} with the same set again costs nothing but the
 * call (the fork's rule): an implementation compares and keeps its buffers.
 */
public interface OrRender {
	/** The engine's limits (the fork's); what is past them is left out and logged once. */
	int MAX_BOXES = 4096, MAX_GROUPS = 512, MAX_PALETTE = 256, MAX_PIECES = 65_536;

	/** Block names and their tints (parallel lists, {@code tints.length == blocks.size()}). */
	record Palette(List<String> blocks, int[] tints) {
		public Palette {
			if (tints.length != blocks.size()) {
				throw new IllegalArgumentException("a tint a block: " + blocks.size() + " blocks, " + tints.length + " tints");
			}
		}

		/** A palette with no tints (the plains colour, or the block's own). */
		public static Palette plain(List<String> blocks) {
			return new Palette(List.copyOf(blocks), new int[blocks.size()]);
		}

		public static final Palette EMPTY = new Palette(List.of(), new int[0]);
	}

	/**
	 * One box of {@code render.set-boxes}: the middle (x, y, z) in its group's own space, the half sizes (x, y, z), the palette
	 * index and the group's index; eight floats in that order in the flat array.
	 */
	record Box(float cx, float cy, float cz, float hx, float hy, float hz, int block, int group) {
		public static final int STRIDE = 8;

		/** Writes it as its eight floats at {@code out[at]}. */
		public void put(float[] out, int at) {
			out[at] = cx;
			out[at + 1] = cy;
			out[at + 2] = cz;
			out[at + 3] = hx;
			out[at + 4] = hy;
			out[at + 5] = hz;
			out[at + 6] = block;
			out[at + 7] = group;
		}

		/** Box {@code i} of a flat array. */
		public static Box at(float[] a, int i) {
			int o = i * STRIDE;
			return new Box(a[o], a[o + 1], a[o + 2], a[o + 3], a[o + 4], a[o + 5], (int) a[o + 6], (int) a[o + 7]);
		}

		/** How many boxes a flat array holds. */
		public static int count(float[] a) {
			return a.length / STRIDE;
		}

		public static float[] pack(List<Box> boxes) {
			float[] out = new float[boxes.size() * STRIDE];
			for (int i = 0; i < boxes.size(); i++) {
				boxes.get(i).put(out, i * STRIDE);
			}
			return out;
		}
	}

	/**
	 * One group's pose of {@code render.set-box-poses}: its position from the anchor, its rotation (a quaternion x, y, z, w, made a
	 * unit one) and its glow; eight floats in that order. A group not posed, or posed with a zero quaternion, is not drawn.
	 */
	record GroupPose(float x, float y, float z, float qx, float qy, float qz, float qw, float glow) {
		public static final int STRIDE = 8;
		/** The pose of a group that is not drawn (a zero quaternion). */
		public static final GroupPose HIDDEN = new GroupPose(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f);

		public void put(float[] out, int at) {
			out[at] = x;
			out[at + 1] = y;
			out[at + 2] = z;
			out[at + 3] = qx;
			out[at + 4] = qy;
			out[at + 5] = qz;
			out[at + 6] = qw;
			out[at + 7] = glow;
		}

		/** Group {@code g} of a flat array (HIDDEN past its end). */
		public static GroupPose at(float[] a, int g) {
			int o = g * STRIDE;
			return o + STRIDE > a.length ? HIDDEN : new GroupPose(a[o], a[o + 1], a[o + 2], a[o + 3], a[o + 4], a[o + 5], a[o + 6], a[o + 7]);
		}

		public static int count(float[] a) {
			return a.length / STRIDE;
		}

		public static float[] pack(List<GroupPose> poses) {
			float[] out = new float[poses.size() * STRIDE];
			for (int i = 0; i < poses.size(); i++) {
				poses.get(i).put(out, i * STRIDE);
			}
			return out;
		}
	}

	/**
	 * One piece of rubble of {@code render.set-debris}: fourteen floats in this order. Positions are from the anchor. Floats 0 to 2
	 * the start position (blocks), 3 {@code born} (seconds on the debris clock), 4 to 6 the start velocity (blocks a second), 7
	 * {@code gravity} (blocks a second squared; positive pulls down), 8 {@code size} (the cube's edge, blocks), 9 {@code spin}
	 * (radians a second, about an axis of the piece's own, from an angle of its own), 10 the palette index, 11 {@code rest} (the
	 * height from the anchor where its underside comes to rest and lies still; -1e9 for never), 12 {@code life} (seconds from born;
	 * over the last 0.6 it shrinks to nothing), 13 {@code drag} (a second; 0 none). or_debris.rs's {@code piece(...)} writes them.
	 */
	record Piece(float x, float y, float z, float born, float vx, float vy, float vz, float gravity, float size, float spin, int block,
			float rest, float life, float drag) {
		public static final int STRIDE = 14;

		public void put(float[] out, int at) {
			out[at] = x;
			out[at + 1] = y;
			out[at + 2] = z;
			out[at + 3] = born;
			out[at + 4] = vx;
			out[at + 5] = vy;
			out[at + 6] = vz;
			out[at + 7] = gravity;
			out[at + 8] = size;
			out[at + 9] = spin;
			out[at + 10] = block;
			out[at + 11] = rest;
			out[at + 12] = life;
			out[at + 13] = drag;
		}

		/** Piece {@code i} of a flat array. */
		public static Piece at(float[] a, int i) {
			int o = i * STRIDE;
			return new Piece(a[o], a[o + 1], a[o + 2], a[o + 3], a[o + 4], a[o + 5], a[o + 6], a[o + 7], a[o + 8], a[o + 9], (int) a[o + 10], a[o + 11],
					a[o + 12], a[o + 13]);
		}

		public static int count(float[] a) {
			return a.length / STRIDE;
		}

		public static float[] pack(List<Piece> pieces) {
			float[] out = new float[pieces.size() * STRIDE];
			for (int i = 0; i < pieces.size(); i++) {
				pieces.get(i).put(out, i * STRIDE);
			}
			return out;
		}
	}

	/** {@code render.set-boxes}: the boxes (flat, {@link Box#STRIDE} floats each) of this palette; replaces the last set, none removes them. */
	void setBoxes(Palette palette, float[] boxes);

	/**
	 * {@code render.set-box-poses}: the groups' poses now (flat, {@link GroupPose#STRIDE} floats a group) from this anchor in the
	 * world; called every frame the boxes show. An anchor that is not a number leaves the last poses.
	 */
	void setBoxPoses(double anchorX, double anchorY, double anchorZ, float[] poses);

	/** {@code render.set-debris}: the pieces (flat, {@link Piece#STRIDE} floats each) from this anchor in the world; replaces the last set, none removes them. */
	void setDebris(double anchorX, double anchorY, double anchorZ, Palette palette, float[] pieces);

	/** {@code render.set-debris-clock}: the seconds the pieces are at (each frame); 0 until set and after {@link #clear}. */
	void setDebrisClock(float seconds);

	/** Light of the debris' own, as a group's glow (0, what it is until this is called: none). */
	default void setDebrisGlow(float glow) {}

	/** Everything the Orrery gave goes: the boxes, their poses, the debris, its clock (the fork's {@code clear-post}, for these). Safe to call at any time. */
	void clear();
}
