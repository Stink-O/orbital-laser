<p align="center">
  <img alt="Orbital Laser" width="640" src="java/docs/media/orbital-laser-logo.webp">
</p>

# Orbital Laser for Minecraft Java (Fabric and NeoForge)

<p align="center">
  <a href="https://www.curseforge.com/minecraft/mc-mods/orbitallaser"><img src="java/docs/media/available-on-curseforge.svg" alt="Available on CurseForge" height="56"></a>
  &nbsp;
  <a href="https://ko-fi.com/stinkoh"><img src="https://storage.ko-fi.com/cdn/kofi2.png?v=3" alt="Buy Me a Coffee at ko-fi.com" height="56"></a>
</p>

<p align="center">
  <a href="https://github.com/Stink-O/orbital-laser/releases/tag/v0.6.1-java"><b>Download from GitHub</b></a>
  &nbsp;·&nbsp;
  <a href="HORIZON.md"><b>Horizon version</b></a>
</p>

Orbital Laser started out as one orbital laser. It's grown to over 20 unique strikes since then, and I'm still adding to
it.

Orbital Laser was a [Horizon](https://github.com/horizon-rust/horizon) mod first. Horizon is a rewrite of Minecraft Java
in Rust, and the mod has been out there since October 2026. I still make every strike on Horizon before anywhere else,
because there's very little limiting what I can do there. When I'm happy with one, I port it to Java.

This is the Java version, for Fabric and NeoForge on 26.3. It's still in beta, so you might run into a few bugs. The
Horizon version [has its own page](HORIZON.md).

Want it ready to go? [Get the Orbital Laser modpack](https://www.curseforge.com/minecraft/modpacks/orbital-laser-ready).

> **Strikes destroy the land for good.** They dig craters hundreds of blocks across and can't be undone. Use a new
> throwaway world. Terrain damage is **on** from the start; switch it off on the wheel or with `/orbital terrain off`.
>
> **This is a very demanding mod.** Your frame rate can drop a lot while a strike is going off, so I don't recommend it
> for lower-end PCs.

## Requirements

Minecraft: Java Edition **26.3** with Fabric Loader **0.20.1** or newer and Fabric API **0.165.0+26.3**, or NeoForge
**26.3.0.119**. Sodium and Distant Horizons are optional; shader packs (Iris) aren't recommended. [INSTALL.md](java/INSTALL.md) has the versions, what each
optional mod adds and how to install it with each launcher.

## Your first strike

<p align="center">
  <img alt="The Orbital Override firing the Black Hole" width="850" src="java/docs/media/override-blackhole.webp">
</p>

1. Make a new **Creative** world.
2. Take the **Orbital Override** from the **Tools & Utilities** tab of the creative inventory (at its end), or
   type `/orbital give`. On a server, see [INSTALL.md](java/INSTALL.md#server-and-modpack-settings) for who may fire and use which command, and the settings for servers and modpacks.
3. Hold it and press **R** to open the laser wheel, and click a laser.
4. Hold the Orbital Override, aim at the ground and **hold right-click for about half a second**: a ring round the crosshair
   fills in the laser's colour, and when it is full the strike comes down.
   The first time you pick a laser, the plate over the hotbar may say **LOADING** for a few seconds (half a minute for
   the largest, on the first start only): its effects are being built. Until it goes the Orbital Override fires nothing: a
   press only clicks, so press again once it has gone.
5. Terrain damage is on from the start, so strikes dig and flatten the land for good. `/orbital terrain off` makes them
   light and sound only.
6. `/orbital stop` ends the strike under way, with its picture, sounds and smoke.
7. Turn clouds off for the best look: clouds can cover the lasers' effects (*Options > Video Settings > Clouds*, and Distant
   Horizons' own cloud setting if you have it). The wheel reminds you once while they are on (**DON'T SHOW AGAIN** puts it away).

You can aim at land far past what is loaded (land drawn by Distant Horizons or Voxy): the strike loads what it needs, and
its sound arrives late from its direction. Several strikes can run at once.

## The wheel

R opens it (rebind it under *Options > Controls > Key Binds*, *Orbital Laser*). It shows one class of lasers at a time,
as blades round a hub: **BEAMS**, **ORBIT**, **BOMBS**, **STORMS** and **EARTH**. It opens on the loaded laser's class.

- **Turning the class.** The arrows left and right of the wheel name the class each way: click one, turn the scroll
  wheel, press the left or right arrow key, or right-click for the next.
- **Loading a laser.** Point at a blade and click, or press Enter: the laser is loaded and the wheel closes. The loaded
  laser's blade is marked `LOADED`. A blade says `UNFIRED` until you have fired that laser once, and each arrow says how
  many of its class are still unfired. The newest laser says `NEW` instead, and so does the arrow to its class.
- **The hub** shows the laser you point at (or, with none pointed at, the loaded one): a view from above of what it does
  to the land, to scale. The dark shape is its crater, with a dot in the middle if it goes to bedrock; the ring in the
  laser's colour is how far everything standing is flattened, and a fainter dashed ring how far it marks the land at
  all; trenches, wrecks, swaths and the like are drawn where they lie. The numbered rings are distances in blocks, and
  `YOU` is where you would typically stand.
- **The laser's own settings** are in rows under that view, and the pointer can go down to them without the laser
  changing. A click on one sets it and, if that laser wasn't the loaded one, loads it too, leaving the wheel open.
  - **BLAST SOUND** (the Payload, the Nuke): **MAIN** or **ALT**.
  - **KNOCKBACK** (the Nuke, the Rod, the Supercell, the Hurricane, the Tsunami, the Fold, the Supervolcano, the Carpet
    Bomb, the World Eater, the Convergence, the Earthquake, the Six Stars): whether the blast pushes you, the wind or the
    water carries you or the worm can swallow you. One setting for all of them.
  - **FOLLOW CAMERA** (the Nuke, the Payload): the camera that follows the bomb down and puts you back where you stood.
  - **IMPACT FRAMES** (the Rod from God, the Convergence): **OFF**, **KANADA**, **BLACK FLASH** or **CINEMATIC**.
  - **FLASHES** (the Six Stars, the Colossi): **FULL** or **SOFT** (the same setting as IMPACT FRAMES: SOFT is its OFF).
  - **PATTERN** (the Fold): its crease pattern, **UMBRELLA**, **WATERBOMB** or **DIAGONAL**.
  - **TAKE** (the World Eater): **HUNT** (it comes after you) or **SCRIPTED** (the one-arch show, the same every time).
  - **APPROACH**, **ARRIVAL** and **COLOUR** (the Mothership, the Downfall): where the ship comes in from, how it
    arrives, and the colour it is lit in.
- **The plate** under the wheel has the laser's picture and name, what it does to you as your settings stand
  (`PUSHES YOU`, `CARRIES YOU`, `SWALLOWS YOU`, `MOVES YOU`, `FLASHING LIGHT`), and its facts: `CRATER`, `FLATTENS` (how
  far out everything standing goes), `RUNS` (the strike's length), `RANGE` (how far the Orbital Override reaches with it) and
  `FIRED` (how many times you have fired it).
- **TERRAIN DAMAGE**, at the top left, switches terrain damage on or off (off: light and sound only).
- **STOP STRIKE**, a red button beside it while a strike is under way: the same as `/orbital stop` (on a server it stops your
  own strikes, and works without the command; an op's stops everyone's).
- **FLY SPEED**, under SETTINGS at the top right: click along the bar, or hold the button and drag, for 1x to 40x creative
  flight, or type any speed up to 1000x in the box beside it and press Enter. On a server it is for ops (as
  `/orbital flyspeed`), and greyed out for everyone else.
- **CLOUDS ARE ON**, a note under TERRAIN DAMAGE the first time you open the wheel in a session while clouds are on: they can
  cover the lasers' effects. **OK** hides it until next time, **DON'T SHOW AGAIN** for good. It never changes your settings.
- **SETTINGS**, at the top right, opens a page out of the hub; **BACK**, or a click outside the page, goes back.
  - **TERRAIN DAMAGE**: the same switch.
  - **QUALITY**: **FAST** (the default) draws the big lasers' smoke, dust and weather at half the width and height;
    **FULL** draws every pixel, which costs more; **PERFORMANCE** is FAST with the World Eater at its lightest (its land's
    dressing left out, at most 3 falling blocks a tick and 60 alive).
  - **HUD PANEL** (under YOU): whether the panel over the hotbar (the loaded laser's name, TERRAIN DAMAGE and the wheel's key)
    shows while you hold the Orbital Override; the same as `/orbital hud on|off`.
  - **SEED**: the box shows the last strike's seed, or takes one you type (0 to 999, Enter to set), which is then held.
    **LOCKED** holds the seed, so a strike plays out the same way take after take; **RANDOM** gives every strike a
    fresh one.

If your render distance won't show a strike, the plate says so in amber: `NEEDS DISTANT HORIZONS` for the Fold, whose
bending land is mostly far land, and `DISTANT HORIZONS OR A HIGHER RENDER DISTANCE RECOMMENDED` for a laser whose strike
lies or is seen further off than your render distance draws. It never stops you firing.

## Over the game

- **The loaded laser's mark**, over the hotbar while you hold the Orbital Override: its icon and name, and under the name
  `TERRAIN DAMAGE ON` or `OFF`. At its right end, the key that opens the laser wheel on a keycap (R, or whatever you
  rebound it to; none if unbound) with `LASERS` under it; it steps aside while you charge. HUD PANEL on the
  wheel's settings page (or `/orbital hud off`) hides it.
- **The charge**, while you hold right-click: a ring round the crosshair filling in the laser's colour, and over the
  mark the countdown's words with `TERRAIN DAMAGE ON` or `OFF` under them. When the ring is full the strike fires.
- **`NO TARGET IN RANGE`**: you aimed at the sky or too far.
- **`LOADING`**, with a ring turning round the laser's icon: the game is still building that laser's effects. Until it
  goes the Orbital Override fires nothing: a press only clicks. The wheel's loaded blade and plate say `LOADING` too.
- **The line about your render distance** (as on the plate): on the mark for a few seconds after you load such a laser,
  and under the countdown while you hold right-click.

## Far land

Strikes can be bigger than your render distance, so the mod draws its own rough version of your world out to 2 km while
one is going off. You can turn it off, or keep it on all the time, with **FAR LAND** in the wheel's settings.

If you have Distant Horizons 3.3.4, it uses that instead, which looks a lot better.

## The lasers

<p align="center">
  <img alt="The Unloading" width="850" src="java/docs/media/unloading.webp">
</p>

26 strikes in five classes, the same five as the wheel.

| Beams | Orbit | Bombs | Storms | Earth |
|---|---|---|---|---|
| Plasma | Meteor Storm | Payload | Supercell | Earthquake |
| Godly | Mothership | Nuke | Hurricane | Sinkhole |
| Black Hole | Downfall | Carpet Bomb | Tsunami | World Eater |
| Convergence | Rod from God |  |  | Supervolcano |
| Crystal Bloom | The Sky Breaks |  |  | Colossi |
| Planet Killer | Six Stars |  |  | The Fold |
|  | ORRERY |  |  | The Unloading |

Hover a strike on the wheel to see its footprint to scale.

### Payload

<p align="center">
  <img alt="The Payload" width="850" src="java/docs/media/payload.webp">
</p>

### The Sky Breaks

<p align="center">
  <img alt="The Sky Breaks" width="850" src="java/docs/media/skybreaks.webp">
</p>

## Commands

| Command | What it does |
|---|---|
| `/orbital give` | the Orbital Override |
| `/orbital wheel` | opens the wheel |
| `/orbital LASER` | loads a laser: `plasma`, `godly`, `blackhole`, `meteor`, `mothership`, `payload`, `nuke`, `rod`, `supercell`, `hurricane`, `tsunami`, `fold`, `skybreak`, `carpetbomb`, `convergence`, `supervolcano`, `worldeater`, `earthquake`, `sixstars`, `colossi`, `unloading`, `downfall`, `planetkiller`, `crystalbloom`, `sinkhole` |
| `/orbital fire` | fires the loaded laser where you look |
| `/orbital stop` | ends the strike under way |
| `/orbital terrain on\|off` | terrain damage (on to start with) |
| `/orbital quality full\|fast\|performance` | the smoke at full or half size; PERFORMANCE: as fast, and the World Eater at its lightest |
| `/orbital impactframes on\|off` | the stark flash frames of the Rod from God, Convergence, Six Stars and Colossi |
| `/orbital payloadsound main\|alt`, `/orbital nukesound main\|alt` | the alternative blast sounds |
| `/orbital approach`, `arrival`, `colour` | the Mothership's way in and its colour |
| `/orbital messages on\|off`, `/orbital hud on\|off` | the strike's action-bar messages; the loaded laser's mark over the hotbar |
| `/orbital shadow on\|off` | the Payload's and the Nuke's cloud shadows |
| `/orbital flyspeed N\|reset` | creative flying speed |
| `/orbital skip SECONDS` | the next strike starts that far in (terrain off only) |
| `/orbital dhdepth on\|off` | effects drawn against Distant Horizons' far land (on to start with) |
| `/orbital farfog on\|off\|auto` | strikes past your render distance drawn clear of the game's fog, fogged only by their own distance (on by default; `off` turns it off) |
| `/orbital dhwarp on\|off\|all` | Distant Horizons' far land moving with a strike that bends the land (on to start with; `off` if the Fold runs too slowly for you; `all` also under the Earthquake, which leaves far land still) |
| `/orbital seed N\|lock\|random` | the strike's seed (`/orbital seed` says it) |
| `/orbital knockback on\|off`, `/orbital follow on\|off`, `follow distance N` | the blast's shove; the follow camera |
| `/orbital foldpattern a\|b\|c`, `/orbital worldeater hunt\|scripted`, `/orbital carryview turn\|still` | the Fold's pattern, the World Eater's take, the view while carried |
| `/orbital skysound on\|off` | the Orrery's own sound of the sky under its strike, from far off (on by default) |

Your settings are kept by your game (`config/orbital.txt`) between sessions and worlds.

## Photosensitivity

Some strikes flash hard over the whole picture: the **Rod from God** (a fifth of a second of black, white and gold
frames as it strikes), the **Supercell** (a whiteout and lightning) and the **Hurricane** (bright lightning in the
eyewall); also the Six Stars, the Colossi, the Convergence and the Sky Breaks. `/orbital impactframes off` leaves the
stark impact frames out.

## Other mods

Checked in the automated client test on Linux with an NVIDIA card (OpenGL):

- **Sodium** 0.9.2: works.
- **Distant Horizons** 3.3.4: works; the effects are drawn against its far land, and the land bending under the Fold
  bends its far land too, so the strike is whole when fired from hundreds of blocks away. This costs a lot of frame rate
  while the Fold is shut, more the further Distant Horizons draws and the bigger the window: `/orbital dhwarp off` leaves
  its land still. The Earthquake leaves far land where it is. Distant Horizons 3.4 isn't supported yet (its far land
  doesn't take the strikes' moving land), and once 3.4 has opened a world, 3.3.4 can't read that world's far-land data
  until it is rebuilt.
- **Shaders (Iris): not recommended.** With a shader pack on, some lasers draw fine and others break, and which ones
  depends on the pack. Use one at your own discretion; I'm actively working on making them work.

On NeoForge, Sodium 0.9.4-beta.2 and Distant Horizons 3.3.4 work. Don't add Iris there: no Sodium and Iris pair works
together on NeoForge 26.3.0.119 yet, and in our tests adding it broke the strikes' picture.

Not checked: Voxy (only a first look on Windows, in an early version of this port), other graphics cards than NVIDIA
(AMD, Intel), Windows beyond a first look, macOS.

## For other mods

A tiny API in `dev.orbital.api` (the jar's common code: the same classes on Fabric and NeoForge, no loader events). Register
from your mod's initialiser; the listeners are called on the server thread.

```java
import dev.orbital.api.AllowFire;
import dev.orbital.api.OrbitalLaserApi;

// a claim mod: no strike on someone else's claim, and no terrain damage within 400 blocks of one
OrbitalLaserApi.allowFire((player, laser, target, terrain) -> {
    if (Claims.isOthers(player, target)) return AllowFire.Result.DENY;
    if (Claims.anyWithin(player.level(), target, 400)) return AllowFire.Result.NO_TERRAIN;
    return AllowFire.Result.ALLOW;
});
OrbitalLaserApi.onFired(e -> LOG.info("{} fired the {} at {}", e.player().getName().getString(), e.laser(), e.target()));
OrbitalLaserApi.onFinished(e -> LOG.info("strike {} over ({})", e.strike(), e.stopped() ? "stopped" : "done"));
```

- `allowFire(AllowFire)`: asked before every strike (the Orbital Override and `/orbital fire`), after the mod's own rules
  (`config/orbital-server.properties`), with the firer, the laser's key (`plasma`, `nuke`, ...), the target block and
  whether the strike would change the land. `DENY` refuses it (the player sees "Strike refused here" over the hotbar);
  `NO_TERRAIN` lets it fire with light and sound only; any `DENY` wins, then any `NO_TERRAIN`.
- `onFired(Consumer<Fired>)`: a strike has started (player, level, laser, target, terrain, strike id).
- `onFinished(Consumer<Finished>)`: a strike is over, run its course (its land all in) or stopped (player's UUID, level,
  laser, target, strike id, stopped).

A strike changes the land far round its target (hundreds of blocks for the big ones: the Planet Killer flattens 340
round it, the Downfall's wreck lies a kilometre long), so check the area, not the one block. To spare a mod's own
entities from the strikes' kills, add their types to the entity type tag `orbitallaser:spared`
(`data/orbitallaser/tags/entity_type/spared.json`). Optional dependency: check the mod is loaded
(`orbitallaser`) before touching the classes.

## Differences from the Horizon version

- Missing: `/orbital tune` and `/orbital perf` (Horizon's developer tools). Seeds run 0 to 999 (Horizon's 1 to 997).
  Your settings are kept by your own game (`config/orbital.txt`), so they follow you into every world.
- The follow camera moves you with the game's own movement: on a dedicated server, the server's "moved too quickly" check
  may pull you back (untried); single player is fine.
- The Earthquake's falling trees and slabs tip over in single player only (a dedicated server's players see them stand
  until the land drops). It has only its synthesized sounds.
- Each laser's effects are built the first time it is picked (Horizon has them all ready), which takes the graphics
  driver a few seconds, up to about half a minute for the largest on the game's first start. Until then the plate over
  the hotbar says LOADING and the Orbital Override only clicks, and the picture may stop for a second or more while one is
  finished (a strike asked for with `/orbital fire` waits for them and then comes down). On a
  server, a strike someone else fires can still start before your game has built its effects: you then see it from when
  they are ready.

## Report a bug

Open an issue at <https://github.com/Stink-O/orbital-laser/issues>. Say which laser, whether terrain damage was on and
what you saw, and attach `logs/latest.log` from your game folder (and the newest file in `crash-reports/` if the game
crashed). For a strike that went wrong, start the game with `-Dorbital.debuglog=true` in its Java arguments first: the log then
says what each strike's engines did. Name your other mods, shader pack, graphics card and operating system.

## Building from source

You need a JDK 25. From the repository's `java/` folder:

```sh
./gradlew build          # Windows: gradlew.bat build
```

The Fabric jar is `java/build/libs/orbital-laser-fabric-0.6.1+mc26.3.jar` and the NeoForge one
`java/neoforge/build/libs/orbital-laser-neoforge-0.6.1+mc26.3.jar`. Gradle downloads Minecraft's build files, Fabric Loader,
Fabric API and NeoForge itself; none of them is in this repository. Contributors: read [AGENTS.md](java/AGENTS.md) and [docs/](java/docs/README.md)
first, and run every build and test through `tools/capped.sh` ([docs/TESTING.md](java/docs/TESTING.md), "Running anything
heavy"). Java work stays inside `java/`.

## Licence

Copyright (c) 2026 Stink-O. The code is MIT; the art (sounds, shaders, textures, models, pictures and the scripts that
make them) is All Rights Reserved. You may play it, put it unchanged in modpacks (credit and link), use it on servers,
make videos of it and make add-ons; re-uploading it or reusing its art needs permission. [LICENSE](java/LICENSE) has the terms,
[NOTICE](java/NOTICE) the third-party material. An independent fan project, not affiliated with Mojang or Microsoft. Nothing
from Minecraft is included.

## AI

This mod was heavily assisted by AI code. I extensively test every new feature by hand, and always respond to issues and
feedback myself. All of the assets, currently just a few textures, were and will in the future always be human-made.
