#!/bin/sh
# tools/tests/check.sh [laser]   The headless strike tests, judged against the recorded leftovers (tools/tests/leftovers.tsv) rather
# than by the suite's own red or green: some lasers leave pieces every run, so the suite is red before any change. Exit 0 when no
# laser is worse than its baseline or fails anew (tools/tests/leftovers.py says which). Heavy: run it as docs/TESTING.md says
# (tools/capped.sh), e.g. `tools/capped.sh -m 14G -- tools/tests/check.sh`.
cd "$(dirname "$0")/../.." || exit 1
if [ -n "$1" ]; then ./gradlew runGameTest --offline -q -Plaser="$1"; else ./gradlew runGameTest --offline -q; fi
echo "(the suite itself exited $?: judged against the baseline below)"
python3 tools/tests/leftovers.py check build/tests/report.md
