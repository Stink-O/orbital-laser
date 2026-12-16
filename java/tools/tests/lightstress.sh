#!/usr/bin/env bash
# tools/tests/lightstress.sh LABEL MODE [GRADLE ARGS...]   One run of the light thread's crash test (docs/light-crash.md): the server game test
# `LightStressTests` in MODE (race, stress or plain), capped and nice'd, its game log, crash report and the summary lines kept in
# build/lightstress/LABEL/ (LIGHTSTRESS_OUT changes the folder). Extra arguments go to Gradle: -Porbital.edit.propagate=vanilla,
# -Porbital.lightguard=off, -Porbital.test.lightstress.rounds=N, -Porbital.test.lightstress.seed=N, -Pextramods=DIR ...
# Exit code: the game test's (a crash of the light thread ends the game: its crash report is in LABEL/crash-reports and "CRASH" is in LABEL/summary.txt).
# Wrap it in `flock build/java-build.lock` as every Gradle run (docs/TESTING.md, "Running anything heavy"): it takes no slot itself.
set -u
here="$(cd "$(dirname "$0")/../.." && pwd)"
label="${1:?label}"; mode="${2:?mode}"; shift 2
out="${LIGHTSTRESS_OUT:-$here/build/lightstress}/$label"
rm -rf "$out"; mkdir -p "$out"
cd "$here" || exit 2
rm -rf build/run/gameTest/crash-reports
nice -n 10 tools/capped.sh -m 14G -t "${LIGHTSTRESS_SECONDS:-2400}" -- ./gradlew runGameTest --offline --console=plain \
	-Pgametest=orbital-test:light_stress_tests_run -Porbital.test.lightstress="$mode" "$@" 2>&1 | head -c "${LIGHTSTRESS_LOG_BYTES:-200000000}" > "$out/gradle.txt"
rc=${PIPESTATUS[0]}
echo $rc > "$out/exit"
head -c "${LIGHTSTRESS_LOG_BYTES:-200000000}" build/run/gameTest/logs/latest.log > "$out/latest.log" 2>/dev/null
cp -rf build/run/gameTest/crash-reports "$out/" 2>/dev/null
cp -f build/run/gameTest/hs_err_pid*.log "$out/" 2>/dev/null
{
	echo "label $label mode $mode args $*"
	echo "exit $rc"
	if ls "$out"/crash-reports/*.txt >/dev/null 2>&1; then
		echo "CRASH: $(grep -h -m1 -E 'Description|NullPointer' "$out"/crash-reports/*.txt | head -2 | tr '\n' ' ')"
		grep -h -m1 -A3 'java.lang.NullPointerException' "$out"/crash-reports/*.txt | head -4
	fi
	grep -h 'lightstress:' "$out/latest.log" 2>/dev/null | tail -4
	grep -h -E 'light engine:|light guard|light oracle' "$out/latest.log" 2>/dev/null | tail -6
} > "$out/summary.txt"
cat "$out/summary.txt"
exit $rc
