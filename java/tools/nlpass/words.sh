#!/bin/bash
# words.sh DIR SEED DIST HILLS T...   The Naughty List's table and live words as `index value` files (tools/preview.py naughtylist). Compiles only what it needs.
set -e
here=$(cd "$(dirname "$0")" && pwd); src="$here/../../common/src/main/java"; o="${NLPASS_OUT:-$HOME/.cache/orbital-laser/nlpass}"
joml=$(find ~/.gradle ~/.m2 -name 'joml-1*.jar' ! -name '*sources*' 2>/dev/null | head -1)
mkdir -p "$o" "$1/t"
if [ -z "$(find "$o" -name NlPassWords.class -newer "$src/dev/orbital/naughtylist/NlTable.java" 2>/dev/null)" ] || [ -n "$(find "$src/dev/orbital/naughtylist" "$here" -name '*.java' -newer "$o/NlPassWords.class" 2>/dev/null)" ]; then
    javac -nowarn -d "$o" -cp "$joml" -implicit:class -sourcepath "$src" "$here/NlPassWords.java"
fi
java -Xmx1g -cp "$o:$joml" NlPassWords "$@"
