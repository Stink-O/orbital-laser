# Parity checklist

Every feature of the Horizon version (0.5.19, and the Unloading from Horizon's own branch of it), with where the Java port
stands. [../PARITY.md](../PARITY.md) is the summary, and says how each laser's plan was compared with the Rust's; this page goes
feature by feature. Change both when a feature changes.

**Status:** **done** (it is there and does what Horizon's does), **partial** (there, with the differences in its notes),
**missing**. "In-game check pending" means nobody has looked at it in the game yet.

## Lasers

"Look" is the laser's screen pass, "Sound" its sound events, "World" what it does to the land, the mobs and the player. The plans
are the Rust's, number for number; `tools/parity/compare.py LASER --java` compares every event they make.

| Laser | Look | Sound | World | Notes |
|---|---|---|---|---|
| Plasma | done (`strike` pass) | done | done | `StandardPlan`; plan PARITY with the Rust |
| Godly | done (`strike` pass) | done | done | `StandardPlan`; plan PARITY with the Rust |
| Black Hole | done (`blackhole` pass: strike.wgsl with its debris worked out on the client, `blackhole/BhDebris`) | done | done | `StandardPlan`; plan PARITY with the Rust |
| Meteor Storm | done (`meteor` pass: strike.wgsl with its meteors worked out on the client, `meteor/MtRocks`) | done | done | `MeteorPlan`; plan PARITY with the Rust |
| Mothership | done (`strike` pass) | done | done | `MothershipPlan`; plan PARITY with the Rust; APPROACH, ARRIVAL and COLOUR |
| Downfall | done (own pass; on the wheel since 2026-11-23, client test to its end) | done | done | plan PARITY with the Rust |
| Planet Killer | done (own pass; on the wheel since 2026-11-23, client test to its end) | done | done | plan PARITY with the Rust |
| Crystal Bloom | done (own pass; on the wheel since 2026-11-23, client test to its end) | done | done | plan PARITY but one piece's landing word (-7e-15 vs 0) |
| Sinkhole | done (own pass; on the wheel since 2026-11-23, client test to its end) | done | done | plan PARITY with the Rust (its reads through `world.Columns`) |
| Payload | done | done | done | 0.5.16's plan in `payload/`, its land through `world/BlockEdits`; `tools/parity/compare.py` matches the Rust on every event; in-game check pending |
| Nuke | done | done | done | 0.5.16's plan in `nuke/` (its wave through `world/BlockEdits`); `tools/parity/compare.py nuke` PARITY; the shove through `Plan.Shove` (the KNOCKBACK switch); main and alt blast sounds; FOLLOW |
| Rod from God | done (own pass, half stage, impact frames) | done | done | 0.5.16's plan in `rod/`; `tools/parity/compare.py rod` PARITY; the wheel's IMPACT FX row and KNOCKBACK |
| Supercell | done (pass translated, half stage too; in-game check pending) | done | done | 0.5.16's plan in `supercell/`; `tools/parity/compare.py supercell` matches the Rust on every event; fires set on the ground not the treetops (no MOTION_BLOCKING run in `Blocks`) |
| Hurricane | done (pass translated, half stage too, the debris in the game's own block textures (`client/BlockAtlas`); client test) | done | done | 0.5.16's plan in `hurricane/`; `tools/parity/compare.py hurricane` matches the Rust on every event (the village land: houses, its west edge not loaded); the wind carrying the firer is `HuCarry`/`HuCarrier` through the carries' link (`CarryLink`, `client/CarryClient`, 2026-12-03) |
| Tsunami | done (the debris in the game's own block textures (`client/BlockAtlas`)) | done | done | 0.5.16's plan in `tsunami/`; `tools/parity/compare.py tsunami` matches the Rust on every event; the surge (the water carrying the firer) is `TsSurge`/`TsCarrier` through the carries' link (`CarryLink`, `client/CarryClient`, 2026-12-03); in-game check pending |
| Convergence | done (the islands in the game's own block textures (`client/BlockAtlas`)) | done | done | 0.5.16's plan in `convergence/`; `tools/parity/compare.py convergence` matches the Rust on every event but the stage ticks (`job`) of its fuel meter; in-game check pending |
| The Fold | done (shader translated, `[post pass too]` of fold_warp.wgsl included; no half stage: the Rust has none; the world warp itself is `client/warp/WorldWarp`'s, called by `client/FoldWarp` at the Rust's points; Distant Horizons' far land takes it too since 2026-11-28, `client/warp/DhWarp`, and the land's top is no longer painted as its underside's rock, `build_warp.py`'s `orbDdy`; not yet seen in the game) | done | done | 0.5.16's plan in `fold/` (the sounds and jolts, the crease pattern's crater and its plates, fissures, rubble, felled trees, falling blocks and the blocks peeling off along the creases, fires); `tools/parity/compare.py fold` matches the Rust on every event in six scenarios (the umbrella, waterbomb and diagonal patterns, a far player, one in the crater, terrain off); the crease pattern is always the umbrella in the game (no wheel row for it yet); the player's flight is not held to vanilla's while the sphere is shut round them (there is no flight setting); edits are paced by the frame time throughout (the Rust lets them go in unpaced while the land is held, `Pace::hidden`) |
| Sky Breaks | done (pass translated, half stage too; the island in the game's own block textures (`client/BlockAtlas`); client test) | done | done | 0.5.16's plan in `skybreak/`; `tools/parity/compare.py skybreak` matches the Rust on every event in four scenarios; the Rust's `Act::Data` is a one-word `Plan.Words`, `Blocks.sent` is `Blocks.made` (called by `BlockEdits` as an edit goes in); `Act::Cleanup` has no counterpart (a stopped strike leaves a half-built pane as it is) |
| Supervolcano | done (pass translated from `volcano.wgsl` + `volcano_mount.wgsl`, half stage too; in-game check pending) | done | done | 0.5.16's plan in `supervolcano/`; `Strike` moves the vent to 1,000 in front of the player before planning (`VolcanoPlan.vent`); the table is read from a 4096-wide texture 47+ rows tall; `Act::Hand` left out (off in the Rust) |
| Earthquake | done (pass and world warp from Horizon 0.5.19, `431579c3`: the lips' heave, the eruption along the lake, the blocks of the low side going into it, the aftershock; the falling trees, the lip's slabs and the blocks drawn as the warp's copy, single player) | done as scheduled (the synthesized take only; no `/orbital quakesound real`; 0.5.19's eruption, surge, aftershock and calves fire at their beats in the log, not heard by anyone in the port; the hand's cues reach the player since 2026-11-30) | done | 0.5.19's plan in `earthquake/` (`EqErupt` new); `tools/parity/compare.py earthquake` matches the Rust on every event in seven scenarios; what is built keeps its block states on moved land, and its block entities what they hold (the port's own) |
| Six Stars | done (pass translated from `sixstars.wgsl`, half stage too) | done (the Rust's 17 files) | done | 0.5.18's plan in `sixstars/` (the Rod's land work over a five-pointed crater); `tools/parity/compare.py sixstars` matches the Rust on every event in five scenarios but the stage ticks (`job`) of its fuel meter; no FLASHES row on the wheel (`/orbital impactframes off`), no HEAT RISING countdown |
| Colossi | done (pass translated, half stage too; `gl` locals renamed, an integer select made on floats, the marches' jitter keyed to the seconds at 60 a frame: the port's `time.y` is the time of day) | done | done | 0.5.18's plan in `colossi/`; `tools/parity/compare.py colossi` matches the Rust 0.5.18 dumps on every event in four scenarios; positioned sounds (`Act::Sound` with a point) are `playsound ... block @s X Y Z` played at that point by `StrikeViewers.followingSound` |
| Unloading | done (pass translated from `unloading.wgsl` with its void and falling land; no half stage; `gl` renamed, a sky pixel's direction from `RAY_DEPTH`, `dFdy` turned over, the game's block atlas, the game's own sky colour) | done (its 40 files) | done | Horizon's branch at 6fd95b47 (not released there) in `unloading/`; `tools/parity/compare.py unloading` matches the Rust on every event in six scenarios; the void's carry and the plates' anchor run beside the plan (`UlHand`); on the Uplink in EARTH with its own plate (the port's own: Horizon 0.5.19 has none) |

Every laser's pass is generated from the Rust's WGSL by `tools/build_shader.py` (`../tools/README.md`); none is drawn by hand.

## Items and input

| Feature | Status | Notes |
|---|---|---|
| Orbital Override item (hold right-click to fire) | done | held 12 ticks (0.6 s), range 1000 blocks |
| No Orbital Remote item (Horizon removed it in 0.5.9) | done | |
| `R` opens the wheel with the Orbital Override in hand, rebindable under Controls | done | `/orbital wheel` opens it anywhere |
| The Orbital Override's model, textures and name | done | its own 3D model in the hand (`models/item/override/`), `item.orbitallaser.orbital_override` in `lang/en_us.json` |
| The lasers' icons | done | an item model each (`items/LASER_icon.json`, `textures/item/`), drawn by the wheel; not items you can hold |
| Sounds: one sound event for each key of the Rust's sounds.json | done | `OrbitalSounds`; the files are the Rust's |
| Names from before the mod id was `orbitallaser` | the port's own | the old `orbital:` item and sound ids kept as aliases (`OldIds`), so a world from an older build loads with its Overrides |

## The wheel

Horizon 0.5.19's wheel is the Uplink: one class of lasers at a time as blades round a hub, a plate under it, a settings page.
The Java one is that code ported (`common/src/main/java/dev/orbital/uplink/`, `client/wheel/WheelScreen.java`, `client/wheel/`; every shape
compared with the Rust's own output in the unit tests, and seen in the real client, 2026-11-29).

| Feature | Status | Notes |
|---|---|---|
| Classes (BEAMS, ORBIT, BOMBS, STORMS, EARTH), blades with icon and name | done | opens on the loaded laser's class; `uplink/Catalog` |
| Turning the class: arrows, scroll wheel, arrow keys, right-click | done | at most a turn every 0.28 s by key or scroll |
| Load a laser: a click on its blade, or Enter | done | the screen closes at once, the wheel's leaving drawn over the game |
| The hub's target view (crater, flattened ring, reach, YOU, trenches, wrecks, swaths, numbered rings) | done | the Rust's own footprints (`assets/orbitallaser/uplink/footprints.txt`) |
| The laser's own rows: BLAST SOUND, KNOCKBACK, FOLLOW CAMERA, IMPACT FRAMES, FLASHES, PATTERN, TAKE, APPROACH, ARRIVAL, COLOUR | done | a click on one of a laser not loaded loads it, the wheel staying open; one ship colour for both ship lasers (Horizon: one each) |
| The plate: picture, name, what it does to you, CRATER, FLATTENS, RUNS, RANGE, FIRED | done | pictures in `textures/gui/uplink/` |
| UNFIRED on blades, counts on the arrows, FIRED on the plate | done | `config/orbital-fired.txt` |
| LOADED, and LOADING while the laser's effects are built | done | |
| TERRAIN DAMAGE (top left), STOP STRIKE beside it | done | |
| SETTINGS page: TERRAIN DAMAGE, QUALITY, SHOW LOADED LASER, FLY SPEED, SEED with LOCKED/RANDOM | done | QUALITY: FULL, FAST and PERFORMANCE (2026-12-01); seeds 0-999 (Horizon's 1-997) |
| The line about the view settings (NEEDS ..., ... RECOMMENDED) | done | names Distant Horizons (Horizon: LOD Distance); the far terrain is Distant Horizons' own render distance |
| The world blurred and darkened under it, easing in and out | done | the game's menu blur at the player's own setting, in whole steps of its radius |
| MESSAGES switch | not on the wheel (nor on Horizon's) | `/orbital messages on\|off` works |

## Commands

| Command | Horizon 0.5.19 | Java |
|---|---|---|
| `/orbital give` | yes | done |
| `/orbital wheel` | yes | done |
| `/orbital plasma`, `godly`, `blackhole`, `meteor`, `mothership` | yes | done |
| `/orbital downfall`, `planetkiller`, `crystalbloom`, `sinkhole`, `payload`, `nuke` | yes | done |
| `/orbital supercell` | yes | done |
| `/orbital rod`, `hurricane`, `tsunami`, `fold`, `skybreak`, `carpetbomb`, `convergence`, `supervolcano`, `worldeater`, `earthquake`, `sixstars`, `colossi`, `unloading` | yes | done |
| `/orbital terrain on\|off` | yes | done |
| `/orbital stop` | yes | done: every strike ends, its queued work dropped, its chunks let go, its sounds stopped |
| `/orbital skip SECONDS` | yes | done (terrain off only; 0 to 120 s) |
| `/orbital approach`, `arrival`, `colour` | yes | done |
| `/orbital flyspeed N\|reset` | yes | done (1000x at most) |
| `/orbital messages on\|off` | no (not in Horizon 0.5.19) | the port's own: the strikes' action-bar lines on or off |
| `/orbital quality full\|fast` | yes | done for every laser with a half-size stage |
| `/orbital payloadsound main\|alt`, `nukesound main\|alt` | yes | done |
| `/orbital hud on\|off` (the wheel's PANEL) | yes | done |
| `/orbital seed N\|random\|lock` | yes | done |
| `/orbital knockback on\|off` | yes | done |
| `/orbital follow on\|off`, `follow distance N` | yes | done |
| `/orbital impactframes kanada\|blackflash\|cinematic\|off` | yes | done (also `on`) |
| `/orbital shadow on\|off` | yes | done |
| `/orbital carryview turn\|still`, `foldpattern`, `worldeater hunt\|scripted` | yes | done |
| `/orbital quakesound synth\|real` | yes | missing: the synthesized take only |
| `/orbital wormground` | yes (the World Eater's ground, for its developers) | missing |
| `/orbital fire`, `debris`, `lite`, `dhdepth`, `dhwarp`, `farfog`, `ticks` | no | the port's own (fire at the crosshair from a script; instanced debris; the lighter passes; Distant Horizons' depth and warp; far fog; tick timings) |
| `/orbital meter`, `tune`, `hold`, `perf`, `foldstop` | yes (for Horizon's developers: the fuel meter, tuning, the land hold, the perf switches) | missing: the port measures with its own tools (TESTING.md) |

## Settings and behaviour

| Feature | Status | Notes |
|---|---|---|
| Terrain damage off until turned on | done | then kept with the player's settings, as Horizon's |
| No pop-up messages; "NO TARGET IN RANGE" and the Orbital Override's countdown (0.5.8) | done | the countdown on the action bar, every fifth of a second |
| Settings kept between sessions | done | by the player's client, `config/orbital.txt` (`ClientState`), sent to the server as a world is joined |
| Several strikes at once | done | each with its own clock, table and pass, drawn one over another |
| Per-tick budgets (20,000 blocks, 400 commands) | done | shared by every strike on, taking turns (`Strike`) |
| Paced block edits (wait while frames are slow) | done | `world/BlockEdits` and its edit engine (`world/edit`) |
| The fuel meter (the Rust's limit on a call's work) | not needed | Java has no fuel limit; a strike's stages, block commands and spare commands keep to 20 ms of the tick instead, less while the server is behind (`world/TickLoad`) |
| Chunks held loaded while a strike works | done | tickets of the mod's own, never saved with the world (`Strike.registerTickets`) |
| Mobs and dropped items killed within the laser's reach | done | the plans' own `kill` commands, as the Rust's; the server's rules can spare mobs (INSTALL.md) |
| Far targets (land drawn but not loaded on the server) | done | `FarTarget`: vanilla's clip along the view, up to 1,000 blocks, loading the chunks it crosses |
| Sounds that fade with distance | done | PARITY.md, Sounds |
| Camera shake and flashes | done | `ClientFx`: Horizon's camera shake, and colour over the screen |
| The picture's own jolt in the pass | done | in the passes, from the Rust's WGSL |
| Follow camera | done | `client/FollowCam` (follow.rs); the client's own movement |
| Nuke and Rod knockback | done | `Plan.Shove`, with the KNOCKBACK switch |
| Impact frames (Kanada, Black Flash, Cinematic) | done | the Rod and the Convergence; FULL or SOFT flashes for the Six Stars and the Colossi |
| QUALITY FAST (half-size smoke) | done | every laser whose Rust pass has a half stage |
| Cloud shadows (`/orbital shadow`) | done | the Payload's and the Nuke's |
| Iris shader packs | done | the passes drawn after the pack's picture (`mixin/GameRendererMixin`); the world warp under a pack through Iris' own programs (`IrisWarp`; not the ORRERY's islands) |
| Sodium | done | the world warp in Sodium's terrain too (`mixin/warp/Sodium*`) |
| Distant Horizons | done | its far land in the passes' depth (`DhDepth`) and in the world warp (`DhWarp`) |
| Voxy | check | tried on the port's first versions only |
| Multiplayer and dedicated servers | partial (the port's own: Horizon is single player) | two clients on a dedicated server tried (PARITY.md, Features) |
| Windows, macOS | check | Windows tried on the port's first versions only; macOS untried |
| AMD and Intel graphics, the Vulkan backend | check | untried |

## Loaders

| Loader | Status |
|---|---|
| Fabric | done: the port's main loader |
| NeoForge | partial: builds and plays (PARITY.md, Loaders) |
| Quilt | not started (it loads most Fabric mods: try the Fabric jar) |
| Forge | not started |

## Keeping it true

- A row's status changes in the same change that changes the feature, here and in PARITY.md.
- "Done" needs the feature seen working against Horizon's: the same moments side by side for a look, the parity check for a
  plan, the game for anything the player feels ([BUILD-AND-TEST.md](BUILD-AND-TEST.md)).
- A "check" row is an unknown, not a fault: say what was tried when it changes.
