# Changes

What each release of Orbital Laser added, newest first. The current release is in the [Horizon README](../HORIZON.md#new-in-0520); each release's notes are in [docs/releases](releases).

## 0.5.20

A new laser, the Unloading (the wheel's EARTH class, `/orbital unloading`). The world is scanned from the block you aim
at, lets go and falls into a void from the horizon inward, chunk by chunk, the sky with it in plates, until only the
chunk you aimed at is left; then it loads back as a wave from the middle outward and is switched back on from that
chunk in a front of green light. Near the target about 380 chunks are really deleted, down to the bottom of the world:
a hole about 350 blocks across with the last chunk standing in its middle. With knockback and terrain damage on, the
void catches you if the ground goes out from under you and carries you to the last chunk; holding sneak breaks free.
`/orbital terrain off` plays the same picture and deletes nothing. Its sounds are cut from CC0 recordings (credited in
NOTICE). On the fork it needs `orbital-mod-api-14`, as 0.5.19 did; it isn't in the native version. **Photosensitivity
and motion:** hundreds of chunks and sky tiles flicker pink and black, bright green and white light at the end, camera
shakes; nothing softens it. See [The lasers](LASERS.md#the-unloading).

## 0.5.19

A new laser wheel. It shows one class of lasers at a time as blades round a hub (BEAMS, ORBIT, BOMBS, STORMS, EARTH),
turned by the arrows either side, the scroll wheel or the arrow keys. The hub shows what the laser you point at does to
the land, from above and to scale, with that laser's own settings under it, and a plate under the wheel has its picture,
what it does to you, its crater, how far it flattens, how long it runs, its range and how often you have fired it.
TERRAIN DAMAGE is at its top left, and SETTINGS at its top right opens a page with QUALITY, SHOW LOADED LASER, FLY SPEED
and SEED. Your settings carry over and every command works as it did. On the fork it needs the new release
`orbital-mod-api-14`. There is no native file. See [Playing](PLAYING.md#the-wheel).

- **Over the game:** the loaded laser's icon and name over the hotbar while you hold the Designator, with
  `TERRAIN DAMAGE ON` or `OFF`, and a ring round the crosshair that fills as the designator charges, in place of the
  status panel and the action bar's countdown.
- **LOADING:** a laser's effects are built in the background when it is loaded, so the game no longer freezes for them
  (most of a minute for the World Eater's the first time). `LOADING` shows until they are ready, and the designator
  fires nothing until then.
- **Your view settings:** the wheel, the mark and the countdown say when your render distance and LOD Distance won't
  show a strike: `NEEDS LOD DISTANCE ON` for the Fold, `LOD DISTANCE OR A HIGHER RENDER DISTANCE RECOMMENDED` for the
  others it applies to.
- **Fired counts:** the wheel keeps how often you have fired each laser, and marks the ones you never have `UNFIRED`.
- **Rows renamed:** IMPACT FX is IMPACT FRAMES, FOLD is PATTERN, FOLLOW is FOLLOW CAMERA, PANEL is SHOW LOADED LASER,
  LOCK SEED is SEED's LOCKED or RANDOM. `/orbital hud on|off` now shows or hides the loaded laser's mark.
- **The Earthquake erupts:** with terrain damage on, a curtain of lava fountains lights along the trench from 18.9
  seconds and throws lava bombs that leave magma, blackstone or basalt where they land. From 21.8 seconds, with the
  land still, up to four big blocks of the low side's edge break loose one after another, lean out over the trench and
  sink into the lava, each leaving a bay; an aftershock at 25.5 seconds jolts the land and the fountains surge once
  more. A fracture line races ahead of each crack and throws the land beside it up in slabs. Thin pillars and sheets of
  land left standing where two cracks met are cut with them, trees and water at a cliff's face stand on a ledge, and
  each waterfall takes its water's own tint. See [The lasers](LASERS.md#the-earthquake).
- **What you built keeps its shape:** stairs, slabs, fences, walls, panes, doors, trapdoors, beds, signs, rails and
  crops on land the Earthquake moves are set down as they stood (they used to come back in their plain shape, stairs
  all facing one way), and a wall or a roof's edge is no longer taken for a cliff's face and filled in with rock.
  What a chest holds and what a sign says are still lost.
- **Setup in one command:** unzip the download and run `./play.sh`. The first time it sets everything up: it
  downloads the Orbital Laser build of Horizon after asking, has Horizon's resources made from your own Minecraft (or
  uses the ones a Horizon you already have has made), installs the mod and starts the game. After that it just starts
  the game, and for a new version of the mod it updates what is installed. `python3 orbital-setup.py --check` says
  what is missing without changing anything. See [Setup](SETUP.md#fork-version).
- **No ping:** `play.sh` and the setup start the game with Horizon's once-a-minute "someone is playing" ping switched
  off.
- **The fork's download prepares by itself:** `orbital-mod-api-14` carries what `horizon-prepare` needs beside it, with
  the Minecraft 26.3 files Mojang has republished since October; earlier downloads could only borrow another Horizon's
  resources.

## 0.5.18

A new laser, **the Colossi**. Five stone giants about 220 blocks tall heave themselves out of the earth in a ring round
the target, slam their hammers into the land one after another and then together, and the cracks they open meet and
blow the land apart. They're left kneeling as stone statues round a terraced crater about 317 blocks across. It's on
the wheel's fifth page and `/orbital colossi`; on the fork it needs `orbital-mod-api-13`, as 0.5.17 did. It isn't in the
native version. The giants and their hammer were made in Tripo and turned into blocks with
[model2mc](https://github.com/Stink-O/model2mc); this laser was sponsored by Tripo. Its impact frames and flash follow
`/orbital impactframes` and the wheel's FLASHES row. See [The lasers](LASERS.md#the-colossi).

- **The Earthquake over water:** where its fault ran through water, the slabs breaking off the low edge took the water
  and the seabed with them as they tipped, drawn as stretched blue and black sheets. The slabs' land is checked as the
  strike fires now, and only slabs standing dry break away.
- **The native version is off for now.** Horizon's launcher moved to a new mod format on 18 November 2026 and no longer
  installs `.hnmod` mods, so Orbital Laser left its Mods page. This release has no native file; 0.5.17's stays on its
  release for Horizon builds from before the change.

## 0.5.17

A new laser, **the Earthquake**. The ground splits open along a fault through the target with a trench of lava down it,
the land on your side is thrust up into a cliff in lurches while the far side drops away, and it comes to rest moved for
real: cliffs of banded rock up to about 90 blocks high over a lava canyon. You can ride the land up. It's on the wheel's
fifth page and `/orbital earthquake`; on the fork it needs the new release `orbital-mod-api-13`. It isn't in the native
version yet. See [The lasers](LASERS.md#the-earthquake).

A second new laser, **the Six Stars**. A wanted level climbs to six stars at the top of the screen while the sky turns
to a golden-hour sunset; the last star tears out of the screen, turns into a burning star the size of a hill and falls on
the target. Its five points plough out across the land and it leaves a five-pointed star about 340 blocks tip to tip
burnt into the ground. It's on the wheel's fifth page and `/orbital sixstars`; it plays natively too. See
[The lasers](LASERS.md#the-six-stars).

- **The native version brought up to date**, every laser played on regular Horizon for it (`native/SWEEP.md`). The Six
  Stars, the Sky Breaks, the Carpet Bomb, the World Eater and the Convergence play natively; the Fold (its water through
  the world warp) and the Earthquake (it needs calls upstream lacks) stay greyed out there.
- **Native: built on upstream Horizon `4626921`**, which has the three fixes sent upstream for it: the sound output
  reopened without stopping what plays, with a longer buffer
  ([horizon-rust/horizon#15875](https://github.com/horizon-rust/horizon/pull/15875)); swapchain images waited for on
  the CPU on NVIDIA under Linux, so no frame hangs the GPU on the compositor
  ([horizon-rust/horizon#13885](https://github.com/horizon-rust/horizon/pull/13885)); forced chunks past 4,096 answered
  from bitmaps instead of a scan of every one, the Supervolcano's slowdown
  ([horizon-rust/horizon#15878](https://github.com/horizon-rust/horizon/pull/15878)). The launcher builds it with
  horizon-mixins `5a64af9`.
- **Native: a strike's forceloads are chunk tickets** in the native glue: upstream's `/forceload add` now waits on the
  server thread for its chunks, and the Supervolcano's few hundred froze the game for half a minute.
- **Native: big strikes no longer leave whole chunks standing in their craters.** Upstream takes at most 32 mod messages
  from a player a server tick and drops the rest without a word, while the native glue sent up to 32 a client tick: with
  the server behind during a big strike (the Planet Killer, the Supervolcano, the Nuke) much of a strike's world work
  (block edits, land reads, forceloads) was thrown away. The glue now numbers its batches, the server half acknowledges
  them, at most 30 are ever on their way, and one not acknowledged goes again; edit runs go packed (13 bytes instead of
  25) so more fits a tick. Edits for a chunk not loaded yet (upstream's `edit_blocks` leaves those out) wait in the
  server half until it and its neighbours are, for up to two minutes, its ticket kept meanwhile. The fork never had this
  (its mod calls the world directly).
- **Native: stereo sound files go in as mono.** The fork sums every sound file to mono and places it in the world;
  upstream plays a stereo file direct, as OpenAL plays music (no distance, no direction). `native/package.py` writes
  each stereo file as the same sum (the channels' mean, Vorbis q6), so a strike sounds as on the fork; it also keeps the
  file under the registry's 64 MiB (the Convergence's and the World Eater's sounds took it to 73 MB).
- The Supervolcano asks again for land that answered late instead of forgetting it, and the Sky Breaks waits a little
  longer for the land under its island (both for slow servers; the fork plays as before).
- The native download is `orbital-laser-native-vX.Y.Z.hnmod`; the game finds its content by the mod id.

## 0.5.16

A new laser, **the Convergence**. The Nether breaks up out of the ground and the Aether down out of a rift in the sky:
the land round the target cracks open with fire and ash rushing out of it, and the sky tears open over it. A column of
fire and a column of light race at each other and strike in the air, push each other up and down in six surges, and the
light drives the meeting point down into the ground in one huge blast. The land is torn in two: a crater about 170
across, half Nether and half pale stone and moss with a seam of obsidian between them, and a few small islands of the
Aether left hanging in the sky over it. It's on the wheel's fifth page and `/orbital convergence`; on the fork it needs
the release `orbital-mod-api-12` (no new fork release). It isn't in the native version (`orbital.hnmod`) yet. See
[The lasers](LASERS.md#the-convergence).

- **Snow no longer hangs in the air** where a strike clears the leaves and plants it lay on (the Crystal Bloom, the
  Sinkhole, the Payload, the Nuke, the Rod from God, the Fold, the Carpet Bomb and the Convergence; not yet the World
  Eater).


## 0.5.15

- **The World Eater**, the twentieth laser, on the wheel's fourth page and `/orbital worldeater`, and the first that
  hunts the player. No beam: a rumble grows under the land as something ploughs through the ground towards the target
  from some 420 blocks off, the land bucking over it in real blocks, trees toppling and dust bursting up along its
  track. At 9 seconds the land over the target domes up and cracks open glowing teal, and a worm the size of a mountain
  bursts out, throwing earth and whole trees: 68 blocks thick and over 1,800 long, built of real blocks, plated in
  deepslate and blackstone, sculk glowing teal in its seams, a round mouth of six jaw petals round three rings of teeth,
  its throat glowing soul-blue. It dives back in and comes after you: two or three low hops, each breaking out nearer
  where you are, then a great arch some 250 blocks over the land with its jaws spread and a bellow, coming down mouth
  first on you. If its mouth closes over you (or it comes up under you) it swallows you: the jaws shut round the view,
  a moment's dark, then you're carried down its glowing throat with the land it ate tumbling past, along its tunnel,
  and spat out over the land where it breaks out next (one more small arch to do it, if need be). It leaves a hole to
  bedrock about 80 across with a heaped rim and felled trees where it broke out, one about 90 across caving to a funnel
  where it bit in, sculk creeping out round them, and a trench about 50 wide and 25 deep over every stretch it
  tunnelled, sinking once its tail has passed; every mob within about 110 of its holes and its way is killed. HUNT (the
  default) lasts up to 90 seconds; SCRIPTED (the wheel's TAKE row, `/orbital worldeater scripted`) is the one-arch show
  across your view, the same every time, 46 seconds. KNOCKBACK off or terrain damage off keeps it a show: it can't
  swallow you then. QUALITY FAST draws its body and dust at half size. Its sounds are its own (`tools/sounds_worldeater.py`):
  a croaking voice as it breaks out, bellows and bites, the burst out of the ground (built over CC0 recordings, listed
  in NOTICE), the grinding of the land as it moves under it (`/orbital wormground a|b|c|old|off` picks the take, for
  the session), the swallow and the wind down the throat. **Photosensitivity:** hard camera jolts as it breaks out and
  bites in; being swallowed turns the picture dark for under a second, then rushes you down a glowing tunnel for several
  seconds, your view carried and thrown.
- **QUALITY PERFORMANCE**, a third QUALITY setting (`/orbital quality performance`, the wheel's QUALITY switch clicked on
  to PERF): FAST, with the World Eater at its lightest.
- It runs on the fork's `orbital-mod-api-12`, as 0.5.13 and 0.5.14 did: no new fork release.
- The native version stays at 0.5.14: the World Eater isn't in it yet.
- The README's steps for putting the native file in by hand are back (they went missing in 0.5.14's README).
- The World Eater's land work is paced by its real cost, so no tick of the mod takes over half its fuel (the final
  test build logged ticks at 50-57%).

## 0.5.14

- **The Carpet Bomb**, the nineteenth laser, on the wheel's fourth page and `/orbital carpetbomb`. No beam: a heavy bomber
  comes in high out of the haze beyond the target, its four contrails behind it, and lets a stick of thirteen bombs go as
  it passes over the start of the line. They walk a line of blasts across the land towards you from 7 seconds, about
  half a second apart: each a flash, a low boiling cloud lit from inside as it goes off, a front of dust racing out over
  the land and fires left in its crater, the dust rolling along the line into one wall. The bomber flies on over and
  past you. The last bomb, at about 15 seconds and at least 100 blocks in front of you, is the biggest: its cloud boils
  up out of the crater into a broad dome over a skirt of dust, its head leaning downwind, a pale condensation flash
  races across the land with its shockwave, burning debris is thrown far, and as the front reaches you the camera jolts
  hard, it throws you back (KNOCKBACK) and muck lands on the lens. It leaves a trench of craters about 25 across and 8
  deep along the line, the last one about 65 across and 16 deep with stepped walls and a few fires on its rim, the land
  flattened, the trees felled and the grass charred out to about 150 round the last. It reaches 1000 blocks and lasts
  37.5 seconds. QUALITY FAST draws its smoke, dust and shockwaves at half size. Its sounds are synthesised by
  `tools/sounds_carpetbomb.py` (the bombers' drone, the blasts near and far, rolling into one wall of sound; no falling
  sound); the last blast plays the Payload's ALT blast with the Nuke's ALT under it. **Photosensitivity:** each blast is
  a quick flash with an orange glow through the smoke and dust for about a second, thirteen of them half a second apart;
  the last one's flash is brighter and lights the land round it, and a pale flash races across the land with its
  shockwave.
- It runs on the fork's `orbital-mod-api-12`, as 0.5.13 did: no new fork release.
- **The native version catches up to 0.5.14**, pinned to upstream Horizon `89f236e3e`. The Fold, the Sky Breaks and the
  Carpet Bomb show greyed out there ("On the fork now, native soon") until each has been played natively.

## 0.5.13

- **The Sky Breaks**, the eighteenth laser, on the wheel's fourth page and `/orbital skybreak`. No beam: a disc of land
  tears free round the target, rises into the sky and sinks into it; the sky rings, a vast hand presses on it from behind
  and at 9 seconds its fist punches through, cracks racing out across the whole sky. An eye slides into the hole and finds
  you. Up to seven panes of sky break free one by one and wedge into the land round the target as real blocks of ice, snow
  and obsidian. The eye flares and turns away, the fist is thrown back down through the hole and slams the land on the
  target, leaving a crater about 140 across and 20 deep with its knuckle prints in the bottom, and the sky heals over. A
  shockwave and a wall of dust run out from the slam, and the camera jolts and muck lands on the lens as they reach you.
  It reaches 1000 blocks and lasts 49.5 seconds. QUALITY FAST draws its dust at half size. Its sounds are its own, all
  synthesised but for the glass of the shudder after the slam, which is slices of four CC0 recordings of glass breaking
  (credited in `NOTICE`); the slam plays the Payload's ALT blast. **Photosensitivity:** a blinding flash at the punch, the
  whole picture's light jumping for a fraction of a second; a brief brightening at each pane's impact; the eye's flare at
  about 35 seconds; and a grey-out of under a second as the slam's shockwave passes you.
- It runs on the fork's `orbital-mod-api-12`, as 0.5.12 did: no new fork release.
- The native version stays at 0.5.12, without the Sky Breaks.

## 0.5.12

- **Supervolcano**, the seventeenth laser, on the wheel's fourth page and `/orbital supervolcano`. A small laser satellite
  comes down on its jets, melts a hole through the crust and lifts away; the land swells round the hole for ten seconds,
  then opens in a ring 560 across and a column climbs to some 1,800 blocks, blotting out the sun, its umbrella across the
  whole sky with lightning in it. The column falls back, the ground inside the ring drops and a wall of ash rolls out over
  the land and over you, near black, the ground shaking. It ends on a blood-red sun over a caldera about 560 across and 90
  deep, a floor of cracked black crust and lava, its ten biggest thrown plates lodged in the land as real blocks. Its vent
  is at least 1,000 blocks in front of you and it lasts 88 seconds. QUALITY FAST draws its ash cloud at half size (FULL costs
  about 50 ms a frame at 1080p, FAST about 17). **Photosensitivity:** a white-out of under a second at 18 seconds, and lightning in the
  cloud and over the land from about 26 to 80 seconds.
- The fork's release `orbital-mod-api-12` is needed: `render.set-hand-tint` (a mod may tint the hand; the Supervolcano's
  tint is off for now, it went far too dark), and the chat now knows a mod's commands, so `/orbital` is no longer marked
  unknown and its words fill in as you type.
- **No more freeze and crash mid-strike on NVIDIA while the screen is captured** (the fork, Linux): during a heavy strike
  such as the Supervolcano, with OBS or another program capturing the screen, the game could freeze for a few seconds
  and crash (`Xid 109 CTX SWITCH TIMEOUT`). It made the graphics card wait for the screen to hand back its image; it now
  waits for the image without holding up the card. That's in `orbital-mod-api-12`.
- **The effects build on OpenGL and DirectX 12, not only Vulkan** ([#12](https://github.com/Stink-O/orbital-laser/issues/12)).
  The passes no longer read the depth in a way OpenGL refuses, or write vectors at a run-time index, which DirectX 12's
  compiler can't unroll. On the native version they draw on DirectX 12, all but the Downfall's, which that compiler still
  can't build; on OpenGL the game's frame can't be copied yet, so the native version skips its effects there with a
  warning in the log instead of ending the game.
- **The native version catches up to 0.5.12**, on upstream Horizon `fdc87ae` (the 2026-11-08 Nightly): the Supervolcano
  plays. The Fold shows greyed out in the wheel ("Not on the native build yet") until upstream
  numbers the hook points it needs; the native build greys out any laser it can't play.

## 0.5.11

- **The Fold**, the sixteenth laser, on the wheel's fourth page and `/orbital fold`. No beam: a drop of liquid metal falls from high in the sky, brakes
  over the target and goes into the land, and the land folds along twelve creases and five rings into a tube round you. The hole boils shut, one drop falls
  to the target, and it all comes back, ring by ring, each bang showing its ring's real damage as the old land crumbles inward. Then the crater falls in and fire runs out over the land.
  Three crease patterns: the wheel's FOLD row or `/orbital foldpattern a|b|c`.
- The fork's release `orbital-mod-api-11` is needed: `render.set-warp` and `world_fragment`, `render.hold-world`, and `render.hold-world-within`.
- A Windows test build of the fork version, game and mod in one zip, so far only run under Wine.
- The native version stays at 0.5.10, without the Fold: regular Horizon doesn't have those renderer changes yet. The release carries the same 0.5.10 `orbital.hnmod`.

## 0.5.10

- **Tsunami**, the fifteenth laser, on the wheel's third page and `/orbital tsunami`. No beam: over three seconds the
  horizon stands up into a dark wall 320 blocks high and over five kilometres wide, and it comes in at about 100 blocks
  a second, losing height over the land, its lip tearing and its foot a brown boil of what it has swept up. It hits the
  target at 9 seconds and rolls on over you: a blow, seconds of foam, then green water with trees and pieces of houses
  going by. It hauls you to the surface and you ride the torrent down as it falls, to be set down about where it found
  you (hold **sneak** for half a second to break free; `/orbital knockback off` leaves you standing in it). It sweeps a
  swath 700 across for real: trees to stumps, buildings to footings, the soil scoured to mud and gravel in streaks along
  the flow, channels gouged, wreck strewn, a line of drift at its limit, boats stranded inland and ponds left in the
  hollows. Every mob and dropped item in the swath dies; chests and the like stay. It has its own sounds and lasts 42
  seconds. **Photosensitivity:** the blow is one white flash over the whole picture, about a fifth of a second.
- **Switching lasers is smoother.** A laser's effects have to be built when you pick it, which can stop the
  game for a moment, up to a few seconds the first time. On the wheel that now happens with the wheel still up, saying
  LOADING, and on the native version it happens in the background while the game keeps running, and going back to a laser is
  instant. On the Orbital Laser build the pause is still there behind the wheel, and `/orbital <laser>` still stops the
  game for it.
- **A long stall no longer ends a strike.** If the game stopped drawing for a while (the window hidden, the machine busy)
  the mod took the jump in the world's clock for another world and ended the strike. Leaving the world still ends it.
- **Native: world changes need operator level 4.** On a server or LAN host, a strike's world changes run at the console's
  level, so they are now taken only from a level 4 operator. Before, a level 2 operator with a modified client could run
  any command that way. Single player is unchanged.
- **Native: a guest's `/orbital` no longer changes the host's game,** and the command is listed for level 4 operators.
- **Native: built on a newer Horizon.** Land a strike changes out of your view now shows in far terrain, and the first
  person hand draws during the Hurricane.
- The `native/` folder holds the exact source of the native build. NOTICE no longer gives a count of the sounds, and
  names the scripts that make them.

## 0.5.9

- **The Orbital Remote is removed.** The Designator is the mod's one item now. `/orbital give` gives only the
  Designator, and the wheel opens with **R** while you hold it, or with `/orbital wheel`. A Remote left in an old
  world's inventory loads as an empty slot: it does nothing and breaks nothing.
- **R opens the wheel only with the Designator in hand.** With anything else in hand the mod ignores R.
- **Leaving the world mid-strike ends the strike.** Nothing of it carries into the next world: its plan, the land
  changes still waiting and its sounds still to come are dropped. The chunks it forceloaded are let go the next time
  that world is played (also after the game was closed mid-strike). The pause menu already held a strike still,
  sounds included; that is unchanged.
- Known gap: Horizon doesn't stop sounds that are playing when you Save and Quit to Title (its own too), so a
  strike's sounds can run on over the title screen. That needs an engine fix.

## 0.5.8

- **Hurricane**, the fourteenth laser, on the wheel's third page and `/orbital hurricane`. A hurricane some 3,500
  blocks across spins up over the target: storms gather into spiral rain bands round a dense core, the eye opens into
  a stadium of cloud and lightning bursts in the eyewall. The wind tears the land up round the eyewall, trees,
  buildings and the ground's top blocks, and whirls thousands of blocks round the eye in the game's own textures,
  whole trees tumbling among them. Mobs are carried round, and so are you (hold **sneak** for half a second to break
  free). At 46 seconds it flings everything out and it comes down as real blocks, then the cloud breaks up. It has its
  own sounds, rain and thunder, and lasts 64 seconds. **Photosensitivity:** its lightning is bright flashes in bursts.
- **No more pop-up messages.** The strikes' messages over the hotbar are gone, and so is the MESSAGES switch. Only two
  things still show there: the designator's countdown while you hold it on a target, and NO TARGET IN RANGE. Firing
  during a strike just clicks.
- **Needs the next Orbital Laser build of Horizon, `orbital-mod-api-10`** (it adds the game's block textures for the
  mod's effects and the Hurricane's carry). Older builds won't start the mod.

## 0.5.7

<p align="center">
  <img alt="The Rod from God standing in its crater, banded in gold, the land round it bleached white and gold" width="720" src="40-rod-crater.jpg">
</p>

- **Rod from God**, the twelfth laser, on the wheel's third page and `/orbital rod`. A colossal rod of dark forged metal
  dropped from orbit, with no explosive. It comes straight down onto the target as a golden-white star with god rays
  streaming from it, puts on a last hard burst of speed and slams in. The picture holds on the hit for about a fifth of
  a second of impact frames, then lets go into a blinding burst, a jet of molten rock and a ring of dust racing out
  over the land. The crater is blasted out first and then lined in quartz, calcite and gold, and the rod stays
  standing in it, 171 blocks long with 130 of them over the crater floor, the floor round its foot heaved up in broken
  slabs. It has its own sounds and lasts 60 seconds.
- **Impact frames in three looks:** KANADA (the default), BLACK FLASH and CINEMATIC, or OFF, on the wheel's
  **IMPACT FX** row or with `/orbital impactframes`. **Photosensitivity:** they are a fifth of a second of hard
  full-screen cuts. `/orbital impactframes off` leaves them out.
- **For filming:** a follow camera that orbits the Nuke's or the Payload's bomb as it comes in (`/orbital follow`, the
  wheel's FOLLOW switch), a KNOCKBACK switch for the Nuke and the Rod, a seed you can type or lock for repeat takes of
  the same strike (`/orbital seed`), and `tools/world_snapshot.py` to put a world back between takes.
- **The wheel rearranged:** the strike options down the left (SEED and LOCK SEED, then KNOCKBACK and FOLLOW for the
  lasers they apply to), MESSAGES, PANEL and QUALITY down the right with a red STOP STRIKE under them during a strike,
  and the IMPACT FX and BLAST SOUND rows under the ring.
- **Supercell** (page three): a storm called down onto the target. Lightning strikes faster and faster, more at once,
  until every bolt draws in and merges into one colossal strike that leaves a crater veined with fused glass. Its
  fires are left burning. `/orbital supercell`.
- Still needs the Orbital Laser build of Horizon `orbital-mod-api-8` or newer, the same as 0.5.6.

## 0.5.6

<p align="center">
  <img alt="The Nuke: a mushroom cloud hundreds of blocks tall towering over its crater" width="720" src="35-nuke-cloud.jpg">
</p>

- **Nuke**, the eleventh laser, on the wheel's third page and `/orbital nuke`. A white-hot streak across the sky, a
  dive, then a blinding flash, a fireball boiling up into a mushroom cloud and a shockwave in a wall of dust that
  knocks you off your feet. It leaves a terraced crater about 200 blocks across, the land flattened out to about 230
  and scorched out to about 480. It lasts 90 seconds.
- **The Payload** casts its cloud's shadow on the land, and its craters cut into water naturally.
- **No more "took too long".** Big strikes are split into small steps, so no laser stops the mod, and terrain goes in
  paced by the frame rate, with much less stutter.
- **Needs the next Orbital Laser build of Horizon**, `orbital-mod-api-8` (it adds `world.push-player`, the Nuke's
  knockback). Older builds won't start the mod.

## 0.5.5

<p align="center">
  <img alt="The Payload: a column of smoke boiling up out of the crater, the bomb's trail still hanging in the sky" width="720" src="32-payload-column.jpg">
</p>

- **Payload**, the tenth laser, on the wheel's second page and `/orbital payload`. A bomb, not a beam. A bright point
  drifts high across the sky trailing smoke, then dives as a fireball, shedding burning chunks and crackling as it
  tears through the air. It hits, a ragged column of smoke rises out of the crater and a wall of dust races out over
  the land. It leaves a crater about 42 blocks across, the land swept bare out to about 85 with the trees felled
  pointing away from it, and every mob within 90 killed. It lasts 70 seconds, its sounds arriving late with the
  distance. Two blasts to pick from: the wheel's **BLAST SOUND** row or `/orbital payloadsound main|alt`.
- **STOP STRIKE** on the wheel (top left while a strike runs) and `/orbital stop` end a strike there and then.
- **QUALITY FAST or FULL** on the wheel and `/orbital quality`: FAST (the default) draws the Payload's smoke at half
  size, about 4 ms a frame at 1080p instead of 11.
- **Best on the next Orbital Laser build of Horizon**, `orbital-mod-api-7` (it adds a half-size stage for a mod's
  post pass, which QUALITY FAST uses). `orbital-mod-api-6` still runs it, drawing the smoke at full size.

## 0.5.4

<p align="center">
  <img alt="The Sinkhole: cracks racing out over the land from the target" width="720" src="25-sinkhole-cracks.jpg">
</p>

- **Sinkhole**, the ninth laser, on the wheel's second page and `/orbital sinkhole`. Nothing comes from the sky. A
  seismic warning, a deep rumble and birds scattering, then cracks race out over the land in spurts. The middle gives,
  and the land caves in from there outward in slabs that carry the real ground (its blocks, biome colours and trees) as
  they tip into a dark pit. Dust boils up, then an echoing silence. It leaves a sheer pit about 225 blocks across down
  to bedrock, its banded walls darkening downward, with ledges, roots and waterfalls where it cut a river or a lake. It
  lasts 40 seconds, with its own sounds.
- **Needs the next Orbital Laser build of Horizon**, `orbital-mod-api-6` (it adds `world.read-columns`, which reads the
  real blocks and biome colours of the land). Older builds won't start the mod.

## 0.5.3

<p align="center">
  <img alt="The Crystal Bloom: crystal spires blooming out of the cracked ground" width="720" src="21-crystal-bloom-bloom.jpg">
</p>

- **Crystal Bloom**, the eighth laser, on the wheel's second page and `/orbital crystalbloom`. Crystals heave up out
  of cracked ground and 46 spires bloom over the land. They resonate with prism beams under an aurora, then shatter
  into about 200 pieces, each landing as blocks of its own shape on the ground where it falls. It leaves a glowing
  geode crater with a crystal-lined well to bedrock, broken pillars and shards. It lasts 60 seconds, with its own sounds.
- **Strikes tidy up after themselves:** loose plants, leaves and cut trees are cleared at the blast's edge, the Planet
  Killer's too.
- **Faster.** The Crystal Bloom's pass reads a table the mod works out once a strike (the fork's new
  `render.set-data`), about halving its GPU time at the heaviest moments.
- **Needs the next Orbital Laser build of Horizon**, `orbital-mod-api-5` (it adds `world.surface-height` and
  `render.set-data`). Older builds won't start the mod.

## 0.5.2

<p align="center">
  <img alt="The Planet Killer's towers on the horizon striking the ring of light in the sky with bolts of lightning" width="720" src="17-planet-killer-lightning.jpg">
</p>

- **Planet Killer**, the seventh laser, on the wheel's second page and `/orbital planetkiller`. Seven towers grind up
  out of the land on the horizon and strike a ring of light in the sky with lightning. The ring fuses and fires a beam
  down, and the land domes up and bursts. It leaves a crater about 480 blocks across with a shaft to bedrock, a broken
  rim of thrown rock, chasms and charred land. Then the ring, crushed to a point, falls into the crater and bursts
  again. Its sounds are its own, and its explosion is modelled on measurements of a real one.
- **Faster terrain.** The Planet Killer writes its crater straight into the world's chunks through the fork's new
  `world.edit-blocks`, instead of thousands of commands, so there is far less stutter. Its land is done about 25
  seconds into the strike.
- **The wheel fits any window**, down to the smallest GUI (320 × 240), with short blurbs and tidier spacing.
- **Needs the next Orbital Laser build of Horizon**, `orbital-mod-api-4` (it adds `world.edit-blocks`). Older builds
  won't start the mod.

## 0.5.1

<p align="center">
  <img alt="The Downfall: the burning ship ploughing into a mountain, earth flung up along its sides, smoke trailing behind" width="720" src="15-downfall-crash.jpg">
</p>

- **Downfall**, the sixth laser, on the wheel's second page and `/orbital downfall`: the Mothership brought down by a
  meteor. Its roof turrets fire on the meteor and break it up, the pieces hit it anyway, it falls and crashes into the
  land, crushing what it lands on and burying itself half its height, then the black hole engine in its stern ruptures
  and swallows the wreck. See [the lasers](LASERS.md#downfall).
- **A second page on the wheel** (its arrows, its tabs or a right-click turn it).
- **A colour for each ship**: the Mothership green, the Downfall red, or amber, blue, violet or white, from the swatches
  beside the arrival row or `/orbital colour …`.
- **Faster flying** for getting round the craters: the FLY SPEED bar over the wheel's title (1x to 40x) and the box
  beside it (type any speed up to 1000x), or `/orbital flyspeed N`. Kept between sessions.
- **Switches for the clutter:** MESSAGES turns the strikes' messages over the hotbar off, PANEL hides the status panel
  (or `/orbital messages off`, `/orbital hud off`).
- **`/orbital skip SECONDS`** starts the next strike part way in, with terrain damage off, to look at one moment of it.
- **Every blast now clears to the sky:** a strike under a hill or a mountain no longer leaves a tunnel or floating
  hilltops.
- **No more "it took too long":** a strike's heavier world changes are worked out a little each tick, so a big one can't
  overrun the mod's per-tick limit.
- **On Horizon's new renderer.** Horizon replaced its shader-pack support; the fork now gives a mod its own post pass
  on the new renderer and the integrated server, and the effects look as they did.
- **A new logo.**
- **Needs the newest Orbital Laser build of Horizon** (`orbital-mod-api-3`: the new renderer, flying speed and typing
  on the mod's screen are new in it).

## 0.5.0

- **Mothership**, the fifth laser, on the wheel and `/orbital mothership`. A kilometre-long ship of dark metal and
  green light drops out of nowhere over the target, charges, drills a shaft to bedrock and sweeps its beam away from
  you, cutting a molten trench 100 blocks long, then leaves in a streak.
- **Approach and arrival on the wheel.** Two rows under the ring when the Mothership is loaded: where it comes in from
  (ahead, behind, left, right, above) and how (snap, unfold, warp). Also `/orbital approach …` and `/orbital arrival …`.
- **Range out to 1000 blocks** for the Mothership. Past your render distance it aims across Horizon's distant terrain,
  so turn on **LOD Distance** in Video Settings to use it all.
- **Real camera shake on every laser.** The old screen jitter is gone: the game turns the camera itself, so the world,
  your hand and the effects move together, and each jolt lands when the sound does.
- **Quieter from afar.** The ground breaking is heard from the impact, not in your ears wherever you are.
- **Needs the newer Orbital Laser build of Horizon** (camera shake and the longer raycast are new in its mod API).

## 0.4.0

- **Meteor Storm**, the fourth laser, on the wheel and `/orbital meteor`. It does the most terrain damage of them all.
- **The storm:** 72 meteors, from tiny to big, enter from high in the atmosphere along real curved paths, burning, with
  trails of fire and smoke that hang in the sky. They land scattered and in clusters across 120 blocks round the target,
  each with a flash, a ground shockwave and a dust skirt, and each blows out a real round crater with a meteorite at the
  bottom, a lip of rubble and fires.
- **The extinction impact:** after the storm, one the size of a hill comes in on the target. A white-out, then a
  fireball that tears open in a different shape every time and throws glowing ejecta out every way. Everything above the
  ground goes out to 100 blocks, a crater about 125 blocks across is blown out with a raised rim, a shaft to bedrock and
  pools of lava on its floor, the land is charred out to 135, real blocks land as far as 250 blocks away and ash comes
  down over everything.
- **Its own sounds**, made to sound like real footage: whooshes as each meteor comes in, hits sized to the meteor,
  heard later and muffled the further away they land (sound travels at its real speed), and a deep blast for the big
  one followed by rumbling debris.
- **Faster.** Strikes spread their block changes over the ticks (up to 20,000 blocks a tick) instead of all at once, the
  big stages are worked out only when they're due, the post pass is warmed up when the mod loads (no hitch on the first
  strike), and the Black Hole's shader costs less to draw.

## 0.3.0

- **Black Hole**, the third laser, on the wheel and `/orbital blackhole`. The sky goes dark and starry and the picture
  is sucked in towards one point, then a black hole snaps open over the target. Its light bending is traced for real,
  so the land and sky behind it warp round it, and its accretion disk shows its far side over the top and under the
  bottom. A jet out of both poles bores to bedrock.
- **Terrain ripped into orbit.** 160 blocks and chunks are torn out of the ground round the crater (the real ones are
  removed as they go) and tumble up round the hole: most stretch, glow red-hot and are swallowed at the horizon, some
  are slingshotted away, and real blocks spat out of the disk come down as rubble across the land.
- **What it leaves:** the land dragged into spiral arms of sculk and black concrete, streams of rock reaching up
  towards where it hung, a crater lined with obsidian and crying obsidian, and a ring of rock left hanging where the
  disk was when it evaporated in a blinding flash.
- **Its own sounds**, synthesized like the others: an inhale that cuts dead, a vast low blast, the hole's drone, the
  evaporation.

## 0.2.0

Orbital Laser is now a mod that runs inside the game, on a Horizon fork that adds the mod capabilities it needed. 0.1
was a shader pack, a sound pack and a Python script driving the game from outside.

- **A real mod.** The Orbital Laser Designator and the Orbital Remote are real items with their own textures. Their
  right-clicks belong to the mod (no spyglass zoom), and the strike, the crater and the sounds all run in the game, with
  no script and no command spam.
- **The laser wheel**, a screen the mod draws itself, on the remote or **R**. The key is listed in **Options → Controls →
  Key Binds** under *Orbital Laser*, where you can rebind it.
- **Two lasers:** Plasma, now with a 3D fireball, a fused crater, fires and rubble; and the new **Godly**.
- **No packs to select.** The effects are the mod's own post-processing pass and the sounds ship inside the mod, so it
  needs no shader pack or resource pack.
- **A status panel** in the top right while you hold either item, and **`/orbital`** commands.

