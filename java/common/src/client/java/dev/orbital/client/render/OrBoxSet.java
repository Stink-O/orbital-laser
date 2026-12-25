package dev.orbital.client.render;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

/**
 * A set of the Orrery's boxes made ready for the card (package E; the fork's {@code gfx/boxes.rs} {@code BoxSet}): the boxes' instances
 * as texels, what each side takes from the other boxes of its group ({@link OrShading}), and the palette's faces. Made once when the
 * boxes are given ({@link #build}: plain Java, so the tests and a thread of its own can); each frame only the groups' poses are written
 * ({@link #poses}).
 *
 * <p>An instance is four texels of four words: the middle in its group's space and the group; the half sizes and the palette index (with
 * {@link #HOLES} set for a block with holes: all its sides are drawn); the six sides' words of the shading data (two spare).
 */
public final class OrBoxSet {
	/** The most boxes of a set, and the groups there are (the engine's: {@code OrRender.MAX_BOXES}, {@code MAX_GROUPS}). */
	public static final int MOST = 4096, GROUPS = 512;
	/** Set on an instance's palette index: its block has holes, so all its sides are drawn. */
	public static final int HOLES = 1 << 31;
	/** Texels an instance takes, and a group's pose (position and glow; the turn). */
	public static final int INSTANCE_TEXELS = 4, POSE_TEXELS = 2;
	/** Indices a box draws: six quads. */
	public static final int INDICES = 36;

	/** How many boxes are drawn: those of the set that can be seen at all. */
	public final int count;
	/** One more than the highest group of its boxes. */
	public final int groups;
	/** {@code count * INSTANCE_TEXELS} texels. */
	public final ByteBuffer instances;
	/** The shading data ({@link OrShading.Result#data}), as floats. */
	public final ByteBuffer shading;
	/** The palette's faces: {@link OrFaces#BLOCK_TEXELS} texels a block. */
	public final ByteBuffer faces;
	/** Boxes left out: values that are not numbers, a half size that is not over 0, a block that is not there, a group past the last, those past {@link #MOST}. */
	public final int dropped;
	/** The groups' words, for the tests. */
	final OrShading.Result shaded;
	/** Each kept box's index in the list given (for the tests). */
	final int[] source;

	private OrBoxSet(int count, int groups, ByteBuffer instances, ByteBuffer shading, ByteBuffer faces, int dropped, OrShading.Result shaded, int[] source) {
		this.count = count;
		this.groups = groups;
		this.instances = instances;
		this.shading = shading;
		this.faces = faces;
		this.dropped = dropped;
		this.shaded = shaded;
		this.source = source;
	}

	private static ByteBuffer buffer(int bytes) {
		return ByteBuffer.allocateDirect(Math.max(bytes, 16)).order(ByteOrder.nativeOrder());
	}

	/**
	 * From {@code render.set-boxes}'s boxes (eight floats each) and the palette resolved ({@link OrFaces#resolve}: null for a block with
	 * nothing to draw, whose boxes are left out).
	 */
	public static OrBoxSet build(List<OrFaces.Block> blocks, float[] boxes) {
		int n = Math.min(boxes.length / 8, MOST);
		int[] kept = new int[n];
		int k = 0;
		for (int i = 0; i < n; i++) {
			if (usable(boxes, i * 8, blocks)) {
				kept[k++] = i;
			}
		}
		int dropped = boxes.length / 8 - k;
		OrShading.Part[] parts = new OrShading.Part[k];
		int groups = 0;
		for (int j = 0; j < k; j++) {
			int o = kept[j] * 8;
			OrFaces.Block b = blocks.get((int) rounded(boxes[o + 6]));
			int group = (int) rounded(boxes[o + 7]);
			parts[j] = new OrShading.Part(boxes[o], boxes[o + 1], boxes[o + 2], boxes[o + 3], boxes[o + 4], boxes[o + 5], group, b.solid(), b.light());
			groups = Math.max(groups, group + 1);
		}
		OrShading.Result shaded = OrShading.shade(parts);
		ByteBuffer inst = buffer(k * INSTANCE_TEXELS * 16);
		for (int j = 0; j < k; j++) {
			int o = kept[j] * 8;
			OrFaces.Block b = blocks.get((int) rounded(boxes[o + 6]));
			inst.putFloat(boxes[o]).putFloat(boxes[o + 1]).putFloat(boxes[o + 2]).putInt((int) rounded(boxes[o + 7]));
			inst.putFloat(boxes[o + 3]).putFloat(boxes[o + 4]).putFloat(boxes[o + 5]).putInt((int) rounded(boxes[o + 6]) | (b.holes() ? HOLES : 0));
			int[] w = shaded.words()[j];
			inst.putInt(w[0]).putInt(w[1]).putInt(w[2]).putInt(w[3]);
			inst.putInt(w[4]).putInt(w[5]).putInt(0).putInt(0);
		}
		inst.flip();
		ByteBuffer shade = buffer(shaded.data().length * 4);
		for (float f : shaded.data()) {
			shade.putFloat(f);
		}
		shade.flip();
		ByteBuffer faces = buffer(Math.max(blocks.size(), 1) * OrFaces.BLOCK_TEXELS * 16);
		for (OrFaces.Block b : blocks) {
			OrFaces.put(b, faces);
		}
		if (blocks.isEmpty()) {
			OrFaces.put(null, faces);
		}
		faces.flip();
		int[] source = java.util.Arrays.copyOf(kept, k);
		return new OrBoxSet(k, groups, inst, shade, faces, dropped, shaded, source);
	}

	/** Whether box {@code at/8} can ever be seen: finite, half sizes over 0, a block that is there, a group in range. */
	static boolean usable(float[] b, int at, List<OrFaces.Block> blocks) {
		for (int i = 0; i < 8; i++) {
			if (!Float.isFinite(b[at + i])) {
				return false;
			}
		}
		float block = rounded(b[at + 6]), group = rounded(b[at + 7]);
		return b[at + 3] > 0f && b[at + 4] > 0f && b[at + 5] > 0f && block >= 0f && group >= 0f && group < GROUPS && block < blocks.size()
				&& blocks.get((int) block) != null;
	}

	/** Rounded half away from zero (the engine's {@code f32::round}). */
	static float rounded(float v) {
		return (float) (v < 0f ? -Math.floor(-v + 0.5f) : Math.floor(v + 0.5f));
	}

	/**
	 * Group {@code group}'s pose as the shader takes it, into {@code out[at..at+8)}: position from the anchor and the glow, then a unit
	 * quaternion; all zeros (not drawn) past the end of {@code poses}, with a value that is not a number or a quaternion of all zeros.
	 */
	public static void pose(float[] poses, int group, float[] out, int at, boolean sized) {
		java.util.Arrays.fill(out, at, at + 8, 0f);
		int o = group * 8;
		if (o + 8 > poses.length) {
			return;
		}
		for (int i = 0; i < 8; i++) {
			if (!Float.isFinite(poses[o + i])) {
				return;
			}
		}
		// made a unit one in doubles: neither a very long one nor a very short one is lost
		double qx = poses[o + 3], qy = poses[o + 4], qz = poses[o + 5], qw = poses[o + 6];
		double length = Math.sqrt(qx * qx + qy * qy + qz * qz + qw * qw);
		if (length == 0.0) {
			return;
		}
		out[at] = poses[o];
		out[at + 1] = poses[o + 1];
		out[at + 2] = poses[o + 2];
		out[at + 3] = Math.max(poses[o + 7], 0f);
		// (`sized`: 2 to 3 long, its size with it, which the vertex shader takes off)
		length = sized && length > 1.5 ? 1 : length;
		out[at + 4] = (float) (qx / length);
		out[at + 5] = (float) (qy / length);
		out[at + 6] = (float) (qz / length);
		out[at + 7] = (float) (qw / length);
	}

	public static void pose(float[] poses, int group, float[] out, int at) {
		pose(poses, group, out, at, false);
	}

	/**
	 * This frame's poses of groups 0 to {@code groups - 1} into {@code out} ({@link #POSE_TEXELS} texels each, as the vertex shader reads
	 * them); true if any group is drawn at all.
	 */
	public static boolean poses(float[] poses, int groups, ByteBuffer out) {
		return poses(poses, groups, out, false);
	}

	/** `sized`: a turn 2 to 3 long keeps its length (core/orblocks.vsh's `aloft`: clear of the distance fog, and as big as what is over 2). */
	public static boolean poses(float[] poses, int groups, ByteBuffer out, boolean sized) {
		float[] p = new float[8];
		boolean any = false;
		for (int g = 0; g < groups; g++) {
			pose(poses, g, p, 0, sized);
			any |= p[4] != 0f || p[5] != 0f || p[6] != 0f || p[7] != 0f;
			for (float f : p) {
				out.putFloat(f);
			}
		}
		return any;
	}
}
