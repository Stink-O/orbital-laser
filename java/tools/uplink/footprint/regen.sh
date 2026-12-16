#!/bin/sh
# Every laser's target view measured from its real land, in one go (README.md beside this):
#
#   tools/uplink/footprint/regen.sh [OUT_DIR] [LASER]
#
# 1. fires each laser (or just LASER) headless, terrain on, from due south at the wheel's YOU, seed 7, on a fresh land
#    (`./gradlew runGameTest -Pfootprint=1`, about 25 minutes for all), and keeps each land's columns before and after;
# 2. turns them into common/.../uplink/footprints-measured.txt (measure.py), with land maps and numbers;
# 3. runs the wheel's checks on it (FootprintMeasuredTest: clean outlines, fans that never fold, no frame dearer than
#    the old table's dearest) and draws every hub old and measured through the wheel's own code;
# 4. writes the side-by-side page (page.py) into OUT_DIR (default build/footprints).
#
# Gradle runs go through $ORBITAL_SLOT (if set) and capped.sh (docs/TESTING.md). The wheel draws the measured table by default;
# -Dorbital.footprints=old is Horizon's. Commit the regenerated footprints-measured.txt with the laser's change.
set -e
J=$(cd "$(dirname "$0")/../../.." && pwd)
OUT=${1:-$J/build/footprints}
LASER=$2
cd "$J"
SLOT=${SLOT:-${ORBITAL_SLOT:-env}}
mkdir -p "$OUT/lands" "$OUT/maps" "$OUT/hubs"
if [ -z "$SKIP_GAME" ]; then
	if [ -n "$LASER" ]; then
		"$SLOT" tools/capped.sh -m 14G -t 5400 ./gradlew runGameTest --no-daemon --offline --console=plain -Pfootprint=1 -Plaser="$LASER" $GAME_ARGS > "$OUT/game.log" 2>&1
	else
		"$SLOT" tools/capped.sh -m 14G -t 5400 ./gradlew runGameTest --no-daemon --offline --console=plain -Pfootprint=1 $GAME_ARGS > "$OUT/game.log" 2>&1
	fi
	cp build/tests/footprint-*.bin.gz "$OUT/lands/"
	cp build/tests/report.md "$OUT/lands/report.md"
fi
python3 tools/uplink/footprint/measure.py "$OUT/lands" --stats "$OUT/stats.json" --maps "$OUT/maps"
python3 tools/uplink/footprint/maps.py "$OUT/maps" common/src/main/resources/assets/orbitallaser/uplink/footprints-measured.txt "$OUT/maps"
python3 tools/uplink/footprint/compare.py tables common/src/main/resources/assets/orbitallaser/uplink/footprints.txt \
	common/src/main/resources/assets/orbitallaser/uplink/footprints-measured.txt --json "$OUT/compare.json"
FOOTPRINT_PICTURES="$OUT/hubs" "$SLOT" tools/capped.sh -m 6G -t 1200 ./gradlew :common:test --offline --no-daemon --console=plain \
	--tests 'dev.orbital.uplink.*' > "$OUT/test.log" 2>&1 || { echo "the wheel's checks failed: $OUT/test.log"; exit 1; }
cp build/footprint-cost.md "$OUT/cost.md"
# (the per-laser words on what varies and what changed, hand-written from the last measuring: edit them when it changes)
for f in vary.json notes.json round.json; do [ -f "$OUT/$f" ] || cp "tools/uplink/footprint/$f" "$OUT/"; done
python3 tools/uplink/footprint/page.py "$OUT"
echo "done: $OUT/index.html"
