# Build and test

How to build the port, start it, and check a change before calling it done. [TESTING.md](TESTING.md) has the test tools in
full; this page is the short way through.

## What you need

- A **JDK 25** (Gradle runs on it, and the mod is compiled for it). Nothing else to build: the Gradle wrapper fetches Gradle, and
  Gradle fetches Minecraft 26.3, Fabric Loader, Fabric API, NeoForge and the libraries the first time (online once; after that
  `--offline` works).
- For the tools: **Python 3** (the test drivers, the parity check, the shader build), and **Rust** only to regenerate the
  shaders ([../tools/README.md](../tools/README.md)).

## Build

From `java/` (on Windows `gradlew.bat` for `./gradlew`; on the owner's machine every Gradle run goes through
`tools/capped.sh`: TESTING.md, "Running anything heavy"):

```sh
./gradlew build             # both jars, the unit tests and the checks
./gradlew :fabric:build     # the Fabric jar only: build/libs/orbital-laser-0.1.0.jar
./gradlew :neoforge:build   # the NeoForge jar only: neoforge/build/libs/orbital-laser-neoforge-0.1.0.jar
./gradlew test              # the unit tests (common/), no game needed
```

`build` fails if `common/` names a loader's API (`checkNoLoader`): a loader's call goes through `dev.orbital.platform`
(AGENTS.md, "Loaders"). The version is `version` in `gradle.properties`.

## Start the game

```sh
./gradlew runClient                 # Fabric, game folder run/
./gradlew runServer                 # Fabric's dedicated server, in run/ too (accept the EULA in run/eula.txt first)
./gradlew :neoforge:runNeoClient    # NeoForge, game folder neoforge/run
./gradlew :neoforge:runNeoServer    # NeoForge's dedicated server, neoforge/run-server
```

Then in a new Creative world with cheats on: `/orbital give`, R for the wheel, hold right-click with the Orbital Override to fire.
`/orbital terrain on|off` turns terrain damage on and off (it starts on), `/orbital skip SECONDS` (terrain off only) starts the
next strike that far in, and `/orbital stop` ends every strike.

## Test without anyone at the keyboard

| What | Command | Checks |
|---|---|---|
| Unit tests | `./gradlew test` | the plans' arithmetic, the wheel against the Rust's own output, the edit engine's pieces |
| Plan parity | `python3 tools/parity/compare.py LASER --java` | every event of the Java plan against the Rust's dumps ([../PARITY.md](../PARITY.md)) |
| Server game test | `./gradlew runGameTest -Plaser=LASER` | the strike on a headless server: the land it leaves, the ticks, what is left behind |
| Client test | `tools/ctest.sh LASER` | the real client offscreen: screenshots at set moments, frame and tick times, memory, the log |
| Play test | `tools/playtest.sh NAME DRIVER from=FOLDER` | a copy of a real game folder played as a player plays it, sound recorded |

The client and play tests use the graphics card and refuse to start beside another Minecraft or Horizon game. All of them are
described in TESTING.md.

## Before a change is done

1. `./gradlew build` passes.
2. For a plan you touched, `tools/parity/compare.py LASER --java` still says PARITY, or PARITY.md says why not.
3. In a throwaway world, one strike of each laser you touched with terrain off, then one with it on. The chat stays empty, and the
   land ends as the Horizon version's does.
4. Again with an Iris shader pack on, walking with view bobbing on during the strike: the effects stay fixed to the land.
5. `/orbital stop` during a strike ends the picture, the sounds and the smoke at once.
6. `logs/latest.log` has no ERROR, and no WARN from the mod. A strike that looked right but logged one failed.
7. [../PARITY.md](../PARITY.md) and [PARITY-CHECKLIST.md](PARITY-CHECKLIST.md) say what changed.
