/**
 * Instanced debris, the server half (the port's own, off by default: `/orbital debris instanced|entities`,
 * `-Dorbital.debris=instanced`). With it on, a strike's `summon minecraft:falling_block ...` is caught in `Strike.run` and kept
 * here as a throw, flown on the server tick by FallingBlockEntity.tick's rules and landed through `world/BlockEdits`; the
 * players in range are told of it in one packet a tick and draw it themselves (`dev.orbital.client.debris`). The plans are
 * unchanged, so parity is untouched. Horizon has no counterpart (it has no falling-block entities).
 *
 * <p>Files: `Debris` (the throws: `isThrow`/`take` from `Strike.run`, `tick` from the server tick, `isKill`/`kill` for the
 * strikes' kills, `alive` so a strike waits for its throws to land); `DebrisNet` (the one packet, server to client: adds, syncs, ends; registered
 * by `OrbitalMod`).
 *
 * <p>Checks: `PacketCodecTest` (the packet's codec); the server game test with `-Porbital.debris=instanced` (it then fails on
 * throws left in flight); `-Dorbital.debris.count=true` logs the throws and tick lengths every 2 s (`tools/sweep/debris-driver.sh`,
 * `debris-table.py`). docs/round-2026-12-01-port/debris.md has what differs from the entity and what is unchecked.
 */
package dev.orbital.debris;
