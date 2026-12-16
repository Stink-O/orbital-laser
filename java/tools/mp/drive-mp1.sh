# tools/mp/mptest.sh mp1 tools/mp/drive-mp1.sh: Plasma and the Nuke fired by A (an op) with B beside them; B (not an op) refused;
# then the server's rules opened to everyone and B's own Plasma, light and sound only (terrain stays ops').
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
place() { # pitch: how far down A and B look (25: ~90 blocks off, 8: ~280)
  rcon tp A $(mid $X) $Y $(mid $Z) -90 "$1"
  rcon tp B $(mid $X) $Y $(mid $((Z + 20))) -90 "$1"
  sleep 2
}
place 25
A command "orbital terrain on"
B command "orbital fire"
sleep 2

# --- Plasma, A ---
A command "orbital plasma"
ticks_reset
A command "orbital fire"
fired A || echo "plasma: A shows no strike"
fired B && echo "plasma: B shows the strike" || echo "plasma: B shows NO strike"
A state; B state
for t in 4 12 20; do wait_strike A $t; shot A plasma-$t; shot B plasma-$t; done
wait_strike A 25.5
ticks plasma
sleep 3
shot B plasma-after
shot A plasma-after

# --- the Nuke, A, from further off; B's place followed through its shockwave ---
place 8
A command "orbital nuke"
ticks_reset
A command "orbital fire"
fired A || echo "nuke: A shows no strike"
fired B && echo "nuke: B shows the strike" || echo "nuke: B shows NO strike"
A state; B state
b0=$(pos B); a0=$(pos A)
( for i in $(seq 1 160); do echo "$(date +%s.%N | cut -c1-14) A $(pos A) B $(pos B)"; sleep 0.25; done ) > "$O/nuke-places.txt" &
for t in 6 11.5 14 20; do wait_strike A $t; shot A nuke-$t; shot B nuke-$t; done
wait_strike A 40
ticks nuke
echo "nuke: A from $a0 to $(pos A); B from $b0 to $(pos B)"
A command "orbital stop"
sleep 4

# --- the rules: everyone may fire, terrain damage still ops' only; B fires a Plasma with its terrain on ---
printf 'fire=everyone\nterrain=ops\n' > "$O/server/config/orbital-server.properties"
rcon reload
sleep 3
place 25
B command "orbital terrain on"
B command "orbital plasma"
ticks_reset
B command "orbital fire"
fired B && echo "B's plasma: B shows its strike" || echo "B's plasma: B shows NO strike"
fired A && echo "B's plasma: A shows it" || echo "B's plasma: A shows NOTHING"
wait_strike B 12
shot B bplasma-12; shot A bplasma-12
wait_strike B 25.5
ticks bplasma
sleep 2
A state; B state
