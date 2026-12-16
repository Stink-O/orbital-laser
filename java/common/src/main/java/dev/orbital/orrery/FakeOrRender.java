package dev.orbital.orrery;

import java.util.ArrayList;
import java.util.List;

/**
 * An {@link OrRender} that draws nothing and writes down every call, for the tests of whatever calls it (package D's {@code OrClient}
 * and the machine's and the rubble's output: do the boxes fit the engine's limits, are the groups posed, is the clock given every
 * frame). Support code for tests, in the main sources so every test source set (the plain unit tests, the client's, the game
 * tests) can use it. Not thread safe: one test, one thread, as the render thread's calls are.
 */
public final class FakeOrRender implements OrRender {
	/** One call as it was made (arrays copied). */
	public record Call(String what, double ax, double ay, double az, Palette palette, float[] data, float clock) {}

	/** Every call, in order. */
	public final List<Call> calls = new ArrayList<>();
	/** What the engine would hold now: the last boxes and palette, the last poses and their anchor, the last debris, its palette and anchor, its clock. */
	public Palette boxPalette = Palette.EMPTY, debrisPalette = Palette.EMPTY;
	public float[] boxes = new float[0], poses = new float[0], pieces = new float[0];
	public double[] poseAnchor = new double[3], debrisAnchor = new double[3];
	public float debrisClock;
	/** How many times each was called. */
	public int boxCalls, poseCalls, debrisCalls, clockCalls, clears;

	@Override
	public void setBoxes(Palette palette, float[] boxes) {
		boxCalls++;
		calls.add(new Call("setBoxes", 0, 0, 0, palette, boxes.clone(), 0f));
		boxPalette = palette;
		this.boxes = boxes.clone();
	}

	@Override
	public void setBoxPoses(double anchorX, double anchorY, double anchorZ, float[] poses) {
		poseCalls++;
		calls.add(new Call("setBoxPoses", anchorX, anchorY, anchorZ, null, poses.clone(), 0f));
		poseAnchor = new double[] {anchorX, anchorY, anchorZ};
		this.poses = poses.clone();
	}

	@Override
	public void setDebris(double anchorX, double anchorY, double anchorZ, Palette palette, float[] pieces) {
		debrisCalls++;
		calls.add(new Call("setDebris", anchorX, anchorY, anchorZ, palette, pieces.clone(), 0f));
		debrisAnchor = new double[] {anchorX, anchorY, anchorZ};
		debrisPalette = palette;
		this.pieces = pieces.clone();
	}

	@Override
	public void setDebrisClock(float seconds) {
		clockCalls++;
		calls.add(new Call("setDebrisClock", 0, 0, 0, null, null, seconds));
		debrisClock = seconds;
	}

	@Override
	public void clear() {
		clears++;
		calls.add(new Call("clear", 0, 0, 0, null, null, 0f));
		boxPalette = debrisPalette = Palette.EMPTY;
		boxes = poses = pieces = new float[0];
		debrisClock = 0f;
	}

	/** How many boxes are held, and how many groups of them are posed (a zero quaternion is not). */
	public int boxCount() {
		return Box.count(boxes);
	}

	public int posedGroups() {
		int n = 0;
		for (int g = 0; g < GroupPose.count(poses); g++) {
			GroupPose p = GroupPose.at(poses, g);
			if (p.qx() != 0f || p.qy() != 0f || p.qz() != 0f || p.qw() != 0f) {
				n++;
			}
		}
		return n;
	}

	/** The groups the held boxes name that have no pose (the engine draws nothing of them: a mistake in the machine's output unless meant). */
	public List<Integer> groupsNotPosed() {
		List<Integer> out = new ArrayList<>();
		boolean[] used = new boolean[MAX_GROUPS];
		for (int i = 0; i < boxCount(); i++) {
			used[Math.min(MAX_GROUPS - 1, Math.max(0, Box.at(boxes, i).group()))] = true;
		}
		for (int g = 0; g < MAX_GROUPS; g++) {
			GroupPose p = GroupPose.at(poses, g);
			if (used[g] && p.qx() == 0f && p.qy() == 0f && p.qz() == 0f && p.qw() == 0f) {
				out.add(g);
			}
		}
		return out;
	}

	/** Whether what is held is within the engine's limits (the fork leaves the rest out and logs it): null if so, else what is over. */
	public String overLimits() {
		if (boxCount() > MAX_BOXES) {
			return boxCount() + " boxes, at most " + MAX_BOXES;
		}
		if (Piece.count(pieces) > MAX_PIECES) {
			return Piece.count(pieces) + " pieces, at most " + MAX_PIECES;
		}
		if (boxPalette.blocks().size() > MAX_PALETTE || debrisPalette.blocks().size() > MAX_PALETTE) {
			return "a palette over " + MAX_PALETTE;
		}
		for (int i = 0; i < boxCount(); i++) {
			Box b = Box.at(boxes, i);
			if (b.group() < 0 || b.group() >= MAX_GROUPS || b.block() < 0 || b.block() >= boxPalette.blocks().size() || b.hx() < 0f || b.hy() < 0f || b.hz() < 0f) {
				return "box " + i + " is out of range: " + b;
			}
		}
		for (int i = 0; i < Piece.count(pieces); i++) {
			Piece p = Piece.at(pieces, i);
			if (p.block() < 0 || p.block() >= debrisPalette.blocks().size() || !(p.size() > 0f) || !(p.life() > 0f)) {
				return "piece " + i + " is out of range: " + p;
			}
		}
		return null;
	}
}
