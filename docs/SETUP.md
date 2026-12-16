# Setting up Orbital Laser

The [Horizon README](../HORIZON.md) has the short version. This page has every step and option for both versions.

**Contents:** [Two ways to play](#two-ways-to-play) · [Native version](#native-version-regular-horizon) ·
[Fork version](#fork-version) · [Set it up with an AI agent](#set-it-up-with-an-ai-agent)

## Two ways to play

> [!NOTE]
> **The native version is off for now.** Horizon's launcher moved to a new mod format on 18 November 2026 and no
> longer installs `.hnmod` mods, so Orbital Laser isn't on its Mods page any more. The native steps below are for
> Horizon builds from before the change, with `orbital-laser-native-v0.5.17.hnmod` from the
> [0.5.17 release](https://github.com/Stink-O/orbital-laser/releases/tag/v0.5.17). Otherwise play the
> [fork version](#fork-version).

The [native version](#native-version-regular-horizon) runs on regular Horizon: install it from
the launcher's Mods page and the launcher compiles it into the game. The [fork version](#fork-version) is a WebAssembly mod for the Orbital Laser build of
Horizon ([Stink-O/horizon](https://github.com/Stink-O/horizon/tree/mod-api-input-ui-render-world), release
`orbital-mod-api-14` or newer), with a ready-built Linux download on its
[releases](https://github.com/Stink-O/horizon/releases). Either way you need your own copy of Minecraft Java
Edition 26.3: nothing from Minecraft is in this repository or the downloads.

**Not in the native version yet: the Fold and the Earthquake.** They aren't playable in the native file,
`orbital-laser-native-v0.5.17.hnmod` (what the launcher's Mods page installs): they show greyed out in the wheel, saying
"On the fork now, native soon". To play them now, use the fork version, `orbital-laser-v0.5.20.zip`, on the Orbital Laser
build of Horizon ([Fork version](#fork-version)). Every other laser plays on both.

**The native version is built on a Horizon with the fixes I sent upstream:** the sound stopping during a heavy strike
(#15875), frames hanging on NVIDIA cards on Linux (#13885) and the Supervolcano's slowdown (#15878). New lasers
still come to the fork first.

## Native version (regular Horizon)

> [!NOTE]
> **The native version is off for now.** Horizon's launcher moved to a new mod format on 18 November 2026 and no
> longer installs `.hnmod` mods, so Orbital Laser isn't on its Mods page any more. The native steps below are for
> Horizon builds from before the change, with `orbital-laser-native-v0.5.17.hnmod` from the
> [0.5.17 release](https://github.com/Stink-O/orbital-laser/releases/tag/v0.5.17). Otherwise play the
> [fork version](#fork-version).

**You need:** the Horizon launcher (0.2.37 or newer) with an instance set up from your own
Minecraft Java Edition 26.3, and on Linux a C compiler, `pkg-config` and the ALSA and libudev development files (the
launcher tells you the command if any are missing). Windows needs nothing extra. On a Mac with Apple Silicon run
`xcode-select --install` first; Intel Macs can't build native mods.

1. **Close the game.**
2. In the launcher, open the **Mods** page, search **orbital** and press **Install** on Orbital Laser.
3. On the **Native build** row, pick **Release build**.
4. Press **Build** and choose **I trust these mods: build**. The first build takes 20 to 30 minutes; later ones are
   quicker.
5. Press **Play**, open a creative world and type **`/orbital give`**.
6. Hold the Designator and press **R** to pick a laser, then hold right-click on a target to fire. Type
   **`/orbital terrain off`** first if you don't want the land wrecked.

**Not in this version yet:** the Fold and the Earthquake show greyed out in the native wheel. They're in the [fork version](#fork-version) for
now.

**To update:** when the **Mods** page offers a newer Orbital Laser, install it, then **Build** again (step 4).

**To install the file by hand** (for a version that isn't on the Mods page yet):

1. Download **`orbital-laser-native-v0.5.17.hnmod`** from the [0.5.17 release](https://github.com/Stink-O/orbital-laser/releases/tag/v0.5.17).
2. On the **Instances** page, press **Open folder** on your instance. (A new instance's folder is in
   `instances/<its name>` inside Horizon's data folder, not in the data folder itself.)
3. Put the file in its **`horizon-native-mods`** folder, keeping its name. Make the folder if it isn't there yet: it
   only appears once a native mod has been installed. Keep only one Orbital Laser file there: take out an older
   `orbital.hnmod` or `orbital-laser-native-v….hnmod` first.
4. On the **Mods** page, check Orbital Laser is on, then carry on from step 3 above.

> [!CAUTION]
> A native mod isn't sandboxed: its code is built into the game and runs with full access to your computer, so only
> build it if you trust it. It's played and tested on Linux; on Windows and Apple Silicon it builds but hasn't been
> played yet. The [install guide](https://github.com/Stink-O/orbital-laser/releases/download/v0.5.17/INSTALL.md) has the
> known issues and how to remove it.

## Fork version

You need your own Minecraft Java Edition 26.3, played once from your launcher, and Python 3. The ready-made build of
the game is for Linux x86-64.

### The quick way: `./play.sh`

1. Download `orbital-laser-v0.5.20.zip` from the
   [latest release](https://github.com/Stink-O/orbital-laser/releases/tag/v0.5.20) and unzip it.
2. In a terminal, from that folder, run:

   ```sh
   ./play.sh
   ```

3. In the game, type `/orbital give` for the Designator.

The first time, `play.sh` finds that things are missing and hands over to `orbital-setup.py`, beside it in the zip.
That does four steps, says each in a line, and skips any that is already done, so it's safe to run again:

1. **The game.** It looks for the Orbital Laser build of Horizon in `~/horizon-orbital` (or `$HORIZON_ORBITAL`). If
   there is none, or it's older than the release `orbital-mod-api-14`, it offers to download
   `horizon-orbital-linux-x86_64.tar.gz` from [Stink-O/horizon releases](https://github.com/Stink-O/horizon/releases)
   (about 25 MB): it says what the file is, where from and where to, asks, checks the file's SHA-256 and unpacks it to
   `~/horizon-orbital`. Prepared resources already in that folder are kept.
2. **Resources.** Horizon holds nothing of Minecraft's: the game's blocks, textures and sounds are read from your own
   copy and written, once, into the build's folder (`~/horizon-orbital/.local`). The setup runs the build's
   `horizon-prepare` for that, which takes a minute or two, then copies the sounds. Nothing is downloaded for it. If
   resources are already prepared on this computer (an earlier `~/horizon-orbital`, or another Horizon), it uses
   those where they are. To prepare them it finds:
   - **your Minecraft 26.3**, in the official launcher's folder (`~/.minecraft`, or the Flatpak's), Prism Launcher's or
     MultiMC's. Somewhere else: `--minecraft-dir PATH`.
   - **the Minecraft 26.3 server jar**, in your Downloads folder or the folder you run it from. A launcher doesn't
     download this one: it is Minecraft's own free server download, and Horizon reads the game's rules out of it. The
     setup knows the right file by its checksum, whatever its name. If there is none it stops and prints the jar's
     address, which it reads from your own Minecraft's `versions/26.3/26.3.json`: download it yourself and run
     `./play.sh` again. It never downloads Minecraft.
   - **Java 25** (a JDK), which `horizon-prepare` finds by itself: `JAVA_HOME`, the `PATH`, or the Java your Minecraft
     launcher brought with 26.3. If there is none it says so, with the package to install on your system.

   Mojang republishes Minecraft's small version file now and then, with the game itself unchanged. A build made
   before that doesn't know the new file. If yours names the same game files the build expects, the setup adds it to
   the build's list (`research-lock.json`, the old one kept as `research-lock.json.orig`) and says so: every file is
   still checked one by one.
3. **The mod.** It copies the mod into Horizon's game folder (`~/.local/share/horizon/horizon-mods/orbital`, or
   `$HORIZON_HOME`) and switches it on, or updates it if this folder holds another version. It won't while the game is
   running on that folder.
4. **Play.** It starts the game on a creative test world called OrbitalTest. The build would tell Horizon's own
   server once a minute that someone is playing; `play.sh` and the setup start it with that switched off
   (`HORIZON_TELEMETRY_URL=off`; set the variable yourself to change it).

From then on `./play.sh` just starts the game, and `./play.sh MyWorld` starts one of your worlds (back it up first).
It runs on your normal game folder, so your worlds, settings and mods are all there. Always start the game this way:
Horizon's own launcher, or a stock `horizon-client`, can't run the mod. For a new version of the mod, unzip it and run
its `./play.sh`.

You can also run the setup by itself:

```sh
python3 orbital-setup.py --check      # say what is there and what is missing; change nothing
python3 orbital-setup.py --no-play    # set up, don't start the game
python3 orbital-setup.py --yes        # don't ask before downloading
python3 orbital-setup.py --desktop    # also add Orbital Laser to the applications menu
python3 orbital-setup.py --archive horizon-orbital-linux-x86_64.tar.gz    # unpack a build you downloaded yourself
```

`python3 orbital-setup.py --help` lists the rest. Started without a terminal (double-clicked, or from the menu entry),
`play.sh` can't ask anything, so it only says what is missing, in a dialog and in `play-error.txt` beside it.

**On Windows**, try the test build: download `orbital-laser-windows-test.zip` from the
[latest release](https://github.com/Stink-O/orbital-laser/releases/tag/v0.5.20) and follow its `README-WINDOWS.txt`. The
game and the mod are both in it. It has only been run under Wine, never on real Windows, so please report how it goes.

**On macOS**, or to build Windows yourself, build the game from source (step 1 below), then
`python3 orbital-setup.py --build FOLDER`, with the folder that holds your `horizon-client` and `horizon-ctl`, does
the other steps. That hasn't been tried on macOS or Windows.

### By hand

The same four steps, if you'd rather do them yourself or the setup can't.

1. **Get the Orbital Laser build of Horizon.** The mod needs the release `orbital-mod-api-14` or newer (an older
   one, such as `orbital-mod-api-13`, won't start it). Download `horizon-orbital-linux-x86_64.tar.gz` from
   [Stink-O/horizon releases](https://github.com/Stink-O/horizon/releases) and unpack it to `~/horizon-orbital`.

   Elsewhere than Linux x86-64, build it from source instead: branch `mod-api-input-ui-render-world` of
   [Stink-O/horizon](https://github.com/Stink-O/horizon/tree/mod-api-input-ui-render-world), with the mod runtime
   switched on:

   ```sh
   cargo build --release -p horizon-client --features mods
   ```

   Without `--features mods` the mod only half-loads: its items are there, but `/orbital` is an unknown command, and
   the game's log says `1 mod(s) not started: this build has no mod runtime (build with --features mods)`.

2. **Prepare Horizon's resources**, once, from your own Minecraft 26.3. Horizon holds nothing of Minecraft's: its
   `horizon-prepare` reads the game's files from your own copy, checks each against its checksum and writes what the
   game needs into `~/horizon-orbital/.local`. It downloads nothing. It needs three things:

   - **Minecraft Java Edition 26.3, played once** from your launcher (the official one, Prism Launcher, MultiMC), so
     the launcher has downloaded the game and its sounds.
   - **The Minecraft 26.3 server jar.** A launcher doesn't download it. It is Minecraft's own free server download,
     and its address is in your launcher's game folder: the `url` under `downloads`, `server` in
     `versions/26.3/26.3.json` (`~/.minecraft/versions/26.3/26.3.json` for the official launcher). This prints it:

     ```sh
     python3 -c "import json,os; print(json.load(open(os.path.expanduser('~/.minecraft/versions/26.3/26.3.json')))['downloads']['server']['url'])"
     ```

     Download that `server.jar` yourself. `horizon-prepare` refuses a file that isn't the 26.3 one.
   - **Java 25, a JDK** (one with `javac`, not only `java`). `horizon-prepare` looks in `JAVA_HOME`, then on the
     `PATH`, then for the Java the official launcher brought with Minecraft 26.3 (in its `runtime` folder), which
     does. If you have none: `sudo dnf install java-25-openjdk-devel` on Fedora, `sudo apt install openjdk-25-jdk` on
     Debian or Ubuntu, or any other Java 25 JDK, such as Eclipse Temurin 25.

   Then:

   ```sh
   cd ~/horizon-orbital
   ./horizon-prepare --prepare --server-jar PATH/TO/server.jar
   ./horizon-prepare sounds
   ```

   The first takes a minute or two. The second copies the game's sounds (about 380 MB) from your launcher; without
   it the game is silent. Add `--minecraft-dir PATH` to both if your launcher keeps the game somewhere other than
   `~/.minecraft` (the official launcher's Flatpak: `~/.var/app/com.mojang.Minecraft/.minecraft`). The download from
   `orbital-mod-api-14` on has what `horizon-prepare` needs beside it (`research-lock.json` and the folder `mods`);
   an older one doesn't.

   If resources are already prepared on this computer, skip that and point `HORIZON_RESOURCES` at them (a folder
   `.local/horizon-client/26.3`).

3. **Install the mod.** Download `orbital-laser-v0.5.20.zip` from the
   [latest release](https://github.com/Stink-O/orbital-laser/releases/tag/v0.5.20), unzip it, and with the game closed run:

   ```sh
   python3 install.py
   ```

   It copies the mod into Horizon's game folder (`~/.local/share/horizon/horizon-mods/orbital`, or `$HORIZON_HOME`) and
   switches it on. If 0.1's shader pack and sound pack are installed, it takes them out.

4. **Play.** From the same folder, in a terminal:

   ```sh
   ./play.sh                 # a creative test world called OrbitalTest
   ./play.sh MyWorld         # or one of yours (back it up first)
   ```

   `ORBITAL_NO_SETUP=1 ./play.sh` never hands over to the setup: if something is missing it only says what (started
   without a terminal, it also writes that to `play-error.txt` beside it).

5. **In the game,** type `/orbital give` for the Designator.

## Set it up with an AI agent

If you use a coding agent (Claude Code, Codex, Cursor and the like), it can do the whole setup on your computer: paste
it the message in the [Horizon README](../HORIZON.md#set-it-up-with-an-ai-agent).

