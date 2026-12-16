#!/bin/sh
# Runs the headless strike tests and prints the report's summary table. Usage: tools/tests/run.sh [laser]
cd "$(dirname "$0")/../.." || exit 1
if [ -n "$1" ]; then ./gradlew runGameTest --no-daemon -q -Plaser="$1"; else ./gradlew runGameTest --no-daemon -q; fi
status=$?
sed -n '1,/^## /p' build/tests/report.md | sed '$d'
exit $status
