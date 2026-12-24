# load-driver.sh   (sourced by tools/playtest-lib.sh)   what the game does while a laser loads: needs opts="-Dorbital.loadprobe=FILE".
# PICKS="a b c" the lasers picked one after another, each till it is built; QUICK="a b c d" picked 0.3 s apart; FIRST=laser fired
# straight after it is picked; BAKE=seconds of idling first, for BakeAhead. tools/sweep/load-table.py makes the table.
mark() { say loadmark "$*"; }
built() { for i in $(seq 1 1500); do $m state | grep -q "built $1\$" && return 0; sleep 0.1; done; echo "$1 not built"; }
say command "orbital terrain off"; built plasma
mark idle; sleep 8
[ "${BAKE:-0}" -gt 0 ] && { mark bake; sleep "$BAKE"; }
for l in ${PICKS-worldeater rod skybreak}; do mark "pick $l"; say command "orbital $l"; sleep 0.4; built "$l"; sleep 1.5; done
if [ -n "${QUICK-nuke tsunami colossi convergence}" ]; then
  mark "quick"; for l in ${QUICK-nuke tsunami colossi convergence}; do say command "orbital $l"; last=$l; sleep 0.3; done; built "$last"; sleep 1.5
fi
if [ "${QUALITY:-1}" = 1 ]; then
  mark "quality full"; say command "orbital quality full"; sleep 0.4; built "${last:-$l}"; sleep 1
  mark "quality fast"; say command "orbital quality fast"; sleep 0.4; built "${last:-$l}"; sleep 1
fi
if [ -n "${FIRST-supercell}" ]; then
  mark "first shot"; say command "orbital ${FIRST-supercell}"; say command "orbital fire"
  for i in $(seq 1 1500); do $m state | grep -q 'strikes none' || break; sleep 0.1; done; mark "strike"; sleep 5; say command "orbital stop"; sleep 1
fi
mark end; sleep 0.5; say quit
