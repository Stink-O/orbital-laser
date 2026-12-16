# tools/mp/mptest.sh mp4 tools/mp/drive-mp4.sh [loader=fabric]: the Fold seen by a player who did not fire it (rc-fix 2026-12-08). A (an
# op) fires the Fold, light and sound only; B, beside A with another laser loaded (the Plasma), watches. Pictures from both at 12, 20,
# 28 and 37 s, and what each client's Fold grid over the far land is doing (`foldnative`: its programs, whether it draws), then A stops it.
clock() { m "$(port "$1")" state 2>/dev/null | grep -o 'strikes [^ ]*' | head -1; }
both() { echo "$(date +%T.%3N) $1: A $(clock A) B $(clock B)"; }
far() { m "$(port "$1")" foldnative 2>/dev/null | grep -o 'far on.*drawing [a-z]*\( horizon [a-z]*\)\?' | cut -c1-260; }
rcon op A
rcon time set 6000
rcon gamerule advance_time false
rcon weather clear
read -r x y z < <(pos A)
read -r X Y Z < <(python3 -c "import math,sys; x,y,z=map(float,sys.argv[1:]); print(math.floor(x), math.floor(y) + 40, math.floor(z))" "$x" "$y" "$z")
rcon setblock $X $((Y - 1)) $Z minecraft:stone
rcon setblock $((X + 20)) $((Y - 1)) $Z minecraft:stone
rcon tp A $(mid $X) $Y $(mid $Z) 180 10
rcon tp B $(mid $((X + 20))) $Y $(mid $Z) 180 10
sleep 2
A command "orbital terrain off"
B command "orbital plasma"
A command "orbital fold"
A command "orbital fire"
fired A && echo "fold: A shows it" || echo "fold: A shows NOTHING"
fired B && echo "fold: B shows it" || echo "fold: B shows NOTHING"
for t in 12 20 28 37; do
  wait_strike A $t; both fold-$t
  echo "  A far: $(far A)"; echo "  B far: $(far B)"
  shot A fold-$t; shot B fold-$t
done
A command "orbital stop"
sleep 3; both stopped
A state; B state
