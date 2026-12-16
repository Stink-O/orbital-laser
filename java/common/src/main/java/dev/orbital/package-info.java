/**
 * The mod's common core, on the server (and in single player): its start, the strike engine, the lasers' list and how each is
 * played, the first five lasers' plans, the Orbital Override, the players' choices, the packets and the server's rules. Every later
 * laser's plan has a package of its own (`nuke/`, `fold/`, ...); the block-edit engine and the world's reads are `world/`; the wheel
 * is `uplink/`; the loaders reach this code only through `platform/`.
 *
 * <h2>Entry points</h2>
 * <ul>
 * <li>`OrbitalMod.registerContent`, `OrbitalMod.init`: called by each loader's layer (fabric/OrbitalFabric, neoforge/OrbitalNeoForge).
 * `init` hooks `Strike.tickAll` to the server's tick and `Strike.serverStopping` to its stop, registers the packets and hands
 * `/orbital` to `OrbitalCommands`.</li>
 * <li>A fire: `DesignatorItem` (the item's hold, or `/orbital fire`) picks the target (`FarTarget`), checks `ServerRules`, waits for
 * the firer's effects (`FireHold`) and calls `Strike.start`.</li>
 * <li>`Strike.start`: the laser's `LaserSpec` gives its plan (`Plan`, a timeline of `Plan.Ev`), which `Strike` plays tick by tick
 * (lib.rs's playback), with its parts `StrikeLand` (the land held loaded), `StrikeViewers` (who sees and hears it),
 * `StrikeCommands` (what a command needs and costs) and the laser's `StrikeBeside` work (a carry, the Fold's level).</li>
 * <li>`/orbital stop`, the wheel's STOP STRIKE: `OrbitalCommands.stop` (`StopLatch` plays the wheel's at the next tick's start).</li>
 * </ul>
 *
 * <h2>Where the Rust is (`mod/src/`)</h2>
 * <ul>
 * <li>`lasers.rs`: `Laser` (the list, the crater numbers, the sound names).</li>
 * <li>`strike.rs` (`Plan`, `Act`, `block_cost`) and the first five lasers' `plan`: `Plan`, `StandardPlan` (the Plasma, the Godly, the
 * Black Hole), `MeteorPlan`, `MothershipPlan`, `StrikeCommands.blockCost`.</li>
 * <li>`lib.rs`: the playback (`Strike`), the per-laser choices it makes (`LaserSpec`, `StrikeBeside`), the designator
 * (`DesignatorItem`, `FireHold`), the commands (`OrbitalCommands`), the hooks (`OrbitalMod`). `StrikeLand`, `ServerRules`, the
 * carries' link (`CarryLink`, `CarryFollow`) and the multiplayer rules are the port's own.</li>
 * <li>Horizon's `rand` (xorshift64*): `Rng`, bit for bit.</li>
 * </ul>
 *
 * <h2>A new laser, on the server</h2>
 * Its constant in `Laser` (at the end of `Laser.ALL`), its plan in a package of its own, and one entry in
 * `LaserSpec` (its plan call, its weight, its land, its work beside the plan). `LaserSpecTest` fails until the entry is there,
 * `StrikeWeightTest` until its weight agrees with what its plan force-loads; the parity harness (LaserParityTest, compare.py) and
 * the game tests then call it with no change.
 *
 * <h2>Tests</h2>
 * Unit (common/src/test): LaserSpecTest, LaserTest, StrikeWeightTest (weights, the cap, StrikeCommands.leavesLand), FirstPlansTest
 * (the first five plans' digests), PlanTextTest, RngTest, ServerRulesTest, CarryFeelTest, PacketCodecTest, OldIdsTest; the plans
 * against the Rust: `tools/parity/compare.py LASER --java` and GoldenPlanTest (`./gradlew :common:parityDump`, docs/TESTING.md).
 * The engine in a real server: the game tests in fabric/src/gametest (`./gradlew runGameTest`, `tools/tests/check.sh`).
 */
package dev.orbital;
