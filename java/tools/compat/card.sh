#!/usr/bin/env bash
# tools/compat/card.sh [SET...]   Everything of the harness that needs the card, queued: waits for an open Minecraft (the owner's) to
# close (by its process id, at most CARD_WAIT seconds, default 21600), then the client sets (default: every set whose jars are
# fetched), then the Vulkan run of all 25 lasers in three short batches. Each step is one short card job, through the card's gate
# and a Java slot itself, so other agents' jobs get the card between them. Results under $ORBITAL_COMPAT/results/.
set -u
here="$(cd "$(dirname "$0")/../.." && pwd)"
deadline=$(( $(date +%s) + ${CARD_WAIT:-21600} ))
# (before each job: no Minecraft open, the owner's or another agent's, and the load under 12)
quiet() {
	while :; do
		pids=$(ps -C java -o pid=,args= | awk '/launch\.knot\.KnotClient|net\.minecraft\.client\.main\.Main|net\.neoforged\.(devlaunch|fml\.startup)/ {print $1}')
		[ -z "$pids" ] && break
		[ "$(date +%s)" -ge "$deadline" ] && { echo "Blocked: a Minecraft game is still open after ${CARD_WAIT:-21600} s: stopping here"; exit 3; }
		echo "$(date +%T) waiting for the open Minecraft game ($pids) to close"
		for p in $pids; do while kill -0 "$p" 2>/dev/null && [ "$(date +%s)" -lt "$deadline" ]; do sleep 20; done; done
		sleep 45 # (a game just closed: the gate keeps its own quiet gap too)
	done
	while [ "$(cut -d. -f1 /proc/loadavg)" -ge 12 ]; do sleep 30; done
}
sets=("$@"); [ ${#sets[@]} -gt 0 ] || sets=(bare sodium092 iris dh334 kyle sodium094 immediatelyfast entityculling voxy)
export STAMP="${STAMP:-$(date +%Y%m%d-%H%M%S)}"
for s in "${sets[@]}"; do quiet; "$here/tools/compat/client.sh" "$s"; done
for batch in "plasma godly blackhole meteor mothership downfall planetkiller crystalbloom" \
	"sinkhole payload nuke rod supercell hurricane fold supervolcano" "tsunami skybreak carpetbomb worldeater convergence earthquake sixstars colossi unloading"; do
	quiet; LASERS="$batch" VULKAN_WAIT=600 "$here/tools/compat/vulkan.sh"
done
