#!/bin/bash
# mp-lib.sh DRIVER   (run by tools/mp/mptest.sh once the clients are in the world) sources DRIVER with these to call:
J="$(cd "$(dirname "$0")/../.." && pwd)"; cd "$J"
m() { python3 tools/mcctl.py --port "$@"; }
A() { echo "$(date +%T.%3N) A\$ $*"; m "$PA" "$@" 2>&1 | tail -1 | cut -c1-300; }
B() { echo "$(date +%T.%3N) B\$ $*"; m "$PB" "$@" 2>&1 | tail -1 | cut -c1-300; }
rcon() { echo "$(date +%T.%3N) rcon\$ $*"; python3 tools/mp/rcon.py "$@" 2>&1 | cut -c1-400; }
port() { [ "$1" = A ] && echo "$PA" || echo "$PB"; }
pos() { m "$(port "$1")" state | sed -n 's/^ok pos \(\S*\) \(\S*\) \(\S*\) .*/\1 \2 \3/p'; }
shot() { local p; p=$(port "$1"); echo "$(date +%T.%3N) $1\$ screenshot $2"; m "$p" screenshot "$O/$2-$1.png" | tail -1; }
ticks_reset() { python3 tools/mp/rcon.py orbital ticks reset >/dev/null; }
ticks() { echo "$1: $(python3 tools/mp/rcon.py orbital ticks stats)" | tee -a "$O/ticks.txt"; }
# mid N: the middle of block N along an axis (N + 0.5), for a tp onto a one-block platform: "$N.5" is the block beside it when N is
# negative (-862.5 lies in block -863)
mid() { local n=$1; if [ "$n" -ge 0 ]; then echo "$n.5"; else echo "-$(( -n - 1 )).5"; fi; }
# wait_strike A|B T [SECONDS]: until that client's strike clock reaches T
wait_strike() { m "$(port "$1")" wait-strike "$2" "${3:-180}" >/dev/null; }
# fired A|B: wait (up to 5 min) for that client to show a strike
fired() { local p; p=$(port "$1"); for i in $(seq 1 3000); do m "$p" state | grep -q 'strikes none' || return 0; sleep 0.1; done; return 1; }
# leave A|B: that player leaves the server as a player does (Esc, Disconnect: the pause menu's last button, GUI (213, 174) at
# 1280x720), then its game is quit; rejoin A|B: its game is started again (tools/mp/mptest.sh) and joins; waits until it is in the world
leave() {
  local p; p=$(port "$1")
  echo "$(date +%T.%3N) $1 leaves"
  m "$p" key escape >/dev/null; sleep 1.5
  m "$p" mouse 213 174 >/dev/null; sleep 0.4; m "$p" press left | tail -1
  for i in $(seq 1 60); do m "$p" state 2>/dev/null | grep -q '^ok pos' || break; sleep 0.5; done
  echo "$(date +%T.%3N) $1 left: $(m "$p" state 2>&1 | tail -1 | cut -c1-120)"
  m "$p" quit >/dev/null 2>&1
  for i in $(seq 1 60); do m "$p" state >/dev/null 2>&1 || break; sleep 1; done
}
rejoin() {
  local p; p=$(port "$1")
  echo "$(date +%T.%3N) $1 rejoins"
  touch "$O/start-$1"
  for i in $(seq 1 360); do m "$p" state 2>/dev/null | grep -q '^ok pos' && break; sleep 1; done
  echo "$(date +%T.%3N) $1 back: $(m "$p" state 2>&1 | tail -1 | cut -c1-160)"
}
. "$1"
