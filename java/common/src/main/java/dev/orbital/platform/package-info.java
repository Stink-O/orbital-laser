/**
 * How the common code reaches its loader (Fabric or NeoForge) on the server side, and nothing else does (`./gradlew check`'s
 * `checkNoLoader` fails if common names `net.fabricmc` or `net.neoforged`). `Platform` (mods loaded, the game's folders, the mod's
 * paths, packets declared and sent) is found by `Services.PLATFORM` (Java's ServiceLoader: each loader names its implementation in
 * `META-INF/services`; `NoLoader` stands in for the unit tests). `Events` are the server's events the mod listens to (the tick, a
 * level loading, a player leaving, commands, the server stopping), each a `Hook` the loader's layer fires (NeoForge) or forwards
 * to its own event as each listener is added (Fabric, so its listeners, their order and timing are as before the split). The
 * client's counterpart is `dev.orbital.client.platform`. No Rust counterpart (Horizon's mod API is one host). Implementations:
 * fabric/src/main `dev.orbital.fabric.FabricPlatform`, neoforge/src/main `dev.orbital.neoforge.NeoPlatform`. Java/AGENTS.md,
 * "Loaders", has the rest. A new use of a loader's API goes in here, never into common.
 */
package dev.orbital.platform;
