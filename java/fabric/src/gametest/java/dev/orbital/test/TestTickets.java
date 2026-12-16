package dev.orbital.test;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.TicketType;

/**
 * TEST ONLY. The ticket the server game test holds its land with when ORBITAL_TEST_LAND=loadonly (StrikeRun): loaded, never
 * simulated, never expiring, and its own type, so neither a strike's tickets (Strike's orbitallaser:strike_land) nor the player ticket
 * tracker (which adds and takes away PLAYER_LOADING as players move: the land under a Downfall went with it) can take it off.
 * Registered at start-up, before the registries are frozen.
 */
public class TestTickets implements ModInitializer {
	public static TicketType LAND;

	@Override
	public void onInitialize() {
		LAND = Registry.register(BuiltInRegistries.TICKET_TYPE, Identifier.fromNamespaceAndPath("orbital-test", "land"),
				new TicketType(0L, TicketType.FLAG_LOADING));
	}
}
