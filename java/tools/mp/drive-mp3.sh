# tools/mp/mptest.sh mp3 tools/mp/drive-mp3.sh [loader=fabric]: the release-candidate fixes' multiplayer check (2026-12-08). A and B
# are both ops, each on a block of their own 40 over the spawn, 20 apart. In order:
#   1. the Plasma by A, light and sound only: both show it, to its end;
#   2. the Nuke by A, terrain on, on fresh land 280 off: both show it, its land goes in; B runs /orbital stop at 25 s;
#   3. the Fold by A, light and sound only: B leaves at 12 s (Esc, Disconnect, its game quit) and comes back mid-strike; both show it
#      to 40 s, then A stops it;
#   4. B gone, A fires the Planet Killer (light and sound): B joins 8 s after it started and shows it, in step with A's clock; to its end;
#   5. the Payload by B, light and sound only: A shows it, to its end.
# Each strike's clocks on both clients go to $O/clocks.txt; pictures at the moments named.
SAY() { echo "=== $*"; }
clock() { m "$(port "$1")" state 2>/dev/null | grep -o 'strikes [^ ]*' | head -1; }
# (the Fold's grid over the far land on that client: its programs and what it draws, `mcctl foldnative`)
far() { echo "  $1 far: $(m "$(port "$1")" foldnative 2>/dev/null | grep -o 'far on.*drawing [a-z]*' | cut -c1-240)"; }
both() { echo "$(date +%T.%3N) $1: A $(clock A) B $(clock B)" | tee -a "$O/clocks.txt"; }
ended() { # A|B SECONDS: until that client shows no strike
  local p; p=$(port "$1"); for i in $(seq 1 $(( $2 * 5 ))); do m "$p" state | grep -q 'strikes none' && return 0; sleep 0.2; done; return 1
}
rcon op A
rcon op B
rcon time set 6000
rcon gamerule advance_time false
rcon weather clear
read -r x y z < <(pos A)
read -r X Y Z < <(python3 -c "import math,sys; x,y,z=map(float,sys.argv[1:]); print(math.floor(x), math.floor(y) + 40, math.floor(z))" "$x" "$y" "$z")
echo "spawn $x $y $z: platforms at y $Y"
rcon setblock $X $((Y - 1)) $Z minecraft:stone
rcon setblock $X $((Y - 1)) $((Z + 20)) minecraft:stone
place() { # yaw pitch: both players look that way (pitch 25: ~90 blocks off, 8: ~280)
  rcon tp A $(mid $X) $Y $(mid $Z) "$1" "$2"
  rcon tp B $(mid $X) $Y $(mid $((Z + 20))) "$1" "$2"
  sleep 2
}
A command "orbital terrain off"; B command "orbital terrain off"

SAY "1 plasma by A"
place -90 25
A command "orbital plasma"
A command "orbital fire"
fired A && echo "plasma: A shows it" || echo "plasma: A shows NOTHING"
fired B && echo "plasma: B shows it" || echo "plasma: B shows NOTHING"
both plasma-start
for t in 4 12; do wait_strike A $t; both plasma-$t; shot A plasma-$t; shot B plasma-$t; done
ended A 60 && echo "plasma: A ended" || echo "plasma: A did NOT end"
ended B 10 && echo "plasma: B ended" || echo "plasma: B did NOT end"
both plasma-after

SAY "2 nuke by A, terrain on, B stops it"
place 0 8
A command "orbital terrain on"
A command "orbital nuke"
ticks_reset
A command "orbital fire"
fired A && echo "nuke: A shows it" || echo "nuke: A shows NOTHING"
fired B && echo "nuke: B shows it" || echo "nuke: B shows NOTHING"
both nuke-start
for t in 6 11.5 14 20; do wait_strike A $t; both nuke-$t; shot A nuke-$t; shot B nuke-$t; done
wait_strike A 25
B command "orbital stop"
ended A 10 && echo "nuke: A ended on B's stop" || echo "nuke: A did NOT end on B's stop"
ended B 10 && echo "nuke: B ended on its stop" || echo "nuke: B did NOT end on its stop"
both nuke-stopped
ticks nuke
sleep 4; shot A nuke-stopped; shot B nuke-stopped
A command "orbital terrain off"

SAY "3 fold by A, B leaves at 12 s and comes back"
place 180 10
A command "orbital fold"
A command "orbital fire"
fired A && echo "fold: A shows it" || echo "fold: A shows NOTHING"
fired B && echo "fold: B shows it" || echo "fold: B shows NOTHING"
both fold-start
wait_strike A 12; both fold-12; far A; far B; shot A fold-12; shot B fold-12
leave B
both fold-B-gone
rejoin B
both fold-B-back
rcon tp B $(mid $X) $Y $(mid $((Z + 20))) 180 10
sleep 3; both fold-B-back+3; far B
for t in 28 37; do wait_strike A $t; both fold-$t; shot A fold-$t; shot B fold-$t; done
wait_strike A 40
A command "orbital stop"
ended A 10 && echo "fold: A ended" || echo "fold: A did NOT end"
ended B 10 && echo "fold: B ended" || echo "fold: B did NOT end"
both fold-stopped
sleep 4; shot A fold-stopped; shot B fold-stopped

SAY "4 planet killer by A, B joins after it started"
leave B
place 90 8
A command "orbital planetkiller"
A command "orbital fire"
fired A && echo "planetkiller: A shows it" || echo "planetkiller: A shows NOTHING"
both pk-start
wait_strike A 8
rejoin B
rcon tp B $(mid $X) $Y $(mid $((Z + 20))) 90 8
sleep 3
both pk-B-joined
m "$PB" state | grep -q 'strikes none' && echo "planetkiller: B joined and shows NOTHING" || echo "planetkiller: B joined and shows it"
for t in 20 30; do wait_strike A $t; both pk-$t; shot A pk-$t; shot B pk-$t; done
ended A 120 && echo "planetkiller: A ended" || echo "planetkiller: A did NOT end"
ended B 10 && echo "planetkiller: B ended" || echo "planetkiller: B did NOT end"
both pk-after

SAY "5 payload by B"
place -90 25
B command "orbital payload"
B command "orbital fire"
fired B && echo "payload: B shows it" || echo "payload: B shows NOTHING"
fired A && echo "payload: A shows it" || echo "payload: A shows NOTHING"
both payload-start
for t in 10 18; do wait_strike B $t; both payload-$t; shot A payload-$t; shot B payload-$t; done
ended B 90 && echo "payload: B ended" || echo "payload: B did NOT end"
ended A 10 && echo "payload: A ended" || echo "payload: A did NOT end"
both payload-after
A state; B state
