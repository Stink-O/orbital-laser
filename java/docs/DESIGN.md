# How the port works

A map of the code for anyone about to change it. The Horizon version (the Rust mod on `main`) is the reference for what a
strike does, looks like and sounds like; this page is about how the Java code gets there. Where a class has a long comment at
its top, that comment is the detail and this page only says where it fits.

## Two halves

A strike has a server half and a client half, as in Horizon, where the mod's plan runs in the game's tick and its post pass in
the frame:

- **The server** (`common/src/main/java/dev/orbital/`) works out the strike's **plan** and plays it on the server tick: the
  commands, the block edits, the sounds, the shoves, the table of numbers the picture reads. In single player this is the
  integrated server, in the same JVM as the client.
- **The client** (`common/src/client/java/dev/orbital/client/`) draws the strike's **pass**: a full-screen shader over the
  finished world, every frame, reading the scene's colour and depth, the camera and the strike's table. It also does what
  belongs to the player's own screen: the camera shake, the flashes, the follow camera, the carries' moves, the wheel and what
  shows over the game.

They talk only through the mod's own packets (`Net`, `SettingsNet`, `PackNet`, and a few of a laser's own, such as
`CarryNet`). A client without the mod can still join a server that has it: the packets are optional on both loaders.

## A strike from start to end

1. **The hold.** `DesignatorItem` is the Orbital Override. Held for `HOLD_TICKS` (0.7 s, lib.rs's `LOCK_TICKS`), it picks a
   target with `FarTarget`, up to 1,000 blocks out. `/orbital fire` does the same from a command.
2. **The target.** `FarTarget.pick` follows the line of sight with vanilla's clip (collision shapes, through fluids), as lib.rs's
   `world::raycast` does on Horizon. Where only a far-terrain mod draws the land, the clip loads (or generates) each chunk the line
   crosses, so it is exact; a line that meets nothing (over the horizon) asks for every chunk under it, about a thousand for
   1,000 blocks, and holds the server's tick a second or two (`FarTargetTests` measures it).
3. **The rules.** `DesignatorItem.fire` asks `ServerRules` whether this player may fire and the pack allows the laser, then
   hands the fire to `FireHold`, which keeps it until the firer's client says the laser's passes are built (so a strike never
   plays ahead of its picture). `fireNow` asks again (things may have changed while it waited), works out whether the strike may
   change the land (the player's TERRAIN DAMAGE, the server's rules, other mods through `dev.orbital.api`) and calls
   `Strike.start`.
4. **The plan.** `Strike.start` picks the laser's planner (`StandardPlan` for Plasma, Godly and the Black Hole, `MeteorPlan`,
   `MothershipPlan`, and a package each for the rest: `nuke/NukePlan`, `fold/FdPlan`, ...) and gets back a list of `Plan.Ev`:
   events on a timeline in seconds. The seed of the strike's look is worked out from the target, or is the player's held seed
   (`Settings.seed`).
5. **The tick.** `Strike.tickAll` runs at the end of every server tick and plays each strike's events as they come due (below).
6. **The announcement.** Every player of the level within 1,500 blocks of the target is told of the strike (`Net.StrikeFx`: the
   laser, the target, the seed, the clock) and sent its table (`Net.StrikeData`, then `Net.StrikeWords` for each change). A player
   who comes within range later is told then, with the table as it stands.
7. **The picture.** The client's `StrikeShader` draws the laser's pass every frame by the strike's own clock, which the server
   keeps in step (`Net.StrikeClock`; the picture's clock runs with the wall clock, steered to the server's ticks: `StrikeClock`).
8. **The end.** A strike ends when its length has played (`Laser.length`, or the World Eater's take's own), or on `/orbital stop`
   or the wheel's STOP STRIKE, which drop what is still queued, let go of every chunk the strike held, stop the mod's sounds and
   tell every client to drop its effects (`Net.StopFx`). Block edits already made stay made.

## Plans

`Plan` is the Rust's `strike.rs` Plan in Java. An event (`Plan.Ev`) is one of three things at time `t`:

- a **command**, run as the server runs any command (`fill`, `setblock`, `summon`, `particle`, `playsound`, `kill`, ...);
- a **stage** (`job`): code that runs when it is due and returns more events. The big lasers do most of their work in stages, so
  they can use what the world answered (below) and spread the work over many ticks;
- an **act** (`Plan.Act`), for what a command can't say: block edits straight into the chunks (`Edit`), reads of the land
  (`Read`, `Survey`), words of the pass's table (`Words`, `Table`), commands for when the budget is to spare (`Spare`), a shove
  (`Shove`), a per-tick hook on the firer (`Hand`), and a sound played from where it is made (`SoundFrom`).

The plans reproduce the Rust ones number for number: the same constants, the same order of work and the same random numbers
(`Rng` is the Rust mod's xorshift64* generator, bit for bit). `tools/parity/compare.py LASER --java` plays a Java plan over a
synthetic land and compares every event with the Rust's own dumps; [../PARITY.md](../PARITY.md) has the results. Keep that
passing when you change a plan: change the Rust first, or say in PARITY.md why the two differ.

## The land

- **Budgets.** All strikes share Horizon's per-tick budget of 20,000 blocks and 400 commands (`Strike.BLOCK_BUDGET`,
  `CMD_BUDGET`), taking turns. A command's block count is estimated from its text (`StrikeCommands.blockCost`). The stages, the block
  commands and the spare commands may take 20 ms of the tick, less while the server's own ticks run long (`world/TickLoad`).
- **Block edits** (`world/BlockEdits` and `world/edit/`) are the port's `world.edit-blocks`: blocks written straight into the
  chunk sections, far faster than `fill`. Each changed chunk is relit once and sent whole to the players who see it. Edits wait
  in order and go in as fast as they come due while the game keeps up, fewer a tick while the frames or ticks run long
  (`world/Pace`, the Rust's pace.rs).
- **Reads** (`world/Columns`) are the port's `world.read-columns` and `world.surface-height`: a stage asks, and a later stage
  reads the answer once it is in, as in the Rust.
- **Chunks** a strike works on are held loaded by tickets of the mod's own (`Strike.registerTickets`), never saved with the
  world: a plan's `forceload add` becomes one of them, and the strike's end or `/orbital stop` lets them go.
- **Falling blocks** a strike throws are `falling_block` entities by default; `/orbital debris instanced` flies them on the
  server without entities and draws them in one instanced draw (`debris/`, `client/debris/`).

## Passes

- **Where they come from.** Every pass is generated from the Rust's own WGSL (`mod/shaders/*.wgsl`) by `tools/build_shader.py`,
  which assembles the pass as the Rust build does, translates it to GLSL with naga (`tools/wgsl2glsl`) and patches the result for
  the game's OpenGL path. The output is checked in under `common/src/client/resources/assets/orbitallaser/shaders/post/`: never
  edit it by hand. See [../tools/README.md](../tools/README.md).
- **What a pass is handed** is what Horizon's fork hands it: the scene's colour and depth, a `Frame` block laid out as the fork's
  prelude has it (the camera's matrices and vectors and sixteen `params`), and the strike's table, which here is a 4096-wide
  `R32_UINT` texture in place of the fork's storage buffer. The passes that draw blocks also get the game's block atlas and a
  table of its sprites (`BlockAtlas`).
- **When it is drawn:** at the end of the level's main pass (`ClientEvents.LEVEL_END_MAIN`). Under an Iris shader pack, which
  lays its own picture over everything drawn before it, the pass is drawn later, at the start of `GameRenderer.render3dHud`
  (`mixin/GameRendererMixin`), with the projection the level was drawn with (it includes the view bob, so the effects stay put
  while walking).
- **Depth.** The game's depth is reversed (1 near, 0 far). Where Distant Horizons draws the far land, its depth is merged into what
  the passes read (`DhDepth`); without a far-terrain mod, a flat ground at the strike's level stands in past the render distance
  (`StrikeDepth.mergeGround`).
- **Several strikes** are drawn one after another, each over what the one before left, each with its own clock, table and
  uniform buffer.
- **QUALITY.** FULL draws the whole pass at full size. FAST, for the lasers whose Rust pass has a half-size stage, draws the
  smoke at half size (`NAME_half.fsh`) and joins it to the sharp parts at full size (`NAME_join.fsh`). PERFORMANCE is FAST with
  the World Eater at its lightest.
- **Building them** takes the driver from a second to a minute for a big pass, so it is done ahead and off the render thread
  (`ShaderWarmup`), only for the laser the wheel picks. A program is compiled and linked in a small process of its own
  (`GlBuilder`, `ShaderProc`) and loaded into the game as a program binary (`GlPrograms`), kept in `.orbital/programs` in the game
  folder for the next start. The port draws with the game's OpenGL backend; under its Vulkan backend the wheel says the effects
  need OpenGL (`GraphicsApi`).

## The world warp

Three lasers bend the land itself: the Fold, the Earthquake and the World Eater. In Horizon that is the fork's `render.set-warp`;
here `client/warp/` joins the warp's GLSL (made by `tools/build_warp.py`) to the game's and Sodium's terrain shaders, turns their
culling off while the warp is on (`mixin/warp/`), holds the old land on screen while the new goes in (`WorldHold`,
`SodiumHold`) and bends Distant Horizons' far land too (`DhWarp`). Under an Iris shader pack, which has no program
for the warped pipelines, Iris is asked for its own terrain programs again with the warp joined in (`IrisWarp`), and they are swapped
in while the warp is on; the ORRERY's islands and the far land stay still under a pack.

## Sound

The sound files and `sounds.json` are the Rust's, and `OrbitalSounds` registers a sound event for every key of it. The plans play
them as Horizon does: most through `playsound` commands, and the ones Horizon plays at a point as a packet to the player
(`Net.StrikeSound`, `Plan.SoundFrom`), so they fade with distance as Horizon's do. PARITY.md's Sounds paragraph has the detail.

## On the player

- **Shakes and flashes** reach the client as packets and are played by `ClientFx`: the shake is Horizon's camera shake (jolts that
  add up and die away, turning the view under the walking bob), a flash is a colour laid over the whole screen.
- **Shoves** (`Plan.Shove`: the Nuke's and the Rod's knockback) are a kick to the player's velocity (`Net.Push`).
- **Carries** (the Tsunami, the Hurricane, the World Eater, the Unloading, the Earthquake's walk) move the player on their own
  client each tick, worked out on the server (`CarryLink`, `client/CarryClient`).
- **The follow camera** (`client/FollowCam`) flies the player round the Payload's or the Nuke's bomb and puts them back after.

The KNOCKBACK switch turns the shoves and the carries off.

## Settings

The server keeps each player's choices in `Settings` (the laser loaded, TERRAIN DAMAGE, QUALITY, the wheel's rows), in memory
only. The player's client keeps them between sessions in `config/orbital.txt` (`ClientState`) and sends them as a world is
joined; a command that changes one tells the client (`SettingsNet.apply`), which saves it.

## Servers and other mods

- `ServerRules` holds every permission check and the pack rules of `config/orbital-server.properties` (who may fire, whose
  strikes may change the land, lasers switched off, strike caps). [../INSTALL.md](../INSTALL.md) describes the file.
- `dev.orbital.api` lets other mods refuse a strike or keep their land as it is (claims), and hear when one fires and ends.

## Loaders

`common/` is built against the plain game; `fabric/` and `neoforge/` are thin layers that compile it into their own jars and
reach it through `dev.orbital.platform` and `dev.orbital.client.platform`. [../AGENTS.md](../AGENTS.md), "Loaders", has the detail.

## The wheel

The wheel is Horizon 0.5.19's Uplink, ported: the layout, the catalogue and the target views in `dev.orbital.uplink` (plain
Java, tested against the Rust's own output), drawn by `client/wheel/WheelScreen` and `client/wheel/`.
