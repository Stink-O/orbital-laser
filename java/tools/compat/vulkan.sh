#!/usr/bin/env bash
# tools/compat/vulkan.sh   One run of all 25 lasers on the game's Vulkan backend (Video Settings > Graphics API: Vulkan), the bare
# game (no other mods), as a report: which fire, draw, log problems or crash. The port's effects are built for OpenGL (the shader
# builder stands aside under Vulkan, the wheel's plate says so: GraphicsApi), so this is to see what a player who picks Vulkan gets.
#
# The game folder is a copy of the test game folder (VULKAN_FROM: its world "New World", read only) with an
# empty mods folder and `preferredGraphicsBackend:"vulkan"`, at $ORBITAL_COMPAT/vulkan-run; tools/playtest.sh copies that
# over this checkout's run/ and plays tools/compat/vulkan-driver.sh in it, through the card's gate, a Java slot and capped.sh.
# It first waits for any Minecraft game already open (the owner's) to close, at most VULKAN_WAIT seconds (default 21600), checking its
# process by id; then runs once. Out: build/playtest/vulkan25/ (screenshots, drive.log, the game's log) and a table in
# $ORBITAL_COMPAT/results/vulkan-STAMP/summary.md.
set -u
here="$(cd "$(dirname "$0")/../.." && pwd)"
root="${ORBITAL_COMPAT:-$PWD/build/compat}"
src="${VULKAN_FROM:?set VULKAN_FROM to a test game folder}"
game="$root/vulkan-run"
out="$root/results/vulkan-$(date +%Y%m%d-%H%M%S)"
mkdir -p "$out" "$game"
rsync -a --delete --exclude logs --exclude crash-reports --exclude 'mods/*' --exclude 'config/iris*' --exclude 'config/sodium*' \
	--exclude 'config/DistantHorizons*' "$src/" "$game/"
mkdir -p "$game/mods"
if grep -q '^preferredGraphicsBackend:' "$game/options.txt"; then
	sed -i 's/^preferredGraphicsBackend:.*/preferredGraphicsBackend:"vulkan"/' "$game/options.txt"
else
	echo 'preferredGraphicsBackend:"vulkan"' >> "$game/options.txt"
fi

# (any Minecraft open: wait for it by its process id, never start beside it)
deadline=$(( $(date +%s) + ${VULKAN_WAIT:-21600} ))
while :; do
	pids=$(ps -C java -o pid=,args= | awk '/launch\.knot\.KnotClient|net\.minecraft\.client\.main\.Main|net\.neoforged\.(devlaunch|fml\.startup)/ {print $1}')
	[ -z "$pids" ] && break
	[ "$(date +%s)" -ge "$deadline" ] && { echo "Blocked: a Minecraft game is still open after ${VULKAN_WAIT:-21600} s: not run" | tee "$out/summary.md"; exit 3; }
	echo "$(date +%T) waiting for the open Minecraft game ($pids) to close"
	for p in $pids; do while kill -0 "$p" 2>/dev/null && [ "$(date +%s)" -lt "$deadline" ]; do sleep 30; done; done
done
while [ "$(cut -d. -f1 /proc/loadavg)" -ge 12 ]; do sleep 30; done

cd "$here" || exit 1
GATE_WAIT=1800 tools/playtest.sh vulkan25 tools/compat/vulkan-driver.sh from="$game" timeout=900 mem=16G settle=20
rc=$?
O="$here/build/playtest/vulkan25"
cp -rf "$O/." "$out/" 2>/dev/null
{
	echo "# The Vulkan run ($(date +%F), the playtest ended with $rc)"
	echo
	echo "Backend as the game logged it: $(grep -m1 -o -iE 'backend[^,]*(vulkan|opengl)[^,]*' "$O/logs/latest.log" 2>/dev/null || echo unknown)"
	echo
	echo "| laser | fired | screenshots | problems in the log while it ran |"
	echo "|---|---|---|---|"
	grep '^VULKAN ' "$O/drive.log" 2>/dev/null | sed -E 's/^VULKAN ([a-z]+): fired=([a-z]+) shots=([0-9]+) problems=(.*)$/| \1 | \2 | \3 | \4 |/'
	crash=$(ls "$here/run/crash-reports/"*.txt 2>/dev/null | tail -1)
	[ -n "$crash" ] && { echo; echo "Crash report: $crash"; }
} > "$out/summary.md"
cat "$out/summary.md"
exit $rc
