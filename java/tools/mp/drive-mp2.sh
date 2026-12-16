# tools/mp/mptest.sh mp2 tools/mp/drive-mp2.sh: the Nuke (its shove on B), the Earthquake (a world warp, the walk on a plate, its land through block edits) and
# the Unloading (its void carries the firer; it deletes whole chunks) fired by A (an op), B beside them.
rcon op A
rcon time set 6000
rcon weather clear
read -r x y z < <(pos A)
# (whole blocks, rounded down: ${x%.*} of -56.50 is -56, the block east of the player)
read -r X Y Z < <(python3 -c "import math,sys; x,y,z=map(float,sys.argv[1:]); print(math.floor(x), math.floor(y) + 40, math.floor(z))" "$x" "$y" "$z")
echo "spawn $x $y $z: platforms at y $Y"
# (one block each to stand on: a wider platform caught the view line of a player looking down, and the strike came down at their feet)
rcon setblock $X $((Y - 1)) $Z minecraft:stone
rcon setblock $X $((Y - 1)) $((Z + 20)) minecraft:stone
place() {
  rcon tp A $(mid $X) $Y $(mid $Z) -90 "$1"
  rcon tp B $(mid $X) $Y $(mid $((Z + 20))) -90 "$1"
  sleep 2
}
track() { ( for i in $(seq 1 "$2"); do echo "$(date +%s.%N | cut -c1-14) A $(pos A) B $(pos B)"; sleep 0.5; done ) > "$O/$1-places.txt" & }
A command "orbital terrain on"

# --- the Nuke, ~280 blocks off: its shove on B (and A) as its front goes by ---
place 8
A command "orbital nuke"
ticks_reset
A command "orbital fire"
fired A || echo "nuke: A shows no strike"
fired B && echo "nuke: B shows the strike" || echo "nuke: B shows NO strike"
A state; B state
track nuke 90
for t in 11.5 14 20; do wait_strike A $t; shot A nuke-$t; shot B nuke-$t; done
wait_strike A 40
ticks nuke
A state; B state
A command "orbital stop"
sleep 4

# --- the Earthquake ---
place 15
A command "orbital earthquake"
ticks_reset
A command "orbital fire"
fired A || echo "earthquake: A shows no strike"
fired B && echo "earthquake: B shows the strike" || echo "earthquake: B shows NO strike"
A state; B state
track earthquake 120
for t in 3 10 20 35; do wait_strike A $t; shot A eq-$t; shot B eq-$t; done
wait_strike A 49.5
ticks earthquake
sleep 4
shot A eq-after; shot B eq-after
A state; B state

# --- the Unloading ---
place 15
A command "orbital unloading"
ticks_reset
A command "orbital fire"
fired A || echo "unloading: A shows no strike"
fired B && echo "unloading: B shows the strike" || echo "unloading: B shows NO strike"
A state; B state
track unloading 110
for t in 5 15 25 35 44; do wait_strike A $t; shot A ul-$t; shot B ul-$t; done
wait_strike A 46
ticks unloading
sleep 3
A state; B state
