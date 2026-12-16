#!/usr/bin/env bash
# nogate.sh NAME -- COMMAND...   Runs COMMAND as it is: the stand-in for a graphics-card gate.
#
# The test scripts (ctest.sh, playtest.sh, mp/mptest.sh, glcompile/measure.sh) run their card jobs through a gate, a wrapper that
# lets one job at a time use the graphics card. Set ORBITAL_GATE to your own (same calling convention: a job name, `--`, the
# command); without one, this runs the command directly. ORBITAL_SLOT, if set, is a command put in front of a heavy Gradle job
# (e.g. one that takes a lock so two never run at once); unset, nothing is.
[ "$#" -ge 2 ] || { echo "usage: nogate.sh NAME -- COMMAND..." >&2; exit 2; }
shift
[ "${1:-}" = "--" ] && shift
exec "$@"
