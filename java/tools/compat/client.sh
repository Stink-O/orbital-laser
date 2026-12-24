#!/usr/bin/env bash
# tools/compat/client.sh [SET...]   The client test (tools/ctest.sh: the real game offscreen, on the card, through the gate) with
# each client set below, for one laser that draws through everything the mixins touch: the World Eater (its world warp on the
# game's or Sodium's terrain, its hold, its passes with the block atlas, Distant Horizons' far land warped with it). Each set is a
# fresh folder $ORBITAL_COMPAT/sets/client-SET/ of hash-checked jars from the harness's own folder (fetch.py); a set with a
# jar not fetched yet is skipped and listed. Results: $ORBITAL_COMPAT/results/STAMP/client-SET/ (ctest's report, the
# game's log, its mixin audit line), then summary.py.
#   LASER=worldeater  TIMES=4,12,24   which strike and moments
#   STAMP=...                         add to an earlier run's results
# Needs the card: never while the owner's game is open (ctest.sh and the gate refuse and wait). One set at a time.
set -u
here="$(cd "$(dirname "$0")/../.." && pwd)"
root="${ORBITAL_COMPAT:-$PWD/build/compat}"
lock="$here/tools/compat/mods.lock.tsv"
laser="${LASER:-worldeater}"
times="${TIMES:-4,12,24}"
stamp="${STAMP:-$(date +%Y%m%d-%H%M%S)}"
out="$root/results/$stamp"
mkdir -p "$out"

# SET: the slug@version jars it holds (Fabric API is the dev run's own)
declare -A SETS=(
	[bare]=""
	[sodium092]="sodium@mc26.3-0.9.2-fabric"
	[sodium094]="sodium@mc26.3-0.9.4-beta.2-fabric"
	[iris]="sodium@mc26.3-0.9.2-fabric iris@1.11.7+26.3-fabric"
	[dh334]="distanthorizons@3.3.4-26.3"
	[dh340]="distanthorizons@3.4.0-26.3"
	[kyle]="sodium@mc26.3-0.9.2-fabric iris@1.11.7+26.3-fabric distanthorizons@3.3.4-26.3"
	[kyle094]="sodium@mc26.3-0.9.4-beta.2-fabric iris@1.11.7+26.3-fabric distanthorizons@3.4.0-26.3"
	[immediatelyfast]="immediatelyfast@1.17.1+26.3-fabric"
	[entityculling]="entityculling@1.12.2"
	[voxy]="sodium@mc26.3-0.9.2-fabric voxy@0.2.20-beta"
)
ORDER=(bare sodium092 iris dh334 kyle sodium094 dh340 kyle094 immediatelyfast entityculling voxy)
[ $# -gt 0 ] && ORDER=("$@")

jar_of() { # slug version
	awk -F'\t' -v s="$1" -v v="$2" '!/^#/ && $1==s && $4==v {print $6; exit}' "$lock" | while read -r file; do
		p="$root/jars/$1/$2/$file"; [ -f "$p" ] && echo "$p"; done
}

for s in "${ORDER[@]}"; do
	set="$root/sets/client-$s"; rm -rf "$set"; mkdir -p "$set"; miss=""
	for sv in ${SETS[$s]}; do
		j=$(jar_of "${sv%@*}" "${sv#*@}"); if [ -n "$j" ]; then cp "$j" "$set/"; else miss="$miss $sv"; fi
	done
	dir="$out/client-$s"; mkdir -p "$dir"
	if [ -n "$miss" ]; then echo "== $s: not fetched:$miss (skipped)"; echo "not fetched:$miss" > "$dir/skipped"; continue; fi
	echo "== $s: ${SETS[$s]:-(no other mods)}"
	args=("$laser" "name=compat-$s" "times=$times")
	[ -n "${SETS[$s]}" ] && args+=("mods=$set")
	# (a Java slot, as every client test takes; ctest.sh queues at the card's gate itself and refuses beside an open Minecraft)
	slot="${ORBITAL_SLOT:-}"; [ -x "$slot" ] || slot=""
	( cd "$here" && ${slot:+"$slot"} tools/ctest.sh "${args[@]}" ) > "$dir/ctest.txt" 2>&1
	echo $? > "$dir/exit"
	cp -rf "$here/build/ctest/compat-$s/." "$dir/" 2>/dev/null
	echo "   exit $(cat "$dir/exit")"
done
echo "results: $out"
python3 "$here/tools/compat/summary.py" "$out" || true
