#!/bin/bash
# land.sh OUT KIND TIMES VIEW...   Pictures of the land the Naughty List leaves, without the game (NlLandView: FLAT, FOREST, HILLS or WATER;
# views top, over, up, player, crater, tree, foot or x,y,z,lx,ly,lz[,tangent of the half field]). Needs the common tests compiled once
# (./gradlew --offline :common:testClasses). JOPT: java's own options (-Dme=150,0,200 -Dseed=37 -Dhalf= -Dwide= -Dhigh=).
set -e
b="$(cd "$(dirname "$0")/../../common/build" && pwd)"
jars=$(find "$b/../../.gradle/loom-cache" ~/.gradle/caches/modules-2 -name '*.jar' ! -name '*sources*' \( -name 'minecraft-c*' -o -name 'joml-1*' -o -name 'slf4j-api-2*' -o -name 'logging-1*' -o -name 'guava-3*' -o -name 'gson-2*' -o -name 'fastutil-8*' -o -name 'log4j-*2.26*' -o -name 'datafixerupper*' -o -name 'brigadier*' \) | tr '\n' ':')
exec java -Xmx3g $JOPT -cp "$b/classes/java/test:$b/classes/java/main:$b/resources/main:$jars" dev.orbital.naughtylist.NlLandView "$@"
