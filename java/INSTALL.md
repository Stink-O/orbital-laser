# Installing Orbital Laser for Minecraft Java

Orbital Laser comes as two jars: one for Fabric, one for NeoForge. They are the same mod. Pick the one for the loader you
play on and put it in that game's `mods` folder.

> **Strikes destroy the land for good.** They dig craters hundreds of blocks across, and nothing undoes them. Play it in
> a new throwaway world. Terrain damage is **on** from the start; switch it off on the wheel or with `/orbital terrain off`.

## What you need

| | Fabric | NeoForge |
|---|---|---|
| Minecraft: Java Edition | **26.3** | **26.3** |
| Loader | Fabric Loader **0.20.1** or newer | NeoForge **26.3.0.119** (tested; other 26.3 builds should work) |
| Also needed | Fabric API **0.165.0+26.3** or a newer build for 26.3 | nothing |
| Java | 25 (the launchers install it for you) | 25 |
| Memory for Minecraft | **4 GB** (3 GB at least; more with Distant Horizons) | the same |

Download the jar for your loader from the [Releases page](https://github.com/Stink-O/orbital-laser/releases). Don't take
the `-sources` jar.

## Optional mods

None of these is needed. The mod has been tested with the versions named.

- **Sodium** (0.9.2 on Fabric; 0.9.4-beta.2 on NeoForge): a faster renderer. The strikes that bend the land (the
  Earthquake, the Fold, the World Eater) bend it through Sodium too.
- **Shaders (Iris): not recommended.** With a shader pack on, some lasers draw fine and others break, and which ones
  depends on the pack. Use one at your own discretion; I'm actively working on making them work.
- **Distant Horizons** (3.3.4): land drawn far past your render distance. Strikes are drawn against its far land, and you
  can aim at it: the strike loads what it needs. The Fold mostly happens in far land, so the wheel says
  `NEEDS DISTANT HORIZONS` for it without. The far land folds with the Fold too. That costs a lot of
  frame rate while the Fold is shut; `/orbital dhwarp off` leaves the far land still. Without Distant Horizons (or Voxy),
  the mod draws a coarse far land of its own out to 2 km while a strike is drawn, made by the server from the world
  (about 55 KB, sent once), so a strike past your render distance still stands on land; the settings page's FAR LAND row
  (or `/orbital farland off`) turns it off, and its ALWAYS choice (`/orbital farland always`) keeps it there all the time
  you play, not only under strikes: the server makes a new one as you walk on (a field every 100 to 250 blocks, seconds
  of its world generator's time each; beside Distant Horizons or Voxy ALWAYS does as STRIKES, which draws none). Its effects are not lost in the game's fog either: they are fogged only by how
  far off the strike itself is (`/orbital farfog`, on by default). Use 3.3.4: Distant Horizons 3.4 isn't supported yet,
  and once 3.4 has opened a world, 3.3.4 can't read that world's far-land data until it is rebuilt.

On NeoForge, use Sodium 0.9.4-beta.2 with Distant Horizons 3.3.4. Don't add Iris there: no Sodium and Iris pair works
together on NeoForge 26.3.0.119 yet, and in our tests adding it broke the strikes' picture.

## Install

**Prism Launcher.** *Add Instance*, Minecraft 26.3, and pick the mod loader: *Fabric* or *NeoForge*. Open the
instance's *Mods* page. On Fabric, *Download mods*, find Fabric API and install it. Then *Add file* and pick the Orbital
Laser jar. Launch.

**Modrinth App.** Create an instance for 26.3 with Fabric or NeoForge. On Fabric, *Add content*, find Fabric API and
install it. Then drag the Orbital Laser jar onto the instance's content list. Play.

**Official launcher, Fabric.** Start Minecraft 26.3 once. Run the Fabric installer from
<https://fabricmc.net/use/installer/>, choose 26.3 and *Install*: it adds a *fabric-loader-26.3* profile. Download
Fabric API for 26.3 from <https://modrinth.com/mod/fabric-api>. Put both jars in your `mods` folder and start the Fabric
profile.

**Official launcher, NeoForge.** Start Minecraft 26.3 once. Run the NeoForge installer for 26.3 from
<https://neoforged.net/> and choose *Install client*: it adds a NeoForge profile. Put the Orbital Laser jar in your
`mods` folder and start the NeoForge profile.

The `mods` folder is in your game folder: `%appdata%\.minecraft\mods` on Windows, `~/Library/Application
Support/minecraft/mods` on macOS, `~/.minecraft/mods` on Linux. Make it if it isn't there.

## Memory

Give Minecraft **4 GB** of memory. **3 GB** is the least the heavier strikes run in; with **Distant Horizons**, give it more,
since it keeps its own far land in memory too and takes in everything a strike changes. Most launchers give 2 GB unless you
change it:

- **Prism Launcher**: the instance's *Settings*, *Java*, tick *Memory* and set *Maximum memory allocation* to 4096 MiB.
- **Modrinth App**: the instance's settings, *Java and memory*, *Memory allocated*: 4096 MB.
- **Official launcher**: *Installations*, the profile's *...*, *Edit*, *More options*, and in *JVM arguments* change
  `-Xmx2G` to `-Xmx4G`.

With less than about 3 GB, the plates of the medium and heavy lasers on the wheel say **LOW MEMORY: GIVE MINECRAFT 3 GB OR
MORE**. It is a warning, not a lock: they still fire. What it means, from tests on the bare game and with Sodium, Iris and
Distant Horizons:

- At 3 GB every laser ran, with no out-of-memory crash, with or without those mods, though with all three it is tight.
- At 2 GB the bare game still ran the heaviest strikes, but the game stopped for a tenth to a fifth of a second at a time to free
  memory: about a dozen times in a Supervolcano, four or five in the World Eater, the Fold and the Downfall. With Distant Horizons
  2 GB would very likely run out.
- At 4 GB or less the mod keeps only the laser you have picked built, and builds the others again (a second or so) when you
  pick them; with more, it also keeps the one picked before it, unless memory has run short.

With more memory than that, if it still runs short during a strike, the plates say **LOW MEMORY: GIVE MINECRAFT MORE** for
five minutes. If your graphics card tells the game how much of its memory is free (NVIDIA and AMD cards do) and less than
300 MB is, they say **LOW VIDEO MEMORY: LOWER RENDER DISTANCE**: a strike's own effects take only 25-100 MB of the card
(more at higher resolutions), but the game's own land and Distant Horizons' fill it.

## Worlds from earlier builds

Builds before 3 December 2026 named the mod `orbital` (its item was `orbital:laser_designator`, later
`orbital:orbital_override`). The mod knows those names: a world saved with them opens as it is, without Fabric's *Missing
content detected* screen, and an old Designator left in an inventory or a chest comes back as the Orbital Override. Its
sounds keep their old names too. Your settings in `config/orbital.txt` were never renamed.

## Your first strike

1. Make a new **Creative** world.
2. Take the **Orbital Override** from the **Tools & Utilities** tab of the creative inventory (at its end), or
   type `/orbital give`.
3. Hold it and press **R** to open the laser wheel. Click a laser.
4. Aim at the ground and **hold right-click for about half a second**. A ring round the crosshair fills in the laser's
   colour, and when it is full the strike comes down.
5. The first time you pick a laser, the plate over the hotbar may say **LOADING** for a few seconds (up to half a minute
   for the biggest, on the game's first start). Its effects are being built. Until it goes, the Orbital Override only clicks.
6. Strikes dig and flatten the land for good from the first one. For light and sound only, use `/orbital terrain off`, or the
   **TERRAIN DAMAGE** switch at the top left of the wheel; `/orbital terrain on` brings the damage back.
7. **STOP STRIKE** on the wheel (or `/orbital stop`) ends the strike under way, its picture, sounds and smoke with it.
8. Turn clouds off: they can cover the lasers' effects (*Options > Video Settings > Clouds*, and Distant Horizons' own cloud
   setting if you have it installed). The wheel reminds you once a session while they are on, until you choose **DON'T SHOW AGAIN**.

R can be rebound under *Options > Controls > Key Binds*, *Orbital Laser*. On NeoForge the mod's *Config* button in the
Mods list opens the wheel while you're in a world. The [README](README.md) explains the wheel, its settings and every
command.

## Server and modpack settings

The mod goes on the server and on every player's game. On a server:

- **Anyone holding an Orbital Override can fire it, terrain damage included.** Ops hand Orbital Overrides out (`/orbital give`, or
  vanilla's `/give @p orbitallaser:orbital_override`); in creative, players can take one from the Tools & Utilities tab.
- **The laser wheel (R) works for everyone**: picking lasers, every setting, and STOP STRIKE, which stops the player's own
  strikes (an op's stops everyone's). Its FLY SPEED row is the one exception: it is for ops, as `/orbital flyspeed` is, and
  greyed out for everyone else.
- **The `/orbital` command is open to everyone, but each subcommand has its own level**, as in Create and AE2:

| Who | Subcommands |
|---|---|
| Everyone (level 0) | the laser picks (`/orbital plasma`, `/orbital nuke`, ...), `wheel`, `terrain on/off` (for their own strikes), `quality`, `shadow`, `lite`, `dhdepth`, `dhwarp`, `farfog`, `impactframes`, `payloadsound`, `nukesound`, `messages`, `hud`, `knockback`, `debris`, `follow`, `seed`, `foldpattern`, `carryview`, `skysound`, `approach`, `arrival`, `colour` |
| Ops (level 2) | `give`, `fire`, `stop` (every player's strikes), `flyspeed`, `skip`, `ticks` |

The owner of a single-player world, and the host of a world opened to LAN, can use all of it, cheats on or off.

### `config/orbital-server.properties`

One file in the game's (or the server's) `config/` folder, written with its defaults the first time a world or server
starts, the same for every world, so a modpack can ship it. Change it and run `/reload` (or restart). A file from an older
version keeps what it says, and the keys it lacks are added to its end with their defaults.

```properties
# Who may do what on a server (the owner of a single-player world, and a LAN host, may always do everything):
# who may fire: everyone (the default) or ops
fire=everyone
# whose strikes may change the land: everyone (the default), ops, or nobody
# (anyone else's strikes are light and sound only)
terrain=everyone

# Pack rules: these hold in single player too, for every player, the world's owner included.
# lasers that can't be loaded or fired, a comma list of their keys (empty: none)
lasers.disabled=
# which lasers may change the land: all (the default), none, or a comma list such as plasma,godly
# (every other laser's strikes are light and sound only)
terrain.lasers=all
# how many strikes may play at once: per player, and in the whole world or server (0: no cap)
strikes.max_per_player=3
strikes.max_total=8
# how much land the strikes on may hold loaded together, in chunks: auto (the default: about 2,000 for each GB of the
# server's memory over the first), a number, or 0 for no cap. A laser's weight with terrain damage on: Plasma 100,
# Nuke 1220, Planet Killer 1930, Supervolcano 6280. A strike past it is refused; one alone always fires.
strikes.max_weight=auto
# true: strikes kill the mobs and dropped items in their reach; false: only dropped items, experience orbs and
# falling blocks
kill_mobs=true
# FAR LAND: ALWAYS (a player's own choice, in the wheel's settings): true answers it (a far land made round the player as
# they join and walk, each field seconds of the world generator's time on the server's worker threads); false answers none
farland.always=true
# the most of those fields made at once for the whole server (0: no cap); an ask past it is refused and tried again a minute on
farland.max_fields=2
```

The laser keys are those of `/orbital <key>`: `plasma`, `godly`, `blackhole`, `meteor`, `mothership`, `downfall`,
`planetkiller`, `crystalbloom`, `sinkhole`, `payload`, `nuke`, `rod`, `supercell`, `hurricane`, `tsunami`, `fold`,
`skybreak`, `carpetbomb`, `convergence`, `supervolcano`, `worldeater`, `earthquake`, `sixstars`, `colossi`, `unloading`.

- **A laser switched off** can't be loaded (from the wheel or `/orbital <key>`) or fired; the server refuses it, and tells
  each player's game which are off when they join and after a `/reload`.
- **The strike caps** count a strike from its fire to the end of its own clock (the land it leaves may still be going in
  after that). Several strikes at once are fine for the mod; the caps are there for busy servers.
- **Refusals** (not allowed to fire, a laser switched off, a cap reached, terrain damage not allowed) are shown to that
  player alone, over the hotbar, never in the chat.

### Entities a strike spares

Strikes kill what lives in their reach (`kill @e[...]`, never players). Two entity type tags, data-driven like any tag (a
datapack, or a modpack's KubeJS or CraftTweaker scripts, can add to them):

- `orbitallaser:spared`: never killed by a strike, whatever `kill_mobs` says. By default the invisible technical entities
  other mods and datapacks keep: `minecraft:marker`, the `block_display`, `item_display` and `text_display` entities and
  `minecraft:interaction`. To spare villagers too, add `data/orbitallaser/tags/entity_type/spared.json` to a datapack:

  ```json
  { "replace": false, "values": ["minecraft:villager", "minecraft:wandering_trader"] }
  ```

- `orbitallaser:strike_debris`: what a strike still clears with `kill_mobs=false` (dropped items, experience orbs, falling
  blocks).

### Other dimensions

A strike digs to the bedrock floor and clears to the sky of the dimension it is in, as that dimension's own heights say: a
modded dimension, or a world a datapack made taller or shorter, works as the overworld does. The overworld, the Nether and
the End are as before.

### For other mods

Claim and protection mods can refuse a strike, or let it fire with light and sound only, through the mod's small API
(`dev.orbital.api`, the same on Fabric and NeoForge): see [README.md](README.md#for-other-mods).

The mod's id is `orbitallaser` (its items, sounds and other resources are `orbitallaser:...`; the command stays `/orbital`
and the config files keep their names, `config/orbital.txt` and `config/orbital-server.properties`). Its log holds only its
start, warnings and errors; `-Dorbital.debuglog=true` on the game's or the server's Java command line adds what each strike's
engines did (timings, the land's progress), for a bug report.

## Performance

The strikes are drawn by your graphics card, and the biggest are heavy: the Fold, the Colossi, the Sky Breaks, the World
Eater and the Supervolcano can drop under 30 frames a second even on a fast card at 1440p.

- **The wheel tests your PC the first time it opens.** For two or three seconds it draws a strike-like effect offscreen and
  times it on your card at your resolution; you won't see it, though the frame rate may dip while it runs. The result is kept (`config/orbital.txt`) and tested again when
  you change graphics card. **SETTINGS > THIS PC** shows your card, its score (100 is an RTX 4070 SUPER at 2560 x 1366;
  twice as fast at your resolution scores 200) and the QUALITY it recommends. **TEST MY PC** runs it again; **APPLY** sets
  QUALITY to the recommendation.
- **QUALITY is never changed for you**, with one exception: on a fresh install, if the very first test finds your PC weak, it
  starts you on PERFORMANCE (it never picks FULL; a PC that could take it is recommended FULL). Settings kept from an earlier
  version keep their QUALITY. THIS PC then says what it chose. After that the wheel only recommends, and a dot on SETTINGS says there is a recommendation.
  FULL draws the smoke of the lasers that have it at full size; FAST at half size (the default); PERFORMANCE is FAST with
  the World Eater at its lightest.
- **A laser that may stutter on your PC** says HEAVY on its blade, and its plate says `MAY STUTTER ON THIS PC`. On a
  clearly weak PC (a score under 40) a heavy laser guessed to run under 20 frames a second is locked: its blade says
  LOCKED and its plate `TOO HEAVY FOR THIS PC: UNLOCK IN SETTINGS`. **SETTINGS > SHOW ALL LASERS** unlocks them all.
- Each plate also says, at its foot, what the laser needs or recommends for you: Distant Horizons (or a higher render
  distance) for the strikes that reach past what you draw, QUALITY FAST where you play FULL on a weak card, that a shader
  pack keeps the bending land still, how to soften the stark flashes, and that the strike changes the land for good while
  terrain damage is on. Nothing is ever said in chat.
- Where the test can't run (the card gives no timings) the score is guessed from the card's name, and only a very weak
  guess locks anything. A guess or a test is only a guess: SHOW ALL LASERS and QUALITY are always yours to change.

## Photosensitivity

Some strikes flash hard over the whole picture. The **Rod from God** strikes in a fifth of a second of black, white and
gold frames; the **Supercell** has a whiteout and lightning; the **Hurricane** has bright lightning in its eyewall. The
Six Stars, the Colossi, the Convergence and the Sky Breaks flash too. `/orbital impactframes off` (the wheel's IMPACT
FRAMES or FLASHES row) leaves the stark impact frames out.

## Where it's been tested

Linux with an NVIDIA card, single player, on both loaders (and a NeoForge dedicated server with two players), with and without the optional mods above. Not tried yet:
Windows since the port's first versions, macOS, AMD and Intel graphics, Voxy, a shader pack together with Distant
Horizons. If something goes wrong, open an issue at <https://github.com/Stink-O/orbital-laser/issues> with the laser,
whether terrain damage was on, your loader and other mods, and `logs/latest.log` from your game folder.
