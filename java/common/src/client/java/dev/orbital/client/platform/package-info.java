/**
 * The client's only road to its loader (as dev.orbital.platform is the server's): {@link dev.orbital.client.platform.ClientPlatform}
 * (packets received and sent, the wheel's key; found by Services from META-INF/services) and
 * {@link dev.orbital.client.platform.ClientEvents} (client tick, joining and leaving a world, the end of the level's main pass,
 * using an item, the layers over the game), fired by each loader's client layer (dev.orbital.fabric.client.OrbitalFabricClient,
 * dev.orbital.neoforge.client.NeoClient). A new use of a loader's API goes into these interfaces, never into the common code
 * ({@code ./gradlew check}'s checkNoLoader fails on a loader's name there).
 */
package dev.orbital.client.platform;
