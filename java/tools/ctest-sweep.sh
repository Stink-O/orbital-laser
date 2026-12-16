#!/usr/bin/env bash
# ctest-sweep.sh PREFIX [LASER...] [-- key=value...]   The client strike test on many lasers, one after another, for numbers.
#
# Each laser runs as `tools/ctest.sh LASER name=PREFIX-LASER terrain=1 end=1 rd=6 depth=0 jfr=1 times=10` (the foundations
# report's performance settings, section 5), each in one of the two shared slots for heavy Java jobs ($ORBITAL_SLOT,
# taken before ctest.sh's own GPU gate), and only once the 1-minute load average is under 12 (other jobs share the machine; the
# server tick moves with them). Every run's output goes to build/ctest/PREFIX-LASER.out;
# the table is then made by tools/ctest-table.py PREFIX (it is also printed at the end).
#
#   tools/ctest-sweep.sh sweep                       # every laser (Laser.ALL, read from Laser.java: the wheel's order)
#   tools/ctest-sweep.sh after nuke hurricane        # those two only
#   tools/ctest-sweep.sh x payload -- jfr=0 rd=12    # extra keys for every run (they come after the defaults, so they win)
#
# Stopping it (Ctrl-C, TERM) stops the test under way too. It waits while less than 10 GB of memory is available, and while a
# game (Horizon or Minecraft) is open, however long, so a game left open does not fail the lasers after it.
set -u
trap 'kill 0' TERM INT
here="$(cd "$(dirname "$0")/.." && pwd)"
pre="${1:?ctest-sweep.sh PREFIX [LASER...] [-- key=value...]}"; shift
lasers=(); extra=()
while [ $# -gt 0 ]; do
  [ "$1" = "--" ] && { shift; extra=("$@"); break; }
  lasers+=("$1"); shift
done
# (every laser: Laser.ALL, in its order, read from Laser.java itself, so a new laser is never left out; tools/laser-keys.py prints it)
if [ ${#lasers[@]} -eq 0 ]; then
  mapfile -t lasers < <(python3 "$here/tools/laser-keys.py")
  [ ${#lasers[@]} -gt 0 ] || { echo "ctest-sweep: could not read Laser.ALL from Laser.java" >&2; exit 2; }
fi
cd "$here" || exit 2
mkdir -p build/ctest
under_gate() {
  local q=$1 n=0
  while [ -n "$q" ] && [ "$q" -gt 1 ] && [ $n -lt 40 ]; do
    tr '\0' ' ' < "/proc/$q/cmdline" 2>/dev/null | grep -qF "${ORBITAL_GATE:-/nogate.sh}" && return 0
    q=$(ps -o ppid= -p "$q" 2>/dev/null | tr -d ' '); n=$((n + 1))
  done
  return 1
}
game_open() {
  local p
  for p in $(timeout 10 pgrep -x horizon-client) $(timeout 10 pgrep -f '^[^ ]*java .*(net\.minecraft\.client\.main\.Main|KnotClient)'); do
    under_gate "$p" || return 0
  done
  return 1
}
for l in "${lasers[@]}"; do
  n="$pre-$l"
  # (the Supervolcano's land as the foundations round had it: its reach is past the default 420)
  more=(); [ "$l" = supervolcano ] && more=(land=620)
  t0=$(date +%s)
  while :; do
    while [ "$(free -g | awk '/^Mem:/ {print $7}')" -lt 10 ]; do echo "sweep: less than 10 GB available; waiting" >&2; sleep 30; done
    # (someone's game open (the owner's Horizon or Minecraft): ctest.sh would give up after 180 s, so wait here for it to close, as
    # long as it takes, without holding a slot; another agent's test on the card is not one: it runs under the card's gate,
    # which this run queues on)
    while game_open; do
      echo "sweep: $(date +%T) a game is open; waiting" >&2; sleep 60
    done
    while [ "$(cut -d. -f1 /proc/loadavg)" -ge 12 ]; do echo "sweep: $(date +%T) load $(cut -d' ' -f1 /proc/loadavg); waiting" >&2; sleep 60; done
    load=$(cut -d' ' -f1-3 /proc/loadavg)
    # (the second slot, waited on in the kernel's queue)
    flock "${ORBITAL_LOCK2:-build/ctest-sweep.lock}" tools/ctest.sh "$l" name="$n" terrain=1 end=1 rd=6 depth=0 jfr=1 times=10 \
      timeout=1500 "${more[@]}" "${extra[@]}" > "build/ctest/$n.out" 2>&1
    rc=$?
    # (3: ctest.sh found a game open after all, and gave up: try again once it is closed)
    [ "$rc" -eq 3 ] || break
  done
  echo "sweep: $n exit $rc in $(( $(date +%s) - t0 )) s (load average before: $load, after: $(cut -d' ' -f1-3 /proc/loadavg))" | tee -a "build/ctest/$pre.sweep.txt"
done
python3 tools/ctest-table.py "$pre" "${lasers[@]}"
