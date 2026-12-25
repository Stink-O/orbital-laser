#!/bin/bash
# view.sh OUT.png W H T:CAM...   The Naughty List's cast in software (side, santa, back, front, deer, head, bomb, player). Compiles only its own few classes.
set -e
here=$(cd "$(dirname "$0")" && pwd); src="$here/../../common/src/main/java"; o="${NLVIEW_OUT:-$HOME/.cache/orbital-laser/nlview}"
joml=$(find ~/.gradle ~/.m2 -name 'joml-1*.jar' ! -name '*sources*' 2>/dev/null | head -1)
mkdir -p "$o"
javac -nowarn -d "$o" -cp "$joml" -sourcepath "$src" "$src"/dev/orbital/naughtylist/Nl{Clock,Geo,Beams,Model,Motion,Rig,Cast,Words,Debris}.java "$here"/*.java
java -Xmx2g -cp "$o:$joml" "${NLMAIN:-NlCastView}" "$@"
