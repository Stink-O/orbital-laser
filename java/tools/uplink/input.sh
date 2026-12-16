#!/bin/bash
# input.sh OUTDIR PORT: the wheel driven with real input (the game's own mouse and keyboard handlers, through mcctl.py's mouse,
# press, scroll, key and type), every step's wheel state written to OUTDIR/input.txt, a few pictures; then the settings file
out="$1"; port="${2:-25611}"
# (the java/ folder this script is in)
J="$(cd "$(dirname "$0")/../.." && pwd)"
mc() { "$J/tools/mcctl.py" --port "$port" "$@"; }
log="$out/input.txt"; : > "$log"
st() { echo "[$1] $(mc wheel state)" | tee -a "$log"; }
at() { mc wheel where "$@" | sed -n 's/^ok //p'; }
go() { local p; p=$(at "$@"); [ -n "$p" ] || { echo "  (no $*)" | tee -a "$log"; return 1; }; mc mouse $p >/dev/null; sleep 0.25; }
clk() { go "$@" && mc press left >/dev/null; sleep 0.5; }
mc wheel close; sleep 0.5; mc look -90 5; sleep 0.3
st start
mc key r; sleep 1.5; st "key r (opens)"
mc wheel hits | tr '|' '\n' >> "$log"
mc key right; sleep 0.9; st "key right"
mc key left; sleep 0.9; st "key left"
mc scroll -1; sleep 0.9; st "scroll -1"
mc scroll 1; sleep 0.9; st "scroll 1"
mc press right; sleep 0.9; st "right-click"
clk 'Arrow[dir=-1]'; sleep 0.6; st "click arrow left"
mc wheel class EARTH; sleep 1.2
go colossi; sleep 0.8; st "hover colossi"; mc screenshot "$out/in-1-hover-colossi.png"
mc mouse 5 5; sleep 0.8; st "mouse to a corner"
clk Terrain; st "click TERRAIN DAMAGE"
clk Terrain; st "click TERRAIN DAMAGE again"
clk Settings; sleep 1.0; st "click SETTINGS"; mc screenshot "$out/in-2-settings.png"
clk 'SheetQuality[q=0]'; st "click QUALITY FULL"
clk 'SheetQuality[q=1]'; st "click QUALITY FAST"
clk 'SheetPanel[on=false]'; st "click HUD PANEL (SHOW LOADED LASER) OFF"
clk 'SheetPanel[on=true]'; st "click HUD PANEL (SHOW LOADED LASER) ON"
clk 'SheetTerrain[on=true]'; st "click sheet TERRAIN ON"
clk 'SheetTerrain[on=false]'; st "click sheet TERRAIN OFF"
p=$(at FlyBar 0.5); mc mouse $p; sleep 0.2; mc press left; sleep 0.5; st "click FLY bar at half"
clk FlyField; st "click FLY field"
mc key backspace; mc key backspace; mc key backspace; mc key backspace; mc key backspace; mc type 7; sleep 0.3; st "typed 7"
mc screenshot "$out/in-3-typing-fly.png"
mc key enter; sleep 0.4; st "enter"
clk SeedField; st "click SEED field"; mc type 123; sleep 0.3; st "typed 123"
mc key enter; sleep 0.4; st "enter"
clk 'SeedLock[on=false]'; st "click RANDOM"
clk 'SeedLock[on=true]'; st "click LOCKED"
clk SeedField; mc type 45; sleep 0.2; clk 'SheetQuality[q=1]'; st "typed 45 then clicked away"
clk Back; sleep 0.9; st "click BACK"
mc key escape; sleep 0.4; st "escape (closes)"; sleep 1.5; st "after leaving"
mc key r; sleep 1.2; st "key r (opens)"
mc key r; sleep 0.4; st "key r again (closes)"; sleep 1.5
mc key r; sleep 1.5; mc wheel class EARTH; sleep 1.2
clk colossi; sleep 0.3; st "click colossi's blade (loads it)"; sleep 1.5; st "after"
# the /orbital commands still set what the wheel shows
for c in "orbital terrain on" "orbital quality full" "orbital hud off" "orbital flyspeed 3" "orbital payloadsound alt" "orbital terrain off" "orbital quality fast" "orbital hud on" "orbital flyspeed reset" "orbital payloadsound main" "orbital earthquake"; do
  mc command "$c" >/dev/null; sleep 0.5; st "/$c"
done
echo "--- config/orbital.txt" >> "$log"
cat "$J/build/run/clientGameTest/config/orbital.txt" >> "$log" 2>/dev/null || find "$J/build/run" -name orbital.txt -newer "$log" 2>/dev/null >> "$log"
