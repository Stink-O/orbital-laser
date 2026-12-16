package dev.orbital.world.edit;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * [rcfix] No strike changes the world's lowest layer, its bedrock floor (2026-12-08). A plan cuts its crater down from the ground it
 * reads, and fired into a pit (the shaft an earlier strike left) that reaches under the world: the Nuke's crater dug from the bottom
 * of a Plasma's shaft took the floor over a disc ~80 across and the player fell out of the world (rc-check 2026-12-07, problem 1).
 * The plans stay the Rust's (parity); what the world takes from them stops a block over its floor:
 * <ul>
 * <li>the block edits (`ActiveEdit`: every run clamped to `Spans.floorKept`, over minY);</li>
 * <li>a strike's own commands (`fill`, `setblock`, `clone`, ... run by `Strike.run` between `CmdLight.begin` and `end`): a block they
 * would set at minY is refused (`mixin/FloorKeptMixin`, at `Level.setBlock`).</li>
 * </ul>
 * Anything else (the game, players, other mods) is untouched. `-Dorbital.edit.floor=off` (TEST HOOK) lets them through, as before, to
 * show the bug (the server game test `-Porbital.test.pit=1 -Porbital.edit.floor=off`).
 *
 * Callers: `ActiveEdit.run` (`ON`), `mixin/FloorKeptMixin` (`refuse`).
 */
public final class FloorKept {
	private FloorKept() {}

	public static final boolean ON = !"off".equals(System.getProperty("orbital.edit.floor"));
	/** Blocks a strike's commands would have set in the floor, refused (for the logs and the tests). */
	public static long refused;

	/** From Level.setBlock (the mixin): whether this block is not to be set: at the floor of `level`, while a strike's command runs. */
	public static boolean refuse(Level level, BlockPos pos) {
		if (!ON || !CmdLight.collecting() || pos.getY() > level.getMinY() || level.getMaxY() <= level.getMinY()) {
			return false;
		}
		refused++;
		return true;
	}
}
