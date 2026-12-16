#!/usr/bin/env bash
# capped.sh [-t SECONDS] [-m SIZE] COMMAND [ARGS...]
#
# The one way to run anything heavy for the Java port: a Gradle build, a test, a parity dump, a game test, the game.
# It runs COMMAND in a systemd scope of its own with
#   - a memory cap (-m, or MEMCAP; default 14G) and no swap, so a runaway is killed alone at the cap;
#   - a time limit (-t, or CAPPED_SECONDS; default 3600): past it systemd stops the whole scope, every child with it
#     (a plain `timeout` kills only the Gradle client and leaves its forked game running);
#   - a shared slice, orbital-java.slice, capped at 24G for all of these jobs together (CAPPED_SLICE_MAX), so several
#     agents each under their own cap still can't add up to the machine;
#   - MemoryHigh at 75% of the cap (the kernel throttles there, never kills) and a watchdog that kills the job itself
#     (exit 86) when it stays past that or reaches 85%, before the kernel's OOM killer would.
# Why: on 2026-11-16 an uncapped parity dump grew to 37 GB, three times, and each time the kernel's OOM killer took the
# desktop session down with it.
#
# Gradle: gradle.properties sets org.gradle.daemon=false, so the build runs inside this scope. A daemon left over from
# an uncapped run would otherwise take the work, outside every cap: `./gradlew --stop` first if one is up.
# Already inside a capped scope (MEMCAP_ACTIVE set), it only applies the time limit.
set -u
secs="${CAPPED_SECONDS:-3600}"
cap="${MEMCAP:-14G}"
while [ $# -gt 0 ]; do
  case "$1" in
    -t) secs="$2"; shift 2;;
    -m) cap="$2"; shift 2;;
    --) shift; break;;
    *) break;;
  esac
done
[ $# -gt 0 ] || { echo "usage: capped.sh [-t SECONDS] [-m SIZE] COMMAND [ARGS...]" >&2; exit 2; }

if [ -n "${MEMCAP_ACTIVE:-}" ]; then
  exec timeout --kill-after=30 "$secs" "$@"
fi
bus="${XDG_RUNTIME_DIR:-/run/user/$(id -u)}/bus"
if ! command -v systemd-run >/dev/null 2>&1 || [ ! -S "$bus" ]; then
  echo "capped: no user systemd here: refusing to run uncapped (cap its memory some other way by hand)" >&2
  exit 2
fi

# the shared slice: written once, so all port jobs together stay under CAPPED_SLICE_MAX
slice_dir="$HOME/.config/systemd/user"
slice="$slice_dir/orbital-java.slice"
want="MemoryMax=${CAPPED_SLICE_MAX:-24G}"
if ! grep -qx "$want" "$slice" 2>/dev/null; then
  mkdir -p "$slice_dir"
  printf '[Unit]\nDescription=Orbital Laser Java port jobs (tools/capped.sh): all of them together\n\n[Slice]\n%s\nMemorySwapMax=0\n' "$want" > "$slice"
  systemctl --user daemon-reload
fi

# Two lines of defence, so the kernel's OOM killer never fires in normal work (each of its kills puts "memory shortage" notices
# on the desktop; ours don't):
#   - MemoryHigh at 75% of the cap: past it the kernel throttles the job and reclaims what it can, and never kills;
#   - a watchdog here, OUTSIDE the job's scope (inside it, it was throttled with the job and could not act), ten times a second
#     on what can't be reclaimed (everything but the page cache: current - (file - shmem); the driver's mapped buffers are
#     shmem): over MemoryHigh for 2 s running, or over 85% of the cap, and it kills the whole scope at once (SIGKILL through
#     systemd), then writes the scope's memory.stat from just before into $CAPPED_DIAG and says so (exit 86).
# What the job leaves running in its scope when it ends is killed too (a gamescope with a cold shader cache outlives its game
# and ignores TERM, holding the card for every session). At the end it says the scope's peak memory.
capb=$(numfmt --from=iec "$cap" 2>/dev/null) || { echo "capped: -m $cap is not a size" >&2; exit 2; }
high=$(( capb * 75 / 100 )); limit=$(( capb * 85 / 100 ))
unit="orbital-capped-$$-$RANDOM.scope"
MEMCAP_ACTIVE="$cap" systemd-run --user --scope --quiet --collect --unit="$unit" --slice=orbital-java.slice \
  -p MemoryMax="$capb" -p MemoryHigh="$high" -p MemorySwapMax=0 -p RuntimeMaxSec="$secs" -- "$@" &
job=$!
cg=""
for i in $(seq 1 100); do
  g=$(systemctl --user show -p ControlGroup --value "$unit" 2>/dev/null)
  [ -n "$g" ] && [ -d "/sys/fs/cgroup$g" ] && { cg="/sys/fs/cgroup$g"; break; }
  kill -0 "$job" 2>/dev/null || break
  sleep 0.05
done
stopped=0; over=0; peak=0
while kill -0 "$job" 2>/dev/null; do
  if [ -n "$cg" ] && stat=$(cat "$cg/memory.stat" 2>/dev/null) && cur=$(cat "$cg/memory.current" 2>/dev/null); then
    file=$(sed -n "s/^file //p" <<< "$stat"); shmem=$(sed -n "s/^shmem //p" <<< "$stat")
    used=$(( cur - (file - shmem) ))
    pk=$(cat "$cg/memory.peak" 2>/dev/null || echo 0); [ "$pk" -gt "$peak" ] && peak=$pk
    if [ "$used" -gt "$high" ]; then over=$(( over + 1 )); else over=0; fi
    if [ "$stopped" = 0 ] && { [ "$used" -gt "$limit" ] || [ "$over" -ge 20 ]; }; then
      stopped=1
      systemctl --user kill -s SIGKILL "$unit" 2>/dev/null
      why=$([ "$used" -gt "$limit" ] && echo "past 85% of the cap" || echo "over MemoryHigh (75%) for 2 s")
      echo "capped: stopped at $((used >> 20)) MiB ($why): $1 was killed by the watchdog, not the kernel" >&2
      { echo "stopped at $((used >> 20)) MiB of $((capb >> 20)) ($why)"; echo; echo "$stat"; } > "${CAPPED_DIAG:-/dev/null}" 2>&1
    fi
  fi
  sleep 0.1
done
wait "$job"; rc=$?
# (what the job left running in its scope: 3 s to end by itself, then killed)
for i in 1 2 3 4 5 6; do systemctl --user is-active --quiet "$unit" || break; sleep 0.5; done
if systemctl --user is-active --quiet "$unit"; then
  echo "capped: killed what the job left running in its scope" >&2
  systemctl --user kill -s SIGKILL "$unit" 2>/dev/null
fi
echo "capped: peak memory $((peak >> 20)) MiB" >&2
[ "$stopped" = 1 ] && rc=86
if [ "$rc" -eq 86 ]; then
  echo "capped: $1 was stopped by the memory watchdog (cap $cap). Find what grows before running it again; never rerun it unchanged." >&2
elif [ "$rc" -eq 137 ] || [ "$rc" -eq 143 ]; then
  echo "capped: $1 was stopped (exit $rc): it hit the memory cap ($cap) or the time limit (${secs}s)." >&2
  echo "capped: find what grows or hangs before raising either. Never run it again as it is." >&2
fi
exit "$rc"
