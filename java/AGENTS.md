# Notes for AI agents: the Java port

You're working on the **Java Edition port** of Orbital Laser: `java/`, a Fabric and NeoForge mod for Minecraft 26.3. The
Horizon version (the Rust mod on `main`) is the reference, and the port should look, sound and play as it does. The repo root's
[AGENTS.md](../AGENTS.md) is about the Rust mod; this file is the short version for the Java one, and [docs/](docs/README.md)
has the rest. Read [PARITY.md](PARITY.md) first: it says what is done and how it was checked.

## Ground rules

- **Strikes are destructive and permanent.** Fire them only in a throwaway Creative world with cheats on. Terrain damage starts
  **off** (`/orbital terrain on`); ask the user before the first strike with it on.
- **Nothing of Minecraft goes in the repo:** no game code (decompiled or not), textures, sounds or data, and no downloaded game
  files. Gradle fetches the game to build against; keep any decompiled sources outside the repo.
- **Java work stays in `java/`**; the Horizon mod is the rest of the repository.
- **Don't hand-edit the generated shaders** (`common/src/client/resources/assets/orbitallaser/shaders/post/*.fsh`). Change
  `tools/build_shader.py` instead and run it again ([tools/README.md](tools/README.md)).
- **Tested on Linux** (Fabric, NVIDIA RTX 4070 SUPER, OpenGL) in the client test, vanilla and with Sodium, Iris with
  Complementary Reimagined, and Distant Horizons (alone, and with Sodium and Iris installed, no pack on: with Iris installed it draws with its own
  OpenGL renderer and hands out only an OpenGL texture number, which `DhDepth.glView` wraps); the port's first version was tried on Windows (NVIDIA, Iris, Voxy).
  macOS, AMD, Intel, Voxy since then, a shader pack on with Distant Horizons, the Vulkan backend and multiplayer are untried: say so
  when you change something they would touch.
- **The mod id is `orbitallaser`** (since 2026-12-03; it was `orbital`, which another mod could take): `fabric.mod.json`,
  `neoforge.mods.toml`, `OrbitalMod.MOD_ID`, every resource (`assets/orbitallaser/`, `orbitallaser:` sounds, items, shaders,
  packets, tickets), the lang keys (`subtitles.orbitallaser.*`, `item.orbitallaser.*`) and the mixin configs
  (`orbitallaser*.mixins.json`). What kept the old name: the Java package `dev.orbital`, the command `/orbital`, the config files
  `config/orbital.txt` and `config/orbital-server.properties`, the `-Dorbital.*` switches, the program cache `.orbital/programs`, the
  game test mod `orbital-test`, and Horizon (`mod/`, whose id stays `orbital`). Horizon's dumps and the wheel's goldens say
  `orbital:`: `tools/parity/compare.py` and `uplink/Kit` read them as `orbitallaser:`. Build an id from `OrbitalMod.MOD_ID` or
  `OrbitalMod.id(...)`, never a literal.
- **The mod's log is quiet in a released jar**: its start, WARN and ERROR. The engines' per-strike summaries and timings (the block
  edit engine, slow ticks and stages, columns never loaded, the land's progress, shaders built) go through `Log.detail`: INFO in a
  development run (Loom's or ModDevGradle's, so the client test, playtest.sh and the sweep drivers still read them), DEBUG in a
  released jar; `-Dorbital.debuglog=true|false` overrides either. A new summary line goes through `Log.detail`, not `LOGGER.info`.
- **Every permission check is in `ServerRules`**: the wheel's FLY SPEED row (`SettingsNet.SetFly`) is for ops on a server, as
  `/orbital flyspeed` is (`mayFlySpeed`); the server tells each client (`flyspeedok`, once a second when it changes) and the wheel
  greys the row out.

## Versions

Minecraft Java **26.3**, Fabric Loader **0.20.1+**, Fabric API **0.165.0+26.3**, NeoForge **26.3.0.119**, Java **25**, Fabric
Loom 1.19, ModDevGradle 2.0.149, Gradle 9.8.2 (the wrapper). Names are Mojang's (the game ships unobfuscated; no mappings layer).

## Commands

```sh
cd java
./gradlew build            # Windows: gradlew.bat build. The Fabric jar is build/libs/orbital-laser-0.1.0.jar
./gradlew :fabric:build    # the Fabric jar alone
./gradlew :neoforge:build  # the NeoForge jar alone: neoforge/build/libs/orbital-laser-neoforge-0.1.0.jar
./gradlew test             # the unit tests (common/)
./gradlew runClient        # the Fabric game (game folder run/)
./gradlew :neoforge:runNeoClient   # the NeoForge game (game folder neoforge/run; -Pextramods=DIR puts DIR's jars in its mods,
                           # -Pwindow=1280x720 -Pquickplay="New World" start it straight into a world)
```

The first NeoForge build downloads NeoForge and the game's assets (online once; later builds can be `--offline`). Played offscreen as
a player plays it: `tools/playtest.sh NAME DRIVER loader=neoforge from=DIR` (DIR a NeoForge game folder: its mods folder holds NeoForge
jars, as `neoforge/testmods/game-all`, made from the test game folder with Sodium, Iris and Distant Horizons' NeoForge builds from
Modrinth: git-ignored, see docs/round-2026-12-02-neoforge/neoforge.md to make it again). The Fabric client game tests (`ctest.sh`)
have no NeoForge counterpart.

Run everything heavy through `tools/capped.sh` (docs/TESTING.md, "Running anything heavy"). Tests that need no one at the keyboard:
`tools/capped.sh ./gradlew runGameTest -Plaser=NAME` (headless server: the land, ticks, leftovers), `tools/ctest.sh NAME`
(the real client offscreen: screenshots, the passes' depth, frame and tick times, memory; `tools/mcctl.py` drives a held game)
and `tools/playtest.sh NAME DRIVER from=COPY` (a copy of a real game folder played offscreen as a player plays it: its own world
and mods, lasers picked and fired at once from far off, the sound recorded for `tools/sounds/heard.py`).
See [docs/TESTING.md](docs/TESTING.md). The owner still plays the result: copy the jar and Fabric API into a Fabric 26.3 instance's
`mods` folder, make a throwaway world, `/orbital give`, one strike with terrain off, then one with it on. See
[docs/BUILD-AND-TEST.md](docs/BUILD-AND-TEST.md). `/orbital skip SECONDS` (terrain off only) starts the next strike that far in;
`/orbital stop` ends every strike.
## Loaders

The code is split MultiLoader style (since 2026-12-02): `common/` is everything that is not the loader's (nearly all of it), and
each loader has a thin layer that compiles common's sources into its own jar:

- `common/`: built against the plain game only (Fabric Loom gives it the game's classes; no loader, no Fabric API). `./gradlew
  check` fails if its sources name `net.fabricmc` or `net.neoforged` (`checkNoLoader`). The unit tests and the parity dumps
  (`./gradlew parityDump`) run here, from `java/` as before. The two private game fields it uses are widened for its build by
  `common/orbital.accesswidener` (on Fabric, Fabric API widens the same two).
- `fabric/`: the Fabric mod (`fabric.mod.json`, `dev.orbital.fabric.OrbitalFabric` and `.client.OrbitalFabricClient`, the
  game tests in `fabric/src/gametest`). Its build folder is `java/build` and its game folder `java/run`, where they were before
  the split, so `./gradlew runClient`, `runGameTest`, `runClientGameTest`, `tools/ctest.sh`, `tools/playtest.sh` and the jar's
  place are unchanged.
- `neoforge/`: the NeoForge mod (ModDevGradle, `neoforge.mods.toml`, `dev.orbital.neoforge.OrbitalNeoForge` and
  `.client.NeoClient`). NeoForge has no client/server split of the sources: common's main and client go into its one source set,
  and the client's classes load only on the client (`NeoClient` is `@Mod(dist = CLIENT)`). Its content goes in through
  `RegisterEvent` a registry at a time (`OrbitalMod.registerContent(registry)`), its packets through `RegisterPayloadHandlersEvent`
  (optional, so a client without the mod can still join, as on Fabric) and the client's handlers through
  `RegisterClientPayloadHandlersEvent`. Its access transformer (`META-INF/accesstransformer.cfg`) widens the same two game fields as
  `common/orbital.accesswidener`. One mixin of its own, `LevelRendererEndMainMixin`, fires `ClientEvents.LEVEL_END_MAIN` where Fabric
  API's `END_MAIN` is (the tail of the level's main pass): NeoForge's `RenderLevelStageEvent.AfterLevel` comes after the weather,
  clouds and post passes. The Mods list's Config button opens the wheel in a world (every setting is there), a note outside one.
  ModDevGradle runs with `disableRecompilation` (the game patched as binaries: its decompiler took over 6 GB) and its NeoForm
  runtime on Java 25.

**Before the window** (`dev.orbital.early`, in common's client sources): what has to run before any OpenGL context, on the client
only. Fabric calls it from its `preLaunch` entry (`OrbitalPreLaunch`, then `FabricEarly`), NeoForge from a `GraphicsBootstrapper`
(`neoforge/src/early`), before its loading window opens. NeoForge never reads a jar with such a service as a mod, so its jar is two
in one, as Sodium's is: the early classes outside, the mod nested in `META-INF/jarjar` (`neoforge/build/nested/`). To look at the
mod's own classes or assets, open the nested jar. The package is in the outer jar alone and the mod uses that one copy; NeoForge
won't start if a package loaded this early is in the mod too. So nothing else may go in it, and it may use only the JDK, LWJGL and
slf4j.

The common code reaches its loader only through `dev.orbital.platform`: `Platform` (mods loaded, the game's folders, the mod's
own paths, packets declared and sent; `Services.PLATFORM`) and `Events` (server tick, entity load and unload, a player leaving,
commands, the server stopping), and on the client `dev.orbital.client.platform`: `ClientPlatform` (packets received and sent,
the key) and `ClientEvents` (client tick, joining and leaving a world, the end of the level's main rendering, using an item, the
layers over the game). Each loader names its implementations in `META-INF/services` (Java's ServiceLoader, as
MultiLoader-Template does). On Fabric each common listener is handed to its Fabric API event the moment it is added
(`Hook.forward`), so Fabric sees exactly the listeners, order and timing it saw before the split. A new use of a loader's API
goes into these interfaces, never into common.

## Where things are

Every package but the mixins' has a `package-info.java` saying what lives there, its entry points, the Rust files it mirrors
and the tests that cover it: start there (the mixins' map is in `dev.orbital.client`'s; a mixin package may hold only mixins,
`MixinPackageTest`). Most laser packages also have a `README.md` (Rust function to Java method). The refactor's reports
(`docs/round-2026-12-04-refactor/`, section 2 of each) have the longer maps.

**The server's side** (`common/src/main/java/dev/orbital/`; it runs on the server, and in single player):
- Start and commands: `OrbitalMod` (content, hooks, packets on every loader), `OrbitalCommands` (`/orbital`), `ServerRules`
  (every permission and pack rule, `config/orbital-server.properties`), `platform/` (the only road to the loader).
- The lasers: `Laser` (lasers.rs: key, pass number, words, crater numbers, sounds; `Laser.ALL` in the Rust's order) and
  `LaserSpec` (how the server plays each: its plan call, variant, weight, simulated or load-only land, its work beside the plan
  in `StrikeBeside`). `LaserSpecTest` fails while a laser has no entry.
- A strike: `Plan` (strike.rs's `Plan` and `Act`: a timeline of commands, stages and acts), `Strike` (one strike's playback and
  the list of strikes), `StrikeLand` (the land it holds loaded, its tickets, the early release), `StrikeViewers` (who sees and
  hears it: pass, table, sounds, shoves, shakes), `StrikeCommands` (what a command needs and costs), `Blocks` (an edit's runs),
  `Tidy` (strike.rs's `tidy` and `tidy_bare`, one copy for every laser), `Rng` (the Rust's xorshift64*, bit for bit).
- The first five lasers' plans: `StandardPlan` (Plasma, Godly, Black Hole), `MeteorPlan`, `MothershipPlan`. Every later laser has
  a package: `downfall/ planetkiller/ crystalbloom/ sinkhole/ payload/ nuke/ rod/ supercell/ hurricane/ tsunami/ fold/
  skybreak/ carpetbomb/ convergence/ supervolcano/ worldeater/ earthquake/ sixstars/ colossi/ unloading/ orrery/`, one Java file (or a
  few, by job) per Rust file, prefixed by the laser (`Nk` Nuke, `Rd` Rod...): `XxPlan`, `XxGeo` (the clock and geometry the
  pass shares), `XxTable` (what the pass reads), its land, sounds, hands.
- `util/`: Rust's number handling and strike.rs's helpers (`RustMath`: `pcg`, `mh`, `vnoise`, `round`, `fmt`, `u32`,
  `pkLoadRows`...; f32 versions end in `F`, never overloads), the sound helpers (`SoundMath`: `soundFrom`, `falloff`), and the
  block table every laser reads by name (`BlockTable`, hu_blocks.rs). **A laser never copies them**: it imports them, and a
  helper its fuel meter counts is a one-line wrapper in its own `XxUtil` (each package's `Meter` is its own state).
- `land/`: the shared land engine of the Rod, the Nuke, the Convergence, the Six Stars and the Fold (rod.rs's types, which
  the others share or copy): `Land` (the land read, its columns, the block kinds `Land.kind`/`woodOf`, which the Payload, Sky
  Breaks, World Eater and Supervolcano read too), `LandRead` (a stage's reads), `Wave` (the rings an edit goes in by),
  `Chain` (the chain of stages), `Due` (edits by tick), `Hanging` (round a part's tidy). Each laser keeps its own shape, wave
  times and blast (`XxLandShape`, `XxWave`, `XxBlast`), so a change to one laser's Rust ports file to file.
- `world/`: what strikes do to the world and how they share the server with it: `BlockEdits` and `edit/` (the block edit
  engine: the port's `world.edit-blocks`), `Pace` and `TickLoad` (its pacing), `Columns` (`world.read-columns`),
  `KeptEntities`, `Heights`, `Leftovers` (what a strike leaves hanging, swept once its own work is done: the port's own),
  `LegacyForceloads`, `HeapPressure`, `WorkerCap`, `Collidable`.
- `uplink/`: the wheel as plain Java, no game classes (Horizon's Uplink ported whole; `Catalog`, `Diagram`, `LaserUi` the
  wheel's per-laser table, `PassList` the reader of passes.txt, `PcFit` this PC's fit). `debris/`: instanced debris.
  `safe/`, `api/`: safe mode, other mods' entry. `CarryLink`, `CarryFollow`, `CarryNet`:
  every carry (Tsunami, Hurricane, World Eater, Unloading, Earthquake). `Settings`, `SettingsNet`, `Net`, `PackNet`: choices
  and packets. `DesignatorItem`, `FireHold`: the Orbital Override's hold and fire. `FarTarget`: the target, through land not
  loaded too.

**The client** (`common/src/client/java/dev/orbital/client/`; its package-info has the map, mixins included):
- `fx/`: the look descriptor, one entry a laser (`Looks`, `Look`: its pass, params, table writers, half stage, world warp,
  block atlas), `TableWriters` (words the client writes each frame).
- Drawing a strike: `StrikeShader` (the public face: live strikes, the frame loop), `LiveStrike`, `StrikePasses` (the
  pipelines, QUALITY, what is built), `StrikeDraw`, `StrikeFrame` (the Frame block), `StrikeDepth` (depth merges,
  projections), `StrikePrime`, `BlockAtlas` (block sprites for the passes that draw blocks).
- Building the programs: `ShaderWarmup`, `GlPrograms`, `GlBuilder` + `ShaderProc` (another process), `BakeAhead`,
  `LaserResidency`, `SafeMode`.
- `wheel/`: `WheelScreen` (the screen and its input), `WheelChoices` (the wheel's Ctx from ClientState, and what each of its
  Acts changes), `WheelCtl` (tools/mcctl.py's `wheel ...`), `UplinkPaint`, `WheelNet`, `Fired`. `StatusPanel`: over the game.
- `warp/`, `FoldWarp`, `EqClient`: the world warp (the land itself bent) and the terrain hold; `DhDepth`, `warp/DhWarp*`:
  Distant Horizons. `NetClient` (every packet the client takes), `OrbitalClient` (the client's start), `OrbitalCtl` (tools/mcctl.py's
  channel), `ClientState` (kept
  settings), `FollowCam` (its bombs in `FollowCam.BOMBS`), `ClientFx`, `CarryClient`, `item/` (the Orbital Override in the
  hand: models written by `tools/item/override_fork.py`; `python3 tools/item/zfight_check.py` must say "none" after any change to
  a part or a motion), `mixin/`, `platform/`, `debris/`.

**Resources and tools**:
- `common/src/main/resources/`: the mixin configs, and `assets/orbitallaser/`: items, models, textures, `sounds.json`, the sounds,
  names; and
  `data/passes.txt`, **the one list of the strike passes**, one row a pass, five columns: `pass` (the program, no underscore),
  `lasers` (by key, comma separated), `table` (it reads its strike's table), `half` (a QUALITY FAST half-size stage), `warp`
  (`fold`, `earthquake`, `worldeater` or `-`). Read by `uplink/PassList` (for `LaserUi` and the wheel), `client/fx/Looks` and
  `tools/build_shader.py`; its header says more.
- `tools/`: the shader build (`build_shader.py`, `build_warp.py`, `wgsl2glsl/`), the tests and the measuring tools
  ([tools/README.md](tools/README.md)); `tools/parity/` (the plans against the Rust's), `tools/tests/` (the server game tests'
  scripts and leftover baseline).

## Where the Rust lives in the Java

| Rust (`mod/src/`) | Java (`common/src/`) |
|---|---|
| `lasers.rs` | `Laser` |
| `strike.rs` (`Plan`, `Act`) and `strike/*.rs` | `Plan`, and a planner a laser: `StandardPlan`, `MeteorPlan`, `MothershipPlan`, `nuke/`, `fold/`, ... |
| strike.rs's helpers (`pcg`, `mh`, `vnoise`, `sound_from`, ...), `tidy`, `strike/hu_blocks.rs` | `util/RustMath`, `util/SoundMath`, `Tidy`, `util/BlockTable` |
| rod.rs's `Kind`, `Column`, `Land`, `Wave`, `Sector`, `Due` (shared by sixstars.rs and fold_land.rs, copied by nuke.rs and convergence.rs) | `land/` |
| the Payload's and the Nuke's tables (`strike/payload.rs`, `strike/nuke.rs`) | `payload/PlTable`, `nuke/NkTable` |
| `lib.rs`: the designator, the playback, the commands | `DesignatorItem` and `FireHold`, `Strike` (with `StrikeLand`, `StrikeViewers`, `StrikeBeside`), `LaserSpec`, `OrbitalCommands` |
| `uplink/` (`mod.rs`, `draw.rs`, `geo.rs`, `overlay.rs`), `catalog.rs`, `diagram.rs`, `wheel.rs` | `common/src/main/java/dev/orbital/uplink/` (`UplinkState`, `Uplink` and its panels, `Geo`, `Pen`, `Shape`, `Overlay`, `Catalog`, `Diagram`, `Wheel`: plain Java, no game classes, the same numbers and layout maths; held to the Rust's own output by `UplinkGoldenTest`) |
| `ui.paint`, `ui.overlay`, `ui.linger`, `ui.backdrop` | `client/wheel/UplinkPaint` (the shapes drawn with the game's GUI pipeline), `client/wheel/WheelScreen` (the screen, its input, the wheel's leaving over the game) with `WheelChoices` (what a click changes), `client/StatusPanel` (the overlay) |
| `shaders/*.wgsl` | the generated `.fsh` files (`tools/build_shader.py`), drawn by `client/StrikeShader` |
| `mod_data` (`render.set-data`) | the strike's table: `Plan.Words`/`Table`, sent as `Net.StrikeData`/`StrikeWords`, a 4096-wide `R32_UINT` texture on the card |
| `world.*` capabilities | vanilla commands run as the player with owner rights; `world.edit-blocks` and `world.read-columns` are `world/BlockEdits` and `world/Columns` |

A plan is a list of `Plan.Ev`: a command, a stage worked out when it is due, or an act (block edits, reads, table words,
shoves, sounds from a point) on a timeline in seconds, with the Rust's numbers and random numbers (`Rng`: its xorshift64*, bit
for bit). docs/DESIGN.md follows a strike from the hold to its end.

## How to add a laser

The tests named fail until their step is done. Port the Rust file to file; no new design.

1. **Its constant** at the end of `Laser.ALL` (`LaserTest`).
2. **Its plan** in a package `dev.orbital.KEY`: `XxPlan.plan(laser, bx, by, bz, ..., terrain, dim, seed, me)` returning
   `List<Plan.Ev>`, one Java file per Rust file (or per job), each with a header naming its Rust counterpart; a
   `package-info.java` (what it is in two lines, its timeline, entry points, files, checks) and a `README.md` (Rust function to
   Java). Import `util/RustMath`, `SoundMath`, `BlockTable` and `Tidy` rather than copying them (a helper the Rust has and
   RustMath lacks goes into RustMath, with a probe in `RustMathTest`); call another laser's class (made public) rather than
   copy it, as carpet.rs uses payload.rs. Land read the rod.rs way builds on `land/`: `XxLand extends Land`, its shape, a wave
   that `implements Wave`, a blast using `Hanging` and `Due`, a chain that `extends Chain` with a `LandRead`.
3. **Its server entry**: one `b(...)` line in `LaserSpec`'s static block (plan call, weight: `StrikeWeightTest` prints what its
   plan force-loads; `.sim(r)` if its land may be load-only, `.variant(...)` if a choice changes its plan, `.start(StrikeBeside::x)`
   if lib.rs runs something beside its plan). Extend `LaserSpecTest.theEntriesSayWhatTheOldChecksSaid`'s lists.
4. **What it leaves**: if its plan leaves pieces in the air on purpose (islands, a ring of debris), add `.pieces(Policy.KEEP)` to
   its `LaserSpec` entry, saying why in a comment; if its pieces are tilted solids touching the land by an edge,
   `.pieces(Policy.DIAGONAL)` (`LeftoversTest`). Every block it throws must have an end. Otherwise nothing: it is swept.
5. **Parity**: its scenarios in `tools/parity/compare.py`'s LASERS and `GoldenPlanTest`'s list, the Rust's dumps
   (`compare.py KEY --rust`), then `compare.py KEY --java` says PARITY.
6. **Its pass**: a row in `passes.txt` (five columns, above), an entry in `client/fx/Looks.entries()` (chain only what applies:
   `.params(...)`, `.smoke()`, `.impact()`, `.terrain()`, `.sky()`, `.lite(...)`, `.writes(...)`, `.atlas(...)`; a new atlas
   layout also needs its `Look.Atlas` value, its case in `BlockAtlas.pack` and `BlockAtlasTest`), then
   `python3 tools/build_shader.py PASS --orbital-laser PATH` (`LooksTest`, `PassListTest`, `PassListsTest`). Anything the client
   works out per frame for its pass is a public static `write(words, ...)` with a test against the card's own output. A new thing
   it draws with (a pipeline) must be in `StrikePasses.chosenBuilt`. A bomb the follow camera rides: a `Bomb` in
   `FollowCam.BOMBS` and `.follow()` below (`FollowCamTest`).
7. **The wheel**: a line in `uplink/LaserUi.ALL` (reference frame time, `.sound()`, `.own(Row.X)`, `.knock()`, `.follow()`,
   `.performance()`; its half stage and bent land come from passes.txt), its lines in `Catalog.entry` and `Catalog.marks`, its
   footprint (`tools/uplink/footprint/regen.sh OUT KEY`, commit `footprints-measured.txt`), its plate picture
   `textures/gui/uplink/KEY.png` (384 x 216) and blade icon `textures/item/KEY_icon.png` (`LaserUiTest`, `FootprintMeasuredTest`).
   A setting row of its own: a `Row` in `UplinkState`, its field in `Ctx`, its cases in `wheel/WheelChoices` (`ctx`, `act`); a
   kept setting also needs its field in `Settings` and `ClientState`, its key in `SettingsNet.SetOption`, and `ClientState`'s
   load, save and apply.
8. **Its sounds**: `sounds.json` and the subtitles, with a sounds test as `EqSoundsTest`/`UlSoundsTest`. A sound at a point
   goes out as `playsound EVENT block @s X Y Z V P` (below).
9. **Its strike test**: a `Spec` in `OrbitalGameTests.SPECS` and a `@GameTest` method named by its key (`everylaser` fails
   until both are there); run `tools/tests/check.sh KEY`, read the report's "Taken away by the strike's sweep" (nothing designed
   should be in it), then `python3 tools/tests/leftovers.py record build/tests/report.md`. If it hides land behind a client
   hold, its client code calls `BlockEdits.hidden` each frame (as `EqClient`, `FoldWarp`).

## Things that will bite you

- **Strikes share a budget:** 20,000 blocks and 400 commands a tick, across every strike on (`Strike`). Many small
  commands in one tick hitch the game as much as too many blocks. The large strikes' land goes in through `BlockEdits`
  outside this budget, paced by the frame and tick times as the Rust's `world.edit-blocks` is (`world/Pace`). While the client holds the old land
  over what the edits change (the Earthquake's hold, the Fold's over FD_HIDDEN), the frames are not judged: `BlockEdits.hidden`,
  told each frame by `EqClient` and `FoldWarp`, gives `Pace.HIDDEN` a tick, as pace.rs's `hidden` (until 2026-11-30 the port paced them by frames, and a run whose
  frames went long, such as the game's idle limit of 30 a second, swapped the land in half made). `-Dorbital.pace.trace=FILE`
  writes the pace's state a tick as a CSV (`world/PaceTrace`). The engine's summary (`block edit engine: edit ticks ...`) is
  logged once a run: no strike on, nothing waiting and no edit for 2 s.
- **26.3's GPU API is `com.mojang.renderpearl`** (`RenderPipeline`, `BindGroupLayout`, `RenderPass`, `GpuBufferSlice`). A
  `MappableRingBuffer` holds three slots and each strike drawn takes one a frame, so every strike drawn in a frame has a ring
  of its own (`StrikeDraw.ring`): sharing one, a fourth strike failed with "Cannot wait on a fence for the current submit".
  docs/MINECRAFT-26.3-NOTES.md has the rest of what the port leans on in the game.
- **A Mac draws depth in OpenGL's -1..1** (no ARB_clip_control in its OpenGL 4.1: `DeviceInfo.isZZeroToOne` false), and the game
  builds its projection for that. The passes (Horizon's, wgpu's) work in 0..1: `view_position` takes the depth for the clip z, the
  depth merges read the planes off the matrix that way. So the passes are handed the game's projection through
  `DepthRange.toZeroToOne` (`StrikeDepth.camProjection`, `captureProjection`): left as it is where the game draws 0..1 (every
  Windows and Linux driver), z' = (z + w) / 2 on a Mac. Until 0.6.0-test2 every effect on a Mac reconstructed each pixel ~0.1 blocks
  from the camera. Any new code that hands a pass a projection goes through it. `tools/maccheck/run.sh` compiles and links every
  pipeline's driver GLSL on Mesa set up as a Mac's OpenGL 4.1 and checks the stages' varyings match by name (Apple links them by name).
- **An integer texture needs `ExactSampler`** (the strike data table R32_UINT, the warp's sprites RG32_UINT): the game's
  FilterMode.NEAREST sampler sets GL_NEAREST_MIPMAP_LINEAR, which makes an integer texture incomplete (it reads 0) on a strict driver,
  Apple's and Mesa's; NVIDIA's reads it anyway. Until 0.6.0-test3 every laser reading its table drew wrong or nothing on a Mac.
  `tools/maccheck/intfetch.c` shows it on Mesa. `GlDiag` notes the driver, the port's textures and the GL errors after a table's first
  upload and each pass's first frame, once each, on a Mac (`-Dorbital.gldiag=true` elsewhere).
- **Under Vulkan** (26.3's Video Settings > Graphics API) the background shader builder stands aside and the wheel's plate says the
  effects need OpenGL (`GraphicsApi`, `PcFit.OPENGL_NOTE`); nothing else is made for it.
- **The game's shaders go through shaderc to SPIR-V and SPIRV-Cross back to GLSL 330** on its OpenGL backend: a pass may
  use nothing newer than GLSL 3.30 (no `packHalf2x16`). `tools/build_shader.py` patches naga's output for that; its header
  lists every patch.
- **Under an Iris shader pack the passes draw at the start of `render3dHud`**, not at the end of the level: the pack lays its
  own finished picture over the screen there. They are handed the projection the level was drawn with
  (`GameRendererMixin.levelProjection`: the camera's has no view bob, and effects drawn with it slide while walking). A sky
  pixel's direction must come from a far point (`RAY_DEPTH` in `tools/build_shader.py`: step 2 and `SKY_RAYS`), or what a pass draws over the sky sways
  with the hand; the script refuses a pass that makes one from the near point. The
  client mixin config is not required, so the mod still runs if a hook can't apply.
  **The world warp under a pack** (`warp/IrisWarp`, `warp/IrisWarpText`, `mixin/warp/Iris*`): Iris looks the terrain's
  programs up by pipeline and has none for the warp's (the land drew white), so once a warping laser is picked IrisWarp asks
  Iris for its own terrain programs again, the warp joined to the text Iris patched (`IrisTransformPatcherMixin` keeps it;
  `IrisWarpText`: the warp's names prefixed `orbw_`, its move after `_vert_init();`, normals and tangents turned by finite
  differences, the fragment's texture reads through `orbRead`), made by Iris' private `createShader`/`createShadowShader`
  (reflection: an exception in Iris' own factory would close every program of the pack) and added to its `loadedShaders` so
  Iris closes them, and swaps them in at `ShaderMap.getShader` while the warp is on (`IrisShaderMapMixin`). One program a frame,
  ~20 s for six on Complementary (a few seconds once the driver has them); the strike's pass waits for them
  (`StrikePasses.chosenBuilt`). Iris 1.11 (raw GL programs, its own uniform block at the last binding) and 1.12 (`ExtendedShader`,
  blocks bound by name; `WorldRenderTargets.register` cancelled while ours is made: `IrisWorldTargetsMixin`) both work.
  The Earthquake, the Fold and the World Eater; not the ORRERY (its islands are terrain copies, `CopyClient`, also off under a
  pack, and its camera is carried) nor the far land (`WorldWarp.activeFar`). `-Dorbital.warp.iris=off`: the land stands still
  under a pack, as before. The instanced debris is drawn late under a pack, in its own pass before the strike passes
  (`DebrisRender.drawLate`): Iris has no program for its pipeline either.
- **The game's own drawing there needs `LateView`**: LevelRenderer.render has taken the camera's turn off the model view stack by then
  (the projection stays), so blocks drawn late without it ignore which way the player looks. They go before the strike passes, as in the solid pass, or they stand over the flash
  and the clouds. And the game's fog colour isn't the
  pack's: `orblocks.fsh`'s `fogged` lets far boxes go into the pack's picture instead of painting them.
- **A pass's positions from the depth lie off by the walking bob's shift of the eye** (`dev.orbital.SteadyEye`, `StrikeDepth.eyeShift`: up
  to ~0.1 block, in step with each step), because the projection it is handed has the shift taken out so every ray's *direction*
  is right (a point the game drew at W comes back as W less the shift). Anything that reads the world's own coordinates (a block's
  top at a whole number of blocks high, a texel grid of the ground) must have the shift put back: StrikeFrame does it for the
  Tsunami by adding it, in the world's axes, to `camera_rest.xyz` ("where the eye really is" is `camera_position + camera_rest`);
  without it the wet ground's `on_block` test (tops within 0.03-0.05 of a whole number) failed on the up half of every step and the
  wet floor flashed on and off while walking (docs/round-2026-12-14-tsunami-wet/NOTES.md; `mcctl eyefix off` for the old way, `mcctl
  burst DIR N` takes consecutive frames with the shift, tools/sweep/ts-wet-driver.sh, ts-wet-strip.py, ts-wet-plot.py, ts-wet-pb.sh).
  Other passes that read heights or whole-block positions from the depth have the same offset unless handled the same way.
- **Distant Horizons' far land takes the world warp too** (`client/warp/DhWarp`, since 2026-11-28), through its public API only:
  while a warp is on, its terrain shader program is overridden (`DhApi.overrides`, `IDhApiShaderProgram`) with its own shader, read
  from its jar, with the warp's GLSL joined to it (`WarpShaders.dhVertex`/`dhFragment`), and its frustum culling with one that
  keeps the land the warp can have moved (`IDhApiCullingFrustum`). Off, nothing of ours is bound. Only its OpenGL renderer has a
  program to override (the one it uses whenever Iris is installed). Its BLAZE_3D renderer (the one `renderingEngine = AUTO` picks on 26.3
  without Iris, so every player without Iris, NeoForge's included) draws through the game's own GPU API, so there the warp goes in as the
  game's terrain takes it (`warp/DhBlazeWarp`, since 2026-12-05): its two terrain pipelines copied with its Blaze shader joined to the warp
  (`DhBlazeShaders`, one uniform block `OrbitalDhWarp`) and swapped in at its `RenderPassWrapper.setPipeline` (`mixin/warp/DhBlazePassMixin`),
  each buffer's width put in its own block for the seal (`DhBlazeUniformMixin`), the shaders' text from `DhBlazeShaderMixin`; the same
  choices as DhWarp's (the Fold's ripple, far and phase programs, the backs, the seal) and FoldNative's grid drawn into its colour and
  depth textures. `tools/maccheck/dhblaze-check.sh` compiles every join with glslc as the game does; `-Dorbital.dhwarp.blaze=off`
  leaves its land still as before (docs/round-2026-12-05-fold2/blaze.md). Its
  program is built in the background by `ShaderWarmup` (`Extra`), as the terrain's are. The Earthquake leaves far land where it is,
  as Horizon's does (its warp tells a far tile by `warp_section`'s height, which for Distant Horizons is the level's lowest:
  `earthquake_warp.wgsl`'s `in_section`); `/orbital dhwarp all` moves it anyway, for looking at; `/orbital dhwarp off` is the old
  still land. Its vertex's light byte is `sky | block << 4` whatever its shader calls the two. The Fold is told the far land's
  reach in place of the game's fog (`WorldWarp.farReach`, the warps' `orbCopyNow.y` and the Fold pass's `view_params.z`), so the
  warp and the pass end the land at the same place, as Horizon's far terrain's distance does. **It is heavy**: every vertex and
  pixel of its land runs the Fold's warp (20 fps to 7 at 2560x1366 with 256 chunks of its land while the Fold is shut:
  docs/round-2026-11-28-play/dhwarp.md). A laser that knows its warp only stirs the land where it lies says so each frame
  (`WorldWarp.gentle`, the Fold before it swells and after its last slam: `FdGeo.FD_GENTLE_TO`/`FROM`); its land is then culled
  as ever and its faces' backs left out. Nothing of ours may throw inside its drawing (it switches its renderer off after an
  exception): `DhWarp` catches everything and leaves its land still. `tools/mcctl.py dhwarp ...` switches parts of it for
  measuring.
- **Distant Horizons' own fade of the game's picture is left out while an Orrery is up** (job Q1, 2026-12-11; `client/warp/DhFade`,
  `mixin/warp/DhFadeMixin`, `OrClient.holdsFadeOff`): its default Vanilla Fade (DOUBLE_PASS, `ClientApi.renderFadeOpaque` and
  `renderFadeTransparent`, after the game's solid and translucent passes) mixes every game pixel beyond 1.5 times (near clip + 16) toward its own
  picture there, wholly beyond 1.9 times, and the Orrery's machine (drawn at the end of the solid pass), rubble and islands (the game's chunks, moved)
  are not what its far land shows behind them: the machine went but for what was near, an island came as a dotted pattern, the pit's floor as
  pale patches. Its near clip shrinks to a fifth while the camera is fast (Culling.reduceOverdrawWithFastMovement, on by default: a rider's
  camera, a camera just moved), 54 blocks at render distance 12, so it comes and goes with the camera. The mixin cancels the two hooks while the Orrery's
  machine or warp is up and 30 s after (`-Dorbital.orrery.dhfade=auto|keep|off`, `-Dorbital.orrery.dhfade.tail=S`). Its config entry's API value looks
  the natural place and is reset every frame by something inside it; a value put in the entry itself would be saved by any change made meanwhile.
  `tools/ctest.sh ordh check=1` (the machine's pixels with the fade as the mod leaves it, as Distant Horizons has it and left out always, the camera
  in its fast state), `ordh diag=1` (one frame with one thing changed at a time), `ordh` (the sweep: eyes ground,high,far,edge at 15 moments),
  `ordh cloudmatrix=1`; `tools/sweep/orrery-dh-sheets.py` (docs/orrery-port/Q1-distant-horizons.md).
- **The Fold's Option B is the default** (the owner, 2026-12-05; `client/warp/FoldNative`): FoldNative's grid stands in for Distant
  Horizons' land, and from the swell to a second before the reveal for Sodium's sections past 128 blocks too (near 128, K 48, grid
  window: docs/round-2026-12-05-prerelease/fold.md). `-Dorbital.fold.native=off` draws the Fold as before it; `FoldLite` stays off. Sodium's sections past the cut are left out in `mixin/warp/SodiumViewportMixin`
  (`FoldNative.pastCut`); the game's own renderer is not cut. `tools/sweep/foldopts-driver.sh` takes held frames of each option.
  early mode (ON by default since 2026-12-06, the owner; `-Dorbital.fold.native.early=off` as before; docs/round-2026-12-05-fold2/early.md) starts the grid and the cut at 5.5 s, the real land
  kept round the target till 16 s (`keep`, `keepto`; DH's ripple programs discard outside that zone by `orbKeep`, the grid inside it by
  `orbKeepG`). The field is read ahead at 3.6 s (`FoldNative.readAhead`: the ripples' program bound plain for one frame).
  Since Fold round 2's `auto` (2026-12-06; docs/round-2026-12-05-fold2/auto.md) early mode is FOLD SMOOTHING (`client/warp/FoldAuto`; the
  settings page's row, `/orbital foldearly auto|on|off`, kept as `foldearly=`; `-Dorbital.fold.native.early=auto|on|off` wins): AUTO (default)
  decides each strike, a first guess as the warp comes on (what the last Fold measured with the same set-up, kept in
  `config/orbital-foldauto.txt`; else the PC test's factor x 36.5 ms; else the card's frame before the warp x9 with DH, x3.5 without; against
  the refresh / frame cap) corrected
  from the card's frame times (GpuFrames' timestamps, `want`) at 5.9-7.2 s and after; a handover dithers DH's land into the grid outside
  the zone (the share in `orbKeep.w`'s whole part: floor(w/2)/255). It logs one `[warp] Fold smoothing` line a strike.
  `mcctl foldnative early|autofps|autoat|automemory|autoforget`, `tools/sweep/foldauto-driver.sh` (the handover on held frames).
- **The seam between Sodium's land and the Fold's grid, and the grid after the slams** (Fold round 2 `after`, 2026-12-06;
  docs/round-2026-12-05-fold2/after.md): the grid begins at `near` (128) and Sodium's land thins out past it column by column (a hash of
  the block's column, in the terrain warp's fragment shader: `WarpShaders` `orbSeam`/`orbZone`, the warp block's last two vec4s, from
  `FoldNative.seamNow`) to nothing at `near` + `band` (24), where its sections are cut; the grid leaves out only what Sodium really draws,
  by Sodium's own cylinder test (`FoldNative.SODIUM_DRAWS`, its search distance from `SodiumRenderSectionManagerMixin`): flying high over
  the land Sodium draws nothing under the player and the grid now fills it (it left a round hole of sky). Every handover fades over
  `orbital.fold.native.fade` (1 s): AUTO's first guess and ON's start too, Distant Horizons' land dithered out and Sodium's band swept in
  from its reach; the zone round the target fades Sodium's columns out with Distant Horizons'. The grid's near pixels take Distant
  Horizons' tile texture (the tops' tile ids read into the field, `tA`) and are lit as a block's top or side (`tiles`), its cells a block
  within 3 K (`fine`). The grid stands in for Distant Horizons' land until the reveal (`gridto`, 48.67 s), not 47.5, and `foldafter`'s
  program tests its clip before the warp's paint (`orbital.dhwarp.afterclip`). Switches: `-Dorbital.fold.native.band=`, `.fade=`,
  `.tiles=off`, `.fine=0`, `.gridto=47.5`, `.after=R` (off: the grid past R from the target after the reveal); `mcctl foldnative band|tiles|
  fine|gridto|after`, `mcctl gpu trace FILE|off` (every frame's card time, clock and spans; `tools/sweep/frame-trace.py`),
  `tools/sweep/seam-driver.sh`, `tools/sweep/after-driver.sh`.
- **The seam blended, the hole on fresh land, the grid after the reveal** (Fold round 2 `blend`, 2026-12-06; docs/round-2026-12-05-fold2/blend.md):
  the band (96-152 by default: `band` 56, `bandout` 24) is crossfaded, eased, into Distant Horizons' own picture of the grid under it
  (`FoldBlend`, `DhColor`, the terrain warp's `OrbitalSeamColor`/`orbBlend`; Distant Horizons draws before `executeSolid`); without DH,
  columns as before. The grid leaves out only the sections in Sodium's render lists this frame (`SodiumDrawn`, `orbSodiumDraws`). The
  field's 16-block cells without land (DH had none there yet: fresh land, the owner's hole) are read back a frame later (`coverage`,
  `coveragePoll`): Sodium isn't cut there, the band keeps the real land, DH's own land is kept (`lacksLand`, `OrbitalFieldHas`, `keepWDh`).
  After the reveal the grid stands in for DH's land from fresh reads of it (48.8 s visible, then hidden reads with `orbPlain.w`), faded in
  and out. Switches: `-Dorbital.fold.native.blend=off`, `.band=W`, `.bandout=O`, `.sodiummask=off`, `.coverage=off`, `.aftergrid=off`,
  `.refresh=T,...`, `.refreshfade=S`, `.behind=on` (off: the grid behind DH's land in the zone), `.debughole=R` (measuring: the field
  emptied within R); `mcctl foldnative band W O|blend|sodiummask|coverage|aftergrid|refresh|refreshfade|behind|debughole`, `mcctl dhwarp
  noclip`; `tools/sweep/blend-driver.sh` (held looks, one strike each; views `dN`/`hN`/`tN`/`uN` high over the spot or the target; PAN
  clips), `tools/sweep/blend-pics.py`.
- **The Fold's grid without Distant Horizons** (`client/warp/FoldFar`, Fold round 2 `nodh`, 2026-12-06; docs/round-2026-12-05-fold2/nodh.md):
  with the far land on (`client/farland`) and no DH, FoldNative's grid stands in for the far land while the Fold's warp is on (5.5-56.7 s),
  its field filled from the far land's (one draw, `FoldFar.RESOLVE`, 512 texels a level), drawn with the grid's vertex shader and a
  fragment shader of its own into the far land's picture (`FarLandDraw.draw(..., foldGrid)`), its depth handed to the Fold's pass through
  the ground merge (`StrikeDepth.mergeGround`, no plane). Its programs are `ShaderWarmup` extras primed while LOADING shows (`FoldFar.primed`
  in `StrikePasses.chosenBuilt`). The far land is asked for from 112 blocks for the Fold (`FarLand.askRd`) and again at 49.2 s (the crater).
  In the ripples the cells 650+ from the target draw with `foldfar` (`FoldNative.gridNear`). `-Dorbital.fold.native.far=off` (`mcctl
  foldnative far off`): the far land stands aside under the Fold as before. The grid is drawn into the far land's picture before the
  game's terrain (`FarLand.beforeTerrain`, `mixin/FarFoldEarlyMixin` at `prepareTranslucents`) and the seam's band crossfaded into it
  (FoldBlend, as with DH), not thinned column by column: the columns dropped from the sea showed its floor and dark undersides, the
  black specks (polish-far, docs/round-2026-12-13-polish-far/NOTES.md; `mcctl farland foldblend off` as before). With DH none of it runs. Past the field's end (2,048) the rays below the horizon are handed to
  the passes as fogged-out land from 18.5 s to the last slam (`FoldFar.horizon`), or the Fold's pass painted its void there as a dark
  band (rc-fix 2026-12-08; `-Dorbital.fold.native.horizon=off`, `mcctl foldnative horizon off`). Its programs are built for any Fold on
  screen, not only the laser this client has loaded (a player watching another's Fold had none).
  **The far land's sea over the game's** (`seaEdge` in `FarLandDraw.COMP_FRAG`; far-gaps, docs/round-2026-12-14-far-gaps/NOTES.md): where the
  game has drawn a chunk's sea surface but not yet its floor, its water is see-through to the sky (pale). `seaEdge` lays the field's water
  over those pixels (the mask 0 over the surface itself too, or 10 to 32 blocks under it along the ray), in the mean of the 3 by 3 water
  cells' colour (`waterAt`; one cell's colour made bars, its depth tint stepping from cell to cell) and `FarPalette.water`'s gentler
  darkening, and over the water's side wall the game draws where the next chunk is not held (an eye above the sea, to 48 under it).
  `tools/sweep/farflight.py` + `fargaps-fly-driver.sh` fly and take pictures back to back (shown, `farland paint on`, hidden).
- **A warp's pipelines used to draw every face from both sides, and the game's meshes draw plants in pairs** (2026-12-12, the grass
  that "z-fights with itself" under the Orrery; `WarpShaders.culls`/`dropsBacks`, `tools/build_warp.py`'s `BACKS`, `WarpBacksTest`):
  the fork's warp pipelines cull no face "since what the warp turns over stays drawn", but a crossed plant (short grass, flowers,
  crops, cane, ferns), two leaf blocks' shared faces and water's surface are two quads in one plane facing opposite ways, which the
  terrain's own culling (the game's and Sodium's pipelines both cull) leaves one of out. Drawn both they sit at the same depth within a
  rounding and fight for every pixel, one of them with its texture mirrored, on the land a warp moves and on the land it leaves alone.
  The Earthquake's and the World Eater's `world_fragment` drop every back (a comment says why); the Orrery's did not, so its pipelines
  now keep the terrain's culling (it turns islands rigidly, nothing turns over); the Fold turns land over and shows the land's top from
  under as the sheet's rock, so the joined terrain shader drops its other backs in the layers that draw faces in pairs (cutout and
  translucent: `ORB_DROP_BACKS`). A new warp must be in `BACKS` or the build refuses it. `-Dorbital.warp.cull=off` and `-Dorbital.warp.backs=off`
  draw as before; `tools/zfight.py` shows it in the real client (a garden of plants, a pair of pictures an eye's 1/64 block apart),
  `tools/maccheck/plantfight.c` shows the mechanism on Mesa's software renderer.
- **A warp's `dFdy` is turned over in the translation** (`tools/build_warp.py`'s `orbDdy`): WGSL's `dpdy` runs down the picture,
  OpenGL's up it, and the Fold tells the land's top from its underside by the sign (it painted the top as the underside's rock,
  seen from above, until 2026-11-28).
- **A pass that does not compile is switched off until the game restarts** (logged once as an ERROR); any other failure to draw
  skips that frame, and a strike that fails 20 frames running is dropped (`StrikeShader.runPasses`). A half-size stage that
  does not compile leaves QUALITY FAST drawing that laser at full size.
- **A big strike's land is loaded, not simulated** (`LaserSpec.simRadius`, `StrikeLand`): its forceloads take a load-only ticket
  (`orbitallaser:strike_land`), and only a circle round the target (where its craters cut into water) and the chunks each thrown
  falling block flies through and lands in (`simulatePath`), and each fire it sets with `setblock`, get a simulating one
  (`orbitallaser:strike_sim`). Vanilla simulating 1,000-4,000 forced chunks was half of these strikes' server tick. A new laser
  that moves anything out on its land (an entity, a fluid, a fire set through block edits) needs it simulated there, or
  leaving out of SIM_RADIUS. `-Dorbital.landsim=off` (`tools/ctest.sh LASER orbital.landsim=off`) puts everything back on
  forced chunks but the Supervolcano's; `ORBITAL_TEST_LAND=loadonly` makes the server game test hold its land load-only, so its
  checks catch what was not simulated (docs/TESTING.md).
- **No strike ticket is ever saved with the world** (2026-12-04): the lasers left out of SIM_RADIUS hold their land with
  `orbitallaser:strike_forced` (what vanilla's forced chunk does, without FLAG_PERSIST), never `setChunkForced`/`updateChunkForced`
  or a `forceload` command (a world closed mid-Downfall came back with 1,717 chunks force-loaded for good). Each ticket is counted
  per strike (`StrikeLand.hold`/`letGo`), so a strike lets go only of its own, never a player's `/forceload` or another strike's; its end,
  `/orbital stop` and the server stopping (`Strike.serverStopping`, before the save) let go of everything it holds (`StrikeLand.releaseAll`).
  A stop lets it go FORCE_A_TICK (64) chunks a tick from the next tick, as a strike that ends by itself does (`releaseAll(true)`,
  `StrikeLand.releaseTick`, `PacedRelease`; 2026-12-12): all at once, vanilla's `ChunkMap.processUnloads` saved every chunk in one
  tick past 2,000 waiting (a Supervolcano stopped at 40 s: a 1.1 s tick). The holds stay counted until each chunk's turn, so a strike
  fired over that land meanwhile shares them; the server stopping lets the rest go at once. `-Dorbital.stop.paced=off` compares.
  Game tests after a stop check `Strike.holdsNotReleasing()` (0), not `heldChunks()`, which counts what is still being let go.
  What earlier builds left force-loaded is let go as a level loads (`world/LegacyForceloads`, by its shape; the class says what
  it can't tell from a player's). A new laser's land goes through the plan's `forceload add/remove` as before: never call the
  game's forced-chunk API yourself.
- **The strikes' time caps follow the server's tick** (`world/TickLoad`): the 20 ms of the stages, block commands and spare
  commands, and the block edits' 12-20 ms, are cut to what the rest of the server leaves of 48 ms (down to 15%) while its own ticks
  run long, so a server already behind is not put further behind; unchanged while it keeps up. `-Dorbital.tickload=off`: as before.
- **A strike's picture clock runs with the wall clock, steered to the server's ticks** (`client/StrikeClock`, since 2026-12-05):
  Horizon's clock is its client's own ticks, which keep to the wall clock; here the ticks are the integrated server's, which end late
  when heavy and come bunched, and taken as they came the picture stood still and jumped every few frames (the Fold's droplet: its
  speed on screen 0-5x the wall's frame to frame; now 0.95-1.03). It slows to a stop LEAD_MAX (0.6 s) past a server that stops, never
  goes back, stands still while the game is paused, and snaps to the server's more than 1.5 s off. The warps' switches, the tables'
  writers and the Earthquake's frame take its whole ticks (`LiveStrike.shownTick`). `-Dorbital.clock=server` (or `mcctl clock
  server`) is the old clock; the client game tests keep it unless told (they step the game by their own clock). `mcctl clock trace
  FILE` + `tools/sweep/clock-trace.py` measure it; `tools/sweep/clock-driver.sh` plays a strike's first seconds that way.
- **The worker pool is held while a strike's own land loads with a client drawing** (`world/WorkerCap`, `LOADING`, since 2026-12-05),
  and on a single spiked frame in the strike's window (`spike`), not only once the smoothed frame time runs long: the Fold's land
  generated on 12+ cores at its clock 1-2 s made 30-94 ms frames in the droplet's fall. `-Dorbital.workers.loading=off`,
  `-Dorbital.workers.spikes=off`.
- **A player's land keeps loading while a strike is on** (`world/ChunkLoading`, `mixin/PlayerLoadingWidthMixin`, since 2026-12-13): the
  game hands a level's players' chunks their loading tickets 4 at a time (`ThrottlingChunkTaskDispatcher`, a chunk's turn ends when it
  is entity ticking, which goes through the server thread's task queue). An Earthquake fills that queue (`mainq` over 1,000, fluid
  ticks, edits), and a player flying into new land then waited on 4 chunks a round trip: at render distance 23 the land round them ran
  15-45% short for most of a minute, with the worker pool idle (docs/round-2026-12-13-eq-loading/NOTES.md). While a strike is on the
  width is 16 (`-Dorbital.load.playerwidth=N`; 0 or 4 is the game's own). The worker pool hold still slows land generation to a third
  while it lasts (`-Dorbital.workers.cap=0` leaves it); `mcctl chunks` counts what is loaded round the player and what the game holds
  of what is not, `mcctl tune playerwidth|workers N` sets either, `tools/sweep/eq-chunks-driver.sh` + `eq-chunks-summary.py` measure.
- **The wheel's STOP STRIKE shows from the Designator's full charge** (`ClientState.strikePendingUntil`), not only from the
  server's announcement, which a server far behind sends seconds late; the server plays the stop at the start of its next tick
  (`StopLatch`, `mixin/StopPayloadMixin`), and a hold of the Designator that began before the stop fires nothing (`FireHold.cancel`).
- **A strike's forceloads go in over a few ticks** (`StrikeLand.addPending`): nearest the target first, at least 192 chunks a tick and
  all within 12 ticks; a command waiting for a chunk whose ticket has not gone in yet has it made at once (`StrikeLand.missing`).
  `-Dorbital.tickets=atonce`: all in the tick they come, as before.
- **The block-edit engine works out a finished chunk's heightmaps and sky-light sources for the columns its edit changed only,
  and hands its light checks to the light thread as one task** (`world/edit/ColumnFix`; the Fold queued 8.4 million single
  tasks). The server game test checks every column of the land against the blocks afterwards; `-Dorbital.edit.columnsCheck=true`
  compares each fix with the whole-chunk way as it is made, `-Dorbital.edit.columns=off` goes back to it.
- **A read names blocks by their names alone unless told otherwise** (`world/Columns`): `Columns.withStates(tag, list)` before a
  query is asked makes it name the blocks of the list (ids, `#tags`, `#tag[prop=value]`) with their properties, as commands write
  them, so an edit sets them down as they stood (the Earthquake's `EqLand.EQ_STATES`, the Rust's `columns::with_states`); every other
  block stays its name alone, which the lasers' land code expects (water as a source, leaves made persistent). `Columns.keepEntities(tag)`
  (the port's own) keeps what every block entity the query comes by holds, and `Columns.restoreKept(from, to)` gives it to the block
  entity at the place the block was moved to, once the edit that moved it has gone in (`Blocks.made`): the Earthquake's chests keep
  their contents and its signs their text. It is the read's copy that is set down: what a player changed in a chest between the read
  (the strike's first seconds) and rest is not in it, and `/orbital stop` halfway through the land's edits can leave a chest at both
  places.
- **A strike command's light checks are held and go to the light thread as one task a chunk** (`world/edit/CmdLight`,
  `mixin/LightCheckMixin`), after the strikes' turn in the tick: every light batch copies the light engine's whole section maps,
  humongous at a 2 GB heap, and the game cut a batch every 1,000 one-block checks. Only on the server thread inside `Strike.run`, and
  only with the game's own light engine. `-Dorbital.edit.cmdlight=off`. `world/HeapPressure` says when the heap is short (the
  plates' LOW MEMORY notes, LaserResidency); `-Dorbital.heap.pace=on` also paces the edits by it (off: it made more light batches).
  `tools/sweep/heap-gametest.sh` and `heap-window.py` measure a strike's heap at 2 GB headless (docs/round-2026-12-03-lowspec).
- **The light thread must not stop, and a chunk's light sources are queued in a way that cannot meet a section the engine knows nothing of**
  (`world/edit/ColumnFix.propagate`, `world/edit/LightGuard`, `mixin/LightStorageGuardMixin`; docs/light-crash.md has the cause). The game's
  `propagateLightSources` task reads a chunk's blocks when the light thread gets to it and enqueues every light block without asking whether its
  section has light storage; the edit engine tells the engine a section holds blocks only at the chunk's finish, so a task of an earlier finish could
  find a glowstone in a section (high over the land, nothing beside it) that no report had reached yet, and `getStoredLevel` threw
  (`"layer" is null`): the game stopped, or headless no later edit's light finished. Now the finish's task first tells the engine every section's
  emptiness as it is when it runs, and the one lookup in `getStoredLevel` is guarded (a layer at level 16, which makes the engine drop the increase;
  counted, logged once at INFO, the chunk's light sources queued again by `LightGuard.repair`). Never call `light.propagateLightSources` for a loaded chunk
  yourself: `ColumnFix.propagate`. `-Dorbital.edit.propagate=vanilla` and `-Dorbital.lightguard=off` bring the crash back (test hooks);
  `-Porbital.test.lightstress=race|stress|plain` is the game test (docs/TESTING.md).
- **An urgent edit can yield to the tick** (`Blocks.yields`, the port's own, the Earthquake's cut): it stops once the mod's whole
  tick, its stages and commands before the edits too, has run `BlockEdits.YIELD_TICK_NANOS` (after `URGENT_MIN_NANOS` of its own),
  and carries on first next tick; and an urgent edit's `Blocks.later` columns go in behind the rest of it, not urgent
  (`BlockEdits.splitLater`). Neither changes the plan's edit, so parity is untouched. The engine's log line says how late the
  yielding edits went in. `-Dorbital.slowtick.ms=N` logs every mod tick over N ms with its reads, stages, commands and edits.
- **The game's section graph draws no empty section, whatever mesh the hold keeps for it** (26.3's `SectionOcclusionGraph`): land
  the hold keeps showing over sections the new land has emptied is drawn only because a section emptied while the hold is on it is
  told to the graph once the hold lets go (`WarpGame.emptied`, `mixin/warp/OcclusionGraphMixin`). Until 2026-11-30 the
  Earthquake's blocks of the low side vanished there from ~13 s to the swap.
- **The game builds a changed section's mesh again only where it is drawn** (26.3's `LevelExtractor.extract` takes the dirty sections of
  `visibleSections` only: in the graph and in the frustum), so after a strike that changes thousands of sections round the player
  (the World Eater's holes: 650 to 1,500 within 160 blocks, 25 s after it, 2026-12-14, `tools/sweep/we-catchup-driver.sh`) the ones out of
  view keep the old land (ghost), a stale shape or nothing (all still dirty) and, held as they were, decide what the graph reaches
  through them; flying through the hole the player meets them at the edge of the view (terrain flickering, a wall missing until it is
  looked at). `warp/SectionCatchUp` (from `StrikeShader.frameStart`, the game's own renderer only, nothing with Sodium) builds, from
  the moment no strike is drawn until 10 minutes after the last, up to 24 a frame of the dirty sections that are in the graph and
  hold a mesh, in view or not (the game's compile of a region taken as its extractor takes it; not while the game's compile queue is
  over 96); before a strike and long after one it does nothing. `mcctl terrain audit|vaudit|census|catchup` test it (`audit`
  compiles every section of a box afresh and compares: missing / ghost / stale, in the graph or not, dirty or not).
- **A hand's sounds go out as the plans' own** (`Strike`'s `HandEnv.cmds` sends a `playsound EVENT block @s X Y Z V P` through
  `StrikeViewers.followingSound`): before 2026-11-30 the Earthquake's falling trees, slabs and calves went out as commands and reached nobody
  more than 16 blocks off.
- **A target can be on land the server has not loaded** (a far-terrain mod draws it): `FarTarget.pick` walks the line of sight
  chunk by chunk, with vanilla's clip (collision shapes, through fluids) through loaded chunks; through a chunk not loaded it
  compares the line with the generator's ground (`getBaseHeight`, which generates nothing) and loads that chunk and the next two
  only where the line comes within 6 blocks of it. A miss loads nothing (vanilla's clip loaded up to ~2,900 chunks and held the
  tick 2 s). What it gives up: past loaded land a tree or a building above the generator's ground is passed over until the line
  reaches the ground under it (`FarTargetTests`; `-Dorbital.fartarget=clip` is the old pick). The strike holds what its land needs
  loaded with its own tickets until it ends or is stopped.
- **Every laser has its own pass and is on the wheel** (`uplink/Catalog.lasers`: `Laser.ALL`, by class: BEAMS, ORBIT, BOMBS,
  STORMS, EARTH, as Horizon 0.5.19's; all 24 since 2026-11-23, and the Unloading, the 25th, since 2026-11-29: EARTH, its
  catalog line, footprint (the last block of `footprints.txt`) and plate picture the port's own, as Horizon 0.5.19 has none). The Earthquake's falling trees, the lip's slabs and the blocks of the low side are drawn as
  the world warp's copy: the opaque terrain drawn a second time (`WarpRender.copyPass`).
- **The wheel is the Rust's Uplink ported whole** (`dev.orbital.uplink`): change its look in the Rust's terms (a part's numbers
  in `Uplink.java` and its panels, `LaserPlate`, `HubBand`, `TargetView`, `SettingsPage`, `WarnCard`, `Controls`, are `draw.rs`'s, line for line) and run `./gradlew test`: `UplinkGoldenTest` compares every shape of 76
  frames with what Horizon 0.5.19's own code gave (`common/src/test/resources/uplink/`, tools/uplink/README.md), `UplinkLayoutTest`
  audits every label at every GUI size. A new laser shows up with no change (class EARTH, a "?" crater, a plain disc in the
  hub, no picture) until it is given a line in `LaserUi.ALL`, `Catalog.entry` and `Catalog.marks`, a footprint (`Diagram.register`, or a block
  in `assets/orbitallaser/uplink/footprints.txt`), a picture (`textures/gui/uplink/KEY.png`, 384 x 216) and its rows
  (`UplinkState.rows`). The wheel's shapes are anti-aliased by hand (`UplinkPaint`: a one-screen-pixel fringe along every edge);
  the GUI pipeline culls back faces, so every quad is turned the game's way round (`Mesh.quad`).
  The port's own part of the main view, behind a `Ctx` field the goldens leave off: FLY SPEED under SETTINGS
  (`Ctx.flyOnWheel`, the owner 2026-12-08: off the settings page; a press on its bar starts a drag, `UplinkState.drag`/`release`,
  `WheelScreen.mouseDragged`; `mcctl press left down|up` holds the button).
- **Clouds fade for every laser** (`client/StrikeClouds`, from `StrikeShader.frameStart`): gone 1.1 s after any strike begins, back over 5 s after
  the last, on the wall clock. The game's by their colour's alpha; Distant Horizons' by leaving out pixels in its generic box shaders
  (`DhBlazeShaderMixin`, `DhCloudShaderMixin`, `DhCloudGroupMixin`). Under an Iris shader pack Distant Horizons' go at once.
- **The Naughty List is seasonal** (`Season`, `client/Seasonal`): on the wheel, loaded and fired only on the days the game's own chests are
  presents (`SpecialDates.isExtendedChristmas`: 24 to 26 December), or any day with SEASONAL EVENTS ON (`/orbital seasonal
  on|off`, kept). Out of season it keeps its place in `Catalog.lasers()` and is only in no class (`Catalog.hide`), so no index moves,
  and nothing of it is built ahead. `-Dorbital.season=on|off` stands in for the date; the client test and `playtest.sh` run with it on.
- **The Naughty List's pass reads what is the same for every pixel from the table** (`naughtylist/NlNear`, written once a frame by
  `client/NlClient.table`, past the server's words): the sleigh's trail, and balls round the small debris and the burning pieces, which
  the pass tests before it reads any of them. A ball must hold all that is drawn in it (`NlNearTest`): change a piece's flight, size or
  smoke in `naughtylist.wgsl` and change `NlNear` with it, or parts of it go missing on screen.
- **Settings are kept by the player's client** (`client/ClientState`, `config/orbital.txt`), as Horizon keeps them per game.
  The server's `Settings` are per player and in memory: a joined world is sent every kept choice (`OrbitalClient`'s JOIN,
  `wheel/WheelNet.options`), and a command that changes one tells the client (`SettingsNet.apply`), which saves it. A new
  setting needs all three: the field in both, the key in `SettingsNet`'s SetOption, and `ClientState`'s load, save and apply.
  How many strikes each laser has fired is kept apart, in `config/orbital-fired.txt` (`wheel/Fired`: the wheel's UNFIRED and
  FIRED). `SettingsNet.apply` also carries two things that are not settings: `lastseed` (this player's strike fired: the
  charge ring flies out, the count goes up) and `say` (a line over the mark: NO TARGET IN RANGE).
- **The follow camera runs on the client** (`client/FollowCam`, follow.rs): it starts on the strike the client was told of
  just before the server's `lastseed` (sent only to the player who fired, by `DesignatorItem.fire`).
- **Test with `tools/ctest.sh`, under `tools/capped.sh`** (docs/TESTING.md, "Running anything heavy"; docs/TESTING.md, "Client strike
  tests"). Never run the game, Gradle or a parity dump uncapped: on 2026-11-16 an uncapped dump took the whole desktop down three times.
- **26.3's depth is reversed and zero-to-one** (Projection.getMatrix swaps near and far in JOML's zero-to-one perspective: m22 =
  n/(f-n), m32 = f*n/(f-n); sky and the far plane are 0). The Distant Horizons merge was written for the old convention and handed
  the passes an all-sky depth whenever Distant Horizons was loaded: every effect drew over every block. `DepthShot` in the client
  test draws the depth the passes read: look at it before touching depth.
- **The far land** (`client/farland`, `farland/`, the port's own, LOOK: **auto by default** (the owner, 2026-12-05), kept by the client (`farland=`), the wheel's
  FAR LAND row (shown only without Distant Horizons or Voxy), `/orbital farland on|off|auto`, `-Dorbital.farland=` (wins), `mcctl farland
  on|off|auto|show|hide`; a loaded cell's height is the third highest of a 4x4 grid of its columns, `FarField.standsFor`; docs/round-2026-12-05-prerelease/farland.md): for players without Distant Horizons (`auto`), a coarse land out to
  3,072 blocks (192 cells a level since 2026-12-13, 4-block cells to 384; the fine levels' generator land laid on a lattice, `FarLandServer.LATTICE`) while a strike is drawn and 20 s after. The client asks as a strike begins (and ahead of one while the Orbital Override is
  held); the server makes the field round that player (`FarLandServer`: loaded chunks' tops on the server thread, the generator's surface
  elsewhere on background threads, ~2-3 s) and sends it once (~57 KB); the client draws it as blocky columns into its own picture, lays it
  over the game's sky pixels by the game's fog (`mixin/FarFogMixin` pushes the render distance's fog out while it shows, priority 500 so
  Sodium's copy sees it), and hands its distance to the passes' ground merge (`farmerge.fsh`). It also asks, a second after the strike
  begins, for the land as the strike will leave it (`FarLandNet.REFRESH`): the server holds that ask until the strike's land is done and,
  before it lets the land go (its early release, its plan's last removes or its end: `Strike.farLandHolds`), reads it into a field
  (`FarLandServer.holdLand`, the land held a few ticks for it), which the client morphs into. Until 2026-12-13 the client asked 3 s before
  the clock's end, after the Colossi's land was let go at ~30 s of 34: its statues were never in the far land. Left out while the Fold is
  on (no hook to bend it by the warp) and under a shader pack.
  **FAR LAND: ALWAYS** (2026-12-12, `-Dorbital.farland=always`, `/orbital farland always`, the wheel's FAR LAND row now STRIKES / ALWAYS / OFF,
  `farland=always` kept; docs/round-2026-12-12-farland-always/): the same far land all the time while playing, only without Distant Horizons or
  Voxy (beside them it acts as `auto`, which draws none). The default stays `auto`. `FarLand.follow` asks (`FarFollow.Gate`, plain Java) as the
  player joins, changes dimension, walks more than `FarFollow.threshold(rd)` (half a render distance, 96 to 256 blocks) from the field's
  middle, or lowers the render distance; one in flight, 10 s between asks, hysteresis (it stays asking until a field comes or the player is
  back within half the threshold). A field to be followed (`Ask.follow`) leaves a smaller hole (`FarFollow.hole`: the render distance less 64
  and the threshold; a strike's field leaves it less 48, which a walking player outgrows in 3 chunks), the server takes the samples a kept
  field nearby already has (`FarField.map`: cells lie on the same places because the middles are on a 64-block grid) on the worker threads and
  makes only the new strip, and the client lays the old land on the new field's cells (`FarField.carry`) so a moved field morphs in as a
  refresh does. `FarLimit` keeps a server from being swamped: a player's asks 4 s apart at least, one field in flight each, `farland.max_fields`
  (2) at once on the whole server, `farland.always=false` answers none (`config/orbital-server.properties`); what it won't make it answers
  with an empty field and the client leaves it 60 s. The Nether and the End (no sky) are never asked. A field is drawn only in the dimension it
  was made in. Under an Iris shader pack nothing is asked for or drawn (`FarLand.underShaderPack`). The card's memory for it is freed a minute
  after it was last shown. `tools/sweep/farland-always-driver.sh` plays it in a real client with no strike.
  **The far land is cut only where the game has drawn its own land** (2026-12-12, `FarMask`, `FarMaskProbe`; the owner saw sky between the
  chunks and the far land while chunks loaded): a byte a chunk round the camera (the chunk held, in `ChunkTrackingView`'s circle, its
  surface sections meshed: the game's `RenderSection` not UNCOMPILED, or Sodium's `isSectionReady`), read by FarLandDraw's grid in both
  stages; no field leaves a hole any more (`FarFollow.hole` 0). And while it shows, `FarLand.fog` pushes the render distance's fog to 70%
  of the far land's reach and stretches 26.3's atmospheric haze (0 to 1,024 blocks) to 640 to 6,144 (the owner: the fog covered the Fold);
  passes that fog by the land's reach get the far land's (StrikeFrame). `tools/sweep/farland-holes-driver.sh` (CUT=cylinder for the old cut).
  **How it is drawn** (blocky-far, 2026-12-13, docs/round-2026-12-13-blocky-far/; blocky, as the game's own land): every cell a flat top at a whole block's height (the morph between fields in whole blocks too) and
  straight walls down to its lower neighbours, so hills are terraces and badlands small steps, a coarse level's cell the same block wider;
  shaded by its facing as the game shades faces, lit by the game's lightmap at full sky light; each wall hangs past its neighbour by a
  skirt, 48 blocks where the neighbour is a chunk the game drew (`SEAM_SKIRT`: the white line at the real chunks' edge was sky under far
  land standing on the field's canopy height), a quarter block elsewhere. Until blocky-far (docs/round-2026-12-13-farland-quality/) a cell's
  top had its corners smoothed to the mean of the four cells round them where those are a slope (`FarLandDraw.SLOPE`, cells of 8 blocks
  and up): `mcctl farland smooth on` / `-Dorbital.farland.smooth=on` draws that again, for comparing. `mcctl farland lit off` too;
  `FarLandShaderTest` compiles the programs (glslangValidator). The Fold's grid takes the field to 2,048 only (`FoldFar.REACH`).
  `tools/sweep/farq-views-driver.sh` takes the same views (spawn, the seam, peaks, ocean, forest, village; noon and dusk; `cost`).
  **Raw GL beside the game's backend must save and put back blend and colour mask per draw buffer** (`glIsEnabledi`, `glColorMaski`...):
  the backend keeps its own copy and skips calls it thinks change nothing, so a plain `glColorMask` restore left the half-size stages'
  second picture unwritten and the Nuke's join looped on stale debris bounds (Xid 109). `tools/playtest.sh ... soft=N` plays a game on
  Mesa's llvmpipe in Xvfb (no card) for reproducing such faults off the card.
- **Past the render distance the passes are handed a ground** (`StrikeDepth.mergeGround`, `groundmerge.fsh`, written by hand):
  Horizon's far terrain fills every pixel below the horizon with land, and the passes were written for that; vanilla draws
  nothing there, so their dust and land lay on sky and hung over the horizon. Where the game's depth is sky and the ray goes
  down, the depth is the flat plane at the nearest strike's ground (the top of the block it hit), in one projection reaching
  32,768 blocks (as the Distant Horizons merge does; that merge comes first when it is on). Left out while the Fold is on and
  when the camera is at or under that ground. `-Dorbital.farground=off` leaves it out; the client test's `farground=ab` takes
  each moment with and without it (docs/round-2026-11-23-cleanup/fardust.md).
- **The driver's shader compiler takes gigabytes of native memory** on these passes, outside the JVM (since 2026-11-29 in the
  builder's process, below, not the game's), one pass's compile at a time (`-Dorbital.warmup.atOnce`, `-Dorbital.warmup.threads`): from 0.1 GB (the Payload's join) to 6.6 GB (the World Eater's
  half stage), not in step with the GLSL's size (docs/round-2026-11-22/perf-client.md has every pass's). So ShaderWarmup builds only
  the chosen laser's passes (at the start the one the wheel last picked, then each as the wheel picks it; `-Dorbital.warmup.all=true`
  for all), and hands the compiler's freed memory back with malloc_trim (glibc keeps it otherwise). The NVIDIA compiler's memory is
  set by its inlining: `tools/build_shader.py` keeps what it inlines small (steps 4b-4d), and `tools/glcompile` measures a pass's
  cold compile outside the game (with `-Dorbital.warmup.dump=DIR`). `#pragma optionNV(inline none)` (`-Dorbital.warmup.noinline=`)
  cuts the memory to ~2.5 GB but makes the pass 2-10 times slower on the GPU and broke the Payload's compile: off.
- **LOADING** (`client/StatusPanel`, as Horizon's): while the loaded laser's effects are not built (`ShaderWarmup.builtNow`) the
  plate over the hotbar and the wheel say LOADING, and a press of the Orbital Override only clicks: the client holds the press back
  (Fabric's `UseItemCallback`), so it never reaches the server, and one held until LOADING has gone fires nothing either. A
  fire asked for another way (`/orbital fire`, a script) still waits on the server, below.
- **A strike waits for its effects** (`FireHold`, the port's own): the firer's client tells the server whether everything a strike of
  its loaded laser draws with is built (`FireHold.Built`, sent by `ShaderWarmup.report` whenever `StrikePasses.chosenBuilt` changes:
  the passes at the QUALITY chosen, the world warp's terrain pipelines for the renderer in use, the two depth merges), and a fire
  asked for before it is (`DesignatorItem.fire`: the Orbital Override and `/orbital fire`) waits on the server (the client's overlay
  says LOADING) and starts on the tick the client says built. `/orbital stop`, another laser, leaving or another dimension drop it. Only
  the firer is waited for (another player's client is told `prepare` as a laser is loaded and builds it behind its own); a client
  that says nothing in 3 s is not waited for, and none longer than 5 minutes. `Strike.start` itself never waits (the tests call
  it). `-Dorbital.fire.wait=off`: fire at once, as before. A new thing a laser draws with (a pipeline) must be in
  `StrikePasses.chosenBuilt`, or the strike starts ahead of it.
- **The Orrery's shot waits for its land** (`FireHold`, `StrikeLand.Early`, `LaserSpec.landFirst`, 2026-12-11; java/docs/orrery-port/W1-land-first.md):
  an island's underside and walls are real cuts, and a cut into a chunk not loaded when it came due was left out for good, so land generated a
  second late flew with its grass skin alone (also its heights, land read and shadow map: "1681 tops read, 2556 flat"). A laser that asks
  (`landFirst(radius)`: only the Orrery, 128 blocks, 240 of its 361 chunks, held to the places its plan reads by `LandFirstTest`) has its shot
  held until every chunk within the radius of its target is loaded to FULL: the tickets are the strike's own forced-like kind, counted with its other
  holds, made 192 a tick nearest first when the shot is asked for or the Designator's charge begins (`DesignatorItem.onUseTick` primes at ticks 2 and
  9), adopted by the strike as it starts (`StrikeLand.adopt`) and let go by the shot after, so a chunk never loses its ticket between; a shot that is
  dropped (`/orbital stop`, the wheel's STOP, another laser, leaving, a new press) gives them back. Where all is loaded already the strike starts on the same
  tick as before. The firer's client is told (`landwait` on|off through `SettingsNet.Apply`) and says LOADING (`StatusPanel.landWait`; the wheel's STOP
  STRIKE shows). No wait is longer than `FireHold.LAND_MOST` (20 s): then it starts as it always did, and what is late is made good by the next item.
  `-Dorbital.fire.land=off` does not wait. The worker pool is not held during the wait (full speed; `WorkerCap` takes over as the strike begins).
- **An edit can keep a run for a chunk not loaded** (`Blocks.keepLate`, `world/LateEdits`, 2026-12-11): the engine leaves a run in a chunk not loaded
  out for good (`ActiveEdit`: "a chunk once found not loaded stays left out"). An edit that sets `keepLate` has those runs kept, in order, per chunk,
  and made as an edit of the same owner's the tick the chunk is loaded (`LateEdits.tick`, first thing in `BlockEdits.tick`), until the strike's
  clock passes `lateUntil` or it ends or is stopped (`BlockEdits.cancel`). Only the Orrery's cuts and wall pocks ask (`OrPlan.keepLate`, until the
  swap at 35.28 s); every other laser's edits are as they were. `-Dorbital.edit.late=off`: left out for good, as before. The log's `late edits:`
  lines say how many runs were kept and made.
- **With Sodium the terrain hold keeps one mesh a section, the newest** (`client/warp/SodiumHold`): Sodium builds a section again
  every time a block of it or of a neighbour changes, and a strike's land goes in over many ticks, so one held section is built
  many times. Keeping them all passed the hold's memory limit 2.6 s before the Fold's reveal at render distance 16 (the hold then
  ends by itself and the real, cratered land shows through the closed fold: `[warp] the terrain hold ended: ...` in the log is that
  fault; `let go` is the good ending, with what waited). Sodium takes only the newest of several meshes for a section anyway.
  `-Dorbital.hold.newest=off` keeps every mesh, `-Dorbital.hold.sodiumMiB=N` sets the limit. The hold's 30 s are counted in game
  ticks, not while the game is paused.
- **The game has 8 channels for streamed sounds and drops a ninth without a word** (`"stream": true` in sounds.json: only the
  Fold's 22; music takes one even at volume 0). One Fold plays six at once at most; two Folds at once ran out. A streamed strike
  sound the engine does not start is played from memory instead (`NetClient.FromMemory`), and any strike sound it still does not
  start is a WARN. A streamed sound also stops for good if the client's ticks stop for 3-4 s (its buffers run dry).
  `-Dorbital.sounds.log=true` logs every strike sound handed to the engine; `tools/sounds/heard.py` finds them in a recording of
  the game's sound output (docs/TESTING.md). The game's own debug log does not name the sounds it plays.
- **A sound made at a point must go out as `playsound EVENT block @s X Y Z VOLUME PITCH`** (nine words, an `orbitallaser:` event):
  `StrikeViewers.followingSound` sends that as a sound packet to the firer, and the client fades it to nothing at the volume (up to 16;
  over 1 it is no louder, it carries further) x the sound's own `attenuation_distance`, as Horizon does. The same through the `playsound` command (`@a`, or any other form) reaches only players
  within 16 blocks x the volume of the point, whatever sounds.json says: the Rod's hum and the Supercell's funnel roar were heard
  by nobody until 2026-11-28.
- **NVIDIA links a program on the thread that first asks its link status, and while it links every other thread of the process
  waits at its next OpenGL call**: on a cold driver cache the Downfall's link held the game's frame 3.9 s. A second GL context on a
  worker thread does not help (tried 2026-11-29, shared and unshared: the frame was as long as the link). So a program is compiled
  and linked in **another process** (`client/ShaderProc`, started by `client/GlBuilder`: only LWJGL and the mod on its path, up to
  two at once, its compiler's memory handed back with malloc_trim after each program), handed back as a program binary, loaded with
  `glProgramBinary` in the game's context one a tick (`client/GlPrograms`), and kept on disk in `.orbital/programs/DRIVERHASH/` in
  the game folder, keyed by the shaders' text, so a second start loads a laser in under a second. Another driver version's binaries
  are deleted. If the builder can't start or fails twice, the old way is used (the driver's threads compile, the render thread links).
  `-Dorbital.warmup.builder=off` is the old way; `-Dorbital.warmup.cache=DIR|off` moves or turns off the program cache;
  `-Dorbital.warmup.ahead=page|all` also builds the other lasers of the chosen laser's wheel class, or every laser, behind it (off
  by default). The builder's log is `builder-N.log` beside the binaries (docs/round-2026-11-29-catchup/speed.md).
  **A binary is finished by the driver at its first draw in each process** (seconds for a big pass, the render thread stopped, and a
  second context on another thread stops it as long), unless the driver's disk cache held it finished **when the game started**: NVIDIA
  reads that cache once a process, and gives every process running at once a file of its own (found 2026-12-24), so what another process
  finishes beside the game no later game reads by itself. So `early/DriverCache` gives the primer (`GlBuilder.Primer`, `ShaderProc prime`)
  a cache folder of its own, which the next start takes over, and `BakeAhead` primes what the game used and then every baked program
  while the game is idle (`PrimeQueue`; `-Dorbital.bake.prime=off`). The driver writes that file only as a process ends normally: a
  program counts as primed only then. In the session a laser's pipelines are primed one a frame (`StrikePrime.SPREAD`, `-Dorbital.prime.spread=off`).
  **One heavy hand-over a frame** (`client/LoadBudget`, 2026-12-12): a binary taken (`glProgramBinary`), its link status asked, the game
  finishing a pipeline with it, a compile or link in the game, and a pass's first draw each take a frame of their own, counted by frames
  (ticks run before the frame is drawn and share its one), not ticks: after a long frame the game runs up to ten ticks in the next, and
  one a tick took several programs in one frame (the owner's 0.6.0 log: 187 + 144 ms). `-Dorbital.load.budget=tick` is the old way. The
  world warps' first draws (`WarpRender`, `DhWarp`, `DhBlazeWarp`, `FoldFar`) take theirs from the same one. **While a world's loading
  screen is up and there is no level yet** (`client/LoadScreen`; the game runs frames but no client ticks there) the chosen laser's
  programs go on being taken and drawn once, so those stalls are behind the screen; once the world is ready the
  screen stays up for the rest 5 s at most (`LevelLoadTrackerMixin`), and never for a program that has to be compiled. `-Dorbital.loadscreen=off` leaves it out. A program
  the builder hands back nothing for (its process ended under it) is sent to the builder again, twice, before it is compiled in the
  game; a bake that gives way to the game's own program (`GlBuilder.giveWay`) is no failure of the builder (two such used to turn the
  builder off for the session).
- **Two port-only changes to shared shaders** (each in the build script, applied as the WGSL is translated): the Earthquake's dust
  fogged over the game's own fog band (`build_shader.py`'s `EQ_DUST_FOG`: the pass's `view_params.z` is the game's render distance
  here, the far terrain's in Horizon) and the faces a falling tree's crown hid lifted out of its shade (`build_warp.py`'s `EQ_AO`).
- **The passes that draw blocks read the game's block atlas** (the Hurricane, Tsunami, Sky Breaks, Convergence, World Eater:
  `client/BlockAtlas`, `tools/build_shader.py`'s `[atlas]`): binding 8 the atlas, binding 10 the sprites' rectangles, and the face
  words' 13-bit "layer" is a sprite's place in that table. The server's tables leave those words 0; the client fills them as the
  words arrive and again on a resource reload. `-Dorbital.atlas=off` draws the average colours, for comparing.
- **The Orrery** (`orrery/`, laser 25, a working title; being ported from Horizon's branch `orrery` at 86835718: docs/orrery-port/PLAN.md the
  plan, `orrery/package-info.java` and its README the map: who owns which file, the server to client dataflow (the land-dependent facts
  travel as `OrFacts`; the client rebuilds `OrGeo` from the announcement and them and never reruns what depends on the land), the frozen
  interfaces (`OrWords`, `OrFacts`, `OrRender`, `OrGeo`'s signatures), and the traps). Stage 0 is in: the laser registered, its pass and warp
  generated (`tools/build_shader.py orrery`, `build_warp.py orrery`), the skeleton; most bodies throw "stage 0: ... is package X's" until
  that package writes them. Its wheel pieces are in (`LaserUi`, plate, icon, measured footprint; the wheel's goldens are the 26-laser ones).
- **The Unloading** (`unloading/`, its README; laser 24, the first Horizon has not released: ported from its branch at 6fd95b47):
  its plan is the Rust's, but the void's carry and the anchor the sky's plates keep clear of are lib.rs's there, so here its
  `LaserSpec` entry starts `UlHand` beside the plan (`StrikeBeside.unloading`) (a `Plan.HandTick`, never a `Plan.Hand` event: the parity dump would have a line the Rust's has
  not). Its directories carry every chunk's times as float bits, so `UlMath` has glibc's `logf` and `powf` themselves (the double
  functions rounded once differ in the last place for one input in 400 and 1,600: two words of 9,713 differed). Its pass paints
  `frame.sky_color` as the sky itself, so `StrikeFrame` hands that one pass the game's own sky colour (its look's `gameSky`) (every other pass a plains
  noon's). Its materials' texture words are filled on the client (`BlockAtlas.unloading`, from `UlLand.TEX`); the server's are 0.
  Its `dFdy` is turned over in the translation (`build_shader.py` 3i), as the warps' is. It deletes whole chunks, chests and all:
  only in a throwaway world.
- **Instanced debris** (`/orbital debris instanced|entities`, the port's own, off by default; docs/round-2026-12-01-port/debris.md):
  on, a strike's `summon minecraft:falling_block` is caught in `Strike.run` and kept as a throw (`debris/Debris`: flown on the server
  tick by FallingBlockEntity.tick's rules, landed through `BlockEdits`), and the players in a falling block's tracking range fly and
  draw the throws in one instanced draw (`client/debris`, `shaders/core/debris.*`, drawn in the game's solid pass by
  `mixin/DebrisSolidMixin`). The plans are unchanged. A throw moves only where its chunk and the eight round it are loaded now:
  the level's collision lookup waits for a chunk that is being loaded (6 s ticks in the server game test until that was checked).
  `-Dorbital.debris=instanced` turns it on for a run (`-Porbital.debris=instanced` for the server game test, which then fails on
  throws left in flight); `-Dorbital.debris.count=true` logs the throws, the falling block entities and every tick's length every
  2 s (`tools/sweep/debris-driver.sh`, `debris-table.py`).
- **A strike's leftovers are swept** (`world/Leftovers`, the port's own, since 2026-12-04): once none of a strike's edits waits,
  what still hangs over the columns it changed (rubble on ground a later edit took, trees whose trunks went, pieces cut from under)
  is found (O(changed columns), 5 ms a tick for all strikes) and taken away in one edit of air; and every falling block it threw
  that froze in a chunk that does not tick is put down where it would land (`StrikeLand.landStuckThrows`: only its own, tagged
  as they are run, `StrikeCommands.tagThrow`; none with terrain off). A new laser that leaves
  pieces in the air on purpose (islands, a ring of debris, a hanging star) needs `.pieces(Policy.KEEP)` in its `LaserSpec` entry, or its
  design is swept; every block it throws needs an end. The land after a strike differs from Horizon's there (PARITY.md);
  `-Dorbital.leftovers=off` sweeps nothing.
- **No strike changes the world's lowest layer** (its bedrock floor; since 2026-12-08, `world/edit/FloorKept`): the plans cut down
  from the ground they read, and fired into a pit (a shaft an earlier strike left) several reach under the world. The block edits stop
  a block over it (`ActiveEdit`, `Spans.floorKept`) and a strike's own commands are refused there (`mixin/FloorKeptMixin` at
  `Level.setBlock`, while `Strike.run` runs one). The plans are unchanged (parity). `./gradlew runGameTest -Porbital.test.pit=1`
  fires each laser down a Plasma's shaft and checks the floor (build/tests/report-pit.md); every strike test checks it too.
- **The wheel's sounds are the mod's own** (`client/wheel/UiSounds`, the port's own, since 2026-12-06; picked by the owner on
  docs/round-2026-12-06-uisound/): the ordinary ones (open, close, hover, turn, select, on, off, confirm, deny, warn, stop) are
  sounds.json's `ui.*` events, several takes each the game picks between, played with a little pitch and level jitter; each blade
  coming in clicks as it is halfway out (`ui.blade`, `UplinkState.CLICK_AFTER` on the wheel's own clock: `takeArrivals`), its pitch
  a note of a harmony picked at random as the class comes in (`UiSounds.harmony`, within -4..+5 semitones), centred (no pan).
  The laser pick is `ui.pick` (round 18's S2 Breath, three takes). Files made by `tools/sounds/ui_export.py`.
  `-Dorbital.uisounds=old`: the game's click and beacon as before (no hover, close or blade clicks).
- **The block edit engine finishes each chunk once a tick** (`world/edit/FinishBatch`): every edit of a tick writes its blocks at
  once (a later edit's surface read sees them; heightmaps past `primeOver` are put right before such a read), and each chunk it
  touched is finished (heightmaps, light, the resend) once, after the tick's edits, up to the tick's edit deadline; the rest carry
  to the next tick, and while any chunk is due `BlockEdits.pending` holds every strike's land. The Fold's chunk finishes fell 87%
  and its strike's server time 34% (docs/round-2026-12-04-refactor/w2-finish.md). `-Dorbital.finish.batch=off` finishes per edit
  as before; `-Dorbital.finish.check=on` checks every surface read against a fresh heightmap. The log's end line: `finishes
  batched: N asked, M made in F flushes (C carried to the next tick), R heightmaps put right early`.
- **Distant Horizons is told of the chunks the block edits change** (`world/DhLod`, 2026-12-05): it takes a chunk's change only when the game saves the chunk (at most every 10 s, and a save that comes while the chunk waits in its queue is dropped: the Fold's crater stood as old land in its far land for 20-30 s, some chunks for good, with Distant Horizons generating). Each chunk `Resend.out` sends goes to `IDhApiTerrainDataRepo.overwriteChunkDataAsync` once it has settled (10 ticks). `-Dorbital.dh.push=off` leaves it to the saves.
- **Voxy is told of the chunks the block edits change** (`world/VoxyLod`, 2026-12-20): Voxy builds its far land only from chunks the client holds (as one unloads, or a block in one changes), so a strike past the render distance left its old land standing there until the player went to it. In a game on this machine its instance is in the same process: each chunk `Resend.out` sends is handed to `VoxelIngestService.rawIngest` (by reflection, no Voxy class linked) as copies of its sections and their light, once settled (10 ticks), 32 chunks a tick. `-Dorbital.voxy.push=off` leaves it out. Voxygen (Voxy's seed generator, `voxy-worldgen` 3.0.0) logs a few hundred `chunk X,Z failed` warnings round the spawn as a world opens, before any strike: its own, not the port's.
- **A land read keeps water and lava deeper than it reads** (`land/Land.FLUID_COLS`, also `PlLand`, `WeLandBase`; 2026-12-05), and the Rod's, Nuke's, Six Stars', Payload's and Carpet Bomb's craters dig a lava pool they cut into: the Rust left both alone and they stood as pillars in the craters. A deliberate difference from Horizon (PARITY.md); `-Dorbital.land.fluidcols=off` for the Rust's land.
- **The server game test's tick numbers left out the wrong tick until 2026-12-05**: its three level saves a strike (at a quarter,
  half and three quarters) were counted as strike ticks and the tick before each dropped, so a "slowest tick" at a quarter of a strike
  (the Fold's 151 ms at 14.8 s, the Convergence's 66 at 14.9, the Sky Breaks' 12.3, the World Eater's 22.4...) was the test's own save.
  Reports before then overstate those lasers' worst ticks. The report now also gives the server thread's CPU time; to see where a
  strike's server time goes, `-Porbital.test.tickprint=MS -Pjfr=NAME` and `tools/tests/jfr_strikes.py`
  (docs/round-2026-12-05-prerelease/ticks.md).
- **A mod's light engine keeps no `ChunkSkyLightSources`** (ScalableLux, Starlight's kind: the edits then tell it of every changed
  block), and **Moonrise keeps its own copy of the heightmaps** (heights written under a Heightmap go through `setRawData`):
  `world/edit/ColumnFix`, docs/round-2026-12-04-refactor/world.md; `tools/compat/server.sh` checks both.
- **Never `@Redirect` a Sodium or vanilla call Iris also redirects:** Mixin keeps one of two redirects of an instruction, and Iris's
  are required, so the game crashes joining a world with Sodium and Iris. Inject at HEAD and RETURN instead
  (SodiumDefaultChunkRendererMixin). The client test with `mods=build/testmods-iris pack=...` catches it.

## Before you call a change done

1. `./gradlew build` passes (both loaders, the unit tests, `checkNoLoader`).
2. Every plan you touched still says PARITY in `tools/parity/compare.py LASER --java`, or PARITY.md says why it differs.
3. In a throwaway world, one strike of each laser you touched with terrain off, then with it on: the chat stays empty (a
   strike's words go to the action bar), and the land ends as Horizon's does (a shaft to bedrock where Horizon digs one).
4. With an Iris shader pack and without, walking with view bobbing on during the strike: the effects stay fixed to the land.
5. `/orbital stop` mid-strike ends the picture, the sounds and the smoke at once.
6. `logs/latest.log` has no ERROR, and no WARN from `dev.orbital`: a strike that looked right but logged one failed.
7. [PARITY.md](PARITY.md) and [docs/PARITY-CHECKLIST.md](docs/PARITY-CHECKLIST.md) say what changed.
   [docs/BUILD-AND-TEST.md](docs/BUILD-AND-TEST.md) has the commands.
