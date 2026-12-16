#!/usr/bin/env bash
# tools/compat/server.sh [SLUG...]   The headless server game test (CPU only, no card) with each server mod of
# tools/compat/mods.lock.tsv alone, and once bare, for each of LASERS (default: nuke supervolcano earthquake). Each run: a fresh
# set folder $ORBITAL_COMPAT/sets/server-SLUG/ holding that mod's jar and the projects it requires (from the harness's own
# folder, fetch.py's, hash-checked there; Fabric API is the dev run's own), handed to `./gradlew runGameTest -Pextramods=DIR
# -Plaser=L` (fabric/build.gradle copies it into the run's fresh mods folder). What each run left goes to
# $ORBITAL_COMPAT/results/STAMP/SLUG/LASER/ (report.md, the game's log, Gradle's output, the exit code); summary.py makes
# the table. A mod not fetched yet is listed as such and skipped.
#   LASERS="nuke supervolcano earthquake"   the strike tests to run with each
#   STAMP=...                               add to an earlier run's results instead of a new folder
#   GAMEJVM="-Xmx4G"                        more JVM flags for the game (fabric/build.gradle's -Pgamejvm)
# Heavy: each run takes a Gradle slot ($ORBITAL_SLOT, if set) and is capped (capped.sh). Run from java/ (or anywhere: it finds it).
set -u
here="$(cd "$(dirname "$0")/../.." && pwd)"
root="${ORBITAL_COMPAT:-$PWD/build/compat}"
lock="$here/tools/compat/mods.lock.tsv"
lasers="${LASERS:-nuke supervolcano earthquake}"
stamp="${STAMP:-$(date +%Y%m%d-%H%M%S)}"
out="$root/results/$stamp"
mkdir -p "$out"
slot="${ORBITAL_SLOT:-}"
[ -x "$slot" ] || slot=""

# the server mods with a version, from the lock: slug version file requires
mods=$(awk -F'\t' '!/^#/ && $2=="server" && $4!="none" && $1!="slug" {print $1"\t"$4"\t"$6"\t"$10}' "$lock")
want=("$@")
picked() { [ ${#want[@]} -eq 0 ] && return 0; for w in "${want[@]}"; do [ "$w" = "$1" ] && return 0; done; return 1; }
jar_of() { # slug [version]: the hash-checked jar's path, or nothing
	awk -F'\t' -v s="$1" -v v="${2:-}" '!/^#/ && $1==s && (v=="" || $4==v) && $4!="none" {print $4"\t"$6; exit}' "$lock" | while IFS=$'\t' read -r ver file; do
		p="$root/jars/$1/$ver/$file"; [ -f "$p" ] && echo "$p"; done
}

run_one() { # name setdir laser
	local name="$1" set="$2" laser="$3" dir="$out/$1/$3"
	mkdir -p "$dir"
	if [ "$(awk '{print $1}' /proc/loadavg | cut -d. -f1)" -ge 12 ]; then
		echo "   load over 12: waiting"; while [ "$(awk '{print $1}' /proc/loadavg | cut -d. -f1)" -ge 12 ]; do sleep 30; done
	fi
	local extra=()
	[ -n "$set" ] && extra+=("-Pextramods=$set")
	[ -n "${GAMEJVM:-}" ] && extra+=("-Pgamejvm=$GAMEJVM")
	echo "== $name: $laser"
	( cd "$here" && ${slot:+"$slot"} tools/capped.sh -m 14G -t 2400 -- ./gradlew runGameTest --offline --console=plain -Plaser="$laser" "${extra[@]}" ) > "$dir/gradle.txt" 2>&1
	echo $? > "$dir/exit"
	cp -f "$here/build/tests/report.md" "$dir/report.md" 2>/dev/null
	cp -f "$here/build/run/gameTest/logs/latest.log" "$dir/latest.log" 2>/dev/null
	ls "$here/build/run/gameTest/mods" > "$dir/mods.txt" 2>/dev/null
	cp -f "$here"/build/run/gameTest/hs_err_pid*.log "$dir/" 2>/dev/null
	cp -rf "$here/build/run/gameTest/crash-reports" "$dir/" 2>/dev/null
	echo "   exit $(cat "$dir/exit"); $(grep -m1 -E '^\| '"$laser"' ' "$dir/report.md" 2>/dev/null || echo 'no report')"
}

if picked bare; then
	for l in $lasers; do run_one bare "" "$l"; done
fi
while IFS=$'\t' read -r slug ver file req; do
	[ -n "$slug" ] || continue
	picked "$slug" || continue
	jar="$root/jars/$slug/$ver/$file"
	if [ ! -f "$jar" ]; then
		echo "== $slug $ver: not fetched (tools/compat/fetch.py --approved $slug, once downloads are approved): skipped"
		mkdir -p "$out/$slug"; echo "not fetched" > "$out/$slug/skipped"; continue
	fi
	set="$root/sets/server-$slug"
	rm -rf "$set"; mkdir -p "$set"
	cp "$jar" "$set/"
	for r in ${req//,/ }; do
		[ "$r" = "-" ] || [ "$r" = "fabric-api" ] && continue # (the dev run's own Fabric API)
		rj=$(jar_of "$r"); [ -n "$rj" ] && cp "$rj" "$set/" || echo "   needs $r, not fetched"
	done
	for l in $lasers; do run_one "$slug" "$set" "$l"; done
done <<< "$mods"
echo "results: $out"
python3 "$here/tools/compat/summary.py" "$out" || true
