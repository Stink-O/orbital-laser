say hud off
say command "orbital terrain on"
shots() { # laser, then clocks: waits through the freezes while its effects are built
  local l=$1; shift
  for t in "$@"; do until $m wait-strike "$t" 600 >/dev/null 2>&1; do sleep 1; done; say screenshot "$O/$l-$t.png"; done
  say state; say command "orbital stop"; sleep 5
}
say look -90 6; sleep 1; say screenshot "$O/worldeater-before.png"
say command "orbital worldeater"; say command "orbital fire"
shots worldeater 18 40.5 63 81
say look 90 6; sleep 1; say screenshot "$O/downfall-before.png"
say command "orbital downfall"; say command "orbital fire"
shots downfall 12.8 28.8 44.8 57.6
