# Playing Orbital Laser

The [Horizon README](../HORIZON.md#how-to-play) has the first steps. This page has the rest: the wheel and its settings, what
shows over the game, how long each strike takes, being caught in one, and every command. [The lasers](LASERS.md) describes each laser.

| The laser wheel |
|---|
| ![The laser wheel on its EARTH class: six lasers as blades round a hub, the hub showing the Earthquake's faults from above with its KNOCKBACK switch under them, and a plate under the wheel with its picture and numbers](88-wheel.jpg) |

## Firing a strike

1. Type **`/orbital give`** for the **Orbital Laser Designator**.
2. **Pick a laser.** Press **R** with the designator in hand (or type `/orbital wheel`) and the laser wheel opens on
   the loaded laser's class. Point at a laser to see what it does, and click it to load it: the wheel closes. Escape
   or the wheel's key closes it without loading anything. [The wheel](#the-wheel) has the rest. Your choices are
   remembered.
3. **Fire.** Hold the designator, aim at a target and **hold right-click** for under a second. A ring fills round the
   crosshair in the laser's colour and a countdown shows over the hotbar (`ACQUIRING TARGET`, `SEISMIC SCAN` for the
   Sinkhole, `DESIGNATING` for the Payload, the Nuke and the Rod, `TRACKING STORM` for the Hurricane, `READING THE SEA`
   for the Tsunami, `ATTUNING` for the Fold, `BREACHING CRUST` for the Supervolcano, `STRAINING THE SKY` for the Sky
   Breaks, `CLEARING THE RUN` for the Carpet Bomb, `STIRRING THE DEEP` for the World Eater, `WORLDS STIRRING` for the
   Convergence, `READING FAULTS` for the Earthquake, `HEAT RISING` for the Six Stars, `WAKING THE GIANTS` for the
   Colossi), then the strike lands where your crosshair is. [Over the game](#over-the-game) has what else shows there.
4. **Caught in the Tsunami?** The water takes you once it is over your head, tumbles you along with it, hauls you to the
   surface after about six seconds, and carries you back as it falls, to be set down near where it took you, facing the
   way it went. Hold **sneak** for half a second to break free. `/orbital knockback off` leaves you standing in it, the picture still drowned.
5. **Caught in the Hurricane?** Its wind picks you up and carries you round the eye. Hold **sneak** for half a second
   to break free; while you fly it leaves you alone, but stop flying for a second while it still blows where you are
   and it grabs you again. If it still has you at 46 seconds it throws you clear (a survival player gets a few seconds
   of Resistance V so the landing doesn't kill them).
6. **Swallowed by the World Eater?** It carries you inside along its tunnel and spits you out where it breaks out
   next, some seconds later; a survival player gets Resistance V so nothing hurts them. Stopping the strike while
   you're inside puts you on the land beside the hole. Holding **sneak** for half a second lets you go where you are,
   underground too. With KNOCKBACK or terrain damage off it can't swallow you.

Only one strike runs at a time. Plasma, Godly and the Black Hole take about 26 seconds, the Planet Killer 30.5, the
Mothership and the Colossi 34, the Carpet Bomb 37.5, the Meteor Storm 38, the Sinkhole 40, the Supercell and the Tsunami
42, the Sky Breaks 49.5, the Earthquake 50, the Six Stars 58, the Crystal Bloom, the Rod from God and the Convergence 60,
the Downfall, the Hurricane and the Fold 64, the Payload 70, the Supervolcano 88 and the Nuke 90; the World Eater's
scripted show takes 46 and its hunt up to 90.

## The wheel

The wheel shows one class of lasers at a time, as blades round a hub: **BEAMS**, **ORBIT**, **BOMBS**, **STORMS** and
**EARTH**. Every laser's name is by its icon. [The lasers](LASERS.md) says which class each is in.

- **Turning the class.** The arrows left and right of the wheel name the class each way: click one, turn the scroll
  wheel, press the left or right arrow key, or right-click for the next. The wheel opens on the loaded laser's class.
- **Loading a laser.** Point at a blade and click, or press Enter: the laser is loaded and the wheel closes. The loaded
  laser's blade is marked `LOADED`. A blade says `UNFIRED` until you have fired that laser once, and each arrow says
  how many of its class are still unfired.
- **The hub** shows the laser you point at (or, with none pointed at, the loaded one): a view from above of what it
  does to the land, to scale. The dark shape is its crater, with a dot in the middle if it goes to bedrock; the ring in
  the laser's colour is how far everything standing is flattened, and a fainter dashed ring how far it marks the land
  at all; trenches, wrecks, swaths and the like are drawn where they lie. The numbered rings are distances in blocks,
  and `YOU` is where you would typically stand.
- **The laser's own settings** are in rows under that view, and the pointer can go down to them without the laser
  changing. A click on one sets it and, if that laser wasn't the loaded one, loads it too, leaving the wheel open.
  - **BLAST SOUND** (the Payload, the Nuke): **MAIN** or **ALT**, as `/orbital payloadsound` and `/orbital nukesound`.
    The Payload's MAIN is deep and rolling, its ALT a sharp crack and a wide roar; the Nuke's MAIN is a hard crack and
    an overdriven boom, its ALT a rounder, bassier boom and a longer thunder roll.
  - **KNOCKBACK** (the Nuke, the Rod, the Supercell, the Hurricane, the Tsunami, the Fold, the Supervolcano, the Carpet
    Bomb, the World Eater, the Convergence, the Earthquake, the Six Stars, the Unloading): whether the blast pushes you,
    the wind or the water carries you, the worm can swallow you or the void carries you to the last chunk. One setting
    for all of them.
  - **FOLLOW CAMERA** (the Nuke, the Payload): the follow camera, as `/orbital follow`.
  - **IMPACT FRAMES** (the Rod from God, the Convergence): **OFF**, **KANADA** (the default), **BLACK FLASH** or
    **CINEMATIC**, as `/orbital impactframes`. The Convergence's impact frames have one look of their own: any of the
    three looks turns them on, and OFF leaves out both lasers' frames.
  - **FLASHES** (the Six Stars, the Colossi): **FULL** or **SOFT**. It is the same setting as IMPACT FRAMES: SOFT is
    its OFF.
  - **PATTERN** (the Fold): its crease pattern, **UMBRELLA** (the default), **WATERBOMB** or **DIAGONAL**, as
    `/orbital foldpattern`.
  - **TAKE** (the World Eater): **HUNT** (the default: it comes after you) or **SCRIPTED** (the one-arch show, the same
    every time), as `/orbital worldeater hunt|scripted`.
  - **APPROACH**, **ARRIVAL** and **COLOUR** (the Mothership, the Downfall): where the ship comes in from, how it
    arrives, and the colour it is lit in.
- **The plate** under the wheel has the laser's picture and name, what it does to you as your settings stand
  (`PUSHES YOU`, `CARRIES YOU`, `SWALLOWS YOU`, `MOVES YOU`, `FLASHING LIGHT`), and its facts: `CRATER`, `FLATTENS`
  (how far out everything standing goes), `RUNS` (the strike's length), `RANGE` (how far the designator reaches with
  it) and `FIRED` (how many times you have fired it).
- **TERRAIN DAMAGE**, at the top left, switches terrain damage on or off (off: light and sound only).
- **STOP STRIKE**, a red button beside it while a strike is under way: it ends the strike there and then (what it has
  already done to the world stays), the same as `/orbital stop`.
- **SETTINGS**, at the top right, opens a page out of the hub; **BACK**, or a click outside the page, goes back to the
  wheel.
  - **TERRAIN DAMAGE**: the same switch.
  - **QUALITY**: **FAST** (the default) draws the Payload's, the Nuke's and the Rod's smoke, dust and trail, the
    Supercell's, the Hurricane's and the Tsunami's weather and water, the Supervolcano's ash cloud, the Sky Breaks'
    dust, the Carpet Bomb's smoke, dust and shockwaves, the World Eater's body and dust and the Convergence's glows
    and rift at half the width and height and lays them over the full-size picture, keeping their edges against blocks
    and the sky; **FULL** draws every pixel (about two to three times the GPU time); **PERFORMANCE** is FAST with the
    World Eater drawn at its lightest (less detail in its body, its dust and the pieces it throws, fewer falling
    blocks, its land's dressing left out).
  - **SHOW LOADED LASER**: whether the loaded laser's mark shows over the hotbar while you hold the Designator.
  - **FLY SPEED**, for getting round the craters: click along the bar for 1x to 40x vanilla's creative flight, or type
    any speed up to 1000x in the box beside it and press Enter.
  - **SEED**: the box shows the last strike's seed, or takes one you type (1 to 997, Enter to set), which is then
    held. **LOCKED** holds the seed, so a strike plays out the same way take after take; **RANDOM** gives every strike
    a fresh one (`/orbital seed`).

If your render distance and LOD Distance won't show a strike, the plate says so in amber: `NEEDS LOD DISTANCE ON` for
the Fold, whose bending land is mostly the far terrain, and `LOD DISTANCE OR A HIGHER RENDER DISTANCE RECOMMENDED` for
a laser whose strike lies or is seen further off than your render distance draws. Both settings are in the game's
Video Settings. It never stops you firing.

## Over the game

- **The loaded laser's mark**, over the hotbar while you hold the Designator: its icon and name, and under the name
  `TERRAIN DAMAGE ON` or `OFF`. SHOW LOADED LASER on the wheel's settings page (or `/orbital hud off`) hides it.
- **The charge**, while you hold right-click: a ring round the crosshair filling in the laser's colour, and over the
  mark the countdown's words with `TERRAIN DAMAGE ON` or `OFF` under them. When the ring is full the strike fires.
- **`NO TARGET IN RANGE`**: you aimed at the sky, too far, or at unloaded chunks.
- **`LOADING`**, with a ring turning round the laser's icon: the game is still building that laser's effects, which
  takes a moment for most and up to most of a minute for the biggest the first time your graphics driver sees them.
  Until it goes the designator fires nothing: a press only clicks, and one held until it has gone fires nothing
  either, so press again. The game carries on meanwhile, and so does the wheel, where the loaded blade and the plate
  say `LOADING` too.
- **The line about your view settings** (as on the plate): on the mark for a few seconds after you load such a laser,
  and under the countdown while you hold right-click.

The strikes themselves put nothing over the hotbar or in chat. F1 hides all of this with the rest of the game's HUD.

## Commands

| Command | What it does |
|---|---|
| `/orbital give` | gives you the Designator |
| `/orbital wheel` | opens the laser wheel |
| `/orbital plasma`, `godly`, `blackhole`, `meteor`, `mothership`, `downfall`, `planetkiller`, `crystalbloom`, `sinkhole`, `payload`, `nuke`, `rod`, `supercell`, `hurricane`, `tsunami`, `fold`, `supervolcano`, `skybreak`, `carpetbomb`, `worldeater`, `convergence`, `earthquake`, `sixstars`, `colossi` | loads that laser |
| `/orbital terrain on\|off` | terrain damage on, or off (light and sound only); also the wheel's TERRAIN DAMAGE switch |
| `/orbital approach ahead\|behind\|left\|right\|overhead` | where the ship comes in from |
| `/orbital arrival snap\|unfold\|warp` | how the ship arrives |
| `/orbital colour green\|red\|amber\|blue\|violet\|white` | the loaded ship's colour |
| `/orbital flyspeed N\|reset` | creative flying speed, N times vanilla's (up to 1000); also FLY SPEED on the wheel's settings page |
| `/orbital hud on\|off` | the loaded laser's mark over the hotbar; also SHOW LOADED LASER on the wheel's settings page |
| `/orbital payloadsound main\|alt`, `/orbital nukesound main\|alt` | the Payload's or the Nuke's blast: the main one or the alternative; also the wheel's BLAST SOUND row |
| `/orbital quality full\|fast\|performance` | the Payload's, the Nuke's and the Rod's smoke, the Supercell's, the Hurricane's and the Tsunami's weather and water, the Supervolcano's ash cloud, the Sky Breaks' dust, the Carpet Bomb's smoke, dust and shockwaves, the World Eater's body and dust and the Convergence's glows and rift at full size, or at half size (faster); `performance` is `fast` with the World Eater at its lightest; kept; also QUALITY on the wheel's settings page |
| `/orbital impactframes kanada\|blackflash\|cinematic\|off` | the Rod from God's impact frames (a fifth of a second of hard cuts as it strikes) in one of three looks (Kanada is the default), or off; the same switch turns the Convergence's own impact frames on or off; kept; also the wheel's IMPACT FRAMES row (and, as on or off, its FLASHES row) |
| `/orbital foldpattern a\|b\|c` | the Fold's crease pattern for its next strike: umbrella (the default), waterbomb or diagonal; kept, also the wheel's PATTERN row |
| `/orbital knockback on\|off` | the Nuke's, the Rod's, the Fold's, the Carpet Bomb's last blast's, the World Eater's and the Convergence's push on you as the blast reaches you, the Supervolcano's ash wall's shove (the camera's jolt stays), and whether the Hurricane's wind or the Tsunami's water carries you off or the World Eater can swallow you; also the wheel's KNOCKBACK row |
| `/orbital worldeater hunt\|scripted` | the World Eater's take: the hunt (the default: it surfaces near you, hop by hop, then comes for you; up to 90 s) or the scripted one-arch show (46 s, the same every time, for filming); kept; also the wheel's TAKE row |
| `/orbital wormground a\|b\|c\|old\|off` | the World Eater's sound as it moves under the ground: three takes (`a`, the default; `b`; `c`), the older loop (`old`) or none (`off`); for this session only |
| `/orbital carryview turn\|still` | while the Hurricane carries you, your view turns a little with you round the storm and sways with the gusts (`turn`, the default), or stays your own (`still`); kept |
| `/orbital follow on\|off` | the follow camera: an orbit round the Nuke's or the Payload's bomb as it comes in. Your mouse sets the angle (the camera sits 70 blocks back along your view), it backs off as the burst nears and orbits the fireball and the cloud, then puts you back where you stood; also the wheel's FOLLOW CAMERA row. Pairs well with the Cinematic Camera key (Options > Controls > Key Binds > Miscellaneous) |
| `/orbital follow distance N` | the follow camera's distance from the bomb, 10 to 400 blocks (70 by default) |
| `/orbital seed N\|lock\|random` | hold every strike's look at seed N (1 to 997), lock it at the last strike's, or go back to a fresh one each time; also SEED on the wheel's settings page |
| `/orbital stop` | ends the strike under way (also the wheel's STOP STRIKE button) |
| `/orbital skip SECONDS` | starts the next strike that far in, to look at one moment (terrain damage off only) |

[How it works](HOW-IT-WORKS.md#commands) has the full details of each command. To rebind **R**: **Options →
Controls → Key Binds**, the *Orbital Laser* section at the bottom (on a native build of Horizon: **Options → Mods →
Orbital Laser → Settings**).
