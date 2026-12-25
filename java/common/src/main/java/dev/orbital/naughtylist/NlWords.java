package dev.orbital.naughtylist;

/**
 * The strike's table, as words (floats' bits unless said): what the server gives once, and what the client writes every frame. All
 * places are from the target's middle at its ground, world axes. The pass reads these by the same numbers (NlClockTest holds both).
 */
public final class NlWords {
	private NlWords() {}

	/** 0 to 63: the pass's own header (NlTable). */
	public static final int HEAD = 0;
	/** Live (client/NlClient, each frame): the sleigh x y z and its engine's glow; the last present x y z and its size (0 gone);
	 * the star x y z and its glow (0 gone); then the player's soft-flash choice ({@link #SOFT}), 1 once
	 * the server has given THROW_Y and LIFT ({@link #TOLD}), 1 once it has given REST ({@link #RESTED}), and 1 where the terrain is on, so the black
	 * tree is laid in the world ({@link #REAL}). */
	public static final int SLEIGH = 64, LAST = 68, STARW = 72, SOFT = 76, TOLD = 77, RESTED = 78, REAL = 79;
	/** Live: a reindeer's beam, 12 words: from x y z, power 0 to 1; to x y z, half width; r g b (linear), charge 0 to 1 at its antlers
	 * (up to a second before it fires, and cooling after). */
	public static final int BEAM = 80, BEAM_W = 12;
	/** Live: a thrown present in the air, 4 words: x y z, and 1 while it is there. */
	public static final int THROWN = 192, THROWN_W = 4;
	/** Live: the light under the open sky, r g b as the game's lightmap has it (client/NlSnowIn), for the snow the pass lays until the real blocks are there. */
	public static final int SNOWLIT = 232;
	/** Live: Distant Horizons' haze over that snow: its colour (0xRRGGBB + 1; 0 none), how far off (level) its land begins, how much lies {@link #HAZE_AT} blocks past there. */
	public static final int SNOWHAZE = 235;
	public static final int[] HAZE_AT = {32, 160, 320};
	/** From the server at 0.5 s: the land's height where each thrown present comes down, and the way's lifts (NlGeo.lifts). */
	public static final int THROW_Y = 240, LIFT = 256;
	/** Client, once: debris that trails smoke, 8 words: from x y z, when; velocity x y z, when it lands (gravity NlDebris.G). */
	public static final int TRAIL = 304, TRAIL_W = 8, TRAILS = 24;
	/** The pass's own from here (NlTable): the last present's fall, the billows, the heightfield, the debris. */
	public static final int OWN = 512;
	/** From the server before HIT: the height each piece of NlDebris rests at (its model's y = 0), or NaN where it may not land. */
	public static final int REST = 13312;
	/** The frost over the picture, a byte a square (NlFrost). */
	public static final int FROST = REST + 256;
	/**
	 * Client: a byte a chunk, CHUNKS by CHUNKS with the target's at CHUNKS / 2 (rows along x): 0 while its snow is not here, else when it came, CAME_DT a
	 * step from CAME_T0 (client/NlSnowIn).
	 */
	public static final int CAME = FROST + NlFrost.WORDS, CHUNKS = 44, CAMES = CHUNKS * CHUNKS / 4;
	public static final float CAME_T0 = 27, CAME_DT = 0.1f;
	public static final int SIZE = CAME + CAMES;
}
