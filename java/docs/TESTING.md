# Running anything heavy (contributors and AI agents: read this first)

**Every Gradle build, test, parity dump, game test and game run goes through `tools/capped.sh`.** On 2026-11-16 a Supervolcano
parity dump grew to 37 GB, three times; each time the kernel's out-of-memory killer took down much of the desktop with it.

```sh
tools/capped.sh ./gradlew build                    # 14 GB cap, 1 hour limit (defaults)
tools/capped.sh -m 8G -t 900 ./gradlew test        # a smaller cap and a 15 minute limit
python3 tools/parity/compare.py nuke --java        # compare.py caps both sides itself (PARITY_MEM, PARITY_SECONDS)
tools/ctest.sh payload                             # the client strike test: capped, gated and offscreen (docs/TESTING.md)
```

- `capped.sh` runs the command in a systemd scope of its own with a memory cap and no swap (`-m`, default 14G), a time limit
  after which the whole scope, every child process included, is stopped (`-t`, default 3600 s), and a shared slice that holds
  all such jobs together under 24 GB. Two lines of defence keep the kernel's OOM killer from ever firing (each of its kills puts
  "memory shortage" notices on the desktop): `MemoryHigh` at 75% of the cap, where the kernel throttles the job instead of
  killing it, and a watchdog running outside the job's scope (inside, it was throttled with the job) that kills the whole scope
  at once when what can't be reclaimed (anon and shmem: the driver's mapped buffers are shmem) stays over that line for 2 s or
  reaches 85% of the cap, writes the scope's memory.stat to `$CAPPED_DIAG` and exits 86. What a job leaves running in its scope
  is killed when it ends. It prints the job's peak memory: know a job's real size before making it bigger.
- **The memory budget on this machine:** 62 GB of RAM, swap already full, and the owner's own programs using about half. A
  test client gets at most 6 GB in total, heap and native, Gradle and gamescope together (`tools/ctest.sh`'s default). With a
  warm driver shader cache the Payload peaked at 3.0 GB, the Nuke 3.5, the Supervolcano 5.3-5.7 (so not under this cap: it is
  throttled at 4.5 and stopped). A first start with an empty driver cache builds only the chosen laser's passes: 2.7 GB for the
  default laser, up to 8.6 GB when the World Eater is picked (one pass's compile takes the driver 0.1 to 6.5 GB:
  docs/round-2026-11-22/perf-client.md); give such a test `mem=12G`.
- **Every JVM has an explicit `-Xmx`:** the client test 4 GB, the server game tests 8 GB, the parity dump 3 GB, unit tests
  2 GB, Gradle 1 GB. Each also has `-XX:+ExitOnOutOfMemoryError`, a bounded metaspace and code cache, and `MaxDirectMemorySize`;
  the game runs dump their heap into `build/` on an OutOfMemoryError. The JVM gives up before the watchdog, which gives up
  before the kernel.
- **Small distances in tests:** the test world needs no range. Keep the render and simulation distances low, and Distant
  Horizons' range and CPU threads low.
- `gradle.properties` turns the Gradle daemon off: a daemon outlives its command and takes later builds' work outside the cap.
  If one is running from before, `./gradlew --stop` first.
- Every dump is bounded: the parity dumps (Rust and Java) stop at the strike's length plus 120 s, 3 million events waiting,
  4 GiB written (`parity.maxBytes`, `PARITY_MAX_BYTES`) or 15 minutes (`parity.maxSeconds`, `PARITY_MAX_SECONDS`), and are
  written to their file as they go, never held whole.
- Anything that uses the graphics card goes through the card's gate (`$ORBITAL_GATE`; `tools/nogate.sh` without one) too (one job at a time, and gamescope
  without its realtime capability); `tools/ctest.sh` does both.
- **No retries in a loop.** After a memory stop never run the job again without changing something; two memory stops in a row
  means stop and write up what you found. Never raise a cap to make a job pass.

# Headless strike tests

One command fires every ported laser with terrain on in a real Minecraft server world, with no graphics card, and writes a report:

```sh
cd java
./gradlew runGameTest --no-daemon          # all 25 lasers, one at a time (long: run one laser where you can)
./gradlew runGameTest -Plaser=payload      # one laser (its /orbital key: plasma, nuke, colossi, ...)
./gradlew runGameTest -Pdebugcmd=1         # also runs one `fill` before the strike and prints its result (a smoke check of commands)
tools/tests/run.sh                         # the same, then prints the report's summary table
tools/tests/check.sh [laser]               # the same, then judges the leftovers against tools/tests/leftovers.tsv (exit 1 on WORSE or NEW)
```

`tools/tests/leftovers.py` reads the report against the recorded baseline (`leftovers.tsv`: what each laser left over recorded runs;
`leftovers.py record REPORT...` writes it again, keeping its notes; `leftovers.py table BEFORE.md AFTER.md [...]` puts reports side by
side as a Markdown table: floating pieces and blocks, pieces of leaves only, falling blocks left, the worst tick, ticks over 50 ms and
what the strike's own sweep took; copy `build/tests/report.md` aside before the next run, which deletes it). Since 2026-12-04 a strike
sweeps what it leaves hanging over the columns it changed and puts down every falling block it threw that froze in a chunk that does not tick
(only its own since 2026-12-08: rc-fix server; `world/Leftovers`, `StrikeLand.landStuckThrows`: docs/round-2026-12-04-refactor/w2-tidy.md); the report says what the sweep took
("Taken away by the strike's sweep", its biggest pieces), where each falling block left hangs (its place, age and whether its chunk
ticks) and what lies under each floating piece. `-Porbital.leftovers=off` sweeps nothing, `-Porbital.throws.end=off` leaves
the frozen throws, `-Porbital.release.lightwait=off` lets a strike's land go without waiting for the light engine, and
`-Porbital.test.pit=1` fires each laser down the shaft of a Plasma fired first and judges only the world's floor (its bedrock
layer, which every strike test checks), the log and the strike's end (build/tests/report-pit.md; `-Porbital.edit.floor=off` lets the
strikes take the floor, as before 2026-12-08), `-Porbital.finish.batch=off` finishes each chunk per edit instead of once a tick (each the old way, for comparing;
`-Porbital.finish.check=on` checks every surface read against a fresh heightmap: docs/round-2026-12-04-refactor/w2-finish.md). `tools/compat/` runs the game tests and the client test beside
other mods (Sodium, Iris, DH, C2ME, Lithium...) and on the Vulkan backend, each with its jars pinned and checked (see the scripts' headers and
`docs/round-2026-12-04-audit/compat.md`).

The exit code is non-zero if any laser fails. The report is `build/tests/report.md` (laser by laser); the game's own output is long
(a progress bar line per second of game time), so read the report. Every run starts in a fresh world (`build/run/gameTest` is deleted first).
The Minecraft EULA is not needed: Fabric's game test server skips the check, and `build.gradle` leaves `eula = false`.

## How it works (`fabric/src/gametest/`)

- Fabric API's game tests via Loom's `fabricApi.configureTests` (source set `gametest`, mod `orbital-test`). `OrbitalGameTests` has one
  `@GameTest` per laser; a gate makes them run one at a time (so strikes never share a tick), in the order of `SPECS`.
- **The land.** `TestLand` + `FlatLevelSourceMixin`: where a test registers a rectangle, the world generator builds natural terrain
  instead of flat chunks (hills and a mountain, grass over dirt over stone over deepslate over bedrock, a pond with a sand shore, a lava
  pool, oak and spruce trees with non-persistent leaves, tall grass, flowers), so the game lights and heightmaps it as real land.
  The chunks are held by a ticket that makes them entity-ticking. Each laser has its own spot (x = 4000 * (order + 1)) and a land as
  big as what it is documented to destroy (Planet Killer 720 x 720 blocks).
- **The strike.** A mock server player (150 blocks from the target) is given the laser and fired with `Strike.start(..., terrain = true)`.
  The server sprints (`/tick sprint`) while it runs. Mid-strike the level is saved three times (entity and chunk writers).
- **Checks** (`StrikeRun`, `Analysis`): every WARN/ERROR line (a log4j appender), tick times (and the first strike tick's, the
  strike's start), strike commands that threw, force-loads released, strike gone and no edits waiting, falling blocks left, pieces
  hanging in the air (below), sky light one above the highest block of each column (must be 15; the same count before the strike is
  subtracted), every column's four heightmaps and sky-light source height against the blocks (what the block edits keep worked out:
  none may be wrong that was not before), and the crater's radius and depth, trees cleared, against `HOW-IT-WORKS.md`.
- **Pieces hanging in the air** are what stands over the ground's solid mass (unbroken from the bottom of the world) connected to
  nothing on it. Every block that is not air or a fluid connects (a stone on a flower or a snow layer stands on it), through the six
  faces, and for the Colossi through edges and corners too (its statues are built in steps). A piece reaching the edge of the land
  looked at, or a column not loaded, is not counted (what it hangs from is not known). Two kinds are counted apart and never fail:
  pieces of leaves only (block edits send no neighbour updates, so the leaves of a tree whose logs went stay up, as they are), and
  for the Earthquake pieces lying on lava (its crust rafts on its lava lake, by design). The rest are the laser's real leftovers,
  listed in the report.
- **Built things (the Earthquake).** Before it fires, `EqBuilt` puts a dozen small built things up on plates that move (a stair
  under a slab, a door on a step, fences with a lantern, a trapdoor, a rail, a pane, a bed, a lying log, a wall with a roof's edge,
  a chest with something in it, a sign with a word on it, each on a floor of planks); after the strike every block of each is looked
  for where its plate came to rest and compared with what stood before. The report's "Built things" section has the count and
  every block that changed; it never fails the test.
- A laser **fails** on: a failing log line (ERROR, "strike command failed", "Serialization errors", "Can't keep up", an exception), a
  command that threw, a tick over 1 s, force-loads not released, the strike or edits still on, falling blocks left, hanging pieces
  (the real ones), worse sky light than before, a heightmap or sky-light source not as the blocks say, a crater under half its
  documented radius or 40% of its depth, trees left under half the flatten radius. Numbers are written either way.
- **Beside the report**: `ticks-LASER.csv` (every strike tick's time) and `land-LASER.bin` (a hash of every column's blocks before
  and after the strike). `tools/land-diff.py A.bin B.bin` says how two runs' land differ, column by column, in rings round the
  target (copy a run's `build/tests` aside first: each run deletes it). `-Pjfr=NAME`: a Java Flight Recorder profile of the run,
  `build/NAME.jfr`.

**The Orrery's shot at land not loaded** (`LandFirstTests`, 2026-12-11, `docs/orrery-port/W1-land-first.md`): one run each, by id:
`./gradlew runGameTest -Pgametest=orbital-test:land_first_tests_run -Porbital.test.landfirst=fresh|loaded|half|disk [-Porbital.test.landfirst.how=hold|direct]
-Porbital.fire.wait=off [-Porbital.test.genms=N] [-Porbital.test.landfirst.at=6] [-Porbital.fire.land=off] [-Porbital.edit.late=off]` (about a minute each; without
`-Porbital.test.landfirst` it passes at once). It fires an Orrery at test land far from anything made, through FireHold (`hold`) or `Strike.start` (`direct`), with the
land in the state SCENE says (fresh: not generated; loaded; half: the western half loaded; disk: generated, saved and let go), every tick padded to a real one's 50 ms, and at the
strike's 6th second looks in the world for every cut the strike submitted (`BlockEdits.WATCH`: the runs that ask `keepLate`): how many are missing, and how many leave an island
with no face under it; a run meant to leave none (hold, or direct with the late edits on) fails if one is missing. It prints how long the shot held the strike back.

**Load-only land** (`ORBITAL_TEST_LAND=loadonly ./gradlew runGameTest -Plaser=NAME`): the test land is held loaded but not
simulated, as land far from any player is, instead of by a ticket that simulates all of it. Then only what the strike itself
simulates moves (`Strike`'s SIM_TICKET round its blasts and along each falling block's flight), and the checks (falling blocks
left, pieces hanging) say whether that was enough. Compare its land with a default run's (the Leftovers and Shape sections).

**The Earthquake stopped halfway** (`ORBITAL_TEST_EQSTOP=TICK ./gradlew runGameTest -Plaser=earthquake`): `/orbital stop` at that
strike tick (500: halfway through the land's edits). The report's "Built things" counts the chests' diamonds at their old and new
places together: more than were put in is a chest at both places. The strike's own checks fail on a stopped strike (the land is
half made by design); read the built things and the heightmaps.

**Force-loads and stopping** (`ForceloadTests`, 2026-12-04; each a run of its own, one test by its id):

```sh
./gradlew runGameTest -Pgametest=orbital-test:forceload_tests_run -Porbital.test.forceload=save                # 1
./gradlew runGameTest -Pgametest=orbital-test:forceload_tests_run -Porbital.test.forceload=load -Pkeepworld=1  # 2: the same world
./gradlew runGameTest -Pgametest=orbital-test:forceload_tests_run -Porbital.test.forceload=slow                # 3 (-Porbital.test.slowms=150)
```

1 puts in a player's own `/forceload` (over the Downfall's land and far off) and an old build's leftovers (a Downfall's
`forceload add` boxes as vanilla forced chunks, as every build before 2026-12-04 made them), fires a Downfall and a Planet Killer,
and 3 s in checks the force-loaded chunks are only those and the tickets the world would save (TicketStorage's own codec) none of
the strikes'; then saves and ends with both strikes on, so the server stops mid-strike. 2 opens that world again (`-Pkeepworld=1`
keeps `build/run/gameTest`): the old Downfall's force-loads let go as it loaded (`world/LegacyForceloads`), the player's kept,
no strike, ticket or edit left. 3 sleeps at the start of every tick (a server far behind), fires a Downfall and presses STOP at
strike tick 100 as the network delivers it: the strike must be gone within 2 ticks. It prints the mod's own tick time before the
stop (compare `-Porbital.tickload=off`) and how late the loader's queued handler came (`-Porbital.stop.early=off`: only that).
Without `-Porbital.test.forceload` the test passes at once, so the laser suite is unchanged.

**The light thread's crash** (`LightStressTests`, 2026-12-11, docs/light-crash.md; each a run of its own, `tools/tests/lightstress.sh LABEL MODE [gradle args]` keeps the
log and a summary under `build/lightstress/LABEL/`, wrapped in `flock build/java-build.lock` as every Gradle run):

```sh
tools/tests/lightstress.sh before race -Porbital.edit.propagate=vanilla -Porbital.lightguard=off   # the crash, in a fixed order, in seconds
tools/tests/lightstress.sh after race                                                              # the same order: the light thread lives, the light is 15 and 14
tools/tests/lightstress.sh s1 stress -Porbital.test.lightstress.rounds=1500 -Porbital.test.lightstress.seed=1   # random edits, chunk churn, the Orrery's wide mode, the oracle
tools/tests/lightstress.sh p1 plain -Porbital.test.lightstress.churn=all                           # the same blocks by the game's own setBlock
```

`race` holds the light thread inside a batch while two edits are made (the second puts a glowstone into an empty section high over the land) and lets it go;
with the game's own propagate task and no guard the light thread dies with the pilot's trace and the run ends (a crash of the light thread would otherwise hang the
game's save). `-Porbital.edit.propagate=vanilla` and `-Porbital.lightguard=off` are the two switches to compare with; both are test hooks.


**Many strikes at once** (`MultiStrikeTests`, 2026-12-04; the Rust had `stress::thousands_of_strikes`, the laser suite plays one strike
at a time). A small server's settings, the land far off and not loaded (generated as the strikes' force-loads ask for it):

```sh
J='-Xmx2G -XX:+UseG1GC -XX:ActiveProcessorCount=8'
./gradlew runGameTest -Pgametest=orbital-test:multi_strike_tests_run -Porbital.test.multi=heavy -Prealtime=1 -Pgclog=1 "-Pgamejvm=$J"
./gradlew runGameTest -Pgametest=orbital-test:multi_strike_tests_run -Porbital.test.multi=refire -Prealtime=1 "-Pgamejvm=$J"
```

`heavy` fires the Supervolcano, the Planet Killer, the Nuke (its firer 1,000 blocks off) and the Meteor Storm in one tick
(`-Porbital.test.multi.lasers=a,b,...` for others), each on its own far land, and plays them to their ends and every edit in; `refire`
plays a fixed sequence of fires and stops in their first seconds (stopped a tick after the fire, a player's own stop while another's
plays on, the same laser fired again in the tick it was stopped, all four at once stopped at 3 s); `all` plays both. It prints and
writes `build/tests/multi-MODE.md` (one RESULT line: the server tick's p50/p95/p99/max, full collections and their time, the heap's
peak after a collection, the peak of the chunks the strikes hold and of the level's loaded chunks; the leftovers: strikes, held
chunks, edits, force-loaded chunks against before, falling blocks, failed commands, failing log lines) and `ticks-multi-MODE.csv`
(each tick's time, chunks held and loaded, strikes, edits waiting). It fails on anything left on or held, a force-load changed, a
command that threw, a failing log line, or (refire) a strike's ticket still held two ticks after a stop that left nothing playing.
Without `-Porbital.test.multi` it passes at once. Compare `-Porbital.release.early=off` (the land held to the plans' own removes)
`-Porbital.workers.adaptive=off` / `-Porbital.workers.cap=0` (the worker pool held for 12 s after each strike / never) and
`-Porbital.load.paced=off` (every chunk of the strikes' land asked for within 12 ticks, as before; `-Porbital.load.inflight=N`
changes how many may load at once, default 1,024). The numbers move a lot from run to run (which chunk vanilla's CatSpawner happens
to ask for, the machine's load): run each side two or three times (docs/round-2026-12-04-audit/server.md).

## Test hooks in the main code

`Strike.failedCommands()` (a counter in the two places "strike command failed" is logged) and `BlockEdits.waiting()` (edits queued);
`Strike.heldChunks()`, `LegacyForceloads.RESULTS`, `StopLatch.arrived`/`handled` and `TickLoad`'s readings (ForceloadTests). `Strike.weightInUse()`/`weightOf()` and
`WorkerCap.held()`/`holds()`/`heldMs()` (MultiStrikeTests).
Nothing else in the mod is changed for the tests.

## Not run here

The client's look, frame time and memory are tested by the client strike test (below), not here. Leaves: the land's leaves are natural
ones (they can decay) but block edits do not send neighbour updates, so hanging leaves stay; they are counted apart (above).

# Client strike tests (the real game, offscreen)

One command starts the real Minecraft client and its integrated server on a generated world, fires a laser at a fixed target,
takes screenshots at set moments, records every frame's CPU and GPU time and every server tick's time, and fails on a crash or
an error in the log. Nobody needs to be at the keyboard, and no window opens on the desktop.

```sh
tools/ctest.sh payload                                         # screenshots at 4, 10 and 18 s
tools/ctest.sh plasma times=3,6 scene=occluders                # glass, stone, leaves and water in front of it, the hand too
tools/ctest.sh nuke skip=10 times=12,20                        # jump 10 s in (terrain off), as /orbital skip does
tools/ctest.sh payload mods=build/testmods-sodium              # with the jars in that folder (Sodium, Iris, Distant Horizons, spark)
tools/ctest.sh payload mods=build/testmods-iris pack=build/testpacks/ComplementaryReimagined_r5.10.zip   # an Iris shader pack on
tools/ctest.sh payload terrain=1 end=1                         # the land changed too, the strike played to its end
tools/ctest.sh payload hold=1 orbital.ctl=25599                # no strike: the game held for tools/mcctl.py (below)
tools/ctest.sh plasma items=1 name=item                       # no strike: the Orbital Override's pictures (ItemShots)
```

Everything lands in `build/ctest/NAME/` (NAME is the laser, or `name=`): `report.md` (the settings, the GPU and driver, the mods,
frame CPU and GPU time, the strike passes' own GPU time and the server's tick time as p50/p95/p99/max, the log's warnings, PASS or
FAIL), `frames.csv`, `ticks.csv`, the PNGs, the game's log, and `memory-stop.txt` if it was stopped for memory. The exit status is
0 only for PASS.

**Keys** (`ClientStrikeTest.java` has them all): `times` (seconds after the strike fires, by the strike's own clock as the client has
it, not by ticks counted: each screenshot waits ticks for its picture, and counted moments drifted behind the strike's, 0.45 s by the
sixth shot until 2026-11-24. The Fold's clock starts `FD_LEAD` = 4 s under 0, so its `times=54` is its own 50.0 s, the Rust preview's
`fold 50`. The report gives each moment's eye, `cx cy cz yaw pitch` as `tools/preview.py` takes them, and the clock it was asked for
at; the picture can be a tick after that), `skip`, `scene` (plain or occluders),
`dist` (150: the player's distance from the target), `aim` (30: how far over the target's ground they look), `terrain`, `end`,
`quality` (fast, full), `dhdepth`, `dhchunks` and `dhthreads` (Distant Horizons kept to 32 chunks and 2 threads), `height` (the
player's platform raised that many blocks, to see far land over the trees), `land` (the test land's reach round the target), `fly=1` (the player hovering in creative flight where they stand: the Unloading's void leaves a flying player alone),
`farground=ab` (each moment also taken without the ground the passes are handed past the render distance, `NAME-TTs-noground.png`; `orbital.farground=off` leaves it out of the whole run), `particles=minimal` (the game's own particles off, to tell them from the pass's drawing), `depth` (1, the default: a picture of the depth the
passes read at the last moment, `NAME-TTs-depth.png`: white near, black far, blue sky; `all` at every moment, which on OpenGL
works only with Distant Horizons merged: reading the game's own depth texture back breaks the next screenshot's copy; 0 none), `jfr=1` (a Java Flight Recorder profile of
the run, `recording.jfr`; read it with `jfr print` or `jfr summary`), `rd` (render distance, 12), `oit` (1: the game's improved transparency), `w`, `h`, `warmup`
(300: seconds at most to wait for the strike passes to be built before firing; the test picks the laser on the client as the wheel
would, so only its passes are built, as for a player), `settle` (seconds of real time after the land is
in), `glcache=fresh` (the driver's shader cache empty, as a player's first start), `orbital.KEY=V` (a mod switch, such as
`orbital.warmup.atOnce=2`, `orbital.warmup.all=true` for every laser's passes at the start, `orbital.warmup.dump=DIR` for the driver's
GLSL of each), `mem` (6G, the most it may be), `timeout` (1200 s).

**One pass's cold compile, outside the game:** `tools/glcompile/measure.sh DUMPDIR OUT.tsv NAME...` compiles each pass dumped with
`orbital.warmup.dump` in a process of its own with the NVIDIA driver's disk cache off (EGL, no window; through the card's gate and
`capped.sh`) and writes its time and memory (before, peak, after it is deleted, after malloc_trim). A few seconds a pass, against minutes
for a first-start client test; java/docs/round-2026-11-22/perf-client.md has every pass's.

**How it runs**, outermost first: the card's gate (`$ORBITAL_GATE`; `tools/nogate.sh` without one) (one job on the graphics card at a time across every session,
never beside a game, gamescope without its realtime capability); `tools/capped.sh` (memory cap, time limit, the freeze-and-kill
watchdog: see "Running anything heavy" above); `gamescope --backend headless` (the NVIDIA card, no window); Gradle's
`runClientGameTest` (Fabric's client game tests, `fabric-client-gametest-api-v1`, in a fresh game folder under
`build/run/clientGameTest`: never `~/.minecraft` or anyone's own game folder). Sound goes to OpenAL's null device and the volume is
0. It refuses to start while another Minecraft or Horizon game is running (180 s, then gives up).

**The world** is a flat world where `TestLand` builds hills, trees, a pond and a lava pool round the target at (0, 0); the player
stands `dist` blocks to -x on a levelled stone floor, looking at the target. The game test runs the client in lock step with the
test (a tick at a time): the frame and tick times are each frame's and tick's own, not a frame rate.

**What fails a run:** a crash, an ERROR line in the log, a WARN from the mod, the test stalling (a watchdog writes every thread's
stack to `stall-N.txt` after 60 s without progress), the memory watchdog, the time limit.

## Numbers for many lasers: tools/ctest-sweep.sh, ctest-table.py, jfr-server.py, hzbench.py

```sh
tools/ctest-sweep.sh sweep                          # every laser on the wheel, terrain on, to its end, rd 6, a JFR profile each
tools/ctest-sweep.sh after nuke rod -- orbital.landsim=off   # those two, with a mod switch
tools/ctest-table.py sweep                          # one table: frame GPU, pass GPU, frame CPU, server tick, ticks > 20 ms, memory
tools/jfr-server.py build/ctest/sweep-nuke          # where the server thread's time went (chunk simulation, the mod, edits...)
python3 tools/hzbench.py nuke                       # the Horizon version's numbers, as close to the client test's as it allows
```

`ctest-sweep.sh` runs each laser in one of the two shared slots for heavy Java jobs (`$ORBITAL_SLOT`, if set), once the
1-minute load average is under 12, and waits, however long, while a game is open (ctest.sh itself gives up after 180 s). Each run
writes the load average as its game starts and ends (`load.txt`): the server tick moves with other jobs on the CPU, so compare runs
taken close together. `ctest-table.py` adds the first five strike ticks (sum and longest: the strike's start) and the load, and with
`--window 11-15` the ticks over 20 ms in that stretch of the strike (the Nuke's wave). `hzbench.py` plays one strike on the fork's build (orbital-mod-api-13 by default) in a game folder of its
own, through the card gate and capped.sh: frame GPU/CPU from the game's own frame stats, the server ticks from `HORIZON_SPIKES=2`
(every tick over 2 ms logged; a percentile under 2 ms shows as "<2"), the mod's busiest tick (`/orbital perf on`), the cgroup's
peak memory. It is not lock-step: the game runs in real time at Horizon's own frame rate.

## A strike's first seconds: perf-driver.sh JFR=, tools/sweep/SpikesJfr.java

```sh
LASERS="earthquake nuke" JFR=20 tools/playtest.sh sp tools/sweep/perf-driver.sh from=COPY w=2560 h=1366 hz=120 vsync=off fps=120 port=N
java tools/sweep/SpikesJfr.java build/playtest/sp/nuke.jfr                # each frame over 25 ms in the strike's first 6.5 s, and what it was
java tools/sweep/SpikesJfr.java --over 40 --from -3 --to 6 FILE.jfr       # from 3 s before the strike (LOADING) on
java tools/sweep/SpikesJfr.java --timeline --from -0.5 --to 4 FILE.jfr    # every 0.25 s: longest frame, CPU of the worker pool, DH, server, render
java tools/sweep/SpikesJfr.java --threads --of Worker-Main FILE.jfr       # CPU by thread in the window, and what those threads ran
java tools/sweep/SpikesJfr.java --agg --mark GLState FILE.jfr             # the render thread's CPU in long frames against short ones, by part
```

`JFR=SECONDS` has perf-driver take a flight recording from each laser's pick (`tools/sweep/spikes.jfc`: method samples every 1 ms,
native ones every 2 ms, CPU-time samples every 2 ms of each thread's CPU, class loads, parks over 10 ms) into `$O/LASER.jfr`. The
port's own events are in it (`client/Prof`: nothing kept, and nothing but a check, while no recording runs): `orbital.Frame` (each
frame's length), `orbital.Mark` (a strike announced: time 0 for SpikesJfr), `orbital.Span` (`render`, `client.tick`, the strike
passes, `merge.dh`, the sounds handed to the engine, `prime:NAME` for a pipeline drawn ahead, `first:...` for a pipeline's first real
draw). The JFR file is written when its time is up, so give it the pick-to-fire wait plus the seconds wanted. Its native samples take
one thread a period, so a frame's few samples are only a hint; the spans and the CPU-time samples are the better guide. The driver's
PERF windows start only once it sees the strike begin, so a frame that stalls the strike's first moment can fall before its first
window: the recording's frames have it.

## A strike's long server ticks: tools/sweep/TickJfr.java

```sh
LASERS="plasma downfall" JFR=60 JFR_ONLY=downfall ENTS=1 tools/playtest.sh dt tools/sweep/perf-driver.sh from=COPY ... jvm="-XX:FlightRecorderOptions:stackdepth=256"
java tools/sweep/TickJfr.java build/playtest/dt/downfall.jfr              # the server thread in the ticks over 50 ms, by part and method
java tools/sweep/TickJfr.java --ticks --over 80 --from 30 --to 45 FILE    # and each long tick with its biggest parts
java tools/sweep/TickJfr.java --under FallingBlockEntity.tick FILE        # what a method's samples went into, and who called it
```

The server's ticks are in the recording as `orbital.Tick` events (`world/TickJfr`, TickClock's whole tick), so TickJfr can sort the
server thread's samples into the long ticks, the other ticks and the time between ticks (the chunk tasks it runs while it waits).
Give the game a deeper stack (`stackdepth=256`): the server's stacks run past JFR's default 64 frames and would be cut from the root.
`JFR_ONLY="a b"` records only those lasers; `ENTS=1` adds an `ENTS` line each window (`mcctl entities`: the server's entities, the
falling blocks and items among them, and the most in any one 16-block section, with their types).

## Driving the game: tools/mcctl.py

The Rust mod has `horizon-ctl`; the Java port has a control channel in the client (`client/OrbitalCtl.java`), OFF unless the game
is started with `-Dorbital.ctl=PORT`, listening on 127.0.0.1 only. `tools/ctest.sh LASER hold=1 orbital.ctl=25599` starts the
game offscreen, builds the scene and holds it in real time until `tools/mcctl.py quit` (or `holdfor`, 600 s):

```sh
tools/mcctl.py state                         # place, view, dimension, the strikes on and their clocks, the frame rate
tools/mcctl.py command "orbital nuke"        # load a laser
tools/mcctl.py command "orbital skip 20"     # the next strike starts 20 s in (terrain off)
tools/mcctl.py command "orbital fire"        # fire the loaded laser at what the player looks at (as the Orbital Override does)
tools/mcctl.py wait-strike 24                # wait until the strike's clock passes 24 s
tools/mcctl.py screenshot /tmp/x.png         # the finished frame, effects and hand included
tools/mcctl.py look 90 -10                   # turn the view; hud off|on hides the HUD
tools/mcctl.py wheel                         # the laser wheel opened; wheel close
tools/mcctl.py wheel point rod               # turned to the Rod's class and pointing at its blade (its rows, its plate)
tools/mcctl.py wheel click nuke              # a click on the Nuke's blade: it is loaded, the wheel leaves
tools/mcctl.py wheel class STORMS            # the class turned; wheel settings opens the settings page, wheel back shuts it
tools/mcctl.py wheel state                   # what the wheel is doing and the settings it shows; `wheel hits` its click regions,
                                             # `wheel where TARGET` one's middle in GUI pixels (a laser's blade, or SheetQuality[q=0]...)
tools/mcctl.py mouse 640 360                 # real input, through the game's own mouse and keyboard handlers: the cursor to GUI
                                             # pixels; `press left|right`, `scroll -1`, `key r|escape|enter|left|right|backspace`, `type 123`
tools/mcctl.py use on                        # hold the use button (the Orbital Override: its charge ring and countdown, then it fires); use off
tools/mcctl.py frames 2                      # the last 2 seconds' frames: count, mean, median, p95, longest (ms)
tools/mcctl.py ticks                         # the integrated server's last 100 ticks: median, p99, longest (ms)
tools/mcctl.py chunks [R]                    # the (2R+1) square round the player: loaded on the server and the client, what the game holds of
                                             # the rest (its status and ticket level, the throttle's chunks in execution, `pipe`), the pool
tools/mcctl.py tune workers N                # the worker pool held to N threads in a strike (0 never, -1 as the switches say)
tools/mcctl.py tune playerwidth N            # how many of the players' chunks the game loads through at once while a strike is on (4: its own)
tools/mcctl.py spans on                      # the card's time over the strike passes and Distant Horizons' drawing; `spans` reads them
tools/mcctl.py gpu on                        # the card's time over each whole frame and its strike passes (device timestamps);
                                             # `gpu 2` the last 2 seconds': count, mean, median, p95, longest
tools/mcctl.py aim                           # where `orbital fire` would strike now: the point, its distance, the eye's height over it
tools/mcctl.py dhwarp off                    # Distant Horizons' far land still under a world warp (on, off, all; reach, cull, plain, backs)
tools/mcctl.py farland always                # the port's own far land: on|off|auto|always|show|hide|merge on|off|fog on|off; no argument: its state
                                             # (mode, the field's middle, hole and render distance, how far off the player is, asks and fields so far, card and CPU ms)
                                             # (tools/sweep/farland-always-driver.sh plays ALWAYS with no strike: joins, teleports, a walk, the wheel's row, a refusal)
tools/mcctl.py quit                          # end the held game
```

Read frame times only from a game whose frame rate is not limited: `tools/playtest.sh ... hz=500 vsync=off` turns the vsync, the
frame limit and the game's idle limit (`inactivityFpsLimit:"afk"`: 30 frames a second after a minute with no input, which every
unattended run hits) off. `mc.getFps()` and `state`'s frame rate are capped numbers.

`/orbital fire` (new) and `/orbital skip SECONDS` (the port's equivalent of the Rust mod's) work in any game, not only this one.
`use on` pressed while the loaded laser's effects are still being built only clicks, as for a player (LOADING over the hotbar):
let go (`use off`) and press again once `state` says `built LASER`, or fire with `/orbital fire`, which waits for them.
In single player `command` runs on the integrated server as the player with an owner's rights (the client test's world has no
cheats, so the client's own command was refused there without a word).

## A real world, played as a player plays it: tools/playtest.sh, tools/sounds/heard.py

The client test fires from 150 blocks at its own test land, with every pass already built, on the bare game. A player picks a laser
and fires straight away, from hundreds of blocks off, in a real world, with Sodium, Iris and Distant Horizons: the first play
(2026-11-28) found three faults the client test could not show (a strike running ahead of its passes' build, the Fold's held land
let go early under Sodium, sounds thought missing). `tools/playtest.sh` starts a game folder's own world offscreen and drives it:

```sh
tools/playtest.sh fold build/fold.drive from=COPY rd=16 glcache=fresh sound=wav opts="-Dorbital.sounds.log=true"
tools/sounds/heard.py build/playtest/fold/logs/latest.log build/playtest/fold/sound.wav --laser fold --expect tools/parity/rust-fold-near.txt.gz
```

- `loader=neoforge` plays the NeoForge build (`./gradlew :neoforge:runNeoClient`, its game folder `neoforge/run`): `from=` a
  NeoForge game folder, its mods folder holding NeoForge jars (docs/round-2026-12-02-neoforge/neoforge.md says how the ones used were
  made). A NeoForge loading warning (an old mod's metadata) stops at a screen first: `tools/mcctl.py mouse X Y` then `press` clicks
  through it.
- `from=COPY` copies a game folder (its `mods`, `options.txt`, `config`, `saves`) over this checkout's `run/` first: a copy you made of
  a player's folder, never the folder itself. Every run starts from the same copy, which matters: a strike changes the land for good,
  and a Fold fired at land already folded changes nothing (no section is built again, so nothing is held: a run that proves nothing).
- The driver is a few lines of bash sourced once the world is up (`tools/playtest-lib.sh`): `say look -90 9`,
  `say command "orbital terrain on"`, `fire fold 59.5 30 48` (picks the Fold and fires at once, as a player does; pictures at
  its clocks 30 and 48 s; stops it at 59.5). `fire` waits for the strike to start, however long its effects take to build.
- `glcache=fresh`: the driver's shader cache and the mod's program cache (`-Dorbital.warmup.cache`, kept beside the driver's in the
  test's own folder) empty, as on a player's first start (the passes then take the driver seconds each, in the mod's builder process).
  `tools/ctest.sh` keeps the program cache beside the driver's too. Without either, a game writes `.orbital/programs` into its folder.
- `hz=500 vsync=off`: the frame times are the game's own (above). `tools/sweep/firstuse-driver.sh` picks each laser in turn and logs
  when its effects are built, the longest frame meanwhile, and the game's and the builder's most memory.
- `sound=wav`: OpenAL Soft writes what it mixes to `sound.wav` instead of a sound card; with `-Dorbital.sounds.log=true` the log has
  a line for every strike sound handed to the game's sound engine (`[sound] EVENT volume V pitch P at strike clock T s: started`,
  or `sent from X Y Z, D blocks off` for one played at a point), and `heard.py` looks for each one's file in the recording where
  the strike's clock puts it, at its pitch: loudness 1.00 is the file at full volume, and a sound at a point is expected at what
  the game's fade leaves of it at that distance. That is what reached the player's ears, not what was sent. A sound under 0.12 of
  full is `quiet`: too faint to tell. (The game's own debug log does not say which sounds played: its sound lines are filtered out.)
  The options' sound volume must be up in the copied folder, and one strike of a laser at a time (two of the same laser share the
  log's clock).
- What to read in the log: `the X shader drew its first frame (... clock T s)` (T is the strike's start clock when the strike
  waited for its build: 0.0-0.1 s, the Fold's -4.0 to -3.9); `X fired after waiting N s for its effects`; `X's effects built N s
  after it was picked (the longest frame meanwhile M ms)`; `[warp] the terrain hold let go: at most N MiB waited (Sodium built ...)`
  against `the terrain hold ended: ...` (ended is the fault: the hold gave up before the strike let it go).

## Designing a look

The Java passes are generated from the same WGSL as the Rust mod's (`tools/build_shader.py` reads `mod/shaders/*.wgsl` from a
checkout of `main`). So a look is still designed offscreen with the Rust side's `tools/preview.py` (seconds a moment, no game),
then regenerated here and checked in the Java game with `tools/ctest.sh`.
