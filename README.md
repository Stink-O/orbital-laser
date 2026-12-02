<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/branding/orbital-laser-logo-dark.svg">
    <img alt="Orbital Laser" width="640" src="docs/branding/orbital-laser-logo-light.svg">
  </picture>
</p>

# Orbital Laser

**An orbital laser strike, as a mod for Horizon, the Rust rewrite of Minecraft Java.** Pick a laser from a wheel, hold the Orbital Laser Designator on a target, and a strike comes down from
orbit. It digs a crater and a shaft to bedrock, flattens what stands round it and leaves the land changed for good.

<p align="center">
  <a href="https://github.com/Stink-O/orbital-laser/releases/latest"><b>Download</b></a>
  &nbsp;·&nbsp;
  <a href="#getting-started"><b>Get started</b></a>
  &nbsp;·&nbsp;
  <a href="docs/HOW-IT-WORKS.md"><b>How it works</b></a>
  &nbsp;·&nbsp;
  <a href="https://ko-fi.com/stinkoh"><b>Support it</b></a>
</p>

<p align="center">
  <a href="https://github.com/Stink-O/orbital-laser/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/Stink-O/orbital-laser"></a>
  <a href="https://github.com/Stink-O/horizon/tree/mod-api-input-ui-render-world"><img alt="Horizon mod API 0.1 + input, ui, render, world" src="https://img.shields.io/badge/Horizon%20mod-input%20%C2%B7%20ui%20%C2%B7%20render%20%C2%B7%20world-62b47a"></a>
  <img alt="Tested on Linux" src="https://img.shields.io/badge/tested%20on-Linux-informational">
  <img alt="Rust" src="https://img.shields.io/badge/Rust-WebAssembly-b7410e?logo=rust&logoColor=white">
  <a href="LICENSE"><img alt="MIT license" src="https://img.shields.io/badge/license-MIT-blue"></a>
  <a href="https://ko-fi.com/stinkoh"><img alt="Support on Ko-fi" src="https://img.shields.io/badge/Ko--fi-support-ff5e5b?logo=ko-fi&logoColor=white"></a>
</p>

**A Java Edition port is on the way.** After leadership issues around Horizon, and seeing the project as a sinking ship,
I've decided to port Orbital Laser directly to Minecraft Java Edition. I have a working build and I'm ironing out its
issues now. Until it's out, this Horizon version keeps working: `./play.sh` sets up everything it needs from this repo
and my fork.

> [!TIP]
> **Make your own giants.** Each of the Colossi started as four pictures of it: front, back and both sides.
> [Tripo](https://tripo.pxf.io/xJdOKy?p.invite_code=8615S1) turned them into a textured 3D model and [model2mc](https://github.com/Stink-O/model2mc) turned that
> into blocks. If you'd like to support me **and** get a discount on a 3D model generator for your own projects,
> **[use my link](https://tripo.pxf.io/xJdOKy?p.invite_code=8615S1)** or the code `8615S1`: you start with 500 free credits, and the code takes 60% off your first
> month of Pro. *(Affiliate link.)*

<p align="center">
  <img alt="The Colossi: a stone giant swings its glowing hammer over the land, more giants rising in their dust beyond" width="720" src="docs/85-colossi-slam.jpg">
</p>

> [!WARNING]
> **Strikes wreck the land for good.** Use a throwaway world or back yours up. The Planet Killer leaves a crater
> 480 blocks across, the Fold one about 530 and the Supervolcano a caldera about 560, so stand well back. The wheel's TERRAIN DAMAGE switch (or `/orbital terrain off`) makes strikes
> light and sound only. [What each laser destroys](docs/HOW-IT-WORKS.md#what-each-strike-destroys).

**How to play.** Orbital Laser runs on the Orbital Laser build of Horizon ([Getting started](#getting-started)), which
has every laser. The native version for regular Horizon is off for now: Horizon's launcher moved to a new mod format
on 18 November and no longer installs it ([Native version](#native-version-regular-horizon)). You need your own copy
of Minecraft Java Edition 26.3: nothing from Minecraft is in this repository or the downloads. [Setup](docs/SETUP.md)
has every step and option.

**Early and experimental.** Developed and tested on one Linux PC (Fedora, NVIDIA). Reported working on Windows 11 by
a user (the fork built from source); on macOS the Downfall's effects may not draw. The ready-built Horizon is for
Linux x86-64, with a Windows test build that has only been run under Wine so far.

**Contents:** [New in 0.5.20](#new-in-0520) · [Getting started](#getting-started) · [Native version](#native-version-regular-horizon) ·
[How to play](#how-to-play) · [The lasers](#the-lasers) · [If something goes wrong](#if-something-goes-wrong) ·
[Credits and licence](#credits-and-licence)

**More:** [Setup](docs/SETUP.md) · [Playing](docs/PLAYING.md) · [The lasers](docs/LASERS.md) ·
[Troubleshooting](docs/TROUBLESHOOTING.md) · [How it works](docs/HOW-IT-WORKS.md) · [Changes](docs/CHANGES.md)

## New in 0.5.20

A new laser, **the Unloading**. The world is scanned from the block you aim at, then lets go and falls into a void
from the horizon inward, chunk by chunk, each one losing its textures, turning to the pink and black missing texture
and dropping away from grass to bedrock, the sky coming down with it in plates. Behind it is the void: the chunk grid
carried on for ever, other worlds hanging in it and signs reading "Unloading terrain". When one chunk is left, the one
you aimed at, the world loads back as a wave from the middle outward, the fall played backwards, and is switched back
on from that chunk in a front of green light with a pillar on every chunk. Near the target about 380 chunks really go:
it leaves a hole about 350 blocks across down to the bottom of the world, the last chunk standing in its middle. If the
ground goes out from under you, the void catches you and carries you to the last chunk (`/orbital knockback off` leaves
you alone; holding sneak breaks free). It's in the wheel's EARTH class and `/orbital unloading`. It isn't in the
native version. [More on the Unloading](docs/LASERS.md#the-unloading).

<p align="center">
  <img alt="The land breaking up into chunks and falling into a dark void, plates of sky falling with it" width="720" src="docs/91-unloading-fall.jpg">
</p>
<p align="center">
  <img alt="One chunk of land standing alone in the void, a few plates of sky falling past it" width="356" src="docs/92-unloading-last-chunk.jpg">
  <img alt="A wall of green light running out over the land from the last chunk, pillars of light standing on every chunk" width="356" src="docs/94-unloading-switch-on.jpg">
</p>

> [!CAUTION]
> **Photosensitivity and motion:** every chunk and every tile of the sky flickers to a pink and black checker for
> under half a second before it goes, hundreds of them, and again for an instant as each one comes back (about 33 to 37
> seconds). Near the end a wave dims the world and closes in a flash on the aimed block at about 39.7 seconds, and the
> world is switched back on in about two seconds of bright green and white light, pillars of light and every chunk
> flashing as its textures come back. The camera shakes as the last chunks go and at the end, and the void carries you
> through the air. No setting softens it.

It deletes everything in those chunks, chests included: fire it in a world you don't mind losing a piece of, or with
`/orbital terrain off`, which plays the same picture and deletes nothing. The fork version needs `orbital-mod-api-14`,
as 0.5.19 did. [All the changes](docs/CHANGES.md#0520).

## New in 0.5.19

**A new laser wheel.** Press **R** with the Designator in hand, as before. The wheel now shows one class of lasers at
a time, as blades round a hub: BEAMS, ORBIT, BOMBS, STORMS and EARTH, every laser's name by its icon. The arrows either
side, the scroll wheel or the left and right arrow keys turn to the next class. Point at a laser and the hub shows what
it does to the land, from above and to scale: its crater, how far it flattens everything standing, how far it marks the
land, and where you would stand. That laser's own settings are right under it, and a plate under the wheel has its
picture, what it does to you, its crater, how long it runs, its range and how often you have fired it. TERRAIN DAMAGE
is at the top left, and SETTINGS at the top right has the rest. Your settings carry over and every `/orbital` command
works as it did. [More on the wheel](docs/PLAYING.md#the-wheel).

<p align="center">
  <img alt="The new laser wheel: one class of lasers as blades round a hub, the hub showing the pointed laser's crater from above, a plate with its picture and numbers under it" width="720" src="docs/88-wheel.jpg">
</p>

**Over the game.** The status panel and the action bar's countdown are gone. While you hold the Designator, the loaded
laser's icon and name show over the hotbar, and holding right-click fills a ring round the crosshair.

**No more freeze when a laser loads.** A laser's effects are built the first time it is loaded, which for the biggest
takes most of a minute the first time. The game used to freeze for that. Now it carries on, with `LOADING` over the
hotbar until the laser is ready.

**The Earthquake erupts.** With terrain damage on, the lava in its trench now bursts into a curtain of fountains along
the fault, throwing lava bombs that leave magma and blackstone where they land. Once the land is still, up to four big
blocks of the low side's edge break loose one after another, lean out over the trench and sink into the lava, and an
aftershock jolts the land once more before it settles. A fracture line now races ahead of each crack, throwing the land
beside it up in slabs. And what you built on land it moves keeps its shape now: stairs, slabs, fences, doors and the
like are set down as they stood. [More on the Earthquake](docs/LASERS.md#the-earthquake).

<p align="center">
  <img alt="The Earthquake erupting: lava fountains along the trench under the new cliff, lava bombs in the air and a slab of the low side tilted into the lava" width="720" src="docs/90-earthquake-eruption.jpg">
</p>

**Setup in one command.** Unzip the download and run `./play.sh`: the first time it downloads the Orbital Laser build
of Horizon after asking, has Horizon's resources made from your own Minecraft, installs the mod and starts the game.
[Getting started](#getting-started).

The fork version needs the new release `orbital-mod-api-14`: an older build won't start it. The native version is still
off: see [Native version](#native-version-regular-horizon). [All the changes](docs/CHANGES.md#0519).

Earlier versions: [docs/CHANGES.md](docs/CHANGES.md).

## Getting started

The fork version, on the Orbital Laser build of Horizon. You need Linux (x86-64), Python 3 and your own Minecraft
Java Edition 26.3, played once from your launcher. On Windows or macOS, see [Setup](docs/SETUP.md#fork-version).

1. **Download** `orbital-laser-v0.5.20.zip` from the
   [latest release](https://github.com/Stink-O/orbital-laser/releases/latest) and unzip it.
2. **Run `./play.sh`** in a terminal, from that folder. The first time it sets everything up, a line for each step:
   - **The game.** It downloads the Orbital Laser build of Horizon (release `orbital-mod-api-14`, about 25 MB, from
     [Stink-O/horizon releases](https://github.com/Stink-O/horizon/releases)) to `~/horizon-orbital`. It says what
     and from where and asks first.
   - **Resources.** Horizon holds nothing of Minecraft's: it makes what it needs once from your own copy, in a
     minute or two. Nothing is downloaded for that.
   - **The mod.** It installs it into Horizon's game folder.
   - **Play.** It starts a creative test world called OrbitalTest.

   If it needs something from you it stops and says what. Most likely that's the Minecraft 26.3 server jar: it prints
   the address, you download it into your Downloads folder and run `./play.sh` again. Minecraft is never downloaded
   for you.
3. **In the game,** type `/orbital give` for the Designator.

From then on `./play.sh` just starts the game (`./play.sh MyWorld` for a world of yours: back it up first). Always
start the game this way: Horizon's own launcher, or a stock `horizon-client`, can't run the mod. For a new version of
the mod, unzip it and run its `./play.sh`: it updates what is installed. Every step by hand, and the options:
[Setup](docs/SETUP.md#fork-version).

## Native version (regular Horizon)

Horizon's launcher moved to a new mod format on 18 November 2026 and no longer installs `.hnmod` mods, so Orbital
Laser isn't on its Mods page any more. The last native file, `orbital-laser-native-v0.5.17.hnmod` (every laser but the
Fold and the Earthquake), stays on the [0.5.17 release](https://github.com/Stink-O/orbital-laser/releases/tag/v0.5.17)
for Horizon builds from before the change. For now, play the [fork version](#getting-started).
[More in Setup](docs/SETUP.md#native-version-regular-horizon).

## Set it up with an AI agent

If you use a coding agent (Claude Code, Codex, Cursor and the like), paste it this and it can do the whole setup on
your computer. [AGENTS.md](AGENTS.md) has the same guidance for agents that read the repository themselves.

````text
Set up Orbital Laser on this computer and get one test strike working: https://github.com/Stink-O/orbital-laser

It is a mod for Horizon, the Rust rewrite of Minecraft Java, and it runs on a Horizon fork. Read README.md,
docs/SETUP.md and AGENTS.md in the repository first, and follow them over anything you remember: they name
the fork release, the Minecraft version and the commands for the current release.

Rules:
- Minecraft is not included. Use my own copy of the version the docs name; if I don't have it, stop and tell me.
- Use the fork's build: its download if there is one for my system, and ask before building from source.
- The release zip's orbital-setup.py does the setup, and `python3 orbital-setup.py --check` says what is missing
  without changing anything. It asks before it downloads: ask me, then run it with --yes.
- Ask before installing any tool or package. Install the mod with the game closed.
- Strikes wreck the land for good. Use only the throwaway world play.sh makes, test with terrain damage off
  first, and ask me before the first strike with it on.
- Keep any workaround small and tell me what you changed.

Then: install the fork's build and the mod, start the game, give me the Designator, fire one strike with
terrain damage off, check there are no errors in chat, and tell me how to open the wheel, fire and rebind
the keys. If a step fails, show me the command and its message before you try a fix.
````

## How to play

1. Type **`/orbital give`** for the **Orbital Laser Designator**.
2. **Pick a laser.** Press **R** with the designator in hand (or type `/orbital wheel`) and the laser wheel opens on
   one class of lasers: BEAMS, ORBIT, BOMBS, STORMS or EARTH. The arrows either side of the wheel, the scroll wheel or
   the left and right arrow keys turn to the next class. Point at a laser: the middle of the wheel shows what it does
   to the land, to scale, with that laser's own settings under it, and the plate under the wheel says what it leaves.
   Click the laser to load it. TERRAIN DAMAGE is at the top left, SETTINGS at the top right, and Escape or the wheel's
   key closes the wheel.
3. **Fire.** Hold the designator, aim at a target and **hold right-click** for under a second. A ring fills round the
   crosshair and a countdown shows over the hotbar, then the strike lands where your crosshair is. While it says
   `LOADING` the laser's effects are still being built and the designator only clicks: press again once it has gone.
4. **Stop.** Only one strike runs at a time. The wheel's STOP STRIKE button or `/orbital stop` ends it there and then
   (what it has already done to the world stays).

`/orbital terrain off` makes strikes light and sound only. Several lasers have bright flashes or hard cuts over the
whole picture; each laser's photosensitivity note is in [The lasers](docs/LASERS.md), and `/orbital impactframes off`
leaves out the Rod's and the Convergence's impact frames. The rest of the wheel, being caught in the Hurricane,
the Tsunami or the World Eater, and every command: [Playing](docs/PLAYING.md).

## The lasers

Twenty-five lasers, in five classes on the wheel: BEAMS, ORBIT, BOMBS, STORMS and EARTH. Each name links to its full
description, which says its class.

| | |
|---|---|
| <img alt="A plasma beam with forked lightning, a shockwave ring and a molten crater" width="240" src="docs/02-impact.jpg"> | **[Plasma](docs/LASERS.md#plasma)**: a raging beam with forked lightning that fuses the crater into glass, obsidian and magma. |
| <img alt="A Godly strike: a pillar of light, six pillars of light round a golden sigil, halo rings and wings in the sky" width="240" src="docs/06-godly.jpg"> | **[Godly](docs/LASERS.md#godly)**: the clouds part, a pillar of light comes down and the crater turns to quartz and gold. |
| | **[Black Hole](docs/LASERS.md#black-hole)**: a singularity opens over the target, tears the ground up into orbit and drags the land into spiral arms. |
| <img alt="The big impact: a fireball tearing open with burning ejecta thrown out every way" width="240" src="docs/09-meteor-impact.jpg"> | **[Meteor Storm](docs/LASERS.md#meteor-storm)**: 72 meteors pound the land round the target, then one the size of a hill hits it. |
| <img alt="A vast dark metal ship lit with green seams hanging over the land, its green beam striking the ground" width="240" src="docs/11-mothership.jpg"> | **[Mothership](docs/LASERS.md#mothership)**: a kilometre-long ship drills a shaft to bedrock and cuts a molten trench with its beam. |
| <img alt="The burning ship ploughing into a mountain, earth flung up along its sides, smoke trailing behind" width="240" src="docs/15-downfall-crash.jpg"> | **[Downfall](docs/LASERS.md#downfall)**: a meteor brings the Mothership down; it buries itself and its black hole engine swallows the wreck. |
| <img alt="The Planet Killer's towers on the horizon striking the ring of light in the sky with bolts of lightning" width="240" src="docs/17-planet-killer-lightning.jpg"> | **[Planet Killer](docs/LASERS.md#planet-killer)**: seven towers strike a ring in the sky, and its beam leaves a crater 480 blocks across. |
| <img alt="Prism beams and an aurora over the crystal spires as they resonate" width="240" src="docs/22-crystal-bloom-prism.jpg"> | **[Crystal Bloom](docs/LASERS.md#crystal-bloom)**: crystal spires burst out of the land and shatter, leaving a geode crater. |
| <img alt="The finished pit, waterfalls pouring over its rim into the dark" width="240" src="docs/28-sinkhole-aftermath.jpg"> | **[Sinkhole](docs/LASERS.md#sinkhole)**: the land caves in, slab by slab, into a pit about 225 blocks across and down to bedrock. |
| <img alt="The column of smoke rising out of the crater, the bomb's trail still hanging in the sky" width="240" src="docs/32-payload-column.jpg"> | **[Payload](docs/LASERS.md#payload)**: a fireball comes down from orbit on one long arc and leaves a bomb crater. |
| <img alt="The mushroom cloud towering over its crater" width="240" src="docs/35-nuke-cloud.jpg"> | **[Nuke](docs/LASERS.md#nuke)**: a bomb from orbit bursts into a mushroom cloud and flattens the land out to about 230 blocks. |
| <img alt="The radiant burst as it strikes, rays fanning out over the land" width="240" src="docs/39-rod-burst.jpg"> | **[Rod from God](docs/LASERS.md#rod-from-god)**: a colossal rod dropped from orbit, left standing in a crater lined in white and gold. |
| <img alt="The final strike hitting the target, the land round it lit up" width="240" src="docs/43-supercell-strike.jpg"> | **[Supercell](docs/LASERS.md#supercell)**: a storm called down, lightning all over the land, then one colossal strike. |
| <img alt="The hurricane's eyewall towering over the land, lightning in it and debris whirling round" width="240" src="docs/branding/hurricane-card.jpg"> | **[Hurricane](docs/LASERS.md#hurricane)**: a hurricane some 3,500 blocks across tears up the land round its eye and carries you round with it. |
| <img alt="The wall close to, nearly black, long streaks of foam drawn up its face and a boiling brown foot on the land" width="240" src="docs/46-tsunami-wall.jpg"> | **[Tsunami](docs/LASERS.md#tsunami)**: a wall of water 320 blocks high comes in over the land and rolls over you. |
| <img alt="The whole world on the walls of a tube, a hole of stars in its roof" width="240" src="docs/50-fold-tube.jpg"> | **[The Fold](docs/LASERS.md#the-fold)** (fork only): a drop of liquid metal goes into the land and folds the world up round you. |
| <img alt="The column at sunset, lightning down through it and plates of crust hanging in the air" width="240" src="docs/55-supervolcano-column.jpg"> | **[Supervolcano](docs/LASERS.md#supervolcano)**: the land erupts and falls into a caldera about 560 across. |
| <img alt="A huge eye looking through the black hole in the cracked sky, broken panes round it, one falling" width="240" src="docs/59-skybreak-eye.jpg"> | **[The Sky Breaks](docs/LASERS.md#the-sky-breaks)**: a fist punches through the sky, an eye looks through, and panes of sky fall into the land. |
| <img alt="The blasts walking in across the land" width="240" src="docs/64-carpetbomb-run.jpg"> | **[The Carpet Bomb](docs/LASERS.md#the-carpet-bomb)**: a bomber walks a line of thirteen blasts across the land towards you. |
| <img alt="The worm's body arched over the jungle, diving back into the land" width="240" src="docs/68-worldeater-arch.jpg"> | **[The World Eater](docs/LASERS.md#the-world-eater)**: a worm the size of a mountain bursts out of the land and comes after you. |
| <img alt="The column of fire and the column of light meeting in the air over the target" width="240" src="docs/73-convergence-clash.jpg"> | **[The Convergence](docs/LASERS.md#the-convergence)**: the Nether and the Aether fight over the target and tear the land in two. |
| <img alt="The land torn open along the fault, one side thrust up into a cliff over a trench of lava" width="240" src="docs/78-earthquake-cliff.jpg"> | **[The Earthquake](docs/LASERS.md#the-earthquake)** (fork only): the land splits along a fault and your side is thrust up into a cliff over a canyon of lava. |
| <img alt="A five-pointed star burnt into the land, lava in its cracks, the forest flattened round it" width="240" src="docs/80-sixstars-crater.jpg"> | **[The Six Stars](docs/LASERS.md#the-six-stars)**: a wanted level climbs to six stars, the last one tears out of the screen as a burning star the size of a hill and lands, leaving a star burnt into the land. |
| <img alt="A kneeling stone statue of a giant over a terraced crater, more statues behind it" width="240" src="docs/87-colossi-statues.jpg"> | **[The Colossi](docs/LASERS.md#the-colossi)**: five stone giants rise in a ring, hammer the land until it blows, and are left kneeling as stone statues round the crater. |
| <img alt="The land breaking up into chunks and falling into a dark void, plates of sky falling with it" width="240" src="docs/91-unloading-fall.jpg"> | **[The Unloading](docs/LASERS.md#the-unloading)**: the world is scanned, lets go and falls into a void chunk by chunk, the sky with it, until one chunk is left; then it loads back and is switched on again. |

## If something goes wrong

- **No wheel, no `/orbital` command, or Options → Mods says *capability world is for server mods*.** That's stock
  Horizon or an older fork build: start the game with `./play.sh` on the fork's release `orbital-mod-api-14` or newer. On
  **Options → Mods**, Orbital Laser's row says why if it stopped.
- **`./play.sh` stops part way through setting up.** It says what it needs. `python3 orbital-setup.py --check` lists
  what is there and what is missing, and changes nothing.
- **`NO TARGET IN RANGE`.** You're aiming at the sky, too far, or at unloaded chunks.
- **The designator only clicks.** A strike is already under way (wait for it, or end it with `/orbital stop`), or the
  loaded laser's effects are still being built: it says `LOADING` over the hotbar until they are.

The rest, and the known gaps (performance, macOS, single player): [Troubleshooting](docs/TROUBLESHOOTING.md). To build
the mod from source or change it, see [CONTRIBUTING.md](CONTRIBUTING.md).

## Support it

Orbital Laser is free and always will be. If you've enjoyed it and want more strikes, you can buy me a coffee on
[Ko-fi](https://ko-fi.com/stinkoh). It goes straight into the hours behind the next one.
Making your own models in [Tripo](https://tripo.pxf.io/xJdOKy?p.invite_code=8615S1) through my link helps too, and costs you nothing extra (affiliate link).

## Credits and licence

Orbital Laser is under the MIT License (`LICENSE`). Third-party notes are in `NOTICE`. It is built on
Horizon by Ludovic and contributors (MIT), and the Orbital Laser build of Horizon
([Stink-O/horizon](https://github.com/Stink-O/horizon/tree/mod-api-input-ui-render-world)) is a fork of it.

**The Colossi's giants and hammer** were made in [Tripo](https://tripo.pxf.io/xJdOKy?p.invite_code=8615S1) and turned into blocks with
[model2mc](https://github.com/Stink-O/model2mc); that laser was sponsored by Tripo.

**Java Edition port:** [@Ramingen](https://github.com/Ramingen) is porting Orbital Laser to Minecraft Java Edition,
starting with Fabric ([#6](https://github.com/Stink-O/orbital-laser/pull/6)), with NeoForge and Forge to follow. The work
lives on the [`java` branch](https://github.com/Stink-O/orbital-laser/tree/java) until it's done.

Minecraft is a trademark and work of Mojang Studios and Microsoft. Orbital Laser is an independent fan project, not made
by or affiliated with Mojang, Microsoft or Horizon's author, and it contains none of their code, textures or sounds. You
need your own copy of Minecraft.
