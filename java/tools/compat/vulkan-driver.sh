# A playtest.sh driver (tools/compat/vulkan.sh starts it): every laser once on the game's Vulkan backend, terrain off, fired at
# what the player looks at, two screenshots each (at T1 and T2 of the strike's clock), stopped at T2 + 1. Between lasers the game's
# state and the log's newest problem lines go to the drive log, marked `VULKAN laser:` so vulkan.sh can table them.
#   LASERS="a b c"  T1=5 T2=15   which, and when
say hud off
say command "orbital terrain off"
say look 0 25
t1=${T1:-5}; t2=${T2:-15}
for l in ${LASERS:-plasma godly blackhole meteor mothership downfall planetkiller crystalbloom sinkhole payload nuke rod supercell hurricane fold supervolcano tsunami skybreak carpetbomb worldeater convergence earthquake sixstars colossi unloading}; do
  before=$(wc -l < "$RUN/logs/latest.log")
  if fire "$l" $((t2 + 1)) "$t1" "$t2"; then fired=yes; else fired=no; fi
  probs=$(tail -n +"$((before + 1))" "$RUN/logs/latest.log" | grep -E 'WARN|ERROR|Exception' | grep -v -E 'Can.t keep up' | head -3 | tr '\n' ' ' | cut -c1-400)
  echo "VULKAN $l: fired=$fired shots=$(ls "$O/$l-"*.png 2>/dev/null | wc -l) problems=${probs:-none}"
done
