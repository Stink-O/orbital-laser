package dev.orbital.orrery;

import java.util.List;

/**
 * The wreck's gears on the client (lib.rs's {@code wreck_tick}, its client half), as plain logic over an {@link OrRender} so it is tested
 * without a game: the boxes {@link OrNet.Gears} gives, their poses each frame from the run's clock ({@link OrWreck#poses}), the clock set
 * right by each {@link OrNet.Turn}, and the boxes put away when the server says none are left, or the world is another.
 *
 * <p>The boxes outlive the strike: nothing of the strike's end puts them away. They go with a packet saying none, the world or the
 * dimension changing ({@link #world}), the player leaving ({@link #clear}) and another Orrery beginning. A packet saying none while
 * none of the gears' boxes are out (the previous wreck ended as another strike began, say) touches nothing: what the renderer holds then
 * is not the gears'.
 *
 * <p>One object, on the render thread. <b>Owner: package B3b</b> (the client's half of the wreck; the server's is {@link OrWrecks}).
 */
public final class OrGearsView {
	/** A turn this far from the clock the frames have counted on is taken whole, seconds; nearer, the clock is steered to it. */
	static final float SNAP = 0.2f;
	/** How much of the difference one {@link OrNet.Turn} takes out of the clock when it is nearer than {@link #SNAP}. */
	static final float STEER = 0.25f;

	private final OrRender render;
	private boolean out;
	private double[] anchor = new double[3];
	private List<OrWreck.GearRun> runs = List.of();
	private float since;
	/** The world the boxes were given in (what the game calls the level: any object, compared by identity). */
	private Object world;

	public OrGearsView(OrRender render) {
		this.render = render;
	}

	/** Whether the gears' boxes are out. */
	public boolean out() {
		return out;
	}

	/** The run's clock, seconds. */
	public float since() {
		return since;
	}

	/** Where the first gear's hub is now (world), or null with none out: a test's camera looks at it. */
	public double[] focus() {
		if (!out || runs.isEmpty()) {
			return null;
		}
		float[] h = runs.get(0).hub();
		return new double[] {anchor[0] + h[0], anchor[1] + h[1], anchor[2] + h[2]};
	}

	/** The gears still out: their count. */
	public int gears() {
		return out ? runs.size() : 0;
	}

	/** {@link OrNet.Gears}: the boxes given whole, again as one is put away (fewer), or none. {@code world}: the level they are given in. */
	public void given(OrNet.Gears g, Object world) {
		if (g.taken()) {
			if (out) {
				away();
			}
			return;
		}
		out = true;
		this.world = world;
		anchor = g.anchor().clone();
		runs = List.copyOf(g.runs());
		since = g.since();
		render.setBoxes(OrMachine.palette(), g.boxes());
		render.setBoxPoses(anchor[0], anchor[1], anchor[2], OrWreck.poses(runs, since));
	}

	/** {@link OrNet.Turn}: the run's clock, each tick the boxes are out. */
	public void turn(float seconds) {
		if (!out) {
			return;
		}
		float err = seconds - since;
		since = Math.abs(err) > SNAP ? seconds : since + STEER * err;
	}

	/**
	 * One frame: the clock counted on by the frame's own length ({@code dt}, 0 while the game is paused), the groups posed from it.
	 * {@code world} is the game's level now: not the one the boxes were given in (the dimension changed, or another world was joined
	 * without a word) and they are put away.
	 */
	public void frame(double dt, Object world) {
		if (!out) {
			return;
		}
		if (world != this.world) {
			away();
			return;
		}
		since += (float) dt;
		render.setBoxPoses(anchor[0], anchor[1], anchor[2], OrWreck.poses(runs, since));
	}

	/** The player left the world, or another Orrery begins, or everything the Orrery gave goes: forgotten (the renderer is cleared by whoever calls). */
	public void clear() {
		out = false;
		runs = List.of();
		world = null;
	}

	/** The boxes put away: none held, none posed. */
	private void away() {
		render.setBoxPoses(anchor[0], anchor[1], anchor[2], new float[0]);
		render.setBoxes(OrRender.Palette.EMPTY, new float[0]);
		clear();
	}
}
