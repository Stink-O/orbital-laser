#!/bin/bash
# playtest.sh NAME DRIVER [key=value ...]   A real world played offscreen with real mods, as a player plays it: the client test
# (ctest.sh) fires from 150 blocks at a test land with every pass built; this starts a game folder's own world (its mods folder,
# options and config as they are), runs DRIVER against it through tools/mcctl.py, and can record what the game's sound engine
# puts out. Through the card's gate, a shared slot and capped.sh, as every game run. Never beside another Minecraft.
#
# DRIVER is a bash script, sourced once the world is up, with these to call (tools/playtest-lib.sh):
#   say ARGS...                 one mcctl.py request, echoed with the time (say look -90 9; say command "orbital terrain on")
#   fire LASER END T...         picks LASER and fires it straight away at what the player looks at, waits for the strike to start
#                               (it waits for its effects to be built), takes NAME/LASER-T.png at each strike clock T, and at
#                               clock END runs /orbital stop
#   $O                          the run's folder (build/playtest/NAME); $m the mcctl.py command
# Keys: from=DIR (a game folder copied over this checkout's run/ first, so every run starts from the same world: a strike
# changes the land for good, and a second Fold on folded land changes nothing; never run anyone's own folder, copy it),
# world=NAME (default "New World"), rd=N (the render distance, written to run/options.txt), glcache=fresh|keep (fresh: the driver's shader cache empty, as a first start),
# sound=wav|null (wav: OpenAL Soft writes what it mixes to NAME/sound.wav, for tools/sounds/heard.py; the game's volume must be
# up in options.txt), opts="-Dorbital.x=y ..." (mod switches), settle=SECONDS (after the world is up, default 30), mem=16G,
# timeout=660, clouds=off (none drawn: for comparing pictures), jvm="-Xmx8G ..." (more JVM flags for the game, after build.gradle's: -Pclientjvm), gclog=1 (the collector's pauses and
# every safepoint to NAME/gc.log), w=1280, h=720, port=N (default one of its own, from its process id: never
# another run's),  hz=60 (the offscreen output's refresh rate), vsync=off (the game's vsync off and
# its frame limit at fps=N (default 260, "unlimited"), written to run/options.txt: with hz=500 the frame times are the game's own,
# not the output's; hz=120 vsync=off fps=120 caps the game as a player's 120 Hz screen does, without vsync's rounding of frame times).
# win=WxH: the game's window that size inside the w x h output (then `mcctl window W H` resizes it, as a player maximising does).
# soft=N: Mesa's llvmpipe (N threads) in Xvfb, no card (slow; for reproducing faults off the card).
# loader=neoforge: the NeoForge build (./gradlew :neoforge:runNeoClient, its game folder neoforge/run; from= a NeoForge game folder,
# its mods folder holding NeoForge jars); default fabric.
# w and h are the game window's size too (--width/--height): without them the game drew at its default 854x480 inside a
# 2560x1366 gamescope, and frame times at that size are not a player's. Check a screenshot's size (perf-driver.sh prints it).
# Out: build/playtest/NAME/ with game.out, drive.log, logs/ (the game's own, latest.log and debug.log), sound.wav, the PNGs.
set -u
name="${1:?playtest.sh NAME DRIVER [key=value ...]}"; driver="${2:?the driver script}"; shift 2
J="$(cd "$(dirname "$0")/.." && pwd)"
run="$J/run"; loader=fabric; from=""; world="New World"; rd=""; glcache=keep; sound=null; opts=""; settle=30; mem=16G; tmo=660; w=1280; h=720; port=$((25700 + $$ % 800)); hz=60; vsync=""; fps=260; jvm=""; gclog=""; clouds=""; soft=""; win=""
for kv in "$@"; do
  k="${kv%%=*}"; v="${kv#*=}"
  case "$k" in
    from) from="$(cd "$v" && pwd)";; world) world="$v";; rd) rd="$v";; glcache) glcache="$v";; sound) sound="$v";; opts) opts="$v";;
    settle) settle="$v";; mem) mem="$v";; timeout) tmo="$v";; w) w="$v";; h) h="$v";; port) port="$v";;
    hz) hz="$v";; vsync) vsync="$v";; fps) fps="$v";; jvm) jvm="$v";; gclog) gclog="$v";; clouds) clouds="$v";;
    loader) loader="$v";;
    soft) soft="$v";;
    win) win="$v";;
    *) echo "playtest: unknown key $k" >&2; exit 2;;
  esac
done
[ -f "$driver" ] || { echo "playtest: no driver $driver" >&2; exit 2; }
task=runClient
case "$loader" in
  fabric) ;;
  neoforge) run="$J/neoforge/run"; task=:neoforge:runNeoClient;;
  *) echo "playtest: loader is fabric or neoforge" >&2; exit 2;;
esac
driver="$(cd "$(dirname "$driver")" && pwd)/$(basename "$driver")"
if [ -n "$from" ]; then
  [ "$from" != "$run" ] || { echo "playtest: from= is run/ itself" >&2; exit 2; }
  mkdir -p "$run"; rsync -a --delete --exclude logs --exclude crash-reports "$from/" "$run/"
fi
[ -f "$run/options.txt" ] || { echo "playtest: no game folder at $run (from=DIR copies one there)" >&2; exit 2; }
O="$J/build/playtest/$name"; rm -rf "$O"; mkdir -p "$O"
gl="$J/build/playtest/glcache"; [ "$glcache" = fresh ] && rm -rf "$gl"; mkdir -p "$gl"
[ -n "$rd" ] && sed -i "s/^renderDistance:.*/renderDistance:$rd/" "$run/options.txt"
# (and the game's own limit of 30 frames a second once nobody has touched the keyboard for a minute, which is every unattended run:
# with it on, any strike measured more than a minute in "ran at 30")
# (clouds=off: the clouds left out, for comparing pictures taken seconds apart: they drift by the clock, even with the world held)
# (Distant Horizons' own clouds too: they move by the wall clock)
if [ "$clouds" = off ]; then
  sed -i 's/^renderClouds:.*/renderClouds:"false"/' "$run/options.txt"
  [ -f "$run/config/DistantHorizons.toml" ] && sed -i 's/^\(\s*enableCloudRendering\s*=\s*\)true/\1false/' "$run/config/DistantHorizons.toml"
fi
[ "$vsync" = off ] && sed -i -e "s/^enableVsync:.*/enableVsync:false/" -e "s/^maxFps:.*/maxFps:$fps/" -e 's/^inactivityFpsLimit:.*/inactivityFpsLimit:"minimized"/' "$run/options.txt"
rm -rf "$run/logs"
snd=(ALSOFT_DRIVERS=null)
if [ "$sound" = wav ]; then
  printf '[general]\ndrivers = wave\n[wave]\nfile = %s/sound.wav\n' "$O" > "$O/alsoft.conf"
  snd=(ALSOFT_DRIVERS=wave "ALSOFT_CONF=$O/alsoft.conf")
fi
cd "$J"
export ORBITAL_CTL="$port"
# (soft=N: drawn by Mesa's llvmpipe on the CPU with N threads, in an Xvfb display, no graphics card at all: for reproducing what
# should not be tried on the card; frames are slow, compare them only with each other)
display=(env -u WAYLAND_DISPLAY "${snd[@]}" gamescope --backend headless -r "$hz" -w "$w" -h "$h" -W "$w" -H "$h"); softgl=()
if [ -n "$soft" ]; then
  display=(env -u WAYLAND_DISPLAY "${snd[@]}" xvfb-run -a -s "-screen 0 ${w}x${h}x24" env)
  softgl=(__GLX_VENDOR_LIBRARY_NAME=mesa LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe "LP_NUM_THREADS=$soft" __EGL_VENDOR_LIBRARY_FILENAMES=/usr/share/glvnd/egl_vendor.d/50_mesa.json)
fi
[ -n "$gclog" ] && jvm="$jvm -Xlog:gc,safepoint:file=$O/gc.log:uptime,time,level,tags"
jvmprop=(); [ -n "$jvm" ] && jvmprop=("-Pclientjvm=$jvm")
# (the game's window and world: Loom's runClient takes them as --args; ModDevGradle's run would lose its own arguments that way)
# (win=WxH: the game's window that size inside the w x h output, smaller, as a game started at its default size and later
# maximised by the player: `mcctl window W H` then resizes it)
ww="$w"; wh="$h"; [ -n "$win" ] && { ww="${win%x*}"; wh="${win#*x}"; }
if [ "$loader" = neoforge ]; then gameargs=("-Pwindow=${ww}x$wh" "-Pquickplay=$world")
else gameargs=("--args=--width $ww --height $wh --quickPlaySingleplayer \"$world\""); fi
( O="$O" RUN="$run" SETTLE="$settle" bash "$J/tools/playtest-lib.sh" "$driver" > "$O/drive.log" 2>&1 ) &
drv=$!
# (inside the gate no agent's game is up, so a Minecraft still running is the owner's own: nothing starts beside it)
# (the mod's own program cache beside the driver's, so glcache=fresh empties both: a first start)
JAVA_TOOL_OPTIONS="-Dorbital.ctl=$port -Dorbital.warmup.cache=$gl/orbital-programs -Dorbital.season=on $opts" __GL_SHADER_DISK_CACHE_PATH="$gl" __GL_SHADER_DISK_CACHE_SKIP_CLEANUP=1 \
GATE_OWN_GAME=1 GATE_WAIT="${GATE_WAIT:-1800}" GATE_TIMEOUT=$((tmo + 60)) \
  ${ORBITAL_SLOT:-} "${ORBITAL_GATE:-tools/nogate.sh}" "java-playtest-$name" -- bash -c '
    if pgrep -a -x java | grep -Eq "org\.prismlauncher\.EntryPoint|NewLaunch\.jar|bootstraplauncher|minecraft-[0-9.]+-client\.jar|launch\.knot\.KnotClient|net\.minecraft\.client\.main\.Main|net\.neoforged\.(devlaunch|fml\.startup)"; then echo "Blocked: a Minecraft game is open: not starting beside it"; exit 3; fi
    exec "$@"' playtest tools/capped.sh -m "$mem" -t "$tmo" -- \
  "${display[@]}" -- \
  env -u WAYLAND_DISPLAY "${softgl[@]}" ./gradlew "$task" --offline --console=plain "${jvmprop[@]}" "${gameargs[@]}" > "$O/game.out" 2>&1
rc=$?
kill "$drv" 2>/dev/null
cp -r "$run/logs" "$O/logs" 2>/dev/null
echo "playtest: the game ended with $rc; $O"
grep -h 'capped: peak memory' "$O/game.out" | tail -1
exit $rc
