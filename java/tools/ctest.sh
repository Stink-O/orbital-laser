#!/usr/bin/env bash
# ctest.sh LASER [key=value ...]   The client strike test, offscreen, with no one at the keyboard.
#
# Starts the real Minecraft client (and its integrated server) on a generated world, fires LASER at a fixed target, takes
# screenshots at set moments, records every frame's CPU and GPU time and every server tick's time, and fails on a crash or
# an error in the log. Everything lands in build/ctest/NAME/ (report.md, frames.csv, ticks.csv, the PNGs, the game's log).
#
#   tools/ctest.sh payload                                  # screenshots at 4, 10 and 18 s, plain scene
#   tools/ctest.sh plasma times=3,6 scene=occluders         # a pillar, glass, water and the hand in front of the strike
#   tools/ctest.sh nuke times=12,20,30 end=1 mods=DIR       # with the jars in DIR (Sodium, Iris, Distant Horizons, spark)
#   tools/ctest.sh payload pack=PACK.zip mods=DIR           # an Iris shader pack switched on (needs Iris and Sodium in DIR)
#   tools/ctest.sh payload name=run2 ...                    # the output folder's name (default the laser)
#
# Keys (see ClientStrikeTest.java): times dist aim scene terrain quality dhdepth rd oit w h settle end; and here: mods=DIR
# (jars copied into the test game's mods folder), pack=ZIP (an Iris shader pack, switched on), name=, timeout= (s, default
# 1200), glcache=fresh (the driver's shader cache empty, as a first start), orbital.KEY=V (a mod switch), mem= (default 6G, the most it may be: the game, heap and native, Gradle and gamescope together; throttled at 75%).
#
# How it runs, outermost first: the card's gate ($ORBITAL_GATE, if you have one: one card job at a time, never beside a
# game; tools/nogate.sh otherwise); tools/capped.sh (memory cap, time limit; the whole tree is killed at either); gamescope --backend headless (the
# NVIDIA card, no window on the desktop); Gradle's runClientGameTest (a fresh game folder under build/run/clientGameTest,
# never ~/.minecraft). The game's sound goes to OpenAL's null device. It refuses to start while another Minecraft runs.
set -u
here="$(cd "$(dirname "$0")/.." && pwd)"
[ $# -ge 1 ] || { sed -n '2,25p' "$0"; exit 2; }
laser="$1"; shift
name="$laser"; mods=""; pack=""; tmo=1200; mem=6G; w=1280; h=720; glcache=keep
props=("-Pctest.laser=$laser")
for kv in "$@"; do
  k="${kv%%=*}"; v="${kv#*=}"
  case "$k" in
    name) name="$v";;
    mods) mods="$(cd "$v" && pwd)";;
    pack) pack="$(cd "$(dirname "$v")" && pwd)/$(basename "$v")";;
    timeout) tmo="$v";;
    orbital.*) props+=("-P$k=$v");;   # the mod's own switches, e.g. orbital.warmup.atOnce=2
    glcache) glcache="$v";;
    mem) mem="$v";;
    w) w="$v"; props+=("-Pctest.w=$v");;
    h) h="$v"; props+=("-Pctest.h=$v");;
    *) props+=("-Pctest.$k=$v");;
  esac
done
out="$here/build/ctest/$name"
props+=("-Pctest.out=$out")
[ -n "$mods" ] && props+=("-Pextramods=$mods")
[ -n "$pack" ] && props+=("-Pshaderpack=$pack")

# never beside someone's game (the owner's Minecraft or Horizon): wait up to 180 s by the clock, then give up
# (each check is bounded too: pgrep has taken minutes here when a process's /proc entry hung)
# (another test on the card runs under the gate ($ORBITAL_GATE), whose lock this run then queues on: not counted, or a
# busy card made every run here give up after 180 s)
under_gate() {
  local q=$1 n=0
  while [ -n "$q" ] && [ "$q" -gt 1 ] && [ $n -lt 40 ]; do
    tr '\0' ' ' < "/proc/$q/cmdline" 2>/dev/null | grep -qF "${ORBITAL_GATE:-/nogate.sh}" && return 0
    q=$(ps -o ppid= -p "$q" 2>/dev/null | tr -d ' '); n=$((n + 1))
  done
  return 1
}
other_game() {
  # (a java process whose command line names the game's client main class; Horizon by its name)
  local p
  for p in $(timeout 10 pgrep -f '^[^ ]*java .*(net\.minecraft\.client\.main\.Main|net\.fabricmc\.loader\.impl\.launch\.knot\.KnotClient|net\.fabricmc\.devlaunchinjector\.Main)') \
      $(timeout 10 pgrep -x horizon-client); do
    under_gate "$p" || return 0
  done
  return 1
}
start=$(date +%s)
while other_game; do
  if [ $(( $(date +%s) - start )) -ge 180 ]; then
    echo "ctest: Blocked: a Minecraft (or Horizon) game is running; not starting beside it." >&2
    exit 3
  fi
  sleep 5
done

rm -rf "$out"; mkdir -p "$out"
log="$out/run.log"
echo "ctest: $laser -> $out (log $log)"
cd "$here" || exit 2
# (gate: its own game run; capped: the job's memory and time; gamescope: offscreen on the card; the game: X11 through
# gamescope's Xwayland, so no Wayland window can open on the desktop, and its sound to the null device)
# (the NVIDIA driver's shader cache kept between runs, outside the run folder that is wiped; a memory stop's diagnosis, what
# each process held, goes to memory-stop.txt)
# (glcache=fresh: an empty cache, so the driver compiles everything as on a player's first start)
gl="${ORBITAL_GLCACHE:-$here/build/glcache}"
[ "$glcache" = fresh ] && { gl="$out/glcache"; rm -rf "$gl"; }
mkdir -p "$gl"
# (the mod's own program cache beside the driver's, so glcache=fresh empties both; an orbital.warmup.cache= key given wins)
case " ${props[*]} " in *" -Porbital.warmup.cache="*) ;; *) props+=("-Porbital.warmup.cache=$gl/orbital-programs");; esac
export __GL_SHADER_DISK_CACHE_PATH="$gl" __GL_SHADER_DISK_CACHE_SKIP_CLEANUP=1
export CAPPED_DIAG="$out/memory-stop.txt"
# (the machine's load average as the game starts and when it ends: the server tick and frame CPU move with other jobs)
echo "start $(cut -d' ' -f1-3 /proc/loadavg)" > "$out/load.txt"
GATE_OWN_GAME=1 GATE_WAIT=180 GATE_TIMEOUT=$((tmo + 60)) "${ORBITAL_GATE:-$here/tools/nogate.sh}" "ctest-$name" -- \
  "$here/tools/capped.sh" -m "$mem" -t "$tmo" -- \
  env -u WAYLAND_DISPLAY ALSOFT_DRIVERS=null \
  gamescope --backend headless -r 500 -w "$w" -h "$h" -W "$w" -H "$h" -- \
  env -u WAYLAND_DISPLAY ./gradlew runClientGameTest --offline --console=plain "${props[@]}" >"$log" 2>&1
rc=$?
echo "end $(cut -d' ' -f1-3 /proc/loadavg)" >> "$out/load.txt"

[ -s "$out/memory-stop.txt" ] && { echo "ctest: STOPPED FOR MEMORY; what each process held:" >&2; cat "$out/memory-stop.txt" >&2; }
run="$here/build/run/clientGameTest"
cp -f "$run/logs/latest.log" "$out/latest.log" 2>/dev/null
crash=$(ls -t "$run"/crash-reports/*.txt 2>/dev/null | head -1)
if [ -n "$crash" ]; then
  cp -f "$crash" "$out/"
  echo "ctest: the game CRASHED: $out/$(basename "$crash")" >&2
  rc=${rc:-1}; [ "$rc" -eq 0 ] && rc=1
fi
# (gamescope does not hand the game's exit code back: the report's result line is the verdict)
if [ -f "$out/report.md" ]; then
  sed -n '1,40p' "$out/report.md"
  if grep -q '^PASS$' "$out/report.md" && [ -z "$crash" ]; then rc=0; else rc=1; fi
else
  echo "ctest: no report was written; the end of the log:" >&2
  tail -40 "$log" >&2
  [ "$rc" -eq 0 ] && rc=1
fi
echo "ctest: exit $rc ($([ "$rc" -eq 0 ] && echo PASS || echo FAIL)); everything is in $out"
exit "$rc"
