package dev.orbital.mixin;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.List;
import net.minecraft.server.level.Ticket;
import net.minecraft.world.level.TicketStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * [forceload] The tickets a level's saved data brought back, before the server puts them in force (TicketStorage keeps them apart
 * until MinecraftServer.prepareLevels): world.LegacyForceloads takes out the force-loads an earlier build's strike left there, so
 * the world does not load them first ("Loading 1717 persistent chunks...").
 */
@Mixin(TicketStorage.class)
public interface TicketStorageAccess {
	@Accessor("deactivatedTickets")
	Long2ObjectOpenHashMap<List<Ticket>> orbital$deactivated();
}
