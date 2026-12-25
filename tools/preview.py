#!/usr/bin/env python3
"""Look at a strike without the game: render its post pass offscreen (tools/preview, over a synthetic scene of sky,
rolling ground and a cloud layer) at the moments and from the views asked for, and put them on one labelled contact
sheet. Seconds a sheet, against a rebuild, a restart and a whole strike in the game.

    tools/preview.py downfall 14.5 30 31 45            # those moments, from the default views
    tools/preview.py downfall 28 30 --views far,under  # from those views
    tools/preview.py mothership 12 --bench             # and how long the pass takes on the GPU (median of 9)
    tools/preview.py downfall 30 --set mode=2 colour=1 # any of the preview's keys (see tools/preview/src/main.rs)
    tools/preview.py payload 18 --quality both --bench # QUALITY FULL and FAST side by side (the payload's half-size
                                                       # stage; --whole: FAST as a game without the stages draws it)
    tools/preview.py rod 7.05 --set rdif=0             # the Rod's other impact frames (rod.wgsl's RD_IF_STYLE: 0 the
                                                       # black flash, 1 Kanada, 2 cinematic)

The sheet is dist/preview/<laser>.jpg (each frame beside it as NN.png). The scene is not the game's: what the pass
reads from the world (its depth, the clouds, the time of day) is like it, not the same. The look and the timing are the
real pass's, built from the shaders exactly as the mod builds it.
"""
import argparse
import os
import re
import pathlib
import subprocess
import sys

from PIL import Image, ImageDraw

ROOT = pathlib.Path(__file__).resolve().parent.parent
SHADERS = ROOT / "mod" / "shaders"
LASERS = ["plasma", "godly", "blackhole", "meteor", "mothership", "downfall", "planetkiller", "crystalbloom", "sinkhole", "payload", "nuke", "rod", "supercell", "hurricane", "tsunami", "fold", "supervolcano", "skybreak", "carpetbomb", "worldeater", "convergence", "earthquake", "sixstars", "colossi", "unloading", "naughtylist"]
# the shader's laser number where it is not the list's place (lasers.rs's index)
INDEX = {"supercell": 12, "hurricane": 13, "fold": 14, "supervolcano": 15, "tsunami": 16, "skybreak": 17, "carpetbomb": 18, "worldeater": 19, "convergence": 20, "earthquake": 21, "sixstars": 22, "colossi": 23, "unloading": 24, "naughtylist": 26}
# the shader's file where it is not the laser's name
SHADER = {"supervolcano": "volcano"}
# Where the eye is (the target is at 0.5 65 0.5, the player 60 blocks south of it, so the ships lie away north)
VIEWS = {
    "player": "cx=0 cy=70 cz=60 yaw=-90 pitch=28",
    "mid": "cx=0 cy=95 cz=420 yaw=-90 pitch=16 mx=0 mz=420",
    "nexus": "cx=0 cy=290 cz=170 lx=0.5 ly=365 lz=0.5 mx=0 mz=420",
    "up": "cx=0 cy=70 cz=60 yaw=-90 pitch=70",
    "far": "cx=0 cy=110 cz=900 yaw=-90 pitch=6 mx=0 mz=60",
    "side": "cx=1700 cy=200 cz=-250 yaw=180 pitch=6 mx=0 mz=60",
    "under": "cx=0 cy=72 cz=-250 yaw=-90 pitch=80 mx=0 mz=60",
    "aerial": "cx=0 cy=900 cz=1100 yaw=-90 pitch=-32 mx=0 mz=60",
    # the planet killer's first tower, a few hundred blocks off it (it stands beyond the target from the player)
    "tower": "cx=180 cy=80 cz=-420 lx=0 ly=170 lz=-1150 mx=0 mz=60",
    # and close under it, its crown and its seams
    "towerclose": "cx=160 cy=110 cz=-560 lx=0 ly=230 lz=-1130 mx=0 mz=60",
    # the crystal bloom: from where the player would watch it (330 blocks off), from far off, close under its spires,
    # from the side, and from above the aftermath
    "cbplayer": "cx=0 cy=80 cz=330 lx=0.5 ly=125 lz=0.5",
    "cbfar": "cx=0 cy=130 cz=950 lx=0.5 ly=150 lz=0.5",
    "spire": "cx=70 cy=74 cz=150 lx=0 ly=150 lz=0 mx=0 mz=330",
    "cbside": "cx=620 cy=110 cz=-120 lx=0.5 ly=140 lz=0.5 mx=0 mz=330",
    "cbaerial": "cx=0 cy=360 cz=380 lx=0.5 ly=60 lz=0.5 mx=0 mz=330",
    # flying over it at a distance, as the clip is filmed, at night
    "cbover": "cx=320 cy=430 cz=560 lx=0.5 ly=90 lz=0.5 mx=0 mz=330 night=1",
    # close on the ground heaving over the fifth of the first shards (4.9 to 6.2 s) and from a little further off
    "cbheave": "cx=30 cy=76 cz=86 lx=17 ly=66 lz=56 mx=0 mz=330",
    # close on one of the pieces as it comes down and lies there (piece 52 of seed 37, down at 27.48 s)
    "cbland": "cx=-31.4 cy=77 cz=192.1 lx=-53.4 ly=63 lz=170.1 mx=0 mz=330",
    "cbheavefar": "cx=60 cy=110 cz=170 lx=17 ly=66 lz=56 mx=0 mz=330",
    # the sinkhole (over flat land, its pit dug into the scene as the collapse reaches it: pit=1): from 300 blocks off,
    # close at the edge, looking down into it from over the rim, from high above, and low over the cracking land
    "shplayer": "cx=0 cy=100 cz=300 lx=0.5 ly=45 lz=0.5 flat=1 pit=1",
    "shedge": "cx=25 cy=72 cz=150 lx=0 ly=45 lz=30 flat=1 pit=1",
    "shdown": "cx=10 cy=150 cz=150 lx=0 ly=-20 lz=0 flat=1 pit=1",
    "shaerial": "cx=0 cy=430 cz=330 lx=0.5 ly=40 lz=0.5 flat=1 pit=1",
    "shground": "cx=50 cy=69 cz=110 lx=0 ly=64 lz=20 flat=1 pit=1",
    "shclose": "cx=-20 cy=95 cz=105 lx=10 ly=55 lz=40 flat=1 pit=1",
    # close on the slabs of the second and third rings as they let go, and over the cracks before
    "shslab": "cx=-28 cy=80 cz=78 lx=0 ly=60 lz=30 flat=1 pit=1",
    # across the pit at a waterfall on its far side (SH_WATER=-1.57 in the environment)
    "shfall": "cx=10 cy=80 cz=60 lx=0 ly=35 lz=-110 flat=1 pit=1",
    "shfallclose": "cx=3 cy=62 cz=-70 lx=0 ly=50 lz=-112 fov=50",
    # the payload (the player 300 blocks south of the target, on flat land): looking at it over the land, up at the
    # sky where the object drifts, from far off, from overhead, and close by the player as the dust arrives
    "plplayer": "cx=0 cy=67 cz=300 lx=0.5 ly=110 lz=0.5 flat=1",
    "plsky": "cx=0 cy=67 cz=300 lx=0 ly=330 lz=40 flat=1",
    "plfar": "cx=150 cy=90 cz=1000 lx=0.5 ly=150 lz=0.5 flat=1",
    "pltop": "cx=0 cy=700 cz=420 lx=0.5 ly=65 lz=0.5 flat=1",
    "plnear": "cx=0 cy=67 cz=300 lx=-30 ly=70 lz=240 flat=1",
    # set up like the reference clip's camera: third person at head height 450 blocks off in a wood, the target a
    # little left of the middle, the horizon a little under it, a 59 degree (vertical) field of view
    "plref": "cx=0 cy=68.5 cz=450 lx=12 ly=94 lz=0.5 flat=1 trees=1 fov=59 reach=450",
    # the same, looking up at the object as it drifts (the clip's 6-9 s)
    # the same on hilly land (hills 28 high round the target, the eye in a hollow 450 off), over the land, low along
    # the ground near the eye as the dust comes over the rise, and from high off to one side over the hills
    "plhill": "cx=0 cy=51.5 cz=450 lx=12 ly=80 lz=0.5 hills=28 trees=1 fov=59 reach=450",
    "plhilllow": "cx=0 cy=51.5 cz=450 lx=-40 ly=50 lz=300 hills=28 trees=1 fov=70 reach=450",
    "plhillside": "cx=520 cy=150 cz=330 lx=0 ly=60 lz=200 hills=28 trees=1 fov=60 reach=450",
    "plrefsky": "cx=0 cy=68.5 cz=450 lx=-60 ly=330 lz=40 flat=1 trees=1 fov=59 reach=450",
    # the same, close on the old high trail as it ages and breaks up (where it showed a ladder of stripes)
    # from high up and off to one side, looking down at the target (the middle of the frame): the column's foot over it
    "plover": "cx=-220 cy=420 cz=260 lx=0.5 ly=65 lz=0.5 flat=1 fov=60",
    # level from the south and from the east, 400 off, the target in the middle: where the column's foot stands
    "plfoot": "cx=0.5 cy=70 cz=400.5 lx=0.5 ly=70 lz=0.5 fov=40 flat=1",
    "plfoote": "cx=400.5 cy=70 cz=0.5 lx=0.5 ly=70 lz=0.5 fov=40 flat=1",
    "pltrail": "cx=0 cy=68.5 cz=450 lx=-150 ly=430 lz=40 flat=1 trees=1 fov=22 reach=450",
    # as the third clip is filmed: across a canyon some 1,600 blocks off, looking up at the trail and the column; close
    # by (230 off) looking up at the object coming in; and the same from 230 looking at the column as it settles
    "pl3far": "cx=0 cy=120 cz=1600 lx=0.5 ly=420 lz=0.5 flat=1 fov=50 reach=1600",
    "pl3close": "cx=0 cy=67 cz=230 lx=60 ly=300 lz=0.5 flat=1 trees=1 fov=70 reach=230",
    "pl3col": "cx=0 cy=67 cz=230 lx=0.5 ly=150 lz=0.5 flat=1 trees=1 fov=70 reach=230",
    # close by the crater (45 off), looking up at the column's foot and over it (with sunel=1 sunaz=200: as the user
    # saw it at dusk)
    "plclose": "cx=0 cy=69 cz=45 lx=0.5 ly=120 lz=0.5 flat=1 fov=75 reach=45",
    # high up, some 250 blocks off, the column large in the frame (as the user saw its lumps lined up in a grid)
    "plhigh": "cx=60 cy=190 cz=240 lx=0.5 ly=150 lz=0.5 flat=1 fov=60 reach=250",
    # the nuke: from 700 blocks off on the ground (the player's), from 1,800 off, 350 off as the shockwave arrives,
    # looking up at the bomb as it falls, from high above, and at dusk from the player's spot (add sunel=2 sunaz=200)
    "nkplayer": "cx=0 cy=67 cz=700 lx=0.5 ly=220 lz=0.5 flat=1 trees=1 fov=70 reach=700",
    "nkfar": "cx=150 cy=100 cz=1800 lx=0.5 ly=280 lz=0.5 flat=1 fov=60 reach=1800",
    "nkclose": "cx=0 cy=67 cz=350 lx=0.5 ly=260 lz=0.5 flat=1 trees=1 fov=80 reach=350",
    "nksky": "cx=0 cy=67 cz=700 lx=-150 ly=700 lz=0 flat=1 trees=1 fov=70 reach=700",
    "nkaerial": "cx=0 cy=1100 cz=1300 lx=0.5 ly=65 lz=0.5 flat=1 fov=60 reach=700",
    # the fireball's foot: low by the ground 260 off; on hills with the target on a slope (from the player's spot and
    # low, 260 off); and on hills with the target 13 over the land round it (a hit on a treetop or a ledge)
    "nklow": "cx=0 cy=67 cz=260 lx=0.5 ly=50 lz=0.5 flat=1 trees=1 fov=75 reach=260",
    "nkhill": "cx=0 cy=110 cz=700 lx=0.5 ly=150 lz=0.5 hills=40 flush=1 trees=1 fov=70 reach=700",
    "nkhilllow": "cx=0 cy=63 cz=260 lx=0.5 ly=50 lz=0.5 hills=40 flush=1 trees=1 fov=75 reach=260",
    "nkdip": "cx=0 cy=140 cz=420 lx=0.5 ly=70 lz=0.5 hills=-40 trees=1 fov=70 reach=700",
    # the rod from god: from 300 blocks off on the ground (the player's), looking up at it tearing down, 600 off, 1,500
    # off, close by (150) as the front arrives, from high above, and on hills
    "rdplayer": "cx=0 cy=67 cz=300 lx=0.5 ly=120 lz=0.5 flat=1 trees=1 fov=70 reach=300",
    "rdsky": "cx=0 cy=67 cz=300 lx=-60 ly=1400 lz=-500 flat=1 trees=1 fov=70 reach=300",
    "rdmid": "cx=0 cy=70 cz=600 lx=0.5 ly=160 lz=0.5 flat=1 trees=1 fov=60 reach=600",
    "rdfar": "cx=120 cy=100 cz=1500 lx=0.5 ly=260 lz=0.5 flat=1 fov=50 reach=1500",
    "rdclose": "cx=0 cy=67 cz=150 lx=0.5 ly=110 lz=0.5 flat=1 trees=1 fov=80 reach=150",
    "rdaerial": "cx=0 cy=700 cz=700 lx=0.5 ly=65 lz=0.5 flat=1 fov=60 reach=300",
    "rdhill": "cx=0 cy=100 cz=500 lx=0.5 ly=110 lz=0.5 hills=30 flush=1 trees=1 fov=70 reach=500",
    # close (150 off) and 400 off at the target, and from 150 off looking straight up the rod's path as it comes down
    "rdnear": "cx=0 cy=67 cz=150 lx=0.5 ly=95 lz=0.5 flat=1 trees=1 fov=75 reach=150 rdpit=1",
    "rd400": "cx=0 cy=67 cz=400 lx=0.5 ly=140 lz=0.5 flat=1 trees=1 fov=70 reach=400 rdpit=1",
    "rdup": "cx=0 cy=67 cz=150 lx=0.5 ly=1200 lz=-60 flat=1 trees=1 fov=80 reach=150 rdpit=1",
    # looking down into the crater from its rim (the hot hole at its bottom)
    "rdfall": "cx=0 cy=67 cz=150 lx=0.5 ly=190 lz=0.5 flat=1 trees=1 fov=75 reach=150 rdpit=1",
    # the rod standing in its crater, from 90 off and over the rim
    "rdstand": "cx=0 cy=105 cz=100 lx=0.5 ly=55 lz=0.5 flat=1 fov=70 reach=95 rdpit=1",
    "rdhole": "cx=0 cy=118 cz=78 lx=0.5 ly=30 lz=0.5 flat=1 fov=70 reach=95 rdpit=1",
    # down in the crater by the rod's foot, the floor heaved round it (with vox=1 and PREVIEW_VOXELS the heave's real
    # blocks: `RD_VOX_OUT=path cargo test --release rod_heaves_the_floor_round_its_foot`), from the floor and over it
    "rdfoot": "cx=8 cy=24 cz=42 lx=0.5 ly=22 lz=0.5 flat=1 fov=70 reach=95 rdpit=1",
    "rdfootup": "cx=0 cy=62 cz=40 lx=0.5 ly=15 lz=0.5 flat=1 fov=70 reach=95 rdpit=1",
    # looking up the plume's column from 300 and 900 off, and from under it close by
    "rddown": "cx=0.5 cy=60 cz=30 lx=0.5 ly=15 lz=0.4 flat=1 fov=70 reach=95 rdpit=1",
    "rdplume": "cx=0 cy=67 cz=300 lx=0.5 ly=230 lz=0.5 flat=1 trees=1 fov=70 reach=300",
    "rdplumefar": "cx=0 cy=90 cz=900 lx=0.5 ly=200 lz=0.5 flat=1 fov=50 reach=900",
    "rdplumeup": "cx=0 cy=67 cz=150 lx=0.5 ly=330 lz=0.5 flat=1 trees=1 fov=80 reach=150 rdpit=1",
    # the supercell (the player 300 blocks south): from the player's spot, from under the cloud by the wall cloud
    # looking up at it, from 900 off, from high above, close by a funnel (the first of seed 37's), and at night
    "scplayer": "cx=0 cy=67 cz=300 lx=0.5 ly=110 lz=0.5 flat=1 trees=1 fov=70 reach=300",
    "scunder": "cx=0 cy=67 cz=90 lx=0.5 ly=120 lz=0.5 flat=1 trees=1 fov=75 reach=90",
    "scfar": "cx=150 cy=90 cz=900 lx=0.5 ly=160 lz=0.5 flat=1 fov=60 reach=900",
    "scaerial": "cx=0 cy=700 cz=600 lx=0.5 ly=65 lz=0.5 flat=1 fov=60 reach=300",
    "scfunnel": "cx=0 cy=68 cz=160 lx=0.5 ly=85 lz=0.5 flat=1 trees=1 fov=60 reach=160",
    "scnight": "cx=0 cy=67 cz=300 lx=0.5 ly=110 lz=0.5 flat=1 trees=1 fov=70 reach=300 night=1",
    # the first funnel of seed 37 (13.9 to 29.4 s, wandering about x 25..48, z -12..41) close (~150 off) and far (~400),
    # over a wood
    "vxclose": "cx=35 cy=72 cz=165 lx=35 ly=75 lz=15 flat=1 trees=1 fov=60 reach=300",
    "vxfar": "cx=35 cy=85 cz=415 lx=35 ly=85 lz=15 flat=1 trees=1 fov=45 reach=300",
    # the hurricane (over a wood, its trees torn up as the front reaches them: hustrip=1): from 300 blocks off on the
    # ground (the player's), from 800, close under the eyewall, in the eye looking up at it, carried round it (where
    # the carry takes the player: 108 out, 50 up), from high above, and on wooded hills
    "huplayer": "cx=0 cy=67 cz=300 lx=0.5 ly=95 lz=0.5 flat=1 trees=1 hustrip=1 fov=75 reach=300",
    "hufar": "cx=0 cy=80 cz=800 lx=0.5 ly=130 lz=0.5 flat=1 trees=1 hustrip=1 fov=65 reach=800",
    "huunder": "cx=10 cy=68 cz=100 lx=-30 ly=105 lz=20 flat=1 trees=1 hustrip=1 fov=80 reach=100",
    "hueye": "cx=0 cy=67 cz=6 lx=0 ly=150 lz=-70 flat=1 trees=1 hustrip=1 fov=85 reach=6",
    "hucarried": "cx=108 cy=115 cz=0 lx=0 ly=95 lz=-70 flat=1 trees=1 hustrip=1 fov=80 reach=108",
    "hutrees": "cx=70 cy=70 cz=60 lx=-60 ly=85 lz=-10 flat=1 trees=1 hustrip=1 fov=80 reach=92",
    # the same, looking up at the eyewall's top from the ground (300 off) and from 800, and from the side, 1,500 off
    "huplayerup": "cx=0 cy=67 cz=300 lx=0.5 ly=190 lz=0.5 flat=1 trees=1 hustrip=1 fov=80 reach=300",
    "hufarup": "cx=0 cy=80 cz=800 lx=0.5 ly=200 lz=0.5 flat=1 trees=1 hustrip=1 fov=65 reach=800",
    "huside": "cx=-1300 cy=260 cz=700 lx=0.5 ly=150 lz=0.5 flat=1 fov=55 reach=300",
    # close on the blocks and trees flying round the eyewall (textured, with the atlas), from 25 and 60 off
    "hutex": "cx=96 cy=76 cz=-6 lx=70 ly=74 lz=-30 flat=1 trees=1 hustrip=1 fov=60 reach=96",
    "hutex2": "cx=118 cy=78 cz=10 lx=60 ly=68 lz=-35 flat=1 trees=1 hustrip=1 fov=55 reach=118",
    "huaerial": "cx=0 cy=900 cz=1100 lx=0.5 ly=65 lz=0.5 flat=1 fov=60 reach=300",
    "huhill": "cx=0 cy=110 cz=320 lx=0.5 ly=100 lz=0.5 hills=30 flush=1 trees=1 hustrip=1 fov=75 reach=320",
    # as the space station saw Florence: from 2,400 up and 1,700 off, looking down across it; and straight down on it
    "huorbit": "cx=0 cy=2400 cz=1700 lx=0.5 ly=65 lz=-150 flat=1 fov=60 reach=300",
    "hutop": "cx=0 cy=1900 cz=1 lx=0.5 ly=65 lz=0.5 flat=1 fov=75 reach=300",
    # in the eye on the ground looking straight up the stadium, and in it 90 up (where the carry takes the player at
    # its height) looking across at the far wall
    "hueyeup": "cx=0 cy=67 cz=4 lx=0 ly=300 lz=-45 flat=1 trees=1 hustrip=1 fov=100 reach=4",
    "hueyemid": "cx=8 cy=155 cz=6 lx=-60 ly=185 lz=-30 flat=1 trees=1 hustrip=1 fov=95 reach=10",
    # close on the cloud: its gathering storms from 250 off on the ground, the deck from 700 up over its bands
    "hucells": "cx=0 cy=67 cz=250 lx=0.5 ly=200 lz=-150 flat=1 trees=1 fov=70 reach=250",
    "hudeck": "cx=600 cy=700 cz=600 lx=300 ly=200 lz=200 flat=1 fov=60 reach=300",
    # looking along the debris field at the eyewall's foot from 180 out and from 110, as a player sees it
    "hufield": "cx=0 cy=68 cz=180 lx=0.5 ly=130 lz=0.5 flat=1 trees=1 hustrip=1 fov=55 reach=180",
    "hufieldnear": "cx=60 cy=70 cz=95 lx=-20 ly=110 lz=0 flat=1 trees=1 hustrip=1 fov=60 reach=110",
    # the supervolcano (over a wood): from the player's spot 500 off, the same looking up, from 1,000 and 2,500 off, from
    # high over the land, off to one side at the umbrella's height, and on wooded hills
    "vcplayer": "cx=0 cy=67 cz=560 lx=0.5 ly=260 lz=0.5 flat=1 trees=1 fov=75 reach=560",
    "vcup": "cx=0 cy=67 cz=560 lx=0.5 ly=1300 lz=0.5 flat=1 trees=1 fov=85 reach=560",
    "vc1100": "cx=0 cy=80 cz=1100 lx=0.5 ly=420 lz=0.5 flat=1 trees=1 fov=70 reach=1100",
    "vcfar": "cx=300 cy=120 cz=2500 lx=0.5 ly=800 lz=0.5 flat=1 fov=60 reach=2500",
    "vcaerial": "cx=0 cy=2600 cz=3600 lx=0.5 ly=300 lz=0.5 flat=1 fov=55 reach=3000",
    "vcside": "cx=-3200 cy=1700 cz=900 lx=0.5 ly=1200 lz=0.5 flat=1 fov=60 reach=3000",
    "vctop": "cx=0 cy=5200 cz=1 lx=0.5 ly=65 lz=0.5 flat=1 fov=75 reach=3000",
    "vchill": "cx=0 cy=110 cz=620 lx=0.5 ly=280 lz=0.5 hills=30 flush=1 trees=1 fov=75 reach=620",
    # the mount: from the player's 500 off, from 900, from above, close under its flank from 340 off, over its top
    "vm500": "cx=0 cy=72 cz=500 lx=0.5 ly=130 lz=0.5 flat=1 trees=1 fov=70 reach=500",
    "vm500h": "cx=0 cy=125 cz=500 lx=0.5 ly=115 lz=0.5 flat=1 trees=1 fov=70 reach=500",
    "vm900": "cx=0 cy=90 cz=900 lx=0.5 ly=150 lz=0.5 flat=1 trees=1 fov=60 reach=900",
    "vmtop": "cx=0 cy=640 cz=520 lx=0.5 ly=90 lz=0.5 flat=1 trees=1 fov=60 reach=500",
    "vmnear": "cx=30 cy=74 cz=350 lx=0.5 ly=150 lz=60 flat=1 trees=1 fov=75 reach=350",
    "vmover": "cx=120 cy=330 cz=260 lx=0 ly=160 lz=0 flat=1 trees=1 fov=70 reach=300",
    "vmhill": "cx=0 cy=110 cz=620 lx=0.5 ly=150 lz=0.5 hills=30 flush=1 trees=1 fov=70 reach=620",
    # low over the land from a little past the ring at the cracks, and looking along the land at the flow coming on
    "vcring": "cx=60 cy=72 cz=380 lx=0 ly=64 lz=280 flat=1 trees=1 fov=70 reach=560",
    "vcflow": "cx=0 cy=67 cz=720 lx=0.5 ly=120 lz=0.5 flat=1 trees=1 fov=70 reach=720",
    # after it has gone over: from where it left the player, looking back at the vent
    "vcash": "cx=0 cy=67 cz=560 lx=0.5 ly=90 lz=0.5 flat=1 trees=1 fov=75 reach=560",
    "vcsun": "cx=0 cy=67 cz=560 lx=175 ly=1000 lz=685 flat=1 trees=1 fov=75 reach=560",
    # round 2's distances: from the nearest the vent goes (1,000), and from 2,000 off where all of it shows, and close in
    # on the column from the air (its volume, its fire)
    "vc1k": "cx=0 cy=67 cz=1000 lx=0.5 ly=330 lz=0.5 flat=1 trees=1 fov=75 reach=1000",
    "vc2k": "cx=0 cy=90 cz=2000 lx=0.5 ly=640 lz=0.5 flat=1 trees=1 fov=62 reach=2000",
    "vcair": "cx=500 cy=520 cz=1050 lx=0.5 ly=330 lz=0.5 flat=1 fov=62 reach=1100",
    "vcup9": "cx=0 cy=67 cz=1000 lx=0.5 ly=1500 lz=0.5 flat=1 trees=1 fov=85 reach=1000",
    # the mount from the nearest the vent goes: level, as a player looks, on a 20-block hill, and in rolling land
    "vc1kl": "cx=0 cy=67 cz=1000 lx=0.5 ly=110 lz=0.5 flat=1 trees=1 fov=70 reach=1000",
    "vc1kh": "cx=0 cy=87 cz=1000 lx=0.5 ly=160 lz=0.5 flat=1 trees=1 fov=70 reach=1000",
    "vc1kr": "cx=0 cy=81 cz=1000 lx=0.5 ly=170 lz=0.5 hills=30 flush=1 trees=1 fov=70 reach=1000",
    # the opening: down on the hole the beam melts from the air close by, and the satellite through a long lens from the
    # player's 1,000 off (it hangs 1,600 beyond the vent, 7,000 up), and as the player sees it looking up the beam
    "vcopen": "cx=25 cy=125 cz=110 lx=0.5 ly=60 lz=0.5 flat=1 fov=55 reach=1000",
    "vcsat": "cx=0 cy=67 cz=1000 lx=-40 ly=7065 lz=-1600 flat=1 fov=12 reach=1000",
    "vcsky": "cx=0 cy=67 cz=1000 lx=-20 ly=3000 lz=-500 flat=1 trees=1 fov=80 reach=1000",
    # flying by the satellite, close (it is drawn its own size here), and through a long lens from the player's spot
    "vcfly": "cx=330 cy=7240 cz=-1080 lx=-10 ly=7000 lz=-1600 mx=0 mz=1000 flat=1 fov=42 reach=1000",
    # the steam off the hole from 450 off
    "vcmid": "cx=0 cy=90 cz=450 lx=0.5 ly=230 lz=0.5 mx=0 mz=1000 flat=1 trees=1 fov=60 reach=1000",
    "vcsteam": "cx=170 cy=240 cz=560 lx=0 ly=230 lz=0 mx=0 mz=1000 flat=1 fov=55 reach=1000",
    # and the whole of it from the player's 1,000 off, level
    "vcplume": "cx=0 cy=67 cz=1000 lx=150 ly=330 lz=0 flat=1 trees=1 fov=55 reach=1000",
    "vcflyb": "cx=-420 cy=6820 cz=-1250 lx=0 ly=7010 lz=-1600 mx=0 mz=1000 flat=1 fov=50 reach=1000",
    # the satellite coming down onto its station and righting itself, seen from the side (its whole way down)
    "vcland": "cx=1300 cy=7700 cz=380 lx=-400 ly=7750 lz=-1050 mx=0 mz=1000 flat=1 fov=50 reach=1000",
    # the tsunami (the player 300 blocks south of the target, the wave coming from the north over a wood): from the
    # player's spot looking at the horizon it rises on, at the target as it hits, up at the face towering overhead,
    # from the side, from high above, and 120 off as it arrives
    "tsplayer": "cx=0 cy=67 cz=300 lx=0.5 ly=95 lz=-300 flat=1 trees=1 fov=70 reach=300",
    "tshorizon": "cx=0 cy=67 cz=300 lx=0.5 ly=110 lz=-900 flat=1 trees=1 fov=70 reach=300",
    "tsup": "cx=0 cy=67 cz=300 lx=0.5 ly=190 lz=100 flat=1 trees=1 fov=80 reach=300",
    "tsside": "cx=1400 cy=140 cz=-200 lx=0.5 ly=90 lz=-200 flat=1 trees=1 fov=60 reach=300",
    "tsaerial": "cx=0 cy=500 cz=900 lx=0.5 ly=65 lz=-100 flat=1 trees=1 fov=60 reach=300",
    "tsnear": "cx=0 cy=67 cz=300 lx=0.5 ly=95 lz=120 flat=1 trees=1 fov=80 reach=300",
    "tsunder": "cx=0 cy=67 cz=300 lx=0.5 ly=62 lz=-300 flat=1 trees=1 fov=75 reach=300",
    "tsunderup": "cx=0 cy=67 cz=300 lx=40 ly=200 lz=100 flat=1 trees=1 fov=80 reach=300",
    "tsfar": "cx=0 cy=75 cz=1100 lx=0.5 ly=110 lz=-300 flat=1 trees=1 fov=60 reach=1100",
    # on hills, as the clip is filmed; riding the falling water (from 40 over the land, and a few over it), looking back
    # the way it goes
    "tshill": "cx=0 cy=74 cz=300 lx=0.5 ly=100 lz=-300 hills=30 trees=1 fov=70 reach=300",
    "tsride": "cx=0 cy=104 cz=250 lx=0.5 ly=88 lz=-300 flat=1 trees=1 fov=70 reach=300",
    "tsdeb": "cx=0 cy=67 cz=300 lx=0.5 ly=80 lz=-300 flat=1 fov=70 reach=300",
    "tsridelow": "cx=0 cy=72 cz=220 lx=0.5 ly=66 lz=-300 hills=20 trees=1 fov=70 reach=300",
    # (the hill shot of the clips: high on a hill, level, the wave coming at the lens; across a valley; down on the drain)
    "tspeak": "cx=0 cy=160 cz=300 lx=0.5 ly=172 lz=-300 hills=30 trees=1 fov=70 reach=300",
    "tsvalley": "cx=330 cy=118 cz=120 lx=-120 ly=66 lz=-140 hills=30 trees=1 fov=70 reach=300",
    "tsfoot": "cx=40 cy=84 cz=40 lx=-40 ly=64 lz=-300 hills=30 trees=1 fov=70 reach=300",
    "tstop": "cx=30 cy=480 cz=240 lx=0.5 ly=65 lz=-80 hills=30 trees=1 fov=62 reach=300",
    "tsdrain": "cx=0 cy=125 cz=300 lx=0.5 ly=62 lz=-100 hills=30 trees=1 fov=70 reach=300",
    "tsdrainlow": "cx=0 cy=69 cz=300 lx=0.5 ly=60 lz=120 hills=30 trees=1 fov=70 reach=300",
    # the fold (over flat land; its pass is mostly the view, so most of these are the player's: 60 off, looking at the
    # target; then looking up at the sky, and from the aerial view and a closer one of the mandala crater, built from
    # the plan's own blocks (fl_dump_land: vox=1))
    "flplayer": "cx=0 cy=67 cz=70 lx=0.5 ly=72 lz=0.5 flat=1 trees=1 fov=75 reach=70",
    "flsky": "cx=0 cy=67 cz=70 lx=0.5 ly=140 lz=-40 flat=1 fov=80 reach=70",
    "fllow": "cx=0 cy=66 cz=70 lx=0 ly=68 lz=-60 flat=1 trees=1 fov=90 reach=70",
    "flfar": "cx=0 cy=75 cz=300 lx=0.5 ly=80 lz=0.5 flat=1 trees=1 fov=70 reach=300",
    "flaerial": "cx=0 cy=260 cz=150 lx=0.5 ly=60 lz=0.5 flat=1 vox=2 fov=60 reach=70",
    "fltop": "cx=0.5 cy=330 cz=1 lx=0.5 ly=60 lz=0.5 flat=1 vox=2 fov=60 reach=70",
    "flhill": "cx=0 cy=75 cz=130 lx=0.5 ly=70 lz=0.5 hills=22 trees=1 fov=75 reach=130",
    "flhigh": "cx=60 cy=140 cz=220 lx=0.5 ly=60 lz=0.5 hills=18 trees=1 fov=70 reach=220",
    # the droplet from 170 off, as a player sees it, close up on it (a long lens) and whole with its wake and the dust
    "flzoom": "cx=0 cy=72 cz=170 lx=0.5 ly=95 lz=0.5 hills=8 trees=1 fov=16 reach=170",
    "flsee": "cx=0 cy=72 cz=170 lx=0.5 ly=120 lz=0.5 hills=8 trees=1 fov=70 reach=170",
    "flup": "cx=0 cy=72 cz=170 lx=0.5 ly=420 lz=0.5 hills=8 fov=70 reach=170",
    # the brake and the stream going past it, and the whole fall as it looks to someone 170 off who has looked up
    "flbrake": "cx=0 cy=72 cz=170 lx=0.5 ly=165 lz=0.5 hills=8 trees=1 fov=38 reach=170",
    "flhalf": "cx=0 cy=72 cz=170 lx=0.5 ly=1000 lz=0.5 hills=8 fov=75 reach=170",
    "flrim": "cx=0 cy=75 cz=110 lx=0.5 ly=60 lz=0.5 flat=1 vox=2 fov=75 reach=110",
    # the scar whole (fl_dump_land): from straight over it, from high off to one side, from its rim, and down on its floor
    "fdtop": "cx=0.5 cy=620 cz=1 lx=0.5 ly=60 lz=0.5 flat=1 vox=2 fov=60 reach=70",
    "fdhigh": "cx=0 cy=300 cz=420 lx=0.5 ly=30 lz=20 flat=1 vox=2 fov=55 reach=70",
    "fdrim": "cx=40 cy=95 cz=205 lx=0.5 ly=35 lz=0 flat=1 vox=2 fov=75 reach=110",
    "fdfloor": "cx=70 cy=62 cz=110 lx=-20 ly=10 lz=0 flat=1 vox=2 fov=75 reach=110",
    # the sky breaks: from the player's place (300 blocks south) looking up at it, straight up, from 1,000 blocks off,
    # from high off to one side, across the land at the panes come down, and close on one of them lying there (seed 37's
    # pane 2; `--set vox=1` with SB_VOX for the blocks they leave)
    "sbplayer": "cx=0 cy=67 cz=300 lx=0.5 ly=330 lz=0.5 flat=1 trees=1 fov=75 reach=300",
    "sbup": "cx=0 cy=67 cz=300 lx=0.5 ly=640 lz=60 flat=1 fov=85 reach=300",
    # the player looking at the target as they fire, the sky a band over the land
    "sbfwd": "cx=0 cy=67 cz=300 lx=0.5 ly=110 lz=0.5 flat=1 trees=1 fov=75 reach=300",
    "sbfar": "cx=0 cy=100 cz=1000 lx=0.5 ly=230 lz=0.5 flat=1 trees=1 fov=60 reach=1000",
    "sbaerial": "cx=-380 cy=360 cz=520 lx=0.5 ly=40 lz=0.5 flat=1 fov=65 reach=300",
    "sbland": "cx=0 cy=72 cz=300 lx=0.5 ly=90 lz=0.5 flat=1 fov=70 reach=300",
    "sbclose": "cx=0 cy=72 cz=300 lx=0.5 ly=70 lz=0.5 flat=1 fov=50 reach=300",
    # the first pane (seed 37's, from the cell over -49 -218) as it sags, falls and lands; and the middle's fragments
    "sbpane": "cx=0 cy=67 cz=300 lx=-49 ly=430 lz=-225 flat=1 fov=50 reach=300",
    "sbmid": "cx=0 cy=67 cz=300 lx=0.5 ly=420 lz=0.5 flat=1 fov=40 reach=300",
    # the same pane close, from the land 230 off to one side of where it comes down
    "sbfall": "cx=150 cy=70 cz=-60 lx=-46 ly=330 lz=-205 flat=1 trees=1 fov=65 reach=300",
    "sbside": "cx=900 cy=150 cz=300 lx=0 ly=120 lz=100 flat=1 fov=60 reach=300",
    # straight up into the hole from right under it (the eye through the middle)
    "sbabove": "cx=0 cy=900 cz=520 lx=0.5 ly=65 lz=0.5 flat=1 trees=1 fov=70 reach=300",
    "sbabovelow": "cx=0 cy=640 cz=420 lx=0.5 ly=300 lz=0.5 flat=1 trees=1 fov=75 reach=300",
    "sbhole": "cx=0 cy=67 cz=300 lx=0.5 ly=625 lz=0.5 flat=1 fov=17 reach=300",
    # round 4's hand: close on the fist under the glass, and on the hand coming down on the target (from the player
    # 300 off, from the side, from above), and its print from over it and beside it (with vox=2: its real blocks)
    # round 4's remodelled hand: the punch from off to the side, level with it, and close under it; the slam from the
    # land near where it comes down, and from further off level with it
    "hdpside": "cx=520 cy=430 cz=60 lx=0.5 ly=470 lz=0.5 flat=1 fov=60 reach=300",
    "hdpunder": "cx=60 cy=260 cz=180 lx=0.5 ly=520 lz=0.5 flat=1 fov=50 reach=300",
    # the hole and the arm in it: from straight under it, and side on at the sky's height (the glass edge on)
    "hdholeup": "cx=170 cy=190 cz=230 lx=0.5 ly=560 lz=0.5 flat=1 fov=40 reach=300",
    "hdskyside": "cx=620 cy=560 cz=260 lx=0.5 ly=500 lz=0.5 flat=1 fov=62 reach=300",
    "hdlabfist": "cx=0 cy=250 cz=330 lx=0.5 ly=245 lz=0.5 flat=1 fov=40 reach=300",
    "hdlab": "cx=0 cy=240 cz=470 lx=0.5 ly=195 lz=0.5 flat=1 fov=62 reach=300",
    "hdopt": "cx=0 cy=235 cz=520 lx=0.5 ly=235 lz=0.5 flat=1 fov=38 reach=300",
    "hdoptz": "cx=0 cy=240 cz=520 lx=0.5 ly=240 lz=0.5 flat=1 fov=25 reach=300",
    "hdform": "cx=0 cy=262 cz=520 lx=0.5 ly=262 lz=0.5 flat=1 fov=29 reach=300",
    "hdfistz": "cx=0 cy=262 cz=520 lx=0.5 ly=262 lz=0.5 flat=1 fov=13 reach=300",
    "hdoptfar": "cx=0 cy=67 cz=620 lx=0.5 ly=300 lz=0.5 flat=1 trees=1 fov=75 reach=300",
    "hdpclose": "cx=150 cy=380 cz=170 lx=0.5 ly=500 lz=0.5 flat=1 fov=45 reach=300",
    "hdslam": "cx=-155 cy=90 cz=189 lx=0 ly=200 lz=0 flat=1 trees=1 fov=78 reach=300",
    "hdslamclose": "cx=-90 cy=95 cz=94 lx=0 ly=75 lz=0 flat=1 trees=1 fov=55 reach=300",
    "hdslamfar": "cx=-465 cy=150 cz=379 lx=-25 ly=290 lz=9 flat=1 trees=1 fov=62 reach=300",
    # its crater (on the target; with vox=2 its real blocks): from over the target's side, from its rim, from above
    "hdcrater": "cx=-80 cy=150 cz=77 lx=5 ly=35 lz=-3 flat=1 vox=2 fov=62 reach=300",
    "hdcraterrim": "cx=105 cy=95 cz=-61 lx=0 ly=38 lz=0 flat=1 vox=2 fov=72 reach=300",
    "hdcraterfloor": "cx=-45 cy=95 cz=34 lx=3 ly=30 lz=-3 flat=1 vox=2 fov=62 reach=300",
    # (the same on a hill (hills=40), and by a lake over lava (with `--set sbland=1`))
    "hdcraterhill": "cx=-85 cy=175 cz=79 lx=3 ly=45 lz=-3 hills=40 vox=2 fov=62 reach=300",
    "hdcraterlake": "cx=-125 cy=190 cz=119 lx=25 ly=35 lz=-16 flat=1 vox=2 fov=66 reach=300",
    "hdcratertop": "cx=0 cy=330 cz=1 lx=0 ly=40 lz=0 flat=1 vox=2 fov=42 reach=300",
    "hdwrist": "cx=0 cy=67 cz=300 lx=0.5 ly=545 lz=0.5 flat=1 fov=4 reach=300",
    "hdfist": "cx=0 cy=67 cz=300 lx=0.5 ly=545 lz=0.5 flat=1 fov=12 reach=300",
    "hdland": "cx=-85 cy=67 cz=349 lx=-25 ly=150 lz=19 flat=1 trees=1 fov=75 reach=300",
    "hdside": "cx=115 cy=80 cz=169 lx=-15 ly=110 lz=14 flat=1 trees=1 fov=75 reach=300",
    # (the punch from where the player stands, looking closer; and from beside it under the sky)
    "hdpzoom": "cx=0 cy=67 cz=300 lx=0.5 ly=455 lz=0.5 flat=1 trees=1 fov=40 reach=300",
    "hdpside": "cx=430 cy=400 cz=80 lx=0.5 ly=450 lz=0.5 flat=1 fov=50 reach=300",
    "hdtop": "cx=-5 cy=210 cz=39 lx=-1 ly=60 lz=11 flat=1 vox=2 fov=65 reach=300",
    "hdprint": "cx=-55 cy=190 cz=149 lx=-1 ly=56 lz=11 flat=1 vox=2 fov=70 reach=300",
    "hdprintlow": "cx=-45 cy=80 cz=89 lx=5 ly=58 lz=7 flat=1 vox=2 fov=75 reach=300",
    "sbholeup": "cx=40 cy=70 cz=60 lx=0.5 ly=625 lz=0.5 flat=1 fov=26 reach=300",
    "sbhit": "cx=150 cy=125 cz=-30 lx=-43 ly=70 lz=-192 flat=1 trees=1 fov=62 reach=300",
    "sbhitfar": "cx=0 cy=69 cz=300 lx=-43 ly=110 lz=-192 flat=1 trees=1 fov=45 reach=300",
    "sbeye": "cx=40 cy=70 cz=60 lx=0.5 ly=625 lz=0.5 flat=1 fov=70 reach=300",
    # the eye, close, from where the player fired (sbhole) and from a second place 240 west of it (sbeyeb: the ball rolls
    # to follow them, the lids, the cornea and the socket seen from another side), and that place's own view up
    "sbeyeb": "cx=-240 cy=67 cz=110 lx=0.5 ly=600 lz=0.5 flat=1 fov=20 reach=300",
    "sbplayerb": "cx=-240 cy=67 cz=110 lx=0.5 ly=420 lz=0.5 flat=1 trees=1 fov=75 reach=300",
    # and a third place 200 east (clear of the panes' dust as it blinks)
    "sbeyec": "cx=200 cy=67 cz=180 lx=0.5 ly=600 lz=0.5 flat=1 fov=20 reach=300",
    # and close on the eye from where they fired (its ball's middle, with the preview's player 300 south)
    "sbeyez": "cx=0 cy=67 cz=300 lx=0.5 ly=640 lz=-50 flat=1 fov=9 reach=300",
    # close on seed 37's first pane lying where it landed (its foot at -43 65 -192), and from above it
    "sblie": "cx=-137 cy=88 cz=-98 lx=-43 ly=70 lz=-192 flat=1 fov=60 reach=300",
    "sblietop": "cx=-43 cy=260 cz=-68 lx=-43 ly=65 lz=-192 flat=1 fov=60 reach=300",
    # the opening (strike/sb_lift.rs): close by the target (48 off) as the land cracks and tears free; from the side,
    # nearer; from the player's place (300 off) looking up after it; from under it; up at the sky over the target from
    # the player's place (where it goes in, the rings, the star crack, the hand); and from 1,000 off
    "lfnear": "cx=0 cy=69 cz=48 lx=0.5 ly=76 lz=0.5 flat=1 fov=70",
    "lfside": "cx=40 cy=71 cz=22 lx=0.5 ly=73 lz=0.5 flat=1 fov=60",
    "lfplayer": "cx=0 cy=67 cz=300 lx=0.5 ly=240 lz=0.5 flat=1 trees=1 fov=80",
    "lfunder": "cx=16 cy=66 cz=20 lx=0.5 ly=420 lz=0.5 flat=1 fov=85",
    "lfsky": "cx=0 cy=67 cz=300 lx=0.5 ly=560 lz=0.5 flat=1 fov=42",
    "lffar": "cx=0 cy=100 cz=1000 lx=0.5 ly=290 lz=0.5 flat=1 trees=1 fov=60",
    # the land they leave, as real blocks (strike/sb_lodge.rs's voxels): beside the first pane, from above all of them,
    # and from the player's place
    "sbruin": "cx=-122 cy=80 cz=-118 lx=-43 ly=68 lz=-192 flat=1 vox=2 fov=70 reach=300",
    "sbruinair": "cx=-60 cy=330 cz=380 lx=20 ly=60 lz=-10 flat=1 vox=2 fov=60 reach=300",
    "sbruinme": "cx=0 cy=69 cz=300 lx=0.5 ly=72 lz=0.5 flat=1 vox=2 fov=70 reach=300",
    "sbruinend": "cx=43 cy=78 cz=-233 lx=-52 ly=72 lz=-188 flat=1 vox=2 fov=70 reach=300",
    "sbruinside": "cx=-72 cy=76 cz=-113 lx=-47 ly=70 lz=-198 flat=1 vox=2 fov=75 reach=300",
    # the carpet bomb (the player 120 blocks south of the target; with seed 37 the line runs away north-west from it,
    # to -124 -199): from where they stand looking up the line, from the side of it, from high over it, and from far off
    # behind the player
    "cpplayer": "cx=0 cy=80 cz=120 lx=0.5 ly=88 lz=-60 flat=1 trees=1 fov=75 reach=120",
    "cpside": "cx=130 cy=90 cz=-220 lx=-62 ly=80 lz=-100 flat=1 trees=1 fov=65 reach=120",
    "cpaerial": "cx=170 cy=280 cz=-300 lx=-62 ly=62 lz=-100 flat=1 trees=1 fov=60 reach=120",
    # close by the craters at the near end of the line, after the blasts: the fires, embers and glowing floors
    "cpfire": "cx=17 cy=74 cz=-109 lx=-42 ly=66 lz=-71 flat=1 fov=60 reach=120",
    # the last blast from the side, square on to it (the target at 0.5 65 0.5; the Payload's from the same place), and
    # the sky over the bomber's pass from where the player stands, close in (seed 37)
    "fside": "cx=250 cy=90 cz=-60 lx=0 ly=85 lz=0 flat=1 trees=1 fov=65 reach=120",
    "cpsky": "cx=0 cy=80 cz=120 lx=-150 ly=697 lz=-240 flat=1 trees=1 fov=22 reach=120",
    # the sky from where the player stands: wide, looking towards the target (the bomber coming in, the drop), and away
    # from it (the bomber going) (seed 37)
    "cpskyf": "cx=0 cy=80 cz=120 lx=-200 ly=420 lz=-300 flat=1 trees=1 fov=100 reach=120",
    "cpskyb": "cx=0 cy=80 cz=120 lx=320 ly=420 lz=630 flat=1 trees=1 fov=100 reach=120",
    "cpfar": "cx=60 cy=95 cz=700 lx=0.5 ly=110 lz=-100 flat=1 trees=1 fov=55 reach=120",
    # the world eater (the player 300 blocks south of the target; with seed 37 its line runs east: the wormsign from
    # W0 at -420 0, the breach on the target, the bite at D 260 0, the arch's top 250 up at 130 0): from where they stand,
    # from 1000 off, from beyond D along the line, from high over it, into the mouth at the bellow, and by the bite
    "weplayer": "cx=0 cy=105 cz=300 lx=-40 ly=135 lz=0.5 flat=1 trees=1 fov=80",
    "wefar": "cx=0 cy=160 cz=1000 lx=-40 ly=130 lz=0.5 flat=1 trees=1 fov=50",
    "weside": "cx=620 cy=130 cz=160 lx=60 ly=140 lz=0.5 flat=1 trees=1 fov=65",
    "weaerial": "cx=200 cy=950 cz=850 lx=200 ly=65 lz=100 flat=1 trees=1 fov=60",
    # (the three-arch test chain, `--set weplan=3`: from where the player stands, turned to its middle)
    "we3player": "cx=0 cy=105 cz=300 lx=260 ly=135 lz=150 flat=1 trees=1 fov=80",
    "wemouth": "cx=260 cy=318 cz=30 lx=130 ly=312 lz=0.5 flat=1 trees=1 fov=60",
    "webite": "cx=340 cy=85 cz=130 lx=255 ly=95 lz=0.5 flat=1 trees=1 fov=70",
    # (close by the breach, side-on; the wormsign's way from beside it; inside the body at the arch's
    # top (the caught view's throat); standing on the bite, looking up at the mouth coming down (the jaws closing))
    "wefnear": "cx=-30 cy=82 cz=170 lx=0 ly=95 lz=0.5 flat=1 trees=1 fov=70",
    "wefsign": "cx=-150 cy=95 cz=180 lx=-230 ly=70 lz=0.5 flat=1 trees=1 fov=70",
    "wefthroat": "cx=120 cy=312 cz=0.5 lx=60 ly=300 lz=6 flat=1 trees=1 fov=75",
    "wefclose": "cx=260.5 cy=67 cz=0.5 lx=240 ly=200 lz=4 flat=1 trees=1 fov=75",
    # (over the wormsign's way and the target, close: the mound, the dome and its cracks)
    "wefdome": "cx=-90 cy=150 cz=110 lx=-20 ly=65 lz=0.5 flat=1 trees=1 fov=65",
    # (from where the player stands and from 1000 off, over hills, the target's ground flush with them)
    # (as far from the breach as from the bite, 330 each, both in view: which is bigger)
    "wefboth": "cx=130 cy=95 cz=330 lx=130 ly=105 lz=0.5 flat=1 trees=1 fov=80",
    # (the first approach over the trees, 250 and 600 off its track: the bursts and the glow)
    "wefsign250": "cx=-180 cy=100 cz=250 lx=-160 ly=72 lz=0.5 flat=1 trees=1 fov=70",
    "wefopen250": "cx=-180 cy=100 cz=250 lx=-160 ly=72 lz=0.5 flat=1 fov=70",
    "wefside70": "cx=-170 cy=67 cz=70 lx=-170 ly=72 lz=0.5 flat=1 fov=75",
    "weftrees": "cx=-170 cy=68 cz=110 lx=-170 ly=76 lz=0.5 flat=1 trees=1 fov=75",
    "wefslab": "cx=90 cy=95 cz=70 lx=0 ly=150 lz=0 flat=1 trees=1 fov=75",
    "wefsign600": "cx=-180 cy=150 cz=600 lx=-160 ly=72 lz=0.5 flat=1 trees=1 fov=55",
    # (20 blocks from the breach, looking down at its ground: the cracks)
    "wefcrack20": "cx=14 cy=78 cz=14 lx=-2 ly=65 lz=-2 flat=1 trees=1 fov=75",
    "wefhills": "cx=0 cy=125 cz=300 lx=-40 ly=135 lz=0.5 hills=40 flush=1 trees=1 fov=80",
    "wefhfar": "cx=0 cy=190 cz=1000 lx=-40 ly=130 lz=0.5 hills=40 flush=1 trees=1 fov=50",
    # the world eater's body, close: a plate from 30 off, the snout shut as it climbs, the head from
    # below at the bellow, the open jaws face on, the arch's top from under it (its bend's inside) and over it (outside),
    # the tail out of the breach, and down the throat from inside
    "webplate": "cx=4 cy=196 cz=70 lx=17 ly=190 lz=0.5 flat=1 trees=1 fov=60",
    "websnout": "cx=90 cy=215 cz=110 lx=5 ly=200 lz=0.5 flat=1 trees=1 fov=55",
    "webunder": "cx=160 cy=215 cz=70 lx=130 ly=312 lz=0.5 flat=1 trees=1 fov=70",
    "webjaw": "cx=330 cy=330 cz=40 lx=150 ly=312 lz=0.5 flat=1 trees=1 fov=55",
    "webin": "cx=130 cy=190 cz=60 lx=130 ly=290 lz=0.5 flat=1 trees=1 fov=70",
    "webout": "cx=150 cy=430 cz=90 lx=130 ly=320 lz=0.5 flat=1 trees=1 fov=60",
    "webtail": "cx=70 cy=120 cz=140 lx=0 ly=115 lz=0.5 flat=1 trees=1 fov=60",
    "webthroat": "cx=130 cy=314 cz=0.5 lx=230 ly=300 lz=0.5 flat=1 trees=1 fov=75",
    # (round 3: in the head at the bellow, looking out of the mouth as the jaws open and close; just outside it as they
    # close over the eye)
    "webinside": "cx=98 cy=307 cz=0.5 lx=150 ly=317 lz=0.5 flat=1 trees=1 fov=80",
    "webover": "cx=152 cy=317 cz=6 lx=100 ly=309 lz=0.5 flat=1 trees=1 fov=80",
    # (round 4: the spit, plan 3 with a spit at 26.4 s: in the head as it comes up out of arch 2's breach, looking up out
    # of the mouth, and from just over the hole)
    "webdeep": "cx=48 cy=257.5 cz=0.5 lx=80 ly=295 lz=0.5 flat=1 trees=1 fov=80",
    "webback": "cx=48 cy=257.5 cz=0.5 lx=25.6 ly=212.6 lz=0.5 flat=1 trees=1 fov=80",
    "webrun": "cx=221 cy=-15 cz=85 lx=285 ly=-15 lz=162 flat=1 trees=1 fov=80",
    "webspit": "cx=646 cy=88 cz=300.5 lx=646 ly=300 lz=301 flat=1 trees=1 fov=80",
    "webspitup": "cx=690 cy=190 cz=330 lx=646 ly=130 lz=300 flat=1 trees=1 fov=70",
    # (the carry, plan 3, caught at arch 0's bite: on WePath::point's centreline looking along it, down the dive (about
    # 12.3 s), the turn (14.2), the run (15.5), the rise (16.8) and up arch 1 (17.9); give the data Caught words)
    "webcarry1": "cx=147.9 cy=85.9 cz=0.25 lx=157.7 ly=36.9 lz=0.3 flat=1 trees=1 fov=80",
    "webcarry2": "cx=161.7 cy=6.4 cz=14.3 lx=183.7 ly=-30 lz=40.5 flat=1 trees=1 fov=80",
    "webcarry3": "cx=212.1 cy=-15 cz=74.5 lx=244.2 ly=-15 lz=112.8 flat=1 trees=1 fov=80",
    "webcarry4": "cx=265.7 cy=-9 cz=138.6 lx=294.9 ly=11.7 lz=173.5 flat=1 trees=1 fov=80",
    "webcarry5": "cx=291.1 cy=59.6 cz=169 lx=291.2 ly=109.6 lz=169.1 flat=1 trees=1 fov=80",
    # the six stars (the player 300 blocks south of the target): from where they stand, looking at the sky over the
    # target (the stars at the top right); looking up at where it hangs; from far off; from high over the crater
    "ssplayer": "cx=0 cy=67 cz=300 lx=0.5 ly=150 lz=0.5 flat=1 trees=1 fov=70 reach=300",
    "sslow": "cx=0 cy=67 cz=300 lx=0.5 ly=75 lz=0.5 flat=1 trees=1 fov=70 reach=300",
    "ssup": "cx=0 cy=67 cz=300 lx=0.5 ly=420 lz=-140 flat=1 trees=1 fov=70 reach=300",
    "ssfar": "cx=150 cy=100 cz=1000 lx=0.5 ly=150 lz=0.5 flat=1 trees=1 fov=50 reach=300",
    # (towards the sunset's sun, seed 37: 40-odd degrees left of the target as the player looks)
    "sssun": "cx=0 cy=67 cz=300 lx=-330 ly=110 lz=-60 flat=1 trees=1 fov=70 reach=300",
    "ssover": "cx=0 cy=300 cz=230 lx=0.5 ly=60 lz=-30 flat=1 trees=1 fov=60 reach=300",
    "ssaerial": "cx=0 cy=520 cz=420 lx=0.5 ly=60 lz=0.5 flat=1 trees=1 fov=60 reach=300",
    # the convergence (the player 300 blocks south of the target): from where they stand, looking up at the meeting
    # point; close in, looking up the columns at the rift; from 1,000 blocks off; from high over it
    "cvplayer": "cx=0 cy=67 cz=300 lx=0.5 ly=110 lz=0.5 flat=1 trees=1 fov=70 reach=300",
    "cvup": "cx=0 cy=67 cz=150 lx=0.5 ly=300 lz=-40 flat=1 trees=1 fov=80 reach=150",
    "cvfar": "cx=120 cy=100 cz=1000 lx=0.5 ly=150 lz=0.5 flat=1 fov=50 reach=1000",
    "cvaerial": "cx=0 cy=420 cz=420 lx=0.5 ly=65 lz=0.5 flat=1 trees=1 fov=60 reach=300",
    # (the sky side up close: under the rift from 60 out looking up at it, from 120 looking up the columns, level with
    # the rift's plane from 220, and from over it looking down through it)
    "cvsunder": "cx=0 cy=67 cz=60 lx=0.5 ly=330 lz=-20 flat=1 trees=1 fov=80 reach=60",
    "cvsmid": "cx=0 cy=67 cz=120 lx=0.5 ly=210 lz=0.5 flat=1 trees=1 fov=85 reach=120",
    "cvslevel": "cx=0 cy=326 cz=220 lx=0.5 ly=290 lz=0.5 flat=1 fov=70 reach=220",
    "cvsabove": "cx=0 cy=410 cz=150 lx=0.5 ly=240 lz=0.5 flat=1 trees=1 fov=75 reach=150",
    # (the gold column whole: from the game's stand 195 off looking up its length, and 100 off on the ground up at it)
    "cvsgameup": "cx=185.5 cy=67 cz=60.3 lx=0.5 ly=230 lz=0.5 flat=1 trees=1 fov=70 reach=195",
    "cvsclose": "cx=0 cy=67 cz=100 lx=0.5 ly=200 lz=0.5 flat=1 trees=1 fov=80 reach=100",
    # the ground side close: 50 blocks off on the ground looking up at the meeting point; 40 off at the fountain's foot;
    # 150 off looking up; 110 off and 50 up, at the plume's edge
    "cvgnear": "cx=0 cy=67 cz=50 lx=0.5 ly=140 lz=0.5 flat=1 trees=1 fov=85 reach=50",
    "cvgcol": "cx=28 cy=67 cz=30 lx=0.5 ly=95 lz=0.5 flat=1 trees=1 fov=80 reach=40",
    "cvgmid": "cx=0 cy=67 cz=150 lx=0.5 ly=150 lz=0.5 flat=1 trees=1 fov=75 reach=150",
    "cvgedge": "cx=90 cy=115 cz=70 lx=-20 ly=95 lz=-10 flat=1 trees=1 fov=75 reach=110",
    # 200 off on the ground (seed 37's seam): on the seam's line looking along it, and on the Nether's side across it
    "cvgalong": "cx=-119.8 cy=67 cz=-159.3 lx=0.5 ly=100 lz=0.5 flat=1 trees=1 fov=75 reach=200",
    "cvgacross": "cx=160.3 cy=67 cz=-119.8 lx=0.5 ly=100 lz=0.5 flat=1 trees=1 fov=75 reach=200",
    # (as the game's player stands: 195 off on the ground looking level at the target, 35 degrees off the seam's line
    # with the Nether's half on the right; and face on from the Aether's half)
    "cvggame": "cx=185.5 cy=67 cz=60.3 lx=0.5 ly=69 lz=0.5 flat=1 trees=1 fov=70 reach=195",
    # (a wide stand: 330 off, looking up enough to hold the land and the rift in one frame)
    "cvfilm": "cx=310.5 cy=67 cz=110.3 lx=0.5 ly=150 lz=0.5 flat=1 trees=1 fov=70 reach=330",
    "cvggamef": "cx=-155.8 cy=67 cz=117.4 lx=0.5 ly=69 lz=0.5 flat=1 trees=1 fov=70 reach=195",
    "cvgclash": "cx=40 cy=67 cz=80 lx=0.5 ly=120 lz=0.5 flat=1 trees=1 fov=80 reach=90",
    # (100 off on the ground looking up at the meeting point, the rift over it)
    "cvgup": "cx=80 cy=67 cz=60 lx=0.5 ly=180 lz=0.5 flat=1 trees=1 fov=75 reach=100",
    # (120 off on the ground, framed on the meeting point)
    "cvgmeet": "cx=100 cy=67 cz=66 lx=0.5 ly=205 lz=0.5 flat=1 trees=1 fov=55 reach=120",
    # (level with the meeting point from 260 off, on two bearings a right angle apart: the front edge on, for measuring)
    "cvgside": "cx=260.5 cy=215 cz=0.5 lx=0.5 ly=215 lz=0.5 flat=1 fov=50 reach=260",
    "cvgside2": "cx=0.5 cy=215 cz=260.5 lx=0.5 ly=215 lz=0.5 flat=1 fov=50 reach=260",
    # (90 off on the Aether's half, face on to the sheet, looking up its folds)
    "cvgface": "cx=-71.9 cy=67 cz=54.2 lx=0.5 ly=110 lz=0.5 flat=1 trees=1 fov=80 reach=90",
    # (the cracks close in: on the ground 40 and 100 blocks off looking at the target, 60 off looking up the fire, from
    # 25 over the land looking down into the cracks, and standing among them)
    "cvkclose": "cx=0 cy=67 cz=40 lx=0.5 ly=72 lz=0.5 flat=1 trees=1 fov=70 reach=40",
    "cvkmid": "cx=35 cy=68 cz=95 lx=0.5 ly=80 lz=0.5 flat=1 trees=1 fov=70 reach=100",
    "cvkup": "cx=0 cy=67 cz=60 lx=0.5 ly=125 lz=0.5 flat=1 trees=1 fov=80 reach=60",
    "cvkover": "cx=12 cy=92 cz=38 lx=0.5 ly=65 lz=4 flat=1 trees=1 fov=70 reach=40",
    "cvkin": "cx=11.5 cy=67.5 cz=16.5 lx=20 ly=64 lz=40 flat=1 trees=1 fov=75 reach=20",
    "cvktrench": "cx=14 cy=72 cz=13 lx=8.3 ly=65 lz=19 flat=1 trees=1 fov=70 reach=20",
    # (the omen from the air over hilly land, 52 off and 42 up, looking down at the cracks running out; and close on
    # the ground 22 off, looking along one)
    "cvkair": "cx=34 cy=108 cz=40 lx=0.5 ly=66 lz=0.5 hills=10 fov=70 reach=60",
    "cvklow": "cx=6 cy=69.5 cz=22 lx=0.5 ly=64 lz=-10 hills=10 trees=1 fov=75 reach=25",
    # the earthquake (the player 250 blocks south of the target; the preview has no world warp: only the pass's fault
    # lines and jolt show): from where they stand, from 200 up over them, and straight down over the target
    "eqplayer": "cx=0 cy=67 cz=250 lx=0.5 ly=64 lz=0.5 flat=1 trees=1 fov=70 reach=250",
    "eqaerial": "cx=0 cy=260 cz=250 lx=0.5 ly=64 lz=0.5 flat=1 trees=1 fov=70 reach=250",
    "eqtop": "cx=0.5 cy=420 cz=1 lx=0.5 ly=64 lz=0.5 flat=1 trees=1 fov=60 reach=250",
    # (on the ground 60 blocks off the main fault, on its down side, looking along it; and on the up side 120 off it,
    # where the climax's front passes, looking back at the fault)
    "eqalong": "cx=75 cy=66 cz=170 lx=35 ly=70 lz=-120 flat=1 trees=1 fov=70 reach=250",
    "eqfront": "cx=-118 cy=66.5 cz=10 lx=10 ly=70 lz=0 flat=1 trees=1 fov=75 reach=250",
    # (the eruption from close by: 30 blocks off the fault, looking along the curtain; and looking up at it from 16 off)
    "eqlip": "cx=-30 cy=72 cz=46 lx=2 ly=80 lz=-30 flat=1 trees=1 fov=75 reach=250",
    "eqfoot": "cx=-16 cy=68 cz=14 lx=1 ly=84 lz=-6 flat=1 trees=1 fov=80 reach=250",
    # (the same on the land at rest, its trench, cliff and lake: `PREVIEW_HOLE=FILE` in the environment, FILE
    # from `EQE_SCENE=FILE cargo test --release eqe_write_scene -- --ignored`, and `--set eqmoved=1 holet=0`: from the
    # low side 70 off the fault, from its lip, from the air, from 250 off, down from the cliff's top, along the trench)
    "eqtlow": "cx=68 cy=54 cz=-8 lx=-5 ly=40 lz=20 flat=1 trees=1 fov=75 reach=250",
    "eqtlip": "cx=24 cy=30 cz=-3 lx=-2 ly=22 lz=60 flat=1 trees=1 fov=75 reach=250",
    "eqtair": "cx=150 cy=150 cz=-120 lx=0 ly=20 lz=20 flat=1 trees=1 fov=70 reach=250",
    "eqtfar": "cx=250 cy=70 cz=30 lx=0 ly=30 lz=10 flat=1 trees=1 fov=70 reach=250",
    "eqtcliff": "cx=-21 cy=124 cz=3 lx=6 ly=2 lz=40 flat=1 trees=1 fov=80 reach=250",
    "eqtalong": "cx=44 cy=62 cz=-190 lx=0 ly=35 lz=-20 flat=1 trees=1 fov=70 reach=250",
    # (close to the main fault's crack, a little up, looking along it toward the target)
    "eqcrack": "cx=45 cy=72 cz=95 lx=0 ly=66 lz=-40 flat=1 trees=1 fov=70 reach=250",
    # (on hills 30 high: from 200 up over the player, and low along the ground toward the fault)
    "eqhill": "cx=0 cy=230 cz=300 lx=0.5 ly=64 lz=0.5 hills=30 trees=1 fov=70 reach=250",
    "eqhilllow": "cx=60 cy=84 cz=210 lx=0.5 ly=66 lz=0.5 hills=30 trees=1 fov=70 reach=250",
    # the colossi (five giants ~220 tall in a ring 200 out round the target, each with its hammer): from 800 blocks off with the
    # whole ring in frame, from the player's spot 330 off, close (230 off) on one giant, from the ring's middle looking up,
    # and from high above
    "clfar": "cx=0 cy=130 cz=800 lx=0.5 ly=110 lz=0.5 flat=1 fov=70 reach=800",
    "clplayer": "cx=0 cy=68 cz=330 lx=0.5 ly=120 lz=0.5 flat=1 fov=75 reach=330",
    "clclose": "cx=40 cy=70 cz=390 lx=117 ly=110 lz=160 flat=1 fov=70 reach=390",
    "clmid": "cx=0 cy=66 cz=0 lx=100 ly=300 lz=-120 flat=1 fov=90 reach=1",
    "clside": "cx=470 cy=125 cz=-560 lx=0 ly=110 lz=-300 flat=1 fov=50 reach=600",
    "clfront": "cx=0 cy=100 cz=-620 lx=0 ly=100 lz=-300 flat=1 fov=50 reach=600",
    "claerial": "cx=0 cy=900 cz=900 lx=0.5 ly=60 lz=0.5 flat=1 fov=60 reach=900",
    # (the first giant, at z -300 and facing the middle: its front from the middle, three-quarters from the ground, its
    # chest and head close, and its hammer's head close)
    "clswing": "cx=420 cy=110 cz=-225 lx=0 ly=150 lz=-225 flat=1 fov=58 reach=700",
    "clfeet": "cx=75 cy=84 cz=-235 lx=0 ly=82 lz=-292 flat=1 fov=50 reach=150",
    # (the land the first giant tears up, from up and to one side: its plates, cracks and ragged edge)
    "clheave": "cx=90 cy=230 cz=-130 lx=0 ly=60 lz=-310 flat=1 fov=62 reach=400",
    # (the rise and the first blow on wooded hills: from over giant 0's shoulder, and low over the land at its blow)
    "clrisehill": "cx=90 cy=230 cz=-130 lx=0 ly=60 lz=-310 hills=30 trees=1 fov=62 reach=400",
    "clriseslam": "cx=110 cy=120 cz=-40 lx=2 ly=60 lz=-150 hills=30 trees=1 fov=62 reach=400",
    "clgrip": "cx=190 cy=235 cz=-70 lx=-10 ly=205 lz=-265 flat=1 fov=52 reach=400",
    "clface": "cx=0 cy=105 cz=60 lx=0 ly=105 lz=-300 flat=1 fov=50 reach=360",
    "clhigh": "cx=227 cy=172 cz=-300 lx=0 ly=110 lz=0 flat=1 fov=75 reach=380",
    "clhighh": "cx=227 cy=172 cz=-300 lx=0 ly=110 lz=0 hills=30 trees=1 fov=75 reach=380",
    "clhero": "cx=190 cy=68 cz=-60 lx=0 ly=125 lz=-300 flat=1 fov=62 reach=320",
    "clbust": "cx=70 cy=205 cz=-150 lx=0 ly=185 lz=-300 flat=1 fov=32 reach=170",
    "cllegs": "cx=150 cy=100 cz=-260 lx=0 ly=90 lz=-290 flat=1 fov=62 reach=300",
    "clkneel": "cx=230 cy=150 cz=-300 lx=0 ly=120 lz=-300 flat=1 fov=60 reach=300",
    "cllegsb": "cx=-120 cy=95 cz=-190 lx=0 ly=90 lz=-290 flat=1 fov=62 reach=300",
    # (close on the first giant's hammer as it charges and bursts, and where its pieces come down)
    "clburst": "cx=170 cy=100 cz=-90 lx=0 ly=65 lz=-185 flat=1 fov=60 reach=320",
    # (from above the first giant's hammer: where its pieces come down)
    "clburstup": "cx=40 cy=330 cz=-110 lx=0 ly=60 lz=-200 flat=1 fov=60 reach=320",
    "clhead": "cx=40 cy=80 cz=-140 lx=0 ly=40 lz=-225 flat=1 fov=50 reach=100",
}
# the unloading (its real chunks cut out of the scene: unl=1): from the player's spot 60 blocks from the last chunk, the
# same looking up at the sky's tiles, from the last chunk itself looking out, from 150 off in the air as it is filmed, and
# from high over it
VIEWS.update({
    "ulplayer": "cx=0 cy=72 cz=60 lx=0.5 ly=62 lz=-40 unl=1 trees=1 hills=14 flush=1 fov=80",
    "ulup": "cx=0 cy=72 cz=60 lx=0.5 ly=190 lz=-120 unl=1 trees=1 hills=14 flush=1 fov=80",
    "ullast": "cx=6 cy=68 cz=10 lx=140 ly=40 lz=-90 unl=1 trees=1 hills=14 flush=1 fov=85",
    "ulair": "cx=110 cy=118 cz=150 lx=0.5 ly=40 lz=0.5 unl=1 trees=1 hills=14 flush=1 fov=70",
    "ulaerial": "cx=0 cy=420 cz=330 lx=0.5 ly=20 lz=0.5 unl=1 trees=1 hills=14 flush=1 fov=70",
    # (on open, nearly flat land with a long view, from a rise: the horizon going)
    "ulopen": "cx=0 cy=84 cz=70 lx=0.5 ly=62 lz=-200 unl=1 trees=1 hills=5 flush=1 fov=80",
    "ulfar": "cx=0 cy=100 cz=600 lx=0.5 ly=90 lz=0.5 unl=1 trees=1 hills=14 flush=1 fov=70",
    # (the target high on hilly land, the far land well under it: far tiles fall at the height they are drawn at)
    "ulhill": "cx=0 cy=135 cz=300 lx=0.5 ly=60 lz=-200 unl=1 trees=1 hills=70 flush=1 fov=80",
    "ulhillfar": "cx=0 cy=210 cz=600 lx=0.5 ly=60 lz=0.5 unl=1 trees=1 hills=70 flush=1 fov=70",
    "ulhillair": "cx=0 cy=420 cz=330 lx=0.5 ly=20 lz=0.5 unl=1 trees=1 hills=70 flush=1 fov=70",
    # (the same as ulhill from 6 blocks to one side and 3 up: a far tile's shape must not change as the eye moves)
    "ulhillb": "cx=6 cy=138 cz=300 lx=6.5 ly=63 lz=-200 unl=1 trees=1 hills=70 flush=1 fov=80",
    # (the eye a fifth of a block along between each pair, a frame's worth in flight: what falls must be the same
    # solid in both. From over the real zone's edge looking out at the far land close by, at a low angle; looking
    # down 60 degrees, the far land that stood over the picture's top falling into it; and from over the middle with
    # the target high on hilly land, the far land low. `--set leafholes=1`: the trees' leaves cut out, as the game's)
    "ulrim": "cx=0 cy=95 cz=150 lx=0.5 ly=40 lz=500 unl=1 trees=1 hills=14 flush=1 fov=80",
    "ulrimb": "cx=0.18 cy=95 cz=150 lx=0.68 ly=40 lz=500 unl=1 trees=1 hills=14 flush=1 fov=80",
    "uldown": "cx=0 cy=125 cz=150 lx=0.5 ly=38.4 lz=200 unl=1 trees=1 hills=14 flush=1 fov=80",
    "uldownb": "cx=0.18 cy=125 cz=150 lx=0.68 ly=38.4 lz=200 unl=1 trees=1 hills=14 flush=1 fov=80",
    "ullow": "cx=0 cy=110 cz=70 lx=0.5 ly=40 lz=500 unl=1 trees=1 hills=70 flush=1 fov=80",
    "ullowb": "cx=0.18 cy=110 cz=70 lx=0.68 ly=40 lz=500 unl=1 trees=1 hills=70 flush=1 fov=80",
    # (the sky's plates and the player: looking up from under a plate's path, the camera 0, 2, 5 and 10 blocks along
    # (with `--set ulanchor=44,70,46` the anchor stays put and the plates with it); and that spot from 70 off)
    "uldg0": "cx=44 cy=70 cz=46 lx=44 ly=300 lz=60 unl=1 trees=1 hills=14 flush=1 fov=100",
    "uldg2": "cx=46 cy=70 cz=46 lx=46 ly=300 lz=60 unl=1 trees=1 hills=14 flush=1 fov=100",
    "uldg5": "cx=49 cy=70 cz=46 lx=49 ly=300 lz=60 unl=1 trees=1 hills=14 flush=1 fov=100",
    "uldg10": "cx=54 cy=70 cz=46 lx=54 ly=300 lz=60 unl=1 trees=1 hills=14 flush=1 fov=100",
    "uldgside": "cx=44 cy=74 cz=120 lx=44 ly=100 lz=46 unl=1 trees=1 hills=14 flush=1 fov=80",
})
VIEWS.update({
    # the naughty list (its words from java/tools/nlpass/words.sh; the player 260 blocks south): the player's view of the
    # burst and up at the team, the moon they cross, from the side, from far off, from the air, straight down on the
    # snowflake they cut, close by the burst, and the player's on hilly land
    "nlplayer": "cx=0 cy=67 cz=260 lx=0.5 ly=150 lz=0.5 flat=1 trees=1 fov=80 reach=260",
    "nllow": "cx=0 cy=67 cz=260 lx=0.5 ly=95 lz=0.5 flat=1 trees=1 fov=70 reach=260",
    "nlmoon": "cx=0 cy=67 cz=260 lx=-196 ly=275 lz=-128 flat=1 trees=1 fov=70 reach=260",
    "nlmoonclose": "cx=0 cy=67 cz=260 lx=-168 ly=265 lz=-144 flat=1 fov=22 reach=260",
    "nlaway": "cx=0 cy=67 cz=260 lx=-84 ly=386 lz=1040 flat=1 trees=1 fov=70 reach=260",
    "nlfilm": "cx=0 cy=88 cz=240 lx=0 ly=140 lz=0 flat=1 fov=70 reach=300",
    "nlside": "cx=480 cy=130 cz=60 lx=0.5 ly=170 lz=0.5 flat=1 trees=1 fov=60 reach=260",
    "nlfar": "cx=-300 cy=80 cz=900 lx=0.5 ly=190 lz=0.5 flat=1 trees=1 fov=50 reach=260",
    "nlaerial": "cx=250 cy=300 cz=330 lx=0.5 ly=80 lz=0.5 flat=1 trees=1 fov=70 reach=260",
    "nldown": "cx=0 cy=460 cz=120 lx=0.5 ly=65 lz=0 flat=1 trees=1 fov=70 reach=260",
    "nlclose": "cx=120 cy=75 cz=120 lx=0.5 ly=110 lz=0.5 flat=1 trees=1 fov=80 reach=260",
    "nlbeam": "cx=100 cy=105 cz=120 lx=0.5 ly=85 lz=0.5 flat=1 fov=70 reach=260",
    "nlpop": "cx=-10 cy=85 cz=20 lx=-96 ly=90 lz=-70 flat=1 fov=60 reach=260",
    # (standing 60 from the target, looking level at its foot, and up into the cloud)
    "nlnear": "cx=0 cy=67 cz=60 lx=0.5 ly=80 lz=0.5 flat=1 fov=70 reach=60",
    "nlnearup": "cx=0 cy=67 cz=60 lx=0.5 ly=125 lz=0.5 flat=1 fov=70 reach=60",
    "nlgrass": "cx=0 cy=67 cz=260 lx=0.5 ly=95 lz=0.5 flat=1 fov=60 reach=260",
    "nlhill": "cx=0 cy=88 cz=260 lx=0.5 ly=150 lz=0.5 trees=1 hills=26 fov=80 reach=260",
})
DEFAULT_VIEWS = {"downfall": "player,far,side", "mothership": "player,far", "planetkiller": "player,far,side",
                 "crystalbloom": "cbplayer,cbfar,spire", "sinkhole": "shplayer,shedge,shdown",
                 "payload": "plplayer,plsky,pltop", "nuke": "nkplayer,nkfar,nkclose",
                 "rod": "rdplayer,rdmid,rdfar",
                 "supercell": "scplayer,scunder,scfar",
                 "hurricane": "huplayer,hufar,huunder,huaerial",
                 "supervolcano": "vc1k,vc2k,vcair",
                 "tsunami": "tsplayer,tsside,tsaerial",
                 "colossi": "clfar,clplayer,clclose",
                 "fold": "flhill,flhigh",
                 "skybreak": "sbplayer,sbfar,sbaerial",
                 "carpetbomb": "cpplayer,cpside,cpaerial",
                 "worldeater": "weplayer,wefar",
                 "convergence": "cvplayer,cvup,cvfar,cvaerial",
                 "earthquake": "eqplayer,eqaerial,eqtop",
                 "sixstars": "ssplayer,ssup,ssaerial",
                 "unloading": "ulplayer,ulair,ulaerial",
                 "naughtylist": "nlplayer,nlside,nlaerial"}


def build_pass(laser: str, out: pathlib.Path, fast: bool = False, sets: tuple = ()) -> pathlib.Path:
    """The pass as the mod builds it (mod/src/lib.rs): strike.wgsl, or for the downfall and the planet killer
    strike.wgsl up to its fs_main less the other lasers' own functions, then downfall.wgsl or planetkiller.wgsl. Its
    half-size stage (`[half stage]`) kept only for QUALITY FAST (`fast`)."""
    path = out / ("pass-fast.wgsl" if fast else "pass.wgsl")
    strike = (SHADERS / "strike.wgsl").read_text()
    if laser in ("downfall", "planetkiller", "crystalbloom", "sinkhole", "payload", "nuke", "rod", "supercell", "hurricane", "tsunami", "fold", "supervolcano", "skybreak", "carpetbomb", "worldeater", "convergence", "earthquake", "sixstars", "colossi", "unloading", "naughtylist"):
        own = (SHADERS / f"{SHADER.get(laser, laser)}.wgsl").read_text()
        if laser == "worldeater":
            # (its path (with the constants we_path.rs gives: `cargo test we_wgsl_in_step` keeps this copy right), its
            # body, its own: mod/build.rs)
            own = (SHADERS / "worldeater_path.wgsl").read_text() + (SHADERS / "worldeater_body.wgsl").read_text() + own
        if laser == "earthquake":
            # (its plates, shared with its world warp, then its own: mod/build.rs)
            # (its own file up to [eq stages], its dust, then its stages)
            at = own.index("// ==== [eq stages]")
            own = (SHADERS / "earthquake_plates.wgsl").read_text() + own[:at] + (SHADERS / "earthquake_dust.wgsl").read_text() + own[at:]
        if laser == "unloading":
            # (its own file up to [ul stages], its void, its falling land, then its stages: mod/build.rs)
            at = own.index("// ==== [ul stages]")
            own = own[:at] + (SHADERS / "unloading_void.wgsl").read_text() + (SHADERS / "unloading_fall.wgsl").read_text() + own[at:]
            if "fall=0" in sets:
                # (the pass without its falling land, to time the rest against: `--set fall=0`)
                own = own.replace("    if (!ulf_ready() ||", "    if (true) {\n        return hit;\n    }\n    if (!ulf_ready() ||", 1)
        if laser == "convergence":
            # (its own file up to [cv stages], its sky side, its ground side, its cracks, then its stages: mod/build.rs)
            at = own.index("// ==== [cv stages]")
            own = own[:at] + (SHADERS / "convergence_sky.wgsl").read_text() + (SHADERS / "convergence_ground.wgsl").read_text() + (SHADERS / "convergence_cracks.wgsl").read_text() + own[at:]
        # (less the Mothership's ship unless the laser's own says it uses it: mod/src/passbuild.rs)
        ship = [] if "// [uses the mothership]" in own else ["-e", r"/^\/\/ \[mothership\]/,/^\/\/ \[end mothership\]/d"]
        pre = subprocess.run(["sed", "-e", r"/^\/\/ \[lasers pass only\]/,/^\/\/ \[end lasers pass only\]/d", *ship, "-e", "/^@fragment/,$d"],
                             input=strike, capture_output=True, text=True, check=True).stdout
        if laser == "supervolcano":
            own += (SHADERS / "volcano_mount.wgsl").read_text()
        if not fast:
            own = subprocess.run(["sed", "-e", r"/^\/\/ \[half stage\]/,/^\/\/ \[end half stage\]/d"],
                                 input=own, capture_output=True, text=True, check=True).stdout
        # (a pass whose source says `// [lean pass]` (the World Eater's) less its comment and blank lines, after its
        # sections are cut: mod/src/passbuild.rs's lean_pass)
        if "// [lean pass]" in own:
            pre = "".join(l + "\n" for l in pre.splitlines() if l.strip() and not l.lstrip().startswith("//"))
            own = "".join(l + "\n" for l in own.splitlines() if l.strip() and not l.lstrip().startswith("//"))
        # (the Earthquake's dust stood on the land where it lies: the preview has no world warp, so the plates' land does
        # not move there; `--set eqmoved=1` stands it on the moved land as the game does)
        if laser == "earthquake" and "eqmoved=1" not in sets:
            own = own.replace("const EQD_STILL_LAND: bool = false;", "const EQD_STILL_LAND: bool = true;")
        # (the Rod's impact frames in another of their looks: `--set rdif=N`)
        rdif = next((kv.split("=", 1)[1] for kv in sets if kv.startswith("rdif=")), None)
        if rdif is not None:
            own = re.sub(r"const RD_IF_STYLE: i32 = \d+;", f"const RD_IF_STYLE: i32 = {int(rdif)};", own)
        # (the Sky Breaks' hand alone, for its shape: `--set hdlab=1`)
        if "hdlab=1" in sets:
            own = own.replace("const HD_LAB: bool = false;", "const HD_LAB: bool = true;")
        # (the hand as plain grey clay under one hard light: `--set hdclay=1`)
        if "hdclay=1" in sets:
            own = own.replace("const HD_CLAY: bool = false;", "const HD_CLAY: bool = true;")
        # (the sculpted hand's pieces each in a colour of its own, in clay: `--set hdtint=1`)
        if "hdtint=1" in sets:
            a = "c = vec3<f32>(0.62) * (saturate(dot(n, Ls))"
            assert a in own
            own = own.replace(a, "let tw = hd_surf_b(p).w * 2.4; c = (vec3<f32>(0.5) + 0.3 * vec3<f32>(sin(tw), sin(tw + 2.1), sin(tw + 4.2))) * (saturate(dot(n, Ls))")
        # (the hand of rounded shapes instead of the sculpted one: `--set hdbake=0`)
        if "hdbake=0" in sets:
            own = own.replace("const HD_BAKE: bool = true;", "const HD_BAKE: bool = false;")
        # (how much of the dark there is in the hand's skin: `--set hddm=N`)
        hdd = next((kv.split("=", 1)[1] for kv in sets if kv.startswith("hddm=")), None)
        if hdd is not None:
            own = re.sub(r"const HD_DM: f32 = [\d.]+;", f"const HD_DM: f32 = {float(hdd)};", own)
        # (the lab's hand in a given pose: `--set hdpose=I,M,R,L,THUMB,SPREAD,TURN,TIP`)
        hdp = next((kv.split("=", 1)[1] for kv in sets if kv.startswith("hdpose=")), None)
        if hdp is not None:
            v = [float(x) for x in hdp.split(",")]
            own = own.replace("const HD_LP: bool = false;", "const HD_LP: bool = true;")
            own = own.replace("const HD_LP_FL: vec4<f32> = vec4<f32>(0.0, 0.0, 0.0, 0.0);", f"const HD_LP_FL: vec4<f32> = vec4<f32>({v[0]}, {v[1]}, {v[2]}, {v[3]});")
            own = own.replace("const HD_LP_TS: vec4<f32> = vec4<f32>(0.0, 0.0, 0.0, 0.0);", f"const HD_LP_TS: vec4<f32> = vec4<f32>({v[4]}, {v[5]}, {v[6]}, {v[7]});")
        if laser == "fold":
            # (what of the warp the pass has too: mod/src/passbuild.rs's warp_shared)
            warp = (SHADERS / "fold_warp.wgsl").read_text()
            own = "".join(re.findall(r"^// \[post pass too\].*?\n(.*?)^// \[end post pass too\]", warp, re.S | re.M)) + own
        path.write_text(pre + own)
    else:
        path.write_text(strike)
    return path


def mod_data(laser: str, out: pathlib.Path, sets: list, pl_reach: str = "300") -> dict:
    """The Crystal Bloom's and the Sinkhole's passes read their tables from the mod's data (render.set-data): work it out
    for the strike's seed, as the mod does (the Sinkhole's waterfall, with SH_WATER=angle in the environment)."""
    if laser == "crystalbloom":
        return crystal_data(out, sets)
    if laser == "naughtylist":
        # (the table alone here; main() asks for each moment's live words with it)
        return dict(os.environ, PREVIEW_DATA=str((out / "data.txt").resolve()))
    if laser == "convergence":
        seed = next((kv.split("=", 1)[1] for kv in sets if kv.startswith("seed=")), "37")
        path = (out / "data.txt").resolve()
        env = dict(os.environ, CB_SEED=seed, CB_OUT=str(path))
        if ATLAS:
            # (the sky's islands' block sprites as the fake atlas has them: convergence.rs's cv_sprites)
            env["HU_ATLAS_JSON"] = str(ATLAS / "atlas.txt")
        subprocess.run(["cargo", "test", "--release", "--quiet", "--lib", "cv_write_table", "--", "--ignored"],
                       cwd=ROOT / "mod", env=env, check=True, capture_output=True)
        # (`--set seam=RADIANS`: the seam's bearing, word 1; `seam=face` lays it along the view's line to the target,
        # as the game does for the player who fired)
        seam = next((kv.split("=", 1)[1] for kv in sets if kv.startswith("seam=")), None)
        if seam is not None and seam != "face":
            lines = [ln for ln in path.read_text().splitlines() if ln.split()[:1] != ["1"]]
            path.write_text("\n".join(lines + [f"1 {float(seam)}"]) + "\n")
        return dict(os.environ, PREVIEW_DATA=str(path))
    if laser == "unloading":
        # (its table, and the real chunks with the second each goes, cut out of the scene from then: `unl=1`)
        seed = next((kv.split("=", 1)[1] for kv in sets if kv.startswith("seed=")), "37")
        path = (out / "data.txt").resolve()
        chunks = (out / "chunks.txt").resolve()
        env = dict(os.environ, CB_SEED=seed, CB_OUT=str(path), UL_CHUNKS=str(chunks))
        if ATLAS:
            # (the dirt's layer in the stand-in atlas)
            for ln in (ATLAS / "atlas.txt").read_text().splitlines():
                f = ln.split("|")
                if f[0] in ("dirt", "minecraft:dirt") and len(f) > 2 and f[2]:
                    env["UL_DIRT"] = f[2].split(";")[0].split(",")[0]
        subprocess.run(["cargo", "test", "--release", "--quiet", "--lib", "ul_write_table", "--", "--ignored"],
                       cwd=ROOT / "mod", env=env, check=True, capture_output=True)
        # (the falling land's own table over the preview's land, strike/ul_land.rs's ul_land_write: the directories and
        # every real chunk's columns; `never=1` the chunks east of x 64 never loaded, `terrain=0` the terrain off)
        land = (out / "land.txt").resolve()
        env["UL_LAND_OUT"] = str(land)
        env["UL_HILLS"] = next((kv.split("=", 1)[1] for kv in sets if kv.startswith("hills=")), "14")
        env["UL_NEVER"] = next((kv.split("=", 1)[1] for kv in sets if kv.startswith("never=")), "0")
        # (`farpic=1`: the far land's single chunks without their columns, drawn from the picture as the far squares are)
        env["UL_FAR_PICTURE"] = next((kv.split("=", 1)[1] for kv in sets if kv.startswith("farpic=")), "0")
        terrain = next((kv.split("=", 1)[1] for kv in sets if kv.startswith("terrain=")), "1")
        env["UL_TERRAIN"] = terrain
        if ATLAS:
            # (the materials' textures, from the stand-in atlas)
            env["HU_ATLAS_JSON"] = str(ATLAS / "atlas.txt")
        subprocess.run(["cargo", "test", "--release", "--quiet", "--lib", "ul_land_write", "--", "--ignored"],
                       cwd=ROOT / "mod", env=env, check=True, capture_output=True)
        if terrain == "0":
            # (word 2 as `UL_TERRAIN` has it: ul_write_table writes it too, this for an older one)
            lines = [ln for ln in path.read_text().splitlines() if ln.split()[:1] != ["2"]]
            path.write_text("\n".join(lines + ["2 0u"]) + "\n")
        text = path.read_text() + land.read_text()
        # (`--set ulanchor=X,Y,Z`: the anchor the mod feeds the pass every tick (strike/unloading.rs's UlAnchor, words
        # 3 to 15: where the player is, eased, which the sky's plates keep clear of) put there, standing still, the
        # player's eye at Y; `ulahead=X,Z` where they are heading (the anchor, if not given), `ulkept=X,Z` the place
        # it was kept at as every plate took its side. Without it the pass takes the camera for the anchor.)
        anchor = next((kv.split("=", 1)[1] for kv in sets if kv.startswith("ulanchor=")), None)
        if anchor is not None:
            import struct
            ax, ay, az = (float(v) for v in anchor.split(","))
            pair = lambda key: tuple(float(v) for v in next((kv.split("=", 1)[1] for kv in sets if kv.startswith(key)), f"{ax},{az}").split(","))
            place = lambda x, z: (round(x * 16) & 0xFFFF) | (round(z * 16) & 0xFFFF) << 16
            words = [0x554C4100 | 255, 0xFFFFF, struct.unpack("<I", struct.pack("<f", ay))[0], place(ax, az), place(*pair("ulahead="))] + [place(*pair("ulkept="))] * 8
            text += "".join(f"{3 + i} {w}u\n" for i, w in enumerate(words))
        path.write_text(text)
        return dict(os.environ, PREVIEW_DATA=str(path), PREVIEW_UNLOAD=str(chunks))
    if laser == "colossi":
        # (the strike's own table: the packed meshes and the five giants placed, as strike/colossi.rs writes it; the meshes
        # from mod/colossi/view.bin, which tools/colossi_assets.py makes)
        path = (out / "data.txt").resolve()
        subprocess.run(["cargo", "test", "--release", "--quiet", "--lib", "cl_write_table", "--", "--ignored"],
                       cwd=ROOT / "mod", env=dict(os.environ, CB_OUT=str(path), PL_HILLS=next((kv.split("=", 1)[1] for kv in sets if kv.startswith("hills=")), "0")), check=True, capture_output=True)
        return dict(os.environ, PREVIEW_DATA=str(path))
    if laser == "earthquake":
        # (the table as strike/earthquake.rs gives it: the plates' make, the jolts)
        seed = next((kv.split("=", 1)[1] for kv in sets if kv.startswith("seed=")), "37")
        path = (out / "data.txt").resolve()
        hills = next((kv.split("=", 1)[1] for kv in sets if kv.startswith("hills=")), "0")
        env = dict(os.environ, CB_SEED=seed, CB_OUT=str(path), PL_ME=f"0,65,{pl_reach}", PL_HILLS=hills)
        # (with the lake in the main fault's trench, as with the terrain damage on, and so the eruption along it;
        # `--set eqlake=0` the terrain left alone)
        if "eqlake=0" not in sets:
            env["EQ_LAKE"] = "1"
        subprocess.run(["cargo", "test", "--release", "--quiet", "--lib", "eq_write_table", "--", "--ignored"],
                       cwd=ROOT / "mod", env=env, check=True, capture_output=True)
        return dict(os.environ, PREVIEW_DATA=str(path))
    if laser == "worldeater":
        # (the path's table, as strike/worldeater.rs gives it: `--set weplan=3` the three-arch test chain, `wedebug=1`
        # Rust's own samples of the path for the pass to check its centreline against: worldeater.wgsl's we_debug)
        seed = next((kv.split("=", 1)[1] for kv in sets if kv.startswith("seed=")), "37")
        path = (out / "data.txt").resolve()
        plan = next((kv.split("=", 1)[1] for kv in sets if kv.startswith("weplan=")), "1")
        env = dict(os.environ, CB_SEED=seed, CB_OUT=str(path), PL_ME=f"0,65,{pl_reach}", WE_PLAN=plan,
                   WE_DEBUG="1" if "wedebug=1" in sets else "0")
        if ATLAS:
            # (the body's blocks' sprites as the fake atlas has them)
            env["HU_ATLAS_JSON"] = str(ATLAS / "atlas.txt")
        subprocess.run(["cargo", "test", "--release", "--quiet", "--lib", "we_write_table", "--", "--ignored"],
                       cwd=ROOT / "mod", env=env, check=True, capture_output=True)
        return dict(os.environ, PREVIEW_DATA=str(path))
    if laser in ("payload", "nuke", "rod", "supercell", "hurricane", "tsunami", "supervolcano", "skybreak", "carpetbomb", "sixstars"):
        seed = next((kv.split("=", 1)[1] for kv in sets if kv.startswith("seed=")), "37")
        path = (out / "data.txt").resolve()
        hills = next((kv.split("=", 1)[1] for kv in sets if kv.startswith("hills=")), "0")
        env = dict(os.environ, CB_SEED=seed, CB_OUT=str(path), PL_ME=f"0,65,{pl_reach}", PL_HILLS=hills,
                   PL_FLUSH="1" if "flush=1" in sets else "0")
        if laser in ("hurricane", "tsunami") and ATLAS:
            # (the blocks' sprites as the fake atlas has them, matching the stand-in arrays the preview binds)
            env["HU_ATLAS_JSON"] = str(ATLAS / "atlas.txt")
        if laser == "skybreak" and "vox=2" in sets:
            # (the land the panes leave, as voxels: strike/sb_lodge.rs's `voxels`)
            env["SB_VOX"] = str((out / "vox.txt").resolve())
            env["SB_GONE"] = "1"
        if laser == "skybreak":
            # (the hole the opening's island leaves: strike/sb_lift.rs's lf_preview)
            env["SB_HOLE"] = str((out / "hole.txt").resolve())
            if ATLAS:
                env["HU_ATLAS_JSON"] = str(ATLAS / "atlas.txt")
        if laser == "skybreak" and "sbland=1" in sets:
            # (the hand's crater by a lake, over a pocket of lava: strike/sb_hand.rs's land_of)
            env["SB_LAND"] = "1"
        if laser == "skybreak" and "terrain=0" in sets:
            # (light and sound only: the panes stay drawn, never laid)
            env["SB_TERRAIN"] = "0"
        test = {"nuke": "nk_write_table", "rod": "rd_write_table", "supercell": "sc_write_table", "hurricane": "hu_write_table", "supervolcano": "vc_write_table", "tsunami": "ts_write_table", "skybreak": "sb_write_table", "carpetbomb": "cp_write_table", "sixstars": "ss_write_table"}.get(laser, "pl_write_table")
        subprocess.run(["cargo", "test", "--release", "--quiet", "--lib", test, "--", "--ignored"],
                       cwd=ROOT / "mod", env=env, check=True, capture_output=True)
        if laser == "skybreak":
            extra = {"PREVIEW_HOLE": env["SB_HOLE"]}
            if "SB_VOX" in env:
                extra["PREVIEW_VOXELS"] = env["SB_VOX"]
            return dict(os.environ, PREVIEW_DATA=str(path), **extra)
        if "SB_VOX" in env:
            return dict(os.environ, PREVIEW_DATA=str(path), PREVIEW_VOXELS=env["SB_VOX"])
        return dict(os.environ, PREVIEW_DATA=str(path))
    seed = next((kv.split("=", 1)[1] for kv in sets if kv.startswith("seed=")), "37")
    path = (out / "data.txt").resolve()
    env = dict(os.environ, CB_SEED=seed, CB_OUT=str(path))
    subprocess.run(["cargo", "test", "--release", "--quiet", "--lib", "sh_write_table", "--", "--ignored"],
                   cwd=ROOT / "mod", env=env, check=True, capture_output=True)
    return dict(os.environ, PREVIEW_DATA=str(path))


def crystal_data(out: pathlib.Path, sets: list) -> dict:
    """The Crystal Bloom's pass reads its spires and pieces from the mod's data (render.set-data, mod/src/strike/
    crystal.rs's cb_table): work it out for the strike's seed, as the mod does, and hand it to the preview."""
    seed = next((kv.split("=", 1)[1] for kv in sets if kv.startswith("seed=")), "37")
    path = (out / "data.txt").resolve()
    env = dict(os.environ, CB_SEED=seed, CB_OUT=str(path))
    subprocess.run(["cargo", "test", "--release", "--quiet", "--lib", "cb_write_table", "--", "--ignored"],
                   cwd=ROOT / "mod", env=env, check=True, capture_output=True)
    if "PREVIEW_DATA" in os.environ:
        # (the landings, cb_drop's words under the table, from a file of the caller's)
        path.write_text(pathlib.Path(os.environ["PREVIEW_DATA"]).read_text() + path.read_text())
    return dict(os.environ, PREVIEW_DATA=str(path))


ATLAS = None


def atlas(out: pathlib.Path):
    """The Hurricane's textured blocks: a stand-in for the game's block sprite arrays from the player's own prepared
    resources (tools/hu_atlas.py; made once into dist/preview/atlas), or none if there are none to make it from."""
    global ATLAS
    d = out.parent / "atlas"
    if not (d / "atlas.raw").exists():
        r = subprocess.run([sys.executable, str(ROOT / "tools" / "hu_atlas.py"), str(d)], capture_output=True, text=True)
        if r.returncode != 0:
            print("no textures (tools/hu_atlas.py: " + r.stderr.strip().splitlines()[-1] + ")", file=sys.stderr)
            return
    ATLAS = d.resolve()


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("laser", choices=LASERS)
    ap.add_argument("times", nargs="+", type=float, help="seconds into the strike")
    ap.add_argument("--views", help=f"comma-separated, of {', '.join(VIEWS)}")
    ap.add_argument("--set", nargs="*", default=[], metavar="KEY=VALUE", help="more of the preview's keys, for every shot")
    ap.add_argument("--size", default="800x450")
    ap.add_argument("--bench", action="store_true", help="time the pass (median of 9 draws a shot)")
    ap.add_argument("--quality", choices=["full", "fast", "both"], default="full",
                    help="QUALITY FULL, FAST (the half-size stage), or both side by side (a column each a view)")
    ap.add_argument("--whole", action="store_true", help="FAST drawn as a game without half-size stages draws it: fs_main alone")
    ap.add_argument("--out", type=pathlib.Path, default=ROOT / "dist" / "preview")
    ap.add_argument("--notex", action="store_true", help="the Hurricane's blocks in their average colours, not textured")
    a = ap.parse_args()

    tool = ROOT / "tools" / "preview"
    exe = tool / "target" / "release" / "preview"
    subprocess.run(["cargo", "build", "--release", "--quiet"], cwd=tool, check=True)
    out = a.out / a.laser
    out.mkdir(parents=True, exist_ok=True)
    views = (a.views or DEFAULT_VIEWS.get(a.laser, "player")).split(",")
    if a.laser in ("hurricane", "tsunami", "skybreak", "worldeater", "convergence", "unloading") and not a.notex:
        atlas(out)
    qualities = ["full", "fast"] if a.quality == "both" else [a.quality]
    w, h = a.size.split("x")
    common = [f"laser={INDEX.get(a.laser, LASERS.index(a.laser))}", "clouds=0", f"w={w}", f"h={h}", f"frames={9 if a.bench else 1}", *(kv for kv in a.set if not kv.startswith(("hdpose=", "ulanchor=", "ulahead=", "ulkept=", "farpic=")))]
    if a.laser == "fold":
        # (the pass's history, the frames before each moment: trails; and the mandala's blocks for the aerial views)
        common += ["hist=8", "hdt=0.05", "mode=0", "style=65"]
        vox = ROOT / "dist" / "preview" / "fold_land.txt"
        if vox.exists():
            env_vox = str(vox)
    if a.laser in ("payload", "nuke", "rod", "supercell", "hurricane", "tsunami", "supervolcano", "skybreak", "carpetbomb", "worldeater", "convergence", "earthquake", "sixstars", "unloading", "naughtylist"):
        # (where the player stood as it fired, in the params the pass reads it from: payload.wgsl's `me`)
        common += ["mode=0", "style=65", "reach=300"]
    if a.laser == "skybreak":
        # (the hole the island leaves, dug into the scene from when its blocks are taken out: sb_lift.rs's LF_CUT)
        common += ["holet=0.55"]
    shots = []
    for t in a.times:
        for v in views:
            shots += ["--", f"t={t}", *VIEWS[v].split()]
    # (the payload's player: 300 blocks south, or as far as the first view puts them)
    pl_reach = next((kv.split("=", 1)[1] for kv in VIEWS[views[0]].split() + a.set if kv.startswith("reach=")), "300")
    # (and on the first view's land: its hills, if any, in the payload's heightfield)
    env = mod_data(a.laser, out, [kv for kv in VIEWS[views[0]].split() if kv.startswith("hills=") or kv == "vox=2"] + a.set, pl_reach) if a.laser in ("crystalbloom", "sinkhole", "payload", "nuke", "rod", "supercell", "hurricane", "tsunami", "supervolcano", "skybreak", "carpetbomb", "worldeater", "convergence", "earthquake", "sixstars", "colossi", "unloading", "naughtylist") else None
    env = dict(env or os.environ)
    if a.laser == "fold" and (ROOT / "dist" / "preview" / "fold_land.txt").exists():
        env["PREVIEW_VOXELS"] = str(ROOT / "dist" / "preview" / "fold_land.txt")
    if a.laser == "worldeater" and env.get("PREVIEW_DATA"):
        # (the words the mod works out every tick (strike/we_fx.rs: the pieces in the air, the holes' billows and
        # clumps, the jolts' events) as the tick at each shot's time gives them, laid over the table shot by shot)
        sd = (out / "ticks").resolve()
        (sd / "t").mkdir(parents=True, exist_ok=True)
        ts = sorted({f"{t:g}" for t in a.times})
        seed = next((kv.split("=", 1)[1] for kv in a.set if kv.startswith("seed=")), "37")
        subprocess.run(["cargo", "test", "--release", "--quiet", "--lib", "we_pieces_stage", "--", "--ignored"], cwd=ROOT / "mod",
                       env=dict(os.environ, PCS_IN=env["PREVIEW_DATA"], PCS_T=" ".join(ts), PCS_OUT=str(sd / "t"), PCS_SEED=seed),
                       check=True, capture_output=True)
        n = 0
        for t in a.times:
            for v in views:
                (sd / f"{n:02}.txt").write_text((sd / "t" / f"{t:g}.txt").read_text())
                n += 1
        env["PREVIEW_DATA_SHOTS"] = str(sd)
    if a.laser == "naughtylist":
        # (what the client writes each frame: the sleigh, the beams, what is in the air (NlClient.live), shot by shot)
        def key(k, v):
            return next((kv.split("=", 1)[1] for kv in [*a.set, *VIEWS[views[0]].split()] if kv.startswith(k + "=")), v)
        (out / "shots").mkdir(exist_ok=True)
        subprocess.run([str(ROOT / "java" / "tools" / "nlpass" / "words.sh"), str(out.resolve()), key("seed", "37"), pl_reach, key("hills", "0"),
                        *sorted({f"{t:g}" for t in a.times})], check=True)
        for n, t in enumerate(t for t in a.times for _ in views):
            (out / "shots" / f"{n:02}.txt").write_text((out / "t" / f"{t:g}.txt").read_text())
        env["PREVIEW_DATA_SHOTS"] = str((out / "shots").resolve())
    if ATLAS:
        env["PREVIEW_ATLAS"] = str(ATLAS / "atlas.raw")
    if a.whole:
        env["PREVIEW_WHOLE"] = "1"
    # each quality's frames, in their own folder; on the sheet a row a moment, a column a view (and a quality)
    frames, labels = {}, {}
    for q in qualities:
        qout = out / q if len(qualities) > 1 else out
        qout.mkdir(parents=True, exist_ok=True)
        shader = build_pass(a.laser, out, q == "fast", a.set)
        # (`PREVIEW_LOCK=FILE`: only the drawing itself under that lock, for a GPU shared with other jobs)
        lock = ["flock", os.environ["PREVIEW_LOCK"]] if os.environ.get("PREVIEW_LOCK") else []
        # (the World Eater's DETAIL tier, params[15] = mod_params[3].w, worldeater_path.wgsl's we_tier: 2 FULL, 1 FAST,
        # as the game gives it; `--set colour=0` for PERFORMANCE)
        tier = [f"colour={2 if q == 'full' else 1}"] if a.laser in ("worldeater", "convergence", "earthquake") and not any(kv.startswith("colour=") for kv in a.set) else []
        r = subprocess.run([*lock, str(exe), str(shader), str(qout), *common, *tier, *shots], capture_output=True, text=True, env=env)
        if r.returncode != 0:
            print(r.stderr, file=sys.stderr)
            return 1
        tag = f"  {q.upper()}" if len(qualities) > 1 or q != "full" else ""
        n = 0
        times = [l.split(": pass ")[1] for l in r.stderr.splitlines() if ": pass " in l]
        for t in a.times:
            for v in views:
                label = f"{t:g} s  {v}{tag}"
                frames[(t, v, q)] = Image.open(qout / f"{n:02}.png").convert("RGB")
                labels[(t, v, q)] = label
                if a.bench:
                    print(f"{label:>24}: {times[n]}")
                n += 1
    keys = [(t, v, q) for t in a.times for v in views for q in qualities]
    cols = len(views) * len(qualities)
    # the sheet: a row a moment, a column a view
    fw, fh = frames[keys[0]].size
    sheet = Image.new("RGB", (fw * cols, fh * len(a.times)))
    d = ImageDraw.Draw(sheet)
    for i, key in enumerate(keys):
        f, label = frames[key], labels[key]
        x, y = fw * (i % cols), fh * (i // cols)
        sheet.paste(f, (x, y))
        d.rectangle([x, y, x + 8 * len(label) + 10, y + 18], fill=(0, 0, 0))
        d.text((x + 5, y + 3), label, fill=(255, 255, 255))
    path = a.out / f"{a.laser}.jpg"
    sheet.save(path, quality=88)
    print(path)
    return 0


if __name__ == "__main__":
    sys.exit(main())
