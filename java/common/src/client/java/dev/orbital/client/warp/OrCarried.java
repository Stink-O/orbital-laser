package dev.orbital.client.warp;

/**
 * A render state (an entity's or a block entity's) that knows which island of the Orrery carries it this frame
 * ({@code mixin/warp/OrEntityStateMixin}, {@code OrBlockEntityStateMixin} implement it on the game's two render state classes). Set when the state is
 * extracted ({@link OrEntityWarp}), read when it is submitted, so what the pose is put through is what the culling and the extraction
 * decided, and a state the game made for anything else (a spawner's display entity, an item's) is never carried.
 */
public interface OrCarried {
	/** The island carrying this state this frame, or -1 (not carried). */
	int orbital$island();

	void orbital$island(int island);
}
