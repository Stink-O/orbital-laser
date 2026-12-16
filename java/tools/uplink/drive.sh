#!/bin/bash
# drive.sh OUTDIR PORT [GUISCALE]: drives a held client test through the wheel and the overlay, taking pictures
out="$1"; port="${2:-25611}"; gui="${3:-}"
# (the java/ folder this script is in)
J="$(cd "$(dirname "$0")/../.." && pwd)"
mkdir -p "$out"
mc() { "$J/tools/mcctl.py" --port "$port" "$@"; }
# (the client test's hold: wait for its scene to be built and held, or it moves the player and loads its own laser under us)
LOG="${LOG:-$(ls -td "$J"/build/ctest/*/ 2>/dev/null | head -1)run.log}"
for i in $(seq 1 900); do
  grep -q 'step: holding for tools/mcctl.py' "$LOG" 2>/dev/null && break
  [ -n "${NOWAIT:-}" ] && { s=$(mc state 2>/dev/null) && case "$s" in ok\ pos*) break;; esac; }
  sleep 3
done
echo "state: $(mc state)"
sleep 4
[ -n "$gui" ] && mc wheel gui "$gui"
mc command "time set 6000"; mc command "orbital terrain off"; mc command "orbital give"; mc command "orbital earthquake"; mc look -90 5
for i in $(seq 1 60); do case "$(mc state)" in *built\ earthquake*) break;; esac; sleep 1; done
sleep 5
echo "built: $(mc state)"
mc screenshot "$out/1-mark.png"
# the charge: the ring and the countdown (the strike then fires)
mc use on; sleep 0.42; mc screenshot "$out/2-ring.png"; sleep 0.45; mc screenshot "$out/2b-fired.png"; mc use off
sleep 0.6; echo "fired: $(mc state)"
# the wheel, a strike under way: STOP STRIKE
mc wheel; sleep 1.6; mc screenshot "$out/3-wheel-striking.png"
mc command "orbital stop"; sleep 1.2; mc screenshot "$out/3-wheel.png"
mc wheel point earthquake; sleep 1.5; mc screenshot "$out/4-earthquake-pointed.png"
mc wheel point colossi; sleep 1.5; mc screenshot "$out/5-colossi-pointed.png"
mc wheel class BEAMS; sleep 1.6; mc screenshot "$out/6-next-class.png"
mc wheel point planetkiller; sleep 1.5; mc screenshot "$out/6b-planetkiller.png"
mc wheel point mothership; sleep 1.8; mc screenshot "$out/8-mothership-rows.png"
mc wheel point downfall; sleep 1.8; mc screenshot "$out/10-downfall.png"
mc wheel point tsunami; sleep 1.8; mc screenshot "$out/11-tsunami.png"
mc wheel point fold; sleep 1.8; mc screenshot "$out/12-fold.png"
mc wheel point meteor; sleep 1.8; mc screenshot "$out/12b-meteor.png"
mc wheel point crystalbloom; sleep 1.8; mc screenshot "$out/12c-crystalbloom.png"
mc wheel settings; sleep 1.6; mc screenshot "$out/7-settings.png"
mc wheel back; sleep 1.2
# a pick: the wheel leaving over the game, then LOADING while its effects are built
mc wheel point nuke; sleep 1.8; mc screenshot "$out/9-nuke-rows.png"
mc wheel click nuke; sleep 0.18; mc screenshot "$out/13-leaving.png"
sleep 0.6; mc screenshot "$out/14-after-pick.png"; echo "after pick: $(mc state)"
# pressed while it loads: only a click, nothing fires
mc use on; sleep 0.5; mc screenshot "$out/15-pressed-loading.png"; sleep 0.9; echo "pressed while loading: $(mc state)"; mc use off
# the wheel while it loads: LOADING on the blade and the plate
mc wheel; sleep 1.4; mc screenshot "$out/15b-wheel-loading.png"; echo "wheel while loading: $(mc state)"; mc wheel close
for i in $(seq 1 90); do case "$(mc state)" in *built\ nuke*) break;; esac; sleep 1; done
sleep 1.5; echo "nuke built: $(mc state)"; mc screenshot "$out/15c-loaded.png"
# no target: at the sky
mc look -90 -89; sleep 0.4; mc use on; sleep 1.0; mc screenshot "$out/16-no-target.png"; mc use off
echo "no target: $(mc state)"
mc look -90 5; sleep 0.5
# real input (input.sh), then the end of the held game
[ -x "$J/tools/uplink/input.sh" ] && "$J/tools/uplink/input.sh" "$out" "$port"
[ -n "${NOQUIT:-}" ] || mc quit
