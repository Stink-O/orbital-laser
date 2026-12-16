#!/usr/bin/env bash
# tools/maccheck/run.sh [OUT]   Every pipeline the port builds, as a Mac's OpenGL would be handed it, compiled and linked on Mesa set
# up as a Mac's OpenGL 4.1 core (llvmpipe, the CPU: no graphics card, so no gate). What it checks:
#   1. the driver's GLSL of each pipeline, made as Minecraft 26.3 makes it (MacGlTranslate.java: shaderc, then SPIRV-Cross with
#      GlPipelineRecompiler's options and renames), and that each fragment input has a vertex output of its NAME (Apple's GL links
#      them by name, whatever their locations): every strike pass with post/strike.vsh, the debris, the Orrery's boxes and rubble (core/orblocks,
#      its ORBOX and ORPIECE halves), two of the game's own as a
#      control, and every world warp variant WarpDump writes (Fold and World Eater, the game's and Sodium's terrain);
#   2. Distant Horizons' terrain program with each warp joined (WarpShaders.dhVertex/dhFragment, as DhWarp hands it to the driver);
#   3. each compiled and linked by Mesa as OpenGL 4.1 core, GLSL 4.10 (mesalink.c);
#   4. what texelFetch reads from an integer table through the game's NEAREST sampler and through ExactSampler's (intfetch.c).
# What it can't: Apple's own compiler, its limits and bugs, and how it draws. And the depth range: the game draws a Mac's depth in
# OpenGL's -1..1 (no ARB_clip_control); common/src/test/java/dev/orbital/DepthRangeTest.java checks the passes' side of that.
# Needs Gradle's caches (the game's jar, Sodium's, Distant Horizons', LWJGL's), cc, Mesa's EGL. Output in OUT (default
# build/maccheck). Exit 1 if anything fails.
set -u
here="$(cd "$(dirname "$0")/../.." && pwd)"
out="${1:-$here/build/maccheck}"
mkdir -p "$out"
cache="$HOME/.gradle/caches"
game=$(find "$cache/neoformruntime/artifacts" -name 'minecraft_26.3_client.jar' 2>/dev/null | head -1)
[ -n "$game" ] || game=$(find "$cache" -name 'minecraft-clientonly*26.3*.jar' 2>/dev/null | head -1)
sodium=$(find "$cache/modules-2" -name 'sodium-mc26.3-*-fabric.jar' | head -1)
dh=$(find "$cache/modules-2" -name 'distanthorizons-*26.3.jar' | head -1)
cp=$(find "$cache/modules-2/files-2.1/org.lwjgl" \( -path '*lwjgl/3.4.3*' -o -path '*lwjgl-shaderc/3.4.3*' -o -path '*lwjgl-spvc/3.4.3*' \) -name '*.jar' \
	| grep -v -E 'sources|javadoc|natives-(windows|macos|linux-arm|freebsd)' | paste -sd:)
assets="$out/assets"
mkdir -p "$assets"
(cd "$assets" && unzip -oq "$game" 'assets/minecraft/shaders/*' && unzip -oq "$sodium" 'assets/sodium/shaders/*' \
	&& unzip -oq "$dh" 'assets/distanthorizons/shaders/terrain/gl/*') || { echo "could not unzip the game's, Sodium's or Distant Horizons' shaders"; exit 2; }
cd "$here"
sh=common/src/client/resources/assets/orbitallaser/shaders
v=$assets/assets/minecraft/shaders/core
pairs=("vanilla_blit=$v/screenquad.vsh,$v/blit_screen.fsh" "vanilla_block=$v/block.vsh,$v/block.fsh" "debris=$sh/core/debris.vsh,$sh/core/debris.fsh"
	"orbox=$sh/core/orblocks.vsh,$sh/core/orblocks.fsh,ORBOX" "orpiece=$sh/core/orblocks.vsh,$sh/core/orblocks.fsh,ORPIECE")
for f in "$sh"/post/*.fsh; do n=$(basename "$f" .fsh); pairs+=("$n=$sh/post/strike.vsh,$f"); done
# (the world warp's variants, flattened)
mkdir -p "$out/classes" "$out/warpsrc"
javac -d "$out/classes" common/src/client/java/dev/orbital/client/warp/WarpShaders.java tools/WarpDump.java tools/maccheck/DhJoin.java || exit 2
java -cp "$out/classes" WarpDump "$assets/assets" "$out/warpsrc" >/dev/null || exit 2
for n in $(ls "$out/warpsrc" | sed 's/\.[fv]sh$//' | sort -u); do pairs+=("$n=$out/warpsrc/$n.vsh,$out/warpsrc/$n.fsh"); done
bad=0
echo "== the driver's GLSL, as the game makes it, and the stages' names"
java --enable-native-access=ALL-UNNAMED -Xmx2g -cp "$cp" tools/maccheck/MacGlTranslate.java "$assets" "$out/glsl" "${pairs[@]}" 2>/dev/null | tee "$out/translate.txt" | grep -v '^OK' || true
grep -q -v '^OK' "$out/translate.txt" && bad=1
echo "   $(grep -c '^OK' "$out/translate.txt") pipelines translated, names matching"
# (Distant Horizons' terrain with each warp joined: plain GLSL, handed to the driver as it is)
java -cp "$out/classes" DhJoin "$assets/assets/distanthorizons/shaders/terrain/gl" "$sh/warp" "$out/glsl" >/dev/null || exit 2
cc -O2 -o "$out/mesalink" tools/maccheck/mesalink.c -lEGL -lOpenGL || exit 2
names=$(ls "$out/glsl"/*.frag | xargs -n1 basename | sed 's/\.frag$//' | tr '\n' ' ')
echo "== compiled and linked on Mesa as OpenGL 4.1 core"
# (Mesa's EGL only, never the card's; 4.1 core and GLSL 4.10 as a Mac's; no clip control, as a Mac has none)
__EGL_VENDOR_LIBRARY_FILENAMES=/usr/share/glvnd/egl_vendor.d/50_mesa.json MESA_GL_VERSION_OVERRIDE=4.1 MESA_GLSL_VERSION_OVERRIDE=410 \
	MESA_EXTENSION_OVERRIDE=-GL_ARB_clip_control LP_NUM_THREADS=2 \
	"$here/tools/capped.sh" -m 8G -t 1800 -- "$out/mesalink" "$out/glsl" $names > "$out/link.txt" 2>&1 || bad=1
head -1 "$out/link.txt"
grep -v -E '^(OK|#)' "$out/link.txt" || true
echo "   $(grep -c '^OK' "$out/link.txt") of $(echo $names | wc -w) programs link"
echo "== texelFetch from the port's tables through the game's NEAREST sampler and the exact one (ExactSampler), on Mesa"
cc -O2 -o "$out/intfetch" tools/maccheck/intfetch.c -lEGL -lOpenGL || exit 2
__EGL_VENDOR_LIBRARY_FILENAMES=/usr/share/glvnd/egl_vendor.d/50_mesa.json "$out/intfetch" | tee "$out/intfetch.txt"
grep -q 'plain GL_NEAREST.*WRONG' "$out/intfetch.txt" && bad=1
exit $bad
