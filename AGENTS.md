# Notes for AI agents

**Working on the Java version (Fabric and NeoForge)?** It is all in `java/`: read [java/AGENTS.md](java/AGENTS.md)
instead. This file is for the Horizon version, which is everything outside `java/`.

You've been asked to set up or work on **Orbital Laser**, a mod for Horizon (the
Rust rewrite of Minecraft Java). It runs on a Horizon fork that adds the mod capabilities it needs:
[Stink-O/horizon, branch `mod-api-input-ui-render-world`](https://github.com/Stink-O/horizon/tree/mod-api-input-ui-render-world).
HORIZON.md is the user-facing guide and the full copy-paste setup prompt is in
[HORIZON.md](HORIZON.md#set-it-up-with-an-ai-agent); [docs/HOW-IT-WORKS.md](docs/HOW-IT-WORKS.md) has the detail (every
laser, command, capability and timing). This file is the short, factual version for you.

## Ground rules

- **A strike is destructive and permanent.** It flattens everything above ground within ~44 blocks (52 for the black hole), digs a ~60-block
  crater and a shaft to bedrock, and kills every mob and dropped item within 40 blocks (not players). The Meteor Storm is far bigger:
  craters across 120 blocks round the target, then everything above ground flattened out to 100, a ~125-block crater,
  the land charred to 135, rubble out to 250 and every mob within 130 killed. The Mothership vaporises out to 34 blocks, digs a
  22-block crater, a shaft and a 100-block trench, and force-loads those chunks while it works. The Downfall buries a
  kilometre-long wreck at least 360 blocks in front of the player, crushes the land under its whole length, heaps
  berms along it and leaves the black hole's crater (arms out to 150 blocks) and a shaft; its crushing carries on for
  up to a minute after the strike. The Planet Killer is the biggest: it flattens out to 340 blocks, digs a crater 480
  across (terraced walls 60 deep, the floor 80, an open shaft 80 across to bedrock in the middle), heaps a rim out to
  340, splits the land in chasms out to ~400, chars it and strews rubble to 380, kills every mob within 280 and
  force-loads ~1,900 chunks from the moment it fires; its crater, rim and charred land go straight into the chunks
  through the fork's `world.edit-blocks` (new in the fork release `orbital-mod-api-4`) and are done about 25 s into the strike, the fissures' few
  commands soon after. The Crystal Bloom clears everything above ground out to ~130 blocks (24 up, to the sky over its
  middle), digs a geode crater ~176 across and 28 deep round a well 20 across to bedrock, leaves about two dozen crystal stumps up
  to 34 tall out to ~150 with three broken spires lying by them, opens nine fissures out to ~205, strews crystal shards
  and frosts the land out to 235, kills every mob within 160 and force-loads the ~770 chunks within 240; its land goes
  in through `world.edit-blocks` from the detonation at 22 s and is done by about 28 s. The Sinkhole caves the land in
  under a pit ~225 across (its rim wandering from ~190 to ~260) and down to bedrock: everything over the pit is gone
  (up to each column's real top: a mountain, its trees and snow, read with `world.read-columns`), its walls are cut back
  under the rim by up to ~6 (2.5 just under the rim's own band) and darken downward (tuff, deepslate, blackstone), water and lava in them are sealed (water to barrier near the top, tuff deeper; lava to magma), the middle is
  `clone`d down 7 blocks first (at 6 and 7.3 s), mobs within 140 die and the ~285 chunks within ~152 are force-loaded;
  its land goes in slab by slab from 8.6 s and down to bedrock from 16 s, done by about 23 s. The Payload is a bomb,
  not a beam: it digs a crater ~42 across (its edge wandering ~10%) and 9 deep, scorched (blackstone, basalt, tuff,
  coarse dirt, gravel, cobbled deepslate), its rim heaped up to ~4 high out to ~35 from the middle; everything standing on the
  land is swept off out to ~85 (up to each column's real top, read with `world.read-columns`), the trees there felled
  and lying pointing away from it (a stump of 1-2 left, their crowns crushed by their ends past ~46), the grass charred
  out to ~100, past ~85 a band ~24 wide where crowns are stripped and some trees knocked flat, leaves and branches
  strewn, ~220 pieces of rubble strewn out to ~105, ~90 falling blocks thrown out of the crater (landing out to ~110 by
  ~19 s, about half as blocks), mobs and items within 90 killed and the ~240 chunks within
  ~124 force-loaded; water it cuts into is dug like any other block (what is left flows in, as round TNT); the lava in
  the ground it bares is sealed. Its land goes in from 13.65 s, from the middle out
  with the shockwave, and the rubble lands by about 17 s. The Nuke is the Payload's big brother (`strike/nuke.rs`,
  `shaders/nuke.wgsl`): a bomb bursts 12 over the land at 11 s, its fireball spread over the ground; it digs a terraced crater ~200 across and 40 deep
  (water dug like any block), flattens everything standing out to ~230 (trees felled pointing
  away), strips crowns and knocks trees flat out to ~300, chars the grass to ~290, strews rubble to ~280, throws ~160
  falling blocks, kills every mob and item within 300 and force-loads the ~1,150 chunks within ~304; past that, out to
  480, its flash scorches what faces the fireball (a line of sight over the land's heights; read with a second set of
  32 `world.read-columns` queries, two in flight at a time, not force-loaded). Its land goes in through
  `world.edit-blocks` as one wave from the middle out (`Wave`, `nk_work` in nuke.rs: one chain of stages, ring by ring,
  split by angle, never by rows), each ring as the shockwave reaches it or as soon after as 350,000 blocks a second
  allows (`NK_RATE`), each chunk's edits on one tick (`Wave::chunk`: the game redraws its sections once); every stage stays under ~1.3 ms natively wherever it lands (`nuke_no_stage_too_heavy_anywhere`,
  ignored: run it on its own; `nk_wave_profile` prints the wave tick by tick), since a stage over the tick's fuel stops the mod ("took too long"). `/orbital shadow
  off|on` (not kept) hides the Nuke's and the Payload's cloud shadows, for comparing. As the Nuke's front reaches the
  player it knocks them back and up (`Act::Shove`, lib.rs's `knockback`: a kick to their velocity through the fork's
  `world.push-player`, 0.8 blocks a tick out and 0.55 up within 200, fading to none at 600, `strike::knock_share`;
  they fly a jump's height or so and some six blocks back, then fall) and jolts the camera
  (`nk_jolt`) and the picture itself (nuke.wgsl's `pl_jolt`, on top of the game's shake, which tops out at a few
  degrees). The Rod from God is the Nuke made kinetic and holy (`strike/rod.rs`, `shaders/rod.wgsl`, the
  same reads, `Wave`, pacing and far-land waiting): plumb over the target, a hard last burst of speed eased in over
  its last half second to about 2,300 blocks a second (`RdGeo::left`: under 40 blocks a frame, so it reads), impact
  at 7 s (`RD_HIT`, which the sounds key off); a crater ~120 across and 50 deep with steep walls (`bowl`: a punch)
  lined in quartz, calcite and gold (`scorched`), a bleached rim (`ejecta`) out to ~90, the crater dug out first
  and lined after (`Wave`: the carve, air over every crater column's floor and the lava it bares sealed, out from the
  middle with the shock at `RD_CARVE_RATE` from 7.1 s, the whole pit open by ~7.7, ~60 chunks; then, `RD_LINE_GAP`
  after, the lining from the rod out at `RD_RATE`, the rod and the heave by ~8.05, the floor to its walls by ~8.6, on
  out over the rim and the land; a chunk's edits on one tick in each, `carve_chunk` and `chunk`), the floor round the rod's foot heaved up in broken, tilted slabs out to ~22
  from its axis (`rd_heave`; its ring of light kept clear), the rod left standing in
  its middle (`rd_rod_col`: 13 wide, 130 over the floor, its top 80 over the land, and 40 under it, driven in deeper on land so
  high its top would pass 318 (`rd_rod_base`; rod.wgsl's `rd_top_end`), polished blackstone banded in gold, a ring of
  light round its foot; keep rod.wgsl's `RD_R`, `RD_L`, `RD_TOP_END` in step), trees felled to ~200 (a band of
  stripped crowns to ~240), the grass blessed (white concrete, calcite, quartz, gold, lights, pale moss: `charred`) and
  rubble strewn in ~17 rays out to ~250, ~120 falling blocks thrown up in a cone, mobs killed within 200, the ~830
  chunks within ~260 force-loaded; its land goes in from 7.1 s, the pit dug by ~7.7, the rod by ~8.05 (rod.wgsl's `RD_LET_GO`, 1.8,
  draws it till then and a margin), the crater lined by ~8.6, all by ~13.5 s. Its
  knockback is 0.65 out and 0.5 up, none past 450 (`rd_jolt`, sharper).
  Its pass has impact frames (`rd_impact`, `rd_if_cut`, `rd_clock`): the pass's clock holds on the hit for 12–14
  frames at 60 while hard cuts of 2–3 frames each play (Kanada style, `RD_IF_STYLE` 1: black silhouettes and thick
  converging lines on white, a 3x close-up in negative with gold lines, gold and umber two-tone), the camera punching
  in and shaking per cut, then a zoom blur with a colour split and a glow as it lets go and catches up over 0.35 s
  (the look is the player's: `/orbital impactframes kanada|blackflash|cinematic|off`, the wheel's IMPACT FRAMES row,
  sent as params[15] / 4 = 1 + `RD_IF_STYLE`'s number, read by `rd_if_style`; the preview's `--set rdif=N` sets the default); params[15] + 2 turns
  them off: `/orbital impactframes off`, the IMPACT FRAMES row's OFF, kept). Only fire them in a
  throwaway world, and ask the user before the first strike with terrain damage on. `/orbital terrain off` (or the
  wheel's TERRAIN DAMAGE switch) makes strikes light and sound only.
- **The Supercell** (`strike/storm.rs`, its funnels `strike/vortex.rs`, `shaders/supercell.wgsl`; 42 s): ~120 bolts
  out to 120 blocks, building (`sc_bolts`: lone small ones from 4 s coming faster, from 15 s waves of more and more at
  once up to `SC_CAP` 5, from 24 s drawn in onto the target, the last wave right before the finale at 29 s, which the
  pass collapses them into; the table's per-second index `SC_I` keeps the pass to the bolts due) (terrain on only: each hurts what stands at its foot, `damage ... minecraft:lightning_bolt`, and sets a few
  fires there; never a vanilla `lightning_bolt`, whose own thunder can't be silenced in time), a pit a block or two
  deep at each, the funnels' tracks scoured (plants, leaves, a few falling blocks), and a finale crater ~70 across and
  24 deep with fulgurite glass veins out to ~85, an overturned rim, trees blasted and set alight out to 95, the land
  scorched to 112, 60 blocks thrown, mobs within 80 killed. It never touches the world's weather (the pass draws the
  rain). The fires its bolts light are left burning (they burn out or spread as fire does; a stop leaves them too).
  Force-loads the chunks within 154.
  Its thunder (`tools/sounds_storm.py`; `sc_thunder` schedules it) is late by the distance and picked by it: `crack`
  within 90 blocks, `crack_mid` to 260, `crack_far` (mostly rumble) past that, each take its own event
  (`supercell.crack3`) so none plays twice running; bolts heard within 0.15 s of each other are one louder clap, never
  a flam; the flurry's quieter (`size_db`). The finale's file starts `FIN_PRE` (1.2 s) before its crack, its run-in
  the last waves' cracks stacking up (keep FIN_PRE in step in both). Horizon plays every sound file summed to mono; `--listen` mixes as
  the game does.
- **The Hurricane** (`strike/hurricane.rs`, `carry.rs`, `shaders/hurricane.wgsl`; 64 s, reaches 1000 blocks) digs
  no crater but strips the land round its eyewall: from 15 s its wind's front, out from the eyewall (62 blocks) in to
  32 and out to 150 by 35 s, takes the trees, the light things people put up and everything built (all of it within
  ~100, further out roofs and high blocks first, nothing past 150), the land's own top one to three blocks from 34 to
  105, the plants out to 175 and the leaves to ~158 (in patches past it); the calm eye (26) is left alone, and so are
  water, unbreakable blocks, blocks the table doesn't know (a mod's) and blocks that hold items (chests and the like,
  with their contents). At 46 s it flings it all out: up to 128 trees and pieces of buildings land as real blocks
  where they fall, and 2,400 blocks of rubble come down out to ~170. Mobs and items out to ~176 are carried round and
  flung (terrain on; the fall does the damage, nothing is killed outright), the player too with KNOCKBACK on (within
  175, terrain on or off). Force-loads the chunks within 184 from the moment it fires. Its eyewall lightning flashes
  in bursts at 16-28 s and 43-46 s (bright full-screen flashes: a photosensitivity note goes with it in docs/LASERS.md and
  the release notes). The storm itself: some 3,500 across
  and 450 high (the picture of Florence from the space station is the reference). A ragged mass of towering storms
  gathers (0-6 s) and is drawn into three trailing bands wound tighter round a dense core as it organises (`hu_org`,
  to 16 s; each place comes together at its own time, `hu_mature`: the core first, then out along the bands, by a broad
  noise, eased, so no step or ramp shows over the whole of it, the cells' tops, softness and the bands' spread all by
  it), the eye opening from a pinhole by 17 s into a stadium (`hu_flare`: its billowed face, `hu_eyeface`, flaring
  out as it rises, widest at the peak 36-46 s; its far wall sunlit from the rim, `hu_eyelit`), an open moat round the
  eyewall under the overcast's top (from above one shield runs unbroken from the eyewall's top out over the central
  dense overcast, the bands feathering out of it, merging into it close in; each band and the overcast's edge thin at
  its edge and domed to its middle, `HuCol.h`, never a sheer cliff; the plan's noise all gradient noise, `hu_gn2`: a
  value noise's lattice showed through its sharp thresholds as straight cuts and chevrons), anticyclonic cirrus streaks over it all (`hu_col` the cloud's plan, `hu_den` its density; lit from its top
  down with one self-shadow sample a lit point). The eyewall's base is a little over the land so the tear-up shows
  under it. Lightning (`hu_flashes`: a fifth-of-a-second slot each, bursts at 16-28 s and 43-46 s, about a third of
  them bolts out of the eyewall's flank across the moat; the brightest lights the cloud). The wind spins up to full
  by 26 s (`SPIN_K`); from 15 s its front (`front_t`) tears the land up from the eyewall (62) in to 32 and out to 150
  by 35 s (plants and leaves stripped to 175): every column out to 180 is read (`world.read-columns`, 24 ring parts,
  re-asked till loaded, given up at 40 s), and as the front reaches each chunk what stood on each column goes, block by
  block as read (an edit run over just that block, filtered by its name): trees, light things, plants, the top one to
  three blocks of the land's own ground (34-105), and **everything built** (class 7: by the wind's strength and
  exposure, `torn`: all of it within ~100, further out roofs and high blocks first, nothing past 150; a column's roof
  at its time, its walls, floor and the ground under them 1-4 s later). What stays (class 8, `stays`): unbreakable
  blocks (bedrock, barriers, portal frames, command and structure blocks, spawners), any block the table doesn't know
  (a mod's), and blocks that hold items (chests, barrels, shulker boxes, furnaces, hoppers, lecterns, shelves...),
  left in place with their contents; water is left alone. What each block is to the wind, and its colours, come from
  `strike/hu_blocks.rs`, generated by `tools/hu_blocks.py` from the player's prepared resources (every block's
  textures averaged, top, sides and bottom, and its tint; its class from the block tags); regenerate it for a new
  game version. The pass draws block types (`HU_BK`) and faces, coloured in one place (`hu_face`): with the game's own
  textures (the `atlas` capability, fork API 10: `atlas.block-sprites` packed a block type at a time by `bk_words`,
  repacked when `atlas.resources-version` changes; the pass samples bindings 8 and 9), the average colour as the
  fallback and the far LOD. Seen through as the game draws them (`hu_see`, from the atlas's flags: `face_words`' cutout
  bit and translucent bit 15, the layer in 13 bits): a cut-out face's clear pixels (leaves, glass, flowers, rails,
  bars) show what is behind, a lone block's faces towards the eye only, a tree's leaves cell after cell (up to six, then
  solid); a translucent block (stained glass, ice, slime) is blended over what is behind by its alpha, the nearest one
  only, found again for its colour once the search is done (`HuHit` kept small: the searches' loops hold it all the
  way; a translucent block in a tree or a building's piece is drawn solid). FAST hands on the nearest block or tree
  seen through for its 2x2 (`HuHit.cid`), and the join takes the cloud of the half-size pixel that marched shortest when
  that is the block it finds sharp (`HuJoin`), so no cloud from behind a leaf is laid over it. Offscreen, `HU_GLASS=1`
  in the environment of tools/preview.py puts glass, stained glass and ice in the land (`hu_write_table`). Offscreen, `tools/hu_atlas.py` makes a stand-in for the sprite arrays from the player's
  prepared resources (tools/preview binds it as `PREVIEW_ATLAS`; the tests' fake atlas reads `HU_ATLAS_JSON`, each
  texture cut out or translucent by its own alpha).
  **Trees meet a mix of fates** (by hash, the wind's strength and the tree's size): most are shredded where they stand
  (their logs and leaves go up as the field's blocks); of those given a record, a few uprooted whole (`HU_WHOLE`, 36,
  the bigger nearer the eyewall), some snapped at the trunk (the crown and upper trunk carried off whole from the top
  of a stump of 1-4 logs the edits spare), some lifted whole to break apart in the air (`t_break`, word 6: the pass
  breaks them into twelve pieces, `hu_piece_box`, each its own body from that instant: where it was and turned as the
  tree was, then flung off its own way, tumbling about its own axis, `hu_vox` walking its cells; each block gone where
  it hits the land; no real landing of their own). The field's blocks are never a lattice: each column of a ring's
  cells climbs at its own speed and sits at its own height (`hu_column`), each block anywhere in its cell and wobbling
  there, thinned and thickened in patches, now and then two to a cell. The cloud's edges are soft and wispy while it
  gathers and as it breaks up (`hu_soft`); the mature deck is solid. At the end each place thins away to nothing at its
  own time, the edges first, all of it gone by 63.4 s (`hu_gone`; lit from the top it has left, `HuDen.top`, so what is
  left is never darker than the cloud was), and the land's shade under it goes with it: nothing pops out at 64 s.
  **A block's whole life, each handover seamless:** up to `HU_NT` (128) rigid voxel groups, trees and (up to 48)
  pieces of buildings lifted whole where they stood (`TreeRec`: trunk, 7x7 spans; path `tree_at`, mirrored by the
  pass's `hu_tree_at`); the field of blocks round the eyewall in 13 rings of 3-block cells (`ring_*`, the pass's
  `hu_debris`) rises out of the land behind the front, never appearing in the air (the cells over the land as the
  front came stay empty, so the column fills from the ground up: `ring_fill`), climbing out along the stadium's slope,
  each ring coloured from a weighted sample of what was torn up under it (`Pal`, table `HU_PAL`, building rubble
  included). At the fling (46 s) everything is thrown out: the field's blocks fall and shatter to dust where they hit
  (a dust wave spreading out with them), and `HU_RUBBLE` (2,400) real blocks from the rings' samples land where they
  do (one a column, on the ground, never into water); each tree and piece is laid as real blocks (logs along x or z,
  leaves that don't decay, at most 160 a piece) exactly where and when the pass lays it down: `tree_landing` solves
  its fall onto the real ground as the strike leaves it (`left_top`) and writes `t_land`, `yl`, `yaw` into its words
  25-27; the pass slerps its tumble into that pose (`hu_slerp`) and hands over at `t_land`. Every landing edit goes
  only into air and never into the player's body (`Blocks::clear_of_player`, lib.rs's `edit_clear_of`). Mobs
  (terrain on) are carried round by `tp ^ ^ ^`, their `Motion` zeroed each tick; at the fling given their own
  motion (out, along the wind, up) and left to fall: fall damage does the rest (no kill at the end). The player, with
  KNOCKBACK on, is picked up when the front reaches them (none in the eye, none past 175; flying, standing, falling,
  gliding or swimming), eased into the spin (no snap), carried at 108 out and 50 up by the fork's
  `world.carry-player` (API 10: each tick their move in place of their own, through the game's collision move, no
  gravity, no drag, no fall distance, out of flight, drawn smoothly, and a turn of their view spread over the frames:
  `CARRY_TURN` of their turn round the storm plus a gentle gust sway, `/orbital carryview turn|still`, kept; at most
  3.5 blocks a tick here, never near `VMAX`), round the eyewall with the debris, buffeted, never drawn into the eye;
  at the fling swept out over 1.4 s into a throw (`THROW_V`: out, round with the wind, up) and let go with it: a
  `world.push-player` made while carried is the throw the game lets them go with; the game's physics from there (a
  player who may not fly gets 12 s of Resistance V so the landing does not kill them). Only sneak held half a second
  breaks free (the game decides: a tap of sneak, a jump, a double jump or an abilities packet does nothing while
  carried): the next carry answers false (heard two ticks after the carry it is about: `Carry::asked`), the carry
  lets go with a gust's whoosh, and the game keeps only a little of the carry's motion and puts a creative player
  back into flight. Ticks held still while chunks load keep the carry pending. Free, they are left alone while they
  fly (`game.player-flying`); out of flight a second running (landed, or stopped flying in mid-air) while the wind
  still blows where they are, they are picked up again, as often as they break free. Rain close by is drawn in the world (`hu_rain_lines`, the Supercell's `sc_rain_lines` the same): drops
  strung along lines in the way they fall (down, and blown by the wind where the camera is), the lines' feet on a grid
  across that way, four layers out from the camera on coarser grids, only the cells the ray crosses tried, so no
  direction is special (never shells round the camera: they converge on the points overhead and underfoot); none in
  the eye. The cloud is solid: its 3D noise displaces its surfaces (tops, bases, edges) rather than thinning its body,
  the high cloud's noise turning all of a piece (no brushed stripes), every stride of the march jittered per pixel
  (white noise: grain, never slices, contours or sheets). The storms it gathers from condense from their strongest
  cores; as it breaks up the eyewall collapses from the fling, the moat fills, and the cloud is eaten from its edges
  and top, shredding. The pass's FAST stage finds each 2x2's block or tree at
  half size (`hu_pack`, in `half_extra.zw`) and the join tries them again sharp; keep what the cloud's march holds in
  hand small (the GPU's occupancy): it takes the brightest flash alone. Preview views `huorbit`, `hutop`, `hueyeup`,
  `hueyemid` (and the older `hu*`); `hu_write_village` (ignored) writes a village's table and its standing blocks
  over time (`vox_<t>.txt` for the preview's `vox=1`). Sounds `tools/sounds_hurricane.py`: three continuous minute-long
  beds (wind, roar or roar_far, rain) played once from the start, the storm's life written into them, their levels by
  the distance; debris accents now and then, trees' cracks where they are torn up, whooshes while carried (none in
  the eye); thunder for the eyewall's lightning (`hu_flash_list` mirrors the pass's flashes: `thunder` within ~110,
  `thunder_mid` to 320, `thunder_far` past it, `rumble` for a flash in the cloud, late by the distance); `--listen DIR`
  mixes it as the game does at 60, 150 and 500 blocks and carried (`hu_write_sounds`). The designator's countdown
  for it is `TRACKING STORM …`.
- **The Supervolcano** (`strike/volcano.rs`, `strike/vc_land.rs`, `shaders/volcano.wgsl`; 88 s, reaches 1000, the vent moved
  to at least 1,000 blocks in front of the player by `vc_vent` (`VC_NEAR`), `fire` in lib.rs; its beats `VC_*` in
  volcano.rs, which vc_sound.rs and vc_mount.rs take theirs from: keep volcano.wgsl's, volcano_mount.wgsl's `VM_SWELL`,
  `VM_HUSH`, `VM_ERUPT` and tools/sounds_volcano.py's in step): an orbital laser satellite over the
  vent (`vc_opening`, `vc_sat0`: 7,000 up, 1,600 beyond the vent from the player, table words 2-3, drawn up to 3.4 times its
  size far off, scaled from where it parks so it shrinks as it leaves: `vc_sat_k`; built of blocks in `vc_sat_hit`: a
  gold-foiled bus and engine, white radiators, a gold collar, roll-out solar arrays on a truss turned to the sun
  (`vc_sat_wing`: rolled up as it comes, out from 3.2 s, back in from 7.5), an octagonal barrel
  ringed by four coils stepping in to the emitter, four prongs; from the ground, nearly down its barrel, a dark cross with
  a glowing eye) falls in down a slant from 1,900 higher, 1,000 along its orbit and 1,500 nearer the player (so it is seen
  coming down their sky), steadily to 1.3 s (`VC_IGN`), then brakes on its four jets (fired down its barrel), hardest
  late, to a soft stop at 3.4 s (`VC_ARRIVE`), sagging past its station and back (`vc_sat_go`, `vc_sat_thr`). Its tilt
  is flown by a control loop, never a sine (`vc_sat_att`: `VC_SAT_TAB`, written by `tools/vc_sat_motion.py`, a rigid body
  pushed only by its actuators, through lag, with the ignition's kick, a thrust misalignment and slosh pushing back): it
  comes in 26 degrees off and turning further, its top-corner thrusters stop that and swing it round as it falls; the
  jets, gimballed by what the loop turns it with (they swing a tenth of a second before the body follows), heave it over
  unevenly as they brake it; as the burn dies its thrusters trim it onto the vent in discrete pulses (a tenth of a second
  each, sized to the push) while its arrays unroll; its wheels hold it still from 3.8, settled by the lock. It aims a solid
  red targeting beam (3.3 s, locked at 4.0; its coils lit red), its coils charge
  outside in and it fires at 4.5 s (`VC_HIT`), a white-hot beam melting a round glowing hole (`vc_open_land`, light only)
  cut at 7.1 s (`VC_OFF`); it rolls its arrays in, kicks its jets at 8.6 (`VC_BURN`) and lifts straight up and away,
  into the haze by 12 (never a fade on the spot). Steam surges off the hole as the beam is cut and is fed in
  uneven surges (noise, never a beat), red from under (`vc_plume`, `vc_feed`), until the eruption: as steam off a real
  vent, never a cone or a funnel. A tube round a path (`vc_path`: rising, slowing, taken up by a 34-a-second wind, so
  straight up off the hole and then leant over and carried off), a point taking the age of the nearest point on it; clear
  just over the hole, a puff a surge and necked in the lulls (merging as it spreads, or they draw stacked slabs), each puff
  a rounded cap (what was let go together lies on a dome), wandering, mixing away by age to ragged lumps and then nothing.
  Its lumps are domes on domes (`vc_dome`) riding it: across it from its middle, along it by how far along it was a moment
  ago on a fixed slant (a turning axis swings the lattice into streaks; world position over a growing scale smears it),
  the moment let go of now and then (two such half a cycle apart). Lit through a ball round it as thick as what lies the
  sun's way along it (the cap of a surge under thin vapour lit), creases darker. Preview views `vcsteam`, `vcmid`,
  `vcopen`, `vcsky` and `vcplume` (the whole of it level from 1,000 off); the mount rising round the hole; the
  tremor, the ring cracking at 6 s (`VC_CRACK`) with wisps of steam, the mount swelling from 7 s (`VC_SWELL`,
  vc_mount.rs, volcano_mount.wgsl) and stopping dead at 17 (`VC_HUSH`), the eruption at 18 s (`VC_ERUPT`, the mount's
  white-out for under a second, a flash along the ring and a
  pressure ring at the speed of sound), a ring of vents 560 across feeding a column to about 1,800 (`vc_col`: the
  ring's foot follows the land, `vc_land`, a heightfield of 128 x 128 cells; lumps on lumps, `vc_lump_col`, drawn out and
  rushing low down by the height they are looked up at), 64 lava bombs from 19 s to 36 (`vc_bombs`, solved against the land,
  their smoke at half size, their heads sharp; each landing leaves a small real crater, counted from each column's
  ground so it needs no read), lightning from 26 s (`VC_LIGHT`, `vc_flash`, a slot of 0.13 s, in the plume, then in rings
  through the sheet from about 36, thinning out from 60 and gone by 80; `vc_bolts`), the umbrella spreading from 28 s
  (`VC_SPREAD`, `vc_umb`, out past the horizon, Hunga Tonga's ripple `vc_ripple`), the sky dark by about 44 s (`vc_dim`:
  land and sky darkened by what the sheet shuts out, `vc_sun_t`, `vc_sky_t`, what glows left glowing; the game's clock
  and weather never touched; the player's hand and held item, which the game draws after the post pass, darkened and
  browned with the land where they stand, near black in the wall of ash, lit by the white-out, the eruption's flash and
  the lightning near them: `strike/vc_hand.rs`, a `HandLight` its plan gives as `Act::Hand`, mirroring `vc_dim`,
  `vc_flow`'s depth past the front and `vc_sound::flash`, worked out a tick at a time and eased each frame by lib.rs's
  `hand_frame` through the fork's `render.set-hand-tint`, given back as 1, 1, 1 when the strike ends, is stopped or the
  player leaves; keep it in step with the pass; OFF for now, `HAND_TINT = false` in lib.rs, as it went far too dark in
  the game, its test ignored), the collapse at 50 s (`VC_COLLAPSE`; the lumps slow,
  stop and fall back, `up`, the top of what stands falling, `Hb`), the wall of ash from the ring (`vc_flow`, `vc_front`:
  60 blocks a second slowing to 25, at 500 from the vent by about 54 s and 1,000 by about 66, looked up round the vent
  so its lumps travel with it without smearing, `vc_lump_flow`, the lattice wrapped round the circle; its base lifting
  off the land behind it into new clouds from 66 s, `VC_LIFT`), the player engulfed (near black, embers, `vc_specks`),
  then a dim world under falling ash, the sheet thinning from 80 s (`VC_RED`) to a blood-red sun, all gone by 88
  (`thin`). FAST's half stage holds the cloud and the bombs' smoke.
  **The shaking** (volcano.rs, the game's `render.shake`; the pass's `vc_jolt` adds the tremor and the eruption's front on
  the picture): a tremor from the shot building to the hush, nothing in the held breath; through the ground at
  18 + d/1715 s a hard jolt and a bigger heave 0.4 s on; the report's arrival; small jolts under the column to the
  collapse; the collapse; then the ash flow, building over its last 8 s as it comes, the blow as its lobes reach the
  player (`vc_sound::front_at`, so the picture, the sound and the shake agree), and 14 s of ragged shaking inside it with
  heavier gusts, easing as it thins; with KNOCKBACK on, the wall's shove (`Act::Shove`, 0.7 out and 0.4 up, none past
  1,500 from the vent).
  **Its sounds** (`strike/vc_sound.rs`, `tools/sounds_volcano.py`, whose docstring is the timeline; everything from the
  vent late by the distance, through the ground five times sooner; where the player is asked again as each part comes
  due): the satellite on the strike's clock from 0 (`sat_sky`, "the sky sings": a vast low horn, a second voice beating
  beside it from the aim pulled into one at the lock, the shot a driven braam with a sub blow, sagging a tone at the cut)
  and the shot's blow off the land late by the distance (`sat_land`); the mount from 4.5 s (the tremor, cracks through the
  ground, rock grinding underfoot within ~900, rockfalls, the fountains, the steam), all of it on the strike's clock and
  stopped dead at 17 s with the picture; then `hush` (a deep pressure swelling, never silent) and `seism` (the burst
  through the ground) until the report cuts them, the blast's front (`front1-4`, the longest that starts no sooner than
  the seism) swelling into the report (`report`/`report_far` cross-faded by distance), `boom` under it (the Nuke's ALT
  blast slowed with the Payload's ALT front: its weight), `report_sub`, the column's roar; the bombs (a whistle, a real
  impact and the stones it throws only near the player, `NEAR`; a dull thump further off); the lightning's thunder
  (`lt_crack` within 500, `lt_clap` to 1,800, `lt_roll` past it, `lt_rumble` for a flash in the cloud: the Hurricane's
  thunder files made louder, falling 2.5 dB a doubling of the distance, claps within 0.2 s one, none heard for 8 s after
  the flow hits); the collapse and the land's drop 3 s on; the flow rising to its hit (`flow_rise1-3`, trees and rock in
  its front within ~140), `flow_hit`, then inside it (`flow_in1-3`), or `flow_far` if it stops short; `after` and
  `patter` to the end. Every file ends by 88 s; `vc_sound_*` tests hold it to that and to sounds.json.
  **Its cloud's cost:** a GPU works on pixels in groups and a group lasts as long as its slowest, so `vc_march`'s time
  goes with the worst ray of a group and with what its lanes branch into at different steps. The look at the light is out
  of the loop for that (once a ray), and skipping pixels saves nothing (a chequerboard of pixels or of 2x2 blocks was
  tried). `vc_gn3` is gnoise3 with a hash a corner; `VC_HOLD` keeps the big lumps longer far from the surface; the air
  the wall has emptied is crossed without looking up lumps (`VC_ST_AIR`).
  **The blast** (`vc_col`) is lobed round a low base surge (the surge only till the collapse, bounded at its rim: past it a
  flat ellipsoid's distance is about the height over the land everywhere, and the lumps stand a dark sheet on all of it).
  The shock is a thin torn veil at the pressure ring's speed (`vc_shells`, worked out from the ray's closest approach so no
  line runs round it) and a low haze of dust behind it (`vc_dust`). **The pass is close to the game's 256 KiB**, comments
  included (`tools/check-shader.sh` says): new code here wants something taken out.
  **A chain of stages takes the strike's clock** (`now.max(clock())`, in `vc_work` and `vl_tick`): counting its own time it
  runs at half speed beside another chain, and what's due last never goes in.
  **Thin walls show the land through:** the ring's wall must stay thicker than the lumps cut (`vc_ww`, the gain in
  `vc_lump_col`). Its land (terrain on only, `vc_land.rs`): a caldera about 560 across and 90 deep, a lake of dark crust
  (`lake_edit`: big plates warped irregular, broken further in places, veins of lava towards the ring's vents `Hot`,
  dimming to magma and dark seams away from them, a few open pools, lava some 6-8% of it), seven huge blocks of the land
  dropped whole into it (`Drop`, their beds in them); its walls (`relief`) a scarp, slumped blocks each dropped and turned
  back on its own, rubble fans at the foot, faced in dark beds carried down with them (`beds_edit`, a bed's run at a
  time: per-block rock here was most of its runs); the rim (`Ctx::rim`) tilted slabs on the ring's apron of ash
  (`apron`, the land rising to the crater), a crown of wedges where it burst hardest; one deposit to about 440
  (`out_edit`: one tone with a fine grain, wet streaks along the flows, `ring_noise`, ponded in the low ground, a skin on
  the ridges so the land shows through, lobes down the valleys), water under it filled to a dark wet plain; past it dust
  thinning through patches (`dust_cover`), pumice on the water, on to the odd patch by `VC_FAR` (1050) wherever the world
  has chunks loaded (`vc_far_chunk`, no read, counted from each column's ground); the trees graded by `fate`, `stand_edit`
  and `vc_fell`: charred trunks lying pointing away and burnt stumps to `VC_FELLED`, bare black trunks to `VC_BARE`,
  scorched to `VC_SCORCH`, leaves browning (mangrove roots and the poplars' red and orange leaves) to `VC_GREEN`; mobs and
  items killed as the wall passes, never the player; water and lava the walls cut into sealed; the ~4,000 chunks within
  `VC_LOAD` (576) force-loaded: it has to be that wide or the fade stops at a straight chunk edge on the side away from
  the player. It goes a chunk at a time in order of when each is due (`vc_due`: past the ring with the wall, inside it
  from the edge in at `VC_RATE`, done by about 72 s), each chunk's edits on one tick; the caldera needs no read, the rest
  reads rings of columns from `VC_READ0` to `VC_READ`, packed a 32-bit word each. **Its limits:** a mod has 64 MB
  (below). `VC_FLIGHT` bounds the parts of the read out at once: one asked a tick and never more than that many unanswered, or
  the answers pile up in the mod and the reads fall behind the server thread. Chunks not loaded are listed as chunks
  (`Missing`), never as columns. `VC_QUEUE` caps the runs waiting and `VC_HOLD` stops new chunks while the mod holds
  that much (the edits behind slow frames); a column is as few runs as it can be. A chunk's real fuel is 2 to 3 times its
  count (runs are cheap going out, some 90 fuel; it's the noise and the runs' making): `VC_TICK` allows for it. Anything a
  stage does thousands of times that isn't a chunk wants counting too: `hypot` and `vc_due` are dear (`DueTable`, `far_chunks`),
  and the mount's tables go in stages (`PlateSums`). `mod_soak` with `SOAK_FULL=1 SOAK_LASERS=supervolcano SOAK_REPORT=8` plays
  it whole. `VC_VIEW_OUT=DIR [VC_VIEWS=map,air570,...]
  [VC_LAND_SEED=N] cargo test --release vc_land_picture -- --ignored --nocapture` (strike/vc_land_view.rs) makes the real
  edits on a synthetic land in a voxel grid and writes a top-down map and ray-traced views as PPMs, in seconds: look there
  before the game. **The far terrain doesn't see these edits:** see `docs/HOW-IT-WORKS.md`.
- **The Supervolcano's plates that stay** (`strike/vc_lodge.rs`; the pass's `VL_*`, `vl_*` and `vm_plates` in
  `shaders/volcano_mount.wgsl`): the ten biggest whole plates the mount throws come down as real land, terrain on only,
  and stay. Their sites are worked out as the strike fires (`vl_sites`: five on the player's side, 310-460 from them,
  the rest round the mount, all 570-860 from the vent), their chunks force-loaded from then (`vl_patch`, 160 round each);
  the plates are picked at the end of the mount's tables (`vl_pick`) and aimed, their flight's words rewritten (`vl_one`,
  `Slab::fly`). From 19.5 s the ground where each meets it is asked (a small `world.surface-height` query) and its pose
  settled (`Pose`, `set_pose`: lying low, `VL_LOW` to `VL_STEEP` degrees, turned up to 42 degrees off the way it came and
  rolled up to 15, on a plane fitted to the ground under the whole plate, `Slab::bed`, at most `VL_BANK` steep, so a bank or a
  shore by its foot doesn't leave it stood on a stack of earth; its low end in the ground, what it lifts packed under with crushed
  earth, `under`, and that earth heaped most of the way up its edges (`VL_UP`) and falling away from them, `make_fall`, `talus`, so nothing is held up by air or a sheer wall;
  `Lodge`'s words at `VL_BASE`) before its last 3.5 s, in which the pass slerps its tumble into that pose and slides it
  in (`vl_add`, `vl_slerp`). From the moment it hits its chunks are read (`Lot`, `vl_tick`) and made (`Slab::chunk`: the
  plate a world column at a time, `spans`, so it has no holes; soil, rock and a burnt underside as strata by depth; its
  ground's lip, cracks of tuff and rubble round its foot), each chunk one edit through the paced queue, none worked out
  before it's needed, so nothing is held. The pass holds the drawn plate where it lies until every edit is in
  (`Blocks::sent`, then the plate's word `gone`) and fades it out over `VL_FADE`; past `VL_SEEN` (470, about the render
  distance: the game doesn't show the land's changes further) it goes on drawing it until `VL_END`. Land not answered,
  or the player in the way: it stays drawn and goes on into the ground (`Step::Failed`). Terrain off: the same flight, no
  blocks. A stop finishes the plates under way, nothing else (`vl_finish`, a far-future `Act::Cleanup`), and the land's
  work leaves their columns alone (`Lodge::covers`). `vc_plate_picture` (ignored; `VC_VIEW_OUT=DIR
  VC_VIEWS=p0g,p0h,p0f,p0a,p0m`) makes their real edits on the synthetic land. Keep `vl_thk` in step with the pass. Stages
  wait their turn (one a tick): `strike::set_clock`'s clock is the true one, a stage's own count falls behind it.
- **The Fold** (`strike/fold.rs`, `strike/fold_land.rs`, `shaders/fold_warp.wgsl`, `shaders/fold.wgsl`; about 64 s, its clock starting at -4, `Strike::wait`; reaches 1000 blocks; needs the
  fork's `render.set-warp`, `render.hold-world` and `render.hold-world-within`, release `orbital-mod-api-11`): a crater about 530 across on the crease pattern (corners out to ~353), a shaft to bedrock, the land charred
  to ~400 and rubble to ~404, every mob and item within 360 killed and the ~2,000 chunks within 410 force-loaded; its land goes in from 27 s, behind the hold, and is done by the first bang at 44.1 s.
- **The Tsunami** (`strike/tsunami.rs`, `strike/ts_sounds.rs`, `surge.rs`, `shaders/tsunami.wgsl`; 42 s, reaches 1000
  blocks) digs no crater: it sweeps a swath. A wave (320 high out at sea, ~145 over the target's ground at the land, a
  closed-form model, `TsGeo`, kept in step with the pass) crosses the land, and under its water a swath about 700 blocks
  across (345 each side, thinning from 255 out), from 300 upstream of the target to 160 past the player and at most 720
  past the target, loses every tree, plant and building: trunks are left as stumps of 1-3 logs, buildings as footings
  of up to 3 blocks, the soil is scoured to mud, packed mud, coarse dirt, gravel, sand and clay in streaks along the
  flow, channels are gouged up to 5 deep, and wreckage, a wrack line and timber in the trees at its limit are laid down.
  Up to 36 boats are summoned, every mob and item in each chunk is killed as the water gets there (not players), and
  real ponds are left in the hollows, up to 3 deep (`ponds`, a priority flood a 64 by 64 tile at a time; the
  `no_pond_leaks` test holds any land to it). Chests and the like, and what `stays` names, stay where they are. The
  ~2,200 chunks of a strike from 300 blocks (~1,600 to ~2,900, by how far off the player stands) are force-loaded from
  the start, and each is read and edited once, as the crest has passed it (`ts_chunk`, through `world.read-columns` and
  `world.edit-blocks`). With the knockback on the player is carried in the water (`world.carry-player`, as the
  Hurricane's), surfaces at `SURF` (6.5 s after it took them) and is set down 2 over where it took them, facing the
  wreck, with a small throw (`Surge::set_down`, `world.push-player` while carried) that keeps the game from putting a
  creative player back into flight, unless they were flying when it took them; sneak held half a second breaks free. **Photosensitivity:** the blow as the water takes the player is one white
  flash over the whole picture, about a fifth of a second.
- **The Sky Breaks** (`strike/skybreak.rs` the plan, the crack pattern, the panes and the table, `strike/sb_lift.rs` the
  opening, `strike/sb_hand.rs` the hand, `strike/sb_lodge.rs` the panes as blocks, `strike/sb_sounds.rs` the sounds'
  schedule, `shaders/skybreak.wgsl`; 49.5 s, reaches 1000 blocks; laser index 17, pass 13, the wheel's ORBIT class;
  plays natively since 0.5.17). No beam and no knockback. A disc of the land round the target
  (`LF_R`, 7, its edge ragged) cracks round its rim and tears free: its real blocks are read (`world.read-columns`) and
  taken out of the world at 0.55 s (`LF_CUT`, `world.edit-blocks`: a hole up to 14 deep in its middle, 3 at its edge;
  terrain off, they stay) and the pass draws them as an island in the game's textures, rising into the sky (its pane 560
  over the target's ground, `SB_H`) and sinking into it by 5.15 s (`LF_IN`); the sky rings, a hand presses on it from
  behind (`LF_PRESS`, 7 s) and its fist punches through at 9 s (`SB_CRACK` = `SB_LEAD` + 0.25): `SB_K` (15) radial
  cracks across the whole sky in a tenth of a second, forks and short chords between them (`Mesh`), the shattered
  middle blown down. An eye (`SB_EYE_R`, 78) slides into the hole (12-14 s), opens, finds the player (`SB_LOCK` + 0.45),
  blinks at 30.15, flares at 35.1 (`SB_FLARE`, `HD_FLARE`), turns away and shuts. From 16.75 s (`SB_FIRST`) up to
  `SB_NS` (7) panes break free 1.45 s apart, each falling ~5.3 s (`SB_FALL`) and lodging as real blocks (`sb_lodge.rs`,
  terrain on: lying low, `SB_LOW` to `SB_STEEP` degrees, `SB_BURY` of its length in the ground, its sky on top in blue
  ice, packed ice and snow, obsidian under; everything standing within 30 of it plus half its length gone and the trees
  felled for `SB_FELL` (32) more; 26 falling blocks thrown and mobs and items within 70 killed at each), their sites at
  least 118 apart and 120 plus their reach from the player; one on land that never loads, or that would come down on
  the player, stays drawn. The fist is thrown down through the hole at 36 s (`SB_DOWN`) and slams the land on the target
  at 37.5 (`SB_PRESS`): a bowl about 135-145 across (`SB_BOWL` 24 by 25.5 times `SB_SC` 2.8, ragged by a tenth) and 20
  deep (`SB_BOWL_DEEP`), falling in broken steps to the fist's print (the knuckles' dents, the middle one about 34 under
  the land: keep `HD_KNUCKLES` in step with the pass's `hd_knuckle`), the print obsidian, blackstone and crying obsidian,
  the earth heaped round it out to 1.4 radii (`SB_RIM`), everything standing swept off and the trees laid flat for
  `SB_BAND` (24) more; water dug like any block, the lava it bares sealed to magma; 44 falling blocks thrown, mobs and
  items within 125 killed. Its chunks are read and made from 32.8 s and let in from the slam, the middle first, paced
  (pace.rs). The slam's shockwave and dust wall run out over the land; as the front reaches the player the camera jolts
  as the Payload's does (`payload::pl_jolt`) and muck lands on the lens (`hd_lens`). The middle's last ring is knocked
  loose at 37.72 (`SB_KNOCK`), the arm lifts at 38.9 and is gone by 42.6, the sky heals over 40-46.5 (`SB_HEAL`,
  `SB_HEALED`). Force-loads the chunks within 152 of each pane's site (`SB_PATCH`) and 145 of the target from the
  moment it fires (`sb_load_rows`), let go a second before the end. **Photosensitivity:** the punch at 9 s is a
  blinding flash where the sky breaks and the whole picture's light jumping for a fraction of a second; each pane's
  impact brightens the picture a moment; the eye's flare at 35.1 s is a glare through the hole fading over about a
  second; and as the slam's front passes the player the picture greys over with dust for under a second.
- **The Carpet Bomb** (`strike/carpet.rs` the plan, the land, the table and the sounds' schedule (`cp_sounds`),
  `shaders/carpetbomb.wgsl`, `tools/sounds_carpetbomb.py` the sounds; 37.5 s, reaches 1000 blocks; laser index 18, pass
  14, the wheel's BOMBS class; plays natively since 0.5.17). No beam. A bomber (a silhouette
  in the pass, flying the line's way at 170 blocks a second, `CP_PLANE_V`, 632 up, `CP_HB`) comes out of the haze from
  0.3 s (`CP_APPEAR`), lets the stick go over 1.8 s from 4.4 s (`CP_RELEASE`, `CP_RIPPLE`) and flies on past the player.
  The stick (`CpGeo`) is `CP_N` (13) bombs on a line coming in 32-40 degrees off the way the player looks, 22 blocks
  apart (`CP_SPACING`), striking from 7.0 s (`CP_T0`) 0.52-0.68 s apart (`CP_GAP`), the last 1.0 s after the twelfth
  (`CP_LAST_GAP`): on the target, but at least 100 (`CP_MIN_ME`) from where the player stood, its size 1.55 (`CP_BIG`),
  the others about 1. Each bomb's land is worked out on the land as the bombs before left it (`Land`'s state: a
  crater never filled by the next one's rim, a log laid by one not swept off by the next), in a window of its own from 2 s
  before it strikes (the last's 2.6 s, `CP_LEAD`), its rows in `CP_PARTS` (6) stages (the last's 40), and goes in as
  its front reaches each column (`Blast::wave_at`). A small bomb digs a crater about 25 across and 8 deep (`crater_r`
  12.5, `crater_d` 8 a size: the next ones' overlap it into a ragged trench), its rim heaped, sweeps everything standing
  off to 35 (`flat_r`), fells the trees lying pointing away out to about 50 (`band_w` 15 more), chars the grass to 55
  (`char_r`), strews 60 pieces of rubble and throws 24 falling blocks, and kills every mob and item within 40 (`kill_r`).
  The last: a crater about 65 across and 16 deep (21 and 10.6 a size) with terraced walls (`bowl`: three-block steps), a
  heavy rim with 8 fires left on it (on netherrack, nothing that burns within two blocks), flattened to 110, felled to
  150, charred to 170, 320 rubble, 120 falling blocks, every mob and item within 124 killed, the Nuke's jolt
  (`nuke::nk_jolt`) and a shove (`Act::Shove`, 0.75 out and 0.5 up to 320, KNOCKBACK). The small ones' jolt is the
  Payload's (`payload::pl_jolt`). The land is read (`world.read-columns`, `PL_BELOW` under each top) in 16 parts
  (`CP_READS`, asked four a stage) within each blast's reach; the chunks within each blast's reach plus 4 (about 61 round
  the small ones, about 176 round the last; some 500 chunks for a straight line) are force-loaded from the moment it
  fires (`cp_load_boxes`), let go a second before the end. **Photosensitivity:** each blast is a quick flash with an
  orange glow through the smoke and dust for about a second (`cp_lights`), thirteen of them half a second apart; the
  last one's flash is brighter and lights the land round it, and a pale condensation flash races across the land with
  its shockwave.
- **The World Eater** (`strike/worldeater.rs` the plan and the per-tick hand, `strike/we_path.rs` the path, `we_land.rs`
  the land, `we_land_hunt.rs` the hunt, `we_land_catch.rs` the catch, `we_fx.rs` and `we_body.rs` the pass's tables,
  `we_sounds.rs` the sounds' schedule; `shaders/worldeater_path.wgsl`, `worldeater_body.wgsl`, `worldeater.wgsl` and the
  world warp `worldeater_warp.wgsl`; `tools/sounds_worldeater.py`; laser index 19, pass 15, the wheel's EARTH class; plays
  natively since 0.5.17). No beam: a
  worm 68 across (`WE_R` 34) and 1836 long (`WE_LEN`) on a path that is data (a chain of arches, each with its own
  breach hole A_i and dive hole D_i, joined by underground runs: `we_holes`, `we_runs`, `we_tunnels`). **It acts on the
  player.** HUNT (the default, `/orbital worldeater hunt|scripted`, the wheel's TAKE row; up to 90 s, `WE_HUNT_LEN`):
  the wormsign's run from 420 off (`WE_SIGN`) to the target, out of it at 9.0 s (`WE_BREACH`), then two or three hops
  (the seed: `hops`; spans 130-230, `Kind::Hop`) and the big arch (spans 170-320, 230-270 high, held 2 s round its top),
  each appended to the path 1.6 s before the arch before it comes down (`decide`), aimed at where the player is then,
  on land that is loaded (`scout`), its run 160-600 long (`WE_RUN_MIN`, `WE_RUN_MAX`) at depth 80, every hole 110 from
  every other (`KNOT_GAP`), at most 6 arches, the last in by 52 s. It swallows the player (`Catch`) if the jaws come down
  within 47 of them on the last planned dive (HUNT only), or the head comes up within 42 of them on a breach (either
  take), but only with KNOCKBACK and terrain damage both on (`decide`, `breach_catch`): they are drawn in over 1.4 s
  (`SWALLOW`), carried along the run behind the head through the fork's `world.carry-player` (at most 64 a second,
  `CARRY_V`; a run carrying them at most 320, `RUN_CAUGHT`), out through the mouth at the next breach and thrown
  (`THROW`), landing clear of the hole (a breach's catch: held 26 under it for 2 s, then up and spat along an arc 64
  out, 30 up); one more small arch (`Kind::Spit`) if the catch was on the last bite; Resistance V for a survival player
  from the swallow; a stopped strike puts them on the land beside the hole (`WeHand`'s `drop`). SCRIPTED (46 s,
  `WE_LEN_S`): one arch across the player's view, out of the target at 9.0, held 12.5-14.5 (`WE_BELLOW`), into the land
  260 off (`WE_SPAN`) at 19.0 (`WE_BITE`), the tail in at 31. Knockback (`Shove`, KNOCKBACK): the first breach 0.7 out
  and 0.5 up to 300, the others 0.5/0.4 to 220; the big bite 0.9/0.6 to 420, the others 0.55/0.4 to 230; jolts with
  each. What it does to the world (terrain on; `we_land.rs`): each breach hole 40 in radius (`R_BREACH`) and each dive
  hole 45 (`R_BITE`, caving to a funnel of 60, `RF_BITE`) open to bedrock, dug from the middle out over 2.6 s (`DIG_T`),
  walls darkening downward, water and lava in them sealed; a breach heaps a rim (6 high at the first, 4.5 after) out to
  112, fells the trees to 120 lying pointing away and throws 110 falling blocks and 5 trees (80 and 3 after); a dive
  fells to 80; sculk creeps out round each; the land over every run (the first from the wormsign's start) bucks as the
  head passes (`buck_run`) and, once its tail has gone in, sinks ring by ring into a trench 50 wide and 25 deep
  (`TR_W`, `TR_D`; `watch`, `sink`), lakes and rivers left with a dam of ground beside them. Mobs and items within 110
  (`KILL`) of each hole and along each line are killed; the chunks within 130 of each hole and 64 of each line are
  force-loaded as each arch is planned (`LOAD_KNOT`, `LOAD_LINE`), let go at the end. The land is read
  (`world.read-columns`) round each hole (124, `SITE_R`) and along each run, and goes in through `world.edit-blocks`
  split by the tick it is due. At QUALITY PERFORMANCE the land's dressing (sculk, what hangs, felled logs, thrown blocks)
  is left out and the falling blocks capped (`fallgov.rs`). **Photosensitivity:** hard jolts at each breach and bite;
  being swallowed turns the picture black for about 0.7 s (the dark beat), then carries the view fast down a glowing
  tunnel for several seconds and throws it out.
- **The Convergence** (`strike/convergence.rs` the plan, the land, the table and the sounds' schedule (`cv_sounds`);
  `shaders/convergence.wgsl`, `convergence_sky.wgsl`, `convergence_ground.wgsl` and `convergence_cracks.wgsl`;
  `tools/sounds_convergence.py`, its explosions `tools/sounds_cv_blasts.py`; 60 s, reaches 1000 blocks; laser index 20,
  pass 16, the wheel's BEAMS class; plays natively since 0.5.17). No beam. Everything is split along a seam through the target, laid along the line from the
  player to it (`cv_face_seam`, `cv_seam`, `cv_side`): one half Nether, the other pale (the Aether). The omen (0-5 s):
  seven cracks (`CV_CRACKS`, out to 33-50, `CV_CRACK_R`) drawn by the pass only, a seam of light high over the target.
  At 5 s (`CV_BREAK`) the cracks open into real fissures (2-6 deep, magma at their foot, 5.3 to ~9.3 s), netherrack
  creeps along veins to 62 (`CV_VEIN_R`), sixteen basalt clusters rise on the Nether half 14-56 out (`CV_PILLARS`), and
  a rift opens in the plane 260 over the target's ground (`CV_RIFT_Y`, radius 80, `CV_RIFT_R`), the sky going dark and
  split red and blue along the seam (`cv_dusk`, `cv_grade`). A fountain of fire 30 high from 6 s (`CV_RED0`,
  `CV_RED_STUB`), a stub of light 36 long under the rift from 7.5 (`CV_GOLD0`, `CV_GOLD_STUB`); both fire at 12.45
  (`CV_FIRE`) and strike each other at 13 (`CV_MEET`), 130 over the ground (`CV_MEET_Y`), a shell out at 240 a second
  (`CV_IMPACT_V`) and a jolt as it reaches the player. Six surges (`CV_SURGES`, 14.4-22.2 s), each a ring (160 a second,
  `CV_RING_V`) and a jolt; the Nether's drive the meeting point up to ~180 (`cv_meet_y`); the land takes sides out to
  100 (`CV_SIDE_R`, 13.3 to ~22.5 s); 36 falling blocks lift toward the rift (terrain on). Drawn down from 23 s
  (`CV_DRAW`) to 14 over the ground (`CV_BURST`); the blast at 26 s (`CV_HIT`): impact frames (`cvg_impact`, three
  frames, a fifth of a second, off with `/orbital impactframes off`: params[15]'s bit 2, as the Rod's), the front at
  343 a second, the Rod's jolt (`cv_jolt`) and a shove (`Act::Shove`, 0.7 out and 0.5 up, none past 450,
  `CV_KNOCK_OUT`, `CV_KNOCK_UP`, `CV_KNOCK_REACH`; KNOCKBACK). What it does to the world (terrain on): a crater 84 in
  radius (`CV_CRATER_R`, edge wandering ~12%) and 42 deep (`CV_CRATER_D`), lined by half (`scorched`: netherrack,
  blackstone, basalt, soul soil, nether wart, magma, fire on its floor; diorite, calcite, andesite, pale moss, raw gold,
  glowstone; obsidian and crying obsidian on the seam, `CV_SEAM_W` 1.6), its rim heaped to 1.5 radii (`CV_RIM`, `heap`:
  up to ~17 high), everything standing swept off to ~190 (`CV_FLAT`) with the trees felled pointing away, a band 40
  wide past it of stripped crowns and trees knocked flat (`CV_BAND`), the grass turned by half in 17 rays to ~220
  (`CV_CHAR`, `CV_RAYS`), rubble to 250 (`CV_RUBBLE`), 240 falling blocks thrown (`CV_THROWN`), 11 basalt clusters round
  the Nether half from ~31 s (`CV_AFTER_PILLARS`), 7 islands grown in the sky from 28.5 s (`CV_ISLANDS`,
  `CV_ISLAND_AT`, at least `CV_ISLAND_CLEAR` 24 over the ground under them); no shaft. Water it cuts into is dug like
  any block; lava in the crater and its rim is dug or cooled (`lava_worked`), past the rim held back; the lava it bares
  sealed. Mobs and items within 200 killed (`CV_KILL`; the kill commands are outside `if terrain`, as the Rod's). The
  ~890 chunks within 260 (`CV_READ` + 4) are force-loaded from the moment it fires, let go a second before the end.
  Its land is read (`world.read-columns`, 36 under each top, `CV_BELOW`) out to 256 in 48 rings (`CV_PARTS`) and goes
  in through `world.edit-blocks` as two waves (`Wave`: the carve with the front, `CV_CARVE_RATE`; the lining from the
  middle once the pit is open, `CV_RATE`), the crater open by ~27.1 s and the land out to 256 by ~32.
  **Photosensitivity:** the impact frames at 26 s are a fifth of a second of hard full-screen cuts in black, white and
  the two sides' colours, then a white-out; the columns' meeting at 13 s is a short bright flash; jolts at the impact,
  each surge and the blast.
- **The Earthquake** (`strike/earthquake.rs` the plan and `EqPlates`, `strike/eq_land.rs` the land, `strike/eq_trees.rs`
  the falling trees and slabs, `strike/eq_ground.rs` the land's heights for the dust and the flier, `strike/eq_fx.rs`,
  `strike/eq_sounds.rs` the sounds' schedule, `src/eq_ride.rs` the player on a moving plate; `shaders/earthquake.wgsl`,
  `earthquake_dust.wgsl`, `earthquake_plates.wgsl` and the world warp `earthquake_warp.wgsl`; `tools/sounds_earthquake.py`;
  50 s, reaches 1000 blocks; laser index 21, pass 17, the wheel's EARTH class; in `native_build::HELD_BACK`). No beam:
  the land moves. 0.6 s (`EQ_LIPS`) the warp on, the land beside each crack thrown up in slabs as the crack passes it
  (the warp alone); 0.8 s the crack, the faults cut open for real as it reaches them (`fault_at`, all by 5.5 s); 5.6 s
  the plates drawn moved; 6 s the heave; lurches at 8.5, 11, 13.5; the climax at 18.5; still at 21; at 31 s (`EQ_REST`) the moved land,
  written behind `render.hold-world` from 9.6 s, swapped in on one frame. 21 plates in seven bands of three, the four on
  the player's side rising up to 54, 38, 22, 8, the three on the far side dropping up to 38, 14, 5 (`EQ_RISE`); the main
  fault's trench up to 20 wide (`EQ_WIDE`) with a lava lake some 30 under the lowest land (`EqPlates::lake`), up to 3
  slabs of its low lip toppling into it (`find_slabs`, `EqSlab`), up to 21 trees near the player falling
  (`render.set-warp-data`: the warp draws them; the land lays them as logs). Every column within the zone is read
  (`world.read-columns`) and written where its plate rests, a chunk's edits on one tick, the player's chunks last
  (`EQ_RIDER_FROM`); the chunks within about 290 of the zone's middle force-loaded from the fire. A player on a moving
  plate walks it (`eq_ride.rs`: the camera drawn from their plate through `render.set-view-offset`, put where they are
  seen with `world.shift-player` and held with `world.carry-player` until the swap; in flight the view keeps its offset,
  held to the plate only by their height over the land). Knockback (KNOCKBACK) at the heave, two lurches and the climax,
  0.32 out and 0.5 up, none for one riding their plate; Resistance V for a survival player on a plate; nothing killed.
  Terrain off: the plates move the same and go home by 43 s (`EQ_BACK_END`). Land that sinks 8 or more has its own
  biome put under it (`fillbiome`, `biome_stage`), or a cave's biome below would recolour its grass at the swap.
  Land five wide or less between two cracks is cut with them (`Work::close_thin`, `THIN`).
  **Motion:** camera jolts at each heave, hard at the climax and once more at the aftershock (`EQ_AFTER`, 25.5 s).
  **The eruption** (`strike/eq_erupt.rs`, the pass's `[eq erupt]`; terrain on only: no lake otherwise): up to 64 vents
  along the lake light out from the target at `EQE_V` from `EQE_ON` (18.9 s), fountains 55 to 90 over the lake, full to
  22 s, spatter by 24 s, a surge at the aftershock, dead by 28.8 s, nothing drawn from `EQE_END` (30.5 s); up to 30
  bombs flown in the pass, each one's block (magma, blackstone, basalt) set down at the swap. Its words from `EQE`
  (8192) of the table; `eqe_in_step` holds the layout and the beats to the pass.
  **The blocks of the low side** (`find_bays`, `EqBay` in eq_trees.rs): up to four of them go into the lake whole, one
  after another once the plates are still (`BAY_GO`: from 21.8 s, 0.6 s apart, the climax's dust off the fault by then
  and the fountains falling to spatter; the last go under in the aftershock's surge), each 26 to 34 long by the fault and 8 to 12 back from
  the trench's low edge, on dry land clear of where the player stood. `EqPlates`' trench is as it was: eq_land.rs alone
  cuts their columns with it (`bay_mark`, settled before any chunk's cut is found), leaving each one's two or three
  pieces of two rows standing over a block of air over the lava, a column of open cut round every piece (`EqSlab::piece`,
  `cuts`; whole numbers, so the cut and the warp name the same blocks), the walls beside them lined as a step's are. The
  warp's copy gives each piece way with a jerk, then leans it out over the trench about the lava's level and sinks it,
  slowly at first (`eq_bay_piece`, `eq_bay_move`, `EqSlab::sunk`; all under by `EQ_BAY_T`, 4.8 s); at rest their
  columns, where the plate has carried them, are the canyon's. The eruption answers each (strike/eq_erupt.rs's
  `eqe_calve_words`, four words a block from `EQE_CALVE`, written once the blocks are settled): the vents before a
  block are held down while it gives way and burst as it goes under, no harder than the surge (`eqe_calve_p`, the same
  in the pass). Their sound (`calve1-3`, tools/sounds_earthquake.py's `ev_calve`) keeps to those beats.
- **The Six Stars** (`strike/sixstars.rs` the plan, the land, the table and the sounds' schedule (`ss_sounds`);
  `shaders/sixstars.wgsl`; `tools/sounds_sixstars.py`; 58 s, reaches 1000 blocks; laser index 22, pass 18, the wheel's
  ORBIT class; plays natively too). No beam: a wanted level on the screen. The pass draws six stars
  at the top right (`ss_hud`, lit from the right at `SS_STARS` 1.2-6.95 s, the leftmost last), repaints the whole sky
  as a golden-hour sunset and grades the land (`ss_sunset`, `ss_grade`, the sun swelling a step a star, heat shimmer;
  the game's clock and weather untouched). At 8.2 (`SS_PEEL`) the leftmost star tears out of its slot (`ss_gather`'s
  wind-up from 7.72, a jolt of 0.1 s, a hit-stop to `SS_GO` 8.36, smear frames, a refraction ring `ss_bend`, the row
  recoiling; its sound a quiet glass pop on 8.2, the glass ringing on after, `SS_POP_LEAD`, `SS_POP_VOL`, then the air rushing after it from `SS_FLIGHT` 8.25), flies as a flat icon tracking where it will hang (`ss_fly`) and turns into the 3D star there at
  `SS_CONV` 10.35 (`ss_frame`, `ss_draw`: a voxel star, 12 cells from its middle to a tip, `SS_R` 75, `SS_THICK` 22),
  hanging 520 over the target's ground and 140 beyond it (`SS_H`, `SS_BACK`) from 11.2, falling 11.8-17.0 (`SsGeo::pos`,
  in the table) and landing flat, its first point away from the player (`SsGeo::yaw`). At 17.0 (`SS_HIT`) the
  Payload's column, larger and dark (the billows `ss_puffs`, the column `SS_HC` 340), its dust and debris; the five
  points plough out to `SS_TIP` 170 over `SS_PLOUGH` 2.4 s (`ss_tip`, `ss_piece`), smoke rising along each trench
  (part of the column's smoke in `pl_column`, on the land's heights); the HUD blinks from 19.5 and is gone by 23.6. What it does to the world (terrain on): a five-pointed
  crater (`Shape`, `star_edge`: tips at 170, inner corners at `SS_IN` 60, 40 deep in the middle), lined black with lava
  only where it cannot run and no water lies within six columns (`floor_of`), fires on netherrack in the trenches, the
  white wreck of each point at its trench's end (`wreck`), a black band out to `SS_BURN` 1.42 of the edge, the rim heaped
  to `SS_RIM` 1.22, the land flattened and the trees felled to `SS_FLAT` 225, crowns stripped 40 past it, the grass
  charred in rays to about `SS_CHAR` 255, rubble to `SS_RUBBLE` 268, 200 falling blocks thrown, mobs and items within
  `SS_KILL` 260 killed. The middle is dug as it strikes and each trench as its point reaches it (`Wave`: `plough_t`),
  then lined from the middle out; the ~1,000 chunks within 276 (`SS_READ` + 4) are force-loaded from the moment it
  fires. Knockback 0.75 out and 0.55 up, none past 500 (`Act::Shove`, KNOCKBACK). The wheel's FLASHES row (FULL or
  SOFT, `uplink::Row::Flash`) is the same setting as `/orbital impactframes on|off`; the pass reads it as `ss_soft`.
  **Photosensitivity:** the sun's flare on each star's beat and on the release, each star's flash, the release's flash
  and ring, the impact's flash lighting the land, and the HUD's stars blinking 2.3-2.9 times a second for about 3 s from
  19.5 s; SOFT makes them slow pulses.
- **The Colossi** (`strike/colossi.rs`, `shaders/colossi.wgsl`, assets `mod/colossi/`; 34 s, `CL_LEN`; laser index 23,
  pass 19, the wheel's EARTH class; held back natively, `HELD_BACK`) is the one laser
  built from models you hand it: five stone giants 206-230 blocks tall (`GIANTS` in tools/colossi_assets.py; `CL_K` 4.4
  times the first design's 50; the most a block statue can be under the build limit) in a ring 300 out (`RING_R`,
  `RING_DEG`). Each rises in heaves from 0.2 s + 0.2 s a giant over 6.5 s (`T_RISE0`, `T_RISE_STEP`, `CL_RISE_S`; the
  pass's `cl_rise`), stamps a foot 3.2 s times its own lead before each blow, heaves its hammer over its shoulder and
  slams it into the ground in front of it (`slam_point`, 40 of its mesh units ahead of its pelvis): first blows at
  11 s + 0.6 s a giant (`slam1`), then a ragged combined blow rolling over about half a second in an order dealt
  each strike, the last landing at 18 s (`slam2`, `SLAM2`, the pass's `CL_T2`). Each giant moves its own way
  (`CHARACTER`: eager, stiff, showy, brute, wary, dealt round the ring by the target block, `character`; its lead into
  each blow `leads`, its crouch, arch, twist, posture, head, restlessness and reaction: record words 26-34). The cracks
  from the five blows lunge on to the middle in five jolts (`cl_run`, 18-20 s) and meet in a blast at 20 s (`CL_HIT`;
  no beam from the sky, though the sound and the shakes still call that moment `T_BEAM0`); from 20.9 s its light climbs
  each hammer and the arms holding it, which burst at 22.4 s + 0.15 s a giant (`CHARGE`, `BURST`, `BURST_STEP`; the
  pass's `CL_CHARGE`, `CL_BURST`, `cl_tb`; which arm pieces go is `BURST_MASK`, the same masks as `GIANTS`, whose
  `burst` leaves them out of the statues and drops whatever no longer joins the ground). From 0.2 s after its burst
  each goes down on one knee, in three catches, and shudders to a stop at 24.3 s (`CL_SETTLE`): from then the giant
  drawn is exactly its statue. A line sweeps down each from 25 s, 0.3 s apart, 4.5 s each (`T_SWEEP0`, `T_SWEEP_STEP`,
  `CL_SWEEP`; the last done at 30.7 s), only showing the blocks already there. Terrain on: force-loads the chunks in
  the square within 400 of the target (`LOAD_R`, `load_rows`: about 2,600) from the start, let go at 33.5 s; kills
  every mob and item (not players, not falling blocks) within 470 at 20 s (`KILL_R`). **The torn land** round each giant
  (`hv_setup`, `hv_drive`, `hv_chunk`): every column out to ~115 from its feet and round its hammer's strip is read
  (`world.read-columns`, 36 under its top, `HV_READ` 24 chunks a read asked about 1.2 s before its first is due) and
  torn up a chunk an edit from its feet out, 0.4-4.8 s after the giant starts up: everything standing cleared whatever
  its height (leaves a little further, so no crown hangs), the ground broken into plates (`frac`, the pass's `cl_frac`,
  step for step: 9 cracks radiating from its feet, branching, dug 2-7 down and running on past the torn edge; plates
  in staggered rings, each tipped its own way, a fissure 1-2 deep along most of their edges), each plate one family of
  blocks (`HV_FAM`: deepslate, stone and tuff near its feet and at the cracks' lips, coarse, rooted and plain dirt,
  packed mud and gravel further out; sand or red sand under a desert's), the heap (`Heave::terms`, the pass's `cl_mh`)
  on each column's own ground, through any water, in up to 3 lifts 0.6 s apart (`HV_STEPS`, `HV_GAP`), its top the
  land's own surface (`hv_surface`: grass, snow, sand...), the earth at each stance foot as it stamps and the lip round
  the hammer (and what stands there) as it lands (`HV_AT_BLOW`); a ragged edge (`Heave::edge`), nothing inside the
  crater, columns holding a chest, barrel, furnace and the like left as they are (`hv_kind` 5); a chunk not loaded is
  asked again, a column first, till 19 s (`HV_LAST`). The colours of what it tears up go to the pass at `HV_COL`
  (`cl_heapcol`); with the terrain on the pass draws no heap outside the crater (flags bit 3). `hv_drive` runs by the
  real clock (`strike::clock()`, see below). **The crater** (`Crater`, `cr_column`): ~317 across (`CRATER_R` 158, 36
  CL_K), its edge wandering 9% and pulled out in lobes up to 16% along the five crack lines (`CR_LOBE`), ~62 deep under
  the target's ground (`CRATER_D`) and 8 more in a pit in its middle, in terraces about 6 deep (`CR_STEP`) broken into
  slabs ~22 across (`CR_SLAB`), lined by depth (`cr_stone`: the land's own stone, then tuff and stone, deepslate,
  blackstone and basalt deep), its risers blackened in patches, a few glowing pools of verdant froglight in the pit;
  land over the target's ground cut back from the edge in a stepped slope (`CR_SLOPE`); a broken rim of overturned
  earth and rock up to ~11 high (`CR_RIM_H`) within ~26 of the edge (`CR_RIM`); fissures (five towards the giants'
  blows from 8 out to ~258, and between each two giants one from inside the crater out to ~283 (most strikes) and one
  from near its edge out to 253-293), 6-15 wide and deep in the crater, narrower and shallower out past it, bedded in verdant froglight, dark prismarine, sculk and
  blackstone with dark lips. **The blast field** past it out to 384 (`BD_R`, `Crater::zone`, `bd_fell`, `bd_rock`): trees
  felled lying pointing away from the middle out to about 82 past the crater's edge (`BD_FELL`; some knocked flat
  further), snapped and stripped to about 150 past it (`BD_SNAP`), crowns thinned from the top in patches and snow
  shaken off out to `BD_R`, the ground scorched in tongues (blackstone, basalt, coal block; coarse dirt, podzol,
  gravel; singed), boulders and rubble in 21 rays (`BD_RAYS`); a column never loaded is done by the heightmap out to
  `TREE_R` (308) only; nothing within a statue's box or a giant's torn land (`Crater::clear`). Its stages
  (`cr_setup` at 7.85 s, `cr_list`, `cr_run`): the field and the crater's edge chunks clear of the torn land read from
  8 s (`BD_SETUP`, a stage every `BD_GAP` 0.1 s, `BD_AHEAD` 4 reads in hand), the crater's middle from 12 s
  (`CR_SETUP`, every `CR_GAP` 0.1 s, `CR_AHEAD` 3), the edge near the torn land from 18.2 s (`CR_ASK`, a stage a tick);
  `world.read-columns` 34 under each column's top (`CR_BELOW`), six chunks a read (`CR_PART`). A chunk's blocks are one
  edit, due as the front reaches its nearest column (`cr_when`: 20.15 s + 140 blocks a second out to ~228, `CR_READ`,
  then 110 a second, `BD_WAVE`: the bowl in by ~21.3 s, the rim by ~21.8, the field by ~23.2).
  `the_crater_goes_in_as_the_blast_hides_it` (hills, a river, trees) and `the_field_and_the_wrecks_over_a_snowy_forest`
  play it; `CR_MAP=file.ppm` draws it from above. **The hammer wrecks** (`hm_wreck`, `hm_pieces`, on the floor the
  crater's stages leave within `HM_R` 64 of each blow, `Crater::floors`): the head's stump buried across the blow, its
  top 6-14 over the floor, broken off at one end, the shaft's stub (18-44 long) leaning back towards the giant, in
  polished deepslate, deepslate tiles and bricks and tuff bricks with dark prismarine and froglight in the breaks, and
  11-15 fragments out to 46 (`HM_FAR`); the stump at 24.95 s + 0.25 s a giant + 0.05 (`HM_AT`, `HM_STEP`), the
  fragments in two edits as they land after it; all seeded from `Crater::seed` and the giant only. **The statues**: five
  kneeling statues (`STATUE_POSE` in tools/colossi_assets.py, posed by tools/colossi_pose.py; about 38,000-74,000 blocks
  each, some 300,000 in all, their grids 137-177 high and set 9 into the ground, `BURY`), read out of `statues.bin` from
  21.6 s + 0.3 s a giant (`statue_read_at`: `Statue::cells` a stage, `Cells::by_chunk` the next), handed to the world a
  few chunks a stage (`place_statue`, `STATUE_STAGE`), every edit of giant g's at 24.45 s + 0.1 s g (`STATUE_AT`,
  `STATUE_STEP`: after `CL_SETTLE`, before its line), one per chunk column, the chunk with the highest block first,
  each chunk once, hidden inside the giant the pass still draws over them till its line reveals them;
  `cl_edit_profile` (ignored) prints the edits a quarter second at a time and each statue's margin before its reveal.
  The meshes in the repo (`mod/colossi/*.bin`) are built from the owner's Tripo models (GiantA, GiantB, Hammer: not in
  the repo) with `tools/colossi_assets.py --models DIR`; **never run it without `--models`**: it would build from
  stand-ins (`tools/colossi_standin.py`) and replace them. `--reuse` packs the converter's output already in its work
  folder (only the packing and the statues' pose run); a fresh build needs the converter
  ([model2mc](https://github.com/Stink-O/model2mc)) and its `.venv`.
  Its impact frames (`cl_if`, half a second of hard cuts as the land bursts at 20 s, `cl_spikes` in the half-size
  stage) and the blast's white flash obey `/orbital impactframes on|off` and the wheel's FLASHES row (FULL or SOFT,
  `uplink::Row::Flash`, the same setting as the Six Stars'): off sets params[15] bit 2 (`flags_of`) and `cl_soft` leaves the
  frames out and holds the flash down. **Photosensitivity:** a note goes with it in the README and the release notes.
- **The Unloading** (`strike/unloading.rs` the plan and the chunk schedule, `strike/ul_land.rs` the real chunks'
  columns read and packed for the pass, `strike/ul_sounds.rs` the sounds' schedule, `src/void.rs` the player caught
  and carried; `shaders/unloading.wgsl`, `unloading_void.wgsl` and `unloading_fall.wgsl` its pass;
  `tools/sounds_unloading.py` its sounds; 46.3 s, `UL_LEN` (the picture is done by about 43.05 s, `UL_SWP` +
  `UL_SWP_END`: the end's sound rolls away for the rest), reaches 1000 blocks; laser index 24, pass 20, the wheel's
  EARTH class; held back natively, `HELD_BACK`). No beam: the world is scanned, lets go and falls into a void from the
  horizon inward, the sky with it, until one chunk is left; then it loads back as a wave from the middle outward, the
  scan is answered by a wave coming in from the horizon, which leaves the world dim behind it, and from the aimed
  block the world is switched back on (the boot). The last chunk is the chunk aimed at (`ul_cc`,
  `UlGeo::last`), anywhere within the designator's reach, and never goes (lib.rs's `fire` logs the aim: `unloading:
  aimed at ...`). **The scan** (0 to `UL_SCAN`, 3.2 s; the pass only): a charge at the aimed block (`ul_aim`: the
  rings of blocks round it lighting from eight out in to it, a post of light 60 high on it, the last chunk's border
  lit) until `UL_SCAN_T0` (0.3 s), when the block flashes and a front leaves it over the land and over the sky's
  plane, some 14 blocks a second at first and `UL_SCAN_R` (1200) out at 3.2 s (`ul_scan_r`, `ul_scan_at`;
  `UL_SCAN_FAST`, 6400 a second, from there, so everything in sight is scanned before `UL_SWEEP0`). Behind the front
  the land is drawn for a moment as data (its own shading in the scan's blue in bands four blocks high, every block's
  outline, the height's contours every fourth block on its sides, a tag of 4 by 4 blocks on the top of each chunk that
  goes singly) and every chunk's border is left lit (`UL_GRID_COL`); a glow builds along the horizon as the front gets
  there. Nothing of a chunk or a sky tile goes wrong before the front has passed it. **One schedule** says when each
  chunk goes and comes back (`ul_when`, the same in the pass and in Rust: `ul_pass_in_step`): past the horizon
  (`UL_DF`, 70 chunks) from 3.5 s (`UL_SWEEP0`), the far land from 70 chunks out at 4.1 s (`UL_FAR0`) in to 11
  (`UL_RC`) at 9.2 s (`UL_T0`), in squares of 8, 4 and 2 chunks (`ul_tile`: from 50, 26 and 14 chunks out), seen only;
  then the real chunks, every chunk within about 11 of the last (its rim ragged by `UL_RAG`; about 380 of them,
  `ul_real`, the test holds it to 300-460; a chunk within 104 blocks of the last is always one, the test's `UL_NEAR`),
  single chunks closing in from about 8.6 s to 24.4 s with one in twenty a straggler 1.5 to 4 s late, the eight round
  the last one at a time from 24.8 to 26.9 s (0.3 s apart, in an order of the seed's; `UL_T1` is 27.2); the last chunk
  alone to 32.2 s (`UL_RELOAD`); then the world back over 4.55 s (`UL_RELOAD_LEN`, to 36.75 s) as a wave from the
  middle outward: the sky's tile d chunks out is back in its place at `ul_back(d)`, `UL_RELOAD` + `UL_BACK0` (0.95
  s) + `UL_BACK_RUN` (3.05 s) d / (d + `UL_BACK_D`, 22) s, and `UL_BACK_GAP` (0.45 s) later past `UL_BACK_MID` (2.3
  chunks): the four tiles over the last chunk at about 33.2 to 33.4 s, nothing further out until about 33.9 s, then
  ring after ring, quickening (34.6 s at 11 chunks, 35.1 at 22, 35.9 at 70, the furthest by 36.65), the land under
  each tile `UL_BACK_LAND` (0.12 s) after its sky, the land past the horizon by about 36.8 s. **A chunk's going**
  (`ul_stage`): in its last 1.4 s its border lines come up
  (`UL_PRE_LINES`), from 0.9 s its textures are flat (`UL_PRE_FLAT`: each block face the one colour at its middle,
  found by reprojecting it), from 0.45 s it is the missing texture's pink and black checker (`UL_PRE_CHECK`,
  `ul_missing`; both are drawn by the face in front of a pixel that is seen through a hole in a cut-out block, leaves,
  `ul_hole`, and on the face the point itself lies on, `ul_face_of`: drawn by each pixel's own depth and the face
  found from its neighbours a tree was a noise that boiled as the eye moved); then it lets go and falls (`unloading_fall.wgsl`: `ulf_fall`, `ulf_tile`). Every tile that goes (a
  chunk, or a square of 2, 4 or 8) is a prism on its own footprint from the world's bottom to its top: it gives for
  `UL_GIVE` (0.15 s), drops under `UL_G` (17 blocks a second squared; `ul_drop`) tipping about its middle, its top
  outward, is drawn for `UL_FALL` (5.6 s) and sheds the checker a block at a time as it starts (`ULF_SKIN`); its sides
  are the bare side of a chunk a block at a time (grass, soil, stone, deepslate under 0, bedrock at the foot:
  `ulf_strata`). The real chunks carry their own columns, and so do the far land's single chunks round them (every
  chunk that goes by itself and is no real one, out to where the far land goes in squares 14 chunks from the last:
  `ul_read`, some 615 chunks in all; those are never taken out, but they fall a chunk at a time right beside the real
  ones, and read off the game's picture a chunk seen from close by changed its height and its shape as the eye moved):
  read from the world as the strike starts
  (`world.read-columns`, `READ_BELOW` 32 under each top, `GROUP` 48 chunks a query in the order they go, `IN_FLIGHT` 2
  queries out at a time, a stage a tick: `ul_land_step`), each column a word (`ul_col`: its top, how far under it its
  ground is under a crown, a pond or snow, both materials, the crown's thickness, a trunk and its wood), a chunk given
  to the pass whole (`ULF_CHUNK`, 258 words, from `ULF_COLS` of `mod_data`) and drawn in the game's own textures close
  to (the `atlas` capability: `ulf_mats`, `ulf_face`, bindings 8 and 9), in `sh_land.rs`'s colours far off and where
  the game gave none. A chunk not loaded is asked again every half second (`AGAIN`), none within `ASK_BY` (0.35 s) of
  its going (with the terrain on a later answer would read the hole), and the read is given up at `LAND_BY` (8.2 s, a
  second before `UL_T0`: from then the stages are the real chunks' going); a real chunk whose columns never came falls
  as a plain prism in the land's middling colour, a far single one is drawn from the picture as the far squares are
  (logged `unloading: N chunks' columns never loaded; they fall as plain prisms`). The land is read with the terrain
  on or off. The far squares (2, 4 and 8 chunks a side) are never read, so their tops are taken from
  the game's own picture: how high one stands is found there alone (`ulf_far_top`: one fixed column's own height, the
  middle's or failing it one of four round it, so it is the same from wherever the tile is seen: a point of the column
  is hidden, land drawn in front of it, or seen through, and the height at which the one turns into the other is
  bisected between the world's bottom and 330 until it is known to within what the depth can tell, a block or two,
  the first look at the target's height and the next where the land just seen points, just over its height or just
  under it, so level land takes three or four looks; taken only if the tile's own land is seen right there, about as
  high, and then that land's own height; a column all off the picture, or over its top, is not read at all, and a tile
  with none readable is as high as the land at the picture's edge nearest where it stood, or as the sight line over
  what hides it; a tile with only sky on its column is not drawn; four looks at 394 blocks left the height known to
  25, and a tile seen at a low angle stood now at its own height and now at the target's as the eye moved. How a far
  tile turns as it falls is set by the target's height, never
  by that reading). Everything of the pass is worked out from the last chunk's low corner (`ul_lcam`: the camera's
  place less that corner, its rest added after), never from the camera's place in the world as one f32, which five
  million blocks out has half a block's steps, and a point of its top, put back where it stood, is looked up there
  for its height and its colour (`ulf_seen`); its bare side stands only where the picture has land (a point of it seen
  through on the picture is in the air at the tile's edge, and no wall is drawn up to a tree or a rise standing
  further in), and its missing texture lies at the land its colour is taken from, as it lay on that land before it let
  go. A ray's walk through the tiles (`ulf_fall`) stops only at what lies wholly behind what it has already met, never
  at the first slab or level with a hit: a tipped tile reaches over its neighbour's ground, and stopping early drew
  slivers of the further tile through the nearer one's edge; and a tile is drawn the hair of a second the table's
  times and the pass's own (`ul_when` worked out again for the pixel's chunk) can differ by before it goes and after
  it is back, so no frame shows neither the land nor its tile. As the world loads back the land rises into place just behind its own
  sky, the
  fall played backwards (`ULF_RISE`, 1 s), taking the checker on again over its last fifth of a second, and is the
  game's own after a tenth of a second of checker and one of flat colour. **The sky** is tiles on a plane 240 over the
  target's ground (`UL_SKY_H`), 2, 4 and 8 chunks a side (`ul_tile(c, 1)`), going by the same front a little behind
  the land's (`ul_sky_when`: all gone by `UL_T1` - 0.4), the game's clouds with them (they are in the depth:
  `UL_CLOUD_Y`). A tile goes through the checker (`ulv_checker`) and comes down as a plate (`ulv_plates`, `ulv_pose`):
  a slab the size of its tile, most swinging down from one edge that holds a moment longer, slower than the land,
  drawn for `ULV_LIFE` (12 s), the sky's own colour coming back on it square by square (one plate in eight keeps the
  checker all the way down); the far sky past `ULV_SHEET` (170 chunks) comes down as one sheet. As the world loads
  back a plate does nothing until the wave is all but on it; then its fall is played backwards, tumble and all, some
  ten times as fast as it fell (`ulv_sp`, `ulv_up`): one long gone comes up out of the dark from `ULV_UP` (11 s, and
  up to `ULV_UP_MORE`, 0.6 s, more) of fall down, some 460 to 500 blocks under the sky's plane and well under the
  land, leaving fast (`ULV_UP_V`), and is still moving as it reaches its seat, where it stops hard; one still falling
  as it is called back (the last few round the middle) falls on a moment, is slowed, turned and brought up from where
  it was. The way up takes `ULV_RISE` (0.66 s) near the middle and up to `ULV_RISE_FAR` (0.5 s) longer for the
  furthest (`ulv_rise_len`), `ULV_RISE_MID` (0.22 s) longer for the four over the middle, which lock before the next
  set off, each plate's own up to 10% shorter or longer (`ULV_RISE_VAR`, `ulv_rise_of`), none setting off before the
  reload: what is on its way up at any moment is a ring of plates, lowest at its outer edge, and the ring runs outward
  (`ulv_rise_d`: how far out they have set off). Each plate is in its seat as its tile is back (`ul_sky_back`:
  `ul_back` and 0.06 s either way), the far sheet with it, the last of the wave. A plate takes the checker on again
  only in the instant before it seats, and its tile is the checker for under a tenth of a second more; as it locks the
  tile flashes pale and its outline stays lit for 0.4 s (fs_main; none of that from `UL_FIN`), so the seating shows as
  a thin ring of checker and a line of light running out across the sky. A plate
  never touches the player: one whose fall would bring it within `ULV_BODY` (4 blocks) of the line from their eye to
  their feet is moved aside, level, the move eased in while it is still high (`ulv_dodge`), and not from where the
  player is now but from an anchor the mod eases after them (`UlAnchor` in strike/unloading.rs; lib.rs writes its
  words, 3 (`ULA_WORD`) to 15 of the table, on each tick they change: it follows with a time constant of 1 s and no
  faster than 5.8 blocks a second, carries where they are heading 3 s on and the eight places last kept, so a plate
  takes its side once and keeps it, and further than 24 blocks from them it lets the dodge go while it is put on them;
  keep the pass's `ULA_*` in step: `ul_anchor_in_step`), so a plate drifts and never slides with the player; and close
  round the body every plate thins to nothing. **The void** behind it all (`unloading_void.wgsl`: `ulv_void`) is a
  place, fixed in the world: the game's chunk grid carried on for ever (a post at every chunk corner, a heavier one at
  every 4th, 16th, 64th and 256th, standing only where the world has gone: `ulv_posts`; the grid again on levels far
  below and above: `ulv_levels`), other loaded worlds in it (`ulv_isles`: discs of tiles some 700 to 1,900 blocks
  across under a dome of their sky's glow, four of them neighbours near enough to make out their chunks, some
  unloading through the strike and loading back as ours does), the lights of worlds too far to make out
  (`ulv_lights`), and four signs hanging round the world, one on each of the grid's bearings (`ulv_sign`:
  `ULV_SIGN_D`, 1280, from the last chunk's middle and `ULV_SIGN_Y`, 128, over its ground, 100 by 14 cells of 16
  blocks, each thrown up from a projector below and behind it), in the pass's pixel font (`ul_text`): "Unloading
  terrain" over a bar draining, printing in from 3.6 s (`ULV_SIGN_ON`); "Loading terrain" and the bar filling from
  `UL_RELOAD` (full at 35.75 s); "Terrain loaded" from `UL_FIN`, printing out from 37.35 s (`ULV_SIGN_OFF`).
  Everything in it is found by walking grids along the ray. **The finale** (from `UL_FIN`, 36.75 s, as the last far
  land seats): the horizon lights, the signs show once more through the sky that is back in front of them
  (`ulv_sign_over`) and flare, and at `UL_FIN_GO` (37.05) one wave leaves the horizon (`UL_FIN_R`, 1200 blocks out)
  and comes back in over the land and the sky, fast far off and slowing all the way (`ul_fin_r`, `ul_fin_at`), a wall
  of the lattice between its two fronts (`ul_fin_wall`), each tile of the sky the void's dark for a moment behind it,
  running down the hole's sides at `UL_FIN_DOWN` (240 a second). What it has passed, the land and the sky over it, is
  left dim and cold (the standby: `UL_STANDBY`, 0.8 of the way to a blue-grey at 0.62 of its own brightness, coming on
  over 0.45 s) until the boot switches it on. It closes on the aimed block `UL_FIN_RUN` (2.6 s) later (`UL_FIN_SEAT`,
  39.65: the block and those round it flash, and the wall gathers into a post of light from the ground to the sky's
  plane, a glow about it, which goes out from its foot upward; nothing of the finale's own is left by `UL_FIN_OUT`,
  40.95). **The boot** (the world switched on: the `UL_SWP*` constants; ul_sounds.rs and the sounds' builder call its
  front the wall of light and the last scan; from `UL_SWP`, 39.75 s, a tenth of a second after the seat; the pass
  only): one front leaves the aimed block and runs back out over the land, `UL_SWP_A`
  (exp(`UL_SWP_K` s) - 1) blocks out s seconds on, `UL_SWP_A` 80 and `UL_SWP_K` 1.4 (`ul_swp_at`, `ul_swp_r`,
  `ul_swp_v`: 112 blocks a second at first and faster all the way, 81 blocks out at 0.5 s, 244 at 1, 573 at 1.5, 1,236
  at 2; nothing waits longer than `UL_SWP_RUN`, 2.05 s), all of it in the green of what is sound (`UL_OK_COL`, the
  signs' bar's). As it leaves, a thick column of light stands on the aimed block from the ground to the sky's plane,
  swelling with the seat's flash and going out from its foot upward within about a second, and the land round the
  block is lit for an instant. On the front stands a curtain of light from the land to the sky's plane
  (`ul_swp_wall`): thick near the land, thinning upward and gathering again under the sky, a post in it where it
  crosses a chunk's border and a rule every sixteen blocks up, white-hot at its foot (a band `ul_wall_h` high, 5
  blocks and 3 more every 100 blocks out, a line along its top) where it follows the land's every rise and fall, its
  height over the land read off the depth; over the hole it stands where the land was, a veil of its light hanging
  down under it. As the front reaches the middle of the square a chunk goes in, the chunk is a drawing of itself in
  light (its own shading in the green, every block's outline, every fourth block's height along its sides, its border
  bright, a pool of light at its middle); `UL_SWP_HOLD` (0.4 s) later, and up to 0.25 s more, each its own, its
  textures are back with a flash. On every chunk the front has reached a pillar of light stands from the land to the
  sky's plane (`ul_swp_pillars`; over the hole from its floor; none within 12 blocks of the aimed block): up within
  0.07 s, standing `UL_SWP_HOLD`, then letting go of the land and drawn up into the sky, gone `UL_SWP_LIFT` (0.55 s)
  later, so at any moment they are a ring of hundreds that runs outward; one a chunk near the eye, every second,
  fourth and eighth chunk's further off (`UL_SWP_SEEN`, 18 grid lines of each kind). What lies under the target's
  ground round the middle (the hole's sides and floor) the light pours down at `UL_SWP_DOWN` (260 a second), a layer
  of four blocks at a time down a side, never longer than `UL_SWP_POUR` (0.6 s). The sky answers on its plane: the
  front crosses it over where it is on the land, and each tile it has reached is the void's dark behind its own green
  outline until the sky is back in it, with a flash. The real zone's outline and the last chunk's border, left lit by
  the finale's wave, go as the front passes them; nothing of the boot is drawn further out than `UL_SWP_FAR` (1280
  blocks; it thins away from 900); a thin green line shows along the horizon as the front gets there (from about 41.3
  s); and nothing of it is left `UL_SWP_END` (3.3 s) after it left, at 43.05 s: the plain world from there to
  `UL_LEN`. **What it does to the world** (terrain on): each real chunk is deleted on the tick the
  pass switches it off (`ul_chunk`: one edit a chunk, every column air from just over the world's bottom layer to the
  build limit, -63 to 319 in the overworld, through `world.edit-blocks`; nothing round it is told, so its neighbours'
  sides stand bare and water and lava at them stand as walls until something disturbs them), every mob and item in it
  killed with it (not players), and the 841 chunks within 14 of the last are force-loaded from the moment it fires
  (`ul_load_rows`), let go a second before the end. It leaves a hole on the chunk grid about 350 blocks across down to
  the bottom layer of bedrock, the last chunk standing in its middle; chests and the like in a deleted chunk go with
  it. Word 2 of the pass's table says the terrain is on (`ul_table`), and the real chunks then stay gone in the
  picture too (`ulf_dirs`). The camera shakes as each of the eight goes, as any real chunk within 2.6 chunks of the
  player goes (terrain on), faintly for 0.8 s from `UL_FIN`, and at the end (the plan's `shake`s, their strengths out
  of 1): a jolt on the seat (0.2), a harder one as the boot leaves a tenth of a second on (0.42), two aftershocks 0.3
  and 0.46 s after the seat (0.2 and 0.13) and a hum of 0.07 for 1.5 s from 0.6 s after it. **The void's carry**
  (`Void`, lib.rs's
  `void_tick`; only with the terrain and KNOCKBACK both on): a player `FALLING` (8) ticks in a chunk that has gone,
  falling or already down in its hole (`SUNK`), is caught: their fall slowed to a stop over 0.8 s (`CATCH`), then,
  through `world.carry-player`, drawn up to 26 (`OVER`) over the higher of where it caught them and where it will put
  them, across (none until within `TURN`, 12, of that height, so the hole's side is cleared first) and down over the
  last 48 blocks (`DESCENT`), at most 2.4 up and 2.8 across a tick (`UP`, `ACROSS`), its move never changing by more
  than 0.22 a tick (`SLEW`), the height it crosses at raised 2.5 a tick while land bars the way (`BARRED`, `RAISE`,
  `MOST_RAISED`). They are put down at the last chunk's brink on the side they came from (`UlGeo::put_down`: 5.5 from
  its middle, or the nearest dry, level ground to that; its columns' ground asked through `world.surface-height` as it
  fires), let go a block over it (`DROP`) with a small push that keeps a creative player out of flight, their view
  brought round as they come in to look out from the last chunk the way they came (at most 3 degrees a tick, `FACE`;
  `/orbital carryview still` leaves it theirs). One standing on far land, which is seen to go and never taken out, is
  taken from it the same way once it has gone from the picture (`UlGeo::far_gone`: a quarter of `UL_FALL` after its
  time, until that land is back) and carried all the way. It takes them as often as their chunk goes, none from
  `UlGeo::until` on (`UL_RELOAD` + `UL_BACK0`, 33.15 s, as the first of the sky seats); it gives up and lets go 16 s
  after it began plus 0.03 s a block of the way (`GIVE_UP`, `GIVE_UP_A_BLOCK`);
  Resistance V for 30 s for a player not in creative or spectator; a flying player is left alone (the take for
  filming); sneak held half a second breaks free, and they are then left alone until they have stood a second on land
  that is still there (`REARM`). A stopped strike lets go of one in its hands. Terrain off: the same picture, the real
  chunks back with the rest as the world reloads, nothing deleted, nobody carried. **Its sounds** (40 files,
  `unloading.*`, built by `tools/sounds_unloading.py`, whose docstring is the description): the land (rock cracking,
  stone grinding and sliding, trees going, a long low rumble) and the designed voice over it (the scan's twelve beats,
  the switch-off on everything that goes, the switch-on on everything that comes back) are both cut from the CC0
  recordings the builder reads (ten in `tools/sound_sources/unloading/`, whose README says which seconds of each, two
  of the Earthquake's and two of the Sky Breaks'; credited in NOTICE); what is synthesised is the boom (below), the
  chime the scan opens with (its charge and ping), the chime on the seat (the same notes an octave up, `tone`s) and a
  soft low under the void's catch, and no other laser's built sound is used. `VOICE` picks the designed voice in the
  mod (2, glitch: the land's own sound failing as an audio
  buffer does, a grain of the land's rumble and stone or of a rock break put through one of six gestures, `gesture`:
  fixed for each beat of the scan, `SCAN_GEST` (light and without lows until the last three, `HEAVY_FROM`), drawn for
  each switch-off, `OFF_GEST`; the finale has no beats: the wave's air and the land's breaks turned round, gathered
  into the seat; and in the long beds `land` and `horizon` the world's sound failing while it falls, `glitches`: the
  bed dropping out for an instant, a stretch of it caught and repeated, light glitches of rock across it, more as it
  closes in; 1 struck and 3 pressure are built for listening only: `--voice N --scratch DIR`), `CHIME` the scan's
  chime (5), `FULCRUM` the chime on the seat, the file `chime` (4: an octave over the scan's, short and exact, its
  first instant caught three times closing on it; `fulcrum`), `DONE` the end's sound (8, the read-out, locked to the
  boot's front, whose law the builder reads from the pass, `UL_SWP_A` and `UL_SWP_K`: its air racing out, its pitch
  falling as it goes (`moving_air`: the waterfall whole and the rock sliding slowed, laid together and carried by the
  movement, the same as the wall's air going by the player and drawn up with the pillar in `pass`), a tick for every chunk the front passes until they are one rising zip, real weight as it
  leaves, then the land's rumble and stone sliding far off rolling away to the file's end, `done_real`, `roll_away`;
  no note in it; 6.6 s long, over as the strike is, some 3.2 s after the picture; the other `DONE`s, 9 the surge and
  10 power returning among them, and the other `FULCRUM`s are built for listening only: `--done N` or `--fulcrum N`
  with `--scratch DIR`), `BOOM_TRIM` where the synthesised boom is left (whole under the drop and the eighth,
  `drop_sub` and `last_sub`; 10 dB down under the slabs and 9 under the rings; none under tears, plates and the
  reload's seatings, and none from the reload on, a swell of the real rumble under 150 Hz in its place, `low_swell`:
  `seat_sub` is that alone), `heavy` the weight the ending has in the boom's place (three heavy stones landing as one,
  slowed, with the breaks' own lows: the reload's turn, each seating, the seat, the end's sound, the land back on in
  `pass`), and `DEEP` plays the
  stone recordings 1.8 to 2.7 times as long where they slide and grind, an octave and more down for most. `ul_cues`
  (ul_sounds.rs) is the only schedule, every time taken from unloading.rs's clock. Every cue follows the player (`at:
  None`: the game plays it dead centre), and most are stages worked out as they come due for wherever the player is by
  then (`live`), so one carried in hears what is near them: `scan` at 0 (its twelfth beat on `UL_SCAN`), `drop` with
  `drop_sub` on `UL_SCAN`, `horizon`, up to 14 `slab_*` for the far land's squares nearest the player (`slabs`:
  `_near`, `_mid` or `_far` by the distance), `land`, a second of the schedule a stage (`window`): a `tear1-5` for a
  real chunk within 5 chunks of them, a `thud1-3` for one out to 30, a `sky1-3` for a plate of the sky over them,
  never two of a kind together and no take twice running; then `ring1-4` for the first seven of the eight, a step
  lower and louder each time, and `last` with `last_sub` for the eighth (`eight`), `hold`, `reload` on `UL_RELOAD`
  (the wave, in the builder's `reload`: the turn, something heavy taking hold; the first plates up from right under,
  a sheet of air swelling, the fall's sound turned round, and seated hard overhead at `UL_BACK0`, the heaviest; a
  beat with nothing; then twelve seatings on `back_at`, the builder's `ul_back`, from about 33.9 to 36.4 s, each a
  shorter sheet of air, a switch-on and rock seating on rock, sooner after the last, smaller, darker and further off,
  out to the horizon; the world's air coming back under it all), `finale` on `UL_FIN`, `seat` with `seat_sub` on
  `SEAT_AT` (`UL_FIN_GO + UL_FIN_RUN`, 39.65 s), `chime` with its note on the seat (`CHIME_LEAD`, 0.6 s, into its
  file; at full from anywhere), `done` on `DONE_AT` (0.1 s on, `UL_SWP`, as the boot's front leaves; at full from
  anywhere), and `pass` as that front reaches the player (`pass_after` their distance from the last chunk's middle,
  the front's own law, `SWP_A` and `SWP_K`, never later than 2 s; its moment `PASS_LEAD`, 0.4 s, into its file; 0.4
  of its level within 8 blocks of the last chunk's middle, all of it from 58; worked out half a second before the
  seat for where they are then: its air going by, then half a second on their own land slamming back on and its
  pillar drawn up into the sky, the builder's `passing`); `done` and `pass` are the last things cued. What
  happens at the last chunk crosses to its far take between 250 and 600 blocks from it (`tiers`: `ring_far`,
  `last_far`, `seat_far`), and what is far off is late by the distance at 343 blocks a second, never more than 1.5 s
  (`late`; the seat's far take never more than 0.4 s, `SEAT_LATE`). The void's own `unloading.caught` is void.rs's.
  ul_sounds.rs's tests hold every cue to its file, to sounds.json and its subtitle, and to the strike's end, and
  `ul_the_wall_of_light_is_the_pass_s` holds `SWP_A` and `SWP_K` to the pass's; `ul_write_cues` (ignored) writes a
  strike's cues for the builder's `--listen DIR
  --cues 60=FILE`, which mixes them as the game does. **Its table** (`mod_data`): words 0-15 the header (`ul_table`: 0
  `UL_MAGIC`, 1 a slot for the dirt block's layer in the game's block sprites, which the plan leaves empty
  (0xFFFFFFFF) and no pass reads, 2 the terrain, 3 to 15 the anchor; the pass reads 0 and 2 and the anchor), from
  `UL_LAND` (16) the falling land's (ul_land.rs: `ULF_MAGIC`, the land's middling colour
  and how many chunks are in; the materials, four words each, from `ULF_MAT`; the chunks' directory from `ULF_D0`,
  three words a chunk within `ULF_R0` of the last: when it goes, when it is back, where its columns are; the tiles' of
  levels 1 to 3 from `ULF_DN`; the chunks' columns from `ULF_COLS`). Keep ul_land.rs and unloading_fall.wgsl in step
  (`ul_land_in_step`), and `ulv_ring` and `ulv_sky_ring` (the schedules turned round, in unloading_void.wgsl) with
  `ul_when` and `ul_sky_when`; the way back is `ul_back` in unloading.rs, in the pass and in the sounds' builder
  (`back_at`; `ul_pass_in_step` holds `UL_BACK0`, `UL_BACK_MID`, `UL_BACK_GAP`, `UL_BACK_D` and `UL_BACK_LAND`),
  turned round in the pass's `ul_wave_d`, `ul_back_d`, `ulv_rise_d` and `ulf_far_back`; the boot's law (`UL_SWP_A`,
  `UL_SWP_K`) is in the pass, in ul_sounds.rs (`SWP_A`, `SWP_K`) and read from the pass by the builder. **Its cost:**
  the pass has no half-size stage, so QUALITY does not change it; it is 234,284 bytes of the 262,144 the game takes,
  its comments included (it is no `[lean pass]`). In the game at 2560x1440 on an RTX 4070 Super, terrain on: flying
  and turning over the land 70 blocks from the last chunk its GPU time was 5.3 ms in the median, 7.7 ms in the median
  of its worst second (as the real chunks go) and 9.9 ms in its worst frame; flying low over the chunks as they go
  5.4, 8.4 and 12.7 ms; standing on the last chunk 2.6, 4.0 and 7.1 ms; carried in from the ground 2.6, 5.8 and
  9.3 ms; its busiest tick used 20% of a tick's fuel. A ray whose own pixel shows something beyond a far square's
  room is not tried against it (`ulf_fall`'s `seen`), which is most of what the far land's fall costs. `mod_soak` with
  `SOAK_LASERS=unloading SOAK_FULL=1`, six strikes a seed, had a worst tick of 16.0%, 12.8% and 17.8% on seeds 7, 9
  and 11. Preview views `ul*` (`unl=1` cuts the real chunks out of the scene from
  `ul_write_table`'s list; `ul_land_write` writes the falling land's table over the preview's land; `--set never=1`:
  the chunks east of x 64 never load, `terrain=0`: the terrain off; `ulanchor=X,Y,Z`: the anchor put there, standing
  still, for the views `uldg*` of a plate passing the player; `leafholes=1`: the trees' leaves cut out as the game's
  are; `farpic=1`: the far single chunks without their columns, from the picture; the pairs `ulrim`/`ulrimb`,
  `uldown`/`uldownb`, `ullow`/`ullowb` and `ulhill`/`ulhillb` are the same view from a fifth of a block, or a few
  blocks, to one side: what falls must be the same solid in both, and a difference is a flicker in the game).
  **Photosensitivity:** every chunk and every tile of the
  sky turns to a pink and black checker for 0.45 s before it goes, the falling land and the sky's plates wearing it a
  little longer, hundreds of them from 3.5 to 27 s; as the world loads back each takes it on again only as it seats (a
  plate in its last instant, the land over its last fifth of a second, a tenth of a second more once seated) and each
  tile of the sky flashes pale as it locks, its outline lit for 0.4 s more, a thin ring of checker and of light
  running out across the sky and the land from about 33.1 to 36.9 s; the aimed block flashes as the scan leaves it at
  0.3 s, a small tag on each chunk near the last flickers for 0.4 s as the scan passes, and a glow flares along the
  horizon as the scan gets there (2.6 to about 4.2 s) and again as the finale opens (36.75 to about 37.85 s); the
  finale's wave turns each tile of the sky dark for a moment as it passes, leaves the land and the sky behind it
  dimmed, and closes at 39.65 s in a flash on the aimed block and the blocks round it and a post of light; from 39.75
  s the boot crosses all the land and sky in about two seconds: a thick column of light on the aimed block and the
  land round it lit for an instant, a white and green front with a curtain of light on it from the land to the sky,
  the dimmed world back at its full brightness as it passes, every chunk for about half a second a green drawing of
  itself under a pillar of light (hundreds standing at once) and then its textures back with a flash, every tile of
  the sky dark behind a green outline and then back with a flash, the hole's sides lit a layer at a time, a green
  line along the horizon, all of it gone by about 43.05 s; the camera shakes as the last eight chunks go, faintly as
  the finale opens, and in four jolts and a hum over the two seconds from the seat. The pass reads no setting, so
  nothing softens any of it.
- **Minecraft is not part of this repo.** Horizon's prepared resources come from the user's own Minecraft Java 26.3
  (`horizon-prepare`). Don't download, bundle, fake or work around it.
- **Stock Horizon can't run the mod.** It needs the fork's build, release `orbital-mod-api-14` or newer (it adds `ui.paint`, `ui.overlay`, `ui.backdrop`, `ui.text-width`, `ui.metrics` and
  `input.poll-scroll`, which the wheel is drawn with, `render.post-ready` and `render.warp-ready`, a pass built off
  the frame, `render.distances`, and `world.read-column-states`, a column read that keeps chosen blocks'
  properties, for what is built on the Earthquake's moved land; the release `orbital-mod-api-13` added
  `render.set-view-offset` and `world.shift-player`, the Earthquake's walk on its moving plates, and
  `render.set-warp-data`, floats its world warp reads for the falling trees and slabs; `orbital-mod-api-12` added
  `render.set-hand-tint`, the hand and held item tinted each frame, which the Supervolcano dims with the land when
  `HAND_TINT` is on (off for now); any laser's plan can feed it a `HandLight`; and the chat's tree of mod commands, a
  registered name with spaces a path of words: `command_paths` in lib.rs registers `/orbital`'s; `orbital-mod-api-11` added `render.set-warp`, `render.hold-world` and
  `render.hold-world-within`, the Fold's; `orbital-mod-api-10` the `atlas` capability, the game's block textures in a
  post pass, which the Hurricane draws its flying blocks with;
  `world.carry-player`, the Hurricane's carry; and `game.player-flying`; `orbital-mod-api-9` skips a post pass the
  driver can't build instead of crashing; `orbital-mod-api-8` added `world.push-player`, the Nuke's knockback;
  `orbital-mod-api-7` added the half-size stage QUALITY FAST draws the
  Payload's, the Nuke's and the Rod's smoke with, `orbital-mod-api-6` `world.read-columns`, `orbital-mod-api-5`
  `world.surface-height` and `render.set-data`; older builds won't start the mod): a Linux x86-64 download on the
  fork's releases, or
  `cargo build --release -p horizon-client --features mods` in the fork elsewhere (ask first: it takes a while).
- **Tested on Linux only** (a user reports Windows 11 working, the fork built from source with `--features mods`; on
  macOS the Downfall's pass crashes Metal's compiler). On Windows and macOS keep fixes small and tell the user what you
  changed.
- Run `install.py` with the game closed. Don't touch the user's saves or settings beyond what it does.
- **Setting a player up:** `python3 orbital-setup.py --check` first (it changes nothing), then `python3 orbital-setup.py`.
  It asks before it downloads the fork's build, the only thing it downloads; pass `--yes` only once the user has
  said yes. It never downloads Minecraft: if it stops for the 26.3 server jar, the user downloads it.

## Commands

```sh
python3 orbital-setup.py --check    # what a player's computer has and lacks (the build, its resources, the mod); changes nothing
python3 orbital-setup.py [WORLD]    # set up whatever is missing, then start the game (--no-play: don't; --yes: don't ask)
python3 install.py                  # only install the mod into Horizon's game folder and switch it on (game CLOSED)
./play.sh [WORLD]                   # start the fork's build on the game folder (default world OrbitalTest, creative);
                                    # in a terminal it runs orbital-setup.py first if something is missing
python3 tools/build_mod.py          # build the mod from source into dist/orbital (needs cargo-horizon-mod from the fork)
tools/check-shader.sh               # validate the post passes (a tenth of a second)
tools/preview.py downfall 14 30 45  # render those moments offscreen onto dist/preview/downfall.jpg (seconds; no game)
tools/preview.py payload 18 --quality both --bench   # the Payload at QUALITY FULL and FAST side by side, timed
tools/preview.py rod 7.05 9 25 --views rdnear,rdstand  # the Rod's impact frames, its jet, it standing (views rd*)
RD_VOX_OUT=/tmp/h.vox cargo test --release rod_heaves_the_floor_round_its_foot   # (in mod/) the heave as voxels: then
PREVIEW_VOXELS=/tmp/h.vox tools/preview.py rod 40 --views rdfoot,rdfootup --set vox=1
RD_CAVE_OUT=/tmp/c.txt cargo test --release rd_cave_order -- --ignored --nocapture  # the crater dug, then lined, by tick
python3 tools/sounds_rod.py --listen DIR             # the Rod's sounds (and listening mixdowns from 200 and 600 blocks)
tools/preview.py skybreak 3 9.05 20 37.6 --views sbplayer,sbeye,hdslam  # the Sky Breaks offscreen (views sb*, the opening lf*, the hand hd*)
tools/preview.py skybreak 49 --views sbruin,hdcrater  # the blocks its panes and its fist leave (those views' vox=2)
python3 tools/sounds_skybreak.py --only --listen DIR  # the Sky Breaks' sounds mixed as the game does from 30, 300 and 800 blocks
tools/preview.py carpetbomb 6 11 15 22 --views cpplayer,cpside,fside  # the Carpet Bomb offscreen (views cp*, its last blast fside, the fires cpfire, the bomber cpskyf, cpskyb)
python3 tools/sounds_carpetbomb.py                   # the Carpet Bomb's sounds (`--mix CUES OUT` a strike's cues, from cp_write_cues, into one file)
tools/preview.py worldeater 9.5 14 22 --views weplayer,weside,wefar  # the World Eater offscreen (the scripted show; `--set weplan=3` a three-arch chain; views we*, web* the body, wef* the fx)
python3 tools/sounds_worldeater.py                   # the World Eater's sounds (`--review DIR` the review mixdowns; the burst's and the ground's sources: NOTICE)
python3 -I tools/bake_hand.py MESH_DIR               # the hand's sculpted shape baked into mod/assets/sb_hand.bin and the pass's [bake table]
tools/world_snapshot.py save|restore|reset WORLD [NAME]  # snapshot a world and put it back (refuses while it's open; reset leaves, restores, rejoins)
tools/preview.py convergence 6 13.05 20 26.1 38 --views cvplayer,cvaerial  # the Convergence offscreen (views cv*, the sky cvs*, the ground cvg*, the cracks cvk*; `--set seam=face`)
python3 tools/sounds_convergence.py                  # the Convergence's sounds (its explosions from tools/sounds_cv_blasts.py; the recordings: NOTICE)
tools/preview.py sixstars 3.5 8.5 14 19 30 --views ssplayer,ssover  # the Six Stars offscreen (views ss*: ssplayer, sssun, ssup, ssfar, ssover, ssaerial)
python3 tools/sounds_sixstars.py                     # the Six Stars' sounds (`--src DIR` or SS_SOUND_SRC: the CC0 recordings, by their Freesound numbers in NOTICE)
tools/preview.py colossi 10.5 20.3 23.2 --views clplayer,clburst  # the Colossi (views cl*; the meshes from mod/colossi/view.bin)
tools/preview.py unloading 2 6 14 26 34.5 38.5 40.6 --views ulopen,ulair  # the Unloading offscreen (the scan, the land going, the sky's wave back, the finale's wave in, the world switched on; views ul*: ulplayer, ulup, ullast, ulopen, ulair, ulaerial, ulfar, and ulhill, ulhillfar, ulhillair with the target high over the far land; `--set never=1 terrain=0`)
python3 tools/sounds_unloading.py                    # the Unloading's sounds (`--listen DIR --cues 60=FILE` a strike's cues, from ul_write_cues, mixed as the game does; `--voice N`, `--chime N`, `--fulcrum N`, `--done N` with `--scratch DIR` another for listening; the recordings: NOTICE)
python3 tools/sounds_colossi.py --listen DIR         # the Colossi's sounds (and the strike heard from 300 and 700 blocks)
```

**Search with ripgrep (`rg`), not `grep`.** It's installed, much faster on this repo and the fork, and skips
`target/` and other ignored files by default: `rg -n 'pattern' mod/src`, `rg -l --type rust 'fn tick'`.

**Iterate on a strike's look offscreen first.** `tools/preview.py LASER TIMES... [--views player,far,side,up,under,aerial,tower,cbplayer,cbfar,spire,cbside,cbaerial]
[--set key=value...] [--bench]` (`--set sunel=3 sunaz=180`: the sun's height and bearing in degrees, for dusk and
night) builds the pass exactly as the mod does, renders every moment from every view in one run
over a synthetic scene, and writes a labelled contact sheet; `--bench` prints the pass's GPU time. Only then rebuild,
install and check it in the game, once. In the game, `/orbital skip SECONDS` (terrain off) starts the next strike that
far in, so one moment can be looked at without sitting through the rest; `horizon-ctl command "orbital skip 29"`
from a script.

In the game: `/orbital give` (the designator), `/orbital wheel`, `/orbital plasma`, `godly`, `blackhole`, `meteor`, `mothership`, `downfall`, `planetkiller`, `crystalbloom`, `sinkhole`, `payload`, `nuke`, `rod`, `supercell`, `hurricane`, `tsunami`, `fold`, `supervolcano`, `skybreak`, `carpetbomb`, `worldeater`, `convergence`, `earthquake`, `sixstars`, `colossi` or `unloading`, `/orbital approach …`, `/orbital arrival …`, `/orbital colour …`, `/orbital terrain on|off`, `/orbital hud on|off`, `/orbital payloadsound main|alt`, `/orbital nukesound main|alt`, `/orbital quality full|fast|performance` (PERFORMANCE: FAST with the World Eater's pass at its lightest, `we_tier`), `/orbital impactframes kanada|blackflash|cinematic|off` (`on` brings back the last look; the Convergence's frames read only on or off), `/orbital seed N|lock|random` (kept, SEED on the wheel's settings page: N in 1-997 holds every strike's seed, `lock` holds the last strike's, `random` lets go), `/orbital knockback on|off` (the Nuke's, the Rod's, the Fold's, the Supervolcano's, the Carpet Bomb's, the World Eater's, the Convergence's and the Six Stars' push, the Hurricane's and the Tsunami's carry, the World Eater's swallow, the Unloading's void; kept, the wheel's KNOCKBACK row), `/orbital worldeater hunt|scripted` (kept, the wheel's TAKE row), `/orbital wormground a|b|c|old|off` (the World Eater's sound under the land, `WORMGROUND`; this session only; default a), `/orbital carryview turn|still` (kept: whether the Hurricane's carry turns the player's view a little with them round the storm and sways it with the gusts, `CARRY_TURN`; `still` leaves the view their own), `/orbital follow on|off` and `/orbital follow distance N` (kept, the wheel's FOLLOW CAMERA row: an orbit camera round a Nuke's or a Payload's bomb, `follow.rs`: the player's own look sets the angle, the camera `distance` (70) back from the bomb along it; moved only by `world.push-player` kicks each tick, never faster than 24 blocks a tick (`VMAX`: past that the game's collision sweep runs out of budget and crashes), worked out against the game's own drag so its movement and frame interpolation carry it, never a teleport or a turn of the view; it leaves the player once the bomb is within 440 blocks of them, so it stays on land already loaded; backs off to 380 (the Payload 170) as the burst nears, orbits the cloud, and a `tp ... ~ ~` puts them back), `/orbital flyspeed N|reset`, `/orbital stop` (ends the strike under way; also the wheel's STOP STRIKE button while one is), `/orbital skip SECONDS`. `/orbital tune` lists the loaded laser's live knobs, `/orbital tune KEY VALUE` sets one (clamped; kept), `/orbital tune reset [KEY]` puts them back (`mod/src/tune.rs`; only the Convergence has any: `crater`, `depth`, `turn`, `knock`, `jolt`, `islands` from its next strike, `glow`, `burst`, `flash`, `haze`, `dusk` at once).
The wheel is the Uplink (`mod/src/uplink/`): one class of lasers at a time as blades round a hub, every laser's name by its icon (`catalog::CLASSES`
and `entry`, held by `the_classes_cover_every_laser_once`: BEAMS the Plasma, the Godly, the Black Hole, the Planet Killer, the Crystal Bloom, the
Convergence; ORBIT the Meteor Storm, the Mothership, the Downfall, the Rod, the Sky Breaks, the Six Stars; BOMBS the Payload, the Nuke, the Carpet
Bomb; STORMS the Supercell, the Hurricane, the Tsunami; EARTH the Sinkhole, the Fold, the Supervolcano, the World Eater, the Earthquake, the Colossi, the Unloading).
It opens on the loaded laser's class (`Uplink::open`). The arrows left and right of it (each names its class, and `N UNFIRED` under it), the scroll
wheel (`input.poll-scroll`), the left and right arrow keys and a right-click turn the class (`set_group`; a key or the scroll wheel at most once a
`TURN_GAP`). Pointing at a blade, or up to `REACH` outside it, shows that laser in the hub (`shown`: the pointed laser, else the loaded one): its
footprint to scale (`diagram::footprint` on `scale_in` for the view's `extent`, the numbered rings `diagram::marks`, `YOU`) and under it the laser's
own rows (`uplink::rows`, none to three; the hub grows a row at a time, `hub_layout`, and the ring outside it is fitted to the room, `z_fit`,
`wheel()`). Over the hub what is pointed at stays, so the rows can be reached (a blade crossed for under `BRIEF` on the way in doesn't count). A
click on a blade, or Enter, loads the laser (`wheel_loads`: the screen closes at once and the wheel's leaving is drawn through `ui.overlay`); a
click on a row sets it and, under a laser that isn't loaded, loads that laser with the wheel left open (`wheel_loads_here`, `loaded_here`). The
rows (`uplink::Row`): BLAST SOUND (MAIN or ALT: the Payload, the Nuke, as `/orbital payloadsound` or `/orbital nukesound`), IMPACT FRAMES (OFF,
KANADA, BLACK FLASH, CINEMATIC: the Rod, the Convergence, whose frames have one look, so any look but OFF turns them on), FLASHES (FULL or SOFT:
the Six Stars, the Colossi; the same setting), PATTERN (the Fold), TAKE (the World Eater), KNOCKBACK (`uplink::knocks`: the Nuke, the Rod, the
Supercell, the Hurricane, the Tsunami, the Fold, the Supervolcano, the Carpet Bomb, the World Eater, the Convergence, the Earthquake, the Six
Stars, the Unloading), FOLLOW CAMERA (the Nuke, the Payload), and APPROACH, ARRIVAL and COLOUR (the ships). The plate under the wheel (`draw.rs`'s `plate`) has
the laser's picture (`orbital:item/uplink/<key>`, cut from docs/ by `tools/uplink_art.py`), its name, what it does to the player as the settings
stand (`plate_tag`, `catalog::Effect`: PUSHES YOU, CARRIES YOU, SWALLOWS YOU, MOVES YOU, FLASHING LIGHT) and CRATER, FLATTENS, RUNS, RANGE and
FIRED (`Fired` in lib.rs, the storage key `fired`: a blade says `UNFIRED` until its laser has fired once). TERRAIN DAMAGE is at the top left, a
red STOP STRIKE beside it while a strike is under way, SETTINGS at the top right: a page that opens out of the hub (`sheet_page`; BACK or a click
outside it goes back) with TERRAIN DAMAGE, QUALITY (FULL, FAST, PERFORMANCE), SHOW LOADED LASER (the mark over the game; `/orbital hud on|off`),
FLY SPEED and SEED (a box: the last strike's seed, or one typed, which is then held; LOCKED or RANDOM). FLY
SPEED sets the creative flying speed (a click along the bar for 1x–40x, or a number typed in its
box, up to 1000x, Enter or a click away to set), through `world.set-flying-speed` and `input.poll-typed`. A fork build without them, or
without `world.edit-blocks`, `world.surface-height`, `world.read-columns`, `world.push-player`, `world.carry-player`,
`game.player-flying`, `render.set-data`, `render.set-hand-tint` or the `atlas` capability, won't start the mod.
Escape closes the wheel (the game's key: the mod only learns its screen closed, `wheel_screen_closed`, by the event or by `ui.cursor` answering
nothing), and so does the wheel's key. A laser the build can't play (`unavailable`) is greyed out, its note on the plate.
Over the game everything is drawn through `ui.overlay` (`uplink/overlay.rs`; nothing goes through the action bar or `hud` any more, and the old
status panel is cleared once, `update_panel`): the loaded laser's mark over the hotbar while the designator is held and the wheel is shut (its
icon, its name, `TERRAIN DAMAGE ON|OFF`; SHOW LOADED LASER hides it), the charge ring round the crosshair and the designator's countdown while it is
held (`aim_tick`: `ACQUIRING TARGET …`, `SEISMIC SCAN …`,
`DESIGNATING …`, the Hurricane's `TRACKING STORM …`, the Tsunami's `READING THE SEA …`, the Fold's `ATTUNING …`, the Supervolcano's
`BREACHING CRUST …`, the Sky Breaks' `STRAINING THE SKY …`, the Carpet Bomb's `CLEARING THE RUN …`, the World Eater's `STIRRING THE DEEP …`, the
Convergence's `WORLDS STIRRING …`, the Earthquake's `READING FAULTS …`, the Six Stars' `HEAT RISING …`, the Colossi's `WAKING THE GIANTS …`, the Unloading's `SAVING CHUNKS …`, with
`TERRAIN DAMAGE ON|OFF` under the words, mark or no mark) and `NO TARGET IN RANGE` (`say`, `fire` in lib.rs;
the strikes have no messages; firing during a strike only clicks). Every post pass is built ahead of time by `mod/build.rs` (`src/passbuild.rs`): a switch
only picks a ready-made one. The fork (from `orbital-mod-api-14`: `render.post-ready`, `render.warp-ready`) builds a pass new to it on a thread
of its own, one at a time, the newest handed over first, its frames going on: some 60 ms for one the driver has seen, up to most of a
minute for the biggest (the World Eater's) the first time. `warm` hands the loaded laser's pass over with zero params every frame until the
game says it is ready, then clears it (the game keeps the 4 last built, `KEPT` in the fork's `gfx/mod_post.rs`). Until then `loading` is set: LOADING shows in the mark's place
over the hotbar (`uplink/overlay.rs`: the laser's icon inside a turning ring, its name, LOADING; in only after `MOMENT`, 0.35 s, or at
once when the designator is pressed; with the mark switched off too) and on the open wheel (the loaded blade's arc and plate, the wheel's
plate), and **the designator fires nothing**: a press while a pass loads only clicks and shows LOADING, and a press held until the pass
is ready fires nothing either; the next press charges. Picking another laser meanwhile takes the first's place. The `uplink-swap:` log
lines say each swap's longest frame, how long its pass took and how long LOADING showed. On native a pass is built on a thread of its own
and kept (`native/engine-shim/mod_post.rs`; a strike's frame waits for its pass, and on macOS every frame, where `BUILDING` needs the
build in the frame); its shim answers `post_ready` true. QUALITY on the wheel's settings page (`/orbital quality full|fast|performance`, kept
between sessions, default FAST) picks whether the Payload's, the Nuke's and the Rod's smoke is drawn at full size or at half size: FAST gives the
game the pass with its half-size stage (`fs_half`, `fs_join`; see below), which the fork draws from release
`orbital-mod-api-7` (an older fork would compile the same source and draw its `fs_main` at full size; FAST needs no
import of its own).
**The wheel says when the player's view settings won't show a strike** (`catalog.rs`, "the far terrain"; the fork's
`render.distances`, API 14: the render distance and LOD Distance in chunks, read only, asked as the wheel opens and
every `DRAWN_EVERY` ticks, `read_drawn` in lib.rs). `NEEDS LOD DISTANCE ON` for a laser of `catalog::NEEDS_FAR` (the
Fold) with the far terrain off or shorter than the strike's `sight`; `LOD DISTANCE OR A HIGHER RENDER DISTANCE
RECOMMENDED` for any other whose `sight` is past the render distance, with the far terrain off or too short. `sight`
is the furthest of how far the strike lies from its target (`marks`, held to diagram.rs's footprints by a test), 60
past what it flattens (where the player stands clear), and `SEEN_FROM` (the Hurricane's storm); never past the laser's
range. One amber line on the plate's foot (`draw.rs`'s `plate`, `PlateFit::far`; while any laser has it the plate
keeps the line's room for all, so it never changes height from laser to laser), on the mark's second line for
`FAR_SECS` after a laser is loaded and under the countdown's words while the designator is held (`uplink/overlay.rs`,
`Overlay::far`). Nothing with settings that show the strike; it never holds a strike back, and the mod never changes
the settings. The native shim's `distances` is a stand-in that answers the far terrain on, so nothing is said there.
A new laser: add its `marks` (the test names the number), and its key to `NEEDS_FAR` or `SEEN_FROM` if it belongs.

R with the Orbital Laser Designator in hand opens the laser wheel (with anything else in hand R is left to the game;
`/orbital wheel` opens it from anywhere), and the wheel's key or Escape closes it; holding right-click with the designator for under a second fires. Rebind R in
Options > Controls > Key Binds (on a native build: Options > Mods > Orbital Laser > Settings). There is no Orbital Remote any more (0.5.9): a Remote left in an old world's inventory
loads as an empty slot, does nothing and breaks nothing.
**The key the wheel is bound to closes it again**, as Escape does, whatever it is (`screen_keys` in lib.rs): on a
mod's own screen the game sends no `key-down`, so the fork hands a bind's press there over by the bind's name
(`input.poll-screen-keys`, API 14: presses only, never a held key's repeats, so the key still down from opening the
wheel does nothing). R closes nothing once the wheel is bound elsewhere; with the seed's or the flying speed's field
holding the keyboard the key only types. **A wheel that has closed leaves over the game**: a pick, Escape or its key
hands the game back at once (`ui.close`, which takes the screen's blur and dim with it), and from then the wheel's
fading shapes go to `ui.linger` (API 14) every frame with what is left of the blur and the dim (`Uplink::veil`: the
wheel's own fading, counted from the whole), drawn where the screen was, over the HUD and the mod's overlay; the game
drops it a quarter of a second after the mod last gave it, so a mod that stops never leaves the world blurred.
`drop_wheel` takes it away as the leaving ends.
**The blur and the dim come in with the opening wheel** too: `paint_wheel` gives `ui.backdrop` `Uplink::veil` of them
every painted frame (none as it opens, `VEIL_IN` of what is still to come a sixtieth of a second, whole in under half a
second), and a wheel opened while the last one still lingers goes on from what was left (`veil_from`).

**Leaving the world mid-strike ends the strike** (`left_world` in lib.rs): the API has no leave hook, so the mod takes a
tick with no player, or a world clock more than `SAME_PLAY` ticks off from the last one, as having left. The strike,
every world change waiting and its cleanups are dropped there (nothing carries into the next world), and the strike's
forceload removes, kept in storage as it fires (`FORCELOADS`, `hold_forceloads`: each with its dimension, and the clock
span it ran in), are run the next time that world is played (`release_held`, ~2 s in, when the clock falls in that
span). `/orbital left-world` is the same for a host that knows when the player leaves (the native glue, on
`client_level_unload`). **Pausing** needs nothing of the mod: the game doesn't tick while paused, so the strike's clock,
its edits and its pass stand still, and the game pauses and resumes every sound. **The game's own sounds keep playing
after Save and Quit to Title** (the fork's and upstream's `leave_server`, which single player leaves through, doesn't
stop them; `finish_close_world`, which does, is skipped): an engine bug the mod can't reach.

`play.sh` finds things through `HORIZON_ORBITAL` (the folder with the fork's `horizon-client` and `horizon-ctl`; default
`~/horizon-orbital`), `HORIZON_RESOURCES` (prepared resources; default `.local/horizon-client/26.3` beside the build)
and `HORIZON_HOME` (the game folder; default `~/.local/share/horizon`).

The game's control tool works on this build too: `horizon-ctl state`, `horizon-ctl command "orbital give"`,
`horizon-ctl key r tap` (opens the wheel with the designator in hand), `horizon-ctl screenshot out.png` (without the mod's post pass), and
`horizon-ctl record out.mp4 60` / `horizon-ctl record stop` (the finished frames, effects included; F1 hides the HUD).

## Layout

- `mod/`: the mod (Rust for `wasm32-unknown-unknown`): `src/lib.rs` hooks, designator and strike playback,
  `src/lasers.rs` the lasers, `src/strike.rs` a strike's plan (`src/strike/crystal.rs` the Crystal Bloom's, `src/strike/sinkhole.rs` the Sinkhole's, `src/strike/payload.rs` the Payload's, `src/strike/nuke.rs` the Nuke's, `src/strike/rod.rs` the Rod's, `src/strike/tsunami.rs` the Tsunami's, `src/surge.rs` its carry of the player), `src/uplink/` the wheel and what is drawn over the game (`mod.rs` its state, motion and clicks, `geo.rs` the stage on the GUI, text sizes, the pen and a blade's placing, `draw.rs` every part, `overlay.rs` the mark, the charge and LOADING, `tests.rs` the layout audit and the offscreen pictures, `same.rs` one play's shapes held to another's), `src/catalog.rs` each laser's class, its plate's facts and the far terrain's rule, `src/diagram.rs` each laser's footprint for the target view, `src/wheel.rs` what is left of the old wheel (the flying speed's bar and box, the seed's typing, the blast sounds' names), `shaders/strike.wgsl` the post
  pass, `shaders/downfall.wgsl`, `shaders/planetkiller.wgsl`, `shaders/crystalbloom.wgsl`, `shaders/sinkhole.wgsl`, `shaders/payload.wgsl`, `shaders/nuke.wgsl` and `shaders/rod.wgsl` the
  Downfall's, the Planet Killer's, the Crystal Bloom's, the Sinkhole's, the Payload's, the Nuke's and the Rod's own passes (the
  mod appends each to `strike.wgsl` up to its `fs_main`; `pass_of` in lib.rs picks a strike's),
  `horizon-mod.toml` the manifest (api 0.2 with `registries` for the content).
- The Supercell: `src/strike/storm.rs` its plan (bolts, pits, finale crater, fire sweeps, `sc_table`),
  `src/strike/vortex.rs` its funnels as reusable pieces for a tornado (`Funnel`, `wander`, `vx_words`, `scour`, `roar`),
  `shaders/supercell.wgsl` its pass (the vortex section `vx_*`; FAST's `[half stage]` as the Payload's).
- The Supervolcano: `src/strike/volcano.rs` its plan (the beats, the bombs, the land's height, the shaking),
  `src/strike/vc_mount.rs` the mount, `src/strike/vc_lodge.rs` the plates that stay, `src/strike/vc_land.rs` its land
  (`vc_land_view.rs` its offscreen pictures), `src/strike/vc_sound.rs` its sounds (`tools/sounds_volcano.py` builds
  them), `shaders/volcano.wgsl` its pass and `shaders/volcano_mount.wgsl` the mount's (preview views `vc*`, `vm*`;
  `tools/vc_sat_motion.py` writes the satellite's `VC_SAT_TAB`).
- The Hurricane: `src/strike/hurricane.rs` its plan (the land's read and edits, the trees, the rings' colours, the mobs,
  the landings: `tree_landing`, `hu_landings`), `src/carry.rs` the player's carry, `shaders/hurricane.wgsl` its pass (`hu_debris`, `hu_trees`,
  `hu_volume`; FAST's `[half stage]`). Preview views `hu*` (`hustrip=1` takes the preview's trees away as the front
  reaches them); `hu_write_table` (ignored) writes its table over the preview's wooded land.
- The Colossi: `src/strike/colossi.rs` its plan (the table and the records, `CHARACTER`, the sounds' cues `CS_*`, the
  torn land `hv_*`, the crater and the blast field `cr_*`/`bd_*`, the hammer wrecks `hm_*`, the statues `place_statue`),
  `shaders/colossi.wgsl` its pass (appended to `strike.wgsl` up to its `fs_main`: the skeleton and its pose, BVH ray
  tracing of the packed meshes cut by the converter's damage function `cl_damage` (`cl_cut`), the land's cracks and
  heap, the ground clouds and plumes, the blast's crown, column and dust wall, the burst's debris and smoke, all put
  together in `cl_render`; FAST's `[half stage]`: the whole of `cl_render` at half size, `fs_join` a joint bilateral
  upsample against the land's depth), `tools/colossi_rig.py` (the meshes cut into bone pieces, the layout),
  `tools/colossi_assets.py` (converter output to `mod/colossi/view.bin` and `statues.bin`), `tools/colossi_pose.py` (the
  statues posed as the pass poses the giants), `tools/colossi_standin.py` (stand-in GLBs: never over the real ones),
  `tools/sounds_colossi.py` its sounds (`colossi.*`, all synthesised; its `schedule` plays the plan's cue arithmetic:
  keep the `CS_*` leads and the files in step). Preview views `cl*`; `cl_write_table` (ignored) writes the table.
- The Tsunami: `src/strike/tsunami.rs` its plan (`TsGeo`, the land's read and edits, `ts_chunk`, `ponds`, `table_words`),
  `src/strike/ts_sounds.rs` its sounds' schedule, `src/surge.rs` the player carried in the water,
  `shaders/tsunami.wgsl` its pass (no half-size stage), `tools/sounds_tsunami.py` its sounds. Preview views `ts*`;
  `ts_write_table` (ignored) writes its table.
- The Sky Breaks: `src/strike/skybreak.rs` its plan (`Mesh` the cracks, `sb_shards` the panes, `sb_table` the pass's
  table, `sb_pane_events`), `src/strike/sb_lift.rs` the opening (the island, its words from `SB_LF`),
  `src/strike/sb_hand.rs` the hand (`Print` its crater, `Arm` its poses, its words from `SB_HD`), `src/strike/sb_lodge.rs`
  the panes as real blocks, `src/strike/sb_sounds.rs` its sounds' schedule (`tools/sounds_skybreak.py` builds them; the
  shudder's glass from `tools/sound_sources/skybreak/`), `shaders/skybreak.wgsl` its pass (`[lift]`, `[hand]`, the
  `[bake table]` that `tools/bake_hand.py` writes with `mod/assets/sb_hand.bin`; FAST's `[half stage]` the dust).
  Preview views `sb*`, `lf*` and `hd*` (`vox=2` the blocks it leaves); `sb_write_table` (ignored) writes its table.
- The Carpet Bomb: `src/strike/carpet.rs` its plan (`CpGeo` the stick and the bomber, `Land` and `Blast` the land as the
  blasts leave it, `cp_blast_rows`, `cp_tidy`, `cp_felled`, `cp_rubble_and_thrown`, `cp_bomb_words` and
  `cp_debris_words` the pass's table, `cp_sounds` its sounds' schedule), `shaders/carpetbomb.wgsl` its pass (the bomber
  and its contrails, the bombs, the three latest blasts' smoke raymarched together and the last's formed as the
  Payload's column (`cp_final_prep`), the line's dust, the shockwave fronts as the Payload's (`cp_front`), the fires, the
  debris; FAST's `[half stage]` the smoke, the dust and the fronts), `tools/sounds_carpetbomb.py` its sounds (synthesised;
  the last blast plays the Payload's ALT set and the Nuke's ALT). Preview views `cp*` and `fside`; `cp_write_table` and
  `cp_write_cues` (ignored) write its table and its cues. Tests `carpet_*`.
- The World Eater: `src/strike/worldeater.rs` its plan (`worldeater_plan`; `arch_events` each arch's sounds, jolts,
  knockback, kills, forceloads and land as it is planned; `decide` the next arch; `watch` and `sink` the trenches;
  `WeHand` the per-tick part: the player sampled, the knockback, the carry; `land_words` its words for the pass),
  `src/strike/we_path.rs` the path (the arches, runs and knots; `we_head`, `we_point`, `we_mound`, `we_eye`; the table
  both the mod and the pass read from word 0), `we_land.rs` the land (`dig`, `funnel`, `heap`, `felled`, `thrown`,
  `sculk`, `trench_rings`, `buck_*`), `we_land_hunt.rs` the hunt (`Kind`, `hop_gap`, `run_want`, the picks),
  `we_land_catch.rs` the catch (`Catch`, its track, the spit), `we_fx.rs` the fx's block table and the per-tick tables
  (`we_pieces_words`: the pieces, the jolt and lens events, each hole's billows and clumps), `we_body.rs` the body's block
  table, `we_sounds.rs` the sounds' schedule (`we_arch_cues`; the takes picked by its `WE_*_TAKE` constants, the other
  takes' files kept; `WE_REVOICE` off: the re-voiced `_rv` files are unjudged and unused), `fallgov.rs` the falling-block
  cap, `perf.rs` the `/orbital perf …` measuring switches (all off by default). The pass is
  `shaders/worldeater_path.wgsl` (the path, `we_tier`, `we_detail`) + `worldeater_body.wgsl` (the worm: rings of block
  cells under 12 plates, the head with six petals and three rings of teeth, the neck turning to look, the throat from
  inside) + `worldeater.wgsl` (`fs_main`, the half stage, the dust, the pieces, the caught view, the lens), assembled by
  `mod/build.rs`; `worldeater_warp.wgsl` the world warp (the dome's teal cracks only). Preview views `we*`, `web*` (the
  body), `wef*` (the fx); `--set weplan=3` a three-arch chain. Tests `we_*` and the catch's and the path's
  (`a_breach_catch_holds_them_inside_then_spits_them_clear_of_the_hole`, `three_arches_with_holes_of_their_own`, ...);
  `we_land_profile`, `we_pieces_worst_tick` and `we_write_table` (ignored) print its busiest ticks and write its table.
- The Convergence: `src/strike/convergence.rs` its plan (`convergence_plan`; the shared clock and geometry `CV_*`,
  `cv_meet_y`, `cv_red_top`, `cv_gold_foot`; `cv_table` the pass's table; `Work` and `cv_work` the land's chain of
  stages: the read, `cv_pre_part` the land before the blast, `cv_islands_part`, `cv_thrown`, `cv_blast_part` and
  `cv_blast_col` the blast, `cv_fell`, `cv_rubble`, `cv_after_pillars`; `Wave` when the carve and the lining reach each
  radius; `cv_sounds` the sounds' schedule; `cv_jolt` the blast's jolt), `src/tune.rs` its live knobs. The pass is
  `shaders/convergence.wgsl` up to `[cv stages]` (`[cv shared]`: the clock and the geometry) + `convergence_sky.wgsl`
  (`cv_sky_soft`, `cv_sky_sharp`) + `convergence_ground.wgsl` (`cv_ground_soft`, `cv_ground_sharp`) +
  `convergence_cracks.wgsl` (`cv_cracks_soft`, `cv_cracks_sharp`, called by the ground side's) + the rest of
  `convergence.wgsl` (`fs_main`, FAST's `fs_half` and `fs_join`, `cv_jolt`), assembled by `mod/build.rs`.
  `tools/sounds_convergence.py` its sounds (`tools/sounds_cv_blasts.py` its explosions). Preview views `cv*`, `cvs*`,
  `cvg*`, `cvk*`; tests `cv_*`; `cv_write_table`, `cv_wave_times` and `cv_no_stage_too_heavy_anywhere` (ignored).
- The Six Stars: `src/strike/sixstars.rs` its plan (`sixstars_plan`; the clock `SS_*`; `SsGeo` the fall; `ss_table`
  the pass's table (header words 0-15, the path from `SS_P` 24, the billows from `SS_PF` 416, the burning blocks it
  sheds from `SS_FR` 560, the land's heightfield from `SS_HF` 2048, the debris from `SS_DB` 12288); `Shape` and
  `ss_blast_col` the crater; `Work` and `ss_work` the land's chain of stages; `ss_sounds` the sounds' schedule),
  `shaders/sixstars.wgsl` its pass (the Payload's pass and its half-size stage, with the HUD, the sky, the star, the
  points and the trenches' smoke; keep its `SS_*` and `PL_*` in step: `ss_pass_keeps_the_clock_and_the_star_in_step`).
  Preview views `ss*`; tests `ss_*`; `ss_write_table` (ignored) writes its table.
- The Unloading: `src/strike/unloading.rs` its plan (the clock `UL_*`; `ul_h`, `ul_tile` and `ul_when` the schedule,
  the same as the pass's, `ul_back` its way back; `ul_real` the real chunks in the order they go; `ul_chunk` a chunk's
  edit; `ul_load_rows` the forceload; the camera's shakes; `UlGeo` what the carry reads: `gone`, `far_gone`,
  `put_down`, `until`; `UlAnchor` the eased anchor the sky's plates keep clear of; `ul_table` the pass's header
  words: `UL_MAGIC`, an empty slot, whether the terrain is on), `src/strike/ul_land.rs` the falling land's table
  (`ulf_dirs` the
  schedule written out as directories, `ulf_mats` the materials and their textures, `ul_col` a column's word,
  `ul_land_step` the read's chain of stages), `src/strike/ul_sounds.rs` the sounds' schedule (`ul_cues`; `slabs`,
  `window`, `eight`, `pass_after`), `src/void.rs` the carry (`Void`: caught, slowed, drawn up, across and down, put
  down; lib.rs's `void_tick`). The pass is `shaders/unloading.wgsl` up to `[ul stages]` (`[ul shared]`: the clock,
  `ul_when`, `ul_sky_when`, `ul_back` and its inverse `ul_back_d` (through `ul_wave_d`), the scan's, the finale's and
  the boot's fronts
  (`ul_scan_r`, `ul_fin_r`, `ul_swp_at`, `ul_swp_r`), `ul_stage` a chunk's look, `ul_text` the pixel font,
  `ul_missing` the checker) + `unloading_void.wgsl` (`ulv_void`: the lattice, the other worlds, the signs;
  `ulv_plates` the sky's plates, `ulv_sp` their fall and their way back up, `ulv_rise_len` how long that takes and
  `ulv_dodge` their keeping clear of the player; `ulv_checker`; `ulv_sign_over`) + `unloading_fall.wgsl` (`ulf_fall`
  the falling land, and the land rising back; `ulf_far_top` a far tile's height off the game's picture) + the rest of
  `unloading.wgsl` (`ul_fin_wall` the finale's wall, `ul_swp_wall` the boot's curtain, `ul_swp_pillars` its pillars,
  `fs_main` with the standby, each chunk's drawing of itself and its textures' return; no half-size stage),
  assembled by `mod/build.rs`; each side file reads only `[ul shared]` and is reached only through those functions.
  `tools/sounds_unloading.py` its sounds (`VOICE`, `CHIME`, `FULCRUM`, `DONE`, `DEEP`, `BOOM_TRIM`; `reload`,
  `back_at`, `done_real`, `passing`, `fulcrum`; the recordings in `tools/sound_sources/unloading/`). Preview views
  `ul*`; tests `ul_*`, `the_real_chunks_*`, `the_far_land_*`,
  `every_real_chunk_*`, `far_land_is_gone_*` and void.rs's; `ul_write_table`, `ul_land_write` and `ul_write_cues`
  (ignored) write its table and its real chunks, the falling land's table and a strike's cues.
- `native/`: the native build for upstream Horizon (`assemble.sh` builds the mod's source unchanged against
  `engine-shim/horizon_sdk.rs`, the SDK on native helpers; `package.py` makes the one-file `orbital-laser-native-vX.Y.Z.hnmod` (the launcher installs it as `orbital.hnmod`; `content_find.rs` finds the content by the mod id);
  `mixins/orbital/horizon-mixin.toml` its hook points and the upstream commit it is pinned to). A fork call the native
  build lacks gets a stand-in in the shim so the mod builds: `native_build::UNSUPPORTED` lists the ones a laser can't do
  without and `NEEDS` which laser needs them, and such a laser is greyed out in the wheel; `HELD_BACK` greys out a laser the build can make but that hasn't been played
  natively yet or doesn't play right there (the Fold, its water through the warp; the Earthquake, which needs calls upstream lacks; the Colossi and the Unloading, not yet tried natively), saying `NOT_YET` ("On the fork now, native soon"). `render.set-hand-tint` is a stand-in that only keeps the colour (upstream has
  no hand tint). The glue ignores the mod's `Registration` (its command paths included): it runs every line starting
  with `/orbital` and puts only its own `USAGES` in the server's command tree. Check a bundle with
  `horizon-mixins apply` and `cargo check -p horizon-client` on its pin and on the newest Nightly (the registry's check).
  The client half sends its world work (commands, edits, reads) to the server half over mod messages, and upstream takes
  at most 32 a player a *server* tick, dropping the rest in silence (`guest_native_net`): the glue numbers its batches,
  the server half serves each once in order and acknowledges it (kind 12), and no more than `WINDOW` (30) are ever out
  (glue.rs's `flush_work`); edit runs go packed (kind 5). Without that, big strikes lost whole chunks of their land
  whenever the server fell behind. `custom_payload_from_client` (uncounted) would lift the cap but isn't stamped in
  native-hooks.json yet (horizon-mixins: E_HOOK_UNKNOWN).
  A strike's `forceload add|remove` boxes become chunk tickets in the glue (`force_load` in glue.rs): upstream's
  `/forceload add` waits on the server thread for its chunks. Upstream's streaming scanned every forced chunk past 4,096
  (`ForcedCover::MOST`) until horizon-rust/horizon#15878, which the pin has: only the Supervolcano holds more (5,836;
  the ignored test `forceload_chunks_per_laser` counts them). `native/SWEEP.md` is each laser's native state; test natively off-screen under gamescope, both GPU locks.
  The native prelude (`engine-shim/mod_post.wgsl`) binds the depth as a float texture: read it through `depth_at`, never
  `textureLoad`, and never name a WGSL local `gl` twice (naga's GLSL makes the second `gl_1`, a name OpenGL reserves).
- `orbital-laser-mod/` (items, models, textures, names) and `orbital-sounds/` (the sounds): the mod's content.
- `orbital-laser-shader/`, `strike.py`, `themes.py`: 0.1's setup for stock Horizon (`install.py --legacy`).

## Things that will bite you

- **The setup is `orbital-setup.py`**, in the release zip beside `install.py` and `play.sh`, and safe to run again.
  Its steps: the build (found in `$HORIZON_ORBITAL`, `~/horizon-orbital` or a source build, else the fork release's
  tarball downloaded after a yes, checked by SHA-256, unpacked over `~/horizon-orbital` with its `.local` kept), the
  resources (the build's own, else another Horizon's of the same Minecraft and `SCHEMA`, noted in
  `<build>/orbital-resources.txt` for `play.sh`, else made with the build's `horizon-prepare`, run in the folder that
  holds `research-lock.json`: the download's own, or the checkout above a build someone made), the mod (`install.py`,
  refused while a game runs on that folder), the start. **It needs nothing but Stink-O/horizon's releases to exist**:
  `horizon-prepare` has no network code, and no script or doc here may send a player to Horizon's upstream.
  `play.sh`, the setup's own start and `tools/windows/play.bat` start the game with `HORIZON_TELEMETRY_URL=off`
  unless it is already set: the fork's game would otherwise ping upstream's telemetry server once a minute
  (`crates/horizon-telemetry`, `heartbeat.rs`). The constants at its top go with a release: `FORK_RELEASE`,
  `FORK_SHA256` (the tarball's; empty asks GitHub for the asset's digest), `FORK_MARK` (the string `play.sh` greps the
  build for: change both) and `SCHEMA` (horizon-prepare's `SCHEMA`). `ORBITAL_FORK_RELEASE`, `ORBITAL_FORK_URL` (a URL
  or a file) and `ORBITAL_FORK_SHA256` override them for a test. `play.sh` hands over to it only in
  a terminal (`ORBITAL_NO_SETUP=1`: never), and `ORBITAL_NO_CHECK=1` skips its checks of the build and the installed mod.
- **The fork's tarball must carry what `horizon-prepare` reads beside it**: `research-lock.json` and
  `mods/horizon/src/test/java` (the exporters it compiles), as upstream's release folder does. Without them it stops
  with "no research-lock.json beside this program". The lock's `accepted_manifest_sha1` and `accepted_asset_index_sha1`
  go stale each time Mojang republishes 26.3's version file, and nobody upstream keeps them now: `horizon-prepare`
  then refuses the player's `26.3.json` ("a 26.3 version file Horizon does not know yet"), though it uses an unknown
  asset index with a line in its log. The setup lists the player's version file in the build's lock by itself
  (`accept_version_file`) when it names the very client and server jars the lock pins, which stay checked; a file
  naming other jars is left for `horizon-prepare` to refuse.
- **Nothing happens in the game:** it's stock Horizon. Start it with `./play.sh`. Options > Mods shows the mod's status
  and, if it stopped, why.
- **The game keeps its saves and options in the folder it starts in** when started with `--game`: `play.sh` starts it in
  the game folder for that reason. Starting it elsewhere makes a fresh, empty game folder there.
- **The mod's post pass is plain WGSL after the fork's mod pass prelude** (`tools/wgslcheck/prelude.wgsl` is a copy). A compile error
  is logged ("a mod's post pass did not compile") and the pass is skipped. Validate with `tools/wgslcheck`. A laser's own
  pass is strike.wgsl up to its fs_main less `[lasers pass only]` and the Mothership's ship (`[mothership]`, ~36 KB),
  which only an own file saying `// [uses the mothership]` (the Downfall's) keeps: passbuild.rs, check-shader.sh and
  preview.py all build it so.
- **Live knobs** (`mod/src/tune.rs`): a laser declares its numbers in `tune::KNOBS` (key, default, range, meaning, and
  for a shader knob a slot 0-15) and reads them with `tune::get(laser, key)` when its plan is made (the next strike) or,
  in its pass, `tune_knob(slot, default)` (strike.wgsl), at once. For a laser with shader knobs `tune::send` adds 17
  words after the laser's own `mod_data`: the 16 slots and `0x54554E45`; such a pass must not size its tables by
  `arrayLength(&mod_data)`. A laser with no knobs gets its words unchanged. Ship numbers as constants again once settled.
- **The mod's post pass reads `mod_data`** (`render.set-data`, binding 5 of the prelude): the Crystal Bloom's pieces'
  rest heights (word `i * 16 + k * 2 + half`) and from `CB_TAB` (1024) its spires and pieces, worked out once by
  `cb_table` in `strike/crystal.rs`; keep that layout in step with the pass's `CB_*` offsets. `tools/preview` binds it from `$PREVIEW_DATA` (`index value` lines) and
  draws hills with `hills=H`; `cb_dump_slope` (ignored test) writes a matching data file and voxel files.
- **`world.surface-height` answers a tick or two later** (`mod/src/ground.rs` keeps the answers; a stage asks, a later
  one reads). In the tests `ground::set_test` answers at once; with none set the pieces lie as on flat land.
- **`world.read-columns` answers the same way** (`mod/src/columns.rs`; `Act::Read`): the Sinkhole reads the 24 blocks
  under every pit column's world-surface top as it starts, and `strike/sh_land.rs` works them out ~3,000 columns a tick
  (material names to colours in `MATS`, the game's textures' averages, grass and leaves tinted by the biome tints the read answers with; packed three words a column at `SH_GRID` of `mod_data`; keep it in step with
  `sh_colw`/`sh_cell` in `shaders/sinkhole.wgsl`). In the tests `columns::test_answer` answers at once; the preview's
  land is `synth_column` in `strike/sinkhole.rs` (`SH_LAND=0` leaves it out). For a local mod build against an
  unreleased fork API, point the SDK at the fork with an uncommitted `mod/.cargo/config.toml` `[patch]`, and never
  commit `mod/Cargo.lock` while it holds that path.
- **The Payload's pass has a half-size stage** (QUALITY FAST): between `// [half stage]` and `// [end half stage]`
  at the end of `shaders/payload.wgsl`, `fs_half` (the column, the trail, the dust and the pieces' smoke, as
  premultiplied colour and transmittance, marched to alternately the nearest and the farthest depth of each two by two
  pixels; beside it the ray's length, the column's distance and whether debris is near) and `fs_join` (a joint
  bilateral upsample against the full-size depth, then the sharp parts: the flash, the object, the pieces' glow, the
  debris, the lens). Both call `payload(in, stage, ...)`, stage 0 the whole pass (fs_main), so FULL's look is the same
  code. The pass declares the fork's bindings 6 and 7 itself (the prelude doesn't), so the source compiles on every
  fork; `payload_pass` in lib.rs drops the section for FULL. `tools/preview.py payload T --quality both` shows FULL and
  FAST side by side (`--whole`: FAST as a fork without the stage draws it). The Planet Killer, the Crystal Bloom and
  the Sinkhole could take the same split.
- **The Colossi are skeletons** (`tools/colossi_rig.py`, `cl_pose`/`cl_rig`/`cl_leg`/`cl_arm` in `colossi.wgsl`,
  `pose_words` in `strike/colossi.rs`): 13 rigid pieces a giant (pelvis, torso, head, two arms and forearms, two thighs,
  shins and feet) plus the hammer, chained about 15 joints per design (`JOINTS_A`/`JOINTS_B`, in the 50-unit mesh's
  coordinates, or `rig.joints` in colossi.json as box fractions: Tripo's rig can replace them with no code change), cut
  by nearest capsule, planes at the neck, hips, knees and ankles and a 0.7 overlap band, balls at shoulders and elbows to
  close the seam; legs by two-bone IK (`cl_leg`, its frame `cl_frame`: thigh, shin and foot turn as one hinge about the
  knee line) so the feet stay planted, arms by IK to the handle (`cl_arm`). The pose is `cl_pose(g, t)`: a rise in
  heaves, a foot stamped before each blow (`cl_stomps`), the hammer heaved over the shoulder and slammed, each giant by
  its record's character words; after its burst one knee goes down (record words 59-62: where the kneeling foot goes and
  which; the other foot steps in to `CL_FRONT`) and it sinks into its statue's crouch (words 48-58) by `CL_SETTLE`
  (24.3). **That pose is in two places**: the pass's `cl_pose`/`cl_rig`/`cl_leg`/`cl_arm`/`cl_about`/`cl_arc`/
  `cl_rest_pole` and `tools/colossi_pose.py` (`rig`, `leg`, `arm`, `feet`, `FRONT` = `CL_FRONT`), which moves the
  statue's blocks bone by bone into the same crouch (`pose_blocks`) for `tools/colossi_assets.py` (`STATUE_POSE`, packed
  into `statues.bin` and handed to the pass as words 48-62): change one, change the other, and rebuild the statues
  (`tools/colossi_assets.py --models DIR --reuse`; never without `--models`), or the blocks will not lie under the giant
  drawn over them. Round the giants: `cl_ground` (the green cracks where each rises, `cl_frac`; where each hammer lands
  and on to the middle, `cl_run`; the stamps' rings; the crazed glow as the cracks meet; the crater's light; the dust
  wall's ring on the land), `cl_mound`/`cl_mh`/`cl_mtrace` (the heap, drawn only inside the crater with the terrain on),
  `cl_earth` (to 24.5 s: `cl_gc`, rolling ground clouds where each rises, stamps and strikes; `cl_plumes`, each giant's
  own plumes of earth as its head and shoulders break the ground), `cl_falls`/`cl_strm` (dirt pouring off the hammer,
  the arms, the hands and the chin as each clears the ground and at each blow: 15 points a giant, a ray-to-line test
  each, no march), `cl_blast` (the crown of thrown earth, a cone, `cl_crown_at`; the eruption's column, `cl_col`,
  `cl_col_d`, `cl_col_rho`, marched with leaps through clear air, its head some 500 up, hanging and drifting with the
  wind to the end; the dust wall, `cl_surge_r`, `cl_surge_k`, `cl_surge_seg`, lobed and torn, past the giants in
  ~1.4 s), `cl_blast_glow`/`cl_blast_lit`/`cl_blast_shade` (its light: one flash of about a fifth of a second, the core's
  green, a low glow in the crater; and the column's ragged shadow on the land), `cl_debris` (each giant's hammer and arms
  in 40 pieces, `CL_DBN`: `cl_pc` places each closed-form, `cl_vox` walks its blocks, at most `CL_DBV` 4 walks a pixel;
  thrown, landed, lying to the end), `cl_bsmoke` (the burst's shell of stone dust, ~7 s), `cl_flash`, `cl_motes` (green
  embers over the crater), `cl_cut` (the damage, the burst and the sweep line on a hit). `cl_px` and `cl_jit`: every
  march's jitter is white noise on the pixel grid, new each frame (a pattern showed as hatching or moire). Preview views
  `cl*` (`clplayer`, `clfar`, `clclose`, `clswing`, `clheave`, `clrisehill`, `clriseslam`, `clburst`, `clburstup`,
  `clkneel`, `cllegs`, `cllegsb`, `clface`, `clhero`, `clbust`, `clhead`, `clgrip`, `clfeet`, `clside`, `clfront`,
  `clmid`, `claerial`; `--set hills=H` puts the giants on the preview's hills).
- **The Colossi's pass and the size limit**: the fork takes a post pass of at most 256 KiB (262,144 bytes,
  `POST_SOURCE` in the fork's `horizon-mods` runtime.rs: over it the game logs "post pass over 256 KiB, ignored" and draws
  nothing of it). colossi.wgsl says `// [lean pass]`, so the mod sends it without its comment and blank lines
  (`passbuild::lean_pass`): 172,931 bytes as sent, against 231,630 with them. `tools/check-shader.sh` fails any pass over
  the limit, counting it the same way.
- **The Colossi's data is three places**: the layout at the head of `colossi.wgsl` (`mod_data`: 27 meshes' headers at 16,
  rigs at 448 (96 words a design), five records of 64 words at 640 (`REC0 + REC * g`), the heap's colours at 1008
  (`HV_COL`), the meshes from 1024; view.bin is 256,808 words of the 262,144 `render.set-data` takes),
  `tools/colossi_rig.py` + `tools/colossi_assets.py` (the meshes, the statues file) and `strike/colossi.rs`
  (`table_words`, `pose_words`, the `Statue` reader). A record's words: 0 design, 1 mirror, 2 scale, 3 yaw, 4-6 where its
  mesh stands (5 its ground less `BURY`, rewritten by the `survey`), 7 its damage seed, 8 glow, 9 its rise, 10 its first
  blow, 11 its sweep, 12-14 its grid, 15 its cuts, 16-19 the damage spec, 20-22 the grid's offset; 23 its second blow, 24 its swing's
  seconds, 25 its variation, 26-27 its leads, 28-34 its character, 36 the hammer's scale; 44-46 where its hammer lands
  (45 rewritten by the survey), 47 the pieces that burst with it (`BURST_MASK`), 48-58 its statue's crouch and 59-62 its
  kneel. Word 3 is the flags (bit 0 the cuts, bit 1 the shadows, bit 3 the terrain's heap is real); 1008 + 2 g giant g's
  torn land's colours (its surface, what is under it; 0xAABBGGRR, A 255 once known). CL_K (4.4), the CL_* times, the
  ring and the blast's speed are in the shader and the plan: change both. The shader's damage (`cl_h3`, `cl_vn`,
  `cl_damage`) must stay the converter's `docs/damage.md` exactly, or the display and the blocks will not agree.
  `statues.bin` is 1.6 MB of runs and is read a stage at a time on purpose: reading it all when the strike fires took
  the mod's whole tick fuel ("it took too long"); keep the heavy decoding (`Statue::cells`) in a stage of its own, one
  giant at a time.
- **The mod has 64 MB of memory** (`MEMORY` in the fork's `horizon-mods` runtime.rs), besides the fuel limit: past it
  the mod stops for good (a `rust_oom` in the soak). Edits, reads' answers and work waiting are all held in it. The
  Colossi hit it: the giants' torn land shared the stages with the crater and the field, one stage a tick, and ran 13 to
  28 s late, till the strike's end at 34 s dropped them; their reads' answers waited in memory meanwhile (some 27 MB)
  and took the mod past 64 MB. Now `hv_drive` runs by the real clock (`strike::clock()`, set each tick by lib.rs's
  `set_clock` and by `sim::play`: a stage that runs late catches up with all that is due instead of falling a stage
  behind each time), the reads in hand are capped (`BD_AHEAD`, `CR_AHEAD`), a land never loaded is done only near the
  middle (`TREE_R`), and the statues go in over five ticks (`STATUE_STEP`). One soak seed hid it: run `mod_soak`
  (`SOAK_LASERS=colossi SOAK_FULL=1`) on several (7, 9 and 11), six strikes each, and keep every one under half the fuel.
- **The Tsunami's land work is metered by its columns** (`strike/tsunami.rs`): a first version counted a column at a
  sixth of what it cost (a block-name lookup for every column's ground, the noise per column) and the game stopped the mod
  mid-strike ("it took too long", 50M fuel in one tick). Now the ground's kind is looked up once per palette name, the
  strength of the wave, its height and the scour streak are worked out per 4 by 4 cells, and the honest costs are
  charged; `mod_soak` over the tsunami (`SOAK_LASERS=tsunami`) shows the worst tick at about 13M of 50M. Keep any cost you
  add in `ts_chunk` honest, and the stage under `TS_STAGE`. A real village is the case to try: `wreck_ok`'s string
  searches per building block ran the mod out of fuel there, on nothing the synthetic land had (now once a palette name).
- **The Tsunami's model is in three places**: `TsGeo` (`strike/tsunami.rs`), `tsunami.wgsl`'s `ts_*` and `surge.rs`'s
  flow (and `ts_drift`). Change the arrival, the envelope, the profile, the drain (`ts_x`, `ts_fall`) or the speed in all of them; the tests
  (`it_reaches_the_player_when_the_sounds_say`, `the_front_comes_in_order_...`) catch only the plan's side. The
  pass's debris table (`TS_KINDS`, `TSB`, `TSM`) is mirrored in tsunami.wgsl too (`ts_kind` picks among the 24 by index). Its map's words also carry the land's height over the target's ground (`ts_ground`: the foot follows it). A log's long axis in `ts_piece_hit` is its block up: bark along it, end grain on its ends.
  The preview reads the table from `cargo test ts_write_table -- --ignored` (tools/preview.py does it).
- **A jump of the world's clock isn't always another world** (`in_world`): when the frames stall and the world runs on,
  the clock jumps forward, or back by what the client had run ahead (a Fold run under load saw -71). It counts as another
  world only with over `AWAY` seconds of frames since the last tick (each frame at most `AWAY_FRAME`; the fork ticks no mod
  at the title screen, but its frames run) or the player over `AWAY_ROOM` from where they were. On native a stall needs the
  window not drawn or the frames held up with the integrated server going on; `a_stall_is_not_another_world` holds both ways.
- **A call into the mod has a fuel limit** (a tick 50 million WebAssembly instructions, a frame 10 million; past it the
  game stops the mod for good: "it took too long"). `mod/src/meter.rs` counts each call's work (the loops that do the
  heavy work `spend`), and what can wait (a stage, a job of the Nuke's, an edit, a command, an answer taken in) waits
  for the next tick once it reads `SOFT`; a stage counts at least `STAGE_COST`. Keep any one stage well under a tick:
  split it rather than let it grow. The fork's `mod_soak` example (`cargo run --release -p horizon-mods --features
  fuel-trace --example mod_soak -- COPY_OF_dist/orbital N SEED`, `SOAK_LASERS=nuke`, `SOAK_TRACE=1`) plays the real
  mod.wasm headless and prints every hook's worst fuel; `stress::thousands_of_strikes` (ignored) plays fire, stop and
  re-fire sequences through lib.rs's own playback natively. The game logs a call that uses half its fuel, and on a
  stop which hook and the mod's stack. Both play targets far off on land not loaded (the far terrain's LOD: only the
  player's surroundings loaded, the target's chunks coming slowly or never once forceloaded), the player up to 1000
  blocks away, and stops in the first seconds and round the burst; `mod_soak` fails any call over half its fuel
  (`SOAK_MAX`). The meter can't see work it isn't told of: the native soak (release) fails a tick that takes more
  than 3 ms past what its counted work explains (`thousands_of_strikes`). Never scan everything left (columns not
  loaded, jobs, rings) each time a stage asks what's ready: keep it O(what's due). The Nuke's land waits for columns
  not loaded, asking again a ring at a time, and goes in late as they come; it leaves out what never loads (logged
  `nuke: N columns of the land never loaded`).
- **The open wheel is nearly all of a frame's fuel** (`mod/src/uplink/`; the rest of the frame hook is a few thousand
  instructions, some 60,000 at most under an Earthquake): about 0.2 M of a frame's 10 M at rest and 0.7 M at most as
  it opens, turns or a blade is pointed at (it was 1.3 M and up to 6.5 M). What keeps it there: nothing is measured,
  formatted or searched again every frame (`PlateFit` and `facts` for the plate, `rows`, `Row::opts`,
  `catalog::members_of`, `unit_circle`, `memo`, `Uplink::wheel`'s answer kept); a blade's name is placed by a search
  cut to where the blade can hold it (`geo::place`; `place_slow` tries every offset, 0.3 to 0.7 M a blade); each
  laser's target view is made once and kept, one a tick ahead of the wheel (`uplink::warm` from `tick`,
  `Proj::get`: the Crystal Bloom's takes 3 M; a footprint must go by its laser alone); lib.rs hands each frame's
  shapes back once drawn (`Uplink::recycle`: that very list, unchanged) and the next frame leaves standing the parts
  that have not moved (`Pen::keep`, by a `Key` of every number the part is made from: leave one out and the part goes
  stale). `a_frame_of_the_wheel_is_cheap` holds a frame's counted cost and allocations, `place_is_the_slow_search` the
  placing, `what_stands_is_what_would_be_made` the kept parts; `UPLINK_SAME=write:FILE` (then `check:FILE`)
  `cargo test --release --lib uplink::same::the_same_picture -- --ignored --nocapture` holds every shape of a long
  play to one written before a change. `/orbital meter trace` logs `fuel:` lines through the frame and the wheel's
  paint, which `mod_soak` built with `--features fuel-trace` turns into the fuel used by then.
- **A mod has 64 MB of linear memory, and it never shrinks**: past it an allocation fails and the game stops the mod
  ("it crashed (a panic)", in `cabi_realloc` as often as not). `mod/src/mem.rs` counts what's held; the log says
  `memory: strike's peak ...` as a strike ends and `memory: heap ...` as the heap grows, a warning past 48 MB (which
  `tools/game_check.py` fails). What the world answers lands in the mod's memory all at once, so bound what's asked
  before it's taken in; `a_supervolcano_stays_in_its_memory` holds the Supervolcano to it.
- **Single player's clock is the server thread's**: the client counts on by itself between the server's `SetTime`, so
  a server running behind puts the client's clock back when its word comes (and a client that hung sees it jump on).
  `in_world` allows for that (`SAME_WORLD`, a minute); it isn't a sign of having left. The log says the clock moved.
- **The Fold has three crease patterns on one set of tables** (`tools/foldview/pattern.py` writes them into fold_warp.wgsl and strike/fold.rs: change them there): twelve creases, five rings, and across a panel nothing, an X or a diagonal (`cp_mode`, the wheel's PATTERN row, `/orbital foldpattern a|b|c`, kept, read at the fire). params[10] carries it: under the level, 1024ths, 100 pattern + the player's panel + 1 (`fd_lie`, `cp_code`). The crater breaks along it (`facet`), and `fw_sag`, `fw_hurt` and `fw_sunk` go by the same nodes and lines, so the crater lands on what the bangs have already done.
- **The Fold's look is not in its pass.** The land's vertices and pixels go through the fork's `render.set-warp`
  (`shaders/fold_warp.wgsl`, API 11, built into terrain.wgsl and entity.wgsl by the fork's `gfx/warp.rs`; what follows its
  `// [fragments]` line is `world_fragment`, terrain pixels only), so `tools/preview.py` shows only `fold.wgsl`'s droplet, void and
  flash, and voxels of the crater (`fl_dump_land`; views fdtop, fdhigh, fdrim, fdfloor): judge the bending in the game. The warp
  is on only from FD_WARP_START to FD_WARP_END, and nothing is culled while it is (about 20 ms a frame in VillageNuke on an
  RTX 4070 Super, against 10 without). The land is a thin sheet: never let what is under it move on a lever
  (the old rings threw caves and the far tiles' columns into the sky). `fw_chain` must stay continuous in r and in the bearing: the
  far tiles' merged faces can't be cut by a tear. Only the player's island is a real break, its faces cut at the pixel.
  The beats and rings are kept in step by `the_warp_keeps_the_beats`. Falling blocks aren't entities to `@e`: `kill` misses them,
  and a no-gravity one is timed out through its `Time`, as `fd_peel`'s are.
- **The Fold's crater is made behind `render.hold-world`** (the fork's `gfx/hold.rs`, API 11): from `FD_HIDDEN.start` the terrain on
  screen stays as it was and the world changes under it. From the first bang the hold shrinks a tick at a time (`render.hold-world-within`, `fd_hold_areas`), the old land crumbling inward;
  fold_warp.wgsl's `fw_front` and `fw_freed_at` must keep to the same `FD_CRUMBLE`, and the warp goes by each vertex's own section (`warp_section`): by position alone, a vertex on a chunk's edge stretches a block up the height of the lift. The land has to be in by a second before its bang (`fold_land_goes_in_on_time_anywhere`). The rest goes on the frame at `FD_REVEAL`. The hold ends by itself after 30 s, past 1 GiB and on clear-post, a stop, another
  dimension. Every chunk is edited once, on its one tick (`fd_tick`): a second edit of a chunk is a second resend, nine light jobs
  and its meshes again, and that was the 12-30 fps after the last slam. The rubble and fires gathered in `late` are handed over behind
  the parts of the chunks they lie on (`flush`), and only once the crater's cuts are cached: an uncached heap went to 91% of a tick's fuel.
- **The Fold's crater is the crease pattern** (`fold_land.rs`): its outline the fourth ring's chords (`Shape::edge`, 228-353 out), a kite of the
  pattern a panel (`kite_drop`), the mandala laid on the kites. It swaps in held up by the warp at the land's level (`fw_sunk`, `FD_BOWL` =
  `FW_BOWL`) and falls in over ~3 s; the hold lets go 0.03 s before the warp lifts, or the old land shows a one-frame dome. **The mod has 64 MiB**
  (`runtime.rs`'s MEMORY): the land's square is ~19 MiB and worked-out edits wait in memory, so `FD_HELD` caps them and `FD_IN_FLIGHT` the reads
  (answers pile up otherwise: `rust_oom` on real land). The log gives the peak: `the mod's memory N MiB of 64`.
- **Scripted input doesn't reset the game's AFK limit** (60 s without real input: 30 fps; 10 minutes: 10 fps): a strike fired by
  script is capped part way through, in `horizon-ctl bench` and in recordings. `horizon-ctl options-set inactivityFpsLimit minimized`
  before a measurement, `afk` after it. Real play fires with a click, and the longest strikes end before 60 s.
- **A plan must be in time order**: playback stops at the first entry not due. `strike::plan` sorts nothing for the lasers with
  plans of their own, so each sorts its `ev` (the Fold's didn't, and its crater waited for its 49 s forceload remove).
- **`mod.wasm` imports must match the manifest's capabilities**; `cargo horizon-mod build` checks this.
- **The World Eater's pass is the biggest** (prelude + strike.wgsl up to its `fs_main` + `worldeater_path.wgsl` +
  `worldeater_body.wgsl` + `worldeater.wgsl`): `worldeater.wgsl` starts with `// [lean pass]`, so `passbuild.rs`'s
  `split_pass` drops every comment and blank line of the assembled pass (the FAST pass is about 225 KB of the game's 256
  KiB; `tools/check-shader.sh` measures it lean). Comments cost nothing; code does, and every call site of a big
  function is a whole copy for the compiler: keep one call per pipeline of `we_eye_hit_at`, `we_body_colour`,
  `wef_tlight`. QUALITY FAST runs its half-size stage (`fs_half`: the body, the dust, the caught view, at half width and
  height; `fs_join`: the upsample, the pieces, the lens), FULL `fs_main`; the tier (2 FULL, 1 FAST, 0 PERFORMANCE) is
  params[15] (`we_tier`), and `we_detail` scales the steps and counts with it and the picture's height (FAST 0.75 at
  1440 lines, PERFORMANCE half that). The first pick of it builds the pass on the render thread: the game freezes for
  about half a minute to a minute and a half the first time on `orbital-mod-api-12`.
- **The World Eater's `mod_data`** (`render.set-data`): the path from 0 (`we_path.rs`: header 0..16, an arch every 48
  words from 16; arches are appended during a strike and none of the earlier words change), the body's block table from
  512 (`WE_BODY_T`), the catch's words at 2048-2050 and the fx's block table from 3072 (`WE_FX_T` + 1024), the land's
  words from 8192 (`WE_LAND_T`: holes, tunnels, the furrow), the eye's (the swallowed player's view: shut, let-go, the
  track's knots) from 8704 (`WE_EYE_T`), and the per-tick tables from 20480 (`WE_PCS_T`: the live pieces, the jolt and
  lens events, each hole's billows and clumps at this tick and the next), written whole every tick by `we_fx.rs` and
  read by the pass between ticks. Keep the pass's `WEP_*`, `WEF_*` and `WE_*` offsets in step (`pcs_layout_in_step`,
  `we_wgsl_in_step`). Those tables cost the tick some 6 M of real fuel every tick on top of the land's stages.
- **The World Eater's world warp is on only while a dome is seen**: the game culls nothing while a warp is on (every
  resident section drawn, ~8 ms at 1440p), and the warp only paints the dome's teal cracks, so lib.rs switches it on
  only while a dome is up, within 420 of the player and in front of the camera (`we_dome_seen`); `/orbital perf
  nowarp` keeps it off for measuring.
- **The Convergence's clock and geometry are in two places**: `[cv shared]` at the top of `shaders/convergence.wgsl`
  and the `CV_*` constants and `cv_meet_y`, `cv_reach`, `cv_red_top`, `cv_gold_foot` in `strike/convergence.rs` (the
  beats, the surges, the heights, the stubs, the shells' speeds). Change one, change the other:
  `cv_pass_keeps_the_shared_clock_and_geometry_in_step` reads the pass's numbers. The three side files never keep a
  copy: they read `[cv shared]`, and each is reached only through its soft and sharp functions. The pass's crater
  radius (`CVG_CRATER_R` in `convergence_ground.wgsl`) is the built `CV_CRATER_R`, not the `crater` knob.
- **The Convergence's pass goes in without its comments**: `convergence.wgsl` starts with `// [lean pass]`, so
  `passbuild.rs` drops every comment and blank line of the assembled pass (about 190 KB of the game's 256 KiB; with its
  comments it would be about 290 KB, over the limit). The built `mod.wasm` carries it so.
- **The Convergence's `mod_data`** (`cv_table`, `Act::Table` the tick after it fires): word 0 `CV_MAGIC` (7171: the
  pass draws hashed stand-ins until it is in), 1 the seam's bearing, 2 the seed, from `CV_CRK` (16) the cracks'
  bearings, reaches and count, from `CV_SPR` (48) the atlas layers of `CV_SPRITES` (the islands through the rift;
  `cv_sprites`, look-alikes without them), from `CV_ISL` (64) the islands the land grows, from `CV_CRH` the land's
  heights along the cracks once `world.surface-height` has answered (`cv_crack_step`); `tune::send` puts its 17 words
  after them. Keep the pass's offsets (`CVG_CRACK_W`, `CVS_TEX`, `CVS_ISL`, ...) in step. params[15] carries the impact
  frames' bit (as the Rod's) and +0.25 with terrain on (the pass then leaves the fissures' trenches to the real blocks).
- **The Convergence's land is one chain of stages** (`cv_work`): the read (two rings asked a stage, up to four answers
  taken in), then the first job that can go, in order (a blast part never passes one that can't go yet), each stage
  about `CV_BUDGET` columns' worth (`Work::cost`, charged at `CV_UNIT` a unit on top of what the loops count). The
  land waits for unloaded columns, asking again a ring at a time, and leaves out what hasn't come by `CV_LAND_BY` (20 s
  after the blast) or `CV_PATIENCE` (4 s) after the last came once the crater's land is in (logged `convergence: N
  columns of the land never loaded`). `cv_no_stage_too_heavy_anywhere` (ignored, on its own) times every stage over
  the test lands; run `mod_soak` with `SOAK_LASERS=convergence` too.
- **The Earthquake's land is metered at its real cost** (`strike/eq_land.rs`): the cut keeps pace with the crack under
  `CUT_STAGE`, the rest's stages under `REST_STAGE` and `PASS_STAGE`; its costs were measured with `mod_soak`'s trace
  (`SOAK_TRACE=1`, the `eq cut:` points). Counted dearer, the cut falls behind the crack (`eq_land_cuts_the_faults_as_the_crack_passes`);
  counted cheaper, a stage runs past half a tick's fuel on high land. Anything done for every column of the cut wants
  working out once (`Work::lake`). `SOAK_LASERS=earthquake SOAK_FULL=1` plays it whole. Its state is made on the
  tick after it fires (`WORK_NEW`: filling the disc's grids is some 19M of real fuel, and with the plan's own work on
  the fire's tick it went over half). In the game the read's stages stood at 25M of a tick's 50M at 4,000 a column
  (`TAKE_COL`, now 4,600: the soak's unloaded land reads cheaper than real land), and a stage that looks for the
  trees with a full stage of the read behind it went to 52% (`TREE_TICK`). `tools/game_check.py` fails a run on the
  game's warning (a tick over half its fuel): play one with the player standing where they fired. `SOAK_TRACE=1 SOAK_LOG=1` prints each trace point with the real fuel by then (`@`), beside the meter's count.
- **The Earthquake's warp, pass and mod agree on the plates**: `EqPlates` in Rust and `earthquake_plates.wgsl` (and the
  warp's copy of the trees and slabs, `eq_tree_data`, `EQ_TREES`, `EQ_SLABS`) are kept in step by `eq_wgsl_in_step` and
  `eq_tree_wgsl_in_step`. The warp is on from 0.6 to 31 s and culls nothing while it is (the game draws every resident
  section): most of its frame time.
- **The Earthquake's land carries the states of what is built, and nothing else's**: its read is the fork's
  `world.read-column-states` (`columns::with_states`), which names the blocks on `EQ_STATES` (stairs, slabs, fences,
  walls, panes, doors, trapdoors, beds, signs, rails, crops, lying logs and the like: tags and names, each as
  `fill ... replace` takes a block) with their properties, and every other block by its name alone, as
  `world.read-columns` does. A plate moves by whole blocks and never turns, so a state read is the state written. The
  rest of eq_land.rs expects plain names (water and lava written as sources, leaves kept, a two-block plant's halves
  and a lying plain log's axis worked out): add a kind to `EQ_STATES` only if nothing there matches it by its whole
  name. Blocks that hold items still lose what they hold (the read has no block entities). A name the game doesn't
  know is passed over with a warning in the log.
- **To the Earthquake's land a building stands on the land, it isn't the land**: what people put up (`put_up`:
  strike/hu_blocks.rs's classes 6 and 7) counts as standing when a column's ground is found (`take_in`), as a tree
  does, and so does land held between two of theirs within `HELD` (a terracotta wall on its floor under its roof);
  and a column is lined with rock as a face only where the strike bared it (`Work::bared`: it stands over a
  neighbour at rest by more than its source stood over its own neighbour that way). Without both, a wall or a roof's
  edge four over the ground beside it was taken for a cliff and rock was written under its top three blocks.
- **A strike's world changes go through a budget**: at most 20,000 blocks and 400 commands a tick (`BLOCK_BUDGET`,
  `CARVE_CMDS` in lib.rs); the rest wait. Thousands of small commands in one tick hitch the game as much as too many
  blocks. `carve_queue` prints a laser's busiest ticks and commonest commands. Those count commands only: the Crystal
  Bloom's (and much of the Planet Killer's) land goes through `world.edit-blocks`, outside that budget; its
  `cb_edit_profile` ignored test prints its edits' busiest ticks.
- **Block edits are paced by the frame time** (`mod/src/pace.rs`): every chunk an edit changes is resent whole to the
  client, so a wave costs the frame per chunk, which grows with its radius (`nk_wave_profile` prints the chunks per
  quarter second). Edits wait in order and go in as fast as they are due while the frames are quick; while the
  smoothed frame time runs long (over 25 ms and 1.4 times what it was before the edits) fewer go in a tick, down to a
  floor. A landed piece's edit never waits, and `Act::Spare` (the forceload removes) waits for the edits. The log
  says `block edits paced: the last went in N s late` when they were held back.

## Verifying work

Shader: `tools/check-shader.sh` prints `OK` (every pass: the prelude + `mod/shaders/strike.wgsl`, the Downfall's, the
Planet Killer's, the Crystal Bloom's, the Sinkhole's, the Payload's, the Nuke's, the Rod's, the Supercell's, the
Hurricane's, the Tsunami's, the Supervolcano's, the Sky Breaks', the Carpet Bomb's, the World Eater's, the Convergence's, the Earthquake's, the Six Stars', the Colossi's and the Unloading's, each also at QUALITY FULL where it has a half-size stage). Mod: build, install, `./play.sh`, one
strike with terrain off, then one with terrain on in a throwaway world; the chat stays empty and the shaft reaches
bedrock. A change to the Colossi's plan: `mod_soak` with `SOAK_LASERS=colossi SOAK_FULL=1` on seeds 7, 9 and 11 (its
memory, besides its fuel). See [CONTRIBUTING.md](CONTRIBUTING.md).
Around every in-game strike run `tools/game_check.py mark` before it and `tools/game_check.py watch` (or `check`)
during and after it: if it reports the mod stopped (out of fuel, a panic, a failed start), the run failed, whatever it
looked like.
