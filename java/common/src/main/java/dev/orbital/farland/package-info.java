/**
 * The far land, the server half (the port's own; on the client `auto` by default, the wheel's FAR LAND row (STRIKES, ALWAYS, OFF), `/orbital farland on|off|auto|always`): for a player
 * without Distant Horizons, a coarse land past the render distance while a strike is drawn (or, with ALWAYS, all the time, following them: `FarFollow`), so the strikes whose look reaches past
 * it (fired from far off, the Planet Killer's and Meteor's craters, the Nuke's and Payload's dust, the Tsunami, the Sinkhole, the
 * Supervolcano...) have land under them there, as Horizon's far terrain and Distant Horizons give. Horizon has no counterpart.
 *
 * <p>Files: `FarField` (the field's layout: four nested levels of 192 by 192 cells, 4 to 32 blocks, out to 3,072 blocks (128 cells and
 * 2,048 before 2026-12-13); which of a loaded cell's 4x4 columns stands for it, `standsFor`: the third highest; plain Java), `FarPalette` (colours and trees by biome or top block; plain Java), `FarLandServer` (making it: loaded chunks on the server
 * thread, the world generator's surface on background threads, the 4- and 8-block cells' laid on a lattice of it twice their width), `FarLandNet` (its two packets: the client's ask, the field).
 * ALWAYS: `FarFollow` (when a client asks for a field again as the player moves: the threshold, the hole a field to be followed leaves,
 * the client's gate with its hysteresis) and `FarLimit` (what keeps it from swamping a server: a gap between a player's asks, one
 * field in flight a player, `farland.max_fields` at once; `farland.always=false` in `config/orbital-server.properties` answers
 * none; an ask refused is answered with an empty field). A field made near a field kept takes the samples that lie on the same
 * places (`FarField.map`: the middles are on a 64-block grid) and makes only the strip that is new.
 * The client half is `dev.orbital.client.farland`.
 *
 * <p>Checks: `FarFieldTest` (the layout, packing, codec, palette, the map between fields), `FarFollowTest`, `FarLimitTest`, `FarLandSettingTest`
 * (the command), `ServerRulesTest` (the two rules). docs/round-2026-12-05-prerelease/farland.md has the numbers
 * and pictures.
 */
package dev.orbital.farland;
