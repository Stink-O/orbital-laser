package dev.orbital.api;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/** Asked before a strike starts: whether it may (OrbitalLaserApi.allowFire). */
@FunctionalInterface
public interface AllowFire {
	enum Result {
		/** Fire as asked. */
		ALLOW,
		/** Fire, but with light and sound only: the land is left as it is (as TERRAIN DAMAGE OFF). */
		NO_TERRAIN,
		/** Don't fire: the player is told "Strike refused here" over the hotbar. */
		DENY
	}

	/**
	 * @param player who fires
	 * @param laser the laser's key ({@code plasma}, {@code nuke}, ...)
	 * @param target the block the strike is aimed at (in {@code player.level()})
	 * @param terrain whether the strike would change the land (the player's TERRAIN DAMAGE, after the mod's own rules)
	 */
	Result allowFire(ServerPlayer player, String laser, BlockPos target, boolean terrain);
}
