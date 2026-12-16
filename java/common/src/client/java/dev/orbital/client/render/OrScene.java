package dev.orbital.client.render;

import dev.orbital.orrery.OrRender;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * What the Orrery has given the renderer, and for how long (package E): the boxes and their palette, the groups' last poses, the rubble and
 * its clock, with no graphics card in it, so the lifetimes can be tested without one. {@link OrGpuRender} is this and the card:
 * every call of {@link OrRender} lands here, and each frame {@link #poll} says what the card must now make or let go of.
 *
 * <h2>Lifetimes</h2>
 * The owner is not the strike's picture: the boxes and the rubble are kept until {@link #clear} (another Orrery begins, the world or the
 * dimension changes, the wreck's last turn is done, {@code /orbital stop}; {@link OrGpuRender} also clears on leaving a world), so
 * the clockwork's boxes can go on being posed after the strike has ended. Nothing here is tied to a strike's id or its passes.
 * <ul>
 * <li>A set given again, the same palette and the same numbers, costs the call and no more (the fork's rule): no new build, no new upload.</li>
 * <li>A new set replaces the old; the old one is drawn until the new one is built (a thread of its own makes it; a set with nothing in it
 *   removes the old at once).</li>
 * <li>{@link #clear} drops everything at once, and a build still under way when it is called is thrown away when it ends (each build
 *   carries the number of the set it was made for).</li>
 * <li>When the game's resources change (a resource pack, a reload: the models and the atlas are made anew) what is held is resolved
 *   again from what was given and built again; the old stays drawn until then.</li>
 * <li>What is held was given in a world ({@link Resolver#world}); in another (another dimension, or none, as leaving one) {@link #poll} lets
 *   it all go: nothing of one world's strike is drawn in the next, whoever forgot to say so.</li>
 * <li>A palette resolved once is kept for the same palette and the same game resources, so the rubble growing batch by batch (a set
 *   built each time) does not resolve its twenty-one blocks, nor log what it leaves out, each time.</li>
 * </ul>
 * The calls are the render thread's; the builds run on {@code builder}, and their results are handed over under a lock.
 */
final class OrScene {
	/** What the game gives it: the palette's blocks and the game's resources as they are (to tell that they changed). */
	interface Resolver {
		List<OrFaces.Block> resolve(OrRender.Palette palette, String what);

		/** Anything that changes when the game's models or atlas do; compared element by element, by identity. */
		Object[] stamp();

		/** The game's world as it is now (its level object; null with none), which what is held was given in: another one lets it go. */
		Object world();
	}

	/** What the card must do this frame. */
	record Update(OrBoxSet boxes, boolean dropBoxes, OrPieceSet pieces, boolean dropPieces) {
		static final Update NONE = new Update(null, false, null, false);

		boolean none() {
			return boxes == null && !dropBoxes && pieces == null && !dropPieces;
		}
	}

	private final Resolver resolver;
	private final Executor builder;
	private final Object lock = new Object();

	// boxes
	private OrRender.Palette boxPalette = OrRender.Palette.EMPTY;
	private float[] boxInput = new float[0];
	private int boxGen;
	private OrBoxSet boxReady;
	private boolean boxDrop;
	private boolean boxHeld;
	// poses
	private double[] poseAnchor = {0, 0, 0};
	private float[] poses = new float[0];
	private boolean posed;
	// pieces
	private OrRender.Palette piecePalette = OrRender.Palette.EMPTY;
	private float[] pieceInput = new float[0];
	private double[] pieceAnchor = {0, 0, 0};
	private int pieceGen;
	private OrPieceSet pieceReady;
	private boolean pieceDrop;
	private boolean pieceHeld;
	private float clock;
	// the game's resources as the held sets were resolved from them
	private Object[] resolvedFor;
	// the world what is held was given in
	private Object heldIn;
	private boolean heldInKnown;
	// the last palette resolved for each kind, with the resources it was resolved against
	private Resolved boxResolved, pieceResolved;
	// what has been done (for the tests and the log)
	int boxBuilds, pieceBuilds, clears, worldLetGo, resolves;

	private record Resolved(OrRender.Palette palette, Object[] stamp, List<OrFaces.Block> blocks) {}

	OrScene(Resolver resolver, Executor builder) {
		this.resolver = resolver;
		this.builder = builder;
	}

	// ---- OrRender's calls ----

	void setBoxes(OrRender.Palette palette, float[] boxes) {
		if (boxes.length < OrRender.Box.STRIDE || palette.blocks().isEmpty()) {
			// none removes them
			synchronized (lock) {
				boxGen++;
				boxPalette = OrRender.Palette.EMPTY;
				boxInput = new float[0];
				boxReady = null;
				if (boxHeld) {
					boxDrop = true;
					boxHeld = false;
				}
			}
			return;
		}
		heldIn = resolver.world();
		heldInKnown = true;
		if (same(boxPalette, palette) && Arrays.equals(boxInput, boxes)) {
			return;
		}
		boxPalette = palette;
		boxInput = boxes.clone();
		startBoxBuild();
	}

	void setBoxPoses(double ax, double ay, double az, float[] given) {
		if (!Double.isFinite(ax) || !Double.isFinite(ay) || !Double.isFinite(az)) {
			// (an anchor that is not a number leaves the last poses)
			return;
		}
		poseAnchor[0] = ax;
		poseAnchor[1] = ay;
		poseAnchor[2] = az;
		if (poses.length != given.length) {
			poses = new float[given.length];
		}
		System.arraycopy(given, 0, poses, 0, given.length);
		posed = true;
	}

	void setDebris(double ax, double ay, double az, OrRender.Palette palette, float[] pieces) {
		if (pieces.length < OrFlight.FLOATS || palette.blocks().isEmpty()) {
			synchronized (lock) {
				pieceGen++;
				piecePalette = OrRender.Palette.EMPTY;
				pieceInput = new float[0];
				pieceReady = null;
				if (pieceHeld) {
					pieceDrop = true;
					pieceHeld = false;
				}
			}
			return;
		}
		pieceAnchor[0] = ax;
		pieceAnchor[1] = ay;
		pieceAnchor[2] = az;
		heldIn = resolver.world();
		heldInKnown = true;
		if (same(piecePalette, palette) && Arrays.equals(pieceInput, pieces)) {
			return;
		}
		piecePalette = palette;
		pieceInput = pieces.clone();
		startPieceBuild();
	}

	void setDebrisClock(float seconds) {
		clock = seconds;
	}

	void clear() {
		clears++;
		synchronized (lock) {
			boxGen++;
			pieceGen++;
			boxReady = null;
			pieceReady = null;
			if (boxHeld) {
				boxDrop = true;
			}
			if (pieceHeld) {
				pieceDrop = true;
			}
			boxHeld = pieceHeld = false;
		}
		boxPalette = piecePalette = OrRender.Palette.EMPTY;
		boxInput = pieceInput = new float[0];
		poses = new float[0];
		posed = false;
		clock = 0f;
		poseAnchor = new double[3];
		pieceAnchor = new double[3];
		resolvedFor = null;
		heldIn = null;
		heldInKnown = false;
		boxResolved = pieceResolved = null;
	}

	// ---- the card's side ----

	/**
	 * Once a frame, before anything is drawn: what the card must make or let go of. A set built since the last call comes once; a set the
	 * game's resources have outdated is built again here.
	 */
	Update poll() {
		watchWorld();
		if (boxInput.length > 0 || pieceInput.length > 0) {
			Object[] now = resolver.stamp();
			if (resolvedFor != null && !sameStamp(resolvedFor, now)) {
				resolvedFor = now;
				if (boxInput.length > 0) {
					startBoxBuild();
				}
				if (pieceInput.length > 0) {
					startPieceBuild();
				}
			}
		}
		synchronized (lock) {
			if (boxReady == null && pieceReady == null && !boxDrop && !pieceDrop) {
				return Update.NONE;
			}
			Update u = new Update(boxReady, boxDrop, pieceReady, pieceDrop);
			if (boxReady != null) {
				boxHeld = true;
			}
			if (pieceReady != null) {
				pieceHeld = true;
			}
			boxReady = null;
			pieceReady = null;
			boxDrop = pieceDrop = false;
			return u;
		}
	}

	/**
	 * If what is held was given in a world that is not the game's now (another dimension, or none: the title screen), everything goes (as
	 * {@link #clear}) and this says so. Asked each frame by {@link #poll} and each client tick by the renderer, which is the one that still runs
	 * with no level to render: the game's disconnect event is not told on every way out of a world.
	 */
	boolean watchWorld() {
		if (heldInKnown && held() && resolver.world() != heldIn) {
			worldLetGo++;
			dev.orbital.OrbitalMod.LOGGER.info("orbital orrery: the world changed: its boxes and rubble are let go");
			clear();
			return true;
		}
		return false;
	}

	/** Whether anything is held: boxes or rubble given (built or on its way), poses or a clock. */
	boolean held() {
		return boxInput.length > 0 || pieceInput.length > 0 || posed || boxHeld || pieceHeld;
	}

	/** Whether any box is held (given and built, or on its way). */
	boolean hasBoxes() {
		return boxInput.length > 0;
	}

	boolean hasPieces() {
		return pieceInput.length > 0;
	}

	boolean hasPoses() {
		return posed;
	}

	float clock() {
		return clock;
	}

	double[] poseAnchor() {
		return poseAnchor;
	}

	double[] pieceAnchor() {
		return pieceAnchor;
	}

	float[] poses() {
		return poses;
	}

	// ---- builds ----

	private void startBoxBuild() {
		Object[] now = resolver.stamp();
		boxResolved = resolved(boxResolved, boxPalette, now, "boxes");
		List<OrFaces.Block> blocks = boxResolved.blocks();
		resolvedFor = now;
		float[] boxes = boxInput;
		int gen;
		synchronized (lock) {
			gen = ++boxGen;
		}
		builder.execute(() -> {
			OrBoxSet set;
			try {
				set = OrBoxSet.build(blocks, boxes);
			} catch (Throwable t) {
				dev.orbital.OrbitalMod.LOGGER.error("orbital orrery: the boxes could not be made ready", t);
				return;
			}
			if (set.dropped > 0) {
				// (never silently: a box of a block with nothing to draw, or with a value that is not a number, is not seen)
				dev.orbital.OrbitalMod.LOGGER.warn("orbital orrery: {} of {} boxes can never be seen and are left out", set.dropped, boxes.length / OrRender.Box.STRIDE);
			}
			synchronized (lock) {
				if (gen == boxGen) {
					boxReady = set;
					boxBuilds++;
				}
			}
		});
	}

	private void startPieceBuild() {
		Object[] now = resolver.stamp();
		pieceResolved = resolved(pieceResolved, piecePalette, now, "rubble");
		List<OrFaces.Block> blocks = pieceResolved.blocks();
		resolvedFor = now;
		float[] pieces = pieceInput;
		int gen;
		synchronized (lock) {
			gen = ++pieceGen;
		}
		builder.execute(() -> {
			OrPieceSet set;
			try {
				set = OrPieceSet.build(blocks, pieces);
			} catch (Throwable t) {
				dev.orbital.OrbitalMod.LOGGER.error("orbital orrery: the rubble could not be made ready", t);
				return;
			}
			if (set.dropped > 0) {
				dev.orbital.OrbitalMod.LOGGER.warn("orbital orrery: {} of {} pieces of rubble can never be seen and are left out", set.dropped, pieces.length / OrFlight.FLOATS);
			}
			synchronized (lock) {
				if (gen == pieceGen) {
					pieceReady = set;
					pieceBuilds++;
				}
			}
		});
	}

	/** The palette resolved against the game's resources as they are: the last resolution again if both are as they were. */
	private Resolved resolved(Resolved last, OrRender.Palette palette, Object[] stamp, String what) {
		if (last != null && same(last.palette(), palette) && sameStamp(last.stamp(), stamp)) {
			return last;
		}
		resolves++;
		return new Resolved(palette, stamp, resolver.resolve(palette, what));
	}

	private static boolean same(OrRender.Palette a, OrRender.Palette b) {
		return a.blocks().equals(b.blocks()) && Arrays.equals(a.tints(), b.tints());
	}

	private static boolean sameStamp(Object[] a, Object[] b) {
		if (a.length != b.length) {
			return false;
		}
		for (int i = 0; i < a.length; i++) {
			if (a[i] != b[i]) {
				return false;
			}
		}
		return true;
	}
}
