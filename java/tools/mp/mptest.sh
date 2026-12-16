#!/bin/bash
# tools/mp/mptest.sh NAME DRIVER [key=value ...]   Multiplayer, offscreen: a dedicated server and one or two real clients (players A
# and B) joined to it over the network, NeoForge's (default) or Fabric's (loader=fabric), driven by DRIVER through tools/mcctl.py
# (each client's control channel) and tools/mp/rcon.py (the server's console). docs/round-2026-12-02-multiplayer/multiplayer.md
# and docs/rc-fix-2026-12-08/fold-mp/ say what they found.
#
# NeoForge's development runs need no eula.txt (NeoForge sets the game's own in-IDE flag outside production), so the dedicated
# server starts as it is. Fabric's development server stops at the Minecraft EULA: with MP_ACCEPT_EULA=1 (you accepting it,
# https://aka.ms/MinecraftEULA) loader=fabric writes `eula=true` into the run's own server folder (build/mp/NAME/server) and nowhere else.
# `tools/mp/mptest.sh prepare loader=fabric` writes Loom's two runs (runClient, runServer) to build/mp/run*.props/.jvm/.args.
#
# The JVMs are started straight from ModDevGradle's own run files (neoforge/build/moddev/*RunVmArgs.txt, *RunProgramArgs.txt) and
# class paths (written by `tools/mp/mptest.sh prepare`, one Gradle run through $ORBITAL_SLOT if set), not through Gradle: three games at
# once from one Gradle project would fight over its locks. Run `prepare` again after the dependencies change; a code change only
# needs `./gradlew :neoforge:classes` (the paths are the build's own class folders).
#
# Through the card's gate (one job, both clients in it), a shared java slot and capped.sh (everything together under mem=),
# as every game run. Never beside another Minecraft (checked first).
#
# DRIVER is bash, sourced once both clients are in the world (or A alone with clients=1). It can call:
#   A ARGS... / B ARGS...      one mcctl.py request to that client, echoed with the time (A command "orbital nuke"; B state)
#   rcon COMMAND...            the server's console (rcon "op A"; rcon "orbital ticks stats")
#   pos A|B                    "x y z" of that player, as its client has it
#   shot A|B NAME              a screenshot to $O/NAME-A.png
#   ticks_reset; ticks LABEL   the server's tick numbers (/orbital ticks: TickClock, the strikes' own work in them) into $O/ticks.txt
#   $O                         the run's folder (build/mp/NAME): server/, A/, B/ (each game's folder: logs/latest.log), drive.log
# Keys: clients=2 (1: A alone), w=1280 h=720, mem=16G (all three games and both gamescopes), timeout=900, settle=20 (seconds after
# both have joined), opts="-Dorbital.x=y ..." (the clients' switches), sopts (the server's), rules="fire=ops terrain=ops" (the
# server's config/orbital-server.properties before it starts), loader=neoforge|fabric, props="allow-flight=false ..." (more server.properties
# lines, each overriding the test's default: a survival server that kicks for flying).
set -u
J="$(cd "$(dirname "$0")/../.." && pwd)"
MP="$J/tools/mp"
if [ "${1:-}" = prepare ]; then
  cd "$J"
  if [ "${2:-}" = loader=fabric ]; then
    # (Loom's two runs: class path, JVM and program arguments, java/build/mp/runClient.*, runServer.*)
    exec ${ORBITAL_SLOT:-} tools/capped.sh -m 6G -t 900 ./gradlew --init-script "$MP/printruns.gradle" \
      :fabric:classes :fabric:configureLaunch :fabric:printFabricRuns --offline --console=plain --no-configuration-cache
  fi
  # (the class paths of ModDevGradle's two runs, written next to its run files: build/mp/runNeoClient.props, runNeoServer.props)
  exec ${ORBITAL_SLOT:-} tools/capped.sh -m 6G -t 900 ./gradlew --init-script "$MP/printruns.gradle" \
    :neoforge:classes :neoforge:prepareNeoClientRun :neoforge:prepareNeoServerRun :neoforge:printNeoRuns --offline --console=plain --no-configuration-cache
fi
if [ "${1:-}" = --inner ]; then
  shift
  O="$1"; driver="$2"
  # ---- inside the gate and the memory cap: the server, the clients, the driver ----
  . "$O/keys.sh"
  pids=()
  cleanup() { for p in "${pids[@]}"; do kill "$p" 2>/dev/null; done; sleep 3; for p in "${pids[@]}"; do kill -9 "$p" 2>/dev/null; done; }
  trap cleanup EXIT
  # (a run's program arguments without a quick play, size, game folder or name of their own: they are given per client below)
  noplay() { awk '/^$/ { next } skip { skip = 0; next } /^--(quickPlay[A-Za-z]*|width|height|gameDir|username)$/ { skip = 1; next } { print }' "$1"; }
  if [ "$loader" = fabric ]; then
    FB="$J/build/mp"
    for f in runClient.props runClient.jvm runClient.args runServer.props runServer.jvm runServer.args; do
      [ -f "$FB/$f" ] || { echo "mptest: no $FB/$f: run tools/mp/mptest.sh prepare loader=fabric"; exit 2; }
    done
    # (Loom's @argFiles line is only the class path, which it writes as the run task starts: -cp is given here instead)
    mapfile -t sjvm < <(grep -v '^@.*/argFiles/' "$FB/runServer.jvm" | grep -v '^$'); mapfile -t sargs < <(noplay "$FB/runServer.args")
    mapfile -t cjvm < <(grep -v '^@.*/argFiles/' "$FB/runClient.jvm" | grep -v '^$'); mapfile -t cargs < <(noplay "$FB/runClient.args")
    smain=$(sed -n 's/^mainClass=//p' "$FB/runServer.props"); scp=$(sed -n 's/^classpath=//p' "$FB/runServer.props")
    cmain=$(sed -n 's/^mainClass=//p' "$FB/runClient.props"); ccp=$(sed -n 's/^classpath=//p' "$FB/runClient.props")
    # (only with MP_ACCEPT_EULA=1, the person running it accepting the Minecraft EULA: only this run's own server folder says so)
    [ "${MP_ACCEPT_EULA:-}" = 1 ] || { echo "mptest: Fabric's server needs the Minecraft EULA accepted: set MP_ACCEPT_EULA=1 to accept it (https://aka.ms/MinecraftEULA)" >&2; exit 2; }
    echo "eula=true" > "$O/server/eula.txt"
    ( cd "$O/server" && exec java "${sjvm[@]}" -Xmx4G -Djava.awt.headless=true $sopts -cp "$scp" "$smain" "${sargs[@]}" nogui ) > "$O/server/out.log" 2>&1 &
    pids+=($!)
    client() { # NAME PORT
      local n=$1 port=$2 d="$O/$1"
      ( cd "$d" && exec env -u WAYLAND_DISPLAY ALSOFT_DRIVERS=null __GL_SHADER_DISK_CACHE_PATH="$GL/$n" __GL_SHADER_DISK_CACHE_SKIP_CLEANUP=1 \
          gamescope --backend headless -r 60 -w "$w" -h "$h" -W "$w" -H "$h" -- env -u WAYLAND_DISPLAY \
          java "${cjvm[@]}" -Xmx3G -XX:SoftMaxHeapSize=2g -Dorbital.ctl="$port" -Dorbital.warmup.cache="$GL/$n/orbital-programs" $opts \
          -cp "$ccp" "$cmain" "${cargs[@]}" \
          --gameDir "$d" --username "$n" --quickPlayMultiplayer 127.0.0.1:"$SPORT" --width "$w" --height "$h" ) >> "$d/out.log" 2>&1 &
      pids+=($!); eval "CP_$n=$!"
    }
  else
  MD="$J/neoforge/build/moddev"
  mods="orbital%%$J/neoforge/build/classes/java/main:orbital%%$J/neoforge/build/resources/main"
  scp=$(sed -n 's/^classpathProvider=//p' "$J/neoforge/build/mp/runNeoServer.props")
  ccp=$(sed -n 's/^classpathProvider=//p' "$J/neoforge/build/mp/runNeoClient.props")
  [ -n "$scp" ] && [ -n "$ccp" ] || { echo "mptest: no class paths: run tools/mp/mptest.sh prepare"; exit 2; }
  ( cd "$O/server" && exec java -Dfml.modFolders="$mods" @"$MD/neoServerRunVmArgs.txt" -Xmx4G $sopts -cp "$scp" net.neoforged.devlaunch.Main \
      @"$MD/neoServerRunProgramArgs.txt" ) > "$O/server/out.log" 2>&1 &
  pids+=($!)
  fi
  for i in $(seq 1 240); do grep -q 'Done (' "$O/server/out.log" && break; kill -0 "${pids[0]}" 2>/dev/null || break; sleep 1; done
  grep -q 'Done (' "$O/server/out.log" || { echo "mptest: the server did not start"; exit 1; }
  echo "$(date +%T) server up: $(grep -o 'Done ([^)]*)' "$O/server/out.log")"
  if [ "$loader" != fabric ]; then
  # (the client's program arguments without a quick play, size or game folder of their own: a `tools/playtest.sh loader=neoforge` run
  # in this checkout writes its -Pquickplay/-Pwindow into ModDevGradle's file, and two quick plays stop the client at once)
  # (each client's heap 3G with a soft limit under it: the run's own -XX:SoftMaxHeapSize=4g over -Xmx3G and the JVM refuses to start)
  noplay "$MD/neoClientRunProgramArgs.txt" > "$O/neoClientRunProgramArgs.txt"
  client() { # NAME PORT
    local n=$1 port=$2 d="$O/$1"
    ( cd "$d" && exec env -u WAYLAND_DISPLAY ALSOFT_DRIVERS=null __GL_SHADER_DISK_CACHE_PATH="$GL/$n" __GL_SHADER_DISK_CACHE_SKIP_CLEANUP=1 \
        gamescope --backend headless -r 60 -w "$w" -h "$h" -W "$w" -H "$h" -- env -u WAYLAND_DISPLAY \
        java -Dorbital.ctl="$port" -Dorbital.warmup.cache="$GL/$n/orbital-programs" -Dfml.modFolders="$mods" @"$MD/neoClientRunVmArgs.txt" \
        -Xmx3G -XX:SoftMaxHeapSize=2g $opts -cp "$ccp" net.neoforged.devlaunch.Main @"$O/neoClientRunProgramArgs.txt" \
        --gameDir "$d" --username "$n" --quickPlayMultiplayer 127.0.0.1:"$SPORT" --width "$w" --height "$h" ) >> "$d/out.log" 2>&1 &
    pids+=($!); eval "CP_$n=$!"
  }
  fi
  joined() { # NAME PORT: its control channel up and its player in the world
    local d="$O/$1"
    for i in $(seq 1 300); do grep -q "control channel on 127.0.0.1:$2" "$d/logs/latest.log" 2>/dev/null && break; sleep 1; done
    for i in $(seq 1 180); do python3 "$J/tools/mcctl.py" --port "$2" state 2>/dev/null | grep -q '^ok pos' && return 0; sleep 1; done
    return 1
  }
  client A "$PA"
  if [ "$clients" -ge 2 ]; then client B "$PB"; fi
  joined A "$PA" || { echo "mptest: A did not join"; exit 1; }
  echo "$(date +%T) A joined"
  if [ "$clients" -ge 2 ]; then joined B "$PB" || { echo "mptest: B did not join"; exit 1; }; echo "$(date +%T) B joined"; fi
  sleep "$settle"
  ( cd "$J" && O="$O" PA="$PA" PB="$PB" bash "$MP/mp-lib.sh" "$driver" ) > "$O/drive.log" 2>&1 &
  drv=$!
  # (the driver's requests to start a client again (mp-lib.sh's `rejoin`: $O/start-A or start-B), after it has left (`leave`): a
  # client that quit is started again on its own game folder and joins with its quick play, as a player coming back)
  while kill -0 "$drv" 2>/dev/null; do
    for n in A B; do
      if [ -e "$O/start-$n" ]; then
        rm -f "$O/start-$n"
        eval "cp=\${CP_$n:-}"; [ -n "$cp" ] && { kill "$cp" 2>/dev/null; sleep 2; }
        echo "$(date +%T) $n started again"
        if [ "$n" = A ]; then client A "$PA"; else client B "$PB"; fi
      fi
    done
    sleep 0.5
  done
  wait "$drv"
  rc=$?
  python3 "$MP/rcon.py" --port "$RPORT" stop >/dev/null 2>&1
  sleep 8
  exit $rc
fi

name="${1:?mptest.sh NAME DRIVER [key=value ...] (or: mptest.sh prepare)}"; driver="${2:?the driver script}"; shift 2
clients=2; w=1280; h=720; mem=16G; tmo=900; settle=20; opts=""; sopts=""; rules="fire=ops terrain=ops"; loader=neoforge; props=""
for kv in "$@"; do
  k="${kv%%=*}"; v="${kv#*=}"
  case "$k" in
    clients) clients="$v";; w) w="$v";; h) h="$v";; mem) mem="$v";; timeout) tmo="$v";; settle) settle="$v";;
    opts) opts="$v";; sopts) sopts="$v";; rules) rules="$v";; loader) loader="$v";; props) props="$v";;
    *) echo "mptest: unknown key $k" >&2; exit 2;;
  esac
done
[ -f "$driver" ] || { echo "mptest: no driver $driver" >&2; exit 2; }
driver="$(cd "$(dirname "$driver")" && pwd)/$(basename "$driver")"
O="$J/build/mp/$name"; rm -rf "$O"; mkdir -p "$O/server/config" "$O/A" "$O/B"
GL="$J/build/mp/glcache"; mkdir -p "$GL/A" "$GL/B"
base=$((26000 + ($$ % 400) * 4)); SPORT=$base; RPORT=$((base + 1)); PA=$((base + 2)); PB=$((base + 3))
cat > "$O/server/server.properties" <<EOF
online-mode=false
server-ip=127.0.0.1
server-port=$SPORT
enable-rcon=true
rcon.port=$RPORT
rcon.password=orbital-mp-test
view-distance=8
simulation-distance=6
spawn-protection=0
gamemode=creative
force-gamemode=true
difficulty=peaceful
enforce-secure-profile=false
white-list=false
level-seed=orbital-mp
allow-flight=true
sync-chunk-writes=false
max-players=4
motd=Orbital Laser multiplayer test
EOF
printf '%s\n' $rules > "$O/server/config/orbital-server.properties"
# (props="allow-flight=false gamemode=survival": server.properties lines after the defaults, which they override: Java's Properties keeps the last)
for kv in $props; do echo "$kv" >> "$O/server/server.properties"; done
for n in A B; do
  # (a client's options: no first-start screens, nothing paused when unfocused, no frame limits; the rest the game's defaults)
  cat > "$O/$n/options.txt" <<'EOF'
onboardAccessibility:false
skipMultiplayerWarning:true
joinedFirstServer:true
tutorialStep:none
pauseOnLostFocus:false
renderDistance:8
simulationDistance:6
enableVsync:false
maxFps:120
inactivityFpsLimit:"minimized"
narrator:0
EOF
done
printf 'clients=%q\nw=%q\nh=%q\nsettle=%q\nopts=%q\nsopts=%q\nSPORT=%q\nRPORT=%q\nPA=%q\nPB=%q\nGL=%q\nloader=%q\n' \
  "$clients" "$w" "$h" "$settle" "$opts" "$sopts" "$SPORT" "$RPORT" "$PA" "$PB" "$GL" "$loader" > "$O/keys.sh"
if ps -C java -o args= | grep -Eq 'launch\.knot\.KnotClient|net\.minecraft\.client\.main\.Main|net\.neoforged\.(devlaunch|fml\.startup)|horizon'; then
  echo "Blocked: a Minecraft game is open: not starting beside it"; exit 3
fi
cd "$J"
MP_RCON_PORT=$RPORT GATE_OWN_GAME=1 GATE_WAIT="${GATE_WAIT:-1800}" GATE_TIMEOUT=$((tmo + 60)) GATE_MEM=off \
  ${ORBITAL_SLOT:-} "${ORBITAL_GATE:-tools/nogate.sh}" "java-mp-$name" -- \
  tools/capped.sh -m "$mem" -t "$tmo" -- bash "$MP/mptest.sh" --inner "$O" "$driver" > "$O/run.out" 2>&1
rc=$?
echo "mptest: ended with $rc; $O"
grep -h 'capped: peak memory' "$O/run.out" | tail -1
exit $rc
