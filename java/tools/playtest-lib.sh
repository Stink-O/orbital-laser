#!/bin/bash
# playtest-lib.sh DRIVER   (run by tools/playtest.sh) waits for the world, then sources DRIVER with `say` and `fire` to call.
J="$(cd "$(dirname "$0")/.." && pwd)"; cd "$J"; m="python3 tools/mcctl.py"; RUN="${RUN:-$J/run}"
say() { echo "$(date +%T.%3N) \$ $*"; $m "$@" 2>&1 | tail -1 | cut -c1-300; }
# (only once THIS game listens: the driver starts before the card's gate lets the game start, and another agent's game, up at the
# gate meanwhile, may listen on the same port; its own log, which playtest.sh empties first, names the port when this one is up)
for i in $(seq 1 1800); do grep -q "control channel on 127.0.0.1:${ORBITAL_CTL}" "$RUN/logs/latest.log" 2>/dev/null && break; sleep 2; done
grep -q "control channel on 127.0.0.1:${ORBITAL_CTL}" "$RUN/logs/latest.log" 2>/dev/null || { echo "no world (this game never listened)"; exit 1; }
for i in $(seq 1 900); do $m state 2>/dev/null | grep -q '^ok pos' && break; sleep 2; done
say state | grep -q 'ok pos' || { echo "no world"; exit 1; }
sleep "${SETTLE:-30}"
# mid N: the middle of block N along an axis (N + 0.5), for a tp onto a one-block platform: "$N.5" is the block beside it when N is
# negative (-862.5 lies in block -863)
mid() { local n=$1; if [ "$n" -ge 0 ]; then echo "$n.5"; else echo "-$(( -n - 1 )).5"; fi; }
# fire LASER END T...: picked and fired at once, as a player who clicks the wheel and aims; shots at its clocks; stopped at END
fire() {
  local l=$1 end=$2; shift 2
  say command "orbital $l"; say command "orbital fire"; sleep 0.3; say state
  for i in $(seq 1 3000); do $m state | grep -q 'strikes none' || break; sleep 0.1; done
  say state
  $m state | grep -q 'strikes none' && { echo "$l did not fire"; return 1; }
  for t in "$@"; do $m wait-strike "$t" 120 >/dev/null; say screenshot "$O/$l-$t.png"; done
  $m wait-strike "$end" 120 >/dev/null; say state; say command "orbital stop"; sleep 4
}
. "$1"
say quit
