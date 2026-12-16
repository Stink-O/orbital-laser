#!/usr/bin/env bash
# measure.sh DUMPDIR OUT.tsv NAME...   Each pipeline NAME's cold driver compile, in a process of its own (the driver's disk cache
# off), through the card's gate and a memory cap: its time and the process's resident memory before, at its peak, and after.
# DUMPDIR holds the driver's GLSL as ShaderWarmup wrote it (-Dorbital.warmup.dump=DIR): NAME.vert and NAME.frag.
set -u
here="$(cd "$(dirname "$0")" && pwd)"
dump="$1"; out="$2"; shift 2
bin="${GLCOMPILE:-$here/glcompile}"
[ -x "$bin" ] || cc -O2 -o "$bin" "$here/glcompile.c" -lEGL -lOpenGL -lpthread || exit 2
cmd=""
for n in "$@"; do
  cmd+="__GL_SHADER_DISK_CACHE=0 '$bin' '$dump/$n.vert' '$dump/$n.frag' | grep -v '^#' >> '$out'; "
done
GATE_TIMEOUT="${GATE_TIMEOUT:-180}" "${ORBITAL_GATE:-$here/../nogate.sh}" "glcompile" -- \
  "$here/../capped.sh" -m "${MEM:-10G}" -t "${GATE_TIMEOUT:-180}" -- bash -c "$cmd"
