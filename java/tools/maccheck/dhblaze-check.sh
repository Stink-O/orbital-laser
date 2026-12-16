#!/bin/bash
# dhblaze-check.sh [DH_JAR]   Every world warp joined to Distant Horizons' Blaze terrain shader (DhBlazeShaders, as DhBlazeWarp hands it
# to the game) and compiled with glslc as the game's GlslCompiler compiles a Blaze shader: shaderc, Vulkan 1.2, uniforms bound
# automatically. Prints OK or each failure. DH_JAR defaults to the one Gradle compiled against.
set -u
J="$(cd "$(dirname "$0")/../.." && pwd)"; cd "$J"
command -v glslc >/dev/null || { echo "dhblaze-check: no glslc (shaderc)"; exit 2; }
jar="${1:-$(find ~/.gradle/caches -name 'distanthorizons-*.jar' -path '*modrinth*' 2>/dev/null | sort | tail -1)}"
[ -f "$jar" ] || { echo "dhblaze-check: no Distant Horizons jar"; exit 2; }
out="$J/build/dhblaze-check"; rm -rf "$out"; mkdir -p "$out/classes" "$out/dh"
(cd "$out/dh" && unzip -q -o "$jar" 'assets/distanthorizons/shaders/terrain/blaze/*') || exit 2
javac -d "$out/classes" common/src/client/java/dev/orbital/client/warp/WarpShaders.java common/src/client/java/dev/orbital/client/warp/DhBlazeShaders.java \
  tools/maccheck/DhBlazeJoin.java || exit 2
java -cp "$out/classes" DhBlazeJoin "$out/dh/assets/distanthorizons/shaders/terrain/blaze" common/src/client/resources/assets/orbitallaser/shaders/warp "$out/glsl" >/dev/null || exit 2
bad=0
for f in "$out"/glsl/*; do
  stage=vert; [[ "$f" == *.frag ]] && stage=frag
  if ! e=$(glslc --target-env=vulkan1.2 -fauto-bind-uniforms -fshader-stage=$stage "$f" -o /dev/null 2>&1) || [ -n "$e" ]; then echo "$(basename "$f"): $e"; bad=1; fi
done
[ $bad = 0 ] && echo "OK ($(ls "$out/glsl" | wc -l) shaders)"; exit $bad
